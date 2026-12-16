package com.nexaai.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Asks before any link takes the person to a website or another app. */
@Composable
fun LinkDialog(st: AppState) {
  val p = LocalPal.current
  val url = st.linkAsk ?: return
  val web = url.startsWith("http://") || url.startsWith("https://")
  val host = st.hostOf(url)
  var always by remember(url) { mutableStateOf(false) }
  val warns = buildList {
    if (!web) add("This opens another app on your phone (" + url.substringBefore(':') + ").")
    if (url.startsWith("http://")) add("Not encrypted. Others on the network can read it.")
    if (Regex("^[0-9.]+$|^\\[").containsMatchIn(host)) add("The address is a bare number, not a name.")
    if (host.split('.').any { it.startsWith("xn--") }) add("The name uses look-alike characters.")
  }
  androidx.compose.ui.window.Dialog({ st.linkAsk = null }) {
    Column(Modifier.clip(rs(24)).background(p.surface).border(1.dp, p.line, rs(24)).padding(22.dp).verticalScroll(rememberScrollState())) {
      Text("Leave Nexa?", color = p.muted, fontSize = 13.sp)
      Spacer(Modifier.height(Sp.xs))
      Text(if (web && host.isNotEmpty()) host else "Open link", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
      Spacer(Modifier.height(Sp.s))
      Text(url.take(300), color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
      warns.forEach { w -> Spacer(Modifier.height(Sp.s)); Text(w, color = p.text, fontSize = 13.5.sp, lineHeight = 19.sp) }
      Spacer(Modifier.height(Sp.l))
      if (web && host.isNotEmpty()) {
        Row(Modifier.fillMaxWidth().clip(rs(16)).pressable { always = !always }.padding(vertical = Sp.s), verticalAlignment = Alignment.CenterVertically) {
          Lucide(if (always) "check" else "square", if (always) p.accent else p.muted, 20.dp)
          Spacer(Modifier.width(Sp.s))
          Text("Always open $host in Nexa", color = p.text, fontSize = 14.sp)
        }
        Spacer(Modifier.height(Sp.s))
        Text("Open in Nexa", color = p.onAccent, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().clip(rs(40)).background(p.accent).pressable { if (always) st.setFlag("trust:$host", true); st.openLinkIn(url) }.padding(vertical = Sp.m))
        Spacer(Modifier.height(Sp.s))
      }
      Text(if (web) "Open in browser" else "Open", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().clip(rs(40)).background(p.text.copy(alpha = 0.08f)).pressable { st.openLinkOut(url) }.padding(vertical = Sp.m))
      Spacer(Modifier.height(Sp.s))
      Text("Cancel", color = p.muted, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().clip(rs(40)).pressable { st.linkAsk = null }.padding(vertical = Sp.m))
    }
  }
}
