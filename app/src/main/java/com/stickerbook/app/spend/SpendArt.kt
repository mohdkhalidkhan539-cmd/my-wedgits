package com.stickerbook.app.spend

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.text.TextPaint
import androidx.core.graphics.ColorUtils
import com.stickerbook.app.R
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.TodoFonts
import com.stickerbook.app.todo.at
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.min

/** DM Mono has no ₹, so that one sign comes from the sans. Used by the widget and the Spend app. */
object SpendFonts {
    private var cache: Typeface? = null
    private fun family(c: Context, id: Int) = FontFamily.Builder(Font.Builder(c.resources, id).build()).build()
    fun mono(c: Context): Typeface = cache ?: Typeface.CustomFallbackBuilder(family(c, R.font.dmmono_medium))
        .addCustomFallback(family(c, R.font.jakarta_medium)).setSystemFallback("sans-serif").build().also { cache = it }
}

/** What the Spend widget shows. */
class SpendView(val today: Int, val month: Int, val undo: Tap?) {
    companion object {
        fun of(m: Money, now: Long, today: LocalDate) =
            SpendView(Rules.dayTotal(m.spends, today), Rules.monthTotal(m.spends, YearMonth.from(today)), Rules.undoable(m, now, today))
    }
}

/** The Spend widget as one picture in the Dial look: what today cost, and keys that add to it. */
object SpendArt {
    private const val PAD = 14f

    /** Keys and tiles are a touch lighter than the board, also in the dark and at any hour. */
    fun paper(p: Pal): Int = if (p.dark) ColorUtils.blendARGB(p.bg, 0xFFFFFFFF.toInt(), 0.08f) else p.paper

    /** A key that adds [amount]; 0 is the ink one, for any other amount. */
    class Key(val box: RectF, val amount: Int)

    class Geo(
        val card: RectF, val keys: List<Key>,
        /** where UNDO is, and whether it stands at the right end of that place */
        val undo: RectF, val undoRight: Boolean,
        /** the words: their left and right edge, the middle of TODAY and of the amount, the amount's largest size */
        val x: Float, val right: Float, val labelCy: Float, val cy: Float, val size: Float,
        /** the middle of the month's line, if there is room for one */
        val monthCy: Float?,
    ) {
        /** too low for UNDO to have a place of its own: it takes TODAY's */
        val strip get() = !undoRight && undo.top < labelCy
    }

