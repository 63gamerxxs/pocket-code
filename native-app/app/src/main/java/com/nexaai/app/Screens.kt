package com.nexaai.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.Image
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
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
import java.util.Calendar

@Composable
fun Root(st: AppState) {
  val p = LocalPal.current
  Box(Modifier.fillMaxSize().background(p.bg)) {
    st.bg?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop); Box(Modifier.fillMaxSize().background(p.bg.copy(alpha = 0.6f))) }
    if (!st.accepted) Gate(st) else Home(st)
    st.notice?.let { n ->
      LaunchedEffect(n) { kotlinx.coroutines.delay(3000); if (st.notice == n) st.notice = null }
      Text(n, color = p.text, fontSize = 14.sp, modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp, start = 24.dp, end = 24.dp)
        .clip(rs(40)).background(p.surface).border(1.dp, p.line, rs(40)).padding(horizontal = 18.dp, vertical = 10.dp))
    }
    InstallOverlay(st)
    st.confirmReq?.let { c ->
      AlertDialog(onDismissRequest = { st.confirmReq = null }, title = { Text(c.title) }, text = { Text(c.text) },
        confirmButton = { TextButton({ st.confirmReq = null; c.onYes() }) { Text(c.yes, color = androidx.compose.ui.graphics.Color(0xFFD94F4F)) } },
        dismissButton = { TextButton({ st.confirmReq = null }) { Text("Cancel") } })
    }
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
    colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent)) { Text(label, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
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
    listOf("Privacy Policy", "Terms of Use").forEach { d ->
      Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(rs(16)).background(p.surface).border(1.dp, p.line, rs(16)).pressable { doc = d }.padding(horizontal = 18.dp, vertical = 17.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(d, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)); Lucide("chevron-right", p.muted, 18.dp)
      }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().pressable { ok = !ok }, verticalAlignment = Alignment.Top) {
      Box(Modifier.padding(top = 2.dp).size(24.dp).clip(rs(6)).background(if (ok) p.accent else androidx.compose.ui.graphics.Color.Transparent).border(1.5.dp, if (ok) p.accent else p.muted, rs(6)), contentAlignment = Alignment.Center) { if (ok) Lucide("check", p.onAccent, 16.dp) }
      Spacer(Modifier.width(14.dp))
      Text("I have read and accept the Privacy Policy and the Terms of Use. I am at least 13 years old, and I understand that AI replies can be wrong.", color = p.text, fontSize = 16.sp, lineHeight = 23.sp)
    }
    Spacer(Modifier.height(20.dp))
    Box(Modifier.fillMaxWidth().height(54.dp).clip(rs(40)).background(if (ok) p.accent else p.muted.copy(alpha = 0.4f)).pressable { if (ok) st.accept() }, contentAlignment = Alignment.Center) {
      Text("Continue", color = if (ok) p.onAccent else p.card, fontSize = 17.sp, fontWeight = FontWeight.Medium)
    }
  }
  doc?.let { DocDialog(it, if (it == "Privacy Policy") PRIVACY else TERMS) { doc = null } }
}

