package com.stickerbook.app.film

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stickerbook.app.spend.Bg
import com.stickerbook.app.spend.Ink
import com.stickerbook.app.spend.Mut
import com.stickerbook.app.spend.Paper
import com.stickerbook.app.spend.PillKey
import com.stickerbook.app.spend.Red
import com.stickerbook.app.spend.Sheet
import com.stickerbook.app.spend.board
import com.stickerbook.app.spend.mono
import com.stickerbook.app.spend.sans
import com.stickerbook.app.spend.topRule
import com.stickerbook.app.steps.OptionSlider
import com.stickerbook.app.ui.Buzz
import com.stickerbook.app.ui.rememberBuzz
import com.stickerbook.app.ui.rememberPressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** while the film flies by, a coarse photo is better than none */
private const val COARSE = 300
private fun LocalDate.say(pattern: String) = format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))
private fun DrawScope.native(draw: (android.graphics.Canvas) -> Unit) = drawIntoCanvas { val c = it.nativeCanvas; val n = c.save(); draw(c); c.restoreToCount(n) }

/**
 * The film: Roll (it hangs out of its can; pull it down to go back in time), Month (all days on one sheet) and Shelf (a can for every
 * month). A frame opens large with the owner's line; the play key runs a month as a tiny film. [asking]: take a photo, or pick one?
 */
@Composable
fun FilmScreen(rules: FilmRules, ready: Boolean, asking: Boolean, onAsk: (Boolean) -> Unit, onCamera: () -> Unit, onGallery: () -> Unit, onLine: (LocalDate, String) -> Unit, onSave: (Shot) -> Unit) {
    val buzz = rememberBuzz(); val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var playing by rememberSaveable { mutableStateOf<String?>(null) }
    // how far the film is pulled out, in mm; and the month on the sheet
    var pulled by rememberSaveable { mutableStateOf(0f) }
    val pull = remember { Animatable(pulled) }
    LaunchedEffect(pull) { snapshotFlow { (pull.value / FilmArt.CELL).roundToInt() }.collect { pulled = it * FilmArt.CELL } }
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    val looked by remember(rules) { derivedStateOf { rules.day((pull.value / FilmArt.CELL).roundToInt().coerceIn(0, rules.length - 1)) ?: rules.today } }
    val month = sheet?.takeIf { tab == 1 }?.let(YearMonth::parse) ?: YearMonth.from(looked)

    // kept as values, not as local functions: a reference to one of those counts as unchanged when only [rules] is new, and would go on using the old film
    val go: (Int) -> Unit = { to ->
        buzz(Buzz.Tick)
        if (to == 1 && tab == 0) sheet = "${YearMonth.from(looked)}"
        if (to == 0 && tab == 1 && month != YearMonth.from(looked)) scope.launch { pull.snapTo(rules.last(month) * FilmArt.CELL) }
        tab = to
    }
    val tap: (LocalDate) -> Unit = { day -> when (rules.frame(day)) { Frame.TAKEN -> { buzz(Buzz.Lift); open = "$day" }; Frame.EMPTY -> { buzz(Buzz.Tap); onAsk(true) }; else -> {} } }

    Box(Modifier.fillMaxSize().board()) {
        AnimatedContent(tab, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }, label = "page") { t ->
            when (t) { 0 -> Roll(rules, pull, tap); 1 -> Month(rules, month, { sheet = "$it" }, tap); else -> Shelf(rules) { m -> buzz(Buzz.Lift); sheet = "$m"; tab = 1 } }
        }
        Row(Modifier.statusBarsPadding().fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val y = rules.shelf.first()
                Text(if (tab == 2) "${y.year}" else FilmArt.month(month.atDay(1)) + if (month.year != rules.today.year) " ${month.year}" else "", style = sans(27f, Ink, FontWeight.SemiBold, -.015f), maxLines = 1)
                val n = "${rules.taken(month)} OF ${month.lengthOfMonth()}"; val missed = rules.missed(month)
                Text(when (tab) { 0 -> "$n · ROLL ${rules.roll(month)}"; 1 -> if (missed > 0) "$n · $missed MISSED" else n; else -> y.words }, style = mono(10f, Mut), maxLines = 1, modifier = Modifier.padding(top = 1.dp))
            }
            if (tab != 2 && rules.taken(month) > 0) RoundKey("Play the month", Icon.PLAY) { buzz(Buzz.Tap); playing = "$month" }
        }
        OptionSlider(listOf("ROLL", "MONTH", "SHELF"), tab, go, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 14.dp).fillMaxWidth())

        val day = open?.let(LocalDate::parse)?.takeIf { rules.shot(it) != null }
        var last by remember { mutableStateOf(day) }
        if (day != null) last = day // it stays while it goes away
        AnimatedVisibility(day != null, enter = fadeIn(tween(220)) + scaleIn(tween(320, easing = FastOutSlowInEasing), .92f), exit = fadeOut(tween(200)) + scaleOut(tween(220), .95f)) {
            last?.let { OneDay(rules, it, { d -> open = "$d" }, { open = null }, { onAsk(true) }, onLine, onSave) }
        }
        val film = playing?.let(YearMonth::parse); var ran by remember { mutableStateOf(film) }; if (film != null) ran = film
        AnimatedVisibility(film != null, enter = fadeIn(tween(260)), exit = fadeOut(tween(300))) { ran?.let { Play(rules, it) { playing = null } } }
        AnimatedVisibility(asking, enter = fadeIn(tween(240)), exit = fadeOut(tween(240))) {
            Sheet(if (rules.frame(rules.today) == Frame.EMPTY) "TODAY'S PHOTO" else "ANOTHER PHOTO FOR TODAY", { onAsk(false) }, keys = {
                PillKey("FROM GALLERY", Modifier.weight(1f), ink = false) { buzz(Buzz.Tap); onGallery() }
                PillKey("TAKE PHOTO", Modifier.weight(1f)) { buzz(Buzz.Tap); onCamera() }
            }) { Text(rules.today.say("EEEE d MMMM"), style = sans(24f, Ink, FontWeight.SemiBold, -.01f)) }
        }
    }
}

