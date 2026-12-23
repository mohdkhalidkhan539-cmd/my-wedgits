package com.stickerbook.app.tickets

import android.graphics.Bitmap
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stickerbook.app.links.LinkArt
import com.stickerbook.app.spend.Ink
import com.stickerbook.app.spend.Mut
import com.stickerbook.app.spend.PillKey
import com.stickerbook.app.spend.board
import com.stickerbook.app.spend.mono
import com.stickerbook.app.spend.sans
import com.stickerbook.app.steps.OptionSlider
import com.stickerbook.app.ui.Buzz
import com.stickerbook.app.ui.Hand
import com.stickerbook.app.ui.rememberBuzz
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.min

private val drawn = object : LruCache<String, Bitmap>(48 * 1024) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount / 1024 }
private val TILT = floatArrayOf(-1.8f, 1.2f, -1f, 1.6f, -1.4f, .9f, -.8f, 1.5f, -1.7f)

/** All the tickets, three in a row, by month or by stars. One opens large and can be turned over. */
@Composable
fun TicketsScreen(all: List<Ticket>, ready: Boolean, onFilm: (String) -> Unit, onNote: (String, String) -> Unit, onStars: (String, Int) -> Unit, onDate: (Ticket) -> Unit) {
    val buzz = rememberBuzz()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val open = all.find { it.id == openId }
    LaunchedEffect(open == null, ready) { if (ready && open == null) openId = null } // taken back on the moodboard
    val groups = remember(all, tab) { TicketRules().let { r -> if (tab == 0) r.latest(all, LocalDate.now()) else r.best(all) } }
    Box(Modifier.fillMaxSize().board()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp).height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Tickets", style = sans(17f, Ink, FontWeight.SemiBold), modifier = Modifier.weight(1f))
                Text(if (open != null) "NO. ${open.number}" else "${all.size} ${if (all.size == 1) "FILM" else "FILMS"}", style = mono(10f, Mut))
            }
            Box(Modifier.weight(1f)) {
                androidx.compose.animation.AnimatedVisibility(openId == null, enter = fadeIn(tween(260)), exit = fadeOut(tween(160))) {
                    Column {
                        OptionSlider(listOf("LATEST", "BEST"), tab, { buzz(Buzz.Tick); tab = it }, Modifier.fillMaxWidth().padding(horizontal = 22.dp))
                        if (all.isEmpty()) { if (ready) Column(Modifier.padding(horizontal = 22.dp, vertical = 40.dp)) {
                            Text("No tickets yet", style = sans(20f, Ink, FontWeight.SemiBold))
                            Text("A film on your moodboard becomes a ticket\nwhen you mark it as seen.", style = sans(15f, Mut), modifier = Modifier.padding(top = 6.dp))
                        } } else key(tab) { BoxWithConstraints {
                            val z = (maxWidth.value - 44f - 20f) / 3 / TicketArt.W // the same on any screen width
                            LazyColumn(Modifier.fillMaxSize().testTag("box"), contentPadding = PaddingValues(start = 22.dp, end = 22.dp, bottom = 60.dp)) {
                                var n = 0
                                groups.forEach { g ->
                                    item { Row(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (g.stars > 0) Stars(g.stars, 15f, Ink, Mut.copy(alpha = .3f), Modifier.weight(1f)) else Text(g.name, style = sans(16f, Ink, FontWeight.SemiBold), modifier = Modifier.weight(1f))
                                        Text(g.words, style = mono(9.5f, Mut))
                                    } }
                                    g.tickets.chunked(3).forEach { row ->
                                        val first = n; n += row.size
                                        item(key = row.first().id) { Row(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            row.forEachIndexed { i, t -> Face(t, z, Modifier.graphicsLayer { rotationZ = TILT[(first + i) % 9] }
                                                .clickable(remember { MutableInteractionSource() }, null) { buzz(Buzz.Lift); openId = t.id }.semantics { contentDescription = "${t.title}, ticket ${t.no}" }) }
                                        } }
                                    }
                                }
                            }
                        } }
                    }
                }
                var last by remember { mutableStateOf(open) }
                if (open != null) last = open // it stays while it goes away
                androidx.compose.animation.AnimatedVisibility(open != null, enter = fadeIn(tween(240)) + scaleIn(tween(320, easing = FastOutSlowInEasing), .82f), exit = fadeOut(tween(200)) + scaleOut(tween(240), .88f)) {
                    last?.let { t -> key(t.id) { Large(t, { openId = null }, onFilm, onNote, onStars, onDate) } }
                }
            }
        }
    }
}

