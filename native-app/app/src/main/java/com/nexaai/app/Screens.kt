@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.nexaai.app

import androidx.compose.foundation.basicMarquee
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
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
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
    val dim by androidx.compose.animation.core.animateFloatAsState(if (st.incognito) 0.3f else 0f, tween(700, easing = NxEase), label = "dim")
    if (!st.accepted) Gate(st) else if (st.needGithub) GithubGate(st) else if (st.needName) NamePrompt(st) else CompositionLocalProvider(LocalOpenDoc provides { d -> st.view(d) }) { Home(st) }
    UnlockHost(st)
    androidx.compose.animation.AnimatedVisibility(st.cameraOn, enter = androidx.compose.animation.fadeIn(tween(300)), exit = androidx.compose.animation.fadeOut(tween(220))) { LiveCamera(st) }
    androidx.compose.animation.AnimatedVisibility(st.callOn, enter = androidx.compose.animation.fadeIn(tween(300)) + androidx.compose.animation.scaleIn(spring(0.8f, 300f), initialScale = 0.6f), exit = androidx.compose.animation.fadeOut(tween(200)) + androidx.compose.animation.scaleOut(tween(220), targetScale = 0.8f)) { VoiceCall(st) }
    st.notice?.let { n -> LaunchedEffect(n) { if (st.undoFor != n) st.undo = null; kotlinx.coroutines.delay(if (st.undo != null) 6000 else 3000); if (st.notice == n) { st.notice = null; st.undo = null } } }
    MorphToast(st.notice, st.undo, Modifier.align(Alignment.TopCenter)) { st.undo?.invoke(); st.undo = null; st.notice = null }
    if (dim > 0.005f) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = dim)))
    InstallOverlay(st)
    st.tokenFor?.let { c ->
      var tok by remember(c.id) { mutableStateOf("") }
      val ctxT = androidx.compose.ui.platform.LocalContext.current
      val page = if (c.url.contains("githubcopilot.com")) "https://github.com/settings/personal-access-tokens/new" else null
      AppDialog(onDismissRequest = { st.tokenFor = null }, title = { Text("Connect ${c.name}") },
        text = { Column {
          Text("${c.name} doesn't let apps sign in automatically. Create an access token on its website, copy it, and paste it here. Nexa keeps it encrypted on this phone.", color = p.muted, fontSize = 14.sp, lineHeight = 21.sp)
          if (page != null) AppTextButton({ st.askLink(page) }, contentPadding = PaddingValues(vertical = 8.dp)) { Text("Open GitHub token page", color = p.text) }
          Field("Access token", tok, secret = true) { tok = it }
        } },
        confirmButton = { AppTextButton({ st.saveToken(c, tok) }) { Text("Connect") } }, dismissButton = { AppTextButton({ st.tokenFor = null }) { Text("Cancel") } })
    }
    SchedWarnDialog(st)
    SchedAskDialog(st)
    FolderAskDialog(st)
    EarsDialog()
    CrashInfo.text?.let { t ->
      AppDialog(onDismissRequest = { CrashInfo.text = null }, title = { Text("Nexa closed unexpectedly") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()).heightIn(max = 320.dp)) { Text(t, fontSize = 11.sp, lineHeight = 15.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace) } },
        confirmButton = { val cb = androidx.compose.ui.platform.LocalClipboardManager.current; AppTextButton({ cb.setText(androidx.compose.ui.text.AnnotatedString(t)); CrashInfo.text = null }) { Text("Copy") } },
        dismissButton = { AppTextButton({ CrashInfo.text = null }) { Text("Close") } })
    }
    st.confirmReq?.let { c -> ConfirmMorph(c, { st.confirmReq = null }, { st.confirmReq = null; Haptic.heavy(); c.onYes() }) }
    st.renderReq?.let { RenderChoice(st, it) }
    if (st.assistDialog) androidx.compose.ui.window.Dialog({ st.assistDialog = false }) { Column(Modifier.clip(rs(24)).background(p.surface).border(1.dp, p.line, rs(24)).padding(22.dp)) { AssistantPanel(st) } }
    if (st.vtDialog) androidx.compose.ui.window.Dialog({ st.vtDialog = false }) { Column(Modifier.clip(rs(24)).background(p.surface).border(1.dp, p.line, rs(24)).padding(22.dp)) { LinkSafetyPanel(st) } }
    DownloadPrompt(st, Modifier.align(Alignment.BottomCenter))
    if (st.ghDialog) androidx.compose.ui.window.Dialog({ st.ghCancel() }) { Column(Modifier.clip(rs(24)).background(p.surface).border(1.dp, p.line, rs(24)).padding(22.dp)) { GithubPanel(st, false) } }
    ChoiceDialog(st)
    AskDialog(st)
    LinkDialog(st)
    DiffDialog(st)
    st.ask?.takeIf { it.chatId.isEmpty() || it.chatId == st.current.id }?.let { a ->
      androidx.compose.ui.window.Dialog({ st.answer(2) }) {
        Column(Modifier.clip(rs(24)).background(p.surface).border(1.dp, p.line, rs(24)).padding(22.dp)) {
          Text("Allow ${a.conn}?", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
          Spacer(Modifier.height(Sp.s))
          Text("Nexa wants to use ${a.tool}.", color = p.muted, fontSize = 14.sp)
          if (a.args != "{}") { Spacer(Modifier.height(Sp.s)); Text(a.args, color = p.muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace, maxLines = 4) }
          Spacer(Modifier.height(Sp.l))
          Pill("Allow once") { st.answer(0) }
          Spacer(Modifier.height(Sp.s))
          Pill("Always allow") { st.answer(1) }
          AppTextButton({ st.answer(2) }, Modifier.fillMaxWidth()) { Text("Deny", color = p.text) }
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
  Box(modifier.fillMaxWidth().height(48.dp).graphicsLayer { scaleX = sc; scaleY = sc }.clip(rs(40)).background(p.accent).clickable(interactionSource = src, indication = null, onClick = onClick).padding(horizontal = Sp.l), contentAlignment = Alignment.Center) { Text(label, color = p.onAccent, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1200)) }
}

/** A legal or help document, opened full screen like a real app's own page: numbered sections, readable type, back arrow. */
@Composable
fun DocDialog(title: String, body: String, onClose: () -> Unit) {
  androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    val p = LocalPal.current
    val sections = remember(body) { body.trim().split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }.map { it.lines().first().trim() to it.lines().drop(1).map { l -> l.trim() }.filter { l -> l.isNotEmpty() } } }
    val numbered = title != "Credits and licences"
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().navigationBarsPadding()) {
      Row(Modifier.fillMaxWidth().padding(horizontal = Sp.s, vertical = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
        AppIconButton(onClose) { Lucide("arrow-left", p.text, 24.dp) }
        Text(title, color = p.text, style = Type.title, modifier = Modifier.weight(1f), maxLines = 1)
      }
      Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Sp.l)) {
        Spacer(Modifier.height(Sp.s))
        Text(title, color = p.text, style = Type.display)
        Text("Nexa  ·  Version 4  ·  Effective " + POLICY_DATE, color = p.muted, style = Type.caption, modifier = Modifier.padding(top = Sp.xs, bottom = Sp.s))
        sections.forEachIndexed { n, (h, lines) ->
          if (lines.isEmpty() && n == 0) { Text(h, color = p.text, style = Type.body, modifier = Modifier.padding(top = Sp.m)) }
          else {
            Text((if (numbered) "${n + 1}.  " else "") + h, color = p.text, style = Type.title, modifier = Modifier.padding(top = 26.dp, bottom = Sp.s))
            lines.forEach { l -> Text(l, color = p.muted, style = Type.body.copy(lineHeight = 25.sp), modifier = Modifier.padding(bottom = Sp.s)) }
          }
        }
        Spacer(Modifier.height(Sp.l))
        Text("Questions about this page: 63gamerxd@gmail.com", color = p.muted, style = Type.caption)
        Spacer(Modifier.height(40.dp))
      }
    }
  }
}

@Composable
fun Gate(st: AppState) {
  val p = LocalPal.current
  var doc by remember { mutableStateOf<String?>(null) }
  var ok by remember { mutableStateOf(false) }
  val small = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 660
  val docs = listOf("Privacy Policy", "Terms of Use", "Consumer Terms", "Usage Policy", "Copyright and Takedown")
  val sentence = remember(p.text, p.accent) {
    androidx.compose.ui.text.buildAnnotatedString {
      append("I have read and accept the ")
      fun link(d: String) { pushStringAnnotation("doc", d); pushStyle(androidx.compose.ui.text.SpanStyle(color = p.text, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline, fontWeight = FontWeight.Medium)); append(d); pop(); pop() }
      link(docs[0]); append(", the "); link(docs[1]); append(", the "); link(docs[2]); append(", the "); link(docs[3]); append(" and the "); link(docs[4])
      append(". I am at least 18 years old, and I understand that AI replies can be wrong.")
    }
  }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
    ScrollCenter(Modifier.weight(1f).padding(horizontal = Sp.l)) {
      Logo(if (small) 72.dp else 104.dp, roam = true)
      Spacer(Modifier.height(Sp.xl))
      Text("Welcome to Nexa", color = p.text, style = Type.display)
      Spacer(Modifier.height(Sp.s))
      Text("Please read how Nexa handles your data and how to use it. You need to accept to continue. Tap a name below to read it.", color = p.muted, style = Type.body)
      Spacer(Modifier.height(Sp.xl))
      Row(Modifier.fillMaxWidth().padding(bottom = Sp.l), verticalAlignment = Alignment.Top) {
        Box(Modifier.width(40.dp).height(48.dp).pressable { ok = !ok }) {
          Box(Modifier.padding(top = 11.dp).size(26.dp).border(2.dp, if (ok) p.accent else p.muted, rs(48)).clip(rs(48)).background(if (ok) p.accent else androidx.compose.ui.graphics.Color.Transparent), contentAlignment = Alignment.Center) { if (ok) Lucide("check", p.onAccent, 16.dp) }
        }
        androidx.compose.foundation.text.ClickableText(sentence, style = androidx.compose.ui.text.TextStyle(color = p.text, fontSize = 15.sp, lineHeight = 23.sp), modifier = Modifier.weight(1f).padding(top = Sp.m)) { off ->
          val hit = sentence.getStringAnnotations("doc", off, off).firstOrNull()
          if (hit != null) doc = hit.item else ok = !ok
        }
      }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = Sp.l, vertical = Sp.l)) {
      Box(Modifier.fillMaxWidth().height(56.dp).clip(rs(40)).background(if (ok) p.accent else p.surface).pressable { if (ok) st.accept() else st.notice = "Tick the box to accept first" }, contentAlignment = Alignment.Center) {
        Text(if (ok) "Continue" else "Accept to continue", color = if (ok) p.onAccent else p.muted, fontSize = 17.sp, fontWeight = FontWeight.Medium)
      }
    }
  }
  doc?.let { DocDialog(it, when (it) { "Privacy Policy" -> PRIVACY; "How features work" -> FEATURES; "Consumer Terms" -> CONSUMER; "Credits and licences" -> CREDITS; "Acceptable Use", "Usage Policy" -> AUP; "Responsible Disclosure Policy" -> RDP; "Copyright and Takedown" -> COPYRIGHT; else -> TERMS }) { doc = null } }
}

