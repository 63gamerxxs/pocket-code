package com.nexaai.app

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val FL_TOKEN_KEY = "freellmapi_dashboard_token"

/** FreeLLMAPI's own website, shown inside the app and already signed in, with the unified API key above it. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun FreeLlmView(st: AppState) {
  val p = LocalPal.current
  val clip = LocalClipboardManager.current
  var key by remember { mutableStateOf<String?>(null) }
  var token by remember { mutableStateOf<String?>(null) }
  var err by remember { mutableStateOf<String?>(null) }
  var show by remember { mutableStateOf(false) }
  var tries by remember { mutableStateOf(0) }
  LaunchedEffect(Engine.state, tries) {
    if (Engine.state != "ready") { err = "The engine is not ready yet. Open Terminal to see progress."; return@LaunchedEffect }
    err = null
    try {
      withContext(Dispatchers.IO) { token = FlApi.sessionToken(st.store); key = FlApi.apiKey(st.store) }
    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { err = e.message ?: "Couldn't reach FreeLLMAPI." }
  }
  Column(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxWidth().padding(12.dp).clip(rs(16)).background(p.surface).border(1.dp, p.line, rs(16)).padding(12.dp)) {
      Text("Your FreeLLMAPI key", color = p.muted, fontSize = 12.sp)
      val k = key
      Text(if (k == null) (err ?: "Loading") else if (show) k else "•".repeat(minOf(k.length, 32)), color = p.text, fontSize = 13.sp, fontFamily = FontFamily.Monospace, maxLines = 2,
        modifier = Modifier.padding(vertical = 8.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (k != null) {
          Chip(if (show) "Hide" else "Show", show) { show = !show }
          Chip("Copy", false) { clip.setText(AnnotatedString(k)); st.notice = "Key copied" }
        } else if (err != null) Chip("Try again", false) { tries++ }
      }
    }
    val t = token
    if (t == null) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text(err ?: "Opening the website", color = p.muted, fontSize = 14.sp) }
    else AndroidView(modifier = Modifier.weight(1f).fillMaxWidth(), factory = { ctx ->
      WebView(ctx).apply {
        settings.javaScriptEnabled = true; settings.domStorageEnabled = true
        settings.allowFileAccess = false; settings.allowContentAccess = false
        setBackgroundColor(0)
        webViewClient = object : WebViewClient() {
          override fun onPageFinished(v: WebView, url: String?) {
            if (url == null || !url.startsWith("http://127.0.0.1:3001")) return
            // Sign the dashboard in with the session Nexa already holds, then reload once.
            val js = "(function(){try{if(localStorage.getItem('$FL_TOKEN_KEY')!==${org.json.JSONObject.quote(t)}){localStorage.setItem('$FL_TOKEN_KEY',${org.json.JSONObject.quote(t)});return 'r'}}catch(e){}return ''})()"
            v.evaluateJavascript(js) { r -> if (r != null && r.contains("r")) v.reload() }
          }
          override fun shouldOverrideUrlLoading(v: WebView, r: android.webkit.WebResourceRequest): Boolean = r.url.host != "127.0.0.1"
        }
        loadUrl("http://127.0.0.1:3001/")
      }
    }, onRelease = { it.destroy() })
  }
}
