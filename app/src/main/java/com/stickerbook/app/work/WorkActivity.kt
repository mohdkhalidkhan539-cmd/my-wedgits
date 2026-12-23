package com.stickerbook.app.work

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.stickerbook.app.backLeaves
import com.stickerbook.app.todo.TodoStore
import com.stickerbook.app.ui.Tone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The Work app, opened from its widget. Every change goes to the file first and then to the widget. */
class WorkActivity : ComponentActivity() {
    private var work by mutableStateOf(Work())
    private var now by mutableLongStateOf(0L)
    private var theme by mutableStateOf("auto")
    private var tab by mutableIntStateOf(0)
    private val askNotes = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        backLeaves()
        tab = savedInstanceState?.getInt("tab") ?: 0
        reload()
        // a second at a time while the meter runs; the widget's key may be pressed meanwhile (split screen, notification)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) { delay(work.running?.let { 1000 - Math.floorMod(wall() - it.start, 1000L) + 5 } ?: 1000L); reload() }
            }
        }
        setContent {
            val sysDark = isSystemInDarkTheme()
            val light = when (theme) { "light" -> true; "dark" -> false; else -> !sysDark }
            Tone.light = light
            LaunchedEffect(light) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (light) SystemBarStyle.light(clear, clear) else SystemBarStyle.dark(clear)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            WorkScreen(work, now, tab, onTab = { tab = it }, onKey = ::key, onChange = ::commit, pickTime = ::pickTime)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); outState.putInt("tab", tab) }
    override fun onResume() { super.onResume(); reload() }

    private fun reload() { now = wall(); work = WorkStore.load(this); theme = TodoStore.theme(this) }

    private fun key(start: Boolean) {
        commit { if (start) WorkRules().start(it, wall()) else WorkRules().stop(it, wall()) }
        // for the one question after three hours
        if (start && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) askNotes.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun commit(change: (Work) -> Work) {
        work = WorkStore.update(this, change); now = wall()
        val c = applicationContext
        Meter.scope.launch { Meter.changed(c) } // not tied to this screen, so closing it right away still updates the widget
    }

    private fun pickTime(minutes: Int, done: (Int) -> Unit) =
        TimePickerDialog(this, { _, h, m -> done(h * 60 + m) }, minutes / 60, minutes % 60, DateFormat.is24HourFormat(this)).show()
}
