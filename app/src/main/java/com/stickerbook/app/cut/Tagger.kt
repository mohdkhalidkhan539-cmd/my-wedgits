package com.stickerbook.app.cut

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.stickerbook.app.data.Library
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Automatic tags ("Dog", "Car", "Flower", "Selfie"…) with Google ML Kit's on-device image labeller.
 * The model ships inside the app, so this works offline and nothing is uploaded.
 */
object Tagger {
    private val labeler by lazy {
        ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.6f).build())
    }
    // labels that describe the photo rather than what is in it
    private val skip = setOf("Font", "Pattern", "Rectangle", "Circle", "Darkness", "Bangle")

    suspend fun tags(photo: Bitmap): List<String> = try {
        labeler.process(InputImage.fromBitmap(photo, 0)).await()
            .sortedByDescending { it.confidence }
            .map { it.text.trim() }
            .filter { it.isNotEmpty() && it !in skip }
            .distinct()
            .take(6)
    } catch (e: Exception) {
        emptyList()
    }

    /** Stickers made before tags existed: look at their cut-out, on white. Runs quietly in the background. */
    suspend fun backfill(c: Context) {
        val todo = Library.readFresh(c).stickers.filter { it.kind == "photo" && it.tags == null }
        for (s in todo) {
            val bmp = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(Library.fullFile(c, s.id).path) } ?: continue
            val onWhite = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888).also {
                Canvas(it).apply { drawColor(Color.WHITE); drawBitmap(bmp, 0f, 0f, null) }
            }
            val t = tags(onWhite)
            Library.edit(c, s.id) { it.copy(tags = t) }
        }
    }
}
