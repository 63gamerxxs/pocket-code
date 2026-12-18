package com.nexaai.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.TextSelectionColors

private sealed class Blk
private class Code(val lang: String, val code: String) : Blk()
private class Head(val level: Int, val text: String) : Blk()
private class Item(val marker: String, val text: String, val indent: Int) : Blk()
private class Para(val text: String) : Blk()
private class Table(val head: List<String>, val rows: List<List<String>>) : Blk()
private class Quote(val text: String) : Blk()
private object Rule : Blk()

private val headRe = Regex("^(#{1,6})\\s+(.*)$")
private val bulletRe = Regex("^(\\s*)[-*+]\\s+(.*)$")
private val numRe = Regex("^(\\s*)(\\d+)[.)]\\s+(.*)$")
private val ruleRe = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
private val sepRe = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$")
private val inlineRe = Regex("\\*\\*(.+?)\\*\\*|`([^`]+)`|\\[([^\\]]+)\\]\\((https?://[^)\\s]+)\\)|(?<![\\w*])\\*([^*\\n]+?)\\*(?![\\w*])|(?<![\\w(\\]])(https?://[^\\s<>)\\]]*[^\\s<>)\\].,;:!?'\"])")
private val brRe = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)

private fun cells(l: String): List<String> = l.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim().replace(brRe, "\n") }

private fun parse(t: String): List<Blk> {
  val out = ArrayList<Blk>(); val buf = ArrayList<String>()
  fun flush() { if (buf.isNotEmpty()) { out.add(Para(buf.joinToString("\n").replace(brRe, "\n"))); buf.clear() } }
  val lines = t.lines(); var i = 0
  while (i < lines.size) {
    val l = lines[i]
    if (l.trimStart().startsWith("```")) {
      flush(); val lang = l.trim().removePrefix("```").trim(); i++
      val code = StringBuilder()
      while (i < lines.size && !lines[i].trimStart().startsWith("```")) { code.append(lines[i]).append('\n'); i++ }
      i++; out.add(Code(lang, code.toString().trimEnd('\n'))); continue
    }
    if (l.contains('|') && i + 1 < lines.size && sepRe.matches(lines[i + 1]) && lines[i + 1].contains('-')) {
      flush(); val head = cells(l); i += 2
      val rows = ArrayList<List<String>>()
      while (i < lines.size && lines[i].contains('|') && lines[i].isNotBlank()) { rows.add(cells(lines[i])); i++ }
      out.add(Table(head, rows)); continue
    }
    val h = headRe.matchEntire(l); val b = bulletRe.matchEntire(l); val n = numRe.matchEntire(l)
    when {
      ruleRe.matches(l) -> { flush(); out.add(Rule) }
      h != null -> { flush(); out.add(Head(h.groupValues[1].length, h.groupValues[2])) }
      b != null -> { flush(); out.add(Item("•", b.groupValues[2], b.groupValues[1].length / 2)) }
      n != null -> { flush(); out.add(Item(n.groupValues[2] + ".", n.groupValues[3], n.groupValues[1].length / 2)) }
      l.trimStart().startsWith(">") -> { flush(); out.add(Quote(l.trimStart().removePrefix(">").trim())) }
      l.isBlank() -> flush()
      else -> buf.add(l)
    }
    i++
  }
  flush(); return out
}

@OptIn(ExperimentalTextApi::class)
private fun inline(s: String, p: Pal): AnnotatedString = buildAnnotatedString {
  var last = 0
  for (m in inlineRe.findAll(s)) {
    append(s.substring(last, m.range.first))
    when {
      m.groups[1] != null -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) }
      m.groups[2] != null -> { val st = length; withStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp)) { append(m.groupValues[2]) }; addStringAnnotation("code", "1", st, length) }
      m.groups[3] != null -> withLink(LinkAnnotation.Clickable(m.groupValues[4], TextLinkStyles(SpanStyle(color = p.accent, textDecoration = TextDecoration.Underline))) { Holder.s?.askLink(m.groupValues[4]) }) { append(m.groupValues[3]) }
      m.groups[6] != null -> withLink(LinkAnnotation.Clickable(m.groupValues[6], TextLinkStyles(SpanStyle(color = p.accent, textDecoration = TextDecoration.Underline))) { Holder.s?.askLink(m.groupValues[6]) }) { append(m.groupValues[6]) }
      else -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(m.groupValues[5]) }
    }
    last = m.range.last + 1
  }
  append(s.substring(last))
}

