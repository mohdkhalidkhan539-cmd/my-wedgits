package com.stickerbook.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.stickerbook.app.todo.Remind
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.roundToInt

/** The Dial slider: the knob glides to what you pick. What can't be picked is faint. */
@Composable
internal fun <T> PickSlider(options: List<Triple<T, String, Boolean>>, on: T, modifier: Modifier = Modifier, pick: (T) -> Unit) {
    val p = dialPal; val idx = options.indexOfFirst { it.first == on }.coerceAtLeast(0)
    val at by animateFloatAsState(idx.toFloat(), Motion.settle(), label = "pick")
    BoxWithConstraints(modifier.fillMaxWidth().height(42.dp).clip(CircleShape).background(Color(p.track))) {
        val seg = maxWidth / options.size
        Box(Modifier.offset { IntOffset((seg.toPx() * at).roundToInt(), 0) }.width(seg).fillMaxHeight().padding(3.dp).shadow(2.dp, CircleShape).background(Color(p.knob), CircleShape))
        Row(Modifier.fillMaxSize()) {
            options.forEach { (key, label, open) ->
                Box(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).clickable(remember { MutableInteractionSource() }, null, enabled = open) { if (key != on) pick(key) }, contentAlignment = Alignment.Center) {
                    Text(label, maxLines = 1, style = TextStyle(fontFamily = DialMono, fontSize = 10.sp, letterSpacing = .06.em, color = Color(if (key == on) p.ink else p.mut).copy(alpha = if (open) 1f else .4f)))
                }
            }
        }
    }
}

/** When to be reminded of something on [day] ([routine]: every day). */
@Composable
internal fun RemindSlider(day: LocalDate, time: LocalTime?, routine: Boolean, on: String, now: LocalDateTime, all: Boolean, pick: (String) -> Unit) {
    val can = { how: String -> routine || Remind.open(day, time, how, now) }
    PickSlider(buildList {
        add(Triple(Remind.NO, "NO", true))
        if (time == null) add(Triple(Remind.AT, "THAT MORNING", can(Remind.AT)))
        else { if (all || !can(Remind.TWO)) add(Triple(Remind.AT, "ON TIME", can(Remind.AT))); if (all || can(Remind.TWO)) add(Triple(Remind.TWO, "2 HOURS", can(Remind.TWO))) }
        if (!routine) add(Triple(Remind.DAY, "DAY BEFORE", can(Remind.DAY)))
    }, on, pick = pick)
}
