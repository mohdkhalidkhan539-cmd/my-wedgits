package com.stickerbook.app.work

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID

/** The time now; the tests set it. */
internal var wall: () -> Long = System::currentTimeMillis

/** One stretch of work. No [end]: it is still going. */
data class Sitting(val id: String, val start: Long, val end: Long?)

/** Everything the meter knows. [goal]: minutes a day. [asked]: the running sitting the phone has already asked about. */
data class Work(val sittings: List<Sitting> = emptyList(), val goal: Int = 7 * 60, val asked: String? = null) {
    val running: Sitting? get() = sittings.lastOrNull { it.end == null }
}

/** What the last month says about you. [start] is in minutes after midnight. */
class Facts(val usualDay: Long, val longest: Long, val start: Int)

/** The rules about worked time, kept apart from Android so they can be tested. Times are in ms. */
class WorkRules(private val zone: ZoneId = ZoneId.systemDefault()) {
    companion object {
        const val MIN = 60_000L
        /** a START and STOP closer together than this was a tap by mistake */
        const val LEAST = MIN
        const val ASK_AFTER = 180 * MIN
        private const val STEP = 5 * MIN
    }

    fun dayOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    fun begin(d: LocalDate): Long = d.atStartOfDay(zone).toInstant().toEpochMilli()
    fun at(d: LocalDate, minutes: Int): Long = d.atTime(minutes / 60, minutes % 60).atZone(zone).toInstant().toEpochMilli()
    fun minutes(ms: Long): Int = Instant.ofEpochMilli(ms).atZone(zone).toLocalTime().let { it.hour * 60 + it.minute }

    fun start(w: Work, now: Long): Work = if (w.running != null) w else w.copy(sittings = w.sittings + Sitting(UUID.randomUUID().toString(), now, null))

    fun stop(w: Work, now: Long): Work {
        val on = w.running ?: return w
        return if (now - on.start < LEAST) delete(w, on.id) else w.copy(sittings = w.sittings.map { if (it.id == on.id) it.copy(end = now) else it })
    }

    /** How much of [s] lies between [from] and [to]. */
    private fun within(s: Sitting, from: Long, to: Long, now: Long): Long = (minOf(s.end ?: now, to) - maxOf(s.start, from)).coerceAtLeast(0L)
    fun length(s: Sitting, now: Long): Long = ((s.end ?: now) - s.start).coerceAtLeast(0L)
    /** The part of [s] that belongs to [d]. */
    fun part(s: Sitting, d: LocalDate, now: Long): Long = within(s, begin(d), begin(d.plusDays(1)), now)

    fun between(w: Work, from: Long, to: Long, now: Long): Long = w.sittings.sumOf { within(it, from, to, now) }
    fun day(w: Work, d: LocalDate, now: Long): Long = between(w, begin(d), begin(d.plusDays(1)), now)

    /** The sittings that touch [d], in order. */
    fun on(w: Work, d: LocalDate, now: Long): List<Sitting> {
        val a = begin(d); val b = begin(d.plusDays(1))
        return w.sittings.filter { it.start < b && (it.start >= a || (it.end ?: now) > a) }.sortedBy { it.start }
    }

    /** The break before each of [day]'s sittings; none before the first. */
    fun breaks(day: List<Sitting>, now: Long): List<Long?> = day.mapIndexed { i, s -> if (i == 0) null else (s.start - (day[i - 1].end ?: now)).coerceAtLeast(0L) }

    /** When today's work stopped, if it isn't going now. */
    fun breakSince(w: Work, now: Long): Long? =
        if (w.running != null) null else w.sittings.mapNotNull { it.end }.maxOrNull()?.takeIf { dayOf(it) == dayOf(now) }

