package com.stickerbook.app.dates

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

enum class Kind { WHEN, WHERE }

/** Where something was read: characters [from] until [to] of line [line]. */
data class Mark(val line: Int, val from: Int, val to: Int, val kind: Kind)

/** One line on a photo, and how tall its letters are: the largest words are what it is about. */
data class Printed(val text: String, val high: Float)

/** Something with a date: what it is, when and where, and the words that said so. */
data class Found(val day: LocalDate, val time: LocalTime?, val place: String, val title: String, val marks: List<Mark>)

/**
 * Reads a date, a time and a place from words, in English and Hindi, the Indian way round (9/1 is 9 January).
 * It knows patterns, it doesn't understand: when in doubt it finds nothing, for a wrong date is worse than none.
 */
object Finder {
    private const val FAR = 730L
    private val I = setOf(RegexOption.IGNORE_CASE)
    private const val B = """(?<![\p{L}\p{M}\p{N}])"""
    private const val E = """(?![\p{L}\p{M}\p{N}])"""

    private val months = listOf(
        "january|jan|जनवरी", "february|feb|फरवरी|फ़रवरी", "march|mar|मार्च", "april|apr|अप्रैल", "may|मई", "june|jun|जून", "july|jul|जुलाई",
        "august|aug|अगस्त", "september|sept|sep|सितंबर|सितम्बर", "october|oct|अक्टूबर|अक्तूबर", "november|nov|नवंबर|नवम्बर", "december|dec|दिसंबर|दिसम्बर",
    )
    private val days = listOf(
        "monday|somvar|somwar|सोमवार" to "mon", "tuesday|mangalvar|mangalwar|मंगलवार" to "tues|tue", "wednesday|budhvar|budhwar|बुधवार" to "wed", "thursday|guruvar|guruwar|गुरुवार|गुरूवार" to "thurs|thu",
        "friday|shukravar|shukrawar|शुक्रवार" to "fri", "saturday|shanivar|shaniwar|शनिवार" to "sat", "sunday|ravivar|raviwar|itwar|रविवार|इतवार" to "sun",
    )
    private val M = months.joinToString("|")
    private val LONG = days.joinToString("|") { it.first }
    private val SHORT = days.joinToString("|") { it.second }
    private fun month(s: String) = months.indexOfFirst { s.lowercase().trimEnd('.') in it.split('|') } + 1
    private fun weekday(s: String) = days.indexOfFirst { s.lowercase().trimEnd('.') in (it.first + "|" + it.second).split('|') }.let { if (it < 0) null else DayOfWeek.of(it + 1) }

    // ---- days ----
    private const val YEAR = """(?:[\s,./'’-]*(20\d{2})(?!\d)|\s?['’/.-]\s?(\d{2})(?![\d:.]))?"""
    private val dayMonth = Regex("""(?<![\d:.,/])(\d{1,2})\s*(?:st|nd|rd|th)?(?:\s*(?:-|–|to|&|and)\s*\d{1,2}\s*(?:st|nd|rd|th)?)?\s*(?:of\s+)?[-./, ]*($M)$E\.?$YEAR""", I)
    private val monthDay = Regex("""$B($M)$E\.?\s*(\d{1,2})(?:st|nd|rd|th)?(?![\d:/])(?!\s*(?:am|pm|a\.m|p\.m|baje|बजे))(?:[\s,]+(20\d{2})(?!\d))?""", I)
    private val numbers = Regex("""(?<![\d./-])(\d{1,2})([/.-])(\d{1,2})\2(20\d{2}|\d{2})(?![\d/-]|\.\d)""")
    private val iso = Regex("""(?<![\d./-])(20\d{2})-(\d{2})-(\d{2})(?!\d)""")
    private val name = Regex("""$B($LONG|$SHORT)$E""", I)
    private val often = Regex("""$B(?:every|each|daily|har)$E|हर\s|$B(?:$LONG|$SHORT)s?\.?\s*(?:-|–|to|se)\s*(?:$LONG|$SHORT)""", I)
    private val near = Regex("""$B(day after tomorrow|tomorrow|tmrw|tmr|tonight|today|parso|parson|kal|aaj|परसों|कल|आज)$E""", I)
    private val gone = Regex("""$B(?:tha|thi|gaya|gayi|aaya|was|were|yesterday)$E|था|थी|थे""", I)
    /** a date that says something else than when to be there */
    private val other = Regex("""$B(?:booked|booking date|issued?|invoice|born|birth|d\.?o\.?b|mfg|mfd|manufactured|packed|printed|updated|posted|sent|joined|since|expir\w*|best before|use by)$E""", I)

