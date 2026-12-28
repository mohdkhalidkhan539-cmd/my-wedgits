package com.stickerbook.app.todo

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.stickerbook.app.data.Library
import com.stickerbook.app.dates.DateTag
import com.stickerbook.app.dates.DateWords
import com.stickerbook.app.ui.Buzz
import com.stickerbook.app.ui.RemindSlider
import com.stickerbook.app.ui.rememberBuzz
import com.stickerbook.app.ui.rememberPressScale
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Tap a task: everything it holds. With a picture it is a page of its own, the picture large with the date's label on it;
 * without one a short sheet with a line for each thing. Whatever is changed keeps itself. [onKeep] saves and stays open.
 */
@Composable
internal fun AnimatedVisibilityScope.EditSheet(t: Task, door: TaskDoor, onKeep: (Task) -> Unit, onSave: (Task) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    val scope = this; val c = LocalContext.current; val buzz = rememberBuzz()
    val d = remember(t.id) { Draft(t, LocalDateTime.now()).apply { open = if (t.steps.isNotEmpty()) "steps" else "when" } }
    var large by remember(t.id) { mutableStateOf(false) }
    var choosing by remember(t.id) { mutableStateOf(false) }
    var over by remember(t.id) { mutableStateOf(false) }
    val own = remember(d.photo) { TaskPhoto.file(c, d.photo).takeIf { d.photo.isNotEmpty() && it.exists() } }
    val board = remember(d.sticker) { Library.fullFile(c, d.sticker).takeIf { d.sticker.isNotEmpty() && it.exists() } }
    val pic = own ?: board
    remember(t.id) { if (pic != null) d.open = ""; 0 }

    fun leave(r: Task) { if (over) return; over = true; if (r == t) onClose() else onSave(r) }
    fun save() = leave(d.result())
    fun tick() = leave(d.result().let { it.copy(done = !it.done) })
    fun drop() { if (!over) { over = true; onDelete() } }
    BackHandler { if (choosing) choosing = false else if (large) large = false else save() }
    // the app left another way: what was changed is kept too
    val keep by rememberUpdatedState { if (!over) d.result().let { if (it != t) onKeep(it) } }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) keep() }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    val up = with(scope) { Modifier.animateEnterExit(enter = slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(240)), exit = slideOutVertically(tween(260, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(180))) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val high = maxHeight
        Crossfade(pic != null, animationSpec = tween(260), label = "page") { page ->
            if (page) Box(Modifier.fillMaxSize().then(up).clickable(remember { MutableInteractionSource() }, null) {}) {
                Backdrop()
                Page(d, door, own, board, { save() }, { large = true }, { save(); door.openSticker(d.sticker) }, { choosing = true }, { drop() }, { tick() })
            } else Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).clickable(remember { MutableInteractionSource() }, null) { save() })
                val shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().statusBarsPadding().imePadding().then(up).heightIn(max = high * .92f).shadow(14.dp, shape).clip(shape).background(Paper).clickable(remember { MutableInteractionSource() }, null) {}.navigationBarsPadding()) {
                    Lines(d, door, { choosing = true }, Modifier.weight(1f, fill = false))
                    Bottom(d, true, { drop() }, { tick() })
                }
            }
        }
        AnimatedVisibility(large && pic != null, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable(remember { MutableInteractionSource() }, null) { large = false }, contentAlignment = Alignment.Center) {
                rememberFile(pic, 1600)?.let { Image(it, "Large picture", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Key("TAKE OFF") { large = false; if (own != null) d.photo = "" else d.sticker = "" }
                    if (own == null) Key("ON MOODBOARD") { large = false; save(); door.openSticker(d.sticker) }
                }
            }
        }
        AnimatedVisibility(choosing, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) { StickerPicker({ choosing = false }) { d.sticker = it; choosing = false; d.open = ""; buzz(Buzz.Confirm) } }
    }
}

