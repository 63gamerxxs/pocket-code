package com.nexaai.app

import androidx.compose.ui.text.withStyle
import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/** Shows the right content for a window the person opened. */
@Composable
fun WinContent(st: AppState, w: Win) {
  when (w.kind) {
    "browser" -> BrowserPane()
    "shell" -> ShellScreen(st)
    "code" -> key(Work.root.path) { WorkspaceWindow(st, false) }
    "gws" -> WorkspaceWindow(st, true)
    "work" -> WorkPane(st)
    "doc" -> DocViewer(w.doc!!)
  }
}

// ---------------------------------------------------------------- shell

private val PKG = setOf("pkg", "apt", "apt-get", "pip", "pip3", "npm", "npx", "yarn", "brew", "dnf", "yum", "apk")

@Composable
fun ShellScreen(st: AppState) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val scope = rememberCoroutineScope()
  var cwd by remember { mutableStateOf(Work.root) }
  val out = remember { mutableStateListOf("Nexa shell. Type help for commands, or nexa help to download skills and plugins.") }
  var input by remember { mutableStateOf("") }
  var running by remember { mutableStateOf(false) }
  val list = rememberLazyListState()
  LaunchedEffect(out.size) { if (out.isNotEmpty()) list.scrollToItem(out.lastIndex) }
  val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp, color = p.text)

  fun say(s: String) { out.add(s) }
  fun builtin(line: String): Boolean {
    val a = line.trim().split(Regex("\\s+"))
    when (a[0]) {
      "help" -> { say("Phone commands run as in a normal shell: ls, cat, grep, sed, cp, mv, mkdir, rm, echo.\nNexa commands:\n  nexa skill add owner/repo [folder]   install skills or a plugin\n  nexa mcp add <url> [name]            add a connector\n  nexa skill list | nexa mcp list\n  open <file>    view a file in a window\n  edit <file>    open it in the code editor\n  clear"); return true }
      "clear" -> { out.clear(); return true }
      "cd" -> { val t = Work.resolve(a.getOrElse(1) { "/" }, cwd); if (t != null && t.isDirectory) cwd = t else say("No such folder in the workspace"); return true }
      "open" -> { val f = a.getOrNull(1)?.let { Work.resolve(it, cwd) }; if (f != null && f.isFile) st.view(Docs.fromFile(ctx, f)) else say("No such file"); return true }
      "edit" -> { val f = a.getOrNull(1)?.let { Work.resolve(it, cwd) }; if (f != null) { st.codeTarget = Work.rel(f); st.openWin(Win("code", "code", "Code", "code")) } else say("No such file"); return true }
      "nexa" -> { running = true; scope.launch(Dispatchers.IO) { NexaCli.run(line) { say(it) }; running = false }; return true }
    }
    if (NexaCli.matches(line)) { running = true; scope.launch(Dispatchers.IO) { NexaCli.run(line) { say(it) }; running = false }; return true }
    if (a[0] in PKG) { say("${a[0]} isn't available here. Nexa can't install programs the way a PC or Termux does. To add things, use:\n  nexa skill add owner/repo\n  nexa mcp add <url>\nThey are saved in the app too."); return true }
    return false
  }

  fun exec() {
    val line = input.trim(); input = ""
    if (line.isEmpty() || running) return
    say("${Work.rel(cwd)} $ $line")
    if (builtin(line)) return
    running = true
    scope.launch(Dispatchers.IO) {
      try { val c = Work.run(line, cwd) { say(it) }; if (c == -1) say("(stopped after 120 seconds)") } catch (e: Exception) { say("Couldn't run that: ${e.message}") }
      running = false
    }
  }

  Column(Modifier.fillMaxSize().imePadding()) {
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
      items(out.size) { i -> Text(shellColor(out[i], p), style = mono) }
    }
    Row(Modifier.fillMaxWidth().padding(Sp.s).clip(rs(20)).background(p.surface).border(1.dp, p.line, rs(20)).padding(start = Sp.m, end = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
      Text(Work.rel(cwd) + " $", style = mono.copy(color = androidx.compose.ui.graphics.Color(0xFF22C3E6)))
      Spacer(Modifier.width(Sp.s))
      BasicTextField(input, { input = it }, Modifier.weight(1f).padding(vertical = Sp.m), textStyle = mono, cursorBrush = SolidColor(p.accent), singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, autoCorrect = false, capitalization = KeyboardCapitalization.None), keyboardActions = KeyboardActions(onSend = { exec() }))
      AppIconButton({ exec() }) { Lucide("arrow-up", if (running) p.muted else p.text, 20.dp) }
    }
  }
}

