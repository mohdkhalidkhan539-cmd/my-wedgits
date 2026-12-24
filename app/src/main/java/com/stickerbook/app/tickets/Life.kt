package com.stickerbook.app.tickets

import com.stickerbook.app.data.Sticker
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE

/** A stretch in which a film was playing. */
data class Stretch(val from: Long, val to: Long)

/** One watching from the first minute to the last, as Tonight noted it. Never empty. */
data class Run(val parts: List<Stretch>) {
    val start get() = parts.first().from
    val end get() = parts.last().to
    val played get() = parts.sumOf { it.to - it.from }
    /** Sittings: what lies more than three hours apart. */
    val sittings: List<Run> get() {
        val out = ArrayList<List<Stretch>>()
        for (p in parts) { val l = out.lastOrNull(); if (l != null && p.from - l.last().to < 3 * HOUR) out[out.size - 1] = l + p else out += listOf(p) }
        return out.map(::Run)
    }
    /** Breaks of two minutes and more; the night in between is not one. */
    val breaks: List<Stretch> get() = parts.zipWithNext { a, b -> Stretch(a.to, b.from) }.filter { it.to - it.from in 2 * MINUTE until 3 * HOUR }
}

/** What a ticket knows that the film's sticker on the moodboard doesn't. Kept by the sticker's id. */
data class Extra(
    /** what Tonight calls it: "imdb:tt123" */
    val film: String? = null,
    /** on the phone, so Tonight can play it */
    val phone: Boolean = false,
    /** where it was left in Tonight, how long it is, when it was begun and last watched; at = 0: not under way */
    val at: Long = 0, val of: Long = 0, val began: Long = 0, val last: Long = 0,
    /** watched to the end, the first one first */
    val runs: List<Run> = emptyList(),
    /** the stub is still on it: it just ended in Tonight */
    val whole: Boolean = false,
    /** the day it comes out, "2027-01-05"; [ownDay]: typed by the owner */
    val out: String? = null, val ownDay: Boolean = false,
    val remind: Boolean = true,
    /** when the owner gave up on it */
    val gaveUp: Long = 0,
    /** when the film services were asked about it */
    val looked: Long = 0,
    /** it isn't a film but this show: its passes are shown instead */
    val show: String? = null,
    /** when it was first seen, before the owner chose another day */
    val was: Long = 0,
)

/** A whole show whose stub was torn off: the passes that went with it ("season:from" and the episode each ended with), and from when until when it was watched (0: nobody knows). */
data class Torn(val passes: Map<String, Long>, val from: Long, val to: Long, /** when it was torn */ val at: Long, /** over how many evenings; 0: nobody knows */ val nights: Int = 0)

/** An episode that was left half way in Tonight, "season:number": where, how long it is, and when. */
data class Place(val episode: String, val at: Long, val of: Long, val last: Long)

/** A show or an anime. Its passes live only here. Episodes are "season:number". */
data class Show(
    val id: String, val name: String, val year: Int? = null, val anime: Boolean = false, val minutes: Int = 0,
    /** how many episodes each season has */
    val seasons: Map<Int, Int> = emptyMap(),
    /** watched in Tonight, and when */
    val done: Map<String, Long> = emptyMap(),
    /** punched (when) or filled in again (0) here, by hand; it wins over [done] until Tonight agrees */
    val hand: Map<String, Long> = emptyMap(),
    /** on the phone */
    val have: Set<String> = emptySet(),
    /** seen in Tonight since the pass was last looked at: these holes are still to be punched before your eyes */
    val fresh: Set<String> = emptySet(),
    /** its sticker on the moodboard, if it was added by hand */
    val sticker: String? = null,
    val added: Long = 0, val looked: Long = 0,
    /** what Tonight calls it, and where its picture is */
    val tonight: String? = null, val poster: String? = null,
    /** seen as a whole, and torn */
    val torn: Torn? = null,
    /** when each episode was playing in Tonight, every time it was watched to the end */
    val runs: Map<String, List<Run>> = emptyMap(),
    /** the episode under way there */
    val now: Place? = null,
    /** another day for an episode, chosen by the owner */
    val days: Map<String, Long> = emptyMap(),
    /** what is written on its paper, when it has no sticker to keep it */
    val note: String = "",
    /** when the owner gave up on it */
    val gaveUp: Long = 0,
) {
    /** What was seen, with the day (1: nobody knows when). */
    val seen: Map<String, Long> get() = (done + hand).filterValues { it > 0 }.mapValues { (e, t) -> days[e] ?: t }
    fun total(season: Int) = max(seasons[season] ?: 0, (have + done.keys + hand.keys).filter { it.startsWith("$season:") }.maxOfOrNull { it.substringAfter(':').toInt() } ?: 0)
}

