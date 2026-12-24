package com.stickerbook.app.tv

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.stickerbook.app.R
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.TodoFonts
import com.stickerbook.app.todo.at
import com.stickerbook.app.widget.Crisp
import com.stickerbook.app.widget.Small
import com.stickerbook.app.work.Led
import com.stickerbook.app.work.WorkArt
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** The little wooden television, set into the Dial card. Sizes are in dp. */
object TvArt {
    class Geo(val card: RectF, val tube: RectF, /** the side with the knob; not on the narrow one */ val side: RectF?, /** the small design, which has no words */ val small: Small.Fit? = null, val upright: Boolean = false) {
        val px = max(tube.height() / if (small != null) 25f else 34f, (tube.width() + 4f) / Room.W)
        val cols = min(Room.W, ceil((tube.width() + 4f) / px).toInt())
        val top = tube.bottom - 34f * px - 1f
    }

    fun geo(w: Float, h: Float): Geo {
        Small.of(w, h, strip = true)?.let { s ->
            val f = Small.fit(s, w, h); val up = s == Small.Shape.TALL
            return Geo(f.card, f.out(if (up) RectF(14f, 58f, 66f, 114f) else RectF(15f, 14f, 121f, 66f)), f.out(if (up) RectF(11f, 122f, 69f, 161f) else RectF(129f, 11f, 161f, 69f)), f, up)
        }
        val c = RectF(4f, 2f, w - 4f, h - 6f)
        val wide = c.width() >= 230f
        return Geo(c, RectF(c.left + 18f, c.top + 17f, c.right - if (wide) 82f else 18f, c.bottom - 17f), if (wide) RectF(c.right - 70f, c.top + 15f, c.right - 16f, c.bottom - 15f) else null)
    }

