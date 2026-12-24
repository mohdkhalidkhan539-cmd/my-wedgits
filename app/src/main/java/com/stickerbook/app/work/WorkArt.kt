package com.stickerbook.app.work

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.stickerbook.app.spend.SpendArt
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.at
import com.stickerbook.app.widget.Crisp
import java.time.LocalDate
import java.util.Locale
import kotlin.math.min

/** What the Work widget shows. [main]: this sitting while working, today on a break. [side]: today, or the week. */
class WorkView(val on: Boolean, val main: Long, val side: Long, val week: List<Long>, val today: Int, val goal: Int, val since: String?) {
    val words get() = if (on) "WORKING" else if (since != null) "ON BREAK" else "READY"

    companion object {
        fun of(w: Work, now: Long, r: WorkRules = WorkRules()): WorkView {
            val d: LocalDate = r.dayOf(now); val run = w.running
            val week = r.week(w, r.monday(d), now); val i = d.dayOfWeek.value - 1
            return if (run != null) WorkView(true, r.length(run, now), week[i], week, i, w.goal, oclock(r.minutes(run.start)))
            else WorkView(false, week[i], week.sum(), week, i, w.goal, r.breakSince(w, now)?.let { oclock(r.minutes(it)) })
        }
    }
}

/** 4:10, from minutes after midnight. */
fun oclock(min: Int): String = String.format(Locale.US, "%d:%02d", (min / 60 + 11) % 12 + 1, min % 60)

/**
 * The Work widget: the meter's glass set into the card, and one key. The large signs are a picture of their own ([digits]),
 * because they change every second and the rest doesn't.
 */
object WorkArt {
    class Geo(val card: RectF, val glass: RectF, val key: RectF, /** the large signs, without their glow */ val signs: RectF, /** where the glass is divided */ val split: Float?, val week: Boolean, val label: Boolean, val words: Boolean)

    /** Wide: the week beside the time. Narrow: under it. Low: only the time, beside the key. */
    fun geo(w: Float, h: Float): Geo {
        val card = RectF(4f, 2f, w - 4f, h - 6f)
        val cw = card.width(); val ch = card.height()
        if (ch < 104f) {
            val pad = 10f; val kw = (cw * .3f).coerceIn(54f, 110f)
            val key = RectF(card.right - pad - kw, card.centerY() - min(22f, ch / 2 - pad), card.right - pad, card.centerY() + min(22f, ch / 2 - pad))
            val g = RectF(card.left + pad, card.top + pad, key.left - 9f, card.bottom - pad)
            return Geo(card, g, key, RectF(g.left + 9f, g.top + 8f, g.right - 10f, g.bottom - 8f), null, false, false, false)
        }
        val wide = cw >= 230f; val pad = if (wide) 13f else 12f
        val kh = (ch * .24f).coerceIn(34f, 48f)
        val key = RectF(if (wide) card.right - pad - (cw * .43f).coerceIn(96f, 190f) else card.left + pad, card.bottom - pad - kh, card.right - pad, card.bottom - pad)
        val g = RectF(card.left + pad, card.top + pad, card.right - pad, key.top - 12f)
        val split = if (wide) g.left + g.width() * .596f else null
        val week = wide || g.height() >= 74f
        val under = if (!wide && week) min(g.height() * .3f, 60f) else 0f
        return Geo(card, g, key, RectF(g.left + 11f, g.top + (if (g.height() >= 56f) 25f else 8f), (split ?: g.right) - (if (wide) 16f else 12f), g.bottom - 9f - under), split, week, g.height() >= 56f, wide)
    }

    /** The space around the signs that their glow needs. */
    const val GLOW = 9f

