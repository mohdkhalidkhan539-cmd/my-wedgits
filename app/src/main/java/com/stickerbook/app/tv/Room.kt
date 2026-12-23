package com.stickerbook.app.tv

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The pixel man's room, 82 x 32 large pixels, drawn from the state in a [Show]. Frame 1 is the same moment half a second later. */
object Room {
    const val W = 82; const val H = 32
    private const val EYE = 0xFF1B1512.toInt()
    private val C = mapOf(
        "wall" to 0xE3D2B3, "wall2" to 0xDBC8A6, "skirt" to 0xF3EAD6, "floor" to 0xB98A5E, "floor2" to 0xA87A50, "rug" to 0x7C9A92, "rug2" to 0xA9BFB4, "wood" to 0x96643E, "woodD" to 0x704629,
        "cloth" to 0x5F7FA6, "clothD" to 0x7F9CC0, "pillow" to 0xFFFDF6, "sheet" to 0xEFE6D4, "sofa" to 0x5E8C6A, "sofaD" to 0x4A7355, "frame" to 0x7A4E2E, "paper" to 0xFBF6E8, "black" to 0x26231F, "metal" to 0xB9B4A8,
        "glass" to 0x3A0F0B, "ledoff" to 0x6E221A, "led" to 0xFF4A30, "sky" to 0x9CD0EA, "sun" to 0xFFD65A, "cloud" to 0xFFFFFF, "vinyl" to 0x1D1B19, "label" to 0xE8A33D, "pink" to 0xF0A0A8, "pinkD" to 0xD67E88,
        "hair" to 0x2B211B, "skin" to 0xE8B48C, "shirt" to 0xE8A33D, "pants" to 0x3F4E6B, "shoe" to 0x2B2723, "eye" to EYE, "red" to 0xE8442A, "gold" to 0xF0B840, "blue" to 0x4C93C9, "green" to 0x69A257, "purple" to 0x8E6BB0,
        "white" to 0xFFFFFF, "line" to 0x8B8577, "tick" to 0x4A7355, "shade" to 0xC6543A, "bulb" to 0xFFD65A,
    ).mapValues { it.value or 0xFF000000.toInt() }
    private val LET = mapOf('h' to "hair", 's' to "skin", 'c' to "shirt", 'p' to "pants", 'f' to "shoe", 'e' to "eye", 'W' to "white", 'k' to "line", 'r' to "red", 'g' to "gold", 'b' to "blue", 'm' to "metal", 'o' to "paper")
    private val LIT = setOf("led", "sun", "bulb")

