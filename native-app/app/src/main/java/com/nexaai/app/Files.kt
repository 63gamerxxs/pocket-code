package com.nexaai.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Something to look at: [kind] is html, text, markdown, image, pdf or other. Text is in [text]; files on the phone are read from [uri] or [path]. */
class Doc(val title: String, val kind: String, val text: String?, val uri: Uri?, val path: String? = null, val ext: String = "")

val LocalOpenDoc = compositionLocalOf<(Doc) -> Unit> { {} }

object Docs {
  private const val MAX = 6_000_000
  private val textExt = setOf("txt", "md", "markdown", "json", "js", "mjs", "ts", "tsx", "jsx", "py", "kt", "kts", "java", "c", "h", "cpp", "hpp", "cs", "go", "rs", "rb", "php", "swift", "sh", "bash",
    "css", "scss", "xml", "yml", "yaml", "toml", "ini", "conf", "csv", "tsv", "sql", "gradle", "properties", "log", "env", "svg", "vue", "lua", "dart", "r", "pl", "bat", "ps1", "dockerfile", "gitignore")

  fun fromFile(ctx: Context, f: File): Doc = open(ctx, Uri.fromFile(f)).let { d -> Doc(f.name, d.kind, d.text, d.uri, f.path, d.ext) }

  fun open(ctx: Context, uri: Uri): Doc {
    var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
    if (uri.scheme == "content") ctx.contentResolver.query(uri, null, null, null, null)?.use { c -> if (c.moveToFirst()) { val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (i >= 0) name = c.getString(i) } }
    val ext = name.substringAfterLast('.', "").lowercase()
    val mime = ctx.contentResolver.getType(uri).orEmpty()
    val kind = when {
      mime.startsWith("video/") || mime.startsWith("audio/") || ext in setOf("mp4", "webm", "mkv", "mov", "3gp", "mp3", "wav", "ogg", "m4a", "aac", "flac", "opus") -> "video"
      ext in Viewer3D.ext -> "model3d"
      ext in setOf("html", "htm", "xhtml", "svg") -> "html"
      ext in setOf("md", "markdown") -> "markdown"
      mime.startsWith("image/") && ext != "svg" -> "image"
      ext == "pdf" || mime == "application/pdf" -> "pdf"
      else -> "text"
    }
    if (kind == "image" || kind == "pdf" || kind == "video" || kind == "model3d") return Doc(name, kind, null, uri, ext = ext)
    if (ext in Office.officeExt || ext in Office.archiveExt) Office.summary(ctx, uri, ext, name)?.let { return Doc(name, "markdown", it, null, ext = "md") }
    val bytes = ctx.contentResolver.openInputStream(uri)?.use { i -> val o = java.io.ByteArrayOutputStream(); val b = ByteArray(65536); var t = 0; while (t <= MAX) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); t += n }; o.toByteArray() } ?: ByteArray(0)
    if (bytes.size > MAX) return Doc(name, "other", "This file is larger than 6 MB, which is too big to show here.", null, ext = ext)
    val binary = bytes.take(4096).any { it == 0.toByte() }
    if (binary && ext !in textExt) return Doc(name, "markdown", Office.hex(bytes, name, bytes.size), null, ext = "bin")
    var txt = String(bytes, Charsets.UTF_8)
    if (ext == "json") txt = try { if (txt.trimStart().startsWith("[")) JSONArray(txt).toString(2) else JSONObject(txt).toString(2) } catch (e: Exception) { txt }
    if (ext == "csv" || ext == "tsv") return Doc(name, "markdown", Office.csv(txt, if (ext == "tsv") '\t' else ','), null, ext = "md")
    return Doc(name, kind, txt, null, ext = ext)
  }
}

/** A web page inside the app. With [html] it shows that markup, otherwise [url]. [hosts] limits where links may go. */
@SuppressLint("SetJavaScriptEnabled")
const val DESKTOP_UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

