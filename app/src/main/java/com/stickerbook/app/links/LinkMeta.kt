package com.stickerbook.app.links

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder

/**
 * What a web page is: its title, description, cover image, icon and colour, read from the page itself
 * (Open Graph / Twitter tags, like Raindrop does). Everything here runs on the phone.
 */
object LinkMeta {
    data class Meta(
        val title: String?, val desc: String?, val site: String?, val image: String?,
        val icon: String?, val color: Int?, val type: String, val price: String? = null,
    )

    private const val UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"

    /** The first web link in some shared or pasted text. */
    fun parseUrl(text: String?): String? {
        val t = text?.trim() ?: return null
        val m = Regex("""https?://\S+""", RegexOption.IGNORE_CASE).find(t)
        var u = m?.value ?: if (Regex("""^[\w-]+(\.[\w-]+)+(/\S*)?$""").matches(t)) "https://$t" else return null
        u = u.trimEnd(')', ']', '.', ',', '!', '?', '\'', '"')
        return runCatching { val x = URI(u); if (x.host?.contains('.') == true) x.toString() else null }.getOrNull()
    }

    fun host(url: String): String = runCatching { URI(url).host ?: "" }.getOrDefault("").removePrefix("www.").removePrefix("m.").removePrefix("mobile.")

    private val nice = mapOf(
        "youtu.be" to "YouTube", "youtube.com" to "YouTube", "x.com" to "X", "twitter.com" to "X", "pin.it" to "Pinterest",
        "maps.app.goo.gl" to "Google Maps", "music.apple.com" to "Apple Music", "open.spotify.com" to "Spotify",
        "jiosaavn.com" to "JioSaavn", "primevideo.com" to "Prime Video", "hotstar.com" to "Hotstar", "imdb.com" to "IMDb",
        "themoviedb.org" to "TMDB", "rottentomatoes.com" to "Rotten Tomatoes", "letterboxd.com" to "Letterboxd", "boxd.it" to "Letterboxd",
        "moctale.in" to "Moctale", "moctale.com" to "Moctale",
        "en.wikipedia.org" to "Wikipedia", "github.com" to "GitHub",
    )

    fun siteName(url: String, og: String?): String {
        Shop.name(url)?.let { return it } // shops call themselves "Online shopping site for…"
        if (!og.isNullOrBlank()) return og.trim()
        val h = host(url)
        nice[h]?.let { return it }
        val label = h.split('.').let { if (it.size >= 2) it[it.size - 2] else h }
        return label.replaceFirstChar { it.uppercase() }
    }

    /** A film or show page on IMDb, TMDB, Rotten Tomatoes, Letterboxd or Moctale: saved as a poster. */
    fun isMovie(url: String): Boolean {
        val h = host(url); val p = runCatching { URI(url).path ?: "" }.getOrDefault("")
        return when {
            h.endsWith("imdb.com") -> p.contains("/title/tt")
            h.endsWith("themoviedb.org") -> p.startsWith("/movie/") || p.startsWith("/tv/")
            h.endsWith("rottentomatoes.com") -> p.startsWith("/m/") || p.startsWith("/tv/")
            h.endsWith("letterboxd.com") -> p.contains("/film/")
            h == "boxd.it" -> p.length > 1
            h.contains("moctale") -> p.length > 1
            else -> false
        }
    }

    /** A film page's link somewhere in shared text, if there is one. */
    fun movieIn(text: String?): String? = parseUrl(text)?.takeIf(::isMovie)
    /** The same for a film's or a shop's page: some apps share those as a picture with the link beside it. */
    fun pageIn(text: String?): String? = parseUrl(text)?.takeIf { isMovie(it) || Shop.name(it) != null }

    /** A message rather than a link: no link in it, or a link beside something with a day and a time (an invitation with its map). */
    fun isWords(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        if (parseUrl(text) == null) return true
        if (pageIn(text) != null) return false
        return com.stickerbook.app.dates.Finder.text(text.replace(Regex("""https?://\S+"""), " "), java.time.LocalDateTime.now())?.time != null
    }