@Composable
fun Home(st: AppState) {
  val p = LocalPal.current
  val drawer = rememberDrawerState(DrawerValue.Closed)
  val scope = rememberCoroutineScope()
  var screen by remember { mutableStateOf(0) }
  var settingsTab by remember { mutableStateOf(0) }
  var win by remember { mutableStateOf(0) }
  var winTab by remember { mutableStateOf(0) }
  var tools by remember { mutableStateOf(false) }
  var q by remember { mutableStateOf("") }
  var renaming by remember { mutableStateOf<Chat?>(null) }
  var editing by remember { mutableStateOf<Project?>(null) }
  var pName by remember { mutableStateOf("") }
  var pIns by remember { mutableStateOf("") }
  var showProj by remember { mutableStateOf(true) }
  var newName by remember { mutableStateOf("") }
  ModalNavigationDrawer(drawerState = drawer, gesturesEnabled = true, drawerContent = {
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
        st.projects.take(4).forEach { pr ->
          Row(Modifier.fillMaxWidth().animateContentSize().clip(rs(14)).pressable { st.newChat(pr.id); screen = 0; scope.launch { drawer.close() } }.padding(start = 12.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Lucide("folder", p.muted, 18.dp); Spacer(Modifier.width(12.dp))
            Text(pr.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
            IconButton({ editing = pr; pName = pr.name; pIns = pr.instructions }) { Lucide("pencil", p.muted, 18.dp) }
            IconButton({ st.confirm("Delete project?", "\"${pr.name}\" is removed. Its chats stay.", "Delete") { st.deleteProject(pr) } }) { Lucide("trash", p.muted, 18.dp) }
          }
        }
        Spacer(Modifier.height(10.dp))
        Text("RECENT", color = p.muted, fontSize = 12.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
        val shown = st.chats.filter { q.isBlank() || it.title.contains(q, true) || it.msgs.any { m -> m.text.contains(q, true) } }
        LazyColumn(Modifier.weight(1f)) {
          itemsIndexed(shown, key = { _, it -> it.id }) { idx, c ->
            Row(Modifier.fillMaxWidth().enter(minOf(idx, 8) * 35, dxDp = -10f).clip(rs(14)).background(if (c.id == st.current.id) p.card else androidx.compose.ui.graphics.Color.Transparent)
              .pressable { st.open(c); screen = 0; scope.launch { drawer.close() } }.padding(start = 12.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
              Lucide("message-square", p.muted, 18.dp); Spacer(Modifier.width(12.dp))
              Column(Modifier.weight(1f)) {
                Text(c.title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                st.projects.firstOrNull { it.id == c.project }?.let { Text(it.name, color = p.muted, fontSize = 12.sp, maxLines = 1) }
              }
              IconButton({ renaming = c; newName = c.title }) { Lucide("pencil", p.muted, 18.dp) }
              IconButton({ st.confirm("Delete chat?", "\"${c.title}\" will be removed from this phone.", "Delete") { st.delete(c) } }) { Lucide("trash", p.muted, 18.dp) }
            }
          }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().height(52.dp).clip(rs(40)).background(p.accent).pressable { st.newChat(); screen = 0; scope.launch { drawer.close() } }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
          Lucide("plus", p.onAccent, 20.dp); Spacer(Modifier.width(8.dp)); Text("New chat", color = p.onAccent, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 12.dp)) { Text("Messages sent", color = p.muted, fontSize = 14.sp, modifier = Modifier.weight(1f)); Text(st.store.sent.toString(), color = p.muted, fontSize = 14.sp) }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).clip(rs(14)).pressable { settingsTab = 3; screen = 1; scope.launch { drawer.close() } }.padding(vertical = 6.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
          Box(Modifier.size(40.dp).clip(rs(48)).background(p.accent), contentAlignment = Alignment.Center) { Text((st.store.name.firstOrNull()?.uppercase() ?: "?"), color = p.onAccent, fontSize = 18.sp, fontWeight = FontWeight.Medium) }
          Spacer(Modifier.width(12.dp))
          Column(Modifier.weight(1f)) { Text(st.store.name.ifBlank { "Your profile" }, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1); Text("Add what you like", color = p.muted, fontSize = 13.sp) }
          IconButton({ settingsTab = 0; screen = 1; scope.launch { drawer.close() } }) { Lucide("sliders-horizontal", p.text, 22.dp) }
        }
      }
    }
  }) {
    Box(Modifier.fillMaxSize()) {
      AnimatedContent(screen, transitionSpec = { (fadeIn(tween(320, easing = NxEase)) + androidx.compose.animation.scaleIn(tween(360, easing = NxEase), initialScale = 0.97f)) togetherWith fadeOut(tween(160)) }, label = "screen") { sc ->
        when (sc) { 1 -> SettingsScreen(st, settingsTab, { win = 4 }, { win = 6 }) { screen = 0 }; else -> ChatScreen(st, { scope.launch { drawer.open() } }, { tools = !tools }, { win = 4 }) }
      }
      androidx.compose.animation.AnimatedVisibility(tools && screen == 0, Modifier.fillMaxSize(),
        enter = fadeIn(tween(220, easing = NxEase)) + androidx.compose.animation.scaleIn(tween(300, easing = NxEase), initialScale = 0.94f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f)) + androidx.compose.animation.slideInVertically(tween(300, easing = NxEase)) { -16 },
        exit = fadeOut(tween(140)) + androidx.compose.animation.scaleOut(tween(160), targetScale = 0.96f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f))) { Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().pressable { tools = false })
        Column(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 56.dp, end = 8.dp, start = 100.dp).shadow(20.dp, rs(28)).clip(rs(28)).background(p.card).border(1.dp, p.line, rs(28)).padding(16.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) { Text("Tools", color = p.muted, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 6.dp)); IconButton({ tools = false }) { Lucide("x", p.text, 22.dp) } }
          Spacer(Modifier.height(8.dp))
          val items = listOf(Triple("file", "Files", 0), Triple("ghost", "Incognito", 1), Triple("puzzle", "Skills & plugins", 3), Triple("plug", "Connectors", 2), Triple("key-round", "FreeLLMAPI", 5), Triple("code", "Terminal", 4))
          items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
              row.forEach { (ic, label, id) ->
                Column(Modifier.weight(1f).height(92.dp).clip(rs(20)).background(p.surface).pressable {
                  tools = false
                  when (id) { 0 -> st.notice = "Attach files with the paperclip in the message box"; 1 -> st.notice = "Incognito isn't in the app yet"; else -> { win = id; if (id == 3) winTab = 0 } }
                }.padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) { Lucide(ic, p.text, 24.dp); Text(label, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
              }
              if (row.size == 1) Spacer(Modifier.weight(1f))
            }
          }
        }
      } }
      if (win != 0 && screen == 0 || win != 0 && screen == 1) {
        val title = when (win) { 2 -> "Connectors"; 3 -> "Skills & plugins"; 4 -> "Terminal"; 5 -> "FreeLLMAPI"; else -> "Provider keys" }
        val icon = when (win) { 2 -> "plug"; 3 -> "puzzle"; 4 -> "code"; 5 -> "key-round"; else -> "key-round" }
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
                5 -> FreeLlmView(st)
                else -> KeysScreen(st) { win = 0 }
              }
            }
          }
        }
      }
    }
  }
  editing?.let { e ->
    AlertDialog(onDismissRequest = { editing = null }, title = { Text(if (e.id.isEmpty()) "New project" else "Edit project") },
      text = { Column { Field("Name", pName) { pName = it }
        OutlinedTextField(pIns, { pIns = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp), label = { Text("Instructions for every chat") }, shape = rs(14)) } },
      confirmButton = { TextButton({ st.saveProject(e.id.ifEmpty { null }, pName, pIns); if (pName.isNotBlank()) editing = null }) { Text("Save") } }, dismissButton = { TextButton({ editing = null }) { Text("Cancel") } })
  }
  renaming?.let { c ->
    AlertDialog(onDismissRequest = { renaming = null }, title = { Text("Rename chat") }, text = { Field("Name", newName) { newName = it } },
      confirmButton = { TextButton({ st.rename(c, newName); renaming = null }) { Text("Save") } }, dismissButton = { TextButton({ renaming = null }) { Text("Cancel") } })
  }
}

