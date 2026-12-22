package com.stickerbook.app.todo

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.stickerbook.app.R
import com.stickerbook.app.ui.Buzz
import com.stickerbook.app.ui.Motion
import com.stickerbook.app.ui.Sfx
import com.stickerbook.app.ui.Tone
import com.stickerbook.app.ui.rememberBuzz
import com.stickerbook.app.ui.rememberPressScale
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// "Dial": warm grey hardware, mono labels, one red dot. The same colours as the widget (see Pal).
private val P: Pal get() = Pal.of(!Tone.light).at(TodoArt.hourNow())
private val Bg: Color get() = Color(P.bg)
private val Paper: Color get() = Color(P.paper)
private val Ink: Color get() = Color(P.ink)
private val Mut: Color get() = Color(P.mut)
private val Rule: Color get() = Color(P.rule)
private val Track: Color get() = Color(P.track)
private val Knob: Color get() = Color(P.knob)
private val Red: Color get() = Color(P.red)

private val Sans = FontFamily(
    Font(R.font.jakarta_regular, FontWeight.Normal),
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_semibold, FontWeight.SemiBold),
)
private val Mono = FontFamily(
    Font(R.font.dmmono_regular, FontWeight.Normal),
    Font(R.font.dmmono_medium, FontWeight.Medium),
)

private fun sans(size: Int, color: Color, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Sans, fontWeight = weight, fontSize = size.sp, color = color)

private fun mono(size: Int, color: Color, spacing: Float = 0.08f) =
    TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = size.sp, color = color, letterSpacing = spacing.em)

/** Days until next Saturday (a week if it's Saturday today). */
private fun weekendDays(): Int {
    val dow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
    val d = (Calendar.SATURDAY - dow + 7) % 7
    return if (d == 0) 7 else d
}

private fun two(n: Int) = "%02d".format(n)

/**
 * The Tasks app, in the widget's "Dial + Spec sheet" look: a dial for the day, a slider between the three lists,
 * numbered rows and a command-line bar. [all] holds every task; [onCommit] makes a change to it. [day] is today's date.
 */
