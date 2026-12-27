package com.stickerbook.app.notes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.stickerbook.app.R
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.Sticker
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Torn sticky notes: paper colours, the torn outline, and the note drawn as a sticker image. */
object NoteArt {
    /** paper, glue strip */
    val COLORS = listOf(
        0xFFFBE7A1.toInt() to 0xFFF2D672.toInt(),
        0xFFCDEBD3.toInt() to 0xFFB2DCBC.toInt(),
        0xFFF8CFD6.toInt() to 0xFFEEB4C0.toInt(),
        0xFFCFE3F5.toInt() to 0xFFB3CFEB.toInt(),
        0xFFE3D9F3.toInt() to 0xFFCDBDE9.toInt(),
        0xFFFAD6B8.toInt() to 0xFFF1BF93.toInt(),
        0xFFF1ECE0.toInt() to 0xFFE1D7C2.toInt(),
    )
    const val INK = 0xFF2B2822.toInt()
    fun colors(col: Int) = COLORS[((col % COLORS.size) + COLORS.size) % COLORS.size]

    private fun seedOf(id: String): Int {
        var h = -2128831035 // 2166136261
        for (ch in id) h = (h xor ch.code) * 16777619
        return h
    }

    private class Rng(var a: Int) {
        fun next(): Float {
            a += 0x6D2B79F5
            var t = (a xor (a ushr 15)) * (1 or a)
            t = (t + ((t xor (t ushr 7)) * (61 or t))) xor t
            return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL).toFloat() / 4294967296f
        }
    }

    /** The paper's outline in 0..1 units: clean glue edge on top, torn along the bottom (b0 until b1). */
    class Tear(val pts: List<Pair<Float, Float>>, val b0: Int, val b1: Int)

    private val tears = HashMap<String, Tear>()
    fun tear(id: String): Tear = tears.getOrPut(id) {
        val r = Rng(seedOf(id)); val p = ArrayList<Pair<Float, Float>>()
        var x = 0f
        while (x <= 1.0001f) { p += minOf(1f, x) to r.next() * 0.003f; x += 0.1f }
        var y = 0.06f
        while (y <= 0.94f) { p += (1f - r.next() * 0.006f) to y; y += 0.06f }
        val b0 = p.size
        val ph = r.next() * 6f; val amp = 0.006f + r.next() * 0.006f
        x = 1f
        while (x > -0.02f) { val u = max(0f, x); p += u to (0.968f + sin(u * 6.5f + ph) * amp + (r.next() - 0.5f) * 0.022f); x -= 0.01f + r.next() * 0.016f }
        val b1 = p.size
        y = 0.94f
        while (y >= 0.06f) { p += (r.next() * 0.006f) to y; y -= 0.06f }
        Tear(p, b0, b1)
    }

    fun outline(id: String, x0: Float, y0: Float, w: Float, h: Float): Path {
        val t = tear(id); val path = Path()
        t.pts.forEachIndexed { i, (u, v) -> if (i == 0) path.moveTo(x0 + u * w, y0 + v * h) else path.lineTo(x0 + u * w, y0 + v * h) }
        path.close(); return path
    }

    private var hand: Typeface? = null
    private var handBold: Typeface? = null
    fun fonts(c: Context): Pair<Typeface, Typeface> {
        if (hand == null) {
            hand = runCatching { ResourcesCompat.getFont(c, R.font.caveat_medium) }.getOrNull() ?: Typeface.SERIF
            handBold = runCatching { ResourcesCompat.getFont(c, R.font.caveat_bold) }.getOrNull() ?: Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        return hand!! to handBold!!
    }

    // ---------- drawing the note ----------
    private class Piece(val text: String, val run: Md.Run, val paint: Paint, val w: Float)
    private class Line(val y: Float, val lh: Float, val size: Float, val ind: Float, val block: Md.Block, val first: Boolean, val pieces: List<Piece>, val rule: Boolean = false)

    private fun paintFor(c: Context, r: Md.Run, size: Float, heading: Boolean): Paint {
        val (reg, bold) = fonts(c)
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK
            if (r.c) { typeface = Typeface.MONOSPACE; textSize = size * 0.74f }
            else { typeface = if (r.b || heading) bold else reg; textSize = size; if (r.i) textSkewX = -0.22f }
        }
    }

    private fun layout(c: Context, blocks: List<Md.Block>, width: Float, fs: Float): Pair<List<Line>, Float> {
        val lines = ArrayList<Line>(); var y = 0f
        for (b in blocks) {
            if (b.kind == Md.Kind.Gap) { y += fs * 0.5f; continue }
            if (b.kind == Md.Kind.Rule) { lines += Line(y, fs * 0.8f, fs, 0f, b, true, emptyList(), rule = true); y += fs * 0.8f; continue }
            val h = b.kind == Md.Kind.Heading
            val size = if (h) fs * (if (b.level == 1) 1.32f else 1.16f) else fs
            val lh = size * (if (h) 1.14f else 1.2f)
            val ind = when (b.kind) { Md.Kind.Task, Md.Kind.Bullet, Md.Kind.Number -> fs * 1.1f; Md.Kind.Quote -> fs * 0.55f; else -> 0f }
            val avail = width - ind
            var cur = ArrayList<Piece>(); var cw = 0f; var first = true
            fun flush() { lines += Line(y, lh, size, ind, b, first, cur); y += lh; cur = ArrayList(); cw = 0f; first = false }
            for (r in Md.inline(b.text)) {
                val p = paintFor(c, r, size, h)
                for (tok in r.text.split(Regex("(?<=\\s)|(?=\\s)"))) {
                    if (tok.isEmpty()) continue
                    val tw = p.measureText(tok)
                    if (tok.isBlank()) { if (cur.isNotEmpty()) { cur += Piece(tok, r, p, tw); cw += tw }; continue }
                    if (cw + tw > avail && cur.isNotEmpty()) {
                        while (cur.isNotEmpty() && cur.last().text.isBlank()) { cw -= cur.last().w; cur.removeAt(cur.size - 1) }
                        flush()
                    }
                    if (tw > avail) { // one very long word: break it
                        var piece = ""
                        for (ch in tok) {
                            if (p.measureText(piece + ch) > avail && piece.isNotEmpty()) { cur += Piece(piece, r, p, p.measureText(piece)); flush(); piece = ch.toString() }
                            else piece += ch
                        }
                        val pw = p.measureText(piece); cur += Piece(piece, r, p, pw); cw += pw
                    } else { cur += Piece(tok, r, p, tw); cw += tw }
                }
            }
            flush(); if (h) y += size * 0.12f
        }
        return lines to y
    }

    /** Draws the markdown inside [l, top, l+w, bottom]; returns true if it didn't all fit. */
    private fun drawMd(c: Context, cv: Canvas, md: String, l: Float, top: Float, w: Float, bottom: Float, glows: List<Pair<String, Int>> = emptyList()): Boolean {
        val blocks = Md.parse(md.take(1600))
        var fs = 42f
        var lay = layout(c, blocks, w, fs)
        while (lay.second > bottom - top && fs > 26f) { fs -= 2f; lay = layout(c, blocks, w, fs) }
        // the marked words, found again in the drawn ones
        val lit = HashMap<Piece, Int>(); val all = lay.first.flatMap { it.pieces }.filter { it.text.isNotBlank() }
        for ((words, color) in glows) { val x = words.trim().split(Regex("\\s+")); (0..all.size - x.size).firstOrNull { i -> x.indices.all { all[i + it].text.trim('.', ',') == x[it].trim('.', ',') } }?.let { i -> x.indices.forEach { lit[all[i + it]] = color } } }
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        for (ln in lay.first) {
            val y0 = top + ln.y
            if (y0 + ln.lh > bottom + 2) return true
            if (ln.rule) {
                ink.style = Paint.Style.STROKE; ink.strokeWidth = 2.5f; ink.alpha = 77
                ink.pathEffect = android.graphics.DashPathEffect(floatArrayOf(8f, 7f), 0f)
                cv.drawLine(l, y0 + ln.lh / 2, l + w, y0 + ln.lh / 2, ink); ink.pathEffect = null; ink.alpha = 255; continue
            }
            val b = ln.block; val size = ln.size; val by = y0 + size * 0.93f
            if (ln.first) when (b.kind) {
                Md.Kind.Task -> {
                    val z = size * 0.62f; val bx = l + 2; val bt = by - size * 0.62f
                    ink.style = Paint.Style.STROKE; ink.strokeWidth = max(2f, size * 0.075f)
                    cv.drawRoundRect(RectF(bx, bt, bx + z, bt + z), z * 0.2f, z * 0.2f, ink)
                    if (b.done) {
                        ink.strokeWidth = size * 0.1f
                        val pth = Path().apply { moveTo(bx + z * 0.18f, bt + z * 0.52f); lineTo(bx + z * 0.42f, bt + z * 0.78f); lineTo(bx + z * 0.98f, bt - z * 0.12f) }
                        cv.drawPath(pth, ink)
                    }
                }
                Md.Kind.Bullet -> { ink.style = Paint.Style.FILL; cv.drawCircle(l + size * 0.3f, by - size * 0.3f, size * 0.09f, ink) }
                Md.Kind.Number -> cv.drawText(b.n + ".", l, by, paintFor(c, Md.Run("", true, false, false, false), size, false))
                else -> {}
            }
            if (b.kind == Md.Kind.Quote) { ink.style = Paint.Style.FILL; ink.alpha = 77; cv.drawRect(l + 2, y0 + 3, l + 5.5f, y0 + ln.lh - 1, ink); ink.alpha = 255 }
            val dim = b.kind == Md.Kind.Task && b.done
            val alpha = if (dim) 128 else if (b.kind == Md.Kind.Quote) 204 else 255
            var cx = l + ln.ind
            for (p in ln.pieces) {
                p.paint.alpha = alpha
                lit[p]?.let { col -> val end = ln.pieces.indexOf(p).let { i -> i + 2 < ln.pieces.size && lit[ln.pieces[i + 2]] == col }; cv.drawRect(cx - 5, by - size * .74f, cx + p.w + if (end) size * .3f else 5f, by + size * .24f, Paint().apply { color = col }) }
                if (p.run.c && p.text.isNotBlank()) {
                    val bg = Paint().apply { color = INK; this.alpha = 26 }
                    cv.drawRoundRect(RectF(cx - 2, by - size * 0.66f, cx + p.w + 2, by + size * 0.18f), 5f, 5f, bg)
                }
                cv.drawText(p.text, cx, by, p.paint)
                if (p.run.s || dim) {
                    ink.style = Paint.Style.FILL; ink.alpha = alpha
                    cv.drawRect(cx, by - size * 0.3f, cx + p.w, by - size * 0.3f + max(1.6f, size * 0.06f), ink); ink.alpha = 255
                }
                cx += p.w
            }
        }
        return false
    }

    /** The whole note as a sticker image, 600 × 600 units scaled by k. */
    fun bitmap(c: Context, s: Sticker, k: Float, glows: List<Pair<String, Int>> = emptyList()): Bitmap {
        val n = (600 * k).roundToInt()
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp); cv.scale(k, k)
        val (pc, gc) = colors(s.col)
        val path = outline(s.id, 20f, 20f, 560f, 560f)
        cv.save(); cv.clipPath(path)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        cv.drawColor(pc)
        p.shader = LinearGradient(0f, 20f, 0f, 84f, gc, pc, Shader.TileMode.CLAMP); cv.drawRect(0f, 20f, 600f, 84f, p)
        p.shader = RadialGradient(180f, 132f, 560f, 0x4DFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP); cv.drawRect(0f, 0f, 600f, 600f, p)
        p.shader = LinearGradient(0f, 430f, 0f, 600f, 0x003C2800, 0x143C2800, Shader.TileMode.CLAMP); cv.drawRect(0f, 430f, 600f, 600f, p)
        p.shader = null
        if (drawMd(c, cv, s.md.trim(), 58f, 84f, 484f, 552f, glows)) {
            p.shader = LinearGradient(0f, 470f, 0f, 560f, pc and 0x00FFFFFF, pc, Shader.TileMode.CLAMP); cv.drawRect(0f, 470f, 600f, 580f, p); p.shader = null
        }
        // the torn edge shows a lighter, fibrous rim
        val t = tear(s.id); val rim = Path()
        for (i in t.b0 until t.b1) { val (u, v) = t.pts[i]; val x = 20f + u * 560f; val y = 20f + v * 560f; if (i == t.b0) rim.moveTo(x, y) else rim.lineTo(x, y) }
        p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.ROUND
        p.color = 0x73FFFFFF; p.strokeWidth = 12f; cv.drawPath(rim, p)
        p.color = 0xCCFFFFFF.toInt(); p.strokeWidth = 6f; cv.drawPath(rim, p)
        cv.restore()
        return bmp
    }

    /** Writes the note's images: the full one (downloads, sharing) and the small one (board, widget). */
    fun save(c: Context, s: Sticker) {
        FileOutputStream(Library.fullFile(c, s.id)).use { bitmap(c, s, 2f).compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileOutputStream(Library.smallFile(c, s.id)).use { bitmap(c, s, 0.7f).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
