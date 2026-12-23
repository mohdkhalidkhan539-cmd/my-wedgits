package com.stickerbook.app.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Draws the Music widget to app/build/previews, and checks its sums. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class MusicPreviewTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    private fun cover() = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).also {
        val c = Canvas(it); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(0xFF1F4E5F.toInt())
        c.drawCircle(190f, 120f, 75f, p.apply { color = 0xFFF2A65A.toInt() })
        c.drawRect(0f, 200f, 300f, 250f, p.apply { color = 0xFFE4572E.toInt() })
        c.drawRect(0f, 250f, 300f, 300f, p.apply { color = 0xFFF4E4C1.toInt() })
    }

    @Test
    fun widget() {
        val d = ctx.resources.displayMetrics.density
        val sizes = listOf(110f to 48f, 180f to 60f, 330f to 84f, 160f to 155f, 184f to 190f, 330f to 160f)
        val views = listOf(
            MusicView(MusicView.Kind.SONG, "Slow Harbour", "Paper Lanterns", true, 0.42f, cover(), null),
            MusicView(MusicView.Kind.SONG, "A Very Long Song Name That Never Fits (Live at Home)", "Someone, Someone Else & Friends", false, 0.8f, null, MusicApps.badge(ctx, ctx.packageName)),
            MusicView.ALLOW, MusicView.EMPTY,
        )
        for (dark in listOf(false, true)) {
            val gap = 12f; val rowH = sizes.maxOf { it.second } + gap
            val sheet = Bitmap.createBitmap(((gap + sizes.sumOf { (it.first + gap).toDouble() }) * d).toInt(), ((gap + views.size * rowH) * d).toInt(), Bitmap.Config.ARGB_8888)
            val c = Canvas(sheet)
            c.drawColor(if (dark) 0xFF1E2140.toInt() else 0xFFC9D2EC.toInt())
            views.forEachIndexed { r, v ->
                var x = gap; val y = gap + r * rowH
                for ((w, h) in sizes) {
                    val art = MusicArt.render(ctx, w, h, v, dark, 11f)
                    c.drawBitmap(art, Rect(0, 0, art.width, art.height), RectF(x * d, y * d, (x + w) * d, (y + h) * d), Paint(Paint.FILTER_BITMAP_FLAG))
                    x += w + gap
                }
            }
            File("build/previews").mkdirs()
            File("build/previews/music-widget-${if (dark) "dark" else "light"}.jpg").outputStream().use { sheet.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        }
    }

    /** The moodboard's card and the others' must be the same size on the home screen. */
    @Test
    fun moodboardCardMatches() {
        val d = ctx.resources.displayMetrics.density
        fun edges(b: Bitmap): List<Int> {
            val solid = { x: Int, y: Int -> (b.getPixel(x, y) ushr 24) > 250 }
            val my = b.height / 2; val mx = b.width / 2
            return listOf((0 until b.width).first { solid(it, my) }, (0 until b.width).last { solid(it, my) }, (0 until b.height).first { solid(mx, it) }, (0 until b.height).last { solid(mx, it) })
        }
        val gap = 12f
        val sheet = Bitmap.createBitmap(((3 * gap + 2 * 170f) * d).toInt(), ((3 * gap + 184f + 150f) * d).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet); c.drawColor(0xFF5B6FC0.toInt())
        var y = gap
        for (h in listOf(184f, 150f)) {
            val a = MusicArt.render(ctx, 170f, h, MusicView.ALLOW, false)
            val b = com.stickerbook.app.widget.onDial(ctx, cover(), 170f, h)
            assertEquals(edges(a), edges(b))
            c.drawBitmap(a, gap * d, y * d, null); c.drawBitmap(b, (2 * gap + 170f) * d, y * d, null)
            y += h + gap
        }
        File("build/previews").mkdirs()
        File("build/previews/music-beside-moodboard.jpg").outputStream().use { sheet.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }

    @Test
    fun ring() {
        val t = Track("a", "Song", "Artist", true, pos = 10_000, posAt = 1_000, dur = 100_000)
        assertEquals(0.2f, t.frac(11_000)!!, 0.001f)
        assertEquals(1f, t.frac(9_000_000)!!, 0f)
        assertEquals(0.1f, t.copy(playing = false).frac(11_000)!!, 0.001f)
        assertNull(t.copy(dur = 0).frac(11_000))
    }

    @Test
    fun lastSongIsRemembered() {
        val t = Track("a", "Song", "Artist", false, 5, 0, 10, 1f)
        MusicStore.save(ctx, t)
        assertEquals(t, MusicStore.load(ctx))
    }
}
