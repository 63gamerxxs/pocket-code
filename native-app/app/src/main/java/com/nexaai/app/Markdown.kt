package com.nexaai.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private sealed class Blk
private class Code(val lang: String, val code: String) : Blk()
private class Head(val level: Int, val text: String) : Blk()
private class Item(val marker: String, val text: String, val indent: Int) : Blk()
private class Para(val text: String) : Blk()

private val headRe = Regex("^(#{1,6})\\s+(.*)$")
private val bulletRe = Regex("^(\\s*)[-*+]\\s+(.*)$")
private val numRe = Regex("^(\\s*)(\\d+)[.)]\\s+(.*)$")
private val inlineRe = Regex("\\*\\*(.+?)\\*\\*|`([^`]+)`|\\[([^\\]]+)\\]\\((https?://[^)\\s]+)\\)|(?<![\\w*])\\*([^*\\n]+?)\\*(?![\\w*])")

private fun parse(t: String): List<Blk> {
  val out = ArrayList<Blk>(); val buf = ArrayList<String>()
  fun flush() { if (buf.isNotEmpty()) { out.add(Para(buf.joinToString("\n"))); buf.clear() } }
  val lines = t.lines(); var i = 0
  while (i < lines.size) {
    val l = lines[i]
    if (l.trimStart().startsWith("```")) {
      flush(); val lang = l.trim().removePrefix("```").trim(); i++
      val code = StringBuilder()
      while (i < lines.size && !lines[i].trimStart().startsWith("```")) { code.append(lines[i]).append('\n'); i++ }
      i++; out.add(Code(lang, code.toString().trimEnd('\n'))); continue
    }
    val h = headRe.matchEntire(l); val b = bulletRe.matchEntire(l); val n = numRe.matchEntire(l)
    when {
      h != null -> { flush(); out.add(Head(h.groupValues[1].length, h.groupValues[2])) }
      b != null -> { flush(); out.add(Item("•", b.groupValues[2], b.groupValues[1].length / 2)) }
      n != null -> { flush(); out.add(Item(n.groupValues[2] + ".", n.groupValues[3], n.groupValues[1].length / 2)) }
      l.isBlank() -> flush()
      else -> buf.add(l)
    }
    i++
  }
  flush(); return out
}

private fun inline(s: String, p: Pal): AnnotatedString = buildAnnotatedString {
  var last = 0
  for (m in inlineRe.findAll(s)) {
    append(s.substring(last, m.range.first))
    when {
      m.groups[1] != null -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) }
      m.groups[2] != null -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = p.surface, fontSize = 14.sp)) { append(m.groupValues[2]) }
      m.groups[3] != null -> withLink(LinkAnnotation.Url(m.groupValues[4], TextLinkStyles(SpanStyle(color = p.accent, textDecoration = TextDecoration.Underline)))) { append(m.groupValues[3]) }
      else -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(m.groupValues[5]) }
    }
    last = m.range.last + 1
  }
  append(s.substring(last))
}

@Composable
fun MdText(text: String) {
  val p = LocalPal.current
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    parse(text).forEach { b ->
      when (b) {
        is Head -> Text(inline(b.text, p), color = p.text, fontSize = when (b.level) { 1 -> 24.sp; 2 -> 20.sp; else -> 17.sp }, fontWeight = FontWeight.Medium, lineHeight = 28.sp)
        is Item -> Row(Modifier.padding(start = (b.indent * 16).dp)) {
          Text(b.marker, color = p.muted, fontSize = 16.sp, modifier = Modifier.width(24.dp))
          Text(inline(b.text, p), color = p.text, fontSize = 16.sp, lineHeight = 25.sp, modifier = Modifier.weight(1f))
        }
        is Para -> Text(inline(b.text, p), color = p.text, fontSize = 16.sp, lineHeight = 25.sp)
        is Code -> CodeBlock(b.lang, b.code)
      }
    }
  }
}

@Composable
fun CodeBlock(lang: String, code: String) {
  val p = LocalPal.current
  val clip = LocalClipboardManager.current
  var copied by remember { mutableStateOf(false) }
  val shape = RoundedCornerShape(12.dp)
  Column(Modifier.fillMaxWidth().clip(shape).background(p.surface).border(1.dp, p.line, shape)) {
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(lang.ifEmpty { "code" }, color = p.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
      TextButton({ clip.setText(AnnotatedString(code)); copied = true }) { Text(if (copied) "Copied" else "Copy", color = p.muted, fontSize = 12.sp) }
    }
    Text(if (lang.lowercase() in ShellLangs) highlightShell(code, p) else AnnotatedString(code), color = p.text, fontSize = 13.sp, lineHeight = 19.sp, fontFamily = FontFamily.Monospace, softWrap = false,
      modifier = Modifier.horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 14.dp))
  }
}
