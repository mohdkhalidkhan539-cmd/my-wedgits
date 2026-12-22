package com.stickerbook.app.widget

import com.stickerbook.app.todo.at
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.stickerbook.app.MainActivity
import com.stickerbook.app.data.Library
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One sticker, floating on the home screen. Tap: open Stickerbook. */
class StickerWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val bmp = withContext(Dispatchers.IO) { load(context) }
        val style = Shuffler.style(context)
        provideContent { Content(bmp, style) }
    }

    private suspend fun load(c: Context): Bitmap? {
        var sid = Shuffler.currentId(c)
        val d = Library.readFresh(c)
        if (sid == null || d.stickers.none { it.id == sid }) sid = Shuffler.pick(c)
        if (sid == null) return null
        val f = Library.smallFile(c, sid)
        return if (f.exists()) BitmapFactory.decodeFile(f.path) else null
    }

    @Composable
    private fun Content(bmp: Bitmap?, style: String) {
        if (bmp != null) {
            val ctx = LocalContext.current
            val sz = LocalSize.current
            val side = minOf(sz.width.value, sz.height.value).coerceAtLeast(60f)
            val px = (side * ctx.resources.displayMetrics.density).toInt().coerceIn(160, 900)
            val art = if (style == "none") floating(bmp) else onDial(ctx, bmp, px)
            Box(
                GlanceModifier.fillMaxSize().clickable(actionStartActivity<MainActivity>()),
                contentAlignment = Alignment.Center,
            ) {
                Image(ImageProvider(art), "Sticker", GlanceModifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        } else {
            Box(
                GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(Color(0xE61F1F21)).padding(16.dp)
                    .clickable(actionStartActivity<MainActivity>()),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "Tap to open your stickerbook",
                    style = TextStyle(color = ColorProvider(Color(0xFFF2F2F2)), fontSize = 14.sp, textAlign = TextAlign.Center),
                )
            }
        }
    }
}

/** A soft shadow under a shape: its silhouette, blurred and dropped a little. */
private fun shadow(c: Canvas, shape: Bitmap, x: Float, y: Float, blur: Float, alpha: Int) {
    val mask = shape.extractAlpha()
    c.drawBitmap(mask, x, y, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        color = android.graphics.Color.argb(alpha, 0, 0, 0)
        maskFilter = BlurMaskFilter(blur.coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
    })
    mask.recycle()
}

/**
 * The Dial look: a warm grey tile with a hairline edge and the sticker on it. Light or dark follows the moodboard's own setting.
 */
private fun onDial(ctx: Context, sticker: Bitmap, px: Int): Bitmap {
    val pal = com.stickerbook.app.todo.Pal.of(com.stickerbook.app.todo.isDark(ctx)).at(com.stickerbook.app.todo.TodoArt.hourNow())
    val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    val m = px * 0.05f
    val tile = RectF(m, m * 0.7f, px - m, px - m * 1.3f)
    val r = tile.width() * 0.2f
    c.drawRoundRect(RectF(tile.left + m * 0.3f, tile.top + m * 0.6f, tile.right - m * 0.3f, tile.bottom + m * 0.5f), r, r,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x30000000; maskFilter = BlurMaskFilter(m * 0.9f, BlurMaskFilter.Blur.NORMAL) })
    c.drawRoundRect(tile, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.bg })
    c.drawRoundRect(tile, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = px / 220f + 0.5f; color = if (pal.dark) 0x40FFFFFF else 0x1A000000
    })
    // the sticker, as large as the tile allows
    val d = tile.width()
    val box = d * 0.74f
    val k = minOf(box / sticker.width, box / sticker.height)
    val sw = sticker.width * k; val sh = sticker.height * k
    val scaled = Bitmap.createScaledBitmap(sticker, sw.toInt().coerceAtLeast(1), sh.toInt().coerceAtLeast(1), true)
    val x = tile.centerX() - scaled.width / 2f; val y = tile.centerY() - scaled.height / 2f
    shadow(c, scaled, x, y + d * 0.015f, d * 0.02f, 90)
    c.drawBitmap(scaled, x, y, Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}

/** No background: the sticker floating on the wallpaper, lifted by a soft shadow. */
private fun floating(sticker: Bitmap): Bitmap {
    val big = maxOf(sticker.width, sticker.height)
    val m = (big * 0.07f).toInt().coerceAtLeast(6)
    val out = Bitmap.createBitmap(sticker.width + m * 2, sticker.height + m * 2, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    shadow(c, sticker, m.toFloat(), m + big * 0.025f, big * 0.035f, 95)
    c.drawBitmap(sticker, m.toFloat(), m.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))
    return out
}


class StickerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = StickerWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Shuffler.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        Shuffler.scope.launch {
            // last widget removed: stop changing
            val am = context.getSystemService(android.app.AlarmManager::class.java)
            am.cancel(android.app.PendingIntent.getBroadcast(context, 1, android.content.Intent(context, ShuffleReceiver::class.java), android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT))
            context.stopService(android.content.Intent(context, UnlockService::class.java))
        }
    }
}
