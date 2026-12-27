package com.stickerbook.app.todo

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.R
import com.stickerbook.app.data.Library
import com.stickerbook.app.dates.DateWords
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** When a task reminds you. Everything here is worked out from the task and the clock; nothing is kept besides the task itself. */
object Remind {
    const val NO = ""
    const val AT = "at"
    const val TWO = "2h"
    const val DAY = "day"
    private val MORNING = LocalTime.of(9, 0)
    private val EVENING = LocalTime.of(19, 0)
    private const val GONE = 36 * 3_600_000L

    /** Without a time it is nine in the morning. The day before is at the same time, but never at night. */
    fun moment(day: LocalDate, time: LocalTime?, how: String): LocalDateTime? = when (how) {
        AT -> day.atTime(time ?: MORNING)
        TWO -> if (time == null) day.atTime(MORNING) else day.atTime(time).minusHours(2)
        DAY -> day.minusDays(1).atTime(if (time != null && time.hour in 8..20) time else EVENING)
        else -> null
    }
    fun open(day: LocalDate, time: LocalTime?, how: String, now: LocalDateTime) = how == NO || moment(day, time, how)!!.isAfter(now)

    /** [wish] if that is still to come, else the next best. */
    fun best(day: LocalDate, time: LocalTime?, wish: String, now: LocalDateTime): String =
        if (wish == NO) NO else listOf(DAY, TWO, AT).let { it.drop(it.indexOf(wish).coerceAtLeast(0)) }.firstOrNull { open(day, time, it, now) } ?: NO

    private fun LocalDateTime.ms() = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** The next (or just missed) moment of [t], null if there is none. */
    fun at(t: Task, now: Long): Long? {
        if (t.done && !t.routine) return null
        if (t.later > t.told && !t.done) return t.later
        if (t.remind == NO) return null
        val time = DateWords.hour(t.time)
        if (t.routine) {
            val today = java.time.Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
            val how = if (t.remind == DAY) AT else t.remind
            return moment(today, time, how)!!.ms().takeIf { it > t.told && !t.done } ?: moment(today.plusDays(1), time, how)!!.ms()
        }
        val day = DateWords.day(t.due) ?: return null
        return moment(day, time, t.remind)?.ms()?.takeIf { it > t.told }
    }
    fun next(all: List<Task>, now: Long): Long? = all.mapNotNull { at(it, now) }.filter { it > now }.minOrNull()
    fun due(all: List<Task>, now: Long): List<Task> = all.filter { t -> at(t, now)?.let { it <= now && now - it < GONE } == true }
}

/** Gives the reminders: an alarm at the exact minute, and one notification per task. */
object Reminder {
    private const val NOTE = 11
    const val DONE = "done"
    const val LATER = "later"

    private fun pending(c: Context) = PendingIntent.getBroadcast(c, 18, Intent(c, RemindTick::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Sets (or clears) the next alarm, and takes away what needs no reminder any more. Safe to call often. */
    fun schedule(c: Context, now: Long = System.currentTimeMillis()) {
        val all = TodoStore.load(c); val am = c.getSystemService(AlarmManager::class.java)
        val next = Remind.next(all, now)
        when {
            next == null -> am.cancel(pending(c))
            am.canScheduleExactAlarms() -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending(c))
            else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending(c))
        }
        val nm = c.getSystemService(NotificationManager::class.java)
        runCatching { nm.activeNotifications.filter { it.id == NOTE && it.tag != null && all.none { t -> t.id == it.tag && !t.done } }.forEach { nm.cancel(it.tag, NOTE) } }
        TaskPhoto.tidy(c, all)
    }

    suspend fun tell(c: Context, now: Long = System.currentTimeMillis()) {
        val due = Remind.due(TodoStore.load(c), now); val ids = due.map { it.id }.toSet()
        if (ids.isNotEmpty()) {
            TodoStore.update(c) { l -> l.map { if (it.id in ids) it.copy(told = now, later = 0) else it } }
            due.forEach { post(c, it) }
        }
        schedule(c, now)
    }

