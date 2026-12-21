package com.stickerbook.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.stickerbook.app.R
import com.stickerbook.app.notes.Md

val Hand = FontFamily(Font(R.font.caveat_medium, FontWeight.Medium), Font(R.font.caveat_bold, FontWeight.Bold))
val NoteInk = Color(0xFF2B2822)

fun annotated(t: String): AnnotatedString = buildAnnotatedString {
    for (r in Md.inline(t)) withStyle(
        SpanStyle(
            fontWeight = if (r.b) FontWeight.Bold else null,
            fontStyle = if (r.i) FontStyle.Italic else null,
            textDecoration = if (r.s) TextDecoration.LineThrough else null,
            fontFamily = if (r.c) FontFamily.Monospace else null,
            fontSize = if (r.c) 0.74.em else TextUnit.Unspecified,
            background = if (r.c) NoteInk.copy(alpha = 0.08f) else Color.Unspecified,
        )
    ) { append(r.text) }
}

/** A note, rendered: headings, lists, quotes, and to-dos you can tick. */
@Composable
fun MdView(md: String, textSize: TextUnit, onToggle: (Int) -> Unit, modifier: Modifier = Modifier) {
    val base = TextStyle(fontFamily = Hand, fontWeight = FontWeight.Medium, fontSize = textSize, lineHeight = textSize * 1.22f, color = NoteInk)
    Column(modifier) {
        for (b in Md.parse(md)) when (b.kind) {
            Md.Kind.Gap -> Spacer(Modifier.height(10.dp))
            Md.Kind.Rule -> Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                drawLine(NoteInk.copy(alpha = 0.3f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
            }
            Md.Kind.Heading -> Text(
                annotated(b.text),
                style = base.copy(fontWeight = FontWeight.Bold, fontSize = textSize * (if (b.level == 1) 1.32f else 1.16f), lineHeight = textSize * (if (b.level == 1) 1.5f else 1.34f)),
            )
            Md.Kind.Task -> Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .padding(top = 6.dp, end = 8.dp)
                        .size(22.dp)
                        .clickable(role = Role.Checkbox) { onToggle(b.line) }
                        .semantics { contentDescription = (if (b.done) "Done: " else "To do: ") + b.text },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(17.dp)) {
                        val w = 2.4.dp.toPx()
                        drawRoundRect(NoteInk, cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()), style = Stroke(w))
                        if (b.done) {
                            val p = androidx.compose.ui.graphics.Path().apply {
                                moveTo(size.width * 0.18f, size.height * 0.52f); lineTo(size.width * 0.42f, size.height * 0.78f); lineTo(size.width * 0.98f, -size.height * 0.12f)
                            }
                            drawPath(p, NoteInk, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                }
                Text(
                    annotated(b.text),
                    Modifier.alpha(if (b.done) 0.5f else 1f),
                    style = if (b.done) base.copy(textDecoration = TextDecoration.LineThrough) else base,
                )
            }
            Md.Kind.Bullet, Md.Kind.Number -> Row {
                Text(if (b.kind == Md.Kind.Bullet) "•" else b.n + ".", Modifier.widthIn(min = 22.dp).padding(end = 6.dp), style = base.copy(fontWeight = FontWeight.Bold))
                Text(annotated(b.text), style = base)
            }
            Md.Kind.Quote -> Row(Modifier.padding(vertical = 2.dp)) {
                Box(Modifier.width(3.dp).height((textSize.value * 1.3f).dp).background(NoteInk.copy(alpha = 0.28f), RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(10.dp))
                Text(annotated(b.text), Modifier.alpha(0.8f), style = base)
            }
            Md.Kind.Text -> Text(annotated(b.text), style = base)
        }
    }
}

// ---------- editing helpers (raw markdown in a text field) ----------
private val listPrefix = Regex("""^(\s*)([-*+] \[[ xX]] |[-*+] |(\d+)([.)]) |> )""")
private val anyPrefix = Regex("""^(\s*)(#{1,3} |[-*+] \[[ xX]] |[-*+] |\d+[.)] |> )?""")

/** Pressing Enter in a list carries the list on; Enter on an empty item ends it. */
fun continueList(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    val o = old.text; val n = new.text
    val at = old.selection.start
    if (!old.selection.collapsed || n.length != o.length + 1 || at > o.length || n[at] != '\n' || n.substring(0, at) != o.substring(0, at)) return new
    val ls = o.lastIndexOf('\n', at - 1) + 1
    val line = o.substring(ls, at)
    val m = listPrefix.find(line) ?: return new
    if (line.length == m.value.length) { // empty item: remove it instead
        val t = o.substring(0, ls) + o.substring(at)
        return TextFieldValue(t, TextRange(ls))
    }
    var pre = m.groupValues[2].replace(Regex("""\[[xX]]"""), "[ ]")
    if (m.groupValues[3].isNotEmpty()) pre = "${m.groupValues[3].toInt() + 1}${m.groupValues[4]} "
    val ins = "\n" + m.groupValues[1] + pre
    val t = o.substring(0, at) + ins + o.substring(at)
    return TextFieldValue(t, TextRange(at + ins.length))
}

/** Bold, italic, strike: wrap the selection (or unwrap it if already wrapped). */
fun wrap(v: TextFieldValue, mk: String): TextFieldValue {
    val t = v.text; val a = v.selection.min; val b = v.selection.max; val n = mk.length
    if (a >= n && b + n <= t.length && t.substring(a - n, a) == mk && t.substring(b, b + n) == mk &&
        !(mk == "*" && a >= 2 && b + 2 <= t.length && t.substring(a - 2, a) == "**" && t.substring(b, b + 2) == "**")
    ) return TextFieldValue(t.substring(0, a - n) + t.substring(a, b) + t.substring(b + n), TextRange(a - n, b - n))
    return TextFieldValue(t.substring(0, a) + mk + t.substring(a, b) + mk + t.substring(b), TextRange(a + n, b + n))
}

/** Heading, bullets, checklist: set (or clear) the prefix on every selected line. */
fun linePrefix(v: TextFieldValue, kind: String): TextFieldValue {
    val t = v.text; val a = v.selection.min; val b = v.selection.max
    val ls = t.lastIndexOf('\n', a - 1) + 1
    var le = t.indexOf('\n', if (b > a && t.getOrNull(b - 1) == '\n') b - 1 else b); if (le < 0) le = t.length
    val want = when (kind) { "h" -> "# "; "li" -> "- "; else -> "- [ ] " }
    val lines = t.substring(ls, le).split('\n')
    fun has(l: String): Boolean {
        val p = anyPrefix.find(l)?.groupValues?.get(2) ?: ""
        return when (kind) { "task" -> p.contains('['); "h" -> p.startsWith("#"); else -> p == "- " || p == "* " || p == "+ " }
    }
    val all = lines.all { has(it) }
    val out = lines.joinToString("\n") { l ->
        val m = anyPrefix.find(l)!!; val rest = l.substring(m.value.length)
        if (all) m.groupValues[1] + rest else m.groupValues[1] + want + rest
    }
    return TextFieldValue(t.substring(0, ls) + out + t.substring(le), TextRange(ls + out.length))
}