    // the man, 11 pixels high; the second of each pair is the other frame
    private val LEGS = listOf("..ppp..", "..p.p..", "..p.p..", ".ff.ff.")
    private val STAND = listOf("..hhh..", "..hse..", "..sss..", "..ccc..", ".cccc..", ".c.ccc.", "..ccc..") + LEGS
    private val DANCE = listOf("..hhh.s", "..hse.c", "..sssc.", ".cccc..", "c.ccc..", "s.ccc..", "..ccc..", "..ppp..", ".p..pp.", ".p...p.", "ff...ff")
    private val SPRITES: Map<Pose, Pair<List<String>, List<String>>> = mapOf(
        Pose.STAND to (STAND to STAND.toMutableList().also { it[1] = "..hss.." }), // a blink
        Pose.CHEER to listOf("..hhh..", "s.hse.s", "c.sss.c", ".ccccc.", "..ccc..", "..ccc..", "..ccc..", "..ppp..", ".pp.pp.", ".p...p.", "ff...ff").let { it to it },
        Pose.DANCE to (DANCE to DANCE.map { it.reversed() }),
        Pose.WAVE to ((listOf("..hhh.s", "..hse.c", "..sssc.", ".cccc..", ".cccc..", ".c.cc..", "..ccc..") + LEGS) to (listOf("..hhh..", "..hse..", "..ssscs", ".cccc..", ".cccc..", ".c.cc..", "..ccc..") + LEGS)),
        Pose.CUP to listOf("..hhh...", "..hse...", "..sss...", "..cccsoo", "..cccsoo", "..ccc...", "..ccc...", "..ppp...", "..p.p...", "..p.p...", ".ff.ff..").let { it to it },
        Pose.BILL to listOf("..hhh....", "..hse....", "..sss....", "..cccsWWW", "..cccsWkW", "..ccc.WWW", "..ccc.WkW", "..ppp.WWW", "..p.p.WkW", "..p.p.WWW", ".ff.ff.WW").let { it to it },
        Pose.REACH to (listOf("..hhh..s", "..hse.c.", "..sssc..", ".cccc...", ".cccc...", ".c.cc...", "..ccc...", "..ppp...", "..p.p...", "..p.p...", ".ff.ff..").let { it to it.toMutableList().also { b -> b[0] = "..hhh..."; b[1] = "..hse..s"; b[2] = "..ssscc." } }),
        Pose.CROSS to listOf("..hhh..", "..hse..", "..sss..", "..ccc..", ".ccccc.", "c.ccc.c", ".sccc.s").let { (it + LEGS) to (it + LEGS) },
        Pose.SIT to listOf("..hhh..", "..hse..", "..sss..", "..ccc..", "..cccss", "..ccc..", "..ccc..", "..ppppp", "......p", "......p", "......p", "......ff").let { it to it.toMutableList().also { b -> b[3] = "..ccc.s"; b[4] = "..cccs." } },
        Pose.POPCORN to listOf("..hhh..", "..hse..", "..sss..", "..ccc..", "..cccss", "..ccc..", "..ccc..", "..ppppp", "......p", "......p", "......p", "......ff").let { it to it.toMutableList().also { b -> b[2] = "..sssW."; b[3] = "..cccs." } },
        Pose.SNAP to (listOf("..hhh...", "..hsfff.", "..ssfbfm", "..ccsff.", ".cccc...", "..ccc...", "..ccc...") + LEGS).let { it to it },
        Pose.LIE to listOf("hsss............", "hheeccccccpppppf", "hhssccccccppppff").let { it to it },
    )

