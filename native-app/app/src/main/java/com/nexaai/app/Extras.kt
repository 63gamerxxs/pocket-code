package com.nexaai.app

import androidx.compose.ui.layout.onPlaced
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.composed
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
  return 1f
}

/** Blur radius for the layer, on Android 12 and up. Older phones skip the blur and keep the fade and scale. */
fun androidx.compose.ui.graphics.GraphicsLayerScope.softBlur(r: Float) {
  if (android.os.Build.VERSION.SDK_INT >= 31 && r > 0.5f) renderEffect = androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Decal)
}

/** Springs a view in: it fades up out of a soft blur, stretches slightly and settles. */
fun Modifier.enter(delayMs: Int = 0, dxDp: Float = 0f, dyDp: Float = 0f): Modifier = composed {
  val a = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
  val d = androidx.compose.ui.platform.LocalDensity.current.density
  androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(delayMs.toLong()); a.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 240f)) }
  this.graphicsLayer {
    val v = a.value; alpha = v.coerceIn(0f, 1f); translationX = (1f - v) * dxDp * d; translationY = (1f - v) * (if (dyDp == 0f && dxDp == 0f) 14f else dyDp) * d
    val sc = 0.94f + 0.06f * v; scaleX = sc; scaleY = 0.9f + 0.1f * v
    softBlur((1f - v.coerceIn(0f, 1f)) * 14f * d)
  }
}

object RootOrigin { var x = 0f; var y = 0f }

fun Modifier.pressable(onClick: () -> Unit): Modifier = pressableLong(null, onClick)

/** A click (and optional long press) that lights up a rounded highlight while held and fades it out on release. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.pressableLong(onLong: (() -> Unit)?, onClick: () -> Unit): Modifier = composed {
  val src = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
  val pressed by src.collectIsPressedAsState()
  val hl by androidx.compose.animation.core.animateFloatAsState(if (pressed) 1f else 0f, androidx.compose.animation.core.tween(if (pressed) 100 else 280, easing = NxEase), label = "hl")
  val p = LocalPal.current
  var co by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
  this.onPlaced { co = it }
    .drawBehind {
      if (hl > 0.01f) { val ins = 3.dp.toPx(); val r = minOf((size.minDimension - ins * 2) / 2f, 16.dp.toPx()); drawRoundRect((if (p.dark) Color.White else Color.Black).copy(alpha = 0.12f * hl), topLeft = Offset(ins, ins), size = Size(size.width - ins * 2, size.height - ins * 2), cornerRadius = CornerRadius(r, r)) }
    }
    .combinedClickable(interactionSource = src, indication = null, onLongClick = onLong, onClick = {
      co?.takeIf { it.isAttached }?.let { c -> val o = c.positionOnScreen(); LastTap.rect = androidx.compose.ui.geometry.Rect(o.x - RootOrigin.x, o.y - RootOrigin.y, o.x - RootOrigin.x + c.size.width, o.y - RootOrigin.y + c.size.height) }
      onClick()
    })
}

/** Text field colours with no outline: a soft filled box that follows the theme. */
@Composable
fun flatColors(p: Pal) = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
  focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent, focusedContainerColor = androidx.compose.ui.graphics.lerp(p.surface, p.text, 0.07f), unfocusedContainerColor = androidx.compose.ui.graphics.lerp(p.surface, p.text, 0.05f),
  focusedLabelColor = p.muted, unfocusedLabelColor = p.muted, focusedTextColor = p.text, unfocusedTextColor = p.text, cursorColor = p.accent)

/** Filled text field colours: no outline, no label cut-out, so the small label sits on one even background. */
@Composable
fun flatTextColors(p: Pal) = androidx.compose.material3.TextFieldDefaults.colors(
  focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent,
  focusedContainerColor = androidx.compose.ui.graphics.lerp(p.surface, p.text, 0.07f), unfocusedContainerColor = androidx.compose.ui.graphics.lerp(p.surface, p.text, 0.05f),
  focusedLabelColor = p.muted, unfocusedLabelColor = p.muted, focusedTextColor = p.text, unfocusedTextColor = p.text, cursorColor = p.accent)

object AppFlags { @Volatile var fg = true }

object Notify {
  private const val CH = "done"
  fun done(ctx: android.content.Context, title: String, text: String) {
    try {
      val nm = ctx.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
      if (android.os.Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(android.app.NotificationChannel(CH, "Work finished", android.app.NotificationManager.IMPORTANCE_DEFAULT))
      val open = android.app.PendingIntent.getActivity(ctx, 0, android.content.Intent(ctx, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP), android.app.PendingIntent.FLAG_IMMUTABLE)
      val n = androidx.core.app.NotificationCompat.Builder(ctx, CH).setSmallIcon(android.R.drawable.stat_notify_chat).setContentTitle(title).setContentText(text.take(120)).setContentIntent(open).setAutoCancel(true).build()
      nm.notify(7, n)
    } catch (e: Exception) { }
  }
}

/** A soft layered shadow so surfaces sit above the background. */
fun Modifier.androidx_onPlaced(f: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit): Modifier = this.onGloballyPositioned(f)

fun Modifier.depth(elevation: Int, shape: androidx.compose.ui.graphics.Shape): Modifier = this.shadow(elevation.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.28f))

/** Where the last button the person pressed sat on screen, so the next window can grow out of it. */
object LastTap { @Volatile var rect: androidx.compose.ui.geometry.Rect? = null }

object CrashInfo { var text by androidx.compose.runtime.mutableStateOf<String?>(null) }
