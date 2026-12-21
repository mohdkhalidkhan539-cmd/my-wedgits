package com.stickerbook.app.notes

/**
 * A small markdown reader for notes: one block per line.
 * # heading, - bullet, - [ ] to-do, 1. numbered, > quote, --- rule,
 * and inside a line **bold**, *italic*, ~~strike~~, `code`.
 */
object Md {
    enum class Kind { Gap, Heading, Task, Bullet, Number, Quote, Rule, Text }

    data class Block(val kind: Kind, val text: String = "", val line: Int, val level: Int = 0, val done: Boolean = false, val n: String = "")
    data class Run(val text: String, val b: Boolean, val i: Boolean, val s: Boolean, val c: Boolean)

    private val task = Regex("""^\s*[-*+]\s+\[([ xX])]\s?(.*)$""")
    private val head = Regex("""^(#{1,3})\s+(.*)$""")
    private val rule = Regex("""^\s*(-{3,}|\*{3,}|_{3,})$""")
    private val bullet = Regex("""^\s*[-*+]\s+(.*)$""")
    private val number = Regex("""^\s*(\d+)[.)]\s+(.*)$""")
    private val quote = Regex("""^>\s?(.*)$""")

    fun parse(md: String): List<Block> {
        val out = ArrayList<Block>()
        md.split('\n').forEachIndexed { i, raw ->
            val line = raw.trimEnd()
            var m: MatchResult? = null
            out += when {
                line.isBlank() -> Block(Kind.Gap, line = i)
                task.find(line).also { m = it } != null -> Block(Kind.Task, m!!.groupValues[2], i, done = m!!.groupValues[1] != " ")
                head.find(line).also { m = it } != null -> Block(Kind.Heading, m!!.groupValues[2], i, level = m!!.groupValues[1].length)
                rule.matches(line) -> Block(Kind.Rule, line = i)
                bullet.find(line).also { m = it } != null -> Block(Kind.Bullet, m!!.groupValues[1], i)
                number.find(line).also { m = it } != null -> Block(Kind.Number, m!!.groupValues[2], i, n = m!!.groupValues[1])
                quote.find(line).also { m = it } != null -> Block(Kind.Quote, m!!.groupValues[1], i)
                else -> Block(Kind.Text, line, i)
            }
        }
        while (out.isNotEmpty() && out.last().kind == Kind.Gap) out.removeAt(out.size - 1)
        return out
    }

    private val marks = Regex("""(\*\*|__|~~|`|\*|_)""")

    fun inline(t: String): List<Run> {
        // split into text and marker pieces
        val parts = ArrayList<String>()
        var last = 0
        for (m in marks.findAll(t)) { parts += t.substring(last, m.range.first); parts += m.value; last = m.range.last + 1 }
        parts += t.substring(last)
        var b = false; var ital = false; var s = false; var c = false
        val runs = ArrayList<Run>()
        fun push(x: String) {
            if (x.isEmpty()) return
            val l = runs.lastOrNull()
            if (l != null && l.b == b && l.i == ital && l.s == s && l.c == c) runs[runs.size - 1] = l.copy(text = l.text + x)
            else runs += Run(x, b, ital, s, c)
        }
        for (j in parts.indices) {
            val p = parts[j]
            if (p.isEmpty()) continue
            if (j % 2 == 1 && (!c || p == "`")) {
                val key = when (p) { "**", "__" -> 'b'; "~~" -> 's'; "`" -> 'c'; else -> 'i' }
                val open = when (key) { 'b' -> b; 's' -> s; 'c' -> c; else -> ital }
                if (open) { when (key) { 'b' -> b = false; 's' -> s = false; 'c' -> c = false; else -> ital = false }; continue }
                val prev = parts.getOrElse(j - 1) { "" }; val next = parts.getOrElse(j + 1) { "" }
                val wordy = p == "_" && prev.isNotEmpty() && prev.last().isLetterOrDigit()
                val loose = next.isEmpty() || next.first().isWhitespace()
                val closes = (j + 2 until parts.size step 2).any { k -> parts[k] == p }
                if (!wordy && !loose && closes) { when (key) { 'b' -> b = true; 's' -> s = true; 'c' -> c = true; else -> ital = true }; continue }
            }
            push(p)
        }
        return runs
    }

    /** Text for searching: markdown symbols removed, lower case. */
    fun plain(t: String): String = t.lowercase().replace(Regex("""\[[ xX]]|[*_~`#>]"""), " ")

    /** Ticks or unticks the to-do on a given line. */
    fun toggle(md: String, line: Int): String {
        val l = md.split('\n').toMutableList()
        if (line !in l.indices) return md
        val m = Regex("""\[([ xX])]""").find(l[line]) ?: return md
        l[line] = l[line].replaceRange(m.range, if (m.groupValues[1] == " ") "[x]" else "[ ]")
        return l.joinToString("\n")
    }
}
