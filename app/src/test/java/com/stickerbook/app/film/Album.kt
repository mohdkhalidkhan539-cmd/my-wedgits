package com.stickerbook.app.film

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import java.time.LocalDate

/** Half a year of painted photos (no real ones in this repository), some of them standing. */
object Album {
    val today: LocalDate = LocalDate.of(2026, 12, 23)
    private val NAMES = listOf("sea", "bike", "cat", "night", "fruit", "chai", "hills", "rain")
    private val read = HashMap<String, Bitmap>()
    fun picture(n: String): Bitmap = read.getOrPut(n) { javaClass.getResourceAsStream("/film/$n.webp")!!.use { BitmapFactory.decodeStream(it) } }
    /** [n] as if taken with the phone upright: 3 wide, 4 high. */
    private fun upright(n: String) = read.getOrPut("$n up") { picture(n).let { Bitmap.createBitmap(it, (it.width - it.height * 3 / 4) / 2, 0, it.height * 3 / 4, it.height, Matrix().apply { setScale(2f, 2f) }, true) } }
    fun of(s: Shot): Bitmap = if (s.file.endsWith("up.jpg")) upright(s.file.substringBefore(" ")) else picture(s.file.substringBefore(" "))

    private val missed = setOf("2026-12-14", "2026-10-05", "2026-10-06", "2026-10-20", "2026-08-08", "2026-08-09")
    fun reel(withToday: Boolean = false, from: LocalDate = LocalDate.of(2026, 7, 1)): Reel = Reel(generateSequence(from) { it.plusDays(1) }.takeWhile { it < today || withToday && it == today }.filter { "$it" !in missed }.map { d ->
        val n = when { d == today -> "cat"; d.dayOfYear == today.dayOfYear - 1 -> "hills"; d.dayOfYear == today.dayOfYear - 2 -> "chai"; else -> NAMES[(d.dayOfYear * 3 + d.dayOfYear / 7) % 8] }
        Shot(d, "$n ${if (d.dayOfMonth % 5 == 3) "$d up" else "$d"}.jpg", if (d == today.minusDays(1)) "First clear morning this week.\nYou could see all the hills." else "")
    }.toList())

    /** Puts them on the phone, with their pictures. */
    fun fill(c: Context, withToday: Boolean = false, from: LocalDate = LocalDate.of(2026, 7, 1)) {
        val r = reel(withToday, from); FilmStore.update(c) { r }
        val done = HashMap<Bitmap, ByteArray>()
        for (s in r.shots) { val b = of(s); val bytes = done.getOrPut(b) { java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray() }; FilmStore.photo(c, s.file).writeBytes(bytes); FilmStore.small(c, s.file).writeBytes(bytes) }
    }
}
