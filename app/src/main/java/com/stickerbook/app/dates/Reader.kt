package com.stickerbook.app.dates

import android.graphics.Bitmap
import android.graphics.RectF
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import java.time.LocalDateTime

/** A word on a photo; [box] in parts of the photo's width and height. */
class Word(val text: String, val box: RectF)

/** A line of words, joined with single spaces. */
class Read(val words: List<Word>) {
    val text = words.joinToString(" ") { it.text }
    val box = RectF(words[0].box).apply { words.forEach { union(it.box) } }
    /** The part of the photo that characters [from] until [to] take up. */
    fun box(from: Int, to: Int): RectF? {
        var at = 0; var out: RectF? = null
        for (w in words) { if (at < to && at + w.text.length > from) out = out?.apply { union(w.box) } ?: RectF(w.box); at += w.text.length + 1 }
        return out
    }
}

/** Reads the printed words on a photo, on the phone itself: nothing is sent anywhere. */
object Reader {
    private val latin by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val hindi by lazy { TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build()) }
    /** tests read made-up lines */
    internal var fake: ((Bitmap) -> List<Read>)? = null

    /** What the photo says about a date, with the lines it was read from; null if it has none. */
    suspend fun find(photo: Bitmap, now: LocalDateTime): Pair<Found, List<Read>>? {
        val readers = fake?.let { f -> listOf<suspend () -> List<Read>>({ f(photo) }) } ?: listOf(latin, hindi).map { r -> suspend { lines(r.process(InputImage.fromBitmap(photo, 0)).await(), photo) } }
        for (r in readers) {
            val lines = try { r() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { continue }
            Finder.photo(lines.map { Printed(it.text, it.box.height()) }, now)?.let { return it to lines }
        }
        return null
    }

    private fun lines(t: Text, photo: Bitmap): List<Read> = inOrder(t.textBlocks.flatMap { it.lines }.mapNotNull { l ->
        l.elements.mapNotNull { e -> e.boundingBox?.let { b -> Word(e.text, RectF(b.left / photo.width.toFloat(), b.top / photo.height.toFloat(), b.right / photo.width.toFloat(), b.bottom / photo.height.toFloat())) } }.ifEmpty { null }?.let(::Read)
    })

    private val asks = Regex("""(?:[:\-–]|^\W*(?:venue|place|location|address|where|date|time|day|स्थान|पता|समय|दिनांक))\s*$""", RegexOption.IGNORE_CASE)

    /** From top to bottom. "Venue:" and what stands beside it, in another column, are one line. */
    fun inOrder(l: List<Read>): List<Read> {
        val left = l.sortedWith(compareBy({ it.box.centerY() }, { it.box.left })).toMutableList(); val out = ArrayList<Read>()
        while (left.isNotEmpty()) {
            var r = left.removeAt(0)
            if (asks.containsMatchIn(r.text)) left.filter { it.box.left >= r.box.right - .01f && kotlin.math.abs(it.box.centerY() - r.box.centerY()) < r.box.height() * .5f }.minByOrNull { it.box.left }?.let { left.remove(it); r = Read(r.words + it.words) }
            out += r
        }
        return out
    }
}
