package com.stickerbook.app

import android.content.Context
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.LibraryData
import com.stickerbook.app.data.Sticker
import com.stickerbook.app.links.LinkMeta
import com.stickerbook.app.ui.Packer
import com.stickerbook.app.steps.StepTime
import com.stickerbook.app.todo.Lists
import com.stickerbook.app.todo.Task
import com.stickerbook.app.todo.TodoStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar

/** The rules that must not break: nothing is lost, and steps, tasks and the nudge land on the right day. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LogicTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private fun time(day: Int, h: Int, m: Int = 0) = Calendar.getInstance().apply { clear(); set(2026, Calendar.MARCH, day, h, m) }.timeInMillis

    // ---- nothing is lost ----
    @Test
    fun damagedTasksFileFallsBackAndIsKept() {
        val a = Task("a", "First"); val b = Task("b", "Second")
        TodoStore.save(ctx, listOf(a))
        TodoStore.save(ctx, listOf(a, b))
        File(ctx.filesDir, "todo.json").writeText("{\"day\":\"2026-")
        assertEquals(listOf(a), TodoStore.load(ctx))
        assertTrue(File(ctx.filesDir, "todo.json.bad").exists())
        TodoStore.update(ctx) { it + b }
        assertEquals(listOf(a, b), TodoStore.load(ctx))
    }

    @Test
    fun damagedLibraryFallsBack() = runBlocking {
        val s = Sticker("s1", "all", 1f, 0f, 1L, cols = listOf("all"))
        Library.update(ctx) { LibraryData(it.collections, listOf(s)) }
        Library.update(ctx) { it.copy(stickers = it.stickers + s.copy(id = "s2")) }
        File(ctx.filesDir, "library.json").writeText("not json")
        assertEquals(listOf("s1"), Library.readFresh(ctx).stickers.map { it.id })
    }

    // ---- tasks ----
    @Test
    fun newDay() {
        val got = TodoStore.rollOver(
            listOf(
                Task("1", "ticked", done = true), Task("2", "routine", done = true, routine = true), Task("3", "open"),
                Task("4", "due", list = Lists.UPCOMING, due = "2026-03-10"), Task("5", "later", list = Lists.UPCOMING, due = "2026-03-11"),
            ), "2026-03-10",
        )
        assertEquals(listOf("2", "3", "4", "5"), got.map { it.id })
        assertFalse(got[0].done)
        assertEquals(Lists.TODAY, got[2].list)
        assertEquals(Lists.UPCOMING, got[3].list)
    }

    @Test
    fun undoKeepsWhatCameAfter() {
        val a = Task("a", "A"); val b = Task("b", "B"); val c = Task("c", "C"); val new = Task("n", "N")
        val removed = listOf(a, b, c).withIndex().filter { it.value.id == "b" }
        assertEquals(listOf(a, b, c.copy(done = true), new), TodoStore.putBack(listOf(a, c.copy(done = true), new), removed))
    }

    // ---- steps ----
    @Test
    fun stepsGoToTheDayTheyWereWalked() {
        assertEquals(mapOf("2026-03-10" to 500), StepTime.split(500, time(10, 9), time(10, 10)))
        // just over midnight: yesterday's
        assertEquals(mapOf("2026-03-10" to 300), StepTime.split(300, time(10, 23, 50), time(11, 0, 5)))
        // 18 waking hours each: half and half, nothing lost
        assertEquals(mapOf("2026-03-10" to 500, "2026-03-11" to 501), StepTime.split(1001, time(10, 6), time(12, 0)))
        assertEquals(12345, StepTime.split(12345, time(7, 13), time(11, 9, 7)).values.sum())
        // the small hours only
        assertEquals(mapOf("2026-03-11" to 40), StepTime.split(40, time(11, 1), time(11, 3)))
        // the clock was set back
        assertEquals(mapOf("2026-03-10" to 7), StepTime.split(7, time(11, 9), time(10, 9)))
    }

    @Test
    fun nudgeIsNeverSkippedOrRepeated() {
        val today = "2026-03-10"
        assertEquals(time(10, 17), StepTime.nextNudge(time(10, 16, 59) + 30_000, null)) // a tick just before it
        assertTrue(StepTime.nextNudge(time(10, 17, 4), "2026-03-09") < time(10, 17, 5)) // late, still today
        assertEquals(time(11, 17), StepTime.nextNudge(time(10, 17, 4), today)) // done today
        assertEquals(time(11, 17), StepTime.nextNudge(time(10, 22), null)) // too late today
        assertTrue(StepTime.nudgeDue(time(10, 17, 4), null))
        assertFalse(StepTime.nudgeDue(time(10, 17, 4), today))
        assertFalse(StepTime.nudgeDue(time(10, 8), null))
    }

    @Test
    fun aSharedFilmIsFoundInItsText() {
        assertEquals("https://www.imdb.com/title/tt0075148/?ref_=ext_shr", LinkMeta.movieIn("Check out Rocky https://www.imdb.com/title/tt0075148/?ref_=ext_shr"))
        assertEquals("https://letterboxd.com/film/rocky/", LinkMeta.movieIn("https://letterboxd.com/film/rocky/"))
        assertNull(LinkMeta.movieIn("my cat at https://example.com/cat"))
        assertNull(LinkMeta.movieIn(null))
    }

    @Test
    fun checkingPagesAreNotTitles() {
        assertNull(LinkMeta.usableTitle("Just a moment..."))
        assertNull(LinkMeta.usableTitle("403 Forbidden"))
        assertNull(LinkMeta.usableTitle("  "))
        assertEquals("Rocky (1976)", LinkMeta.usableTitle(" Rocky (1976) "))
    }

    /** Stickers never overlap, and the same ones always land in the same places. */
    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE) // it draws the outlines
    fun theBoardPacksWithoutOverlap() {
        val square = android.graphics.Bitmap.createBitmap(100, 100, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }
        val shapes = (0 until 12).map { "$it" to Packer.shapeOf(square, 1f, 0f) }
        val at = Packer.layout(shapes)
        assertEquals(at, Packer.layout(shapes))
        val w = Packer.widthOf(1f)
        val spots = at.values.toList()
        for (i in spots.indices) for (j in 0 until i) assertTrue(kotlin.math.abs(spots[i].x - spots[j].x) >= w || kotlin.math.abs(spots[i].y - spots[j].y) >= w)
    }
}
