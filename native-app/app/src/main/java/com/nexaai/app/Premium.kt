package com.nexaai.app

import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.composed
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Fibonacci spacing: 5, 8, 13, 21, 34, 55. Every gap and edge in the app comes from here. */
object Sp { val xs = 5.dp; val s = 8.dp; val m = 13.dp; val l = 21.dp; val xl = 34.dp; val xxl = 55.dp }

/** Group heading: sentence case, a thin rule runs to the edge. Not an all-caps label. */
@Composable
fun SectionTitle(text: String, first: Boolean = false) {
  val p = LocalPal.current
  Row(Modifier.fillMaxWidth().enter(0, dyDp = 6f).padding(start = Sp.xs, top = if (first) 0.dp else Sp.xl, bottom = Sp.s), verticalAlignment = Alignment.CenterVertically) {
    Text(text, color = p.muted, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.width(Sp.m))
    Box(Modifier.weight(1f).height(1.dp).background(p.line))
  }
}

/** A round tonal button for the top of a screen. */
@Composable
fun RoundBtn(icon: String, tint: androidx.compose.ui.graphics.Color? = null, onClick: () -> Unit) {
  val p = LocalPal.current
  Box(Modifier.size(44.dp).clip(rs(48)).background(p.recess).border(1.dp, p.line, rs(48)).pressable(onClick), contentAlignment = Alignment.Center) { Lucide(icon, tint ?: p.text, 20.dp) }
}

/** Content sits at the bottom of the screen and scrolls when it is taller than the screen. */
@Composable
fun ScrollBottom(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
  BoxWithConstraints(modifier.fillMaxSize()) {
    Column(Modifier.fillMaxWidth().heightIn(min = maxHeight).verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.Bottom, content = content)
  }
}

/** An elevated block that holds rows: hairline border, soft shadow in light mode. Rows inside use corners of (21 - 8) so the curves stay concentric. */
@Composable
fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
  Column(Modifier.fillMaxWidth().enter(0, dyDp = 10f).surfaceLook(21).animateContentSize(androidx.compose.animation.core.tween(260, easing = NxEase)).padding(Sp.s), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
}

/** A centred column that scrolls when the screen is too short, so nothing is squeezed on small phones or when the keyboard is open. */
@Composable
fun ScrollCenter(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
  BoxWithConstraints(modifier.fillMaxSize()) {
    Column(Modifier.fillMaxWidth().heightIn(min = maxHeight).verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.Center, content = content)
  }
}

/** One tappable row: icon, title, optional second line, optional trailing control. */
@Composable
fun ActionRow(icon: String, title: String, sub: String = "", danger: Boolean = false, trailing: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null) {
  val p = LocalPal.current
  val c = if (danger) DangerRed else p.text
  Row(Modifier.fillMaxWidth().clip(rsIn(24, 8)).then(if (onClick != null) Modifier.pressable(onClick) else Modifier).padding(horizontal = Sp.m, vertical = Sp.m), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(40.dp).clip(rs(48)).background(p.recess), contentAlignment = Alignment.Center) { Lucide(icon, if (danger) DangerRed else (Tone.forIcon(icon) ?: p.text), 20.dp) }
    Spacer(Modifier.width(Sp.m))
    Column(Modifier.weight(1f)) {
      Text(title, color = c, style = Type.body, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
      if (sub.isNotBlank()) Text(sub, color = p.muted, style = Type.caption, maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
    }
    if (trailing != null) { Spacer(Modifier.width(Sp.s)); trailing() } else if (onClick != null) Lucide("chevron-right", p.muted.copy(alpha = 0.6f), 16.dp)
  }
}

/** Reads the file Nexa is writing out of a tool call that is still arriving, so the person can watch it appear. */
object LiveWrite {
  private fun unescape(s: String): String {
    val o = StringBuilder(); var i = 0
    while (i < s.length) {
      val c = s[i]
      if (c == '\\' && i + 1 < s.length) {
        when (val n = s[i + 1]) {
          'n' -> { o.append('\n'); i += 2 }; 't' -> { o.append('\t'); i += 2 }; 'r' -> { i += 2 }
          'u' -> { if (i + 5 < s.length) { o.append(s.substring(i + 2, i + 6).toIntOrNull(16)?.toChar() ?: '?'); i += 6 } else i = s.length }
          else -> { o.append(n); i += 2 }
        }
      } else if (c == '"') break else { o.append(c); i++ }
    }
    return o.toString()
  }

  fun feed(rn: Run, tool: String, partial: String) {
    if (tool != "files_write" && tool != "files_edit") return
    val now = System.currentTimeMillis()
    if (now - rn.liveAt < 150) return
    rn.liveAt = now
    val path = Regex("\"path\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(partial)?.groupValues?.get(1).orEmpty()
    val key = if (tool == "files_write") "\"content\"" else "\"replace\""
    val at = partial.indexOf(key); if (at < 0) return
    val q = partial.indexOf('"', partial.indexOf(':', at + key.length) + 1); if (q < 0) return
    rn.liveName = path.ifBlank { "file" }
    rn.liveText = unescape(partial.substring(q + 1))
  }
}

/** The file being written right now, shown as it grows. */
@Composable
fun LiveWriteCard(rn: Run?) {
  val p = LocalPal.current
  if (rn == null || rn.liveText.isEmpty()) return
  val lines = rn.liveText.lines()
  val shown = lines.takeLast(14).joinToString("\n")
  Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(rs(24)).background(p.recess).animateContentSize(androidx.compose.animation.core.tween(200, easing = NxEase)).padding(Sp.m)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Lucide("pencil", p.muted, 16.dp); Spacer(Modifier.width(8.dp))
      Text("Writing " + rn.liveName.takeLast(40), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.text, style = Type.secondary, modifier = Modifier.weight(1f))
      Text("${lines.size} lines", color = p.muted, style = Type.caption)
    }
    Spacer(Modifier.height(8.dp))
    Text(shown, color = p.muted, fontSize = 11.sp, lineHeight = 15.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, maxLines = 14)
  }
}

