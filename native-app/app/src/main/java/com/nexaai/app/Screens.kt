package com.nexaai.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.*
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.layout.layout
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import java.util.Calendar

@Composable
fun Root(st: AppState) {
  val p = LocalPal.current
  Box(Modifier.fillMaxSize().background(p.bg).onGloballyPositioned { val o = it.positionOnScreen(); RootOrigin.x = o.x; RootOrigin.y = o.y }.pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial); e.changes.firstOrNull { it.pressed && !it.previousPressed }?.let { d -> LastTap.rect = androidx.compose.ui.geometry.Rect(d.position.x - 30f, d.position.y - 30f, d.position.x + 30f, d.position.y + 30f) } } } }) {
    st.bg?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop); Box(Modifier.fillMaxSize().background(p.bg.copy(alpha = 0.4f))) }
    val dim by androidx.compose.animation.core.animateFloatAsState(if (st.incognito) 0.3f else 0f, tween(700, easing = NxEase), label = "dim")
    if (!st.accepted) Gate(st) else if (st.needGithub) GithubGate(st) else if (st.needName) NamePrompt(st) else CompositionLocalProvider(LocalOpenDoc provides { d -> st.view(d) }) { Home(st) }
    androidx.compose.animation.AnimatedVisibility(st.callOn, enter = androidx.compose.animation.fadeIn(tween(300)) + androidx.compose.animation.scaleIn(spring(0.8f, 300f), initialScale = 0.6f), exit = androidx.compose.animation.fadeOut(tween(200)) + androidx.compose.animation.scaleOut(tween(220), targetScale = 0.8f)) { VoiceCall(st) }
    st.notice?.let { n -> LaunchedEffect(n) { if (st.undoFor != n) st.undo = null; kotlinx.coroutines.delay(if (st.undo != null) 6000 else 3000); if (st.notice == n) { st.notice = null; st.undo = null } } }
    MorphToast(st.notice, st.undo, Modifier.align(Alignment.TopCenter)) { st.undo?.invoke(); st.undo = null; st.notice = null }
    if (dim > 0.005f) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = dim)))
    InstallOverlay(st)
    st.tokenFor?.let { c ->
      var tok by remember(c.id) { mutableStateOf("") }
      val ctxT = androidx.compose.ui.platform.LocalContext.current
      val page = if (c.url.contains("githubcopilot.com")) "https://github.com/settings/personal-access-tokens/new" else null
      AlertDialog(onDismissRequest = { st.tokenFor = null }, title = { Text("Connect ${c.name}") },
        text = { Column {
          Text("${c.name} doesn't let apps sign in automatically. Create an access token on its website, copy it, and paste it here. Nexa keeps it encrypted on this phone.", color = p.muted, fontSize = 14.sp, lineHeight = 21.sp)
          if (page != null) TextButton({ try { ctxT.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(page)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { st.notice = "Couldn't open the browser" } }, contentPadding = PaddingValues(vertical = 8.dp)) { Text("Open GitHub token page", color = p.text) }
          Field("Access token", tok, secret = true) { tok = it }
        } },
        confirmButton = { TextButton({ st.saveToken(c, tok) }) { Text("Connect") } }, dismissButton = { TextButton({ st.tokenFor = null }) { Text("Cancel") } })
    }
    CrashInfo.text?.let { t ->
      AlertDialog(onDismissRequest = { CrashInfo.text = null }, title = { Text("Nexa closed unexpectedly") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()).heightIn(max = 320.dp)) { Text(t, fontSize = 11.sp, lineHeight = 15.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace) } },
        confirmButton = { val cb = androidx.compose.ui.platform.LocalClipboardManager.current; TextButton({ cb.setText(androidx.compose.ui.text.AnnotatedString(t)); CrashInfo.text = null }) { Text("Copy") } },
        dismissButton = { TextButton({ CrashInfo.text = null }) { Text("Close") } })
    }
    st.confirmReq?.let { c -> ConfirmMorph(c, { st.confirmReq = null }, { st.confirmReq = null; c.onYes() }) }
    st.renderReq?.let { RenderChoice(st, it) }
    if (st.assistDialog) androidx.compose.ui.window.Dialog({ st.assistDialog = false }) { Column(Modifier.clip(rs(24)).background(p.surface).padding(22.dp)) { AssistantPanel(st) } }
    if (st.vtDialog) androidx.compose.ui.window.Dialog({ st.vtDialog = false }) { Column(Modifier.clip(rs(24)).background(p.surface).padding(22.dp)) { LinkSafetyPanel(st) } }
    DownloadPrompt(st, Modifier.align(Alignment.BottomCenter))
    if (st.ghDialog) androidx.compose.ui.window.Dialog({ st.ghCancel() }) { Column(Modifier.clip(rs(24)).background(p.surface).padding(22.dp)) { GithubPanel(st, false) } }
    ChoiceDialog(st)
    st.ask?.let { a ->
      androidx.compose.ui.window.Dialog({ st.answer(2) }) {
        Column(Modifier.clip(rs(24)).background(p.surface).padding(22.dp)) {
          Text("Allow ${a.conn}?", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
          Spacer(Modifier.height(8.dp))
          Text("Nexa wants to use ${a.tool}.", color = p.muted, fontSize = 14.sp)
          if (a.args != "{}") { Spacer(Modifier.height(10.dp)); Text(a.args, color = p.muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace, maxLines = 4) }
          Spacer(Modifier.height(18.dp))
          Pill("Allow once") { st.answer(0) }
          Spacer(Modifier.height(10.dp))
          Pill("Always allow") { st.answer(1) }
          TextButton({ st.answer(2) }, Modifier.fillMaxWidth()) { Text("Deny", color = p.text) }
        }
      }
    }
  }
}

@Composable
fun Pill(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
  val p = LocalPal.current
  val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
  val sc = pressScale(src)
  Button(onClick, modifier.fillMaxWidth().height(52.dp).graphicsLayer { scaleX = sc; scaleY = sc }, shape = rs(40), interactionSource = src,
    colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent)) { Text(label, fontSize = 16.sp, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
}

@Composable
fun DocDialog(title: String, body: String, onClose: () -> Unit) {
  AlertDialog(onDismissRequest = onClose, confirmButton = { TextButton(onClose) { Text("Close") } },
    title = { Text(title) }, text = { Column(Modifier.verticalScroll(rememberScrollState())) { Text(body, fontSize = 14.sp, lineHeight = 21.sp) } })
}

@Composable
fun Gate(st: AppState) {
  val p = LocalPal.current
  var doc by remember { mutableStateOf<String?>(null) }
  var ok by remember { mutableStateOf(false) }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp)) {
    Spacer(Modifier.weight(1f))
    Logo(150.dp)
    Spacer(Modifier.height(30.dp))
    Text("Welcome to Nexa", color = p.text, fontSize = 34.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(12.dp))
    Text("Please read how Nexa handles your data and how to use it. You need to accept both to continue.", color = p.muted, fontSize = 16.sp, lineHeight = 24.sp)
    Spacer(Modifier.height(20.dp))
    Column(Modifier.fillMaxWidth().clip(rs(20)).background(p.surface)) {
    listOf("Privacy Policy", "Terms of Use", "Consumer Terms").forEach { d ->
      Row(Modifier.fillMaxWidth().pressable { doc = d }.padding(horizontal = 18.dp, vertical = 17.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(d, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)); Lucide("chevron-right", p.muted, 18.dp)
      }
    }
    }
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth().pressable { ok = !ok }, verticalAlignment = Alignment.Top) {
      Box(Modifier.padding(top = 2.dp).size(26.dp).border(2.dp, if (ok) p.accent else p.muted, rs(8)).clip(rs(8)).background(if (ok) p.accent else androidx.compose.ui.graphics.Color.Transparent), contentAlignment = Alignment.Center) { if (ok) Lucide("check", p.onAccent, 17.dp) }
      Spacer(Modifier.width(14.dp))
      Text("I have read and accept the Privacy Policy, the Terms of Use and the Consumer Terms. I am at least 13 years old, and I understand that AI replies can be wrong.", color = p.text, fontSize = 16.sp, lineHeight = 23.sp)
    }
    Spacer(Modifier.height(20.dp))
    Box(Modifier.fillMaxWidth().height(54.dp).clip(rs(40)).background(if (ok) p.accent else p.muted.copy(alpha = 0.4f)).pressable { if (ok) st.accept() }, contentAlignment = Alignment.Center) {
      Text("Continue", color = if (ok) p.onAccent else p.card, fontSize = 17.sp, fontWeight = FontWeight.Medium)
    }
  }
  doc?.let { DocDialog(it, when (it) { "Privacy Policy" -> PRIVACY; "Consumer Terms" -> CONSUMER; "Credits and licences" -> CREDITS; else -> TERMS }) { doc = null } }
}

@Composable
fun NamePrompt(st: AppState) {
  val p = LocalPal.current
  var name by remember { mutableStateOf("") }
  var err by remember { mutableStateOf<String?>(null) }
  var busy by remember { mutableStateOf(false) }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(28.dp), verticalArrangement = Arrangement.Center) {
    Logo(48.dp)
    Spacer(Modifier.height(24.dp))
    Text("What should Nexa call you?", color = p.text, fontSize = 28.sp, fontWeight = FontWeight.Medium, lineHeight = 34.sp, modifier = Modifier.enter(0))
    Spacer(Modifier.height(8.dp))
    Text("A first name or nickname. It stays on this phone and you can change it later.", color = p.muted, fontSize = 16.sp, lineHeight = 23.sp, modifier = Modifier.enter(60))
    Spacer(Modifier.height(24.dp))
    Box(Modifier.enter(120)) { Field("Your name", name) { name = it.filter { c -> c.isLetter() || c == ' ' }.take(40); err = null } }
    err?.let { Text(it, color = androidx.compose.ui.graphics.Color(0xFFD94F4F), fontSize = 14.sp, modifier = Modifier.padding(bottom = 10.dp)) }
    Box(Modifier.fillMaxWidth().height(54.dp).clip(rs(40)).background(if (name.isNotBlank() && !busy) p.accent else p.muted.copy(alpha = 0.4f)).pressable {
      if (name.isNotBlank() && !busy) { busy = true; st.saveName(name.trim()) { why -> busy = false; err = why } }
    }, contentAlignment = Alignment.Center) { Text(if (busy) "Checking" else "Continue", color = p.onAccent, fontSize = 17.sp, fontWeight = FontWeight.Medium) }
    TextButton({ st.store.nameAsked = true; st.needName = false }, Modifier.align(Alignment.CenterHorizontally)) { Text("Skip for now", color = p.muted) }
  }
}

@Composable
fun FreeLlmWindow(st: AppState) {
  val p = LocalPal.current
  val clip = androidx.compose.ui.platform.LocalClipboardManager.current
  var key by remember { mutableStateOf<String?>(null) }
  var token by remember { mutableStateOf<String?>(null) }
  var show by remember { mutableStateOf(false) }
  var err by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(Engine.state) {
    if (Engine.state != "ready") return@LaunchedEffect
    try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { key = FlApi.apiKey(st.store); token = FlApi.dashboardToken(st.store) } } catch (e: Exception) { err = e.message ?: "Couldn't reach FreeLLMAPI" }
  }
  if (Engine.state != "ready") { Text("FreeLLMAPI is still starting. Open Terminal to watch its progress.", color = p.muted, fontSize = 15.sp, modifier = Modifier.padding(20.dp)); return }
  Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).clip(rs(16)).background(p.surface).padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text("Your API key", color = p.muted, fontSize = 12.sp)
        Text(key?.let { if (show) it else "•".repeat(14) + it.takeLast(4) } ?: (err ?: "Loading"), color = p.text, fontSize = 14.sp, maxLines = 1, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
      }
      IconButton({ show = !show }) { Lucide(if (show) "eye-off" else "eye", p.text, 20.dp) }
      IconButton({ key?.let { clip.setText(androidx.compose.ui.text.AnnotatedString(it)); st.notice = "API key copied" } }) { Lucide("copy", p.text, 20.dp) }
    }
    if (token != null) WebPane("http://127.0.0.1:3001/", Modifier.fillMaxSize(), hosts = setOf("127.0.0.1", "localhost"), token = token)
  }
}

