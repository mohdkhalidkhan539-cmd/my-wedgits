package com.stickerbook.app.dates

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.stickerbook.app.R
import com.stickerbook.app.todo.Remind
import com.stickerbook.app.ui.Buzz
import com.stickerbook.app.ui.DialMono
import com.stickerbook.app.ui.RemindSlider
import com.stickerbook.app.ui.Tone
import com.stickerbook.app.ui.dialPal
import com.stickerbook.app.ui.rememberBuzz
import com.stickerbook.app.ui.rememberPressScale
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** A highlighted spot on the picture, in parts of its width and height. [pale]: dark words on something light. */
class Glow(val box: android.graphics.RectF, val kind: Kind, val pale: Boolean)

/** Something shared that has a date, waiting for a yes. [picture] is shown as it is: a photo, or the note a message becomes. */
class Shared(val uri: android.net.Uri?, val words: String?, val picture: ImageBitmap, val glows: List<Glow>, val found: Found)

private val Sans = FontFamily(Font(R.font.jakarta_medium, FontWeight.Medium), Font(R.font.jakarta_semibold, FontWeight.SemiBold))
private fun mono(size: Int, c: Color, wide: Float = .1f) = TextStyle(fontFamily = DialMono, fontSize = size.sp, letterSpacing = wide.em, color = c)

internal fun askDay(c: Context, from: LocalDate, done: (LocalDate) -> Unit) = DatePickerDialog(c, { _, y, m, d -> done(LocalDate.of(y, m + 1, d)) }, from.year, from.monthValue - 1, from.dayOfMonth).apply { datePicker.minDate = System.currentTimeMillis() - 1000 }.show()
internal fun askTime(c: Context, from: LocalTime?, done: (LocalTime) -> Unit) = TimePickerDialog(c, { _, h, m -> done(LocalTime.of(h, m)) }, from?.hour ?: 19, from?.minute ?: 0, false).show()