/** One soft fade that sweeps from left to right over the content, once, and then leaves it exactly as it was. */
fun Modifier.fadeInLtr(key: Any, enabled: Boolean = true, durMs: Int = 750): Modifier = this.composed {
  val a = androidx.compose.runtime.remember(key) { androidx.compose.animation.core.Animatable(if (enabled) 0f else 1f) }
  androidx.compose.runtime.LaunchedEffect(key) { if (enabled && a.value < 1f) a.animateTo(1f, androidx.compose.animation.core.tween(durMs, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
  if (a.value >= 1f) Modifier else Modifier
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
      drawContent()
      val w = size.width.coerceAtLeast(1f); val soft = 0.4f
      val edge = (1f + soft) * a.value
      val s0 = (edge - soft).coerceIn(0f, 1f); val s1 = edge.coerceIn(0f, 1f)
      drawRect(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to androidx.compose.ui.graphics.Color.Black, s0 to androidx.compose.ui.graphics.Color.Black, s1 to androidx.compose.ui.graphics.Color.Transparent, 1f to androidx.compose.ui.graphics.Color.Transparent, startX = 0f, endX = w), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }
}

@Composable
fun WavyTitle(text: String) {
  val p = LocalPal.current
  val full = text.trim()
  val shown = if (full.length > 60) full.take(59).trimEnd() + "\u2026" else full
  // The same Text is shown before, during and after the animation, so nothing flicks back when it ends.
  Text(shown, color = p.text, style = Type.title, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.fadeInLtr(full))
}


/** A row with a switch that is saved under [key] and read by the rest of the app. */
@Composable
fun ChoiceRow(st: AppState, key: String, def: Boolean, icon: String, title: String, sub: String) {
  val p = LocalPal.current
  ActionRow(icon, title, sub, trailing = { AppToggle(st.flag(key, def), { st.setFlag(key, it) }) })
}

@Composable
fun SwitchRow(on: Boolean, icon: String, title: String, sub: String, onChange: (Boolean) -> Unit) {
  val p = LocalPal.current
  ActionRow(icon, title, sub, trailing = { AppToggle(on, onChange) })
}


/** Keeps where the picked button sits, so one highlight can slide between buttons. */
class SegReg { val x = androidx.compose.animation.core.Animatable(0f); val w = androidx.compose.animation.core.Animatable(0f); var placed by androidx.compose.runtime.mutableStateOf(false) }
val LocalSeg = androidx.compose.runtime.compositionLocalOf<SegReg?> { null }

/** A row of connected buttons that share one rounded body. No padding and no dividers: the picked one fills its whole share, and the highlight slides to the next one. */
@Composable
fun SegRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
  val p = LocalPal.current
  val reg = androidx.compose.runtime.remember { SegReg() }
  androidx.compose.runtime.CompositionLocalProvider(LocalSeg provides reg) {
    Box(modifier.fillMaxWidth().height(52.dp).clip(rs(40)).background(p.recess)) {
      if (reg.placed) Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(reg.x.value.toInt(), 0) }.width(with(androidx.compose.ui.platform.LocalDensity.current) { reg.w.value.toDp() }).fillMaxHeight().clip(rs(40)).background(p.accent))
      Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, content = content)
    }
  }
}

/** One button inside a [SegRow]. [selected] puts the sliding highlight under it. [tone] colours the label, and [strong] fills it with that colour. */
@Composable
fun RowScope.Seg(label: String, selected: Boolean = false, first: Boolean = false, tone: androidx.compose.ui.graphics.Color? = null, strong: Boolean = false, onClick: () -> Unit) {
  val p = LocalPal.current
  val reg = LocalSeg.current
  var bx by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0f) }
  var bw by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0f) }
  androidx.compose.runtime.LaunchedEffect(selected, bx, bw) {
    if (selected && bw > 0f && reg != null) {
      if (!reg.placed) { reg.x.snapTo(bx); reg.w.snapTo(bw); reg.placed = true }
      else { launch { reg.x.animateTo(bx, androidx.compose.animation.core.spring(0.78f, 520f)) }; reg.w.animateTo(bw, androidx.compose.animation.core.spring(0.78f, 520f)) }
    }
  }
  val fg by androidx.compose.animation.animateColorAsState(if (selected) p.onAccent else if (strong && tone != null) androidx.compose.ui.graphics.Color.White else tone ?: p.text, androidx.compose.animation.core.tween(220, easing = NxEase), label = "segfg")
  Box(Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { bx = it.positionInParent().x; bw = it.size.width.toFloat() }.then(if (strong && tone != null && !selected) Modifier.background(tone) else Modifier).pressable(onClick), contentAlignment = Alignment.Center) {
    Text(label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
  }
}

/** A light line under a choice that says what the picked state does. */
@Composable
fun StateNote(text: String) {
  val p = LocalPal.current
  androidx.compose.animation.AnimatedContent(text, transitionSpec = { androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220)) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)) }, label = "note") { t ->
    Text(t, color = p.muted.copy(alpha = 0.85f), style = Type.caption, modifier = Modifier.padding(start = Sp.l, end = Sp.l, top = Sp.s))
  }
}
