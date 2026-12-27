package com.stickerbook.app.todo

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.Sticker
import com.stickerbook.app.dates.DateWords
import com.stickerbook.app.ui.Buzz
import com.stickerbook.app.ui.RemindSlider
import com.stickerbook.app.ui.rememberBuzz
import com.stickerbook.app.ui.rememberPressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/** What the Tasks screen asks of the phone. */
interface TaskDoor {
    fun pickDate(current: String?, done: (String) -> Unit)
    fun pickTime(current: String?, done: (String) -> Unit)
    fun photo(done: (String) -> Unit)
    fun camera(done: (String) -> Unit)
    fun openSticker(id: String)
    fun openMap(place: String)
    fun mayNotify()
}

@Composable
private fun rememberFile(f: File?, side: Int): ImageBitmap? {
    val b by produceState<ImageBitmap?>(null, f?.path, side) { value = if (f == null) null else withContext(Dispatchers.IO) { TaskPhoto.read(f, side)?.asImageBitmap() } }
    return b
}

@Composable
internal fun rememberPicture(t: Task, side: Int): ImageBitmap? {
    val c = LocalContext.current
    return rememberFile(remember(t.photo, t.sticker) { TaskPhoto.source(c, t) }, side)
}

/** A step under its task: a small circle to tick, and its words. */
@Composable
internal fun StepLine(s: Step, onTick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, onClick = onTick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Dot(s.done)
        Text(s.text, style = sans(14, if (s.done) Mut else Ink).copy(textDecoration = if (s.done) TextDecoration.LineThrough else null), modifier = Modifier.padding(start = 9.dp))
    }
}

@Composable
private fun Dot(done: Boolean) {
    val ink = Ink; val mut = Mut
    Canvas(Modifier.size(12.dp)) { if (done) drawCircle(mut) else drawCircle(ink, size.minDimension / 2 - .75.dp.toPx(), style = Stroke(1.4.dp.toPx())) }
}

@Composable
private fun Head(t: String) = Text(t, style = mono(10, Mut, 0.14f), modifier = Modifier.padding(top = 4.dp))

