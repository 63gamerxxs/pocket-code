package com.nexaai.app

import androidx.compose.animation.animateContentSize
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** What the phone shared when the assistant was opened (the text on screen), if the user allows it. */
object AssistBridge {
  var screen by mutableStateOf("")
  var seq by mutableIntStateOf(0)
  var startText by mutableStateOf("")
}

/**
 * Nexa as the phone's digital assistant. Pick it in Android settings, Default apps, Digital assistant app. Then holding the
 * home button (or your phone's assistant gesture) opens Nexa the way Google Assistant or Siri open. Hey Nexa works while
 * Nexa is the chosen assistant.
 */
class NexaAssistService : VoiceInteractionService() {
  private val ui = android.os.Handler(android.os.Looper.getMainLooper())
  private var reco: SpeechRecognizer? = null
  private var active = false
  private var lastHit = 0L

  override fun onReady() { super.onReady(); inst = this; wakeSync() }
  override fun onShutdown() { stopWake(); if (inst === this) inst = null; super.onShutdown() }

  private fun wakeSync() {
    val on = Holder.s?.wakeOn ?: getSharedPreferences("nexa", MODE_PRIVATE).getBoolean("wakeOn", false)
    val mic = checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
    if (on && mic && !active) { active = true; listen() } else if (!(on && mic) && active) stopWake()
  }
  private fun stopWake() { active = false; try { reco?.destroy() } catch (e: Exception) { }; reco = null }
  private val re = Regex("(?i)\\b(?:hey|hi|okay|ok|hello)[ ,]+(?:nexa|nexus|nexia|nexsa|next a)\\b[ ,.]*(.*)")

  private fun listen() {
    if (!active) return
    try { reco?.destroy() } catch (e: Exception) { }
    reco = SpeechRecognizer.createSpeechRecognizer(this)
    fun hit(t: String?): Boolean {
      if (!active) return false
      val m = re.find(t.orEmpty()) ?: return false
      val now = System.currentTimeMillis(); if (now - lastHit < 4000) return true
      lastHit = now
      val rest = m.groupValues[1].trim(); stopWake()
      ui.post { try { showSession(Bundle().apply { putString("text", rest) }, 0) } catch (e: Exception) { } }
      ui.postDelayed({ wakeSync() }, 20000)
      return true
    }
    reco!!.setRecognitionListener(object : RecognitionListener {
      override fun onResults(b: Bundle?) { if (!hit(b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()) && active) ui.postDelayed({ listen() }, 400) }
      override fun onPartialResults(b: Bundle?) { hit(b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()) }
      override fun onError(e: Int) { if (active) ui.postDelayed({ listen() }, if (e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 3000 else 900) }
      override fun onReadyForSpeech(p: Bundle?) {}; override fun onBeginningOfSpeech() {}; override fun onRmsChanged(r: Float) {}; override fun onBufferReceived(b: ByteArray?) {}; override fun onEndOfSpeech() {}
      override fun onEvent(t: Int, b: Bundle?) {}
    })
    reco!!.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, Holder.s?.store?.lang?.ifBlank { null } ?: java.util.Locale.getDefault().toLanguageTag()).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true))
  }

  companion object {
    @Volatile private var inst: NexaAssistService? = null
    fun wakeChanged() { inst?.let { s -> s.ui.post { s.stopWake(); s.wakeSync() } } }
  }
}

class NexaAssistSessionService : VoiceInteractionSessionService() {
  override fun onNewSession(args: Bundle?): VoiceInteractionSession = NexaSession(this)
}

