package com.stickerbook.app.film

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.stickerbook.app.R
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.TodoFonts
import com.stickerbook.app.todo.at
import com.stickerbook.app.widget.Crisp
import com.stickerbook.app.work.WorkArt
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** One frame to draw: the day of the month beside it, and its photo once that is loaded. */
class Cell(val number: Int, val frame: Frame, val photo: Bitmap?)

/**
 * The film can and its film, in millimetres of the real thing: the canvas is scaled. The light, the shadows and the metal were rendered
 * once (docs/superpowers/specs/one-frame/lay.py) as see-through pictures; the label, the printing and the photos are drawn flat under them.
 * Along the film a place is counted from the middle of the can; [CELL] mm further is one day later.
 */
object FilmArt {
    const val CELL = 38f
    /** where the film comes out of the can */
    const val LIP = 18.6f
    private const val WIDE = 35f
    private const val HOLE = 4.75f
    private const val BASE = 0xFF1C1310.toInt()
    private const val AMBER = 0xFFF2A23C.toInt()
    const val DARK_FRAME = 0xFF070504.toInt()
    private const val BAND = 0xFF1D1B18.toInt()
    private const val INK = 0xFF231D10.toInt()
    private const val PLUS = 0xFFE8442A.toInt()

    /** Every month has its own label, January first. */
    private val LABEL = intArrayOf(0x8F88B5, 0xC77A8B, 0x76A868, 0xD8C95A, 0x4A93A8, 0xDD8466, 0x5B8F86, 0xD98A3D, 0x7D9BB8, 0xA8563F, 0x8C9A5B, 0xFFC124).map { it or 0xFF000000.toInt() }
    fun label(m: YearMonth): Int = LABEL[m.monthValue - 1]
    fun short(m: YearMonth): String = m.format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)).uppercase()

    /** "December" */
    fun month(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH))

    // ---- the rendered layers ----
    /** A can with its film lying to the right, or hanging down. [lx], [ly]: where the lamp was, 165 above the table, from the middle of the can. */
    private class Scene(val can: Int, val canAt: RectF, val ground: Int, val groundAt: RectF, val sheen: Int, val from: Float, val to: Float, val lx: Float, val ly: Float)
    private val LYING = Scene(R.drawable.film_can, RectF(-16.6f, -28.4f, 22.4f, 28.6f), R.drawable.film_ground, RectF(-23.6f, -53.4f, 132.4f, 54.6f), R.drawable.film_sheen, 18f, 131.8f, -37.5f, -89f)
    private val HANGING = Scene(R.drawable.roll_can, RectF(-29.6f, -18f, 30.4f, 22f), R.drawable.roll_ground, RectF(-36.6f, -38f, 39.4f, 146f), R.drawable.roll_sheen, 18f, 145f, -79f, -43.1f)

    private val kept = HashMap<Int, Bitmap>()
    private fun pic(c: Context, id: Int): Bitmap = synchronized(kept) { kept.getOrPut(id) { BitmapFactory.decodeResource(c.resources, id, BitmapFactory.Options().apply { inScaled = false }) } }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /** Words of [size] with their left, middle or right at [x], standing on [y]. Type this small is only placed well when it is set larger and shrunk. */
    private fun words(cv: Canvas, s: String, x: Float, y: Float, size: Float, face: Typeface, color: Int, side: Paint.Align = Paint.Align.LEFT, spacing: Float = 0f, squeeze: Float = 1f): Float {
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { textSize = size * 16; typeface = face; this.color = color; letterSpacing = spacing / size; textAlign = side }
        cv.save(); cv.translate(x, y); cv.scale(squeeze / 16, 1f / 16); cv.drawText(s, 0f, 0f, p); cv.restore()
        return p.measureText(s) / 16 * squeeze
    }

    // ---- the film ----
    /** A hole as light falls through it, with a soft edge. */
    private val spot: Bitmap by lazy {
        Bitmap.createBitmap(64, 80, Bitmap.Config.ARGB_8888).also { Canvas(it).drawRoundRect(RectF(12.2f, 12f, 51.8f, 68f), 9f, 9f, fill(-1).apply { maskFilter = BlurMaskFilter(7f, BlurMaskFilter.Blur.NORMAL) }) } // 20 a mm
    }
    /** How high above the table the film is, [u] along it. */
    private fun height(u: Float): Float { val t = max(0f, u - 18f); return .5f + 3.6f * exp(-(t / 16) * (t / 16)) + .6f * (1 - cos(t / 19)) * (1 - exp(-t / 20)) }

    private fun holes(from: Float, to: Float, at: Float, each: (Float, Float) -> Unit) {
        var u = at - .8f + floor((from - at) / HOLE) * HOLE
        while (u < to) { if (u + 1.98f > from) { each(u, 2.01f); each(u, 30.2f) }; u += HOLE }
    }

    /**
     * The can lying on its table with the film coming out of it: call with the middle of the can at 0,0. Today's frame begins [at] along the
     * film, [cell] gives the day so many frames before today, and the film stops at [end]. [hang]: it hangs down, else it lies to the right.
     */
    fun roll(cv: Canvas, c: Context, hang: Boolean, at: Float, end: Float, day: LocalDate, cell: (Int) -> Cell?) {
        val s = if (hang) HANGING else LYING
        shadows(cv, c, s, hang, at, end)
        cv.save()
        if (hang) { cv.rotate(90f); cv.translate(0f, -WIDE / 2) } else cv.translate(0f, -WIDE / 2)
        val film = Path().apply { fillType = Path.FillType.EVEN_ODD; addRect(15f, 0f, end, WIDE, Path.Direction.CW); holes(15f, end, at - 1) { u, v -> if (u + 1.98f < end) addRoundRect(RectF(u, v, u + 1.98f, v + 2.8f), .46f, .46f, Path.Direction.CW) } }
        cv.drawPath(film, fill(BASE))
        cv.save(); strip(cv, c, hang, at, end, cell); cv.restore()
        val b = pic(c, s.sheen); val w = b.width.toFloat(); val h = b.height.toFloat()
        cv.drawPath(film, Paint(smooth).apply { shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply {
            setPolyToPoly(floatArrayOf(0f, 0f, w, 0f, 0f, h), 0, if (hang) floatArrayOf(s.from, WIDE, s.from, 0f, s.to, WIDE) else floatArrayOf(s.from, 0f, s.to, 0f, s.from, WIDE), 0, 3)
        }) } })
        cv.restore()
        label(cv, c, hang, day)
        cv.drawBitmap(pic(c, s.can), null, s.canAt, smooth)
    }

    private fun shadows(cv: Canvas, c: Context, s: Scene, hang: Boolean, at: Float, end: Float) {
        val g = s.groundAt; val out = Paint(smooth).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
        cv.saveLayer(g, null)
        cv.drawBitmap(pic(c, s.ground), null, g, smooth)
        if (hang && end + 4 < g.bottom) { // no film, no shadow
            cv.drawRect(g.left, end + .4f, g.right, g.bottom, Paint(out).apply { shader = LinearGradient(0f, end + .4f, 0f, end + 4f, 0, -1, Shader.TileMode.CLAMP) })
        }
        holes(LIP, min(end, if (hang) g.bottom else g.right), at - 1) { u, v ->
            val z = height(u); val x = if (hang) WIDE / 2 - v - 1.4f else u + .99f; val y = if (hang) u + .99f else v - WIDE / 2 + 1.4f
            val x1 = x + (x - s.lx) / 165 * z; val y1 = y + (y - s.ly) / 165 * z
            val r = RectF(-1.6f, -2f, 1.6f, 2f); cv.save(); cv.translate(x1, y1); if (hang) cv.rotate(90f); cv.drawBitmap(spot, null, r, out); cv.restore()
        }
        cv.restore()
    }

    /** The frames and the printing between the can and [end]; along is to the right here. */
    private fun strip(cv: Canvas, c: Context, hang: Boolean, at: Float, end: Float, cell: (Int) -> Cell?, from: Float = 15f) {
        val mono = TodoFonts.monoMedium(c)
        cv.clipRect(from, 0f, end, WIDE)
        for (i in max(0, floor((at - end) / CELL).toInt())..floor((at + CELL - from) / CELL).toInt()) {
            val x = at - i * CELL
            val e = cell(i)
            words(cv, "STICKERBOOK  SAFETY FILM", x + 1.5f, 1.25f, 1.17f, mono, AMBER, spacing = .083f)
            if (e == null) continue
            words(cv, "${e.number}", x + .67f, WIDE - .33f, 1.75f, mono, AMBER)
            words(cv, "${e.number}A", x + 21.1f, WIDE - .33f, 1.58f, mono, AMBER)
            cv.drawPath(Path().apply { moveTo(x + 19.5f, WIDE - 1.45f); lineTo(x + 20.5f, WIDE - .9f); lineTo(x + 19.5f, WIDE - .35f); close() }, fill(AMBER))
            for (k in 0 until 13) cv.drawRect(x + 11.5f + k * .29f, WIDE - 1.42f, x + 11.5f + k * .29f + (k * 7 % 3 + 2) / 24f, WIDE - .33f, fill(AMBER))
            val f = RectF(x, 5.5f, x + 36f, 29.5f)
            if (!hang) frame(cv, e, f, .58f) else { cv.save(); cv.translate(f.centerX(), f.centerY()); cv.rotate(-90f); frame(cv, e, RectF(-12f, -18f, 12f, 18f), .58f); cv.restore() }
        }
    }

    /** What is on one frame, upright. [plus]: how large the red plus is, by the frame's short side. */
    fun frame(cv: Canvas, e: Cell, r: RectF, round: Float, plus: Float = .19f) {
        val b = e.photo
        if (e.frame == Frame.TAKEN && b != null) photo(cv, b, r, round)
        else if (e.frame == Frame.EMPTY) {
            cv.drawRoundRect(r, round, round, fill(-1).apply { shader = RadialGradient(r.centerX(), r.centerY(), max(r.width(), r.height()) * .7f, 0xFFFDF6E6.toInt(), 0xFFEFDCB6.toInt(), Shader.TileMode.CLAMP) })
            plus(cv, r.centerX(), r.centerY(), min(r.width(), r.height()) * plus)
        } else cv.drawRoundRect(r, round, round, fill(if (e.frame == Frame.TAKEN) 0xFF3A302A.toInt() else DARK_FRAME))
    }

    fun photo(cv: Canvas, b: Bitmap, r: RectF, round: Float) {
        val k = FilmRules.crop(b.width, b.height, r.width() / r.height())
        cv.drawRoundRect(r, round, round, Paint(smooth).apply { shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setRectToRect(RectF(k.left.toFloat(), k.top.toFloat(), k.right.toFloat(), k.bottom.toFloat()), r, Matrix.ScaleToFit.FILL) }) } })
    }

    fun plus(cv: Canvas, x: Float, y: Float, r: Float) {
        cv.drawCircle(x, y, r, fill(PLUS))
        val l = fill(-1).apply { style = Paint.Style.STROKE; strokeWidth = r * .17f; strokeCap = Paint.Cap.ROUND }
        cv.drawLine(x - r * .42f, y, x + r * .42f, y, l); cv.drawLine(x, y - r * .42f, x, y + r * .42f, l)
    }

    /** A length of film running by, seen from straight above: [at] is where the frame of cell 0 begins, higher cells come before it. */
    fun run(cv: Canvas, c: Context, at: Float, from: Float, to: Float, cell: (Int) -> Cell?) {
        cv.save(); cv.rotate(90f); cv.translate(0f, -WIDE / 2)
        val film = Path().apply { fillType = Path.FillType.EVEN_ODD; addRect(from, 0f, to, WIDE, Path.Direction.CW); holes(from, to, at - 1) { u, v -> addRoundRect(RectF(u, v, u + 1.98f, v + 2.8f), .46f, .46f, Path.Direction.CW) } }
        cv.drawRect(from, -1.2f, to, WIDE - .8f, fill(0x59000000).apply { maskFilter = BlurMaskFilter(1.6f, BlurMaskFilter.Blur.NORMAL) })
        cv.drawPath(film, fill(BASE)); cv.save(); strip(cv, c, true, at, to, cell, from); cv.restore()
        cv.drawPath(film, fill(-1).apply { shader = LinearGradient(0f, 0f, 0f, WIDE, intArrayOf(0x08FFFFFF, 0x1CFFFFFF, 0x05FFFFFF), null, Shader.TileMode.CLAMP) })
        cv.restore()
    }

    // ---- the label ----
    /** The date on the can. Lying on its side (above a hanging film) it reads along the can. */
    private fun label(cv: Canvas, c: Context, side: Boolean, day: LocalDate) {
        val m = YearMonth.from(day)
        if (!side) { upright(cv, c, m, day.dayOfMonth); return }
        paper(cv, true, label(m))
        val sans = TodoFonts.semibold(c); val mono = TodoFonts.monoMedium(c)
        val w = words(cv, "${day.dayOfMonth}", -6.1f, 3.83f, 11.25f, sans, INK, spacing = -.25f)
        words(cv, short(m), -6.1f + w + .7f, .33f, 4f, sans, INK, spacing = .1f)
        words(cv, "OF ${m.lengthOfMonth()}", -6.1f + w + .9f, 3.67f, 2.08f, mono, INK, spacing = .12f)
        words(cv, "35 MM", -18.4f, -.25f, 2f, mono, 0xFFF4EFE2.toInt(), spacing = .17f); words(cv, "${m.lengthOfMonth()} EXP", -18.4f, 2.75f, 1.58f, mono, 0xFFB9B3A4.toInt(), spacing = .17f)
    }

    /** The label of an upright can: a large number (today's date, or how many photos are on it). */
    private fun upright(cv: Canvas, c: Context, m: YearMonth, number: Int) {
        paper(cv, false, label(m))
        val sans = TodoFonts.semibold(c); val mono = TodoFonts.monoMedium(c); val mid = Paint.Align.CENTER
        words(cv, short(m), 0f, -12.04f, 5.5f, sans, INK, mid, .17f, .97f)
        words(cv, "$number", 0f, 2.33f, 13.75f, sans, INK, mid, -.25f, .95f) // round the can, so a little narrower
        words(cv, "OF ${m.lengthOfMonth()}", 0f, 14.42f, 3.08f, mono, 0xFFF4EFE2.toInt(), mid, .25f, .97f)
        words(cv, "35 MM · ${m.lengthOfMonth()} EXP", 0f, 17.96f, 1.67f, mono, 0xFFB9B3A4.toInt(), mid, .12f, .97f)
    }

    /** The coloured paper with its black band, on the can and on the lip the film comes out of. */
    private fun paper(cv: Canvas, side: Boolean, color: Int) {
        cv.save(); if (side) cv.rotate(90f) // up on the label is to the right then
        val can = RectF(-12.5f, -21f, 13f, 21f); val lip = RectF(11f, -19.4f, LIP, 19.4f); val p = fill(color)
        cv.drawRect(can, p); cv.drawRect(lip, p); p.color = BAND
        val y = if (side) 8.17f else 8.83f
        cv.drawRect(can.left, y, can.right, can.bottom, p); cv.drawRect(lip.left, y, lip.right, lip.bottom, p)
        cv.restore()
    }

    /** A can on the shelf with the photos of a month on it, its middle at 0,0. */
    fun shelf(cv: Canvas, c: Context, m: YearMonth, photos: Int) {
        upright(cv, c, m, photos)
        cv.drawBitmap(pic(c, R.drawable.shelf_can), null, RectF(-31f, -34f, 43f, 46f), smooth)
    }

    // ---- all days of a month on one sheet, 320 wide ----
    const val SHEET_W = 320f
    private const val CW = 76.3f
    private const val CH = 74.6f
    fun sheetHeight(m: YearMonth): Float = 8f + (m.lengthOfMonth() + 3) / 4 * CH
    /** The frame of a day on the sheet. */
    fun onSheet(day: Int): RectF { val x = 9.5f + (day - 1) % 4 * CW; val y = 17f + (day - 1) / 4 * CH; return RectF(x, y, x + CW - 4.8f, y + CH - 30f) }

    fun sheet(cv: Canvas, c: Context, m: YearMonth, cell: (Int) -> Cell) {
        val n = m.lengthOfMonth(); val mono = TodoFonts.monoMedium(c); val h = sheetHeight(m)
        cv.drawRoundRect(RectF(2f, 4f, SHEET_W - 2f, h + 5f), 9f, 9f, fill(0x4D000000).apply { maskFilter = BlurMaskFilter(7f, BlurMaskFilter.Blur.NORMAL) })
        cv.drawRoundRect(RectF(0f, 0f, SHEET_W, h), 8f, 8f, fill(0xFF11100E.toInt()))
        for (r in 0 until (n + 3) / 4) {
            val y = 6f + r * CH; val w = min(4, n - r * 4) * CW; val b = RectF(6f, y, 8f + w, y + CH - 5f)
            cv.drawRect(b, fill(0xFF241B17.toInt())); cv.drawRect(b, fill(-1).apply { shader = LinearGradient(0f, b.top, 0f, b.bottom, intArrayOf(0x12FFFFFF, 0, 0), null, Shader.TileMode.CLAMP) })
            val hole = fill(0xFFE9E6DD.toInt()); var x = 10f
            while (x + 5.4f < 8f + w) { for (v in floatArrayOf(4.2f, CH - 16f)) cv.drawRoundRect(RectF(x, y + v, x + 5.4f, y + v + 4f), 1f, 1f, hole); x += 9.55f }
        }
        for (d in 1..n) {
            val r = onSheet(d); val e = cell(d)
            if (e.frame == Frame.AHEAD || e.frame == Frame.BEFORE) cv.drawRoundRect(r, 1.5f, 1.5f, fill(0xFF3A302A.toInt())) else frame(cv, e, r, 1.5f, .245f)
            words(cv, "$d", r.left + 1, r.bottom + 12.8f, 5.6f, mono, AMBER)
        }
    }

    // ---- one large frame ----
    /** A piece of film around a photo of [w] x [h], with [edge] on the sides that have the holes: upright photos have them left and right. */
    fun piece(cv: Canvas, c: Context, w: Float, h: Float, edge: Float, day: LocalDate, e: Cell) {
        val up = h >= w; val gap = 15f; val mono = TodoFonts.monoMedium(c)
        val all = if (up) RectF(-edge, -gap, w + edge, h + gap) else RectF(-gap, -edge, w + gap, h + edge)
        cv.drawRoundRect(RectF(all.left + 5, all.top + 12, all.right - 5, all.bottom + 12), 6f, 6f, fill(0x61000000).apply { maskFilter = BlurMaskFilter(13f, BlurMaskFilter.Blur.NORMAL) })
        // in the direction of the film
        cv.save()
        val long = if (up) all.height() else all.width(); val wide = if (up) all.width() else all.height()
        if (up) { cv.translate(all.right, all.top); cv.rotate(90f) } else cv.translate(all.left, all.top)
        val film = Path().apply {
            fillType = Path.FillType.EVEN_ODD; addRoundRect(RectF(0f, 0f, long, wide), 3f, 3f, Path.Direction.CW)
            val hw = edge * .37f; val hh = edge * .5f; val n = (long / (edge * .89f)).roundToInt(); val step = long / n
            for (k in 0 until n) for (v in floatArrayOf(edge * .27f, wide - edge * .27f - hh)) { val u = step * (k + .5f) - hw / 2; addRoundRect(RectF(u, v, u + hw, v + hh), 3.4f, 3.4f, Path.Direction.CW) }
        }
        cv.drawPath(film, fill(BASE))
        cv.drawPath(film, fill(-1).apply { shader = LinearGradient(0f, wide, long, 0f, intArrayOf(0x1FFFFFFF, 0x05FFFFFF, 0x14FFFFFF), null, Shader.TileMode.CLAMP) })
        val s = edge * .2f; val at = gap + 6f
        words(cv, "${day.dayOfMonth}", at, wide - edge * .06f, s, mono, AMBER)
        words(cv, "${day.dayOfMonth}A", at + long * .42f + s, wide - edge * .06f, s * .92f, mono, AMBER)
        cv.drawPath(Path().apply { val x = at + long * .42f; val y = wide - edge * .06f; moveTo(x, y - s * .7f); lineTo(x + s * .6f, y - s * .36f); lineTo(x, y); close() }, fill(AMBER))
        words(cv, "STICKERBOOK  SAFETY FILM", at, edge * .2f, s * .72f, mono, AMBER, spacing = .5f)
        cv.restore()
        frame(cv, e, RectF(0f, 0f, w, h), 4f)
    }

    // ---- the widget, in dp ----
    /** [s] dp a millimetre, the middle of the can, and where today's frame is. */
    class Geo(val card: RectF, val s: Float, val x: Float, val y: Float, /** from the middle of the can, in mm */ val at: Float) {
        val today = RectF(x + at * s, y - 12f * s, min(x + (at + 36f) * s, card.right), y + 12f * s)
    }

    /** Today's frame is always whole; the wider the widget, the more days before it are out of the can. */
    fun geo(w: Float, h: Float): Geo {
        val c = RectF(4f, 2f, w - 4f, h - 6f); val s = min(c.height() * 2.8f / 170f, c.width() / 79f)
        return Geo(c, s, c.left + 19.6f * s, c.centerY() + 1.1f * s, max(c.width() / s - 42.3f, 38.4f) - 19.6f)
    }

    fun widget(c: Context, w: Float, h: Float, rules: FilmRules, dark: Boolean, hour: Float = TodoArt.hourNow(), picture: (Shot, Int) -> Bitmap? = { s, px -> FilmStore.picture(c, s, px) }): Bitmap {
        val k = Crisp.scale(c, w, h).coerceAtMost(c.resources.displayMetrics.density * 1.6f)
        val b = Bitmap.createBitmap((w * k).toInt().coerceAtLeast(1), (h * k).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val cv = Canvas(b).apply { scale(b.width / w, b.height / h) }; val g = geo(w, h); val r = min(26f, g.card.height() / 2.4f)
        WorkArt.card(cv, g.card, Pal.of(dark).at(hour))
        cv.save(); cv.clipPath(Path().apply { addRoundRect(g.card, r, r, Path.Direction.CW) })
        cv.translate(g.x, g.y); cv.scale(g.s, g.s)
        roll(cv, c, false, g.at, (g.card.right - g.x) / g.s + 3f, rules.today) { i -> rules.day(i)?.let { d -> Cell(d.dayOfMonth, rules.frame(d), rules.shot(d)?.let { picture(it, (36 * g.s * k).roundToInt()) }) } }
        cv.restore()
        cv.clipRect(g.x + 15 * g.s, g.y - WIDE / 2 * g.s, g.card.right, g.y + WIDE / 2 * g.s) // the card's edge again, where the film runs over it
        cv.drawRoundRect(RectF(g.card.left + .5f, g.card.top + .5f, g.card.right - .5f, g.card.bottom - .5f), r - .5f, r - .5f, fill(if (dark) 0x40FFFFFF else 0x14000000).apply { style = Paint.Style.STROKE; strokeWidth = .9f })
        return b
    }
}
