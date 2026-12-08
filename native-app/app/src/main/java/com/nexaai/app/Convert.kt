package com.nexaai.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaMuxer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer

/** File conversions that can really run on the phone. Anything else is refused with a pointer to the GitHub runner. */
object Convert {
  private val text = setOf("txt", "md", "csv", "json", "html", "htm", "log", "xml", "yml", "yaml")
  private val img = setOf("png", "jpg", "jpeg", "webp", "bmp")
  private val av = setOf("mp4", "mov", "mkv", "webm", "3gp", "m4a", "aac")

  fun run(i: File, o: File): String {
    val a = i.extension.lowercase(); val b = o.extension.lowercase()
    return try {
      when {
        a in text && b == "pdf" -> { pdf(plain(i, a), o); "Wrote ${o.name}" }
        a in text && b == "docx" -> Make.document(o, i.nameWithoutExtension, blocks(plain(i, a)))
        a == "docx" && b == "txt" -> { o.writeText(xmlText(i, listOf("word/document.xml"), "w:p", "w:t")); "Wrote ${o.name}" }
        a == "pptx" && b == "txt" -> { o.writeText(xmlText(i, java.util.zip.ZipFile(i).use { z -> z.entries().toList().map { it.name }.filter { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }.sorted() }, "a:p", "a:t")); "Wrote ${o.name}" }
        a in img && b in img -> { bitmap(i, o, b); "Wrote ${o.name}" }
        a in img && b == "pdf" -> { imagePdf(i, o); "Wrote ${o.name}" }
        a in av && b == "m4a" -> audio(i, o)
        a == "zip" -> { val d = if (o.extension.isEmpty()) o else File(o.parentFile, o.nameWithoutExtension); val n = FileOps.unzip(i, d); "Extracted $n files into ${d.name}" }
        b == "mp3" -> "mp3 can't be encoded on the phone. Convert to .m4a here, or use the render tool to run ffmpeg on GitHub."
        else -> "Can't convert .$a to .$b on the phone. Use the render tool to run ffmpeg or LibreOffice on GitHub."
      }
    } catch (e: Exception) { "Conversion failed: ${e.message}" }
  }

  private fun plain(f: File, ext: String): String {
    val t = f.readText()
    return if (ext == "html" || ext == "htm") t.replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ").replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</h[1-6]>|</li>"), "\n").replace(Regex("<[^>]+>"), "").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ") else t
  }

  private fun blocks(t: String): JSONArray {
    val arr = JSONArray()
    t.split(Regex("\n{2,}")).map { it.trim() }.filter { it.isNotEmpty() }.forEach { para ->
      val o = JSONObject()
      when {
        para.startsWith("# ") -> o.put("type", "heading").put("text", para.removePrefix("# "))
        para.startsWith("- ") || para.startsWith("* ") -> o.put("type", "bullet").put("text", para.drop(2))
        else -> o.put("type", "paragraph").put("text", para.replace("\n", " "))
      }
      arr.put(o)
    }
    return arr
  }

  private fun pdf(t: String, out: File) {
    val doc = PdfDocument(); val w = 595; val h = 842; val m = 48
    val paint = Paint().apply { textSize = 11f; isAntiAlias = true; color = android.graphics.Color.BLACK }
    val lines = ArrayList<String>()
    t.replace("\r", "").split("\n").forEach { ln ->
      if (ln.isBlank()) { lines.add(""); return@forEach }
      var cur = ""
      ln.split(" ").forEach { word -> val tryS = if (cur.isEmpty()) word else "$cur $word"; if (paint.measureText(tryS) > w - 2 * m && cur.isNotEmpty()) { lines.add(cur); cur = word } else cur = tryS }
      lines.add(cur)
    }
    val per = (h - 2 * m) / 15
    var n = 1; var idx = 0
    do {
      val page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, n).create())
      var y = m.toFloat() + 11f
      repeat(per) { if (idx < lines.size) { page.canvas.drawText(lines[idx], m.toFloat(), y, paint); y += 15; idx++ } }
      doc.finishPage(page); n++
    } while (idx < lines.size)
    out.outputStream().use { doc.writeTo(it) }; doc.close()
  }

  private fun imagePdf(i: File, out: File) {
    val bm = BitmapFactory.decodeFile(i.path) ?: throw java.io.IOException("Can't read the image")
    val doc = PdfDocument(); val page = doc.startPage(PdfDocument.PageInfo.Builder(bm.width, bm.height, 1).create())
    page.canvas.drawBitmap(bm, 0f, 0f, null); doc.finishPage(page)
    out.outputStream().use { doc.writeTo(it) }; doc.close()
  }

  private fun bitmap(i: File, o: File, ext: String) {
    val bm = BitmapFactory.decodeFile(i.path) ?: throw java.io.IOException("Can't read the image")
    val src = if (ext == "jpg" || ext == "jpeg" || ext == "bmp") Bitmap.createBitmap(bm.width, bm.height, Bitmap.Config.ARGB_8888).also { val c = android.graphics.Canvas(it); c.drawColor(android.graphics.Color.WHITE); c.drawBitmap(bm, 0f, 0f, null) } else bm
    val fmt = when (ext) { "png" -> Bitmap.CompressFormat.PNG; "webp" -> if (android.os.Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP; else -> Bitmap.CompressFormat.JPEG }
    if (ext == "bmp") throw java.io.IOException("bmp output isn't supported; use png, jpg or webp")
    o.outputStream().use { src.compress(fmt, 92, it) }
  }

  private fun xmlText(f: File, parts: List<String>, para: String, run: String): String {
    val sb = StringBuilder()
    java.util.zip.ZipFile(f).use { z ->
      parts.forEach { p ->
        val xml = z.getEntry(p)?.let { z.getInputStream(it).bufferedReader().readText() } ?: return@forEach
        Regex("<$para[ >].*?</$para>", RegexOption.DOT_MATCHES_ALL).findAll(xml).forEach { m ->
          sb.append(Regex("<$run[^>]*>(.*?)</$run>", RegexOption.DOT_MATCHES_ALL).findAll(m.value).joinToString("") { it.groupValues[1] }.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")).append('\n')
        }
        sb.append('\n')
      }
    }
    return sb.toString().trim()
  }

  private fun audio(i: File, o: File): String {
    val ex = MediaExtractor(); ex.setDataSource(i.path)
    var track = -1
    for (k in 0 until ex.trackCount) if (ex.getTrackFormat(k).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { track = k; break }
    if (track < 0) { ex.release(); return "That file has no audio track." }
    ex.selectTrack(track)
    val mux = MediaMuxer(o.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    val t = mux.addTrack(ex.getTrackFormat(track)); mux.start()
    val buf = ByteBuffer.allocate(1 shl 20); val info = MediaCodec.BufferInfo()
    while (true) {
      info.size = ex.readSampleData(buf, 0); if (info.size < 0) break
      info.presentationTimeUs = ex.sampleTime; info.flags = ex.sampleFlags; info.offset = 0
      mux.writeSampleData(t, buf, info); ex.advance()
    }
    mux.stop(); mux.release(); ex.release()
    return "Wrote ${o.name} (audio track, no re-encoding)"
  }
}
