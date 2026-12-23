package com.stickerbook.app.tickets

import android.app.DatePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.backLeaves
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.Sticker
import com.stickerbook.app.links.LinkMeta
import com.stickerbook.app.todo.TodoStore
import com.stickerbook.app.ui.Tone
import kotlinx.coroutines.launch
import java.time.LocalDate

/** The ticket box, opened from its widget. Everything it shows and changes belongs to the films on the moodboard. */
class TicketsActivity : ComponentActivity() {
    private var theme by mutableStateOf("auto")
    private var ready by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        backLeaves()
        theme = TodoStore.theme(this)
        lifecycleScope.launch { Library.load(applicationContext); ready = true; learn() }
        setContent {
            val sysDark = isSystemInDarkTheme()
            val light = when (theme) { "light" -> true; "dark" -> false; else -> !sysDark }
            Tone.light = light
            LaunchedEffect(light) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (light) SystemBarStyle.light(clear, clear) else SystemBarStyle.dark(clear)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            val lib by Library.state.collectAsState()
            val all = remember(lib.stickers) { TicketRules().of(lib.stickers) }
            TicketsScreen(all, ready,
                onFilm = { id -> startActivity(OpenScreen.intent(this, OpenScreen.BOARD).putExtra(OpenScreen.FILM, id)) },
                onNote = { id, n -> edit(id) { it.copy(note = n) } }, onStars = { id, n -> edit(id) { it.copy(rating = n) } }, onDate = ::pickDate)
        }
    }

    override fun onResume() { super.onResume(); theme = TodoStore.theme(this) }

    private fun edit(id: String, change: (Sticker) -> Sticker) { val c = applicationContext; Pile.scope.launch { Library.edit(c, id, change) } } // also when this screen closes right after

    private fun pickDate(t: Ticket) {
        val r = TicketRules(); val d = r.day(t.seen)
        DatePickerDialog(this, { _, y, m, day -> edit(t.id) { it.copy(watched = r.on(it.watched, LocalDate.of(y, m + 1, day), System.currentTimeMillis())) } }, d.year, d.monthValue - 1, d.dayOfMonth)
            .apply { datePicker.maxDate = System.currentTimeMillis() }.show()
    }

    /** Year, length and director of films whose page was never read: the moodboard only does that when a card is turned over. */
    private suspend fun learn() {
        for (s in Library.state.value.stickers) if (s.ltype == "Movie" && s.watched > 0 && s.info.isBlank() && s.url.isNotBlank() && tried.add(s.id)) {
            val info = runCatching { LinkMeta.filmInfo(s.url) }.getOrNull() ?: continue
            Library.edit(applicationContext, s.id) { if (it.info.isBlank()) it.copy(info = info.take(160)) else it }
        }
    }
    private companion object { val tried = HashSet<String>() }
}
