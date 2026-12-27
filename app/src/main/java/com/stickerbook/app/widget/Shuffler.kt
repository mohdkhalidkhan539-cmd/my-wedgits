package com.stickerbook.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.stickerbook.app.data.Library
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Decides which sticker the widget shows, and when it changes:
 * every minute / 10 minutes / hour by an alarm, or on each unlock by a small service.
 */
object Shuffler {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default +
        // a widget that can't be redrawn once must not close the app
        CoroutineExceptionHandler { _, e -> Log.w("Shuffler", "Widget update failed", e) })
    private fun prefs(c: Context) = c.getSharedPreferences("widget", Context.MODE_PRIVATE)

    fun interval(c: Context): String = prefs(c).getString("interval", "10m") ?: "10m"
    fun source(c: Context): String = prefs(c).getString("source", "current") ?: "current"
    fun currentId(c: Context): String? = prefs(c).getString("current", null)

    fun setInterval(c: Context, v: String) { prefs(c).edit().putString("interval", v).apply() }
    fun setSource(c: Context, v: String) { prefs(c).edit().putString("source", v).apply() }
    /** "glass": the sticker on a clear glass tile; "none": floating on the wallpaper with a soft shadow */
    fun style(c: Context): String = prefs(c).getString("style", "glass") ?: "glass"
    fun setStyle(c: Context, v: String) { prefs(c).edit().putString("style", v).apply() }

    private fun millis(v: String) = when (v) { "1m" -> 60_000L; "10m" -> 600_000L; "1h" -> 3_600_000L; else -> 0L }

    private fun pending(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, 1, Intent(c, ShuffleReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Sets up the next change for the chosen interval. Safe to call often. */
    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        am.cancel(pending(c))
        val v = interval(c)
        if (v == "unlock") {
            runCatching { ContextCompat.startForegroundService(c, Intent(c, UnlockService::class.java)) }
            return
        }
        c.stopService(Intent(c, UnlockService::class.java))
        val ms = millis(v)
        if (ms > 0) am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + ms, pending(c))
    }

    suspend fun hasWidgets(c: Context): Boolean =
        runCatching { GlanceAppWidgetManager(c).getGlanceIds(StickerWidget::class.java).isNotEmpty() }.getOrDefault(false)

    /** What the widget picks from: the collection open in the app ("current"), All ("all"), or any collection by id. */
    private fun pool(c: Context, d: com.stickerbook.app.data.LibraryData) = when (val src = source(c)) {
        "current" -> d.inCurrent()
        else -> if (d.collections.any { it.id == src }) d.inCol(src) else d.inCurrent()
    }

    /** What is on today or tomorrow is shown by itself. */
    fun dated(c: Context, d: com.stickerbook.app.data.LibraryData) = com.stickerbook.app.dates.Dated.first(d, com.stickerbook.app.todo.TodoStore.load(c), java.time.LocalDateTime.now())

    /** Chooses a different sticker (no redraw). */
    suspend fun pick(c: Context): String? {
        val d = Library.readFresh(c)
        dated(c, d)?.let { s -> prefs(c).edit().putString("current", s.id).apply(); return s.id }
        val pool = pool(c, d)
        val now = currentId(c)
        val pick = pool.filter { it.id != now }.randomOrNull() ?: pool.firstOrNull()
        prefs(c).edit().putString("current", pick?.id).apply()
        return pick?.id
    }

    /** Picks a different sticker and redraws the widget. */
    suspend fun shuffle(c: Context) {
        pick(c)
        StickerWidget.refreshAll(c)
    }

    /** Light or dark has changed: every widget follows. */
    suspend fun redrawAll(c: Context) {
        StickerWidget.refreshAll(c)
        com.stickerbook.app.todo.TodoWidget.refreshAll(c); com.stickerbook.app.steps.StepsWidget.refreshAll(c); com.stickerbook.app.music.MusicWidget.refreshAll(c)
        com.stickerbook.app.spend.SpendWidget.refreshAll(c); com.stickerbook.app.work.Meter.draw(c); com.stickerbook.app.tickets.Pile.draw(c); com.stickerbook.app.film.Can.draw(c); com.stickerbook.app.tv.Tv.draw(c, true)
    }

    /** Called when stickers are added or removed: keep the widget showing something that exists. */
    suspend fun libraryChanged(c: Context) {
        val d = Library.readFresh(c)
        val pool = pool(c, d)
        val now = currentId(c)
        if (now == null || pool.none { it.id == now } || dated(c, d) != null) shuffle(c) else StickerWidget.refreshAll(c)
    }
}

class ShuffleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val done = goAsync()
        Shuffler.scope.launch {
            try {
                if (Shuffler.hasWidgets(context)) {
                    Shuffler.schedule(context) // first, so one failed redraw doesn't stop the changes
                    Shuffler.shuffle(context)
                }
            } finally { done.finish() }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val done = goAsync()
        Shuffler.scope.launch {
            try { if (Shuffler.hasWidgets(context)) Shuffler.schedule(context) } finally { done.finish() }
        }
    }
}