    private fun canvas(w: Float, h: Float, s: Float): Pair<Bitmap, Canvas> {
        val b = Bitmap.createBitmap((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        return b to Canvas(b).apply { scale(b.width / w, b.height / h) }
    }

    /** Only the large signs, on nothing. */
    fun digits(ctx: Context, w: Float, h: Float, t: String, on: Boolean): Bitmap {
        val a = geo(w, h).signs
        val (b, cv) = canvas(a.width() + 2 * GLOW, a.height() + 2 * GLOW, Crisp.scale(ctx, w, h).coerceAtMost(ctx.resources.displayMetrics.density * 1.5f))
        val high = min(a.height(), a.width() / (Led.width(t, 1f) + .1f))
        Led.signs(cv, GLOW + a.width() - high * .1f, GLOW + (a.height() - high) / 2, high, t, on)
        return b
    }

    /** Everything but the large signs. */
    fun base(ctx: Context, w: Float, h: Float, v: WorkView, dark: Boolean, hour: Float = TodoArt.hourNow()): Bitmap {
        val p = Pal.of(dark).at(hour); val g = geo(w, h)
        val (bmp, cv) = canvas(w, h, Crisp.scale(ctx, w, h).coerceAtMost(ctx.resources.displayMetrics.density * 1.5f))
        card(cv, g.card, p)
        val b = g.glass
        Led.glass(cv, b, min(14f, b.height() / 3), dark, v.on) {
            val small = Led.print(ctx, 8.5f)
            if (g.label) cv.drawText(if (v.on) "TIME" else "TODAY", b.left + if (g.words) 14f else 11f, b.top + 18f, small)
            if (g.split != null) {
                val x = g.split
                cv.drawRect(x, b.top, x + 1f, b.bottom, Paint().apply { color = 0x80000000.toInt() })
                val left = x + 13f; val right = b.right - 14f; val high = min(20f, (right - left - small.measureText("TODAY") - 6f) / Led.width("10:00", 1f))
                cv.drawText(if (v.on) "TODAY" else "WEEK", left, b.top + 11f + high / 2 + 3f, small)
                Led.signs(cv, right - high * .1f, b.top + 11f, high, hours(v.side).padStart(5), v.on)
                week(cv, ctx, RectF(left - 1f, b.top + 11f + high + 10f, right + 1f, b.bottom - 8f), v, 7, true)
            } else if (g.week) week(cv, ctx, RectF(b.left + 10f, g.signs.bottom + 8f, b.right - 9f, b.bottom - 8f), v, 5, false)
        }
        if (g.words) {
            val cy = g.key.centerY(); val x = b.left + 11f
            Led.lamp(cv, x, cy, v.on, dark)
            val big = Led.print(ctx, 12.5f, p.ink, .09f); val room = g.key.left - x - 20f
            while (big.measureText(v.words) > room && big.textSize > 8f) big.textSize -= .5f
            if (v.since == null) cv.drawText(v.words, x + 12f, cy + 4.5f, big)
            else { cv.drawText(v.words, x + 12f, cy - 1.5f, big); cv.drawText("SINCE ${v.since}", x + 12f, cy + 12f, Led.print(ctx, 8.5f, p.mut)) }
        }
        key(ctx, cv, g.key, v.on, p)
        return bmp
    }

    /** The red clock on its own glass, for the live notification: hours and minutes over the day's lights. No [t]: only the lamp. */
    fun badge(ctx: Context, t: String?, today: Long, goal: Int): Bitmap {
        val side = 64f; val (bmp, cv) = canvas(side, side, ctx.resources.displayMetrics.density * 1.5f); val b = RectF(4f, 4f, side - 4f, side - 4f)
        Led.glass(cv, b, 13f, true, true) {
            if (t != null) { val high = min(22f, 45f / Led.width(t, 1f)); Led.signs(cv, side / 2 + Led.width(t, high) / 2 - high * .05f, 28f - high / 2, high, t, true) }
            else { cv.save(); cv.translate(side / 2, 28f); cv.scale(2f, 2f); Led.lamp(cv, 0f, 0f, true, true); cv.restore() }
            val lit = WorkRules().lights(today, goal, 7); for (i in 0 until 7) Led.light(cv, 11.5f + i * 6f, 46f, 4.6f, 4f, if (i < lit) 2 else 0)
        }
        return bmp
    }

    /** The week in lights, a column a day; full is the day's goal. */
    fun week(cv: Canvas, ctx: Context, a: RectF, v: WorkView, n: Int, names: Boolean) {
        val each = a.width() / 7; val below = if (names) 11f else 0f
        val step = ((a.height() - below) / n).coerceAtMost(9f); val high = step * .65f
        val top = a.bottom - below - n * step
        val r = WorkRules()
        val print = Led.print(ctx, 7.5f, spacing = 0f).apply { textAlign = Paint.Align.CENTER }
        for (d in 0..6) {
            val lit = r.lights(v.week[d], v.goal, n); val x = a.left + d * each + 2f
            for (j in 0 until n) Led.light(cv, x, top + (n - 1 - j) * step, each - 4.5f, high, if (j >= lit) 0 else if (d == v.today && v.on) 2 else 1)
            if (names) cv.drawText("MTWTFSS".substring(d, d + 1), x + (each - 4.5f) / 2, a.bottom, print.apply { color = if (d == v.today) Led.PRINT_NOW else Led.PRINT })
        }
    }

    private fun key(ctx: Context, cv: Canvas, b: RectF, on: Boolean, p: Pal) {
        val r = min(b.height() / 2, 24f)
        cv.drawRoundRect(RectF(b.left + .5f, b.top + 1.5f, b.right - .5f, b.bottom + 1.4f), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (p.dark) 0x59000000 else 0x40000000; maskFilter = BlurMaskFilter(1.8f, BlurMaskFilter.Blur.NORMAL) })
        cv.drawRoundRect(b, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (on) SpendArt.paper(p) else p.btn })
        val t = Led.print(ctx, 13f, if (on) p.ink else p.btnText, .1f); val s = if (on) "STOP" else "START"
        while (t.measureText(s) > b.width() - 12f && t.textSize > 8f) t.textSize -= .5f
        cv.drawText(s, b.centerX() - t.measureText(s) / 2 + t.textSize * .05f, b.centerY() - (t.ascent() + t.descent()) / 2, t)
    }