@Composable
fun ChatScreen(st: AppState, openDrawer: () -> Unit, openTools: () -> Unit, openLive: () -> Unit) {
  val p = LocalPal.current
  val c = st.current
  val list = rememberLazyListState()
  var text by remember { mutableStateOf("") }
  val hello = remember(c.id) { Greetings.pick(st.store.name) }
  val total = c.msgs.sumOf { it.text.length }
  val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetMultipleContents()) { st.attach(it) }
  val pickImg = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetMultipleContents()) { st.attach(it) }
  val voice = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
    val t = r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
    if (t != null) text = (text + " " + t).trim()
  }
  LaunchedEffect(c.msgs.size, total) { if (c.msgs.isNotEmpty()) list.scrollToItem(c.msgs.size - 1) }

  Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding().statusBarsPadding()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton(openDrawer) { Lucide("menu", p.text, 24.dp) }
      Column(Modifier.weight(1f).padding(start = 4.dp)) {
        Text(if (c.msgs.isEmpty()) "New chat" else c.title, color = p.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Text("Chat  ·  " + (if (st.model == "auto") "auto" else st.model), color = p.muted, fontSize = 13.sp, maxLines = 1)
      }
      IconButton(openLive) { Lucide("activity", p.text, 24.dp) }
      Box {
        IconButton(openTools) { Lucide("layout-grid", p.text, 24.dp) }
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
        Text(hello, color = p.text, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Medium, modifier = Modifier.enter(90, dyDp = 14f))
      }
    } else {
      Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
          items(c.msgs.size) { i -> Appear(i >= c.msgs.size - 2, c.msgs[i].role == "user") { Bubble(c.msgs[i], st.busy && i == c.msgs.lastIndex, !st.busy && i == c.msgs.lastIndex && c.msgs[i].role == "assistant") { st.regenerate() } } }
        }
        Box(Modifier.fillMaxWidth().height(28.dp).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(p.bg, androidx.compose.ui.graphics.Color.Transparent))))
      }
    }
    if (st.busy && (st.steps.isNotEmpty() || st.activity != null)) {
      Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
        st.steps.takeLast(4).forEach { Text("Used $it", color = p.muted, fontSize = 13.sp, maxLines = 1) }
        st.activity?.let { Row(verticalAlignment = Alignment.CenterVertically) { PulseLogo(16.dp); Spacer(Modifier.width(8.dp)); Text(it, color = p.text, fontSize = 13.sp, maxLines = 1) } }
      }
    }
    st.error?.let { Text(it, color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
    val sq = if (text.startsWith("/") && !text.contains(' ')) text.drop(1) else null
    if (sq != null) {
      val hits = st.skills.filter { sq.isBlank() || it.name.contains(sq, true) || it.id.contains(sq, true) }.take(5)
      Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(rs(16)).background(p.surface).border(1.dp, p.line, rs(16))) {
        if (hits.isEmpty()) Text(if (st.skills.isEmpty()) "No skills yet. Add some from Skills or Discover." else "No skill matches", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(14.dp))
        hits.forEach { s ->
          Column(Modifier.fillMaxWidth().pressable { st.slash = s; text = "" }.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text("/" + s.id, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            if (s.desc.isNotBlank()) Text(s.desc, color = p.muted, fontSize = 13.sp, maxLines = 1)
          }
        }
      }
    }
    var picker by remember { mutableStateOf(false) }
    var effMenu by remember { mutableStateOf(false) }
    if (picker) AlertDialog(onDismissRequest = { picker = false }, title = { Text("Model") }, text = { ModelPicker(st) }, confirmButton = { TextButton({ picker = false }) { Text("Done") } })
    if (st.pending.isNotEmpty() || st.slash != null) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      st.slash?.let { s -> Text("/" + s.id + "  ×", color = p.onAccent, fontSize = 13.sp, maxLines = 1, modifier = Modifier.clip(rs(40)).background(p.accent).pressable { st.slash = null }.padding(horizontal = 14.dp, vertical = 8.dp)) }
      st.pending.toList().forEach { f ->
        Text(f.name.take(22) + "  ×", color = p.text, fontSize = 13.sp, maxLines = 1, modifier = Modifier.clip(rs(40)).background(p.surface).border(1.dp, p.line, rs(40)).pressable { st.pending.remove(f) }.padding(horizontal = 14.dp, vertical = 8.dp))
      }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp).clip(rs(28)).background(p.card).border(1.dp, p.line, rs(28)).padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 10.dp)) {
      Box(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 4.dp, vertical = 6.dp)) {
        if (text.isEmpty()) Text("Message, or type / for skills", color = p.muted, fontSize = 16.sp)
        BasicTextField(text, { text = it }, Modifier.fillMaxWidth(), textStyle = TextStyle(color = p.text, fontSize = 16.sp), cursorBrush = SolidColor(p.accent), maxLines = 6)
      }
      Spacer(Modifier.height(6.dp))
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(rs(40)).pressable { pickImg.launch("image/*") }, contentAlignment = Alignment.Center) { Lucide("image", p.text, 22.dp) }
        Box(Modifier.size(40.dp).clip(rs(40)).pressable { pick.launch("*/*") }, contentAlignment = Alignment.Center) { Lucide("paperclip", p.text, 22.dp) }
        Spacer(Modifier.width(4.dp))
        Text(if (st.model == "auto") "Auto" else st.model.take(14), color = p.text, fontSize = 14.sp, maxLines = 1, modifier = Modifier.clip(rs(40)).border(1.dp, p.line, rs(40)).pressable { picker = true }.padding(horizontal = 14.dp, vertical = 8.dp))
        Spacer(Modifier.width(6.dp))
        Box {
          Text(if (st.effort == "auto") "Effort" else st.effort.replaceFirstChar { it.uppercase() }, color = p.text, fontSize = 14.sp, maxLines = 1, modifier = Modifier.clip(rs(40)).border(1.dp, p.line, rs(40)).pressable { effMenu = true }.padding(horizontal = 14.dp, vertical = 8.dp))
          DropdownMenu(effMenu, { effMenu = false }) {
            listOf("auto", "low", "medium", "high").forEach { e -> DropdownMenuItem({ Text(e.replaceFirstChar { it.uppercase() }) }, { st.pickEffort(e); effMenu = false }) }
          }
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(40.dp).clip(rs(40)).pressable {
          try { voice.launch(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)) }
          catch (e: Exception) { st.notice = "Voice input isn't available on this phone" }
        }, contentAlignment = Alignment.Center) { Lucide("mic", p.text, 22.dp) }
        Spacer(Modifier.width(6.dp))
        val ready = st.busy || text.isNotBlank() || st.pending.isNotEmpty()
        Box(Modifier.size(44.dp).clip(rs(48)).background(androidx.compose.animation.animateColorAsState(if (ready) p.accent else p.muted.copy(alpha = 0.35f), tween(260, easing = NxEase), label = "sendbg").value).pressable {
          if (st.busy) st.stop() else if (ready) { st.send(text); text = "" }
        }, contentAlignment = Alignment.Center) {
          AnimatedContent(st.busy, transitionSpec = { (fadeIn(tween(240, easing = NxEase)) + androidx.compose.animation.scaleIn(tween(300, easing = NxEase), initialScale = 0.4f)) togetherWith (fadeOut(tween(110)) + androidx.compose.animation.scaleOut(tween(150), targetScale = 0.5f)) }, label = "sendicon") { b ->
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
    val long = m.text.length > 400 || m.text.count { it == '\n' } > 7
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
      Column(Modifier.widthIn(max = 320.dp).clip(shape).background(p.surface).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(m.text, color = p.text, fontSize = 16.sp, lineHeight = 24.sp, maxLines = if (exp || !long) Int.MAX_VALUE else 8, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        if (long) Text(if (exp) "Show less" else "Show more", color = p.muted, fontSize = 14.sp, modifier = Modifier.pressable { exp = !exp }.padding(top = 8.dp))
      }
    }
    return
  }
  if (m.text.isEmpty() && live) { TypingDots(); return }
  Column {
    MdText(m.text)
    if (!live) Row(Modifier.padding(top = 2.dp)) {
      TextButton({ clip.setText(androidx.compose.ui.text.AnnotatedString(m.text)) }, contentPadding = PaddingValues(end = 14.dp)) { Text("Copy", color = p.muted, fontSize = 13.sp) }
      if (canRetry) TextButton(onRetry, contentPadding = PaddingValues(0.dp)) { Text("Retry", color = p.muted, fontSize = 13.sp) }
    }
  }
}