// ---------------------------------------------------------------- code editor with file explorer

@Composable
fun CodeWindow(st: AppState) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val tabs = remember { mutableStateListOf<File>() }
  var active by remember { mutableStateOf<File?>(null) }
  var tree by remember { mutableStateOf(true) }
  val expanded = remember { mutableStateListOf<String>() }
  var version by remember { mutableStateOf(0) }
  var dirTarget by remember { mutableStateOf(Work.root) }
  var creating by remember { mutableStateOf<Boolean?>(null) } // true = folder
  var newName by remember { mutableStateOf("") }

  fun openFile(f: File) { if (tabs.none { it.path == f.path }) tabs.add(f); active = f }
  LaunchedEffect(st.codeTarget) { st.codeTarget?.let { t -> Work.resolve(t)?.let { f -> if (f.isFile) openFile(f) }; st.codeTarget = null } }

  fun flat(dir: File, depth: Int, acc: MutableList<Pair<File, Int>>) {
    Work.list(dir).forEach { f -> acc.add(f to depth); if (f.isDirectory && f.path in expanded) flat(f, depth + 1, acc) }
  }
  val rows = remember(version, expanded.toList()) { ArrayList<Pair<File, Int>>().also { flat(Work.root, 0, it) } }

  Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
      AppIconButton({ tree = !tree }) { Lucide("panel-left", if (tree) p.accent else p.text, 22.dp) }
      Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        tabs.toList().forEach { f ->
          val sel = f.path == active?.path
          Row(Modifier.clip(rs(40)).background(if (sel) p.surface else Color.Transparent).pressable { active = f }.padding(start = Sp.m, end = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(f.name, color = if (sel) p.text else p.muted, fontSize = 14.sp, maxLines = 1)
            AppIconButton({ val i = tabs.indexOf(f); tabs.remove(f); if (active?.path == f.path) active = tabs.getOrNull((i - 1).coerceAtLeast(0)) }, Modifier.size(32.dp)) { Lucide("x", p.muted, 14.dp) }
          }
        }
      }
    }
    Row(Modifier.weight(1f)) {
      AnimatedVisibility(tree, enter = expandHorizontally(spring(0.8f, 360f)) + fadeIn(), exit = shrinkHorizontally(tween(220, easing = NxEase)) + fadeOut()) {
        Column(Modifier.width(176.dp).fillMaxHeight().padding(start = Sp.xs).clip(rs(16)).background(p.surface).border(1.dp, p.line, rs(16))) {
          Row(Modifier.fillMaxWidth().padding(horizontal = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
            Text("Project", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.muted, fontSize = 12.sp, modifier = Modifier.weight(1f).padding(start = Sp.s))
            AppIconButton({ creating = false; newName = "" }, Modifier.size(34.dp)) { Lucide("file-plus", p.text, 18.dp) }
            AppIconButton({ creating = true; newName = "" }, Modifier.size(34.dp)) { Lucide("folder-plus", p.text, 18.dp) }
            AppIconButton({ version++ }, Modifier.size(34.dp)) { Lucide("refresh-cw", p.text, 16.dp) }
          }
          if (rows.isEmpty()) Text("Empty. Ask Nexa in code mode, or add a file with the buttons above.", color = p.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(Sp.m))
          LazyColumn(Modifier.fillMaxSize()) {
            items(rows, key = { it.first.path }) { (f, depth) ->
              Row(Modifier.fillMaxWidth().animateItem().pointerInput(f.path) { detectTapGestures(onTap = { if (f.isDirectory) { dirTarget = f; if (f.path in expanded) expanded.remove(f.path) else expanded.add(f.path) } else openFile(f) },
                onLongPress = { st.confirm("Delete ${f.name}?", "It will be removed from the project folder.", "Delete") { f.deleteRecursively(); tabs.removeAll { it.path.startsWith(f.path) }; if (active?.path?.startsWith(f.path) == true) active = tabs.firstOrNull(); version++ } }) }
                .background(if (f.path == active?.path) p.text.copy(alpha = 0.07f) else Color.Transparent).padding(start = (10 + depth * 14).dp, top = 9.dp, bottom = 9.dp, end = Sp.s), verticalAlignment = Alignment.CenterVertically) {
                Lucide(if (f.isDirectory) (if (f.path in expanded) "chevron-down" else "chevron-right") else "file", p.muted, 15.dp); Spacer(Modifier.width(Sp.s))
                Text(f.name, color = p.text, fontSize = 14.sp, maxLines = 1)
              }
            }
          }
        }
      }
      Box(Modifier.weight(1f).fillMaxHeight()) {
        val f = active
        if (f == null) Text("Open a file from the project list. Press and hold a file to delete it.", color = p.muted, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(Sp.l))
        else key(f.path) { Editor(ctx, f) }
      }
    }
  }
  creating?.let { isDir ->
    AppDialog(onDismissRequest = { creating = null }, title = { Text(if (isDir) "New folder" else "New file") }, text = { Field("Name", newName) { newName = it } },
      confirmButton = { AppTextButton({
        val base = if (dirTarget.isDirectory) dirTarget else Work.root
        val t = Work.resolve(newName.trim(), base)
        if (t != null && newName.isNotBlank()) { if (isDir) t.mkdirs() else { t.parentFile?.mkdirs(); t.createNewFile(); openFile(t) }; if (base.path !in expanded) expanded.add(base.path); version++ } else st.notice = "That name isn't allowed"
        creating = null
      }) { Text("Create") } }, dismissButton = { AppTextButton({ creating = null }) { Text("Cancel") } })
  }
}

