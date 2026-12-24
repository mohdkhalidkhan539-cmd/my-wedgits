package com.stickerbook.app.tickets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stickerbook.app.spend.Bg
import com.stickerbook.app.spend.mono
import com.stickerbook.app.spend.sans
import com.stickerbook.app.ui.Buzz
import com.stickerbook.app.ui.Hand
import com.stickerbook.app.ui.rememberPressScale
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val BInk = Color(0xFF26251F); private val BMut = Color(0xFF6B675C); private val Hair = Color(0xFFD3CCBB); private val Pen = Color(0xFF2C3A73); private val BRed = Color(0xFFE8442A)
private val FULL = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

/** The other side of a ticket: paper in both looks, light and dark. It is measured in the ticket's own units, so it stays a ticket with any text size. */
@Composable
internal fun Back(k: Card, p: Plan, desk: Desk, buzz: (Buzz) -> Unit, onUp: () -> Unit) {
    val c = LocalContext.current; val focus = LocalFocusManager.current; val face = remember { Face(c) }; val bg = Bg.toArgb()
    val s = p.u / p.d; val f = s / LocalDensity.current.fontScale
    // what is written is kept a moment after the last letter, and at once when the ticket is turned
    var words by rememberSaveable(k.id) { mutableStateOf(k.note) }; var written by remember { mutableStateOf(false) }
    val save by rememberUpdatedState { if (written) { written = false; desk.note(k.id, words) } }
    LaunchedEffect(k.note) { if (!written) words = k.note }
    LaunchedEffect(words) { if (written) { delay(600); save() } }
    DisposableEffect(Unit) { onDispose { save() } }

    @Composable fun Small(t: String, color: Color = BMut, m: Modifier = Modifier) = Text(t, style = mono(10f * f, color, .07f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = m)
    @Composable fun Word(t: String, size: Float, m: Modifier = Modifier, weight: FontWeight = FontWeight.SemiBold, lines: Int = 1) = Text(t, style = sans(size * f, BInk, weight, -.012f).copy(lineHeight = (size * 1.2f * f).sp), maxLines = lines, overflow = TextOverflow.Ellipsis, modifier = m)
    @Composable fun Line() = Box(Modifier.padding(vertical = (13 * s).dp).fillMaxWidth().height(1.dp).background(Hair))
    @Composable fun Link(t: String, color: Color = BInk, tag: String = t, onTap: () -> Unit) { val src = remember { MutableInteractionSource() }; Small(t, color, rememberPressScale(src).clickable(src, null) { focus.clearFocus(); buzz(Buzz.Tap); onTap() }.testTag(tag).padding(vertical = (9 * s).dp)) }
    @Composable fun RowScope.Key(t: String, dark: Boolean, onTap: () -> Unit) { val src = remember { MutableInteractionSource() }; Box(Modifier.weight(1f).then(rememberPressScale(src, .96f)).height((44 * s).dp).clip(CircleShape).background(if (dark) BInk else Color.White).then(if (dark) Modifier else Modifier.border(1.dp, Hair, CircleShape)).clickable(src, null) { focus.clearFocus(); buzz(Buzz.Tap); onTap() }.testTag(t), contentAlignment = Alignment.Center) { Small(t, if (dark) Color(0xFFF3EFE4) else BInk) } }
    @Composable fun Label(t: String, link: String? = null, onTap: () -> Unit = {}) = Row(Modifier.fillMaxWidth().height((17 * s).dp).wrapContentHeight(unbounded = true), verticalAlignment = Alignment.CenterVertically) { Small(t, m = Modifier.weight(1f)); if (link != null) Link(link, onTap = onTap) }
    @Composable fun ColumnScope.Thought(label: String) {
        Small(label)
        val hand = TextStyle(fontFamily = Hand, fontWeight = FontWeight.Bold, fontSize = (25 * f).sp, lineHeight = (31 * f).sp, color = Pen)
        BasicTextField(words, { if (it.length <= 600) { written = true; words = it } }, Modifier.padding(top = (4 * s).dp).weight(1f).fillMaxWidth().drawBehind { var y = 31.5f * p.u; while (y < size.height) { drawLine(Hair, Offset(0f, y), Offset(size.width, y), 1f); y += 31 * p.u } }.testTag("thought"), textStyle = hand, cursorBrush = SolidColor(Pen),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), decorationBox = { inner -> Box { if (words.isEmpty()) Text("Write something…", style = hand.copy(color = Pen.copy(alpha = .32f))); inner() } })
    }

    Box(Modifier.fillMaxSize().drawBehind { face.board = bg; drawIntoCanvas { face.back(it.nativeCanvas, p.tw, Face.H, k.times) } }.clickable(remember { MutableInteractionSource() }, null) { focus.clearFocus(); save(); buzz(Buzz.Lift); onUp() }.testTag("back")) {
        Column(Modifier.fillMaxSize().padding(start = (22 * s).dp, end = (22 * s).dp, top = (20 * s).dp, bottom = (10 * s).dp)) {
            Word(if (k.look == Look.STRIP) k.day?.format(DATE) ?: "" else k.title, if (k.title.length > 30) 16f else 20f, Modifier.padding(end = (if (k.times > 1) minOf(k.times, 6) * 28 else 0).let { (it * s).dp }), lines = 2)
            Small(if (k.look == Look.STRIP) "MARATHON · ${k.strip.size} MOVIES" else listOfNotNull(k.year, length(k.minutes).takeIf { k.pass == null }, k.pass?.let { k.facts }, k.kinds.firstOrNull()?.uppercase()).joinToString(" · "), m = Modifier.padding(top = (4 * s).dp))
            Line()
            when (k.look) {
                Look.SEEN, Look.DONE -> {
                    Label("YOUR EVENING", if (k.times > 1) null else "CHANGE") { desk.day(k) }
                    Word(k.day?.format(DATE) ?: "", 18f, Modifier.padding(top = (4 * s).dp))
                    k.run?.let { r ->
                        Row(Modifier.fillMaxWidth().padding(top = (9 * s).dp), verticalAlignment = Alignment.Bottom) {
                            fun half(t: Long) = Face.clock(t).split(' ')
                            half(r.start).let { (a, b) -> Word(a, 24f); Small(b, m = Modifier.padding(start = (5 * s).dp, bottom = (5 * s).dp).weight(1f)) }
                            half(r.end).let { (a, b) -> Word(a, 24f); Small(b, m = Modifier.padding(start = (5 * s).dp, bottom = (5 * s).dp)) }
                        }
                        Box(Modifier.padding(top = (7 * s).dp).fillMaxWidth().height((10 * s).dp)) { Evening(r, Modifier.fillMaxSize(), BInk) }
                        val rest = r.breaks.sumOf { it.to - it.from } / 60_000
                        Small(listOfNotNull(if (r.sittings.size > 1) "OVER ${r.sittings.size} NIGHTS" else null, if (rest > 0) "$rest MIN BREAK" else null).joinToString(" · ").ifEmpty { "IN ONE GO" }, m = Modifier.padding(top = (6 * s).dp))
                    }
                    Line()
                    if (k.times > 1) {
                        Small("EVERY TIME" + if (k.days.size > 3) " · ${k.days.size}" else ""); val l = if (k.days.size > 3) listOf(k.days.first()) + k.days.takeLast(2) else k.days
                        l.forEach { Word(it.format(FULL), 14f, Modifier.padding(top = (4 * s).dp), FontWeight.Medium) }
                        Line()
                    }
                    Thought("WHAT I THOUGHT")
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Small("NO. ${k.number}", m = Modifier.weight(1f)); if (k.play != null) { Link("PLAY AGAIN") { desk.play(k) }; Box(Modifier.padding(start = (18 * s).dp)) }; Link("COLLECTION") { save(); desk.film(k.id) } }
                }
                Look.WAITING, Look.HALF, Look.LEFT -> {
                    if (k.look != Look.WAITING) {
                        Small(if (k.look == Look.LEFT) "YOU GAVE UP ON IT" else "STARTED"); if (k.began != null) Word(k.began.format(DATE), 18f, Modifier.padding(top = (4 * s).dp))
                        Box(Modifier.padding(top = (12 * s).dp).fillMaxWidth().height((8 * s).dp).clip(CircleShape).background(Hair)) { Box(Modifier.fillMaxWidth(k.share.coerceIn(.02f, 1f)).height((8 * s).dp).clip(CircleShape).background(if (k.look == Look.HALF) BRed else BMut)) }
                        Small("${if (k.left < 100) "${k.left} MIN" else length(k.left)} LEFT", m = Modifier.padding(top = (7 * s).dp)); Line()
                    }
                    Thought("NOTE")
                    Row(Modifier.fillMaxWidth().padding(top = (8 * s).dp), horizontalArrangement = Arrangement.spacedBy((8 * s).dp)) {
                        if (k.look == Look.LEFT) Key("TAKE IT BACK", true) { desk.giveUp(k, false) } else { Key("ALREADY SEEN", true) { desk.tear(k); onUp() }; if (k.look == Look.HALF) Key("GIVE UP", false) { desk.giveUp(k, true); onUp() } }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Small(if (k.look == Look.LEFT) "" else "NO. ${k.number}", m = Modifier.weight(1f)); Link("COLLECTION") { save(); desk.film(k.id) } }
                }
                Look.ADVANCE -> {
                    Label("COMES OUT", "CHANGE") { desk.out(k) }
                    Word(k.out?.format(DATE) ?: "", 18f, Modifier.padding(top = (4 * s).dp)); Small(if (k.toGo == 1) "TOMORROW" else "IN ${k.toGo} DAYS", m = Modifier.padding(top = (5 * s).dp)); Line()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy((8 * s).dp)) { Key("REMIND ME", k.remind) { desk.remind(k, true) }; Key("DON’T", !k.remind) { desk.remind(k, false) } }
                    Line(); Thought("NOTE")
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Link("ALREADY SEEN") { desk.tear(k); onUp() }; Box(Modifier.weight(1f)); Link("COLLECTION") { save(); desk.film(k.id) } }
                }
                Look.PASS -> {
                    val q = k.pass!!; @Composable fun Fact(a: String, b: String) { Small(a); Word(b, 18f, Modifier.padding(top = (3 * s).dp, bottom = (16 * s).dp)) }
                    k.began?.let { Fact("STARTED", it.format(DATE)) }; k.day?.let { Fact(if (q.next == null) "FINISHED" else "LAST EPISODE", it.format(DATE)) }
                    Fact("SEEN", "${q.holes.size} of ${q.size}"); if (q.next != null) length(q.left * q.minutes)?.let { Fact("STILL TO GO", it.lowercase()) }
                    Box(Modifier.weight(1f)); var sure by remember { mutableStateOf(false) }; LaunchedEffect(sure) { if (sure) { delay(3000); sure = false } }
                    Row(verticalAlignment = Alignment.CenterVertically) { Link(if (sure) "TAP AGAIN TO THROW IT AWAY" else "THROW AWAY", if (sure) BRed else BInk, "away") { if (sure) { onUp(); desk.takeAway(q.show) } else sure = true }; Box(Modifier.weight(1f)); if (k.id.isNotEmpty() && !sure) Link("COLLECTION") { desk.film(k.id) } }
                }
                Look.STRIP -> {
                    k.strip.forEach { x -> Row(Modifier.fillMaxWidth().padding(bottom = (14 * s).dp)) { Column(Modifier.weight(1f)) { Word(x.title, 17f); x.run?.let { r -> Small("${Face.clock(r.sittings.last().start)} – ${Face.clock(r.end)}", m = Modifier.padding(top = (3 * s).dp)) } }; Small("NO. ${x.number}", m = Modifier.padding(top = (5 * s).dp)) } }
                    Box(Modifier.weight(1f)); k.run?.let { Small("${length(((it.end - it.start) / 60_000).toInt())} FROM FIRST TO LAST", m = Modifier.padding(bottom = (10 * s).dp)) }
                }
            }
        }
    }
}