/** Everything the tickets keep for themselves. [best]: for each kind of film, the ones compared, the best first. [asked]: compared or skipped already. */
data class Kept(val films: Map<String, Extra> = emptyMap(), val shows: List<Show> = emptyList(), val best: Map<String, List<String>> = emptyMap(), val asked: Set<String> = emptySet(),
    /** Tonight's shows whose passes were taken away: they stay away */
    val gone: Set<String> = emptySet(),
) {
    fun film(id: String, how: (Extra) -> Extra) = copy(films = films + (id to how(films[id] ?: Extra())))
    fun show(id: String, how: (Show) -> Show) = copy(shows = shows.map { if (it.id == id) how(it) else it })

    fun text(): String = JSONObject().apply {
        put("films", JSONObject().apply { films.forEach { (k, e) -> put(k, JSONObject().apply {
            e.film?.let { put("film", it) }; if (e.phone) put("phone", true); if (e.at > 0) put("at", e.at); if (e.of > 0) put("of", e.of); if (e.began > 0) put("began", e.began); if (e.last > 0) put("last", e.last)
            if (e.runs.isNotEmpty()) put("runs", JSONArray(e.runs.map { r -> JSONArray(r.parts.flatMap { listOf(it.from, it.to) }) }))
            if (e.whole) put("whole", true); e.out?.let { put("out", it) }; if (e.ownDay) put("ownDay", true); if (!e.remind) put("remind", false)
            if (e.gaveUp > 0) put("gaveUp", e.gaveUp); if (e.looked > 0) put("looked", e.looked); e.show?.let { put("show", it) }; if (e.was > 0) put("was", e.was)
        }) } })
        fun times(m: Map<String, Long>) = JSONObject().apply { m.forEach { (k, v) -> put(k, v) } }
        put("shows", JSONArray(shows.map { s -> JSONObject().put("id", s.id).put("name", s.name).put("anime", s.anime).put("minutes", s.minutes).put("added", s.added).put("looked", s.looked).apply {
            s.year?.let { put("year", it) }; s.sticker?.let { put("sticker", it) }; s.tonight?.let { put("tonight", it) }; s.poster?.let { put("poster", it) }
            s.torn?.let { put("torn", JSONObject().put("passes", times(it.passes)).put("from", it.from).put("to", it.to).put("at", it.at).put("nights", it.nights)) }
            if (s.runs.isNotEmpty()) put("runs", JSONObject().apply { s.runs.forEach { (e, l) -> put(e, JSONArray(l.map { r -> JSONArray(r.parts.flatMap { listOf(it.from, it.to) }) })) } })
            s.now?.let { put("now", JSONObject().put("episode", it.episode).put("at", it.at).put("of", it.of).put("last", it.last)) }
            if (s.days.isNotEmpty()) put("days", times(s.days)); if (s.note.isNotEmpty()) put("note", s.note); if (s.gaveUp > 0) put("gaveUp", s.gaveUp)
            put("seasons", JSONObject().apply { s.seasons.forEach { (k, v) -> put("$k", v) } }); put("done", times(s.done)); put("hand", times(s.hand)); put("have", JSONArray(s.have.toList())); put("fresh", JSONArray(s.fresh.toList()))
        } }))
        put("best", JSONObject().apply { best.forEach { (k, l) -> put(k, JSONArray(l)) } }); put("asked", JSONArray(asked.toList())); put("gone", JSONArray(gone.toList()))
    }.toString()

    companion object {
        /** Throws on damaged text. */
        fun parse(t: String): Kept {
            val o = JSONObject(t)
            fun JSONArray?.words() = (0 until (this?.length() ?: 0)).map { this!!.getString(it) }
            fun JSONObject.word(k: String) = if (isNull(k)) null else optString(k).ifEmpty { null }
            fun JSONObject?.times(): Map<String, Long> = this?.keys()?.asSequence()?.associateWith { getLong(it) } ?: emptyMap()
            val films = o.getJSONObject("films"); val shows = o.getJSONArray("shows"); val best = o.optJSONObject("best") ?: JSONObject()
            return Kept(
                films.keys().asSequence().associateWith { k -> films.getJSONObject(k).let { e ->
                    Extra(e.word("film"), e.optBoolean("phone"), e.optLong("at"), e.optLong("of"), e.optLong("began"), e.optLong("last"), runs(e.optJSONArray("runs")), e.optBoolean("whole"), e.word("out"), e.optBoolean("ownDay"), e.optBoolean("remind", true), e.optLong("gaveUp"), e.optLong("looked"), e.word("show"), e.optLong("was"))
                } },
                (0 until shows.length()).map { shows.getJSONObject(it) }.map { s ->
                    Show(s.getString("id"), s.getString("name"), s.optInt("year").takeIf { it > 0 }, s.optBoolean("anime"), s.optInt("minutes"), s.optJSONObject("seasons").times().map { (k, v) -> k.toInt() to v.toInt() }.toMap(),
                        s.optJSONObject("done").times(), s.optJSONObject("hand").times(), s.optJSONArray("have").words().toSet(), s.optJSONArray("fresh").words().toSet(), s.word("sticker"), s.optLong("added"), s.optLong("looked"), s.word("tonight"), s.word("poster"),
                        s.optJSONObject("torn")?.let { Torn(it.optJSONObject("passes").times(), it.optLong("from"), it.optLong("to"), it.optLong("at"), it.optInt("nights")) },
                        episodes(s.optJSONObject("runs")), s.optJSONObject("now")?.let(::place), s.optJSONObject("days").times(), s.optString("note"), s.optLong("gaveUp"))
                },
                best.keys().asSequence().associateWith { best.getJSONArray(it).words() }, o.optJSONArray("asked").words().toSet(), o.optJSONArray("gone").words().toSet(),
            )
        }

        /** the same for every episode */
        fun episodes(o: JSONObject?): Map<String, List<Run>> = o?.keys()?.asSequence()?.associateWith { runs(o.optJSONArray(it)) }?.filterValues { it.isNotEmpty() } ?: emptyMap()
        fun place(o: JSONObject): Place? = Place(o.optString("episode"), o.optLong("at"), o.optLong("of"), o.optLong("last")).takeIf { it.episode.isNotEmpty() && it.at in 1..it.of }

        /** [[from, to, from, to], …] */
        fun runs(a: JSONArray?): List<Run> = (0 until (a?.length() ?: 0)).map { a!!.getJSONArray(it) }.mapNotNull { r ->
            (0 until r.length() / 2).map { Stretch(r.getLong(it * 2), r.getLong(it * 2 + 1)) }.filter { it.to >= it.from }.takeIf { it.isNotEmpty() }?.let(::Run)
        }
    }
}

