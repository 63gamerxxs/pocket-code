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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

class Pal(val bg: Color, val surface: Color, val text: Color, val muted: Color, val line: Color, val accent: Color, val onAccent: Color)

val Accents = listOf("Clay" to 0xFFD97757, "Ink" to 0xFF1C1B19, "Blue" to 0xFF3B6EF5, "Green" to 0xFF2F9E6B, "Violet" to 0xFF7C5CE0)
val LocalPal = compositionLocalOf { palFor(false, 0) }
val LocalRound = compositionLocalOf { 1f }

/** Every corner in the app comes from here, so the Corners setting changes all of them. */
@Composable
fun rs(base: Int): androidx.compose.foundation.shape.RoundedCornerShape = androidx.compose.foundation.shape.RoundedCornerShape((base * LocalRound.current).dp)

fun palFor(dark: Boolean, accentIdx: Int): Pal {
  var a = Color(Accents[accentIdx.coerceIn(0, Accents.lastIndex)].second)
  var on = Color.White
  if (dark && accentIdx == 1) { a = Color(0xFFEDEBE6); on = Color(0xFF16140F) }
  return if (dark) Pal(Color(0xFF121212), Color(0xFF1C1C1C), Color(0xFFEDEBE6), Color(0xFF9A968E), Color(0xFF2B2B2B), a, on)
  else Pal(Color(0xFFFAF9F7), Color.White, Color(0xFF16140F), Color(0xFF6B675F), Color(0xFFE7E4DE), a, on)
}

@Composable
fun NexaTheme(accent: Int, round: Float, content: @Composable () -> Unit) {
  val dark = isSystemInDarkTheme(); val p = palFor(dark, accent)
  val cs = if (dark) darkColorScheme(primary = p.accent, onPrimary = p.onAccent, background = p.bg, surface = p.surface, onSurface = p.text, onBackground = p.text)
  else lightColorScheme(primary = p.accent, onPrimary = p.onAccent, background = p.bg, surface = p.surface, onSurface = p.text, onBackground = p.text)
  val shapes = Shapes(small = androidx.compose.foundation.shape.RoundedCornerShape((8 * round).dp), medium = androidx.compose.foundation.shape.RoundedCornerShape((12 * round).dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape((16 * round).dp), extraLarge = androidx.compose.foundation.shape.RoundedCornerShape((28 * round).dp))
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
