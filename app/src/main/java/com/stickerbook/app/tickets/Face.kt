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
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.at
import com.stickerbook.app.todo.TodoFonts
import com.stickerbook.app.work.Led
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** What is moving on a ticket right now. */
class Moves(
    /** how far the paper is pulled down, 0 to 1, and how far it has fallen once it is off */
    val tear: Float = 0f, val fall: Float = 0f,
    /** the play key held down, 0 to 1 */
    val press: Float = 0f,
    /** a hole of a pass being punched (or filled in), and how far */
    val hole: Int = 0, val punch: Float = 1f,
    /** holes that are there but not shown yet */
    val veil: Set<Int> = emptySet(),
    /** the paper pulled up over the poster, 0 to 1, and how much further it makes room for the keyboard */
    val up: Float = 0f, val lift: Float = 0f,
    /** new paper coming in from below; 1: it's there */
    val rise: Float = 1f,
    /** the film of a marathon that is large, the one before it, and how far the new one is there */
    val pick: Int = -1, val was: Int = -1, val mix: Float = 1f,
    /** a show that was just torn off: how far its poster has come down to where the paper of a seen one begins; -1: nothing of the kind */
    val down: Float = -1f,
) { companion object { val NONE = Moves() } }

/**
 * Draws a ticket at any size between the large one (t = 0), which fills the screen, and the small one in the overview (t = 1), so that
 * one can grow out of the other: the poster as it is, and paper with a perforated edge. Everything is in units of a screen 412 wide.
 * One of these belongs to one thread.
 */
