package com.stickerbook.app.tickets

import android.graphics.Bitmap
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.foundation.layout.wrapContentSize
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import com.stickerbook.app.spend.Bg
import com.stickerbook.app.spend.Ink
import com.stickerbook.app.spend.Mut
import com.stickerbook.app.spend.PillKey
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
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What the screen asks its owner to do. Everything shows by itself once it's done. */
interface Desk {
    fun play(k: Card)
    /** the stub was pulled off: seen now, or seen already if it just ended in Tonight */
    fun tear(k: Card)
    /** as if the stub was never pulled */
    fun mend(k: Card)
    fun note(id: String, text: String)
    /** another day: of the first time it was seen (of a show: of its last episode, or its [first]), or on which it comes out */
    fun day(k: Card, first: Boolean = false)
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
    /** Fetches a sharper copy of a poster; true when there is a new one. */
    suspend fun sharpen(file: String): Boolean
    /** Fetches a film's own lettering; true when there is a new one. */
    suspend fun letters(k: Card): Boolean = false
}

private val TABS = listOf("NOW", "NEXT", "SEASONS", "SEEN")
internal val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
internal val Knob: Color get() = Color(Pal.of(!Tone.light).knob)
internal val Track: Color get() = Color(Pal.of(!Tone.light).at(TodoArt.hourNow()).track)
private val Drop = CubicBezierEasing(.45f, 0f, .9f, .6f)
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
    var mended by remember { mutableStateOf<String?>(null) }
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
        LaunchedEffect(ready) { if (ready) { deck.deal.to(scope, 1f, Deck.RISE); delay(900); deck.ready = true } }
        LaunchedEffect(asked, box) { if (asked != null && ready) box.all.find { k -> k.id == asked || k.strip.any { it.id == asked } }?.let { deck.turn.value = 0f; deck.focus(it); deck.zoom.value = 0f; onAsked() } }
        // a new ticket is dealt onto its pile as soon as it's there
        LaunchedEffect(fresh, box) { fresh?.let { k -> box.film(k) }?.let { k -> fresh = null; deck.turn.value = 0f; deck.focus(k); deck.zoom.value = 0f; deck.deal.value = 0f; buzz(Buzz.Thud); deck.deal.to(scope, 1f, Deck.RISE) } }
        // a stub that was put back: its ticket is on top again, as soon as it's there
        LaunchedEffect(mended, box) { val k = mended ?: return@LaunchedEffect; val i = box.piles.getOrNull(deck.tab)?.indexOfFirst { it.key == k } ?: -1; if (i >= 0) { mended = null; deck.held = null; deck.pos[deck.tab].value = i.toFloat() } }
        // while nothing moves, the overview gets into place behind the large ticket and its small tickets are drawn
        LaunchedEffect(deck, p) { snapshotFlow { Triple(deck.card?.key, deck.zoom.value == 0f && !deck.pos[deck.tab.coerceAtLeast(0)].moving, deck.ready) }.collect { (_, still, on) -> if (still && on) deck.card?.let { deck.line(it, p) } } }
        val round by Posters.round.collectAsState()
        val light = Tone.light
        LaunchedEffect(box, round, deck.ready, light) { if (deck.ready) for (k in box.all) { Small.make(c, k, p.cell, !light); yield() } }

        Box(Modifier.fillMaxSize().pinch(deck, p, { !adding && comparing == null }, buzz)) {
        if (deck.ready) Overview(deck, p, buzz)
        deck.ghost?.let { g -> Under(g, deck, p) }
        if (deck.near && deck.tab >= 0) key(deck.tab) { Stack(piles[deck.tab], deck.tab, deck, p, desk, buzz, { undo = it }) { comparing = it } }
        }
        Top(deck, p)
        Clock(deck)
        Bar(deck, p, buzz) { adding = true }

        BackHandler(deck.zoom.value > .5f && !adding) { deck.near(Offset(p.wide / 2, p.high * .45f), p).let { k -> deck.card?.takeIf { deck.place(it, p) != null } ?: k }?.let(deck::open) ?: deck.close() }
        BackHandler(deck.turned) { deck.turn.to(scope, 0f, Deck.FLIP) }

        LaunchedEffect(undo) { if (undo != null) { delay(5000); undo = null } }
        var last by remember { mutableStateOf(undo) }; if (undo != null) last = undo
        AnimatedVisibility(undo != null, Modifier.align(Alignment.TopCenter).offset { IntOffset(0, (p.top + 10 * p.d).toInt()) }.zIndex(5f), enter = fadeIn(tween(200)) + slideInVertically(spring(.7f, 400f)) { -it }, exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { -it }) {
            PillKey(if (last?.whole != null) "ALL SEEN · UNDO" else "SEEN TODAY · UNDO", Modifier.width(210.dp), high = 42.dp) { buzz(Buzz.Tap); last?.let { desk.mend(it); mended = it.key }; undo = null }
        }
        // is it better than the ones like it?
        val compare = remember(comparing) { comparing?.takeIf { it !in kept.asked }?.let { id -> Better.kind(id, films)?.let { kind -> id to kind } } }
        AnimatedVisibility(compare != null, enter = fadeIn(tween(260)), exit = fadeOut(tween(220))) {
            var was by remember { mutableStateOf(compare) }; if (compare != null) was = compare
            was?.let { (id, kind) -> Compare(id, kind, films, kept, p, { deck.above = it }) { order -> desk.compared(id, kind, order); comparing = null } }
        }
        AddTicket(adding, p, desk, { deck.above = it }, { adding = false }) { key -> adding = false; fresh = key }
    }
}


