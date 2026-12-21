package com.stickerbook.app.steps

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF

/**
 * A little pixel person walking to the right. Four frames; the widget picks one from the step count, so every
 * step you take is a frame, and the app plays them while the count is moving.
 * '#' is a pixel, 'e' is the eye (left empty so the paper shows through).
 */
object PixelWalker {
    const val W = 7
    const val H = 11
    private val head = listOf("..###..", "..##e..", "..###..")
    private val frames = listOf(
        // 0: stride, right foot forward
        listOf("..###..", ".#.##.#", ".#.###.", "..###..", "..###..", ".##.##.", "##...##", "#.....#").let { a -> head + a.take(0) + a },
        // 1: legs together, arms down
        head + listOf("..###..", ".####..", ".#.###.", "..###..", "..###..", "..#.#..", "..#.#..", ".##.##."),
        // 2: stride, left foot forward
        head + listOf("..###..", "#.##.#.", ".###.#.", "..###..", "..###..", ".##.##.", "##...##", "##....#"),
        // 3: legs together, a step up
        head + listOf("..###..", ".####..", ".#.###.", "..###..", "..###..", "..#.#..", "..#.#..", ".##.##."),
    )

    fun width(px: Float) = W * px
    fun height(px: Float) = H * px

    /** Draws the walker with its top-left at ([x], [y]); [px] is the size of one pixel. */
    fun draw(cv: Canvas, x: Float, y: Float, px: Float, frame: Int, color: Int) {
        val f = frames[((frame % 4) + 4) % 4]
        val bob = if (frame % 2 == 0) 0f else -px * 0.0f
        val up = if (((frame % 4) + 4) % 4 == 3) -px else 0f
        val paint = Paint().apply { this.color = color; isAntiAlias = false }
        f.forEachIndexed { r, row ->
            row.forEachIndexed { c, ch ->
                if (ch == '#') cv.drawRect(RectF(x + c * px, y + r * px + up + bob, x + (c + 1) * px, y + (r + 1) * px + up + bob), paint)
            }
        }
    }

    /** A strip of ground for the walker to stand on: dashes of pixels. */
    fun ground(cv: Canvas, x: Float, y: Float, width: Float, px: Float, color: Int) {
        val paint = Paint().apply { this.color = color; isAntiAlias = false }
        var gx = x
        while (gx < x + width) { cv.drawRect(RectF(gx, y, minOf(gx + px * 2, x + width), y + px), paint); gx += px * 4 }
    }
}
