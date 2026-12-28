package com.stickerbook.app.move

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Everything the owner has saved, in one zip that is only ever read whole: its last entry says how many files there are and how
 * large they are together, and without it nothing is used. The same file stands in Stickerbook, which packs, and in One Collection,
 * which unpacks: change both.
 */
object Crate {
    const val DOOR = "com.stickerbook.app.move"
    const val FROM = "com.stickerbook.app"
    const val TO = "com.stickerbook.one"

    private val lists = listOf("library.json", "todo.json", "tickets.json", "tonight.json", "spend.json", "work.json", "pages.json")
    private val folders = listOf("stickers", "links", "film", "spend", "tasks", "voice")
    /** Settings that belong to the owner. What belongs to a placed widget, a permission or this moment stays behind. */
    private val settings = mapOf("look" to emptySet<String>(), "hints" to emptySet(), "tickets" to emptySet(), "steps" to setOf("asked"))
    private const val PIECE = 1 shl 17
    private const val SET = "settings"; private const val END = "end"
    private val okay = Regex("^((" + lists.joinToString("|") { Regex.escape(it) } + ")(\\.bak)?|(" + folders.joinToString("|") + ")/[A-Za-z0-9._-]+)$")

    private fun files(root: File): List<Pair<String, File>> =
        folders.flatMap { d -> File(root, d).listFiles().orEmpty().filter { it.isFile }.map { "$d/${it.name}" to it } } +
            lists.flatMap { listOf(it, "$it.bak") }.map { it to File(root, it) }.filter { it.second.isFile }

    fun size(c: Context): Long = files(c.filesDir).filter { okay.matches(it.first) }.sumOf { it.second.length() }

    fun pack(c: Context, out: OutputStream) {
        ZipOutputStream(out.buffered(PIECE)).use { z ->
            z.setLevel(0) // nearly all of it is pictures, which don't get smaller
            fun text(n: String, t: String) { z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() }
            text(SET, settings.entries.fold(JSONObject()) { o, (name, not) -> o.put(name, write(c.getSharedPreferences(name, Context.MODE_PRIVATE).all.filterKeys { it !in not })) }.toString())
            var n = 0; var bytes = 0L
            for ((name, f) in files(c.filesDir)) {
                if (!okay.matches(name)) continue
                val from = runCatching { f.inputStream() }.getOrNull() ?: continue // thrown away this very moment
                z.putNextEntry(ZipEntry(name)); bytes += from.use { it.copyTo(z, PIECE) }; z.closeEntry(); n++
            }
            text(END, JSONObject().put("files", n).put("bytes", bytes).toString())
        }
    }

    /** Puts everything into [to], an empty folder, and gives the settings; null if anything is missing or strange. [heard]: bytes so far. */
    fun unpack(from: InputStream, to: File, heard: (Long) -> Unit = {}): JSONObject? {
        var set: JSONObject? = null; var whole = false; var n = 0; var bytes = 0L
        ZipInputStream(from.buffered(PIECE)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                fun text() = JSONObject(String(object : FilterInputStream(z) { override fun close() {} }.readBytes()))
                when {
                    e.name == SET -> set = text()
                    e.name == END -> whole = text().let { it.getInt("files") == n && it.getLong("bytes") == bytes }
                    !okay.matches(e.name) -> return null
                    else -> { val f = File(to, e.name); f.parentFile?.mkdirs(); f.outputStream().use { bytes += z.copyTo(it, PIECE) }; n++; heard(bytes) }
                }
            }
        }
        return set?.takeIf { whole }
    }

    /**
     * The things unpacked in [box] become this app's own. What was here before is kept in files/before. The settings are written at once,
     * not a moment later, as the app starts afresh right after.
     */
    fun settle(c: Context, box: File, set: JSONObject) {
        val before = File(c.filesDir, "before")
        for (name in lists.flatMap { listOf(it, "$it.bak") } + folders) {
            val here = File(c.filesDir, name); val new = File(box, name)
            if (here.exists()) { val old = File(before.apply { mkdirs() }, name); if (old.exists()) here.deleteRecursively() else check(here.renameTo(old)) { name } }
            if (new.exists()) check(new.renameTo(here)) { name }
        }
        for (name in settings.keys) set.optJSONObject(name)?.let { read(c.getSharedPreferences(name, Context.MODE_PRIVATE), it) }
        box.deleteRecursively()
    }

    private fun write(all: Map<String, *>): JSONObject = JSONObject().apply {
        for ((k, v) in all) when (v) {
            is Boolean -> put(k, JSONArray().put("b").put(v)); is Int -> put(k, JSONArray().put("i").put(v)); is Long -> put(k, JSONArray().put("l").put(v))
            is Float -> put(k, JSONArray().put("f").put(v.toDouble())); is String -> put(k, JSONArray().put("s").put(v)); is Set<*> -> put(k, JSONArray().put("m").put(JSONArray(v.toList())))
        }
    }

    private fun read(p: android.content.SharedPreferences, o: JSONObject) {
        val e = p.edit()
        for (k in o.keys()) { val a = o.getJSONArray(k); when (a.getString(0)) {
            "b" -> e.putBoolean(k, a.getBoolean(1)); "i" -> e.putInt(k, a.getInt(1)); "l" -> e.putLong(k, a.getLong(1)); "f" -> e.putFloat(k, a.getDouble(1).toFloat())
            "s" -> e.putString(k, a.getString(1)); "m" -> e.putStringSet(k, a.getJSONArray(1).let { m -> (0 until m.length()).map(m::getString).toSet() })
        } }
        e.commit()
    }
}