// ---- with a picture ----
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Page(d: Draft, door: TaskDoor, own: File?, board: File?, onBack: () -> Unit, onLarge: () -> Unit, onBoard: () -> Unit, onChoose: () -> Unit, onDelete: () -> Unit, onTick: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 24.dp, top = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            val ink = Ink
            Box(Modifier.size(44.dp).semantics { contentDescription = "Back" }.clickable(remember { MutableInteractionSource() }, null, onClick = onBack), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(8.dp, 15.dp)) { drawPath(Path().apply { moveTo(size.width, 0f); lineTo(0f, size.height / 2); lineTo(size.width, size.height) }, ink, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
            }
            First(d)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Column {
                Hung(d, own ?: board!!, own != null, onLarge)
                Part(d.open == "when") { WhenPick(d, door, Modifier.padding(top = 14.dp)) }
            }
            Title(d, 28, Modifier.fillMaxWidth())
            if (d.place.isNotEmpty() || d.open == "where") WherePick(d, door)
            if (d.dated) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Bell(); Text(if (d.remind == Remind.NO) "No reminder" else "Reminds you at ${DateWords.reminder(d.day, d.hour, d.remind)}", style = sans(17, Ink, FontWeight.Medium), modifier = Modifier.padding(start = 9.dp)) }
                RemindPick(d)
            }
            if (d.steps.isNotEmpty() || d.open == "steps") Column { Small(if (d.steps.isEmpty()) "STEPS" else "STEPS ${d.steps.count { it.done }}/${d.steps.size}"); StepsPick(d) }
            if (d.note.isNotEmpty() || d.open == "note") Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Small("NOTE"); NotePick(d) }
            // the photo is the large one; its sticker is still a tap away
            if (own != null && board != null) rememberFile(board, 300)?.let { Image(it, "On your moodboard", Modifier.size(84.dp).clickable(remember { MutableInteractionSource() }, null, onClick = onBoard), contentScale = ContentScale.Fit) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (d.steps.isEmpty() && d.open != "steps") Key("+ STEP") { d.open = "steps" }
                if (d.note.isEmpty() && d.open != "note") Key("+ NOTE") { d.open = "note" }
                if (d.place.isEmpty() && d.open != "where") Key("+ PLACE") { d.open = "where" }
                if (d.open != "photo") Key(if (own == null) "+ PHOTO" else "OTHER PHOTO") { d.open = "photo" }
            }
            if (d.open == "photo") PhotoPick(d, door, onChoose)
        }
        Bottom(d, false, onDelete, onTick)
    }
}

private fun shape(f: File): Float = runCatching { BitmapFactory.Options().apply { inJustDecodeBounds = true }.let { BitmapFactory.decodeFile(f.path, it); it.outWidth / it.outHeight.toFloat() } }.getOrNull()?.takeIf { it > 0f && it.isFinite() } ?: 1f

/** The picture with the date hanging on it, the same label as on the moodboard. */
@Composable
private fun Hung(d: Draft, f: File, photo: Boolean, onLarge: () -> Unit) {
    val c = LocalContext.current; val b = rememberFile(f, 1100); val ratio = remember(f.path) { shape(f) }
    val seen by animateFloatAsState(if (b == null) 0f else 1f, tween(200), label = "picture")
    val r = if (photo) ratio.coerceIn(.8f, 2.2f) else ratio
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w: Dp = minOf(maxWidth, 300.dp * r); val h = w / r
        Box(Modifier.padding(bottom = 32.dp).align(Alignment.TopCenter).size(w, h).then(if (photo) Modifier.rotate(-1f).shadow(6.dp, RoundedCornerShape(13.dp)).background(Color.White).padding(7.dp).clip(RoundedCornerShape(7.dp)).background(Track) else Modifier)
            .semantics { contentDescription = if (photo) "Photo" else "On your moodboard" }.clickable(remember { MutableInteractionSource() }, null, onClick = onLarge)) {
            b?.let { Image(it, null, Modifier.fillMaxSize().alpha(seen), contentScale = if (photo) ContentScale.Crop else ContentScale.Fit) }
        }
        val time = d.hour; val tag = remember(d.day, time, d.dated, d.daily) {
            when {
                !d.dated -> DateTag.bitmap(c, "NO DAY", "TAP TO SET", false, 200)
                d.daily -> DateTag.bitmap(c, "EVERY DAY", time?.let(DateWords::time) ?: "", false, 200)
                else -> DateWords.left(d.day, time, d.today).let { DateTag.bitmap(c, DateWords.label(d.day), it?.first ?: "", it?.second == true, 200) }
            }.asImageBitmap()
        }
        Image(tag, "Change the day and time", Modifier.align(Alignment.BottomEnd).offset(x = 12.dp).height(82.dp).rotate(DateTag.TILT).clickable(remember { MutableInteractionSource() }, null) { d.toggle("when") }, contentScale = ContentScale.FillHeight)
    }
}

