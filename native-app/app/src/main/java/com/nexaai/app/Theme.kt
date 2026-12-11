package com.nexaai.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Canvas
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

class Pal(val bg: Color, val surface: Color, val text: Color, val muted: Color, val line: Color, val accent: Color, val onAccent: Color, val dark: Boolean, val card: Color = bg)

/** Ink follows the text colour, like the website's default. */
val Accents = listOf("Ink" to 0xFF0D0D0D, "Clay" to 0xFFD97757, "Blue" to 0xFF3B6EF5, "Green" to 0xFF2F9E6B, "Violet" to 0xFF7C5CE0)

/** Theme presets from the website: name, dark, swatch accent, swatch background, bg, card, surface, text, muted, line, accent, onAccent. */
class Preset(val name: String, val dark: Boolean, val sa: Long, val sb: Long, val bg: Long, val card: Long, val surface: Long, val fg: Long, val muted: Long, val line: Long, val accent: Long, val on: Long)
val Presets = listOf(
  Preset("System", false, 0xFF0D0D0D, 0xFFFFFFFF, 0, 0, 0, 0, 0, 0, 0, 0),
  Preset("Daylight", false, 0xFF2F5BE7, 0xFFF3F6FB, 0xFFF3F6FB, 0xFFFFFFFF, 0xFFE8EDF5, 0xFF111827, 0xFF5A6478, 0x1C111827, 0xFF2F5BE7, 0xFFFFFFFF),
  Preset("Graphite", true, 0xFF8AB4FF, 0xFF0E0F11, 0xFF0E0F11, 0xFF16181B, 0xFF202327, 0xFFECEDEF, 0xFF9AA0A8, 0x17FFFFFF, 0xFF8AB4FF, 0xFF0A1630),
  Preset("Midnight", true, 0xFF60A5FA, 0xFF0A1020, 0xFF0A1020, 0xFF111A2E, 0xFF1A2540, 0xFFE8EDF8, 0xFF93A0BD, 0x1CBED2FF, 0xFF60A5FA, 0xFF06142B),
  Preset("Forest", true, 0xFF6EE7A0, 0xFF0B120E, 0xFF0B120E, 0xFF121B15, 0xFF1B2720, 0xFFE6EFE8, 0xFF94A899, 0x1AC8FFE1, 0xFF6EE7A0, 0xFF06200F),
  Preset("Rose", false, 0xFFD6336C, 0xFFFBF1F3, 0xFFFBF1F3, 0xFFFFFFFF, 0xFFF6E4E8, 0xFF26141A, 0xFF7D5D66, 0x1A3C141E, 0xFFD6336C, 0xFFFFFFFF),
  Preset("Ocean", true, 0xFF4CC2FF, 0xFF08131D, 0xFF08131D, 0xFF0F1E2B, 0xFF172A3A, 0xFFE4F1FB, 0xFF84A0B5, 0x1ABEE1FF, 0xFF4CC2FF, 0xFF04141F),
  Preset("Soft Violet", false, 0xFF7A4FD9, 0xFFF3F2FE, 0xFFF3F2FE, 0xFFFDFDFF, 0xFFE8E5F8, 0xFF1B1827, 0xFF696679, 0x1A1B1030, 0xFF7A4FD9, 0xFFFFFFFF),
  Preset("Soft Dusk", true, 0xFFBCA3FF, 0xFF100E18, 0xFF100E18, 0xFF1A1724, 0xFF272434, 0xFFEBEAF1, 0xFFA5A2B0, 0x1AFFFFFF, 0xFFBCA3FF, 0xFF171226),
  Preset("Soft Sage", false, 0xFF228F61, 0xFFEBF7F0, 0xFFEBF7F0, 0xFFFBFEFC, 0xFFDAEEE2, 0xFF0D1F16, 0xFF5A6F63, 0x1A1B1030, 0xFF228F61, 0xFFFFFFFF),
  Preset("Soft Peach", false, 0xFFCB6620, 0xFFFDF1EA, 0xFFFDF1EA, 0xFFFFFDFB, 0xFFF7E3D9, 0xFF26160E, 0xFF78645A, 0x1A1B1030, 0xFFCB6620, 0xFFFFFFFF),
  Preset("Soft Ink", true, 0xFF9EBDFF, 0xFF0B0F19, 0xFF0B0F19, 0xFF141926, 0xFF1F2635, 0xFFE8EBF2, 0xFF9EA5B2, 0x1AFFFFFF, 0xFF9EBDFF, 0xFF0D1528)
)
val LocalPal = compositionLocalOf { palFor(false, 0, 0, 0, 0, 0) }
val LocalRound = compositionLocalOf { 1f }

