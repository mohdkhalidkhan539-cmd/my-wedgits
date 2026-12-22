package com.stickerbook.app.music

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.SystemClock
import java.io.File
import kotlin.math.min

/** What is playing, or what played last. [live]: its player is still there to take a command. Times are in ms; [posAt] is the phone's uptime clock when [pos] was right. */
data class Track(
    val pkg: String, val title: String, val artist: String, val playing: Boolean,
    val pos: Long = 0L, val posAt: Long = 0L, val dur: Long = 0L, val speed: Float = 1f, val live: Boolean = false,
) {
    /** The same song in the same app. */
    fun sameSong(o: Track?) = o != null && o.pkg == pkg && o.title == title && o.artist == artist

    fun posNow(now: Long): Long {
        val p = if (playing && now > posAt) pos + ((now - posAt) * speed).toLong() else pos
        return if (dur > 0) p.coerceIn(0L, dur) else p.coerceAtLeast(0L)
    }

    /** The same song, now playing or stopped, from where it is. */
    fun turned(on: Boolean, now: Long) = copy(playing = on, pos = posNow(now), posAt = now)

    /** How far the song is, 0..1; null when it has no length (radio, a live stream). */
    fun frac(now: Long): Float? = if (dur > 0) posNow(now).toFloat() / dur else null
}

/** The last song, kept on the phone so the widget still shows it after the music app is closed. */
object MusicStore {
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("music", Context.MODE_PRIVATE)
    private fun coverFile(c: Context) = File(c.filesDir, "music_cover.png")
    @Volatile private var cover: Bitmap? = null
    @Volatile private var coverRead = false

    fun component(c: Context) = ComponentName(c, MusicListener::class.java)

    fun allowed(c: Context): Boolean =
        c.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(component(c))

    fun load(c: Context): Track? {
        val s = p(c)
        val pkg = s.getString("pkg", null) ?: return null
        val at = s.getLong("posAt", 0L)
        return Track(
            pkg, s.getString("title", "") ?: "", s.getString("artist", "") ?: "",
            s.getBoolean("playing", false) && at <= SystemClock.elapsedRealtime(), // the phone restarted since
            s.getLong("pos", 0L), at, s.getLong("dur", 0L), s.getFloat("speed", 1f),
            s.getBoolean("live", false) && at <= SystemClock.elapsedRealtime(),
        )
    }

    fun save(c: Context, t: Track) {
        p(c).edit().putString("pkg", t.pkg).putString("title", t.title).putString("artist", t.artist).putBoolean("playing", t.playing)
            .putLong("pos", t.pos).putLong("posAt", t.posAt).putLong("dur", t.dur).putFloat("speed", t.speed).putBoolean("live", t.live).apply()
    }

    fun cover(c: Context): Bitmap? {
        if (!coverRead) {
            cover = runCatching { coverFile(c).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) } }.getOrNull()
            coverRead = true
        }
        return cover
    }

    /** Keeps the middle square of the cover, small enough for a widget. */
    fun saveCover(c: Context, b: Bitmap?) {
        val f = coverFile(c)
        if (b == null) { cover = null; coverRead = true; f.delete(); return }
        val soft = if (b.config == Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888, false) ?: return else b
        val side = min(soft.width, soft.height)
        val x = (soft.width - side) / 2; val y = (soft.height - side) / 2
        val out = min(side, 400).coerceAtLeast(1)
        val sq = Bitmap.createBitmap(out, out, Bitmap.Config.ARGB_8888)
        Canvas(sq).drawBitmap(soft, Rect(x, y, x + side, y + side), Rect(0, 0, out, out), Paint(Paint.FILTER_BITMAP_FLAG))
        cover = sq; coverRead = true
        runCatching { f.outputStream().use { sq.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
}
