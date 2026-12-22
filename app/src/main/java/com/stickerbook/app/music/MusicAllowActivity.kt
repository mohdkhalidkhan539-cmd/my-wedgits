package com.stickerbook.app.music

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast

/**
 * Has no screen of its own: it takes you to the phone's notification access page. The widget can't open that page
 * itself, because from Android 14 a tap may only lead to a screen named exactly, and Settings pages aren't.
 */
class MusicAllowActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        val ours = if (Build.VERSION.SDK_INT >= 30) Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, MusicStore.component(this).flattenToString()) else null
        val app = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        // still here after a first try: that phone's own page for one app may not work, so show the whole list instead
        val p = getSharedPreferences("music", Context.MODE_PRIVATE)
        val again = p.getBoolean("askedAccess", false)
        p.edit().putBoolean("askedAccess", !again).apply()
        val pages = if (again) listOfNotNull(list, ours, app) else listOfNotNull(ours, list, app)
        val opened = pages.any { i -> runCatching { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
        Toast.makeText(this, if (opened) "Turn on “Music widget”" else "Open Settings and search for “notification access”", Toast.LENGTH_LONG).show()
        finish()
    }
}
