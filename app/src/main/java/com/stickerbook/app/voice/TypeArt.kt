package com.stickerbook.app.voice

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.LruCache
import androidx.core.content.res.ResourcesCompat
import com.stickerbook.app.R
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.TodoFonts
import com.stickerbook.app.todo.at
import com.stickerbook.app.widget.Crisp
import com.stickerbook.app.widget.Small
import com.stickerbook.app.widget.Small.Shape
import com.stickerbook.app.work.WorkArt
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The typewriter: rendered pictures of one machine (scratch model in docs/superpowers/specs/typewriter), all of the same frame, with a drawn sheet
 * between its back and its front. Everything is measured in the machine's width.
 */
object TypeArt {
    /** height of the frame, and how far down the sheet goes in, for a machine 1 wide */
    const val HIGH = 26.5f / 35f
    const val PLATEN = HIGH * .293f
    /** where the band above the keys is that the name plate sits on, and the space bar's words */
    const val PLATE = .3115f
    fun bar(live: Boolean) = if (live) .614f else .604f
    /** where the number keys begin: a widget that shows only the upper half ends here */
    private const val HALF = .364f
    /** the part of the frame that the pictures with pressed keys hold */
    private const val KEYS_TOP = 272f / 1575f
    const val PAPER = 0xFFEAE6DA.toInt(); const val INK = 0xFF26251F.toInt(); const val MUTED = 0xFF5F5C52.toInt(); const val RIBBON = 0xFFC02A14.toInt()

    private var elite: Typeface? = null
    fun face(c: Context): Typeface = elite ?: (ResourcesCompat.getFont(c, R.font.special_elite) ?: Typeface.MONOSPACE).also { elite = it }

