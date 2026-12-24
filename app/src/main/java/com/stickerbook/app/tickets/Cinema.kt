package com.stickerbook.app.tickets

import com.stickerbook.app.links.LinkMeta
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What a search finds: only a name and a year. [id]: its IMDb number. */
data class Found(val id: String, val show: Boolean, val name: String, val year: Int?)

/** What is known of a movie or a show. */
data class Known(
    val id: String, val show: Boolean, val name: String, val year: Int?, val minutes: Int, val kinds: List<String>, val by: String?,
    /** the day a movie comes out */
    val out: LocalDate?,
    /** how many episodes each season of a show has */
    val seasons: Map<Int, Int>, val anime: Boolean,
) {
    val url get() = "https://www.imdb.com/title/$id/"
    /** As the moodboard writes it. */
    val info get() = listOfNotNull(
        year?.toString(), if (minutes <= 0) null else if (minutes < 60) "${minutes}m" else if (minutes % 60 == 0) "${minutes / 60}h" else "${minutes / 60}h ${minutes % 60}m",
        kinds.take(2).joinToString(", ").ifEmpty { null }, by?.let { "Dir. $it" },
    ).joinToString(" · ").take(160)
    /** "2025 · 2H 12M · COMEDY", "OUT 14 FEB 27", "ANIME · 2 SEASONS" */
    fun line(today: LocalDate): String = when {
        show -> listOfNotNull(if (anime) "ANIME" else "TV SHOW", seasons.size.takeIf { it > 0 }?.let { "$it SEASON${if (it == 1) "" else "S"}" }, year?.toString()).joinToString(" · ")
        out != null && out > today -> "OUT " + out.format(DAY).uppercase()
        else -> listOfNotNull(year?.toString(), length(minutes), kinds.firstOrNull()?.uppercase()).joinToString(" · ")
    }
    private companion object { val DAY: java.time.format.DateTimeFormatter = java.time.format.DateTimeFormatter.ofPattern("d MMM yy", java.util.Locale.ENGLISH) }
}

/** Finds movies, shows and anime by name. Cinemeta needs no key; only what is typed is sent. */
object Cinema {
    private const val SITE = "https://v3-cinemeta.strem.io"
    private val told = java.util.concurrent.ConcurrentHashMap<String, Known>()

    /** 780 dots wide: sharp enough for the large ticket. */
    fun poster(id: String) = "https://images.metahub.space/poster/large/$id/img"
    /** Fills the screen; mostly 2000 dots wide and more than a megabyte. */
    fun big(id: String) = "https://images.metahub.space/poster/big/$id/img"
    fun small(id: String) = "https://images.metahub.space/poster/small/$id/img"

    /** null: no internet. */
    suspend fun search(what: String, ask: suspend (String) -> String? = { LinkMeta.text(it) }): List<Found>? = coroutineScope {
        val q = URLEncoder.encode(what.trim(), "UTF-8").replace("+", "%20")
        val (movies, shows) = listOf("movie", "series").map { t -> async { ask("$SITE/catalog/$t/top/search=$q.json")?.let { runCatching { found(it, t == "series") }.getOrNull() } } }.map { it.await() }
        if (movies == null && shows == null) null else sort(what, movies.orEmpty(), shows.orEmpty())
    }

    fun found(json: String, show: Boolean): List<Found> = JSONObject(json).optJSONArray("metas").objects().mapNotNull { m ->
        val id = m.optString("id"); val name = m.optString("name").trim()
        if (!id.startsWith("tt") || name.isEmpty()) null else Found(id, show, name, m.optString("releaseInfo").take(4).toIntOrNull())
    }

    /** What is called exactly that first, then what begins with it; both kinds take turns. */
    fun sort(what: String, movies: List<Found>, shows: List<Found>): List<Found> {
        val w = TonightRules.plain(what); val all = ArrayList<Found>()
        for (i in 0 until maxOf(movies.size, shows.size)) { movies.getOrNull(i)?.let(all::add); shows.getOrNull(i)?.let(all::add) }
        return all.distinctBy { it.id }.sortedBy { f -> TonightRules.plain(f.name).let { if (it == w) 0 else if (it.startsWith(w)) 1 else if (w in it) 2 else 3 } }.take(12)
    }

    /** null: not known there, or no internet. */
    suspend fun about(id: String, show: Boolean, ask: suspend (String) -> String? = { LinkMeta.text(it) }): Known? =
        told[id] ?: ask("$SITE/meta/${if (show) "series" else "movie"}/$id.json")?.let { runCatching { known(it, show) }.getOrNull() }?.also { told[id] = it }

    fun known(json: String, show: Boolean, zone: ZoneId = ZoneId.systemDefault()): Known? {
        val m = JSONObject(json).optJSONObject("meta") ?: return null; val id = m.optString("id").ifEmpty { m.optString("imdb_id") }; val name = m.optString("name").trim()
        if (!id.startsWith("tt") || name.isEmpty()) return null
        val kinds = (m.optJSONArray("genres") ?: m.optJSONArray("genre")).words().map { if (it == "Science Fiction" || it == "Science-Fiction") "Sci-Fi" else it }
        val seasons = if (!show) emptyMap() else m.optJSONArray("videos").objects().filter { it.optInt("season") > 0 && !it.isNull("released") && it.optString("released").isNotEmpty() }
            .groupBy { it.optInt("season") }.filterValues { l -> l.any { v -> runCatching { Instant.parse(v.getString("released")) <= Instant.now() }.getOrDefault(true) } } // a season of which nothing is out yet isn't there
            .ifEmpty { m.optJSONArray("videos").objects().filter { it.optInt("season") == 1 }.groupBy { 1 } }.mapValues { (_, l) -> l.maxOf { it.optInt("episode", it.optInt("number")) } }.filterValues { it > 0 }.toSortedMap()
        return Known(
            id, show, name, (m.optString("year").ifEmpty { m.optString("releaseInfo") }).take(4).toIntOrNull(), Regex("\\d+").find(m.optString("runtime"))?.value?.toIntOrNull() ?: 0, kinds,
            m.optJSONArray("director").words().take(2).joinToString(", ").ifEmpty { null }, if (show) null else runCatching { Instant.parse(m.getString("released")).atZone(ZoneId.of("UTC")).toLocalDate() }.getOrNull(),
            seasons, "Animation" in kinds && "Japan" in m.optString("country"),
        )
    }

    /** The one with exactly this name, and a year that fits. */
    fun same(l: List<Found>, names: List<String>, year: Int?, show: Boolean): Found? {
        val n = names.map(TonightRules::plain).filter { it.isNotEmpty() }
        return l.filter { it.show == show && TonightRules.plain(it.name) in n }.let { all -> if (year == null) all.singleOrNull() else all.find { it.year != null && kotlin.math.abs(it.year - year) <= 1 } }
    }

    private fun JSONArray?.objects() = (0 until (this?.length() ?: 0)).map { this!!.getJSONObject(it) }
    private fun JSONArray?.words() = (0 until (this?.length() ?: 0)).map { this!!.optString(it) }.filter { it.isNotBlank() }
}
