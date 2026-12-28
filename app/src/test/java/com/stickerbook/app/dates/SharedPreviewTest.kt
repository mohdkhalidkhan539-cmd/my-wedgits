package com.stickerbook.app.dates

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Looper
import android.view.View
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ActivityScenario
import com.stickerbook.app.MainActivity
import com.stickerbook.app.R
import com.stickerbook.app.Settled
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.LibraryData
import com.stickerbook.app.data.Sticker
import com.stickerbook.app.screenRule
import com.stickerbook.app.todo.Lists
import com.stickerbook.app.todo.Remind
import com.stickerbook.app.todo.Step
import com.stickerbook.app.todo.Task
import com.stickerbook.app.todo.TodoActivity
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.TodoStore
import com.stickerbook.app.widget.onDial
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/** From a shared photo or message to a sticker with its date and a task; and what the screens look like. The card is painted here. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h900dp-xhdpi")
class SharedPreviewTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    @get:Rule(order = 0) val settled = Settled()
    @get:Rule(order = 1) val ui = screenRule()
    private val out = File("build/previews").apply { mkdirs() }
    private val day = LocalDate.now().plusDays(13)
    private val W = 900; private val H = 1260

    private fun face(id: Int) = ResourcesCompat.getFont(ctx, id)!!
    private class L(val t: String, val y: Float, val size: Float, val font: Int)
    private fun lines() = listOf(
        L("TOGETHER WITH", 250f, 40f, R.font.dmmono_medium), L("THEIR FAMILIES", 310f, 40f, R.font.dmmono_medium), L("Aisha", 470f, 130f, R.font.caveat_bold), L("& Kabir", 590f, 130f, R.font.caveat_bold),
        L(DateWords.label(day).lowercase().split(" ").joinToString(" ") { it.replaceFirstChar(Char::uppercase) }, 740f, 52f, R.font.jakarta_medium), L("7:00 in the evening", 815f, 52f, R.font.jakarta_medium), L("Rose Garden, Lucknow", 930f, 46f, R.font.jakarta_medium),
    )
    private fun paint(l: L) = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = l.size; typeface = face(l.font); color = 0xFF7A2230.toInt() }
    private fun card(): Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); c.drawColor(0xFFF6EAD8.toInt()); c.drawRect(60f, 60f, W - 60f, H - 60f, Paint().apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = 0xFFD9A441.toInt() })
        for ((x, y) in listOf(80f to 80f, W - 80f to 80f, 80f to H - 80f, W - 80f to H - 80f)) { for (a in 0 until 12) { c.save(); c.rotate(a * 30f, x, y); c.drawOval(RectF(x - 22, y - 120, x + 22, y - 20), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (a % 2 == 0) 0xFFE0805A.toInt() else 0xFFCF5B4E.toInt() }); c.restore() }; c.drawCircle(x, y, 28f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF2C14E.toInt() }) }
        lines().forEach { l -> val p = paint(l); c.drawText(l.t, (W - p.measureText(l.t)) / 2, l.y, p) }
    }
    /** The painted lines, as the reader on the phone gives them. */
    private fun read(): List<Read> = lines().map { l ->
        val p = paint(l); var x = (W - p.measureText(l.t)) / 2
        Read(l.t.split(" ").map { w -> val a = x; x += p.measureText("$w "); Word(w, RectF(a / W, (l.y - l.size * .8f) / H, (a + p.measureText(w)) / W, (l.y + l.size * .22f) / H)) })
    }

    @Before
    fun clean() {
        ctx.getSharedPreferences("hints", Context.MODE_PRIVATE).edit().putBoolean("tour_v1", true).putBoolean("search", true).commit()
        ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putString("theme", "dark").commit()
        com.stickerbook.app.cut.StickerMaker.fake = { null }
        TodoStore.save(ctx, emptyList()); runBlocking { Library.update(ctx) { LibraryData() }; Library.ensureCollection(ctx) }
    }
    @After fun real() { Reader.fake = null; com.stickerbook.app.cut.StickerMaker.fake = null }

    private fun rest(n: Int = 8) { repeat(n) { Thread.sleep(50); ui.runOnUiThread { shadowOf(Looper.getMainLooper()).idleFor(300, TimeUnit.MILLISECONDS) }; ui.mainClock.advanceTimeBy(300); ui.waitForIdle() } }
    private fun until(what: String, ok: () -> Boolean) { repeat(40) { if (ok()) return; rest(2) }; assertTrue("$what; stickers ${Library.state.value.stickers.map { it.kind + it.day }}, tasks ${TodoStore.load(ctx).map { it.title }}", ok()) }
    private fun save(b: Bitmap, name: String) = File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    private fun shoot(a: android.app.Activity, name: String) { val v = a.window.decorView; save(Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }, name) }
    /** The board's tasks: a view model keeps the first test's app for as long as the process lives. */
    private fun kept(s: ActivityScenario<MainActivity>): List<Task> { var c: Context? = null; s.onActivity { a -> c = androidx.lifecycle.ViewModelProvider(a)[com.stickerbook.app.ui.BoardViewModel::class.java].getApplication() }; return TodoStore.load(c!!) }
    private fun shared(type: String) = Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType(type)
    private fun sharedCard(): Intent { val f = File(ctx.cacheDir, "card.png"); f.outputStream().use { card().compress(Bitmap.CompressFormat.PNG, 100, it) }; return shared("image/png").putExtra(Intent.EXTRA_STREAM, Uri.fromFile(f)) }

    @Test
    fun aPhotoWithADate() {
        Reader.fake = { read() }
        ActivityScenario.launch<MainActivity>(sharedCard()).use { s ->
            until("asked about it") { ui.onAllNodesWithText("KEEP").fetchSemanticsNodes().isNotEmpty() }; rest()
            ui.onNodeWithText("Aisha & Kabir").assertExists(); ui.onNodeWithText("Rose Garden, Lucknow").assertExists()
            s.onActivity { shoot(it, "date-1-found") }
            ui.onNodeWithText("CHANGE").performClick(); rest(); s.onActivity { shoot(it, "date-2-change") }
            ui.onNodeWithText("KEEP").performClick(); until("on the board") { Library.state.value.stickers.size == 1 && kept(s).size == 1 }; rest(14)
            val st = Library.state.value.stickers[0]; val t = kept(s).single()
            assertEquals(listOf(day.toString(), "19:00", "Rose Garden, Lucknow"), listOf(st.day, st.time, st.place)); assertEquals("the whole card, not a cut-out of its flowers", 1.366f, st.ar, .01f)
            assertEquals(st.id, t.sticker); assertEquals(listOf("Aisha & Kabir", day.toString(), "19:00", Remind.DAY, Lists.UPCOMING), listOf(t.title, t.due, t.time, t.remind, t.list))
            s.onActivity { shoot(it, "date-3-board") }
        }
    }

    @Test
    fun justThePhoto() {
        Reader.fake = { read() }
        ActivityScenario.launch<MainActivity>(sharedCard()).use { s ->
            until("asked") { ui.onAllNodesWithText("JUST PHOTO").fetchSemanticsNodes().isNotEmpty() }; val was = kept(s).size; ui.onNodeWithText("JUST PHOTO").performClick()
            until("a photo as any other") { Library.state.value.stickers.singleOrNull()?.day == "" }; assertEquals("no task", was, kept(s).size)
        }
    }

    @Test
    fun noDateNoQuestion() {
        Reader.fake = { listOf(Read(listOf(Word("HELLO", RectF(.1f, .1f, .5f, .2f))))) }
        ActivityScenario.launch<MainActivity>(sharedCard()).use { s -> until("kept at once") { Library.state.value.stickers.singleOrNull()?.day == "" }; ui.onAllNodesWithText("KEEP").assertCountEquals(0) }
    }

    @Test
    fun aMessage() {
        ActivityScenario.launch<MainActivity>(shared("text/plain").putExtra(Intent.EXTRA_TEXT, "Bring the documents to the bank tomorrow at 11 am")).use { s ->
            until("asked") { ui.onAllNodesWithText("KEEP").fetchSemanticsNodes().isNotEmpty() }; rest(); s.onActivity { shoot(it, "date-4-message") }
            ui.onNodeWithText("KEEP").performClick(); until("a note") { Library.state.value.stickers.singleOrNull()?.isNote == true && kept(s).any { it.title == "Bring the documents to the bank" } }; rest(14)
            assertEquals(LocalDate.now().plusDays(1).toString(), Library.state.value.stickers[0].day)
            s.onActivity { shoot(it, "date-5-note") }
        }
        runBlocking { Library.update(ctx) { it.copy(stickers = emptyList()) } }
        ActivityScenario.launch<MainActivity>(shared("text/plain").putExtra(Intent.EXTRA_TEXT, "Milk, eggs and the blue paint")).use { s -> until("a plain note") { Library.state.value.stickers.singleOrNull()?.md == "Milk, eggs and the blue paint" }; assertTrue(kept(s).none { "Milk" in it.title }) }
    }

    @Test
    fun theStickerFollowsItsTask() {
        val t = Task("t", "Wedding", list = Lists.UPCOMING, due = "2027-01-09", time = "19:00", place = "Rose Garden", sticker = "s")
        assertTrue(Dated.changes(listOf(t), listOf(t.copy(title = "Other", steps = listOf(Step("a")))), "2027-01-01").isEmpty())
        assertEquals(mapOf("s" to Triple("2027-01-10", "19:00", "Rose Garden")), Dated.changes(listOf(t), listOf(t.copy(due = "2027-01-10")), "2027-01-01"))
        assertEquals("not going", mapOf("s" to Triple("", "", "")), Dated.changes(listOf(t), emptyList(), "2027-01-01")); assertTrue("been there", Dated.changes(listOf(t), emptyList(), "2027-01-20").isEmpty())
        assertEquals("undo", 1, Dated.changes(emptyList(), listOf(t), "2027-01-01").size)
    }

    @Test
    fun theDateIsSavedWithTheSticker() = runBlocking {
        val a = Sticker("a", "all", 1f, 0f, 1, cols = listOf("all"), title = "Wedding", day = "2027-01-09", time = "19:00", place = "Rose Garden")
        Library.update(ctx) { it.copy(stickers = listOf(a)) }; assertEquals(a, Library.readFresh(ctx).stickers.single())
    }

    @Test
    fun theWidgetShowsWhatIsComing() {
        val a = Sticker("a", "all", 1f, 0f, 1, cols = listOf("all"), day = "2027-01-09", time = "19:00"); val d = LibraryData(stickers = listOf(Sticker("x", "all", 1f, 0f, 1), a, a.copy(id = "b", day = "2027-01-08", time = "")))
        fun at(s: String) = Dated.first(d, emptyList(), LocalDateTime.parse(s))?.id
        assertNull(at("2027-01-06T23:00")); assertEquals("b", at("2027-01-07T08:00")); assertEquals("b", at("2027-01-08T08:00")); assertEquals("a", at("2027-01-09T19:30")); assertNull(at("2027-01-09T20:30"))
        assertNull(Dated.first(d, listOf(Task("t", "T", done = true, sticker = "a")), LocalDateTime.parse("2027-01-09T10:00")))
        val now = LocalDate.now(); val tag = DateTag.of(ctx, now.plusDays(1).toString(), "19:00", now, 260)!!
        save(onDial(ctx, DateTag.on(com.stickerbook.app.cut.StickerMaker.framed(card()), tag), 178f, 178f), "date-6-widget")
    }

    private fun rich(): List<Task> {
        val id = "rich"; runBlocking { Library.update(ctx) { d -> d.copy(stickers = listOf(Sticker(id, "all", 1.4f, 0f, 1, cols = listOf("all"), day = day.toString(), time = "19:00", place = "Rose Garden, Lucknow"))) } }
        val b = com.stickerbook.app.cut.StickerMaker.framed(card()); listOf(Library.fullFile(ctx, id), Library.smallFile(ctx, id)).forEach { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
        return listOf(
            Task("1", "Pack for the wedding", priority = true, steps = listOf(Step("Iron the kurta", true), Step("Buy a gift"), Step("Charge the camera")), time = "18:00", due = TodoStore.today(), remind = Remind.AT),
            Task("2", "Call the bank", note = "Ask about the card that never came", time = "11:30", due = TodoStore.today()), Task("3", "Stretch for ten minutes", routine = true, time = "08:00", remind = Remind.AT), Task("4", "Morning walk", done = true),
            Task("5", "Aisha & Kabir", list = Lists.UPCOMING, due = day.toString(), time = "19:00", place = "Rose Garden, Lucknow", sticker = id, remind = Remind.DAY, steps = listOf(Step("Buy a gift"), Step("Book the cab"))), Task("6", "Pay the electricity bill", list = Lists.UPCOMING, due = TodoStore.inDays(3), remind = Remind.AT),
        )
    }

    @Test
    fun tasksHoldItAll() {
        TodoStore.save(ctx, rich())
        ActivityScenario.launch<TodoActivity>(Intent(ctx, TodoActivity::class.java)).use { s ->
            rest(); s.onActivity { shoot(it, "tasks-1-today") }
            ui.onNodeWithText("Buy a gift", useUnmergedTree = true).performClick(); rest(); assertTrue(TodoStore.load(ctx)[0].steps[1].done)
            ui.onNodeWithText("Pack for the wedding", useUnmergedTree = true).performClick(); rest(); s.onActivity { shoot(it, "tasks-2-sheet") }
            ui.onNodeWithText("add a step_").performTextInput("Find the shoes")
            s.onActivity { it.onBackPressedDispatcher.onBackPressed() }; rest(); assertEquals("closing keeps it", "Find the shoes", TodoStore.load(ctx)[0].steps.last().text)
        }
        ActivityScenario.launch<TodoActivity>(Intent(ctx, TodoActivity::class.java).putExtra("task", "5")).use { s ->
            rest(); ui.onNodeWithContentDescription("On your moodboard").assertExists(); s.onActivity { shoot(it, "tasks-3-linked") }
            ui.onNodeWithContentDescription("Change the day and time").performClick(); rest(); s.onActivity { shoot(it, "tasks-3b-when") }
            ui.onNodeWithText("2 HOURS").performScrollTo().performClick(); s.onActivity { it.onBackPressedDispatcher.onBackPressed() }; rest(); assertEquals(Remind.TWO, TodoStore.load(ctx).first { it.id == "5" }.remind); assertEquals(day.toString(), TodoStore.load(ctx).first { it.id == "5" }.due)
            s.onActivity { shoot(it, "tasks-4-upcoming") }
        }
    }

    private fun open(id: String, then: (ActivityScenario<TodoActivity>) -> Unit) = ActivityScenario.launch<TodoActivity>(Intent(ctx, TodoActivity::class.java).putExtra("task", id)).use { s -> rest(); then(s) }

    @Test
    fun aTaskPageKeepsItself() {
        ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putString("theme", "light").commit()
        val title = "Dawat E Walima |Aman & Sara"
        TodoStore.save(ctx, rich().map { if (it.id == "5") it.copy(title = title, due = TodoStore.inDays(1), time = "13:00", remind = Remind.TWO, steps = emptyList(), place = "Rose Garden, Station Road, Lucknow") else it })
        fun task(id: String) = TodoStore.load(ctx).first { it.id == id }
        open("5") { s ->
            s.onActivity { shoot(it, "page-1-picture") }
            ui.onNodeWithText("+ NOTE").performScrollTo().performClick(); rest(); ui.onNodeWithText("write a note_").performTextInput("Bring the gift")
            s.moveToState(androidx.lifecycle.Lifecycle.State.CREATED); rest(); assertEquals("left another way", "Bring the gift", task("5").note); assertEquals(title, task("5").title)
        }
        open("2") { s ->
            s.onActivity { shoot(it, "page-2-lines") }
            ui.onNodeWithContentDescription("Later").performClick(); ui.onNodeWithContentDescription(DateWords.label(LocalDate.now().plusDays(1))).performClick(); rest()
            ui.onNodeWithText("WHERE").performClick(); rest(); ui.onNodeWithText("add a place_").performTextInput("Main branch"); s.onActivity { shoot(it, "page-3-where") }
            ui.onNodeWithText("MARK DONE").performClick(); rest(); val t = task("2"); assertTrue(t.done); assertEquals("${TodoStore.inDays(1)} 12:00 Main branch ${Lists.UPCOMING}", "${t.due} ${t.time} ${t.place} ${t.list}")
        }
        open("6") { s -> ui.onNodeWithText("NO DAY").performClick(); rest(); ui.onAllNodesWithText("REMIND").assertCountEquals(0); s.onActivity { it.onBackPressedDispatcher.onBackPressed() }; rest(); val t = task("6"); assertEquals(Lists.ANYTIME, t.list); assertNull(t.due); assertEquals(Remind.NO, t.remind) }
        open("3") { s -> ui.onNodeWithText("Every day, 8 AM").assertExists(); s.onActivity { it.onBackPressedDispatcher.onBackPressed() }; rest(); assertTrue(task("3").routine) }
        ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putString("theme", "dark").commit()
        open("5") { s -> s.onActivity { shoot(it, "page-4-dark") } }
        open("1") { s -> s.onActivity { shoot(it, "page-5-dark-lines") } }
    }

    @Test
    fun theTasksWidget() {
        TodoStore.save(ctx, rich()); val all = TodoStore.load(ctx); val pic = com.stickerbook.app.cut.StickerMaker.framed(card()); val k = 2f
        val sizes = listOf(356f to 270f, 356f to 178f, 178f to 178f, 178f to 270f); val sheet = Bitmap.createBitmap(((sizes.sumOf { it.first.toDouble() } + 90) * k).toInt(), (2 * 290 * k).toInt(), Bitmap.Config.ARGB_8888); val c = Canvas(sheet); c.drawColor(0xFF77756F.toInt())
        listOf(Lists.TODAY, Lists.UPCOMING).forEachIndexed { row, list ->
            var x = 16f
            for ((w, h) in sizes) {
                val shown = TodoStore.shown(all, list); val l = TodoArt.lay(ctx, w, h, list, shown, setOf("5"))
                l.rows.forEach { r -> assertTrue(r.bottom <= l.g.rowsBottom + .1f); r.more.forEach { m -> assertTrue(m.top >= r.wordsTop && m.bottom <= r.bottom + .1f) } }
                c.drawBitmap(TodoArt.render(ctx, w, h, list, shown, row == 0, 9f, setOf("5")) { pic }, null, RectF(x * k, (10 + row * 285) * k, (x + w) * k, (10 + row * 285 + h) * k), Paint(Paint.FILTER_BITMAP_FLAG)); x += w + 16
            }
        }
        save(sheet, "tasks-5-widget")
        assertTrue("steps are written out where there is room", TodoArt.lay(ctx, 356f, 270f, Lists.TODAY, TodoStore.shown(all, Lists.TODAY)).rows[0].more.size == 3)
    }
}
