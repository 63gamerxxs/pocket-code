package com.nexaai.app

import android.graphics.*
import android.util.Xml
import androidx.core.graphics.PathParser
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.StringReader
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A small offline SVG renderer. It draws shapes, paths, text, gradients and transforms to a Bitmap.
 * It never runs scripts and never loads files or network resources, so untrusted SVG from a model is safe to draw.
 */
object Svg {
  private class Node(val tag: String, val a: Map<String, String>, val kids: ArrayList<Node> = ArrayList(), val text: StringBuilder = StringBuilder())
  private class Ctx(val w: Float, val h: Float, val ids: Map<String, Node>, val cv: Canvas, var count: Int = 0)

  private class St(
    var fill: String = "black", var stroke: String = "none", var sw: Float = 1f, var op: Float = 1f, var fop: Float = 1f, var sop: Float = 1f,
    var fs: Float = 16f, var fw: String = "normal", var anchor: String = "start", var family: String = "sans", var cap: String = "butt",
    var join: String = "miter", var dash: String = "", var color: String = "black", var italic: Boolean = false, var evenOdd: Boolean = false
  ) { fun copy() = St(fill, stroke, sw, op, fop, sop, fs, fw, anchor, family, cap, join, dash, color, italic, evenOdd) }

  private val named = mapOf(
    "orange" to 0xFFFFA500, "pink" to 0xFFFFC0CB, "violet" to 0xFFEE82EE, "indigo" to 0xFF4B0082, "gold" to 0xFFFFD700, "brown" to 0xFFA52A2A,
    "coral" to 0xFFFF7F50, "crimson" to 0xFFDC143C, "slategray" to 0xFF708090, "slategrey" to 0xFF708090, "lightblue" to 0xFFADD8E6,
    "lightgreen" to 0xFF90EE90, "darkblue" to 0xFF00008B, "darkgreen" to 0xFF006400, "skyblue" to 0xFF87CEEB, "salmon" to 0xFFFA8072,
    "tomato" to 0xFFFF6347, "turquoise" to 0xFF40E0D0, "whitesmoke" to 0xFFF5F5F5, "lightgray" to 0xFFD3D3D3, "lightgrey" to 0xFFD3D3D3,
    "dimgray" to 0xFF696969, "dimgrey" to 0xFF696969, "steelblue" to 0xFF4682B4, "royalblue" to 0xFF4169E1, "orchid" to 0xFFDA70D6,
    "plum" to 0xFFDDA0DD, "khaki" to 0xFFF0E68C, "beige" to 0xFFF5F5DC, "ivory" to 0xFFFFFFF0, "darkgray" to 0xFFA9A9A9, "darkgrey" to 0xFFA9A9A9,
    "darkred" to 0xFF8B0000, "darkorange" to 0xFFFF8C00, "limegreen" to 0xFF32CD32, "forestgreen" to 0xFF228B22, "navy" to 0xFF000080,
    "teal" to 0xFF008080, "purple" to 0xFF800080, "maroon" to 0xFF800000, "olive" to 0xFF808000, "silver" to 0xFFC0C0C0, "lime" to 0xFF00FF00,
    "aqua" to 0xFF00FFFF, "cyan" to 0xFF00FFFF, "magenta" to 0xFFFF00FF, "fuchsia" to 0xFFFF00FF, "yellow" to 0xFFFFFF00, "red" to 0xFFFF0000,
    "green" to 0xFF008000, "blue" to 0xFF0000FF, "black" to 0xFF000000, "white" to 0xFFFFFFFF, "gray" to 0xFF808080, "grey" to 0xFF808080,
    "transparent" to 0x00000000
  ).mapValues { it.value.toInt() }

