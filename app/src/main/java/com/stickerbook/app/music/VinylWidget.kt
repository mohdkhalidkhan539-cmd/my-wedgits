package com.stickerbook.app.music

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.stickerbook.app.R
import com.stickerbook.app.todo.isDark
import com.stickerbook.app.todo.widgetBuzz
import com.stickerbook.app.widget.Small
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

/**
 * The music on a record player. It isn't built with Glance like the others: the vinyl turns, the arm swings and the
 * records change with animations that the home screen runs by itself.
 *
 * Whatever we send, even a small partial update, Android hands the home screen the whole widget again. So the turning
 * part is a fixed piece of the layout (a ProgressBar, which simply goes on), and an arm or a record that has finished
 * moving is replaced by a still one: anything put in by an update starts again with every later update.
 */
class VinylWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = later { Vinyl.draw(c.applicationContext, afresh = true) }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = later { Vinyl.draw(c.applicationContext) }
    override fun onDeleted(c: Context, ids: IntArray) = ids.forEach { Vinyl.forget(c, it) }
}

/** A tap on the record. */
class VinylTap : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = later {
        widgetBuzz(c, firm = true)
        MusicHub.playPause(c.applicationContext)
    }
}

private fun BroadcastReceiver.later(block: suspend () -> Unit) {
    val r: BroadcastReceiver.PendingResult? = goAsync()
    MusicHub.scope.launch { try { block() } finally { r?.finish() } }
}

object Vinyl {
    /** What a widget shows now, so an update only moves what changed. [until]: when the arm has finished swinging. */
    private class Shown(val look: List<Any?>, val song: Track?, val cover: Bitmap?, val playing: Boolean, val q: Float, val until: Long)

    /** What a widget should show. */
    class Scene(val w: Float, val h: Float, val style: VinylArt.Style, val hour: Float, val song: Track?, val cover: Bitmap?, val blank: VinylArt.Blank, val playing: Boolean, val q: Float) {
        val look: List<Any?> get() = listOf(w, h, style, hour, blank, song?.live, song?.pkg)
    }

    /** How the last scene gives way to this one. */
    enum class Move { NONE, START, STOP, CHANGE }

    private const val SWING_MS = 900L // a little longer than the slowest arm in res/anim
    private const val CHANGE_MS = 2350L // the arm off, one record out, the next one down

    private val shown = HashMap<Int, Shown>()
    private val lock = Mutex()
    private val asked = AtomicInteger()
    @Volatile private var fresh = false

    private fun prefs(c: Context) = c.getSharedPreferences("vinyl", Context.MODE_PRIVATE)
    fun background(c: Context, id: Int): String = prefs(c).getString("bg_$id", "auto") ?: "auto"
    fun setBackground(c: Context, id: Int, v: String) = prefs(c).edit().putString("bg_$id", v).apply()
    fun forget(c: Context, id: Int) { prefs(c).edit().remove("bg_$id").apply() }
    fun style(c: Context, bg: String) = when (bg) {
        "none" -> VinylArt.Style.NONE
        "light" -> VinylArt.Style.LIGHT
        "dark" -> VinylArt.Style.DARK
        else -> if (isDark(c)) VinylArt.Style.DARK else VinylArt.Style.LIGHT
    }