/** In the overview the tickets slide away under the clock. */
@Composable
private fun Top(deck: Deck, p: Plan) {
    val bg = Bg
    Box(Modifier.fillMaxWidth().height(with(LocalDensity.current) { p.head.toDp() } + 12.dp).zIndex(2f).drawBehind { val a = part(deck.zoom.value, .3f, .8f); if (a > 0) drawRect(Brush.verticalGradient(.55f to bg, 1f to bg.copy(alpha = 0f)), alpha = a) })
}

/** The phone's clock is dark on a light poster and light on a dark one. */
@Composable
private fun Clock(deck: Deck) {
    val v = LocalView.current; val round by Posters.round.collectAsState(); val tone = Tone.light
    val k = deck.card; val far by remember { derivedStateOf { deck.zoom.value > .5f } }
    val id = when { k == null -> null; k.look == Look.STRIP -> k.strip[deck.film(k)].poster; else -> k.poster }
    var light by remember { mutableStateOf(tone) }
    LaunchedEffect(id, round, far, tone, deck.above) {
        val over = deck.above
        if (over != null) { light = over; return@LaunchedEffect }
        if (far || id == null) { light = tone; return@LaunchedEffect }
        for (i in 0 until 30) { if (Posters.has(id, 1)) break; delay(50) }
        light = Posters.bright(id)
    }
    LaunchedEffect(light, tone) { (v.context as? android.app.Activity)?.window?.let { WindowCompat.getInsetsController(it, v).isAppearanceLightStatusBars = light } }
}

/** The pile that was there a moment ago. */
@Composable
private fun Under(g: Deck.Ghost, deck: Deck, p: Plan) {
    val c = LocalContext.current; val k = g.card; val face = remember { Face(c) }; val bg = Bg.toArgb(); val dark = !Tone.light; val pics = if (k == null) emptyList() else posters(k, p.tw.toInt()); val way = deck.way
    Box(Modifier.fillMaxSize().graphicsLayer { translationX = -deck.slide.value * way * size.width * .3f }) { Box(Modifier.fillMaxSize().drawBehind {
        if (k != null) { face.row = deck.rows[g.tab].value; face.tall = p.tall; face.bar = p.bar; face.dark = dark; face.board = bg; drawIntoCanvas { face.draw(it.nativeCanvas, k, p.tw, 0f, pics, Moves(up = g.up, pick = deck.picks[k.key] ?: -1)) } }
    }); if (g.up == 0f) OthersRow(deck.piles[g.tab], g.tab, deck, p) }
}

/** NOW, NEXT, SEASONS and SEEN; in the overview it follows along and jumps there. */
@Composable
private fun Bar(deck: Deck, p: Plan, buzz: (Buzz) -> Unit, onAdd: () -> Unit) {
    val d = LocalDensity.current; val y = with(d) { p.barTop.toDp() }; val bg = Bg
    Box(Modifier.offset(y = y - 40.dp).fillMaxWidth().height(400.dp).zIndex(2f).drawBehind { val a = part(deck.zoom.value, .3f, .8f); if (a > 0) drawRect(Brush.verticalGradient(0f to bg.copy(alpha = 0f), 62.dp.toPx() / size.height to bg), alpha = a) })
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
                        else if (i == deck.tab) { deck.rolling = false; deck.pos[i].to(deck.scope, 0f, Deck.SLIDE) } else deck.pick(i)
                    }.semantics { role = Role.Tab; selected = i == lit }.testTag("tab$i"), contentAlignment = Alignment.Center) { Text(t, style = mono(10.5f, if (i == lit) Ink else Mut, .06f), maxLines = 1, softWrap = false) }
                }
            }
        }
        val src = remember { MutableInteractionSource() }; val ink = Ink; val on = Color(Face.paper(!Tone.light))
        Box(rememberPressScale(src).size(52.dp).shadow(3.dp, CircleShape).background(ink, CircleShape).clickable(src, null) { buzz(Buzz.Tap); onAdd() }.semantics { contentDescription = "Add a ticket"; role = Role.Button }.testTag("add").drawBehind {
            val r = 9.dp.toPx(); val s = 2.6.dp.toPx(); drawLine(on, center - Offset(r, 0f), center + Offset(r, 0f), s, StrokeCap.Round); drawLine(on, center - Offset(0f, r), center + Offset(0f, r), s, StrokeCap.Round)
        })
    }
}