  private fun color(s: String, cur: Int): Int? {
    val t = s.trim().lowercase()
    if (t.isEmpty() || t == "none") return null
    if (t == "currentcolor") return cur
    if (t.startsWith("#")) {
      val h = t.drop(1)
      return try {
        when (h.length) {
          3 -> Color.rgb(h[0].digitToInt(16) * 17, h[1].digitToInt(16) * 17, h[2].digitToInt(16) * 17)
          4 -> Color.argb(h[3].digitToInt(16) * 17, h[0].digitToInt(16) * 17, h[1].digitToInt(16) * 17, h[2].digitToInt(16) * 17)
          6 -> Color.rgb(h.substring(0, 2).toInt(16), h.substring(2, 4).toInt(16), h.substring(4, 6).toInt(16))
          8 -> Color.argb(h.substring(6, 8).toInt(16), h.substring(0, 2).toInt(16), h.substring(2, 4).toInt(16), h.substring(4, 6).toInt(16))
          else -> Color.BLACK
        }
      } catch (e: Exception) { Color.BLACK }
    }
    if (t.startsWith("rgb")) {
      val n = nums(t)
      if (n.size >= 3) {
        fun ch(v: Float, i: Int) = (if (t.substringAfter('(').split(",", " ").filter { it.isNotBlank() }.getOrNull(i)?.contains("%") == true) v * 2.55f else v).roundToInt().coerceIn(0, 255)
        val a = if (n.size >= 4) (n[3] * 255).roundToInt().coerceIn(0, 255) else 255
        return Color.argb(a, ch(n[0], 0), ch(n[1], 1), ch(n[2], 2))
      }
    }
    return named[t] ?: Color.BLACK
  }

  private val numRe = Regex("[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?")
  private fun nums(s: String): List<Float> = numRe.findAll(s).mapNotNull { it.value.toFloatOrNull() }.toList()
  private fun num(s: String?, d: Float = 0f, ref: Float = 0f): Float {
    if (s.isNullOrBlank()) return d
    val t = s.trim()
    return try { if (t.endsWith("%")) t.dropLast(1).toFloat() / 100f * ref else numRe.find(t)?.value?.toFloat() ?: d } catch (e: Exception) { d }
  }

  private fun parse(src: String): Node? {
    val clean = src.replace(Regex("<!DOCTYPE[^>]*>|<\\?xml[^>]*\\?>", RegexOption.IGNORE_CASE), "")
      .replace(Regex("&(?!(amp|lt|gt|quot|apos|#\\d+|#x[0-9a-fA-F]+);)"), "&amp;")
    val p = Xml.newPullParser()
    p.setInput(StringReader(clean))
    var root: Node? = null
    val stack = ArrayList<Node>()
    var total = 0
    var ev = p.eventType
    while (ev != XmlPullParser.END_DOCUMENT) {
      when (ev) {
        XmlPullParser.START_TAG -> {
          if (++total > 6000) return null
          val m = HashMap<String, String>()
          for (i in 0 until p.attributeCount) m[p.getAttributeName(i).substringAfter(':')] = p.getAttributeValue(i)
          m["style"]?.split(";")?.forEach { d -> val k = d.substringBefore(":").trim(); val v = d.substringAfter(":", "").trim(); if (k.isNotEmpty() && v.isNotEmpty()) m[k] = v }
          val n = Node(p.name.substringAfter(':').lowercase(), m)
          if (stack.isEmpty()) root = n else stack.last().kids.add(n)
          stack.add(n)
        }
        XmlPullParser.END_TAG -> if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
        XmlPullParser.TEXT, XmlPullParser.CDSECT -> if (stack.isNotEmpty()) stack.last().text.append(p.text)
      }
      ev = p.next()
    }
    return root
  }

  private fun index(n: Node, out: HashMap<String, Node>) { n.a["id"]?.let { out[it] = n }; n.kids.forEach { index(it, out) } }