@Composable
fun NamePrompt(st: AppState) {
  val p = LocalPal.current
  var name by remember { mutableStateOf("") }
  var err by remember { mutableStateOf<String?>(null) }
  var busy by remember { mutableStateOf(false) }
  ScrollCenter(Modifier.statusBarsPadding().navigationBarsPadding().imePadding().padding(Sp.xl)) {
    Logo(48.dp)
    Spacer(Modifier.height(Sp.l))
    Text("What should Nexa call you?", color = p.text, fontSize = 28.sp, fontWeight = FontWeight.Medium, lineHeight = 34.sp, modifier = Modifier.enter(0))
    Spacer(Modifier.height(Sp.s))
    Text("A first name or nickname. It stays on this phone and you can change it later.", color = p.muted, fontSize = 16.sp, lineHeight = 23.sp, modifier = Modifier.enter(60))
    Spacer(Modifier.height(Sp.l))
    Box(Modifier.enter(120)) { Field("Your name", name) { name = it.filter { c -> c.isLetter() || c == ' ' }.take(40); err = null } }
    err?.let { Text(it, color = p.err, fontSize = 14.sp, modifier = Modifier.padding(bottom = Sp.s)) }
    Box(Modifier.fillMaxWidth().height(54.dp).clip(rs(40)).background(if (name.isNotBlank() && !busy) p.accent else p.muted.copy(alpha = 0.4f)).pressable {
      if (name.isNotBlank() && !busy) { busy = true; st.saveName(name.trim()) { why -> busy = false; err = why } }
    }, contentAlignment = Alignment.Center) { Text(if (busy) "Checking" else "Continue", color = p.onAccent, fontSize = 17.sp, fontWeight = FontWeight.Medium) }
    AppTextButton({ st.store.nameAsked = true; st.needName = false }, Modifier.align(Alignment.CenterHorizontally)) { Text("Skip for now", color = p.muted) }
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
  if (Engine.state != "ready") { Text("FreeLLMAPI is still starting. Open Terminal to watch its progress.", color = p.muted, fontSize = 15.sp, modifier = Modifier.padding(Sp.l)); return }
  Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = Sp.m, vertical = Sp.xs).clip(rs(16)).background(p.surface).border(1.dp, p.line, rs(16)).padding(start = Sp.m, end = Sp.xs, top = Sp.xs, bottom = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text("Your API key", color = p.muted, fontSize = 12.sp)
        Text(key?.let { if (show) it else "•".repeat(14) + it.takeLast(4) } ?: (err ?: "Loading"), color = p.text, fontSize = 14.sp, maxLines = 1, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
      }
      AppIconButton({ show = !show }) { Lucide(if (show) "eye-off" else "eye", p.text, 20.dp) }
      AppIconButton({ key?.let { clip.setText(androidx.compose.ui.text.AnnotatedString(it)); st.notice = "API key copied" } }) { Lucide("copy", p.text, 20.dp) }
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
  val pickedP = remember { mutableStateListOf<String>() }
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
  androidx.activity.compose.BackHandler(enabled = st.wins.isNotEmpty() || drawer.isOpen || selecting || screen != 0) {
    when {
      st.wins.isNotEmpty() -> st.wins.last().id.let { id -> if (id !in st.closing) st.closing.add(id) }
      drawer.isOpen -> scope.launch { drawer.close() }
      selecting -> { selecting = false; picked.clear(); pickedP.clear() }
      else -> screen = 0
    }
  }
  ModalNavigationDrawer(drawerState = drawer, gesturesEnabled = screen == 0, drawerContent = {
    ModalDrawerSheet(drawerContainerColor = p.surface, drawerShape = androidx.compose.foundation.shape.RoundedCornerShape(0.dp), modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.fillMaxHeight().statusBarsPadding().navigationBarsPadding().padding(Sp.l)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Logo(36.dp); Spacer(Modifier.width(Sp.m)); Text("Nexa", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)); AppIconButton({ scope.launch { drawer.close() } }) { Lucide("x", p.text, 22.dp) } }
        Spacer(Modifier.height(Sp.l))
        SearchBox("Search", q) { q = it }
        Spacer(Modifier.height(Sp.l))
        Row(Modifier.fillMaxWidth().padding(start = Sp.m, bottom = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
          Text("Projects", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.muted, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
          Box(Modifier.size(36.dp).clip(rs(40)).pressable { editing = Project(id = "", name = ""); pName = ""; pIns = "" }, contentAlignment = Alignment.Center) { Lucide("plus", p.text, 18.dp) }
        }
        st.projects.forEach { pr ->
          var open by remember(pr.id) { mutableStateOf(false) }
          val inside = st.chats.filter { it.project == pr.id }
          Column(Modifier.fillMaxWidth().animateContentSize(tween(360, easing = NxEase))) {
            Row(Modifier.fillMaxWidth().clip(rs(14)).background(if (pr.id in pickedP) p.recess else androidx.compose.ui.graphics.Color.Transparent).pressableLong({ selecting = true; if (pr.id !in pickedP) pickedP.add(pr.id) }) { if (selecting) { if (pr.id in pickedP) pickedP.remove(pr.id) else pickedP.add(pr.id) } else open = !open }.padding(start = Sp.m, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
              Lucide(if (selecting && pr.id in pickedP) "check" else "folder", if (pr.id in pickedP) p.text else p.muted, 18.dp); Spacer(Modifier.width(Sp.m))
              Text(pr.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
              var pmenu by remember { mutableStateOf(false) }
              Box {
                Box(Modifier.size(44.dp).clip(rs(40)).pressable { pmenu = true }, contentAlignment = Alignment.Center) { Lucide("ellipsis", p.muted, 20.dp) }
                AppMenu(pmenu, { pmenu = false }, shape = rs(18), containerColor = p.recess) {
                  MenuRow("plus", "New chat", false) { pmenu = false; st.newChat(pr.id); screen = 0; scope.launch { drawer.close() } }
                  MenuRow("pencil", "Rename or edit", false) { pmenu = false; editing = pr; pName = pr.name; pIns = pr.instructions }
                  MenuRow("folder", "Open workspace", false) { pmenu = false; Work.useProject(pr.id); st.openWin(Win("code", "code", "Workspace", "folder")); scope.launch { drawer.close() } }
                  MenuRow("trash", "Delete", true) { pmenu = false; st.confirm("Delete project?", "\"${pr.name}\" is removed. Its chats stay.", "Delete") { st.deleteProject(pr) } }
                }
              }
            }
            if (open) {
              Row(Modifier.fillMaxWidth().padding(start = Sp.l).clip(rs(12)).pressable { st.newChat(pr.id); screen = 0; scope.launch { drawer.close() } }.padding(horizontal = Sp.m, vertical = Sp.s), verticalAlignment = Alignment.CenterVertically) {
                Lucide("plus", p.text, 16.dp); Spacer(Modifier.width(Sp.s)); Text("New chat in " + pr.name, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
              }
              inside.forEach { c ->
                ChatRow(st, c, 24, selecting, c.id in picked, { if (c.id in picked) picked.remove(c.id) else picked.add(c.id) }, { selecting = true; if (c.id !in picked) picked.add(c.id) },
                  { st.openGuarded(c) { screen = 0; scope.launch { drawer.close() } } }, { renaming = c; newName = c.title })
              }
            }
          }
        }
        Spacer(Modifier.height(Sp.s))
        Text("Recent", color = p.muted, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = Sp.m, bottom = Sp.xs))
        val shown = st.chats.filter { (q.isNotBlank() || st.projectOf(it) == null) && (q.isBlank() || it.title.contains(q, true) || it.msgs.any { m -> m.text.contains(q, true) }) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          itemsIndexed(shown, key = { _, it -> it.id }) { idx, c ->
            Box(Modifier.animateItem().enter(Mx.stagger(idx), dxDp = -10f)) {
              ChatRow(st, c, 0, selecting, c.id in picked, { if (c.id in picked) picked.remove(c.id) else picked.add(c.id) }, { selecting = true; if (c.id !in picked) picked.add(c.id) },
                { st.openGuarded(c) { screen = 0; scope.launch { drawer.close() } } }, { renaming = c; newName = c.title })
            }
          }
        }
        androidx.compose.animation.AnimatedVisibility(selecting, enter = androidx.compose.animation.fadeIn(tween(260, easing = NxEase)) + androidx.compose.animation.expandVertically(tween(320, easing = NxEase)), exit = androidx.compose.animation.fadeOut(tween(200, easing = NxEase)) + androidx.compose.animation.shrinkVertically(tween(280, easing = NxEase))) { SegRow(Modifier.padding(top = Sp.xs)) {
          Seg("All", first = true) { val all = shown.map { it.id } + st.chats.filter { st.projectOf(it) != null }.map { it.id }; if (picked.size >= all.distinct().size && pickedP.size >= st.projects.size) { picked.clear(); pickedP.clear() } else { picked.clear(); picked.addAll(all.distinct()); pickedP.clear(); pickedP.addAll(st.projects.map { it.id }) } }
          Seg("Cancel") { selecting = false; picked.clear(); pickedP.clear() }
          Seg("Delete" + if (picked.isEmpty() && pickedP.isEmpty()) "" else " (" + (picked.size + pickedP.size) + ")", tone = DangerRed, strong = picked.isNotEmpty() || pickedP.isNotEmpty()) {
            if (picked.isNotEmpty() || pickedP.isNotEmpty()) { val ids = picked.toList(); val pids = pickedP.toList(); st.confirm("Delete selected?", "" + ids.size + " chat(s) and " + pids.size + " project(s) are removed. Chats inside a project stay.", "Delete") { st.deleteSelected(ids, pids); selecting = false; picked.clear(); pickedP.clear() } }
          }
        } }
        Spacer(Modifier.height(Sp.s))
        Row(Modifier.fillMaxWidth().height(52.dp).clip(rs(40)).background(p.accent).pressable { st.newChat(); screen = 0; scope.launch { drawer.close() } }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
          Lucide("plus", p.onAccent, 20.dp); Spacer(Modifier.width(Sp.s)); Text("New chat", color = p.onAccent, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(Sp.s))
        Spacer(Modifier.height(1.dp))
        Row(Modifier.fillMaxWidth().padding(top = Sp.s).clip(rs(14)).pressable { settingsTab = 3; screen = 1; scope.launch { drawer.close() } }.padding(vertical = Sp.xs, horizontal = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
          Box(Modifier.size(40.dp).clip(rs(48)).background(p.accent), contentAlignment = Alignment.Center) { Text((st.store.name.firstOrNull()?.uppercase() ?: "?"), color = p.onAccent, fontSize = 18.sp, fontWeight = FontWeight.Medium) }
          Spacer(Modifier.width(Sp.m))
          Column(Modifier.weight(1f)) { Text(st.store.name.ifBlank { "Your profile" }, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1); Text("Add what you like", color = p.muted, fontSize = 13.sp) }
          AppIconButton({ st.openWin(Win("gws", "gws", "All workspaces", "folder")); scope.launch { drawer.close() } }) { Lucide("folder", p.text, 22.dp) }
          AppIconButton({ settingsTab = 0; screen = 1; scope.launch { drawer.close() } }) { Lucide("sliders-horizontal", p.text, 22.dp) }
        }
      }
    }
  }) {
    Box(Modifier.fillMaxSize()) {
      AnimatedContent(screen, transitionSpec = { val fwd = targetState > initialState; (slideInHorizontally(tween(460, easing = NxEase)) { if (fwd) it else -it / 3 } + fadeIn(tween(300))) togetherWith (slideOutHorizontally(tween(460, easing = NxEase)) { if (fwd) -it / 3 else it } + fadeOut(tween(240))) }, label = "screen") { sc ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Box(Modifier.widthIn(max = 760.dp).fillMaxSize()) { when (sc) { 1 -> SettingsScreen(st, settingsTab, { win = 4 }, { win = 6 }, { win = 7 }, { win = it }) { screen = 0 }; else -> ChatScreen(st, { scope.launch { drawer.open() } }, { tools = !tools }, tools) } } }
      }
      run {
        val dockOn = screen == 0 && st.projectOf(st.current) != null && !tools
        val tone = p.text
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
          Column(Modifier.align(Alignment.CenterEnd).padding(end = Sp.xs)
            .offset { androidx.compose.ui.unit.IntOffset(dx.value.toInt(), (dy.value - lift).toInt()) }
            .graphicsLayer { val v = pop.value; translationX = (1f - v.coerceAtMost(1f)) * (size.width + 30.dp.toPx()); scaleX = 0.55f + 0.45f * v; scaleY = 0.55f + 0.45f * v; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f); alpha = (v * 3f).coerceIn(0f, 1f) }
            .pointerInput(Unit) { detectDragGestures(onDragEnd = { scope.launch { val tx = if (dx.value < -maxX / 2f) -maxX else 0f; launch { dx.animateTo(tx, spring(0.8f, 320f)) } } }) { c, d -> c.consume(); scope.launch { dx.snapTo((dx.value + d.x).coerceIn(-maxX, 0f)); dy.snapTo((dy.value + d.y).coerceIn(-maxY, maxY)) } } }
            .depth(12, rs(24)).clip(rs(24)).background(p.recess).padding(Sp.xs), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(Triple("folder", "code", "Workspace"), Triple("terminal", "shell", "Shell"), Triple("globe", "browser", "Browser")).forEachIndexed { i, (ic, id, ttl) ->
              val on = st.wins.any { it.id == id }
              Box(Modifier.size(44.dp).graphicsLayer { val v = itemPop[i].value; scaleX = v; scaleY = v; alpha = v.coerceIn(0f, 1f) }.clip(rs(18)).background(if (on) p.recess else androidx.compose.ui.graphics.Color.Transparent).pressable { st.toggleWin(Win(id, id, ttl, ic)) }, contentAlignment = Alignment.Center) { Lucide(ic, p.text, 22.dp) }
            }
          }
        }
      }
      var lastWin by remember { mutableStateOf(0) }
      if (win != 0) lastWin = win
      androidx.compose.animation.AnimatedVisibility(win != 0 && (screen == 0 || screen == 1), Modifier.fillMaxSize(),
        enter = fadeIn(tween(220, easing = NxEase)) + androidx.compose.animation.slideInHorizontally(tween(320, easing = NxEase)) { it / 5 },
        exit = fadeOut(tween(160)) + androidx.compose.animation.slideOutHorizontally(tween(260, easing = NxEase)) { it / 5 }) {
        androidx.activity.compose.BackHandler(win != 0) { win = 0 }
        Box(Modifier.fillMaxSize().background(p.bg).pointerInput(Unit) { detectTapGestures { } }) {
          when (lastWin) {
            3 -> ExtensionsScreen(st) { win = 0 }
            5 -> DiscoverScreen(st) { win = 0 }
            4 -> LogScreen { win = 0 }
            7 -> Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
              Row(Modifier.padding(horizontal = Sp.m, vertical = Sp.s), verticalAlignment = Alignment.CenterVertically) { AppIconButton({ win = 0 }) { Lucide("arrow-left", p.text, 24.dp) }; Text("FreeLLMAPI", color = p.text, style = Type.title) }
              Box(Modifier.weight(1f)) { CompositionLocalProvider(LocalInWindow provides true) { FreeLlmWindow(st) } }
            }
            else -> KeysScreen(st) { win = 0 }
          }
        }
      }
    }
  }
  st.wins.toList().forEachIndexed { i, w -> key(w.id) { FloatingWindow(w.title, w.icon, { st.closeWin(w.id) }, slot = i, closeNow = w.id in st.closing) { CompositionLocalProvider(LocalInWindow provides true) { WinContent(st, w) } } } }
  editing?.let { e ->
    AppDialog(onDismissRequest = { editing = null }, title = { Text(if (e.id.isEmpty()) "New project" else "Edit project") },
      text = { Column { Field("Name", pName) { pName = it }
        AppTextField(pIns, { pIns = it }, Modifier.fillMaxWidth(), label = "Instructions for every chat", minHeight = 120.dp) } },
      confirmButton = { AppTextButton({ st.saveProject(e.id.ifEmpty { null }, pName, pIns); if (pName.isNotBlank()) editing = null }) { Text("Save") } }, dismissButton = { AppTextButton({ editing = null }) { Text("Cancel") } })
  }
  renaming?.let { c ->
    AppDialog(onDismissRequest = { renaming = null }, title = { Text("Rename chat") }, text = { Field("Name", newName) { newName = it } },
      confirmButton = { AppTextButton({ st.rename(c, newName); renaming = null }) { Text("Save") } }, dismissButton = { AppTextButton({ renaming = null }) { Text("Cancel") } })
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
  // The microphone is Nexa's own (Ears), on the phone. It fills the box with what it hears.
  val ctxM = androidx.compose.ui.platform.LocalContext.current
  var listening by remember { mutableStateOf(false) }
  var heardLive by remember { mutableStateOf("") }
  var micLevel by remember { mutableFloatStateOf(0f) }
  val micSess = remember { arrayOfNulls<Ears.Session>(1) }
  DisposableEffect(Unit) { onDispose { micSess[0]?.cancel() } }
  fun startMic() {
    Ears.ensure(ctxM) {
      heardLive = ""; micLevel = 0f; listening = true
      val s = Ears.Session(ctxM, false, { heardLive = it }, { t0 -> text = (text + " " + t0).trim() }, { micLevel = it }, { e -> listening = false; micSess[0] = null; if (e != null) st.notice = e })
      micSess[0] = s; s.start()
    }
  }
  val micPerm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok -> if (ok) startMic() else st.notice = "Microphone is off for Nexa. Turn it on in Android settings." }
  var stick by remember { mutableStateOf(true) }
  var composerH by remember { mutableIntStateOf(0) }
  LaunchedEffect(list) { snapshotFlow { list.isScrollInProgress to list.canScrollForward }.collect { (moving, more) -> if (moving && more) stick = false else if (!more) stick = true } }
  LaunchedEffect(c.msgs.size) { stick = true }
  LaunchedEffect(c.msgs.size, total) { if (stick && c.msgs.isNotEmpty()) { list.scrollToItem(c.msgs.size - 1); list.dispatchRawDelta(100000f) } }

  var chatMenu by remember { mutableStateOf(false) }
  var searching by remember(c.id) { mutableStateOf(false) }
  var outline by remember(c.id) { mutableStateOf(false) }
  var sq0 by remember(c.id) { mutableStateOf("") }
  var sAt by remember(c.id) { mutableIntStateOf(0) }
  val ctxChat = androidx.compose.ui.platform.LocalContext.current
  val scope0 = androidx.compose.runtime.rememberCoroutineScope()
  val hits0 = remember(c.msgs.size, sq0) { ChatTools.find(c, sq0) }
  LaunchedEffect(sAt, hits0) { if (hits0.isNotEmpty()) { stick = false; list.animateScrollToItem(hits0[sAt.coerceIn(0, hits0.size - 1)]) } }
  if (st.codeChats[c.id] == true) { NexaTerminal(st, c); return }
  Box(Modifier.fillMaxSize().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 760.dp).fillMaxWidth().imePadding().navigationBarsPadding().statusBarsPadding()) {
  Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().padding(vertical = Sp.s), verticalAlignment = Alignment.CenterVertically) {
      Spacer(Modifier.width(Sp.l)); RoundBtn("menu", onClick = openDrawer)
      Column(Modifier.weight(1f).padding(horizontal = Sp.m), horizontalAlignment = Alignment.CenterHorizontally) {
        if (Engine.state != "ready") Text("Starting engine", color = p.muted, fontSize = 12.5.sp, modifier = Modifier.clip(rs(40)).background(p.surface).border(1.dp, p.line, rs(40)).padding(horizontal = Sp.m, vertical = Sp.xs))
        if (c.msgs.isNotEmpty()) WavyTitle(c.title)
        if (st.incognito) Text("Incognito", color = p.muted, fontSize = 13.sp, maxLines = 1)
      }
      if (c.msgs.isNotEmpty() && !st.incognito) Box {
        RoundBtn("ellipsis") { chatMenu = true }
        AppMenu(chatMenu, { chatMenu = false }, shape = rs(18), containerColor = p.recess) {
          MenuRow("search", "Search in chat", false) { chatMenu = false; searching = true }
          MenuRow("list", "Message history", false) { chatMenu = false; outline = true }
          MenuRow("printer", "Print", false) { chatMenu = false; ChatTools.print(ctxChat, c) }
        }
      }
      Spacer(Modifier.width(Sp.s))
      RoundBtn("ghost", if (st.incognito) p.accent else p.text) { st.toggleIncognito() }; Spacer(Modifier.width(Sp.l))
    }
    if (searching && c.msgs.isNotEmpty()) ChatSearchBar(sq0, { sq0 = it; sAt = 0 }, hits0.size, sAt.coerceAtMost((hits0.size - 1).coerceAtLeast(0)),
      { if (hits0.isNotEmpty()) sAt = (sAt - 1 + hits0.size) % hits0.size }, { if (hits0.isNotEmpty()) sAt = (sAt + 1) % hits0.size }, { searching = false; sq0 = "" })
    if (outline) ChatOutline(c, { i -> scope0.launch { stick = false; list.animateScrollToItem(i) } }, { outline = false })
    val fmOut = androidx.compose.ui.platform.LocalFocusManager.current
    if (c.msgs.isEmpty()) {
      Column(Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) { detectTapGestures { fmOut.clearFocus() } }.padding(start = Sp.l, end = Sp.l, bottom = 56.dp), verticalArrangement = Arrangement.Center) {
        Logo(72.dp, Modifier.enter(0, dyDp = 14f)); Spacer(Modifier.height(Sp.xl))
        Text(hello, color = p.text, style = Type.display.copy(lineBreak = androidx.compose.ui.text.style.LineBreak.Heading), modifier = Modifier.enter(90, dyDp = 14f))
      }
    } else {
      Box(Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) { detectTapGestures { fmOut.clearFocus() } }) {
        LazyColumn(Modifier.fillMaxSize().fadeEdges(20.dp), state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp + with(androidx.compose.ui.platform.LocalDensity.current) { composerH.toDp() }), verticalArrangement = Arrangement.spacedBy(14.dp)) {
          items(c.msgs.size) { i -> Appear(i >= c.msgs.size - 2, c.msgs[i].role == "user") { Bubble(c.msgs[i], st.busyHere && i == c.msgs.lastIndex, !st.busy && i == c.msgs.lastIndex && c.msgs[i].role == "assistant") { st.regenerate() } } }
        }
        Box(Modifier.fillMaxWidth().height(28.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(p.bg, androidx.compose.ui.graphics.Color.Transparent))))
      }
    }
  }
  Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { composerH = it.height }) {
    st.error?.let { msg -> Row(Modifier.fillMaxWidth().swipeAway("error") { st.error = null }.padding(horizontal = Sp.m, vertical = Sp.xs).clip(rs(18)).background(p.recess).pressable { st.error = null }.padding(horizontal = Sp.m, vertical = Sp.s), verticalAlignment = Alignment.CenterVertically) { Lucide("info", DangerRed, 18.dp); Spacer(Modifier.width(Sp.s)); Text(msg, color = p.text, fontSize = 13.sp, lineHeight = 18.sp, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f)); Spacer(Modifier.width(Sp.s)); Lucide("x", p.muted, 16.dp) } }
    QuotaBanner(st)
    ModBand(st, c.id) { ins -> text = if (text.isBlank()) ins else text + ins }
    val sqM = Regex("(?:^|\\s)/([A-Za-z0-9._-]*)$").find(text)
    val sq = sqM?.groupValues?.get(1)
    if (sq != null && sqM != null) {
      val slashIdx = sqM.groups[1]!!.range.first - 1
      val hits = st.skills.filter { sq.isBlank() || it.name.contains(sq, true) || it.id.contains(sq, true) }.take(4)
      val cmds = if (slashIdx > 0) emptyList() else Cmds.every().filter { sq.isBlank() || it.name.startsWith(sq, true) }.take(if (sq.isBlank()) 6 else 5)
      Column(Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState()).padding(horizontal = Sp.m).clip(rs(20)).background(p.surface).border(1.dp, p.line, rs(20))) {
        cmds.forEach { k ->
          Column(Modifier.fillMaxWidth().pressable { text = text.substring(0, slashIdx) + "/" + k.name + " " }.padding(horizontal = Sp.l, vertical = Sp.s)) {
            Text("/" + k.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(k.desc, color = p.muted, fontSize = 13.sp, maxLines = 1)
          }
        }
        hits.forEach { s ->
          Column(Modifier.fillMaxWidth().pressable { text = text.substring(0, slashIdx) + "/" + s.id + " " }.padding(horizontal = Sp.l, vertical = Sp.s)) {
            Text("/" + s.id, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            if (s.desc.isNotBlank()) Text(s.desc, color = p.muted, fontSize = 13.sp, maxLines = 1)
          }
        }
        if (cmds.isEmpty() && hits.isEmpty()) Text("No command matches. Send it anyway and Nexa will work out what you mean.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(Sp.l))
      }
    }
    if (listening) ListenOverlay(micLevel, heardLive, onDone = { micSess[0]?.finish() }, onCancel = { micSess[0]?.cancel(); listening = false; micSess[0] = null })
    var picker by remember { mutableStateOf(false) }
    var effMenu by remember { mutableStateOf(false) }
    if (picker) AppDialog(onDismissRequest = { picker = false }, title = { Text("Model") }, text = { ModelPicker(st) }, confirmButton = { AppTextButton({ picker = false }) { Text("Done") } })
    AnimatedVisibility(st.editBackup != null, enter = expandVertically(spring(0.85f, 420f)) + fadeIn(tween(200)), exit = shrinkVertically(tween(220, easing = NxEase)) + fadeOut(tween(140))) {
      Row(Modifier.fillMaxWidth().padding(horizontal = Sp.l, vertical = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
        Lucide("pencil", p.muted, 16.dp); Spacer(Modifier.width(Sp.s))
        Text("Editing a message", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text("Cancel", color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(rs(40)).background(p.surface).border(1.dp, p.line, rs(40)).pressable { st.cancelEdit(); text = "" }.padding(horizontal = Sp.m, vertical = 7.dp))
      }
    }
    val tone = p.text
    val inputBg = p.surface
    val btnBg = if (p.dark) p.pop else p.recess
    var focused by remember { mutableStateOf(false) }
    val focusMgr = androidx.compose.ui.platform.LocalFocusManager.current
    val quickFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(st.quickSeq) { if (st.quickSeq > 0) { kotlinx.coroutines.delay(350); try { quickFocus.requestFocus() } catch (_: Exception) {} } }
    val expanded = focused || text.isNotEmpty()
    androidx.activity.compose.BackHandler(enabled = focused) { focusMgr.clearFocus() }
    // The box goes back to its small size when the keyboard closes.
    val imeBottom = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current)
    var imeSeen by remember { mutableStateOf(false) }
    LaunchedEffect(imeBottom > 0) { if (imeBottom > 0) imeSeen = true else if (imeSeen) { imeSeen = false; focusMgr.clearFocus() } }
    val startPad by androidx.compose.animation.core.animateDpAsState(if (expanded) 0.dp else 52.dp, spring(1f, 420f), label = "sp")
    val endPad by androidx.compose.animation.core.animateDpAsState(if (expanded) 0.dp else 104.dp, spring(1f, 420f), label = "ep")
    val rowGap by androidx.compose.animation.core.animateDpAsState(if (expanded) 60.dp else 0.dp, spring(1f, 420f), label = "rg")
    val topPad by androidx.compose.animation.core.animateDpAsState(if (expanded && text.isNotEmpty()) 22.dp else 12.dp, spring(1f, 420f), label = "tp")
    var fieldLines by remember { mutableIntStateOf(1) }
    var menu by remember { mutableStateOf(false) }
    // More room under the box when the keyboard is closed, scaled to the screen height so it looks the same on every phone.
    val sh = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    val bottomGap by androidx.compose.animation.core.animateDpAsState(if (imeBottom > 0) Sp.m else (sh * 0.024f).dp.coerceIn(18.dp, 34.dp), spring(1f, 420f), label = "bg")
    Box(Modifier.fillMaxWidth().padding(start = Sp.l, end = Sp.l, top = Sp.m, bottom = bottomGap).then(if (p.dark) Modifier else Modifier.shadow(8.dp, androidx.compose.foundation.shape.RoundedCornerShape(30.dp), ambientColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.12f), spotColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.12f))).clip(androidx.compose.foundation.shape.RoundedCornerShape(30.dp)).background(inputBg).border(1.dp, p.line, androidx.compose.foundation.shape.RoundedCornerShape(30.dp)).animateContentSize(spring(0.85f, 400f), alignment = Alignment.BottomCenter)) {
      Column(Modifier.fillMaxWidth().animateContentSize(spring(1f, 420f))) {
        if (st.pending.isNotEmpty() || st.slashes.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = Sp.m, end = Sp.m, top = Sp.m), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          st.slashes.toList().forEach { s -> Row(Modifier.clip(rs(40)).background(p.accent).pressable { st.slashes.remove(s) }.padding(start = Sp.m, end = Sp.s, top = Sp.s, bottom = Sp.s), verticalAlignment = Alignment.CenterVertically) { Text("/" + s.id, color = p.onAccent, fontSize = 13.sp, maxLines = 1); Spacer(Modifier.width(Sp.xs)); Lucide("x", p.onAccent, 14.dp) } }
          st.pending.toList().forEach { f ->
            val bmp = remember(f) { f.dataUrl?.let { u -> try { val by = android.util.Base64.decode(u.substringAfter(","), android.util.Base64.DEFAULT); android.graphics.BitmapFactory.decodeByteArray(by, 0, by.size)?.asImageBitmap() } catch (e: Exception) { null } } }
            if (bmp != null) Box(Modifier.size(76.dp).clip(rs(16))) {
              Image(bmp, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
              Box(Modifier.align(Alignment.TopEnd).padding(Sp.xs).size(24.dp).clip(rs(24)).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f)).pressable { st.pending.remove(f) }, contentAlignment = Alignment.Center) { Lucide("x", androidx.compose.ui.graphics.Color.White, 14.dp) }
            } else Row(Modifier.clip(rs(40)).background(p.surface).border(1.dp, p.line, rs(40)).pressable { st.pending.remove(f) }.padding(start = Sp.m, end = Sp.s, top = Sp.s, bottom = Sp.s), verticalAlignment = Alignment.CenterVertically) { Text(f.name.take(22), color = p.text, fontSize = 13.sp, maxLines = 1); Spacer(Modifier.width(Sp.xs)); Lucide("x", p.muted, 14.dp) }
          }
        }
        if (text.isEmpty() && c.msgs.isEmpty() && st.pending.isEmpty()) {
          val sugg = listOf("Write something for me", "Fix a bug in my code", "Plan out a project", "Explain something simply")
          androidx.compose.foundation.lazy.LazyRow(Modifier.fillMaxWidth().padding(bottom = Sp.s), horizontalArrangement = Arrangement.spacedBy(Sp.s), contentPadding = PaddingValues(horizontal = startPad.coerceAtLeast(0.dp))) {
            items(sugg) { s -> Text(s, color = p.text, fontSize = 14.sp, modifier = Modifier.clip(rs(40)).background(p.card).border(1.dp, p.line, rs(40)).pressable { text = s; quickFocus.requestFocus() }.padding(horizontal = Sp.m, vertical = Sp.s)) }
          }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = startPad.coerceAtLeast(0.dp), end = endPad.coerceAtLeast(0.dp), top = topPad.coerceAtLeast(0.dp), bottom = 12.dp)
          .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
          .drawWithContent { drawContent(); if (fieldLines > 6) drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to androidx.compose.ui.graphics.Color.Transparent, 1f to androidx.compose.ui.graphics.Color.Black, startY = 0f, endY = 28.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width, 28.dp.toPx()), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn) }, contentAlignment = if (expanded) Alignment.TopStart else Alignment.CenterStart) {
          if (text.isEmpty()) androidx.compose.foundation.text.BasicText(if (st.quota != null) "Usage limit reached" else if (st.codeChats[c.id] == true) "Type a task, or / for commands" else "Message", Modifier.padding(horizontal = Sp.m), style = TextStyle(color = p.muted, fontSize = 16.sp, lineHeight = 24.sp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
          BasicTextField(text, { text = it }, Modifier.fillMaxWidth().padding(horizontal = Sp.m, vertical = 2.dp).focusRequester(quickFocus).onFocusChanged { focused = it.isFocused }.onPreviewKeyEvent { e -> if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == androidx.compose.ui.input.key.Key.Enter && (e.isCtrlPressed || e.isMetaPressed) && text.isNotBlank()) { st.send(text); text = ""; focusMgr.clearFocus(); true } else false }, textStyle = TextStyle(color = p.text, fontSize = 16.sp, lineHeight = 24.sp), cursorBrush = SolidColor(p.accent), maxLines = 6, visualTransformation = CmdHi.transform(Tone.sky), onTextLayout = { fieldLines = it.lineCount },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences))
        }
        Spacer(Modifier.height(rowGap.coerceAtLeast(0.dp)))
      }
      Row(Modifier.align(Alignment.BottomStart).padding(Sp.s), verticalAlignment = Alignment.CenterVertically) {
        Box {
          val plusA = remember { androidx.compose.animation.core.Animatable(0f) }
          LaunchedEffect(menu) { plusA.animateTo(if (menu) 1f else 0f, if (menu) spring(0.72f, 380f) else tween(200, easing = NxEase)) }
          Box(Modifier.size(44.dp).clip(rs(40)).background(btnBg).pressable { menu = !menu }, contentAlignment = Alignment.Center) { Lucide("plus", p.text, 22.dp, Modifier.graphicsLayer { rotationZ = 45f * plusA.value }) }
          if (menu || plusA.value > 0.01f) {
            val px = with(androidx.compose.ui.platform.LocalDensity.current) { 52.dp.roundToPx() }
            androidx.compose.ui.window.Popup(alignment = Alignment.BottomStart, offset = androidx.compose.ui.unit.IntOffset(0, -px), onDismissRequest = { menu = false }, properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
              val rows = listOf(Triple("phone", "Voice call") { if (st.limited()) { st.quotaHidden = false; st.notice = "Usage limit reached. Voice is paused until it resets." } else st.callOn = true }, Triple("eye", "Live Camera") { if (st.limited()) { st.quotaHidden = false; st.notice = "Usage limit reached. Camera is paused until it resets." } else st.cameraOn = true }, Triple("image", "Add image") { pickImg.launch("image/*") }, Triple("paperclip", "Add file") { pick.launch("*/*") }, Triple("terminal", if (st.codeChats[c.id] == true) "Turn off Nexa Code" else "Nexa Code") { st.toggleCode() }, Triple("layers", "Choose model") { picker = true })
              Column(Modifier.width(232.dp).graphicsLayer { val v = plusA.value; scaleX = 0.4f + 0.6f * v; scaleY = 0.4f + 0.6f * v; alpha = (v * 2.5f).coerceIn(0f, 1f); transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 1f) }
                .shadow(18.dp, rs(28)).clip(rs(28)).background(btnBg).padding(Sp.s), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                rows.forEachIndexed { i, (ic, label, go) ->
                  Row(Modifier.fillMaxWidth().graphicsLayer { val v = ((plusA.value - i * 0.1f) / 0.55f).coerceIn(0f, 1f); alpha = v; translationY = (1f - v) * 14.dp.toPx() }.clip(rsIn(28, 8)).pressable { menu = false; go() }.padding(horizontal = Sp.m, vertical = Sp.m), verticalAlignment = Alignment.CenterVertically) {
                    Lucide(ic, p.text, 20.dp); Spacer(Modifier.width(Sp.m)); Text(label, color = p.text, style = Type.body)
                  }
                }
              }
            }
          }
        }
        AnimatedVisibility(expanded, enter = fadeIn(tween(220)) + expandHorizontally(spring(0.85f, 420f)), exit = fadeOut(tween(120)) + shrinkHorizontally(tween(200))) {
          Box {
            Row(Modifier.padding(start = Sp.s).height(44.dp).clip(rs(40)).background(btnBg).pressable { effMenu = true }.padding(horizontal = Sp.l), verticalAlignment = Alignment.CenterVertically) {
              Text(st.model.substringAfterLast('/').take(16).ifBlank { "auto" }.replaceFirstChar { it.uppercase() }, color = p.text, fontSize = 14.sp, maxLines = 1)
              if (!st.model.substringAfterLast('/').ifBlank { "auto" }.equals(st.effort, true)) Text("  " + st.effort.replaceFirstChar { it.uppercase() }, color = p.muted, fontSize = 14.sp, maxLines = 1)
            }
            AppMenu(effMenu, { effMenu = false }, shape = rs(20), containerColor = p.card) {
              listOf("auto", "low", "medium", "high").forEach { e -> AppMenuItem({ Text(e.replaceFirstChar { it.uppercase() }, color = if (st.effort == e) p.accent else p.text) }, { st.pickEffort(e); effMenu = false }) }
              AppMenuItem({ Text("Choose model", color = p.text) }, { effMenu = false; picker = true })
            }
          }
        }
      }
      Row(Modifier.align(Alignment.BottomEnd).padding(Sp.s), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(rs(40)).background(btnBg).pressable {
          if (ctxM.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) startMic() else micPerm.launch(android.Manifest.permission.RECORD_AUDIO)
        }, contentAlignment = Alignment.Center) { Lucide("mic", p.text, 22.dp) }
        Spacer(Modifier.width(Sp.s))
        val typed = text.isNotBlank() || st.pending.isNotEmpty()
        val ready = (st.busyHere || typed) && st.quota == null
        val stopMode = st.busyHere && !typed
        Box(Modifier.size(44.dp).clip(rs(48)).background(if (ready) p.accent else btnBg).pressable {
          if (stopMode) st.stop() else if (st.busy && !st.busyHere) st.notice = "Nexa is still working in another chat" else if (typed) { Haptic.medium(); st.send(text); text = ""; focusMgr.clearFocus() }
        }, contentAlignment = Alignment.Center) {
          AnimatedContent(stopMode, transitionSpec = { (fadeIn(tween(240, easing = NxEase)) + androidx.compose.animation.scaleIn(tween(300, easing = NxEase), initialScale = 0.4f)) togetherWith (fadeOut(tween(110)) + androidx.compose.animation.scaleOut(tween(160), targetScale = 0.4f)) }, label = "sendicon") { b ->
            if (b) Box(Modifier.size(14.dp).clip(rs(3)).background(p.onAccent)) else Lucide("arrow-up", if (ready) p.onAccent else p.muted, 22.dp)
          }
        }
      }
    }
  }
  }
}

