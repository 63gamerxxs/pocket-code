package com.nexaai.app

import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import kotlinx.coroutines.launch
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One palette. bg = page, card/surface = elevated (cards, dialogs, top bar), recess = inputs and code, line = borders. Status pairs are colour on tint. */
class Pal(val bg: Color, val surface: Color, val text: Color, val muted: Color, val line: Color, val accent: Color, val onAccent: Color, val dark: Boolean, val card: Color = bg,
  val recess: Color = bg, val ok: Color = Color.Unspecified, val okBg: Color = Color.Unspecified, val warn: Color = Color.Unspecified, val warnBg: Color = Color.Unspecified, val err: Color = Color.Unspecified, val errBg: Color = Color.Unspecified, val pop: Color = card)

val LocalPal = compositionLocalOf { palFor(false, 0) }

/** Every corner in the app comes from here: plain rounded rectangles, no squircles. */
@Composable
fun rs(base: Int): androidx.compose.ui.graphics.Shape = androidx.compose.foundation.shape.RoundedCornerShape(nexaRadius(base).dp)

/** Corners follow the Fibonacci steps 8, 13, 21. Only 48 and up stays a full circle (avatars, round icon buttons). Buttons and chips are 13dp rounded rectangles, not pills. */
fun nexaRadius(base: Int): Int = when { base >= 48 -> base; base >= 40 -> 24; base >= 22 -> 21; base >= 14 -> 13; base >= 9 -> 13; else -> 8 }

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

/** Two palettes, light and dark. mode: 0 follows the phone, 1 light, 2 dark. */
fun palFor(systemDark: Boolean, mode: Int): Pal {
  val dark = when (mode) { 1 -> false; 2 -> true; else -> systemDark }
  return if (dark) Pal(bg = Color(0xFF121212), surface = Color(0xFF1E1E1E), text = Color(0xFFE0E0E0), muted = Color(0xFFA0A0A0), line = Color(0xFF313338), accent = Color(0xFFE0E0E0), onAccent = Color(0xFF121212), dark = true, card = Color(0xFF1E1E1E),
    recess = Color(0xFF252525), ok = Color(0xFF4ADE80), okBg = Color(0xFF14281D), warn = Color(0xFFFACC15), warnBg = Color(0xFF2A2410), err = Color(0xFFF87171), errBg = Color(0xFF2D1A1A), pop = Color(0xFF2D2D2D))
  else Pal(bg = Color(0xFFFAFAFA), surface = Color(0xFFFFFFFF), text = Color(0xFF1F1F1F), muted = Color(0xFF666666), line = Color(0xFFE3E3E3), accent = Color(0xFF1F1F1F), onAccent = Color(0xFFFFFFFF), dark = false, card = Color(0xFFFFFFFF),
    recess = Color(0xFFF0F0F0), ok = Color(0xFF15803D), okBg = Color(0xFFDCFCE7), warn = Color(0xFFA16207), warnBg = Color(0xFFFEF3C7), err = Color(0xFFB91C1C), errBg = Color(0xFFFEE2E2), pop = Color(0xFFFFFFFF))
}

