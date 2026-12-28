package com.stickerbook.app.voice

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stickerbook.app.R
import com.stickerbook.app.spend.PillKey
import com.stickerbook.app.spend.board
import com.stickerbook.app.todo.Bg
import com.stickerbook.app.todo.Ink
import com.stickerbook.app.todo.Mut
import com.stickerbook.app.todo.Paper
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.spend.mono
import com.stickerbook.app.todo.sans
import com.stickerbook.app.ui.Buzz
import com.stickerbook.app.ui.rememberBuzz
import com.stickerbook.app.ui.rememberPressScale
import com.stickerbook.app.work.wall
import kotlinx.coroutines.delay
import java.time.LocalDate

private val Elite = FontFamily(Font(R.font.special_elite))
private val Sheet = Color(0xFFE9E5D9); private val Type = Color(TypeArt.INK); private val Pencil = Color(TypeArt.MUTED); private val Ribbon = Color(TypeArt.RIBBON)
private fun typed(size: Float, line: Float, color: Color = Type) = TextStyle(fontFamily = Elite, fontSize = size.sp, lineHeight = line.sp, color = color)
@Composable
private fun small(size: Float, color: Color = Pencil, gap: TextUnit = .6.sp) = mono(size, color, .06f).copy(letterSpacing = gap)

/** Which screen: all pages, one of them, or the machine. */
sealed interface At { data object All : At; data object Speaking : At; data class One(val id: Long) : At }

class PagesDoor(
    val speak: () -> Unit = {}, val stop: () -> Unit = {}, val change: (Long, (Page) -> Page) -> Unit = { _, _ -> }, val tear: (Page) -> Unit = {}, val day: (Page, Int) -> Unit = { _, _ -> },
    val play: (Page) -> Unit = {}, val throwAway: (Page) -> Unit = {}, val undo: () -> Unit = {},
)

/** [playing]: the page whose voice is heard, and how far it is. */
@Composable
fun PagesScreen(at: At, go: (At) -> Unit, pages: List<Page>, live: Desk.Live?, busy: Long?, today: LocalDate, playing: Pair<Long, Long>?, voices: Set<Long>, thrown: Boolean, door: PagesDoor) {
    BackHandler(at is At.One) { go(At.All) }
    Box(Modifier.fillMaxSize().board()) {
        AnimatedContent(at, transitionSpec = {
            // the machine comes and goes from below, a page is lifted out of the pile
            (slideInVertically(tween(320)) { if (targetState == At.All) -it / 12 else it / 5 } + fadeIn(tween(200, 60))) togetherWith (slideOutVertically(tween(260)) { if (initialState == At.All) -it / 12 else it / 4 } + fadeOut(tween(180)))
        }, label = "screen") { a ->
            when (a) {
                At.All -> All(pages, today, busy, thrown, { go(At.One(it)) }, door)
                At.Speaking -> Speaking(live, door.stop)
                is At.One -> pages.find { it.id == a.id }?.let { p -> One(p, today, busy == p.id, playing?.takeIf { it.first == p.id }?.second, p.id in voices, { go(At.All) }, door) } ?: Box(Modifier.fillMaxSize())
            }
        }
    }
}

// ---- while you speak ------------------------------------------------------------------------------------------