@Composable
fun Editor(ctx: android.content.Context, f: File) {
  val p = LocalPal.current
  val ext = f.extension.lowercase()
  val big = f.length() > 200_000
  val binary = remember(f.path) { !big && f.inputStream().use { i -> val b = ByteArray(2048); val n = i.read(b).coerceAtLeast(0); b.take(n).any { it == 0.toByte() } } }
  if (big || binary) { DocViewer(remember(f.path) { Docs.fromFile(ctx, f) }); return }
  var tf by remember { mutableStateOf(TextFieldValue(Work.read(f))) }
  var saved by remember { mutableStateOf(true) }
  var first by remember { mutableStateOf(true) }
  LaunchedEffect(tf.text) {
    if (first) { first = false; return@LaunchedEffect }
    saved = false; delay(700)
    kotlinx.coroutines.withContext(Dispatchers.IO) { f.writeText(tf.text) }; saved = true
  }
  val dark = p.dark
  val vt = remember(ext, dark) { VisualTransformation { t -> TransformedText(highlightCode(t.text, ext, dark), OffsetMapping.Identity) } }
  Box(Modifier.fillMaxSize()) {
    BasicTextField(tf, { tf = it }, Modifier.fillMaxSize().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(Sp.l),
      textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 20.sp, color = p.text), cursorBrush = SolidColor(p.accent), visualTransformation = vt,
      keyboardOptions = KeyboardOptions(autoCorrect = false, capitalization = KeyboardCapitalization.None))
    Text(if (saved) "Saved" else "Saving", color = p.muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(Sp.m))
  }
}

