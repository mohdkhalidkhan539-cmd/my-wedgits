package com.stickerbook.app.tickets

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import com.stickerbook.app.Settled
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.LibraryData
import com.stickerbook.app.links.LinkArt
import com.stickerbook.app.screenRule
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Tonight plays sideways over Tickets: the screen behind it turns too, and hears about the episode meanwhile. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w424dp-h924dp-xxhdpi")
class PlayingTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    @get:Rule(order = 0) val settled = Settled()
    @get:Rule(order = 1) val ui = screenRule()
    private fun rest(ms: Long = 1200) { ui.waitForIdle(); repeat(4) { Thread.sleep(40); ui.mainClock.advanceTimeBy(ms / 4); ui.waitForIdle() } }

    private fun turning(open: Boolean, tab: Int) {
        runBlocking { Library.update(ctx) { LibraryData(stickers = MadeUp.every, collections = it.collections) }; TicketStore.update(ctx) { MadeUp.kept.copy(films = MadeUp.kept.films.mapValues { (_, e) -> e.copy(looked = 1) }, shows = MadeUp.kept.shows.map { it.copy(looked = System.currentTimeMillis()) }) } }
        MadeUp.names.forEachIndexed { i, n -> LinkArt.saveCover(ctx, n, MadeUp.poster(i)) }
        ActivityScenario.launch(TicketsActivity::class.java).use { s ->
            rest(2400); ui.onNodeWithTag("tab$tab").performClick(); rest()
            if (open) { ui.onNodeWithTag("pile").performTouchInput { click(Offset(300f, 900f)) }; rest() }
            fun turn(q: String) { RuntimeEnvironment.setQualifiers(q); s.onActivity { a -> a.onConfigurationChanged(Configuration(a.resources.configuration)); a.window.decorView.dispatchConfigurationChanged(a.resources.configuration)
                val m = a.resources.displayMetrics; a.window.decorView.apply { measure(android.view.View.MeasureSpec.makeMeasureSpec(m.widthPixels, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(m.heightPixels, android.view.View.MeasureSpec.EXACTLY)); layout(0, 0, m.widthPixels, m.heightPixels); draw(android.graphics.Canvas(android.graphics.Bitmap.createBitmap(m.widthPixels, m.heightPixels, android.graphics.Bitmap.Config.ARGB_8888))) }
                println("TURNED ${m.widthPixels}x${m.heightPixels} view ${a.window.decorView.width}x${a.window.decorView.height}") }; rest() }
            turn("w924dp-h424dp-land-xxhdpi")
            runBlocking { TicketStore.update(ctx) { k -> k.copy(shows = k.shows.map { if (it.id == "imdb:tt8") it.copy(now = Place("2:9", 20 * 60_000L, 24 * 60_000L, System.currentTimeMillis())) else it }) } }; rest()
            runBlocking { TicketStore.update(ctx) { k -> k.copy(shows = k.shows.map { if (it.id == "imdb:tt8") it.copy(now = null, done = it.done + ("2:9" to System.currentTimeMillis()), fresh = setOf("2:9")) else it }) } }; rest(3000)
            turn("w424dp-h924dp-port-xxhdpi"); s.moveToState(Lifecycle.State.RESUMED); rest(3000)
        }
    }

    @Test fun fromTheTicket() = turning(false, 0)
    @Test fun fromASeason() = turning(false, 2)
    @Test fun fromThePulledUpPaper() = turning(true, 2)
    @Test fun fromTheSeenOnes() = turning(true, 3)
}