    /** A page's title, unless it's only the title of a "checking your browser" or error page. */
    fun usableTitle(t: String?): String? = t?.trim()?.takeIf {
        it.isNotEmpty() && !Regex("""^(just a moment|attention required|access denied|robot check|are you a robot|403|404|429|503|error)\b""", RegexOption.IGNORE_CASE).containsMatchIn(it)
    }

    fun typeOf(url: String, ogType: String?, hasPrice: Boolean = false): String {
        val h = host(url); val p = runCatching { URI(url).path ?: "" }.getOrDefault("")
        val o = ogType?.lowercase() ?: ""
        return when {
            isMovie(url) -> "Movie"
            Regex("""(^|\.)(youtube\.com|youtu\.be|vimeo\.com|dailymotion\.com|tiktok\.com)$""").containsMatchIn(h) || o.startsWith("video") || (h.endsWith("instagram.com") && p.startsWith("/reel")) -> "Video"
            Regex("""(^|\.)(spotify\.com|music\.apple\.com|soundcloud\.com|jiosaavn\.com|gaana\.com|wynk\.in|music\.amazon\.(in|com|co\.uk))$""").containsMatchIn(h) || o.startsWith("music") -> "Music"
            h == "maps.app.goo.gl" || h.startsWith("maps.google.") || (h.startsWith("google.") && p.startsWith("/maps")) || h == "goo.gl" && p.startsWith("/maps") || h.endsWith("zomato.com") -> "Place"
            Shop.name(url) != null || o.contains("product") || hasPrice -> "Product"
            o == "article" || Regex("""(^|\.)(medium\.com|substack\.com|wikipedia\.org)$""").containsMatchIn(h) || h.startsWith("blog.") || p.contains("/blog/") -> "Article"
            else -> "Link"
        }
    }