/** A file the person sent, shown as a small square under their message. Tap to look at it; the viewer has download, share and copy. */
@Composable
fun AttachmentCard(name: String, text: String) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val open = LocalOpenDoc.current
  val ext = name.substringAfterLast('.', "").lowercase()
  Column(Modifier.size(104.dp).clip(rs(28)).background(p.surface).pressable {
    val saved = Regex("Saved in the workspace as (uploads/[^\n]+?)\\.\\n").find(text)?.groupValues?.get(1)
    val f = saved?.let { Work.resolve(it) }
    if (f != null && f.exists()) open(Docs.fromFile(ctx, f)) else open(Doc(name, if (ext in setOf("md", "markdown")) "markdown" else if (ext in setOf("html", "htm")) "html" else "text", text, null, ext = ext))
  }.padding(Sp.m), verticalArrangement = Arrangement.SpaceBetween) {
    Lucide(fileIcon(name), p.text, 26.dp)
    Column {
      Text(name, color = p.text, fontSize = 13.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, lineHeight = 17.sp)
      Text(ext.uppercase().ifEmpty { "FILE" }, color = p.muted, fontSize = 11.sp)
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
    val attRe = remember { Regex("(?s)\n*File: ([^\n]+)\n```\n(.*?)\n```") }
    val atts = remember(m.text) { attRe.findAll(m.text).map { it.groupValues[1] to it.groupValues[2] }.toList() }
    val body = remember(m.text) { m.text.replace(imgRe, "").replace(attRe, "").trim() }
    val ctxI = androidx.compose.ui.platform.LocalContext.current
    val openI = LocalOpenDoc.current
    val long = body.length > 400 || body.count { it == '\n' } > 7
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
      if (imgs.isNotEmpty()) Row(Modifier.padding(bottom = Sp.xs), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        imgs.forEach { n ->
          val f = remember(n) { java.io.File(ctxI.filesDir, "chatimg/$n") }
          val bm = remember(n) { try { android.graphics.BitmapFactory.decodeFile(f.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap() } catch (e: Exception) { null } }
          if (bm != null) Image(bm, null, Modifier.size(120.dp).clip(rs(18)).pressable { openI(Docs.fromFile(ctxI, f)) }, contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        }
      }
      if (atts.isNotEmpty()) Row(Modifier.padding(bottom = Sp.xs).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        atts.forEach { (n, t) -> AttachmentCard(n, t) }
      }
      var umenu by remember { mutableStateOf(false) }
      if (body.isNotEmpty()) Box { Column(Modifier.widthIn(max = 320.dp).clip(shape).background(p.card).border(1.dp, p.line, shape).animateContentSize(tween(280, easing = NxEase)).pressableLong({ umenu = true }) { }.padding(horizontal = Sp.l, vertical = Sp.m)) {
        Text(remember(body) { CmdHi.annotate(body, Tone.sky) }, color = p.text, fontSize = 16.sp, lineHeight = 24.sp, maxLines = if (exp || !long) Int.MAX_VALUE else 8, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        if (long) Text(if (exp) "Show less" else "Show more", color = p.muted, fontSize = 14.sp, modifier = Modifier.pressable { exp = !exp }.padding(top = Sp.s))
      }
        AppMenu(umenu, { umenu = false }, shape = rs(18), containerColor = p.recess) {
          MenuRow("pencil", "Edit", false) { umenu = false; Holder.s?.editFrom(m, body) }
          MenuRow("refresh-cw", "Resend", false) { umenu = false; Holder.s?.let { if (!it.busy) it.resend(m, body) } }
          MenuRow("copy", "Copy", false) { umenu = false; clip.setText(androidx.compose.ui.text.AnnotatedString(body)) }
          MenuRow("share", "Share", false) { umenu = false; Downloads.shareText(ctxI, "Nexa message", body) }
          MenuRow("trash", "Delete", true) { umenu = false; Holder.s?.deleteMsg(m) }
        }
      }
    }
    return
  }
  if (m.text.isEmpty() && m.trace.isEmpty() && live) { Row(verticalAlignment = Alignment.CenterVertically) { Logo(28.dp, roam = true); Spacer(Modifier.width(Sp.s)); Text(rememberVerb(Holder.s?.activity), color = p.muted, fontSize = 14.sp) }; LiveWriteCard(Holder.s?.curRun); return }
  Column {
    m.trace.filter { it.kind == "toggle" }.forEach { s -> ToggleStepRow(s) }
    if (m.trace.any { it.kind != "links" && it.kind != "toggle" }) TraceBlock(m.trace, live, m.ms)
    if (live) LiveWriteCard(Holder.s?.curRun)
    val fileRe = remember { Regex("\\[\\[file:(.+?)]]") }
    val parts = remember(m.text) { m.text.split(fileRe).map { it.trim() } }
    val files = remember(m.text) { fileRe.findAll(m.text).map { it.groupValues[1] }.distinct().toList() }
    Box(Modifier.fadeInLtr("md", enabled = live)) { MdText(parts.filter { it.isNotEmpty() }.joinToString("\n\n")) }
    files.forEach { FileCard(it) }
    if (!live) RelatedLinks(m.trace)
    if (!live) Row(Modifier.padding(top = 2.dp)) {
      val ctxA = androidx.compose.ui.platform.LocalContext.current
      val plain = m.text.replace(fileRe, "").trim()
      Box(Modifier.size(40.dp).clip(rs(40)).pressable { clip.setText(androidx.compose.ui.text.AnnotatedString(plain)) }, contentAlignment = Alignment.Center) { Lucide("copy", p.muted, 19.dp) }
      val speakKey = remember(m.at) { "m" + m.at }
      val isPlaying = Speaker.nowPlaying == speakKey
      Box(Modifier.size(40.dp).clip(rs(40)).pressable { if (isPlaying) Speaker.stop() else Speaker.say(ctxA, plain, speakKey) }, contentAlignment = Alignment.Center) { Lucide(if (isPlaying) "square" else "play", if (isPlaying) p.text else p.muted, 19.dp) }
      Box(Modifier.size(40.dp).clip(rs(40)).pressable { Downloads.shareText(ctxA, "Nexa reply", plain) }, contentAlignment = Alignment.Center) { Lucide("share", p.muted, 19.dp) }
      var rated by remember(m.at) { mutableStateOf(0) } // 0 none, 1 up, -1 down
      fun mailFeedback(good: Boolean) {
        try {
          ctxA.startActivity(android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:63gamerxd@gmail.com"))
            .putExtra(android.content.Intent.EXTRA_SUBJECT, "Nexa feedback: " + (if (good) "thumbs up" else "thumbs down"))
            .putExtra(android.content.Intent.EXTRA_TEXT, (if (good) "What I liked about this reply:\n\n" else "What was wrong with this reply:\n\n") + "\n\n---- Reply ----\n" + plain.take(3000)))
          rated = if (good) 1 else -1
        } catch (e: Exception) { Holder.s?.notice = "No email app found. Write to 63gamerxd@gmail.com" }
      }
      Box(Modifier.size(40.dp).clip(rs(40)).pressable { mailFeedback(true) }, contentAlignment = Alignment.Center) { Lucide("thumbs-up", if (rated == 1) p.accent else p.muted, 19.dp) }
      Box(Modifier.size(40.dp).clip(rs(40)).pressable { mailFeedback(false) }, contentAlignment = Alignment.Center) { Lucide("thumbs-down", if (rated == -1) p.accent else p.muted, 19.dp) }
      Box(Modifier.size(40.dp).clip(rs(40)).pressable { try { ctxA.startActivity(android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:63gamerxd@gmail.com")).putExtra(android.content.Intent.EXTRA_SUBJECT, "Nexa report: harmful or inappropriate reply").putExtra(android.content.Intent.EXTRA_TEXT, "Why I am reporting this reply:\n\n\n---- Reply ----\n" + plain.take(3000))) } catch (e: Exception) { Holder.s?.notice = "No email app found. Write to 63gamerxd@gmail.com" } }, contentAlignment = Alignment.Center) { Lucide("flag", p.muted, 19.dp) }
      Box(Modifier.size(40.dp).clip(rs(40)).pressable { Holder.s?.deleteMsg(m) }, contentAlignment = Alignment.Center) { Lucide("trash", p.muted, 19.dp) }
      if (canRetry) Box(Modifier.size(40.dp).clip(rs(40)).pressable(onRetry), contentAlignment = Alignment.Center) { Lucide("refresh-cw", p.muted, 19.dp) }
    }
  }
}

@Composable
fun SettingsScreen(st: AppState, initialTab: Int, openLog: () -> Unit, openKeys: () -> Unit, openDash: () -> Unit, openWin: (Int) -> Unit, back: () -> Unit) {
  val p = LocalPal.current
  var ps by remember { mutableStateOf(st.store.providers) }
  var name by remember { mutableStateOf(st.store.name) }
  var doc by remember { mutableStateOf<String?>(null) }
  var tab by remember { mutableStateOf(if (initialTab == 0) -1 else initialTab) }
  var screenDlg by remember { mutableStateOf(false) }
  val ctxScr = androidx.compose.ui.platform.LocalContext.current
  if (screenDlg) {
    val on = ScreenService.inst != null
    AppDialog({ screenDlg = false },
      confirmButton = { AppTextButton({ screenDlg = false; try { ctxScr.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { } }) { Text(if (on) "Open settings to turn off" else "I understand, open settings", color = LocalPal.current.text) } },
      dismissButton = { AppTextButton({ screenDlg = false }) { Text("Cancel", color = LocalPal.current.muted) } },
      title = { Text("Screen control") },
      text = { Text((if (on) "It is on now.\n\n" else "It is off now.\n\n") +
        "What it does: when you ask in a chat and allow it, Nexa can open apps, read the text on the screen, tap, type and scroll, like a person using the phone.\n\n" +
        "What it reads: the text on the screen of the app it is working in, only during a task you allowed. That text is sent to your AI provider so Nexa can decide the next step. Password fields are never read or typed into.\n\n" +
        "What it never does: use banking, payment, wallet, password or system settings apps, or press Nexa's own buttons. It asks again before sending, paying, posting or deleting. Press Stop in the chat to end a task.\n\n" +
        "It works only while the phone is on and unlocked. To turn it on, find Nexa screen control in Android's accessibility settings and switch it on. Switch it off there at any time.\n\nIf Android says \"Restricted setting\": open Android Settings, Apps, Nexa, tap the three dots at the top right, choose Allow restricted settings, then turn the service on. Android does this for every app installed outside Google Play.", color = LocalPal.current.muted, style = Type.body) })
  }
  fun save() { st.store.providers = ps; if (name != st.store.name) st.saveName(name) { why -> if (why != null) st.notice = why } }
  val pageTitle = mapOf(0 to "Appearance", 1 to "Models", 2 to "Memory", 3 to "Profile", 4 to "Usage", 5 to "Nexa", 6 to "Extensions", 7 to "Notifications", 8 to "Legal and policies", 9 to "Privacy and choices", 10 to "Self-check")
  androidx.activity.compose.BackHandler(enabled = tab != -1) { save(); tab = -1 }
  Column(Modifier.fillMaxSize().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 760.dp).fillMaxWidth().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Sp.l, vertical = Sp.s)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (tab != -1) { RoundBtn("arrow-left") { save(); tab = -1 }; Spacer(Modifier.width(Sp.m)) }
      Text(if (tab == -1) "Settings" else pageTitle[tab] ?: "Settings", color = p.text, style = Type.display.copy(fontSize = 26.sp, lineHeight = 32.sp), maxLines = 1, softWrap = false, modifier = Modifier.weight(1f).padding(start = if (tab == -1) 4.dp else 0.dp).basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1000))
      if (tab == -1) { RoundBtn("info") { save(); tab = 8 }; Spacer(Modifier.width(Sp.s)) }
      RoundBtn("x") { save(); back() }
    }
    Spacer(Modifier.height(Sp.l))
    AnimatedContent(tab, transitionSpec = { val dir = if (targetState > initialState) 1 else -1; (fadeIn(tween(300, easing = NxEase)) + androidx.compose.animation.slideInHorizontally(tween(340, easing = NxEase)) { dir * 70 }) togetherWith (fadeOut(tween(120))) }, label = "tabs") { page -> Column(Modifier.fillMaxWidth().padding(bottom = Sp.s), verticalArrangement = Arrangement.spacedBy(0.dp)) { when (page) {
      -1 -> {
        var sq by remember { mutableStateOf("") }
        val index = remember { listOf(
          Triple("Appearance", "Theme, text, haptics, full screen", 0), Triple("Theme", "Appearance: light, dark, system", 0), Triple("Text size", "Appearance", 0), Triple("Haptics", "Appearance: vibration", 0), Triple("Full screen", "Appearance", 0),
          Triple("Models", "Model, FreeLLMAPI, keys", 1), Triple("Provider keys", "Models: API keys", 1), Triple("Model choice", "Models", 1), Triple("Effort", "Models: thinking level", 1),
          Triple("Memory", "What Nexa keeps", 2), Triple("Import memory", "Memory: paste or file", 2), Triple("About you", "Memory", 2), Triple("Related links", "Memory: behaviour", 2), Triple("Notes", "Memory", 2),
          Triple("Profile", "Name, language, your data", 3), Triple("Name", "Profile", 3), Triple("Delete all data", "Profile: wipe everything", 3), Triple("Export data", "Profile", 3),
          Triple("Usage", "Messages and limits", 4), Triple("Limits", "Usage", 4),
          Triple("Nexa", "Behaviour, where code runs", 5), Triple("Where code runs", "Nexa", 5), Triple("Plan mode", "Nexa: plan before acting", 5), Triple("Persona", "Nexa: tone and style", 5), Triple("Voice", "Nexa", 5),
          Triple("Extensions", "Discover, skills, plugins, GitHub", 6), Triple("Skills", "Extensions", 6), Triple("Plugins", "Extensions", 6), Triple("Connectors", "Extensions: MCP", 6), Triple("Discover", "Extensions", 6), Triple("GitHub", "Extensions: token", 6),
          Triple("Notifications", "When Nexa should tell you", 7),
          Triple("Legal and policies", "Terms, privacy, usage", 8), Triple("Privacy Policy", "Legal", 8), Triple("Terms of Use", "Legal", 8), Triple("Credits and licences", "Legal", 8),
          Triple("Privacy and choices", "What Nexa is allowed to do", 9), Triple("Use the web", "Privacy and choices", 9), Triple("Run commands", "Privacy and choices", 9), Triple("Publish to GitHub", "Privacy and choices", 9),
          Triple("Self-check", "Test engine, keys, files, internet", 10)
        ) }
        SearchBox("Search settings", sq) { sq = it }
        Spacer(Modifier.height(Sp.m))
        val hits = if (sq.isBlank()) emptyList() else index.filter { it.first.contains(sq, true) || it.second.contains(sq, true) }
        if (sq.isNotBlank()) {
          if (hits.isEmpty()) Text("Nothing matches.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(Sp.s))
          else GroupCard { hits.take(12).forEach { h -> ActionRow("search", h.first, h.second) { save(); tab = h.third; sq = "" } } }
        } else {
        GroupCard {
          ActionRow("palette", "Appearance", "Theme, text, haptics and full screen") { tab = 0 }
          ActionRow("cpu", "Models", "Model, FreeLLMAPI and keys") { tab = 1 }
          ActionRow("folder", "Memory", "What Nexa keeps about you") { tab = 2 }
          ActionRow("user", "Profile", "Name, language and your data") { tab = 3 }
          ActionRow("activity", "Usage", "Messages and limits") { tab = 4 }
        }
        Spacer(Modifier.height(Sp.l))
        GroupCard {
          ActionRow("sparkles", "Nexa", "How Nexa behaves and where code runs") { tab = 5 }
          ActionRow("puzzle", "Extensions", "Discover, skills, plugins, GitHub") { tab = 6 }
          ActionRow("bell", "Notifications", "When Nexa should tell you") { tab = 7 }
        }
        Spacer(Modifier.height(Sp.l))
        GroupCard {
          ActionRow("shield", "Privacy and choices", "What Nexa is allowed to do") { tab = 9 }
          ActionRow("info", "Legal and policies", "Terms, privacy, usage, copyright") { tab = 8 }
          ActionRow("activity", "Self-check", "Test the engine, keys, files and internet on this phone") { tab = 10 }
        }
        }
      }
      8 -> {
        GroupCard {
          ActionRow("shield", "Privacy Policy") { doc = "Privacy Policy" }
          ActionRow("file-text", "Terms of Use") { doc = "Terms of Use" }
          ActionRow("file-text", "How features work", "What each feature sends and its limits") { doc = "How features work" }
          ActionRow("file-text", "Consumer Terms") { doc = "Consumer Terms" }
          ActionRow("shield", "Usage Policy") { doc = "Usage Policy" }
          ActionRow("shield", "Responsible Disclosure Policy") { doc = "Responsible Disclosure Policy" }
          ActionRow("file-text", "Copyright and Takedown") { doc = "Copyright and Takedown" }
          ActionRow("star", "Credits and licences") { doc = "Credits and licences" }
        }
        Text("Questions: 63gamerxd@gmail.com", color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(start = Sp.s, top = Sp.m))
      }
      10 -> {
        val lines = remember { androidx.compose.runtime.mutableStateListOf<String>() }
        var running by remember { mutableStateOf(false) }
        val sc = rememberCoroutineScope()
        Text("Runs real tests on this phone and says what works and what does not.", color = p.muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(bottom = Sp.m))
        Pill(if (running) "Running" else "Run self-check") { if (!running) { running = true; lines.clear(); sc.launch { try { SelfCheck.run(st) { l -> lines.add(l) } } finally { running = false } } } }
        Spacer(Modifier.height(Sp.l))
        if (lines.isNotEmpty()) GroupCard { lines.forEach { l -> Text(l, color = if (l.startsWith("FAIL")) DangerRed else p.text, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(horizontal = Sp.m, vertical = Sp.s)) } }
      }
      9 -> {
        SectionTitle("Allow Nexa to", first = true)
        GroupCard {
          ChoiceRow(st, "web", true, "globe", "Use the web", "Search and read web pages for you.")
          ChoiceRow(st, "shell", true, "terminal", "Run commands and scripts", "Only inside Nexa's own workspace. It still asks before risky steps.")
          ChoiceRow(st, "publish", true, "github", "Publish to GitHub", "Create repositories and pages. It always asks you first.")
          ChoiceRow(st, "links", true, "shield", "Check links for safety", "Look links up before Nexa opens them.")
        }
        SectionTitle("Your data")
        GroupCard {
          SwitchRow(st.relatedOn, "globe", "Related links", "Your question is sent to DuckDuckGo to find pages.") { st.pickRelated(it) }
          SwitchRow(st.memOn, "folder", "Memory", "Nexa keeps specifications and preferences you tell it.") { st.pickMemOn(it) }
        }
        Text("Turning something off takes effect on the next message. Nothing is sent to the developer.", color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(start = Sp.s, top = Sp.m))
      }
      0 -> {
        SectionTitle("Appearance", first = true)
        SegRow { listOf("System" to 0, "Light" to 1, "Dark" to 2).forEachIndexed { i, (l, m) -> Seg(l, st.themeMode == m, first = i == 0) { st.pickMode(m) } } }
        StateNote(when (st.themeMode) { 1 -> "Always light, day or night."; 2 -> "Always dark, easy on the eyes at night."; else -> "Follows your phone: light by day, dark by night if your phone does." })
        if (false) Row(Modifier.fillMaxWidth().padding(horizontal = Sp.xs), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("System" to 0, "Light" to 1, "Dark" to 2).forEach { (l, m) -> Chip(l, st.themeMode == m, Modifier.weight(1f)) { st.pickMode(m) } } }
        SectionTitle("Text")
        SegRow { listOf("Default" to "", "System" to "system", "Serif" to "serif").forEachIndexed { i, (l, v) -> Seg(l, st.fontPick == v, first = i == 0) { st.pickFont(v) } } }
        StateNote(when (st.fontPick) { "system" -> "Your phone's own font."; "serif" -> "A book-style font with small feet on the letters."; else -> "Plus Jakarta Sans, a free open-source font from the Jakarta Sans project." })
        SectionTitle("Feel")
        GroupCard {
          ChoiceRow(st, "haptics", true, "activity", "Haptic feedback", "A small vibration when you press things.")
          ChoiceRow(st, "immersive", false, "maximize", "Full screen", "Hide the status and navigation bars. Swipe from the edge to show them.")
        }
      }
      1 -> {
        Text("Model", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium); Spacer(Modifier.height(Sp.s))
        ModelPicker(st)
        Spacer(Modifier.height(Sp.l))
        Text("FreeLLMAPI", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Text("It runs inside this app and sets itself up. Only change the address or key if you know why.", color = p.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = Sp.xs, bottom = Sp.m))
        ps.firstOrNull()?.let { fl ->
          Field("Address", fl.base) { v -> ps = listOf(fl.copy(base = v)) }
          Field("API key", fl.key, secret = true) { v -> ps = listOf(fl.copy(key = v)) }
        }
        Text("Engine: ${Engine.message}", color = p.muted, fontSize = 13.sp)
        Spacer(Modifier.height(Sp.s))
        GroupCard {
          ActionRow("key-round", "Provider keys", "Add or remove keys for AI providers") { save(); openKeys() }
          ActionRow("gauge", "FreeLLMAPI dashboard") { save(); openDash() }
          ActionRow("terminal", "Engine log") { save(); openLog() }
        }
      }
      6 -> {
        SectionTitle("Extend Nexa", first = true)
        GroupCard {
          ActionRow("compass", "Discover", "Find connectors, skills and plugins") { openWin(5) }
          ActionRow("mic", "Use Nexa as your assistant", "Hold the home button to open Nexa over any app") { st.assistDialog = true }
          ActionRow("puzzle", "Skills & plugins", "Installed connectors, skills and plugins") { openWin(3) }
          ActionRow("phone", "Screen control", "Let Nexa operate apps when you ask. Off until you turn it on.") { screenDlg = true }
        }
        SectionTitle("Accounts and safety")
        GroupCard {
          if (st.ghToken.isBlank()) ActionRow("github", "GitHub", "Connect to publish sites and run heavy work") { st.ghDialog = true }
          else ActionRow("github", "GitHub", "Connected as " + st.ghUser) { st.ghDialog = true }
          ActionRow("shield", "Link safety", "Check links before Nexa opens them") { st.vtDialog = true }
        }
        ControlSection(st)
      }
      7 -> {
        SectionTitle("Notifications", first = true)
        val permNotif = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
        GroupCard {
          ActionRow("activity", "Tell me when work is done", "Sends a notification if Nexa finishes while the app is in the background.", trailing = {
            AppToggle(st.notifyOn, { v -> st.pickNotify(v); if (v && android.os.Build.VERSION.SDK_INT >= 33) permNotif.launch(android.Manifest.permission.POST_NOTIFICATIONS) })
          })
          ChoiceRow(st, "chime", true, "volume-2", "Play a sound when Nexa finishes", "A short soft chime when a reply is done. It follows your phone's volume and silent mode.")
          ChoiceRow(st, "notifyAsk", true, "bell", "Tell me when Nexa needs my answer", "Sends a notification when Nexa asks you a question while the app is in the background.")
        }
      }
      2 -> MemoryTab(st)
      3 -> {
        Field("Your name", name) { name = it.filter { c -> c.isLetter() || c == ' ' }.take(40) }
        Text("Nexa uses your name in greetings and replies.", color = p.muted, fontSize = 13.sp)
        Spacer(Modifier.height(Sp.l))
        LanguagePicker(st)
        if (st.ghToken.isNotBlank()) {
          Spacer(Modifier.height(Sp.l))
          Text("GitHub", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
          Text("Connected as ${st.ghUser}. Nexa can read your repositories and run code on GitHub.", color = p.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = Sp.xs, bottom = Sp.xs))
          AppTextButton({ st.ghSignOut() }, contentPadding = PaddingValues(0.dp)) { Text("Disconnect GitHub", color = p.text) }
        }
        Spacer(Modifier.height(Sp.l))
        YourData(st)
        Spacer(Modifier.height(Sp.xl))
        GroupCard { ActionRow("info", "Legal and policies", "Terms, privacy, usage, copyright") { tab = 8 } }
        AppTextButton({ st.confirm("Delete all data?", "This removes every chat, key and setting on this phone.", "Delete") { st.wipe() } }, contentPadding = PaddingValues(0.dp)) { Text("Delete all data", color = p.err) }
      }
      5 -> BehaviorTab(st)
      else -> UsageTab(st)
    } } }
    Spacer(Modifier.height(Sp.l))
  }
  doc?.let { DocDialog(it, when (it) { "Privacy Policy" -> PRIVACY; "How features work" -> FEATURES; "Consumer Terms" -> CONSUMER; "Credits and licences" -> CREDITS; "Acceptable Use", "Usage Policy" -> AUP; "Responsible Disclosure Policy" -> RDP; "Copyright and Takedown" -> COPYRIGHT; else -> TERMS }) { doc = null } }
}

@Composable
fun Field(label: String, value: String, secret: Boolean = false, onChange: (String) -> Unit) {
  val p = LocalPal.current
  val fm = androidx.compose.ui.platform.LocalFocusManager.current
  val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
  var has by remember { mutableStateOf(false) }
  val imeB = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current)
  var imeSeen by remember { mutableStateOf(false) }
  // Back closes the keyboard and leaves the field, so focus can never trap the person (some Android 8 phones re-open it).
  androidx.activity.compose.BackHandler(enabled = has) { kb?.hide(); fm.clearFocus() }
  LaunchedEffect(imeB > 0, has) { if (imeB > 0) imeSeen = true else if (imeSeen) { imeSeen = false; if (has) fm.clearFocus() } }
  AppTextField(value, onChange, Modifier.fillMaxWidth().padding(bottom = Sp.m).onFocusChanged { has = it.isFocused }, label = label, singleLine = true, secret = secret,
    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done), keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { kb?.hide(); fm.clearFocus() }))
}

@Composable
fun PulseLogo(size: androidx.compose.ui.unit.Dp) {
  val a by rememberInfiniteTransition(label = "t").animateFloat(0.35f, 1f, infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "a")
  Logo(size, Modifier.graphicsLayer { alpha = 0.55f + 0.45f * a }, roam = true)
}

/** One installed skill or agent: name, short description, on or off, remove. `from` says where it came from. */
@Composable
fun SkillCard(st: AppState, s: Skill, from: String, i: Int = 0) {
  val p = LocalPal.current
  val shape = rs(16)
  val isAgent = s.kind == "agent"
  Column(Modifier.fillMaxWidth().padding(bottom = Sp.m).enter(Mx.stagger(i), dyDp = 8f).clip(shape).background(p.surface).padding(Sp.m)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconTile(if (isAgent) "cpu" else "sparkles", 40.dp); Spacer(Modifier.width(Sp.m))
      Column(Modifier.weight(1f)) {
        Text(s.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text(from, color = p.muted, style = Type.caption, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        if (s.desc.isNotEmpty()) Text(s.desc, color = p.muted, fontSize = 13.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
      }
      AppToggle(s.on, { st.toggleSkill(s) })
    }
    if (!Coding.isBuiltIn(s.id)) AppTextButton({ st.confirm("Remove ${s.name}?", "This ${if (isAgent) "agent" else "skill"} will be deleted from Nexa.", "Remove") { st.removeSkill(s) } }, contentPadding = PaddingValues(0.dp)) { Text("Remove", color = p.err) }
  }
}

/** Installed skills in separate groups so they never mix: built in, downloaded one by one, and each plugin's own. */
@Composable
fun SkillGroups(st: AppState) {
  val p = LocalPal.current
  val skills = st.skills.filter { it.kind != "agent" }; val plugins = st.plugins.toList()
  val ofPlugin = { s: Skill -> plugins.firstOrNull { s.id in it.skills } }
  val builtIn = skills.filter { Coding.isBuiltIn(it.id) }
  val own = skills.filter { !Coding.isBuiltIn(it.id) && ofPlugin(it) == null }
  var first = true; var n = 0
  val title: @Composable (String) -> Unit = { t -> SectionTitle(t, first); first = false }
  if (own.isNotEmpty()) { title("Downloaded skills (${own.size})"); own.forEach { SkillCard(st, it, "Downloaded", n++) } }
  plugins.forEach { pl ->
    val l = skills.filter { it.id in pl.skills }
    if (l.isNotEmpty()) { title("From plugin: ${pl.name} (${l.size})"); l.forEach { SkillCard(st, it, "Plugin " + pl.name, n++) } }
  }
  if (builtIn.isNotEmpty()) { title("Built in (${builtIn.size})"); builtIn.forEach { SkillCard(st, it, "Built in", n++) } }
  if (own.isEmpty() && plugins.isEmpty()) Text("Nothing downloaded yet. Add skills from Discover or from a GitHub address below.", color = p.muted, style = Type.secondary, modifier = Modifier.padding(vertical = Sp.s))
}

/** Named agents: made here, or found in a plugin's agents/ folder (the Claude Code / Codex subagent format). Each has its own fixed task and can be run, alone or with others, through run_agents. */
@Composable
fun AgentGroups(st: AppState) {
  val p = LocalPal.current
  val agents = st.skills.filter { it.kind == "agent" }; val plugins = st.plugins.toList()
  val own = agents.filter { plugins.none { pl -> it.id in pl.skills } }
  var first = true; var n = 0
  val title: @Composable (String) -> Unit = { t -> SectionTitle(t, first); first = false }
  if (own.isNotEmpty()) { title("Your agents (${own.size})"); own.forEach { SkillCard(st, it, "Agent", n++) } }
  plugins.forEach { pl ->
    val l = agents.filter { it.id in pl.skills }
    if (l.isNotEmpty()) { title("From plugin: ${pl.name} (${l.size})"); l.forEach { SkillCard(st, it, "Agent · Plugin " + pl.name, n++) } }
  }
  if (agents.isEmpty()) Text("No agents yet. Give one a name and a task below, or install a plugin that has an agents folder.", color = p.muted, style = Type.secondary, modifier = Modifier.padding(vertical = Sp.s))
}

/** Everything added to Nexa in one list, in separate sections: connectors, skills, plugins. */
@Composable
fun AllExtensions(st: AppState) {
  val p = LocalPal.current
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Sp.l, vertical = Sp.s)) {
    SectionTitle("Connectors (${st.connectors.size})", true)
    if (st.connectors.isEmpty()) Text("No connectors yet.", color = p.muted, style = Type.secondary, modifier = Modifier.padding(bottom = Sp.s))
    st.connectors.toList().forEach { c ->
      Row(Modifier.fillMaxWidth().padding(bottom = Sp.m).clip(rs(16)).background(p.surface).padding(Sp.m), verticalAlignment = Alignment.CenterVertically) {
        BrandTile(c.name, c.domain, 40.dp); Spacer(Modifier.width(Sp.m))
        Column(Modifier.weight(1f)) {
          Text(c.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
          Text(if (c.tools.isNotEmpty()) c.tools.size.toString() + " tools" else "Not signed in", color = p.muted, style = Type.caption, maxLines = 1)
        }
      }
    }
    SkillGroups(st)
    AgentGroups(st)
    SectionTitle("Plugins (${st.plugins.size})")
    PluginsList(st)
    Spacer(Modifier.height(Sp.l))
  }
}

@Composable
fun SkillsScreen(st: AppState, back: () -> Unit, part: Int = 0) {
  val p = LocalPal.current
  var url by remember { mutableStateOf("") }
  var name by remember { mutableStateOf("") }
  var body by remember { mutableStateOf("") }
  var agentName by remember { mutableStateOf("") }
  var agentTask by remember { mutableStateOf("") }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Sp.l, vertical = Sp.s)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (!LocalInWindow.current) { AppIconButton(back) { Lucide("arrow-left", p.text, 24.dp) }
      Text("Skills", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium) }
    }
    if (part != 2) Text("Skills are instructions Nexa follows. They never run code.", color = p.muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = Sp.s))
    if (part != 2) SkillGroups(st)
    if (part != 1) { PluginsList(st); CliPlugins(st) }
    if (part != 2) {
    Spacer(Modifier.height(Sp.s))
    Text("Add from GitHub", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(Sp.m))
    Field("Repository address", url) { url = it }
    Pill("Add skills") { st.installSkills(url); url = "" }
    Spacer(Modifier.height(Sp.xl))
    Text("Write your own", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(Sp.m))
    Field("Name", name) { name = it }
    AppTextField(body, { body = it }, Modifier.fillMaxWidth().padding(bottom = Sp.m), label = "Instructions", minHeight = 120.dp)
    Pill("Save skill") { st.addSkill(name, body); name = ""; body = "" }
    Spacer(Modifier.height(Sp.xl))
    Text("Agents", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
    Text("A named helper with a fixed task. Ask Nexa to run one, or several together, and it dispatches them with run_agents.", color = p.muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = Sp.s))
    AgentGroups(st)
    Spacer(Modifier.height(Sp.s))
    Text("Create an agent", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(Sp.m))
    Field("Name it by what it does, e.g. Code reviewer", agentName) { agentName = it }
    AppTextField(agentTask, { agentTask = it }, Modifier.fillMaxWidth().padding(bottom = Sp.m), label = "Its task and instructions", minHeight = 120.dp)
    Pill("Add agent") { st.addAgent(agentName, agentTask); agentName = ""; agentTask = "" }
    }
    Spacer(Modifier.height(Sp.l))
  }
}

