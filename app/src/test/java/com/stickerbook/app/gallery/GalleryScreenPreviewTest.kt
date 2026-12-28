package com.stickerbook.app.gallery

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.stickerbook.app.Settled
import com.stickerbook.app.screenRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast
import java.io.File

/** The widget collection: every widget on one screen, added from there or from its own sheet. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class GalleryScreenPreviewTest {
    @get:Rule(order = 0) val settled = Settled()
    @get:Rule(order = 1) val ui = screenRule()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    private fun open(theme: String, use: (ActivityScenario<GalleryActivity>, (String) -> Unit) -> Unit) {
        ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putString("theme", theme).commit()
        ActivityScenario.launch(GalleryActivity::class.java).use { s ->
            ui.waitForIdle()
            use(s) { n ->
                ui.waitForIdle(); ui.mainClock.advanceTimeBy(600); ui.waitForIdle()
                s.onActivity { a ->
                    val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
                    File("build/previews").mkdirs(); File("build/previews/widgets-$n.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                }
            }
        }
    }

    /** As Android has it when these widgets are on the home screen. */
    private fun onHome(vararg names: String) {
        val m = AppWidgetManager.getInstance(ctx); shadowOf(m).setAllowedToBindAppWidgets(true)
        names.forEachIndexed { i, n -> assertTrue(m.bindAppWidgetIdIfAllowed(300 + i, ComponentName(ctx, COLLECTION.first { it.name == n }.widget))) }
    }

    @Test
    fun allOfThemWithoutScrolling() {
        onHome("Steps", "Work", "Tickets", "TV", "Vinyl", "Film roll")
        open("light") { _, shoot ->
            ui.onNodeWithText("${COLLECTION.size} WIDGETS · 6 ON YOUR HOME SCREEN").assertIsDisplayed()
            val screen = ui.onRoot().getUnclippedBoundsInRoot()
            for (p in COLLECTION) { ui.onNodeWithText(p.name).assertIsDisplayed(); assertTrue(p.name, ui.onNodeWithText(p.name).getUnclippedBoundsInRoot().bottom < screen.bottom) }
            ui.onAllNodesWithText("ON HOME").assertCountEquals(6)
            ui.onAllNodesWithContentDescription("Add Steps").assertCountEquals(0)
            shoot("light")
        }
    }

    @Test
    fun plusAddsAtOnce() = open("light") { _, _ ->
        ui.onNodeWithContentDescription("Add Work").performClick(); ui.waitForIdle()
        assertTrue(ShadowToast.getTextOfLatestToast(), ShadowToast.getTextOfLatestToast().endsWith("Work")) // this phone can't pin, so it says how to
        ui.onAllNodesWithText("TAP TO START, TAP TO STOP").assertCountEquals(0) // and no sheet got in the way
    }

    @Test
    fun tappingAWidgetOpensItsSheet() {
        onHome("Film roll")
        open("dark") { s, shoot ->
            ui.onNodeWithContentDescription("Film roll").performClick()
            ui.onNodeWithText("ONE PHOTO A DAY, ON A FILM").assertIsDisplayed(); shoot("sheet-dark")
            ui.onNodeWithText("+ ADD ANOTHER").performClick(); ui.waitForIdle()
            assertTrue(ShadowToast.getTextOfLatestToast().endsWith("Film roll"))
            // Back closes the sheet, not the screen
            s.onActivity { it.onBackPressedDispatcher.onBackPressed() }; ui.waitForIdle(); ui.mainClock.advanceTimeBy(600); ui.waitForIdle()
            ui.onAllNodesWithText("+ ADD ANOTHER").assertCountEquals(0)
            ui.onNodeWithText("Widgets").assertIsDisplayed()
            ui.onNodeWithContentDescription("Vinyl").performClick(); ui.onNodeWithText("+ ADD TO HOME SCREEN").assertIsDisplayed(); shoot("sheet-vinyl")
        }
    }

    @Test
    fun inTheApprovedOrder() = assertEquals(listOf("Tasks", "Spend", "Steps", "Work", "Sticker", "Tickets", "Film roll", "TV", "Music", "Vinyl", "Typewriter"), COLLECTION.map { it.name })
}
