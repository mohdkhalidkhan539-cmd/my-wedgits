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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.stickerbook.app.backLeaves
import com.stickerbook.app.ui.Tone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * The Tasks app. It has no icon of its own: it opens from the Tasks widget (Add/Edit Task), as one
 * of the screens of the one Stickerbook app (see OpenScreen). Every change redraws the widgets.
 */
class TodoActivity : ComponentActivity() {
    private var all by mutableStateOf<List<Task>>(emptyList())
    private var tab by mutableStateOf(Lists.TODAY)
    private var day by mutableStateOf("")
    private var theme by mutableStateOf("auto")

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        backLeaves()
        val kept = savedInstanceState?.getString("tab")
        if (kept != null) tab = kept else openOn(intent)
        reload()
        // left open over midnight: start the new day on screen too
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { delay(20_000); if (TodoStore.today() != day) reload() } }
        }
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
            TasksScreen(all, day, tab, onTab = { tab = it }, onCommit = ::commit, pickDate = ::pickDate)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openOn(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("tab", tab)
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
        day = TodoStore.today()
        all = TodoStore.load(this)
        theme = TodoStore.theme(this)
    }

    private fun commit(change: (List<Task>) -> List<Task>) {
        day = TodoStore.today()
        all = TodoStore.update(this, change)
        // not tied to this screen, so closing it right away still updates the widget
        TodoClock.scope.launch { TodoWidget.refreshAll(applicationContext) }
    }

    private fun pickDate(current: String?, done: (String) -> Unit) {
        val cal = Calendar.getInstance()
        current?.let { d -> runCatching { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(d) }.getOrNull()?.let { cal.time = it } }
        DatePickerDialog(this, { _, y, m, d -> done(TodoStore.dateOf(y, m, d)) }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
            .apply { datePicker.minDate = System.currentTimeMillis() - 1000 }
            .show()
    }
}
