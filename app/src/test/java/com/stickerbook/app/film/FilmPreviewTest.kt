package com.stickerbook.app.film

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Looper
import android.provider.MediaStore
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ActivityScenario
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.R
import com.stickerbook.app.Settled
import com.stickerbook.app.screenRule
import com.stickerbook.app.work.wall
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** The real film roll widget and its app, with painted photos. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class FilmPreviewTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    @get:Rule(order = 0) val settled = Settled()
    @get:Rule(order = 1) val ui = screenRule()
    @Before fun midMorning() { wall = { Album.today.atTime(11, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() } }
    @After fun clockBack() { wall = System::currentTimeMillis }

    private fun save(b: Bitmap, name: String) { File("build/previews").mkdirs(); File("build/previews/$name.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
    private fun widget(w: Float, h: Float, dark: Boolean, r: Reel, today: LocalDate = Album.today) = FilmArt.widget(ctx, w, h, FilmRules(r, today), dark, 11f) { s, _ -> Album.of(s) }

    @Test
    fun widgetSizes() {
        for (dark in listOf(false, true)) {
            val rows = listOf(listOf(widget(356f, 178f, dark, Album.reel())), listOf(widget(356f, 178f, dark, Album.reel(true))), listOf(widget(170f, 178f, dark, Album.reel()), widget(170f, 178f, dark, Album.reel(true))),
                listOf(widget(264f, 178f, dark, Album.reel()), widget(110f, 115f, dark, Album.reel(true))), listOf(widget(356f, 270f, dark, Album.reel(true))), listOf(widget(170f, 270f, dark, Album.reel())),
                listOf(widget(356f, 178f, dark, Reel(), LocalDate.of(2027, 1, 1))))
            val g = 20
            val out = Bitmap.createBitmap(rows.maxOf { x -> x.sumOf { it.width + g } } + g, rows.sumOf { x -> x.maxOf { it.height } + g } + g, Bitmap.Config.ARGB_8888)
            val c = Canvas(out); c.drawColor(0xFF4A2F1A.toInt()); var y = g
            rows.forEach { x -> var l = g; x.forEach { c.drawBitmap(it, l.toFloat(), y.toFloat(), null); l += it.width + g }; y += x.maxOf { it.height } + g }
            save(out, "film-widget-${if (dark) "dark" else "light"}")
        }
    }

    @Test
    fun tapsOnTheWidget() {
        fun view(r: Reel): View { val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val root = FrameLayout(a); val d = ctx.resources.displayMetrics.density
            val x = Can.views(ctx, 356f, 178f, FilmRules(r, Album.today), false).apply(a, root); root.addView(x, FrameLayout.LayoutParams((356 * d).toInt(), (178 * d).toInt())); a.setContentView(root); shadowOf(Looper.getMainLooper()).idle(); return x }
        fun opened() = shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        val v = view(Album.reel()); val t = v.findViewById<View>(R.id.film_today); val d = ctx.resources.displayMetrics.density
        assertTrue("lies over today's frame", t.width > 90 * d && t.height > 60 * d); assertEquals("Add today's photo", t.contentDescription)
        t.performClick(); opened().let { assertEquals(OpenScreen.ROLL, it.getStringExtra(OpenScreen.SCREEN.name)); assertTrue("asks at once", it.getBooleanExtra(OpenScreen.SHOOT, false)) }
        v.performClick(); assertFalse(opened().getBooleanExtra(OpenScreen.SHOOT, false))
        view(Album.reel(true)).findViewById<View>(R.id.film_today).performClick(); assertFalse("today has its photo", opened().getBooleanExtra(OpenScreen.SHOOT, false))
    }

    private fun app(dark: Boolean, name: String, use: (ActivityScenario<FilmActivity>, (String) -> Unit) -> Unit) {
        ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putString("theme", if (dark) "dark" else "light").commit()
        ActivityScenario.launch(FilmActivity::class.java).use { s ->
            use(s) { n -> ui.waitForIdle(); repeat(8) { Thread.sleep(60); ui.mainClock.advanceTimeBy(150); ui.waitForIdle() }
                s.onActivity { a -> val v = a.window.decorView; save(Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }, "film-app-$name-$n") } }
        }
    }
    private fun see(text: String) = ui.waitUntil(5000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun find(what: String) = ui.waitUntil(5000) { ui.onAllNodesWithContentDescription(what).fetchSemanticsNodes().isNotEmpty() }
    private fun press(what: String) { find(what); ui.onNode(hasContentDescription(what)).performClick(); ui.waitForIdle() }

    private fun screens(dark: Boolean) { Album.fill(ctx); app(dark, if (dark) "dark" else "light") { _, shoot ->
        see("21 OF 31 · ROLL 6"); see("TODAY"); find("Photo of 22 December"); shoot("1-roll")
        ui.onNodeWithText("MONTH").performClick(); see("21 OF 31 · 1 MISSED"); shoot("2-month")
        press("Photo of 22 December"); see("22 OF 23"); shoot("3-day"); press("Close")
        ui.onNodeWithText("SHELF").performClick(); see("2026"); see("6 ROLLS · 169 PHOTOS"); shoot("4-shelf")
        press("October 2026, 28 photos"); see("October"); see("28 OF 31 · 3 MISSED"); shoot("5-october")
        ui.onNodeWithTag("sheet").performTouchInput { swipeLeft() }; see("30 OF 30"); ui.onNodeWithTag("sheet").performTouchInput { swipeRight() }; see("28 OF 31 · 3 MISSED")
        ui.onNodeWithText("ROLL").performClick(); see("28 OF 31 · ROLL 4"); shoot("6-october-roll")
    } }
    @Test fun appLight() = screens(false)
    @Test fun appDark() = screens(true)

    @Test
    fun pullingTheFilmGoesBackInTime() { Album.fill(ctx); app(false, "pull") { _, shoot ->
        find("Photo of 22 December"); fun at(y: Float) = Offset(ui.onNodeWithTag("roll").fetchSemanticsNode().size.width * .5f, y)
        ui.onNodeWithTag("roll").performTouchInput { swipe(at(height * .5f), at(height * .5f + 420f), 900) }; shoot("a bit"); find("Photo of 21 December")
        ui.onNodeWithTag("roll").performTouchInput { swipe(at(height * .4f), at(height * .8f), 60) }; shoot("a throw")
        press("Back to today"); find("Add today's photo"); see("TODAY")
        press("Play the month"); ui.mainClock.advanceTimeBy(1500); shoot("play"); ui.onNodeWithTag("playing", useUnmergedTree = true).performClick(); ui.waitForIdle()
        press("Play the month"); ui.mainClock.advanceTimeBy(20_000); ui.waitUntil(5000) { ui.onAllNodesWithText("ROLL").fetchSemanticsNodes().isNotEmpty() && ui.onAllNodesWithContentDescription("Close").fetchSemanticsNodes().isEmpty() }
    } }

    /** Large photos looked at in between push the film's own out of the memory; its frames must not go blank. */
    @Test
    fun theFilmKeepsItsPhotos() { Album.fill(ctx); app(false, "keeps") { s, shoot ->
        find("Photo of 22 December"); shoot("before")
        val at = ui.onNode(hasContentDescription("Photo of 22 December")).fetchSemanticsNode().boundsInWindow.center
        fun colour(): Int { var p = 0; s.onActivity { a -> val v = a.window.decorView; p = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }.getPixel(at.x.toInt(), at.y.toInt()) }; return p }
        val was = colour()
        val big = Bitmap.createBitmap(2400, 1800, Bitmap.Config.ARGB_8888)
        for (i in 1..5) { FilmStore.photo(ctx, "big$i.jpg").outputStream().use { big.compress(Bitmap.CompressFormat.JPEG, 50, it) }; FilmStore.picture(ctx, Shot(Album.today, "big$i.jpg", "", 0L), 2400) }
        assertEquals(Integer.toHexString(was), Integer.toHexString(colour()))
    } }

    @Test
    fun aPhotoAndItsLine() { Album.fill(ctx); app(false, "add") { s, shoot ->
        press("Add today's photo"); see("TAKE PHOTO"); shoot("ask")
        ui.onNodeWithText("TAKE PHOTO").performClick(); ui.waitForIdle()
        s.onActivity { a -> val want = shadowOf(a).nextStartedActivityForResult.intent; assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, want.action)
            @Suppress("DEPRECATION") val to = want.getParcelableExtra<Uri>(MediaStore.EXTRA_OUTPUT)!!
            a.contentResolver.openOutputStream(to)!!.use { Album.picture("cat").compress(Bitmap.CompressFormat.JPEG, 90, it) }
            shadowOf(a).receiveResult(want, Activity.RESULT_OK, Intent()) }
        ui.waitUntil(8000) { FilmStore.load(ctx).shots.last().day == Album.today }; see("22 OF 31 · ROLL 6"); shoot("taken")
        press("Photo of 23 December"); see("23 OF 23"); find("Swap today's photo"); ui.onNodeWithTag("line").performTextInput("The cat found the sun"); shoot("line")
        ui.mainClock.advanceTimeBy(900); ui.waitUntil(5000) { FilmStore.load(ctx).shots.last().line == "The cat found the sun" }
        ui.onNodeWithTag("line").performTextReplacement("Gone at once"); press("Close"); ui.waitUntil(5000) { FilmStore.load(ctx).shots.last().line == "Gone at once" }
    } }

    @Test
    fun theFirstDay() = app(false, "first") { _, shoot -> see("0 OF 31 · ROLL 1"); find("Add today's photo"); shoot("roll"); ui.onNodeWithText("MONTH").performClick(); see("0 OF 31"); shoot("month"); ui.onNodeWithText("SHELF").performClick(); see("1 ROLL · 0 PHOTOS") }
}