@Composable
private fun Speaking(live: Desk.Live?, stop: () -> Unit) {
    val c = LocalContext.current; val buzz = rememberBuzz()
    // the last words stay on the sheet while the screen changes
    var last by remember { mutableStateOf(live) }; if (live != null) last = live
    val id = last?.id ?: wall(); val target = remember(last?.text) { Latin.of(last?.text ?: "") }
    var shown by remember(id) { mutableStateOf(target) }; var letter by remember { mutableStateOf<Char?>(null) }
    var clock by remember { mutableStateOf(Page.length(wall() - id)) }
    LaunchedEffect(id) { while (true) { clock = Page.length(wall() - id); delay(1000 - Math.floorMod(wall() - id, 1000L) + 5) } }
    // the red dot grows with the voice: it hears you, also before the first word is there
    var loud by remember { mutableStateOf(0f) }; LaunchedEffect(live != null) { while (live != null) { loud += (Desk.level - loud) * .5f; delay(60) }; loud = 0f }
    LaunchedEffect(target) { // letter by letter, faster if it's behind
        if (!target.startsWith(shown)) shown = target.commonPrefixWith(shown)
        while (shown.length < target.length) { shown = target.substring(0, (shown.length + 1 + (target.length - shown.length) / 25).coerceAtMost(target.length)); letter = shown.last().takeIf { it != ' ' }; delay(38) }
        letter = null
    }
    val rise = remember { Animatable(0f) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wpx = constraints.maxWidth.toFloat(); val hpx = constraints.maxHeight.toFloat(); val k = wpx / 412f; val m = 510f * k; val x = -49f * k; val y = hpx - m * TypeArt.HIGH; val line = 36f * k
        val paint = remember(k) { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { typeface = TypeArt.face(c); textSize = 23f * k; color = TypeArt.INK; isSubpixelText = true } }
        val head = remember(k) { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { typeface = com.stickerbook.app.todo.TodoFonts.monoMedium(c); textSize = 12f * k; color = TypeArt.MUTED; letterSpacing = .04f } }
        val from = if (shown.length < 1500) 0 else ((shown.length - 1000) / 500 * 500).let { shown.indexOf(' ', it).coerceAtLeast(it) }
        val lines = remember(shown, k) { TodoArt.wrap(shown.substring(from), paint, 20.6f * m / 35f - 38f * k) }
        // a new line pushes the sheet up
        val lineAt = shown.length - (lines.lastOrNull()?.length ?: 0); val seen = remember(id) { intArrayOf(lineAt) }
        LaunchedEffect(lineAt) { if (lineAt > seen[0]) { rise.snapTo(1f); rise.animateTo(0f, tween(170)) }; seen[0] = lineAt }
        val px = m.toInt()
        remember(px) { listOf(R.drawable.type_back, R.drawable.type_live, R.drawable.type_keys_a, R.drawable.type_keys_b).forEach { TypeArt.layer(c, it, px) } }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) { drawIntoCanvas { TypeArt.back(it.nativeCanvas, c, x, y, m, px) } }
        Canvas(Modifier.fillMaxSize().graphicsLayer().semantics { contentDescription = shown }) {
            drawIntoCanvas { cv -> TypeArt.sheet(cv.nativeCanvas, x, y, m, -20f * k) { r ->
                val base = r.bottom - 11f * k - line * .27f + rise.value * line
                for (i in lines.indices) { val ly = base - line * (lines.size - 1 - i); if (ly > -line) cv.nativeCanvas.drawText(lines[i], r.left + 24f * k, ly, paint) }
                if (from == 0) cv.nativeCanvas.drawText(Page.whole(Page(id).at), r.left + 24f * k, base - line * lines.size - 10f * k, head)
            } }
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) { drawIntoCanvas { TypeArt.front(it.nativeCanvas, c, x, y, m, true, px); TypeArt.bar(it.nativeCanvas, c, wpx / 2, y + m * TypeArt.bar(true), "STOP", true, 15f * k) } }
        Canvas(Modifier.fillMaxSize()) { drawIntoCanvas { cv -> letter?.let { l -> TypeArt.key(l)?.let { TypeArt.press(cv.nativeCanvas, c, x, y, m, it, px) } }; TypeArt.plate(cv.nativeCanvas, c, wpx / 2, y + m * TypeArt.PLATE, clock, true, k * 1.12f, loud) } }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(maxHeight - with(androidx.compose.ui.platform.LocalDensity.current) { (y + m * TypeArt.PLATE).toDp() })
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Stop", role = Role.Button) { buzz(Buzz.Tick); stop() }.semantics { contentDescription = "Stop" })
    }
}

// ---- one page -------------------------------------------------------------------------------------------------

private fun DrawScope.paperOn() { drawRect(Sheet); drawRect(Brush.linearGradient(listOf(Color(0x22FFFFFF), Color.Transparent, Color(0x12000000)), Offset.Zero, Offset(size.width, size.height * .4f))) }

