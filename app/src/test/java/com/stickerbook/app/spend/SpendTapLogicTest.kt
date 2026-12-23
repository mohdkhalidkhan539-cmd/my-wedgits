package com.stickerbook.app.spend

import android.app.Application
import android.content.Intent
import android.graphics.RectF
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.emptyPreferences
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.compose
import com.stickerbook.app.OpenScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Builds the real widget at the sizes of the owner's home screen, and presses it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
@OptIn(ExperimentalGlanceApi::class)
class SpendTapLogicTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val sizes = listOf(356f to 178f, 264f to 178f, 170f to 178f, 356f to 270f, 170f to 270f, 120f to 120f, 356f to 84f, 264f to 84f, 170f to 84f)

    private fun clickable(v: View): List<View> =
        (if (v.hasOnClickListeners()) listOf(v) else emptyList()) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { clickable(g.getChildAt(it)) } } ?: emptyList())

    /** The card first, then its keys in the order they are drawn, then UNDO if it's there. */
    private fun taps(w: Float, h: Float): List<View> {
        val rv = runBlocking { SpendWidget().compose(app, size = DpSize(w.dp, h.dp), state = emptyPreferences()) }
        return clickable(rv.apply(app, FrameLayout(app)))
    }

    private fun press(v: View) { v.performClick(); shadowOf(Looper.getMainLooper()).idle() }
    /** the key's work is done on another thread */
    private fun amounts(want: List<Int>): List<Int> {
        repeat(100) { val got = SpendStore.load(app).spends.map { it.amount }; if (got == want) return got; Thread.sleep(20); shadowOf(Looper.getMainLooper()).idle() }
        return SpendStore.load(app).spends.map { it.amount }
    }

    @Test
    fun everyKeyIsEasyToHitAtEverySize() {
        for ((w, h) in sizes) {
            val g = SpendArt.geo(w, h)
            val at = "$w x $h"
            assertTrue("$at has keys", g.keys.isNotEmpty())
            assertEquals("$at: the last key is for any other amount", 0, g.keys.last().amount)
            val all = g.keys.map { it.box } + g.undo
            for (b in all) {
                assertTrue("$at: $b is too small", b.width() >= 36f && b.height() >= 30f)
                assertTrue("$at: $b sticks out of ${g.card}", g.card.contains(b))
                assertTrue("$at: $b overlaps", all.none { it !== b && RectF.intersects(it, b) })
            }
        }
        assertEquals(listOf(10, 20, 50, 100, 0), SpendArt.geo(356f, 178f).keys.map { it.amount })
        assertEquals(listOf(20, 0), SpendArt.geo(170f, 178f).keys.map { it.amount })
    }

    @Test
    fun aKeyAddsItsAmountAndUndoTakesItBack() {
        press(taps(356f, 178f)[3])
        assertEquals("+50", listOf(50), amounts(listOf(50)))
        press(taps(356f, 178f)[2])
        assertEquals("and +20 right after", listOf(70), amounts(listOf(70)))
        assertEquals("nothing opens", null, shadowOf(app).nextStartedActivity)
        val t = taps(356f, 178f)
        assertEquals("the card, five keys and UNDO", 7, t.size)
        press(t.last())
        assertEquals("undo takes back the 20", listOf(50), amounts(listOf(50)))
        press(taps(356f, 178f).last())
        assertEquals(emptyList<Int>(), amounts(emptyList()))
        assertEquals("nothing left to undo", 6, taps(356f, 178f).size)
    }

    @Test
    fun theSmallWidgetAddsTwenty() {
        val t = taps(170f, 178f)
        assertEquals("the card and two keys", 3, t.size)
        press(t[1])
        assertEquals(listOf(20), amounts(listOf(20)))
    }

    private fun opened(v: View): Intent { press(v); return shadowOf(app).nextStartedActivity }

    @Test
    fun otherAmountOpensTheTypingScreenAndTheCardOpensTheApp() {
        val t = taps(356f, 178f)
        val pad = opened(t[5]); val card = opened(t[0])
        for (i in listOf(pad, card)) {
            assertEquals(OpenScreen::class.java.name, i.component?.className)
            assertEquals(OpenScreen.SPEND, i.getStringExtra(OpenScreen.SCREEN.name))
        }
        assertTrue(pad.getBooleanExtra(SpendWidget.PAD.name, false))
        assertEquals(false, card.getBooleanExtra(SpendWidget.PAD.name, false))
    }

    @Test
    fun theCardShowsTodayAndTheMonth() {
        val today = LocalDate.parse("2026-12-23")
        val m = Rules.tap(Money(listOf(Spend("a", "2026-12-23", 1, 300), Spend("b", "2026-12-02", 1, 5000), Spend("c", "2026-11-23", 1, 9999))), 40, 1_000_000, today)
        val v = SpendView.of(m, 1_000_100, today)
        assertEquals(listOf(340, 5340, 40), listOf(v.today, v.month, v.undo?.amount))
        assertEquals("a new day starts at zero", listOf(0, 5340, null), SpendView.of(m, 1_000_100, today.plusDays(1)).let { listOf(it.today, it.month, it.undo?.amount) })
    }
}