@Composable
fun Home(st: AppState) {
  val p = LocalPal.current
  val drawer = rememberDrawerState(DrawerValue.Closed)
  val scope = rememberCoroutineScope()
  var selecting by remember { mutableStateOf(false) }
  val picked = remember { mutableStateListOf<String>() }
  SideEffect { Browse.openBrowser = { st.openWin(Win("browser", "browser", "Browser", "globe")) } }
  var screen by remember { mutableStateOf(0) }
  var settingsTab by remember { mutableStateOf(0) }
  var win by remember { mutableStateOf(0) }
  var winTab by remember { mutableStateOf(0) }
  var tools by remember { mutableStateOf(false) }
  val ctxH = androidx.compose.ui.platform.LocalContext.current
  val openFile = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { u -> u?.let { st.view(Docs.open(ctxH, it)) } }
  var q by remember { mutableStateOf("") }
  var renaming by remember { mutableStateOf<Chat?>(null) }
  var editing by remember { mutableStateOf<Project?>(null) }
  var pName by remember { mutableStateOf("") }
  var pIns by remember { mutableStateOf("") }
  var showProj by remember { mutableStateOf(true) }
  var newName by remember { mutableStateOf("") }
  ModalNavigationDrawer(drawerState = drawer, gesturesEnabled = screen == 0, drawerContent = {
    ModalDrawerSheet(drawerContainerColor = p.surface, modifier = Modifier.width(310.dp)) {
      Column(Modifier.fillMaxHeight().statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Logo(36.dp); Spacer(Modifier.width(12.dp)); Text("Nexa", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)); IconButton({ scope.launch { drawer.close() } }) { Lucide("x", p.text, 22.dp) } }
        Spacer(Modifier.height(16.dp))
        SearchBox("Search", q) { q = it }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
          Text("PROJECTS", color = p.muted, fontSize = 12.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
          Row(Modifier.clip(rs(40)).pressable { editing = Project(id = "", name = ""); pName = ""; pIns = "" }.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Lucide("plus", p.text, 16.dp); Spacer(Modifier.width(4.dp)); Text("New project", color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
          }
        }
        if (st.projects.isEmpty()) Text("Group chats that share instructions.", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp, bottom = 10.dp))
        st.projects.forEach { pr ->
          var open by remember(pr.id) { mutableStateOf(false) }
          val inside = st.chats.filter { it.project == pr.id }
          Column(Modifier.fillMaxWidth().animateContentSize(tween(360, easing = NxEase))) {
            Row(Modifier.fillMaxWidth().clip(rs(14)).pressable { open = !open }.padding(start = 12.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
              Lucide("folder", p.muted, 18.dp); Spacer(Modifier.width(12.dp))
              Text(pr.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
              var pmenu by remember { mutableStateOf(false) }
              Box {
                Box(Modifier.size(44.dp).clip(rs(40)).pressable { pmenu = true }, contentAlignment = Alignment.Center) { Lucide("ellipsis", p.muted, 20.dp) }
                DropdownMenu(pmenu, { pmenu = false }, shape = rs(18), containerColor = androidx.compose.ui.graphics.lerp(p.bg, if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black, 0.12f)) {
                  MenuRow("plus", "New chat", false) { pmenu = false; st.newChat(pr.id); screen = 0; scope.launch { drawer.close() } }
                  MenuRow("pencil", "Rename or edit", false) { pmenu = false; editing = pr; pName = pr.name; pIns = pr.instructions }
                  MenuRow("folder", "Open workspace", false) { pmenu = false; Work.useProject(pr.id); st.openWin(Win("code", "code", "Workspace", "folder")); scope.launch { drawer.close() } }
                  MenuRow("trash", "Delete", true) { pmenu = false; st.confirm("Delete project?", "\"${pr.name}\" is removed. Its chats stay.", "Delete") { st.deleteProject(pr) } }
                }
              }
            }
            if (open) {
              Row(Modifier.fillMaxWidth().padding(start = 24.dp).clip(rs(12)).pressable { st.newChat(pr.id); screen = 0; scope.launch { drawer.close() } }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Lucide("plus", p.text, 16.dp); Spacer(Modifier.width(10.dp)); Text("New chat in " + pr.name, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
              }
              inside.forEach { c ->
                ChatRow(st, c, 24, selecting, c.id in picked, { if (c.id in picked) picked.remove(c.id) else picked.add(c.id) }, { selecting = true; if (c.id !in picked) picked.add(c.id) },
                  { st.open(c); screen = 0; scope.launch { drawer.close() } }, { renaming = c; newName = c.title })
              }
            }
          }
        }
        Spacer(Modifier.height(10.dp))
        Text("RECENT", color = p.muted, fontSize = 12.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
        val shown = st.chats.filter { (q.isNotBlank() || st.projectOf(it) == null) && (q.isBlank() || it.title.contains(q, true) || it.msgs.any { m -> m.text.contains(q, true) }) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          itemsIndexed(shown, key = { _, it -> it.id }) { idx, c ->
            Box(Modifier.enter(minOf(idx, 8) * 35, dxDp = -10f)) {
              ChatRow(st, c, 0, selecting, c.id in picked, { if (c.id in picked) picked.remove(c.id) else picked.add(c.id) }, { selecting = true; if (c.id !in picked) picked.add(c.id) },
                { st.open(c); screen = 0; scope.launch { drawer.close() } }, { renaming = c; newName = c.title })
            }
          }
        }
        androidx.compose.animation.AnimatedVisibility(selecting, enter = androidx.compose.animation.fadeIn(tween(260, easing = NxEase)) + androidx.compose.animation.expandVertically(tween(320, easing = NxEase)), exit = androidx.compose.animation.fadeOut(tween(200, easing = NxEase)) + androidx.compose.animation.shrinkVertically(tween(280, easing = NxEase))) { Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Box(Modifier.weight(1f).height(46.dp).clip(rs(40)).background(androidx.compose.ui.graphics.lerp(p.card, if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black, 0.12f)).pressable { selecting = false; picked.clear() }, contentAlignment = Alignment.Center) { Text("Cancel", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
          Box(Modifier.weight(1f).height(46.dp).clip(rs(40)).background(DangerRed.copy(alpha = if (picked.isEmpty()) 0.3f else 1f)).pressable {
            if (picked.isNotEmpty()) { val ids = picked.toList(); st.deleteMany(ids); selecting = false; picked.clear()  }
          }, contentAlignment = Alignment.Center) { Text("Delete" + if (picked.isEmpty()) "" else " (" + picked.size + ")", color = androidx.compose.ui.graphics.Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
        } }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().height(52.dp).clip(rs(40)).background(p.accent).pressable { st.newChat(); screen = 0; scope.launch { drawer.close() } }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
          Lucide("plus", p.onAccent, 20.dp); Spacer(Modifier.width(8.dp)); Text("New chat", color = p.onAccent, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(8.dp))
        Spacer(Modifier.height(1.dp))
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).clip(rs(14)).pressable { settingsTab = 3; screen = 1; scope.launch { drawer.close() } }.padding(vertical = 6.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
          Box(Modifier.size(40.dp).clip(rs(48)).background(p.accent), contentAlignment = Alignment.Center) { Text((st.store.name.firstOrNull()?.uppercase() ?: "?"), color = p.onAccent, fontSize = 18.sp, fontWeight = FontWeight.Medium) }
          Spacer(Modifier.width(12.dp))
          Column(Modifier.weight(1f)) { Text(st.store.name.ifBlank { "Your profile" }, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1); Text("Add what you like", color = p.muted, fontSize = 13.sp) }
          IconButton({ st.openWin(Win("gws", "gws", "All workspaces", "folder")); scope.launch { drawer.close() } }) { Lucide("folder", p.text, 22.dp) }
          IconButton({ settingsTab = 0; screen = 1; scope.launch { drawer.close() } }) { Lucide("sliders-horizontal", p.text, 22.dp) }
        }
      }
    }
  }) {
    Box(Modifier.fillMaxSize()) {
      AnimatedContent(screen, transitionSpec = { val fwd = targetState > initialState; (slideInHorizontally(tween(460, easing = NxEase)) { if (fwd) it else -it / 3 } + fadeIn(tween(300))) togetherWith (slideOutHorizontally(tween(460, easing = NxEase)) { if (fwd) -it / 3 else it } + fadeOut(tween(240))) }, label = "screen") { sc ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Box(Modifier.widthIn(max = 760.dp).fillMaxSize()) { when (sc) { 1 -> SettingsScreen(st, settingsTab, { win = 4 }, { win = 6 }, { win = 7 }) { screen = 0 }; else -> ChatScreen(st, { scope.launch { drawer.open() } }, { tools = !tools }, tools) } } }
      }
      run {
        val dockOn = screen == 0 && st.projectOf(st.current) != null && !tools
        val tone = if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
        val dn = androidx.compose.ui.platform.LocalDensity.current
        val cfg = androidx.compose.ui.platform.LocalConfiguration.current
        val pop = remember { androidx.compose.animation.core.Animatable(0f) }
        val dx = remember { androidx.compose.animation.core.Animatable(0f) }
        val dy = remember { androidx.compose.animation.core.Animatable(0f) }
        val itemPop = remember { List(3) { androidx.compose.animation.core.Animatable(0f) } }
        val imePx = WindowInsets.ime.getBottom(dn).toFloat()
        val lift by animateFloatAsState(imePx / 2f, tween(340, easing = NxEase), label = "dockLift")
        LaunchedEffect(dockOn) {
          coroutineScope {
            if (dockOn) {
              launch { pop.animateTo(1f, spring(0.62f, 230f)) }
              itemPop.forEachIndexed { i, a -> launch { delay(110L + 75L * i); a.animateTo(1f, spring(0.55f, 360f)) } }
            } else {
              itemPop.forEach { a -> launch { a.animateTo(0f, tween(150, easing = NxEase)) } }
              launch { pop.animateTo(0f, tween(300, easing = NxEase)) }
            }
          }
        }
        if (pop.value > 0.003f) {
          val maxX = (cfg.screenWidthDp - 64) * dn.density; val maxY = (cfg.screenHeightDp / 2f - 120) * dn.density
          Column(Modifier.align(Alignment.CenterEnd).padding(end = 6.dp)
            .offset { androidx.compose.ui.unit.IntOffset(dx.value.toInt(), (dy.value - lift).toInt()) }
            .graphicsLayer { val v = pop.value; translationX = (1f - v.coerceAtMost(1f)) * (size.width + 30.dp.toPx()); scaleX = 0.55f + 0.45f * v; scaleY = 0.55f + 0.45f * v; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f); alpha = (v * 3f).coerceIn(0f, 1f) }
            .pointerInput(Unit) { detectDragGestures(onDragEnd = { scope.launch { val tx = if (dx.value < -maxX / 2f) -maxX else 0f; launch { dx.animateTo(tx, spring(0.8f, 320f)) } } }) { c, d -> c.consume(); scope.launch { dx.snapTo((dx.value + d.x).coerceIn(-maxX, 0f)); dy.snapTo((dy.value + d.y).coerceIn(-maxY, maxY)) } } }
            .depth(12, rs(24)).clip(rs(24)).background(androidx.compose.ui.graphics.lerp(p.bg, tone, 0.16f)).padding(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(Triple("folder", "code", "Workspace"), Triple("terminal", "shell", "Shell"), Triple("globe", "browser", "Browser")).forEachIndexed { i, (ic, id, ttl) ->
              val on = st.wins.any { it.id == id }
              Box(Modifier.size(44.dp).graphicsLayer { val v = itemPop[i].value; scaleX = v; scaleY = v; alpha = v.coerceIn(0f, 1f) }.clip(rs(18)).background(if (on) androidx.compose.ui.graphics.lerp(p.bg, tone, 0.3f) else androidx.compose.ui.graphics.Color.Transparent).pressable { st.toggleWin(Win(id, id, ttl, ic)) }, contentAlignment = Alignment.Center) { Lucide(ic, p.text, 22.dp) }
            }
          }
        }
      }
      androidx.compose.animation.AnimatedVisibility(tools && screen == 0, Modifier.fillMaxSize(),
        enter = fadeIn(tween(260, easing = NxEase)) + androidx.compose.animation.scaleIn(tween(440, easing = NxEase), initialScale = 0.12f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f)),
        exit = fadeOut(tween(320, delayMillis = 60, easing = NxEase)) + androidx.compose.animation.scaleOut(tween(400, easing = NxEase), targetScale = 0.12f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f))) { Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { tools = false })
        Column(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 56.dp, end = 8.dp, start = 100.dp).shadow(20.dp, rs(28)).clip(rs(28)).background(androidx.compose.ui.graphics.lerp(p.bg, if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black, 0.1f)).heightIn(max = 600.dp).verticalScroll(rememberScrollState()).padding(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) { Text("Tools", color = p.muted, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 6.dp)); IconButton({ tools = false }) { Lucide("x", p.text, 22.dp) } }
          Spacer(Modifier.height(8.dp))
          val items = listOf(Triple("ghost", if (st.incognito) "Incognito on" else "Incognito", 1), Triple("puzzle", "Skills & plugins", 3), Triple("plug", "Connectors", 2), Triple("github", "GitHub", 30), Triple("shield", "Link safety", 31))
          Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) { items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
              row.forEach { (ic, label, id) ->
                Column(Modifier.weight(1f).height(92.dp).clip(rs(20)).background(androidx.compose.ui.graphics.lerp(p.bg, if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black, 0.2f)).pressable {
                  tools = false
                  when (id) {
                    0 -> st.openWin(Win("code", "code", "Workspace", "folder"))
                    8 -> st.openWin(Win("shell", "shell", "Shell", "terminal"))
                    9 -> st.openWin(Win("browser", "browser", "Browser", "globe"))
                    30 -> st.ghDialog = true
                    31 -> st.vtDialog = true
                    33 -> st.assistDialog = true
                    32 -> st.openWin(Win("gws", "gws", "All workspaces", "folder"))
                    20 -> st.starter = "Write a well-structured document about "
                    21 -> st.starter = "Make a presentation with real images and a clear design about "
                    22 -> st.starter = "Create an image of "
                    23 -> st.starter = "Trim or edit the video I attach: "
                    24 -> st.starter = "Research this carefully with sources and write up what you find: "
                    1 -> st.toggleIncognito()
                    else -> { win = id; if (id == 3) winTab = 0 }
                  }
                }.padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) { Lucide(ic, p.text, 24.dp); Text(label, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
              }
              if (row.size == 1) Spacer(Modifier.weight(1f))
            }
          } }
        }
      } }
      if (win != 0 && screen == 0 || win != 0 && screen == 1) {
        val title = when (win) { 2 -> "Connectors"; 3 -> "Skills & plugins"; 4 -> "Terminal"; 7 -> "FreeLLMAPI"; else -> "Provider keys" }
        val icon = when (win) { 2 -> "plug"; 3 -> "puzzle"; 4 -> "code"; 7 -> "cpu"; else -> "key-round" }
        key(win) {
          FloatingWindow(title, icon, { win = 0 }) {
            CompositionLocalProvider(LocalInWindow provides true) {
              when (win) {
                2 -> ConnectorsScreen(st) { win = 0 }
                3 -> Column(Modifier.fillMaxSize()) {
                  Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).clip(rs(16)).background(p.surface).padding(4.dp)) {
                    listOf("Discover", "Installed (${st.skills.size})").forEachIndexed { i, l ->
                      Box(Modifier.weight(1f).clip(rs(12)).background(if (winTab == i) p.card else androidx.compose.ui.graphics.Color.Transparent).pressable { winTab = i }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) { Text(l, color = if (winTab == i) p.text else p.muted, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
                    }
                  }
                  Box(Modifier.weight(1f)) { if (winTab == 0) DiscoverScreen(st) { win = 0 } else SkillsScreen(st) { win = 0 } }
                }
                4 -> LogScreen { win = 0 }
                7 -> FreeLlmWindow(st)
                else -> KeysScreen(st) { win = 0 }
              }
            }
          }
        }
      }
    }
  }
  st.wins.toList().forEachIndexed { i, w -> key(w.id) { FloatingWindow(w.title, w.icon, { st.closeWin(w.id) }, slot = i, closeNow = w.id in st.closing) { CompositionLocalProvider(LocalInWindow provides true) { WinContent(st, w) } } } }
  editing?.let { e ->
    AlertDialog(onDismissRequest = { editing = null }, title = { Text(if (e.id.isEmpty()) "New project" else "Edit project") },
      text = { Column { Field("Name", pName) { pName = it }
        TextField(pIns, { pIns = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp), label = { Text("Instructions for every chat") }, shape = rs(14), colors = flatTextColors(p)) } },
      confirmButton = { TextButton({ st.saveProject(e.id.ifEmpty { null }, pName, pIns); if (pName.isNotBlank()) editing = null }) { Text("Save") } }, dismissButton = { TextButton({ editing = null }) { Text("Cancel") } })
  }
  renaming?.let { c ->
    AlertDialog(onDismissRequest = { renaming = null }, title = { Text("Rename chat") }, text = { Field("Name", newName) { newName = it } },
      confirmButton = { TextButton({ st.rename(c, newName); renaming = null }) { Text("Save") } }, dismissButton = { TextButton({ renaming = null }) { Text("Cancel") } })
  }
}

