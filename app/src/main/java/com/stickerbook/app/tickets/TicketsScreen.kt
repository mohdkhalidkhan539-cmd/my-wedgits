package com.stickerbook.app.tickets

import android.graphics.Bitmap
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.stickerbook.app.spend.Bg
import com.stickerbook.app.spend.Ink
import com.stickerbook.app.spend.Mut
import com.stickerbook.app.spend.PillKey
import com.stickerbook.app.spend.Rule
import com.stickerbook.app.spend.board
import com.stickerbook.app.spend.mono
import com.stickerbook.app.spend.sans
import com.stickerbook.app.steps.OptionSlider
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.at
import com.stickerbook.app.ui.Buzz
import com.stickerbook.app.ui.Tone
import com.stickerbook.app.ui.rememberBuzz
import com.stickerbook.app.ui.rememberPressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** What the screen asks its owner to do. Everything shows by itself once it's done. */
interface Desk {
    fun play(k: Card)
    /** the stub was pulled off: seen now, or seen already if it just ended in Tonight */
    fun tear(k: Card)
    /** as if the stub was never pulled */
    fun mend(k: Card)
    fun note(id: String, text: String)
    /** another day: of the first time it was seen, or on which it comes out */
    fun day(k: Card)
    fun out(k: Card)
    fun remind(k: Card, on: Boolean)
    fun giveUp(k: Card, yes: Boolean)
    fun hole(show: String, season: Int, episode: Int, on: Boolean)
    fun shown(show: String)
    fun takeAway(show: String)
    fun film(id: String)
    /** where [id] stands among its kind; no [order]: the question was skipped */
    fun compared(id: String, kind: String, order: List<String>?)
    suspend fun search(q: String): List<Found>?
    suspend fun about(f: Found): Known?
    /** the key of its new ticket */
    suspend fun add(k: Known, seen: Boolean): String?
}

private val TABS = listOf("NOW", "NEXT", "SEASONS", "SEEN")
internal val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
internal val Knob: Color get() = Color(Pal.of(!Tone.light).knob)
internal val Track: Color get() = Color(Pal.of(!Tone.light).at(TodoArt.hourNow()).track)
private val Drop = CubicBezierEasing(.45f, 0f, .9f, .6f)
/** without its stub */
private val GONE = Moves(tear = 1f, fall = 1f)
private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
private fun smooth(t: Float) = t * t * (3 - 2 * t)

@Composable
internal fun rememberDeck(): Deck { val scope = rememberCoroutineScope(); val grid = rememberLazyListState(); return remember { Deck(scope, grid) } }

/** One large ticket on its pile; pinched together, all of them. [asked]: the sticker of a ticket to open. */
@Composable
fun TicketsScreen(box: com.stickerbook.app.tickets.Box, ready: Boolean, kept: Kept, films: List<Ticket>, desk: Desk, asked: String? = null, deck: Deck = rememberDeck(), onAsked: () -> Unit = {}) {
    val scope = deck.scope; val buzz = rememberBuzz(); val c = LocalContext.current
    var adding by remember { mutableStateOf(false) }
    var comparing by remember { mutableStateOf<String?>(null) }
    var undo by remember { mutableStateOf<Card?>(null) }
    var fresh by remember { mutableStateOf<String?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize().board()) {
        val d = LocalDensity.current; val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(); val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val p = remember(constraints, top, bottom, d.density) { with(d) { Plan(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), top.toPx(), bottom.toPx(), density) } }
        // the piles, with the ticket whose stub was just pulled off still where it was; the one on top stays on top
        val piles = remember(box, deck.held) {
            val h = deck.held; val next = box.piles.mapIndexed { i, l -> if (h == null || h.tab != i) l else box.film(h.key)?.let { k -> l.filter { it.key != k.key }.toMutableList().apply { add(min(h.at, size), k) } } ?: l }
            if (deck.tab >= 0) for (i in 0..3) { val was = deck.piles[i]; val on = deck.pos[i]; val k = was.getOrNull(on.value.roundToInt()) ?: continue; val at = next[i].indexOfFirst { it.key == k.key }; if (at >= 0 && at.toFloat() != on.value && !on.moving) on.value = at.toFloat() else if (on.value > next[i].size - 1) on.value = (next[i].size - 1f).coerceAtLeast(0f) }
            deck.piles = next; next
        }
        remember(box, deck.best) { Sheet(box, deck.best).also { deck.sheet = it } }
        if (deck.tab < 0 && ready) deck.tab = box.first
        LaunchedEffect(ready) { if (ready) { deck.deal.to(scope, 1f, tween(760, easing = LinearEasing)); delay(900); deck.ready = true } }
        LaunchedEffect(asked, box) { if (asked != null && ready) box.all.find { k -> k.id == asked || k.strip.any { it.id == asked } }?.let { deck.turn.value = 0f; deck.focus(it); deck.zoom.value = 0f; onAsked() } }
        // a new ticket is dealt onto its pile as soon as it's there
        LaunchedEffect(fresh, box) { fresh?.let { k -> box.film(k) }?.let { k -> fresh = null; deck.turn.value = 0f; deck.focus(k); deck.zoom.value = 0f; deck.deal.value = 0f; buzz(Buzz.Thud); deck.deal.to(scope, 1f, tween(760, easing = LinearEasing)) } }
        // while nothing moves, the overview gets into place behind the large ticket and its small tickets are drawn
        LaunchedEffect(deck, p) { snapshotFlow { Triple(deck.card?.key, deck.zoom.value == 0f && !deck.pos[deck.tab.coerceAtLeast(0)].moving, deck.ready) }.collect { (_, still, on) -> if (still && on) deck.card?.let { deck.line(it, p) } } }
        val round by Posters.round.collectAsState()
        LaunchedEffect(box, round, deck.ready) { if (deck.ready) for (k in box.all) { Small.make(c, k, p.cell); yield() } }

        Box(Modifier.fillMaxSize().pinch(deck, p, { !adding && comparing == null }, buzz)) {
        if (deck.ready) Overview(deck, p, buzz)
        if (deck.near && deck.tab >= 0) key(deck.tab) { Stack(piles[deck.tab], deck.tab, deck, p, desk, buzz, { undo = it }) { comparing = it } }
        }
        Header(deck, p, box, ready)
        Bar(deck, p, buzz) { adding = true }

        BackHandler(deck.zoom.value > .5f && !adding) { deck.near(Offset(p.wide / 2, p.high * .45f), p).let { k -> deck.card?.takeIf { deck.place(it, p) != null } ?: k }?.let(deck::open) ?: deck.close() }
        BackHandler(deck.turned) { deck.turn.to(scope, 0f, Deck.FLIP) }

        LaunchedEffect(undo) { if (undo != null) { delay(5000); undo = null } }
        var last by remember { mutableStateOf(undo) }; if (undo != null) last = undo
        AnimatedVisibility(undo != null, Modifier.align(Alignment.TopCenter).offset { IntOffset(0, (p.head - 46 * p.d).toInt()) }.zIndex(5f), enter = fadeIn(tween(200)) + slideInVertically(spring(.7f, 400f)) { -it }, exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { -it }) {
            PillKey("SEEN TODAY · UNDO", Modifier.width(210.dp), high = 42.dp) { buzz(Buzz.Tap); last?.let(desk::mend); deck.held = null; undo = null }
        }
        // is it better than the ones like it?
        val compare = remember(comparing) { comparing?.takeIf { it !in kept.asked }?.let { id -> Better.kind(id, films)?.let { kind -> id to kind } } }
        AnimatedVisibility(compare != null, enter = fadeIn(tween(260)), exit = fadeOut(tween(220))) {
            var was by remember { mutableStateOf(compare) }; if (compare != null) was = compare
            was?.let { (id, kind) -> Compare(id, kind, films, kept, p) { order -> desk.compared(id, kind, order); comparing = null } }
        }
        AddTicket(adding, p, desk, { adding = false }) { key -> adding = false; fresh = key }
    }
}