// ---- without one ----
@Composable
private fun Lines(d: Draft, door: TaskDoor, onChoose: () -> Unit, m: Modifier) {
    Column(m.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 26.dp)) {
        Title(d, 24, Modifier.fillMaxWidth().padding(bottom = 18.dp))
        Line(d, "when", "WHEN", if (!d.dated) "No day" else if (d.daily) "Every day" + (d.hour?.let { ", " + DateWords.time(it) } ?: "") else DateWords.spoken(d.day, d.hour, d.today), true) { WhenPick(d, door) }
        if (d.dated) Line(d, "remind", "REMIND", DateWords.reminder(d.day, d.hour, d.remind), true) { RemindPick(d) }
        Line(d, "where", "WHERE", d.place.ifEmpty { null }, false, "add a place_") { WherePick(d, door) }
        Line(d, "steps", "STEPS", if (d.steps.isEmpty()) null else "${d.steps.count { it.done }} of ${d.steps.size} done", d.steps.isNotEmpty(), "add a step_") { StepsPick(d) }
        Line(d, "note", "NOTE", d.note.ifEmpty { null }, false, "write a note_") { NotePick(d) }
        Line(d, "photo", "PICTURE", null, false, "add a photo_") { PhotoPick(d, door, onChoose) }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Rule))
    }
}

/** One thing and what it is set to; a tap opens it right there. [stays]: the words still say something while it is open. */
@Composable
private fun Line(d: Draft, part: String, name: String, value: String?, stays: Boolean, hint: String = "", content: @Composable () -> Unit) {
    val buzz = rememberBuzz(); val on = d.open == part
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Rule))
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(remember { MutableInteractionSource() }, null) { buzz(Buzz.Tick); d.toggle(part) }, verticalAlignment = Alignment.CenterVertically) {
            Text(name, style = mono(11, Mut, .08f), modifier = Modifier.width(88.dp))
            if (!on || stays) Text(value ?: hint, style = if (value == null) mono(14, Mut, 0f) else sans(17, Ink, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        Part(on) { Box(Modifier.padding(bottom = 16.dp)) { content() } }
    }
}

// ---- the parts both have ----
@Composable
private fun Part(on: Boolean, content: @Composable () -> Unit) =
    AnimatedVisibility(on, enter = expandVertically(tween(260, easing = FastOutSlowInEasing)) + fadeIn(tween(220)), exit = shrinkVertically(tween(220, easing = FastOutSlowInEasing)) + fadeOut(tween(120))) { content() }

private val bar = Regex("""\s*[|·]\s*""")

/** "Dawat E Walima · Aman & Sara": what it is, and below it whose. Only the look; the words stay as they are. */
private class TwoLines(val soft: Color, val small: TextUnit) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val m = bar.find(text.text)?.takeIf { it.range.first > 0 && it.range.last < text.length - 1 } ?: return TransformedText(text, OffsetMapping.Identity)
        return TransformedText(buildAnnotatedString {
            append(text.text.substring(0, m.range.first))
            pushStyle(SpanStyle(fontSize = 1.sp)); append(m.value.replace('|', '\n').replace('·', '\n')); pop()
            pushStyle(SpanStyle(color = soft, fontSize = small, fontWeight = FontWeight.Normal)); append(text.text.substring(m.range.last + 1)); pop()
        }, OffsetMapping.Identity)
    }
    override fun equals(other: Any?) = other is TwoLines && other.soft == soft && other.small == small
    override fun hashCode() = soft.hashCode() * 31 + small.hashCode()
}

