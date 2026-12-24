package com.stickerbook.app.film

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.RemoteViews
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.R
import com.stickerbook.app.steps.StepTime
import com.stickerbook.app.todo.isDark
import com.stickerbook.app.widget.Small
import com.stickerbook.app.widget.SmallArt
import com.stickerbook.app.work.wall
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToInt

/** A film can with the last days hanging out of it: the red plus takes today's photo, anywhere else opens the film. */
class FilmWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = later { Can.schedule(c.applicationContext); Can.draw(c.applicationContext) }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = later { Can.draw(c.applicationContext) }
    override fun onDisabled(c: Context) = Can.schedule(c)
}

/** At midnight a new frame comes out of the can; also after a restart or an update of the app. */
class FilmTick : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = later { Can.schedule(c.applicationContext); Can.draw(c.applicationContext) }
}

private fun BroadcastReceiver.later(block: suspend () -> Unit) {
    val r: BroadcastReceiver.PendingResult? = goAsync()
    Can.scope.launch { try { block() } finally { r?.finish() } }
}

object Can {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> Log.w("Film", "Update failed", e) })
    private val lock = Mutex()
    private fun ids(c: Context): IntArray = runCatching { AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, FilmWidget::class.java)) }.getOrNull() ?: IntArray(0)

    fun now(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(wall()), ZoneId.systemDefault())
    fun rules(c: Context, today: LocalDate = now().toLocalDate()) = FilmRules(FilmStore.load(c), today)

    suspend fun draw(c: Context) = lock.withLock {
        val ids = ids(c); if (ids.isEmpty()) return@withLock
        val m = AppWidgetManager.getInstance(c); val rules = rules(c)
        for (id in ids) runCatching {
            val o = m.getAppWidgetOptions(id)
            val w = (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 340).toFloat().coerceAtLeast(40f)
            val h = (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 178).toFloat().coerceAtLeast(40f)
            m.updateAppWidget(id, views(c, w, h, rules, isDark(c)))
        }.onFailure { Log.w("Film", "Widget update failed", it) }
    }

    fun views(c: Context, w: Float, h: Float, rules: FilmRules, dark: Boolean): RemoteViews {
        Small.of(w, h, strip = true)?.let { s ->
            val r = RemoteViews(c.packageName, R.layout.film_widget)
            r.setImageViewBitmap(R.id.film_picture, SmallArt.film(c, w, h, s, rules, dark))
            val roll = PendingIntent.getActivity(c, 16, OpenScreen.intent(c, OpenScreen.ROLL), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            r.setOnClickPendingIntent(R.id.film_root, roll); r.setOnClickPendingIntent(R.id.film_today, roll)
            r.setContentDescription(R.id.film_root, "Film roll, ${rules.today.dayOfMonth} ${FilmArt.month(rules.today)}")
            return r
        }
        val r = RemoteViews(c.packageName, R.layout.film_widget); val t = FilmArt.geo(w, h).today; val d = c.resources.displayMetrics.density; val empty = rules.frame(rules.today) == Frame.EMPTY
        r.setImageViewBitmap(R.id.film_picture, FilmArt.widget(c, w, h, rules, dark))
        r.setViewPadding(R.id.film_today_place, (t.left * d).roundToInt(), (t.top * d).roundToInt(), ((w - t.right) * d).roundToInt().coerceAtLeast(0), ((h - t.bottom) * d).roundToInt().coerceAtLeast(0))
        fun open(code: Int, i: Intent) = PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val roll = open(16, OpenScreen.intent(c, OpenScreen.ROLL))
        r.setOnClickPendingIntent(R.id.film_root, roll)
        r.setOnClickPendingIntent(R.id.film_today, if (empty) open(17, OpenScreen.intent(c, OpenScreen.ROLL).setAction("open.roll.shoot").putExtra(OpenScreen.SHOOT, true)) else roll)
        r.setContentDescription(R.id.film_root, "Film roll, ${rules.today.dayOfMonth} ${FilmArt.month(rules.today)}"); r.setContentDescription(R.id.film_today, if (empty) "Add today's photo" else "Today's photo")
        return r
    }

    private fun pending(c: Context) = PendingIntent.getBroadcast(c, 16, Intent(c, FilmTick::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    fun schedule(c: Context) = c.getSystemService(AlarmManager::class.java).run { if (ids(c).isEmpty()) cancel(pending(c)) else setAndAllowWhileIdle(AlarmManager.RTC, StepTime.nextMidnight(wall()) + 1_000L, pending(c)) }
}
