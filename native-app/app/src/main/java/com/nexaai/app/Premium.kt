package com.nexaai.app

import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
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

/** Small label above a group of settings. */
@Composable
fun SectionTitle(text: String) {
  val p = LocalPal.current
  Text(text.uppercase(), color = p.muted, style = Type.label, modifier = Modifier.padding(start = Sp.s, top = Sp.l, bottom = Sp.s))
}

/** A tonal rounded block that holds rows. Rows inside get corners of (24 - 8) = 16 so the curves stay concentric. */
@Composable
fun GroupCard(content: @Composable ColumnScope.() -> Unit) {
  val p = LocalPal.current
  val tone = if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
  Column(Modifier.fillMaxWidth().clip(rs(24)).background(lerp(p.bg, tone, 0.06f)).animateContentSize(androidx.compose.animation.core.tween(260, easing = NxEase)).padding(Sp.s), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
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
    Lucide(icon, if (danger) DangerRed else p.muted, 20.dp)
    Spacer(Modifier.width(Sp.m + 2.dp))
    Column(Modifier.weight(1f)) {
      Text(title, color = c, style = Type.body)
      if (sub.isNotBlank()) Text(sub, color = p.muted, style = Type.caption, modifier = Modifier.padding(top = 2.dp))
    }
    if (trailing != null) { Spacer(Modifier.width(Sp.s)); trailing() } else if (onClick != null) Lucide("chevron-right", p.muted, 18.dp)
  }
}
