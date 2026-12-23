package com.stickerbook.app.film

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** The photo of one day: its file, and the owner's own line. */
data class Shot(val day: LocalDate, val file: String, val line: String = "", val at: Long = 0L)

/** All photos, by day; never two of one day. */
data class Reel(val shots: List<Shot> = emptyList()) {
    /** A second photo of a day takes the place of the first; the words stay. */
    fun put(day: LocalDate, file: String, at: Long) = Reel((shots.filter { it.day != day } + Shot(day, file, shots.find { it.day == day }?.line ?: "", at)).sortedBy { it.day })
    fun write(day: LocalDate, line: String) = Reel(shots.map { if (it.day == day) it.copy(line = line) else it })

    fun text(): String = JSONObject().put("shots", JSONArray().also { a -> shots.forEach { a.put(JSONObject().put("day", it.day.toString()).put("file", it.file).put("line", it.line).put("at", it.at)) } }).toString()

    companion object {
        /** Throws if the text is damaged. */
        fun read(text: String): Reel {
            val a = JSONObject(text).getJSONArray("shots")
            return Reel(List(a.length()) { a.getJSONObject(it).let { o -> Shot(LocalDate.parse(o.getString("day")), o.getString("file"), o.getString("line"), o.getLong("at")) } })
        }
    }
}

/** What a day is on the film. [EMPTY] is today without a photo; [BEFORE] the first photo there was no film yet. */
enum class Frame { TAKEN, EMPTY, MISSED, AHEAD, BEFORE }

class Year(val year: Int, val months: List<YearMonth>, val words: String)

/** Every rule about the film: one photo a day, no filling in later, a month is a roll. */
class FilmRules(val reel: Reel, val today: LocalDate) {
    private val by = reel.shots.associateBy { it.day }
    private val first: LocalDate = reel.shots.firstOrNull()?.day?.takeIf { it < today } ?: today

    fun shot(day: LocalDate): Shot? = by[day]
    fun frame(day: LocalDate): Frame = when {
        day in by -> Frame.TAKEN
        day == today -> Frame.EMPTY
        day > today -> Frame.AHEAD
        day < first -> Frame.BEFORE
        else -> Frame.MISSED
    }

    /** Frames on the whole film, today's first; it can be pulled as far as the first photo. */
    val length: Int = ChronoUnit.DAYS.between(first, today).toInt() + 1
    fun day(back: Int): LocalDate? = if (back in 0 until length) today.minusDays(back.toLong()) else null
    fun back(day: LocalDate): Int = ChronoUnit.DAYS.between(day, today).toInt().coerceIn(0, length - 1)
    /** How far back the last day of [m] is. */
    fun last(m: YearMonth): Int = back(m.atEndOfMonth())

    /** The months with a photo, and this one. */
    val months: List<YearMonth> = (reel.shots.map { YearMonth.from(it.day) } + YearMonth.from(today)).distinct().sorted()
    fun roll(m: YearMonth): Int = months.count { it <= m }.coerceAtLeast(1)
    fun taken(m: YearMonth): Int = reel.shots.count { YearMonth.from(it.day) == m }
    fun missed(m: YearMonth): Int = (1..m.lengthOfMonth()).count { frame(m.atDay(it)) == Frame.MISSED }

    /** The photo before [day]; days without one are skipped. */
    fun before(day: LocalDate): LocalDate? = reel.shots.lastOrNull { it.day < day }?.day
    /** The photo after [day], and at the end today's empty frame. */
    fun after(day: LocalDate): LocalDate? = reel.shots.firstOrNull { it.day > day }?.day ?: today.takeIf { day < today }
    /** "22 OF 23": of the days there were so far that month. */
    fun place(day: LocalDate): String = "${day.dayOfMonth} OF ${if (YearMonth.from(day) == YearMonth.from(today)) maxOf(today.dayOfMonth, day.dayOfMonth) else day.lengthOfMonth()}"

    val shelf: List<Year> get() = months.groupBy { it.year }.toSortedMap(reverseOrder()).map { (y, ms) ->
        val n = reel.shots.count { it.day.year == y }
        Year(y, ms, "${ms.size} ${if (ms.size == 1) "ROLL" else "ROLLS"} · $n ${if (n == 1) "PHOTO" else "PHOTOS"}")
    }

    data class Crop(val left: Int, val top: Int, val right: Int, val bottom: Int)

    companion object {
        private const val LATE = 10L

        /** A photo asked for on [asked] is that day's, also when the camera was still open a few minutes past midnight. */
        fun dayFor(asked: LocalDate, now: LocalDateTime): LocalDate =
            if (now.toLocalDate() == asked.plusDays(1) && now.isBefore(asked.plusDays(1).atStartOfDay().plusMinutes(LATE + 1))) asked else now.toLocalDate()

        /** The part of a [w] x [h] photo that fills a frame [shape] times as wide as high. Of a tall one a little more is cut off below than above. */
        fun crop(w: Int, h: Int, shape: Float): Crop {
            val s = w.toFloat() / h
            if (abs(s - shape) < .002f) return Crop(0, 0, w, h)
            if (s > shape) { val n = (h * shape).roundToInt().coerceIn(1, w); val l = (w - n) / 2; return Crop(l, 0, l + n, h) }
            val n = (w / shape).roundToInt().coerceIn(1, h); val t = ((h - n) * .4f).roundToInt(); return Crop(0, t, w, t + n)
        }
    }
}
