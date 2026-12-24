package com.stickerbook.app.spend

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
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
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.steps.StepTime
import com.stickerbook.app.todo.Hit
import com.stickerbook.app.todo.isDark
import com.stickerbook.app.todo.widgetBuzz
import com.stickerbook.app.widget.Small
import com.stickerbook.app.widget.SmallArt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * What today cost. A key adds its amount without opening anything, UNDO takes the last one back for ten minutes,
 * the ink key opens the typing screen, and anywhere else opens the Spend app.
 */
class SpendWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { Content() }
    }

    @Composable
    private fun Content() {
        val ctx = LocalContext.current
        @Suppress("UNUSED_VARIABLE") val rev = currentState<Preferences>()[REV] // read so a bump redraws
        val sw = LocalSize.current.width.value.coerceAtLeast(40f); val sh = LocalSize.current.height.value.coerceAtLeast(40f)
        val w = LocalSize.current.width.value.coerceAtLeast(110f)
        val h = LocalSize.current.height.value.coerceAtLeast(56f)
        val v = SpendView.of(SpendStore.load(ctx), System.currentTimeMillis(), LocalDate.now())
        val small = Small.of(sw, sh)
        if (small != null) {
            Box(GlanceModifier.fillMaxSize().clickable(actionStartActivity<OpenScreen>(actionParametersOf(OpenScreen.SCREEN to OpenScreen.SPEND)))) {
                Image(ImageProvider(SmallArt.spend(ctx, sw, sh, small, v.today, isDark(ctx))), "Spent today ${rupees(v.today)}", GlanceModifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            }
            return
        }
        val g = SpendArt.geo(w, h)
        Box(GlanceModifier.fillMaxSize().clickable(actionStartActivity<OpenScreen>(actionParametersOf(OpenScreen.SCREEN to OpenScreen.SPEND)))) {
            Image(ImageProvider(SpendArt.render(ctx, w, h, v, isDark(ctx))), "Spent today ${rupees(v.today)}, this month ${rupees(v.month)}",
                GlanceModifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            // invisible tap areas, each over the key in the picture and up to half way to its neighbour
            g.keys.forEach { k ->
                Hit(k.box.left - 3f, k.box.top - 3f, k.box.width() + 6f, k.box.height() + 6f,
                    if (k.amount == 0) actionStartActivity<OpenScreen>(actionParametersOf(OpenScreen.SCREEN to OpenScreen.SPEND, PAD to true))
                    else actionRunCallback<AddSpend>(actionParametersOf(AMOUNT to k.amount)))
            }
            // it takes back exactly what it says, even if the picture is a little old
            v.undo?.let { u -> Hit(g.undo.left, g.undo.top, g.undo.width(), g.undo.height(), actionRunCallback<UndoSpend>(actionParametersOf(TAP to u.id))) }
        }
    }

    companion object {
        val REV = intPreferencesKey("rev")
        val AMOUNT = ActionParameters.Key<Int>("amount")
        val TAP = ActionParameters.Key<String>("tap")
        /** passed to the Spend app: open the typing screen */
        val PAD = ActionParameters.Key<Boolean>("pad")

        /** Redraws every Spend widget with the latest amounts. */
        suspend fun refreshAll(c: Context) {
            com.stickerbook.app.tv.Tv.look(c) // the pixel man knows it too
            val ids = runCatching { GlanceAppWidgetManager(c).getGlanceIds(SpendWidget::class.java) }.getOrDefault(emptyList())
            ids.forEach { id ->
                runCatching {
                    updateAppWidgetState(c, id) { it[REV] = (it[REV] ?: 0) + 1 }
                    SpendWidget().update(c, id)
                }
            }
        }
    }
}

class AddSpend : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val n = parameters[SpendWidget.AMOUNT] ?: return
        widgetBuzz(context, firm = true)
        com.stickerbook.app.tv.Tv.used(context, com.stickerbook.app.tv.Channel.SPEND)
        withContext(Dispatchers.IO) { SpendStore.update(context) { Rules.tap(it, n, System.currentTimeMillis(), LocalDate.now()) } }
        SpendWidget.refreshAll(context)
        SpendClock.schedule(context) // UNDO goes away ten minutes from now
    }
}

class UndoSpend : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val tap = parameters[SpendWidget.TAP] ?: return
        widgetBuzz(context, firm = false)
        com.stickerbook.app.tv.Tv.used(context, com.stickerbook.app.tv.Channel.SPEND)
        withContext(Dispatchers.IO) { SpendStore.update(context) { Rules.undo(it, tap) } }
        SpendWidget.refreshAll(context)
    }
}

/** Redraws the widget every ten minutes and just after midnight (a new day starts at ₹0). It never wakes the phone. */
object SpendClock {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun pending(c: Context): PendingIntent =
        PendingIntent.getBroadcast(c, 11, Intent(c, SpendTickReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun schedule(c: Context) {
        val now = System.currentTimeMillis()
        c.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC, minOf(now + Rules.UNDO_FOR, StepTime.nextMidnight(now)) + 2_000L, pending(c))
    }

    fun cancel(c: Context) = c.getSystemService(AlarmManager::class.java).cancel(pending(c))

    suspend fun hasWidgets(c: Context): Boolean =
        runCatching { GlanceAppWidgetManager(c).getGlanceIds(SpendWidget::class.java).isNotEmpty() }.getOrDefault(false)
}

class SpendTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val done = goAsync()
        SpendClock.scope.launch {
            try {
                if (SpendClock.hasWidgets(context)) {
                    SpendWidget.refreshAll(context)
                    SpendClock.schedule(context)
                }
            } finally { done.finish() }
        }
    }
}

class SpendWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = SpendWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        SpendClock.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        SpendClock.cancel(context)
    }
}
