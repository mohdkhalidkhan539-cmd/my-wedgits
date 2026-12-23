package com.stickerbook.app.music

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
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
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.stickerbook.app.todo.isDark
import com.stickerbook.app.todo.widgetBuzz

/**
 * What's playing in any app, or what played last. The key plays and pauses; anywhere else opens that music app.
 * Until notification access is on, the whole widget opens the page to turn it on.
 */
class MusicWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { Content() }
    }

    @Composable
    private fun Content() {
        val ctx = LocalContext.current
        val state = currentState<Preferences>()
        @Suppress("UNUSED_VARIABLE") val rev = state[REV] // read so a bump redraws
        val w = LocalSize.current.width.value.coerceAtLeast(80f)
        val h = LocalSize.current.height.value.coerceAtLeast(40f)
        val allowed = MusicStore.allowed(ctx)
        val t = if (allowed) MusicStore.load(ctx) else null
        val v = when {
            !allowed -> MusicView.ALLOW
            t == null -> MusicView.EMPTY
            else -> MusicView(MusicView.Kind.SONG, t.title, t.artist, t.playing, t.frac(SystemClock.elapsedRealtime()), MusicStore.cover(ctx), MusicApps.badge(ctx, t.pkg))
        }
        val root = GlanceModifier.fillMaxSize().clickable(actionStartActivity<OpenMusic>())
        Box(root) {
            Image(ImageProvider(MusicArt.render(ctx, w, h, v, isDark(ctx))), if (t != null) "${t.title}, ${t.artist}" else v.title, GlanceModifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            // the key, exactly over the one in the picture (a little bigger, so it's easy to hit)
            if (t != null) MusicArt.geo(w, h).key?.let { k ->
                Box(GlanceModifier.fillMaxSize().padding(start = (k.left - 4f).dp, top = (k.top - 4f).dp)) {
                    Box(GlanceModifier.width((k.width() + 8f).dp).height((k.height() + 8f).dp).clickable(
                        // the music app was closed: only opening it is sure to work, so do that and ask it to play
                        if (t.live) actionRunCallback<PlayPause>() else actionStartActivity<OpenMusic>(actionParametersOf(PLAY to true)),
                    )) {}
                }
            }
        }
    }

    companion object {
        val REV = intPreferencesKey("rev")
        /** passed to [OpenMusic]: also start playing */
        val PLAY = ActionParameters.Key<Boolean>("play")

        /** Redraws everything that shows the music: these widgets and the Vinyl ones. */
        suspend fun refreshAll(c: Context) {
            com.stickerbook.app.tv.Tv.look(c) // the pixel man knows it too
            Vinyl.refresh(c)
            val ids = runCatching { GlanceAppWidgetManager(c).getGlanceIds(MusicWidget::class.java) }.getOrDefault(emptyList())
            ids.forEach { id ->
                runCatching {
                    updateAppWidgetState(c, id) { it[REV] = (it[REV] ?: 0) + 1 }
                    MusicWidget().update(c, id)
                }
            }
        }
    }
}

class PlayPause : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        widgetBuzz(context, firm = true)
        MusicHub.playPause(context.applicationContext)
    }
}

class MusicWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = MusicWidget()
}