@Composable
private fun Title(d: Draft, size: Int, m: Modifier) = BasicTextField(
    d.title, { d.title = it.replace("\n", " ") }, m.semantics { contentDescription = "Name" }, textStyle = sans(size, Ink, FontWeight.SemiBold), cursorBrush = SolidColor(Ink),
    visualTransformation = TwoLines(Mut, 17.sp), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
    keyboardActions = androidx.compose.ui.platform.LocalFocusManager.current.let { f -> KeyboardActions(onDone = { f.clearFocus() }) },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhenPick(d: Draft, door: TaskDoor, m: Modifier = Modifier) {
    val buzz = rememberBuzz(); val single = d.dated && !d.daily
    Column(m.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (i in 0L..6L) {
                val x = d.today.plusDays(i); val on = single && d.day == x; val fg = if (on) Paper else Ink
                Column(Modifier.weight(1f).height(60.dp).clip(RoundedCornerShape(16.dp)).background(if (on) Ink else Track).semantics(mergeDescendants = true) { contentDescription = DateWords.label(x) }.clickable { buzz(Buzz.Tick); d.pick(x) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(x.format(DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)).uppercase(), style = mono(10, fg, .02f), maxLines = 1)
                    Text("${x.dayOfMonth}", style = sans(17, fg, FontWeight.SemiBold))
                }
            }
        }
        val far = single && (d.day > d.today.plusDays(6) || d.day < d.today)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (d.dated) Row(Modifier.weight(1f).height(46.dp).clip(CircleShape).background(Track), verticalAlignment = Alignment.CenterVertically) {
                val h = d.hour
                if (h != null) Turn("Earlier", false) { buzz(Buzz.Tick); d.nudge(false) }
                Box(Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null) { door.pickTime(d.time) { d.at(it) } }, contentAlignment = Alignment.Center) { Text(h?.let(DateWords::time) ?: "+ TIME", style = mono(13, Ink, .04f), maxLines = 1) }
                if (h != null) Turn("Later", true) { buzz(Buzz.Tick); d.nudge(true) }
            }
            Key(if (far) DateWords.label(d.day) else "OTHER DAY", on = far, high = 46) { door.pickDate(if (single) d.day.toString() else null) { x -> DateWords.day(x)?.let { d.pick(it) } } }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Key("EVERY DAY", on = d.daily) { d.everyDay() }
            Key("NO DAY", on = !d.dated) { d.pick(if (d.dated) null else d.today) }
            if (d.dated && d.hour != null) Key("NO TIME") { d.at(null) }
        }
    }
}

@Composable
private fun Turn(name: String, plus: Boolean, on: () -> Unit) {
    val ink = Ink
    Box(Modifier.size(52.dp, 46.dp).semantics { contentDescription = name }.clickable(remember { MutableInteractionSource() }, null, onClick = on), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(12.dp)) { val w = 1.8.dp.toPx(); drawLine(ink, Offset(0f, center.y), Offset(size.width, center.y), w, StrokeCap.Round); if (plus) drawLine(ink, Offset(center.x, 0f), Offset(center.x, size.height), w, StrokeCap.Round) }
    }
}

@Composable
private fun RemindPick(d: Draft) {
    val buzz = rememberBuzz()
    RemindSlider(d.day, d.hour, d.daily, if (d.hour == null && d.remind == Remind.TWO) Remind.AT else d.remind, d.now, true) { buzz(Buzz.Tick); d.remind = it }
}

@Composable
private fun WherePick(d: Draft, door: TaskDoor) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    Hinted(d.place, "add a place_", Modifier.weight(1f).semantics { contentDescription = "Place" }, sans(17, Ink, FontWeight.Medium), false, d.open == "where" && d.place.isEmpty(), {}) { d.place = it.replace("\n", " ") }
    if (d.place.isNotBlank()) Key("MAP") { door.openMap(d.place.trim()) }
}

@Composable
private fun StepsPick(d: Draft) {
    val buzz = rememberBuzz()
    Column(Modifier.fillMaxWidth().offset(x = (-14).dp)) {
        d.steps.forEachIndexed { i, s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).semantics { contentDescription = "Tick ${s.text}" }.clickable(remember { MutableInteractionSource() }, null) { buzz(Buzz.Tick); d.steps = d.steps.mapIndexed { k, x -> if (k == i) x.copy(done = !x.done) else x } }, contentAlignment = Alignment.Center) { Dot(s.done) }
                BasicTextField(s.text, { v -> d.steps = d.steps.mapIndexed { k, x -> if (k == i) x.copy(text = v.replace("\n", " ")) else x } }, Modifier.weight(1f), cursorBrush = SolidColor(Ink), textStyle = sans(17, if (s.done) Mut else Ink).copy(textDecoration = if (s.done) TextDecoration.LineThrough else null))
                Cross("Remove ${s.text}") { buzz(Buzz.Tick); d.steps = d.steps.filterIndexed { k, _ -> k != i } }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("+", style = mono(15, Mut, 0f), textAlign = TextAlign.Center, modifier = Modifier.width(40.dp))
            Hinted(d.next, "add a step_", Modifier.weight(1f).padding(vertical = 11.dp), sans(17, Ink), true, d.open == "steps" && d.steps.isEmpty(), { if (d.next.isNotBlank()) { d.steps = d.steps + Step(d.next.trim()); d.next = ""; buzz(Buzz.Tick) } }) { d.next = it }
        }
    }
}

