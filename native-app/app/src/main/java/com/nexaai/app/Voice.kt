package com.nexaai.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.util.Locale

/** Reads a reply aloud without code blocks, links or markup. */
fun speakable(t: String): String = t
  .replace(Regex("```[\\s\\S]*?```"), " code shown on screen. ")
  .replace(Regex("\\[\\[file:.+?]]"), " ")
  .replace(Regex("!?\\[([^\\]]*)]\\([^)]*\\)"), "$1")
  .replace(Regex("[*_`#>|~-]{1,}"), " ")
  .replace(Regex("\\s+"), " ").trim()

@Composable
fun VoiceCall(st: AppState) {
  val p = LocalPal.current
  val ctx = LocalContext.current
  var heard by remember { mutableStateOf("") }
  var mode by remember { mutableStateOf("starting") } // listening, thinking, speaking
  var muted by remember { mutableStateOf(false) }
  var err by remember { mutableStateOf<String?>(null) }
  var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
  val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; if (!it) err = "Microphone permission is needed for calls." }
  LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.RECORD_AUDIO) }

  var ttsReady by remember { mutableStateOf(false) }
  val tts = remember { arrayOfNulls<TextToSpeech>(1) }
  DisposableEffect(Unit) {
    tts[0] = TextToSpeech(ctx) { s -> if (s == TextToSpeech.SUCCESS) { tts[0]?.language = Holder.s?.store?.lang?.ifBlank { null }?.let { Locale.forLanguageTag(it) } ?: Locale.getDefault(); ttsReady = true } }
    onDispose { tts[0]?.stop(); tts[0]?.shutdown() }
  }
  val speaking = remember { mutableStateOf(false) }
  val newText = remember { mutableStateOf<String?>(null) }

  // Whatever assistant message was already last in this chat before the call started - so the call screen doesn't open showing an old reply from an earlier text conversation as if Nexa just said it.
  val beforeCallId = remember { st.current.msgs.lastOrNull()?.takeIf { it.role == "assistant" }?.id }
  var level by remember { mutableFloatStateOf(0f) }
  val sess = remember { arrayOfNulls<Ears.Session>(1) }
  val said = remember { mutableStateOf(setOf<String>()) }
  fun words(s: String) = s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 }
  // Nexa's own voice can reach the microphone. Words that match what Nexa is saying are ignored, so it never interrupts itself.
  fun echo(s: String): Boolean { val w = words(s); if (w.isEmpty()) return true; return speaking.value && w.count { it in said.value } * 10 >= w.size * 6 }
  fun pauseSpeech() { tts[0]?.stop(); speaking.value = false; if (mode == "speaking") mode = "listening" }
  fun begin() {
    if (sess[0] != null) return
    Ears.ensure(ctx) {
      if (sess[0] != null) return@ensure
      val s = Ears.Session(ctx, true,
        { pt -> if (!echo(pt)) { heard = pt; if (speaking.value && pt.length >= 3) pauseSpeech() } },
        { fin -> if (!echo(fin)) { heard = fin; newText.value = fin } },
        { lv -> level = lv },
        { e -> sess[0] = null; if (e != null) err = e })
      sess[0] = s; s.start(); if (mode == "starting") mode = "listening"
    }
  }
  DisposableEffect(Unit) { onDispose { sess[0]?.cancel(); sess[0] = null } }
  LaunchedEffect(granted, muted) {
    if (granted && !muted) begin() else { sess[0]?.cancel(); sess[0] = null; if (muted) level = 0f }
  }

  // a finished sentence becomes an instruction; speaking over Nexa interrupts it, and working is stopped for the new instruction
  LaunchedEffect(newText.value) {
    val s = newText.value ?: return@LaunchedEffect
    newText.value = null
    tts[0]?.stop(); speaking.value = false
    if (st.busy) { st.stop(); var w = 0; while (st.busy && w++ < 40) delay(50) }
    mode = "thinking"
    st.send(s)
  }

  // speak the reply when it finishes
  LaunchedEffect(st.busy) {
    if (st.busy) { mode = "thinking"; return@LaunchedEffect }
    if (mode != "thinking") return@LaunchedEffect
    val reply = st.current.msgs.lastOrNull()?.takeIf { it.role == "assistant" }?.text.orEmpty()
    val say = speakable(reply)
    if (say.isNotEmpty() && ttsReady) { said.value = words(say).toSet(); speaking.value = true; mode = "speaking"; tts[0]?.speak(say.take(3500), TextToSpeech.QUEUE_FLUSH, null, "nexa") ; var w = 0; while (tts[0]?.isSpeaking == true && w++ < 2400) delay(100); speaking.value = false }
    mode = "listening"
  }

  val lastAssistant = st.current.msgs.lastOrNull()?.takeIf { it.role == "assistant" }
  val reply = lastAssistant?.takeIf { it.id != beforeCallId }?.text.orEmpty().replace(Regex("\\[\\[(file|img):.+?]]"), "").let { Emoji.strip(it) }.trim()

  Box(Modifier.fillMaxSize().background(Color(0xFF0B0B10)).nexaGlow(level)) {
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = Sp.l), horizontalAlignment = Alignment.CenterHorizontally) {
    Spacer(Modifier.height(Sp.l))
    Text("Call with Nexa", color = Color(0xFFEDEDF2), fontSize = 18.sp, fontWeight = FontWeight.Medium)
    Text(err ?: when (mode) { "thinking" -> st.activity ?: "Working"; "speaking" -> "Speaking, talk to interrupt"; "listening" -> if (muted) "Muted" else "Listening"; else -> "Connecting" }, color = Color(0xFF9A9AAD), fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
    Spacer(Modifier.height(Sp.xl))
    NexaOrb(170.dp, if (mode == "speaking") 0.35f else level, Modifier.pressable { pauseSpeech() })
    Spacer(Modifier.height(Sp.l))
    if (heard.isNotBlank()) Text(heard, color = Color(0xFF9A9AAD), fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.fillMaxWidth())
    if (reply.isNotBlank()) {
      Spacer(Modifier.height(Sp.m))
      Column(Modifier.fillMaxWidth().heightIn(max = 200.dp).clip(rs(20)).background(Color(0x33181822)).verticalScroll(rememberScrollState()).padding(Sp.m)) {
        Text(reply, color = Color(0xFFEDEDF2), fontSize = 16.sp, lineHeight = 23.sp)
      }
    }
    Spacer(Modifier.height(Sp.m))
    Text("Live work", color = Color(0xFF9A9AAD), fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = Sp.s))
    val files = remember(st.current.msgs.lastOrNull()?.text) { Regex("\\[\\[file:(.+?)]]").findAll(st.current.msgs.joinToString("\n") { it.text }).map { it.groupValues[1] }.distinct().toList().takeLast(3) }
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
      items(st.steps.toList().takeLast(8).reversed()) { s ->
        Text(s, color = Color(0xFFEDEDF2), fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(bottom = Sp.s).clip(rs(14)).background(Color(0xFF181822)).padding(Sp.m))
      }
      items(files) { f -> FileCard(f) }
    }
    Row(Modifier.padding(vertical = Sp.l), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
      Box(Modifier.size(64.dp).clip(CircleShape).background(if (muted) Color(0xFFEDEDF2) else Color(0xFF232331)).pressable { muted = !muted }, contentAlignment = Alignment.Center) { Lucide("mic", if (muted) Color(0xFF0B0B10) else Color(0xFFEDEDF2), 26.dp) }
      Box(Modifier.size(64.dp).clip(CircleShape).background(Color(0xFFD94F4F)).pressable { tts[0]?.stop(); sess[0]?.cancel(); st.callOn = false }, contentAlignment = Alignment.Center) { Lucide("x", Color.White, 26.dp) }
    }
  }
  }
}
