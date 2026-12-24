package com.stickerbook.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.stickerbook.app.film.Cell
import com.stickerbook.app.film.FilmArt
import com.stickerbook.app.film.FilmRules
import com.stickerbook.app.film.FilmStore
import com.stickerbook.app.film.Frame
import com.stickerbook.app.film.Shot
import com.stickerbook.app.music.MusicArt
import com.stickerbook.app.music.MusicView
import com.stickerbook.app.spend.rupees
import com.stickerbook.app.steps.PixelWalker
import com.stickerbook.app.steps.StepStatus
import com.stickerbook.app.steps.StepsArt
import com.stickerbook.app.tickets.Ticket
import com.stickerbook.app.tickets.TicketArt
import com.stickerbook.app.todo.Task
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.TodoFonts
import com.stickerbook.app.widget.Small.Shape
import com.stickerbook.app.work.Led
import com.stickerbook.app.work.WorkView
import com.stickerbook.app.work.hours
import kotlin.math.max
import kotlin.math.min

/** The small designs (see [Small]), measured on their sheet. TV and Vinyl move, so theirs are in TvArt and VinylArt. */
object SmallArt {
    private const val PAPER = 0xFFF7F3E8.toInt()
    private const val INK = 0xFF26251F.toInt()
    private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }
    private fun line(c: Int, w: Float) = fill(c).apply { style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private fun soft(c: Int, r: Float) = fill(c).apply { maskFilter = BlurMaskFilter(r, BlurMaskFilter.Blur.NORMAL) }
    private fun down(top: Float, bottom: Float, vararg c: Int) = fill(-1).apply { shader = LinearGradient(0f, top, 0f, bottom, c, null, Shader.TileMode.CLAMP) }

    /** [t] with its middle at [cx], [cy]; it gets smaller until it fits [room]. */
    private fun text(cv: Canvas, t: String, cx: Float, cy: Float, size: Float, room: Float, face: Typeface, color: Int, tight: Float = -.03f) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { typeface = face; textSize = size; this.color = color; letterSpacing = tight; textAlign = Paint.Align.CENTER }
        while (p.measureText(t) > room && p.textSize > 6f) p.textSize -= .5f
        cv.drawText(t, cx, cy + p.textSize * .36f, p) // numbers and capitals are .72 of the size high
    }

    // ---- moodboard ----
    /** The sticker, so large that it runs off the card. */
    fun sticker(c: Context, w: Float, h: Float, shape: Shape, b: Bitmap, dark: Boolean, hour: Float = TodoArt.hourNow()) = Small.draw(c, w, h, shape, dark, hour) { cv, _, a, px ->
        val wide = shape == Shape.WIDE
        // a very wide one is held back by its height, so it stays recognisable
        val z = if (wide) min(a.width() * .65f / b.width, a.height() * 2f / b.height).let { if (b.height * it < a.height() * .84f) min(a.width() * .86f / b.width, a.height() * .84f / b.height) else it }
        else min(a.width() * 1.5f / b.width, a.height() * 1.05f / b.height)
        val sw = b.width * z; val sh = b.height * z; val share = if (wide) .11f else .146f
        val top = if (sh > a.height() * (1 - share)) a.top + a.height() * share else a.centerY() - sh / 2
        val s = Crisp.shrink(b, (sw * px).toInt(), (sh * px).toInt())
        cv.rotate(if (wide) -5f else 6f, a.centerX(), a.centerY())
        val at = RectF(a.centerX() - sw / 2, top, a.centerX() + sw / 2, top + sh); val off = IntArray(2)
        val under = s.extractAlpha(soft(-1, 2.5f * px), off)
        cv.drawBitmap(under, null, RectF(at.left + off[0] / px, at.top + 2f + off[1] / px, at.left + (off[0] + under.width) / px, at.top + 2f + (off[1] + under.height) / px), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { color = 0x66000000 })
        cv.drawBitmap(s, null, at, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    }

    // ---- tasks ----
    /** How many are left, with a circle for each (red is a priority); a tick when all is done. */
    fun tasks(c: Context, w: Float, h: Float, shape: Shape, all: List<Task>, dark: Boolean, hour: Float = TodoArt.hourNow()) = Small.draw(c, w, h, shape, dark, hour) { cv, p, _, _ ->
        val left = all.filter { !it.done }; val wide = shape == Shape.WIDE
        if (left.isEmpty() && all.isNotEmpty()) {
            val m = if (wide) Matrix().apply { setTranslate(86f, 40f) } else Matrix().apply { setTranslate(40f, 89f) }
            cv.drawPath(Path().apply { moveTo(-25f, 1f); lineTo(-8f, 18f); lineTo(25f, -17f); transform(m) }, line(p.ink, 9f))
            return@draw
        }
        val n = left.size; val face = TodoFonts.semibold(c); val shown = min(n, if (wide) 6 else 4)
        // the urgent ones come last, as in the picture
        val urgent = min(left.count { it.priority }, shown)
        if (wide) {
            text(cv, "$n", if (n == 0) 86f else 51f, 40f, 80f, 74f, face, p.ink)
            val cols = if (shown > 4) 3 else 2; val d = if (shown > 4) 17f else 22f; val gap = if (shown > 4) 5.5f else 7f; val rows = (shown + cols - 1) / cols
            val x0 = 132f - (cols * d + (cols - 1) * gap) / 2; val y0 = 40f - (rows * d + (rows - 1) * gap) / 2
            for (i in 0 until shown) cv.drawCircle(x0 + d / 2 + i % cols * (d + gap), y0 + d / 2 + i / cols * (d + gap), d / 2 - 1.3f, line(if (i >= shown - urgent) p.red else p.ink, 2.6f))
        } else {
            text(cv, "$n", 40f, if (n == 0) 89f else 73f, 118f, 68f, face, p.ink)
            val d = if (shown > 3) 13f else 15f; val gap = if (shown > 3) 3.5f else 5f; val x0 = 40f - (shown * d + (shown - 1) * gap) / 2
            for (i in 0 until shown) cv.drawCircle(x0 + d / 2 + i * (d + gap), 152f, d / 2 - 1.1f, line(if (i >= shown - urgent) p.red else p.ink, 2.2f))
        }
    }

    // ---- steps ----
    /** The pixel man on his way to the flag: along the road, or up the stairs. */
    fun steps(c: Context, w: Float, h: Float, shape: Shape, steps: Int, goal: Int, status: StepStatus, dark: Boolean, hour: Float = TodoArt.hourNow()) = Small.draw(c, w, h, shape, dark, hour) { cv, p, a, _ ->
        val ok = status == StepStatus.OK; val f = if (ok && goal > 0) (steps.toFloat() / goal).coerceIn(0f, 1f) else 0f; val there = f >= 1f
        fun faint(x: Float) = Paint().apply { color = p.ink; alpha = (255 * x).toInt() }
        val flag = if (there) faint(1f) else faint(.45f)
        val hint = StepsArt.hint(status)
        if (shape == Shape.WIDE) {
            val u = 3.7f; val x = 9f + 97f * f
            for (i in 0 until 19) cv.drawRect(10f + i * 8.2f, 60f, 15f + i * 8.2f, 64f, faint(if (there || ok && 10f + i * 8.2f <= x + PixelWalker.width(u) * .6f) 1f else .28f))
            PixelWalker.draw(cv, x, 60f - 3.3f - PixelWalker.height(u), u, steps, p.ink)
            if (ok) { cv.drawRect(152f, 27f, 154.6f, 57f, flag); cv.drawRect(137f, 27f, 152f, 38f, flag) }
            else text(cv, hint, 102f, 36f, 10f, 112f, TodoFonts.monoMedium(c), p.mut, .08f)
        } else {
            val on = if (there) 3 else min(2, (f * 4).toInt()); val u = 2.6f
            for (i in 0..3) cv.drawRect(6f + i * 17f, 142f - i * 29f, 23f + i * 17f, max(178f, a.bottom), faint(if (ok && i <= on) 1f else .22f))
            PixelWalker.draw(cv, if (there) 54.5f else 5.5f + on * 17f, 142f - on * 29f - PixelWalker.height(u), u, steps, p.ink)
            if (ok) { cv.drawRect(73.6f, 28f - (if (there) 16f else 0f), 76f, 55f, flag); cv.drawRect(60f, 28f - (if (there) 16f else 0f), 73.6f, 37f - (if (there) 16f else 0f), flag) }
            else hint.split(' ').let { l -> val two = listOf(l.dropLast(1).joinToString(" "), l.last()); two.forEachIndexed { i, s -> text(cv, s, 40f, 26f + i * 13f, 9.5f, 68f, TodoFonts.monoMedium(c), p.mut, .06f) } }
        }
    }

    // ---- spend ----
    /** Today's spending on a price tag, or on a receipt coming out of the card. */
    fun spend(c: Context, w: Float, h: Float, shape: Shape, today: Int, dark: Boolean, hour: Float = TodoArt.hourNow()) = Small.draw(c, w, h, shape, dark, hour) { cv, _, a, _ ->
        val face = TodoFonts.semibold(c)
        if (shape == Shape.WIDE) {
            cv.save(); cv.translate(14f, 13f); cv.rotate(-3f, 73f, 27f)
            val tag = Path().apply {
                moveTo(20f, 0f); lineTo(140f, 0f); quadTo(146f, 0f, 146f, 6f); lineTo(146f, 48f); quadTo(146f, 54f, 140f, 54f); lineTo(20f, 54f); lineTo(2f, 34f); quadTo(-1f, 27f, 2f, 20f); close()
                op(Path().apply { addCircle(16f, 27f, 6f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
            }
            cv.save(); cv.translate(0f, 3f); cv.drawPath(tag, soft(0x59000000, 4f)); cv.restore()
            cv.drawPath(tag, fill(PAPER)); cv.drawCircle(16f, 27f, 8f, line(0xFFC9A77A.toInt(), 2.4f))
            text(cv, rupees(today), 85f, 27f, 34f, 108f, face, INK)
            cv.restore()
            cv.drawPath(Path().apply { moveTo(29.5f, 42f); cubicTo(10f, 38f, a.left + 4f, 22f, a.left - 8f, 6f) }, line(0xFFB9925F.toInt(), 1.8f))
        } else {
            cv.drawRoundRect(RectF(9f, 26f, 71f, 35f), 4.5f, 4.5f, fill(if (dark) 0xFF4A4841.toInt() else -1)); cv.drawRoundRect(RectF(9f, 25f, 71f, 34f), 4.5f, 4.5f, fill(0xFF12110F.toInt()))
            cv.save(); cv.translate(14f, 30f)
            val slip = Path().apply { moveTo(0f, 0f); lineTo(52f, 0f); lineTo(52f, 120f); for (i in 0 until 8) { lineTo(52f - (i + .5f) * 6.5f, 126f); lineTo(52f - (i + 1) * 6.5f, 120f) }; close() }
            cv.save(); cv.clipRect(-20f, 1f, 80f, 150f); cv.translate(0f, 4f); cv.drawPath(slip, soft(0x59000000, 4f)); cv.restore()
            cv.drawPath(slip, fill(PAPER)); cv.drawRect(0f, 0f, 52f, 9f, down(0f, 9f, 0x59000000, 0))
            val grey = fill(INK).apply { alpha = 90 }
            for ((y, l) in listOf(22f to 20f, 31f to 24f, 40f to 16f)) { cv.drawRect(8f, y, 8f + l, y + 2.2f, grey); cv.drawRect(36f, y, 44f, y + 2.2f, grey) }
            cv.drawLine(8f, 51f, 44f, 51f, line(INK, 1f).apply { alpha = 128; strokeCap = Paint.Cap.BUTT; pathEffect = DashPathEffect(floatArrayOf(2f, 2f), 0f) })
            text(cv, rupees(today), 26f, 68.5f, 19f, 46f, face, INK)
            TicketArt.bars(cv, RectF(8f, 90f, 44f, 106f), false, 23)
            cv.restore()
        }
    }

    // ---- work ----
    /** The meter's glass with the hours and minutes, or a switch that lights up. [signs]: false when Android's own clock lies over the glass. */
    fun work(c: Context, w: Float, h: Float, shape: Shape, v: WorkView, dark: Boolean, signs: Boolean = true, hour: Float = TodoArt.hourNow()) = Small.draw(c, w, h, shape, dark, hour) { cv, _, _, _ ->
        if (shape == Shape.WIDE) {
            val g = GLASS; val t = hours(v.main); val high = min(40f, 128f / Led.width(t, 1f))
            Led.glass(cv, g, 15f, dark, v.on) { if (signs) Led.signs(cv, g.centerX() + Led.width(t, high) / 2, g.centerY() - high / 2, high, t, v.on) }
            return@draw
        }
        cv.drawRoundRect(RectF(12f, 13f, 68f, 167f), 16f, 16f, fill(if (dark) 0xFF4A4841.toInt() else -1)); cv.drawRoundRect(RectF(13f, 13f, 67f, 165f), 15f, 15f, fill(0xFF0F0E0D.toInt()))
        fun half(top: Float, bottom: Float, up: Boolean) = Path().apply { val o = 12f; val i = 4f; addRoundRect(RectF(17f, top, 63f, bottom), if (up) floatArrayOf(o, o, o, o, i, i, i, i) else floatArrayOf(i, i, i, i, o, o, o, o), Path.Direction.CW) }
        val top = half(17f, 90f, true); val low = half(91f, 161f, false)
        /** pressed in: the edge above throws its shadow on it */
        fun pressed(k: Path, y: Float) { cv.save(); cv.clipPath(k); cv.drawRect(10f, y - 6f, 70f, y + 6f, soft(0xB3000000.toInt(), 6f)); cv.restore() }
        fun raised(k: Path, y: Float) { cv.save(); cv.clipPath(k); cv.drawRect(17f, y, 63f, y + 1.4f, fill(0x33FFFFFF)); cv.restore() }
        if (v.on) cv.drawPath(top, soft(0x73FF2A12, 9f))
        cv.drawPath(top, if (v.on) down(17f, 90f, 0xFF4A0E07.toInt(), 0xFF8E1D0E.toInt(), 0xFFB5260F.toInt()) else down(17f, 90f, 0xFF4A211B.toInt(), 0xFF381712.toInt(), 0xFF2A110D.toInt()))
        cv.drawPath(low, if (v.on) down(91f, 161f, 0xFF4A4843.toInt(), 0xFF33312D.toInt(), 0xFF24221F.toInt()) else down(91f, 161f, 0xFF1E1D1A.toInt(), 0xFF2A2825.toInt(), 0xFF302E2A.toInt()))
        if (v.on) { pressed(top, 17f); raised(low, 91f) } else { raised(top, 17f); pressed(low, 91f) }
        val bar = RectF(38f, 40f, 42f, 68f)
        if (v.on) cv.drawRoundRect(bar, 2f, 2f, soft(0xFFFF3A20.toInt(), 5f))
        cv.drawRoundRect(bar, 2f, 2f, fill(if (v.on) 0xFFFFD2C8.toInt() else 0xFF8A544A.toInt()))
        cv.drawCircle(40f, 127f, 9.5f, line(if (v.on) 0xFF8B887E.toInt() else 0xFF6F6C63.toInt(), 3f))
    }
    /** the glass on the wide sheet */
    val GLASS = RectF(9f, 9f, 163f, 71f)

    // ---- tickets ----
    /** The film seen last. */
    fun ticket(c: Context, w: Float, h: Float, shape: Shape, t: Ticket?, dark: Boolean, hour: Float = TodoArt.hourNow(), poster: (Ticket, Int) -> Bitmap? = { x, px -> TicketArt.poster(c, x.id, px) }) = Small.draw(c, w, h, shape, dark, hour) { cv, p, _, px ->
        val wide = shape == Shape.WIDE; val tw = if (wide) 148f else 54f; val th = if (wide) 56f else 154f; val cut = if (wide) 110f else 118f
        cv.translate(if (wide) 12f else 13f, 12f); cv.rotate(if (wide) -2.5f else 2f, tw / 2, th / 2)
        val s = TicketArt.shape(tw, th, cut, !wide, 5f)
        if (t == null) {
            cv.drawPath(s, line(p.mut, 1.2f).apply { alpha = 130; pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f) })
            val f = TodoFonts.semibold(c)
            if (wide) text(cv, "No films yet", cut / 2, th / 2, 14f, cut - 14f, f, p.ink) else { text(cv, "No films", tw / 2, cut / 2 - 7f, 12f, tw - 8f, f, p.ink); text(cv, "yet", tw / 2, cut / 2 + 7f, 12f, tw - 8f, f, p.ink) }
            return@draw
        }
        TicketArt.paper(cv, s) {
            val room = if (wide) cut else tw
            TicketArt.picture(cv, if (wide) RectF(0f, 0f, cut, th) else RectF(0f, 0f, tw, cut), poster(t, (room * px).toInt()))
            val q = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1; typeface = TicketArt.title(c); letterSpacing = .02f }
            val l = TicketArt.lines(t.title.uppercase(), q, room - (if (wide) 15f else 8f), if (wide) floatArrayOf(15.5f, 13f, 10.5f, 8f) else floatArrayOf(15f, 13.5f, 11.5f, 9f))
            val base = if (wide) 39f else 97f
            if (!wide) q.textAlign = Paint.Align.CENTER
            l.forEachIndexed { i, x -> cv.drawText(x, if (wide) 8f else tw / 2, base - (l.size - 1 - i) * q.textSize * 1.08f, q) }
            TicketArt.stars(cv, if (wide) 8f else 6.8f, if (wide) 47.5f else 107f, t.stars, 3.6f)
            cv.drawPath(Path().apply { if (wide) { moveTo(cut, 7f); lineTo(cut, th - 7f) } else { moveTo(7f, cut); lineTo(tw - 7f, cut) } }, TicketArt.tear)
            TicketArt.bars(cv, if (wide) RectF(121f, 7f, 137f, 49f) else RectF(7f, 128f, 47f, 145f), wide, t.no)
        }
    }

    // ---- film roll ----
    /** frames on the longest strip */
    private const val LONG = 9
    /** The can with the photos taken last; with none yet, the empty frame that waits for the first. */
    fun film(c: Context, w: Float, h: Float, shape: Shape, r: FilmRules, dark: Boolean, hour: Float = TodoArt.hourNow(), picture: (Shot, Int) -> Bitmap? = { s, px -> FilmStore.picture(c, s, px) }) = Small.draw(c, w, h, shape, dark, hour) { cv, _, a, px ->
        val shots = r.reel.shots.filter { it.day <= r.today }.takeLast(LONG + 1).reversed(); val hang = shape == Shape.TALL; val z = 1.3f
        val x = if (hang) 39.5f else 37f; val y = if (hang) 30f else 40f
        cv.translate(x, y); cv.scale(z, z)
        val end = ((if (hang) a.bottom - y else a.right - x) / z) + 3f; val at = FilmArt.LIP + 3f + LONG * FilmArt.CELL
        FilmArt.roll(cv, c, hang, at, end, r.today) { i ->
            val place = LONG - i // the newest beside the can
            if (shots.isEmpty()) if (place == 0) Cell(r.today.dayOfMonth, Frame.EMPTY, null) else null
            else shots.getOrNull(place)?.let { Cell(it.day.dayOfMonth, Frame.TAKEN, picture(it, (36 * z * px).toInt())) }
        }
    }

    // ---- music ----
    /** The key's place on the sheet, over the cover. */
    private fun key(shape: Shape) = if (shape == Shape.WIDE) RectF(14f, 18f, 58f, 62f) else RectF(16f, 114f, 64f, 162f)
    fun musicKey(w: Float, h: Float, shape: Shape): RectF = Small.fit(shape, w, h).out(key(shape))

    /** The cover fills the card, with the key on it. */
    fun music(c: Context, w: Float, h: Float, shape: Shape, v: MusicView, dark: Boolean, hour: Float = TodoArt.hourNow()) = Small.draw(c, w, h, shape, dark, hour) { cv, p, a, _ ->
        val song = v.kind == MusicView.Kind.SONG; val b = v.cover.takeIf { song }; val wide = shape == Shape.WIDE
        if (b != null) {
            val z = max(a.width() / b.width, a.height() / b.height); val x = a.centerX() - b.width * z / 2; val y = a.top - (b.height * z - a.height()) * .4f
            cv.drawRect(a, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(z, z); postTranslate(x, y) }) } })
        } else if (song) MusicArt.note(cv, if (wide) 112f else 40f, if (wide) 40f else 62f, 40f, p.ink)
        else {
            MusicArt.note(cv, if (wide) 38f else 40f, if (wide) 40f else 70f, 34f, p.ink)
            val m = TodoFonts.monoMedium(c); val words = v.label.split(' '); val two = listOf(words.dropLast(1).joinToString(" "), words.last())
            two.forEachIndexed { i, s -> text(cv, s, if (wide) 110f else 40f, (if (wide) 33f else 118f) + i * 14f, 10f, if (wide) 90f else 68f, m, p.mut, .08f) }
        }
        if (!song) return@draw
        val k = key(shape); val r = k.width() / 2; val u = r / 22f
        cv.drawCircle(k.centerX(), k.centerY() + 1.5f, r, soft(0x59000000, 3f)); cv.drawCircle(k.centerX(), k.centerY(), r, fill(if (b == null) p.ink else 0xFFFBFAF5.toInt()))
        cv.save(); cv.translate(k.centerX(), k.centerY()); cv.scale(u, u); val i = fill(if (b == null) p.bg else INK)
        if (v.playing) { cv.drawRoundRect(RectF(-5.6f, -7f, -1.7f, 7f), 1f, 1f, i); cv.drawRoundRect(RectF(1.7f, -7f, 5.6f, 7f), 1f, 1f, i) }
        else cv.drawPath(Path().apply { moveTo(-4.6f, -7.2f); lineTo(7.2f, 0f); lineTo(-4.6f, 7.2f); close() }, i.apply { style = Paint.Style.FILL_AND_STROKE; strokeWidth = 1.4f; strokeJoin = Paint.Join.ROUND })
        cv.restore()
    }
}