    fun monday(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    fun week(w: Work, monday: LocalDate, now: Long): List<Long> = List(7) { day(w, monday.plusDays(it.toLong()), now) }

    /** Last week, but only as far as this moment of the week. */
    fun lastWeekByNow(w: Work, now: Long): Long {
        val until = Instant.ofEpochMilli(now).atZone(zone).minusWeeks(1).toInstant().toEpochMilli()
        return between(w, begin(monday(dayOf(now)).minusWeeks(1)), until, now)
    }

    fun month(w: Work, m: YearMonth, now: Long): List<Long> = List(m.lengthOfMonth()) { day(w, m.atDay(it + 1), now) }
    fun reached(days: List<Long>, goal: Int): Int = days.count { it >= goal * MIN }

    /** From the last thirty days before today; null until there is one. */
    fun facts(w: Work, now: Long): Facts? {
        val today = dayOf(now); val from = begin(today.minusDays(30)); val to = begin(today)
        val past = w.sittings.filter { it.end != null && it.start in from until to }
        if (past.isEmpty()) return null
        val days = (1L..30L).map { day(w, today.minusDays(it), now) }.filter { it > 0 }
        val starts = past.groupBy { dayOf(it.start) }.values.map { d -> minutes(d.minOf { it.start }) }.sorted()
        return Facts(days.sum() / days.size, past.maxOf { length(it, now) }, starts[starts.size / 2] / 5 * 5)
    }

    /** Why [s] can't be kept as it is, or null. */
    fun wrong(w: Work, s: Sitting, now: Long): String? {
        val end = s.end ?: now
        return when {
            end > now || s.start > now -> "NOT IN THE FUTURE"
            end <= s.start && s.end != null -> "STOPS BEFORE IT STARTS"
            w.sittings.any { it.id != s.id && it.start < end && (it.end ?: now) > s.start } -> "OVERLAPS ANOTHER SITTING"
            else -> null
        }
    }

    /** Adds or changes one. A running one may have been stopped meanwhile: then the stop stays. */
    fun keep(w: Work, s: Sitting): Work {
        val old = w.sittings.find { it.id == s.id }
        val x = if (s.end == null) s.copy(end = old?.end) else s
        return w.copy(sittings = (w.sittings.filter { it.id != s.id } + x).sortedBy { it.start })
    }

    fun delete(w: Work, id: String): Work = w.copy(sittings = w.sittings.filter { it.id != id })

    /** An hour to begin with, for time that was never measured: today the free hour before now, on another day from ten. */
    fun forgotten(w: Work, d: LocalDate, now: Long): Sitting {
        val id = UUID.randomUUID().toString(); val hour = 60 * MIN
        var end = if (d == dayOf(now)) now / STEP * STEP else at(d, 11 * 60)
        repeat(50) {
            val s = Sitting(id, end - hour, end)
            val hit = w.sittings.filter { it.start < end && (it.end ?: now) > s.start }.minByOrNull { it.start } ?: return s
            end = hit.start / STEP * STEP
        }
        return Sitting(id, end - hour, end)
    }

    /** Half an hour more or less. */
    fun goal(w: Work, by: Int): Work = w.copy(goal = (w.goal + 30 * by).coerceIn(30, 16 * 60))

    /** What is still missing, in full minutes, so that it and what is shown as done always add up to the goal. */
    fun left(ms: Long, goal: Int): Long = (goal - ms / MIN).coerceAtLeast(0L) * MIN

    /** How many of [n] lights are on: one as soon as there is something, all only when the goal is reached. */
    fun lights(ms: Long, goal: Int, n: Int): Int = when {
        ms <= 0 -> 0
        ms >= goal * MIN -> n
        else -> (ms * n / (goal * MIN)).toInt().coerceIn(1, n - 1)
    }

    /** When to ask whether the work is still going on. */
    fun askAt(w: Work, now: Long): Long? = w.running?.takeIf { it.id != w.asked }?.let { maxOf(it.start + ASK_AFTER, now) }
    fun askDue(w: Work, now: Long): Boolean = w.running?.let { it.id != w.asked && now >= it.start + ASK_AFTER } ?: false
}

/** 1:20:45 */
fun clock(ms: Long): String = (ms / 1000).let { String.format(Locale.US, "%d:%02d:%02d", it / 3600, it / 60 % 60, it % 60) }
/** 4:40 */
fun hours(ms: Long): String = (ms / 60_000).let { String.format(Locale.US, "%d:%02d", it / 60, it % 60) }
/** 4h 40m */
fun spoken(ms: Long): String = (ms / 60_000).let { if (it < 60) "${it}m" else String.format(Locale.US, "%dh %02dm", it / 60, it % 60) }
fun goalWords(min: Int): String = when {
    min < 60 -> "$min min"
    min % 60 == 0 -> if (min == 60) "1 hour" else "${min / 60} hours"
    else -> "${min / 60} h ${min % 60} min"
}
