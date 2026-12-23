package com.stickerbook.app.work

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

/** Every rule about worked time. */
class WorkLogicTest {
    private val z: ZoneId = ZoneId.of("Asia/Kolkata")
    private fun t(day: Int, h: Int, m: Int = 0, s: Int = 0) = LocalDateTime.of(2026, 12, day, h, m, s).atZone(z).toInstant().toEpochMilli()
    private fun d(day: Int): LocalDate = LocalDate.of(2026, 12, day)
    private fun sit(id: String, day: Int, h: Int, m: Int, h2: Int, m2: Int) = Sitting(id, t(day, h, m), t(day, h2, m2))
    private val r = WorkRules(z)
    private val min = 60_000L

    @Test
    fun startAndStop() {
        val on = r.start(Work(), t(23, 16, 10))
        assertEquals(t(23, 16, 10), on.running?.start)
        assertEquals("a second START changes nothing", on, r.start(on, t(23, 16, 20)))
        val off = r.stop(on, t(23, 17, 30))
        assertNull(off.running)
        assertEquals(80 * min, r.day(off, d(23), t(23, 18)))
        assertEquals("a second STOP changes nothing", off, r.stop(off, t(23, 19)))
    }

    @Test
    fun aTapByMistakeLeavesNothing() {
        val on = r.start(Work(), t(23, 16))
        assertEquals(emptyList<Sitting>(), r.stop(on, t(23, 16, 0, 40)).sittings)
        assertEquals(1, r.stop(on, t(23, 16, 1)).sittings.size)
    }

    @Test
    fun theClockSetBackNeverCountsBelowZero() {
        val on = r.start(Work(), t(23, 16))
        assertEquals(0L, r.day(on, d(23), t(23, 15)))
        assertEquals(emptyList<Sitting>(), r.stop(on, t(23, 15)).sittings)
    }

    @Test
    fun aRunningSittingCountsAndBreaksDoNot() {
        val w = Work(listOf(sit("a", 23, 10, 15, 11, 35), sit("b", 23, 13, 45, 15, 45), Sitting("c", t(23, 16, 10), null)))
        assertEquals(280 * min, r.day(w, d(23), t(23, 17, 30)))
        assertEquals(listOf(null, 130 * min, 25 * min), r.breaks(r.on(w, d(23), t(23, 17, 30)), t(23, 17, 30)))
    }

    @Test
    fun aSittingPastMidnightBelongsToBothDays() {
        val w = Work(listOf(Sitting("a", t(22, 23), t(23, 1, 30))))
        assertEquals(60 * min, r.day(w, d(22), t(23, 9)))
        assertEquals(90 * min, r.day(w, d(23), t(23, 9)))
        assertEquals(listOf("a"), r.on(w, d(23), t(23, 9)).map { it.id })
        assertEquals("ends exactly at midnight: not the next day's", emptyList<Sitting>(), r.on(Work(listOf(Sitting("a", t(22, 23), t(23, 0)))), d(23), t(23, 9)))
    }

    @Test
    fun sinceWhen() {
        val w = Work(listOf(sit("a", 22, 10, 0, 11, 0)))
        assertNull("yesterday's stop is no break", r.breakSince(w, t(23, 9)))
        assertEquals(t(22, 11), r.breakSince(w, t(22, 12)))
        assertNull(r.breakSince(r.start(w, t(22, 12)), t(22, 13)))
    }

    @Test
    fun weekAgainstLastWeek() {
        // the 23rd is a Wednesday
        val w = Work(listOf(sit("a", 14, 9, 0, 12, 0), sit("b", 16, 9, 0, 19, 0), sit("c", 18, 9, 0, 19, 0), sit("d", 21, 9, 0, 13, 0), sit("e", 23, 9, 0, 11, 0)))
        assertEquals(d(21), r.monday(d(23)))
        assertEquals(listOf(240L, 0L, 120L, 0L, 0L, 0L, 0L), r.week(w, d(21), t(23, 12)).map { it / min })
        assertEquals("only as far as Wednesday noon", (3 + 3) * 60 * min, r.lastWeekByNow(w, t(23, 12)))
    }

    @Test
    fun month() {
        val w = Work(listOf(sit("a", 1, 9, 0, 16, 0), sit("b", 2, 9, 0, 10, 0)), goal = 420)
        val m = r.month(w, YearMonth.of(2026, 12), t(23, 12))
        assertEquals(31, m.size); assertEquals(420 * min, m[0]); assertEquals(60 * min, m[1]); assertEquals(0L, m[2])
        assertEquals(1, r.reached(m, 420))
    }

