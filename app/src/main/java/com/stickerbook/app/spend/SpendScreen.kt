package com.stickerbook.app.spend

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stickerbook.app.steps.OptionSlider
import com.stickerbook.app.ui.Buzz
import com.stickerbook.app.ui.rememberBuzz
import com.stickerbook.app.ui.rememberPressScale
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The typing screen is open, for [day] or for today. [leave]: the widget opened it, so it ends on the home screen. [no] tells two openings apart. */
data class Pad(val no: Long, val day: String?, val leave: Boolean)

/** Something that was just taken away, and how to put it back. */
private class Undo(val text: String, val back: (Money) -> Money)

// which sheet is open, as words so that Android can keep it: what it is about, and which one
private const val LINE = "line:"
private const val BILL = "bill:"
private const val NEW_BILL = "newbill:"
private const val OWED = "owed:"
private const val NEW_OWED = "newowed:"

private fun monthName(m: YearMonth, today: LocalDate): String = m.format(DateTimeFormatter.ofPattern(if (m.year == today.year) "MMMM" else "MMM yyyy", Locale.ENGLISH)).uppercase()

/** Pages and months slide past each other in the direction of the change. */
private fun slide(dir: Int) = ContentTransform(
    slideInHorizontally(tween(340, easing = FastOutSlowInEasing)) { it / 5 * dir } + fadeIn(tween(280)),
    slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 5 * dir } + fadeOut(tween(160)),
    sizeTransform = SizeTransform(clip = false),
)

/**
 * The Spend app: a calendar of what each day cost, the bills that come by themselves, and money between you and others.
 * [m] is everything there is; [onChange] makes a change to it, [onLook] finds the logo of a bill that was saved without one.
 */
