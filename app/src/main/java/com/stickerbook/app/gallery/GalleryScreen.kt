package com.stickerbook.app.gallery

import android.content.res.Configuration
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.stickerbook.app.R
import com.stickerbook.app.steps.OptionSlider
import com.stickerbook.app.todo.Pal
import com.stickerbook.app.todo.TodoArt
import com.stickerbook.app.todo.at
import kotlinx.coroutines.launch
import kotlin.math.abs

private val Sans = FontFamily(Font(R.font.jakarta_semibold))
private val Mono = FontFamily(Font(R.font.dmmono_medium))

/** One widget at a time: swipe, or glide the slider; the key puts the one in front on the home screen. */
@Composable
fun GalleryScreen(pieces: List<Piece>, placed: Set<String>, dark: Boolean, onAdd: (Piece) -> Unit) {
    val ctx = LocalContext.current
    val hour = remember { TodoArt.hourNow() }
    val p = Pal.of(dark).at(hour)
    val ink = Color(p.ink)
    // the moodboard's own light / dark setting decides, not only the phone's
    val pictures = remember(dark) {
        val night = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        val res = ctx.createConfigurationContext(Configuration(ctx.resources.configuration).apply { uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night }).resources
        pieces.map { BitmapFactory.decodeResource(res, it.picture, BitmapFactory.Options().apply { inScaled = false }).asImageBitmap() }
    }
    val pager = rememberPagerState { pieces.size }
    val scope = rememberCoroutineScope()
    val now = pieces[pager.currentPage]

    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Color(p.bg))
            val step = 20.dp.toPx()
            val pts = ArrayList<Offset>()
            var y = step / 2
            while (y < size.height) { var x = step / 2; while (x < size.width) { pts.add(Offset(x, y)); x += step }; y += step }
            drawPoints(pts, PointMode.Points, ink.copy(alpha = if (dark) .07f else .15f), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(vertical = 20.dp)) {
            Text(now.name, fontFamily = Sans, fontSize = 26.sp, color = ink, modifier = Modifier.padding(horizontal = 20.dp))
            Text(now.tip, fontFamily = Mono, fontSize = 11.sp, letterSpacing = .08.em, color = Color(p.mut), maxLines = 1, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp))
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 50.dp), beyondViewportPageCount = 1) { i ->
                Box(Modifier.fillMaxSize().padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                    Image(pictures[i], pieces[i].name, Modifier.fillMaxWidth().aspectRatio(pictures[i].width / pictures[i].height.toFloat()).graphicsLayer {
                        val off = abs(pager.currentPage + pager.currentPageOffsetFraction - i).coerceAtMost(1f)
                        scaleX = 1f - .16f * off; scaleY = scaleX; alpha = 1f - .45f * off
                    }, contentScale = ContentScale.Fit)
                }
            }
            OptionSlider(pieces.map { it.name.uppercase() }, pager.targetPage, { scope.launch { pager.animateScrollToPage(it) } }, Modifier.fillMaxWidth().padding(horizontal = 20.dp))
            Box(
                Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp).fillMaxWidth().height(52.dp).clip(CircleShape).background(Color(p.btn)).clickable { onAdd(now) },
                contentAlignment = Alignment.Center,
            ) { Text(if (now.name in placed) "+ ADD ANOTHER" else "+ ADD TO HOME SCREEN", fontFamily = Mono, fontSize = 12.sp, letterSpacing = .1.em, color = Color(p.btnText)) }
        }
    }
}
