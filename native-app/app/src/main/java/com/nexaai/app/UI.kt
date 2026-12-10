package com.nexaai.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.foundation.gestures.detectTapGestures
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

val DangerRed = Color(0xFFD94F4F)

/** A menu row; important actions such as delete get a tinted background. */
@Composable
fun MenuRow(icon: String, label: String, danger: Boolean, onClick: () -> Unit) {
  val p = LocalPal.current
  Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp).widthIn(min = 190.dp).clip(rs(12)).background(if (danger) DangerRed.copy(alpha = 0.18f) else Color.Transparent).pressable(onClick).padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
    Lucide(icon, if (danger) DangerRed else p.text, 20.dp); Spacer(Modifier.width(12.dp))
    Text(label, color = if (danger) DangerRed else p.text, fontSize = 15.sp, fontWeight = if (danger) FontWeight.Medium else FontWeight.Normal)
  }
}

/** Slim brightness-style slider: a rounded bar filled up to the value, no thumb, eased while it moves. */
@Composable
fun SoftSlider(value: Float, onChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, onFinish: () -> Unit, modifier: Modifier = Modifier.width(220.dp)) {
  val p = LocalPal.current
  val frac = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
  var dragging by remember { mutableStateOf(false) }
  val shown by animateFloatAsState(frac, if (dragging) tween(90, easing = LinearEasing) else tween(260, easing = NxEase), label = "slider")
  var w by remember { mutableStateOf(1) }
  fun at(x: Float) = range.start + (x / w).coerceIn(0f, 1f) * (range.endInclusive - range.start)
  Box(modifier.height(34.dp).padding(vertical = 4.dp).clip(rs(20)).background(p.surface).onGloballyPositioned { w = it.size.width.coerceAtLeast(1) }
    .pointerInput(Unit) { detectTapGestures { o -> onChange(at(o.x)); onFinish() } }
    .pointerInput(Unit) { detectHorizontalDragGestures(onDragStart = { dragging = true }, onDragEnd = { dragging = false; onFinish() }, onDragCancel = { dragging = false }) { c, _ -> onChange(at(c.position.x)) } }) {
    Box(Modifier.fillMaxHeight().fillMaxWidth(shown.coerceAtLeast(0.04f)).clip(rs(20)).background(p.accent))
  }
}

/** Tab strip whose highlight slides from the old tab to the new one, squashing in the middle. */
@Composable
fun SlidingTabs(tabs: List<Pair<String, String>>, selected: Int, onSelect: (Int) -> Unit) {
  val p = LocalPal.current
  val xs = remember { mutableStateListOf<Float>().apply { repeat(tabs.size) { add(0f) } } }
  val ws = remember { mutableStateListOf<Float>().apply { repeat(tabs.size) { add(0f) } } }
  var from by remember { mutableStateOf(selected) }
  var to by remember { mutableStateOf(selected) }
  val f = remember { Animatable(1f) }
  LaunchedEffect(selected) { if (selected != to) { from = to; to = selected; f.snapTo(0f); f.animateTo(1f, tween(460, easing = NxEase)) } }
  val x = lerp(xs[from], xs[to], f.value); val wd = lerp(ws[from], ws[to], f.value)
  val squash = 1f - 0.16f * sin(PI.toFloat() * f.value)
  val d = LocalDensity.current
  Box(Modifier.horizontalScroll(rememberScrollState())) {
    if (wd > 0f) Box(Modifier.offset { IntOffset(x.toInt(), 0) }.width(with(d) { (wd * squash).toDp() }).height(44.dp).graphicsLayer { translationX = (wd - wd * squash) / 2f; scaleY = 0.92f + 0.08f * squash }.clip(rs(40)).background(p.surface))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      tabs.forEachIndexed { i, (l, ic) ->
        val on = selected == i
        Row(Modifier.height(44.dp).onGloballyPositioned { xs[i] = it.positionInParent().x; ws[i] = it.size.width.toFloat() }.clip(rs(40)).pressable { onSelect(i) }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
          Lucide(ic, if (on) p.text else p.muted, 18.dp); Spacer(Modifier.width(8.dp)); Text(l, color = if (on) p.text else p.muted, fontSize = 16.sp, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal)
        }
      }
    }
  }
}

