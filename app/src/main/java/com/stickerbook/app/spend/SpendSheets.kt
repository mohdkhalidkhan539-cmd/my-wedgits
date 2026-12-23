package com.stickerbook.app.spend

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.stickerbook.app.steps.OptionSlider
import com.stickerbook.app.ui.Buzz
import com.stickerbook.app.ui.rememberBuzz
import com.stickerbook.app.ui.rememberPressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val kinds = listOf(Kind.FOOD, Kind.TRAVEL, Kind.STUDY, Kind.OTHER)

@Composable
private fun KindSlider(kind: String, onKind: (String) -> Unit) {
    val buzz = rememberBuzz()
    OptionSlider(kinds.map { it.uppercase() }, kinds.indexOf(kind).coerceAtLeast(0), { buzz(Buzz.Tick); onKind(kinds[it]) }, Modifier.fillMaxWidth())
}

// ---- the typing screen ----
/** Any amount, on large keys: for [day]. What it was for can wait. */
@Composable
internal fun PadScreen(day: LocalDate, today: LocalDate, onAdd: (Spend) -> Unit, onClose: () -> Unit) {
    val id = rememberSaveable { newId() } // the same for every press on ADD, so pressing twice adds once
    var figures by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(Kind.OTHER) }
    var name by rememberSaveable { mutableStateOf("") }
    val buzz = rememberBuzz()
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    BackHandler(onBack = onClose)
    // the large keys come first: the phone's keyboard waits until the note is tapped
    val here = remember { FocusRequester() }
    LaunchedEffect(Unit) { here.requestFocus() }
    fun add() {
        val n = figures.toIntOrNull() ?: 0
        if (n == 0) { buzz(Buzz.Reject); return }
        buzz(Buzz.Confirm)
        onAdd(Spend(id, "$day", System.currentTimeMillis(), n, name.trim(), kind))
    }
    Column(Modifier.testTag("pad").focusRequester(here).focusable().fillMaxSize().board().statusBarsPadding().navigationBarsPadding().imePadding().padding(start = 22.dp, top = 18.dp, end = 22.dp, bottom = 18.dp)) {
        Text(if (day == today) "ADD SPEND" else "ADD SPEND · ${dayLabel(day)}", style = mono(10f, Mut))
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Amount(figures.toIntOrNull() ?: 0, 64f) }
        KindSlider(kind) { kind = it }
        Spacer(Modifier.height(12.dp))
        WordsField(name, { name = it }, "Note", "What for? (you can skip this)", last = true)
        Spacer(Modifier.height(16.dp))
        // the phone's keyboard takes the place of the keys
        if (typing) PillKey("ADD", Modifier.fillMaxWidth()) { add() }
        else Keypad(onKey = { figures = amountDigits(figures + it) }, onBack = { figures = figures.dropLast(1) }, onClear = { figures = "" }, onAdd = ::add)
    }
}

@Composable
private fun Keypad(onKey: (String) -> Unit, onBack: () -> Unit, onClear: () -> Unit, onAdd: () -> Unit) {
    val buzz = rememberBuzz()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("123", "456", "789").forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { n -> PadKey(onClick = { buzz(Buzz.Tap); onKey("$n") }) { Text("$n", style = mono(20f, Ink, 0f)) } } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val ink = Ink
            PadKey(spoken = "Delete last", onHold = { buzz(Buzz.Thud); onClear() }, onClick = { buzz(Buzz.Tap); onBack() }) {
                Canvas(Modifier.size(22.dp)) {
                    scale(size.width / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) { drawPath(eraser, ink, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                }
            }
            PadKey(onClick = { buzz(Buzz.Tap); onKey("0") }) { Text("0", style = mono(20f, Ink, 0f)) }
            PadKey(ink = true, onClick = onAdd) { Text("ADD", style = mono(14f, Bg, 0.03f)) }
        }
    }
}

