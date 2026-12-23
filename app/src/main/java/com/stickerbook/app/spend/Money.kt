package com.stickerbook.app.spend

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

/** One amount spent, on [day] (yyyy-MM-dd). [bill] is the EMI or autopay it came from, if it was counted by itself. */
data class Spend(val id: String, val day: String, val at: Long, val amount: Int, val name: String = "", val kind: String = "other", val bill: String? = null)

/**
 * Something that goes every month on [day] (1 to 31; the last day of a shorter month). An EMI ends after [months], of which
 * [paid] are behind you. Dates before [from] are over: they were counted, or the bill wasn't here yet.
 * [gone]: you removed it. It is only kept so that the days it was paid on keep their sticker.
 */
data class Bill(
    val id: String, val name: String, val amount: Int, val emi: Boolean, val day: Int, val months: Int = 0, val paid: Int = 0,
    val from: String, val picture: String? = null, val gone: Boolean = false,
) {
    val done get() = emi && paid >= months
    val active get() = !gone && !done
}

/** Money between you and [name]: [toMe] they owe you, else you owe them. Since [day]. */
data class Owed(val id: String, val name: String, val what: String, val amount: Int, val toMe: Boolean, val day: String)

/** An amount added a moment ago with the widget, so that it can be taken back. [quick]: with a +10 +20 +50 +100 key. */
data class Tap(val id: String, val spend: String, val amount: Int, val at: Long, val quick: Boolean)

/** Everything the Spend widget and its app keep. */
data class Money(val spends: List<Spend> = emptyList(), val bills: List<Bill> = emptyList(), val owed: List<Owed> = emptyList(), val taps: List<Tap> = emptyList())

/** One date on the calendar: what it cost, what is still to go on it, and the stickers of its bills. */
data class Day(val date: LocalDate, val spent: Int, val due: Int, val stickers: List<String>)

/** A small line of words; [now] ones are red. */
data class Note(val text: String, val now: Boolean)

/** What a line was for. */
object Kind {
    const val FOOD = "food"
    const val TRAVEL = "travel"
    const val STUDY = "study"
    const val OTHER = "other"
}

/** ₹1,23,456: the last three digits, then twos. */
fun rupees(n: Int): String {
    val s = n.toString()
    val head = s.dropLast(3)
    return "₹" + if (head.isEmpty()) s else head.reversed().chunked(2).joinToString(",").reversed() + "," + s.takeLast(3)
}

/** 1ST, 2ND, 23RD, 11TH */
fun ordinal(n: Int): String = "$n" + if (n % 100 in 11..13) "TH" else when (n % 10) { 1 -> "ST"; 2 -> "ND"; 3 -> "RD"; else -> "TH" }

/** Only the figures of an amount as it is typed or pasted: whole rupees, seven figures at most. */
fun amountDigits(s: String): String = s.substringBefore('.').filter { it.isDigit() }.map { it.digitToInt() }.joinToString("").trimStart('0').take(7)

fun newId(): String = UUID.randomUUID().toString()

/** What is due when, and what it adds up to. Only sums: nothing here reads or writes the phone. */
object Rules {
    fun dueIn(day: Int, month: YearMonth): LocalDate = month.atDay(day.coerceIn(1, month.lengthOfMonth()))

    /** The days [b] still has to come, first one first. An autopay has no last one. */
    private fun coming(b: Bill): Sequence<LocalDate> {
        if (!b.active) return emptySequence()
        val from = LocalDate.parse(b.from)
        val all = generateSequence(YearMonth.from(from)) { it.plusMonths(1) }.map { dueIn(b.day, it) }.dropWhile { it < from }
        return if (b.emi) all.take(b.months - b.paid) else all
    }

    fun next(b: Bill): LocalDate? = coming(b).firstOrNull()

    /** Adds the bills whose day has come, each on its own day, and moves them on to the next month. */
    fun count(m: Money, today: LocalDate): Money {
        val lines = ArrayList<Spend>()
        val bills = m.bills.map { b ->
            val days = coming(b).takeWhile { it <= today }.toList()
            if (days.isEmpty()) return@map b
            days.forEach { lines += Spend(newId(), it.toString(), 0L, b.amount, b.name, "bill", b.id) }
            b.copy(paid = if (b.emi) b.paid + days.size else 0, from = YearMonth.from(days.last()).plusMonths(1).atDay(1).toString())
        }
        return if (lines.isEmpty()) m else m.copy(spends = m.spends + lines, bills = bills)
    }