    /** Wide: the words beside a block of keys. Narrow: the keys under the words. Low: one strip. */
    fun geo(w: Float, h: Float): Geo {
        val card = RectF(4f, 2f, w - 4f, h - 6f)
        val x = card.left + PAD; val right = card.right - PAD
        val top = card.top + PAD; val bottom = card.bottom - PAD
        val cw = card.width(); val ch = card.height()
        /** the four amounts and the ink key, filling [a] */
        fun block(a: RectF, gap: Float): List<Key> {
            val kw = (a.width() - gap) / 2f; val kh = (a.height() - 2 * gap) / 3f
            fun row(i: Int) = a.top + i * (kh + gap)
            return listOf(10, 20, 50, 100).mapIndexed { i, n -> (a.left + (i % 2) * (kw + gap)).let { l -> Key(RectF(l, row(i / 2), l + kw, row(i / 2) + kh), n) } } +
                Key(RectF(a.left, row(2), a.right, row(2) + kh), 0)
        }
        if (ch < 104f) {
            val kh = min(ch - 20f, 44f); val gap = 8f
            val room = right - x - (cw * 0.34f).coerceIn(56f, 104f) - 10f
            val n = ((room + gap) / (44f + gap)).toInt().coerceIn(1, 5)
            // the ink key always, then as many amounts as fit, the handiest first
            val amounts = listOf(20, 50, 100, 10).take(n - 1).sorted() + 0
            val kw = min((room + gap) / n - gap, 64f)
            val first = right - n * kw - (n - 1) * gap
            val keys = amounts.mapIndexed { i, a -> (first + i * (kw + gap)).let { l -> Key(RectF(l, card.centerY() - kh / 2f, l + kw, card.centerY() + kh / 2f), a) } }
            val block = 9f + 5f + 24f
            return Geo(card, keys, RectF(card.left + 2f, card.top + 2f, first - 6f, card.top + 2f + min(34f, ch / 2f)), false,
                x, first - 10f, card.centerY() - block / 2f + 4.5f, card.centerY() + block / 2f - 12f, 24f, null)
        }
        if (cw >= 230f) {
            val kw = ((right - x) * 0.506f).coerceIn(112f, 210f)
            val left = right - kw
            val mid = (top + bottom) / 2f
            val size = if (ch >= 200f) 48f else 40f
            val block = size + 8f + 10f
            return Geo(card, block(RectF(left, top, right, bottom), if (kw < 140f) 8f else 10f), RectF(card.left + 2f, card.bottom - 42f, left - 6f, card.bottom - 2f), false,
                x, left - 12f, top + 5f, mid - block / 2f + size / 2f, size, mid + block / 2f - 5f)
        }
        val tall = ch >= 196f
        val kh = if (ch >= 140f) 44f else 36f
        val keysTop = bottom - (if (tall) 3 * kh + 16f else kh)
        val keys = if (tall) block(RectF(x, keysTop, right, bottom), 8f) else {
            val ink = if (cw >= 130f) 52f else 36f
            listOf(Key(RectF(x, keysTop, right - ink - 8f, bottom), 20), Key(RectF(right - ink, keysTop, right, bottom), 0))
        }
        val room = keysTop - (top + 10f)
        val month = tall && room >= 72f
        val size = min(40f, room - 12f - if (month) 16f else 0f)
        val block = size + if (month) 16f else 0f
        val start = top + 10f + (room - block) / 2f
        return Geo(card, keys, RectF(card.centerX(), card.top + 2f, card.right - 2f, card.top + 2f + min(38f, keysTop - card.top - 4f)), true,
            x, right, top + 5f, start + size / 2f, size, if (month) start + size + 6f + 5f else null)
    }

    private fun tp(size: Float, color: Int, tf: Typeface, spacing: Float = 0f) =
        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { textSize = size; this.color = color; typeface = tf; letterSpacing = spacing }

    /** [hour] overrides the time of day (for previews). */
    fun render(ctx: Context, w: Float, h: Float, v: SpendView, dark: Boolean, hour: Float? = null): Bitmap {
        val p = Pal.of(dark).at(hour ?: TodoArt.hourNow())
        val g = geo(w, h)
        val s = com.stickerbook.app.widget.Crisp.scale(ctx, w, h)
        val bw = (w * s).toInt().coerceAtLeast(1); val bh = (h * s).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.scale(bw / w, bh / h)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)