@Composable
fun TasksScreen(
    all: List<Task>,
    day: String,
    tab: String,
    onTab: (String) -> Unit,
    onCommit: ((List<Task>) -> List<Task>) -> Unit,
    pickDate: (String?, (String) -> Unit) -> Unit,
) {
    val buzz = rememberBuzz()
    var editing by remember { mutableStateOf<Task?>(null) }
    var undo by remember { mutableStateOf<Pair<List<IndexedValue<Task>>, String>?>(null) }
    LaunchedEffect(undo) { if (undo != null) { delay(4500); undo = null } }

    val current = TodoStore.shown(all, tab)
    val counts = Lists.all.associateWith { l -> TodoStore.shown(all, l).count { !it.done } }
    val entered = remember { MutableTransitionState(false).apply { targetState = true } }
    var lastEdit by remember { mutableStateOf<Task?>(null) }
    if (editing != null) lastEdit = editing

    fun replace(t: Task) = onCommit { l -> l.map { if (it.id == t.id) t else it } }
    fun remove(ids: Set<String>, what: String) {
        undo = all.withIndex().filter { it.value.id in ids } to what
        onCommit { l -> l.filter { it.id !in ids } }
        Sfx.peel(); buzz(Buzz.Lift)
    }

    @Composable
    fun ListBody(t: String) {
        val items = TodoStore.shown(all, t)
        val pending = items.filter { !it.done }
        val done = items.filter { it.done }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 170.dp),
        ) {
            if (items.isEmpty()) item(key = "empty") { Empty(t) }
            itemsIndexed(pending, key = { _, it -> it.id }) { i, task ->
                TaskRow(
                    i + 1, task, t, Modifier.animateItem(),
                    onToggle = { replace(task.copy(done = !task.done)) },
                    onPriority = { replace(task.copy(priority = !task.priority)) },
                    onOpen = { editing = task },
                )
            }
            if (done.isNotEmpty()) {
                item(key = "done-header") {
                    Row(Modifier.fillMaxWidth().animateItem().padding(start = 22.dp, end = 10.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("DONE · ${two(done.size)}", style = mono(10, Mut, 0.12f), modifier = Modifier.weight(1f))
                        Text(
                            "CLEAR", style = mono(10, Red, 0.12f),
                            modifier = Modifier.clip(RoundedCornerShape(12.dp))
                                .clickable { remove(done.map { it.id }.toSet(), if (done.size == 1) "1 task cleared" else "${done.size} tasks cleared") }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
                itemsIndexed(done, key = { _, it -> it.id }) { i, task ->
                    TaskRow(
                        pending.size + i + 1, task, t, Modifier.animateItem(),
                        onToggle = { replace(task.copy(done = !task.done)) },
                        onPriority = { replace(task.copy(priority = !task.priority)) },
                        onOpen = { editing = task },
                    )
                }
            }
        }
    }

    val imeUp = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    Box(Modifier.fillMaxSize()) {
        Backdrop()
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // the top of the screen eases in from above when the app opens
            AnimatedVisibility(
                entered,
                enter = fadeIn(tween(420)) + slideInVertically(tween(520, easing = FastOutSlowInEasing)) { -it / 5 },
            ) {
                Column {
                    Header(current, day, tab, imeUp)
                    Box(Modifier.padding(horizontal = 22.dp, vertical = 10.dp)) {
                        ListSlider(tab, counts) { buzz(Buzz.Tick); onTab(it) }
                    }
                }
            }
            // the lists slide past each other as you switch, in the direction of the switch
            AnimatedContent(
                tab, Modifier.weight(1f).fillMaxWidth(), label = "list",
                transitionSpec = {
                    val dir = if (Lists.all.indexOf(targetState) > Lists.all.indexOf(initialState)) 1 else -1
                    (slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { w -> w / 5 * dir } + fadeIn(tween(280)))
                        .togetherWith(slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { w -> -w / 5 * dir } + fadeOut(tween(160)))
                },
            ) { t -> ListBody(t) }
        }

        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding().navigationBarsPadding().padding(12.dp)) {
            AnimatedVisibility(
                entered,
                enter = fadeIn(tween(420, delayMillis = 160)) + slideInVertically(tween(520, delayMillis = 160, easing = FastOutSlowInEasing)) { it },
            ) {
                Composer(tab, pickDate) { title, priority, routine, due ->
                    var list = tab
                    var d = if (tab == Lists.UPCOMING) due else null
                    if (list == Lists.UPCOMING && d != null && d <= TodoStore.today()) { list = Lists.TODAY; d = null }
                    val new = Task(TodoStore.newId(), title, routine = routine && list == Lists.TODAY, list = list, priority = priority, due = d)
                    onCommit { it + new }
                    Sfx.slap(); buzz(Buzz.Confirm)
                }
            }
        }

        AnimatedVisibility(
            undo != null, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 10.dp),
            enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it },
        ) {
            Row(
                Modifier.shadow(8.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp)).background(Ink).padding(start = 18.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text((undo?.second ?: "").uppercase(), style = mono(11, Paper, 0.08f))
                Text(
                    "UNDO", style = mono(11, Color(0xFFFF7A5C), 0.12f),
                    modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(16.dp))
                        .clickable { undo?.let { u -> onCommit { l -> TodoStore.putBack(l, u.first) }; buzz(Buzz.Confirm) }; undo = null }
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                )
            }
        }

        AnimatedVisibility(editing != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(200))) {
            lastEdit?.let { t ->
                EditSheet(
                    t, counts, pickDate,
                    onSave = { replace(it); editing = null; buzz(Buzz.Confirm) },
                    onDelete = { editing = null; remove(setOf(t.id), "Task deleted") },
                    onClose = { editing = null },
                )
            }
        }
    }
}