@Composable
fun SettingsScreen(st: AppState, initialTab: Int, openLog: () -> Unit, openKeys: () -> Unit, back: () -> Unit) {
  val p = LocalPal.current
  var ps by remember { mutableStateOf(st.store.providers) }
  var name by remember { mutableStateOf(st.store.name) }
  val pickBg = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { u -> u?.let { st.setBackground(it) } }
  var doc by remember { mutableStateOf<String?>(null) }
  var tab by remember { mutableStateOf(initialTab) }
  fun save() { st.store.providers = ps; st.store.name = name }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text("Settings", color = p.text, fontSize = 24.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 6.dp))
      IconButton({ save(); back() }) { Lucide("x", p.text, 24.dp) }
    }
    Spacer(Modifier.height(12.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      listOf("Look" to "palette", "Models" to "cpu", "Memory" to "folder", "Profile" to "user", "Usage" to "activity").forEachIndexed { i, (l, ic) ->
        Row(Modifier.clip(rs(40)).background(androidx.compose.animation.animateColorAsState(if (tab == i) p.surface else p.surface.copy(alpha = 0f), tween(260, easing = NxEase), label = "tabbg").value).pressable { tab = i }.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
          Lucide(ic, if (tab == i) p.text else p.muted, 18.dp); Spacer(Modifier.width(8.dp)); Text(l, color = if (tab == i) p.text else p.muted, fontSize = 16.sp, fontWeight = if (tab == i) FontWeight.Medium else FontWeight.Normal)
        }
      }
    }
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
              Column(Modifier.weight(1f).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.clip(rs(20)).background(p.surface).border(if (sel) 2.dp else 1.dp, if (sel) p.text else p.line, rs(20)).pressable { st.pickTheme(i) }.padding(10.dp)) {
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
        if (st.theme == 0) { Spacer(Modifier.height(8.dp)); Text("Light or dark", color = p.muted, fontSize = 13.sp); Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("System" to 0, "Light" to 1, "Dark" to 2).forEach { (l, m) -> Chip(l, st.themeMode == m) { st.pickMode(m) } } } }
        Spacer(Modifier.height(22.dp))
        Text("Colours and shape", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium); Spacer(Modifier.height(12.dp))
        Text("Accent colour", color = p.muted, fontSize = 13.sp); Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
          Accents.forEachIndexed { i, (_, col) ->
            val sel = st.customAccent == 0 && st.accent == i
            Box(Modifier.size(38.dp).clip(rs(48)).background(if (i == 0) p.text else androidx.compose.ui.graphics.Color(col)).border(if (sel) 3.dp else 1.dp, if (sel) p.muted else p.line, rs(48)).pressable { st.pickCustomAccent(0); st.pickAccent(i) })
          }
        }
        var accOpen by remember { mutableStateOf(false) }
        Spacer(Modifier.height(10.dp))
        Chip(if (st.customAccent != 0) "Custom colour on" else "Custom colour", st.customAccent != 0 || accOpen) { accOpen = !accOpen }
        if (accOpen) ColorPicker(st.customAccent, { st.pickCustomAccent(it) }, { st.pickCustomAccent(0) })
        Spacer(Modifier.height(18.dp))
        Text("Background colour", color = p.muted, fontSize = 13.sp); Spacer(Modifier.height(8.dp))
        var bgOpen by remember { mutableStateOf(false) }
        Chip(if (st.customBg != 0) "Custom" else "Default", st.customBg != 0 || bgOpen) { bgOpen = !bgOpen }
        if (bgOpen) ColorPicker(st.customBg, { st.pickCustomBg(it) }, { st.pickCustomBg(0) })
        Spacer(Modifier.height(18.dp))
        Text("Corner roundness  ${(st.round * 100).toInt()}%", color = p.muted, fontSize = 13.sp)
        Slider(st.round, { st.round = it }, valueRange = 0f..1.6f, onValueChangeFinished = { st.pickRound(st.round) }, colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent))
        Spacer(Modifier.height(10.dp))
        Text("Background image", color = p.muted, fontSize = 13.sp)
        Row { TextButton({ pickBg.launch("image/*") }, contentPadding = PaddingValues(end = 16.dp)) { Text("Choose image", color = p.text) }
          if (st.bg != null) TextButton({ st.clearBg() }) { Text("Remove", color = p.muted) } }
        if (st.bg != null) {
          var bl by remember { mutableStateOf(st.store.bgBlur.toFloat()) }
          Text("Image blur", color = p.muted, fontSize = 13.sp)
          Slider(bl, { bl = it }, valueRange = 0f..100f, onValueChangeFinished = { st.setBlur(bl.toInt()) }, colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent))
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
      }
      2 -> MemoryTab(st)
      3 -> {
        Field("Your name", name) { name = it; st.store.name = it }
        Text("Nexa uses your name in greetings and replies.", color = p.muted, fontSize = 13.sp)
        Spacer(Modifier.height(28.dp))
        TextButton({ doc = "Privacy Policy" }, contentPadding = PaddingValues(0.dp)) { Text("Privacy Policy", color = p.text) }
        TextButton({ doc = "Terms of Use" }, contentPadding = PaddingValues(0.dp)) { Text("Terms of Use", color = p.text) }
        TextButton({ save(); openLog() }, contentPadding = PaddingValues(0.dp)) { Text("Terminal", color = p.text) }
        TextButton({ st.confirm("Delete all data?", "This removes every chat, key and setting on this phone.", "Delete") { st.wipe() } }, contentPadding = PaddingValues(0.dp)) { Text("Delete all data", color = androidx.compose.ui.graphics.Color(0xFFD94F4F)) }
      }
      else -> UsageTab(st)
    } } }
    Spacer(Modifier.height(24.dp))
  }
  doc?.let { DocDialog(it, if (it == "Privacy Policy") PRIVACY else TERMS) { doc = null } }
}