/** The posters of [k], as large as [px] needs; at once whatever is at hand. */
@Composable
internal fun posters(k: Card, px: Int): List<Bitmap?> {
    val c = LocalContext.current; val ids = Posters.of(k); val round by Posters.round.collectAsState(); val sharper by Posters.sharper.collectAsState()
    val l by produceState(ids.map(Posters::now), ids, px, round, sharper) { value = ids.map(Posters::now); if (ids.any { !Posters.has(it, px) }) value = withContext(Dispatchers.IO) { ids.map { Posters.load(c, it, px) } } }
    return if (l.size == ids.size) l else ids.map(Posters::now)
}

/** The film's own lettering for this paper, or null for its plain name. */
@Composable
internal fun letters(k: Card): Bitmap? {
    val c = LocalContext.current; val dark = !Tone.light; val sharper by Posters.sharper.collectAsState()
    val b by produceState(Lettering.now(k, dark), k.poster, k.title, dark, sharper) { value = Lettering.now(k, dark) ?: withContext(Dispatchers.IO) { Lettering.load(c, k, dark) } }
    return b
}

@Composable
private fun Stack(cards: List<Card>, tab: Int, deck: Deck, p: Plan, desk: Desk, buzz: (Buzz) -> Unit, onUndo: (Card) -> Unit, onCompare: (String) -> Unit) {
    val pos = deck.pos[tab]; val d = LocalDensity.current; val scope = deck.scope
    val first by remember { derivedStateOf { floor(pos.value + .001f).toInt().coerceAtLeast(0) } }
    val list by rememberUpdatedState(cards)
    // the small posters of the others make room for themselves when a second ticket comes
    val many = cards.size > 1; remember { deck.rows[tab].value = if (many) 1f else 0f }; LaunchedEffect(many) { val to = if (many) 1f else 0f; if (deck.rows[tab].value != to) deck.rows[tab].to(scope, to, Deck.FLIP) }
    // the ticket that fills the screen gets a sharp poster, then the ones beside it; never while something moves
    val c = LocalContext.current; val rest by remember { derivedStateOf { deck.index } }
    LaunchedEffect(tab, cards.getOrNull(rest)?.key, cards.size) {
        delay(700)
        for (i in listOf(rest, rest + 1, rest - 1)) for (id in cards.getOrNull(i)?.let(Posters::of).orEmpty()) if (desk.sharpen(id)) { while (pos.moving || deck.turn.moving || deck.zoom.moving || deck.deal.moving) delay(60); withContext(Dispatchers.IO) { Posters.sharpen(c, id, p.tw.toInt()) } }
        for (i in listOf(rest, rest + 1, rest - 1)) cards.getOrNull(i)?.let { if (desk.letters(it)) { while (pos.moving || deck.turn.moving || deck.zoom.moving || deck.deal.moving) delay(60); Posters.sharper.value++ } }
    }
    // a stub that hangs on its last corner after the film ended gives a little tug now and then
    fun hangs(k: Card?) = k != null && (k.look == Look.DONE || k.full)
    LaunchedEffect(cards.getOrNull(first)?.key, hangs(cards.getOrNull(first))) {
        if (cards.getOrNull(first)?.look != Look.PASS) { deck.hole = 0; deck.punch.value = 1f }
        while (hangs(cards.getOrNull(first))) { delay(1700); if (deck.hole == 0 && deck.turn.value == 0f && !deck.pos[tab].moving && deck.tear.value == 0f && deck.fall.value == 0f && deck.zoom.value == 0f) deck.tear.to(scope, .16f, tween(190)) { deck.tear.to(scope, 0f, Deck.BACK) }; delay(1500) }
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
            deck.held = Deck.Held(if (k.full) k.whole!!.key else k.key, tab, cards.indexOfFirst { it.key == k.key }.coerceAtLeast(0)); desk.tear(k); deck.tear.value = 0f; if (k.look != Look.DONE) onUndo(k)
            deck.deal.value = 0f; deck.fall.value = 0f; deck.deal.to(scope, 1f, Deck.RISE)
        }
    }
    // once a film's stub is off, and its evening has been read: is it better than the ones like it?
    val held = deck.held?.takeIf { it.tab == tab }?.let { h -> cards.find { it.key == h.key } }
    LaunchedEffect(held?.key, held?.look) { if (held != null) { if (held.look == Look.SEEN) { delay(2600); if (held.id.isNotEmpty() && held.whole == null && deck.held?.key == held.key && !deck.turned && deck.zoom.value == 0f) onCompare(held.id) } } }
    LaunchedEffect(pos) { snapshotFlow { pos.moving to deck.index }.collect { (moving, i) -> if (!moving) deck.held?.let { h -> if (h.tab == tab && list.indexOfFirst { it.key == h.key }.let { it >= 0 && it != i }) deck.held = null } } }

    val finger = Modifier.pointerInput(p, tab) {
        val press = spring<Float>(.75f, 1100f)
        awaitEachGesture {
            val down = awaitFirstDown(); if (deck.zoom.value > .02f || deck.fall.value > 0f) return@awaitEachGesture
            val k = list.getOrNull(pos.value.roundToInt()) ?: return@awaitEachGesture
            val row = deck.rows[tab].value; val cut = p.cut(k, row); val x = down.position.x / p.u; val y = down.position.y / p.u - cut + Face.lift(k, row); val slop = viewConfiguration.touchSlop; val open = deck.turned; val way = (cut - Face.UP) * p.u // from the poster's edge to where the paper goes
            val small = !open && row > .5f && Others.on(down.position.y / p.u, p.bar); val from = deck.along(tab) // on the row of small posters
            val key = !open && !small && Face.playable(k) && Face.key(k).let { (a, b, r) -> dist(x, y, a, b) < r + 10 }
            val stub = !open && y > -30 && Face.stub(k)
            if (key) { deck.press.to(scope, 1f, press); buzz(Buzz.Tap) }
            var mode = 0; val start = pos.value; val track = VelocityTracker(); track.addPosition(down.uptimeMillis, down.position); var ticks = 0; var far = Offset.Zero
            while (true) {
                val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id }
                if (c == null || c.isConsumed || e.changes.size > 1) { mode = -1; break } // two fingers: that's for the overview
                track.addPosition(c.uptimeMillis, c.position); far = c.position - down.position
                if (!c.pressed) break
                if (mode == 0 && far.getDistance() > slop) {
                    mode = if (open) (if (abs(far.y) > abs(far.x)) 4 else 3) else if (abs(far.x) > abs(far.y)) (if (small) 5 else 1) else if (far.y > 0) (if (stub) 2 else 3) else 4
                    if (mode == 1) deck.rolling = false; if (mode == 5) { ticks = from.roundToInt(); deck.roll.value = from; deck.rolling = true }
                    if (mode == 2 || mode == 4) buzz(Buzz.Lift); if (key) deck.press.to(scope, 0f, press)
                }
                if (mode == 1) { var q = start - (far.x - slop * (if (far.x > 0) 1 else -1)) / p.wide; val end = (list.size - 1).toFloat(); if (q < 0) q *= .3f else if (q > end) q = end + (q - end) * .3f; pos.value = q; c.consume() }
                if (mode == 5) { var q = from - (far.x - slop * (if (far.x > 0) 1 else -1)) / (Others.STEP * p.u); val end = (list.size - 1).toFloat(); if (q < 0) q *= .3f else if (q > end) q = end + (q - end) * .3f; deck.roll.value = q; val n = q.roundToInt(); if (n != ticks) { ticks = n; buzz(Buzz.Tick) }; c.consume() }
                if (mode == 2) { val pull = ((far.y - slop) / (120 * p.u)).coerceIn(0f, 1f); deck.tear.value = pull; val n = (pull * 9).toInt(); if (n != ticks) { ticks = n; buzz(Buzz.Tick) }; c.consume() }
                if (mode == 4) { val q = (if (open) 1f else 0f) - (far.y + (if (far.y < 0) slop else -slop)) / way; deck.turn.value = if (q > 1) 1 + (q - 1) * .15f else q.coerceAtLeast(0f); c.consume() }
            }
            if (key) deck.press.to(scope, 0f, press)
            val v = track.calculateVelocity()
            when (mode) {
                0 -> when {
                    open -> { buzz(Buzz.Lift); deck.turn.to(scope, 0f, Deck.FLIP) }
                    small -> Others.at(x, from, list.size)?.let { i -> if (i != pos.value.roundToInt() || deck.rolling) { buzz(Buzz.Tick); deck.roll(i) } }
                    key -> desk.play(k)
                    k.look == Look.ADVANCE && y > 40 && x > Face.REMIND.left - 8 -> { buzz(Buzz.Tick); desk.remind(k, !k.remind) }
                    k.look == Look.ADVANCE && y > 40 -> { buzz(Buzz.Tick); desk.out(k) }
                    k.look == Look.STRIP && film(k, x, y) != null -> { buzz(Buzz.Tick); deck.choose(k, film(k, x, y)!!) }
                    k.look == Look.PASS && hit(k, x, y, row) != null -> hit(k, x, y, row)!!.let { e -> val on = e !in k.pass!!.holes; buzz(if (on) Buzz.Tap else Buzz.Tick); deck.hole = e; deck.punch.value = if (on) 0f else 1f; if (on) deck.punch.to(scope, 1f, tween(720, easing = LinearEasing)) { deck.hole = 0 } else deck.hole = 0; desk.hole(k.pass.show, k.pass.season, e, on) }
                    else -> { buzz(Buzz.Lift); deck.turn.to(scope, 1f, Deck.FLIP) }
                }
                1 -> { val speed = -v.x / p.wide; val to = (if (abs(speed) > .55f) (if (speed > 0) floor(pos.value) + 1 else kotlin.math.ceil(pos.value) - 1) else pos.value.roundToInt().toFloat()).coerceIn(start.roundToInt() - 1f, start.roundToInt() + 1f).coerceIn(0f, (list.size - 1).toFloat()); if (to != start) buzz(Buzz.Tick); pos.to(scope, to, Deck.SLIDE, speed) }
                5 -> { val speed = -v.x / (Others.STEP * p.u); deck.roll((deck.roll.value + speed * .22f).roundToInt().coerceIn(0, (list.size - 1).coerceAtLeast(0)), speed.coerceIn(-30f, 30f)) }
                2 -> if (deck.tear.value > .6f || (deck.tear.value > .25f && v.y > 900 * p.d)) tear(k) else deck.tear.to(scope, 0f, Deck.BACK)
                4 -> { val speed = -v.y / way; deck.turn.to(scope, if (abs(speed) > .8f) (if (speed > 0) 1f else 0f) else if (deck.turn.value > (if (open) .7f else .3f)) 1f else 0f, Deck.FLIP, speed.coerceIn(-8f, 8f)) }
                else -> { if (mode == -1 && deck.rolling && !deck.roll.moving) deck.roll(deck.roll.value.roundToInt().coerceIn(0, (list.size - 1).coerceAtLeast(0))) else if (pos.value != pos.value.roundToInt().toFloat()) pos.to(scope, pos.value.roundToInt().toFloat().coerceIn(0f, (list.size - 1f).coerceAtLeast(0f)), Deck.SLIDE); if (deck.tear.value > 0f) deck.tear.to(scope, 0f, Deck.BACK); if (deck.turn.value != 0f && deck.turn.value != 1f && !deck.turn.moving) deck.turn.to(scope, if (open) 1f else 0f, Deck.FLIP) }
            }
        }
    }
    Box(Modifier.fillMaxSize().graphicsLayer { translationX = (1 - deck.slide.value) * deck.way * size.width }) {
        if (cards.isEmpty()) Nothing(tab, p, deck)
        for (i in max(0, first - 1)..min(first + 2, cards.size - 1)) key(cards[i].key) { One(cards[i], i, pos, deck, p, if (i == first) hide else emptySet()) }
        Box(Modifier.fillMaxWidth().height(with(d) { (p.barTop - 6 * p.d).toDp() }).then(finger).testTag("pile").semantics {
            val k = cards.getOrNull(deck.index); contentDescription = if (k == null) "No tickets" else spoken(k); stateDescription = if (k == null) "" else "${deck.index + 1} / ${cards.size}"; onClick("Pull up the paper") { deck.turn.to(scope, if (deck.turned) 0f else 1f, Deck.FLIP); true }
        })
        if (cards.isNotEmpty()) OthersRow(cards, tab, deck, p)
        // what is written on the paper once it's up
        val up by remember { derivedStateOf { deck.turned } }; val keys = WindowInsets.ime
        cards.getOrNull(deck.index)?.takeIf { up }?.let { k -> key(k.key) {
            Box(Modifier.graphicsLayer { val t = deck.turn.value; translationY = (Face.UP + (1 - t) * (p.cut(k, deck.rows[tab].value) - Face.UP) - lift(p, keys.getBottom(this).toFloat()) * t) * p.u; alpha = part(t, .45f, 1f) * (1 - part(deck.zoom.value, 0f, .3f)) }.fillMaxWidth().height(with(d) { (p.barTop - 10 * p.d - Face.UP * p.u).toDp() })) { Back(k, p, desk, buzz, deck, way = (p.cut(k, deck.rows[tab].value) - Face.UP) * p.u) { deck.turn.to(scope, 0f, Deck.FLIP) } }
        } }
    }
}

