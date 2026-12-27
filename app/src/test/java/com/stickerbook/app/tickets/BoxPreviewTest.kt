package com.stickerbook.app.tickets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.stickerbook.app.Settled
import com.stickerbook.app.closeScreen
import com.stickerbook.app.links.LinkArt
import com.stickerbook.app.screenRule
import com.stickerbook.app.ui.Tone
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Does nothing, for looking at the screen. */
open class NoDesk : Desk {
    override fun play(k: Card) {}
    override fun tear(k: Card) {}
    override fun mend(k: Card) {}
    override fun note(id: String, text: String) {}
    override fun day(k: Card, first: Boolean) {}
    override fun out(k: Card) {}
    override fun remind(k: Card, on: Boolean) {}
    override fun giveUp(k: Card, yes: Boolean) {}
    override fun hole(show: String, season: Int, episode: Int, on: Boolean) {}
    override fun shown(show: String) {}
    override fun takeAway(show: String) {}
    override fun film(id: String) {}
    override fun compared(id: String, kind: String, order: List<String>?) {}
    override suspend fun sharpen(file: String) = false
    override suspend fun search(q: String): List<Found>? = listOf(Found("tt21", false, "Mango Summer", 2025), Found("tt22", false, "Mango Lane", 2016), Found("tt23", false, "The Mango Boat", 2027), Found("tt24", true, "Mango High", 2024))
    override suspend fun about(f: Found): Known? = Known(f.id, f.show, f.name, f.year, 132, listOf("Comedy"), null, if (f.id == "tt23") java.time.LocalDate.of(2030, 2, 14) else null, if (f.show) mapOf(1 to 12, 2 to 12) else emptyMap(), f.show)
    override suspend fun add(k: Known, seen: Boolean): String? = null
}