@Composable
fun Field(label: String, value: String, secret: Boolean = false, onChange: (String) -> Unit) {
  val p = LocalPal.current
  OutlinedTextField(value, onChange, Modifier.fillMaxWidth().padding(bottom = 12.dp), label = { Text(label) }, singleLine = true, visualTransformation = if (secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None, shape = rs(14),
    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.line, focusedLabelColor = p.muted, unfocusedLabelColor = p.muted, focusedTextColor = p.text, unfocusedTextColor = p.text, cursorColor = p.accent))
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
      Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(shape).background(p.surface).border(1.dp, p.line, shape).padding(14.dp)) {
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
    Spacer(Modifier.height(8.dp))
    Text("Add from GitHub", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(12.dp))
    Field("Repository address", url) { url = it }
    Pill("Add skills") { st.installSkills(url); url = "" }
    Spacer(Modifier.height(28.dp))
    Text("Write your own", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(12.dp))
    Field("Name", name) { name = it }
    OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth().padding(bottom = 12.dp).heightIn(min = 120.dp), label = { Text("Instructions") }, shape = rs(14),
      colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.line, focusedLabelColor = p.muted, unfocusedLabelColor = p.muted, focusedTextColor = p.text, unfocusedTextColor = p.text, cursorColor = p.accent))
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
    Column(Modifier.weight(1f).fillMaxWidth().clip(shape).background(p.surface).border(1.dp, p.line, shape).verticalScroll(rememberScrollState(), reverseScrolling = true).padding(14.dp)) {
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
  Text(label, color = fg, fontSize = 14.sp, modifier = Modifier.clip(rs(40)).background(bg)
    .border(1.dp, bd, rs(40)).pressable(onClick).padding(horizontal = 18.dp, vertical = 9.dp))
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
  LaunchedEffect(Unit) { if (animate) a.animateTo(1f, tween(420, easing = NxEase)) }
  Box(Modifier.graphicsLayer {
    alpha = a.value; translationY = (1f - a.value) * (if (user) 8f else 12f) * d
    if (user) { val sc = 0.97f + 0.03f * a.value; scaleX = sc; scaleY = sc; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 1f) }
  }) { content() }
}

