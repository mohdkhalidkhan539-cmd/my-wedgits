package com.stickerbook.app.steps

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.Calendar
import kotlin.coroutines.resume

/** Why the step count can't be shown. */
enum class StepStatus { OK, SETUP, NO_PERMISSION, NO_SENSOR }

/**
 * Steps, kept on the phone. The phone's step sensor counts every step since it last started; we read it now and
 * then and book the difference against the day it was walked. Nothing leaves the phone.
 */
object StepStore {
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("steps", Context.MODE_PRIVATE)
    private val lock = Mutex()

    // ---- settings ----
    fun goal(c: Context): Int = p(c).getInt("goal", 0)
    fun setGoal(c: Context, v: Int) { p(c).edit().putInt("goal", v.coerceIn(1000, 50000)).apply() }
    /** "km" or "mi" */
    fun unit(c: Context): String = p(c).getString("unit", "km") ?: "km"
    fun setUnit(c: Context, u: String) { p(c).edit().putString("unit", u).apply() }
    fun nudge(c: Context): Boolean = p(c).getBoolean("nudge", false)
    fun setNudge(c: Context, on: Boolean) { p(c).edit().putBoolean("nudge", on).apply() }
    /** The last day the nudge came, or wasn't needed. */
    fun nudged(c: Context): String? = p(c).getString("nudged", null)
    fun setNudged(c: Context, day: String) { p(c).edit().putString("nudged", day).apply() }
    /** Whether we have asked for physical activity before (Android stops showing the question after a couple of refusals). */
    fun asked(c: Context): Boolean = p(c).getBoolean("asked", false)
    fun setAsked(c: Context) { p(c).edit().putBoolean("asked", true).apply() }

    // ---- days ----
    fun key(cal: Calendar = Calendar.getInstance()): String = StepTime.key(cal)

    fun keyDaysAgo(n: Int): String = key(Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -n) })

    private fun read(c: Context): JSONObject = runCatching { JSONObject(p(c).getString("days", "{}") ?: "{}") }.getOrDefault(JSONObject())

    fun steps(c: Context, day: String = key()): Int = read(c).optInt(day, 0)

    /** The last [n] days, oldest first, today last. */
    fun lastDays(c: Context, n: Int): List<Pair<String, Int>> {
        val d = read(c)
        return (n - 1 downTo 0).map { i -> val k = keyDaysAgo(i); k to d.optInt(k, 0) }
    }

    private fun add(c: Context, byDay: Map<String, Int>) {
        if (byDay.isEmpty()) return
        val d = read(c)
        byDay.forEach { (k, n) -> d.put(k, d.optInt(k, 0) + n) }
        // keep about 14 months
        if (d.length() > 430) {
            val old = d.keys().asSequence().sorted().take(d.length() - 430).toList()
            old.forEach { d.remove(it) }
        }
        p(c).edit().putString("days", d.toString()).apply()
    }

    /** Distance for [steps] in the chosen unit (an average stride of 76 cm). */
    fun distance(c: Context, steps: Int): Double = if (unit(c) == "mi") steps * 0.000473 else steps * 0.000762

    fun status(c: Context): StepStatus = when {
        goal(c) == 0 -> StepStatus.SETUP
        ContextCompat.checkSelfPermission(c, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED -> StepStatus.NO_PERMISSION
        c.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) == null -> StepStatus.NO_SENSOR
        else -> StepStatus.OK
    }

    /**
     * Reads the step sensor once and books the steps taken since the last read (over midnight, shared between the days).
     * The very first read only sets the starting point. Returns false if there is no permission or sensor.
     */
    suspend fun sample(c: Context): Boolean = lock.withLock {
        val ctx = c.applicationContext
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) return false
        val sm = ctx.getSystemService(SensorManager::class.java) ?: return false
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return false
        val raw = withTimeoutOrNull(3500) {
            suspendCancellableCoroutine<Long> { cont ->
                val l = object : SensorEventListener {
                    override fun onSensorChanged(e: SensorEvent) { sm.unregisterListener(this); if (cont.isActive) cont.resume(e.values[0].toLong()) }
                    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
                }
                sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                cont.invokeOnCancellation { sm.unregisterListener(l) }
            }
        } ?: return false
        val last = p(ctx).getLong("raw", -1L)
        val delta = when {
            last < 0 -> 0L
            raw >= last -> raw - last
            else -> raw // the phone restarted: the sensor began again from zero
        }
        val now = System.currentTimeMillis()
        val started = now - SystemClock.elapsedRealtime()
        val since = p(ctx).getLong("rawAt", now).let { if (raw < last) maxOf(it, started) else it }
        p(ctx).edit().putLong("raw", raw).putLong("rawAt", now).apply()
        val days = ((now - since) / 86_400_000L).coerceIn(0L, 30L) + 1
        add(ctx, StepTime.split(delta.coerceAtMost(60_000L * days).toInt(), since, now))
        true
    }

    /** Days in a row (ending today, or yesterday if today isn't done yet) that reached the goal. */
    fun streak(c: Context): Int {
        val g = goal(c).takeIf { it > 0 } ?: return 0
        val d = read(c)
        var i = if (d.optInt(keyDaysAgo(0), 0) >= g) 0 else 1
        var n = 0
        while (d.optInt(keyDaysAgo(i), 0) >= g) { n++; i++ }
        return n
    }
}
