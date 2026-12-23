package com.stickerbook.app.spend

import android.content.Context
import com.stickerbook.app.data.SafeFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** The spending, bills and owed money, shared by the widget and the Spend app, kept in one small file. */
object SpendStore {
    private val lock = Any()
    private fun file(c: Context) = File(c.filesDir, "spend.json")

    /** Everything as it is now. Bills whose day has come since the last time are counted first. */
    fun load(c: Context): Money = synchronized(lock) {
        val saved = SafeFile.read(file(c), ::parse) ?: return@synchronized Money()
        Rules.count(saved, LocalDate.now()).also { if (it != saved) write(c, it) }
    }

    /** Changes what is on the phone right now (the widget may have added something since the app last looked). */
    fun update(c: Context, change: (Money) -> Money): Money = synchronized(lock) {
        // a bill added for today is counted at once
        Rules.count(change(load(c)), LocalDate.now()).also { write(c, it) }
    }

    /** Throws if the text is damaged. */
    private fun parse(text: String): Money {
        val o = JSONObject(text)
        fun <T> list(key: String, one: (JSONObject) -> T): List<T> { val a = o.getJSONArray(key); return List(a.length()) { one(a.getJSONObject(it)) } }
        fun JSONObject.text(key: String) = if (has(key)) getString(key) else null
        return Money(
            list("spends") { Spend(it.getString("id"), it.getString("day"), it.getLong("at"), it.getInt("amount"), it.getString("name"), it.getString("kind"), it.text("bill")) },
            list("bills") {
                Bill(it.getString("id"), it.getString("name"), it.getInt("amount"), it.getBoolean("emi"), it.getInt("day"), it.getInt("months"), it.getInt("paid"),
                    it.getString("from"), it.text("picture"), it.getBoolean("gone"))
            },
            list("owed") { Owed(it.getString("id"), it.getString("name"), it.getString("what"), it.getInt("amount"), it.getBoolean("toMe"), it.getString("day")) },
            list("taps") { Tap(it.getString("id"), it.getString("spend"), it.getInt("amount"), it.getLong("at"), it.getBoolean("quick")) },
        )
    }

    private fun write(c: Context, m: Money) {
        fun <T> list(all: List<T>, one: (T) -> JSONObject) = JSONArray().apply { all.forEach { put(one(it)) } }
        val o = JSONObject()
            .put("spends", list(m.spends) {
                JSONObject().put("id", it.id).put("day", it.day).put("at", it.at).put("amount", it.amount).put("name", it.name).put("kind", it.kind).putOpt("bill", it.bill)
            })
            .put("bills", list(m.bills) {
                JSONObject().put("id", it.id).put("name", it.name).put("amount", it.amount).put("emi", it.emi).put("day", it.day).put("months", it.months).put("paid", it.paid)
                    .put("from", it.from).putOpt("picture", it.picture).put("gone", it.gone)
            })
            .put("owed", list(m.owed) { JSONObject().put("id", it.id).put("name", it.name).put("what", it.what).put("amount", it.amount).put("toMe", it.toMe).put("day", it.day) })
            .put("taps", list(m.taps) { JSONObject().put("id", it.id).put("spend", it.spend).put("amount", it.amount).put("at", it.at).put("quick", it.quick) })
        SafeFile.write(file(c), o.toString())
    }
}
