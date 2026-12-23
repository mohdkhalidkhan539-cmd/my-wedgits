package com.stickerbook.app.film

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class FilmLogicTest {
    private fun d(m: Int, day: Int, y: Int = 2026) = LocalDate.of(y, m, day)
    private val today = d(12, 23)
    private fun reel(vararg days: LocalDate) = Reel(days.map { Shot(it, "$it.jpg") })
    private fun rules(vararg days: LocalDate) = FilmRules(reel(*days), today)

    @Test
    fun aDayIsTakenEmptyMissedOrStillToCome() {
        val r = rules(d(12, 19), d(12, 20), d(12, 22))
        assertEquals(Frame.TAKEN, r.frame(d(12, 22)))
        assertEquals("a day without a photo stays blank", Frame.MISSED, r.frame(d(12, 21)))
        assertEquals("today can still be taken", Frame.EMPTY, r.frame(today))
        assertEquals(Frame.AHEAD, r.frame(d(12, 24)))
        assertEquals("before the first photo nothing was missed", Frame.BEFORE, r.frame(d(12, 18)))
        assertEquals(Frame.TAKEN, rules(today).frame(today))
        assertEquals("a new film", Frame.EMPTY, rules().frame(today)); assertEquals(Frame.BEFORE, rules().frame(d(12, 22)))
    }

    @Test
    fun onePhotoADayAndANewOneTakesItsPlace() {
        val one = Reel().put(today, "a.jpg", 5L).write(today, "Chai")
        val two = one.put(today, "b.jpg", 9L)
        assertEquals(1, two.shots.size); assertEquals("b.jpg", two.shots[0].file); assertEquals("the words stay", "Chai", two.shots[0].line)
        assertEquals("kept by day", listOf(d(12, 1), d(12, 4)), Reel().put(d(12, 4), "x", 1).put(d(12, 1), "y", 2).shots.map { it.day })
        assertEquals("words need a photo", 0, Reel().write(today, "no photo").shots.size)
    }

    @Test
    fun aPhotoBelongsToTheDayItWasAskedFor() {
        fun at(day: LocalDate, h: Int, m: Int) = FilmRules.dayFor(today, day.atTime(h, m))
        assertEquals(today, at(today, 23, 59))
        assertEquals("the camera was open at midnight", today, at(today.plusDays(1), 0, 7))
        assertEquals("a missed day can't be filled later", today.plusDays(1), at(today.plusDays(1), 0, 11))
        assertEquals(today.plusDays(3), at(today.plusDays(3), 0, 1))
        assertEquals("a clock set back", today.minusDays(1), at(today.minusDays(1), 12, 0))
    }

    @Test
    fun everyMonthWithPhotosIsARoll() {
        val r = rules(d(7, 30), d(7, 31), d(9, 2), d(12, 1))
        assertEquals(listOf(YearMonth.of(2026, 7), YearMonth.of(2026, 9), YearMonth.of(2026, 12)), r.months)
        assertEquals(3, r.roll(YearMonth.of(2026, 12))); assertEquals(1, r.roll(YearMonth.of(2026, 7)))
        assertEquals("this month is in the can before its first photo", listOf(YearMonth.of(2026, 11), YearMonth.of(2026, 12)), rules(d(11, 4)).months)
        assertEquals(listOf(YearMonth.of(2026, 12)), rules().months)
        assertEquals("a month between has no roll: the one before it counts", 1, r.roll(YearMonth.of(2026, 8)))
    }

    @Test
    fun counts() {
        val r = rules(d(11, 29), d(12, 1), d(12, 2), d(12, 5), d(12, 22)); val dec = YearMonth.of(2026, 12)
        assertEquals(4, r.taken(dec)); assertEquals("today isn't missed yet", 18, r.missed(dec))
        assertEquals("only after the first photo", 1, r.missed(YearMonth.of(2026, 11)))
        assertEquals(0, rules(d(12, 22), today).missed(dec)); assertEquals(0, rules().missed(dec))
    }

    @Test
    fun pullingTheFilm() {
        val r = rules(d(12, 20), d(12, 22))
        assertEquals("as far as the first photo", 4, r.length); assertEquals(today, r.day(0)); assertEquals(d(12, 20), r.day(3)); assertNull(r.day(4)); assertNull(r.day(-1))
        assertEquals(1, rules().length)
        assertEquals(3, r.back(d(12, 20))); assertEquals("never past the end", 3, r.back(d(11, 2))); assertEquals(0, r.back(d(12, 30)))
        assertEquals("a month opens at its last day", 23, FilmRules(reel(d(11, 1)), today).last(YearMonth.of(2026, 11))); assertEquals(0, r.last(YearMonth.of(2026, 12)))
    }

    @Test
    fun thePhotoBeforeAndAfter() {
        val r = rules(d(12, 19), d(12, 22))
        assertEquals("missed days are skipped", d(12, 19), r.before(d(12, 22))); assertNull(r.before(d(12, 19)))
        assertEquals(d(12, 22), r.after(d(12, 19)))
        assertEquals("then today's empty frame", today, r.after(d(12, 22))); assertNull(r.after(today))
        assertEquals("22 OF 23", r.place(d(12, 22))); assertEquals("5 OF 30", r.place(d(11, 5)))
    }

    @Test
    fun shelfByYearNewestFirst() {
        val r = rules(d(11, 3, 2025), d(12, 3, 2025), d(1, 2), d(12, 1), d(12, 2)); val s = r.shelf
        assertEquals(listOf(2026, 2025), s.map { it.year }); assertEquals(listOf(1, 12), s[0].months.map { it.monthValue })
        assertEquals("2 ROLLS · 3 PHOTOS", s[0].words); assertEquals("1 ROLL · 0 PHOTOS", rules().shelf[0].words)
        assertEquals("1 ROLL · 1 PHOTO", rules(today).shelf[0].words)
    }

    @Test
    fun theCropKeepsTheUpperPartOfATallPhoto() {
        // a tall photo in a frame lying down: what matters is seldom at the very bottom
        val c = FilmRules.crop(1000, 2000, 36f / 24f); assertEquals(0, c.left); assertEquals(1000, c.right); assertEquals(667, c.bottom - c.top); assertTrue(c.top in 450..620)
        val w = FilmRules.crop(3000, 1500, 24f / 36f); assertEquals(1000, w.right - w.left); assertEquals(1000, w.left); assertEquals(0, w.top); assertEquals(1500, w.bottom)
        val same = FilmRules.crop(600, 400, 1.5f); assertEquals(FilmRules.Crop(0, 0, 600, 400), same)
    }
}
