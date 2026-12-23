package com.stickerbook.app.work

import android.graphics.Bitmap
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.stickerbook.app.spend.Bg
import com.stickerbook.app.spend.Ink
import com.stickerbook.app.spend.Mut
import com.stickerbook.app.spend.Paper
import com.stickerbook.app.spend.PillKey
import com.stickerbook.app.spend.Red
import com.stickerbook.app.spend.Sheet
import com.stickerbook.app.spend.board
import com.stickerbook.app.spend.mono
import com.stickerbook.app.spend.sans
import com.stickerbook.app.spend.topRule
import com.stickerbook.app.steps.OptionSlider
import com.stickerbook.app.ui.Buzz
import com.stickerbook.app.ui.Tone
import com.stickerbook.app.ui.rememberBuzz
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun say(d: LocalDate, how: String) = d.format(DateTimeFormatter.ofPattern(how, Locale.ENGLISH))
private fun short(goal: Int) = if (goal % 60 == 0) "${goal / 60}H" else if (goal < 60) "${goal}M" else "${goal / 60}H ${goal % 60}M"
private fun WorkRules.span(s: Sitting) = "${oclock(minutes(s.start))} to ${s.end?.let { oclock(minutes(it)) } ?: "now"}"

private fun slide(dir: Int) = ContentTransform(
    slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { it / 5 * dir } + fadeIn(tween(280)),
    slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 5 * dir } + fadeOut(tween(160)),
    sizeTransform = SizeTransform(clip = false),
)