/** The warm grey board with its dot grid. */
@Composable
private fun Backdrop() {
    val bg = Bg
    val dot = Ink.copy(alpha = if (Tone.light) 0.15f else 0.07f)
    Canvas(Modifier.fillMaxSize()) {
        drawRect(bg)
        val step = 20.dp.toPx()
        val pts = ArrayList<Offset>()
        var y = step / 2
        while (y < size.height) { var x = step / 2; while (x < size.width) { pts.add(Offset(x, y)); x += step }; y += step }
        drawPoints(pts, PointMode.Points, dot, strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
    }
}

/** The dial, drawn by the same code as the widget's. [dial] is its width. */
@Composable
private fun DialView(dial: androidx.compose.ui.unit.Dp, frac: Float?, big: String, small: String?, hour: Float) {
    val ctx = LocalContext.current
    val pal = P
    val f by animateFloatAsState(frac ?: 0f, tween(650, easing = FastOutSlowInEasing), label = "dial")
    Canvas(Modifier.size(dial)) {
        drawIntoCanvas { c -> TodoArt.drawDial(c.nativeCanvas, ctx, this.size.width / 2f, this.size.height / 2f, this.size.width, if (frac == null) null else f, big, small, hour, pal) }
    }
}

@Composable
private fun Header(items: List<Task>, day: String, tab: String, small: Boolean) {
    val date = remember(day) { SimpleDateFormat("EEE dd.MM.yy", Locale.getDefault()).format(Date()).uppercase() }
    val hour = remember { TodoArt.hourNow() }
    val (frac, big, sub) = TodoArt.dialText(tab, items)
    val d by animateDpAsState(if (small) 64.dp else 190.dp, tween(320, easing = FastOutSlowInEasing), label = "dialSize")
    Column(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("TASKS / ${two(Lists.all.indexOf(tab) + 1)}", style = mono(10, Mut, 0.12f))
            Text(date, style = mono(10, Mut, 0.12f))
        }
        Spacer(Modifier.height(if (small) 6.dp else 14.dp))
        DialView(d, frac, big, if (small) null else sub, hour)
    }
}

/** Today / Upcoming / Anytime as a slider: the knob glides to the list you pick. */
@Composable
private fun ListSlider(tab: String, counts: Map<String, Int>, onPick: (String) -> Unit) {
    val idx = Lists.all.indexOf(tab).coerceAtLeast(0)
    val at by animateFloatAsState(idx.toFloat(), Motion.settle(), label = "tabs")
    BoxWithConstraints(Modifier.fillMaxWidth().height(40.dp).clip(CircleShape).background(Track)) {
        val segW = maxWidth / Lists.all.size
        Box(
            Modifier.offset { IntOffset((segW.toPx() * at).roundToInt(), 0) }.width(segW).fillMaxHeight().padding(3.dp)
                .shadow(2.dp, CircleShape).background(Knob, CircleShape),
        )
        Row(Modifier.fillMaxSize()) {
            Lists.all.forEach { l ->
                val on = l == tab
                val c by animateColorAsState(if (on) Ink else Mut, tween(200), label = "tabText")
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                        .clickable(remember { MutableInteractionSource() }, null) { if (!on) onPick(l) },
                    contentAlignment = Alignment.Center,
                ) { Text("${Lists.label(l).uppercase()} ${two(counts[l] ?: 0)}", style = mono(10, c, 0.08f), maxLines = 1) }
            }
        }
    }
}

