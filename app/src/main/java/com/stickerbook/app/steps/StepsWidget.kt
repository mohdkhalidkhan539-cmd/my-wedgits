package com.stickerbook.app.steps

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.core.app.NotificationCompat
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.R
import com.stickerbook.app.todo.isDark
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Steps today against your goal, in the Dial look. From 2 x 1 cells upward; bigger sizes add the dial, then the
 * last seven days. The whole widget is one tap: it opens the Steps app (which has no icon of its own).
 */
class StepsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        kotlinx.coroutines.withContext(Dispatchers.IO) { StepStore.sample(context) }
        provideContent { Content() }
    }

    @Composable
    private fun Content() {
        val ctx = LocalContext.current
        val state = currentState<Preferences>()
        @Suppress("UNUSED_VARIABLE") val rev = state[REV] // read so a bump redraws
        val size = LocalSize.current
        val w = size.width.value.coerceAtLeast(60f)
        val h = size.height.value.coerceAtLeast(36f)
        val art = StepsArt.render(
            ctx, w, h, StepStore.steps(ctx), StepStore.goal(ctx), StepStore.lastDays(ctx, 7), StepStore.status(ctx), isDark(ctx),
        )
        Box(GlanceModifier.fillMaxSize().clickable(actionStartActivity<OpenScreen>(actionParametersOf(OpenScreen.SCREEN to OpenScreen.STEPS)))) {
            Image(ImageProvider(art), "Steps today", GlanceModifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        }
    }

    companion object {
        val REV = intPreferencesKey("rev")

        /** Reads the sensor, then redraws every Steps widget. */
        suspend fun refreshAll(c: Context) {
            StepStore.sample(c)
            com.stickerbook.app.tv.Tv.look(c) // the pixel man knows it too
            val ids = runCatching { GlanceAppWidgetManager(c).getGlanceIds(StepsWidget::class.java) }.getOrDefault(emptyList())
            ids.forEach { id ->
                runCatching {
                    updateAppWidgetState(c, id) { it[REV] = (it[REV] ?: 0) + 1 }
                    StepsWidget().update(c, id)
                }
            }
        }
    }
}

/** Counts steps every ten minutes while a Steps widget exists (it never wakes the phone for long). */
object StepsClock {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private const val EVERY = 10 * 60_000L

    private fun pending(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, 3, Intent(c, StepsTickReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Once a day, just before midnight, even if the phone is asleep: so today's last steps count for today. */
    private fun midnight(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, 6, Intent(c, StepsTickReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val now = System.currentTimeMillis()
        val day = StepTime.nextMidnight(now)
        am.setAndAllowWhileIdle(AlarmManager.RTC, minOf(now + EVERY, day + 2_000L), pending(c))
        val last = (day - 30_000L).let { if (it > now + 1_000L) it else StepTime.nextMidnight(day) - 30_000L }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, last, midnight(c))
    }

    fun cancel(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        am.cancel(pending(c)); am.cancel(midnight(c))
    }

    suspend fun hasWidgets(c: Context): Boolean =
        runCatching { GlanceAppWidgetManager(c).getGlanceIds(StepsWidget::class.java).isNotEmpty() }.getOrDefault(false)
}

class StepsTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val done = goAsync()
        StepsClock.scope.launch {
            try {
                if (StepsClock.hasWidgets(context)) {
                    StepsWidget.refreshAll(context)
                    StepsClock.schedule(context)
                }
                StepsNudge.schedule(context)
            } finally { done.finish() }
        }
    }
}

class StepsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = StepsWidget()
    override fun onEnabled(context: Context) { super.onEnabled(context); StepsClock.schedule(context) }
    override fun onDisabled(context: Context) { super.onDisabled(context); StepsClock.cancel(context) }
}

/** An optional afternoon nudge (17:00) if you're behind your goal. */
object StepsNudge {
    private const val NOTE_ID = 8 // 7 is the moodboard's "on unlock" notification

    private fun pending(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, 4, Intent(c, StepsNudgeReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Sets (or clears) the next nudge. Safe to call often: today's stays due until it has been dealt with. */
    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        if (!StepStore.nudge(c)) { am.cancel(pending(c)); return }
        am.setAndAllowWhileIdle(AlarmManager.RTC, StepTime.nextNudge(System.currentTimeMillis(), StepStore.nudged(c)), pending(c))
    }

    fun post(c: Context, left: Int) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("steps", "Steps", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, 5, OpenScreen.intent(c, OpenScreen.STEPS), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(c, "steps")
            .setSmallIcon(R.drawable.ic_stat_steps)
            .setContentTitle("${StepsArt.fmt(left)} steps to your goal")
            .setContentText("A short walk gets you there.")
            .setContentIntent(open).setAutoCancel(true).build()
        runCatching { nm.notify(NOTE_ID, n) } // quietly skipped if notifications are off
    }
}

class StepsNudgeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val done = goAsync()
        StepsClock.scope.launch {
            try {
                if (StepStore.nudge(context)) {
                    val now = System.currentTimeMillis()
                    if (StepTime.nudgeDue(now, StepStore.nudged(context))) {
                        StepStore.setNudged(context, StepTime.key(now))
                        StepStore.sample(context)
                        val left = StepStore.goal(context) - StepStore.steps(context)
                        if (StepStore.goal(context) > 0 && left > 0) StepsNudge.post(context, left)
                    }
                    StepsNudge.schedule(context)
                }
            } finally { done.finish() }
        }
    }
}
