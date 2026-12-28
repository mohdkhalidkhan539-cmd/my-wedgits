package com.stickerbook.app.tv

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.stickerbook.app.R
import com.stickerbook.app.data.Library
import com.stickerbook.app.film.Can
import com.stickerbook.app.music.MusicStore
import com.stickerbook.app.spend.Rules
import com.stickerbook.app.spend.SpendStore
import com.stickerbook.app.steps.StepStatus
import com.stickerbook.app.steps.StepStore
import com.stickerbook.app.tickets.TicketRules
import com.stickerbook.app.todo.Lists
import com.stickerbook.app.todo.TodoStore
import com.stickerbook.app.todo.isDark
import com.stickerbook.app.todo.widgetBuzz
import com.stickerbook.app.voice.Desk
import com.stickerbook.app.voice.PageStore
import com.stickerbook.app.work.WorkRules
import com.stickerbook.app.work.WorkStore
import com.stickerbook.app.work.wall
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt

/** The pixel man's little TV: tap him and he answers, tap the knob for the next channel. It has no screen of its own in the app. */
class TvWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = later { Tv.schedule(c.applicationContext); Tv.draw(c.applicationContext, true) }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = later { Tv.draw(c.applicationContext, true) }
    override fun onDisabled(c: Context) = Tv.schedule(c)
}

class TvTap : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = later { widgetBuzz(c, firm = i.action == KNOB); if (i.action == KNOB) Tv.turn(c.applicationContext) else Tv.poke(c.applicationContext) }
    companion object { const val KNOB = "tv.knob"; const val HIM = "tv.him" }
}

class TvTick : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = later { Tv.schedule(c.applicationContext); StepStore.sample(c); Tv.draw(c.applicationContext) }
}

private fun BroadcastReceiver.later(block: suspend () -> Unit) {
    val r: BroadcastReceiver.PendingResult? = goAsync()
    Tv.scope.launch { try { block() } finally { r?.finish() } }
}