    // ---- times ----
    private const val AP = """([ap])\.?\s?m$E\.?"""
    private val span = Regex("""(?<![\d:./])(\d{1,2})(?:[:.](\d{2}))?\s*(?:-|–|to)\s*(\d{1,2})(?:[:.]\d{2})?\s*$AP""", I)
    private val halves = Regex("""(?<![\d:./])(\d{1,2})(?:[:.](\d{2}))?\s*$AP""", I)
    private val clock = Regex("""(?<![\d:./])(\d{1,2}):(\d{2})(?![\d:])""")
    private val oclock = Regex("""(?<![\d:./])(\d{1,2})(?:[:.](\d{2}))?\s*(?:o['’]?\s?clock|baje|bje|बजे)$E""", I)
    private val noon = Regex("""$B(?:12\s*)?(?:noon)$E""", I)
    private val bareAt = Regex("""(?:$B(?:at|by|around)\s+|@\s*)(\d{1,2})(?!\s*(?:st|nd|rd|th|%|rs|$M)$E)(?![\d:./%,-])(?=\s*(?:$|[.!?]|on$E|today|tomorrow|tonight|sharp|in the))""", I)
    private val late = Regex("""$B(?:evening|night|tonight|afternoon|shaam|sham|raat|dopahar|p\.?m)$E|शाम|रात|दोपहर""", I)
    private val early = Regex("""$B(?:morning|subah|a\.?m)$E|सुबह""", I)

    private class Day(val day: LocalDate, val line: Int, val at: IntRange, val exact: Boolean, val sure: Boolean)
    private class Hour(val time: LocalTime, val line: Int, val at: IntRange, val plain: Boolean)

    /** Words somebody sent: here "tomorrow" and "on Monday" count too. */
    fun text(t: String, now: LocalDateTime): Found? = find(t.lines().map { Printed(it, 0f) }, now, true)

    /** The lines on a photo, from top to bottom. */
    fun photo(lines: List<Printed>, now: LocalDateTime): Found? = find(lines, now, false)

    /** Hindi figures as the usual ones, dashes and spaces alike; every character keeps its place. */
    private fun plain(s: String) = buildString(s.length) { for (c in s) append(when (c) { in '०'..'९' -> '0' + (c - '०'); '\u00A0', '\u202F', '\u2009' -> ' '; '—', '‐', '‑' -> '-'; else -> c }) }

