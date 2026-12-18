package com.nexaai.app

import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Design and data makers: pictures drawn from a layout, charts, spreadsheets, and precise file edits. */
object Studio {
  private fun col(v: Any?, d: Int): Int = try { val s = v?.toString().orEmpty(); if (s.isBlank()) d else Color.parseColor(if (s.startsWith("#")) s else "#$s") } catch (e: Exception) { d }
  private fun face(f: String, bold: Boolean): Typeface = Typeface.create(when (f) { "serif" -> Typeface.SERIF; "mono" -> Typeface.MONOSPACE; else -> Typeface.SANS_SERIF }, if (bold) Typeface.BOLD else Typeface.NORMAL)
  private fun save(bm: Bitmap, out: File): String {
    out.parentFile?.mkdirs()
    val jpg = out.extension.lowercase() in setOf("jpg", "jpeg")
    out.outputStream().use { bm.compress(if (jpg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, 95, it) }
    return "Wrote ${out.name} (${bm.width}x${bm.height})"
  }
  private fun text(cv: Canvas, t: String, x: Float, y: Float, w: Int, size: Float, color: Int, bold: Boolean, font: String, align: String, lineGap: Float = 1.15f): Int {
    val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; textSize = size; typeface = face(font, bold) }
    val al = when (align) { "center" -> Layout.Alignment.ALIGN_CENTER; "right" -> Layout.Alignment.ALIGN_OPPOSITE; else -> Layout.Alignment.ALIGN_NORMAL }
    val sl = StaticLayout.Builder.obtain(t, 0, t.length, tp, w.coerceAtLeast(10)).setAlignment(al).setLineSpacing(0f, lineGap).build()
    cv.save(); cv.translate(x, y); sl.draw(cv); cv.restore()
    return sl.height
  }
  private fun background(cv: Canvas, w: Int, h: Int, bg: Any?, dflt: Int) {
    if (bg is JSONArray && bg.length() >= 2) {
      val p = Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat() * 0.6f, h.toFloat(), col(bg.opt(0), dflt), col(bg.opt(1), dflt), Shader.TileMode.CLAMP) }
      cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    } else cv.drawColor(col(bg, dflt))
  }

  private fun pick(e: JSONObject, vararg keys: String): Any? { for (k in keys) if (e.has(k) && !e.isNull(k)) return e.opt(k); return null }
  private fun kind(e: JSONObject): String = when (e.optString("type").lowercase().replace("-", "_").replace(" ", "_")) {
    "rect", "rectangle", "square", "rounded_rect", "roundrect", "box", "card", "button", "panel" -> "rect"
    "circle", "dot" -> "circle"
    "ellipse", "oval" -> "ellipse"
    "line", "divider" -> "line"
    "text", "label", "heading", "title", "paragraph", "caption", "string" -> "text"
    "image", "photo", "picture", "img" -> "image"
    else -> ""
  }

  /** Draws a picture from a list of elements (rect, circle, ellipse, line, text, image) or from SVG. */
  fun image(out: File, a: JSONObject, resolve: (String) -> File?): String {
    val svg = a.optString("svg")
    if (svg.isNotBlank()) return Svg.toFile(svg, out, a.optInt("width", 1280), true)
    val w = a.optInt("width", 1280).coerceIn(64, 4096); val h = a.optInt("height", 720).coerceIn(64, 4096)
    val els = a.optJSONArray("elements") ?: JSONArray()
    if (els.length() == 0) return "Nothing to draw: elements was empty. Send elements like {\"type\":\"rect\",\"x\":0,\"y\":0,\"w\":300,\"h\":100,\"fill\":\"7C5CFF\",\"radius\":16} and {\"type\":\"text\",\"x\":40,\"y\":40,\"w\":400,\"text\":\"Hello\",\"size\":48,\"color\":\"FFFFFF\"}, or send an svg string instead."
    val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val cv = Canvas(bm)
    background(cv, w, h, a.opt("background"), Color.parseColor("#0F1020"))
    var skipped = 0; var drawn = 0; val unknown = LinkedHashSet<String>()
    for (i in 0 until els.length()) {
      val e = els.optJSONObject(i) ?: continue
      val k = kind(e)
      if (k.isEmpty()) { unknown.add(e.optString("type").ifEmpty { "(no type)" }); continue }
      val x = (pick(e, "x", "left") as? Number)?.toFloat() ?: pick(e, "x", "left")?.toString()?.toFloatOrNull() ?: 0f
      val y = (pick(e, "y", "top") as? Number)?.toFloat() ?: pick(e, "y", "top")?.toString()?.toFloatOrNull() ?: 0f
      val ew = pick(e, "w", "width")?.toString()?.toFloatOrNull() ?: (w - x)
      val eh = pick(e, "h", "height")?.toString()?.toFloatOrNull() ?: 0f
      val opac = (e.optDouble("opacity", 1.0).coerceIn(0.0, 1.0) * 255).toInt()
      val fillV = pick(e, "fill", "fillColor", "background", "bg", "color")
      val strokeV = pick(e, "stroke", "strokeColor", "border", "borderColor")
      val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = col(fillV, Color.TRANSPARENT); this.alpha = (Color.alpha(color) * opac / 255) }
      val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = col(strokeV, Color.TRANSPARENT); strokeWidth = pick(e, "strokeWidth", "borderWidth", "stroke_width")?.toString()?.toFloatOrNull() ?: 2f; this.alpha = (Color.alpha(color) * opac / 255) }
      val r = pick(e, "radius", "rx", "cornerRadius", "corner_radius")?.toString()?.toFloatOrNull() ?: 0f
      when (k) {
        "rect" -> { val rf = RectF(x, y, x + ew, y + eh); if (fillV != null) cv.drawRoundRect(rf, r, r, fill); if (strokeV != null) cv.drawRoundRect(rf, r, r, stroke); drawn++ }
        "circle" -> { val rad = pick(e, "r", "radius")?.toString()?.toFloatOrNull() ?: 50f; if (fillV != null) cv.drawCircle(x, y, rad, fill); if (strokeV != null) cv.drawCircle(x, y, rad, stroke); drawn++ }
        "ellipse" -> { val rf = RectF(x, y, x + ew, y + eh); if (fillV != null) cv.drawOval(rf, fill); if (strokeV != null) cv.drawOval(rf, stroke); drawn++ }
        "line" -> { val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = col(pick(e, "color", "stroke"), Color.WHITE); strokeWidth = pick(e, "width", "strokeWidth")?.toString()?.toFloatOrNull() ?: 3f; strokeCap = Paint.Cap.ROUND }
          cv.drawLine(pick(e, "x1")?.toString()?.toFloatOrNull() ?: x, pick(e, "y1")?.toString()?.toFloatOrNull() ?: y, pick(e, "x2")?.toString()?.toFloatOrNull() ?: (x + ew), pick(e, "y2")?.toString()?.toFloatOrNull() ?: y, p); drawn++ }
        "text" -> {
          val t = (pick(e, "text", "content", "label", "value") ?: "").toString()
          if (t.isNotEmpty()) { text(cv, t, x, y, ew.toInt(), pick(e, "size", "fontSize", "font_size")?.toString()?.toFloatOrNull() ?: 40f, col(pick(e, "color", "fill"), Color.WHITE), e.optBoolean("bold") || e.optString("weight") == "bold", e.optString("font", "sans"), e.optString("align", "left")); drawn++ }
        }
        "image" -> {
          val f = resolve(pick(e, "path", "src", "url")?.toString().orEmpty()); val src = if (f != null && f.isFile) BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 1 }) else null
          if (src == null || eh <= 0f) { skipped++; continue }
          val dst = RectF(x, y, x + ew, y + eh); val ta = ew / eh; val ia = src.width.toFloat() / src.height
          val contain = e.optString("fit") == "contain"
          val sr = if (contain) Rect(0, 0, src.width, src.height) else if (ia > ta) { val nw = (src.height * ta).toInt(); Rect((src.width - nw) / 2, 0, (src.width + nw) / 2, src.height) } else { val nh = (src.width / ta).toInt(); Rect(0, (src.height - nh) / 2, src.width, (src.height + nh) / 2) }
          val d2 = if (contain) { val s = minOf(ew / src.width, eh / src.height); val dw = src.width * s; val dh = src.height * s; RectF(x + (ew - dw) / 2, y + (eh - dh) / 2, x + (ew + dw) / 2, y + (eh + dh) / 2) } else dst
          cv.save(); if (r > 0f) cv.clipPath(Path().apply { addRoundRect(d2, r, r, Path.Direction.CW) })
          cv.drawBitmap(src, sr, d2, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { this.alpha = opac }); cv.restore(); drawn++
        }
      }
    }
    if (drawn == 0) return "Nothing was drawn, so no file was saved. " + (if (unknown.isNotEmpty()) "Unknown element types: ${unknown.joinToString()}. Use rect, circle, ellipse, line, text or image. " else "") + "Each element needs a type plus x, y, and w/h (or text and size). You can also send an svg string."
    return save(bm, out) + ". Drew $drawn element(s)." + (if (skipped > 0) " $skipped image(s) could not be loaded." else "") + (if (unknown.isNotEmpty()) " Ignored unknown types: ${unknown.joinToString()}." else "") + " Use view_image to check it before telling the user it is done."
  }

  private val palette = intArrayOf(0xFF7C5CFF.toInt(), 0xFF22C3E6.toInt(), 0xFFFF7A45.toInt(), 0xFF3DDC84.toInt(), 0xFFFFC53D.toInt(), 0xFFEF5DA8.toInt())

  /** bar, line or pie chart as a picture. */
  fun chart(out: File, a: JSONObject): String {
    val w = 1280; val h = 760
    val dark = a.optString("theme", "dark") != "light"
    val bg = if (dark) Color.parseColor("#0F1020") else Color.WHITE; val fg = if (dark) Color.parseColor("#F5F5FA") else Color.parseColor("#14151F"); val mu = if (dark) Color.parseColor("#A0A3BD") else Color.parseColor("#6B6F85")
    val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val cv = Canvas(bm); cv.drawColor(bg)
    val labels = a.optJSONArray("labels")?.let { l -> (0 until l.length()).map { l.optString(it) } } ?: emptyList()
    val sers = a.optJSONArray("series")?.let { s -> (0 until s.length()).mapNotNull { s.optJSONObject(it) } } ?: emptyList()
    val vals = sers.map { s -> s.optJSONArray("values")?.let { v -> (0 until v.length()).map { v.optDouble(it, 0.0) } } ?: emptyList() }
    if (labels.isEmpty() || vals.isEmpty() || vals.all { it.isEmpty() }) return "Give labels and at least one series with values."
    val title = a.optString("title")
    if (title.isNotEmpty()) text(cv, title, 60f, 36f, w - 120, 44f, fg, true, "sans", "left")
    val type = a.optString("type", "bar")
    val top = if (title.isEmpty()) 50f else 120f
    val legendNames = if (type == "pie") labels else sers.map { it.optString("name") }
    if (type == "pie") {
      val v = vals[0]; val tot = v.sum().takeIf { it > 0 } ?: 1.0
      val rect = RectF(90f, top + 10, 90f + (h - top - 60), h - 50f)
      var start = -90f; val p = Paint(Paint.ANTI_ALIAS_FLAG)
      v.forEachIndexed { i, x -> val sweep = (x / tot * 360).toFloat(); p.color = palette[i % palette.size]; cv.drawArc(rect, start, sweep, true, p); start += sweep }
      p.color = bg; cv.drawCircle(rect.centerX(), rect.centerY(), rect.width() * 0.26f, p)
      var ly = top + 30
      v.forEachIndexed { i, x -> if (i < labels.size) { p.color = palette[i % palette.size]; cv.drawRoundRect(RectF(rect.right + 60, ly, rect.right + 84, ly + 24), 6f, 6f, p); text(cv, "${labels[i]}  ${"%.0f".format(x / tot * 100)}%", rect.right + 100, ly - 4, 520, 28f, fg, false, "sans", "left"); ly += 46 } }
      return save(bm, out)
    }
    val left = 120f; val right = w - 60f; val bottom = h - 90f; val plotTop = top + 30
    val maxV = (vals.flatten().maxOrNull() ?: 1.0).let { if (it <= 0) 1.0 else it }; val minV = minOf(0.0, vals.flatten().minOrNull() ?: 0.0)
    val span = maxV - minV
    val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) Color.parseColor("#2A2C45") else Color.parseColor("#E3E5EE"); strokeWidth = 2f }
    for (g in 0..4) { val yy = bottom - (bottom - plotTop) * g / 4f; cv.drawLine(left, yy, right, yy, grid); val tv = minV + span * g / 4; text(cv, if (Math.abs(tv) >= 100 || tv == Math.floor(tv)) "%.0f".format(tv) else "%.1f".format(tv), 10f, yy - 16, 100, 24f, mu, false, "sans", "right") }
    val n = labels.size; val slot = (right - left) / n
    fun yv(v: Double) = (bottom - (v - minV) / span * (bottom - plotTop)).toFloat()
    labels.forEachIndexed { i, l -> text(cv, l.take(14), left + slot * i, bottom + 14, slot.toInt(), 22f, mu, false, "sans", "center") }
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    if (type == "line") {
      vals.forEachIndexed { si, v -> p.color = palette[si % palette.size]; p.strokeWidth = 6f; p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; val path = Path()
        v.forEachIndexed { i, x -> val px = left + slot * (i + 0.5f); if (i == 0) path.moveTo(px, yv(x)) else path.lineTo(px, yv(x)) }; cv.drawPath(path, p)
        p.style = Paint.Style.FILL; v.forEachIndexed { i, x -> cv.drawCircle(left + slot * (i + 0.5f), yv(x), 9f, p) } }
    } else {
      val m = vals.size; val bw = slot * 0.72f / m
      vals.forEachIndexed { si, v -> p.color = palette[si % palette.size]; v.forEachIndexed { i, x -> val bx = left + slot * i + slot * 0.14f + bw * si; cv.drawRoundRect(RectF(bx, minOf(yv(x), yv(0.0)), bx + bw - 6, maxOf(yv(x), yv(0.0))), 8f, 8f, p) } }
    }
    if (sers.size > 1) { var lx = left; legendNames.forEachIndexed { i, nm -> p.color = palette[i % palette.size]; cv.drawRoundRect(RectF(lx, h - 44f, lx + 22, h - 22f), 6f, 6f, p); text(cv, nm, lx + 32, h - 50f, 300, 26f, fg, false, "sans", "left"); lx += 60 + nm.length * 14 } }
    return save(bm, out)
  }

  fun spreadsheet(out: File, sheets: JSONArray): String {
    val list = ArrayList<XlsxWriter.Sheet>()
    for (i in 0 until sheets.length()) {
      val o = sheets.optJSONObject(i) ?: continue
      val s = XlsxWriter.Sheet(); s.name = o.optString("name", "Sheet${i + 1}")
      val rows = o.optJSONArray("rows") ?: JSONArray()
      for (r in 0 until rows.length()) { val row = rows.optJSONArray(r) ?: continue; s.rows.add((0 until row.length()).map { row.opt(it)?.takeIf { v -> v != JSONObject.NULL }?.toString().orEmpty() }) }
      list.add(s)
    }
    XlsxWriter.write(out, list)
    return "Wrote ${out.name} (${list.size} sheet(s), ${list.sumOf { it.rows.size }} rows). Start a cell with = for a formula."
  }

  /** Exact find and replace inside one file. */
  fun edit(f: File, find: String, replace: String, all: Boolean): String {
    if (!f.isFile) return "No such file."
    if (find.isEmpty()) return "Nothing to find."
    val t = f.readText()
    val count = Regex(Regex.escape(find)).findAll(t).count()
    if (count == 0) {
      val first = find.lines().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
      val at = if (first.isEmpty()) -1 else t.lines().indexOfFirst { it.trim() == first }
      return if (at >= 0) "The text was not found exactly. A line like your first line is at line ${at + 1}: \"" + t.lines()[at].take(160) + "\". Whitespace or the lines after it differ. Read that part with files_read and copy it exactly."
      else "The text to replace was not found anywhere in the file. Read the file again (or use files_search) and copy the text exactly."
    }
    if (count > 1 && !all) return "That text appears $count times. Add more surrounding lines to make it unique, or set all to true."
    f.writeText(if (all) t.replace(find, replace) else t.replaceFirst(find, replace))
    val line = t.substring(0, t.indexOf(find)).count { it == '\n' } + 1
    return "Edited ${f.name}: replaced ${if (all) count else 1} place(s), first at line $line. Check it by running or opening it."
  }

  /** Looks for text in the workspace's text files. */
  fun search(root: File, query: String, rel: (File) -> String): String {
    if (query.isBlank()) return "Give text to search for."
    val rx = try { Regex(query, RegexOption.IGNORE_CASE) } catch (e: Exception) { Regex(Regex.escape(query), RegexOption.IGNORE_CASE) }
    val hits = ArrayList<String>()
    root.walkTopDown().onEnter { !it.name.startsWith(".") && it.name != "node_modules" && it.name != ".git" }.filter { it.isFile && it.length() < 400_000 }.forEach { f ->
      if (hits.size >= 60) return@forEach
      val ext = f.extension.lowercase(); if (ext in setOf("png", "jpg", "jpeg", "gif", "webp", "zip", "pdf", "mp4", "mp3", "apk", "pptx", "docx", "xlsx", "so", "bin")) return@forEach
      try { f.useLines { ls -> ls.forEachIndexed { i, l -> if (hits.size < 60 && rx.containsMatchIn(l)) hits.add("${rel(f)}:${i + 1}: ${l.trim().take(160)}") } } } catch (e: Exception) { }
    }
    return if (hits.isEmpty()) "No matches." else hits.joinToString("\n")
  }
}