/** What runs off the top and bottom goes away softly. */
@Composable
private fun Modifier.fading(top: Dp, bottom: Dp): Modifier { val bg = Bg; return clipToBounds().drawWithContent {
    drawContent(); val t = top.toPx(); val b = bottom.toPx()
    drawRect(Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0f)), 0f, t), size = Size(size.width, t))
    if (b > 0) drawRect(Brush.verticalGradient(listOf(bg.copy(alpha = 0f), bg), size.height - b, size.height), Offset(0f, size.height - b), Size(size.width, b))
} }

/** The photos of the days in [days], by file, as they come from the phone. They are held on to here: large ones looked at in between push them out of the shared memory. */
@Composable
private fun photos(rules: FilmRules, px: Int, days: () -> List<LocalDate>): Map<String, Bitmap> {
    val c = LocalContext.current; val held = remember(px) { mutableStateMapOf<String, Bitmap>() }; val wanted by rememberUpdatedState(days)
    LaunchedEffect(rules, px) { snapshotFlow { wanted() }.collectLatest { list ->
        val shots = list.mapNotNull(rules::shot); val files = shots.map { it.file }.toSet(); held.keys.filter { it !in files }.forEach(held::remove)
        for (s in shots) if (s.file !in held) (FilmStore.ready(s, px) ?: withContext(Dispatchers.IO) { FilmStore.picture(c, s, px) })?.let { held[s.file] = it }
    } }
    return held
}