@Composable
fun WebPane(url: String, modifier: Modifier = Modifier, html: String? = null, hosts: Set<String>? = null, token: String? = null) {
  val p = LocalPal.current
  AndroidView(modifier = modifier, factory = { ctx ->
    WebView(ctx).apply {
      setBackgroundColor(if (html != null) android.graphics.Color.WHITE else android.graphics.Color.argb(255, (p.bg.red * 255).toInt(), (p.bg.green * 255).toInt(), (p.bg.blue * 255).toInt()))
      settings.javaScriptEnabled = true
      settings.domStorageEnabled = true
      if (android.os.Build.VERSION.SDK_INT >= 33) settings.isAlgorithmicDarkeningAllowed = false else if (android.os.Build.VERSION.SDK_INT >= 29) { settings.forceDark = android.webkit.WebSettings.FORCE_DARK_OFF }
      settings.setSupportZoom(true); settings.builtInZoomControls = true; settings.displayZoomControls = false
      if (html == null && token != null) { settings.useWideViewPort = true; settings.loadWithOverviewMode = true; settings.userAgentString = DESKTOP_UA }
      settings.allowFileAccess = false
      settings.allowContentAccess = false
      settings.javaScriptCanOpenWindowsAutomatically = true
      settings.setSupportMultipleWindows(true)
      settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
      var injected = token == null
      webChromeClient = object : android.webkit.WebChromeClient() {
        override fun onJsAlert(v: WebView, u: String?, m: String?, r: android.webkit.JsResult): Boolean { android.app.AlertDialog.Builder(v.context).setMessage(m).setPositiveButton("OK") { _, _ -> r.confirm() }.setOnCancelListener { r.cancel() }.show(); return true }
        override fun onJsConfirm(v: WebView, u: String?, m: String?, r: android.webkit.JsResult): Boolean { android.app.AlertDialog.Builder(v.context).setMessage(m).setPositiveButton("OK") { _, _ -> r.confirm() }.setNegativeButton("Cancel") { _, _ -> r.cancel() }.setOnCancelListener { r.cancel() }.show(); return true }
        override fun onCreateWindow(v: WebView, d: Boolean, u: Boolean, msg: android.os.Message): Boolean {
          val t = WebView(v.context)
          t.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(w: WebView, r: android.webkit.WebResourceRequest): Boolean { Browse.requests.add(r.url.toString()); Browse.openBrowser?.invoke(); w.post { w.destroy() }; return true }
          }
          (msg.obj as WebView.WebViewTransport).webView = t; msg.sendToTarget(); return true
        }
      }
      webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(v: WebView, r: android.webkit.WebResourceRequest): Boolean {
          val sc = r.url.scheme ?: return false
          if (sc == "mailto" || sc == "tel") { try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, r.url).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }; return true }
          if (sc != "http" && sc != "https") return false
          val h = r.url.host ?: return false
          if (html != null && h != "preview.local") { Browse.requests.add(r.url.toString()); Browse.openBrowser?.invoke(); return true }
          if (hosts != null && h !in hosts) { Browse.requests.add(r.url.toString()); Browse.openBrowser?.invoke(); return true }
          return false
        }
        override fun onPageFinished(v: WebView, u: String?) {
          if (!injected && token != null) {
            injected = true
            v.evaluateJavascript("localStorage.setItem('freellmapi_dashboard_token', ${JSONObject.quote(token)});", null)
            v.reload()
          }
        }
      }
      if (html != null) {
        val page = if (html.contains("viewport", true)) html else "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" + html
        var loaded = false
        addOnLayoutChangeListener { _, _, t, _, b, _, _, _, _ -> if (!loaded && b - t > 0) { loaded = true; loadDataWithBaseURL("https://preview.local/", page, "text/html", "utf-8", null) } }
      } else loadUrl(url)
    }
  }, onRelease = { it.destroy() })
}

