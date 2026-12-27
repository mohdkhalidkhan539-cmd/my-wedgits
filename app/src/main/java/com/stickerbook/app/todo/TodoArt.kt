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
        val LIGHT = Pal(0xFFE4E1D8.toInt(), 0xFFEFEDE6.toInt(), 0xFF26251F.toInt(), 0xFF5F5C52.toInt(), 0xFFD3D0C6.toInt(),
            0xFFD3D0C6.toInt(), 0xFFF4F2EC.toInt(), 0xFFE8442A.toInt(), 0xFFD8D5CB.toInt(), 0xFF26251F.toInt(), 0xFFEFEDE6.toInt(), false)
        /** Real black. What lies on it is only just lighter, and stays warm. */
        val DARK = Pal(0xFF000000.toInt(), 0xFF141311.toInt(), 0xFFEFEDE6.toInt(), 0xFFA8A59A.toInt(), 0xFF2B2A26.toInt(),
            0xFF211F1C.toInt(), 0xFF403E38.toInt(), 0xFFFF5A3C.toInt(), 0xFF35332E.toInt(), 0xFFEFEDE6.toInt(), 0xFF141311.toInt(), true)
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

/** This palette with its background washed with the tint for [hour]. Black stays black. */
fun Pal.at(hour: Float): Pal =
    if (dark) this else Pal(ColorUtils.blendARGB(bg, DayTint.colorAt(hour), 0.18f), paper, ink, mut, rule, track, knob, red, ring, btn, btnText, dark)

/**
 * Draws the whole to-do card as one picture (a widget can't use its own fonts any other way). Everything is
 * measured in dp, and [lay] says where the rows and buttons are, so the widget can lay its invisible tap areas
 * exactly over them.
 */
object TodoArt {
    class Geo(
        val w: Float, val h: Float, val card: RectF, val wide: Boolean,
        /** the dial's square: big in the wide layout, a small one beside the title otherwise */
        val dial: RectF,
        val titleX: Float, val titleCy: Float, val titleAlign: Paint.Align, val dateCy: Float?,
        val switch: RectF?, val button: RectF?,
        val rowsLeft: Float, val rowsTop: Float, val rowsBottom: Float, val numbers: Boolean,
    )

    /** One task: its words in full, line by line, and its due date (or ROUTINE) on the last line or on one of its own. */
    class Row(val task: Task, val top: Float, val bottom: Float, val wordsTop: Float, val words: List<String>, val meta: String?, val metaBelow: Boolean, val more: List<More> = emptyList(), val picture: RectF? = null)

    /** A step (or, with step -1, the note) written out under its task when the widget has the room. */
    class More(val step: Int, val words: List<String>, val top: Float, val bottom: Float)

    /** What is drawn where: the fixed parts ([g]), the tasks that fit, and how many didn't. */
    class Lay(val g: Geo, val rows: List<Row>, val more: Int, val size: Float) { val lineH get() = size * LINE }

