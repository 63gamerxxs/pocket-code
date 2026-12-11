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

val LocalPal = compositionLocalOf { palFor(false, 0) }

/** Every corner in the app comes from here: plain rounded rectangles, no squircles. */
@Composable
fun rs(base: Int): androidx.compose.ui.graphics.Shape = androidx.compose.foundation.shape.RoundedCornerShape(base.dp)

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

/** One modern palette, light and dark. mode: 0 follows the phone, 1 light, 2 dark. No custom colours. */
fun palFor(systemDark: Boolean, mode: Int): Pal {
  val dark = when (mode) { 1 -> false; 2 -> true; else -> systemDark }
  return if (dark) Pal(bg = Color(0xFF0B0B0E), surface = Color(0xFF1A1A21), text = Color(0xFFF3F3F6), muted = Color(0xFF8D8D99), line = Color(0x14FFFFFF), accent = Color(0xFF8B7BFF), onAccent = Color(0xFF0B0720), dark = true, card = Color(0xFF121217))
  else Pal(bg = Color(0xFFF5F5F7), surface = Color(0xFFEBEBEF), text = Color(0xFF0E0E12), muted = Color(0xFF6A6A75), line = Color(0x14000000), accent = Color(0xFF6C5CE7), onAccent = Color.White, dark = false, card = Color.White)
}

@Composable
fun NexaTheme(mode: Int, content: @Composable () -> Unit) {
  val p = palFor(isSystemInDarkTheme(), mode)
  val hi = if (p.dark) p.surface else p.card
  val cs = if (p.dark) darkColorScheme(primary = p.accent, onPrimary = p.onAccent, background = p.bg, surface = p.card, onSurface = p.text, onBackground = p.text, surfaceContainerHigh = hi, surfaceContainer = hi, surfaceVariant = p.surface, outlineVariant = p.line)
  else lightColorScheme(primary = p.accent, onPrimary = p.onAccent, background = p.bg, surface = p.card, onSurface = p.text, onBackground = p.text, surfaceContainerHigh = hi, surfaceContainer = hi, surfaceVariant = p.surface, outlineVariant = p.line)
  val view = androidx.compose.ui.platform.LocalView.current
  if (!view.isInEditMode) SideEffect {
    val w = (view.context as? android.app.Activity)?.window
    if (w != null) { val c = androidx.core.view.WindowCompat.getInsetsController(w, view); c.isAppearanceLightStatusBars = !p.dark; c.isAppearanceLightNavigationBars = !p.dark }
  }
  val shapes = Shapes(small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp), medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp), large = androidx.compose.foundation.shape.RoundedCornerShape(28.dp), extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp))
  CompositionLocalProvider(LocalPal provides p) { MaterialTheme(colorScheme = cs, shapes = shapes, content = content) }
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
