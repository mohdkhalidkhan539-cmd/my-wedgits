package com.stickerbook.app.listen

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.stickerbook.app.todo.Backdrop
import com.stickerbook.app.todo.Ink
import com.stickerbook.app.todo.Mut
import com.stickerbook.app.todo.Paper
import com.stickerbook.app.todo.Red
import com.stickerbook.app.todo.Rule
import com.stickerbook.app.todo.Track
import com.stickerbook.app.todo.mono
import com.stickerbook.app.todo.sans
import com.stickerbook.app.ui.Tone
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/** The ways of listening that are compared. */
enum class Way(val label: String) {
    ENGLISH("Phone, English"), HINDI("Phone, Hindi"), BOTH("Phone, both mixed"), NEW_ENGLISH("Google's newer one, English"), NEW_HINDI("Google's newer one, Hindi"), ONLINE("Google online")
}

/** Everything the test shows. */
class Trial {
    val parts = mutableStateMapOf<Way, State>()
    var short by mutableStateOf(State.CHECKING)
    var loading by mutableStateOf("")
    var listening by mutableStateOf(false)
    var seconds by mutableIntStateOf(0)
    var level by mutableFloatStateOf(0f)
    var live by mutableStateOf("")
    var liveSaid by mutableStateOf<Result?>(null)
    var busy by mutableStateOf<Way?>(null)
    val results = mutableStateMapOf<Way, Result>()
    var recorded by mutableStateOf(false)
    var best by mutableStateOf<Way?>(null)
    var thinking by mutableStateOf(false)
    var made by mutableStateOf<Result?>(null)
    var note by mutableStateOf("")
    val missing get() = State.MISSING in parts.values || short == State.MISSING

    fun report(phone: String) = buildString {
        appendLine("LISTENING TEST · $phone · ${seconds}s"); parts.toSortedMap().forEach { (w, s) -> appendLine("${w.label}: $s") }; appendLine("Summary: $short")
        fun put(n: String, r: Result) { appendLine("\n[$n] ${r.ms} ms ${r.trouble}"); appendLine(r.text) }
        liveSaid?.let { put("while speaking", it) }; results.toSortedMap().forEach { (w, r) -> put(w.label + if (w == best) " · BEST" else "", r) }; made?.let { put("summary", it) }
    }
}

/**
 * Only a test, with its own icon, until the listening widget is built: how well does this phone write down English and Hindi?
 * One recording goes through every way of listening. Nothing leaves the phone, unless the online one is tapped.
 */
