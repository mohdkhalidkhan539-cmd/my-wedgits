package com.stickerbook.app.music

import android.app.Application
import android.provider.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpenMusicLogicTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()
    @Test
    fun allowOpensNotificationAccess() {
        val app: Application = RuntimeEnvironment.getApplication()
        val a = Robolectric.buildActivity(OpenMusic::class.java).create().get()
        val i = shadowOf(app).nextStartedActivity ?: shadowOf(a).nextStartedActivity
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, i.action)
        assertEquals(null, i.data)
        assertTrue(a.isFinishing)
    }
}
