package com.stickerbook.app.steps

import java.util.Calendar
import java.util.Locale

/** The date and time sums behind Steps, kept apart from Android so they can be tested. */
object StepTime {
    const val NUDGE_HOUR = 17
    /** after this it's too late to suggest a walk */
    const val NUDGE_UNTIL = 21
    private const val DAY_STARTS = 6

    fun key(cal: Calendar): String =
        String.format(Locale.US, "%04d-%02d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))

    fun key(ms: Long): String = key(cal(ms))

    private fun cal(ms: Long) = Calendar.getInstance().apply { timeInMillis = ms }

    /** The time [hour]:00 on the day of [ms], [days] days later. */
    fun at(ms: Long, hour: Int, days: Int = 0): Long = cal(ms).apply {
        set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, days)
    }.timeInMillis

    fun nextMidnight(ms: Long): Long = at(ms, 0, 1)

    /**
     * Shares [n] steps taken between [from] and [to] over the days in between, by how much of each day's waking
     * hours (from 06:00) the gap covers. A gap within one day all goes to that day.
     */
    fun split(n: Int, from: Long, to: Long): Map<String, Int> {
        if (n <= 0) return emptyMap()
        if (from >= to || key(from) == key(to)) return mapOf(key(to) to n)
        val awake = LinkedHashMap<String, Long>()
        var t = from
        while (t < to) {
            val end = minOf(nextMidnight(t), to)
            awake[key(t)] = (end - maxOf(t, at(t, DAY_STARTS))).coerceAtLeast(0L)
            t = end
        }
        val total = awake.values.sum()
        if (total == 0L) return mapOf(key(to) to n)
        val out = LinkedHashMap<String, Int>()
        var left = n
        val used = awake.filterValues { it > 0 }.entries.toList()
        used.forEachIndexed { i, (day, w) ->
            val part = if (i == used.lastIndex) left else (n * w / total).toInt()
            if (part > 0) out[day] = part
            left -= part
        }
        return out
    }

    /** When the nudge should come next. [handled]: the last day it came, or wasn't needed. */
    fun nextNudge(now: Long, handled: String?): Long = when {
        handled == key(now) || now >= at(now, NUDGE_UNTIL) -> at(now, NUDGE_HOUR, 1)
        else -> maxOf(at(now, NUDGE_HOUR), now + 1000L)
    }

    /** Whether a nudge arriving [now] should be looked at, or is too early, too late or a repeat. */
    fun nudgeDue(now: Long, handled: String?): Boolean =
        handled != key(now) && now >= at(now, NUDGE_HOUR) && now < at(now, NUDGE_UNTIL)
}
