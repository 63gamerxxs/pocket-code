package com.nexaai.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL

/** Checks on the phone itself that the parts Nexa depends on really work. Each line says what was tried and what happened. */
object SelfCheck {
  private fun code(url: String, method: String, body: String? = null): Int = try {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 4000; c.readTimeout = 6000; c.requestMethod = method
    if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toByteArray()) } }
    val r = c.responseCode; c.disconnect(); r
  } catch (e: Exception) { -1 }

  suspend fun run(st: AppState, say: (String) -> Unit) = withContext(Dispatchers.IO) {
    say("Engine: ${Engine.state}. ${Engine.message}")
    val models = code("http://127.0.0.1:3001/v1/models", "GET")
    say(if (models == -1) "FAIL engine port 3001 does not answer" else "OK engine answers on port 3001 (HTTP $models)")
    try { val ps = FlApi.providers(st.store); val withKeys = ps.count { it.keyCount > 0 || it.keyless }; say(if (withKeys > 0) "OK $withKeys provider(s) can answer" else "FAIL no provider has a key. Add one in Settings > Models") } catch (e: Exception) { say("FAIL provider list: " + (e.message ?: "error").take(80)) }
    val img = code("http://127.0.0.1:3001/v1/images/generations", "POST", "{}")
    say(if (img == 404) "NO engine has no image endpoint. make_media will use the internet or SVG" else if (img == -1) "FAIL image endpoint unreachable" else "OK image endpoint exists (HTTP $img)")
    val vid = code("http://127.0.0.1:3001/v1/videos/generations", "POST", "{}")
    say(if (vid == 404) "NO engine has no video endpoint" else if (vid == -1) "FAIL video endpoint unreachable" else "OK video endpoint exists (HTTP $vid)")
    try {
      val r = synchronized(Work) { Work.useProject(""); Work.call("files_write", org.json.JSONObject().put("path", "selfcheck/test.txt").put("content", "nexa self-check")) + " | " + Work.call("files_read", org.json.JSONObject().put("path", "selfcheck/test.txt")) }
      say(if (r.contains("nexa self-check")) "OK workspace writes and reads files" else "FAIL workspace: " + r.take(100))
    } catch (e: Exception) { say("FAIL workspace: " + (e.message ?: "error").take(80)) }
    val web = try { Gh.get("https://example.com", "text/html") } catch (e: Exception) { null }
    say(if (web != null && web.contains("Example", true)) "OK internet reachable" else "FAIL internet not reachable from the app")
    val pv = withTimeoutOrNull(25000) {
      try { synchronized(Work) { Work.useProject(""); Work.call("files_write", org.json.JSONObject().put("path", "selfcheck/page.html").put("content", "<html><body><h1>Nexa</h1></body></html>")); Work.call("preview_page", org.json.JSONObject().put("path", "selfcheck/page.html")) } } catch (e: Exception) { "error " + e.message }
    }
    say(if (pv == null) "FAIL page preview timed out" else if (pv.contains("Screenshot saved")) "OK page preview and screenshot work" else "FAIL page preview: " + pv.take(100))
    say("Done. Nothing here is sent anywhere.")
  }
}