@Composable
private fun Roll(rules: FilmRules, pull: Animatable<Float, AnimationVector1D>, onTap: (LocalDate) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize().testTag("roll")) {
    val c = LocalContext.current; val buzz = rememberBuzz(); val scope = rememberCoroutineScope(); val den = LocalDensity.current.density
    val f = maxWidth.value / 360f; val mm = 5.2f * f // dp a millimetre
    val top = WindowInsets.statusBars.getTop(LocalDensity.current) / den; val foot = WindowInsets.navigationBars.getBottom(LocalDensity.current) / den
    val x = 33.6f * mm; val y = top + 74f + 13.3f * mm; val slider = maxHeight.value - foot - 14f - 40f
    val rest = min(61.2f, (slider - y) / mm - 39f) // today's frame is whole above the slider
    val px = (36 * mm * den).roundToInt(); val high = maxHeight.value
    fun range(at: Float) = max(0, floor((rest + at - (high - y) / mm) / FilmArt.CELL).toInt())..floor((rest + at + FilmArt.CELL - FilmArt.LIP) / FilmArt.CELL).toInt()
    val seen by remember(rest, high) { derivedStateOf { range(pull.value) } }
    val fine = photos(rules, px) { (seen.first..seen.last + 3).mapNotNull(rules::day) }; val coarse = photos(rules, COARSE) { (max(0, seen.first - 6)..seen.last + 14).mapNotNull(rules::day) }
    LaunchedEffect(pull) { snapshotFlow { (pull.value / FilmArt.CELL).roundToInt() }.drop(1).collect { buzz(Buzz.Tick) } }
    val far = (rules.length - 1) * FilmArt.CELL
    val drag = rememberDraggableState { by ->
        val v = by / den / mm; val beyond = pull.value < 0f && v < 0 || pull.value > far && v > 0
        scope.launch { pull.snapTo((pull.value + if (beyond) v * .25f else v).coerceIn(-14f, far + 14f)) }
    }
    Box(Modifier.fillMaxSize().draggable(drag, Orientation.Vertical, onDragStopped = { v ->
        val fast = v / den / mm; val to = exponentialDecay<Float>(1.1f).calculateTargetValue(pull.value, fast)
        pull.animateTo((to / FilmArt.CELL).roundToInt().coerceIn(0, rules.length - 1) * FilmArt.CELL, spring(1f, 70f), fast)
    })) {
        Canvas(Modifier.fillMaxSize()) {
            val at = rest + pull.value; val k = mm * den
            native { cv ->
                cv.translate(x * den, y * den); cv.scale(k, k)
                FilmArt.roll(cv, c, true, at, min(at + 44f, (high - y) / mm + 6f), rules.day((pull.value / FilmArt.CELL).roundToInt().coerceIn(0, rules.length - 1)) ?: rules.today) { i ->
                    rules.day(i)?.let { d -> Cell(d.dayOfMonth, rules.frame(d), rules.shot(d)?.let { fine[it.file] ?: coarse[it.file] ?: FilmStore.ready(it, px) }) }
                }
            }
        }
        val lip = y + FilmArt.LIP * mm
        for (i in seen) { val d = rules.day(i) ?: continue; key(d) {
            fun place() = y + (rest + pull.value - i * FilmArt.CELL) * mm
            val frame = rules.frame(d); val now = d == rules.today
            Column(Modifier.offset { IntOffset(0, ((place() + 8f * f) * den).roundToInt()) }.width((88 * f).dp).graphicsLayer { val t = place() + 8 * f; alpha = min((t - lip) / 14f, (slider - 44f - t) / 14f).coerceIn(0f, 1f) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${d.dayOfMonth}", style = sans(25f, if (now) Red else if (frame == Frame.MISSED) Mut else Ink, FontWeight.SemiBold, -.015f), maxLines = 1)
                Text(if (now) "TODAY" else d.say("EEE").uppercase(), style = mono(9.5f, if (now) Red else Mut, .1f), maxLines = 1)
            }
            if (frame != Frame.MISSED) Box(Modifier.offset { IntOffset(((x - 12f * mm) * den).roundToInt(), (place() * den).roundToInt()) }.size((24 * mm).dp, (36 * mm).dp).graphicsLayer { alpha = 0f }
                .clickable(remember { MutableInteractionSource() }, null) { onTap(d) }.semantics { contentDescription = if (frame == Frame.EMPTY) "Add today's photo" else "Photo of ${d.say("d MMMM")}" })
        } }
        // the can lies over the film: a tap on it is no tap on a frame
        Box(Modifier.offset(0.dp, 0.dp).fillMaxWidth().height(lip.dp).clickable(remember { MutableInteractionSource() }, null) { scope.launch { pull.animateTo(0f, tween(min(1400, 300 + (pull.value / FilmArt.CELL * 40).toInt()), easing = FastOutSlowInEasing)) } }.semantics { contentDescription = "Back to today" })
    }
}

@Composable
private fun Month(rules: FilmRules, start: YearMonth, onMonth: (YearMonth) -> Unit, onTap: (LocalDate) -> Unit) {
    val pager = rememberPagerState((rules.roll(start) - 1).coerceIn(rules.months.indices)) { rules.months.size }; val told by rememberUpdatedState(onMonth); val all by rememberUpdatedState(rules.months)
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.drop(1).collect { all.getOrNull(it)?.let(told) } }
    val c = LocalContext.current; val den = LocalDensity.current.density
    HorizontalPager(pager, Modifier.fillMaxSize().testTag("sheet"), beyondViewportPageCount = 1) { page ->
        val m = rules.months.getOrNull(page) ?: return@HorizontalPager
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(top = 80.dp, bottom = 70.dp), contentAlignment = Alignment.TopCenter) {
            val tall = FilmArt.sheetHeight(YearMonth.of(2026, 1)) // the same size for every month
            val z = min((maxWidth.value - 40f) / FilmArt.SHEET_W, maxHeight.value / (tall + 4f))
            val px = (72 * z * den).roundToInt(); val days = remember(m) { (1..m.lengthOfMonth()).map(m::atDay) }
            val pics = photos(rules, px) { days }
            Box(Modifier.size((FilmArt.SHEET_W * z).dp, (FilmArt.sheetHeight(m) * z).dp).drawBehind {
                native { cv -> cv.scale(z * den, z * den); FilmArt.sheet(cv, c, m) { d -> val day = m.atDay(d); Cell(d, rules.frame(day), rules.shot(day)?.let { pics[it.file] ?: FilmStore.ready(it, px) }) } }
            }) {
                for (d in days) { val frame = rules.frame(d); if (frame != Frame.TAKEN && frame != Frame.EMPTY) continue
                    val r = remember(d) { FilmArt.onSheet(d.dayOfMonth) }
                    Box(Modifier.offset((r.left * z).dp, (r.top * z).dp).size((r.width() * z).dp, (r.height() * z).dp).clickable(remember { MutableInteractionSource() }, null) { onTap(d) }
                        .semantics { contentDescription = if (frame == Frame.EMPTY) "Add today's photo" else "Photo of ${d.say("d MMMM")}" }) }
            }
        }
    }
}

