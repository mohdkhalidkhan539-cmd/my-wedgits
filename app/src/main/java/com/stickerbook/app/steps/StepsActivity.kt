package com.stickerbook.app.steps

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.stickerbook.app.todo.TodoStore
import com.stickerbook.app.ui.Tone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything the Steps screen shows, read from [StepStore]. */
class StepsUi(
    val steps: Int, val goal: Int, val unit: String, val nudge: Boolean, val status: StepStatus,
    val days: List<Pair<String, Int>>, val streak: Int, val distance: Double,
)

/**
 * The Steps app. It has no icon of its own: it opens only from the Steps widget, in its own task so it stays
 * apart from the moodboard.
 */
class StepsActivity : ComponentActivity() {
    private var ui by mutableStateOf<StepsUi?>(null)
    private var theme by mutableStateOf("auto")
    private var asked = false

    private val askMotion = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted && !asked) { asked = true } else if (!granted) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
        refresh()
    }
    private val askNotes = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        load()
        setContent {
            val sysDark = isSystemInDarkTheme()
            val light = when (theme) { "light" -> true; "dark" -> false; else -> !sysDark }
            Tone.light = light
            LaunchedEffect(light) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (light) SystemBarStyle.light(clear, clear) else SystemBarStyle.dark(clear)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            ui?.let { u ->
                StepsScreen(
                    u,
                    onTick = ::refresh,
                    onStart = { goal, unit -> StepStore.setGoal(this, goal); StepStore.setUnit(this, unit); allow(); StepsClock.schedule(this); refresh() },
                    onGoal = { StepStore.setGoal(this, it); refresh() },
                    onUnit = { StepStore.setUnit(this, it); refresh() },
                    onNudge = ::setNudge,
                    onAllow = ::allow,
                )
            }
        }
    }

    override fun onResume() { super.onResume(); theme = TodoStore.theme(this); refresh() }

    private fun load() {
        ui = StepsUi(
            StepStore.steps(this), StepStore.goal(this), StepStore.unit(this), StepStore.nudge(this), StepStore.status(this),
            StepStore.lastDays(this, 30), StepStore.streak(this), StepStore.distance(this, StepStore.steps(this)),
        )
    }

    /** Reads the sensor, shows the result, and redraws the widgets. */
    private fun refresh() {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { StepStore.sample(this@StepsActivity) }
            load()
            StepsWidget.refreshAll(applicationContext)
        }
    }

    private fun allow() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED)
            askMotion.launch(Manifest.permission.ACTIVITY_RECOGNITION)
    }

    private fun setNudge(on: Boolean) {
        StepStore.setNudge(this, on)
        StepsNudge.schedule(this)
        if (on && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) askNotes.launch(Manifest.permission.POST_NOTIFICATIONS)
        load()
    }
}