    private fun ids(c: Context): IntArray =
        runCatching { AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, VinylWidget::class.java)) }.getOrNull() ?: IntArray(0)

    fun refresh(c: Context) { MusicHub.scope.launch { draw(c) } }

    /** Moves the white line and the needle along, only if a song is playing. */
    suspend fun tick(c: Context) { if (ids(c).isNotEmpty() && MusicStore.load(c)?.playing == true) draw(c) }

    /** Brings every Vinyl widget up to date. [afresh]: the home screen has just made them, so nothing is on show yet. */
    suspend fun draw(c: Context, afresh: Boolean = false) {
        if (afresh) fresh = true
        val turn = asked.incrementAndGet()
        lock.withLock {
            if (turn != asked.get()) return // a newer request is waiting: it will show the latest
            val ids = ids(c)
            if (fresh) { fresh = false; shown.clear() }
            shown.keys.retainAll(ids.toSet())
            val m = AppWidgetManager.getInstance(c)
            val awake = c.getSystemService(PowerManager::class.java).isInteractive
            // a new song's cover often comes a moment after its name: give it that moment before the record is changed
            if (awake && ids.any { i -> shown[i]?.let { o -> runCatching { scene(c, m, i) }.getOrNull()?.let { move(o.song, o.playing, it, true) } } == Move.CHANGE }) delay(400)
            var changing = false
            for (id in ids) runCatching {
                val s = scene(c, m, id); val old = shown[id]; val now = SystemClock.elapsedRealtime()
                if (Small.of(s.w, s.h, strip = true) != null) { // no arm that swings, no line that grows: only drawn when something changed
                    if (old == null || old.look != s.look || !same(old.cover, s.cover) || old.playing != s.playing || s.song != null && (old.song == null || !s.song.sameSong(old.song))) m.updateAppWidget(id, views(c, id, s, Move.NONE))
                    shown[id] = Shown(s.look, s.song, s.cover, s.playing, s.q, 0L)
                    return@runCatching
                }
                val move = move(old?.song, old?.playing ?: false, s, old != null && awake)
                if (move == Move.CHANGE) changing = true
                if (old != null && move == Move.NONE && now < old.until) return@runCatching // let the arm finish; the draw after it catches up
                if (old != null && move == Move.NONE && old.look == s.look && same(old.cover, s.cover) && old.playing == s.playing) {
                    if (old.q != s.q) m.partiallyUpdateAppWidget(id, moved(c, s, old.q))
                    shown[id] = Shown(old.look, s.song, old.cover, old.playing, s.q, 0L)
                } else {
                    m.updateAppWidget(id, views(c, id, s, move, old?.cover, old?.q ?: 0f))
                    val swing = move == Move.START || move == Move.STOP
                    if (swing) MusicHub.scope.launch { delay(SWING_MS + 50); draw(c) } // then lay the arm still
                    // after a move the whole widget is drawn once more. During a change nothing spins yet: the next round, below, starts it
                    shown[id] = Shown(if (move == Move.NONE) s.look else emptyList(), s.song, s.cover, s.playing && move != Move.CHANGE, s.q, if (swing) now + SWING_MS else 0L)
                }
            }.onFailure { Log.w("Music", "Vinyl update failed", it) }
            if (changing) delay(CHANGE_MS)
            changing
        }.let { if (it) draw(c) }
    }

    private fun same(a: Bitmap?, b: Bitmap?) = a === b || (a != null && b != null && a.sameAs(b))

    fun move(old: Track?, wasPlaying: Boolean, s: Scene, seen: Boolean): Move = when {
        !seen || s.song == null || old == null -> Move.NONE
        !s.song.sameSong(old) -> Move.CHANGE
        s.playing && !wasPlaying -> Move.START
        !s.playing && wasPlaying -> Move.STOP
        else -> Move.NONE
    }

    private fun scene(c: Context, m: AppWidgetManager, id: Int): Scene {
        val o = m.getAppWidgetOptions(id)
        val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 170
        val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 178
        val allowed = MusicStore.allowed(c)
        val t = if (allowed) MusicStore.load(c) else null
        return Scene(
            w.toFloat().coerceAtLeast(40f), h.toFloat().coerceAtLeast(40f), style(c, background(c, id)), VinylArt.hourStep(), t,
            if (t != null) MusicStore.cover(c) else null,
            if (!allowed) VinylArt.Blank.ALLOW else if (t == null) VinylArt.Blank.EMPTY else VinylArt.Blank.NOTE,
            t?.playing == true, t?.frac(SystemClock.elapsedRealtime()) ?: 0f,
        )
    }

    /** Only the white line and the needle. */
    private fun moved(c: Context, s: Scene, oldQ: Float) = RemoteViews(c.packageName, R.layout.vinyl_widget).apply {
        val px = VinylArt.scale(c, s.w, s.h)
        setImageViewBitmap(R.id.vinyl_record_img, VinylArt.pressed(c, px, s.q, s.cover, s.blank))
        // the arm creeps: only when it has moved enough to see
        val deg = VinylArt.playing(s.q)
        if (s.playing && (deg * 3).roundToInt() != (VinylArt.playing(oldQ) * 3).roundToInt()) setImageViewBitmap(R.id.vinyl_arm_img, VinylArt.arm(c, px, deg))
    }

    /** The whole widget. The old record is only needed for a change. */
    fun views(c: Context, id: Int, s: Scene, move: Move, oldCover: Bitmap? = null, oldQ: Float = 0f): RemoteViews {
        val pkg = c.packageName
        Small.of(s.w, s.h, strip = true)?.let { return small(c, s, it) }
        val v = RemoteViews(pkg, R.layout.vinyl_widget)
        val (k, ox, oy) = VinylArt.place(s.w, s.h)
        val d = c.resources.displayMetrics.density
        val px = VinylArt.scale(c, s.w, s.h)
        fun p(x: Float) = (x * d).roundToInt()

        // each piece's place, as the space around it
        v.setViewPadding(R.id.vinyl_record_place, p(ox + (VinylArt.CX - VinylArt.HALF) * k), p(oy + (VinylArt.CY - VinylArt.HALF) * k),
            p(s.w - ox - (VinylArt.CX + VinylArt.HALF) * k), p(s.h - oy - (VinylArt.CY + VinylArt.HALF) * k))
        val rim = p((VinylArt.HALF - VinylArt.RAD) * k)
        v.setViewPadding(R.id.vinyl_shine, rim, rim, rim, rim); v.setViewPadding(R.id.vinyl_spin, rim, rim, rim, rim)
        v.setViewPadding(R.id.vinyl_arm, p(ox), p(oy), p(s.w - ox - VinylArt.W * k), p(s.h - oy - VinylArt.H * k))

        fun put(place: Int, layout: Int, img: Int, b: Bitmap) = v.addView(place, RemoteViews(pkg, layout).apply { setImageViewBitmap(img, b) })
        listOf(R.id.vinyl_shine, R.id.vinyl_swap, R.id.vinyl_arm).forEach { v.removeAllViews(it) }
        v.setImageViewBitmap(R.id.vinyl_card, VinylArt.card(c, s.w, s.h, s.style, s.hour))

        val change = move == Move.CHANGE
        fun show(place: Int, on: Boolean) = v.setViewVisibility(place, if (on) View.VISIBLE else View.INVISIBLE)
        show(R.id.vinyl_record_img, !change)
        show(R.id.vinyl_spin, s.playing && !change) // starts turning from where the still one lies
        show(R.id.vinyl_shine, !s.playing && !change)
        // the same picture twice counts once towards Android's limit
        val record = VinylArt.pressed(c, px, if (change) 0f else s.q, s.cover, s.blank)
        v.setImageViewBitmap(R.id.vinyl_record_img, record)
        if (change) {
            put(R.id.vinyl_swap, R.layout.vinyl_swap_leave, R.id.vinyl_swap_img, VinylArt.pressed(c, px, oldQ, oldCover))
            put(R.id.vinyl_swap, R.layout.vinyl_swap_arrive, R.id.vinyl_swap_img, record)
        } else if (!s.playing) v.addView(R.id.vinyl_shine, RemoteViews(pkg, if (move == Move.STOP) R.layout.vinyl_shine_stop else R.layout.vinyl_shine_still))

        val down = s.playing && !change
        val arm = when {
            move == Move.START -> on(VinylArt.turn(s.q))
            move == Move.STOP -> off(VinylArt.turn(s.q))
            change -> off(VinylArt.turn(oldQ))
            else -> R.layout.vinyl_arm_still
        }
        put(R.id.vinyl_arm, arm, R.id.vinyl_arm_img, VinylArt.arm(c, px, if (down) VinylArt.playing(s.q) else VinylArt.parked))

        taps(c, v, s)
        return v
    }

    private fun small(c: Context, s: Scene, shape: Small.Shape): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.vinyl_small); val f = Small.fit(shape, s.w, s.h); val o = VinylArt.lying(shape); val d = c.resources.displayMetrics.density
        v.setImageViewBitmap(R.id.vinyl_card, VinylArt.smallCard(c, s.w, s.h, shape, s.style, s.hour))
        v.setImageViewBitmap(R.id.vinyl_record_img, VinylArt.smallRecord(c, s.w, s.h, shape, s.cover, s.playing))
        v.setImageViewBitmap(R.id.vinyl_arm_img, VinylArt.smallOver(c, s.w, s.h, shape, s.cover, s.blank, s.playing))
        // its place on the card, with room for its shadow; negative where it runs off
        val half = VinylArt.HALF * o.k; val r = f.out(RectF(o.x - half, o.y - half, o.x + half, o.y + half)); val k = f.card
        fun p(x: Float) = (x * d).roundToInt()
        v.setViewPadding(R.id.vinyl_record_place, p(r.left - k.left), p(r.top - k.top), p(k.right - r.right), p(k.bottom - r.bottom))
        val rim = p((VinylArt.HALF - VinylArt.RAD) * o.k * f.k); v.setViewPadding(R.id.vinyl_spin, rim, rim, rim, rim)
        v.setViewVisibility(R.id.vinyl_spin, if (s.playing) View.VISIBLE else View.INVISIBLE)
        taps(c, v, s)
        return v
    }

    /** The record plays and pauses, anywhere else opens the music app. */
    private fun taps(c: Context, v: RemoteViews, s: Scene) {
        val open = PendingIntent.getActivity(c, 0, Intent(c, OpenMusic::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        v.setOnClickPendingIntent(R.id.vinyl_root, open)
        v.setOnClickPendingIntent(R.id.vinyl_record, when {
            s.song == null -> open
            s.song.live -> PendingIntent.getBroadcast(c, 0, Intent(c, VinylTap::class.java).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            // the music app was closed: only opening it is sure to work, so do that and ask it to play
            else -> PendingIntent.getActivity(c, 1, Intent(c, OpenMusic::class.java).putExtra("play", true), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        })
        v.setContentDescription(R.id.vinyl_root, s.song?.let { "${it.title}, ${it.artist}" } ?: "Music")
        v.setContentDescription(R.id.vinyl_record, if (s.playing) "Pause" else "Play")
    }

    private fun on(deg: Int) = when (deg) { 8 -> R.layout.vinyl_arm_on_8; 13 -> R.layout.vinyl_arm_on_13; 18 -> R.layout.vinyl_arm_on_18; else -> R.layout.vinyl_arm_on_23 }
    private fun off(deg: Int) = when (deg) { 8 -> R.layout.vinyl_arm_off_8; 13 -> R.layout.vinyl_arm_off_13; 18 -> R.layout.vinyl_arm_off_18; else -> R.layout.vinyl_arm_off_23 }
}