@Composable
fun ChatScreen(st: AppState, openDrawer: () -> Unit, openTools: () -> Unit, toolsOpen: Boolean = false) {
  val p = LocalPal.current
  val c = st.current
  val list = rememberLazyListState()
  val gridAlpha by androidx.compose.animation.core.animateFloatAsState(if (toolsOpen) 0f else 1f, tween(300, easing = NxEase), label = "gi")
  var text by remember(c.id) { mutableStateOf(st.draftFor(c.id)) }
  LaunchedEffect(st.starter) { st.starter?.let { text = it; st.starter = null } }
  LaunchedEffect(text) { st.setDraft(c.id, text) }
  val hello = remember(c.id) { Greetings.pick(st.store.name) }
  val total = c.msgs.sumOf { it.text.length }
  val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetMultipleContents()) { st.attach(it) }
  val pickImg = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetMultipleContents()) { st.attach(it) }
  val voice = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
    val t = r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
    if (t != null) text = (text + " " + t).trim()
  }
  var stick by remember { mutableStateOf(true) }
  LaunchedEffect(list) { snapshotFlow { list.isScrollInProgress to list.canScrollForward }.collect { (moving, more) -> if (moving && more) stick = false else if (!more) stick = true } }
  LaunchedEffect(c.msgs.size) { stick = true }
  LaunchedEffect(c.msgs.size, total) { if (stick && c.msgs.isNotEmpty()) { list.scrollToItem(c.msgs.size - 1); list.dispatchRawDelta(100000f) } }

  Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding().statusBarsPadding()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton(openDrawer) { Lucide("menu", p.text, 24.dp) }
      Column(Modifier.weight(1f).padding(start = 4.dp)) {
        Text(if (c.msgs.isEmpty()) "New chat" else c.title, color = p.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        if (st.incognito) Text("Incognito", color = p.muted, fontSize = 13.sp, maxLines = 1)
      }
      Box {
        IconButton(openTools) { Lucide("layout-grid", p.text, 24.dp, Modifier.graphicsLayer { alpha = gridAlpha }) }
        if (Engine.state != "ready") Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp).size(9.dp).clip(rs(48)).background(androidx.compose.ui.graphics.Color(0xFFE5534B)))
      }
    }
    if (c.msgs.isEmpty()) {
      val glow = if (p.dark) 0.16f else 0.3f
      val drift by rememberInfiniteTransition(label = "glow").animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "drift")
      Column(Modifier.weight(1f).fillMaxWidth().drawBehind {
        val w = size.width; val h = size.height
        fun blob(cx: Float, cy: Float, col: Long, k: Float) { val r = w * 0.42f * (1f + 0.14f * k)
          drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(androidx.compose.ui.graphics.Color(col).copy(alpha = glow), androidx.compose.ui.graphics.Color.Transparent), Offset(cx, cy), r), r, Offset(cx, cy)) }
        blob(w * (0.30f + 0.05f * drift), h * 0.55f, 0xFF9AD0FF, drift); blob(w * (0.52f - 0.04f * drift), h * (0.48f + 0.02f * drift), 0xFFFFB38A, 1f - drift); blob(w * (0.74f - 0.05f * drift), h * 0.56f, 0xFFC6A8FF, drift)
      }.padding(horizontal = 24.dp), verticalArrangement = Arrangement.Center) {
        Logo(56.dp, Modifier.enter(0, dyDp = 14f)); Spacer(Modifier.height(26.dp))
        Text(hello, color = p.text, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Medium, style = androidx.compose.ui.text.TextStyle(lineBreak = androidx.compose.ui.text.style.LineBreak.Heading), modifier = Modifier.enter(90, dyDp = 14f))
      }
    } else {
      Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(Modifier.fillMaxSize().fadeEdges(20.dp), state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
          items(c.msgs.size) { i -> Appear(i >= c.msgs.size - 2, c.msgs[i].role == "user") { Bubble(c.msgs[i], st.busyHere && i == c.msgs.lastIndex, !st.busy && i == c.msgs.lastIndex && c.msgs[i].role == "assistant") { st.regenerate() } } }
        }
        Box(Modifier.fillMaxWidth().height(28.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(p.bg, androidx.compose.ui.graphics.Color.Transparent))))
      }
    }
    st.error?.let { LaunchedEffect(it) { kotlinx.coroutines.delay(4000); if (st.error == it) st.error = null }; Text(it, color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
    QuotaBanner(st)
    val sq = if (text.startsWith("/") && !text.contains(' ')) text.drop(1) else null
    if (sq != null) {
      val hits = st.skills.filter { sq.isBlank() || it.name.contains(sq, true) || it.id.contains(sq, true) }.take(4)
      val cmds = Cmds.all.filter { sq.isBlank() || it.name.startsWith(sq, true) }.take(if (sq.isBlank()) 6 else 5)
      Column(Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).clip(rs(20)).background(p.surface)) {
        cmds.forEach { k ->
          Column(Modifier.fillMaxWidth().pressable { text = "/" + k.name + " " }.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("/" + k.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(k.desc, color = p.muted, fontSize = 13.sp, maxLines = 1)
          }
        }
        hits.forEach { s ->
          Column(Modifier.fillMaxWidth().pressable { st.slash = s; text = "" }.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("/" + s.id, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            if (s.desc.isNotBlank()) Text(s.desc, color = p.muted, fontSize = 13.sp, maxLines = 1)
          }
        }
        if (cmds.isEmpty() && hits.isEmpty()) Text("No command matches. Send it anyway and Nexa will work out what you mean.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
      }
    }
    var picker by remember { mutableStateOf(false) }
    var effMenu by remember { mutableStateOf(false) }
    if (picker) AlertDialog(onDismissRequest = { picker = false }, title = { Text("Model") }, text = { ModelPicker(st) }, confirmButton = { TextButton({ picker = false }) { Text("Done") } })
    if (st.pending.isNotEmpty() || st.slash != null) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      st.slash?.let { s -> Text("/" + s.id + "  ×", color = p.onAccent, fontSize = 13.sp, maxLines = 1, modifier = Modifier.clip(rs(40)).background(p.accent).pressable { st.slash = null }.padding(horizontal = 14.dp, vertical = 8.dp)) }
      st.pending.toList().forEach { f ->
        val bmp = remember(f) { f.dataUrl?.let { u -> try { val by = android.util.Base64.decode(u.substringAfter(","), android.util.Base64.DEFAULT); android.graphics.BitmapFactory.decodeByteArray(by, 0, by.size)?.asImageBitmap() } catch (e: Exception) { null } } }
        if (bmp != null) Box(Modifier.size(76.dp).clip(rs(16))) {
          Image(bmp, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
          Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp).clip(rs(24)).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f)).pressable { st.pending.remove(f) }, contentAlignment = Alignment.Center) { Lucide("x", androidx.compose.ui.graphics.Color.White, 14.dp) }
        } else Text(f.name.take(22) + "  ×", color = p.text, fontSize = 13.sp, maxLines = 1, modifier = Modifier.clip(rs(40)).background(p.surface).pressable { st.pending.remove(f) }.padding(horizontal = 14.dp, vertical = 8.dp))
      }
    }
    val tone = if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
    val inputBg = androidx.compose.ui.graphics.lerp(p.bg, tone, 0.09f).copy(alpha = 0.6f)
    val btnBg = androidx.compose.ui.graphics.lerp(p.bg, tone, 0.2f)
    var focused by remember { mutableStateOf(false) }
    val focusMgr = androidx.compose.ui.platform.LocalFocusManager.current
    val expanded = focused
    val startPad by androidx.compose.animation.core.animateDpAsState(if (expanded) 6.dp else 54.dp, spring(0.8f, 420f), label = "sp")
    val endPad by androidx.compose.animation.core.animateDpAsState(if (expanded) 6.dp else 104.dp, spring(0.8f, 420f), label = "ep")
    val rowGap by androidx.compose.animation.core.animateDpAsState(if (expanded) 58.dp else 0.dp, spring(0.8f, 420f), label = "rg")
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp).shadow(if (p.dark) 0.dp else 8.dp, rs(28), ambientColor = p.accent.copy(alpha = 0.25f), spotColor = p.accent.copy(alpha = 0.25f)).clip(rs(28)).background(inputBg).animateContentSize(spring(0.85f, 400f), alignment = Alignment.BottomCenter)) {
      Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = startPad, end = endPad, top = 10.dp, bottom = 10.dp), contentAlignment = Alignment.CenterStart) {
          if (text.isEmpty()) Text("Message", color = p.muted, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 10.dp))
          BasicTextField(text, { text = it }, Modifier.fillMaxWidth().padding(horizontal = 10.dp).onFocusChanged { focused = it.isFocused }.onPreviewKeyEvent { e -> if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == androidx.compose.ui.input.key.Key.Enter && (e.isCtrlPressed || e.isMetaPressed) && text.isNotBlank()) { st.send(text); text = ""; focusMgr.clearFocus(); true } else false }, textStyle = TextStyle(color = p.text, fontSize = 16.sp), cursorBrush = SolidColor(p.accent), maxLines = 6,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences))
        }
        Spacer(Modifier.height(rowGap))
      }
      Row(Modifier.align(Alignment.BottomStart).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box {
          Box(Modifier.size(44.dp).clip(rs(40)).background(btnBg).pressable { menu = true }, contentAlignment = Alignment.Center) { Lucide("plus", p.text, 22.dp) }
          DropdownMenu(menu, { menu = false }, shape = rs(20), containerColor = btnBg) {
            DropdownMenuItem({ Text("Voice call", color = p.text) }, { menu = false; st.callOn = true }, leadingIcon = { Lucide("phone", p.text, 20.dp) })
            DropdownMenuItem({ Text("Add image", color = p.text) }, { menu = false; pickImg.launch("image/*") }, leadingIcon = { Lucide("image", p.text, 20.dp) })
            DropdownMenuItem({ Text("Add file", color = p.text) }, { menu = false; pick.launch("*/*") }, leadingIcon = { Lucide("paperclip", p.text, 20.dp) })
            DropdownMenuItem({ Text("Model", color = p.text) }, { menu = false; picker = true }, leadingIcon = { Lucide("layers", p.text, 20.dp) })
          }
        }
        AnimatedVisibility(expanded, enter = fadeIn(tween(220)) + expandHorizontally(spring(0.85f, 420f)), exit = fadeOut(tween(120)) + shrinkHorizontally(tween(200))) {
          Box {
            Row(Modifier.padding(start = 8.dp).height(44.dp).clip(rs(40)).background(btnBg).pressable { effMenu = true }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
              Text(st.model.substringAfterLast('/').take(16).ifBlank { "auto" }.replaceFirstChar { it.uppercase() }, color = p.text, fontSize = 14.sp, maxLines = 1)
              Text("  " + st.effort.replaceFirstChar { it.uppercase() }, color = p.muted, fontSize = 14.sp, maxLines = 1)
            }
            DropdownMenu(effMenu, { effMenu = false }, shape = rs(20), containerColor = p.card) {
              listOf("auto", "low", "medium", "high").forEach { e -> DropdownMenuItem({ Text(e.replaceFirstChar { it.uppercase() }, color = if (st.effort == e) p.accent else p.text) }, { st.pickEffort(e); effMenu = false }) }
              DropdownMenuItem({ Text("Choose model", color = p.text) }, { effMenu = false; picker = true })
            }
          }
        }
      }
      Row(Modifier.align(Alignment.BottomEnd).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(rs(40)).pressable {
          try { voice.launch(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))
          } catch (e: Exception) { st.notice = "Voice input isn't available on this phone" }
        }, contentAlignment = Alignment.Center) { Lucide("mic", p.text, 22.dp) }
        Spacer(Modifier.width(6.dp))
        val typed = text.isNotBlank() || st.pending.isNotEmpty()
        val ready = st.busyHere || typed
        val stopMode = st.busyHere && !typed
        Box(Modifier.size(44.dp).clip(rs(48)).background(if (ready) oklabBrush(p.accent, oklabMix(p.accent, if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black, 0.22f)) else androidx.compose.ui.graphics.SolidColor(p.muted.copy(alpha = 0.35f)).let { androidx.compose.ui.graphics.Brush.linearGradient(listOf(p.muted.copy(alpha = 0.35f), p.muted.copy(alpha = 0.35f))) }, rs(48)).pressable {
          if (stopMode) st.stop() else if (st.busy && !st.busyHere) st.notice = "Nexa is still working in another chat" else if (typed) { st.send(text); text = ""; focusMgr.clearFocus() }
        }, contentAlignment = Alignment.Center) {
          AnimatedContent(stopMode, transitionSpec = { (fadeIn(tween(240, easing = NxEase)) + androidx.compose.animation.scaleIn(tween(300, easing = NxEase), initialScale = 0.4f)) togetherWith (fadeOut(tween(110)) + androidx.compose.animation.scaleOut(tween(160), targetScale = 0.4f)) }, label = "sendicon") { b ->
            if (b) Box(Modifier.size(14.dp).clip(rs(3)).background(p.onAccent)) else Lucide("arrow-up", if (ready) p.onAccent else p.card, 22.dp)
          }
        }
      }
    }
  }
}

