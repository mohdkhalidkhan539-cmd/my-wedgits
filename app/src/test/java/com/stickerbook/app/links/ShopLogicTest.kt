package com.stickerbook.app.links

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.Sticker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What a shop's page says about a product: it must rather find nothing than the wrong price. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ShopLogicTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()

    @Test
    fun shopsAreKnownByTheirLinks() {
        for ((url, name) in listOf(
            "https://www.amazon.in/dp/B0TEST" to "Amazon", "https://amzn.in/d/abc123" to "Amazon", "https://amzn.to/3xYz" to "Amazon", "https://a.co/d/1a2b" to "Amazon",
            "https://www.amazon.co.uk/dp/B0TEST" to "Amazon", "https://dl.flipkart.com/s/abc" to "Flipkart", "https://www.flipkart.com/x/p/itm1" to "Flipkart",
            "https://www.myntra.com/123" to "Myntra", "https://www.meesho.com/s/p/1a" to "Meesho", "https://www.ajio.com/p/1" to "Ajio", "https://www.nykaafashion.com/p/1" to "Nykaa",
            "https://www.nykaa.com/x/p/1" to "Nykaa", "https://www.tatacliq.com/p-mp1" to "Tata CLiQ", "https://www.jiomart.com/p/1" to "JioMart", "https://www.croma.com/p/1" to "Croma",
        )) {
            assertEquals(url, name, Shop.name(url))
            assertEquals(url, "Product", LinkMeta.typeOf(url, null))
        }
        for (url in listOf("https://www.youtube.com/watch?v=abcdefg", "https://en.wikipedia.org/wiki/Amazon_River", "https://notamazon.in/dp/1", "https://amazon.in.fake.com/dp/1", "https://ha.co/1")) assertNull(url, Shop.name(url))
        assertEquals("Music", LinkMeta.typeOf("https://music.amazon.in/albums/B01", null))
    }

    @Test
    fun pricesAreWrittenTheIndianWay() {
        val shop = "https://www.amazon.in/dp/1"
        assertEquals("₹2,499", Shop.price("2499", "INR", shop))
        assertEquals("₹2,499", Shop.price("2,499.00", null, shop))
        assertEquals("₹1,23,999", Shop.price("123999.0", "INR", shop))
        assertEquals("₹1,23,999", Shop.price("₹1,23,999", null, "https://example.org/x"))
        assertEquals("₹49.50", Shop.price("49.5", "INR", shop))
        assertEquals("₹799", Shop.price("Rs. 799", null, "https://example.org/x"))
        assertEquals("₹299", Shop.price("₹299 - ₹599", null, shop))
        assertEquals("₹2,499", Shop.price("2499", null, "https://some-shop.in/x"))
    }

    @Test
    fun otherMoneyKeepsItsOwnSign() {
        assertEquals("$1,299.99", Shop.price("1299.99", "USD", "https://example.com/x"))
        assertEquals("€1,299", Shop.price("1.299,00 €", null, "https://example.de/x"))
        assertEquals("£20", Shop.price("20.00", "GBP", "https://www.amazon.co.uk/dp/1"))
        assertEquals("AED 45", Shop.price("45", "AED", "https://www.amazon.ae/dp/1"))
    }

    @Test
    fun noPriceIsBetterThanAWrongOne() {
        val shop = "https://www.amazon.in/dp/1"
        for (x in listOf(null, "", "0", "0.00", "free", "Currently unavailable", "-₹500", "₹", "99999999999")) assertNull("$x", Shop.price(x, "INR", shop))
        assertNull("whose money?", Shop.price("2499", null, "https://example.com/x"))
    }

    @Test
    fun aTypedPriceKeepsItsSign() {
        assertEquals("₹2,499", Shop.typed("", "2499"))
        assertEquals("₹1,999", Shop.typed("₹2,499", "1999"))
        assertEquals("$19.99", Shop.typed("$25", "19.99"))
        assertEquals("", Shop.typed("₹2,499", ""))
        assertEquals("", Shop.typed("₹2,499", "0"))
        assertEquals("2499", Shop.figures("₹2,499"))
        assertEquals("49.50", Shop.figures("₹49.50"))
        assertEquals("45", Shop.figures("AED 45"))
    }

    @Test
    fun titlesLoseTheShopsOwnWords() {
        fun t(s: String) = Shop.cleanTitle(s)
        assertEquals("Studio headphones, 15 hours, Black", t("Studio headphones, 15 hours, Black : Amazon.in: Electronics"))
        assertEquals("Milk Steel Bottle 1 litre", t("Buy Milk Steel Bottle 1 litre Online at Low Prices in India - Amazon.in"))
        assertEquals("Desk Lamp", t("Amazon.in: Buy Desk Lamp Online at Best Price"))
        assertEquals("Studio Max Bluetooth", t("Studio Max Bluetooth Price in India - Buy Studio Max Bluetooth Online - Studio : Flipkart.com"))
        assertEquals("Loom Men Blue Slim Fit Jeans", t("Buy Loom Men Blue Slim Fit Jeans - Jeans for Men 1234567 | Myntra"))
        assertEquals("Blue Jeans for Men by LOOM", t("Buy Blue Jeans for Men by LOOM Online | Ajio.com"))
        assertEquals("Amazon Echo Dot", t("Amazon Echo Dot"))
        assertEquals("Online course book", t("Online course book"))
        for (empty in listOf("Amazon.in", "Flipkart.com", "Online Shopping site in India: Shop Online for Mobiles, Books, Watches - Amazon.in", "Robot Check", "", "Myntra")) assertNull(empty, Shop.cleanTitle(empty))
    }

    @Test
    fun aLongNameBecomesShortOnThePack() {
        assertEquals("Desk lamp", Shop.short("Desk lamp"))
        assertEquals("Leather strap watch, brown", Shop.short("Leather strap watch, brown"))
        assertEquals("Studio Max 450", Shop.short("Studio Max 450, 15 HRS Battery, 40mm Drivers, Padded Ear Cushions, On Ear Bluetooth Headphones"))
        assertEquals("Loom Steel Water Bottle", Shop.short("Loom Steel Water Bottle (1 Litre, Green) | Leak Proof | Hot and Cold"))
        assertEquals("TV, 43 inch smart screen", Shop.short("TV, 43 inch smart screen, wall mount and two remote controls in the box")) // two letters say too little
        assertEquals("Nubo Alpha Leak Proof Water Bottle", Shop.short("Nubo Alpha Leak Proof Water Bottle For Gym, Office, School | 1000 ml"))
        assertTrue(Shop.short("Supercalifragilistic extraordinarily long name without any stops whatsoever in it").length <= 52)
    }

    @Test
    fun whatTheShopWroteInTheSharedText() {
        assertEquals("Studio Max 450 Headphones", Shop.nameInShare("Check out this product on Amazon: Studio Max 450 Headphones https://amzn.in/d/abc"))
        assertEquals("LOOM Desk Lamp", Shop.nameInShare("Take a look at this LOOM Desk Lamp on Flipkart\nhttps://dl.flipkart.com/s/abc"))
        assertEquals("Studio Max 450 Headphones", Shop.nameInShare("Studio Max 450 Headphones https://amzn.in/d/abc"))
        for (none in listOf("https://amzn.in/d/abc", "Check out this product on Myntra! https://www.myntra.com/123", "Hey! Check this out on Meesho https://www.meesho.com/s/p/1", null)) assertNull("$none", Shop.nameInShare(none))
        assertEquals("https://amzn.in/d/abc", LinkMeta.pageIn("Check out this product https://amzn.in/d/abc"))
        assertEquals("https://letterboxd.com/film/rocky/", LinkMeta.pageIn("https://letterboxd.com/film/rocky/"))
        assertNull(LinkMeta.pageIn("my cat at https://example.com/cat"))
    }

    @Test
    fun readsWhatThePageSaysForSearchEngines() {
        val f = Shop.product("""<html><head></head><body><script type="application/ld+json">[{"@context":"http://schema.org","@type":"BreadcrumbList"},
            {"@type":"Product","name":"Studio Max &amp; Case","image":["http://img.example/image/128/128/a.jpg","b"],"offers":{"@type":"Offer","priceCurrency":"INR","price":2499}}]</script></body></html>""", "https://www.flipkart.com/x")!!
        assertEquals("Studio Max & Case", f.title); assertEquals("₹2,499", f.price); assertEquals("http://img.example/image/128/128/a.jpg", f.photo)
        // a range of offers, inside a graph, with a picture object
        val g = Shop.product("""<script type='application/ld+json'>{"@graph":[{"@type":["Product","Thing"],"name":"Lamp","image":{"@type":"ImageObject","url":"https://x.in/l.jpg"},
            "offers":{"@type":"AggregateOffer","lowPrice":"1,150.00","highPrice":"1900","priceCurrency":"INR"}}]}</script>""", "https://x.in/")!!
        assertEquals("₹1,150", g.price); assertEquals("https://x.in/l.jpg", g.photo)
        // sizes sold one by one, price inside its own block
        val h = Shop.product("""<script type="application/ld+json">{"@type":"ProductGroup","name":"Shirt","hasVariant":[{"@type":"Product","image":"https://x.in/s.jpg","offers":[{"priceSpecification":[{"price":"899","priceCurrency":"INR"}]}]}]}</script>""", "https://x.in/")!!
        assertEquals("₹899", h.price); assertEquals("https://x.in/s.jpg", h.photo)
        assertNull(Shop.product("<html>nothing here</html>", "https://x.in/"))
        assertNull(Shop.product("""<script type="application/ld+json">{broken</script>""", "https://x.in/"))
    }

    @Test
    fun picturesAreAskedForLargeAndSafely() {
        assertEquals("https://rukminim2.flixcart.com/image/832/832/x/y.jpeg?q=70", Shop.bigPhoto("http://rukminim2.flixcart.com/image/128/128/x/y.jpeg?q=70"))
        assertEquals("https://m.media-amazon.com/images/I/61abc.jpg", Shop.bigPhoto("https://m.media-amazon.com/images/I/61abc._SX300_SY300_QL70_FMwebp_.jpg"))
        assertEquals("https://m.media-amazon.com/images/I/61a+bc.jpg", Shop.bigPhoto("https://m.media-amazon.com/images/I/61a+bc._AC_UL320_.jpg"))
        assertEquals("https://x.in/s.jpg", Shop.bigPhoto("https://x.in/s.jpg"))
    }

    @Test
    fun aPriceIsKeptWithTheSticker() = runBlocking {
        val c: Context = RuntimeEnvironment.getApplication()
        Library.load(c); val cid = Library.ensureCollection(c)
        Library.update(c) { it.copy(stickers = listOf(Sticker("p1", cid, 1.35f, 0f, 1L, kind = "link", url = "https://amzn.in/d/1", ltype = "Product", price = "₹2,499", cols = listOf(cid)))) }
        val text = java.io.File(c.filesDir, "library.json").takeIf { it.exists() } ?: c.filesDir.walk().first { it.name == "library.json" }
        assertTrue(text.readText().contains("2,499"))
        val zip = java.io.ByteArrayOutputStream()
        java.io.File(c.filesDir, "links").mkdirs(); LinkArt.cutFile(c, "p1").writeText("cut")
        Library.backup(c, zip)
        Library.update(c) { it.copy(stickers = emptyList()) }; Library.deleteFiles(c, "p1")
        assertTrue("the cut-out goes with its sticker", !LinkArt.cutFile(c, "p1").exists())
        assertEquals(1, Library.restore(c, zip.toByteArray().inputStream()))
        assertEquals("₹2,499", Library.state.value.stickers.single().price)
        assertEquals("cut", LinkArt.cutFile(c, "p1").readText())
    }

    // ---- lifting a product off its white photo ----
    private fun photo(bg: Int, draw: (Canvas, Paint) -> Unit): Bitmap = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).also { val c = Canvas(it); c.drawColor(bg); draw(c, Paint(Paint.ANTI_ALIAS_FLAG)) }

    @Test
    fun aWhiteBackgroundGoesAwayAndTheProductStays() {
        val b = photo(Color.WHITE) { c, p -> p.color = 0xFF2D3B55.toInt(); c.drawCircle(200f, 150f, 80f, p); p.color = Color.WHITE; c.drawCircle(200f, 150f, 20f, p) }
        val cut = CutOut.offWhite(b)!!
        assertTrue("cropped to the product: ${cut.width} x ${cut.height}", cut.width in 158..170 && cut.height in 158..170)
        assertEquals("see-through corner", 0, Color.alpha(cut.getPixel(2, 2)))
        assertEquals("the product is untouched", 0xFF2D3B55.toInt(), cut.getPixel(cut.width / 2, 12))
        assertEquals("white inside the product stays white", Color.WHITE, cut.getPixel(cut.width / 2, cut.height / 2))
        // laid on another light colour, the edge must not show a white line
        val on = Bitmap.createBitmap(cut.width, cut.height, Bitmap.Config.ARGB_8888); Canvas(on).apply { drawColor(0xFFDDD7C8.toInt()); drawBitmap(cut, 0f, 0f, null) }
        for (x in 0 until on.width) { val q = on.getPixel(x, on.height / 2); if (x < on.width / 2 - 25) assertTrue("white edge at $x: ${Integer.toHexString(q)}", Color.red(q) <= 0xDE) else break }
    }

    @Test
    fun aPhotoWithARoomBehindItIsNotCutThisWay() {
        assertNull(CutOut.offWhite(photo(0xFF8899AA.toInt()) { c, p -> p.color = Color.RED; c.drawCircle(200f, 150f, 80f, p) }))
        assertNull("an empty photo", CutOut.offWhite(photo(Color.WHITE) { _, _ -> }))
    }

    @Test
    fun thePackTakesItsColourFromTheProduct() {
        fun of(c: Int) = PackArt.tone(photo(Color.WHITE) { cv, p -> p.color = c; cv.drawCircle(200f, 150f, 80f, p) }.let { CutOut.offWhite(it)!! }, "x")
        assertNotEquals(of(0xFF3F6B57.toInt()), of(0xFFDFA52C.toInt()))
        assertEquals("the same green", of(0xFF3F6B57.toInt()), of(0xFF47795F.toInt()))
        assertNotNull("a black product still gets a colour", of(0xFF1D1D1F.toInt()))
        assertEquals("and always the same one", PackArt.tone(null, "Desk lamp"), PackArt.tone(null, "Desk lamp"))
    }
}