/** The state a ticket is in. */
enum class Look {
    /** not used yet */ WAITING, /** not out yet */ ADVANCE, /** left half way */ HALF, /** seen, the stub still on */ DONE, /** seen */ SEEN,
    /** a season */ PASS, /** films seen in one go */ STRIP, /** given up */ LEFT,
}

/** Episodes [from] to [to] of a season. [holes]: the ones seen, and when. */
data class Pass(val show: String, val anime: Boolean, val season: Int, val from: Int, val to: Int, val part: Boolean, val holes: Map<Int, Long>, val next: Int?, val minutes: Int, val fresh: Set<Int> = emptySet()) {
    val size get() = to - from + 1
    val left get() = size - holes.size
}

/** All of a show: on its last pass once every episode is seen, and on its one ticket among the seen ones. [was]: how it was torn before. */
data class Whole(val show: String, val seasons: Int, val episodes: Int, val was: Torn? = null, /** how many there are, when not all were seen */ val of: Int = 0, val nights: Int = 0) {
    val words get() = if (of > 0) "$episodes OF $of EPISODES" else listOfNotNull(if (seasons > 1) "$seasons SEASONS" else null, "$episodes EPISODE${if (episodes == 1) "" else "S"}").joinToString(" · ")
    /** its ticket once it is torn */
    val key get() = "s:$show"
}

