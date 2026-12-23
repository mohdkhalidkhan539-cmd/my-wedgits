package com.stickerbook.app.links

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.stickerbook.app.R
import com.stickerbook.app.data.Sticker
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A product from a shop, packed like a toy: on a card with a hole to hang it by, in a clear bubble, with its price stuck on. */
object PackArt {
    // measured in hundredths of the card's height
    const val W = 74f
    const val H = 100f
    const val AR = H / W
    private const val UNIT = 8.108f // the card is 600 wide, like the other link stickers

    /** Card colours, all in one quiet key: hue, top left, bottom right. */
    private val tones = listOf(
        Triple(5f, 0xFFC2664F, 0xFF9C4836), Triple(25f, 0xFFC98352, 0xFFA5623A), Triple(42f, 0xFFDCA938, 0xFFBA861E), Triple(80f, 0xFF8F9A55, 0xFF6B7539),
        Triple(150f, 0xFF5F9378, 0xFF3E6D56), Triple(187f, 0xFF5B9499, 0xFF3B6F75), Triple(215f, 0xFF7388A5, 0xFF516682), Triple(265f, 0xFF8B7FB0, 0xFF665A8C), Triple(330f, 0xFFB57592, 0xFF8F526F),
    )

    /** The card's colour follows the product's own. A black, white or grey one gets any of them, but always the same. */
    fun tone(item: Bitmap?, name: String): Pair<Int, Int> {
        val got = FloatArray(tones.size); var seen = 0
        if (item != null) {
            val s = Bitmap.createScaledBitmap(item, 48, max(1, 48 * item.height / item.width).coerceAtMost(120), true)
            val px = IntArray(s.width * s.height); s.getPixels(px, 0, s.width, 0, 0, s.width, s.height)
            val hsv = FloatArray(3)
            for (c in px) if ((c ushr 24) > 128) {
                seen++
                Color.colorToHSV(c, hsv)
                if (hsv[1] < 0.22f || hsv[2] < 0.15f) continue
                val near = tones.indices.minBy { i -> abs(tones[i].first - hsv[0]).let { d -> min(d, 360f - d) } }
                got[near] += hsv[1] * (0.4f + hsv[2])
            }
        }
        val best = got.indices.maxBy { got[it] }
        val i = if (seen > 0 && got[best] > seen * 0.04f) best else (name.hashCode() and 0x7fffffff) % tones.size
        return tones[i].second.toInt() to tones[i].third.toInt()
    }

    private var faces: Triple<Typeface, Typeface, Typeface>? = null
    private fun faces(c: Context) = faces ?: run {
        fun f(id: Int) = runCatching { ResourcesCompat.getFont(c, id) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        Triple(f(R.font.jakarta_semibold), f(R.font.dmmono_medium), f(R.font.oswald_semibold)).also { faces = it }
    }

    /** A little tooth on the card, so it reads as printed board. */
    private val grain by lazy {
        val b = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888); val r = java.util.Random(7)
        b.setPixels(IntArray(128 * 128) { val g = r.nextInt(255); Color.argb(13, g, g, g) }, 0, 128, 0, 0, 128, 128)
        BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    /** [item]: the product cut out; [photo]: the whole picture, when it couldn't be; [icon]: the shop's, when there is no picture at all. */
    fun bitmap(c: Context, s: Sticker, item: Bitmap?, photo: Bitmap?, icon: Bitmap?, k: Float): Bitmap {
        val (sans, mono, bold) = faces(c)
        val out = Bitmap.createBitmap((W * UNIT * k).roundToInt(), (H * UNIT * k).roundToInt(), Bitmap.Config.ARGB_8888)
        val cv = Canvas(out); cv.scale(UNIT * k, UNIT * k)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val name = Shop.short(s.title.ifEmpty { LinkMeta.guessTitle(s.url) })
        fun box(r: RectF, round: Float, color: Int) { p.color = color; cv.drawRoundRect(r, round, round, p) }
        fun shadow(blur: Float, down: Float, color: Int, draw: (Paint) -> Unit) {
            val q = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL) }
            cv.save(); cv.translate(0f, down); draw(q); cv.restore()
        }

