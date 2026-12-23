package com.stickerbook.app.music

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Nothing to see: the widget's tap lands here, and this opens the right place. A widget's tap on another app's page
 * can be lost without a word; a tap on our own always arrives, and here a page that won't open has a next one to try.
 */
class OpenMusic : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.stickerbook.app.tv.Tv.used(this, com.stickerbook.app.tv.Channel.MUSIC)
        val t = MusicStore.load(this)
        if (t != null && intent.getBooleanExtra("play", false)) runCatching { MusicHub.playKey(this) }
        when {
            !MusicStore.allowed(this) -> {
                val opened = MusicApps.allow(this).any(::open)
                say(if (opened) "Turn on \"Music widget\"" else "Open Settings and search for \"Notification access\"")
            }
            t == null -> say("Play a song first")
            MusicApps.open(this, t.pkg)?.let(::open) != true -> say("Couldn't open that music app")
        }
        finish()
    }

    private fun open(i: Intent) = runCatching { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    private fun say(s: String) = Toast.makeText(applicationContext, s, Toast.LENGTH_LONG).show()
}
