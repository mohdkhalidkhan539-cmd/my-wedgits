package com.stickerbook.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.glance.action.ActionParameters
import com.stickerbook.app.film.FilmActivity
import com.stickerbook.app.gallery.GalleryActivity
import com.stickerbook.app.spend.SpendActivity
import com.stickerbook.app.spend.SpendWidget
import com.stickerbook.app.steps.StepsActivity
import com.stickerbook.app.tickets.TicketsActivity
import com.stickerbook.app.todo.TodoActivity
import com.stickerbook.app.tv.Channel
import com.stickerbook.app.tv.Tv
import com.stickerbook.app.voice.PagesActivity
import com.stickerbook.app.work.WorkActivity

/**
 * The one door into the app: the icon, every widget, notifications and things shared from other apps come in here.
 * There is nothing to see. It brings the one Stickerbook task forward and puts the asked screen on top of it, so the
 * phone's recent apps show a single Stickerbook. A screen that is already open is moved to the top as it was, never
 * closed: a half-written note or a sticker being made must survive a look at another screen.
 */
class OpenScreen : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // reopened from recent apps: Android hands over the old request again, and a photo must not be added twice
        val again = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        val shared = intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE
        val to = if (shared && !again) Intent(intent) else Intent().apply { this@OpenScreen.intent.extras?.takeIf { !shared }?.let(::putExtras) }
        if (again) { to.removeExtra(SpendWidget.PAD.name); to.removeExtra(FILM); to.removeExtra(SHOOT); to.removeExtra(SPEAK); to.removeExtra(LAST); to.removeExtra(TASK) } // these were for that one time
        val screen = if (shared) MainActivity::class.java else when (intent.getStringExtra(SCREEN.name)) {
            BOARD -> MainActivity::class.java
            TASKS -> TodoActivity::class.java
            STEPS -> StepsActivity::class.java
            SPEND -> SpendActivity::class.java
            WORK -> WorkActivity::class.java
            TICKETS -> TicketsActivity::class.java
            ROLL -> FilmActivity::class.java
            PAGES -> PagesActivity::class.java
            else -> GalleryActivity::class.java
        }
        if (!again) when (screen) {
            MainActivity::class.java -> Channel.BOARD
            TodoActivity::class.java -> Channel.TASKS
            StepsActivity::class.java -> Channel.STEPS
            SpendActivity::class.java -> Channel.SPEND
            WorkActivity::class.java -> Channel.WORK
            TicketsActivity::class.java -> Channel.TICKETS
            FilmActivity::class.java -> Channel.FILM
            PagesActivity::class.java -> Channel.PAGES
            else -> null
        }?.let { Tv.used(this, it) }
        // set, not added: the request's own flags would start a task of its own
        to.setPackage(null).setClass(this, screen).flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION or
            (if (shared && !again) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0)
        startActivity(to)
        finish()
    }

    companion object {
        /** which screen to open; without it, the widget collection */
        val SCREEN = ActionParameters.Key<String>("screen")
        const val BOARD = "board"
        const val TASKS = "tasks"
        const val STEPS = "steps"
        const val SPEND = "spend"
        const val WORK = "work"
        const val TICKETS = "tickets"
        const val ROLL = "roll"
        const val PAGES = "pages"
        /** the typewriter begins to listen */
        const val SPEAK = "speak"
        /** the typewriter shows the page it wrote last, or the one it is writing */
        const val LAST = "last"
        /** the film roll asks for today's photo at once */
        const val SHOOT = "shoot"
        /** a film whose card the moodboard opens, or whose ticket */
        const val FILM = "film"
        /** a task the Tasks app opens */
        const val TASK = "task"

        /** For notifications. The action only keeps Android from mixing up two of these. */
        fun intent(c: Context, screen: String): Intent =
            Intent(c, OpenScreen::class.java).setAction("open.$screen").putExtra(SCREEN.name, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

/** Back leaves for the home screen, whatever other screens lie underneath. Call before the screen sets its own Back. */
fun ComponentActivity.backLeaves() { onBackPressedDispatcher.addCallback(this) { moveTaskToBack(true) } }
