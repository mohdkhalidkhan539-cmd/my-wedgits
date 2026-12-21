package com.stickerbook.app.todo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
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

/** The text styles you can pick for the widget. */
object TodoFonts {
    class Font(val key: String, val label: String, val scale: Float)

    val all = listOf(
        Font("clean", "Clean", 1f),
        Font("serif", "Serif", 1f),
        Font("hand", "Handwritten", 1.2f),
        Font("mono", "Mono", 0.92f),
        Font("narrow", "Narrow", 1.08f),
    )

    fun scale(key: String) = all.firstOrNull { it.key == key }?.scale ?: 1f

    /** Regular and bold faces of a style. */
    fun faces(c: Context, key: String): Pair<Typeface, Typeface> = when (key) {
        "serif" -> Typeface.create(Typeface.SERIF, Typeface.NORMAL) to Typeface.create(Typeface.SERIF, Typeface.BOLD)
        "hand" -> (ResourcesCompat.getFont(c, R.font.caveat_medium) ?: Typeface.DEFAULT) to
            (ResourcesCompat.getFont(c, R.font.caveat_bold) ?: Typeface.DEFAULT_BOLD)
        "mono" -> Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL) to Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        "narrow" -> Typeface.create("sans-serif-condensed", Typeface.NORMAL) to Typeface.create("sans-serif-condensed", Typeface.BOLD)
        else -> Typeface.create("sans-serif", Typeface.NORMAL) to Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
}

/**
 * Draws the whole to-do card as one picture (a widget can't use your own fonts or soft colour art any other way).
 * Everything is measured in dp, and [geo] says where the rows and buttons are, so the widget can lay its
 * invisible tap areas exactly over them.
 */
object TodoArt {
    const val RIM = 4f
    /** Width of the tap area that ticks a task, from the card's left edge. */
    const val TICK_ZONE = 52f

    class Geo(
        val w: Float, val h: Float, val headerH: Float, val bodyTop: Float, val titleCy: Float,
        val rowsTop: Float, val rowH: Float, val maxRows: Int, val bigButton: Boolean, val plusButton: Boolean,
        val btnTop: Float, val done: RectF?,
    )

    /** One line in the list: a task, or the "+N more" note when the widget is too small to show them all. */
    class Line(val task: Task?, val more: Int = 0)

    fun geo(w: Float, h: Float): Geo {
        val headerH = if (h >= 150f) 54f else 42f
        val bodyTop = RIM + headerH - 14f
        val titleCy = bodyTop + 8f + 15f
        val rowsTop = bodyTop + 8f + 30f + 2f
        val big = h >= 200f
        val btnTop = h - RIM - 12f - 34f
        val bottom = if (big) btnTop - 4f else h - RIM - 8f
        val rowH = if (w < 190f) 28f else 31f
        val rows = ((bottom - rowsTop) / rowH).toInt().coerceAtLeast(0)
        val cy = RIM + (headerH - 14f) / 2f + 1f
        val done = if (w >= 215f) RectF(w - RIM - 12f - 46f, cy - 11f, w - RIM - 12f, cy + 11f) else null
        return Geo(w, h, headerH, bodyTop, titleCy, rowsTop, rowH, rows, big, !big && w >= 150f, btnTop, done)
    }

    fun lines(tasks: List<Task>, hideDone: Boolean, maxRows: Int): List<Line> {
        val list = if (hideDone) tasks.filter { !it.done } else tasks
        return when {
            maxRows <= 0 -> emptyList()
            list.size <= maxRows -> list.map { Line(it) }
            maxRows == 1 -> listOf(Line(list.first()))
            else -> list.take(maxRows - 1).map { Line(it) } + Line(null, list.size - (maxRows - 1))
        }
    }

