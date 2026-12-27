package com.stickerbook.app.todo

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import com.stickerbook.app.Settled
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Reminders come once, at the right minute, and never for something that is done. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemindLogicTest {
    @get:Rule val settled = Settled()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private val day = LocalDate.of(2027, 1, 9)
    private fun ms(d: LocalDate, h: Int, m: Int = 0) = LocalDateTime.of(d, LocalTime.of(h, m)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val t = Task("a", "Wedding", list = Lists.UPCOMING, due = "2027-01-09", time = "19:00", remind = Remind.DAY)

    @Test
    fun theMoment() {
        assertEquals(day.minusDays(1).atTime(19, 0), Remind.moment(day, LocalTime.of(19, 0), Remind.DAY))
        assertEquals("not in the night", day.minusDays(1).atTime(19, 0), Remind.moment(day, LocalTime.of(5, 30), Remind.DAY))
        assertEquals(day.atTime(17, 0), Remind.moment(day, LocalTime.of(19, 0), Remind.TWO)); assertEquals(day.atTime(9, 0), Remind.moment(day, null, Remind.AT))
        assertEquals("the day before is over: two hours", Remind.TWO, Remind.best(day, LocalTime.of(19, 0), Remind.DAY, day.atTime(8, 0)))
        assertEquals(Remind.NO, Remind.best(day, LocalTime.of(19, 0), Remind.DAY, day.atTime(20, 0)))
    }

    @Test
    fun onceAndNotWhenDone() {
        val at = ms(day.minusDays(1), 19)
        assertEquals(at, Remind.next(listOf(t), at - 1000)); assertEquals(listOf(t), Remind.due(listOf(t), at)); assertEquals("the phone was off", 1, Remind.due(listOf(t), at + 3_600_000).size)
        assertTrue(Remind.due(listOf(t.copy(told = at)), at + 5).isEmpty()); assertTrue(Remind.due(listOf(t.copy(done = true)), at).isEmpty()); assertTrue(Remind.due(listOf(t), at + 40 * 3_600_000L).isEmpty())
        val put = t.copy(told = at, later = at + 3_600_000); assertEquals(at + 3_600_000, Remind.next(listOf(put), at + 10))
    }

    @Test
    fun aRoutineEveryDay() {
        val r = Task("r", "Stretch", routine = true, time = "08:00", remind = Remind.AT); val at = ms(day, 8)
        assertEquals(at, Remind.at(r, at - 5)); assertEquals(ms(day.plusDays(1), 8), Remind.at(r.copy(told = at), at + 5)); assertEquals("ticked early", ms(day.plusDays(1), 8), Remind.at(r.copy(done = true), at - 5))
    }

    @Test
    fun nothingIsLostAndOldFilesOpen() {
        val full = t.copy(note = "Gift", place = "Rose Garden", steps = listOf(Step("Buy a gift", true), Step("Iron the shirt")), photo = "x.jpg", sticker = "s", told = 5, later = 7)
        TodoStore.save(ctx, listOf(full)); assertEquals(listOf(full), TodoStore.load(ctx))
        File(ctx.filesDir, "todo.json").writeText("""{"day":"${TodoStore.today()}","tasks":[{"id":"1","title":"Old","done":false,"routine":false,"list":"today","priority":true,"due":""}]}""")
        assertEquals(listOf(Task("1", "Old", priority = true)), TodoStore.load(ctx))
        val r = Task("r", "R", routine = true, done = true, steps = listOf(Step("a", true)))
        assertFalse(TodoStore.rollOver(listOf(r), "2027-01-09")[0].steps[0].done)
    }

    @Test
    fun theNotification() {
        val now = System.currentTimeMillis(); val soon = LocalDateTime.now().plusDays(3).withHour(19).withMinute(0)
        val x = t.copy(due = soon.toLocalDate().toString(), place = "Rose Garden"); TodoStore.save(ctx, listOf(x))
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Reminder.schedule(ctx, now); val at = Remind.at(x, now)!!
        assertEquals(at, shadowOf(ctx.getSystemService(AlarmManager::class.java)).nextScheduledAlarm!!.triggerAtTime)
        runBlocking { Reminder.tell(ctx, at) }
        val nm = shadowOf(ctx.getSystemService(NotificationManager::class.java)); val n = nm.allNotifications.single()
        assertEquals(listOf("Done", "Later", "Map"), n.actions.map { it.title.toString() }); assertEquals("Wedding", n.extras.getCharSequence("android.text").toString())
        assertNull("told only once", shadowOf(ctx.getSystemService(AlarmManager::class.java)).nextScheduledAlarm)
        RemindKey.press(ctx, "a", Reminder.LATER, at); Reminder.schedule(ctx, at); assertEquals(at + 3_600_000, shadowOf(ctx.getSystemService(AlarmManager::class.java)).nextScheduledAlarm!!.triggerAtTime)
        RemindKey.press(ctx, "a", Reminder.DONE); Reminder.schedule(ctx, at); assertTrue(TodoStore.load(ctx)[0].done); assertEquals(0, nm.size())
    }
}
