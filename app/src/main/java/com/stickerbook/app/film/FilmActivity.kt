package com.stickerbook.app.film

import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.backLeaves
import com.stickerbook.app.steps.StepTime
import com.stickerbook.app.todo.TodoStore
import com.stickerbook.app.tv.Tv
import com.stickerbook.app.ui.Tone
import com.stickerbook.app.work.wall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/** The film roll, opened from its widget. */
class FilmActivity : ComponentActivity() {
    private var theme by mutableStateOf("auto")
    private var reel by mutableStateOf<Reel?>(null)
    private var today by mutableStateOf(Can.now().toLocalDate())
    /** take a photo, or pick one? */
    private var asking by mutableStateOf(false)
    /** the day the photo on its way is for, and the file the camera writes; kept, as Android may close the app behind the camera */
    private var asked: LocalDate? = null
    private var shot: Uri? = null

    private val pick = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) keep(it) }
    private val camera = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok -> shot?.takeIf { ok }?.let(::keep) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        backLeaves()
        asked = savedInstanceState?.getString("asked")?.let(LocalDate::parse); shot = savedInstanceState?.getString("shot")?.let(Uri::parse)
        asking = savedInstanceState?.getBoolean("asking") ?: intent.getBooleanExtra(OpenScreen.SHOOT, false)
        theme = TodoStore.theme(this); read()
        setContent {
            val sysDark = isSystemInDarkTheme()
            val light = when (theme) { "light" -> true; "dark" -> false; else -> !sysDark }
            Tone.light = light
            LaunchedEffect(light) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (light) SystemBarStyle.light(clear, clear) else SystemBarStyle.dark(clear)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            LaunchedEffect(today) { delay((StepTime.nextMidnight(wall()) - wall()).coerceAtLeast(1_000L) + 500L); today = Can.now().toLocalDate() }
            val r = reel ?: Reel()
            FilmScreen(remember(r, today) { FilmRules(r, today) }, reel != null, asking && reel != null, onAsk = { asking = it }, onCamera = ::openCamera,
                onGallery = { start { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }, onLine = ::write, onSave = ::toGallery)
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); asking = intent.getBooleanExtra(OpenScreen.SHOOT, false) }
    override fun onResume() { super.onResume(); theme = TodoStore.theme(this); today = Can.now().toLocalDate() }
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState); outState.putBoolean("asking", asking); asked?.let { outState.putString("asked", "$it") }; shot?.let { outState.putString("shot", "$it") }
    }

    private fun read() { lifecycleScope.launch { reel = withContext(Dispatchers.IO) { FilmStore.load(applicationContext) } } }

    private fun start(open: () -> Unit) {
        asking = false; asked = Can.now().toLocalDate()
        runCatching(open).onFailure { say("No app on this phone can do that") }
    }

    private fun openCamera() {
        val dir = File(cacheDir, "camera").apply { mkdirs() }
        dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86_400_000L }?.forEach { it.delete() } // long since on the film
        val u = FileProvider.getUriForFile(this, "$packageName.files", File(dir, "film_${System.currentTimeMillis()}.jpg")); shot = u
        start { camera.launch(u) }
    }

    private fun keep(from: Uri) {
        val c = applicationContext; val now = Can.now(); val day = FilmRules.dayFor(asked ?: now.toLocalDate(), now)
        Can.scope.launch { // also when this screen closes right after
            val ok = FilmStore.add(c, day, from); val r = FilmStore.load(c)
            withContext(Dispatchers.Main) { if (ok) reel = r else say("That picture could not be read") }
            if (ok) { Can.draw(c); Tv.look(c) }
        }
    }

    private fun write(day: LocalDate, line: String) { val c = applicationContext; Can.scope.launch(typed) { val r = FilmStore.write(c, day, line); withContext(Dispatchers.Main) { reel = r } } }

    private fun toGallery(s: Shot) {
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val v = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "Film roll ${s.day}.jpg"); put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg"); put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Stickerbook")
                    }
                    val u = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: error("no place")
                    contentResolver.openOutputStream(u)!!.use { o -> FilmStore.photo(applicationContext, s.file).inputStream().use { it.copyTo(o) } }
                }.isSuccess
            }
            say(if (ok) "Saved to Pictures › Stickerbook" else "Could not save that photo")
        }
    }

    /** one line after the other, so that the last one typed is the one that stays */
    private companion object { val typed = Dispatchers.IO.limitedParallelism(1) }
    private fun say(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