@Composable
fun SpendScreen(
    m: Money, today: LocalDate, tab: Int, onTab: (Int) -> Unit,
    pad: Pad?, onPad: (LocalDate?) -> Unit, onPadDone: () -> Unit,
    onChange: ((Money) -> Money) -> Unit, onLook: (Bill) -> Unit, pickDate: (LocalDate, (LocalDate) -> Unit) -> Unit,
) {
    val buzz = rememberBuzz()
    var monthAt by rememberSaveable { mutableStateOf<String?>(null) } // null: this month
    var picked by rememberSaveable { mutableStateOf<String?>(null) } // null: today
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    var opened by rememberSaveable { mutableIntStateOf(0) } // counts the sheets, so that each one starts with fields of its own
    var undo by remember { mutableStateOf<Undo?>(null) }
    LaunchedEffect(undo) { if (undo != null) { delay(4500); undo = null } }
    val focus = LocalFocusManager.current
    LaunchedEffect(sheet, pad) { if (sheet == null && pad == null) focus.clearFocus() } // the phone's keyboard goes with them

    val now = YearMonth.from(today)
    val month = monthAt?.let { YearMonth.parse(it) } ?: now
    val day = picked?.let { LocalDate.parse(it) } ?: today.takeIf { month == now }
    val coming = day?.let { it > today } ?: (month > now)

    fun open(it: String) { opened++; sheet = it }
    fun turn(to: YearMonth) { buzz(Buzz.Tick); monthAt = if (to == now) null else "$to"; picked = null }
    fun drop(text: String, take: (Money) -> Money, back: (Money) -> Money) { sheet = null; buzz(Buzz.Lift); undo = Undo(text, back); onChange(take) }

    @Composable
    fun AnimatedVisibilityScope.SheetFor(at: String) {
        val id = at.substringAfter(':')
        val close = { sheet = null }
        when (at.substringBefore(':') + ":") {
            LINE -> m.spends.find { it.id == id }?.let { s ->
                LineSheet(s, today, tag(s, m), onSave = { x -> onChange { Rules.edit(it, x) }; close() },
                    onDelete = { drop("${rupees(s.amount)} DELETED", { Rules.delete(it, s.id) }, { Rules.putBack(it, s) }) }, onClose = close)
            }
            BILL, NEW_BILL -> {
                val b = m.bills.find { it.id == id }
                if (b != null || at.startsWith(NEW_BILL)) BillSheet(b, id, today, onSave = { x -> onChange { Rules.keep(it, x) }; close() }, onLook = onLook,
                    onDelete = { b?.let { x -> drop("${x.name.uppercase()} REMOVED", { Rules.remove(it, x.id) }, { Rules.keep(it, x) }) } }, onClose = close)
            }
            else -> {
                val o = m.owed.find { it.id == id }
                if (o != null || at.startsWith(NEW_OWED)) OwedSheet(o, today, pickDate, onSave = { x -> onChange { Rules.keep(it, x) }; close() },
                    onDelete = { o?.let { x -> drop("${rupees(x.amount)} DELETED", { it.copy(owed = it.owed.filter { y -> y.id != x.id }) }, { Rules.keep(it, x) }) } }, onClose = close)
            }
        }
    }

    @Composable
    fun Main() {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 22.dp).height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Spend", style = sans(17f, Ink, FontWeight.SemiBold), modifier = Modifier.weight(1f))
                if (tab == 0) {
                    Arrow("‹", "Month before", Modifier.width(48.dp).padding(end = 6.dp)) { turn(month.minusMonths(1)) }
                    // the middle keeps its width, so the arrows stay under the finger
                    Text(monthName(month, today), style = mono(10f, Mut), textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
                        modifier = Modifier.widthIn(min = 68.dp).clickable(remember { MutableInteractionSource() }, null) { if (month != now) turn(now) })
                    Arrow("›", "Next month", Modifier.width(44.dp).padding(end = 22.dp)) { turn(month.plusMonths(1)) }
                } else Text(if (tab == 1) monthName(now, today) else "ALL", style = mono(10f, Mut), modifier = Modifier.padding(end = 22.dp))
            }
            OptionSlider(listOf("SPEND", "BILLS", "OWED"), tab, { buzz(Buzz.Tick); onTab(it) }, Modifier.fillMaxWidth().padding(horizontal = 22.dp))
            AnimatedContent(tab, Modifier.weight(1f).fillMaxWidth(), transitionSpec = { slide(if (targetState > initialState) 1 else -1) }, label = "page") { t ->
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 22.dp, top = 16.dp, end = 22.dp, bottom = 120.dp)) {
                    when (t) {
                        0 -> spending(m, today, month, day, onDay = { buzz(Buzz.Tick); picked = "$it" }, onLine = { open(LINE + it.id) }, onBill = { open(BILL + it.id) })
                        1 -> bills(m, today) { open(BILL + it.id) }
                        else -> owed(m, today, onOpen = { open(OWED + it.id) }, onDone = { o ->
                            drop(if (o.toMe) "GOT ${rupees(o.amount)}" else "PAID ${rupees(o.amount)}", { it.copy(owed = it.owed.filter { x -> x.id != o.id }) }, { Rules.keep(it, o) })
                        })
                    }
                }
            }
        }
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 14.dp), contentAlignment = Alignment.BottomCenter) {
            val label = if (tab == 2) "+ ADD" else if (tab == 1 || coming) "+ ADD EMI OR AUTOPAY" else "+ ADD SPEND"
            PillKey(label, Modifier.fillMaxWidth()) {
                buzz(Buzz.Tap)
                when {
                    tab == 2 -> open(NEW_OWED)
                    tab == 1 -> open(NEW_BILL)
                    coming -> open(NEW_BILL + (day?.dayOfMonth ?: ""))
                    else -> { if (day == null) { monthAt = null; picked = null }; onPad(day?.takeIf { it != today }) }
                }
            }
        }
        AnimatedVisibility(
            undo != null, Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp),
            enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it },
        ) {
            val last = remember { undo } ?: return@AnimatedVisibility
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Row(Modifier.shadow(8.dp, CircleShape).clip(CircleShape).background(Ink).padding(start = 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text((undo ?: last).text, style = mono(11f, Bg, 0.08f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
                    Text("UNDO", style = mono(11f, Red, 0.12f), modifier = Modifier.padding(start = 6.dp).clip(CircleShape)
                        .clickable { undo?.let { u -> onChange(u.back); buzz(Buzz.Confirm) }; undo = null }.padding(horizontal = 14.dp, vertical = 14.dp))
                }
            }
        }
        var shown by remember { mutableStateOf(sheet) }
        if (sheet != null) shown = sheet // it stays while it slides away
        AnimatedVisibility(sheet != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(220))) {
            val at = shown ?: return@AnimatedVisibility
            key(opened) { SheetFor(at) }
        }
    }

    Box(Modifier.fillMaxSize().board()) {
        // opened by the widget to type one amount: the calendar waits until it is wanted, so the keys are there at once
        val wanted = remember { booleanArrayOf(false) }
        if (pad?.leave != true) wanted[0] = true
        if (wanted[0]) Main()
        var last by remember { mutableStateOf(pad) }
        if (pad != null) last = pad
        AnimatedVisibility(
            pad != null, enter = fadeIn(tween(180)) + slideInVertically(tween(300, easing = FastOutSlowInEasing)) { it / 8 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { it / 8 },
        ) {
            last?.let { p ->
                key(p.no) {
                    PadScreen(p.day?.let { LocalDate.parse(it) } ?: today, today, onAdd = { s -> onChange { Rules.typed(it, s) }; onPadDone() }, onClose = onPadDone)
                }
            }
        }
    }
}