@Composable
fun Bubble(m: Msg, live: Boolean, canRetry: Boolean, onRetry: () -> Unit) {
  val p = LocalPal.current
  val clip = androidx.compose.ui.platform.LocalClipboardManager.current
  if (m.role == "user") {
    val shape = rs(18)
    var exp by remember { mutableStateOf(false) }
    val imgRe = remember { Regex("\\[\\[img:(.+?)]]") }
    val imgs = remember(m.text) { imgRe.findAll(m.text).map { it.groupValues[1] }.toList() }
    val body = remember(m.text) { m.text.replace(imgRe, "").trim() }
    val ctxI = androidx.compose.ui.platform.LocalContext.current
    val openI = LocalOpenDoc.current
    val long = body.length > 400 || body.count { it == '\n' } > 7
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
      if (imgs.isNotEmpty()) Row(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        imgs.forEach { n ->
          val f = remember(n) { java.io.File(ctxI.filesDir, "chatimg/$n") }
          val bm = remember(n) { try { android.graphics.BitmapFactory.decodeFile(f.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap() } catch (e: Exception) { null } }
          if (bm != null) Image(bm, null, Modifier.size(120.dp).clip(rs(18)).pressable { openI(Docs.fromFile(ctxI, f)) }, contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        }
      }
      var umenu by remember { mutableStateOf(false) }
      if (body.isNotEmpty()) Box { Column(Modifier.widthIn(max = 320.dp).clip(shape).background(p.surface).pressableLong({ umenu = true }) { }.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(body, color = p.text, fontSize = 16.sp, lineHeight = 24.sp, maxLines = if (exp || !long) Int.MAX_VALUE else 8, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        if (long) Text(if (exp) "Show less" else "Show more", color = p.muted, fontSize = 14.sp, modifier = Modifier.pressable { exp = !exp }.padding(top = 8.dp))
      }
        DropdownMenu(umenu, { umenu = false }, shape = rs(18), containerColor = androidx.compose.ui.graphics.lerp(p.bg, if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black, 0.12f)) {
          MenuRow("refresh-cw", "Resend", false) { umenu = false; Holder.s?.let { if (!it.busy) it.send(body) } }
          MenuRow("copy", "Copy", false) { umenu = false; clip.setText(androidx.compose.ui.text.AnnotatedString(body)) }
          MenuRow("share", "Share", false) { umenu = false; ctxI.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, body) }, "Share")) }
        }
      }
    }
    return
  }
  if (m.text.isEmpty() && m.trace.isEmpty() && live) { Row(verticalAlignment = Alignment.CenterVertically) { TypingDots(); Spacer(Modifier.width(8.dp)); Text(rememberVerb(Holder.s?.activity), color = p.muted, fontSize = 14.sp) }; return }
  Column {
    if (m.trace.isNotEmpty()) TraceBlock(m.trace, live)
    val fileRe = remember { Regex("\\[\\[file:(.+?)]]") }
    val parts = remember(m.text) { m.text.split(fileRe).map { it.trim() } }
    val files = remember(m.text) { fileRe.findAll(m.text).map { it.groupValues[1] }.distinct().toList() }
    MdText(parts.filter { it.isNotEmpty() }.joinToString("\n\n"))
    files.forEach { FileCard(it) }
    if (!live) Row(Modifier.padding(top = 2.dp)) {
      val ctxA = androidx.compose.ui.platform.LocalContext.current
      val plain = m.text.replace(fileRe, "").trim()
      Box(Modifier.size(40.dp).clip(rs(40)).pressable { clip.setText(androidx.compose.ui.text.AnnotatedString(plain)) }, contentAlignment = Alignment.Center) { Lucide("copy", p.muted, 19.dp) }
      Box(Modifier.size(40.dp).clip(rs(40)).pressable { ctxA.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, plain) }, "Share")) }, contentAlignment = Alignment.Center) { Lucide("share", p.muted, 19.dp) }
      Box(Modifier.size(40.dp).clip(rs(40)).pressable { try { ctxA.startActivity(android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:63gamerxd@gmail.com")).putExtra(android.content.Intent.EXTRA_SUBJECT, "Nexa report: harmful or inappropriate reply").putExtra(android.content.Intent.EXTRA_TEXT, "Why I am reporting this reply:\n\n\n---- Reply ----\n" + plain.take(3000))) } catch (e: Exception) { Holder.s?.notice = "No email app found. Write to 63gamerxd@gmail.com" } }, contentAlignment = Alignment.Center) { Lucide("flag", p.muted, 19.dp) }
      if (canRetry) Box(Modifier.size(40.dp).clip(rs(40)).pressable(onRetry), contentAlignment = Alignment.Center) { Lucide("refresh-cw", p.muted, 19.dp) }
    }
  }
}

@Composable
fun SettingsScreen(st: AppState, initialTab: Int, openLog: () -> Unit, openKeys: () -> Unit, openDash: () -> Unit, back: () -> Unit) {
  val p = LocalPal.current
  var ps by remember { mutableStateOf(st.store.providers) }
  var name by remember { mutableStateOf(st.store.name) }
  val pickBg = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { u -> u?.let { st.setBackground(it) } }
  var doc by remember { mutableStateOf<String?>(null) }
  var tab by remember { mutableStateOf(initialTab) }
  fun save() { st.store.providers = ps; if (name != st.store.name) st.saveName(name) { why -> if (why != null) st.notice = why } }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text("Settings", color = p.text, fontSize = 24.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 6.dp))
      IconButton({ save(); back() }) { Lucide("x", p.text, 24.dp) }
    }
    Spacer(Modifier.height(12.dp))
    SlidingTabs(listOf("Theme" to "palette", "Models" to "cpu", "Memory" to "folder", "Profile" to "user", "Usage" to "activity", "Nexa" to "sparkles"), tab) { tab = it }
    Spacer(Modifier.height(20.dp))
    AnimatedContent(tab, transitionSpec = { val dir = if (targetState > initialState) 1 else -1; (fadeIn(tween(300, easing = NxEase)) + androidx.compose.animation.slideInHorizontally(tween(340, easing = NxEase)) { dir * 70 }) togetherWith (fadeOut(tween(120))) }, label = "tabs") { tab -> Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) { when (tab) {
      0 -> {
        Text("Theme", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium); Spacer(Modifier.height(12.dp))
        Presets.chunked(3).forEach { row ->
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { pr ->
              val i = Presets.indexOf(pr); val sel = st.theme == i
              val pop = remember { Animatable(1f) }
              LaunchedEffect(sel) { if (sel) { pop.snapTo(0.93f); pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 420f)) } }
              Column(Modifier.weight(1f).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.clip(rs(20)).background(p.surface).pressable { st.pickTheme(i) }.padding(10.dp)) {
                Box(Modifier.fillMaxWidth().height(34.dp).clip(rs(10)).background(androidx.compose.ui.graphics.Color(pr.sb)).drawBehind {
                  val path = androidx.compose.ui.graphics.Path(); path.moveTo(size.width * 0.38f, size.height); path.lineTo(size.width * 0.62f, 0f); path.lineTo(size.width, 0f); path.lineTo(size.width, size.height); path.close()
                  drawPath(path, androidx.compose.ui.graphics.Color(if (i == 0) (if (p.dark) 0xFFECECEC else 0xFF0D0D0D) else pr.sa))
                })
                Spacer(Modifier.height(8.dp)); Text(pr.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
              }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
          }
          Spacer(Modifier.height(10.dp))
        }
        if (st.theme == 0) { Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("System" to 0, "Light" to 1, "Dark" to 2).forEach { (l, m) -> Chip(l, st.themeMode == m) { st.pickMode(m) } } } }
        Spacer(Modifier.height(22.dp))
        Text("Colours and shape", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium); Spacer(Modifier.height(12.dp))
        Text("Accent colour", color = p.muted, fontSize = 13.sp); Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
          Accents.forEachIndexed { i, (_, col) ->
            val sel = st.customAccent == 0 && st.accent == i
            Box(Modifier.size(38.dp).clip(rs(48)).background(if (i == 0) p.text else androidx.compose.ui.graphics.Color(col)).pressable { st.pickCustomAccent(0); st.pickAccent(i) })
          }
        }
        var accOpen by remember { mutableStateOf(false) }
        var which by remember { mutableStateOf(0) }
        Spacer(Modifier.height(10.dp))
        Chip(if (st.customAccent != 0 || st.customBg != 0) "Custom colours on" else "Custom colours", st.customAccent != 0 || st.customBg != 0 || accOpen) { accOpen = !accOpen }
        if (accOpen) {
          Spacer(Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("Accent", which == 0) { which = 0 }; Chip("Background", which == 1) { which = 1 } }
          if (which == 0) ColorPicker(st.customAccent, { st.pickCustomAccent(it) }, { st.pickCustomAccent(0) }) else ColorPicker(st.customBg, { st.pickCustomBg(it) }, { st.pickCustomBg(0) })
        }
        Spacer(Modifier.height(18.dp))
        Text("Corner roundness  ${(st.round * 100).toInt()}%", color = p.muted, fontSize = 13.sp)
        SoftSlider(st.round, { st.round = it }, 0f..1.6f, { st.pickRound(st.round) })
        Spacer(Modifier.height(10.dp))
        Text("Font", color = p.muted, fontSize = 13.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("geist" to "Geist", "system" to "System", "serif" to "Serif", "mono" to "Mono").forEach { (k, l) -> Chip(l, st.font == k) { st.pickFont(k) } } }
        val ctxF = androidx.compose.ui.platform.LocalContext.current
        val pickFont = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { u ->
          u?.let { try { ctxF.contentResolver.openInputStream(it)?.use { i -> java.io.File(ctxF.filesDir, "custom_font.ttf").outputStream().use { o -> i.copyTo(o) } }; st.pickFont("custom"); st.notice = "Custom font applied" } catch (e: Exception) { st.notice = "That font couldn't be loaded" } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip(if (st.font == "custom") "Custom font on" else "Custom font", st.font == "custom") { pickFont.launch("*/*") } }
        Spacer(Modifier.height(10.dp))
        val permNotif = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) { Text("Tell me when work is done", color = p.text, fontSize = 16.sp); Text("Sends a notification if Nexa finishes while the app is in the background.", color = p.muted, fontSize = 12.sp, lineHeight = 17.sp) }
          Switch(st.notifyOn, { v -> st.pickNotify(v); if (v && android.os.Build.VERSION.SDK_INT >= 33) permNotif.launch(android.Manifest.permission.POST_NOTIFICATIONS) }, colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = p.onAccent))
        }
        Spacer(Modifier.height(10.dp))
        Text("Background image", color = p.muted, fontSize = 13.sp)
        Row { TextButton({ pickBg.launch("image/*") }, contentPadding = PaddingValues(end = 16.dp)) { Text("Choose image", color = p.text) }
          if (st.bg != null) TextButton({ st.clearBg() }) { Text("Remove", color = p.muted) } }
        run {
          var bl by remember { mutableStateOf(st.store.bgBlur.toFloat()) }
          Text("Image blur  ${bl.toInt()}%" + if (st.bg == null) "  (choose an image first)" else "", color = p.muted, fontSize = 13.sp)
          SoftSlider(bl, { bl = it }, 0f..100f, { st.setBlur(bl.toInt()) })
        }
      }
      1 -> {
        Text("Model", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium); Spacer(Modifier.height(10.dp))
        ModelPicker(st)
        Spacer(Modifier.height(24.dp))
        Text("FreeLLMAPI", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Text("It runs inside this app and sets itself up. Only change the address or key if you know why.", color = p.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        ps.firstOrNull()?.let { fl ->
          Field("Address", fl.base) { v -> ps = listOf(fl.copy(base = v)) }
          Field("API key", fl.key, secret = true) { v -> ps = listOf(fl.copy(key = v)) }
        }
        Text("Engine: ${Engine.message}", color = p.muted, fontSize = 13.sp)
        TextButton({ save(); openKeys() }, contentPadding = PaddingValues(0.dp)) { Text("Provider keys", color = p.text) }
        TextButton({ save(); openDash() }, contentPadding = PaddingValues(0.dp)) { Text("Open FreeLLMAPI dashboard", color = p.text) }
        TextButton({ save(); openLog() }, contentPadding = PaddingValues(0.dp)) { Text("Engine log", color = p.text) }
      }
      2 -> MemoryTab(st)
      3 -> {
        Field("Your name", name) { name = it.filter { c -> c.isLetter() || c == ' ' }.take(40) }
        Text("Nexa uses your name in greetings and replies.", color = p.muted, fontSize = 13.sp)
        Spacer(Modifier.height(28.dp))
        TextButton({ doc = "Privacy Policy" }, contentPadding = PaddingValues(0.dp)) { Text("Privacy Policy", color = p.text) }
        TextButton({ doc = "Terms of Use" }, contentPadding = PaddingValues(0.dp)) { Text("Terms of Use", color = p.text) }
        TextButton({ doc = "Consumer Terms" }, contentPadding = PaddingValues(0.dp)) { Text("Consumer Terms", color = p.text) }
        TextButton({ doc = "Credits and licences" }, contentPadding = PaddingValues(0.dp)) { Text("Credits and licences", color = p.text) }
        TextButton({ st.confirm("Delete all data?", "This removes every chat, key and setting on this phone.", "Delete") { st.wipe() } }, contentPadding = PaddingValues(0.dp)) { Text("Delete all data", color = androidx.compose.ui.graphics.Color(0xFFD94F4F)) }
      }
      5 -> BehaviorTab(st)
      else -> UsageTab(st)
    } } }
    Spacer(Modifier.height(24.dp))
  }
  doc?.let { DocDialog(it, when (it) { "Privacy Policy" -> PRIVACY; "Consumer Terms" -> CONSUMER; "Credits and licences" -> CREDITS; else -> TERMS }) { doc = null } }
}