    private fun post(c: Context, t: Task) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("tasks", "Task reminders", NotificationManager.IMPORTANCE_HIGH))
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        fun key(what: String) = Intent(c, RemindKey::class.java).setAction(what).setData(Uri.parse("task:${t.id}")).let { PendingIntent.getBroadcast(c, 0, it, flags) }
        val open = PendingIntent.getActivity(c, 0, OpenScreen.intent(c, OpenScreen.TASKS).setData(Uri.parse("task:${t.id}")).putExtra(OpenScreen.TASK, t.id), flags)
        val time = DateWords.hour(t.time); val today = LocalDate.now()
        val head = (if (t.routine) today else DateWords.day(t.due))?.let { DateWords.spoken(it, time, today) } ?: "Your task"
        val b = NotificationCompat.Builder(c, "tasks").setSmallIcon(R.drawable.ic_stat_task).setContentTitle(head).setContentText(t.title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOf(t.title, t.place).filter { it.isNotEmpty() }.joinToString("\n")))
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setPriority(NotificationCompat.PRIORITY_HIGH).setContentIntent(open).setAutoCancel(true)
            .addAction(0, "Done", key(DONE)).addAction(0, "Later", key(LATER))
        if (t.place.isNotEmpty()) b.addAction(0, "Map", PendingIntent.getActivity(c, 0, map(t.place), flags))
        TaskPhoto.picture(c, t, 256)?.let { b.setLargeIcon(it) }
        runCatching { nm.notify(t.id, NOTE, b.build()) } // quietly skipped if notifications are off
    }
    fun gone(c: Context, id: String) = c.getSystemService(NotificationManager::class.java).cancel(id, NOTE)
    fun map(place: String): Intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(place))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

/** The minute of a reminder, and after the phone was restarted, its clock was changed or the app was updated. */
class RemindTick : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val done: PendingResult? = goAsync()
        TodoClock.scope.launch { try { Reminder.tell(c.applicationContext) } finally { done?.finish() } }
    }
}

/** Done and Later on a reminder. Later is an hour. */
class RemindKey : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.data?.schemeSpecificPart ?: return; val done: PendingResult? = goAsync(); val app = c.applicationContext
        TodoClock.scope.launch {
            try {
                press(app, id, i.action ?: ""); Reminder.gone(app, id); TodoWidget.refreshAll(app)
            } finally { done?.finish() }
        }
    }
    companion object {
        fun press(c: Context, id: String, what: String, now: Long = System.currentTimeMillis()) {
            TodoStore.update(c) { l -> l.map { if (it.id != id) it else if (what == Reminder.DONE) it.copy(done = true) else it.copy(later = now + 3_600_000L) } }
        }
    }
}

/** The picture of a task: its own, kept in files/tasks, or that of its sticker. */
object TaskPhoto {
    private fun dir(c: Context) = File(c.filesDir, "tasks")
    fun file(c: Context, name: String) = File(dir(c).apply { mkdirs() }, name)

    /** Keeps a copy of [uri]; gives its name, or null if it can't be read. */
    fun keep(c: Context, uri: Uri): String? = runCatching {
        val b = com.stickerbook.app.cut.StickerMaker.decode(c, uri); val name = TodoStore.newId() + ".jpg"
        val flat = android.graphics.Bitmap.createBitmap(b.width, b.height, android.graphics.Bitmap.Config.ARGB_8888).also { android.graphics.Canvas(it).apply { drawColor(-1); drawBitmap(b, 0f, 0f, null) } }
        file(c, name).outputStream().use { flat.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }
        name
    }.getOrNull()

    fun source(c: Context, t: Task): File? = (if (t.photo.isNotEmpty()) file(c, t.photo) else if (t.sticker.isNotEmpty()) Library.fullFile(c, t.sticker) else null)?.takeIf { it.exists() }

    /** At most about [side] pixels long. */
    fun picture(c: Context, t: Task, side: Int): android.graphics.Bitmap? = source(c, t)?.let { read(it, side) }
    fun read(f: File, side: Int): android.graphics.Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
        o.inJustDecodeBounds = false; o.inSampleSize = 1
        while (maxOf(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= side) o.inSampleSize *= 2
        BitmapFactory.decodeFile(f.path, o)
    }.getOrNull()

    /** Photos no task has any more, once an undo is long past. */
    fun tidy(c: Context, all: List<Task>) {
        val used = all.map { it.photo }.toSet(); val old = System.currentTimeMillis() - 86_400_000L
        dir(c).listFiles()?.filter { it.name !in used && it.lastModified() < old }?.forEach { it.delete() }
    }
}
