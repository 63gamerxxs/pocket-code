package com.nexaai.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.composed
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

@Composable
fun MicIcon(color: Color) {
  Canvas(Modifier.size(22.dp)) {
    val w = size.width; val sw = w * 0.09f
    drawRoundRect(color, Offset(w * 0.35f, 0f), Size(w * 0.3f, w * 0.55f), CornerRadius(w * 0.15f))
    drawArc(color, 0f, 180f, false, Offset(w * 0.2f, w * 0.25f), Size(w * 0.6f, w * 0.5f), style = Stroke(sw, cap = StrokeCap.Round))
    drawLine(color, Offset(w * 0.5f, w * 0.75f), Offset(w * 0.5f, w * 0.93f), sw, StrokeCap.Round)
    drawLine(color, Offset(w * 0.35f, w * 0.93f), Offset(w * 0.65f, w * 0.93f), sw, StrokeCap.Round)
  }
}

val ShellLangs = setOf("bash", "sh", "shell", "zsh", "console", "terminal")
private val shellRe = Regex("(#.*$)|(\"(?:[^\"\\\\]|\\\\.)*\"?|'[^']*'?)|(\\$\\{?\\w+\\}?)|((?<=\\s)--?[A-Za-z][\\w-]*)|([|&;]+)|([\\w./~:@=+-]+)")

/** Colours shell commands: command names, flags, strings, variables and comments. */
fun highlightShell(code: String, p: Pal): AnnotatedString {
  val dark = p.bg.luminance() < 0.5f
  val cmd = if (dark) Color(0xFF7FD6A0) else Color(0xFF1F7A4D)
  val flag = if (dark) Color(0xFF8AB4F8) else Color(0xFF2B5FC4)
  val str = if (dark) Color(0xFFF2C46D) else Color(0xFF9A6700)
  val vr = if (dark) Color(0xFFD7A8FF) else Color(0xFF7A3FC0)
  return buildAnnotatedString {
    code.lines().forEachIndexed { idx, line ->
      if (idx > 0) append('\n')
      var expect = true; var last = 0
      for (m in shellRe.findAll(line)) {
        append(line.substring(last, m.range.first))
        val t = m.value
        when {
          m.groups[1] != null -> withStyle(SpanStyle(color = p.muted)) { append(t) }
          m.groups[2] != null -> withStyle(SpanStyle(color = str)) { append(t) }
          m.groups[3] != null -> withStyle(SpanStyle(color = vr)) { append(t) }
          m.groups[4] != null -> withStyle(SpanStyle(color = flag)) { append(t) }
          m.groups[5] != null -> { append(t); expect = true }
          else -> if (expect) { withStyle(SpanStyle(color = cmd)) { append(t) }; expect = false } else append(t)
        }
        last = m.range.last + 1
      }
      append(line.substring(last))
    }
  }
}

/** The website's easing curve. */
val NxEase = androidx.compose.animation.core.CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

@androidx.compose.runtime.Composable
fun pressScale(src: androidx.compose.foundation.interaction.MutableInteractionSource): Float {
  val pressed by src.collectIsPressedAsState()
  val s by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.95f else 1f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 650f), label = "press")
  return s
}

/** Fades and slides a view in once, like the website's rowIn and up animations. */
fun Modifier.enter(delayMs: Int = 0, dxDp: Float = 0f, dyDp: Float = 0f): Modifier = composed {
  val a = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
  val d = androidx.compose.ui.platform.LocalDensity.current.density
  androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(delayMs.toLong()); a.animateTo(1f, androidx.compose.animation.core.tween(380, easing = NxEase)) }
  this.graphicsLayer { alpha = a.value; translationX = (1f - a.value) * dxDp * d; translationY = (1f - a.value) * dyDp * d }
}

/** A click with a short, smooth press-in. No bounce. */
fun Modifier.pressable(onClick: () -> Unit): Modifier = composed {
  val src = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
  val s = pressScale(src)
  this.graphicsLayer { scaleX = s; scaleY = s }.clickable(interactionSource = src, indication = null, onClick = onClick)
}

/** Text field colours with no outline: a soft filled box that follows the theme. */
@Composable
fun flatColors(p: Pal) = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
  focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent, focusedContainerColor = p.surface, unfocusedContainerColor = p.surface,
  focusedLabelColor = p.muted, unfocusedLabelColor = p.muted, focusedTextColor = p.text, unfocusedTextColor = p.text, cursorColor = p.accent)
