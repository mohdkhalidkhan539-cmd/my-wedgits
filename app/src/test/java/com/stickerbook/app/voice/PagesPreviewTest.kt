package com.stickerbook.app.voice

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.Settled
import com.stickerbook.app.closeScreen
import com.stickerbook.app.screenRule
import com.stickerbook.app.todo.TodoStore
import com.stickerbook.app.work.wall
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

/** The typewriter in its sizes, and its three screens. What is said on these pages is made up. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h880dp-xhdpi")
class PagesPreviewTest {
    private val ui = screenRule()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(Settled()).around(ui)
    private val app get() = RuntimeEnvironment.getApplication()
    private val ctx: Context get() = app
    private val d get() = ctx.resources.displayMetrics.density
    private val t0 = LocalDateTime.of(2026, 12, 28, 9, 20)
    private fun ms(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val said = "Okay so the wedding is on Saturday. I still have to iron the kurta and buy a gift, maybe the blue lamp. Also call the bank tomorrow morning about the card. And Sara said the cab costs 900, so book it on Thursday."
    private val pages = listOf(
        Page(ms(t0.minusMinutes(6)), 68_000, said, "Getting ready for the wedding", "The wedding is on Saturday. Sara found a cab for 900 rupees.", listOf(Todo("Iron the kurta", words = "iron the kurta"), Todo("Buy a gift, the blue lamp", words = "buy a gift, maybe the blue lamp", on = false), Todo("Call the bank", "2026-12-29", "09:00", "call the bank tomorrow morning"), Todo("Book the cab", "2026-12-31", words = "book it on Thursday")), 2),
        Page(ms(t0.minusDays(2).withHour(18)), 151_000, "The knee is fine", "What the doctor said about the knee", "", listOf(Todo("Walk")), 2), Page(ms(t0.minusDays(3)), 19_000, "Small red clock for the kitchen", "A small red clock for the kitchen", "", emptyList(), 2),
        Page(ms(t0.minusDays(4)), 41_000, "कल सुबह बैंक जाना है कार्ड के बारे में", stage = 1), Page(ms(t0.minusDays(9)), 54_000, "Films", "Films to watch with Sara", "Two of them are old.", emptyList(), 2, torn = 0),
    )

    @Before fun before() { wall = { ms(t0) }; Desk.helpers = object : Helpers by PhoneHelpers { override suspend fun sum(words: String, p: Page) = Result("", "none", 0); override suspend fun again(c: Context, f: File) = Result("", "none", 0) }; PageStore.update(ctx) { pages }; Desk.read(ctx) }
    @After fun after() { wall = { System.currentTimeMillis() }; Desk.helpers = PhoneHelpers }

    private fun save(b: Bitmap, n: String) { File("build/previews").mkdirs(); File("build/previews/$n.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) } }
    private fun view(w: Float, h: Float, r: RemoteViews): View { val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val root = FrameLayout(a); val x = r.apply(a, root); root.addView(x, FrameLayout.LayoutParams((w * d).toInt(), (h * d).toInt())); a.setContentView(root); shadowOf(Looper.getMainLooper()).idle(); return x }
    private fun shot(v: View) = Bitmap.createBitmap(v.width * 2, v.height * 2, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it).apply { scale(2f, 2f) }) }

    @Test
    fun theWidget() {
        val ready = TypeArt.Look(false, false, "TODAY 9:14", "Getting ready for the wedding", "The wedding is on Saturday. Sara found a cab for 900 rupees."); val live = TypeArt.Look(true, false, "", said.substringBefore(" tomorrow"))
        for (dark in listOf(false, true)) {
            val all = listOf(356f to 178f, 264f to 178f, 178f to 178f, 356f to 270f, 356f to 360f, 178f to 270f).flatMap { (w, h) -> listOf(ready to "TAP AND TALK", live to "0:42").map { (l, s) -> shot(view(w, h, Typer.views(ctx, w, h, l, s, dark))) } } + shot(view(356f, 178f, Typer.views(ctx, 356f, 178f, TypeArt.Look(false, false, "", "Tap the keys and talk."), "TAP AND TALK", dark)))
            val rows = all.chunked(4); val out = Bitmap.createBitmap(rows.maxOf { r -> r.sumOf { it.width + 24 } } + 24, rows.sumOf { r -> r.maxOf { it.height } + 24 } + 24, Bitmap.Config.ARGB_8888); val cv = Canvas(out); cv.drawColor(if (dark) 0xFF434C50.toInt() else 0xFF9BA6AA.toInt()); var y = 24f
            for (r in rows) { var x = 24f; for (b in r) { cv.drawBitmap(b, x, y, null); x += b.width + 24 }; y += r.maxOf { it.height } + 24 }
            save(out, "type-widget-${if (dark) "dark" else "light"}")
        }
        val m = ctx.resources.displayMetrics
        for ((w, h) in listOf(400f to 200f, 400f to 400f)) { val b = TypeArt.widget(ctx, w, h, live, true); assertTrue("fits Android's limit", b.width * b.height < 1.5f * m.widthPixels * m.heightPixels) }
    }

    @Test
    fun theWidgetsTaps() {
        shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        fun opened(): String? { shadowOf(Looper.getMainLooper()).idle(); return shadowOf(app).nextStartedActivity?.component?.shortClassName }
        fun press(v: View, x: Float, y: Float) { fun at(v: View, px: Float, py: Float): Boolean { if (v.visibility != View.VISIBLE || px < 0 || py < 0 || px >= v.width || py >= v.height) return false; if (v is android.view.ViewGroup) for (i in v.childCount - 1 downTo 0) { val c = v.getChildAt(i); if (at(c, px - c.left, py - c.top)) return true }; return v.hasOnClickListeners() && v.performClick() }; assertTrue(at(v, x * d, y * d)) }
        for ((w, h) in listOf(356f to 178f, 356f to 270f, 178f to 178f)) { val (l, s) = Typer.look(ctx); val v = view(w, h, Typer.views(ctx, w, h, l, s, false)); press(v, w / 2, 50f); assertEquals(".OpenScreen", opened()); press(v, w / 2, h - 26f); assertEquals("no screen opens", null, opened()); assertEquals(TypeService::class.java.name, shadowOf(app).nextStartedService.component?.className)
            val on = view(w, h, Typer.views(ctx, w, h, l.copy(live = true), "0:42", false)); press(on, w / 2, h - 26f); assertEquals("nor to stop", null, opened()); assertEquals(TypeStop::class.java.name, shadowOf(app).broadcastIntents.last().component?.className) }
        assertEquals("TODAY 9:14", Typer.look(ctx).first.head)
    }

    private fun screen(dark: Boolean, extra: String? = null, use: (PagesActivity) -> Unit) {
        ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putString("theme", if (dark) "dark" else "light").commit()
        val a = Robolectric.buildActivity(PagesActivity::class.java, android.content.Intent().apply { extra?.let { putExtra(it, true) } }).setup()
        try { ui.waitUntil(5000) { shadowOf(Looper.getMainLooper()).idle(); Desk.pages.value?.size == pages.size }; ui.waitForIdle(); use(a.get()) } finally { a.closeScreen() }
    }
    private fun snap(a: Activity, n: String) { ui.waitForIdle(); val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); save(b, n) }

    @Test
    fun allPagesAndOne() {
        for (dark in listOf(true, false)) screen(dark) { a ->
            val n = if (dark) "dark" else "light"; ui.onNodeWithText("5 PAGES · 1 THIS WEEK").assertIsDisplayed(); snap(a, "pages-all-$n")
            ui.onNodeWithText("Getting ready for the wedding").performClick(); ui.waitForIdle(); ui.onNodeWithText("TEAR OFF · 3 TO TASKS").assertIsDisplayed(); ui.onNodeWithText("TOMORROW 9 AM").assertIsDisplayed(); snap(a, "pages-one-$n")
        }
    }

    @Test
    fun findTearAndThrowAway() = screen(true) { a ->
        ui.onNodeWithContentDescription("Find a page").performClick(); ui.waitForIdle(); ui.onNodeWithContentDescription("Find a page").performTextInput("bank"); ui.waitForIdle()
        ui.onNodeWithText("2 FOUND").assertIsDisplayed(); snap(a, "pages-find")
        ui.onNodeWithText("Getting ready for the wedding").performClick(); ui.waitForIdle()
        ui.onNodeWithText("Iron the kurta").performClick(); ui.waitUntil(3000) { PageStore.load(ctx)[0].todo.count { it.on } == 2 }; ui.waitForIdle()
        ui.waitUntil(5000) { shadowOf(Looper.getMainLooper()).idle(); ui.onAllNodesWithText("TEAR OFF · 2 TO TASKS").fetchSemanticsNodes().size == 1 }; val before = TodoStore.load(ctx).size; ui.onNodeWithText("TEAR OFF · 2 TO TASKS").performClick()
        ui.waitUntil(5000) { shadowOf(Looper.getMainLooper()).idle(); TodoStore.load(ctx).size == before + 2 }; ui.waitForIdle(); assertEquals(2, PageStore.load(ctx)[0].torn); assertEquals("2026-12-29", TodoStore.load(ctx).first { it.title == "Call the bank" }.due)
        ui.onNodeWithText("2 TASKS TORN OFF").assertIsDisplayed(); snap(a, "pages-torn")
        ui.onNodeWithText("THROW THIS PAGE AWAY").performClick(); ui.waitForIdle(); ui.onAllNodesWithText("Getting ready for the wedding").assertCountEquals(0); snap(a, "pages-undo")
        ui.onNodeWithText("UNDO").performClick(); ui.waitForIdle(); ui.onNodeWithText("Getting ready for the wedding").assertIsDisplayed(); assertEquals(5, PageStore.load(ctx).size)
    }

    @Test
    fun aTapOnTheKeys() {
        shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        Desk.helpers = object : Helpers by Desk.helpers { override fun mic(f: File, level: (Float) -> Unit, ended: () -> Unit) = Still(f); override suspend fun live(c: Context, sound: android.os.ParcelFileDescriptor, good: Boolean, so: (String) -> Unit): Result { sound.close(); so("Buy milk"); while (!off) kotlinx.coroutines.delay(10); return Result("Buy milk", "", 1) } }
        val tap = android.content.Intent(ctx, TypeService::class.java).setAction(TypeService.TAP)
        val s = Robolectric.buildService(TypeService::class.java, tap).create(); s.startCommand(0, 1); assertTrue(Desk.live.value != null); assertEquals(null, shadowOf(app).nextStartedActivity)
        val n = shadowOf(s.get()).lastForegroundNotification; assertEquals("Stop", n.actions.single().title.toString()); assertTrue(n.extras.getBoolean(com.stickerbook.app.work.WorkLive.LIVE))
        fun wait(what: String, ok: () -> Boolean) { var k = 0; while (!ok() && k++ < 500) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(10)) }; assertTrue(what, ok()) }
        wait("words") { Desk.live.value?.text == "Buy milk" }
TypeStop().onReceive(ctx, android.content.Intent(TypeService.TAP)); wait("stopped") { Desk.live.value == null }; assertEquals("Buy milk", PageStore.load(ctx).first().said); assertEquals("no screen at any time", null, shadowOf(app).nextStartedActivity); s.destroy()
    }

    inner class Still(val f: File) : Mic { override val works = true; override fun feed(o: java.io.OutputStream?) { o?.close() }; override fun stop() { off = true; f.writeBytes(Wav.head(64_000) + ByteArray(64_000)) } }
    @Volatile private var off = false
    @Test
    fun whileYouSpeak() {
        Desk.helpers = object : Helpers by Desk.helpers { override fun mic(f: File, level: (Float) -> Unit, ended: () -> Unit) = Still(f); override suspend fun live(c: Context, sound: android.os.ParcelFileDescriptor, good: Boolean, so: (String) -> Unit): Result { sound.close(); so(said.substringBefore(" tomorrow")); while (!off) kotlinx.coroutines.delay(10); return Result(said, "", 1) } }
        PageStore.update(ctx) { l -> l.map { it.copy(stage = 2) } }
        Desk.start(ctx); ui.waitUntil(5000) { Desk.live.value?.text?.isNotEmpty() == true }
        val now = ms(t0) + 42_000; wall = { now }
        ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putString("theme", "dark").commit(); ui.mainClock.autoAdvance = false
        val a = Robolectric.buildActivity(PagesActivity::class.java, android.content.Intent().putExtra(OpenScreen.LAST, true)).setup()
        try {
            repeat(12) { shadowOf(Looper.getMainLooper()).idle(); ui.mainClock.advanceTimeBy(100) }
            val v = a.get().window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); save(b, "pages-speaking")
            // each key goes down where it is
            val k = Bitmap.createBitmap(1020, 773, Bitmap.Config.ARGB_8888); val cv = Canvas(k); TypeArt.back(cv, ctx, 0f, 0f, 1020f, 1020); TypeArt.front(cv, ctx, 0f, 0f, 1020f, true, 1020); for (c in "3QSX8PLM") TypeArt.press(cv, ctx, 0f, 0f, 1020f, TypeArt.key(c)!!, 1020); assertEquals("left as it was", 1, cv.saveCount); save(k, "type-keys")
            ui.onNodeWithContentDescription("Stop").performClick(); var n = 0; while (Desk.live.value != null && n++ < 300) { Thread.sleep(10); ui.mainClock.advanceTimeBy(20); shadowOf(Looper.getMainLooper()).idle() }
            assertEquals(null, Desk.live.value); assertEquals(said, PageStore.load(ctx).first().said)
        } finally { ui.mainClock.autoAdvance = true; a.closeScreen() }
    }
}
