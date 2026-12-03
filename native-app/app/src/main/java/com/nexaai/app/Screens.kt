package com.nexaai.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.draw.clip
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
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(28.dp)) {
    Spacer(Modifier.weight(1f))
    Logo(64.dp)
    Spacer(Modifier.height(28.dp))
    Text("Welcome to Nexa", color = p.text, fontSize = 32.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(12.dp))
    Text("Your chats stay on this phone. Replies are written by AI and can be wrong.", color = p.muted, fontSize = 16.sp, lineHeight = 24.sp)
    Spacer(Modifier.height(20.dp))
    Row { TextButton({ doc = "Privacy Policy" }, contentPadding = PaddingValues(0.dp)) { Text("Privacy Policy", color = p.text) }
      Spacer(Modifier.width(20.dp))
      TextButton({ doc = "Terms of Use" }, contentPadding = PaddingValues(0.dp)) { Text("Terms of Use", color = p.text) } }
    Spacer(Modifier.weight(1f))
    Text("By continuing you agree to the Terms of Use and the Privacy Policy.", color = p.muted, fontSize = 13.sp)
    Spacer(Modifier.height(14.dp))
    Pill("Agree and continue") { st.accept() }
  }
  doc?.let { DocDialog(it, if (it == "Privacy Policy") PRIVACY else TERMS) { doc = null } }
}

@Composable
fun Home(st: AppState) {
  val p = LocalPal.current
  val drawer = rememberDrawerState(DrawerValue.Closed)
  val scope = rememberCoroutineScope()
  var screen by remember { mutableStateOf(0) }
  var q by remember { mutableStateOf("") }
  var renaming by remember { mutableStateOf<Chat?>(null) }
  var newName by remember { mutableStateOf("") }
  ModalNavigationDrawer(drawerState = drawer, gesturesEnabled = true, drawerContent = {
    ModalDrawerSheet(drawerContainerColor = p.bg, modifier = Modifier.width(310.dp)) {
      Column(Modifier.fillMaxHeight().statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Logo(32.dp); Spacer(Modifier.width(12.dp)); Text("Nexa", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Medium) }
        Spacer(Modifier.height(18.dp))
        Pill("New chat") { st.newChat(); screen = 0; scope.launch { drawer.close() } }
        Spacer(Modifier.height(14.dp))
        Field("Search chats", q) { q = it }
        val shown = st.chats.filter { q.isBlank() || it.title.contains(q, true) || it.msgs.any { m -> m.text.contains(q, true) } }
        LazyColumn(Modifier.weight(1f)) {
          items(shown, key = { it.id }) { c ->
            Row(Modifier.fillMaxWidth().clip(rs(12)).background(if (c.id == st.current.id) p.surface else p.bg)
              .pressable { st.open(c); screen = 0; scope.launch { drawer.close() } }.padding(start = 14.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
              Text(c.title, color = p.text, fontSize = 15.sp, maxLines = 1, modifier = Modifier.weight(1f))
              IconButton({ renaming = c; newName = c.title }) { Icon(Icons.Default.Edit, "Rename", tint = p.muted, modifier = Modifier.size(18.dp)) }
              IconButton({ st.delete(c) }) { Icon(Icons.Default.Delete, null, tint = p.muted, modifier = Modifier.size(18.dp)) }
            }
          }
        }
        Row(Modifier.fillMaxWidth().clip(rs(12)).pressable { screen = 3; scope.launch { drawer.close() } }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Star, null, tint = p.text, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp)); Text("Skills", color = p.text, fontSize = 15.sp)
        }
        Row(Modifier.fillMaxWidth().clip(rs(12)).pressable { screen = 2; scope.launch { drawer.close() } }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Build, null, tint = p.text, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp)); Text("Connectors", color = p.text, fontSize = 15.sp)
        }
        Row(Modifier.fillMaxWidth().clip(rs(12)).pressable { screen = 1; scope.launch { drawer.close() } }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.Settings, null, tint = p.text, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp)); Text("Settings", color = p.text, fontSize = 15.sp)
        }
      }
    }
  }) {
    when (screen) { 1 -> SettingsScreen(st, { screen = 4 }) { screen = 0 }; 2 -> ConnectorsScreen(st) { screen = 0 }; 3 -> SkillsScreen(st) { screen = 0 }; 4 -> LogScreen { screen = 1 }; else -> ChatScreen(st) { scope.launch { drawer.open() } } }
  }
  renaming?.let { c ->
    AlertDialog(onDismissRequest = { renaming = null }, title = { Text("Rename chat") }, text = { Field("Name", newName) { newName = it } },
      confirmButton = { TextButton({ st.rename(c, newName); renaming = null }) { Text("Save") } }, dismissButton = { TextButton({ renaming = null }) { Text("Cancel") } })
  }
}

