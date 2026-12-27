package com.stickerbook.app.dates

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** How a day and a time are written on labels and reminders. */
object DateWords {
    private val EN = Locale.ENGLISH
    fun day(s: String?): LocalDate? = s?.takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    fun hour(s: String?): LocalTime? = s?.takeIf { it.isNotEmpty() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }

    /** 7 PM, 7:30 PM */
    fun time(t: LocalTime): String = t.format(DateTimeFormatter.ofPattern(if (t.minute == 0) "h a" else "h:mm a", EN)).uppercase(EN)
    fun time(s: String): String = hour(s)?.let { time(it) } ?: ""

    /** SAT 9 JAN */
    fun label(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEE d MMM", EN)).uppercase(EN)

    /** Under the date: how far off it still is. It's close (red) the day before and that day; once it's over there is nothing to say. */
    fun left(d: LocalDate, t: LocalTime?, today: LocalDate): Pair<String, Boolean>? = when (val n = ChronoUnit.DAYS.between(today, d)) {
        0L -> ("TODAY" + at(t)) to true
        1L -> ("TOMORROW" + at(t)) to true
        in 2L..Long.MAX_VALUE -> "$n DAYS" to false
        else -> null
    }
    private fun at(t: LocalTime?) = if (t == null) "" else " · " + time(t)

    /** "Tomorrow, 7 PM" */
    fun spoken(d: LocalDate, t: LocalTime?, today: LocalDate): String {
        val day = when (ChronoUnit.DAYS.between(today, d)) { 0L -> "Today"; 1L -> "Tomorrow"; else -> d.format(DateTimeFormatter.ofPattern("EEE d MMMM", EN)) }
        return if (t == null) day else "$day, ${time(t)}"
    }
}
