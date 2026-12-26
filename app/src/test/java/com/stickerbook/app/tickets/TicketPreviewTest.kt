package com.stickerbook.app.tickets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.R
import com.stickerbook.app.Settled
import com.stickerbook.app.data.Library
import com.stickerbook.app.links.LinkArt
import com.stickerbook.app.screenRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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

/** The real Tickets widget, with made-up films. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class TicketPreviewTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val d get() = ctx.resources.displayMetrics.density
    @get:Rule(order = 0) val settled = Settled()
    @get:Rule(order = 1) val ui = screenRule()

    private fun save(b: Bitmap, name: String) { File("build/previews").mkdirs(); File("build/previews/$name.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 88, it) } }
    private fun shot(v: View) = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
    private fun fill() = runBlocking {
        MadeUp.films.forEachIndexed { i, f -> if (f.id != "f5") LinkArt.saveCover(ctx, f.id, MadeUp.poster(24 - i)) } // one without a poster
        Library.update(ctx) { it.copy(stickers = MadeUp.films) }
    }
    private fun show(w: Float, h: Float, dark: Boolean, pile: List<Ticket>, n: Int): View {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get(); val root = FrameLayout(a); val x = Pile.views(ctx, w, h, pile.take(3), n, dark).apply(a, root)
        root.addView(x, FrameLayout.LayoutParams((w * d).toInt(), (h * d).toInt())); a.setContentView(root); shadowOf(Looper.getMainLooper()).idle(); return x
    }

    @Test
    fun widget() {
        fill(); val t = MadeUp.tickets
        for (dark in listOf(false, true)) {
            val rows = listOf(listOf(show(356f, 178f, dark, t, 24)), listOf(show(356f, 178f, dark, t.drop(3), 24)), listOf(show(356f, 270f, dark, t.take(1), 1)), listOf(show(170f, 178f, dark, t, 24), show(170f, 178f, dark, t.drop(3), 124)),
                listOf(show(264f, 178f, dark, t, 24), show(110f, 115f, dark, t, 24)), listOf(show(170f, 270f, dark, t.drop(4), 24), show(170f, 178f, dark, emptyList(), 0)), listOf(show(356f, 178f, dark, emptyList(), 0))).map { r -> r.map(::shot) }
            val g = 20; val out = Bitmap.createBitmap(rows.maxOf { x -> x.sumOf { it.width + g } } + g, rows.sumOf { x -> x.maxOf { it.height } + g } + g, Bitmap.Config.ARGB_8888)
            val c = Canvas(out); c.drawColor(0xFF4A2F1A.toInt()); var y = g
            rows.forEach { x -> var l = g; x.forEach { c.drawBitmap(it, l.toFloat(), y.toFloat(), null); l += it.width + g }; y += x.maxOf { it.height } + g }
            save(out, "ticket-widget-${if (dark) "dark" else "light"}")
        }
    }

    @Test
    fun aTapTurnsUpTheNextFilm() = runBlocking {
        fill()
        fun top() = TicketRules().of(Library.state.value.stickers).let { TicketRules().pile(it, Pile.top(ctx, it)).first().id }
        assertEquals("f1", top()); Pile.next(ctx); assertEquals("f2", top()); Pile.next(ctx); assertEquals("f3", top())
        Library.edit(ctx, "f3") { it.copy(watched = 0L) }; assertEquals("taken back", "f1", top())
        Library.edit(ctx, "f3") { it.copy(watched = System.currentTimeMillis() + 400L * 86_400_000) }; assertEquals("just seen", "f3", top())
        // last: the presses really arrive
        val v = show(356f, 178f, false, MadeUp.tickets, 24)
        v.findViewById<View>(R.id.ticket_pile).performClick()
        assertEquals(TicketTap::class.java.name, shadowOf(RuntimeEnvironment.getApplication()).broadcastIntents.last().component?.className)
        v.findViewById<View>(R.id.ticket_key).performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(OpenScreen.TICKETS, shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity.getStringExtra(OpenScreen.SCREEN.name))
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
    fun picturesFitTheLimit() {
        val m = ctx.resources.displayMetrics
        for ((w, h) in listOf(110f to 115f, 356f to 178f, 356f to 600f)) TicketArt.widget(ctx, w, h, MadeUp.tickets.take(3), false).let { assertTrue(it.width * it.height < 1.5f * m.widthPixels * m.heightPixels) }
    }

    @Test
    fun aFilmsOwnLetteringIsOnlyUsedWhereItCanBeRead() {
        val light = 0xFFE9E7E0.toInt(); val black = 0xFF141311.toInt(); val white = -1; val red = 0xFFE03020.toInt(); val ink = 0xFF26251F.toInt()
        fun how(b: Bitmap, paper: Int) = Lettering.how(Lettering.cut(b)!!, paper)
        val w = MadeUp.letters("Paper Rain", white); assertEquals(Lettering.How.OWN, how(w, black)); assertEquals(Lettering.How.INK, how(w, light))
        val r = MadeUp.letters("Paper Rain", red); assertEquals(Lettering.How.OWN, how(r, black)); assertEquals(Lettering.How.OWN, how(r, light))
        assertEquals(Lettering.How.INK, how(MadeUp.letters("Paper Rain", 0xFF101010.toInt()), black))
        // white letters on a black plate: on black still readable only by its letters, in one colour a blot
        assertEquals(Lettering.How.PLAIN, how(MadeUp.letters("Paper Rain", white, 0xFF050505.toInt()), black))
        val cut = Lettering.cut(w)!!; assertTrue(cut.width < 720 && cut.height < 200); assertEquals(null, Lettering.cut(Bitmap.createBitmap(800, 310, Bitmap.Config.ARGB_8888)))
        val inked = Lettering.ready(cut, light, ink)!!; val px = IntArray(inked.width * inked.height); inked.getPixels(px, 0, inked.width, 0, 0, inked.width, inked.height)
        assertTrue(px.any { it == ink } && px.none { it == white })
    }

    @Test
    fun aSharpPosterIsOnlyEverTheSamePicture() = runBlocking {
        fun big(b: Bitmap) = Bitmap.createScaledBitmap(b, 1600, 1600 * b.height / b.width, true)
        Library.update(ctx) { it.copy(stickers = MadeUp.films.take(2).mapIndexed { i, f -> f.copy(url = "https://www.imdb.com/title/tt000000$i/") }) }
        for (i in 0..1) LinkArt.saveCover(ctx, MadeUp.films[i].id, Bitmap.createScaledBitmap(MadeUp.poster(0), 400, 600, true))
        runCatching { Sharp.fetch(ctx, MadeUp.films[0].id) { throw kotlinx.coroutines.CancellationException("swiped on") } }
        assertTrue("the same one", Sharp.fetch(ctx, MadeUp.films[0].id) { assertEquals("tt0000000", it); big(MadeUp.poster(0)) })
        assertEquals(1280, TicketArt.poster(ctx, MadeUp.films[0].id, 1200)!!.width); assertEquals("small ones stay small", 400, TicketArt.poster(ctx, MadeUp.films[0].id, 300)!!.width)
        assertTrue("another one", !Sharp.fetch(ctx, MadeUp.films[1].id) { big(MadeUp.poster(1)) }); assertEquals(400, TicketArt.poster(ctx, MadeUp.films[1].id, 1200)!!.width)
        // a new poster is not hidden behind the old sharp one
        Sharp.of(ctx, MadeUp.films[0].id)!!.setLastModified(1000); assertEquals(400, TicketArt.poster(ctx, MadeUp.films[0].id, 1200)!!.width)
    }
}