@Composable
fun ChatScreen(st: AppState, openDrawer: () -> Unit) {
  val p = LocalPal.current
  val c = st.current
  val list = rememberLazyListState()
  var text by remember { mutableStateOf("") }
  val hello = remember(c.id) { Greetings.pick(st.store.name) }
  val total = c.msgs.sumOf { it.text.length }
  val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetMultipleContents()) { st.attach(it) }
  val voice = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
    val t = r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
    if (t != null) text = (text + " " + t).trim()
  }
  LaunchedEffect(c.msgs.size, total) { if (c.msgs.isNotEmpty()) list.scrollToItem(c.msgs.size - 1) }

  Column(Modifier.fillMaxSize().imePadding().navigationBarsPadding().statusBarsPadding()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton(openDrawer) { Icon(Icons.Default.Menu, "Menu", tint = p.text) }
      Text(if (c.msgs.isEmpty()) "Nexa" else c.title, color = p.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
      IconButton({ st.newChat(); text = "" }) { Icon(Icons.Default.Add, "New chat", tint = p.text) }
    }
    if (c.msgs.isEmpty()) {
      Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.Center) {
        Logo(52.dp); Spacer(Modifier.height(24.dp))
        Text(hello, color = p.text, fontSize = 30.sp, fontWeight = FontWeight.Medium)
      }
    } else {
      Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
          items(c.msgs.size) { i -> Bubble(c.msgs[i], st.busy && i == c.msgs.lastIndex, !st.busy && i == c.msgs.lastIndex && c.msgs[i].role == "assistant") { st.regenerate() } }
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
    if (st.pending.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      st.pending.toList().forEach { f ->
        Text(f.name.take(22) + "  ×", color = p.text, fontSize = 13.sp, maxLines = 1, modifier = Modifier.clip(rs(40)).background(p.surface).border(1.dp, p.line, rs(40)).pressable { st.pending.remove(f) }.padding(horizontal = 14.dp, vertical = 8.dp))
      }
    }
    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.Bottom) {
      Box(Modifier.padding(bottom = 2.dp).size(44.dp).clip(rs(48)).border(1.dp, p.line, rs(48)).pressable { pick.launch("*/*") }, contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Add, "Attach", tint = p.text, modifier = Modifier.size(20.dp))
      }
      Spacer(Modifier.width(8.dp))
      val shape = rs(24)
      Box(Modifier.weight(1f).clip(shape).background(p.surface).border(1.dp, p.line, shape).padding(horizontal = 18.dp, vertical = 13.dp)) {
        if (text.isEmpty()) Text("Message Nexa", color = p.muted, fontSize = 16.sp)
        BasicTextField(text, { text = it }, Modifier.fillMaxWidth(), textStyle = TextStyle(color = p.text, fontSize = 16.sp), cursorBrush = SolidColor(p.accent), maxLines = 6)
      }
      Spacer(Modifier.width(8.dp))
      val mic = text.isEmpty() && !st.busy && st.pending.isEmpty()
      Box(Modifier.size(48.dp).clip(rs(48)).background(p.accent).pressable {
        if (st.busy) st.stop()
        else if (mic) {
          try { voice.launch(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)) }
          catch (e: Exception) { st.notice = "Voice input isn't available on this phone" }
        } else { st.send(text); text = "" }
      }, contentAlignment = Alignment.Center) {
        if (st.busy) Box(Modifier.size(14.dp).clip(rs(3)).background(p.onAccent))
        else if (mic) MicIcon(p.onAccent)
        else Icon(Icons.Default.Send, "Send", tint = p.onAccent, modifier = Modifier.size(20.dp))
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
    Column(Modifier.clip(shape).background(p.surface).border(1.dp, p.line, shape).padding(horizontal = 16.dp, vertical = 12.dp)) {
      Text(m.text, color = p.text, fontSize = 16.sp, lineHeight = 24.sp, maxLines = if (exp || !long) Int.MAX_VALUE else 8, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
      if (long) Text(if (exp) "Show less" else "Show more", color = p.muted, fontSize = 14.sp, modifier = Modifier.pressable { exp = !exp }.padding(top = 8.dp))
    }
    return
  }
  if (m.text.isEmpty() && live) { PulseLogo(26.dp); return }
  Column {
    MdText(m.text)
    if (!live) Row(Modifier.padding(top = 2.dp)) {
      TextButton({ clip.setText(androidx.compose.ui.text.AnnotatedString(m.text)) }, contentPadding = PaddingValues(end = 14.dp)) { Text("Copy", color = p.muted, fontSize = 13.sp) }
      if (canRetry) TextButton(onRetry, contentPadding = PaddingValues(0.dp)) { Text("Retry", color = p.muted, fontSize = 13.sp) }
    }
  }
}