@Composable
fun DocViewer(doc: Doc) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  var tab by remember(doc) { mutableStateOf(0) }
  Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      if (doc.kind == "html" || doc.kind == "markdown") { Chip("Preview", tab == 0) { tab = 0 }; Chip("Code", tab == 1) { tab = 1 } }
      Spacer(Modifier.weight(1f))
      DocActions(doc)
    }
    when {
      doc.kind == "html" && tab == 0 -> WebPane("", Modifier.fillMaxSize(), html = doc.text ?: "")
      doc.kind == "markdown" && tab == 0 -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        MdText(doc.text ?: "")
        if (doc.ext == "bin") {
          Spacer(Modifier.height(16.dp))
          Text("Ask Nexa to identify it", color = p.onAccent, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(rs(40)).background(p.accent).pressable {
            Holder.s?.let { a -> a.send("What is this file, and how do I open it? " + doc.title + "\n\n" + (doc.text ?: "").take(1500) + "\n\nResearch the extension on the web if you do not know it, then try to open it.") }
          }.padding(horizontal = 18.dp, vertical = 12.dp))
        }
      }
      doc.kind == "image" -> {
        val bmp by produceState<Bitmap?>(null, doc) { value = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(doc.uri!!)?.use { BitmapFactory.decodeStream(it) } } }
        bmp?.let { Image(it.asImageBitmap(), doc.title, Modifier.fillMaxSize().padding(8.dp), contentScale = ContentScale.Fit) }
      }
      doc.kind == "pdf" -> PdfPages(ctx, doc.uri!!)
      doc.kind == "model3d" -> {
        val page by produceState<String?>(null, doc) { value = withContext(Dispatchers.IO) { try { val b = ctx.contentResolver.openInputStream(doc.uri!!)?.use { it.readBytes() }; if (b == null) "<body style='background:#0b0b0e;color:#8d8d99;font-family:sans-serif;padding:20px'>Couldn't read this file." else if (b.size > 15_000_000) "<body style='background:#0b0b0e;color:#8d8d99;font-family:sans-serif;padding:20px'>This model is larger than 15 MB, which is too big to show here." else Viewer3D.page(android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP), doc.ext) } catch (e: Exception) { "<body>Couldn't open this model." } } }
        page?.let { WebPane("", Modifier.fillMaxSize(), html = it) } ?: Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator(color = p.accent, strokeWidth = 2.dp, modifier = Modifier.size(28.dp)) }
      }
      doc.kind == "video" -> AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
        android.widget.VideoView(c).apply {
          val mc = android.widget.MediaController(c); mc.setAnchorView(this); setMediaController(mc)
          setVideoURI(doc.uri); setOnPreparedListener { it.isLooping = false; start() }
        }
      }, onRelease = { it.stopPlayback() })
      doc.kind == "other" -> Text(doc.text ?: "", color = p.muted, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(20.dp))
      else -> {
        val ext = if (doc.kind == "html") "html" else doc.ext
        val code = doc.text ?: ""
        val shown = remember(code, ext, p.dark) { if (code.length > 200_000) AnnotatedString(code) else highlightCode(code, ext, p.dark) }
        val clipM = androidx.compose.ui.platform.LocalClipboardManager.current
        var copied by remember(doc) { mutableStateOf(false) }
        Box(Modifier.fillMaxSize()) {
          Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            val count = remember(code) { code.count { it == '\n' } + 1 }
            val nums = remember(count) { (1..count.coerceAtMost(50_000)).joinToString("\n") }
            Row(Modifier.padding(top = 16.dp, bottom = 16.dp)) {
              Text(nums, color = p.muted.copy(alpha = 0.7f), fontSize = 13.sp, lineHeight = 19.sp, fontFamily = FontFamily.Monospace, textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp).widthIn(min = 20.dp))
              androidx.compose.foundation.text.selection.SelectionContainer {
                Text(shown, color = p.text, fontSize = 13.sp, lineHeight = 19.sp, fontFamily = FontFamily.Monospace, softWrap = false,
                  modifier = Modifier.horizontalScroll(rememberScrollState()).padding(end = 64.dp))
              }
            }
          }
          Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(44.dp).clip(rs(40)).background(androidx.compose.ui.graphics.lerp(p.bg, if (p.dark) Color.White else Color.Black, 0.16f)).pressable { clipM.setText(AnnotatedString(code)); copied = true }, contentAlignment = Alignment.Center) {
            Lucide(if (copied) "check" else "copy", p.text, 20.dp)
          }
        }
      }
    }
  }
}