    private fun find(printed: List<Printed>, now: LocalDateTime, sent: Boolean): Found? {
        val lines = printed.map { plain(it.text) }; val today = now.toLocalDate()
        val hours = lines.flatMapIndexed { i, l -> hours(l, i, sent) }.filterNot { !sent && it.plain && it.line == 0 && lines.size > 1 && lines[0].count(Char::isLetter) < 4 } // the phone's own clock on a screenshot
        fun hourFor(d: Day) = hours.filter { h -> h.line - d.line in -1..3 && !(h.line == d.line && h.at.first in d.at) }.minByOrNull { h -> abs(h.line - d.line) * 2 + (if (h.line < d.line) 1 else 0) + if (h.plain) .5f else 0f }
        val best = lines.flatMapIndexed { i, l -> days(l, i, today, sent) }.map { d -> d to hourFor(d) }
            .filter { (d, h) -> !d.day.isBefore(today) && ChronoUnit.DAYS.between(today, d.day) <= FAR && !(d.day == today && h != null && h.time.isBefore(now.toLocalTime())) }
            .filter { (d, h) -> sent || d.exact || h?.line == d.line }
            .maxByOrNull { (d, h) -> (if (h == null) 0 else if (h.line == d.line) 5 else 3) + (if (d.exact) 3 else 0) + (if (d.sure) 1 else 0) - d.line * .01f } ?: return null
        val (d, h) = best
        val marks = ArrayList<Mark>()
        if (h != null && h.line == d.line && gap(lines[d.line], d.at, h.at) <= 6) marks += Mark(d.line, minOf(d.at.first, h.at.first), maxOf(d.at.last, h.at.last) + 1, Kind.WHEN)
        else { marks += Mark(d.line, d.at.first, d.at.last + 1, Kind.WHEN); h?.let { marks += Mark(it.line, it.at.first, it.at.last + 1, Kind.WHEN) } }
        val place = place(printed, lines, d.line, marks.toList())
        place?.let { marks += it.second }
        return Found(d.day, h?.time, place?.first ?: "", if (sent) aboutText(printed.map { it.text }, marks) else aboutPhoto(printed, marks), marks.sortedWith(compareBy({ it.line }, { it.from })))
    }

    private fun gap(l: String, a: IntRange, b: IntRange) = if (a.first < b.first) b.first - a.last - 1 else a.first - b.last - 1

    private fun days(l: String, line: Int, today: LocalDate, sent: Boolean): List<Day> {
        if (other.containsMatchIn(l)) return emptyList()
        val out = ArrayList<Day>(); val repeats = often.containsMatchIn(l)
        fun date(y: Int, m: Int, d: Int) = runCatching { LocalDate.of(y, m, d) }.getOrNull()
        fun named(at: IntRange): MatchResult? = name.findAll(l).firstOrNull { it.range.last < at.first && at.first - it.range.last <= 4 || it.range.first > at.last && it.range.first - at.last <= 4 }
        /** Without its year it is the coming one, unless that is nearly a year away (then it has just been) or its weekday says otherwise. */
        fun add(y: Int?, m: Int, d: Int, at: IntRange) {
            val n = named(at); val w = n?.let { weekday(it.value) }
            val day = if (y != null) date(if (y < 100) 2000 + y else y, m, d) else (0..1).firstNotNullOfOrNull { k -> date(today.year + k, m, d)?.takeIf { !it.isBefore(today) } }?.takeIf { ChronoUnit.DAYS.between(today, it) < 300 && (w == null || it.dayOfWeek == w) }
            if (day != null) out += Day(day, line, if (n != null) minOf(at.first, n.range.first)..maxOf(at.last, n.range.last) else at, true, w == day.dayOfWeek)
        }
        fun MatchResult.n(i: Int) = groupValues[i].toIntOrNull()
        dayMonth.findAll(l).forEach { add(it.n(3) ?: it.n(4), month(it.groupValues[2]), it.n(1)!!, trim(l, it.range)) }
        if (out.isEmpty()) monthDay.findAll(l).forEach { add(it.n(3), month(it.groupValues[1]), it.n(2)!!, trim(l, it.range)) }
        numbers.findAll(l).forEach { val a = it.n(1)!!; val b = it.n(3)!!; if (b <= 12) add(it.n(4), b, a, it.range) else if (a <= 12) add(it.n(4), a, b, it.range) }
        iso.findAll(l).forEach { add(it.n(1), it.n(2)!!, it.n(3)!!, it.range) }
        if (out.isNotEmpty() || repeats || dayMonth.containsMatchIn(l) || numbers.containsMatchIn(l)) return out
        near.find(l)?.let { m ->
            val w = m.value.lowercase(); val hindi = w in setOf("kal", "parso", "parson", "कल", "परसों")
            // kal is yesterday as well: only with a time, and not in a story about what was
            if (gone.containsMatchIn(l) || hindi && hours(l, line, sent).isEmpty()) return out
            out += Day(today.plusDays(when (w) { "today", "tonight", "aaj", "आज" -> 0L; "day after tomorrow", "parso", "parson", "परसों" -> 2L; else -> 1L }), line, m.range, false, false)
            return out
        }
        name.findAll(l).forEach { m ->
            val short = weekday(m.value)!!.let { w -> m.value.lowercase() in days[w.value - 1].second.split('|') }
            val before = l.substring(0, m.range.first).trimEnd().substringAfterLast(' ').lowercase()
            if (short && before !in setOf("on", "this", "next", "by", "coming") && hours(l, line, sent).none { gap(l, m.range, it.at) <= 5 }) return@forEach
            if (before in setOf("last", "since") || gone.containsMatchIn(l)) return@forEach
            var d = today.plusDays(1); while (d.dayOfWeek != weekday(m.value)) d = d.plusDays(1)
            out += Day(d, line, m.range, false, false)
        }
        return out
    }

