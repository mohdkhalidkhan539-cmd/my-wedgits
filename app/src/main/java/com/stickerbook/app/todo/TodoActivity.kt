package com.stickerbook.app.todo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.glance.appwidget.updateAll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The Tasks app: where you add and edit today's list. It lives in its own task (and has its own icon),
 * so it opens separately from the Stickerbook moodboard. Every change redraws the home screen widget.
 */
class TodoActivity : ComponentActivity() {
    private var tasks by mutableStateOf<List<Task>>(emptyList())
    private var font by mutableStateOf("clean")
    private var theme by mutableStateOf("auto")

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        reload()
        setContent { Screen() }
    }

    override fun onResume() {
        super.onResume()
        reload() // the widget may have ticked something
    }

    private fun reload() {
        tasks = TodoStore.load(this)
        font = TodoStore.font(this)
        theme = TodoStore.theme(this)
    }

    private fun refreshWidget() {
        lifecycleScope.launch { TodoWidget().updateAll(applicationContext) }
    }

    private fun commit(list: List<Task>) {
        tasks = list
        TodoStore.save(this, list)
        refreshWidget()
    }

    @Composable
    private fun Screen() {
        val sysDark = isSystemInDarkTheme()
        val dark = when (theme) { "light" -> false; "dark" -> true; else -> sysDark }
        val bg = if (dark) Color(0xFF161517) else Color(0xFFEFE9E1)
        val card = if (dark) Color(0xFF232124) else Color(0xFFF9F5EF)
        val ink = if (dark) Color(0xFFF4F0EA) else Color(0xFF191817)
        val sub = if (dark) Color(0xFF8D8882) else Color(0xFF9A948C)
        val chip = if (dark) Color(0xFF38363A) else Color(0xFFE8DFD2)

        val faces = remember(font) { TodoFonts.faces(this, font) }
        val reg = remember(font) { FontFamily(faces.first) }
        val bold = remember(font) { FontFamily(faces.second) }
        val fs = TodoFonts.scale(font)
        fun style(size: Float, color: Color, strong: Boolean = false) =
            TextStyle(fontFamily = if (strong) bold else reg, fontSize = (size * fs).sp, color = color)

        LaunchedEffect(dark) {
            val clear = android.graphics.Color.TRANSPARENT
            val bars = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
            enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        }

        var newTitle by remember { mutableStateOf("") }
        var newRoutine by remember { mutableStateOf(false) }
        var editing by remember { mutableStateOf<Task?>(null) }
        var editText by remember { mutableStateOf("") }

        fun add() {
            val t = newTitle.trim()
            if (t.isEmpty()) return
            commit(tasks + Task(TodoStore.newId(), t, false, newRoutine))
            newTitle = ""
        }

        @Composable
        fun fieldColors() = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedTextColor = ink, unfocusedTextColor = ink, cursorColor = ink,
            focusedPlaceholderColor = sub, unfocusedPlaceholderColor = sub,
        )

        @Composable
        fun Pick(label: String, on: Boolean, family: FontFamily = reg, onClick: () -> Unit) {
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (on) ink else chip).clickable(onClick = onClick)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = TextStyle(fontFamily = family, fontSize = (14 * fs).sp, color = if (on) bg else ink))
            }
        }

        MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
            Box(Modifier.fillMaxSize().background(bg)) {
                LazyColumn(
                    Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        Column(Modifier.padding(top = 8.dp, bottom = 6.dp)) {
                            Text("Today", style = style(34f, ink, true))
                            Text(
                                SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMMy"), Locale.getDefault()).format(Date()),
                                style = style(14f, sub),
                            )
                        }
                    }
                    item {
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(card).padding(8.dp)) {
                            TextField(
                                value = newTitle, onValueChange = { newTitle = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Add a task for today", style = style(16f, sub)) },
                                textStyle = style(16f, ink), singleLine = true, colors = fieldColors(),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { add() }),
                            )
                            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Pick(if (newRoutine) "✦ Routine: every day" else "✦ Routine?", newRoutine) { newRoutine = !newRoutine }
                                Spacer(Modifier.weight(1f))
                                Pick("Add", true) { add() }
                            }
                        }
                    }
                    if (tasks.isEmpty()) {
                        item { Text("Nothing planned yet. Add your first task above.", style = style(15f, sub), modifier = Modifier.padding(8.dp)) }
                    }
                    items(tasks, key = { it.id }) { t ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(card).padding(start = 6.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(48.dp).clickable { commit(tasks.map { if (it.id == t.id) it.copy(done = !it.done) else it }) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    Modifier.size(24.dp).clip(CircleShape).background(if (t.done) ink else Color.Transparent)
                                        .border(BorderStroke(1.6.dp, ink), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) { if (t.done) Text("✓", style = style(14f, bg, true), textAlign = TextAlign.Center) }
                            }
                            Text(
                                t.title, style = style(16f, if (t.done) sub else ink),
                                modifier = Modifier.weight(1f).clickable { editing = t; editText = t.title }.padding(vertical = 14.dp, horizontal = 4.dp),
                            )
                            Text(
                                "✦", style = style(18f, if (t.routine) ink else sub.copy(alpha = 0.45f)),
                                modifier = Modifier.clickable { commit(tasks.map { if (it.id == t.id) it.copy(routine = !it.routine) else it }) }.padding(12.dp),
                            )
                            Text(
                                "✕", style = style(15f, sub),
                                modifier = Modifier.clickable { commit(tasks.filter { it.id != t.id }) }.padding(12.dp),
                            )
                        }
                    }
                    item {
                        Column(Modifier.fillMaxWidth().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Text style", style = style(13f, sub))
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TodoFonts.all.forEach { f ->
                                    val fam = remember(f.key) { FontFamily(TodoFonts.faces(this@TodoActivity, f.key).first) }
                                    Pick(f.label, font == f.key, fam) {
                                        font = f.key; TodoStore.setFont(this@TodoActivity, f.key); refreshWidget()
                                    }
                                }
                            }
                            Text("Widget theme", style = style(13f, sub), modifier = Modifier.padding(top = 8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("auto" to "Auto", "light" to "Light", "dark" to "Dark").forEach { (k, label) ->
                                    Pick(label, theme == k) { theme = k; TodoStore.setTheme(this@TodoActivity, k); refreshWidget() }
                                }
                            }
                            Text(
                                "Auto follows your phone. Routine tasks (✦) come back un-ticked every morning; ticked one-off tasks clear overnight.",
                                style = style(12f, sub), modifier = Modifier.padding(top = 8.dp, bottom = 32.dp),
                            )
                        }
                    }
                }

                editing?.let { t ->
                    AlertDialog(
                        onDismissRequest = { editing = null },
                        title = { Text("Edit task", style = style(18f, ink, true)) },
                        text = {
                            TextField(
                                value = editText, onValueChange = { editText = it }, singleLine = true,
                                textStyle = style(16f, ink),
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val v = editText.trim()
                                if (v.isNotEmpty()) commit(tasks.map { if (it.id == t.id) it.copy(title = v) else it })
                                editing = null
                            }) { Text("Save") }
                        },
                        dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
                    )
                }
            }
        }
    }
}
