package com.stickerbook.app.work

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.R
import com.stickerbook.app.music.MusicStore
import com.stickerbook.app.steps.StepTime
import com.stickerbook.app.todo.isDark
import com.stickerbook.app.todo.widgetBuzz
import com.stickerbook.app.widget.Small
import com.stickerbook.app.widget.SmallArt
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt

/**
 * The work meter: one key starts and stops it, anywhere else opens the Work app. Android gives a widget no font of ours, so the
 * glowing seconds are small pictures that the app itself sends while the screen is on (see [Meter]).
 */
class WorkWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = later { Meter.draw(c.applicationContext) }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = later { Meter.draw(c.applicationContext) }
    override fun onDisabled(c: Context) = Meter.schedule(c)
}

/** The key, on the widget and on the notification. It does what it said, also if the picture was a little old. */
class WorkTap : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = later {
        if (i.action == HIDE) { WorkLive.hide(c, i); return@later }
        widgetBuzz(c, firm = true)
        com.stickerbook.app.tv.Tv.used(c, com.stickerbook.app.tv.Channel.WORK)
        Meter.set(c.applicationContext, i.action == START)
    }
    companion object { const val START = "work.start"; const val STOP = "work.stop"; const val HIDE = "work.hide" }
}

/** A new day, a restarted phone, or three hours without a stop. */
class WorkTick : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = later { Meter.look(c.applicationContext) }
}

private fun BroadcastReceiver.later(block: suspend () -> Unit) {
    val r: BroadcastReceiver.PendingResult? = goAsync()
    Meter.scope.launch { try { block() } finally { r?.finish() } }
}