@Composable
fun Field(label: String, value: String, secret: Boolean = false, onChange: (String) -> Unit) {
  val p = LocalPal.current
  TextField(value, onChange, Modifier.fillMaxWidth().padding(bottom = 12.dp), label = { Text(label) }, singleLine = true, visualTransformation = if (secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None, shape = rs(14),
    colors = flatTextColors(p))
}

@Composable
fun PulseLogo(size: androidx.compose.ui.unit.Dp) {
  val a by rememberInfiniteTransition(label = "t").animateFloat(0.35f, 1f, infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "a")
  Logo(size, Modifier.graphicsLayer { alpha = a })
}

@Composable
fun SkillsScreen(st: AppState, back: () -> Unit) {
  val p = LocalPal.current
  var url by remember { mutableStateOf("") }
  var name by remember { mutableStateOf("") }
  var body by remember { mutableStateOf("") }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (!LocalInWindow.current) { IconButton(back) { Lucide("arrow-left", p.text, 24.dp) }
      Text("Skills", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium) }
    }
    Text("Skills are instructions Nexa follows. They never run code.", color = p.muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = 10.dp))
    st.skills.forEach { s ->
      val shape = rs(16)
      Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(shape).background(p.surface).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconTile("sparkles", 40.dp); Spacer(Modifier.width(12.dp))
          Column(Modifier.weight(1f)) {
            Text(s.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            if (s.desc.isNotEmpty()) Text(s.desc, color = p.muted, fontSize = 13.sp, maxLines = 2, modifier = Modifier.padding(top = 2.dp))
          }
          Switch(s.on, { st.toggleSkill(s) })
        }
        TextButton({ st.confirm("Remove ${s.name}?", "This skill will be deleted from Nexa.", "Remove") { st.removeSkill(s) } }, contentPadding = PaddingValues(0.dp)) { Text("Remove", color = androidx.compose.ui.graphics.Color(0xFFD94F4F)) }
      }
    }
    CliPlugins(st)
    Spacer(Modifier.height(8.dp))
    Text("Add from GitHub", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(12.dp))
    Field("Repository address", url) { url = it }
    Pill("Add skills") { st.installSkills(url); url = "" }
    Spacer(Modifier.height(28.dp))
    Text("Write your own", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(12.dp))
    Field("Name", name) { name = it }
    TextField(body, { body = it }, Modifier.fillMaxWidth().padding(bottom = 12.dp).heightIn(min = 120.dp), label = { Text("Instructions") }, shape = rs(14),
      colors = flatTextColors(p))
    Pill("Save skill") { st.addSkill(name, body); name = ""; body = "" }
    Spacer(Modifier.height(24.dp))
  }
}

@Composable
fun LogScreen(back: () -> Unit) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (!LocalInWindow.current) { IconButton(back) { Lucide("arrow-left", p.text, 24.dp) }
      Text("Terminal", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)) } else Spacer(Modifier.weight(1f))
      TextButton({ Log.clear() }) { Text("Clear", color = p.text) }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
      Box(Modifier.size(10.dp).clip(rs(48)).background(when (Engine.state) { "ready" -> androidx.compose.ui.graphics.Color(0xFF2F9E6B); "error" -> androidx.compose.ui.graphics.Color(0xFFD94F4F); else -> p.muted }))
      Spacer(Modifier.width(10.dp))
      Text("FreeLLMAPI: ${Engine.message}", color = p.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
      if (Engine.state == "error") TextButton({ Engine.restartApp(ctx) }) { Text("Restart app", color = p.text) }
    }
    Text("Keys and sign-in tokens are never written here.", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
    val shape = rs(14)
    Column(Modifier.weight(1f).fillMaxWidth().clip(shape).background(p.surface).verticalScroll(rememberScrollState(), reverseScrolling = true).padding(14.dp)) {
      if (Log.lines.isEmpty()) Text("Nothing yet.", color = p.muted, fontSize = 13.sp)
      Log.lines.forEach { Text(it, color = p.text, fontSize = 12.sp, lineHeight = 18.sp, fontFamily = FontFamily.Monospace) }
    }
  }
}

@Composable
fun Chip(label: String, sel: Boolean, onClick: () -> Unit) {
  val p = LocalPal.current
  val spec = androidx.compose.animation.core.tween<androidx.compose.ui.graphics.Color>(260, easing = NxEase)
  val bg by androidx.compose.animation.animateColorAsState(if (sel) p.accent else p.surface, spec, label = "chipbg")
  val fg by androidx.compose.animation.animateColorAsState(if (sel) p.onAccent else p.text, spec, label = "chipfg")
  val bd by androidx.compose.animation.animateColorAsState(if (sel) p.accent else p.line, spec, label = "chipbd")
  Text(label, color = fg, fontSize = 14.sp, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.clip(rs(40)).background(bg)
    .pressable(onClick).padding(horizontal = 18.dp, vertical = 9.dp))
}

@Composable
fun DrawerRow(icon: String, label: String, onClick: () -> Unit) {
  val p = LocalPal.current
  Row(Modifier.fillMaxWidth().clip(rs(12)).pressable(onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
    Lucide(icon, p.text, 20.dp); Spacer(Modifier.width(12.dp)); Text(label, color = p.text, fontSize = 15.sp)
  }
}

/** Plays a short fade and rise the first time a message shows. */
@Composable
fun Appear(animate: Boolean, user: Boolean = false, content: @Composable () -> Unit) {
  val a = remember { Animatable(if (animate) 0f else 1f) }
  val d = androidx.compose.ui.platform.LocalDensity.current.density
  LaunchedEffect(Unit) { if (animate) a.animateTo(1f, tween(620, easing = NxEase)) }
  Box(Modifier.graphicsLayer {
    val v = a.value; alpha = v.coerceIn(0f, 1f); translationY = (1f - v) * 36f * d
  }) { content() }
}

@Composable
fun ColorPicker(value: Int, onChange: (Int) -> Unit, onReset: () -> Unit) {
  val p = LocalPal.current
  val start = if (value != 0) value else 0xFFD97757.toInt()
  var r by remember { mutableStateOf(android.graphics.Color.red(start).toFloat()) }
  var g by remember { mutableStateOf(android.graphics.Color.green(start).toFloat()) }
  var b by remember { mutableStateOf(android.graphics.Color.blue(start).toFloat()) }
  var hex by remember { mutableStateOf(String.format("%02X%02X%02X", r.toInt(), g.toInt(), b.toInt())) }
  fun push() { hex = String.format("%02X%02X%02X", r.toInt(), g.toInt(), b.toInt()); onChange(android.graphics.Color.rgb(r.toInt(), g.toInt(), b.toInt())) }
  Column(Modifier.padding(top = 10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.size(52.dp).clip(rs(14)).background(androidx.compose.ui.graphics.Color(android.graphics.Color.rgb(r.toInt(), g.toInt(), b.toInt()))))
      Spacer(Modifier.width(14.dp))
      Row(Modifier.weight(1f).clip(rs(14)).background(p.surface).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("#", color = p.muted, fontSize = 16.sp)
        BasicTextField(hex, { v -> val h = v.uppercase().filter { it in "0123456789ABCDEF" }.take(6); hex = h
          if (h.length == 6) { val c = android.graphics.Color.parseColor("#$h"); r = android.graphics.Color.red(c).toFloat(); g = android.graphics.Color.green(c).toFloat(); b = android.graphics.Color.blue(c).toFloat(); onChange(c) } },
          Modifier.fillMaxWidth().padding(start = 4.dp), textStyle = TextStyle(color = p.text, fontSize = 16.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), cursorBrush = SolidColor(p.accent), singleLine = true)
      }
    }
    listOf(Triple("Red", r, 0), Triple("Green", g, 1), Triple("Blue", b, 2)).forEach { (name, v, i) ->
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = p.muted, fontSize = 13.sp, modifier = Modifier.width(52.dp))
        SoftSlider(v, { n -> when (i) { 0 -> r = n; 1 -> g = n; else -> b = n }; push() }, 0f..255f, {}, Modifier.weight(1f))
        Text(v.toInt().toString(), color = p.text, fontSize = 13.sp, modifier = Modifier.width(34.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
      }
    }
    TextButton(onReset, contentPadding = PaddingValues(0.dp)) { Text("Reset to default", color = p.muted) }
  }
}

@Composable
fun KeysScreen(st: AppState, back: () -> Unit) {
  val p = LocalPal.current
  val scope = rememberCoroutineScope()
  var provs by remember { mutableStateOf<List<FlProv>>(emptyList()) }
  var keys by remember { mutableStateOf<List<FlKey>>(emptyList()) }
  var loading by remember { mutableStateOf(true) }
  var err by remember { mutableStateOf<String?>(null) }
  var q by remember { mutableStateOf("") }
  var refresh by remember { mutableStateOf(0) }
  var adding by remember { mutableStateOf<FlProv?>(null) }
  var keyText by remember { mutableStateOf("") }
  LaunchedEffect(refresh, Engine.state) {
    if (Engine.state != "ready") { loading = false; err = "The engine is not ready yet. Open Terminal to see progress."; return@LaunchedEffect }
    loading = true; err = null
    try {
      provs = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FlApi.providers(st.store) }
      keys = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FlApi.keys(st.store) }
    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { err = e.message ?: "Couldn't load your keys." }
    loading = false
  }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(back) { Lucide("arrow-left", p.text) }
      Text("Provider keys", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
    }
    Text("Add keys from free AI providers. FreeLLMAPI on this phone uses them and picks the best one for each reply.", color = p.muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = 8.dp))
    if (loading) Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { PulseLogo(30.dp) }
    else if (err != null) Text(err!!, color = p.muted, fontSize = 14.sp)
    else {
      Field("Search providers", q) { q = it }
      LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
        if (keys.isNotEmpty() && q.isBlank()) {
          item { Text("Your keys", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
          items(keys, key = { "k" + it.id }) { k ->
            val shape = rs(14)
            Row(Modifier.fillMaxWidth().clip(shape).background(p.surface).padding(start = 14.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
              Column(Modifier.weight(1f)) {
                Text(provs.firstOrNull { it.platform == k.platform }?.name ?: k.platform, color = p.text, fontSize = 15.sp, maxLines = 1)
                Text(k.masked.ifEmpty { "Key saved" }, color = p.muted, fontSize = 12.sp, maxLines = 1)
              }
              IconButton({ st.confirm("Delete this key?", "Nexa will stop using this ${k.platform} key.", "Delete") {
                scope.launch { try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FlApi.deleteKey(st.store, k.id) }; refresh++ } catch (e: Exception) { st.notice = e.message ?: "Couldn't delete the key" } } } }) { Lucide("trash", p.muted, 18.dp) }
            }
          }
          item { Spacer(Modifier.height(6.dp)) }
        }
        item { Text("Add a key", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
        items(provs.filter { it.kind == "chat" && (q.isBlank() || it.name.contains(q, true)) }, key = { "p" + it.platform }) { pr ->
          val shape = rs(14)
          Row(Modifier.fillMaxWidth().clip(shape).background(p.surface).padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(pr.name, color = p.text, fontSize = 15.sp, maxLines = 1, modifier = Modifier.weight(1f))
            if (pr.keyCount > 0) Text("${pr.keyCount} added", color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(end = 10.dp))
            Text(if (pr.keyless) "Enable" else "Add", color = p.onAccent, fontSize = 14.sp, modifier = Modifier.clip(rs(40)).background(p.accent).pressable { keyText = ""; adding = pr; if (pr.keyless) { /* no key needed */ } }.padding(horizontal = 16.dp, vertical = 7.dp))
          }
        }
      }
    }
  }
  val ctxK = androidx.compose.ui.platform.LocalContext.current
  val clipK = androidx.compose.ui.platform.LocalClipboardManager.current
  adding?.let { pr ->
    AlertDialog(onDismissRequest = { adding = null }, title = { Text("Add ${pr.name} key") },
      text = { if (pr.keyless) Text("This provider works without a key.") else Column {
        val site = ProviderUrls.map[pr.platform]
        Text("1. Open ${pr.name} and sign in.\n2. Create an API key and copy it.\n3. Come back and paste it here.", color = p.muted, fontSize = 14.sp, lineHeight = 21.sp)
        Row(Modifier.padding(vertical = 8.dp)) {
          if (site != null) TextButton({ try { ctxK.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(site)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { st.notice = "Couldn't open the browser" } }, contentPadding = PaddingValues(end = 12.dp)) { Text("Open ${pr.name}", color = p.text) }
          TextButton({ clipK.getText()?.text?.trim()?.let { keyText = it } }) { Text("Paste", color = p.text) }
        }
        Field("API key", keyText, secret = true) { keyText = it } } },
      confirmButton = { TextButton({
        val k = keyText; adding = null
        scope.launch { try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FlApi.addKey(st.store, pr.platform, k) }; refresh++; st.notice = "${pr.name} added" } catch (e: Exception) { st.notice = e.message ?: "Couldn't add the key" } }
      }) { Text(if (pr.keyless) "Enable" else "Add") } },
      dismissButton = { TextButton({ adding = null }) { Text("Cancel") } })
  }
}


