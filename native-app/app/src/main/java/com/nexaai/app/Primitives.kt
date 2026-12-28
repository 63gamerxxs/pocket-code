package com.nexaai.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/*
 * Nexa's own building blocks. Nothing here draws a Material widget: every surface, border, toggle,
 * field and dialog is a Box with the app palette, so the look is the same on every phone.
 * Light mode lifts elevated surfaces with a very soft shadow. Dark mode uses a 1dp border and no shadow.
 */

/** Elevated surface: a card, a panel. Hairline border always; a soft shadow in light mode only. */
@Composable
fun Modifier.surfaceLook(radius: Int = 21, pop: Boolean = false): Modifier {
  val p = LocalPal.current
  val shape = RoundedCornerShape(radius.dp)
  val base = if (p.dark) this else this.shadow(2.dp, shape, clip = false, ambientColor = Color(0x14000000), spotColor = Color(0x1A0F172A))
  return base.clip(shape).background(if (pop) p.pop else p.card).border(1.dp, p.line, shape)
}

@Composable
fun AppCard(modifier: Modifier = Modifier, padding: Dp = Sp.l, radius: Int = 21, content: @Composable ColumnScope.() -> Unit) {
  Column(modifier.fillMaxWidth().surfaceLook(radius).padding(padding), content = content)
}

/** A compact switch. Track 38x22, thumb 16. Springs between states, no halo, no stock ripple. */
@Composable
fun AppToggle(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
  val p = LocalPal.current
  val track by animateColorAsState(if (checked) p.accent else p.line, tween(220, easing = NxEase), label = "tt")
  val thumb by animateColorAsState(if (checked) p.onAccent else p.muted, tween(220, easing = NxEase), label = "th")
  val src = remember { MutableInteractionSource() }
  val held by src.collectIsPressedAsState()
  val tw by animateDpAsState(if (held) 22.dp else 16.dp, Mx.pop(), label = "tw")
  val x by animateDpAsState((if (checked) 18.dp else 3.dp) - (if (checked) tw - 16.dp else 0.dp), Mx.pop(), label = "tx")
  Box(modifier.size(width = 46.dp, height = 44.dp).alpha(if (enabled) 1f else 0.4f)
    .clickable(enabled = enabled && onCheckedChange != null, interactionSource = src, indication = null, role = Role.Switch) { Haptic.select(); onCheckedChange?.invoke(!checked) },
    contentAlignment = Alignment.Center) {
    Box(Modifier.size(width = 38.dp, height = 22.dp).clip(CircleShape).background(track)) {
      Box(Modifier.offset(x = x.coerceAtLeast(0.dp), y = 3.dp).size(width = tw.coerceAtLeast(10.dp), height = 16.dp).clip(CircleShape).background(thumb))
    }
  }
}

/**
 * A text field with a fixed label above it (no floating label), no fill, a 1dp hairline that turns accent on focus.
 * minHeight gives a multi-line box.
 */
