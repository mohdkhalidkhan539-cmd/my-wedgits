package com.stickerbook.app.steps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.text.TextPaint
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.at
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.TodoFonts
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

/** The Steps widget, drawn as one picture in the Dial look (see DESIGN.md). Works from 2 x 1 cells upward. */
object StepsArt {
    private const val PAD = 14f

    fun fmt(n: Int): String = NumberFormat.getIntegerInstance().format(n)

    fun hint(s: StepStatus) = when (s) {
        StepStatus.SETUP -> "TAP TO SET UP_"
        StepStatus.NO_PERMISSION -> "TAP TO ALLOW_"
        StepStatus.NO_SENSOR -> "NO STEP SENSOR"
        StepStatus.OK -> ""
    }

    /** True when the widget is too short for more than a dial and a number. */
    fun isCompact(h: Float) = (h - 8f) < 80f

    fun render(
        ctx: Context, w: Float, h: Float, steps: Int, goal: Int, week: List<Pair<String, Int>>,
        status: StepStatus, dark: Boolean, hour: Float? = null,
    ): Bitmap {
        com.stickerbook.app.widget.Small.of(w, h)?.let { return com.stickerbook.app.widget.SmallArt.steps(ctx, w, h, it, steps, goal, status, dark, hour ?: TodoArt.hourNow()) }
        val p = Pal.of(dark).at(hour ?: TodoArt.hourNow())
        val s = com.stickerbook.app.widget.Crisp.scale(ctx, w, h)
        val bw = (w * s).toInt().coerceAtLeast(1); val bh = (h * s).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.scale(bw / w, bh / h)

        val card = RectF(4f, 2f, w - 4f, h - 6f)
        val cw = card.width(); val ch = card.height()
        val compact = isCompact(h)
        val wide = !compact && cw >= 215f && ch >= 90f
        val r = if (compact) 18f else 26f
        val hr = hour ?: TodoArt.hourNow()
        val ok = status == StepStatus.OK && goal > 0
        val frac = if (ok) (steps.toFloat() / goal).coerceIn(0f, 1f) else 0f
        val pct = if (ok) (steps * 100L / goal).toInt() else 0

        fun tp(size: Float, color: Int, tf: android.graphics.Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            textSize = size; this.color = color; typeface = tf
        }
        fun text(t: String, x: Float, cy: Float, pt: Paint, align: Paint.Align = Paint.Align.LEFT) {
            pt.textAlign = align
            cv.drawText(t, x, cy - (pt.ascent() + pt.descent()) / 2f, pt)
        }
        val semi = TodoFonts.semibold(ctx)
        fun mono(size: Float, color: Int, spacing: Float = 0.1f) = TodoArt.mono(ctx, size, color, spacing)
        /** a number that shrinks until it fits [avail] */
        fun fitted(t: String, start: Float, avail: Float, color: Int): TextPaint {
            val pt = tp(start, color, semi)
            while (pt.measureText(t) > avail && pt.textSize > 9f) pt.textSize -= 0.5f
            return pt
        }

        // the card: surface, dot grid, hairline, soft shadow
        cv.drawRoundRect(RectF(card.left + 3f, card.top + 4f, card.right - 3f, card.bottom + 3f), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) 0x66000000 else 0x26000000; maskFilter = BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL)
        })
        cv.drawRoundRect(card, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.bg })
        cv.save()
        cv.clipPath(Path().apply { addRoundRect(card, r, r, Path.Direction.CW) })
        val dots = ArrayList<Float>()
        var yy = card.top + 8f
        while (yy < card.bottom) { var xx = card.left + 8f; while (xx < card.right) { dots.add(xx); dots.add(yy); xx += 14f }; yy += 14f }
        cv.drawPoints(dots.toFloatArray(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) 0x1CFFFFFF else 0x1F26251F; strokeWidth = 1.2f; strokeCap = Paint.Cap.ROUND })
        cv.restore()
        cv.drawRoundRect(RectF(card.left + 0.5f, card.top + 0.5f, card.right - 0.5f, card.bottom - 0.5f), r - 0.5f, r - 0.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.9f; color = if (dark) 0x40FFFFFF else 0x14000000 })

        val numText = if (status == StepStatus.OK) fmt(steps) else "Steps"
        val capText = when {
            status != StepStatus.OK -> hint(status)
            goal > 0 -> "OF ${fmt(goal)}"
            else -> ""
        }

        when {
            compact -> {
                val d = (ch - 8f).coerceIn(22f, 56f)
                val cx = card.left + 8f + d / 2f
                TodoArt.drawDial(cv, ctx, cx, card.centerY(), d, frac, null, null, hr, p)
                val x = cx + d / 2f + 9f
                val walker = ok && cw >= 150f
                val px = 1.6f
                val avail = card.right - 8f - x - (if (walker) PixelWalker.width(px) + 8f else 0f)
                if (walker) PixelWalker.draw(cv, card.right - 8f - PixelWalker.width(px), card.centerY() - PixelWalker.height(px) / 2f - 1f, px, steps, p.ink)
                val numP = fitted(numText, min(ch * 0.46f, 26f), avail, p.ink)
                val capP = mono(8.5f, p.mut, 0.08f)
                val capShown = TodoArt.fit(capText, capP, avail)
                val total = numP.textSize + 3f + 8.5f
                val top = card.centerY() - total / 2f
                text(numText, x, top + numP.textSize / 2f, numP)
                text(capShown, x, top + numP.textSize + 3f + 4.25f, capP)
            }
            wide -> {
                val d = min(ch - 2 * PAD, 110f)
                val cx = card.left + PAD + d / 2f
                val dialCy = card.centerY()
                TodoArt.drawDial(cv, ctx, cx, dialCy, d, frac, if (ok && d >= 64f) "$pct%" else null, null, hr, p)
                val x = cx + d / 2f + 16f
                val walker = ok
                val px = 2.2f
                val avail = card.right - PAD - x - (if (walker) PixelWalker.width(px) + 8f else 0f)
                if (walker) {
                    val wx = card.right - PAD - PixelWalker.width(px); val wy = card.top + PAD + 2f
                    PixelWalker.draw(cv, wx, wy, px, steps, p.ink)
                    PixelWalker.ground(cv, wx - px * 2, wy + PixelWalker.height(px) + px, PixelWalker.width(px) + px * 4, px * 0.8f, p.mut)
                }
                val bars = ok && ch >= 160f && week.isNotEmpty()
                val numP = fitted(numText, 34f, avail, p.ink)
                val blockH = 10f + 8f + numP.textSize + 8f + 10f
                val top = if (bars) card.top + PAD + 2f else card.centerY() - blockH / 2f
                text("STEPS · TODAY", x, top + 5f, mono(9f, p.mut, 0.12f))
                text(numText, x, top + 10f + 8f + numP.textSize / 2f, numP)
                val goalLine = if (ok) "GOAL ${fmt(goal)} · $pct%" else capText
                text(TodoArt.fit(goalLine, mono(9f, p.mut, 0.1f), card.right - PAD - x), x, top + 10f + 8f + numP.textSize + 8f + 5f, mono(9f, p.mut, 0.1f))
                if (bars) drawBars(cv, ctx, RectF(x, card.bottom - PAD - 52f, card.right - PAD, card.bottom - PAD), week, goal, p)
            }
            else -> {
                val labelH = if (ch >= 104f) 14f else 0f
                val d = min(cw - 2 * PAD, ch - 2 * PAD - 22f - labelH).coerceAtLeast(40f)
                val cx = card.centerX()
                TodoArt.drawDial(cv, ctx, cx, card.top + PAD + d / 2f, d, frac, if (ok && d >= 64f) "$pct%" else null, null, hr, p)
                if (ok && cw - d > 70f) PixelWalker.draw(cv, card.right - PAD - PixelWalker.width(1.6f), card.top + PAD, 1.6f, steps, p.ink)
                val numP = fitted(numText, 20f, cw - 2 * PAD, p.ink)
                val ny = card.top + PAD + d + 6f + numP.textSize / 2f
                text(numText, cx, ny, numP, Paint.Align.CENTER)
                if (labelH > 0f) text(TodoArt.fit(capText, mono(8.5f, p.mut, 0.08f), cw - 2 * PAD), cx, ny + numP.textSize / 2f + 9f, mono(8.5f, p.mut, 0.08f), Paint.Align.CENTER)
            }
        }
        return bmp
    }

    /** Seven bars, oldest to today: today is red, a day that reached the goal is ink, the rest are muted. Day letters under them. */
    private fun drawBars(cv: Canvas, ctx: Context, box: RectF, week: List<Pair<String, Int>>, goal: Int, p: Pal) {
        val n = week.size
        val gap = 6f
        val bw = (box.width() - gap * (n - 1)) / n
        val letters = 12f
        val maxV = maxOf(goal, week.maxOf { it.second }, 1).toFloat()
        val area = box.height() - letters
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val letterP = TodoArt.mono(ctx, 8f, p.mut, 0f)
        val df = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        week.forEachIndexed { i, (day, v) ->
            val x = box.left + i * (bw + gap)
            val hgt = (v / maxV * area).coerceAtLeast(2.5f)
            fill.color = when { i == n - 1 -> p.red; v >= goal -> p.ink; else -> p.ring }
            cv.drawRoundRect(RectF(x, box.top + area - hgt, x + bw, box.top + area), 2.5f, 2.5f, fill)
            val ch = runCatching { SimpleDateFormat("EEEEE", Locale.getDefault()).format(df.parse(day) ?: Date()).uppercase().take(1) }.getOrDefault("")
            letterP.color = if (i == n - 1) p.ink else p.mut
            letterP.textAlign = Paint.Align.CENTER
            cv.drawText(ch, x + bw / 2f, box.bottom - 1f, letterP)
        }
        // the goal line
        val gy = box.top + area - goal / maxV * area
        cv.drawLine(box.left, gy, box.right, gy, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.mut; strokeWidth = 0.8f; pathEffect = android.graphics.DashPathEffect(floatArrayOf(2f, 3f), 0f) })
    }
}