@Composable
fun ModelPicker(st: AppState) {
  val p = LocalPal.current
  var list by remember { mutableStateOf<List<String>?>(null) }
  var err by remember { mutableStateOf(false) }
  LaunchedEffect(Engine.state) {
    try { list = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FlApi.models(st.store) }; err = false } catch (e: Exception) { err = true }
  }
  Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
    Text("Effort", color = p.muted, fontSize = 13.sp); Spacer(Modifier.height(8.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf("auto", "low", "medium", "high").forEach { e -> Chip(e.replaceFirstChar { it.uppercase() }, st.effort == e) { st.pickEffort(e) } }
    }
    Spacer(Modifier.height(16.dp))
    Text("Model", color = p.muted, fontSize = 13.sp); Spacer(Modifier.height(8.dp))
    val rows = listOf("auto") + (list ?: emptyList())
    rows.forEach { m ->
      val sel = st.model == m
      Row(Modifier.fillMaxWidth().clip(rs(12)).background(if (sel) p.surface else androidx.compose.ui.graphics.Color.Transparent).pressable { st.pickModel(m) }.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (m == "auto") "Auto (FreeLLMAPI picks the best)" else m, color = p.text, fontSize = 14.sp, maxLines = 2, modifier = Modifier.weight(1f))
        if (sel) Lucide("check", p.accent, 18.dp)
      }
    }
    if (list == null) Text(if (err) "Couldn't load the list. Make sure the engine is running and you added a provider key." else "Loading models", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
    else if (list!!.isEmpty()) Text("No models yet. Add a provider key in Settings, Provider keys.", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
  }
}

@Composable
fun UsageTab(st: AppState) {
  val p = LocalPal.current
  var rows by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
  var err by remember { mutableStateOf(false) }
  LaunchedEffect(Engine.state) {
    try { rows = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FlApi.usage(st.store) }; err = false } catch (e: Exception) { err = true }
  }
  Text("On this phone", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
  Spacer(Modifier.height(8.dp))
  UsageRow("Chats", st.chats.size.toString()); UsageRow("Messages you sent", st.store.sent.toString()); UsageRow("Replies received", st.store.replies.toString())
  Spacer(Modifier.height(20.dp))
  Text("FreeLLMAPI engine", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
  Spacer(Modifier.height(8.dp))
  rows?.forEach { UsageRow(it.first, it.second) }
  if (rows == null) Text(if (err) "The engine isn't answering yet. Open Terminal to see why." else "Loading", color = p.muted, fontSize = 14.sp)
}

@Composable
fun UsageRow(k: String, v: String) {
  val p = LocalPal.current
  Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)) { Text(k, color = p.muted, fontSize = 15.sp, modifier = Modifier.weight(1f)); Text(v, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
}

@Composable
fun MemoryTab(st: AppState) {
  val p = LocalPal.current
  var about by remember { mutableStateOf(st.about) }
  var mem by remember { mutableStateOf(st.memory) }
  Text("About you", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
  Text("Nexa reads this at the start of every chat.", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
  TextField(about, { about = it; st.saveAbout(it) }, Modifier.fillMaxWidth().heightIn(min = 90.dp), label = { Text("For example: I'm a nurse who likes short answers") }, shape = rs(14),
    colors = flatTextColors(p))
  Spacer(Modifier.height(22.dp))
  Row(verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text("Memory", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium); Text("Notes Nexa keeps in mind. One per line.", color = p.muted, fontSize = 13.sp) }
    Switch(st.memOn, { st.pickMemOn(it) }, colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = p.onAccent))
  }
  Spacer(Modifier.height(10.dp))
  var newMem by remember { mutableStateOf("") }
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.weight(1f)) { Field("Add a memory", newMem) { newMem = it } }
    Spacer(Modifier.width(10.dp))
    Text("Add", color = p.onAccent, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.clip(rs(40)).background(p.accent).pressable {
      if (newMem.isNotBlank()) { mem = (mem.trimEnd() + "\n" + newMem.trim()).trim(); st.saveMemory(mem); newMem = ""; st.notice = "Memory added" }
    }.padding(horizontal = 20.dp, vertical = 14.dp))
  }
  Spacer(Modifier.height(10.dp))
  val lines = mem.split("\n").filter { it.isNotBlank() }
  fun commit(l: List<String>) { mem = l.joinToString("\n"); st.saveMemory(mem) }
  if (lines.isEmpty()) Text("No memories yet.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
  lines.forEachIndexed { i, line ->
    key(i) {
      var v by remember(line) { mutableStateOf(line) }
      Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).depth(4, rs(16)).clip(rs(16)).background(p.card).padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(v, { n -> v = n.replace("\n", " "); commit(lines.toMutableList().also { it[i] = v.trim() }) }, Modifier.weight(1f).padding(vertical = 10.dp), textStyle = TextStyle(color = p.text, fontSize = 15.sp, lineHeight = 21.sp), cursorBrush = SolidColor(p.accent))
        IconButton({ commit(lines.toMutableList().also { it.removeAt(i) }) }) { Lucide("trash", p.muted, 20.dp) }
      }
    }
  }
  Text("Stored only on this phone. Nexa looks notes up only when they help, and saves new ones when you share something worth keeping.", color = p.muted, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
}


@Composable
fun SearchBox(hint: String, value: String, onChange: (String) -> Unit) {
  val p = LocalPal.current
  Row(Modifier.fillMaxWidth().clip(rs(40)).background(androidx.compose.ui.graphics.lerp(p.card, if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black, 0.12f)).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Lucide("search", p.muted, 18.dp); Spacer(Modifier.width(10.dp))
    Box(Modifier.weight(1f)) {
      if (value.isEmpty()) Text(hint, color = p.muted, fontSize = 15.sp)
      BasicTextField(value, onChange, Modifier.fillMaxWidth(), textStyle = TextStyle(color = p.text, fontSize = 15.sp), cursorBrush = SolidColor(p.accent), singleLine = true)
    }
  }
}


val LocalInWindow = compositionLocalOf { false }

/** A draggable window that floats over the chat. It can shrink to a corner bubble or fill the screen. */
@Composable
fun FloatingWindow(title: String, icon: String, onClose: () -> Unit, slot: Int = 0, closeNow: Boolean = false, content: @Composable () -> Unit) {
  val p = LocalPal.current
  val dens = androidx.compose.ui.platform.LocalDensity.current
  var mode by remember { mutableStateOf(0) } // 0 window, 1 full screen, 2 bubble
  var shown by remember { mutableStateOf(false) }
  var dragging by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  LaunchedEffect(Unit) { shown = true }
  val close: () -> Unit = { scope.launch { shown = false; kotlinx.coroutines.delay(350); onClose() } }
  LaunchedEffect(closeNow) { if (closeNow) close() }
  val top = WindowInsets.statusBars.getTop(dens).toFloat(); val bottom = WindowInsets.navigationBars.getBottom(dens).toFloat()
  val d = dens.density
  BoxWithConstraints(Modifier.fillMaxSize()) {
    val sw = constraints.maxWidth.toFloat(); val sh = constraints.maxHeight.toFloat()
    var off by remember { mutableStateOf(Offset(slot * 26 * d, slot * 30 * d)) }
    var bubble by remember { mutableStateOf(Offset(sw - 76 * d, top + (96 + slot * 70) * d)) }
    var w by remember { mutableStateOf(sw - 24 * d) }
    var h by remember { mutableStateOf(sh * 0.64f) }
    val tx = when (mode) { 1 -> 8 * d; 2 -> bubble.x; else -> 12 * d + off.x }
    val ty = when (mode) { 1 -> top + 8 * d; 2 -> bubble.y; else -> top + 66 * d + off.y }
    val tw = when (mode) { 1 -> sw - 16 * d; 2 -> 60 * d; else -> w }
    val th = when (mode) { 1 -> sh - top - bottom - 16 * d; 2 -> 60 * d; else -> h }
    // Springs with a little overshoot make the window stretch and settle instead of snapping.
    fun <T> spec(): androidx.compose.animation.core.AnimationSpec<T> = if (dragging) snap() else spring(dampingRatio = 0.74f, stiffness = 330f)
    val ax by animateFloatAsState(tx, spec(), label = "wx"); val ay by animateFloatAsState(ty, spec(), label = "wy")
    val aw by animateFloatAsState(tw, spec(), label = "ww"); val ah by animateFloatAsState(th, spec(), label = "wh")
    val mp by animateFloatAsState(if (mode == 2) 1f else 0f, tween(320, easing = NxEase), label = "mini")
    val ap by animateFloatAsState(if (shown) 1f else 0f, if (shown) spring(0.68f, 300f) else tween(340, easing = androidx.compose.animation.core.CubicBezierEasing(0f, 0f, 0.2f, 1f)), label = "winpop")
    val origin = remember { LastTap.rect }
    val radius = (28f + 2f * mp).dp
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(radius)
    val cw = if (mode == 1) sw - 16 * d else w; val ch = if (mode == 1) sh - top - bottom - 16 * d else h
    val fx = if (origin != null) androidx.compose.ui.util.lerp(origin.left, ax, ap) else ax
    val fy = if (origin != null) androidx.compose.ui.util.lerp(origin.top, ay, ap) else ay
    val fw = if (origin != null) androidx.compose.ui.util.lerp(origin.width, aw, ap) else aw
    val fh = if (origin != null) androidx.compose.ui.util.lerp(origin.height, ah, ap) else ah
    Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(fx.toInt(), fy.toInt()) }.size((fw.coerceAtLeast(8f) / d).dp, (fh.coerceAtLeast(8f) / d).dp)
      .graphicsLayer { alpha = (ap * 2f).coerceIn(0f, 1f); if (origin == null) { val sc = 0.86f + 0.14f * ap; scaleX = sc; scaleY = sc } }
      .shadow(24.dp, shape).clip(shape).background(p.card)
      .then(if (mode == 2) Modifier.pointerInput(Unit) { detectDragGestures(onDragStart = { dragging = true }, onDragEnd = { dragging = false }, onDragCancel = { dragging = false }) { c, dd -> c.consume(); bubble = Offset((bubble.x + dd.x).coerceIn(0f, sw - 60 * d), (bubble.y + dd.y).coerceIn(0f, sh - 60 * d - bottom)) } }.clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { mode = 0 } else Modifier)) {
      Box(Modifier.align(Alignment.Center).graphicsLayer { alpha = mp; val s = 0.6f + 0.4f * mp; scaleX = s; scaleY = s }) { Lucide(icon, p.text, 26.dp) }
      Column(Modifier.align(Alignment.TopStart).layout { m, c -> val pl = m.measure(c); if (mode == 2) layout(0, 0) { } else layout(pl.width, pl.height) { pl.place(0, 0) } }.requiredSize((cw / d).dp, (ch / d).dp).graphicsLayer { alpha = ((1f - mp * 2f) * ((ap - 0.45f) / 0.55f)).coerceIn(0f, 1f) }.consumeWindowInsets(WindowInsets.systemBars)) {
        Row(Modifier.fillMaxWidth().pointerInput(mode) { if (mode == 0) detectDragGestures(onDragStart = { dragging = true }, onDragEnd = { dragging = false }, onDragCancel = { dragging = false }) { c, dd -> c.consume(); val nx = off.x + dd.x; val ny = off.y + dd.y; val loX = -12 * d; val hiX = maxOf(loX, sw - w - 12 * d); val loY = -66 * d; val hiY = maxOf(loY, sh - h - top - bottom - 66 * d); off = Offset(nx.coerceIn(loX, hiX), ny.coerceIn(loY, hiY)) } }.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
          Lucide("grip", p.muted, 22.dp, stroke = 3f); Spacer(Modifier.width(12.dp))
          Text(title, color = p.text, fontSize = 19.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
          IconButton({ mode = 2 }) { Lucide("minus", p.text, 22.dp) }
          IconButton({ mode = if (mode == 1) 0 else 1 }) { Lucide(if (mode == 1) "shrink" else "maximize", p.text, 22.dp) }
          IconButton(close) { Lucide("x", p.text, 22.dp) }
        }
        Box(Modifier.fillMaxSize()) { content() }
      }
      if (mode == 0) Box(Modifier.align(Alignment.BottomEnd).size(44.dp).pointerInput(Unit) {
        detectDragGestures(onDragStart = { dragging = true }, onDragEnd = { dragging = false }, onDragCancel = { dragging = false }) { c, dd -> c.consume(); w = (w + dd.x).coerceIn(240 * d, sw - 12 * d); h = (h + dd.y).coerceIn(260 * d, sh - 120 * d) }
      }, contentAlignment = Alignment.BottomEnd) { Lucide("maximize", p.muted, 14.dp, Modifier.padding(12.dp)) }
    }
  }
}


