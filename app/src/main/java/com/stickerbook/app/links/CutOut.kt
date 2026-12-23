package com.stickerbook.app.links

import android.graphics.Bitmap
import android.graphics.Color
import com.stickerbook.app.cut.StickerMaker
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Lifts a product off the plain light background most shops photograph it on. Exact, and at once: nothing is guessed. */
object CutOut {
    private const val SIDE = 1000

    /** The product alone, cropped to itself, or null if what's behind it isn't one light colour. */
    fun offWhite(photo: Bitmap): Bitmap? {
        val b = StickerMaker.shrink(photo, SIDE)
        val w = b.width; val h = b.height
        if (w < 16 || h < 16) return null
        val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        // a picture that is already see-through: lay it on white first
        for (i in px.indices) { val a = px[i] ushr 24; if (a < 255) px[i] = over(px[i], a) }
        // the background: the middle one of all the colours along the edges
        val rim = ArrayList<Int>(2 * (w + h)).apply { for (x in 0 until w) { add(px[x]); add(px[(h - 1) * w + x]) }; for (y in 0 until h) { add(px[y * w]); add(px[y * w + w - 1]) } }
        fun middle(sh: Int) = rim.map { (it shr sh) and 255 }.sorted()[rim.size / 2]
        val br = middle(16); val bg = middle(8); val bb = middle(0)
        if (min(br, min(bg, bb)) < 215) return null
        if (rim.count { abs(Color.red(it) - br) < 12 && abs(Color.green(it) - bg) < 12 && abs(Color.blue(it) - bb) < 12 } < rim.size * 0.8f) return null
        // how much of the background is in a colour: 1 = all of it, 0 = none
        fun light(c: Int) = min(1f, min(((c shr 16) and 255) / br.toFloat(), min(((c shr 8) and 255) / bg.toFloat(), (c and 255) / bb.toFloat())))
        // flood in from the edges
        val out = BooleanArray(w * h); val queue = IntArray(w * h); var head = 0; var tail = 0
        fun visit(i: Int) { if (!out[i] && light(px[i]) >= 0.9f) { out[i] = true; queue[tail++] = i } }
        for (x in 0 until w) { visit(x); visit((h - 1) * w + x) }
        for (y in 0 until h) { visit(y * w); visit(y * w + w - 1) }
        val last = w * (h - 1)
        while (head < tail) {
            val i = queue[head++]; val x = i % w
            if (x > 0) visit(i - 1)
            if (x + 1 != w) visit(i + 1)
            if (i >= w) visit(i - w)
            if (i < last) visit(i + w)
        }
        if (tail < w * h * 0.05f || w * h - tail < w * h * 0.01f) return null
        // the background, and the two pixels where the product's edge mixes with it, keep only what isn't background
        val near = out.copyOf()
        repeat(2) {
            val was = near.copyOf()
            for (y in 0 until h) for (x in 0 until w) {
                val i = y * w + x
                if (was[i]) continue
                near[i] = (x > 0 && was[i - 1]) || (x + 1 != w && was[i + 1]) || (y > 0 && was[i - w]) || (y + 1 != h && was[i + w])
            }
        }
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (near[i]) {
                val a = 1f - light(px[i])
                px[i] = if (a < 0.03f) 0 else {
                    fun ch(sh: Int, back: Int) = ((((px[i] shr sh) and 255) - (1 - a) * back) / a).roundToInt().coerceIn(0, 255)
                    ((a * 255).roundToInt() shl 24) or (ch(16, br) shl 16) or (ch(8, bg) shl 8) or ch(0, bb)
                }
            }
            if ((px[i] ushr 24) > 30) { x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y) }
        }
        if (x1 < x0) return null
        return Bitmap.createBitmap(Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888), x0, y0, x1 - x0 + 1, y1 - y0 + 1)
    }

    private fun over(c: Int, a: Int): Int {
        fun ch(sh: Int) = (((c shr sh) and 255) * a + 255 * (255 - a)) / 255
        return (255 shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** The product alone: off its plain background, or found by the phone's own cutter. null: show the photo as it is. */
    suspend fun of(photo: Bitmap): Bitmap? = offWhite(photo) ?: StickerMaker.subject(photo)
}
