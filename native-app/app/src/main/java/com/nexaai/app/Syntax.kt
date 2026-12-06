package com.nexaai.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle

/** Colours for code. Soft tones that read well on both light and dark backgrounds. */
private class Hue(dark: Boolean) {
  val comment = if (dark) Color(0xFF7D8590) else Color(0xFF8A8F98)
  val string = if (dark) Color(0xFF9ECE6A) else Color(0xFF3C8A3E)
  val number = if (dark) Color(0xFFFF9E64) else Color(0xFFC2570C)
  val keyword = if (dark) Color(0xFFBB9AF7) else Color(0xFF7C3AED)
  val type = if (dark) Color(0xFF7DCFFF) else Color(0xFF0B7FAB)
  val tag = if (dark) Color(0xFFF7768E) else Color(0xFFD1344F)
  val attr = if (dark) Color(0xFFE0AF68) else Color(0xFF9A6700)
  val fn = if (dark) Color(0xFF7AA2F7) else Color(0xFF2563EB)
  val punct = if (dark) Color(0xFF9AA5B1) else Color(0xFF6B7280)
}

private val KEYWORDS = (
  "abstract as async await break case catch class const continue data def default defer del delete do elif else enum except export extends " +
  "false final finally fn for from fun func function go if implements import in interface is lambda let match module mut namespace new nil none " +
  "null object of open override package private protected pub public raise return sealed self static struct super switch this throw true try " +
  "type typeof use val var void when where while with yield select insert update from where join group order by create table alter drop " +
  "int float double bool boolean string char long short byte echo then fi done esac"
).split(" ").toHashSet()

private val HASH_COMMENT = setOf("py", "python", "sh", "bash", "zsh", "shell", "yaml", "yml", "toml", "rb", "ruby", "r", "ini", "conf", "dockerfile", "makefile", "properties", "pl", "perl", "")
private val MARKUP = setOf("html", "htm", "xml", "svg", "vue", "xhtml", "plist")

fun highlightCode(code: String, lang: String, dark: Boolean): AnnotatedString {
  val l = lang.lowercase().trim()
  val h = Hue(dark)
  if (l in MARKUP) return markup(code, h)
  val hash = l in HASH_COMMENT
  val slash = !hash || l in setOf("")
  return buildAnnotatedString {
    var i = 0; val n = code.length
    fun put(s: String, c: Color, italic: Boolean = false) = withStyle(SpanStyle(color = c, fontStyle = if (italic) FontStyle.Italic else null)) { append(s) }
    while (i < n) {
      val ch = code[i]
      when {
        (hash && ch == '#') || (!hash && code.startsWith("//", i)) || (l == "sql" && code.startsWith("--", i)) -> { val e = code.indexOf('\n', i).let { if (it < 0) n else it }; put(code.substring(i, e), h.comment, true); i = e }
        !hash && code.startsWith("/*", i) -> { val e = code.indexOf("*/", i + 2).let { if (it < 0) n else it + 2 }; put(code.substring(i, e), h.comment, true); i = e }
        ch == '"' || ch == '\'' || ch == '`' -> {
          var j = i + 1
          while (j < n && code[j] != ch) { if (code[j] == '\\') j++; if (j < n && code[j] == '\n' && ch != '`') break; j++ }
          val e = (j + 1).coerceAtMost(n); put(code.substring(i, e), h.string); i = e
        }
        ch.isDigit() -> { var j = i; while (j < n && (code[j].isLetterOrDigit() || code[j] == '.' || code[j] == '_')) j++; put(code.substring(i, j), h.number); i = j }
        ch.isLetter() || ch == '_' || ch == '$' || ch == '@' -> {
          var j = i + 1; while (j < n && (code[j].isLetterOrDigit() || code[j] == '_' || code[j] == '-' && l in setOf("css", "scss") )) j++
          val w = code.substring(i, j)
          var k = j; while (k < n && code[k] == ' ') k++
          val key = k < n && code[k] == ':' && l in setOf("json", "yaml", "yml", "toml", "css", "scss", "")
          when {
            key && l in setOf("json", "css", "scss") -> put(w, h.tag)
            key -> put(w, h.attr)
            w.lowercase() in KEYWORDS && w.firstOrNull()?.isLetter() == true -> put(w, h.keyword)
            w[0].isUpperCase() -> put(w, h.type)
            k < n && code[k] == '(' -> put(w, h.fn)
            else -> append(w)
          }
          i = j
        }
        ch in "{}()[];,.:=<>+-*/%&|!?^~" -> { put(ch.toString(), h.punct); i++ }
        else -> { append(ch); i++ }
      }
    }
  }
}

private fun markup(code: String, h: Hue): AnnotatedString = buildAnnotatedString {
  var i = 0; val n = code.length
  fun put(s: String, c: Color, italic: Boolean = false) = withStyle(SpanStyle(color = c, fontStyle = if (italic) FontStyle.Italic else null)) { append(s) }
  while (i < n) {
    if (code.startsWith("<!--", i)) { val e = code.indexOf("-->", i).let { if (it < 0) n else it + 3 }; put(code.substring(i, e), h.comment, true); i = e; continue }
    if (code[i] == '<') {
      val e = code.indexOf('>', i).let { if (it < 0) n else it + 1 }
      val t = code.substring(i, e)
      var j = 0
      put("<", h.punct); j = 1
      if (j < t.length && (t[j] == '/' || t[j] == '!' || t[j] == '?')) { put(t[j].toString(), h.punct); j++ }
      val ns = j; while (j < t.length && (t[j].isLetterOrDigit() || t[j] == '-' || t[j] == ':')) j++
      put(t.substring(ns, j), h.tag)
      while (j < t.length) {
        val c = t[j]
        when {
          c == '"' || c == '\'' -> { val q = t.indexOf(c, j + 1).let { if (it < 0) t.length - 1 else it }; put(t.substring(j, q + 1), h.string); j = q + 1 }
          c.isLetter() -> { val s = j; while (j < t.length && (t[j].isLetterOrDigit() || t[j] == '-' || t[j] == ':' || t[j] == '_')) j++; put(t.substring(s, j), h.attr) }
          else -> { put(c.toString(), h.punct); j++ }
        }
      }
      i = e
    } else { val e = code.indexOf('<', i).let { if (it < 0) n else it }; append(code.substring(i, e)); i = e }
  }
}
