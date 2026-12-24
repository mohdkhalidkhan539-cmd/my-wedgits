package com.stickerbook.app.tickets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.stickerbook.app.R
import com.stickerbook.app.links.LinkArt
import com.stickerbook.app.spend.SpendArt
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.TodoFonts
import com.stickerbook.app.todo.at
import com.stickerbook.app.widget.Crisp
import com.stickerbook.app.work.Led
import com.stickerbook.app.work.WorkArt
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Multiplex tickets: a colour poster and a white stub, with bites where it tears. All sizes are in the ticket's own units. */
object TicketArt {
    const val W = 98f; const val H = 142f // upright
    const val LW = 250f; const val LH = 124f // lying
    const val CUT = 104f // where the stub of an upright one begins
    private const val LCUT = 184f
    private const val WHITE = 0xFFF7F5F0.toInt()
    const val INK = 0xFF26251F.toInt()
    /** the room around a ticket that its shadow needs */
    const val EDGE = 8f

    @Volatile private var face: Typeface? = null
    internal fun title(c: Context): Typeface = face ?: (runCatching { ResourcesCompat.getFont(c, R.font.oswald_semibold) }.getOrNull() ?: Typeface.DEFAULT_BOLD).also { face = it }
    private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }

    /** The film's poster, about [wide] pixels wide; null when none was found. */
    fun poster(c: Context, id: String, wide: Int): Bitmap? = runCatching {
        val f = LinkArt.coverFile(c, id).takeIf { it.exists() } ?: return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
        o.inSampleSize = 1; while (o.outWidth / (o.inSampleSize * 2) >= wide) o.inSampleSize *= 2
        o.inJustDecodeBounds = false; BitmapFactory.decodeFile(f.path, o)
    }.getOrNull()

    /** Round corners, and a bite on both sides at [cut]. */
    fun shape(w: Float, h: Float, cut: Float, upright: Boolean, round: Float = 9f): Path {
        val p = Path().apply { addRoundRect(RectF(0f, 0f, w, h), round, round, Path.Direction.CW) }
        val bites = Path().apply { if (upright) { addCircle(0f, cut, 5f, Path.Direction.CW); addCircle(w, cut, 5f, Path.Direction.CW) } else { addCircle(cut, 0f, 5f, Path.Direction.CW); addCircle(cut, h, 5f, Path.Direction.CW) } }
        return p.apply { op(bites, Path.Op.DIFFERENCE) }
    }

    fun star(cx: Float, cy: Float, r: Float) = Path().apply {
        for (k in 0..9) { val a = -Math.PI / 2 + k * Math.PI / 5; val q = if (k % 2 == 1) r * .42f else r; val x = cx + q * cos(a).toFloat(); val y = cy + q * sin(a).toFloat(); if (k == 0) moveTo(x, y) else lineTo(x, y) }
        close()
    }
    internal fun stars(cv: Canvas, x: Float, y: Float, n: Int, r: Float) { for (i in 0..4) cv.drawPath(star(x + r + i * r * 2.35f, y, r), fill(if (i < n) -1 else 0x55FFFFFF)) }

    /** It only looks like one. */
    internal fun bars(cv: Canvas, b: RectF, down: Boolean, no: Int) {
        val p = fill(INK); var a = 0f; var q = 5 + no * 7; val long = if (down) b.height() else b.width()
        while (true) {
            q = (q * 131 + 17) % 97; val t = .8f + q % 3 * .75f
            if (a + t > long) break
            if (down) cv.drawRect(b.left, b.top + a, b.right, b.top + a + t, p) else cv.drawRect(b.left + a, b.top, b.left + a + t, b.bottom, p)
            a += t + 1 + q % 2 * .8f
        }
    }

    /** [t] in as few lines as it takes; it gets smaller, but is never cut. */
    fun lines(t: String, p: Paint, wide: Float, sizes: FloatArray): List<String> {
        val words = t.split(' ').filter { it.isNotEmpty() }
        fun wrap(): List<String> { val out = ArrayList<String>(); for (w in words) if (out.isNotEmpty() && p.measureText("${out.last()} $w") <= wide) out[out.size - 1] = "${out.last()} $w" else out += w; return out }
        // one line may shrink to the size of two lines, two to that of three…
        for (n in 1 until sizes.size) {
            p.textSize = sizes[n - 1]
            while (p.textSize >= sizes[n]) { val l = wrap(); if (l.size <= n && l.all { p.measureText(it) <= wide }) return l; p.textSize -= .25f }
        }
        while (p.textSize > 3f) { val l = wrap(); if (l.size <= sizes.size && l.all { p.measureText(it) <= wide }) return l; p.textSize -= .25f }
        return wrap()
    }

    internal fun picture(cv: Canvas, b: RectF, pic: Bitmap?) {
        if (pic == null) cv.drawRect(b, Paint().apply { shader = LinearGradient(0f, b.top, 0f, b.bottom, 0xFF5A4A40.toInt(), 0xFF1D1714.toInt(), Shader.TileMode.CLAMP) })
        else {
            val z = max(b.width() / pic.width, b.height() / pic.height); val w = b.width() / z; val h = b.height() / z
            val x = (pic.width - w) / 2; val y = (pic.height - h) * .3f // faces are mostly above the middle
            cv.drawBitmap(pic, Rect(x.toInt(), y.toInt(), (x + w).toInt(), (y + h).toInt()), b, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        cv.drawRect(b, Paint().apply { shader = LinearGradient(0f, b.top + b.height() * .3f, 0f, b.bottom, 0, 0xD9000000.toInt(), Shader.TileMode.CLAMP) })
        cv.drawRect(b, Paint().apply { shader = LinearGradient(b.left, b.top, b.right, b.bottom, intArrayOf(0x38FFFFFF, 0x0AFFFFFF, 0, 0), floatArrayOf(0f, .45f, .46f, 1f), Shader.TileMode.CLAMP) })
    }

    internal fun paper(cv: Canvas, s: Path, inside: () -> Unit) {
        cv.drawPath(Path(s).apply { offset(0f, 2.2f) }, fill(0x57000000).apply { maskFilter = BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL) })
        cv.drawPath(s, fill(WHITE)); cv.save(); cv.clipPath(s); inside(); cv.restore()
    }
    internal val tear get() = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x8826251F.toInt(); style = Paint.Style.STROKE; strokeWidth = 1f; pathEffect = DashPathEffect(floatArrayOf(2.5f, 3f), 0f) }
    private fun date(t: Ticket, how: String) = TicketRules().day(t.seen).format(DateTimeFormatter.ofPattern(how, Locale.ENGLISH)).uppercase()

    fun lying(c: Context, cv: Canvas, t: Ticket, pic: Bitmap?) = paper(cv, shape(LW, LH, LCUT, false)) {
        picture(cv, RectF(0f, 0f, LCUT, LH), pic)
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = -1; typeface = title(c); letterSpacing = .016f }
        val facts = t.facts; val low = if (facts.isEmpty()) LH - 13f else LH - 24f
        val l = lines(t.title.uppercase(), p, 158f, floatArrayOf(24f, 19f, 15f, 12f))
        l.forEachIndexed { i, s -> cv.drawText(s, 13f, low - 13f - (l.size - 1 - i) * p.textSize * 1.04f, p) }
        stars(cv, 13f, low, t.stars, 5f)
        if (facts.isNotEmpty()) cv.drawText(facts, 13f, LH - 8.5f, Led.print(c, 8.5f, 0xDDFFFFFF.toInt(), .07f))
        cv.drawLine(LCUT, 9f, LCUT, LH - 9f, tear)
        val m = Led.print(c, 9.5f, INK, .1f).apply { textAlign = Paint.Align.CENTER }
        fun side(x: Float, s: String) { cv.save(); cv.translate(x, LH / 2); cv.rotate(90f); cv.drawText(s, 0f, 0f, m); cv.restore() }
        side(LCUT + 14f, date(t, "dd MMM yy")); bars(cv, RectF(LCUT + 25f, 13f, LCUT + 45f, LH - 13f), true, t.no); side(LCUT + 51.5f, "No. ${t.number}")
    }

    fun upright(c: Context, cv: Canvas, t: Ticket, pic: Bitmap?) = paper(cv, shape(W, H, CUT, true)) {
        picture(cv, RectF(0f, 0f, W, CUT), pic)
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = -1; typeface = title(c); letterSpacing = .016f }
        val l = lines(t.title.uppercase(), p, W - 18f, floatArrayOf(17f, 12.5f, 11f, 9f))
        l.forEachIndexed { i, s -> cv.drawText(s, 9f, CUT - 19f - (l.size - 1 - i) * p.textSize * 1.04f, p) }
        stars(cv, 9f, CUT - 9.5f, t.stars, 4f)
        cv.drawLine(8f, CUT, W - 8f, CUT, tear)
        bars(cv, RectF(11f, CUT + 9f, 87f, CUT + 23f), false, t.no)
        cv.drawText("${t.number} · ${date(t, "dd MMM")}", W / 2, CUT + 33f, Led.print(c, 8f, INK, .075f).apply { textAlign = Paint.Align.CENTER })
    }

    /** An upright ticket with [EDGE] around it, [scale] pixels for a unit. */
    fun one(c: Context, t: Ticket, scale: Float): Bitmap {
        val b = Bitmap.createBitmap(((W + 2 * EDGE) * scale).toInt().coerceAtLeast(1), ((H + 2 * EDGE) * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val cv = Canvas(b); cv.scale(b.width / (W + 2 * EDGE), b.height / (H + 2 * EDGE)); cv.translate(EDGE, EDGE)
        upright(c, cv, t, poster(c, t.id, (W * scale).toInt()))
        return b
    }

    /** The other side: plain paper. */
    fun back(scale: Float): Bitmap {
        val b = Bitmap.createBitmap(((W + 2 * EDGE) * scale).toInt().coerceAtLeast(1), ((H + 2 * EDGE) * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val cv = Canvas(b); cv.scale(b.width / (W + 2 * EDGE), b.height / (H + 2 * EDGE)); cv.translate(EDGE, EDGE)
        paper(cv, shape(W, H, CUT, true)) { cv.drawColor(0xFFF3EFE4.toInt()) }
        return b
    }

    // ---- the widget ----
    class Geo(val card: RectF, /** the top ticket */ val pile: RectF, val upright: Boolean, val key: RectF, val count: Float?)

    fun geo(w: Float, h: Float): Geo {
        val card = RectF(4f, 2f, w - 4f, h - 6f); val cw = card.width(); val ch = card.height()
        val tiny = cw < 135f
        val side = if (tiny) 8f else if (cw < 230f) 50f else 80f
        val zl = min((cw - side - 18f) / LW, (ch - 40f) / LH); val zu = min((cw - side - 14f) / W, (ch - 28f) / H)
        val up = zu * zu * W * H > zl * zl * LW * LH; val z = if (up) zu else zl
        val tw = (if (up) W else LW) * z; val th = (if (up) H else LH) * z
        val cx = card.left + (cw - side) / 2 + (if (tiny) 2f else if (cw < 230f) 5f else 3f); val cy = card.centerY()
        val r = if (tiny) 13f else if (cw < 230f) 15f else 20f; val gap = if (cw < 230f) 8f else 16f
        return Geo(card, RectF(cx - tw / 2, cy - th / 2, cx + tw / 2, cy + th / 2), up, RectF(card.right - gap - 2 * r, card.bottom - gap - 2 * r, card.right - gap, card.bottom - gap), if (tiny) null else if (cw < 230f) 18f else 25f)
    }

    /** [pile]: up to three tickets, the uppermost first. [poster] is asked for each with the width in pixels. */
    fun widget(c: Context, w: Float, h: Float, pile: List<Ticket>, count: Int, dark: Boolean, hour: Float = TodoArt.hourNow(), poster: (Ticket, Int) -> Bitmap? = { t, px -> poster(c, t.id, px) }): Bitmap {
        val s = Crisp.scale(c, w, h).coerceAtMost(c.resources.displayMetrics.density * 1.7f); val p = Pal.of(dark).at(hour); val g = geo(w, h)
        val b = Bitmap.createBitmap((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val cv = Canvas(b); cv.scale(b.width / w, b.height / h)
        WorkArt.card(cv, g.card, p)
        cv.save(); cv.clipPath(Path().apply { addRoundRect(g.card, 26f, 26f, Path.Direction.CW) })
        val tw = if (g.upright) W else LW; val th = if (g.upright) H else LH; val z = g.pile.width() / tw
        val lie = if (g.upright) arrayOf(floatArrayOf(-3f, 0f, 0f), floatArrayOf(5f, 3f, 0f), floatArrayOf(-8f, -1f, 1f)) else arrayOf(floatArrayOf(-2.2f, 0f, 0f), floatArrayOf(3.6f, 3f, 1f), floatArrayOf(-6f, -2f, 2f))
        if (pile.isEmpty()) blank(c, cv, g, tw, th, z, p)
        for (i in pile.indices.reversed()) {
            val (turn, x, y) = lie[i]
            cv.save(); cv.translate(g.pile.centerX() + x * z, g.pile.centerY() + y * z); cv.rotate(turn); cv.scale(z, z); cv.translate(-tw / 2, -th / 2)
            val pic = poster(pile[i], ((if (g.upright) W else LCUT) * z * s).toInt())
            if (g.upright) upright(c, cv, pile[i], pic) else lying(c, cv, pile[i], pic)
            cv.restore()
        }
        cv.restore()
        g.count?.let { size ->
            val n = "$count"; val right = g.card.right - if (size > 20f) 16f else 13f
            val t = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = TodoFonts.semibold(c); textSize = size; color = p.ink; letterSpacing = -.02f; textAlign = Paint.Align.RIGHT }
            cv.drawText(n, right, g.card.top + size * .78f + 20f, t)
            if (size > 20f) cv.drawText(if (count == 1) "FILM" else "FILMS", right, g.card.top + 54f, Led.print(c, 8.5f, p.mut, .1f).apply { textAlign = Paint.Align.RIGHT })
        }
        val k = g.key; val r = k.width() / 2
        cv.drawCircle(k.centerX(), k.centerY() + 1.6f, r - .5f, fill(if (dark) 0x66000000 else 0x4D000000).apply { maskFilter = BlurMaskFilter(2.2f, BlurMaskFilter.Blur.NORMAL) })
        cv.drawCircle(k.centerX(), k.centerY(), r, fill(p.knob))
        for (a in listOf(-1, 1)) for (e in listOf(-1, 1)) { val x = k.centerX() + a * r * .25f; val y = k.centerY() + e * r * .25f; val q = r * .17f; cv.drawRoundRect(RectF(x - q, y - q, x + q, y + q), 1.2f, 1.2f, fill(p.ink)) }
        return b
    }

    /** Nothing seen yet: the place where the first ticket will lie. */
    private fun blank(c: Context, cv: Canvas, g: Geo, tw: Float, th: Float, z: Float, p: Pal) {
        cv.save(); cv.translate(g.pile.centerX(), g.pile.centerY()); cv.rotate(-2.2f)
        val m = android.graphics.Matrix().apply { setScale(z, z); preTranslate(-tw / 2, -th / 2) }
        cv.drawPath(Path().apply { shape(tw, th, if (g.upright) CUT else LCUT, g.upright).transform(m, this) }, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f; color = p.mut; alpha = 130; pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f) })
        val x = if (g.upright) 0f else (LCUT - LW) / 2 * z; val room = (if (g.upright) W else LCUT) * z - 14f
        val t = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = TodoFonts.semibold(c); textSize = 15f; color = p.ink; textAlign = Paint.Align.CENTER }
        while (t.measureText("No films yet") > room && t.textSize > 8f) t.textSize -= .5f
        cv.drawText("No films yet", x, 0f, t)
        listOf("MARK ONE AS SEEN", "ON THE MOODBOARD_").forEachIndexed { i, s -> val q = Led.print(c, 8.5f, p.mut, .06f).apply { textAlign = Paint.Align.CENTER }; while (q.measureText(s) > room && q.textSize > 5.5f) q.textSize -= .25f; cv.drawText(s, x, 15f + i * 12f, q) }
        cv.restore()
    }
}