@Composable
private fun Shelf(rules: FilmRules, onMonth: (YearMonth) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().padding(top = 74.dp)) {
    val c = LocalContext.current; val den = LocalDensity.current.density; val mm = 2.85f * maxWidth.value / 360f
    // what slides under the title fades away
    Column(Modifier.fillMaxSize().fading(18.dp, 0.dp).verticalScroll(rememberScrollState())) {
        rules.shelf.forEachIndexed { i, year ->
            if (i > 0) Column(Modifier.padding(start = 24.dp, top = 20.dp)) { Text("${year.year}", style = sans(27f, Ink, FontWeight.SemiBold, -.015f)); Text(year.words, style = mono(10f, Mut), modifier = Modifier.padding(top = 1.dp)) }
            year.months.chunked(3).forEach { row ->
                Box(Modifier.fillMaxWidth().height((77 * mm).dp)) {
                    row.forEachIndexed { k, m -> val n = rules.taken(m)
                        Box(Modifier.offset(((21.5f + 39.5f * k - 14f) * mm).dp, (8 * mm).dp).size((34 * mm).dp, (52 * mm).dp).drawBehind { native { cv -> cv.translate(14 * mm * den, 28 * mm * den); cv.scale(mm * den, mm * den); FilmArt.shelf(cv, c, m, n) } }
                            .clickable(remember { MutableInteractionSource() }, null) { onMonth(m) }.semantics { contentDescription = "${FilmArt.month(m.atDay(1))} ${m.year}, $n photos" })
                    }
                }
            }
        }
        Box(Modifier.navigationBarsPadding().height(90.dp))
    }
}

