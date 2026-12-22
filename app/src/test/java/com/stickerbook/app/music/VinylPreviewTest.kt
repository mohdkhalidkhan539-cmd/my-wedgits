package com.stickerbook.app.music

import android.app.Activity
import android.app.Application
import android.app.NotificationManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import com.stickerbook.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import kotlin.math.abs
import kotlin.math.hypot

/** Builds the real Vinyl widget as the home screen would, draws it, runs its animations and presses it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w900dp-h900dp-xhdpi")
class VinylPreviewTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val d get() = app.resources.displayMetrics.density
    private val song = Track("com.example.player", "Song", "Artist", true, dur = 100_000, live = true)

    private fun cover(a: Int, b: Int) = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).also {
        val c = Canvas(it); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(a); c.drawCircle(190f, 100f, 60f, p.apply { color = b }); c.drawRect(0f, 200f, 300f, 300f, p)
    }
    private val one = cover(0xFF1F4E5F.toInt(), 0xFFF2A65A.toInt())
    private val two = cover(0xFF5B2A4E.toInt(), 0xFFF0C04C.toInt())

    private fun scene(w: Float = 170f, h: Float = 178f, style: VinylArt.Style = VinylArt.Style.LIGHT, t: Track? = song, q: Float = .45f, blank: VinylArt.Blank = VinylArt.Blank.NOTE, cover: Bitmap? = one) =
        Vinyl.Scene(w, h, style, 11f, t, if (t == null) null else cover, blank, t?.playing == true, q)

    /** Puts the widget on a screen, at its size. */
    private fun show(s: Vinyl.Scene, move: Vinyl.Move = Vinyl.Move.NONE, oldQ: Float = 0f): View {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = FrameLayout(a)
        val v = Vinyl.views(app, 1, s, move, 0f, one, oldQ).apply(a, root)
        root.addView(v, FrameLayout.LayoutParams((s.w * d).toInt(), (s.h * d).toInt()))
        a.setContentView(root)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals((s.w * d).toInt(), v.width)
        return v
    }

    /** One frame: a view's animations go by the time its window says the frame was drawn. */
    private fun frame(v: View): Bitmap {
        val info = View::class.java.getDeclaredField("mAttachInfo").apply { isAccessible = true }.get(v)!!
        info.javaClass.getDeclaredField("mDrawingTime").apply { isAccessible = true }.setLong(info, android.os.SystemClock.uptimeMillis())
        return Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
    }
    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun sheet(name: String, rows: List<List<Bitmap>>) {
        val g = (10 * d).toInt()
        val out = Bitmap.createBitmap(rows.maxOf { r -> r.sumOf { it.width + g } } + g, rows.sumOf { r -> r.maxOf { it.height } + g } + g, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); c.drawColor(0xFF5B6FA8.toInt())
        var y = g
        rows.forEach { r -> var x = g; r.forEach { c.drawBitmap(it, x.toFloat(), y.toFloat(), null); x += it.width + g }; y += r.maxOf { it.height } + g }
        File("build/previews").mkdirs()
        File("build/previews/$name.jpg").outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 86, it) }
    }

    @Test
    fun looks() {
        val still = song.copy(playing = false)
        sheet("music-vinyl", listOf(
            listOf(VinylArt.Style.LIGHT, VinylArt.Style.DARK, VinylArt.Style.NONE).map { frame(show(scene(style = it))) } + frame(show(scene(t = still))),
            listOf(
                frame(show(scene(t = null, blank = VinylArt.Blank.ALLOW))), frame(show(scene(t = null, blank = VinylArt.Blank.EMPTY))),
                frame(show(scene(cover = null, q = 1f))), frame(show(scene(110f, 115f))),
            ),
            listOf(frame(show(scene(340f, 178f))), frame(show(scene(160f, 220f)))),
        ))
    }

    @Test
    fun animations() {
        fun run(v: View, vararg at: Long): List<Bitmap> { var t = 0L; return at.map { pass(it - t); t = it; frame(v) } }
        val change = show(scene(q = 0f, cover = two), Vinyl.Move.CHANGE, oldQ = 1f)
        val c = run(change, 0, 1150, 1250, 1600, 2300)
        val start = run(show(scene(q = 0f), Vinyl.Move.START), 0, 350, 800, 1550)
        sheet("music-vinyl-moves", listOf(c, start))
    }

    /** The vinyl turns while playing, a third of a turn a second, and lies still when paused. The cover never turns. */
    @Test
    fun vinylTurns() {
        fun angle(v: View): Float {
            val i = v.findViewById<ImageView>(R.id.vinyl_shine_img)
            val t = android.view.animation.Transformation()
            i.animation?.getTransformation(android.os.SystemClock.uptimeMillis(), t) ?: return 0f
            val m = FloatArray(9); t.matrix.getValues(m)
            return ((Math.toDegrees(kotlin.math.atan2(m[3].toDouble(), m[0].toDouble())) + 360) % 360).toFloat()
        }
        val v = show(scene()); frame(v)
        val a = angle(v); pass(1000); val b = angle(v); pass(60_000); val c = angle(v)
        assertEquals(120f, (b - a + 360) % 360, 4f)
        assertEquals(b, c, 4f) // still going round a minute later
        assertEquals(null, v.findViewById<View>(R.id.vinyl_record_img).animation)
        val p = show(scene(t = song.copy(playing = false))); frame(p); pass(700)
        assertEquals(0f, angle(p), 0f)
    }

    /** The needle sits where the white line ends, all the way through the song. */
    @Test
    fun needleFollowsTheLine() {
        for (q in listOf(0f, .3f, .7f, 1f)) {
            val a = Math.toRadians(VinylArt.playing(q).toDouble())
            val x = 149 + 86 * kotlin.math.cos(a) - VinylArt.CX; val y = 23 + 86 * kotlin.math.sin(a) - VinylArt.CY
            assertEquals(VinylArt.groove(q).toDouble(), hypot(x, y), .05)
            assertTrue(abs(VinylArt.turn(q) - (VinylArt.playing(q) - VinylArt.parked)) <= 3f)
        }
        assertTrue(VinylArt.playing(0f) > VinylArt.parked)
    }

    @Test
    fun taps() {
        shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationListenerAccessGranted(MusicStore.component(app), true)
        val v = show(scene())
        v.findViewById<View>(R.id.vinyl_record).performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertTrue("the record must reach the player", shadowOf(app).broadcastIntents.any { it.component?.className == VinylTap::class.java.name })
        v.findViewById<View>(R.id.vinyl_root).performClick(); shadowOf(Looper.getMainLooper()).idle()
        val open = shadowOf(app).nextStartedActivity
        assertEquals(OpenMusic::class.java.name, open.component?.className); assertFalse(open.getBooleanExtra("play", false))
        val shut = show(scene(t = song.copy(live = false, playing = false)))
        shut.findViewById<View>(R.id.vinyl_record).performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertTrue(shadowOf(app).nextStartedActivity.getBooleanExtra("play", false))
        // nothing lying over the record may swallow the tap
        val arm = v.findViewById<ViewGroup>(R.id.vinyl_arm)
        assertFalse(arm.isClickable || arm.getChildAt(0).isClickable)
    }

    @Test
    fun moves() {
        val s = scene()
        assertEquals(Vinyl.Move.NONE, Vinyl.move(song, true, s, true))
        assertEquals(Vinyl.Move.START, Vinyl.move(song, false, s, true))
        assertEquals(Vinyl.Move.STOP, Vinyl.move(song, true, scene(t = song.copy(playing = false)), true))
        assertEquals(Vinyl.Move.CHANGE, Vinyl.move(song.copy(title = "Other"), true, s, true))
        assertEquals(Vinyl.Move.NONE, Vinyl.move(song.copy(title = "Other"), true, s, false)) // screen off
    }

    @Test
    fun backgroundIsRemembered() {
        assertEquals("auto", Vinyl.background(app, 7))
        Vinyl.setBackground(app, 7, "none")
        assertEquals(VinylArt.Style.NONE, Vinyl.style(app, Vinyl.background(app, 7)))
        Vinyl.forget(app, 7)
        assertEquals("auto", Vinyl.background(app, 7))
    }
}