/** [place]: how wide it is to the finger, and where in there the sign stands. */
@Composable
private fun Arrow(sign: String, spoken: String, place: Modifier, onClick: () -> Unit) {
    Box(Modifier.height(48.dp).clickable(remember { MutableInteractionSource() }, null, onClick = onClick).semantics { contentDescription = spoken }.then(place), contentAlignment = Alignment.CenterEnd) {
        Text(sign, style = mono(16f, Mut, 0f))
    }
}

/** What a line is marked with: its kind, if you chose one, or the sort of bill it came from. */
private fun tag(s: Spend, m: Money): String = when {
    s.bill != null -> if (m.bills.find { it.id == s.bill }?.emi == true) "EMI" else "AUTOPAY"
    s.kind == Kind.OTHER -> ""
    else -> s.kind.uppercase()
}

/** "WED 23" on the left, an amount or a count on the right. */
@Composable
private fun Section(left: String, right: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(top = 16.dp, bottom = 7.dp)) {
        Text(left, style = mono(10f, Mut), modifier = Modifier.weight(1f))
        Text(right, style = mono(10f, Ink))
    }
}

/** Nothing here yet, and what to do about it. */
@Composable
private fun Empty(words: String, hint: String) {
    Column(Modifier.fillMaxWidth().topRule().padding(top = 14.dp)) {
        Text(words, style = sans(17f, Ink, FontWeight.SemiBold))
        Text(hint, style = mono(9f, Mut), modifier = Modifier.padding(top = 5.dp))
    }
}

// ---- SPEND: the month as a calendar, and one of its days ----
private fun LazyListScope.spending(m: Money, today: LocalDate, month: YearMonth, day: LocalDate?, onDay: (LocalDate) -> Unit, onLine: (Spend) -> Unit, onBill: (Bill) -> Unit) {
    val now = YearMonth.from(today)
    item(key = "sum") {
        val spent = remember(m, month) { Rules.monthTotal(m.spends, month) }
        val due = remember(m, month) { Rules.due(m.bills, month) }
        val ahead = month > now // nothing can be spent there yet
        val n by animateIntAsState(if (ahead) due else spent, tween(450, easing = FastOutSlowInEasing), label = "sum")
        Column {
            Text(if (month == now) "THIS MONTH" else "${if (ahead) "DUE" else "SPENT"} IN ${monthName(month, today)}", style = mono(10f, Mut))
            Row(verticalAlignment = Alignment.Bottom) {
                Amount(n, 40f, Modifier.weight(1f))
                if (due > 0 && !ahead) Text("${rupees(due)} STILL DUE", style = mono(10f, Red), modifier = Modifier.padding(bottom = 9.dp))
            }
        }
    }
    item(key = "calendar") {
        AnimatedContent(month, Modifier.padding(top = 8.dp), transitionSpec = { slide(if (targetState > initialState) 1 else -1) }, label = "month") { at ->
            Calendar(remember(m, at) { Rules.month(m, at) }, today, day, onDay)
        }
    }
    if (day == null) {
        item(key = "hint") { Text("TAP A DAY_", style = mono(10f, Mut), modifier = Modifier.animateItem().padding(top = 18.dp)) }
        return
    }
    val lines = Rules.linesOn(m.spends, day)
    val coming = if (day > today) Rules.dueOn(m.bills, day) else emptyList()
    item(key = "day") { Section(dayLabel(day), rupees(lines.sumOf { it.amount } + coming.sumOf { it.amount })) }
    itemsIndexed(lines, key = { _, s -> s.id }) { i, s -> Line(i + 1, s.name, tag(s, m), s.amount, Modifier.animateItem()) { onLine(s) } }
    // the same bill can stand on several dates: each date has rows of its own
    itemsIndexed(coming, key = { _, b -> "$day ${b.id}" }) { i, b -> Line(i + 1, b.name, if (b.emi) "EMI" else "AUTOPAY", b.amount, Modifier.animateItem()) { onBill(b) } }
    if (lines.isEmpty() && coming.isEmpty()) item(key = "empty") {
        if (day > today) Empty("Nothing due", "ADD AN EMI OR AUTOPAY FOR THIS DATE_") else Empty(if (day == today) "Nothing spent yet" else "Nothing spent", "FORGOT ONE? ADD IT BELOW_")
    }
}