/** Every corner in the app comes from here, so the corner slider changes all of them. */
@Composable
fun rs(base: Int): androidx.compose.ui.graphics.Shape = SmoothShape((base * LocalRound.current).dp)

/** Corner of an inner shape that sits in an outer one: outer radius minus the gap, so the curves stay concentric. */
@Composable
fun rsIn(outer: Int, gap: Int): androidx.compose.ui.graphics.Shape = SmoothShape((((outer * LocalRound.current) - gap).coerceAtLeast(2f)).dp)

/** A rounded rectangle with continuous (squircle-like) corners: the curve starts earlier and eases in, as on iOS. */
class SmoothShape(private val radius: Dp) : androidx.compose.ui.graphics.Shape {
  override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
    val w = size.width; val h = size.height
    val r = minOf(with(density) { radius.toPx() }, w / 2f, h / 2f)
    if (r < 1f) return androidx.compose.ui.graphics.Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, w, h))
    val e = minOf(r * 1.28f, w / 2f, h / 2f); val k = r * 0.32f
    val p = androidx.compose.ui.graphics.Path().apply {
      moveTo(e, 0f); lineTo(w - e, 0f); cubicTo(w - k, 0f, w, k, w, e)
      lineTo(w, h - e); cubicTo(w, h - k, w - k, h, w - e, h)
      lineTo(e, h); cubicTo(k, h, 0f, h - k, 0f, h - e)
      lineTo(0f, e); cubicTo(0f, k, k, 0f, e, 0f); close()
    }
    return androidx.compose.ui.graphics.Outline.Generic(p)
  }
}

