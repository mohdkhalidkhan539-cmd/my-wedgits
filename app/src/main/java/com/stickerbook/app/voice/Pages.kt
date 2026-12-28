package com.stickerbook.app.voice

import android.content.Context
import com.stickerbook.app.data.SafeFile
import com.stickerbook.app.dates.DateWords
import com.stickerbook.app.todo.Lists
import com.stickerbook.app.todo.Remind
import com.stickerbook.app.todo.Task
import com.stickerbook.app.todo.TodoStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Something to do on a page's stub, until it is torn off. day: yyyy-MM-dd, time: HH:mm. */
data class Todo(val text: String, val day: String? = null, val time: String? = null, val words: String = "", val on: Boolean = true)

/**
 * One talk. [id] is the moment it began. [heard]: as the listener wrote it; [said]: the same in English letters.
 * [stage]: 0 its words are only what was caught while speaking, 1 the words are right but not summed up, 2 finished.
 */
data class Page(
    val id: Long, val ms: Long = 0, val heard: String = "", val title: String = "", val short: String = "", val todo: List<Todo> = emptyList(),
    val stage: Int = 0, val tries: Int = 0, /** the stub is gone, with so many tasks */ val torn: Int = -1,
) {
    val said: String by lazy { Latin.of(heard) }
    val at: LocalDateTime get() = LocalDateTime.ofInstant(Instant.ofEpochMilli(id), ZoneId.systemDefault())
    val name: String get() = title.ifEmpty { Sum.first(said) }
    /** how many are waiting on the stub */
    val open: Int get() = if (torn >= 0) 0 else todo.size

    companion object {
        fun length(ms: Long): String = (ms / 1000).let { String.format(Locale.US, "%d:%02d", it / 60, it % 60) }
        /** TODAY 9:14, SUN 18:40, 3 DEC 11:02 */
        fun moment(at: LocalDateTime, today: LocalDate): String {
            val n = ChronoUnit.DAYS.between(at.toLocalDate(), today)
            val day = if (n == 0L) "TODAY" else if (n == 1L) "YESTERDAY" else at.format(DateTimeFormatter.ofPattern(if (n in 2..6) "EEE" else if (at.year == today.year) "d MMM" else "d MMM yy", Locale.ENGLISH)).uppercase()
            return day + at.format(DateTimeFormatter.ofPattern(" H:mm", Locale.ENGLISH))
        }
        fun whole(at: LocalDateTime): String = at.format(DateTimeFormatter.ofPattern("EEEE dd.MM.yy  H:mm", Locale.ENGLISH)).uppercase()
        fun due(t: Todo, today: LocalDate): String {
            val d = DateWords.day(t.day) ?: return ""
            val day = when (ChronoUnit.DAYS.between(today, d)) { 0L -> "TODAY"; 1L -> "TOMORROW"; else -> DateWords.label(d) }
            return listOf(day, t.time?.let(DateWords::time) ?: "").filter { it.isNotEmpty() }.joinToString(" ")
        }

        fun write(all: List<Page>): String = JSONObject().put("pages", JSONArray().apply { all.forEach { p ->
            put(JSONObject().put("id", p.id).put("ms", p.ms).put("heard", p.heard).put("title", p.title).put("short", p.short).put("stage", p.stage).put("tries", p.tries).put("torn", p.torn).put("todo", JSONArray().apply { p.todo.forEach { t ->
                put(JSONObject().put("text", t.text).put("words", t.words).put("on", t.on).apply { t.day?.let { put("day", it) }; t.time?.let { put("time", it) } })
            } }))
        } }).toString()
        fun read(text: String): List<Page> = JSONObject(text).getJSONArray("pages").let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).run {
            Page(getLong("id"), optLong("ms"), optString("heard"), optString("title"), optString("short"), optJSONArray("todo")?.let { l -> (0 until l.length()).map { k -> l.getJSONObject(k).run { Todo(getString("text"), optString("day").ifEmpty { null }, optString("time").ifEmpty { null }, optString("words"), optBoolean("on", true)) } } } ?: emptyList(),
                optInt("stage"), optInt("tries"), optInt("torn", -1))
        } } }
    }
}

/** All pages, newest first, in pages.json; the voices lie in the folder "voice", which Google's backup leaves out (see xml/backup_rules). */
object PageStore {
    private val lock = Any()
    private fun list(c: Context) = File(c.filesDir, "pages.json")
    private fun dir(c: Context) = File(c.filesDir, "voice").apply { mkdirs() }
    fun wav(c: Context, id: Long) = File(dir(c), "$id.wav")
    fun small(c: Context, id: Long) = File(dir(c), "$id.m4a")
    /** the voice of a page, if it's still there */
    fun voice(c: Context, id: Long): File? = small(c, id).takeIf { it.length() > 0 } ?: wav(c, id).takeIf { it.length() > Wav.HEAD }

    fun load(c: Context): List<Page> = synchronized(lock) { SafeFile.read(list(c), Page::read) ?: emptyList() }
    /** Changes what is on the phone right now. */
    fun update(c: Context, change: (List<Page>) -> List<Page>): List<Page> = synchronized(lock) { val was = load(c); change(was).also { if (it != was) SafeFile.write(list(c), Page.write(it)) } }
    fun edit(c: Context, id: Long, change: (Page) -> Page): List<Page> = update(c) { l -> l.map { if (it.id == id) change(it) else it } }
    /** Thrown away for good: the voice too. */
    fun drop(c: Context, id: Long): List<Page> { wav(c, id).delete(); small(c, id).delete(); return update(c) { l -> l.filter { it.id != id } } }

    /** What is ticked on the stub, as tasks. With a day they remind: at their time, else that morning. */
    fun tasks(p: Page, now: LocalDateTime): List<Task> = p.todo.filter { it.on }.map { t ->
        val day = DateWords.day(t.day)?.let { maxOf(it, now.toLocalDate()) }; val time: LocalTime? = DateWords.hour(t.time)
        Task(TodoStore.newId(), t.text, list = if (day != null && day > now.toLocalDate()) Lists.UPCOMING else Lists.TODAY, due = day?.toString(), time = if (day != null) time?.toString() else null, remind = if (day == null) Remind.NO else Remind.best(day, time, Remind.AT, now))
    }
}