class ListenTest : ComponentActivity() {
    private val t = Trial(); private var rec: Recorder? = null; private var live: Job? = null; private var clock: Job? = null
    private val file by lazy { File(cacheDir, "listen-test.pcm") }
    private val may = registerForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) begin() else t.note = "The test needs the microphone. Allow it in the phone's settings for Stickerbook." }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(); super.onCreate(savedInstanceState); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val look = getSharedPreferences("look", MODE_PRIVATE).getString("theme", "auto")
        setContent {
            val dark = isSystemInDarkTheme(); val light = when (look) { "light" -> true; "dark" -> false; else -> !dark }; Tone.light = light
            LaunchedEffect(light) { val no = android.graphics.Color.TRANSPARENT; val b = if (light) SystemBarStyle.light(no, no) else SystemBarStyle.dark(no); enableEdgeToEdge(b, b) }
            TrialScreen(t, ::fetch, ::press, ::online, ::choose, ::copy)
        }
        lifecycleScope.launch { check() }
    }

    private suspend fun check() {
        t.parts[Way.ENGLISH] = PhoneEar.state(this, "en-IN"); t.parts[Way.HINDI] = PhoneEar.state(this, "hi-IN")
        t.parts[Way.NEW_ENGLISH] = NewEar.state("en-IN"); t.parts[Way.NEW_HINDI] = NewEar.state("hi-IN"); t.short = Short.state()
    }

    private fun fetch() {
        if (t.loading.isNotEmpty() || t.listening) return
        lifecycleScope.launch {
            try {
                fun mb(n: String) = { b: Long -> t.loading = "$n · ${b / 1_000_000} MB" }
                for ((w, lang) in listOf(Way.ENGLISH to "en-IN", Way.HINDI to "hi-IN")) if (t.parts[w] == State.MISSING) { t.loading = w.label; PhoneEar.fetch(this@ListenTest, lang) { t.loading = "${w.label} · $it%" } }
                for ((w, lang) in listOf(Way.NEW_ENGLISH to "en-IN", Way.NEW_HINDI to "hi-IN")) if (t.parts[w] == State.MISSING) { t.loading = w.label; NewEar.fetch(lang, mb(w.label)) }
                if (t.short == State.MISSING) { t.loading = "Summary"; Short.fetch(mb("Summary")) }
                check()
            } finally { t.loading = "" }
        }
    }

    private fun press() {
        if (t.busy != null || t.thinking) return
        if (t.listening) finishTalk() else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin() else may.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun begin() {
        t.note = ""; t.live = ""; t.liveSaid = null; t.results.clear(); t.best = null; t.made = null; t.recorded = false; t.seconds = 0
        val way = when { t.parts[Way.ENGLISH] == State.READY -> "en-IN"; t.parts[Way.HINDI] == State.READY -> "hi-IN"; else -> null }
        val pipe = if (way != null) ParcelFileDescriptor.createPipe() else null
        val r = Recorder(file, pipe?.let { ParcelFileDescriptor.AutoCloseOutputStream(it[1]) }) { t.level = it }
        if (!r.works) { t.note = "The microphone is in use by another app."; r.stop(); return }
        rec = r; t.listening = true
        if (pipe != null) live = lifecycleScope.launch { t.liveSaid = PhoneEar.hear(this@ListenTest, pipe[0], way, false, 330_000) { t.live = it } }
        clock = lifecycleScope.launch { while (t.seconds < 300) { delay(1000); t.seconds++ }; finishTalk() }
    }

    private fun finishTalk() {
        if (!t.listening) return
        clock?.cancel(); rec?.stop(); rec = null; t.listening = false; t.level = 0f; t.recorded = file.length() > RATE
        if (!t.recorded) { live?.cancel(); t.note = "That was very short. Try again."; return }
        lifecycleScope.launch {
            t.busy = Way.ENGLISH
            try {
                kotlinx.coroutines.withTimeoutOrNull(12_000) { live?.join() }; live?.cancel()
                fun ready(w: Way) = t.parts[w] == State.READY
                if (ready(Way.ENGLISH)) t.results[Way.ENGLISH] = PhoneEar.hear(this@ListenTest, file, "en-IN", false)
                if (ready(Way.HINDI)) { t.busy = Way.HINDI; t.results[Way.HINDI] = PhoneEar.hear(this@ListenTest, file, "hi-IN", false) }
                if (ready(Way.ENGLISH) && ready(Way.HINDI)) { t.busy = Way.BOTH; t.results[Way.BOTH] = PhoneEar.hear(this@ListenTest, file, null, false) }
                if (ready(Way.NEW_ENGLISH)) { t.busy = Way.NEW_ENGLISH; t.results[Way.NEW_ENGLISH] = NewEar.hear(file, "en-IN") }
                if (ready(Way.NEW_HINDI)) { t.busy = Way.NEW_HINDI; t.results[Way.NEW_HINDI] = NewEar.hear(file, "hi-IN") }
                if (t.results.isEmpty()) t.note = "This phone has no listener of its own ready. Try Google online below."
            } finally { t.busy = null }
        }
    }

    private fun online() {
        if (t.busy != null || !t.recorded) return
        lifecycleScope.launch { t.busy = Way.ONLINE; try { t.results[Way.ONLINE] = PhoneEar.hear(this@ListenTest, file, "en-IN", true) } finally { t.busy = null } }
    }

    private fun choose(w: Way) {
        if (t.thinking || t.busy != null) return
        t.best = w; t.made = null; val words = t.results[w]?.text.orEmpty()
        if (t.short == State.READY && words.isNotEmpty()) lifecycleScope.launch { t.thinking = true; try { t.made = Short.make(words) } finally { t.thinking = false } }
    }

    private fun copy() {
        fun v(p: String) = runCatching { packageManager.getPackageInfo(p, 0).versionName }.getOrNull() ?: "-"
        val phone = "${Build.MODEL} · Android ${Build.VERSION.RELEASE} · google ${v("com.google.android.googlequicksearchbox")} · tts ${v("com.google.android.tts")} · aicore ${v("com.google.android.aicore")}"
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Listening test", t.report(phone))); t.note = "Copied. Paste it in our chat."
    }

    override fun onStop() { finishTalk(); super.onStop() }
    override fun onDestroy() { rec?.stop(); if (isFinishing) file.delete(); super.onDestroy() }
}