@Composable
private fun Header(deck: Deck, p: Plan, box: com.stickerbook.app.tickets.Box, ready: Boolean) {
    val bg = Bg; val h = with(LocalDensity.current) { p.head.toDp() }
    // in the overview the tickets slide away under it
    Box(Modifier.fillMaxWidth().height(h + 22.dp).zIndex(2f).drawBehind { val a = part(deck.zoom.value, .04f, .34f); if (a > 0) drawRect(Brush.verticalGradient(.72f to bg, 1f to bg.copy(alpha = 0f)), alpha = a) }) {
        Row(Modifier.align(Alignment.TopStart).padding(top = h - 52.dp).fillMaxWidth().height(52.dp).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Tickets", style = sans(22f, Ink, FontWeight.SemiBold, -.015f), modifier = Modifier.weight(1f))
            if (ready) Box(contentAlignment = Alignment.CenterEnd) {
                val one by remember { derivedStateOf { if (deck.pile.isEmpty()) "" else "${deck.index + 1} / ${deck.pile.size}" } }
                Text(one, style = mono(10.5f, Mut), modifier = Modifier.graphicsLayer { alpha = 1 - part(deck.zoom.value, 0f, .4f) }.testTag("count"))
                val n = box.all.size; Text("$n ${if (n == 1) "TICKET" else "TICKETS"}", style = mono(10.5f, Mut), modifier = Modifier.graphicsLayer { alpha = part(deck.zoom.value, .6f, 1f) })
            }
        }
    }
}

