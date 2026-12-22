package com.stickerbook.app.data

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * A small text file that must never be lost. Each save keeps the version before it (name.bak). If the file turns out
 * to be damaged it is set aside (name.bad), never written over, and the version before it is used.
 */
object SafeFile {
    private fun side(f: File, ext: String) = File(f.parentFile, f.name + ext)

    /** What [parse] makes of the file, else of the version before it; null if there is nothing usable. [parse] throws on damaged text. */
    fun <T : Any> read(f: File, parse: (String) -> T): T? {
        if (f.exists()) {
            val text = f.readText()
            runCatching { parse(text) }.getOrNull()?.let { return it }
            Files.move(f.toPath(), side(f, ".bad").toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        val bak = side(f, ".bak")
        return if (bak.exists()) runCatching { parse(bak.readText()) }.getOrNull() else null
    }

    /** Written in full to the side first, then swapped in, so a crash half way leaves the old or the new, never half of one. */
    fun write(f: File, text: String) {
        val tmp = side(f, ".tmp")
        FileOutputStream(tmp).use { it.write(text.toByteArray()); it.fd.sync() }
        if (f.exists()) Files.move(f.toPath(), side(f, ".bak").toPath(), StandardCopyOption.REPLACE_EXISTING)
        Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}
