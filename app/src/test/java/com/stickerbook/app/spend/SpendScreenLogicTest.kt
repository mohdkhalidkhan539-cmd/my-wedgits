package com.stickerbook.app.spend

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.stickerbook.app.Settled
import com.stickerbook.app.screenRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

/** Uses the real Spend app like a finger would, and looks at what it kept. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class SpendScreenLogicTest {
    @get:Rule(order = 0) val settled = Settled()
    @get:Rule(order = 1) val ui = screenRule()
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val today = LocalDate.now()
    private val text = BillPicture.text
    private val image = BillPicture.image
    private var screen: ActivityScenario<SpendActivity>? = null

    private fun open(m: Money = Money(), pad: Boolean = false) {
        BillPicture.text = { null }
        SpendStore.update(app) { m }
        screen = ActivityScenario.launch(Intent(app, SpendActivity::class.java).putExtra(SpendWidget.PAD.name, pad))
    }

    @After fun close() { screen?.close(); BillPicture.text = text; BillPicture.image = image }

    private val kept get() = SpendStore.load(app)
    private fun press(text: String) = ui.onNodeWithText(text).performClick()
    private fun key(text: String) = ui.onNode(hasText(text) and hasAnyAncestor(hasTestTag("pad"))).performClick()
    private fun type(field: String, text: String) = ui.onNode(hasContentDescription(field)).performTextReplacement(text)
    private fun shown(text: String) = ui.onNodeWithText(text).assertIsDisplayed()
    private fun gone(text: String) = ui.onNodeWithText(text).assertDoesNotExist()
    /** the calendar turned to [day]'s month, and its date pressed */
    private fun pick(day: LocalDate) {
        if (YearMonth.from(day) > YearMonth.from(today)) ui.onNode(hasContentDescription("Next month")).performClick()
        if (YearMonth.from(day) < YearMonth.from(today)) ui.onNode(hasContentDescription("Month before")).performClick()
        ui.onNodeWithTag("$day").performClick()
    }

    // ---- spending ----
    @Test
    fun anAmountIsTypedOnTheKeypad() {
        open()
        press("+ ADD SPEND")
        listOf("0", "1", "6", "0", "0").forEach(::key)
        ui.onNode(hasContentDescription("Delete last")).performClick()
        key("STUDY")
        type("Note", "Notebook")
        key("ADD")
        val s = kept.spends.single()
        assertEquals(listOf(today.toString(), 160, "Notebook", Kind.STUDY), listOf(s.day, s.amount, s.name, s.kind))
        ui.onNodeWithTag("pad").assertDoesNotExist()
        shown("Notebook")
    }

    @Test
    fun nothingIsAddedWithoutAnAmount() {
        open()
        press("+ ADD SPEND")
        key("ADD")
        assertEquals(emptyList<Spend>(), kept.spends)
        ui.onNodeWithTag("pad").assertIsDisplayed()
    }

    @Test
    fun theWidgetsInkKeyOpensTheKeypadAndLeavesWhenDone() {
        open(pad = true)
        key("5"); key("0"); key("ADD")
        assertEquals(listOf(50), kept.spends.map { it.amount })
        screen!!.onActivity { assertFalse("the screen stays for next time", it.isFinishing) }
    }

    @Test
    fun anAmountCanBeAddedToADayThatHasGone() {
        val day = today.minusDays(1)
        open()
        pick(day)
        press("+ ADD SPEND")
        key("7"); key("5"); key("ADD")
        assertEquals(listOf(day.toString() to 75), kept.spends.map { it.day to it.amount })
        shown("Add a note")
    }

    @Test
    fun aLineFromTheWidgetIsNamedWithATap() {
        open(Money(listOf(Spend("a", "$today", 1, 50))))
        press("Add a note")
        type("Note", "Samosa")
        press("FOOD")
        press("SAVE")
        val s = kept.spends.single()
        assertEquals(listOf("a", 50, "Samosa", Kind.FOOD), listOf(s.id, s.amount, s.name, s.kind))
        shown("Samosa")
    }

    @Test
    fun aLinesAmountIsCorrectedOrTheLineDeletedAndPutBack() {
        open(Money(listOf(Spend("a", "$today", 1, 50, "Chai"))))
        press("Chai")
        type("Amount", "30")
        press("SAVE")
        assertEquals(listOf(30), kept.spends.map { it.amount })
        press("Chai")
        press("DELETE")
        assertEquals(emptyList<Spend>(), kept.spends)
        press("UNDO")
        assertEquals(listOf(30), kept.spends.map { it.amount })
        shown("Chai")
    }

    // ---- bills ----
    @Test
    fun anAutopayIsTypedInOnce() {
        val day = today.plusDays(2)
        open()
        press("BILLS")
        press("+ ADD EMI OR AUTOPAY")
        type("Name", "Netflix"); type("Amount", "649"); type("Day of the month", "${day.dayOfMonth}")
        press("SAVE")
        val b = kept.bills.single()
        assertEquals(listOf("Netflix", 649, false, day.dayOfMonth, "$today"), listOf(b.name, b.amount, b.emi, b.day, b.from))
        shown("Netflix"); shown("₹649 A MONTH")
        press("SPEND"); pick(day)
        shown("Netflix")
        assertEquals("nothing is spent before its day", emptyList<Spend>(), kept.spends)
    }

    @Test
    fun anEmiKnowsHowManyMonthsAreLeft() {
        open()
        press("BILLS")
        press("+ ADD EMI OR AUTOPAY")
        press("EMI")
        type("Name", "Phone"); type("Amount", "2499"); type("Day of the month", "${today.plusDays(5).dayOfMonth}"); type("Months in all", "12"); type("Already paid", "7")
        press("SAVE")
        val b = kept.bills.single()
        assertEquals(listOf(true, 12, 7), listOf(b.emi, b.months, b.paid))
    }

    @Test
    fun anUnfinishedBillIsNotSaved() {
        open()
        press("BILLS")
        press("+ ADD EMI OR AUTOPAY")
        press("SAVE")
        type("Name", "Netflix"); press("SAVE")
        type("Amount", "649"); type("Day of the month", "32"); press("SAVE")
        assertEquals(emptyList<Bill>(), kept.bills)
        type("Day of the month", "31"); press("SAVE")
        assertEquals(listOf(31), kept.bills.map { it.day })
    }

    @Test
    fun aComingDateOffersABillForThatDate() {
        val day = today.plusDays(1)
        open()
        pick(day)
        press("+ ADD EMI OR AUTOPAY")
        shown("NEW AUTOPAY · EVERY ${ordinal(day.dayOfMonth)}")
    }

    @Test
    fun aBillIsStoppedAndPutBack() {
        open(Money(bills = listOf(Bill("n", "Netflix", 649, false, today.plusDays(2).dayOfMonth, from = "$today"))))
        press("BILLS"); press("Netflix"); press("DELETE")
        gone("Netflix")
        assertEquals(0, Rules.listed(kept.bills, emi = false).size)
        press("UNDO")
        assertEquals(1, Rules.listed(kept.bills, emi = false).size)
    }

    // ---- stickers ----
    private fun online() {
        BillPicture.text = { """{"results":[{"trackName":"Tonewave","userRatingCount":50000,"artworkUrl512":"https://pics/tonewave.jpg"}]}""" }
        BillPicture.image = { Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.RED) } }
    }

    private fun find(name: String) {
        type("Name", name)
        ui.waitUntil(10_000) { ui.onAllNodes(hasText("FOUND FOR YOU")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun aKnownNameGetsItsLogo() {
        open(); online()
        press("BILLS"); press("+ ADD EMI OR AUTOPAY")
        find("Tonewave")
        type("Amount", "119"); type("Day of the month", "5"); press("SAVE")
        assertTrue(BillPicture.isLogo(kept.bills.single().picture!!))
        assertTrue(BillPicture.read(app, kept.bills.single().picture!!) != null)
    }

    @Test
    fun aNameOfTwoLettersIsLookedUpToo() {
        open(); online()
        BillPicture.text = { """{"results":[{"trackName":"Vi: Recharges & Payments","userRatingCount":1078968,"artworkUrl512":"https://pics/vi.jpg"}]}""" }
        press("BILLS"); press("+ ADD EMI OR AUTOPAY")
        find("Vi")
    }

    @Test
    fun aLogoIsOnlyAnOfferForAnEmiAndCanBeRefused() {
        open(); online()
        press("BILLS"); press("+ ADD EMI OR AUTOPAY"); press("EMI")
        find("Tonewave")
        type("Amount", "119"); type("Day of the month", "5"); type("Months in all", "6"); press("SAVE")
        assertNull("not taken by itself", kept.bills.single().picture)
        press("Tonewave"); find("Tonewave ")
        ui.onNodeWithText("FOUND FOR YOU").performScrollTo().performClick()
        press("SAVE")
        assertTrue(BillPicture.isLogo(kept.bills.single().picture!!))
        press("Tonewave")
        ui.onNodeWithText("FOUND FOR YOU").performScrollTo().performClick()
        press("SAVE")
        assertNull("taken off again", kept.bills.single().picture)
    }

    /** the bill's sticker, once it has one */
    private fun sticker(): String? {
        repeat(150) { kept.bills.single().picture?.let { return it }; Thread.sleep(20); shadowOf(Looper.getMainLooper()).idle() }
        return kept.bills.single().picture
    }

    @Test
    fun aLogoFoundAfterSavingStillGoesOn() {
        val slow = CompletableDeferred<Unit>()
        open(); online()
        val answer = BillPicture.text; BillPicture.text = { slow.await(); answer(it) }
        press("BILLS"); press("+ ADD EMI OR AUTOPAY")
        type("Name", "Tonewave"); type("Amount", "119"); type("Day of the month", "5")
        shown("LOOKING…")
        press("SAVE")
        assertNull("saving doesn't wait", kept.bills.single().picture)
        slow.complete(Unit)
        assertTrue("it follows by itself", sticker()?.let(BillPicture::isLogo) == true)
    }

    // ---- owed ----
    @Test
    fun moneyLentIsAddedAndClearedWithOneTap() {
        open()
        press("OWED"); press("+ ADD")
        type("Name", "Aman"); type("Amount", "450"); type("Note", "Movie tickets")
        press("SAVE")
        val o = kept.owed.single()
        assertEquals(listOf("Aman", "Movie tickets", 450, true, "$today"), listOf(o.name, o.what, o.amount, o.toMe, o.day))
        shown("1 PERSON")
        press("GOT IT")
        assertEquals(emptyList<Owed>(), kept.owed)
        assertEquals("what you spent stays as it is", emptyList<Spend>(), kept.spends)
        press("UNDO")
        assertEquals(listOf("Aman"), kept.owed.map { it.name })
    }

    @Test
    fun moneyYouOweIsOnTheOtherSide() {
        open()
        press("OWED"); press("+ ADD"); press("I OWE THEM")
        type("Name", "Sameer"); type("Amount", "600"); press("SAVE")
        assertFalse(kept.owed.single().toMe)
        press("PAID")
        assertEquals(emptyList<Owed>(), kept.owed)
    }

    // ---- one sheet after the other ----
    /** opens what [text] says at once, even while the last sheet is still sliding away */
    private fun pressNow(text: String) { ui.onNode(hasText(text) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick); ui.mainClock.advanceTimeBy(48) }

    @Test
    fun aSheetNeverKeepsWhatTheLastOneHeld() {
        open(Money(bills = listOf(Bill("n", "Netflix", 649, false, 25, from = "$today"), Bill("s", "Spotify", 119, false, 5, from = "$today"))))
        press("BILLS"); press("Netflix"); type("Name", "Changed my mind")
        ui.mainClock.autoAdvance = false
        screen!!.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        ui.mainClock.advanceTimeBy(48)
        pressNow("Spotify")
        ui.mainClock.autoAdvance = true
        type("Amount", "139"); press("SAVE")
        assertEquals(setOf("Netflix" to 649, "Spotify" to 139), kept.bills.map { it.name to it.amount }.toSet())
    }

    @Test
    fun twoNewBillsInARowAreTwoBills() {
        open()
        press("BILLS"); press("+ ADD EMI OR AUTOPAY")
        type("Name", "Rent"); type("Amount", "4000"); type("Day of the month", "1")
        ui.mainClock.autoAdvance = false
        pressNow("SAVE")
        pressNow("+ ADD EMI OR AUTOPAY")
        ui.mainClock.autoAdvance = true
        type("Name", "Wifi"); type("Amount", "300"); type("Day of the month", "2"); press("SAVE")
        assertEquals(setOf("Rent" to 4000, "Wifi" to 300), kept.bills.map { it.name to it.amount }.toSet())
    }

    @Test
    fun theKeypadOpensWithItsOwnKeys() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true) // a finger, as on the phone
        open(pad = true)
        ui.onNode(hasContentDescription("Note")).assertIsNotFocused()
        key("7"); key("ADD")
        assertEquals(listOf(7), kept.spends.map { it.amount })
    }

    // ---- moving about ----
    @Test
    fun aMonthAheadSaysWhatWillBeDue() {
        open(Money(listOf(Spend("a", "$today", 1, 50)), listOf(Bill("n", "Netflix", 649, false, 15, from = "${YearMonth.from(today).plusMonths(1).atDay(1)}"))))
        shown("THIS MONTH")
        ui.onNode(hasContentDescription("Next month")).performClick()
        shown("₹649")
        ui.onNode(hasContentDescription("Month before")).performClick()
        shown("THIS MONTH")
    }

    @Test
    fun amountsStandAtTheRightEdge() {
        open(Money(listOf(Spend("a", "$today", 1, 160, "Notebook", Kind.STUDY), Spend("b", "$today", 2, 30, "A very long note about what this was for and why it was so expensive", Kind.FOOD))))
        val edges = listOf("₹160", "₹30").map { ui.onNode(hasText(it), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.right }
        assertEquals(edges[0], edges[1], 1f)
        assertEquals("in line with the key below", ui.onNodeWithText("+ ADD SPEND").fetchSemanticsNode().boundsInRoot.right, edges[0], 2f)
    }

    @Test
    fun theWidgetsAddsAreThereWhenYouComeBack() {
        open()
        SpendStore.update(app) { Rules.tap(it, 20, System.currentTimeMillis(), today) }
        screen!!.moveToState(androidx.lifecycle.Lifecycle.State.STARTED); screen!!.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        shadowOf(Looper.getMainLooper()).idle()
        ui.mainClock.advanceTimeByFrame() // the new line comes with the next picture
        shown("Add a note")
    }

    @Test
    fun anUnfinishedBillSurvivesAndroidClosingTheScreen() {
        open()
        press("BILLS"); press("+ ADD EMI OR AUTOPAY")
        type("Name", "Netflix"); type("Amount", "649")
        screen!!.recreate()
        shown("Netflix")
        type("Day of the month", "9"); press("SAVE")
        assertEquals(listOf("Netflix" to 649), kept.bills.map { it.name to it.amount })
    }
}
