package com.stickerbook.app.links

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextUtils
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.Sticker
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** A link drawn as a bookmark card sticker: cover on top, site, bold title, one line of description, white die-cut edge. */
object LinkArt {
    const val W = 600
    const val H = 560
    const val AR = H.toFloat() / W
    // movies: a poster in a film-strip frame
    const val MW = 600
    const val MH = 870
    const val MOVIE_AR = MH.toFloat() / MW
    fun arFor(type: String) = when (type) { "Movie" -> MOVIE_AR; "Product" -> PackArt.AR; else -> AR }

    private fun dir(c: Context) = File(c.filesDir, "links").apply { mkdirs() }
    fun coverFile(c: Context, id: String) = File(dir(c), "$id-cover.jpg")
    fun iconFile(c: Context, id: String) = File(dir(c), "$id-icon.png")
    /** A product without its background. */
    fun cutFile(c: Context, id: String) = File(dir(c), "$id-cut.png")

    private val SITE_COLORS = intArrayOf(0xFF5B6CFF.toInt(), 0xFF00A884.toInt(), 0xFFE0592A.toInt(), 0xFFB4489B.toInt(), 0xFF2F7DD1.toInt(), 0xFFC98A00.toInt(), 0xFF6B5BD6.toInt(), 0xFFD4405A.toInt())
    private val TYPE_COLORS = mapOf("Video" to 0xFFFF0033.toInt(), "Music" to 0xFF1DB954.toInt(), "Place" to 0xFF1A73E8.toInt(), "Article" to 0xFF2F7D5A.toInt())

    fun colorFor(s: Sticker): Int = TYPE_COLORS[s.ltype] ?: SITE_COLORS[(s.site.ifEmpty { s.url }.hashCode() and 0x7fffffff) % SITE_COLORS.size]

    private fun rr(r: RectF, tl: Float, tr: Float, br: Float, bl: Float) = Path().apply {
        addRoundRect(r, floatArrayOf(tl, tl, tr, tr, br, br, bl, bl), Path.Direction.CW)
    }

