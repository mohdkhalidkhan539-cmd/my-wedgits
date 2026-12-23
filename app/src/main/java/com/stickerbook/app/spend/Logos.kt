package com.stickerbook.app.spend

import org.json.JSONObject
import kotlin.math.min

/**
 * Which app's logo belongs to a bill, going by the name you typed: "Netflix subscription" is Netflix, "Hotstar" is JioHotstar.
 * Strict, because a wrong logo is worse than none.
 */
object Logos {
    private fun set(s: String) = s.split(' ').toSet()
    private val plan = set("emi loan subscription subs plan pack autopay recharge postpaid prepaid bill monthly yearly premium membership family sip payment")
    private val things = set(
        "phone mobile iphone tablet laptop computer pc tv ac fridge camera watch bike car scooter scooty cycle home house room flat rent hostel mess pg school college " +
            "tuition coaching course fees gym insurance policy mutual fund bank credit card personal gold internet wifi broadband fiber fibre electricity light water gas " +
            "milk newspaper maid music video videos games",
    )
    /** apps every phone has under an ordinary name: never what a bill is called after */
    private val plain = plan + things + set("google clock files notes messages contacts calendar settings weather maps gallery browser recorder calculator health store")

    private fun words(s: String) = Regex("[\\p{L}\\p{N}]+").findAll(s.lowercase()).map { if (it.value == "yt") "youtube" else it.value }.toList()
    /** an app's name, also split at its capitals: JioHotstar is two words */
    private fun appWords(s: String) = words(s.replace(Regex("(?<=\\p{Ll})(?=\\p{Lu})"), " "))

    /** What you typed, then with the words that name no company taken out. */
    private fun readings(bill: String): List<List<String>> {
        val all = words(bill)
        if (all.all { it in plan || it in things }) return emptyList()
        val named = all.filter { it !in plan && !it[0].isDigit() }
        // what is left of "iPhone X" is no name
        return (listOf(all) + listOf(named, named.filter { it !in things }).filter { w -> w.sumOf { it.length } > 2 }).distinct()
    }

    /** Where [part] is made of whole neighbouring words of [whole], however the spaces fall; null if it isn't. */
    private fun at(whole: List<String>, part: String): Int? {
        val ends = whole.runningFold(0) { n, w -> n + w.length }
        val t = whole.joinToString("")
        return ends.firstOrNull { t.startsWith(part, it) && it + part.length in ends }
    }

    /** How close [app] comes to what was typed: 1 is the same name, 0 has nothing to do with it. */
    private fun fit(typed: List<String>, app: List<String>): Float {
        val t = typed.joinToString(""); val a = app.joinToString("")
        if (t.isEmpty() || a.isEmpty()) return 0f
        if (t == a) return 1f
        val inside = if (a.length > t.length) t.length > 1 && at(app, t) != null
        // a one or two letter name (X) only counts as the first word
        else at(typed, a).let { it != null && (it == 0 || a.length > 2) }
        return if (inside) min(t.length, a.length).toFloat() / maxOf(t.length, a.length) else 0f
    }

    /** The one of [apps] that [bill] is called after, if any. */
    fun <T> best(bill: String, apps: List<T>, label: (T) -> String): T? {
        val named = apps.map { it to appWords(label(it)) }.filter { (_, w) -> w.any { it !in plain } }
        return readings(bill).firstNotNullOfOrNull { r -> named.map { (a, w) -> a to fit(r, w) }.filter { it.second > 0f }.maxByOrNull { it.second }?.first }
    }

    /** What to look [bill] up as online; null if it is only ordinary words. */
    fun term(bill: String): String? = readings(bill).let { it.getOrNull(1) ?: it.firstOrNull() }?.joinToString(" ")

    /** The logo's address in an answer from Apple's public app search: a well known app with this name, or null. */
    fun search(bill: String, json: String): String? {
        val list = runCatching { JSONObject(json).getJSONArray("results") }.getOrNull() ?: return null
        val known = (0 until list.length()).map { list.getJSONObject(it) }.filter { it.optInt("userRatingCount") >= 1000 && it.optString("artworkUrl512").startsWith("https://") }
        // "Spotify: Music and Podcasts" is called Spotify
        val named = known.map { it.getString("artworkUrl512") to appWords(it.optString("trackName").split(": ", " - ", " – ", " | ", ", ").first()) }
        return readings(bill).firstNotNullOfOrNull { r ->
            val fits = named.map { (u, w) -> u to fit(r, w) }.filter { it.second > 0f }
            (fits.find { it.second == 1f } ?: fits.firstOrNull())?.first // else the one the search itself puts first
        }
    }
}
