package com.stickerbook.app.work

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import com.stickerbook.app.R
import com.stickerbook.app.Settled
import com.stickerbook.app.music.MusicStore
import com.stickerbook.app.screenRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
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
import java.time.LocalDateTime
import java.time.ZoneId

/** Builds the real Work widget as the home screen would, presses it, and draws the Work app. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class WorkPreviewTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val d get() = ctx.resources.displayMetrics.density
    private val r = WorkRules()
    private val min = WorkRules.MIN
    @get:Rule(order = 0) val settled = Settled()
    @get:Rule(order = 1) val ui = screenRule()

    /** a Wednesday afternoon, whenever the test runs */
    @Before fun clock() { val t = LocalDateTime.of(2026, 12, 23, 17, 30, 45).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); wall = { t } }
    @After fun realClock() { wall = System::currentTimeMillis }

    private fun save(b: Bitmap, name: String) { File("build/previews").mkdirs(); File("build/previews/$name.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) } }
    private fun view(on: Boolean, main: Long = 80 * min + 45_000) = WorkView(on, if (on) main else 200 * min, if (on) 280 * min else 1025 * min, listOf(410, 415, if (on) 280 else 200, 0, 0, 0, 0).map { it * min }, 2, 420, if (on) "4:10" else "5:30")

    private fun show(w: Float, h: Float, v: WorkView, dark: Boolean, live: Boolean = true): View {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val root = FrameLayout(a)
        val x = Meter.views(ctx, w, h, v, dark, live).apply(a, root)
        root.addView(x, FrameLayout.LayoutParams((w * d).toInt(), (h * d).toInt())); a.setContentView(root); shadowOf(Looper.getMainLooper()).idle()
        return x
    }
    private fun shot(v: View) = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }

    @Test
    fun widget() {
        for (dark in listOf(false, true)) {
            val rows = listOf(
                listOf(shot(show(356f, 178f, view(true), dark))), listOf(shot(show(356f, 178f, view(false), dark))),
                listOf(shot(show(170f, 178f, view(true), dark)), shot(show(170f, 178f, view(false), dark))),
                listOf(shot(show(264f, 178f, view(true, 755 * min), dark)), shot(show(110f, 115f, view(true), dark))),
                listOf(shot(show(356f, 84f, view(true), dark))), listOf(shot(show(170f, 84f, view(false), dark)), shot(show(170f, 84f, view(true), dark))),
                listOf(shot(show(356f, 270f, WorkView(false, 0, 0, List(7) { 0L }, 2, 420, null), dark))), listOf(shot(show(356f, 178f, view(true), dark, live = false))),
            )
            val g = 20; val out = Bitmap.createBitmap(rows.maxOf { x -> x.sumOf { it.width + g } } + g, rows.sumOf { x -> x.maxOf { it.height } + g } + g, Bitmap.Config.ARGB_8888)
            val c = Canvas(out); c.drawColor(0xFF4A2F1A.toInt()); var y = g
            rows.forEach { x -> var l = g; x.forEach { c.drawBitmap(it, l.toFloat(), y.toFloat(), null); l += it.width + g }; y += x.maxOf { it.height } + g }
            save(out, "work-widget-${if (dark) "dark" else "light"}")
        }
    }

    @Test
    fun theKeyStartsAndStops() {
        fun key(v: View) = v.findViewById<View>(R.id.work_key)
        key(show(356f, 178f, view(false), false)).performClick()
        assertEquals(WorkTap.START, shadowOf(RuntimeEnvironment.getApplication()).broadcastIntents.last { it.component?.className == WorkTap::class.java.name }.action)
        key(show(356f, 178f, view(true), false)).performClick()
        assertEquals(WorkTap.STOP, shadowOf(RuntimeEnvironment.getApplication()).broadcastIntents.last { it.component?.className == WorkTap::class.java.name }.action)
        val v = show(356f, 178f, view(true), false); val k = key(v)
        // the tap area lies over the drawn key and is easy to hit
        val at = IntArray(2).also { k.getLocationInWindow(it) }; val root = IntArray(2).also { v.getLocationInWindow(it) }; val g = WorkArt.geo(356f, 178f).key
        assertEquals((g.left - 6) * d, (at[0] - root[0]).toFloat(), 2f); assertEquals((g.bottom + 6) * d, (at[1] - root[1] + k.height).toFloat(), 2f)
        v.performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertEquals("com.stickerbook.app.OpenScreen", shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity.component?.className)
    }

    /** START and STOP go to the file, the alarm for the question comes and goes. */
    @Test
    fun startsStopsAndAsks() = runBlocking {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        Meter.set(ctx, true)
        assertNotNull(WorkStore.load(ctx).running)
        WorkStore.update(ctx) { w -> w.copy(sittings = w.sittings.map { it.copy(start = wall() - 181 * min) }) }
        Meter.look(ctx)
        assertEquals("Still working?", shadowOf(nm).allNotifications.single().extras.getString("android.title"))
        assertEquals("one card, no second one", 1, shadowOf(nm).allNotifications.size)
        WorkLive.hide(ctx, android.content.Intent().putExtra("sitting", WorkStore.load(ctx).running!!.id)); nm.cancelAll(); Meter.look(ctx)
        assertEquals("asks only once", 0, shadowOf(nm).allNotifications.size)
        Meter.set(ctx, false)
        assertNull(WorkStore.load(ctx).running); assertEquals(181 * min / min, r.length(WorkStore.load(ctx).sittings.single(), 0) / min)
    }

    /** The running meter in the phone's pill and on its lock screen. */
    @Test
    fun liveNotification() = runBlocking {
        val nm = shadowOf(ctx.getSystemService(NotificationManager::class.java)); fun all() = nm.allNotifications
        fun drain() { Thread.sleep(300); shadowOf(Looper.getMainLooper()).idle() }
        Meter.set(ctx, true); val n = all().single(); val id = WorkStore.load(ctx).running!!.id
        // what Android asks of a live one
        assertTrue(n.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0); assertTrue(n.extras.getBoolean("android.requestPromotedOngoing")); assertEquals("Working", n.extras.getString("android.title"))
        assertNull(n.contentView); assertNull(n.bigContentView); assertFalse(n.extras.getBoolean("android.colorized"))
        assertTrue(n.extras.getBoolean("android.showChronometer")); assertEquals(WorkStore.load(ctx).running!!.start, n.`when`); assertEquals("Stop", n.actions.single().title)
        // swiped away it stays away, but the question after three hours still comes
        shadowOf(n.deleteIntent).savedIntent.let { assertEquals(WorkTap.HIDE, it.action); assertEquals(id, it.getStringExtra("sitting")); WorkTap().onReceive(ctx, it) }; drain()
        ctx.getSystemService(NotificationManager::class.java).cancelAll(); Meter.changed(ctx); assertEquals(0, all().size)
        WorkStore.update(ctx) { w -> w.copy(sittings = w.sittings.map { it.copy(start = wall() - 181 * min) }) }; Meter.look(ctx); assertEquals("Still working?", all().single().extras.getString("android.title"))
        // STOP takes it away, the next start brings it back
        Meter.set(ctx, false); assertEquals(0, all().size); Meter.set(ctx, true); assertEquals("Working", all().single().extras.getString("android.title")); Meter.set(ctx, false); Unit
    }

    /** The card as plain Android draws it (the owner's phone has its own frame around it), and our clock in it, large. */
    @Test
    fun liveCard() {
        android.os.SystemClock.setCurrentTimeMillis(wall()) // the phone counts from its own clock
        val now = wall(); val w = Work(listOf(Sitting("a", now - 435 * min, now - 235 * min), Sitting("b", now - 80 * min - 45_000, null)))
        val a = Robolectric.buildActivity(Activity::class.java).setup().get()
        val cards = listOf(w to true, w to false).map { (x, m) -> val v = android.app.Notification.Builder.recoverBuilder(ctx, WorkLive.card(ctx, x, now, m)).createBigContentView().apply(a, FrameLayout(a)); v.measure(View.MeasureSpec.makeMeasureSpec((380 * d).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED); v.layout(0, 0, v.measuredWidth, v.measuredHeight); shot(v) }
        val big = listOf(WorkArt.badge(ctx, "1:20", 280 * min, 420), WorkArt.badge(ctx, "0:07", 7 * min, 420), WorkArt.badge(ctx, "12:35", 755 * min, 420), WorkArt.badge(ctx, null, 280 * min, 420))
        val out = Bitmap.createBitmap(820, cards.sumOf { it.height + 20 } + 240, Bitmap.Config.ARGB_8888); val c = Canvas(out); c.drawColor(0xFFE9E7E1.toInt()); var y = 20f
        cards.forEach { c.drawBitmap(it, 20f, y, null); y += it.height + 20 }; big.forEachIndexed { i, b -> c.drawBitmap(b, 20f + i * 200, y, null) }
        save(out, "work-live")
    }

    /** Without the Music widget's access the app may be asleep: then Android's own clock runs, never a frozen time. */
    @Test
    fun neverAFrozenTime() {
        val v = show(356f, 178f, view(true), false, live = false); val t = v.findViewById<android.widget.Chronometer>(R.id.work_clock)
        assertEquals(View.VISIBLE, t.visibility); assertEquals("1:20:45", t.text.toString()); assertEquals(View.GONE, v.findViewById<View>(R.id.work_signs).visibility)
        assertFalse(Meter.live(ctx))
        shadowOf(ctx.getSystemService(NotificationManager::class.java)).setNotificationListenerAccessGranted(MusicStore.component(ctx), true)
        assertTrue(Meter.live(ctx))
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
    fun picturesFitTheLimit() {
        val m = ctx.resources.displayMetrics; val limit = 1.5f * m.widthPixels * m.heightPixels
        for ((w, h) in listOf(110f to 115f, 356f to 178f, 356f to 380f, 356f to 600f)) {
            val a = WorkArt.base(ctx, w, h, view(true), false); val b = WorkArt.digits(ctx, w, h, "1:20:45", true)
            assertTrue("$w x $h", a.width * a.height + b.width * b.height < limit)
        }
    }

    // ---- the app ----
    private fun month(): Work {
        val now = wall(); val today = r.dayOf(now); val out = ArrayList<Sitting>()
        val long = listOf(415, 410, 150, 280, 430, 365, 440, 395, 0, 0, 425, 310, 460, 390, 430, 0, 120, 350, 445, 0, 425, 380)
        long.forEachIndexed { i, m -> if (m > 0) { val day = today.minusDays(i + 1L); val a = r.at(day, 9 * 60 + 30 + i % 3 * 15); out += Sitting("a$i", a, a + m * min / 3); out += Sitting("b$i", a + m * min / 3 + 40 * min, a + m * min + 40 * min) } }
        // three sittings that end now, whatever the time of day the test runs
        out += Sitting("t1", now - 435 * min - 45_000, now - 355 * min - 45_000); out += Sitting("t2", now - 225 * min - 45_000, now - 105 * min - 45_000); out += Sitting("t3", now - 80 * min - 45_000, null)
        return Work(out.sortedBy { it.start })
    }

    private fun app(dark: Boolean, w: Work, use: (shot: (String) -> Unit) -> Unit) {
        ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putString("theme", if (dark) "dark" else "light").commit()
        WorkStore.update(ctx) { w }
        ActivityScenario.launch(WorkActivity::class.java).use { s ->
            use { name -> ui.waitForIdle(); s.onActivity { a -> val v = a.window.decorView; save(shot(v), "work-app-$name-${if (dark) "dark" else "light"}") } }
        }
    }

    private fun screens(dark: Boolean) {
        app(dark, month()) { shot ->
            shot("1-today")
            ui.onAllNodesWithText("1h 20m").onFirst().performClick(); shot("4-fix")
            ui.onAllNodesWithText("+5")[0].performClick(); ui.onNodeWithText("SAVE").performClick(); ui.waitForIdle()
            assertEquals("five minutes shorter", 75L, WorkStore.load(ctx).sittings.first { it.id == "t1" }.let { r.length(it, 0) / min })
            ui.onNodeWithText("WEEK").performClick(); shot("2-week")
            ui.onNodeWithText("MONTH").performClick(); shot("3-month")
            ui.onNodeWithText("TODAY").performClick(); ui.waitForIdle()
            ui.onNode(hasTestTag("page0")).performScrollToNode(hasContentDescription("Longer goal")); ui.onNode(hasContentDescription("Longer goal")).performClick(); shot("5-goal")
            assertEquals(450, WorkStore.load(ctx).goal)
            ui.onNodeWithText("STOP").performClick(); ui.waitForIdle()
            assertNull(WorkStore.load(ctx).running); ui.onNode(hasText("START")).assertExists()
        }
        app(dark, Work()) { shot -> shot("6-empty"); ui.onNodeWithText("WEEK").performClick(); shot("7-empty-week") }
    }

    @Test fun appLight() = screens(false)
    @Test fun appDark() = screens(true)

    @Test
    fun deletedByMistake() = app(false, month()) { _ ->
        ui.onAllNodesWithText("1h 20m").onFirst().performClick(); ui.onNodeWithText("DELETE").performClick(); ui.waitForIdle()
        assertTrue(WorkStore.load(ctx).sittings.none { it.id == "t1" })
        ui.onNodeWithText("UNDO").performClick(); ui.waitForIdle()
        assertTrue(WorkStore.load(ctx).sittings.any { it.id == "t1" })
    }
}
