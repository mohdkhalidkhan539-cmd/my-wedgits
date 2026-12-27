package com.stickerbook.app.tickets

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.roundToInt

/** A number that follows the finger, or glides on by itself. Setting it stops the gliding. */
@Stable
class Glide(start: Float = 0f) {
    private var v by mutableFloatStateOf(start)
    var moving by mutableStateOf(false); private set
    private var job: Job? = null
    var value: Float
        get() = v
        set(x) { job?.cancel(); job = null; moving = false; v = x }

    fun to(scope: CoroutineScope, target: Float, spec: AnimationSpec<Float>, velocity: Float = 0f, done: () -> Unit = {}) {
        job?.cancel(); moving = true
        lateinit var mine: Job
        mine = scope.launch { animate(v, target, velocity, spec) { x, _ -> if (job === mine) v = x }; if (job === mine) { v = target; moving = false; done() } }
        job = mine
    }
}

/** Where everything lies on this screen, in pixels. [d]: pixels in a dp. */
class Plan(val wide: Float, val high: Float, val top: Float, bottom: Float, val d: Float) {
    /** the overview begins here */
    val head = top + 10 * d
    val barTop = high - bottom - (20 + 52) * d
    /** one unit of a large ticket, which is as large as the screen */
    val u = wide / Face.W
    val tall = high / u; val bar = barTop / u
    val tw = wide
    fun cut(k: Card, row: Float) = Face.cut(k, bar, row)
    /** the room around a ticket that its shadow needs */
    val pad = 24 * u
    val side = 20 * d; val gap = 12 * d; val rowGap = 16 * d
    val cell = ((wide - 2 * side - 2 * gap) / 3).toInt()
    val cellHigh = cell * Face.SH / Face.W
    fun cellHigh(k: Card) = if (Face.loose(k)) cell * Face.SHORT / Face.W else cellHigh
    /** from the large width to the small one, the way fingers feel it */
    val range = ln(tw / cell)
    fun width(zoom: Float) = tw * exp(-range * zoom)
    /** how far the drawing has turned into the small one */
    fun mix(zoom: Float) = ((tw - width(zoom)) / (tw - cell)).coerceIn(0f, 1f)
}

/** A ticket's place in the overview. */
class Spot(val row: String, val item: Int, val col: Int)

/** What the overview shows from the top down. */
sealed interface Line { val key: String; val tab: Int }
data class Head(val name: String, val words: String, override val tab: Int, val first: Boolean) : Line { override val key get() = "h:$name" }
data class Row3(val cards: List<Card>, override val tab: Int, val rank: Int, val at: Int) : Line { override val key get() = "r:$rank:${cards.first().key}" }
data object Switch : Line { override val key = "switch"; override val tab = 3 }

/** The overview's lines, and where each ticket is in them. */
class Sheet(box: Box, best: Boolean) {
    val lines: List<Line>
    val spots = HashMap<String, Spot>()
    init {
        val l = ArrayList<Line>(); var n = 0; var switched = box.best.isEmpty()
        fun part(p: Part, ranked: Boolean) {
            l += Head(p.name, p.words, p.tab, l.isEmpty())
            p.cards.chunked(3).forEachIndexed { i, row ->
                val r = Row3(row, p.tab, if (ranked) i * 3 + 1 else 0, n); n += row.size
                row.forEachIndexed { c, k -> spots.getOrPut(k.key) { Spot(r.key, l.size, c) } }
                l += r
            }
        }
        for (p in box.parts) {
            if (p.tab == 3 && !switched) { switched = true; l += Switch; if (best) box.best.forEach { part(it, true) } }
            if (p.tab == 3 && best && box.best.isNotEmpty()) continue
            part(p, false)
        }
        lines = l
    }
    /** A film of a strip may stand by itself there, and the other way round. */
    fun spot(k: Card): Spot? = spots[k.key] ?: k.strip.firstNotNullOfOrNull { spots[it.key] }
}

/** What the screen is showing, and everything that moves on it. */
@Stable
class Deck(val scope: CoroutineScope, val grid: LazyListState) {
    /** a ticket whose stub was just torn off: it stays where it is until the next one is looked at */
    data class Held(val key: String, val tab: Int, val at: Int)

    var tab by mutableIntStateOf(-1)
    /** which ticket of each pile is on top */
    val pos = List(4) { Glide() }
    /** whether the small posters lie under each pile, 0 to 1: one ticket by itself has none */
    val rows = List(4) { Glide() }
    /** Where that row is while it goes its own way: under a finger, and until the large ticket has caught up. */
    val roll = Glide(); var rolling by mutableStateOf(false)
    fun along(i: Int) = if (rolling && i == tab) roll.value else pos[i].value
    private fun settle() { if (!roll.moving && !pos[tab].moving) rolling = false }
    /** The row glides to this ticket, and the large one follows. */
    fun roll(i: Int, velocity: Float = 0f) { if (!rolling) { roll.value = pos[tab].value; rolling = true }; roll.to(scope, i.toFloat(), SLIDE, velocity) { settle() }; if (i.toFloat() != pos[tab].value || pos[tab].moving) go(i) { settle() } }
    val busy get() = pos.any { it.moving } || rolling || zoom.moving || turn.moving || deal.moving || slide.moving || fall.moving
    /** 0: one large ticket. 1: all of them. */
    val zoom = Glide()
    var held by mutableStateOf<Held?>(null)
    /** 0: the poster, 1: the paper pulled up over it */
    val turn = Glide(); val turned by derivedStateOf { turn.value > 0f }
    val tear = Glide(); val fall = Glide(); val press = Glide(); val punch = Glide(1f)
    var hole by mutableIntStateOf(0)
    /** the paper coming in from below: when the screen opens, and once the old one is torn off */
    val deal = Glide()
    /** the film of a marathon that is large; it changes places with the one before it */
    val picks = mutableStateMapOf<String, Int>(); val pick = Glide(1f); var pickWas by mutableIntStateOf(-1)
    /** the pile that was there before slides away under the new one */
    data class Ghost(val card: Card?, val up: Float, val tab: Int)
    var ghost by mutableStateOf<Ghost?>(null); val slide = Glide(1f)
    /** something with its own upper edge lies over everything: whether the clock has to be dark there */
    var above by mutableStateOf<Boolean?>(null)
    /** the overview has been put together: not needed for the first picture */
    var ready by mutableStateOf(false)
    var best by mutableStateOf(false)
    var sheet by mutableStateOf(Sheet(Box.EMPTY, false))
    var piles by mutableStateOf<List<List<Card>>>(List(4) { emptyList() })
    /** the way the pile came in: from the right (1) or the left (-1); 0: it was simply there */
    var way by mutableIntStateOf(0)

