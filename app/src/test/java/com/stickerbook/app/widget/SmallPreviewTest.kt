package com.stickerbook.app.widget

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import com.stickerbook.app.R
import com.stickerbook.app.Settled
import com.stickerbook.app.film.Album
import com.stickerbook.app.film.Can
import com.stickerbook.app.film.FilmRules
import com.stickerbook.app.film.Reel
import com.stickerbook.app.music.MusicArt
import com.stickerbook.app.music.MusicView
import com.stickerbook.app.music.Track
import com.stickerbook.app.music.Vinyl
import com.stickerbook.app.music.VinylArt
import com.stickerbook.app.music.VinylTap
import com.stickerbook.app.steps.StepStatus
import com.stickerbook.app.steps.StepsArt
import com.stickerbook.app.tickets.MadeUp
import com.stickerbook.app.tickets.Pile
import com.stickerbook.app.todo.Task
import com.stickerbook.app.tv.Channel
import com.stickerbook.app.tv.Pose
import com.stickerbook.app.tv.Show
import com.stickerbook.app.tv.Tv
import com.stickerbook.app.tv.TvTap
import com.stickerbook.app.voice.TypeArt
import com.stickerbook.app.voice.Typer
import com.stickerbook.app.widget.Small.Shape
import com.stickerbook.app.work.Meter
import com.stickerbook.app.work.WorkTap
import com.stickerbook.app.work.WorkView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