/** the arrow-shaped key with a cross, on a 24 x 24 grid */
private val eraser by lazy { PathParser().parsePathString("M21 4H8l-7 8 7 8h13a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2z M18 9l-6 6 M12 9l6 6").toPath() }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.PadKey(ink: Boolean = false, spoken: String? = null, onHold: (() -> Unit)? = null, onClick: () -> Unit, face: @Composable () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier.weight(1f).then(rememberPressScale(src, 0.95f)).height(68.dp).shadow(1.5.dp, shape).clip(shape).background(if (ink) Ink else Paper)
            .combinedClickable(src, null, onLongClick = onHold, onClick = onClick).then(spoken?.let { s -> Modifier.semantics { contentDescription = s } } ?: Modifier),
        contentAlignment = Alignment.Center,
    ) { face() }
}

// ---- one line of spending ----
/** Tap a line: name it, say what kind it was, correct it or delete it. One that came from a bill has no kind to choose. */
@Composable
internal fun AnimatedVisibilityScope.LineSheet(s: Spend, today: LocalDate, tag: String, onSave: (Spend) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    var figures by rememberSaveable(s.id, s.amount) { mutableStateOf("${s.amount}") }
    var name by rememberSaveable(s.id) { mutableStateOf(s.name) }
    var kind by rememberSaveable(s.id) { mutableStateOf(s.kind) }
    val note = remember { FocusRequester() }; val amount = remember { FocusRequester() }
    val buzz = rememberBuzz()
    // a line from the widget is opened to be named
    LaunchedEffect(s.id) { if (s.name.isEmpty()) runCatching { note.requestFocus() } }
    fun save() {
        val n = figures.toIntOrNull() ?: 0
        if (n == 0) { buzz(Buzz.Reject); amount.requestFocus(); return }
        buzz(Buzz.Confirm)
        onSave(s.copy(amount = n, name = name.trim(), kind = kind))
    }
    Sheet(Rules.moment(s, today) + if (s.bill != null) " · $tag" else "", onClose, keys = {
        PillKey("DELETE", Modifier.width(118.dp), ink = false, color = Red, high = 48.dp, onClick = onDelete)
        PillKey("SAVE", Modifier.weight(1f), high = 48.dp) { save() }
    }) {
        AmountField(figures, { figures = it }, 48f, amount)
        WordsField(name, { name = it }, "Note", "What for?", focus = note, last = true)
        if (s.bill == null) KindSlider(kind) { kind = it }
    }
}

// ---- an EMI or an autopay ----
private const val LOGO = "logo"
private const val OWN = "own"
private const val NONE = "none"

/**
 * A new EMI or autopay (on [day], if a date was tapped) or [b] to change: what goes, when, and the sticker its dates wear.
 * [onLook]: it was saved while its logo was still being looked for.
 */
