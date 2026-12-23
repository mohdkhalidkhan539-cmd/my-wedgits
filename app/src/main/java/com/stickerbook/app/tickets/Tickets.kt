package com.stickerbook.app.tickets

import com.stickerbook.app.data.Sticker
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A film from the moodboard that was marked as watched. [no]: the how-manieth it was. [note]: what is written on its back, there and here. */
data class Ticket(val id: String, val title: String, val year: String?, val minutes: Int, val by: String?, val seen: Long, val stars: Int, val note: String, val no: Int) {
    val number get() = "%03d".format(Locale.US, no)
    val facts get() = listOfNotNull(year, length(minutes)).joinToString(" · ")
}

/** 2H 49M; null when the length isn't known. */
fun length(minutes: Int): String? = if (minutes <= 0) null else if (minutes < 60) "${minutes}M" else "${minutes / 60}H %02dM".format(Locale.US, minutes % 60)

/** Tickets under one heading: a [name], or a number of [stars]. */
class Group(val name: String, val stars: Int, val tickets: List<Ticket>) {
    val words get() = listOfNotNull("${tickets.size} ${if (tickets.size == 1) "FILM" else "FILMS"}", length(tickets.sumOf { it.minutes })).joinToString(" · ")
}

/** Everything the tickets need to know; nothing is kept twice, the films stay on the moodboard. */
class TicketRules(private val zone: ZoneId = ZoneId.systemDefault()) {
    fun day(t: Long): LocalDate = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()

    /** The latest first. */
    fun of(all: List<Sticker>): List<Ticket> = seen(all).sortedWith(compareBy({ it.watched }, { it.t }, { it.id })).mapIndexed { i, s -> read(s, i + 1) }.reversed()

    private fun seen(all: List<Sticker>) = all.filter { it.ltype == "Movie" && it.watched > 0 }

    private fun read(s: Sticker, no: Int): Ticket {
        val parts = s.info.split(" · ").map { it.trim() }
        val named = Regex("""^(.+?)\s*\((\d{4})\)$""").find(s.title.trim())
        val long = parts.firstNotNullOfOrNull { Regex("""^(?:(\d+)h)?\s*(?:(\d+)m)?$""").find(it)?.takeIf { m -> m.value.isNotEmpty() } }
        return Ticket(
            s.id, named?.groupValues?.get(1) ?: s.title.trim().ifEmpty { "A film" }, parts.find { it.length == 4 && it.all(Char::isDigit) } ?: named?.groupValues?.get(2),
            long?.let { (it.groupValues[1].toIntOrNull() ?: 0) * 60 + (it.groupValues[2].toIntOrNull() ?: 0) } ?: 0,
            parts.find { it.startsWith("Dir. ") }?.removePrefix("Dir. "), s.watched, s.rating.coerceIn(0, 5), s.note, no,
        )
    }

    fun latest(t: List<Ticket>, today: LocalDate): List<Group> = t.groupBy { YearMonth.from(day(it.seen)) }.toSortedMap(reverseOrder())
        .map { (m, l) -> Group(m.format(DateTimeFormatter.ofPattern(if (m.year == today.year) "MMMM" else "MMMM yyyy", Locale.ENGLISH)), 0, l) }

    fun best(t: List<Ticket>): List<Group> = t.groupBy { it.stars }.toSortedMap(reverseOrder()).map { (s, l) -> Group("No stars yet", s, l) }

    /** Seen on another day: the hour stays, so films of one day keep their order. */
    fun on(seen: Long, d: LocalDate, now: Long): Long = minOf(now, d.atTime(Instant.ofEpochMilli(seen).atZone(zone).toLocalTime()).atZone(zone).toInstant().toEpochMilli())

    /** The widget's three tickets from the top down, with [top] (null: the latest film) uppermost. */
    fun pile(t: List<Ticket>, top: String?): List<Ticket> = start(t, top).let { i -> List(minOf(3, t.size)) { t[(i + it) % t.size] } }
    fun next(t: List<Ticket>, top: String?): String? = if (t.isEmpty()) null else t[(start(t, top) + 1) % t.size].id
    private fun start(t: List<Ticket>, top: String?) = t.indexOfFirst { it.id == top }.coerceAtLeast(0)

    /** Whether the change shows on any ticket. */
    fun differ(a: List<Sticker>, b: List<Sticker>): Boolean = a !== b && of(a) != of(b)
}
