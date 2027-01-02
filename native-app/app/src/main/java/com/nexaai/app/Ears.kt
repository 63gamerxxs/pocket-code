package com.nexaai.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

/*
 * Nexa's own ears. Speech to text runs on the phone with Vosk (open source, Apache 2.0). Nothing you say is sent to Google or to
 * anyone else. The first time you use the microphone Nexa asks to download a small voice model (about 30 to 80 MB) once from
 * alphacephei.com, the Vosk project's site. After that the microphone works without internet.
 * The downloaded archive is treated as untrusted: it is unpacked into Nexa's private folder with path checks and size limits.
 */
object Ears {
  /** Every Session that isn't the always-on wake-word listener, so the mic can be force-stopped the instant the app leaves the foreground, never relying only on a composable's own disposal. */
  private val live = java.util.concurrent.CopyOnWriteArrayList<Session>()
  /** Cancels every tracked non-wake-word mic session right now. Call this from the app's onStop so voice calls and dictation never keep recording once the app is backgrounded or closed. */
  fun killAll() { live.toList().forEach { it.cancel() } }

  class Pack(val file: String, val label: String, val mb: Int)
  private val packs = mapOf(
    "en" to Pack("vosk-model-small-en-us-0.15", "English", 40), "es" to Pack("vosk-model-small-es-0.42", "Spanish", 39),
    "fr" to Pack("vosk-model-small-fr-0.22", "French", 41), "de" to Pack("vosk-model-small-de-0.15", "German", 45),
    "ru" to Pack("vosk-model-small-ru-0.22", "Russian", 45), "pt" to Pack("vosk-model-small-pt-0.3", "Portuguese", 31),
    "it" to Pack("vosk-model-small-it-0.22", "Italian", 48), "nl" to Pack("vosk-model-small-nl-0.22", "Dutch", 39),
    "tr" to Pack("vosk-model-small-tr-0.3", "Turkish", 35), "vi" to Pack("vosk-model-small-vn-0.4", "Vietnamese", 32),
    "zh" to Pack("vosk-model-small-cn-0.22", "Chinese", 42), "ja" to Pack("vosk-model-small-ja-0.22", "Japanese", 48),
    "hi" to Pack("vosk-model-small-hi-0.22", "Hindi", 42), "ko" to Pack("vosk-model-small-ko-0.22", "Korean", 82),
    "pl" to Pack("vosk-model-small-pl-0.22", "Polish", 50), "ca" to Pack("vosk-model-small-ca-0.4", "Catalan", 42),
    "fa" to Pack("vosk-model-small-fa-0.42", "Farsi", 53), "uk" to Pack("vosk-model-small-uk-v3-nano", "Ukrainian", 73),
    "cs" to Pack("vosk-model-small-cs-0.4-rhasspy", "Czech", 44)
  )
  private const val MAX_ZIP = 400L * 1024 * 1024
  private const val MAX_OUT = 700L * 1024 * 1024

  /** Set when the person must say yes to a download. The dialog in the app root shows it. */
  var prompt by mutableStateOf<Pack?>(null)
  var fellBack by mutableStateOf(false)
  var progress by mutableFloatStateOf(-1f)
  var failure by mutableStateOf<String?>(null)
  private var after: (() -> Unit)? = null

  private fun langCode(): String {
    val l = Holder.s?.store?.lang?.ifBlank { null } ?: java.util.Locale.getDefault().language
    return l.substringBefore('-').substringBefore('_').lowercase()
  }
  fun pack(): Pack = packs[langCode()] ?: packs.getValue("en")
  private fun dir(ctx: Context, p: Pack) = File(File(ctx.filesDir, "vosk"), p.file)
  fun ready(ctx: Context): Boolean = File(dir(ctx, pack()), "am").isDirectory