    fun isDark(c: Context): Boolean = when (TodoStore.theme(c)) {
        "light" -> false
        "dark" -> true
        else -> (c.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
    }

    // ---- soft colour art that follows the time of day -------------------------------------------------------

    private val KEYS: Array<Pair<Float, IntArray>> = arrayOf(
        0f to intArrayOf(0xFF1B2347.toInt(), 0xFF3A2F6B.toInt(), 0xFF0F3B5C.toInt(), 0xFF6B4B9A.toInt()),      // night
        5.5f to intArrayOf(0xFFFFB199.toInt(), 0xFFFF8FA3.toInt(), 0xFF9AA8F0.toInt(), 0xFFFFD9A8.toInt()),    // dawn
        9f to intArrayOf(0xFFFFD27A.toInt(), 0xFFFFA96B.toInt(), 0xFF8EC5FF.toInt(), 0xFFFFE6B0.toInt()),      // morning
        13f to intArrayOf(0xFF7DC4FF.toInt(), 0xFFB6E3C8.toInt(), 0xFFFFE08A.toInt(), 0xFF9AD0F5.toInt()),     // day
        17.5f to intArrayOf(0xFFFF9A62.toInt(), 0xFFE8567A.toInt(), 0xFFFFC46B.toInt(), 0xFF9D6BD6.toInt()),   // golden evening
        20f to intArrayOf(0xFF6B4FA8.toInt(), 0xFFD2607F.toInt(), 0xFF3F5BB5.toInt(), 0xFFF08A6B.toInt()),    // dusk
    )

    private fun palette(hour: Float): IntArray {
        val i = KEYS.indexOfLast { it.first <= hour }.coerceAtLeast(0)
        val a = KEYS[i]
        val b = if (i + 1 < KEYS.size) KEYS[i + 1] else (24f to KEYS[0].second)
        var t = ((hour - a.first) / (b.first - a.first)).coerceIn(0f, 1f)
        t = t * t * (3f - 2f * t)
        return IntArray(4) { ColorUtils.blendARGB(a.second[it], b.second[it], t) }
    }

    private fun drawArt(c: Canvas, r: RectF, hour: Float, dark: Boolean, seed: Int) {
        val cols = palette(hour).map { if (dark) ColorUtils.blendARGB(it, 0xFF0E0E14.toInt(), 0.38f) else it }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(r.left, r.top, r.right, r.bottom, cols[0], cols[1], Shader.TileMode.CLAMP)
        c.drawRect(r, p)
        // big soft blobs of colour, placed the same way all day so only the colours drift
        val rnd = java.util.Random(seed.toLong())
        val count = (r.width() / 55f).toInt().coerceIn(4, 9)
        for (i in 0 until count) {
            val cx = r.left + r.width() * rnd.nextFloat()
            val cy = r.top + r.height() * (0.1f + 0.8f * rnd.nextFloat())
            val rad = r.height() * (1.1f + 1.4f * rnd.nextFloat())
            val col = cols[(i + 1) % 4]
            p.shader = RadialGradient(cx, cy, rad, ColorUtils.setAlphaComponent(col, 205), ColorUtils.setAlphaComponent(col, 0), Shader.TileMode.CLAMP)
            c.drawRect(r, p)
        }
        // a soft light falling across it
        p.shader = LinearGradient(r.left, r.top, r.right, r.bottom, if (dark) 0x18FFFFFF else 0x38FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawRect(r, p)
        if (dark) { p.shader = null; p.color = 0x30000000; c.drawRect(r, p) }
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

    private fun bestDate(skeleton: String): String {
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton)
        return java.text.SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
    }

    // ---- the card -------------------------------------------------------------------------------------------

    fun render(ctx: Context, w: Float, h: Float, tasks: List<Task>, hideDone: Boolean, dark: Boolean, fontKey: String): Bitmap {
        val g = geo(w, h)
        val shown = lines(tasks, hideDone, g.maxRows)

        var s = ctx.resources.displayMetrics.density
        if (w * h * s * s > 1_300_000f) s = sqrt(1_300_000f / (w * h))
        val bw = (w * s).toInt().coerceAtLeast(1)
        val bh = (h * s).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.scale(bw / w, bh / h)

        // colours
        val ink = if (dark) 0xFFF4F0EA.toInt() else 0xFF191817.toInt()
        val sub = if (dark) 0xFF8D8882.toInt() else 0xFFA29C95.toInt()
        val bodyCol = if (dark) 0xFF1F1E20.toInt() else 0xFFF4EFE8.toInt()
        val rimCol = if (dark) 0x33FFFFFF else 0x99FFFFFF.toInt()
        val timeFill = if (dark) 0x55000000 else 0x66FFFFFF
        val timeText = if (dark) 0xFFFFFFFF.toInt() else 0xFF2B2926.toInt()
        val doneFill = if (dark) 0xFFEDE8E1.toInt() else 0xFF1E1D1C.toInt()
        val doneText = if (dark) 0xFF1E1D1C.toInt() else 0xFFFFFFFF.toInt()
        val btnFill = if (dark) 0xFF38363A.toInt() else 0xFFE8DFD2.toInt()
        val tagFill = if (dark) 0xFF3B393D.toInt() else 0xFF2A2927.toInt()
        val tagText = if (dark) 0xFFF0ECE6.toInt() else 0xFFFFFFFF.toInt()

        val (reg, bold) = TodoFonts.faces(ctx, fontKey)
        val fs = TodoFonts.scale(fontKey)
        fun tp(size: Float, color: Int, tf: Typeface) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = size * fs; this.color = color; typeface = tf
        }
        fun text(t: String, x: Float, cy: Float, p: Paint, align: Paint.Align = Paint.Align.LEFT) {
            p.textAlign = align
            cv.drawText(t, x, cy - (p.ascent() + p.descent()) / 2f, p)
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        // the outer rim and the card
        fill.color = rimCol
        cv.drawRoundRect(RectF(0f, 0f, w, h), 28f, 28f, fill)
        val card = RectF(RIM, RIM, w - RIM, h - RIM)
        cv.save()
        cv.clipPath(Path().apply { addRoundRect(card, 24f, 24f, Path.Direction.CW) })

        // header art
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60f
        drawArt(cv, RectF(card.left, card.top, card.right, card.top + g.headerH), hour, dark, cal.get(Calendar.YEAR) * 400 + cal.get(Calendar.DAY_OF_YEAR))

        // the body, rising over the art with rounded top corners
        fill.color = bodyCol
        cv.drawRoundRect(RectF(card.left, g.bodyTop, card.right, card.bottom + 30f), 22f, 22f, fill)
        cv.restore()

        // header: date, time, Done
        val hcy = RIM + (g.headerH - 14f) / 2f + 1f
        val right = w - RIM - 12f
        var timeRight = right
        g.done?.let { d ->
            fill.color = if (hideDone) ink else doneFill
            val dc = if (hideDone) bodyCol else doneText
            cv.drawRoundRect(d, 11f, 11f, fill)
            text("Done", d.centerX(), d.centerY(), tp(11f, dc, bold), Paint.Align.CENTER)
            timeRight = d.left - 6f
        }
        val timeStr = android.text.format.DateFormat.getTimeFormat(ctx).format(Date())
        val tPaint = tp(10.5f, timeText, reg)
        val timeW = tPaint.measureText(timeStr) + 16f
        val timeRect = RectF(timeRight - timeW, hcy - 10f, timeRight, hcy + 10f)
        if (timeRect.left > RIM + 60f) {
            fill.color = timeFill
            cv.drawRoundRect(timeRect, 10f, 10f, fill)
            text(timeStr, timeRect.centerX(), timeRect.centerY(), tPaint, Paint.Align.CENTER)
        }
        val dPaint = tp(11.5f, 0xFFFFFFFF.toInt(), reg).apply { setShadowLayer(3f, 0f, 1f, 0x66000000) }
        val dateAvail = timeRect.left - (RIM + 14f) - 8f
        for (sk in arrayOf("EEEEdMMMMy", "EEEdMMMy", "EEEdMMM", "EEEd")) {
            val d = bestDate(sk)
            if (dPaint.measureText(d) <= dateAvail) { text(d, RIM + 14f, hcy, dPaint); break }
        }

        // title: Things to do ★ Today
        val x0 = RIM + 14f
        val pThings = tp(13.5f, ink, reg)
        val pToday = tp(13.5f, ink, bold)
        val thingsW = pThings.measureText("Things to do")
        val starR = 5.2f
        val full = thingsW + 9f + starR * 2 + 5f + pToday.measureText("Today")
        val titleAvail = w - RIM * 2 - 28f - (if (g.plusButton) 34f else 0f)
        var tx = x0
        if (full <= titleAvail) { text("Things to do", tx, g.titleCy, pThings); tx += thingsW + 9f }
        fill.color = ink
        cv.drawPath(starPath(tx + starR, g.titleCy - 0.5f, starR, 5, 0.45f), fill)
        text("Today", tx + starR * 2 + 5f, g.titleCy, pToday)
        if (g.plusButton) {
            val cx = w - RIM - 14f - 12f
            fill.color = btnFill
            cv.drawCircle(cx, g.titleCy, 12f, fill)
            stroke.color = ink; stroke.strokeWidth = 1.6f; stroke.strokeCap = Paint.Cap.ROUND
            cv.drawLine(cx - 4.5f, g.titleCy, cx + 4.5f, g.titleCy, stroke)
            cv.drawLine(cx, g.titleCy - 4.5f, cx, g.titleCy + 4.5f, stroke)
        }

        // the rows
        val textX = x0 + 17f + 11f
        val rightEdge = w - RIM - 14f
        val pRow = tp(13f, ink, reg)
        val pDone = tp(13f, sub, reg)
        val pTag = tp(9.5f, tagText, bold)
        val tagTextW = pTag.measureText("Routine")
        val tagW = 6f + 7f + 4f + tagTextW + 7f
        if (shown.isEmpty()) {
            val msg = if (tasks.isEmpty()) "Nothing planned. Tap to add." else if (hideDone && tasks.all { it.done }) "All done for today" else ""
            if (msg.isNotEmpty() && g.maxRows > 0) text(TextUtils.ellipsize(msg, pDone, rightEdge - x0, TextUtils.TruncateAt.END).toString(), x0, g.rowsTop + g.rowH / 2f, pDone)
        }
        shown.forEachIndexed { i, ln ->
            val cy = g.rowsTop + i * g.rowH + g.rowH / 2f
            val t = ln.task
            if (t == null) {
                text("+${ln.more} more", textX, cy, tp(12f, sub, reg))
                return@forEachIndexed
            }
            val cx = x0 + 8.5f
            if (t.done) {
                fill.color = ink
                cv.drawCircle(cx, cy, 8.5f, fill)
                stroke.color = bodyCol; stroke.strokeWidth = 1.8f; stroke.strokeCap = Paint.Cap.ROUND; stroke.strokeJoin = Paint.Join.ROUND
                cv.drawPath(Path().apply { moveTo(cx - 3.6f, cy + 0.2f); lineTo(cx - 1f, cy + 3f); lineTo(cx + 3.8f, cy - 2.8f) }, stroke)
            } else {
                stroke.color = ink; stroke.strokeWidth = 1.4f
                cv.drawCircle(cx, cy, 7.8f, stroke)
            }
            val p = if (t.done) pDone else pRow
            var avail = rightEdge - textX
            var tag = t.routine
            if (tag) { if (avail - tagW - 7f < 40f) tag = false else avail -= tagW + 7f }
            val shownTitle = TextUtils.ellipsize(t.title, p, avail, TextUtils.TruncateAt.END).toString()
            text(shownTitle, textX, cy, p)
            if (tag) {
                val left = textX + p.measureText(shownTitle) + 7f
                fill.color = tagFill
                cv.drawRoundRect(RectF(left, cy - 8.5f, left + tagW, cy + 8.5f), 8.5f, 8.5f, fill)
                fill.color = tagText
                cv.drawPath(starPath(left + 6f + 3.5f, cy, 3.5f, 4, 0.32f), fill)
                text("Routine", left + 6f + 7f + 4f, cy, pTag)
            }
        }

        // the Add/Edit Task button
        if (g.bigButton) {
            val pBtn = tp(13f, ink, bold)
            val label = "Add/Edit Task"
            val bwd = min(pBtn.measureText(label) + 40f, w - RIM * 2 - 32f)
            val r = RectF(w - RIM - 16f - bwd, g.btnTop, w - RIM - 16f, g.btnTop + 34f)
            fill.color = btnFill
            cv.drawRoundRect(r, 17f, 17f, fill)
            text(TextUtils.ellipsize(label, pBtn, bwd - 16f, TextUtils.TruncateAt.END).toString(), r.centerX(), r.centerY(), pBtn, Paint.Align.CENTER)
        }
        return bmp
    }
}