    fun grid(o: Show, frame: Int): Array<Array<String>> {
        val g = Array(H) { Array(W) { "wall" } }
        fun r(x: Int, y: Int, w: Int, h: Int, m: String) { for (j in max(0, y) until min(H, y + h)) for (i in max(0, x) until min(W, x + w)) g[j][i] = m }
        fun p(x: Int, y: Int, m: String) = r(x, y, 1, 1, m)
        fun sp(x: Int, y: Int, rows: List<String>) = rows.forEachIndexed { j, row -> row.forEachIndexed { i, c -> LET[c]?.let { p(x + i, y + j, it) } } }
        for (x in 2 until W step 6) r(x, 0, 1, 25, "wall2")
        r(0, 25, W, 1, "skirt"); r(0, 26, W, 6, "floor"); for (x in 5 until W step 13) { r(x, 26, 1, 2, "floor2"); r(x + 6, 29, 1, 3, "floor2") }; r(0, 28, W, 1, "floor2")
        r(37, 29, 24, 2, "rug"); r(38, 30, 22, 1, "rug2"); for (i in 37 until 61 step 2) p(i, 31, "rug")
        // window
        r(4, 2, 13, 12, "frame"); r(5, 3, 11, 10, "sky")
        if (o.night) { r(11, 4, 3, 3, "cloud"); p(11, 4, "sky"); p(12, 5, "sky"); p(11, 5, "sky"); p(7, 5, "cloud"); p(8, 10, "cloud"); p(14, 9, "cloud") } else { r(12, 4, 3, 3, if (o.eve) "label" else "sun"); r(6, 9, 4, 1, "cloud"); r(7, 8, 2, 1, "cloud") }
        r(10, 3, 1, 10, "frame"); r(5, 8, 11, 1, "frame"); r(3, 14, 15, 1, "frame")
        // bed
        r(1, 18, 1, 9, "woodD"); r(2, 22, 17, 3, "sheet"); r(2, 25, 18, 1, "wood"); r(2, 26, 1, 1, "woodD"); r(2, 20, 4, 2, "pillow"); r(7, 21, 12, 4, "cloth"); r(7, 21, 2, 4, "clothD"); r(19, 20, 1, 7, "woodD")
        // cabinet: record player and money pig, the tickets on a string above
        r(23, 20, 13, 6, "wood"); r(22, 19, 15, 1, "woodD"); r(29, 20, 1, 6, "woodD"); p(28, 22, "metal"); p(30, 22, "metal"); r(23, 26, 1, 1, "woodD"); r(35, 26, 1, 1, "woodD")
        r(23, 17, 9, 2, "black"); r(24, 16, 6, 1, "vinyl"); r(if (o.music && frame == 1) 27 else 26, 16, 2, 1, "label"); p(31, 15, "metal"); p(30, if (o.music) 16 else 15, "metal"); if (o.music) p(24, 18, "led")
        r(33, 16, 4, 2, "pink"); p(36, 16, "pinkD"); p(33, 18, "pinkD"); p(35, 18, "pinkD"); p(35, 15, "pinkD"); p(35, 16, "eye")
        r(23, 3, 14, 1, "line")
        listOf("blue" to 23, "green" to 28, "gold" to 33).take(o.films).forEach { (m, x) -> r(x, 5, 4, 4, m); r(x, 9, 4, 2, "white"); r(x + 1, 10, 2, 1, "black"); p(x + 1, 4, "line") }
        // moodboard and sofa
        r(42, 2, 15, 12, "frame"); r(43, 3, 13, 10, "paper"); r(44, 4, 3, 4, "blue"); r(48, 4, 3, 3, "red"); r(52, 4, 3, 4, "gold"); r(44, 9, 4, 3, "green"); r(49, 8, 2, 4, "purple"); if (o.pose != Pose.REACH) r(52, 9, 3, 3, "pink")
        r(41, 17, 16, 6, "sofa"); r(39, 20, 3, 6, "sofa"); r(56, 20, 3, 6, "sofa"); r(42, 22, 14, 3, "sofaD"); r(49, 17, 1, 5, "sofaD"); r(40, 26, 1, 1, "woodD"); r(57, 26, 1, 1, "woodD")
        // lamp
        r(63, 0, 1, 3, "black"); r(61, 3, 5, 2, "shade"); r(62, 5, 3, 1, if (o.lamp) "bulb" else "sheet")
        // desk: the list above it, the meter on it
        r(69, 2, 9, 11, "paper"); r(69, 2, 9, 1, "line")
        for (i in 0..3) { val d = i < o.ticks; p(70, 4 + i * 2, if (d) "tick" else "red"); r(72, 4 + i * 2, intArrayOf(5, 4, 5, 3)[i], 1, if (d) "metal" else "line") }
        r(67, 19, 14, 1, "woodD"); r(68, 20, 1, 7, "woodD"); r(79, 20, 1, 7, "woodD"); r(74, 20, 5, 3, "wood"); p(76, 21, "metal")
        r(72, 14, 9, 5, "black"); r(73, 15, 7, 3, "glass"); val led = if (o.work) "led" else "ledoff"
        intArrayOf(73, 75, 77, 79).forEachIndexed { i, x -> p(x, 15, led); p(x, 15 + i % 2, led); p(x, 17, led) }
        r(61, 22, 5, 1, "woodD"); r(61, 17, 1, 5, "woodD"); r(61, 23, 1, 4, "woodD"); r(65, 23, 1, 4, "woodD")
        man(o, frame, ::r, ::p, ::sp)
        return g
    }