@Composable
fun TypingDots() {
  val p = LocalPal.current
  val t = rememberInfiniteTransition(label = "dots")
  Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    repeat(3) { i ->
      val v by t.animateFloat(0f, 1f, infiniteRepeatable(keyframes { durationMillis = 1200; 0f at i * 160; 1f at i * 160 + 260 using NxEase; 0f at i * 160 + 620 using NxEase; 0f at 1200 }), label = "d$i")
      Box(Modifier.size(8.dp).graphicsLayer { translationY = -v * 14f; alpha = 0.4f + 0.6f * v }.clip(CircleShape).background(p.muted))
    }
  }
}


fun fileIcon(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
  "zip", "tar", "gz", "7z", "rar" -> "file-archive"
  "html", "htm", "js", "ts", "css", "json", "py", "kt", "java", "xml", "sh", "c", "cpp", "go", "rs", "svg" -> "file-code"
  "png", "jpg", "jpeg", "gif", "webp" -> "image"
  "mp4", "mov", "webm", "mkv" -> "film"
  "mp3", "wav", "ogg", "m4a" -> "music"
  "csv", "xlsx", "tsv" -> "table"
  else -> "file-text"
}

@Composable
fun FileCard(path: String) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val open = LocalOpenDoc.current
  val f = remember(path) { Work.resolve(path) }
  if (f == null || !f.exists()) return
  val size = f.length().let { if (it < 1024) "$it B" else "${it / 1024} KB" }
  var saved by remember { mutableStateOf(false) }
  Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).depth(6, rs(20)).clip(rs(20)).background(androidx.compose.ui.graphics.lerp(p.card, p.accent, 0.18f)).pressable { open(Docs.fromFile(ctx, f)) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(46.dp).clip(rs(14)).background(androidx.compose.ui.graphics.lerp(p.card, p.accent, 0.34f)), contentAlignment = Alignment.Center) { Lucide(fileIcon(f.name), p.text, 24.dp) }
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
      Text(f.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
      Text(if (saved) "Saved to Downloads" else f.extension.uppercase().ifEmpty { "FILE" } + "  ·  " + size, color = p.muted, fontSize = 12.sp)
    }
    Spacer(Modifier.width(10.dp))
    Box(Modifier.size(42.dp).clip(rs(40)).background(p.surface).pressable { saved = Downloads.save(ctx, f) }, contentAlignment = Alignment.Center) { Lucide("download", p.text, 20.dp) }
    Spacer(Modifier.width(8.dp))
    Box(Modifier.size(42.dp).clip(rs(40)).background(p.surface).pressable { Downloads.share(ctx, f) }, contentAlignment = Alignment.Center) { Lucide("share", p.text, 20.dp) }
  }
}

object Downloads {
  fun share(ctx: android.content.Context, f: java.io.File) {
    try {
      val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
      val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "application/octet-stream"
      val i = android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = mime; putExtra(android.content.Intent.EXTRA_STREAM, uri); addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
      ctx.startActivity(android.content.Intent.createChooser(i, "Share " + f.name).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) { }
  }
  fun save(ctx: android.content.Context, f: java.io.File): Boolean { Holder.s?.notice = "Downloading " + f.name + "..."; val ok = saveNow(ctx, f); Holder.s?.notice = if (ok) "Saved " + f.name + " to Downloads" else "Couldn't save " + f.name; return ok }
  private fun saveNow(ctx: android.content.Context, f: java.io.File): Boolean = try {
    if (android.os.Build.VERSION.SDK_INT >= 29) {
      val cv = android.content.ContentValues().apply {
        put(android.provider.MediaStore.Downloads.DISPLAY_NAME, f.name)
        put(android.provider.MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/Nexa")
      }
      val uri = ctx.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)!!
      ctx.contentResolver.openOutputStream(uri)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
    } else {
      val d = ctx.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)!!.also { it.mkdirs() }
      f.copyTo(java.io.File(d, f.name), overwrite = true)
    }
    true
  } catch (e: Exception) { false }
}


@Composable
fun ChatRow(st: AppState, c: Chat, indent: Int, selecting: Boolean, selected: Boolean, onToggle: () -> Unit, onLong: () -> Unit, onOpen: () -> Unit, onRename: () -> Unit) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val tone = if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
  var menu by remember { mutableStateOf(false) }
  var moveMenu by remember { mutableStateOf(false) }
  val bg by androidx.compose.animation.animateColorAsState(when { selected -> androidx.compose.ui.graphics.lerp(p.card, p.accent, 0.4f); c.id == st.current.id -> androidx.compose.ui.graphics.lerp(p.card, tone, 0.1f); else -> androidx.compose.ui.graphics.Color.Transparent }, tween(240, easing = NxEase), label = "rowbg")
  Row(Modifier.fillMaxWidth().padding(start = (indent + 4).dp, end = 4.dp).clip(rs(14)).background(bg).heightIn(min = 54.dp).pressableLong(onLong) { if (selecting) onToggle() else onOpen() }.padding(start = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    if (selecting) Box(Modifier.size(22.dp).clip(rs(7)).background(if (selected) p.accent else androidx.compose.ui.graphics.lerp(p.card, tone, 0.2f)), contentAlignment = Alignment.Center) { if (selected) Lucide("check", p.onAccent, 14.dp) }
    else Lucide("message-square", p.muted, 18.dp)
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
      Text(c.title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
      st.projectOf(c)?.let { if (indent == 0) Text(it.name, color = p.muted, fontSize = 12.sp, maxLines = 1) }
    }
    if (!selecting) Box {
      IconButton({ menu = true }) { Lucide("ellipsis", p.muted, 20.dp) }
      DropdownMenu(menu, { menu = false }, shape = rs(18), containerColor = androidx.compose.ui.graphics.lerp(p.bg, tone, 0.12f)) {
        MenuRow("pencil", "Rename", false) { menu = false; onRename() }
        MenuRow("share", "Share", false) { menu = false
          val body = c.msgs.joinToString("\n\n") { (if (it.role == "user") "You: " else "Nexa: ") + it.text.replace(Regex("\\[\\[(file|img):.+?]]"), "").trim() }
          ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(android.content.Intent.EXTRA_SUBJECT, c.title); putExtra(android.content.Intent.EXTRA_TEXT, body) }, "Share chat")) }
        MenuRow("check", "Select", false) { menu = false; onLong() }
        if (st.projects.isNotEmpty()) MenuRow("folder", "Move to project", false) { menu = false; moveMenu = true }
        MenuRow("trash", "Delete", true) { menu = false; st.delete(c) }
      }
      DropdownMenu(moveMenu, { moveMenu = false }, shape = rs(18), containerColor = androidx.compose.ui.graphics.lerp(p.bg, tone, 0.12f)) {
        if (st.projectOf(c) != null) MenuRow("x", "No project", false) { moveMenu = false; st.moveChat(c, "") }
        st.projects.forEach { pr -> MenuRow("folder", pr.name, false) { moveMenu = false; st.moveChat(c, pr.id) } }
      }
    }
  }
}


@Composable
fun rememberVerb(a: String?): String {
  var i by remember { mutableStateOf(0) }
  LaunchedEffect(a) { i = 0; while (true) { kotlinx.coroutines.delay(2200); i++ } }
  val l = when (a) {
    "Thinking" -> listOf("Thinking", "Checking", "Weighing options", "Putting it together")
    "Weighing the result" -> listOf("Weighing the result", "Checking the output", "Fixing details", "Putting it together")
    null -> listOf("Thinking")
    else -> listOf(a)
  }
  return l[i % l.size]
}

