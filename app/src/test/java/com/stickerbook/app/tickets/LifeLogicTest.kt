package com.stickerbook.app.tickets

import com.stickerbook.app.data.Sticker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** What happens to a ticket, from the day it's added to its last hole. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LifeLogicTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()
    private val zone = ZoneId.of("Asia/Kolkata")
    private val life = Life(zone)
    private fun at(m: Int, d: Int, h: Int, min: Int = 0) = LocalDateTime.of(2026, m, d, h, min).atZone(zone).toInstant().toEpochMilli()
    private val now = at(12, 24, 20)
    private fun film(id: String, seen: Long = 0, info: String = "2024 · 2h · Drama", added: Long = 1) = Sticker(id, "all", 1.45f, 0f, added, kind = "link", title = id, ltype = "Movie", watched = seen, info = info, cols = listOf("all"))
    private fun run(vararg t: Long) = Run(t.toList().chunked(2).map { (a, b) -> Stretch(a, b) })
    private fun box(films: List<Sticker>, k: Kept = Kept()) = life.box(films, k, now)
    private fun Box.names(i: Int) = piles[i].map { it.title }

    @Test
    fun everyTicketIsInItsOwnState() {
        val k = Kept(mapOf(
            "half" to Extra("imdb:tt1", true, at = 79 * 60_000L, of = 131 * 60_000L, began = at(12, 19, 22), last = at(12, 23, 1)),
            "over" to Extra("imdb:tt2", true, runs = listOf(run(at(12, 24, 17), at(12, 24, 19))), whole = true),
            "coming" to Extra(out = "2027-01-05"), "left" to Extra(at = 1000, of = 9000, last = 5, gaveUp = 6), "bye" to Extra("imdb:tt3", true),
        ))
        val b = box(listOf(film("half"), film("over", at(12, 24, 19)), film("coming"), film("left"), film("bye", added = 3), film("wait", added = 2), film("old", at(3, 2, 21))), k)
        assertEquals(listOf("over", "half"), b.names(0)); assertEquals(listOf("bye", "wait", "coming"), b.names(1)); assertEquals(listOf("old", "left"), b.names(3))
        assertEquals(listOf(Look.DONE, Look.HALF), b.piles[0].map { it.look }); assertEquals(listOf(Look.WAITING, Look.WAITING, Look.ADVANCE), b.piles[1].map { it.look }); assertEquals(listOf(Look.SEEN, Look.LEFT), b.piles[3].map { it.look })
        val half = b.piles[0][1]; assertEquals(52, half.left); assertEquals(LocalDate.of(2026, 12, 19), half.began); assertEquals("imdb:tt1", half.play)
        assertEquals(12, b.piles[1][2].toGo); assertEquals("ADVANCE TICKET · DRAMA", b.piles[1][2].facts); assertEquals("imdb:tt3", b.piles[1][0].play); assertNull(b.piles[1][1].play)
        assertEquals("the number it would get", listOf(3, 4, 5), b.piles[1].map { it.no })
        assertEquals(listOf("Now", "Next", "Coming", "March", "Gave up"), b.parts.map { it.name }); assertEquals("each once", 7, b.all.map { it.key }.distinct().size)
        assertEquals(0, b.first); assertEquals(0, Box.EMPTY.first)
    }

    /** Midnight doesn't cut an evening in two. */
    @Test
    fun aFilmThatEndsAtOneBelongsToTheEveningBefore() {
        val c = box(listOf(film("a", at(12, 20, 1, 8))), Kept(mapOf("a" to Extra(runs = listOf(run(at(12, 19, 22, 40), at(12, 19, 23, 30), at(12, 19, 23, 50), at(12, 20, 1, 8))))))).piles[3].single()
        assertEquals(LocalDate.of(2026, 12, 19), c.day); assertEquals(listOf(Stretch(at(12, 19, 23, 30), at(12, 19, 23, 50))), c.run!!.breaks); assertEquals(1, c.run!!.sittings.size)
        assertEquals("over two nights", 2, run(at(12, 18, 23), at(12, 19, 0), at(12, 19, 22), at(12, 19, 23)).sittings.size)
        assertEquals("a film marked by hand keeps its day", LocalDate.of(2026, 12, 20), box(listOf(film("a", at(12, 20, 1)))).piles[3].single().day)
    }

    @Test
    fun aStubLeftOnIsTornTheNextDay() {
        val k = Kept(mapOf("a" to Extra(runs = listOf(run(at(12, 23, 15), at(12, 23, 17))), whole = true)))
        assertEquals(Look.SEEN, box(listOf(film("a", at(12, 23, 17))), k).piles[3].single().look)
    }

    @Test
    fun watchedAgainKeepsTheFirstDay() {
        val k = Kept(mapOf("a" to Extra(runs = listOf(run(at(2, 14, 21), at(2, 14, 23)), run(at(8, 2, 21), at(8, 2, 23)), run(at(12, 19, 21, 40), at(12, 19, 23, 34))))))
        val b = box(listOf(film("a", at(2, 14, 23)), film("b", at(12, 1, 21))), k); val c = b.piles[3].first()
        assertEquals("a", c.title); assertEquals(3, c.times); assertEquals(1, c.no); assertEquals(listOf(LocalDate.of(2026, 2, 14), LocalDate.of(2026, 8, 2), LocalDate.of(2026, 12, 19)), c.days); assertEquals(at(12, 19, 21, 40), c.run!!.start)
        val moved = life.times(film("a", at(2, 10, 23)), k.films["a"]!!.copy(was = at(2, 14, 23)))
        assertEquals("another first day chosen by hand", listOf(at(2, 10, 23), at(8, 2, 23), at(12, 19, 23, 34)), moved.map { it.first }); assertNull("its hours no longer count", moved[0].second)
    }

    @Test
    fun aMarathonStaysJoined() {
        fun e(a: Long, b: Long) = Extra(runs = listOf(run(a, b)))
        val k = Kept(mapOf("cat" to e(at(12, 12, 19, 10), at(12, 12, 20, 48)), "wall" to e(at(12, 12, 21, 5), at(12, 12, 23, 7)), "chai" to e(at(12, 12, 23, 30), at(12, 13, 1, 28)), "alone" to e(at(12, 14, 20), at(12, 14, 22))))
        val b = box(listOf(film("cat", at(12, 12, 20, 48)), film("wall", at(12, 12, 23, 7)), film("chai", at(12, 13, 1, 28)), film("alone", at(12, 14, 22))), k)
        assertEquals(listOf(Look.SEEN, Look.STRIP), b.piles[3].map { it.look }); val s = b.piles[3][1]
        assertEquals(listOf("cat", "wall", "chai"), s.strip.map { it.title }); assertEquals(LocalDate.of(2026, 12, 12), s.day); assertEquals(at(12, 13, 1, 28) - at(12, 12, 19, 10), s.run!!.let { it.end - it.start })
        assertEquals("4 FILMS · 8H 00M", b.parts.single().words)
    }

    @Test
    fun aHoleForEveryEpisode() {
        val s = Show("imdb:tt9", "Lantern Town", 2025, true, 24, mapOf(1 to 12, 2 to 12, 3 to 12), (1..12).associate { "1:$it" to at(11, it, 20) } + (1..8).associate { "2:$it" to at(12, it, 20) }, have = setOf("2:9", "2:10"), tonight = "anilist:9")
        val b = box(emptyList(), Kept(shows = listOf(s)))
        assertEquals("what you're watching now", listOf(2), b.piles[0].map { it.pass!!.season }); assertEquals("the third isn't begun, so it waits", listOf(2, 1), b.piles[2].map { it.pass!!.season })
        val p = b.piles[0].single(); assertEquals(9, p.pass!!.next); assertEquals(8, p.pass!!.holes.size); assertEquals("anilist:9", p.play); assertEquals("SEASON 2 · ANIME", p.facts); assertEquals(LocalDate.of(2026, 12, 1), p.began)
        val done = box(emptyList(), Kept(shows = listOf(s.copy(hand = (9..12).associate { "2:$it" to now })))); assertEquals("after a full one comes the next", listOf(3, 2, 1), done.piles[2].map { it.pass!!.season }.sortedDescending()); assertTrue(done.piles[0].isEmpty())
        assertEquals("filled in again", 8, box(emptyList(), Kept(shows = listOf(s.copy(hand = mapOf("2:8" to 0L))))).piles[0].single().pass!!.next)
    }

    @Test
    fun aShowSeenToTheEndIsTornAsOne() {
        fun eps(s: Int, n: Int, m: Int) = (1..n).associate { "$s:$it" to at(m, it, 20) }
        val s = Show("imdb:tt9", "Lantern Town", 2025, true, 24, mapOf(1 to 12, 2 to 12), eps(1, 12, 11) + eps(2, 11, 12), sticker = "s")
        assertTrue("one episode is missing", life.passes(s).none { it.first.full })
        val all = s.copy(done = eps(1, 12, 11) + eps(2, 12, 12)); val b = box(listOf(film("s").copy(note = "Wow")), Kept(shows = listOf(all)))
        val k = b.piles[2].single(); assertTrue(k.full); assertTrue(Face.stub(k)); assertEquals("2 SEASONS · 24 EPISODES", k.whole!!.words); assertEquals("the pass with the last episode", 2, k.pass!!.season); assertTrue("it waits for your hand", b.piles[3].isEmpty())
        val torn = life.tear(all, now); val t = box(listOf(film("s").copy(note = "Wow")), Kept(shows = listOf(torn)))
        assertTrue(t.piles[2].isEmpty() && t.piles[0].isEmpty()); val seen = t.piles[3].single(); assertEquals(k.whole!!.key, seen.key); assertEquals(Look.SEEN, seen.look); assertEquals("Wow", seen.note); assertEquals(24 * 24, seen.minutes)
        assertEquals(LocalDate.of(2026, 12, 12) to LocalDate.of(2026, 11, 1), seen.day to seen.began); assertEquals("1 SHOW · 9H 36M", t.parts.single().words)
        assertEquals("kept", torn, Kept.parse(Kept(shows = listOf(torn)).text()).shows.single())
        // an episode seen again changes nothing
        assertTrue(life.passes(torn.copy(done = torn.done + ("1:3" to now))).isEmpty()); assertEquals(seen.day, life.whole(torn.copy(done = torn.done + ("1:3" to now)))!!.day)
        // a new season comes back by itself, and is torn onto the same ticket
        val more = torn.copy(seasons = torn.seasons + (3 to 2)); assertEquals(listOf(3 to 1), life.passes(more).map { it.first.pass!!.season to it.second }); assertEquals(24, life.whole(more)!!.whole!!.episodes)
        val end = more.copy(hand = mapOf("3:1" to now, "3:2" to now)); life.passes(end).single().first.let { assertTrue(it.full); assertEquals(26, it.whole!!.episodes); assertEquals("undone, it is as it was", torn.torn, it.whole!!.was) }
        assertEquals("3 SEASONS · 26 EPISODES", life.whole(life.tear(end, now))!!.whole!!.words)
        // a pass that grows
        val long = life.tear(Show("x", "X", seasons = mapOf(1 to 30), done = eps(1, 30, 10)), now); assertTrue(life.passes(long).isEmpty())
        life.passes(long.copy(seasons = mapOf(1 to 31))).single().first.pass!!.let { assertEquals(31, it.next) }; assertTrue(life.passes(long.copy(seasons = mapOf(1 to 31), hand = mapOf("1:31" to now))).single().first.full)
        // as long as nobody has looked up how many there are, three on the phone aren't all of them
        val some = Show("y", "Y", done = eps(1, 3, 10), have = setOf("1:1")); assertTrue(life.passes(some).none { it.first.full }); assertTrue(life.passes(some.copy(looked = 5)).single().first.full)
    }

    @Test
    fun aShowHasEverythingAMovieHas() {
        val s = Show("x", "X", 2025, false, 24, mapOf(1 to 4), mapOf("1:1" to at(12, 1, 21, 24), "1:2" to at(12, 1, 21, 50), "1:3" to at(12, 3, 0, 30)), have = setOf("1:4"), tonight = "tvmaze:1",
            runs = mapOf("1:1" to listOf(run(at(12, 1, 21), at(12, 1, 21, 24))), "1:2" to listOf(run(at(12, 1, 21, 26), at(12, 1, 21, 50))), "1:3" to listOf(run(at(12, 3, 0, 6), at(12, 3, 0, 30)))), now = Place("1:4", 9 * 60_000L, 24 * 60_000L, at(12, 20, 22)))
        fun k(x: Show) = life.passes(x).single().first
        // the episode under way
        k(s).let { assertEquals(4, it.pass!!.next); assertEquals(15, it.left); assertEquals(LocalDate.of(2026, 12, 20), it.day); assertEquals(0, life.passes(s).single().second) }
        k(s.copy(now = null)).let { assertEquals(0, it.left); assertEquals("half past twelve is still that evening", LocalDate.of(2026, 12, 2), it.day); assertEquals(at(12, 3, 0, 6), it.run!!.start); assertEquals(1, it.many) }
        val new = Show("y", "Y", seasons = mapOf(1 to 8), now = Place("1:1", 5, 100, now)); assertEquals("begun, though nothing was seen", 0 to 1, life.passes(new).single().let { it.second to it.first.pass!!.next })
        // seen, torn, and all of it once more
        val torn = life.tear(s.copy(done = s.done + ("1:4" to at(12, 20, 23)), now = null, runs = s.runs + ("1:4" to listOf(run(at(12, 20, 22, 30), at(12, 20, 23))))), at(12, 21, 9))
        life.whole(torn)!!.let { assertEquals(1, it.times); assertEquals(3, it.whole!!.nights); assertEquals(at(12, 20, 22, 30), it.run!!.start); assertEquals("tvmaze:1", it.play) }
        fun more(n: Int) = torn.copy(runs = torn.runs.mapValues { (e, l) -> if (e.last().digitToInt() <= n) l + run(at(12, 22, 20 ), at(12, 22, 20, 20)) else l })
        assertEquals("three of four isn't again", 1, life.whole(more(3))!!.times); life.whole(more(4))!!.let { assertEquals(2, it.times); assertEquals(LocalDate.of(2026, 12, 22), it.day); assertEquals(4, it.many) }
        // other days
        val moved = life.on(torn, life.whole(torn)!!, false, LocalDate.of(2026, 11, 30), now); life.whole(moved)!!.let { assertEquals(LocalDate.of(2026, 11, 30), it.day); assertEquals("not before it began", LocalDate.of(2026, 11, 30), it.began); assertEquals(null, it.run) }
        val half = s.copy(now = null); val on = life.on(half, k(half), false, LocalDate.of(2026, 11, 5), now); assertEquals(LocalDate.of(2026, 11, 5), k(on).day); assertEquals(3, k(on).pass!!.holes.size)
        assertEquals(LocalDate.of(2026, 10, 1) to LocalDate.of(2026, 12, 2), life.on(half, k(half), true, LocalDate.of(2026, 10, 1), now).let { k(it).began to k(it).day })
        // given up, until it goes on
        val left = half.copy(gaveUp = at(12, 10, 9)); assertEquals("3 OF 4 EPISODES", life.left(left)!!.whole!!.words); assertEquals(null, life.left(left.copy(now = s.now)))
        box(emptyList(), Kept(shows = listOf(left))).let { assertTrue(it.piles[2].isEmpty()); assertEquals(Look.LEFT, it.piles[3].single().look) }
        // everything seen, said by hand, and taken back
        val all = life.finish(half, now); assertEquals(4, life.whole(all)!!.whole!!.episodes); assertEquals(life.evening(now), life.whole(all)!!.day); assertEquals(half.done.keys, life.mend(all, null).seen.keys)
        val told2 = all.copy(done = all.seen.mapValues { now }, hand = emptyMap()); assertEquals("Tonight heard of it in between", half.done.keys, life.mend(told2, null).seen.keys)
        val newer = all.copy(seasons = mapOf(1 to 5), done = all.done + ("1:5" to now)); assertEquals("undoing a new episode keeps the old ones", newer.seen.keys, life.mend(life.tear(newer, now), all.torn).seen.keys)
        val full = left.copy(now = s.now, days = mapOf("1:1" to 7L), note = "So good", torn = torn.torn); assertEquals("kept", full, Kept.parse(Kept(shows = listOf(full)).text()).shows.single())
        // what Tonight says is added to what is known
        val told = TonightRules.seasons(Kept(shows = listOf(half)), listOf(Series("tvmaze:1", listOf("X"), 2025, 24, false, null, setOf("1:1", "1:4"), s.done, mapOf("1:1" to listOf(run(at(12, 23, 21), at(12, 23, 21, 24)))), s.now)), now).shows.single(); assertEquals(2, told.runs.getValue("1:1").size); assertEquals(3, told.runs.size); assertEquals(s.now, told.now)
    }

    @Test
    fun aLongShowGetsANewPassEvery25Episodes() {
        val s = Show("x", "Long One", seasons = mapOf(1 to 60), done = (1..27).associate { "1:$it" to now - it })
        assertEquals(listOf(1 to 25, 26 to 50), life.passes(s).map { it.first.pass!!.let { p -> p.from to p.to } }); assertEquals("EPISODES 26–50 · TV SHOW", life.passes(s)[1].first.facts)
        assertEquals("a new show shows its first pass", listOf(1 to 25), life.passes(s.copy(done = emptyMap())).map { it.first.pass!!.let { p -> p.from to p.to } })
        assertEquals("nobody knows how many: what is there", 3, Show("y", "Y", have = setOf("1:1", "1:3")).total(1))
    }

    @Test
    fun keptAsItWas() {
        val k = Kept(mapOf("a" to Extra("imdb:tt1", true, 1, 2, 3, 4, listOf(run(1, 2, 3, 4)), true, "2027-01-05", true, false, 7, 8, null, 9), "b" to Extra(show = "imdb:tt9"), "c" to Extra()),
            listOf(Show("imdb:tt9", "Name", 2020, true, 24, mapOf(1 to 12), mapOf("1:1" to 5L), mapOf("1:2" to 0L), setOf("1:3"), setOf("1:1"), "b", 9, 10, "anilist:4", "https://x")), mapOf("Drama" to listOf("a", "c")), setOf("a"), setOf("anilist:7"))
        assertEquals(k, Kept.parse(k.text())); assertEquals(Kept(), Kept.parse(Kept().text()))
    }

    @Test
    fun onlyFilmsOfOneKindAreCompared() {
        val seen = TicketRules(zone).of(listOf(film("a", 1, "Comedy"), film("b", 2, "Comedy, Drama"), film("c", 3, "Drama"), film("d", 4, "Comedy, Drama"), film("e", 5, "Horror")))
        assertEquals("Comedy", Better.kind("a", seen)); assertNull("only one", Better.kind("e", seen)); assertEquals("two is too few", null, Better.kind("a", seen.filter { it.id != "b" }))
        assertEquals("never compared: the latest", listOf("b", "a"), Better.others("d", "Comedy", seen, Kept())); assertEquals(listOf("a", "b"), Better.others("d", "Comedy", seen, Kept(best = mapOf("Comedy" to listOf("a", "gone", "b")))))
    }

    @Test
    fun itFindsItsPlaceInThreeQuestions() {
        val l = listOf("1", "2", "3", "4", "5", "6", "7")
        for (place in 0..7) {
            val a = ArrayList<Boolean?>(); while (true) { val q = Better.ask(l, a) ?: break; a += place <= l.indexOf(q) }
            assertTrue(a.size <= 3); assertEquals(place, Better.place("new", l, a).indexOf("new"))
        }
        assertEquals("neither: beside it", listOf("1", "2", "new", "3"), Better.place("new", listOf("1", "2", "3"), listOf(null))); assertNull(Better.ask(listOf("1", "2", "3"), listOf(null)))
        assertEquals("never more than three", null, Better.ask((1..100).map { "$it" }, listOf(true, true, true)))
    }

    @Test
    fun remindedOnTheMorningItComesOut() {
        assertEquals(LocalDateTime.of(2027, 1, 5, 10, 0).atZone(zone).toInstant().toEpochMilli(), life.remindAt(Extra(out = "2027-01-05"), film("a")))
        assertNull(life.remindAt(Extra(out = "2027-01-05", remind = false), film("a"))); assertNull(life.remindAt(Extra(out = "2027-01-05"), film("a", 5))); assertNull(life.remindAt(Extra(), film("a")))
    }

    // what Tonight tells

    @Test
    fun tonightsEveningsGoOntoTheTickets() {
        val r = run(at(12, 24, 17), at(12, 24, 19)); val f = Film("imdb:tt1", listOf("A"), 2024, 120, emptyList(), null, at(12, 24, 19), 0, 7_200_000, 0, at(12, 24, 19), listOf(r))
        val k = TonightRules.note(Kept(mapOf("gone" to Extra("imdb:tt5", true))), listOf(f), { "a" }, emptySet(), now)
        assertEquals(listOf(r), k.films["a"]!!.runs); assertTrue(k.films["a"]!!.whole); assertTrue(k.films["a"]!!.phone); assertEquals("deleted from the phone", false, k.films["gone"]!!.phone)
        val torn = k.film("a") { it.copy(whole = false) }; assertEquals("torn stays torn", torn, TonightRules.note(torn, listOf(f), { "a" }, setOf("a"), now))
        val again = TonightRules.note(torn, listOf(f.copy(runs = listOf(r, run(now - 9, now)))), { "a" }, setOf("a"), now).films["a"]!!; assertEquals(2, again.runs.size); assertEquals("a second time only punches a hole", false, again.whole)
    }

    @Test
    fun tonightsEpisodesPunchHoles() {
        val s = Series("anilist:9", listOf("Lantern Town"), 2025, 24, true, null, setOf("1:1", "1:2", "1:3"), mapOf("1:1" to now - 5))
        val k = TonightRules.seasons(Kept(), listOf(s), now); assertEquals("nothing to replay the first time", emptySet<String>(), k.shows.single().fresh); assertEquals(k, TonightRules.seasons(k, listOf(s), now))
        assertEquals(setOf("1:2"), TonightRules.seasons(k, listOf(s.copy(done = s.done + ("1:2" to now))), now).shows.single().fresh)
        // punched by hand: Tonight is asked to mark it, and then it's Tonight's
        val h = k.show("anilist:9") { it.copy(hand = mapOf("1:3" to now, "2:1" to now, "1:1" to 0L)) }
        assertEquals(mapOf("anilist:9" to mapOf("1:3" to true, "1:1" to false)), TonightRules.wishes(h, listOf(s)))
        val after = TonightRules.seasons(h, listOf(s.copy(done = mapOf("1:3" to now))), now); assertEquals("only what Tonight doesn't have is still by hand", mapOf("2:1" to now), after.shows.single().hand); assertTrue(TonightRules.wishes(after, listOf(s.copy(done = mapOf("1:3" to now)))).isEmpty())
        assertEquals("thrown away stays away", emptyList<Show>(), TonightRules.seasons(Kept(gone = setOf("anilist:9")), listOf(s), now).shows)
        val own = Kept(shows = listOf(Show("imdb:tt9", "Lantern Town", 2025, sticker = "s"))); assertEquals("the one added by hand is the same", listOf("imdb:tt9" to "anilist:9"), TonightRules.seasons(own, listOf(s), now).shows.map { it.id to it.tonight })
        assertEquals("deleted from the phone, the holes stay", 1, TonightRules.seasons(k, emptyList(), now).shows.single().let { assertTrue(it.have.isEmpty()); it.seen.size })
    }

    // what the film service answers

    @Test
    fun readsTheFilmService() {
        val m = Cinema.known("""{"meta":{"id":"tt1","name":"Far Hills","year":"2027","runtime":"140 min","genres":["Adventure","Science Fiction"],"director":["Ada L"],"released":"2027-01-05T00:00:00.000Z"}}""", false)!!
        assertEquals("2027 · 2h 20m · Adventure, Sci-Fi · Dir. Ada L", m.info); assertEquals(LocalDate.of(2027, 1, 5), m.out); assertEquals("OUT 5 JAN 27", m.line(LocalDate.of(2026, 12, 24))); assertEquals("2027 · 2H 20M · ADVENTURE", m.line(LocalDate.of(2027, 1, 5)))
        val s = Cinema.known("""{"meta":{"id":"tt2","name":"Mango High","genres":["Animation","Action"],"country":"Japan","runtime":"24 min","releaseInfo":"2020-","videos":[{"season":0,"number":1,"released":"2020-01-01T00:00:00Z"},{"season":1,"episode":1,"released":"2020-01-01T00:00:00Z"},{"season":1,"episode":2,"released":"2020-01-08T00:00:00Z"},{"season":2,"episode":1,"released":null}]}}""", true)!!
        assertTrue(s.anime); assertEquals("specials and what has no date don't count", mapOf(1 to 2), s.seasons); assertEquals("ANIME · 1 SEASON · 2020", s.line(LocalDate.of(2026, 1, 1))); assertNull(Cinema.known("""{"meta":{}}""", true))
        val l = Cinema.sort("mango", Cinema.found("""{"metas":[{"id":"tt3","name":"The Mango Boat","releaseInfo":"2021"},{"id":"tt4","name":"Mango","releaseInfo":"2016"},{"id":"kitsu:1","name":"Mango"}]}""", false), Cinema.found("""{"metas":[{"id":"tt5","name":"Mango High"}]}""", true))
        assertEquals(listOf("tt4", "tt5", "tt3"), l.map { it.id }); assertEquals("tt4", Cinema.same(l, listOf("mango"), 2017, false)?.id); assertNull(Cinema.same(l, listOf("mango"), 2019, false)); assertNull(Cinema.same(l, listOf("mango"), 2016, true))
    }
}
