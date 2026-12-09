package com.nexaai.app

import android.graphics.*
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Real file makers that run on the phone: presentations, documents, zips, photo edits and video trims. */
object Make {
  private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

  private fun zip(out: File, parts: List<Pair<String, String>>) {
    out.parentFile?.mkdirs()
    ZipOutputStream(out.outputStream().buffered()).use { z -> parts.forEach { (n, c) -> z.putNextEntry(ZipEntry(n)); z.write(c.toByteArray(Charsets.UTF_8)); z.closeEntry() } }
  }

  // ---------------------------------------------------------------- PowerPoint
  fun presentation(out: File, title: String, slides: JSONArray, ctx: android.content.Context, theme: String = "midnight", resolve: (String) -> File? = { null }): String {
    fun strs(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }
    fun loadImage(ref: String): PptxWriter.Img? {
      if (ref.isBlank()) return null
      return try {
        val bytes: ByteArray = if (ref.startsWith("http://") || ref.startsWith("https://")) {
          if (Safety.privateBlock(ref) != null) return null
          val c = java.net.URL(ref).openConnection() as java.net.HttpURLConnection
          c.connectTimeout = 15000; c.readTimeout = 20000; c.setRequestProperty("User-Agent", "Nexa/1.0")
          c.inputStream.use { it.readBytes().also { b -> if (b.size > 15_000_000) return null } }
        } else (resolve(ref) ?: return null).takeIf { it.isFile }?.readBytes() ?: return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        val mime = o.outMimeType.orEmpty()
        val im = PptxWriter.Img(); im.w = o.outWidth; im.h = o.outHeight
        // PowerPoint is happiest with png/jpeg; re-encode anything else (webp, gif, bmp).
        if (mime == "image/png") { im.data = bytes; im.ext = "png" }
        else if (mime == "image/jpeg") { im.data = bytes; im.ext = "jpg" }
        else { val bm = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null; val bo = java.io.ByteArrayOutputStream(); bm.compress(Bitmap.CompressFormat.PNG, 100, bo); im.data = bo.toByteArray(); im.ext = "png" }
        im
      } catch (e: Exception) { null }
    }
    val list = ArrayList<PptxWriter.Slide>()
    var missing = 0
    for (i in 0 until slides.length().coerceAtLeast(0)) {
      val o = slides.optJSONObject(i) ?: continue
      val s = PptxWriter.Slide()
      s.layout = o.optString("layout").lowercase().takeIf { it in setOf("title", "section", "bullets", "image", "quote", "cards") } ?: ""
      s.title = o.optString("title").ifEmpty { if (list.isEmpty()) title else "" }
      s.subtitle = o.optString("subtitle"); s.body = o.optString("text"); s.quote = o.optString("quote"); s.author = o.optString("author")
      s.bullets.addAll(strs(o.optJSONArray("bullets")))
      o.optJSONArray("cards")?.let { ca -> for (k in 0 until ca.length()) { val c = ca.optJSONObject(k) ?: continue; s.cards.add(arrayOf(c.optString("title"), c.optString("text"))) } }
      val ref = o.optString("image")
      if (ref.isNotBlank()) { s.image = loadImage(ref); if (s.image == null) missing++ }
      if (s.title.isEmpty() && s.quote.isEmpty() && s.bullets.isEmpty() && s.cards.isEmpty() && s.image == null) continue
      list.add(s)
    }
    if (list.isEmpty()) { val s = PptxWriter.Slide(); s.title = title.ifEmpty { "Presentation" }; list.add(s) }
    val tpl = ctx.assets.open("template.pptx").use { it.readBytes() }
    out.parentFile?.mkdirs()
    PptxWriter.write(out, tpl, theme, list)
    return "Wrote ${out.name} (${list.size} slides, theme ${theme.ifEmpty { "midnight" }})" + if (missing > 0) ". $missing image(s) could not be loaded and were skipped; check the path or URL." else ""
  }