/** How far the paper goes further up, so that what is written stays above the keyboard. */
private fun lift(p: Plan, keys: Float) = (Face.UP + 420 - (p.high - keys) / p.u).coerceIn(0f, Face.UP - 70)
/** The small poster of a marathon under a finger. */
private fun film(k: Card, x: Float, y: Float): Int? { val (w, step) = Face.row(k.strip.size); val i = floor((x - 26 + (step - w) / 2) / step).toInt(); return i.takeIf { it in k.strip.indices && y in 68f..226f } }
private fun dist(x: Float, y: Float, a: Float, b: Float) = kotlin.math.hypot(x - a, y - b)
/** The hole under a finger. */
private fun hit(k: Card, x: Float, y: Float, row: Float): Int? { val s = k.pass ?: return null; val (at, r) = Face.holes(s.size, row); val i = at.indices.minByOrNull { dist(x, y, at[it].first, at[it].second) } ?: return null; return (s.from + i).takeIf { dist(x, y, at[i].first, at[i].second) < r * 1.45f } }
internal fun spoken(k: Card) = k.title + if (k.whole != null && k.look != Look.LEFT) ", all ${k.whole.episodes} episodes seen" + (if (k.full) ", pull the paper to tear it" else "") else when (k.look) {
    Look.WAITING -> ", not used yet"; Look.ADVANCE -> ", comes out in ${k.toGo} days"; Look.HALF -> ", ${k.left} minutes left"; Look.DONE -> ", pull the stub to tear it"; Look.SEEN -> ", ticket ${k.no}"
    Look.PASS -> ", season ${k.pass!!.season}, ${k.pass.holes.size} of ${k.pass.size}"; Look.STRIP -> ", " + k.strip.joinToString { it.title }; Look.LEFT -> ", given up"
}