    /** The bills still to come on [date]. */
    fun dueOn(bills: List<Bill>, date: LocalDate): List<Bill> = bills.filter { b -> coming(b).takeWhile { it <= date }.any { it == date } }

    /** What is still to go in [month]. */
    fun due(bills: List<Bill>, month: YearMonth): Int = bills.sumOf { b -> coming(b).takeWhile { it <= month.atEndOfMonth() }.filter { YearMonth.from(it) == month }.count() * b.amount }

    /** Every date of [month] as the calendar shows it. */
    fun month(m: Money, month: YearMonth): List<Day> {
        val lines = m.spends.filter { it.day.startsWith(month.toString()) }.groupBy { it.day }
        val pictures = m.bills.associate { it.id to it.picture }
        val due = m.bills.flatMap { b -> coming(b).takeWhile { it <= month.atEndOfMonth() }.filter { YearMonth.from(it) == month }.map { it to b } }.groupBy({ it.first }, { it.second })
        return (1..month.lengthOfMonth()).map { n ->
            val d = month.atDay(n)
            val went = lines[d.toString()].orEmpty(); val goes = due[d].orEmpty()
            Day(d, went.sumOf { it.amount }, goes.sumOf { it.amount }, (went.mapNotNull { pictures[it.bill] } + goes.mapNotNull { it.picture }).distinct())
        }
    }

    /** The EMIs or the autopays you have, the next to go first and finished ones last. */
    fun listed(bills: List<Bill>, emi: Boolean): List<Bill> = bills.filter { it.emi == emi && !it.gone }.sortedBy { next(it) ?: LocalDate.MAX }

    fun dayTotal(spends: List<Spend>, day: LocalDate): Int = day.toString().let { d -> spends.sumOf { if (it.day == d) it.amount else 0 } }
    fun monthTotal(spends: List<Spend>, month: YearMonth): Int = month.toString().let { m -> spends.sumOf { if (it.day.startsWith(m)) it.amount else 0 } }

    /** A day's lines in the order they happened; the ones counted by themselves come first. */
    fun linesOn(spends: List<Spend>, day: LocalDate): List<Spend> = day.toString().let { d -> spends.filter { it.day == d }.sortedBy { it.at } }

    // ---- adding with the widget, and taking it back ----
    /** Taps this close together are one purchase: +50 and +20 make one line of ₹70. */
    private const val JOIN = 60_000L
    /** How long the widget offers to take the last amount back. Later, open the line in the app. */
    const val UNDO_FOR = 10 * 60_000L

    private fun recent(m: Money, now: Long) = m.taps.filter { now - it.at < UNDO_FOR }

    /** One of the widget's amount keys. */
    fun tap(m: Money, amount: Int, now: Long, today: LocalDate): Money {
        val recent = recent(m, now)
        val last = recent.lastOrNull()?.takeIf { it.quick && now - it.at <= JOIN }
        val line = m.spends.find { it.id == last?.spend && it.day == today.toString() }
        val s = line?.copy(amount = line.amount + amount) ?: Spend(newId(), today.toString(), now, amount)
        return m.copy(spends = if (line == null) m.spends + s else m.spends.map { if (it.id == s.id) s else it }, taps = recent + Tap(newId(), s.id, amount, now, quick = true))
    }

    /** A line typed on the typing screen. Pressing ADD twice adds it once. */
    fun typed(m: Money, s: Spend): Money = if (m.spends.any { it.id == s.id }) m else m.copy(spends = m.spends + s, taps = recent(m, s.at) + Tap(newId(), s.id, s.amount, s.at, quick = false))

    /** What the widget's UNDO would take back now. */
    fun undoable(m: Money, now: Long, today: LocalDate): Tap? = m.taps.lastOrNull()?.takeIf { t ->
        now - t.at <= UNDO_FOR && m.spends.any { it.id == t.spend && it.day == today.toString() }
    }