  // ---------------------------------------------------------------- Word
  fun document(out: File, title: String, blocks: JSONArray): String {
    fun para(t: String, sz: Int, bold: Boolean, bullet: Boolean) = "<w:p>${if (bullet) "<w:pPr><w:ind w:left=\"540\" w:hanging=\"270\"/></w:pPr>" else ""}<w:r><w:rPr>${if (bold) "<w:b/>" else ""}<w:sz w:val=\"$sz\"/></w:rPr><w:t xml:space=\"preserve\">${esc((if (bullet) "•  " else "") + t)}</w:t></w:r></w:p>"
    val body = StringBuilder(para(title, 48, true, false))
    for (i in 0 until blocks.length()) {
      val b = blocks.optJSONObject(i) ?: continue
      val t = b.optString("text")
      when (b.optString("type")) { "heading" -> body.append(para(t, 34, true, false)); "bullet" -> body.append(para(t, 24, false, true)); else -> body.append(para(t, 24, false, false)) }
    }
    zip(out, listOf(
      "[Content_Types].xml" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>",
      "_rels/.rels" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>",
      "word/document.xml" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>$body<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1440\" w:right=\"1440\" w:bottom=\"1440\" w:left=\"1440\"/></w:sectPr></w:body></w:document>"))
    return "Wrote ${out.name}"
  }

  // ---------------------------------------------------------------- zip of workspace files
  fun zipFiles(out: File, files: List<File>): String {
    out.parentFile?.mkdirs()
    var n = 0
    ZipOutputStream(out.outputStream().buffered()).use { z ->
      files.forEach { f -> val list = if (f.isDirectory) f.walkTopDown().filter { it.isFile }.toList() else listOf(f)
        list.forEach { x -> z.putNextEntry(ZipEntry(x.relativeTo(Work.root).path)); x.inputStream().use { it.copyTo(z) }; z.closeEntry(); n++ } }
    }
    return "Wrote ${out.name} ($n files)"
  }

  // ---------------------------------------------------------------- photos
  fun image(inp: File, out: File, ops: JSONArray): String {
    var bm = BitmapFactory.decodeFile(inp.path) ?: return "Couldn't read ${inp.name} as an image."
    for (i in 0 until ops.length()) {
      val o = ops.optJSONObject(i) ?: continue
      when (o.optString("op")) {
        "resize" -> { val w = o.optInt("width", bm.width); val h = o.optInt("height", if (o.has("width")) (bm.height * w.toFloat() / bm.width).toInt() else bm.height); bm = Bitmap.createScaledBitmap(bm, w.coerceAtLeast(1), h.coerceAtLeast(1), true) }
        "crop" -> { val x = o.optInt("x").coerceIn(0, bm.width - 1); val y = o.optInt("y").coerceIn(0, bm.height - 1); bm = Bitmap.createBitmap(bm, x, y, o.optInt("width", bm.width - x).coerceIn(1, bm.width - x), o.optInt("height", bm.height - y).coerceIn(1, bm.height - y)) }
        "rotate" -> bm = Bitmap.createBitmap(bm, 0, 0, bm.width, bm.height, Matrix().apply { postRotate(o.optDouble("degrees", 90.0).toFloat()) }, true)
        "flip" -> bm = Bitmap.createBitmap(bm, 0, 0, bm.width, bm.height, Matrix().apply { if (o.optString("axis") == "vertical") preScale(1f, -1f) else preScale(-1f, 1f) }, true)
        "grayscale", "brightness", "contrast", "saturation" -> {
          val cm = ColorMatrix()
          when (o.optString("op")) {
            "grayscale" -> cm.setSaturation(0f)
            "saturation" -> cm.setSaturation(o.optDouble("value", 1.0).toFloat())
            "brightness" -> { val b = o.optDouble("value", 0.0).toFloat() * 2.55f; cm.set(floatArrayOf(1f, 0f, 0f, 0f, b, 0f, 1f, 0f, 0f, b, 0f, 0f, 1f, 0f, b, 0f, 0f, 0f, 1f, 0f)) }
            else -> { val c = 1f + o.optDouble("value", 0.0).toFloat() / 100f; val t = (1f - c) * 128f; cm.set(floatArrayOf(c, 0f, 0f, 0f, t, 0f, c, 0f, 0f, t, 0f, 0f, c, 0f, t, 0f, 0f, 0f, 1f, 0f)) }
          }
          val r = Bitmap.createBitmap(bm.width, bm.height, Bitmap.Config.ARGB_8888)
          Canvas(r).drawBitmap(bm, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }); bm = r
        }
        "text" -> {
          val r = bm.copy(Bitmap.Config.ARGB_8888, true)
          val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = o.optDouble("size", bm.width / 12.0).toFloat(); color = try { Color.parseColor(o.optString("color", "#FFFFFF")) } catch (e: Exception) { Color.WHITE }; setShadowLayer(4f, 0f, 2f, Color.BLACK); isFakeBoldText = true }
          Canvas(r).drawText(o.optString("text"), o.optDouble("x", 20.0).toFloat(), o.optDouble("y", bm.height - 30.0).toFloat(), p); bm = r
        }
      }
    }
    out.parentFile?.mkdirs()
    val png = out.extension.equals("png", true)
    out.outputStream().use { bm.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 92, it) }
    return "Wrote ${out.name} (${bm.width}x${bm.height})"
  }

  // ---------------------------------------------------------------- video trim (no re-encode)
  fun trim(inp: File, out: File, startSec: Double, endSec: Double): String {
    val ex = MediaExtractor(); ex.setDataSource(inp.path)
    out.parentFile?.mkdirs()
    val mux = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    val map = HashMap<Int, Int>(); var maxIn = 1 shl 20
    for (i in 0 until ex.trackCount) {
      val f = ex.getTrackFormat(i); val m = f.getString(MediaFormat.KEY_MIME).orEmpty()
      if (m.startsWith("video/") || m.startsWith("audio/")) { ex.selectTrack(i); map[i] = mux.addTrack(f); if (f.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) maxIn = maxOf(maxIn, f.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)) }
    }
    if (map.isEmpty()) { mux.release(); ex.release(); return "No audio or video found in ${inp.name}." }
    mux.start()
    val s = (startSec * 1_000_000).toLong(); val e = if (endSec > 0) (endSec * 1_000_000).toLong() else Long.MAX_VALUE
    ex.seekTo(s, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
    val buf = ByteBuffer.allocate(maxIn); val info = android.media.MediaCodec.BufferInfo()
    while (true) {
      info.size = ex.readSampleData(buf, 0); if (info.size < 0) break
      val t = ex.sampleTime; if (t > e) break
      if (t >= s) { info.presentationTimeUs = t - s; info.flags = ex.sampleFlags; info.offset = 0; mux.writeSampleData(map[ex.sampleTrackIndex] ?: 0, buf, info) }
      ex.advance()
    }
    mux.stop(); mux.release(); ex.release()
    return "Wrote ${out.name}"
  }
}
