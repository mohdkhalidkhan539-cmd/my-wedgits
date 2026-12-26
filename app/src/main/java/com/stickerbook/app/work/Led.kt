package com.stickerbook.app.work

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import com.stickerbook.app.todo.TodoFonts

/** The rickshaw meter's glowing signs and lights behind dark glass, for the widget and the Work app. Sizes are in dp: the canvas is scaled. */
object Led {
    const val PRINT = 0xFFC9897C.toInt() // printing on the glass
    const val PRINT_NOW = 0xFFFFB3A4.toInt()
    private const val LEAN = -.105f // tan 6 degrees

    private val ON = mapOf('0' to "abcdef", '1' to "bc", '2' to "abged", '3' to "abgcd", '4' to "fgbc", '5' to "afgcd", '6' to "afgedc", '7' to "abc", '8' to "abcdefg", '9' to "abcdfg")
    private fun step(c: Char, h: Float) = if (c == ':') h * .3f else h * .74f

    /** How wide [t] is at height [h]. */
    fun width(t: String, h: Float): Float = t.fold(0f) { a, c -> a + step(c, h) } - h * .18f

    /** One bar of a sign, at [x]. */
    private fun bar(out: Path, k: Char, x: Float, y: Float, h: Float) {
        val w = h * .56f; val t = h * .115f; val g = h * .018f; val m = h / 2; val l = t / 2; val r = w - t / 2
        fun flat(cy: Float) {
            val a = x + t * .55f + g; val b = x + w - t * 1.05f - g
            out.moveTo(a, y + cy); out.lineTo(a + t / 2, y + cy - t / 2); out.lineTo(b, y + cy - t / 2); out.lineTo(b + t / 2, y + cy); out.lineTo(b, y + cy + t / 2); out.lineTo(a + t / 2, y + cy + t / 2); out.close()
        }
        fun up(cx: Float, y0: Float, y1: Float) {
            val a = x + cx; val p = y + y0 + g; val q = y + y1
            out.moveTo(a, p); out.lineTo(a + t / 2, p + t / 2); out.lineTo(a + t / 2, q - t / 2 - g); out.lineTo(a, q - g); out.lineTo(a - t / 2, q - t / 2 - g); out.lineTo(a - t / 2, p + t / 2); out.close()
        }
        when (k) { 'a' -> flat(l); 'd' -> flat(h - l); 'g' -> flat(m); 'f' -> up(l, l, m); 'e' -> up(l, m, h - l); 'b' -> up(r, l, m); 'c' -> up(r, m, h - l) }
    }

    private fun fill(color: Int, alpha: Float, blur: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; this.alpha = (alpha * 255).toInt(); if (blur > 0) maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
    }

    /** [t] with its right edge at [right]. Bars that are off show faintly; a space is a sign that is all off. */
    fun signs(cv: Canvas, right: Float, top: Float, h: Float, t: String, lit: Boolean) {
        val on = Path(); val off = Path()
        var x = right - width(t, h)
        for (c in t) {
            if (c == ':') { val q = h * .062f; for (k in floatArrayOf(.31f, .69f)) on.addCircle(x + h * .02f + q, top + h * k, q, Path.Direction.CW) }
            else for (k in "abcdefg") bar(if (ON[c]?.contains(k) == true) on else off, k, x, top, h)
            x += step(c, h)
        }
        cv.save()
        cv.translate(h * .1f, 0f); cv.translate(right, top); cv.skew(LEAN, 0f); cv.translate(-right, -top)
        cv.drawPath(off, fill(0xFFFF3A20.toInt(), .075f))
        if (lit) glow(cv, h / 41f) { cv.drawPath(on, it) } else cv.drawPath(on, fill(0xFFFF3A20.toInt(), .5f))
        cv.restore()
    }

    private fun glow(cv: Canvas, k: Float, draw: (Paint) -> Unit) {
        val far = (8.5f * k).coerceIn(4f, 10f); val near = (2.5f * k).coerceIn(1.4f, 3f)
        draw(fill(0xFFFF1E08.toInt(), .75f, far)); draw(fill(0xFFFF2A12.toInt(), .9f, near)); draw(fill(0xFFFF4A30.toInt(), 1f)); draw(fill(0xFFFFB09C.toInt(), .35f, near))
    }