    /** A first title made from the link itself, shown until the real one arrives. */
    fun guessTitle(url: String): String {
        val h = host(url); val u = runCatching { URI(url) }.getOrNull(); val p = u?.path ?: ""
        if (h.contains("youtu")) return if (p.contains("/shorts/")) "YouTube Short" else "YouTube video"
        if (h.contains("spotify")) return Regex("""^/(track|album|playlist|episode|show|artist)/""").find(p)?.let { "Spotify " + it.groupValues[1] } ?: "Spotify"
        if (h.endsWith("instagram.com")) return when { p.startsWith("/p/") -> "Instagram post"; p.startsWith("/reel") -> "Instagram reel"; else -> p.split('/').firstOrNull { it.isNotEmpty() }?.let { "@$it" } ?: "Instagram" }
        Regex("""/place/([^/]+)""").find(p)?.let { return runCatching { URLDecoder.decode(it.groupValues[1], "UTF-8") }.getOrDefault(it.groupValues[1]) }
        val skip = Regex("""^(dp|p|s|amp|index|watch|item|product|products|en|in|us)$""", RegexOption.IGNORE_CASE)
        val best = p.split('/').filter { it.isNotEmpty() }
            .map { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it).replace(Regex("""\.(html?|php|aspx?)$""", RegexOption.IGNORE_CASE), "") }
            .filter { !skip.matches(it) && !Regex("""^[\da-f]{8,}$""", RegexOption.IGNORE_CASE).matches(it) && it.any { c -> c.isLetter() } }
            .maxByOrNull { s -> s.count { it == '-' || it == '_' || it == ' ' } }
        if (best != null && best.any { it == '-' || it == '_' || it == ' ' }) {
            val w = best.replace(Regex("""[-_+]+"""), " ").replace(Regex("""\s+"""), " ").trim()
            if (w.length > 3) return w.take(70).replaceFirstChar { it.uppercase() }
        }
        return siteName(url, null)
    }

    // ---------- fetching ----------
    private fun open(url: String, accept: String): HttpURLConnection? {
        var u = url
        repeat(6) {
            val c = (URL(u).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 8000; readTimeout = 9000
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", accept)
                setRequestProperty("Accept-Language", "en-IN,en;q=0.9")
            }
            val code = c.responseCode
            if (code in 300..399) { val loc = c.getHeaderField("Location") ?: return null; c.disconnect(); u = URL(URL(u), loc).toString(); return@repeat }
            if (code !in 200..299) { c.disconnect(); return null }
            return c
        }
        return null
    }

    private fun readText(c: HttpURLConnection, max: Int): String {
        val cs = Regex("""charset=([\w-]+)""", RegexOption.IGNORE_CASE).find(c.contentType ?: "")?.groupValues?.get(1) ?: "UTF-8"
        val out = ByteArrayOutputStream(); val buf = ByteArray(16384)
        c.inputStream.use { ins -> while (out.size() < max) { val n = ins.read(buf); if (n < 0) break; out.write(buf, 0, n) } }
        return runCatching { String(out.toByteArray(), charset(cs)) }.getOrElse { String(out.toByteArray()) }
    }

    fun decode(s: String?): String? {
        if (s == null) return null
        var t = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
        t = Regex("""&#(x?)([0-9a-fA-F]+);""").replace(t) { m ->
            runCatching { String(Character.toChars(m.groupValues[2].toInt(if (m.groupValues[1].isNotEmpty()) 16 else 10))) }.getOrDefault("")
        }
        return t.replace(Regex("""\s+"""), " ").trim().ifEmpty { null }
    }

    private fun youtubeId(url: String): String? {
        val u = runCatching { URI(url) }.getOrNull() ?: return null
        val h = host(url)
        if (h == "youtu.be") return u.path?.trim('/')?.takeIf { it.isNotEmpty() }
        if (!h.endsWith("youtube.com")) return null
        Regex("""(^|&)v=([\w-]{6,})""").find(u.rawQuery ?: "")?.let { return it.groupValues[2] }
        return Regex("""^/(shorts|embed|live)/([\w-]{6,})""").find(u.path ?: "")?.groupValues?.get(2)
    }

    /** Reads the page's own description of itself. null if the page can't be read at all. */
    suspend fun fetch(url: String): Meta? = withContext(Dispatchers.IO) {
        // YouTube answers simply through oEmbed
        youtubeId(url)?.let { id ->
            val title = runCatching {
                open("https://www.youtube.com/oembed?format=json&url=" + java.net.URLEncoder.encode(url, "UTF-8"), "application/json")
                    ?.let { JSONObject(readText(it, 64_000)) }
            }.getOrNull()
            return@withContext Meta(
                title?.optString("title")?.ifBlank { null }, title?.optString("author_name")?.ifBlank { null }?.let { "by $it" },
                "YouTube", "https://i.ytimg.com/vi/$id/hqdefault.jpg", "https://www.youtube.com/s/desktop/favicon.ico", 0xFFFF0033.toInt(), "Video",
            )
        }
        val c = runCatching { open(url, "text/html,application/xhtml+xml") }.getOrNull() ?: return@withContext null
        val final = c.url.toString()
        if (c.contentType?.contains("html", true) == false) { c.disconnect(); return@withContext null }
        // Flipkart says the price at the very end of more than a million characters
        val html = runCatching { readText(c, if (Shop.name(final) != null) 3_000_000 else 700_000) }.getOrNull() ?: return@withContext null
        val head = html.substringBefore("</head>", html.take(300_000))
        val metas = HashMap<String, String>()
        for (tag in Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE).findAll(head)) {
            val a = attrs(tag.value)
            val k = (a["property"] ?: a["name"] ?: a["itemprop"])?.lowercase() ?: continue
            val v = a["content"] ?: continue
            if (k !in metas) metas[k] = v
        }
        val links = Regex("""<link\b[^>]*>""", RegexOption.IGNORE_CASE).findAll(head).map { attrs(it.value) }.toList()
        val titleTag = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE).find(head)?.groupValues?.get(1)
        val abs = { x: String? -> x?.let { runCatching { URL(URL(final), decode(it)!!).toString() }.getOrNull() } }
        val title = decode(metas["og:title"] ?: metas["twitter:title"] ?: titleTag)
        val desc = decode(metas["og:description"] ?: metas["twitter:description"] ?: metas["description"])
        val image = abs(metas["og:image:secure_url"] ?: metas["og:image"] ?: metas["og:image:url"] ?: metas["twitter:image"] ?: metas["twitter:image:src"]
            ?: links.firstOrNull { it["rel"]?.contains("image_src") == true }?.get("href"))
        val iconLink = links.filter { (it["rel"] ?: "").contains("icon", true) && it["href"] != null }
            .maxByOrNull { l -> if ((l["rel"] ?: "").contains("apple", true)) 1000 else Regex("""(\d+)x""").find(l["sizes"] ?: "")?.groupValues?.get(1)?.toIntOrNull() ?: 16 }
        val icon = abs(iconLink?.get("href")) ?: runCatching { URL(URL(final), "/favicon.ico").toString() }.getOrNull()
        val color = metas["theme-color"]?.let { runCatching { Color.parseColor(it.trim()) }.getOrNull() }
        val hasPrice = metas.keys.any { it.contains("price") }
        val type = typeOf(final, metas["og:type"], hasPrice).let { if (it == "Link") typeOf(url, metas["og:type"], hasPrice) else it }
        if (type == "Movie") {
            // the poster and the film's own name, from the page's structured data (og:image is often a wide backdrop)
            val film = movieData(html)
            val poster = abs(film?.first)?.let { bigPoster(it) } ?: image?.let { bigPoster(it) }
            val name = film?.second?.let { n -> film.third?.let { y -> "$n ($y)" } ?: n } ?: title?.let { cleanMovieTitle(it) }
            return@withContext Meta(name, desc, siteName(final, null), poster, icon, color, type)
        }
        if (type == "Product") {
            val p = Shop.product(html, final)
            val price = p?.price ?: Shop.price(metas["product:sale_price:amount"] ?: metas["product:price:amount"] ?: metas["og:price:amount"] ?: metas["price"], metas["product:price:currency"] ?: metas["og:price:currency"] ?: metas["pricecurrency"], final)
            return@withContext Meta(Shop.cleanTitle(p?.title ?: title), desc, siteName(final, decode(metas["og:site_name"])), (abs(p?.photo) ?: image)?.let(Shop::bigPhoto), icon, color, type, price)
        }
        Meta(title, desc, decode(metas["og:site_name"]), image, icon, color, type)
    }

    private val FILM = Regex("Movie|TVSeries|TVSeason|CreativeWorkSeries")

    /** The first thing of this [type] in the page's structured data (JSON-LD). */
    fun structured(html: String, type: Regex): JSONObject? {
        for (m in Regex("""<script[^>]*application/ld\+json[^>]*>([\s\S]*?)</script>""", RegexOption.IGNORE_CASE).findAll(html)) {
            val raw = m.groupValues[1].trim().removePrefix("/* <![CDATA[ */").removeSuffix("/* ]]> */").trim()
            val root = runCatching { org.json.JSONTokener(raw).nextValue() }.getOrNull() ?: continue
            return find(root, type) ?: continue
        }
        return null
    }

    private fun find(x: Any?, type: Regex): JSONObject? = when (x) {
        is JSONObject -> {
            val t = x.opt("@type").let { if (it is org.json.JSONArray) (0 until it.length()).joinToString(",") { i -> it.optString(i) } else it?.toString() ?: "" }
            if (type.containsMatchIn(t)) x
            else find(x.opt("@graph"), type) ?: x.optJSONObject("mainEntity")?.let { find(it, type) }
        }
        is org.json.JSONArray -> (0 until x.length()).firstNotNullOfOrNull { find(x.opt(it), type) }
        else -> null
    }

    /** From JSON-LD: (poster url, name, year) of the Movie / TV series the page is about. */
    private fun movieData(html: String): Triple<String?, String?, String?>? {
        val found = structured(html, FILM) ?: return null
        val img = found.opt("image").let { i ->
            when (i) {
                is String -> i
                is JSONObject -> i.optString("url").ifEmpty { i.optString("contentUrl") }
                is org.json.JSONArray -> (0 until i.length()).map { i.opt(it) }.firstNotNullOfOrNull { x -> (x as? String) ?: (x as? JSONObject)?.optString("url")?.ifEmpty { null } }
                else -> null
            }
        }?.ifEmpty { null }
        val year = (found.optString("datePublished").ifEmpty { found.optString("startDate") }).take(4).takeIf { it.length == 4 && it.all { c -> c.isDigit() } }
        return Triple(img, decode(found.optString("name").ifEmpty { null }), year)
    }

    /** A film's details from its page: "2024 · 2h 11m · Drama, Romance · Dir. Luca Guadagnino" (whatever the page says). */
    suspend fun filmInfo(url: String): String? = withContext(Dispatchers.IO) {
        val html = runCatching { open(url, "text/html,application/xhtml+xml")?.let { readText(it, 1_500_000) } }.getOrNull() ?: return@withContext null
        structured(html, FILM)?.let(::describeFilm)
    }

    fun describeFilm(f: JSONObject): String? {
        fun names(x: Any?): List<String> = when (x) {
            is String -> listOf(x)
            is JSONObject -> listOfNotNull(x.optString("name").ifBlank { null })
            is org.json.JSONArray -> (0 until x.length()).flatMap { names(x.opt(it)) }
            else -> emptyList()
        }
        val year = (f.optString("datePublished").ifEmpty { f.optString("dateCreated") }.ifEmpty { f.optString("startDate") }).take(4).takeIf { it.length == 4 && it.all { c -> c.isDigit() } }
        // ISO 8601 durations: PT2H11M
        val runtime = Regex("""PT(?:(\d+)H)?(?:(\d+)M)?""").find(f.optString("duration"))?.let { r ->
            val h = r.groupValues[1].toIntOrNull() ?: 0; val mi = r.groupValues[2].toIntOrNull() ?: 0
            if (h == 0 && mi == 0) null else if (h == 0) "${mi}m" else if (mi == 0) "${h}h" else "${h}h ${mi}m"
        }
        val genre = names(f.opt("genre")).map { decode(it) ?: it }.take(2).joinToString(", ").ifBlank { null }
        val director = names(f.opt("director")).map { decode(it) ?: it }.take(2).joinToString(", ").ifBlank { null }
        val parts = listOfNotNull(year, runtime, genre, director?.let { "Dir. $it" })
        return parts.joinToString(" · ").ifBlank { null }
    }

    /** Rotten Tomatoes serves small resized posters; the original is wrapped inside the address. */
    fun bigPoster(u: String): String = if (u.contains("resizing.flixster.com") && u.contains("/v2/")) u.substringAfter("/v2/").let { if (it.startsWith("http")) it else u } else u

    /** "Challengers (2024) - The Movie Database (TMDB)" → "Challengers (2024)". */
    fun cleanMovieTitle(t: String): String = t
        .replace(Regex("""\s*[-|–—]\s*(IMDb|The Movie Database.*|TMDB|Rotten Tomatoes|Letterboxd.*|Moctale.*)$""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s*⭐.*$"""), "")
        .replace(Regex("""^Watch\s+""", RegexOption.IGNORE_CASE), "")
        .trim()

    private fun attrs(tag: String): Map<String, String> {
        val m = HashMap<String, String>()
        for (a in Regex("""([\w:-]+)\s*=\s*("([^"]*)"|'([^']*)'|([^\s>]+))""").findAll(tag)) {
            m[a.groupValues[1].lowercase()] = a.groupValues[3].ifEmpty { a.groupValues[4].ifEmpty { a.groupValues[5] } }
        }
        return m
    }

    /** The text at an address, if it answers. */
    suspend fun text(url: String): String? = withContext(Dispatchers.IO) { runCatching { open(url, "application/json")?.let { readText(it, 2_000_000) } }.getOrNull() }

    /** Downloads a picture, scaled down to at most [max] px on its long side. */
    suspend fun image(url: String, max: Int = 1200): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val c = open(url, "image/*") ?: return@runCatching null
            val bytes = c.inputStream.use { ins ->
                val out = ByteArrayOutputStream(); val buf = ByteArray(16384)
                while (out.size() < 8_000_000) { val n = ins.read(buf); if (n < 0) break; out.write(buf, 0, n) }
                out.toByteArray()
            }
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
            if (o.outWidth <= 0) return@runCatching null
            var s = 1; while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= max) s *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })
        }.getOrNull()
    }
}