/** The front of a ticket at [z] dp a unit, drawn once and kept. */
@Composable
private fun Face(t: Ticket, z: Float, modifier: Modifier = Modifier) {
    val c = LocalContext.current; val scale = z * LocalDensity.current.density
    val name = "$t $scale ${LinkArt.coverFile(c, t.id).lastModified()}"
    val b by produceState(drawn[name], name) { if (value == null || drawn[name] == null) value = withContext(Dispatchers.Default) { TicketArt.one(c, t, scale) }.also { drawn.put(name, it) } }
    val e = TicketArt.EDGE * scale
    Box(modifier.size((TicketArt.W * z).dp, (TicketArt.H * z).dp).drawBehind {
        b?.let { drawImage(it.asImageBitmap(), dstOffset = IntOffset(-e.toInt(), -e.toInt()), dstSize = IntSize((size.width + 2 * e).toInt(), (size.height + 2 * e).toInt())) }
    })
}

@Composable
private fun Stars(n: Int, side: Float, on: Color, off: Color, modifier: Modifier = Modifier, onPick: ((Int) -> Unit)? = null) = Row(modifier.semantics { contentDescription = "$n of 5 stars" }) {
    for (i in 1..5) Canvas(Modifier.then(if (onPick != null) Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = "$i stars") { onPick(i) }.testTag("star$i") else Modifier).padding(end = (side * .17f).dp).size(side.dp)) {
        drawPath(TicketArt.star(size.width / 2, size.height / 2 + size.height * .04f, size.width / 2).asComposePath(), if (i <= n) on else off)
    }
}

@Composable
private fun Large(t: Ticket, onClose: () -> Unit, onFilm: (String) -> Unit, onNote: (String, String) -> Unit, onStars: (String, Int) -> Unit, onDate: (Ticket) -> Unit) {
    val buzz = rememberBuzz(); val focus = LocalFocusManager.current
    BackHandler(onBack = onClose)
    var back by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (back) 180f else 0f, tween(520, easing = FastOutSlowInEasing), label = "turn")
    // what is written goes to the film a moment after the last letter, and at once when the ticket is put away
    var words by rememberSaveable { mutableStateOf(t.note) }
    var written by remember { mutableStateOf(false) }
    val save by rememberUpdatedState { if (written) { written = false; onNote(t.id, words) } }
    LaunchedEffect(t.note) { if (!written) words = t.note }
    LaunchedEffect(words) { if (written) { delay(600); save() } }
    DisposableEffect(Unit) { onDispose { save() } }
    Column(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClick = onClose).navigationBarsPadding()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val z = min((maxWidth.value - 76f) / TicketArt.W, (maxHeight.value - 40f) / TicketArt.H)
            Box(Modifier.graphicsLayer { rotationZ = -1.2f; rotationY = turn; cameraDistance = 16f * density }.clickable(remember { MutableInteractionSource() }, null) { focus.clearFocus() }) {
                if (turn <= 90f) Face(t, z) else Box(Modifier.graphicsLayer { rotationY = 180f }) {
                    Back(t, z, words, { if (it.length <= 600) { written = true; words = it } }, { n -> buzz(Buzz.Tick); onStars(t.id, if (n == t.stars) 0 else n) }, { focus.clearFocus(); onDate(t) })
                }
            }
        }
        Row(Modifier.padding(start = 22.dp, end = 22.dp, bottom = 22.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillKey("SEE FILM", Modifier.weight(1f), ink = false) { save(); onFilm(t.id) }
            PillKey("TURN OVER", Modifier.weight(1f)) { focus.clearFocus(); buzz(Buzz.Tap); back = !back }
        }
    }
}

