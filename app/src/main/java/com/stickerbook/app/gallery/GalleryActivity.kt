package com.stickerbook.app.gallery

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.stickerbook.app.backLeaves
import com.stickerbook.app.R
import com.stickerbook.app.film.FilmWidget
import com.stickerbook.app.music.MusicWidgetReceiver
import com.stickerbook.app.music.VinylWidget
import com.stickerbook.app.spend.SpendWidgetReceiver
import com.stickerbook.app.steps.StepsWidgetReceiver
import com.stickerbook.app.tickets.TicketWidget
import com.stickerbook.app.todo.TodoStore
import com.stickerbook.app.todo.TodoWidgetReceiver
import com.stickerbook.app.tv.TvWidget
import com.stickerbook.app.ui.Tone
import com.stickerbook.app.voice.TypeWidget
import com.stickerbook.app.widget.StickerWidgetReceiver
import com.stickerbook.app.work.WorkWidget

/** One widget of the collection. [tip] says what it does, in a few words. */
class Piece(val name: String, val tip: String, val picture: Int, val widget: Class<*>)

/** In the order they stand on the screen, two by two: wide ones side by side, square ones together. */
val COLLECTION = listOf(
    Piece("Tasks", "TICK TASKS OFF RIGHT THERE", R.drawable.picker_tasks, TodoWidgetReceiver::class.java),
    Piece("Spend", "TAP WHAT YOU SPENT, SEE TODAY", R.drawable.picker_spend, SpendWidgetReceiver::class.java),
    Piece("Steps", "TODAY'S STEPS AND YOUR GOAL", R.drawable.picker_steps, StepsWidgetReceiver::class.java),
    Piece("Work", "TAP TO START, TAP TO STOP", R.drawable.picker_work, WorkWidget::class.java),
    Piece("Sticker", "ONE STICKER, SHUFFLED FOR YOU", R.drawable.picker_sticker, StickerWidgetReceiver::class.java),
    Piece("Tickets", "THE FILMS YOU HAVE SEEN", R.drawable.picker_tickets, TicketWidget::class.java),
    Piece("Film roll", "ONE PHOTO A DAY, ON A FILM", R.drawable.picker_film, FilmWidget::class.java),
    Piece("TV", "TAP HIM, OR TURN THE KNOB", R.drawable.picker_tv, TvWidget::class.java),
    Piece("Music", "WHAT'S PLAYING IN ANY APP", R.drawable.picker_music, MusicWidgetReceiver::class.java),
    Piece("Vinyl", "TAP THE RECORD TO PLAY OR PAUSE", R.drawable.picker_vinyl, VinylWidget::class.java),
    Piece("Typewriter", "TAP, TALK, AND IT IS TYPED", R.drawable.picker_type, TypeWidget::class.java),
)

/** The app drawer's icon: every widget at once, each with a key that puts it on the home screen. */
class GalleryActivity : ComponentActivity() {
    private var theme by mutableStateOf("auto")
    private var placed by mutableStateOf(emptySet<String>())

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        backLeaves()
        look()
        setContent {
            val sysDark = isSystemInDarkTheme()
            val light = when (theme) { "light" -> true; "dark" -> false; else -> !sysDark }
            Tone.light = light
            LaunchedEffect(light) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (light) SystemBarStyle.light(clear, clear) else SystemBarStyle.dark(clear)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            GalleryScreen(COLLECTION, placed, !light, ::add)
        }
    }

    override fun onResume() { super.onResume(); look() }

    /** Back from the phone's "add" window, which only takes the focus away. */
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) look() }

    private fun look() {
        theme = TodoStore.theme(this)
        val m = AppWidgetManager.getInstance(this)
        placed = COLLECTION.filter { p -> runCatching { m.getAppWidgetIds(ComponentName(this, p.widget)).isNotEmpty() }.getOrDefault(false) }.map { it.name }.toSet()
    }

    private fun add(p: Piece) {
        val m = AppWidgetManager.getInstance(this)
        val asked = runCatching { m.isRequestPinAppWidgetSupported && m.requestPinAppWidget(ComponentName(this, p.widget), null, null) }.getOrDefault(false)
        if (!asked) Toast.makeText(this, "Hold an empty spot on your home screen, then Widgets, Stickerbook, ${p.name}", Toast.LENGTH_LONG).show()
    }
}
