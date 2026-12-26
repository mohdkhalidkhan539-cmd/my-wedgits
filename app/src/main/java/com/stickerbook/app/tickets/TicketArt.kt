package com.stickerbook.app.tickets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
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
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.TodoFonts
import com.stickerbook.app.todo.at
import com.stickerbook.app.widget.Crisp
import com.stickerbook.app.work.Led
import com.stickerbook.app.work.WorkArt
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** The Tickets widgets: each is one ticket, the film's poster and paper with a perforated edge. */
object TicketArt {
    const val INK = 0xFF26251F.toInt()

    @Volatile private var face: Typeface? = null
    internal fun title(c: Context): Typeface = face ?: (runCatching { ResourcesCompat.getFont(c, R.font.oswald_semibold) }.getOrNull() ?: Typeface.DEFAULT_BOLD).also { face = it }
    private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }

    /** The film's poster, about [wide] pixels wide; null when none was found. */
    fun poster(c: Context, id: String, wide: Int): Bitmap? = runCatching {
        val cover = LinkArt.coverFile(c, id).takeIf { it.exists() } ?: return null
        val f = if (wide > 780) Sharp.of(c, id) ?: cover else cover
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
        o.inSampleSize = 1; while (o.outWidth / (o.inSampleSize * 2) >= wide) o.inSampleSize *= 2
        o.inJustDecodeBounds = false; BitmapFactory.decodeFile(f.path, o)
    }.getOrNull()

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

    private fun day(t: Ticket, how: String) = TicketRules().day(t.seen).format(DateTimeFormatter.ofPattern(how, Locale.ENGLISH))

    /** A ticket that fills [r]: the poster as far as [cut] (from the left, or from the top when [upright]), then paper. No film: an empty place for a poster. */
    fun ticket(c: Context, cv: Canvas, r: RectF, cut: Float, upright: Boolean, t: Ticket?, pic: Bitmap?, p: Pal) {
        val b = if (upright) RectF(r.left, r.top, r.right, cut + 4f) else RectF(r.left, r.top, cut + 4f, r.bottom)
        if (t == null) cv.drawRect(b, fill(p.track))
        else if (pic == null) {
            cv.drawRect(b, Paint().apply { shader = LinearGradient(0f, b.top, 0f, b.bottom, 0xFF5A4A40.toInt(), 0xFF1D1714.toInt(), Shader.TileMode.CLAMP) })
            val q = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = -1; typeface = title(c); letterSpacing = .016f }; val e = min(12f, b.width() * .1f); val big = min(26f, b.width() * .2f)
            val l = lines(t.title.uppercase(), q, b.width() - 2 * e - 4f, floatArrayOf(big, big * .8f, big * .66f, big * .55f))
            l.forEachIndexed { i, x -> cv.drawText(x, b.left + e, b.bottom - e - 6f - (l.size - 1 - i) * q.textSize * 1.06f, q) }
        } else picture(cv, b, pic)
        // the paper lies on the poster
        val long = if (upright) r.width() else r.height(); val deep = if (upright) r.bottom - cut else r.right - cut
        val m = Matrix().apply { if (!upright) setValues(floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)); postTranslate(if (upright) r.left else cut, if (upright) cut else r.top) }
        val s = Path().apply { moveTo(0f, 0f); Face.scallop(this, 0f, long, 9f, 2.6f); lineTo(long, deep); lineTo(0f, deep); close(); transform(m) }
        cv.save(); cv.clipRect(r); cv.drawPath(s, fill(0x55000000).apply { maskFilter = BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL) }); cv.drawPath(s, fill(p.bg)); cv.clipPath(s)
        // the dot grid of every widget, in the same places
        val dots = ArrayList<Float>(); var y = r.top + 8f; while (y < r.bottom) { var x = r.left + 8f; while (x < r.right) { if ((if (upright) y else x) > cut + 5f) { dots.add(x); dots.add(y) }; x += 14f }; y += 14f }
        cv.drawPoints(dots.toFloatArray(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (p.dark) 0x1CFFFFFF else 0x1F26251F; strokeWidth = 1.2f; strokeCap = Paint.Cap.ROUND }); cv.restore()
    }

    private fun picture(cv: Canvas, b: RectF, pic: Bitmap) {
        val z = max(b.width() / pic.width, b.height() / pic.height); val w = b.width() / z; val h = b.height() / z
        val x = (pic.width - w) / 2; val y = (pic.height - h) * .3f // faces are mostly above the middle
        cv.drawBitmap(pic, Rect(x.toInt(), y.toInt(), (x + w).toInt(), (y + h).toInt()), b, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    }

    /** The day it was seen, on a narrow bit of paper: "24" and "DEC" around [x], from [y] down. */
    fun date(c: Context, cv: Canvas, x: Float, y: Float, size: Float, t: Ticket, p: Pal) {
        cv.drawText(day(t, "d"), x, y + size * .74f, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = TodoFonts.medium(c); textSize = size; color = p.ink; letterSpacing = -.04f; textAlign = Paint.Align.CENTER })
        val q = Led.print(c, size * .4f, p.mut, .08f).apply { textAlign = Paint.Align.CENTER }; cv.drawText(day(t, "MMM").uppercase(), x + q.textSize * .04f, y + size * 1.32f, q)
    }

    // ---- the widget ----
    /** [cut]: where the paper begins. [narrow]: there is only room for the day on it. */
    class Geo(val card: RectF, val cut: Float, val upright: Boolean, val narrow: Boolean, val key: RectF)

    fun geo(w: Float, h: Float): Geo {
        val card = RectF(4f, 2f, w - 4f, h - 6f); val cw = card.width(); val ch = card.height(); val up = ch > cw * 1.35f
        val cut = if (up) card.bottom - max(62f, min(ch * .22f, 104f)) else card.left + min(ch * .667f, cw * .62f); val room = if (up) cw else card.right - cut
        val narrow = !up && room < 110f; val r = if (narrow) min(19f, room * .32f) else if (up) min(22f, (card.bottom - cut) * .3f) else 22f
        val gap = if (narrow) (room - 2 * r) / 2 else if (up) (card.bottom - cut) / 2 - r else 16f; val low = if (narrow) max(gap, 8f) else gap; val side = if (up) max(gap, 14f) else gap
        return Geo(card, cut, up, narrow, RectF(card.right - side - 2 * r, card.bottom - low - 2 * r, card.right - side, card.bottom - low))
    }

    /** [pile]: up to three films, the one that is shown first. [poster] is asked for each with the width in pixels. */
    fun widget(c: Context, w: Float, h: Float, pile: List<Ticket>, dark: Boolean, hour: Float = TodoArt.hourNow(), poster: (Ticket, Int) -> Bitmap? = { t, px -> poster(c, t.id, px) }): Bitmap {
        val s = Crisp.scale(c, w, h).coerceAtMost(c.resources.displayMetrics.density * 1.7f); val p = Pal.of(dark).at(hour); val g = geo(w, h); val a = g.card
        val b = Bitmap.createBitmap((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val cv = Canvas(b); cv.scale(b.width / w, b.height / h); val t = pile.firstOrNull(); val k = g.key; val r = k.width() / 2
        WorkArt.card(cv, a, p)
        cv.save(); cv.clipPath(Path().apply { addRoundRect(a, 26f, 26f, Path.Direction.CW) })
        ticket(c, cv, a, g.cut, g.upright, t, t?.let { poster(it, ((if (g.upright) a.width() else g.cut - a.left) * s).toInt()) }, p)
        val big = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = TodoFonts.medium(c); color = p.ink; letterSpacing = -.03f }; val small = Led.print(c, 10.5f, p.mut, .06f)
        fun word(x: String, l: Float, y: Float, q: Paint, size: Float, room: Float) { q.textSize = size; while (q.measureText(x) > room && q.textSize > 6f) q.textSize -= .25f; cv.drawText(x, l, y, q) }
        val facts = t?.let { it.words ?: listOfNotNull(length(it.minutes), "NO. ${it.number}").joinToString(" · ") } ?: "ADD ONE INSIDE"
        when {
            g.narrow -> if (t == null) { val x = (a.left + g.cut) / 2; val q = big.apply { textAlign = Paint.Align.CENTER; textSize = min(17f, (g.cut - a.left) * .17f) }; cv.drawText("No films", x, a.centerY() - 2f, q); cv.drawText("yet", x, a.centerY() + q.textSize * 1.1f, q) } else date(c, cv, (g.cut + a.right) / 2 + 1f, a.top + min(20f, a.height() * .12f), min(30f, (a.right - g.cut) * .5f), t, p)
            g.upright -> { val m = (g.cut + a.bottom) / 2; val room = k.left - a.left - 24f; val q = ((a.bottom - g.cut) * .36f).coerceIn(20f, 32f); word(t?.let { day(it, "d MMM") } ?: "No films yet", a.left + 16f, m + q * .16f, big, q, room); word(facts, a.left + 17f, m + q * .16f + 17f, small, if (q > 26f) 11.5f else 9.5f, room) }
            else -> {
                val l = g.cut + 20f; val room = a.right - l - 14f; val q = min(38f, a.height() * .21f)
                word(t?.let { day(it, "d MMM") } ?: "No films yet", l - 1f, a.top + 18f + q * .74f, big, q, room); word(facts, l, a.top + 18f + q * .74f + 20f, small, 10.5f, room)
                // the films that come next
                val pw = min(40f, (k.left - 14f - l - 8f) / 2); val ph = pw * 1.5f; if (pw > 22f) pile.drop(1).take(2).forEachIndexed { i, x ->
                    val box = RectF(l + i * (pw + 8f), a.bottom - 16f - ph, l + i * (pw + 8f) + pw, a.bottom - 16f); cv.save(); cv.clipPath(Path().apply { addRoundRect(box, 5f, 5f, Path.Direction.CW) })
                    poster(x, (pw * s).toInt())?.let { picture(cv, box, it) } ?: run { cv.drawRect(box, fill(0xFF3A302A.toInt())); cv.drawText(x.title.take(1).uppercase(), box.centerX(), box.centerY() + 7f, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = -1; typeface = title(c); textSize = 20f; textAlign = Paint.Align.CENTER }) }
                    cv.restore()
                }
            }
        }
        cv.restore()
        // the edge once more, over the poster
        cv.drawRoundRect(RectF(a.left + .5f, a.top + .5f, a.right - .5f, a.bottom - .5f), 25.5f, 25.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = .9f; color = if (dark) 0x40FFFFFF else 0x14000000 })
        cv.drawCircle(k.centerX(), k.centerY(), r, fill(p.ink)); val on = fill(p.bg)
        for (x in listOf(-1, 1)) for (y in listOf(-1, 1)) { val e = k.centerX() + x * r * .24f; val f = k.centerY() + y * r * .24f; val q = r * .16f; cv.drawRoundRect(RectF(e - q, f - q, e + q, f + q), 1.2f, 1.2f, on) }
        return b
    }
}