  /** Runs [go] now if the voice model is there; otherwise asks once to download it, then runs [go]. */
  fun bundled(ctx: Context, p: Pack): Boolean = p.file == "vosk-model-small-en-us-0.15" && try { ctx.assets.open("vosk-model-en.zip").close(); true } catch (e: Exception) { false }
  fun ensure(ctx: Context, go: () -> Unit) {
    if (ready(ctx)) { go(); return }
    val bp = pack()
    if (bundled(ctx, bp)) {
      // English ships inside the app, so there is nothing to ask or download. It is unpacked once, offline.
      val app = ctx.applicationContext
      CoroutineScope(Dispatchers.IO).launch {
        val err = try { download(app, bp); null } catch (e: Exception) { e.message ?: "The voice model could not be unpacked." }
        Handler(Looper.getMainLooper()).post { if (err != null) { fellBack = false; failure = err; prompt = bp } else go() }
      }
      return
    }
    fellBack = packs[langCode()] == null; failure = null; progress = -1f; after = go; prompt = pack()
  }
  fun cancelPrompt() { prompt = null; after = null; progress = -1f }
  fun accept(ctx: Context) {
    val p = prompt ?: return; val app = ctx.applicationContext
    progress = 0f; failure = null
    CoroutineScope(Dispatchers.IO).launch {
      val err = try { download(app, p); null } catch (e: Exception) { e.message ?: "The download failed." }
      Handler(Looper.getMainLooper()).post {
        if (err != null) { failure = err; progress = -1f }
        else { val go = after; prompt = null; after = null; progress = -1f; go?.invoke() }
      }
    }
  }

