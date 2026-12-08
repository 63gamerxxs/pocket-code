package com.nexaai.app

import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class BTab(val id: Int, val web: WebView) { var title by mutableStateOf("New tab"); var url by mutableStateOf(""); var loading by mutableStateOf(false) }

/** One real entry per search or page the AI actually fetched. */
data class BrowseEntry(val time: Long, val kind: String, val target: String, val reason: String)

object Browse {
  val log = mutableStateListOf<BrowseEntry>()
  /** Pages the AI wants shown in a browser tab; the browser window picks these up. */
  val requests = mutableStateListOf<String>()
  /** Set by the home screen so any web view can ask for the browser window to open. */
  var openBrowser: (() -> Unit)? = null
  private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()

  private fun get(url: String): String {
    val r = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36").build()
    http.newCall(r).execute().use { return it.body?.string().orEmpty() }
  }

  private fun clean(h: String): String = h.replace(Regex("(?is)<(script|style|noscript)[^>]*>.*?</\\1>"), " ").replace(Regex("<[^>]+>"), " ")
    .replace("&amp;", "&").replace("&quot;", "\"").replace("&#x27;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace(Regex("\\s+"), " ").trim()

  fun search(q: String, reason: String): String {
    log.add(BrowseEntry(System.currentTimeMillis(), "Search", q, reason))
    val url = "https://html.duckduckgo.com/html/?q=" + java.net.URLEncoder.encode(q, "UTF-8")
    requests.add("https://www.google.com/search?q=" + java.net.URLEncoder.encode(q, "UTF-8"))
    val html = get(url)
    val re = Regex("(?s)<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>.*?class=\"result__snippet\"[^>]*>(.*?)</a>")
    val out = re.findAll(html).take(8).map { m ->
      var link = m.groupValues[1]
      Regex("uddg=([^&]+)").find(link)?.let { link = java.net.URLDecoder.decode(it.groupValues[1], "UTF-8") }
      "${clean(m.groupValues[2])}\n$link\n${clean(m.groupValues[3])}"
    }.toList()
    return if (out.isEmpty()) "No results." else out.joinToString("\n\n")
  }

  fun fetch(url: String, reason: String): String {
    if (!url.startsWith("http://") && !url.startsWith("https://")) return "Only http and https pages can be opened."
    log.add(BrowseEntry(System.currentTimeMillis(), "Visit", url, reason))
    requests.add(url)
    return clean(get(url)).take(7000).ifEmpty { "The page had no readable text." }
  }
}
