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
import kotlin.math.sin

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
 * Draws the whole to-do card as one picture (a widget can't use its own fonts any other way), words first: a thin line
 * for how much is done, each task in full on as many lines as it needs with a small circle on the right, and the list's
 * name and slider at the bottom. Everything is measured in dp, and [lay] says where the rows and keys are, so the widget
 * can lay its invisible tap areas exactly over them.
 */
object TodoArt {
    /** One task: its words line by line, and its due date (or ROUTINE), after the last words or on a line of its own. */
    class Row(val task: Task, val top: Float, val bottom: Float, val words: List<String>, val meta: String?, val metaBelow: Boolean)

    class Lay(
        val card: RectF, val left: Float, val right: Float, val bar: RectF, val rows: List<Row>, val more: Int,
        val size: Float, val lineH: Float, val listTop: Float, val footCy: Float, val switch: RectF?, val button: RectF?,
    )

    private const val PAD = 14f
    private const val GAP = 4.5f // above and below a task's words
    private const val TICK = 5f // the circle's radius
    private const val META_H = 11f

    fun lay(ctx: Context, w: Float, h: Float, list: String, tasks: List<Task>): Lay {
        val card = RectF(4f, 2f, w - 4f, h - 6f)
        val left = card.left + PAD; val right = card.right - PAD
        val bar = RectF(left, card.top + 12f, right, card.top + 15f)
        val tall = h >= 200f
        // the add key: beside the slider if there is room, else a strip of its own; on a low widget the whole card is the key
        val strip = if (tall && w < 230f) RectF(left, card.bottom - 12f - 28f, right, card.bottom - 12f) else null
        val footCy = (strip?.let { it.top - 5f } ?: (card.bottom - 9f)) - 10f
        val switch = if (w >= 150f) RectF(right - 61f, footCy - 10f, right, footCy + 10f) else null
        val button = strip ?: if (tall && switch != null) RectF(switch.left - 8f - 54f, footCy - 10f, switch.left - 8f, footCy + 10f) else null
        val listTop = bar.bottom + 4f; val room = footCy - 12f - listTop
        val width = right - left - 2 * TICK - 9f
        val pm = mono(ctx, 8.5f, 0, 0.08f)

        fun rows(size: Float, lineH: Float): List<Row> {
            val pt = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { textSize = size; typeface = TodoFonts.medium(ctx) }
            val out = ArrayList<Row>()
            var y = listTop
            for (t in tasks) {
                var words = wrap(t.title, pt, width)
                val due = if (list == Lists.UPCOMING) TodoStore.dueLabel(t.due)?.uppercase() else null
                var meta = due ?: if (t.routine && list != Lists.UPCOMING) "ROUTINE" else null
                val beside = meta != null && pt.measureText(words.last()) + 8f + pm.measureText(meta) <= width
                if (!beside && due == null) meta = null // a date is always worth a line, ROUTINE isn't
                val below = meta != null && !beside
                fun height() = 2 * GAP + words.size * lineH + if (below) META_H else 0f
                if (y + height() > listTop + room) {
                    if (out.isNotEmpty()) break
                    // one task longer than the whole widget: only then is it cut
                    val n = ((room - 2 * GAP - if (below) META_H else 0f) / lineH).toInt().coerceAtLeast(1)
                    if (words.size > n) words = words.take(n - 1) + fit(words.drop(n - 1).joinToString(" "), pt, width)
                }
                out.add(Row(t, y, y + height(), words, meta, below))
                y = out.last().bottom
            }
            return out
        }
        var size = if (w >= 300f) 13.4f else 12.2f
        var rows = rows(size, size * 1.2f)
        // smaller words before cut words
        while (size > 10f && rows.firstOrNull()?.let { it.words.last().endsWith("…") && !it.task.title.endsWith("…") } == true) { size -= 0.8f; rows = rows(size, size * 1.2f) }
        return Lay(card, left, right, bar, rows, tasks.size - rows.size, size, size * 1.2f, listTop, footCy, switch, button)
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

    /** Breaks [t] into as many lines as it needs, between words; only a word wider than a line is split. */
    fun wrap(t: String, p: Paint, width: Float): List<String> {
        val out = ArrayList<String>()
        var line = ""
        for (word in t.split(' ', '\n').filter { it.isNotEmpty() }) {
            val joined = if (line.isEmpty()) word else "$line $word"
            if (p.measureText(joined) <= width) { line = joined; continue }
            if (line.isNotEmpty()) out.add(line)
            var rest = word
            while (p.measureText(rest) > width && rest.length > 1) {
                var n = p.breakText(rest, true, width, null).coerceIn(1, rest.length - 1)
                if (n > 1 && Character.isHighSurrogate(rest[n - 1])) n-- // never half an emoji
                out.add(rest.substring(0, n)); rest = rest.substring(n)
            }
            line = rest
        }
        if (line.isNotEmpty() || out.isEmpty()) out.add(line)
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
        val g = lay(ctx, w, h, list, tasks)
        val p = Pal.of(dark).at(hour ?: hourNow())

        val s = com.stickerbook.app.widget.Crisp.scale(ctx, w, h)
        val bw = (w * s).toInt().coerceAtLeast(1)
        val bh = (h * s).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.scale(bw / w, bh / h)

        val card = g.card
        val r = 24f
        val med = TodoFonts.medium(ctx); val semi = TodoFonts.semibold(ctx)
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

        // how much is done, as a line
        val done = dialText(list, tasks).first // none for Upcoming
        val frac = done ?: 0f
        fill.color = p.rule
        if (done != null) cv.drawRoundRect(g.bar, 1.5f, 1.5f, fill)
        if (frac > 0f) { fill.color = p.ink; cv.drawRoundRect(RectF(g.bar.left, g.bar.top, g.bar.left + maxOf(3f, g.bar.width() * frac), g.bar.bottom), 1.5f, 1.5f, fill) }

        // the list's name, and how many tasks didn't fit; shorter words when it's narrow, never cut ones
        val pName = mono(ctx, 9f, p.ink, 0.1f); val pMore = mono(ctx, 9f, p.mut, 0.1f)
        val room = (listOfNotNull(g.button?.takeIf { it.bottom < g.footCy + 12f }?.left, g.switch?.left, g.right + 8f).min()) - 8f - g.left
        val name = Lists.label(list).uppercase()
        val names = listOf(name, if (list == Lists.UPCOMING) "AHEAD" else name, "")
        val mores = if (g.more > 0) listOf("+${g.more} MORE", "+${g.more}") else listOf("")
        fun wide(n: String, m: String) = (if (n.isEmpty()) 0f else pName.measureText(n) + 5f) + pMore.measureText(m)
        val (nm, mr) = names.flatMap { n -> mores.map { n to it } }.firstOrNull { wide(it.first, it.second) <= room } ?: ("" to mores.last())
        text(nm, g.left, g.footCy, pName)
        text(mr, g.left + wide(nm, ""), g.footCy, pMore)

        // the list switch: T U A
        g.switch?.let { sw ->
            fill.color = p.track
            cv.drawRoundRect(sw, sw.height() / 2f, sw.height() / 2f, fill)
            val cell = sw.width() / 3f
            val idx = Lists.all.indexOf(list).coerceAtLeast(0)
            val knob = RectF(sw.left + cell * idx + 2f, sw.top + 2f, sw.left + cell * (idx + 1) - 2f, sw.bottom - 2f)
            fill.color = 0x26000000
            cv.drawRoundRect(RectF(knob.left, knob.top + 1f, knob.right, knob.bottom + 1f), knob.height() / 2f, knob.height() / 2f, fill)
            fill.color = p.knob
            cv.drawRoundRect(knob, knob.height() / 2f, knob.height() / 2f, fill)
            Lists.all.forEachIndexed { i, l ->
                val pt = mono(ctx, 9f, if (i == idx) p.ink else p.mut, 0.04f)
                text(Lists.label(l).take(1), sw.left + cell * i + cell / 2f, sw.centerY(), pt, Paint.Align.CENTER)
            }
        }

        // the tasks
        val pRow = tp(g.size, p.ink, med)
        val pDone = tp(g.size, p.mut, med).apply { isStrikeThruText = true }
        val pMeta = mono(ctx, 8.5f, p.mut, 0.08f)
        if (tasks.isEmpty()) {
            val head = when (list) { Lists.UPCOMING -> "Nothing ahead"; Lists.ANYTIME -> "A blank page"; else -> "All clear" }
            val hint = if (g.button == null) "TAP TO ADD_" else "USE + ADD_"
            text(head, g.left, g.listTop + 14f, tp(15f, p.ink, semi))
            if (g.listTop + 36f < g.footCy - 10f) text(hint, g.left, g.listTop + 31f, pMeta)
        }
        stroke.color = p.rule; stroke.strokeWidth = 0.9f
        val cx = g.right - TICK
        g.rows.forEachIndexed { i, row ->
            val t = row.task
            if (i > 0) cv.drawLine(g.left, row.top, g.right, row.top, stroke)
            val pt = if (t.done) pDone else pRow
            var cy = row.top + GAP + g.lineH / 2f
            // the circle, level with the first line. Red: a priority.
            if (t.done) {
                fill.color = p.ink
                cv.drawCircle(cx, cy, TICK, fill)
                cv.drawPath(Path().apply { moveTo(cx - 2.2f, cy + 0.1f); lineTo(cx - 0.6f, cy + 1.8f); lineTo(cx + 2.4f, cy - 1.7f) },
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = p.paper; strokeWidth = 1.2f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND })
            } else {
                if (t.priority) { fill.color = ColorUtils.setAlphaComponent(p.red, 0x2E); cv.drawCircle(cx, cy, TICK, fill) }
                cv.drawCircle(cx, cy, TICK - 0.7f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.4f; color = if (t.priority) p.red else p.ink })
            }
            row.words.forEach { text(it, g.left, cy, pt); cy += g.lineH }
            row.meta?.let { m -> if (row.metaBelow) text(m, g.left, cy - g.lineH / 2f + META_H / 2f, pMeta) else text(m, g.left + pt.measureText(row.words.last()) + 8f, cy - g.lineH, pMeta) }
        }

        // the Add/Edit button: a dark pill
        g.button?.let { b ->
            fill.color = p.btn
            cv.drawRoundRect(b, b.height() / 2f, b.height() / 2f, fill)
            val pb = mono(ctx, if (b.width() < 80f) 9f else 10f, p.btnText, 0.1f)
            text(if (b.width() < 80f) "+ ADD" else "+ ADD / EDIT", b.centerX(), b.centerY(), pb, Paint.Align.CENTER)
        }
        return bmp
    }
}
