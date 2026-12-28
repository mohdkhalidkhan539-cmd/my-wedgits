package com.stickerbook.app.gallery

import android.content.res.Configuration
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.stickerbook.app.R
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.at
import com.stickerbook.app.ui.rememberPressScale

private val Sans = FontFamily(Font(R.font.jakarta_semibold))
private val Mono = FontFamily(Font(R.font.dmmono_medium))

// as drawn for a screen 360 wide; everything grows a little on a larger one
private const val COLUMN = 148f
private val ROWS = listOf(98f, 75f, 98f, 75f, 98f, 75f)
private const val LABEL = 29f

/** Every widget at once, in its own shape. + puts one on the home screen straight away; tapping one shows it large first. */
@Composable
fun GalleryScreen(pieces: List<Piece>, placed: Set<String>, dark: Boolean, onAdd: (Piece) -> Unit) {
    val ctx = LocalContext.current
    val hour = remember { TodoArt.hourNow() }
    val p = remember(dark) { Pal.of(dark).at(hour) }
    val ink = Color(p.ink)
    // the moodboard's own light / dark setting decides, not only the phone's
    val pictures = remember(dark) {
        val night = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        val res = ctx.createConfigurationContext(Configuration(ctx.resources.configuration).apply { uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night }).resources
        pieces.map { BitmapFactory.decodeResource(res, it.picture, BitmapFactory.Options().apply { inScaled = false }).asImageBitmap() }
    }
    var open by remember { mutableStateOf<Int?>(null) }

    Box(Modifier.fillMaxSize().dots(p, dark)) {
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            val head = 74.dp; val foot = 8.dp
            val column = (maxWidth - 64.dp) / 2
            val room = maxHeight - head - foot - (LABEL * ROWS.size).dp
            val k = min(column / COLUMN, (room - 40.dp) / ROWS.sum()).value.coerceIn(0.72f, 1.4f)
            val gap = ((room - (ROWS.sum() * k).dp) / ROWS.size).coerceIn(8.dp, 24.dp)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
                Column(Modifier.height(head).padding(top = 12.dp)) {
                    Text("Widgets", fontFamily = Sans, fontSize = 27.sp, letterSpacing = (-0.015).em, color = ink, maxLines = 1)
                    Text("${pieces.size} WIDGETS" + if (placed.isEmpty()) "" else " · ${placed.size} ON YOUR HOME SCREEN", fontFamily = Mono, fontSize = 10.sp, letterSpacing = .09.em, color = Color(p.mut), maxLines = 1)
                }
                pieces.indices.chunked(2).forEachIndexed { r, pair ->
                    Row(Modifier.fillMaxWidth().padding(bottom = gap), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        pair.forEach { i -> Cell(pieces[i], pictures[i], pieces[i].name in placed, p, Modifier.width(column), column, (ROWS[r % ROWS.size] * k).dp, { open = i }) { onAdd(pieces[i]) } }
                    }
                }
            }
        }
        // the last one stays in the sheet while it slides away
        var last by remember { mutableStateOf(0) }
        open?.let { last = it }
        AnimatedVisibility(open != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(220))) {
            BackHandler { open = null }
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickable(remember { MutableInteractionSource() }, null) { open = null })
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .animateEnterExit(slideInVertically(tween(360, easing = FastOutSlowInEasing)) { it }, slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { it })
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).dots(p, dark)
                        .pointerInput(Unit) { detectTapGestures { } } // a tap beside the key stays in the sheet
                        .navigationBarsPadding().padding(start = 18.dp, top = 22.dp, end = 18.dp, bottom = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val piece = pieces[last]; val pic = pictures[last]
                    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                        Text(piece.name, fontFamily = Sans, fontSize = 24.sp, letterSpacing = (-0.012).em, color = ink, maxLines = 1)
                        Text(piece.tip, fontFamily = Mono, fontSize = 10.sp, letterSpacing = .09.em, color = Color(p.mut), maxLines = 1)
                    }
                    val shape = pic.width / pic.height.toFloat()
                    val large = if (shape > 1.35f) Modifier.fillMaxWidth().aspectRatio(shape) else Modifier.height(210.dp).aspectRatio(shape, matchHeightConstraintsFirst = true)
                    Image(pic, null, Modifier.padding(top = 18.dp, bottom = 22.dp).then(large), contentScale = ContentScale.Fit)
                    val src = remember { MutableInteractionSource() }
                    Box(
                        Modifier.padding(horizontal = 6.dp).fillMaxWidth().then(rememberPressScale(src, 0.97f)).height(52.dp).clip(CircleShape).background(Color(p.btn)).clickable(src, null) { onAdd(piece) },
                        contentAlignment = Alignment.Center,
                    ) { Text(if (piece.name in placed) "+ ADD ANOTHER" else "+ ADD TO HOME SCREEN", fontFamily = Mono, fontSize = 12.sp, letterSpacing = .1.em, color = Color(p.btnText)) }
                }
            }
        }
    }
}

/** One widget as large as its place allows, its name, and either where it is or the key that adds it. */
@Composable
private fun Cell(piece: Piece, pic: ImageBitmap, home: Boolean, p: Pal, modifier: Modifier, wide: Dp, high: Dp, onOpen: () -> Unit, onAdd: () -> Unit) {
    val ink = Color(p.ink)
    val shape = pic.width / pic.height.toFloat()
    val w = min(wide, high * shape)
    Column(modifier) {
        val src = remember { MutableInteractionSource() }
        Box(Modifier.height(high).fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = piece.name }.clickable(src, null, onClick = onOpen), contentAlignment = Alignment.BottomStart) {
            Image(pic, null, Modifier.then(rememberPressScale(src, 0.96f)).size(w, w / shape), contentScale = ContentScale.Fit)
        }
        Row(Modifier.fillMaxWidth().padding(top = 3.dp).height((LABEL - 3).dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(piece.name, Modifier.clickable(remember { MutableInteractionSource() }, null, onClick = onOpen), fontFamily = Sans, fontSize = 13.5.sp, color = ink, maxLines = 1)
            if (home) Text("ON HOME", fontFamily = Mono, fontSize = 8.5.sp, letterSpacing = .09.em, color = Color(p.mut), maxLines = 1)
            else {
                val add = remember { MutableInteractionSource() }
                Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
                    // the key is small, the spot a finger can hit is not
                    Box(Modifier.requiredSize(46.dp).semantics { contentDescription = "Add ${piece.name}" }.clickable(add, null, onClick = onAdd), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.then(rememberPressScale(add, 0.88f)).size(26.dp).shadow(2.dp, CircleShape).background(Color(p.knob), CircleShape)) {
                            val r = 5.dp.toPx(); val t = 1.9.dp.toPx()
                            drawLine(ink, center - Offset(r, 0f), center + Offset(r, 0f), t, StrokeCap.Round); drawLine(ink, center - Offset(0f, r), center + Offset(0f, r), t, StrokeCap.Round)
                        }
                    }
                }
            }
        }
    }
}

/** The warm grey board with its dot grid. */
private fun Modifier.dots(p: Pal, dark: Boolean) = drawWithCache {
    val step = 20.dp.toPx(); val pts = ArrayList<Offset>()
    var y = step / 2
    while (y < size.height) { var x = step / 2; while (x < size.width) { pts.add(Offset(x, y)); x += step }; y += step }
    val dot = Color(p.ink).copy(alpha = if (dark) .07f else .15f)
    onDrawBehind { drawRect(Color(p.bg)); drawPoints(pts, PointMode.Points, dot, strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round) }
}