// ---------------------------------------------------------------- browser

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserPane() {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val tabs = remember { mutableStateListOf<BTab>() }
  var active by remember { mutableStateOf(0) }
  var nextId by remember { mutableStateOf(1) }
  var address by remember { mutableStateOf("") }
  var showLog by remember { mutableStateOf(false) }
  var menu by remember { mutableStateOf(false) }
  var panel by remember { mutableStateOf("") }
  var finding by remember { mutableStateOf(false) }
  var findQ by remember { mutableStateOf("") }
  var mark by remember { mutableStateOf(0) }
  val desktop = remember { mutableStateListOf<Int>() }
  var zoom by remember { mutableStateOf(100) }
  fun urlFor(t: String): String { val s = t.trim(); return if (s.startsWith("http://") || s.startsWith("https://")) s else if (s.contains('.') && !s.contains(' ')) "https://$s" else SiteBlock.safeSearch("https://www.google.com/search?q=" + java.net.URLEncoder.encode(s, "UTF-8")) }
  fun newTab(url: String): BTab {
    val tab = BTab(nextId++, WebView(ctx).also { w ->
      w.settings.javaScriptEnabled = true; w.settings.domStorageEnabled = true; if (android.os.Build.VERSION.SDK_INT >= 33) w.settings.isAlgorithmicDarkeningAllowed = false else if (android.os.Build.VERSION.SDK_INT >= 29) { w.settings.forceDark = android.webkit.WebSettings.FORCE_DARK_OFF }; w.setDownloadListener { u, ua, cd, mime, _ -> Holder.s?.download(u, ua, cd, mime) }; w.settings.allowFileAccess = false; w.settings.allowContentAccess = false; w.settings.allowFileAccessFromFileURLs = false; w.settings.allowUniversalAccessFromFileURLs = false; w.settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW; w.settings.setSupportMultipleWindows(false); w.settings.setGeolocationEnabled(false); if (android.os.Build.VERSION.SDK_INT >= 26) w.settings.safeBrowsingEnabled = true
    })
    tab.web.webViewClient = object : WebViewClient() {
      override fun shouldInterceptRequest(v: WebView, r: android.webkit.WebResourceRequest): android.webkit.WebResourceResponse? {
        val u = r.url.toString()
        if (r.url.scheme != "http" && r.url.scheme != "https") return null
        val why = if (r.isForMainFrame) SiteBlock.check(u) else SiteBlock.local(u)
        return if (why != null) { if (r.isForMainFrame) SiteBlock.page(why) else android.webkit.WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), "".byteInputStream()) } else null
      }
      override fun onReceivedSslError(v: WebView, h: android.webkit.SslErrorHandler, e: android.net.http.SslError) { h.cancel() }
      override fun onPageStarted(v: WebView, u: String?, f: android.graphics.Bitmap?) { tab.loading = true; u?.let { tab.url = it } }
      override fun onPageFinished(v: WebView, u: String?) { tab.loading = false; u?.let { tab.url = it }; tab.title = v.title?.takeIf { it.isNotBlank() } ?: (u ?: "Tab"); BrowserData.visit(ctx, tab.title, tab.url) }
      override fun shouldOverrideUrlLoading(v: WebView, r: android.webkit.WebResourceRequest): Boolean {
        if (r.url.scheme != "http" && r.url.scheme != "https") return true
        val s = Holder.s
        val newSite = r.isForMainFrame && r.url.host != null && r.url.host != (try { android.net.Uri.parse(tab.url).host } catch (e: Exception) { null })
        if (s != null && newSite && Safety.key.isNotBlank() && Safety.on) {
          val target = r.url.toString(); tab.loading = true
          Thread {
            val reason = Safety.check(target)
            v.post {
              tab.loading = false
              when {
                reason == null -> v.loadUrl(target)
                reason.startsWith("VirusTotal flagged") -> s.confirm("This link may be unsafe", reason.replace("this link: ", "this link. ") + " Open it only if you trust it.", "Proceed at own risk") { Safety.allowAnyway(r.url.host ?: ""); v.loadUrl(target) }
                else -> s.notice = reason
              }
            }
          }.start()
          return true
        }
        return false
      }
    }
    tab.web.loadUrl(url); tabs.add(tab); active = tabs.lastIndex
    return tab
  }
  if (tabs.isEmpty()) newTab("https://www.google.com")
  // pages the AI opened are shown in their own tab
  LaunchedEffect(Browse.requests.size) { while (Browse.requests.isNotEmpty()) newTab(Browse.requests.removeAt(0)) }
  DisposableEffect(Unit) { onDispose { tabs.forEach { it.web.destroy() } } }
  val cur = tabs.getOrNull(active) ?: tabs.last()
  LaunchedEffect(active, cur.url) { address = cur.url }
  Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Sp.xs, vertical = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
      tabs.forEachIndexed { i, t ->
        val on = i == active
        val bg by androidx.compose.animation.animateColorAsState(if (on) p.card else p.surface, tween(260, easing = NxEase), label = "tab")
        Row(Modifier.padding(end = Sp.xs).width(if (on) 168.dp else 120.dp).animateContentSize(spring(0.8f, 400f)).clip(rs(14)).background(bg).pressable { active = i }.padding(start = Sp.m, end = Sp.xs, top = Sp.xs, bottom = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
          Text(t.title, color = if (on) p.text else p.muted, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
          Box(Modifier.size(28.dp).clip(rs(28)).pressable { if (tabs.size > 1) { t.web.destroy(); tabs.removeAt(i); active = active.coerceAtMost(tabs.lastIndex).let { if (i < active) active - 1 else it }.coerceIn(0, tabs.lastIndex) } }, contentAlignment = Alignment.Center) { Lucide("x", p.muted, 14.dp) }
        }
      }
      Box(Modifier.size(34.dp).clip(rs(34)).background(p.surface).border(1.dp, p.line, rs(34)).pressable { newTab("https://www.google.com") }, contentAlignment = Alignment.Center) { Lucide("plus", p.text, 18.dp) }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
      AppIconButton({ cur.web.goBack() }, Modifier.size(44.dp)) { Lucide("arrow-left", p.text, 20.dp) }
      AppIconButton({ cur.web.goForward() }, Modifier.size(44.dp)) { Lucide("arrow-right", p.text, 20.dp) }
      AppIconButton({ cur.web.reload() }, Modifier.size(44.dp)) { Lucide("refresh-cw", p.text, 18.dp) }
      Box(Modifier.weight(1f).padding(horizontal = Sp.xs).clip(rs(40)).background(p.surface).border(1.dp, p.line, rs(40)).padding(horizontal = Sp.m, vertical = 11.dp)) {
        BasicTextField(address, { address = it }, textStyle = TextStyle(color = p.text, fontSize = 14.sp), cursorBrush = SolidColor(p.accent), singleLine = true,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Uri, autoCorrect = false, capitalization = KeyboardCapitalization.None), keyboardActions = KeyboardActions(onGo = { if (address.isNotBlank()) cur.web.loadUrl(urlFor(address)) }))
      }
      if (Holder.s?.vtKey.isNullOrBlank()) AppIconButton({ Holder.s?.notice = "Link scanning is off because there is no VirusTotal key. Nexa still blocks risky sites. Add a free key in Settings, Safety to scan every link." }, Modifier.size(34.dp)) { Lucide("shield-off", p.muted.copy(alpha = 0.7f), 17.dp) }
      AppIconButton({ BrowserData.toggle(ctx, cur.title, cur.url); mark++ }, Modifier.size(44.dp)) { Lucide("star", if (remember(mark, cur.url) { BrowserData.isBookmarked(ctx, cur.url) }) p.accent else p.text, 20.dp) }
      Box {
        AppIconButton({ menu = true }, Modifier.size(44.dp)) { Lucide("ellipsis", p.text, 20.dp) }
        AppMenu(menu, { menu = false }) {
          @Composable fun item(icon: String, label: String, go: () -> Unit) = AppMenuItem({ Row(verticalAlignment = Alignment.CenterVertically) { Lucide(icon, p.text, 18.dp); Spacer(Modifier.width(Sp.m)); Text(label, color = p.text) } }, { menu = false; go() })
          item("home", "Home (Google)") { cur.web.loadUrl("https://www.google.com") }
          item("search", "Find in page") { finding = true }
          item("bookmark", "Bookmarks") { panel = "bm" }
          item("clock", "History") { panel = "hist" }
          item("monitor", if (cur.id in desktop) "Mobile site" else "Desktop site") { val on = cur.id !in desktop; if (on) desktop.add(cur.id) else desktop.remove(cur.id); cur.web.settings.userAgentString = if (on) DESKTOP_UA else null; cur.web.settings.useWideViewPort = on; cur.web.settings.loadWithOverviewMode = on; cur.web.reload() }
          item("type", "Larger text") { zoom = if (zoom >= 160) 80 else zoom + 20; tabs.forEach { it.web.settings.textZoom = zoom } }
          item("share", "Share link") { ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, cur.url), "Share link")) }
          item("printer", "Print or save as PDF") { try { (ctx.getSystemService(android.content.Context.PRINT_SERVICE) as android.print.PrintManager).print(cur.title, cur.web.createPrintDocumentAdapter(cur.title), null) } catch (e: Exception) { } }
          item("external-link", "Open in another browser") { try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(cur.url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { } }
          item("list", "What Nexa looked up") { showLog = true }
          item("trash-2", "Delete cookies") { menu = false; android.webkit.CookieManager.getInstance().removeAllCookies { Holder.s?.notice = "Cookies deleted" }; android.webkit.CookieManager.getInstance().flush(); android.webkit.WebStorage.getInstance().deleteAllData() }
          item("trash-2", "Clear browsing data") { android.webkit.CookieManager.getInstance().removeAllCookies(null); tabs.forEach { it.web.clearCache(true); it.web.clearHistory() }; BrowserData.clearHistory(ctx); android.webkit.WebStorage.getInstance().deleteAllData() }
        }
      }
    }
    if (finding) Row(Modifier.fillMaxWidth().padding(horizontal = Sp.s, vertical = Sp.xs).clip(rs(30)).background(p.surface).border(1.dp, p.line, rs(30)).padding(start = Sp.m, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.weight(1f).padding(vertical = Sp.s)) { if (findQ.isEmpty()) Text("Find in page", color = p.muted, fontSize = 14.sp); BasicTextField(findQ, { findQ = it; if (it.isEmpty()) cur.web.clearMatches() else cur.web.findAllAsync(it) }, textStyle = TextStyle(color = p.text, fontSize = 14.sp), cursorBrush = SolidColor(p.accent), singleLine = true) }
      AppIconButton({ cur.web.findNext(false) }, Modifier.size(36.dp)) { Lucide("chevron-up", p.text, 18.dp) }
      AppIconButton({ cur.web.findNext(true) }, Modifier.size(36.dp)) { Lucide("chevron-down", p.text, 18.dp) }
      AppIconButton({ finding = false; findQ = ""; cur.web.clearMatches() }, Modifier.size(36.dp)) { Lucide("x", p.text, 18.dp) }
    }
    if (cur.loading) Box(Modifier.fillMaxWidth().height(2.dp).background(p.accent)) else Spacer(Modifier.height(2.dp))
    Box(Modifier.fillMaxSize()) {
      AndroidView(modifier = Modifier.fillMaxSize(), factory = { c -> android.widget.FrameLayout(c) }, update = { fl ->
        val w = cur.web
        if (fl.childCount != 1 || fl.getChildAt(0) !== w) { fl.removeAllViews(); (w.parent as? android.view.ViewGroup)?.removeView(w); fl.addView(w, android.view.ViewGroup.LayoutParams(-1, -1)) }
      })
      val pf by animateFloatAsState(if (panel.isNotEmpty()) 1f else 0f, spring(0.85f, 320f), label = "bpanel")
      if (pf > 0.01f) run {
        val rows = remember(panel, mark, pf > 0.5f) { if (panel == "bm") BrowserData.bookmarks(ctx) else BrowserData.history(ctx) }
        Column(Modifier.fillMaxSize().graphicsLayer { translationX = (1f - pf) * size.width; alpha = pf.coerceIn(0f, 1f) }.background(p.bg).padding(Sp.m)) {
          Row(verticalAlignment = Alignment.CenterVertically) { Text(if (panel == "bm") "Bookmarks" else "History", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)); AppIconButton({ panel = "" }) { Lucide("x", p.text, 20.dp) } }
          if (rows.isEmpty()) Text(if (panel == "bm") "No bookmarks yet. Tap the star to save a page." else "No pages yet.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(top = Sp.s))
          androidx.compose.foundation.lazy.LazyColumn { items(rows) { (ti, u) ->
            Column(Modifier.fillMaxWidth().padding(bottom = Sp.s).clip(rs(16)).background(p.card).pressable { cur.web.loadUrl(u); panel = "" }.padding(Sp.m)) { Text(ti, color = p.text, fontSize = 14.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis); Text(u, color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
          } }
        }
      }
      val lf by animateFloatAsState(if (showLog) 1f else 0f, spring(0.85f, 320f), label = "log")
      if (lf > 0.01f) run {
        Column(Modifier.fillMaxSize().graphicsLayer { translationX = (1f - lf) * size.width; alpha = lf.coerceIn(0f, 1f) }.background(p.bg).padding(Sp.m)) {

          Row(verticalAlignment = Alignment.CenterVertically) { Text("What Nexa looked up", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)); AppIconButton({ showLog = false }) { Lucide("x", p.text, 20.dp) } }
          Text("Only real searches and pages from this session.", color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = Sp.s))
          if (Browse.log.isEmpty()) Text("Nothing yet. When Nexa searches or opens a page in code mode, it appears here.", color = p.muted, fontSize = 14.sp)
          androidx.compose.foundation.lazy.LazyColumn {
            items(Browse.log.toList().reversed()) { e ->
              Column(Modifier.fillMaxWidth().padding(bottom = Sp.s).clip(rs(16)).background(p.card).pressable { if (e.kind == "Visit") cur.web.loadUrl(e.target); showLog = false }.padding(Sp.m)) {
                Text(e.kind + "  ·  " + java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(e.time)), color = p.muted, fontSize = 12.sp)
                Text(e.target, color = p.text, fontSize = 14.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                if (e.reason.isNotBlank()) Text("Why: " + e.reason, color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
              }
            }
          }
        }
      }
    }
  }
}

