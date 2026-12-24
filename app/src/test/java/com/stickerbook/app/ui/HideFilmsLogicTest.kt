package com.stickerbook.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import com.stickerbook.app.MainActivity
import com.stickerbook.app.Settled
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.LibraryData
import com.stickerbook.app.data.Sticker
import com.stickerbook.app.screenRule
import com.stickerbook.app.tickets.Kept
import com.stickerbook.app.tickets.Life
import com.stickerbook.app.tickets.Look
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.TimeUnit

/** Movies and shows can be hidden from the moodboard; they stay in Tickets and nothing is lost. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class HideFilmsLogicTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    @get:Rule(order = 0) val settled = Settled()
    @get:Rule(order = 1) val ui = screenRule()
    private fun st(id: String, type: String) = Sticker(id, "all", 1.45f, 0f, id.hashCode().toLong() and 0xFFFF, kind = if (type.isEmpty()) "photo" else "link", title = id, ltype = type, cols = listOf("all"), info = "2024 · 2h 11m · Drama")
    private val all = listOf(st("moon", "Movie"), st("cup", ""), st("page", "Article"), st("show", "Movie"))

    @Test
    fun hiddenOnTheBoardOnly() {
        val d = LibraryData(stickers = all); val h = d.copy(hideFilms = true)
        assertEquals(4, d.inCol("all").size); assertEquals(setOf("cup", "page"), h.inCol("all").map { it.id }.toSet()); assertEquals(2, h.count("all")); assertEquals(4, h.stickers.size)
        assertEquals(2, Life().box(h.stickers, Kept(), 1).all.count { it.look == Look.WAITING })
    }

    @Test
    fun itIsRememberedAndOldFilesStillOpen() = runBlocking {
        Library.update(ctx) { it.copy(stickers = all, hideFilms = true) }; assertTrue(Library.readFresh(ctx).hideFilms); assertEquals(4, Library.readFresh(ctx).stickers.size)
        Library.update(ctx) { it.copy(hideFilms = false) }; assertFalse(File(ctx.filesDir, "library.json").readText().contains("hideFilms")); assertFalse(Library.readFresh(ctx).hideFilms)
    }

    @Test
    fun theSwitchInTheSettings() {
        runBlocking { Library.update(ctx) { LibraryData(stickers = all, collections = it.collections) } }
        all.forEach { s -> val b = Bitmap.createBitmap(60, 87, Bitmap.Config.ARGB_8888).apply { eraseColor(-0x10000) }; listOf(Library.fullFile(ctx, s.id), Library.smallFile(ctx, s.id)).forEach { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } } }
        listOf("hints").forEach { ctx.getSharedPreferences(it, Context.MODE_PRIVATE).edit().putBoolean("tour", true).putBoolean("tour_v1", true).commit() }
        fun rest() { repeat(8) { Thread.sleep(60); ui.runOnUiThread { shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS) }; ui.mainClock.advanceTimeBy(300); ui.waitForIdle() } }
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            rest(); ui.onNode(SemanticsMatcher("settings") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Settings" }).performClick(); rest()
            ui.onNodeWithText("HIDE", ignoreCase = true).performScrollTo().performClick(); rest(); assertFalse("only once the settings are closed", Library.state.value.hideFilms)
            s.onActivity { it.onBackPressedDispatcher.onBackPressed() }; rest()
            assertTrue(Library.state.value.hideFilms); assertEquals(4, Library.state.value.stickers.size)
        }
    }
}