@Composable
private fun One(p: Page, today: LocalDate, busy: Boolean, at: Long?, voice: Boolean, back: () -> Unit, door: PagesDoor) {
    val buzz = rememberBuzz(); val fall = remember(p.id) { Animatable(0f) }; var leaving by remember(p.id) { mutableStateOf<List<Todo>?>(null) }
    val stub = leaving ?: p.todo.takeIf { p.torn < 0 && it.isNotEmpty() }
    LaunchedEffect(leaving) { if (leaving != null) { fall.animateTo(1f, tween(480, easing = FastOutLinearInEasing)); leaving = null; fall.snapTo(0f) } }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Box(Modifier.height(44.dp).clickable(remember { MutableInteractionSource() }, null, onClick = back).padding(horizontal = 24.dp), contentAlignment = Alignment.CenterStart) { Text("‹ ALL PAGES", style = mono(12f, Mut, .08f)) }
        BoxWithConstraints(Modifier.weight(1f)) {
            val room = maxHeight - 16.dp
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
                Column(Modifier.fillMaxWidth().heightIn(min = room)) {
                    Column(Modifier.fillMaxWidth().weight(1f).drawBehind { paperOn() }.padding(start = 26.dp, end = 20.dp, top = 26.dp, bottom = 24.dp)) {
                        Row { Text(Page.whole(p.at), Modifier.weight(1f), style = small(12f)); Text(if (at != null) "${Page.length(at)} / ${Page.length(p.ms)}" else Page.length(p.ms), style = small(12f, if (at != null) Ribbon else Pencil)) }
                        Spacer(Modifier.height(20.dp))
                        if (p.stage == 2) Title(p, door) else Text(if (busy) "One moment…" else "Not typed out yet", style = typed(26f, 34f, Pencil))
                        if (p.short.isNotEmpty()) Text(p.short, Modifier.padding(top = 14.dp), style = typed(17f, 27f))
                        Text("- - - - - - - - - - - - - -", Modifier.padding(top = 16.dp, bottom = 10.dp), style = typed(15f, 18f, Pencil).copy(letterSpacing = 3.sp), maxLines = 1, softWrap = false)
                        val words = remember(p.said, p.todo) { ribbon(p.said, p.todo.map { it.words }) }
                        Text(words, style = typed(16f, 28f))
                        if (p.torn >= 0 && leaving == null) Text(if (p.torn == 1) "1 TASK TORN OFF" else "${p.torn} TASKS TORN OFF", Modifier.padding(top = 22.dp), style = small(11f))
                    }
                    if (stub != null) Column(Modifier.fillMaxWidth().graphicsLayer {
                        val f = fall.value; translationY = f * size.height * 1.6f; rotationZ = f * 7f; alpha = 1f - f * f
                    }.drawBehind {
                        paperOn(); drawLine(Type.copy(alpha = .33f), Offset.Zero, Offset(size.width, 0f), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
                    }.padding(top = 14.dp, bottom = 14.dp)) {
                        stub.forEachIndexed { i, t -> Line(t, today, { buzz(Buzz.Tick); door.change(p.id) { x -> x.copy(todo = x.todo.mapIndexed { n, o -> if (n == i) o.copy(on = !o.on) else o }) } }) { door.day(p, i) } }
                    }
                }
                Text("THROW THIS PAGE AWAY", Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).clip(CircleShape).clickable { buzz(Buzz.Tick); door.throwAway(p) }.padding(horizontal = 20.dp, vertical = 16.dp), style = mono(11f, Mut, .08f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (voice) Round(if (at != null) "Pause" else "Play what was said", { door.play(p) }) { if (at != null) { val w = size.width; drawLine(it, Offset(w * .36f, w * .3f), Offset(w * .36f, w * .7f), w * .11f, StrokeCap.Round); drawLine(it, Offset(w * .64f, w * .3f), Offset(w * .64f, w * .7f), w * .11f, StrokeCap.Round) } else {
                val w = size.width; drawPath(Path().apply { moveTo(w * .34f, w * .24f); lineTo(w * .76f, w * .5f); lineTo(w * .34f, w * .76f); close() }, it); drawPath(Path().apply { moveTo(w * .34f, w * .24f); lineTo(w * .76f, w * .5f); lineTo(w * .34f, w * .76f); close() }, it, style = Stroke(w * .08f, join = StrokeJoin.Round)) } }
            val n = stub?.count { it.on } ?: 0
            if (stub == null) PillKey("SPEAK AGAIN", Modifier.weight(1f), high = 56.dp, onClick = door.speak)
            else PillKey(if (n > 0) "TEAR OFF · $n TO TASKS" else "TEAR OFF · KEEP NONE", Modifier.weight(1f), high = 56.dp) { if (leaving == null) { buzz(Buzz.Thud); leaving = p.todo; door.tear(p) } }
        }
    }
}

@Composable
private fun Title(p: Page, door: PagesDoor) {
    var t by remember(p.id, p.stage) { mutableStateOf(p.name) }; val focus = LocalFocusManager.current
    BasicTextField(t, { v -> t = v.replace("\n", ""); door.change(p.id) { it.copy(title = t.trim()) } }, Modifier.fillMaxWidth().semantics { contentDescription = "Title" }, textStyle = typed(26f, 34f), cursorBrush = SolidColor(Ribbon),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { focus.clearFocus() })
}

private fun ribbon(said: String, quotes: List<String>): AnnotatedString = buildAnnotatedString { append(said); for (r in Red.all(said, quotes)) addStyle(SpanStyle(Ribbon), r.first, r.last + 1) }

@Composable
private fun Line(t: Todo, today: LocalDate, tick: () -> Unit, day: () -> Unit) {
    val due = Page.due(t, today)
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Checkbox, onClick = tick).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(24.dp).semantics { contentDescription = if (t.on) "Goes to Tasks" else "Stays here" }) {
                val r = size.width / 2 - 1.dp.toPx(); if (t.on) { drawCircle(Type, r); val w = size.width; drawPath(Path().apply { moveTo(w * .3f, w * .52f); lineTo(w * .45f, w * .66f); lineTo(w * .71f, w * .37f) }, Sheet, style = Stroke(w * .09f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } else drawCircle(Type, r, style = Stroke(1.8.dp.toPx()))
            }
            Text(t.text, Modifier.padding(start = 13.dp, top = 4.dp), style = typed(17f, 23f), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.heightIn(min = 48.dp).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Change the day", onClick = day).padding(start = 12.dp, end = 20.dp), contentAlignment = Alignment.CenterEnd) { Text(due.ifEmpty { "+ DAY" }, style = small(11f, if (due.isEmpty()) Pencil.copy(alpha = .75f) else Pencil)) }
    }
}

@Composable
private fun Round(label: String, onClick: () -> Unit, side: Int = 56, icon: DrawScope.(Color) -> Unit) {
    val src = remember { MutableInteractionSource() }; val ink = Ink
    Box(Modifier.then(rememberPressScale(src)).size(side.dp).clip(CircleShape).background(Paper).clickable(src, null, onClickLabel = label, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Canvas(Modifier.size(24.dp)) { icon(ink) } }
}

// ---- everything you said --------------------------------------------------------------------------------------

@Composable
private fun All(pages: List<Page>, today: LocalDate, busy: Long?, thrown: Boolean, open: (Long) -> Unit, door: PagesDoor) {
    var find by remember { mutableStateOf<String?>(null) }; val q = find?.trim().orEmpty()
    val shown = remember(pages, q) { if (q.isEmpty()) pages else pages.filter { p -> listOf(p.title, p.short, p.said, p.heard).any { it.contains(q, true) } } }
    BackHandler(find != null) { find = null }
    val bg = Bg; val buzz = rememberBuzz(); val safe = WindowInsets.systemBars.asPaddingValues()
    Box(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(top = safe.calculateTopPadding() + 12.dp, start = 24.dp, end = 24.dp, bottom = 10.dp).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (find == null) Text("Pages", style = sans(29, Ink, FontWeight.SemiBold)) else {
                        val f = remember { FocusRequester() }; LaunchedEffect(Unit) { f.requestFocus() }
                        Box { if (find!!.isEmpty()) Text("A word you said", style = sans(24, Mut)); BasicTextField(find!!, { find = it }, Modifier.fillMaxWidth().focusRequester(f).semantics { contentDescription = "Find a page" }, textStyle = sans(24, Ink), singleLine = true, cursorBrush = SolidColor(com.stickerbook.app.todo.Red)) }
                    }
                    val week = pages.count { !it.at.toLocalDate().isBefore(today.minusDays((today.dayOfWeek.value - 1).toLong())) }
                    Text(if (q.isNotEmpty()) "${shown.size} FOUND" else "${pages.size} ${if (pages.size == 1) "PAGE" else "PAGES"}" + if (week > 0) " · $week THIS WEEK" else "", Modifier.padding(top = 4.dp), style = mono(12f, Mut, .06f))
                }
                if (pages.isNotEmpty()) Round(if (find == null) "Find a page" else "Close", { find = if (find == null) "" else null }, 52) { c ->
                    val w = size.width; val s = w * .085f
                    if (find == null) { drawCircle(c, w * .29f, Offset(w * .43f, w * .43f), style = Stroke(s)); drawLine(c, Offset(w * .65f, w * .65f), Offset(w * .87f, w * .87f), s, StrokeCap.Round) } else { drawLine(c, Offset(w * .24f, w * .24f), Offset(w * .76f, w * .76f), s, StrokeCap.Round); drawLine(c, Offset(w * .76f, w * .24f), Offset(w * .24f, w * .76f), s, StrokeCap.Round) }
                }
            }
            if (pages.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) { Column(Modifier.fillMaxWidth().padding(top = 10.dp).height(220.dp).drawBehind { paperOn() }.padding(24.dp)) { Text("Say it, and it is typed.", style = typed(21f, 28f)); Text("What there is to do is found for you, and you tear it off to Tasks.", Modifier.padding(top = 12.dp), style = typed(16f, 25f, Pencil)) } }
            else LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 110.dp + safe.calculateBottomPadding()), verticalArrangement = Arrangement.spacedBy((-92).dp)) {
                itemsIndexed(shown, key = { _, p -> p.id }) { i, p -> Lying(p, today, busy == p.id, listOf(-.5f, .6f, -.3f, .5f, -.6f)[(p.id / 1000 % 5).toInt()], i % 2, i == 0, i == shown.lastIndex) { open(p.id) } }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(150.dp + safe.calculateBottomPadding()).background(Brush.verticalGradient(0f to bg.copy(alpha = 0f), .55f to bg)))
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = safe.calculateBottomPadding() + 18.dp, start = 46.dp, end = 46.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (thrown) Row(Modifier.padding(bottom = 14.dp).clip(CircleShape).background(Ink).clickable(onClick = door.undo).padding(horizontal = 20.dp, vertical = 13.dp)) { Text("PAGE THROWN AWAY · ", style = mono(11f, Bg.copy(alpha = .7f), .06f)); Text("UNDO", style = mono(11f, Bg, .06f)) }
            val src = remember { MutableInteractionSource() }
            Box(Modifier.then(rememberPressScale(src, .97f)).fillMaxWidth().height(66.dp).clickable(src, null, role = Role.Button) { buzz(Buzz.Tick); door.speak() }.drawBehind {
                val r = CornerRadius(24.dp.toPx()); val h = size.height - 5.dp.toPx()
                drawRoundRect(Color(0xFF6E695C), Offset(0f, 5.dp.toPx()), Size(size.width, h), r); drawRoundRect(Brush.verticalGradient(0f to Color(0xFFF6F1E2), .6f to Color(0xFFE4DEC9), 1f to Color(0xFFBDB7A3), endY = h), Offset.Zero, Size(size.width, h), r)
            }.padding(bottom = 5.dp), contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(24.dp)) { val w = size.width; drawRoundRect(Type, Offset(w * .36f, w * .08f), Size(w * .28f, w * .5f), CornerRadius(w * .14f)); drawArc(Type, 0f, 180f, false, Offset(w * .22f, w * .16f), Size(w * .56f, w * .58f), style = Stroke(w * .08f, cap = StrokeCap.Round)); drawLine(Type, Offset(w * .5f, w * .76f), Offset(w * .5f, w * .92f), w * .08f, StrokeCap.Round) }
                    Text("SPEAK", Modifier.padding(start = 12.dp), style = mono(14f, Type, .14f))
                }
            }
        }
    }
}