@Composable
fun AppTextField(
  value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, label: String? = null, placeholder: String? = null,
  singleLine: Boolean = false, minHeight: Dp = 0.dp, secret: Boolean = false, enabled: Boolean = true,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default, keyboardActions: KeyboardActions = KeyboardActions.Default,
  textStyle: TextStyle = Type.body
) {
  val p = LocalPal.current
  val src = remember { MutableInteractionSource() }
  val focused by src.collectIsFocusedAsState()
  val border by animateColorAsState(if (focused) p.accent else p.line, tween(180, easing = NxEase), label = "fb")
  val shape = RoundedCornerShape(24.dp)
  Column(modifier) {
    if (label != null) Text(label, color = p.muted, style = Type.caption, modifier = Modifier.padding(start = 2.dp, bottom = Sp.xs))
    val fr = remember { androidx.compose.ui.focus.FocusRequester() }
    Box(Modifier.fillMaxWidth().heightIn(min = maxOf(minHeight, 48.dp)).clip(shape).background(p.recess).then(if (enabled) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { try { fr.requestFocus() } catch (_: Exception) { } } else Modifier).padding(horizontal = Sp.l, vertical = 12.dp), contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart) {
      if (value.isEmpty() && placeholder != null) Text(placeholder, color = p.muted.copy(alpha = 0.7f), style = textStyle, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
      BasicTextField(value, onValueChange, Modifier.fillMaxWidth().focusRequester(fr), enabled = enabled, singleLine = singleLine, interactionSource = src,
        textStyle = textStyle.copy(color = p.text), cursorBrush = SolidColor(p.accent),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = keyboardOptions, keyboardActions = keyboardActions)
    }
  }
}

enum class BtnKind { Primary, Secondary, Ghost, Danger }

/** A button: 13dp corners, 44dp tall. Primary is accent, Secondary has a hairline, Ghost is text only, Danger is the error colour. */
@Composable
fun AppButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: BtnKind = BtnKind.Primary, enabled: Boolean = true, icon: String? = null) {
  val p = LocalPal.current
  val shape = RoundedCornerShape(50)
  val bg = when (kind) { BtnKind.Primary -> p.accent; BtnKind.Danger -> p.errBg; BtnKind.Secondary -> p.recess; else -> Color.Transparent }
  val fg = when (kind) { BtnKind.Primary -> p.onAccent; BtnKind.Danger -> p.err; BtnKind.Ghost -> p.muted; else -> p.text }
  val mod = modifier.then(if (enabled) Modifier.pressable(onClick) else Modifier).heightIn(min = 48.dp).alpha(if (enabled) 1f else 0.4f).clip(shape).background(bg)
    .then(if (kind == BtnKind.Secondary) Modifier.border(1.dp, p.line, shape) else if (kind == BtnKind.Danger) Modifier.border(1.dp, p.err.copy(alpha = 0.35f), shape) else Modifier)
    .padding(horizontal = Sp.l, vertical = Sp.s)
  Row(mod, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
    if (icon != null) { Lucide(icon, fg, 18.dp); Spacer(Modifier.width(Sp.s)) }
    Text(label, color = fg, style = Type.body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), maxLines = 1)
  }
}

/** Flat text button for dialogs and rows. Same call shape as the stock one, so content is a Row. */
@Composable
fun AppTextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, contentPadding: PaddingValues = PaddingValues(horizontal = Sp.m, vertical = Sp.s), content: @Composable RowScope.() -> Unit) {
  val p = LocalPal.current
  CompositionLocalProvider(LocalContentColor provides p.accent) {
    Row(modifier.then(if (enabled) Modifier.pressable(onClick) else Modifier).heightIn(min = 40.dp).alpha(if (enabled) 1f else 0.4f).clip(RoundedCornerShape(8.dp)).padding(contentPadding),
      horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, content = content)
  }
}

/** A 44dp round tap target for an icon. */
@Composable
fun AppIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) {
  Box(modifier.then(if (enabled) Modifier.pressable(onClick) else Modifier).defaultMinSize(44.dp, 44.dp).alpha(if (enabled) 1f else 0.4f).clip(CircleShape), contentAlignment = Alignment.Center) { content() }
}

/** A small spinning arc. */
@Composable
fun AppSpinner(modifier: Modifier = Modifier.size(24.dp), color: Color = LocalPal.current.accent, strokeWidth: Dp = 2.dp) {
  val t = rememberInfiniteTransition(label = "spin")
  val a by t.animateFloat(0f, 360f, infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Restart), label = "a")
  Canvas(modifier) {
    val w = strokeWidth.toPx()
    drawArc(color.copy(alpha = 0.18f), 0f, 360f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w))
    drawArc(color, a, 100f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
  }
}

/** Sets how dark the screen behind a dialog gets. Light and quiet, not a black curtain. */
@Composable
private fun DialogDim(amount: Float) {
  val v = androidx.compose.ui.platform.LocalView.current
  SideEffect { (v.parent as? DialogWindowProvider)?.window?.setDimAmount(amount) }
}

