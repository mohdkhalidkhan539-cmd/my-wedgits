package com.stickerbook.app.todo

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Looper
import android.view.View
import com.stickerbook.app.closeScreen
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * Not a test of behaviour: draws the Tasks widget and the Tasks app to PNG files in app/build/previews,
 * so the look can be checked without a phone. Run by the "Build app" workflow when "preview" is ticked.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class PreviewTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val out = File("build/previews").apply { mkdirs() }

    private fun sample() = listOf(
        Task("1", "Design a Dribbble showcase.", done = true),
        Task("2", "Create an engaging Instagram post.", done = true),
        Task("3", "Finish the website UI enhancements.", priority = true),
        Task("4", "Coffee Time", done = true, routine = true),
        Task("5", "Talk with project stakeholders."),
        Task("6", "Stretch for ten minutes", routine = true),
        Task("7", "Book flights for the trip", list = Lists.UPCOMING, due = TodoStore.inDays(1)),
        Task("8", "Dentist appointment", list = Lists.UPCOMING, due = TodoStore.inDays(4)),
        Task("9", "Quarterly review prep", list = Lists.UPCOMING, due = TodoStore.inDays(12), priority = true),
        Task("10", "Read Deep Work", list = Lists.ANYTIME),
        Task("11", "Fix the squeaky door", list = Lists.ANYTIME, priority = true),
        Task("12", "Learn three chords on guitar", list = Lists.ANYTIME),
    )

    private fun theme(mode: String) = ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putString("theme", mode).commit()

    private fun save(b: Bitmap, name: String) {
        File(out, name).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(out, name.removeSuffix(".png") + ".jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 82, it) }
    }

    /** A soft pastel wallpaper like the one in the reference picture. */
    private fun wallpaper(c: Canvas, w: Float, h: Float, dark: Boolean) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, w, h,
            if (dark) intArrayOf(0xFF1E2140.toInt(), 0xFF3B2A4A.toInt(), 0xFF162B38.toInt()) else intArrayOf(0xFFB8C6EC.toInt(), 0xFFF2C7C0.toInt(), 0xFFC9D8F2.toInt()),
            null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        val blobs = listOf(Triple(0.2f, 0.3f, 0xFFF59E86.toInt()), Triple(0.7f, 0.2f, 0xFFF7E2A6.toInt()), Triple(0.5f, 0.75f, 0xFF9FB5F0.toInt()), Triple(0.9f, 0.8f, 0xFFE7A6D8.toInt()))
        for ((x, y, col) in blobs) {
            val a = if (dark) 0x66 else 0xAA
            p.shader = RadialGradient(w * x, h * y, w * 0.35f, (col and 0x00FFFFFF) or (a shl 24), col and 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p)
        }
    }

    /** Long and awkward tasks at the real sizes: every word of every task that is shown must be there. */
    @Test
    fun wordsAreComplete() {
        val far = "Ask the landlord about the washing machine, the hallway light, the broken letterbox and when the painters are coming back"
        val today = listOf(
            Task("1", "Call the plumber about the kitchen tap before noon", priority = true), Task("2", "Buy oranges, bread and milk on the way home"),
            Task("3", "Send Maya the photos from Sunday"), Task("4", "Stretch for ten minutes", routine = true), Task("5", "Morning walk", done = true),
        )
        val upcoming = listOf(
            Task("6", "Book flights for the trip to see everyone", list = Lists.UPCOMING, due = TodoStore.inDays(1)), Task("7", "Dentist", list = Lists.UPCOMING, due = TodoStore.inDays(4)),
            Task("8", "https://example.com/a-very-long-address-without-any-space", list = Lists.UPCOMING, due = TodoStore.inDays(12)),
        )
        val sets = listOf(Triple("a", Lists.TODAY, today), Triple("b", Lists.UPCOMING, upcoming), Triple("c", Lists.TODAY, listOf(Task("9", far, priority = true)) + today), Triple("d", Lists.TODAY, emptyList()))
        val sizes = listOf(264f to 178f, 170f to 178f, 356f to 270f, 170f to 270f, 120f to 120f)
        val d = ctx.resources.displayMetrics.density; val gap = 14f
        val sheet = Bitmap.createBitmap(((gap + sizes.sumOf { (it.first + gap).toDouble() }.toFloat()) * d).toInt(), ((gap + sets.size * (270f + gap)) * d).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet); wallpaper(c, sheet.width.toFloat(), sheet.height.toFloat(), false)
        sets.forEachIndexed { row, (_, list, tasks) ->
            var x = gap
            for ((w, h) in sizes) {
                val g = TodoArt.lay(ctx, w, h, list, tasks)
                org.junit.Assert.assertEquals(tasks.size, g.rows.size + g.more)
                if (tasks.isNotEmpty()) org.junit.Assert.assertTrue("$w x $h shows nothing", g.rows.isNotEmpty())
                g.rows.forEach { r ->
                    if (w >= 160f) org.junit.Assert.assertEquals(r.task.title.replace(" ", ""), r.words.joinToString("").replace(" ", ""))
                    org.junit.Assert.assertTrue("a task must stay above the button and the edge", r.bottom <= g.g.rowsBottom + 0.1f)
                }
                val art = TodoArt.render(ctx, w, h, list, tasks, row == 1, 9f)
                c.drawBitmap(art, null, RectF(x * d, (gap + row * (270f + gap)) * d, (x + w) * d, (gap + row * (270f + gap) + h) * d), Paint(Paint.FILTER_BITMAP_FLAG))
                x += w + gap
            }
        }
        save(sheet, "todo-words.png")
    }

    @Test
    fun widget() {
        TodoStore.save(ctx, sample())
        val all = TodoStore.load(ctx)
        val d = ctx.resources.displayMetrics.density
        val sizes = listOf(330f to 300f, 290f to 160f, 250f to 210f, 170f to 150f)
        val hours = mapOf(Lists.TODAY to 9.5f, Lists.UPCOMING to 17.6f, Lists.ANYTIME to 21.5f)
        for (dark in listOf(false, true)) {
            val gap = 16f
            val sw = gap + sizes.sumOf { (it.first + gap).toDouble() }.toFloat()
            val sh = gap + Lists.all.size * (sizes.maxOf { it.second } + gap)
            val sheet = Bitmap.createBitmap((sw * d).toInt(), (sh * d).toInt(), Bitmap.Config.ARGB_8888)
            val c = Canvas(sheet)
            wallpaper(c, sheet.width.toFloat(), sheet.height.toFloat(), dark)
            Lists.all.forEachIndexed { row, list ->
                var x = gap
                val y = gap + row * (sizes.maxOf { it.second } + gap)
                for ((w, h) in sizes) {
                    val art = TodoArt.render(ctx, w, h, list, TodoStore.shown(all, list), dark, hours[list])
                    c.drawBitmap(art, Rect(0, 0, art.width, art.height), RectF(x * d, y * d, (x + w) * d, (y + h) * d), Paint(Paint.FILTER_BITMAP_FLAG))
                    x += w + gap
                }
            }
            save(sheet, "widget-${if (dark) "dark" else "light"}.png")
        }
    }

    @Test
    fun app() {
        for (mode in listOf("light", "dark")) for (list in Lists.all) {
            theme(mode)
            TodoStore.save(ctx, sample())
            val ctrl = Robolectric.buildActivity(TodoActivity::class.java, Intent(ctx, TodoActivity::class.java).putExtra("list", list)).setup()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
            val v = ctrl.get().window.decorView
            val dm = ctx.resources.displayMetrics
            if (v.width == 0) {
                v.measure(View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.EXACTLY))
                v.layout(0, 0, dm.widthPixels, dm.heightPixels)
            }
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            save(b, "app-$mode-$list.png")
            ctrl.closeScreen()
        }
    }
}
