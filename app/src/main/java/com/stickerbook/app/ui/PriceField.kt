package com.stickerbook.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stickerbook.app.R
import com.stickerbook.app.links.Shop
import com.stickerbook.app.spend.Commas
import kotlinx.coroutines.delay

private val TagInk = Color(0xFF1D1B16)
private val TagText = TextStyle(fontFamily = FontFamily(Font(R.font.jakarta_semibold)), fontSize = 20.sp, color = TagInk, textAlign = TextAlign.Center)

/** The price on a pack, as the same yellow tag: tap it to type another. [id] is the product's, so a half typed price never lands on the next one. */
@Composable
fun PriceField(id: String, price: String, modifier: Modifier = Modifier, onPrice: (String) -> Unit) {
    var typed by remember(id) { mutableStateOf<String?>(null) } // null: nothing typed that isn't saved
    val save by rememberUpdatedState(onPrice)
    val focus = LocalFocusManager.current
    LaunchedEffect(id, typed) { typed?.let { delay(700); save(it) } }
    DisposableEffect(id) { onDispose { typed?.let(onPrice) } }
    val figures = typed ?: Shop.figures(price)
    BasicTextField(
        figures, { t -> if (t.count { it == '.' } < 2) typed = t.filter { it.isDigit() || it == '.' }.take(10) },
        modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFFFFDB45)).semantics { contentDescription = "Price" }
            .onFocusChanged { if (!it.isFocused) { typed?.let(save); typed = null } }
            .padding(horizontal = 10.dp, vertical = 10.dp),
        singleLine = true, textStyle = TagText.copy(textAlign = TextAlign.Start), cursorBrush = SolidColor(TagInk),
        visualTransformation = if (figures.all { it.isDigit() }) Commas else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.Center) {
                Row {
                    Text(price.takeWhile { !it.isDigit() }.ifEmpty { "₹" }, style = TagText)
                    Box { if (figures.isEmpty()) Text("price", style = TagText.copy(color = TagInk.copy(alpha = 0.5f)), modifier = Modifier.padding(start = 3.dp)); inner() }
                }
            }
        },
    )
}