/** Text whose inline code spans sit on soft, rounded chips. */
@Composable
fun RichText(text: AnnotatedString, color: Color, fontSize: TextUnit, lineHeight: TextUnit, modifier: Modifier = Modifier, fontWeight: FontWeight? = null) {
  val p = LocalPal.current
  var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
  val chip = p.recess
  val spans = remember(text) { text.getStringAnnotations("code", 0, text.length) }
  Text(text, color = color, fontSize = fontSize, lineHeight = lineHeight, fontWeight = fontWeight, onTextLayout = { layout = it }, modifier = modifier.drawBehind {
    val l = layout ?: return@drawBehind
    val padX = 3.dp.toPx(); val r = 6.dp.toPx(); val ch = fontSize.toPx() * 1.4f
    spans.forEach { a ->
      if (a.end > l.layoutInput.text.length) return@forEach
      val first = l.getLineForOffset(a.start); val lastLine = l.getLineForOffset((a.end - 1).coerceAtLeast(a.start))
      for (line in first..lastLine) {
        val left = if (line == first) l.getHorizontalPosition(a.start, true) else l.getLineLeft(line)
        val lineEnd = l.getLineEnd(line, true)
        val right = if (a.end <= lineEnd) l.getHorizontalPosition(a.end, true) else l.getLineRight(line)
        val top = l.getLineTop(line); val bottom = l.getLineBottom(line)
        val cy = (top + bottom) / 2f
        drawRoundRect(chip, Offset(left - padX, cy - ch / 2f), Size(right - left + padX * 2, ch), CornerRadius(r, r))
      }
    }
  })
}

@Composable
fun MdText(text: String) {
  val p = LocalPal.current
  val sel = TextSelectionColors(handleColor = p.accent, backgroundColor = p.accent.copy(alpha = 0.22f))
  CompositionLocalProvider(LocalTextSelectionColors provides sel) { SelectionContainer {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      remember(text) { parse(text) }.forEach { b ->
        when (b) {
          is Head -> RichText(inline(b.text, p), p.text, when (b.level) { 1 -> 24.sp; 2 -> 20.sp; else -> 17.sp }, 28.sp, fontWeight = FontWeight.Medium)
          is Item -> Row(Modifier.padding(start = (b.indent * 16).dp)) {
            Text(b.marker, color = p.muted, fontSize = 16.sp, modifier = Modifier.width(24.dp))
            RichText(inline(b.text, p), p.text, 16.sp, 25.sp, Modifier.weight(1f))
          }
          is Para -> RichText(inline(b.text, p), p.text, 16.sp, 25.sp)
          is Quote -> Row(Modifier.fillMaxWidth().clip(rs(12)).background(p.surface).border(1.dp, p.line, rs(12)).padding(horizontal = Sp.m, vertical = Sp.s)) { RichText(inline(b.text, p), p.muted, 15.sp, 23.sp) }
          is Rule -> Box(Modifier.fillMaxWidth().padding(vertical = Sp.xs).height(2.dp).clip(rs(2)).background(p.surface).border(1.dp, p.line, rs(2)))
          is Table -> TableBlock(b, p)
          is Code -> if (b.lang.equals("svg", true) && Svg.complete(b.code)) SvgBlock(b.code) else CodeBlock(b.lang, b.code)
        }
      }
    }
  } }
}

