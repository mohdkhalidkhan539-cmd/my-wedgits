package com.stickerbook.app.steps

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.stickerbook.app.R
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.at
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.ui.Tone
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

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
    Font(R.font.jakarta_regular, FontWeight.Normal), Font(R.font.jakarta_medium, FontWeight.Medium), Font(R.font.jakarta_semibold, FontWeight.SemiBold),
)
private val Mono = FontFamily(Font(R.font.dmmono_regular, FontWeight.Normal), Font(R.font.dmmono_medium, FontWeight.Medium))

private fun sans(size: Int, color: Color, weight: FontWeight = FontWeight.Normal) = TextStyle(fontFamily = Sans, fontWeight = weight, fontSize = size.sp, color = color)
private fun mono(size: Int, color: Color, spacing: Float = 0.1f) =
    TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = size.sp, color = color, letterSpacing = spacing.em)

private fun parse(day: String): Date = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(day) }.getOrNull() ?: Date()

/** The Steps app in the Dial look: a dial for today, the week or month as bars, and three settings. */
@Composable
fun StepsScreen(
    ui: StepsUi,
    onStart: (Int, String) -> Unit,
    onGoal: (Int) -> Unit,
    onUnit: (String) -> Unit,
    onNudge: (Boolean) -> Unit,
    onAllow: () -> Unit,
) {
    val bg = Bg
    val dot = Ink.copy(alpha = if (Tone.light) 0.15f else 0.07f)
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(bg)
            val step = 20.dp.toPx()
            val pts = ArrayList<Offset>()
            var y = step / 2
            while (y < size.height) { var x = step / 2; while (x < size.width) { pts.add(Offset(x, y)); x += step }; y += step }
            drawPoints(pts, PointMode.Points, dot, strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
        }
        if (ui.goal == 0) Setup(onStart) else Main(ui, onGoal, onUnit, onNudge, onAllow)
    }
}

/** The pixel walker on a strip of ground: it stands at today's progress and takes steps while the count is moving. */
@Composable
private fun WalkStrip(steps: Int, frac: Float) {
    var frame by remember { mutableIntStateOf(steps) }
    var last by remember { mutableIntStateOf(steps) }
    var moving by remember { mutableStateOf(false) }
    LaunchedEffect(steps) { if (steps != last) { last = steps; moving = true; kotlinx.coroutines.delay(3500); moving = false } }
    LaunchedEffect(moving) { while (moving) { frame++; kotlinx.coroutines.delay(180) } }
    val at by animateFloatAsState(frac, tween(900, easing = FastOutSlowInEasing), label = "walk")
    val ink = P.ink; val mut = P.mut; val red = P.red
    Canvas(Modifier.fillMaxWidth().height(48.dp).padding(top = 6.dp)) {
        drawIntoCanvas { c ->
            val cv = c.nativeCanvas
            val px = 3.dp.toPx()
            val gy = size.height - px
            PixelWalker.ground(cv, 0f, gy, size.width, px * 0.7f, mut)
            // the flag at the goal
            val fx = size.width - px * 3
            val flag = android.graphics.Paint().apply { color = red }
            cv.drawRect(fx, gy - px * 9, fx + px * 0.8f, gy, android.graphics.Paint().apply { color = ink })
            cv.drawRect(fx + px * 0.8f, gy - px * 9, fx + px * 3.6f, gy - px * 6.5f, flag)
            val x = (size.width - PixelWalker.width(px) - px * 4) * at
            PixelWalker.draw(cv, x, gy - PixelWalker.height(px) - px * 0.3f, px, frame, ink)
        }
    }
}

@Composable
private fun DialView(dial: Dp, frac: Float?, big: String, small: String?, scale: Float = 1f) {
    val ctx = LocalContext.current
    val pal = P
    val hour = remember { TodoArt.hourNow() }
    val f by animateFloatAsState(frac ?: 0f, tween(700, easing = FastOutSlowInEasing), label = "dial")
    Canvas(Modifier.size(dial)) {
        drawIntoCanvas { c -> TodoArt.drawDial(c.nativeCanvas, ctx, this.size.width / 2f, this.size.height / 2f, this.size.width, if (frac == null) null else f, big, small, hour, pal, scale) }
    }
}

