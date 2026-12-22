package com.stickerbook.app.music

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.stickerbook.app.R
import com.stickerbook.app.steps.OptionSlider
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.isDark
import com.stickerbook.app.ui.Tone

/** Picks the background of one Vinyl widget. The home screen opens it when the widget is placed, and again from "edit". */
class VinylSetup : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { setResult(RESULT_CANCELED); finish(); return }
        // leaving in any way keeps the widget
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        val dark = isDark(this)
        Tone.light = !dark
        val clear = android.graphics.Color.TRANSPARENT
        val bars = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            var bg by remember { mutableStateOf(Vinyl.background(this, id)) }
            VinylSetupScreen(bg, dark, onPick = { bg = it; Vinyl.setBackground(this, id, it); Vinyl.refresh(applicationContext) }, onDone = ::finish)
        }
    }

    override fun onStop() { super.onStop(); Vinyl.refresh(applicationContext) }
}

private val CHOICES = listOf("auto", "light", "dark", "none")

@Composable
fun VinylSetupScreen(bg: String, dark: Boolean, onPick: (String) -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val p = Pal.of(dark)
    val mono = remember { FontFamily(Font(R.font.dmmono_medium)) }
    Box(Modifier.fillMaxSize().background(Color(p.bg))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
            Text("Background", fontFamily = remember { FontFamily(Font(R.font.jakarta_semibold)) }, fontSize = 22.sp, color = Color(p.ink), modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            val pic = remember(bg) {
                VinylArt.whole(ctx, 250f, 262f, Vinyl.style(ctx, bg), VinylArt.hourStep(), .4f, MusicStore.cover(ctx), VinylArt.Blank.NOTE, true).asImageBitmap()
            }
            Image(pic, null, Modifier.size(250.dp, 262.dp))
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OptionSlider(CHOICES.map { it.uppercase() }, CHOICES.indexOf(bg).coerceAtLeast(0), { onPick(CHOICES[it]) }, Modifier.fillMaxWidth())
                Box(Modifier.fillMaxWidth().height(50.dp).clip(CircleShape).background(Color(p.btn)).clickable(onClick = onDone), contentAlignment = Alignment.Center) {
                    Text("DONE", fontFamily = mono, fontSize = 12.sp, letterSpacing = .1.em, color = Color(p.btnText))
                }
            }
        }
    }
}
