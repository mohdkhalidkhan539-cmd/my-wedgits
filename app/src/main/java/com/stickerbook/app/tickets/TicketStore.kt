package com.stickerbook.app.tickets

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.R
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.SafeFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** What the tickets keep for themselves (tickets.json). The films stay on the moodboard. */
object TicketStore {
    private val lock = Mutex()
    private val _state = MutableStateFlow<Kept?>(null)
    /** null until it has been read */
    val state: StateFlow<Kept?> = _state
    private fun file(c: Context) = File(c.filesDir, "tickets.json")

    suspend fun load(c: Context): Kept = withContext(Dispatchers.IO) { lock.withLock { read(c) } }
    private fun read(c: Context): Kept = _state.value ?: (SafeFile.read(file(c), Kept::parse) ?: Kept()).also { _state.value = it }

    suspend fun update(c: Context, change: (Kept) -> Kept): Kept = withContext(Dispatchers.IO) {
        lock.withLock {
            val was = read(c); val next = change(was)
            if (next != was) { SafeFile.write(file(c), next.text()); _state.value = next; if (next.shows != was.shows && Pile.shows(next) != Pile.shows(was)) Pile.refresh(c) }
            next
        }
    }

    /** As if the app had just started: for tests. */
    internal fun forget() { _state.value = null }
}

/** One reminder on the morning a film comes out. */
object Premiere {
    private const val NOTE = 10
    private fun pending(c: Context) = PendingIntent.getBroadcast(c, 17, Intent(c, PremiereTick::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun prefs(c: Context) = c.getSharedPreferences("tickets", Context.MODE_PRIVATE)

    /** Sets (or clears) the next reminder. Safe to call often. */
    suspend fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java); val next = times(c).values.filter { it > System.currentTimeMillis() }.minOrNull()
        if (next == null) am.cancel(pending(c)) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending(c))
    }

    private suspend fun times(c: Context): Map<String, Long> { val k = TicketStore.load(c); val life = Life(); return Library.load(c).stickers.mapNotNull { s -> k.films[s.id]?.let { life.remindAt(it, s) }?.let { s.id to it } }.toMap() }

    /** The films that came out today (or yesterday, if the phone was off) and weren't told yet. */
    suspend fun tell(c: Context) {
        val now = System.currentTimeMillis(); val told = prefs(c).getStringSet("told", emptySet())!!
        val due = times(c).filter { (id, t) -> t <= now && now - t < 36 * 3_600_000L && id !in told }.keys
        if (due.isNotEmpty()) {
            val all = Library.load(c).stickers; val rules = TicketRules()
            for (id in due) all.find { it.id == id }?.let { post(c, id, rules.read(it, 0).title) }
            prefs(c).edit().putStringSet("told", told + due).apply()
        }
        schedule(c)
    }

    private fun post(c: Context, id: String, title: String) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("tickets", "Tickets", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, id.hashCode(), OpenScreen.intent(c, OpenScreen.TICKETS).putExtra(OpenScreen.FILM, id), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(c, "tickets").setSmallIcon(R.drawable.ic_stat_ticket).setContentTitle("$title is out today").setContentText("Your ticket is ready.").setContentIntent(open).setAutoCancel(true).build()
        runCatching { nm.notify(id, NOTE, n) } // quietly skipped if notifications are off
    }
}

/** The morning a film comes out, and after the phone was restarted or the app updated. */
class PremiereTick : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val done: PendingResult? = goAsync()
        Pile.scope.launch { try { Premiere.tell(c.applicationContext) } finally { done?.finish() } }
    }
}
