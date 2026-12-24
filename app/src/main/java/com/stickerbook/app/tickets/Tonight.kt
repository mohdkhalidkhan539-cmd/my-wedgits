package com.stickerbook.app.tickets

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Bundle
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.SafeFile
import com.stickerbook.app.data.Sticker
import com.stickerbook.app.links.LinkArt
import com.stickerbook.app.links.LinkMeta
import com.stickerbook.app.widget.Shuffler
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

/** A movie the owner's own video player (Tonight) has on the phone. [id]: "imdb:tt123" or "anilist:123". [seen]: when it was watched there, 0 = not. */
data class Film(val id: String, val names: List<String>, val year: Int?, val minutes: Int, val genres: List<String>, val poster: String?, val seen: Long) {
    val url get() = id.substringAfter(':').let { if (id.startsWith("imdb:")) "https://www.imdb.com/title/$it/" else "https://anilist.co/anime/$it" }
    /** Written as [LinkMeta.describeFilm] does. */
    val info get() = listOfNotNull(
        year?.toString(), if (minutes <= 0) null else if (minutes < 60) "${minutes}m" else if (minutes % 60 == 0) "${minutes / 60}h" else "${minutes / 60}h ${minutes % 60}m",
        genres.take(2).joinToString(", ").ifEmpty { null },
    ).joinToString(" · ")
}

/** Which sticker a film is, and whether it was marked as seen [here] and [there] (in Tonight) when the two last met. */
data class Tie(val sticker: String, val here: Boolean = false, val there: Boolean = false)

/** What to do about one film: mark it seen here, or [tell] Tonight; [tie] is what to remember. */
data class Deal(val mark: Boolean, val tell: Boolean?, val tie: Tie)

object TonightRules {
    fun plain(t: String) = t.lowercase().replace("&", "and").filter { it.isLetterOrDigit() }
    private val NAMED = Regex("""^(.+?)\s*\((\d{4})\)$""")
    private fun number(s: String) = Regex("""\btt\d+""").find(s)?.value
    private fun name(s: Sticker) = s.title.trim().let { NAMED.find(it)?.groupValues?.get(1) ?: it }
    private fun year(s: Sticker) = s.info.split(" · ").firstNotNullOfOrNull { it.trim().takeIf { p -> p.length == 4 }?.toIntOrNull() } ?: NAMED.find(s.title.trim())?.groupValues?.get(2)?.toInt()

    /**
     * The film's sticker, if it's on the moodboard: the same IMDb page, or the same name. Another year is another film; a
     * sticker whose year isn't known is only taken when no other film ([taken]) has it.
     */
    fun find(f: Film, all: List<Sticker>, taken: Set<String> = emptySet()): Sticker? {
        val films = all.filter { it.ltype == "Movie" }; val mine = number(f.id)
        if (mine != null) films.find { number(it.url) == mine }?.let { return it }
        val names = f.names.map(::plain).filter { it.isNotEmpty() }
        val same = films.filter { s -> plain(name(s)) in names && (mine == null || number(s.url) == null) }
        return same.find { s -> val y = year(s); y != null && f.year != null && abs(y - f.year) <= 1 }
            ?: same.find { s -> (year(s) == null || f.year == null) && s.id !in taken }
    }

    /**
     * Marked as seen on one side counts for both. Taking the mark away here takes it away there, but not the other way round:
     * a ticket has a date that would be lost.
     */
    fun settle(there: Boolean, s: Sticker, last: Tie?): Deal {
        val here = s.watched > 0; val was = last?.takeIf { it.sticker == s.id } ?: Tie(s.id)
        return when {
            here == there -> Deal(false, null, Tie(s.id, here, there))
            there -> if (was.there) Deal(false, false, was) else Deal(true, null, Tie(s.id, true, true))
            was.here -> Deal(false, null, Tie(s.id, true, false))
            else -> Deal(false, true, was) // remembered once Tonight says it has marked it
        }
    }
}

/** Tonight and the moodboard know the same films. Tonight asks, whenever it's opened or a film ends there; nothing goes over the internet but the poster. */
object Together {
    /** Stickers drawn again from outside the moodboard, which may be open. */
    val redrawn = MutableSharedFlow<String>(extraBufferCapacity = 64)
    /** Posters are fetched while Tonight waits, so only a few at a time. */
    private const val FEW = 3
    private val one = Mutex()
    private fun file(c: Context) = File(c.filesDir, "tonight.json")

