package com.stickerbook.app.dates

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.stickerbook.app.R
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.max
import kotlin.math.roundToInt

/** The paper label with a date that hangs on a sticker. */
object DateTag {
    private const val H = 100f
    private const val AIR = 14f // for the shadow and the tilt
    const val TILT = -6f
    private const val PAPER = 0xFFEFEDE6.toInt()
    private const val HOLE = 0xFF12110E.toInt()
    private const val INK = 0xFF26251F.toInt()
    private const val SOFT = 0xFF5F5C52.toInt()
    private const val RED = 0xFFD9381F.toInt()

    private fun face(c: Context, id: Int) = runCatching { ResourcesCompat.getFont(c, id) }.getOrNull() ?: Typeface.DEFAULT_BOLD

    /** As it hangs on the board on [today]; null without a date. */
    fun of(c: Context, day: String, time: String, today: LocalDate, high: Int): Bitmap? {
        val d = DateWords.day(day) ?: return null; val left = DateWords.left(d, DateWords.hour(time), today)
        return bitmap(c, DateWords.label(d), left?.first ?: "", left?.second == true, high)
    }
    /** On the photo just shared: the time is what needs checking there. */
    fun fresh(c: Context, day: LocalDate, time: LocalTime?, high: Int): Bitmap = bitmap(c, DateWords.label(day), time?.let(DateWords::time) ?: "NO TIME", false, high)

    /** [high]: the label's own height in pixels; the picture is a little larger. */
    fun bitmap(c: Context, first: String, second: String, close: Boolean, high: Int): Bitmap {
        val big = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { typeface = face(c, R.font.oswald_semibold); textSize = if (second.isEmpty()) 54f else 46f; color = INK }
        val small = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { typeface = face(c, R.font.dmmono_medium); textSize = 25f; letterSpacing = .04f; color = if (close) RED else SOFT }
        val w = 50f + max(big.measureText(first), small.measureText(second)) + 26f; val k = high / H
        val out = Bitmap.createBitmap(((w + 2 * AIR) * k).roundToInt().coerceAtLeast(1), ((H + 2 * AIR) * k).roundToInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val cv = Canvas(out); cv.scale(k, k); cv.translate(AIR, AIR)
        val r = RectF(0f, 0f, w, H)
        cv.drawRoundRect(RectF(2f, 5f, w - 2f, H + 4f), 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66000000; maskFilter = BlurMaskFilter(6f, BlurMaskFilter.Blur.NORMAL) })
        cv.drawRoundRect(r, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PAPER })
        cv.drawCircle(25f, H / 2, 7.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = HOLE })
        if (second.isEmpty()) cv.drawText(first, 50f, H / 2 + 20f, big) else { cv.drawText(first, 50f, 50f, big); cv.drawText(second, 50f, 82f, small) }
        return out
    }

    /** How wide a label is on a sticker [w] wide, and where its middle is, in parts of the sticker. */
    const val WIDE = .74f
    /** A sticker with its label, for the widget. */
    fun on(sticker: Bitmap, tag: Bitmap): Bitmap {
        val w = sticker.width * WIDE; val h = w * tag.height / tag.width
        val left = sticker.width * 1.05f - w; val top = sticker.height - h * .72f
        val out = Bitmap.createBitmap((sticker.width * 1.08f).roundToInt(), (top + h * 1.1f).roundToInt().coerceAtLeast(sticker.height), Bitmap.Config.ARGB_8888)
        val cv = Canvas(out); cv.drawBitmap(sticker, 0f, 0f, null)
        cv.rotate(TILT, left + w / 2, top + h / 2); cv.drawBitmap(tag, null, RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }
}
