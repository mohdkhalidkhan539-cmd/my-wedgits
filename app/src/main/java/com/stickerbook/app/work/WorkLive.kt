package com.stickerbook.app.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.app.NotificationCompat
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.R

/**
 * The running meter as Android 16's live notification: a pill at the top of the screen and a card on the lock screen (OnePlus: Live Alerts,
 * switched on per app by the owner). The phone draws the card; ours is the red clock in it. A card with a layout of our own may not be live.
 */
object WorkLive {
    const val NOTE = 9
    private const val CHANNEL = "work_live"
    private const val RED = 0xFFE8442A.toInt()
    // the names in androidx.core 1.17, which needs a newer Android SDK than this app is built with
    const val LIVE = "android.requestPromotedOngoing"
    private const val SITTING = "sitting"

    private fun prefs(c: Context) = c.getSharedPreferences("work", Context.MODE_PRIVATE)
    /** Swiped away: it stays away until the next start. */
    fun hide(c: Context, i: Intent) { i.getStringExtra(SITTING)?.let { prefs(c).edit().putString("hidden", it).commit() } }
    fun hidden(c: Context, w: Work) = w.running?.id.let { it != null && it == prefs(c).getString("hidden", null) }

    /** Shows the card as it should be now, or takes it away. */
    fun show(c: Context, w: Work, now: Long, moves: Boolean) {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (w.running == null) { nm.cancel(NOTE); return }
        if (hidden(c, w)) return
        // shown on the lock screen, and never a sound
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Work, live", NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null); enableVibration(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC })
        runCatching { nm.notify(NOTE, card(c, w, now, moves)) } // quietly skipped if notifications are off
    }

    /** [moves]: the app can keep the red clock right; otherwise it shows no time, rather than a frozen one. Android counts the seconds itself. */
    fun card(c: Context, w: Work, now: Long, moves: Boolean): Notification {
        val r = WorkRules(); val run = w.running!!; val today = r.day(w, r.dayOf(now), now)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        return NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_stat_work).setColor(RED)
            .setLargeIcon(WorkArt.badge(c, if (moves) hours(r.length(run, now)) else null, today, w.goal))
            .setContentTitle(if (w.asked == run.id) "Still working?" else "Working")
            .setContentText("Today ${spoken(today)} of ${goalWords(w.goal)} · since ${oclock(r.minutes(run.start))}")
            .setWhen(run.start).setShowWhen(true).setUsesChronometer(true)
            // no progress bar: the phone paints it in its own colour, and the clock has the lights
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_STOPWATCH).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addExtras(Bundle().apply { putBoolean(LIVE, true) })
            .setContentIntent(PendingIntent.getActivity(c, 12, OpenScreen.intent(c, OpenScreen.WORK), flags))
            .setDeleteIntent(PendingIntent.getBroadcast(c, 1, Intent(c, WorkTap::class.java).setAction(WorkTap.HIDE).putExtra(SITTING, run.id), flags))
            .addAction(0, "Stop", Meter.tap(c, false)).build()
    }
}
