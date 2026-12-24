package com.stickerbook.app.tickets

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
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

/** "Which would you watch again tonight?" The new film keeps lying on top, the others of its kind come past. [onDone]: its place, or null when skipped. */
@Composable
internal fun Compare(id: String, kind: String, films: List<Ticket>, kept: Kept, p: Plan, onDone: (List<String>?) -> Unit) {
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
    Box(Modifier.fillMaxSize().board().clickable(remember { MutableInteractionSource() }, null) { }.testTag("compare")) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(kind, style = sans(22f, Ink, FontWeight.SemiBold, -.015f), modifier = Modifier.weight(1f)); if (place == null) Text("${minOf(answers.size + 1, all)} / $all", style = mono(10.5f, Mut))
            }
            AnimatedContent(place, Modifier.weight(1f), transitionSpec = { fadeIn(tween(260, 120)) togetherWith fadeOut(tween(160)) }, label = "result") { done ->
                if (done == null) Column(Modifier.fillMaxSize(), Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
                    Text("Which would you\nwatch again tonight?", style = sans(23f, Ink, FontWeight.SemiBold, -.02f).copy(lineHeight = androidx.compose.ui.unit.TextUnit(29f, androidx.compose.ui.unit.TextUnitType.Sp)), textAlign = TextAlign.Center)
                    Lying(mine, p, -1.6f, Modifier.graphicsLayer { val e = come.value; translationY = (e - 1) * size.height * 1.6f; rotationZ = (1 - e) * -10; scaleX = pop.value; scaleY = pop.value }.testTag("mine")) { answer(true) }
                    AnimatedContent(other, Modifier.graphicsLayer { val e = come.value; translationY = (1 - e) * size.height * 1.8f; rotationZ = (1 - e) * 9 }, transitionSpec = { (slideInHorizontally(spring(.8f, 240f)) { it * 5 / 4 } + fadeIn(tween(160))) togetherWith (slideOutHorizontally(tween(280)) { -it * 5 / 4 } + fadeOut(tween(260))) using androidx.compose.animation.SizeTransform(clip = false) }, label = "other") { o ->
                        Lying(films.find { it.id == o }, p, 1.4f, Modifier.testTag("other")) { answer(false) }
                    }
                } else Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                    val n = done.indexOf(id) + 1; val up = remember { Animatable(.7f) }; LaunchedEffect(Unit) { up.animateTo(1f, spring(.5f, 300f)) }
                    Text("$n", style = sans(120f, Ink, FontWeight.SemiBold, -.05f), modifier = Modifier.graphicsLayer { scaleX = up.value; scaleY = up.value })
                    Text("OF ${done.size} IN ${kind.uppercase()}", style = mono(11f, Mut)); Text(mine?.title ?: "", style = sans(20f, Ink, FontWeight.SemiBold), textAlign = TextAlign.Center, modifier = Modifier.padding(start = 40.dp, end = 40.dp, top = 14.dp))
                }
            }
            Row(Modifier.height(72.dp).graphicsLayer { alpha = if (place == null) 1f else 0f }, verticalAlignment = Alignment.CenterVertically) {
                Text("NEITHER", style = mono(11.5f, Ink), modifier = Modifier.clickable(remember { MutableInteractionSource() }, null) { answer(null) }.padding(18.dp).testTag("neither")); Text("·", style = mono(11.5f, Mut)); Text("SKIP", style = mono(11.5f, Ink), modifier = Modifier.clickable(remember { MutableInteractionSource() }, null) { if (!busy) { buzz(Buzz.Tick); onDone(null) } }.padding(18.dp).testTag("skip"))
            }
        }
    }
}

@Composable
private fun Lying(t: Ticket?, p: Plan, turn: Float, modifier: Modifier, onTap: () -> Unit) {
    if (t == null) return
    val c = LocalContext.current; val d = LocalDensity.current; val w = p.wide - 56 * p.d; val k = remember(t) { Card("f:${t.id}", Look.SEEN, t.title, t.year, t.kinds, t.minutes, t.id, t.id) }; val pics = posters(k, w.toInt()); val face = remember { Face(c) }; val h = 196f * minOf(1f, p.high / (840 * p.d))
    Box(modifier.width(with(d) { w.toDp() }).height(with(d) { (h * w / Face.W).toDp() }).graphicsLayer { rotationZ = turn }.clickable(remember { MutableInteractionSource() }, null, onClick = onTap).semantics { contentDescription = t.title }.drawBehind {
        drawIntoCanvas { face.lying(it.nativeCanvas, t.title, "SEEN ${Face.day(Life().evening(t.seen))}", t.id.hashCode(), size.width, h, pics.firstOrNull(), false) }
    })
}