/** One ticket of the pile, wherever it is: filling the screen, next to it, or shrinking into its place in the overview. */
@Composable
private fun One(k: Card, i: Int, pos: Glide, deck: Deck, p: Plan, veil: Set<Int>) {
    val letters = letters(k)
    val c = LocalContext.current; val pics = posters(k, p.tw.toInt()); val face = remember { Face(c) }; val d = LocalDensity.current; val bg = Bg.toArgb(); val dark = !Tone.light; val keys = WindowInsets.ime
    // whatever changes on a ticket melts into its new look; new paper comes up by itself
    var old by remember { mutableStateOf<Card?>(null) }; var now by remember { mutableStateOf(k) }; val melt = remember { Animatable(1f) }
    if (now != k) { if ((now.look != k.look && deck.deal.value == 1f) || now.title != k.title || now.play != k.play || now.out != k.out || now.remind != k.remind) old = now; now = k }
    LaunchedEffect(old) { if (old != null) { melt.snapTo(0f); melt.animateTo(1f, tween(300)); old = null } }
    // the time a film would end moves on
    val time by produceState(System.currentTimeMillis()) { while (true) { delay(60_000 - System.currentTimeMillis() % 60_000); value = System.currentTimeMillis() } }
    val w = p.tw + 2 * p.pad; val h = p.high + 2 * p.pad
    fun front() = deck.index == i
    val hero by remember(i) { derivedStateOf { deck.zoom.value > 0f && deck.index == i } }
    Box(Modifier.zIndex(if (hero) 1f else 0f).wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(with(d) { w.toDp() }, with(d) { h.toDp() }).graphicsLayer {
        val z = deck.zoom.value; transformOrigin = TransformOrigin(.5f, (p.pad + Face.PIVOT * p.u) / h); val q = i - pos.value; val last = deck.pile.size - 1
        // the next one slides over the one that was there, which gives way more slowly
        var s = 1f; var tc = 0f; var tx = if (q < 0 && !(i == last && pos.value > last)) q * p.wide * .3f else q * p.wide; var a = if (abs(q) >= 1f && z == 0f) 0f else 1f
        if (z != 0f) {
            // the overview is a board seen from closer by: this ticket keeps to the fingers, the others slide out to their places
            val top = deck.card; val hw = p.width(z); val m = p.mix(z); val g = hw / p.cell; val c0 = top?.let { deck.place(it, p) }; val me = deck.place(k, p)
            if (c0 != null && me != null) {
                val hx = Face.lerp(p.wide / 2, c0.x + p.cell / 2f, m); val hy = Face.lerp(0f, c0.y, m); val e = if (top.key == k.key) 1f else smooth(part(z, 0f, .7f))
                s = Face.lerp(s, hw / p.tw, e); tx = Face.lerp(tx, hx + g * (me.x - c0.x) - p.wide / 2, e); tc = Face.lerp(tc, hy + g * (me.y - c0.y), e)
            } else { a *= 1 - part(z, .05f, .5f); s *= hw / p.tw }
        }
        scaleX = s; scaleY = s; alpha = a.coerceIn(0f, 1f)
        translationX = tx - p.pad; translationY = tc - p.pad + (s - 1) * Face.PIVOT * p.u
    }.drawBehind {
        face.board = bg; face.dark = dark; face.tall = p.tall; face.bar = p.bar; face.row = deck.rows[deck.tab.coerceAtLeast(0)].value; face.now = time; face.letters = letters; val m = p.mix(deck.zoom.value)
        val pick = if (k.look == Look.STRIP) deck.film(k) else -1
        val mv = if (front()) deck.turn.value.let { up -> Moves(deck.tear.value, deck.fall.value, deck.press.value, deck.hole, deck.punch.value, veil, up, if (up > 0f) lift(p, keys.getBottom(this).toFloat()) else 0f, deck.deal.value, pick, deck.pickWas, deck.pick.value, if (k.whole != null && deck.held?.key == k.whole.key && deck.deal.value < 1f) smooth(part(deck.deal.value, 0f, 1f)) else -1f) } else Moves(veil = veil, pick = pick)
        drawIntoCanvas { cv ->
            val n = cv.nativeCanvas; n.save(); n.translate(p.pad, p.pad); val o = old
            if (o != null && melt.value < 1f) { face.draw(n, o, p.tw, m, pics, Moves(up = mv.up, pick = pick)); val l = n.saveLayerAlpha(-p.pad, -p.pad, p.tw + p.pad, p.high + p.pad, (melt.value * 255).toInt()); face.draw(n, k, p.tw, m, pics, mv); n.restoreToCount(l) }
            else face.draw(n, k, p.tw, m, pics, mv)
            n.restore()
        }
    })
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

/** Where a pile will be: only its paper is there. */
@Composable
private fun Nothing(tab: Int, p: Plan, deck: Deck) {
    val d = LocalDensity.current
    val (a, b) = listOf("Nothing half way" to "A movie or show you begin in Tonight shows up here.", "Nothing waiting" to "Add a movie, a show or an anime with the + key.", "No season passes" to "Add a show or an anime with the + key, or watch one in Tonight.", "Nothing seen yet" to "Tear your first ticket and it is kept here.")[tab]
    val y = (p.bar - 216) * p.u
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1 - part(deck.zoom.value, 0f, .5f) }.board()) {
        Box(Modifier.offset { IntOffset(0, y.toInt()) }.fillMaxWidth().height(with(d) { (p.high - y).toDp() }).sheet(p.u))
        Column(Modifier.offset { IntOffset(0, (y + 40 * p.u).toInt()) }.padding(horizontal = 24.dp)) { Text(a, style = sans(26f, Ink, spacing = -.02f)); Text(b, style = sans(15.5f, Mut), modifier = Modifier.padding(top = 8.dp)) }
    }
}