/** Tap a task: everything it holds. Closing keeps what you changed. */
@Composable
internal fun AnimatedVisibilityScope.EditSheet(
    t: Task, counts: Map<String, Int>, door: TaskDoor,
    onSave: (Task) -> Unit, onDelete: () -> Unit, onClose: () -> Unit,
) {
    val c = LocalContext.current; val buzz = rememberBuzz()
    var title by remember(t.id) { mutableStateOf(t.title) }
    var list by remember(t.id) { mutableStateOf(t.list) }
    var priority by remember(t.id) { mutableStateOf(t.priority) }
    var routine by remember(t.id) { mutableStateOf(t.routine) }
    var due by remember(t.id) { mutableStateOf(t.due) }
    var time by remember(t.id) { mutableStateOf(t.time) }
    var remind by remember(t.id) { mutableStateOf(t.remind) }
    var note by remember(t.id) { mutableStateOf(t.note) }
    var steps by remember(t.id) { mutableStateOf(t.steps) }
    var next by remember(t.id) { mutableStateOf("") }
    var photo by remember(t.id) { mutableStateOf(t.photo) }
    var sticker by remember(t.id) { mutableStateOf(t.sticker) }
    var large by remember(t.id) { mutableStateOf(false) }
    var choosing by remember(t.id) { mutableStateOf(false) }
    val now = remember(t.id) { LocalDateTime.now() }
    val day = (if (list == Lists.UPCOMING) DateWords.day(due) else DateWords.day(due)?.takeIf { it < now.toLocalDate() && t.list == Lists.TODAY && t.time == time }) ?: now.toLocalDate()

    fun result(): Task {
        var l = list
        val dated = l != Lists.ANYTIME; val daily = routine && l == Lists.TODAY
        var d = if (l == Lists.UPCOMING) due else null
        if (l == Lists.UPCOMING && d != null && d <= TodoStore.today()) l = Lists.TODAY
        // in Today a day is only kept for what has a time, a reminder or a label on the moodboard
        if (l == Lists.TODAY) d = if (daily || time == null && remind == Remind.NO && sticker.isEmpty()) null else if (t.list == Lists.TODAY && t.due != null) day.toString() else d ?: TodoStore.today()
        if (list == Lists.TODAY && t.due != null && t.sticker.isNotEmpty() && t.list == Lists.TODAY && !daily) d = t.due
        val tm = if (dated) time else null; val at = DateWords.day(d)
        val r = if (!dated) Remind.NO else if (daily) (if (remind == Remind.DAY) Remind.AT else remind) else if (at == null) Remind.NO else remind
        val moved = r != t.remind || d != t.due || tm != t.time || l == Lists.TODAY && daily != t.routine
        return t.copy(
            title = title.trim().ifEmpty { t.title }, list = l, priority = priority, routine = daily, due = d, time = tm, remind = r, note = note.trim(), photo = photo, sticker = sticker,
            steps = (steps + Step(next)).map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() },
            // a moment that has passed already isn't told again
            told = if (moved) System.currentTimeMillis() else t.told, later = if (moved) 0 else t.later,
        )
    }
    fun save() { val r = result(); if (r == t) onClose() else onSave(r) }
    BackHandler { if (choosing) choosing = false else if (large) large = false else save() }
    val shape = RoundedCornerShape(30.dp)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val high = maxHeight
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)).clickable(remember { MutableInteractionSource() }, null) { save() })
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().statusBarsPadding().imePadding().navigationBarsPadding().padding(12.dp).heightIn(max = high * .86f)
                .animateEnterExit(
                    enter = slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(240)),
                    exit = slideOutVertically(tween(260, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(180)),
                )
                .shadow(14.dp, shape).clip(shape).background(Paper)
                .clickable(remember { MutableInteractionSource() }, null) {}
                .padding(horizontal = 18.dp),
        ) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = 18.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BasicTextField(
                    title, { title = it },
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Track).padding(14.dp),
                    textStyle = sans(16, Ink, FontWeight.Medium), cursorBrush = SolidColor(Ink), maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { save() }),
                )
                ListSlider(list, counts) { list = it; if (it == Lists.UPCOMING && (due == null || due!! <= TodoStore.today())) due = TodoStore.inDays(1); if (it != Lists.ANYTIME) remind = Remind.best(DateWords.day(if (it == Lists.UPCOMING) due else null) ?: LocalDate.now(), DateWords.hour(time), remind, now) }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (list == Lists.UPCOMING) DueChips(due, door::pickDate, true) { due = it; remind = Remind.best(DateWords.day(it)!!, DateWords.hour(time), remind, now) }
                    Chip("PRIORITY P1", priority) { priority = !priority }
                    if (list == Lists.TODAY) Chip("ROUTINE", routine) { routine = !routine }
                }

                if (list != Lists.ANYTIME) {
                    val hour = DateWords.hour(time); val daily = routine && list == Lists.TODAY
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("REMIND ME", style = mono(10, Mut, 0.14f), modifier = Modifier.weight(1f))
                        // giving something a time is mostly to be reminded of it
                        Chip(hour?.let(DateWords::time) ?: "+ TIME", hour != null) { door.pickTime(time) { x -> val first = time == null; time = x; remind = if (first && remind == Remind.NO) (if (daily) Remind.AT else Remind.best(day, DateWords.hour(x), Remind.AT, now)) else if (daily) remind else Remind.best(day, DateWords.hour(x), remind, now) } }
                        if (hour != null) Chip("NO TIME", false) { time = null; if (remind != Remind.NO && !daily) remind = Remind.best(day, null, if (remind == Remind.DAY) Remind.DAY else Remind.AT, now) }
                    }
                    RemindSlider(day, hour, daily, if (hour == null && remind == Remind.TWO) Remind.AT else remind, now, true) { buzz(Buzz.Tick); remind = it }
                }

                Head(if (steps.isEmpty()) "STEPS" else "STEPS ${steps.count { it.done }}/${steps.size}")
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Track).padding(start = 4.dp)) {
                    steps.forEachIndexed { i, s ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).semantics { contentDescription = "Tick ${s.text}" }.clickable(remember { MutableInteractionSource() }, null) { buzz(Buzz.Tick); steps = steps.mapIndexed { k, x -> if (k == i) x.copy(done = !x.done) else x } }, contentAlignment = Alignment.Center) { Dot(s.done) }
                            BasicTextField(s.text, { v -> steps = steps.mapIndexed { k, x -> if (k == i) x.copy(text = v.replace("\n", " ")) else x } }, Modifier.weight(1f), cursorBrush = SolidColor(Ink),
                                textStyle = sans(15, if (s.done) Mut else Ink).copy(textDecoration = if (s.done) TextDecoration.LineThrough else null))
                            Cross("Remove ${s.text}") { buzz(Buzz.Tick); steps = steps.filterIndexed { k, _ -> k != i } }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("+", style = mono(15, Mut, 0f), textAlign = TextAlign.Center, modifier = Modifier.size(40.dp, 24.dp))
                        fun add() { if (next.isNotBlank()) { steps = steps + Step(next.trim()); next = ""; buzz(Buzz.Tick) } }
                        Hinted(next, "add a step_", Modifier.weight(1f).padding(vertical = 12.dp), true, { add() }) { next = it }
                    }
                }

                Head("NOTE")
                Hinted(note, "write a note_", Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Track).padding(14.dp), false, {}) { note = it }

                if (t.place.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Head("WHERE"); Text(t.place, style = sans(15, Ink), modifier = Modifier.padding(top = 4.dp)) }
                    Chip("MAP", false) { door.openMap(t.place) }
                }

                Head("PICTURE")
                if (photo.isNotEmpty() || sticker.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (photo.isNotEmpty()) rememberFile(TaskPhoto.file(c, photo), 500)?.let { Thumb(it, true, "Photo", { large = true }) { photo = "" } }
                    if (sticker.isNotEmpty()) rememberFile(Library.fullFile(c, sticker).takeIf { it.exists() }, 500)?.let { Thumb(it, false, "On your moodboard", { save(); door.openSticker(sticker) }) { sticker = "" } }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("+ PHOTO", false) { door.photo { photo = it } }
                    Chip("+ CAMERA", false) { door.camera { photo = it } }
                    Chip("+ FROM MOODBOARD", false) { choosing = true }
                }
            }
            Row(Modifier.padding(top = 4.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("DELETE", style = mono(11, Red, 0.12f), modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { onDelete() }.padding(horizontal = 10.dp, vertical = 14.dp))
                Spacer(Modifier.weight(1f))
                val src = remember { MutableInteractionSource() }
                Box(Modifier.then(rememberPressScale(src, 0.94f)).height(46.dp).clip(RoundedCornerShape(23.dp)).background(Ink).clickable(src, null) { save() }.padding(horizontal = 28.dp), contentAlignment = Alignment.Center) { Text("SAVE", style = mono(11, Paper, 0.14f)) }
            }
        }
        AnimatedVisibility(large && photo.isNotEmpty(), enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable(remember { MutableInteractionSource() }, null) { large = false }, contentAlignment = Alignment.Center) {
                if (photo.isNotEmpty()) rememberFile(TaskPhoto.file(c, photo), 1600)?.let { Image(it, "Photo", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            }
        }
        AnimatedVisibility(choosing, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) { StickerPicker({ choosing = false }) { sticker = it; choosing = false; buzz(Buzz.Confirm) } }
    }
}