/** NOW, NEXT, SEASONS and SEEN; in the overview it follows along and jumps there. */
@Composable
private fun Bar(deck: Deck, p: Plan, buzz: (Buzz) -> Unit, onAdd: () -> Unit) {
    val d = LocalDensity.current; val y = with(d) { p.barTop.toDp() }; val bg = Bg
    Box(Modifier.offset(y = y - 40.dp).fillMaxWidth().height(400.dp).zIndex(2f).drawBehind { val a = part(deck.zoom.value, .04f, .34f); if (a > 0) drawRect(Brush.verticalGradient(0f to bg.copy(alpha = 0f), 62.dp.toPx() / size.height to bg), alpha = a) })
    Row(Modifier.offset(y = y).fillMaxWidth().padding(horizontal = 20.dp).height(52.dp).zIndex(2f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val lit by remember { derivedStateOf { if (deck.zoom.value > .6f) deck.grid.layoutInfo.let { i -> i.visibleItemsInfo.firstOrNull { it.offset + it.size > 90 * p.d }?.let { deck.sheet.lines.getOrNull(it.index)?.tab } } ?: deck.tab else deck.tab.coerceAtLeast(0) } }
        BoxWithConstraints(Modifier.weight(1f).height(52.dp).shadow(1.dp, CircleShape).background(Track, CircleShape)) {
            val room = maxWidth - 8.dp; val share = floatArrayOf(62f, 67f, 98f, 70f).let { s -> s.map { it / s.sum() } }
            val l by animateFloatAsState(share.take(lit).sum(), spring(.8f, 420f), label = "knob"); val w by animateFloatAsState(share[lit], spring(.8f, 420f), label = "knobWidth")
            Box(Modifier.offset { IntOffset((4.dp + room * l).roundToPx(), 4.dp.roundToPx()) }.size(room * w, 44.dp).shadow(2.dp, CircleShape).background(Knob, CircleShape))
            Row(Modifier.padding(horizontal = 4.dp)) {
                TABS.forEachIndexed { i, t ->
                    Box(Modifier.width(room * share[i]).height(52.dp).clickable(remember { MutableInteractionSource() }, null) {
                        buzz(Buzz.Tick)
                        if (deck.zoom.value > .6f) { val at = deck.sheet.lines.indexOfFirst { it.tab == i }; if (at >= 0) deck.jump(at) else { deck.pick(i); deck.close() } }
                        else if (i == deck.tab) deck.pos[i].to(deck.scope, 0f, Deck.SLIDE) else deck.pick(i)
                    }.semantics { role = Role.Tab; selected = i == lit }.testTag("tab$i"), contentAlignment = Alignment.Center) { Text(t, style = mono(10.5f, if (i == lit) Ink else Mut, .06f), maxLines = 1, softWrap = false) }
                }
            }
        }
        val src = remember { MutableInteractionSource() }; val ink = Ink; val on = Bg
        Box(rememberPressScale(src).size(52.dp).shadow(3.dp, CircleShape).background(ink, CircleShape).clickable(src, null) { buzz(Buzz.Tap); onAdd() }.semantics { contentDescription = "Add a ticket"; role = Role.Button }.testTag("add").drawBehind {
            val r = 9.dp.toPx(); val s = 2.6.dp.toPx(); drawLine(on, center - Offset(r, 0f), center + Offset(r, 0f), s, StrokeCap.Round); drawLine(on, center - Offset(0f, r), center + Offset(0f, r), s, StrokeCap.Round)
        })
    }
}

/** The posters of [k], as large as [px] needs; at once whatever is at hand. */
@Composable
internal fun posters(k: Card, px: Int): List<Bitmap?> {
    val c = LocalContext.current; val ids = Posters.of(k); val round by Posters.round.collectAsState()
    val l by produceState(ids.map(Posters::now), ids, px, round) { value = ids.map(Posters::now); if (ids.any { !Posters.has(it, px) }) value = withContext(Dispatchers.IO) { ids.map { Posters.load(c, it, px) } } }
    return if (l.size == ids.size) l else ids.map(Posters::now)
}

@Composable
private fun Stack(cards: List<Card>, tab: Int, deck: Deck, p: Plan, desk: Desk, buzz: (Buzz) -> Unit, onUndo: (Card) -> Unit, onCompare: (String) -> Unit) {
    val pos = deck.pos[tab]; val d = LocalDensity.current; val scope = deck.scope
    val first by remember { derivedStateOf { floor(pos.value + .001f).toInt().coerceAtLeast(0) } }
    val list by rememberUpdatedState(cards)
    // the pile comes in from the side of its name
    val come = remember { Animatable(if (deck.way == 0) 1f else 0f) }; val way = remember { deck.way }
    LaunchedEffect(Unit) { come.animateTo(1f, spring(.82f, 320f)) }
    // a stub that hangs on its last corner after the film ended gives a little tug now and then
    LaunchedEffect(cards.getOrNull(first)?.key, cards.getOrNull(first)?.look) {
        deck.hole = 0; deck.punch.value = 1f
        while (cards.getOrNull(first)?.look == Look.DONE) { delay(1700); if (deck.tear.value == 0f && deck.fall.value == 0f && deck.zoom.value == 0f) deck.tear.to(scope, .16f, tween(170)) { deck.tear.to(scope, 0f, Deck.BACK) }; delay(1500) }
    }
    // episodes seen in Tonight since the last look are punched before your eyes
    var veil by remember { mutableStateOf<Set<Int>>(emptySet()) }; val top = cards.getOrNull(first)?.pass; val fresh = top?.fresh.orEmpty()
    val hide = if (fresh.isNotEmpty() && veil.isEmpty()) fresh else veil
    LaunchedEffect(cards.getOrNull(first)?.key, fresh) {
        if (fresh.isEmpty()) { veil = emptySet(); return@LaunchedEffect }
        veil = fresh; delay(650)
        for (e in fresh.sorted().takeLast(12)) { veil = veil.filter { it > e }.toSet() + 0; deck.hole = e; deck.punch.value = 0f; buzz(Buzz.Tap); deck.punch.to(scope, 1f, tween(620, easing = LinearEasing)); delay(300) }
        delay(500); veil = emptySet(); deck.hole = 0; top?.let { desk.shown(it.show) }
    }

    fun tear(k: Card) {
        buzz(Buzz.Thud); deck.tear.to(scope, 1f, tween(70))
        deck.fall.to(scope, 1f, tween(430, easing = Drop)) {
            deck.held = Deck.Held(k.key, tab, cards.indexOfFirst { it.key == k.key }.coerceAtLeast(0)); desk.tear(k); deck.tear.value = 0f; if (k.look != Look.DONE) onUndo(k)
        }
    }
    // once a film's stub is off, and its evening has been read: is it better than the ones like it?
    val held = deck.held?.takeIf { it.tab == tab }?.let { h -> cards.find { it.key == h.key } }
    LaunchedEffect(held?.key, held?.look) { if (held != null) { if (held.look != Look.SEEN) delay(3000); deck.fall.value = 0f; if (held.look == Look.SEEN) { delay(1500); if (held.id.isNotEmpty() && deck.held?.key == held.key && !deck.turned && deck.zoom.value == 0f) onCompare(held.id) } } }
    LaunchedEffect(pos) { snapshotFlow { pos.moving to deck.index }.collect { (moving, i) -> if (!moving) deck.held?.let { h -> if (h.tab == tab && cards.indexOfFirst { it.key == h.key }.let { it >= 0 && it != i }) deck.held = null } } }

    val finger = Modifier.pointerInput(p, tab) {
        awaitEachGesture {
            val down = awaitFirstDown(); if (deck.zoom.value > .02f || deck.turned || deck.fall.value > 0f) return@awaitEachGesture
            val k = list.getOrNull(pos.value.roundToInt()) ?: return@awaitEachGesture
            val x = (down.position.x - p.x) / p.u; val y = (down.position.y - p.y) / p.u; val slop = viewConfiguration.touchSlop
            val key = if (k.look == Look.PASS) k.play != null && dist(x, y, Face.W - 46, 462f) < 40 else Face.playable(k) && dist(x, y, Face.W - 46, Face.CUT - 48) < 42
            val stub = y in Face.CUT - 26..Face.H + 30 && (k.look == Look.DONE || k.look == Look.WAITING || k.look == Look.HALF)
            if (key) { deck.press.to(scope, 1f, spring(.75f, 1100f)); buzz(Buzz.Tap) }
            var mode = 0; val start = pos.value; val track = VelocityTracker(); track.addPosition(down.uptimeMillis, down.position); var ticks = 0; var far = Offset.Zero
            while (true) {
                val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id }
                if (c == null || c.isConsumed || e.changes.size > 1) { mode = -1; break } // two fingers: that's for the overview
                track.addPosition(c.uptimeMillis, c.position); far = c.position - down.position
                if (!c.pressed) break
                if (mode == 0 && far.getDistance() > slop) { mode = if (abs(far.x) > abs(far.y)) 1 else if (far.y > 0 && stub) 2 else 3; if (mode == 2) buzz(Buzz.Lift); deck.press.to(scope, 0f, spring(.75f, 1100f)) }
                if (mode == 1) { var q = start - (far.x - slop * (if (far.x > 0) 1 else -1)) / (p.wide * 1.12f); val end = (list.size - 1).toFloat(); if (q < 0) q *= .3f else if (q > end) q = end + (q - end) * .3f; pos.value = q; c.consume() }
                if (mode == 2) { val pull = ((far.y - slop) / (120 * p.u)).coerceIn(0f, 1f); deck.tear.value = pull; val n = (pull * 9).toInt(); if (n != ticks) { ticks = n; buzz(Buzz.Tick) }; c.consume() }
            }
            if (key) deck.press.to(scope, 0f, spring(.75f, 1100f))
            val v = track.calculateVelocity()
            when (mode) {
                0 -> when {
                    key -> desk.play(k)
                    k.look == Look.ADVANCE && y > Face.CUT && x > Face.W * .55f -> { buzz(Buzz.Tick); desk.out(k) }
                    k.look == Look.PASS && hit(k, x, y) != null -> hit(k, x, y)!!.let { e -> val on = e !in k.pass!!.holes; buzz(if (on) Buzz.Tap else Buzz.Tick); deck.hole = e; deck.punch.value = if (on) 0f else 1f; if (on) deck.punch.to(scope, 1f, tween(720, easing = LinearEasing)) { deck.hole = 0 } else deck.hole = 0; desk.hole(k.pass.show, k.pass.season, e, on) }
                    x in 0f..Face.W && y in 0f..Face.high(k) + 70 -> { buzz(Buzz.Lift); deck.turn.to(scope, 1f, Deck.FLIP) }
                }
                1 -> { val speed = -v.x / (p.wide * 1.12f); val to = (if (abs(speed) > .55f) (if (speed > 0) floor(pos.value) + 1 else kotlin.math.ceil(pos.value) - 1) else pos.value.roundToInt().toFloat()).coerceIn(start.roundToInt() - 1f, start.roundToInt() + 1f).coerceIn(0f, (list.size - 1).toFloat()); if (to != start) buzz(Buzz.Tick); pos.to(scope, to, Deck.SLIDE, speed) }
                2 -> if (deck.tear.value > .6f || (deck.tear.value > .25f && v.y > 900 * p.d)) tear(k) else deck.tear.to(scope, 0f, Deck.BACK)
                else -> { if (pos.value != pos.value.roundToInt().toFloat()) pos.to(scope, pos.value.roundToInt().toFloat().coerceIn(0f, (list.size - 1f).coerceAtLeast(0f)), Deck.SLIDE); if (deck.tear.value > 0f) deck.tear.to(scope, 0f, Deck.BACK) }
            }
        }
    }
    val low = with(d) { (p.thumbs - 6 * p.d).toDp() }
    val front = cards.getOrNull(first)
    Box(Modifier.fillMaxSize().graphicsLayer { translationX = (1 - come.value) * way * size.width * .5f; alpha = part(come.value, 0f, .7f) }) {
        Box(Modifier.fillMaxWidth().height(low).then(finger).testTag("pile").semantics {
            val k = cards.getOrNull(deck.index); contentDescription = if (k == null) "No tickets" else spoken(k); onClick("Turn over") { deck.turn.to(scope, if (deck.turned) 0f else 1f, Deck.FLIP); true }
        })
        if (cards.isEmpty()) Nothing(tab, p, deck)
        for (i in min(first + 3, cards.size - 1) downTo first) key(cards[i].key) { One(cards[i], i, pos, deck, p, if (i == first) hide else emptySet(), front?.let { Face.high(it) < Face.H } == true && i > first) { onUp -> Back(cards[i], p, desk, buzz, onUp) } }
        if (cards.size > 1) Tiny(cards, pos, deck, p, buzz)
    }
}