/** Ticket paper with its perforated upper edge, lying on whatever is there. [both]: the lower edge too. */
@Composable
internal fun Modifier.sheet(u: Float, both: Boolean = false): Modifier {
    val c = Color(Face.paper(!Tone.light)); val dot = Ink.copy(alpha = if (Tone.light) .15f else .07f)
    return drawWithCache {
        val step = 20 * u; val dots = ArrayList<Offset>(); var y = 18 * u; while (y < size.height - 14 * u) { var x = 6 * u; while (x < size.width) { dots += Offset(x, y); x += step }; y += step }

        val path = android.graphics.Path().apply { moveTo(0f, 0f); Face.scallop(this, 0f, size.width, 18 * u, 5 * u); lineTo(size.width, size.height); if (both) { val low = android.graphics.Path().apply { moveTo(0f, 0f); Face.scallop(this, 0f, size.width, 18 * u, 5 * u); lineTo(size.width, 30 * u); lineTo(0f, 30 * u); close(); transform(android.graphics.Matrix().apply { setScale(1f, -1f); postTranslate(0f, size.height) }) }; lineTo(size.width, size.height - 20 * u); lineTo(0f, size.height - 20 * u); close(); op(low, android.graphics.Path.Op.UNION) } else { lineTo(0f, size.height); close() } }.asComposePath()
        val lip = Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = .22f), startY = -14 * u, endY = 0f)
        onDrawBehind { drawRect(lip, Offset(0f, -14 * u), androidx.compose.ui.geometry.Size(size.width, 14 * u)); drawPath(path, c); drawPoints(dots, PointMode.Points, dot, 1.5f * u, StrokeCap.Round) }
    }
}