@Composable
private fun OneDay(rules: FilmRules, day: LocalDate, onDay: (LocalDate) -> Unit, onClose: () -> Unit, onSwap: () -> Unit, onLine: (LocalDate, String) -> Unit, onSave: (Shot) -> Unit) {
    val buzz = rememberBuzz(); val focus = LocalFocusManager.current; val scope = rememberCoroutineScope()
    BackHandler(onBack = onClose)
    val shots = rules.reel.shots; val pager = rememberPagerState(shots.indexOfFirst { it.day == day }.coerceAtLeast(0)) { shots.size }
    val told by rememberUpdatedState(onDay); val list by rememberUpdatedState(shots)
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.drop(1).collect { list.getOrNull(it)?.let { s -> told(s.day) } } }
    val s = shots.getOrNull(pager.currentPage) ?: return
    var typing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().board().clickable(remember { MutableInteractionSource() }, null) { focus.clearFocus() }.statusBarsPadding().navigationBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Head(s.day, rules.today, { focus.clearFocus(); onClose() }) { RoundKey("Save to gallery", Icon.SAVE) { buzz(Buzz.Confirm); onSave(s) } }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { shots.getOrNull(it)?.day?.toString() ?: "$it" }) { i -> shots.getOrNull(i)?.let { Piece(it) } }
        key(s.day) { Line(s, { typing = it }, onLine) }
        if (!typing) {
            Row(Modifier.padding(horizontal = 24.dp).fillMaxWidth().topRule().padding(top = 16.dp, bottom = 14.dp).height(78.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                fun turn(d: LocalDate) { buzz(Buzz.Tick); scope.launch { pager.animateScrollToPage(shots.indexOfFirst { it.day == d }.coerceAtLeast(0)) } }
                val before = rules.before(s.day); val after = rules.after(s.day)
                if (before != null) Small(rules, before, before.say("d EEE").uppercase(), false) { turn(before) } else Box(Modifier.width(84.dp))
                Text(rules.place(s.day), style = mono(10f, Mut), modifier = Modifier.padding(top = 21.dp))
                if (after != null) Small(rules, after, if (after == rules.today) "TODAY" else after.say("d EEE").uppercase(), true) { if (rules.shot(after) != null) turn(after) else { buzz(Buzz.Tap); onSwap() } }
                else if (s.day == rules.today) Column(Modifier.clickable(remember { MutableInteractionSource() }, null) { buzz(Buzz.Tap); onSwap() }.semantics { contentDescription = "Swap today's photo" }, horizontalAlignment = Alignment.End) {
                    val ink = Ink
                    Box(Modifier.size(84.dp, 56.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp)).background(Paper), contentAlignment = Alignment.Center) { Canvas(Modifier.size(24.dp)) { swap(ink) } }
                    Text("SWAP", style = mono(9.5f, Mut), modifier = Modifier.padding(top = 6.dp))
                } else Box(Modifier.width(84.dp))
            }
        }
    }
}

/** Weekday and date in the middle, a key on either side. */
@Composable
private fun Head(d: LocalDate, today: LocalDate, onClose: () -> Unit, right: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
    RoundKey("Close", Icon.CLOSE, onClose)
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(d.say("EEEE"), style = sans(17f, Ink, FontWeight.SemiBold), maxLines = 1)
        Text(d.say(if (d.year == today.year) "d MMMM" else "d MMMM yyyy").uppercase(), style = mono(10f, Mut), maxLines = 1)
    }
    right()
}