private fun dist(x: Float, y: Float, a: Float, b: Float) = kotlin.math.hypot(x - a, y - b)
/** The hole under a finger. */
private fun hit(k: Card, x: Float, y: Float): Int? { val s = k.pass ?: return null; val (at, r) = Face.holes(s.size, 0f); val i = at.indices.minByOrNull { dist(x, y, at[it].first, at[it].second) } ?: return null; return (s.from + i).takeIf { dist(x, y, at[i].first, at[i].second) < r * 1.45f } }
internal fun spoken(k: Card) = k.title + when (k.look) {
    Look.WAITING -> ", not used yet"; Look.ADVANCE -> ", comes out in ${k.toGo} days"; Look.HALF -> ", ${k.left} minutes left"; Look.DONE -> ", pull the stub to tear it"; Look.SEEN -> ", ticket ${k.no}"
    Look.PASS -> ", season ${k.pass!!.season}, ${k.pass.holes.size} of ${k.pass.size}"; Look.STRIP -> ", " + k.strip.joinToString { it.title }; Look.LEFT -> ", given up"
}

/** One ticket of the pile, wherever it is: on top, underneath, on its way out, or shrinking into its place in the overview. */
@Composable
private fun One(k: Card, i: Int, pos: Glide, deck: Deck, p: Plan, veil: Set<Int>, alone: Boolean, back: @Composable (() -> Unit) -> Unit) {
    val c = LocalContext.current; val pics = posters(k, p.tw.toInt()); val face = remember { Face(c) }; val d = LocalDensity.current; val bg = Bg.toArgb()
    // whatever changes on a ticket melts into its new look
    var old by remember { mutableStateOf<Card?>(null) }; var now by remember { mutableStateOf(k) }; val melt = remember { Animatable(1f) }
    if (now != k) { if (now.look != k.look || now.title != k.title || now.play != k.play || now.out != k.out) old = now; now = k }
    LaunchedEffect(old) { if (old != null) { melt.snapTo(0f); melt.animateTo(1f, tween(300)); old = null } }
    val lone by animateFloatAsState(if (alone) 1f else 0f, tween(220), label = "alone")
    val w = p.tw + 2 * p.pad; val h = Face.H * p.u + 2 * p.pad; val mid = (p.pad + 253 * p.u) / h
    fun front() = deck.index == i
    Box(Modifier.requiredSize(with(d) { w.toDp() }, with(d) { h.toDp() }).graphicsLayer {
        val z = deck.zoom.value; val x0 = p.x - p.pad; val y0 = p.y - p.pad; transformOrigin = TransformOrigin(.5f, mid); cameraDistance = 15f
        val over = min(pos.value, 0f); val q = i - max(pos.value, 0f); val deep = q.coerceIn(0f, 3f)
        // on the pile: each one underneath a little smaller and higher; leaving to the left with a turn
        var s = (Face.W - 24 * deep) / Face.W; var tc = p.y - 11 * p.u * deep; var tx = 0f; var turn = 0f; var a = if (q > 2) 3 - q else 1f
        if (q < 0) { tx = q * p.wide * 1.12f; turn = q * 8f; tc -= q * 26 * p.u }
        if (i == 0) { tx -= over * p.wide * 1.12f; turn -= over * 8f }
        if (q > 0) a *= 1 - lone * min(q, 1f)
        // dealt from below when the screen opens
        val deal = deck.deal.value; if (deal < 1f) { val e = 1 - (1 - part(deal, .1f * (2 - deep.coerceAtMost(2f)), .7f + .1f * (3 - deep))).let { it * it * it }; tc += (1 - e) * p.high * .9f; turn += (1 - e) * (if (i % 2 == 0) -9f else 11f) }
        if (z != 0f) {
            // the overview is a board seen from closer by: this ticket keeps to the fingers, the ones under it slide out to their places
            val hero = deck.card; val hw = p.width(z); val m = p.mix(z); val g = hw / p.cell; val c0 = hero?.let { deck.place(it, p) }; val me = deck.place(k, p)
            if (c0 != null && me != null) {
                val hx = Face.lerp(p.wide / 2, c0.x + p.cell / 2f, m); val hy = Face.lerp(p.y, c0.y, m); val e = if (hero.key == k.key) 1f else smooth(part(z, 0f, .7f)); val tilt = (deck.sheet.spot(k)?.tilt ?: 0f) * m
                val ex = hx + g * (me.x - c0.x); val ey = hy + g * (me.y - c0.y)
                s = Face.lerp(s, hw / p.tw, e); tx = Face.lerp(tx, ex - p.wide / 2, e); tc = Face.lerp(tc, ey, e); turn = Face.lerp(turn, tilt, e)
                // it leans around its own middle, not around that of the large ticket
                val v = (Face.SH / 2 - 253) * p.u * s * m; val r = tilt * PI.toFloat() / 180; tx += v * sin(r); tc += v * (1 - cos(r))
                a = max(a, smooth(part(z, 0f, .3f)) * (if (q < 3.01f && q >= 0) 1f else 0f)); if (q > 0 && lone > 0) a = max(a, part(z, .1f, .5f))
            } else { a *= 1 - part(z, .05f, .5f); s *= hw / p.tw }
        }
        val t = if (front()) deck.turn.value else 0f
        if (t > 0f) { s *= 1 + .05f * sin(PI.toFloat() * t.coerceIn(0f, 1f)); rotationY = t * 180; if (t > .5f) a = 0f }
        scaleX = s; scaleY = s; rotationZ = turn; alpha = a.coerceIn(0f, 1f)
        translationX = x0 + tx; translationY = y0 + (tc - p.y) + (s - 1) * 253 * p.u
    }.drawBehind {
        face.board = bg; val z = deck.zoom.value; val m = p.mix(z)
        val mv = if (front()) Moves(deck.tear.value, deck.fall.value, deck.press.value, deck.hole, deck.punch.value, veil) else if (veil.isEmpty()) Moves.NONE else Moves(veil = veil)
        drawIntoCanvas { cv ->
            val n = cv.nativeCanvas; n.save(); n.translate(p.pad, p.pad); val o = old
            // the lower half of a ticket underneath stays out of the gap of a torn one, until the one on top moves away
            val low = if (i - pos.value <= 0) 1f else max(part(1 - (i - pos.value), 0f, .1f), max(part(z, 0f, .12f), part(deck.turn.value, 0f, .12f)))
            if (low < 1f) {
                val y = (Face.CUT - 16) * p.u; val full = Face.H * p.u + p.pad
                if (low > 0f) { val l = n.saveLayerAlpha(-p.pad, y, p.tw + p.pad, full, (low * 255).toInt()); n.clipRect(-p.pad, y, p.tw + p.pad, full); face.draw(n, k, p.tw, m, pics, mv); n.restoreToCount(l) }
                n.clipRect(-p.pad, -p.pad, p.tw + p.pad, y)
            }
            if (o != null && melt.value < 1f) { face.draw(n, o, p.tw, m, pics, if (k.look == Look.SEEN || k.look == Look.LEFT) GONE else Moves.NONE); val l = n.saveLayerAlpha(-p.pad, -p.pad, p.tw + p.pad, Face.H * p.u + p.pad, (melt.value * 255).toInt()); face.draw(n, k, p.tw, m, pics, mv); n.restoreToCount(l) }
            else face.draw(n, k, p.tw, m, pics, mv)
            n.restore()
        }
    })
    Below(k, i, pos, deck, p)
    // its other side
    val turned by remember(i) { derivedStateOf { deck.turned && front() } }
    val keys = WindowInsets.ime
    if (turned) Box(Modifier.graphicsLayer {
        val t = deck.turn.value; val lift = (p.y + Face.H * p.u + 14 * p.d - (p.high - keys.getBottom(this))).coerceIn(0f, p.y + 60 * p.u) // what is being written stays above the keyboard
        transformOrigin = TransformOrigin(.5f, .5f); cameraDistance = 15f; rotationY = (t - 1) * 180; val s = 1 + .05f * sin(PI.toFloat() * t.coerceIn(0f, 1f)); scaleX = s; scaleY = s
        alpha = if (t > .5f && deck.zoom.value < .5f) 1f else 0f; translationX = p.x; translationY = p.y - lift
    }.requiredSize(with(d) { p.tw.toDp() }, with(d) { (Face.H * p.u).toDp() })) { back { deck.turn.to(deck.scope, 0f, Deck.FLIP) } }
}

