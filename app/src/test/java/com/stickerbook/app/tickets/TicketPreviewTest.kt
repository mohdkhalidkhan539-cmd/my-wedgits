package com.stickerbook.app.tickets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.R
import com.stickerbook.app.Settled
import com.stickerbook.app.data.Library
import com.stickerbook.app.links.LinkArt
import com.stickerbook.app.screenRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The real Tickets widget and the ticket box, with made-up films. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class TicketPreviewTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val d get() = ctx.resources.displayMetrics.density
    @get:Rule(order = 0) val settled = Settled()
    @get:Rule(order = 1) val ui = screenRule()

    private fun save(b: Bitmap, name: String) { File("build/previews").mkdirs(); File("build/previews/$name.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) } }
    private fun shot(v: View) = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
    private fun fill() = runBlocking {
        MadeUp.films.forEachIndexed { i, f -> if (f.id != "f5") LinkArt.saveCover(ctx, f.id, MadeUp.poster(24 - i)) } // one without a poster
        Library.update(ctx) { it.copy(stickers = MadeUp.films) }
    }
    private fun show(w: Float, h: Float, dark: Boolean, pile: List<Ticket>, n: Int): View {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val root = FrameLayout(a); val x = Pile.views(ctx, w, h, pile.take(3), n, dark).apply(a, root)
        root.addView(x, FrameLayout.LayoutParams((w * d).toInt(), (h * d).toInt())); a.setContentView(root); shadowOf(Looper.getMainLooper()).idle(); return x
    }

    @Test
    fun widget() {
        fill(); val t = MadeUp.tickets
        for (dark in listOf(false, true)) {
            val rows = listOf(listOf(show(356f, 178f, dark, t, 24)), listOf(show(356f, 178f, dark, t.drop(3), 24)), listOf(show(356f, 270f, dark, t.take(1), 1)), listOf(show(170f, 178f, dark, t, 24), show(170f, 178f, dark, t.drop(3), 124)),
                listOf(show(264f, 178f, dark, t, 24), show(110f, 115f, dark, t, 24)), listOf(show(170f, 270f, dark, t.drop(4), 24), show(170f, 178f, dark, emptyList(), 0)), listOf(show(356f, 178f, dark, emptyList(), 0))).map { r -> r.map(::shot) }
            val g = 20; val out = Bitmap.createBitmap(rows.maxOf { x -> x.sumOf { it.width + g } } + g, rows.sumOf { x -> x.maxOf { it.height } + g } + g, Bitmap.Config.ARGB_8888)
            val c = Canvas(out); c.drawColor(0xFF4A2F1A.toInt()); var y = g
            rows.forEach { x -> var l = g; x.forEach { c.drawBitmap(it, l.toFloat(), y.toFloat(), null); l += it.width + g }; y += x.maxOf { it.height } + g }
            save(out, "ticket-widget-${if (dark) "dark" else "light"}")
        }
    }

    @Test
    fun aTapTurnsUpTheNextFilm() = runBlocking {
        fill()
        fun top() = TicketRules().of(Library.state.value.stickers).let { TicketRules().pile(it, Pile.top(ctx, it)).first().id }
        assertEquals("f1", top()); Pile.next(ctx); assertEquals("f2", top()); Pile.next(ctx); assertEquals("f3", top())
        Library.edit(ctx, "f3") { it.copy(watched = 0L) }; assertEquals("taken back", "f1", top())
        Library.edit(ctx, "f3") { it.copy(watched = System.currentTimeMillis() + 400L * 86_400_000) }; assertEquals("just seen", "f3", top())
        // last: the presses really arrive
        val v = show(356f, 178f, false, MadeUp.tickets, 24)
        v.findViewById<View>(R.id.ticket_pile).performClick()
        assertEquals(TicketTap::class.java.name, shadowOf(RuntimeEnvironment.getApplication()).broadcastIntents.last().component?.className)
        v.findViewById<View>(R.id.ticket_key).performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(OpenScreen.TICKETS, shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity.getStringExtra(OpenScreen.SCREEN.name))
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
    fun picturesFitTheLimit() {
        val m = ctx.resources.displayMetrics
        for ((w, h) in listOf(110f to 115f, 356f to 178f, 356f to 600f)) TicketArt.widget(ctx, w, h, MadeUp.tickets.take(3), 24, false).let { assertTrue(it.width * it.height < 1.5f * m.widthPixels * m.heightPixels) }
    }

    private fun screens(dark: Boolean) {
        fill(); ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putString("theme", if (dark) "dark" else "light").commit()
        ActivityScenario.launch(TicketsActivity::class.java).use { s ->
            fun shoot(n: String) { ui.waitForIdle(); repeat(6) { Thread.sleep(150); ui.mainClock.advanceTimeBy(200); ui.waitForIdle() }; s.onActivity { save(shot(it.window.decorView), "ticket-app-$n-${if (dark) "dark" else "light"}") } }
            shoot("1-latest"); ui.onNodeWithText("BEST").performClick(); shoot("2-best")
            ui.onNode(hasContentDescription("Copper Moon, ticket 7")).performClick(); shoot("3-front")
            ui.onNodeWithText("TURN OVER").performClick(); shoot("4-back")
            ui.onNodeWithTag("star3").performClick(); ui.onNodeWithTag("thought").performTextInput("Wow. "); ui.waitForIdle(); ui.mainClock.advanceTimeBy(900); ui.waitForIdle()
            ui.waitUntil(5000) { Library.state.value.stickers.first { it.id == "f1" }.let { it.rating == 3 && it.note.contains("Wow.") } }
            ui.waitUntil(5000) { ui.onAllNodesWithContentDescription("3 of 5 stars").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("SEE FILM").performClick()
            assertEquals("f1", shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity.getStringExtra(OpenScreen.FILM))
            s.onActivity { it.onBackPressedDispatcher.onBackPressed() }; ui.waitForIdle(); ui.onNode(hasTestTag("box")).assertExists()
            ui.onNodeWithText("LATEST").performClick(); ui.waitForIdle()
            ui.onNode(hasContentDescription("${MadeUp.films[3].title}, ticket 4")).performClick(); ui.onNodeWithText("TURN OVER").performClick(); shoot("5-long")
            runBlocking { Library.update(ctx) { it.copy(stickers = emptyList()) } }; ui.waitUntil(5000) { ui.onAllNodesWithText("No tickets yet").fetchSemanticsNodes().isNotEmpty() }; shoot("6-empty")
        }
    }
    @Test fun appLight() = screens(false)
    @Test fun appDark() = screens(true)
}
