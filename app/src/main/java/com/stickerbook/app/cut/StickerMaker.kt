package com.stickerbook.app.cut

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.net.Uri
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import com.stickerbook.app.data.Library
import com.stickerbook.app.data.Sticker
import com.stickerbook.app.widget.Crisp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Photo → die-cut sticker:
 * 1. Google ML Kit finds the subject(s) and removes the background (on the phone, nothing uploaded).
 * 2. A thick white outline is grown around the cut-out shape.
 * If the subject fills almost the whole photo (a poster, a screenshot) or nothing is found,
 * the whole picture is kept, inside a rounded white border.
 */
object StickerMaker {
    private const val MAX_SIDE = 1400
    private val segmenter by lazy {
        SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundBitmap().build())
    }

    /** Asks Google Play services to download the cutout model now, so the first sticker is quick. */
    suspend fun prepare(c: Context) {
        try {
            ModuleInstall.getClient(c).installModules(ModuleInstallRequest.newBuilder().addApi(segmenter).build()).await()
        } catch (_: Exception) { }
    }

    fun decode(c: Context, uri: Uri): Bitmap {
        val src = ImageDecoder.createSource(c.contentResolver, uri)
        return ImageDecoder.decodeBitmap(src) { dec, info, _ ->
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            dec.isMutableRequired = true
            val w = info.size.width; val h = info.size.height
            val k = min(1f, MAX_SIDE.toFloat() / max(w, h))
            if (k < 1f) dec.setTargetSize((w * k).roundToInt().coerceAtLeast(1), (h * k).roundToInt().coerceAtLeast(1))
        }.let { if (it.config != Bitmap.Config.ARGB_8888) it.copy(Bitmap.Config.ARGB_8888, true) else it }
    }

    /** progress(fraction, label) is called along the way. */
    suspend fun make(c: Context, uri: Uri, collection: String, id: String = Library.newId(), whole: Boolean = false, progress: (Float, String) -> Unit): Sticker = withContext(Dispatchers.Default) {
        progress(0.08f, "Reading")
        val photo = decode(c, uri)
        progress(0.14f, "Tagging")
        val tags = Tagger.tags(photo)
        progress(0.18f, "Cutting")
        val sticker = if (whole) framed(photo) else cut(photo, MAX_SIDE, progress) // an invitation without its words would be useless
        progress(0.94f, "Saving")
        save(sticker, Library.fullFile(c, id))
        val k = min(1f, 420f / max(sticker.width, sticker.height))
        val small = Bitmap.createScaledBitmap(sticker, max(1, (sticker.width * k).roundToInt()), max(1, (sticker.height * k).roundToInt()), true)
        save(small, Library.smallFile(c, id))
        progress(1f, "Done")
        val tilt = ((Math.random() * 12 - 6) * 10).roundToInt() / 10f
        Sticker(id, collection, sticker.height.toFloat() / sticker.width, tilt, System.currentTimeMillis(), tags = tags)
    }

    /** [photo] as a sticker with its white edge, at most about [side] pixels long: a small one gets a thicker edge. */
    suspend fun cut(photo: Bitmap, side: Int, progress: (Float, String) -> Unit = { _, _ -> }): Bitmap {
        val fg = segment(photo, progress)
        progress(0.82f, "Outlining")
        val coverage = fg?.let { alphaCoverage(it) } ?: 0f
        return if (fg == null || coverage < 0.01f || coverage > 0.70f) framed(shrink(photo, side)) else dieCut(shrink(trim(fg), side))
    }

    /** The subject of a photo alone, cropped to itself, or null if there isn't a clear one. */
    suspend fun subject(photo: Bitmap): Bitmap? {
        val src = if (photo.config == Bitmap.Config.ARGB_8888) photo else photo.copy(Bitmap.Config.ARGB_8888, false)
        val fg = kotlinx.coroutines.withTimeoutOrNull(30_000) { segment(src) { _, _ -> } } ?: return null
        return if (alphaCoverage(fg) in 0.02f..0.85f) shrink(trim(fg), 1000) else null
    }

    fun shrink(b: Bitmap, side: Int): Bitmap {
        val k = side.toFloat() / max(b.width, b.height)
        return if (k >= 1f) b else Crisp.shrink(b, (b.width * k).roundToInt(), (b.height * k).roundToInt())
    }

    /** stands in for the cutter in tests, which don't have it */
    internal var fake: ((Bitmap) -> Bitmap?)? = null

    private suspend fun segment(photo: Bitmap, progress: (Float, String) -> Unit): Bitmap? {
        fake?.let { return it(photo) }
        // The model may still be downloading on first use: retry a few times.
        var wait = 1500L
        repeat(5) { attempt ->
            try {
                val result = segmenter.process(InputImage.fromBitmap(photo, 0)).await()
                return result.foregroundBitmap
            } catch (e: Exception) {
                if (attempt == 4) return null
                progress(0.18f, "Getting the cutter ready")
                delay(wait); wait = (wait * 1.8).toLong()
            }
        }
        return null
    }

    /** How much of the picture isn't see-through, 0 to 1. */
    fun alphaCoverage(b: Bitmap): Float {
        val s = Bitmap.createScaledBitmap(b, 64, max(1, 64 * b.height / b.width), true)
        val px = IntArray(s.width * s.height); s.getPixels(px, 0, s.width, 0, 0, s.width, s.height)
        return px.count { (it ushr 24) > 128 }.toFloat() / px.size
    }

    private fun trim(b: Bitmap): Bitmap {
        val w = b.width; val h = b.height
        val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (y in 0 until h) for (x in 0 until w) if ((px[y * w + x] ushr 24) > 16) {
            if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
        }
        return if (x1 < 0) b else Bitmap.createBitmap(b, x0, y0, x1 - x0 + 1, y1 - y0 + 1)
    }

    /** White die-cut border: stamp a white silhouette around a circle, then the cut-out on top. */
    fun dieCut(fgIn: Bitmap): Bitmap {
        val fg = trim(fgIn)
        val w = fg.width; val h = fg.height
        val r = (max(w, h) * 0.032f).roundToInt() + 4
        val pad = r + 3
        val sil = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(sil).apply {
            drawBitmap(fg, 0f, 0f, null)
            drawColor(Color.WHITE, PorterDuff.Mode.SRC_IN)
        }
        val out = Bitmap.createBitmap(w + pad * 2, h + pad * 2, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        for (rr in floatArrayOf(r.toFloat(), r * 0.66f, r * 0.33f)) for (a in 0 until 28) {
            val t = a / 28.0 * 2 * PI
            cv.drawBitmap(sil, pad + cos(t).toFloat() * rr, pad + sin(t).toFloat() * rr, p)
        }
        // make the outline fully solid (stamped edges are soft)
        val px = IntArray(out.width * out.height); out.getPixels(px, 0, out.width, 0, 0, out.width, out.height)
        for (i in px.indices) { val a = px[i] ushr 24; if (a > 0) px[i] = (min(255, a * 4) shl 24) or 0xFFFFFF }
        out.setPixels(px, 0, out.width, 0, 0, out.width, out.height)
        cv.drawBitmap(fg, pad.toFloat(), pad.toFloat(), p)
        return out
    }

    /** Whole picture with a rounded white border (posters, screenshots). */
    fun framed(src: Bitmap): Bitmap {
        val w = src.width; val h = src.height
        val r = (max(w, h) * 0.03f).roundToInt() + 4
        val out = Bitmap.createBitmap(w + r * 2, h + r * 2, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        cv.drawRoundRect(RectF(0f, 0f, out.width.toFloat(), out.height.toFloat()), r * 1.4f, r * 1.4f, p)
        val inner = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(inner).apply {
            val m = Paint(Paint.ANTI_ALIAS_FLAG)
            drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r * 0.45f, r * 0.45f, m)
            m.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            drawBitmap(src, 0f, 0f, m)
        }
        cv.drawBitmap(inner, r.toFloat(), r.toFloat(), null)
        return out
    }

    private fun save(b: Bitmap, f: java.io.File) {
        FileOutputStream(f).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