/** The whole photo on its piece of film. */
@Composable
private fun Piece(s: Shot) = BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = BiasAlignment(0f, .3f)) {
    val c = LocalContext.current; val den = LocalDensity.current.density
    val b by produceState<Bitmap?>(FilmStore.ready(s, 1200) ?: FilmStore.ready(s, 400), s.file) { value = withContext(Dispatchers.IO) { if (value == null) FilmStore.picture(c, s, 400) else value }; value = withContext(Dispatchers.IO) { FilmStore.picture(c, s, 1200) } ?: value }
    val pic = b ?: return@BoxWithConstraints
    val shape = (pic.width / pic.height.toFloat()).coerceIn(.5f, 2f); val up = shape <= 1f; val edge = 38f; val gap = 15f
    val wide = maxWidth.value - 2 * if (up) 26f + edge else 16f + gap; val high = maxHeight.value - 40f - 2 * if (up) gap else edge
    val w = min(wide, high * shape).coerceAtLeast(20f); val h = w / shape
    Canvas(Modifier.size(w.dp, h.dp).semantics { contentDescription = "Photo of ${s.day.say("d MMMM")}, large" }) { native { cv -> cv.scale(den, den); FilmArt.piece(cv, c, w, h, edge, s.day, Cell(s.day.dayOfMonth, Frame.TAKEN, pic)) } }
}

/** The owner's own line: kept a moment after the last letter, and at once when the photo is put away. */
@Composable
private fun Line(s: Shot, onTyping: (Boolean) -> Unit, onLine: (LocalDate, String) -> Unit) {
    val focus = LocalFocusManager.current
    var words by rememberSaveable { mutableStateOf(s.line) }; var written by remember { mutableStateOf(false) }
    val save by rememberUpdatedState { if (written) { written = false; onLine(s.day, words.trim()) } }
    LaunchedEffect(words) { if (written) { delay(600); save() } }
    DisposableEffect(Unit) { onDispose { save(); onTyping(false) } }
    val style = sans(16f, Ink).copy(textAlign = TextAlign.Center, lineHeight = 23.sp)
    BasicTextField(words, { if (it.length <= 160) { written = true; words = it } }, Modifier.padding(horizontal = 40.dp, vertical = 14.dp).fillMaxWidth().onFocusChanged { onTyping(it.isFocused); if (!it.isFocused) save() }.testTag("line"), textStyle = style, maxLines = 3, cursorBrush = SolidColor(Ink),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { focus.clearFocus() },
        decorationBox = { inner -> Box(contentAlignment = Alignment.TopCenter) { if (words.isEmpty()) Text("Write a line about it", style = style.copy(color = Mut.copy(alpha = .7f)), modifier = Modifier.fillMaxWidth()); inner() } })
}

/** The day before or after, small. */
@Composable
private fun Small(rules: FilmRules, d: LocalDate, label: String, right: Boolean, onClick: () -> Unit) {
    val c = LocalContext.current; val den = LocalDensity.current.density; val s = rules.shot(d); val px = (84 * den).roundToInt()
    val b by produceState(s?.let { FilmStore.ready(it, px) }, s?.file) { if (s != null) value = withContext(Dispatchers.IO) { FilmStore.picture(c, s, px) } }
    Column(Modifier.clickable(remember { MutableInteractionSource() }, null, onClick = onClick).semantics { contentDescription = if (s == null) "Add today's photo" else "Go to ${d.say("d MMMM")}" }, horizontalAlignment = if (right) Alignment.End else Alignment.Start) {
        Canvas(Modifier.size(84.dp, 56.dp)) { native { cv -> cv.scale(den, den); FilmArt.frame(cv, Cell(d.dayOfMonth, rules.frame(d), b), RectF(0f, 0f, 84f, 56f), 4f) } }
        Text(label, style = mono(9.5f, if (label == "TODAY") Red else Mut), maxLines = 1, modifier = Modifier.padding(top = 6.dp))
    }
}