/** All eleven widgets, one cell high and one cell wide: when that design is used, what it looks like, and what a tap does. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class SmallPreviewTest {
    @get:Rule val settled = Settled()
    private val app get() = RuntimeEnvironment.getApplication()
    private val ctx: Context get() = app
    private val d get() = ctx.resources.displayMetrics.density
    private fun pic(n: String): Bitmap = javaClass.getResourceAsStream("/picker/$n.webp")!!.use { BitmapFactory.decodeStream(it) }
    private val cover by lazy { pic("cover") }
    private val min = 60_000L

    @Test
    fun whenItIsSmall() {
        for ((w, h) in listOf(170f to 84f, 200f to 115f, 180f to 60f, 160f to 100f)) assertEquals("$w x $h", Shape.WIDE, Small.of(w, h))
        for ((w, h) in listOf(84f to 178f, 100f to 210f, 118f to 230f, 84f to 270f, 60f to 170f)) assertEquals("$w x $h", Shape.TALL, Small.of(w, h))
        for ((w, h) in listOf(170f to 178f, 356f to 178f, 264f to 84f, 356f to 84f, 110f to 115f, 200f to 230f, 170f to 270f, 305f to 115f)) assertNull("$w x $h", Small.of(w, h))
        assertEquals("nothing else for a long low one", Shape.WIDE, Small.of(356f, 84f, strip = true)); assertNull(Small.of(356f, 178f, strip = true))
        assertEquals("a single cell", Shape.WIDE, Small.of(84f, 88f))
    }

    private fun show(w: Float, h: Float, r: RemoteViews): View {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val root = FrameLayout(a); val x = r.apply(a, root)
        root.addView(x, FrameLayout.LayoutParams((w * d).toInt(), (h * d).toInt())); a.setContentView(root); shadowOf(Looper.getMainLooper()).idle()
        return x
    }
    private fun shot(v: View) = Bitmap.createBitmap(v.width * 2, v.height * 2, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it).apply { scale(2f, 2f) }) }
    private fun work(on: Boolean) = WorkView(on, if (on) 80 * min else 200 * min, 280 * min, List(7) { 0L }, 2, 420, if (on) "4:10" else null)
    private fun scene(w: Float, h: Float, dark: Boolean, playing: Boolean, blank: VinylArt.Blank = VinylArt.Blank.NOTE) =
        Vinyl.Scene(w, h, if (dark) VinylArt.Style.DARK else VinylArt.Style.LIGHT, 9f, if (blank == VinylArt.Blank.NOTE) Track("x", "Copper Moon", "The Low Tides", playing, live = true) else null, if (blank == VinylArt.Blank.NOTE) cover else null, blank, playing, .3f)
    private fun typed(live: Boolean) = TypeArt.Look(live, false, "TODAY 9:14", if (live) "Also call the bank" else "Getting ready for the wedding")
    private val dance = Show(Channel.MUSIC, Pose.DANCE, 38, "I love this song", "I love this", "MUSIC", music = true, ticks = 2, films = 3)

    private fun sheet(name: String, dark: Boolean, all: List<Bitmap>) {
        val g = 24; val each = 4; val rows = all.chunked(each); val out = Bitmap.createBitmap(rows.maxOf { r -> r.sumOf { it.width + g } } + g, rows.sumOf { r -> r.maxOf { it.height } + g } + g, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); c.drawColor(if (dark) 0xFF434C50.toInt() else 0xFF9BA6AA.toInt()); var y = g
        rows.forEach { r -> var x = g; r.forEach { c.drawBitmap(it, x.toFloat(), y.toFloat(), null); x += it.width + g }; y += r.maxOf { it.height } + g }
        File("build/previews").mkdirs(); File("build/previews/small-$name-${if (dark) "dark" else "light"}.jpg").outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }

    private val tasks = listOf(Task("1", "a", priority = true), Task("2", "b"), Task("3", "c"), Task("4", "d", done = true))
    private val sizes = listOf(180f to 88f, 88f to 186f)
    private fun theme(dark: Boolean) = ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putString("theme", if (dark) "dark" else "light").commit()

    @Test
    fun pictures() {
        for (dark in listOf(false, true)) {
            theme(dark); val films = MadeUp.tickets.take(1); val roll = FilmRules(Album.reel(false), Album.today); Album.fill(ctx)
            fun two(f: (Float, Float, Shape) -> Bitmap) = sizes.map { (w, h) -> f(w, h, Small.of(w, h)!!) }
            sheet("all", dark, two { w, h, _ -> onDial(ctx, pic("sticker"), w, h) } + two { w, h, s -> SmallArt.tasks(ctx, w, h, s, tasks, dark, 9f) } +
                two { w, h, _ -> StepsArt.render(ctx, w, h, 5321, 8000, emptyList(), StepStatus.OK, dark, 9f) } + two { w, h, s -> SmallArt.spend(ctx, w, h, s, 340, dark, 9f) } +
                two { w, h, _ -> shot(show(w, h, Meter.views(ctx, w, h, work(true), dark, true))) } + two { w, h, s -> SmallArt.ticket(ctx, w, h, s, films[0], dark, 9f) { t, _ -> MadeUp.poster(t.no) } } +
                two { w, h, _ -> shot(show(w, h, Can.views(ctx, w, h, roll, dark))) } + two { w, h, _ -> shot(show(w, h, Tv.views(ctx, w, h, dance, dark))) } +
                two { w, h, _ -> MusicArt.render(ctx, w, h, MusicView(MusicView.Kind.SONG, "Copper Moon", "x", true, .4f, cover), dark, 9f) } + two { w, h, _ -> shot(show(w, h, Vinyl.views(ctx, 1, scene(w, h, dark, true), Vinyl.Move.NONE))) } +
                two { w, h, _ -> shot(show(w, h, Typer.views(ctx, w, h, typed(false), "", dark))) } + two { w, h, _ -> shot(show(w, h, Typer.views(ctx, w, h, typed(true), "", dark))) })
            // the other states
            val many = (1..12).map { Task("$it", "a", priority = it < 3) }; val wideOne = Bitmap.createBitmap(pic("sticker"), 0, 0, pic("sticker").width, pic("sticker").height / 4)
            sheet("states", dark, two { w, h, _ -> onDial(ctx, wideOne, w, h) } + two { w, h, s -> SmallArt.tasks(ctx, w, h, s, many, dark, 9f) } +
                two { w, h, s -> SmallArt.tasks(ctx, w, h, s, many.map { it.copy(done = true) }, dark, 9f) } + two { w, h, s -> SmallArt.tasks(ctx, w, h, s, many.take(5), dark, 9f) } +
                two { w, h, _ -> StepsArt.render(ctx, w, h, 8200, 8000, emptyList(), StepStatus.OK, dark, 9f) } + two { w, h, _ -> StepsArt.render(ctx, w, h, 0, 8000, emptyList(), StepStatus.NO_PERMISSION, dark, 9f) } +
                two { w, h, s -> SmallArt.spend(ctx, w, h, s, 123456, dark, 9f) } + two { w, h, _ -> shot(show(w, h, Meter.views(ctx, w, h, work(false), dark, true))) } +
                two { w, h, _ -> shot(show(w, h, Meter.views(ctx, w, h, work(true), dark, false))) } + two { w, h, s -> SmallArt.ticket(ctx, w, h, s, MadeUp.tickets[3], dark, 9f) { _, _ -> null } } +
                two { w, h, s -> SmallArt.ticket(ctx, w, h, s, null, dark, 9f) } + two { w, h, _ -> shot(show(w, h, Can.views(ctx, w, h, FilmRules(Reel(), Album.today), dark))) } +
                two { w, h, _ -> MusicArt.render(ctx, w, h, MusicView.EMPTY, dark, 9f) } + two { w, h, _ -> MusicArt.render(ctx, w, h, MusicView(MusicView.Kind.SONG, "a", "x", false), dark, 9f) } +
                two { w, h, _ -> shot(show(w, h, Vinyl.views(ctx, 1, scene(w, h, dark, false), Vinyl.Move.NONE))) } + two { w, h, _ -> shot(show(w, h, Vinyl.views(ctx, 1, scene(w, h, dark, false, VinylArt.Blank.EMPTY), Vinyl.Move.NONE))) } +
                listOf(356f to 84f, 200f to 115f, 84f to 88f, 84f to 270f).flatMap { (w, h) -> listOf(shot(show(w, h, Tv.views(ctx, w, h, dance, dark))), shot(show(w, h, Can.views(ctx, w, h, roll, dark))), shot(show(w, h, Vinyl.views(ctx, 1, scene(w, h, dark, true), Vinyl.Move.NONE))), StepsArt.render(ctx, w, h, 5321, 8000, emptyList(), StepStatus.OK, dark, 9f)) })
        }
    }

    private fun sent(c: Class<*>) = shadowOf(app).broadcastIntents.lastOrNull { it.component?.className == c.name }?.action
    private fun opened(): String? { shadowOf(Looper.getMainLooper()).idle(); return shadowOf(app).nextStartedActivity?.component?.shortClassName }
    /** Presses what lies uppermost at [x], [y] dp, as a finger would. */
    private fun press(v: View, x: Float, y: Float) {
        fun at(v: View, px: Float, py: Float): Boolean {
            if (v.visibility != View.VISIBLE || px < 0 || py < 0 || px >= v.width || py >= v.height) return false
            if (v is android.view.ViewGroup) for (i in v.childCount - 1 downTo 0) { val c = v.getChildAt(i); if (at(c, px - c.left, py - c.top)) return true }
            return v.hasOnClickListeners() && v.performClick()
        }
        assertTrue("nothing to press at $x, $y", at(v, x * d, y * d))
    }

    @Test
    fun taps() {
        for ((w, h) in sizes) {
            for (on in listOf(false, true)) { press(show(w, h, Meter.views(ctx, w, h, work(on), false, true)), w / 2, h / 2); assertEquals(if (on) WorkTap.STOP else WorkTap.START, sent(WorkTap::class.java)) }
            press(show(w, h, Pile.views(ctx, w, h, MadeUp.tickets.take(3), 3, false)), w / 2, h / 2); assertEquals(".OpenScreen", opened())
            press(show(w, h, Can.views(ctx, w, h, FilmRules(Reel(), Album.today), false)), w / 2, h / 2); assertEquals(".OpenScreen", opened())
            press(show(w, h, Typer.views(ctx, w, h, typed(false), "", false)), w / 2, h / 2); assertEquals("asks for the microphone first", ".OpenScreen", opened())
            val tv = show(w, h, Tv.views(ctx, w, h, dance, false)); val wide = w > h
            press(tv, if (wide) 70f else 44f, if (wide) 42f else 90f); assertEquals(TvTap.HIM, sent(TvTap::class.java))
            press(tv, if (wide) 151f else 32f, if (wide) 30f else 146f); assertEquals(TvTap.KNOB, sent(TvTap::class.java))
            val vinyl = show(w, h, Vinyl.views(ctx, 1, scene(w, h, false, true), Vinyl.Move.NONE)); val before = shadowOf(app).broadcastIntents.count { it.component?.className == VinylTap::class.java.name }
            press(vinyl, if (wide) 125f else 30f, if (wide) 42f else 120f); assertEquals(before + 1, shadowOf(app).broadcastIntents.count { it.component?.className == VinylTap::class.java.name })
            press(vinyl, if (wide) 50f else 70f, if (wide) 42f else 14f); assertEquals(".music.OpenMusic", opened())
            // the music key is where it is drawn, on the card
            val k = MusicArt.key(w, h)!!; assertTrue(k.width() >= 40f && Small.card(w, h).contains(k))
        }
    }

    @Test
    fun picturesFitTheLimit() {
        val m = ctx.resources.displayMetrics; val limit = 1.5f * m.widthPixels * m.heightPixels
        for ((w, h) in sizes + (356f to 104f) + (104f to 640f)) {
            val s = Small.of(w, h, strip = true)!!
            val v = listOf(VinylArt.smallCard(ctx, w, h, s, VinylArt.Style.DARK, 9f), VinylArt.smallRecord(ctx, w, h, s, cover, true), VinylArt.smallOver(ctx, w, h, s, cover, VinylArt.Blank.NOTE, true))
            assertTrue("$w x $h", v.sumOf { it.width * it.height } < limit)
        }
    }
}
