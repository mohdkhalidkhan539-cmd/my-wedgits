package com.stickerbook.app.gallery

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import android.appwidget.AppWidgetManager
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.stickerbook.app.widget.Shuffler
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** One icon, every widget in the collection, and light or dark reaching all of them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class GalleryPreviewTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun oneIconAndEveryWidget() {
        val icons = ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(ctx.packageName), 0)
        assertEquals(listOf(com.stickerbook.app.OpenScreen::class.java.name, com.stickerbook.app.listen.ListenTest::class.java.name), icons.map { it.activityInfo.name }) // the second goes with the listening test
        val widgets = ctx.packageManager.queryBroadcastReceivers(Intent("android.appwidget.action.APPWIDGET_UPDATE").setPackage(ctx.packageName), 0).map { it.activityInfo.name }.toSet()
        assertEquals(widgets, COLLECTION.map { ComponentName(ctx, it.widget).className }.toSet())
    }

    /** Light or dark is chosen in the moodboard: every widget on the home screen has to be drawn again. */
    @Test
    fun lightAndDarkReachEveryWidget() = runBlocking {
        // Glance draws through WorkManager, which tests don't start by themselves (and can't name, as it belongs to Glance)
        val config = Class.forName("androidx.work.Configuration\$Builder").let { b -> b.getMethod("build").invoke(b.getDeclaredConstructor().newInstance()) }
        Class.forName("androidx.work.WorkManager").getMethod("initialize", Context::class.java, config.javaClass).invoke(null, ctx, config)
        val home = shadowOf(AppWidgetManager.getInstance(ctx))
        val glance = COLLECTION.filter { GlanceAppWidgetReceiver::class.java.isAssignableFrom(it.widget) }
        // not home.createWidget: that calls the widget without Android's receipt for it, and Glance then fails in the background, in the middle of a later test
        home.setAllowedToBindAppWidgets(true)
        val ids = glance.withIndex().associate { (i, p) -> p.name to 100 + i }
        glance.forEach { assertTrue(AppWidgetManager.getInstance(ctx).bindAppWidgetIdIfAllowed(ids.getValue(it.name), ComponentName(ctx, it.widget))) }
        // as Android announces a new widget
        glance.forEach { p -> ctx.sendBroadcast(Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setComponent(ComponentName(ctx, p.widget)).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(ids.getValue(p.name)))) }
        suspend fun on(p: Piece) = GlanceAppWidgetManager(ctx).getGlanceIds((p.widget.getDeclaredConstructor().newInstance() as GlanceAppWidgetReceiver).glanceAppWidget.javaClass).firstOrNull()
        suspend fun drawn(p: Piece) = getAppWidgetState(ctx, PreferencesGlanceStateDefinition, on(p)!!)[intPreferencesKey("rev")] ?: 0
        withTimeoutOrNull(10_000) { while (glance.any { on(it) == null }) { shadowOf(Looper.getMainLooper()).idle(); delay(50) } }
        assertEquals("not on the home screen", emptyList<String>(), glance.filter { on(it) == null }.map { it.name })
        val before = glance.associateWith { drawn(it) }
        Shuffler.redrawAll(ctx)
        assertEquals("not drawn again", emptyList<String>(), glance.filter { drawn(it) <= before.getValue(it) }.map { it.name })
    }
}
