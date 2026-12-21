package com.stickerbook.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Packs stickers close together by their real outlines, never overlapping.
 * World units are dp. Every sticker gets the same visual area.
 */
object Packer {
    const val BASE = 300f
    private const val CELL = 8
    private const val GAP = 5 // cells, ~40 dp of breathing room

    /** Width of a sticker in world dp; ar = height / width. */
    fun widthOf(ar: Float): Float = min(min(BASE * 0.86f / sqrt(ar), BASE * 1.2f), BASE * 1.2f / ar)

    class Shape(val cells: IntArray, val test: IntArray)

    fun shapeOf(img: Bitmap, ar: Float, rot: Float, k: Float = 1f): Shape {
        val w = widthOf(ar) * k; val h = w * ar
        val d = ceil(hypot(w, h) / CELL).toInt() + 2
        val b = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888)
        Canvas(b).apply {
            translate(d / 2f, d / 2f); rotate(rot)
            drawBitmap(img, null, RectF(-w / CELL / 2, -h / CELL / 2, w / CELL / 2, h / CELL / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        val px = IntArray(d * d); b.getPixels(px, 0, d, 0, 0, d, d)
        val half = d / 2
        val cells = ArrayList<Int>()
        for (y in 0 until d) for (x in 0 until d) if ((px[y * d + x] ushr 24) > 40) { cells += x - half; cells += y - half }
        val grown = HashSet<Long>()
        var i = 0
        while (i < cells.size) {
            val cx = cells[i]; val cy = cells[i + 1]; i += 2
            for (dy in -GAP..GAP) for (dx in -GAP..GAP) if (dx * dx + dy * dy <= GAP * GAP + 1) grown += key(cx + dx, cy + dy)
        }
        val test = grown.map { intArrayOf(kx(it), ky(it)) }.sortedBy { it[0] * it[0] + it[1] * it[1] }
        val t = IntArray(test.size * 2); test.forEachIndexed { j, p -> t[j * 2] = p[0]; t[j * 2 + 1] = p[1] }
        return Shape(cells.toIntArray(), t)
    }

    private fun key(x: Int, y: Int): Long = (x + 40000).toLong() * 80000L + (y + 40000)
    private fun kx(k: Long) = (k / 80000L).toInt() - 40000
    private fun ky(k: Long) = (k % 80000L).toInt() - 40000

    /**
     * Places stickers in order (oldest first): each one in the nearest free spot to the cluster's middle.
     * fixed: stickers that stay exactly where they are (arranged by hand); the rest are packed around them.
     */
    fun layout(list: List<Pair<String, Shape>>, fixed: Map<String, Offset> = emptyMap()): Map<String, Offset> {
        val occ = HashSet<Long>()
        var sx = 0.0; var sy = 0.0; var sn = 0.0
        val out = LinkedHashMap<String, Offset>()
        for ((id, shape) in list) {
            val f = fixed[id] ?: continue
            val gx = (f.x / CELL).roundToInt(); val gy = (f.y / CELL).roundToInt()
            var j = 0
            while (j < shape.cells.size) { occ += key(gx + shape.cells[j], gy + shape.cells[j + 1]); j += 2 }
            val n = shape.cells.size / 2
            sx += gx.toDouble() * n; sy += gy.toDouble() * n; sn += n
            out[id] = f
        }
        for ((id, shape) in list) {
            if (id in fixed) continue
            var gx = 0; var gy = 0
            if (sn > 0) {
                val cx = (sx / sn).roundToInt(); val cy = (sy / sn).roundToInt()
                var found = false
                var r = 0
                while (!found && r < 600) {
                    val pts = ArrayList<IntArray>()
                    if (r == 0) pts += intArrayOf(0, 0) else for (i in -r..r) {
                        pts += intArrayOf(i, -r); pts += intArrayOf(i, r)
                        if (i > -r && i < r) { pts += intArrayOf(-r, i); pts += intArrayOf(r, i) }
                    }
                    pts.sortBy { it[0] * it[0] + it[1] * it[1] * 1.6 }
                    for (p in pts) {
                        val px = cx + p[0] * 2; val py = cy + p[1] * 2
                        var hit = false
                        var j = 0
                        while (j < shape.test.size) {
                            if (occ.contains(key(px + shape.test[j], py + shape.test[j + 1]))) { hit = true; break }
                            j += 2
                        }
                        if (!hit) { gx = px; gy = py; found = true; break }
                    }
                    r++
                }
            }
            var j = 0
            while (j < shape.cells.size) { occ += key(gx + shape.cells[j], gy + shape.cells[j + 1]); j += 2 }
            val n = shape.cells.size / 2
            sx += gx.toDouble() * n; sy += gy.toDouble() * n; sn += n
            out[id] = Offset(gx * CELL.toFloat(), gy * CELL.toFloat())
        }
        return out
    }
}