private val BackInk = Color(0xFF26251F); private val BackMut = Color(0xFF6B675C); private val Line = Color(0xFFCFC9B8); private val Pen = Color(0xFF2C3A73)

/** The back: paper in both looks, light and dark. Everything is placed in the ticket's own units, so it stays a ticket with any text size. */
@Composable
private fun Back(t: Ticket, z: Float, words: String, onWords: (String) -> Unit, onStars: (Int) -> Unit, onDate: () -> Unit) {
    val fs = LocalDensity.current.fontScale; fun u(n: Float) = (n * z).dp
    @Composable
    fun Small(s: String, x: Float, y: Float) = Text(s, style = mono(2.9f * z / fs, BackMut, .1f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.offset(u(x), u(y)).width(u(80f)))
    val d = TicketRules().day(t.seen)
    val unit = z * LocalDensity.current.density; val sheet = remember(unit) { TicketArt.back(unit).asImageBitmap() }
    Box(Modifier.size(u(TicketArt.W), u(TicketArt.H)).drawBehind {
        val e = TicketArt.EDGE * unit
        drawImage(sheet, dstOffset = IntOffset(-e.toInt(), -e.toInt()), dstSize = IntSize((size.width + 2 * e).toInt(), (size.height + 2 * e).toInt()))
        scale(size.width / TicketArt.W, size.width / TicketArt.W, Offset.Zero) {
            drawLine(Line, Offset(9f, 26f), Offset(89f, 26f), .4f)
            for (i in 0..2) drawLine(Line, Offset(9f, 48.2f + i * 11), Offset(89f, 48.2f + i * 11), .35f)
            drawLine(BackInk.copy(alpha = .5f), Offset(8f, 104f), Offset(90f, 104f), .7f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(1.6f, 1.6f)))
        }
    }) {
        val long = t.title.length > 24
        Column(Modifier.offset(u(9f), u(if (long) 6.4f else 8.4f)).width(u(80f))) {
            val s = if (long) 4.4f else 5.6f
            Text(t.title, style = sans(s * z / fs, BackInk, FontWeight.SemiBold).copy(lineHeight = (s * 1.18f * z / fs).sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(t.by?.let { if (it.length > 24) it.substringBefore(",") else it }, t.facts.ifEmpty { null }).joinToString(" · ").uppercase(), style = mono(2.9f * z / fs, BackMut, .05f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = u(1.2f)))
        }
        Small("WHAT I THOUGHT", 9f, 30.5f)
        val hand = TextStyle(fontFamily = Hand, fontWeight = FontWeight.Bold, fontSize = (8.6f * z / fs).sp, lineHeight = (11f * z / fs).sp, color = Pen)
        BasicTextField(words, onWords, Modifier.offset(u(9f), u(38f)).size(u(80f), u(33.4f)).testTag("thought"), textStyle = hand, cursorBrush = SolidColor(Pen),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { inner -> Box { if (words.isEmpty()) Text("Write something…", style = hand.copy(color = Pen.copy(alpha = .35f))); inner() } })
        Small("MY STARS", 9f, 78.8f)
        Stars(t.stars, 8.8f * z, BackInk, Color(0xFFD3D0C6), Modifier.offset(u(9f), u(86f)), onStars)
        Small("SEEN ON", 9f, 109.5f)
        Text(d.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)), style = sans(6f * z / fs, BackInk, FontWeight.SemiBold), maxLines = 1, modifier = Modifier.offset(u(9f), u(115.6f)))
        Small("${d.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)).uppercase()} · FILM ${t.no}", 9f, 126.8f)
        Box(Modifier.offset(u(63f), u(112f)).size(u(26f), u(14f)).clip(CircleShape).background(Color.White).border(1.dp, Line, CircleShape).clickable(onClick = onDate), contentAlignment = Alignment.Center) {
            Text("CHANGE", style = mono(3.3f * z / fs, BackInk, .1f), maxLines = 1)
        }
    }
}