/** A page in the pile: its upper part, the next lies over the rest. */
@Composable
private fun Lying(p: Page, today: LocalDate, busy: Boolean, turn: Float, shift: Int, first: Boolean, last: Boolean, open: () -> Unit) {
    Column(Modifier.offset(x = (shift * 4).dp).fillMaxWidth().height(220.dp).graphicsLayer { rotationZ = turn; shadowElevation = 8.dp.toPx(); shape = RoundedCornerShape(2.dp) }.drawBehind {
        val s = 14.dp.toPx(); if (!first) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x3D000000)), -s, 0f), Offset(0f, -s), Size(size.width, s)) // on the page under it
        paperOn(); drawLine(Color(0x88FFFFFF), Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())
    }
        .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Open", onClick = open).padding(start = 24.dp, end = 20.dp, top = 20.dp)) {
        Row { Text("${Page.moment(p.at, today)} · ${Page.length(p.ms)}", Modifier.weight(1f), style = small(11.5f)); Text(if (busy) "ONE MOMENT" else if (p.stage < 2) "NOT TYPED OUT YET" else if (p.open > 0) "${p.open} TO DO" else "", style = small(11.5f, if (p.open > 0) Type else Pencil)) }
        Text(p.name.ifEmpty { "No words" }, Modifier.padding(top = 13.dp).widthIn(max = 290.dp), style = typed(21f, 28f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (last && p.short.isNotEmpty()) Text(p.short, Modifier.padding(top = 10.dp), style = typed(15f, 23f, Pencil), maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}
