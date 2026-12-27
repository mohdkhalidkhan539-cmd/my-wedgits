package com.stickerbook.app.todo

import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.dates.DateWords
import com.stickerbook.app.dates.Dated
import com.stickerbook.app.dates.askTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.stickerbook.app.backLeaves
import com.stickerbook.app.ui.Tone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * The Tasks app. It has no icon of its own: it opens from the Tasks widget (Add/Edit Task), as one
 * of the screens of the one Stickerbook app (see OpenScreen). Every change redraws the widgets.
 */
class TodoActivity : ComponentActivity(), TaskDoor {
    /** a task to open: from a reminder, its sticker or the widget */
    private var asked by mutableStateOf<String?>(null)
    private var onPhoto: ((String) -> Unit)? = null
    private var shot: android.net.Uri? = null
    private val pick = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::take) }
    private val shoot = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) shot?.let(::take) }
    private val askNotes = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private var all by mutableStateOf<List<Task>>(emptyList())
    private var tab by mutableStateOf(Lists.TODAY)
    private var day by mutableStateOf("")
    private var theme by mutableStateOf("auto")

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        backLeaves()
        val kept = savedInstanceState?.getString("tab")
        if (kept != null) tab = kept else openOn(intent)
        reload()
        // left open over midnight: start the new day on screen too
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { delay(20_000); if (TodoStore.today() != day) reload() } }
        }
        setContent {
            // the moodboard's light / dark setting; the bar icons follow
            val sysDark = isSystemInDarkTheme()
            val light = when (theme) { "light" -> true; "dark" -> false; else -> !sysDark }
            Tone.light = light
            LaunchedEffect(light) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (light) SystemBarStyle.light(clear, clear) else SystemBarStyle.dark(clear)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            TasksScreen(all, day, tab, onTab = { tab = it }, onCommit = ::commit, door = this, asked = asked, onAsked = { asked = null })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openOn(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("tab", tab)
    }

    override fun onResume() {
        super.onResume()
        reload() // the widget may have ticked something
    }

    /** Open on the list the widget was showing. */
    private fun openOn(i: Intent?) {
        i?.getStringExtra("list")?.let { if (it in Lists.all) tab = it }
        i?.getStringExtra(OpenScreen.TASK)?.let { id -> i.removeExtra(OpenScreen.TASK); TodoStore.load(this).find { it.id == id }?.let { tab = it.list; asked = id } }
    }

    private fun reload() {
        day = TodoStore.today()
        all = TodoStore.load(this)
        theme = TodoStore.theme(this)
    }

    private fun commit(change: (List<Task>) -> List<Task>) {
        day = TodoStore.today()
        val before = TodoStore.load(this)
        all = TodoStore.update(this, change); val after = all
        // not tied to this screen, so closing it right away still updates the widget
        TodoClock.scope.launch { TodoWidget.refreshAll(applicationContext); Dated.follow(applicationContext, before, after) }
    }

    private fun take(u: android.net.Uri) {
        val done = onPhoto ?: return
        lifecycleScope.launch { withContext(Dispatchers.IO) { TaskPhoto.keep(applicationContext, u) }?.let(done) }
    }
    override fun photo(done: (String) -> Unit) { onPhoto = done; runCatching { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }
    override fun camera(done: (String) -> Unit) {
        onPhoto = done; val f = java.io.File(java.io.File(cacheDir, "camera").apply { mkdirs() }, "task_${System.currentTimeMillis()}.jpg")
        shot = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.files", f); runCatching { shoot.launch(shot!!) }
    }
    override fun pickTime(current: String?, done: (String) -> Unit) = askTime(this, DateWords.hour(current)) { done(it.toString()) }
    override fun openSticker(id: String) = startActivity(OpenScreen.intent(this, OpenScreen.BOARD).putExtra(OpenScreen.FILM, id))
    override fun openMap(place: String) { runCatching { startActivity(Reminder.map(place)) } }
    override fun mayNotify() { if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) runCatching { askNotes.launch(android.Manifest.permission.POST_NOTIFICATIONS) } }

    override fun pickDate(current: String?, done: (String) -> Unit) {
        val cal = Calendar.getInstance()
        current?.let { d -> runCatching { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(d) }.getOrNull()?.let { cal.time = it } }
        DatePickerDialog(this, { _, y, m, d -> done(TodoStore.dateOf(y, m, d)) }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
            .apply { datePicker.minDate = System.currentTimeMillis() - 1000 }
            .show()
    }
}