/** The evening of a seen ticket, under it. */
@Composable
private fun Below(k: Card, i: Int, pos: Glide, deck: Deck, p: Plan) {
    if (k.look != Look.SEEN && k.look != Look.STRIP && k.look != Look.LEFT) return
    val d = LocalDensity.current; val come = remember(k.key) { Animatable(if (deck.held?.key == k.key) 0f else 1f) }
    LaunchedEffect(k.key) { come.animateTo(1f, tween(420, delayMillis = 60, easing = FastOutSlowInEasing)) }
    Column(Modifier.graphicsLayer {
        val q = i - pos.value; alpha = (1 - abs(q) * 1.9f).coerceIn(0f, 1f) * come.value * (1 - part(deck.zoom.value, 0f, .22f)) * (1 - part(deck.turn.value, 0f, .4f)) * part(deck.deal.value, .7f, 1f)
        translationX = p.x + q * 90 * p.u; translationY = p.y + Face.high(k) * p.u + 20 * p.u + (1 - come.value) * 14 * p.u
    }.width(with(d) { p.tw.toDp() }).padding(horizontal = 2.dp)) {
        Text(k.day?.format(DATE) ?: if (k.look == Look.LEFT) "You gave up on it" else "", style = sans(20f, Ink, FontWeight.SemiBold, -.015f), maxLines = 1)
        val r = k.run
        Row(Modifier.fillMaxWidth().padding(top = 5.dp)) {
            val l = when { k.look == Look.STRIP -> "${k.strip.size} MOVIES · ${spell(k.minutes)}"; k.look == Look.LEFT -> ""; r == null -> length(k.minutes) ?: ""; r.sittings.size > 1 -> "OVER ${r.sittings.size} NIGHTS"; else -> "${Face.clock(r.start)} – ${Face.clock(r.end)}" }
            Text(l, style = mono(11f, Mut, .05f), modifier = Modifier.weight(1f), maxLines = 1); if (k.look == Look.SEEN && k.times > 1) Text("${nth(k.times)} TIME", style = mono(11f, Mut, .05f), maxLines = 1)
        }
        if (r != null && k.look == Look.SEEN) Evening(r, Modifier.padding(top = 9.dp).fillMaxWidth().height(6.dp), Ink)
    }
}