        // the white die-cut edge, then the card
        box(RectF(0f, 0f, W, H), 4.4f, Color.WHITE)
        val card = RectF(2f, 2f, W - 2f, H - 2f)
        val (top, bottom) = tone(item ?: photo, name)
        cv.save(); cv.clipPath(Path().apply { addRoundRect(card, 3f, 3f, Path.Direction.CW) })
        p.color = Color.BLACK; p.shader = LinearGradient(0f, 0f, W, H, top, bottom, Shader.TileMode.CLAMP); cv.drawRect(card, p); p.shader = null
        p.color = 0x14FFFFFF
        for (i in 0 until 12) { cv.save(); cv.translate(W / 2, 52f); cv.rotate(i * 30f); cv.drawPath(Path().apply { moveTo(0f, 0f); lineTo(-9f, -90f); lineTo(9f, -90f); close() }, p); cv.restore() }
        cv.save(); cv.scale(1 / UNIT, 1 / UNIT); p.color = Color.BLACK; p.shader = grain; cv.drawRect(0f, 0f, W * UNIT, H * UNIT, p); p.shader = null; cv.restore()
        cv.restore()
        // the hole it hangs from goes right through
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        cv.drawRoundRect(RectF(W / 2 - 9f, 5f, W / 2 + 9f, 8f), 1.5f, 1.5f, p); cv.drawCircle(W / 2, 5.9f, 2.7f, p)
        p.xfermode = null

        // its name, on one line if that stays readable, and the shop
        val t = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { textAlign = Paint.Align.CENTER; color = 0xFFFFFAF0.toInt(); isLinearText = true }
        val wide = W - 12f
        t.typeface = sans; t.textSize = 6.4f
        val one = t.textSize * min(1f, wide / t.measureText(name))
        if (one >= 4.9f) { t.textSize = one; cv.drawText(name, W / 2, 17f, t) }
        else {
            t.textSize = 4.9f
            val words = name.split(' '); var first = ""; var n = 0
            while (n < words.size && t.measureText("$first ${words[n]}".trim()) <= wide) { first = "$first ${words[n]}".trim(); n++ }
            if (n == 0) { first = words[0]; n = 1 }
            fun fit(x: String) = TextUtils.ellipsize(x, t, wide, TextUtils.TruncateAt.END).toString()
            cv.drawText(fit(first), W / 2, 14.2f, t); cv.drawText(fit(words.drop(n).joinToString(" ")), W / 2, 19.4f, t)
        }
        t.typeface = mono; t.textSize = 2.9f; t.letterSpacing = 0.13f; t.color = 0xCCFFFAF0.toInt()
        cv.drawText(TextUtils.ellipsize(s.site.ifEmpty { LinkMeta.host(s.url) }.uppercase(), t, wide, TextUtils.TruncateAt.END).toString(), W / 2 + 0.19f, if (one >= 4.9f) 22.2f else 23.9f, t)
        t.letterSpacing = 0f

