package com.stickerbook.app.music

import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.emptyPreferences
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.compose
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Builds the real widget and presses it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
@OptIn(ExperimentalGlanceApi::class)
class MusicTapLogicTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()
    private val app: Application get() = RuntimeEnvironment.getApplication()

    private fun clickable(v: View): List<View> =
        (if (v.hasOnClickListeners()) listOf(v) else emptyList()) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { clickable(g.getChildAt(it)) } } ?: emptyList())

    private fun taps(): List<View> {
        val rv = runBlocking { MusicWidget().compose(app, size = DpSize(170.dp, 170.dp), state = emptyPreferences()) }
        return clickable(rv.apply(app, FrameLayout(app)))
    }

    @Test
    fun allowOpensTheAccessPage() {
        val t = taps()
        assertTrue("nothing to tap", t.isNotEmpty())
        t.first().performClick(); shadowOf(Looper.getMainLooper()).idle()
        val i = shadowOf(app).nextStartedActivity
        assertEquals(OpenMusic::class.java.name, i?.component?.className)

        Robolectric.buildActivity(OpenMusic::class.java).create()
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, shadowOf(app).nextStartedActivity?.action)
    }

    @Test
    fun songOpensItsApp() {
        val player = ComponentName("com.example.player", "com.example.player.Main")
        shadowOf(app.packageManager).apply {
            addActivityIfNotPresent(player)
            addIntentFilterForActivity(player, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER); addCategory(Intent.CATEGORY_DEFAULT) })
        }
        shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationListenerAccessGranted(MusicStore.component(app), true)
        MusicStore.save(app, Track(player.packageName, "Song", "Artist", false))
        val t = taps()
        assertEquals("the app and the play key", 2, t.size)
        t.first().performClick(); shadowOf(Looper.getMainLooper()).idle()
        val i = shadowOf(app).nextStartedActivity
        assertEquals("the tap did nothing", OpenMusic::class.java.name, i?.component?.className)
        Robolectric.buildActivity(OpenMusic::class.java).create()
        assertEquals(player, shadowOf(app).nextStartedActivity?.component)
    }

    private fun allowed(t: Track) {
        shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationListenerAccessGranted(MusicStore.component(app), true)
        MusicStore.save(app, t)
    }

    @Test
    fun keyReachesThePlayer() {
        allowed(Track("com.example.player", "Song", "Artist", true, live = true))
        val t = taps()
        assertEquals(2, t.size)
        t[1].performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(null, shadowOf(app).nextStartedActivity)
        assertTrue(shadowOf(app).broadcastIntents.any { it.component?.className?.contains("ActionCallback") == true })
    }

    @Test
    fun keyOpensAClosedPlayer() {
        allowed(Track("com.example.player", "Song", "Artist", false, live = false))
        val t = taps()
        t[1].performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertTrue(shadowOf(app).nextStartedActivity.getBooleanExtra("play", false))
        t[0].performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(false, shadowOf(app).nextStartedActivity.getBooleanExtra("play", false))
    }

    @Test
    fun buttonNeverLiesAboutAPlayerThatIsGone() {
        allowed(Track("com.example.player", "Song", "Artist", true, pos = 5_000, dur = 100_000, live = true))
        runBlocking { MusicHub.playPause(app) } // no player answers here: it must still end, stopped, and say so
        val now = MusicStore.load(app)!!
        assertEquals(false, now.playing); assertEquals(false, now.live)
    }
}