/** A few choices as a slider: the knob glides to the one you pick. */
@Composable
internal fun OptionSlider(options: List<String>, idx: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val at by animateFloatAsState(idx.toFloat(), tween(260, easing = FastOutSlowInEasing), label = "opt")
    BoxWithConstraints(modifier.height(40.dp).clip(CircleShape).background(Track)) {
        val far = options.size > 6 // more names than fit: they are pushed along, with the chosen one in the middle
        val segW = if (far) 66.dp else maxWidth / options.size
        val scroll = rememberScrollState(); val room = constraints.maxWidth; val segPx = with(LocalDensity.current) { segW.toPx() }
        if (far) LaunchedEffect(idx, room) { scroll.animateScrollTo((segPx * (idx + .5f) - room / 2f).roundToInt().coerceIn(0, (segPx * options.size - room).roundToInt().coerceAtLeast(0)), tween(300, easing = FastOutSlowInEasing)) }
        Box(if (far) Modifier.fillMaxHeight().horizontalScroll(scroll).width(segW * options.size) else Modifier.fillMaxSize()) {
        val many = options.size > 5 // the words get a little smaller, so they don't fill the knob
        Box(Modifier.offset { IntOffset((segW.toPx() * at).roundToInt(), 0) }.width(segW).fillMaxHeight().padding(3.dp).shadow(2.dp, CircleShape).background(Knob, CircleShape))
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, label ->
                val c by animateColorAsState(if (i == idx) Ink else Mut, tween(200), label = "optText")
                Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).clickable(remember { MutableInteractionSource() }, null) { if (i != idx) onPick(i) }, contentAlignment = Alignment.Center) {
                    Text(label, style = if (many) mono(9, c, 0.04f) else mono(10, c, 0.08f), maxLines = 1)
                }
            }
        }
        }
    }
}

@Composable
private fun GoalSlider(goal: Int, onDone: (Int) -> Unit, onChange: (Int) -> Unit = {}) {
    var g by remember(goal) { mutableFloatStateOf(goal.toFloat()) }
    Slider(
        value = g, onValueChange = { g = ((it / 500f).roundToInt() * 500f).coerceIn(2000f, 30000f); onChange(g.toInt()) },
        onValueChangeFinished = { onDone(g.toInt()) }, valueRange = 2000f..30000f,
        colors = SliderDefaults.colors(thumbColor = Ink, activeTrackColor = Ink, inactiveTrackColor = Track, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
    )
}

/** First run: choose a goal and units, then allow step counting. */
@Composable
private fun Setup(onStart: (Int, String) -> Unit) {
    var goal by remember { mutableIntStateOf(8000) }
    var unit by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 20.dp)) {
        Text("STEPS / SET UP", style = mono(10, Mut, 0.12f))
        Spacer(Modifier.height(36.dp))
        Text("How far a day?", style = sans(30, Ink, FontWeight.SemiBold))
        Text("Pick a goal. You can change it any time.", style = sans(14, Mut), modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(40.dp))
        Text(StepsArt.fmt(goal), style = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 56.sp, color = Ink, letterSpacing = (-0.04).em))
        Text("STEPS A DAY", style = mono(10, Mut, 0.14f))
        GoalSlider(goal, { goal = it }, { goal = it })
        Spacer(Modifier.height(24.dp))
        Text("UNITS", style = mono(10, Mut, 0.14f), modifier = Modifier.padding(bottom = 8.dp))
        OptionSlider(listOf("KM", "MILES"), unit, { unit = it })
        Spacer(Modifier.weight(1f))
        Text("Steps are counted by your phone's own sensor and stay on the phone. You'll be asked to allow physical activity.", style = sans(12, Mut), modifier = Modifier.padding(bottom = 14.dp))
        Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(Ink).clickable { onStart(goal, if (unit == 0) "km" else "mi") }, contentAlignment = Alignment.Center) {
            Text("START", style = mono(12, Paper, 0.16f))
        }
    }
}