    private fun trim(l: String, r: IntRange): IntRange { var e = r.last; while (e > r.first && !l[e].isLetterOrDigit() && Character.getType(l[e]) != Character.NON_SPACING_MARK.toInt() && Character.getType(l[e]) != Character.COMBINING_SPACING_MARK.toInt()) e--; return r.first..e }

    private fun hours(l: String, line: Int, sent: Boolean): List<Hour> {
        val out = ArrayList<Hour>(); val pm = late.containsMatchIn(l); val am = early.containsMatchIn(l)
        fun add(h: Int, m: Int, half: Char?, at: IntRange, plain: Boolean = false, zero: Boolean = false) {
            if (h > 23 || m > 59 || half != null && h !in 1..12 || out.any { it.at.first <= at.last && at.first <= it.at.last }) return
            val hour = when {
                half != null -> h % 12 + if (half == 'p') 12 else 0
                h > 12 || h == 0 -> h
                pm && !am -> if (h == 12) 12 else h + 12
                am && !pm -> h % 12
                zero || h > 7 -> h
                else -> h + 12 // "7:00" on an invitation is the evening
            }
            // the words beside it that settle it belong to it
            val tail = Regex("""^\s*(?:in the (?:morning|evening|afternoon)|at night|onwards|sharp)$E""", I).find(l.substring(at.last + 1))
            out += Hour(LocalTime.of(hour, m), line, at.first..(at.last + (tail?.value?.length ?: 0)), plain && tail == null)
        }
        fun MatchResult.n(i: Int) = groupValues[i].toIntOrNull()
        span.findAll(l).forEach { val a = it.n(1)!!; val b = it.n(3)!!; val p = it.groupValues[4][0].lowercaseChar(); add(a, it.n(2) ?: 0, if (p == 'p' && a % 12 > b % 12) 'a' else p, trim(l, it.range)) }
        halves.findAll(l).forEach { add(it.n(1)!!, it.n(2) ?: 0, it.groupValues[3][0].lowercaseChar(), trim(l, it.range)) }
        noon.findAll(l).forEach { add(12, 0, 'p', it.range) }
        oclock.findAll(l).forEach { add(it.n(1)!!, it.n(2) ?: 0, null, it.range) }
        clock.findAll(l).forEach { add(it.n(1)!!, it.n(2)!!, null, it.range, true, it.groupValues[1].startsWith("0")) }
        if (sent) bareAt.findAll(l).forEach { add(it.n(1)!!, 0, null, it.range) }
        return out
    }