    private fun man(o: Show, f: Int, r: (Int, Int, Int, Int, String) -> Unit, p: (Int, Int, String) -> Unit, sp: (Int, Int, List<String>) -> Unit) {
        val note = listOf("..r", "..r", "rrr", "rr."); val x = o.x
        if (o.pose == Pose.SLEEP) {
            r(2, 18, 3, 1, "hair"); r(2, 20, 4, 2, "pillow"); sp(3, 19, listOf("hhss", "hses")); r(6, 20, 12, 1, "cloth"); p(5, 20, "skin")
            sp(8, 15 - f, listOf("WWW", ".W.", "WWW")); sp(13, 13 + f, listOf("WWWW", "..W.", ".W..", "WWWW"))
            return
        }
        val rows = SPRITES.getValue(o.pose).let { if (f == 0) it.first else it.second }
        val y = when (o.pose) { Pose.SIT, Pose.POPCORN -> 14; Pose.LIE -> 19; Pose.REACH -> 12; Pose.CHEER -> 18 - f; else -> 18 }
        if (o.pose == Pose.REACH) { r(x, 23, 7, 1, "metal"); r(x, 24, 1, 3, "metal"); r(x + 6, 24, 1, 3, "metal") }
        sp(x, y, rows)
        when (o.pose) {
            Pose.DANCE -> { sp(26, 12 - f, note); sp(46, 14 + f, note) }
            Pose.SIT -> if (o.phones) { r(x + 2, y - 1, 3, 1, "red"); p(x + 1, y, "red"); r(x + 1, y + 1, 2, 1, "red"); sp(26, 12 - f, note) }
            Pose.CUP -> { p(x + 6 + f, 17, "white"); p(x + 7 - f, 15, "white"); p(x + 6 + f, 13, "white") }
            Pose.LIE -> { sp(49, 26, listOf("ff.ff")); p(45, 17 - f, "blue"); p(43, 15 + f, "blue") }
            Pose.BILL -> if (f == 0) sp(x + 3, 12, listOf("r", "r", "r", ".", "r")) else sp(x + 3, 11, listOf("r", "r", "r", ".", "r"))
            Pose.CHEER -> listOf(Triple(-1, 13, "gold"), Triple(7, 15, "blue"), Triple(4, 14, "red"), Triple(-2, 19, "blue"), Triple(8, 20, "gold")).forEach { (a, b, c) -> p(x + a, b + f, c) }
            Pose.POPCORN -> sp(x + 6, 15, listOf("WgW", "rWr", "rWr"))
            Pose.SNAP -> if (f == 1) sp(x + 9, 17, listOf("W..W..W", ".W.W.W.", "..WWW..", "WWWWWWW", "..WWW..", ".W.W.W.", "W..W..W"))
            Pose.REACH -> sp(x + 7, 9 + f, listOf("bbb", "bWb", "bbb"))
            Pose.CROSS -> sp(x + 7, 13, listOf("WWWWWWW", if (f == 0) "WkWkWkW" else "WkWkWWW", "WWWWWWW", ".W....."))
            else -> {}
        }
    }

    /** The colour of a pixel: dark blue at night, with light around what glows; then as an old colour tube shows it. */
    fun colour(m: String, x: Int, y: Int, o: Show): Int {
        var c = C.getValue(m)
        if (m == "sky" && o.eve) c = 0xFFF2B27A.toInt()
        if (m == "sky" && o.night) c = 0xFF22305C.toInt()
        else if (o.night && m !in LIT && !(m == "cloud" && y < 14) && !(m == "white" && !o.lamp && y < 18 && x < 20)) {
            var l = .34
            fun add(lx: Int, ly: Int, r: Double, s: Double) { val q = (1.25 - hypot((x - lx).toDouble(), (y - ly) * 1.15) / r).coerceIn(0.0, 1.0); l = max(l, .34 + (s - .34) * (q * 7).roundToInt() / 7) }
            if (o.lamp) add(63, 9, 38.0, 1.0) else add(9, 20, 17.0, .6)
            if (o.work) add(76, 16, 11.0, .95)
            val blue = if (l > .9) 0.0 else .32 * (1 - l) + .06; val k = if (l > .95) 1.0 else l + .1
            c = rgb(c) { v, i -> (v + (intArrayOf(40, 52, 110)[i] - v) * blue) * k }
        }
        val lum = (c shr 16 and 255) * .3 + (c shr 8 and 255) * .59 + (c and 255) * .11
        return rgb(c) { v, _ -> lum + (v - lum) * 1.22 + 4 }
    }
    private fun rgb(c: Int, f: (Double, Int) -> Double): Int = (0..2).fold(0xFF) { a, i -> (a shl 8) or f((c shr (16 - 8 * i) and 255).toDouble(), i).roundToInt().coerceIn(0, 255) }
}
