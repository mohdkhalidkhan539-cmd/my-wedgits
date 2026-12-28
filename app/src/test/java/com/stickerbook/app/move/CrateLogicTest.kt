package com.stickerbook.app.move

import android.content.Context
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

/** Moving house: everything arrives, or nothing is touched. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrateLogicTest {
    @get:org.junit.Rule val settled = com.stickerbook.app.Settled()
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private fun file(n: String) = File(c.filesDir, n).apply { parentFile!!.mkdirs() }
    private val photo = kotlin.random.Random(7).nextBytes(70_000)
    private fun prefs(n: String) = c.getSharedPreferences(n, Context.MODE_PRIVATE)
    private fun full(): ByteArray {
        file("todo.json").writeText("[tasks]"); file("todo.json.bak").writeText("[older]"); file("stickers/a_s.png").writeBytes(photo); file("film/film.json").writeText("[film]")
        file("voice/x.wav").writeText("sound"); file("datastore/appWidget-3").writeText("not the owner's"); file("pages.json.bad").writeText("broken")
        prefs("steps").edit().putInt("goal", 8000).putString("days", "{\"2026-12-28\":5}").putLong("raw", 1L shl 40).putBoolean("asked", true).commit()
        prefs("tickets").edit().putStringSet("told", setOf("a", "b")).commit(); prefs("widget").edit().putString("style", "x").commit()
        return ByteArrayOutputStream().also { Crate.pack(c, it) }.toByteArray()
    }
    private fun box() = File(c.filesDir, "arriving").apply { deleteRecursively(); mkdirs() }

    @Test
    fun everythingArrives() {
        val zip = full(); assertEquals(70_000L + 7 + 7 + 6 + 5, Crate.size(c))
        // the other app: something small was made there already
        c.filesDir.listFiles()!!.forEach { it.deleteRecursively() }; listOf("steps", "tickets", "widget").forEach { prefs(it).edit().clear().commit() }
        file("todo.json").writeText("[new here]")
        val b = box(); var heard = 0L; val set = Crate.unpack(zip.inputStream(), b) { heard = it }
        assertNotNull(set); assertEquals(70_025L, heard); Crate.settle(c, b, set!!)
        assertEquals("[tasks]", file("todo.json").readText()); assertEquals("[older]", file("todo.json.bak").readText()); assertEquals("[new here]", file("before/todo.json").readText())
        assertArrayEquals(photo, file("stickers/a_s.png").readBytes()); assertEquals("[film]", file("film/film.json").readText()); assertEquals("sound", file("voice/x.wav").readText())
        assertFalse(File(c.filesDir, "datastore").exists()); assertFalse(file("pages.json.bad").exists()); assertFalse(b.exists())
        assertEquals(8000, prefs("steps").getInt("goal", 0)); assertEquals(1L shl 40, prefs("steps").getLong("raw", 0)); assertEquals(setOf("a", "b"), prefs("tickets").getStringSet("told", null))
        assertFalse("this app has not asked yet", prefs("steps").contains("asked")); assertFalse(prefs("widget").contains("style"))
    }

    @Test
    fun halfIsNothing() {
        val zip = full()
        for (n in listOf(0, 40, zip.size / 2, zip.size * 9 / 10)) assertNull("cut at $n", runCatching { Crate.unpack(zip.copyOf(n).inputStream(), box()) }.getOrNull())
    }

    @Test
    fun nothingStrangeComesIn() {
        val o = ByteArrayOutputStream(); java.util.zip.ZipOutputStream(o).use { z -> z.putNextEntry(java.util.zip.ZipEntry("stickers/../../evil")); z.write(1); z.closeEntry() }
        assertNull(Crate.unpack(o.toByteArray().inputStream(), box())); assertFalse(File(c.filesDir.parentFile, "evil").exists())
    }

    @Test
    fun theDoorOpensForNobodyElse() {
        val u = android.net.Uri.parse("content://${Crate.DOOR}/all")
        assertTrue(runCatching { org.robolectric.Robolectric.buildContentProvider(MoveDoor::class.java).create(Crate.DOOR).get().openFile(u, "r") }.exceptionOrNull() is SecurityException)
    }
}