/** The Work app: today's sittings, the week in lights, the month as a calendar. The key at the bottom always starts or stops. */
@Composable
fun WorkScreen(w: Work, now: Long, tab: Int, onTab: (Int) -> Unit, onKey: (Boolean) -> Unit, onChange: ((Work) -> Work) -> Unit, pickTime: (Int, (Int) -> Unit) -> Unit) {
    val r = remember { WorkRules() }
    val buzz = rememberBuzz()
    val today = r.dayOf(now)
    var monthAt by rememberSaveable { mutableStateOf<String?>(null) } // null: this month
    var picked by rememberSaveable { mutableStateOf<String?>(null) } // null: today
    val thisMonth = YearMonth.from(today)
    val month = monthAt?.let { YearMonth.parse(it) } ?: thisMonth
    val day = picked?.let { LocalDate.parse(it) } ?: today.takeIf { month == thisMonth }
    var sheet by remember { mutableStateOf<Sitting?>(null) }
    var fresh by remember { mutableStateOf(false) } // the sheet adds a sitting that was never measured
    var opened by remember { mutableIntStateOf(0) }
    var gone by remember { mutableStateOf<Sitting?>(null) }
    LaunchedEffect(gone) { if (gone != null) { delay(4500); gone = null } }

    fun open(s: Sitting, new: Boolean) { buzz(Buzz.Tick); opened++; fresh = new; sheet = s }
    fun turn(to: YearMonth) { if (to <= thisMonth) { buzz(Buzz.Tick); monthAt = if (to == thisMonth) null else "$to"; picked = null } }

    Box(Modifier.fillMaxSize().board()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp).height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Work", style = sans(17f, Ink, FontWeight.SemiBold), modifier = Modifier.weight(1f))
                when (tab) {
                    0 -> Text(say(today, "EEE d MMM").uppercase(), style = mono(10f, Mut))
                    1 -> r.monday(today).let { a -> val b = a.plusDays(6); Text("${if (a.month == b.month) "${a.dayOfMonth}" else say(a, "d MMM").uppercase()} TO ${say(b, "d MMM").uppercase()}", style = mono(10f, Mut)) }
                    else -> {
                        Turn("‹", "Month before", true) { turn(month.minusMonths(1)) }
                        Text(say(month.atDay(1), if (month.year == today.year) "MMMM" else "MMM yyyy").uppercase(), style = mono(10f, Mut), textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.widthIn(min = 72.dp))
                        Turn("›", "Next month", month < thisMonth) { turn(month.plusMonths(1)) }
                    }
                }
            }
            OptionSlider(listOf("TODAY", "WEEK", "MONTH"), tab, { buzz(Buzz.Tick); onTab(it) }, Modifier.fillMaxWidth().padding(horizontal = 22.dp))
            AnimatedContent(tab, Modifier.weight(1f).fillMaxWidth(), transitionSpec = { slide(if (targetState > initialState) 1 else -1) }, label = "page") { t ->
                LazyColumn(Modifier.fillMaxSize().testTag("page$t"), contentPadding = PaddingValues(start = 22.dp, top = 18.dp, end = 22.dp, bottom = 130.dp)) {
                    when (t) {
                        0 -> {
                            item { TodayGlass(w, now, r) }
                            day(w, today, now, r, null, { open(it, false) }, { open(r.forgotten(w, today, now), true) })
                            item { Goal(w.goal) { by -> buzz(Buzz.Tick); onChange { r.goal(it, by) } } }
                        }
                        1 -> week(w, now, r) { d -> buzz(Buzz.Tick); monthAt = YearMonth.from(d).takeIf { it != thisMonth }?.toString(); picked = "$d"; onTab(2) }
                        else -> month(w, month, day, now, r, onDay = { buzz(Buzz.Tick); picked = "$it" }, onOpen = { open(it, false) }, onForgot = { d -> open(r.forgotten(w, d, now), true) })
                    }
                }
            }
        }
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 14.dp), contentAlignment = Alignment.BottomCenter) {
            val on = w.running != null
            PillKey(if (on) "STOP" else "START", Modifier.fillMaxWidth(), ink = !on) { buzz(if (on) Buzz.Drop else Buzz.Thud); onKey(!on) }
        }
        AnimatedVisibility(gone != null, Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp), enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Row(Modifier.shadow(8.dp, CircleShape).clip(CircleShape).background(Ink).padding(start = 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("SITTING DELETED", style = mono(11f, Bg, 0.08f))
                    Text("UNDO", style = mono(11f, Red, 0.12f), modifier = Modifier.padding(start = 6.dp).clip(CircleShape)
                        .clickable { gone?.let { s -> onChange { r.keep(it, s) }; buzz(Buzz.Confirm) }; gone = null }.padding(14.dp))
                }
            }
        }
        var shown by remember { mutableStateOf(sheet) }
        if (sheet != null) shown = sheet // it stays while it slides away
        AnimatedVisibility(sheet != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(220))) {
            val s = shown ?: return@AnimatedVisibility
            key(opened) {
                Fix(s, fresh, w, now, r, pickTime, onSave = { x -> onChange { r.keep(it, x) }; buzz(Buzz.Confirm); sheet = null },
                    onDelete = { sheet = null; buzz(Buzz.Lift); gone = w.sittings.find { it.id == s.id }; onChange { r.delete(it, s.id) } }, onClose = { sheet = null })
            }
        }
    }
}

@Composable
private fun Turn(sign: String, spoken: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(36.dp, 48.dp).clickable(remember { MutableInteractionSource() }, null, on, onClick = onClick).semantics { contentDescription = spoken }, contentAlignment = Alignment.Center) {
        Text(sign, style = mono(16f, Mut.copy(alpha = if (on) 1f else .3f), 0f))
    }
}

// ---- the glass ----
/** A piece of the meter, drawn once for each [keys] with the widget's own drawing code. [draw] gets a canvas in dp and the width. */
@Composable
private fun Drawn(high: Dp, vararg keys: Any?, draw: (android.graphics.Canvas, Float) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth().height(high)) {
    val d = LocalDensity.current.density; val wide = maxWidth.value; val dark = !Tone.light
    val b = remember(wide, dark, *keys) {
        Bitmap.createBitmap((wide * d).toInt(), (high.value * d).toInt(), Bitmap.Config.ARGB_8888).also { b -> draw(android.graphics.Canvas(b).apply { scale(d, d) }, wide) }
    }
    Canvas(Modifier.fillMaxSize()) { drawImage(b.asImageBitmap()) }
}

