package com.stickerbook.app.spend

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/** The money rules: every bill counted once, on its day, and nothing you added lost or added twice. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SpendLogicTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private fun d(s: String) = LocalDate.parse(s)
    private fun netflix(day: Int = 25, from: String = "2026-12-23") = Bill("n", "Netflix", 649, emi = false, day = day, from = from)
    private fun phone(paid: Int, months: Int = 12, from: String = "2026-12-23") = Bill("p", "Phone", 2499, emi = true, day = 28, months = months, paid = paid, from = from)
    private fun lines(m: Money) = m.spends.map { it.day to it.amount }

    // ---- how amounts are written ----
    @Test
    fun rupeesAreGroupedTheIndianWay() {
        assertEquals(listOf("₹0", "₹999", "₹1,000", "₹99,999", "₹1,00,000", "₹1,23,45,678"), listOf(0, 999, 1000, 99999, 100000, 12345678).map { rupees(it) })
    }

    // ---- bills ----
    @Test
    fun aBillOnThe31stComesOnTheLastDayOfShortMonths() {
        val got = listOf("2027-01", "2027-02", "2028-02", "2027-04").map { Rules.dueIn(31, YearMonth.parse(it)).toString() }
        assertEquals(listOf("2027-01-31", "2027-02-28", "2028-02-29", "2027-04-30"), got)
    }

    @Test
    fun aBillIsCountedOnItsDayNotBefore() {
        val m = Money(bills = listOf(netflix()))
        assertEquals(emptyList<Any>(), lines(Rules.count(m, d("2026-12-24"))))
        val got = Rules.count(m, d("2026-12-25")).spends.single()
        assertEquals(listOf("2026-12-25", 649, "Netflix", "n"), listOf(got.day, got.amount, got.name, got.bill))
    }

    @Test
    fun aBillIsCountedOnceAMonth() {
        var m = Money(bills = listOf(netflix()))
        listOf("2026-12-25", "2026-12-25", "2026-12-26", "2026-12-31", "2027-01-24", "2027-01-25").forEach { m = Rules.count(m, d(it)) }
        assertEquals(listOf("2026-12-25" to 649, "2027-01-25" to 649), lines(m))
    }

    @Test
    fun billsCatchUpAfterAWhileEachOnItsOwnDay() {
        val m = Rules.count(Money(bills = listOf(netflix(day = 31))), d("2027-03-01"))
        assertEquals(listOf("2026-12-31", "2027-01-31", "2027-02-28"), m.spends.map { it.day })
        assertEquals(3, m.spends.map { it.id }.toSet().size)
    }

    @Test
    fun aBillLineYouDeletedStaysDeleted() {
        val m = Rules.count(Money(bills = listOf(netflix())), d("2026-12-25")).copy(spends = emptyList())
        assertEquals(emptyList<Any>(), lines(Rules.count(m, d("2026-12-31"))))
    }

    @Test
    fun anEmiStopsAfterItsLastMonth() {
        val m = Rules.count(Money(bills = listOf(phone(paid = 10))), d("2027-06-01"))
        assertEquals(listOf("2026-12-28", "2027-01-28"), m.spends.map { it.day })
        assertEquals(12, m.bills.single().paid)
        assertNull(Rules.next(m.bills.single()))
    }

    @Test
    fun aNewBillStartsFromTheDayYouAddIt() {
        val today = d("2026-12-23")
        assertEquals(d("2027-01-05"), Rules.next(netflix(day = 5)))
        assertEquals(emptyList<Any>(), lines(Rules.count(Money(bills = listOf(netflix(day = 5))), today)))
        assertEquals(listOf("2026-12-23" to 649), lines(Rules.count(Money(bills = listOf(netflix(day = 23))), today)))
    }

    @Test
    fun movingABillsDayNeverCountsAMonthTwice() {
        // counted on the 20th, then moved to the 25th of the same month: the next one is in January
        val counted = Rules.count(Money(bills = listOf(netflix(day = 20, from = "2026-12-01"))), d("2026-12-20"))
        val moved = counted.copy(bills = counted.bills.map { it.copy(day = 25) })
        assertEquals(1, Rules.count(moved, d("2026-12-31")).spends.size)
        assertEquals(d("2027-01-25"), Rules.next(moved.bills.single()))
        // not counted yet, then moved to a day that has just gone: it is counted on that day
        val late = Rules.count(Money(bills = listOf(netflix(day = 20, from = "2026-12-01"))), d("2026-12-23"))
        assertEquals(listOf("2026-12-20" to 649), lines(late))
    }

    @Test
    fun aBillYouRemovedIsNoLongerCountedOrDue() {
        val m = Money(bills = listOf(netflix().copy(gone = true)))
        assertEquals(emptyList<Any>(), lines(Rules.count(m, d("2027-02-01"))))
        assertEquals(0, Rules.due(m.bills, YearMonth.parse("2026-12")))
    }

    @Test
    fun stillDueIsWhatIsLeftInTheMonth() {
        val bills = listOf(netflix(), phone(paid = 7), Bill("s", "Spotify", 119, false, 5, from = "2027-01-01"))
        assertEquals(649 + 2499, Rules.due(bills, YearMonth.parse("2026-12")))
        assertEquals(649 + 2499 + 119, Rules.due(bills, YearMonth.parse("2027-01")))
        assertEquals("the phone has no months left by then", 649 + 119, Rules.due(bills, YearMonth.parse("2027-06")))
        assertEquals(listOf("n"), Rules.dueOn(bills, d("2026-12-25")).map { it.id })
        assertEquals(emptyList<String>(), Rules.dueOn(bills, d("2026-12-05")).map { it.id })
    }

    @Test
    fun totals() {
        val m = listOf(Spend("1", "2026-12-23", 1, 160), Spend("2", "2026-12-23", 2, 100), Spend("3", "2026-12-01", 3, 40), Spend("4", "2026-11-30", 4, 999))
        assertEquals(260, Rules.dayTotal(m, d("2026-12-23")))
        assertEquals(300, Rules.monthTotal(m, YearMonth.parse("2026-12")))
    }

    // ---- the calendar ----
    @Test
    fun theCalendarShowsWhatEachDayCostAndWhatIsComing() {
        val bills = listOf(
            netflix().copy(picture = "logo-n.png"), phone(paid = 7).copy(picture = "own-p.png"), Bill("w", "Wifi", 500, false, 25, from = "2026-12-23"),
            Bill("s", "Spotify", 119, false, 5, from = "2027-01-01", picture = "logo-s.png", gone = true),
        )
        val m = Money(listOf(Spend("1", "2026-12-23", 1, 160), Spend("2", "2026-12-23", 2, 100), Spend("3", "2026-12-05", 0, 119, "Spotify", "bill", "s"), Spend("4", "2026-11-05", 0, 7)), bills)
        val dec = Rules.month(m, YearMonth.parse("2026-12"))
        assertEquals(31, dec.size)
        assertEquals(Day(d("2026-12-23"), 260, 0, emptyList()), dec[22])
        assertEquals("two on one day", Day(d("2026-12-25"), 0, 1149, listOf("logo-n.png")), dec[24])
        assertEquals(Day(d("2026-12-28"), 0, 2499, listOf("own-p.png")), dec[27])
        assertEquals("a removed bill keeps its sticker where it was paid", Day(d("2026-12-05"), 119, 0, listOf("logo-s.png")), dec[4])
        val jan = Rules.month(m, YearMonth.parse("2027-01"))
        assertEquals("but has none to come", Day(d("2027-01-05"), 0, 0, emptyList()), jan[4])
        assertEquals(649 + 500 + 2499, jan.sumOf { it.due })
    }

    @Test
    fun deletingALineTakesItsUndoAlong() {
        val m = Rules.tap(Rules.tap(Money(), 50, t0, today), 20, t0 + 90 * sec, today)
        val left = Rules.delete(m, m.spends.last().id)
        assertEquals(listOf(50), left.spends.map { it.amount })
        assertEquals("UNDO on the widget is about the line that is left", 50, Rules.undoable(left, t0 + 91 * sec, today)?.amount)
    }

    @Test
    fun savingTheSameThingTwiceKeepsOne() {
        val line = Spend("a", "2026-12-23", t0, 160)
        val twice = Rules.typed(Rules.typed(Money(), line), line)
        assertEquals(listOf(160), twice.spends.map { it.amount }); assertEquals(1, twice.taps.size)
        assertEquals("old offers to undo are cleared away", 1, Rules.typed(twice, line.copy(id = "later", at = line.at + Rules.UNDO_FOR + 1)).taps.size)
        assertEquals("nor when it is put back", 1, Rules.putBack(Rules.putBack(Money(), line), line).spends.size)
        val m = Rules.keep(Rules.keep(Money(), netflix()), netflix().copy(amount = 799))
        assertEquals(listOf(799), m.bills.map { it.amount })
        val o = Owed("o", "Riya", "", 1000, true, "2026-12-02")
        assertEquals(listOf(400), Rules.keep(Rules.keep(Money(), o), o.copy(amount = 400)).owed.map { it.amount })
    }

    @Test
    fun aRemovedBillIsKeptOnlyIfItWasEverPaid() {
        val m = Money(listOf(Spend("3", "2026-12-05", 0, 119, "Spotify", "bill", "s")), listOf(Bill("s", "Spotify", 119, false, 5, from = "2027-01-01"), netflix()))
        assertEquals(listOf("s" to true), Rules.remove(Rules.remove(m, "s"), "n").bills.map { it.id to it.gone })
    }

    @Test
    fun billsAreInTheOrderTheyCome() {
        val done = phone(paid = 12); val open = phone(paid = 7).copy(id = "q")
        val bills = listOf(Bill("w", "iCloud", 199, false, 12, from = "2027-01-01"), done, netflix(), open, Bill("s", "Spotify", 119, false, 5, from = "2027-01-01"), netflix().copy(id = "x", gone = true))
        assertEquals(listOf("n", "s", "w"), Rules.listed(bills, emi = false).map { it.id })
        assertEquals("a finished one goes last", listOf("q", "p"), Rules.listed(bills, emi = true).map { it.id })
    }

    // ---- words and numbers on the screens ----
    @Test
    fun datesAreSpoken() {
        assertEquals("1ST 2ND 3RD 4TH 11TH 12TH 13TH 21ST 22ND 23RD 28TH 31ST", listOf(1, 2, 3, 4, 11, 12, 13, 21, 22, 23, 28, 31).joinToString(" ") { ordinal(it) })
    }

    @Test
    fun aLineSaysWhenItWasAdded() {
        val zone = java.time.ZoneId.of("Asia/Kolkata")
        val at = java.time.ZonedDateTime.of(2026, 12, 23, 16, 12, 0, 0, zone).toInstant().toEpochMilli()
        fun moment(day: String, at: Long) = Rules.moment(Spend("a", day, at, 50), today, zone)
        assertEquals("TODAY · 4:12 PM", moment("2026-12-23", at))
        assertEquals("added later for another day: no time", "YESTERDAY", moment("2026-12-22", at))
        assertEquals("MON 21 DEC", moment("2026-12-21", 0))
        assertEquals("5 DEC 2025", moment("2025-12-05", 0))
    }

    @Test
    fun anAmountIsWholeRupeesHoweverItIsTyped() {
        val want = mapOf("160" to "160", "0050" to "50", "₹1,234.50" to "1234", "12345678" to "1234567", "abc" to "", "०१६०" to "160", "0" to "")
        assertEquals(want, want.mapValues { amountDigits(it.key) })
    }

    @Test
    fun commasStandWhereTheyBelongWhileTyping() {
        for (n in 0..7) {
            val typed = "1234567".take(n)
            val t = Commas.filter(androidx.compose.ui.text.AnnotatedString(typed))
            assertEquals(if (n == 0) "" else rupees(typed.toInt()).drop(1), t.text.text)
            val at = (0..n).map { t.offsetMapping.originalToTransformed(it) }
            assertEquals("$typed: the cursor goes forward only", at.sorted().distinct(), at)
            assertTrue("$typed: $at", at.first() == 0 && at.last() == t.text.length)
            assertEquals("$typed: and back to where it was", (0..n).toList(), at.map { t.offsetMapping.transformedToOriginal(it) })
            for (i in 0..t.text.length) assertTrue(t.offsetMapping.transformedToOriginal(i) in 0..n)
        }
    }

    // ---- the widget's keys ----
    private val today = d("2026-12-23")
    private val t0 = 1_800_000_000_000L
    private val sec = 1000L

    @Test
    fun quickTapsBecomeOneLine() {
        val m = Rules.tap(Rules.tap(Money(), 50, t0, today), 20, t0 + 5 * sec, today)
        assertEquals(listOf("2026-12-23" to 70), lines(m))
    }

    @Test
    fun tapsFarApartAreSeparateLines() {
        val m = Rules.tap(Rules.tap(Money(), 50, t0, today), 20, t0 + 90 * sec, today)
        assertEquals(listOf(50, 20), m.spends.map { it.amount })
    }

    @Test
    fun aTapNeverJoinsALineYouTypedOrNamedOrYesterdays() {
        val typed = Rules.typed(Money(), Spend("a", "2026-12-23", t0, 160, kind = Kind.STUDY))
        assertEquals("typed", listOf(160, 20), Rules.tap(typed, 20, t0 + sec, today).spends.map { it.amount })
        val tapped = Rules.tap(Money(), 50, t0, today)
        val named = Rules.edit(tapped, tapped.spends.single().copy(name = "Samosa"))
        assertEquals("named", listOf(50, 20), Rules.tap(named, 20, t0 + sec, today).spends.map { it.amount })
        assertEquals("yesterday's", listOf("2026-12-23" to 50, "2026-12-24" to 20), lines(Rules.tap(tapped, 20, t0 + sec, today.plusDays(1))))
    }

    @Test
    fun undoTakesBackOneTapAtATime() {
        var m = Rules.tap(Rules.tap(Money(), 50, t0, today), 20, t0 + sec, today)
        val last = Rules.undoable(m, t0 + 2 * sec, today)!!
        assertEquals(20, last.amount)
        m = Rules.undo(m, last.id)
        assertEquals(listOf(50), m.spends.map { it.amount })
        assertEquals("a second tap on the same undo does nothing more", m, Rules.undo(m, last.id))
        m = Rules.undo(m, Rules.undoable(m, t0 + 3 * sec, today)!!.id)
        assertEquals(emptyList<Any>(), m.spends)
        assertNull(Rules.undoable(m, t0 + 4 * sec, today))
    }

    @Test
    fun undoIsOfferedForTenMinutesAndOnlyToday() {
        val m = Rules.tap(Money(), 50, t0, today)
        assertEquals(50, Rules.undoable(m, t0 + 9 * 60 * sec, today)?.amount)
        assertNull(Rules.undoable(m, t0 + 11 * 60 * sec, today))
        assertNull(Rules.undoable(m, t0 + sec, today.plusDays(1)))
    }

    @Test
    fun undoNeverTouchesALineYouEditedOrABill() {
        val m = Rules.tap(Money(), 50, t0, today)
        assertNull(Rules.undoable(Rules.edit(m, m.spends.single().copy(name = "Samosa")), t0 + sec, today))
        assertNull(Rules.undoable(Rules.count(Money(bills = listOf(netflix(day = 23))), today), t0 + sec, today))
        val typed = Rules.typed(Money(), Spend("a", "2026-12-23", t0, 160, "Notebook"))
        assertEquals(emptyList<Any>(), Rules.undo(typed, Rules.undoable(typed, t0 + sec, today)!!.id).spends)
    }

    @Test
    fun aDaysLinesAreInTheOrderTheyHappened() {
        val m = listOf(Spend("late", "2026-12-23", 9, 1), Spend("other", "2026-12-22", 1, 1), Spend("early", "2026-12-23", 3, 1), Spend("bill", "2026-12-23", 0, 1, bill = "n"))
        assertEquals(listOf("bill", "early", "late"), Rules.linesOn(m, today).map { it.id })
    }

    // ---- the words beside bills and people ----
    @Test
    fun billsSayWhenTheyGo() {
        fun note(b: Bill, on: String): Note { val m = Rules.count(Money(bills = listOf(b)), d(on)); return Rules.billNote(m.bills.single(), m.spends, d(on)) }
        assertEquals(Note("GOES ON 25 · IN 2 DAYS", true), note(netflix(), "2026-12-23"))
        assertEquals(Note("GOES ON 25 · TOMORROW", true), note(netflix(), "2026-12-24"))
        assertEquals(Note("PAID TODAY", false), note(netflix(), "2026-12-25"))
        assertEquals(Note("PAID ON 25", false), note(netflix(), "2026-12-30"))
        assertEquals("the next one is close, even if it is next month", Note("GOES ON 2 · IN 3 DAYS", false), note(netflix(day = 2, from = "2026-12-01"), "2026-12-30"))
        assertEquals(Note("DUE 28 · IN 5 DAYS", false), note(phone(paid = 7), "2026-12-23"))
        assertEquals(Note("NEXT 5 JAN", false), note(netflix(day = 5), "2026-12-23"))
        assertEquals(Note("ALL 12 PAID", false), note(phone(paid = 11), "2026-12-28"))
    }

    @Test
    fun owedMoneyTurnsRedAfterTwoWeeks() {
        fun o(what: String, day: String, toMe: Boolean = true) = Rules.owedNote(Owed("1", "Aman", what, 450, toMe, day), today)
        assertEquals(Note("MOVIE TICKETS · 12 DEC", false), o("Movie tickets", "2026-12-12"))
        assertEquals(Note("LENT · 2 DEC · 3 WEEKS", true), o("", "2026-12-02"))
        assertEquals(Note("BORROWED · 9 DEC · 2 WEEKS", true), o("", "2026-12-09", toMe = false))
        assertEquals(Note("LENT · 1 OCT · 2 MONTHS", true), o("", "2026-10-01"))
        assertEquals(Note("LENT · TODAY", false), o("", "2026-12-23"))
    }

    // ---- kept on the phone ----
    @Test
    fun everythingIsStillThereAfterARestart() {
        val all = Money(
            listOf(Spend("s", "2026-12-23", t0, 160, "Notebook \"A4\"", Kind.STUDY), Spend("t", "2026-12-05", 0, 119, "Spotify", "bill", "b")),
            listOf(Bill("b", "Spotify", 119, false, 5, from = "2027-01-01", picture = "x.png", gone = true), Bill("c", "Phone", 2499, true, 28, 12, 7, "2999-01-01")),
            listOf(Owed("o", "Riya", "", 1000, true, "2026-12-02"), Owed("q", "Sameer", "Books", 600, false, "2026-12-18")),
            listOf(Tap("u", "s", 160, t0, quick = false)),
        )
        SpendStore.update(ctx) { all }
        assertEquals(all, SpendStore.load(ctx))
    }

    @Test
    fun openingCountsTheBillsOnce() {
        val now = LocalDate.now()
        SpendStore.update(ctx) { Money(bills = listOf(netflix(day = now.dayOfMonth, from = now.toString()))) }
        assertEquals(listOf(now.toString() to 649), lines(SpendStore.load(ctx)))
        assertEquals(1, SpendStore.load(ctx).spends.size)
        assertTrue(File(ctx.filesDir, "spend.json").readText().contains("Netflix"))
    }

    @Test
    fun aDamagedFileFallsBackToTheOneBefore() {
        SpendStore.update(ctx) { Money(listOf(Spend("s", "2026-12-23", t0, 160))) }
        SpendStore.update(ctx) { it.copy(spends = it.spends + Spend("t", "2026-12-23", t0, 10)) }
        File(ctx.filesDir, "spend.json").writeText("{\"spends\":[{")
        assertEquals(listOf(160), SpendStore.load(ctx).spends.map { it.amount })
        assertFalse(SpendStore.load(ctx).spends.isEmpty())
    }

    // ---- logos: a wrong one is worse than none ----
    private val onPhone = listOf(
        "Phone", "Home", "Music", "Google", "Google Pay", "Google One", "YouTube", "YT Music", "Prime Video", "Amazon", "JioSaavn", "JioTV", "JioHotstar", "MyJio",
        "Airtel", "Netflix", "Spotify", "CRED", "X", "OnePlus Store", "HDFC Securities", "HDFC Bank", "SonyLIV", "Photos", "Vi Movies & TV", "Vi", "YONO SBI",
        "Bajaj Finance", "Samsung Health", "Tata Neu", "Play Store",
    )

    @Test
    fun aLogoIsFoundFromTheNameYouType() {
        val want = mapOf(
            "netflix " to "Netflix", "Netflix subscription" to "Netflix", "Papa's Netflix" to "Netflix", "Spotify" to "Spotify",
            "YouTube Premium" to "YouTube", "youtube music" to "YT Music", "Google One" to "Google One", "Prime" to "Prime Video", "Amazon Prime Video" to "Prime Video",
            "Hotstar" to "JioHotstar", "Jio recharge" to "MyJio", "Jio fiber" to "MyJio", "airtel postpaid" to "Airtel", "sony liv" to "SonyLIV", "HDFC loan" to "HDFC Bank",
            "HDFC credit card" to "HDFC Bank", "SBI home loan" to "YONO SBI", "Bajaj Finserv EMI" to "Bajaj Finance", "Phone Bajaj" to "Bajaj Finance",
            "OnePlus 15R EMI" to "OnePlus Store", "X Premium" to "X", "Vi" to "Vi", "Vi 299" to "Vi",
        )
        assertEquals(want, want.mapValues { (typed, _) -> Logos.best(typed, onPhone) { it } })
    }

    @Test
    fun ordinaryWordsAndStrangersGetNoLogo() {
        val ordinary = listOf("Phone", "phone emi", "Home loan", "Music", "Rent", "My rent", "Gym", "Bike EMI", "EMI 2", "Wifi", "iPhone 15 Pro EMI", "Air conditioner", "Credit card", "Office rent", "")
        ordinary.forEach { assertNull(it, Logos.best(it, onPhone) { a -> a }) }
        assertEquals("never looked up online", emptyList<String>(), ordinary.flatMap { Logos.terms(it) })
        // another app of the same company is a wrong logo too
        listOf("iPhone X", "Google Drive", "a", "Apple Music", "Amazon Music", "Sony TV EMI", "Samsung phone", "Tata car loan", "Tata Play").forEach { assertNull(it, Logos.best(it, onPhone) { a -> a }) }
    }

    @Test
    fun theSearchIsAskedForTheNameWithoutThePlan() {
        val want = mapOf(
            "Netflix subscription" to listOf("netflix"), "Airtel 349" to listOf("airtel"), "Vi 299" to listOf("vi"), "Apple Music" to listOf("apple music"),
            "Microsoft 365" to listOf("microsoft 365"), "SBI card EMI" to listOf("sbi card", "sbi"), "1Password" to listOf("1password"), "X" to emptyList(),
        )
        assertEquals(want, want.mapValues { (typed, _) -> Logos.terms(typed) })
    }

    /** what the search answers: each app's name and how many people rated it */
    private fun found(typed: String, vararg apps: String): String? {
        val list = apps.map { JSONObject().put("trackName", it.substringBeforeLast(' ')).put("userRatingCount", it.substringAfterLast(' ').toInt()).put("artworkUrl512", "https://$it") }
        return Logos.search(typed, JSONObject().put("results", JSONArray(list)).toString())?.removePrefix("https://")?.substringBeforeLast(' ')
    }

    @Test
    fun theSearchFindsTheRightLogoInRealAnswers() {
        // Apple's answers of December 2026
        assertEquals("Spotify: Music and Podcasts", found("Spotify", "Musi - Player for Spotify 80000", "Spotify: Music and Podcasts 5575697"))
        assertEquals("Apple Music", found("Apple Music", "Apple Store 23162", "Apple Music 173778", "Amazon Music: Songs & Podcasts 296622"))
        assertEquals("Sony LIV", found("Sony", "Sony LIV 106823", "Sony | Sound Connect 9159", "Sony | Music Center 11089"))
        assertEquals("Hero App", found("Hero bike loan", "Hero Wars: Alliance RPG 4327", "Hero App 1334", "Score! Hero 61479"))
        assertEquals("Samsung Shop", found("Samsung phone EMI", "SmartThings 56352", "Samsung Health 11267", "Samsung Shop 5752"))
        assertEquals("Bajaj Finance: Loans, UPI & FD", found("Bajaj Finserv EMI", "Bajaj Markets: Loan & Finance 23641", "Bajaj Finance: Loans, UPI & FD 564419"))
        assertEquals("HDFC Bank App: Banking & Cards", found("HDFC credit card", "PayZapp UPI, Pixel Credit Card 278122", "HDFC Bank App: Banking & Cards 467837"))
        assertEquals("SBI Card: Manage Credit Card", found("SBI card", "YONO SBI: Banking, UPI & Pay 181463", "SBI Card: Manage Credit Card 70961"))
        assertEquals("MyJio: For Everything Jio", found("Jio fiber", "JioHotstar 1996009", "MyJio: For Everything Jio 1467843", "JioHome 5938"))
        assertEquals("JioHotstar", found("Hotstar", "JioHotstar 1996009", "Instagram 8291604"))
        assertEquals("Amazon Kindle: Reading App", found("Kindle Unlimited", "Amazon Kindle: Reading App 178233", "Apple Books 18988"))
        assertEquals("PlayStation App", found("PlayStation Plus", "PlayStation App 1328", "PS Remote Play 341"))
        assertEquals("XBOX", found("Xbox Game Pass", "XBOX 2644", "Steam Mobile 293"))
        assertEquals("Groww Stocks, Mutual Fund, IPO", found("Groww SIP", "Groww Stocks, Mutual Fund, IPO 217424", "Groww Credit: Instant Loan App 4765"))
        assertEquals("the first that fits", "Tata Play Smart: 500+ Channels", found("Tata Play", "Tata Play Smart: 500+ Channels 15061", "Tata Play Binge: 30+ OTTs 14790", "Tata Play Fiber 19350"))
        assertEquals("Vi: Recharges & Payments", found("Vi", "Vi Movies & TV - 20 OTTs 24630", "Vi: Recharges & Payments 1078968"))
    }

    @Test
    fun theSearchRatherFindsNothingThanTheWrongLogo() {
        assertNull(found("Apple Music", "Apple Store 23162", "Apple TV 89135", "Spotify: Music and Podcasts 5575697"))
        assertNull(found("Microsoft 365", "Microsoft Copilot 193367", "Microsoft Outlook 971628", "Microsoft Word 259088"))
        assertNull(found("Office 365", "Microsoft Outlook 971628", "WPS Office-AI Doc, PDF, Sheet 17662"))
        assertNull("which of its apps?", found("Adobe subscription", "Adobe Scan: PDF & OCR Scanner 1112037", "Adobe Express: Create Anything 40835", "Adobe Premiere: Video Editor 32147"))
        assertNull(found("Sony TV EMI", "Sony LIV 106823", "Sony | Sound Connect 9159"))
        assertNull(found("Tata car loan", "Tata CLiQ Fashion Shopping 146374", "Tata Neu: UPI, Cards, Rewards 84230"))
        assertNull("a small app with the name in it", found("BGMI", "BATTLEGROUNDS MOBILE INDIA 792431", "BGMI Air 2131"))
        assertNull("not well known", found("Netflix", "Netflix 12"))
        assertNull("another app", found("Netflix", "Prime Video 900000"))
        assertNull(found("Rent", "Rent 900000"))
        assertNull(Logos.search("Netflix", "<html>"))
    }

    @Test
    fun aLogoFoundLateOnlyGoesOnTheBillItWasFoundFor() {
        fun bill(id: String, name: String, picture: String? = null) = Bill(id, name, 100, false, 5, from = "2026-12-01", picture = picture)
        val m = Money(bills = listOf(bill("a", "Netflix"), bill("b", "Netflix", "own-1.png"), bill("c", "Rent")))
        fun wears(id: String) = Rules.wear(m, id, "Netflix", "logo-9.png").bills.associate { it.id to it.picture }
        assertEquals(mapOf("a" to "logo-9.png", "b" to "own-1.png", "c" to null), wears("a"))
        assertEquals("your own sticker stays", "own-1.png", wears("b")["b"])
        assertEquals("it is called something else by now", null, wears("c")["c"])
        assertEquals("the bill is gone", m, Rules.wear(m, "x", "Netflix", "logo-9.png"))
    }
}
