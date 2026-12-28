package com.stickerbook.app.todo

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.stickerbook.app.dates.DateWords
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Task [t] while its page is open. There is no list to choose: its day decides that. */
internal class Draft(val t: Task, val now: LocalDateTime) {
    var title by mutableStateOf(t.title)
    var priority by mutableStateOf(t.priority)
    var time by mutableStateOf(t.time); private set
    var remind by mutableStateOf(t.remind)
    var place by mutableStateOf(t.place)
    var note by mutableStateOf(t.note)
    var steps by mutableStateOf(t.steps)
    var next by mutableStateOf("")
    var photo by mutableStateOf(t.photo)
    var sticker by mutableStateOf(t.sticker)
    /** which part is open to change */
    var open by mutableStateOf("")
    private var list by mutableStateOf(t.list)
    private var routine by mutableStateOf(t.routine)
    private var due by mutableStateOf(t.due)
    private var picked by mutableStateOf(false)

    val today: LocalDate = now.toLocalDate()
    val dated get() = list != Lists.ANYTIME
    val daily get() = routine && list == Lists.TODAY
    val hour: LocalTime? get() = DateWords.hour(time)
    /** Something of Today that is over its day keeps that day until another is picked. */
    val day: LocalDate get() = (if (list == Lists.UPCOMING) DateWords.day(due) else DateWords.day(due)?.takeIf { it < today && t.list == Lists.TODAY && t.time == time && !picked }) ?: today

    fun toggle(part: String) { open = if (open == part) "" else part }

    /** null: no day at all. */
    fun pick(d: LocalDate?) {
        picked = true; routine = false
        if (d == null) { list = Lists.ANYTIME; due = null; return }
        if (d <= today) { list = Lists.TODAY; due = null } else { list = Lists.UPCOMING; due = d.toString() }
        remind = Remind.best(d.coerceAtLeast(today), hour, remind, now)
    }
    fun everyDay() { picked = true; due = null; list = Lists.TODAY; routine = !routine; if (routine) { if (remind == Remind.DAY) remind = Remind.AT } else remind = Remind.best(today, hour, remind, now) }

    fun at(x: String?) {
        // giving something a time is mostly to be reminded of it
        val wish = if (x == null) (if (remind == Remind.TWO) Remind.AT else remind) else if (time == null && remind == Remind.NO) Remind.AT else remind
        time = x; remind = if (daily) wish else Remind.best(day, hour, wish, now)
    }
    /** To the next half hour, or the one before. */
    fun nudge(up: Boolean) {
        val m = (hour ?: return).let { it.hour * 60 + it.minute }
        at(LocalTime.MIN.plusMinutes(((if (up) m / 30 * 30 + 30 else (m + 29) / 30 * 30 - 30) + 1440L) % 1440).toString())
    }

    fun result(): Task {
        var l = list; val tm = if (dated) time else null
        var d = if (l == Lists.UPCOMING) due else null
        if (l == Lists.UPCOMING && d != null && d <= TodoStore.today()) l = Lists.TODAY
        // in Today a day is only kept for what has a time, a reminder or a label on the moodboard
        if (l == Lists.TODAY) d = if (daily || time == null && remind == Remind.NO && sticker.isEmpty()) null else if (t.list == Lists.TODAY && t.due != null) day.toString() else d ?: TodoStore.today()
        if (list == Lists.TODAY && t.due != null && t.sticker.isNotEmpty() && t.list == Lists.TODAY && !daily && !picked) d = t.due
        val at = DateWords.day(d)
        val r = if (!dated) Remind.NO else if (daily) (if (remind == Remind.DAY) Remind.AT else remind) else if (at == null) Remind.NO else remind
        val moved = r != t.remind || d != t.due || tm != t.time || l == Lists.TODAY && daily != t.routine
        return t.copy(
            title = title.trim().ifEmpty { t.title }, list = l, priority = priority, routine = daily, due = d, time = tm, remind = r, note = note.trim(), place = place.trim(), photo = photo, sticker = sticker,
            steps = (steps + Step(next)).map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() },
            // a moment that has passed already isn't told again
            told = if (moved) System.currentTimeMillis() else t.told, later = if (moved) 0 else t.later,
        )
    }
}