private const val EDGE = 4f // the glass has a lip around it

@Composable
private fun TodayGlass(w: Work, now: Long, r: WorkRules) {
    val ctx = LocalContext.current; val v = WorkView.of(w, now, r); val dark = !Tone.light
    val total = if (v.on) v.side else v.main
    val since = v.since?.let { "SINCE $it" } ?: ""
    Box(Modifier.semantics { contentDescription = "${v.words.lowercase()}, ${spoken(total)} today" }) {
        Drawn(204.dp, v.on, total / 60_000, w.goal, since) { cv, wide ->
            val b = RectF(EDGE - 2, EDGE, wide - EDGE + 2, 200f); val mid = b.top + 124f
            Led.glass(cv, b, 18f, dark, v.on) {
                val p = Led.print(ctx, 9.5f)
                cv.drawText(if (v.on) "TIME" else "TODAY", b.left + 16f, b.top + 22f, p)
                cv.drawText(since, b.right - 16f - p.measureText(since), b.top + 22f, p)
                val line = Paint().apply { color = 0x8C000000.toInt() }
                cv.drawRect(b.left, mid, b.right, mid + 1, line); cv.drawRect(b.centerX(), mid, b.centerX() + 1, b.bottom, line)
                val left = r.left(total, w.goal)
                fun pair(name: String, ms: Long, l: Float, rr: Float) { cv.drawText(name, l + 16f, mid + 23f, p); Led.signs(cv, rr - 20f, mid + 10f, 25f, hours(ms).padStart(5), v.on) }
                pair("TODAY", total, b.left, b.centerX()); pair("LEFT", left, b.centerX(), b.right)
                val n = r.lights(total, w.goal, 10); val x = b.left + 16f; val each = (b.width() - 32f + 2.4f) / 10
                for (i in 0..9) Led.light(cv, x + i * each, b.bottom - 22f, each - 2.4f, 7f, if (i >= n) 0 else if (v.on) 2 else 1)
            }
        }
        val t = clock(v.main)
        Drawn(130.dp, t, v.on) { cv, wide -> val h = minOf(67f, (wide - 50f) / Led.width(t, 1f)); Led.signs(cv, wide - 30f, 38f + (67f - h) / 2, h, t, v.on) }
    }
}

@Composable
private fun WeekGlass(v: WorkView, r: WorkRules) {
    val ctx = LocalContext.current; val dark = !Tone.light
    Drawn(160.dp, v.on, v.week.map { it / 60_000 }, v.goal, v.today) { cv, wide ->
        val b = RectF(EDGE - 2, EDGE, wide - EDGE + 2, 156f)
        Led.glass(cv, b, 18f, dark, true) {
            val each = (b.width() - 44f) / 7; val top = b.top + 28f; val n = 14
            val goal = "GOAL ${short(v.goal)}"; val p = Led.print(ctx, 8.5f)
            cv.drawText(goal, b.right - 15f - p.measureText(goal), b.top + 18f, p)
            cv.drawLine(b.left + 12f, top - 4.5f, b.right - 12f, top - 4.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x8CFFB09C.toInt(); strokeWidth = 1f; style = Paint.Style.STROKE; pathEffect = DashPathEffect(floatArrayOf(3f, 4f), 0f) })
            val name = Led.print(ctx, 9.5f, spacing = 0f).apply { textAlign = Paint.Align.CENTER }
            for (d in 0..6) {
                val x = b.left + 22f + d * each; val lit = r.lights(v.week[d], v.goal, n)
                for (j in 0 until n) Led.light(cv, x + 4f, top + (n - 1 - j) * 7f, each - 8f, 4.4f, if (j >= lit) 0 else if (d == v.today) 2 else 1)
                cv.drawText("MTWTFSS".substring(d, d + 1), x + each / 2, b.bottom - 11f, name.apply { color = if (d == v.today) Led.PRINT_NOW else Led.PRINT })
            }
        }
    }
}

