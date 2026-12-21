package com.stickerbook.app.todo

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stickerbook.app.R
import com.stickerbook.app.ui.Buzz
import com.stickerbook.app.ui.Motion
import com.stickerbook.app.ui.Sfx
import com.stickerbook.app.ui.Tone
import com.stickerbook.app.ui.drawDaylight
import com.stickerbook.app.ui.glass
import com.stickerbook.app.ui.glassInset
import com.stickerbook.app.ui.glassPick
import com.stickerbook.app.ui.nowHour
import com.stickerbook.app.ui.rememberBuzz
import com.stickerbook.app.ui.rememberPressScale
import com.stickerbook.app.ui.ui
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// The moodboard's colours: drawn dark, turned over to their light twins in light mode (see Tone).
private val Ink: Color get() = Color(0xFFF2F2F2).ui
private val Soft: Color get() = Color(0xFF8E8E93).ui
private val Paper: Color get() = if (Tone.light) Color.White else Color(0xFF1C1C20)
private val Coral = Color(0xFFFF7A66)

private val Jakarta = FontFamily(
    Font(R.font.jakarta_regular, FontWeight.Normal),
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_semibold, FontWeight.SemiBold),
)
private val Hand = FontFamily(Font(R.font.caveat_bold, FontWeight.Bold))

private fun body(size: Int, color: Color, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Jakarta, fontWeight = weight, fontSize = size.sp, color = color)

/** Days until next Saturday (a week if it's Saturday today). */
private fun weekendDays(): Int {
    val dow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
    val d = (Calendar.SATURDAY - dow + 7) % 7
    return if (d == 0) 7 else d
}

/**
 * The Tasks app: the moodboard's look (its light through the day, the dot grid, glass) around three lists.
 * [all] holds every task; [onCommit] saves a new version of it.
 */
