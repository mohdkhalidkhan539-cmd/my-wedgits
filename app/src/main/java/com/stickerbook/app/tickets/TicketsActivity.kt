package com.stickerbook.app.tickets

import android.Manifest
import android.app.ActivityOptions
import android.app.DatePickerDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.backLeaves
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.Sticker
import com.stickerbook.app.todo.TodoStore
import com.stickerbook.app.ui.Tone
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/** The ticket box, opened from its widget. The films belong to the moodboard; what only a ticket knows is kept by [TicketStore]. */
class TicketsActivity : ComponentActivity(), Desk {
    private var theme by mutableStateOf("auto")
    private var ready by mutableStateOf(false)
    private var asked by mutableStateOf<String?>(null)
    private var now by mutableLongStateOf(System.currentTimeMillis())
    private val askNotes = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        backLeaves()
        theme = TodoStore.theme(this)
        if (savedInstanceState == null) asked = intent.getStringExtra(OpenScreen.FILM)
        lifecycleScope.launch { Library.load(applicationContext); TicketStore.load(applicationContext); ready = true; TicketKeeper.learn(applicationContext) }
        setContent {
            val sysDark = isSystemInDarkTheme()
            val light = when (theme) { "light" -> true; "dark" -> false; else -> !sysDark }
            Tone.light = light
            LaunchedEffect(light) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (light) SystemBarStyle.light(clear, clear) else SystemBarStyle.dark(clear)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            val lib by Library.state.collectAsState(); val kept by TicketStore.state.collectAsState()
            val films = remember(lib.stickers) { TicketRules().of(lib.stickers) }
            val box = remember(lib.stickers, kept, now, ready) { if (ready) Life().box(lib.stickers, kept ?: Kept(), now) else Box.EMPTY }
            TicketsScreen(box, ready, kept ?: Kept(), films, this, asked) { asked = null }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); intent.getStringExtra(OpenScreen.FILM)?.let { asked = it } }
    override fun onResume() { super.onResume(); theme = TodoStore.theme(this); now = System.currentTimeMillis() }

    // also when this screen closes right after
    private fun later(f: suspend (Context) -> Unit) { val c = applicationContext; Pile.scope.launch { f(c) } }

    override fun play(k: Card) {
        val id = k.play ?: return
        val i = Intent().setComponent(ComponentName(TONIGHT, "$TONIGHT.player.PlayerActivity")).putExtra("title", id).apply { k.pass?.let { putExtra("season", it.season).putExtra("episode", it.next ?: it.from) } }
        val v = window.decorView
        // Tonight opens out of the ticket; Back comes back to it
        val old = runCatching { packageManager.getPackageInfo(TONIGHT, 0).longVersionCode }.getOrNull()?.let { it < 24 } ?: false
        val ok = !old && runCatching { startActivity(i, ActivityOptions.makeScaleUpAnimation(v, v.width / 4, v.height / 4, v.width / 2, v.height / 2).toBundle()) }.isSuccess
        if (!ok) packageManager.getLaunchIntentForPackage(TONIGHT)?.let(::startActivity) ?: Toast.makeText(this, "Tonight isn’t on this phone", Toast.LENGTH_SHORT).show()
    }

    override fun tear(k: Card) = later { c ->
        k.series?.let { id -> TicketStore.update(c) { x -> x.show(id) { if (k.full) Life().tear(it, System.currentTimeMillis()) else Life().finish(it, System.currentTimeMillis()) } }; return@later }
        TicketStore.update(c) { it.film(k.id) { e -> e.copy(whole = false, gaveUp = 0) } }
        if (k.seen <= 0) { Library.edit(c, k.id) { if (it.watched > 0) it else it.copy(watched = System.currentTimeMillis()) }; TicketKeeper.redraw(c, k.id) }
    }
    override fun mend(k: Card) = later { c -> k.whole?.let { w -> TicketStore.update(c) { x -> x.show(w.show) { Life().mend(it, if (k.full) w.was else null) } }; return@later }; Library.edit(c, k.id) { it.copy(watched = k.seen) }; TicketStore.update(c) { it.film(k.id) { e -> e.copy(whole = k.look == Look.DONE) } }; TicketKeeper.redraw(c, k.id) }
    override fun note(id: String, text: String) { if (id.startsWith("show:")) later { c -> TicketStore.update(c) { x -> x.show(id.removePrefix("show:")) { it.copy(note = text) } } } else if (id.isNotEmpty()) later { c -> Library.edit(c, id) { it.copy(note = text) } } }

    override fun day(k: Card, first: Boolean) {
        k.series?.let { id ->
            val d = (if (first) k.began else k.day) ?: LocalDate.now()
            DatePickerDialog(this, { _, y, m, day -> LocalDate.of(y, m + 1, day).let { on -> if (on != d) later { c -> TicketStore.update(c) { x -> x.show(id) { Life().on(it, k, first, on, System.currentTimeMillis()) } } } } }, d.year, d.monthValue - 1, d.dayOfMonth)
                .apply { datePicker.maxDate = if (first && k.day != null) k.day.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() else System.currentTimeMillis() }.show(); return
        }
        val r = TicketRules(); val d = r.day(k.seen)
        DatePickerDialog(this, { _, y, m, day -> later { c ->
            val on = LocalDate.of(y, m + 1, day); if (on == d) return@later
            TicketStore.update(c) { it.film(k.id) { e -> if (e.was > 0) e else e.copy(was = k.seen) } }
            Library.edit(c, k.id) { it.copy(watched = r.on(it.watched, on, System.currentTimeMillis())) }
        } }, d.year, d.monthValue - 1, d.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
    }
    override fun out(k: Card) {
        val d = k.out ?: LocalDate.now().plusDays(1)
        DatePickerDialog(this, { _, y, m, day -> later { c -> TicketStore.update(c) { it.film(k.id) { e -> e.copy(out = LocalDate.of(y, m + 1, day).toString(), ownDay = true) } }; Premiere.schedule(c) } }, d.year, d.monthValue - 1, d.dayOfMonth)
            .apply { datePicker.minDate = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }.show()
    }
    override fun remind(k: Card, on: Boolean) { if (on) mayNotify(); later { c -> TicketStore.update(c) { it.film(k.id) { e -> e.copy(remind = on) } }; Premiere.schedule(c) } }
    private fun mayNotify() { if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) runCatching { askNotes.launch(Manifest.permission.POST_NOTIFICATIONS) } }
    override fun giveUp(k: Card, yes: Boolean) = later { c -> k.series?.let { id -> TicketStore.update(c) { x -> x.show(id) { it.copy(gaveUp = if (yes) System.currentTimeMillis() else 0) } }; return@later }; TicketStore.update(c) { it.film(k.id) { e -> e.copy(gaveUp = if (yes) System.currentTimeMillis() else 0) } } }

    override fun hole(show: String, season: Int, episode: Int, on: Boolean) = later { c -> val e = "$season:$episode"; TicketStore.update(c) { k -> k.show(show) { s ->
        s.copy(hand = if (on) (if (e in s.done) s.hand - e else s.hand + (e to System.currentTimeMillis())) else (if (e in s.done) s.hand + (e to 0L) else s.hand - e), fresh = s.fresh - e, days = s.days - e)
    } } }
    override fun shown(show: String) = later { c -> TicketStore.update(c) { k -> k.show(show) { it.copy(fresh = emptySet()) } } }
    override fun takeAway(show: String) = later { c -> TicketStore.update(c) { k ->
        val s = k.shows.find { it.id == show } ?: return@update k
        // its sticker stays on the moodboard, but doesn't become a film's ticket
        k.copy(shows = k.shows - s, gone = k.gone + listOfNotNull(s.tonight), films = s.sticker?.let { k.films + (it to (k.films[it] ?: Extra()).copy(show = show)) } ?: k.films)
    } }
    override fun film(id: String) { startActivity(OpenScreen.intent(this, OpenScreen.BOARD).putExtra(OpenScreen.FILM, id)) }
    override fun compared(id: String, kind: String, order: List<String>?) = later { c -> TicketStore.update(c) { k -> k.copy(asked = k.asked + id, best = if (order == null) k.best else k.best + (kind to order)) } }

    override suspend fun search(q: String) = Cinema.search(q)
    override suspend fun about(f: Found) = Cinema.about(f.id, f.show)
    override suspend fun sharpen(file: String) = runCatching { Sharp.fetch(applicationContext, file) }.getOrDefault(false)
    override suspend fun letters(k: Card) = runCatching { Lettering.fetch(applicationContext, k) }.getOrDefault(false)
    override suspend fun add(k: Known, seen: Boolean): String? { if (k.out != null && k.out > LocalDate.now()) mayNotify(); return TicketKeeper.add(applicationContext, k, seen) }

    private companion object { const val TONIGHT = "com.tonight.player" }
}
