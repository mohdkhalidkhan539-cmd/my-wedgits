package com.stickerbook.app.tickets

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import com.stickerbook.app.data.Sticker
import java.time.LocalDateTime
import java.time.ZoneId

/** Films that don't exist, with painted posters: real ones don't belong in this repository. */
object MadeUp {
    private fun at(m: Int, d: Int) = LocalDateTime.of(2026, m, d, 21, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun film(id: String, title: String, info: String, m: Int, d: Int, stars: Int, note: String = "") = Sticker(id, "all", 1.45f, 0f, 1L, kind = "link", title = title, ltype = "Movie", info = info, watched = at(m, d), rating = stars, note = note, cols = listOf("all"), url = "")
    val films = listOf(
        film("f1", "Copper Moon", "2014 · 2h 49m · Drama · Dir. Ada Lindqvist", 12, 20, 5, "The landing scene again with the volume all the way up."),
        film("f2", "Paper Boats", "2016 · 1h 46m · Dir. Ken Mori", 12, 14, 5), film("f3", "KTR", "2022 · 3h 7m", 12, 6, 4),
        film("f4", "The Long Way Back to the Lighthouse Keeper's Daughter", "2024 · 2h 46m · Dir. Someone With A Longname, Another Person", 11, 29, 4),
        film("f5", "Sandstorm: Part Two", "", 11, 21, 0), film("f6", "Night Bus", "2001 · 2h 5m", 11, 8, 5), film("f7", "Unputdownable", "2010 · 2h 28m", 10, 25, 3))
    val tickets get() = TicketRules().of(films).map { it.copy(no = it.no + 17) }

    fun poster(n: Int): Bitmap {
        val w = 400f; val h = 600f; val b = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        val sky = listOf(0xFF2B4A6F to 0xFFF2B07A, 0xFF1D7FD0 to 0xFFBFE6F5, 0xFFD9A25C to 0xFF7A4A2A, 0xFF23214A to 0xFFB05A8A, 0xFFF0A03C to 0xFF8A3A1A)[n % 5]
        c.drawRect(0f, 0f, w, h, Paint().apply { shader = LinearGradient(0f, 0f, 0f, h * .7f, sky.first.toInt(), sky.second.toInt(), Shader.TileMode.CLAMP) })
        c.drawCircle(w * (.3f + n % 3 * .2f), h * .3f, 62f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFF1D0.toInt() })
        for (i in 0..2) c.drawPath(Path().apply { moveTo(0f, h * (.52f + i * .12f)); cubicTo(w * .3f, h * (.4f + i * .13f), w * .6f, h * (.66f + i * .1f), w, h * (.5f + i * .12f)); lineTo(w, h); lineTo(0f, h); close() }, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = listOf(0xFF6A5570, 0xFF3E3A55, 0xFF1E2033)[i].toInt() })
        return b
    }
}