class NexaSession(private val c: android.content.Context) : VoiceInteractionSession(c) {
  override fun onShow(args: Bundle?, showFlags: Int) {
    super.onShow(args, showFlags)
    AssistBridge.screen = ""; AssistBridge.startText = args?.getString("text").orEmpty(); AssistBridge.seq++
    try { startAssistantActivity(Intent(c, AssistActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)) } catch (e: Exception) { try { c.startActivity(Intent(c, AssistActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e2: Exception) { } }
    hide()
  }

  @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
  override fun onHandleAssist(data: Bundle?, structure: android.app.assist.AssistStructure?, content: android.app.assist.AssistContent?) {
    super.onHandleAssist(data, structure, content)
    if (structure == null || Holder.s?.assistScreen == false) return
    val sb = StringBuilder()
    fun walk(n: android.app.assist.AssistStructure.ViewNode?, depth: Int) {
      if (n == null || sb.length > 6000 || depth > 40 || n.visibility != android.view.View.VISIBLE) return
      val cls = n.inputType and android.text.InputType.TYPE_MASK_CLASS; val v = n.inputType and android.text.InputType.TYPE_MASK_VARIATION
      val secret = (cls == android.text.InputType.TYPE_CLASS_TEXT && (v == android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD || v == android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD || v == android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)) || (cls == android.text.InputType.TYPE_CLASS_NUMBER && v == android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD)
      if (secret) return
      val t = n.text?.toString() ?: n.contentDescription?.toString()
      if (!t.isNullOrBlank()) sb.append(t.trim().take(300)).append('\n')
      for (i in 0 until n.childCount) walk(n.getChildAt(i), depth + 1)
    }
    for (i in 0 until structure.windowNodeCount) { val w = structure.getWindowNodeAt(i); if (w.title?.toString()?.contains("Nexa") == true) continue; walk(w.rootViewNode, 0) }
    AssistBridge.screen = Safety.redact(sb.toString().take(6000))
  }
}

/** Android requires assistants to declare a recognition service; Nexa does its own listening inside its panel. */
class NexaRecognitionStub : RecognitionService() {
  override fun onStartListening(i: Intent?, c: Callback?) { try { c?.error(SpeechRecognizer.ERROR_CLIENT) } catch (e: Exception) { } }
  override fun onCancel(c: Callback?) {}
  override fun onStopListening(c: Callback?) {}
}

class AssistActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
    Engine.boot(applicationContext)
    val st = Holder.s ?: AppState(Store(applicationContext), applicationContext).also { Holder.s = it }
    setContent { NexaTheme(st.themeMode) { AssistUi(st) { finish() } } }
  }
  override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); AssistBridge.seq++ }
  override fun onStop() { super.onStop() }
  override fun onDestroy() { AssistBridge.screen = ""; super.onDestroy() }
}

@Composable
private fun Orb(mode: String, level: Float, size: androidx.compose.ui.unit.Dp) {
  val t = rememberInfiniteTransition(label = "orb")
  val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(if (mode == "thinking") 2200 else 7000, easing = LinearEasing)), label = "spin")
  val pulse by t.animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(if (mode == "speaking") 700 else 1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
  val amp by animateFloatAsState(if (mode == "listening") 1f + level * 0.5f else if (mode == "idle") 0.9f else pulse, tween(160), label = "amp")
  Canvas(Modifier.size(size)) {
    val c = Offset(this.size.width / 2, this.size.height / 2); val r = this.size.minDimension / 2 * 0.62f * amp
    val cols = listOf(Color(0xFF7C5CFF), Color(0xFF22C3E6), Color(0xFFEF5DA8))
    cols.forEachIndexed { i, col ->
      val a = Math.toRadians((spin + i * 120).toDouble()); val o = r * 0.38f
      val p = Offset(c.x + (Math.cos(a) * o).toFloat(), c.y + (Math.sin(a) * o).toFloat())
      drawCircle(Brush.radialGradient(listOf(col.copy(alpha = 0.95f), col.copy(alpha = 0f)), p, r * 1.5f), r * 1.5f, p)
    }
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.92f), Color(0xFFB9A8FF).copy(alpha = 0.55f), Color.Transparent), c, r * 0.9f), r * 0.9f, c)
  }
}