class Face(private val c: Context, private val zone: ZoneId = ZoneId.systemDefault()) {
    companion object {
        const val W = 412f
        /** a small ticket is measured in 116 units */
        private const val K = W / 116f
        const val SH = 204f * K; private const val SCUT = 170f * K
        /** a small one without its paper */
        const val SHORT = 176f * K
        /** where the paper begins when it's pulled up */
        const val UP = 226f
        /** the turning point of a ticket on its way to the overview */
        const val PIVOT = 300f
        private const val N = 64
        private val TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US); private val HOUR = DateTimeFormatter.ofPattern("h:mm", Locale.US)
        private val DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH); private val LONG = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH); private val EVENING = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
        fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
        private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
        /** Tickets are made of the same grey as every other screen and widget, which goes with the time of the day. In the dark the screen is black, and a ticket just light enough to lie on it. */
        fun paper(dark: Boolean): Int { val at = System.currentTimeMillis() / 60_000 * 2 + (if (dark) 1 else 0); told?.let { if (it.first == at) return it.second }; return (if (dark) Pal.DARK.paper else Pal.LIGHT.at(TodoArt.hourNow()).bg).also { told = at to it } }
        fun ink(dark: Boolean) = if (dark) 0xFFEFEDE6.toInt() else 0xFF26251F.toInt()
        @Volatile private var told: Pair<Long, Int>? = null
        private const val STEP = 20f; private const val COLS = 21; private const val ROWS = 56
        /** its dot grid, row by row */
        private val dots = FloatArray(COLS * ROWS * 2) { (if (it % 2 == 0) it / 2 % COLS else it / 2 / COLS) * STEP + (if (it % 2 == 0) 6f else 18f) }

        /** Where the paper of a large ticket begins, on a screen whose slider lies at [bar]. [row]: whether the small posters of the others lie on it, 0 to 1. */
        fun cut(k: Card, bar: Float, row: Float = 0f) = bar - when (k.look) { Look.PASS -> pass(k.bare, row); Look.STRIP -> lerp(260f, 306f, row); else -> film(k.bare, row) }
        private fun pass(bare: Boolean, row: Float) = lerp(364f, if (bare) 389f else 377f, row)
        private fun film(bare: Boolean, row: Float) = lerp(216f, if (bare) 262f else 246f, row)
        /** How much closer to the edge of the paper everything on it is, to make room for that row. */
        fun lift(k: Card, row: Float) = row * when (k.look) { Look.PASS -> if (k.bare) 2f else 14f; Look.STRIP -> 16f; else -> if (k.bare) 10f else 26f }
        fun loose(k: Card) = k.look == Look.SEEN || k.look == Look.LEFT || k.look == Look.STRIP
        /** Its paper can be pulled off. */
        fun stub(k: Card) = k.look == Look.DONE || k.look == Look.WAITING || k.look == Look.HALF || k.full
        fun playable(k: Card) = k.play != null && (k.look == Look.WAITING || k.look == Look.HALF || k.look == Look.PASS)
        /** The middle of the play key, down from the cut, and its size. */
        fun key(k: Card) = if (k.look == Look.PASS) Triple(W - 55, 55f, 31f) else Triple(W - 62, 84f, 38f)
        /** The reminder key of a film that isn't out: left, top, right, bottom, down from the cut. */
        val REMIND = RectF(W - 164, 60f, W - 24, 108f)

        /** The small posters of a marathon: how wide, and from one to the next. */
        fun row(n: Int) = if (n <= 3) 72f to 124f else if (n == 4) 72f to 96f else 58f to 75f

        /** Where the holes of a pass are, down from the cut: the middle of each and the size, large or small. */
        fun holes(n: Int, row: Float = 0f): Pair<List<Pair<Float, Float>>, Float> {
            val l = 20f; val top = 106f; val w = W - 40; val h = lerp(214f, 179f, row); val most = 66f
            val cols = (2..14).maxByOrNull { min(min(w / it, h / ceil(n / it.toFloat())), most) - it * .001f }!!; val rows = ceil(n / cols.toFloat())
            val px = min(w / cols, most * 1.06f); val py = min(h / rows, most); val x = l + (w - px * cols) / 2 + px / 2; val y = top + (h - py * rows) / 2 + py / 2
            return (0 until n).map { x + it % cols * px to y + it / cols * py } to min(px, py) * .37f
        }

        fun clock(at: Long, zone: ZoneId = ZoneId.systemDefault()): String = Instant.ofEpochMilli(at).atZone(zone).format(TIME)
        fun day(d: LocalDate): String = d.format(DAY).uppercase()
        /** "2:12", "52" */
        fun long(minutes: Int) = if (minutes < 60) "$minutes" else "${minutes / 60}:%02d".format(Locale.US, minutes % 60)

        /** The perforated edge from the left to the right at [y]: half circles are missing, evenly around the middle. */
        fun scallop(p: Path, y: Float, w: Float, pitch: Float, r: Float, down: Boolean = true) {
            val n = floor((w / 2 - r) / pitch).toInt()
            for (i in -n..n) { val x = w / 2 + i * pitch; p.lineTo(x - r, y); p.arcTo(x - r, y - r, x + r, y + r, 180f, if (down) -180f else 180f, false) }
            p.lineTo(w, y)
        }

        private class Title(val path: Path, val size: Float, val lines: Int)
        private val titles = LruCache<String, Title>(300)

        // the soft shadow, made once and stretched; it is empty where the ticket is
        private const val PAD = 24f; private const val CORNER = 48f; private const val SIDE = 100f; private const val R = 20f
        private val shade: Bitmap by lazy {
            val b = Bitmap.createBitmap((SIDE * 2).toInt(), (SIDE * 2).toInt(), Bitmap.Config.ARGB_8888); val cv = Canvas(b); cv.scale(2f, 2f)
            fun blur(dy: Float, r: Float, a: Int) = cv.drawRoundRect(PAD, PAD + dy, SIDE - PAD, SIDE - PAD + dy, R, R, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a shl 24; maskFilter = BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL) })
            blur(1f, 2f, 0x3A); blur(5f, 11f, 0x38)
            cv.drawRoundRect(PAD + 1.6f, PAD + 1.6f, SIDE - PAD - 1.6f, SIDE - PAD - 1.6f, R - 1.6f, R - 1.6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) })
            b
        }
    }

    /** The screen in these units: its height, and where its slider lies. */
    var tall = 906f; var bar = 810f
    /** whether the row of small posters lies on its paper, 0 to 1 */
    var row = 0f
    var dark = false
    /** What is seen through a hole; null: a real one, for a picture that lies on something later. */
    var board: Int? = null
    /** the time the end of a film is counted from */
    var now = 0L
    /** the film's own lettering, ready for this paper; null: its name in plain letters */
    var letters: Bitmap? = null

    private val paper get() = paper(dark)
    private val ink get() = ink(dark)
    private val mut get() = if (dark) Pal.DARK.mut else 0xFF5F5C52.toInt()
    private val hair get() = if (dark) 0xFF45433C.toInt() else 0xFFBFBBAF.toInt()
    private val key get() = if (dark) Pal.DARK.knob else 0xFFF4F2EC.toInt()
    private val rest get() = if (dark) Pal.DARK.knob else 0xFFCBC7BB.toInt()
    private val red get() = if (dark) 0xFFFF5A3C.toInt() else 0xFFE8442A.toInt()

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG); private val pic = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val soft = Paint(Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1.5f; strokeCap = Paint.Cap.ROUND }
    private val gone = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { typeface = TodoFonts.medium(c) }
    private val name = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = TicketArt.title(c); letterSpacing = .012f }
    private val print = Led.print(c, 11f, 0xFF26251F.toInt(), .06f).apply { isSubpixelText = true; isLinearText = true }
    private val lip = LinearGradient(0f, 0f, 0f, 14f, 0, 0x38000000, Shader.TileMode.CLAMP) // the paper lies on the poster
    private val none = LinearGradient(0f, 0f, 0f, 1f, 0xFF5A4A40.toInt(), 0xFF1D1714.toInt(), Shader.TileMode.CLAMP)
    private val over = Paint(Paint.ANTI_ALIAS_FLAG); private val m = Matrix(); private val p1 = Path(); private val p2 = Path(); private val box = RectF(); private val src = Rect()
    private val shaders = LruCache<Bitmap, BitmapShader>(10)
    private fun shader(b: Bitmap) = shaders[b] ?: BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { shaders.put(b, it) }

    /** The film's name as a drawing, for a ticket without a poster. */
    private fun title(t: String, wide: Float, vararg sizes: Float): Title {
        val k = "$t|$wide|${sizes[0]}"
        return titles[k] ?: run {
            val l = TicketArt.lines(t.uppercase(), name, wide, sizes); val path = Path(); val one = Path()
            l.forEachIndexed { i, s -> one.rewind(); name.getTextPath(s, 0, s.length, 0f, -(l.size - 1 - i) * name.textSize * 1.07f, one); path.addPath(one) }
            Title(path, name.textSize, l.size)
        }.also { titles.put(k, it) }
    }

    private fun shadow(cv: Canvas, l: Float, t: Float, r: Float, b: Float, round: Float, alpha: Float = 1f) {
        if (alpha <= .01f) return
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

    /** The poster's outline: round at the top, straight or torn at [y]. */
    private fun top(p: Path, y: Float, round: Float, ragged: Float, seed: Int) {
        p.rewind(); p.moveTo(0f, y); p.lineTo(0f, round); p.arcTo(0f, 0f, 2 * round, 2 * round, 180f, 90f, false); p.lineTo(W - round, 0f); p.arcTo(W - 2 * round, 0f, W, 2 * round, -90f, 90f, false); p.lineTo(W, y)
        if (ragged > 0) rag(p, W, 0f, y, ragged, seed); p.close()
    }

    /** The paper from [y] to [b]: perforated or torn at the top. */
    private fun sheet(p: Path, y: Float, b: Float, round: Float, t: Float, ragged: Float, seed: Int) {
        p.rewind(); p.moveTo(0f, y); if (ragged > 0) rag(p, 0f, W, y, -ragged, seed xor 0x5A5) else scallop(p, y, W, lerp(18f, 9f * K, t), lerp(5f, 2.5f * K, t))
        p.lineTo(W, b - round); p.arcTo(W - 2 * round, b - 2 * round, W, b, 0f, 90f, false); p.lineTo(round, b); p.arcTo(0f, b - 2 * round, 2 * round, b, 90f, 90f, false); p.close()
    }

    /** The poster in the outline [p], as wide as the ticket and at least [y] high. [at]: which part of a taller one is seen, 0 the top. */
    private fun poster(cv: Canvas, p: Path, b: Bitmap?, y: Float, at: Float, alpha: Float = 1f) {
        if (alpha <= .01f) return
        if (b == null) { m.setScale(1f, y); none.setLocalMatrix(m); over.shader = none; over.alpha = (alpha * 255).toInt(); cv.drawPath(p, over); over.shader = null; over.alpha = 255 }
        else { val s = max(W / b.width, y / b.height); m.setScale(s, s); m.postTranslate((W - b.width * s) / 2, (y - b.height * s) * at); val sh = shader(b); sh.setLocalMatrix(m); pic.shader = sh; pic.alpha = (alpha * 255).toInt(); cv.drawPath(p, pic); pic.alpha = 255 }
    }
    /** Without a poster there is at least its name. */
    private fun name(cv: Canvas, k: String, y: Float, alpha: Float = 1f) { if (alpha <= .01f) return; val t = title(k, W * .82f, 66f, 54f, 44f, 34f); cv.save(); cv.translate(26f, y - 30); fill.color = -1; fill.alpha = (alpha * 255).toInt(); cv.drawPath(t.path, fill); cv.restore() }

    private fun words(cv: Canvas, t: String, x: Float, y: Float, size: Float, color: Int, alpha: Float, align: Paint.Align = Paint.Align.LEFT, wide: Float = 0f) {
        if (alpha <= .01f || t.isEmpty()) return
        print.textSize = size; if (wide > 0) while (print.measureText(t) > wide && print.textSize > 7f) print.textSize -= .25f
        print.color = color; print.alpha = ((color ushr 24) * alpha).toInt(); print.textAlign = align
        cv.drawText(t, if (align == Paint.Align.CENTER) x + size * .03f else x, y, print)
    }
    private fun figure(cv: Canvas, t: String, x: Float, y: Float, size: Float, alpha: Float, color: Int = ink, tight: Float = -.04f, wide: Float = 0f) {
        if (alpha <= .01f) return
        big.letterSpacing = tight; big.textSize = size; big.color = color; big.alpha = (alpha * 255).toInt(); if (wide > 0) while (big.measureText(t) > wide && big.textSize > 9f) big.textSize -= .5f
        cv.drawText(t, x, y, big)
    }
    private fun hole(cv: Canvas, x: Float, y: Float, r: Float) {
        val b = board; if (r <= .2f) return
        if (b == null) { cv.drawCircle(x, y, r, gone); return }
        fill.color = 0xFF000000.toInt() or (((b shr 16 and 255) * .72f).toInt() shl 16) or (((b shr 8 and 255) * .72f).toInt() shl 8) or ((b and 255) * .72f).toInt(); cv.drawCircle(x, y, r, fill) // the paper's edge throws a little shade
        fill.color = b; cv.drawCircle(x, y + r * .07f, r * .95f, fill)
    }
    /** A hole in the paper: the poster shows through it. [y0]: where the poster under the paper begins. */
    private fun peep(cv: Canvas, b: Bitmap?, x: Float, y: Float, r: Float, y0: Float) {
        if (r <= .2f) return
        if (b == null) { fill.color = 0xFF3A302A.toInt(); cv.drawCircle(x, y, r, fill); return }
        val s = W / b.width; val sh = shader(b); m.setScale(s, s); m.postTranslate(0f, y0); sh.setLocalMatrix(m); pic.shader = sh; cv.drawCircle(x, y, r, pic)
        fill.color = 0x70000000; cv.drawCircle(x, y, r, fill); cv.drawCircle(x, y + r * .08f, r * .94f, pic)
    }
    private fun bars(cv: Canvas, l: Float, t: Float, r: Float, b: Float, no: Int, unit: Float, alpha: Float) {
        if (alpha <= .01f) return
        fill.color = ink; fill.alpha = (alpha * 255).toInt(); var a = 0f; var q = 5 + no * 7
        while (true) { q = (q * 131 + 17) % 97; val w = (.8f + q % 3 * .75f) * unit; if (l + a + w > r) break; cv.drawRect(l + a, t, l + a + w, b, fill); a += w + (1 + q % 2 * .8f) * unit }
    }
    /** Half way through, the key is filled as far as it was watched. */
    private fun key(cv: Canvas, x: Float, y: Float, r: Float, press: Float, alpha: Float, share: Float = 1f) {
        if (alpha <= .01f) return
        val k = r * (1 - press * .08f); val a = (alpha * 255).toInt()
        val s = k * .5f; p2.rewind(); p2.moveTo(x - s * .4f, y - s * .6f); p2.lineTo(x + s * .65f, y); p2.lineTo(x - s * .4f, y + s * .6f); p2.close()
        fun side(ground: Int, sign: Int) {
            fill.color = ground; fill.alpha = a; cv.drawCircle(x, y, k, fill)
            fill.color = sign; fill.alpha = a; fill.style = Paint.Style.FILL_AND_STROKE; fill.strokeWidth = 2.4f; fill.strokeJoin = Paint.Join.ROUND; cv.drawPath(p2, fill); fill.style = Paint.Style.FILL
        }
        if (share >= 1f) { side(ink, paper); return }
        side(rest, ink); cv.save(); cv.clipRect(x - k, y - k, x - k + 2 * k * share.coerceIn(.06f, .94f), y + k); side(ink, paper); cv.restore()
    }

    /** The ticket [w] pixels wide, its upper left corner at 0, 0. [pics]: its poster; for a marathon those of all its films. */
    fun draw(cv: Canvas, k: Card, w: Float, t: Float, pics: List<Bitmap?>, mv: Moves = Moves.NONE) {
        cv.save(); cv.scale(w / W, w / W)
        val up = mv.up * (1 - t); val seed = k.key.hashCode(); val loose = loose(k); val off = mv.tear > 0 || mv.fall > 0
        val down = mv.down.coerceAtMost(1f); val begin = if (down < 0) cut(k, bar, row) else bar - lerp(pass(k.bare, row), film(k.bare, row), down)
        val cut = lerp(lerp(begin, UP, up) - mv.lift * up, SCUT, t); val round = lerp(0f, 9f * K, t); val large = (1 - part(t, 0f, .4f)); val small = part(t, .45f, .95f)
        val h = lerp(tall + (if (off) 160f else 40f) * (1 - t), if (loose) cut else SH, t)
        val see = if (loose) 1 - part(t, .05f, .6f) else 1f; val rough = if (loose) lerp(0f, 4f * K, part(t, .1f, 1f)) else if (off) 9f else 0f
        val y = cut + (if (off) 0f else if (loose) lerp(5f, 4f * K, t) else lerp(5f, 2.5f * K, t))
        val at = lerp(if (down >= 0) lerp(.12f, .3f, down) else if (k.look == Look.PASS) .12f else .3f, .3f, max(t, up))
        val pick = if (k.look == Look.STRIP) mv.pick.takeIf { it in k.strip.indices } ?: k.strip.lastIndex else 0; val b = pics.getOrNull(pick)
        if (k.look == Look.STRIP && small > 0) fan(cv, k, pics, pick, y, round, small)
        shadow(cv, 0f, 0f, W, if (loose && t > 0) y else if (off) cut else h, max(round, 16f))
        top(p1, y, round, rough, seed)
        if (rough > 0) { cv.save(); cv.translate(0f, lerp(3f, 2.4f * K, t)); fill.color = 0xFFF7F5EF.toInt(); cv.drawPath(p1, fill); cv.restore() } // the white of torn paper
        if (mv.mix < 1f && mv.was in k.strip.indices) { poster(cv, p1, pics.getOrNull(mv.was), y, at); poster(cv, p1, b, y, at, mv.mix) } else poster(cv, p1, b, y, at)
        if (b == null) name(cv, if (k.look == Look.STRIP) k.strip[pick].title else k.title, cut, 1 - up)
        if (k.look == Look.LEFT) { fill.color = 0xE4E1D8 or 0x58000000; cv.drawPath(p1, fill) }
        for (i in 0 until (if (k.look == Look.SEEN && k.times > 1) min(k.times, 6) else 0)) hole(cv, W - (11 + i * 12) * K, 11 * K, 4 * K * part(t, .3f, .8f))
        if (see > 0) {
            cv.save(); val below = (1 - mv.rise) * (tall - cut + 40)
            if (off) { cv.translate(-mv.fall * 40f, mv.tear * 40f + mv.fall * mv.fall * 900f); cv.rotate(-(mv.tear * 4.2f + mv.fall * 24f), W, cut) } else if (below > 0) cv.translate(0f, below)
            if (!off && t < 1f) { m.setTranslate(0f, cut - 14); lip.setLocalMatrix(m); over.shader = lip; over.alpha = (see * (1 - t) * 255).toInt(); cv.drawRect(0f, cut - 14, W, cut + 5, over); over.shader = null; over.alpha = 255 }
            if (off) shadow(cv, 0f, cut, W, h, 16f)
            sheet(p1, cut, h, round, t, if (off) 9f else 0f, seed); fill.color = paper; fill.alpha = (see * 255).toInt(); cv.drawPath(p1, fill)
            if (large > 0) { dot.color = if (dark) 0xFFEFEDE6.toInt() else 0xFF26251F.toInt(); dot.alpha = ((if (dark) .07f else .15f) * large * see * 255).toInt(); cv.save(); cv.translate(0f, cut); cv.drawPoints(dots, 0, (((h - cut - 14f) / STEP).toInt().coerceIn(0, ROWS)) * COLS * 2, dot); cv.restore() }
            val a = large * (1 - part(mv.up, 0f, .4f))
            val on = cut - lift(k, row)
            when (k.look) { Look.PASS -> pass(cv, k, on, a, b, mv); Look.STRIP -> strip(cv, k, on, a, pics, pick, mv); else -> film(cv, k, on, a, mv, b) }
            if (small > 0 && !loose) tag(cv, k, cut, small)
            cv.restore()
        }
        cv.restore()
    }

    /** The name, where the poster may not have one. */
    private fun bare(cv: Canvas, k: Card, y: Float, a: Float) { if (k.bare && !lettered(cv, y + 13, 25f, 230f, a)) figure(cv, k.title, 25f, y + 32, 16f, a, ink, -.01f, W - 50) }
    private fun lettered(cv: Canvas, y: Float, high: Float, wide: Float, a: Float): Boolean {
        val b = letters ?: return false; if (a <= .01f) return true
        val s = min(high / b.height, wide / b.width); box.set(26f, y + (high - b.height * s) / 2, 26f + b.width * s, y + (high + b.height * s) / 2); pic.shader = null; pic.alpha = (a * 255).toInt(); cv.drawBitmap(b, null, box, pic); pic.alpha = 255; return true
    }
    private fun ends(minutes: Int) = "ENDS " + Instant.ofEpochMilli((if (now > 0) now else System.currentTimeMillis()) + minutes * 60_000L).atZone(zone).format(HOUR)

    /** What the paper of a film says. */
    private fun film(cv: Canvas, k: Card, y: Float, a: Float, mv: Moves, pic: Bitmap?) {
        if (a <= .01f) return
        bare(cv, k, y + lift(k, row), a)
        fun number(n: String, sub: String) { figure(cv, n, 23f, y + 102, 64f, a); words(cv, sub, 27f, y + 131, 12f, mut, a, wide = if (playable(k)) W - 150 else W - 54) }
        fun line(t: String, one: String, two: String = "", wide: Float = W - 48) { figure(cv, t, 24f, y + 75, 28f, a, ink, -.02f, wide); words(cv, one, 25f, y + 106, 12f, mut, a, wide = W - 50); words(cv, two, 25f, y + 130, 12f, mut, a, wide = W - 50) }
        val whole = k.whole; if (whole != null) {
            if (k.look == Look.LEFT) { line("You gave up on it", whole.words); return }
            line(k.day?.format(EVENING) ?: "", listOfNotNull(whole.words, length(k.minutes)).joinToString(" · "), if (k.times > 1) "${nth(k.times)} TIME" else listOfNotNull(k.began?.takeIf { it != k.day }?.let { "SINCE ${it.format(LONG).uppercase()}" }, if (whole.nights > 1) "${whole.nights} EVENINGS" else null).joinToString(" · "))
            if (k.times > 1) again(cv, k, y, a, pic); return
        }
        when (k.look) {
            Look.HALF -> {
                number(long(k.left), listOfNotNull(if (k.left < 60) "MIN LEFT" else "LEFT", ends(k.left).takeIf { k.play != null }).joinToString(" · "))
                box.set(26f, y + 160, W - 26, y + 165); fill.color = hair; fill.alpha = (a * 255).toInt(); cv.drawRoundRect(box, 2.5f, 2.5f, fill)
                box.right = 26 + (W - 52) * k.share.coerceIn(.02f, 1f); fill.color = red; fill.alpha = (a * 255).toInt(); cv.drawRoundRect(box, 2.5f, 2.5f, fill)
            }
            Look.WAITING -> if (k.minutes > 0) number(long(k.minutes), listOfNotNull("MIN".takeIf { k.minutes < 60 }, "NOT USED YET", if (k.play != null) ends(k.minutes) else "NO. ${k.number}").joinToString(" · ")) else line("Not used yet", "NO. ${k.number}", wide = W - 160)
            Look.ADVANCE -> {
                number("${k.toGo}", listOfNotNull(if (k.toGo == 1) "DAY" else "DAYS", k.out?.format(LONG)?.uppercase()).joinToString(" · "))
                box.set(REMIND.left, y + REMIND.top, REMIND.right, y + REMIND.bottom); fill.color = if (k.remind) ink else key; fill.alpha = (a * 255).toInt(); cv.drawRoundRect(box, 24f, 24f, fill)
                words(cv, if (k.remind) "REMINDER ON" else "REMIND ME", box.centerX(), box.centerY() + 4.2f, 12f, if (k.remind) paper else ink, a, Paint.Align.CENTER)
            }
            Look.DONE -> { line("That was it.", "PULL TO TEAR OFF"); bars(cv, 26f, y + 128, W - 26, y + 168, k.no, 2.2f, a) }
            Look.LEFT -> line("You gave up on it", "${if (k.left < 100) "${k.left} MIN" else length(k.left)} LEFT")
            else -> {
                val r = k.run; val again = k.times > 1; val rest = r?.breaks?.size ?: 0
                line(k.day?.format(EVENING) ?: "", when { r == null -> length(k.minutes) ?: "NO. ${k.number}"; r.sittings.size > 1 -> "OVER ${r.sittings.size} NIGHTS"; else -> listOfNotNull("${time(r.start)} – ${time(r.end)}", if (rest == 1) "ONE BREAK" else if (rest > 1) "$rest BREAKS" else null).joinToString(" · ") }, if (again) "${nth(k.times)} TIME" else "WATCHED ONCE")
                // watched again: a hole for every time
                if (again) again(cv, k, y, a, pic)
            }
        }
        if (playable(k)) key(k).let { (x, dy, r) -> key(cv, x, y + dy, r, mv.press, a, if (k.left > 0) k.share else 1f) }
    }
    private fun again(cv: Canvas, k: Card, y: Float, a: Float, pic: Bitmap?) { for (i in 0 until min(k.times, 6)) if (a > .6f) peep(cv, pic, W - 36 - i * 26f, y + 126, 9f * part(a, .6f, 1f), y - 300) }
    private fun time(t: Long) = Instant.ofEpochMilli(t).atZone(zone).format(HOUR)

    /** What a small ticket's paper says. */
    private fun tag(cv: Canvas, k: Card, y: Float, a: Float) {
        val s = if (k.full) { bars(cv, 12 * K, y + 10 * K, 104 * K, y + 24 * K, k.key.hashCode() and 63, K, a); return } else when (k.look) {
            Look.DONE -> { bars(cv, 12 * K, y + 10 * K, 104 * K, y + 24 * K, k.no, K, a); return }
            Look.HALF -> if (k.left < 60) "${k.left} MIN" else long(k.left); Look.ADVANCE -> "${k.toGo} ${if (k.toGo == 1) "DAY" else "DAYS"}"
            Look.PASS -> "${k.pass!!.holes.size} / ${k.pass.size}"; else -> if (k.minutes <= 0) "NO. ${k.number}" else if (k.minutes < 60) "${k.minutes} MIN" else long(k.minutes)
        }
        words(cv, s, W / 2, y + 21.5f * K, 11 * K, if (k.look == Look.HALF || (k.look == Look.PASS && k.left > 0)) red else ink, a, Paint.Align.CENTER)
    }

    private fun pass(cv: Canvas, k: Card, y: Float, a: Float, b: Bitmap?, mv: Moves) {
        if (a <= .01f) return
        val s = k.pass!!; val next = s.next?.let { if (it in mv.veil) mv.veil.min() else it }
        val dy = if (k.bare) 12f else 0f; if (k.bare && !lettered(cv, y + 12, 23f, 210f, a)) figure(cv, k.title, 25f, y + 29, 15f, a, mut, -.01f, W - 140)
        figure(cv, if (next != null) "Episode $next" else "All seen", 25f, y + 57 + dy, 28f, a, ink, -.02f, W - 130)
        if (k.full) words(cv, "${k.whole!!.words} · PULL TO TEAR OFF", 27f, y + 80 + dy, 12f, mut, a, wide = W - 54)
        else if (k.left > 0) {
            // an episode left half way, as on a movie's ticket
            words(cv, listOfNotNull(if (s.season > 0) "S${s.season}" else "SPECIALS", "${k.left} MIN LEFT", ends(k.left).takeIf { playable(k) }).joinToString(" · "), 27f, y + 80 + dy, 12f, mut, a, wide = W - 140)
            box.set(26f, y + 93 + dy * .8f, W - 26, y + 97 + dy * .8f); fill.color = hair; fill.alpha = (a * 255).toInt(); cv.drawRoundRect(box, 2f, 2f, fill)
            box.right = 26 + (W - 52) * k.share.coerceIn(.02f, 1f); fill.color = red; fill.alpha = (a * 255).toInt(); cv.drawRoundRect(box, 2f, 2f, fill)
        } else words(cv, listOfNotNull(if (s.season > 0) "SEASON ${s.season}" else "SPECIALS", "${s.holes.size} OF ${s.size}", if (s.part) "PASS ${(s.from - 1) / Life.EACH + 1}" else if (playable(k) && s.minutes > 0) ends(s.minutes) else null).joinToString(" · "), 27f, y + 80 + dy, 12f, mut, a, wide = W - 140)
        if (playable(k)) key(k).let { (x, d, r) -> key(cv, x, y + d, r, mv.press, a, if (k.left > 0) k.share else 1f) }
        val (at, r) = holes(s.size, row); val fig = min(15f, r * .7f)
        for (i in at.indices) {
            val e = s.from + i; val (x, d) = at[i]; val moving = mv.hole == e
            val open = if (e in mv.veil) 0f else if (moving) mv.punch.coerceAtMost(.35f) / .35f else if (e in s.holes) 1f else 0f
            if (open < 1f) {
                val now = e == s.next && !moving
                line.color = if (now) red else hair; line.alpha = (a * 255).toInt(); line.strokeWidth = if (now) 2.4f else 1.5f; cv.drawCircle(x, y + d, r - 1, line)
                words(cv, "$e", x, y + d + fig * .36f, fig, if (now) red else mut, a, Paint.Align.CENTER)
            }
            if (open > 0f) peep(cv, b, x, y + d, r * open * a, y - 215)
            // once the paper comes off there is no poster behind it any more
            val off = part(mv.tear, .2f, .8f); if (open > 0f && off > 0f) board?.let { fill.color = it; fill.alpha = (off * 255).toInt(); cv.drawCircle(x, y + d, r * open * a, fill) }
        }
        // what was punched out drops away
        if (mv.hole > 0 && mv.punch < 1f && mv.hole in s.from..s.to) {
            val (x, d) = at[mv.hole - s.from]; val f = part(mv.punch, .2f, 1f)
            if (f > 0f) { cv.save(); cv.translate(x + f * 16, y + d - 26 * f + 250 * f * f); cv.rotate(150 * f); cv.scale(1f, 1 - .55f * abs(kotlin.math.sin(f * 7))); fill.color = if (dark) Pal.DARK.knob else 0xFFE9E5DA.toInt(); fill.alpha = ((1 - part(f, .6f, 1f)) * 255).toInt(); cv.drawCircle(0f, 0f, r * .96f, fill); cv.restore() }
        }
    }

    /** The films of one evening, joined by dots; the large one has a frame. */
    private fun strip(cv: Canvas, k: Card, y: Float, a: Float, pics: List<Bitmap?>, pick: Int, mv: Moves) {
        if (a <= .01f) return
        figure(cv, k.day?.format(EVENING) ?: "", 24f, y + 55, 28f, a, ink, -.02f, W - 48)
        val (w, step) = row(k.strip.size); val h = w * 1.5f
        k.strip.forEachIndexed { i, f ->
            val x = 26 + i * step; val top = y + 80; val on = if (i == pick) mv.mix else if (i == mv.was) 1 - mv.mix else 0f
            box.set(x, top, x + w, top + h); val b = pics.getOrNull(i)
            if (b == null) { fill.color = 0xFF3A302A.toInt(); fill.alpha = (a * 255).toInt(); cv.drawRoundRect(box, 7f, 7f, fill); words(cv, f.title.take(1).uppercase(), box.centerX(), box.centerY() + 9, 26f, -1, a, Paint.Align.CENTER) }
            else { val s = max(w / b.width, h / b.height); m.setScale(s, s); m.postTranslate(x + (w - b.width * s) / 2, top + (h - b.height * s) * .3f); val sh = shader(b); sh.setLocalMatrix(m); pic.shader = sh; pic.alpha = (a * 255).toInt(); cv.drawRoundRect(box, 7f, 7f, pic); pic.alpha = 255 }
            if (on > 0) { box.inset(-4.2f, -4.2f); line.color = ink; line.alpha = (a * on * 255).toInt(); line.strokeWidth = 2.5f; cv.drawRoundRect(box, 10f, 10f, line) }
            words(cv, f.run?.let { time(it.sittings.last().start) } ?: "", x, y + 80 + h + 26, 12f, if (i == pick) ink else mut, a)
            if (i < k.strip.lastIndex) { fill.color = mut; fill.alpha = (a * 140).toInt(); var q = x + w + 9; while (q < x + step - 7) { cv.drawCircle(q, top + h / 2, 1.6f, fill); q += 6f } }
        }
    }
    /** In the overview the other films look out from behind the large one. */
    private fun fan(cv: Canvas, k: Card, pics: List<Bitmap?>, pick: Int, y: Float, round: Float, a: Float) {
        k.strip.indices.filter { it != pick }.takeLast(2).forEachIndexed { n, i ->
            cv.save(); cv.rotate((if (n == 0) -5f else 5f) * a, W / 2, y); cv.scale(.95f, .95f, W / 2, y); shadow(cv, 0f, 0f, W, y, max(round, 16f), a); top(p1, y, round, 0f, 0); poster(cv, p1, pics.getOrNull(i), y, .3f); cv.restore()
        }
    }

    /** The small ticket as a picture, [px] pixels wide, with room for its shadow around it. */
    fun small(k: Card, px: Int, pics: List<Bitmap?>): Bitmap {
        val e = edge(px); val b = Bitmap.createBitmap(px + 2 * e, ceil(px * (if (loose(k)) SHORT else SH) / W).toInt() + 2 * e, Bitmap.Config.ARGB_8888)
        val was = board; board = null; val cv = Canvas(b); cv.translate(e.toFloat(), e.toFloat()); draw(cv, k, px.toFloat(), 1f, pics); board = was
        return b
    }
    fun edge(px: Int) = (px * .11f).toInt()
}

