package com.nexaai.app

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
  val out = remember { mutableStateListOf("Nexa shell. This is the phone's own shell, inside your project folder. Type help.") }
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
      "nexa" -> {
        val sub = a.getOrNull(1); val act = a.getOrNull(2)
        when {
          (sub == "skill" || sub == "plugin") && act == "add" -> {
            val rp = a.getOrNull(3)?.split("/")
            if (rp == null || rp.size < 2) say("Usage: nexa skill add owner/repo [folder]")
            else { say("Installing ${rp[0]}/${rp[1]}. Watch the progress on screen."); st.installRepo(rp[0], rp[1], a.getOrNull(4) ?: rp.drop(2).joinToString("/"), rp[1]) }
          }
          sub == "skill" && act == "list" -> say(if (st.skills.isEmpty()) "No skills installed" else st.skills.joinToString("\n") { "• " + it.name })
          sub == "mcp" && act == "add" -> { val u = a.getOrNull(3); if (u == null) say("Usage: nexa mcp add <https url> [name]") else { st.addConn(a.getOrNull(4) ?: "", u); say("Adding connector. Watch the progress on screen.") } }
          sub == "mcp" && act == "list" -> say(if (st.connectors.isEmpty()) "No connectors added" else st.connectors.joinToString("\n") { "• ${it.name}  (${it.tools.size} tools)" })
          else -> say("Try: nexa skill add, nexa mcp add, nexa skill list, nexa mcp list")
        }
        return true
      }
    }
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
      items(out.size) { i -> val l = out[i]; Text(l, style = mono, color = if (l.contains(" $ ")) p.accent else p.text) }
    }
    Row(Modifier.fillMaxWidth().padding(10.dp).clip(rs(20)).background(p.surface).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(Work.rel(cwd) + " $", style = mono, color = p.muted)
      Spacer(Modifier.width(8.dp))
      BasicTextField(input, { input = it }, Modifier.weight(1f).padding(vertical = 14.dp), textStyle = mono, cursorBrush = SolidColor(p.accent), singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, autoCorrect = false, capitalization = KeyboardCapitalization.None), keyboardActions = KeyboardActions(onSend = { exec() }))
      IconButton({ exec() }) { Lucide("arrow-up", if (running) p.muted else p.text, 20.dp) }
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
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton({ tree = !tree }) { Lucide("panel-left", if (tree) p.accent else p.text, 22.dp) }
      Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        tabs.toList().forEach { f ->
          val sel = f.path == active?.path
          Row(Modifier.clip(rs(40)).background(if (sel) p.surface else Color.Transparent).pressable { active = f }.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(f.name, color = if (sel) p.text else p.muted, fontSize = 14.sp, maxLines = 1)
            IconButton({ val i = tabs.indexOf(f); tabs.remove(f); if (active?.path == f.path) active = tabs.getOrNull((i - 1).coerceAtLeast(0)) }, Modifier.size(32.dp)) { Lucide("x", p.muted, 14.dp) }
          }
        }
      }
    }
    Row(Modifier.weight(1f)) {
      AnimatedVisibility(tree, enter = expandHorizontally(spring(0.8f, 360f)) + fadeIn(), exit = shrinkHorizontally(tween(220, easing = NxEase)) + fadeOut()) {
        Column(Modifier.width(176.dp).fillMaxHeight().padding(start = 6.dp).clip(rs(16)).background(p.surface)) {
          Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Project", color = p.muted, fontSize = 12.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
            IconButton({ creating = false; newName = "" }, Modifier.size(34.dp)) { Lucide("file-plus", p.text, 18.dp) }
            IconButton({ creating = true; newName = "" }, Modifier.size(34.dp)) { Lucide("folder-plus", p.text, 18.dp) }
            IconButton({ version++ }, Modifier.size(34.dp)) { Lucide("refresh-cw", p.text, 16.dp) }
          }
          if (rows.isEmpty()) Text("Empty. Ask Nexa in code mode, or add a file with the buttons above.", color = p.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(12.dp))
          LazyColumn(Modifier.fillMaxSize()) {
            items(rows, key = { it.first.path }) { (f, depth) ->
              Row(Modifier.fillMaxWidth().animateItem().pointerInput(f.path) { detectTapGestures(onTap = { if (f.isDirectory) { dirTarget = f; if (f.path in expanded) expanded.remove(f.path) else expanded.add(f.path) } else openFile(f) },
                onLongPress = { st.confirm("Delete ${f.name}?", "It will be removed from the project folder.", "Delete") { f.deleteRecursively(); tabs.removeAll { it.path.startsWith(f.path) }; if (active?.path?.startsWith(f.path) == true) active = tabs.firstOrNull(); version++ } }) }
                .background(if (f.path == active?.path) p.text.copy(alpha = 0.07f) else Color.Transparent).padding(start = (10 + depth * 14).dp, top = 9.dp, bottom = 9.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Lucide(if (f.isDirectory) (if (f.path in expanded) "chevron-down" else "chevron-right") else "file", p.muted, 15.dp); Spacer(Modifier.width(8.dp))
                Text(f.name, color = p.text, fontSize = 14.sp, maxLines = 1)
              }
            }
          }
        }
      }
      Box(Modifier.weight(1f).fillMaxHeight()) {
        val f = active
        if (f == null) Text("Open a file from the project list. Press and hold a file to delete it.", color = p.muted, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(24.dp))
        else key(f.path) { Editor(ctx, f) }
      }
    }
  }
  creating?.let { isDir ->
    AlertDialog(onDismissRequest = { creating = null }, title = { Text(if (isDir) "New folder" else "New file") }, text = { Field("Name", newName) { newName = it } },
      confirmButton = { TextButton({
        val base = if (dirTarget.isDirectory) dirTarget else Work.root
        val t = Work.resolve(newName.trim(), base)
        if (t != null && newName.isNotBlank()) { if (isDir) t.mkdirs() else { t.parentFile?.mkdirs(); t.createNewFile(); openFile(t) }; if (base.path !in expanded) expanded.add(base.path); version++ } else st.notice = "That name isn't allowed"
        creating = null
      }) { Text("Create") } }, dismissButton = { TextButton({ creating = null }) { Text("Cancel") } })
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
    BasicTextField(tf, { tf = it }, Modifier.fillMaxSize().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(16.dp),
      textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 20.sp, color = p.text), cursorBrush = SolidColor(p.accent), visualTransformation = vt,
      keyboardOptions = KeyboardOptions(autoCorrect = false, capitalization = KeyboardCapitalization.None))
    Text(if (saved) "Saved" else "Saving", color = p.muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp))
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
  fun urlFor(t: String): String { val s = t.trim(); return if (s.startsWith("http://") || s.startsWith("https://")) s else if (s.contains('.') && !s.contains(' ')) "https://$s" else "https://www.google.com/search?q=" + java.net.URLEncoder.encode(s, "UTF-8") }
  fun newTab(url: String): BTab {
    val tab = BTab(nextId++, WebView(ctx).also { w ->
      w.settings.javaScriptEnabled = true; w.settings.domStorageEnabled = true; w.setDownloadListener { u, ua, cd, mime, _ -> Holder.s?.download(u, ua, cd, mime) }; w.settings.allowFileAccess = false; w.settings.allowContentAccess = false
    })
    tab.web.webViewClient = object : WebViewClient() {
      override fun onPageStarted(v: WebView, u: String?, f: android.graphics.Bitmap?) { tab.loading = true; u?.let { tab.url = it } }
      override fun onPageFinished(v: WebView, u: String?) { tab.loading = false; u?.let { tab.url = it }; tab.title = v.title?.takeIf { it.isNotBlank() } ?: (u ?: "Tab") }
      override fun shouldOverrideUrlLoading(v: WebView, r: android.webkit.WebResourceRequest): Boolean = r.url.scheme != "http" && r.url.scheme != "https"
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
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      tabs.forEachIndexed { i, t ->
        val on = i == active
        val bg by androidx.compose.animation.animateColorAsState(if (on) p.card else p.surface, tween(260, easing = NxEase), label = "tab")
        Row(Modifier.padding(end = 6.dp).width(if (on) 168.dp else 120.dp).animateContentSize(spring(0.8f, 400f)).clip(rs(14)).background(bg).pressable { active = i }.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(t.title, color = if (on) p.text else p.muted, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
          Box(Modifier.size(28.dp).clip(rs(28)).pressable { if (tabs.size > 1) { t.web.destroy(); tabs.removeAt(i); active = active.coerceAtMost(tabs.lastIndex).let { if (i < active) active - 1 else it }.coerceIn(0, tabs.lastIndex) } }, contentAlignment = Alignment.Center) { Lucide("x", p.muted, 14.dp) }
        }
      }
      Box(Modifier.size(34.dp).clip(rs(34)).background(p.surface).pressable { newTab("https://www.google.com") }, contentAlignment = Alignment.Center) { Lucide("plus", p.text, 18.dp) }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton({ cur.web.goBack() }, Modifier.size(38.dp)) { Lucide("arrow-left", p.text, 20.dp) }
      IconButton({ cur.web.goForward() }, Modifier.size(38.dp)) { Lucide("arrow-right", p.text, 20.dp) }
      IconButton({ cur.web.reload() }, Modifier.size(38.dp)) { Lucide("refresh-cw", p.text, 18.dp) }
      Box(Modifier.weight(1f).padding(horizontal = 4.dp).clip(rs(40)).background(p.surface).padding(horizontal = 14.dp, vertical = 11.dp)) {
        BasicTextField(address, { address = it }, textStyle = TextStyle(color = p.text, fontSize = 14.sp), cursorBrush = SolidColor(p.accent), singleLine = true,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Uri, autoCorrect = false, capitalization = KeyboardCapitalization.None), keyboardActions = KeyboardActions(onGo = { if (address.isNotBlank()) cur.web.loadUrl(urlFor(address)) }))
      }
      IconButton({ showLog = !showLog }, Modifier.size(38.dp)) { Lucide("list", if (showLog) p.accent else p.text, 20.dp) }
    }
    if (cur.loading) Box(Modifier.fillMaxWidth().height(2.dp).background(p.accent)) else Spacer(Modifier.height(2.dp))
    Box(Modifier.fillMaxSize()) {
      AndroidView(modifier = Modifier.fillMaxSize(), factory = { c -> android.widget.FrameLayout(c) }, update = { fl ->
        val w = cur.web
        if (fl.childCount != 1 || fl.getChildAt(0) !== w) { fl.removeAllViews(); (w.parent as? android.view.ViewGroup)?.removeView(w); fl.addView(w, android.view.ViewGroup.LayoutParams(-1, -1)) }
      })
      val lf by animateFloatAsState(if (showLog) 1f else 0f, spring(0.85f, 320f), label = "log")
      if (lf > 0.01f) run {
        Column(Modifier.fillMaxSize().graphicsLayer { translationX = (1f - lf) * size.width; alpha = lf.coerceIn(0f, 1f) }.background(p.bg).padding(14.dp)) {

          Text("What Nexa looked up", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
          Text("Only real searches and pages from this session.", color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp))
          if (Browse.log.isEmpty()) Text("Nothing yet. When Nexa searches or opens a page in code mode, it appears here.", color = p.muted, fontSize = 14.sp)
          androidx.compose.foundation.lazy.LazyColumn {
            items(Browse.log.toList().reversed()) { e ->
              Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(rs(16)).background(p.card).pressable { if (e.kind == "Visit") cur.web.loadUrl(e.target); showLog = false }.padding(12.dp)) {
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
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text("Work", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
        Text(if (st.busy) "Nexa is working" else "Files in your project. Swipe right to go back to the chat.", color = p.muted, fontSize = 13.sp)
      }
      IconButton({ tick++ }) { Lucide("refresh-cw", p.text, 20.dp) }
    }
    val s = sel
    AnimatedVisibility(s != null && s.exists(), enter = expandVertically(spring(0.8f, 320f)) + fadeIn(), exit = shrinkVertically(tween(220)) + fadeOut()) {
      s?.let { f -> Column(Modifier.fillMaxWidth().height(340.dp).padding(horizontal = 12.dp).clip(rs(20)).background(p.card)) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(f.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
          IconButton({ st.view(Docs.fromFile(ctx, f)) }) { Lucide("maximize", p.text, 18.dp) }
          IconButton({ sel = null }) { Lucide("x", p.text, 18.dp) }
        }
        Box(Modifier.weight(1f)) { key(f.path) { DocViewer(Docs.fromFile(ctx, f)) } }
      } }
    }
    if (files.isEmpty()) Text("Nothing here yet. Turn on code mode in the Tools menu and ask Nexa to make something. Videos, pages, images and code it creates show up here.", color = p.muted, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(24.dp))
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      items(files, key = { it.path }) { f ->
        val ext = f.extension.lowercase()
        val icon = when (ext) { "mp4", "webm", "mov", "mkv" -> "film"; "png", "jpg", "jpeg", "gif", "webp" -> "image"; "html", "htm" -> "globe"; else -> "file" }
        Row(Modifier.fillMaxWidth().animateItem().clip(rs(16)).background(if (sel?.path == f.path) p.surface else p.card).pressable { sel = f }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
          Lucide(icon, p.text, 22.dp); Spacer(Modifier.width(14.dp))
          Column(Modifier.weight(1f)) {
            Text(f.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(Work.rel(f.parentFile ?: f) + "  ·  " + (f.length() / 1024).coerceAtLeast(1) + " KB", color = p.muted, fontSize = 12.sp, maxLines = 1)
          }
        }
      }
    }
  }
}