internal fun nth(n: Int) = "$n" + when { n % 100 in 11..13 -> "TH"; n % 10 == 1 -> "ST"; n % 10 == 2 -> "ND"; n % 10 == 3 -> "RD"; else -> "TH" }
private fun spell(m: Int) = listOfNotNull((m / 60).takeIf { it > 0 }?.let { "$it HOUR${if (it == 1) "" else "S"}" }, (m % 60).takeIf { it > 0 }?.let { "$it MINUTE${if (it == 1) "" else "S"}" }).joinToString(" ")

/** The evening as a bar, with its breaks. The nights in between are left out. */
@Composable
internal fun Evening(r: Run, modifier: Modifier, ink: Color) = Canvas(modifier) {
    val s = r.sittings; val gap = 5.dp.toPx(); val all = s.sumOf { it.end - it.start }.coerceAtLeast(1).toFloat(); val px = (size.width - gap * (s.size - 1)) / all; var x = 0f; val o = size.height / 2
    s.forEach { n -> val from = n.breaks.fold(n.start to ArrayList<Stretch>()) { (a, l), b -> l += Stretch(a, b.from); b.to to l }.let { (a, l) -> l + Stretch(a, n.end) }
        from.forEach { b -> val l = x + (b.from - n.start) * px; val e = x + (b.to - n.start) * px; drawLine(ink, Offset(l + o, o), Offset(max(e - o, l + o + .1f), o), size.height, StrokeCap.Round) }; x += (n.end - n.start) * px + gap }
}

/** Where a pile will be. */
@Composable
private fun Nothing(tab: Int, p: Plan, deck: Deck) {
    val d = LocalDensity.current; val c = Mut
    val (a, b) = listOf("Nothing half way" to "A movie or show you begin in Tonight\nshows up here.", "Nothing waiting" to "Add a movie, a show or an anime\nwith the + key.", "No season passes" to "Add a show or an anime with the + key,\nor watch one in Tonight.", "Nothing seen yet" to "Tear your first ticket and\nit is kept here.")[tab]
    Box(Modifier.offset { IntOffset(p.x.toInt(), p.y.toInt()) }.size(with(d) { p.tw.toDp() }, with(d) { (Face.H * p.u).toDp() }).graphicsLayer { alpha = 1 - part(deck.zoom.value, 0f, .5f) }.drawBehind {
        drawPath(androidx.compose.ui.graphics.Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, androidx.compose.ui.geometry.CornerRadius(16 * p.u))) }, c.copy(alpha = .5f), style = Stroke(1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))))
        val y = Face.CUT * p.u; drawLine(c.copy(alpha = .4f), Offset(12 * p.u, y), Offset(size.width - 12 * p.u, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())))
    }) { Column(Modifier.align(Alignment.TopCenter).padding(top = with(d) { (150 * p.u).toDp() }), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(a, style = sans(20f, Ink, FontWeight.SemiBold)); Text(b, style = sans(14.5f, Mut), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
    } }
}