    fun bitmap(s: Sticker, cover: Bitmap?, icon: Bitmap?, k: Float): Bitmap {
        if (s.ltype == "Movie") return poster(s, cover, k)
        val bmp = Bitmap.createBitmap((W * k).roundToInt(), (H * k).roundToInt(), Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp); cv.scale(k, k)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val accent = colorFor(s)
        // white die-cut edge, then the card
        p.color = 0xFFFFFFFF.toInt(); cv.drawRoundRect(RectF(4f, 4f, W - 4f, H - 4f), 44f, 44f, p)
        val card = RectF(20f, 20f, W - 20f, H - 20f)
        p.color = 0xFFFBFAF7.toInt(); cv.drawRoundRect(card, 30f, 30f, p)
        // cover
        val cr = RectF(card.left, card.top, card.right, card.top + 300f)
        cv.save(); cv.clipPath(rr(cr, 30f, 30f, 0f, 0f))
        if (cover != null) {
            val sw = cover.width.toFloat(); val sh = cover.height.toFloat()
            val sc = max(cr.width() / sw, cr.height() / sh)
            val vw = cr.width() / sc; val vh = cr.height() / sc
            val sx = ((sw - vw) / 2).roundToInt(); val sy = ((sh - vh) / 3).roundToInt().coerceAtLeast(0) // a little above centre: faces, titles
            cv.drawBitmap(cover, Rect(sx, sy, (sx + vw).roundToInt(), (sy + vh).roundToInt()), cr, p)
        } else {
            p.shader = LinearGradient(cr.left, cr.top, cr.right, cr.bottom, accent, blend(accent, 0xFF000000.toInt(), 0.35f), Shader.TileMode.CLAMP)
            cv.drawRect(cr, p); p.shader = null
            p.color = 0x33FFFFFF; cv.drawCircle(cr.centerX(), cr.centerY(), 78f, p)
            if (icon != null) {
                p.color = 0xFFFFFFFF.toInt(); cv.drawCircle(cr.centerX(), cr.centerY(), 56f, p)
                cv.save(); cv.clipPath(Path().apply { addCircle(cr.centerX(), cr.centerY(), 40f, Path.Direction.CW) })
                cv.drawBitmap(icon, null, RectF(cr.centerX() - 40f, cr.centerY() - 40f, cr.centerX() + 40f, cr.centerY() + 40f), p); cv.restore()
            } else {
                p.color = 0xFFFFFFFF.toInt(); p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); p.textSize = 92f; p.textAlign = Paint.Align.CENTER
                cv.drawText((s.site.ifEmpty { "?" }).take(1).uppercase(), cr.centerX(), cr.centerY() + 32f, p); p.textAlign = Paint.Align.LEFT
            }
        }
        // a soft fade under the type badge
        p.shader = LinearGradient(0f, cr.top, 0f, cr.top + 90f, 0x55000000, 0x00000000, Shader.TileMode.CLAMP); cv.drawRect(cr.left, cr.top, cr.right, cr.top + 90f, p); p.shader = null
        cv.restore()
        // type badge
        val label = when (s.ltype) { "Video" -> "▶  VIDEO"; "Music" -> "♪  MUSIC"; "Place" -> "PLACE"; "Article" -> "ARTICLE"; else -> "LINK" }
        p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); p.textSize = 19f; p.letterSpacing = 0.08f
        val lw = p.measureText(label)
        p.color = 0x8C000000.toInt(); cv.drawRoundRect(RectF(cr.left + 18f, cr.top + 18f, cr.left + 18f + lw + 28f, cr.top + 54f), 18f, 18f, p)
        p.color = 0xFFFFFFFF.toInt(); cv.drawText(label, cr.left + 32f, cr.top + 43f, p); p.letterSpacing = 0f
        // site row
        val x0 = card.left + 26f; var y = cr.bottom + 26f
        if (icon != null) {
            cv.save(); cv.clipPath(rr(RectF(x0, y, x0 + 30f, y + 30f), 8f, 8f, 8f, 8f))
            cv.drawBitmap(icon, null, RectF(x0, y, x0 + 30f, y + 30f), p); cv.restore()
        } else { p.color = accent; cv.drawRoundRect(RectF(x0, y, x0 + 30f, y + 30f), 8f, 8f, p) }
        p.color = 0xFF7A756B.toInt(); p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); p.textSize = 23f
        cv.drawText(ellipsize(s.site.ifEmpty { LinkMeta.host(s.url) }, p, card.width() - 100f), x0 + 42f, y + 23f, p)
        // title: bold, two lines
        y += 74f
        p.color = 0xFF22201C.toInt(); p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); p.textSize = 34f
        val tw = card.width() - 52f
        val lines = wrap(s.title.ifEmpty { LinkMeta.guessTitle(s.url) }, p, tw, 2)
        for (l in lines) { cv.drawText(l, x0, y, p); y += 42f }
        // one line about it
        if (s.desc.isNotBlank()) {
            p.color = 0xFF8B857A.toInt(); p.typeface = Typeface.DEFAULT; p.textSize = 23f
            cv.drawText(ellipsize(s.desc, p, tw), x0, y + 4f, p)
        }
        // a hairline where the card meets the edge
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.5f; p.color = 0x14000000; cv.drawRoundRect(card, 30f, 30f, p)
        return bmp
    }

    private const val FILM = 0xFF8A6A56.toInt()

    /**
     * A film page, saved as its poster on a strip of film: brown frame with rounded corners and a column of
     * sprocket holes down each side, over the poster.
     */
    private fun poster(s: Sticker, cover: Bitmap?, k: Float): Bitmap {
        val bmp = Bitmap.createBitmap((MW * k).roundToInt(), (MH * k).roundToInt(), Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp); cv.scale(k, k)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val outer = RectF(0f, 0f, MW.toFloat(), MH.toFloat())
        p.color = FILM; cv.drawRoundRect(outer, 26f, 26f, p)
        val pic = RectF(9f, 9f, MW - 9f, MH - 9f)
        cv.save(); cv.clipPath(rr(pic, 20f, 20f, 20f, 20f))
        if (cover != null) {
            // fill the frame (posters are about 2:3, so little is cut)
            val sw = cover.width.toFloat(); val sh = cover.height.toFloat()
            val sc = max(pic.width() / sw, pic.height() / sh)
            val vw = pic.width() / sc; val vh = pic.height() / sc
            val sx = ((sw - vw) / 2).roundToInt(); val sy = ((sh - vh) / 2).roundToInt()
            cv.drawBitmap(cover, Rect(sx, sy, (sx + vw).roundToInt(), (sy + vh).roundToInt()), pic, p)
        } else {
            // no poster found: a dark title card
            p.shader = LinearGradient(0f, pic.top, 0f, pic.bottom, 0xFF2B211C.toInt(), 0xFF120E0C.toInt(), Shader.TileMode.CLAMP)
            cv.drawRect(pic, p); p.shader = null
            p.color = 0xFFF3E9DC.toInt(); p.typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); p.textSize = 52f; p.letterSpacing = 0.06f
            p.textAlign = Paint.Align.CENTER
            val lines = wrap(s.title.ifEmpty { LinkMeta.guessTitle(s.url) }.uppercase(), p, pic.width() - 120f, 4)
            var y = pic.centerY() - (lines.size - 1) * 31f + 18f
            for (l in lines) { cv.drawText(l, pic.centerX(), y, p); y += 62f }
            p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); p.textSize = 22f; p.letterSpacing = 0.2f; p.color = 0x99F3E9DC.toInt()
            cv.drawText(s.site.uppercase(), pic.centerX(), pic.bottom - 60f, p)
            p.textAlign = Paint.Align.LEFT; p.letterSpacing = 0f
        }
        // a faint grain of light at the edges, like a print
        p.shader = LinearGradient(pic.left, 0f, pic.left + 70f, 0f, 0x33000000, 0x00000000, Shader.TileMode.CLAMP); cv.drawRect(pic.left, pic.top, pic.left + 70f, pic.bottom, p)
        p.shader = LinearGradient(pic.right, 0f, pic.right - 70f, 0f, 0x33000000, 0x00000000, Shader.TileMode.CLAMP); cv.drawRect(pic.right - 70f, pic.top, pic.right, pic.bottom, p)
        p.shader = null
        cv.restore()
        // sprocket holes down both sides
        val hole = 23f; val gap = 21.5f
        val n = ((pic.height() - 40f + gap) / (hole + gap)).toInt()
        val top = pic.top + (pic.height() - (n * hole + (n - 1) * gap)) / 2
        p.color = FILM
        for (i in 0 until n) {
            val y = top + i * (hole + gap)
            cv.drawRoundRect(RectF(pic.left + 16f, y, pic.left + 16f + hole, y + hole), 6f, 6f, p)
            cv.drawRoundRect(RectF(pic.right - 16f - hole, y, pic.right - 16f, y + hole), 6f, 6f, p)
        }
        if (s.watched > 0) punch(cv, pic)
        return bmp
    }

    /** Seen: a hole punched clean through the top corner, like a used ticket. */
    private fun punch(cv: Canvas, pic: RectF) {
        val cx = pic.right - 82f; val cy = pic.top + 82f; val r = 30f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // the paper pressed in around the hole: a soft dark rim, a bright edge where it tore
        p.color = 0x55000000; cv.drawCircle(cx + 1.5f, cy + 2.5f, r + 6f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = 0x66FFFFFF
        cv.drawCircle(cx, cy, r + 2f, p)
        p.style = Paint.Style.FILL
        p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
        cv.drawCircle(cx, cy, r, p)
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(x: Int, sh: Int) = (x shr sh) and 0xFF
        val r = (ch(a, 16) + (ch(b, 16) - ch(a, 16)) * t).roundToInt(); val g = (ch(a, 8) + (ch(b, 8) - ch(a, 8)) * t).roundToInt(); val bl = (ch(a, 0) + (ch(b, 0) - ch(a, 0)) * t).roundToInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }

    private fun ellipsize(t: String, p: Paint, w: Float): String =
        TextUtils.ellipsize(t.replace('\n', ' '), android.text.TextPaint(p), w, TextUtils.TruncateAt.END).toString()

    private fun wrap(t: String, p: Paint, w: Float, maxLines: Int): List<String> {
        val words = t.replace('\n', ' ').split(' ').filter { it.isNotEmpty() }
        val out = ArrayList<String>(); var cur = ""; var i = 0
        while (i < words.size && out.size < maxLines) {
            val tr = if (cur.isEmpty()) words[i] else "$cur ${words[i]}"
            if (p.measureText(tr) <= w) { cur = tr; i++; continue }
            if (cur.isEmpty()) { out += ellipsize(words[i], p, w); i++; continue }
            out += cur; cur = ""
        }
        if (cur.isNotEmpty() && out.size < maxLines) out += cur
        if (i < words.size && out.isNotEmpty()) out[out.size - 1] = ellipsize(out.last() + " " + words.drop(i).joinToString(" "), p, w)
        return out
    }

    /** Writes the link's sticker images from its saved cover and icon. */
    fun save(c: Context, s: Sticker) {
        val cover = coverFile(c, s.id).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
        val icon = iconFile(c, s.id).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
        val item = if (s.ltype == "Product") cutFile(c, s.id).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) } else null
        fun draw(k: Float) = if (s.ltype == "Product") PackArt.bitmap(c, s, item, cover, icon, k) else bitmap(s, cover, icon, k)
        FileOutputStream(Library.fullFile(c, s.id)).use { draw(2f).compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileOutputStream(Library.smallFile(c, s.id)).use { draw(0.7f).compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (s.watched > 0) com.stickerbook.app.tickets.Pile.refresh(c) // perhaps its poster was just found
    }

    fun saveCover(c: Context, id: String, b: Bitmap) {
        val sc = minOf(1f, 1200f / maxOf(b.width, b.height))
        val x = if (sc < 1f) Bitmap.createScaledBitmap(b, (b.width * sc).roundToInt(), (b.height * sc).roundToInt(), true) else b
        FileOutputStream(coverFile(c, id)).use { x.compress(Bitmap.CompressFormat.JPEG, 88, it) }
    }

    /** Keeps a product's photo, and the product cut out of it when that works. */
    suspend fun saveProduct(c: Context, id: String, photo: Bitmap) {
        saveCover(c, id, photo)
        val cut = CutOut.of(photo)
        if (cut == null) cutFile(c, id).delete() else FileOutputStream(cutFile(c, id)).use { cut.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    fun saveIcon(c: Context, id: String, b: Bitmap) {
        FileOutputStream(iconFile(c, id)).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
