package com.stickerbook.app.data

import android.content.Context
import com.stickerbook.app.tickets.Pile
import com.stickerbook.app.tickets.TicketRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** The collection that holds everything you add, wherever you add it. */
const val ALL = "all"

/** Where a sticker sits on a hand-arranged board (world dp), and z: higher draws on top. */
data class Spot(val x: Float, val y: Float, val z: Int)

/**
 * hero: the sticker shown big in the middle (your favourite); empty = none.
 * manual: arranged by hand (never All); pos holds where each sticker was put.
 */
data class Collection(
    val id: String, val name: String, val t: Long, val hero: String = "",
    val manual: Boolean = false, val pos: Map<String, Spot> = emptyMap(),
) {
    val isAll get() = id == ALL
}

/**
 * ar = height / width of the sticker image; r = its small tilt in degrees.
 * kind: "photo" (a cut-out) or "note" (a torn sticky note written in markdown, md, on paper colour col).
 * note: what is written on the back of a photo sticker. tags: found automatically; null = not looked at yet.
 */
data class Sticker(
    val id: String,
    val collection: String,
    val ar: Float,
    val r: Float,
    val t: Long,
    val kind: String = "photo",
    val note: String = "",
    val md: String = "",
    val col: Int = 0,
    val tags: List<String>? = null,
    // links ("link"): the page, what it's called, what it's about, the site, and its type (Video, Article, Product, Place, Music, Link)
    val url: String = "",
    val title: String = "",
    val desc: String = "",
    val site: String = "",
    val ltype: String = "",
    // a scrapbook page ("group"): the stickers taped onto it. Its pieces are kept in the hidden collection "g:<page id>"; home is where they came from.
    val parts: List<String> = emptyList(),
    val home: String = "",
    // every collection it's on: ALL, your own collections, and "g:<page id>" for each scrapbook page it's taped onto.
    // One sticker, shared: editing it anywhere changes it everywhere.
    val cols: List<String> = emptyList(),
    // a short handwritten line shown under it on the board
    val caption: String = "",
    // a favourite: bigger, with the rainbow, wherever it is (one sticker, so one favourite everywhere)
    val fav: Boolean = false,
    // films: when you watched it (0 = not yet)
    val watched: Long = 0L,
    // films: year, runtime, genre, director (read from the film's page), and your stars, 0..5
    val info: String = "",
    val rating: Int = 0,
    // products: the price on the pack, as it's written there ("₹2,499"). It stays what it was when you saved it, until you type another.
    val price: String = "",
    // something with a date (yyyy-MM-dd, HH:mm): it hangs on it as a label (see dates/). Its task in Tasks says the same.
    val day: String = "",
    val time: String = "",
    val place: String = "",
) {
    val isGroup get() = kind == "group"
    val isNote get() = kind == "note"
    val isLink get() = kind == "link"
}

data class LibraryData(
    val collections: List<Collection> = emptyList(),
    val stickers: List<Sticker> = emptyList(),
    val active: String = "",
    // movies and shows live only in Tickets: they are kept, but no board, count, search or widget shows them
    val hideFilms: Boolean = false,
) {
    fun shows(s: Sticker) = !hideFilms || s.ltype != "Movie"
    val current: Collection? get() = collections.find { it.id == active } ?: collections.find { it.isAll } ?: collections.minByOrNull { it.t }
    fun inCol(id: String): List<Sticker> = stickers.filter { id in it.cols && shows(it) }.sortedBy { it.t }
    fun inCurrent(): List<Sticker> = current?.let { inCol(it.id) } ?: emptyList()
    fun count(id: String) = stickers.count { id in it.cols && shows(it) }
}

/** Everything lives on the phone: a small JSON index plus one PNG per sticker. */
object Library {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(LibraryData())
    val state: StateFlow<LibraryData> = _state
    @Volatile private var loaded = false

    fun dir(c: Context) = File(c.filesDir, "stickers").apply { mkdirs() }
    fun fullFile(c: Context, id: String) = File(dir(c), "$id.png")
    fun smallFile(c: Context, id: String) = File(dir(c), "${id}_s.png")
    private fun index(c: Context) = File(c.filesDir, "library.json")

