package com.stickerbook.app.tickets

import com.stickerbook.app.data.Sticker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class TicketLogicTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val box = TicketRules(zone)
    private fun at(y: Int, m: Int, d: Int, h: Int = 21) = LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()
    private fun film(id: String, seen: Long, info: String = "", stars: Int = 0, title: String = id, type: String = "Movie") =
        Sticker(id, "all", 1.45f, 0f, 1L, kind = "link", title = title, ltype = type, watched = seen, info = info, rating = stars, cols = listOf("all"))

    @Test
    fun onlySeenFilmsNumberedInTheOrderTheyWereSeen() {
        val t = box.of(listOf(film("b", at(2026, 12, 14)), film("no", 0L), film("a", at(2026, 11, 2)), film("song", 5L, type = "Music"), film("c", at(2026, 12, 20))))
        assertEquals(listOf("c" to 3, "b" to 2, "a" to 1), t.map { it.id to it.no })
    }

    @Test
    fun readsWhatThePageSaid() {
        val t = box.of(listOf(film("x", 1L, "2014 · 2h 49m · Adventure, Drama · Dir. Christopher Nolan", 5, "Interstellar (2014)"))).single()
        assertEquals("Interstellar", t.title); assertEquals("2014", t.year); assertEquals(169, t.minutes); assertEquals("Christopher Nolan", t.by); assertEquals("2014 · 2H 49M", t.facts)
        val less = box.of(listOf(film("y", 1L, "", 0, "RRR (2022)"))).single()
        assertEquals("RRR", less.title); assertEquals("2022", less.facts)
        assertEquals("", box.of(listOf(film("z", 1L, title = "1917"))).single().facts); assertEquals("1917", box.of(listOf(film("z", 1L, title = "1917"))).single().title)
        assertEquals(120, box.of(listOf(film("w", 1L, "2h"))).single().minutes); assertEquals(95, box.of(listOf(film("w", 1L, "95m"))).single().minutes)
    }

    @Test
    fun byMonthWithFilmsAndHours() {
        val t = box.of(listOf(film("a", at(2025, 12, 30), "1h 10m"), film("b", at(2026, 12, 1), "2h"), film("c", at(2026, 12, 20), "2h 5m"), film("d", at(2026, 10, 3))))
        val g = box.latest(t, LocalDate.of(2026, 12, 23))
        assertEquals(listOf("December", "October", "December 2025"), g.map { it.name })
        assertEquals(listOf("2 FILMS · 4H 05M", "1 FILM", "1 FILM · 1H 10M"), g.map { it.words })
        assertEquals(listOf("c", "b"), g[0].tickets.map { it.id })
    }

    @Test
    fun bestFirstTheUnratedLast() {
        val t = box.of(listOf(film("a", 1L, stars = 4), film("b", 2L), film("c", 3L, stars = 5), film("d", 4L, stars = 4)))
        val g = box.best(t)
        assertEquals(listOf(5, 4, 0), g.map { it.stars }); assertEquals(listOf("d", "a"), g[1].tickets.map { it.id })
    }

    @Test
    fun aChangedDateKeepsTheHourAndIsNeverInTheFuture() {
        val now = at(2026, 12, 23, 18)
        assertEquals(at(2026, 12, 5, 21), box.on(at(2026, 12, 20, 21), LocalDate.of(2026, 12, 5), now))
        assertEquals(now, box.on(at(2026, 12, 20, 21), LocalDate.of(2026, 12, 23), now))
    }

    /** The widget goes round, and a film just seen always comes to the top. */
    @Test
    fun theTopOfThePile() {
        val t = box.of(listOf(film("a", 1L), film("b", 2L), film("c", 3L)))
        assertEquals(listOf("c", "b", "a"), box.pile(t, null).map { it.id })
        assertEquals(listOf("b", "a", "c"), box.pile(t, "b").map { it.id })
        assertEquals(listOf("a", "c", "b"), box.pile(t, "a").map { it.id })
        assertEquals("taken back", listOf("c", "b", "a"), box.pile(t, "gone").map { it.id })
        assertEquals(3, box.pile(box.of((1..9).map { film("f$it", it.toLong()) }), null).size)
        assertEquals("b", box.next(t, null)); assertEquals("c", box.next(t, "a")); assertEquals(null, box.next(emptyList(), null))
    }

    @Test
    fun redrawnOnlyWhenATicketChanged() {
        val a = listOf(film("a", 1L), film("b", 0L))
        assertFalse(box.differ(a, a.map { it.copy(caption = "x", fav = true) }))
        assertFalse(box.differ(a, a + film("c", 0L)))
        assertTrue(box.differ(a, a.map { it.copy(watched = 5L) })); assertTrue(box.differ(a, a.map { it.copy(rating = 3) })); assertTrue(box.differ(a, a.drop(1)))
    }
}
