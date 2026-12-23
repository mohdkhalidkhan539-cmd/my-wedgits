package com.stickerbook.app.spend

import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.util.LruCache
import com.stickerbook.app.cut.StickerMaker
import com.stickerbook.app.links.LinkMeta
import com.stickerbook.app.widget.Crisp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The sticker a bill wears on its date: a well known app's logo, found by the bill's name, or a photo of your own, cut out.
 * Kept as small pictures in the app's own folder; a bill holds the name of its file.
 */
object BillPicture {
    private const val SIDE = 288
    /** how it reaches the internet; tests put their own answers here */
    internal var text: suspend (String) -> String? = { LinkMeta.text(it) }
    internal var image: suspend (String) -> Bitmap? = { LinkMeta.image(it, 512) }
    private fun dir(c: Context) = File(c.filesDir, "spend").apply { mkdirs() }

    // ---- where they come from ----
    /** The logo for a bill called [name], or null when unsure. Your own phone is asked first, then Apple's public app search. */
    suspend fun logo(c: Context, name: String): Bitmap? = withContext(Dispatchers.IO) {
        val app = Logos.best(name, apps(c)) { it.second }
        if (app != null) runCatching { app.first.loadIcon(c.packageManager) }.getOrNull()?.let { return@withContext logo(it) }
        for (term in Logos.terms(name)) {
            val found = text("https://itunes.apple.com/search?entity=software&country=in&limit=10&term=" + URLEncoder.encode(term, "UTF-8")) ?: return@withContext null
            Logos.search(name, found)?.let { image(it) }?.let { return@withContext plate(it) }
        }
        null
    }

    /** Reading an app's name is slow, so each one is remembered. */
    private val names = ConcurrentHashMap<String, String>()

    /** The apps on this phone with their names. */
    private fun apps(c: Context): List<Pair<ResolveInfo, String>> {
        val pm = c.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != c.packageName }
            .map { it to names.getOrPut("${it.activityInfo.packageName}/${it.activityInfo.name}") { it.loadLabel(pm).toString() } }
    }

    /** An app's icon as a sticker. Newer icons come in layers larger than what is meant to be seen. */
    internal fun logo(icon: Drawable): Bitmap {
        val b = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        if (icon is AdaptiveIconDrawable) {
            val out = (SIDE * AdaptiveIconDrawable.getExtraInsetFraction()).roundToInt()
            listOfNotNull(icon.background, icon.foreground).forEach { it.setBounds(-out, -out, SIDE + out, SIDE + out); it.draw(cv) }
        } else { icon.setBounds(0, 0, SIDE, SIDE); icon.draw(cv) }
        return plate(b)
    }

    /** A square picture with rounded corners and a white sticker edge. */
    private fun plate(b: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        val s = SIDE.toFloat(); val edge = s * 0.075f; val r = s * 0.3f
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color = android.graphics.Color.WHITE }
        cv.drawRoundRect(RectF(0f, 0f, s, s), r, r, p)
        val inner = s - 2 * edge
        val src = Crisp.shrink(b, inner.roundToInt(), inner.roundToInt())
        p.shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setTranslate(edge, edge) }) }
        cv.drawRoundRect(RectF(edge, edge, s - edge, s - edge), r - edge, r - edge, p)
        return out
    }

    /** Your own picture, cut out like on the moodboard. One that is already cut out only gets the white edge. */
    suspend fun own(c: Context, uri: Uri): Bitmap? = withContext(Dispatchers.Default) {
        runCatching {
            val b = StickerMaker.decode(c, uri)
            if (b.hasAlpha() && StickerMaker.alphaCoverage(b) < 0.95f) StickerMaker.dieCut(StickerMaker.shrink(b, SIDE)) else StickerMaker.cut(b, SIDE)
        }.getOrNull()
    }

    // ---- kept on the phone ----
    /** Keeps [b]; what it returns is what the bill remembers. */
    fun save(c: Context, b: Bitmap, logo: Boolean): String {
        val name = (if (logo) "logo-" else "own-") + newId() + ".png"
        FileOutputStream(File(dir(c), name)).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return name
    }

    fun isLogo(name: String) = name.startsWith("logo-")
    fun read(c: Context, name: String): Bitmap? = File(dir(c), name).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    /** Clears away pictures no bill uses any more. Young ones may belong to a bill that is just being made. */
    fun tidy(c: Context, bills: List<Bill>) {
        val used = bills.mapNotNull { it.picture }.toSet()
        dir(c).listFiles()?.filter { it.name !in used && System.currentTimeMillis() - it.lastModified() > 86_400_000L }?.forEach { it.delete() }
    }

    // ---- ready to draw ----
    /** A sticker [w] x [h] pixels, inside [image] with room around it ([pad]) for its soft shadow. */
    class Pic(val image: Bitmap, val w: Int, val h: Int, val pad: Int)

    private val ready = LruCache<String, Pic>(60)
    fun ready(name: String, side: Int): Pic? = ready.get("$name $side")

    /** A bill's sticker, as large as fits in a square of [side] pixels. */
    fun pic(c: Context, name: String, side: Int): Pic? = ready(name, side) ?: read(c, name)?.let { pic(it, side) }?.also { ready.put("$name $side", it) }

    fun pic(b: Bitmap, side: Int): Pic {
        val k = min(side.toFloat() / b.width, side.toFloat() / b.height)
        val w = (b.width * k).roundToInt().coerceAtLeast(1); val h = (b.height * k).roundToInt().coerceAtLeast(1)
        val s = Crisp.shrink(b, w, h)
        val pad = (side * 0.16f).roundToInt()
        val out = Bitmap.createBitmap(w + 2 * pad, h + 2 * pad, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        cv.drawBitmap(s.extractAlpha(), pad.toFloat(), pad + side * 0.035f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x70000000; maskFilter = BlurMaskFilter((side * 0.05f).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
        })
        cv.drawBitmap(s, pad.toFloat(), pad.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))
        return Pic(out, w, h, pad)
    }
}
