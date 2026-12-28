package com.stickerbook.app.voice

import com.stickerbook.app.dates.Finder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One thing to do that was heard: in a few words, when it was said to be, and the words it was said with. */
data class Heard(val text: String, val day: LocalDate?, val time: LocalTime?, val words: String)

/** What the phone's own language model makes of a talk. It is asked in [ask] and understood in [read]; a day is never its own idea. */
object Sum {
    class Made(val title: String, val short: String, val todo: List<Heard>)

    fun ask(words: String, now: LocalDateTime) = """
        Below is what a person said out loud, written down by a phone. It may mix Hindi and English and may hold mistakes.
        Today is ${now.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ENGLISH))}.
        Answer in simple English, in exactly this form and nothing else:
        TITLE: what it is about, at most six words
        SUMMARY: one or two short sentences, only with what was said
        TASK: one thing this person still has to do | the day and time if it was said, else - | the exact words it was said with
        Write one TASK line for each thing to do, and none if there is nothing to do. Never make anything up.

        For example, for the words "Kal shaam ko 5 baje doctor ke paas jana hai aur ghar aate hue milk bhi lena hai" the answer is:
        TITLE: Doctor and milk
        SUMMARY: There is a visit to the doctor tomorrow at 5 pm. Milk is needed too.
        TASK: Go to the doctor | tomorrow 5 pm | Kal shaam ko 5 baje doctor ke paas jana hai
        TASK: Buy milk | - | ghar aate hue milk bhi lena hai

        WORDS:
    """.trimIndent() + "\n" + words

    private val head = Regex("""^[\s*#>•-]*(TITLE|SUMMARY|TASK)[\s*]*\d*[\s*]*:[\s*]*""", RegexOption.IGNORE_CASE)
    private fun tidy(s: String) = s.trim().trim('*', '"', '“', '”', '`').trim()

    /** Null if the answer isn't one. */
    fun read(answer: String, said: String, now: LocalDateTime): Made? {
        var title = ""; var short = ""; val todo = ArrayList<Heard>(); var at = ""
        for (l in answer.lines()) {
            val m = head.find(l); val rest = if (m == null) l else l.substring(m.range.last + 1)
            if (m == null) { if (at == "SUMMARY" && l.isNotBlank()) short = "$short ${tidy(l)}".trim(); continue }
            at = m.groupValues[1].uppercase()
            when (at) {
                "TITLE" -> title = tidy(rest).trimEnd('.')
                "SUMMARY" -> short = tidy(rest)
                else -> {
                    val p = rest.split('|').map(::tidy); val text = p[0].trimEnd('.').replaceFirstChar(Char::uppercase)
                    if (text.count(Char::isLetter) < 2 || text.lowercase() in setOf("none", "nothing", "n/a") || todo.any { it.text.equals(text, true) }) continue
                    val own = p.getOrElse(2) { "" }.takeIf { Red.find(said, it) != null } ?: ""
                    // the words themselves count most: the model sometimes leaves a "kal subah" out
                    val (d, t) = listOf(p.getOrElse(1) { "" }, own, text).map { When.of(it, now) }.firstOrNull { it.first != null } ?: (null to null)
                    todo += Heard(text, d, t, own)
                }
            }
        }
        return if (title.isEmpty() && short.isEmpty()) null else Made(title.ifEmpty { first(said) }, short, todo.take(12))
    }

    /** Without a model: the first words stand for the title. */
    fun first(said: String): String { val w = said.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }; return w.take(6).joinToString(" ").trimEnd('.', ',') + if (w.size > 6) "…" else "" }

    /** A long talk in pieces the model can hold, each ending with a sentence where possible. */
    fun parts(said: String, max: Int = 6000): List<String> {
        val out = ArrayList<String>(); var s = said.trim()
        while (s.length > max) { val cut = s.lastIndexOf(". ", max).takeIf { it > max / 2 }?.plus(1) ?: s.lastIndexOf(' ', max).takeIf { it > 0 } ?: max; out += s.substring(0, cut).trim(); s = s.substring(cut).trim() }
        return out + s
    }
}

