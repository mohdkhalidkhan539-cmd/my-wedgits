package com.stickerbook.app.links

import com.stickerbook.app.spend.rupees
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.Locale
import kotlin.math.roundToLong

/** Shops: which links are theirs, and a product's name, price and photo. A price that isn't certain is left out. */
object Shop {
    /** What the page says it sells. */
    data class Found(val title: String?, val price: String?, val photo: String?)

    /** Shop to the names its addresses go by. */
    private val shops = linkedMapOf(
        "Amazon" to "amazon|amzn", "Flipkart" to "flipkart|fkrt", "Myntra" to "myntra|myntr", "Meesho" to "meesho", "Ajio" to "ajio|ajiio", "Nykaa" to "nykaa|nykaafashion|nykaaman",
        "Snapdeal" to "snapdeal", "Tata CLiQ" to "tatacliq", "JioMart" to "jiomart", "Croma" to "croma", "Reliance Digital" to "reliancedigital", "Vijay Sales" to "vijaysales",
        "Blinkit" to "blinkit", "Zepto" to "zepto|zeptonow", "BigBasket" to "bigbasket", "Lenskart" to "lenskart", "Decathlon" to "decathlon", "Pepperfry" to "pepperfry",
        "FirstCry" to "firstcry", "Bewakoof" to "bewakoof", "The Souled Store" to "thesouledstore", "Purplle" to "purplle", "Tira" to "tirabeauty", "Savana" to "savana", "Urbanic" to "urbanic",
        "Etsy" to "etsy", "eBay" to "ebay", "IKEA" to "ikea", "AliExpress" to "aliexpress", "Walmart" to "walmart", "H&M" to "hm", "Zara" to "zara", "Uniqlo" to "uniqlo", "Shein" to "shein",
    )
    private val hosts = shops.mapValues { (_, v) -> Regex("""(^|\.)($v)(\.[a-z]{2,3}){1,2}$""") }
    private val worldwide = setOf("Amazon", "Etsy", "eBay", "IKEA", "AliExpress", "Walmart", "H&M", "Zara", "Uniqlo", "Shein", "Decathlon", "Urbanic", "Savana")
    private val names = (shops.keys + shops.values.flatMap { it.split('|') }).distinct().sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
    private const val TLD = """(?:\.(?:com|in|co\.in|co\.uk|ae))?"""

    /** The shop a link belongs to, or null. */
    fun name(url: String): String? {
        val h = LinkMeta.host(url).lowercase()
        if (h == "a.co") return "Amazon"
        if (h.startsWith("music.")) return null
        return hosts.entries.firstOrNull { it.value.containsMatchIn(h) }?.key
    }

    // ---- prices ----
    private fun signIn(t: String): String? = when {
        '₹' in t || Regex("""\b(Rs|INR)\b""", RegexOption.IGNORE_CASE).containsMatchIn(t) -> "₹"
        '€' in t -> "€"; '£' in t -> "£"; '¥' in t -> "¥"; '$' in t -> "$"
        else -> Regex("""\b(AED|SAR|QAR|SGD|CAD|AUD)\b""").find(t)?.let { it.value + " " }
    }
    private fun signOf(code: String): String? = when (val c = code.trim().uppercase()) {
        "INR", "RS", "RS.", "₹" -> "₹"; "USD", "$" -> "$"; "EUR", "€" -> "€"; "GBP", "£" -> "£"; "JPY", "CNY" -> "¥"
        else -> if (Regex("[A-Z]{3}").matches(c)) "$c " else null
    }
    private fun sellsInRupees(url: String) = LinkMeta.host(url).endsWith(".in") || name(url).let { it != null && it !in worldwide }

    private fun number(t: String): Double? = when {
        Regex("""\d{1,3}(\.\d{3})+(,\d{1,2})?""").matches(t) -> t.replace(".", "").replace(',', '.') // 1.299,00
        Regex("""\d+,\d{1,2}""").matches(t) -> t.replace(',', '.') // 19,99
        else -> t.replace(",", "")
    }.toDoubleOrNull()

    private fun write(sign: String, n: Double): String? {
        val cents = (n * 100).roundToLong()
        if (cents <= 0 || n > 100_000_000) return null
        val whole = cents / 100; val rest = (cents % 100).toInt()
        val figures = if (sign == "₹") rupees(whole.toInt()).removePrefix("₹") else String.format(Locale.US, "%,d", whole)
        return sign + figures + if (rest == 0) "" else String.format(Locale.US, ".%02d", rest)
    }

    /** "2499.00" of a page in rupees → "₹2,499". null when there is no amount, or nobody says whose money it is. */
    fun price(amount: String?, currency: String?, url: String): String? {
        val t = amount?.trim() ?: return null
        if (t.startsWith("-") || t.startsWith("−")) return null
        val n = Regex("""\d[\d.,]*""").find(t)?.value?.trimEnd('.', ',')?.let(::number) ?: return null
        val sign = signIn(t) ?: currency?.let(::signOf) ?: (if (sellsInRupees(url)) "₹" else return null)
        return write(sign, n)
    }

    /** A price without its sign and commas, for typing over. */
    fun figures(price: String): String = price.filter { it.isDigit() || it == '.' }
    /** What was typed, written like the price it replaces. */
    fun typed(old: String, figures: String): String = figures.toDoubleOrNull()?.let { write(old.takeWhile { c -> !c.isDigit() }.ifEmpty { "₹" }, it) } ?: ""

