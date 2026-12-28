package com.stickerbook.app.voice

import android.Manifest
import android.app.DatePickerDialog
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.backLeaves
import com.stickerbook.app.dates.DateWords
import com.stickerbook.app.steps.StepTime
import com.stickerbook.app.todo.TodoStore
import com.stickerbook.app.todo.TodoWidget
import com.stickerbook.app.ui.Tone
import com.stickerbook.app.work.wall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** The typewriter's pages, opened from its widget. */
class PagesActivity : ComponentActivity() {
    private var theme by mutableStateOf("auto")
    private var at by mutableStateOf<At>(At.All)
    private var today by mutableStateOf(now().toLocalDate())
    /** thrown away, but it can still be had back */
    private var thrown by mutableStateOf<Long?>(null)
    private var dropping: Job? = null
    private var player: MediaPlayer? = null
    private var playing by mutableStateOf<Long?>(null)
    private var heard by mutableLongStateOf(0L)

    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) begin() else if (!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            say("Allow the microphone here, then come back"); runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(); super.onCreate(savedInstanceState); backLeaves()
        theme = TodoStore.theme(this)
        if (savedInstanceState == null) follow(intent) else { savedInstanceState.getLong("one").takeIf { it > 0 }?.let { at = At.One(it) }; lifecycleScope.launch(Dispatchers.IO) { Desk.read(applicationContext) } }
        setContent {
            val sysDark = isSystemInDarkTheme(); val light = when (theme) { "light" -> true; "dark" -> false; else -> !sysDark }
            Tone.light = light
            LaunchedEffect(light) { val clear = android.graphics.Color.TRANSPARENT; val bars = if (light) SystemBarStyle.light(clear, clear) else SystemBarStyle.dark(clear); enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars) }
            LaunchedEffect(today) { delay((StepTime.nextMidnight(wall()) - wall()).coerceAtLeast(1_000L) + 500L); today = now().toLocalDate() }
            val pages by Desk.pages.collectAsState(); val live by Desk.live.collectAsState(); val busy by Desk.busy.collectAsState()
            // the machine is on the screen as long as a talk is on; then its page
            var spoke by remember { mutableStateOf<Long?>(null) }
            LaunchedEffect(live?.id) { val l = live; if (l != null) { spoke = l.id; if (at == At.All && asked) at = At.Speaking; asked = false } else if (at == At.Speaking) at = spoke?.takeIf { id -> Desk.pages.value.orEmpty().any { it.id == id } }?.let { At.One(it) } ?: At.All }
            LaunchedEffect(playing) { while (playing != null) { heard = runCatching { player?.currentPosition?.toLong() }.getOrNull() ?: 0L; delay(250) } }
            val all = remember(pages, thrown, live?.id) { pages.orEmpty().filter { it.id != thrown && it.id != live?.id } }
            val voices by produceState(emptySet<Long>(), all.map { it.id to it.stage }) { value = withContext(Dispatchers.IO) { all.filter { PageStore.voice(applicationContext, it.id) != null }.map { it.id }.toSet() } }
            PagesScreen(at, { hush(); at = it }, all, live, busy, today, playing?.let { it to heard }, voices, thrown != null, remember { door() })
        }
    }

    /** a talk was begun from here */
    private var asked = false

    private fun follow(i: Intent) {
        val last = i.getBooleanExtra(OpenScreen.LAST, false); val speak = i.getBooleanExtra(OpenScreen.SPEAK, false)
        if (Desk.live.value != null && (last || speak)) { at = At.Speaking; return }
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { Desk.read(applicationContext) }
            if (last) Desk.pages.value?.firstOrNull()?.let { hush(); at = At.One(it.id) }
            if (speak) speak()
        }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); follow(intent) }
    override fun onStart() { super.onStart(); Desk.front.incrementAndGet(); val c = applicationContext; if (Desk.live.value == null) Desk.scope.launch { if (PageStore.load(c).any { it.stage < 2 }) Desk.finish(c) } }
    override fun onStop() { Desk.front.decrementAndGet(); hush(); drop(); super.onStop() }
    override fun onResume() { super.onResume(); theme = TodoStore.theme(this); today = now().toLocalDate(); if (at == At.All && Desk.live.value != null) at = At.Speaking }
    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); (at as? At.One)?.let { outState.putLong("one", it.id) } }

    private fun speak() { hush(); if (TypeService.allowed(this)) begin() else ask.launch(Manifest.permission.RECORD_AUDIO) }
    private fun begin() {
        asked = true; at = At.All
        TypeService.begin(this)
        lifecycleScope.launch { if (withTimeoutOrNull(3000) { Desk.live.filterNotNull().first() } == null) { asked = false; say("The microphone is in use") } }
    }

    private fun door(): PagesDoor {
        val c = applicationContext
        return PagesDoor(
            speak = ::speak, stop = { Desk.scope.launch { Desk.stop(c) } }, change = { id, f -> Desk.scope.launch(one) { Desk.change(c, id, f); Typer.draw(c) } },
            tear = { p -> Desk.scope.launch(one) {
                // as it's kept, not as the screen has it: a tick may have come in between. First gone from the page, so that nothing is added twice
                val now = PageStore.load(c).find { it.id == p.id }?.takeIf { it.torn < 0 } ?: return@launch; val new = PageStore.tasks(now, now())
                Desk.change(c, p.id) { it.copy(torn = new.size) }
                if (new.isNotEmpty()) { TodoStore.update(c) { it + new }; TodoWidget.refreshAll(c) }
                Desk.changed(c)
            } },
            day = { p, i -> val d = DateWords.day(p.todo.getOrNull(i)?.day) ?: today
                DatePickerDialog(this, { _, y, m, day -> Desk.scope.launch(one) { Desk.change(c, p.id) { x -> x.copy(todo = x.todo.mapIndexed { n, t -> if (n == i) t.copy(day = "${LocalDate.of(y, m + 1, day)}") else t }) } } }, d.year, d.monthValue - 1, d.dayOfMonth).show() },
            play = ::play, throwAway = { p -> hush(); drop(); thrown = p.id; at = At.All; dropping = lifecycleScope.launch { delay(6000); drop() } }, undo = { dropping?.cancel(); thrown = null },
        )
    }

    private fun drop() { dropping?.cancel(); val id = thrown ?: return; val c = applicationContext; Desk.scope.launch(one) { Desk.drop(c, id); withContext(Dispatchers.Main) { if (thrown == id) thrown = null } } }

    private fun play(p: Page) {
        if (playing == p.id) { hush(); return }
        hush(); val f = PageStore.voice(this, p.id) ?: return
        player = runCatching { MediaPlayer().apply { setDataSource(f.path); setOnCompletionListener { hush() }; prepare(); start() } }.onFailure { say("This one can't be played") }.getOrNull()
        if (player != null) { heard = 0; playing = p.id }
    }
    private fun hush() { playing = null; player?.release(); player = null }
    private fun say(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    companion object {
        /** one change after the other */
        private val one = Dispatchers.IO.limitedParallelism(1)
        fun now(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(wall()), ZoneId.systemDefault())
    }
}