@Composable
fun LogScreen(back: () -> Unit) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = Sp.l, vertical = Sp.s)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (!LocalInWindow.current) { AppIconButton(back) { Lucide("arrow-left", p.text, 24.dp) }
      Text("Terminal", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)) } else Spacer(Modifier.weight(1f))
      AppTextButton({ Log.clear() }) { Text("Clear", color = p.text) }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = Sp.xs)) {
      Box(Modifier.size(10.dp).clip(rs(48)).background(when (Engine.state) { "ready" -> androidx.compose.ui.graphics.Color(0xFF2F9E6B); "error" -> p.err; else -> p.muted }))
      Spacer(Modifier.width(Sp.s))
      Text("FreeLLMAPI: ${Engine.message}", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
      if (Engine.state == "error") AppTextButton({ Engine.restartApp(ctx) }) { Text("Restart app", color = p.text) }
    }
    Text("Keys and sign-in tokens are never written here.", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = Sp.s))
    val shape = rs(14)
    Column(Modifier.weight(1f).fillMaxWidth().clip(shape).background(p.surface).border(1.dp, p.line, shape).verticalScroll(rememberScrollState(), reverseScrolling = true).padding(Sp.m)) {
      if (Log.lines.isEmpty()) Text("Nothing yet.", color = p.muted, fontSize = 13.sp)
      Log.lines.forEach { Text(it, color = p.text, fontSize = 12.sp, lineHeight = 18.sp, fontFamily = FontFamily.Monospace) }
    }
  }
}