    /** One picture, no larger than needed. Kept while it's in use. */
    private val kept = object : LruCache<String, Bitmap>(48 * 1024) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount / 1024 }
    fun layer(c: Context, id: Int, px: Int): Bitmap {
        val n = if (px <= 790) 2 else 1
        return kept.get("$id/$n") ?: BitmapFactory.decodeResource(c.resources, id, BitmapFactory.Options().apply { inScaled = false; inSampleSize = n })!!.also { kept.put("$id/$n", it) }
    }

    private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }
    private val smooth = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    // ---- the machine ----
    fun back(cv: Canvas, c: Context, x: Float, y: Float, w: Float, px: Int) = cv.drawBitmap(layer(c, R.drawable.type_back, px), null, RectF(x, y, x + w, y + w * HIGH), smooth)
    fun front(cv: Canvas, c: Context, x: Float, y: Float, w: Float, live: Boolean, px: Int) = cv.drawBitmap(layer(c, if (live) R.drawable.type_live else R.drawable.type_ready, px), null, RectF(x, y, x + w, y + w * HIGH), smooth)

    /** The sheet, from [top] into the machine; what is typed on it is drawn by [words], cut off at its edges. [wide] in units of the machine (35 wide). */
    fun sheet(cv: Canvas, x: Float, y: Float, w: Float, top: Float, wide: Float = 20.6f, words: (RectF) -> Unit) {
        val u = w / 35f; val r = RectF(x + w / 2 - wide * u / 2, top, x + w / 2 + wide * u / 2, y + w * PLATEN)
        cv.drawRect(r, fill(0x99000000.toInt()).apply { maskFilter = BlurMaskFilter(u * .5f, BlurMaskFilter.Blur.NORMAL) })
        cv.drawRect(r, fill(PAPER))
        cv.drawRect(r, fill(-1).apply { shader = LinearGradient(r.left, 0f, r.right, 0f, intArrayOf(0x22000000, 0, 0, 0x22000000), floatArrayOf(0f, .05f, .95f, 1f), Shader.TileMode.CLAMP) })
        val s = w * HIGH * .17f // it bends around the roller
        cv.drawRect(r.left, r.bottom - s, r.right, r.bottom, fill(-1).apply { shader = LinearGradient(0f, r.bottom - s, 0f, r.bottom, intArrayOf(0x00FFFFFF, 0x33FFFFFF, 0x11000000, 0x66000000), floatArrayOf(0f, .3f, .62f, 1f), Shader.TileMode.CLAMP) })
        cv.save(); cv.clipRect(r); words(r); cv.restore()
    }

    // ---- keys ----
    /** the rows as they were modelled: their keys, depth and left end */
    private val ROWS = listOf(Triple("23456789-", 10.65f, -8.55f), Triple("QWERTYUIOP", 8.55f, -9.55f), Triple("ASDFGHJKL", 6.45f, -8.7f), Triple("ZXCVBNM,.", 4.35f, -7.9f))
    private val E = Math.toRadians(42.0)
    /** Where a point of the model lies in the frame, for a machine 1 wide. */
    private fun spot(x: Float, y: Float, z: Float) = (.5f + x / 35f) to ((13.25 - (y * sin(E) + z * cos(E) - 12.2)) / 35).toFloat()
    class Key(val row: Int, val area: RectF)
    private val KEYS: Map<Char, Key> = ROWS.flatMapIndexed { n, (t, y, x0) -> t.mapIndexed { i, ch ->
        val (x, up) = spot(x0 + i * 2.12f, y, 2.3f + .2f * y + 1.95f); val (_, down) = spot(0f, y, 2.3f + .2f * y + 1.2f)
        ch to Key(n, RectF(x - 1.02f / 35, up - .84f / 35, x + 1.02f / 35, down + .84f / 35))
    } }.toMap()
    /** The key a letter is on; null for a space and what this machine doesn't have. */
    fun key(ch: Char): Key? = KEYS[when (ch) { '0' -> 'O'; '1' -> 'I'; '–', '—' -> '-'; '?', '!', ':', ';' -> '.'; '\'', '’', '"' -> ','; else -> ch.uppercaseChar() }]

    /** That key down, and a type bar up against the sheet: cut from pictures where every other row is down. */
    fun press(cv: Canvas, c: Context, x: Float, y: Float, w: Float, k: Key, px: Int) {
        val b = layer(c, if (k.row % 2 == 0) R.drawable.type_keys_a else R.drawable.type_keys_b, px); val s = b.width.toFloat()
        cv.save(); cv.translate(x, y); cv.scale(w, w)
        fun part(r: RectF, round: Boolean) {
            cv.save(); if (round) cv.clipPath(Path().apply { addRoundRect(r, .028f, .024f, Path.Direction.CW) }) else cv.clipRect(r)
            // into a place, never by its own size: that depends on the density
            cv.drawBitmap(b, null, RectF(0f, KEYS_TOP, 1f, KEYS_TOP + b.height / s), smooth); cv.restore()
        }
        part(k.area, true); part(BASKET, false); cv.restore()
    }
    /** where the type bars lie */
    private val BASKET = RectF(.317f, .173f, .683f, .31f)

    // ---- the plate ----
    /** The name plate between the ribbon spools: black, or with the red dot and the time. Its size is that of [plateSize]. */
    fun plate(cv: Canvas, c: Context, cx: Float, top: Float, t: String, live: Boolean, k: Float = 1f, loud: Float = 0f) {
        val (w, h) = plateSize(c, t, live, k); val r = RectF(cx - w / 2, top, cx + w / 2, top + h); val o = 5f * k
        cv.drawRoundRect(RectF(r.left, r.top + k, r.right, r.bottom + k), o, o, fill(0x66FFFFFF)); cv.drawRoundRect(r, o, o, fill(0xFF141311.toInt()))
        cv.drawRoundRect(RectF(r.left + .5f * k, r.top + .5f * k, r.right - .5f * k, r.bottom - .5f * k), o, o, fill(0xFF8D887B.toInt()).apply { style = Paint.Style.STROKE; strokeWidth = k })
        val p = platePaint(c, k, live); val y = r.centerY() - (p.ascent() + p.descent()) / 2; var x = r.left + 12f * k
        if (live) { cv.drawCircle(x + 3.5f * k, r.centerY(), (3.5f + 2.2f * loud) * k, fill(0xFFFF5A3C.toInt())); x += 14f * k }
        cv.drawText(t, x, y, p)
    }
    private fun platePaint(c: Context, k: Float, live: Boolean) = fill(if (live) 0xFFFF6A4C.toInt() else 0xFFEFEDE6.toInt()).apply { typeface = TodoFonts.monoMedium(c); textSize = 12f * k; letterSpacing = .117f }
    fun plateSize(c: Context, t: String, live: Boolean, k: Float = 1f): Pair<Float, Float> = (platePaint(c, k, live).measureText(t) + (if (live) 36f else 22f) * k) to 24f * k

    // ---- the widget ----
    /** What the widget shows: [head] in capitals, [text] under it. Live, only the end of [text] matters. */
    data class Look(val live: Boolean, val busy: Boolean, val head: String, val text: String, val more: String = "")

    class Geo(val card: RectF, /** the machine */ val x: Float, val y: Float, val w: Float, /** all of it, or a look at its upper half */ val whole: Boolean, val paper: RectF, /** centre and top of the plate, or centre of the bar's words */ val cx: Float, val sign: Float)
    fun geo(w: Float, h: Float): Geo {
        val card = Small.card(w, h); val cw = card.width(); val ch = card.height()
        val whole = cw >= 250f && ch >= cw * .74f; val m = if (whole) cw * .9f else maxOf(cw * 1.05f, 240f)
        val x = card.centerX() - m / 2; val y = if (whole) card.bottom - m * HIGH * .95f else card.bottom - m * HALF
        val half = m * 20.6f / 70f
        return Geo(card, x, y, m, whole, RectF(maxOf(card.left, card.centerX() - half), card.top, min(card.right, card.centerX() + half), y + m * PLATEN), card.centerX(), if (whole) y else card.bottom - 30f)
    }

    private fun scale(c: Context, w: Float, h: Float, live: Boolean) = min(Crisp.scale(c, w, h), c.resources.displayMetrics.density * if (live) 1.35f else 2f)

    private fun words(cv: Canvas, c: Context, r: RectF, l: Look, size: Float, line: Float, left: Float, under: Float) {
        val p = fill(INK).apply { typeface = face(c); textSize = size; isSubpixelText = true }
        val room = ((r.height() - under - 6f) / line).toInt().coerceAtLeast(1); val wide = r.width() - left - 9f
        val all = if (l.live || l.busy) TodoArt.wrap(l.text.takeLast(400), p, wide).takeLast(room) else {
            val a = (if (l.head.isEmpty() || room < 2) emptyList() else listOf(l.head)) + TodoArt.wrap(l.text, p, wide)
            // the short text joins if there is room for a good part of it
            val b = if (l.more.isNotEmpty() && room - a.size >= 4) listOf("") + TodoArt.wrap(l.more, p, wide) else emptyList()
            cut(a + b, room, p, wide)
        }
        all.forEachIndexed { i, t -> cv.drawText(t, r.left + left, r.bottom - under - line * (all.size - 1 - i) - line * .27f, p) }
    }
    private fun cut(l: List<String>, room: Int, p: Paint, wide: Float) = if (l.size <= room) l else l.take(room - 1) + TodoArt.fit(l[room - 1] + "…", p, wide).let { if (it.endsWith("…")) it else "$it…" }

    /** The picture under the plate. */
    fun widget(c: Context, w: Float, h: Float, l: Look, dark: Boolean, hour: Float = TodoArt.hourNow()): Bitmap {
        val g = geo(w, h); val s = scale(c, w, h, l.live); val b = Bitmap.createBitmap((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val cv = Canvas(b).apply { scale(b.width / w, b.height / h) }; val px = (g.w * s).toInt(); val p = Pal.of(dark).at(hour); val r = Small.round(g.card)
        WorkArt.card(cv, g.card, p)
        cv.save(); cv.clipPath(Path().apply { addRoundRect(g.card, r, r, Path.Direction.CW) })
        back(cv, c, g.x, g.y, g.w, px)
        val size = if (g.whole) 14.5f * (g.w / 320f).coerceIn(1f, 1.2f) else if (g.w > 300f) 16.5f else 15f
        sheet(cv, g.x, g.y, g.w, g.card.top - 4f) { a -> words(cv, c, a, l, size, size * 1.34f, 16f, g.w * HIGH * .03f) }
        front(cv, c, g.x, g.y, g.w, l.live, px)
        if (l.live) key(l.text.lastOrNull { it.isLetterOrDigit() } ?: 'K')?.let { press(cv, c, g.x, g.y, g.w, it, px) }
        cv.restore(); edge(cv, g.card, r, dark)
        return b
    }
    private fun edge(cv: Canvas, a: RectF, r: Float, dark: Boolean) = cv.drawRoundRect(RectF(a.left + .5f, a.top + .5f, a.right - .5f, a.bottom - .5f), r - .5f, r - .5f, fill(if (dark) 0x40FFFFFF else 0x14000000).apply { style = Paint.Style.STROKE; strokeWidth = .9f })

    /** The sign over it, which changes every second: the plate, or the words on the space bar. [area] is its place in the widget. */
    fun sign(c: Context, w: Float, h: Float, t: String, live: Boolean): Pair<Bitmap, RectF> {
        val g = geo(w, h); val s = scale(c, w, h, false)
        val area = if (g.whole) (g.sign + g.w * bar(live)).let { RectF(g.cx - 70f, it - 10f, g.cx + 70f, it + 10f) } else plateSize(c, t, live).let { (a, b) -> RectF(g.cx - a / 2 - 1, g.sign, g.cx + a / 2 + 1, g.sign + b + 2) }
        val b = Bitmap.createBitmap((area.width() * s).toInt(), (area.height() * s).toInt(), Bitmap.Config.ARGB_8888); val cv = Canvas(b).apply { scale(b.width / area.width(), b.height / area.height()); translate(-area.left, -area.top) }
        if (g.whole) bar(cv, c, g.cx, area.centerY(), t, live, 11f) else plate(cv, c, g.cx, g.sign, t, live)
        return b to area
    }
    fun bar(cv: Canvas, c: Context, cx: Float, cy: Float, t: String, live: Boolean, size: Float) {
        val p = fill(if (live) -1 else INK).apply { typeface = TodoFonts.monoMedium(c); textSize = size; letterSpacing = .16f }
        cv.drawText(t, cx - p.measureText(t) / 2 + size * .08f, cy - (p.ascent() + p.descent()) / 2, p)
    }

    /** One cell high or wide: a few words on the sheet and the type bars under them; a red dot while it listens. */
    fun small(c: Context, w: Float, h: Float, shape: Shape, l: Look, dark: Boolean, hour: Float = TodoArt.hourNow()) = Small.draw(c, w, h, shape, dark, hour) { cv, _, a, k ->
        val wide = shape == Shape.WIDE; val m = if (wide) 240f else 236f; val x = shape.w / 2 - m / 2; val y = if (wide) 7f else 82f; val px = (m * k).toInt()
        back(cv, c, x, y, m, px)
        sheet(cv, x, y, m, if (wide) a.top - 6f else 11f, if (wide) 20.6f else 9.4f) { r ->
            val line = if (wide) 22f else 21f; val p = fill(INK).apply { typeface = face(c); textSize = if (wide) 17.5f else 16f; isSubpixelText = true }
            val room = if (wide) 2 else 3; val left = if (wide) 14f else 3f
            if (!wide) while (p.textSize > 12f && l.text.takeLast(200).split(' ').any { p.measureText(it) > r.width() - left * 2 }) p.textSize -= .5f // rather a little smaller than a broken word
            val all = split(l.text.takeLast(200), p, r.width() - left * 2)
            val lines = if (l.live || l.busy) all.takeLast(room) else if (all.size <= room) all else if (wide) cut(all, room, p, r.width() - left * 2) else all.take(room)
            lines.forEachIndexed { i, t -> cv.drawText(t, if (wide) r.left + left else r.centerX() - p.measureText(t) / 2, r.bottom - 3f - line * (lines.size - 1 - i) - line * .27f, p) }
            if (l.live) cv.drawCircle(if (wide) r.right - 13f else r.centerX(), r.top + if (wide) 20f else 15f, 3.6f, fill(Pal.LIGHT.red))
        }
        front(cv, c, x, y, m, l.live, px)
        if (l.live) key('K')?.let { press(cv, c, x, y, m, it, px) }
    }

    /** Between words; a word too long for a line gets a hyphen, not right behind its first letter or before its last. */
    fun split(t: String, p: Paint, wide: Float): List<String> = TodoArt.wrap(t.split(' ').joinToString(" ") { word ->
        if (p.measureText(word) <= wide) word else buildString { var rest = word; while (p.measureText(rest) > wide && rest.length > 3) { val n = p.breakText("$rest-", true, wide - p.measureText("-"), null).coerceIn(2, rest.length - 2); append(rest, 0, n).append("- "); rest = rest.substring(n) }; append(rest) }
    }, p, wide)

    /** The whole widget as one picture, for the collection. */
    fun whole(c: Context, w: Float, h: Float, l: Look, sign: String, dark: Boolean, hour: Float = TodoArt.hourNow()): Bitmap {
        val b = widget(c, w, h, l, dark, hour); val (s, a) = sign(c, w, h, sign, l.live); val k = b.width / w
        Canvas(b).drawBitmap(s, null, RectF(a.left * k, a.top * k, a.right * k, a.bottom * k), smooth); return b
    }
}