// ---------------------------------------------------------------- work page (swipe left from the chat)

@Composable
fun WorkPane(st: AppState) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  var tick by remember { mutableStateOf(0) }
  var sel by remember { mutableStateOf<File?>(null) }
  LaunchedEffect(st.busy, tick) { if (st.busy) { delay(2500); tick++ } }
  val files = remember(tick, st.busy) { Work.recent(100) }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Sp.l, vertical = Sp.s), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text("Work", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
        Text(if (st.busy) "Nexa is working" else "Files in your project. Swipe right to go back to the chat.", color = p.muted, fontSize = 13.sp)
      }
      AppIconButton({ tick++ }) { Lucide("refresh-cw", p.text, 20.dp) }
    }
    val s = sel
    AnimatedVisibility(s != null && s.exists(), enter = expandVertically(spring(0.8f, 320f)) + fadeIn(), exit = shrinkVertically(tween(220)) + fadeOut()) {
      s?.let { f -> Column(Modifier.fillMaxWidth().height(340.dp).padding(horizontal = Sp.m).clip(rs(20)).background(p.card)) {
        Row(Modifier.fillMaxWidth().padding(start = Sp.m, end = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
          Text(f.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
          AppIconButton({ st.view(Docs.fromFile(ctx, f)) }) { Lucide("maximize", p.text, 18.dp) }
          AppIconButton({ sel = null }) { Lucide("x", p.text, 18.dp) }
        }
        Box(Modifier.weight(1f)) { key(f.path) { DocViewer(Docs.fromFile(ctx, f)) } }
      } }
    }
    if (files.isEmpty()) Text("Nothing here yet. Turn on code mode in the Tools menu and ask Nexa to make something. Videos, pages, images and code it creates show up here.", color = p.muted, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(Sp.l))
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      items(files, key = { it.path }) { f ->
        val ext = f.extension.lowercase()
        val icon = when (ext) { "mp4", "webm", "mov", "mkv" -> "film"; "png", "jpg", "jpeg", "gif", "webp" -> "image"; "html", "htm" -> "globe"; else -> "file" }
        Row(Modifier.fillMaxWidth().animateItem().clip(rs(16)).background(if (sel?.path == f.path) p.surface else p.card).pressable { sel = f }.padding(Sp.m), verticalAlignment = Alignment.CenterVertically) {
          Lucide(icon, p.text, 22.dp); Spacer(Modifier.width(Sp.m))
          Column(Modifier.weight(1f)) {
            Text(f.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(Work.rel(f.parentFile ?: f) + "  ·  " + (f.length() / 1024).coerceAtLeast(1) + " KB", color = p.muted, fontSize = 12.sp, maxLines = 1)
          }
        }
      }
    }
  }
}


