package com.stickerbook.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.at
import com.stickerbook.app.work.WorkArt
import kotlin.math.min

/** Every widget has a design of its own for one cell high (wide) and one cell wide (tall): one good-looking thing instead of information. */
object Small {
    /** The sheet a small design is measured on. */
    enum class Shape(val w: Float, val h: Float) { WIDE(172f, 80f), TALL(80f, 178f) }

    /**
     * The small design for a widget of [w] x [h] dp, or null when there is room for the usual one. Home screens differ, so it goes by proportion too.
     * [strip]: this widget has no usual design for one cell high, however wide it is.
     */
    fun of(w: Float, h: Float, strip: Boolean = false): Shape? = when {
        w < 105f && h < 105f -> if (h > w * 1.2f) Shape.TALL else Shape.WIDE
        w < 105f || w < 130f && h >= w * 1.35f -> Shape.TALL
        h < 105f || h < 130f && w >= h * 1.35f -> if (w < 235f || strip && h < 105f) Shape.WIDE else null
        else -> null
    }

    fun card(w: Float, h: Float) = RectF(4f, 2f, w - 4f, h - 6f)
    fun round(card: RectF) = min(26f, card.height() / 2.4f)

    /** Where the sheet lies in the widget: as large as fits the card, in its middle. */
    class Fit(shape: Shape, val card: RectF) {
        val k = min(card.width() / shape.w, card.height() / shape.h)
        val x = card.centerX() - shape.w * k / 2; val y = card.centerY() - shape.h * k / 2
        /** the whole card, measured on the sheet: for what runs off its edge */
        val area = RectF((card.left - x) / k, (card.top - y) / k, (card.right - x) / k, (card.bottom - y) / k)
        /** a place on the sheet, in the widget's dp */
        fun out(r: RectF) = RectF(x + r.left * k, y + r.top * k, x + r.right * k, y + r.bottom * k)
    }
    fun fit(shape: Shape, w: Float, h: Float) = Fit(shape, card(w, h))

    /** The Dial card with [inside] drawn on the sheet, cut off at the card's edge. */
    fun draw(c: Context, w: Float, h: Float, shape: Shape, dark: Boolean, hour: Float = TodoArt.hourNow(), inside: (cv: Canvas, p: Pal, area: RectF, px: Float) -> Unit): Bitmap {
        val s = min(Crisp.scale(c, w, h), c.resources.displayMetrics.density * 2f); val p = Pal.of(dark).at(hour); val f = fit(shape, w, h); val r = round(f.card)
        val b = Bitmap.createBitmap((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val cv = Canvas(b).apply { scale(b.width / w, b.height / h) }
        WorkArt.card(cv, f.card, p)
        cv.save(); cv.clipPath(Path().apply { addRoundRect(f.card, r, r, Path.Direction.CW) })
        cv.translate(f.x, f.y); cv.scale(f.k, f.k); inside(cv, p, f.area, f.k * s); cv.restore()
        // the edge once more, over what runs off it
        cv.drawRoundRect(RectF(f.card.left + .5f, f.card.top + .5f, f.card.right - .5f, f.card.bottom - .5f), r - .5f, r - .5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = .9f; color = if (dark) 0x40FFFFFF else 0x14000000 })
        return b
    }
}