@Composable
fun TasksScreen(
    all: List<Task>,
    tab: String,
    onTab: (String) -> Unit,
    onCommit: (List<Task>) -> Unit,
    pickDate: (String?, (String) -> Unit) -> Unit,
) {
    val buzz = rememberBuzz()
    var editing by remember { mutableStateOf<Task?>(null) }
    var undo by remember { mutableStateOf<Pair<List<Task>, String>?>(null) }
    LaunchedEffect(undo) { if (undo != null) { delay(4500); undo = null } }

    val count = TodoStore.shown(all, tab).count { !it.done }
    val entered = remember { MutableTransitionState(false).apply { targetState = true } }
    var lastEdit by remember { mutableStateOf<Task?>(null) }
    if (editing != null) lastEdit = editing

    fun replace(t: Task) = onCommit(all.map { if (it.id == t.id) t else it })
    fun remove(ids: Set<String>, what: String) {
        undo = all to what
        onCommit(all.filter { it.id !in ids })
        Sfx.peel(); buzz(Buzz.Lift)
    }

    @Composable
    fun ListBody(t: String) {
        val items = TodoStore.shown(all, t)
        val pending = items.filter { !it.done }
        val done = items.filter { it.done }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 190.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (items.isEmpty()) item(key = "empty") { Empty(t) }
            items(pending, key = { it.id }) { task ->
                TaskRow(
                    task, t, Modifier.animateItem(),
                    onToggle = { replace(task.copy(done = !task.done)) },
                    onPriority = { replace(task.copy(priority = !task.priority)) },
                    onOpen = { editing = task },
                )
            }
            if (done.isNotEmpty()) {
                item(key = "done-header") {
                    Row(Modifier.fillMaxWidth().animateItem().padding(start = 10.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Done · ${done.size}", style = body(13, Soft, FontWeight.SemiBold), modifier = Modifier.weight(1f))
                        Text(
                            "Clear", style = body(13, Soft, FontWeight.SemiBold),
                            modifier = Modifier.clip(RoundedCornerShape(12.dp))
                                .clickable { remove(done.map { it.id }.toSet(), if (done.size == 1) "1 task cleared" else "${done.size} tasks cleared") }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                items(done, key = { it.id }) { task ->
                    TaskRow(
                        task, t, Modifier.animateItem(),
                        onToggle = { replace(task.copy(done = !task.done)) },
                        onPriority = { replace(task.copy(priority = !task.priority)) },
                        onOpen = { editing = task },
                    )
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Backdrop()
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // the top of the screen eases in from above when the app opens
            AnimatedVisibility(
                entered,
                enter = fadeIn(tween(420)) + slideInVertically(tween(520, easing = FastOutSlowInEasing)) { -it / 5 },
            ) {
                Column {
                    Header(count)
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        ListTabs(tab) { buzz(Buzz.Tick); onTab(it) }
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
                    onCommit(all + Task(TodoStore.newId(), title, routine = routine && list == Lists.TODAY, list = list, priority = priority, due = d))
                    Sfx.slap(); buzz(Buzz.Confirm)
                }
            }
        }

        AnimatedVisibility(
            undo != null, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 10.dp),
            enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it },
        ) {
            Row(
                Modifier.glass(RoundedCornerShape(24.dp), lift = 10.dp, thick = 0.95f).padding(start = 18.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(undo?.second ?: "", style = body(14, Ink, FontWeight.Medium))
                Text(
                    "Undo", style = body(14, Coral, FontWeight.SemiBold),
                    modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(16.dp))
                        .clickable { undo?.let { onCommit(it.first); buzz(Buzz.Confirm) }; undo = null }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                )
            }
        }

        AnimatedVisibility(editing != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(200))) {
            lastEdit?.let { t ->
                EditSheet(
                    t, pickDate,
                    onSave = { replace(it); editing = null; buzz(Buzz.Confirm) },
                    onDelete = { editing = null; remove(setOf(t.id), "Task deleted") },
                    onClose = { editing = null },
                )
            }
        }
    }
}

/** The board behind everything: the day's light and the dot grid. */
@Composable
private fun Backdrop() {
    val hour = remember { nowHour() }
    val dot = Color.White.ui.copy(alpha = 0.11f)
    Canvas(Modifier.fillMaxSize()) {
        drawDaylight(hour)
        val step = 22.dp.toPx()
        val pts = ArrayList<Offset>()
        var y = step / 2
        while (y < size.height) { var x = step / 2; while (x < size.width) { pts.add(Offset(x, y)); x += step }; y += step }
        drawPoints(pts, PointMode.Points, dot, strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round)
    }
}

@Composable
private fun Header(left: Int) {
    val date = remember {
        SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"), Locale.getDefault()).format(Date())
    }
    Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 18.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Things to do", style = body(14, Soft, FontWeight.Medium))
            Text(date, style = TextStyle(fontFamily = Hand, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 40.sp, color = Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(
            Modifier.size(58.dp).glass(CircleShape, lift = 6.dp, thick = 0.55f),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            AnimatedContent(
                left, label = "count",
                transitionSpec = {
                    val up = targetState > initialState
                    (slideInVertically(tween(260, easing = FastOutSlowInEasing)) { if (up) it / 2 else -it / 2 } + fadeIn(tween(220)))
                        .togetherWith(slideOutVertically(tween(200)) { if (up) -it / 2 else it / 2 } + fadeOut(tween(140)))
                },
            ) { n -> Text("$n", style = body(19, Ink, FontWeight.SemiBold)) }
            Text("to do", style = body(10, Soft, FontWeight.Medium))
        }
    }
}

/** A list's icon, drawn the same way as on the widget. */
@Composable
private fun ListGlyph(list: String, size: Dp, color: Color, cut: Color) {
    Canvas(Modifier.size(size)) {
        drawIntoCanvas { TodoArt.drawListIcon(it.nativeCanvas, list, this.size.width / 2, this.size.height / 2, this.size.minDimension * 0.92f, color.toArgb(), cut.toArgb()) }
    }
}

/** Today / Upcoming / Anytime, with a glass pill that slides to the chosen one (like the moodboard's settings). */
@Composable
private fun ListTabs(tab: String, onPick: (String) -> Unit) {
    val idx = Lists.all.indexOf(tab).coerceAtLeast(0)
    val at by animateFloatAsState(idx.toFloat(), Motion.settle(), label = "tabs")
    BoxWithConstraints(Modifier.fillMaxWidth().height(50.dp).glass(RoundedCornerShape(25.dp), lift = 6.dp, thick = 0.4f).padding(5.dp)) {
        val segW = maxWidth / Lists.all.size
        Box(Modifier.offset { IntOffset((segW.toPx() * at).roundToInt(), 0) }.width(segW).fillMaxHeight().glassPick(RoundedCornerShape(20.dp)))
        Row(Modifier.fillMaxSize()) {
            Lists.all.forEach { l ->
                val on = l == tab
                Row(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp))
                        .clickable(remember { MutableInteractionSource() }, null) { if (!on) onPick(l) },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    ListGlyph(l, 13.dp, if (on) Ink else Soft, Paper)
                    Spacer(Modifier.width(6.dp))
                    Text(Lists.label(l), style = body(14, if (on) Ink else Soft, FontWeight.SemiBold))
                }
            }
        }
    }
}

@Composable
private fun Empty(tab: String) {
    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            when (tab) { Lists.UPCOMING -> "Nothing on the horizon"; Lists.ANYTIME -> "A blank page"; else -> "A clear day" },
            style = TextStyle(fontFamily = Hand, fontWeight = FontWeight.Bold, fontSize = 32.sp, color = Ink),
        )
        Text(
            when (tab) {
                Lists.UPCOMING -> "Plan something for later. It moves to Today on its day."
                Lists.ANYTIME -> "Things to do some day, with no date."
                else -> "Add what you want to get done today."
            },
            style = body(14, Soft), modifier = Modifier.padding(top = 6.dp, start = 32.dp, end = 32.dp),
        )
    }
}

