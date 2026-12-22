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
import org.junit.Assert.assertNotNull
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
        assertEquals(MusicAllowActivity::class.java.name, i?.component?.className)

        Robolectric.buildActivity(MusicAllowActivity::class.java).create()
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS, shadowOf(app).nextStartedActivity?.action)
        // still not allowed: the second try shows the whole list
        Robolectric.buildActivity(MusicAllowActivity::class.java).create()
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
        assertNotNull("the tap did nothing", i)
        assertEquals(player, i.component)
    }
}
