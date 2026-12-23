package com.stickerbook.app.spend

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import com.stickerbook.app.cut.StickerMaker
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The stickers on bill dates: where they come from, and that none is lost or left lying about. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class BillPictureLogicTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val asked = ArrayList<String>()
    private val text = BillPicture.text
    private val image = BillPicture.image
    @After fun putBack() { BillPicture.text = text; BillPicture.image = image }

    private fun online(answer: String?) {
        BillPicture.text = { asked += it; answer }
        BillPicture.image = { asked += it; Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) } }
    }

    private fun install(pkg: String, name: String) {
        val who = ComponentName(pkg, "$pkg.Main")
        shadowOf(app.packageManager).apply {
            addActivityIfNotPresent(who)
            addIntentFilterForActivity(who, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
            addResolveInfoForIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), ResolveInfo().apply {
                nonLocalizedLabel = name
                activityInfo = ActivityInfo().apply { packageName = pkg; this.name = "$pkg.Main"; applicationInfo = ApplicationInfo().apply { packageName = pkg } }
            })
        }
    }

    /** a logo as a sticker: clear corners, a white edge, the picture inside */
    private fun checkPlate(b: Bitmap, inside: Int) {
        assertEquals("corner", 0, Color.alpha(b.getPixel(2, 2)))
        assertEquals("edge", Color.WHITE, b.getPixel(b.width / 2, 4))
        assertEquals("middle", inside, b.getPixel(b.width / 2, b.height / 2))
    }

    @Test
    fun anAppIconBecomesASticker() = checkPlate(BillPicture.logo(AdaptiveIconDrawable(ColorDrawable(Color.BLACK), ColorDrawable(Color.BLUE))), Color.BLUE)

    @Test
    fun anAppOnThePhoneIsUsedWithoutAskingTheInternet() = runBlocking {
        online(null)
        install("com.example.films", "Netflix")
        assertNotNull(BillPicture.logo(app, "Netflix subscription"))
        assertEquals(emptyList<String>(), asked)
    }

    @Test
    fun otherwiseThePublicAppSearchIsAsked() = runBlocking {
        online("""{"results":[{"trackName":"Tonewave: Music","userRatingCount":50000,"artworkUrl512":"https://pics/tonewave.jpg"}]}""")
        checkPlate(BillPicture.logo(app, "Tonewave plan")!!, Color.RED)
        assertTrue("only the name is sent: ${asked[0]}", asked[0].endsWith("&term=tonewave"))
        assertEquals("https://pics/tonewave.jpg", asked[1])
        asked.clear()
        assertNotNull(BillPicture.logo(app, "Tonewave card"))
        assertTrue("the fuller name is asked for first: ${asked[0]}", asked[0].endsWith("&term=tonewave+card"))
    }

    @Test
    fun theCompanyIsAskedForWhenTheFullerNameFindsNothing() = runBlocking {
        BillPicture.text = { asked += it.substringAfter("&term="); if (it.endsWith("card")) """{"results":[]}""" else """{"results":[{"trackName":"Tonewave Bank","userRatingCount":50000,"artworkUrl512":"https://pics/t.jpg"}]}""" }
        BillPicture.image = { Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) } }
        checkPlate(BillPicture.logo(app, "Tonewave credit card")!!, Color.RED)
        assertEquals(listOf("tonewave+credit+card", "tonewave"), asked)
    }

    @Test
    fun nothingIsAskedForOrdinaryWordsAndNothingBreaksOffline() = runBlocking {
        online(null)
        assertNull(BillPicture.logo(app, "Phone EMI"))
        assertEquals(emptyList<String>(), asked)
        assertNull(BillPicture.logo(app, "Tonewave card"))
        assertEquals("offline it isn't asked twice", 1, asked.size)
    }

    @Test
    fun aPictureThatIsAlreadyCutOutKeepsItsShape() = runBlocking {
        val b = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888)
        Canvas(b).drawCircle(100f, 150f, 60f, Paint().apply { color = Color.GREEN })
        val f = File(app.cacheDir, "mine.png").apply { outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val s = BillPicture.own(app, Uri.fromFile(f))!!
        assertTrue("trimmed to the circle: ${s.width} x ${s.height}", s.width in 100..180 && s.width == s.height)
        assertEquals("corner", 0, Color.alpha(s.getPixel(1, 1)))
        assertEquals("middle", Color.GREEN, s.getPixel(s.width / 2, s.height / 2))
        assertEquals("edge", Color.WHITE, s.getPixel(s.width / 2, 6))
    }

    @Test
    fun usedPicturesStayAndForgottenOnesAreCleared() {
        val b = Bitmap.createBitmap(10, 20, Bitmap.Config.ARGB_8888)
        val used = BillPicture.save(app, b, logo = true); val old = BillPicture.save(app, b, logo = false); val fresh = BillPicture.save(app, b, logo = false)
        assertTrue(BillPicture.isLogo(used)); assertFalse(BillPicture.isLogo(old))
        for (n in listOf(used, old)) File(app.filesDir, "spend/$n").setLastModified(System.currentTimeMillis() - 3 * 86_400_000L)
        BillPicture.tidy(app, listOf(Bill("n", "Netflix", 649, false, 25, from = "2026-12-23", picture = used, gone = true)))
        assertEquals(listOf(true, false, true), listOf(used, old, fresh).map { BillPicture.read(app, it) != null })
    }

    @Test
    fun aStickerIsDrawnAsLargeAsItsPlaceAllows() {
        val p = BillPicture.pic(Bitmap.createBitmap(100, 200, Bitmap.Config.ARGB_8888), 60)
        assertEquals(listOf(30, 60), listOf(p.w, p.h))
        assertEquals(listOf(30 + 2 * p.pad, 60 + 2 * p.pad), listOf(p.image.width, p.image.height))
    }

    @Test
    fun theMoodboardsCutOutIsUnchangedForAWholePicture() {
        // no cutter in tests: the whole picture is framed, as on the moodboard
        val photo = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val framed = StickerMaker.framed(photo)
        assertEquals(listOf(432, 332), listOf(framed.width, framed.height))
        assertEquals(photo, StickerMaker.shrink(photo, 1400))
        assertEquals(288, StickerMaker.shrink(photo, 288).width)
    }
}