    fun newId(): String = UUID.randomUUID().toString()

    suspend fun load(c: Context): LibraryData = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!loaded) {
                _state.value = read(c)
                loaded = true
            }
            _state.value
        }
    }

    /** Fresh read from disk (the widget runs without the app open). */
    suspend fun readFresh(c: Context): LibraryData = withContext(Dispatchers.IO) { mutex.withLock { read(c) } }

    suspend fun update(c: Context, change: (LibraryData) -> LibraryData): LibraryData = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!loaded) { _state.value = read(c); loaded = true }
            val next = change(_state.value)
            val before = _state.value.stickers.size
            val tickets = TicketRules().differ(_state.value.stickers, next.stickers)
            write(c, next)
            _state.value = next
            if (tickets) Pile.refresh(c)
            if (tickets || next.stickers.size != before) com.stickerbook.app.tv.Tv.look(c)
            next
        }
    }

    private fun read(c: Context): LibraryData = SafeFile.read(index(c), ::parse) ?: LibraryData()

    /** Throws if the text is damaged. */
    private fun parse(text: String): LibraryData {
        val o = JSONObject(text)
        val cols = o.optJSONArray("collections") ?: JSONArray()
        val sts = o.optJSONArray("stickers") ?: JSONArray()
        return LibraryData(
            collections = (0 until cols.length()).map { i ->
                val x = cols.getJSONObject(i)
                val pos = HashMap<String, Spot>()
                x.optJSONObject("pos")?.let { po -> po.keys().forEach { k -> po.optJSONArray(k)?.let { a -> pos[k] = Spot(a.getDouble(0).toFloat(), a.getDouble(1).toFloat(), a.optInt(2, 0)) } } }
                Collection(x.getString("id"), x.getString("name"), x.getLong("t"), x.optString("hero", ""), x.optBoolean("manual", false) && x.getString("id") != ALL, pos)
            }.let { l -> if (l.any { it.isAll }) l else listOf(Collection(ALL, "All", 0L)) + l },
            stickers = (0 until sts.length()).map { i ->
                val x = sts.getJSONObject(i)
                val tg = x.optJSONArray("tags")
                Sticker(
                    x.getString("id"), x.getString("collection"), x.getDouble("ar").toFloat(), x.optDouble("r", 0.0).toFloat(), x.getLong("t"),
                    kind = x.optString("kind", "photo"), note = x.optString("note", ""), md = x.optString("md", ""), col = x.optInt("col", 0),
                    tags = tg?.let { a -> (0 until a.length()).map { a.getString(it) } },
                    url = x.optString("url", ""), title = x.optString("title", ""), desc = x.optString("desc", ""),
                    site = x.optString("site", ""), ltype = x.optString("ltype", ""),
                    parts = x.optJSONArray("parts")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
                    home = x.optString("home", ""),
                    cols = x.optJSONArray("cols")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: run {
                        // from before shared collections: everything also shows in All, except scrapbook pages
                        val c0 = x.getString("collection")
                        if (x.optString("kind") == "group") listOf(c0) else listOf(c0, ALL).distinct()
                    },
                    caption = x.optString("caption", ""),
                    fav = x.optBoolean("fav", false),
                    watched = x.optLong("watched", 0L),
                    info = x.optString("info", ""),
                    rating = x.optInt("rating", 0),
                    price = x.optString("price", ""),
                    day = x.optString("day", ""), time = x.optString("time", ""), place = x.optString("place", ""),
                )
            },
            active = o.optString("active", ""),
            hideFilms = o.optBoolean("hideFilms", false),
        ).let { d ->
            // from when each collection had one favourite: those stickers are favourites now, everywhere
            val hs = d.collections.map { it.hero }.filter { it.isNotEmpty() }.toSet()
            if (hs.isEmpty()) d else d.copy(
                collections = d.collections.map { it.copy(hero = "") },
                stickers = d.stickers.map { if (it.id in hs) it.copy(fav = true) else it },
            )
        }
    }

    private fun write(c: Context, d: LibraryData) {
        val o = JSONObject()
        o.put("collections", JSONArray().apply {
            d.collections.forEach { c ->
                val o1 = JSONObject().put("id", c.id).put("name", c.name).put("t", c.t).put("hero", c.hero)
                if (c.manual) o1.put("manual", true)
                if (c.pos.isNotEmpty()) o1.put("pos", JSONObject().apply { c.pos.forEach { (k, v) -> put(k, JSONArray().put(v.x.toDouble()).put(v.y.toDouble()).put(v.z)) } })
                put(o1)
            }
        })
        o.put("stickers", JSONArray().apply {
            d.stickers.forEach {
                val o2 = JSONObject().put("id", it.id).put("collection", it.collection).put("ar", it.ar.toDouble()).put("r", it.r.toDouble()).put("t", it.t)
                    .put("kind", it.kind).put("col", it.col)
                if (it.note.isNotEmpty()) o2.put("note", it.note)
                if (it.md.isNotEmpty()) o2.put("md", it.md)
                if (it.parts.isNotEmpty()) o2.put("parts", JSONArray().apply { it.parts.forEach { x -> put(x) } })
                if (it.home.isNotEmpty()) o2.put("home", it.home)
                o2.put("cols", JSONArray().apply { it.cols.forEach { x -> put(x) } })
                if (it.caption.isNotEmpty()) o2.put("caption", it.caption)
                if (it.fav) o2.put("fav", true)
                if (it.watched > 0) o2.put("watched", it.watched)
                if (it.info.isNotEmpty()) o2.put("info", it.info)
                if (it.rating > 0) o2.put("rating", it.rating)
                if (it.price.isNotEmpty()) o2.put("price", it.price)
                if (it.day.isNotEmpty()) o2.put("day", it.day)
                if (it.time.isNotEmpty()) o2.put("time", it.time)
                if (it.place.isNotEmpty()) o2.put("place", it.place)
                if (!it.isLink && it.title.isNotEmpty()) o2.put("title", it.title)
                if (it.isLink) o2.put("url", it.url).put("title", it.title).put("desc", it.desc).put("site", it.site).put("ltype", it.ltype)
                it.tags?.let { tg -> o2.put("tags", JSONArray().apply { tg.forEach { x -> put(x) } }) }
                put(o2)
            }
        })
        o.put("active", d.active)
        if (d.hideFilms) o.put("hideFilms", true)
        SafeFile.write(index(c), o.toString())
    }

    /** Makes sure All exists, returns the current collection's id. */
    suspend fun ensureCollection(c: Context): String {
        val d = update(c) { d ->
            if (d.collections.any { it.isAll }) d
            else d.copy(collections = listOf(Collection(ALL, "All", 0L)) + d.collections, active = d.active.ifEmpty { ALL })
        }
        return d.current!!.id
    }

    /** The collections something new added to collection cid goes on: that one, and always All. */
    fun colsFor(cid: String): List<String> = listOf(cid, ALL).distinct()

    /**
     * Keeps everything consistent after a change: drops memberships of collections and pages that no longer exist,
     * pieces that are gone from pages, and stickers that are on no collection at all.
     * Returns the tidy data and the ids of stickers that went away (their files can be deleted).
     */
    fun tidy(d: LibraryData): Pair<LibraryData, Set<String>> {
        val colIds = d.collections.map { it.id }.toSet()
        var st = d.stickers
        val gone = HashSet<String>()
        while (true) {
            val ids = st.map { it.id }.toSet()
            val pages = st.filter { it.isGroup }.map { it.id }.toSet()
            val next = st.mapNotNull { s0 ->
                var x = s0
                val cols = x.cols.filter { if (it.startsWith("g:")) it.removePrefix("g:") in pages else it in colIds }.distinct()
                if (cols != x.cols) x = x.copy(cols = cols)
                if (x.isGroup) { val parts = x.parts.filter { it in ids }; if (parts != x.parts) x = x.copy(parts = parts) }
                if (x.cols.isEmpty() || (x.isGroup && x.parts.isEmpty())) { gone += x.id; null } else x
            }
            if (next == st) break
            st = next
        }
        val live = st.map { it.id }.toSet()
        val cols = d.collections.map { c -> if (c.pos.keys.all { it in live } && (c.hero.isEmpty() || c.hero in live)) c else c.copy(pos = c.pos.filterKeys { it in live }, hero = c.hero.takeIf { it in live } ?: "") }
        return d.copy(stickers = st, collections = cols) to gone
    }

    // ---------- backup and restore: one .zip with the index and every picture ----------
    private val backupDirs = listOf("stickers", "links")

    /** Writes everything into a zip. Returns how many stickers it holds. */
    suspend fun backup(c: Context, out: java.io.OutputStream): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            val d = if (loaded) _state.value else read(c)
            java.util.zip.ZipOutputStream(out.buffered()).use { z ->
                z.putNextEntry(java.util.zip.ZipEntry("library.json"))
                z.write(index(c).takeIf { it.exists() }?.readBytes() ?: ByteArray(0))
                z.closeEntry()
                for (dn in backupDirs) {
                    File(c.filesDir, dn).listFiles()?.filter { it.isFile }?.forEach { f ->
                        z.putNextEntry(java.util.zip.ZipEntry("$dn/${f.name}"))
                        f.inputStream().use { it.copyTo(z) }
                        z.closeEntry()
                    }
                }
            }
            d.stickers.size
        }
    }

    /**
     * Adds what's in a backup to what's here: nothing you have now is removed or overwritten.
     * Collections and stickers already on the phone (same id) stay as they are. Returns how many stickers were added, or -1 if it isn't a backup.
     */
    suspend fun restore(c: Context, input: java.io.InputStream): Int = withContext(Dispatchers.IO) {
        val tmp = File(c.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        try {
            val okName = Regex("^(library\\.json|(stickers|links)/[A-Za-z0-9._-]+)$")
            java.util.zip.ZipInputStream(input.buffered()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (e.isDirectory || !okName.matches(e.name) || e.name.contains("..")) continue // only our own files, nothing outside the folder
                    val f = File(tmp, e.name); f.parentFile?.mkdirs()
                    f.outputStream().use { z.copyTo(it) }
                }
            }
            val idx = File(tmp, "library.json")
            if (!idx.exists()) return@withContext -1
            val b = runCatching { parse(idx.readText()) }.getOrNull() ?: return@withContext -1
            mutex.withLock {
                if (!loaded) { _state.value = read(c); loaded = true }
                val d = _state.value
                val haveS = d.stickers.map { it.id }.toSet()
                val haveC = d.collections.map { it.id }.toSet()
                val newS = b.stickers.filter { it.id !in haveS }
                val newIds = newS.map { it.id }.toSet()
                // the pictures of the stickers that are new here
                for (dn in backupDirs) File(tmp, dn).listFiles()?.forEach { f ->
                    val owner = f.name.substringBefore("_s.png").substringBefore(".png").substringBefore("-cover").substringBefore("-icon").substringBefore("-cut")
                    if (owner in newIds) f.copyTo(File(File(c.filesDir, dn).apply { mkdirs() }, f.name), overwrite = true)
                }
                // collections new here come along; ones you already have get the restored stickers' spots
                val cols = d.collections.map { c0 ->
                    val bc = b.collections.find { it.id == c0.id } ?: return@map c0
                    c0.copy(pos = c0.pos + bc.pos.filterKeys { it in newIds && it !in c0.pos })
                } + b.collections.filter { it.id !in haveC }
                val (next, _) = tidy(d.copy(collections = cols, stickers = d.stickers + newS))
                write(c, next)
                _state.value = next
                Pile.refresh(c)
                newS.count { !it.isGroup }
            }
        } catch (e: Exception) {
            -1
        } finally {
            tmp.deleteRecursively()
        }
    }

    /** Changes one sticker in place. */
    suspend fun edit(c: Context, id: String, change: (Sticker) -> Sticker) =
        update(c) { d -> d.copy(stickers = d.stickers.map { if (it.id == id) change(it) else it }) }

    fun deleteFiles(c: Context, id: String) {
        fullFile(c, id).delete()
        smallFile(c, id).delete()
        java.io.File(c.filesDir, "links/$id-cover.jpg").delete()
        java.io.File(c.filesDir, "links/$id-icon.png").delete()
        java.io.File(c.filesDir, "links/$id-cut.png").delete()
    }
}