/** The small tickets as pictures: made once, away from the screen, and kept. */
internal object Small {
    private val kept = object : LruCache<String, Bitmap>(80 * 1024) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount / 1024 }
    private val face = ThreadLocal<Face>()
    private fun name(k: Card, px: Int, dark: Boolean) = "${k.hashCode()} $px $dark ${TodoArt.hourNow().toInt()} ${Posters.round.value}"
    fun now(k: Card, px: Int, dark: Boolean): Bitmap? = kept[name(k, px, dark)]
    suspend fun make(c: android.content.Context, k: Card, px: Int, dark: Boolean): Bitmap = now(k, px, dark) ?: withContext(Dispatchers.Default) {
        val name = name(k, px, dark)
        val f = face.get() ?: Face(c.applicationContext).also(face::set)
        f.dark = dark; f.small(k, px, Posters.of(k).map { Posters.load(c, it, px) }).also { it.prepareToDraw(); kept.put(name, it) }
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
        if (z != 1f && c0 != null) { val m = p.mix(z); val g = p.width(z) / p.cell; scaleX = g; scaleY = g; translationX = Face.lerp(p.wide / 2, c0.x + p.cell / 2f, m) - g * (c0.x + p.cell / 2f); translationY = Face.lerp(0f, c0.y, m) - g * c0.y }
        else if (z != 1f) { val g = Face.lerp(1.3f, 1f, z.coerceIn(0f, 1.2f)); scaleX = g; scaleY = g; translationX = p.wide / 2 * (1 - g); translationY = p.high / 2 * (1 - g) }
    }.testTag("all"), deck.grid, contentPadding = PaddingValues(start = side, end = side, top = with(d) { p.head.toDp() }, bottom = with(d) { (p.high - p.barTop).toDp() } + 24.dp), userScrollEnabled = !deck.near) {
        itemsIndexed(deck.sheet.lines, { _, l -> l.key }, { _, l -> l::class }) { _, l ->
            when (l) {
                is Head -> Row(Modifier.fillMaxWidth().padding(top = if (l.first) 8.dp else 22.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) { Text(l.name, style = sans(17f, if (l.name == "Now") com.stickerbook.app.spend.Red else Ink, FontWeight.SemiBold), modifier = Modifier.weight(1f)); Text(l.words, style = mono(9.5f, Mut)) }
                is Switch -> OptionSlider(listOf("LATEST", "BEST"), if (deck.best) 1 else 0, { buzz(Buzz.Tick); deck.best = it == 1 }, Modifier.padding(top = 26.dp).fillMaxWidth())
                is Row3 -> Row(Modifier.padding(bottom = with(d) { p.rowGap.toDp() }), horizontalArrangement = Arrangement.spacedBy(with(d) { p.gap.toDp() })) { l.cards.forEachIndexed { i, k -> key(k.key) { Cell(k, p, deck, if (l.rank > 0) l.rank + i else 0, buzz) } } }
            }
        }
    }
}

