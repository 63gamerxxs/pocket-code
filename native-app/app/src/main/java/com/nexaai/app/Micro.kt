package com.nexaai.app

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.*

/**
 * Micro-interaction system, ported from the MIT-licensed SwiftUI Microinteractions skill (iAmVishal16/swiftui-microinteractions).
 * SwiftUI's spring(response, dampingFraction) becomes a Compose spring with stiffness (2 pi / response) squared.
 * Presets, press scales (0.96 wide rows, 0.90 round icon buttons), the 0.10 s + 0.07 s per item entrance stagger,
 * the 0.8 s linear loader and the four-step haptic ladder all come from that skill.
 * Only use these springs on scale, offset and alpha, or on sizes that cannot go below zero: they overshoot on purpose.
 */
object Mx {
  fun <T> spring(response: Float, damping: Float): SpringSpec<T> {
    val w = (2.0 * Math.PI / response)
    return androidx.compose.animation.core.spring(damping, (w * w).toFloat())
  }
  /** Snap, bounce: 0.35 / 0.5. */
  fun <T> bounce() = spring<T>(0.35f, 0.5f)
  /** UI pop: 0.35 / 0.6. */
  fun <T> pop() = spring<T>(0.35f, 0.6f)
  /** Standard settle: 0.4 / 0.65. */
  fun <T> settle() = spring<T>(0.4f, 0.65f)
  /** Physics settle: 0.45 / 0.7. */
  fun <T> physics() = spring<T>(0.45f, 0.7f)
  /** Slow morph: 0.6 / 0.8. */
  fun <T> morph() = spring<T>(0.6f, 0.8f)
  /** Precision stiff: stiffness 220, damping 22 (ratio about 0.74). */
  fun <T> stiff() = androidx.compose.animation.core.spring<T>(0.74f, 220f)
  /** Dial and scrub: 0.3 / 0.7. */
  fun <T> dial() = spring<T>(0.3f, 0.7f)
  /** Press feedback: 0.3 / 0.6. */
  fun <T> press() = spring<T>(0.3f, 0.6f)

  const val FIRST_MS = 100
  const val STAGGER_MS = 70
  /** Delay for item number i of a list that enters one after another (the first eight only). */
  fun stagger(i: Int) = FIRST_MS + STAGGER_MS * i.coerceIn(0, 8)
}

/** Haptic ladder: light on touch or drag start, medium at a threshold, heavy when an action commits, select for discrete steps. */
object Haptic {
  @Volatile var view: View? = null
  private fun go(c: Int) { if (!AppFlags.haptics) return; try { view?.performHapticFeedback(c) } catch (e: Exception) { } }
  fun light() = go(HapticFeedbackConstants.CLOCK_TICK)
  fun medium() = go(HapticFeedbackConstants.VIRTUAL_KEY)
  fun heavy() = go(HapticFeedbackConstants.LONG_PRESS)
  fun select() = go(HapticFeedbackConstants.KEYBOARD_TAP)
}

/** True when the phone's animations are switched off in developer or accessibility settings. */
@Composable
fun rememberReduceMotion(): Boolean {
  val c = androidx.compose.ui.platform.LocalContext.current
  return remember { try { android.provider.Settings.Global.getFloat(c.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f } catch (e: Exception) { false } }
}

/** Press scale as state, so the layer reads it without recomposing every frame. Light haptic on touch down. */
@Composable
fun pressScaleState(src: MutableInteractionSource, icon: Boolean = false): State<Float> {
  val pressed by src.collectIsPressedAsState()
  val reduce = rememberReduceMotion()
  LaunchedEffect(pressed) { if (pressed) Haptic.light() }
  return animateFloatAsState(if (pressed && !reduce) (if (icon) 0.90f else 0.96f) else 1f, Mx.press(), label = "press")
}

@Composable
fun pressScale(src: MutableInteractionSource, icon: Boolean = false): Float = pressScaleState(src, icon).value

/** Colours that say what an icon does. None are purple. */
object Tone {
  val sky = androidx.compose.ui.graphics.Color(0xFF56B6F7)
  val green = androidx.compose.ui.graphics.Color(0xFF4CC38A)
  val amber = androidx.compose.ui.graphics.Color(0xFFE5A94A)
  val red = androidx.compose.ui.graphics.Color(0xFFE5645B)
  val teal = androidx.compose.ui.graphics.Color(0xFF3BC1C1)
  val orange = androidx.compose.ui.graphics.Color(0xFFE8844A)
  val pink = androidx.compose.ui.graphics.Color(0xFFE56F9E)
  val lime = androidx.compose.ui.graphics.Color(0xFF9BC84B)
  val slate = androidx.compose.ui.graphics.Color(0xFF8D9BB0)

  /** A colour for an icon by what it does: safe is green, risky is red, search and links are blue, and so on. Null keeps the normal text colour. */
  fun forIcon(icon: String): androidx.compose.ui.graphics.Color? = when (icon) {
    "trash", "trash-2", "shield-off", "flag" -> red
    "check", "circle-check", "badge-check", "shield-check", "save" -> green
    "shield", "lock", "key-round", "eye-off", "eye" -> teal
    "search", "globe", "compass", "external-link", "cloud", "github", "message-square", "user", "home", "info", "share", "refresh-cw" -> sky
    "bell", "clock", "gauge", "activity", "star", "bookmark" -> amber
    "folder", "folder-plus", "file", "file-text", "file-plus", "file-code", "file-archive", "clipboard", "printer", "layers", "table" -> orange
    "download", "upload", "plus", "play" -> green
    "palette", "sparkles", "pipette", "droplet", "sun", "moon", "image", "film" -> pink
    "code", "terminal", "cpu", "blocks", "puzzle", "plug", "zap", "layout-grid", "list" -> lime
    "mic", "volume-2", "music", "phone", "type", "pencil", "scissors", "copy" -> slate
    else -> null
  }
}

/** Nexa does not use emojis. This removes any that a model sends anyway, and the space they leave. */
object Emoji {
  private val re = Regex("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{26FF}\\x{2705}\\x{2728}\\x{274C}\\x{274E}\\x{2753}-\\x{2755}\\x{2757}\\x{2764}\\x{2B50}\\x{2B55}\\x{231A}\\x{231B}\\x{23E9}-\\x{23FA}\\x{200D}\\x{FE0F}\\x{20E3}]")
  fun strip(s: String): String = if (s.isEmpty()) s else re.replace(s, "").replace(Regex("[ \\t]+(?=\\n|$)"), "")
}
