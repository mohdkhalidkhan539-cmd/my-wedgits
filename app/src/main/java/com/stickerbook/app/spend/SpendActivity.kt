package com.stickerbook.app.spend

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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import java.time.LocalDate

/**
 * The Spend app. It has no icon of its own: it opens from the Spend widget, as one of the screens of the one Stickerbook
 * app (see OpenScreen). The widget's OTHER AMOUNT key opens it on the typing screen. Every change redraws the widgets.
 */
class SpendActivity : ComponentActivity() {
    private var money by mutableStateOf(Money())
    private var today by mutableStateOf(LocalDate.now())
    private var theme by mutableStateOf("auto")
    private var tab by mutableIntStateOf(0)
    private var pad by mutableStateOf<Pad?>(null)
    private var padDone = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        backLeaves()
        if (savedInstanceState == null) openOn(intent) else {
            tab = savedInstanceState.getInt("tab")
            if (savedInstanceState.containsKey("pad")) pad = Pad(savedInstanceState.getLong("pad"), savedInstanceState.getString("day"), savedInstanceState.getBoolean("leave"))
        }
        reload()
        lifecycleScope.launch(Dispatchers.IO) { runCatching { BillPicture.tidy(applicationContext, SpendStore.load(applicationContext).bills) } }
        // left open over midnight: start the new day on screen too
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { delay(20_000); if (LocalDate.now() != today) reload() } }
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
            SpendScreen(money, today, tab, onTab = { tab = it }, pad, onPad = { openPad(it, leave = false) }, onPadDone = ::closePad, onChange = ::commit, onLook = ::look, pickDate = ::pickDate)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openOn(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab)
        pad?.let { outState.putLong("pad", it.no); outState.putString("day", it.day); outState.putBoolean("leave", it.leave) }
    }

    override fun onResume() {
        super.onResume()
        reload() // the widget may have added something
    }

    override fun onStop() {
        super.onStop()
        if (padDone) { padDone = false; pad = null } // out of sight by now
    }

    /** The widget's OTHER AMOUNT key asks for the typing screen, a tap anywhere else for the app. */
    private fun openOn(i: Intent?) {
        padDone = false
        if (i?.getBooleanExtra(SpendWidget.PAD.name, false) == true) openPad(null, leave = true) else if (pad?.leave == true) pad = null
    }

    private fun openPad(day: LocalDate?, leave: Boolean) { pad = Pad(System.currentTimeMillis(), day?.toString(), leave) }

    /** Back to where the typing screen came from: the calendar, or the home screen (and then it closes once it can't be seen). */
    private fun closePad() {
        if (pad?.leave == true) { padDone = true; moveTaskToBack(true) } else pad = null
    }

    private fun reload() {
        today = LocalDate.now()
        money = SpendStore.load(this)
        theme = TodoStore.theme(this)
    }

    private fun commit(change: (Money) -> Money) {
        today = LocalDate.now()
        money = SpendStore.update(this, change)
        // not tied to this screen, so closing it right away still updates the widget
        val c = applicationContext
        SpendClock.scope.launch { SpendWidget.refreshAll(c); if (SpendClock.hasWidgets(c)) SpendClock.schedule(c) }
    }

    /** On a slow connection a bill can be saved before its logo is there: it goes on when it comes. */
    private fun look(b: Bill) {
        val c = applicationContext
        SpendClock.scope.launch {
            val file = BillPicture.logo(c, b.name)?.let { BillPicture.save(c, it, logo = true) } ?: return@launch
            withContext(Dispatchers.Main) { commit { Rules.wear(it, b.id, b.name, file) } }
        }
    }

    private fun pickDate(current: LocalDate, done: (LocalDate) -> Unit) {
        DatePickerDialog(this, { _, y, m, d -> done(LocalDate.of(y, m + 1, d)) }, current.year, current.monthValue - 1, current.dayOfMonth)
            .apply { datePicker.maxDate = System.currentTimeMillis() }
            .show()
    }
}