@Composable
fun SettingsScreen(st: AppState, openLog: () -> Unit, back: () -> Unit) {
  val p = LocalPal.current
  var ps by remember { mutableStateOf(st.store.providers) }
  var name by remember { mutableStateOf(st.store.name) }
  val pickBg = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { u -> u?.let { st.setBackground(it) } }
  var doc by remember { mutableStateOf<String?>(null) }
  var confirm by remember { mutableStateOf(false) }
  fun save() { st.store.providers = ps; st.store.name = name }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton({ save(); back() }) { Icon(Icons.Default.ArrowBack, "Back", tint = p.text) }
      Text("Settings", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
    }
    Spacer(Modifier.height(16.dp))
    Field("Your name", name) { name = it }
    Text("Providers", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    Text("Add a key for any provider. Nexa tries them in order and moves on when one is busy.", color = p.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
    ps.forEachIndexed { i, pr ->
      val shape = rs(16)
      Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(shape).background(p.surface).border(1.dp, p.line, shape).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(pr.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
          Switch(pr.on, { ps = ps.toMutableList().also { l -> l[i] = pr.copy(on = it) } })
        }
        Spacer(Modifier.height(10.dp))
        if (pr.id == "custom") Field("Address", pr.base) { v -> ps = ps.toMutableList().also { l -> l[i] = pr.copy(base = v) } }
        Field("API key", pr.key, secret = true) { v -> ps = ps.toMutableList().also { l -> l[i] = pr.copy(key = v) } }
        Field("Model", pr.model) { v -> ps = ps.toMutableList().also { l -> l[i] = pr.copy(model = v) } }
      }
    }
    Spacer(Modifier.height(8.dp))
    Text("Corners", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf("Sharp" to 0.2f, "Soft" to 0.6f, "Round" to 1f).forEach { (label, v) ->
        val sel = kotlin.math.abs(st.round - v) < 0.05f
        Text(label, color = if (sel) p.onAccent else p.text, fontSize = 14.sp, modifier = Modifier.clip(rs(40)).background(if (sel) p.accent else p.surface)
          .border(1.dp, if (sel) p.accent else p.line, rs(40)).pressable { st.pickRound(v) }.padding(horizontal = 18.dp, vertical = 9.dp))
      }
    }
    Spacer(Modifier.height(24.dp))
    Text("Background", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    Row { TextButton({ pickBg.launch("image/*") }, contentPadding = PaddingValues(end = 16.dp)) { Text("Choose image", color = p.text) }
      if (st.bg != null) TextButton({ st.clearBg() }) { Text("Remove", color = p.muted) } }
    if (st.bg != null) {
      var bl by remember { mutableStateOf(st.store.bgBlur.toFloat()) }
      Text("Blur", color = p.muted, fontSize = 13.sp)
      Slider(bl, { bl = it }, valueRange = 0f..100f, onValueChangeFinished = { st.setBlur(bl.toInt()) }, colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent))
    }
    Spacer(Modifier.height(16.dp))
    Text("Accent colour", color = p.muted, fontSize = 13.sp); Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      Accents.forEachIndexed { i, (_, col) ->
        Box(Modifier.size(38.dp).clip(rs(48)).background(androidx.compose.ui.graphics.Color(col)).border(if (st.accent == i) 3.dp else 1.dp, if (st.accent == i) p.text else p.line, rs(48)).pressable { st.pickAccent(i) })
      }
    }
    Spacer(Modifier.height(28.dp))
    TextButton({ doc = "Privacy Policy" }, contentPadding = PaddingValues(0.dp)) { Text("Privacy Policy", color = p.text) }
    TextButton({ doc = "Terms of Use" }, contentPadding = PaddingValues(0.dp)) { Text("Terms of Use", color = p.text) }
    TextButton({ save(); openLog() }, contentPadding = PaddingValues(0.dp)) { Text("Activity log", color = p.text) }
    TextButton({ confirm = true }, contentPadding = PaddingValues(0.dp)) { Text("Delete all data", color = androidx.compose.ui.graphics.Color(0xFFD94F4F)) }
    Spacer(Modifier.height(16.dp))
    Pill("Save") { save(); back() }
  }
  doc?.let { DocDialog(it, if (it == "Privacy Policy") PRIVACY else TERMS) { doc = null } }
  if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Delete all data?") }, text = { Text("This removes every chat and setting on this phone.") },
    confirmButton = { TextButton({ confirm = false; st.wipe() }) { Text("Delete") } }, dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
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
fun ConnectorsScreen(st: AppState, back: () -> Unit) {
  val p = LocalPal.current
  var name by remember { mutableStateOf("") }
  var url by remember { mutableStateOf("") }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(back) { Icon(Icons.Default.ArrowBack, "Back", tint = p.text) }
      Text("Connectors", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
    }
    Text("Let Nexa use your apps. You sign in on the service's own website.", color = p.muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = 10.dp))
    st.connectors.forEach { c ->
      val shape = rs(16)
      val on = c.tools.isNotEmpty()
      Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(shape).background(p.surface).border(1.dp, p.line, shape).padding(14.dp)) {
        Text(c.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Text(if (on) "Connected · ${c.tools.size} tools" else "Sign in needed", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
        Text("When Nexa wants to use it", color = p.muted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf("ask" to "Ask", "always" to "Always", "never" to "Never").forEach { (k, label) ->
            val sel = c.perm == k
            Text(label, color = if (sel) p.onAccent else p.text, fontSize = 14.sp, modifier = Modifier.clip(rs(40)).background(if (sel) p.accent else p.bg)
              .border(1.dp, if (sel) p.accent else p.line, rs(40)).pressable { st.setPerm(c, k) }.padding(horizontal = 16.dp, vertical = 8.dp))
          }
        }
        Row(Modifier.padding(top = 6.dp)) {
          TextButton({ st.connect(c.id) }, contentPadding = PaddingValues(end = 16.dp)) { Text(if (on) "Sign in again" else "Sign in", color = p.text) }
          TextButton({ st.removeConn(c) }) { Text("Remove", color = androidx.compose.ui.graphics.Color(0xFFD94F4F)) }
        }
      }
    }
    Spacer(Modifier.height(8.dp))
    Text("Add a connector", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(12.dp))
    Field("Name", name) { name = it }
    Field("Address", url) { url = it }
    Row { listOf("Notion" to "https://mcp.notion.com/mcp", "Linear" to "https://mcp.linear.app/mcp").forEach { (n, u) ->
      TextButton({ name = n; url = u }, contentPadding = PaddingValues(end = 16.dp)) { Text(n, color = p.muted) } } }
    Spacer(Modifier.height(8.dp))
    Pill("Add connector") { st.addConn(name, url); name = ""; url = "" }
    Spacer(Modifier.height(24.dp))
  }
}