@Composable
fun AssistUi(st: AppState, close: () -> Unit) {
  val p = LocalPal.current
  val ctx = LocalContext.current
  val screenH = LocalConfiguration.current.screenHeightDp
  var phase by remember { mutableStateOf("idle") }
  var level by remember { mutableFloatStateOf(0f) }
  var heard by remember { mutableStateOf("") }
  var typing by remember { mutableStateOf(false) }
  var typed by remember { mutableStateOf("") }
  var useScreen by remember { mutableStateOf(true) }
  var started by remember { mutableStateOf(false) }
  var note by remember { mutableStateOf("") }
  val reco = remember { arrayOfNulls<SpeechRecognizer>(1) }

  fun stopListen() { try { reco[0]?.destroy() } catch (e: Exception) { }; reco[0] = null; if (phase == "listening") phase = "idle"; level = 0f }
  fun go(text: String, spoke: Boolean) {
    val t = text.trim(); if (t.isEmpty()) return
    if (st.busy) { note = "Nexa is still working on something. Wait or stop it first."; return }
    stopListen(); Speaker.stop(); note = ""
    if (!started) { st.newChat(""); started = true }
    val screen = AssistBridge.screen
    if (spoke) st.speakNext = true
    st.send((if (useScreen && screen.isNotBlank()) "The user is looking at this screen right now. Use it as context.\n<screen>\n" + screen + "\n</screen>\n\n" else "") + t)
    heard = t; typed = ""; typing = false
    try { ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) } catch (e: Exception) { }
    close()
  }
  fun listen() {
    if (ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) { note = "Allow the microphone for Nexa in the Assistant settings, or type instead."; typing = true; return }
    if (st.busy) return
    Speaker.stop(); stopListen(); note = ""; heard = ""; phase = "listening"
    val r = SpeechRecognizer.createSpeechRecognizer(ctx); reco[0] = r
    r.setRecognitionListener(object : RecognitionListener {
      override fun onResults(b: Bundle?) { val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull(); if (t.isNullOrBlank()) { phase = "idle"; note = "I didn't catch that. Tap the orb to try again." } else go(t, true) }
      override fun onError(e: Int) { phase = "idle"; level = 0f; if (e != SpeechRecognizer.ERROR_CLIENT) note = "I didn't catch that. Tap the orb to try again." }
      override fun onPartialResults(b: Bundle?) { b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { heard = it } }
      override fun onRmsChanged(v: Float) { level = ((v + 2f) / 12f).coerceIn(0f, 1f) }
      override fun onReadyForSpeech(p: Bundle?) {}; override fun onBeginningOfSpeech() {}; override fun onBufferReceived(b: ByteArray?) {}; override fun onEndOfSpeech() { level = 0f }
      override fun onEvent(t: Int, b: Bundle?) {}
    })
    r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, Holder.s?.store?.lang?.ifBlank { null } ?: java.util.Locale.getDefault().toLanguageTag()).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
  }
  val micAsk = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok -> if (ok) listen() else { typing = true; note = "Microphone is off. You can type instead." } }
  fun tapOrb() {
    if (phase == "listening") { stopListen(); return }
    if (st.busyHere) { st.stop(); return }
    if (Speaker.speaking) { Speaker.stop(); return }
    if (ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) micAsk.launch(android.Manifest.permission.RECORD_AUDIO) else listen()
  }
  // Open: listen right away, or answer the words that came with "Hey Nexa".
  LaunchedEffect(AssistBridge.seq) {
    val s = AssistBridge.startText; AssistBridge.startText = ""
    if (s.length > 2) go(s, true) else if (!st.busy) kotlinx.coroutines.delay(250).also { tapOrb() }
  }
  DisposableEffect(Unit) { onDispose { try { reco[0]?.destroy() } catch (e: Exception) { } } }
  val mode = if (phase == "listening") "listening" else if (st.busy) "thinking" else if (Speaker.speaking) "speaking" else "idle"
  val last = st.current.msgs.lastOrNull()?.takeIf { it.role == "assistant" && started }
  val fileRe = remember { Regex("\\[\\[file:(.+?)]]") }
  val answer = last?.text?.replace(fileRe, "")?.replace(Regex("\\[\\[img:.+?]]"), "")?.trim().orEmpty()
  val files = last?.text?.let { t -> fileRe.findAll(t).map { it.groupValues[1] }.distinct().toList() } ?: emptyList()
  var drag by remember { mutableFloatStateOf(0f) }
  val dragMod = Modifier.pointerInput(Unit) { detectVerticalDragGestures(onDragEnd = { if (drag > 140f) close(); drag = 0f }, onDragCancel = { drag = 0f }) { _, dy -> drag += dy } }

  Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.16f), Color.Black.copy(alpha = 0.58f)))).pointerInput(Unit) { detectTapGestures { close() } }) {
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 10.dp).pointerInput(Unit) { detectTapGestures { } }) {
      if (answer.isEmpty() && st.ask == null && !st.busy && mode == "idle" && !typing) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf("What can you do?", "Summarize my screen", "Set a timer for 10 minutes", "Research something for me", "Make a presentation about").forEach { s ->
            Text(s, color = p.text, fontSize = 14.sp, maxLines = 1, modifier = Modifier.clip(rs(40)).background(p.surface).pressable { if (s.endsWith("about") || s.startsWith("Research")) { typed = if (s.endsWith("about")) "Make a presentation about " else "Research "; typing = true } else go(s, false) }.padding(horizontal = 16.dp, vertical = 10.dp))
          }
        }
      }
      if (st.ask != null) {
        val a = st.ask!!
        Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(rs(32)).background(p.surface).animateContentSize(tween(260, easing = NxEase)).padding(20.dp)) {
          Text("Allow this?", color = p.muted, fontSize = 13.sp)
          Text(Work.describe(a.tool, org.json.JSONObject()).takeIf { a.conn != "Workspace" } ?: a.tool, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 4)
          Spacer(Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Allow once", color = p.onAccent, fontSize = 14.sp, modifier = Modifier.clip(rs(40)).background(p.accent).pressable { st.answer(0) }.padding(horizontal = 18.dp, vertical = 10.dp))
            Text("Deny", color = p.text, fontSize = 14.sp, modifier = Modifier.clip(rs(40)).background(p.card).pressable { st.answer(2) }.padding(horizontal = 18.dp, vertical = 10.dp))
          }
        }
      }
      if (answer.isNotEmpty() || st.busy || note.isNotEmpty()) {
        Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(rs(32)).background(p.surface).animateContentSize(tween(260, easing = NxEase))) {
          Box(Modifier.fillMaxWidth().then(dragMod).padding(top = 8.dp, bottom = 4.dp), contentAlignment = Alignment.Center) { Box(Modifier.width(38.dp).height(4.dp).clip(rs(4)).background(p.muted.copy(alpha = 0.5f))) }
          val sc = rememberScrollState()
          LaunchedEffect(answer.length) { if (st.busy) sc.animateScrollTo(sc.maxValue) }
          Column(Modifier.fillMaxWidth().heightIn(max = (screenH * 0.42f).dp).verticalScroll(sc).padding(start = 18.dp, end = 18.dp, bottom = 16.dp)) {
            if (heard.isNotBlank() && answer.isNotBlank()) Text(heard, color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
            if (answer.isNotEmpty()) MdText(answer) else if (st.busy) Text((st.activity ?: "Thinking") + "...", color = p.muted, fontSize = 16.sp)
            if (note.isNotEmpty()) Text(note, color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
            files.forEach { FileCard(it) }
            if (answer.isNotEmpty() && !st.busy) {
              val say = Speaker.speaking
              Row(Modifier.padding(top = 10.dp).clip(rs(40)).background(p.card).pressable { if (say) Speaker.stop() else Speaker.say(ctx, answer) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Lucide(if (say) "x" else "volume-2", p.text, 18.dp); Spacer(Modifier.width(8.dp)); Text(if (say) "Stop reading" else "Read aloud", color = p.text, fontSize = 14.sp)
              }
            }
          }
        }
      } else if (heard.isNotBlank() && phase == "listening") {
        Text(heard, color = Color.White, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp).fillMaxWidth())
      }
      androidx.compose.animation.AnimatedVisibility(typing, enter = androidx.compose.animation.fadeIn(tween(200)) + androidx.compose.animation.expandVertically(tween(260, easing = NxEase)), exit = androidx.compose.animation.fadeOut(tween(120)) + androidx.compose.animation.shrinkVertically(tween(200))) {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(rs(32)).background(p.surface).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
          Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
            if (typed.isEmpty()) Text("Ask Nexa", color = p.muted, fontSize = 16.sp)
            BasicTextField(typed, { typed = it }, Modifier.fillMaxWidth(), textStyle = TextStyle(color = p.text, fontSize = 16.sp), cursorBrush = SolidColor(p.accent), maxLines = 4)
          }
          Box(Modifier.size(42.dp).clip(rs(40)).background(if (typed.isNotBlank()) p.accent else p.muted.copy(alpha = 0.35f)).pressable { go(typed, false) }, contentAlignment = Alignment.Center) { Lucide("arrow-up", p.onAccent, 20.dp) }
        }
      }
      androidx.compose.animation.AnimatedVisibility(mode != "idle", enter = androidx.compose.animation.fadeIn(tween(200)), exit = androidx.compose.animation.fadeOut(tween(160))) {
        Text(when (mode) { "listening" -> "Listening"; "thinking" -> (st.activity ?: "Thinking"); else -> "Speaking" }, color = Color.White.copy(alpha = 0.85f), style = Type.secondary, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
      }
      Row(Modifier.fillMaxWidth().clip(rs(40)).background(p.surface).then(dragMod).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(rs(40)).background(p.card).pressable { typing = !typing; if (typing) stopListen() }, contentAlignment = Alignment.Center) { Lucide("message-square", p.text, 22.dp) }
        Spacer(Modifier.width(8.dp))
        if (AssistBridge.screen.isNotBlank()) Text(if (useScreen) "Screen on" else "Screen off", color = p.text, fontSize = 13.sp, modifier = Modifier.clip(rs(40)).background(p.surface).pressable { useScreen = !useScreen }.padding(horizontal = 14.dp, vertical = 10.dp))
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(76.dp).pressable { tapOrb() }, contentAlignment = Alignment.Center) { Orb(mode, level, 76.dp) }
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(48.dp).clip(rs(40)).background(p.card).pressable { ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); close() }, contentAlignment = Alignment.Center) { Lucide("external-link", p.text, 22.dp) }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(48.dp).clip(rs(40)).background(p.card).pressable { close() }, contentAlignment = Alignment.Center) { Lucide("x", p.text, 22.dp) }
      }
    }
    ChoiceDialog(st)
  }
}