  private fun download(ctx: Context, p: Pack) {
    val tmp = File(ctx.cacheDir, p.file + ".zip")
    if (bundled(ctx, p)) { ctx.assets.open("vosk-model-en.zip").use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }; progress = 0.85f }
    else {
    val c = java.net.URL("https://alphacephei.com/vosk/models/" + p.file + ".zip").openConnection() as java.net.HttpURLConnection
    c.connectTimeout = 15000; c.readTimeout = 30000
    if (c.responseCode != 200) throw java.io.IOException("The voice model site answered " + c.responseCode + ". Try again later.")
    val total = c.contentLengthLong
    if (total > MAX_ZIP) throw java.io.IOException("The voice model is larger than expected, so it was not downloaded.")
    c.inputStream.use { ins -> tmp.outputStream().use { out ->
      val b = ByteArray(64 * 1024); var done = 0L
      while (true) {
        val n = ins.read(b); if (n < 0) break
        done += n; if (done > MAX_ZIP) throw java.io.IOException("The voice model is larger than expected, so it was stopped.")
        out.write(b, 0, n); if (total > 0) progress = (done.toFloat() / total * 0.85f).coerceIn(0f, 0.85f)
      }
    } }
    }
    val root = File(ctx.filesDir, "vosk"); root.mkdirs()
    val part = File(root, p.file + ".part"); part.deleteRecursively(); part.mkdirs()
    val base = part.canonicalPath + File.separator
    var written = 0L; var entries = 0
    java.util.zip.ZipInputStream(tmp.inputStream().buffered()).use { z ->
      while (true) {
        val e = z.nextEntry ?: break
        if (++entries > 4000) throw java.io.IOException("The voice model archive is not valid.")
        val rel = e.name.replace('\\', '/').substringAfter('/', "")
        if (rel.isEmpty()) continue
        val dest = File(part, rel)
        if (!dest.canonicalPath.startsWith(base)) throw java.io.IOException("The voice model archive is not safe, so it was not used.")
        if (e.isDirectory) { dest.mkdirs(); continue }
        dest.parentFile?.mkdirs()
        dest.outputStream().use { o ->
          val b = ByteArray(64 * 1024)
          while (true) { val n = z.read(b); if (n < 0) break; written += n; if (written > MAX_OUT) throw java.io.IOException("The voice model is larger than expected."); o.write(b, 0, n) }
        }
        progress = (0.85f + 0.15f * (entries / 200f).coerceAtMost(1f))
      }
    }
    tmp.delete()
    if (!File(part, "am").isDirectory) { part.deleteRecursively(); throw java.io.IOException("The voice model archive was not what Nexa expected.") }
    val fin = dir(ctx, p); fin.deleteRecursively(); if (!part.renameTo(fin)) throw java.io.IOException("Nexa could not save the voice model.")
  }

  @Volatile private var model: Model? = null
  @Volatile private var modelName = ""
  /** Turns an audio file (m4a, mp3, wav, ogg, aac) into text on the phone with the offline model. Nothing is uploaded. Capped at 20 minutes. */
  fun transcribe(ctx: Context, uri: android.net.Uri): String? {
    if (!ready(ctx)) return null
    val ex = android.media.MediaExtractor()
    try {
      ex.setDataSource(ctx, uri, null)
      val ti = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
      ex.selectTrack(ti); val fmt = ex.getTrackFormat(ti)
      val dec = android.media.MediaCodec.createDecoderByType(fmt.getString(android.media.MediaFormat.KEY_MIME)!!)
      dec.configure(fmt, null, null, 0); dec.start()
      var sr = fmt.getInteger(android.media.MediaFormat.KEY_SAMPLE_RATE); var ch = fmt.getInteger(android.media.MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
      val rec = Recognizer(load(ctx), 16000f); val out = StringBuilder(); val info = android.media.MediaCodec.BufferInfo()
      var inDone = false; var outDone = false; var pos = 0.0; val chunk = ByteArray(8000); var fill = 0; val limitUs = 20L * 60 * 1_000_000
      fun feed(b: Byte, c: Byte) { chunk[fill++] = b; chunk[fill++] = c; if (fill >= chunk.size) { fill = 0; if (rec.acceptWaveForm(chunk, chunk.size)) out.append(text(rec.result, "text")).append(' ') } }
      while (!outDone) {
        if (!inDone) {
          val ib = dec.dequeueInputBuffer(5000)
          if (ib >= 0) {
            val n = ex.readSampleData(dec.getInputBuffer(ib)!!, 0)
            if (n < 0 || ex.sampleTime > limitUs) { dec.queueInputBuffer(ib, 0, 0, 0, android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true } else { dec.queueInputBuffer(ib, 0, n, ex.sampleTime, 0); ex.advance() }
          }
        }
        val ob = dec.dequeueOutputBuffer(info, 5000)
        if (ob == android.media.MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { val nf = dec.outputFormat; sr = nf.getInteger(android.media.MediaFormat.KEY_SAMPLE_RATE); ch = nf.getInteger(android.media.MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1) }
        else if (ob >= 0) {
          val bb = dec.getOutputBuffer(ob)!!.order(java.nio.ByteOrder.LITTLE_ENDIAN); val sh = bb.asShortBuffer(); val frames = sh.remaining() / ch
          val step = sr / 16000.0
          for (f in 0 until frames) {
            pos += 1.0
            if (pos >= step) { pos -= step; var sum = 0; for (c in 0 until ch) sum += sh.get(f * ch + c).toInt(); val v = (sum / ch).toShort().toInt(); feed((v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte()) }
          }
          dec.releaseOutputBuffer(ob, false)
          if (info.flags and android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
        }
      }
      out.append(text(rec.finalResult, "text")); rec.close(); dec.stop(); dec.release()
      return out.toString().replace(Regex("\\s+"), " ").trim().ifEmpty { null }
    } catch (e: Exception) { return null } finally { try { ex.release() } catch (e: Exception) {} }
  }
  private fun text(j: String, key: String) = try { JSONObject(j).optString(key) } catch (e: Exception) { "" }
  @Synchronized private fun load(ctx: Context): Model {
    val p = pack()
    model?.let { if (modelName == p.file) return it }
    try { org.vosk.LibVosk.setLogLevel(org.vosk.LogLevel.WARNINGS) } catch (e: Throwable) { }
    val m = Model(dir(ctx, p).absolutePath); model = m; modelName = p.file; return m
  }

  /**
   * One listening run. [continuous] keeps going until stopped (calls, wake word); otherwise it ends after the first finished sentence.
   * Callbacks come on the main thread. [onEnd] gets null when it ended normally, or a message.
   */
  class Session(private val ctx: Context, private val continuous: Boolean, private val onPartial: (String) -> Unit, private val onFinal: (String) -> Unit,
                private val onLevel: (Float) -> Unit, private val onEnd: (String?) -> Unit, private val isWakeWord: Boolean = false) {
    @Volatile private var run = true
    @Volatile private var finishNow = false
    private val ui = Handler(Looper.getMainLooper())
    fun start() { if (!isWakeWord) live.add(this); Thread { loop() }.also { it.isDaemon = true; it.name = "nexa-ears"; it.start() } }
    /** Stops and keeps what was heard so far. */
    fun finish() { finishNow = true }
    /** Stops and drops everything. The wake-word listener is exempt from the foreground kill-switch by design (that's the whole point of Hey Nexa): it only ever runs when the user explicitly turned it on and picked Nexa as their phone's assistant. */
    fun cancel() { run = false; live.remove(this) }

    private fun text(j: String, key: String) = try { JSONObject(j).optString(key) } catch (e: Exception) { "" }
    private fun loop() {
      var end: String? = null
      var ar: AudioRecord? = null; var rec: Recognizer? = null
      try {
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { ui.post { onEnd("Microphone is off for Nexa.") }; return }
        val m = load(ctx)
        val sr = 16000
        val min = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val a = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 16000) * 2)
        ar = a
        if (a.state != AudioRecord.STATE_INITIALIZED) { ui.post { onEnd("The microphone could not start. Another app may be using it.") }; return }
        val r = Recognizer(m, sr.toFloat()); rec = r
        a.startRecording()
        val buf = ShortArray(3200)
        val t0 = System.currentTimeMillis(); var heard = false; var last = ""
        var lastLevel = 0L
        while (run) {
          val n = a.read(buf, 0, buf.size); if (n <= 0) continue
          val now = System.currentTimeMillis()
          if (now - lastLevel > 60) {
            lastLevel = now; var s = 0.0; for (i in 0 until n) s += buf[i].toDouble() * buf[i]
            val lv = (Math.sqrt(s / n) / 32768.0 * 9.0).toFloat().coerceIn(0f, 1f); ui.post { onLevel(lv) }
          }
          if (r.acceptWaveForm(buf, n)) {
            val t = text(r.result, "text").trim(); last = ""
            if (t.isNotEmpty()) { heard = true; ui.post { onFinal(t) }; if (!continuous) break }
          } else {
            val p = text(r.partialResult, "partial").trim()
            if (p.isNotEmpty() && p != last) { last = p; heard = true; ui.post { onPartial(p) } }
          }
          if (finishNow) { val t = text(r.finalResult, "text").trim(); if (t.isNotEmpty()) ui.post { onFinal(t) } else end = "I didn't catch that."; break }
          if (!continuous && !heard && now - t0 > 9000) { end = "I didn't hear anything."; break }
          if (!continuous && now - t0 > 60000) break
        }
      } catch (e: Throwable) {
        end = "The voice model could not run: " + (e.message ?: e.javaClass.simpleName).take(80)
      } finally {
        try { ar?.stop() } catch (e: Exception) { }; try { ar?.release() } catch (e: Exception) { }; try { rec?.close() } catch (e: Throwable) { }
      }
      live.remove(this)
      if (run || end != null) ui.post { onEnd(end) } else ui.post { onEnd(null) }
    }
  }
}

/** The one-time download question. Shown from the app's root so every screen can ask it. */
@Composable
fun EarsDialog() {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val pk = Ears.prompt ?: return
  val busy = Ears.progress >= 0f
  AppDialog(onDismissRequest = { if (!busy) Ears.cancelPrompt() }, title = { Text("Download the voice model?") },
    text = { Column(verticalArrangement = Arrangement.spacedBy(Sp.s)) {
      Text("Nexa listens on your phone, not through Google. It needs a small ${pk.label} voice model, about ${pk.mb} MB, once. After that the microphone works without internet.", color = p.text, style = Type.body)
      if (Ears.fellBack) Text("There is no small model for your language, so the English one is used.", color = p.muted, style = Type.secondary)
      Text("It comes from alphacephei.com, the Vosk project. Wi-Fi is best.", color = p.muted, style = Type.secondary)
      if (busy) Text("Downloading: " + (Ears.progress * 100).toInt() + "%", color = p.text, style = Type.secondary)
      Ears.failure?.let { Text(it, color = DangerRed, style = Type.secondary) }
    } },
    confirmButton = { if (!busy) AppTextButton({ Ears.accept(ctx) }) { Text(if (Ears.failure != null) "Try again" else "Download") } },
    dismissButton = { if (!busy) AppTextButton({ Ears.cancelPrompt() }) { Text("Not now") } })
}

/** The glow at the bottom of a listening screen, in Nexa's sky blue. [level] makes it breathe with the voice. */
fun Modifier.nexaGlow(level: Float): Modifier = drawBehind {
  drawRect(Brush.radialGradient(listOf(Tone.sky.copy(alpha = 0.55f + 0.3f * level), Tone.sky.copy(alpha = 0.18f), Color.Transparent), center = Offset(size.width / 2f, size.height * 1.02f), radius = size.height * (0.62f + 0.12f * level)))
}

/** The circle in the middle: Nexa's colours in a slow gradient, swelling with the voice. */
@Composable
fun NexaOrb(size: androidx.compose.ui.unit.Dp, level: Float, modifier: Modifier = Modifier) {
  val inf = rememberInfiniteTransition(label = "orb")
  val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(8000, easing = LinearEasing)), label = "spin")
  val breathe by inf.animateFloat(1f, 1.05f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "br")
  val lv by animateFloatAsState(level, tween(90), label = "lv")
  Box(modifier.size(size).graphicsLayer { val s = breathe + 0.22f * lv; scaleX = s; scaleY = s }, contentAlignment = Alignment.Center) {
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.35f + 0.4f * lv; scaleX = 1.18f; scaleY = 1.18f }.clip(CircleShape).background(Brush.radialGradient(listOf(Tone.sky.copy(alpha = 0.6f), Color.Transparent))))
    Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = spin }.clip(CircleShape).background(Brush.sweepGradient(listOf(Tone.sky, Color(0xFFEDEDF2), Color(0xFF8FD0FB), Color(0xFFFFFFFF), Tone.sky))))
  }
}

/** Full screen listening view for dictation. Tap Done to keep what was heard, Cancel to drop it. */
@Composable
fun ListenOverlay(level: Float, heard: String, onDone: () -> Unit, onCancel: () -> Unit) {
  Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    Box(Modifier.fillMaxSize().background(Color(0xF20B0B10)).nexaGlow(level)) {
      Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = Sp.l), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        NexaOrb(150.dp, level)
        Spacer(Modifier.height(Sp.xl))
        Text(if (heard.isBlank()) "Listening" else "", color = Color(0xFF9A9AAD), fontSize = 15.sp)
        Column(Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState())) { Text(heard, color = Color(0xFFEDEDF2), fontSize = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
        Spacer(Modifier.weight(1.3f))
        Row(Modifier.padding(bottom = Sp.xl), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
          Text("Cancel", color = Color(0xFFEDEDF2), fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(CircleShape).background(Color(0x33FFFFFF)).pressable(onCancel).padding(horizontal = 28.dp, vertical = 14.dp))
          Text("Done", color = Color(0xFF0B0B10), fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(CircleShape).background(Color(0xFFEDEDF2)).pressable(onDone).padding(horizontal = 34.dp, vertical = 14.dp))
        }
      }
    }
  }
}