  private fun matrix(t: String): Matrix {
    val m = Matrix()
    Regex("(\\w+)\\s*\\(([^)]*)\\)").findAll(t).forEach { r ->
      val v = nums(r.groupValues[2])
      when (r.groupValues[1]) {
        "translate" -> m.preTranslate(v.getOrElse(0) { 0f }, v.getOrElse(1) { 0f })
        "scale" -> m.preScale(v.getOrElse(0) { 1f }, v.getOrElse(1) { v.getOrElse(0) { 1f } })
        "rotate" -> if (v.size >= 3) m.preRotate(v[0], v[1], v[2]) else m.preRotate(v.getOrElse(0) { 0f })
        "skewX" -> m.preSkew(Math.tan(Math.toRadians(v.getOrElse(0) { 0f }.toDouble())).toFloat(), 0f)
        "skewY" -> m.preSkew(0f, Math.tan(Math.toRadians(v.getOrElse(0) { 0f }.toDouble())).toFloat())
        "matrix" -> if (v.size >= 6) m.preConcat(Matrix().apply { setValues(floatArrayOf(v[0], v[2], v[4], v[1], v[3], v[5], 0f, 0f, 1f)) })
      }
    }
    return m
  }

  private fun style(n: Node, par: St): St {
    val s = par.copy()
    val a = n.a
    a["fill"]?.let { s.fill = it }; a["stroke"]?.let { s.stroke = it }; a["color"]?.let { s.color = it }
    a["stroke-width"]?.let { s.sw = num(it, s.sw) }
    a["opacity"]?.toFloatOrNull()?.let { s.op *= it.coerceIn(0f, 1f) }
    a["fill-opacity"]?.toFloatOrNull()?.let { s.fop = it.coerceIn(0f, 1f) }
    a["stroke-opacity"]?.toFloatOrNull()?.let { s.sop = it.coerceIn(0f, 1f) }
    a["font-size"]?.let { s.fs = num(it, s.fs) }
    a["font-weight"]?.let { s.fw = it }
    a["font-style"]?.let { s.italic = it.contains("italic") || it.contains("oblique") }
    a["text-anchor"]?.let { s.anchor = it }
    a["font-family"]?.let { s.family = it.lowercase() }
    a["stroke-linecap"]?.let { s.cap = it }; a["stroke-linejoin"]?.let { s.join = it }
    a["stroke-dasharray"]?.let { s.dash = it }
    a["fill-rule"]?.let { s.evenOdd = it == "evenodd" }
    return s
  }

  private fun shader(g: Node, b: RectF, ctx: Ctx): Shader? {
    val base = g.a["href"]?.removePrefix("#")?.let { ctx.ids[it] }
    val stops = (if (g.kids.any { it.tag == "stop" }) g else base ?: g).kids.filter { it.tag == "stop" }
    if (stops.isEmpty()) return null
    val cols = IntArray(stops.size); val pos = FloatArray(stops.size)
    stops.forEachIndexed { i, s ->
      val c = color(s.a["stop-color"] ?: "black", Color.BLACK) ?: Color.BLACK
      val o = s.a["stop-opacity"]?.toFloatOrNull() ?: 1f
      cols[i] = Color.argb((Color.alpha(c) * o).roundToInt().coerceIn(0, 255), Color.red(c), Color.green(c), Color.blue(c))
      val off = s.a["offset"]?.trim() ?: "0"
      val f = (if (off.endsWith("%")) off.dropLast(1).toFloatOrNull()?.div(100f) else off.toFloatOrNull()) ?: 0f
      pos[i] = max(f.coerceIn(0f, 1f), if (i > 0) pos[i - 1] else 0f)
    }
    val user = (g.a["gradientUnits"] ?: base?.a?.get("gradientUnits")) == "userSpaceOnUse"
    fun c(k: String, d: Float, size: Float, origin: Float): Float {
      val raw = (g.a[k] ?: base?.a?.get(k))?.trim()
      val pct = raw?.endsWith("%") == true
      val f = raw?.removeSuffix("%")?.toFloatOrNull()?.let { if (pct) it / 100f else it } ?: d
      return if (user && !pct && raw != null) f else origin + f * size
    }
    val w = b.width().coerceAtLeast(0.001f); val h = b.height().coerceAtLeast(0.001f)
    return if (g.tag == "radialgradient") {
      val r = c("r", 0.5f, min(w, h), 0f).coerceAtLeast(0.001f)
      RadialGradient(c("cx", 0.5f, w, b.left), c("cy", 0.5f, h, b.top), r, cols, pos, Shader.TileMode.CLAMP)
    } else LinearGradient(c("x1", 0f, w, b.left), c("y1", 0f, h, b.top), c("x2", 1f, w, b.left), c("y2", 0f, h, b.top), cols, pos, Shader.TileMode.CLAMP)
  }