    @Test
    fun goodToKnow() {
        val w = Work(listOf(sit("a", 20, 10, 0, 12, 0), sit("b", 21, 9, 30, 13, 30), sit("c", 21, 14, 0, 15, 0), sit("d", 22, 11, 0, 12, 0), sit("e", 23, 6, 0, 7, 0)))
        val f = r.facts(w, t(23, 12))!!
        assertEquals("days with work, not today, which isn't over", (120 + 300 + 60) / 3 * min, f.usualDay)
        assertEquals(240 * min, f.longest)
        assertEquals("the middle one of the days' first starts", 10 * 60, f.start)
        assertNull("nothing to say on the first day", r.facts(Work(listOf(sit("e", 23, 6, 0, 7, 0))), t(23, 12)))
    }

    @Test
    fun fixing() {
        val a = sit("a", 23, 10, 0, 11, 0); val b = sit("b", 23, 12, 0, 13, 0)
        val w = Work(listOf(a, b)); val now = t(23, 14)
        assertNull(r.wrong(w, b.copy(start = t(23, 11, 0)), now))
        assertEquals("OVERLAPS ANOTHER SITTING", r.wrong(w, b.copy(start = t(23, 10, 55)), now))
        assertEquals("STOPS BEFORE IT STARTS", r.wrong(w, b.copy(end = t(23, 12, 0)), now))
        assertEquals("NOT IN THE FUTURE", r.wrong(w, b.copy(end = t(23, 14, 5)), now))
        assertEquals("a running one may not begin over another", "OVERLAPS ANOTHER SITTING", r.wrong(w, Sitting("c", t(23, 12, 30), null), now))
        val moved = r.keep(w, a.copy(start = t(23, 13, 10), end = t(23, 13, 40)))
        assertEquals("always in order of time", listOf("b", "a"), moved.sittings.map { it.id })
        assertEquals(listOf("b"), r.delete(moved, "a").sittings.map { it.id })
    }

    /** STOP pressed on the widget while the sheet was open: SAVE must not start the meter again. */
    @Test
    fun savingAnOldStartKeepsTheStop() {
        val on = Work(listOf(Sitting("a", t(23, 10), null)))
        val stopped = r.stop(on, t(23, 11))
        assertEquals(t(23, 11), r.keep(stopped, Sitting("a", t(23, 9, 55), null)).sittings.single().end)
    }

    @Test
    fun forgottenTime() {
        val now = t(23, 14, 3)
        val first = r.forgotten(Work(), d(23), now)
        assertEquals(t(23, 13) to t(23, 14), first.start to first.end)
        val busy = Work(listOf(sit("a", 23, 13, 30, 14, 0)))
        r.forgotten(busy, d(23), now).let { assertEquals(t(23, 12, 30) to t(23, 13, 30), it.start to it.end); assertNull(r.wrong(busy, it, now)) }
        r.forgotten(Work(), d(22), now).let { assertEquals(t(22, 10) to t(22, 11), it.start to it.end) }
    }

    @Test
    fun goal() {
        assertEquals(390, r.goal(Work(goal = 420), -1).goal)
        assertEquals(30, r.goal(Work(goal = 30), -1).goal)
        assertEquals(16 * 60, r.goal(Work(goal = 16 * 60), 1).goal)
        assertEquals(0, r.lights(0, 420, 10)); assertEquals("something is never nothing", 1, r.lights(1 * min, 420, 10))
        assertEquals(6, r.lights(280 * min, 420, 10)); assertEquals("full only when reached", 9, r.lights(419 * min, 420, 10)); assertEquals(10, r.lights(900 * min, 420, 10))
    }

    @Test
    fun doneAndLeftAddUp() {
        assertEquals("2:20", hours(r.left(280 * min + 45_000, 420))); assertEquals(0L, r.left(500 * min, 420))
    }

    @Test
    fun words() {
        assertEquals("1:20:45", clock(80 * min + 45_999)); assertEquals("0:00:00", clock(0)); assertEquals("12:00:05", clock(12 * 60 * min + 5000))
        assertEquals("4:40", hours(280 * min)); assertEquals("0:00", hours(59_000)); assertEquals("1h 05m", spoken(65 * min)); assertEquals("25m", spoken(25 * min))
        assertEquals("7 hours", goalWords(420)); assertEquals("1 hour", goalWords(60)); assertEquals("7 h 30 min", goalWords(450)); assertEquals("30 min", goalWords(30))
    }

    @Test
    fun askAfterThreeHours() {
        val on = r.start(Work(), t(23, 10))
        assertEquals(t(23, 13), r.askAt(on, t(23, 11)))
        assertNull(r.askAt(Work(), t(23, 11)))
        assertNull("asked already", r.askAt(on.copy(asked = on.running!!.id), t(23, 13)))
        assertFalse(r.askDue(on, t(23, 12, 59))); assertTrue(r.askDue(on, t(23, 13)))
    }
}
