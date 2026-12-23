package com.stickerbook.app.links

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Looper
import androidx.lifecycle.viewModelScope
import com.stickerbook.app.Settled
import com.stickerbook.app.data.ALL
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.Sticker
import com.stickerbook.app.ui.BoardViewModel
import com.stickerbook.app.ui.Seen
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.TimeUnit

/** Packs on the board, without the internet: every address here is one nobody answers. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PackBoardLogicTest {
    @get:Rule val settled = Settled()
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private fun of(id: String) = Library.state.value.stickers.first { it.id == id }
    private fun link(id: String, ltype: String, title: String, price: String = "") =
        Sticker(id, ALL, 1f, 0f, System.currentTimeMillis() - 90 * 86_400_000L, kind = "link", cols = listOf(ALL), url = "http://127.0.0.1:9/$id", title = title, site = "Shop", ltype = ltype, price = price)

    private fun board(vararg s: Sticker, use: (BoardViewModel) -> Unit) {
        runBlocking { Library.update(app) { it.copy(stickers = s.toList()) }; s.forEach { LinkArt.save(app, it) } }
        val vm = BoardViewModel(app)
        try { use(vm) } finally { vm.viewModelScope.cancel() }
    }

    /** Lets the app's clock run until [what] is so. */
    private fun until(what: String, ok: () -> Boolean) {
        repeat(200) { if (ok()) return; shadowOf(Looper.getMainLooper()).idleFor(100, TimeUnit.MILLISECONDS); Thread.sleep(20) }
        throw AssertionError("never happened: $what")
    }

    @Test
    fun oldShopLinksBecomePacksOnce() {
        val photo = BitmapFactory.decodeStream(javaClass.getResourceAsStream("/shop/bottle.jpg"))
        runBlocking { LinkArt.saveCover(app, "old", photo) }
        board(link("old", "Product", "My steel bottle"), link("own", "Product", "Lamp", price = "₹900"), link("page", "Article", "A story")) { vm ->
            until("asked for both pages") { vm.snaps.size == 2 }
            assertEquals(PackArt.AR, of("old").ar, 0.001f); assertEquals("My steel bottle", of("old").title)
            assertTrue(LinkArt.cutFile(app, "old").exists())
            assertEquals(1f, of("page").ar, 0f)
            // the one that has its photo only lacks a price, the one that has its price only lacks a photo
            val old = vm.snaps.first { it.id == "old" }; val own = vm.snaps.first { it.id == "own" }
            assertEquals(listOf(false, true, true, false), listOf(old.needPhoto, old.needPrice, own.needPhoto, own.needPrice))
            vm.snapDone(old, Seen("Bottle : Shop", null, null, true, "Bottle, 1 Litre", "₹799", null, old.url), null)
            until("price on it") { of("old").price == "₹799" }
            assertEquals("My steel bottle", of("old").title)
            vm.snapDone(own, Seen("Lamp", null, null, true, "Lamp", "₹1,200", null, own.url), null)
            until("answered") { vm.linkVersion >= 4 }
            assertEquals("₹900", of("own").price)
        }
        // next time the app opens they are left alone: one is complete, and nobody wants to be asked about a price for ever
        assertTrue(app.getSharedPreferences("hints", Context.MODE_PRIVATE).getLong("packs_at", 0) > 0)
    }

    @Test
    fun aShortLinkThatLeadsToAShopBecomesAPack() = board { vm ->
        vm.addLink("Look http://127.0.0.1:9/abc")
        until("asked for the page") { vm.snaps.isNotEmpty() }
        val job = vm.snaps.first()
        assertEquals("Link", of(job.id).ltype)
        val shot = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        vm.snapDone(job, Seen("Jeans | Myntra", null, null, true, "Blue Jeans", "₹1,299", null, "https://www.myntra.com/123"), shot)
        until("became a pack") { of(job.id).ltype == "Product" && of(job.id).price == "₹1,299" }
        val s = of(job.id)
        assertEquals(listOf("Blue Jeans", "Myntra"), listOf(s.title, s.site)); assertEquals(PackArt.AR, s.ar, 0.001f)
        assertFalse("a picture of the page is not the product", LinkArt.coverFile(app, s.id).exists())
        // a price typed by hand
        vm.setPrice(s.id, "1499"); until("new price") { of(s.id).price == "₹1,499" }
    }

    @Test
    fun aNameTypedWhileThePageWasLoadingStays() = board { vm ->
        vm.addLink("http://127.0.0.1:9/abc"); until("asked for the page") { vm.snaps.isNotEmpty() }
        val job = vm.snaps.first()
        vm.setLinkTitle(job.id, "Gift for mum"); until("renamed") { of(job.id).title == "Gift for mum" }
        vm.snapDone(job, Seen("Some page", null, null, true, "Some product", "₹50", null, "https://www.amazon.in/dp/1"), null)
        until("price on it") { of(job.id).price == "₹50" }
        assertEquals("Gift for mum", of(job.id).title)
    }
}
