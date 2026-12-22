package com.stickerbook.app.widget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.R
import kotlinx.coroutines.launch

/**
 * Android only tells apps about an unlock while they are running, so the "On unlock" option keeps
 * this tiny service alive, with a quiet notification (Android requires one).
 */
class UnlockService : Service() {
    private val unlock = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_USER_PRESENT) Shuffler.scope.launch { Shuffler.shuffle(applicationContext) }
        }
    }
    private var registered = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("unlock", "Widget on unlock", NotificationManager.IMPORTANCE_MIN).apply {
            description = "Lets the Stickerbook widget change when you unlock your phone"
            setShowBadge(false)
        })
        val open = PendingIntent.getActivity(this, 0, OpenScreen.intent(this, OpenScreen.BOARD), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "unlock")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Sticker widget")
            .setContentText("Shows a new sticker each time you unlock")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 7, n, type)
        if (Shuffler.interval(this) != "unlock") {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        if (!registered) {
            ContextCompat.registerReceiver(this, unlock, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_NOT_EXPORTED)
            registered = true
        }
        return START_STICKY
    }

    override fun onDestroy() {
        if (registered) runCatching { unregisterReceiver(unlock) }
        registered = false
        super.onDestroy()
    }
}