/** One ticket as it is shown. */
data class Card(
    /** stays the same whatever happens to it */
    val key: String, val look: Look, val title: String, val year: String?, val kinds: List<String>, val minutes: Int,
    /** the sticker of a film (or of a show's own), else empty; [poster]: the name of its picture */
    val id: String, val poster: String, val no: Int = 0,
    /** how often it was seen, the evening of the last time and what is known of it, and the days of all of them */
    val times: Int = 0, val day: LocalDate? = null, val run: Run? = null, val days: List<LocalDate> = emptyList(),
    /** left half way: how far */
    val share: Float = 0f, val left: Int = 0, val began: LocalDate? = null,
    val out: LocalDate? = null, val toGo: Int = 0, val remind: Boolean = true,
    val pass: Pass? = null, val strip: List<Card> = emptyList(),
    /** what Tonight calls it, when it can play it */
    val play: String? = null, val note: String = "", val seen: Long = 0, val sort: Long = 0,
    /** its poster may not say what it is called: covers from AniList are often only a picture */
    val bare: Boolean = false,
    /** a show of which every episode was seen */
    val whole: Whole? = null,
    /** how many episodes were seen in the evening [run] tells of */
    val many: Int = 0,
) {
    /** the show it belongs to */
    val series get() = pass?.show ?: whole?.show
    /** where its note is kept: on the sticker, or with the show */
    val paper get() = id.ifEmpty { series?.let { "show:$it" } ?: "" }
    /** a show seen to the end, whose stub waits to be torn off */
    val full get() = pass != null && whole != null
    val number get() = "%03d".format(Locale.US, no)
    /** the small line under the title */
    val facts get() = when {
        pass != null -> listOfNotNull(if (pass.part) "EPISODES ${pass.from}–${pass.to}" else "SEASON ${pass.season}", if (pass.anime) "ANIME" else "TV SHOW")
        look == Look.ADVANCE -> listOfNotNull("ADVANCE TICKET", kinds.firstOrNull()?.uppercase())
        else -> listOfNotNull(year, kinds.firstOrNull()?.uppercase())
    }.joinToString(" · ")
}

/** Tickets under one heading of the overview; [tab]: the pile they are in. */
data class Part(val name: String, val words: String, val cards: List<Card>, val tab: Int)

/** All tickets: the four piles, and everything once for the overview. */
data class Box(val piles: List<List<Card>>, val parts: List<Part>, val best: List<Part>) {
    val all: List<Card> by lazy { parts.flatMap { it.cards } }
    /** The pile that has something to show, from NOW on. */
    val first get() = piles.indexOfFirst { it.isNotEmpty() }.coerceAtLeast(0)
    fun find(key: String): Card? = all.find { it.key == key } ?: piles.firstNotNullOfOrNull { p -> p.find { it.key == key } }
    /** The same, also when it has become part of a strip: then the film by itself. */
    fun film(key: String): Card? = find(key) ?: all.firstNotNullOfOrNull { c -> c.strip.find { it.key == key } }
    companion object { val EMPTY = Box(List(4) { emptyList() }, emptyList(), emptyList()) }
}

/** The rules of the ticket box. */
class Life(private val zone: ZoneId = ZoneId.systemDefault()) {
    private val rules = TicketRules(zone)

    /** The evening something belongs to: what begins or ends before six in the morning is still the evening before. */
    fun evening(t: Long): LocalDate = Instant.ofEpochMilli(t).atZone(zone).minusHours(6).toLocalDate()
    /** The evening of a watching: of its last sitting. */
    fun evening(r: Run): LocalDate = evening(r.sittings.last().start)

    /** Every time [s] was watched, the first one first: when, and how it went if Tonight knows. */
    fun times(s: Sticker, e: Extra): List<Pair<Long, Run?>> {
        if (s.watched <= 0) return emptyList()
        val runs = e.runs.sortedBy { it.end }; val at = if (e.was > 0) e.was else s.watched
        val first = runs.filter { at in it.start - HOUR..it.end + 12 * HOUR }.minByOrNull { abs(it.end - at) }
        // on a day chosen by hand, the hours no longer count
        return listOf(s.watched to first.takeIf { e.was <= 0 }) + runs.filter { it !== first && it.start > (first?.end ?: at) }.map { it.end to it }
    }

