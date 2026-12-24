package com.stickerbook.app.tickets

import android.content.Context
import android.graphics.Bitmap
import com.stickerbook.app.data.ALL
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.Sticker
import com.stickerbook.app.links.LinkArt
import com.stickerbook.app.links.LinkMeta
import com.stickerbook.app.widget.Shuffler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Makes new tickets, and looks up what the old ones don't know yet. */
object TicketKeeper {
    private const val DAY = 86_400_000L
    private val one = Mutex()

    /** Its sticker is drawn again: it carries a mark once it's seen. */
    suspend fun redraw(c: Context, id: String) { Library.state.value.stickers.find { it.id == id }?.let { withContext(Dispatchers.IO) { LinkArt.save(c, it) }; Together.redrawn.emit(id) }; Shuffler.libraryChanged(c) }

    /** A new ticket, with its sticker on the moodboard; one that is there already is only found again. Answers its key. */
    suspend fun add(c: Context, k: Known, seen: Boolean, picture: suspend (String) -> Bitmap? = { thumbs["$it+"] ?: LinkMeta.image(Cinema.poster(it)) ?: thumbs[it] }): String? = withContext(Dispatchers.IO) {
        Library.ensureCollection(c); val all = Library.load(c).stickers; val now = System.currentTimeMillis(); val kept = TicketStore.load(c); val rules = TicketRules()
        fun key(s: Show) = Life().passes(s).let { l -> l.find { it.second == 0 } ?: l.firstOrNull() }?.first?.key ?: Life().whole(s)?.key
        suspend fun done(id: String): String { TicketStore.update(c) { x -> x.show(id) { Life().finish(it, now) } }; return "s:$id" }
        if (k.show) kept.shows.find { it.id == "imdb:${k.id}" || (TonightRules.plain(it.name) == TonightRules.plain(k.name) && (it.year == null || k.year == null || kotlin.math.abs(it.year - k.year) <= 1)) }?.let { s ->
            val next = s.copy(seasons = s.seasons + k.seasons, gaveUp = 0); TicketStore.update(c) { x -> x.show(s.id) { next } }; return@withContext if (seen) done(s.id) else key(next)
        }
        val old = all.find { s -> s.ltype == "Movie" && (k.id in s.url || rules.read(s, 0).let { TonightRules.plain(it.title) == TonightRules.plain(k.name) && it.year == k.year?.toString() }) }
        val id = old?.id ?: run {
            val s = Together.sticker(Film("imdb:${k.id}", listOf(k.name), k.year, k.minutes, k.kinds, null, if (seen && !k.show) now else 0)).copy(info = k.info)
            picture(k.id)?.let { LinkArt.saveCover(c, s.id, it) }
            LinkArt.save(c, s); Library.update(c) { d -> d.copy(stickers = d.stickers + s) }; Shuffler.libraryChanged(c); s.id
        }
        if (old != null && seen && old.watched <= 0 && !k.show) { Library.edit(c, id) { it.copy(watched = now) }; redraw(c, id) }
        if (k.show) {
            val s = Show("imdb:${k.id}", k.name, k.year, k.anime, k.minutes, k.seasons.ifEmpty { mapOf(1 to 12) }, sticker = id, added = now, looked = now)
            TicketStore.update(c) { x -> x.copy(shows = x.shows + s, films = x.films - id) }; return@withContext if (seen) done(s.id) else key(s)
        }
        TicketStore.update(c) { x -> x.film(id) { e -> e.copy(out = if (e.ownDay) e.out else k.out?.toString(), looked = now) } }
        Premiere.schedule(c)
        "f:$id"
    }

