package com.stickerbook.app.tickets

import android.graphics.Bitmap
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.stickerbook.app.links.LinkMeta
import com.stickerbook.app.spend.Ink
import com.stickerbook.app.spend.Mut
import com.stickerbook.app.spend.Paper
import com.stickerbook.app.spend.PillKey
import com.stickerbook.app.spend.Red
import com.stickerbook.app.spend.Rule
import com.stickerbook.app.spend.board
import com.stickerbook.app.spend.mono
import com.stickerbook.app.spend.sans
import com.stickerbook.app.ui.Buzz
import com.stickerbook.app.ui.rememberBuzz
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.hypot

/** the pictures of what was found; "tt1+": large */
internal val thumbs = LruCache<String, Bitmap>(80)

/** The film, show or anime that is typed becomes a ticket. The screen opens out of the + key. */
@Composable
internal fun AddTicket(open: Boolean, p: Plan, desk: Desk, onClose: () -> Unit, onAdded: (String) -> Unit) {
    val grow = remember { Animatable(0f) }; var there by remember { mutableStateOf(false) }
    LaunchedEffect(open) { if (open) { there = true; grow.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) } else if (there) { grow.animateTo(0f, tween(300, easing = FastOutSlowInEasing)); there = false } }
    if (!there && !open) return
    val at = Offset(p.wide - 46 * p.d, p.barTop + 26 * p.d); val far = hypot(at.x, at.y)
    Box(Modifier.fillMaxSize().zIndex(6f).graphicsLayer {
        val r = 26 * p.d + (far - 26 * p.d) * grow.value; alpha = (grow.value * 8).coerceAtMost(1f); clip = grow.value < 1f; if (clip) shape = GenericShape { _, _ -> addOval(Rect(at, r)) }
    }.board().clickable(remember { MutableInteractionSource() }, null) { }) { Search(open, p, desk, onClose, onAdded) }
}

