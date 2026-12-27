package com.stickerbook.app.widget

import com.stickerbook.app.dates.DateTag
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
import androidx.glance.action.actionParametersOf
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
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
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
import com.stickerbook.app.OpenScreen
import com.stickerbook.app.data.Library
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One sticker, floating on the home screen. Tap: open Stickerbook. */
class StickerWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = withContext(Dispatchers.IO) { load(context) }
        provideContent {
            // Glance keeps this running for a while after an update, and later updates only arrive as a new REV
            val rev = currentState<Preferences>()[REV] ?: 0
            val firstRev = remember { rev }
            val bmp by produceState(first, rev) { if (rev != firstRev) value = withContext(Dispatchers.IO) { load(context) } }
            key(rev) { Content(bmp?.first, bmp?.second, Shuffler.style(context)) }
        }
    }

    /** The picture, and which sticker it is if that has its day today or tomorrow: a tap opens its card then. */
    private suspend fun load(c: Context): Pair<Bitmap, String?>? {
        var sid = Shuffler.currentId(c)
        val d = Library.readFresh(c)
        val dated = Shuffler.dated(c, d)
        if (dated != null) sid = dated.id
        if (sid == null || d.stickers.none { it.id == sid }) sid = Shuffler.pick(c)
        if (sid == null) return null
        // the small copy is for the board: on the home screen it would be stretched
        val b = read(Library.fullFile(c, sid)) ?: read(Library.smallFile(c, sid)) ?: return null
        val s = d.stickers.find { it.id == sid }
        val tag = s?.let { DateTag.of(c, it.day, it.time, java.time.LocalDate.now(), (b.width * .3f).toInt().coerceAtLeast(60)) }
        return (if (tag == null) b else DateTag.on(b, tag)) to dated?.id
    }

    private fun read(f: java.io.File): Bitmap? {
        if (!f.exists()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        o.inJustDecodeBounds = false; o.inSampleSize = 1
        while (maxOf(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= 640) o.inSampleSize *= 2
        return BitmapFactory.decodeFile(f.path, o)
    }

    companion object {
        val REV = intPreferencesKey("rev")
        private val CARD = androidx.glance.action.ActionParameters.Key<String>(OpenScreen.FILM)

        /** Redraws every Sticker widget with the sticker, the style and the colours as they are now. */
        suspend fun refreshAll(c: Context) {
            val ids = runCatching { GlanceAppWidgetManager(c).getGlanceIds(StickerWidget::class.java) }.getOrDefault(emptyList())
            ids.forEach { id ->
                runCatching {
                    updateAppWidgetState(c, id) { it[REV] = (it[REV] ?: 0) + 1 }
                    StickerWidget().update(c, id)
                }
            }
        }
    }

    @Composable
    private fun Content(bmp: Bitmap?, dated: String?, style: String) {
        if (bmp != null) {
            val ctx = LocalContext.current
            val sz = LocalSize.current
            val art = if (style == "none") floating(bmp) else onDial(ctx, bmp, sz.width.value.coerceAtLeast(40f), sz.height.value.coerceAtLeast(40f))
            Box(
                GlanceModifier.fillMaxSize().clickable(actionStartActivity<OpenScreen>(if (dated == null) actionParametersOf(OpenScreen.SCREEN to OpenScreen.BOARD) else actionParametersOf(OpenScreen.SCREEN to OpenScreen.BOARD, CARD to dated))),
                contentAlignment = Alignment.Center,
            ) {
                Image(ImageProvider(art), "Sticker", GlanceModifier.fillMaxSize(), contentScale = if (style == "none") ContentScale.Fit else ContentScale.FillBounds)
            }
        } else {
            Box(
                GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(Color(0xE61F1F21)).padding(16.dp)
                    .clickable(actionStartActivity<OpenScreen>(actionParametersOf(OpenScreen.SCREEN to OpenScreen.BOARD))),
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
 * The Dial look: the sticker on the same card as the other widgets (same margins, corners and shadow, so they line up
 * side by side on the home screen). [w] and [h] are the widget's size in dp. Light or dark follows the moodboard's setting.
 */
internal fun onDial(ctx: Context, sticker: Bitmap, w: Float, h: Float): Bitmap {
    Small.of(w, h)?.let { return SmallArt.sticker(ctx, w, h, it, sticker, com.stickerbook.app.todo.isDark(ctx)) }
    val pal = com.stickerbook.app.todo.Pal.of(com.stickerbook.app.todo.isDark(ctx)).at(com.stickerbook.app.todo.TodoArt.hourNow())
    val s = Crisp.scale(ctx, w, h)
    val out = Bitmap.createBitmap((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    val card = RectF(4f * s, 2f * s, out.width - 4f * s, out.height - 6f * s)
    val r = minOf(26f * s, card.height() / 2.4f)
    c.drawRoundRect(RectF(card.left + 3f * s, card.top + 4f * s, card.right - 3f * s, card.bottom + 3f * s), r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (pal.dark) 0x66000000 else 0x26000000; maskFilter = BlurMaskFilter(4f * s, BlurMaskFilter.Blur.NORMAL)
    })
    c.drawRoundRect(card, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.bg })
    c.drawRoundRect(RectF(card.left + 0.5f * s, card.top + 0.5f * s, card.right - 0.5f * s, card.bottom - 0.5f * s), r - 0.5f * s, r - 0.5f * s, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 0.9f * s; color = if (pal.dark) 0x40FFFFFF else 0x14000000
    })
    // the sticker, as large as the card allows
    val k = minOf(card.width() * 0.78f / sticker.width, card.height() * 0.78f / sticker.height)
    val scaled = Crisp.shrink(sticker, (sticker.width * k).toInt(), (sticker.height * k).toInt())
    val x = card.centerX() - scaled.width / 2f; val y = card.centerY() - scaled.height / 2f
    val d = minOf(card.width(), card.height())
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
