package com.stickerbook.app.todo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.stickerbook.app.R
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** The faces used by the widget and the Tasks app: Plus Jakarta Sans, and Caveat for handwriting. */
object TodoFonts {
    private var cache: Array<Typeface>? = null
    private fun load(c: Context): Array<Typeface> = cache ?: arrayOf(
        ResourcesCompat.getFont(c, R.font.jakarta_regular) ?: Typeface.DEFAULT,
        ResourcesCompat.getFont(c, R.font.jakarta_medium) ?: Typeface.DEFAULT,
        ResourcesCompat.getFont(c, R.font.jakarta_semibold) ?: Typeface.DEFAULT_BOLD,
        ResourcesCompat.getFont(c, R.font.caveat_bold) ?: Typeface.DEFAULT_BOLD,
    ).also { cache = it }

    fun regular(c: Context) = load(c)[0]
    fun medium(c: Context) = load(c)[1]
    fun semibold(c: Context) = load(c)[2]
    fun hand(c: Context) = load(c)[3]
}

/** Light or dark for the widget and the Tasks app: the moodboard's own setting ("auto" follows the phone). */
fun isDark(c: Context): Boolean = when (TodoStore.theme(c)) {
    "light" -> false
    "dark" -> true
    else -> (c.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES
}

/**
 * Draws the whole to-do card as one picture: a widget can't use its own fonts, soft colour art or glass
 * any other way. Everything is measured in dp, and [geo] says where the rows and buttons are, so the
 * widget can lay its invisible tap areas exactly over them.
 */
object TodoArt {
    class Geo(
        val w: Float, val h: Float,
        val card: RectF, val headerH: Float, val glassTop: Float, val titleCy: Float,
        val rowsTop: Float, val rowH: Float, val maxRows: Int,
        val switch: RectF?, val button: RectF?, val plus: Boolean,
    )

    /** One line in the list: a task, or the "+N more" note when the widget is too small to show them all. */
    class Line(val task: Task?, val more: Int = 0)

    fun geo(w: Float, h: Float): Geo {
        val card = RectF(4f, 2f, w - 4f, h - 6f)
        val headerH = if (h >= 150f) 58f else 44f
        val glassTop = card.top + headerH
        val titleCy = glassTop + 28f
        val rowsTop = glassTop + 48f
        val big = h >= 200f && w >= 150f
        val bw = min(138f, card.width() - 28f)
        val button = if (big) RectF(card.right - 14f - bw, card.bottom - 12f - 34f, card.right - 14f, card.bottom - 12f) else null
        val bottom = button?.let { it.top - 4f } ?: (card.bottom - 8f)
        val rowH = if (w < 190f) 29f else 32f
        val rows = ((bottom - rowsTop) / rowH).toInt().coerceAtLeast(0)
        val hcy = card.top + headerH / 2f - 1f
        val switch = if (w >= 160f) RectF(card.right - 10f - 68f, hcy - 12f, card.right - 10f, hcy + 12f) else null
        return Geo(w, h, card, headerH, glassTop, titleCy, rowsTop, rowH, rows, switch, button, !big && w >= 150f)
    }

    fun lines(tasks: List<Task>, maxRows: Int): List<Line> = when {
        maxRows <= 0 -> emptyList()
        tasks.size <= maxRows -> tasks.map { Line(it) }
        maxRows == 1 -> listOf(Line(tasks.first()))
        else -> tasks.take(maxRows - 1).map { Line(it) } + Line(null, tasks.size - (maxRows - 1))
    }

    // ---- soft colour art that follows the time of day -------------------------------------------------------

    private val KEYS: Array<Pair<Float, IntArray>> = arrayOf(
        0f to intArrayOf(0xFF1B2152.toInt(), 0xFF4A2F8C.toInt(), 0xFF155A8A.toInt(), 0xFF9A5FD0.toInt(), 0xFFC7B5FF.toInt()),     // night
        5.5f to intArrayOf(0xFFFF9B85.toInt(), 0xFFF0709A.toInt(), 0xFF8C9CF2.toInt(), 0xFFFFC98F.toInt(), 0xFFFFF1E6.toInt()),   // dawn
        9f to intArrayOf(0xFFFFB45E.toInt(), 0xFFFF7E6B.toInt(), 0xFF6FB6FF.toInt(), 0xFFFFD98A.toInt(), 0xFFFFF7E8.toInt()),     // morning
        13f to intArrayOf(0xFF5FB2F2.toInt(), 0xFF7FD3B5.toInt(), 0xFFFFCF6B.toInt(), 0xFFF08FB2.toInt(), 0xFFFFFFFF.toInt()),    // day
        17.5f to intArrayOf(0xFFFF8A4C.toInt(), 0xFFE2456F.toInt(), 0xFFFFBF55.toInt(), 0xFF9B5FD6.toInt(), 0xFFFFE6CC.toInt()),  // golden evening
        20f to intArrayOf(0xFF5A3FA8.toInt(), 0xFFD54F84.toInt(), 0xFF2F55B8.toInt(), 0xFFF0805E.toInt(), 0xFFF3BEDD.toInt()),   // dusk
    )

    private fun palette(hour: Float): IntArray {
        val i = KEYS.indexOfLast { it.first <= hour }.coerceAtLeast(0)
        val a = KEYS[i]
        val b = if (i + 1 < KEYS.size) KEYS[i + 1] else (24f to KEYS[0].second)
        var t = ((hour - a.first) / (b.first - a.first)).coerceIn(0f, 1f)
        t = t * t * (3f - 2f * t)
        return IntArray(5) { ColorUtils.blendARGB(a.second[it], b.second[it], t) }
    }

    /** Silky light: a wash of colour, big soft blooms, a few blurred streaks of light, and a fine grain. */
    private fun drawArt(c: Canvas, r: RectF, hour: Float, dark: Boolean, seed: Int) {
        val pal = palette(hour)
        val cols = if (dark) pal.map { ColorUtils.blendARGB(it, 0xFF0C0B12.toInt(), 0.26f) } else pal.toList()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(r.left, r.top, r.right, r.bottom, cols[0], cols[1], Shader.TileMode.CLAMP)
        c.drawRect(r, p)
        val rnd = java.util.Random(seed.toLong())
        // blooms: wide, soft ellipses
        val blooms = (r.width() / 70f).toInt().coerceIn(3, 6)
        for (i in 0 until blooms) {
            val cx = r.left + r.width() * (i + 0.2f + 0.6f * rnd.nextFloat()) / blooms
            val cy = r.top + r.height() * (0.15f + 0.7f * rnd.nextFloat())
            val rad = r.height() * (0.9f + 0.7f * rnd.nextFloat())
            val col = when (i % 3) { 0 -> cols[1]; 1 -> cols[3]; else -> cols[2] } // warm, warm, then one cool accent
            val g = RadialGradient(cx, cy, rad, ColorUtils.setAlphaComponent(col, 175), ColorUtils.setAlphaComponent(col, 0), Shader.TileMode.CLAMP)
            g.setLocalMatrix(Matrix().apply { setScale(1.9f, 1f, cx, cy); postRotate(-18f + 36f * rnd.nextFloat(), cx, cy) })
            p.shader = g
            c.drawRect(r, p)
        }
        // streaks of light, like light through silk
        p.shader = null
        val streaks = (r.width() / 90f).toInt().coerceIn(2, 4)
        for (i in 0 until streaks) {
            val cx = r.left + r.width() * (0.12f + 0.76f * rnd.nextFloat())
            val cy = r.top + r.height() * (0.3f + 0.4f * rnd.nextFloat())
            val len = r.height() * (2.2f + 1.6f * rnd.nextFloat())
            val thick = r.height() * (0.06f + 0.08f * rnd.nextFloat())
            p.color = ColorUtils.setAlphaComponent(if (i % 2 == 0) cols[4] else cols[3], if (dark) 46 else 72)
            p.maskFilter = BlurMaskFilter(thick * 0.9f + 2f, BlurMaskFilter.Blur.NORMAL)
            c.save()
            c.rotate(-32f + 14f * rnd.nextFloat(), cx, cy)
            c.drawOval(RectF(cx - thick / 2, cy - len / 2, cx + thick / 2, cy + len / 2), p)
            c.restore()
        }
        p.maskFilter = null
        // grain, so it reads like a photo rather than a flat gradient
        val grain = (r.width() * r.height() / 9f).toInt()
        val pts = FloatArray(grain * 2)
        for (i in 0 until grain) { pts[i * 2] = r.left + r.width() * rnd.nextFloat(); pts[i * 2 + 1] = r.top + r.height() * rnd.nextFloat() }
        p.color = if (dark) 0x12FFFFFF else 0x10FFFFFF
        p.strokeWidth = 0.6f
        c.drawPoints(pts, p)
        p.color = 0x0E000000
        for (i in pts.indices step 4) pts[i] += 0.9f
        c.drawPoints(pts, p)
        // a soft shade along the top, so the white date stays readable on pale colours
        p.shader = LinearGradient(0f, r.top, 0f, r.top + r.height() * 0.75f, 0x30000000, 0x00000000, Shader.TileMode.CLAMP)
        c.drawRect(r, p)
        p.shader = null
    }

    // ---- small shapes ---------------------------------------------------------------------------------------

    private fun starPath(cx: Float, cy: Float, r: Float, points: Int, inner: Float): Path {
        val path = Path()
        for (i in 0 until points * 2) {
            val rad = if (i % 2 == 0) r else r * inner
            val a = Math.PI / points * i - Math.PI / 2
            val x = cx + (rad * cos(a)).toFloat(); val y = cy + (rad * sin(a)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    /** The list's icon: a star (Today), a stopwatch (Upcoming) or a box (Anytime), [s] across. */
    fun drawListIcon(c: Canvas, list: String, cx: Float, cy: Float, s: Float, ink: Int, cut: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink }
        val r = s / 2f
        when (list) {
            Lists.UPCOMING -> {
                c.drawCircle(cx, cy + r * 0.12f, r * 0.82f, p)
                c.drawRoundRect(RectF(cx - r * 0.22f, cy - r * 1.02f, cx + r * 0.22f, cy - r * 0.72f), r * 0.1f, r * 0.1f, p)
                val k = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cut; strokeWidth = r * 0.2f; strokeCap = Paint.Cap.ROUND; style = Paint.Style.STROKE }
                c.drawLine(cx, cy + r * 0.12f, cx + r * 0.3f, cy - r * 0.28f, k)
            }
            Lists.ANYTIME -> {
                val hex = Path()
                for (i in 0 until 6) {
                    val a = Math.PI / 3 * i - Math.PI / 2
                    val x = cx + (r * 0.95f * cos(a)).toFloat(); val y = cy + (r * 0.95f * sin(a)).toFloat()
                    if (i == 0) hex.moveTo(x, y) else hex.lineTo(x, y)
                }
                hex.close()
                c.drawPath(hex, p)
                val k = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cut; strokeWidth = r * 0.16f; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
                val dx = (r * 0.95f * cos(Math.PI / 6)).toFloat()
                c.drawPath(Path().apply { moveTo(cx - dx, cy - r * 0.475f); lineTo(cx, cy); lineTo(cx + dx, cy - r * 0.475f); moveTo(cx, cy); lineTo(cx, cy + r * 0.95f) }, k)
            }
            else -> c.drawPath(starPath(cx, cy, r, 5, 0.45f), p)
        }
    }

    /** Cuts [t] to fit [width] with an ellipsis (measured directly, so it behaves the same everywhere). */
    private fun fit(t: String, p: Paint, width: Float): String {
        if (p.measureText(t) <= width) return t
        var lo = 0; var hi = t.length
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (p.measureText(t.substring(0, mid).trimEnd() + "…") <= width) lo = mid else hi = mid - 1
        }
        return if (lo == 0) "" else t.substring(0, lo).trimEnd() + "…"
    }

    private fun bestDate(skeleton: String): String {
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton)
        return java.text.SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
    }

    /** A gentle colour for each list's glass: rose for Today, sand for Upcoming, mint for Anytime. */
    private fun tint(list: String, dark: Boolean): Int = when (list) {
        Lists.UPCOMING -> if (dark) 0xFF25231C.toInt() else 0xFFFBF3DF.toInt()
        Lists.ANYTIME -> if (dark) 0xFF1B2524.toInt() else 0xFFE6F3EF.toInt()
        else -> if (dark) 0xFF261E22.toInt() else 0xFFFDEFEA.toInt()
    }

    // ---- the card -------------------------------------------------------------------------------------------

    /** [hour] overrides the time of day (for previews). */
    fun render(ctx: Context, w: Float, h: Float, list: String, tasks: List<Task>, dark: Boolean, hour: Float? = null): Bitmap {
        val g = geo(w, h)
        val shown = lines(tasks, g.maxRows)

        var s = ctx.resources.displayMetrics.density
        if (w * h * s * s > 1_300_000f) s = sqrt(1_300_000f / (w * h))
        val bw = (w * s).toInt().coerceAtLeast(1)
        val bh = (h * s).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.scale(bw / w, bh / h)

        val ink = if (dark) 0xFFF5F2EE.toInt() else 0xFF1A1918.toInt()
        val sub = if (dark) 0xFF9A958F.toInt() else 0xFF8F8981.toInt()
        val coral = 0xFFFF6E5A.toInt()
        val tintCol = tint(list, dark)
        val card = g.card
        val r = 26f

        val reg = TodoFonts.regular(ctx); val med = TodoFonts.medium(ctx); val semi = TodoFonts.semibold(ctx)
        fun tp(size: Float, color: Int, tf: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            textSize = size; this.color = color; typeface = tf
        }
        fun text(t: String, x: Float, cy: Float, p: Paint, align: Paint.Align = Paint.Align.LEFT) {
            p.textAlign = align
            cv.drawText(t, x, cy - (p.ascent() + p.descent()) / 2f, p)
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        // soft shadow under the card, so it floats on the wallpaper
        cv.drawRoundRect(RectF(card.left + 3f, card.top + 4f, card.right - 3f, card.bottom + 3f), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) 0x66000000 else 0x2A000000
            maskFilter = BlurMaskFilter(4f, BlurMaskFilter.Blur.NORMAL)
        })

        val clip = Path().apply { addRoundRect(card, r, r, Path.Direction.CW) }
        cv.save()
        cv.clipPath(clip)

        // header art (runs a little under the glass, so the glass's rounded top shows it through the frost)
        val cal = Calendar.getInstance()
        val hr = hour ?: (cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60f)
        val artRect = RectF(card.left, card.top, card.right, g.glassTop + 20f)
        val layer = cv.saveLayer(artRect, null)
        drawArt(cv, artRect, hr, dark, cal.get(Calendar.YEAR) * 400 + cal.get(Calendar.DAY_OF_YEAR))
        // fade the art away just under the glass's top edge, so no line cuts through the title
        cv.drawRect(artRect, Paint().apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
            shader = LinearGradient(0f, g.glassTop - 8f, 0f, g.glassTop + 20f, 0xFF000000.toInt(), 0x00000000, Shader.TileMode.CLAMP)
        })
        cv.restoreToCount(layer)

        // frosted glass body: see-through frost (thicker at the bottom), a sheen from the top left
        val body = RectF(card.left, g.glassTop, card.right, card.bottom + 40f)
        val frostTop = ColorUtils.setAlphaComponent(tintCol, if (dark) 0xB0 else 0xA8)
        val frostBottom = ColorUtils.setAlphaComponent(tintCol, if (dark) 0xC8 else 0xC4)
        cv.drawRoundRect(body, 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, body.top, 0f, card.bottom, frostTop, frostBottom, Shader.TileMode.CLAMP)
        })
        cv.drawRoundRect(body, 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(card.left, body.top, card.left + card.width() * 0.8f, card.bottom,
                intArrayOf(if (dark) 0x1CFFFFFF else 0x66FFFFFF, 0x06FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        })
        // a hairline where the glass meets the art
        cv.drawRoundRect(RectF(body.left + 0.4f, body.top + 0.4f, body.right - 0.4f, body.bottom), 21.6f, 21.6f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.8f; color = if (dark) 0x2EFFFFFF else 0xB3FFFFFF.toInt() })
        cv.restore()

        // the rim: bright on the top-left edges, fading round to the bottom right
        val rim = RectF(card.left + 0.5f, card.top + 0.5f, card.right - 0.5f, card.bottom - 0.5f)
        cv.drawRoundRect(rim, r - 0.5f, r - 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 1f
            shader = LinearGradient(card.left, card.top, card.right, card.bottom,
                if (dark) intArrayOf(0x66FFFFFF, 0x1AFFFFFF, 0x0DFFFFFF, 0x33FFFFFF) else intArrayOf(0xCCFFFFFF.toInt(), 0x55FFFFFF, 0x26FFFFFF, 0x80FFFFFF.toInt()),
                floatArrayOf(0f, 0.4f, 0.75f, 1f), Shader.TileMode.CLAMP)
        })

        // header: date, time pill, list switch
        val hcy = card.top + g.headerH / 2f - 1f
        var timeRight = card.right - 10f
        g.switch?.let { sw ->
            val pillCol = if (dark) 0xEBF4F1EC.toInt() else 0xE61C1B1A.toInt()
            val onCol = if (dark) 0xFF1C1B1A.toInt() else 0xFFFFFFFF.toInt()
            fill.color = pillCol
            cv.drawRoundRect(sw, 12f, 12f, fill)
            val slot = (sw.width() - 6f) / 3f
            Lists.all.forEachIndexed { i, l ->
                val cx = sw.left + 3f + slot * i + slot / 2f
                if (l == list) {
                    fill.color = onCol
                    cv.drawRoundRect(RectF(cx - slot / 2f + 0.5f, sw.top + 2.5f, cx + slot / 2f - 0.5f, sw.bottom - 2.5f), 9.5f, 9.5f, fill)
                    drawListIcon(cv, l, cx, sw.centerY(), 11f, pillCol, onCol)
                } else {
                    drawListIcon(cv, l, cx, sw.centerY(), 10f, ColorUtils.setAlphaComponent(onCol, 140), pillCol)
                }
            }
            timeRight = sw.left - 6f
        }
        val timeStr = android.text.format.DateFormat.getTimeFormat(ctx).format(Date())
        val tPaint = tp(10.5f, if (dark) 0xFFFFFFFF.toInt() else 0xFF2A2724.toInt(), med)
        val timeW = tPaint.measureText(timeStr) + 16f
        val timeRect = RectF(timeRight - timeW, hcy - 10f, timeRight, hcy + 10f)
        if (timeRect.left > card.left + 58f) {
            fill.color = if (dark) 0x59000000 else 0xC2FFFFFF.toInt()
            cv.drawRoundRect(timeRect, 10f, 10f, fill)
            stroke.color = if (dark) 0x33FFFFFF else 0xFFFFFFFF.toInt(); stroke.strokeWidth = 0.7f
            cv.drawRoundRect(timeRect, 10f, 10f, stroke)
            text(timeStr, timeRect.centerX(), timeRect.centerY(), tPaint, Paint.Align.CENTER)
        }
        val dPaint = tp(11.5f, 0xFFFFFFFF.toInt(), med).apply { setShadowLayer(4f, 0f, 1f, 0x55000000) }
        val dateLeft = card.left + 14f
        val dateRight = if (timeRect.left > card.left + 58f) timeRect.left - 8f else timeRight - 4f
        for (sk in arrayOf("EEEEdMMMMy", "EEEEdMMMM", "EEEdMMM", "EEEd")) {
            val d = bestDate(sk)
            if (dPaint.measureText(d) <= dateRight - dateLeft) { text(d, dateLeft, hcy, dPaint); break }
        }

        // title: Things to do  ★ Today
        val x0 = card.left + 14f
        val pThings = tp(13.5f, ink, reg)
        val pName = tp(13.5f, ink, semi)
        val name = Lists.label(list)
        val thingsW = pThings.measureText("Things to do")
        val iconS = 11f
        val full = thingsW + 9f + iconS + 5f + pName.measureText(name)
        val titleAvail = card.width() - 28f - (if (g.plus) 34f else 0f)
        var tx = x0
        if (full <= titleAvail) { text("Things to do", tx, g.titleCy, pThings); tx += thingsW + 9f }
        drawListIcon(cv, list, tx + iconS / 2f, g.titleCy - 0.5f, iconS, ink, tintCol)
        text(name, tx + iconS + 5f, g.titleCy, pName)
        if (g.plus) {
            val cx = card.right - 14f - 12f
            fill.color = if (dark) 0x26FFFFFF else 0xE6FFFFFF.toInt()
            cv.drawCircle(cx, g.titleCy, 12f, fill)
            stroke.color = ink; stroke.strokeWidth = 1.6f; stroke.strokeCap = Paint.Cap.ROUND
            cv.drawLine(cx - 4.5f, g.titleCy, cx + 4.5f, g.titleCy, stroke)
            cv.drawLine(cx, g.titleCy - 4.5f, cx, g.titleCy + 4.5f, stroke)
        }

        // the rows
        val textX = x0 + 18f + 11f
        val rightEdge = card.right - 14f
        val pRow = tp(13f, ink, reg)
        val pDone = tp(13f, sub, reg)
        val pDue = tp(11f, sub, med)
        val pTag = tp(9.5f, if (dark) 0xFF1C1B1A.toInt() else 0xFFFFFFFF.toInt(), semi)
        val tagW = 6f + 7f + 4f + pTag.measureText("Routine") + 7f
        if (shown.isEmpty() && g.maxRows > 0) {
            val (head, hint) = when (list) {
                Lists.UPCOMING -> "Nothing on the horizon" to "Plan something for later."
                Lists.ANYTIME -> "A blank page" to "Things for some day."
                else -> "A clear day" to "Add what you want to do today."
            }
            val avail = rightEdge - x0
            if (g.maxRows >= 2) {
                text(fit(head, tp(22f, ink, TodoFonts.hand(ctx)), avail), x0, g.rowsTop + 14f, tp(22f, ink, TodoFonts.hand(ctx)))
                text(fit(if (g.button == null) "Tap to add one." else hint, tp(11.5f, sub, reg), avail), x0, g.rowsTop + 35f, tp(11.5f, sub, reg))
            } else {
                text(fit(head, tp(19f, ink, TodoFonts.hand(ctx)), avail), x0, g.rowsTop + g.rowH / 2f, tp(19f, ink, TodoFonts.hand(ctx)))
            }
        }
        shown.forEachIndexed { i, ln ->
            val cy = g.rowsTop + i * g.rowH + g.rowH / 2f
            val t = ln.task
            if (t == null) {
                text("+${ln.more} more", textX, cy, tp(12f, sub, med))
                return@forEachIndexed
            }
            val cx = x0 + 9f
            if (t.done) {
                fill.color = ink
                cv.drawCircle(cx, cy, 9f, fill)
                stroke.color = tintCol; stroke.strokeWidth = 1.9f; stroke.strokeCap = Paint.Cap.ROUND; stroke.strokeJoin = Paint.Join.ROUND
                cv.drawPath(Path().apply { moveTo(cx - 3.8f, cy + 0.2f); lineTo(cx - 1.1f, cy + 3.1f); lineTo(cx + 4f, cy - 2.9f) }, stroke)
            } else {
                stroke.color = if (t.priority) coral else ink; stroke.strokeWidth = 1.5f
                cv.drawCircle(cx, cy, 8.2f, stroke)
            }
            val p = if (t.done) pDone else pRow
            var right = rightEdge
            val due = if (list == Lists.UPCOMING) TodoStore.dueLabel(t.due) else null
            if (due != null) {
                val dw = pDue.measureText(due)
                if (right - textX - dw - 10f > 50f) { text(due, right, cy, pDue, Paint.Align.RIGHT); right -= dw + 10f }
            }
            var avail = right - textX
            val mark = t.priority && !t.done
            if (mark) avail -= 10f
            var tag = t.routine
            if (tag) { if (avail - tagW - 7f < 40f) tag = false else avail -= tagW + 7f }
            val shownTitle = fit(t.title, p, avail)
            text(shownTitle, textX, cy, p)
            var after = textX + p.measureText(shownTitle)
            if (mark) {
                fill.color = coral
                cv.drawCircle(after + 6.5f, cy, 3f, fill)
                after += 10f
            }
            if (tag) {
                val left = after + 7f
                fill.color = if (dark) 0xFFF1EDE7.toInt() else 0xFF26252A.toInt()
                cv.drawRoundRect(RectF(left, cy - 8.5f, left + tagW, cy + 8.5f), 8.5f, 8.5f, fill)
                fill.color = pTag.color
                cv.drawPath(starPath(left + 6f + 3.5f, cy, 3.5f, 4, 0.32f), fill)
                text("Routine", left + 6f + 7f + 4f, cy, pTag)
            }
        }

        // the Add/Edit Task button: brighter glass with a bright rim
        g.button?.let { b ->
            fill.color = if (dark) 0x2EFFFFFF else ColorUtils.blendARGB(tintCol, 0xFFFFFFFF.toInt(), 0.55f)
            cv.drawRoundRect(b, 17f, 17f, fill)
            stroke.shader = LinearGradient(b.left, b.top, b.right, b.bottom,
                if (dark) 0x59FFFFFF else 0xFFFFFFFF.toInt(), if (dark) 0x14FFFFFF else 0x1A000000, Shader.TileMode.CLAMP)
            stroke.strokeWidth = 0.9f
            cv.drawRoundRect(b, 17f, 17f, stroke)
            stroke.shader = null
            val pBtn = tp(13f, ink, semi)
            text(fit("Add/Edit Task", pBtn, b.width() - 16f), b.centerX(), b.centerY(), pBtn, Paint.Align.CENTER)
        }
        return bmp
    }
}