    /** Takes back exactly the tap [tap]; nothing if that already happened. */
    fun undo(m: Money, tap: String): Money {
        val t = m.taps.find { it.id == tap } ?: return m
        return m.copy(spends = m.spends.mapNotNull { if (it.id != t.spend) it else if (it.amount <= t.amount) null else it.copy(amount = it.amount - t.amount) }, taps = m.taps - t)
    }

    /** A line changed in the app. From then on the widget's UNDO leaves it alone. */
    fun edit(m: Money, s: Spend): Money = m.copy(spends = m.spends.map { if (it.id == s.id) s else it }, taps = m.taps.filter { it.spend != s.id })

    /** Takes a line out, and with it the widget's offer to undo it. */
    fun delete(m: Money, id: String): Money = m.copy(spends = m.spends.filter { it.id != id }, taps = m.taps.filter { it.spend != id })

    /** A deleted line, back where it was. */
    fun putBack(m: Money, s: Spend): Money = if (m.spends.any { it.id == s.id }) m else m.copy(spends = m.spends + s)

    /** A logo that was found for [name] only after the bill [id] was saved: it goes on if the bill is still called that and has no sticker. */
    fun wear(m: Money, id: String, name: String, picture: String): Money =
        m.copy(bills = m.bills.map { if (it.id == id && it.name == name && it.picture == null) it.copy(picture = picture) else it })

    /** Adds [b], or changes the bill it already is. */
    fun keep(m: Money, b: Bill): Money = m.copy(bills = if (m.bills.any { it.id == b.id }) m.bills.map { if (it.id == b.id) b else it } else m.bills + b)
    fun keep(m: Money, o: Owed): Money = m.copy(owed = if (m.owed.any { it.id == o.id }) m.owed.map { if (it.id == o.id) o else it } else m.owed + o)

    /** Stops a bill. One that was ever paid is still remembered, see [Bill.gone]. */
    fun remove(m: Money, bill: String): Money =
        m.copy(bills = if (m.spends.any { it.bill == bill }) m.bills.map { if (it.id == bill) it.copy(gone = true) else it } else m.bills.filter { it.id != bill })

    // ---- the words beside bills and people ----
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private fun short(d: LocalDate) = d.format(dayMonth).uppercase()

    /** When [b] goes next, or when it went. */
    fun billNote(b: Bill, spends: List<Spend>, today: LocalDate): Note {
        if (b.done) return Note("ALL ${b.months} PAID", false)
        val next = next(b) ?: return Note("", false)
        val days = ChronoUnit.DAYS.between(today, next)
        if (YearMonth.from(next) == YearMonth.from(today) || days <= 7) {
            val wait = when (days) { 0L -> "TODAY"; 1L -> "TOMORROW"; else -> "IN $days DAYS" }
            return Note("${if (b.emi) "DUE" else "GOES ON"} ${next.dayOfMonth} · $wait", days <= 2)
        }
        val paid = spends.filter { it.bill == b.id && it.day.startsWith(YearMonth.from(today).toString()) }.maxOfOrNull { LocalDate.parse(it.day) }
        return Note(if (paid == null) "NEXT ${short(next)}" else if (paid == today) "PAID TODAY" else "PAID ON ${paid.dayOfMonth}", false)
    }

    /** What it was for and since when; after two weeks also for how long, in red. */
    fun owedNote(o: Owed, today: LocalDate): Note {
        val day = LocalDate.parse(o.day)
        val days = ChronoUnit.DAYS.between(day, today)
        val what = o.what.trim().ifEmpty { if (o.toMe) "Lent" else "Borrowed" }.uppercase()
        val long = if (days < 14) "" else if (days < 60) " · ${days / 7} WEEKS" else " · ${days / 30} MONTHS"
        return Note("$what · ${if (days == 0L) "TODAY" else short(day)}$long", days >= 14)
    }

    /** When [s] was added; the time only if it was added on its own day. */
    fun moment(s: Spend, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): String {
        val day = LocalDate.parse(s.day)
        val at = Instant.ofEpochMilli(s.at).atZone(zone)
        val on = when {
            day == today -> "TODAY"
            day == today.minusDays(1) -> "YESTERDAY"
            day.year == today.year -> day.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))
            else -> day.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
        }.uppercase()
        return if (at.toLocalDate() == day) "$on · ${at.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)).uppercase()}" else on
    }
}