@Composable
internal fun AnimatedVisibilityScope.BillSheet(b: Bill?, day: String, today: LocalDate, onSave: (Bill) -> Unit, onLook: (Bill) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val id = rememberSaveable { b?.id ?: newId() }
    var emi by rememberSaveable { mutableStateOf(b?.emi ?: false) }
    var name by rememberSaveable { mutableStateOf(b?.name ?: "") }
    var figures by rememberSaveable { mutableStateOf(b?.amount?.toString() ?: "") }
    var on by rememberSaveable { mutableStateOf(b?.day?.toString() ?: day) }
    var months by rememberSaveable { mutableStateOf(b?.months?.takeIf { it > 0 }?.toString() ?: "") }
    var paid by rememberSaveable(b?.paid) { mutableStateOf(b?.takeIf { it.emi }?.paid?.toString() ?: "") }

    // its sticker: the logo it already has or one found for the name, and a photo of your own
    var kept by rememberSaveable { mutableStateOf(b?.picture?.takeIf { BillPicture.isLogo(it) }) }
    var keptFor by rememberSaveable { mutableStateOf(name) }
    var found by remember { mutableStateOf<Bitmap?>(null) }
    var looking by remember { mutableStateOf(false) }
    var own by rememberSaveable { mutableStateOf(b?.picture?.takeIf { !BillPicture.isLogo(it) }) }
    var choice by rememberSaveable { mutableStateOf(b?.picture?.let { if (BillPicture.isLogo(it)) LOGO else OWN }) }
    var cutting by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val logo = kept != null || found != null
    // a found logo goes on by itself, but an EMI is seldom called after an app
    val wears = choice?.takeIf { it != LOGO || logo } ?: if (own != null) OWN else if (logo && !emi) LOGO else NONE
    LaunchedEffect(name) {
        if (name.trim() == keptFor.trim() && kept != null) return@LaunchedEffect
        kept = null; found = null; keptFor = name
        looking = name.trim().length > 1
        if (!looking) return@LaunchedEffect
        delay(600) // still typing
        found = BillPicture.logo(ctx, name)
        looking = false
    }
    val scope = rememberCoroutineScope()
    val photo = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            cutting = true; failed = false
            val cut = BillPicture.own(ctx, uri)
            if (cut == null) failed = true else { own = withContext(Dispatchers.IO) { BillPicture.save(ctx, cut, logo = false) }; choice = OWN }
            cutting = false
        }
    }

    val buzz = rememberBuzz()
    val focus = LocalFocusManager.current
    val fields = remember { List(5) { FocusRequester() } }
    LaunchedEffect(Unit) { if (b == null && name.isEmpty()) runCatching { fields[0].requestFocus() } }
    fun save() {
        val at = on.toIntOrNull() ?: 0; val all = months.toIntOrNull() ?: 0; val done = paid.toIntOrNull() ?: 0
        val missing = when { name.isBlank() -> 0; figures.isEmpty() -> 1; at !in 1..31 -> 2; emi && all == 0 -> 3; emi && done > all -> 4; else -> null }
        if (missing != null || cutting) { buzz(Buzz.Reject); missing?.let { fields[it].requestFocus() }; return }
        val picture = when (wears) { OWN -> own; LOGO -> kept ?: found?.let { BillPicture.save(ctx, it, logo = true) }; else -> null }
        buzz(if (picture != null && picture != b?.picture) Buzz.Thud else Buzz.Confirm)
        val bill = (b ?: Bill(id, "", 0, false, 1, from = "$today")).copy(
            name = name.trim(), amount = figures.toInt(), emi = emi, day = at, months = if (emi) all else 0, paid = if (emi) done else 0, picture = picture,
        )
        onSave(bill)
        if (looking && !emi && choice == null && picture == null) onLook(bill)
    }
    val label = listOfNotNull(
        (if (b == null) "NEW " else "") + if (emi) "EMI" else "AUTOPAY", on.toIntOrNull()?.takeIf { it in 1..31 }?.let { "EVERY ${ordinal(it)}" }, months.toIntOrNull()?.takeIf { emi }?.let { "$it MONTHS" },
    ).joinToString(" · ")
    Sheet(label, onClose, keys = {
        if (b != null) PillKey("DELETE", Modifier.width(118.dp), ink = false, color = Red, high = 48.dp, onClick = onDelete)
        PillKey("SAVE", Modifier.weight(1f), high = 48.dp) { save() }
    }) {
        OptionSlider(listOf("AUTOPAY", "EMI"), if (emi) 1 else 0, { buzz(Buzz.Tick); emi = it == 1 }, Modifier.fillMaxWidth())
        WordsField(name, { name = it }, "Name", if (emi) "What is it for?" else "Netflix, rent, recharge…", focus = fields[0])
        AmountField(figures, { figures = it }, 42f, fields[1])
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            NumberBox(if (emi) "DATE" else "DATE EVERY MONTH", "Day of the month", on, { on = it }, 2, fields[2], last = !emi)
            if (emi) {
                NumberBox("MONTHS", "Months in all", months, { months = it }, 3, fields[3], last = false)
                NumberBox("PAID", "Already paid", paid, { paid = it }, 3, fields[4], last = true)
            }
        }
        Text("ITS PICTURE ON THE CALENDAR", style = mono(10f, Mut))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            fun pick(it: String) { buzz(Buzz.Tick); choice = if (wears == it) NONE else it }
            if (logo) Tile("FOUND FOR YOU", wears == LOGO, { pick(LOGO) }) { kept?.let { BillSticker(it, 44.dp) } ?: found?.let { NewSticker(it, 44.dp) } }
            else if (own == null) Tile(if (looking) "LOOKING…" else if (name.trim().length > 1) "NO LOGO FOUND" else "ITS LOGO", false, null) { DashedBox(null) }
            own?.let { Tile("MY OWN STICKER", wears == OWN, { pick(OWN) }) { BillSticker(it, 48.dp) } }
            Tile(if (cutting) "CUTTING…" else if (failed) "TRY ANOTHER" else if (own != null) "CHANGE" else "MY OWN STICKER", false, {
                focus.clearFocus()
                if (!cutting) photo.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            }) { DashedBox("+") }
        }
    }
}

