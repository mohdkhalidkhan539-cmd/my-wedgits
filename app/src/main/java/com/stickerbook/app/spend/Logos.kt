package com.stickerbook.app.spend

import org.json.JSONObject
import kotlin.math.min

/**
 * Which app's logo belongs to a bill, going by the name you typed: "Netflix subscription" is Netflix, "Hotstar" is JioHotstar.
 * Strict, because a wrong logo is worse than none.
 */
object Logos {
    private fun set(s: String) = s.split(' ').toSet()
    /** how you pay and for which plan: never part of a company's name */
    private val plan = set("my emi loan subscription subs plan pack autopay recharge postpaid prepaid bill monthly yearly annual premium unlimited membership family student sip payment")
    /** what a bill is for */
    private val things = set(
        "phone mobile iphone ipad tablet laptop macbook computer pc tv camera watch earbuds headphones pro max plus mini air ac conditioner cooler geyser fridge washing machine " +
            "bike car scooter scooty cycle parking petrol fuel home house room flat rent maintenance society hostel mess pg tiffin laundry cook driver maid shop office " +
            "school college tuition coaching course fees exam library gym doctor medicine insurance policy mutual fund savings donation tax gift bank credit card personal gold " +
            "internet wifi broadband fiber fibre dth cable electricity light water gas cylinder milk newspaper",
    )
    /** products of their own behind a company's name, so never left out: Apple Music is not Apple */
    private val products = set("music video videos games 365")
    private val ordinary = plan + things + products
    /** apps every phone has under an ordinary name: never what a bill is called after */
    private val plain = ordinary + set("google clock files notes messages contacts calendar settings weather maps gallery browser recorder calculator health store")
    /** what companies add to their name for their own app: MyJio, Airtel App, HDFC Bank, Bajaj Finance, YONO SBI */
    private val added = set("my app bank store shop india mobile banking finance finserv yono")

    private fun words(s: String) = Regex("[\\p{L}\\p{N}]+").findAll(s.lowercase()).map { if (it.value == "yt") "youtube" else it.value }.toList()
    /** an app's name, also split at its capitals: JioHotstar is two words */
    private fun appWords(s: String) = words(s.replace(Regex("(?<=\\p{Ll})(?=\\p{Lu})"), " "))

    /** A way to read what you typed. [sure]: so much is left out that only the company's own app will do. */
    private class Reading(val words: List<String>, val sure: Boolean)

    /** What you typed without the words that name no company, the fuller one first. */
    private fun names(all: List<String>): List<Reading> {
        val named = all.filter { it !in plan && (!it[0].isDigit() || it in products) }
        return listOf(Reading(named, false), Reading(named.filter { it !in things }, true)).distinctBy { it.words }
            // what is left of "iPhone X" is no name, what is left of "X Premium" is
            .filter { r -> r.words.sumOf { it.length } > 2 || r.words.firstOrNull() == all[0] }
    }

    private fun readings(bill: String): List<Reading> {
        val all = words(bill)
        if (all.all { w -> w in ordinary || w.all { it.isDigit() } }) return emptyList()
        return (listOf(Reading(all, false)) + names(all)).distinctBy { it.words }
    }

    /** What to ask the search for, the fuller name first; nothing for ordinary words. */
    fun terms(bill: String): List<String> {
        val all = readings(bill).ifEmpty { return emptyList() }
        return names(all[0].words).ifEmpty { all }.map { it.words.joinToString(" ") }.filter { it.length > 1 }
    }

    private fun own(name: List<String>) = name.filter { it !in added }.joinToString("")
    private fun same(typed: List<String>, app: List<String>) = typed.joinToString("") == app.joinToString("") || own(typed).let { it.isNotEmpty() && it == own(app) }

    /** Where [part] is made of whole neighbouring words of [whole], however the spaces fall; null if it isn't. */
    private fun at(whole: List<String>, part: String): Int? {
        val ends = whole.runningFold(0) { n, w -> n + w.length }
        val t = whole.joinToString("")
        return ends.firstOrNull { t.startsWith(part, it) && it + part.length in ends }
    }

    /** An app to choose from: the words of its name, and how many people rated it. */
    private class App<T>(val it: T, val name: List<String>, val ratings: Int)

    /** How much of the longer name the shorter one is, when it stands inside it; else 0. */
    private fun near(typed: List<String>, app: App<*>): Float {
        val t = typed.joinToString(""); val a = app.name.joinToString("")
        val inside = if (a.length > t.length) t.length > 1 && app.ratings >= 10_000 && at(app.name, t) != null
        // a one or two letter name (X) only counts as the first word, and Amazon Music is not Amazon
        else at(typed, a).let { it != null && (it == 0 || a.length > 2) } && typed.none { it in products && it !in app.name }
        return if (inside) min(t.length, a.length).toFloat() / maxOf(t.length, a.length) else 0f
    }

    /** The one of [apps] that [bill] is called after: with that very name, or else the one [choose] picks of those that come near it. */
    private fun <T> pick(bill: String, apps: List<App<T>>, choose: (List<Pair<T, Float>>) -> T): T? = readings(bill).firstNotNullOfOrNull { r ->
        apps.find { same(r.words, it.name) }?.it ?: run {
            val near = if (r.sure) emptyList() else apps.map { it.it to near(r.words, it) }.filter { it.second > 0f }
            // Adobe could be any of its apps
            if (near.isEmpty() || (r.words.size == 1 && near.size > 2)) null else choose(near)
        }
    }

    /** The one of the phone's [apps] that [bill] is called after, if any. */
    fun <T> best(bill: String, apps: List<T>, label: (T) -> String): T? =
        pick(bill, apps.map { App(it, appWords(label(it)), Int.MAX_VALUE) }.filter { a -> a.name.any { it !in plain } }) { near -> near.maxBy { it.second }.first }

    /** The logo's address in an answer from Apple's public app search: a well known app with this name, or null. */
    fun search(bill: String, json: String): String? {
        val list = runCatching { JSONObject(json).getJSONArray("results") }.getOrNull() ?: return null
        // "Spotify: Music and Podcasts" is called Spotify
        val known = (0 until list.length()).map { list.getJSONObject(it) }.filter { it.optInt("userRatingCount") >= 1000 && it.optString("artworkUrl512").startsWith("https://") }
            .map { App(it.getString("artworkUrl512"), appWords(it.optString("trackName").split(": ", " - ", " – ", ", ").first()), it.optInt("userRatingCount")) }
            .filter { a -> a.name.any { it !in ordinary } }
        return pick(bill, known) { near -> near.first().first } // the search itself puts the likeliest first
    }
}
