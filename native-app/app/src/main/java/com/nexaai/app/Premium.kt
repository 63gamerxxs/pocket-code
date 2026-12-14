package com.nexaai.app

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Spacing scale used everywhere: 4, 8, 12, 16, 24, 32. */
object Sp { val xs = 4.dp; val s = 8.dp; val m = 12.dp; val l = 16.dp; val xl = 24.dp; val xxl = 32.dp }

/** Group heading: sentence case, a thin rule runs to the edge. Not an all-caps label. */
@Composable
fun SectionTitle(text: String) {
  val p = LocalPal.current
  Row(Modifier.fillMaxWidth().padding(start = Sp.xs, top = Sp.xl, bottom = Sp.s), verticalAlignment = Alignment.CenterVertically) {
    Text(text, color = p.muted, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.width(Sp.m))
    Box(Modifier.weight(1f).height(1.dp).background(p.line))
  }
}

/** A round tonal button for the top of a screen. */
@Composable
fun RoundBtn(icon: String, tint: androidx.compose.ui.graphics.Color? = null, onClick: () -> Unit) {
  val p = LocalPal.current
  val tone = if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
  Box(Modifier.size(44.dp).clip(rs(48)).background(lerp(p.bg, tone, 0.08f)).pressable(onClick), contentAlignment = Alignment.Center) { Lucide(icon, tint ?: p.text, 20.dp) }
}

/** Content sits at the bottom of the screen and scrolls when it is taller than the screen. */
@Composable
fun ScrollBottom(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
  BoxWithConstraints(modifier.fillMaxSize()) {
    Column(Modifier.fillMaxWidth().heightIn(min = maxHeight).verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.Bottom, content = content)
  }
}

/** A tonal rounded block that holds rows. Rows inside get corners of (24 - 8) = 16 so the curves stay concentric. */
@Composable
fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
  val p = LocalPal.current
  val tone = if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
  Column(Modifier.fillMaxWidth().clip(rs(24)).background(lerp(p.bg, tone, 0.055f)).animateContentSize(androidx.compose.animation.core.tween(260, easing = NxEase)).padding(Sp.s), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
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
    val tone = if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
    Box(Modifier.size(40.dp).clip(rs(48)).background(lerp(p.bg, tone, 0.09f)), contentAlignment = Alignment.Center) { Lucide(icon, if (danger) DangerRed else p.text, 20.dp) }
    Spacer(Modifier.width(Sp.m))
    Column(Modifier.weight(1f)) {
      Text(title, color = c, style = Type.body)
      if (sub.isNotBlank()) Text(sub, color = p.muted, style = Type.caption, modifier = Modifier.padding(top = 2.dp))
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
  Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(rs(24)).background(lerp(p.bg, if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black, 0.06f)).animateContentSize(androidx.compose.animation.core.tween(200, easing = NxEase)).padding(Sp.m)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Lucide("pencil", p.muted, 16.dp); Spacer(Modifier.width(8.dp))
      Text("Writing " + rn.liveName.takeLast(40), color = p.text, style = Type.secondary, modifier = Modifier.weight(1f))
      Text("${lines.size} lines", color = p.muted, style = Type.caption)
    }
    Spacer(Modifier.height(8.dp))
    Text(shown, color = p.muted, fontSize = 11.sp, lineHeight = 15.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, maxLines = 14)
  }
}

/**
 * The chat title. It appears letter by letter, left to right, in a wave. There are 30 different motions
 * (6 ways to arrive times 5 kinds of wave) and a new one is picked at random each time a title shows up.
 */
@Composable
fun WavyTitle(text: String) {
  val p = LocalPal.current
  val full = text.trim()
  val shown = if (full.length > 30) full.take(29).trimEnd() + "…" else full
  val variant = androidx.compose.runtime.remember(full) { java.util.Random().nextInt(30) }
  val t = androidx.compose.runtime.remember(full) { androidx.compose.animation.core.Animatable(0f) }
  val stagger = 0.045f; val dur = 0.5f
  val total = (shown.length - 1).coerceAtLeast(0) * stagger + dur
  androidx.compose.runtime.LaunchedEffect(full) { t.animateTo(total, androidx.compose.animation.core.tween((total * 1000f).toInt() + 200, easing = androidx.compose.animation.core.LinearEasing)) }
  if (t.value >= total) {
    Text(full, color = p.text, style = Type.title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    return
  }
  val move = variant % 6; val wave = variant / 6
  Row(Modifier.clipToBounds()) {
    shown.forEachIndexed { i, ch ->
      Text(ch.toString(), color = p.text, style = Type.title, maxLines = 1, softWrap = false, modifier = Modifier.graphicsLayer {
        val raw = ((t.value - i * stagger) / dur).coerceIn(0f, 1f)
        val e = 1f - (1f - raw) * (1f - raw) * (1f - raw)
        val rest = 1f - e
        val w = Math.sin((i * 0.9f + raw * 7f).toDouble()).toFloat()
        var a = raw.coerceAtMost(1f) * 1.4f; var tx = 0f; var ty = 0f; var sc = 1f; var rot = 0f
        when (move) {
          0 -> ty = 16.dp.toPx() * rest
          1 -> ty = -16.dp.toPx() * rest
          2 -> tx = -22.dp.toPx() * rest
          3 -> sc = 0.2f + 0.8f * e + 0.18f * Math.sin(raw * Math.PI).toFloat()
          4 -> { rot = -40f * rest; ty = 6.dp.toPx() * rest }
          else -> { a = raw * 1.6f }
        }
        when (wave) {
          0 -> ty += w * 9.dp.toPx() * rest
          1 -> { ty += w * 13.dp.toPx() * rest; tx += w * 4.dp.toPx() * rest }
          2 -> sc *= 1f + w * 0.35f * rest
          3 -> rot += w * 28f * rest
          else -> { sc *= 1f + 0.25f * Math.sin(raw * Math.PI).toFloat() }
        }
        alpha = a.coerceIn(0f, 1f); translationX = tx; translationY = ty; scaleX = sc; scaleY = sc; rotationZ = rot
      })
    }
  }
}


/** A row with a switch that is saved under [key] and read by the rest of the app. */
@Composable
fun ChoiceRow(st: AppState, key: String, def: Boolean, icon: String, title: String, sub: String) {
  val p = LocalPal.current
  ActionRow(icon, title, sub, trailing = { Switch(st.flag(key, def), { st.setFlag(key, it) }, colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = p.onAccent)) })
}

@Composable
fun SwitchRow(on: Boolean, icon: String, title: String, sub: String, onChange: (Boolean) -> Unit) {
  val p = LocalPal.current
  ActionRow(icon, title, sub, trailing = { Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = p.onAccent)) })
}