@Composable
private fun Empty(tab: String) {
    Column(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 36.dp)) {
        Text(
            when (tab) { Lists.UPCOMING -> "Nothing ahead"; Lists.ANYTIME -> "A blank page"; else -> "All clear" },
            style = sans(24, Ink, FontWeight.SemiBold),
        )
        Text(
            when (tab) {
                Lists.UPCOMING -> "00 TASKS. PICK A DATE AND IT MOVES TO TODAY ON ITS DAY_"
                Lists.ANYTIME -> "00 TASKS. THINGS FOR SOME DAY, NO DATE_"
                else -> "00 TASKS. ADD WHAT YOU WANT DONE TODAY_"
            },
            style = mono(10, Mut, 0.1f), modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun CheckCircle(done: Boolean, onClick: () -> Unit) {
    val k by animateFloatAsState(if (done) 1f else 0f, Motion.pop(), label = "check")
    val ink = Ink; val cut = Paper
    Box(Modifier.size(46.dp).clickable(remember { MutableInteractionSource() }, null, onClick = onClick), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(22.dp)) {
            val r = size.minDimension / 2
            drawCircle(ink, r - 0.9.dp.toPx(), style = Stroke(1.7.dp.toPx()))
            if (k > 0.01f) {
                drawCircle(ink, r * k.coerceAtMost(1.08f))
                val p = Path().apply {
                    moveTo(r - r * 0.42f, r + r * 0.02f); lineTo(r - r * 0.12f, r + r * 0.34f); lineTo(r + r * 0.44f, r - r * 0.32f)
                }
                drawPath(p, cut.copy(alpha = k.coerceIn(0f, 1f)), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            }
        }
    }
}

/** "P1": off it is an outline, on it fills red. */
@Composable
private fun PriorityTag(on: Boolean, onClick: () -> Unit) {
    val k by animateFloatAsState(if (on) 1f else 0f, Motion.pop(), label = "priority")
    val kk = k.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier.size(width = 36.dp, height = 28.dp).clip(shape).background(lerp(Color.Transparent, Red, kk))
            .border(1.dp, lerp(Mut.copy(alpha = 0.55f), Red, kk), shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text("P1", style = mono(10, lerp(Mut, Color.White, kk), 0.06f)) }
}

@Composable
private fun TaskRow(n: Int, t: Task, tab: String, modifier: Modifier, onToggle: () -> Unit, onPriority: () -> Unit, onOpen: () -> Unit) {
    val buzz = rememberBuzz()
    val src = remember { MutableInteractionSource() }
    val textColor by animateColorAsState(if (t.done) Mut else Ink, tween(260), label = "rowText")
    val rule = Rule
    Row(
        modifier.fillMaxWidth().then(rememberPressScale(src, 0.985f))
            .drawBehind { drawLine(rule, Offset(22.dp.toPx(), 0f), Offset(size.width - 22.dp.toPx(), 0f), 1.dp.toPx()) }
            .clickable(src, null) { onOpen() }
            .padding(start = 22.dp, end = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(two(n), style = mono(9, Mut, 0.04f), modifier = Modifier.width(22.dp))
        CheckCircle(t.done) { buzz(if (t.done) Buzz.Tick else Buzz.Confirm); onToggle() }
        Column(Modifier.weight(1f).padding(start = 4.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
            Text(
                t.title, maxLines = 3, overflow = TextOverflow.Ellipsis,
                style = sans(16, textColor, FontWeight.Medium).copy(textDecoration = if (t.done) TextDecoration.LineThrough else null, fontWeight = if (t.done) FontWeight.Normal else FontWeight.Medium),
            )
            val due = if (tab == Lists.UPCOMING) TodoStore.dueLabel(t.due) else null
            val meta = listOfNotNull(due?.uppercase(), if (t.routine) "ROUTINE" else null).joinToString("  ·  ")
            if (meta.isNotEmpty()) Text(meta, style = mono(9, Mut, 0.1f), modifier = Modifier.padding(top = 3.dp))
        }
        PriorityTag(t.priority) { buzz(Buzz.Tick); onPriority() }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    val buzz = rememberBuzz()
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    val bg by animateColorAsState(if (on) Ink else Color.Transparent, tween(180), label = "chipBg")
    val fg by animateColorAsState(if (on) Paper else Ink, tween(180), label = "chipFg")
    Box(
        Modifier.then(rememberPressScale(src, 0.94f)).height(32.dp).clip(shape).background(bg).border(1.dp, Ink.copy(alpha = if (on) 1f else 0.5f), shape)
            .clickable(src, null) { buzz(Buzz.Tick); onClick() }.padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = mono(10, fg, 0.08f), maxLines = 1) }
}

/** When an Upcoming task is due: quick picks, or any date. */
@Composable
private fun DueChips(due: String?, pickDate: (String?, (String) -> Unit) -> Unit, onDue: (String) -> Unit) {
    val presets = listOf("TOMORROW" to TodoStore.inDays(1), "WEEKEND" to TodoStore.inDays(weekendDays()), "NEXT WEEK" to TodoStore.inDays(7))
    presets.forEach { (label, d) -> Chip(label, due == d) { onDue(d) } }
    val custom = due != null && presets.none { it.second == due }
    Chip(if (custom) (TodoStore.dueLabel(due) ?: "PICK A DATE").uppercase() else "PICK A DATE", custom) { pickDate(due) { onDue(it) } }
}

/** The command line at the bottom: `> add to today_`, a P1 switch, and the round + button. */
@Composable
private fun Composer(tab: String, pickDate: (String?, (String) -> Unit) -> Unit, onAdd: (String, Boolean, Boolean, String?) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var priority by remember(tab) { mutableStateOf(false) }
    var routine by remember(tab) { mutableStateOf(false) }
    var due by remember(tab) { mutableStateOf<String?>(if (tab == Lists.UPCOMING) TodoStore.inDays(1) else null) }
    val buzz = rememberBuzz()
    fun submit() {
        val t = text.trim()
        if (t.isEmpty()) { buzz(Buzz.Reject); return }
        onAdd(t, priority, routine, due)
        text = ""; priority = false; routine = false
    }
    val addSrc = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(30.dp)
    Column(Modifier.fillMaxWidth().shadow(6.dp, shape).clip(shape).background(Knob).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(">", style = mono(16, Red, 0f))
            BasicTextField(
                text, { text = it },
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 12.dp),
                textStyle = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Normal, fontSize = 14.sp, color = Ink),
                cursorBrush = SolidColor(Ink), singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                decorationBox = { inner ->
                    Box {
                        if (text.isEmpty()) Text("add to ${Lists.label(tab).lowercase()}_", style = TextStyle(fontFamily = Mono, fontSize = 14.sp, color = Mut))
                        inner()
                    }
                },
            )
            PriorityTag(priority) { buzz(Buzz.Tick); priority = !priority }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.then(rememberPressScale(addSrc, 0.88f)).size(46.dp).clip(CircleShape).background(Ink)
                    .clickable(addSrc, null) { submit() },
                contentAlignment = Alignment.Center,
            ) {
                val c = Paper
                Canvas(Modifier.size(16.dp)) {
                    val s = size.width; val w = 2.2.dp.toPx()
                    drawLine(c, Offset(s / 2, 0f), Offset(s / 2, s), w, StrokeCap.Round)
                    drawLine(c, Offset(0f, s / 2), Offset(s, s / 2), w, StrokeCap.Round)
                }
            }
        }
        Crossfade(tab, animationSpec = tween(240), label = "chips") { tb ->
            if (tb == Lists.ANYTIME) Spacer(Modifier.height(2.dp))
            else Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 0.dp, top = 4.dp, bottom = 4.dp, end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (tb == Lists.TODAY) Chip("ROUTINE", routine) { routine = !routine }
                if (tb == Lists.UPCOMING) DueChips(due, pickDate) { due = it }
            }
        }
    }
}