@Composable
private fun Main(ui: StepsUi, onGoal: (Int) -> Unit, onUnit: (String) -> Unit, onNudge: (Boolean) -> Unit, onAllow: () -> Unit) {
    var month by remember { mutableStateOf(false) }
    var picked by remember(month) { mutableIntStateOf(-1) }
    var shownGoal by remember(ui.goal) { mutableIntStateOf(ui.goal) }
    val date = remember(ui.days.last().first) { SimpleDateFormat("EEE dd.MM.yy", Locale.getDefault()).format(Date()).uppercase() }
    val pct = (ui.steps * 100L / ui.goal).toInt()
    val days = if (month) ui.days else ui.days.takeLast(7)
    val big = StepsArt.fmt(ui.steps)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(top = 16.dp, bottom = 28.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("STEPS / TODAY", style = mono(10, Mut, 0.12f))
            Text(date, style = mono(10, Mut, 0.12f))
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DialView(208.dp, (ui.steps.toFloat() / ui.goal).coerceIn(0f, 1f), big, "OF ${StepsArt.fmt(ui.goal)}", if (big.length > 5) 0.72f else if (big.length > 4) 0.86f else 1f)
        }
        Text(
            "${"%.1f".format(ui.distance)} ${ui.unit.uppercase()} · $pct% OF GOAL", style = mono(10, Mut, 0.12f),
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
        WalkStrip(ui.steps, (ui.steps.toFloat() / ui.goal).coerceIn(0f, 1f))
        if (ui.status == StepStatus.NO_PERMISSION || ui.status == StepStatus.NO_SENSOR) {
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(16.dp)).background(Track).padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (ui.status == StepStatus.NO_SENSOR) "THIS PHONE HAS NO STEP SENSOR" else "ALLOW PHYSICAL ACTIVITY TO COUNT STEPS", style = mono(10, Ink, 0.08f), modifier = Modifier.weight(1f))
                if (ui.status == StepStatus.NO_PERMISSION) Box(Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(Ink).clickable { onAllow() }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text("ALLOW", style = mono(10, Paper, 0.14f))
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        OptionSlider(listOf("WEEK", "MONTH"), if (month) 1 else 0, { month = it == 1 }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(14.dp))
        val sel = picked.takeIf { it in days.indices }
        Text(
            sel?.let { "${SimpleDateFormat("EEE dd.MM", Locale.getDefault()).format(parse(days[it].first)).uppercase()} · ${StepsArt.fmt(days[it].second)} STEPS" } ?: "TAP A BAR",
            style = mono(10, if (sel != null) Ink else Mut, 0.12f),
        )
        Chart(days, ui.goal, sel) { picked = it }
        ChartLabels(days, month)
        Spacer(Modifier.height(20.dp))
        val nonZero = days.map { it.second }
        Row(Modifier.fillMaxWidth()) {
            Stat("AVG", StepsArt.fmt(if (nonZero.isEmpty()) 0 else nonZero.sum() / nonZero.size), Modifier.weight(1f))
            Stat("BEST", StepsArt.fmt(nonZero.maxOrNull() ?: 0), Modifier.weight(1f))
            Stat("ON GOAL", "${nonZero.count { it >= ui.goal }}/${days.size}", Modifier.weight(1f))
            Stat("STREAK", "${ui.streak}", Modifier.weight(1f))
        }
        Spacer(Modifier.height(24.dp))
        SettingRow("GOAL", StepsArt.fmt(shownGoal)) { GoalSlider(ui.goal, onDone = { shownGoal = it; onGoal(it) }, onChange = { shownGoal = it }) }
        SettingRow("UNITS", null) { OptionSlider(listOf("KM", "MILES"), if (ui.unit == "mi") 1 else 0, { onUnit(if (it == 1) "mi" else "km") }, Modifier.fillMaxWidth()) }
        SettingRow("NUDGE", "17:00 IF BEHIND") { OptionSlider(listOf("OFF", "ON"), if (ui.nudge) 1 else 0, { onNudge(it == 1) }, Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun SettingRow(label: String, value: String?, control: @Composable () -> Unit) {
    val rule = Rule
    Column(Modifier.fillMaxWidth().padding(top = 4.dp).drawBehindLine(rule).padding(top = 14.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = mono(10, Ink, 0.14f))
            if (value != null) Text(value, style = mono(10, Mut, 0.1f))
        }
        control()
    }
}

private fun Modifier.drawBehindLine(c: Color) = this.then(Modifier.drawBehindTop(c))

private fun Modifier.drawBehindTop(c: Color): Modifier = this.then(
    Modifier.drawBehind { drawLine(c, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) },
)

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = sans(18, Ink, FontWeight.SemiBold), maxLines = 1)
        Text(label, style = mono(9, Mut, 0.12f), modifier = Modifier.padding(top = 2.dp))
    }
}

/** Bars for each day with a dashed goal line. Today is red, a day on goal is ink, the rest are muted. */
@Composable
private fun Chart(days: List<Pair<String, Int>>, goal: Int, selected: Int?, onPick: (Int) -> Unit) {
    val ink = Ink; val ring = Color(P.ring); val red = Red; val mut = Mut
    val n = days.size
    Canvas(
        Modifier.fillMaxWidth().height(150.dp).padding(top = 10.dp).pointerInput(n) {
            detectTapGestures { o -> onPick(((o.x / size.width) * n).toInt().coerceIn(0, n - 1)) }
        },
    ) {
        val maxV = maxOf(goal, days.maxOfOrNull { it.second } ?: 0, 1).toFloat()
        val gap = if (n > 10) 3.dp.toPx() else 8.dp.toPx()
        val bw = (size.width - gap * (n - 1)) / n
        val area = size.height
        days.forEachIndexed { i, (_, v) ->
            val x = i * (bw + gap)
            val h = (v / maxV * area).coerceAtLeast(2.dp.toPx())
            val col = when { i == n - 1 -> red; v >= goal -> ink; else -> ring }
            drawRoundRect(col, Offset(x, area - h), Size(bw, h), androidx.compose.ui.geometry.CornerRadius(2.5.dp.toPx()))
            if (selected == i) drawRoundRect(ink, Offset(x - 1.5.dp.toPx(), area - h - 1.5.dp.toPx()), Size(bw + 3.dp.toPx(), h + 3.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(3.5.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.2.dp.toPx()))
        }
        val gy = area - goal / maxV * area
        drawLine(mut, Offset(0f, gy), Offset(size.width, gy), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)))
    }
}

@Composable
private fun ChartLabels(days: List<Pair<String, Int>>, month: Boolean) {
    if (month) {
        val f = SimpleDateFormat("dd MMM", Locale.getDefault())
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(0, days.size / 2, days.size - 1).forEach { Text(f.format(parse(days[it].first)).uppercase(), style = mono(9, Mut, 0.08f)) }
        }
    } else {
        val f = SimpleDateFormat("EEEEE", Locale.getDefault())
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            days.forEachIndexed { i, d -> Text(f.format(parse(d.first)).uppercase().take(1), style = mono(9, if (i == days.size - 1) Ink else Mut, 0.08f), textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
    }
}
