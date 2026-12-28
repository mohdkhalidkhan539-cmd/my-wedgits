package com.stickerbook.app.todo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.Sticker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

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
internal fun rememberFile(f: File?, side: Int): ImageBitmap? {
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
internal fun Dot(done: Boolean) {
    val ink = Ink; val mut = Mut
    Canvas(Modifier.size(12.dp)) { if (done) drawCircle(mut) else drawCircle(ink, size.minDimension / 2 - .75.dp.toPx(), style = Stroke(1.4.dp.toPx())) }
}

@Composable
internal fun Cross(label: String, on: () -> Unit) = Box(Modifier.size(40.dp).semantics { contentDescription = label }.clickable(remember { MutableInteractionSource() }, null, onClick = on), contentAlignment = Alignment.Center) {
    val mut = Mut
    Canvas(Modifier.size(9.dp)) { drawLine(mut, androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Offset(size.width, size.height), 1.5.dp.toPx()); drawLine(mut, androidx.compose.ui.geometry.Offset(size.width, 0f), androidx.compose.ui.geometry.Offset(0f, size.height), 1.5.dp.toPx()) }
}

/** Everything on the moodboard, newest first. */
@Composable
internal fun StickerPicker(onClose: () -> Unit, onPick: (String) -> Unit) {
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