    /** Kinds, length and release date of films, episodes of shows, and posters that are missing. Quietly, one after the other. */
    suspend fun learn(c: Context) {
        if (!one.tryLock()) return
        try {
            val rules = TicketRules(); val today = LocalDate.now(); val now = System.currentTimeMillis()
            for (s in Library.load(c).stickers) {
                if (s.ltype != "Movie") continue
                val kept = TicketStore.load(c); val e = kept.films[s.id] ?: Extra(); if (e.looked > 0 && !(e.out != null && !e.ownDay && s.watched <= 0 && now - e.looked > 3 * DAY)) continue
                if (e.show != null || kept.shows.any { it.sticker == s.id }) continue
                val t = rules.read(s, 0); val year = t.year?.toIntOrNull()
                val full = t.kinds.isNotEmpty() && t.minutes > 0 && (s.watched > 0 || (year != null && year < today.year))
                val k = if (full) null else find(s, t, e) ?: continue
                if (k?.show == true) { TicketStore.update(c) { x -> x.copy(shows = x.shows + Show("imdb:${k.id}", k.name, k.year, k.anime, k.minutes, k.seasons.ifEmpty { mapOf(1 to 12) }, sticker = s.id, added = s.t, looked = now), films = x.films - s.id) }; continue }
                if (k != null && k !== NONE) {
                    if (t.kinds.isEmpty() || t.minutes == 0) Library.edit(c, s.id) { it.copy(info = k.info) }
                    if (!Posters.known(c, s.id)) LinkMeta.image(Cinema.poster(k.id))?.let { b -> withContext(Dispatchers.IO) { LinkArt.saveCover(c, s.id, b) }; Posters.changed(s.id); redraw(c, s.id) }
                }
                TicketStore.update(c) { x -> x.film(s.id) { it.copy(looked = now, out = if (it.ownDay) it.out else k?.out?.takeIf { d -> d >= today.minusDays(14) }?.toString()) } }
            }
            for (s in TicketStore.load(c).shows) {
                val file = s.sticker ?: Life.file(s.id)
                if (now - s.looked > (if (s.looked == 0L) 0 else 3 * DAY)) {
                    val id = s.id.removePrefix("imdb:").takeIf { it.startsWith("tt") } ?: Cinema.search(s.name)?.let { Cinema.same(it, listOf(s.name), s.year, true)?.id ?: "" } ?: continue
                    val k = if (id.isEmpty()) null else Cinema.about(id, true) ?: continue
                    TicketStore.update(c) { x -> x.show(s.id) { it.copy(looked = now, seasons = k?.seasons?.ifEmpty { null } ?: it.seasons, minutes = if (it.minutes > 0) it.minutes else k?.minutes ?: 0, anime = it.anime || k?.anime == true) } }
                    if (k != null && !Posters.known(c, file)) keep(c, file, Cinema.poster(k.id))
                }
                if (!Posters.known(c, file)) s.poster?.let { keep(c, file, it) }
            }
            Premiere.schedule(c)
        } finally { one.unlock() }
    }
    private suspend fun keep(c: Context, file: String, url: String) { LinkMeta.image(url)?.let { b -> withContext(Dispatchers.IO) { LinkArt.saveCover(c, file, b) }; Posters.changed(file); Pile.refresh(c) } }

    private val NONE = Known("", false, "", null, 0, emptyList(), null, null, emptyMap(), false)
    /** null: no internet; [NONE]: nobody knows it. */
    private suspend fun find(s: Sticker, t: Ticket, e: Extra): Known? {
        val id = Regex("tt\\d{6,}").find(s.url)?.value ?: e.film?.removePrefix("imdb:")?.takeIf { it.startsWith("tt") }
        if (id != null) return Cinema.about(id, false) ?: Cinema.about(id, true) ?: if (Cinema.search(t.title) == null) null else NONE
        val l = Cinema.search(t.title) ?: return null; val y = t.year?.toIntOrNull()
        val f = Cinema.same(l, listOf(t.title), y, false) ?: Cinema.same(l, listOf(t.title), y, true) ?: return NONE
        return Cinema.about(f.id, f.show)
    }
}
