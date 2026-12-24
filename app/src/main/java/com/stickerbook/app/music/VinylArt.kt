package com.stickerbook.app.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import com.stickerbook.app.R
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.TodoFonts
import com.stickerbook.app.todo.at
import com.stickerbook.app.widget.Crisp
import com.stickerbook.app.widget.Small
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The pieces of the Vinyl widget. The record, the arm and its bearing are photo-like pictures (rendered from a 3D
 * model); the card, the hollows, the shadows and the white line are drawn here. Everything is measured on a
 * [W] x [H] sheet, centred on the card and scaled to fit it.
 */
object VinylArt {
    const val W = 170f; const val H = 178f
    /** the record's centre and radius, its cover's radius, and the square around it (with room for its shadow) */
    const val CX = 85f; const val CY = 87f; const val RAD = 67f
    const val L = RAD * 0.46f
    const val HALF = 77f
    /** the arm's bearing and length. The arm's animations in res/anim turn about this same point. */
    private const val PX = 149f; private const val PY = 23f; private const val ARM = 86f
    private const val ARM_DRAWN = 100f // which way it lies in its picture, in degrees
    private const val FIRST = RAD * 0.955f; private const val LAST = L * 1.17f
    private const val GAP = 2.42f

    enum class Style { LIGHT, DARK, NONE }

    /** What the cover's place says when there is no cover to show. */
    enum class Blank { NOTE, ALLOW, EMPTY }

    /** How far from the record's centre the needle is when the song is [q] (0..1) through. */
    fun groove(q: Float) = FIRST - (FIRST - LAST) * q.coerceIn(0f, 1f)

    /** The arm's direction, in degrees, with its needle [dist] from the record's centre. */
    fun aim(dist: Float): Float {
        val dx = CX - PX; val dy = CY - PY; val d2 = dx * dx + dy * dy
        return ((atan2(dy, dx) - acos((ARM * ARM + d2 - dist * dist) / (2 * ARM * sqrt(d2)))) * 180 / PI).toFloat()
    }
    val parked = aim(RAD + 6f)
    fun playing(q: Float) = aim(groove(q))

    /** Where the sheet sits in a widget of [w] x [h] dp: scale, left, top. */
    fun place(w: Float, h: Float): Triple<Float, Float, Float> {
        val k = min(w / W, h / H)
        // the card's own margins are 2 above and 6 below, so its middle is a little above the widget's
        return Triple(k, (w - W * k) / 2f, ((2f + h - 6f) / 2f - CY * k).coerceIn(0f, (h - H * k).coerceAtLeast(0f)))
    }

    /**
     * Pixels for one dp: finer than the screen, so it stays sharp when the home screen stretches it, as long as the
     * layers (the card, the arm, and two records during a change) stay together under Android's limit for a widget.
     */
    private fun fine(ctx: Context, w: Float, h: Float): Float {
        val k = place(w, h).first
        return min(ctx.resources.displayMetrics.density * 1.5f, sqrt(Crisp.screen(ctx) * 1.35f / (w * h + k * k * (W * H + 2 * 4 * HALF * HALF))))
    }

    /** Pixels for one unit of the sheet. */
    fun scale(ctx: Context, w: Float, h: Float) = fine(ctx, w, h) * place(w, h).first

