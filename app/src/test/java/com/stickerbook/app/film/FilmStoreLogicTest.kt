package com.stickerbook.app.film

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import com.stickerbook.app.Settled
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** The film and its photos as they are kept on the phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class FilmStoreLogicTest {
    @get:Rule val settled = Settled()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val today = LocalDate.of(2026, 12, 23)
    private fun picture(w: Int, h: Int, color: Int, name: String = "in.jpg"): Uri = File(ctx.cacheDir, name).also { f ->
        f.outputStream().use { o -> Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { Canvas(it).drawColor(color) }.compress(Bitmap.CompressFormat.JPEG, 90, o) }
    }.let(Uri::fromFile)
    private fun size(f: File) = BitmapFactory.Options().apply { inJustDecodeBounds = true; BitmapFactory.decodeFile(f.path, this) }.let { it.outWidth to it.outHeight }

    @Test
    fun savedAndReadBack() {
        val r = Reel(listOf(Shot(today.withDayOfMonth(1), "a.jpg", "Quotes \" and\nlines", 7L), Shot(today, "b.jpg")))
        assertEquals(r, Reel.read(r.text())); assertEquals(Reel(), Reel.read(Reel().text()))
        assertTrue("half a file is noticed", runCatching { Reel.read(r.text().take(40)) }.isFailure)
    }

    @Test
    fun ourOwnCopyIsKept() = runBlocking {
        val from = picture(3600, 2700, 0xFF336699.toInt())
        assertTrue(FilmStore.add(ctx, today, from))
        File(from.path!!).delete() // deleted from the gallery
        val s = FilmStore.load(ctx).shots.single(); assertEquals(today, s.day)
        assertEquals("large, but not the camera's full size", 2400 to 1800, size(FilmStore.photo(ctx, s.file)))
        assertEquals("a small one for the sheet", 640 to 480, size(FilmStore.small(ctx, s.file)))
        val b = FilmStore.picture(ctx, s, 300); assertNotNull(b); assertTrue(b!!.width in 300..640)
        assertEquals("the right picture", 0x99, b.getPixel(20, 20) and 0xFF, 6)
    }
    private fun assertEquals(why: String, a: Int, b: Int, by: Int) = assertTrue("$why: $a, $b", kotlin.math.abs(a - b) <= by)

    @Test
    fun aNewPhotoTakesTheOldOnesPlace() = runBlocking {
        FilmStore.add(ctx, today, picture(400, 300, -1)); val old = FilmStore.load(ctx).shots.single(); FilmStore.write(ctx, today, "Chai")
        FilmStore.add(ctx, today, picture(300, 400, -1, "b.jpg")); val new = FilmStore.load(ctx).shots.single()
        assertEquals("Chai", new.line); assertFalse("the old one is gone", FilmStore.photo(ctx, old.file).exists() || FilmStore.small(ctx, old.file).exists())
        assertEquals("a small photo isn't made larger", 300 to 400, size(FilmStore.photo(ctx, new.file)))
    }

    @Test
    fun somethingThatIsNoPictureChangesNothing() = runBlocking {
        FilmStore.add(ctx, today, picture(40, 30, -1)); val was = FilmStore.load(ctx)
        val bad = File(ctx.cacheDir, "bad.jpg").apply { writeText("no picture") }
        assertFalse(FilmStore.add(ctx, today, Uri.fromFile(bad))); assertFalse(FilmStore.add(ctx, today, Uri.fromFile(File("/nowhere.jpg"))))
        assertEquals(was, FilmStore.load(ctx)); assertTrue(FilmStore.photo(ctx, was.shots[0].file).exists())
    }

    @Test
    fun aPhotoThatWentMissingIsNoCrash() = runBlocking {
        FilmStore.add(ctx, today, picture(40, 30, -1)); val s = FilmStore.load(ctx).shots.single()
        FilmStore.photo(ctx, s.file).delete(); FilmStore.small(ctx, s.file).delete(); assertNull(FilmStore.picture(ctx, s, 300))
    }
}