@Composable
private fun PdfPages(ctx: Context, uri: Uri) {
  val pages by produceState<List<Bitmap>>(emptyList(), uri) {
    value = withContext(Dispatchers.IO) {
      val out = ArrayList<Bitmap>()
      try {
        val f = File(ctx.cacheDir, "view.pdf"); ctx.contentResolver.openInputStream(uri)?.use { i -> f.outputStream().use { i.copyTo(it) } }
        PdfRenderer(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)).use { r ->
          for (i in 0 until minOf(r.pageCount, 40)) r.openPage(i).use { pg ->
            val w = 1080; val h = (w.toFloat() * pg.height / pg.width).toInt()
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); b.eraseColor(android.graphics.Color.WHITE)
            pg.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); out.add(b)
          }
        }
      } catch (e: Exception) { }
      out
    }
  }
  LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(8.dp)) {
    items(pages) { b -> Image(b.asImageBitmap(), null, Modifier.fillMaxWidth().clip(rs(8)), contentScale = ContentScale.FillWidth) }
  }
}


/** Copy, download and share for whatever is open in the preview. */
@Composable
fun DocActions(doc: Doc) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val clip = androidx.compose.ui.platform.LocalClipboardManager.current
  val st = Holder.s
  val ext = when (doc.kind) { "html" -> "html"; "markdown" -> "md"; "image" -> "jpg"; "pdf" -> "pdf"; "video" -> "mp4"; else -> "txt" }
  val mime = when (doc.kind) { "html" -> "text/html"; "markdown" -> "text/markdown"; "image" -> "image/jpeg"; "pdf" -> "application/pdf"; "video" -> "video/mp4"; else -> "text/plain" }
  val name = (doc.title.ifBlank { "nexa-file" }).let { if (it.contains('.')) it else "$it.$ext" }.replace(Regex("[^A-Za-z0-9._ -]"), "_")
  fun bytes(): ByteArray? = try { if (doc.text != null) doc.text!!.toByteArray() else doc.uri?.let { u -> ctx.contentResolver.openInputStream(u)?.use { it.readBytes() } } } catch (e: Exception) { null }
  if (doc.text != null) Box(Modifier.size(44.dp).clip(rs(40)).pressable { clip.setText(androidx.compose.ui.text.AnnotatedString(doc.text!!)); st?.notice = "Copied" }, contentAlignment = Alignment.Center) { Lucide("copy", p.text, 21.dp) }
  Box(Modifier.size(44.dp).clip(rs(40)).pressable {
    val b = bytes()
    if (b == null) st?.notice = "Nothing to download" else if (android.os.Build.VERSION.SDK_INT < 29) st?.notice = "Saving needs Android 10 or newer. Use Share instead." else try {
      val v = android.content.ContentValues().apply { put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name); put(android.provider.MediaStore.Downloads.MIME_TYPE, mime); put(android.provider.MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/Nexa") }
      val u = ctx.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)
      if (u == null) st?.notice = "Couldn't save the file" else { ctx.contentResolver.openOutputStream(u)?.use { it.write(b) }; st?.notice = "Saved to Downloads/Nexa" }
    } catch (e: Exception) { st?.notice = "Couldn't save the file" }
  }, contentAlignment = Alignment.Center) { Lucide("download", p.text, 21.dp) }
  Box(Modifier.size(44.dp).clip(rs(40)).pressable {
    try {
      val i = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        if (doc.text != null) { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, doc.text) }
        else { type = mime; putExtra(android.content.Intent.EXTRA_STREAM, doc.uri); addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
      }
      ctx.startActivity(android.content.Intent.createChooser(i, "Share").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) { st?.notice = "Couldn't share this" }
  }, contentAlignment = Alignment.Center) { Lucide("share", p.text, 21.dp) }
}
