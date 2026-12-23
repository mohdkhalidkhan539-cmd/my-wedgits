package com.stickerbook.app.film

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import android.util.LruCache
import com.stickerbook.app.data.SafeFile
import com.stickerbook.app.widget.Crisp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/**
 * The film: a list of days (film.json) and a copy of every photo, so that one deleted from the gallery stays here. All of it is in the
 * folder "film", which Google's backup leaves out (xml/backup_rules): it allows 25 MB for everything together and would keep nothing at all.
 */
object FilmStore {
    private const val LARGE = 2400
    private const val SMALL = 640
    private val lock = Any()
    private fun dir(c: Context) = File(c.filesDir, "film").apply { mkdirs() }
    private fun list(c: Context) = File(dir(c), "film.json")
    fun photo(c: Context, file: String) = File(dir(c), file)
    fun small(c: Context, file: String) = File(dir(c), file.removeSuffix(".jpg") + "-s.jpg")

    fun load(c: Context): Reel = synchronized(lock) { SafeFile.read(list(c), Reel::read) ?: Reel() }
    /** Changes what is on the phone right now. */
    fun update(c: Context, change: (Reel) -> Reel): Reel = synchronized(lock) { val was = load(c); change(was).also { if (it != was) SafeFile.write(list(c), it.text()) } }
    fun write(c: Context, day: LocalDate, line: String): Reel = update(c) { it.write(day, line) }

    /** Keeps our own copy of the picture at [from] as the photo of [day]. False if it can't be read; then nothing has changed. */
    suspend fun add(c: Context, day: LocalDate, from: Uri): Boolean = withContext(Dispatchers.IO) {
        val file = "$day-${System.currentTimeMillis()}.jpg"
        val ok = runCatching {
            val b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, from)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val s = min(1f, LARGE / max(info.size.width, info.size.height).toFloat())
                if (s < 1f) d.setTargetSize((info.size.width * s).toInt().coerceAtLeast(1), (info.size.height * s).toInt().coerceAtLeast(1))
            }
            fun save(p: Bitmap, f: File, q: Int) = f.outputStream().use { o -> check(p.compress(Bitmap.CompressFormat.JPEG, q, o)); o.fd.sync() }
            save(b, photo(c, file), 88)
            val s = min(1f, SMALL / max(b.width, b.height).toFloat())
            save(Crisp.shrink(b, (b.width * s).toInt(), (b.height * s).toInt()), small(c, file), 85)
            var old: Shot? = null
            update(c) { old = it.shots.find { s -> s.day == day }; it.put(day, file, System.currentTimeMillis()) }
            old?.let { photo(c, it.file).delete(); small(c, it.file).delete() }
        }.onFailure { Log.w("Film", "Photo not added", it) }.isSuccess
        if (!ok) { photo(c, file).delete(); small(c, file).delete() }
        ok
    }

    private val seen = object : LruCache<String, Bitmap>(64 * 1024) { override fun sizeOf(k: String, b: Bitmap) = b.byteCount / 1024 }
    /** Four sizes are kept ready: for the sheet, for the film, for a finer film and for one large frame. The number is the short side they need. */
    private enum class Fine(val px: Int) { SHEET(300), SMALL(480), LARGE(900), ALL(2400) }
    private fun fine(px: Int) = Fine.entries.first { px <= it.px || it == Fine.ALL }

    /** The whole photo if it is ready to be drawn. */
    fun ready(s: Shot, px: Int): Bitmap? = seen.get(s.file + fine(px))

    /** The whole photo, its short side at least about [px] where the file has that; null if the file is gone. */
    fun picture(c: Context, s: Shot, px: Int): Bitmap? = ready(s, px) ?: runCatching {
        val z = fine(px)
        val f = small(c, s.file).takeIf { z <= Fine.SMALL && it.exists() } ?: photo(c, s.file)
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true; BitmapFactory.decodeFile(f.path, this) }
        val need = when (z) { Fine.SHEET -> 200; Fine.SMALL -> 400; Fine.LARGE -> 700; Fine.ALL -> 1100 }
        var n = 1; while (min(o.outWidth, o.outHeight) / (n * 2) >= need) n *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = n })?.also { seen.put(s.file + z, it) }
    }.getOrNull()
}
