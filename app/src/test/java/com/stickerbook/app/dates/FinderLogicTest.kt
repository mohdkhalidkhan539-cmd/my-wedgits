package com.stickerbook.app.dates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** What is read from shared words: rather nothing than a wrong date. "Now" is Sunday 27 December 2026, 10:00. */
class FinderLogicTest {
    private val now = LocalDateTime.of(2026, 12, 27, 10, 0)
    private fun text(t: String, at: LocalDateTime = now) = Finder.text(t, at)
    private fun photo(vararg l: Pair<String, Float>) = Finder.photo(l.map { Printed(it.first, it.second) }, now)
    private fun said(t: String) = text(t)?.let { "${it.day}" + (it.time?.let { x -> " $x" } ?: "") }

    @Test
    fun writtenDates() {
        for (t in listOf("9 January", "9th Jan", "Sat, 9 Jan", "January 9, 2027", "Jan 9th", "9-Jan-27", "09/01/2027", "9.1.2027", "9/1/27", "2027-01-09", "9th of January 2027", "9 JANUARY 2027", "९ जनवरी 2027", "9 जनवरी"))
            assertEquals(t, "2027-01-09", said("Meet us $t"))
        assertEquals("2027-02-14", said("Party 14 Feb 7:30") ?.take(10))
        assertEquals("only the first day of several", "2027-01-09", said("Fair 9 - 11 January"))
        assertEquals("2027-01-31", said("Pay by 1/31/2027"))
    }

    @Test
    fun wordsForDays() {
        assertEquals("2026-12-28", said("Bring the documents on Monday"))
        assertEquals("2026-12-28", said("Milte hain kal 7 baje")?.take(10))
        assertEquals("2026-12-28", said("dentist tomorrow"))
        assertEquals("2026-12-29", said("call me day after tomorrow"))
        assertEquals("2026-12-27 20:00", said("dinner tonight at 8 pm"))
        assertEquals("a Sunday on a Sunday is the next one", "2027-01-03", said("come on Sunday"))
        assertEquals("2027-01-02 19:00", said("movie Sat 7pm"))
    }

    @Test
    fun times() {
        fun t(s: String) = text("9 January $s")?.time?.toString()
        assertEquals("19:00", t("7 PM")); assertEquals("19:30", t("7.30 pm")); assertEquals("19:00", t("7:00 in the evening")); assertEquals("22:05", t("22:05"))
        assertEquals("11:00", t("11 am onwards")); assertEquals("12:00", t("12 noon")); assertEquals("00:15", t("12:15 am")); assertEquals("19:00", t("7 to 10 pm")); assertEquals("11:00", t("11-2 pm"))
        assertEquals("19:00", t("शाम 7 बजे")); assertEquals("07:15", t("07:15")); assertEquals("18:30", t("6:30")); assertEquals("09:00", t("subah 9 baje")); assertEquals("20:00", t("raat 8 baje"))
        assertNull("a price is no time", t("Rs 22.50")); assertNull(t("Seat 34"))
        assertEquals("the year is no time", "2027-01-09 19:00", said("9 January 2027 7 PM"))
        assertEquals("and a time is no year", "2027-01-09 22:05", said("9 Jan 22:05"))
    }

    @Test
    fun ratherNothing() {
        for (t in listOf("hello", "Call me 9876543210", "version 10.2.3", "9 May 2019", "12 December", "Open Mon - Sat 10 am to 8 pm", "every Monday 7 pm", "I may go", "score 3/4", "in 2027", "32 January", "31/02/2027", "kal bahut maza aaya tha", "Saturday, 10 January", "Rs 1,200", "march past", "today at 8 am", "sun is out"))
            assertNull(t, text(t))
    }

    @Test
    fun aMessageBecomesATask() {
        val a = text("Bring the documents on Monday")!!
        assertEquals("Bring the documents", a.title); assertEquals("", a.place); assertNull(a.time)
        val b = text("Dinner at Rose Garden on Saturday 8 pm")!!
        assertEquals("Rose Garden", b.place); assertEquals(LocalTime.of(20, 0), b.time); assertEquals(LocalDate.of(2027, 1, 2), b.day)
        val c = text("Hi everyone!\nParent teacher meeting\nDate: 15/01/2027\nTime: 9:30 am\nVenue: City Public School, Gomti Nagar\nPlease be on time")!!
        assertEquals("2027-01-15 09:30", "${c.day} ${c.time}"); assertEquals("City Public School, Gomti Nagar", c.place); assertEquals("Parent teacher meeting", c.title)
    }

