package com.stickerbook.app.todo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** One thing to do today. routine = comes back un-ticked every morning. */
data class Task(val id: String, val title: String, val done: Boolean, val routine: Boolean)

/**
 * The to-do list, shared by the home screen widget and the Tasks app. Kept in one small JSON file.
 * A new day starts fresh: routine tasks are un-ticked, and one-off tasks you ticked are cleared away.
 */
object TodoStore {
    private val lock = Any()
    private fun file(c: Context) = File(c.filesDir, "todo.json")
    private fun prefs(c: Context) = c.getSharedPreferences("todo", Context.MODE_PRIVATE)
    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun load(c: Context): List<Task> = synchronized(lock) {
        val f = file(c)
        var day = ""
        var list = emptyList<Task>()
        if (f.exists()) {
            runCatching {
                val o = JSONObject(f.readText())
                day = o.optString("day")
                val a = o.optJSONArray("tasks") ?: JSONArray()
                list = (0 until a.length()).map { i ->
                    val t = a.getJSONObject(i)
                    Task(t.getString("id"), t.getString("title"), t.optBoolean("done"), t.optBoolean("routine"))
                }
            }
            if (day != today()) {
                list = list.filter { !it.done || it.routine }.map { it.copy(done = false) }
                write(c, list)
            }
        }
        list
    }

    fun save(c: Context, list: List<Task>) = synchronized(lock) { write(c, list) }

    private fun write(c: Context, list: List<Task>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("title", it.title).put("done", it.done).put("routine", it.routine)) }
        val tmp = File(c.filesDir, "todo.json.tmp")
        tmp.writeText(JSONObject().put("day", today()).put("tasks", a).toString())
        tmp.renameTo(file(c))
    }

    fun newId(): String = UUID.randomUUID().toString()

    fun toggle(c: Context, id: String) = synchronized(lock) {
        write(c, load(c).map { if (it.id == id) it.copy(done = !it.done) else it })
    }

    /** What the widget shows: the chosen text style. */
    fun font(c: Context): String = prefs(c).getString("font", "clean") ?: "clean"
    fun setFont(c: Context, v: String) = prefs(c).edit().putString("font", v).apply()

    /** "auto" follows the phone, or "light" / "dark". */
    fun theme(c: Context): String = prefs(c).getString("theme", "auto") ?: "auto"
    fun setTheme(c: Context, v: String) = prefs(c).edit().putString("theme", v).apply()

    /** The "Done" pill on the widget: when on, ticked tasks are hidden from the widget. */
    fun hideDone(c: Context): Boolean = prefs(c).getBoolean("hideDone", false)
    fun setHideDone(c: Context, v: Boolean) = prefs(c).edit().putBoolean("hideDone", v).apply()
}
