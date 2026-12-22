package com.stickerbook.app.ui

import com.stickerbook.app.todo.at
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp

/** Light or dark. Set from Settings (Auto follows the phone). */
object Tone {
    var light by mutableStateOf(false)
    /** The Dial look: warm grey hardware, flat panels, mono labels. (It is the only look now.) */
    var dial by mutableStateOf(true)
}

/** The Dial style's colours for the current light / dark. */
internal val dialPal: com.stickerbook.app.todo.Pal get() = com.stickerbook.app.todo.Pal.of(!Tone.light).at(com.stickerbook.app.todo.TodoArt.hourNow())

/** Small mono labels in the Dial style. */
internal val DialMono = androidx.compose.ui.text.font.FontFamily(
    androidx.compose.ui.text.font.Font(com.stickerbook.app.R.font.dmmono_medium, androidx.compose.ui.text.font.FontWeight.Medium),
)

/**
 * A colour as the current theme wants it. The app is drawn in dark colours; in light mode every neutral
 * (panels, glass, text, hairlines) turns over to its light twin, and colours (the orange accent, red, the
 * rainbow) stay as they are. Paper, posters and the stickers themselves never pass through here.
 */
val Color.ui: Color
    get() {
        val dial = Tone.dial
        if (!Tone.light && !dial) return this
        val mx = maxOf(red, green, blue); val mn = minOf(red, green, blue)
        if (mx - mn > 0.1f) return this
        val lum = (red + green + blue) / 3f
        if (!Tone.light) return Color(lum, lum * 0.985f, lum * 0.94f, alpha) // dial, dark: the same greys, a touch warmer
        // dark surfaces become clean, near-white ones; light ink becomes near-black; greys in between just turn over
        val l = when {
            lum < 0.35f -> 1f - lum * 0.18f
            lum > 0.62f -> 0.08f + (1f - lum) * 0.9f
            else -> 1f - lum
        }
        // white washes (glass, hairlines, pressed states) turn into a softer dark wash
        val a = if (lum > 0.9f && alpha < 0.5f) alpha * 0.75f else alpha
        return if (dial) Color(l, l * 0.985f, l * 0.945f, a) else Color(l, l * 0.995f, l * 0.975f, a) // a touch warm, like paper
    }

/**
 * Floating panels in light mode: on a pale board they need an edge to stand apart, so they get a soft shadow and a
 * hairline (dark mode needs neither). Put it before the panel's clip.
 */
fun androidx.compose.ui.Modifier.lightEdge(shape: androidx.compose.ui.graphics.Shape, lift: androidx.compose.ui.unit.Dp = 10.dp): androidx.compose.ui.Modifier =
    if (!Tone.light || Tone.dial) this
    else this
        .shadow(lift, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.16f))
        .border(1.dp, Color.Black.copy(alpha = 0.07f), shape)

/**
 * Clear glass, the same recipe as the home screen widget: a see-through fill (thicker at the bottom), a sheen
 * falling from the top left, a thin rim that's bright on the top-left edges, and a soft shadow. [thick] runs from
 * 0 (a button floating on the board) to 1 (a sheet that holds text), and only sets how see-through it is.
 * Includes the clip, so put it where the old clip and background were.
 */
fun androidx.compose.ui.Modifier.glass(
    shape: androidx.compose.ui.graphics.Shape,
    lift: androidx.compose.ui.unit.Dp = 8.dp,
    thick: Float = 0.5f,
): androidx.compose.ui.Modifier {
    if (Tone.dial) {
        val p = dialPal
        return this
            .shadow((lift.value * 0.5f).dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = if (Tone.light) 0.08f else 0.3f), spotColor = Color.Black.copy(alpha = if (Tone.light) 0.14f else 0.4f))
            .clip(shape)
            .background(Color(p.paper))
            .border(0.8.dp, Color(p.rule), shape)
    }
    val light = Tone.light
    val k = thick.coerceIn(0f, 1f)
    val fill = if (light) androidx.compose.ui.graphics.Brush.verticalGradient(listOf(
        Color(0xFFFFFFFF).copy(alpha = 0.62f + 0.30f * k), Color(0xFFF3F1EC).copy(alpha = 0.70f + 0.26f * k),
    )) else androidx.compose.ui.graphics.Brush.verticalGradient(listOf(
        Color(0xFF3A3B42).copy(alpha = 0.50f + 0.40f * k), Color(0xFF24252B).copy(alpha = 0.62f + 0.34f * k),
    ))
    val sheen = androidx.compose.ui.graphics.Brush.linearGradient(
        0f to Color.White.copy(alpha = if (light) 0.55f else 0.11f), 0.5f to Color.White.copy(alpha = 0f), 1f to Color.White.copy(alpha = 0f),
    )
    val rim = if (light) androidx.compose.ui.graphics.Brush.linearGradient(listOf(
        Color.White.copy(alpha = 0.95f), Color.Black.copy(alpha = 0.04f), Color.Black.copy(alpha = 0.08f),
    )) else androidx.compose.ui.graphics.Brush.linearGradient(listOf(
        Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.03f), Color.White.copy(alpha = 0.13f),
    ))
    return this
        .shadow(lift, shape, clip = false,
            ambientColor = Color.Black.copy(alpha = if (light) 0.08f else 0.30f),
            spotColor = Color.Black.copy(alpha = if (light) 0.14f else 0.45f))
        .clip(shape)
        .background(fill)
        .background(sheen)
        .border(0.8.dp, rim, shape)
}

/** A surface inside a glass sheet (a settings group): a faint lift of the glass with its own soft rim. */
fun androidx.compose.ui.Modifier.glassInset(shape: androidx.compose.ui.graphics.Shape): androidx.compose.ui.Modifier {
    if (Tone.dial) return this.clip(shape).background(Color(dialPal.track))
    val light = Tone.light
    val rim = if (light) androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color.White, Color.Black.copy(alpha = 0.06f)))
    else androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.03f), Color.White.copy(alpha = 0.06f)))
    return this
        .clip(shape)
        .background(if (light) Color.White.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.045f))
        .border(0.8.dp, rim, shape)
}

/** The chosen pill in a glass control: brighter glass with a bright rim (not a solid white slab). */
fun androidx.compose.ui.Modifier.glassPick(shape: androidx.compose.ui.graphics.Shape): androidx.compose.ui.Modifier {
    if (Tone.dial) return this
        .shadow(2.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.3f))
        .clip(shape).background(Color(dialPal.knob))
    val light = Tone.light
    return this
        .shadow(if (light) 3.dp else 4.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = if (light) 0.14f else 0.4f))
        .clip(shape)
        .background(if (light) androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White, Color(0xFFFBFAF7)))
            else androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.13f))))
        .border(0.8.dp, androidx.compose.ui.graphics.Brush.linearGradient(
            if (light) listOf(Color.White, Color.Black.copy(alpha = 0.07f)) else listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.08f))), shape)
}