@Composable
fun Chip(label: String, sel: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
  val p = LocalPal.current
  val spec = androidx.compose.animation.core.tween<androidx.compose.ui.graphics.Color>(260, easing = NxEase)
  val bg by androidx.compose.animation.animateColorAsState(if (sel) p.accent else p.surface, spec, label = "chipbg")
  val fg by androidx.compose.animation.animateColorAsState(if (sel) p.onAccent else p.text, spec, label = "chipfg")
  val bd by androidx.compose.animation.animateColorAsState(if (sel) p.accent else p.line, spec, label = "chipbd")
  Text(label, color = fg, fontSize = 14.sp, maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = modifier.heightIn(min = 40.dp).clip(rs(40)).background(bg)
    .pressable(onClick).padding(horizontal = Sp.l, vertical = Sp.s).basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1200))
}

@Composable
fun DrawerRow(icon: String, label: String, onClick: () -> Unit) {
  val p = LocalPal.current
  Row(Modifier.fillMaxWidth().clip(rs(12)).pressable(onClick).padding(Sp.m), verticalAlignment = Alignment.CenterVertically) {
    Lucide(icon, p.text, 20.dp); Spacer(Modifier.width(Sp.m)); Text(label, color = p.text, fontSize = 15.sp)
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
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = Sp.l, vertical = Sp.s)) {
    if (!LocalInWindow.current) Row(verticalAlignment = Alignment.CenterVertically) {
      AppIconButton(back) { Lucide("arrow-left", p.text) }
      Text("Provider keys", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
    }
    Text("Add keys from free AI providers. FreeLLMAPI on this phone uses them and picks the best one for each reply.", color = p.muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = Sp.s))
    if (loading) Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { PulseLogo(30.dp) }
    else if (err != null) Text(err!!, color = p.muted, fontSize = 14.sp)
    else {
      Field("Search providers", q) { q = it }
      LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
        if (keys.isNotEmpty() && q.isBlank()) {
          item { Text("Your keys", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
          items(keys, key = { "k" + it.id }) { k ->
            Row(Modifier.fillMaxWidth().surfaceLook(13).padding(start = Sp.m, top = Sp.xs, bottom = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
              Column(Modifier.weight(1f)) {
                Text(provs.firstOrNull { it.platform == k.platform }?.name ?: k.platform, color = p.text, fontSize = 15.sp, maxLines = 1)
                Text(k.masked.ifEmpty { "Key saved" }, color = p.muted, fontSize = 12.sp, maxLines = 1)
              }
              val st0 = k.status
              when {
                listOf("invalid", "error", "fail", "unauthor").any { st0.contains(it) } -> StatusPill("Invalid key", "err")
                listOf("rate", "limit", "cooldown", "quota").any { st0.contains(it) } -> StatusPill("Rate limited", "warn")
                listOf("valid", "healthy", "active", "ok").any { st0 == it || st0.contains(it) } -> StatusPill("Valid", "ok")
                !k.enabled -> StatusPill("Off", "warn")
              }
              AppIconButton({ st.confirm("Delete this key?", "Nexa will stop using this ${k.platform} key.", "Delete") {
                scope.launch { try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FlApi.deleteKey(st.store, k.id) }; refresh++ } catch (e: Exception) { st.notice = e.message ?: "Couldn't delete the key" } } } }) { Lucide("trash", p.muted, 18.dp) }
            }
          }
          item { Spacer(Modifier.height(Sp.xs)) }
        }
        item { Text("Add a key", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
        val freeLeft = provs.count { it.keyless && it.keyCount == 0 && it.kind == "chat" }
        if (freeLeft > 0 && q.isBlank()) item(key = "keyless") {
          Row(Modifier.fillMaxWidth().surfaceLook(13).padding(start = Sp.m, top = Sp.s, bottom = Sp.s, end = Sp.s), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("No key needed", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.text, fontSize = 15.sp); Text("$freeLeft providers work without a key.", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.muted, fontSize = 12.sp) }
            Text("Enable all", color = p.onAccent, fontSize = 14.sp, modifier = Modifier.clip(rs(40)).background(p.accent).pressable {
              scope.launch { val n = try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FlApi.enableKeyless(st.store) } } catch (e: Exception) { 0 }; refresh++; st.notice = if (n > 0) "$n providers turned on" else "Couldn't turn them on. Check your connection." }
            }.padding(horizontal = 16.dp, vertical = 8.dp))
          }
        }
        items(provs.filter { it.kind == "chat" && (q.isBlank() || it.name.contains(q, true)) }, key = { "p" + it.platform }) { pr ->
          Row(Modifier.fillMaxWidth().surfaceLook(13).padding(start = Sp.m, top = Sp.s, bottom = Sp.s, end = Sp.s), verticalAlignment = Alignment.CenterVertically) {
            Text(pr.name, color = p.text, fontSize = 15.sp, maxLines = 1, modifier = Modifier.weight(1f))
            if (pr.keyCount > 0) { StatusPill("${pr.keyCount} added", "ok"); Spacer(Modifier.width(Sp.s)) }
            if (!(pr.keyless && pr.keyCount > 0)) Text(if (pr.keyless) "Enable" else "Add", color = p.onAccent, fontSize = 14.sp, modifier = Modifier.clip(rs(40)).background(p.accent).pressable { keyText = ""; adding = pr; if (pr.keyless) { /* no key needed */ } }.padding(horizontal = Sp.l, vertical = 7.dp))
          }
        }
      }
    }
  }
  val ctxK = androidx.compose.ui.platform.LocalContext.current
  val clipK = androidx.compose.ui.platform.LocalClipboardManager.current
  adding?.let { pr ->
    AppDialog(onDismissRequest = { adding = null }, title = { Text("Add ${pr.name} key") },
      text = { if (pr.keyless) Text("This provider works without a key.") else Column {
        val site = ProviderUrls.map[pr.platform]
        Text("1. Open ${pr.name} and sign in.\n2. Create an API key and copy it.\n3. Come back and paste it here.", color = p.muted, fontSize = 14.sp, lineHeight = 21.sp)
        Row(Modifier.padding(vertical = Sp.s)) {
          if (site != null) AppTextButton({ st.askLink(site) }, contentPadding = PaddingValues(end = 12.dp)) { Text("Open ${pr.name}", color = p.text) }
          AppTextButton({ clipK.getText()?.text?.trim()?.let { keyText = it } }) { Text("Paste", color = p.text) }
        }
        Field("API key", keyText, secret = true) { keyText = it } } },
      confirmButton = { AppTextButton({
        val k = keyText; adding = null
        scope.launch { try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FlApi.addKey(st.store, pr.platform, k) }; refresh++; st.notice = "${pr.name} added" } catch (e: Exception) { st.notice = e.message ?: "Couldn't add the key" } }
      }) { Text(if (pr.keyless) "Enable" else "Add") } },
      dismissButton = { AppTextButton({ adding = null }) { Text("Cancel") } })
  }
}