@Composable
private fun NotePick(d: Draft) = Hinted(d.note, "write a note_", Modifier.fillMaxWidth(), sans(17, Ink), false, d.open == "note" && d.note.isEmpty(), {}) { d.note = it }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoPick(d: Draft, door: TaskDoor, onChoose: () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val got = { x: String -> d.photo = x; d.open = "" }
    Key("GALLERY") { door.photo(got) }; Key("CAMERA") { door.camera(got) }; Key("MOODBOARD", onClick = onChoose)
}

@Composable
private fun Small(t: String) = Text(t, style = mono(11, Mut, .12f))

@Composable
private fun Bell() {
    val ink = Ink
    Canvas(Modifier.size(18.dp)) {
        val u = size.width / 18f
        drawPath(Path().apply { moveTo(2.5f * u, 13.2f * u); lineTo(15.5f * u, 13.2f * u); lineTo(13.5f * u, 10.6f * u); lineTo(13.5f * u, 7.6f * u); cubicTo(13.5f * u, 1.6f * u, 4.5f * u, 1.6f * u, 4.5f * u, 7.6f * u); lineTo(4.5f * u, 10.6f * u); close() }, ink)
        drawCircle(ink, 1.7f * u, Offset(9f * u, 15.2f * u))
    }
}

@Composable
private fun Key(label: String, on: Boolean = false, high: Int = 44, onClick: () -> Unit) {
    val buzz = rememberBuzz(); val src = remember { MutableInteractionSource() }
    Box(Modifier.then(rememberPressScale(src, .95f)).height(high.dp).clip(CircleShape).background(if (on) Ink else Paper).border(1.dp, if (on) Ink else Mut.copy(alpha = .35f), CircleShape).clickable(src, null) { buzz(Buzz.Tick); onClick() }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Text(label, style = mono(11, if (on) Paper else Ink, .08f), maxLines = 1) }
}

/** P1: red when it needs you first. */
@Composable
private fun First(d: Draft, high: Int = 44) {
    val buzz = rememberBuzz(); val on = d.priority
    Box(Modifier.size(56.dp, high.dp).clip(CircleShape).background(if (on) Red else Color.Transparent).border(1.dp, if (on) Red else Mut.copy(alpha = .5f), CircleShape).semantics(mergeDescendants = true) { contentDescription = if (on) "Priority, on" else "Priority, off" }.clickable { buzz(Buzz.Tick); d.priority = !on }, contentAlignment = Alignment.Center) { Text("P1", style = mono(12, if (on) Color.White else Ink, .06f)) }
}

@Composable
private fun Bottom(d: Draft, first: Boolean, onDelete: () -> Unit, onTick: () -> Unit) = Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 24.dp, top = 12.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("DELETE", style = mono(11, Red, .1f), modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { onDelete() }.padding(horizontal = 10.dp, vertical = 16.dp))
    if (first) First(d, 56)
    val src = remember { MutableInteractionSource() }; val paper = Paper
    Row(Modifier.weight(1f).then(rememberPressScale(src, .97f)).height(56.dp).clip(CircleShape).background(Ink).clickable(src, null) { onTick() }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (!d.t.done) { Canvas(Modifier.size(14.dp, 11.dp)) { drawPath(Path().apply { moveTo(0f, size.height * .55f); lineTo(size.width * .36f, size.height); lineTo(size.width, 0f) }, paper, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }; Spacer(Modifier.width(11.dp)) }
        Text(if (d.t.done) "NOT DONE YET" else "MARK DONE", style = mono(13, Paper, .08f), maxLines = 1)
    }
}

/** A field that says in grey what it is for. [now]: the keyboard comes up at once. */
@Composable
private fun Hinted(v: String, hint: String, m: Modifier, style: TextStyle, one: Boolean, now: Boolean, done: () -> Unit, on: (String) -> Unit) {
    val f = remember { FocusRequester() }
    if (now) LaunchedEffect(Unit) { runCatching { f.requestFocus() } }
    BasicTextField(v, on, m.focusRequester(f), singleLine = one, cursorBrush = SolidColor(Ink), textStyle = style, keyboardOptions = if (one) KeyboardOptions(imeAction = ImeAction.Done) else KeyboardOptions.Default, keyboardActions = KeyboardActions(onDone = { done() }),
        decorationBox = { inner -> Box { if (v.isEmpty()) Text(hint, style = mono(15, Mut, 0f)); inner() } })
}
