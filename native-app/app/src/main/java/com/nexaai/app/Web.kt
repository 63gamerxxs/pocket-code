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

  private val main = android.os.Handler(android.os.Looper.getMainLooper())
  private fun show(url: String) { main.post { requests.add(url); openBrowser?.invoke() } }
  private fun note(kind: String, target: String, reason: String) { val e = BrowseEntry(System.currentTimeMillis(), kind, target, reason); main.post { log.add(e) } }

  /** Search results without opening a tab: (title, link, snippet). */
  fun webResults(q: String): List<Triple<String, String, String>> = try {
    val html = get("https://html.duckduckgo.com/html/?q=" + java.net.URLEncoder.encode(q, "UTF-8"))
    Regex("(?s)<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>.*?class=\"result__snippet\"[^>]*>(.*?)</a>").findAll(html).take(10).map { m ->
      var link = m.groupValues[1]; Regex("uddg=([^&]+)").find(link)?.let { link = java.net.URLDecoder.decode(it.groupValues[1], "UTF-8") }
      Triple(clean(m.groupValues[2]), link, clean(m.groupValues[3]))
    }.toList()
  } catch (e: Exception) { emptyList() }

  fun search(q: String, reason: String): String {
    note("Search", q, reason)
    val url = "https://html.duckduckgo.com/html/?q=" + java.net.URLEncoder.encode(q, "UTF-8")
    show("https://duckduckgo.com/?q=" + java.net.URLEncoder.encode(q, "UTF-8"))
    val html = get(url)
    val re = Regex("(?s)<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>.*?class=\"result__snippet\"[^>]*>(.*?)</a>")
    val out = re.findAll(html).take(8).map { m ->
      var link = m.groupValues[1]
      Regex("uddg=([^&]+)").find(link)?.let { link = java.net.URLDecoder.decode(it.groupValues[1], "UTF-8") }
      "${clean(m.groupValues[2])}\n$link\n${clean(m.groupValues[3])}"
    }.toList()
    return if (out.isEmpty()) "No results." else out.joinToString("\n\n") + "\n\nOpen a result with web_fetch. Every link is checked with VirusTotal first; if one is blocked, choose a different result."
  }

  fun fetch(url: String, reason: String): String {
    if (!url.startsWith("http://") && !url.startsWith("https://")) return "Only http and https pages can be opened."
    Safety.check(url)?.let { note("Blocked", url, it); return "Blocked: $it" }
    note("Visit", url, reason)
    show(url)
    return clean(get(url)).take(7000).ifEmpty { "The page had no readable text." }
  }
}


/** Checks a link with VirusTotal before Nexa opens it. */
object Safety {
  var key = ""
  var on = true
  private val trusted = setOf("duckduckgo.com", "html.duckduckgo.com", "www.google.com", "google.com")
  private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()

  private fun vt(method: String, path: String, form: String? = null): Pair<Int, String> {
    val b = Request.Builder().url("https://www.virustotal.com/api/v3$path").header("x-apikey", key).header("accept", "application/json")
    if (form != null) b.post(okhttp3.FormBody.Builder().add("url", form).build()) else b.get()
    http.newCall(b.build()).execute().use { return it.code to (it.body?.string() ?: "") }
  }

  /** Null if the link looks safe, otherwise a reason to give up on it. */
  fun check(url: String): String? {
    if (!on) return null
    val host = try { java.net.URI(url).host } catch (e: Exception) { null } ?: return "That isn't a valid address."
    if (host in trusted) return null
    if (key.isBlank()) return "Links can't be checked because there is no VirusTotal key. Add one in Tools, Link safety, or turn the check off."
    return try {
      val id = android.util.Base64.encodeToString(url.toByteArray(), android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
      var (c, b) = vt("GET", "/urls/$id")
      var stats: org.json.JSONObject? = null
      if (c == 200) stats = org.json.JSONObject(b).getJSONObject("data").getJSONObject("attributes").optJSONObject("last_analysis_stats")
      if (stats == null || c == 404) {
        val (pc, pb) = vt("POST", "/urls", url)
        if (pc != 200) return "VirusTotal couldn't scan this link ($pc)."
        val aid = org.json.JSONObject(pb).getJSONObject("data").getString("id")
        for (i in 0 until 8) {
          Thread.sleep(4000)
          val (ac, ab) = vt("GET", "/analyses/$aid")
          if (ac != 200) continue
          val at = org.json.JSONObject(ab).getJSONObject("data").getJSONObject("attributes")
          if (at.optString("status") == "completed") { stats = at.optJSONObject("stats"); break }
        }
      } else if (c == 429) return "VirusTotal's rate limit was reached. Try again in a minute."
      else if (c != 200) return "VirusTotal couldn't check this link ($c)."
      if (stats == null) return "VirusTotal hadn't finished scanning this link."
      val bad = stats.optInt("malicious"); val sus = stats.optInt("suspicious")
      if (bad > 0 || sus >= 2) "VirusTotal flagged this link: $bad engines say malicious, $sus suspicious." else null
    } catch (e: Exception) { "VirusTotal couldn't be reached." }
  }
}