    @Volatile private var pixel: Typeface? = null
    private fun pixelFont(c: Context) = pixel ?: (runCatching { ResourcesCompat.getFont(c, R.font.silkscreen) }.getOrNull() ?: Typeface.MONOSPACE).also { pixel = it }
    private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }
    private fun line(c: Int, w: Float) = fill(c).apply { style = Paint.Style.STROKE; strokeWidth = w }
    private fun soft(c: Int, r: Float) = fill(c).apply { maskFilter = BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL) }
    private fun RectF.by(d: Float) = RectF(left - d, top - d, right + d, bottom + d)

    /** The glass bulges a little on every side. */
    private fun bulge(r: RectF): Path {
        val x = r.left; val y = r.top; val w = r.width(); val h = r.height(); val b = 5f; val q = min(17f, h / 4)
        return Path().apply {
            moveTo(x + q, y + 2); quadTo(x + w / 2, y - b + 2, x + w - q, y + 2); quadTo(x + w - 1, y + 3, x + w - 1, y + q); quadTo(x + w + b - 2, y + h / 2, x + w - 1, y + h - q)
            quadTo(x + w - 1, y + h - 3, x + w - q, y + h - 2); quadTo(x + w / 2, y + h + b - 2, x + q, y + h - 2); quadTo(x + 1, y + h - 3, x + 1, y + h - q); quadTo(x - b + 2, y + h / 2, x + 1, y + q); quadTo(x + 1, y + 3, x + q, y + 2); close()
        }
    }

    private fun bitmap(c: Context, w: Float, h: Float): Pair<Bitmap, Canvas> {
        val s = Crisp.scale(c, w, h).coerceAtMost(c.resources.displayMetrics.density * 1.6f)
        val b = Bitmap.createBitmap((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        return b to Canvas(b).apply { scale(b.width / w, b.height / h) }
    }

    /** The whole widget, as he is in the first frame. */
    fun whole(c: Context, w: Float, h: Float, o: Show, dark: Boolean, hour: Float = TodoArt.hourNow()): Bitmap {
        val (b, cv) = bitmap(c, w, h); val g = geo(w, h)
        WorkArt.card(cv, g.card, Pal.of(dark).at(hour))
        if (g.small != null) smallCase(cv, g, g.small, o, dark) else case(c, cv, g, o, dark)
        screen(c, cv, g, o, 0)
        return b
    }

    /** Only what is different in the other frame, on nothing, the size of the whole widget: laid over it, it always fits exactly. */
    fun other(c: Context, w: Float, h: Float, o: Show): Bitmap {
        val (b, cv) = bitmap(c, w, h); val g = geo(w, h)
        val x0 = from(o, g); val m = Room.grid(o, 0); val n = Room.grid(o, 1)
        var l = 99; var t = 99; var r = -1; var e = -1
        for (y in 0 until Room.H) for (x in 0 until g.cols) if (m[y][x + x0] != n[y][x + x0]) { l = min(l, x); r = max(r, x); t = min(t, y); e = max(e, y) }
        if (r < 0) return b
        cv.clipRect(g.tube.left - 2 + l * g.px, g.top + t * g.px, g.tube.left - 2 + (r + 1) * g.px, g.top + (e + 1) * g.px)
        screen(c, cv, g, o, 1)
        return b
    }

    /** The first column seen: the picture follows him. */
    private fun from(o: Show, g: Geo): Int = ((if (o.pose == Pose.SLEEP) 14 else if (o.pose == Pose.LIE) 49 else if (o.channel == Channel.TASKS) 68 else o.x + 4) - g.cols / 2f).roundToInt().coerceIn(0, Room.W - g.cols)

    private fun screen(c: Context, cv: Canvas, g: Geo, o: Show, frame: Int) {
        val t = g.tube; val wide = g.side != null; val px = g.px
        cv.save(); cv.clipPath(bulge(t)); cv.drawRect(t.by(3f), fill(0xFF100E0C.toInt()))
        val x0 = from(o, g); val room = Room.grid(o, frame); val p = Paint()
        for (y in 0 until Room.H) {
            var x = 0
            while (x < g.cols) { val k = Room.colour(room[y][x + x0], x + x0, y, o); var n = 1; while (x + n < g.cols && Room.colour(room[y][x + n + x0], x + n + x0, y, o) == k) n++; p.color = k; cv.drawRect(t.left - 2 + x * px, g.top + y * px, t.left - 2 + (x + n) * px + .06f, g.top + (y + 1) * px + .06f, p); x += n }
        }
        cv.drawRect(t.left - 3, g.top + Room.H * px, t.right + 3, t.bottom + 4, Paint().apply { color = Room.colour("floor", 30, 31, o) })
        var y = t.top - 3; p.color = 0x33000000; while (y < t.bottom + 4) { cv.drawRect(t.left - 3, y, t.right + 3, y + .85f, p); y += 2.17f }
        fun words(s: String, x: Float, by: Float, size: Float, face: Typeface, ink: Int, edge: Int, room: Float, middle: Boolean) {
            val q = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = size; if (middle) textAlign = Paint.Align.CENTER }
            while (q.measureText(s) > room && q.textSize > 5f) q.textSize -= .25f
            q.style = Paint.Style.STROKE; q.strokeWidth = 3.2f; q.strokeJoin = Paint.Join.ROUND; q.color = edge; cv.drawText(s, x, by, q)
            q.style = Paint.Style.FILL; q.color = ink; cv.drawText(s, x, by, q)
        }
        if (g.small == null) { if (t.width() >= 90f) words(if (wide) o.osd else o.osd2, t.left + 13f, t.top + 21f, if (wide) 12f else 9.5f, pixelFont(c), 0xFF8CFF98.toInt(), 0xCC06140A.toInt(), t.width() - 26f, false)
        words(if (wide) o.say else o.short, t.centerX(), t.bottom - if (wide) 7.5f else 9f, if (wide) 13.5f else 11.5f, TodoFonts.semibold(c), -1, 0xBF000000.toInt(), t.width() - 14f, true) }
        val b = t.by(3f)
        cv.save(); cv.translate(b.centerX(), b.centerY()); cv.scale(b.width() / 2, b.height() / 2)
        cv.drawRect(-1f, -1f, 1f, 1f, Paint().apply { shader = RadialGradient(0f, 0f, 1.44f, intArrayOf(0, 0, 0x9E000000.toInt()), floatArrayOf(0f, .62f, 1f), Shader.TileMode.CLAMP) }); cv.restore()
        cv.drawRect(b, Paint().apply { shader = RadialGradient(b.left + b.width() * .3f, b.top + b.height() * .12f, max(b.width(), b.height()) * .5f, 0x42FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP) })
        cv.restore()
    }

    private fun wood(cv: Canvas, box: RectF, r: Float, dark: Boolean) {
        cv.drawRoundRect(RectF(box.left - 1, box.top - 1, box.right + 1, box.bottom + 2), r + 1, r + 1, fill(if (dark) 0xFF151412.toInt() else 0xFFB4AFA2.toInt()))
        cv.drawRoundRect(box, r, r, fill(-1).apply { shader = LinearGradient(0f, box.top, 0f, box.bottom, intArrayOf(0xFF8A5836.toInt(), 0xFF744628.toInt(), 0xFF57331C.toInt()), null, Shader.TileMode.CLAMP) })
        // the grain of the wood, the same every time
        cv.save(); cv.clipPath(Path().apply { addRoundRect(box, r, r, Path.Direction.CW) })
        val rnd = Random(11); var y = box.top
        while (y < box.bottom) {
            val a = 14 + rnd.nextInt(44); val bend = rnd.nextFloat() * 3 - 1.5f; val x = box.left + rnd.nextFloat() * box.width() * .4f - 30f
            cv.drawPath(Path().apply { moveTo(x, y); cubicTo(x + box.width() * .3f, y + bend, x + box.width() * .6f, y - bend, x + box.width() * (.5f + rnd.nextFloat() * .7f), y + bend / 2) }, line((a shl 24) or 0x1F0C04, .5f + rnd.nextFloat() * 1.1f)); y += .7f + rnd.nextFloat() * 1.8f
        }
        cv.restore()
        cv.drawRoundRect(box.by(-.7f), r - .7f, r - .7f, line(0x29FFFFFF, 1f))
    }

    /** The small set: the tube, the knob and a few slits; the upright one stands on the card with an aerial. */
    private fun smallCase(cv: Canvas, g: Geo, f: Small.Fit, o: Show, dark: Boolean) {
        cv.save(); cv.translate(f.x, f.y); cv.scale(f.k, f.k)
        val up = g.upright; val each = 240f / (Channel.entries.size - 1)
        if (up) {
            val rod = line(0xFFBDBAB2.toInt(), 2f); val edge = line(0x59000000, 3f)
            for (p in listOf(edge, rod)) { cv.drawLine(40f, 52f, 16f, 12f, p); cv.drawLine(40f, 52f, 62f, 9f, p) }
            for ((x, y) in listOf(16f to 12f, 62f to 9f)) { cv.drawCircle(x, y, 3.4f, fill(0x59000000)); cv.drawCircle(x, y, 3f, fill(0xFFD9D7D0.toInt())) }
            cv.drawOval(RectF(27f, 44f, 53f, 58f), fill(0xFF23211E.toInt()))
            cv.drawRoundRect(RectF(7f, 55f, 73f, 171f), 15f, 15f, soft(0x66000000, 4f))
        }
        wood(cv, if (up) RectF(6f, 50f, 74f, 167f) else RectF(4f, 4f, 168f, 76f), if (up) 15f else 20f, dark)
        cv.drawRoundRect(if (up) RectF(10f, 54f, 70f, 118f) else RectF(11f, 10f, 125f, 70f), 12f, 12f, fill(0xFF100F0D.toInt())); cv.drawRoundRect(if (up) RectF(10.5f, 54.5f, 69.5f, 117.5f) else RectF(11.5f, 10.5f, 124.5f, 69.5f), 11.5f, 11.5f, line(0x21FFFFFF, .8f))
        val s = if (up) RectF(11f, 122f, 69f, 161f) else RectF(129f, 11f, 161f, 69f)
        cv.drawRoundRect(s, 8f, 8f, fill(-1).apply { shader = LinearGradient(0f, s.top, 0f, s.bottom, 0xFF3A3732.toInt(), 0xFF24221E.toInt(), Shader.TileMode.CLAMP) }); cv.drawRoundRect(s.by(-.4f), 7.6f, 7.6f, line(0x1FFFFFFF, .8f))
        val x = if (up) 28.5f else 145f; val y = if (up) 141.5f else 28f; val r = 11.3f
        cv.drawCircle(x, y + 1.8f, r, soft(0x80000000.toInt(), 1.8f))
        cv.drawCircle(x, y, r, fill(-1).apply { shader = RadialGradient(x - 3.4f, y - 4.8f, 19f, intArrayOf(0xFFFDFCF8.toInt(), 0xFFBDB9AE.toInt(), 0xFF6B685F.toInt()), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP) })
        cv.save(); cv.rotate(-120f + o.channel.ordinal * each, x, y); cv.drawRoundRect(RectF(x - 1f, y - 9.6f, x + 1f, y - 3.6f), 1f, 1f, fill(0xFF26251F.toInt())); cv.restore()
        val slit = fill(0xFF0C0B0A.toInt())
        if (up) for (i in 0..3) cv.drawRoundRect(RectF(47f, 133f + i * 5f, 63f, 135f + i * 5f), 1f, 1f, slit)
        else { for (i in 0..2) cv.drawRoundRect(RectF(136f, 46f + i * 4f, 154f, 47.8f + i * 4f), .9f, .9f, slit); cv.drawCircle(145f, 62.5f, 3.8f, soft(0x99E8442A.toInt(), 2.4f)); cv.drawCircle(145f, 62.5f, 2f, fill(0xFFFF5A3C.toInt())) }
        cv.restore()
    }

    private fun case(c: Context, cv: Canvas, g: Geo, o: Show, dark: Boolean) {
        val k = g.card; val box = RectF(k.left + 8, k.top + 8, k.right - 8, k.bottom - 8); val r = min(20f, box.height() / 3)
        wood(cv, box, r, dark)
        val t = g.tube; cv.drawRoundRect(t.by(5f), min(18f, r), min(18f, r), fill(0xFF1A1815.toInt())); cv.drawRoundRect(t.by(4.4f), min(17.5f, r), min(17.5f, r), line(0x21FFFFFF, 1f))
        val s = g.side ?: return
        cv.drawRoundRect(s, 12f, 12f, fill(-1).apply { shader = LinearGradient(0f, s.top, 0f, s.bottom, 0xFF3A3732.toInt(), 0xFF24221E.toInt(), Shader.TileMode.CLAMP) }); cv.drawRoundRect(s.by(-.5f), 11.5f, 11.5f, line(0x1FFFFFFF, 1f))
        val x = s.centerX(); val ky = s.top + 30f; val each = 240f / (Channel.entries.size - 1)
        for (i in Channel.entries.indices) { val a = Math.toRadians(-210.0 + i * each); cv.drawCircle(x + 21.5f * cos(a).toFloat(), ky + 21.5f * sin(a).toFloat(), if (i == o.channel.ordinal) 1.4f else 1.05f, fill(if (i == o.channel.ordinal) 0xFFFF5A3C.toInt() else 0xFF8B877B.toInt())) }
        cv.drawCircle(x, ky + 2.4f, 16.3f, soft(0x80000000.toInt(), 2.4f))
        cv.drawCircle(x, ky, 16.5f, fill(-1).apply { shader = RadialGradient(x - 5f, ky - 7f, 28f, intArrayOf(0xFFFDFCF8.toInt(), 0xFFBDB9AE.toInt(), 0xFF6B685F.toInt()), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP) }); cv.drawCircle(x, ky, 12f, line(0x24000000, 1f))
        cv.save(); cv.rotate(-120f + o.channel.ordinal * each, x, ky); cv.drawRoundRect(RectF(x - 1.3f, ky - 15f, x + 1.3f, ky - 4f), 1.3f, 1.3f, fill(0xFF26251F.toInt())); cv.restore()
        val low = s.bottom - 12f // the red lamp
        if (low > ky + 44f) cv.drawText("CHANNEL", x, ky + 36f, Led.print(c, 7f, 0xFFB0ADA2.toInt(), .06f).apply { textAlign = Paint.Align.CENTER })
        val n = floor((low - 11f - (ky + 47f)) / 5.6f).toInt() + 1
        for (i in 0 until n.coerceIn(0, 24)) { val sy = ky + 47f + i * 5.6f; cv.drawRoundRect(RectF(s.left + 11, sy, s.right - 11, sy + 2.4f), 1.2f, 1.2f, fill(0xFF0E0D0B.toInt())); cv.drawRect(s.left + 11, sy + 2.3f, s.right - 11, sy + 2.8f, fill(0x1FFFFFFF)) }
        if (low > ky + 26f) { cv.drawCircle(x, low, 5f, soft(0x99E8442A.toInt(), 3f)); cv.drawCircle(x, low, 2.7f, fill(0xFFFF5A3C.toInt())); cv.drawCircle(x - .8f, low - .9f, .8f, fill(0xCCFFFFFF.toInt())) }
    }
}