    // ---- names ----
    private val endsWithShop = Regex("""\s*[:|\-–—]\s*(?:www\.)?(?:$names)$TLD\s*(?:[:|].*)?$""", RegexOption.IGNORE_CASE)
    private val startsWithShop = Regex("""^(?:$names)$TLD\s*[:|]\s*""", RegexOption.IGNORE_CASE)
    private val onlyShop = Regex("""^(?:www\.)?(?:$names)$TLD$""", RegexOption.IGNORE_CASE)

    /** A product page's title without what the shop puts around it for search engines. null if nothing of a product is left. */
    fun cleanTitle(title: String?): String? {
        var t = LinkMeta.usableTitle(title)?.replace(Regex("""\s+"""), " ") ?: return null
        if (onlyShop.matches(t)) return null
        val was = t
        t = t.replace(startsWithShop, "")
        t = endsWithShop.replace(t, "")
        Regex("""\s+Price in India\b""", RegexOption.IGNORE_CASE).find(t)?.let { if (it.range.first > 2) t = t.take(it.range.first) }
        val buy = Regex("""^(Buy|Shop)\s+""", RegexOption.IGNORE_CASE)
        if (t != was || buy.containsMatchIn(t)) {
            t = t.replace(buy, "").replace(Regex("""\s+Online(\s+(at|in|for|from)\b.*|\s*)$""", RegexOption.IGNORE_CASE), "")
            t = t.replace(Regex("""\s+-\s+[^-]* for (Men|Women|Boys|Girls|Unisex|Kids)\b[\s\d]*$""", RegexOption.IGNORE_CASE), "")
        }
        t = t.trim(' ', '-', '|', ':', ',')
        return t.takeIf { it.any(Char::isLetter) && !onlyShop.matches(it) && !it.startsWith("online shopping", true) }
    }

    /** What fits on a pack: a long title up to its first stop. */
    fun short(title: String): String {
        val t = title.trim()
        if (t.length <= 30) return t
        var s = Regex("""[,|(\[;]| [-–—:] | with | for """, RegexOption.IGNORE_CASE).findAll(t).firstOrNull { it.range.first >= 8 }?.let { t.take(it.range.first).trim() } ?: t
        if (s.length > 52) s = s.take(53).substringBeforeLast(' ', s.take(52)).trimEnd(' ', ',', '-')
        return s
    }

    /** The product's name, when the shop's app writes it beside the link it shares. */
    fun nameInShare(text: String?): String? {
        val i = RegexOption.IGNORE_CASE
        var t = (text ?: return null).replace(Regex("""https?://\S+""", i), " ").replace(Regex("""\s+"""), " ").trim()
        t = t.replace(Regex("""^(hey|hi|hello)\b[\s!,.]*""", i), "")
        t = t.replace(Regex("""^(please )?(check (this|these|it) out|check out( this| these)?|(take|have) a look at( this| these)?|look at( this| these)?|look what i found|i( just)? found( this| these)?)\b""", i), "").trim()
        t = t.replace(Regex("""^((amazing|awesome|great|cool|nice|new) )?(product|item|deal|find)\b""", i), "").trim()
        t = t.replace(Regex("""^(on|at|from|in) (the )?(?:$names)$TLD( app| shopping app)?\b""", i), "")
        t = t.replace(Regex("""\s(on|at|from) (the )?(?:$names)$TLD( app| shopping app)?[\s!.:]*$""", i), "")
        t = t.trim(' ', ':', '!', '.', ',', '-')
        return cleanTitle(t)?.takeIf { it.length in 4..200 }
    }

    // ---- the page ----
    private fun text(x: Any?): String? = when (x) { null, JSONObject.NULL -> null; is String, is Number -> x.toString().ifBlank { null }; else -> null }
    private fun each(x: Any?): List<Any> = when (x) { null, JSONObject.NULL -> emptyList(); is JSONArray -> (0 until x.length()).mapNotNull { x.opt(it) }; else -> listOf(x) }

    private fun offer(x: Any?, url: String): String? = each(x).filterIsInstance<JSONObject>().firstNotNullOfOrNull { o ->
        price(text(o.opt("price")) ?: text(o.opt("lowPrice")), text(o.opt("priceCurrency")), url) ?: offer(o.opt("priceSpecification"), url) ?: offer(o.opt("offers"), url)
    }
    private fun photo(x: Any?): String? = each(x).firstNotNullOfOrNull { i -> text(i) ?: (i as? JSONObject)?.let { o -> photo(o.opt("url")) ?: text(o.opt("contentUrl")) } }

    /** What a page tells search engines about the product it sells. */
    fun product(html: String, url: String): Found? {
        val p = LinkMeta.structured(html, PRODUCT) ?: return null
        val sizes = each(p.opt("hasVariant")).filterIsInstance<JSONObject>() // one product sold in several sizes or colours
        return Found(
            LinkMeta.decode(text(p.opt("name"))),
            offer(p.opt("offers"), url) ?: sizes.firstNotNullOfOrNull { offer(it.opt("offers"), url) },
            photo(p.opt("image")) ?: sizes.firstNotNullOfOrNull { photo(it.opt("image")) },
        )
    }
    private val PRODUCT = Regex("""\b(Product|ProductGroup|IndividualProduct|ProductModel)\b""")

    /** The same picture, as large as the shop has it and over a safe connection (the phone refuses any other). */
    fun bigPhoto(url: String): String {
        val u = if (url.startsWith("http://")) "https://" + url.removePrefix("http://") else url
        val h = runCatching { URI(u).host }.getOrNull() ?: ""
        return when {
            h.endsWith("flixcart.com") -> u.replace(Regex("""/image/\d+/\d+/"""), "/image/832/832/")
            h.endsWith("media-amazon.com") || h.endsWith("ssl-images-amazon.com") -> u.replace(Regex("""\._[^/.]*_(?=\.\w+$)"""), "")
            else -> u
        }
    }
}