/** Pictures of the ticket box: every kind of ticket, and what is seen half way through each movement. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class BoxPreviewTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    @get:Rule(order = 0) val settled = Settled()
    @get:Rule(order = 1) val ui = screenRule()

    private fun save(b: Bitmap, name: String) { File("build/previews").mkdirs(); File("build/previews/$name.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
    private fun side(l: List<Bitmap>): Bitmap { val g = 24; val b = Bitmap.createBitmap(l.sumOf { it.width + g } - g, l.maxOf { it.height }, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFF7F8A8D.toInt()); var x = 0f; l.forEach { c.drawBitmap(it, x, 0f, null); x += it.width + g }; return b }

    private fun screen(dark: Boolean, work: (Deck, (() -> Unit) -> Bitmap) -> Unit) = screen(dark, NoDesk(), MadeUp.box, work)
    private fun screen(dark: Boolean, desk: Desk, box: Box, work: (Deck, (() -> Unit) -> Bitmap) -> Unit) {
        MadeUp.names.forEachIndexed { i, n -> LinkArt.saveCover(ctx, n, MadeUp.poster(i)) }; Tone.light = !dark; Posters.forget()
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup(); lateinit var deck: Deck
        a.get().setContent { deck = rememberDeck(); TicketsScreen(box, true, MadeUp.kept, TicketRules().of(MadeUp.every), desk, deck = deck) }
        fun rest() { ui.waitForIdle(); repeat(5) { Thread.sleep(60); ui.mainClock.advanceTimeBy(500); ui.waitForIdle() } }
        rest()
        work(deck) { f -> ui.runOnUiThread { f() }; rest(); val v = a.get().window.decorView; lateinit var b: Bitmap; ui.runOnUiThread { b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)) }; b }
        a.closeScreen(); Tone.light = true
    }

    @Test
    fun piles() = screen(false) { deck, shot ->
        save(side(listOf(shot { }, shot { deck.pick(1) }, shot { deck.pos[1].value = 4f })), "box-1-now-next")
        save(side(listOf(shot { deck.pick(2) }, shot { deck.pos[2].value = 1f }, shot { deck.pos[2].value = 3f })), "box-2-seasons")
        save(side(listOf(shot { deck.pick(3) }, shot { deck.pos[3].value = 1f }, shot { deck.pos[3].value = 2f })), "box-3-seen")
    }

    @Test
    fun moving() = screen(false) { deck, shot ->
        save(side(listOf(shot { deck.pick(1); deck.pos[1].value = .3f }, shot { deck.pos[1].value = 0f; deck.tear.value = .7f }, shot { deck.tear.value = 0f; deck.turn.value = .3f })), "box-4-moving")
        save(side(listOf(shot { deck.turn.value = 0f; deck.zoom.value = .25f }, shot { deck.zoom.value = .55f }, shot { deck.zoom.value = .85f })), "box-5-pinch")
        save(side(listOf(shot { deck.zoom.value = 1f }, shot { deck.jump(7) }, shot { deck.best = true })), "box-6-all")
    }

    @Test
    fun wholeShow() {
        val k = MadeUp.kept.let { x -> x.copy(shows = x.shows.map { if (it.id == "imdb:tt9") Life().tear(it, MadeUp.now) else it }) }; val b = Life().box(MadeUp.every, k, MadeUp.now); val at = b.piles[3].indexOfFirst { it.whole != null }.toFloat()
        lateinit var one: Bitmap; lateinit var two: Bitmap
        screen(false) { deck, shot -> one = shot { deck.pick(2) }; two = shot { deck.tear.value = 1f; deck.fall.value = .45f }; deck.tear.value = 0f; deck.fall.value = 0f }
        screen(false, NoDesk(), b) { deck, shot ->
            val half = shot { deck.pick(3); deck.pos[3].value = at; deck.held = Deck.Held("s:imdb:tt9", 3, at.toInt()); deck.deal.value = .5f }
            val seen = shot { deck.deal.value = 1f }; val back = shot { deck.turn.value = 1f }
            save(side(listOf(one, two, half, seen, back)), "box-12-show")
        }
        // what a show has in common with a movie: an episode half way, its evening, a note, twice seen, given up
        val more = k.copy(shows = k.shows.map { s -> when (s.id) {
            "imdb:tt9" -> s.copy(note = "The quiet one. Again next winter.", have = setOf("1:1"), runs = (1..10).associate { "1:$it" to listOf(Run(listOf(Stretch(MadeUp.now + it * 3_000_000L, MadeUp.now + it * 3_000_000L + 2_880_000L)))) })
            "imdb:tt7" -> s.copy(gaveUp = MadeUp.now); else -> s } })
        val m = Life().box(MadeUp.every, more, MadeUp.now); val twice = m.piles[3].indexOfFirst { it.times == 2 && it.whole != null }.toFloat(); val left = m.piles[3].indexOfFirst { it.look == Look.LEFT && it.whole != null }.toFloat()
        screen(false, NoDesk(), m) { deck, shot ->
            save(side(listOf(shot { deck.pick(2) }, shot { deck.turn.value = 1f }, shot { deck.pick(3); deck.pos[3].value = twice }, shot { deck.turn.value = 1f }, shot { deck.turn.value = 0f; deck.pos[3].value = left })), "box-13-show-movie")
        }
    }

    @Test
    fun backs() = screen(false) { deck, shot ->
        save(side(listOf(shot { deck.turn.value = 1f }, shot { deck.pick(1); deck.pos[1].value = 4f; deck.turn.value = 1f }, shot { deck.pick(2); deck.turn.value = 1f })), "box-7-backs")
        save(side(listOf(shot { deck.pick(3); deck.turn.value = 1f }, shot { deck.pos[3].value = 1f }, shot { deck.pos[3].value = deck.piles[3].size - 1f })), "box-8-backs")
    }

    @Test
    fun dark() = screen(true) { deck, shot -> save(side(listOf(shot { }, shot { deck.pick(2) }, shot { deck.pick(3); deck.zoom.value = 1f })), "box-9-dark") }

    @Test
    fun others() = screen(true) { deck, shot ->
        save(side(listOf(shot { deck.pick(3); deck.pos[3].value = 3f }, shot { deck.rolling = true; deck.roll.value = 4.5f }, shot { deck.rolling = false; deck.zoom.value = .1f }, shot { deck.zoom.value = 0f; deck.turn.value = .2f }, shot { deck.turn.value = 0f; deck.rows[3].value = 0f })), "box-15-others")
    }

    @Test
    fun ownLettering() {
        val colors = listOf(0xFFFFFFFF.toInt(), 0xFFD8472B.toInt(), 0xFF2F8F5B.toInt())
        class Own : NoDesk() { override suspend fun letters(k: Card) = k.strip.isEmpty() && Lettering.keep(ctx, k, MadeUp.letters(k.title, colors[k.title.length % 3])) }
        val b = MadeUp.box.let { x -> x.copy(piles = x.piles.map { p -> p.map { if (it.look == Look.HALF || it.pass != null) it.copy(bare = true) else it } }) }
        val l = listOf(false, true).flatMap { dark -> lateinit var l: List<Bitmap>; screen(dark, Own(), b) { deck, shot -> l = listOf(shot { }, shot { deck.turn.value = 1f }, shot { deck.turn.value = 0f; deck.pick(2) }, shot { deck.pick(3); deck.turn.value = 1f }) }; l }
        save(side(l), "box-14-lettering")
    }

    @Test
    fun adding() {
        listOf("tt21", "tt22", "tt23", "tt24").forEachIndexed { i, id -> thumbs.put(id, MadeUp.poster(i)); thumbs.put("$id+", MadeUp.poster(i)) }
        val l = ArrayList<String>()
        screen(false, object : NoDesk() { override suspend fun add(k: Known, seen: Boolean): String? { l += "${k.id} $seen"; return "f:rain" } }, MadeUp.box) { deck, shot ->
            ui.onNodeWithTag("add").performClick(); ui.waitForIdle(); ui.mainClock.advanceTimeBy(900); ui.onNodeWithTag("name").performTextInput("mango"); ui.mainClock.advanceTimeBy(1200); ui.waitForIdle()
            val a = shot { }; ui.onNodeWithTag("found0").performClick(); val b = shot { }; ui.onNodeWithTag("found2").performClick(); val e = shot { }
            save(side(listOf(a, b, e)), "box-10-add")
            ui.onNodeWithTag("found0").performClick(); shot { }; ui.onNodeWithTag("add2").performClick(); shot { }
            assertEquals(listOf("tt21 true"), l); assertEquals("dealt onto its pile", "rain", deck.card?.id)
        }
    }

    @Test
    fun comparing() {
        val l = ArrayList<String>(); val old = MadeUp.kept.copy(asked = setOf("cat", "chai", "wall", "tyre"))
        MadeUp.names.forEachIndexed { i, n -> LinkArt.saveCover(ctx, n, MadeUp.poster(i)) }; Posters.forget()
        val films = TicketRules().of(MadeUp.every + MadeUp.every.first { it.id == "mango" }.copy(id = "new", watched = MadeUp.now)); LinkArt.saveCover(ctx, "new", MadeUp.poster(3))
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        a.get().setContent { TicketsScreenTest.Plain { p -> Compare("new", "Comedy", films, old, p, {}) { l += it.toString() } } }
        fun rest() { ui.waitForIdle(); repeat(4) { Thread.sleep(60); ui.mainClock.advanceTimeBy(300); ui.waitForIdle() } }
        fun shot(): Bitmap { rest(); val v = a.get().window.decorView; lateinit var b: Bitmap; ui.runOnUiThread { b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)) }; return b }
        val one = shot(); ui.onNodeWithTag("mine").performClick(); val two = shot(); ui.onNodeWithTag("mine").performClick(); shot(); ui.onNodeWithTag("mine").performClick(); ui.waitForIdle(); ui.mainClock.advanceTimeBy(900); ui.waitForIdle(); val v = a.get().window.decorView; lateinit var three: Bitmap; ui.runOnUiThread { three = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(three)) }; ui.mainClock.advanceTimeBy(2500); rest()
        save(side(listOf(one, two, three)), "box-11-compare"); assertEquals(listOf("[new, cat, chai, wall, tyre]"), l.map { it }); a.closeScreen()
    }
}
