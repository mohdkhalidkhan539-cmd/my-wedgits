package com.stickerbook.app.steps

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.stickerbook.app.backLeaves
import com.stickerbook.app.todo.TodoStore
import com.stickerbook.app.ui.Tone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything the Steps screen shows, read from [StepStore]. */
class StepsUi(
    val steps: Int, val goal: Int, val unit: String, val nudge: Boolean, val status: StepStatus,
    val days: List<Pair<String, Int>>, val streak: Int, val distance: Double,
)

/**
 * The Steps app. It has no icon of its own: it opens from the Steps widget, as one of the screens of
 * the one Stickerbook app (see OpenScreen).
 */
class StepsActivity : ComponentActivity() {
    private var ui by mutableStateOf<StepsUi?>(null)
    private var theme by mutableStateOf("auto")
    private var couldExplain = false

    private val askMotion = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // refused without Android even showing the question: the only way left is the phone's settings
        val silent = !granted && StepStore.asked(this) && !couldExplain && !shouldShowRequestPermissionRationale(Manifest.permission.ACTIVITY_RECOGNITION)
        StepStore.setAsked(this)
        if (silent) runCatching {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
        refresh()
    }
    private val askNotes = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) { // the nudge can't be shown, so don't say it's on
            StepStore.setNudge(this, false); StepsNudge.schedule(this); load()
            Toast.makeText(this, "Allow notifications for this app in your phone's settings first", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        backLeaves()
        load()
        // keeps the count live, only while the screen is in front of you
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { refresh(); delay(4000) } } }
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
                    onStart = { goal, unit -> StepStore.setGoal(this, goal); StepStore.setUnit(this, unit); allow(); StepsClock.schedule(this); refresh() },
                    onGoal = { StepStore.setGoal(this, it); refresh() },
                    onUnit = { StepStore.setUnit(this, it); refresh() },
                    onNudge = ::setNudge,
                    onAllow = ::allow,
                )
            }
        }
    }

    override fun onResume() { super.onResume(); theme = TodoStore.theme(this) }

    /** Leaving: the widgets catch up with the count and any changed setting. */
    override fun onPause() {
        super.onPause()
        StepsClock.scope.launch { StepsWidget.refreshAll(applicationContext) }
    }

    private fun load() {
        ui = StepsUi(
            StepStore.steps(this), StepStore.goal(this), StepStore.unit(this), StepStore.nudge(this), StepStore.status(this),
            StepStore.lastDays(this, 30), StepStore.streak(this), StepStore.distance(this, StepStore.steps(this)),
        )
    }

    /** Reads the sensor and shows the result. */
    private fun refresh() {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { StepStore.sample(this@StepsActivity) }
            load()
        }
    }

    private fun allow() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            couldExplain = shouldShowRequestPermissionRationale(Manifest.permission.ACTIVITY_RECOGNITION)
            askMotion.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        }
    }

    private fun setNudge(on: Boolean) {
        StepStore.setNudge(this, on)
        // switched on in the evening: start tomorrow rather than at once
        val now = System.currentTimeMillis()
        if (on && now >= StepTime.at(now, StepTime.NUDGE_HOUR)) StepStore.setNudged(this, StepTime.key(now))
        StepsNudge.schedule(this)
        if (on && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) askNotes.launch(Manifest.permission.POST_NOTIFICATIONS)
        load()
    }
}