// ---- lines ----
@Composable
private fun Head(left: String, right: String) = Row(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 9.dp)) {
    Text(left, style = mono(10f, Mut), modifier = Modifier.weight(1f)); Text(right, style = mono(10f, Ink))
}

/** A numbered line, or one with the red dot while it is going on. */
@Composable
private fun Line(no: Int, words: String, under: String?, right: String, going: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().topRule().clickable(remember { MutableInteractionSource() }, null, onClick = onClick).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(24.dp)) { if (going) Box(Modifier.padding(start = 1.dp).size(7.dp).clip(CircleShape).background(Red)) else Text("%02d".format(no), style = mono(10f, Mut)) }
        Column(Modifier.weight(1f)) {
            Text(words, style = sans(15f, Ink), maxLines = 1)
            if (under != null) Text(under, style = mono(8.5f, Mut), maxLines = 1, modifier = Modifier.padding(top = 2.dp))
        }
        Text(right, style = mono(13f, Ink, 0f))
    }
}

/** One day's sittings, with the breaks between them. */
private fun LazyListScope.day(w: Work, d: LocalDate, now: Long, r: WorkRules, title: String?, onOpen: (Sitting) -> Unit, onForgot: () -> Unit) {
    val all = r.on(w, d, now); val breaks = r.breaks(all, now)
    item { Head(title ?: "${all.size} ${if (all.size == 1) "SITTING" else "SITTINGS"}", spoken(r.day(w, d, now)).uppercase()) }
    all.forEachIndexed { i, s ->
        breaks[i]?.takeIf { title == null && it >= WorkRules.MIN }?.let { b ->
            item(key = "break ${s.id}") {
                Row(Modifier.fillMaxWidth().topRule().height(27.dp).padding(start = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("BREAK", style = mono(8.5f, Mut), modifier = Modifier.weight(1f)); Text(spoken(b), style = mono(11f, Mut, 0f))
                }
            }
        }
        item(key = s.id) { Line(i + 1, r.span(s), null, spoken(r.part(s, d, now)), s.end == null) { onOpen(s) } }
    }
    item(key = "forgot") {
        Box(Modifier.fillMaxWidth().topRule().clickable(remember { MutableInteractionSource() }, null, onClick = onForgot).height(48.dp), contentAlignment = Alignment.CenterStart) { Text("+ Add time I forgot", style = sans(15f, Mut)) }
    }
}

@Composable
private fun Goal(goal: Int, onGoal: (Int) -> Unit) = Column {
    Head("DAY'S GOAL", "")
    Row(Modifier.fillMaxWidth().topRule().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(goalWords(goal), style = sans(17f, Ink), modifier = Modifier.weight(1f))
        PillKey("−", Modifier.width(48.dp).semantics { contentDescription = "Shorter goal" }, ink = false, high = 40.dp) { onGoal(-1) }
        Spacer(Modifier.width(6.dp))
        PillKey("+", Modifier.width(48.dp).semantics { contentDescription = "Longer goal" }, ink = false, high = 40.dp) { onGoal(1) }
    }
}

/** A label, a large total, and a small remark beside it. */
@Composable
private fun Total(label: String, ms: Long, remark: String) = Column {
    Text(label, style = mono(10f, Mut))
    Row(verticalAlignment = Alignment.Bottom) {
        Text(spoken(ms), style = sans(40f, Ink, FontWeight.SemiBold, -0.03f), maxLines = 1, modifier = Modifier.weight(1f))
        Text(remark, style = mono(8.5f, Mut), textAlign = TextAlign.End, modifier = Modifier.padding(bottom = 10.dp))
    }
}

private fun LazyListScope.week(w: Work, now: Long, r: WorkRules, onDay: (LocalDate) -> Unit) {
    val today = r.dayOf(now); val v = WorkView.of(w, now, r); val sum = v.week.sum()
    item {
        val more = sum - r.lastWeekByNow(w, now)
        val known = r.lastWeekByNow(w, now) > 0
        Total("THIS WEEK", sum, if (!known) "" else if (kotlin.math.abs(more) < WorkRules.MIN) "THE SAME AS\nLAST WEEK BY NOW" else "${spoken(kotlin.math.abs(more)).uppercase()} ${if (more > 0) "MORE" else "LESS"} THAN\nLAST WEEK BY NOW")
    }
    item { Spacer(Modifier.height(8.dp)); WeekGlass(v, r) }
    item { Head("DAYS", "WORKED") }
    val days = (0L..6L).map { r.monday(today).plusDays(it) }.filter { it <= today && r.on(w, it, now).isNotEmpty() }
    if (days.isEmpty()) item { Nothing() }
    days.forEachIndexed { i, d ->
        val all = r.on(w, d, now); val going = all.last().end == null
        item(key = "$d") {
            Line(i + 1, say(d, "EEEE"), "${oclock(r.minutes(maxOf(all.first().start, r.begin(d))))} TO ${if (going && d == today) "NOW" else oclock(r.minutes(minOf(all.last().end ?: now, r.begin(d.plusDays(1)))))} · ${all.size} ${if (all.size == 1) "SITTING" else "SITTINGS"}",
                spoken(r.day(w, d, now)), going && d == today) { onDay(d) }
        }
    }
    r.facts(w, now)?.let { f ->
        item { Head("GOOD TO KNOW", "") }
        listOf("A usual day" to spoken(f.usualDay), "Longest sitting" to spoken(f.longest), "You mostly start at" to oclock(f.start)).forEach { (a, b) ->
            item { Row(Modifier.fillMaxWidth().topRule().height(42.dp), verticalAlignment = Alignment.CenterVertically) { Text(a, style = sans(15f, Ink), modifier = Modifier.weight(1f)); Text(b, style = mono(13f, Ink, 0f)) } }
        }
    }
}

@Composable
private fun Nothing() = Column(Modifier.fillMaxWidth().topRule().padding(top = 14.dp)) {
    Text("Nothing yet", style = sans(17f, Ink, FontWeight.SemiBold)); Text("PRESS START WHEN YOU BEGIN_", style = mono(9f, Mut), modifier = Modifier.padding(top = 5.dp))
}

private fun LazyListScope.month(w: Work, m: YearMonth, day: LocalDate?, now: Long, r: WorkRules, onDay: (LocalDate) -> Unit, onOpen: (Sitting) -> Unit, onForgot: (LocalDate) -> Unit) {
    val today = r.dayOf(now); val days = r.month(w, m, now); val hit = r.reached(days, w.goal)
    item { Total(if (m == YearMonth.from(today)) "THIS MONTH" else "WORKED", days.sum(), if (hit == 0) "" else "$hit ${if (hit == 1) "DAY" else "DAYS"} REACHED ${short(w.goal)}") }
    item {
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { "MTWTFSS".forEach { Text("$it", Modifier.weight(1f), style = mono(9.5f, Mut, 0f), textAlign = TextAlign.Center) } }
            val before = m.atDay(1).dayOfWeek.value - 1
            for (row in 0 until (before + days.size + 6) / 7) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (col in 0..6) {
                    val n = row * 7 + col - before + 1
                    if (n !in 1..days.size) { Spacer(Modifier.weight(1f)); continue }
                    val d = m.atDay(n); val ms = days[n - 1]; val on = d == day; val past = d <= today
                    Column(
                        Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(11.dp)).background(if (on) Ink else if (past) Paper else androidx.compose.ui.graphics.Color.Transparent)
                            .then(if (past) Modifier.clickable { onDay(d) } else Modifier).testTag("$d"),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Text("$n", style = sans(14f, if (on) Bg else if (past) Ink else Mut).copy(lineHeight = sans(16f, Ink).fontSize))
                        if (past) {
                            Text(if (ms >= WorkRules.MIN) hours(ms) else "·", style = mono(9f, if (on) Bg else Mut, 0f).copy(lineHeight = sans(12f, Ink).fontSize))
                            Box(Modifier.padding(top = 1.dp).size(18.dp, 2.5.dp).clip(CircleShape).background(if (ms >= w.goal * WorkRules.MIN) (if (on) Bg else Ink) else androidx.compose.ui.graphics.Color.Transparent))
                        }
                    }
                }
            }
            if (hit > 0) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(18.dp, 2.5.dp).clip(CircleShape).background(Ink)); Text("REACHED YOUR GOAL", style = mono(8.5f, Mut), modifier = Modifier.padding(start = 8.dp)) }
        }
    }
    if (day != null) day(w, day, now, r, say(day, "EEE d").uppercase(), onOpen) { onForgot(day) }
}