@Composable
private fun TableBlock(t: Table, p: Pal) {
  val cols = maxOf(t.head.size, t.rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
  val wide = cols > 2
  val cell = if (wide) Modifier.width(150.dp) else Modifier
  Column(Modifier.fillMaxWidth().clip(rs(14)).background(p.surface).border(1.dp, p.line, rs(14)).then(if (wide) Modifier.horizontalScroll(rememberScrollState()) else Modifier)) {
    (listOf(t.head) + t.rows).forEachIndexed { ri, row ->
      Row(Modifier.then(if (ri % 2 == 1) Modifier.background(p.text.copy(alpha = 0.04f)) else Modifier).padding(vertical = 2.dp)) {
        for (c in 0 until cols) {
          val txt = row.getOrElse(c) { "" }
          RichText(inline(txt, p), if (ri == 0) p.text else p.text, 14.sp, 21.sp, (if (wide) cell else Modifier.weight(1f)).padding(horizontal = Sp.m, vertical = Sp.s), if (ri == 0) FontWeight.Medium else null)
        }
      }
    }
  }
}

@Composable
fun CodeBlock(lang: String, code: String) {
  val p = LocalPal.current
  val open = LocalOpenDoc.current
  val clip = androidx.compose.ui.platform.LocalClipboardManager.current
  val l = lang.lowercase()
  val isHtml = l in setOf("html", "htm", "svg")
  val ext = when (l) { "" -> "txt"; "javascript" -> "js"; "typescript" -> "ts"; "python" -> "py"; "kotlin" -> "kt"; "bash", "shell", "sh" -> "sh"; else -> l }
  val all = code.trimEnd().lines()
  val cut = all.size > 50
  val shown = if (cut) all.take(50).joinToString("\n") else code.trimEnd()
  val tone = p.text
  val maximize = { open(Doc(if (isHtml) "Preview" else "code.$ext", if (isHtml) "html" else "text", code, null, null, ext)) }
  // Code always sits on a recessed dark surface, in light and in dark mode.
  val codeBg = Color(0xFF181818); val codeLine = Color(0xFF313338); val codeText = Color(0xFFE0E0E0); val codeMuted = Color(0xFF8B949E)
  val shapeC = rs(21)
  Column(Modifier.fillMaxWidth().padding(vertical = Sp.xs).clip(shapeC).background(codeBg).border(1.dp, codeLine, shapeC)) {
    Row(Modifier.fillMaxWidth().padding(start = Sp.m, end = Sp.xs, top = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
      Text(lang.ifEmpty { "code" }, color = codeMuted, style = Type.caption, modifier = Modifier.clip(rs(8)).border(1.dp, codeLine, rs(8)).padding(horizontal = Sp.s, vertical = 2.dp))
      Spacer(Modifier.width(Sp.s)); Text(all.size.toString() + (if (all.size == 1) " line" else " lines"), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = codeMuted, style = Type.caption, modifier = Modifier.weight(1f))
      Box(Modifier.size(44.dp).clip(rs(40)).pressable { clip.setText(AnnotatedString(code)); Holder.s?.notice = "Code copied" }, contentAlignment = Alignment.Center) { Lucide("copy", codeMuted, 18.dp) }
      Box(Modifier.size(44.dp).clip(rs(40)).pressable(maximize), contentAlignment = Alignment.Center) { Lucide("maximize", codeMuted, 18.dp) }
    }
    Column(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(start = Sp.m, end = Sp.m, bottom = Sp.m)) {
      Text(highlightCode(shown, l, true), fontSize = 13.sp, lineHeight = 19.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, color = codeText, softWrap = false)
    }
    if (cut) Text("${all.size - 50} more lines. Open to see everything.", color = codeMuted, style = Type.caption, modifier = Modifier.fillMaxWidth().pressable(maximize).padding(start = Sp.m, end = Sp.m, bottom = Sp.m))
  }
}

/** An SVG drawn by the model, shown as a picture in the chat with save, copy and code actions. */
@Composable
fun SvgBlock(code: String) {
  val p = LocalPal.current
  val open = LocalOpenDoc.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val clip = LocalClipboardManager.current
  val bm by produceState<android.graphics.Bitmap?>(null, code) { value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Svg.render(code, 1280, android.graphics.Color.WHITE) } }
  val b = bm
  if (b == null) { CodeBlock("svg", code); return }
  Column(Modifier.fillMaxWidth().padding(vertical = Sp.xs)) {
    androidx.compose.foundation.Image(b.asImageBitmap(), "Drawing", Modifier.fillMaxWidth().clip(rs(18)).aspectRatio(b.width.toFloat() / b.height).pressable { open(Doc("Drawing", "html", code, null, null, "svg")) }, contentScale = androidx.compose.ui.layout.ContentScale.Fit)
    Row(Modifier.padding(top = Sp.xs), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
      Box(Modifier.size(44.dp).clip(rs(40)).pressable { clip.setText(AnnotatedString(code)); Holder.s?.notice = "SVG copied" }, contentAlignment = Alignment.Center) { Lucide("copy", p.text, 21.dp) }
      Box(Modifier.size(44.dp).clip(rs(40)).pressable {
        val st = Holder.s
        if (android.os.Build.VERSION.SDK_INT < 29) st?.notice = "Saving needs Android 10 or newer" else try {
          val v = android.content.ContentValues().apply { put(android.provider.MediaStore.Downloads.DISPLAY_NAME, "nexa-drawing-${System.currentTimeMillis() / 1000}.png"); put(android.provider.MediaStore.Downloads.MIME_TYPE, "image/png"); put(android.provider.MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/Nexa") }
          val u = ctx.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)
          if (u == null) st?.notice = "Couldn't save the image" else { ctx.contentResolver.openOutputStream(u)?.use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 95, it) }; st?.notice = "Saved to Downloads/Nexa" }
        } catch (e: Exception) { st?.notice = "Couldn't save the image" }
      }, contentAlignment = Alignment.Center) { Lucide("download", p.text, 21.dp) }
      Box(Modifier.size(44.dp).clip(rs(40)).pressable { open(Doc("drawing.svg", "text", code, null, null, "svg")) }, contentAlignment = Alignment.Center) { Lucide("file-code", p.text, 21.dp) }
    }
  }
}