    private const val PAD = 14f
    private const val LINE = 1.2f
    private const val GAP = 5f // the least space above and below a task's words
    private const val SPREAD = 14f // the most extra height a task gets when there is room to spare
    private const val TICK = 6.5f // the circle's radius
    private const val META_H = 11f
    private const val MORE_H = 17f
    private const val PIC = 30f
    private const val SMALLER = 1.5f // how much smaller steps and notes are than the task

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
                return Geo(w, h, card, true, dial, cx, titleCy, Paint.Align.CENTER, if (withDate) titleCy + 15f else null,
                    switch, button, x + colW + 12f, y0, card.bottom - PAD, true)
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
        return Geo(w, h, card, false, dial, if (dial.width() > 0f) dial.right + 9f else x, hcy - 5f, Paint.Align.LEFT, hcy + 9f,
            switch, button, x, rowsTop, bottom, card.width() >= 200f)
    }

    private fun textX(g: Geo) = g.rowsLeft + (if (g.numbers) 18f else 0f) + 2 * TICK + 8f

    /** Places the tasks: every one that is shown is shown in full, and together they fill the height evenly. */
    fun lay(ctx: Context, w: Float, h: Float, list: String, tasks: List<Task>, pics: Set<String> = emptySet()): Lay {
        val g = geo(w, h)
        val right = g.card.right - PAD
        val pm = mono(ctx, 8.5f, 0, 0.08f)
        val room = g.rowsBottom - g.rowsTop

        fun words(size: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { textSize = size; typeface = TodoFonts.medium(ctx) }
        /** [t] as a row at [y]; [open]: with its steps and its note written out instead of counted. */
        fun row(t: Task, y: Float, size: Float, open: Boolean): Row {
            val lineH = size * LINE; val pt = words(size)
            val pic = t.id in pics && w >= 200f
            val width = right - textX(g) - (if (t.priority && !t.done) 11f else 0f) - (if (pic) PIC + 7f else 0f)
            val words = wrap(t.title, pt, width)
            val marks = listOfNotNull(TodoStore.whenLabel(t, list), if (t.steps.isNotEmpty() && !open) "${t.stepsDone}/${t.steps.size}" else null, if (t.note.isNotBlank() && !open) "NOTE" else null)
            val bell = if (t.remind != Remind.NO && !t.done) BELL else 0f
            // a date is worth a line of its own, ROUTINE isn't
            var meta = (marks + listOfNotNull(if (t.routine && list != Lists.UPCOMING) "ROUTINE" else null)).joinToString(" · ").ifEmpty { null }
            fun fits(m: String) = pt.measureText(words.last()) + 8f + pm.measureText(m) + bell <= width
            if (meta != null && !fits(meta)) meta = marks.joinToString(" · ").ifEmpty { null }
            val below = meta != null && !fits(meta)
            var end = y + 2 * GAP + words.size * lineH + if (below) META_H else 0f
            val more = ArrayList<More>()
            if (open) {
                val ps = words(size - SMALLER); val lh = (size - SMALLER) * LINE; var at = end - GAP + 2f
                fun add(step: Int, text: String, room: Float) { val l = wrap(text, ps, room); more += More(step, l, at, at + l.size * lh + 5f); at += l.size * lh + 5f }
                if (t.note.isNotBlank()) add(-1, t.note.trim(), width)
                t.steps.forEachIndexed { k, s -> add(k, s.text, width - 15f) }
                end = at + GAP - 2f
            }
            if (pic) end = maxOf(end, y + PIC + 8f)
            return Row(t, y, end, y + GAP, words, meta, below, more, if (pic) RectF(right - PIC, y + 4f, right, y + 4f + PIC) else null)
        }
        fun rows(size: Float): List<Row> {
            val out = ArrayList<Row>()
            var y = 0f
            for (t in tasks) {
                var r = row(t, y, size, false)
                if (r.bottom > room) {
                    if (out.isNotEmpty()) break
                    // one task longer than the whole widget: only then is it cut
                    val lineH = size * LINE; val extra = 2 * GAP + if (r.metaBelow) META_H else 0f
                    val n = ((room - extra) / lineH).toInt().coerceAtLeast(1)
                    val width = right - textX(g) - (if (t.priority && !t.done) 11f else 0f) - (if (r.picture != null) PIC + 7f else 0f)
                    val words = if (r.words.size > n) r.words.take(n - 1) + fit(r.words.drop(n - 1).joinToString(" "), words(size), width) else r.words
                    r = Row(t, 0f, minOf(room, extra + words.size * lineH), GAP, words, r.meta, r.metaBelow, picture = r.picture?.takeIf { it.bottom <= room })
                }
                out.add(r)
                y = r.bottom
            }
            return out
        }
        var size = 13f
        var rows = rows(size)
        // smaller words before cut words
        while (size > 10f && rows.firstOrNull()?.let { it.words.last().endsWith("…") && !it.task.title.endsWith("…") } == true) { size -= 0.75f; rows = rows(size) }
        // the wide card has no caption for "+N MORE": it goes under the tasks
        if (g.wide) while (rows.size in 2 until tasks.size && rows.last().bottom + MORE_H > room) rows = rows.dropLast(1)
        val more = tasks.size - rows.size
        fun free() = room - (rows.lastOrNull()?.bottom ?: 0f) - if (g.wide && more > 0) MORE_H else 0f
        // room to spare: steps and notes are written out, the first task's first
        for (i in rows.indices) {
            val r = rows[i]; val t = r.task
            if (t.done || t.steps.isEmpty() && t.note.isBlank() || r.words.last().endsWith("…") && !t.title.endsWith("…")) continue
            val open = row(t, r.top, size, true); val grows = open.bottom - r.bottom
            if (grows <= free()) rows = rows.mapIndexed { k, x -> if (k == i) open else if (k > i) x.down(grows) else x }
        }
        val each = if (rows.isEmpty()) 0f else (free() / rows.size).coerceIn(0f, SPREAD)
        return Lay(g, rows.mapIndexed { i, r ->
            val by = g.rowsTop + each * i
            Row(r.task, r.top + by, r.bottom + by + each, r.wordsTop + by + each / 2f, r.words, r.meta, r.metaBelow, r.more.map { More(it.step, it.words, it.top + by + each / 2f, it.bottom + by + each / 2f) }, r.picture?.let { RectF(it.left, it.top + by + each / 2f, it.right, it.bottom + by + each / 2f) })
        }, more, size)
    }

    private fun Row.down(d: Float) = Row(task, top + d, bottom + d, wordsTop + d, words, meta, metaBelow, more, picture?.let { RectF(it.left, it.top + d, it.right, it.bottom + d) })

    /** A little bell, [BELL] wide with the air behind it: this one reminds you. */
    const val BELL = 11f
    fun drawBell(cv: Canvas, x: Float, cy: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        cv.drawPath(Path().apply { moveTo(x + .4f, cy + 2.4f); lineTo(x + 7.6f, cy + 2.4f); lineTo(x + 6.6f, cy + 1f); lineTo(x + 6.6f, cy - 1.2f); cubicTo(x + 6.6f, cy - 5f, x + 1.4f, cy - 5f, x + 1.4f, cy - 1.2f); lineTo(x + 1.4f, cy + 1f); close() }, p)
        cv.drawCircle(x + 4f, cy + 3.4f, 1.1f, p)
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
    fun render(ctx: Context, w: Float, h: Float, list: String, tasks: List<Task>, dark: Boolean, hour: Float? = null, pics: Set<String> = emptySet(), picture: (Task) -> Bitmap? = { null }): Bitmap {
        val l = lay(ctx, w, h, list, tasks, pics)
        val g = l.g
        val p = Pal.of(dark).at(hour ?: hourNow())

        val s = com.stickerbook.app.widget.Crisp.scale(ctx, w, h)
        val bw = (w * s).toInt().coerceAtLeast(1)
        val bh = (h * s).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.scale(bw / w, bh / h)

        val card = g.card
        val r = if (g.wide) 28f else 24f
        val hr = hour ?: hourNow()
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
        val dp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) 0x1CFFFFFF else 0x1F26251F; strokeWidth = 1.2f; strokeCap = Paint.Cap.ROUND }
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
        while (pTitle.textSize > 11f && pTitle.measureText(name) > titleMax) pTitle.textSize -= 0.5f // smaller, not cut
        text(fit(name, pTitle, titleMax), g.titleX, g.titleCy, pTitle, g.titleAlign)
        g.dateCy?.let { dcy ->
            val pd = mono(ctx, 9f, p.mut, 0.12f)
            val count = if (frac == null) "$big AHEAD" else "$big DONE"
            // the tasks that didn't fit are counted here, so the note doesn't take a task's place
            val label = if (g.wide) bestDate("EEEdMMM").uppercase() else if (l.more == 0) count
            else listOf("$count  +${l.more} MORE", "$big  +${l.more} MORE", "+${l.more} MORE", "+${l.more}").firstOrNull { pd.measureText(it) <= titleMax } ?: "+${l.more}"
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

        // the tasks
        val rightEdge = card.right - PAD
        val checkCx = g.rowsLeft + (if (g.numbers) 18f else 0f) + TICK
        val textX = textX(g)
        val pRow = tp(l.size, p.ink, med)
        val pDone = tp(l.size, p.mut, med).apply { isStrikeThruText = true }
        val pMeta = mono(ctx, 8.5f, p.mut, 0.08f)
        val pNum = mono(ctx, 9f, p.mut)
        if (tasks.isEmpty()) {
            val head = when (list) { Lists.UPCOMING -> "Nothing ahead"; Lists.ANYTIME -> "A blank page"; else -> "All clear" }
            val hint = if (g.button == null) "TAP TO ADD_" else "USE + ADD_"
            val ph = tp(15f, p.ink, semi)
            text(fit(head, ph, rightEdge - g.rowsLeft), g.rowsLeft, g.rowsTop + 18f, ph)
            if (g.rowsBottom - g.rowsTop >= 44f) text(fit(hint, pMeta, rightEdge - g.rowsLeft), g.rowsLeft, g.rowsTop + 37f, pMeta)
        }
        stroke.color = p.rule; stroke.strokeWidth = 0.9f
        l.rows.forEachIndexed { i, row ->
            val t = row.task
            cv.drawLine(g.rowsLeft, row.top, rightEdge, row.top, stroke)
            // number, circle and red dot are level with the first line of words
            var cy = row.wordsTop + l.lineH / 2f
            if (g.numbers) text("%02d".format(i + 1), g.rowsLeft, cy, pNum)
            if (t.done) {
                fill.color = p.ink
                cv.drawCircle(checkCx, cy, TICK, fill)
                val ck = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = p.paper; strokeWidth = 1.5f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
                cv.drawPath(Path().apply { moveTo(checkCx - 2.9f, cy + 0.2f); lineTo(checkCx - 0.8f, cy + 2.3f); lineTo(checkCx + 3.1f, cy - 2.2f) }, ck)
            } else {
                cv.drawCircle(checkCx, cy, TICK - 0.75f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f; color = p.ink })
            }
            var right = rightEdge
            row.picture?.let { at ->
                picture(t)?.let { b ->
                    // filled to its edges, from the top where a card or a face usually begins
                    val z = maxOf(at.width() / b.width, at.height() / b.height); val m = android.graphics.Matrix().apply { setScale(z, z); postTranslate(at.centerX() - b.width * z / 2, at.top) }
                    cv.drawRoundRect(at, 7f, 7f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = android.graphics.BitmapShader(b, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }; alpha = if (t.done) 110 else 255 })
                }
                right = at.left - 7f
            }
            if (t.priority && !t.done) {
                fill.color = p.red
                cv.drawCircle(right - 3.5f, cy, 3.5f, fill)
                right -= 11f
            }
            row.words.forEach { text(it, textX, cy, if (t.done) pDone else pRow); cy += l.lineH }
            row.meta?.let { m ->
                val bell = t.remind != Remind.NO && !t.done; val my = if (row.metaBelow) cy - l.lineH / 2f + META_H / 2f else cy - l.lineH
                val mx = if (row.metaBelow) textX + (if (bell) BELL else 0f) else right - pMeta.measureText(m)
                if (bell) drawBell(cv, mx - BELL, my, p.mut)
                text(m, mx, my, pMeta)
            }
            if (row.more.isNotEmpty()) {
                val pStep = tp(l.size - SMALLER, p.ink, med); val pGone = tp(l.size - SMALLER, p.mut, med).apply { isStrikeThruText = true }; val pNote = tp(l.size - SMALLER, p.mut, med); val lh = (l.size - SMALLER) * LINE
                for (m in row.more) {
                    var y = m.top + 2.5f + lh / 2; val done = m.step >= 0 && t.steps[m.step].done
                    if (m.step >= 0) if (done) { fill.color = p.mut; cv.drawCircle(textX + 4.5f, y, 4f, fill) } else cv.drawCircle(textX + 4.5f, y, 3.6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f; color = p.ink })
                    m.words.forEach { text(it, textX + if (m.step >= 0) 15f else 0f, y, if (m.step < 0) pNote else if (done) pGone else pStep); y += lh }
                }
            }
        }
        if (g.wide && l.more > 0) l.rows.lastOrNull()?.let { last ->
            cv.drawLine(g.rowsLeft, last.bottom, rightEdge, last.bottom, stroke)
            text("+${l.more} MORE", g.rowsLeft, last.bottom + MORE_H / 2f + 1f, pMeta)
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