        // the card: soft shadow, surface, dot grid, hairline
        val card = g.card; val r = min(26f, card.height() / 2.4f)
        cv.drawRoundRect(RectF(card.left + 3f, card.top + 4f, card.right - 3f, card.bottom + 3f), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) 0x66000000 else 0x26000000; maskFilter = BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL)
        })
        cv.drawRoundRect(card, r, r, fill.apply { color = p.bg })
        cv.save()
        cv.clipPath(Path().apply { addRoundRect(card, r, r, Path.Direction.CW) })
        val dots = ArrayList<Float>()
        var yy = card.top + 8f
        while (yy < card.bottom) { var xx = card.left + 8f; while (xx < card.right) { dots.add(xx); dots.add(yy); xx += 14f }; yy += 14f }
        cv.drawPoints(dots.toFloatArray(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) 0x0DFFFFFF else 0x1F26251F; strokeWidth = 1.2f; strokeCap = Paint.Cap.ROUND })
        cv.restore()
        cv.drawRoundRect(RectF(card.left + 0.5f, card.top + 0.5f, card.right - 0.5f, card.bottom - 0.5f), r - 0.5f, r - 0.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.9f; color = if (dark) 0x40FFFFFF else 0x14000000 })

        val mono = SpendFonts.mono(ctx)
        /** smaller words before cut words */
        fun shrunk(t: String, size: Float, least: Float, color: Int, room: Float): TextPaint {
            val pt = tp(size, color, mono, 0.11f)
            while (pt.textSize > least && pt.measureText(t) > room) pt.textSize -= 0.5f
            return pt
        }
        fun text(t: String, x: Float, cy: Float, pt: Paint) = cv.drawText(t, x, cy - (pt.ascent() + pt.descent()) / 2f, pt)

        // the amount, with a smaller ₹
        val n = rupees(v.today).drop(1)
        val num = tp(g.size, p.ink, TodoFonts.semibold(ctx), -0.02f); val sign = tp(g.size * 0.62f, p.mut, TodoFonts.semibold(ctx))
        fun wide() = sign.measureText("₹") + 2f + num.measureText(n)
        while (wide() > g.right - g.x && num.textSize > 12f) { num.textSize -= 0.5f; sign.textSize = num.textSize * 0.62f }
        val base = g.cy + num.textSize * 0.355f // the middle of the figures, not of the line
        cv.drawText("₹", g.x, base, sign)
        cv.drawText(n, g.x + sign.measureText("₹") + 2f, base, num)

        g.monthCy?.let { cy -> "MONTH ${rupees(v.month)}".let { t -> text(t, g.x, cy, shrunk(t, 10f, 7.5f, p.mut, g.right - g.x)) } }

        for (k in g.keys) {
            val b = k.box; val kr = min(b.height() / 2f, 24f); val ink = k.amount == 0
            cv.drawRoundRect(RectF(b.left + 0.5f, b.top + 1.5f, b.right - 0.5f, b.bottom + 1.2f), kr, kr, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (dark) 0x59000000 else 0x33000000; maskFilter = BlurMaskFilter(1.6f, BlurMaskFilter.Blur.NORMAL)
            })
            cv.drawRoundRect(b, kr, kr, fill.apply { color = if (ink) p.btn else paper(p) })
            val words = !ink || b.width() >= 100f
            val t = if (!ink) "+${k.amount}" else if (words) "OTHER AMOUNT" else "+"
            val pt = tp(if (!words) 20f else if (b.height() > 56f) 16f else 13f, if (ink) p.btnText else p.ink, mono)
            while (pt.measureText(t) > b.width() - 14f && pt.textSize > 9f) pt.textSize -= 0.5f
            text(t, b.centerX() - pt.measureText(t) / 2f, b.centerY(), pt)
        }

        val today = tp(if (g.strip) 9f else 10f, p.mut, mono, 0.11f)
        var left = g.right // where UNDO begins, if it is on TODAY's line
        v.undo?.let { u ->
            val top = g.undoRight || g.strip
            val t = if (top) rupees(u.amount) else "UNDO ${rupees(u.amount)}"
            val pt = shrunk(t, 10f, 7.5f, p.ink, (if (g.undoRight) g.undo.width() - PAD else g.right - g.x) - 15f)
            val cy = if (top) g.labelCy else card.bottom - PAD - 5f
            val x = if (g.undoRight) g.right - pt.measureText(t) - 15f else g.x
            arrow(cv, x, cy, 11f, p.ink)
            text(t, x + 15f, cy, pt)
            if (top) left = x - 6f
        }
        if (g.x + today.measureText("TODAY") <= left) text("TODAY", g.x, g.labelCy, today)
        return bmp
    }

    /** The turn-back arrow beside UNDO, [d] across. */
    private fun arrow(cv: Canvas, left: Float, cy: Float, d: Float, color: Int) {
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = 2.5f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        cv.save()
        cv.translate(left, cy - d / 2f); cv.scale(d / 24f, d / 24f)
        cv.drawPath(Path().apply {
            moveTo(1f, 4f); lineTo(1f, 10f); lineTo(7f, 10f)
            moveTo(1f, 10f); lineTo(5.64f, 5.64f); arcTo(RectF(3f, 3f, 21f, 21f), 225f, 295f)
        }, line)
        cv.restore()
    }
}
