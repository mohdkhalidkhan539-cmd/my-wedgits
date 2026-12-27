package com.stickerbook.app.tickets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.zIndex
import com.stickerbook.app.ui.Tone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

/** The row of small posters under a large ticket: where they are, in units of a screen 412 wide. */
object Others {
    /** the one in the middle, and the ones beside it */
    const val BIG = 58f; const val BIG_HIGH = 84f; const val W = 50f; const val H = 73f
    /** from one to the next; the middle one has more room */
    const val STEP = 58f; private const val FIRST = 64f
    /** the row's middle, up from the slider */
    const val UP = 54f
    /** the middle of a poster that is [q] places from the middle one */
    fun x(q: Float) = Face.W / 2 + sign(q) * (FIRST * min(abs(q), 1f) + STEP * max(abs(q) - 1, 0f))
    /** Which place of [n] lies under a finger, with [at] in the middle; null: none. */
    fun at(x: Float, at: Float, n: Int): Int? = (0 until n).minByOrNull { abs(x(it - at) - x) }?.takeIf { abs(x(it - at) - x) <= FIRST / 2 }
    /** Whether [y], on a screen whose slider lies at [bar], is on the row. */
    fun on(y: Float, bar: Float) = y > bar - UP - BIG_HIGH / 2 - 5
}

/** The posters of the row: small, with round corners, made once away from the screen. */
internal object Mini {
    private val kept = object : LruCache<String, Bitmap>(24 * 1024) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount / 1024 }
    fun id(k: Card) = Posters.of(k).last()
    private fun name(k: Card, px: Int) = "${id(k)} $px ${Posters.round.value}"
    fun now(k: Card, px: Int): Bitmap? = kept[name(k, px)]
    fun make(c: Context, k: Card, px: Int): Bitmap {
        now(k, px)?.let { return it }
        val name = name(k, px); val h = (px * Others.BIG_HIGH / Others.BIG).roundToInt(); val b = Bitmap.createBitmap(px, h, Bitmap.Config.ARGB_8888); val cv = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val src = Posters.now(id(k)) ?: TicketArt.poster(c, id(k), px); val round = px * 7 / Others.BIG
        if (src != null) { val s = max(px / src.width.toFloat(), h / src.height.toFloat()); p.shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(s, s); postTranslate((px - src.width * s) / 2, (h - src.height * s) * .3f) }) } } else p.color = 0xFF3A302A.toInt()
        cv.drawRoundRect(0f, 0f, px.toFloat(), h.toFloat(), round, round, p)
        if (src == null) { p.color = -1; p.typeface = TicketArt.title(c); p.textSize = px * .5f; p.textAlign = Paint.Align.CENTER; cv.drawText(k.title.take(1).uppercase(), px / 2f, h / 2f + px * .18f, p) }
        b.setHasMipMap(true); b.prepareToDraw(); kept.put(name, b); return b
    }
}

/** What else is on this pile. It lies still under the large tickets and is only drawn: fingers are followed by the pile. */
@Composable
internal fun OthersRow(cards: List<Card>, tab: Int, deck: Deck, p: Plan) {
    val c = LocalContext.current; val round by Posters.round.collectAsState(); val dark = !Tone.light; val px = (Others.BIG * p.u).roundToInt()
    val pics = remember(px) { mutableStateMapOf<String, Bitmap>().apply { cards.forEach { k -> Mini.now(k, px)?.let { put(k.key, it) } } } }
    LaunchedEffect(cards.map { it.key to Mini.id(it) }, round, px) {
        val at = deck.pos[tab].value
        for (k in cards.withIndex().sortedBy { abs(it.index - at) }.map { it.value }) {
            // the first ones at once, the rest only while nothing moves
            while (pics.size > 9 && deck.busy) delay(60)
            val b = withContext(Dispatchers.IO) { Mini.make(c, k, px) }; if (pics[k.key] !== b) pics[k.key] = b
        }
    }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }; val line = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE } }; val box = remember { RectF() }
    Box(Modifier.fillMaxSize().zIndex(2f).graphicsLayer {
        fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
        alpha = deck.rows[tab].value.coerceIn(0f, 1f) * (1 - part(deck.zoom.value, 0f, .2f)) * (if (tab != deck.tab) 1f else (1 - part(deck.turn.value, 0f, .4f)) * (1 - part(deck.tear.value, .2f, .6f)) * part(deck.deal.value, .6f, 1f)) // out of the way of paper that comes and goes
    }.testTag("row$tab").drawBehind {
        val at = deck.along(tab); val y = (p.bar - Others.UP) * p.u; val near = ceil(Face.W / 2 / Others.STEP).toInt() + 1; val mid = at.roundToInt()
        drawIntoCanvas { cv ->
            for (i in max(0, mid - near)..min(cards.size - 1, mid + near)) {
                val q = i - at; val t = (1 - abs(q)).coerceIn(0f, 1f); val b = pics[cards[i].key] ?: continue
                val x = Others.x(q) * p.u; val w = Face.lerp(Others.W, Others.BIG, t) * p.u / 2; val h = Face.lerp(Others.H, Others.BIG_HIGH, t) * p.u / 2
                box.set(x - w, y - h, x + w, y + h); paint.alpha = (Face.lerp(.62f, 1f, t) * 255).toInt(); cv.nativeCanvas.drawBitmap(b, null, box, paint)
                if (t > 0f) { box.inset(-1.2f * p.u, -1.2f * p.u); line.color = Face.ink(dark); line.alpha = (t * 255).toInt(); line.strokeWidth = 2.4f * p.u; cv.nativeCanvas.drawRoundRect(box, 8 * p.u, 8 * p.u, line) }
            }
        }
    })
}