/** Puts a sitting right: five minutes at a time, or tap the time to choose it. */
@Composable
private fun AnimatedVisibilityScope.Fix(s: Sitting, fresh: Boolean, w: Work, now: Long, r: WorkRules, pickTime: (Int, (Int) -> Unit) -> Unit, onSave: (Sitting) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    val buzz = rememberBuzz()
    var x by remember { mutableStateOf(s) }
    // stopped on the widget while this was open
    val end = x.end ?: w.sittings.find { it.id == s.id }?.end
    val cur = x.copy(end = end)
    val wrong = r.wrong(w, cur, now)
    val five = 5 * WorkRules.MIN
    @Composable
    fun Time(label: String, at: Long?, set: (Long) -> Unit) = Row(Modifier.fillMaxWidth().topRule().padding(vertical = 10.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = mono(10f, Mut), modifier = Modifier.weight(1f))
        if (at == null) Text("STILL GOING", style = mono(13f, Ink, 0.05f)) else {
            Text("${oclock(r.minutes(at))} ${if (r.minutes(at) < 720) "AM" else "PM"}", style = mono(21f, Ink, 0f), maxLines = 1, modifier = Modifier.semantics { contentDescription = "$label time" }
                .clickable(remember { MutableInteractionSource() }, null) { pickTime(r.minutes(at)) { m -> set(r.at(r.dayOf(at), m)) } }.padding(vertical = 6.dp))
            Spacer(Modifier.width(14.dp))
            PillKey("−5", Modifier.width(52.dp), ink = false, high = 38.dp) { buzz(Buzz.Tick); set(at - five) }
            Spacer(Modifier.width(5.dp))
            PillKey("+5", Modifier.width(52.dp), ink = false, high = 38.dp) { buzz(Buzz.Tick); set(at + five) }
        }
    }
    val d = r.dayOf(s.start)
    Sheet(if (d == r.dayOf(now)) "TODAY" else say(d, "EEE d MMM").uppercase(), onClose, keys = {
        if (!fresh) PillKey("DELETE", Modifier.width(118.dp), ink = false, color = Red, high = 48.dp, onClick = onDelete)
        PillKey("SAVE", Modifier.weight(1f), color = if (wrong == null) Bg else Bg.copy(alpha = .45f), high = 48.dp) { if (wrong == null) onSave(cur) else buzz(Buzz.Reject) }
    }) {
        Text(if (fresh) "Add time I forgot" else "Fix this sitting", style = sans(19f, Ink, FontWeight.SemiBold))
        Column {
            Time("STARTED", x.start) { x = x.copy(start = it) }
            Time("STOPPED", end) { x = x.copy(end = it) }
            Row(Modifier.fillMaxWidth().topRule().height(50.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(wrong ?: "WORKED", style = mono(10f, if (wrong == null) Mut else Red), modifier = Modifier.weight(1f))
                Text(spoken(r.length(cur, now)), style = mono(16f, Ink, 0f))
            }
        }
    }
}