/** The posters at hand. */
object Posters {
    private class One(val b: Bitmap?, val wide: Int, val bright: Boolean = b?.let(::light) ?: false)
    private val kept = object : LruCache<String, One>(96 * 1024) { override fun sizeOf(k: String, v: One) = (v.b?.byteCount ?: 1024) / 1024 }
    /** counts on when a poster was changed, so whatever shows one looks again */
    val round = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** counts on when a sharper copy of the same poster came in */
    val sharper = kotlinx.coroutines.flow.MutableStateFlow(0)
    /** The sharper one takes the place of the old one at once, so nothing blinks. */
    fun sharpen(c: Context, id: String, px: Int) { val b = TicketArt.poster(c, id, px) ?: return; b.setHasMipMap(true); b.prepareToDraw(); kept.put(id, One(b, px)); sharper.value++ }

    /** The best there is right now, whatever its size; null while there is none. */
    fun now(id: String): Bitmap? = kept[id]?.b
    /** Whether its upper edge is so light that the clock on it has to be dark. */
    fun bright(id: String) = kept[id]?.bright == true
    fun light(b: Bitmap): Boolean { val s = Bitmap.createScaledBitmap(b, 8, 24, true); var sum = 0f; for (x in 0 until 8) for (y in 0..1) sum += androidx.core.graphics.ColorUtils.calculateLuminance(s.getPixel(x, y)).toFloat(); return sum / 16 > .4f }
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