/** Blends two colours in OKLab, so gradients stay clean in the middle instead of going grey. */
fun oklabMix(a: Color, b: Color, t: Float): Color {
  fun lin(c: Float) = if (c <= 0.04045f) c / 12.92f else Math.pow(((c + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
  fun gam(c: Float): Float { val x = c.coerceIn(0f, 1f); return if (x <= 0.0031308f) x * 12.92f else (1.055 * Math.pow(x.toDouble(), 1 / 2.4) - 0.055).toFloat() }
  fun toLab(c: Color): FloatArray {
    val r = lin(c.red); val g = lin(c.green); val bl = lin(c.blue)
    val l = Math.cbrt((0.4122214708f * r + 0.5363325363f * g + 0.0514459929f * bl).toDouble()).toFloat()
    val m = Math.cbrt((0.2119034982f * r + 0.6806995451f * g + 0.1073969566f * bl).toDouble()).toFloat()
    val s = Math.cbrt((0.0883024619f * r + 0.2817188376f * g + 0.6299787005f * bl).toDouble()).toFloat()
    return floatArrayOf(0.2104542553f * l + 0.7936177850f * m - 0.0040720468f * s, 1.9779984951f * l - 2.4285922050f * m + 0.4505937099f * s, 0.0259040371f * l + 0.7827717662f * m - 0.8086757660f * s)
  }
  val x = toLab(a); val y = toLab(b)
  val L = x[0] + (y[0] - x[0]) * t; val A = x[1] + (y[1] - x[1]) * t; val B = x[2] + (y[2] - x[2]) * t
  val l = Math.pow((L + 0.3963377774f * A + 0.2158037573f * B).toDouble(), 3.0).toFloat(); val m = Math.pow((L - 0.1055613458f * A - 0.0638541728f * B).toDouble(), 3.0).toFloat(); val s = Math.pow((L - 0.0894841775f * A - 1.2914855480f * B).toDouble(), 3.0).toFloat()
  return Color(gam(4.0767416621f * l - 3.3077115913f * m + 0.2309699292f * s), gam(-1.2684380046f * l + 2.6097574011f * m - 0.3413193965f * s), gam(-0.0041960863f * l - 0.7034186147f * m + 1.7076147010f * s), a.alpha + (b.alpha - a.alpha) * t)
}
/** A gradient between two colours made in OKLab. */
fun oklabBrush(a: Color, b: Color): androidx.compose.ui.graphics.Brush = androidx.compose.ui.graphics.Brush.linearGradient(List(6) { oklabMix(a, b, it / 5f) })

/** Fades the top and bottom edge of a scrolling area so content slides out softly instead of being cut. */
fun Modifier.fadeEdges(size: Dp = 22.dp): Modifier = this
  .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
  .drawWithContent {
    drawContent(); val f = size.toPx().coerceAtMost(this.size.height / 3f)
    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = 0f, endY = f), size = androidx.compose.ui.geometry.Size(this.size.width, f), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = this.size.height - f, endY = this.size.height), topLeft = androidx.compose.ui.geometry.Offset(0f, this.size.height - f), size = androidx.compose.ui.geometry.Size(this.size.width, f), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
  }

/** mode: 0 system, 1 light, 2 dark. theme: index into Presets (0 = follow mode). customAccent and customBg are ARGB colours, or 0 for "not set". */
fun palFor(systemDark: Boolean, mode: Int, accentIdx: Int, customAccent: Int, customBg: Int, theme: Int = 0): Pal {
  val sysDark = when (mode) { 1 -> false; 2 -> true; else -> systemDark }
  val pre = if (theme == 0 && customBg == 0) Presets[if (sysDark) 8 else 7] else Presets.getOrElse(theme) { Presets[0] }
  var dark = if (pre.bg != 0L) pre.dark else when (mode) { 1 -> false; 2 -> true; else -> systemDark }
  val hasBg = customBg != 0
  var bg = if (pre.bg != 0L) Color(pre.bg) else if (dark) Color(0xFF212121) else Color(0xFFFCFBFA)
  var card = if (pre.bg != 0L) Color(pre.card) else if (dark) Color(0xFF212121) else Color.White
  var surface = if (pre.bg != 0L) Color(pre.surface) else if (dark) Color(0xFF2F2F2F) else Color(0xFFF3F2F0)
  var text = if (pre.bg != 0L) Color(pre.fg) else if (dark) Color(0xFFECECEC) else Color(0xFF0D0D0D)
  var muted = if (pre.bg != 0L) Color(pre.muted) else if (dark) Color(0xFF9B9B9B) else Color(0xFF76716A)
  var line = if (pre.bg != 0L) Color(pre.line) else if (dark) Color(0x17FFFFFF) else Color(0x1414100A)
  if (hasBg) {
    bg = Color(customBg); dark = bg.luminance() < 0.5f
    text = if (dark) Color(0xFFECECEC) else Color(0xFF0D0D0D); muted = if (dark) Color(0xFF9B9B9B) else Color(0xFF76716A)
    card = lerp(bg, Color.White, if (dark) 0.04f else 0.6f); surface = lerp(bg, text, 0.06f); line = lerp(bg, text, 0.14f)
  }
  var a = if (customAccent != 0) Color(customAccent) else if (pre.bg != 0L && accentIdx == 0) Color(pre.accent) else if (accentIdx == 0) text else Color(Accents[accentIdx.coerceIn(0, Accents.lastIndex)].second)
  val on = if (customAccent == 0 && pre.bg != 0L && accentIdx == 0) Color(pre.on) else if (a.luminance() > 0.55f) Color(0xFF16140F) else Color.White
  return Pal(bg, surface, text, muted, line, a, on, dark, card)
}

/** Geist, loaded from the app's assets when CI bundled it; otherwise the phone's own font. */
fun loadFont(ctx: android.content.Context): androidx.compose.ui.text.font.FontFamily? = try {
  val am = ctx.assets
  fun f(n: String, w: Int) = androidx.compose.ui.text.font.Font("fonts/$n.ttf", am, androidx.compose.ui.text.font.FontWeight(w))
  listOf("geist-400", "geist-500", "geist-600").forEach { am.open("fonts/$it.ttf").close() }
  androidx.compose.ui.text.font.FontFamily(f("geist-400", 400), f("geist-500", 500), f("geist-600", 600))
} catch (e: Exception) { null }

fun Typography.withFont(f: androidx.compose.ui.text.font.FontFamily) = Typography(
  displayLarge.copy(fontFamily = f), displayMedium.copy(fontFamily = f), displaySmall.copy(fontFamily = f),
  headlineLarge.copy(fontFamily = f), headlineMedium.copy(fontFamily = f), headlineSmall.copy(fontFamily = f),
  titleLarge.copy(fontFamily = f), titleMedium.copy(fontFamily = f), titleSmall.copy(fontFamily = f),
  bodyLarge.copy(fontFamily = f), bodyMedium.copy(fontFamily = f), bodySmall.copy(fontFamily = f),
  labelLarge.copy(fontFamily = f), labelMedium.copy(fontFamily = f), labelSmall.copy(fontFamily = f))

@Composable
fun NexaTheme(accent: Int, customAccent: Int, customBg: Int, mode: Int, round: Float, theme: Int, fontKey: String = "geist", content: @Composable () -> Unit) {
  val p = palFor(isSystemInDarkTheme(), mode, accent, customAccent, customBg, theme)
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val font = remember { loadFont(ctx) }
  val hi = if (p.dark) p.surface else p.card
  val cs = if (p.dark) darkColorScheme(primary = p.accent, onPrimary = p.onAccent, background = p.bg, surface = p.card, onSurface = p.text, onBackground = p.text, surfaceContainerHigh = hi, surfaceContainer = hi, surfaceVariant = p.surface, outline = p.line)
  else lightColorScheme(primary = p.accent, onPrimary = p.onAccent, background = p.bg, surface = p.card, onSurface = p.text, onBackground = p.text, surfaceContainerHigh = hi, surfaceContainer = hi, surfaceVariant = p.surface, outline = p.line)
  val view = androidx.compose.ui.platform.LocalView.current
  if (!view.isInEditMode) SideEffect {
    val w = (view.context as? android.app.Activity)?.window
    if (w != null) { val c = androidx.core.view.WindowCompat.getInsetsController(w, view); c.isAppearanceLightStatusBars = !p.dark; c.isAppearanceLightNavigationBars = !p.dark }
  }
  fun r(x: Int) = androidx.compose.foundation.shape.RoundedCornerShape((x * round).dp)
  val shapes = Shapes(small = r(12), medium = r(18), large = r(24), extraLarge = r(34))
  val fam: androidx.compose.ui.text.font.FontFamily? = when (fontKey) { "serif" -> androidx.compose.ui.text.font.FontFamily.Serif; "mono" -> androidx.compose.ui.text.font.FontFamily.Monospace; "system" -> null; "custom" -> (try { val cf = java.io.File(ctx.filesDir, "custom_font.ttf"); if (cf.exists()) androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(cf)) else font } catch (e: Exception) { font }); else -> font }
  val ty = if (fam != null) Typography().withFont(fam) else Typography()
  CompositionLocalProvider(LocalPal provides p, LocalRound provides round) { MaterialTheme(colorScheme = cs, shapes = shapes, typography = ty, content = content) }
}