@Composable
fun SkillsScreen(st: AppState, back: () -> Unit) {
  val p = LocalPal.current
  var url by remember { mutableStateOf("") }
  var name by remember { mutableStateOf("") }
  var body by remember { mutableStateOf("") }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(back) { Icon(Icons.Default.ArrowBack, "Back", tint = p.text) }
      Text("Skills", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
    }
    Text("Skills are instructions Nexa follows. They never run code.", color = p.muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = 10.dp))
    st.skills.forEach { s ->
      val shape = rs(16)
      Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(shape).background(p.surface).border(1.dp, p.line, shape).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text(s.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            if (s.desc.isNotEmpty()) Text(s.desc, color = p.muted, fontSize = 13.sp, maxLines = 2, modifier = Modifier.padding(top = 2.dp))
          }
          Switch(s.on, { st.toggleSkill(s) })
        }
        TextButton({ st.removeSkill(s) }, contentPadding = PaddingValues(0.dp)) { Text("Remove", color = androidx.compose.ui.graphics.Color(0xFFD94F4F)) }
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
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(back) { Icon(Icons.Default.ArrowBack, "Back", tint = p.text) }
      Text("Activity log", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
      TextButton({ Log.clear() }) { Text("Clear", color = p.text) }
    }
    Text("Keys and sign-in tokens are never written here.", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
    val shape = rs(14)
    Column(Modifier.weight(1f).fillMaxWidth().clip(shape).background(p.surface).border(1.dp, p.line, shape).verticalScroll(rememberScrollState(), reverseScrolling = true).padding(14.dp)) {
      if (Log.lines.isEmpty()) Text("Nothing yet.", color = p.muted, fontSize = 13.sp)
      Log.lines.forEach { Text(it, color = p.text, fontSize = 12.sp, lineHeight = 18.sp, fontFamily = FontFamily.Monospace) }
    }
  }
}