  private fun fillPaint(v: String, b: RectF, st: St, ctx: Ctx): Paint? {
    val cur = color(st.color, Color.BLACK) ?: Color.BLACK
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val alpha = st.op * st.fop
    if (v.trim().startsWith("url(")) {
      val id = v.substringAfter("#").substringBefore(")").trim().trim('\'', '"')
      val g = ctx.ids[id] ?: return null
      p.shader = shader(g, b, ctx) ?: return null
      p.alpha = (255 * alpha).roundToInt().coerceIn(0, 255)
      return p
    }
    val c = color(v, cur) ?: return null
    p.color = c; p.alpha = (Color.alpha(c) * alpha).roundToInt().coerceIn(0, 255)
    return p
  }

  private fun strokePaint(st: St, b: RectF, ctx: Ctx): Paint? {
    if (st.stroke == "none" || st.sw <= 0f) return null
    val p = fillPaint(st.stroke, b, st, ctx) ?: return null
    p.style = Paint.Style.STROKE; p.strokeWidth = st.sw
    p.alpha = (p.alpha * st.sop / max(st.fop, 0.0001f)).roundToInt().coerceIn(0, 255)
    p.strokeCap = when (st.cap) { "round" -> Paint.Cap.ROUND; "square" -> Paint.Cap.SQUARE; else -> Paint.Cap.BUTT }
    p.strokeJoin = when (st.join) { "round" -> Paint.Join.ROUND; "bevel" -> Paint.Join.BEVEL; else -> Paint.Join.MITER }
    if (st.dash.isNotBlank() && st.dash != "none") { var d = nums(st.dash); if (d.size % 2 == 1) d = d + d; if (d.size >= 2 && d.sum() > 0f) p.pathEffect = DashPathEffect(d.toFloatArray(), 0f) }
    return p
  }

