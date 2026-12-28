package com.stickerbook.app.voice

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.RectF
import android.os.Bundle
import android.os.PowerManager
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.R
import com.stickerbook.app.todo.isDark
import com.stickerbook.app.todo.widgetBuzz
import com.stickerbook.app.widget.Small
import com.stickerbook.app.work.wall
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/** A typewriter that writes what is said. Its keys start and stop it, its sheet opens the page. */
class TypeWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = later { Typer.draw(c.applicationContext) }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = later { Typer.draw(c.applicationContext) }
}

/** Stop, on the notification or by the widget's keys. If nothing is on any more, the widget was out of date. */
class TypeStop : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { if (i.action == TypeService.TAP) widgetBuzz(c, firm = true); later { if (Desk.live.value != null) Desk.stop(c.applicationContext) else Typer.draw(c.applicationContext) } }
}

/** Midnight ("today" is over), a restart, an update of the app. */
class TypeTick : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = later { Typer.draw(c.applicationContext) } }

private fun BroadcastReceiver.later(block: suspend () -> Unit) { val r: BroadcastReceiver.PendingResult? = goAsync(); Desk.scope.launch { try { block() } finally { r?.finish() } } }

object Typer {
    private const val READY = "TAP AND TALK"
    private val lock = Mutex()
    private fun ids(c: Context): IntArray = runCatching { AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, TypeWidget::class.java)) }.getOrNull() ?: IntArray(0)

    /** What it shows now, and the words on its plate. */
    fun look(c: Context): Pair<TypeArt.Look, String> {
        val live = Desk.live.value
        if (live != null) return TypeArt.Look(true, false, "", Latin.of(live.text.takeLast(600))) to Page.length(wall() - live.id)
        val all = PageStore.load(c); val p = all.firstOrNull(); val busy = Desk.busy.value != null && Desk.busy.value == p?.id
        if (p == null) return TypeArt.Look(false, false, "", "Tap the keys and talk.") to READY
        val today = Instant.ofEpochMilli(wall()).atZone(ZoneId.systemDefault()).toLocalDate()
        return if (busy) TypeArt.Look(false, true, "", p.said) to "ONE MOMENT" else TypeArt.Look(false, false, Page.moment(p.at, today), p.name.ifEmpty { "No words" }, p.short) to READY
    }

    private fun size(m: AppWidgetManager, id: Int): Pair<Float, Float> = m.getAppWidgetOptions(id).let { o ->
        (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 340).toFloat().coerceAtLeast(40f) to (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 178).toFloat().coerceAtLeast(40f)
    }

    suspend fun draw(c: Context) = lock.withLock {
        val ids = ids(c); midnight(c, ids.isNotEmpty()); if (ids.isEmpty()) return@withLock
        val m = AppWidgetManager.getInstance(c); val (l, sign) = look(c); val dark = isDark(c)
        for (id in ids) runCatching { val (w, h) = size(m, id); m.updateAppWidget(id, views(c, w, h, l, sign, dark)) }.onFailure { Log.w("Voice", "Widget update failed", it) }
    }

    /** Only the time, which is a small picture of its own. */
    private suspend fun second(c: Context) = lock.withLock {
        val m = AppWidgetManager.getInstance(c); val live = Desk.live.value ?: return@withLock
        for (id in ids(c)) runCatching { val (w, h) = size(m, id); if (small(w, h) == null) m.partiallyUpdateAppWidget(id, RemoteViews(c.packageName, R.layout.type_widget).also { sign(c, it, w, h, Page.length(wall() - live.id), true) }) }
    }

    /** While a talk is on: the seconds, and the new words every other second. */
    suspend fun run(c: Context) {
        var shown = ""; var n = 0; val on = c.getSystemService(PowerManager::class.java)
        while (true) {
            val l = Desk.live.value ?: break
            if (on.isInteractive && ids(c).isNotEmpty()) if (l.text != shown && n++ % 2 == 0) { shown = l.text; draw(c) } else second(c)
            delay(1000 - Math.floorMod(wall() - l.id, 1000L) + 5)
        }
    }

    private fun small(w: Float, h: Float) = Small.of(w, h, strip = true)
    private fun RemoteViews.place(c: Context, id: Int, w: Float, h: Float, a: RectF) { val d = c.resources.displayMetrics.density; setViewPadding(id, (a.left * d).roundToInt().coerceAtLeast(0), (a.top * d).roundToInt().coerceAtLeast(0), ((w - a.right) * d).roundToInt().coerceAtLeast(0), ((h - a.bottom) * d).roundToInt().coerceAtLeast(0)) }
    private fun sign(c: Context, r: RemoteViews, w: Float, h: Float, t: String, live: Boolean) { val (b, a) = TypeArt.sign(c, w, h, if (w < 300f && t == READY) "TALK" else t, live); r.setImageViewBitmap(R.id.type_sign, b); r.place(c, R.id.type_sign_place, w, h, a) }

    fun views(c: Context, w: Float, h: Float, l: TypeArt.Look, sign: String, dark: Boolean): RemoteViews {
        val r = RemoteViews(c.packageName, R.layout.type_widget); val s = small(w, h)
        r.setOnClickPendingIntent(R.id.type_root, talk(c, l.live)); r.setContentDescription(R.id.type_root, if (l.live) "Stop listening" else "Talk to the typewriter")
        r.setViewVisibility(R.id.type_sign_place, if (s == null) View.VISIBLE else View.GONE); r.setViewVisibility(R.id.type_paper_place, if (s == null) View.VISIBLE else View.GONE)
        if (s != null) { r.setImageViewBitmap(R.id.type_picture, TypeArt.small(c, w, h, s, l, dark)); return r }
        r.setImageViewBitmap(R.id.type_picture, TypeArt.widget(c, w, h, l, dark)); sign(c, r, w, h, sign, l.live)
        r.place(c, R.id.type_paper_place, w, h, TypeArt.geo(w, h).paper)
        r.setOnClickPendingIntent(R.id.type_paper, PendingIntent.getActivity(c, 32, OpenScreen.intent(c, OpenScreen.PAGES).putExtra(OpenScreen.LAST, true), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        r.setContentDescription(R.id.type_paper, if (l.live) "Open the typewriter" else "Open the page: ${l.text}")
        return r
    }

    /**
     * No screen opens, not even one that can't be seen: the phone shows that as an app opening and closing. Android lets a tap on a widget switch the microphone on
     * straight away. Only the first question for the microphone needs the app.
     */
    private fun talk(c: Context, live: Boolean): PendingIntent {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        return if (live) PendingIntent.getBroadcast(c, 31, Intent(c, TypeStop::class.java).setAction(TypeService.TAP).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), flags)
        else if (TypeService.allowed(c)) PendingIntent.getForegroundService(c, 31, Intent(c, TypeService::class.java).setAction(TypeService.TAP), flags)
        else PendingIntent.getActivity(c, 34, OpenScreen.intent(c, OpenScreen.PAGES).setAction("open.pages.speak").putExtra(OpenScreen.SPEAK, true), flags)
    }

    private fun midnight(c: Context, on: Boolean) = c.getSystemService(android.app.AlarmManager::class.java).run {
        val p = PendingIntent.getBroadcast(c, 19, Intent(c, TypeTick::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (on) setAndAllowWhileIdle(android.app.AlarmManager.RTC, com.stickerbook.app.steps.StepTime.nextMidnight(wall()) + 2_000L, p) else cancel(p)
    }
}
