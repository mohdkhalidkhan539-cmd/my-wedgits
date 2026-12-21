package com.stickerbook.app.todo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

/** The three lists, in the order the widget's switch steps through them. */
object Lists {
    const val TODAY = "today"
    const val UPCOMING = "upcoming"
    const val ANYTIME = "anytime"
    val all = listOf(TODAY, UPCOMING, ANYTIME)
    fun label(l: String) = when (l) { UPCOMING -> "Upcoming"; ANYTIME -> "Anytime"; else -> "Today" }
    fun next(l: String) = all[(all.indexOf(l).coerceAtLeast(0) + 1) % all.size]
}

/**
 * One thing to do.
 * list: today / upcoming / anytime. priority: shown first, with a coral mark.
 * routine: a Today task that comes back un-ticked every morning. due: yyyy-MM-dd, for Upcoming (moves to Today that day).
 */
data class Task(
    val id: String,
    val title: String,
    val done: Boolean = false,
    val routine: Boolean = false,
    val list: String = Lists.TODAY,
    val priority: Boolean = false,
    val due: String? = null,
)

/**
 * The to-do lists, shared by the home screen widget and the Tasks app, kept in one small JSON file.
 * Each new day: Upcoming tasks that are due move to Today, routine tasks are un-ticked, and other
 * ticked tasks are cleared away.
 */
object TodoStore {
    private val lock = Any()
    private fun file(c: Context) = File(c.filesDir, "todo.json")
    private val dayFmt get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    fun today(): String = dayFmt.format(Date())

    fun load(c: Context): List<Task> = synchronized(lock) {
        val f = file(c)
        if (!f.exists()) return@synchronized emptyList()
        var day = ""
        var list = emptyList<Task>()
        runCatching {
            val o = JSONObject(f.readText())
            day = o.optString("day")
            val a = o.optJSONArray("tasks") ?: JSONArray()
            list = (0 until a.length()).map { i ->
                val t = a.getJSONObject(i)
                Task(
                    id = t.getString("id"), title = t.getString("title"),
                    done = t.optBoolean("done"), routine = t.optBoolean("routine"),
                    list = t.optString("list", Lists.TODAY).ifEmpty { Lists.TODAY },
                    priority = t.optBoolean("priority"),
                    due = t.optString("due").ifEmpty { null },
                )
            }
        }
        val now = today()
        if (day != now) {
            list = list.mapNotNull { t ->
                when {
                    t.done && !t.routine -> null
                    t.list == Lists.UPCOMING && t.due != null && t.due <= now -> t.copy(list = Lists.TODAY, done = false)
                    else -> t.copy(done = false)
                }
            }
            write(c, list)
        }
        list
    }

    fun save(c: Context, list: List<Task>) = synchronized(lock) { write(c, list) }

    private fun write(c: Context, list: List<Task>) {
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("title", it.title).put("done", it.done).put("routine", it.routine)
                .put("list", it.list).put("priority", it.priority).put("due", it.due ?: ""))
        }
        val tmp = File(c.filesDir, "todo.json.tmp")
        tmp.writeText(JSONObject().put("day", today()).put("tasks", a).toString())
        tmp.renameTo(file(c))
    }

    fun newId(): String = UUID.randomUUID().toString()

    fun toggle(c: Context, id: String) = synchronized(lock) {
        write(c, load(c).map { if (it.id == id) it.copy(done = !it.done) else it })
    }

    /**
     * A list as it's shown: priority first, then the rest; Upcoming by date; ticked tasks last.
     * Order within each group is the order you added them.
     */
    fun shown(all: List<Task>, list: String): List<Task> =
        all.filter { it.list == list }.sortedWith(
            compareBy<Task> { it.done }
                .thenBy { if (list == Lists.UPCOMING) (it.due ?: "9999") else "" }
                .thenBy { !it.priority },
        )

    /** "Today", "Tomorrow", "Tue" within a week, else "28 Dec". */
    fun dueLabel(due: String?): String? {
        if (due == null) return null
        val d = runCatching { dayFmt.parse(due) }.getOrNull() ?: return null
        val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val days = ((d.time - cal.timeInMillis + 43_200_000L) / 86_400_000L).toInt()
        return when {
            days <= 0 -> "Today"
            days == 1 -> "Tomorrow"
            days < 7 -> SimpleDateFormat("EEE", Locale.getDefault()).format(d)
            else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(d)
        }
    }

    /** A date [days] from today, as stored. */
    fun inDays(days: Int): String = dayFmt.format(Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, days) }.time)
    fun dateOf(y: Int, m: Int, d: Int): String = dayFmt.format(Calendar.getInstance().apply { set(y, m, d) }.time)

    /** Light or dark, the same setting as the Stickerbook moodboard: "auto" follows the phone. */
    fun theme(c: Context): String = c.getSharedPreferences("look", Context.MODE_PRIVATE).getString("theme", "auto") ?: "auto"
}