/** What was found on something just shared: the words are marked on it, the date hangs from it, and KEEP makes a sticker and a task of it. */
@Composable
fun FoundSheet(s: Shared, now: LocalDateTime, onKeep: (Plan) -> Unit, onPlain: () -> Unit) {
    val c = LocalContext.current; val p = dialPal; val buzz = rememberBuzz(); val ink = Color(p.ink); val mut = Color(p.mut)
    var title by remember(s) { mutableStateOf(s.found.title) }
    var place by remember(s) { mutableStateOf(s.found.place) }
    var day by remember(s) { mutableStateOf(s.found.day) }
    var time by remember(s) { mutableStateOf(s.found.time) }
    var wish by remember(s) { mutableStateOf(Remind.DAY) }
    var edit by remember(s) { mutableStateOf(false) }
    val remind = Remind.best(day, time, wish, now)
    BackHandler { onPlain() }
    val dot = ink.copy(alpha = if (Tone.light) .15f else .07f)
    Column(
        Modifier.fillMaxSize().background(Color(p.bg)).drawBehind {
            val step = 20.dp.toPx(); var y = step / 2; while (y < size.height) { var x = step / 2; while (x < size.width) { drawCircle(dot, .75.dp.toPx(), Offset(x, y)); x += step }; y += step }
        }.clickable(remember { MutableInteractionSource() }, null) {}.windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime)).padding(horizontal = 24.dp),
    ) {
        Text(if (s.words == null) "FOUND ON YOUR PHOTO" else "FOUND IN YOUR MESSAGE", style = mono(11, mut, .12f), modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 22.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 22.dp), contentAlignment = Alignment.Center) {
            val ar = s.picture.height.toFloat() / s.picture.width; val photo = s.words == null
            val w = min(maxWidth * .86f, maxHeight * .93f / ar); val h = w * ar; val shape = RoundedCornerShape(14.dp)
            Box(Modifier.size(w, h).rotate(if (photo) -1.5f else 0f)) {
                Box(if (photo) Modifier.fillMaxSize().shadow(14.dp, shape).background(Color.White, shape).padding(7.dp).clip(RoundedCornerShape(8.dp)) else Modifier.fillMaxSize()) {
                    Image(s.picture, "What you shared", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    Canvas(Modifier.fillMaxSize()) {
                        for (g in s.glows) {
                            val air = size.width * .012f; val b = g.box; val col = if (g.kind == Kind.WHEN) Color(0xFFFFD95E) else Color(0xFFA9D8C4)
                            drawRoundRect(if (g.pale) col else col.copy(alpha = .42f), Offset(b.left * size.width - air, b.top * size.height - air * .6f), Size(b.width() * size.width + 2 * air, b.height() * size.height + 1.2f * air), CornerRadius(air * 1.2f), blendMode = if (g.pale) BlendMode.Multiply else BlendMode.SrcOver)
                        }
                    }
                }
                val tag = remember(day, time) { DateTag.fresh(c, day, time, 220).asImageBitmap() }
                val tw = w * .66f; val th = tw * tag.height / tag.width
                Image(tag, "Change the date, ${DateWords.label(day)}", Modifier.align(Alignment.BottomEnd).offset(18.dp, th * .34f).size(tw, th).rotate(DateTag.TILT).clickable(remember { MutableInteractionSource() }, null) { buzz(Buzz.Tick); askDay(c, day) { day = it } })
            }
        }
        Column(Modifier.fillMaxWidth().animateContentSize().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!edit) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title.ifEmpty { "What is it?" }, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, color = if (title.isEmpty()) mut else ink))
                    if (place.isNotEmpty()) Text(place, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 15.sp, color = mut), modifier = Modifier.padding(top = 3.dp))
                }
                Text("CHANGE", style = mono(11, ink), modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { buzz(Buzz.Tick); edit = true }.padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 2.dp))
            } else {
                Field("WHAT", title) { title = it }
                Field("WHERE", place) { place = it }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Key(DateWords.label(day), Modifier.weight(1f)) { askDay(c, day) { day = it } }
                    Key(time?.let(DateWords::time) ?: "ADD TIME", Modifier.weight(1f)) { askTime(c, time) { time = it } }
                    if (time != null) Key("NO TIME", Modifier.weight(1f)) { time = null }
                }
            }
            Text("REMIND ME", style = mono(10, mut, .12f), modifier = Modifier.padding(top = 4.dp))
            RemindSlider(day, time, false, remind, now, false) { buzz(Buzz.Tick); wish = it }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Big(if (s.words == null) "JUST PHOTO" else "JUST NOTE", Modifier.weight(1f), Color(p.track), ink) { buzz(Buzz.Tick); onPlain() }
                Big("KEEP", Modifier.weight(1.7f), ink, Color(p.bg)) { buzz(Buzz.Confirm); onKeep(Plan(title, day, time, place, remind)) }
            }
        }
    }
}

@Composable
private fun Field(label: String, v: String, on: (String) -> Unit) {
    val p = dialPal
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(p.track)).padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = mono(10, Color(p.mut)), modifier = Modifier.padding(end = 14.dp))
        BasicTextField(v, { on(it.replace("\n", " ").take(140)) }, Modifier.weight(1f), singleLine = true, cursorBrush = SolidColor(Color(p.ink)), textStyle = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 16.sp, color = Color(p.ink)))
    }
}

@Composable
private fun Key(t: String, m: Modifier, on: () -> Unit) {
    val buzz = rememberBuzz(); val ink = Color(dialPal.ink)
    Box(m.height(42.dp).clip(RoundedCornerShape(21.dp)).border(1.dp, ink.copy(alpha = .4f), RoundedCornerShape(21.dp)).clickable { buzz(Buzz.Tick); on() }, contentAlignment = Alignment.Center) { Text(t, style = mono(11, ink, .06f), maxLines = 1) }
}

@Composable
private fun Big(t: String, m: Modifier, bg: Color, fg: Color, on: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(m.then(rememberPressScale(src, .96f)).height(54.dp).clip(RoundedCornerShape(27.dp)).background(bg).clickable(src, null) { on() }, contentAlignment = Alignment.Center) { Text(t, style = mono(12, fg, .12f)) }
}