/** Everything in this pile, tiny; the one on top stands up. It can be pushed along. */
@Composable
private fun Tiny(cards: List<Card>, pos: Glide, deck: Deck, p: Plan, buzz: (Buzz) -> Unit) {
    val c = LocalContext.current; val face = remember { Face(c) }; val ink = Ink; val step = 54 * p.d; val w = 46 * p.d; val h = 62 * p.d; val list by rememberUpdatedState(cards); val round by Posters.round.collectAsState()
    fun left(at: Float, n: Int): Float { val all = n * step - 8 * p.d; return if (all <= p.wide - 40 * p.d) (p.wide - all) / 2 else (p.wide / 2 - w / 2 - at * step).coerceIn(p.wide - 20 * p.d - all, 20 * p.d) }
    val from by remember { derivedStateOf { ((-left(pos.value, list.size)) / step).toInt() / 4 * 4 } }; val many = (p.wide / step).toInt() + 6
    val pics by produceState(emptyMap<String, Bitmap?>(), cards, from, round) { val near = cards.subList(from.coerceIn(0, cards.size), (from + many).coerceIn(0, cards.size)); value = near.associate { it.poster to Posters.now(it.poster) }; value = withContext(Dispatchers.IO) { near.associate { it.poster to Posters.load(c, it.poster, w.toInt()) } } }
    Canvas(Modifier.offset { IntOffset(0, (p.thumbs - 10 * p.d).toInt()) }.fillMaxWidth().height(90.dp).graphicsLayer { alpha = (1 - part(deck.zoom.value, 0f, .25f)) * part(deck.deal.value, .55f, .95f); translationY = (1 - part(deck.deal.value, .5f, 1f)).let { it * it } * 30.dp.toPx() + part(deck.zoom.value, 0f, .3f) * 20.dp.toPx() }.testTag("tiny").pointerInput(p) {
        awaitEachGesture {
            val down = awaitFirstDown(); if (deck.zoom.value > .02f || deck.turned) return@awaitEachGesture
            val start = pos.value; val track = VelocityTracker(); var moved = false; var seen = start.roundToInt(); val end = (list.size - 1).toFloat(); val wasLeft = left(start, list.size)
            while (true) {
                val c0 = awaitPointerEvent().changes.firstOrNull { it.id == down.id }; if (c0 == null || c0.isConsumed) { moved = true; break }
                track.addPosition(c0.uptimeMillis, c0.position); val dx = c0.position.x - down.position.x
                if (!c0.pressed) break
                if (!moved && abs(dx) > viewConfiguration.touchSlop) moved = true
                if (moved) { pos.value = (start - dx / step).coerceIn(0f, end); pos.value.roundToInt().let { if (it != seen) { seen = it; buzz(Buzz.Tick) } }; c0.consume() }
            }
            if (!moved) { val i = ((down.position.x - wasLeft) / step).toInt(); if (down.position.x >= wasLeft && i in list.indices) { buzz(Buzz.Tick); deck.go(i) } }
            else { val v = -track.calculateVelocity().x / step; pos.to(deck.scope, (pos.value + v * .16f).roundToInt().toFloat().coerceIn(0f, end), Deck.SLIDE, v) }
        }
    }) {
        val l = left(pos.value.coerceIn(0f, (list.size - 1f).coerceAtLeast(0f)), list.size)
        drawIntoCanvas { cv -> val n = cv.nativeCanvas
            for (i in max(0, ((-l) / step).toInt() - 1)..min(list.size - 1, ((p.wide - l) / step).toInt() + 1)) {
                val up = (1 - abs(i - pos.value)).coerceIn(0f, 1f); val x = l + i * step; val y = 10 * p.d + 8 * p.d * (1 - up)
                n.save(); n.translate(x, y); face.tiny(n, list[i], w, h, pics[list[i].poster] ?: Posters.now(list[i].poster), p.d); n.restore()
                if (up > 0) drawLine(ink.copy(alpha = up), Offset(x + w / 2 - 7.5f * p.d * up, 80 * p.d), Offset(x + w / 2 + 7.5f * p.d * up, 80 * p.d), 3 * p.d, StrokeCap.Round)
            }
        }
    }
}

/** The small tickets as pictures: made once, away from the screen, and kept. */
internal object Small {
    private val kept = object : LruCache<String, Bitmap>(80 * 1024) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount / 1024 }
    private val face = ThreadLocal<Face>()
    fun now(k: Card, px: Int): Bitmap? = kept["${k.hashCode()} $px ${Posters.round.value}"]
    suspend fun make(c: android.content.Context, k: Card, px: Int): Bitmap = now(k, px) ?: withContext(Dispatchers.Default) {
        val name = "${k.hashCode()} $px ${Posters.round.value}"
        val f = face.get() ?: Face(c.applicationContext).also(face::set)
        f.small(k, px, Posters.of(k).map { Posters.load(c, it, px) }).also { it.prepareToDraw(); kept.put(name, it) }
    }
}

