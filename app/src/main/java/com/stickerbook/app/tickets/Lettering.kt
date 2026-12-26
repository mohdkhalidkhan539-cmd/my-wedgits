package com.stickerbook.app.tickets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.util.LruCache
import androidx.core.graphics.ColorUtils
import com.stickerbook.app.links.LinkMeta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * A film's own lettering, in place of its name in plain letters: on the paper of its ticket, never on the poster. In its own colours where those can be
 * read, else in the ink of the paper; where neither works (white and coloured letters on light paper) the plain name stays. Only copies: Android may throw them away.
 */
object Lettering {
    enum class How { OWN, INK, PLAIN }

    private val kept = LruCache<String, Bitmap>(12)
    private val tried = java.util.Collections.synchronizedSet(HashSet<String>())
    private fun key(k: Card) = "${k.poster}-${Integer.toHexString(k.title.hashCode())}"
    private fun file(c: Context, k: Card) = File(File(c.cacheDir, "letters").apply { mkdirs() }, key(k) + ".png")

    /** Only the letters, without the empty space around them; null when there is hardly anything. */
    fun cut(b: Bitmap): Bitmap? {
        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); val r = Rect(b.width, b.height, 0, 0)
        for (y in 0 until b.height) for (x in 0 until b.width) if (Color.alpha(px[y * b.width + x]) > 24) { r.left = min(r.left, x); r.right = max(r.right, x + 1); r.top = min(r.top, y); r.bottom = max(r.bottom, y + 1) }
        return if (r.width() < 40 || r.height() < 12) null else Bitmap.createBitmap(b, r.left, r.top, r.width(), r.height())
    }

    /** Whether these letters can be read on [paper]. */
    fun how(b: Bitmap, paper: Int): How {
        val s = min(1f, 96f / max(b.width, b.height)); val t = Bitmap.createScaledBitmap(b, max(1, (b.width * s).toInt()), max(1, (b.height * s).toInt()), true); val under = ColorUtils.calculateLuminance(paper)
        val l = ArrayList<Double>(); for (y in 0 until t.height) for (x in 0 until t.width) { val p = t.getPixel(x, y); if (Color.alpha(p) > 128) l += ColorUtils.calculateLuminance(p or 0xFF000000.toInt()) }
        if (l.isEmpty()) return How.PLAIN
        val seen = l.count { (max(it, under) + .05) / (min(it, under) + .05) >= 1.8 } / l.size.toDouble(); val mean = l.average(); val far = kotlin.math.sqrt(l.sumOf { (it - mean) * (it - mean) } / l.size)
        // in one colour, letters on a plate or full of light and dark would be only a blot
        return if (seen >= .72) How.OWN else if (far < .2 && l.size < .65 * t.width * t.height) How.INK else How.PLAIN
    }

    /** As it is drawn on [paper], or null for the plain name. */
    fun ready(b: Bitmap, paper: Int, ink: Int): Bitmap? = when (how(b, paper)) {
        How.OWN -> b; How.PLAIN -> null
        How.INK -> Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(b, 0f, 0f, Paint().apply { colorFilter = PorterDuffColorFilter(ink, PorterDuff.Mode.SRC_IN) }) }
    }

    fun now(k: Card, dark: Boolean): Bitmap? = kept["${key(k)} $dark"]
    /** Away from the screen's thread. */
    fun load(c: Context, k: Card, dark: Boolean): Bitmap? = now(k, dark) ?: file(c, k).takeIf { it.length() > 0 }?.let { BitmapFactory.decodeFile(it.path) }
        ?.let { ready(it, Face.paper(dark), Face.ink(dark)) }?.also { it.setHasMipMap(true); it.prepareToDraw(); kept.put("${key(k)} $dark", it) }

    /** True when there is a new one. Asked once for each ticket while the app is open. */
    suspend fun fetch(c: Context, k: Card, picture: suspend (String) -> Bitmap? = { LinkMeta.image("https://images.metahub.space/logo/medium/$it/img") }): Boolean = withContext(Dispatchers.IO) {
        val f = file(c, k); if (k.strip.isNotEmpty() || k.poster.isEmpty() || f.exists() || !tried.add(f.name)) return@withContext false
        val b = try { Sharp.imdb(c, k.poster)?.let { picture(it) } } catch (e: CancellationException) { tried -= f.name; throw e } ?: return@withContext false
        keep(c, k, b)
    }
    fun keep(c: Context, k: Card, b: Bitmap): Boolean {
        val f = file(c, k); val l = cut(b) ?: return false; val part = File(f.path + ".part"); part.outputStream().use { l.compress(Bitmap.CompressFormat.PNG, 100, it) }; return part.renameTo(f)
    }
}