    // ---- where ----
    private val label = Regex("""^\W*(?:venue|place|location|address|where|स्थान|पता)\s*(?:[:\-–]+\s*|$)""", I)
    private val site = Regex("""$B(?:garden|gardens|hall|hotel|resort|palace|lawn|lawns|banquet|school|college|university|hospital|clinic|temple|mandir|masjid|mosque|church|gurudwara|gurdwara|stadium|auditorium|theatre|theater|cinema|cinemas|pvr|inox|mall|restaurant|cafe|café|farmhouse|farm|park|bhawan|bhavan|station|airport|centre|center|ground|grounds|villa|convention|studio|library|museum)$E|होटल|लॉन|मंदिर|भवन|गार्डन|पैलेस|अस्पताल|स्कूल""", I)
    private val atName = Regex("""$B(?:at|in)\s+(?:the\s+)?(\p{Lu}[\p{L}'’&.]*(?:\s+(?:\p{Lu}[\p{L}'’&.]*|of|the|&))*(?:,\s*\p{Lu}[\p{L}'’.]*(?:\s+\p{Lu}[\p{L}'’.]*)*)?)""")

    /** printed between an address and the code to scan for it; it belongs to neither */
    private val orEnd = Regex("""(?<![,\s])\s+OR\s*$""")
    private val orStart = Regex("""^\s*OR\s+""")
    private val scan = Regex("""\s*$B(?:scan|qr)$E.*$""", I)
    private val nothing = Regex("""^\W*(?:OR\W*|$B(?:scan|qr)$E.*)?$""", I)
    private val street = Regex("""$B(?:road|rd|street|marg|nagar|sector|colony|chowk|near|opp|opposite|behind|highway|bypass|phase|block|plot|vihar|enclave|bazaar|bazar|market|village|district|distt|tehsil|floor)$E|(?<!\d)\d{6}(?!\d)|रोड|नगर|मार्ग|चौक""", I)
    private val noStreet = Regex("""$B(?:rsvp|contact|call|phone|mob|mobile|tel|date|time|day)$E|\d{7}""", I)

    /** ROAD as Road; BSNL stays. */
    private fun calm(s: String) = if (s.any(Char::isLowerCase)) s else Regex("""\p{L}{4,}""").replace(s) { m -> if (m.value.any { it in "AEIOU" }) m.value.lowercase().replaceFirstChar(Char::uppercase) else m.value }

    private fun place(printed: List<Printed>, l: List<String>, day: Int, taken: List<Mark>): Pair<String, List<Mark>>? {
        fun free(i: Int) = taken.none { it.line == i }
        fun whole(i: Int, from: Int = 0): Pair<String, Mark>? { val all = printed[i].text.substring(from); val lead = orStart.find(all)?.value?.length ?: 0; val t = all.substring(lead).replace(scan, "").replace(orEnd, ""); val a = from + lead + t.indexOfFirst { !it.isWhitespace() }; val s = t.trim().trimEnd('.', ',', '|').trimEnd(); return if (s.length in 3..70) s to Mark(i, a, a + s.length, Kind.WHERE) else null }
        /** On a photo an address goes on over the next lines: after a comma, or with a road in them. */
        fun more(first: Pair<String, Mark>?): Pair<String, List<Mark>>? {
            var last = first ?: return null; val parts = arrayListOf(last); var i = last.second.line + 1
            while (printed[last.second.line].high > 0f && i < l.size && parts.size < 3) {
                if (nothing.matches(l[i])) { i++; continue }
                val open = printed[last.second.line].text.substring(last.second.to).trimStart().startsWith(",")
                if (!free(i) || field.containsMatchIn(l[i]) || noStreet.containsMatchIn(l[i]) || l[i].count(Char::isLetter) < 3 || !(open || street.containsMatchIn(l[i]))) break
                last = whole(i) ?: break; parts += last; i++
            }
            return parts.joinToString(", ") { calm(it.first) }.takeIf { parts.size > 1 }?.let { it to parts.map { p -> p.second } } ?: (first.first to listOf(first.second))
        }
        for (i in l.indices) label.find(l[i])?.let { m -> if (m.range.last + 1 < l[i].trimEnd().length) { if (free(i)) return more(whole(i, m.range.last + 1)) } else if (i + 1 < l.size && free(i + 1)) return more(whole(i + 1)) }
        for (i in l.indices) atName.find(l[i])?.let { m ->
            val g = m.groups[1]!!; var s = g.value; var cut = s.length
            for (r in listOf(name, Regex("""$B(?:$M)$E""", I), near)) r.find(s)?.let { cut = minOf(cut, it.range.first) }
            s = s.substring(0, cut).trim().trimEnd('.', ',')
            if (s.length >= 3 && (site.containsMatchIn(s) || printed[i].high == 0f)) return s to listOf(Mark(i, g.range.first, g.range.first + s.length, Kind.WHERE))
        }
        return l.indices.filter { free(it) && it - day in -4..6 && l[it].length <= 60 && site.containsMatchIn(l[it]) }.minByOrNull { abs(it - day) + if (it < day) 3 else 0 }?.let { more(whole(it)) }
    }

