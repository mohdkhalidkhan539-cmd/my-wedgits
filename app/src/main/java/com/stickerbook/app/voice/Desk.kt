package com.stickerbook.app.voice

import android.content.Context
import android.os.ParcelFileDescriptor
import android.util.Log
import com.stickerbook.app.tv.Tv
import com.stickerbook.app.work.wall
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** Who listens and who sums up. Tests have their own. */
interface Helpers {
    fun mic(f: File, level: (Float) -> Unit, ended: () -> Unit): Mic
    /** While speaking. [good]: the better listener; Android may refuse it when the app isn't on the screen. */
    suspend fun live(c: Context, sound: ParcelFileDescriptor, good: Boolean, so: (String) -> Unit): Result
    suspend fun again(c: Context, f: File): Result
    suspend fun sum(words: String, p: Page): Result
    fun pack(from: File, to: File): Boolean
}

object PhoneHelpers : Helpers {
    private const val LONG = 40 * 60_000L
    /** It writes Hindi and English as they are mixed, though it's asked for English: tried on the owner's phone. */
    private const val LANG = "en-IN"
    override fun mic(f: File, level: (Float) -> Unit, ended: () -> Unit) = Recorder(f, level, ended)
    override suspend fun live(c: Context, sound: ParcelFileDescriptor, good: Boolean, so: (String) -> Unit) = if (good) NewEar.hear(sound, LANG, LONG, so) else PhoneEar.hear(c, sound, LANG, false, LONG, so)
    override suspend fun again(c: Context, f: File) = when (NewEar.state(LANG)) { State.READY -> NewEar.hear(f, LANG); State.MISSING -> { NewEar.fetch(LANG) {}; NewEar.hear(f, LANG) }; else -> PhoneEar.hear(c, f, null, false) }
    override suspend fun sum(words: String, p: Page): Result { if (Model.state() == State.MISSING) Model.fetch(); return Model.make(words, p.at) }
    override fun pack(from: File, to: File) = Wav.pack(from, to)
}

/**
 * The typewriter's desk: it listens, keeps what is said while it is said, and writes the page out afterwards. One talk at a time. A page that
 * couldn't be finished (the app wasn't on the screen, the phone went off) is finished the next time the app opens: see [finish].
 */
