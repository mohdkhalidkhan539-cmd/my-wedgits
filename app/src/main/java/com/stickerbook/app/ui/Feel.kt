package com.stickerbook.app.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView

/**
 * The app's feel in one place: what each kind of moment feels like under the finger, and how things move.
 * Haptics go through the system, so they follow the phone's own touch-feedback setting.
 */
enum class Buzz {
    /** a light tick: choosing, toggling, crossing a threshold */
    Tick,
    /** a key-like tap: pressing a button */
    Tap,
    /** something worked: merged, added, backed up */
    Confirm,
    /** something didn't */
    Reject,
    /** a sticker lands on the board */
    Thud,
    /** picking something up */
    Lift,
    /** putting it down */
    Drop,
}

fun View.buzz(b: Buzz) {
    val new = Build.VERSION.SDK_INT >= 30
    val c = when (b) {
        Buzz.Tick -> HapticFeedbackConstants.CLOCK_TICK
        Buzz.Tap -> HapticFeedbackConstants.VIRTUAL_KEY
        Buzz.Confirm -> if (new) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
        Buzz.Reject -> if (new) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
        Buzz.Thud -> HapticFeedbackConstants.LONG_PRESS
        Buzz.Lift -> if (new) HapticFeedbackConstants.GESTURE_START else HapticFeedbackConstants.CLOCK_TICK
        Buzz.Drop -> if (new) HapticFeedbackConstants.GESTURE_END else HapticFeedbackConstants.VIRTUAL_KEY
    }
    performHapticFeedback(c)
}

@Composable
fun rememberBuzz(): (Buzz) -> Unit {
    val v = LocalView.current
    return remember(v) { { b: Buzz -> v.buzz(b) } }
}

/** Motion tokens: every spring in the app is one of these, so everything moves alike. */
object Motion {
    /** presses and small toggles: quick, no wobble */
    fun <T> press() = spring<T>(dampingRatio = 0.75f, stiffness = 1100f)
    /** things appearing and settling: a touch of bounce */
    fun <T> settle() = spring<T>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
    /** playful pops: ticks, badges */
    fun <T> pop() = spring<T>(dampingRatio = 0.55f, stiffness = 700f)
}

/** Shrinks a touch while held and springs back; every button in the app does this. Use as Modifier.then(rememberPressScale(source)). */
@Composable
fun rememberPressScale(source: MutableInteractionSource, to: Float = 0.92f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val k by animateFloatAsState(if (pressed) to else 1f, Motion.press(), label = "press")
    return Modifier.graphicsLayer { scaleX = k; scaleY = k }
}