@Composable
fun ColorPicker(value: Int, onChange: (Int) -> Unit, onReset: () -> Unit) {
  val p = LocalPal.current
  val init = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(if (value != 0) value else 0xFFD97757.toInt(), it) } }
  var h by remember { mutableStateOf(init[0]) }
  var sat by remember { mutableStateOf(init[1]) }
  var v by remember { mutableStateOf(init[2]) }
  fun push() { onChange(android.graphics.Color.HSVToColor(floatArrayOf(h, sat, v))) }
  val cols = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent)
  Column(Modifier.padding(top = 10.dp)) {
    Box(Modifier.fillMaxWidth().height(36.dp).clip(rs(12)).background(androidx.compose.ui.graphics.Color(android.graphics.Color.HSVToColor(floatArrayOf(h, sat, v)))).border(1.dp, p.line, rs(12)))
    Text("Hue", color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
    Slider(h, { h = it; push() }, valueRange = 0f..360f, colors = cols)
    Text("Saturation", color = p.muted, fontSize = 12.sp)
    Slider(sat, { sat = it; push() }, valueRange = 0f..1f, colors = cols)
    Text("Brightness", color = p.muted, fontSize = 12.sp)
    Slider(v, { v = it; push() }, valueRange = 0f..1f, colors = cols)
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
            Row(Modifier.fillMaxWidth().clip(shape).background(p.surface).border(1.dp, p.line, shape).padding(start = 14.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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
          Row(Modifier.fillMaxWidth().clip(shape).background(p.surface).border(1.dp, p.line, shape).padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(pr.name, color = p.text, fontSize = 15.sp, maxLines = 1, modifier = Modifier.weight(1f))
            if (pr.keyCount > 0) Text("${pr.keyCount} added", color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(end = 10.dp))
            Text(if (pr.keyless) "Enable" else "Add", color = p.onAccent, fontSize = 14.sp, modifier = Modifier.clip(rs(40)).background(p.accent).pressable { keyText = ""; adding = pr; if (pr.keyless) { /* no key needed */ } }.padding(horizontal = 16.dp, vertical = 7.dp))
          }
        }
      }
    }
  }
  adding?.let { pr ->
    AlertDialog(onDismissRequest = { adding = null }, title = { Text("Add ${pr.name} key") },
      text = { if (pr.keyless) Text("This provider works without a key.") else Field("API key", keyText, secret = true) { keyText = it } },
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
  OutlinedTextField(about, { about = it; st.saveAbout(it) }, Modifier.fillMaxWidth().heightIn(min = 90.dp), label = { Text("For example: I'm a nurse who likes short answers") }, shape = rs(14),
    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.line, focusedLabelColor = p.muted, unfocusedLabelColor = p.muted, focusedTextColor = p.text, unfocusedTextColor = p.text, cursorColor = p.accent))
  Spacer(Modifier.height(22.dp))
  Row(verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text("Memory", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium); Text("Notes Nexa keeps in mind. One per line.", color = p.muted, fontSize = 13.sp) }
    Switch(st.memOn, { st.pickMemOn(it) }, colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = p.onAccent))
  }
  Spacer(Modifier.height(10.dp))
  OutlinedTextField(mem, { mem = it; st.saveMemory(it) }, Modifier.fillMaxWidth().heightIn(min = 160.dp), label = { Text("Memory notes") }, shape = rs(14),
    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.line, focusedLabelColor = p.muted, unfocusedLabelColor = p.muted, focusedTextColor = p.text, unfocusedTextColor = p.text, cursorColor = p.accent))
  Text("Stored only on this phone. They are sent to the model with each message while Memory is on.", color = p.muted, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp))
}