/**
 * A dialog: elevated card, hairline border, 21dp corners, title, body, actions on the right.
 * Takes the same slots as the stock AlertDialog, so call sites keep their shape.
 */
@Composable
fun AppDialog(onDismissRequest: () -> Unit, confirmButton: @Composable () -> Unit, modifier: Modifier = Modifier, dismissButton: (@Composable () -> Unit)? = null,
  title: (@Composable () -> Unit)? = null, text: (@Composable () -> Unit)? = null) {
  val p = LocalPal.current
  val a = remember { Animatable(0f) }
  val scope = androidx.compose.runtime.rememberCoroutineScope()
  LaunchedEffect(Unit) { a.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 260f)) }
  Dialog({ scope.launch { a.animateTo(0f, spring(dampingRatio = 1f, stiffness = 260f)); onDismissRequest() } }, DialogProperties(usePlatformDefaultWidth = false)) {
    DialogDim(if (p.dark) 0.55f else 0.32f)
    CompositionLocalProvider(LocalContentColor provides p.text) {
      Column(modifier.padding(horizontal = Sp.l).widthIn(max = 420.dp).fillMaxWidth()
        .graphicsLayer { alpha = a.value.coerceIn(0f, 1f); val s = 0.96f + 0.04f * a.value; scaleX = s; scaleY = s }
        .surfaceLook(21, pop = true).padding(Sp.l)) {
        if (title != null) { CompositionLocalProvider(LocalContentColor provides p.text) { ProvideTitle(title) }; Spacer(Modifier.height(Sp.m)) }
        if (text != null) { Box(Modifier.weight(1f, fill = false)) { text() }; Spacer(Modifier.height(Sp.l)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Sp.xs, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
          dismissButton?.invoke(); confirmButton()
        }
      }
    }
  }
}

@Composable
private fun ProvideTitle(content: @Composable () -> Unit) {
  androidx.compose.material3.ProvideTextStyle(Type.title) { content() }
}

/** A bottom sheet: slides up, top corners 21dp, hairline border, soft scrim. Tap outside to close. */
@Composable
fun AppSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
  val p = LocalPal.current
  val a = remember { Animatable(0f) }
  val drag = remember { Animatable(0f) }
  val scope = androidx.compose.runtime.rememberCoroutineScope()
  val close: () -> Unit = { scope.launch { a.animateTo(0f, spring(dampingRatio = 1f, stiffness = 170f)); onDismiss() } }
  LaunchedEffect(Unit) { a.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 170f)) }
  Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    DialogDim(if (p.dark) 0.5f else 0.28f)
    val shape = RoundedCornerShape(topStart = 21.dp, topEnd = 21.dp)
    Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close() }, contentAlignment = Alignment.BottomCenter) {
      CompositionLocalProvider(LocalContentColor provides p.text) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().graphicsLayer { translationY = (1f - a.value) * 80.dp.toPx() + drag.value; alpha = a.value.coerceIn(0f, 1f) }
          .clip(shape).background(p.card).border(1.dp, p.line, shape).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
          .pointerInput(Unit) {
            detectVerticalDragGestures(onDragEnd = {
              scope.launch { if (drag.value > 110f) close() else drag.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 300f)) }
            }) { change, delta -> change.consume(); scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) } }
          }
          .navigationBarsPadding().padding(top = Sp.s), content = {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 34.dp, height = 3.dp).clip(CircleShape).background(p.line))
            Spacer(Modifier.height(Sp.s)); content()
          })
      }
    }
  }
}

/** Places a menu under its anchor, flips above when there is no room, and keeps it inside the window. */
private class MenuPos(val margin: Int) : PopupPositionProvider {
  override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
    var x = anchorBounds.left
    if (x + popupContentSize.width > windowSize.width - margin) x = anchorBounds.right - popupContentSize.width
    x = x.coerceIn(margin, (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin))
    var y = anchorBounds.bottom
    if (y + popupContentSize.height > windowSize.height - margin) y = anchorBounds.top - popupContentSize.height
    y = y.coerceIn(margin, (windowSize.height - popupContentSize.height - margin).coerceAtLeast(margin))
    return IntOffset(x, y)
  }
}