    @Test
    fun anInvitation() {
        val f = photo("TOGETHER WITH" to 20f, "THEIR FAMILIES" to 20f, "Aisha" to 48f, "& Kabir" to 48f, "Saturday, 9 January" to 26f, "7:00 in the evening" to 26f, "Rose Garden, Lucknow" to 24f)!!
        assertEquals("2027-01-09 19:00", "${f.day} ${f.time}"); assertEquals("Rose Garden, Lucknow", f.place); assertEquals("Aisha & Kabir", f.title)
        assertEquals(listOf("4 0 19 WHEN", "5 0 19 WHEN", "6 0 20 WHERE"), f.marks.map { "${it.line} ${it.from} ${it.to} ${it.kind}" })
    }

    @Test
    fun aTicketOnAScreenshot() {
        val f = photo("9:41" to 18f, "E-Ticket" to 22f, "LKO → DEL" to 34f, "Fri, 1 January 2027" to 20f, "22:05" to 40f, "Coach B2 · Seat 34" to 18f, "Booked on 20 Dec 2026" to 14f)!!
        assertEquals("2027-01-01 22:05", "${f.day} ${f.time}"); assertEquals("LKO → DEL", f.title)
    }

    @Test
    fun aPhotoNeedsMoreThanADaysName() {
        assertNull(photo("Monday" to 40f)); assertNull(photo("Today" to 14f, "7:42 PM" to 12f)); assertNull(photo("Best before 03/2027" to 14f, "MFG 02/01/2027" to 14f))
        assertEquals(LocalDate.of(2026, 12, 28), photo("Class on Monday 7 PM" to 20f)!!.day)
    }

    @Test
    fun theDayWithATimeWins() {
        val f = photo("Invoice date 30 Dec 2026" to 12f, "Appointment 5 January 2027, 11:30 AM" to 14f, "Apollo Hospital" to 24f)!!
        assertEquals("2027-01-05 11:30", "${f.day} ${f.time}"); assertEquals("Apollo Hospital", f.place)
    }

    @Test
    fun anInvitationWithACodeBesideTheAddress() {
        val at = LocalDate.of(2026, 12, 28).atTime(9, 0)
        fun card(vararg l: Pair<String, Float>) = Finder.photo(l.map { Printed(it.first, it.second) }, at)!!
        val head = arrayOf("Dawat EWalima" to 60f, "|Aman Khan & Sara Khan" to 48f, "WEDNESDAY 30 DECEMBER 2026" to 26f, "Lunch ........... 1:00 P.M." to 26f, "Venue :-" to 24f)
        val a = card(*head, "Green Farm House OR" to 24f, "BSNL ROAD," to 24f, "HAPUR" to 24f, "Scan For Location" to 16f)
        assertEquals("Green Farm House, BSNL Road, Hapur", a.place); assertEquals("Dawat E Walima · Aman Khan & Sara Khan", a.title); assertEquals("2026-12-30 13:00", "${a.day} ${a.time}")
        assertEquals("all three lines are marked", 3, a.marks.count { it.kind == Kind.WHERE })
        assertEquals("Green Farm House, BSNL Road, Hapur", card(*head, "Green Farm House" to 24f, "OR" to 15f, "BSNL ROAD," to 24f, "HAPUR Scan For Location" to 24f).place)
        assertEquals("what follows is no address", "Green Farm House", card(*head, "Green Farm House" to 24f, "With love from us all" to 24f).place)
        assertEquals("a title over two lines stays one", "Grand Opening Sale", card("Grand Opening" to 60f, "Sale" to 58f, "Sunday 3 January 2027, 11 am" to 24f).title)
    }

    @Test
    fun aDayThatIsOver() {
        assertNull(text("today 7 pm", now.withHour(20))); assertEquals(LocalTime.of(19, 0), text("today 7 pm")!!.time)
        assertNull("last month's, without its year", text("28 November"))
    }
}