@Composable
private fun Search(open: Boolean, p: Plan, desk: Desk, onClose: () -> Unit, onAdded: (String) -> Unit) {
    val buzz = rememberBuzz(); val focus = LocalFocusManager.current; val scope = rememberCoroutineScope(); val typing = remember { FocusRequester() }; val today = remember { LocalDate.now() }
    var words by remember { mutableStateOf("") }; var found by remember { mutableStateOf<List<Found>?>(emptyList()) }; var asked by remember { mutableStateOf("") }; var picked by remember { mutableStateOf<Found?>(null) }; var busy by remember { mutableStateOf(false) }
    val known = remember { mutableStateMapOf<String, Known>() }
    BackHandler(open) { if (picked != null) picked = null else onClose() }
    LaunchedEffect(Unit) { delay(240); runCatching { typing.requestFocus() } }
    LaunchedEffect(words) { val q = words.trim(); if (q.length < 2) { found = emptyList(); asked = ""; picked = null; return@LaunchedEffect }; delay(320); val l = desk.search(q); found = l; asked = q; if (picked != null && l?.none { it.id == picked?.id } != false) picked = null }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(start = 22.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Add a ticket", style = sans(22f, Ink, FontWeight.SemiBold, -.015f), modifier = Modifier.weight(1f))
            Text("CLOSE", style = mono(10.5f, Mut), modifier = Modifier.clickable(remember { MutableInteractionSource() }, null) { buzz(Buzz.Tap); focus.clearFocus(); onClose() }.padding(18.dp))
        }
        BasicTextField(words, { words = it.take(80) }, Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().focusRequester(typing).testTag("name"), textStyle = sans(17f, Ink), singleLine = true, cursorBrush = SolidColor(Red),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            decorationBox = { inner -> Box(Modifier.fillMaxWidth().height(52.dp).background(Track, CircleShape).padding(horizontal = 22.dp), contentAlignment = Alignment.CenterStart) { if (words.isEmpty()) Text("Movie, show or anime", style = sans(17f, Mut, FontWeight.Normal), modifier = Modifier.padding(start = 3.dp)); inner() } })
        val l = found
        Box(Modifier.weight(1f)) {
            if (words.trim().length >= 2 && asked == words.trim() && l.isNullOrEmpty()) Text(if (l == null) "No internet right now." else "Nothing found with that name.", style = sans(15f, Mut), modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp))
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
                itemsIndexed(l.orEmpty(), key = { _, f -> f.id }) { i, f ->
                    val on = f.id == picked?.id; val lift by animateFloatAsState(if (on) 1f else 0f, spring(.75f, 500f), label = "row"); val under by animateColorAsState(if (on) Paper else androidx.compose.ui.graphics.Color.Transparent, tween(160), label = "under")
                    LaunchedEffect(f.id) { delay(i * 60L); if (known[f.id] == null) desk.about(f)?.let { known[f.id] = it } }
                    Row(Modifier.animateItem().fillMaxWidth().graphicsLayer { scaleX = 1 + .012f * lift; scaleY = 1 + .012f * lift }.shadow((3 * lift).dp, RoundedCornerShape(18.dp)).background(under, RoundedCornerShape(18.dp)).clickable(remember { MutableInteractionSource() }, null) { focus.clearFocus(); buzz(Buzz.Tick); picked = if (on) null else f }.padding(10.dp).testTag("found$i"), verticalAlignment = Alignment.CenterVertically) {
                        val b by produceState(thumbs[f.id], f.id) { if (value == null) LinkMeta.image(Cinema.small(f.id), 300)?.let { thumbs.put(f.id, it); value = it } }; val rule = Rule
                        Box(Modifier.size(40.dp, 58.dp).clip(RoundedCornerShape(6.dp)).background(rule)) { val seen by animateFloatAsState(if (b == null) 0f else 1f, tween(200), label = "thumb"); b?.let { androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.fillMaxSize().graphicsLayer { alpha = seen }, contentScale = ContentScale.Crop) } }
                        Column(Modifier.padding(start = 14.dp).weight(1f)) {
                            Text(f.name, style = sans(16f, Ink, FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(known[f.id]?.line(today) ?: listOfNotNull(if (f.show) "TV SHOW" else null, f.year?.toString()).joinToString(" · "), style = mono(9.8f, Mut, .06f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
        // the ticket it will be, and where it goes
        var last by remember { mutableStateOf(picked) }; if (picked != null) last = picked
        AnimatedVisibility(picked != null, enter = slideInVertically(spring(.78f, 300f)) { it } + fadeIn(tween(160)), exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(160))) {
            last?.let { f ->
                val k = known[f.id]; val soon = k?.out?.let { it > today } == true
                Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp, top = 6.dp)) {
                    Preview(f, k?.line(today) ?: "", p)
                    fun add(seen: Boolean) { if (busy) return; busy = true; buzz(Buzz.Tap); scope.launch { val x = k ?: desk.about(f) ?: Known(f.id, f.show, f.name, f.year, 0, emptyList(), null, null, emptyMap(), false); val key = desk.add(x, seen); busy = false; if (key != null) onAdded(key) } }
                    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (f.show) PillKey(if (busy) "…" else "GET THE PASS", Modifier.weight(1f).testTag("add1")) { add(false) }
                        else { PillKey(if (busy) "…" else if (soon) "ADVANCE TICKET" else "TO WATCH", Modifier.weight(1f).testTag("add1")) { add(false) }; if (!soon) PillKey("ALREADY SEEN", Modifier.weight(1f).testTag("add2"), ink = false) { add(true) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun Preview(f: Found, line: String, p: Plan) {
    val c = LocalContext.current; val face = remember { Face(c) }; val w = 300 * p.d
    val b by produceState(thumbs["${f.id}+"] ?: thumbs[f.id], f.id) { value = thumbs["${f.id}+"] ?: thumbs[f.id]; if (thumbs["${f.id}+"] == null) { LinkMeta.image(Cinema.poster(f.id))?.let { thumbs.put("${f.id}+", it); value = it } } }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Box(Modifier.width(300.dp).height((142 * 300 / Face.W).dp).graphicsLayer { rotationZ = -1.5f }.drawBehind { drawIntoCanvas { face.lying(it.nativeCanvas, f.name, line, f.id.hashCode(), w, 142f, b, true) } }) }
}
