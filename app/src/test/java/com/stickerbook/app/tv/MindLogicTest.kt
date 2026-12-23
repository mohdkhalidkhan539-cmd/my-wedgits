package com.stickerbook.app.tv

import com.stickerbook.app.spend.Money
import com.stickerbook.app.spend.Spend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class MindLogicTest {
    private val zone = ZoneId.of("Asia/Kolkata"); private val min = 60_000L
    private fun at(h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, 23, h, m).atZone(zone).toInstant().toEpochMilli()
    private fun life(h: Int, m: Int = 0) = Life(now = at(h, m), hour = h, minute = m, live = true)
    private val news = News()
    private fun show(l: Life, n: News = news, chosen: Channel? = null, since: Long = 0L, pokes: Int = 0) = Mind.show(l, n, chosen, since, pokes)

    @Test
    fun whatIsGoingOnNow() {
        assertEquals(Channel.WORK, show(life(11).copy(working = 80 * min, music = true)).channel)
        assertTrue("headphones", show(life(11).copy(working = 80 * min, music = true)).phones)
        assertFalse(show(life(11).copy(working = 80 * min)).phones)
        assertEquals("WORK 1:20", show(life(11).copy(working = 80 * min)).osd)
        assertEquals(Pose.DANCE, show(life(11).copy(music = true)).pose)
        assertEquals("chai after work", Pose.CUP, show(life(15).copy(rest = 12 * min)).pose)
        assertEquals("not for hours", Channel.HOME, show(life(15).copy(rest = 50 * min)).channel)
        assertEquals("BREAK 12 MIN", show(life(15).copy(rest = 12 * min)).osd)
    }

    @Test
    fun nightAndEvening() {
        val s = show(life(23, 48)); assertEquals(Pose.SLEEP, s.pose); assertTrue(s.night); assertFalse(s.lamp); assertEquals("11:48 PM", s.osd)
        assertEquals(Pose.SLEEP, show(life(3)).pose); assertNotEquals(Pose.SLEEP, show(life(7)).pose)
        val late = show(life(23, 30).copy(working = 125 * min)); assertTrue(late.lamp && late.night); assertEquals(Pose.SIT, late.pose); assertEquals("WORK 2:05", late.osd)
        assertTrue(show(life(18)).eve); assertFalse(show(life(12)).eve || show(life(12)).night); assertTrue(show(life(20)).night)
        assertFalse("a clock that nobody moves on would be wrong", show(life(23, 48).copy(live = false)).osd.contains(":"))
    }

    @Test
    fun askedForAWalkOnlyInTheEveningAndOnlyWithFewSteps() {
        assertEquals("1200 STEPS", show(life(18).copy(steps = 1200, goal = 8000)).osd); assertEquals(Channel.STEPS, show(life(18).copy(steps = 1200, goal = 8000)).channel)
        assertEquals(Channel.HOME, show(life(12).copy(steps = 1200, goal = 8000)).channel); assertEquals(Channel.HOME, show(life(18).copy(steps = 5000, goal = 8000)).channel)
        assertEquals("steps not counted", Channel.HOME, show(life(18).copy(steps = 0, goal = 0)).channel)
    }

    @Test
    fun somethingNewComesFirstForAFewMinutes() {
        val l = life(12).copy(working = 10 * min, film = 24, filmAt = at(11, 58))
        assertEquals("TICKET 024", show(l).osd); assertEquals(Pose.POPCORN, show(l).pose)
        assertEquals(Channel.WORK, show(l.copy(now = at(12, 10))).channel)
        assertEquals("the newest one", Pose.REACH, show(l.copy(stickerAt = at(11, 59))).pose)
        assertEquals(Pose.CHEER, show(life(12).copy(tasks = 4, done = 4), News(tasksAt = at(11, 58))).pose)
        assertEquals(Pose.LIE, show(life(12).copy(steps = 8100, goal = 8000), News(goalAt = at(11, 58))).pose)
        assertEquals("TODAY RS 2340", show(life(12).copy(spent = 2340), News(costAt = at(11, 58))).osd)
    }

    /** Noticed once a day, forgotten when it is no longer true. */
    @Test
    fun noticing() {
        val a = life(12).copy(tasks = 2, done = 2, steps = 9000, goal = 8000, costly = true)
        val n = Mind.notice(News(), a, "d1"); assertEquals(News("d1", a.now, a.now, a.now), n)
        assertEquals("still the same", n, Mind.notice(n, a.copy(now = a.now + min), "d1"))
        assertEquals("a tick taken back", 0L, Mind.notice(n, a.copy(done = 1), "d1").tasksAt)
        assertEquals("nothing to do is not all done", 0L, Mind.notice(News(), a.copy(tasks = 0, done = 0), "d1").tasksAt)
        assertEquals(News("d2"), Mind.notice(n, life(1), "d2"))
    }

    @Test
    fun theKnob() {
        val l = life(12)
        for (c in Channel.entries) { val s = show(l, chosen = c, since = l.now - 1000); assertEquals(c, s.channel); assertTrue(s.say.isNotBlank() && s.short.isNotBlank()) }
        assertEquals("back by itself", Channel.HOME, show(l, chosen = Channel.SPEND, since = l.now - 3 * min).channel)
        assertEquals("something newer than the turn", Channel.TICKETS, show(l.copy(film = 3, filmAt = l.now - 500), chosen = Channel.SPEND, since = l.now - 1000).channel)
        assertEquals(Channel.MUSIC, Channel.WORK.next()); assertEquals(Channel.WORK, Channel.HOME.next())
        assertEquals("MUSIC OFF", show(l, chosen = Channel.MUSIC, since = l.now).osd); assertEquals("TODAY RS 0", show(l, chosen = Channel.SPEND, since = l.now).osd)
    }

    /** He follows the widget used last, until another one is used. */
    @Test
    fun theWidgetUsedLast() {
        val l = life(14).copy(working = 80 * min, music = true, film = 3)
        fun s(x: Life, c: Channel, ago: Long, n: News = news, chosen: Channel? = null, since: Long = 0L) = Mind.show(x, n, chosen, since, 0, c, x.now - ago)
        for (c in Channel.entries) assertEquals("even while working", c, s(l, c, 3 * 60 * min).channel)
        assertEquals("the knob was turned later", Channel.TASKS, s(l, Channel.STEPS, min, chosen = Channel.TASKS, since = l.now - 1000).channel)
        assertEquals("the knob was turned before", Channel.STEPS, s(l, Channel.STEPS, 1000, chosen = Channel.TASKS, since = l.now - min).channel)
        assertEquals("news after it", Channel.TICKETS, s(l.copy(filmAt = l.now - 500), Channel.BOARD, min).channel)
        assertEquals("news before it", Channel.BOARD, s(l.copy(filmAt = l.now - min), Channel.BOARD, 500).channel)
        assertEquals("and when the news is old", Channel.BOARD, s(l.copy(filmAt = l.now - 6 * min), Channel.BOARD, 7 * min).channel)
        val night = life(23, 30)
        assertEquals(Channel.STEPS, s(night, Channel.STEPS, 2 * min).channel); assertEquals("then he sleeps", Pose.SLEEP, s(night, Channel.STEPS, 11 * min).pose)
        assertEquals("a new day", Channel.HOME, s(life(8), Channel.STEPS, 10 * 60 * min).channel); assertEquals(Channel.STEPS, s(life(8), Channel.STEPS, 60 * min).channel)
    }

    /** The film roll: ready to take today's photo, glad when it is there, and never a word about a day without one. */
    @Test
    fun todaysPhoto() {
        val l = life(14).copy(photos = 22, days = 31, snapped = true)
        val s = show(l.copy(photoAt = l.now - min)); assertEquals(Channel.FILM, s.channel); assertEquals(Pose.SNAP, s.pose); assertEquals("FILM 22/31", s.osd)
        assertEquals("old news", Channel.HOME, show(l.copy(photoAt = l.now - 6 * min)).channel)
        assertEquals("he doesn't ask for it by himself", Channel.HOME, show(life(21).copy(photos = 0)).channel)
        val none = show(life(14).copy(photos = 21), chosen = Channel.FILM, since = at(14)); assertEquals(Pose.STAND, none.pose); assertEquals("FILM 21/31", none.osd)
        assertFalse(listOf("miss", "forgot", "should").any { it in none.say.lowercase() })
    }

    @Test
    fun poked() {
        val l = life(12)
        assertEquals(Pose.WAVE, show(l, pokes = 1).pose); assertEquals(Pose.CROSS, show(l, pokes = 3).pose); assertEquals("3 POKES", show(l, pokes = 3).osd)
        assertEquals("he goes on working", Pose.SIT, show(l.copy(working = min), pokes = 1).pose); assertNotEquals(show(l.copy(working = min)).say, show(l.copy(working = min), pokes = 1).say)
        assertEquals("and sleeping", Pose.SLEEP, show(life(2), pokes = 5).pose)
    }

    @Test
    fun aCostlyDayIsMeasuredByTheirOwnDays() {
        val today = LocalDate.of(2026, 12, 23)
        fun s(back: Long, n: Int, bill: String? = null) = Spend("$back$n$bill", today.minusDays(back).toString(), 0L, n, bill = bill)
        val usual = (1L..8L).map { s(it, 300 + it.toInt() * 10) }
        assertFalse(Mind.costly(Money(usual + s(0, 500)), today)); assertTrue(Mind.costly(Money(usual + s(0, 900)), today))
        assertFalse("an EMI is no shopping", Mind.costly(Money(usual + s(0, 9000, "emi")), today))
        assertFalse("too little known", Mind.costly(Money(usual.take(3) + s(0, 9000)), today))
        assertFalse("small days", Mind.costly(Money((1L..8L).map { s(it, 20) } + s(0, 60)), today))
    }

    /** Every pose fits the room and moves; every line fits the screen. */
    @Test
    fun theRoom() {
        val shows = Channel.entries.flatMap { c -> listOf(8, 14, 18, 23).map { h -> show(life(h), chosen = c, since = at(h)) } } + listOf(show(life(12).copy(working = 1L, music = true)), show(life(12), pokes = 3), show(life(12).copy(film = 1, filmAt = at(12))), show(life(12).copy(stickerAt = at(12))), show(life(12).copy(photos = 22, snapped = true, photoAt = at(12))))
        for (s in shows) { val a = Room.grid(s, 0); assertEquals(Room.H, a.size); assertTrue(a.all { it.size == Room.W }); assertFalse("$s stands still", a.indices.all { a[it].contentEquals(Room.grid(s, 1)[it]) }); assertTrue(s.say, s.say.length <= 30); assertTrue(s.short, s.short.length <= 16) }
        assertNull(shows.find { it.osd.length > 15 }?.osd)
    }
}
