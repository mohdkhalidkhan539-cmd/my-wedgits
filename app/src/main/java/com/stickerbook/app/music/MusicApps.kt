package com.stickerbook.app.music

import android.content.Context
import android.content.Intent
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.provider.Settings

/** The music app itself: its name, its icon, and how to open it. */
object MusicApps {
    fun label(c: Context, pkg: String): String =
        runCatching { c.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault("Music")

    /** The one-colour version of the icon if the app has one (it takes the widget's ink), else the full icon. */
    fun badge(c: Context, pkg: String): Badge? = runCatching {
        val d = c.packageManager.getApplicationIcon(pkg)
        val one = if (Build.VERSION.SDK_INT >= 33) (d as? AdaptiveIconDrawable)?.monochrome else null
        if (one != null) Badge(one.mutate(), true) else Badge(d, false)
    }.getOrNull()

    class Badge(val icon: Drawable, val oneColour: Boolean)

    fun open(c: Context, pkg: String): Intent? = c.packageManager.getLaunchIntentForPackage(pkg)

    /** The page with this app's notification access switch (or the list of apps, on older phones). */
    fun allow(c: Context): Intent {
        if (Build.VERSION.SDK_INT >= 30) {
            val i = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, MusicStore.component(c).flattenToString())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (i.resolveActivity(c.packageManager) != null) return i
        }
        return Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
