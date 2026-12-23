package com.stickerbook.app.links

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.stickerbook.app.Settled
import com.stickerbook.app.gallery.GalleryActivity
import com.stickerbook.app.screenRule
import com.stickerbook.app.ui.PriceField
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Typing a price on a pack's card. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class PriceFieldPreviewTest {
    @get:Rule(order = 0) val settled = Settled()
    @get:Rule(order = 1) val screen = screenRule()

    private var id by mutableStateOf("a")
    private val prices = androidx.compose.runtime.mutableStateMapOf("a" to "₹2,499", "b" to "")

    @Test
    fun typing() {
        ActivityScenario.launch(GalleryActivity::class.java).use { s -> // any screen of ours, with only this field in it
        s.onActivity { it.setContent { Column(Modifier.background(Color.White).padding(20.dp)) { val me = id; PriceField(me, prices.getValue(me), Modifier.width(128.dp)) { prices[me] = Shop.typed(prices.getValue(me), it) } } } }
        screen.waitUntil(5000) { screen.mainClock.advanceTimeBy(50); screen.onAllNodesWithContentDescription("Price").fetchSemanticsNodes().isNotEmpty() }
        val field = screen.onNodeWithContentDescription("Price")
        field.performTextClearance(); field.performTextInput("1,1999")
        // on to the next product before it was saved: it belongs to the first
        id = "b"; screen.waitForIdle()
        assertEquals(mapOf("a" to "₹11,999", "b" to ""), prices.toMap())
        field.performTextInput("49.5"); field.performImeAction(); screen.waitForIdle()
        assertEquals("₹49.50", prices["b"])
        // no price at all is fine too
        field.performTextClearance(); field.performImeAction(); screen.waitForIdle()
        assertEquals("", prices["b"])
        }
    }
}