    /** A small flat light. [level]: 0 off, 1 on, 2 bright. */
    fun light(cv: Canvas, x: Float, y: Float, w: Float, h: Float, level: Int) {
        val b = RectF(x, y, x + w, y + h)
        if (level == 2) cv.drawRoundRect(b, 1f, 1f, fill(0xFFFF2A12.toInt(), .8f, 2.4f))
        cv.drawRoundRect(b, 1f, 1f, if (level == 2) fill(0xFFFF4A30.toInt(), 1f) else fill(0xFFFF3A20.toInt(), if (level == 1) .5f else .1f))
    }

    fun print(c: Context, size: Float, color: Int = PRINT, spacing: Float = .12f) =
        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { textSize = size; this.color = color; typeface = TodoFonts.monoMedium(c); letterSpacing = spacing }

    /** The dark glass set into the card; [inside] is drawn behind its shine. [warm]: the lights are on. */
    fun glass(cv: Canvas, b: RectF, r: Float, dark: Boolean, warm: Boolean, inside: () -> Unit) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun edge(l: Float, t: Float, rr: Float, bt: Float, more: Float, color: Int) = cv.drawRoundRect(RectF(b.left - l, b.top - t, b.right + rr, b.bottom + bt), r + more, r + more, p.apply { this.color = color })
        edge(2f, 2.5f, 2f, 1.5f, 2f, if (dark) 0xFF121110.toInt() else 0xFFB9B5A9.toInt())
        edge(2f, .5f, 2f, 3.5f, 2f, if (dark) 0xFF35332E.toInt() else Color.WHITE)
        edge(1.5f, 1.5f, 1.5f, 1.5f, 1.5f, 0xFF0B0A09.toInt())
        cv.save()
        cv.clipPath(Path().apply { addRoundRect(b, r, r, Path.Direction.CW) })
        fun wash(s: Shader) = cv.drawRect(b, Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply { shader = s })
        wash(LinearGradient(0f, b.top, 0f, b.bottom, intArrayOf(0xFF170605.toInt(), 0xFF240907.toInt(), 0xFF1A0605.toInt()), null, Shader.TileMode.CLAMP))
        if (warm) {
            cv.save(); cv.translate(b.centerX(), b.centerY()); cv.scale(b.width() * .6f, b.height() * .6f)
            cv.drawCircle(0f, 0f, 1f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply { shader = RadialGradient(0f, 0f, 1f, 0x33FF2A12, 0x00FF2A12, Shader.TileMode.CLAMP) })
            cv.restore()
        }
        inside()
        cv.drawRect(b.left, b.top, b.right, b.top + 5f, fill(Color.BLACK, .4f, 2.5f))
        // the shine's edge runs from corner to corner like the drawing: a wash along the diagonal of the glass' own box
        cv.save(); cv.translate(b.left, b.top); cv.scale(b.width(), b.height())
        cv.drawRect(0f, 0f, 1f, 1f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            shader = LinearGradient(0f, 0f, 1f, 1f, intArrayOf(0x2BFFFFFF, 0x0DFFFFFF, 0x00FFFFFF, 0x00FFFFFF), floatArrayOf(0f, .38f, .385f, 1f), Shader.TileMode.CLAMP)
        })
        cv.restore()
        cv.restore()
    }

    /** The lamp beside the words. */
    fun lamp(cv: Canvas, x: Float, y: Float, on: Boolean, dark: Boolean) {
        if (on) cv.drawCircle(x, y, 7f, fill(0xFFE8442A.toInt(), .5f, 3f))
        cv.drawCircle(x, y, 4f, fill(if (on) 0xFFFF4A30.toInt() else if (dark) 0xFF151412.toInt() else 0xFF4A2A24.toInt(), 1f))
        cv.drawCircle(x - 1.1f, y - 1.2f, 1.1f, fill(Color.WHITE, if (on) .75f else .3f))
    }
}
