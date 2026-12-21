package com.stickerbook.app.todo

import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.stickerbook.app.ui.Tone
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * The Tasks app. It has no icon of its own: it opens only from the Tasks widget (Add/Edit Task), in its
 * own task so it stays apart from the Stickerbook moodboard. Every change redraws the widgets.
 */
class TodoActivity : ComponentActivity() {
    private var all by mutableStateOf<List<Task>>(emptyList())
    private var tab by mutableStateOf(Lists.TODAY)
    private var theme by mutableStateOf("auto")

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        openOn(intent)
        reload()
        setContent {
            // the moodboard's light / dark setting; the bar icons follow
            val sysDark = isSystemInDarkTheme()
            val light = when (theme) { "light" -> true; "dark" -> false; else -> !sysDark }
            Tone.light = light
            LaunchedEffect(light) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (light) SystemBarStyle.light(clear, clear) else SystemBarStyle.dark(clear)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            TasksScreen(all, tab, onTab = { tab = it }, onCommit = ::commit, pickDate = ::pickDate)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openOn(intent)
    }

    override fun onResume() {
        super.onResume()
        reload() // the widget may have ticked something
    }

    /** Open on the list the widget was showing. */
    private fun openOn(i: Intent?) {
        i?.getStringExtra("list")?.let { if (it in Lists.all) tab = it }
    }

    private fun reload() {
        all = TodoStore.load(this)
        theme = TodoStore.theme(this)
    }

    private fun commit(list: List<Task>) {
        all = list
        TodoStore.save(this, list)
        lifecycleScope.launch { TodoWidget.refreshAll(applicationContext) }
    }

    private fun pickDate(current: String?, done: (String) -> Unit) {
        val cal = Calendar.getInstance()
        current?.let { d -> runCatching { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(d) }.getOrNull()?.let { cal.time = it } }
        DatePickerDialog(this, { _, y, m, d -> done(TodoStore.dateOf(y, m, d)) }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
            .apply { datePicker.minDate = System.currentTimeMillis() - 1000 }
            .show()
    }
}
