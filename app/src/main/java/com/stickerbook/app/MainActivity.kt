package com.stickerbook.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import com.stickerbook.app.links.LinkMeta
import com.stickerbook.app.ui.BoardScreen
import com.stickerbook.app.ui.BoardViewModel
import com.stickerbook.app.widget.Shuffler
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    private val vm: BoardViewModel by viewModels()
    private var cameraUri: Uri? = null

    private val pickPhotos = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        if (uris.size == 1) vm.receive(uris[0]) else vm.add(uris)
    }
    private val takePhoto = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = cameraUri
        if (ok && u != null) vm.receive(u)
    }
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // backup: you choose where the .zip goes (Drive, Downloads…) and which one to restore
    private val saveBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u -> if (u != null) vm.backup(u) }
    private val openBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) vm.restore(u) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        backLeaves()
        // Android may close the app while the camera is open: remember where the photo is going
        cameraUri = savedInstanceState?.getString("camera")?.let(Uri::parse)
        preferFastestRefresh()
        setContent {
            // light, dark, or the phone's own setting; the status and navigation bar icons follow
            val sysDark = androidx.compose.foundation.isSystemInDarkTheme()
            val light = when (vm.themeMode) { "light" -> true; "dark" -> false; else -> !sysDark }
            com.stickerbook.app.ui.Tone.light = light
            androidx.compose.runtime.LaunchedEffect(light) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (light) androidx.activity.SystemBarStyle.light(clear, clear) else androidx.activity.SystemBarStyle.dark(clear)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            BoardScreen(
                vm,
                onGallery = { pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onCamera = { openCamera() },
                onUnlockChosen = {
                    if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
                onBackup = {
                    val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                    runCatching { saveBackup.launch("Stickerbook backup $day.zip") }.onFailure { vm.showToast("No app can save files here", null) }
                },
                onRemind = { if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) },
                onRestore = {
                    runCatching { openBackup.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }.onFailure { vm.showToast("No app can open files here", null) }
                },
            )
        }
        // only a fresh share: Android hands over the same one again when it brings the app back later
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) handleShare(intent)
        lifecycleScope.launch { if (Shuffler.hasWidgets(applicationContext)) Shuffler.schedule(applicationContext) }
    }

    override fun onResume() { super.onResume(); vm.today = java.time.LocalDate.now() }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        cameraUri?.let { outState.putString("camera", it.toString()) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** Photos and links shared to Stickerbook from another app. */
    private fun handleShare(i: Intent?) {
        if (i == null) return
        i.getStringExtra(OpenScreen.FILM)?.let { i.removeExtra(OpenScreen.FILM); vm.showFilm(it) }
        if (i.action == Intent.ACTION_SEND || i.action == Intent.ACTION_SEND_MULTIPLE) vm.skipIntro()
        // some apps share a film or a product as a picture with its link beside it: that's what is meant, not a photo to cut out
        val beside = i.getStringExtra(Intent.EXTRA_TEXT).takeIf { i.action == Intent.ACTION_SEND && i.type?.startsWith("text/") != true && LinkMeta.pageIn(it) != null }
        if (beside != null) vm.addLink(beside) else when (i.action) {
            Intent.ACTION_SEND -> if (i.type?.startsWith("text/") == true) {
                // a link shared from Chrome, YouTube, Instagram…
                val words = i.getStringExtra(Intent.EXTRA_TEXT) ?: i.getStringExtra(Intent.EXTRA_SUBJECT)
                if (LinkMeta.isWords(words)) vm.receiveWords(words!!) else vm.addLink(words)
            } else IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)?.let { vm.receive(it) }
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(i, Intent.EXTRA_STREAM, Uri::class.java)?.let { vm.add(it) }
        }
        i.action = null
    }

    /** Ask for the screen's fastest refresh rate (90/120 Hz) at its current resolution, so panning and springs stay fluid. */
    private fun preferFastestRefresh() {
        runCatching {
            @Suppress("DEPRECATION")
            val d = (if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay) ?: return
            val cur = d.mode
            val best = d.supportedModes
                .filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }
                .maxByOrNull { it.refreshRate } ?: return
            if (best.modeId != cur.modeId || best.refreshRate > cur.refreshRate) {
                window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
            }
        }
    }

    private fun openCamera() {
        val dir = File(cacheDir, "camera").apply { mkdirs() }
        // photos already made into stickers
        dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86_400_000L }?.forEach { it.delete() }
        val f = File(dir, "photo_${System.currentTimeMillis()}.jpg")
        val u = FileProvider.getUriForFile(this, "$packageName.files", f)
        cameraUri = u
        runCatching { takePhoto.launch(u) }.onFailure { vm.showToast("No camera app found", null) }
    }
}
