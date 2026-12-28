package com.stickerbook.app.voice

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.R
import com.stickerbook.app.todo.widgetBuzz
import com.stickerbook.app.work.WorkLive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Keeps the microphone on while a talk lasts, with the screen off or another app open. Android shows that by its green dot and our notification. */
class TypeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watching = false
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val tap = intent?.action == TAP; if (tap) widgetBuzz(this, firm = true)
        val on = Desk.live.value != null; val note = note(this, Desk.live.value?.id ?: com.stickerbook.app.work.wall())
        val allowed = runCatching { ServiceCompat.startForeground(this, NOTE, note, if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0) }.onFailure { Log.w("Voice", "Not allowed to listen", it) }.isSuccess
        // the widget was out of date: it still offered to start
        if (tap && on) { val c = applicationContext; Desk.scope.launch { Desk.stop(c) }; return START_NOT_STICKY }
        if (!allowed || !on && !Desk.start(applicationContext)) {
            if (!allowed) {
                // Android closes an app whose service doesn't show itself, whatever the reason
                if (Build.VERSION.SDK_INT >= 34) runCatching { ServiceCompat.startForeground(this, NOTE, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE) }
                if (tap) runCatching { startActivity(Intent(this, TapTalk::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }
            } else if (tap) Toast.makeText(applicationContext, "The microphone is in use", Toast.LENGTH_SHORT).show()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY
        }
        if (!watching) {
            watching = true
            scope.launch { Typer.run(applicationContext) }
            scope.launch { Desk.live.first { it == null }; ServiceCompat.stopForeground(this@TypeService, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf() }
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object {
        const val NOTE = 12
        /** by the widget's keys */
        const val TAP = "tap"
        fun allowed(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        /** From a screen of ours that is in front. */
        fun begin(c: Context) = runCatching { ContextCompat.startForegroundService(c, Intent(c, TypeService::class.java)) }.isSuccess

        fun note(c: Context, since: Long): Notification {
            c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("voice", "Typewriter, listening", NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null); enableVibration(false) })
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            return NotificationCompat.Builder(c, "voice").setSmallIcon(R.drawable.ic_stat_voice).setColor(0xFFE8442A.toInt()).setContentTitle("Listening").setContentText("The typewriter writes what you say")
                .setWhen(since).setShowWhen(true).setUsesChronometer(true).setOngoing(true).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_STOPWATCH)
                .addExtras(Bundle().apply { putBoolean(WorkLive.LIVE, true) }).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setContentIntent(PendingIntent.getActivity(c, 33, OpenScreen.intent(c, OpenScreen.PAGES).setAction("open.pages.live").putExtra(OpenScreen.LAST, true), flags))
                .addAction(0, "Stop", PendingIntent.getBroadcast(c, 1, Intent(c, TypeStop::class.java), flags)).build()
        }
    }
}

/**
 * Only if this phone refuses the microphone to a tap on the widget itself: a screen that can't be seen, which may switch it on, and is gone at once.
 */
class TapTalk : ComponentActivity() {
    private var begun = false
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); if (savedInstanceState != null) leave() }

    override fun onResume() {
        super.onResume(); if (begun || isFinishing) return
        begun = true; val c = applicationContext
        lifecycleScope.launch {
            TypeService.begin(c)
            if (withTimeoutOrNull(3000) { Desk.live.first { it != null } } == null) Toast.makeText(c, "The microphone is in use", Toast.LENGTH_SHORT).show()
            leave()
        }
    }
    override fun onStop() { super.onStop(); leave() }
    override fun dispatchTouchEvent(e: MotionEvent): Boolean { if (e.action == MotionEvent.ACTION_DOWN) leave(); return true }
    private fun leave() { if (!isFinishing) finish(); @Suppress("DEPRECATION") if (Build.VERSION.SDK_INT >= 34) overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0) else overridePendingTransition(0, 0) }
}