@Composable
private fun Hinted(v: String, hint: String, m: Modifier, one: Boolean, done: () -> Unit, on: (String) -> Unit) =
    BasicTextField(v, on, m, singleLine = one, cursorBrush = SolidColor(Ink), textStyle = sans(15, Ink), keyboardOptions = if (one) KeyboardOptions(imeAction = ImeAction.Done) else KeyboardOptions.Default, keyboardActions = KeyboardActions(onDone = { done() }),
        decorationBox = { inner -> Box { if (v.isEmpty()) Text(hint, style = mono(13, Mut, 0f)); inner() } })

@Composable
private fun Cross(label: String, on: () -> Unit) = Box(Modifier.size(40.dp).semantics { contentDescription = label }.clickable(remember { MutableInteractionSource() }, null, onClick = on), contentAlignment = Alignment.Center) {
    val mut = Mut
    Canvas(Modifier.size(9.dp)) { drawLine(mut, androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Offset(size.width, size.height), 1.5.dp.toPx()); drawLine(mut, androidx.compose.ui.geometry.Offset(size.width, 0f), androidx.compose.ui.geometry.Offset(0f, size.height), 1.5.dp.toPx()) }
}

@Composable
private fun Thumb(b: ImageBitmap, filled: Boolean, label: String, on: () -> Unit, off: () -> Unit) {
    Box(Modifier.size(104.dp).clip(RoundedCornerShape(16.dp)).background(Track).clickable(onClick = on)) {
        Image(b, label, if (filled) Modifier.fillMaxSize() else Modifier.fillMaxSize().padding(8.dp), contentScale = if (filled) ContentScale.Crop else ContentScale.Fit)
        Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(28.dp).clip(CircleShape).background(Paper), contentAlignment = Alignment.Center) { Cross("Take off", off) }
    }
}

/** Everything on the moodboard, newest first. */
@Composable
private fun StickerPicker(onClose: () -> Unit, onPick: (String) -> Unit) {
    val c = LocalContext.current
    val all by produceState<List<Sticker>?>(null) { value = Library.load(c).let { d -> d.stickers.filter { s -> d.shows(s) && s.cols.any { !it.startsWith("g:") } }.sortedByDescending { it.t } } }
    Column(Modifier.fillMaxSize().background(Bg).clickable(remember { MutableInteractionSource() }, null) {}.statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("FROM YOUR MOODBOARD", style = mono(11, Mut, 0.12f), modifier = Modifier.weight(1f))
            Text("CLOSE", style = mono(11, Ink, 0.12f), modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClose).padding(14.dp))
        }
        if (all?.isEmpty() == true) Text("Nothing there yet", style = sans(20, Ink, FontWeight.SemiBold), modifier = Modifier.padding(22.dp))
        LazyVerticalGrid(GridCells.Fixed(3), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 60.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(all ?: emptyList(), key = { it.id }) { s ->
                Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Track).semantics { contentDescription = "Sticker" }.clickable { onPick(s.id) }.padding(10.dp), contentAlignment = Alignment.Center) {
                    rememberFile(Library.smallFile(c, s.id), 300)?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                }
            }
        }
    }
}
