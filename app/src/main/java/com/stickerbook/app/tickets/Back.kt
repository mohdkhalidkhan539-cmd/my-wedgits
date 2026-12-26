package com.stickerbook.app.tickets

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlin.math.min
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import com.stickerbook.app.ui.Tone
import com.stickerbook.app.spend.mono
import com.stickerbook.app.spend.sans
import com.stickerbook.app.ui.Buzz
import com.stickerbook.app.ui.Hand
import com.stickerbook.app.ui.rememberPressScale
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "9:10 – 11:02 PM · 4 episodes" */
private fun night(k: Card, r: Run) = "${half(r.start)} – ${half(r.end)}" + if (k.many > 1) " · ${k.many} episodes" else ""

private val BInk get() = Color(if (Tone.light) 0xFF26251F else 0xFFEFEDE6); private val BMut get() = Color(if (Tone.light) 0xFF5F5C52 else 0xFFA8A59A); private val Hair get() = Color(if (Tone.light) 0xFFC6C2B6 else 0xFF35332E)
private val Pen get() = Color(if (Tone.light) 0xFF2C3A73 else 0xFFB9C4F2); private val BRed get() = Color(if (Tone.light) 0xFFE8442A else 0xFFFF5A3C); private val Key2 get() = Color(if (Tone.light) 0xFFF4F2EC else 0xFF403E38)
private fun half(t: Long) = Face.clock(t).substringBefore(' ')
private val FULL = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

