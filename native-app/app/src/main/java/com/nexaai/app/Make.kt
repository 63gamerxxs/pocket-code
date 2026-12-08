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
  fun presentation(out: File, title: String, slides: JSONArray): String {
    val n = slides.length().coerceAtLeast(1)
    val ns = "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\""
    fun run(t: String, sz: Int, bold: Boolean, color: String) = "<a:r><a:rPr lang=\"en-US\" sz=\"$sz\" b=\"${if (bold) 1 else 0}\"><a:solidFill><a:srgbClr val=\"$color\"/></a:solidFill></a:rPr><a:t>${esc(t)}</a:t></a:r>"
    fun box(id: Int, name: String, x: Long, y: Long, w: Long, h: Long, paras: String) =
      "<p:sp><p:nvSpPr><p:cNvPr id=\"$id\" name=\"$name\"/><p:cNvSpPr txBox=\"1\"/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x=\"$x\" y=\"$y\"/><a:ext cx=\"$w\" cy=\"$h\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:noFill/></p:spPr><p:txBody><a:bodyPr wrap=\"square\"><a:normAutofit/></a:bodyPr><a:lstStyle/>$paras</p:txBody></p:sp>"
    fun slideXml(t: String, bullets: List<String>, first: Boolean): String {
      val titleP = "<a:p>${run(t, if (first) 4400 else 3600, true, if (first) "FFFFFF" else "1A1A2E")}</a:p>"
      val body = bullets.joinToString("") { "<a:p><a:pPr marL=\"342900\" indent=\"-342900\"><a:buFont typeface=\"Arial\"/><a:buChar char=\"•\"/></a:pPr>${run(it, 2400, false, "333333")}</a:p>" }
      val bg = if (first) "<p:bg><p:bgPr><a:solidFill><a:srgbClr val=\"1A1A2E\"/></a:solidFill><a:effectLst/></p:bgPr></p:bg>" else ""
      val sp = if (first) box(2, "Title", 685800, 2286000, 7772400, 1500000, titleP) + (if (bullets.isNotEmpty()) box(3, "Subtitle", 685800, 3900000, 7772400, 1200000, bullets.joinToString("") { "<a:p>${run(it, 2400, false, "B9B9D0")}</a:p>" }) else "")
      else box(2, "Title", 457200, 342900, 8229600, 1000000, titleP) + box(3, "Body", 457200, 1500000, 8229600, 4800000, body)
      return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><p:sld $ns><p:cSld>$bg<p:spTree><p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/>$sp</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>"
    }
    val parts = ArrayList<Pair<String, String>>()
    val ct = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/ppt/presentation.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml\"/><Override PartName=\"/ppt/slideMasters/slideMaster1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml\"/><Override PartName=\"/ppt/slideLayouts/slideLayout1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml\"/><Override PartName=\"/ppt/theme/theme1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.theme+xml\"/>")
    for (i in 1..n) ct.append("<Override PartName=\"/ppt/slides/slide$i.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>")
    ct.append("</Types>")
    parts += "[Content_Types].xml" to ct.toString()
    parts += "_rels/.rels" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"ppt/presentation.xml\"/></Relationships>"
    val ids = (1..n).joinToString("") { "<p:sldId id=\"${255 + it}\" r:id=\"rId${it + 2}\"/>" }
    parts += "ppt/presentation.xml" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><p:presentation $ns><p:sldMasterIdLst><p:sldMasterId id=\"2147483648\" r:id=\"rId1\"/></p:sldMasterIdLst><p:sldIdLst>$ids</p:sldIdLst><p:sldSz cx=\"9144000\" cy=\"6858000\" type=\"screen4x3\"/><p:notesSz cx=\"6858000\" cy=\"9144000\"/></p:presentation>"
    val prel = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster\" Target=\"slideMasters/slideMaster1.xml\"/><Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme\" Target=\"theme/theme1.xml\"/>")
    for (i in 1..n) prel.append("<Relationship Id=\"rId${i + 2}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide\" Target=\"slides/slide$i.xml\"/>")
    prel.append("</Relationships>")
    parts += "ppt/_rels/presentation.xml.rels" to prel.toString()
    parts += "ppt/slideMasters/slideMaster1.xml" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><p:sldMaster $ns><p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld><p:clrMap bg1=\"lt1\" tx1=\"dk1\" bg2=\"lt2\" tx2=\"dk2\" accent1=\"accent1\" accent2=\"accent2\" accent3=\"accent3\" accent4=\"accent4\" accent5=\"accent5\" accent6=\"accent6\" hlink=\"hlink\" folHlink=\"folHlink\"/><p:sldLayoutIdLst><p:sldLayoutId id=\"2147483649\" r:id=\"rId1\"/></p:sldLayoutIdLst></p:sldMaster>"
    parts += "ppt/slideMasters/_rels/slideMaster1.xml.rels" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout\" Target=\"../slideLayouts/slideLayout1.xml\"/><Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme\" Target=\"../theme/theme1.xml\"/></Relationships>"
    parts += "ppt/slideLayouts/slideLayout1.xml" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><p:sldLayout $ns type=\"blank\"><p:cSld name=\"Blank\"><p:spTree><p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>"
    parts += "ppt/slideLayouts/_rels/slideLayout1.xml.rels" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster\" Target=\"../slideMasters/slideMaster1.xml\"/></Relationships>"
    val fill = "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>"
    val ln = "<a:ln w=\"9525\"><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill></a:ln>"
    parts += "ppt/theme/theme1.xml" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><a:theme xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" name=\"Nexa\"><a:themeElements><a:clrScheme name=\"Nexa\"><a:dk1><a:srgbClr val=\"000000\"/></a:dk1><a:lt1><a:srgbClr val=\"FFFFFF\"/></a:lt1><a:dk2><a:srgbClr val=\"1A1A2E\"/></a:dk2><a:lt2><a:srgbClr val=\"EEEEEE\"/></a:lt2><a:accent1><a:srgbClr val=\"7C4DFF\"/></a:accent1><a:accent2><a:srgbClr val=\"B388FF\"/></a:accent2><a:accent3><a:srgbClr val=\"3D2A8C\"/></a:accent3><a:accent4><a:srgbClr val=\"5E5CE6\"/></a:accent4><a:accent5><a:srgbClr val=\"30B0C7\"/></a:accent5><a:accent6><a:srgbClr val=\"34C759\"/></a:accent6><a:hlink><a:srgbClr val=\"0563C1\"/></a:hlink><a:folHlink><a:srgbClr val=\"954F72\"/></a:folHlink></a:clrScheme><a:fontScheme name=\"Nexa\"><a:majorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:majorFont><a:minorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:minorFont></a:fontScheme><a:fmtScheme name=\"Nexa\"><a:fillStyleLst>$fill$fill$fill</a:fillStyleLst><a:lnStyleLst>$ln$ln$ln</a:lnStyleLst><a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst><a:bgFillStyleLst>$fill$fill$fill</a:bgFillStyleLst></a:fmtScheme></a:themeElements></a:theme>"
    for (i in 1..n) {
      val o = slides.optJSONObject(i - 1)
      val t = o?.optString("title").orEmpty().ifEmpty { if (i == 1) title else "Slide $i" }
      val bl = o?.optJSONArray("bullets")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
      parts += "ppt/slides/slide$i.xml" to slideXml(t, bl, i == 1)
      parts += "ppt/slides/_rels/slide$i.xml.rels" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout\" Target=\"../slideLayouts/slideLayout1.xml\"/></Relationships>"
    }
    zip(out, parts)
    return "Wrote ${out.name} ($n slides)"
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
