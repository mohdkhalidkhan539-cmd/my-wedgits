package com.stickerbook.app.music

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.util.Log
import android.view.KeyEvent
import com.stickerbook.app.widget.Shuffler
import com.stickerbook.app.work.Meter
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Android only lets an app see what other apps are playing if it has notification access, so this service exists to
 * hold that. It never looks at notifications: the manifest asks Android (12 and up) not to hand any over.
 */
class MusicListener : NotificationListenerService() {
    private val screenOn = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { MusicHub.redraw(applicationContext) }
    }
    private var on = false
    private var night = 0

    override fun onListenerConnected() {
        if (!on) { registerReceiver(screenOn, IntentFilter(Intent.ACTION_SCREEN_ON)); on = true }
        night = resources.configuration.uiMode
        MusicHub.start(applicationContext)
        Meter.refresh(applicationContext) // Android has just started the app again: the meter's seconds go on
    }

    override fun onListenerDisconnected() {
        end()
        if (MusicStore.allowed(this)) requestRebind(MusicStore.component(this))
    }

    override fun onDestroy() { end(); super.onDestroy() }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (newConfig.uiMode != night) { night = newConfig.uiMode; MusicHub.scope.launch { Shuffler.redrawAll(applicationContext) } } // light / dark
    }

    private fun end() {
        if (on) { runCatching { unregisterReceiver(screenOn) }; on = false }
        MusicHub.stop(applicationContext)
    }
}