    val pile get() = piles.getOrElse(tab) { emptyList() }
    val index by derivedStateOf { if (tab < 0) 0 else pos[tab].value.roundToInt().coerceIn(0, (pile.size - 1).coerceAtLeast(0)) }
    val card: Card? get() = pile.getOrNull(index)
    /** one large ticket is there, at least partly */
    val near by derivedStateOf { zoom.value < 1f || zoom.moving }
    val far by derivedStateOf { zoom.value > 0f || zoom.moving }

    /** Puts this ticket on top of its pile. */
    fun focus(k: Card): Boolean {
        for (i in 0..3) { val n = piles[i].indexOfFirst { p -> p.key == k.key || p.strip.any { it.key == k.key } }; if (n >= 0) { way = 0; rolling = false; if (held?.tab != i) held = null; tab = i; pos[i].value = n.toFloat(); return true } }
        return false
    }

    /** The upper left corner of a small ticket on the screen, if the overview has laid it out. */
    fun place(k: Card, p: Plan): Offset? {
        val s = sheet.spot(k) ?: return null; val i = grid.layoutInfo.visibleItemsInfo.find { it.key == s.row } ?: return null
        return Offset(p.side + s.col * (p.cell + p.gap), i.offset - grid.layoutInfo.viewportStartOffset.toFloat())
    }

    /** Lets the overview lie so that [k] is about where the large ticket is. */
    fun line(k: Card, p: Plan) {
        if (!ready || place(k, p)?.let { it.y in p.head + 40 * p.d..p.barTop - p.cellHigh } == true) return
        val s = sheet.spot(k) ?: return
        grid.requestScrollToItem(s.item, -(p.high * .42f - p.cellHigh / 2 + grid.layoutInfo.viewportStartOffset).roundToInt())
    }

    /** The small ticket nearest to [at]. */
    fun near(at: Offset, p: Plan): Card? = grid.layoutInfo.visibleItemsInfo.flatMap { i -> (sheet.lines.getOrNull(i.index) as? Row3)?.cards.orEmpty() }
        .minByOrNull { k -> place(k, p)?.let { (it + Offset(p.cell / 2f, p.cellHigh / 2) - at).getDistance() } ?: Float.MAX_VALUE }

    /** Another pile, from the side its name is on. */
    fun pick(i: Int) {
        if (i == tab) return
        way = if (i > tab) 1 else -1; if (zoom.value == 0f && tab >= 0) { ghost = Ghost(card, turn.value.coerceIn(0f, 1f), tab); slide.value = 0f; slide.to(scope, 1f, PAGE) { ghost = null } }
        held = null; rolling = false; turn.value = 0f; tear.value = 0f; fall.value = 0f; tab = i
    }
    fun film(k: Card) = picks[k.key]?.coerceIn(k.strip.indices) ?: k.strip.lastIndex
    fun choose(k: Card, i: Int) { val was = film(k); if (i == was) return; pickWas = was; picks[k.key] = i; pick.value = 0f; pick.to(scope, 1f, tween(260)) }
    /** To a ticket of this pile: near ones glide by, far ones are skipped. */
    fun go(i: Int, done: () -> Unit = {}) { val q = pos[tab]; if (abs(q.value - i) > 4) q.value = if (i > q.value) i - 3f else i + 3f; q.to(scope, i.toFloat(), SLIDE, done = done) }
    fun jump(line: Int) { scope.launch { grid.animateScrollToItem(line) } }

    fun open(k: Card) { if (!focus(k)) return; close() }
    fun close() = zoom.to(scope, 0f, ZOOM)
    fun spread(p: Plan) { ready = true; card?.let { line(it, p) }; turn.to(scope, 0f, FLIP); zoom.to(scope, 1f, ZOOM) }

    companion object {
        val ZOOM = spring<Float>(dampingRatio = .86f, stiffness = 210f, visibilityThreshold = .0004f)
        val SLIDE = spring<Float>(dampingRatio = .95f, stiffness = 260f, visibilityThreshold = .0006f)
        val FLIP = spring<Float>(dampingRatio = .9f, stiffness = 240f, visibilityThreshold = .0008f)
        val PAGE = spring<Float>(dampingRatio = 1f, stiffness = 260f, visibilityThreshold = .0006f)
        val RISE = spring<Float>(dampingRatio = .86f, stiffness = 170f, visibilityThreshold = .001f)
        val BACK = spring<Float>(dampingRatio = .5f, stiffness = 420f, visibilityThreshold = .001f)
    }
}
