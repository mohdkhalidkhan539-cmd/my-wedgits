package com.stickerbook.app.tickets

import android.app.Application
import android.content.ContentProvider
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Looper
import androidx.lifecycle.viewModelScope
import com.stickerbook.app.Settled
import com.stickerbook.app.data.ALL
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.Sticker
import com.stickerbook.app.links.LinkArt
import com.stickerbook.app.ui.BoardViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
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
import java.util.concurrent.TimeUnit

/** The moodboard and the owner's video player know the same films. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TonightLogicTest {
    @get:Rule val settled = Settled()
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val stickers get() = Library.state.value.stickers

    /** Whatever an earlier test in the same process kept is gone. */
    @org.junit.Before fun empty() = runBlocking<Unit> { TicketStore.update(app) { Kept() }; Library.update(app) { it.copy(stickers = emptyList()) } }

    private fun film(id: String, name: String, year: Int? = null, seen: Long = 0) = Film(id, listOf(name), year, 120, listOf("Drama"), null, seen)
    private fun sticker(id: String, title: String, url: String = "https://www.themoviedb.org/movie/$id", info: String = "", watched: Long = 0, type: String = "Movie") =
        Sticker(id, ALL, 1.45f, 0f, 1L, kind = "link", cols = listOf(ALL), url = url, title = title, ltype = type, info = info, watched = watched)

    /** What Tonight does: asks until there is nothing more, and does as it's told. */
    private fun meet(films: MutableList<Film>, picture: Bitmap? = null) = runBlocking {
        for (round in 1..20) {
            val asked = JSONObject().put("films", JSONArray(films.map { f ->
                JSONObject().put("id", f.id).put("names", JSONArray(f.names)).put("year", f.year).put("minutes", f.minutes).put("genres", JSONArray(f.genres)).put("poster", f.poster).put("seen", f.seen)
            })).toString()
            val a = JSONObject(Together.meet(app, asked) { picture }); val tell = a.getJSONObject("tell")
            films.replaceAll { if (tell.has(it.id)) it.copy(seen = if (tell.getBoolean(it.id)) 99L else 0L) else it }
            if (!a.getBoolean("more") && tell.length() == 0) return@runBlocking
        }
        throw AssertionError("never done")
    }
    private fun start(vararg s: Sticker) { runBlocking { Library.update(app) { it.copy(stickers = s.toList()) } } }

    @Test
    fun findsTheSameFilmAndNoOther() {
        val all = listOf(sticker("a", "Dune (1984)"), sticker("b", "Dune: Part Two", info = "2024 · 2h 46m"), sticker("c", "Page", "https://m.imdb.com/title/tt100/?ref=x"), sticker("d", "Heat"), sticker("e", "Dune", type = "Article"))
        fun of(f: Film, taken: Set<String> = emptySet()) = TonightRules.find(f, all, taken)?.id
        assertEquals("b", of(film("imdb:tt1", "Dune Part Two", 2024)))
        assertNull("another year is another film", of(film("imdb:tt2", "Dune", 2021)))
        assertEquals("a year's difference is only the country", "a", of(film("imdb:tt3", "DUNE", 1985)))
        assertEquals("c", of(film("imdb:tt100", "Whatever it is called", 2000)))
        assertNull(of(film("imdb:tt10", "Something", 2000)))
        assertEquals("no year on the sticker", "d", of(film("imdb:tt5", "Heat", 1995)))
        assertNull("that one is another Heat already", of(film("imdb:tt6", "Heat", 1986), setOf("d")))
        assertNull(of(film("imdb:tt7", "Dune: Part", 2024)))
    }

    @Test
    fun bringsNewFilmsOnce() {
        start(sticker("have", "Heat (1995)"))
        val poster = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GREEN) }
        val films = (1..7).map { film("imdb:tt$it", "Film $it", 2000 + it, if (it == 2) 5000L else 0L).copy(poster = "https://pictures/$it") }.toMutableList()
        films += film("imdb:tt50", "Heat", 1995); films += film("anilist:9", "Film 7", 2007)
        meet(films, poster)
        assertEquals(8, stickers.size)
        val two = stickers.first { it.title == "Film 2" }
        assertEquals(5000L, two.watched); assertEquals("2002 · 2h · Drama", two.info); assertEquals("https://www.imdb.com/title/tt2/", two.url); assertEquals("IMDb", two.site); assertEquals(listOf(ALL), two.cols)
        assertEquals("2H 00M", TicketRules().of(stickers).single().let { length(it.minutes) })
        val drawn = BitmapFactory.decodeFile(Library.smallFile(app, stickers.first { it.title == "Film 1" }.id).path)
        assertTrue("its poster is on it", drawn.getPixel(drawn.width / 2, drawn.height / 2).let { Color.green(it) > 250 && Color.red(it) < 5 && Color.blue(it) < 5 })
        // one that is thrown away doesn't come back, also not when it is watched
        runBlocking { Library.update(app) { d -> d.copy(stickers = d.stickers.filter { it.id != two.id }) } }
        meet(films); assertEquals(7, stickers.size)
        films.replaceAll { it.copy(seen = 7000L) }; meet(films)
        assertEquals(7, stickers.size); assertTrue(stickers.all { it.watched == 7000L })
    }

    @Test
    fun seenOnOneSideIsSeenOnBoth() {
        start(sticker("a", "Heat (1995)", watched = 300L), sticker("b", "Ran (1985)").copy(rating = 4, note = "mine"))
        val films = mutableListOf(film("imdb:tt1", "Heat", 1995), film("imdb:tt2", "Ran", 1985))
        fun here(id: String) = stickers.first { it.id == id }.watched
        fun here(id: String, t: Long) = runBlocking { Library.edit(app, id) { it.copy(watched = t) } }
        meet(films); assertTrue(films[0].seen > 0); assertEquals(0L, films[1].seen); assertEquals("its date stays", 300L, here("a"))
        films[1] = films[1].copy(seen = 800L); meet(films)
        assertEquals(800L, here("b")); assertEquals("mine", stickers.first { it.id == "b" }.note); assertEquals(4, stickers.first { it.id == "b" }.rating)
        // taken away on the moodboard: there too, and it isn't put back
        here("a", 0L); meet(films); assertEquals(0L, films[0].seen); meet(films); assertEquals(0L, here("a"))
        // taken away in Tonight, to watch it again: the ticket keeps its date
        films[1] = films[1].copy(seen = 0L); meet(films); assertEquals(800L, here("b")); assertEquals(0L, films[1].seen)
        films[1] = films[1].copy(seen = 900L); meet(films); assertEquals(800L, here("b"))
        // and marked again on the moodboard
        here("a", 400L); meet(films); assertTrue(films[0].seen > 0)
    }

    @Test
    fun anOpenMoodboardShowsTheHoleAtOnce() {
        val s = sticker("a", "Heat (1995)"); start(s); LinkArt.save(app, s)
        val vm = BoardViewModel(app)
        fun until(what: String, ok: () -> Boolean) { repeat(200) { if (ok()) return; shadowOf(Looper.getMainLooper()).idleFor(20, TimeUnit.MILLISECONDS); Thread.sleep(10) }; throw AssertionError("never happened: $what") }
        try {
            until("on the board") { vm.images["a"] != null && !vm.booting }
            val was = vm.images["a"]
            meet(mutableListOf(film("imdb:tt1", "Heat", 1995, 800L)))
            until("drawn again") { vm.images["a"] !== was }
            assertNotEquals(null, vm.images["a"])
        } finally { vm.viewModelScope.cancel() }
    }

    @Test
    fun theDoorOpensForNobodyElse() {
        val door: ContentProvider = Robolectric.setupContentProvider(TonightDoor::class.java)
        assertThrows(SecurityException::class.java) { door.call("meet", """{"films":[]}""", null) }
    }

    /** A stub is torn off once, in whichever of the two apps. */
    @Test
    fun aStubTornOffInOneAppIsOffInBoth() {
        start(sticker("a", "Heat (1995)"), sticker("b", "Dune (1984)")); val now = System.currentTimeMillis()
        fun tell(vararg whole: Boolean): List<String> {
            val films = JSONArray(listOf("Heat" to 1995, "Dune" to 1984).mapIndexed { i, (n, y) -> JSONObject().put("id", "imdb:tt$i").put("names", JSONArray(listOf(n))).put("year", y).put("minutes", 120).put("genres", JSONArray()).put("seen", now).put("whole", whole[i])
                .put("runs", JSONArray().put(JSONArray(listOf(now - 7_200_000, now)))) })
            val a = runBlocking { JSONObject(Together.meet(app, JSONObject().put("v", 2).put("films", films).put("shows", JSONArray()).toString()) { null }) }
            return a.optJSONArray("torn")?.let { t -> (0 until t.length()).map { t.getString(it) } }.orEmpty()
        }
        fun whole(id: String) = runBlocking { TicketStore.load(app) }.films[id]?.whole
        assertEquals(emptyList<String>(), tell(true, true)); assertEquals(true to true, whole("a") to whole("b"))
        tell(false, true); assertEquals("torn in Tonight", false to true, whole("a") to whole("b"))
        runBlocking { TicketStore.update(app) { k -> k.copy(films = k.films + ("b" to k.films.getValue("b").copy(whole = false))) } }
        assertEquals("torn here", listOf("imdb:tt1"), tell(false, true)); assertEquals(false, whole("b"))
    }

    /** Known for days, then watched: first only its place arrives, then that it is seen. */
    @Test
    fun aFilmJustWatchedInTonightStillHasItsStub() {
        val now = System.currentTimeMillis()
        fun tell(seen: Long, whole: Boolean, at: Long = 0, vararg run: Long) {
            val f = JSONObject().put("id", "imdb:tt1").put("names", JSONArray(listOf("Heat"))).put("year", 1995).put("minutes", 120).put("genres", JSONArray()).put("seen", seen).put("whole", whole).put("at", at).put("of", 7_200_000L).put("began", now).put("last", now)
                .put("runs", if (run.isEmpty()) JSONArray() else JSONArray().put(JSONArray(run.toList())))
            runBlocking { Together.meet(app, JSONObject().put("v", 2).put("films", JSONArray().put(f)).put("shows", JSONArray()).toString()) { null } }
        }
        fun look() = runBlocking { Life().box(Library.load(app).stickers, TicketStore.load(app), System.currentTimeMillis()).all.single().look }
        tell(0, false); assertEquals(Look.WAITING, look()); tell(0, false, 3_000_000); assertEquals(Look.HALF, look())
        tell(now, true); assertEquals("jumped to the end: no evening, but a stub", Look.DONE, look())
        tell(now, true); tell(now, true, 0, now - 7_000_000, now); assertEquals(Look.DONE, look())
        tell(now, false); assertEquals("torn off there", Look.SEEN, look())
    }

    /** The very words Tonight uses about an episode. */
    @Test
    fun anEpisodeUnderWayAndItsEveningArrive() {
        val o = JSONObject().put("id", "anilist:5").put("names", JSONArray(listOf("Blue Lamp"))).put("year", 2024).put("anime", true).put("minutes", 24).put("have", JSONArray(listOf("1:1", "1:2"))).put("done", JSONObject().put("1:1", 2_000_000L))
            .put("runs", JSONObject().put("1:1", JSONArray().put(JSONArray(listOf(1_000_000L, 2_000_000L))))).put("now", JSONObject().put("episode", "1:2").put("at", 600_000L).put("of", 1_440_000L).put("last", 3_000_000L))
        runBlocking { Together.meet(app, JSONObject().put("v", 2).put("films", JSONArray()).put("shows", JSONArray().put(o)).toString()) { null } }
        val s = runBlocking { TicketStore.load(app) }.shows.single(); assertEquals(Place("1:2", 600_000, 1_440_000, 3_000_000), s.now); assertEquals(1_000_000L, s.runs.getValue("1:1").single().start); assertEquals(14, Life().passes(s).single().first.left)
    }

    /** Android may stop this app at any moment, also while a poster is still on its way. */
    @Test
    fun aStubSurvivesBeingStoppedHalfWay() {
        start(sticker("a", "Heat (1995)")); val now = System.currentTimeMillis()
        fun f(id: String, name: String, year: Int, seen: Long) = JSONObject().put("id", id).put("names", JSONArray(listOf(name))).put("year", year).put("minutes", 120).put("genres", JSONArray()).put("seen", seen).put("whole", seen > 0).put("poster", "https://x.test/p.jpg").put("runs", JSONArray())
        fun ask(vararg l: JSONObject, stop: Boolean = false) = runBlocking { runCatching { Together.meet(app, JSONObject().put("v", 2).put("films", JSONArray(l.toList())).put("shows", JSONArray()).toString()) { if (stop) throw InterruptedException("stopped") else null } } }
        ask(f("imdb:tt1", "Heat", 1995, 0)); assertTrue(ask(f("imdb:tt1", "Heat", 1995, now), f("imdb:tt2", "Dune", 1984, 0), stop = true).isFailure)
        ask(f("imdb:tt1", "Heat", 1995, now), f("imdb:tt2", "Dune", 1984, 0))
        assertEquals(Look.DONE, runBlocking { Life().box(Library.load(app).stickers, TicketStore.load(app), now) }.all.single { it.id == "a" }.look)
    }

    @Test
    fun theWayInLeadsToTheTicketOfThatFilm() {
        start(sticker("a", "Heat (1995)")); meet(mutableListOf(film("imdb:tt1", "Heat", 1995)))
        assertEquals("a", runBlocking { Together.sticker(app, "imdb:tt1") }); assertNull(runBlocking { Together.sticker(app, "imdb:tt9") })
    }
}