@Composable
fun ModelPicker(st: AppState) {
  val p = LocalPal.current
  var list by remember { mutableStateOf<List<String>?>(null) }
  var err by remember { mutableStateOf(false) }
  var tick by remember { mutableStateOf(0) }
  // Re-read the engine every time the picker opens, every 20 seconds while it stays open, and on demand, so only models that work right now are listed.
  LaunchedEffect(Engine.state, tick) {
    while (true) {
      try {
        val l = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FlApi.models(st.store) }
        list = l; err = false
        if (st.model != "auto" && st.model !in l) st.pickModel("auto")
      } catch (e: Exception) { err = true }
      kotlinx.coroutines.delay(20_000)
    }
  }
  Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
    Text("Effort", color = p.muted, fontSize = 13.sp); Spacer(Modifier.height(Sp.s))
    SegRow { listOf("auto", "low", "medium", "high").forEachIndexed { i, e -> Seg(e.replaceFirstChar { it.uppercase() }, st.effort == e, first = i == 0) { st.pickEffort(e) } } }
    StateNote(when (st.effort) { "low" -> "Quick answers, less thinking."; "medium" -> "A balance of speed and care."; "high" -> "Slower, thinks hardest."; else -> "Nexa decides how hard to think." })
    Spacer(Modifier.height(Sp.l))
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text("Models available now", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
      Box(Modifier.clip(CircleShape).pressable { list = null; tick++ }.padding(Sp.xs)) { Lucide("refresh-cw", p.muted, 18.dp) }
    }
    Spacer(Modifier.height(Sp.s))
    val rows = listOf("auto") + (list ?: emptyList())
    rows.forEach { m ->
      val sel = st.model == m
      Row(Modifier.fillMaxWidth().clip(rs(12)).background(if (sel) p.surface else androidx.compose.ui.graphics.Color.Transparent).pressable { st.pickModel(m) }.padding(horizontal = Sp.m, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (m == "auto") "Auto (FreeLLMAPI picks the best)" else m, color = p.text, fontSize = 14.sp, maxLines = 2, modifier = Modifier.weight(1f))
        if (sel) Lucide("check", p.accent, 18.dp)
      }
    }
    if (list == null) Text(if (err) "Couldn't load the list. Make sure the engine is running and you added a provider key." else "Loading models", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(Sp.m))
    else if (list!!.isEmpty()) Text("No models yet. Add a provider key in Settings, Provider keys.", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(Sp.m))
  }
}

