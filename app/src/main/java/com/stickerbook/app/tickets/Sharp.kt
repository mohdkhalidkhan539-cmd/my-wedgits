package com.stickerbook.app.tickets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.stickerbook.app.data.Library
import com.stickerbook.app.links.LinkArt
import com.stickerbook.app.links.LinkMeta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

/**
 * Sharp copies of posters for the ticket that fills the screen. They are only copies: Android may throw them away, the backup leaves them out,
 * and one is used only if it shows the same picture as the poster that is there.
 */
object Sharp {
    private const val WIDE = 1280
    private val tried = java.util.Collections.synchronizedSet(HashSet<String>())
    private fun file(c: Context, id: String) = File(File(c.cacheDir, "posters").apply { mkdirs() }, "$id.jpg")

    /** The sharp copy, unless the poster was changed since. */
    fun of(c: Context, id: String): File? = file(c, id).takeIf { it.length() > 0 && it.lastModified() >= LinkArt.coverFile(c, id).lastModified() }

    /** Small differences come from the size; another picture is far off. */
    fun same(a: Bitmap, b: Bitmap): Boolean {
        if (abs(a.width / a.height.toFloat() - b.width / b.height.toFloat()) > .05f) return false
        val x = Bitmap.createScaledBitmap(a, 12, 18, true); val y = Bitmap.createScaledBitmap(b, 12, 18, true); var d = 0
        for (i in 0 until 12) for (j in 0 until 18) { val p = x.getPixel(i, j); val q = y.getPixel(i, j); d += abs(Color.red(p) - Color.red(q)) + abs(Color.green(p) - Color.green(q)) + abs(Color.blue(p) - Color.blue(q)) }
        return d / (12f * 18 * 3) < 14f
    }

    /** True when there is a new one. Each poster is tried once while the app is open, and never again when it turned out to be another picture. */
    suspend fun fetch(c: Context, id: String, picture: suspend (String) -> Bitmap? = { LinkMeta.image(Cinema.big(it), 1900) }): Boolean = withContext(Dispatchers.IO) {
        val f = file(c, id); val cover = LinkArt.coverFile(c, id)
        if (!cover.exists() || (f.exists() && f.lastModified() >= cover.lastModified()) || !tried.add(id)) return@withContext false
        val old = TicketArt.poster(c, id, 200) ?: return@withContext false
        val b = try { imdb(c, id)?.let { picture(it) } } catch (e: CancellationException) { tried -= id; throw e } ?: return@withContext false // swiped on: another time
        if (!same(old, b)) { f.writeBytes(ByteArray(0)); return@withContext false }
        val s = if (b.width > WIDE) Bitmap.createScaledBitmap(b, WIDE, b.height * WIDE / b.width, true) else b
        val part = File(f.path + ".part"); part.outputStream().use { s.compress(Bitmap.CompressFormat.JPEG, 90, it) }; part.renameTo(f)
    }

    /** The IMDb number of the film or show whose poster this is. */
    suspend fun imdb(c: Context, id: String): String? = numbers[id] ?: ask(c, id)?.also { numbers[id] = it }
    private val numbers = java.util.concurrent.ConcurrentHashMap<String, String>()
    private suspend fun ask(c: Context, id: String): String? {
        val all = TicketStore.load(c); all.shows.find { (it.sticker ?: Life.file(it.id)) == id }?.let { s -> return s.id.removePrefix("imdb:").takeIf { it.startsWith("tt") } ?: Cinema.search(s.name)?.let { Cinema.same(it, listOf(s.name), s.year, true)?.id } }
        val s = Library.load(c).stickers.find { it.id == id } ?: return null
        (Regex("tt\\d{6,}").find(s.url)?.value ?: all.films[id]?.film?.removePrefix("imdb:")?.takeIf { it.startsWith("tt") })?.let { return it }
        val t = TicketRules().read(s, 0); return Cinema.search(t.title)?.let { Cinema.same(it, listOf(t.title), t.year?.toIntOrNull(), false)?.id }
    }
}
