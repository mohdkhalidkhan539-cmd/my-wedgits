package com.stickerbook.app.tickets

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.stickerbook.app.ui.Tone
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stickerbook.app.spend.Ink
import com.stickerbook.app.spend.Mut
import com.stickerbook.app.spend.board
import com.stickerbook.app.spend.mono
import com.stickerbook.app.spend.sans
import com.stickerbook.app.ui.Buzz
import com.stickerbook.app.ui.rememberBuzz
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** "Which would you watch again tonight?" The new film stays above, the others of its kind come past below, with a strip of ticket paper between them. [onDone]: its place, or null when skipped. */
@Composable
internal fun Compare(id: String, kind: String, films: List<Ticket>, kept: Kept, p: Plan, onLight: (Boolean?) -> Unit, onDone: (List<String>?) -> Unit) {
    val buzz = rememberBuzz(); val scope = rememberCoroutineScope(); val others = remember(id) { Better.others(id, kind, films, kept) }
    var answers by remember(id) { mutableStateOf<List<Boolean?>>(emptyList()) }; var place by remember(id) { mutableStateOf<List<String>?>(null) }
    val mine = films.find { it.id == id }; val ask = if (place == null) Better.ask(others, answers) else null; val all = minOf(3, generateSequence(others.size) { if (it > 0) it / 2 else null }.takeWhile { it > 0 }.count())
    val pop = remember { Animatable(1f) }; val come = remember(id) { Animatable(0f) }; var busy by remember { mutableStateOf(false) }; var other by remember(id) { mutableStateOf(ask) }
    LaunchedEffect(id) { come.animateTo(1f, spring(.74f, 170f)) }
    fun answer(a: Boolean?) {
        if (busy) return; busy = true; buzz(Buzz.Tap)
        scope.launch {
            if (a == true) { pop.animateTo(1.045f, tween(110)); pop.animateTo(1f, spring(.45f, 500f)) } else delay(90)
            val l = answers + a; val next = if (a == null) null else Better.ask(others, l)
            if (next == null) { val order = Better.place(id, others, l); answers = l; place = order; buzz(Buzz.Confirm); delay(1500); onDone(order) } else { answers = l; other = next }
            busy = false
        }
    }
    BackHandler { onDone(place) }
    val tone = Tone.light; val round by Posters.round.collectAsState()
    LaunchedEffect(id, place, tone, round) { if (place != null) onLight(tone) else { for (i in 0 until 30) { if (Posters.has(id, 1)) break; delay(50) }; onLight(Posters.bright(id)) } }
    DisposableEffect(Unit) { onDispose { onLight(null) } }
    val d = LocalDensity.current; val strip = 132 * p.u; val half = (p.high - strip) / 2 + 8 * p.u; fun Float.dp() = with(d) { toDp() }
    Box(Modifier.fillMaxSize().board().clickable(remember { MutableInteractionSource() }, null) { }.testTag("compare")) {
        AnimatedContent(other, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(half.dp()).graphicsLayer { translationY = (1 - come.value) * size.height }, transitionSpec = { slideInHorizontally(spring(1f, 260f)) { it } togetherWith slideOutHorizontally(spring(1f, 260f)) { -it / 3 } }, label = "other") { o ->
            Half(films.find { it.id == o }, .12f, p, Modifier.fillMaxSize().testTag("other")) { answer(false) }
        }
        Half(mine, .9f, p, Modifier.fillMaxWidth().height(half.dp()).graphicsLayer { translationY = (come.value - 1) * size.height; scaleX = pop.value; scaleY = pop.value; transformOrigin = TransformOrigin(.5f, 1f) }.testTag("mine")) { answer(true) }
        Column(Modifier.align(Alignment.Center).fillMaxWidth().height(strip.dp()).sheet(p.u, both = true), Arrangement.Center, Alignment.CenterHorizontally) {
            Text("Which would you watch again tonight?", style = sans(20f, Ink, spacing = -.01f), maxLines = 1, softWrap = false)
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("NEITHER", style = mono(12f, Ink, .06f), modifier = Modifier.clickable(remember { MutableInteractionSource() }, null) { answer(null) }.padding(16.dp).testTag("neither"))
                Text("${kind.uppercase()} · ${minOf(answers.size + 1, all)} / $all", style = mono(12f, Mut, .06f), maxLines = 1)
                Text("SKIP", style = mono(12f, Ink, .06f), modifier = Modifier.clickable(remember { MutableInteractionSource() }, null) { if (!busy) { buzz(Buzz.Tick); onDone(null) } }.padding(16.dp).testTag("skip"))
            }
        }
        // its place: the paper opens over both of them
        AnimatedVisibility(place != null, enter = expandVertically(spring(1f, 320f), Alignment.CenterVertically) + fadeIn(tween(120)), exit = fadeOut(tween(160))) {
            val done = place ?: return@AnimatedVisibility
            Column(Modifier.fillMaxSize().background(Color(Face.paper(!tone))), Arrangement.Center, Alignment.CenterHorizontally) {
                val n = done.indexOf(id) + 1; val up = remember { Animatable(.7f) }; LaunchedEffect(Unit) { up.animateTo(1f, spring(.5f, 300f)) }
                Text("$n", style = sans(120f, Ink, FontWeight.Medium, -.05f), modifier = Modifier.graphicsLayer { scaleX = up.value; scaleY = up.value })
                Text("OF ${done.size} IN ${kind.uppercase()}", style = mono(12f, Mut)); Text(mine?.title ?: "", style = sans(20f, Ink), textAlign = TextAlign.Center, modifier = Modifier.padding(start = 40.dp, end = 40.dp, top = 14.dp))
            }
        }
    }
}

/** Half the screen for one film. [at]: the part of its poster that is seen, 0 the top. */
@Composable
private fun Half(t: Ticket?, at: Float, p: Plan, modifier: Modifier, onTap: () -> Unit) {
    if (t == null) return
    val k = remember(t) { Card("f:${t.id}", Look.SEEN, t.title, t.year, t.kinds, t.minutes, t.id, t.id) }; val b = posters(k, p.wide.toInt()).firstOrNull()
    Box(modifier.background(Color(0xFF3A302A)).clickable(remember { MutableInteractionSource() }, null, onClick = onTap).semantics { contentDescription = t.title }) {
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), alignment = BiasAlignment(0f, at * 2 - 1), contentScale = ContentScale.Crop) else Text(t.title, style = sans(30f, Color.White), textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(30.dp))
    }
}
