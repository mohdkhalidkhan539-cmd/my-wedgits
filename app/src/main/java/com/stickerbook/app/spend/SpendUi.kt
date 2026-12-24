package com.stickerbook.app.spend

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.stickerbook.app.R
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.at
import com.stickerbook.app.ui.Tone
import com.stickerbook.app.ui.rememberPressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The Dial look of the Spend app: the widget's colours and faces, and the few parts its screens are made of.
private val P: Pal get() = Pal.of(!Tone.light).at(TodoArt.hourNow())
internal val Bg: Color get() = Color(P.bg)
/** keys, tiles and dates, like the widget's keys */
internal val Paper: Color get() = Color(SpendArt.paper(P))
internal val Ink: Color get() = Color(P.ink)
internal val Mut: Color get() = Color(P.mut)
internal val Rule: Color get() = Color(P.rule)
internal val Red: Color get() = Color(P.red)

private val Sans = FontFamily(
    Font(R.font.jakarta_regular, FontWeight.Normal), Font(R.font.jakarta_medium, FontWeight.Medium), Font(R.font.jakarta_semibold, FontWeight.SemiBold),
)
private var monoWithRupee: FontFamily? = null

internal fun sans(size: Float, color: Color, weight: FontWeight = FontWeight.Medium, spacing: Float = 0f) =
    TextStyle(fontFamily = Sans, fontWeight = weight, fontSize = size.sp, color = color, letterSpacing = spacing.em)

@Composable
internal fun mono(size: Float, color: Color, spacing: Float = 0.11f): TextStyle {
    val ctx = LocalContext.current
    val face = monoWithRupee ?: FontFamily(SpendFonts.mono(ctx)).also { monoWithRupee = it }
    return TextStyle(fontFamily = face, fontSize = size.sp, color = color, letterSpacing = spacing.em)
}

/** The warm grey board with its dot grid. */
@Composable
internal fun Modifier.board(): Modifier {
    val bg = Bg; val dot = Ink.copy(alpha = if (Tone.light) 0.15f else 0.07f)
    return drawWithCache {
        val step = 20.dp.toPx()
        val pts = ArrayList<Offset>()
        var y = step / 2
        while (y < size.height) { var x = step / 2; while (x < size.width) { pts.add(Offset(x, y)); x += step }; y += step }
        onDrawBehind { drawRect(bg); drawPoints(pts, PointMode.Points, dot, strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round) }
    }
}

/** A hairline along the top. */
@Composable
internal fun Modifier.topRule(): Modifier { val c = Rule; return drawBehind { drawLine(c, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) } }

/** A large amount with its smaller, quieter ₹. */
internal fun amountText(figures: String, size: Float): AnnotatedString = buildAnnotatedString {
    withStyle(SpanStyle(color = Mut, fontSize = (size * 0.62f).sp, letterSpacing = 0.04.em)) { append("₹") }
    append(figures)
}

@Composable
internal fun Amount(n: Int, size: Float, modifier: Modifier = Modifier) =
    Text(amountText(rupees(n).drop(1), size), modifier, style = sans(size, Ink, FontWeight.SemiBold, -0.02f), maxLines = 1, softWrap = false)

/** A pill key: the ink one does the main thing. */
@Composable
internal fun PillKey(label: String, modifier: Modifier = Modifier, ink: Boolean = true, color: Color = if (ink) Bg else Ink, high: Dp = 52.dp, back: Color = Paper, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(
        modifier.then(rememberPressScale(src, 0.96f)).height(high).shadow(2.dp, CircleShape).clip(CircleShape).background(if (ink) Ink else back).clickable(src, null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = mono(13f, color, 0.03f), maxLines = 1) }
}

/** What a sticker looks like at [side], from the bill's file. It is read once and then kept ready. */
@Composable
internal fun BillSticker(name: String, side: Dp, modifier: Modifier = Modifier, turn: Float = 0f) {
    val ctx = LocalContext.current
    val px = with(LocalDensity.current) { side.roundToPx() }
    val pic by produceState(BillPicture.ready(name, px), name, px) { value = BillPicture.ready(name, px) ?: withContext(Dispatchers.IO) { BillPicture.pic(ctx, name, px) } }
    Sticker(pic, side, modifier, turn)
}

/** A picture that isn't kept yet, as the sticker it would be. */
@Composable
internal fun NewSticker(b: Bitmap, side: Dp) {
    val px = with(LocalDensity.current) { side.roundToPx() }
    Sticker(remember(b, px) { BillPicture.pic(b, px) }, side)
}

@Composable
private fun Sticker(pic: BillPicture.Pic?, side: Dp, modifier: Modifier = Modifier, turn: Float = 0f) = Canvas(modifier.size(side)) {
    pic?.let { rotate(turn) { drawImage(it.image.asImageBitmap(), Offset((size.width - it.image.width) / 2f, (size.height - it.image.height) / 2f)) } }
}

