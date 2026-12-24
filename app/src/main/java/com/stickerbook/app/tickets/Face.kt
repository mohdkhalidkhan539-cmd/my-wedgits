package com.stickerbook.app.tickets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import com.stickerbook.app.links.LinkArt
import com.stickerbook.app.todo.TodoFonts
import com.stickerbook.app.work.Led
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** What is moving on a ticket right now. */
class Moves(
    /** how far the stub is pulled, 0 to 1, and how far it has fallen once it is off */
    val tear: Float = 0f, val fall: Float = 0f,
    /** the play key held down, 0 to 1 */
    val press: Float = 0f,
    /** a hole of a pass being punched (or filled in), and how far */
    val hole: Int = 0, val punch: Float = 1f,
    /** holes that are there but not shown yet */
    val veil: Set<Int> = emptySet(),
) { companion object { val NONE = Moves() } }

/**
 * Draws a ticket at any size between the large one (t = 0) and the small one in the overview (t = 1), so that one can grow out
 * of the other. Everything is in units of a ticket 314 wide. One of these belongs to one thread.
 */
class Face(private val c: Context, private val zone: ZoneId = ZoneId.systemDefault()) {
    companion object {
        const val W = 314f; const val H = 506f; const val CUT = 388f
        /** a small ticket is measured in 98 units, like the ones of the widget */
        private const val K = W / 98f
        const val SH = 142f * K; private const val SCUT = 104f * K
        const val STRIP = 430f
        /** the poster of a pass */
        private const val HEAD = 206f
        const val PAPER = 0xFFF7F5F0.toInt(); private const val INK = 0xFF26251F.toInt(); private const val MUT = 0xFF5F5C52.toInt(); private const val HAIR = 0xFFBDB8AA.toInt(); private const val RED = 0xFFE8442A.toInt()
        private const val N = 64
        private val TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
        private val DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
        fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
        private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)

        /** The part of a large ticket with the picture: what is left when its stub is gone. */
        fun cut(k: Card) = when (k.look) { Look.PASS -> H; Look.STRIP -> STRIP; else -> CUT }
        /** Its whole height when large. */
        fun high(k: Card) = when (k.look) { Look.SEEN, Look.LEFT -> CUT; Look.STRIP -> STRIP; else -> H }
        fun playable(k: Card) = k.play != null && (k.look == Look.WAITING || k.look == Look.HALF)

        /** Where the holes of a pass are: the middle of each and the size, large or small. */
        fun holes(n: Int, t: Float): Pair<List<Pair<Float, Float>>, Float> {
            fun grid(l: Float, top: Float, w: Float, h: Float, most: Float): Pair<List<Pair<Float, Float>>, Float> {
                val cols = (2..14).maxByOrNull { min(min(w / it, h / ceil(n / it.toFloat())), most) - it * .001f }!!; val rows = ceil(n / cols.toFloat())
                val px = min(w / cols, most * 1.06f); val py = min(h / rows, most); val x = l + (w - px * cols) / 2 + px / 2; val y = top + (h - py * rows) / 2 + py / 2
                return (0 until n).map { x + it % cols * px to y + it / cols * py } to min(px, py) * .355f
            }
            val (a, ra) = grid(22f, HEAD + 10, W - 44, 194f, 68f); if (t <= 0f) return a to ra
            val (b, rb) = grid(9f * K, SCUT + 4 * K, 80f * K, 20f * K, 13f * K)
            return a.zip(b) { p, q -> lerp(p.first, q.first, t) to lerp(p.second, q.second, t) } to lerp(ra, rb, t)
        }

        fun clock(at: Long, zone: ZoneId = ZoneId.systemDefault()): String = Instant.ofEpochMilli(at).atZone(zone).format(TIME)
        fun day(d: LocalDate): String = d.format(DAY).uppercase()
        /** "2:12", "52" */
        fun long(minutes: Int) = if (minutes < 60) "$minutes" else "${minutes / 60}:%02d".format(Locale.US, minutes % 60)

        private class Title(val path: Path, val size: Float, val lines: Int)
        private val titles = LruCache<String, Title>(300)

