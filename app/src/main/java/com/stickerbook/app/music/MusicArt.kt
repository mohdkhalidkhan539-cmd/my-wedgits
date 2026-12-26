package com.stickerbook.app.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.TodoFonts
import com.stickerbook.app.todo.at
import kotlin.math.min

/** What the Music widget shows. */
class MusicView(
    val kind: Kind, val title: String, val label: String, val playing: Boolean = false, val frac: Float? = null,
    val cover: Bitmap? = null, val badge: MusicApps.Badge? = null,
) {
    enum class Kind { ALLOW, EMPTY, SONG }

    companion object {
        val ALLOW = MusicView(Kind.ALLOW, "Your music", "TAP TO ALLOW_")
        val EMPTY = MusicView(Kind.EMPTY, "All quiet", "PLAY A SONG_")
    }
}

/** The Music widget as one picture in the Dial look: the cover is the dial, its arc is how far the song is. */
object MusicArt {
    private const val PAD = 14f

    class Geo(
        val card: RectF, val radius: Float, val dial: RectF, val badge: RectF?, val key: RectF?,
        val textX: Float, val textRight: Float, val textCy: Float, val titleSize: Float,
        /** tall only: where the cover goes while there is a song, which then needs no words or badge */
        val big: RectF? = null,
    )

    /** Tall: the cover and the key. Wide: the dial beside the words. Row: one strip. */
    fun geo(w: Float, h: Float): Geo {
        val card = RectF(4f, 2f, w - 4f, h - 6f)
        val cw = card.width(); val ch = card.height()
        if (ch >= 130f && cw < ch * 1.35f) {
            val x = card.left + PAD; val right = card.right - PAD
            val keyH = (ch * 0.22f).coerceIn(32f, 48f)
            val key = RectF(x, card.bottom - 13f - keyH, right, card.bottom - 13f)
            val size = if (ch >= 190f) 18f else 16f
            val block = 9f + 5f + size
            val d = min(key.top - 9f - block - 8f - (card.top + 12f), cw - 2 * PAD - 38f).coerceAtLeast(30f)
            val dial = RectF(x, card.top + 12f, x + d, card.top + 12f + d)
            val b = if (d >= 80f) 30f else 24f
            val room = key.top - 8f - (card.top + 10f)
            val bd = min(room, cw - 2 * PAD).coerceAtLeast(30f)
            val top = card.top + 10f + (room - bd) / 2f
            val big = RectF(card.centerX() - bd / 2f, top, card.centerX() + bd / 2f, top + bd)
            return Geo(card, 26f, dial, RectF(right - b, card.top + 13f, right, card.top + 13f + b), key, x, right, (dial.bottom + key.top) / 2f, size, big)
        }
        if (ch >= 110f && cw >= 230f) {
            val d = min(ch - 2 * PAD, cw * 0.42f)
            val dial = RectF(card.left + PAD, card.centerY() - d / 2f, card.left + PAD + d, card.centerY() + d / 2f)
            val x = dial.right + 16f; val right = card.right - PAD
            val key = RectF(x, card.bottom - PAD - 38f, right, card.bottom - PAD)
            val roomy = ch >= 124f
            val top = card.top + PAD + (if (roomy) 24f else 0f)
            return Geo(card, 26f, dial, if (roomy) RectF(right - 24f, card.top + PAD, right, card.top + PAD + 24f) else null, key, x, right, (top + key.top) / 2f, 17f)
        }
        val small = ch < 60f
        val d = min(ch - (if (small) 10f else 20f), cw * 0.4f).coerceAtLeast(20f)
        val x = card.left + (ch - d).coerceAtMost(28f) / 2f + 2f
        val dial = RectF(x, card.centerY() - d / 2f, x + d, card.centerY() + d / 2f)
        val kh = min(ch - 14f, 40f); val kw = if (cw >= 240f) 60f else 46f
        // too narrow for the key and the song name: then the whole strip opens the music app
        val key = if (cw >= 200f) RectF(card.right - 12f - kw, card.centerY() - kh / 2f, card.right - 12f, card.centerY() + kh / 2f) else null
        return Geo(card, min(26f, ch / 2.4f), dial, null, key, dial.right + 11f, (key?.left ?: card.right) - 10f, card.centerY(), if (small) 13f else 15f)
    }