    fun box(stickers: List<Sticker>, kept: Kept, now: Long): Box {
        val today = evening(now); val films = ArrayList<Card>()
        val tickets = rules.of(stickers).associateBy { it.id }
        val mine = kept.shows.mapNotNull { it.sticker }.toSet()
        for (s in stickers) {
            if (s.ltype != "Movie" || s.id in mine) continue
            val e = kept.films[s.id] ?: Extra(); if (e.show != null) continue
            val t = tickets[s.id] ?: rules.read(s, 0)
            val times = times(s, e); val day = times.lastOrNull()?.let { (at, r) -> r?.let(::evening) ?: rules.day(at) }
            val out = e.out?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val under = s.watched <= 0 && e.of > 0 && e.at > 0
            val minutes = if (t.minutes > 0) t.minutes else (e.of / MINUTE).toInt()
            val look = when {
                s.watched > 0 -> if (e.whole && now - (times.last().second?.end ?: s.watched) < 24 * HOUR) Look.DONE else Look.SEEN
                e.gaveUp > 0 && e.last <= e.gaveUp -> Look.LEFT
                under -> Look.HALF
                out != null && out > LocalDate.ofInstant(Instant.ofEpochMilli(now), zone) && !e.phone -> Look.ADVANCE
                else -> Look.WAITING
            }
            films += Card(
                "f:${s.id}", look, t.title, t.year, t.kinds, minutes, s.id, s.id, t.no, times.size, day, times.lastOrNull()?.second,
                times.map { (at, r) -> r?.let(::evening) ?: rules.day(at) }, if (e.of > 0) (e.at / e.of.toFloat()).coerceIn(0f, 1f) else 0f, ((e.of - e.at) / MINUTE.toFloat()).roundToInt().coerceAtLeast(1),
                e.began.takeIf { it > 0 }?.let(::evening), out, out?.let { ChronoUnit.DAYS.between(LocalDate.ofInstant(Instant.ofEpochMilli(now), zone), it).toInt() } ?: 0, e.remind,
                play = e.film.takeIf { e.phone }, note = s.note, seen = s.watched, bare = "anilist" in s.url,
                sort = when (look) { Look.SEEN, Look.DONE -> times.last().let { (at, r) -> r?.end ?: at }; Look.HALF, Look.LEFT -> e.last; Look.ADVANCE -> -out!!.toEpochDay(); else -> s.t + if (out != null && ChronoUnit.DAYS.between(out, today) in 0..14) 1L shl 50 else 0 },
            )
        }
        fun those(vararg l: Look) = films.filter { it.look in l }.sortedWith(compareByDescending<Card> { it.sort }.thenByDescending { it.seen }.thenBy { it.key })
        val done = those(Look.DONE); val half = those(Look.HALF); val notes = stickers.associate { it.id to it.note }
        fun Card.noted(s: Show) = copy(note = if (id.isEmpty()) s.note else notes[id].orEmpty())
        val shows = kept.shows.mapNotNull { s -> whole(s)?.noted(s) }
        val seen = (strips(those(Look.SEEN)) + shows).sortedByDescending { it.sort }; val left = (those(Look.LEFT) + kept.shows.mapNotNull { s -> left(s)?.noted(s) }).sortedByDescending { it.sort }; val count = tickets.size
        // a ticket that isn't used yet has the number it would get
        val next = (those(Look.WAITING) + those(Look.ADVANCE)).mapIndexed { i, c -> c.copy(no = count + 1 + i) }
        val halves = half.map { c -> c.copy(no = count + 1) }
        val passes = kept.shows.filter { left(it) == null }.flatMap { s -> passes(s).map { (k, how) -> k.noted(s) to how } }.sortedWith(compareBy<Pair<Card, Int>> { it.second }.thenByDescending { it.first.sort }.thenBy { it.first.key })
        // a season left alone for weeks is no longer what you're watching now
        val current = passes.filter { (k, how) -> now - k.sort < (if (how == 0) 45 else if (how < 0) 1 else 0) * 24 * HOUR }.map { it.first }
        val nowPile = done + (halves + current).sortedByDescending { it.sort }
        val waiting = next.filter { it.look == Look.WAITING }; val coming = next.filter { it.look == Look.ADVANCE }; val rest = passes.map { it.first }.filter { it !in current }
        val parts = ArrayList<Part>()
        fun part(name: String, l: List<Card>, tab: Int, one: String = "TICKET", many: String = "TICKETS") { if (l.isNotEmpty()) parts += Part(name, "${l.size} ${if (l.size == 1) one else many}", l, tab) }
        part("Now", nowPile, 0); part("Next", waiting, 1); part("Coming", coming, 1); part("Seasons", rest, 2, "PASS", "PASSES")
        parts += seen.groupBy { YearMonth.from(it.day) }.toSortedMap(reverseOrder()).map { (m, l) ->
            val n = l.sumOf { if (it.whole != null) 0 else max(1, it.strip.size) }; val s = l.count { it.whole != null }; val time = l.sumOf { c -> if (c.strip.isEmpty()) c.minutes else c.strip.sumOf { it.minutes } }
            Part(m.format(DateTimeFormatter.ofPattern(if (m.year == today.year) "MMMM" else "MMMM yyyy", Locale.ENGLISH)), listOfNotNull(if (n > 0) "$n ${if (n == 1) "FILM" else "FILMS"}" else null, if (s > 0) "$s ${if (s == 1) "SHOW" else "SHOWS"}" else null, length(time)).joinToString(" · "), l, 3)
        }
        part("Gave up", left, 3)
        val byId = films.associateBy { it.id }
        val best = kept.best.mapNotNull { (k, l) -> l.mapNotNull { byId[it]?.takeIf { c -> c.look == Look.SEEN || c.look == Look.DONE } }.takeIf { it.size > 1 }?.let { cards -> Part(k, "${films.count { it.seen > 0 && k in it.kinds }} SEEN", cards, 3) } }.sortedByDescending { it.cards.size }
        return Box(listOf(nowPile, next, passes.map { it.first }, seen + left), parts, best)
    }