/** A day and a time from a few spoken words. When in doubt none: a wrong date is worse than no date. */
object When {
    private val DAYS = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")
    private val name = Regex("""\b(monday|tuesday|wednesday|thursday|friday|saturday|sunday|somvar|somwar|mangalwar|budhwar|guruwar|shukrawar|shaniwar|raviwar|itwar)\b""")
    private val HINDI = mapOf("somvar" to 0, "somwar" to 0, "mangalwar" to 1, "budhwar" to 2, "guruwar" to 3, "shukrawar" to 4, "shaniwar" to 5, "raviwar" to 6, "itwar" to 6)
    private val inDays = Regex("""\bin (\d{1,2}|a|one|two|three|four|five|six) (day|week)s?\b""")
    private val NUM = mapOf("a" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6)
    private val before = Regex("""\b(?:before|se pehle)\b""")
    private val gone = Regex("""\b(?:yesterday|last|ago|tha|thi|gaya|gayi)\b""")

    fun of(words: String, now: LocalDateTime): Pair<LocalDate?, LocalTime?> {
        val s = words.lowercase().trim(); if (s.length < 3 || gone.containsMatchIn(s)) return null to null
        val today = now.toLocalDate()
        val found = Finder.text(words, now)
        var day = found?.day ?: when {
            Regex("""\b(?:day after tomorrow|parso|parson)\b""").containsMatchIn(s) -> today.plusDays(2)
            Regex("""\b(?:tomorrow|kal)\b""").containsMatchIn(s) -> today.plusDays(1)
            Regex("""\b(?:today|tonight|aaj|this (?:morning|afternoon|evening))\b""").containsMatchIn(s) -> today
            else -> name.find(s)?.value?.let { n -> val d = DayOfWeek.of((HINDI[n] ?: DAYS.indexOf(n.take(3))) + 1); generateSequence(today.plusDays(1)) { it.plusDays(1) }.first { it.dayOfWeek == d } }
                ?: inDays.find(s)?.let { m -> today.plusDays((m.groupValues[1].toIntOrNull() ?: NUM.getValue(m.groupValues[1])).toLong() * if (m.groupValues[2] == "week") 7 else 1) }
        }
        val clock = found?.time ?: Finder.text("tomorrow $words", now)?.time
        // "before Saturday" is Friday at the latest; "before 5" is still that day
        if (day != null && found?.time == null && before.find(s)?.let { b -> !Regex("""^\s*\d""").containsMatchIn(s.substring(b.range.last + 1)) } == true && day > today) return maxOf(day.minusDays(1), today) to null
        val time = clock ?: when {
            Regex("""\b(?:morning|subah)\b""").containsMatchIn(s) -> LocalTime.of(9, 0)
            Regex("""\b(?:afternoon|dopahar)\b""").containsMatchIn(s) -> LocalTime.of(14, 0)
            Regex("""\b(?:evening|shaam|sham)\b""").containsMatchIn(s) -> LocalTime.of(18, 0)
            Regex("""\b(?:tonight|night|raat)\b""").containsMatchIn(s) -> LocalTime.of(20, 0)
            else -> null
        }
        if (day == null && clock != null) day = if (clock.isAfter(now.toLocalTime())) today else today.plusDays(1)
        if (day == today && time != null && !time.isAfter(now.toLocalTime())) return day to null
        return if (day == null) null to null else day to time
    }
}

/** Where in the whole text a few of its words stand: for the red ribbon. */
object Red {
    private val token = Regex("""[\p{L}\p{M}\p{N}]+""")

    /** The place of [quote] in [text]; small differences are forgiven, anything else is not found. */
    fun find(text: String, quote: String): IntRange? {
        val q = token.findAll(quote.lowercase()).map { it.value }.toList(); if (q.isEmpty() || q.size == 1 && q[0].length < 4) return null
        val t = token.findAll(text).toList(); val w = t.map { it.value.lowercase() }; if (w.size < q.size) return null
        var best = -1; var hits = 0
        for (i in 0..w.size - q.size) { var n = 0; for (k in q.indices) if (w[i + k] == q[k]) n++; if (n > hits) { hits = n; best = i } }
        if (best < 0 || hits < q.size * .75f) return null
        var e = t[best + q.size - 1].range.last; if (text.getOrNull(e + 1) in setOf('.', ',', '!', '?')) e++
        return t[best].range.first..e
    }

    /** All red places of a page, in order and apart. */
    fun all(text: String, quotes: List<String>): List<IntRange> {
        val out = ArrayList<IntRange>()
        for (r in quotes.mapNotNull { find(text, it) }.sortedBy { it.first }) if (out.isEmpty() || r.first > out.last().last) out += r else if (r.last > out.last().last) out[out.size - 1] = out.last().first..r.last
        return out
    }
}