/** One line under a reply showing what Nexa is doing. Tap it for the full timeline. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TraceBlock(steps: List<Step>, live: Boolean) {
  val p = LocalPal.current
  var open by remember { mutableStateOf(false) }
  val verb = rememberVerb(Holder.s?.activity)
  val n = steps.count { it.kind != "think" && it.kind != "note" }
  Row(Modifier.padding(bottom = 10.dp).clip(rs(16)).pressable { open = true }.padding(vertical = 8.dp, horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
    if (live) PulseLogo(16.dp) else Lucide("activity", p.muted, 16.dp)
    Spacer(Modifier.width(10.dp))
    AnimatedContent(if (live) verb else if (n == 0) "Thought it through" else "Worked through " + n + (if (n == 1) " action" else " actions"), transitionSpec = { (fadeIn(tween(220)) + slideInVertically(tween(260, easing = NxEase)) { it / 3 }) togetherWith (fadeOut(tween(120))) using SizeTransform(clip = false) }, label = "status") { t ->
      Text(t, color = p.text, fontSize = 15.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
    Spacer(Modifier.width(4.dp)); Lucide("chevron-right", p.muted, 16.dp)
  }
  if (open) androidx.compose.material3.ModalBottomSheet({ open = false }, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = androidx.compose.ui.graphics.lerp(p.bg, if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black, 0.06f), shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp), contentWindowInsets = { WindowInsets(0) }) {
    ProgressSheet(steps, live, verb) { open = false }
  }
}

private fun splitDetail(d: String): Pair<String, String> { val i = d.indexOf("\n\n"); return if (i < 0) d to "" else d.substring(0, i) to d.substring(i + 2) }

@Composable
private fun ProgressSheet(steps: List<Step>, live: Boolean, verb: String, close: () -> Unit) {
  val p = LocalPal.current
  val tone = if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
  var pick by remember { mutableStateOf(-1) }
  val hosts = remember(steps.size) { steps.flatMap { Regex("https?://([A-Za-z0-9.-]+)").findAll(it.title + " " + it.detail).map { m -> m.groupValues[1].removePrefix("www.") }.toList() }.distinct().take(12) }
  Column(Modifier.fillMaxWidth().heightIn(min = 200.dp, max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.9f).dp).navigationBarsPadding()) {
    val s = steps.getOrNull(pick)
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.size(48.dp).clip(rs(40)).pressable { if (s != null) pick = -1 else close() }, contentAlignment = Alignment.Center) { Lucide(if (s != null) "arrow-left" else "x", p.text, 24.dp) }
      Text(s?.title ?: "Summary", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f).padding(end = 48.dp))
    }
    AnimatedContent(s != null, transitionSpec = { (fadeIn(tween(240, easing = NxEase)) + slideInHorizontally(tween(300, easing = NxEase)) { if (targetState) it / 6 else -it / 6 }) togetherWith (fadeOut(tween(140))) }, label = "sheet") { detail ->
      if (detail && s != null) {
        val (req, res) = splitDetail(s.detail)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 10.dp)) {
          if (req.isNotBlank()) { Text("Request", color = p.muted, fontSize = 15.sp, modifier = Modifier.padding(bottom = 8.dp)); CodeBox(req) }
          Spacer(Modifier.height(18.dp))
          Text("Description", color = p.muted, fontSize = 15.sp, modifier = Modifier.padding(bottom = 4.dp)); Text(s.title, color = p.text, fontSize = 15.sp)
          if (res.isNotBlank()) { Spacer(Modifier.height(18.dp)); Text("Response", color = p.muted, fontSize = 15.sp, modifier = Modifier.padding(bottom = 8.dp)); CodeBox(res) }
          if (s.state == "err") Text("This step failed.", color = DangerRed, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
          Spacer(Modifier.height(30.dp))
        }
      } else {
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 40.dp)) {
          itemsIndexed(steps) { i, st ->
            val action = st.kind != "think" && st.kind != "note"
            val last = i == steps.lastIndex
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
              Column(Modifier.width(36.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.padding(top = 4.dp).size(if (action) 34.dp else 34.dp), contentAlignment = Alignment.Center) {
                  if (action) Box(Modifier.size(34.dp).clip(rs(11)).background(androidx.compose.ui.graphics.lerp(p.bg, tone, 0.1f)), contentAlignment = Alignment.Center) {
                    Lucide(when (st.kind) { "shell" -> "terminal"; "web" -> "globe"; "tool" -> "plug"; else -> fileIcon(st.title.substringAfterLast(' ')) }, if (st.state == "err") DangerRed else p.text, 18.dp)
                  } else Box(Modifier.size(10.dp).clip(rs(10)).background(if (live && last) p.accent else p.muted.copy(alpha = 0.5f)))
                }
                if (!last || live) Box(Modifier.width(2.dp).weight(1f).background(if (live && last) p.accent else p.muted.copy(alpha = 0.25f)))
              }
              Spacer(Modifier.width(14.dp))
              Row(Modifier.weight(1f).padding(bottom = 18.dp).then(if (action) Modifier.clip(rs(12)).pressable { pick = i } else Modifier), verticalAlignment = Alignment.Top) {
                val text = if (st.kind == "think") (splitDetail(st.detail).first.trim().take(700).ifBlank { st.title }) else st.title
                Text(text, color = if (action) p.text else p.muted, fontSize = 17.sp, lineHeight = 25.sp, fontWeight = if (action) FontWeight.Medium else FontWeight.Normal, modifier = Modifier.weight(1f).padding(top = if (action) 5.dp else 0.dp))
                if (action) { Spacer(Modifier.width(8.dp)); if (st.state == "run") androidx.compose.material3.CircularProgressIndicator(Modifier.padding(top = 8.dp).size(16.dp), color = p.accent, strokeWidth = 2.dp) else Lucide("chevron-right", p.muted, 18.dp, Modifier.padding(top = 8.dp)) }
              }
            }
          }
          if (live) item { Row(Modifier.fillMaxWidth().padding(start = 50.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) { Text(verb, color = p.muted, fontSize = 17.sp) } }
          if (hosts.isNotEmpty()) item {
            Spacer(Modifier.height(8.dp)); Text("Sites used", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { hosts.forEach { h -> Text(h, color = p.text, fontSize = 13.sp, maxLines = 1, modifier = Modifier.clip(rs(40)).background(androidx.compose.ui.graphics.lerp(p.bg, tone, 0.1f)).padding(horizontal = 14.dp, vertical = 8.dp)) } }
          }
        }
      }
    }
  }
}

@Composable
private fun CodeBox(t: String) {
  val p = LocalPal.current
  val tone = if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
  androidx.compose.foundation.text.selection.SelectionContainer {
    Text(t.take(6000), color = p.text, fontSize = 13.sp, lineHeight = 19.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
      modifier = Modifier.fillMaxWidth().clip(rs(16)).background(androidx.compose.ui.graphics.lerp(p.bg, tone, 0.04f)).border(1.dp, p.muted.copy(alpha = 0.15f), rs(16)).padding(14.dp))
  }
}


@Composable
fun GithubGate(st: AppState) {
  val p = LocalPal.current
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
    Spacer(Modifier.height(40.dp))
    GithubPanel(st, true)
  }
}

@Composable
fun GithubPanel(st: AppState, startup: Boolean) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val tone = if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
  var tok by remember { mutableStateOf("") }
  var err by remember { mutableStateOf<String?>(null) }
  var busy by remember { mutableStateOf(false) }
  Column(Modifier.fillMaxWidth()) {
    Box(Modifier.size(52.dp).clip(rs(18)).background(androidx.compose.ui.graphics.lerp(p.bg, tone, 0.14f)), contentAlignment = Alignment.Center) { Lucide("github", p.text, 28.dp) }
    Spacer(Modifier.height(16.dp))
    if (st.ghToken.isNotBlank()) {
      Text("GitHub connected", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
      Text("Signed in as " + st.ghUser + ". Render jobs run in a private repository named nexa-render in your account.", color = p.muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = 10.dp))
      Pill("Disconnect") { st.ghSignOut() }
      TextButton({ st.ghDialog = false }, Modifier.fillMaxWidth()) { Text("Close", color = p.text) }
    } else {
      Text("Connect GitHub", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
      Text("Some things a phone can't do well, like video encoding, heavy images and command-line tools. Nexa can run them on GitHub's computers using your account. It creates a private repository named nexa-render and uses your free Actions minutes. You are asked every time before anything is sent. The token stays on this phone.", color = p.muted, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(vertical = 10.dp))
      Box(Modifier.fillMaxWidth().clip(rs(40)).background(androidx.compose.ui.graphics.lerp(p.bg, tone, 0.14f)).pressable { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/settings/tokens/new?description=Nexa&scopes=repo,workflow")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.padding(vertical = 14.dp), contentAlignment = Alignment.Center) { Text("1. Create a token on GitHub", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
      Spacer(Modifier.height(10.dp))
      Box(Modifier.fillMaxWidth().clip(rs(40)).background(androidx.compose.ui.graphics.lerp(p.bg, tone, 0.14f)).padding(horizontal = 18.dp, vertical = 14.dp)) {
        if (tok.isEmpty()) Text("2. Paste the token here", color = p.muted, fontSize = 15.sp)
        androidx.compose.foundation.text.BasicTextField(tok, { tok = it; err = null }, singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = p.text, fontSize = 15.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(p.text), visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
      }
      err?.let { Text(it, color = DangerRed, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
      Spacer(Modifier.height(14.dp))
      Pill(if (busy) "Checking..." else "3. Connect") { if (!busy && tok.isNotBlank()) { busy = true; st.ghConnect(tok) { err = it; busy = false } } }
      TextButton({ if (startup) st.ghSkip() else st.ghCancel() }, Modifier.fillMaxWidth()) { Text(if (startup) "Skip for now" else "Cancel", color = p.text) }
    }
  }
}

@Composable
fun RenderChoice(st: AppState, req: RenderReq) {
  val p = LocalPal.current
  val tone = if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
  var sel by remember { mutableStateOf(1) }
  androidx.compose.ui.window.Dialog({ req.answer.complete(2) }) {
    Column(Modifier.clip(rs(24)).background(p.surface).padding(22.dp)) {
      Text("Where should this run?", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
      Text(req.script.take(220), color = p.muted, fontSize = 12.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, maxLines = 4, modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
      listOf(
        Triple(0, "On this phone", "Warning: the phone only has basic built-in tools, no Python or packages, and a 60 second limit. Heavy work can fail or drain the battery."),
        Triple(1, "On GitHub", "Warning: " + (if (req.inputs.isEmpty()) "the script" else req.inputs.size.toString() + " file(s) and the script") + " are uploaded to a private repository named nexa-render in your GitHub account, and the job uses your Actions minutes. It takes about 1 to 3 minutes." + (if (st.ghToken.isBlank()) " You will be asked to sign in first." else ""))
      ).forEach { (id, title, warn) ->
        val bg by androidx.compose.animation.animateColorAsState(if (sel == id) androidx.compose.ui.graphics.lerp(p.surface, p.accent, 0.22f) else androidx.compose.ui.graphics.lerp(p.surface, tone, 0.08f), tween(240, easing = NxEase), label = "rc")
        Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(rs(18)).background(bg).pressable { sel = id }.padding(14.dp)) {
          Text(title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
          Text(warn, color = p.muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp))
        }
      }
      Spacer(Modifier.height(6.dp))
      Pill(if (sel == 0) "Run on this phone" else "Run on GitHub") { req.answer.complete(sel) }
      TextButton({ req.answer.complete(2) }, Modifier.fillMaxWidth()) { Text("Cancel", color = p.text) }
    }
  }
}

@Composable
fun CliPlugins(st: AppState) {
  val p = LocalPal.current
  val tone = if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
  var mgr by remember { mutableStateOf("pip") }
  var pkg by remember { mutableStateOf("") }
  Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(rs(16)).background(p.surface).padding(14.dp)) {
    Text("CLI plugins", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    Text("Command-line tools can't run on a phone. Nexa runs them on GitHub when you approve each run, and follows the plugin's own instructions to use them.", color = p.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("pip", mgr == "pip") { mgr = "pip" }; Chip("npm", mgr == "npm") { mgr = "npm" } }
    Spacer(Modifier.height(10.dp))
    Box(Modifier.fillMaxWidth().clip(rs(40)).background(androidx.compose.ui.graphics.lerp(p.surface, tone, 0.1f)).padding(horizontal = 16.dp, vertical = 12.dp)) {
      if (pkg.isEmpty()) Text("Package name, for example graphifyy", color = p.muted, fontSize = 14.sp)
      androidx.compose.foundation.text.BasicTextField(pkg, { pkg = it }, singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = p.text, fontSize = 14.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(p.text), modifier = Modifier.fillMaxWidth())
    }
    Spacer(Modifier.height(10.dp))
    Pill("Add package") { st.addCliPlugin(mgr, pkg, null, null); pkg = "" }
    TextButton({ st.addCliPlugin("pip", "graphifyy", "safishamsi/graphify", "skills/graphify") }, Modifier.fillMaxWidth()) { Text("Add graphify (knowledge graphs for code and docs)", color = p.text, fontSize = 14.sp) }
  }
}


@Composable
fun LinkSafetyPanel(st: AppState) {
  val p = LocalPal.current
  val tone = if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
  var key by remember { mutableStateOf(st.vtKey) }
  var on by remember { mutableStateOf(st.vtOn) }
  var ask by remember { mutableStateOf(st.askOn) }
  Column {
    Box(Modifier.size(52.dp).clip(rs(18)).background(androidx.compose.ui.graphics.lerp(p.bg, tone, 0.14f)), contentAlignment = Alignment.Center) { Lucide("shield", p.text, 28.dp) }
    Spacer(Modifier.height(14.dp))
    Text("Safety checks", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
    Text("Before Nexa opens any web page it checks the link with VirusTotal. If a link is flagged, Nexa picks a different site. This needs a free VirusTotal API key from virustotal.com (your profile, API key).", color = p.muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = 10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) { Text("Check links", color = p.text, fontSize = 16.sp, modifier = Modifier.weight(1f)); Switch(on, { on = it; st.saveVt(key, it) }) }
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) { Text("Ask before running commands and tools", color = p.text, fontSize = 16.sp, modifier = Modifier.weight(1f)); Switch(ask, { ask = it; st.saveAsk(it) }) }
    Spacer(Modifier.height(8.dp))
    Box(Modifier.fillMaxWidth().clip(rs(40)).background(androidx.compose.ui.graphics.lerp(p.bg, tone, 0.14f)).padding(horizontal = 18.dp, vertical = 14.dp)) {
      if (key.isEmpty()) Text("VirusTotal API key", color = p.muted, fontSize = 15.sp)
      androidx.compose.foundation.text.BasicTextField(key, { key = it }, singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = p.text, fontSize = 15.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(p.text), visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
    }
    Spacer(Modifier.height(14.dp))
    Pill("Save") { st.saveVt(key, on); st.saveAsk(ask); st.vtDialog = false }
    TextButton({ st.vtDialog = false }, Modifier.fillMaxWidth()) { Text("Cancel", color = p.text) }
  }
}

@Composable
fun DownloadPrompt(st: AppState, modifier: Modifier) {
  val p = LocalPal.current
  val tone = if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
  AnimatedVisibility(st.dl != null, modifier.navigationBarsPadding().padding(12.dp), enter = fadeIn(tween(240)) + slideInVertically(tween(380, easing = NxEase)) { it }, exit = fadeOut(tween(200)) + slideOutVertically(tween(300, easing = NxEase)) { it }) {
    val f = st.dl
    Column(Modifier.fillMaxWidth().shadow(18.dp, rs(24)).clip(rs(24)).background(androidx.compose.ui.graphics.lerp(p.bg, tone, 0.14f)).padding(16.dp)) {
      Text("Downloaded " + (f?.name ?: "") + ". Add to workspace?", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2)
      Spacer(Modifier.height(10.dp))
      Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("General", color = p.onAccent, fontSize = 14.sp, maxLines = 1, modifier = Modifier.clip(rs(40)).background(p.accent).pressable { st.addDownload("", "General") }.padding(horizontal = 16.dp, vertical = 10.dp))
        st.projects.forEach { pr -> Text(pr.name, color = p.text, fontSize = 14.sp, maxLines = 1, modifier = Modifier.clip(rs(40)).background(androidx.compose.ui.graphics.lerp(p.bg, tone, 0.2f)).pressable { st.addDownload(pr.id, pr.name) }.padding(horizontal = 16.dp, vertical = 10.dp)) }
        Text("Not now", color = p.muted, fontSize = 14.sp, modifier = Modifier.clip(rs(40)).pressable { st.dl = null }.padding(horizontal = 12.dp, vertical = 10.dp))
      }
    }
  }
}


@Composable
fun AssistantPanel(st: AppState) { AssistantSettings(st) }


/** A small pill that grows out of a dot, reshapes itself when the message changes, and shrinks away. */
@Composable
fun MorphToast(text: String?, undo: (() -> Unit)?, modifier: Modifier, onUndo: () -> Unit) {
  val p = LocalPal.current
  var last by remember { mutableStateOf("") }
  if (text != null) last = text
  val tone = if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
  AnimatedVisibility(text != null, modifier.statusBarsPadding().padding(top = 10.dp, start = 24.dp, end = 24.dp),
    enter = fadeIn(tween(140)) + androidx.compose.animation.scaleIn(spring(0.62f, 420f), initialScale = 0.25f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)) + expandHorizontally(spring(0.78f, 360f), expandFrom = Alignment.CenterHorizontally),
    exit = fadeOut(tween(160)) + androidx.compose.animation.scaleOut(tween(220, easing = NxEase), targetScale = 0.3f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)) + shrinkHorizontally(tween(240, easing = NxEase), shrinkTowards = Alignment.CenterHorizontally)) {
    Box(Modifier.shadow(10.dp, rs(40)).clip(rs(40)).background(androidx.compose.ui.graphics.lerp(p.surface, tone, 0.04f)).border(1.dp, tone.copy(alpha = 0.08f), rs(40)).animateContentSize(spring(0.8f, 420f))) {
      AnimatedContent(last, transitionSpec = { (fadeIn(tween(200, delayMillis = 60)) + slideInVertically(tween(260, easing = NxEase)) { it / 2 }) togetherWith (fadeOut(tween(100)) + slideOutVertically(tween(180)) { -it / 2 }) using SizeTransform(clip = false) }, label = "toast") { t ->
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(t, color = p.text, fontSize = 14.sp, maxLines = 2, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 12.dp, end = if (undo != null) 8.dp else 20.dp))
          if (undo != null) Text("Undo", color = p.accent, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(end = 6.dp).clip(rs(40)).pressable { onUndo() }.padding(horizontal = 14.dp, vertical = 12.dp))
        }
      }
    }
  }
}


/** A calm placeholder block that gently pulses while real content loads. */
@Composable
fun Skeleton(modifier: Modifier = Modifier, radius: Int = 12) {
  val p = LocalPal.current
  val a by androidx.compose.animation.core.rememberInfiniteTransition(label = "sk").animateFloat(0.35f, 0.75f, androidx.compose.animation.core.infiniteRepeatable(tween(900, easing = NxEase), androidx.compose.animation.core.RepeatMode.Reverse), label = "ska")
  Box(modifier.clip(rs(radius)).background(p.muted.copy(alpha = a * 0.3f)))
}