    /** Films seen in one go stay joined: the next one was begun within an hour of the end. [l]: the latest first. */
    private fun strips(l: List<Card>): List<Card> {
        val out = ArrayList<Card>(); val group = ArrayList<Card>()
        fun close() {
            if (group.size < 2) out += group else {
                val films = group.reversed(); val last = films.last()
                out += last.copy(key = "m:${films.first().id}", look = Look.STRIP, strip = films, title = "Marathon", run = Run(films.flatMap { it.run!!.sittings.last().parts }), minutes = films.sumOf { it.minutes }, play = null)
            }
            group.clear()
        }
        for (c in l) {
            val after = group.lastOrNull()?.run?.sittings?.last()?.start; val end = c.run?.end
            if (group.isNotEmpty() && (after == null || end == null || after - end !in -5 * MINUTE..HOUR || group.size == 5)) close()
            group += c
        }
        close()
        return out
    }

    private fun key(p: Pass) = "${p.season}:${p.from}"
    private fun sum(l: Collection<Card>, s: Show) = Whole(s.id, l.map { it.pass!!.season }.filter { it > 0 }.distinct().size, l.sumOf { it.pass!!.holes.size }, s.torn, nights = nights(s, l))
    private fun keys(l: Collection<Card>) = l.flatMap { k -> k.pass!!.holes.keys.sorted().map { "${k.pass.season}:$it" } }
    private fun nights(s: Show, l: Collection<Card>) = keys(l).map { s.seen[it] ?: 0 }.let { t -> if (t.any { it <= 1 }) 0 else t.map(::evening).distinct().size }
    /** The evening of [day]: from the first episode to the last, as Tonight noted it, and how many there were. */
    private fun night(s: Show, episodes: Collection<String>, day: LocalDate?): Pair<Run, Int>? {
        val l = episodes.mapNotNull { e -> s.runs[e]?.flatMap { it.sittings }?.filter { evening(it) == day }?.flatMap { it.parts }?.takeIf { it.isNotEmpty() } }
        return if (l.isEmpty()) null else Run(l.flatten().sortedBy { it.from }) to l.size
    }

    /**
     * The passes of a show that are begun, and the one to go on with: under way (0), not begun (1) or full (2). Once every episode of every season
     * is seen, the full ones are one ticket (-1), the pass with the last episode, whose stub can be torn off. What was torn off isn't here any more,
     * only what is new since then.
     */
    fun passes(s: Show): List<Pair<Card, Int>> {
        val all = every(s); val torn = s.torn?.passes.orEmpty()
        val rest = all.filter { (k, how) -> how != 2 || (torn[key(k.pass!!)] ?: 0) < k.pass.to }
        val known = s.seasons.isNotEmpty() || s.looked > 0; val main = all.filter { it.first.pass!!.season > 0 }
        if (!known || main.isEmpty() || main.any { it.second != 2 } || rest.none { it.second == 2 }) return rest
        val full = all.filter { it.second == 2 }.map { it.first }
        val last = rest.filter { it.second == 2 }.map { it.first }.maxWith(compareBy<Card> { it.sort }.thenBy { it.pass!!.season }.thenBy { it.pass!!.from })
        return listOf(last.copy(whole = sum(full, s), began = full.mapNotNull { it.began }.minOrNull()) to -1) + rest.filter { it.second != 2 }
    }

    /** Tears the stub off a show that was seen to the end. */
    fun tear(s: Show, now: Long): Show {
        val full = every(s).filter { it.second == 2 }.map { it.first.pass!! }; if (full.isEmpty()) return s
        val times = full.flatMap { it.holes.values }.filter { it > 1 }
        return s.copy(torn = Torn(full.associate { key(it) to it.to.toLong() }, times.minOrNull() ?: 0, times.maxOrNull() ?: 0, now, nights(s, every(s).filter { it.second == 2 }.map { it.first })), fresh = emptySet(), gaveUp = 0)
    }

    /** Everything that is out was seen, somewhere, some time; torn off today. The days of those episodes nobody knows (1). */
    fun finish(s: Show, now: Long): Show {
        val rest = (s.seasons.keys + s.have.map { it.substringBefore(':').toInt() }).filter { it > 0 }.flatMap { n -> (1..s.total(n)).map { "$n:$it" } }.filter { it !in s.seen }
        val all = s.copy(hand = s.hand - rest.filter { it in s.done }.toSet() + rest.filter { it !in s.done }.associateWith { 1L }, days = s.days + rest.associateWith { 1L })
        return tear(all, now).let { x -> x.copy(torn = x.torn?.copy(to = now)) }
    }