object Desk {
    class Live(val id: Long, val text: String)
    const val MOST = 30 * 60_000L
    /** a talk shorter than this was a slip of the finger */
    const val SLIP = 1200L
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> Log.w("Voice", "Failed", e) })
    var helpers: Helpers = PhoneHelpers
    /** how many of our screens are in front: only then may the better listener and the summary be expected to work */
    val front = AtomicInteger(0)

    private val _live = MutableStateFlow<Live?>(null); val live: StateFlow<Live?> = _live.asStateFlow()
    private val _busy = MutableStateFlow<Long?>(null); /** the page being written out */ val busy: StateFlow<Long?> = _busy.asStateFlow()
    private val _pages = MutableStateFlow<List<Page>?>(null); /** what the screens show; null: not read yet */ val pages: StateFlow<List<Page>?> = _pages.asStateFlow()
    @Volatile var level = 0f; private set

    private var mic: Mic? = null
    private var ear: Job? = null
    private var clean = false
    private val one = Mutex()

    fun read(c: Context) { _pages.value = PageStore.load(c) }
    private fun put(l: List<Page>) { _pages.value = l }
    /** A change by the owner. */
    fun change(c: Context, id: Long, f: (Page) -> Page) { put(PageStore.edit(c, id, f)) }
    fun drop(c: Context, id: Long) { put(PageStore.drop(c, id)); scope.launch { changed(c) } }
    suspend fun changed(c: Context) { Typer.draw(c); Tv.look(c) }

    /** Begins a talk. False if one is on already or the microphone isn't free. */
    @Synchronized
    fun start(c: Context): Boolean {
        if (_live.value != null) return false
        val id = wall(); val f = PageStore.wav(c, id)
        val m = helpers.mic(f, { level = it }) { scope.launch { stop(c) } }
        if (!m.works) { m.stop(); f.delete(); return false }
        mic = m; clean = true; put(PageStore.update(c) { listOf(Page(id)) + it }); _live.value = Live(id, "")
        ear = scope.launch { listen(c, m, id) }
        scope.launch { // what was caught so far is kept every few seconds; nobody talks for longer than half an hour
            Typer.draw(c); Tv.used(c, com.stickerbook.app.tv.Channel.PAGES)
            var kept = ""
            while (_live.value?.id == id) { delay(5000); val t = _live.value?.takeIf { it.id == id }?.text ?: break; if (t != kept) { kept = t; PageStore.edit(c, id) { it.copy(heard = t, ms = wall() - id) } }; if (wall() - id > MOST) stop(c) }
        }
        return true
    }

    /** One listener after the other until the talk is over: they end by themselves after a while, and the better one may not be allowed. */
    private suspend fun listen(c: Context, m: Mic, id: Long) {
        var before = ""; var good = true; var quick = 0
        while (scope.isActive && mic === m && quick < 6) {
            val (read, write) = ParcelFileDescriptor.createPipe(); val t0 = System.currentTimeMillis()
            m.feed(ParcelFileDescriptor.AutoCloseOutputStream(write))
            fun all(t: String) = listOf(before, t).filter { it.isNotEmpty() }.joinToString(" ")
            val r = helpers.live(c, read, good) { t -> if (_live.value?.id == id) _live.value = Live(id, all(t)) }
            before = all(r.text); if (_live.value?.id == id) _live.value = Live(id, before)
            if (mic !== m && r.trouble.isEmpty()) break
            // it ended before the talk did: something may have been missed
            clean = false
            if (r.trouble.isNotEmpty() && r.text.isEmpty()) good = false
            if (System.currentTimeMillis() - t0 < 1500) { quick++; delay(300L * quick) } else quick = 0
        }
        if (quick >= 6) clean = false
    }

    /** Ends the talk; the page is written out after it. */
    suspend fun stop(c: Context) {
        val m = synchronized(this) { val x = mic; mic = null; x } ?: return
        val l = _live.value ?: return; val job = ear
        m.stop(); m.feed(null); level = 0f
        withTimeoutOrNull(5000) { job?.join() }; job?.cancel()
        val text = _live.value?.text ?: l.text; val f = PageStore.wav(c, l.id); val ms = Wav.ms(f)
        if (ms < SLIP && text.isEmpty()) put(PageStore.drop(c, l.id))
        else put(PageStore.edit(c, l.id) { it.copy(heard = text, ms = ms, stage = if (clean && text.isNotBlank()) 1 else 0) })
        _live.value = null; changed(c); scope.launch { finish(c) }
    }

    /** Writes out every page that isn't finished yet, the newest first. */
    suspend fun finish(c: Context) = one.withLock {
        read(c)
        try {
            for (id in PageStore.load(c).filter { it.stage < 2 && it.id != _live.value?.id }.map { it.id }) {
                _busy.value = id; Typer.draw(c)
                if (!write(c, id)) break // the phone doesn't let us now; the others wouldn't fare better
            }
        } finally { _busy.value = null; changed(c) }
        for (p in PageStore.load(c)) if (p.stage > 0) { val w = PageStore.wav(c, p.id); if (w.exists() && helpers.pack(w, PageStore.small(c, p.id))) w.delete() }
    }

    private suspend fun write(c: Context, id: Long): Boolean {
        fun page() = PageStore.load(c).find { it.id == id }
        var p = page() ?: return true
        /** once more later, or never again */
        fun missed(limit: Int): Boolean { if (front.get() > 0) put(PageStore.edit(c, id) { it.copy(tries = it.tries + 1) }); return (page()?.tries ?: 0) >= limit }
        if (p.stage == 0) {
            val f = PageStore.wav(c, id); if (f.exists()) { Wav.close(f); if (p.ms == 0L) put(PageStore.edit(c, id) { it.copy(ms = Wav.ms(f)) }) }
            val r = if (f.length() > Wav.HEAD) helpers.again(c, f) else Result("", "", 0)
            val fine = r.text.isNotBlank() && (r.trouble.isEmpty() || r.text.length >= p.heard.length * .8f) || f.length() <= Wav.HEAD
            if (!fine && !missed(2)) return false
            put(PageStore.edit(c, id) { it.copy(heard = if (r.text.isBlank() || !fine && it.heard.length > r.text.length) it.heard else r.text, stage = 1, tries = 0) }); Typer.draw(c)
            p = page() ?: return true
        }
        if (p.said.isBlank()) { put(PageStore.edit(c, id) { it.copy(title = "No words", stage = 2) }); return true }
        val made = ArrayList<Sum.Made>()
        for (part in Sum.parts(p.said)) {
            val r = helpers.sum(part, p); val m = Sum.read(r.text, part, p.at)
            if (m == null) { if (!missed(3)) return false; put(PageStore.edit(c, id) { it.copy(stage = 2) }); return true }
            made += m
        }
        put(PageStore.edit(c, id) { x -> x.copy(
            title = x.title.ifEmpty { made.first().title }, short = made.joinToString(" ") { it.short }.trim(), stage = 2, tries = 0,
            todo = made.flatMap { it.todo }.distinctBy { it.text.lowercase() }.map { Todo(it.text, it.day?.toString(), it.time?.toString(), it.words) },
        ) })
        return true
    }
}