/** A menu that opens next to the thing that was tapped. Call it inside a Box, like the stock one. Extra look arguments are ignored on purpose: every menu looks the same. */
@Composable
fun AppMenu(expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier, shape: Any? = null, containerColor: Any? = null, content: @Composable ColumnScope.() -> Unit) {
  val a = remember { Animatable(0f) }
  var show by remember { mutableStateOf(expanded) }
  LaunchedEffect(expanded) { if (expanded) { show = true; a.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 320f)) } else if (show) { a.animateTo(0f, spring(dampingRatio = 1f, stiffness = 320f)); show = false } }
  if (!show) return
  val p = LocalPal.current
  val margin = with(LocalDensity.current) { 13.dp.roundToPx() }
  Popup(MenuPos(margin), onDismissRequest, PopupProperties(focusable = true)) {
    CompositionLocalProvider(LocalContentColor provides p.text) {
      Column(modifier.padding(vertical = Sp.xs).graphicsLayer { alpha = a.value.coerceIn(0f, 1f); val s = 0.92f + 0.08f * a.value; scaleX = s; scaleY = s }
        .widthIn(min = 160.dp, max = 280.dp).width(androidx.compose.foundation.layout.IntrinsicSize.Max).surfaceLook(21, pop = true).padding(vertical = Sp.xs), content = content)
    }
  }
}

@Composable
fun AppMenuItem(text: @Composable () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier, leadingIcon: (@Composable () -> Unit)? = null, trailingIcon: (@Composable () -> Unit)? = null) {
  Row(modifier.fillMaxWidth().heightIn(min = 44.dp).pressable(onClick).padding(horizontal = Sp.m, vertical = Sp.s), verticalAlignment = Alignment.CenterVertically) {
    if (leadingIcon != null) { leadingIcon(); Spacer(Modifier.width(Sp.m)) }
    Box(Modifier.weight(1f, fill = false)) { text() }
    if (trailingIcon != null) { Spacer(Modifier.width(Sp.m)); trailingIcon() }
  }
}

/** Status pill: a short word on a tint. */
@Composable
fun StatusPill(text: String, kind: String = "ok") {
  val p = LocalPal.current
  val (fg, bg) = when (kind) { "warn" -> p.warn to p.warnBg; "err" -> p.err to p.errBg; else -> p.ok to p.okBg }
  Text(text, color = fg, style = Type.caption, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(bg).padding(horizontal = Sp.s, vertical = 3.dp))
}

/** Text tabs with one accent line that slides under the chosen label. No pills, no fills. */
@Composable
fun AppTabs(labels: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
  val p = LocalPal.current
  BoxWithConstraints(modifier.fillMaxWidth()) {
    val w = maxWidth / labels.size
    val x by animateDpAsState(w * selected, spring(0.85f, 420f), label = "tabx")
    Column {
      Row(Modifier.fillMaxWidth()) {
        labels.forEachIndexed { i, l ->
          val c by animateColorAsState(if (i == selected) p.text else p.muted, tween(200, easing = NxEase), label = "tabc")
          Box(Modifier.weight(1f).heightIn(min = 44.dp).pressable { onSelect(i) }, contentAlignment = Alignment.Center) {
            Text(l, color = c, style = Type.body.copy(fontWeight = if (i == selected) androidx.compose.ui.text.font.FontWeight.Medium else androidx.compose.ui.text.font.FontWeight.Normal), maxLines = 1)
          }
        }
      }
      Box(Modifier.fillMaxWidth().height(1.dp).background(p.line)) {
        Box(Modifier.offset(x = x).width(w).height(2.dp).padding(horizontal = Sp.m).clip(CircleShape).background(p.accent))
      }
    }
  }
}
