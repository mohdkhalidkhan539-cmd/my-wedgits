package com.stickerbook.app.tickets

import android.content.Context
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.Settled
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.LibraryData
import com.stickerbook.app.links.LinkArt
import com.stickerbook.app.screenRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.assert
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The ticket box, used the way fingers do, with everything it keeps. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class TicketsScreenTest {
    companion object {
        @Composable internal fun Plain(work: @Composable (Plan) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) { work(Plan(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), 0f, 0f, LocalDensity.current.density)) }
    }
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    @get:Rule(order = 0) val settled = Settled()
    @get:Rule(order = 1) val ui = screenRule()
    private fun rest(ms: Long = 1200) { ui.waitForIdle(); repeat(4) { Thread.sleep(40); ui.mainClock.advanceTimeBy(ms / 4); ui.waitForIdle() } }
    private fun sticker(id: String) = Library.state.value.stickers.first { it.id == id }
    private fun pile(f: TouchInjectionScope.() -> Unit) { ui.onNodeWithTag("pile").performTouchInput(f); rest() }
    /** two fingers, from [a] to [b] dp apart */
    private fun pinch(a: Float, b: Float) = pile {
        val m = Offset(195f, 380f); fun at(d: Float) = listOf(m - Offset(d / 2, 0f), m + Offset(d / 2, 0f))
        at(a).let { (l, r) -> down(0, l); down(1, r) }; for (i in 1..12) { at(a + (b - a) * i / 12).let { (l, r) -> updatePointerTo(0, l); updatePointerTo(1, r); move(16) } }; up(0); up(1)
    }

    private fun count(s: String) { ui.onNodeWithTag("pile").assert(androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription, s)) }
    private fun screen(work: () -> Unit) {
        runBlocking {
            Library.update(ctx) { LibraryData(stickers = MadeUp.every, collections = it.collections) }; TicketStore.update(ctx) { MadeUp.kept.copy(films = MadeUp.kept.films.mapValues { (_, e) -> e.copy(looked = 1) }, shows = MadeUp.kept.shows.map { it.copy(looked = System.currentTimeMillis()) }) }
        }
        MadeUp.names.forEachIndexed { i, n -> LinkArt.saveCover(ctx, n, MadeUp.poster(i)) }
        ActivityScenario.launch(TicketsActivity::class.java).use { rest(2400); work() }
    }

    @Test
    fun pullingTheStubMakesItSeenAndCanBeUndone() = screen {
        ui.onNodeWithTag("tab1").performClick(); rest(); count("1 / 6")
        // a short pull lets go again
        pile { down(Offset(150f, 640f)); for (i in 1..6) moveBy(Offset(0f, 7f), 16); up() }; assertEquals(0L, sticker("mango").watched)
        pile { down(Offset(150f, 640f)); for (i in 1..12) moveBy(Offset(0f, 14f), 16); up() }
        assertTrue("seen", sticker("mango").watched > 0); ui.onNode(hasContentDescription("Mango Summer, ticket", substring = true)).assertExists()
        ui.onNodeWithText("SEEN TODAY · UNDO").performClick(); rest(); assertEquals(0L, sticker("mango").watched)
    }

    @Test
    fun swipeTurnAndWrite() = screen {
        ui.onNodeWithTag("tab3").performClick(); rest(); count("1 / 7")
        pile { down(Offset(300f, 300f)); for (i in 1..8) moveBy(Offset(-26f, 0f), 16); up() }; count("2 / 7")
        pile { down(Offset(100f, 300f)); for (i in 1..8) moveBy(Offset(26f, 0f), 16); up() }; count("1 / 7")
        pile { click(Offset(120f, 300f)) }; ui.onNodeWithTag("thought").performTextInput("Wow."); rest(1600); assertEquals("Wow.", sticker("bus").note)
        ui.onNodeWithTag("COLLECTION").performClick(); rest(); assertEquals("bus", shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity.getStringExtra(OpenScreen.FILM))
    }

    @Test
    fun theSmallPostersBelowBringTheirTicket() = screen {
        val p = Plan(390f, 844f, 0f, 0f, 1f); val y = (p.bar - Others.UP) * p.u; fun x(q: Int) = Others.x(q.toFloat()) * p.u
        ui.onNodeWithTag("tab3").performClick(); rest(); count("1 / 7"); ui.onNodeWithTag("row3").assertExists()
        pile { click(Offset(x(2), y)) }; count("3 / 7")
        pile { click(Offset(x(-1), y)) }; count("2 / 7")
        // the one in the middle is there already: nothing opens
        pile { click(Offset(x(0), y)) }; count("2 / 7"); assertTrue(ui.onAllNodesWithTag("thought").fetchSemanticsNodes().isEmpty())
        // sliding along it goes past several at once, and stops at the end
        pile { down(Offset(300f, y)); for (i in 1..10) moveBy(Offset(-18f, 0f), 30); move(200); up() }; assertTrue("several on", (4..6).any { n -> runCatching { count("$n / 7") }.isSuccess })
        pile { down(Offset(350f, y)); for (i in 1..12) moveBy(Offset(-28f, 0f), 16); up() }; rest(); count("7 / 7")
        // the large one takes the row along, and the paper can be pulled up from the row too
        pile { down(Offset(100f, 300f)); for (i in 1..8) moveBy(Offset(26f, 0f), 16); up() }; count("6 / 7")
        pile { down(Offset(200f, y)); for (i in 1..12) moveBy(Offset(0f, -30f), 16); up() }; ui.onNodeWithTag("thought").assertExists()
    }

    @Test
    fun pinchingInShowsAllOfThemAndATapBringsOneBack() = screen {
        ui.onNodeWithTag("tab1").performClick(); rest(); pinch(260f, 60f)
        assertTrue("one is gone", ui.onAllNodesWithTag("pile").fetchSemanticsNodes().isEmpty()); ui.onNodeWithTag("tab0").performClick(); rest()
        ui.onNode(hasContentDescription("Copper Moon", substring = true)).performClick(); rest(2000)
        count("1 / 3"); assertTrue(ui.onAllNodesWithTag("pile").fetchSemanticsNodes().isNotEmpty())
        // a small pinch springs back
        pinch(260f, 235f); assertTrue(ui.onAllNodesWithTag("pile").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun aShowSeenToTheEndIsTornAndCanComeBack() = screen {
        fun torn() = TicketStore.state.value!!.shows.first { it.id == "imdb:tt9" }.torn
        fun pull() = pile { down(Offset(150f, 560f)); for (i in 1..12) moveBy(Offset(0f, 14f), 16); up() }
        fun showing(s: String) = ui.onNodeWithTag("pile").assert(hasContentDescription(s, substring = true))
        ui.onNodeWithTag("tab2").performClick(); rest(); showing("Harbour, all 10 episodes seen, pull")
        pull(); assertTrue(torn() != null); showing("Harbour, all 10 episodes seen")
        ui.onNodeWithText("ALL SEEN · UNDO").performClick(); rest(); assertEquals(null, torn()); showing("Harbour, all 10 episodes seen, pull")
        pull(); assertTrue(torn() != null); rest(6000)
        // the next one, and it is gone from here
        pile { down(Offset(300f, 300f)); for (i in 1..8) moveBy(Offset(-26f, 0f), 16); up() }; count("1 / 4")
        ui.onNodeWithTag("tab3").performClick(); rest(); for (i in 1..8) { if (runCatching { showing("Harbour") }.isSuccess) break; pile { down(Offset(300f, 300f)); for (n in 1..8) moveBy(Offset(-26f, 0f), 16); up() } }
        showing("Harbour, all 10 episodes seen"); pile { click(Offset(120f, 300f)) }; ui.onNodeWithTag("BACK TO SEASONS").performClick(); rest(2000); assertEquals(null, torn())
    }

    @Test
    fun aShowIsTreatedLikeAMovie() = screen {
        fun show(id: String) = TicketStore.state.value!!.shows.first { it.id == id }
        fun swipe() = pile { down(Offset(300f, 300f)); for (i in 1..8) moveBy(Offset(-26f, 0f), 16); up() }
        fun choose(d: java.time.LocalDate) { val x = org.robolectric.shadows.ShadowDialog.getLatestDialog() as android.app.DatePickerDialog; x.updateDate(d.year, d.monthValue - 1, d.dayOfMonth); x.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); shadowOf(android.os.Looper.getMainLooper()).idle(); rest() }
        // a finished one: another day, a note, and off it goes
        ui.onNodeWithTag("tab2").performClick(); rest(); pile { click(Offset(120f, 300f)) }
        ui.onNodeWithTag("CHANGE").performClick(); choose(java.time.LocalDate.of(2026, 11, 20)); assertEquals(java.time.LocalDate.of(2026, 11, 20), Life().passes(show("imdb:tt9")).single().first.day)
        ui.onNodeWithTag("CHANGE FIRST DAY").performClick(); choose(java.time.LocalDate.of(2026, 11, 3)); assertEquals(java.time.LocalDate.of(2026, 11, 3), Life().passes(show("imdb:tt9")).single().first.began)
        ui.onNodeWithTag("thought").performTextInput("Calm."); rest(1600); assertEquals("Calm.", show("imdb:tt9").note)
        pile { click(Offset(120f, 60f)) }; pile { down(Offset(150f, 560f)); for (i in 1..12) moveBy(Offset(0f, 14f), 16); up() }; assertEquals(java.time.LocalDate.of(2026, 11, 20), Life().whole(show("imdb:tt9"))!!.day)
        runBlocking { assertEquals("on the widget too", listOf("10 EPISODES"), Pile.all(ctx).mapNotNull { it.words }) }
        // giving up on one, and taking it back
        ui.onNodeWithTag("tab0").performClick(); rest(); swipe(); ui.onNodeWithTag("pile").assert(hasContentDescription("Lantern Town", substring = true)); pile { click(Offset(120f, 300f)) }
        ui.onNodeWithTag("GIVE UP").performClick(); rest(2000); assertTrue(show("imdb:tt8").gaveUp > 0); val b = Life().box(MadeUp.every, TicketStore.state.value!!, System.currentTimeMillis()); assertTrue(b.piles[2].none { it.title == "Lantern Town" }); assertTrue(b.piles[3].any { it.title == "Lantern Town" && it.look == Look.LEFT })
        // all of one was seen: only after a second tap
        ui.onNodeWithTag("tab2").performClick(); rest(); for (i in 1..4) if (runCatching { ui.onNodeWithTag("pile").assert(hasContentDescription("The Long Voyage", substring = true)) }.isFailure) swipe()
        pile { click(Offset(120f, 300f)) }; ui.onNodeWithTag("ALL SEEN").performClick(); rest(400); assertEquals(null, show("imdb:tt7").torn); ui.onNodeWithTag("TAP AGAIN").performClick(); rest(2000); assertEquals(60, Life().whole(show("imdb:tt7"))!!.whole!!.episodes)
    }

    @Test
    fun punchingAnEpisodeAndGivingUp() = screen {
        ui.onNodeWithTag("tab2").performClick(); rest(); repeat(2) { pile { down(Offset(300f, 300f)); for (i in 1..8) moveBy(Offset(-26f, 0f), 16); up() } }; val (at, _) = Face.holes(25, 1f); val p = Plan(390f, 844f, 0f, 0f, 1f); val (x, y) = at[5]
        pile { click(Offset(x * p.u, (p.bar - 377 - 14 + y) * p.u)) }; assertTrue(TicketStore.state.value!!.shows.first { it.id == "imdb:tt7" }.hand["1:31"]!! > 0)
        ui.onNodeWithTag("tab0").performClick(); rest(); pile { click(Offset(120f, 300f)) }; ui.onNodeWithTag("GIVE UP").performClick(); rest(2000)
        assertTrue(TicketStore.state.value!!.films["moon"]!!.gaveUp > 0); assertTrue(ui.onAllNodesWithText("Copper Moon").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun aNewTicketAlsoComesToTheMoodboardAndIsNeverThereTwice() = runBlocking {
        Library.update(ctx) { LibraryData(stickers = MadeUp.every, collections = it.collections) }; TicketStore.update(ctx) { Kept() }; val n = MadeUp.every.size
        val k = Known("tt0099001", false, "Green Kite", 2025, 101, listOf("Drama"), null, null, emptyMap(), false)
        val key = TicketKeeper.add(ctx, k, false) { MadeUp.poster(1) }!!; val s = Library.state.value.stickers.last()
        assertEquals("f:${s.id}", key); assertEquals("Movie", s.ltype); assertEquals(0L, s.watched); assertTrue(LinkArt.coverFile(ctx, s.id).exists()); assertEquals(n + 1, Library.state.value.stickers.size)
        assertEquals(key, TicketKeeper.add(ctx, k, true) { null }); assertTrue(sticker(s.id).watched > 0); assertEquals(n + 1, Library.state.value.stickers.size)
        val old = TicketKeeper.add(ctx, k.copy(id = "tt0099002", name = "Mango Summer"), false) { null }; assertEquals("f:mango", old)
        val show = Known("tt0099003", true, "Blue Lamp", 2024, 24, listOf("Animation"), null, null, mapOf(1 to 12, 2 to 12), true)
        assertEquals("p:imdb:tt0099003:1:1", TicketKeeper.add(ctx, show, false) { null }); assertEquals("p:imdb:tt0099003:1:1", TicketKeeper.add(ctx, show, false) { null }); assertEquals(1, TicketStore.state.value!!.shows.size)
        assertEquals("seen already: straight to the seen ones", "s:imdb:tt0099003", TicketKeeper.add(ctx, show, true) { null }); assertEquals(24, Life().whole(TicketStore.state.value!!.shows.single())!!.whole!!.episodes)
        // the show's sticker is no film's ticket
        assertTrue(Life().box(Library.state.value.stickers, TicketStore.state.value!!, System.currentTimeMillis()).all.none { it.look == Look.WAITING && it.title == "Blue Lamp" })
    }
}