object Meter {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> Log.w("Work", "Update failed", e) })
    private const val CHANNEL = "work"
    private val lock = Mutex()
    private var ticker: Job? = null
    private var awake: BroadcastReceiver? = null

    private fun ids(c: Context): IntArray = runCatching { AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, WorkWidget::class.java)) }.getOrNull() ?: IntArray(0)

    /** With the Music widget's access Android keeps the app running, so it can move the seconds itself. Otherwise Android's own clock counts. */
    fun live(c: Context): Boolean = MusicStore.allowed(c)

    /** Starts or stops, and shows it everywhere. */
    suspend fun set(c: Context, on: Boolean): Work {
        val now = wall()
        val w = WorkStore.update(c) { if (on) WorkRules().start(it, now) else WorkRules().stop(it, now) }
        changed(c)
        return w
    }

    /** After any change to the times. */
    suspend fun changed(c: Context) {
        schedule(c)
        draw(c)
    }

    /** Asks if it is time to, and brings the widget up to date. */
    suspend fun look(c: Context) {
        val now = wall(); val w = WorkStore.load(c)
        if (WorkRules().askDue(w, now)) { WorkStore.update(c) { x -> x.copy(asked = x.running?.id) }; if (WorkLive.hidden(c, w)) ask(c, w.running!!) } // otherwise the live card asks
        schedule(c)
        draw(c)
    }

    fun refresh(c: Context) { scope.launch { draw(c) } }

    /** Draws every Work widget and the live notification, and keeps the seconds going while the meter runs. */
    suspend fun draw(c: Context) {
        lock.withLock { all(c) }
        synchronized(this) {
            ticker?.cancel(); ticker = null
            if (WorkStore.load(c).running == null || !live(c)) return
            ticker = scope.launch { tick(c) }
        }
    }

    private fun all(c: Context) {
        com.stickerbook.app.tv.Tv.look(c)
        val m = AppWidgetManager.getInstance(c); val work = WorkStore.load(c); val v = WorkView.of(work, wall())
        WorkLive.show(c, work, wall(), live(c))
        for (id in ids(c)) runCatching { val (w, h) = size(m, id); m.updateAppWidget(id, views(c, w, h, v, isDark(c), live(c))) }.onFailure { Log.w("Work", "Widget update failed", it) }
    }

    private suspend fun tick(c: Context) {
        val power = c.getSystemService(PowerManager::class.java)
        var minute = WorkStore.load(c).running?.let { (wall() - it.start) / 60_000 } ?: return
        while (true) {
            val run = WorkStore.load(c).running ?: return
            if (!power.isInteractive) { onceAwake(c); return }
            val at = wall() - run.start
            val step = if (ids(c).isEmpty()) 60_000L else 1000L // only a widget shows our seconds
            delay(step - Math.floorMod(at, step) + 5)
            val now = wall(); val m = (now - run.start) / 60_000 // together with the seconds
            lock.withLock {
                val w = WorkStore.load(c)
                if (w.running?.id != run.id) return
                if (minute != m) all(c) else signs(c, clock(now - run.start))
            }
            minute = m
        }
    }

    private fun signs(c: Context, t: String) {
        val m = AppWidgetManager.getInstance(c)
        for (id in ids(c)) runCatching {
            val (w, h) = size(m, id)
            if (Small.of(w, h) != null) return@runCatching // no seconds there
            m.partiallyUpdateAppWidget(id, RemoteViews(c.packageName, R.layout.work_widget).apply { setImageViewBitmap(R.id.work_signs, WorkArt.digits(c, w, h, t, true)) })
        }
    }

    /** Nobody sees the seconds while the screen is off. */
    private fun onceAwake(c: Context) = synchronized(this) {
        if (awake == null) awake = object : BroadcastReceiver() { override fun onReceive(x: Context, i: Intent) = refresh(c) }.also { c.registerReceiver(it, IntentFilter(Intent.ACTION_SCREEN_ON)) }
    }

    fun size(m: AppWidgetManager, id: Int): Pair<Float, Float> {
        val o = m.getAppWidgetOptions(id)
        val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 340
        val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 178
        return if (Small.of(w.toFloat(), h.toFloat()) != null) w.toFloat().coerceAtLeast(40f) to h.toFloat().coerceAtLeast(40f) else w.toFloat().coerceAtLeast(110f) to h.toFloat().coerceAtLeast(56f)
    }

    /** The whole widget. [live]: the signs come from us; otherwise Android's own clock runs in their place. */
    fun views(c: Context, w: Float, h: Float, v: WorkView, dark: Boolean, live: Boolean): RemoteViews {
        Small.of(w, h)?.let { return small(c, w, h, it, v, dark, live) }
        val r = RemoteViews(c.packageName, R.layout.work_widget); val g = WorkArt.geo(w, h); val d = c.resources.displayMetrics.density
        fun place(id: Int, l: Float, t: Float, rr: Float, b: Float) = r.setViewPadding(id, (l * d).roundToInt().coerceAtLeast(0), (t * d).roundToInt().coerceAtLeast(0), ((w - rr) * d).roundToInt().coerceAtLeast(0), ((h - b) * d).roundToInt().coerceAtLeast(0))
        val s = g.signs; val k = g.key; val gl = WorkArt.GLOW
        place(R.id.work_signs_place, s.left - gl, s.top - gl, s.right + gl, s.bottom + gl)
        place(R.id.work_key_place, k.left - 6f, k.top - 6f, k.right + 6f, k.bottom + 6f)
        r.setImageViewBitmap(R.id.work_base, WorkArt.base(c, w, h, v, dark))
        val own = v.on && !live
        r.setViewVisibility(R.id.work_clock, if (own) View.VISIBLE else View.GONE)
        r.setViewVisibility(R.id.work_signs, if (own) View.GONE else View.VISIBLE)
        r.setChronometer(R.id.work_clock, SystemClock.elapsedRealtime() - if (own) v.main else 0L, null, own)
        if (own) r.setTextViewTextSize(R.id.work_clock, TypedValue.COMPLEX_UNIT_DIP, minOf(s.height(), s.width() / 4.6f))
        else r.setImageViewBitmap(R.id.work_signs, WorkArt.digits(c, w, h, clock(v.main), v.on))
        r.setOnClickPendingIntent(R.id.work_root, PendingIntent.getActivity(c, 12, OpenScreen.intent(c, OpenScreen.WORK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        r.setOnClickPendingIntent(R.id.work_key, tap(c, !v.on))
        r.setContentDescription(R.id.work_root, "${v.words.lowercase()}, ${spoken(if (v.on) v.side else v.main)} today")
        r.setContentDescription(R.id.work_key, if (v.on) "Stop" else "Start")
        return r
    }

    /** The small ones are a key as a whole. Without [live] nobody moves the minutes, so there Android's own clock lies on the glass. */
    private fun small(c: Context, w: Float, h: Float, shape: Small.Shape, v: WorkView, dark: Boolean, live: Boolean): RemoteViews {
        val r = RemoteViews(c.packageName, R.layout.work_widget); val d = c.resources.displayMetrics.density; val own = v.on && !live && shape == Small.Shape.WIDE
        r.setImageViewBitmap(R.id.work_base, SmallArt.work(c, w, h, shape, v, dark, signs = !own))
        r.setViewPadding(R.id.work_key_place, 0, 0, 0, 0)
        r.setViewVisibility(R.id.work_signs, View.GONE); r.setViewVisibility(R.id.work_clock, if (own) View.VISIBLE else View.GONE)
        r.setChronometer(R.id.work_clock, SystemClock.elapsedRealtime() - if (own) v.main else 0L, null, own)
        if (own) {
            val g = Small.fit(shape, w, h).out(SmallArt.GLASS)
            r.setViewPadding(R.id.work_signs_place, (g.left * d).roundToInt(), (g.top * d).roundToInt(), ((w - g.right) * d).roundToInt(), ((h - g.bottom) * d).roundToInt())
            r.setTextViewTextSize(R.id.work_clock, TypedValue.COMPLEX_UNIT_DIP, g.width() / 5.4f)
        }
        val key = tap(c, !v.on)
        r.setOnClickPendingIntent(R.id.work_root, key); r.setOnClickPendingIntent(R.id.work_key, key)
        r.setContentDescription(R.id.work_key, "${if (v.on) "Stop" else "Start"} work, ${spoken(if (v.on) v.side else v.main)} today")
        return r
    }

    internal fun tap(c: Context, start: Boolean): PendingIntent = PendingIntent.getBroadcast(c, 0,
        Intent(c, WorkTap::class.java).setAction(if (start) WorkTap.START else WorkTap.STOP).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun pending(c: Context, code: Int) = PendingIntent.getBroadcast(c, code, Intent(c, WorkTick::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** 12: the question after three hours, also with the phone asleep. 13: the widget's next look, which never wakes the phone. */
    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java); val now = wall(); val w = WorkStore.load(c)
        val ask = WorkRules().askAt(w, now)
        if (ask != null) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ask + 1000, pending(c, 12)) else am.cancel(pending(c, 12))
        if (ids(c).isEmpty() && w.running == null) am.cancel(pending(c, 13))
        else am.setAndAllowWhileIdle(AlarmManager.RTC, minOf(if (w.running != null) now + 10 * 60_000L else Long.MAX_VALUE, StepTime.nextMidnight(now) + 2000), pending(c, 13))
    }

    private fun ask(c: Context, s: Sitting) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Work", NotificationManager.IMPORTANCE_LOW))
        val n = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_stat_work)
            .setContentTitle("Still working?").setContentText("The meter has been running since ${oclock(WorkRules().minutes(s.start))}.")
            .setContentIntent(PendingIntent.getActivity(c, 12, OpenScreen.intent(c, OpenScreen.WORK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .addAction(0, "Stop", tap(c, false)).setAutoCancel(true).build()
        runCatching { nm.notify(WorkLive.NOTE, n) } // quietly skipped if notifications are off
    }
}
