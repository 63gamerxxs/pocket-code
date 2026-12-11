package com.nexaai.app

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class Lk(val title: String, val url: String, val host: String)

/** Real links only: pages Nexa searched or opened this turn, plus a background search for what the person asked. Nothing is invented. */
object Links {
  fun from(trace: List<Step>): List<Lk> {
    val out = LinkedHashMap<String, Lk>()
    fun add(title: String, url: String) {
      val u = url.trim().trimEnd('.', ',', ')')
      if (!(u.startsWith("https://") || u.startsWith("http://"))) return
      val host = try { java.net.URI(u).host?.removePrefix("www.") ?: return } catch (e: Exception) { return }
      if (Safety.privateBlock(u) != null) return
      out.putIfAbsent(host + (try { java.net.URI(u).path.orEmpty().trimEnd('/') } catch (e: Exception) { "" }), Lk(title.trim().ifBlank { host }.take(110), u, host))
    }
    trace.forEach { s ->
      when {
        s.kind == "links" || (s.kind == "web" && s.detail.startsWith("Query:")) ->
          s.detail.substringAfter("\n\n", "").split("\n\n").forEach { blk ->
            val ls = blk.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val i = ls.indexOfFirst { it.startsWith("http://") || it.startsWith("https://") }
            if (i >= 1) add(ls[i - 1], ls[i])
          }
        s.kind == "web" && s.detail.startsWith("http") -> add("", s.detail.lineSequence().first())
      }
    }
    return out.values.take(5).toList()
  }
}

@Composable
fun RelatedLinks(trace: List<Step>) {
  val p = LocalPal.current
  val links = remember(trace.size, trace.lastOrNull()?.detail?.length) { Links.from(trace) }
  var shown by remember { mutableStateOf(false) }
  LaunchedEffect(links.isNotEmpty()) { shown = links.isNotEmpty() }
  AnimatedVisibility(shown && links.isNotEmpty(), enter = fadeIn(tween(260)) + expandVertically(tween(300, easing = NxEase)), exit = fadeOut(tween(160)) + shrinkVertically(tween(200))) {
    Column(Modifier.padding(top = 6.dp, bottom = 4.dp)) {
      Text("Related links", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
      Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        links.forEach { l ->
          Column(Modifier.width(230.dp).clip(rs(20)).background(p.surface).pressable { Browse.requests.add(l.url); Browse.openBrowser?.invoke() }.padding(14.dp)) {
            Text(l.host, color = p.muted, fontSize = 12.sp, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Text(l.title, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, lineHeight = 19.sp)
          }
        }
      }
    }
  }
}