/** Confirmation that grows out of the button that was pressed; the button's icon fades into the dialog. */
@Composable
fun ConfirmMorph(c: Confirm, onCancel: () -> Unit, onYes: () -> Unit) {
  val p = LocalPal.current
  val d = LocalDensity.current.density
  val origin = remember { LastTap.rect }
  val f = remember { Animatable(0f) }
  val scope = rememberCoroutineScope()
  LaunchedEffect(Unit) { f.animateTo(1f, spring(0.8f, 240f)) }
  fun finish(after: () -> Unit) { scope.launch { f.animateTo(0f, tween(360, easing = CubicBezierEasing(0f, 0f, 0.2f, 1f))); after() } }
  BoxWithConstraints(Modifier.fillMaxSize()) {
    val sw = constraints.maxWidth.toFloat(); val sh = constraints.maxHeight.toFloat()
    val tw = minOf(sw - 48 * d, 340 * d); val th = minOf(sh - 120 * d, (170 + Math.ceil(c.text.length / 30.0) * 23).toFloat() * d).coerceAtLeast(210f * d)
    val tx = (sw - tw) / 2f; val ty = (sh - th) / 2f
    val o = origin ?: androidx.compose.ui.geometry.Rect(sw / 2 - 20 * d, sh / 2 - 20 * d, sw / 2 + 20 * d, sh / 2 + 20 * d)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f * f.value)).pointerInput(Unit) { detectTapGestures { finish(onCancel) } })
    val x = lerp(o.left, tx, f.value); val y = lerp(o.top, ty, f.value); val w = lerp(o.width, tw, f.value); val h = lerp(o.height, th, f.value)
    val danger = c.yes.equals("Delete", true) || c.yes.equals("Remove", true)
    val bg = androidx.compose.ui.graphics.lerp(if (danger) androidx.compose.ui.graphics.lerp(p.card, DangerRed, 0.22f) else p.accent, p.card, ((f.value - 0.25f) / 0.6f).coerceIn(0f, 1f))
    Box(Modifier.offset { IntOffset(x.toInt(), y.toInt()) }.size(with(LocalDensity.current) { w.toDp() }, with(LocalDensity.current) { h.toDp() }).graphicsLayer { alpha = (f.value * 4f).coerceIn(0f, 1f); shadowElevation = 40f * f.value; shape = androidx.compose.foundation.shape.RoundedCornerShape((18f + 10f * f.value) * d); clip = true }.background(bg)) {
      Row(Modifier.align(Alignment.CenterStart).padding(start = 12.dp).graphicsLayer { alpha = (1f - f.value * 3f).coerceIn(0f, 1f) }, verticalAlignment = Alignment.CenterVertically) {
        Lucide(if (danger) "trash" else "check", if (danger) DangerRed else Color.White, 20.dp)
        if (o.width > 110 * d) { Spacer(Modifier.width(12.dp)); Text(c.yes, color = if (danger) DangerRed else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1) }
      }
      Column(Modifier.align(Alignment.TopStart).requiredSize(with(LocalDensity.current) { tw.toDp() }, with(LocalDensity.current) { th.toDp() }).graphicsLayer { alpha = ((f.value - 0.5f) / 0.3f).coerceIn(0f, 1f) }.padding(22.dp)) {
        Text(c.title, color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        Text(c.text, color = p.muted, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 14.dp))
        Row(Modifier.fillMaxWidth().graphicsLayer { alpha = ((f.value - 0.8f) / 0.2f).coerceIn(0f, 1f) }, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Box(Modifier.weight(1f).height(48.dp).clip(rs(40)).background(p.surface).pressable { finish(onCancel) }, contentAlignment = Alignment.Center) { Text("Cancel", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
          Box(Modifier.weight(1f).height(48.dp).clip(rs(40)).background(if (danger) DangerRed else p.accent).pressable { finish(onYes) }, contentAlignment = Alignment.Center) { Text(c.yes, color = if (danger) Color.White else p.onAccent, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
        }
      }
    }
  }
}
