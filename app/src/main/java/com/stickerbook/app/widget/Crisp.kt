package com.stickerbook.app.widget

import android.content.Context
import android.graphics.Bitmap
import kotlin.math.min
import kotlin.math.sqrt

/**
 * How finely to draw a widget's picture. Home screens stretch or shrink it a little (their real size is seldom the
 * one they report), so it is drawn at twice the screen's sharpness, as far as Android's limit for one widget allows.
 */
object Crisp {
    /** Pixels of the whole screen: a widget's pictures together may be 1.5 times this, or the update is refused. */
    fun screen(ctx: Context): Float = ctx.resources.displayMetrics.run { widthPixels.toFloat() * heightPixels }

    /** Pixels for one dp in a widget of [w] x [h] dp drawn as one picture (Glance may send it twice: upright and sideways). */
    fun scale(ctx: Context, w: Float, h: Float): Float =
        min(ctx.resources.displayMetrics.density * 2f, sqrt(screen(ctx) * .6f / (w * h)))

    /** [b] at [w] x [h], halved step by step first: shrinking far in one go skips pixels and looks jagged. */
    fun shrink(b: Bitmap, w: Int, h: Int): Bitmap {
        var x = b
        while (x.width >= w * 2 && x.height >= h * 2) x = Bitmap.createScaledBitmap(x, x.width / 2, x.height / 2, true)
        return Bitmap.createScaledBitmap(x, w.coerceAtLeast(1), h.coerceAtLeast(1), true)
    }
}