/** The photos of a month one after the other, the film jerking on through the gate as in a projector. Any tap stops it. */
@Composable
private fun Play(rules: FilmRules, m: YearMonth, onDone: () -> Unit) {
    BackHandler(onBack = onDone)
    val c = LocalContext.current; val den = LocalDensity.current.density; val end by rememberUpdatedState(onDone)
    val shots = remember(m) { rules.reel.shots.filter { YearMonth.from(it.day) == m } }; if (shots.isEmpty()) { LaunchedEffect(Unit) { end() }; return }
    val at = remember(m) { Animatable(0f) }; val now by remember { derivedStateOf { at.value.roundToInt().coerceIn(shots.indices) } }
    Column(Modifier.fillMaxSize().board().clickable(remember { MutableInteractionSource() }, null, onClick = onDone).statusBarsPadding()) {
        Head(shots[now].day, rules.today, onDone) { Box(Modifier.size(42.dp)) }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 14.dp).fading(46.dp, 46.dp)) {
            val mm = min(maxWidth.value * .84f / 35f, maxHeight.value / 52f); val px = (36 * mm * den).roundToInt(); val half = maxHeight.value / 2 / mm
            val pics = photos(rules, px) { (now - 1..now + 5).mapNotNull { shots.getOrNull(it)?.day } }
            LaunchedEffect(m) { delay(700); for (i in 1 until shots.size) { at.animateTo(i.toFloat(), tween(150, easing = FastOutSlowInEasing)); delay(420) }; delay(1100); end() }
            Canvas(Modifier.fillMaxSize().testTag("playing")) {
                native { cv ->
                    cv.translate(size.width / 2, size.height / 2); cv.scale(mm * den, mm * den)
                    // earlier frames are above: cell 0 is the last photo of the month
                    FilmArt.run(cv, c, -18f + (shots.size - 1 - at.value) * FilmArt.CELL, -ceil(half) - 2, ceil(half) + 2) { i -> shots.getOrNull(shots.size - 1 - i)?.let { Cell(it.day.dayOfMonth, Frame.TAKEN, pics[it.file] ?: FilmStore.ready(it, px)) } }
                }
            }
        }
    }
}

// ---- keys ----
private enum class Icon { PLAY, CLOSE, SAVE }

@Composable
private fun RoundKey(label: String, icon: Icon, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val ink = Ink; val face = if (com.stickerbook.app.ui.Tone.light) Color(0xFFF4F2EC) else Color(com.stickerbook.app.todo.Pal.DARK.knob)
    Box(Modifier.then(rememberPressScale(src)).size(42.dp).shadow(3.dp, CircleShape).background(face, CircleShape).clip(CircleShape).clickable(src, null, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(42.dp)) {
            val u = size.width / 42f; val m = 21f * u
            fun p(x: Float, y: Float) = Offset(m + x * u, m + y * u)
            fun line(a: Offset, b: Offset) = drawLine(ink, a, b, 2f * u, StrokeCap.Round)
            when (icon) {
                Icon.PLAY -> Path().apply { moveTo(m - 5 * u, m - 7 * u); lineTo(m + 8 * u, m); lineTo(m - 5 * u, m + 7 * u); close() }.let { drawPath(it, ink); drawPath(it, ink, style = Stroke(2f * u, join = StrokeJoin.Round)) }
                Icon.CLOSE -> { line(p(-6f, -6f), p(6f, 6f)); line(p(6f, -6f), p(-6f, 6f)) }
                Icon.SAVE -> { line(p(0f, -7f), p(0f, 4f)); line(p(-5f, -1f), p(0f, 4f)); line(p(5f, -1f), p(0f, 4f)); line(p(-7f, 8f), p(7f, 8f)) }
            }
        }
    }
}

/** Two arrows going round. */
private fun DrawScope.swap(ink: Color) {
    val u = size.width / 24f
    fun p(x: Float, y: Float) = Offset(x * u, y * u)
    fun line(a: Offset, b: Offset) = drawLine(ink, a, b, 2f * u, StrokeCap.Round)
    line(p(4f, 8f), p(20f, 8f)); line(p(16f, 4f), p(20f, 8f)); line(p(16f, 12f), p(20f, 8f)); line(p(4f, 17f), p(20f, 17f)); line(p(8f, 13f), p(4f, 17f)); line(p(8f, 21f), p(4f, 17f))
}