/** Plus Jakarta Sans (SIL Open Font Licence 1.1), one variable font file with the weights the app uses. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val JakartaFamily = androidx.compose.ui.text.font.FontFamily(listOf(300, 400, 500, 600, 700).map { w ->
  androidx.compose.ui.text.font.Font(R.font.plus_jakarta_sans, androidx.compose.ui.text.font.FontWeight(w), variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(w)))
})

@Composable
fun NexaTheme(mode: Int, content: @Composable () -> Unit) {
  val t0 = palFor(isSystemInDarkTheme(), mode)
  // Colours glide to the new theme instead of snapping, so switching light and dark never flashes.
  val sp = androidx.compose.animation.core.tween<Color>(520, easing = androidx.compose.animation.core.FastOutSlowInEasing)
  @Composable fun g(c: Color, n: String) = androidx.compose.animation.animateColorAsState(c, sp, label = n).value
  val modAcc = Mods.accentFor(t0.dark)
  val accC = modAcc ?: t0.accent
  val onAccC = if (modAcc != null) (if (modAcc.luminance() > 0.5f) Color(0xFF121212) else Color(0xFFFFFFFF)) else t0.onAccent
  val p = Pal(g(t0.bg, "bg"), g(t0.surface, "sf"), g(t0.text, "tx"), g(t0.muted, "mu"), g(t0.line, "ln"), g(accC, "ac"), g(onAccC, "oa"), t0.dark, g(t0.card, "cd"),
    g(t0.recess, "rc"), g(t0.ok, "ok"), g(t0.okBg, "okb"), g(t0.warn, "wn"), g(t0.warnBg, "wnb"), g(t0.err, "er"), g(t0.errBg, "erb"), g(t0.pop, "pp"))
  // Every Material slot maps to an app colour, so no default purple or grey can leak through, and no tonal tint is drawn.
  val cs = (if (p.dark) darkColorScheme() else lightColorScheme()).copy(
    primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.recess, onPrimaryContainer = p.text,
    secondary = p.accent, onSecondary = p.onAccent, secondaryContainer = p.recess, onSecondaryContainer = p.text,
    tertiary = p.accent, onTertiary = p.onAccent, tertiaryContainer = p.recess, onTertiaryContainer = p.text,
    background = p.bg, onBackground = p.text, surface = p.card, onSurface = p.text, surfaceVariant = p.recess, onSurfaceVariant = p.muted,
    surfaceTint = Color.Transparent, inverseSurface = p.text, inverseOnSurface = p.bg, inversePrimary = p.accent,
    outline = p.line, outlineVariant = p.line, scrim = Color.Black, error = p.err, onError = p.onAccent, errorContainer = p.errBg, onErrorContainer = p.err,
    surfaceBright = p.card, surfaceDim = p.bg, surfaceContainerLowest = p.card, surfaceContainerLow = p.card, surfaceContainer = p.card, surfaceContainerHigh = p.card, surfaceContainerHighest = p.card)
  val view = androidx.compose.ui.platform.LocalView.current
  if (!view.isInEditMode) SideEffect {
    val w = (view.context as? android.app.Activity)?.window
    if (w != null) { val c = androidx.core.view.WindowCompat.getInsetsController(w, view); c.isAppearanceLightStatusBars = !p.dark; c.isAppearanceLightNavigationBars = !p.dark }
  }
  val shapes = Shapes(small = androidx.compose.foundation.shape.RoundedCornerShape(8.dp), medium = androidx.compose.foundation.shape.RoundedCornerShape(13.dp), large = androidx.compose.foundation.shape.RoundedCornerShape(21.dp), extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(21.dp))
  val ff = when (Holder.s?.fontPick) { "system" -> androidx.compose.ui.text.font.FontFamily.SansSerif; "serif" -> androidx.compose.ui.text.font.FontFamily.Serif; else -> JakartaFamily }
  CompositionLocalProvider(LocalPal provides p) { MaterialTheme(colorScheme = cs, shapes = shapes, typography = NexaTypography) { androidx.compose.material3.ProvideTextStyle(androidx.compose.ui.text.TextStyle(fontFamily = ff), content) } }
}

/** The one Nexa logo: a glossy white sphere with dot eyes and a small mouth. Its size never changes. With roam = true it plays a fixed, gentle set of moods in order: calm, happy, curious, surprised, sleepy. */
@Composable
fun Logo(size: Dp = 40.dp, modifier: Modifier = Modifier, roam: Boolean = true) {
  val spec = androidx.compose.animation.core.spring<Float>(0.8f, 220f)
  val lx = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
  val ly = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
  val smile = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0.35f) }
  val open = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
  val blink = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
  val hop = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
  if (roam) androidx.compose.runtime.LaunchedEffect(Unit) {
    // mood: look x, look y, smile (-1 sad .. 1 big), mouth open, eyes closed
    val moods = listOf(
      floatArrayOf(0f, 0f, 0.35f, 0f, 0f),
      floatArrayOf(0f, 0f, 1f, 0f, 0f),
      floatArrayOf(0.8f, -0.6f, 0.1f, 0f, 0f),
      floatArrayOf(0f, -0.2f, 0f, 1f, 0f),
      floatArrayOf(-0.6f, 0.3f, 0.2f, 0f, 0f),
      floatArrayOf(0f, 0.2f, 0.3f, 0f, 1f)
    )
    var i = 0
    while (true) {
      val m = moods[i % moods.size]
      kotlinx.coroutines.coroutineScope {
        launch { lx.animateTo(m[0], spec) }; launch { ly.animateTo(m[1], spec) }
        launch { smile.animateTo(m[2], spec) }; launch { open.animateTo(m[3], spec) }; launch { blink.animateTo(m[4], spec) }
        if (i % moods.size == 1) launch {
          hop.animateTo(1f, androidx.compose.animation.core.tween(160, easing = androidx.compose.animation.core.FastOutSlowInEasing))
          hop.animateTo(0f, androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        }
      }
      kotlinx.coroutines.delay(1500)
      if (m[4] == 0f) { blink.animateTo(1f, androidx.compose.animation.core.tween(90)); blink.animateTo(0f, androidx.compose.animation.core.tween(110)) }
      i++
    }
  }
  Canvas(modifier.size(size).graphicsLayer { translationY = -hop.value * this.size.height * 0.1f }) {
    val w = this.size.width
    drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE9E9F2), Color(0xFFB9B9C8)), center = Offset(w * 0.38f, w * 0.34f), radius = w * 0.75f), radius = w / 2f, center = Offset(w / 2f, w / 2f))
    val ink = Color(0xFF0E0E12)
    val dx = lx.value * w * 0.05f; val dy = ly.value * w * 0.04f
    val er = w * 0.065f; val ey = w * 0.44f + dy
    val closed = blink.value
    for (cx in listOf(w * 0.36f + dx, w * 0.64f + dx)) {
      if (closed > 0.55f) drawLine(ink, Offset(cx - er, ey), Offset(cx + er, ey), strokeWidth = w * 0.03f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
      else drawCircle(ink, radius = er, center = Offset(cx, ey))
    }
    // Mouth: a small curve. Smile bends it up, open turns it into a small round "o".
    val mx = w * 0.5f + dx * 0.6f; val my = w * 0.64f + dy * 0.6f; val mw = w * 0.09f
    if (open.value > 0.5f) drawOval(ink, topLeft = Offset(mx - w * 0.032f, my - w * 0.03f), size = androidx.compose.ui.geometry.Size(w * 0.064f, w * 0.075f))
    else {
      val path = Path().apply { moveTo(mx - mw, my); quadraticBezierTo(mx, my + smile.value * w * 0.09f, mx + mw, my) }
      drawPath(path, ink, style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.03f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
  }
}

/** Concentric corners: the radius of something nested inside a rounded box is the outer radius minus the padding between them. */
fun rsIn(outer: Int, padding: Int): androidx.compose.foundation.shape.RoundedCornerShape = androidx.compose.foundation.shape.RoundedCornerShape((nexaRadius(outer) - padding).coerceAtLeast(2).dp)


/** One type scale for the whole app. Sizes step 12, 14, 16, 20, 32. Line height follows the size (em), so text never looks cramped or loose. */
@Suppress("DEPRECATION")
private fun tuned(s: androidx.compose.ui.text.TextStyle) = s.copy(
  lineHeight = 1.4.em, letterSpacing = 0.sp,
  lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None),
  platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false))