    /** [asked]: Tonight's films. Answers which of them it should mark (or not), and whether there is more to do. */
    suspend fun meet(c: Context, asked: String, picture: suspend (String) -> android.graphics.Bitmap? = { LinkMeta.image(it) }): String = one.withLock {
        val films = films(asked); val ids = films.map { it.id }.toSet()
        Library.ensureCollection(c)
        val before = SafeFile.read(file(c), ::ties) ?: emptyMap()
        val ties = LinkedHashMap(before); val tell = JSONObject(); val marks = HashMap<String, Long>(); val new = ArrayList<Film>()
        val all = Library.load(c).stickers
        for (f in films) {
            val taken = ties.filter { it.key != f.id && it.key in ids }.map { it.value.sticker }.toSet()
            val s = ties[f.id]?.let { t -> all.find { it.id == t.sticker } } ?: TonightRules.find(f, all, taken)
            if (s == null) { if (f.id !in ties) new += f; continue } // one that was thrown away stays away
            val d = TonightRules.settle(f.seen > 0, s, ties[f.id])
            ties[f.id] = d.tie
            if (d.mark) marks[s.id] = f.seen
            d.tell?.let { tell.put(f.id, it) }
        }
        if (marks.isNotEmpty()) {
            Library.update(c) { d -> d.copy(stickers = d.stickers.map { s -> marks[s.id]?.takeIf { s.watched == 0L }?.let { s.copy(watched = it) } ?: s }) }
            Library.state.value.stickers.filter { it.id in marks }.forEach { LinkArt.save(c, it); redrawn.emit(it.id) }
        }
        val made = ArrayList<Sticker>()
        for (f in new.take(FEW)) {
            if (TonightRules.find(f, made) != null) continue // the same film under another number: the next round finds it
            val s = sticker(f)
            f.poster?.let { picture(it) }?.let { LinkArt.saveCover(c, s.id, it) }
            LinkArt.save(c, s)
            ties[f.id] = Tie(s.id, f.seen > 0, f.seen > 0)
            made += s
        }
        if (made.isNotEmpty()) Library.update(c) { d -> d.copy(stickers = d.stickers + made) }
        if (ties != before) SafeFile.write(file(c), text(ties))
        if (made.isNotEmpty() || marks.isNotEmpty()) Shuffler.libraryChanged(c)
        JSONObject().put("tell", tell).put("more", new.size > made.size).toString()
    }

    private fun sticker(f: Film): Sticker {
        val site = LinkMeta.siteName(f.url, if (f.id.startsWith("anilist:")) "AniList" else null)
        return Sticker(
            Library.newId(), com.stickerbook.app.data.ALL, LinkArt.arFor("Movie"), Math.round((Math.random() * 6 - 3) * 10) / 10f, System.currentTimeMillis(), kind = "link",
            cols = Library.colsFor(com.stickerbook.app.data.ALL), url = f.url, title = f.names.first().take(140), site = site, ltype = "Movie", tags = listOf("Movie", site),
            info = f.info.take(160), watched = f.seen,
        )
    }

    private fun films(t: String): List<Film> {
        val a = JSONObject(t).getJSONArray("films"); val now = System.currentTimeMillis()
        fun org.json.JSONArray?.words() = (0 until (this?.length() ?: 0)).map { this!!.getString(it) }.filter { it.isNotBlank() }
        return (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
            Film(o.getString("id"), o.getJSONArray("names").words(), o.optInt("year").takeIf { it > 0 }, o.optInt("minutes"), o.optJSONArray("genres").words(),
                o.optString("poster").takeIf { it.startsWith("https://") }, o.optLong("seen").coerceIn(0, now))
        }.filter { it.names.isNotEmpty() }.distinctBy { it.id }
    }

    private fun text(m: Map<String, Tie>) = JSONObject().apply { m.forEach { (k, t) -> put(k, JSONObject().put("sticker", t.sticker).put("here", t.here).put("there", t.there)) } }.toString()
    private fun ties(t: String): Map<String, Tie> = JSONObject(t).let { o -> o.keys().asSequence().associateWith { k -> o.getJSONObject(k).let { Tie(it.getString("sticker"), it.getBoolean("here"), it.getBoolean("there")) } } }
}

/** The door Tonight knocks on. It opens for no other app. */
class TonightDoor : ContentProvider() {
    override fun onCreate() = true
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (callingPackage != "com.tonight.player") throw SecurityException("Only for Tonight")
        val c = context?.applicationContext ?: return null
        if (method != "meet" || arg == null) return null
        return Bundle().apply { putString("answer", runBlocking { Together.meet(c, arg) }) }
    }
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, v: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