/** Follows every app's player and keeps [MusicStore] and the widgets up to date. */
object MusicHub {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> Log.w("Music", "Update failed", e) })
    private val main = Handler(Looper.getMainLooper())
    private val lock = Mutex()

    // touched on the main thread only
    private var following: List<Pair<MediaController, MediaController.Callback>> = emptyList()
    private var sessions: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private var job: Job? = null
    private var ticker: Job? = null
    /** the song or its cover may have changed, not just play / pause */
    @Volatile private var songDirty = false
    @Volatile private var stoppedAt = -5_001L

    private fun manager(c: Context) = c.getSystemService(MediaSessionManager::class.java)
    private fun active(c: Context): List<MediaController> =
        runCatching { manager(c).getActiveSessions(MusicStore.component(c)) }.getOrDefault(emptyList())

    fun start(c: Context) = main.post {
        if (sessions == null) {
            val l = MediaSessionManager.OnActiveSessionsChangedListener { follow(c, it ?: emptyList()) }
            runCatching { manager(c).addOnActiveSessionsChangedListener(l, MusicStore.component(c), main); sessions = l }
        }
        follow(c, active(c))
        ticker?.cancel()
        // moves the ring along while a song plays and the screen is on; otherwise just the day's tint now and then
        ticker = scope.launch {
            val power = c.getSystemService(PowerManager::class.java)
            var idle = 0
            while (true) {
                // the white line on the record is seen growing, so it moves more often than the ring
                repeat(4) { delay(3_000); if (power.isInteractive) Vinyl.tick(c) }
                idle++
                com.stickerbook.app.tv.Tv.look(c) // his clock
                if (power.isInteractive && (MusicStore.load(c)?.playing == true || idle >= 60)) { idle = 0; MusicWidget.refreshAll(c) }
            }
        }
    }

    fun stop(c: Context) = main.post {
        sessions?.let { l -> runCatching { manager(c).removeOnActiveSessionsChangedListener(l) } }
        sessions = null
        following.forEach { (m, cb) -> runCatching { m.unregisterCallback(cb) } }
        following = emptyList()
        ticker?.cancel(); ticker = null
        redraw(c)
    }

    fun redraw(c: Context) { scope.launch { MusicWidget.refreshAll(c) } }

    private fun follow(c: Context, list: List<MediaController>) {
        following.forEach { (m, cb) -> runCatching { m.unregisterCallback(cb) } }
        following = list.map { m ->
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = changed(c, false)
                override fun onMetadataChanged(metadata: MediaMetadata?) = changed(c, true)
                override fun onSessionDestroyed() = changed(c, false)
            }
            runCatching { m.registerCallback(cb, main) }
            m to cb
        }
        changed(c, true)
    }

    /** Players send several updates for one change: wait a moment, then look once. */
    private fun changed(c: Context, song: Boolean) {
        if (song) songDirty = true
        job?.cancel()
        job = scope.launch {
            delay(150)
            // from here on it must finish: cut off between saving and drawing, the widget would keep the old button
            withContext(NonCancellable) { look(c) }
        }
    }

    private suspend fun look(c: Context) {
        val redraw = lock.withLock {
            val old = MusicStore.load(c)
            val list = active(c)
            val m = list.firstOrNull { playing(it.playbackState) }
                ?: list.firstOrNull { it.packageName == old?.pkg && it.metadata != null }
                ?: (if (old == null) list.firstOrNull { !titleOf(it.metadata).isNullOrBlank() } else null)
            if (m == null) {
                // the app was closed: keep its last song, stopped where it was
                if (old == null || (!old.playing && !old.live)) return@withLock false
                val now = SystemClock.elapsedRealtime()
                MusicStore.save(c, old.turned(false, now).copy(live = false))
                return@withLock true
            }
            val meta = m.metadata
            val new = track(c, m, meta)
            val song = !new.sameSong(old)
            var cover = false
            if (song || songDirty) {
                songDirty = false
                val art = art(c, meta)
                // some players send the cover a moment after the song: never keep the last song's cover meanwhile
                if (art != null || song) { MusicStore.saveCover(c, art); cover = true }
            }
            MusicStore.save(c, new)
            val now = SystemClock.elapsedRealtime()
            if (old?.playing == true && !new.playing) stoppedAt = now
            // between two songs some players stop for a moment: that is no new start
            if (new.playing && old?.playing != true && now - stoppedAt > 5_000) com.stickerbook.app.tv.Tv.used(c, com.stickerbook.app.tv.Channel.MUSIC)
            song || cover || new.playing != old?.playing || !old.live || new.dur != old.dur || abs(new.posNow(now) - old.posNow(now)) > 3000
        }
        if (redraw) MusicWidget.refreshAll(c)
    }

    fun playing(s: PlaybackState?): Boolean = when (s?.state) {
        PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING, PlaybackState.STATE_FAST_FORWARDING,
        PlaybackState.STATE_REWINDING, PlaybackState.STATE_SKIPPING_TO_NEXT, PlaybackState.STATE_SKIPPING_TO_PREVIOUS -> true
        else -> false
    }

    private fun text(m: MediaMetadata?, vararg keys: String): String? =
        keys.firstNotNullOfOrNull { k -> m?.getText(k)?.toString()?.trim()?.ifEmpty { null } }

    private fun titleOf(m: MediaMetadata?) = text(m, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE)

    private fun track(c: Context, m: MediaController, meta: MediaMetadata?): Track {
        val st = m.playbackState
        val app = MusicApps.label(c, m.packageName)
        val now = SystemClock.elapsedRealtime()
        val moving = st?.state == PlaybackState.STATE_PLAYING
        val at = st?.lastPositionUpdateTime?.takeIf { it in 1..now } ?: now
        val speed = st?.playbackSpeed?.takeIf { it > 0f } ?: 1f
        val pos = (st?.position ?: 0L).coerceAtLeast(0L) + if (moving) ((now - at) * speed).toLong() else 0L
        return Track(
            m.packageName, titleOf(meta) ?: app,
            text(meta, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, MediaMetadata.METADATA_KEY_AUTHOR) ?: app,
            playing(st), pos, now, meta?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L, speed, live = true,
        )
    }

    private fun art(c: Context, m: MediaMetadata?): Bitmap? {
        if (m == null) return null
        // players often send a small copy beside the real one: take the largest
        listOf(MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            .mapNotNull { m.getBitmap(it) }.maxByOrNull { minOf(it.width, it.height) }?.let { return it }
        val uri = text(m, MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI) ?: return null
        if (!uri.startsWith("content:")) return null
        return runCatching {
            val u = Uri.parse(uri)
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            c.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o) }
            var s = 1; while (minOf(o.outWidth, o.outHeight) / (s * 2) >= 640) s *= 2
            c.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }
        }.getOrNull()
    }

    /** Asks the app that played last to play, even if its player is gone. */
    fun playKey(c: Context) {
        val am = c.getSystemService(AudioManager::class.java)
        press(KeyEvent.KEYCODE_MEDIA_PLAY) { am.dispatchMediaKeyEvent(it) }
    }

    private fun press(code: Int, send: (KeyEvent) -> Unit) {
        send(KeyEvent(KeyEvent.ACTION_DOWN, code)); send(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    /** The button: pauses what's playing, else carries on with the last song. */
    suspend fun playPause(c: Context) {
        com.stickerbook.app.tv.Tv.used(c, com.stickerbook.app.tv.Channel.MUSIC)
        val old = MusicStore.load(c)
        val list = active(c)
        val m = list.firstOrNull { playing(it.playbackState) } ?: list.firstOrNull { it.packageName == old?.pkg }
        val on = !playing(m?.playbackState)
        // turn the button over at once, so the press is seen; the app's own answer corrects it below
        if (old != null) lock.withLock { MusicStore.save(c, old.turned(on, SystemClock.elapsedRealtime())) }
        if (m == null) playKey(c) else if (on) m.transportControls.play() else m.transportControls.pause()
        MusicWidget.refreshAll(c)
        if (m != null && !settled(m, on)) {
            // some apps only listen to a headset's buttons
            press(if (on) KeyEvent.KEYCODE_MEDIA_PLAY else KeyEvent.KEYCODE_MEDIA_PAUSE) { m.dispatchMediaButtonEvent(it) }
            settled(m, on)
        } else if (m == null) delay(1500)
        look(c)
        MusicWidget.refreshAll(c)
    }

    /** Waits up to a second for the app to do as asked. */
    private suspend fun settled(m: MediaController, on: Boolean): Boolean {
        repeat(10) { if (playing(m.playbackState) == on) return true; delay(100) }
        return playing(m.playbackState) == on
    }
}