val NexaTypography: androidx.compose.material3.Typography = androidx.compose.material3.Typography().let { b ->
  androidx.compose.material3.Typography(
    displayLarge = tuned(b.displayLarge), displayMedium = tuned(b.displayMedium), displaySmall = tuned(b.displaySmall),
    headlineLarge = tuned(b.headlineLarge), headlineMedium = tuned(b.headlineMedium), headlineSmall = tuned(b.headlineSmall),
    titleLarge = tuned(b.titleLarge), titleMedium = tuned(b.titleMedium), titleSmall = tuned(b.titleSmall),
    bodyLarge = tuned(b.bodyLarge), bodyMedium = tuned(b.bodyMedium), bodySmall = tuned(b.bodySmall),
    labelLarge = tuned(b.labelLarge), labelMedium = tuned(b.labelMedium), labelSmall = tuned(b.labelSmall))
}

object Type {
  private val W = androidx.compose.ui.text.font.FontWeight.SemiBold
  private val N = androidx.compose.ui.text.font.FontWeight.Normal
  val display = androidx.compose.ui.text.TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = W, letterSpacing = (-0.7).sp)
  val title = androidx.compose.ui.text.TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = W, letterSpacing = (-0.25).sp)
  val body = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, lineHeight = 23.sp, fontWeight = N, letterSpacing = (-0.05).sp)
  val secondary = androidx.compose.ui.text.TextStyle(fontSize = 13.5.sp, lineHeight = 20.sp, fontWeight = N)
  val caption = androidx.compose.ui.text.TextStyle(fontSize = 12.sp, lineHeight = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Light, letterSpacing = 0.1.sp)
  val label = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = W, letterSpacing = 1.4.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
}
