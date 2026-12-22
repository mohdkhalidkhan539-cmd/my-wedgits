package com.stickerbook.app.music

import android.content.Context
import android.content.Intent
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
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

    /** Pages with this app's notification access switch, the most dependable first: the list of apps, then its own page. */
    fun allow(c: Context): List<Intent> {
        val me = MusicStore.component(c).flattenToString()
        return listOfNotNull(
            // the extras make most phones scroll to our line and flash it
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).putExtra(":settings:fragment_args_key", me)
                .putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", me) }),
            if (Build.VERSION.SDK_INT >= 30) Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, me) else null,
            Intent(Settings.ACTION_SETTINGS),
        )
    }
}
