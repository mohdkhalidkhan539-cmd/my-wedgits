package com.stickerbook.app.notes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.Sticker
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.roundToInt

/** A merged sticker: a cream journal page with each piece taped down at a slight tilt, and each piece's caption written under it. */
object ScrapArt {
    private const val C = 300f   // cell
    private const val G = 26f    // gap
    private const val M = 42f    // margin
    private const val CAPH = 50f // room under a row for handwritten captions

    /** Where one piece sits: centre, size, tilt (radians), all in page units. */
    class Piece(val id: String, val cx: Float, val cy: Float, val w: Float, val h: Float, val a: Float)
    class Layout(val w: Float, val h: Float, val pieces: List<Piece>)

    private class Rng(var a: Int) {
        fun next(): Float {
            a += 0x6D2B79F5
            var t = (a xor (a ushr 15)) * (1 or a)
            t = (t + ((t xor (t ushr 7)) * (61 or t))) xor t
            return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL).toFloat() / 4294967296f
        }
    }
    private fun seed(id: String): Int { var h = -2128831035; for (ch in id) h = (h xor ch.code) * 16777619; return h }

    /**
     * The page's layout from its pieces' shapes (ar = height / width). The same every time for the same page.
     * captioned: pieces that have a caption; their row gets room underneath for it.
     */
    fun layout(pageId: String, parts: List<Pair<String, Float>>, captioned: Set<String> = emptySet()): Layout {
        val n = parts.size.coerceAtLeast(1)
        val cols = when { n <= 1 -> 1; n <= 4 -> 2; else -> 3 }
        val rows = ceil(n / cols.toFloat()).toInt()
        val rowH = (0 until rows).map { row -> C + if (parts.drop(row * cols).take(cols).any { it.first in captioned }) CAPH else 0f }
        val rowTop = rowH.runningFold(0f) { acc, h -> acc + h + G }
        val w = cols * C + (cols - 1) * G + 2 * M
        val h = rowH.sum() + (rows - 1) * G + 2 * M
        val r = Rng(seed(pageId))
        val pcs = parts.mapIndexed { i, (id, ar) ->
            val row = i / cols; val inRow = minOf(cols, n - row * cols); val col = i - row * cols
            val off = (cols - inRow) * (C + G) / 2
            val cx = M + off + col * (C + G) + C / 2 + (r.next() - 0.5f) * 16f
            val cy = M + rowTop[row] + C / 2 + (r.next() - 0.5f) * 14f
            val box = C * 0.9f
            val pw = if (ar > 1f) box / ar else box
            Piece(id, cx, cy, pw, pw * ar, ((r.next() - 0.5f) * 12f * Math.PI / 180).toFloat())
        }
        return Layout(w, h, pcs)
    }

    private val TAPES = intArrayOf(0xC7F4AABE.toInt(), 0xC7A0D6BE.toInt(), 0xCCFAD678.toInt(), 0xC7A0C4EC.toInt(), 0xC7C8B4EC.toInt())

    private fun tape(cv: Canvas, r: Rng, cx: Float, cy: Float, ang: Float, len: Float) {
        val h = 30f; val z = 5f
        cv.save(); cv.translate(cx, cy); cv.rotate(Math.toDegrees(ang.toDouble()).toFloat())
        val p = Path().apply {
            moveTo(-len / 2, -h / 2)
            for (i in 0..6) lineTo(len / 2 + (if (i % 2 == 1) -z else 0f), -h / 2 + i * h / 6)
            for (i in 6 downTo 0) lineTo(-len / 2 + (if (i % 2 == 1) z else 0f), -h / 2 + i * h / 6)
            close()
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TAPES[(r.next() * TAPES.size).toInt().coerceIn(0, TAPES.size - 1)]; setShadowLayer(3f, 0f, 1f, 0x1F000000) }
        cv.drawPath(p, paint)
        cv.save(); cv.clipPath(p)
        val st = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x59FFFFFF; strokeWidth = 4f; style = Paint.Style.STROKE }
        var sx = -len; while (sx < len) { cv.drawLine(sx, -h, sx + h, h, st); sx += 14f }
        cv.restore(); cv.restore()
    }

    /** Draws the page; [imgs] are the pieces' pictures, in order. */
    fun bitmap(c: Context, page: Sticker, parts: List<Sticker>, imgs: List<Bitmap>, k: Float): Bitmap {
        val lay = layout(page.id, parts.map { it.id to it.ar }, captionedOf(parts))
        val (hand, _) = NoteArt.fonts(c)
        val capPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6332A1F.toInt(); typeface = hand; textSize = 40f; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
        val out = Bitmap.createBitmap((lay.w * k).roundToInt(), (lay.h * k).roundToInt(), Bitmap.Config.ARGB_8888)
        val cv = Canvas(out); cv.scale(k, k)
        val W = lay.w; val H = lay.h
        val r = Rng(seed(page.id) xor 0x5bd1e995)
        // the page: cream journal paper with a faint dot grid and a little grain
        val pagePath = Path().apply { addRoundRect(RectF(6f, 6f, W - 6f, H - 6f), 14f, 14f, Path.Direction.CW) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        cv.save(); cv.clipPath(pagePath)
        cv.drawColor(0xFFF5F0E4.toInt())
        p.shader = RadialGradient(W * 0.35f, H * 0.25f, maxOf(W, H) * 0.8f, 0x73FFFFFF, 0x1A786440, Shader.TileMode.CLAMP); cv.drawRect(0f, 0f, W, H, p); p.shader = null
        p.color = 0x29786950
        var yy = M * 0.6f; while (yy < H - 10) { var xx = M * 0.6f; while (xx < W - 10) { cv.drawCircle(xx, yy, 1.6f, p); xx += 26f }; yy += 26f }
        p.color = 0x0D5A4628
        repeat((W * H / 180).toInt()) { val gx = r.next() * W; val gy = r.next() * H; cv.drawRect(gx, gy, gx + 1.2f, gy + 1.2f, p) }
        cv.restore()
        p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = 0x1F5A4628; cv.drawPath(pagePath, p); p.style = Paint.Style.FILL
        // the pieces, each taped down
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { maskFilter = BlurMaskFilter(5f, BlurMaskFilter.Blur.NORMAL); colorFilter = android.graphics.PorterDuffColorFilter(0x383C280A, android.graphics.PorterDuff.Mode.SRC_IN) }
        val ip = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        lay.pieces.forEachIndexed { i, pc ->
            val b = imgs[i]
            cv.save(); cv.translate(pc.cx, pc.cy); cv.rotate(Math.toDegrees(pc.a.toDouble()).toFloat())
            val dst = RectF(-pc.w / 2, -pc.h / 2, pc.w / 2, pc.h / 2)
            cv.drawBitmap(b.extractAlpha(), null, RectF(dst.left, dst.top + 3f, dst.right, dst.bottom + 3f), shadow)
            cv.drawBitmap(b, null, dst, ip)
            if (r.next() < 0.55f) {
                tape(cv, r, -pc.w / 2 + 18f, -pc.h / 2 + 14f, (-Math.PI / 4 + (r.next() - 0.5f) * 0.3f).toFloat(), 84f)
                tape(cv, r, pc.w / 2 - 18f, -pc.h / 2 + 14f, (Math.PI / 4 + (r.next() - 0.5f) * 0.3f).toFloat(), 84f)
            } else tape(cv, r, (r.next() - 0.5f) * pc.w * 0.3f, -pc.h / 2 + 4f, (r.next() - 0.5f) * 0.25f, minOf(130f, pc.w * 0.55f))
            // its caption, handwritten just under it
            val cap = parts[i].caption.trim()
            if (cap.isNotEmpty()) {
                val line = android.text.TextUtils.ellipsize(cap, android.text.TextPaint(capPaint), C + G * 0.6f, android.text.TextUtils.TruncateAt.END).toString()
                cv.drawText(line, 0f, pc.h / 2 + 44f, capPaint)
            }
            cv.restore()
        }
        return out
    }

    fun captionedOf(parts: List<Sticker>): Set<String> = parts.filter { it.caption.isNotBlank() }.map { it.id }.toSet()

    /** Writes the page's images from its pieces' saved pictures. Returns false if no piece could be read. */
    fun save(c: Context, page: Sticker, parts: List<Sticker>): Boolean {
        val pairs = parts.mapNotNull { s -> BitmapFactory.decodeFile(Library.fullFile(c, s.id).path)?.let { b -> s to shrink(b, 700) } }
        if (pairs.isEmpty()) return false
        val ps = pairs.map { it.first }; val bs = pairs.map { it.second }
        FileOutputStream(Library.fullFile(c, page.id)).use { bitmap(c, page, ps, bs, 1.6f).compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileOutputStream(Library.smallFile(c, page.id)).use { bitmap(c, page, ps, bs, 0.62f).compress(Bitmap.CompressFormat.PNG, 100, it) }
        return true
    }

    private fun shrink(b: Bitmap, max: Int): Bitmap {
        val k = max.toFloat() / maxOf(b.width, b.height)
        return if (k >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * k).roundToInt().coerceAtLeast(1), (b.height * k).roundToInt().coerceAtLeast(1), true)
    }
}