    private val sprites = object : LruCache<String, Bitmap>(8 * 1024 * 1024) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount }

    /** A picture at the size it is needed, so nothing large is kept. */
    private fun sprite(ctx: Context, id: Int, px: Int): Bitmap = sprites.get("$id/$px") ?: run {
        val o = BitmapFactory.Options().apply { inScaled = false; inJustDecodeBounds = true }
        BitmapFactory.decodeResource(ctx.resources, id, o)
        o.inJustDecodeBounds = false; o.inSampleSize = 1
        while (o.outWidth / (o.inSampleSize * 2) >= px) o.inSampleSize *= 2
        val full = BitmapFactory.decodeResource(ctx.resources, id, o)
        Bitmap.createScaledBitmap(full, px, px, true).also { sprites.put("$id/$px", it) }
    }

    private fun paint(block: Paint.() -> Unit = {}) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply(block)
    private fun blur(r: Float) = BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL)
    private fun box(cx: Float, cy: Float, r: Float) = RectF(cx - r, cy - r, cx + r, cy + r)
    private fun sheet(s: Float, w: Float, h: Float): Pair<Bitmap, Canvas> {
        val b = Bitmap.createBitmap(ceil(w * s).toInt().coerceAtLeast(1), ceil(h * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        return b to Canvas(b).apply { scale(b.width / w, b.height / h) }
    }

    /** The bottom layer: the shared card with its two hollows and the arm's bearing. [w] and [h] are the widget's size in dp. */
    fun card(ctx: Context, w: Float, h: Float, style: Style, hour: Float): Bitmap {
        val dark = style == Style.DARK
        val s = fine(ctx, w, h)
        val (out, c) = sheet(s, w, h)
        val (k, ox, oy) = place(w, h)
        val card = RectF(4f, 2f, w - 4f, h - 6f); val r = min(26f, card.height() / 2.4f)
        if (style != Style.NONE) {
            val p = Pal.of(dark).at(hour)
            c.drawRoundRect(RectF(card.left + 3f, card.top + 4f, card.right - 3f, card.bottom + 3f), r, r, paint { color = if (dark) 0x66000000 else 0x26000000; maskFilter = blur(4f) })
            c.drawRoundRect(card, r, r, paint { color = p.bg })
            c.save(); c.clipPath(Path().apply { addRoundRect(card, r, r, Path.Direction.CW) })
            val dots = ArrayList<Float>()
            var y = card.top + 8f
            while (y < card.bottom) { var x = card.left + 8f; while (x < card.right) { dots.add(x); dots.add(y); x += 14f }; y += 14f }
            c.drawPoints(dots.toFloatArray(), paint { color = if (dark) 0x0DFFFFFF else 0x1F26251F; strokeWidth = 1.2f; strokeCap = Paint.Cap.ROUND })
            // the light on the record comes from the top left: a little of it falls on the card too
            c.drawRoundRect(card, r, r, paint { shader = LinearGradient(card.left, card.top, card.right, card.bottom, if (dark) 0x0CFFFFFF else 0x4DFFFFFF, if (dark) 0x1F000000 else 0x0D000000, Shader.TileMode.CLAMP) })
            c.save(); c.translate(ox, oy); c.scale(k, k)
            hollow(c, CX, CY, RAD + 5f, dark); hollow(c, PX, PY, 13.5f, dark)
            c.restore(); c.restore()
            c.drawRoundRect(RectF(card.left + .5f, card.top + .5f, card.right - .5f, card.bottom - .5f), r - .5f, r - .5f, paint { this.style = Paint.Style.STROKE; strokeWidth = .9f; color = if (dark) 0x40FFFFFF else 0x14000000 })
        }
        c.translate(ox, oy); c.scale(k, k)
        c.drawCircle(PX, PY + 1.2f, 11.2f, paint { color = 0x73000000; maskFilter = blur(1.6f) })
        c.drawBitmap(sprite(ctx, R.drawable.vinyl_base, ceil(26f * k * s).toInt()), null, box(PX, PY, 13f), paint())
        return out
    }

    /** A shallow round hollow in the card. */
    private fun hollow(c: Canvas, x: Float, y: Float, r: Float, dark: Boolean) {
        c.save(); c.clipPath(Path().apply { addCircle(x, y, r, Path.Direction.CW) })
        c.drawCircle(x, y, r, paint { color = if (dark) 0x4D000000 else 0x14000000 })
        c.drawCircle(x + 1.6f, y + 2.2f, r + 3.4f, paint { style = Paint.Style.STROKE; strokeWidth = 6f; color = if (dark) 0xB3000000.toInt() else 0x803C3424.toInt(); maskFilter = blur(2.6f) })
        c.restore()
        val e = r * .7f
        c.drawCircle(x, y, r, paint {
            style = Paint.Style.STROKE; strokeWidth = .8f
            shader = LinearGradient(x - e, y - e, x + e, y + e, intArrayOf(if (dark) 0x66000000 else 0x26000000, 0, if (dark) 0x40FFFFFF else 0xE6FFFFFF.toInt()), null, Shader.TileMode.CLAMP)
        })
    }

    /** The record with its white line grown to [q]. */
    fun record(ctx: Context, s: Float, q: Float): Bitmap {
        val (out, c) = sheet(s, 2 * HALF, 2 * HALF)
        c.translate(HALF, HALF)
        c.drawCircle(.8f, 1.3f, RAD - .2f, paint { color = 0x9E000000.toInt(); maskFilter = blur(2.2f) })
        val half = RAD * 58f / 56f; val px = ceil(2 * half * s).toInt()
        c.drawBitmap(sprite(ctx, R.drawable.vinyl_record, px), null, box(0f, 0f, half), paint())
        val n = floor((FIRST - LAST) / GAP).toInt(); val at = q.coerceIn(0f, 1f) * n
        if (at > 0f) {
            // the line starts at the needle, and the played part shows an all-white record through it
            val a = Math.toRadians(playing(q).toDouble())
            val from = Math.toDegrees(atan2(PY + sin(a) * ARM - CY, PX + cos(a) * ARM - CX)).toFloat()
            c.saveLayer(box(0f, 0f, half), null)
            val line = paint { style = Paint.Style.STROKE; strokeWidth = GAP * .6f; strokeCap = Paint.Cap.ROUND }
            for (i in 0 until n) {
                val f = min(1f, at - i); if (f <= 0f) break
                c.drawArc(box(0f, 0f, FIRST - (i + .5f) * GAP), from, 360f * f, false, line)
            }
            c.drawBitmap(sprite(ctx, R.drawable.vinyl_white, px), null, box(0f, 0f, half), paint { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) })
            c.restore()
        }
        return out
    }

    /** The cover, cut round with a hole for the spindle. It always stays upright. */
    private fun label(ctx: Context, s: Float, cover: Bitmap?, blank: Blank): Bitmap {
        val (out, c) = sheet(s, 2 * L, 2 * L)
        c.translate(L, L)
        if (cover != null && blank == Blank.NOTE) {
            c.drawBitmap(cover, null, box(0f, 0f, L), paint())
            c.drawCircle(0f, 0f, L, paint { color = 0x0F000000 }) // printed, not lit from behind
        } else {
            c.drawCircle(0f, 0f, L, paint { color = Pal.LIGHT.bg })
            if (blank == Blank.NOTE) MusicArt.note(c, 0f, -L * .5f, 14f, Pal.LIGHT.ink)
            else {
                val t = paint { textAlign = Paint.Align.CENTER; textSize = 7.6f; letterSpacing = .08f; typeface = TodoFonts.monoMedium(ctx); color = Pal.LIGHT.ink }
                val (a, b) = if (blank == Blank.ALLOW) "TAP TO" to "ALLOW_" else "PLAY" to "A SONG_"
                c.drawText(a, 0f, -7.5f, t); c.drawText(b, 0f, 13.5f, t)
            }
        }
        // cut out (not clipped, which leaves jagged edges), then the edge where it meets the vinyl
        c.drawPath(Path().apply { fillType = Path.FillType.INVERSE_EVEN_ODD; addCircle(0f, 0f, L * .985f, Path.Direction.CW); addCircle(0f, 0f, RAD * .031f, Path.Direction.CW) },
            paint { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
        c.drawCircle(0f, 0f, L * .985f - .3f, paint { style = Paint.Style.STROKE; strokeWidth = .6f; color = 0x59000000 })
        return out
    }

    /** The arm lying at [deg], on a sheet as large as the whole player so it can turn about its bearing. */
    fun arm(ctx: Context, s: Float, deg: Float): Bitmap = arm(ctx, s, W, H, PX, PY, deg)

    /** The arm on a sheet of [w] x [h], turning about [x], [y]. */
    private fun arm(ctx: Context, s: Float, w: Float, h: Float, x: Float, y: Float, deg: Float): Bitmap {
        val (out, c) = sheet(s, w, h)
        val pic = sprite(ctx, R.drawable.vinyl_arm, ceil(188f * s).toInt())
        val m = Matrix().apply { setScale(188f / pic.width, 188f / pic.height); postTranslate(-94f, -94f); postRotate(deg - ARM_DRAWN); postTranslate(x, y) }
        val off = IntArray(2)
        val soft = pic.extractAlpha(paint { maskFilter = blur(1.7f * s) }, off)
        val sm = Matrix().apply { setTranslate(off[0].toFloat(), off[1].toFloat()); postConcat(m); postTranslate(1.8f, 2.6f) }
        c.drawBitmap(soft, sm, paint { color = 0x8C000000.toInt() })
        c.drawBitmap(pic, m, paint())
        return out
    }

    /** The whole player in one picture. */
    fun whole(ctx: Context, w: Float, h: Float, style: Style, hour: Float, q: Float, cover: Bitmap?, blank: Blank, playing: Boolean): Bitmap {
        val out = card(ctx, w, h, style, hour)
        val c = Canvas(out); c.scale(out.width / w, out.height / h)
        val (k, ox, oy) = place(w, h); c.translate(ox, oy); c.scale(k, k)
        val s = scale(ctx, w, h)
        c.drawBitmap(pressed(ctx, s, q, cover, blank), null, box(CX, CY, HALF), paint())
        c.save(); c.rotate(200f, CX, CY)
        c.drawBitmap(sprite(ctx, R.drawable.vinyl_shine, ceil(2 * RAD * s).toInt()), null, box(CX, CY, RAD), paint())
        c.restore()
        c.drawBitmap(arm(ctx, s, if (playing) playing(q) else parked), null, RectF(0f, 0f, W, H), paint())
        return out
    }

    /** A record with its cover on it. */
    fun pressed(ctx: Context, s: Float, q: Float, cover: Bitmap?, blank: Blank = Blank.NOTE): Bitmap = record(ctx, s, q).also {
        val c = Canvas(it); c.scale(it.width / (2 * HALF), it.height / (2 * HALF))
        c.drawBitmap(label(ctx, s, cover, blank), null, box(HALF, HALF, L), paint())
    }

    // ---- the small ones (see Small): wide, a record sliding out of its sleeve; tall, a corner of the player ----
    /** Where the record lies on the small sheet, and how large it is. */
    class Lying(val x: Float, val y: Float, val r: Float) { /** a unit of the big record */ val k = r / RAD }
    fun lying(s: Small.Shape) = if (s == Small.Shape.WIDE) Lying(110f, 40f, 33f) else Lying(10f, 112f, 62f)
    private const val SX = 62f; private const val SY = 30f

    /** Pixels for one dp. */
    private fun sharp(ctx: Context) = ctx.resources.displayMetrics.density * 1.5f

    fun smallCard(ctx: Context, w: Float, h: Float, s: Small.Shape, style: Style, hour: Float): Bitmap {
        val inside = { c: Canvas -> if (s == Small.Shape.TALL) {
            c.drawCircle(SX, SY + 1.2f, 11.2f, paint { color = 0x73000000; maskFilter = blur(1.6f) }); c.drawBitmap(sprite(ctx, R.drawable.vinyl_base, ceil(26f * sharp(ctx)).toInt()), null, box(SX, SY, 13f), paint())
        } }
        if (style != Style.NONE) return Small.draw(ctx, w, h, s, style == Style.DARK, hour) { c, _, _, _ -> inside(c) }
        val (out, c) = sheet(sharp(ctx), w, h); val f = Small.fit(s, w, h); c.translate(f.x, f.y); c.scale(f.k, f.k); inside(c)
        return out
    }

    /** The record; while nothing plays, the light lies still on it. */
    fun smallRecord(ctx: Context, w: Float, h: Float, s: Small.Shape, cover: Bitmap?, playing: Boolean): Bitmap = pressed(ctx, sharp(ctx) * Small.fit(s, w, h).k * lying(s).k, 0f, cover).also {
        val c = Canvas(it); c.scale(it.width / (2 * HALF), it.height / (2 * HALF))
        if (!playing) {
            c.save(); c.rotate(200f, HALF, HALF)
            c.drawBitmap(sprite(ctx, R.drawable.vinyl_shine, ceil(2 * RAD * it.width / (2 * HALF)).toInt()), null, box(HALF, HALF, RAD), paint()); c.restore()
        }
        // cut off at the card's round edge (the layout does that too, for the turning light)
        val f = Small.fit(s, w, h); val o = lying(s); val r = Small.round(f.card)
        val m = Matrix().apply { setTranslate(-f.x, -f.y); postScale(1 / f.k, 1 / f.k); postTranslate(-o.x, -o.y); postScale(1 / o.k, 1 / o.k); postTranslate(HALF, HALF) }
        c.drawPath(Path().apply { fillType = Path.FillType.INVERSE_EVEN_ODD; addRoundRect(f.card, r, r, Path.Direction.CW); transform(m) }, paint { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
    }

    /** What lies over the record, the size of the card: the sleeve, or the arm. */
    fun smallOver(ctx: Context, w: Float, h: Float, s: Small.Shape, cover: Bitmap?, blank: Blank, playing: Boolean): Bitmap {
        val f = Small.fit(s, w, h); val card = f.card; val px = sharp(ctx); val x = f.x - card.left; val y = f.y - card.top
        if (s == Small.Shape.TALL) return arm(ctx, px * f.k, card.width() / f.k, card.height() / f.k, SX + x / f.k, SY + y / f.k, if (playing) 96f else 81f)
        val (out, c) = sheet(px, card.width(), card.height()); c.translate(x, y); c.scale(f.k, f.k)
        val b = RectF(27f, 9f, 89f, 71f)
        c.drawRoundRect(RectF(b.left, b.top + 3f, b.right + 1f, b.bottom + 3f), 3f, 3f, paint { color = 0x73000000; maskFilter = blur(3.4f) })
        if (cover != null && blank == Blank.NOTE) c.drawRoundRect(b, 3f, 3f, paint { shader = BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(b.width() / cover.width, b.height() / cover.height); postTranslate(b.left, b.top) }) } })
        else {
            c.drawRoundRect(b, 3f, 3f, paint { color = Pal.LIGHT.bg })
            if (blank == Blank.NOTE) MusicArt.note(c, b.centerX(), b.centerY(), 26f, Pal.LIGHT.ink)
            else {
                val t = paint { textAlign = Paint.Align.CENTER; textSize = 9.5f; letterSpacing = .06f; typeface = TodoFonts.monoMedium(ctx); color = Pal.LIGHT.ink }
                val (one, two) = if (blank == Blank.ALLOW) "TAP TO" to "ALLOW_" else "PLAY" to "A SONG_"
                c.drawText(one, b.centerX(), 37f, t); c.drawText(two, b.centerX(), 50f, t)
            }
        }
        c.drawRoundRect(RectF(b.left + .3f, b.top + .3f, b.right - .3f, b.bottom - .3f), 2.8f, 2.8f, paint { style = Paint.Style.STROKE; strokeWidth = .6f; color = 0x33FFFFFF })
        return out
    }

    /** The arm's animations come in these sizes (degrees); the closest is close enough not to be seen. */
    val TURNS = intArrayOf(8, 13, 18, 23)
    fun turn(q: Float): Int = TURNS.minBy { abs(it - (playing(q) - parked)) }

    fun hourStep(): Float = floor(TodoArt.hourNow() * 6f) / 6f
}