  private fun shape(n: Node, ctx: Ctx): Path? = when (n.tag) {
    "rect" -> {
      val x = num(n.a["x"], 0f, ctx.w); val y = num(n.a["y"], 0f, ctx.h); val w = num(n.a["width"], 0f, ctx.w); val h = num(n.a["height"], 0f, ctx.h)
      if (w <= 0f || h <= 0f) null else {
        var rx = num(n.a["rx"], -1f, ctx.w); var ry = num(n.a["ry"], -1f, ctx.h)
        if (rx < 0f && ry < 0f) { rx = 0f; ry = 0f } else if (rx < 0f) rx = ry else if (ry < 0f) ry = rx
        Path().apply { addRoundRect(RectF(x, y, x + w, y + h), min(rx, w / 2), min(ry, h / 2), Path.Direction.CW) }
      }
    }
    "circle" -> { val r = num(n.a["r"], 0f, min(ctx.w, ctx.h)); if (r <= 0f) null else Path().apply { addCircle(num(n.a["cx"], 0f, ctx.w), num(n.a["cy"], 0f, ctx.h), r, Path.Direction.CW) } }
    "ellipse" -> { val rx = num(n.a["rx"], 0f, ctx.w); val ry = num(n.a["ry"], 0f, ctx.h); val cx = num(n.a["cx"], 0f, ctx.w); val cy = num(n.a["cy"], 0f, ctx.h); if (rx <= 0f || ry <= 0f) null else Path().apply { addOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), Path.Direction.CW) } }
    "line" -> Path().apply { moveTo(num(n.a["x1"], 0f, ctx.w), num(n.a["y1"], 0f, ctx.h)); lineTo(num(n.a["x2"], 0f, ctx.w), num(n.a["y2"], 0f, ctx.h)) }
    "polyline", "polygon" -> {
      val v = nums(n.a["points"] ?: "")
      if (v.size < 4) null else Path().apply { moveTo(v[0], v[1]); var i = 2; while (i + 1 < v.size) { lineTo(v[i], v[i + 1]); i += 2 }; if (n.tag == "polygon") close() }
    }
    "path" -> try { PathParser.createPathFromPathData(n.a["d"] ?: "") } catch (e: Throwable) { null }
    else -> null
  }

  private fun typeface(st: St): Typeface {
    val f = st.family
    val base = if (f.contains("mono") || f.contains("courier") || f.contains("consolas")) Typeface.MONOSPACE else if (f.contains("serif") && !f.contains("sans") || f.contains("georgia") || f.contains("times")) Typeface.SERIF else Typeface.SANS_SERIF
    val bold = st.fw == "bold" || st.fw == "bolder" || (st.fw.toIntOrNull() ?: 0) >= 600
    return Typeface.create(base, if (bold && st.italic) Typeface.BOLD_ITALIC else if (bold) Typeface.BOLD else if (st.italic) Typeface.ITALIC else Typeface.NORMAL)
  }

  private fun drawText(n: Node, st: St, ctx: Ctx) {
    var x = num(n.a["x"], 0f, ctx.w); var y = num(n.a["y"], 0f, ctx.h)
    x += num(n.a["dx"], 0f); y += num(n.a["dy"], 0f)
    fun line(t: String, s: St, px: Float, py: Float): Float {
      val txt = t.replace(Regex("\\s+"), " ").trim()
      if (txt.isEmpty()) return 0f
      val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = s.fs; typeface = typeface(s); textAlign = when (s.anchor) { "middle" -> Paint.Align.CENTER; "end" -> Paint.Align.RIGHT; else -> Paint.Align.LEFT } }
      val wd = tp.measureText(txt)
      val left = when (s.anchor) { "middle" -> px - wd / 2; "end" -> px - wd; else -> px }
      val b = RectF(left, py - s.fs, left + wd, py + s.fs * 0.25f)
      val fp = fillPaint(s.fill, b, s, ctx)
      if (fp != null) { tp.shader = fp.shader; tp.color = fp.color; tp.alpha = fp.alpha; ctx.cv.drawText(txt, px, py, tp) }
      strokePaint(s, b, ctx)?.let { sp -> sp.textSize = s.fs; sp.typeface = tp.typeface; sp.textAlign = tp.textAlign; ctx.cv.drawText(txt, px, py, sp) }
      return wd
    }
    val own = n.text.toString()
    if (n.kids.none { it.tag == "tspan" }) { line(own, st, x, y); return }
    var cx = x; var cy = y
    if (own.isNotBlank()) cx += line(own, st, cx, cy)
    for (k in n.kids) {
      if (k.tag != "tspan") continue
      val s2 = style(k, st)
      k.a["x"]?.let { cx = num(it, cx, ctx.w) }; k.a["y"]?.let { cy = num(it, cy, ctx.h) }
      cx += num(k.a["dx"], 0f); cy += num(k.a["dy"], 0f)
      val w = line(k.text.toString(), s2, cx, cy)
      if (s2.anchor == "start") cx += w
    }
  }

  private fun draw(n: Node, parent: St, ctx: Ctx, depth: Int) {
    if (depth > 40 || ++ctx.count > 20000) return
    if (n.a["display"] == "none" || n.a["visibility"] == "hidden") return
    when (n.tag) {
      "defs", "title", "desc", "style", "metadata", "lineargradient", "radialgradient", "clippath", "mask", "pattern", "symbol", "script", "foreignobject", "image", "filter", "marker" -> return
    }
    val st = style(n, parent)
    val cv = ctx.cv
    cv.save()
    n.a["transform"]?.let { cv.concat(matrix(it)) }
    when (n.tag) {
      "svg", "g", "a", "switch" -> n.kids.forEach { draw(it, st, ctx, depth + 1) }
      "use" -> {
        val t = n.a["href"]?.removePrefix("#")?.let { ctx.ids[it] }
        if (t != null && t !== n) {
          cv.translate(num(n.a["x"], 0f, ctx.w), num(n.a["y"], 0f, ctx.h))
          if (t.tag == "symbol") t.kids.forEach { draw(it, st, ctx, depth + 1) } else draw(t, st, ctx, depth + 1)
        }
      }
      "text" -> drawText(n, st, ctx)
      else -> shape(n, ctx)?.let { path ->
        path.fillType = if (st.evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
        val b = RectF(); path.computeBounds(b, true)
        if (n.tag != "line") fillPaint(st.fill, b, st, ctx)?.let { cv.drawPath(path, it) }
        strokePaint(st, b, ctx)?.let { cv.drawPath(path, it) }
      }
    }
    cv.restore()
  }

  /** Draws SVG text to a bitmap about maxW pixels wide. Returns null when the markup is not usable SVG. */
  fun render(src: String, maxW: Int = 1280, background: Int? = null): Bitmap? {
    try {
      if (src.length > 300_000) return null
      val root = parse(src.trim()) ?: return null
      if (root.tag != "svg") return null
      val vb = root.a["viewBox"]?.let { nums(it) }?.takeIf { it.size == 4 && it[2] > 0f && it[3] > 0f }
      val wa = num(root.a["width"], 0f); val ha = num(root.a["height"], 0f)
      val vw = vb?.get(2) ?: wa.takeIf { it > 0f } ?: 800f
      val vh = vb?.get(3) ?: ha.takeIf { it > 0f } ?: 600f
      var scale = maxW / vw
      if (vh * scale > 4096f) scale = 4096f / vh
      val bw = (vw * scale).roundToInt().coerceAtLeast(1); val bh = (vh * scale).roundToInt().coerceAtLeast(1)
      val bm = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
      val cv = Canvas(bm)
      if (background != null) cv.drawColor(background)
      cv.scale(scale, scale)
      if (vb != null) cv.translate(-vb[0], -vb[1])
      val ids = HashMap<String, Node>(); index(root, ids)
      draw(root, St(), Ctx(vw, vh, ids, cv), 0)
      return bm
    } catch (e: Throwable) { return null }
  }

  /** True when the text looks like a finished SVG document, so a half streamed one is not drawn. */
  fun complete(src: String): Boolean = src.contains("<svg", ignoreCase = true) && src.trimEnd().endsWith("</svg>", ignoreCase = true)

  /** Renders to a PNG or JPG file. Returns a short result for the tool. */
  fun toFile(src: String, out: File, width: Int, dark: Boolean): String {
    val bm = render(src, width.coerceIn(200, 3000), if (out.extension.lowercase() in setOf("jpg", "jpeg")) Color.WHITE else null)
      ?: return "That is not usable SVG. Send one complete <svg> with width and height or a viewBox, using plain shapes (rect, circle, ellipse, line, polyline, polygon, path, text, g) and presentation attributes such as fill and stroke. Scripts, CSS classes and external files are not supported."
    out.parentFile?.mkdirs()
    val jpg = out.extension.lowercase() in setOf("jpg", "jpeg")
    out.outputStream().use { bm.compress(if (jpg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, 95, it) }
    return "Wrote ${out.name} (${bm.width}x${bm.height}) from SVG. Use view_image to check it looks right."
  }
}
