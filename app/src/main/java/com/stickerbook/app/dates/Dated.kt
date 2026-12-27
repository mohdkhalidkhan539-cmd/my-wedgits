package com.stickerbook.app.dates

import android.content.Context
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.LibraryData
import com.stickerbook.app.data.Sticker
import com.stickerbook.app.todo.Lists
import com.stickerbook.app.todo.Task
import com.stickerbook.app.todo.TodoStore
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** What was agreed to about something shared: what, when, where, and when to remind. */
data class Plan(val title: String, val day: LocalDate, val time: LocalTime?, val place: String, val remind: String)

/** A sticker with a date and its task are two sides of one thing: what changes on the task changes the sticker's label. */
object Dated {
    fun task(p: Plan, sticker: String, today: LocalDate): Task = Task(
        TodoStore.newId(), p.title.trim().ifEmpty { p.place.trim().ifEmpty { DateWords.label(p.day) } }, list = if (p.day <= today) Lists.TODAY else Lists.UPCOMING,
        due = p.day.toString(), time = p.time?.toString(), remind = p.remind, place = p.place.trim(), sticker = sticker, told = System.currentTimeMillis(),
    )
    fun label(s: Sticker, p: Plan) = s.copy(day = p.day.toString(), time = p.time?.toString() ?: "", place = p.place.trim(), title = if (s.isLink) s.title else p.title.trim())

    /** What the stickers' labels have to say after the tasks went from [before] to [after]: sticker id to day, time and place. */
    fun changes(before: List<Task>, after: List<Task>, today: String): Map<String, Triple<String, String, String>> {
        val was = before.associateBy { it.id }; val out = HashMap<String, Triple<String, String, String>>()
        // thrown away before its day: it isn't going to happen
        val left = after.map { it.id }.toSet()
        before.filter { it.id !in left && it.sticker.isNotEmpty() && !it.done && (it.due ?: "") >= today }.forEach { out[it.sticker] = Triple("", "", "") }
        for (t in after) {
            val o = was[t.id]
            if (o != null && o.sticker != t.sticker && o.sticker.isNotEmpty() && o.due != null) out[o.sticker] = Triple("", "", "")
            if (t.sticker.isEmpty() || o != null && o.sticker == t.sticker && o.due == t.due && o.time == t.time && o.place == t.place) continue
            if (t.due != null) out[t.sticker] = Triple(t.due, t.time ?: "", t.place) else if (o?.due != null) out[t.sticker] = Triple("", "", "")
        }
        return out
    }
    suspend fun follow(c: Context, before: List<Task>, after: List<Task>) {
        val ch = changes(before, after, TodoStore.today()); if (ch.isEmpty()) return
        Library.update(c) { d -> d.copy(stickers = d.stickers.map { s -> ch[s.id]?.let { (day, time, place) -> s.copy(day = day, time = time, place = place) } ?: s }) }
        com.stickerbook.app.widget.Shuffler.libraryChanged(c)
    }

    /** The sticker the widget shows by itself: today's or tomorrow's, the first to come, until it is over or done. */
    fun first(d: LibraryData, tasks: List<Task>, now: LocalDateTime): Sticker? {
        val done = tasks.filter { it.done }.map { it.sticker }.toSet()
        return d.stickers.filter { s ->
            val day = DateWords.day(s.day) ?: return@filter false; val end = DateWords.hour(s.time)?.let { day.atTime(it).plusHours(1) } ?: day.plusDays(1).atStartOfDay()
            day.minusDays(1) <= now.toLocalDate() && now < end && s.id !in done && d.shows(s)
        }.minByOrNull { it.day + " " + it.time.ifEmpty { "24" } }
    }
}
