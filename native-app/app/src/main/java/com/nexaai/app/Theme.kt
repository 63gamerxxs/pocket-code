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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

class Pal(val bg: Color, val surface: Color, val text: Color, val muted: Color, val line: Color, val accent: Color, val onAccent: Color, val dark: Boolean)

val Accents = listOf("Clay" to 0xFFD97757, "Ink" to 0xFF1C1B19, "Blue" to 0xFF3B6EF5, "Green" to 0xFF2F9E6B, "Violet" to 0xFF7C5CE0)
val LocalPal = compositionLocalOf { palFor(false, 0, 0, 0, 0) }
val LocalRound = compositionLocalOf { 1f }

/** Every corner in the app comes from here, so the corner slider changes all of them. */
@Composable
fun rs(base: Int): androidx.compose.foundation.shape.RoundedCornerShape = androidx.compose.foundation.shape.RoundedCornerShape((base * LocalRound.current).dp)

/** mode: 0 system, 1 light, 2 dark. customAccent and customBg are ARGB colours, or 0 for "not set". */
fun palFor(systemDark: Boolean, mode: Int, accentIdx: Int, customAccent: Int, customBg: Int): Pal {
  var dark = when (mode) { 1 -> false; 2 -> true; else -> systemDark }
  val hasBg = customBg != 0
  val bg = if (hasBg) Color(customBg) else if (dark) Color(0xFF121212) else Color(0xFFFAF9F7)
  if (hasBg) dark = bg.luminance() < 0.5f
  val text = if (dark) Color(0xFFEDEBE6) else Color(0xFF16140F)
  val muted = if (dark) Color(0xFF9A968E) else Color(0xFF6B675F)
  val surface = if (hasBg) lerp(bg, Color.White, if (dark) 0.07f else 0.6f) else if (dark) Color(0xFF1C1C1C) else Color.White
  val line = if (hasBg) lerp(bg, text, 0.14f) else if (dark) Color(0xFF2B2B2B) else Color(0xFFE7E4DE)
  var a = if (customAccent != 0) Color(customAccent) else Color(Accents[accentIdx.coerceIn(0, Accents.lastIndex)].second)
  if (customAccent == 0 && dark && accentIdx == 1) a = Color(0xFFEDEBE6)
  val on = if (a.luminance() > 0.55f) Color(0xFF16140F) else Color.White
  return Pal(bg, surface, text, muted, line, a, on, dark)
}

@Composable
fun NexaTheme(accent: Int, customAccent: Int, customBg: Int, mode: Int, round: Float, content: @Composable () -> Unit) {
  val p = palFor(isSystemInDarkTheme(), mode, accent, customAccent, customBg)
  val cs = if (p.dark) darkColorScheme(primary = p.accent, onPrimary = p.onAccent, background = p.bg, surface = p.surface, onSurface = p.text, onBackground = p.text)
  else lightColorScheme(primary = p.accent, onPrimary = p.onAccent, background = p.bg, surface = p.surface, onSurface = p.text, onBackground = p.text)
  val view = androidx.compose.ui.platform.LocalView.current
  if (!view.isInEditMode) SideEffect {
    val w = (view.context as? android.app.Activity)?.window
    if (w != null) { val c = androidx.core.view.WindowCompat.getInsetsController(w, view); c.isAppearanceLightStatusBars = !p.dark; c.isAppearanceLightNavigationBars = !p.dark }
  }
  fun r(x: Int) = androidx.compose.foundation.shape.RoundedCornerShape((x * round).dp)
  val shapes = Shapes(small = r(8), medium = r(12), large = r(16), extraLarge = r(28))
  CompositionLocalProvider(LocalPal provides p, LocalRound provides round) { MaterialTheme(colorScheme = cs, shapes = shapes, content = content) }
}

/** The one Nexa logo, drawn in the theme's accent colour. */
@Composable
fun Logo(size: Dp = 40.dp, modifier: Modifier = Modifier) {
  val p = LocalPal.current
  Canvas(modifier.size(size)) {
    val s = this.size.width / 100f
    drawRoundRect(p.accent, cornerRadius = CornerRadius(22f * s, 22f * s))
    fun poly(vararg v: Float) {
      val path = Path(); path.moveTo(v[0] * s, v[1] * s)
      var i = 2; while (i < v.size) { path.lineTo(v[i] * s, v[i + 1] * s); i += 2 }
      path.close(); drawPath(path, p.onAccent)
    }
    poly(34.1f, 28.1f, 40.1f, 33.5f, 28.7f, 49.9f, 40.1f, 66.5f, 34.1f, 71.7f, 18.5f, 49.9f)
    poly(65.9f, 28.1f, 81.5f, 49.9f, 65.9f, 71.7f, 59.9f, 66.5f, 71.3f, 49.9f, 59.9f, 33.5f)
    poly(55.7f, 24.5f, 61.7f, 25.9f, 44.3f, 75.4f, 38.3f, 73.9f)
  }
}