/** The one Nexa logo, drawn in the theme's accent colour. */
@Composable
fun Logo(size: Dp = 40.dp, modifier: Modifier = Modifier) {
  val p = LocalPal.current
  Canvas(modifier.size(size)) {
    val s = this.size.width / 100f
    drawRoundRect(p.accent, cornerRadius = CornerRadius(26f * s, 26f * s))
    val st = androidx.compose.ui.graphics.drawscope.Stroke(width = 6f * s, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    // minimal robot: rounded head, antenna, two eyes
    drawRoundRect(p.onAccent, topLeft = androidx.compose.ui.geometry.Offset(24f * s, 36f * s), size = androidx.compose.ui.geometry.Size(52f * s, 38f * s), cornerRadius = CornerRadius(14f * s, 14f * s), style = st)
    drawLine(p.onAccent, androidx.compose.ui.geometry.Offset(50f * s, 36f * s), androidx.compose.ui.geometry.Offset(50f * s, 25f * s), 6f * s, androidx.compose.ui.graphics.StrokeCap.Round)
    drawCircle(p.onAccent, 4.5f * s, androidx.compose.ui.geometry.Offset(50f * s, 22f * s))
    drawCircle(p.onAccent, 4.5f * s, androidx.compose.ui.geometry.Offset(39f * s, 55f * s))
    drawCircle(p.onAccent, 4.5f * s, androidx.compose.ui.geometry.Offset(61f * s, 55f * s))
  }
}