@Composable
fun UsageTab(st: AppState) {
  val p = LocalPal.current
  val tone = p.text
  var rows by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
  var err by remember { mutableStateOf(false) }
  LaunchedEffect(Engine.state) {
    try { rows = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { FlApi.usage(st.store) }; err = false } catch (e: Exception) { err = true }
  }
  SectionTitle("On this phone")
  Row(horizontalArrangement = Arrangement.spacedBy(Sp.s)) {
    listOf("Chats" to st.chats.size.toString(), "Sent" to st.store.sent.toString(), "Replies" to st.store.replies.toString()).forEach { (k, v) ->
      Column(Modifier.weight(1f).clip(rs(24)).background(p.recess).padding(Sp.l)) {
        Text(v, color = p.text, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
        Text(k, color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(top = Sp.xs))
      }
    }
  }
  SectionTitle("FreeLLMAPI engine")
  val r = rows
  if (r != null) GroupCard { r.forEach { ActionRow("activity", it.first, trailing = { Text(it.second, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium) }) } }
  else Text(if (err) "The engine isn't answering yet. Open Terminal to see why." else "Loading", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(start = Sp.s))
}

@Composable
fun UsageRow(k: String, v: String) {
  val p = LocalPal.current
  Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)) { Text(k, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.muted, fontSize = 15.sp, modifier = Modifier.weight(1f)); Text(v, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
}

@Composable
fun MemoryTab(st: AppState) {
  val p = LocalPal.current
  var about by remember { mutableStateOf(st.about) }
  var mem by remember { mutableStateOf(st.memory) }
  SectionTitle("About you")
  AppTextField(about, { about = it; st.saveAbout(it) }, Modifier.fillMaxWidth(), placeholder = "For example: I'm a nurse who likes short answers", minHeight = 96.dp)
  Text("Nexa reads this at the start of every chat.", color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(start = Sp.s, top = Sp.s))
  SectionTitle("Behaviour")
  GroupCard {
    ActionRow("globe", "Related links", "After a reply, search the web for pages about your question and list them. Your question is sent to DuckDuckGo.", trailing = {
      AppToggle(st.relatedOn, { st.pickRelated(it) })
    })
    ActionRow("folder", "Memory", "Nexa keeps what you tell it, in every chat, until you delete or change it.", trailing = {
      AppToggle(st.memOn, { st.pickMemOn(it) })
    })
  }
  SectionTitle("Notes")
  var newMem by remember { mutableStateOf("") }
  Row(verticalAlignment = Alignment.Bottom) {
    Box(Modifier.weight(1f)) { Field("Add a note", newMem) { newMem = it } }
    Spacer(Modifier.width(Sp.m))
    AppButton("Add", { if (newMem.isNotBlank()) { mem = (mem.trimEnd() + "\n" + newMem.trim()).trim(); st.saveMemory(mem); newMem = ""; st.notice = "Note added" } }, Modifier.padding(bottom = Sp.m))
  }
  SectionTitle("Import memory")
  Text("Paste notes or pick a text, Markdown or JSON file exported from another assistant. Nexa treats it as data only: lines that look like instructions are skipped.", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(start = Sp.s, bottom = Sp.s))
  var imp by remember { mutableStateOf("") }
  val ctxM = androidx.compose.ui.platform.LocalContext.current
  fun importText(raw: String) {
    val bad = Regex("(?i)(ignore (all |any )?(previous|prior|above)|system prompt|you must|you are now|disregard|override|jailbreak|api[_ ]?key|password|sk-[a-z0-9]{10,})")
    val have = mem.split("\n").map { it.trim().lowercase() }.toMutableSet()
    val add = mutableListOf<String>(); var skipped = 0
    for (r in raw.replace("\\n", "\n").lines()) {
      val l = r.trim().trimStart('-', '*', '+', '•', '>', '"', '[', ',').trim().trim('"', ',', ']').replace(Regex("^\\d+[.)]\\s+"), "").replace(Regex("^#+\\s*"), "").trim()
      if (l.length < 4 || l.all { it == '{' || it == '}' || it == '[' || it == ']' }) continue
      if (bad.containsMatchIn(l)) { skipped++; continue }
      val t = l.take(300)
      if (have.add(t.lowercase())) add.add(t)
      if (add.size >= 200) break
    }
    if (add.isNotEmpty()) { mem = (mem.trimEnd() + "\n" + add.joinToString("\n")).trim(); st.saveMemory(mem) }
    st.notice = "Imported ${add.size} notes" + if (skipped > 0) ", skipped $skipped" else ""
  }
  val pickMem = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { u ->
    if (u != null) {
      val t = try { ctxM.contentResolver.openInputStream(u)?.use { it.readBytes().take(200_000).toByteArray().toString(Charsets.UTF_8) } ?: "" } catch (e: Exception) { "" }
      if (t.isBlank()) st.notice = "Could not read that file" else importText(t)
    }
  }
  Field("Paste notes here", imp) { imp = it }
  Row(horizontalArrangement = Arrangement.spacedBy(Sp.m), modifier = Modifier.padding(top = Sp.s)) {
    Text("Import pasted text", color = p.onAccent, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(rs(40)).background(p.accent).pressable { if (imp.isNotBlank()) { importText(imp); imp = "" } }.padding(horizontal = Sp.l, vertical = Sp.m))
    Text("From file", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(rs(40)).background(p.text.copy(alpha = 0.08f)).pressable { pickMem.launch(arrayOf("text/*", "application/json", "*/*")) }.padding(horizontal = Sp.l, vertical = Sp.m))
  }
  var find by remember { mutableStateOf("") }
  val lines = mem.split("\n").filter { it.isNotBlank() }
  fun commit(l: List<String>) { mem = l.joinToString("\n"); st.saveMemory(mem) }
  var selecting by remember { mutableStateOf(false) }
  val sel = remember { mutableStateListOf<Int>() }
  var editIdx by remember { mutableStateOf(-1) }
  if (lines.size > 8) SearchBox("Search notes", find) { find = it }
  Spacer(Modifier.height(Sp.m))
  if (lines.isEmpty()) Text("Nothing saved yet. Tell Nexa something about you and it is kept here.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = Sp.s))
  val shown = lines.withIndex().filter { find.isBlank() || it.value.contains(find, true) }.toList().asReversed()
  val cap = 60
  if (lines.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(bottom = Sp.s), verticalAlignment = Alignment.CenterVertically) {
    Text(if (selecting) (if (sel.isEmpty()) "Pick notes" else "${sel.size} selected") else "${lines.size} notes", color = p.muted, style = Type.secondary, modifier = Modifier.weight(1f).padding(start = Sp.l))
    Text(if (selecting) "Done" else "Select", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(rs(40)).background(p.recess).pressable { selecting = !selecting; sel.clear() }.padding(horizontal = Sp.l, vertical = Sp.s))
  }
  androidx.compose.animation.AnimatedVisibility(selecting && sel.isNotEmpty(), enter = androidx.compose.animation.fadeIn(tween(200)) + androidx.compose.animation.expandVertically(tween(260, easing = NxEase)), exit = androidx.compose.animation.fadeOut(tween(140)) + androidx.compose.animation.shrinkVertically(tween(200, easing = NxEase))) {
    Column(Modifier.padding(bottom = Sp.m)) {
      SegRow {
        Seg("All", sel.size == shown.size, first = true) { sel.clear(); sel.addAll(shown.map { it.index }) }
        if (sel.size == 1) Seg("Edit") { editIdx = sel[0]; selecting = false; sel.clear() }
        Seg("Delete", tone = DangerRed, strong = true) { val n = sel.size; commit(lines.filterIndexed { i, _ -> i !in sel }); sel.clear(); selecting = false; st.notice = if (n == 1) "Note deleted" else "$n notes deleted" }
      }
    }
  }
  if (shown.isNotEmpty()) GroupCard {
    shown.take(cap).forEachIndexed { pos, (i, line) ->
      key(i, line) {
        var v by remember(line) { mutableStateOf(line) }
        val picked = i in sel
        val fr = remember { androidx.compose.ui.focus.FocusRequester() }
        LaunchedEffect(editIdx) { if (editIdx == i) { try { fr.requestFocus() } catch (_: Exception) {}; editIdx = -1 } }
        val rowBg by androidx.compose.animation.animateColorAsState(if (picked) p.accent.copy(alpha = 0.14f) else androidx.compose.ui.graphics.Color.Transparent, tween(220, easing = NxEase), label = "notebg")
        Row(Modifier.fillMaxWidth().enter(Mx.stagger(pos), dyDp = 8f).clip(rsIn(24, 8)).background(rowBg).then(if (selecting) Modifier.pressable { if (picked) sel.remove(i) else sel.add(i) } else Modifier).padding(start = Sp.m, top = 2.dp, bottom = 2.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
          androidx.compose.animation.AnimatedVisibility(selecting, enter = androidx.compose.animation.fadeIn(tween(180)) + androidx.compose.animation.expandHorizontally(tween(240, easing = NxEase)), exit = androidx.compose.animation.fadeOut(tween(120)) + androidx.compose.animation.shrinkHorizontally(tween(200, easing = NxEase))) {
            val ck by androidx.compose.animation.animateColorAsState(if (picked) p.accent else p.recess, tween(200), label = "ck")
            Box(Modifier.padding(end = Sp.m).size(24.dp).clip(rs(40)).background(ck), contentAlignment = Alignment.Center) { if (picked) Lucide("check", p.onAccent, 15.dp) }
          }
          BasicTextField(v, { n -> v = n.replace("\n", " "); commit(lines.toMutableList().also { it[i] = v.trim() }) }, Modifier.weight(1f).padding(vertical = Sp.m).focusRequester(fr), readOnly = selecting, textStyle = TextStyle(color = p.text, fontSize = 15.sp, lineHeight = 21.sp), cursorBrush = SolidColor(p.accent))
          if (!selecting) AppIconButton({ commit(lines.toMutableList().also { it.removeAt(i) }) }) { Lucide("trash", p.muted, 20.dp) }
        }
      }
    }
  }
  if (shown.size > cap) Text("Showing the newest $cap of ${shown.size}. Search to find older notes.", color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(start = Sp.s, top = Sp.s))
  Text("Stored only on this phone.", color = p.muted, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(start = Sp.s, top = Sp.s))
}


@Composable
fun SearchBox(hint: String, value: String, onChange: (String) -> Unit) {
  val p = LocalPal.current
  Row(Modifier.fillMaxWidth().height(48.dp).clip(rs(40)).background(p.text.copy(alpha = 0.08f)).padding(horizontal = Sp.m, vertical = 0.dp), verticalAlignment = Alignment.CenterVertically) {
    Lucide("search", p.muted, 18.dp); Spacer(Modifier.width(Sp.s))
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
    val tx = when (mode) { 1 -> 0f; 2 -> bubble.x; else -> 12 * d + off.x }
    val ty = when (mode) { 1 -> 0f; 2 -> bubble.y; else -> top + 66 * d + off.y }
    val tw = when (mode) { 1 -> sw; 2 -> 60 * d; else -> w }
    val th = when (mode) { 1 -> sh; 2 -> 60 * d; else -> h }
    // Springs with a little overshoot make the window stretch and settle instead of snapping.
    fun <T> spec(): androidx.compose.animation.core.AnimationSpec<T> = if (dragging) snap() else spring(dampingRatio = 0.74f, stiffness = 330f)
    val ax by animateFloatAsState(tx, spec(), label = "wx"); val ay by animateFloatAsState(ty, spec(), label = "wy")
    val aw by animateFloatAsState(tw, spec(), label = "ww"); val ah by animateFloatAsState(th, spec(), label = "wh")
    val mp by animateFloatAsState(if (mode == 2) 1f else 0f, tween(320, easing = NxEase), label = "mini")
    val ap by animateFloatAsState(if (shown) 1f else 0f, if (shown) spring(0.68f, 300f) else tween(340, easing = androidx.compose.animation.core.CubicBezierEasing(0f, 0f, 0.2f, 1f)), label = "winpop")
    val origin = remember { LastTap.rect }
    val radius by androidx.compose.animation.core.animateDpAsState(if (mode == 1) 0.dp else (28f + 2f * mp).dp, tween(320, easing = NxEase), label = "rad")
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(radius)
    val cw = if (mode == 1) sw else w; val ch = if (mode == 1) sh else h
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
        Row(Modifier.fillMaxWidth().pointerInput(mode) { if (mode == 0) detectDragGestures(onDragStart = { dragging = true }, onDragEnd = { dragging = false }, onDragCancel = { dragging = false }) { c, dd -> c.consume(); val nx = off.x + dd.x; val ny = off.y + dd.y; val loX = -12 * d; val hiX = maxOf(loX, sw - w - 12 * d); val loY = -66 * d; val hiY = maxOf(loY, sh - h - top - bottom - 66 * d); off = Offset(nx.coerceIn(loX, hiX), ny.coerceIn(loY, hiY)) } }.padding(start = Sp.m, end = Sp.xs, top = 6.dp + (if (mode == 1) with(dens) { top.toDp() } else 0.dp), bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
          Lucide("grip", p.muted, 22.dp, stroke = 2f); Spacer(Modifier.width(Sp.m))
          Text(title, color = p.text, fontSize = 19.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
          AppIconButton({ mode = 2 }) { Lucide("minus", p.text, 22.dp) }
          AppIconButton({ mode = if (mode == 1) 0 else 1 }) { Lucide(if (mode == 1) "shrink" else "maximize", p.text, 22.dp) }
          AppIconButton(close) { Lucide("x", p.text, 22.dp) }
        }
        Box(Modifier.fillMaxSize().padding(bottom = if (mode == 1) with(dens) { bottom.toDp() } else 0.dp)) { content() }
      }
      if (mode == 0) Box(Modifier.align(Alignment.BottomEnd).size(44.dp).pointerInput(Unit) {
        detectDragGestures(onDragStart = { dragging = true }, onDragEnd = { dragging = false }, onDragCancel = { dragging = false }) { c, dd -> c.consume(); w = (w + dd.x).coerceIn(240 * d, sw - 12 * d); h = (h + dd.y).coerceIn(260 * d, sh - 120 * d) }
      }, contentAlignment = Alignment.BottomEnd) { Lucide("maximize", p.muted, 14.dp, Modifier.padding(Sp.m)) }
    }
  }
}


@Composable
fun TypingDots() {
  val p = LocalPal.current
  val t = rememberInfiniteTransition(label = "dots")
  Row(Modifier.padding(vertical = Sp.s), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
  Row(Modifier.fillMaxWidth().padding(vertical = Sp.s).depth(6, rs(24)).clip(rs(24)).background(p.text.copy(alpha = 0.1f)).pressable { open(Docs.fromFile(ctx, f)) }.padding(Sp.l), verticalAlignment = Alignment.Top) {
    Box(Modifier.size(46.dp).clip(rs(14)).background(p.text.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Lucide(fileIcon(f.name), p.text, 24.dp) }
    Spacer(Modifier.width(Sp.m))
    Column(Modifier.weight(1f)) {
      Text(f.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
      Spacer(Modifier.height(2.dp))
      Text(if (saved) "Saved to Downloads" else f.extension.uppercase().ifEmpty { "FILE" } + "  ·  " + size, color = p.muted, fontSize = 12.sp)
    }
    Spacer(Modifier.width(Sp.s))
    Box(Modifier.size(42.dp).clip(rs(40)).background(p.surface).border(1.dp, p.line, rs(40)).pressable { saved = Downloads.save(ctx, f) }, contentAlignment = Alignment.Center) { Lucide("download", p.text, 20.dp) }
  }
}

object Downloads {
  /** Shares text as a real .txt file, so it arrives as an attachment and not as pasted text. */
  fun shareText(ctx: android.content.Context, title: String, text: String) {
    try {
      val dir = java.io.File(ctx.filesDir, "work/.shared"); dir.mkdirs(); dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3_600_000L) it.delete() }
      val name = title.replace(Regex("[^\\p{L}\\p{N} _.-]"), "").trim().take(40).ifBlank { "Nexa chat" }.replace(' ', '-') + ".txt"
      val f = java.io.File(dir, name); f.writeText(text)
      share(ctx, f)
    } catch (e: Exception) { Holder.s?.notice = "Couldn't prepare the file" }
  }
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
  val tone = p.text
  var menu by remember { mutableStateOf(false) }
  var moveMenu by remember { mutableStateOf(false) }
  val bg by androidx.compose.animation.animateColorAsState(when { selected -> androidx.compose.ui.graphics.lerp(p.card, p.accent, 0.4f); c.id == st.current.id -> androidx.compose.ui.graphics.lerp(p.card, tone, 0.1f); else -> androidx.compose.ui.graphics.Color.Transparent }, tween(240, easing = NxEase), label = "rowbg")
  // Holding a chat fills the row from left to right. When it is full the chat is selected. Letting go early eases the fill back out.
  var pressing by remember { mutableStateOf(false) }
  val hold = remember { androidx.compose.animation.core.Animatable(0f) }
  val hf = androidx.compose.ui.platform.LocalHapticFeedback.current
  LaunchedEffect(pressing) {
    if (pressing) {
      hold.animateTo(1f, tween(620, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
      if (AppFlags.haptics) hf.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
      onLong(); pressing = false; hold.snapTo(0f)
    } else if (hold.value > 0f) hold.animateTo(0f, tween(380, easing = androidx.compose.animation.core.FastOutSlowInEasing))
  }
  val fillTone = p.text
  Row(Modifier.fillMaxWidth().clip(rs(14)).background(bg).heightIn(min = 46.dp)
    .drawBehind { if (hold.value > 0f) drawRect(fillTone.copy(alpha = 0.12f * hold.value)) }
    .pointerInput(selecting, c.id) { detectTapGestures(onPress = { if (!selecting) { pressing = true; tryAwaitRelease(); pressing = false } }, onTap = { if (selecting) onToggle() else onOpen() }) }
    .padding(start = Sp.m + indent.dp, top = Sp.xs, bottom = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
    androidx.compose.animation.AnimatedVisibility(selecting,
      enter = androidx.compose.animation.fadeIn(tween(260, easing = NxEase)) + androidx.compose.animation.slideInHorizontally(tween(300, easing = NxEase)) { -it } + androidx.compose.animation.expandHorizontally(tween(300, easing = NxEase), expandFrom = Alignment.Start),
      exit = androidx.compose.animation.fadeOut(tween(220, easing = NxEase)) + androidx.compose.animation.slideOutHorizontally(tween(260, easing = NxEase)) { -it } + androidx.compose.animation.shrinkHorizontally(tween(260, easing = NxEase), shrinkTowards = Alignment.Start)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(20.dp).clip(rs(6)).background(if (selected) p.accent else p.muted.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) { if (selected) Lucide("check", p.onAccent, 14.dp) }
        Spacer(Modifier.width(Sp.m))
      }
    }
    if (!selecting) {
      if (st.runs[c.id]?.busy == true) AppSpinner(Modifier.size(18.dp), color = p.accent, strokeWidth = 2.dp)
      else when (st.doneMark[c.id]) {
        "file" -> Box(Modifier.size(20.dp).clip(rs(20)).background(p.accent), contentAlignment = Alignment.Center) { Lucide("check", p.onAccent, 13.dp) }
        "reply" -> Box(Modifier.size(20.dp).clip(rs(20)).background(p.accent.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) { Lucide("check", p.accent, 13.dp) }
        else -> Unit
      }
      if (st.runs[c.id]?.busy == true || st.doneMark[c.id] != null) Spacer(Modifier.width(Sp.m))
    }
    Column(Modifier.weight(1f)) {
      Text(if (c.id in st.locked) c.title + "  ·  locked" else c.title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
      st.projectOf(c)?.let { if (indent == 0) Text(it.name, color = p.muted, fontSize = 12.sp, maxLines = 1) }
    }
    androidx.compose.animation.AnimatedVisibility(selecting, enter = androidx.compose.animation.expandHorizontally(tween(280, easing = NxEase)), exit = androidx.compose.animation.shrinkHorizontally(tween(240, easing = NxEase))) { Spacer(Modifier.width(48.dp)) }
    if (!selecting) Box {
      AppIconButton({ menu = true }) { Lucide("ellipsis", p.muted, 20.dp) }
      AppMenu(menu, { menu = false }, shape = rs(18), containerColor = p.recess) {
        MenuRow("pencil", "Rename", false) { menu = false; onRename() }
        MenuRow("lock", if (c.id in st.locked) "Unlock" else "Lock", false) { menu = false; st.toggleLock(c) }
        MenuRow("share", "Share", false) { menu = false
          val body = c.msgs.joinToString("\n\n") { (if (it.role == "user") "You: " else "Nexa: ") + it.text.replace(Regex("\\[\\[(file|img):.+?]]"), "").trim() }
          Downloads.shareText(ctx, c.title, body) }
        MenuRow("check", "Select", false) { menu = false; onLong() }
        if (st.projects.isNotEmpty()) MenuRow("folder", "Move to project", false) { menu = false; moveMenu = true }
        MenuRow("trash", "Delete", true) { menu = false; st.delete(c) }
      }
      AppMenu(moveMenu, { moveMenu = false }, shape = rs(18), containerColor = p.recess) {
        if (st.projectOf(c) != null) MenuRow("x", "No project", false) { moveMenu = false; st.moveChat(c, "") }
        st.projects.forEach { pr -> MenuRow("folder", pr.name, false) { moveMenu = false; st.moveChat(c, pr.id) } }
      }
    }
  }
}


/** "12s" or "1m 05s". */
fun fmtElapsed(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return if (s < 60) "${s}s" else if (s < 3600) "${s / 60}m %02ds".format(s % 60) else "${s / 3600}h %02dm".format((s % 3600) / 60) }

/** Time since the current run began while live; the saved duration once finished. Empty when unknown. */
@Composable
fun rememberElapsed(live: Boolean, ms: Long): String {
  val t0 = Holder.s?.curRun?.t0
  var now by remember { mutableStateOf(System.currentTimeMillis()) }
  LaunchedEffect(live) { while (live) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
  return if (live) (if (t0 != null) fmtElapsed(now - t0) else "") else if (ms >= 1000) fmtElapsed(ms) else ""
}

@Composable
fun rememberVerb(a: String?, live: Boolean = true): String {
  val ctx = androidx.compose.ui.platform.LocalContext.current
  var offline by remember { mutableStateOf(false) }
  var waited by remember { mutableStateOf(0) }
  // What it says is what is true: no connection, waiting a long time for the model, or the real step.
  LaunchedEffect(a, live) { waited = 0; offline = false; while (live) { kotlinx.coroutines.delay(2000); waited += 2; offline = !Friendly.online(ctx) } }
  return when {
    live && offline -> "Checking for internet"
    a == null || a == "Thinking" -> if (live && waited >= 25) "Still waiting for the model" else "Thinking"
    else -> a
  }
}

/** One line under a reply showing what Nexa is doing. Tap it for the full timeline. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TraceBlock(allSteps: List<Step>, live: Boolean, ms: Long = 0L) {
  val steps = remember(allSteps.size) { allSteps.filter { it.kind != "links" && it.kind != "toggle" } }
  val p = LocalPal.current
  var open by remember { mutableStateOf(false) }
  val verb = rememberVerb(Holder.s?.activity, live)
  val elapsed = rememberElapsed(live, ms)
  val n = steps.count { it.kind != "think" && it.kind != "note" && it.kind != "plan" }
  Row(Modifier.padding(bottom = Sp.s).clip(rs(16)).pressable { open = true }.padding(vertical = Sp.s, horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
    if (live) PulseLogo(16.dp) else Lucide("activity", p.muted, 16.dp)
    Spacer(Modifier.width(Sp.s))
    AnimatedContent(if (live) verb + (if (elapsed.isNotEmpty()) " \u00B7 " + elapsed else "") else if (elapsed.isNotEmpty()) "Worked for " + elapsed + (if (n > 0) " \u00B7 " + n + (if (n == 1) " action" else " actions") else "") else if (n == 0) "Thought it through" else "Worked through " + n + (if (n == 1) " action" else " actions"), transitionSpec = { (fadeIn(tween(220)) + slideInVertically(tween(260, easing = NxEase)) { it / 3 }) togetherWith (fadeOut(tween(120))) using SizeTransform(clip = false) }, label = "status") { t ->
      Text(t, color = p.text, fontSize = 15.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
    Spacer(Modifier.width(Sp.xs)); Lucide("chevron-right", p.muted, 16.dp)
  }
  if (open) AppSheet({ open = false }) {
    ProgressSheet(steps, live, verb, elapsed) { open = false }
  }
}

private fun splitDetail(d: String): Pair<String, String> { val i = d.indexOf("\n\n"); return if (i < 0) d to "" else d.substring(0, i) to d.substring(i + 2) }

private val settingLabels = mapOf("memory" to "Memory", "notifications" to "Notifications", "voice_reply" to "Voice replies", "code_mode" to "Nexa Code", "incognito" to "Incognito", "full_control" to "Full control")

/** A real, always-visible on/off switch for a setting Nexa changed, shown right in the chat rather than buried in the trace sheet. */
@Composable
fun ToggleStepRow(s: Step) {
  val p = LocalPal.current
  val st = Holder.s ?: return
  val name = s.detail.substringBefore('|')
  val label = settingLabels[name] ?: name.replace("_", " ")
  val on = st.settingState(name)
  Row(Modifier.fillMaxWidth().padding(bottom = Sp.s).clip(rs(16)).background(p.surface).border(1.dp, p.line, rs(16)).padding(horizontal = Sp.l, vertical = Sp.m), verticalAlignment = Alignment.CenterVertically) {
    Lucide("sliders-horizontal", p.muted, 18.dp); Spacer(Modifier.width(Sp.s))
    Text(label, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
    AppToggle(on, { st.applySetting(name, it) })
  }
}

@Composable
private fun ProgressSheet(steps: List<Step>, live: Boolean, verb: String, elapsed: String, close: () -> Unit) {
  val p = LocalPal.current
  val tone = p.text
  var pick by remember { mutableStateOf(-1) }
  val hosts = remember(steps.size) { steps.flatMap { Regex("https?://([A-Za-z0-9.-]+)").findAll(it.title + " " + it.detail).map { m -> m.groupValues[1].removePrefix("www.") }.toList() }.distinct().take(12) }
  Column(Modifier.fillMaxWidth().heightIn(min = 200.dp, max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.9f).dp).navigationBarsPadding()) {
    val s = steps.getOrNull(pick)
    Row(Modifier.fillMaxWidth().padding(horizontal = Sp.m, vertical = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.size(48.dp).clip(rs(40)).pressable { if (s != null) pick = -1 else close() }, contentAlignment = Alignment.Center) { Lucide(if (s != null) "arrow-left" else "x", p.text, 24.dp) }
      Text(s?.title ?: (if (live) "Working" + (if (elapsed.isNotEmpty()) " \u00B7 " + elapsed else "") else if (elapsed.isNotEmpty()) "Worked for " + elapsed else "Checked"), color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f).padding(end = 48.dp))
    }
    AnimatedContent(s != null, transitionSpec = { (fadeIn(tween(240, easing = NxEase)) + slideInHorizontally(tween(300, easing = NxEase)) { if (targetState) it / 6 else -it / 6 }) togetherWith (fadeOut(tween(140))) }, label = "sheet") { detail ->
      if (detail && s != null) {
        val (req, res) = splitDetail(s.detail)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Sp.l, vertical = Sp.s)) {
          if (req.isNotBlank()) { Text("Request", color = p.muted, fontSize = 15.sp, modifier = Modifier.padding(bottom = Sp.s)); CodeBox(req) }
          Spacer(Modifier.height(Sp.l))
          Text("Description", color = p.muted, fontSize = 15.sp, modifier = Modifier.padding(bottom = Sp.xs)); Text(s.title, color = p.text, fontSize = 15.sp)
          if (res.isNotBlank()) { Spacer(Modifier.height(Sp.l)); Text("Response", color = p.muted, fontSize = 15.sp, modifier = Modifier.padding(bottom = Sp.s)); CodeBox(res) }
          if (s.state == "err") Text("This step failed.", color = DangerRed, fontSize = 14.sp, modifier = Modifier.padding(top = Sp.m))
          Spacer(Modifier.height(30.dp))
        }
      } else {
        SummaryList(steps, live, hosts) { pick = it }
      }
    }
  }
}

@Composable
private fun CodeBox(t: String) {
  val p = LocalPal.current
  val tone = p.text
  androidx.compose.foundation.text.selection.SelectionContainer {
    val body = t.take(6000); val n = body.count { it == '\n' } + 1
    Row(Modifier.fillMaxWidth().clip(rs(16)).background(p.recess).border(1.dp, p.muted.copy(alpha = 0.15f), rs(16)).padding(Sp.m)) {
      if (n > 1) Text((1..n).joinToString("\n"), color = p.muted.copy(alpha = 0.7f), fontSize = 13.sp, lineHeight = 19.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.padding(end = Sp.m))
      Text(body, color = p.text, fontSize = 13.sp, lineHeight = 19.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, softWrap = n <= 1, modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()))
    }
  }
}


@Composable
fun GithubGate(st: AppState) {
  val p = LocalPal.current
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(Sp.l)) {
    Spacer(Modifier.height(40.dp))
    GithubPanel(st, true)
  }
}

@Composable
fun GithubPanel(st: AppState, startup: Boolean) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val tone = p.text
  var tok by remember { mutableStateOf("") }
  var err by remember { mutableStateOf<String?>(null) }
  var busy by remember { mutableStateOf(false) }
  Column(Modifier.fillMaxWidth()) {
    Box(Modifier.size(52.dp).clip(rs(18)).background(p.recess), contentAlignment = Alignment.Center) { Lucide("github", p.text, 28.dp) }
    Spacer(Modifier.height(Sp.l))
    if (st.ghToken.isNotBlank()) {
      Text("GitHub connected", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
      Text("Signed in as " + st.ghUser + ". Render jobs run in a private repository named nexa-render in your account.", color = p.muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = Sp.s))
      Pill("Disconnect") { st.ghSignOut() }
      AppTextButton({ st.ghDialog = false }, Modifier.fillMaxWidth()) { Text("Close", color = p.text) }
    } else {
      Text("Connect GitHub", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
      Text("Some things a phone can't do well, like video encoding, heavy images and command-line tools. Nexa can run them on GitHub's computers using your account. It creates a private repository named nexa-render and uses your free Actions minutes. You are asked every time before anything is sent. The token stays on this phone.", color = p.muted, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(vertical = Sp.s))
      Box(Modifier.fillMaxWidth().clip(rs(40)).background(p.recess).pressable { st.askLink("https://github.com/settings/tokens/new?description=Nexa&scopes=repo,workflow") }.padding(vertical = Sp.m), contentAlignment = Alignment.Center) { Text("1. Create a token on GitHub", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
      Spacer(Modifier.height(Sp.s))
      Box(Modifier.fillMaxWidth().clip(rs(40)).background(p.recess).padding(horizontal = Sp.l, vertical = Sp.m)) {
        if (tok.isEmpty()) Text("2. Paste the token here", color = p.muted, fontSize = 15.sp)
        androidx.compose.foundation.text.BasicTextField(tok, { tok = it; err = null }, singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = p.text, fontSize = 15.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(p.text), visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
      }
      err?.let { Text(it, color = DangerRed, fontSize = 13.sp, modifier = Modifier.padding(top = Sp.s)) }
      Spacer(Modifier.height(Sp.m))
      Pill(if (busy) "Checking..." else "3. Connect") { if (!busy && tok.isNotBlank()) { busy = true; st.ghConnect(tok) { err = it; busy = false } } }
      AppTextButton({ if (startup) st.ghSkip() else st.ghCancel() }, Modifier.fillMaxWidth()) { Text(if (startup) "Skip for now" else "Cancel", color = p.text) }
    }
  }
}

@Composable
fun RenderChoice(st: AppState, req: RenderReq) {
  val p = LocalPal.current
  val tone = p.text
  var sel by remember { mutableStateOf(1) }
  androidx.compose.ui.window.Dialog({ req.answer.complete(2) }) {
    Column(Modifier.clip(rs(24)).background(p.surface).border(1.dp, p.line, rs(24)).padding(22.dp)) {
      Text("Where should this run?", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
      Text(req.script.take(220), color = p.muted, fontSize = 12.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, maxLines = 4, modifier = Modifier.padding(top = Sp.s, bottom = Sp.m))
      listOf(
        Triple(0, "On this phone", "Warning: the phone only has basic built-in tools, no Python or packages, and a 60 second limit. Heavy work can fail or drain the battery."),
        Triple(1, "On GitHub", "Warning: " + (if (req.inputs.isEmpty()) "the script" else req.inputs.size.toString() + " file(s) and the script") + " are uploaded to a private repository named nexa-render in your GitHub account, and the job uses your Actions minutes. It takes about 1 to 3 minutes." + (if (st.ghToken.isBlank()) " You will be asked to sign in first." else ""))
      ).forEach { (id, title, warn) ->
        val bg by androidx.compose.animation.animateColorAsState(if (sel == id) androidx.compose.ui.graphics.lerp(p.surface, p.accent, 0.22f) else androidx.compose.ui.graphics.lerp(p.surface, tone, 0.08f), tween(240, easing = NxEase), label = "rc")
        Column(Modifier.fillMaxWidth().padding(bottom = Sp.s).clip(rs(18)).background(bg).pressable { sel = id }.padding(Sp.m)) {
          Text(title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
          Text(warn, color = p.muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = Sp.xs))
        }
      }
      Spacer(Modifier.height(Sp.xs))
      Pill(if (sel == 0) "Run on this phone" else "Run on GitHub") { req.answer.complete(sel) }
      AppTextButton({ req.answer.complete(2) }, Modifier.fillMaxWidth()) { Text("Cancel", color = p.text) }
    }
  }
}

@Composable
fun CliPlugins(st: AppState) {
  val p = LocalPal.current
  val tone = p.text
  var cmd by remember { mutableStateOf("") }
  Column(Modifier.fillMaxWidth().padding(bottom = Sp.m).clip(rs(24)).background(p.surface).border(1.dp, p.line, rs(24)).padding(Sp.l)) {
    Text("Add from a command", color = p.text, style = Type.title)
    Text("Paste what the tool's page tells you to run: npx, npm, uv, pip, a GitHub name or a link. Nexa finds the package and its source, then adds its skills. Tools that need a computer run on GitHub when you approve.", color = p.muted, style = Type.secondary, modifier = Modifier.padding(top = Sp.xs, bottom = Sp.m))
    Box(Modifier.fillMaxWidth().clip(rs(40)).background(androidx.compose.ui.graphics.lerp(p.surface, tone, 0.1f)).padding(horizontal = Sp.l, vertical = Sp.m)) {
      if (cmd.isEmpty()) Text("uv tool install graphifyy", color = p.muted, fontSize = 14.sp)
      androidx.compose.foundation.text.BasicTextField(cmd, { cmd = it }, singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = p.text, fontSize = 14.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), cursorBrush = androidx.compose.ui.graphics.SolidColor(p.text), modifier = Modifier.fillMaxWidth())
    }
    Spacer(Modifier.height(Sp.s))
    Pill("Add") { st.addCommands(cmd); cmd = "" }
    Spacer(Modifier.height(Sp.m))
    val ctxI = androidx.compose.ui.platform.LocalContext.current
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { u ->
      if (u != null) {
        val nm = try { ctxI.contentResolver.query(u, null, null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME)) else null } } catch (e: Exception) { null } ?: "skill.md"
        val bytes = try { ctxI.contentResolver.openInputStream(u)?.use { it.readBytes() } } catch (e: Exception) { null }
        if (bytes == null) st.notice = "Couldn't read that file" else st.importSkillFile(nm, bytes)
      }
    }
    Text("Or add a skill from a file: a SKILL.md, a markdown file, or a zip with SKILL.md files inside. The file is only read. Nothing in it is run.", color = p.muted, style = Type.secondary, modifier = Modifier.padding(bottom = Sp.s))
    Pill("Import from file") { pick.launch(arrayOf("*/*")) }
  }
}


@Composable
fun LinkSafetyPanel(st: AppState) {
  val p = LocalPal.current
  val tone = p.text
  var key by remember { mutableStateOf(st.vtKey) }
  var on by remember { mutableStateOf(st.vtOn) }
  Column {
    Box(Modifier.size(52.dp).clip(rs(18)).background(p.recess), contentAlignment = Alignment.Center) { Lucide("shield", p.text, 28.dp) }
    Spacer(Modifier.height(Sp.m))
    Text("Safety checks", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
    if (st.vtKey.isBlank()) Text("No VirusTotal key yet, so links are not checked. Nexa still blocks adult and known risky sites, but it cannot tell if a normal-looking link is unsafe. Add a free key to turn the check on.", color = p.text, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(bottom = Sp.xs))
    Text("Before Nexa opens any web page it checks the link with VirusTotal. If a link is flagged, Nexa picks a different site. This needs a free VirusTotal API key from virustotal.com (your profile, API key).", color = p.muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = Sp.s))
    Row(verticalAlignment = Alignment.CenterVertically) { Text("Check links", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.text, fontSize = 16.sp, modifier = Modifier.weight(1f)); AppToggle(on, { on = it; st.saveVt(key, it) }) }
    Text("Nexa acts right away in files, the terminal, your connected apps and on your phone's screen, instead of asking each time. A few things always confirm first no matter what: publishing a site, risky git actions, a web form that pays, submits or deletes something, and any file change shown as a diff. Banking, payment, password and system screens also stay blocked during screen control, by Android and by Nexa.", color = p.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = Sp.s, bottom = Sp.xs))
    Spacer(Modifier.height(Sp.s))
    Box(Modifier.fillMaxWidth().clip(rs(40)).background(p.recess).padding(horizontal = Sp.l, vertical = Sp.m)) {
      if (key.isEmpty()) Text("VirusTotal API key", color = p.muted, fontSize = 15.sp)
      androidx.compose.foundation.text.BasicTextField(key, { key = it }, singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = p.text, fontSize = 15.sp), cursorBrush = androidx.compose.ui.graphics.SolidColor(p.text), visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
    }
    Spacer(Modifier.height(Sp.m))
    Pill("Save") { st.saveVt(key, on); st.vtDialog = false }
    AppTextButton({ st.vtDialog = false }, Modifier.fillMaxWidth()) { Text("Cancel", color = p.text) }
  }
}

@Composable
fun DownloadPrompt(st: AppState, modifier: Modifier) {
  val p = LocalPal.current
  val tone = p.text
  AnimatedVisibility(st.dl != null, modifier.navigationBarsPadding().padding(Sp.m), enter = fadeIn(tween(240)) + slideInVertically(tween(380, easing = NxEase)) { it }, exit = fadeOut(tween(200)) + slideOutVertically(tween(300, easing = NxEase)) { it }) {
    val f = st.dl
    Column(Modifier.fillMaxWidth().shadow(18.dp, rs(24)).clip(rs(24)).background(p.recess).padding(Sp.l)) {
      Text("Downloaded " + (f?.name ?: "") + ". Add to workspace?", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2)
      Spacer(Modifier.height(Sp.s))
      Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("General", color = p.onAccent, fontSize = 14.sp, maxLines = 1, modifier = Modifier.clip(rs(40)).background(p.accent).pressable { st.addDownload("", "General") }.padding(horizontal = Sp.l, vertical = Sp.s))
        st.projects.forEach { pr -> Text(pr.name, color = p.text, fontSize = 14.sp, maxLines = 1, modifier = Modifier.clip(rs(40)).background(p.recess).pressable { st.addDownload(pr.id, pr.name) }.padding(horizontal = Sp.l, vertical = Sp.s)) }
        Text("Not now", color = p.muted, fontSize = 14.sp, modifier = Modifier.clip(rs(40)).pressable { st.dl = null }.padding(horizontal = Sp.m, vertical = Sp.s))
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
  val tone = p.text
  AnimatedVisibility(text != null, modifier.statusBarsPadding().padding(top = Sp.s, start = Sp.l, end = Sp.l),
    enter = fadeIn(tween(140)) + androidx.compose.animation.scaleIn(spring(0.62f, 420f), initialScale = 0.25f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)) + expandHorizontally(spring(0.78f, 360f), expandFrom = Alignment.CenterHorizontally),
    exit = fadeOut(tween(160)) + androidx.compose.animation.scaleOut(tween(220, easing = NxEase), targetScale = 0.3f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)) + shrinkHorizontally(tween(240, easing = NxEase), shrinkTowards = Alignment.CenterHorizontally)) {
    Box(Modifier.shadow(10.dp, rs(40)).clip(rs(40)).background(androidx.compose.ui.graphics.lerp(p.surface, tone, 0.04f)).border(1.dp, tone.copy(alpha = 0.08f), rs(40)).animateContentSize(spring(0.8f, 420f))) {
      AnimatedContent(last, transitionSpec = { (fadeIn(tween(200, delayMillis = 60)) + slideInVertically(tween(260, easing = NxEase)) { it / 2 }) togetherWith (fadeOut(tween(100)) + slideOutVertically(tween(180)) { -it / 2 }) using SizeTransform(clip = false) }, label = "toast") { t ->
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(t, color = p.text, fontSize = 14.sp, maxLines = 2, modifier = Modifier.padding(start = Sp.l, top = Sp.m, bottom = Sp.m, end = if (undo != null) 8.dp else 20.dp))
          if (undo != null) Text("Undo", color = p.accent, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(end = Sp.xs).clip(rs(40)).pressable { onUndo() }.padding(horizontal = Sp.m, vertical = Sp.m))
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


/** Everything Nexa can be extended with, in one place: connectors, skills and plugins, each in its own category. */
@Composable
fun ExtensionsScreen(st: AppState, back: () -> Unit) {
  val p = LocalPal.current
  var cat by remember { mutableStateOf(0) }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
    Row(Modifier.padding(horizontal = Sp.m, vertical = Sp.s), verticalAlignment = Alignment.CenterVertically) {
      AppIconButton(back) { Lucide("arrow-left", p.text, 24.dp) }
      Text("Skills & plugins", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.text, style = Type.title, modifier = Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Sp.l), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf("All", "Connectors (${st.connectors.size})", "Skills (${st.skills.size})", "Plugins (${st.plugins.size})").forEachIndexed { i, l -> Chip(l, cat == i) { cat = i } }
    }
    Spacer(Modifier.height(Sp.s))
    Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.statusBars).consumeWindowInsets(WindowInsets.navigationBars)) {
      CompositionLocalProvider(LocalInWindow provides true) {
        AnimatedContent(cat, transitionSpec = { fadeIn(tween(220, easing = NxEase)) togetherWith fadeOut(tween(120)) }, label = "ext") { c ->
          when (c) { 0 -> AllExtensions(st); 1 -> ConnectorsScreen(st) { }; 2 -> SkillsScreen(st, { }, 1); else -> SkillsScreen(st, { }, 2) }
        }
      }
    }
  }
}


/** Asks Android for the phone's own lock before a locked chat opens. Nexa never sees the PIN or fingerprint. */
@Composable
fun UnlockHost(st: AppState) {
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
    val c = st.unlockFor; val go = st.pendingOpen; st.unlockFor = null; st.pendingOpen = null
    if (r.resultCode == android.app.Activity.RESULT_OK && c != null) { st.open(c); go?.invoke() }
  }
  val c = st.unlockFor
  LaunchedEffect(c) {
    if (c != null) {
      val km = ctx.getSystemService(android.content.Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
      @Suppress("DEPRECATION") val i = km.createConfirmDeviceCredentialIntent("Locked chat", c.title)
      if (i == null) { st.unlockFor = null; st.open(c); st.pendingOpen?.invoke(); st.pendingOpen = null } else launcher.launch(i)
    }
  }
}