    /** Where the key is drawn, in dp. */
    fun key(w: Float, h: Float): RectF? = com.stickerbook.app.widget.Small.of(w, h).let { if (it != null) com.stickerbook.app.widget.SmallArt.musicKey(w, h, it) else geo(w, h).key }

    private fun tp(size: Float, color: Int, tf: android.graphics.Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        textSize = size; this.color = color; typeface = tf
    }

    fun render(ctx: Context, w: Float, h: Float, v: MusicView, dark: Boolean, hour: Float? = null): Bitmap {
        com.stickerbook.app.widget.Small.of(w, h)?.let { return com.stickerbook.app.widget.SmallArt.music(ctx, w, h, it, v, dark, hour ?: TodoArt.hourNow()) }
        val p = Pal.of(dark).at(hour ?: TodoArt.hourNow())
        val g = geo(w, h)
        val s = com.stickerbook.app.widget.Crisp.scale(ctx, w, h)
        val bw = (w * s).toInt().coerceAtLeast(1); val bh = (h * s).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.scale(bw / w, bh / h)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)

        // the card: soft shadow, surface, dot grid, hairline
        val card = g.card; val r = g.radius
        cv.drawRoundRect(RectF(card.left + 3f, card.top + 4f, card.right - 3f, card.bottom + 3f), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) 0x66000000 else 0x26000000; maskFilter = BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL)
        })
        cv.drawRoundRect(card, r, r, fill.apply { color = p.bg })
        cv.save()
        cv.clipPath(Path().apply { addRoundRect(card, r, r, Path.Direction.CW) })
        val dots = ArrayList<Float>()
        var yy = card.top + 8f
        while (yy < card.bottom) { var xx = card.left + 8f; while (xx < card.right) { dots.add(xx); dots.add(yy); xx += 14f }; yy += 14f }
        cv.drawPoints(dots.toFloatArray(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) 0x1CFFFFFF else 0x1F26251F; strokeWidth = 1.2f; strokeCap = Paint.Cap.ROUND })
        cv.restore()
        cv.drawRoundRect(RectF(card.left + 0.5f, card.top + 0.5f, card.right - 0.5f, card.bottom - 0.5f), r - 0.5f, r - 0.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.9f; color = if (dark) 0x40FFFFFF else 0x14000000 })

        val coverOnly = g.big.takeIf { v.kind == MusicView.Kind.SONG }
        drawDial(cv, coverOnly ?: g.dial, v, p)

        if (v.kind == MusicView.Kind.SONG && coverOnly == null) g.badge?.let { b ->
            val cx = b.centerX(); val cy = b.centerY(); val br = b.width() / 2f
            fill.color = p.ink
            cv.drawCircle(cx, cy, br, fill)
            val ic = v.badge
            if (ic == null) note(cv, cx, cy, br * 1.05f, p.bg) else {
                cv.save()
                cv.clipPath(Path().apply { addCircle(cx, cy, br, Path.Direction.CW) })
                // drawables measure in whole pixels: draw it large, scaled down. A one-colour layer has a wide empty edge.
                val k = if (ic.oneColour) 1.5f else 1f
                cv.translate(cx, cy); cv.scale(b.width() * k / 200f, b.width() * k / 200f)
                if (ic.oneColour) ic.icon.setTint(p.bg)
                ic.icon.setBounds(-100, -100, 100, 100)
                ic.icon.draw(cv)
                cv.restore()
            }
        }

        // the words: a printed label over the title (an empty widget says its line first, then the hint)
        val song = v.kind == MusicView.Kind.SONG
        val pt = tp(g.titleSize, p.ink, TodoFonts.semibold(ctx))
        val pl = TodoArt.mono(ctx, 9f, p.mut, 0.1f)
        val half = (9f + 5f + g.titleSize) / 2f
        val labelCy = if (song) g.textCy - half + 4.5f else g.textCy + half - 4.5f
        val titleCy = if (song) g.textCy + half - g.titleSize / 2f else g.textCy - half + g.titleSize / 2f
        var lx = g.textX
        if (song && v.playing && coverOnly == null) { cv.drawCircle(lx + 2.5f, labelCy, 2.5f, fill.apply { color = p.red }); lx += 10f }
        val right = if (v.kind == MusicView.Kind.EMPTY) card.right - PAD else g.textRight // no key to keep clear of
        fun text(t: String, x: Float, cy: Float, pa: Paint) = cv.drawText(TodoArt.fit(t, pa, right - x), x, cy - (pa.ascent() + pa.descent()) / 2f, pa)
        if (coverOnly == null) {
            text(v.label.uppercase(), lx, labelCy, pl)
            text(v.title, g.textX, titleCy, pt)
        }

        g.key?.takeIf { v.kind != MusicView.Kind.EMPTY }?.let { k ->
            cv.drawRoundRect(k, k.height() / 2f, k.height() / 2f, fill.apply { color = p.btn })
            val cx = k.centerX(); val cy = k.centerY()
            fill.color = p.btnText
            when {
                !song -> {
                    val pa = TodoArt.mono(ctx, if (k.width() < 60f) 8f else 10f, p.btnText, 0.08f).apply { textAlign = Paint.Align.CENTER }
                    cv.drawText("ALLOW", cx, cy - (pa.ascent() + pa.descent()) / 2f, pa)
                }
                v.playing -> {
                    cv.drawRoundRect(RectF(cx - 5.5f, cy - 7f, cx - 1.8f, cy + 7f), 1f, 1f, fill)
                    cv.drawRoundRect(RectF(cx + 1.8f, cy - 7f, cx + 5.5f, cy + 7f), 1f, 1f, fill)
                }
                else -> cv.drawPath(Path().apply { moveTo(cx - 4.6f, cy - 7.2f); lineTo(cx + 7.2f, cy); lineTo(cx - 4.6f, cy + 7.2f); close() },
                    Paint(fill).apply { style = Paint.Style.FILL_AND_STROKE; strokeWidth = 1.4f; strokeJoin = Paint.Join.ROUND })
            }
        }
        return bmp
    }

    private fun drawDial(cv: Canvas, b: RectF, v: MusicView, p: Pal) {
        val d = b.width(); val cx = b.centerX(); val cy = b.centerY()
        val sw = (d * 0.065f).coerceIn(2.4f, 7f)
        val arc = RectF(b.left + sw / 2f, b.top + sw / 2f, b.right - sw / 2f, b.bottom - sw / 2f)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = sw; color = p.track }
        cv.drawArc(arc, 0f, 360f, false, ring)
        val f = v.frac ?: 0f
        if (f > 0.002f) cv.drawArc(arc, -90f, 360f * f.coerceAtMost(1f), false, ring.apply { color = p.ink; strokeCap = Paint.Cap.ROUND })
        val r = d / 2f - sw * 1.75f
        val face = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color = p.paper }
        val c = v.cover
        if (c != null && v.kind == MusicView.Kind.SONG) face.shader = BitmapShader(c, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(2 * r / c.width, 2 * r / c.height); postTranslate(cx - r, cy - r) })
        }
        cv.drawCircle(cx, cy, r, face)
        if (face.shader == null) note(cv, cx, cy, r * 0.95f, p.ink)
    }

    /** Two joined notes, about [size] across. */
    internal fun note(cv: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val u = size / 12f
        val x = cx - 6f * u; val y = cy - 5.8f * u
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = 1.4f * u; strokeJoin = Paint.Join.ROUND }
        cv.drawPath(Path().apply { moveTo(x + 4f * u, y + 9.2f * u); rLineTo(0f, -7f * u); rLineTo(6f * u, -1.2f * u); rLineTo(0f, 7f * u) }, line)
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        cv.drawCircle(x + 2.8f * u, y + 9.3f * u, 1.8f * u, dot)
        cv.drawCircle(x + 8.8f * u, y + 8f * u, 1.8f * u, dot)
    }
}