/** A small flag: it swings up and turns coral when the task becomes a priority. */
@Composable
private fun Flag(on: Boolean, size: Dp = 16.dp) {
    val k by animateFloatAsState(if (on) 1f else 0f, Motion.pop(), label = "flag")
    val c = lerp(Soft.copy(alpha = 0.55f), Coral, k.coerceIn(0f, 1f))
    Canvas(Modifier.size(size).graphicsLayer { rotationZ = -16f * (1f - k) }) {
        val w = this.size.width; val h = this.size.height
        drawLine(c, Offset(w * 0.24f, h * 0.1f), Offset(w * 0.24f, h * 0.94f), strokeWidth = w * 0.11f, cap = StrokeCap.Round)
        val flag = Path().apply { moveTo(w * 0.28f, h * 0.12f); lineTo(w * 0.86f, h * 0.32f); lineTo(w * 0.28f, h * 0.56f); close() }
        if (k > 0.5f) drawPath(flag, c) else drawPath(flag, c, style = Stroke(w * 0.09f))
    }
}

@Composable
private fun CheckCircle(done: Boolean, priority: Boolean, onClick: () -> Unit) {
    val k by animateFloatAsState(if (done) 1f else 0f, Motion.pop(), label = "check")
    val ring = if (priority && !done) Coral else Ink
    val ink = Ink; val cut = Paper
    Box(Modifier.size(48.dp).clickable(remember { MutableInteractionSource() }, null, onClick = onClick), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(24.dp)) {
            val r = size.minDimension / 2
            drawCircle(ring, r - 0.9.dp.toPx(), style = Stroke(1.6.dp.toPx()))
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

@Composable
private fun TaskRow(t: Task, tab: String, modifier: Modifier, onToggle: () -> Unit, onPriority: () -> Unit, onOpen: () -> Unit) {
    val buzz = rememberBuzz()
    val src = remember { MutableInteractionSource() }
    val textColor by animateColorAsState(if (t.done) Soft else Ink, tween(260), label = "rowText")
    Row(
        modifier.fillMaxWidth().then(rememberPressScale(src, 0.98f))
            .glass(RoundedCornerShape(20.dp), lift = 3.dp, thick = if (t.done) 0.45f else 0.8f)
            .clickable(src, null) { onOpen() }
            .padding(start = 4.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckCircle(t.done, t.priority) { buzz(if (t.done) Buzz.Tick else Buzz.Confirm); onToggle() }
        Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
            Text(
                t.title, maxLines = 3, overflow = TextOverflow.Ellipsis,
                style = body(16, textColor).copy(textDecoration = if (t.done) TextDecoration.LineThrough else null),
            )
            val due = if (tab == Lists.UPCOMING) TodoStore.dueLabel(t.due) else null
            if (t.routine || due != null) {
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (due != null) Row(verticalAlignment = Alignment.CenterVertically) {
                        ListGlyph(Lists.UPCOMING, 11.dp, Soft, Paper); Spacer(Modifier.width(4.dp)); Text(due, style = body(12, Soft, FontWeight.Medium))
                    }
                    if (t.routine) Text("✦ Routine", style = body(12, Soft, FontWeight.Medium))
                }
            }
        }
        Box(
            Modifier.size(44.dp).clip(CircleShape).clickable { buzz(Buzz.Tick); onPriority() },
            contentAlignment = Alignment.Center,
        ) { Flag(t.priority) }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, leading: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val buzz = rememberBuzz()
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(17.dp)
    Row(
        Modifier.then(rememberPressScale(src, 0.94f)).height(34.dp)
            .then(if (on) Modifier.glassPick(shape) else Modifier.clip(shape).background(Color.Black.copy(alpha = if (Tone.light) 0.05f else 0.2f)))
            .clickable(src, null) { buzz(Buzz.Tick); onClick() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(); Spacer(Modifier.width(6.dp)) }
        Text(label, style = body(13, if (on) Ink else Soft, FontWeight.SemiBold), maxLines = 1)
    }
}

/** When an Upcoming task is due: quick picks, or any date. */
@Composable
private fun DueChips(due: String?, pickDate: (String?, (String) -> Unit) -> Unit, onDue: (String) -> Unit) {
    val presets = listOf("Tomorrow" to TodoStore.inDays(1), "Weekend" to TodoStore.inDays(weekendDays()), "Next week" to TodoStore.inDays(7))
    presets.forEach { (label, d) -> Chip(label, due == d) { onDue(d) } }
    val custom = due != null && presets.none { it.second == due }
    Chip(if (custom) TodoStore.dueLabel(due) ?: "Pick a date" else "Pick a date", custom, leading = { ListGlyph(Lists.UPCOMING, 12.dp, if (custom) Ink else Soft, Paper) }) {
        pickDate(due) { onDue(it) }
    }
}

/** The glass bar at the bottom for adding a task to the list you're on. */
@Composable
private fun Composer(tab: String, pickDate: (String?, (String) -> Unit) -> Unit, onAdd: (String, Boolean, Boolean, String?) -> Unit) {
    var text by remember { mutableStateOf("") }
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
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(28.dp), lift = 14.dp, thick = 0.95f).padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                text, { text = it },
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp),
                textStyle = body(16, Ink), cursorBrush = SolidColor(Ink), singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                decorationBox = { inner ->
                    Box {
                        if (text.isEmpty()) Text("Add to ${Lists.label(tab)}…", style = body(16, Soft))
                        inner()
                    }
                },
            )
            Box(
                Modifier.then(rememberPressScale(addSrc, 0.88f)).size(44.dp).clip(CircleShape).background(Ink)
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
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 4.dp, top = 4.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Chip("Priority", priority, leading = { Flag(priority, 14.dp) }) { priority = !priority }
                if (tb == Lists.TODAY) Chip("✦ Routine", routine) { routine = !routine }
                if (tb == Lists.UPCOMING) DueChips(due, pickDate) { due = it }
            }
        }
    }
}