    /** As if it was never torn. [was]: how it was before; what [finish] filled in is empty again, also what Tonight has heard of since, unless
     *  it was watched there. Only new episodes torn onto an older ticket: what was on that one stays. */
    fun mend(s: Show, was: Torn?): Show {
        if (was != null) return s.copy(torn = was)
        val made = s.days.filter { (e, t) -> t == 1L && s.runs[e].isNullOrEmpty() }.keys
        return s.copy(torn = null, days = s.days - made, hand = s.hand - made + made.filter { it in s.done }.associateWith { 0L })
    }

    /** Another day for the [first] or the last episode of a ticket; what was seen before (or after) it moves along. */
    fun on(s: Show, k: Card, first: Boolean, d: LocalDate, now: Long): Show {
        val t = min(now, d.atTime(20, 0).atZone(zone).toInstant().toEpochMilli())
        if (k.pass == null) return s.torn?.let { o -> s.copy(torn = if (first) o.copy(from = t, to = max(if (o.to > 0) o.to else o.at, t)) else o.copy(to = t, from = if (o.from > 0) min(o.from, t) else 0)) } ?: s
        val l = keys(if (k.full) every(s).filter { it.second == 2 }.map { it.first } else listOf(k)); val seen = s.seen; val known = l.filter { seen.getValue(it) > 1 }
        val edge = if (first) known.minByOrNull { seen.getValue(it) } ?: l.firstOrNull() else known.maxByOrNull { seen.getValue(it) } ?: l.lastOrNull()
        val moved = known.filter { seen.getValue(it).let { x -> if (first) x < t else x > t } } + listOfNotNull(edge)
        return s.copy(days = s.days + moved.associateWith { t })
    }

    /** A show the owner gave up on, until another episode of it is seen. */
    fun left(s: Show): Card? {
        if (s.gaveUp <= 0 || max(s.seen.values.maxOrNull() ?: 0, s.now?.last ?: 0) > s.gaveUp) return null
        val l = every(s).map { it.first }; val of = l.map { it.pass!!.season }.filter { it > 0 }.distinct().sumOf { s.total(it) }; val w = sum(l, s).copy(of = (s.seasons.keys.filter { it > 0 }.sumOf { s.total(it) }).coerceAtLeast(of))
        return Card("g:${s.id}", Look.LEFT, s.name, s.year?.toString(), emptyList(), 0, s.sticker.orEmpty(), s.sticker ?: file(s.id), share = w.episodes / w.of.coerceAtLeast(1).toFloat(), began = l.mapNotNull { it.began }.minOrNull(), bare = s.anime, whole = w, sort = s.gaveUp)
    }

    /** The one ticket of a show that was torn, among the seen ones. */
    fun whole(s: Show): Card? {
        val t = s.torn ?: return null
        val l = every(s).map { it.first }.mapNotNull { k -> val p = k.pass!!; val to = t.passes[key(p)] ?: return@mapNotNull null; k.copy(pass = p.copy(holes = p.holes.filterKeys { it <= to })) }
        val w = sum(l, s); if (w.episodes == 0) return null
        val at = if (t.to > 0) t.to else t.at
        // seen again since it was torn: as often as the episode seen least
        val eps = keys(l); val again = eps.map { e -> s.runs[e].orEmpty().filter { it.start > t.at }.sortedBy { it.end } }; val more = again.minOf { it.size }
        val ends = listOf(at) + (0 until more).map { i -> again.maxOf { it[i].end } }; val days = ends.map(::evening); val night = night(s, eps, days.last())
        return Card(w.key, Look.SEEN, s.name, s.year?.toString(), emptyList(), w.episodes * s.minutes, s.sticker.orEmpty(), s.sticker ?: file(s.id), times = ends.size, day = days.last(), run = night?.first, days = days, began = t.from.takeIf { it > 0 }?.let(::evening), play = s.tonight.takeIf { s.have.isNotEmpty() }, seen = ends.last(), sort = ends.last(), bare = s.anime, whole = w.copy(nights = t.nights), many = night?.second ?: 0)
    }