/** The Assistant card in Tools: how to make Nexa the phone's assistant, and its options. */
@Composable
fun AssistantSettings(st: AppState) {
  val p = LocalPal.current
  val ctx = LocalContext.current
  val tone = if (p.dark) Color.White else Color.Black
  var tick by remember { mutableStateOf(0) }
  val mic = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { tick++ }
  val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
  DisposableEffect(lifecycle) { val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++ }; lifecycle.addObserver(o); onDispose { lifecycle.removeObserver(o) } }
  val micOk = remember(tick) { ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED }
  val isDefault = remember(tick) { try { (android.provider.Settings.Secure.getString(ctx.contentResolver, "assistant").orEmpty() + android.provider.Settings.Secure.getString(ctx.contentResolver, "voice_interaction_service").orEmpty()).contains(ctx.packageName) } catch (e: Exception) { false } }
  fun open(a: String): Boolean = try { ctx.startActivity(Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (e: Exception) { false }
  @Composable fun sw(title: String, sub: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f).padding(end = 12.dp)) { Text(title, color = p.text, fontSize = 16.sp); Text(sub, color = p.muted, fontSize = 12.sp, lineHeight = 17.sp) }
      Switch(on, change, colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = p.onAccent))
    }
  }
  Column(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.8f).dp).verticalScroll(rememberScrollState())) {
    Box(Modifier.size(52.dp).clip(rs(18)).background(androidx.compose.ui.graphics.lerp(p.bg, tone, 0.14f)), contentAlignment = Alignment.Center) { Lucide("mic", p.text, 28.dp) }
    Spacer(Modifier.height(14.dp))
    Text("Assistant", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium)
    Text("Hold the home button (or your phone's assistant gesture) and Nexa slides up over any app, like Google Assistant or Siri. Talk or type. Nexa can search, research, make files, set alarms and timers, open apps, and see your screen if you allow it.", color = p.muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = 10.dp))
    Text(if (isDefault) "Nexa is your default assistant." else "Nexa is not your default assistant yet.", color = if (isDefault) p.accent else p.muted, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(10.dp))
    Pill(if (isDefault) "Change default assistant" else "Make Nexa my assistant") { if (!open(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS) && !open(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) open(android.provider.Settings.ACTION_SETTINGS) }
    Text("In the list choose Digital assistant app, then Nexa. On some phones it is under Settings, Apps, Default apps. Turn on Use text from screen if you want Nexa to see what you are looking at.", color = p.muted, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 8.dp))
    Spacer(Modifier.height(8.dp))
    Text("Try it now", color = p.text, fontSize = 15.sp, modifier = Modifier.clip(rs(40)).background(p.card).pressable { st.assistDialog = false; ctx.startActivity(Intent(ctx, AssistActivity::class.java)) }.padding(horizontal = 18.dp, vertical = 10.dp))
    sw("Share screen text", "When you open Nexa from another app, Android hands Nexa the text on screen so you can ask about it. It is sent to your AI only with your question.", st.assistScreen) { st.saveAssistScreen(it) }
    sw("Speak replies", "Nexa reads its answer aloud. Spoken questions are always answered aloud.", st.voiceReply) { st.pickVoiceReply(it) }
    sw("Hey Nexa", "Say Hey Nexa to open Nexa without touching the phone. Only works while Nexa is your default assistant and the microphone is allowed. It listens continuously and uses battery; Android may play its listening sound.", st.wakeOn) { on ->
      if (on) { if (!micOk) mic.launch(android.Manifest.permission.RECORD_AUDIO); st.confirm("Hey Nexa", "While this is on, Nexa listens with the microphone all the time for the words Hey Nexa. Android's speech recognition does the listening, which may be processed by your speech provider such as Google. Nexa does not record or store audio. You can turn it off here at any time.", "Turn on") { st.saveWake(true) } } else st.saveWake(false)
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) { Text("Microphone", color = p.text, fontSize = 16.sp); Text(if (micOk) "Allowed" else "Not allowed", color = p.muted, fontSize = 12.sp) }
      Text(if (micOk) "Manage" else "Allow", color = p.onAccent, fontSize = 14.sp, modifier = Modifier.clip(rs(40)).background(p.accent).pressable { if (micOk) { try { ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { } } else mic.launch(android.Manifest.permission.RECORD_AUDIO) }.padding(horizontal = 16.dp, vertical = 9.dp))
    }
    TextButton({ st.assistDialog = false }, Modifier.fillMaxWidth()) { Text("Close", color = p.text) }
  }
}