/** 01 Notebook STUDY ₹160 */
@Composable
private fun Line(n: Int, name: String, tag: String, amount: Int, modifier: Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Row(modifier.fillMaxWidth().then(rememberPressScale(src, 0.985f)).topRule().clickable(src, null, onClick = onClick).heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("%02d".format(Locale.ENGLISH, n), style = mono(10f, Mut, 0f))
        Row(Modifier.weight(1f).padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name.ifEmpty { "Add a note" }, style = if (name.isEmpty()) sans(14.5f, Mut, FontWeight.Normal) else sans(14.5f, Ink), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (tag.isNotEmpty()) Text(tag, style = mono(9f, Mut), maxLines = 1)
        }
        Text(rupees(amount), style = mono(12.5f, Ink, 0f), maxLines = 1)
    }
}

/** The month, Monday first. Days gone are tiles, today is ink, a bill to come is outlined in red; its sticker sits on the corner. */
@Composable
private fun Calendar(days: List<Day>, today: LocalDate, picked: LocalDate?, onPick: (LocalDate) -> Unit) {
    val lead = days.first().date.dayOfWeek.value - 1
    val gap = 4.dp; val rowGap = 7.dp; val high = 46.dp; val head = 20.dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = (maxWidth - gap * 6) / 7
        Column(verticalArrangement = Arrangement.spacedBy(rowGap)) {
            Row(Modifier.height(head), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                "MTWTFSS".forEach { Text("$it", style = mono(10f, Mut, 0f), textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
            }
            for (row in 0..(lead + days.size - 1) / 7) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (col in 0..6) days.getOrNull(row * 7 + col - lead).let { d -> if (d == null) Spacer(Modifier.weight(1f)) else Date(d, today, d.date == picked) { onPick(d.date) } }
            }
        }
        // above all dates, because they stick out over the next one
        days.forEachIndexed { i, d ->
            val x = (wide + gap) * ((lead + i) % 7) + wide; val y = head + rowGap + (high + rowGap) * ((lead + i) / 7)
            val turn = if (d.date.dayOfMonth % 2 == 1) 9f else -8f
            // the second one takes the other corner; more than two are in the list below
            d.stickers.take(2).forEachIndexed { n, name ->
                val logo = BillPicture.isLogo(name); val side = if (logo) 24.dp else 30.dp
                val left = if (n == 0) x - side + (if (logo) 7.dp else 10.dp) else x - wide - (if (logo) 6.dp else 8.dp)
                BillSticker(name, side, Modifier.offset(left, y - if (logo) 8.dp else 13.dp), if (n == 0) turn else -turn)
            }
        }
    }
}

