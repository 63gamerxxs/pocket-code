package com.nexaai.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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

  val rec = remember { if (SpeechRecognizer.isRecognitionAvailable(ctx)) SpeechRecognizer.createSpeechRecognizer(ctx) else null }
  DisposableEffect(Unit) { onDispose { rec?.destroy() } }
  var cycle by remember { mutableStateOf(0) }

  // recogniser loop
  LaunchedEffect(granted, muted, cycle) {
    if (!granted || muted || rec == null) return@LaunchedEffect
    rec.setRecognitionListener(object : RecognitionListener {
      override fun onResults(b: Bundle?) {
        val s = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        if (s.isNotBlank()) { heard = s; newText.value = s } else cycle++
      }
      override fun onPartialResults(b: Bundle?) { b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { heard = it } }
      override fun onError(e: Int) { if (e != SpeechRecognizer.ERROR_RECOGNIZER_BUSY) cycle++ }
      override fun onReadyForSpeech(b: Bundle?) {}
      override fun onBeginningOfSpeech() { if (speaking.value) { tts[0]?.stop(); speaking.value = false } }
      override fun onRmsChanged(r: Float) {}
      override fun onBufferReceived(b: ByteArray?) {}
      override fun onEndOfSpeech() {}
      override fun onEvent(t: Int, b: Bundle?) {}
    })
    delay(350)
    rec.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
    if (mode == "starting") mode = "listening"
  }

  // a finished sentence becomes an instruction; speaking over Nexa interrupts it, and working is stopped for the new instruction
  LaunchedEffect(newText.value) {
    val s = newText.value ?: return@LaunchedEffect
    newText.value = null
    tts[0]?.stop(); speaking.value = false
    if (st.busy) { st.stop(); var w = 0; while (st.busy && w++ < 40) delay(50) }
    mode = "thinking"
    st.send(s)
    cycle++
  }

  // speak the reply when it finishes
  LaunchedEffect(st.busy) {
    if (st.busy) { mode = "thinking"; return@LaunchedEffect }
    if (mode != "thinking") return@LaunchedEffect
    val reply = st.current.msgs.lastOrNull()?.takeIf { it.role == "assistant" }?.text.orEmpty()
    val say = speakable(reply)
    if (say.isNotEmpty() && ttsReady) { speaking.value = true; mode = "speaking"; tts[0]?.speak(say.take(3500), TextToSpeech.QUEUE_FLUSH, null, "nexa") ; var w = 0; while (tts[0]?.isSpeaking == true && w++ < 2400) delay(100); speaking.value = false }
    mode = "listening"
  }

  val inf = rememberInfiniteTransition(label = "orb")
  val pulse by inf.animateFloat(1f, 1.14f, infiniteRepeatable(tween(if (mode == "thinking") 700 else 1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
  val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "spin")

  Column(Modifier.fillMaxSize().background(Color(0xFF0B0B10)).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Spacer(Modifier.height(24.dp))
    Text("Call with Nexa", color = Color(0xFFEDEDF2), fontSize = 18.sp, fontWeight = FontWeight.Medium)
    Text(err ?: if (rec == null) "Speech recognition isn't available on this phone." else when (mode) { "thinking" -> st.activity ?: "Working"; "speaking" -> "Speaking, talk to interrupt"; "listening" -> if (muted) "Muted" else "Listening"; else -> "Connecting" }, color = Color(0xFF9A9AAD), fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp), textAlign = TextAlign.Center)
    Spacer(Modifier.height(28.dp))
    Box(Modifier.size(170.dp).graphicsLayer { scaleX = pulse; scaleY = pulse; rotationZ = spin }.clip(CircleShape).background(Brush.sweepGradient(listOf(Color(0xFF7C4DFF), Color(0xFFB388FF), Color(0xFF3D2A8C), Color(0xFF7C4DFF)))).pressable { tts[0]?.stop(); speaking.value = false; if (mode == "speaking") mode = "listening" })
    Spacer(Modifier.height(18.dp))
    if (heard.isNotBlank()) Text(heard, color = Color(0xFFEDEDF2), fontSize = 16.sp, textAlign = TextAlign.Center, maxLines = 3)
    Spacer(Modifier.height(18.dp))
    Text("Live work", color = Color(0xFF9A9AAD), fontSize = 13.sp, modifier = Modifier.align(Alignment.Start).padding(bottom = 8.dp))
    val files = remember(st.current.msgs.lastOrNull()?.text) { Regex("\\[\\[file:(.+?)]]").findAll(st.current.msgs.joinToString("\n") { it.text }).map { it.groupValues[1] }.distinct().toList().takeLast(3) }
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
      items(st.steps.toList().takeLast(8).reversed()) { s ->
        Text(s, color = Color(0xFFEDEDF2), fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(rs(14)).background(Color(0xFF181822)).padding(12.dp))
      }
      items(files) { f -> FileCard(f) }
    }
    Row(Modifier.padding(vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
      Box(Modifier.size(64.dp).clip(CircleShape).background(if (muted) Color(0xFFEDEDF2) else Color(0xFF232331)).pressable { muted = !muted; if (muted) rec?.stopListening() }, contentAlignment = Alignment.Center) { Lucide("mic", if (muted) Color(0xFF0B0B10) else Color(0xFFEDEDF2), 26.dp) }
      Box(Modifier.size(64.dp).clip(CircleShape).background(Color(0xFFD94F4F)).pressable { tts[0]?.stop(); rec?.cancel(); st.callOn = false }, contentAlignment = Alignment.Center) { Lucide("x", Color.White, 26.dp) }
    }
  }
}