    /** The Dial card: soft shadow, surface, dot grid, hairline. */
    fun card(cv: Canvas, card: RectF, p: Pal) {
        val r = min(26f, card.height() / 2.4f); val a = Paint(Paint.ANTI_ALIAS_FLAG)
        cv.drawRoundRect(RectF(card.left + 3f, card.top + 4f, card.right - 3f, card.bottom + 3f), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (p.dark) 0x66000000 else 0x26000000; maskFilter = BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL) })
        cv.drawRoundRect(card, r, r, a.apply { color = p.bg })
        cv.save(); cv.clipPath(Path().apply { addRoundRect(card, r, r, Path.Direction.CW) })
        val dots = ArrayList<Float>(); var y = card.top + 8f
        while (y < card.bottom) { var x = card.left + 8f; while (x < card.right) { dots.add(x); dots.add(y); x += 14f }; y += 14f }
        cv.drawPoints(dots.toFloatArray(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (p.dark) 0x0DFFFFFF else 0x1F26251F; strokeWidth = 1.2f; strokeCap = Paint.Cap.ROUND })
        cv.restore()
        cv.drawRoundRect(RectF(card.left + .5f, card.top + .5f, card.right - .5f, card.bottom - .5f), r - .5f, r - .5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = .9f; color = if (p.dark) 0x40FFFFFF else 0x14000000 })
    }

    /** The whole widget as one picture, for the collection. */
    fun whole(ctx: Context, w: Float, h: Float, v: WorkView, dark: Boolean, hour: Float = TodoArt.hourNow()): Bitmap {
        val b = base(ctx, w, h, v, dark, hour); val d = digits(ctx, w, h, clock(v.main), v.on); val a = geo(w, h).signs; val s = b.width / w
        Canvas(b).drawBitmap(d, null, RectF((a.left - GLOW) * s, (a.top - GLOW) * s, (a.right + GLOW) * s, (a.bottom + GLOW) * s), Paint(Paint.FILTER_BITMAP_FLAG))
        return b
    }
}