object Tv {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> Log.w("Tv", "Update failed", e) })
    /** how long he answers a tap */
    private const val ANSWER = 8_000L
    private val lock = Mutex()
    private var drawn: Any? = null
    private var back: Job? = null
    private fun prefs(c: Context) = c.getSharedPreferences("tv", Context.MODE_PRIVATE)
    private fun ids(c: Context): IntArray = runCatching { AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, TvWidget::class.java)) }.getOrNull() ?: IntArray(0)

    /** Everything he knows, read from what the other widgets keep. */
    suspend fun life(c: Context): Life {
        val now = wall(); val zone = ZoneId.systemDefault(); val t = Instant.ofEpochMilli(now).atZone(zone); val today = t.toLocalDate()
        val w = WorkStore.load(c); val r = WorkRules(); val run = w.running
        val lib = Library.load(c); val films = TicketRules().of(lib.stickers); val things = lib.stickers.filter { !it.isGroup && lib.shows(it) }
        val list = TodoStore.load(c).filter { it.list == Lists.TODAY }; val m = SpendStore.load(c); val counts = StepStore.status(c) == StepStatus.OK
        val film = Can.rules(c, today)
        return Life(
            now, t.hour, t.minute, MusicStore.allowed(c), run?.let { r.length(it, now) }, if (run != null) null else w.sittings.mapNotNull { it.end }.maxOrNull()?.let { now - it }?.takeIf { it >= 0 },
            MusicStore.allowed(c) && MusicStore.load(c)?.playing == true, if (counts) StepStore.steps(c) else 0, if (counts) StepStore.goal(c) else 0,
            Rules.dayTotal(m.spends, today), Mind.costly(m, today), list.size, list.count { it.done },
            films.size, films.maxOfOrNull { it.seen } ?: 0L, things.size, things.maxOfOrNull { it.t } ?: 0L,
            film.taken(YearMonth.from(today)), today.lengthOfMonth(), film.shot(today) != null, film.shot(today)?.at ?: 0L,
            pages = PageStore.load(c).size, listening = Desk.live.value != null,
        )
    }

    private fun news(c: Context) = prefs(c).run { News(getString("day", "") ?: "", getLong("tasksAt", 0), getLong("goalAt", 0), getLong("costAt", 0)) }

    suspend fun show(c: Context): Show {
        val l = life(c); val p = prefs(c); val old = news(c)
        val n = Mind.notice(old, l, Instant.ofEpochMilli(l.now).atZone(ZoneId.systemDefault()).toLocalDate().toString())
        if (n != old) p.edit().putString("day", n.day).putLong("tasksAt", n.tasksAt).putLong("goalAt", n.goalAt).putLong("costAt", n.costAt).apply()
        return Mind.show(l, n, p.getString("channel", null)?.let { s -> Channel.entries.find { it.name == s } }, p.getLong("channelAt", 0), if (l.now - p.getLong("pokeAt", 0) in 0 until ANSWER) p.getInt("pokes", 0) else 0,
            p.getString("used", null)?.let { s -> Channel.entries.find { it.name == s } }, p.getLong("usedAt", 0))
    }

    /** One of the other widgets was tapped, or music began: that is what he turns to. */
    fun used(c: Context, what: Channel) { prefs(c).edit().putString("used", what.name).putLong("usedAt", wall()).apply(); look(c) }

    suspend fun turn(c: Context) {
        val now = show(c).channel
        prefs(c).edit().putString("channel", now.next().name).putLong("channelAt", wall()).remove("pokeAt").commit()
        draw(c); again(c, Mind.CHOSEN)
    }

    suspend fun poke(c: Context) {
        val p = prefs(c); val now = wall(); val n = if (now - p.getLong("pokeAt", 0) in 0..ANSWER * 2) p.getInt("pokes", 0) + 1 else 1
        p.edit().putInt("pokes", n).putLong("pokeAt", now).commit()
        draw(c); again(c, ANSWER)
    }

    /** Looks once more when the answer, or the chosen channel, is over. */
    private fun again(c: Context, after: Long) {
        synchronized(this) { back?.cancel(); back = scope.launch { delay(after + 200); draw(c); if (after < Mind.CHOSEN) { delay(Mind.CHOSEN); draw(c) } } }
        alarm(c, wall() + after + 1000, 15) // in case Android puts the app to sleep before
    }

    /** Something changed in one of the other widgets, or a minute went by. */
    fun look(c: Context) { val a = c.applicationContext; if (ids(a).isNotEmpty() && a.getSystemService(PowerManager::class.java).isInteractive) scope.launch { draw(a) } }

    suspend fun draw(c: Context, all: Boolean = false) = lock.withLock {
        val ids = ids(c); if (ids.isEmpty()) return@withLock
        val m = AppWidgetManager.getInstance(c); val s = show(c); val dark = isDark(c); val key = listOf(s, dark, ids.toList())
        if (!all && key == drawn) return@withLock
        for (id in ids) runCatching {
            val o = m.getAppWidgetOptions(id)
            val w = (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 340).toFloat().coerceAtLeast(40f)
            val h = (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 178).toFloat().coerceAtLeast(40f)
            m.updateAppWidget(id, views(c, w, h, s, dark)); drawn = key
        }.onFailure { Log.w("Tv", "Widget update failed", it) }
    }

    fun views(c: Context, w: Float, h: Float, s: Show, dark: Boolean): RemoteViews {
        val r = RemoteViews(c.packageName, R.layout.tv_widget); val g = TvArt.geo(w, h); val d = c.resources.displayMetrics.density
        fun place(id: Int, l: Float, t: Float, rr: Float, b: Float) = r.setViewPadding(id, (l * d).roundToInt().coerceAtLeast(0), (t * d).roundToInt().coerceAtLeast(0), ((w - rr) * d).roundToInt().coerceAtLeast(0), ((h - b) * d).roundToInt().coerceAtLeast(0))
        r.setImageViewBitmap(R.id.tv_picture, TvArt.whole(c, w, h, s, dark)); r.setImageViewBitmap(R.id.tv_other, TvArt.other(c, w, h, s))
        place(R.id.tv_screen_place, g.tube.left, g.tube.top, g.tube.right, g.tube.bottom)
        r.setOnClickPendingIntent(R.id.tv_screen, tap(c, TvTap.HIM)); r.setContentDescription(R.id.tv_screen, "${s.say}. ${s.osd.lowercase()}")
        val k = g.side
        r.setViewVisibility(R.id.tv_knob_place, if (k == null) View.GONE else View.VISIBLE)
        if (k != null) { place(R.id.tv_knob_place, k.left - 6, k.top - 6, k.right + 6, k.bottom + 6); r.setOnClickPendingIntent(R.id.tv_knob, tap(c, TvTap.KNOB)); r.setContentDescription(R.id.tv_knob, "Next channel") }
        return r
    }

    private fun tap(c: Context, what: String) = PendingIntent.getBroadcast(c, 0, Intent(c, TvTap::class.java).setAction(what).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun pending(c: Context, code: Int) = PendingIntent.getBroadcast(c, code, Intent(c, TvTick::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun alarm(c: Context, at: Long, code: Int) = c.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC, at, pending(c, code))

    /** Every ten minutes, without waking the phone. */
    fun schedule(c: Context) { if (ids(c).isEmpty()) c.getSystemService(AlarmManager::class.java).run { cancel(pending(c, 14)); cancel(pending(c, 15)) } else alarm(c, wall() + 10 * 60_000L, 14) }
}
