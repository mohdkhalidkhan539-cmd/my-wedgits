package com.stickerbook.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class WordsLogicTest {
    // a Monday
    private val now = LocalDateTime.of(2026, 12, 28, 10, 0)
    private fun d(n: Int) = now.toLocalDate().plusDays(n.toLong())

    @Test
    fun hindiInEnglishLetters() {
        assertEquals("Kal subah bank jana hai card ke bare mein and buy a gift for a wedding before Saturday", Latin.of("कल सुबह बैंक जाना है कार्ड के बारे में and buy a gift for a wedding before Saturday"))
        val want = mapOf("मुझे दवाई लेनी है" to "Mujhe dawai leni hai", "आज शाम को दूध और पानी लाना है" to "Aaj shaam ko doodh aur pani lana hai", "लड़का करना बदलना अपना" to "Ladka karna badalna apna", "ठीक है, काम नहीं हुआ।" to "Theek hai, kaam nahi hua.",
            "शादी के लिए कपड़े चाहिए" to "Shadi ke liye kapde chahiye", "उसका नाम राम है" to "Uska naam raam hai", "कोई भाई से बात करो" to "Koi bhai se baat karo", "५ बजे" to "5 baje", "मित्र ज़रूर आएगा" to "Mitra zarur aayega", "हम लोग वापस गए" to "Ham log wapas gaye", "क्या हाल है" to "Kya haal hai")
        for ((h, l) in want) assertEquals(l, Latin.of(h))
        assertEquals("nothing to change", "buy milk", Latin.of("buy milk"))
    }

    @Test
    fun days() {
        val want = mapOf(
            "tomorrow morning" to (d(1) to LocalTime.of(9, 0)), "tomorrow 5 pm" to (d(1) to LocalTime.of(17, 0)), "kal subah bank jana hai" to (d(1) to LocalTime.of(9, 0)), "Saturday" to (d(5) to null), "before Saturday" to (d(4) to null),
            "Buy a gift for a wedding before Saturday" to (d(4) to null), "parso shaam ko" to (d(2) to LocalTime.of(18, 0)), "tonight" to (d(0) to LocalTime.of(20, 0)), "at 4 pm" to (d(0) to LocalTime.of(16, 0)), "5 January" to (LocalDate.of(2027, 1, 5) to null),
            "in three days" to (d(3) to null), "today" to (d(0) to null), "this morning" to (d(0) to null), "Thursday evening" to (d(3) to LocalTime.of(18, 0)), "kal shaam 5 baje" to (d(1) to LocalTime.of(17, 0)),
        )
        for ((s, w) in want) assertEquals(s, w, When.of(s, now))
        for (s in listOf("-", "", "none", "not said", "yesterday", "soon", "call the bank", "last Friday")) assertEquals(s, null to null, When.of(s, now))
    }

    private val said = "Kal subah bank jana hai card ke bare mein and buy a gift for a wedding before Saturday"

    @Test
    fun theAnswerOfThePhone() {
        // as the owner's phone answered: no days, and a full stop behind everything
        val a = Sum.read("TITLE: Bank visit and gift shopping\nSUMMARY: The person needs to go to the bank.\nTASK: Go to the bank about the card.\nTASK: Buy a gift for a wedding before Saturday.", said, now)!!
        assertEquals("Bank visit and gift shopping", a.title); assertEquals(listOf("Go to the bank about the card", "Buy a gift for a wedding before Saturday"), a.todo.map { it.text }); assertEquals(listOf(null, d(4)), a.todo.map { it.day })
        val b = Sum.read("**TITLE:** Bank\nSUMMARY: One.\nTwo.\n- TASK: go to the bank | - | Kal subah bank jana hai card ke bare mein\n- TASK: Buy a gift | before Saturday | \"buy a gift for the wedding\"\nTASK: none", said, now)!!
        assertEquals("One. Two.", b.short); assertEquals(2, b.todo.size)
        assertEquals("the words know the day", d(1) to LocalTime.of(9, 0), b.todo[0].day to b.todo[0].time)
        assertEquals("buy a gift for a wedding", said.substring(Red.find(said, b.todo[1].words)!!))
        assertNull("not an answer", Sum.read("I can't help with that", said, now))
        assertTrue("Monday 28 December 2026" in Sum.ask(said, now) && Sum.ask(said, now).endsWith(said))
    }

    @Test
    fun redWords() {
        val t = "Okay so I still have to iron the kurta and buy a gift. Also call the bank tomorrow morning about the card."
        assertEquals(listOf("iron the kurta", "buy a gift.", "call the bank tomorrow morning"), Red.all(t, listOf("Call the bank tomorrow morning", "iron the kurta", "buy a gift", "sell the house")).map { t.substring(it) })
        assertNull(Red.find(t, "the")); assertNull(Red.find(t, ""))
        assertEquals("overlapping ones are one", 1, Red.all(t, listOf("have to iron the kurta", "iron the kurta and buy")).size)
    }

    @Test
    fun longTalks() {
        val long = "This is a sentence of some length. ".repeat(500); val p = Sum.parts(long)
        assertTrue(p.size > 2 && p.all { it.length <= 6000 && it.endsWith(".") }); assertEquals(long.trim(), p.joinToString(" "))
        assertEquals("One two three four five six…", Sum.first("One two three four five six seven")); assertEquals(listOf(""), Sum.parts(""))
    }
}
