package com.nexaai.app

import android.annotation.SuppressLint
import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Print, search and outline for one chat. Everything stays on the phone. */
object ChatTools {
  private var keep: WebView? = null

  private fun plain(t: String) = Safety.redact(t.replace(Regex("\\[\\[(file|img):.+?]]"), "").trim())
  private fun esc(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

  /** Opens the system print dialog (also saves as PDF) for the whole chat. Scripts are off in the page. */
  @SuppressLint("SetJavaScriptEnabled")
  fun print(ctx: Context, c: Chat) {
    try {
      val body = c.msgs.filter { it.text.isNotBlank() }.joinToString("") { m ->
        val who = if (m.role == "user") "You" else "Nexa"
        "<div class='m'><div class='w'>$who</div><div class='t'>" + esc(plain(m.text)).replace("\n", "<br>") + "</div></div>"
      }
      val html = "<html><head><meta charset='utf-8'><style>body{font-family:sans-serif;color:#222;font-size:13pt;line-height:1.5}h1{font-size:18pt}.m{margin:0 0 14px;page-break-inside:avoid}.w{font-size:10pt;color:#777;margin-bottom:2px}</style></head><body><h1>" + esc(c.title) + "</h1>" + body + "</body></html>"
      val wv = WebView(ctx)
      wv.settings.javaScriptEnabled = false
      wv.settings.allowFileAccess = false
      wv.webViewClient = object : WebViewClient() {
        override fun onPageFinished(v: WebView, url: String?) {
          val pm = ctx.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
          pm.print("Nexa " + c.title.take(30), v.createPrintDocumentAdapter("Nexa chat"), PrintAttributes.Builder().build())
          keep = null
        }
      }
      keep = wv
      wv.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
    } catch (e: Exception) { Holder.s?.notice = "Could not open printing" }
  }

  /** Message numbers that contain the text. */
  fun find(c: Chat, q: String): List<Int> = if (q.trim().length < 2) emptyList() else c.msgs.indices.filter { c.msgs[it].text.contains(q.trim(), true) }
}

@Composable
fun ChatSearchBar(q: String, onQ: (String) -> Unit, count: Int, at: Int, onPrev: () -> Unit, onNext: () -> Unit, onClose: () -> Unit) {
  val p = LocalPal.current
  Row(Modifier.fillMaxWidth().padding(horizontal = Sp.l, vertical = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
    AppTextField(q, onQ, Modifier.weight(1f), placeholder = "Search in chat", singleLine = true)
    Spacer(Modifier.width(Sp.s))
    Text(if (q.trim().length < 2) "" else if (count == 0) "None" else "${at + 1}/$count", color = p.muted, fontSize = 13.sp, maxLines = 1)
    AppIconButton(onPrev) { Lucide("chevron-up", p.muted, 20.dp) }
    AppIconButton(onNext) { Lucide("chevron-down", p.muted, 20.dp) }
    AppIconButton(onClose) { Lucide("x", p.muted, 20.dp) }
  }
}

/** The messages of the chat, oldest first. Tap one to jump to it. */
@Composable
fun ChatOutline(c: Chat, onJump: (Int) -> Unit, onDismiss: () -> Unit) {
  val p = LocalPal.current
  val all = c.msgs.withIndex().filter { it.value.text.isNotBlank() }
  AppSheet(onDismiss) {
    Text("Messages", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = Sp.l, vertical = Sp.s))
    if (all.isEmpty()) Text("Nothing to show yet.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = Sp.l, vertical = Sp.s))
    LazyColumn(Modifier.heightIn(max = 460.dp)) {
      var lastDay = ""
      all.forEach { a ->
        val day = if (a.value.at > 0) dayLabel(a.value.at) else ""
        if (day.isNotEmpty() && day != lastDay) { lastDay = day; item(key = "d" + a.index) { Text(day, color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = Sp.l, end = Sp.l, top = Sp.m, bottom = Sp.xs)) } }
        item(key = "m" + a.index) {
          val you = a.value.role == "user"
          Column(Modifier.fillMaxWidth().pressable { onJump(a.index); onDismiss() }.padding(horizontal = Sp.l, vertical = Sp.m)) {
            Text((if (you) "You" else "Nexa") + (if (a.value.at > 0) "  \u00B7  " + timeLabel(a.value.at) else ""), color = if (you) p.text else p.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(a.value.text.replace(Regex("\\[\\[(file|img):.+?]]"), "").replace(Regex("\\s+"), " ").trim().take(160), color = if (you) p.text else p.muted, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }
    Spacer(Modifier.height(Sp.l))
  }
}

private fun dayLabel(at: Long): String {
  val c = java.util.Calendar.getInstance(); val m = java.util.Calendar.getInstance().apply { timeInMillis = at }
  fun same(x: java.util.Calendar, y: java.util.Calendar) = x.get(java.util.Calendar.YEAR) == y.get(java.util.Calendar.YEAR) && x.get(java.util.Calendar.DAY_OF_YEAR) == y.get(java.util.Calendar.DAY_OF_YEAR)
  if (same(c, m)) return "Today"
  c.add(java.util.Calendar.DAY_OF_YEAR, -1); if (same(c, m)) return "Yesterday"
  return java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(at))
}
private fun timeLabel(at: Long): String = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(at))