        // the clear bubble with the product in it
        val bub = RectF(7f, 27f, W - 7f, 82f); val round = 6f
        shadow(1.1f, 1.3f, 0x591E160C) { cv.drawRoundRect(bub, round, round, it) }
        box(bub, round, 0xFFF3EFE5.toInt())
        cv.save(); cv.clipPath(Path().apply { addRoundRect(bub, round, round, Path.Direction.CW) })
        p.color = Color.BLACK; p.shader = LinearGradient(0f, bub.top, 0f, bub.bottom, 0xFFFBF8F0.toInt(), 0xFFDDD7C8.toInt(), Shader.TileMode.CLAMP); cv.drawRect(bub, p); p.shader = null
        if (item != null) {
            val f = min((bub.width() - 9f) / item.width, (bub.height() - 8f) / item.height)
            val at = RectF(bub.centerX() - item.width * f / 2, bub.centerY() - item.height * f / 2, bub.centerX() + item.width * f / 2, bub.centerY() + item.height * f / 2)
            // its shadow: its own shape, small and soft
            val small = Bitmap.createScaledBitmap(item, max(1, item.width / 4), max(1, item.height / 4), true)
            val off = IntArray(2)
            val blur = Paint().apply { maskFilter = BlurMaskFilter(1.5f / f / 4f, BlurMaskFilter.Blur.NORMAL) }
            val shape = small.extractAlpha(blur, off)
            p.color = 0x591E160C
            cv.save(); cv.translate(at.left, at.top + 2f); cv.scale(f * 4, f * 4); cv.drawBitmap(shape, off[0].toFloat(), off[1].toFloat(), p); cv.restore()
            p.color = Color.BLACK; cv.drawBitmap(item, null, at, p)
        } else if (photo != null) {
            val f = max(bub.width() / photo.width, bub.height() / photo.height)
            cv.drawBitmap(photo, null, RectF(bub.centerX() - photo.width * f / 2, bub.centerY() - photo.height * f / 2, bub.centerX() + photo.width * f / 2, bub.centerY() + photo.height * f / 2), p)
        } else if (icon != null) {
            val r = 9f; cv.save(); cv.clipPath(Path().apply { addRoundRect(RectF(bub.centerX() - r, bub.centerY() - r, bub.centerX() + r, bub.centerY() + r), 4f, 4f, Path.Direction.CW) })
            cv.drawBitmap(icon, null, RectF(bub.centerX() - r, bub.centerY() - r, bub.centerX() + r, bub.centerY() + r), p); cv.restore()
        } else {
            t.typeface = sans; t.textSize = 22f; t.color = 0x5926251F
            cv.drawText(s.site.ifEmpty { "?" }.take(1).uppercase(), bub.centerX(), bub.centerY() + 8f, t)
        }
        // the plastic: a bright rim, a faint fold inside it, light from the left
        p.style = Paint.Style.STROKE
        fun rim(inset: Float, width: Float, r: Float, color: Int) { p.strokeWidth = width; p.color = color; cv.drawRoundRect(RectF(bub.left + inset, bub.top + inset, bub.right - inset, bub.bottom - inset), r, r, p) }
        rim(1.6f, 1.1f, 4.8f, 0xD0FFFFFF.toInt()); rim(2.5f, 0.5f, 4.2f, 0x14000000)
        p.style = Paint.Style.FILL; p.color = Color.BLACK
        p.shader = LinearGradient(bub.left, 0f, bub.centerX(), 0f, 0x70FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        cv.drawPath(Path().apply { moveTo(bub.left + 4f, bub.top + 4f); lineTo(bub.left + bub.width() * 0.34f, bub.top + 4f); lineTo(bub.left + 4f, bub.top + bub.height() * 0.55f); close() }, p); p.shader = null
        cv.restore()

        // its price
        if (s.price.isNotEmpty()) {
            val high = 14.5f; val size = high * 0.8f
            val sign = s.price.takeWhile { !it.isDigit() }; val figures = s.price.drop(sign.length)
            t.textAlign = Paint.Align.LEFT; t.color = 0xFF1D1B16.toInt()
            // Oswald has no ₹: the sign is Jakarta's, narrowed to match
            fun asSign() { t.typeface = sans; t.textSize = size * 1.02f; t.textScaleX = 0.74f; t.isFakeBoldText = true }
            fun asFigures() { t.typeface = bold; t.textSize = size; t.textScaleX = 1f; t.isFakeBoldText = false }
            asSign(); val ws = t.measureText(sign); asFigures(); val wf = t.measureText(figures)
            val all = ws + wf + 0.3f
            val wideTag = (all + 6f).coerceIn(36f, 54f)
            cv.save(); cv.translate(66.8f - wideTag / 2, 88f); cv.rotate(-4f)
            val tag = RectF(-wideTag / 2, -high / 2, wideTag / 2, high / 2)
            shadow(0.7f, 0.8f, 0x661E160C) { cv.drawRoundRect(tag, 2f, 2f, it) }
            box(tag, 2f, 0xFFFFDB45.toInt())
            val fit = min(1f, wideTag * 0.88f / all); cv.scale(fit, fit)
            asSign(); cv.drawText(sign, -all / 2, high * 0.29f, t); asFigures(); cv.drawText(figures, -all / 2 + ws + 0.3f, high * 0.29f, t)
            cv.restore()
        }
        return out
    }
}