/** What is written on the paper of a ticket, once it is pulled up over the poster. It is measured in the ticket's own units, so it fits with any text size. [way]: how far the paper goes. */
@Composable
internal fun Back(k: Card, p: Plan, desk: Desk, buzz: (Buzz) -> Unit, deck: Deck, way: Float, onUp: () -> Unit) {
    val focus = LocalFocusManager.current
    val s = p.u / p.d; val f = s / LocalDensity.current.fontScale
    // what is written is kept a moment after the last letter, and at once when the paper goes down
    var words by rememberSaveable(k.paper) { mutableStateOf(k.note) }; var written by remember { mutableStateOf(false) }
    val save by rememberUpdatedState { if (written) { written = false; desk.note(k.paper, words) } }
    LaunchedEffect(k.note) { if (!written) words = k.note }
    LaunchedEffect(words) { if (written) { delay(600); save() } }
    DisposableEffect(Unit) { onDispose { save() } }

    @Composable fun Small(t: String, color: Color = BMut, m: Modifier = Modifier) = Text(t, style = mono(12f * f, color, .06f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = m)
    @Composable fun Word(t: String, size: Float, m: Modifier = Modifier, weight: FontWeight = FontWeight.Medium, lines: Int = 1) = Text(t, style = sans(size * f, BInk, weight, -.012f).copy(lineHeight = (size * 1.2f * f).sp), maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = m)
    @Composable fun Line() = Box(Modifier.padding(vertical = (14 * s).dp).fillMaxWidth().height(1.dp).background(Hair))
    @Composable fun Link(t: String, color: Color = BInk, tag: String = t, onTap: () -> Unit) { val src = remember { MutableInteractionSource() }; Small(t, color, rememberPressScale(src).clickable(src, null) { focus.clearFocus(); buzz(Buzz.Tap); onTap() }.testTag(tag).padding(vertical = (9 * s).dp)) }
    @Composable fun RowScope.Key(t: String, dark: Boolean, onTap: () -> Unit) { val src = remember { MutableInteractionSource() }; Box(Modifier.weight(1f).then(rememberPressScale(src, .96f)).height((48 * s).dp).clip(CircleShape).background(if (dark) BInk else Key2).clickable(src, null) { focus.clearFocus(); buzz(Buzz.Tap); onTap() }.testTag(t), contentAlignment = Alignment.Center) { Small(t, if (dark) Color(Face.paper(!Tone.light)) else BInk) } }
    @Composable fun Label(t: String, link: String? = null, onTap: () -> Unit = {}) = Row(Modifier.fillMaxWidth().height((17 * s).dp).wrapContentHeight(unbounded = true), verticalAlignment = Alignment.CenterVertically) { Small(t, m = Modifier.weight(1f)); if (link != null) Link(link, onTap = onTap) }
    @Composable fun ColumnScope.Thought(label: String) {
        Small(label)
        val hand = TextStyle(fontFamily = Hand, fontWeight = FontWeight.Bold, fontSize = (25 * f).sp, lineHeight = (31 * f).sp, color = Pen)
        BasicTextField(words, { if (it.length <= 600) { written = true; words = it } }, Modifier.padding(top = (4 * s).dp).weight(1f).fillMaxWidth().drawBehind { var y = 31.5f * p.u; while (y < size.height + 1) { drawLine(Hair, Offset(0f, y), Offset(size.width, y), 1f); y += 31 * p.u } }.testTag("thought"), textStyle = hand, cursorBrush = SolidColor(Pen),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), decorationBox = { inner -> Box { if (words.isEmpty()) Text("Write something…", style = hand.copy(color = Pen.copy(alpha = .32f))); inner() } })
    }

    /** the film's own lettering, in place of its name */
    @Composable fun Own(b: Bitmap, high: Float, wide: Float) { val z = min(high / b.height, wide / b.width) * s; Image(remember(b) { b.asImageBitmap() }, k.title, Modifier.size((b.width * z).dp, (b.height * z).dp), contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.High) }
    @Composable fun Gap(h: Int) = Box(Modifier.height((h * s).dp))
    Box(Modifier.fillMaxSize().pointerInput(way) {
        val track = VelocityTracker()
        detectVerticalDragGestures({ focus.clearFocus(); save(); track.resetTracking() }, { deck.turn.to(deck.scope, if (deck.turn.value > .7f && track.calculateVelocity().y < 800 * p.d) 1f else 0f, Deck.FLIP, (-track.calculateVelocity().y / way).coerceIn(-8f, 8f)) }, { deck.turn.to(deck.scope, 1f, Deck.FLIP) }) { c, dy ->
            c.consume(); track.addPosition(c.uptimeMillis, Offset(0f, (1 - deck.turn.value) * way)); deck.turn.value = (deck.turn.value - dy / way).coerceIn(0f, 1.05f)
        }
    }.clickable(remember { MutableInteractionSource() }, null) { focus.clearFocus(); save(); buzz(Buzz.Lift); onUp() }.testTag("back")) {
        Column(Modifier.fillMaxSize().padding(start = (26 * s).dp, end = (26 * s).dp, top = (26 * s).dp, bottom = (6 * s).dp)) {
            val facts = if (k.look == Look.STRIP) "MARATHON · ${k.strip.size} MOVIES" else listOfNotNull(k.year, length(k.minutes).takeIf { k.pass == null }, k.pass?.let { k.facts }, k.kinds.firstOrNull()?.uppercase()).joinToString(" · ")
            val head = k.look == Look.SEEN || k.look == Look.DONE || k.look == Look.STRIP
            // a seen one begins with its evening, the others with their name
            val own = if (k.look == Look.STRIP) null else letters(k)
            if (head) { if (own != null) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Own(own, 36f, 250f); Box(Modifier.weight(1f)); k.year?.let { Small(it) } }; Gap(6) } else Small(if (k.look == Look.STRIP) facts else listOfNotNull(k.title.uppercase(), k.year).joinToString(" · ")); Gap(4); Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Word(k.day?.format(DATE) ?: "", 26f, Modifier.weight(1f)); if (k.look != Look.STRIP && k.times <= 1) Link("CHANGE") { desk.day(k) } } }
            else { if (own != null) { Own(own, 50f, 300f); Gap(5) } else Word(k.title, if (k.title.length > 30) 20f else 26f, lines = 2); Gap(5); Small(facts); Line() }
            when (k.look) {
                Look.SEEN, Look.DONE -> if (k.whole != null) {
                    Small(listOfNotNull(k.whole.words, length(k.minutes)).joinToString(" · "), m = Modifier.padding(top = (6 * s).dp)); Gap(16)
                    k.began?.let { b -> Label("STARTED", if (k.times <= 1) "CHANGE FIRST DAY" else null) { desk.day(k, true) }; Word(b.format(DATE), 18f, Modifier.padding(top = (3 * s).dp)); if (k.whole.nights > 1) Small("${k.whole.nights} EVENINGS", m = Modifier.padding(top = (4 * s).dp)); Gap(14) }
                    k.run?.let { r -> Small("THE LAST EVENING"); Word(night(k, r), 18f, Modifier.padding(top = (3 * s).dp)); Box(Modifier.padding(top = (8 * s).dp).fillMaxWidth().height((6 * s).dp)) { Evening(r, Modifier.fillMaxSize(), BInk) }; Gap(14) }
                    if (k.times > 1) { Small("WATCHED BEFORE"); k.days.dropLast(1).takeLast(2).reversed().forEach { Word(it.format(FULL), 18f, Modifier.padding(top = (3 * s).dp)) }; Gap(14) }
                    Thought("WHAT I THOUGHT"); Gap(12)
                    if (k.play != null || k.id.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy((10 * s).dp)) { if (k.play != null) Key("PLAY AGAIN", true) { desk.play(k) }; if (k.id.isNotEmpty()) Key("COLLECTION", k.play == null) { save(); desk.film(k.id) } }
                    Link("BACK TO SEASONS") { save(); desk.mend(k); onUp() }
                } else {
                    k.run?.let { r ->
                        Row(Modifier.fillMaxWidth().padding(top = (10 * s).dp)) { Word(half(r.start), 38f, Modifier.weight(1f)); Word(half(r.end), 38f) }
                        Box(Modifier.padding(top = (8 * s).dp).fillMaxWidth().height((6 * s).dp)) { Evening(r, Modifier.fillMaxSize(), BInk) }
                        val rest = r.breaks.sumOf { it.to - it.from } / 60_000
                        Small(listOfNotNull(if (r.sittings.size > 1) "OVER ${r.sittings.size} NIGHTS" else null, if (rest > 0) "$rest MIN BREAK" else null).joinToString(" · ").ifEmpty { "IN ONE GO" }, m = Modifier.padding(top = (9 * s).dp))
                    } ?: Small(listOfNotNull(length(k.minutes), "NO. ${k.number}").joinToString(" · "), m = Modifier.padding(top = (6 * s).dp))
                    Gap(20)
                    if (k.times > 1) {
                        Small("WATCHED BEFORE" + if (k.days.size > 3) " · ${k.days.size - 1} TIMES" else ""); Gap(3)
                        k.days.dropLast(1).takeLast(2).reversed().forEach { Word(it.format(FULL), 18f) }
                        Gap(16)
                    }
                    Thought("WHAT I THOUGHT"); Gap(12)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy((10 * s).dp)) { if (k.play != null) Key("PLAY AGAIN", true) { desk.play(k) }; Key("COLLECTION", k.play == null) { save(); desk.film(k.id) } }
                }
                Look.WAITING, Look.HALF, Look.LEFT -> {
                    if (k.look != Look.WAITING) {
                        Small(if (k.look == Look.LEFT) "YOU GAVE UP ON IT" else "STARTED"); if (k.began != null) Word(k.began.format(DATE), 18f, Modifier.padding(top = (4 * s).dp))
                        Box(Modifier.padding(top = (12 * s).dp).fillMaxWidth().height((8 * s).dp).clip(CircleShape).background(Hair)) { Box(Modifier.fillMaxWidth(k.share.coerceIn(.02f, 1f)).height((8 * s).dp).clip(CircleShape).background(if (k.look == Look.HALF) BRed else BMut)) }
                        Small(k.whole?.words ?: "${if (k.left < 100) "${k.left} MIN" else length(k.left)} LEFT", m = Modifier.padding(top = (7 * s).dp)); Line()
                    }
                    Thought("NOTE")
                    Row(Modifier.fillMaxWidth().padding(top = (8 * s).dp), horizontalArrangement = Arrangement.spacedBy((8 * s).dp)) {
                        if (k.look == Look.LEFT) Key("TAKE IT BACK", true) { desk.giveUp(k, false) } else { Key("ALREADY SEEN", true) { desk.tear(k); onUp() }; if (k.look == Look.HALF) Key("GIVE UP", false) { desk.giveUp(k, true); onUp() } }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Small(if (k.look == Look.LEFT) "" else "NO. ${k.number}", m = Modifier.weight(1f)); if (k.id.isNotEmpty()) Link("COLLECTION") { save(); desk.film(k.id) } }
                }
                Look.ADVANCE -> {
                    Label("COMES OUT", "CHANGE") { desk.out(k) }
                    Word(k.out?.format(DATE) ?: "", 18f, Modifier.padding(top = (4 * s).dp)); Small(if (k.toGo == 1) "TOMORROW" else "IN ${k.toGo} DAYS", m = Modifier.padding(top = (5 * s).dp)); Line()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy((8 * s).dp)) { Key("REMIND ME", k.remind) { desk.remind(k, true) }; Key("DON’T", !k.remind) { desk.remind(k, false) } }
                    Line(); Thought("NOTE")
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Link("ALREADY SEEN") { desk.tear(k); onUp() }; Box(Modifier.weight(1f)); Link("COLLECTION") { save(); desk.film(k.id) } }
                }
                Look.PASS -> {
                    val q = k.pass!!; val v = Modifier.padding(top = (3 * s).dp)
                    k.began?.let { Label("STARTED", if (q.holes.isNotEmpty()) "CHANGE FIRST DAY" else null) { desk.day(k, true) }; Word(it.format(DATE), 18f, v); Gap(13) }
                    k.day?.let { Label(if (q.next == null) "FINISHED" else "LAST WATCHED", if (q.holes.isNotEmpty() && k.left == 0) "CHANGE" else null) { desk.day(k) }; Word(it.format(DATE), 18f, v); k.run?.let { r -> Small(night(k, r).uppercase(), m = Modifier.padding(top = (4 * s).dp)) }; Gap(13) }
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) { Small("SEEN"); Word(k.whole?.let { "All ${it.episodes} episodes" } ?: "${q.holes.size} of ${q.size}", 18f, v) }
                        if (q.next != null) length(q.left * q.minutes)?.let { Column(Modifier.weight(1f)) { Small("STILL TO GO"); Word(it.lowercase(), 18f, v) } }
                    }
                    if (k.left > 0) { Box(Modifier.padding(top = (12 * s).dp).fillMaxWidth().height((8 * s).dp).clip(CircleShape).background(Hair)) { Box(Modifier.fillMaxWidth(k.share.coerceIn(.02f, 1f)).height((8 * s).dp).clip(CircleShape).background(BRed)) }; Small("EPISODE ${q.next} · ${k.left} MIN LEFT", m = Modifier.padding(top = (7 * s).dp)) }
                    Line(); Thought("NOTE")
                    var sure by remember { mutableStateOf(false) }; LaunchedEffect(sure) { if (sure) { delay(3000); sure = false } }; var all by remember { mutableStateOf(false) }; LaunchedEffect(all) { if (all) { delay(3000); all = false } }
                    if (!k.full) Row(Modifier.fillMaxWidth().padding(top = (8 * s).dp), horizontalArrangement = Arrangement.spacedBy((8 * s).dp)) {
                        Key(if (all) "TAP AGAIN" else "ALL SEEN", true) { if (all) { save(); desk.tear(k); onUp() } else all = true }
                        if (q.holes.isNotEmpty() || k.left > 0) Key("GIVE UP", false) { save(); desk.giveUp(k, true); onUp() }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) { Link(if (sure) "TAP AGAIN TO THROW IT AWAY" else "THROW AWAY", if (sure) BRed else BInk, "away") { if (sure) { onUp(); desk.takeAway(q.show) } else sure = true }; Box(Modifier.weight(1f)); if (k.id.isNotEmpty() && !sure) Link("COLLECTION") { desk.film(k.id) } }
                }
                Look.STRIP -> {
                    Gap(22)
                    k.strip.forEach { x -> Row(Modifier.fillMaxWidth().padding(bottom = (14 * s).dp)) { Column(Modifier.weight(1f)) { Word(x.title, 17f); x.run?.let { r -> Small("${Face.clock(r.sittings.last().start)} – ${Face.clock(r.end)}", m = Modifier.padding(top = (3 * s).dp)) } }; Small("NO. ${x.number}", m = Modifier.padding(top = (5 * s).dp)) } }
                    Box(Modifier.weight(1f)); k.run?.let { Small("${length(((it.end - it.start) / 60_000).toInt())} FROM FIRST TO LAST", m = Modifier.padding(bottom = (10 * s).dp)) }
                }
            }
        }
    }
}
