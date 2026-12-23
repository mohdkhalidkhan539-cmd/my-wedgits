package com.stickerbook.app.spend

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Insets
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import android.view.WindowInsets
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import com.stickerbook.app.Settled
import com.stickerbook.app.cut.StickerMaker
import com.stickerbook.app.screenRule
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
import java.time.YearMonth
import java.time.ZoneId

/** Draws the Spend widget and app to files in app/build/previews (run with the other PreviewTests). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class SpendPreviewTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val out = File("build/previews").apply { mkdirs() }

    private fun save(b: Bitmap, name: String) {
        File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(out, "$name.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 82, it) }
    }

    @Test
    fun widget() {
        val d = ctx.resources.displayMetrics.density
        val undo = Tap("t", "s", 50, 0, true)
        // the sizes of the owner's home screen: 4x2, 3x2, 2x2, then the taller and lower ones
        val rows = listOf(
            listOf(356f to 178f, 264f to 178f, 170f to 178f), listOf(356f to 270f, 170f to 270f, 120f to 120f), listOf(356f to 84f, 264f to 84f, 170f to 84f),
        )
        for (dark in listOf(false, true)) for ((n, v) in mapOf("" to SpendView(340, 6420, undo), "-long" to SpendView(12345, 1234567, undo.copy(amount = 12000)), "-quiet" to SpendView(0, 0, null))) {
            if (dark && n == "-long") continue
            val gap = 14f
            val sw = gap + rows.maxOf { r -> r.sumOf { (it.first + gap).toDouble() }.toFloat() }
            val sh = gap + rows.sumOf { r -> (r.maxOf { it.second } + gap).toDouble() }.toFloat()
            val sheet = Bitmap.createBitmap((sw * d).toInt(), (sh * d).toInt(), Bitmap.Config.ARGB_8888)
            val c = Canvas(sheet)
            c.drawColor(0xFF4A2F1A.toInt())
            var y = gap
            for (r in rows) {
                var x = gap
                for ((w, h) in r) {
                    val art = SpendArt.render(ctx, w, h, v, dark, if (dark && n == "") 21f else 10.5f)
                    c.drawBitmap(art, Rect(0, 0, art.width, art.height), RectF(x * d, y * d, (x + w) * d, (y + h) * d), Paint(Paint.FILTER_BITMAP_FLAG))
                    x += w + gap
                }
                y += r.maxOf { it.second } + gap
            }
            save(sheet, "spend-widget-${if (dark) "dark" else "light"}$n")
        }
    }

    // ---- the app ----
    @get:Rule(order = 0) val settled = Settled()
    @get:Rule(order = 1) val ui = screenRule()
    private val today = LocalDate.now()

    /** A made-up logo: [draw] on a 100 x 100 grid. */
    private fun logo(back: Int, draw: (Canvas, Paint) -> Unit): String {
        val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawColor(back); scale(3f, 3f); draw(this, Paint(Paint.ANTI_ALIAS_FLAG)) }
        return BillPicture.save(ctx, BillPicture.logo(BitmapDrawable(ctx.resources, b)), logo = true)
    }

    /** A photo of a phone, cut out. */
    private fun cutOut(): Bitmap {
        val b = Bitmap.createBitmap(400, 700, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG); val c = Canvas(b)
        c.drawRoundRect(RectF(60f, 40f, 340f, 660f), 60f, 60f, p.apply { color = 0xFF26251F.toInt() })
        c.drawRoundRect(RectF(84f, 64f, 316f, 636f), 40f, 40f, p.apply { color = 0xFF7FA7C9.toInt() })
        c.drawCircle(250f, 170f, 34f, p.apply { color = 0xFFF4D35E.toInt() })
        c.drawRect(84f, 430f, 316f, 590f, p.apply { color = 0xFF4E7A57.toInt() })
        return StickerMaker.dieCut(StickerMaker.shrink(b, 288))
    }

    /** The month of the design pictures, ending today. */
    private fun month(): Money {
        val red = logo(0xFF111111.toInt()) { c, p -> p.color = 0xFFE50914.toInt(); p.strokeWidth = 11f; c.drawLine(36f, 24f, 36f, 76f, p); c.drawLine(64f, 24f, 64f, 76f, p); c.drawLine(36f, 26f, 64f, 74f, p) }
        val green = logo(0xFF111111.toInt()) { c, p -> c.drawCircle(50f, 50f, 30f, p.apply { color = 0xFF1ED760.toInt() }) }
        val blue = logo(0xFFFFFFFF.toInt()) { c, p -> p.color = 0xFF3693F3.toInt(); c.drawCircle(40f, 54f, 16f, p); c.drawCircle(58f, 46f, 20f, p); c.drawRoundRect(RectF(24f, 50f, 80f, 70f), 10f, 10f, p) }
        val phone = BillPicture.save(ctx, cutOut(), logo = false)
        val vals = listOf(120, 260, 90, 520, 191, 0, 180, 440, 230, 150, 610, 90, 270, 330, 200, 0, 410, 290, 350, 240, 480, 210, 340, 90, 150, 200, 75, 310, 60, 140, 90)
        val first = YearMonth.from(today).atDay(1)
        val past = vals.take(today.dayOfMonth - 1).mapIndexed { i, v -> Spend("d$i", "${first.plusDays(i.toLong())}", i + 1L, v, "Lunch", Kind.FOOD) }.filter { it.amount > 0 }
        val at = today.atTime(16, 12).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val now = listOf(Spend("a", "$today", at - 3, 160, "Notebook", Kind.STUDY), Spend("b", "$today", at - 2, 100, "Lunch", Kind.FOOD), Spend("c", "$today", at - 1, 50), Spend("e", "$today", at, 30, "Chai", Kind.FOOD))
        val bills = listOf(
            Bill("n", "Netflix", 649, false, today.plusDays(2).dayOfMonth, from = "$today", picture = red), Bill("s", "Spotify", 119, false, 5, from = "$first", picture = green),
            Bill("i", "iCloud", 199, false, 12, from = "$first", picture = blue), Bill("p", "Phone", 2499, true, today.plusDays(5).dayOfMonth, 12, 7, "$today", phone),
            Bill("l", "Laptop from the shop near the college", 3100, true, 9, 24, 24, "$today"), Bill("w", "Hostel wifi", 0 + 300, false, 1, from = "${first.plusMonths(1)}"),
        )
        val owed = listOf(Owed("1", "Aman", "Movie tickets", 450, true, "${today.minusDays(11)}"), Owed("2", "Riya", "", 1000, true, "${today.minusDays(21)}"), Owed("3", "Sameer", "Books", 600, false, "${today.minusDays(5)}"))
        return Money(past + now, bills, owed)
    }

    private fun app(dark: Boolean, m: Money, pad: Boolean = false, use: (shot: (String) -> Unit) -> Unit) {
        ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putString("theme", if (dark) "dark" else "light").commit()
        SpendStore.update(ctx) { m }
        ActivityScenario.launch<SpendActivity>(Intent(ctx, SpendActivity::class.java).putExtra(SpendWidget.PAD.name, pad)).use { s ->
            use { name ->
                // the stickers are read from their files on another thread
                repeat(12) { Thread.sleep(40); shadowOf(Looper.getMainLooper()).idle(); ui.waitForIdle() }
                s.onActivity { a -> val v = a.window.decorView; save(Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }, "spend-app-$name-${if (dark) "dark" else "light"}") }
            }
        }
    }

    private fun press(text: String) { ui.onNodeWithText(text).performClick() }
    private fun type(field: String, text: String) = ui.onNode(hasContentDescription(field)).performTextReplacement(text)

    private fun screens(dark: Boolean) {
        val text = BillPicture.text; val image = BillPicture.image
        BillPicture.text = { """{"results":[{"trackName":"Netflix","userRatingCount":50000,"artworkUrl512":"https://pics/n.jpg"}]}""" }
        BillPicture.image = { Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF111111.toInt()); Canvas(this).drawCircle(256f, 256f, 130f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE50914.toInt() }) } }
        app(dark, month()) { shot ->
            shot("1-spend")
            press("Add a note"); shot("5-line"); press("SAVE")
            ui.onNodeWithTag("${today.minusDays(1)}").performClick(); shot("2-yesterday")
            ui.onNode(hasContentDescription("Next month")).performClick(); shot("3-next-month")
            press("BILLS"); shot("6-bills")
            press("+ ADD EMI OR AUTOPAY"); type("Name", "Netflix"); type("Amount", "649"); type("Day of the month", "25")
            ui.waitUntil(5000) { ui.onAllNodes(hasText("FOUND FOR YOU")).fetchSemanticsNodes().isNotEmpty() }
            shot("7-autopay"); press("SAVE")
            press("Phone"); shot("8-emi"); press("SAVE")
            press("OWED"); shot("9-owed")
            press("+ ADD"); type("Name", "Riya"); type("Amount", "1000"); shot("10-owed-new"); press("SAVE")
        }
        app(dark, Money()) { shot -> shot("11-empty-spend"); press("BILLS"); shot("12-empty-bills"); press("OWED"); shot("13-empty-owed") }
        app(dark, Money(), pad = true) { shot -> listOf("1", "6", "0").forEach { press(it) }; press("STUDY"); shot("4-typing") }
        BillPicture.text = text; BillPicture.image = image
    }

    @Test fun appLight() = screens(dark = false)
    @Test fun appDark() = screens(dark = true)

    /** The same screens while the phone's keyboard is open (drawn as a grey block). */
    @Test
    fun withTheKeyboard() {
        val high = 640 // px: 320 dp
        fun keyboard(shot: (String) -> Unit, a: ActivityScenario<SpendActivity>, name: String) {
            a.onActivity { it.window.decorView.dispatchApplyWindowInsets(WindowInsets.Builder().setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, high)).setVisible(WindowInsets.Type.ime(), true).build()) }
            shot(name)
        }
        fun screen(m: Money, name: String, pad: Boolean = false, go: () -> Unit) {
            ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putString("theme", "light").commit()
            SpendStore.update(ctx) { m }
            ActivityScenario.launch<SpendActivity>(Intent(ctx, SpendActivity::class.java).putExtra(SpendWidget.PAD.name, pad)).use { s ->
                go()
                keyboard({ n ->
                    repeat(12) { Thread.sleep(40); shadowOf(Looper.getMainLooper()).idle(); ui.waitForIdle() }
                    s.onActivity { a ->
                        val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); val c = Canvas(b); v.draw(c)
                        c.drawRect(0f, v.height - high.toFloat(), v.width.toFloat(), v.height.toFloat(), Paint().apply { color = 0xFF9A9A9A.toInt() })
                        save(b, "spend-app-keyboard-$n")
                    }
                }, s, name)
            }
        }
        screen(Money(), "typing", pad = true) { listOf("1", "6", "0").forEach { press(it) }; ui.onNode(hasContentDescription("Note")).performClick() }
        screen(month(), "line") { press("Add a note") }
        screen(month(), "bill") { press("BILLS"); press("+ ADD EMI OR AUTOPAY"); ui.onNode(hasText("EMI") and hasClickAction()).performClick(); ui.onNode(hasContentDescription("Months in all")).performClick() }
        screen(month(), "owed") { press("OWED"); press("+ ADD"); ui.onNode(hasContentDescription("Note")).performClick() }
    }
}