/** A picture to choose, with a word under it. Without [onClick] there is nothing to choose yet. */
@Composable
private fun RowScope.Tile(label: String, on: Boolean, onClick: (() -> Unit)?, picture: @Composable () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.weight(1f).then(rememberPressScale(src, 0.97f)).clip(shape).background(Paper).border(1.5.dp, if (on) Ink else Color.Transparent, shape)
            .clickable(src, null, enabled = onClick != null) { onClick?.invoke() }.padding(horizontal = 4.dp, vertical = 13.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { picture() }
        Text(label, style = mono(9f, Mut, 0.08f), maxLines = 1)
    }
}

/** An empty place for a sticker. */
@Composable
internal fun DashedBox(sign: String?, side: Dp = 44.dp) {
    val c = Mut
    Box(Modifier.size(side), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(side)) {
            val w = 1.5.dp.toPx()
            drawRoundRect(c, androidx.compose.ui.geometry.Offset(w / 2, w / 2), androidx.compose.ui.geometry.Size(size.width - w, size.height - w), CornerRadius(size.width * 0.32f),
                style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
        }
        if (sign != null) Text(sign, style = mono(side.value * 0.45f, c, 0f))
    }
}

// ---- money between you and someone ----
@Composable
internal fun AnimatedVisibilityScope.OwedSheet(o: Owed?, today: LocalDate, pickDate: (LocalDate, (LocalDate) -> Unit) -> Unit, onSave: (Owed) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    val id = rememberSaveable { o?.id ?: newId() }
    var toMe by rememberSaveable { mutableStateOf(o?.toMe ?: true) }
    var name by rememberSaveable { mutableStateOf(o?.name ?: "") }
    var figures by rememberSaveable(o?.amount) { mutableStateOf(o?.amount?.toString() ?: "") }
    var what by rememberSaveable { mutableStateOf(o?.what ?: "") }
    var since by rememberSaveable { mutableStateOf(o?.day ?: "$today") }
    val who = remember { FocusRequester() }; val amount = remember { FocusRequester() }
    val buzz = rememberBuzz()
    LaunchedEffect(Unit) { if (o == null && name.isEmpty()) runCatching { who.requestFocus() } }
    fun save() {
        val missing = if (name.isBlank()) who else if (figures.isEmpty()) amount else null
        if (missing != null) { buzz(Buzz.Reject); missing.requestFocus(); return }
        buzz(Buzz.Confirm)
        onSave(Owed(id, name.trim(), what.trim(), figures.toInt(), toMe, since))
    }
    val focus = LocalFocusManager.current
    Sheet(if (o == null) "NEW" else "CHANGE", onClose, keys = {
        if (o != null) PillKey("DELETE", Modifier.width(118.dp), ink = false, color = Red, high = 48.dp, onClick = onDelete)
        PillKey("SAVE", Modifier.weight(1f), high = 48.dp) { save() }
    }) {
        OptionSlider(listOf("THEY OWE ME", "I OWE THEM"), if (toMe) 0 else 1, { buzz(Buzz.Tick); toMe = it == 0 }, Modifier.fillMaxWidth())
        WordsField(name, { name = it }, "Name", "Who?", focus = who)
        AmountField(figures, { figures = it }, 42f, amount)
        WordsField(what, { what = it }, "Note", "What for? (you can skip this)", last = true)
        val day = LocalDate.parse(since)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Paper).clickable { focus.clearFocus(); pickDate(day) { since = "$it" } }.padding(horizontal = 14.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("SINCE", style = mono(9f, Mut), modifier = Modifier.weight(1f))
            Text(if (day == today) "Today" else day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "d MMM" else "d MMM yyyy", Locale.ENGLISH)), style = sans(15f, Ink, FontWeight.SemiBold))
        }
    }
}

/** WED 23 */
internal fun dayLabel(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEE d", Locale.ENGLISH)).uppercase()
