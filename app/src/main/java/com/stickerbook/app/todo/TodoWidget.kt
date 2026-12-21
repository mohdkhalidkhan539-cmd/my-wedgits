package com.stickerbook.app.todo

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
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
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The to-do list on the home screen. The card is drawn as one picture that fits the widget's size
 * (a bigger widget shows more tasks), with invisible tap areas over it:
 * - a task's row ticks it
 * - the switch in the header steps through Today, Upcoming and Anytime (each widget remembers its own)
 * - Add/Edit Task opens the Tasks app; on a widget too small for that button, the rest of the card does
 *
 * Each widget keeps a small state (which list, and a counter). Bumping the counter is what makes a widget
 * that's already showing redraw with the latest tasks.
 */
class TodoWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { Content() }
    }

    @Composable
    private fun Content() {
        val ctx = LocalContext.current
        val state = currentState<Preferences>()
        val list = state[VIEW] ?: Lists.TODAY
        @Suppress("UNUSED_VARIABLE") val rev = state[REV] // read so a bump redraws
        val size = LocalSize.current
        val w = size.width.value.coerceAtLeast(80f)
        val h = size.height.value.coerceAtLeast(80f)
        val tasks = TodoStore.shown(TodoStore.load(ctx), list)
        val g = TodoArt.geo(w, h)
        val shown = TodoArt.lines(tasks, g.maxRows)
        val art = TodoArt.render(ctx, w, h, list, tasks, isDark(ctx))
        val open = actionStartActivity<TodoActivity>(actionParametersOf(LIST to list))

        val root = if (g.button == null) GlanceModifier.fillMaxSize().clickable(open) else GlanceModifier.fillMaxSize()
        Box(root) {
            Image(ImageProvider(art), "To-do list: ${Lists.label(list)}", GlanceModifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            Column(GlanceModifier.fillMaxSize()) {
                var y = 0f
                g.switch?.let { sw ->
                    Spacer(GlanceModifier.height((sw.top - 4f - y).coerceAtLeast(0f).dp))
                    Row {
                        Spacer(GlanceModifier.width((sw.left - 6f).coerceAtLeast(0f).dp))
                        Box(GlanceModifier.width((sw.width() + 12f).dp).height((sw.height() + 8f).dp).clickable(actionRunCallback<SwitchList>())) {}
                    }
                    y = sw.bottom + 4f
                }
                Spacer(GlanceModifier.height((g.rowsTop - y).coerceAtLeast(0f).dp))
                y = g.rowsTop
                shown.forEach { ln ->
                    val t = ln.task
                    if (t != null) {
                        Row(GlanceModifier.height(g.rowH.dp)) {
                            Spacer(GlanceModifier.width(g.card.left.dp))
                            Box(
                                GlanceModifier.width(g.card.width().dp).height(g.rowH.dp)
                                    .clickable(actionRunCallback<ToggleTask>(actionParametersOf(TASK to t.id))),
                            ) {}
                        }
                    } else {
                        Spacer(GlanceModifier.height(g.rowH.dp))
                    }
                    y += g.rowH
                }
                g.button?.let { b ->
                    Spacer(GlanceModifier.height((b.top - 3f - y).coerceAtLeast(0f).dp))
                    Row {
                        Spacer(GlanceModifier.width((b.left - 4f).coerceAtLeast(0f).dp))
                        Box(GlanceModifier.width((b.width() + 8f).dp).height((b.height() + 6f).dp).clickable(open)) {}
                    }
                }
            }
        }
    }

    companion object {
        val TASK = ActionParameters.Key<String>("task")
        /** passed to the Tasks app so it opens on the list the widget shows */
        val LIST = ActionParameters.Key<String>("list")
        val VIEW = stringPreferencesKey("view")
        val REV = intPreferencesKey("rev")

        /** Redraws every to-do widget with the latest tasks (and the time). */
        suspend fun refreshAll(c: Context) {
            val ids = runCatching { GlanceAppWidgetManager(c).getGlanceIds(TodoWidget::class.java) }.getOrDefault(emptyList())
            ids.forEach { id ->
                runCatching {
                    updateAppWidgetState(c, id) { it[REV] = (it[REV] ?: 0) + 1 }
                    TodoWidget().update(c, id)
                }
            }
        }
    }
}

/** A small tap under the finger (widgets can't animate, so the feel does the work). Follows the phone's touch-feedback setting. */
private fun buzz(c: Context, firm: Boolean) {
    runCatching {
        val v = if (android.os.Build.VERSION.SDK_INT >= 31) c.getSystemService(android.os.VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") c.getSystemService(android.os.Vibrator::class.java)
        v.vibrate(android.os.VibrationEffect.createPredefined(if (firm) android.os.VibrationEffect.EFFECT_CLICK else android.os.VibrationEffect.EFFECT_TICK))
    }
}

class ToggleTask : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        buzz(context, firm = true)
        parameters[TodoWidget.TASK]?.let { id -> withContext(Dispatchers.IO) { TodoStore.toggle(context, id) } }
        TodoWidget.refreshAll(context)
    }
}

class SwitchList : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        buzz(context, firm = false)
        updateAppWidgetState(context, glanceId) { it[TodoWidget.VIEW] = Lists.next(it[TodoWidget.VIEW] ?: Lists.TODAY) }
        TodoWidget().update(context, glanceId)
    }
}

/**
 * Keeps the card fresh: redraws at the top of every minute so the time pill, the art's colours and
 * light/dark follow along. It never wakes the phone; it simply catches up when the screen is on.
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
                    TodoWidget.refreshAll(context)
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