@Composable
private fun Cell(k: Card, p: Plan, deck: Deck, rank: Int, buzz: (Buzz) -> Unit) {
    val c = LocalContext.current; val d = LocalDensity.current; val round by Posters.round.collectAsState(); val src = remember { MutableInteractionSource() }
    val dark = !Tone.light
    val at = remember(k, p.cell, round, dark) { Small.now(k, p.cell, dark) }; val b by produceState(at, k, p.cell, round, dark) { value = at ?: Small.make(c, k, p.cell, dark) }
    val come by animateFloatAsState(if (b == null) 0f else 1f, tween(if (at == null) 180 else 0), label = "cell")
    Box(rememberPressScale(src, .95f).size(with(d) { p.cell.toDp() }, with(d) { p.cellHigh(k).toDp() }).graphicsLayer {
        // while it grows or shrinks, the ticket of the pile is drawn instead
        val away = deck.near && deck.pile.let { l -> (max(0, deck.index - 1)..min(deck.index + 2, l.size - 1)).any { i -> l[i].key == k.key || l[i].strip.any { it.key == k.key } } }
        alpha = if (away) 0f else come
    }.clickable(src, null) { buzz(Buzz.Lift); deck.open(k) }.semantics { contentDescription = spoken(k) }.drawBehind {
        b?.let { val e = (it.width - p.cell) / 2; drawImage(it.asImageBitmap(), dstOffset = IntOffset(-e, -e), dstSize = IntSize(it.width, it.height)) }
    }) {
        if (rank > 0) Box(Modifier.padding(8.dp).size(22.dp).shadow(2.dp, CircleShape).background(Color(Face.paper(false)), CircleShape), contentAlignment = Alignment.Center) { Text("$rank", style = mono(10.5f, Color(0xFF26251F), 0f)) }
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