// ---- typing ----
/** One underlined line of words. */
@Composable
internal fun WordsField(value: String, onValue: (String) -> Unit, label: String, hint: String, modifier: Modifier = Modifier, focus: FocusRequester? = null, last: Boolean = false) {
    val rule = Rule
    BasicTextField(
        value, onValue,
        modifier.fillMaxWidth().semantics { contentDescription = label }.then(focus?.let { Modifier.focusRequester(it) } ?: Modifier),
        textStyle = sans(16f, Ink), cursorBrush = SolidColor(Red), singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (last) ImeAction.Done else ImeAction.Next),
        decorationBox = { inner ->
            Box(Modifier.drawBehind { drawLine(rule, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.padding(start = 2.dp, top = 6.dp, end = 2.dp, bottom = 10.dp)) {
                if (value.isEmpty()) Text(hint, style = sans(16f, Mut, FontWeight.Normal), maxLines = 1, modifier = Modifier.padding(start = 3.dp)) // beside the cursor, not under it
                inner()
            }
        },
    )
}

/** A large amount that can be typed over. */
@Composable
internal fun AmountField(figures: String, onFigures: (String) -> Unit, size: Float, focus: FocusRequester? = null) {
    BasicTextField(
        figures, { onFigures(amountDigits(it)) },
        Modifier.fillMaxWidth().semantics { contentDescription = "Amount" }.then(focus?.let { Modifier.focusRequester(it) } ?: Modifier),
        textStyle = sans(size, Ink, FontWeight.SemiBold, -0.02f), cursorBrush = SolidColor(Red), singleLine = true, visualTransformation = Commas,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        decorationBox = { inner ->
            Row {
                Text("₹", Modifier.alignByBaseline().padding(end = 2.dp), style = sans(size * 0.62f, Mut, FontWeight.SemiBold))
                Box(Modifier.alignByBaseline()) {
                    if (figures.isEmpty()) Text("0", style = sans(size, Rule, FontWeight.SemiBold, -0.02f))
                    inner()
                }
            }
        },
    )
}

/** A small box for a date or a number of months. */
@Composable
internal fun RowScope.NumberBox(label: String, spoken: String, value: String, onValue: (String) -> Unit, digits: Int, focus: FocusRequester, last: Boolean) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Paper).clickable(remember { MutableInteractionSource() }, null) { focus.requestFocus() }.padding(start = 12.dp, top = 10.dp, end = 12.dp),
    ) {
        Text(label, style = mono(9f, Mut), maxLines = 1)
        BasicTextField(
            value, { t -> onValue(t.filter { it.isDigit() }.take(digits)) },
            Modifier.fillMaxWidth().semantics { contentDescription = spoken }.focusRequester(focus),
            textStyle = sans(18f, Ink, FontWeight.SemiBold), cursorBrush = SolidColor(Red), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = if (last) ImeAction.Done else ImeAction.Next),
            decorationBox = { inner -> Box(Modifier.padding(top = 2.dp, bottom = 10.dp)) { if (value.isEmpty()) Text("–", style = sans(18f, Mut, FontWeight.Normal)); inner() } },
        )
    }
}

/** Shows an amount as 1,23,456 while it is being typed; what is typed stays only figures. */
internal object Commas : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val n = text.length
        // where each figure lands, and the end: a comma stands before the last three and before every two ahead of those
        val at = IntArray(n + 1)
        val out = StringBuilder()
        for (i in 0 until n) {
            if (i > 0 && (n - i) % 2 == 1 && n - i >= 3) out.append(',')
            at[i] = out.length
            out.append(text[i])
        }
        at[n] = out.length
        return TransformedText(AnnotatedString(out.toString()), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = at[offset.coerceIn(0, n)]
            override fun transformedToOriginal(offset: Int) = at.indexOfFirst { it >= offset }.let { if (it < 0) n else it }
        })
    }
}

/** A sheet from the bottom of the screen: a small label, what it is about, and its keys. It rides on the keyboard. */
@Composable
internal fun AnimatedVisibilityScope.Sheet(label: String, onClose: () -> Unit, keys: @Composable RowScope.() -> Unit, body: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).clickable(remember { MutableInteractionSource() }, null, onClick = onClose))
        Column(
            Modifier.align(Alignment.BottomCenter).statusBarsPadding().padding(top = 16.dp).fillMaxWidth()
                .animateEnterExit(
                    enter = slideInVertically(tween(360, easing = FastOutSlowInEasing)) { it },
                    exit = slideOutVertically(tween(240, easing = FastOutSlowInEasing)) { it },
                )
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).board()
                .pointerInput(Unit) { detectTapGestures { } } // a tap beside a field stays in the sheet
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                .padding(start = 18.dp, top = 20.dp, end = 18.dp, bottom = 18.dp),
        ) {
            Text(label, style = mono(10f, Mut), maxLines = 1)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = body)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), content = keys)
        }
    }
}
