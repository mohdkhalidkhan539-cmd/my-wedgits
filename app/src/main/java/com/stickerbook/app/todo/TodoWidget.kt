package com.stickerbook.app.todo

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.width
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Today's to-do list on the home screen. The card is drawn as one picture that fits the widget's size
 * (a bigger widget shows more tasks); invisible tap areas lie over it:
 * a task's circle ticks it, the Done pill hides ticked tasks, and anywhere else opens the Tasks app.
 */
class TodoWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val tasks = withContext(Dispatchers.IO) { TodoStore.load(context) }
        val hideDone = TodoStore.hideDone(context)
        val font = TodoStore.font(context)
        provideContent { Content(tasks, hideDone, font) }
    }

    @Composable
    private fun Content(tasks: List<Task>, hideDone: Boolean, font: String) {
        val ctx = LocalContext.current
        val size = LocalSize.current
        val w = size.width.value.coerceAtLeast(80f)
        val h = size.height.value.coerceAtLeast(80f)
        val g = TodoArt.geo(w, h)
        val shown = TodoArt.lines(tasks, hideDone, g.maxRows)
        val art = TodoArt.render(ctx, w, h, tasks, hideDone, TodoArt.isDark(ctx), font)

        Box(GlanceModifier.fillMaxSize().clickable(actionStartActivity<TodoActivity>())) {
            Image(ImageProvider(art), "To-do list", GlanceModifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            Column(GlanceModifier.fillMaxSize()) {
                var y = 0f
                g.done?.let { d ->
                    Spacer(GlanceModifier.height((d.top - y).coerceAtLeast(0f).dp))
                    Row {
                        Spacer(GlanceModifier.width(d.left.dp))
                        Box(GlanceModifier.width(d.width().dp).height(d.height().dp).clickable(actionRunCallback<ToggleDone>())) {}
                    }
                    y = d.bottom
                }
                Spacer(GlanceModifier.height((g.rowsTop - y).coerceAtLeast(0f).dp))
                shown.forEach { ln ->
                    val t = ln.task
                    if (t != null) {
                        Row(GlanceModifier.height(g.rowH.dp)) {
                            Box(
                                GlanceModifier.width(TodoArt.TICK_ZONE.dp).height(g.rowH.dp)
                                    .clickable(actionRunCallback<ToggleTask>(actionParametersOf(TASK to t.id))),
                            ) {}
                        }
                    } else {
                        Spacer(GlanceModifier.height(g.rowH.dp))
                    }
                }
            }
        }
    }

    companion object {
        val TASK = ActionParameters.Key<String>("task")
    }
}

class ToggleTask : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        parameters[TodoWidget.TASK]?.let { id -> withContext(Dispatchers.IO) { TodoStore.toggle(context, id) } }
        TodoWidget().updateAll(context)
    }
}

class ToggleDone : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        TodoStore.setHideDone(context, !TodoStore.hideDone(context))
        TodoWidget().updateAll(context)
    }
}

/**
 * Keeps the card fresh: redraws at the top of every minute so the time pill, the art colours and
 * light/dark follow the phone. Alarms that would wake the phone are not used; it simply catches up when awake.
 */
object TodoClock {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun pending(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, 2, Intent(c, TodoTickReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val next = (System.currentTimeMillis() / 60_000L + 1) * 60_000L
        am.setAndAllowWhileIdle(AlarmManager.RTC, next, pending(c))
    }

    fun cancel(c: Context) {
        c.getSystemService(AlarmManager::class.java).cancel(pending(c))
    }

    suspend fun hasWidgets(c: Context): Boolean =
        runCatching { GlanceAppWidgetManager(c).getGlanceIds(TodoWidget::class.java).isNotEmpty() }.getOrDefault(false)
}

class TodoTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val done = goAsync()
        TodoClock.scope.launch {
            try {
                if (TodoClock.hasWidgets(context)) {
                    TodoWidget().updateAll(context)
                    TodoClock.schedule(context)
                }
            } finally { done.finish() }
        }
    }
}

class TodoWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = TodoWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        TodoClock.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        TodoClock.cancel(context)
    }
}
