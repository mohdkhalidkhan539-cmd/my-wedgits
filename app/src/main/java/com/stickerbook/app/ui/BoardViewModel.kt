package com.stickerbook.app.ui

import com.stickerbook.app.dates.Dated
import com.stickerbook.app.dates.Finder
import com.stickerbook.app.dates.Glow
import com.stickerbook.app.dates.Kind
import com.stickerbook.app.dates.Plan
import com.stickerbook.app.dates.Reader
import com.stickerbook.app.dates.Shared
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime
import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.stickerbook.app.cut.StickerMaker
import com.stickerbook.app.cut.Tagger
import com.stickerbook.app.links.LinkArt
import com.stickerbook.app.links.LinkMeta
import com.stickerbook.app.links.Shop
import com.stickerbook.app.notes.Md
import com.stickerbook.app.notes.NoteArt
import com.stickerbook.app.notes.ScrapArt
import androidx.compose.ui.graphics.asAndroidBitmap
import com.stickerbook.app.data.ALL
import com.stickerbook.app.data.Collection
import com.stickerbook.app.data.Spot
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.LibraryData
import com.stickerbook.app.data.Sticker
import com.stickerbook.app.widget.Shuffler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** One photo waiting for, or going through, the cutter. */
class Task(val id: String, val uri: Uri, val collection: String, val plan: Plan? = null) {
    var thumb by mutableStateOf<ImageBitmap?>(null)
    var preview by mutableStateOf<ImageBitmap?>(null)
    var progress by mutableFloatStateOf(0f)
    var label by mutableStateOf("Waiting")
}

/** The board's camera over the infinite canvas: screen px = x + world dp * density * z. */
data class View(val x: Float, val y: Float, val z: Float)

/** A sticker being peeled off the board (screen px). */
class Peel(val key: String, val img: ImageBitmap, val center: Offset, val w: Float, val h: Float, val rot: Float)

class BoardViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()

    var data by mutableStateOf(LibraryData())
        private set
    val images = mutableStateMapOf<String, ImageBitmap>()
    private val shapes = HashMap<String, Packer.Shape>()
    private val shapeK = HashMap<String, Float>()
    val positions = mutableStateMapOf<String, Offset>()
    val fresh = mutableStateListOf<String>()

    var view by mutableStateOf(View(0f, 0f, 1f))
    var screen by mutableStateOf(Size.Zero)
    var density = 1f

    // background queue
    val queue = mutableStateListOf<Task>()
    var current by mutableStateOf<Task?>(null)
        private set
    /** photos still doing their pop + fly-in animation */
    val flights = mutableStateListOf<Task>()

    // sticker card
    var cardId by mutableStateOf<String?>(null)
        private set
    var cardOrigin by mutableStateOf(Offset.Zero)
        private set
    /** The sticker whose picture is flying between the board and its card (or open in it): hidden on the board meanwhile. */
    var flying by mutableStateOf<String?>(null)

    var toast by mutableStateOf<Toast?>(null)
        private set
    /** Outcomes felt in the hand (merged, added, backed up, failed…); the board plays them. */
    val buzzes = kotlinx.coroutines.flow.MutableSharedFlow<Buzz>(extraBufferCapacity = 8)
    private fun buzz(b: Buzz) { buzzes.tryEmit(b) }
    class Toast(val text: String, val undo: (() -> Unit)?)
    private var toastJob: Job? = null
    private var pendingDelete: Sticker? = null

    var interval by mutableStateOf(Shuffler.interval(app))
        private set
    var widgetSource by mutableStateOf(Shuffler.source(app))
        private set

    private var fittedFor: String? = null

    init {
        viewModelScope.launch {
            Library.load(ctx)
            Library.ensureCollection(ctx) // All is always there
            // pages made before captions on pages: redraw them once (with their pieces' captions, without the date)
            val prefs = ctx.getSharedPreferences("hints", android.content.Context.MODE_PRIVATE)
            if (!prefs.getBoolean("pages_v2", false)) {
                prefs.edit().putBoolean("pages_v2", true).apply()
                launch { Library.state.value.stickers.filter { it.isGroup }.forEach { runCatching { redrawGroup(it.id) } } }
            }
            // films marked seen when that was a WATCHED stamp: redraw them once with the punched hole
            if (!prefs.getBoolean("punch_v1", false)) {
                prefs.edit().putBoolean("punch_v1", true).apply()
                launch { Library.state.value.stickers.filter { it.isLink && it.watched > 0 }.forEach { runCatching { redrawLink(it.id) } } }
            }
            var warmed = false
            Library.state.collectLatest { d ->
                data = d
                syncImages()
                booting = false
                if (!warmed) { warmed = true; prewarm() }
            }
        }
        viewModelScope.launch { com.stickerbook.app.tickets.Together.redrawn.collect { id -> Library.state.value.stickers.find { it.id == id }?.let { showAgain(it) } } } // a film watched in Tonight
        viewModelScope.launch { StickerMaker.prepare(ctx) }
        viewModelScope.launch(Dispatchers.Default) { delay(2500); runCatching { Tagger.backfill(ctx) } }
        viewModelScope.launch {
            delay(3000); Library.load(ctx)
            runCatching { packs() }
            runCatching { retryPosters() }
        }
    }

    /** Worked out once per change: it's asked for on every finger movement. */
    val currentStickers: List<Sticker> by derivedStateOf { data.inCurrent() }

    // ---------- loading fast: pictures, outlines and layouts are kept between collections ----------
    // Switching collections used to throw all of it away and redo it one sticker at a time. Now a sticker that's in
    // several collections is read once, pictures load side by side, and a board you've seen before comes straight back.
    /** Pictures in the order they were last used, so the least used go first when memory is tight. */
    private val lastUsed = LinkedHashMap<String, Boolean>(64, 0.75f, true)
    /** Most of the app's memory a cache of pictures may take (a sticker is about 0.5 MB). */
    private val imageBudget = Runtime.getRuntime().maxMemory() / 4
    /** collection id -> (what decided the layout, where everything went) */
    private val layoutCache = HashMap<String, Pair<String, Map<String, Offset>>>()

    /** Reads the pictures that aren't loaded yet, all at once rather than one after another. */
    private suspend fun loadImages(list: List<Sticker>) {
        val missing = list.filter { images[it.id] == null }
        if (missing.isNotEmpty()) {
            val read = kotlinx.coroutines.coroutineScope {
                missing.map { s -> async(Dispatchers.IO) { BitmapFactory.decodeFile(Library.smallFile(ctx, s.id).path)?.let { s.id to it.asImageBitmap() } } }.awaitAll()
            }.filterNotNull()
            images.putAll(read)
        }
        list.forEach { lastUsed[it.id] = true }
    }

    /** Keeps the picture cache under budget, letting go of what's least used and not on the board now. */
    private fun trimImages() {
        val keep = data.inCurrent().map { it.id }.toSet()
        var bytes = images.values.sumOf { it.width.toLong() * it.height * 4 }
        if (bytes <= imageBudget) return
        for (id in lastUsed.keys.toList()) {
            if (bytes <= imageBudget * 0.8) break
            if (id in keep) continue
            images.remove(id)?.let { bytes -= it.width.toLong() * it.height * 4 }
            lastUsed.remove(id)
        }
    }

    /** How big a sticker is in a collection: favourites 1.6×, pages more with each piece. */
    private fun kIn(s: Sticker, favs: Set<String>) = max(if (s.id in favs) 1.6f else 1f, if (s.isGroup) min(2.2f, 0.8f + 0.4f * s.parts.size) else 1f)

    /** Measures the outlines that are missing (or at the wrong size), side by side. */
    private suspend fun measure(list: List<Sticker>, favs: Set<String>) {
        val todo = list.filter { s -> images[s.id] != null && (shapes[s.id] == null || shapeK[s.id] != kIn(s, favs)) }
        if (todo.isEmpty()) return
        val done = kotlinx.coroutines.coroutineScope {
            todo.map { s -> async(Dispatchers.Default) { val k = kIn(s, favs); val img = images[s.id] ?: return@async null; Triple(s.id, Packer.shapeOf(img.asAndroidBitmap(), s.ar, s.r, k), k) } }.awaitAll()
        }.filterNotNull()
        for ((id, sh, k) in done) { shapes[id] = sh; shapeK[id] = k }
    }

    private fun sigOf(col: Collection?, list: List<Sticker>, favs: Set<String>, drag: String?): String = buildString {
        val manual = col?.manual == true
        append(col?.id).append('|').append(favs.sorted().joinToString(",")).append('|').append(manual).append('|').append(drag)
        for (s in list) append('|').append(s.id).append(':').append(s.ar).append(':').append(s.r).append(':').append(shapeK[s.id])
        if (manual) col!!.pos.entries.sortedBy { it.key }.forEach { (k, v) -> append('|').append(k).append('@').append(v.x).append(',').append(v.y) }
    }

    private suspend fun syncImages() {
        loadImages(data.inCurrent())
        relayout()
        trimImages()
    }

    /**
     * After opening, quietly gets every other collection ready (pictures, outlines, layout), so switching to any of
     * them is instant. Stops early if memory runs short.
     */
    private var prewarmJob: Job? = null
    private fun prewarm() {
        prewarmJob?.cancel()
        prewarmJob = viewModelScope.launch {
            delay(600) // after the board you're looking at has settled
            for (c in data.collections.sortedBy { if (it.isAll) Long.MIN_VALUE else -it.t }) {
                if (c.id == data.current?.id || c.id in layoutCache) continue
                val list = data.inCol(c.id)
                val bytes = images.values.sumOf { it.width.toLong() * it.height * 4 }
                if (bytes + list.count { images[it.id] == null } * 700_000L > imageBudget) break
                loadImages(list)
                val favs = list.filter { it.fav }.map { it.id }.toSet()
                measure(list, favs)
                val ready = list.filter { shapes[it.id] != null }.sortedBy { if (it.id in favs) 0 else 1 }
                val sig = sigOf(c, ready, favs, null)
                val fixed = if (c.manual) c.pos.mapValues { Offset(it.value.x, it.value.y) } else emptyMap()
                val placed = withContext(Dispatchers.Default) { Packer.layout(ready.map { it.id to shapes[it.id]!! }, fixed) }
                layoutCache[c.id] = sig to placed
            }
        }
    }

    private var layoutSig: String? = null
    private var refit = false

    private suspend fun relayout() {
        heroes = computeHeroes()
        // the hero and scrapbook pages are bigger, so their outlines are measured at their size
        measure(data.inCurrent(), heroes)
        val all = data.inCurrent().filter { shapes[it.id] != null }
        val list = all.sortedBy { if (it.id in heroes) 0 else 1 } // favourites go in the middle first
        val col = data.current
        val manual = col?.manual == true
        // nothing that decides where stickers go has changed (a caption, a note on the back, a tag…): keep the layout as it is
        val sig = sigOf(col, list, heroes, dragging)
        if (sig == layoutSig && list.all { it.id in positions }) return
        // by hand: everything stays where you put it; only stickers without a spot yet get packed in around them
        val fixed = if (manual) col!!.pos.mapValues { Offset(it.value.x, it.value.y) } + (dragging?.let { d -> positions[d]?.let { mapOf(d to it) } } ?: emptyMap()) else emptyMap()
        // a board seen before (or got ready in the background) comes straight back
        val cached = col?.let { layoutCache[it.id] }?.takeIf { it.first == sig }?.second
        val placed = cached ?: withContext(Dispatchers.Default) { Packer.layout(list.map { it.id to shapes[it.id]!! }, fixed) }
        if (col != null && dragging == null) layoutCache[col.id] = sig to placed
        if (manual && col != null) {
            val newSpots = placed.filterKeys { it !in col.pos }
            if (newSpots.isNotEmpty()) {
                var z = (col.pos.values.maxOfOrNull { it.z } ?: 0)
                val add = newSpots.mapValues { Spot(it.value.x, it.value.y, ++z) }
                Library.update(ctx) { d -> d.copy(collections = d.collections.map { if (it.id == col.id) it.copy(pos = it.pos + add) else it }) }
            }
        }
        planIntro(placed.keys)
        val before = positions.toMap()
        (positions.keys - placed.keys).forEach { positions.remove(it) }
        positions.putAll(placed)
        layoutSig = sig // only now: a layout cut off half way by the next change must be done again
        val cid = data.current?.id
        val newOnes = placed.keys - before.keys
        if (cid != null && fittedFor != cid && screen != Size.Zero) { fittedFor = cid; fitAll(animate = false) }
        else if (refit || newOnes.any { it in fresh } || overflowing()) fitAll(animate = true)
        refit = false
    }

    // ---------- view ----------
    private fun defZ(): Float = if (screen == Size.Zero) 1f else (min(screen.width, screen.height) * 0.3f / (Packer.BASE * density)).coerceIn(0.15f, 1f)

    fun onScreen(size: Size, density: Float) {
        val first = screen == Size.Zero
        screen = size; this.density = density
        if (first) {
            view = View(size.width / 2, size.height / 2, defZ())
            if (positions.isNotEmpty()) { fittedFor = data.current?.id; fitAll(false) }
        }
    }

    private fun bounds(only: Set<String>? = null): FloatArray? {
        var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        var n = 0
        for (s in data.inCurrent()) {
            if (only != null && s.id !in only) continue
            val p = positions[s.id] ?: continue
            val w = Packer.widthOf(s.ar) * sizeK(s); val h = w * s.ar
            x0 = min(x0, p.x - w / 2); x1 = max(x1, p.x + w / 2); y0 = min(y0, p.y - h / 2); y1 = max(y1, p.y + h / 2); n++
        }
        return if (n == 0) null else floatArrayOf(x0, y0, x1, y1)
    }

    private fun overflowing(): Boolean {
        val b = bounds() ?: return false
        val v = view; val k = density * v.z
        return v.x + b[0] * k < 0 || v.y + b[1] * k < 0 || v.x + b[2] * k > screen.width || v.y + b[3] * k > screen.height
    }

    private var viewJob: Job? = null
    fun fitAll(animate: Boolean = true, only: Set<String>? = null) {
        if (screen == Size.Zero) return
        val b = bounds(only)
        val target = if (b == null) View(screen.width / 2, screen.height / 2, defZ()) else {
            val bw = (b[2] - b[0]) * density; val bh = (b[3] - b[1]) * density
            val z = min(min((screen.width - 40 * density) / bw, (screen.height - 180 * density) / bh), defZ()).coerceIn(0.08f, 3f)
            View(screen.width / 2 - (b[0] + b[2]) / 2 * density * z, screen.height / 2 - (b[1] + b[3]) / 2 * density * z, z)
        }
        viewJob?.cancel()
        if (!animate) { view = target; return }
        // one step per frame the screen draws (60, 90 or 120 Hz), timed by the clock so a dropped frame doesn't slow it
        viewJob = viewModelScope.launch(androidx.compose.ui.platform.AndroidUiDispatcher.Main) {
            val from = view
            var start = -1L; val dur = 380_000_000f
            while (true) {
                val now = androidx.compose.runtime.withFrameNanos { it }
                if (start < 0) start = now
                val t = ((now - start) / dur).coerceAtMost(1f); val e = 1 - (1 - t) * (1 - t) * (1 - t)
                view = View(from.x + (target.x - from.x) * e, from.y + (target.y - from.y) * e, from.z + (target.z - from.z) * e)
                if (t >= 1f) break
            }
        }
    }

    private var gFz = 1f
    private var gRaw = 1f
    fun gestureStart() { viewJob?.cancel(); gFz = fitZ(); gRaw = view.z }
    fun gestureEnd() {
        if (tlCue) { tlCue = false; openTimeline(); return }
        if (view.z < gFz * 0.95f || view.z < min(0.08f, gFz * 0.3f)) fitAll(true)
    }

    fun gesture(centroid: Offset, pan: Offset, zoom: Float) {
        viewJob?.cancel()
        // a touchscreen can report a zero or wild span when two fingers meet: ignore it instead of jumping or sticking
        if (!zoom.isFinite() || zoom <= 0f || !pan.x.isFinite() || !pan.y.isFinite()) return
        val v = view
        val floor = min(0.08f, gFz * 0.3f)
        // past the floor the board gives a little more and resists (rubber band) instead of stopping dead;
        // how far past is capped, so pinching back responds at once
        gRaw = (gRaw * zoom.coerceIn(0.5f, 2f)).coerceIn(floor * 0.3f, 6f)
        val nz = if (gRaw >= floor) gRaw else floor * (0.82f + 0.18f * kotlin.math.sqrt(gRaw / floor))
        // only a deliberate pinch well past the whole board opens the timeline
        val cue = nz < gFz * 0.45f && currentStickers.isNotEmpty()
        if (cue && !tlCue) buzz(Buzz.Tick)
        tlCue = cue
        val f = nz / v.z
        view = View(centroid.x - (centroid.x - v.x) * f + pan.x, centroid.y - (centroid.y - v.y) * f + pan.y, nz)
    }

    // ---------- adding ----------
    /** the photo being looked at for a date */
    var reading by mutableStateOf<Task?>(null)
        private set
    /** One photo: a date on it is worth asking about. */
    fun receive(uri: Uri) {
        val look = Task("reading", uri, "").apply { label = "Reading"; progress = .3f }
        reading = look
        viewModelScope.launch {
            val seen = withTimeoutOrNull(6000) {
                runCatching {
                    val b = withContext(Dispatchers.IO) { StickerMaker.decode(ctx, uri) }
                    Reader.find(b, LocalDateTime.now())?.let { (f, lines) -> Shared(uri, null, b.asImageBitmap(), f.marks.mapNotNull { m -> lines[m.line].box(m.from, m.to)?.let { Glow(it, m.kind, pale(b, it)) } }, f) }
                }.getOrNull()
            }
            if (seen == null) add(listOf(uri)) else show(seen)
            if (reading == look) reading = null
        }
    }
    private fun pale(b: Bitmap, r: android.graphics.RectF): Boolean {
        var sum = 0L; var n = 0
        for (i in 0 until 12) for (k in 0 until 5) {
            val c = b.getPixel(((r.left + r.width() * (i + .5f) / 12) * b.width).toInt().coerceIn(0, b.width - 1), ((r.top + r.height() * (k + .5f) / 5) * b.height).toInt().coerceIn(0, b.height - 1))
            sum += (android.graphics.Color.red(c) * 3 + android.graphics.Color.green(c) * 6 + android.graphics.Color.blue(c)) / 10; n++
        }
        return sum / n > 120
    }

    // ---------- something with a date, waiting for a yes ----------
    var shared by mutableStateOf<Shared?>(null)
        private set
    private fun show(s: Shared) { justKeep(); shared = s; buzz(Buzz.Confirm) }

    /** Words from another app that aren't a link: a note, and with a date in them also a task. */
    fun receiveWords(text: String) {
        val f = Finder.text(text, LocalDateTime.now())
        if (f == null) { note(text, null, Library.newId()); return }
        viewModelScope.launch {
            val lines = text.lines()
            val glows = f.marks.map { lines[it.line].substring(it.from, it.to) to if (it.kind == Kind.WHEN) 0xFFFFC21F.toInt() else 0xFF9AD6BC.toInt() }
            val b = withContext(Dispatchers.Default) { NoteArt.bitmap(ctx, Sticker("shared", "", 1f, 0f, 0L, kind = "note", md = text.trim()), 1.6f, glows) }
            show(Shared(null, text, b.asImageBitmap(), emptyList(), f))
        }
    }
    private fun note(text: String, plan: Plan?, id: String) {
        viewModelScope.launch {
            val cid = Library.ensureCollection(ctx)
            var s = Sticker(id, cid, 1f, ((Math.random() * 6 - 3) * 10).roundToInt() / 10f, System.currentTimeMillis(), kind = "note", md = text.trim(), cols = Library.colsFor(cid))
            if (plan != null) s = Dated.label(s, plan)
            withContext(Dispatchers.IO) { NoteArt.save(ctx, s) }
            fresh += s.id
            Library.update(ctx) { d -> d.copy(stickers = d.stickers + s) }
            Shuffler.libraryChanged(ctx)
        }
    }

    /** Without its date, as if none had been found. */
    fun justKeep() { val s = shared ?: return; shared = null; if (s.uri != null) add(listOf(s.uri)) else note(s.words!!, null, Library.newId()) }

    /** On the moodboard with its label, and in Tasks. */
    fun keep(plan: Plan) {
        val s = shared ?: return; shared = null; val id = Library.newId()
        com.stickerbook.app.todo.TodoClock.scope.launch { // the task first, and not tied to this screen
            com.stickerbook.app.todo.TodoStore.update(ctx) { it + Dated.task(plan, id, java.time.LocalDate.now()) }
            com.stickerbook.app.todo.TodoWidget.refreshAll(ctx)
        }
        if (s.uri != null) add(listOf(s.uri), plan, id) else note(s.words!!, plan, id)
        showToast("Also in Tasks", null)
    }

    fun add(uris: List<Uri>, plan: Plan? = null, id: String? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val cid = Library.ensureCollection(ctx)
            for (u in uris) {
                val t = Task(id ?: Library.newId(), u, cid, plan)
                queue += t; flights += t
                launch(Dispatchers.IO) {
                    runCatching {
                        val b = StickerMaker.decode(ctx, u)
                        val k = 160f / max(b.width, b.height)
                        t.thumb = Bitmap.createScaledBitmap(b, max(1, (b.width * k).toInt()), max(1, (b.height * k).toInt()), true).asImageBitmap()
                        val k2 = min(1f, 900f / max(b.width, b.height))
                        t.preview = Bitmap.createScaledBitmap(b, max(1, (b.width * k2).toInt()), max(1, (b.height * k2).toInt()), true).asImageBitmap()
                    }
                }
            }
            pump()
        }
    }

    fun flightDone(t: Task) { flights.remove(t) }

    private var pumping = false
    private suspend fun pump() {
        if (pumping) return
        pumping = true
        while (queue.isNotEmpty()) {
            val t = queue.removeAt(0)
            current = t
            try {
                val s = StickerMaker.make(ctx, t.uri, t.collection, t.id, t.plan != null) { p, label -> t.progress = p; t.label = label }.let { it.copy(cols = Library.colsFor(t.collection)) }.let { x -> t.plan?.let { Dated.label(x, it) } ?: x }
                // let the fly-in finish before the sticker lands
                var waited = 0
                while (flights.contains(t) && waited < 4000) { delay(50); waited += 50 }
                flights.remove(t)
                fresh += s.id
                Library.update(ctx) { d -> d.copy(stickers = d.stickers + s) }
                Shuffler.libraryChanged(ctx)
            } catch (e: Exception) {
                flights.remove(t)
                buzz(Buzz.Reject)
                showToast("That photo couldn’t be turned into a sticker", null)
            }
            current = null
        }
        pumping = false
    }

    /** Counts the days on the labels; looked at again whenever the board is opened. */
    var today by mutableStateOf(java.time.LocalDate.now())

    // ---------- sticker card ----------
    fun openCard(id: String, origin: Offset) { cardOrigin = origin; cardId = id }
    /** From its ticket: the film's card, on whatever board it can be found. */
    fun showFilm(id: String) {
        skipIntro()
        viewModelScope.launch {
            Library.load(ctx)
            if (data.stickers.none { it.id == id }) return@launch
            closeSearch(); timeline = false; groupBack = null
            if (!data.hideFilms && data.inCurrent().none { it.id == id }) switchTo(com.stickerbook.app.data.ALL)
            openCard(id, Offset(screen.width / 2f, screen.height / 2f))
        }
    }
    fun closeCard() {
        val g = groupBack
        groupBack = null
        if (g != null && cardId != g && data.stickers.any { it.id == g }) { cardId = g; return }
        cardId = null
    }
    /** A piece tapped on a scrapbook page: lift it off and open its own card. */
    fun openPiece(page: String, piece: String, origin: Offset) { groupBack = page; cardOrigin = origin; cardId = piece }
    private var groupBack: String? = null
    /** The page whose piece's card is open, if any. */
    val openedFromPage: String? get() = groupBack

    /** In All it's deleted everywhere; in your own collections it only comes off that one. */
    val removesOnly: Boolean get() = data.current?.isAll == false

    /**
     * Delete in All: gone from every collection. Elsewhere: it only leaves this collection (it stays in All).
     * fromPage: it was opened from a scrapbook page, so it only comes off that page.
     */
    fun delete(id: String, restore: Sticker? = null, fromPage: String? = null) {
        val s0 = data.stickers.find { it.id == id } ?: return
        if (fromPage != null) { removePiece(s0, fromPage); return }
        val s = restore ?: s0
        finalizeDelete()
        pendingDelete = s
        val cur = data.current
        val onlyHere = cur != null && !cur.isAll && s.cols.any { it != cur.id && !it.startsWith("g:") }
        // peel it off where it sits
        val img = images[id]; val pos = positions[id]
        if (img != null && pos != null) {
            val v = view; val k = density * v.z; val w = Packer.widthOf(s.ar) * sizeK(s)
            peels += Peel(id + System.nanoTime(), img, Offset(v.x + pos.x * k, v.y + pos.y * k), w * k, w * s.ar * k, s.r)
        }
        viewModelScope.launch {
            Library.update(ctx) { d ->
                if (cur == null || cur.isAll) d.copy(stickers = d.stickers.filter { it.id != id })
                else d.copy(stickers = d.stickers.mapNotNull { if (it.id != id) it else it.copy(cols = it.cols - cur.id).takeIf { x -> x.cols.isNotEmpty() } })
            }
            images.remove(id); shapes.remove(id)
            Shuffler.libraryChanged(ctx)
        }
        val what = if (s.isNote) "Note" else if (s.isLink) "Link" else if (s.isGroup) "Page" else "Sticker"
        showToast(if (onlyHere) "$what removed from ${cur!!.name}" else "$what removed") {
            val g = pendingDelete ?: return@showToast
            pendingDelete = null
            fresh += g.id
            viewModelScope.launch {
                if (g.isNote) withContext(Dispatchers.IO) { NoteArt.save(ctx, g) }
                Library.update(ctx) { d -> if (d.stickers.any { it.id == g.id }) d.copy(stickers = d.stickers.map { if (it.id == g.id) g else it }) else d.copy(stickers = d.stickers + g) }
                Shuffler.libraryChanged(ctx)
            }
        }
    }

    /** Undo time is over: tidy up, and delete the pictures of anything that's now on no collection at all. */
    private fun finalizeDelete() {
        val g = pendingDelete ?: return
        pendingDelete = null
        viewModelScope.launch {
            if (Library.state.value.stickers.none { it.id == g.id }) withContext(Dispatchers.IO) { Library.deleteFiles(ctx, g.id) }
            tidyUp()
        }
    }

    /** Library.tidy, then delete files of what went away and redraw pages that lost a piece. */
    private suspend fun tidyUp() {
        val before = Library.state.value.stickers.filter { it.isGroup }.associate { it.id to it.parts }
        var gone: Set<String> = emptySet()
        Library.update(ctx) { d -> val (n, g) = Library.tidy(d); gone = g; n }
        // a sticker deleted for good is not on the phone any more at all
        val present = Library.state.value.stickers.map { it.id }.toSet()
        withContext(Dispatchers.IO) { gone.filter { it !in present }.forEach { Library.deleteFiles(ctx, it) } }
        val now = Library.state.value.stickers.filter { it.isGroup }
        for (g in now) { val b = before[g.id]; if (b != null && b != g.parts) { if (g.parts.size <= 1) unmerge(g.id) else redrawGroup(g.id) } }
        Shuffler.libraryChanged(ctx)
    }

    fun shareIntent(id: String): Intent {
        data.stickers.find { it.id == id }?.takeIf { it.isLink }?.let { l ->
            val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, l.url); putExtra(Intent.EXTRA_SUBJECT, l.title) }
            return Intent.createChooser(send, "Share link")
        }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", Library.fullFile(ctx, id))
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Share sticker")
    }

    /** Opens a link in the app that handles it (YouTube, Maps, Spotify…) or the browser. */
    fun openIntent(id: String): Intent? = data.stickers.find { it.id == id }?.takeIf { it.isLink }?.let {
        Intent(Intent.ACTION_VIEW, Uri.parse(it.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun download(id: String) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val name = data.stickers.find { it.id == id }.let { if (it?.isNote == true) "Note" else if (it?.isLink == true) "Link" else data.current?.name ?: "Sticker" }.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { "Sticker" } +
                        " " + System.currentTimeMillis() % 100000 + ".png"
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, name)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Stickerbook")
                    }
                    val r = ctx.contentResolver
                    val uri = r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("no uri")
                    r.openOutputStream(uri)!!.use { out -> Library.fullFile(ctx, id).inputStream().use { it.copyTo(out) } }
                }.isSuccess
            }
            showToast(if (ok) "Saved to Pictures › Stickerbook" else "Couldn’t save that sticker", null)
        }
    }

    fun showToast(text: String, undo: (() -> Unit)?) {
        toastJob?.cancel()
        if (undo == null && toast?.undo != null) finalizeDelete()
        toast = Toast(text, undo)
        toastJob = viewModelScope.launch {
            delay(if (undo != null) 6000 else 3000)
            toast = null
            if (undo != null) finalizeDelete()
        }
    }
    fun dismissToast() { toast = null }

    // ---------- peel / paste effects ----------
    val peels = mutableStateListOf<Peel>()
    fun peelDone(p: Peel) { peels.remove(p) }
    fun pasteDone(id: String) { fresh.remove(id) }

    // ---------- notes on the back, tags ----------
    fun setBackNote(id: String, text: String) {
        val t = text.trimEnd()
        if (data.stickers.find { it.id == id }?.note == t) return
        viewModelScope.launch { Library.edit(ctx, id) { it.copy(note = t) } }
    }
    fun removeTag(id: String, tag: String) {
        viewModelScope.launch { Library.edit(ctx, id) { it.copy(tags = (it.tags ?: emptyList()) - tag) } }
    }
    fun addTag(id: String, tag: String) {
        val t = tag.trim().replace(Regex("\\s+"), " ").take(30)
        if (t.isEmpty()) return
        viewModelScope.launch { Library.edit(ctx, id) { s -> val l = s.tags ?: emptyList(); if (l.any { it.equals(t, true) }) s else s.copy(tags = l + t) } }
    }

    // ---------- note stickers ----------
    /** A note being written that isn't on the board yet. */
    var draft by mutableStateOf<Sticker?>(null)
        private set
    private val noteBefore = HashMap<String, String>()

    fun noteFor(id: String?): Sticker? = if (id == null) null else if (draft?.id == id) draft else data.stickers.find { it.id == id }

    fun newNote(origin: Offset) {
        val last = data.stickers.filter { it.isNote }.maxByOrNull { it.t }
        var col: Int
        do { col = (Math.random() * NoteArt.COLORS.size).toInt() } while (last != null && col == last.col && NoteArt.COLORS.size > 1)
        val tilt = ((Math.random() * 8 - 4) * 10).roundToInt() / 10f
        draft = Sticker(Library.newId(), data.current?.id ?: "", 1f, tilt, System.currentTimeMillis(), kind = "note", col = col)
        cardOrigin = origin; cardId = draft!!.id
    }

    fun noteOpened(id: String) { noteFor(id)?.let { if (draft?.id != id) noteBefore[id] = it.md } }

    /** Saves as you type (existing notes only; a draft waits for the card to close). */
    fun typeNote(id: String, md: String) {
        val d = draft
        if (d != null && d.id == id) { draft = d.copy(md = md); return }
        if (md.isBlank()) return
        viewModelScope.launch { Library.edit(ctx, id) { it.copy(md = md.trimEnd()) } }
    }

    fun toggleTask(id: String, line: Int) {
        val n = noteFor(id) ?: return
        val md = Md.toggle(n.md, line)
        val d = draft
        if (d != null && d.id == id) { draft = d.copy(md = md); return }
        viewModelScope.launch { Library.edit(ctx, id) { it.copy(md = md) }; redrawNote(id) }
    }

    private suspend fun redrawNote(id: String) {
        val s = Library.state.value.stickers.find { it.id == id } ?: return
        withContext(Dispatchers.IO) { NoteArt.save(ctx, s) }
        val bmp = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(Library.smallFile(ctx, id).path) } ?: return
        images[id] = bmp.asImageBitmap()
        shapes.remove(id); shapeK.remove(id)
        for (g in s.cols) if (g.startsWith("g:")) redrawGroup(g.removePrefix("g:"))
        relayout()
        Shuffler.libraryChanged(ctx)
    }

    /** The note card closed: a new note lands on the board, an emptied note peels off, an edited one is redrawn. */
    fun finishNote(id: String, mdIn: String) {
        val md = mdIn.trimEnd()
        val d = draft
        if (d != null && d.id == id) {
            draft = null
            if (md.isBlank()) return
            viewModelScope.launch {
                val cid = Library.ensureCollection(ctx)
                val s = d.copy(md = md, collection = cid, cols = Library.colsFor(cid), t = System.currentTimeMillis())
                withContext(Dispatchers.IO) { NoteArt.save(ctx, s) }
                fresh += s.id
                Library.update(ctx) { x -> x.copy(stickers = x.stickers + s) }
                Shuffler.libraryChanged(ctx)
            }
            return
        }
        val before = noteBefore.remove(id)
        val s = data.stickers.find { it.id == id } ?: return
        if (md.isBlank()) { delete(id, restore = s.copy(md = before ?: s.md)); return }
        viewModelScope.launch {
            Library.edit(ctx, id) { it.copy(md = md) }
            if (md != before) redrawNote(id)
        }
    }

    // ---------- search: tags, notes, the backs of stickers, collection names ----------
    var query by mutableStateOf("")
        private set
    var searching by mutableStateOf(false)
    private var searchFit: Job? = null

    private fun words(q: String = query) = Md.plain(q).split(Regex("\\s+")).filter { it.isNotEmpty() }
    private fun textOf(s: Sticker): String = if (s.isGroup) s.parts.mapNotNull { id -> data.stickers.find { it.id == id } }.joinToString(" ") { textOf(it) } + " " + Md.plain(s.note) else Md.plain(s.md + " " + s.note + " " + s.caption + " " + (s.tags ?: emptyList()).joinToString(" ") + " " + s.title + " " + s.place + " " + s.desc + " " + s.site + " " + s.url + filmWords(s))
    /** Films answer to "seen" / "watched" or "to watch" / "unwatched" in search. */
    private fun filmWords(s: Sticker): String = if (s.ltype != "Movie") "" else if (s.watched > 0) " seen watched" else " to watch unwatched unseen"
    private fun hit(s: Sticker, w: List<String>): Boolean { val t = textOf(s); return w.all { t.contains(it) } }

    /** Type filter chips: Photos, Notes, Videos, Articles, Products, Places, Music, Links. */
    var typeFilter by mutableStateOf<String?>(null)
    fun typeKey(s: Sticker): String = when {
        s.isGroup -> "Pages"
        s.isNote -> "Notes"
        s.isLink -> when (s.ltype) { "Movie" -> "Movies"; "Video" -> "Videos"; "Article" -> "Articles"; "Product" -> "Products"; "Place" -> "Places"; "Music" -> "Music"; else -> "Links" }
        else -> "Photos"
    }
    private val chipOrder = listOf("Photos", "Notes", "Pages", "Movies", "Videos", "Articles", "Products", "Places", "Music", "Links")
    /** The kinds in this collection, with how many of each (only worth showing when there's more than one kind);
     *  with films, two more right after Movies: Seen and To watch. */
    fun typeChips(): List<Pair<String, Int>> {
        val list = data.inCurrent()
        val n = list.groupingBy { typeKey(it) }.eachCount()
        val films = list.filter { it.ltype == "Movie" }
        val kinds = if (n.size < 2) emptyList() else chipOrder.filter { it in n }.map { it to n[it]!! }
        if (films.isEmpty()) return kinds
        val seen = films.count { it.watched > 0 }
        val film = listOf("Seen" to seen, "To watch" to films.size - seen).filter { it.second > 0 }
        val at = kinds.indexOfFirst { it.first == "Movies" }
        return if (at < 0) kinds + film else kinds.take(at + 1) + film + kinds.drop(at + 1)
    }
    private fun passes(s: Sticker, f: String?): Boolean = when (f) {
        null -> true
        "Seen" -> s.ltype == "Movie" && s.watched > 0
        "To watch" -> s.ltype == "Movie" && s.watched == 0L
        else -> typeKey(s) == f
    }
    fun pickType(t: String?) {
        typeFilter = if (typeFilter == t) null else t

    }

    /** null when not searching, else the ids that match in this collection. */
    fun matches(): Set<String>? {
        val w = words(); val f = typeFilter
        if (w.isEmpty() && f == null) return null
        return data.inCurrent().filter { passes(it, f) && (w.isEmpty() || hit(it, w)) }.map { it.id }.toSet()
    }

    /** Other collections whose name or stickers match. */
    fun otherHits(): List<Pair<Collection, Int>> {
        val w = words(); if (w.isEmpty()) return emptyList()
        val cur = data.current?.id
        return data.collections.sortedBy { it.t }.filter { it.id != cur }.mapNotNull { c ->
            val n = data.stickers.count { c.id in it.cols && data.shows(it) && hit(it, w) }
            val named = w.all { Md.plain(c.name).contains(it) }
            if (n > 0 || named) c to n else null
        }
    }

    fun search(q: String) {
        val moved = q.trim() != query.trim()
        query = q
        if (!moved) return
    }

    /** What a search result is called: its caption, a link's title, a note's first line, a page's size, or its tags. */
    fun labelOf(s: Sticker): String = when {
        s.caption.isNotBlank() -> Md.plain(s.caption).trim()
        (s.isLink || s.day.isNotEmpty()) && s.title.isNotBlank() -> s.title.trim()
        s.isNote -> Md.plain(s.md).lines().firstOrNull { it.isNotBlank() }?.trim() ?: "Note"
        s.isGroup -> "Page of ${s.parts.size}"
        !s.tags.isNullOrEmpty() -> s.tags.take(3).joinToString(", ").replaceFirstChar { it.uppercase() }
        else -> "Photo"
    }
    /** Search results in this collection, newest first. */
    fun results(): List<Sticker> {
        val m = matches() ?: return emptyList()
        return data.inCurrent().filter { it.id in m }.sortedByDescending { it.t }
    }
    /** The collections a sticker is in (not All), for the result's second line. */
    fun whereIs(s: Sticker): String = data.collections.filter { !it.isAll && it.id in s.cols }.joinToString(", ") { it.name }

    /** Search lives only in its card: closing it, for any reason, leaves the board as it was. */
    fun closeSearch() { searching = false; query = ""; typeFilter = null }

    fun openCollectionFromSearch(id: String) {
        closeSearch()
        switchTo(id)
    }

    // ---------- links, Raindrop-style ----------
    class Snap(
        val id: String, val url: String, val needTitle: Boolean, val needCover: Boolean, val needPoster: Boolean = false, val again: Boolean = false,
        val product: Boolean = false, val needPhoto: Boolean = false, val needPrice: Boolean = false,
        /** The name it had when the page was asked for: another one by now was typed by hand, and stays. */
        val named: String? = null,
    )
    /** Pages waiting to be opened in the hidden browser (one at a time). */
    val snaps = mutableStateListOf<Snap>()
    var linkSheet by mutableStateOf(false)

    fun addLink(text: String?) {
        val url = LinkMeta.parseUrl(text)
        if (url == null) { buzz(Buzz.Reject); showToast("That doesn't look like a link", null); return }
        linkSheet = false
        viewModelScope.launch {
            val cid = Library.ensureCollection(ctx)
            val type = LinkMeta.typeOf(url, null)
            val site = LinkMeta.siteName(url, null)
            val tilt = ((Math.random() * 6 - 3) * 10).roundToInt() / 10f
            val s = Sticker(
                Library.newId(), cid, LinkArt.arFor(type), tilt, System.currentTimeMillis(), kind = "link", cols = Library.colsFor(cid),
                url = url, title = (if (type == "Product") Shop.nameInShare(text)?.take(140) else null) ?: LinkMeta.guessTitle(url), site = site, ltype = type, tags = linkTags(type, site),
            )
            withContext(Dispatchers.IO) { LinkArt.save(ctx, s) }
            if (data.shows(s)) fresh += s.id else showToast("Saved in Tickets. Movies are hidden here", null)
            Library.update(ctx) { d -> d.copy(stickers = d.stickers + s) }
            Shuffler.libraryChanged(ctx)
            enrich(s)
        }
    }

    private fun linkTags(type: String, site: String) = listOfNotNull(type.takeIf { it != "Link" }, site.ifBlank { null }).distinct()

    /** Reads the page and fills in the card: real title, description, cover and icon; for a product its photo and price. */
    private suspend fun enrich(s0: Sticker) {
        val m = LinkMeta.fetch(s0.url)
        val product = (m?.type ?: s0.ltype) == "Product"
        var gotCover = false
        if (m != null) {
            m.image?.let { LinkMeta.image(it) }?.let { b -> withContext(Dispatchers.IO) { if (product) LinkArt.saveProduct(ctx, s0.id, b) else LinkArt.saveCover(ctx, s0.id, b) }; gotCover = true }
            m.icon?.let { LinkMeta.image(it, 192) }?.takeIf { it.width >= 16 }?.let { b -> withContext(Dispatchers.IO) { LinkArt.saveIcon(ctx, s0.id, b) } }
            Library.edit(ctx, s0.id) { s ->
                val site = LinkMeta.siteName(s.url, m.site)
                s.copy(title = m.title?.take(140)?.takeIf { s.title == s0.title } ?: s.title, desc = m.desc?.take(240) ?: s.desc, site = site, ltype = m.type, ar = LinkArt.arFor(m.type),
                    price = s.price.ifEmpty { m.price ?: "" }, tags = ((s.tags ?: emptyList()) + linkTags(m.type, site)).distinct())
            }
            redrawLink(s0.id)
        }
        // a film site or shop that blocks plain downloads (IMDb, Amazon…): the hidden browser reads its poster, photo or price instead.
        // No screenshot for those: a picture of the page wouldn't look like a poster or a product.
        val movie = (m?.type ?: s0.ltype) == "Movie"
        val needTitle = m?.title == null; val named = Library.state.value.stickers.find { it.id == s0.id }?.title
        if (product) { if (needTitle || !gotCover || m?.price == null) snap(Snap(s0.id, s0.url, needTitle, needCover = false, product = true, needPhoto = !gotCover, needPrice = m?.price == null, named = named)) }
        else if (needTitle || !gotCover) snap(Snap(s0.id, s0.url, needTitle, needCover = !gotCover && !movie, needPoster = !gotCover && movie, named = named))
    }

    /** Queues a page for the hidden browser: what you just shared goes ahead of second tries. */
    private fun snap(job: Snap) {
        if (snaps.any { it.id == job.id }) return
        val at = if (job.again) -1 else snaps.indices.firstOrNull { it > 0 && snaps[it].again } ?: -1
        if (at < 0) snaps.add(job) else snaps.add(at, job)
    }

    /** Films whose poster never came (no network, a slow page, the app closed too soon): try again, a few each time. */
    private suspend fun retryPosters() {
        val missing = Library.state.value.stickers
            .filter { it.isLink && it.ltype == "Movie" && !LinkArt.coverFile(ctx, it.id).exists() && System.currentTimeMillis() - it.t > 60_000 }
            .sortedByDescending { it.t }.take(5)
        for (s in missing) {
            val b = LinkMeta.fetch(s.url)?.image?.let { LinkMeta.image(it) }
            if (b != null) {
                withContext(Dispatchers.IO) { LinkArt.saveCover(ctx, s.id, b) }
                redrawLink(s.id)
            } else snap(Snap(s.id, s.url, needTitle = false, needCover = false, needPoster = true, again = true))
        }
    }

    /** Products whose photo or price never came, and shop links from before there were packs: read the page again, keeping their name. */
    private suspend fun packAgain(list: List<Sticker>) {
        for (s in list) {
            val had = LinkArt.coverFile(ctx, s.id).exists()
            val m = LinkMeta.fetch(s.url)
            val photo = m?.image?.let { LinkMeta.image(it) }
            if (photo != null) withContext(Dispatchers.IO) { LinkArt.saveProduct(ctx, s.id, photo) }
            if (m?.price != null) Library.edit(ctx, s.id) { x -> x.copy(price = x.price.ifEmpty { m.price }) }
            if (photo != null || m?.price != null) redrawLink(s.id)
            val needPhoto = photo == null && !(had && LinkArt.cutFile(ctx, s.id).exists())
            val needPrice = m?.price == null && s.price.isEmpty()
            if (needPhoto || needPrice) snap(Snap(s.id, s.url, needTitle = false, needCover = false, again = true, product = true, needPhoto = needPhoto, needPrice = needPrice))
        }
    }

    /** Shop links saved as plain cards become packs, once. Until their page is read again they show the picture they had. */
    private suspend fun packOldLinks() {
        val old = Library.state.value.stickers.filter { it.isLink && it.ltype == "Product" }.sortedByDescending { it.t }
        for (s in old) {
            val cover = LinkArt.coverFile(ctx, s.id)
            withContext(Dispatchers.IO) { if (cover.exists()) BitmapFactory.decodeFile(cover.path)?.let { LinkArt.saveProduct(ctx, s.id, it) } }
            Library.edit(ctx, s.id) { x -> x.copy(ar = LinkArt.arFor("Product"), title = Shop.cleanTitle(x.title) ?: x.title, site = LinkMeta.siteName(x.url, x.site)) }
            redrawLink(s.id)
        }
    }

    /** After each start: packs that are still missing their photo or price. Only for a few days, so a shop that never tells isn't asked for ever. */
    private suspend fun packs() {
        val prefs = ctx.getSharedPreferences("hints", android.content.Context.MODE_PRIVATE)
        val since = prefs.getLong("packs_at", 0L); val now = System.currentTimeMillis()
        if (since == 0L) { packOldLinks(); prefs.edit().putLong("packs_at", now).apply() }
        val list = Library.state.value.stickers.filter { it.isLink && it.ltype == "Product" && now - it.t > 60_000 }.sortedByDescending { it.t }
        packAgain(if (since == 0L) list else list.filter { now - max(it.t, since) < 3 * 86_400_000L && (it.price.isEmpty() || !LinkArt.coverFile(ctx, it.id).exists()) }.take(5))
    }

    /** The hidden browser has looked at the page. */
    fun snapDone(job: Snap, seen: Seen?, shot: Bitmap?) {
        snaps.remove(job)
        viewModelScope.launch {
            val now = Library.state.value.stickers.find { it.id == job.id } ?: return@launch
            val page = seen?.page
            // a short link that turned out to lead to a film's or a product's page: it becomes a poster or a pack after all
            val film = page != null && !seen.poster.isNullOrBlank() && LinkMeta.isMovie(page) && now.ltype != "Movie"
            val sold = page != null && now.ltype == "Link" && (Shop.name(page) != null || (seen.product && seen.price != null))
            val byHand = job.named != null && now.title != job.named
            if (shot != null && !sold) withContext(Dispatchers.IO) { LinkArt.saveCover(ctx, job.id, shot) }
            if ((job.needPoster || film) && !seen?.poster.isNullOrBlank()) LinkMeta.image(LinkMeta.bigPoster(seen!!.poster!!))?.let { b ->
                withContext(Dispatchers.IO) { LinkArt.saveCover(ctx, job.id, b) }
                if (film) Library.edit(ctx, job.id) { s -> s.copy(ltype = "Movie", ar = LinkArt.arFor("Movie"), title = LinkMeta.cleanMovieTitle(s.title), tags = ((s.tags ?: emptyList()) + "Movie").distinct()) }
            }
            if ((job.product || sold) && seen != null) {
                if (job.needPhoto || sold) seen.photo?.let { LinkMeta.image(Shop.bigPhoto(it)) ?: LinkMeta.image(it) }?.let { b -> withContext(Dispatchers.IO) { LinkArt.saveProduct(ctx, job.id, b) } }
                Library.edit(ctx, job.id) { s ->
                    val site = if (sold) LinkMeta.siteName(seen.page, null) else s.site
                    s.copy(ltype = "Product", ar = LinkArt.arFor("Product"), site = site, price = s.price.ifEmpty { seen.price ?: "" },
                        title = (if ((job.needTitle || sold) && !byHand) seen.name ?: Shop.cleanTitle(seen.title) else null)?.take(140) ?: s.title, desc = s.desc.ifBlank { seen.desc?.take(240) ?: "" },
                        tags = if (sold) ((s.tags ?: emptyList()) + linkTags("Product", site)).distinct() else s.tags)
                }
            } else if (job.needTitle && !byHand && !seen?.title.isNullOrBlank()) Library.edit(ctx, job.id) { s -> s.copy(title = (if (s.ltype == "Movie") LinkMeta.cleanMovieTitle(seen!!.title!!) else seen!!.title!!).take(140), desc = if (s.desc.isBlank()) seen.desc?.take(240) ?: "" else s.desc) }
            redrawLink(job.id)
        }
    }

    /** Goes up when a link's sticker has been drawn again, so an open card shows the new one. */
    var linkVersion by mutableStateOf(0)
        private set

    private suspend fun redrawLink(id: String) {
        val s = Library.state.value.stickers.find { it.id == id } ?: return
        withContext(Dispatchers.IO) { LinkArt.save(ctx, s) }
        showAgain(s)
        Shuffler.libraryChanged(ctx)
    }

    /** The sticker's picture was drawn again: show the new one. */
    private suspend fun showAgain(s: Sticker) {
        val id = s.id
        val bmp = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(Library.smallFile(ctx, id).path) } ?: return
        images[id] = bmp.asImageBitmap()
        linkVersion++
        shapes.remove(id); shapeK.remove(id)
        for (g in s.cols) if (g.startsWith("g:")) redrawGroup(g.removePrefix("g:"))
        relayout()
    }

    fun setLinkTitle(id: String, t: String) {
        val v = t.trim().take(140)
        val s = data.stickers.find { it.id == id } ?: return
        if (v.isEmpty() || v == s.title) return
        viewModelScope.launch { Library.edit(ctx, id) { it.copy(title = v) }; redrawLink(id) }
    }

    /** A product's price typed by hand: the shop didn't say, or it has changed since. */
    fun setPrice(id: String, figures: String) {
        val s = data.stickers.find { it.id == id } ?: return
        val v = Shop.typed(s.price, figures)
        if (v == s.price) return
        viewModelScope.launch { Library.edit(ctx, id) { it.copy(price = v) }; redrawLink(id) }
    }

    // ---------- favourites (★ on a card): bigger, in the middle, with the rainbow. As many as you like; a favourite
    // is the sticker itself, so it's a favourite in every collection it's in ----------
    var heroes by mutableStateOf(emptySet<String>())
        private set
    fun isHero(id: String) = id in heroes
    private fun computeHeroes(): Set<String> = data.inCurrent().filter { it.fav }.map { it.id }.toSet()
    /** How much bigger than a normal sticker: a favourite 1.6×, a scrapbook page more with each piece. */
    fun sizeK(s: Sticker): Float = max(if (s.id in heroes) 1.6f else 1f, if (s.isGroup) min(2.2f, 0.8f + 0.4f * s.parts.size) else 1f)
    fun isFavourite(id: String) = data.stickers.find { it.id == id }?.fav == true
    fun toggleHero(id: String) {
        val on = !isFavourite(id)
        viewModelScope.launch {
            Library.edit(ctx, id) { it.copy(fav = on) }
            relayout()
        }
        buzz(if (on) Buzz.Confirm else Buzz.Tick)
        val elsewhere = (data.stickers.find { it.id == id }?.cols?.count { !it.startsWith("g:") } ?: 1) > 1
        showToast(if (on) (if (elsewhere) "Favourite, everywhere it is" else "Added to favourites") else "Removed from favourites", null)
    }

    // ---------- films: details and your stars ----------
    private val infoTried = HashSet<String>()
    /** Opening a film's card: read its year, runtime, genre and director from its page, once. */
    fun filmDetails(id: String) {
        val s = data.stickers.find { it.id == id } ?: return
        if (s.ltype != "Movie" || s.info.isNotBlank() || !infoTried.add(id)) return
        viewModelScope.launch {
            val info = runCatching { LinkMeta.filmInfo(s.url) }.getOrNull() ?: return@launch
            Library.edit(ctx, id) { it.copy(info = info.take(160)) }
        }
    }
    fun rate(id: String, stars: Int) {
        val s = data.stickers.find { it.id == id } ?: return
        val v = if (s.rating == stars) 0 else stars.coerceIn(0, 5) // tap the same star again to clear
        viewModelScope.launch { Library.edit(ctx, id) { it.copy(rating = v) } }
        buzz(if (v > 0) Buzz.Tick else Buzz.Tap)
    }

    // ---------- films: watched or not ----------
    fun isWatched(id: String) = (data.stickers.find { it.id == id }?.watched ?: 0L) > 0L
    fun toggleWatched(id: String) {
        val on = !isWatched(id)
        viewModelScope.launch {
            Library.edit(ctx, id) { it.copy(watched = if (on) System.currentTimeMillis() else 0L) }
            if (on) filmDetails(id) // its ticket shows the year and length
            redrawLink(id) // the poster gets (or loses) its punched hole, on every board and page it's on
        }
        buzz(if (on) Buzz.Confirm else Buzz.Tick)
        showToast(if (on) "Marked as seen" else "Marked as not seen", null)
    }

    // ---------- timeline: pinch out past the whole board ----------
    var timeline by mutableStateOf(false)
    /** "Release for timeline" while pinching out past the fit. */
    var tlCue by mutableStateOf(false)
        private set
    /** true until the first board's pictures and layout are ready (the board shimmers meanwhile) */
    var booting by mutableStateOf(true)
        private set
    private fun fitZ(): Float {
        val b = bounds() ?: return defZ()
        val bw = (b[2] - b[0]) * density; val bh = (b[3] - b[1]) * density
        return min(min((screen.width - 40 * density) / bw, (screen.height - 180 * density) / bh), defZ()).coerceIn(0.08f, 3f)
    }
    fun openTimeline() { if (currentStickers.isEmpty()) return; buzz(Buzz.Confirm); timeline = true; fitAll(false) }
    fun closeTimeline() { timeline = false }

    // ---------- opening shuffle: stickers drop in one by one, the hero last ----------
    /** sticker id -> when (ms after it's first shown) it drops onto the board */
    val intro = mutableStateMapOf<String, Int>()
    private val introDone = HashSet<String>()
    private var noIntro = false
    /** Opened by a share: show the board as it is, don't drop every sticker in again. */
    fun skipIntro() { noIntro = true }
    private fun planIntro(placed: Set<String>) {
        val cid = data.current?.id ?: return
        if (cid in introDone) return
        if (noIntro) { introDone += cid; return }
        // only the very first board after opening the app drops in; switching collections shows the board at once
        if (introDone.isNotEmpty()) { introDone += cid; return }
        val list = data.inCurrent()
        if (list.isEmpty()) { if (Library.state.value.collections.isNotEmpty()) introDone += cid; return }
        if (!list.all { it.id in placed } || list.any { it.id in fresh }) return
        introDone += cid
        val others = list.filter { it.id !in heroes }.shuffled()
        val step = (320 / max(1, others.size)).coerceIn(10, 60) // the whole drop-in stays under about half a second
        others.forEachIndexed { i, s -> intro[s.id] = 60 + i * step }
        // favourites last, one after another
        list.filter { it.id in heroes }.forEachIndexed { i, s -> intro[s.id] = 60 + others.size * step + 60 + i * 80 }
    }
    fun introFinished(id: String) { intro.remove(id) }

    // ---------- merging into a scrapbook page ----------
    /** Held a sticker without carrying it: once, how to merge. */
    fun holdHint() {
        val hints = ctx.getSharedPreferences("hints", android.content.Context.MODE_PRIVATE)
        if (!hints.getBoolean("carry_tip", false)) { hints.edit().putBoolean("carry_tip", true).apply(); showToast("Drag it onto another sticker to stick them together", null) }
    }

    fun merge(ids: List<String>) {
        if (ids.size < 2) return
        viewModelScope.launch {
            val cid = data.current?.id ?: return@launch
            val chosen = ids.mapNotNull { id -> data.stickers.find { it.id == id } }
            val parts = chosen.flatMap { c -> if (c.isGroup) c.parts.mapNotNull { p -> data.stickers.find { it.id == p } } else listOf(c) }.distinctBy { it.id }
            val oldPages = chosen.filter { it.isGroup }.map { it.id }.toSet()
            val tilt = ((Math.random() * 6 - 3) * 10).roundToInt() / 10f
            // the page lives only in this collection (made in Travel, it isn't in All); its pieces stay everywhere else they are
            val page0 = Sticker(Library.newId(), cid, 1f, tilt, System.currentTimeMillis(), kind = "group", parts = parts.map { it.id }, tags = emptyList(), cols = listOf(cid))
            val ok = withContext(Dispatchers.IO) { ScrapArt.save(ctx, page0, parts) }
            if (!ok) { buzz(Buzz.Reject); showToast("Couldn’t make that page", null); return@launch }
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            withContext(Dispatchers.IO) { BitmapFactory.decodeFile(Library.smallFile(ctx, page0.id).path, o) }
            val page = page0.copy(ar = if (o.outWidth > 0) o.outHeight.toFloat() / o.outWidth else 1f)
            fresh += page.id
            val oldTags = oldPages.map { "g:$it" }.toSet()
            Library.update(ctx) { d ->
                val n = d.copy(stickers = d.stickers.filter { it.id !in oldPages }.map { s ->
                    if (s.id in page.parts) s.copy(cols = (s.cols - cid - oldTags + ("g:" + page.id)).distinct()) else s
                } + page)
                Library.tidy(n).first
            }
            withContext(Dispatchers.IO) { oldPages.forEach { Library.deleteFiles(ctx, it) } }
            Shuffler.libraryChanged(ctx)
            buzz(Buzz.Confirm)
            showToast("Merged ${parts.size} stickers", null)
        }
    }

    fun unmerge(id: String) {
        val g = Library.state.value.stickers.find { it.id == id && it.isGroup } ?: return
        viewModelScope.launch {
            // the pieces go back onto every collection the page was on
            g.parts.forEach { fresh += it }
            Library.update(ctx) { d ->
                val n = d.copy(stickers = d.stickers.filter { it.id != id }.map { s -> if (s.id in g.parts) s.copy(cols = (s.cols - ("g:" + id) + g.cols).distinct()) else s })
                Library.tidy(n).first
            }
            withContext(Dispatchers.IO) { Library.deleteFiles(ctx, id) }
            images.remove(id); shapes.remove(id)
            Shuffler.libraryChanged(ctx)
            buzz(Buzz.Confirm)
            showToast("Unmerged", null)
        }
    }

    /** A piece removed from inside a scrapbook page: it comes off that page (and stays wherever else it is), and the page is redrawn. */
    private fun removePiece(p: Sticker, gid: String) {
        viewModelScope.launch {
            Library.update(ctx) { d -> d.copy(stickers = d.stickers.mapNotNull { s ->
                when (s.id) {
                    p.id -> s.copy(cols = s.cols - ("g:$gid")).takeIf { it.cols.isNotEmpty() }
                    gid -> s.copy(parts = s.parts - p.id)
                    else -> s
                }
            }) }
            if (Library.state.value.stickers.none { it.id == p.id }) withContext(Dispatchers.IO) { Library.deleteFiles(ctx, p.id) }
            val g = Library.state.value.stickers.find { it.id == gid }
            if (g != null && g.parts.size <= 1) unmerge(gid) else redrawGroup(gid)
            showToast("Removed from the page", null)
        }
    }

    /** Pieces of a page, in order. */
    fun partsOf(g: Sticker): List<Sticker> = g.parts.mapNotNull { p -> data.stickers.find { it.id == p } }

    private suspend fun redrawGroup(gid: String) {
        val fresh0 = Library.state.value.stickers
        val g = fresh0.find { it.id == gid } ?: return
        withContext(Dispatchers.IO) { ScrapArt.save(ctx, g, g.parts.mapNotNull { p -> fresh0.find { it.id == p } }) }
        val bmp = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(Library.smallFile(ctx, gid).path) } ?: return
        images[gid] = bmp.asImageBitmap(); shapes.remove(gid); shapeK.remove(gid)
        // a caption can make the page taller: keep its shape in step
        val ar = bmp.height.toFloat() / bmp.width
        if (kotlin.math.abs(ar - g.ar) > 0.005f) Library.edit(ctx, gid) { it.copy(ar = ar) }
        relayout()
        pageVersion++
    }
    /** Bumps when a page is redrawn, so an open page card reloads its picture. */
    var pageVersion by mutableStateOf(0)
        private set

    // ---------- collections ----------
    fun switchTo(id: String) {
        viewModelScope.launch {
            positions.clear(); layoutSig = null; fittedFor = null
            Library.update(ctx) { it.copy(active = id) }
            Shuffler.libraryChanged(ctx)
        }
    }

    /** The next collection in the list (All first, then yours in the order you made them), wrapping round. */
    fun nextCollection() {
        val cols = data.collections.sortedBy { if (it.isAll) Long.MIN_VALUE else it.t }
        if (cols.size < 2) return
        val i = cols.indexOfFirst { it.id == data.current?.id }
        switchTo(cols[(i + 1) % cols.size].id)
    }

    fun newCollection(name: String) {
        viewModelScope.launch {
            val c = Collection(Library.newId(), name.ifBlank { "Collection ${data.collections.size + 1}" }, System.currentTimeMillis())
            positions.clear(); layoutSig = null; fittedFor = null
            Library.update(ctx) { it.copy(collections = it.collections + c, active = c.id) }
        }
    }

    fun rename(id: String, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { Library.update(ctx) { d -> d.copy(collections = d.collections.map { if (it.id == id) it.copy(name = name.trim()) else it }) } }
    }

    /** Deletes a collection (never All). What's also in All stays there; what was only here goes for good. */
    fun deleteCollection(id: String) {
        if (id == ALL) return
        viewModelScope.launch {
            positions.clear(); layoutSig = null; fittedFor = null
            var gone: Set<String> = emptySet()
            Library.update(ctx) { d ->
                val (n, g) = Library.tidy(d.copy(collections = d.collections.filter { it.id != id }, active = ALL))
                gone = g; n
            }
            withContext(Dispatchers.IO) { gone.forEach { Library.deleteFiles(ctx, it) } }
            if (Shuffler.source(ctx) == id) setSource("current")
            Shuffler.libraryChanged(ctx)
        }
    }

    /** How many stickers would be gone for good if this collection were deleted (the rest are also in All). */
    fun onlyIn(id: String): Int = data.stickers.count { s -> id in s.cols && s.cols.none { it != id && !it.startsWith("g:") } }

    // ---------- adding from All ----------
    /** Stickers in All that aren't in this collection yet. */
    fun addable(): List<Sticker> {
        val cur = data.current ?: return emptyList()
        if (cur.isAll) return emptyList()
        return data.inCol(ALL).filter { cur.id !in it.cols }.sortedByDescending { it.t }
    }
    fun addFromAll(ids: Set<String>) {
        val cur = data.current ?: return
        if (cur.isAll || ids.isEmpty()) return
        fresh += ids
        viewModelScope.launch {
            Library.update(ctx) { d -> d.copy(stickers = d.stickers.map { if (it.id in ids && cur.id !in it.cols) it.copy(cols = it.cols + cur.id) else it }) }
            Shuffler.libraryChanged(ctx)
        }
        buzz(Buzz.Confirm)
        showToast(if (ids.size == 1) "Added to ${cur.name}" else "Added ${ids.size} to ${cur.name}", null)
    }

    // ---------- arranging by hand ----------
    /** Auto packs stickers close together; by hand, each stays wherever you drag it (All is always auto). */
    fun setManual(on: Boolean) {
        val cur = data.current ?: return
        if (cur.isAll || cur.manual == on) return
        // switching to by hand starts from exactly what you see now
        val snap = if (on) positions.toMap().entries.sortedBy { it.key in heroes }.mapIndexed { i, e -> e.key to Spot(e.value.x, e.value.y, i) }.toMap() else cur.pos
        viewModelScope.launch {
            Library.update(ctx) { d -> d.copy(collections = d.collections.map { if (it.id == cur.id) it.copy(manual = on, pos = if (on) snap else it.pos) else it }) }
            if (!on) fitAll(true)
        }
    }
    val manual: Boolean get() = data.current?.manual == true

    // ---------- movies and shows: here too, or only in Tickets ----------
    /** What was chosen in the settings. It happens once they are closed, so that you see them go and come. */
    private var filmsWish by mutableStateOf<Boolean?>(null)
    private var filmsJob: Job? = null
    val filmsHidden: Boolean get() = filmsWish ?: data.hideFilms
    /** on their way off the board, each after its own little wait (ms) */
    val leaving = mutableStateMapOf<String, Int>()
    fun hideFilms(on: Boolean) { filmsWish = on }
    fun settleFilms(watched: Boolean) {
        val hide = filmsWish ?: return
        if (hide == data.hideFilms) { filmsWish = null; return }
        if (filmsJob?.isActive == true) return
        filmsJob = viewModelScope.launch {
            val films = data.stickers.filter { it.ltype == "Movie" && data.current?.id in it.cols }.shuffled(); val step = (300 / max(1, films.size)).coerceIn(6, 45)
            if (watched) {
                delay(200)
                films.forEachIndexed { i, s -> if (hide) leaving[s.id] = i * step else intro[s.id] = 60 + i * step }
                if (hide && films.isNotEmpty()) { buzz(Buzz.Lift); delay(films.size * step + 240L) }
            }
            refit = films.isNotEmpty()
            Library.update(ctx) { it.copy(hideFilms = hide) }
            filmsWish = null; leaving.clear()
            Shuffler.libraryChanged(ctx)
        }
    }

    /** The sticker being dragged right now. */
    var dragging by mutableStateOf<String?>(null)
        private set
    fun dragStart(id: String) { viewJob?.cancel(); dragging = id }
    fun dragBy(id: String, screenDelta: Offset) {
        val p = positions[id] ?: return
        val k = density * view.z
        positions[id] = Offset(p.x + screenDelta.x / k, p.y + screenDelta.y / k)
    }
    fun dragEnd(id: String) {
        val cur = data.current
        val p = positions[id]
        if (cur != null && cur.manual && p != null) {
            val z = (cur.pos.values.maxOfOrNull { it.z } ?: 0) + 1 // what you just put down goes on top
            viewModelScope.launch {
                Library.update(ctx) { d -> d.copy(collections = d.collections.map { if (it.id == cur.id) it.copy(pos = it.pos + (id to Spot(p.x, p.y, z))) else it }) }
                dragging = null
            }
        } else dragging = null
    }
    // ---------- carrying: hold a sticker, drag it onto another, let go, and they become one page ----------
    /** The sticker being carried, and the one it's over (which would catch it). */
    var carrying by mutableStateOf<String?>(null)
        private set
    var carryOver by mutableStateOf<String?>(null)
        private set
    private var carryFrom: Offset? = null
    fun carryStart(id: String) { if (timeline) return; carryFrom = positions[id]; carrying = id; dragStart(id) }
    fun carryBy(id: String, screenDelta: Offset) {
        if (carrying != id) return
        dragBy(id, screenDelta)
        carryOver = targetUnder(id)
    }
    /** Which sticker the carried one's centre is over, if any (the closest, if a few). */
    private fun targetUnder(id: String): String? {
        val p = positions[id] ?: return null
        var best: String? = null; var bd = Float.MAX_VALUE
        for (q in data.inCurrent()) {
            if (q.id == id) continue
            val c = positions[q.id] ?: continue
            val w = Packer.widthOf(q.ar) * sizeK(q); val h = w * q.ar
            val dx = abs(p.x - c.x); val dy = abs(p.y - c.y)
            if (dx < w * 0.42f && dy < h * 0.42f) { val dd = dx * dx + dy * dy; if (dd < bd) { bd = dd; best = q.id } }
        }
        return best
    }
    /** Let go: onto another sticker it merges (onto a page it joins it); elsewhere it goes back (or, by hand, stays there). */
    fun carryEnd(id: String) {
        val t = carryOver
        carryOver = null; carrying = null
        when {
            t != null -> { dragging = null; merge(listOf(t, id)) }
            manual -> dragEnd(id)
            else -> carryCancel(id)
        }
    }
    fun carryCancel(id: String) {
        carryFrom?.let { positions[id] = it }
        carryOver = null; carrying = null; dragging = null; carryFrom = null
    }

    /** Stacking order on a hand-arranged board. */
    fun zOf(id: String): Float = data.current?.takeIf { it.manual }?.pos?.get(id)?.z?.toFloat() ?: 0f

    // ---------- captions ----------
    fun setCaption(id: String, text: String) {
        val t = text.replace('\n', ' ').trim().take(80)
        val s = data.stickers.find { it.id == id } ?: return
        if (s.caption == t) { captionWrites.remove(id)?.cancel(); return }
        // saved once typing pauses, not on every letter
        captionWrites.remove(id)?.cancel()
        captionWrites[id] = viewModelScope.launch {
            delay(350)
            Library.edit(ctx, id) { it.copy(caption = t) }
            // scrapbook pages it's taped onto show its caption too; redraw them once typing pauses
            val pages = s.cols.filter { it.startsWith("g:") }.map { it.removePrefix("g:") }
            if (pages.isNotEmpty()) {
                captionJob?.cancel()
                captionJob = viewModelScope.launch { delay(900); pages.forEach { redrawGroup(it) } }
            }
        }
    }

    private var captionJob: Job? = null
    private val captionWrites = HashMap<String, Job>()

    // ---------- backup and restore ----------
    fun backup(uri: Uri) {
        viewModelScope.launch {
            val n = runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { Library.backup(ctx, it) } }.getOrDefault(-1)
            buzz(if (n < 0) Buzz.Reject else Buzz.Confirm)
            showToast(if (n < 0) "Couldn’t write the backup" else "Backed up $n stickers", null)
        }
    }
    fun restore(uri: Uri) {
        viewModelScope.launch {
            val n = runCatching { ctx.contentResolver.openInputStream(uri)!!.use { Library.restore(ctx, it) } }.getOrDefault(-1)
            if (n >= 0) { positions.clear(); layoutSig = null; fittedFor = null; syncImages(); Shuffler.libraryChanged(ctx) }
            buzz(if (n < 0) Buzz.Reject else Buzz.Confirm)
            showToast(when { n < 0 -> "That isn’t a Stickerbook backup"; n == 0 -> "Nothing new in that backup"; else -> "Restored $n stickers" }, null)
        }
    }

    // ---------- widget settings ----------
    fun setShuffle(value: String) {
        interval = value; Shuffler.setInterval(ctx, value)
        viewModelScope.launch { if (Shuffler.hasWidgets(ctx)) Shuffler.schedule(ctx) } // nothing to change without a widget
    }
    /** Appearance: "auto" follows the phone, or always "light" / "dark". */
    var themeMode by mutableStateOf(app.getSharedPreferences("look", android.content.Context.MODE_PRIVATE).getString("theme", "auto") ?: "auto")
        private set
    fun setTheme(m: String) {
        if (m == themeMode) return
        themeMode = m
        ctx.getSharedPreferences("look", android.content.Context.MODE_PRIVATE).edit().putString("theme", m).apply()
        // the widgets follow this setting
        Shuffler.scope.launch { Shuffler.redrawAll(ctx) }
    }

    var widgetStyle by mutableStateOf(Shuffler.style(app))
        private set
    fun chooseWidgetStyle(value: String) {
        widgetStyle = value; Shuffler.setStyle(ctx, value)
        viewModelScope.launch { com.stickerbook.app.widget.StickerWidget.refreshAll(ctx) }
    }

    // ---------- first-run walkthrough ----------
    fun tourSeen(): Boolean = ctx.getSharedPreferences("hints", android.content.Context.MODE_PRIVATE).getBoolean("tour_v1", false)
    /** For the tour: a sticker that's wholly on screen, nearest the middle, as a rectangle on the screen. */
    fun tourSticker(): androidx.compose.ui.geometry.Rect? {
        val v = view; val k = density * v.z
        val mid = Offset(screen.width / 2, screen.height / 2)
        return currentStickers.mapNotNull { s ->
            val pos = positions[s.id] ?: return@mapNotNull null
            val w = Packer.widthOf(s.ar) * sizeK(s) * k; val h = w * s.ar
            val c = Offset(v.x + pos.x * k, v.y + pos.y * k)
            val r = androidx.compose.ui.geometry.Rect(c.x - w / 2, c.y - h / 2, c.x + w / 2, c.y + h / 2)
            if (r.left < 0 || r.top < 80 * density || r.right > screen.width || r.bottom > screen.height - 120 * density) null else r
        }.minByOrNull { (it.center - mid).getDistance() }
    }
    fun tourDone() { ctx.getSharedPreferences("hints", android.content.Context.MODE_PRIVATE).edit().putBoolean("tour_v1", true).apply() }

    fun setSource(value: String) {
        widgetSource = value; Shuffler.setSource(ctx, value)
        viewModelScope.launch { Shuffler.libraryChanged(ctx) }
    }
}