/** Tap a task: a glass sheet to rename it, move it to another list, set priority, routine or date, or delete it. */
@Composable
private fun AnimatedVisibilityScope.EditSheet(t: Task, pickDate: (String?, (String) -> Unit) -> Unit, onSave: (Task) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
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
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)).clickable(remember { MutableInteractionSource() }, null) { onClose() })
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding().navigationBarsPadding().padding(12.dp)
                .animateEnterExit(
                    enter = slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(240)),
                    exit = slideOutVertically(tween(260, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(180)),
                )
                .glass(RoundedCornerShape(30.dp), lift = 18.dp, thick = 1f)
                .clickable(remember { MutableInteractionSource() }, null) {}
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Edit task", style = TextStyle(fontFamily = Hand, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = Ink))
            BasicTextField(
                title, { title = it },
                modifier = Modifier.fillMaxWidth().glassInset(RoundedCornerShape(18.dp)).padding(14.dp),
                textStyle = body(16, Ink), cursorBrush = SolidColor(Ink), maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
            )
            ListTabs(list) { list = it; if (it == Lists.UPCOMING && due == null) due = TodoStore.inDays(1) }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("Priority", priority, leading = { Flag(priority, 14.dp) }) { priority = !priority }
                if (list == Lists.TODAY) Chip("✦ Routine", routine) { routine = !routine }
                if (list == Lists.UPCOMING) DueChips(due, pickDate) { due = it }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Delete", style = body(15, Coral, FontWeight.SemiBold),
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { onDelete() }.padding(horizontal = 10.dp, vertical = 12.dp),
                )
                Spacer(Modifier.weight(1f))
                val src = remember { MutableInteractionSource() }
                Box(
                    Modifier.then(rememberPressScale(src, 0.94f)).height(46.dp).clip(RoundedCornerShape(23.dp)).background(Ink)
                        .clickable(src, null) { save() }.padding(horizontal = 26.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Save", style = body(15, Paper, FontWeight.SemiBold)) }
            }
        }
    }
}