    private fun every(s: Show): List<Pair<Card, Int>> {
        val seen = s.seen; val out = ArrayList<Pair<Card, Int>>(); var open = false; val half = s.now?.takeIf { it.episode !in seen }
        for (season in (s.seasons.keys + (s.have + seen.keys).map { it.substringBefore(':').toInt() }).distinct().sortedBy { if (it == 0) 999 else it }) {
            val total = s.total(season)
            for (from in 1..total step EACH) {
                val to = min(total, from + EACH - 1)
                val holes = (from..to).mapNotNull { n -> seen["$season:$n"]?.let { n to it } }.toMap()
                val full = holes.size == to - from + 1
                val under = half?.takeIf { it.episode.substringBefore(':') == "$season" }?.let { h -> h.episode.substringAfter(':').toIntOrNull()?.takeIf { it in from..to } }
                if (holes.isEmpty() && under == null && (open || season == 0)) continue
                if (!full) open = true
                val next = if (full) null else under ?: ((holes.keys.maxOrNull()?.plus(1) ?: from)..to).firstOrNull { it !in holes } ?: (from..to).first { it !in holes }
                val last = max(holes.values.maxOrNull() ?: 0, if (under != null) half!!.last else 0); val day = last.takeIf { it > 1 }?.let(::evening); val night = night(s, holes.keys.map { "$season:$it" }, day)
                out += Card(
                    "p:${s.id}:$season:$from", Look.PASS, s.name, s.year?.toString(), emptyList(), s.minutes, s.sticker.orEmpty(), s.sticker ?: file(s.id),
                    day = day, run = night?.first, many = night?.second ?: 0, began = (holes.values.filter { it > 1 } + listOfNotNull(last.takeIf { holes.isEmpty() && it > 1 })).minOrNull()?.let(::evening),
                    share = if (under != null) (half!!.at / half.of.toFloat()).coerceIn(0f, 1f) else 0f, left = if (under != null) ((half!!.of - half.at) / MINUTE.toFloat()).roundToInt().coerceAtLeast(1) else 0,
                    pass = Pass(s.id, s.anime, season, from, to, total > EACH, holes, next, s.minutes, (from..to).filter { "$season:$it" in s.fresh }.toSet()),
                    bare = s.anime, play = s.tonight.takeIf { next != null && "$season:$next" in s.have }, sort = max(last, if (last == 0L) s.added else 0),
                ) to if (full) 2 else if (holes.isEmpty() && under == null) 1 else 0
            }
        }
        return out
    }

    /** Whether a film's reminder is due: from ten in the morning of the day it comes out. */
    fun remindAt(e: Extra, s: Sticker): Long? = e.out?.takeIf { e.remind && s.watched <= 0 && !e.phone }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.atTime(LocalTime.of(10, 0))?.atZone(zone)?.toInstant()?.toEpochMilli()

    /** Another first day: the hour stays, never in the future. */
    fun on(seen: Long, d: LocalDate, now: Long) = rules.on(seen, d, now)

    companion object {
        /** A long show gets a new pass after this many episodes. */
        const val EACH = 25
        /** The name of a show's own picture. */
        fun file(show: String) = "show-" + show.replace(Regex("[^A-Za-z0-9]"), "-")
    }
}

/**
 * "Better than this one?" Only films of one kind are compared, three questions at most, and only once a kind has three
 * seen. The film finds its place among those compared before, like a card put into a hand of cards.
 */
object Better {
    /** The kind to compare [id] in: the one of its own with most films seen; null while that is fewer than three. */
    fun kind(id: String, seen: List<Ticket>): String? = seen.find { it.id == id }?.kinds?.map { k -> k to seen.count { k in it.kinds } }?.filter { it.second >= 3 }?.maxByOrNull { it.second }?.first

    /** The others in the order known so far, the best first; films never compared, the latest seen, when there are too few. */
    fun others(id: String, kind: String, seen: List<Ticket>, kept: Kept): List<String> {
        val of = seen.filter { kind in it.kinds && it.id != id }.map { it.id }; val known = kept.best[kind].orEmpty().filter { it in of }
        return if (known.size >= 2) known else known + of.filter { it !in known }.take(3 - known.size)
    }

    /** The next one to hold it against, after these [answers] (true: the new one is better; null: neither); null when its place is found. */
    fun ask(others: List<String>, answers: List<Boolean?>): String? {
        val (lo, hi, done) = range(others.size, answers)
        return if (done || lo >= hi || answers.size >= 3) null else others[(lo + hi) / 2]
    }

    fun place(id: String, others: List<String>, answers: List<Boolean?>): List<String> {
        val (lo, hi, done) = range(others.size, answers)
        return others.toMutableList().apply { add(if (done) lo else (lo + hi) / 2, id) }
    }

    private fun range(n: Int, answers: List<Boolean?>): Triple<Int, Int, Boolean> {
        var lo = 0; var hi = n
        for (a in answers) { val m = (lo + hi) / 2; when (a) { true -> hi = m; false -> lo = m + 1; null -> return Triple(m + 1, m + 1, true) } }
        return Triple(lo, hi, false)
    }
}
