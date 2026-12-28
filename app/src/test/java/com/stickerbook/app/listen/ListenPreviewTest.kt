package com.stickerbook.app.listen

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.stickerbook.app.Settled
import com.stickerbook.app.ui.Tone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h1500dp-xhdpi")
class ListenPreviewTest {
    @get:Rule val settled = Settled()

    @Test
    fun piecesBecomeOneText() {
        val h = Heard(); h.partial("kal"); h.partial("Kal subah"); assertEquals("Kal subah", h.text); h.piece("Kal subah bank."); h.piece("Kal subah bank."); h.partial("And buy"); assertEquals("Kal subah bank. And buy", h.text)
        h.piece(null); assertEquals("a piece without words keeps what was heard", "Kal subah bank. And buy", h.text)
    }

    @Test
    fun loudness() { assertEquals(0f, Recorder.loud(ByteArray(100), 100)); assertTrue(Recorder.loud(ByteArray(100) { if (it % 2 == 1) 0x40 else 0 }, 100) > .9f) }

    @Test
    fun theScreen() {
        val t = Trial().apply {
            parts[Way.ENGLISH] = State.READY; parts[Way.HINDI] = State.MISSING; parts[Way.NEW_ENGLISH] = State.NO; parts[Way.NEW_HINDI] = State.NO; short = State.READY; seconds = 14; recorded = true; best = Way.ENGLISH
            results[Way.ENGLISH] = Result("Kal subah bank jaana hai card ke baare mein and buy a gift for the wedding before Saturday", "", 7400); results[Way.HINDI] = Result("", "understood nothing (7)", 6100)
            made = Result("TITLE: Bank and wedding gift\nSUMMARY: Go to the bank about the card and buy a gift.\nTASK: Go to the bank | tomorrow morning\nTASK: Buy a gift | before Saturday", "", 5200)
        }
        Robolectric.buildActivity(ComponentActivity::class.java).use { a ->
            a.setup(); Tone.light = true; a.get().setContent { TrialScreen(t, {}, {}, {}, {}, {}) }; repeat(6) { shadowOf(android.os.Looper.getMainLooper()).idleFor(100, TimeUnit.MILLISECONDS) }
            val v = a.get().window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File("build/previews").apply { mkdirs() }.resolve("listen-test.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }
            a.get().setContent { }
        }
        assertTrue("BEST" in t.report("phone"))
    }
}
