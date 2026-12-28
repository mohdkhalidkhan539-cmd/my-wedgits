package com.stickerbook.app.voice

import android.content.Context
import android.os.ParcelFileDescriptor
import com.stickerbook.app.Settled
import com.stickerbook.app.todo.Lists
import com.stickerbook.app.todo.Remind
import com.stickerbook.app.work.wall
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.OutputStream
import java.time.LocalDateTime

/** A talk from its first word to its page, with a made-up microphone, listener and model. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeskLogicTest {
    @get:Rule val settled = Settled()
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val said = "Kal subah bank jana hai card ke bare mein and buy a gift for a wedding before Saturday"
    private val answer = "TITLE: Bank and a gift\nSUMMARY: The bank and a wedding.\nTASK: Go to the bank | tomorrow morning | Kal subah bank jana hai\nTASK: Buy a gift | before Saturday | buy a gift for a wedding"

    /** sound that is loud for [seconds], then quiet for two */
    private fun sound(f: File, seconds: Int) { val b = ByteArray(RATE * 2 * (seconds + 2)); for (i in 0 until RATE * seconds) { val v = if (i / 20 % 2 == 0) 6000 else -6000; b[i * 2] = v.toByte(); b[i * 2 + 1] = (v shr 8).toByte() }; f.writeBytes(Wav.head(0) + b) }

    private inner class Fake(val works: Boolean = true, val seconds: Int = 3, val listen: (suspend (Int, Boolean, (String) -> Unit) -> Result)? = null, var again: Result = Result("$said, again", "", 1), var sum: Result = Result(answer, "", 1)) : Helpers {
        @Volatile var on = false; val calls = ArrayList<Boolean>(); var agains = 0; var sums = 0
        suspend fun speaking() { while (on) delay(5) }
        override fun mic(f: File, level: (Float) -> Unit, ended: () -> Unit) = object : Mic {
            override val works = this@Fake.works; init { on = works; if (works) sound(f, seconds) }
            override fun feed(o: OutputStream?) { o?.close() }
            override fun stop() { on = false; Wav.close(f) }
        }
        override suspend fun live(c: Context, sound: ParcelFileDescriptor, good: Boolean, so: (String) -> Unit): Result { sound.close(); calls += good; return listen?.invoke(calls.size, good, so) ?: run { so(said); speaking(); Result(said, "", 9) } }
        override suspend fun again(c: Context, f: File): Result { agains++; return again }
        override suspend fun sum(words: String, p: Page): Result { sums++; return sum }
        override fun pack(from: File, to: File) = false
    }

    @Before fun before() { File(c.filesDir, "pages.json").delete(); File(c.filesDir, "voice").deleteRecursively(); Desk.read(c); Desk.front.set(1) }
    @After fun after() = runBlocking { Desk.stop(c); delay(50); Desk.helpers = PhoneHelpers; Desk.front.set(0) }

    private suspend fun ready(): Page = withTimeout(8000) { Desk.pages.first { l -> l?.firstOrNull()?.stage == 2 } }!!.first()

    @Test
    fun aTalkBecomesAPage() = runBlocking<Unit> {
        val f = Fake(); Desk.helpers = f; assertTrue(Desk.start(c)); assertFalse("one at a time", Desk.start(c))
        withTimeout(3000) { Desk.live.first { it?.text == said } }; Desk.stop(c); assertNull(Desk.live.value); val p = ready()
        assertEquals(said, p.said); assertEquals("nothing was missed: no need to listen again", 0, f.agains)
        assertEquals("Bank and a gift", p.title); assertEquals(listOf("Go to the bank", "Buy a gift"), p.todo.map { it.text }); assertEquals("09:00", p.todo[0].time); assertEquals(5000L, p.ms)
        assertEquals("kept", listOf(p), PageStore.load(c)); assertTrue(PageStore.voice(c, p.id)!!.exists()); assertEquals(5000L, Wav.ms(PageStore.wav(c, p.id)))
    }

    @Test
    fun aListenerThatGivesUpIsReplaced() = runBlocking<Unit> {
        // the better one isn't allowed, the other one ends after each breath
        lateinit var f: Fake
        f = Fake(listen = { n, good, so -> if (good) Result("", "background", 2) else if (n == 2) { so("Kal subah"); delay(1600); Result("Kal subah", "", 1600) } else { so("bank jana hai"); f.speaking(); Result("bank jana hai", "", 9) } })
        Desk.helpers = f; Desk.start(c); withTimeout(6000) { Desk.live.first { it?.text == "Kal subah bank jana hai" } }; Desk.stop(c)
        val p = ready(); assertEquals(listOf(true, false, false), f.calls); assertEquals("something may be missing: listened to again", 1, f.agains); assertEquals("$said, again", p.said)
    }

    @Test
    fun whatTheAppCouldNotFinishIsFinishedLater() = runBlocking<Unit> {
        // the phone went off in the middle: a sound file without its length, and some words
        val id = wall() - 100_000; PageStore.update(c) { listOf(Page(id, heard = "Kal subah")) }; sound(PageStore.wav(c, id), 4)
        val f = Fake(sum = Result("", "not in front", 1)); Desk.helpers = f; Desk.front.set(0); Desk.finish(c)
        var p = PageStore.load(c).single(); assertEquals("the words are there, the summary waits", 1, p.stage); assertEquals(0, p.tries); assertEquals(6000L, p.ms); assertEquals("$said, again", p.said)
        assertEquals("Kal subah bank jana hai card…", p.name)
        Desk.front.set(1); f.sum = Result(answer, "", 1); Desk.finish(c); p = PageStore.load(c).single(); assertEquals(2, p.stage); assertEquals("Bank and a gift", p.name); assertEquals(1, f.agains)
        Desk.finish(c); assertEquals("done is done", 2, f.sums)
        // a phone without the model: after three tries the page is good as it is
        PageStore.update(c) { listOf(Page(id, heard = said, stage = 1)) }; f.sum = Result("", "none", 1); repeat(3) { Desk.finish(c) }; p = PageStore.load(c).single(); assertEquals(2, p.stage); assertTrue(p.todo.isEmpty())
    }

    @Test
    fun slipsAndBusyMicrophones() = runBlocking<Unit> {
        Desk.helpers = Fake(works = false); assertFalse(Desk.start(c)); assertTrue(PageStore.load(c).isEmpty()); assertNull(Desk.live.value)
        val f = Fake(seconds = -1); Desk.helpers = f; Desk.helpers = object : Helpers by f { override suspend fun live(c: Context, sound: ParcelFileDescriptor, good: Boolean, so: (String) -> Unit): Result { sound.close(); f.speaking(); return Result("", "", 1) } }
        assertTrue(Desk.start(c)); val id = Desk.live.value!!.id; Desk.stop(c)
        assertTrue("a second without a word is no page", PageStore.load(c).isEmpty()); assertNull(PageStore.voice(c, id))
    }

    @Test
    fun keptAndRead() {
        val p = Page(5, 1000, "कल सुबह", "A", "b", listOf(Todo("x", "2027-01-02", "09:00", "w", false), Todo("y")), 2, 1, 3)
        assertEquals(listOf(p, Page(4)), Page.read(Page.write(listOf(p, Page(4))))); assertEquals("Kal subah", p.said)
        assertEquals("an old file", 7L, Page.read("""{"pages":[{"id":7}]}""").single().id)
    }

    @Test
    fun tornOffAsTasks() {
        val now = LocalDateTime.of(2026, 12, 28, 10, 0); val p = Page(1, todo = listOf(Todo("a", "2026-12-29", "09:00"), Todo("b"), Todo("c", "2026-12-28"), Todo("d", on = false), Todo("e", "2026-12-20")))
        val t = PageStore.tasks(p, now); assertEquals(listOf("a", "b", "c", "e"), t.map { it.title }); assertEquals(listOf(Lists.UPCOMING, Lists.TODAY, Lists.TODAY, Lists.TODAY), t.map { it.list })
        assertEquals("a day gone by is today", listOf("2026-12-29", null, "2026-12-28", "2026-12-28"), t.map { it.due }); assertEquals("09:00", t[0].time); assertEquals(Remind.NO, t[1].remind); assertTrue(t[0].remind != Remind.NO)
        assertEquals(4, t.map { it.id }.toSet().size)
    }

    @Test
    fun theQuietEndIsLeftOut() {
        val f = File(c.cacheDir, "a.wav"); sound(f, 3); val s = (Wav.end(f) - Wav.HEAD) / (RATE * 2f); assertTrue("$s", s in 3.2f..3.7f)
        f.writeBytes(Wav.head(0) + ByteArray(3200)); Wav.close(f); assertEquals("all quiet", f.length(), Wav.end(f)); assertEquals(100L, Wav.ms(f))
        assertEquals("RIFF", String(f.readBytes(), 0, 4)); assertEquals(3200, java.nio.ByteBuffer.wrap(f.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(40))
    }

    @Test
    fun itsWords() {
        val d = LocalDateTime.of(2026, 12, 28, 9, 14); val t = d.toLocalDate()
        assertEquals(listOf("TODAY 9:14", "YESTERDAY 9:14", "SAT 9:14", "20 DEC 9:14"), listOf(0L, 1, 2, 8).map { Page.moment(d.minusDays(it), t) }); assertEquals("MONDAY 28.12.26  9:14", Page.whole(d))
        assertEquals("1:08", Page.length(68_400)); assertEquals("TOMORROW 9 AM", Page.due(Todo("x", "2026-12-29", "09:00"), t)); assertEquals("", Page.due(Todo("x"), t))
    }
}
