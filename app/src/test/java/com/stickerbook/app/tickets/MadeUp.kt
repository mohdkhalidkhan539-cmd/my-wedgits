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
    // ---- one ticket in every state, as it is on the evening of 24 December ----
    private fun at(m: Int, d: Int, h: Int, min: Int) = LocalDateTime.of(2026, m, d, h, min).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val now = at(12, 24, 20, 0)
    private fun one(id: String, title: String, info: String, seen: Long = 0, added: Int = 1) = Sticker(id, "all", 1.45f, 0f, at(12, added, 12, 0), kind = "link", title = title, ltype = "Movie", info = info, watched = seen, cols = listOf("all"), url = "")
    val every = listOf(
        one("moon", "Copper Moon", "2024 · 2h 11m · Drama"),
        one("mango", "Mango Summer", "2025 · 2h 12m · Comedy", added = 20), one("rain", "Paper Rain", "2023 · 1h 48m · Thriller", added = 18), one("low", "Low Battery", "2024 · 1h 39m · Comedy", added = 15), one("kettle", "The Second Kettle on the Left", "2022 · 58m · Drama", added = 14),
        one("hills", "Far Hills", "2027 · 2h 20m · Adventure"), one("boat", "The Mango Boat", "2027 · Comedy"),
        one("bus", "Night Bus", "2022 · 1h 54m · Thriller", at(3, 14, 23, 34)),
        one("cat", "The Cat Upstairs", "2021 · 1h 38m · Comedy", at(12, 12, 20, 48)), one("wall", "Wall", "2016 · 2h 2m · Comedy", at(12, 12, 23, 7)), one("chai", "Chai", "2020 · 1h 58m · Comedy", at(12, 13, 1, 28)),
        one("lamp", "The Last Lamp", "2019 · 2h 8m · Drama", at(12, 6, 21, 0)), one("sea", "Sandstorm: Part Two", "2024 · 2h 46m · Adventure", at(11, 28, 21, 0)), one("tyre", "Flat Tyre", "2019 · 1h 31m · Comedy", at(11, 21, 21, 0)), one("ktr", "KTR", "2022 · 3h 7m · Action", at(11, 2, 21, 0)),
        one("dust", "Dust Road", "2023 · 2h 5m · Drama"),
    )
    private fun run(vararg t: Long) = Run(t.toList().chunked(2).map { (a, b) -> Stretch(a, b) })
    private fun eps(season: Int, n: Int, day: Int) = (1..n).associate { "$season:$it" to at(12, day + it / 2, 22, it) }
    val kept = Kept(mapOf(
        "moon" to Extra("imdb:tt1", true, 79 * 60_000L, 131 * 60_000L, at(12, 19, 22, 0), at(12, 23, 23, 0)), "mango" to Extra("imdb:tt2", true), "hills" to Extra(out = "2027-01-05"), "boat" to Extra(out = "2027-02-14"),
        "bus" to Extra("imdb:tt3", true, runs = listOf(run(at(12, 19, 21, 40), at(12, 19, 22, 30), at(12, 19, 22, 42), at(12, 19, 23, 46)))),
        "cat" to Extra(runs = listOf(run(at(12, 12, 19, 10), at(12, 12, 20, 48)))), "wall" to Extra(runs = listOf(run(at(12, 12, 21, 5), at(12, 12, 23, 7)))), "chai" to Extra(runs = listOf(run(at(12, 12, 23, 30), at(12, 13, 1, 28)))),
        "dust" to Extra(at = 30 * 60_000L, of = 125 * 60_000L, began = at(10, 3, 22, 0), last = at(10, 3, 23, 0), gaveUp = at(11, 1, 10, 0)),
    ), listOf(
        Show("imdb:tt8", "Lantern Town", 2025, true, 24, mapOf(1 to 12, 2 to 12), eps(1, 12, 1) + eps(2, 8, 10), have = setOf("2:9", "2:10"), tonight = "anilist:8", now = Place("2:9", 9 * 60_000L, 24 * 60_000L, at(12, 22, 22, 30)), runs = mapOf("2:7" to listOf(run(at(12, 13, 21, 40), at(12, 13, 22, 3))), "2:8" to listOf(run(at(12, 13, 22, 4), at(12, 13, 22, 28))))),
        Show("imdb:tt9", "Harbour", 2020, false, 48, mapOf(1 to 10), eps(1, 10, 2), tonight = "tvmaze:9"), Show("imdb:tt7", "The Long Voyage", 1999, true, 24, mapOf(1 to 60), eps(1, 30, 1)),
    ), mapOf("Comedy" to listOf("cat", "chai", "wall", "tyre"), "Drama" to listOf("lamp", "moon")))
    val box get() = Life().box(every, kept, now)
    val names get() = every.map { it.id } + kept.shows.map { Life.file(it.id) }

    val tickets get() = TicketRules().of(films).map { it.copy(no = it.no + 17) }

    /** A film's own lettering, as those come: 800 x 310, with empty space around. */
    fun letters(t: String, color: Int, plate: Int = 0): Bitmap = Bitmap.createBitmap(800, 310, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; textSize = 130f; textAlign = Paint.Align.CENTER; typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD_ITALIC) }
        while (p.measureText(t) > 700) p.textSize -= 2f
        if (plate != 0) c.drawRoundRect(20f, 60f, 780f, 250f, 20f, 20f, Paint().apply { this.color = plate }); c.drawText(t, 400f, 195f, p)
    }

    fun poster(n: Int): Bitmap {
        val w = 400f; val h = 600f; val b = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        val sky = listOf(0xFF2B4A6F to 0xFFF2B07A, 0xFF1D7FD0 to 0xFFBFE6F5, 0xFFD9A25C to 0xFF7A4A2A, 0xFF23214A to 0xFFB05A8A, 0xFFF0A03C to 0xFF8A3A1A)[n % 5]
        c.drawRect(0f, 0f, w, h, Paint().apply { shader = LinearGradient(0f, 0f, 0f, h * .7f, sky.first.toInt(), sky.second.toInt(), Shader.TileMode.CLAMP) })
        c.drawCircle(w * (.3f + n % 3 * .2f), h * .3f, 62f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFF1D0.toInt() })
        for (i in 0..2) c.drawPath(Path().apply { moveTo(0f, h * (.52f + i * .12f)); cubicTo(w * .3f, h * (.4f + i * .13f), w * .6f, h * (.66f + i * .1f), w, h * (.5f + i * .12f)); lineTo(w, h); lineTo(0f, h); close() }, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = listOf(0xFF6A5570, 0xFF3E3A55, 0xFF1E2033)[i].toInt() })
        return b
    }
}