        // the soft shadow, made once and stretched; it is empty where the ticket is, so nothing shows through its holes
        private const val PAD = 24f; private const val CORNER = 48f; private const val SIDE = 100f; private const val R = 20f
        private val shade: Bitmap by lazy {
            val b = Bitmap.createBitmap((SIDE * 2).toInt(), (SIDE * 2).toInt(), Bitmap.Config.ARGB_8888); val cv = Canvas(b); cv.scale(2f, 2f)
            fun blur(dy: Float, r: Float, a: Int) = cv.drawRoundRect(PAD, PAD + dy, SIDE - PAD, SIDE - PAD + dy, R, R, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a shl 24; maskFilter = BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL) })
            blur(1f, 2f, 0x3A); blur(5f, 11f, 0x38)
            cv.drawRoundRect(PAD + 1.6f, PAD + 1.6f, SIDE - PAD - 1.6f, SIDE - PAD - 1.6f, R - 1.6f, R - 1.6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) })
            b
        }
    }

    /** What is seen through a hole; null: a real one, for a picture that lies on something later. */
    var board: Int? = null

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG); private val pic = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val soft = Paint(Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val gone = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { typeface = TodoFonts.semibold(c); letterSpacing = -.03f }
    private val name = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = TicketArt.title(c); letterSpacing = .012f }
    private val print = Led.print(c, 11f, INK, .06f).apply { isSubpixelText = true; isLinearText = true }
    private val fade = LinearGradient(0f, 0f, 0f, 1f, intArrayOf(0, 0, 0x96000000.toInt(), 0xEE000000.toInt(), 0xF8000000.toInt()), floatArrayOf(0f, .33f, .74f, .9f, 1f), Shader.TileMode.CLAMP) // dark at the foot, where most posters print their own title
    private val shine = LinearGradient(0f, 0f, 1f, 1f, intArrayOf(0x33FFFFFF, 0x08FFFFFF, 0, 0), floatArrayOf(0f, .42f, .425f, 1f), Shader.TileMode.CLAMP)
    private val fold = LinearGradient(0f, 0f, 0f, 16f, 0x21000000, 0, Shader.TileMode.CLAMP) // the stub bends back a little at the perforation
    private val none = LinearGradient(0f, 0f, 0f, 1f, 0xFF5A4A40.toInt(), 0xFF1D1714.toInt(), Shader.TileMode.CLAMP)
    private val over = Paint(Paint.ANTI_ALIAS_FLAG); private val m = Matrix(); private val p1 = Path(); private val p2 = Path(); private val box = RectF(); private val src = Rect(); private val dashes = FloatArray(34 * 4)
    private val shaders = LruCache<Bitmap, BitmapShader>(8)

    /** The film's name as a drawing, so it grows and shrinks without trembling. */
    private fun title(t: String, wide: Float, vararg sizes: Float): Title {
        val k = "$t|$wide|${sizes[0]}"
        return titles[k] ?: run {
            val l = TicketArt.lines(t.uppercase(), name, wide, sizes); val path = Path(); val one = Path()
            l.forEachIndexed { i, s -> one.rewind(); name.getTextPath(s, 0, s.length, 0f, -(l.size - 1 - i) * name.textSize * 1.07f, one); path.addPath(one) }
            Title(path, name.textSize, l.size)
        }.also { titles.put(k, it) }
    }

    private fun shadow(cv: Canvas, l: Float, t: Float, r: Float, b: Float, round: Float, alpha: Float = 1f) {
        val q = round / R; val co = CORNER * q; val pad = PAD * q; soft.alpha = (alpha * 255).toInt()
        val x = floatArrayOf(l - pad, l - pad + co, r + pad - co, r + pad); val y = floatArrayOf(t - pad, t - pad + co, b + pad - co, b + pad); val s = intArrayOf(0, 96, 104, 200)
        for (i in 0..2) for (j in 0..2) if (i != 1 || j != 1) { src.set(s[i], s[j], s[i + 1], s[j + 1]); box.set(x[i], y[j], x[i + 1], y[j + 1]); if (box.width() > 0 && box.height() > 0) cv.drawBitmap(shade, src, box, soft) }
    }

    /** A torn edge from [a] to [b] along y; the same one for the same ticket every time. */
    private fun rag(p: Path, a: Float, b: Float, y: Float, up: Float, seed: Int) {
        var q = seed and 0xFFFF or 1
        for (i in 1 until N) { q = (q * 16807L % 2147483647L).toInt(); p.lineTo(a + (b - a) * i / N, y - up * (q % 1000) / 1000f) }
        p.lineTo(b, y)
    }

    /** From [y0] to [y1]: round corners or bites at the top, bites and perhaps a torn edge at the bottom. */
    private fun piece(p: Path, y0: Float, y1: Float, round: Float, bite: Float, topBites: Boolean, bottomBites: Boolean, ragged: Float, seed: Int, raggedTop: Float = 0f) {
        p.rewind(); val d = bite
        if (topBites) { p.moveTo(d, y0); if (raggedTop > 0) rag(p, d, W - d, y0, -raggedTop, seed xor 0x5A5) else p.lineTo(W - d, y0); p.arcTo(W - d, y0 - d, W + d, y0 + d, 180f, -90f, false) }
        else { p.moveTo(round, y0); p.lineTo(W - round, y0); p.arcTo(W - 2 * round, y0, W, y0 + 2 * round, -90f, 90f, false) }
        if (bottomBites) {
            p.lineTo(W, y1 - d); p.arcTo(W - d, y1 - d, W + d, y1 + d, 270f, -90f, false)
            if (ragged > 0) rag(p, W - d, d, y1, ragged, seed) else p.lineTo(d, y1)
            p.arcTo(-d, y1 - d, d, y1 + d, 0f, -90f, false)
        } else { p.lineTo(W, y1 - round); p.arcTo(W - 2 * round, y1 - 2 * round, W, y1, 0f, 90f, false); p.lineTo(round, y1); p.arcTo(0f, y1 - 2 * round, 2 * round, y1, 90f, 90f, false) }
        if (topBites) { p.lineTo(0f, y0 + d); p.arcTo(-d, y0 - d, d, y0 + d, 90f, -90f, false) } else { p.lineTo(0f, y0 + round); p.arcTo(0f, y0, 2 * round, y0 + 2 * round, 180f, 90f, false) }
        p.close()
    }

    /** The poster in the outline [p], filling [y0] to [y1], with the shade under its title and the shine of the paper. */
    private fun poster(cv: Canvas, p: Path, b: Bitmap?, y0: Float, y1: Float, dim: Float = 0f) {
        val h = y1 - y0
        if (b == null) { m.setScale(1f, h); m.postTranslate(0f, y0); none.setLocalMatrix(m); over.shader = none; cv.drawPath(p, over) }
        else {
            val s = max(W / b.width, h / b.height); m.setScale(s, s); m.postTranslate((W - b.width * s) / 2, y0 + (h - b.height * s) * .3f) // faces are mostly above the middle
            val sh = shaders[b] ?: BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { shaders.put(b, it) }
            sh.setLocalMatrix(m); pic.shader = sh; cv.drawPath(p, pic)
        }
        if (dim > 0) { fill.color = 0xE4E1D8 or ((dim * 255).toInt() shl 24); cv.drawPath(p, fill) }
        m.setScale(1f, h); m.postTranslate(0f, y0); fade.setLocalMatrix(m); over.shader = fade; cv.drawPath(p, over)
        m.setScale(W, h); m.postTranslate(0f, y0); shine.setLocalMatrix(m); over.shader = shine; cv.drawPath(p, over); over.shader = null
    }

    private fun words(cv: Canvas, t: String, x: Float, y: Float, size: Float, color: Int, alpha: Float, align: Paint.Align = Paint.Align.LEFT) {
        if (alpha <= .01f) return
        print.textSize = size; print.color = color; print.alpha = ((color ushr 24) * alpha).toInt(); print.textAlign = align
        cv.drawText(t, if (align == Paint.Align.CENTER) x + size * .03f else x, y, print)
    }
    private fun figure(cv: Canvas, t: String, x: Float, y: Float, size: Float, alpha: Float, color: Int = INK): Float {
        big.textSize = size; big.color = color; big.alpha = (alpha * 255).toInt(); if (alpha > .01f) cv.drawText(t, x, y, big); return big.measureText(t)
    }
    private fun perforation(cv: Canvas, y: Float, color: Int, alpha: Float, thick: Float) {
        val a = 11f; val step = (W - 2 * a) / 34
        for (i in 0 until 34) { dashes[i * 4] = a + i * step + step * .25f; dashes[i * 4 + 1] = y; dashes[i * 4 + 2] = a + i * step + step * .75f; dashes[i * 4 + 3] = y }
        line.color = color; line.alpha = (alpha * 255).toInt(); line.strokeWidth = thick; cv.drawLines(dashes, line)
    }
    private fun hole(cv: Canvas, x: Float, y: Float, r: Float) {
        val b = board; if (r <= .2f) return
        if (b == null) { cv.drawCircle(x, y, r, gone); return }
        fill.color = 0xFF000000.toInt() or (((b shr 16 and 255) * .72f).toInt() shl 16) or (((b shr 8 and 255) * .72f).toInt() shl 8) or ((b and 255) * .72f).toInt(); cv.drawCircle(x, y, r, fill) // the paper's edge throws a little shade
        fill.color = b; cv.drawCircle(x, y + r * .07f, r * .95f, fill)
    }
    private fun bars(cv: Canvas, l: Float, t: Float, r: Float, b: Float, no: Int, unit: Float, alpha: Float) {
        if (alpha <= .01f) return
        fill.color = INK; fill.alpha = (alpha * 255).toInt(); var a = 0f; var q = 5 + no * 7
        while (true) { q = (q * 131 + 17) % 97; val w = (.8f + q % 3 * .75f) * unit; if (l + a + w > r) break; cv.drawRect(l + a, t, l + a + w, b, fill); a += w + (1 + q % 2 * .8f) * unit }
    }
    private fun key(cv: Canvas, x: Float, y: Float, r: Float, dark: Boolean, press: Float, alpha: Float) {
        if (alpha <= .01f) return
        val k = r * (1 - press * .08f); val a = (alpha * 255).toInt()
        for (i in 1..4) { fill.color = 0; fill.alpha = (alpha * 15).toInt(); cv.drawCircle(x, y + 1.6f, k + i * 1.1f, fill) }
        fill.color = if (dark) INK else 0xFFF6F4EE.toInt(); fill.alpha = a; cv.drawCircle(x, y, k, fill)
        val s = k * .66f; p2.rewind(); p2.moveTo(x - s * .4f, y - s * .55f); p2.lineTo(x + s * .6f, y); p2.lineTo(x - s * .4f, y + s * .55f); p2.close()
        fill.color = if (dark) 0xFFF6F4EE.toInt() else INK; fill.alpha = a; fill.style = Paint.Style.FILL_AND_STROKE; fill.strokeWidth = 2.4f; fill.strokeJoin = Paint.Join.ROUND; cv.drawPath(p2, fill); fill.style = Paint.Style.FILL
    }

    /** The ticket [w] pixels wide, its upper left corner at 0, 0. [pics]: its poster; for a strip those of all its films. */
    fun draw(cv: Canvas, k: Card, w: Float, t: Float, pics: List<Bitmap?>, mv: Moves = Moves.NONE) {
        cv.save(); cv.scale(w / W, w / W)
        when (k.look) { Look.PASS -> pass(cv, k, t, pics.firstOrNull(), mv); Look.STRIP -> strip(cv, k, t, pics); else -> film(cv, k, t, pics.firstOrNull(), mv) }
        cv.restore()
    }

    private fun name(cv: Canvas, t: Title, x: Float, y: Float, scale: Float = 1f) { cv.save(); cv.translate(x, y); if (scale != 1f) cv.scale(scale, scale); fill.color = -1; cv.drawPath(t.path, fill); cv.restore() }

    private fun film(cv: Canvas, k: Card, t: Float, pic: Bitmap?, mv: Moves) {
        val cut = lerp(CUT, SCUT, t); val h = lerp(H, SH, t); val round = lerp(16f, 9 * K, t); val bite = lerp(6f, 5 * K, t); val seed = k.key.hashCode(); val rough = lerp(3.8f, 6f, t)
        val loose = k.look == Look.SEEN || k.look == Look.LEFT; val hang = k.look == Look.HALF; val off = mv.tear > 0 || mv.fall > 0
        val torn = loose || hang || off; val large = 1 - part(t, 0f, .42f); val small = part(t, .5f, .95f)
        if (!torn) shadow(cv, 0f, 0f, W, h, round) // still one piece
        // the stub: joined, hanging on its last corner, or lying loose under the ticket
        if (!loose || (small > 0 && mv.fall == 0f)) {
            cv.save()
            if (loose) { cv.translate(0f, lerp(70f, 3.2f, t)); cv.rotate(if (seed and 1 == 0) 1.3f else -1.4f, W / 2, cut) }
            else if (hang || off) {
                val turn = (if (hang) lerp(3f, 3.6f, t) else 0f) + mv.tear * 13f + mv.fall * 46f
                cv.translate(-mv.fall * 60f, (if (hang) lerp(3f, 7f, t) else 0f) + mv.tear * 5f + mv.fall * mv.fall * 760f); cv.rotate(-turn, W - 8, cut)
            }
            val see = (if (loose) small else 1f) * (1 - part(mv.fall, .55f, 1f))
            if (torn) shadow(cv, 0f, cut + 3, W, h, lerp(11f, 9 * K, t), see)
            piece(p1, cut - (if (torn) 0f else .8f), h, lerp(if (torn) 11f else 16f, 9 * K, t), bite, true, false, 0f, seed, if (torn) rough else 0f)
            fill.color = PAPER; fill.alpha = (see * 255).toInt(); cv.drawPath(p1, fill)
            if (!torn) { m.setTranslate(0f, cut); fold.setLocalMatrix(m); over.shader = fold; cv.drawPath(p1, over); over.shader = null }
            stub(cv, k, t, cut, large * see, small * see)
            cv.restore()
        }
        if (torn) shadow(cv, 0f, 0f, W, cut - 2, round)
        piece(p1, 0f, cut, round, bite, false, true, if (torn) rough else 0f, seed)
        fill.color = PAPER; if (torn) { cv.save(); cv.translate(0f, lerp(1.4f, 2.6f, t)); cv.drawPath(p1, fill); cv.restore() } // the white of torn paper
        poster(cv, p1, pic, 0f, cut, if (k.look == Look.ADVANCE) .16f else if (k.look == Look.LEFT) .34f else 0f)
        val n = title(k.title, W * (if (playable(k)) .64f else .82f), 54f, 47f, 38f, 30f)
        val facts = if (k.look == Look.LEFT) "GAVE UP · ${left(k)} LEFT" else k.facts
        name(cv, n, lerp(23f, 9 * K, t), cut - lerp(if (facts.isEmpty()) 26f else 44f, 10 * K, t))
        words(cv, facts, 24f, cut - 20f, 11f, 0xE6FFFFFF.toInt(), large)
        if (!torn) perforation(cv, cut, INK, .5f, lerp(1f, .9f * K, t))
        for (i in 0 until (if (k.times > 1) min(k.times, 6) else 0)) hole(cv, W - lerp(28f, 34f, t) - i * lerp(28f, 34f, t), lerp(28f, 34f, t), lerp(9f, 11f, t))
        if (playable(k)) key(cv, W - 46, cut - 48, 29f, false, mv.press, large)
    }

    private fun left(k: Card) = if (k.left < 100) "${k.left} MIN" else length(k.left)

    private fun stub(cv: Canvas, k: Card, t: Float, y: Float, large: Float, small: Float) {
        if (large > .01f) {
            fun lines(n: String, a: String, b: String, r1: String, r2: String) {
                val x = 22 + figure(cv, n, 22f, y + 75, 50f, large) + 8
                words(cv, a, x, y + 54, 11f, INK, large); words(cv, b, x, y + 72, 11f, MUT, large); words(cv, r1, W - 22, y + 54, 11f, INK, large, Paint.Align.RIGHT); words(cv, r2, W - 22, y + 72, 11f, MUT, large, Paint.Align.RIGHT)
            }
            when {
                k.look == Look.HALF -> {
                    lines(long(k.left), if (k.left < 60) "MIN" else "HOURS", "LEFT", k.began?.let(::day) ?: "", if (k.began != null) "STARTED" else "")
                    fill.color = 0xFFD8D3C6.toInt(); fill.alpha = (large * 255).toInt(); cv.drawRoundRect(22f, y + 92, W - 22, y + 98, 3f, 3f, fill); fill.color = RED; fill.alpha = (large * 255).toInt(); cv.drawRoundRect(22f, y + 92, 22 + (W - 44) * k.share.coerceIn(.02f, 1f), y + 98, 3f, 3f, fill)
                }
                k.look == Look.ADVANCE -> lines("${k.toGo}", if (k.toGo == 1) "DAY" else "DAYS", "TO GO", k.out?.let(::day) ?: "", "CHANGE")
                k.look == Look.WAITING && k.minutes > 0 -> lines(long(k.minutes), if (k.minutes < 60) "MINUTES" else "HOURS", "LONG", "NO. ${k.number}", "ADMIT ONE")
                else -> { bars(cv, 24f, y + 24, W - 24, y + 62, k.no, 2f, large); words(cv, if (k.look == Look.DONE) "PULL TO TEAR" else "ADMIT ONE", 24f, y + 86, 11f, INK, large); words(cv, "NO. ${k.number}", W - 24, y + 86, 11f, MUT, large, Paint.Align.RIGHT) }
            }
        }
        if (small > .01f) {
            fun under(s: String) = words(cv, s, W / 2, y + 33 * K, 8 * K, INK, small, Paint.Align.CENTER)
            when (k.look) {
                Look.HALF -> {
                    fill.color = 0xFFD8D3C6.toInt(); fill.alpha = (small * 255).toInt(); cv.drawRoundRect(11 * K, y + 14 * K, 87 * K, y + 18 * K, 2 * K, 2 * K, fill); fill.color = RED; fill.alpha = (small * 255).toInt(); cv.drawRoundRect(11 * K, y + 14 * K, (11 + 76 * k.share.coerceIn(.05f, 1f)) * K, y + 18 * K, 2 * K, 2 * K, fill)
                    under("${left(k)} LEFT")
                }
                Look.ADVANCE -> {
                    val x = 11 * K + figure(cv, "${k.toGo}", 11 * K, y + 27.5f * K, 22 * K, small) + 4 * K
                    words(cv, if (k.toGo == 1) "DAY" else "DAYS", x, y + 18.5f * K, 7.6f * K, INK, small); words(cv, k.out?.let(::day) ?: "", x, y + 27.5f * K, 7.6f * K, MUT, small)
                }
                else -> {
                    bars(cv, 11 * K, y + 9 * K, 87 * K, y + 23 * K, k.no, K, small)
                    under(when (k.look) { Look.WAITING -> listOfNotNull(k.number, length(k.minutes)).joinToString(" · "); Look.LEFT -> "GAVE UP"; else -> "${k.number} · ${k.day?.let(::day) ?: ""}" })
                }
            }
        }
    }

    private fun pass(cv: Canvas, k: Card, t: Float, pic: Bitmap?, mv: Moves) {
        val s = k.pass!!; val h = lerp(H, SH, t); val head = lerp(HEAD, SCUT, t); val round = lerp(16f, 9 * K, t); val large = 1 - part(t, 0f, .42f); val small = part(t, .5f, .95f)
        shadow(cv, 0f, 0f, W, h, round)
        piece(p1, 0f, h, round, 0f, false, false, 0f, 0); fill.color = PAPER; cv.drawPath(p1, fill)
        // the picture ends straight, its upper corners are round
        p1.rewind(); p1.moveTo(0f, head); p1.lineTo(0f, round); p1.arcTo(0f, 0f, 2 * round, 2 * round, 180f, 90f, false); p1.lineTo(W - round, 0f); p1.arcTo(W - 2 * round, 0f, W, 2 * round, -90f, 90f, false); p1.lineTo(W, head); p1.close()
        poster(cv, p1, pic, 0f, head)
        val n = title(k.title, W * .82f, 54f, 40f, 34f, 28f); val z = lerp(if (n.lines > 2) .8f else if (n.lines > 1) .86f else 1f, 1f, t)
        name(cv, n, lerp(23f, 9 * K, t), head - lerp(42f, 10 * K, t), z)
        words(cv, k.facts, 24f, head - 19, 11f, 0xE6FFFFFF.toInt(), large)
        val (at, r) = holes(s.size, t); val fig = min(15f, r * .78f)
        for (i in at.indices) {
            val e = s.from + i; val (x, y) = at[i]; val moving = mv.hole == e
            val open = if (e in mv.veil) 0f else if (moving) mv.punch.coerceAtMost(.35f) / .35f else if (e in s.holes) 1f else 0f
            if (open < 1f) {
                val next = e == s.next && !moving
                line.color = if (next) RED else HAIR; line.strokeWidth = (if (next) 2.6f else 1.3f) * lerp(1f, if (next) 1.5f else 1.7f, t); cv.drawCircle(x, y, r, line)
                words(cv, "$e", x, y + fig * .36f, fig, if (next) RED else MUT, large, Paint.Align.CENTER)
            }
            if (open > 0f) hole(cv, x, y, r * open)
        }
        if (large > .01f) {
            fill.color = 0xFFD3CEC0.toInt(); fill.alpha = (large * 255).toInt(); cv.drawRect(22f, 418f, W - 22, 419f, fill)
            val next = s.next?.let { if (it in mv.veil) mv.veil.min() else it }
            val x = 22 + figure(cv, "${next ?: s.size}", 22f, 476f, 36f, large) + 8
            words(cv, if (next != null) "NEXT" else "EPISODES", x, 456f, 11f, INK, large); words(cv, if (next != null) "EPISODE" else "ALL SEEN", x, 474f, 11f, MUT, large)
            if (k.play != null) key(cv, W - 46, 462f, 27f, true, mv.press, large)
            else { words(cv, "${s.holes.size} / ${s.size}", W - 22, 456f, 11f, INK, large, Paint.Align.RIGHT); words(cv, k.day?.let(::day) ?: (length(s.left * s.minutes)?.let { "$it LEFT" } ?: ""), W - 22, 474f, 11f, MUT, large, Paint.Align.RIGHT) }
        }
        words(cv, "${if (s.part) "EP" else "S${s.season}"} · ${s.holes.size} / ${s.size}", W / 2, h - 5 * K, 7.6f * K, INK, small, Paint.Align.CENTER)
        // what was punched out drops away
        if (mv.hole > 0 && mv.punch < 1f && mv.hole in s.from..s.to) {
            val (x, y) = at[mv.hole - s.from]; val f = part(mv.punch, .2f, 1f)
            if (f > 0f) { cv.save(); cv.translate(x + f * 16, y - 26 * f + 250 * f * f); cv.rotate(150 * f); cv.scale(1f, 1 - .55f * kotlin.math.abs(kotlin.math.sin(f * 7))); fill.color = 0xFFE9E5DA.toInt(); fill.alpha = ((1 - part(f, .6f, 1f)) * 255).toInt(); cv.drawCircle(0f, 0f, r * .96f, fill); cv.restore() }
        }
    }

    private fun strip(cv: Canvas, k: Card, t: Float, pics: List<Bitmap?>) {
        val cut = lerp(STRIP, SCUT, t); val h = lerp(H, SH, t); val round = lerp(16f, 9 * K, t); val bite = lerp(6f, 4 * K, t); val seed = k.key.hashCode(); val rough = lerp(3.8f, 6f, t); val n = k.strip.size; val band = cut / n
        val large = 1 - part(t, 0f, .42f); val small = part(t, .5f, .95f)
        if (small > 0) {
            cv.save(); cv.translate(0f, lerp(70f, 3.2f, t)); cv.rotate(-1.2f, W / 2, cut); shadow(cv, 0f, cut + 3, W, h, 9 * K, small)
            piece(p1, cut, h, 9 * K, bite, true, false, 0f, seed, rough); fill.color = PAPER; fill.alpha = (small * 255).toInt(); cv.drawPath(p1, fill)
            bars(cv, 11 * K, cut + 9 * K, 87 * K, cut + 23 * K, k.no, K, small); words(cv, "$n FILMS · ${k.day?.let(::day) ?: ""}", W / 2, cut + 33 * K, 7.4f * K, INK, small, Paint.Align.CENTER); cv.restore()
        }
        shadow(cv, 0f, 0f, W, cut - 2, round)
        k.strip.forEachIndexed { i, f ->
            val y = i * band; val last = i == n - 1
            piece(p1, y, y + band + (if (last) 0f else .6f), round, bite, i > 0, true, if (last) rough else 0f, seed)
            if (last) { fill.color = PAPER; cv.save(); cv.translate(0f, lerp(1.4f, 2.6f, t)); cv.drawPath(p1, fill); cv.restore() }
            poster(cv, p1, pics.getOrNull(i), y, y + band)
            val room = STRIP / n; val size = min(40f, room * .27f); val z = title(f.title, W * .82f, size, size * .8f, size * .62f); val fit = lerp(1f, .86f * SCUT / STRIP, t)
            name(cv, z, lerp(20f, 8 * K, t), y + band - lerp(min(34f, room * .3f), 6 * K, t), lerp(1f, max(fit, .8f), t))
            words(cv, f.run?.let { r -> if (last) "${clock(r.sittings.last().start, zone)} – ${clock(r.end, zone)}" else clock(r.sittings.last().start, zone) } ?: "", 21f, y + band - min(15f, room * .12f), 10.5f, 0xE6FFFFFF.toInt(), large)
        }
        for (i in 1 until n) perforation(cv, i * band, -1, .95f, lerp(1.6f, .8f * K, t))
    }

    /** The small ticket as a picture, [px] pixels wide, with room for its shadow around it. */
    fun small(k: Card, px: Int, pics: List<Bitmap?>): Bitmap {
        val e = edge(px); val b = Bitmap.createBitmap(px + 2 * e, ceil(px * SH / W).toInt() + 2 * e, Bitmap.Config.ARGB_8888)
        val was = board; board = null; val cv = Canvas(b); cv.translate(e.toFloat(), e.toFloat()); draw(cv, k, px.toFloat(), 1f, pics); board = was
        return b
    }
    fun edge(px: Int) = (px * .11f).toInt()

    /** A ticket lying down, [w] pixels wide and [h] units high. [stub]: still on it; else it's torn off. */
    fun lying(cv: Canvas, name: String, sub: String, seed: Int, w: Float, h: Float, b: Bitmap?, stub: Boolean) {
        cv.save(); cv.scale(w / W, w / W); val cut = if (stub) W - 70 else W; val r = 13f; val d = 6f
        shadow(cv, 0f, 0f, if (stub) W else W - 3, h, r)
        fun end(p: Path, x: Float, torn: Boolean) { // from the top to the bottom, a quarter bite at both ends
            p.lineTo(x - d, 0f); p.arcTo(x - d, -d, x + d, d, 180f, -90f, false)
            if (torn) { var q = seed and 0xFFFF or 1; for (i in 1 until 44) { q = (q * 16807L % 2147483647L).toInt(); p.lineTo(x - 3.8f * (q % 1000) / 1000f, d + (h - 2 * d) * i / 44) } }
            p.lineTo(x, h - d); p.arcTo(x - d, h - d, x + d, h + d, 270f, -90f, false)
        }
        if (stub) {
            p1.rewind(); p1.moveTo(cut + d, 0f); p1.lineTo(W - r, 0f); p1.arcTo(W - 2 * r, 0f, W, 2 * r, -90f, 90f, false); p1.lineTo(W, h - r); p1.arcTo(W - 2 * r, h - 2 * r, W, h, 0f, 90f, false); p1.lineTo(cut + d, h)
            p1.arcTo(cut - d, h - d, cut + d, h + d, 0f, -90f, false); p1.lineTo(cut - .6f, h - d); p1.lineTo(cut - .6f, d); p1.lineTo(cut, d); p1.arcTo(cut - d, -d, cut + d, d, 90f, -90f, false); p1.close(); fill.color = PAPER; cv.drawPath(p1, fill)
            var a = 0f; var q = 5 + (seed and 63) * 7; fill.color = INK
            while (true) { q = (q * 131 + 17) % 97; val t = (.8f + q % 3 * .75f) * 1.3f; if (15 + a + t > h - 15) break; cv.drawRect(cut + 27, 15 + a, cut + 47, 15 + a + t, fill); a += t + (1 + q % 2 * .8f) * 1.3f }
            fun side(x: Float, t: String) { cv.save(); cv.translate(x, h / 2); cv.rotate(90f); words(cv, t, 0f, 0f, 8.6f, INK, 1f, Paint.Align.CENTER); cv.restore() }
            side(cut + 14, "ADMIT ONE"); side(W - 13, "NEW TICKET")
        }
        p1.rewind(); p1.moveTo(r, 0f); end(p1, cut, !stub); p1.lineTo(r, h); p1.arcTo(0f, h - 2 * r, 2 * r, h, 90f, 90f, false); p1.lineTo(0f, r); p1.arcTo(0f, 0f, 2 * r, 2 * r, 180f, 90f, false); p1.close()
        if (!stub) { fill.color = PAPER; cv.save(); cv.translate(1.6f, 0f); cv.drawPath(p1, fill); cv.restore() }
        // lying down, a poster shows the part where the faces are
        val z = max(cut / (b?.width ?: 1), h / (b?.height ?: 1)); if (b == null) { m.setScale(1f, h); none.setLocalMatrix(m); over.shader = none; cv.drawPath(p1, over) }
        else { m.setScale(z, z); m.postTranslate((cut - b.width * z) / 2, (h - b.height * z) * .32f); val sh = shaders[b] ?: BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { shaders.put(b, it) }; sh.setLocalMatrix(m); pic.shader = sh; cv.drawPath(p1, pic) }
        m.setScale(1f, h); fade.setLocalMatrix(m); over.shader = fade; cv.drawPath(p1, over); m.setScale(cut, h); shine.setLocalMatrix(m); over.shader = shine; cv.drawPath(p1, over); over.shader = null
        val t = title(name, cut - 34, h * .2f, h * .155f, h * .12f); name(cv, t, 16f, h - 30); words(cv, sub, 17f, h - 13, 9.6f, 0xE6FFFFFF.toInt(), 1f)
        if (stub) { line.color = INK; line.alpha = 128; line.strokeWidth = 1f; for (i in 0 until 16) { val y = 10 + i * (h - 20) / 16; cv.drawLine(cut, y, cut, y + (h - 20) / 32, line) } }
        cv.restore()
    }

    /** The other side: plain paper with the same holes, [h] units high. */
    fun back(cv: Canvas, w: Float, h: Float, times: Int) {
        cv.save(); cv.scale(w / W, w / W); shadow(cv, 0f, 0f, W, h, 16f); piece(p1, 0f, h, 16f, 0f, false, false, 0f, 0); fill.color = 0xFFF3EFE4.toInt(); cv.drawPath(p1, fill)
        for (i in 0 until (if (times > 1) min(times, 6) else 0)) hole(cv, W - 28f - i * 28f, 28f, 9f)
        cv.restore()
    }

    /** A tiny one for the row under the pile: only its poster, [w] by [h]. */
    fun tiny(cv: Canvas, k: Card, w: Float, h: Float, b: Bitmap?, u: Float) {
        val r = 6 * u; p1.rewind(); p1.moveTo(r, 0f); p1.lineTo(w - r, 0f); p1.arcTo(w - 2 * r, 0f, w, 2 * r, -90f, 90f, false)
        if (k.look == Look.SEEN || k.look == Look.STRIP || k.look == Look.LEFT) { p1.lineTo(w, h); var q = k.key.hashCode() and 0xFFFF or 1; for (i in 1..14) { q = (q * 16807L % 2147483647L).toInt(); p1.lineTo(w - w * i / 14.5f, h - 2.6f * u * (q % 1000) / 1000f) }; p1.lineTo(0f, h) }
        else { p1.lineTo(w, h - r); p1.arcTo(w - 2 * r, h - 2 * r, w, h, 0f, 90f, false); p1.lineTo(r, h); p1.arcTo(0f, h - 2 * r, 2 * r, h, 90f, 90f, false) }
        p1.lineTo(0f, r); p1.arcTo(0f, 0f, 2 * r, 2 * r, 180f, 90f, false); p1.close()
        fill.color = 0; for (i in 1..3) { fill.alpha = 16; fill.style = Paint.Style.FILL_AND_STROKE; fill.strokeWidth = i * 1.4f * u; cv.save(); cv.translate(0f, 1.2f * u); cv.drawPath(p1, fill); cv.restore() }; fill.style = Paint.Style.FILL
        if (b == null) { m.setScale(1f, h); none.setLocalMatrix(m); over.shader = none; cv.drawPath(p1, over); over.shader = null }
        else { val s = max(w / b.width, h / b.height); m.setScale(s, s); m.postTranslate((w - b.width * s) / 2, (h - b.height * s) * .3f); val sh = shaders[b] ?: BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { shaders.put(b, it) }; sh.setLocalMatrix(m); pic.shader = sh; cv.drawPath(p1, pic) }
        if (k.look == Look.ADVANCE) {
            p2.rewind(); val y = h - 20 * u; p2.moveTo(0f, y); p2.lineTo(w, y); p2.lineTo(w, h - r); p2.arcTo(w - 2 * r, h - 2 * r, w, h, 0f, 90f, false); p2.lineTo(r, h); p2.arcTo(0f, h - 2 * r, 2 * r, h, 90f, 90f, false); p2.close()
            fill.color = PAPER; cv.drawPath(p2, fill); words(cv, "${k.toGo} D", w / 2, h - 6.5f * u, 9.5f * u, INK, 1f, Paint.Align.CENTER)
        }
    }
}

/** The posters at hand. */
object Posters {
    private class One(val b: Bitmap?, val wide: Int)
    private val kept = object : LruCache<String, One>(72 * 1024) { override fun sizeOf(k: String, v: One) = (v.b?.byteCount ?: 1024) / 1024 }
    /** counts on when a poster was changed, so whatever shows one looks again */
    val round = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** The best there is right now, whatever its size; null while there is none. */
    fun now(id: String): Bitmap? = kept[id]?.b
    fun has(id: String, px: Int) = kept[id]?.let { it.wide >= px } == true
    /** Reads it at least [px] wide, if the file is. */
    fun load(c: Context, id: String, px: Int): Bitmap? {
        kept[id]?.let { if (it.wide >= px) return it.b }
        val b = TicketArt.poster(c, id, px)?.also { it.setHasMipMap(true); it.prepareToDraw() }
        kept.put(id, One(b, px)); return b
    }
    fun changed(id: String) { kept.remove(id); round.value++ }
    fun forget() { kept.evictAll(); round.value++ }
    /** Whether the file is there. */
    fun known(c: Context, id: String) = LinkArt.coverFile(c, id).exists()
    fun of(k: Card) = if (k.strip.isEmpty()) listOf(k.poster) else k.strip.map { it.poster }
}
