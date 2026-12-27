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
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.steps.StepTime
import com.stickerbook.app.widget.Small
import com.stickerbook.app.widget.SmallArt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The to-do list on the home screen. The card is drawn as one picture that fits the widget's size
 * (a bigger widget shows more tasks), with invisible tap areas over it:
 * - a task, anywhere on it, ticks it
 * - the slider steps through Today, Upcoming and Anytime (each widget remembers its own)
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
        val sw = size.width.value.coerceAtLeast(40f); val sh = size.height.value.coerceAtLeast(40f)
        Small.of(sw, sh)?.let { small ->
            // too small for the switch between the lists: it always shows today
            val today = TodoStore.shown(TodoStore.load(ctx), Lists.TODAY)
            Box(GlanceModifier.fillMaxSize().clickable(actionStartActivity<OpenScreen>(actionParametersOf(OpenScreen.SCREEN to OpenScreen.TASKS, LIST to Lists.TODAY)))) {
                Image(ImageProvider(SmallArt.tasks(ctx, sw, sh, small, today, isDark(ctx))), "${today.count { !it.done }} tasks left today", GlanceModifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            }
            return
        }
        val w = size.width.value.coerceAtLeast(80f)
        val h = size.height.value.coerceAtLeast(80f)
        val tasks = TodoStore.shown(TodoStore.load(ctx), list)
        val pics = tasks.take(12).filter { TaskPhoto.source(ctx, it) != null }.map { it.id }.toSet()
        val lay = TodoArt.lay(ctx, w, h, list, tasks, pics)
        val g = lay.g
        val art = TodoArt.render(ctx, w, h, list, tasks, isDark(ctx), pics = pics) { TaskPhoto.picture(ctx, it, 120) }
        val open = actionStartActivity<OpenScreen>(actionParametersOf(OpenScreen.SCREEN to OpenScreen.TASKS, LIST to list))

        // anywhere that isn't a task or the slider opens the Tasks app
        Box(GlanceModifier.fillMaxSize().clickable(open)) {
            Image(ImageProvider(art), "To-do list: ${Lists.label(list)}", GlanceModifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            // invisible tap areas, each placed exactly over what the picture draws there
            // in groups: Glance drops everything after the tenth piece of a Box
            lay.rows.chunked(8).forEach { some ->
                Box(GlanceModifier.fillMaxSize()) {
                    some.forEach { r -> Hit(g.rowsLeft - 6f, r.top, g.card.right - g.rowsLeft + 6f, r.bottom - r.top, actionRunCallback<ToggleTask>(actionParametersOf(TASK to r.task.id))) }
                }
            }
            // over their tasks: a step ticks itself, a picture opens its task
            lay.rows.flatMap { r -> r.more.filter { it.step >= 0 }.map { r to it } }.chunked(8).forEach { some ->
                Box(GlanceModifier.fillMaxSize()) {
                    some.forEach { (r, m) -> Hit(g.rowsLeft + 24f, m.top, g.card.right - g.rowsLeft - 24f, m.bottom - m.top, actionRunCallback<ToggleStep>(actionParametersOf(TASK to r.task.id, STEP to m.step))) }
                }
            }
            lay.rows.filter { it.picture != null }.chunked(8).forEach { some ->
                Box(GlanceModifier.fillMaxSize()) {
                    some.forEach { r -> r.picture!!.let { Hit(it.left - 4f, it.top - 3f, it.width() + 14f, it.height() + 6f, actionStartActivity<OpenScreen>(actionParametersOf(OpenScreen.SCREEN to OpenScreen.TASKS, LIST to list, TASK to r.task.id))) } }
                }
            }
            // last, so it wins where they touch
            g.switch?.let { sw -> Hit(sw.left - 4f, sw.top - 4f, sw.width() + 8f, sw.height() + 8f, actionRunCallback<SwitchList>()) }
            g.button?.let { b -> Hit(b.left - 3f, b.top - 3f, b.width() + 6f, b.height() + 6f, open) }
        }
    }

    companion object {
        val TASK = ActionParameters.Key<String>(OpenScreen.TASK)
        val STEP = ActionParameters.Key<Int>("step")
        /** passed to the Tasks app so it opens on the list the widget shows */
        val LIST = ActionParameters.Key<String>("list")
        val VIEW = stringPreferencesKey("view")
        val REV = intPreferencesKey("rev")

        /** Redraws every to-do widget with the latest tasks (and the time). */
        suspend fun refreshAll(c: Context) {
            com.stickerbook.app.tv.Tv.look(c) // the pixel man knows it too
            Reminder.schedule(c) // every change of a task comes past here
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

/** An invisible tap area [w] x [h] dp whose top left is at ([x], [y]) on a widget's card. */
@Composable
internal fun Hit(x: Float, y: Float, w: Float, h: Float, action: androidx.glance.action.Action) {
    Box(GlanceModifier.fillMaxSize().padding(start = x.coerceAtLeast(0f).dp, top = y.coerceAtLeast(0f).dp)) {
        Box(GlanceModifier.width(w.dp).height(h.dp).clickable(action)) {}
    }
}

/** A small tap under the finger (widgets can't animate, so the feel does the work). Follows the phone's touch-feedback setting. */
internal fun widgetBuzz(c: Context, firm: Boolean) {
    runCatching {
        val v = if (android.os.Build.VERSION.SDK_INT >= 31) c.getSystemService(android.os.VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") c.getSystemService(android.os.Vibrator::class.java)
        v.vibrate(android.os.VibrationEffect.createPredefined(if (firm) android.os.VibrationEffect.EFFECT_CLICK else android.os.VibrationEffect.EFFECT_TICK))
    }
}

class ToggleTask : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        widgetBuzz(context, firm = true)
        com.stickerbook.app.tv.Tv.used(context, com.stickerbook.app.tv.Channel.TASKS)
        parameters[TodoWidget.TASK]?.let { id -> withContext(Dispatchers.IO) { TodoStore.toggle(context, id) } }
        TodoWidget.refreshAll(context)
    }
}

class ToggleStep : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        widgetBuzz(context, firm = true)
        com.stickerbook.app.tv.Tv.used(context, com.stickerbook.app.tv.Channel.TASKS)
        val id = parameters[TodoWidget.TASK]; val step = parameters[TodoWidget.STEP]
        if (id != null && step != null) withContext(Dispatchers.IO) { TodoStore.tickStep(context, id, step) }
        TodoWidget.refreshAll(context)
    }
}

class SwitchList : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        widgetBuzz(context, firm = false)
        com.stickerbook.app.tv.Tv.used(context, com.stickerbook.app.tv.Channel.TASKS)
        updateAppWidgetState(context, glanceId) { it[TodoWidget.VIEW] = Lists.next(it[TodoWidget.VIEW] ?: Lists.TODAY) }
        TodoWidget().update(context, glanceId)
    }
}

/**
 * Keeps the card fresh: redraws every ten minutes, and just after midnight for the new day, so the colours and
 * light/dark follow along (ticking a task redraws at once). It never wakes the phone; it simply catches up when the screen is on.
 */
object TodoClock {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun pending(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, 2, Intent(c, TodoTickReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val now = System.currentTimeMillis()
        val next = minOf(now + 10 * 60_000L, StepTime.nextMidnight(now) + 2_000L)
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
