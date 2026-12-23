package com.stickerbook.app.tv

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.widget.ViewFlipper
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.R
import com.stickerbook.app.data.Library
import com.stickerbook.app.film.FilmStore
import com.stickerbook.app.film.Reel
import com.stickerbook.app.film.Shot
import com.stickerbook.app.data.Sticker
import com.stickerbook.app.spend.Spend
import com.stickerbook.app.spend.SpendStore
import com.stickerbook.app.todo.Task
import com.stickerbook.app.todo.TodoStore
import com.stickerbook.app.work.WorkRules
import com.stickerbook.app.work.WorkStore
import com.stickerbook.app.work.wall
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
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
import java.time.LocalDateTime
import java.time.ZoneId

/** The real TV widget in every state, and the real things he looks at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class TvPreviewTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val d get() = ctx.resources.displayMetrics.density; private val min = 60_000L
    private fun at(h: Int, m: Int = 0) = LocalDateTime.of(LocalDate.now(), java.time.LocalTime.of(h, m)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    @Before fun clock() { val t = at(12); wall = { t } }
    @After fun real() { wall = System::currentTimeMillis }

    private fun shot(v: View) = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
    private fun widget(w: Float, h: Float, s: Show, dark: Boolean): View {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val root = FrameLayout(a); val x = Tv.views(ctx, w, h, s, dark).apply(a, root)
        root.addView(x, FrameLayout.LayoutParams((w * d).toInt(), (h * d).toInt())); a.setContentView(root); shadowOf(Looper.getMainLooper()).idle(); return x
    }
    private fun sheet(name: String, rows: List<List<Bitmap>>) {
        val g = 20; val out = Bitmap.createBitmap(rows.maxOf { x -> x.sumOf { it.width + g } } + g, rows.sumOf { x -> x.maxOf { it.height } + g } + g, Bitmap.Config.ARGB_8888); val c = Canvas(out); c.drawColor(0xFF4A2F1A.toInt()); var y = g
        rows.forEach { x -> var l = g; x.forEach { c.drawBitmap(it, l.toFloat(), y.toFloat(), null); l += it.width + g }; y += x.maxOf { it.height } + g }
        File("build/previews").mkdirs(); File("build/previews/$name.jpg").outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 88, it) }
    }

    @Test
    fun reactions() {
        val l = Life(at(12), 12, 0, true, tasks = 4, done = 2, film = 24, stickers = 142, steps = 4200, goal = 8000, spent = 340)
        fun s(x: Life, n: News = News(), c: Channel? = null, p: Int = 0) = Mind.show(x, n, c, x.now, p)
        val all = listOf(
            s(l.copy(working = 80 * min)), s(l.copy(working = 80 * min, music = true)), s(l.copy(rest = 12 * min)), s(l.copy(music = true)),
            s(l.copy(steps = 10240), News(goalAt = l.now - 1)), s(l.copy(hour = 18, steps = 1200)), s(l.copy(spent = 2340, costly = true), News(costAt = l.now - 1)), s(l.copy(done = 4), News(tasksAt = l.now - 1)),
            s(l.copy(hour = 18, filmAt = l.now - 1)), s(l.copy(stickerAt = l.now - 1)), s(l, p = 3), s(l.copy(hour = 23)),
            s(l.copy(hour = 22, working = 125 * min)), s(l), s(l.copy(hour = 8)), s(l.copy(hour = 20)),
            s(l.copy(photos = 22, snapped = true, photoAt = l.now - 1)),
        ) + Channel.entries.map { s(l, c = it) }
        // both frames, side by side
        sheet("tv-widget-all", all.chunked(3).map { r -> r.flatMap { o -> widget(356f, 178f, o, o.night).let { v -> val f = v.findViewById<ViewFlipper>(R.id.tv_moves); assertTrue(f.isAutoStart); f.displayedChild = 0; val a = shot(v); f.displayedChild = 1; f.stopFlipping(); shadowOf(Looper.getMainLooper()).idle(); val b = shot(v); assertFalse("he moves: ${o.pose}", a.sameAs(b)); listOf(a, b) } } })
        val w = s(l.copy(working = 80 * min)); val z = s(l.copy(hour = 23)); val m = s(l.copy(music = true)); val t = s(l.copy(done = 4), News(tasksAt = l.now - 1))
        sheet("tv-widget-sizes", listOf(listOf(shot(widget(170f, 178f, w, false)), shot(widget(170f, 178f, z, true)), shot(widget(170f, 178f, t, false))), listOf(shot(widget(264f, 178f, m, false)), shot(widget(110f, 115f, w, false)), shot(widget(170f, 115f, m, true))),
            listOf(shot(widget(356f, 270f, m, false)), shot(widget(356f, 115f, w, false)))))
    }

    @Test
    fun heKnowsWhatHappened() = runBlocking {
        assertEquals(Channel.HOME, Tv.show(ctx).channel)
        WorkStore.update(ctx) { WorkRules().start(it, wall() - 80 * min) }
        assertEquals("WORK 1:20", Tv.show(ctx).osd)
        TodoStore.save(ctx, listOf(Task("1", "a", done = true), Task("2", "b")))
        assertEquals(Channel.WORK, Tv.show(ctx).channel); TodoStore.toggle(ctx, "2"); assertEquals("TASKS 2/2", Tv.show(ctx).osd)
        val t = wall() + 1000; wall = { t }
        Library.update(ctx) { it.copy(stickers = listOf(Sticker("f", "all", 1f, 0f, 1L, kind = "link", ltype = "Movie", title = "Copper Moon", watched = t, cols = listOf("all")))) }
        assertEquals("TICKET 001", Tv.show(ctx).osd)
        val today = LocalDate.now(); val u = t + 1000; wall = { u }
        SpendStore.update(ctx) { m -> m.copy(spends = (1L..6L).map { Spend("$it", "${today.minusDays(it)}", 1L, 300) } + Spend("x", "$today", 2L, 2340)) }
        assertEquals("TODAY RS 2340", Tv.show(ctx).osd)
        val p = u + 1000; wall = { p }
        FilmStore.update(ctx) { Reel(it.shots + Shot(today, "x.jpg", "", p)) }
        assertEquals("FILM 1/${today.lengthOfMonth()}", Tv.show(ctx).osd)
        val v = p + 6 * min; wall = { v }; assertEquals("later: what goes on now", Channel.WORK, Tv.show(ctx).channel)
    }

    /** Each door into a widget's screen, and each key on a widget, tells the TV. */
    @Test
    fun heFollowsTheWidgetUsedLast() = runBlocking {
        fun open(i: android.content.Intent) = Robolectric.buildActivity(OpenScreen::class.java, i).create()
        for ((s, c) in listOf(OpenScreen.STEPS to Channel.STEPS, OpenScreen.TASKS to Channel.TASKS, OpenScreen.SPEND to Channel.SPEND, OpenScreen.WORK to Channel.WORK, OpenScreen.TICKETS to Channel.TICKETS, OpenScreen.ROLL to Channel.FILM, OpenScreen.BOARD to Channel.BOARD)) {
            open(OpenScreen.intent(ctx, s)); assertEquals(c, Tv.show(ctx).channel)
        }
        open(OpenScreen.intent(ctx, OpenScreen.STEPS).addFlags(android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)); assertEquals("recent apps is no widget", Channel.BOARD, Tv.show(ctx).channel)
        open(android.content.Intent(ctx, OpenScreen::class.java)); assertEquals("nor is the collection", Channel.BOARD, Tv.show(ctx).channel)
        Robolectric.buildActivity(com.stickerbook.app.music.OpenMusic::class.java).create(); assertEquals(Channel.MUSIC, Tv.show(ctx).channel)
        suspend fun arrives(c: Channel) { repeat(100) { if (Tv.show(ctx).channel == c) return; Thread.sleep(20) }; assertEquals(c, Tv.show(ctx).channel) }
        ctx.sendBroadcast(android.content.Intent(ctx, com.stickerbook.app.work.WorkTap::class.java).setAction(com.stickerbook.app.work.WorkTap.START)); shadowOf(Looper.getMainLooper()).idle(); arrives(Channel.WORK)
        ctx.sendBroadcast(android.content.Intent(ctx, com.stickerbook.app.tickets.TicketTap::class.java)); shadowOf(Looper.getMainLooper()).idle(); arrives(Channel.TICKETS)
        ctx.sendBroadcast(android.content.Intent(ctx, com.stickerbook.app.music.VinylTap::class.java)); shadowOf(Looper.getMainLooper()).idle(); arrives(Channel.MUSIC)
    }

    @Test
    fun knobAndHim() = runBlocking {
        Tv.turn(ctx); assertEquals(Channel.WORK, Tv.show(ctx).channel); Tv.turn(ctx); assertEquals(Channel.MUSIC, Tv.show(ctx).channel)
        repeat(3) { Tv.poke(ctx) }; assertEquals("3 POKES", Tv.show(ctx).osd)
        val t = wall() + 9000; wall = { t }; assertEquals(Channel.MUSIC, Tv.show(ctx).channel); val u = t + 3 * min; wall = { u }; assertEquals(Channel.HOME, Tv.show(ctx).channel)
        // last: the presses really arrive
        val v = widget(356f, 178f, Tv.show(ctx), false)
        v.findViewById<View>(R.id.tv_knob).performClick(); assertEquals(TvTap.KNOB, shadowOf(RuntimeEnvironment.getApplication()).broadcastIntents.last().action)
        v.findViewById<View>(R.id.tv_screen).performClick(); assertEquals(TvTap.HIM, shadowOf(RuntimeEnvironment.getApplication()).broadcastIntents.last().action)
        assertEquals("no knob on the small one", View.GONE, widget(170f, 178f, Tv.show(ctx), false).findViewById<View>(R.id.tv_knob_place).visibility)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
    fun picturesFitTheLimit() {
        val m = ctx.resources.displayMetrics; val s = Mind.show(Life(at(12), 12), News(), null, 0, 0)
        for ((w, h) in listOf(110f to 115f, 356f to 178f, 356f to 600f)) assertTrue("$w x $h", (TvArt.whole(ctx, w, h, s, false).let { it.width * it.height } + TvArt.other(ctx, w, h, s).let { it.width * it.height }) < 1.5f * m.widthPixels * m.heightPixels)
    }
}
