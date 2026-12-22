package com.stickerbook.app.todo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.stickerbook.app.R
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** The faces used by the widget and the Tasks app: Plus Jakarta Sans for words, DM Mono for labels. */
object TodoFonts {
    private var cache: Array<Typeface>? = null
    private fun load(c: Context): Array<Typeface> = cache ?: arrayOf(
        ResourcesCompat.getFont(c, R.font.jakarta_regular) ?: Typeface.DEFAULT,
        ResourcesCompat.getFont(c, R.font.jakarta_medium) ?: Typeface.DEFAULT,
        ResourcesCompat.getFont(c, R.font.jakarta_semibold) ?: Typeface.DEFAULT_BOLD,
        ResourcesCompat.getFont(c, R.font.dmmono_regular) ?: Typeface.MONOSPACE,
        ResourcesCompat.getFont(c, R.font.dmmono_medium) ?: Typeface.MONOSPACE,
    ).also { cache = it }

    fun regular(c: Context) = load(c)[0]
    fun medium(c: Context) = load(c)[1]
    fun semibold(c: Context) = load(c)[2]
    fun mono(c: Context) = load(c)[3]
    fun monoMedium(c: Context) = load(c)[4]
}

/** Light or dark for the widget and the Tasks app: the moodboard's own setting ("auto" follows the phone). */
fun isDark(c: Context): Boolean = when (TodoStore.theme(c)) {
    "light" -> false
    "dark" -> true
    else -> (c.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES
}

/** The colours of the "Dial" look: warm grey hardware, one red dot. */
class Pal(
    val bg: Int, val paper: Int, val ink: Int, val mut: Int, val rule: Int,
    val track: Int, val knob: Int, val red: Int, val ring: Int, val btn: Int, val btnText: Int, val dark: Boolean,
) {
    companion object {
        val LIGHT = Pal(0xFFE4E1D8.toInt(), 0xFFEFEDE6.toInt(), 0xFF26251F.toInt(), 0xFF7B786D.toInt(), 0xFFD3D0C6.toInt(),
            0xFFD3D0C6.toInt(), 0xFFF4F2EC.toInt(), 0xFFE8442A.toInt(), 0xFFD8D5CB.toInt(), 0xFF26251F.toInt(), 0xFFEFEDE6.toInt(), false)
        val DARK = Pal(0xFF2B2A26.toInt(), 0xFF34332E.toInt(), 0xFFEFEDE6.toInt(), 0xFF8F8C81.toInt(), 0xFF403E38.toInt(),
            0xFF1C1B18.toInt(), 0xFF4A4841.toInt(), 0xFFFF5A3C.toInt(), 0xFF46443D.toInt(), 0xFFEFEDE6.toInt(), 0xFF26251F.toInt(), true)
        fun of(dark: Boolean) = if (dark) DARK else LIGHT
    }
}

/**
 * The time-of-day tint: the card background drifts through the day (cool night, peach dawn, warm morning,
 * pale-blue day, amber evening, violet dusk). It is a quiet wash over the neutral grey, not a decoration.
 */
object DayTint {
    private val H = floatArrayOf(0f, 5f, 7.5f, 12f, 17f, 19.5f, 22f, 24f)
    private val C = intArrayOf(0xFF2B3A67.toInt(), 0xFFF2A07A.toInt(), 0xFFFFD68A.toInt(), 0xFF9FC7EF.toInt(), 0xFFFF8F5A.toInt(), 0xFF6A4A9C.toInt(), 0xFF2B3A67.toInt(), 0xFF2B3A67.toInt())

    fun colorAt(hour: Float): Int {
        val h = hour.coerceIn(0f, 23.99f)
        var i = 0
        while (i < H.size - 2 && h >= H[i + 1]) i++
        return ColorUtils.blendARGB(C[i], C[i + 1], ((h - H[i]) / (H[i + 1] - H[i])).coerceIn(0f, 1f))
    }
}

/** This palette with its background washed with the tint for [hour]. */
fun Pal.at(hour: Float): Pal {
    val t = DayTint.colorAt(hour)
    val k = if (dark) 0.16f else 0.18f
    return Pal(ColorUtils.blendARGB(bg, t, k), paper, ink, mut, rule, track, knob, red, ring, btn, btnText, dark)
}

/**
 * Draws the whole to-do card as one picture (a widget can't use its own fonts any other way). Everything is
 * measured in dp, and [geo] says where the rows and buttons are, so the widget can lay its invisible tap areas
 * exactly over them.
 */
object TodoArt {
    class Geo(
        val w: Float, val h: Float, val card: RectF, val wide: Boolean,
        /** the dial's square: big in the wide layout, a small one beside the title otherwise */
        val dial: RectF,
        val titleX: Float, val titleCy: Float, val titleAlign: Paint.Align, val dateCy: Float?,
        val switch: RectF?, val button: RectF?,
        val rowsLeft: Float, val rowsTop: Float, val rowH: Float, val maxRows: Int, val numbers: Boolean,
    )

    /** One line in the list: a task, or the "+N more" note when the widget is too small to show them all. */
    class Line(val task: Task?, val more: Int = 0)

    private const val PAD = 14f

    fun geo(w: Float, h: Float): Geo {
        val card = RectF(4f, 2f, w - 4f, h - 6f)
        val avail = card.height() - PAD * 2
        val x = card.left + PAD
        val y0 = card.top + PAD
        if (w >= 300f && h >= 150f) {
            val colW = if (w >= 330f) 108f else 100f
            val withButton = avail >= 200f
            val bottom = 26f + (if (withButton) 6f + 30f else 0f)
            var withDate = true
            var d = avail - bottom - (8f + 20f + 14f) - 8f
            if (d < 56f) { withDate = false; d += 14f }
            if (d >= 46f) {
                d = min(d, min(colW - 6f, 100f))
                val cx = x + colW / 2f
                val dial = RectF(cx - d / 2f, y0, cx + d / 2f, y0 + d)
                val titleCy = dial.bottom + 8f + 10f
                val sTop = card.bottom - PAD - bottom
                val switch = RectF(x, sTop, x + colW, sTop + 26f)
                val button = if (withButton) RectF(x, card.bottom - PAD - 30f, x + colW, card.bottom - PAD) else null
                val rowH = if (avail >= 230f) 40f else if (avail >= 170f) 36f else 32f
                return Geo(w, h, card, true, dial, cx, titleCy, Paint.Align.CENTER, if (withDate) titleCy + 15f else null,
                    switch, button, x + colW + 12f, y0, rowH, (avail / rowH).toInt().coerceAtLeast(0), true)
            }
        }
        val headerH = 46f
        val hcy = card.top + headerH / 2f + 1f
        // a narrow card has no room for the little dial beside the title
        val dial = if (w >= 210f) RectF(x, hcy - 15f, x + 30f, hcy + 15f) else RectF(x, hcy, x, hcy)
        val switch = if (w >= 170f) RectF(card.right - PAD - 66f, hcy - 12f, card.right - PAD, hcy + 12f) else null
        val big = h >= 200f && w >= 150f
        val button = if (big) RectF(x, card.bottom - PAD - 30f, card.right - PAD, card.bottom - PAD) else null
        val rowsTop = card.top + headerH + 4f
        val bottom = button?.let { it.top - 6f } ?: (card.bottom - 10f)
        val rowH = if (w < 190f) 29f else 32f
        val rows = ((bottom - rowsTop) / rowH).toInt().coerceAtLeast(0)
        return Geo(w, h, card, false, dial, if (dial.width() > 0f) dial.right + 9f else x, hcy - 5f, Paint.Align.LEFT, hcy + 9f,
            switch, button, x, rowsTop, rowH, rows, card.width() >= 200f)
    }

    fun lines(tasks: List<Task>, maxRows: Int): List<Line> = when {
        maxRows <= 0 -> emptyList()
        tasks.size <= maxRows -> tasks.map { Line(it) }
        maxRows == 1 -> listOf(Line(tasks.first()))
        else -> tasks.take(maxRows - 1).map { Line(it) } + Line(null, tasks.size - (maxRows - 1))
    }

    // ---- the dial -------------------------------------------------------------------------------------------

    /** The day, as a ring: night, dawn, morning, day, golden evening, dusk, night. 0 is the top (midnight). */
    private val RING_COLORS = intArrayOf(0xFF2B3A67.toInt(), 0xFFF2A07A.toInt(), 0xFFFFD68A.toInt(), 0xFF9FC7EF.toInt(), 0xFFFF8F5A.toInt(), 0xFF6A4A9C.toInt(), 0xFF2B3A67.toInt())
    private val RING_AT = floatArrayOf(0f, 80f / 360f, 130f / 360f, 180f / 360f, 250f / 360f, 310f / 360f, 1f)

    fun mono(ctx: Context, size: Float, color: Int, spacing: Float = 0f) =
        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            textSize = size; this.color = color; letterSpacing = spacing
            typeface = TodoFonts.monoMedium(ctx)
        }

    /**
     * The dial: a flat face with a progress arc for how much you've done.
     * [frac] is null for no progress ring. [big] / [small] are the centre labels.
     */
    fun drawDial(cv: Canvas, ctx: Context, cx: Float, cy: Float, d: Float, frac: Float?, big: String?, small: String?, hour: Float, p: Pal, bigScale: Float = 1f) {
        val s = d / 200f
        // a flat face with one progress arc; no day ring, no hour marks, no dot ([hour] is kept only so callers don't change)
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = maxOf(1f, 1.5f * s); color = p.rule }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.paper }
        cv.drawCircle(cx, cy, 98f * s, fill)
        cv.drawCircle(cx, cy, 98f * s, rim)
        if (frac != null) {
            val arc = RectF(cx - 80f * s, cy - 80f * s, cx + 80f * s, cy + 80f * s)
            val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 11f * s; color = p.ring }
            cv.drawArc(arc, 0f, 360f, false, track)
            if (frac > 0.002f) cv.drawArc(arc, -90f, 360f * frac.coerceAtMost(1f), false, track.apply { color = p.ink; strokeCap = Paint.Cap.ROUND })
        }
        if (big != null) {
            val bp = mono(ctx, 0.25f * d * bigScale, p.ink, -0.04f).apply { textAlign = Paint.Align.CENTER }
            val hasSmall = small != null && d >= 90f
            val by = if (hasSmall) cy - d * 0.03f else cy
            cv.drawText(big, cx, by - (bp.ascent() + bp.descent()) / 2f, bp)
            if (hasSmall && small != null) {
                val sp = mono(ctx, maxOf(8f, 0.052f * d), p.mut, 0.14f).apply { textAlign = Paint.Align.CENTER }
                cv.drawText(small, cx, cy + d * 0.17f - (sp.ascent() + sp.descent()) / 2f, sp)
            }
        }
    }

    // ---- small helpers --------------------------------------------------------------------------------------

    /** Cuts [t] to fit [width] with an ellipsis (measured directly, so it behaves the same everywhere). */
    fun fit(t: String, p: Paint, width: Float): String {
        if (p.measureText(t) <= width) return t
        var lo = 0; var hi = t.length
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (p.measureText(t.substring(0, mid).trimEnd() + "…") <= width) lo = mid else hi = mid - 1
        }
        return if (lo == 0) "" else t.substring(0, lo).trimEnd() + "…"
    }

    /** Breaks [t] on word boundaries into at most [maxLines] lines, the last one ellipsized. */
    private fun wrap(t: String, p: Paint, width: Float, maxLines: Int): List<String> {
        if (maxLines <= 1 || p.measureText(t) <= width) return listOf(fit(t, p, width))
        val words = t.split(' ').filter { it.isNotEmpty() }
        val out = ArrayList<String>()
        var start = 0
        for (line in 0 until maxLines) {
            if (start >= words.size) break
            if (line == maxLines - 1) { out.add(fit(words.subList(start, words.size).joinToString(" "), p, width)); start = words.size; break }
            var end = start + 1
            while (end < words.size && p.measureText(words.subList(start, end + 1).joinToString(" ")) <= width) end++
            out.add(fit(words.subList(start, end).joinToString(" "), p, width))
            start = end
        }
        return out
    }

    fun bestDate(skeleton: String): String {
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton)
        return java.text.SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
    }

    fun hourNow(): Float { val c = Calendar.getInstance(); return c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f }

    /** The dial's centre labels for a list: done / total for Today and Anytime, a count for Upcoming. */
    fun dialText(list: String, tasks: List<Task>): Triple<Float?, String, String> {
        val total = tasks.size
        val done = tasks.count { it.done }
        return if (list == Lists.UPCOMING) Triple(null, "%02d".format(total), "AHEAD")
        else Triple(if (total == 0) 0f else done.toFloat() / total, "$done/$total", "DONE")
    }

    // ---- the card -------------------------------------------------------------------------------------------

    /** [hour] overrides the time of day (for previews). */
    fun render(ctx: Context, w: Float, h: Float, list: String, tasks: List<Task>, dark: Boolean, hour: Float? = null): Bitmap {
        val g = geo(w, h)
        val shown = lines(tasks, g.maxRows)
        val p = Pal.of(dark).at(hour ?: hourNow())

        var s = ctx.resources.displayMetrics.density
        if (w * h * s * s > 1_300_000f) s = sqrt(1_300_000f / (w * h))
        val bw = (w * s).toInt().coerceAtLeast(1)
        val bh = (h * s).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.scale(bw / w, bh / h)

        val card = g.card
        val r = if (g.wide) 28f else 24f
        val hr = hour ?: hourNow()
        val reg = TodoFonts.regular(ctx); val med = TodoFonts.medium(ctx); val semi = TodoFonts.semibold(ctx)
        fun tp(size: Float, color: Int, tf: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            textSize = size; this.color = color; typeface = tf
        }
        fun text(t: String, x: Float, cy: Float, pt: Paint, align: Paint.Align = Paint.Align.LEFT) {
            pt.textAlign = align
            cv.drawText(t, x, cy - (pt.ascent() + pt.descent()) / 2f, pt)
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        // a soft shadow, so the card sits on the wallpaper like a small object
        cv.drawRoundRect(RectF(card.left + 3f, card.top + 4f, card.right - 3f, card.bottom + 3f), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) 0x66000000 else 0x26000000
            maskFilter = BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL)
        })
        fill.color = p.bg
        cv.drawRoundRect(card, r, r, fill)
        // the dot grid, as on the spec sheet
        cv.save()
        cv.clipPath(Path().apply { addRoundRect(card, r, r, Path.Direction.CW) })
        val dots = ArrayList<Float>()
        var yy = card.top + 8f
        while (yy < card.bottom) { var xx = card.left + 8f; while (xx < card.right) { dots.add(xx); dots.add(yy); xx += 14f }; yy += 14f }
        val dp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) 0x0DFFFFFF else 0x1F26251F; strokeWidth = 1.2f; strokeCap = Paint.Cap.ROUND }
        cv.drawPoints(dots.toFloatArray(), dp)
        cv.restore()
        stroke.color = if (dark) 0x40FFFFFF else 0x14000000; stroke.strokeWidth = 0.9f
        cv.drawRoundRect(RectF(card.left + 0.5f, card.top + 0.5f, card.right - 0.5f, card.bottom - 0.5f), r - 0.5f, r - 0.5f, stroke)

        // the dial
        val (frac, big, small) = dialText(list, tasks)
        val dl = g.dial
        if (g.wide) drawDial(cv, ctx, dl.centerX(), dl.centerY(), dl.width(), frac, big, small, hr, p)
        else if (dl.width() > 0f) drawDial(cv, ctx, dl.centerX(), dl.centerY(), dl.width(), frac ?: 0f, null, null, hr, p)

        // title and date
        val name = Lists.label(list)
        val pTitle = tp(if (g.wide) 18f else if (g.dial.width() > 0f) 16f else 15f, p.ink, semi)
        val titleMax = if (g.wide) 100f else (g.switch?.left ?: (card.right - PAD)) - g.titleX - 8f
        text(fit(name, pTitle, titleMax), g.titleX, g.titleCy, pTitle, g.titleAlign)
        g.dateCy?.let { dcy ->
            val label = if (g.wide) bestDate("EEEdMMM").uppercase() else if (frac == null) "$big AHEAD" else "$big DONE"
            val pd = mono(ctx, 9f, p.mut, 0.12f)
            text(fit(label, pd, if (g.wide) 100f else titleMax), g.titleX, dcy, pd, g.titleAlign)
        }

        // the list switch: T U A
        g.switch?.let { sw ->
            fill.color = p.track
            cv.drawRoundRect(sw, sw.height() / 2f, sw.height() / 2f, fill)
            val cell = sw.width() / 3f
            val idx = Lists.all.indexOf(list).coerceAtLeast(0)
            val knob = RectF(sw.left + cell * idx + 2.5f, sw.top + 2.5f, sw.left + cell * (idx + 1) - 2.5f, sw.bottom - 2.5f)
            fill.color = 0x26000000
            cv.drawRoundRect(RectF(knob.left, knob.top + 1f, knob.right, knob.bottom + 1f), knob.height() / 2f, knob.height() / 2f, fill)
            fill.color = p.knob
            cv.drawRoundRect(knob, knob.height() / 2f, knob.height() / 2f, fill)
            Lists.all.forEachIndexed { i, l ->
                val pt = mono(ctx, 10f, if (i == idx) p.ink else p.mut, 0.04f)
                text(Lists.label(l).take(1), sw.left + cell * i + cell / 2f, sw.centerY(), pt, Paint.Align.CENTER)
            }
        }

        // the rows
        val rightEdge = card.right - PAD
        val numW = if (g.numbers) 18f else 0f
        val checkCx = g.rowsLeft + numW + 8f
        val textX = checkCx + 8f + 9f
        val pRow = tp(13f, p.ink, med)
        val pRow2 = tp(12f, p.ink, med)
        val pDone = tp(13f, p.mut, reg).apply { isStrikeThruText = true }
        val pDone2 = tp(12f, p.mut, reg).apply { isStrikeThruText = true }
        val pMeta = mono(ctx, 8.5f, p.mut, 0.08f)
        val pNum = mono(ctx, 9f, p.mut)
        if (shown.isEmpty() && g.maxRows > 0) {
            val head = when (list) { Lists.UPCOMING -> "Nothing ahead"; Lists.ANYTIME -> "A blank page"; else -> "All clear" }
            val hint = if (g.button == null) "TAP TO ADD_" else "USE + ADD_"
            val ph = tp(15f, p.ink, semi)
            text(fit(head, ph, rightEdge - g.rowsLeft), g.rowsLeft, g.rowsTop + g.rowH / 2f + 4f, ph)
            if (g.maxRows >= 2) text(fit(hint, pMeta, rightEdge - g.rowsLeft), g.rowsLeft, g.rowsTop + g.rowH * 1.5f, pMeta)
        }
        stroke.color = p.rule; stroke.strokeWidth = 0.9f
        shown.forEachIndexed { i, ln ->
            val top = g.rowsTop + i * g.rowH
            val cy = top + g.rowH / 2f
            cv.drawLine(g.rowsLeft, top, rightEdge, top, stroke)
            val t = ln.task
            if (t == null) {
                text("+${ln.more} MORE", g.rowsLeft + numW, cy, pMeta)
                return@forEachIndexed
            }
            if (g.numbers) text("%02d".format(i + 1), g.rowsLeft, cy, pNum)
            if (t.done) {
                fill.color = p.ink
                cv.drawCircle(checkCx, cy, 8f, fill)
                val ck = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = p.paper; strokeWidth = 1.8f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
                cv.drawPath(Path().apply { moveTo(checkCx - 3.6f, cy + 0.2f); lineTo(checkCx - 1f, cy + 2.9f); lineTo(checkCx + 3.8f, cy - 2.7f) }, ck)
            } else {
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.6f; color = p.ink }
                cv.drawCircle(checkCx, cy, 7.4f, ring)
            }
            var right = rightEdge
            if (t.priority && !t.done) {
                fill.color = p.red
                cv.drawCircle(right - 3.5f, cy, 3.5f, fill)
                right -= 11f
            }
            val meta = when {
                list == Lists.UPCOMING -> TodoStore.dueLabel(t.due)?.uppercase()
                t.routine -> "ROUTINE"
                else -> null
            }
            var avail = right - textX
            if (meta != null) {
                val mw = pMeta.measureText(meta)
                if (avail - mw - 8f >= 60f) { text(meta, right, cy, pMeta, Paint.Align.RIGHT); right -= mw + 8f; avail = right - textX }
            }
            val main = if (t.done) pDone else pRow
            val small2 = if (t.done) pDone2 else pRow2
            if (g.rowH >= 36f && main.measureText(t.title) > avail) {
                val parts = wrap(t.title, small2, avail, 2)
                if (parts.size == 2) {
                    text(parts[0], textX, cy - 7.5f, small2)
                    text(parts[1], textX, cy + 7.5f, small2)
                } else text(parts[0], textX, cy, small2)
            } else text(fit(t.title, main, avail), textX, cy, main)
        }

        // the Add/Edit button: a dark pill
        g.button?.let { b ->
            fill.color = p.btn
            cv.drawRoundRect(b, b.height() / 2f, b.height() / 2f, fill)
            val pb = mono(ctx, 10f, p.btnText, 0.1f)
            text(if (g.wide) "+ ADD/EDIT" else "+ ADD / EDIT", b.centerX(), b.centerY(), pb, Paint.Align.CENTER)
        }
        return bmp
    }
}