@Composable
private fun RowScope.Date(d: Day, today: LocalDate, on: Boolean, onClick: () -> Unit) {
    val coming = d.date > today; val isToday = d.date == today; val bill = d.due > 0
    val shape = RoundedCornerShape(12.dp)
    val src = remember { MutableInteractionSource() }
    val line = if (bill) Red else if (on && !isToday) Ink else Color.Transparent
    Column(
        Modifier.testTag("${d.date}").weight(1f).then(rememberPressScale(src, 0.93f)).height(46.dp).clip(shape)
            .background(if (isToday) Ink else if (!coming || on) Paper else Color.Transparent).border(1.5.dp, line, shape).clickable(src, null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text("${d.date.dayOfMonth}", style = sans(12.5f, if (isToday) Bg else if (coming && !bill) Mut else Ink, FontWeight.SemiBold))
        if (!coming || bill) Text(if (bill) "${d.due}" else if (d.spent > 0) "${d.spent}" else "·", style = mono(9f, if (isToday) Bg else if (bill) Red else Mut, 0f), maxLines = 1, softWrap = false)
    }
}

// ---- BILLS ----
private fun LazyListScope.bills(m: Money, today: LocalDate, onOpen: (Bill) -> Unit) {
    item(key = "sum") {
        Column {
            Text("STILL TO PAY THIS MONTH", style = mono(10f, Mut))
            Amount(Rules.due(m.bills, YearMonth.from(today)), 40f)
        }
    }
    for (emi in listOf(true, false)) {
        val all = Rules.listed(m.bills, emi)
        if (all.isEmpty()) continue
        item(key = "head $emi") { Section(if (emi) "EMI" else "AUTOPAY", "${rupees(all.filter { it.active }.sumOf { it.amount })} A MONTH", Modifier.animateItem()) }
        itemsIndexed(all, key = { _, b -> b.id }) { _, b -> BillRow(b, Rules.billNote(b, m.spends, today), Modifier.animateItem()) { onOpen(b) } }
    }
    if (m.bills.none { !it.gone }) item(key = "empty") { Box(Modifier.padding(top = 20.dp)) { Empty("No bills yet", "ADD ONE ONCE AND IT COUNTS ITSELF EVERY MONTH_") } }
}

@Composable
private fun BillRow(b: Bill, note: Note, modifier: Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Row(modifier.fillMaxWidth().then(rememberPressScale(src, 0.985f)).topRule().clickable(src, null, onClick = onClick).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        val picture = b.picture
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { if (picture != null) BillSticker(picture, 36.dp) else DashedBox("+", 32.dp) }
        Column(Modifier.weight(1f).padding(start = 11.dp, end = 10.dp)) {
            Text(b.name, style = sans(14.5f, if (b.done) Mut else Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(note.text, style = mono(9f, if (note.now) Red else Mut), modifier = Modifier.padding(top = 2.dp), maxLines = 1)
            if (b.emi) Months(b.paid.coerceAtMost(b.months), b.months)
        }
        Text(rupees(b.amount), style = mono(13f, if (b.done) Mut else Ink, 0f), maxLines = 1)
    }
}

/** A block for every month of an EMI, the paid ones filled. */
@Composable
private fun Months(paid: Int, all: Int) {
    val ink = Ink; val rest = Rule
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.weight(1f, fill = false).fillMaxWidth().height(5.dp)) {
            val gap = 2.dp.toPx()
            val w = minOf(9.dp.toPx(), (size.width + gap) / all - gap)
            val round = CornerRadius(2.dp.toPx())
            // too many to tell apart: one bar
            if (w < 3.dp.toPx()) { drawRoundRect(rest, cornerRadius = round); drawRoundRect(ink, size = Size(size.width * paid / all, size.height), cornerRadius = round) }
            else for (i in 0 until all) drawRoundRect(if (i < paid) ink else rest, Offset(i * (w + gap), 0f), Size(w, size.height), round)
        }
        if (all > 12) Text("$paid/$all", style = mono(9f, Mut, 0f), modifier = Modifier.padding(start = 8.dp))
    }
}

// ---- OWED ----
private fun LazyListScope.owed(m: Money, today: LocalDate, onOpen: (Owed) -> Unit, onDone: (Owed) -> Unit) {
    item(key = "sums") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (toMe in listOf(true, false)) Column(Modifier.weight(1f).shadow(1.5.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)).background(Paper).padding(14.dp)) {
                Text(if (toMe) "YOU GET" else "YOU GIVE", style = mono(10f, Mut))
                Text(rupees(m.owed.filter { it.toMe == toMe }.sumOf { it.amount }), style = sans(26f, Ink, FontWeight.SemiBold, -0.01f), maxLines = 1, softWrap = false)
            }
        }
    }
    for (toMe in listOf(true, false)) {
        val all = m.owed.filter { it.toMe == toMe }.sortedByDescending { it.day }
        if (all.isEmpty()) continue
        val people = all.map { it.name.lowercase() }.distinct().size
        item(key = "head $toMe") { Section(if (toMe) "OWES YOU" else "YOU OWE", if (people == 1) "1 PERSON" else "$people PEOPLE", Modifier.animateItem()) }
        itemsIndexed(all, key = { _, o -> o.id }) { _, o -> OwedRow(o, Rules.owedNote(o, today), Modifier.animateItem(), { onOpen(o) }) { onDone(o) } }
    }
    if (m.owed.isEmpty()) item(key = "empty") { Box(Modifier.padding(top = 20.dp)) { Empty("All square", "ADD MONEY YOU LENT OR BORROWED_") } }
}

@Composable
private fun OwedRow(o: Owed, note: Note, modifier: Modifier, onOpen: () -> Unit, onDone: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Row(modifier.fillMaxWidth().then(rememberPressScale(src, 0.985f)).topRule().clickable(src, null, onClick = onOpen).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 7.dp)) {
            Text(o.name, style = sans(14.5f, Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(note.text, style = mono(9f, if (note.now) Red else Mut), modifier = Modifier.padding(top = 2.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(rupees(o.amount), style = mono(13f, Ink, 0f), maxLines = 1, modifier = Modifier.padding(start = 8.dp))
        // the key is easier to hit than it looks
        val key = remember { MutableInteractionSource() }
        Box(Modifier.clickable(key, null, onClick = onDone).padding(start = 10.dp).height(48.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.then(rememberPressScale(key, 0.93f)).height(32.dp).shadow(1.5.dp, CircleShape).clip(CircleShape).background(Paper).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                Text(if (o.toMe) "GOT IT" else "PAID", style = mono(9.5f, Ink, 0.09f), maxLines = 1)
            }
        }
    }
}