/** Tap a task: a sheet to rename it, move it to another list, set priority, routine or date, or delete it. */
@Composable
private fun AnimatedVisibilityScope.EditSheet(
    t: Task, counts: Map<String, Int>, pickDate: (String?, (String) -> Unit) -> Unit,
    onSave: (Task) -> Unit, onDelete: () -> Unit, onClose: () -> Unit,
) {
    var title by remember(t.id) { mutableStateOf(t.title) }
    var list by remember(t.id) { mutableStateOf(t.list) }
    var priority by remember(t.id) { mutableStateOf(t.priority) }
    var routine by remember(t.id) { mutableStateOf(t.routine) }
    var due by remember(t.id) { mutableStateOf(t.due) }
    BackHandler { onClose() }
    fun save() {
        val v = title.trim()
        if (v.isEmpty()) { onClose(); return }
        var l = list
        var d = if (l == Lists.UPCOMING) due else null
        if (l == Lists.UPCOMING && d != null && d <= TodoStore.today()) { l = Lists.TODAY; d = null }
        onSave(t.copy(title = v, list = l, priority = priority, routine = routine && l == Lists.TODAY, due = d))
    }
    val shape = RoundedCornerShape(30.dp)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)).clickable(remember { MutableInteractionSource() }, null) { onClose() })
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding().navigationBarsPadding().padding(12.dp)
                .animateEnterExit(
                    enter = slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(240)),
                    exit = slideOutVertically(tween(260, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(180)),
                )
                .shadow(14.dp, shape).clip(shape).background(Paper)
                .clickable(remember { MutableInteractionSource() }, null) {}
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("EDIT TASK", style = mono(10, Mut, 0.14f), modifier = Modifier.weight(1f))
                Box(Modifier.size(8.dp).clip(CircleShape).background(Red))
            }
            BasicTextField(
                title, { title = it },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Track).padding(14.dp),
                textStyle = sans(16, Ink, FontWeight.Medium), cursorBrush = SolidColor(Ink), maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
            )
            ListSlider(list, counts) { list = it; if (it == Lists.UPCOMING && due == null) due = TodoStore.inDays(1) }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("PRIORITY P1", priority) { priority = !priority }
                if (list == Lists.TODAY) Chip("ROUTINE", routine) { routine = !routine }
                if (list == Lists.UPCOMING) DueChips(due, pickDate) { due = it }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "DELETE", style = mono(11, Red, 0.12f),
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { onDelete() }.padding(horizontal = 10.dp, vertical = 14.dp),
                )
                Spacer(Modifier.weight(1f))
                val src = remember { MutableInteractionSource() }
                Box(
                    Modifier.then(rememberPressScale(src, 0.94f)).height(46.dp).clip(RoundedCornerShape(23.dp)).background(Ink)
                        .clickable(src, null) { save() }.padding(horizontal = 28.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("SAVE", style = mono(11, Paper, 0.14f)) }
            }
        }
    }
}