    // ---- what ----
    private val hello = Regex("""^\W*(?:hi|hello|hey|dear|good (?:morning|evening|afternoon)|namaste|नमस्ते|greetings|assalam\w*|salaam)$E""", I)
    private val field = Regex("""^\W*(?:date|time|day|when|venue|place|location|address|where|दिनांक|समय|स्थान)\s*[:\-–]""", I)
    private val loose = Regex("""\s*(?:$B(?:on|by|at|for|from|this|next|coming|before|till|date|time)|[,:;|@–-])\s*$""", I)

    /** The message without the words that are on the date label already. */
    private fun aboutText(l: List<String>, marks: List<Mark>): String {
        fun rest(i: Int): String {
            var s = l[i]
            for (m in marks.filter { it.line == i && it.kind == Kind.WHEN }.sortedByDescending { it.from }) {
                var a = s.substring(0, m.from); while (loose.containsMatchIn(a)) a = a.replace(loose, "")
                s = a.trimEnd() + " " + s.substring(m.to).trimStart(' ', ',', '.', '-')
            }
            return s.trim().trimEnd(',', '-', ':', '.').trim()
        }
        val fit = l.indices.filter { !field.containsMatchIn(l[it]) && !hello.containsMatchIn(l[it]) && rest(it).count(Char::isLetter) >= 3 }
        val i = fit.firstOrNull { rest(it).trim().contains(' ') } ?: fit.firstOrNull()
        return short(if (i != null) rest(i) else l.firstOrNull { it.isNotBlank() }?.trim() ?: "")
    }

    /** "Dawat EWalima": the E stands so close that the phone reads it as one word */
    private val walima = Regex("""(?<=\p{L}) E\s?(?=\p{Lu}\p{Ll}{3})""")

    /** The largest words on the photo, with the lines of the same size that go on with it. */
    private fun aboutPhoto(l: List<Printed>, marks: List<Mark>): String {
        fun fits(i: Int) = i in l.indices && marks.none { it.line == i } && l[i].text.count(Char::isLetter) >= 3
        val top = l.indices.filter(::fits).maxByOrNull { l[it].high } ?: return ""
        var a = top; var b = top
        while (fits(b + 1) && b - a < 2 && l[b + 1].high >= l[top].high * .75f) b++
        while (fits(a - 1) && b - a < 2 && l[a - 1].high >= l[top].high * .75f) a--
        // "Dawat E Walima" and whose it is, two lines: a bar read there, or the "&" of two names, tells
        val out = StringBuilder(); val bar = { c: Char -> c == '|' || c.isWhitespace() }
        for (i in a..b) {
            val t = l[i].text.trim().trim(bar).replace(walima, " E "); val before = if (i > a) l[i - 1].text else ""
            val apart = i > a && (before.trim().endsWith('|') || l[i].text.trim().startsWith('|') || '&' in t.drop(1) && '&' !in before && before.trim().contains(' '))
            out.append(if (i == a) "" else if (apart) " · " else " ").append(t)
        }
        return short(out.toString())
    }

    private fun short(s: String): String = s.replace(Regex("""\s+"""), " ").let { if (it.length <= 90) it else it.take(90).substringBeforeLast(' ') + "…" }
}