/** All tickets, three in a row, each in its own state. */
@Composable
private fun Overview(deck: Deck, p: Plan, buzz: (Buzz) -> Unit) {
    val d = LocalDensity.current; val side = with(d) { p.side.toDp() }
    LazyColumn(Modifier.fillMaxSize().graphicsLayer {
        val z = deck.zoom.value; if (z == 0f && !deck.zoom.moving) { alpha = 0f; return@graphicsLayer }
        alpha = smooth(part(z, .06f, .5f)); transformOrigin = TransformOrigin(0f, 0f)
        val hero = deck.card; val c0 = hero?.let { deck.place(it, p) }
        if (z != 1f && c0 != null) { val m = p.mix(z); val g = p.width(z) / p.cell; scaleX = g; scaleY = g; translationX = Face.lerp(p.wide / 2, c0.x + p.cell / 2f, m) - g * (c0.x + p.cell / 2f); translationY = Face.lerp(p.y, c0.y, m) - g * c0.y }
        else if (z != 1f) { val g = Face.lerp(1.3f, 1f, z.coerceIn(0f, 1.2f)); scaleX = g; scaleY = g; translationX = p.wide / 2 * (1 - g); translationY = p.high / 2 * (1 - g) }
    }.testTag("all"), deck.grid, contentPadding = PaddingValues(start = side, end = side, top = with(d) { p.head.toDp() }, bottom = with(d) { (p.high - p.barTop).toDp() } + 24.dp), userScrollEnabled = !deck.near) {
        itemsIndexed(deck.sheet.lines, { _, l -> l.key }, { _, l -> l::class }) { _, l ->
            when (l) {
                is Head -> Row(Modifier.fillMaxWidth().padding(top = if (l.first) 8.dp else 22.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) { Text(l.name, style = sans(17f, if (l.name == "Now") com.stickerbook.app.spend.Red else Ink, FontWeight.SemiBold), modifier = Modifier.weight(1f)); Text(l.words, style = mono(9.5f, Mut)) }
                is Switch -> OptionSlider(listOf("LATEST", "BEST"), if (deck.best) 1 else 0, { buzz(Buzz.Tick); deck.best = it == 1 }, Modifier.padding(top = 26.dp).fillMaxWidth())
                is Row3 -> Row(Modifier.padding(bottom = with(d) { p.rowGap.toDp() }), horizontalArrangement = Arrangement.spacedBy(with(d) { p.gap.toDp() })) { l.cards.forEachIndexed { i, k -> key(k.key) { Cell(k, p, deck, Sheet.tilt(l.at + i), if (l.rank > 0) l.rank + i else 0, buzz) } } }
            }
        }
    }
}

@Composable
private fun Cell(k: Card, p: Plan, deck: Deck, tilt: Float, rank: Int, buzz: (Buzz) -> Unit) {
    val c = LocalContext.current; val d = LocalDensity.current; val round by Posters.round.collectAsState(); val src = remember { MutableInteractionSource() }
    val at = remember(k, p.cell, round) { Small.now(k, p.cell) }; val b by produceState(at, k, p.cell, round) { if (at != null) value = at else value = Small.make(c, k, p.cell) }
    val come by animateFloatAsState(if (b == null) 0f else 1f, tween(if (at == null) 180 else 0), label = "cell")
    Box(rememberPressScale(src, .95f).size(with(d) { p.cell.toDp() }, with(d) { p.cellHigh.toDp() }).graphicsLayer {
        // while it grows or shrinks, the ticket of the pile is drawn instead
        val away = deck.near && deck.pile.let { l -> (deck.index..min(deck.index + 3, l.size - 1)).any { i -> l[i].key == k.key || l[i].strip.any { it.key == k.key } } }
        alpha = if (away) 0f else come; rotationZ = tilt
    }.clickable(src, null) { buzz(Buzz.Lift); deck.open(k) }.semantics { contentDescription = spoken(k) }.drawBehind {
        b?.let { val e = (it.width - p.cell) / 2; drawImage(it.asImageBitmap(), dstOffset = IntOffset(-e, -e), dstSize = IntSize(it.width, it.height)) }
    }) {
        if (rank > 0) Box(Modifier.padding(8.dp).size(22.dp).shadow(2.dp, CircleShape).background(Color(Face.PAPER), CircleShape), contentAlignment = Alignment.Center) { Text("$rank", style = mono(10.5f, Color(0xFF26251F), 0f)) }
    }
}

/** Two fingers move between one ticket and all of them. */
internal fun Modifier.pinch(deck: Deck, p: Plan, on: () -> Boolean, buzz: (Buzz) -> Unit) = pointerInput(p) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var start = 0f; var base = 0f; var live = false; var tried = false; var lastZ = 0f; var lastT = 0L; var speed = 0f
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial); val two = e.changes.filter { it.pressed }
            if (two.size >= 2 && on() && !tried) {
                val far = (two[0].position - two[1].position).getDistance().coerceAtLeast(1f)
                if (start == 0f) { start = far; base = deck.zoom.value; deck.ready = true; if (base < 1f) deck.card?.let { deck.line(it, p) } }
                val z = base - ln(far / start) / p.range
                if (!live && abs(z - base) > .035f) {
                    if (base >= 1f) { if (z > base) { e.changes.forEach { it.consume() }; continue }; deck.near((two[0].position + two[1].position) / 2f, p)?.let(deck::focus) ?: run { tried = true } }
                    if (deck.turn.value > 0f) deck.turn.to(deck.scope, 0f, Deck.FLIP)
                    if (!tried) { live = true; start = far; base = deck.zoom.value; lastZ = base; lastT = two[0].uptimeMillis; buzz(Buzz.Lift) }
                } else if (live) {
                    val r = if (z > 1f) 1 + (z - 1) * .22f else if (z < 0f) z * .16f else z
                    deck.zoom.value = r; val dt = two[0].uptimeMillis - lastT; if (dt > 0) { speed = speed * .55f + (r - lastZ) / dt * 1000 * .45f; lastZ = r; lastT = two[0].uptimeMillis }
                }
                e.changes.forEach { it.consume() }
            } else if (live) {
                live = false; val z = deck.zoom.value; val to = if (abs(speed) > .9f) (if (speed > 0) 1f else 0f) else if (base < .5f) (if (z > .3f) 1f else 0f) else (if (z < .7f) 0f else 1f)
                deck.zoom.to(deck.scope, to, Deck.ZOOM, speed.coerceIn(-6f, 6f)) { }; buzz(Buzz.Drop); tried = true; e.changes.forEach { it.consume() }
            } else if (start != 0f) e.changes.forEach { it.consume() }
            if (e.changes.none { it.pressed }) break
        }
    }
}