/** Colours for shell output: prompts, errors, successes, and standard colour codes from programs. */
fun shellColor(line: String, p: Pal): androidx.compose.ui.text.AnnotatedString {
  val green = androidx.compose.ui.graphics.Color(0xFF4ADE80); val red = androidx.compose.ui.graphics.Color(0xFFF87171); val cyan = androidx.compose.ui.graphics.Color(0xFF22C3E6); val amber = androidx.compose.ui.graphics.Color(0xFFFFC53D); val violet = androidx.compose.ui.graphics.Color(0xFFB9A8FF)
  if (line.contains("\u001B[")) {
    return androidx.compose.ui.text.buildAnnotatedString {
      var color = p.text; var bold = false; var i = 0
      val re = Regex("\u001B\\[([0-9;]*)m")
      for (m in re.findAll(line)) {
        if (m.range.first > i) withStyle(androidx.compose.ui.text.SpanStyle(color = color, fontWeight = if (bold) FontWeight.Bold else null)) { append(line.substring(i, m.range.first)) }
        for (c in m.groupValues[1].split(';')) when (c) { "0", "" -> { color = p.text; bold = false }; "1" -> bold = true; "30", "90" -> color = p.muted; "31", "91" -> color = red; "32", "92" -> color = green; "33", "93" -> color = amber; "34", "94" -> color = violet; "35", "95" -> color = violet; "36", "96" -> color = cyan; "37", "97" -> color = p.text }
        i = m.range.last + 1
      }
      if (i < line.length) withStyle(androidx.compose.ui.text.SpanStyle(color = color, fontWeight = if (bold) FontWeight.Bold else null)) { append(line.substring(i)) }
    }
  }
  val low = line.lowercase()
  val c = when {
    line.contains(" $ ") -> { val k = line.indexOf(" $ "); return androidx.compose.ui.text.buildAnnotatedString { withStyle(androidx.compose.ui.text.SpanStyle(color = cyan)) { append(line.substring(0, k + 2)) }; withStyle(androidx.compose.ui.text.SpanStyle(color = green, fontWeight = FontWeight.Medium)) { append(line.substring(k + 2)) } } }
    low.startsWith("blocked") || low.startsWith("couldn't") || low.contains("no such file") || low.contains("permission denied") || low.contains("not found") || low.startsWith("unknown command") || low.contains("error") -> red
    low.startsWith("installed") || low.startsWith("added") || low.startsWith("wrote") || low.startsWith("marketplace added") || low.startsWith("removed") || low.startsWith("saved") -> green
    low.startsWith("(stopped") || low.startsWith("warning") || low.contains("never run") -> amber
    line.startsWith("nexa ") || line.startsWith("  nexa ") || line.startsWith("Nexa") -> violet
    else -> p.text
  }
  return androidx.compose.ui.text.AnnotatedString(line, androidx.compose.ui.text.SpanStyle(color = c))
}
