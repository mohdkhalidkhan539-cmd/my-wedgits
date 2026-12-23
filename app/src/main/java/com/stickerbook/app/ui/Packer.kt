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
        var n = 0
        val cells = IntArray(d * d * 2)
        for (y in 0 until d) for (x in 0 until d) if ((px[y * d + x] ushr 24) > 40) { cells[n++] = x - half; cells[n++] = y - half }
        // the outline grown by the breathing room, marked on a plain grid (quick, unlike a set of numbers)
        val reach = half + GAP + 1
        val side = reach * 2 + 1
        val grown = BooleanArray(side * side)
        var i = 0
        while (i < n) {
            val at = (cells[i + 1] + reach) * side + cells[i] + reach; i += 2
            for (o in gapSteps(side)) grown[at + o] = true
        }
        var m = 0
        val found = LongArray(side * side)
        for (at in grown.indices) if (grown[at]) { val x = at % side - reach; val y = at / side - reach; found[m++] = ((x * x + y * y).toLong() shl 32) or at.toLong() }
        found.sort(0, m) // nearest the middle first: an overlap shows up sooner
        val t = IntArray(m * 2)
        for (k in 0 until m) { val at = (found[k] and 0xffffffffL).toInt(); t[k * 2] = at % side - reach; t[k * 2 + 1] = at / side - reach }
        return Shape(cells.copyOf(n), t)
    }

    /** The cells within GAP of one cell, as steps in a grid [side] wide. */
    private fun gapSteps(side: Int): IntArray {
        val out = ArrayList<Int>()
        for (dy in -GAP..GAP) for (dx in -GAP..GAP) if (dx * dx + dy * dy <= GAP * GAP + 1) out += dy * side + dx
        return out.toIntArray()
    }

    /** Which cells are taken: one bit each, far wider than any board. */
    private class Taken {
        private val bits = java.util.BitSet(SPAN * SPAN)
        private fun at(x: Int, y: Int) = if (x in -SPAN / 2 until SPAN / 2 && y in -SPAN / 2 until SPAN / 2) (y + SPAN / 2) * SPAN + x + SPAN / 2 else -1
        fun add(x: Int, y: Int) { val i = at(x, y); if (i >= 0) bits.set(i) }
        fun has(x: Int, y: Int): Boolean { val i = at(x, y); return i >= 0 && bits.get(i) }
    }
    private const val SPAN = 4096

    /** The places to try at each distance from the middle, nearest first. Always the same, so worked out once. */
    private val rings = ArrayList<IntArray>()
    @Synchronized
    private fun ring(r: Int): IntArray {
        while (rings.size <= r) {
            val q = rings.size
            val pts = ArrayList<IntArray>()
            if (q == 0) pts += intArrayOf(0, 0) else for (i in -q..q) {
                pts += intArrayOf(i, -q); pts += intArrayOf(i, q)
                if (i > -q && i < q) { pts += intArrayOf(-q, i); pts += intArrayOf(q, i) }
            }
            pts.sortBy { it[0] * it[0] + it[1] * it[1] * 1.6 }
            rings += IntArray(pts.size * 2) { pts[it / 2][it % 2] }
        }
        return rings[r]
    }

    /**
     * Places stickers in order (oldest first): each one in the nearest free spot to the cluster's middle.
     * fixed: stickers that stay exactly where they are (arranged by hand); the rest are packed around them.
     */
    fun layout(list: List<Pair<String, Shape>>, fixed: Map<String, Offset> = emptyMap()): Map<String, Offset> {
        val occ = Taken()
        var sx = 0.0; var sy = 0.0; var sn = 0.0
        val out = LinkedHashMap<String, Offset>()
        for ((id, shape) in list) {
            val f = fixed[id] ?: continue
            val gx = (f.x / CELL).roundToInt(); val gy = (f.y / CELL).roundToInt()
            var j = 0
            while (j < shape.cells.size) { occ.add(gx + shape.cells[j], gy + shape.cells[j + 1]); j += 2 }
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
                    val pts = ring(r)
                    var q = 0
                    while (q < pts.size) {
                        val px = cx + pts[q] * 2; val py = cy + pts[q + 1] * 2; q += 2
                        var hit = false
                        var j = 0
                        while (j < shape.test.size) {
                            if (occ.has(px + shape.test[j], py + shape.test[j + 1])) { hit = true; break }
                            j += 2
                        }
                        if (!hit) { gx = px; gy = py; found = true; break }
                    }
                    r++
                }
            }
            var j = 0
            while (j < shape.cells.size) { occ.add(gx + shape.cells[j], gy + shape.cells[j + 1]); j += 2 }
            val n = shape.cells.size / 2
            sx += gx.toDouble() * n; sy += gy.toDouble() * n; sn += n
            out[id] = Offset(gx * CELL.toFloat(), gy * CELL.toFloat())
        }
        return out
    }
}