@Composable
fun SearchBox(hint: String, value: String, onChange: (String) -> Unit) {
  val p = LocalPal.current
  Row(Modifier.fillMaxWidth().clip(rs(40)).border(1.dp, p.line, rs(40)).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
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
fun FloatingWindow(title: String, icon: String, onClose: () -> Unit, content: @Composable () -> Unit) {
  val p = LocalPal.current
  val cfg = androidx.compose.ui.platform.LocalConfiguration.current
  val dens = androidx.compose.ui.platform.LocalDensity.current
  var mini by remember { mutableStateOf(false) }
  var full by remember { mutableStateOf(false) }
  var shown by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  LaunchedEffect(Unit) { shown = true }
  val ap by animateFloatAsState(if (shown) 1f else 0f, tween(if (shown) 360 else 170, easing = NxEase), label = "winpop")
  val close: () -> Unit = { scope.launch { shown = false; kotlinx.coroutines.delay(180); onClose() } }
  val bubbleScale by animateFloatAsState(if (mini) 1f else 0.6f, spring(dampingRatio = 0.5f, stiffness = 420f), label = "bubble")
  var off by remember { mutableStateOf(Offset.Zero) }
  var bubble by remember { mutableStateOf(Offset(with(dens) { (cfg.screenWidthDp - 76).dp.toPx() }, with(dens) { 96.dp.toPx() })) }
  var w by remember { mutableStateOf((cfg.screenWidthDp - 24).toFloat()) }
  var h by remember { mutableStateOf(cfg.screenHeightDp * 0.64f) }
  if (mini) {
    Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(bubble.x.toInt(), bubble.y.toInt()) }.size(60.dp).graphicsLayer { scaleX = bubbleScale; scaleY = bubbleScale }.shadow(14.dp, CircleShape).clip(CircleShape).background(p.card).border(1.dp, p.line, CircleShape)
      .pointerInput(Unit) { detectDragGestures { c, d -> c.consume(); bubble += d } }.clickable { mini = false }, contentAlignment = Alignment.Center) { Lucide(icon, p.text, 26.dp) }
    return
  }
  val frame = if (full) Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(8.dp)
  else Modifier.offset { androidx.compose.ui.unit.IntOffset(off.x.toInt(), off.y.toInt()) }.padding(start = 12.dp, top = 66.dp).statusBarsPadding().size(w.dp, h.dp)
  Box(frame.graphicsLayer { alpha = ap; val sc = 0.96f + 0.04f * ap; scaleX = sc; scaleY = sc; translationY = (1f - ap) * 14f; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f) }) {
    Column(Modifier.fillMaxSize().shadow(26.dp, rs(28)).clip(rs(28)).background(p.card).border(1.dp, p.line, rs(28)).consumeWindowInsets(WindowInsets.systemBars)) {
      Row(Modifier.fillMaxWidth().pointerInput(full) { if (!full) detectDragGestures { c, d -> c.consume(); off += d } }.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Lucide("grip", p.muted, 22.dp, stroke = 3f); Spacer(Modifier.width(12.dp))
        Text(title, color = p.text, fontSize = 19.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
        IconButton({ mini = true }) { Lucide("minus", p.text, 22.dp) }
        IconButton({ full = !full }) { Lucide(if (full) "shrink" else "maximize", p.text, 22.dp) }
        IconButton(close) { Lucide("x", p.text, 22.dp) }
      }
      Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
      Box(Modifier.fillMaxSize()) { content() }
    }
    if (!full) Box(Modifier.align(Alignment.BottomEnd).size(40.dp).pointerInput(Unit) {
      detectDragGestures { c, d -> c.consume(); w = (w + d.x / dens.density).coerceIn(240f, cfg.screenWidthDp - 12f); h = (h + d.y / dens.density).coerceIn(260f, cfg.screenHeightDp - 120f) }
    }, contentAlignment = Alignment.BottomEnd) { Lucide("maximize", p.muted, 14.dp, Modifier.padding(10.dp)) }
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
