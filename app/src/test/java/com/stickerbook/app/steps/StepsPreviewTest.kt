package com.stickerbook.app.steps

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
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

/** Draws the Steps widget and app to files in app/build/previews (run with the other PreviewTests). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class StepsPreviewTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val out = File("build/previews").apply { mkdirs() }

    private fun save(b: Bitmap, name: String) {
        File(out, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(out, "$name.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 82, it) }
    }

    private val vals = listOf(6200, 9100, 4300, 11800, 8050, 7400, 5321)
    private val week get() = vals.mapIndexed { i, v -> StepStore.keyDaysAgo(6 - i) to v }

    @Test
    fun widget() {
        val d = ctx.resources.displayMetrics.density
        val sizes = listOf(110f to 40f, 180f to 60f, 250f to 110f, 170f to 150f, 330f to 200f)
        for (dark in listOf(false, true)) {
            val gap = 14f
            val rows = listOf<Triple<Int, StepStatus, Float>>(Triple(5321, StepStatus.OK, 10.5f), Triple(12345, StepStatus.OK, 18f), Triple(0, StepStatus.NO_PERMISSION, 9f), Triple(0, StepStatus.SETUP, 9f))
            val sw = gap + sizes.sumOf { (it.first + gap).toDouble() }.toFloat()
            val sh = gap + rows.size * (sizes.maxOf { it.second } + gap)
            val sheet = Bitmap.createBitmap((sw * d).toInt(), (sh * d).toInt(), Bitmap.Config.ARGB_8888)
            val c = Canvas(sheet)
            c.drawColor(if (dark) 0xFF1E2140.toInt() else 0xFFC9D2EC.toInt())
            rows.forEachIndexed { r, (steps, st, hr) ->
                var x = gap
                val y = gap + r * (sizes.maxOf { it.second } + gap)
                for ((w, h) in sizes) {
                    val art = StepsArt.render(ctx, w, h, steps, 8000, week, st, dark, hr)
                    c.drawBitmap(art, Rect(0, 0, art.width, art.height), RectF(x * d, y * d, (x + w) * d, (y + h) * d), Paint(Paint.FILTER_BITMAP_FLAG))
                    x += w + gap
                }
            }
            save(sheet, "steps-widget-${if (dark) "dark" else "light"}")
        }
    }

    @Test
    fun app() {
        for (mode in listOf("light", "dark")) for (setup in listOf(false, true)) {
            ctx.getSharedPreferences("look", Context.MODE_PRIVATE).edit().putString("theme", mode).commit()
            val sp = ctx.getSharedPreferences("steps", Context.MODE_PRIVATE)
            sp.edit().clear().commit()
            if (!setup) {
                val j = org.json.JSONObject()
                week.forEach { (k, v) -> j.put(k, v) }
                sp.edit().putInt("goal", 8000).putString("days", j.toString()).commit()
            }
            val ctrl = Robolectric.buildActivity(StepsActivity::class.java, Intent(ctx, StepsActivity::class.java)).setup()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
            val v = ctrl.get().window.decorView
            val dm = ctx.resources.displayMetrics
            if (v.width == 0) {
                v.measure(View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.EXACTLY))
                v.layout(0, 0, dm.widthPixels, dm.heightPixels)
            }
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            save(b, "steps-app-$mode-${if (setup) "setup" else "main"}")
            ctrl.closeScreen()
        }
    }
}
