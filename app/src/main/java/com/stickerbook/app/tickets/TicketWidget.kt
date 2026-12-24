package com.stickerbook.app.tickets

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
import com.stickerbook.app.data.Library
import com.stickerbook.app.todo.isDark
import com.stickerbook.app.todo.widgetBuzz
import com.stickerbook.app.widget.Small
import com.stickerbook.app.widget.SmallArt
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt

/** A cinema ticket, poster and paper: a tap brings the next film, the round key opens the ticket box. */
class TicketWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = later { Pile.draw(c.applicationContext) }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = later { Pile.draw(c.applicationContext) }
}

class TicketTap : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = later { widgetBuzz(c, firm = false); com.stickerbook.app.tv.Tv.used(c, com.stickerbook.app.tv.Channel.TICKETS); Pile.next(c.applicationContext) }
}

private fun BroadcastReceiver.later(block: suspend () -> Unit) {
    val r: BroadcastReceiver.PendingResult? = goAsync()
    Pile.scope.launch { try { block() } finally { r?.finish() } }
}

object Pile {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> Log.w("Tickets", "Update failed", e) })
    private val lock = Mutex()
    private fun prefs(c: Context) = c.getSharedPreferences("tickets", Context.MODE_PRIVATE)
    private fun ids(c: Context): IntArray = runCatching { AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, TicketWidget::class.java)) }.getOrNull() ?: IntArray(0)

    /** Shows that were torn are tickets too, on the day of their last episode. They have no number: only movies are counted. */
    fun shows(k: Kept): List<Ticket> = Life().let { l -> k.shows.mapNotNull(l::whole).map { Ticket(it.poster, it.title, it.year, it.minutes, null, it.seen - 6 * 3_600_000L, "", 0, words = it.whole!!.words) } }
    /** Everything seen, the latest first. */
    suspend fun all(c: Context): List<Ticket> = (TicketRules().of(Library.load(c).stickers) + shows(TicketStore.load(c))).sortedByDescending { it.seen }

    /** The film turned up on the widget; a newer film than there was then takes its place. */
    fun top(c: Context, all: List<Ticket>): String? = prefs(c).let { p -> p.getString("top", null).takeIf { p.getString("newest", null) == all.firstOrNull()?.id } }

    suspend fun next(c: Context) {
        val all = all(c)
        prefs(c).edit().putString("top", TicketRules().next(all, top(c, all))).putString("newest", all.firstOrNull()?.id).commit()
        draw(c)
    }

    fun refresh(c: Context) { val a = c.applicationContext; if (ids(a).isNotEmpty()) scope.launch { draw(a) } }

    suspend fun draw(c: Context) = lock.withLock {
        val ids = ids(c); if (ids.isEmpty()) return@withLock
        val m = AppWidgetManager.getInstance(c); val all = all(c); val pile = TicketRules().pile(all, top(c, all))
        for (id in ids) runCatching {
            val o = m.getAppWidgetOptions(id)
            val w = (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 340).toFloat().coerceAtLeast(40f)
            val h = (o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 178).toFloat().coerceAtLeast(40f)
            m.updateAppWidget(id, views(c, w, h, pile, all.size, isDark(c)))
        }.onFailure { Log.w("Tickets", "Widget update failed", it) }
    }

    fun views(c: Context, w: Float, h: Float, pile: List<Ticket>, count: Int, dark: Boolean): RemoteViews {
        Small.of(w, h, strip = true)?.let { s ->
            val r = RemoteViews(c.packageName, R.layout.ticket_widget); val t = pile.firstOrNull()
            r.setImageViewBitmap(R.id.ticket_picture, SmallArt.ticket(c, w, h, s, t, dark))
            val box = PendingIntent.getActivity(c, 14, OpenScreen.intent(c, OpenScreen.TICKETS), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            // a larger one had tap areas of its own
            for (id in listOf(R.id.ticket_root, R.id.ticket_pile, R.id.ticket_key)) r.setOnClickPendingIntent(id, box)
            r.setContentDescription(R.id.ticket_root, t?.title ?: "No films yet")
            return r
        }
        val r = RemoteViews(c.packageName, R.layout.ticket_widget); val g = TicketArt.geo(w, h); val d = c.resources.displayMetrics.density
        fun place(id: Int, l: Float, t: Float, rr: Float, b: Float) = r.setViewPadding(id, (l * d).roundToInt().coerceAtLeast(0), (t * d).roundToInt().coerceAtLeast(0), ((w - rr) * d).roundToInt().coerceAtLeast(0), ((h - b) * d).roundToInt().coerceAtLeast(0))
        r.setImageViewBitmap(R.id.ticket_picture, TicketArt.widget(c, w, h, pile, dark))
        val p = g.card; val k = g.key; val more = (48f - k.width()) / 2 // easy to hit
        place(R.id.ticket_pile_place, p.left, p.top, p.right, p.bottom)
        place(R.id.ticket_key_place, k.left - more, k.top - more, k.right + more, k.bottom + more)
        val box = PendingIntent.getActivity(c, 14, OpenScreen.intent(c, OpenScreen.TICKETS), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        r.setOnClickPendingIntent(R.id.ticket_root, box); r.setOnClickPendingIntent(R.id.ticket_key, box)
        // with one film there is no next one
        r.setOnClickPendingIntent(R.id.ticket_pile, if (count < 2) box else PendingIntent.getBroadcast(c, 0, Intent(c, TicketTap::class.java).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        r.setContentDescription(R.id.ticket_pile, pile.firstOrNull()?.let { "${it.title}${if (count > 1) ", next ticket" else ""}" } ?: "No films yet")
        r.setContentDescription(R.id.ticket_key, "All tickets")
        return r
    }
}
