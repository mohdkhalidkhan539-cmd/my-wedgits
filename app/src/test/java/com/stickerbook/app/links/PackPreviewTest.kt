package com.stickerbook.app.links

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.Sticker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The packs a shared product turns into, from a shop's plain photo to the finished sticker (made-up products). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PackPreviewTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    private fun product(id: String, title: String, site: String, price: String) =
        Sticker(id, "all", LinkArt.arFor("Product"), 0f, 1L, kind = "link", url = "https://www.amazon.in/dp/$id", title = title, site = site, ltype = "Product", price = price, cols = listOf("all"))

    @Test
    fun packs() = runBlocking {
        Library.load(ctx); Library.ensureCollection(ctx)
        val list = listOf(
            product("headphones", "Studio headphones", "Amazon", "₹2,499"),
            product("bottle", "Steel bottle, 1 litre", "Flipkart", "₹799"),
            product("lamp", "Desk lamp", "Amazon", "₹1,150"),
            product("watch", "Loom Heritage Automatic Leather Strap Wrist Watch for Men, Brown, 40 mm", "Myntra", "₹1,23,999"),
            product("room", "Reading corner lamp with a very long name that goes on", "Tata CLiQ", "₹49.50"),
            product("wait", "Amazon", "Amazon", ""),
        )
        for (s in list) {
            val photo = javaClass.getResourceAsStream("/shop/${s.id}.jpg")?.use { BitmapFactory.decodeStream(it) }
            if (photo != null) LinkArt.saveProduct(ctx, s.id, photo)
            if (s.id == "room") LinkArt.saveCover(ctx, s.id, Bitmap.createBitmap(500, 400, Bitmap.Config.ARGB_8888).also { b ->
                val c = Canvas(b); c.drawColor(0xFF7B9A92.toInt()); val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = 0xFF8A5A3A.toInt(); c.drawRect(0f, 300f, 500f, 400f, p); p.color = 0xFFF2D27A.toInt(); c.drawCircle(250f, 180f, 70f, p)
            })
            LinkArt.save(ctx, s)
        }
        val big = list.map { BitmapFactory.decodeFile(Library.fullFile(ctx, it.id).path) }
        val small = list.map { BitmapFactory.decodeFile(Library.smallFile(ctx, it.id).path) }
        big.forEach { assertEquals("the sticker's shape must match what the board expects", LinkArt.arFor("Product"), it.height / it.width.toFloat(), 0.01f) }
        assertEquals("the hole goes right through", 0, Color.alpha(big[0].getPixel(big[0].width / 2, (big[0].height * 0.06f).toInt())))
        assertTrue("a price tag", (0 until big[0].width step 4).any { x -> big[0].getPixel(x, (big[0].height * 0.88f).toInt()) == 0xFFFFDB45.toInt() })
        assertTrue("no tag without a price", (0 until big[5].width step 4).none { x -> big[5].getPixel(x, (big[5].height * 0.88f).toInt()) == 0xFFFFDB45.toInt() })
        val w = 420; val h = (w * LinkArt.arFor("Product")).toInt()
        val out = Bitmap.createBitmap(3 * (w + 30) + 30, 2 * (h + 30) + 2 * 190, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); c.drawColor(0xFFE0DED3.toInt()); val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        big.forEachIndexed { i, b -> c.drawBitmap(Bitmap.createScaledBitmap(b, w, h, true), 30f + i % 3 * (w + 30), 20f + i / 3 * (h + 30), p) }
        // the size they are on the board, light and dark
        for (d in 0..1) { val y = 2f * (h + 30) + d * 190; if (d == 1) { p.color = 0xFF2B2A26.toInt(); c.drawRect(0f, y, out.width.toFloat(), y + 190, p) }; small.forEachIndexed { i, b -> c.drawBitmap(com.stickerbook.app.widget.Crisp.shrink(b, 118, 160), 40f + i * 160, y + 15, p) } }
        File("build/previews").mkdirs()
        File("build/previews/packs.jpg").outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        Unit
    }
}
