package com.nexaai.app

import android.content.Context
import android.net.Uri
import java.util.zip.ZipInputStream

/** Reads the text out of Office files and archives so they can be previewed without any other app. */
object Office {
  val officeExt = setOf("docx", "xlsx", "pptx", "odt", "ods", "odp")
  val archiveExt = setOf("zip", "jar", "apk", "aar", "epub", "xpi", "mcpack", "mcaddon", "mcworld", "mctemplate", "apks", "aab", "xapk", "3mf", "usdz", "kra", "ora", "npz", "pages", "numbers", "key", "vsdx", "war", "ear", "nupkg", "whl", "vsix", "crx")

  private fun unesc(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
  private fun strip(x: String) = unesc(x.replace(Regex("<[^>]+>"), ""))

  private fun entries(ctx: Context, uri: Uri, want: (String) -> Boolean): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    ctx.contentResolver.openInputStream(uri)?.use { raw ->
      ZipInputStream(raw).use { z ->
        var e = z.nextEntry
        while (e != null) {
          if (!e.isDirectory && want(e.name)) { val b = java.io.ByteArrayOutputStream(); val buf = ByteArray(16384); var t = 0; while (t < 3_000_000) { val n = z.read(buf); if (n < 0) break; b.write(buf, 0, n); t += n }; out[e.name] = b.toString("UTF-8") }
          e = z.nextEntry
        }
      }
    }
    return out
  }

  private fun table(rows: List<List<String>>): String {
    if (rows.isEmpty()) return "(empty sheet)"
    val cols = rows.maxOf { it.size }.coerceIn(1, 20)
    fun line(r: List<String>) = "| " + (0 until cols).joinToString(" | ") { r.getOrElse(it) { "" }.replace("|", "/").replace("\n", " ") } + " |"
    return line(rows[0]) + "\n| " + (0 until cols).joinToString(" | ") { "---" } + " |\n" + rows.drop(1).joinToString("\n") { line(it) }
  }

  fun csv(text: String, sep: Char): String {
    val rows = text.lineSequence().take(300).filter { it.isNotBlank() }.map { l -> l.split(sep).map { it.trim().trim('"') } }.toList()
    return if (rows.isEmpty()) text else table(rows)
  }

  fun summary(ctx: Context, uri: Uri, ext: String, name: String): String? = try {
    when (ext) {
      "docx" -> {
        val x = entries(ctx, uri) { it == "word/document.xml" }["word/document.xml"] ?: return null
        "# $name\n\n" + x.replace(Regex("</w:p>"), "\n\n").replace(Regex("<w:tab/>"), "    ").replace(Regex("<w:br/>"), "\n").let { strip(it) }.replace(Regex("\n{3,}"), "\n\n").trim()
      }
      "odt", "ods", "odp" -> {
        val x = entries(ctx, uri) { it == "content.xml" }["content.xml"] ?: return null
        "# $name\n\n" + x.replace(Regex("</text:p>|</text:h>|</table:table-row>"), "\n\n").let { strip(it) }.replace(Regex("\n{3,}"), "\n\n").trim()
      }
      "pptx" -> {
        val m = entries(ctx, uri) { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }
        val keys = m.keys.sortedBy { Regex("(\\d+)").find(it.substringAfterLast('/'))?.value?.toIntOrNull() ?: 0 }
        "# $name\n\n" + keys.mapIndexed { i, k -> "## Slide ${i + 1}\n\n" + Regex("<a:t>(.*?)</a:t>", RegexOption.DOT_MATCHES_ALL).findAll(m[k]!!).joinToString("\n\n") { unesc(it.groupValues[1]) } }.joinToString("\n\n")
      }
      "xlsx" -> {
        val m = entries(ctx, uri) { it == "xl/sharedStrings.xml" || (it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml")) || it == "xl/workbook.xml" }
        val shared = Regex("<si>(.*?)</si>", RegexOption.DOT_MATCHES_ALL).findAll(m["xl/sharedStrings.xml"] ?: "").map { s -> Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL).findAll(s.groupValues[1]).joinToString("") { unesc(it.groupValues[1]) } }.toList()
        val sheets = m.keys.filter { it.startsWith("xl/worksheets/") }.sortedBy { Regex("(\\d+)").find(it.substringAfterLast('/'))?.value?.toIntOrNull() ?: 0 }.take(3)
        "# $name\n\n" + sheets.mapIndexed { i, k ->
          val rows = Regex("<row[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL).findAll(m[k]!!).take(300).map { r ->
            val cells = ArrayList<String>()
            Regex("<c ([^>]*?)(?:/>|>(.*?)</c>)", RegexOption.DOT_MATCHES_ALL).findAll(r.groupValues[1]).forEach { c ->
              val attrs = c.groupValues[1]; val body = c.groupValues[2]
              val col = Regex("r=\"([A-Z]+)\\d+\"").find(attrs)?.groupValues?.get(1)?.fold(0) { a, ch -> a * 26 + (ch - 'A' + 1) } ?: (cells.size + 1)
              while (cells.size < col - 1) cells.add("")
              val v = Regex("<v>(.*?)</v>", RegexOption.DOT_MATCHES_ALL).find(body)?.groupValues?.get(1) ?: Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL).find(body)?.groupValues?.get(1) ?: ""
              cells.add(if (attrs.contains("t=\"s\"")) shared.getOrElse(v.toIntOrNull() ?: -1) { "" } else unesc(v))
            }
            cells.toList()
          }.toList()
          "## Sheet ${i + 1}\n\n" + table(rows)
        }.joinToString("\n\n")
      }
      in archiveExt -> {
        val sb = StringBuilder("# $name\n\nArchive contents:\n\n")
        var n = 0
        ctx.contentResolver.openInputStream(uri)?.use { raw -> ZipInputStream(raw).use { z -> var e = z.nextEntry; while (e != null && n < 400) { sb.append("- ").append(e.name).append(if (e.size >= 0) "  (" + e.size + " bytes)" else "").append('\n'); n++; e = z.nextEntry } } }
        if (n >= 400) sb.append("\n(first 400 entries shown)")
        sb.toString()
      }
      else -> null
    }
  } catch (e: Exception) { null }

  /** First bytes of an unknown binary file, shown as a hex dump with its size. */
  fun hex(bytes: ByteArray, name: String, total: Int): String {
    val nbt = if (bytes.size.toLong() >= total) Nbt.summary(bytes, name) else null
    val sb = StringBuilder("# $name\n\n" + Sniff.describe(bytes, name, total.toLong()).lines().joinToString("\n\n") + (if (nbt != null) "\n\n" + nbt else "") + (if (name.substringAfterLast('.', "").isNotEmpty()) "\n\n[Look up .${name.substringAfterLast('.')} online](https://fileinfo.com/extension/${name.substringAfterLast('.').lowercase().filter { it.isLetterOrDigit() }})" else "") + "\n\nThe first bytes:\n\n```\n")
    val n = minOf(bytes.size, 384)
    for (o in 0 until n step 16) {
      sb.append("%08x  ".format(o))
      for (i in 0 until 16) sb.append(if (o + i < n) "%02x ".format(bytes[o + i]) else "   ")
      sb.append(" ")
      for (i in 0 until 16) if (o + i < n) { val c = bytes[o + i].toInt().toChar(); sb.append(if (c in ' '..'~') c else '.') }
      sb.append('\n')
    }
    return sb.append("```").toString()
  }
}