@Composable
internal fun TrialScreen(t: Trial, onFetch: () -> Unit, onPress: () -> Unit, onOnline: () -> Unit, onBest: (Way) -> Unit, onCopy: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Backdrop()
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Listening test", style = sans(28, Ink, FontWeight.SemiBold))
                Text("Your voice stays on this phone, unless you tap Google online.", style = sans(15, Mut))
                Head("1  THE PHONE'S OWN LISTENERS")
                for (w in listOf(Way.ENGLISH, Way.HINDI, Way.NEW_ENGLISH, Way.NEW_HINDI)) Has(w.label, t.parts[w] ?: State.CHECKING)
                Has("Summary and tasks", t.short)
                if (t.loading.isNotEmpty()) Text("Getting ${t.loading}", style = sans(15, Ink))
                else if (t.missing) { Text("Downloads can be large: use Wi-Fi.", style = sans(15, Mut)); Wide("GET WHAT IS MISSING", onFetch) }

                Head("2  TALK, THE WAY YOU ALWAYS DO")
                Text("For example: “Kal subah bank jaana hai, card ke baare mein. And buy a gift for the wedding before Saturday.”", style = sans(16, Ink))
                if (t.listening) Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Track)) { Box(Modifier.fillMaxHeight().fillMaxWidth(t.level.coerceIn(.02f, 1f)).background(Red)) }
                if (t.live.isNotEmpty()) Said("WHILE YOU SPEAK", t.live, "")

                if (t.recorded || t.results.isNotEmpty()) {
                    Head("3  TAP THE ONE THAT UNDERSTOOD YOU BEST")
                    Way.entries.forEach { w -> t.results[w]?.let { r -> Said(w.label.uppercase() + " · ${"%.1f".format(r.ms / 1000f)} S", r.text.ifEmpty { "Nothing" }, r.trouble, w == t.best) { onBest(w) } } }
                    t.busy?.let { Text("Trying ${it.label}…", style = sans(15, Mut)) }
                    if (t.busy == null && Way.ONLINE !in t.results) Wide("TRY GOOGLE ONLINE · SENDS THIS RECORDING", onOnline)
                    if (t.thinking) Text("Making a summary…", style = sans(15, Mut))
                    t.made?.let { Said("SUMMARY · ${"%.1f".format(it.ms / 1000f)} S", it.text.ifEmpty { "Nothing" }, it.trouble) }
                    if (t.busy == null && t.results.isNotEmpty()) { Head("4  SEND IT TO CLAUDE"); Wide("COPY THE RESULTS", onCopy) }
                }
                if (t.note.isNotEmpty()) Text(t.note, style = sans(16, Ink, FontWeight.Medium))
            }
            val idle = t.busy == null && !t.thinking && t.loading.isEmpty()
            Box(Modifier.padding(horizontal = 22.dp, vertical = 12.dp).fillMaxWidth().height(62.dp).clip(RoundedCornerShape(24.dp)).background(if (t.listening) Red else if (idle) Ink else Track).clickable(enabled = idle, onClick = onPress), contentAlignment = Alignment.Center) {
                Text(if (t.listening) "STOP · %d:%02d".format(t.seconds / 60, t.seconds % 60) else if (idle) "SPEAK" else "ONE MOMENT", style = mono(14, if (t.listening) Color.White else if (idle) Paper else Mut, .1f))
            }
        }
    }
}

@Composable private fun Head(s: String) = Text(s, style = mono(11, Mut, .1f), modifier = Modifier.padding(top = 14.dp))

@Composable
private fun Has(name: String, s: State) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(name, style = sans(16, Ink)); Text(when (s) { State.CHECKING -> "…"; State.READY -> "READY"; State.MISSING -> "TO DOWNLOAD"; State.COMING -> "DOWNLOADING"; State.NO -> "NOT HERE" }, style = mono(11, if (s == State.READY) Ink else Mut, .08f))
}

@Composable
private fun Wide(s: String, on: () -> Unit) = Box(Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(Paper).border(1.dp, Rule, CircleShape).clickable(onClick = on), contentAlignment = Alignment.Center) { Text(s, style = mono(11, Ink, .06f), maxLines = 1) }

@Composable
private fun Said(head: String, text: String, trouble: String, on: Boolean = false, tap: (() -> Unit)? = null) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Paper).border(if (on) 2.dp else 1.dp, if (on) Ink else Rule, RoundedCornerShape(18.dp)).then(if (tap != null) Modifier.clickable(onClick = tap) else Modifier).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
) { Text(if (on) "$head · BEST" else head, style = mono(10, Mut, .08f)); Text(text, style = sans(17, Ink)); if (trouble.isNotEmpty()) Text(trouble, style = sans(13, Mut)) }
