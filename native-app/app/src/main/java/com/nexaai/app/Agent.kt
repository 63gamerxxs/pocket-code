package com.nexaai.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CompletableDeferred
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** A question Nexa asks while working, shown as choices. */
class ChoiceReq(val question: String, val options: List<String>, val multi: Boolean, val answer: CompletableDeferred<String?>)

/** A card of one or a few questions Nexa asks while working, paged like the screenshots: "1 of 3", Skip, Next. */
class AskItem(val q: String, val options: List<String>, val multi: Boolean)
class AskManyReq(val items: List<AskItem>, val answer: CompletableDeferred<List<String?>>)


/** Free-licence picture search (Openverse). Results carry the author and licence so they can be credited. */
object ImageSearch {
  private val http = OkHttpClient.Builder().callTimeout(25, TimeUnit.SECONDS).build()
  fun run(q: String): String {
    if (q.isBlank()) return "Give a search query."
    val url = okhttp3.HttpUrl.Builder().scheme("https").host("api.openverse.org").addPathSegments("v1/images/").addQueryParameter("q", q.take(120)).addQueryParameter("page_size", "8").addQueryParameter("mature", "false").build()
    http.newCall(Request.Builder().url(url).header("User-Agent", "Nexa/1.0").build()).execute().use { r ->
      if (!r.isSuccessful) return "Image search failed (${r.code}). Try web_search for a source instead."
      val a = JSONObject(r.body?.string().orEmpty()).optJSONArray("results") ?: return "No images found."
      if (a.length() == 0) return "No images found. Try different words."
      val sb = StringBuilder("Free-licence images. Use download_file with the url, then credit the creator when the licence asks for it.\n")
      for (i in 0 until a.length()) {
        val o = a.getJSONObject(i)
        sb.append("\n${i + 1}. ${o.optString("title").take(80)}\n   url: ${o.optString("url")}\n   size: ${o.optInt("width")}x${o.optInt("height")}  licence: ${o.optString("license").uppercase()} ${o.optString("license_version")}  creator: ${o.optString("creator").ifEmpty { "unknown" }}\n   page: ${o.optString("foreign_landing_url")}")
      }
      return sb.toString()
    }
  }
}

/** Private notes Nexa looks up only when they would help. */
object MemoryTools {
  fun search(memory: String, q: String): String {
    val words = q.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length > 2 }
    val lines = memory.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) return "No saved notes."
    val ranked = lines.map { l -> l to words.count { l.lowercase().contains(it) } }.filter { it.second > 0 || words.isEmpty() }.sortedByDescending { it.second }.take(8)
    return if (ranked.isEmpty()) "Nothing relevant in memory." else ranked.joinToString("\n") { "- " + it.first }
  }
  /** Looks through every chat the person has had, newest first. */
  fun recall(chats: List<Chat>, q: String): String {
    val words = q.lowercase().split(Regex("[^\\p{L}0-9]+")).filter { it.length > 2 }
    if (words.isEmpty()) return ""
    val hits = mutableListOf<Pair<Int, String>>()
    for (c in chats) for (m in c.msgs) {
      val l = m.text.lowercase(); val sc = words.count { l.contains(it) }
      if (sc > 0 && m.role == "user") hits.add(sc to "[" + c.title.take(30) + "] " + m.text.replace("\n", " ").take(220))
    }
    return hits.sortedByDescending { it.first }.take(6).joinToString("\n") { "- " + it.second }
  }
  private val factWords = Regex("(?i)\\b(my name is|i prefer|remember that|remember this|from now on|always (?:use|reply|answer|write|call)|never (?:use|reply|answer|write)|call me|you are my|act as|be my|the spec is|requirements?:|the project is|(?:i|we) (?:like|love|want|prefer|need) .{0,40}(?:ui|design|style|look|theme|layout)|(?:now )?i like)\\b")
  /** Sentences in the person's own message that state something lasting about them. */
  fun facts(text: String): List<String> =
    text.split(Regex("(?<=[.!?\\n])\\s+")).map { it.trim() }.filter { it.length in 12..300 && !it.endsWith("?") && factWords.containsMatchIn(it) && !it.contains("http") }.take(4).map { if (Regex("(?i)\\b(ui|design|style|look|theme|layout)\\b").containsMatchIn(it) && Regex("(?i)\\b(i|we) (?:now )?(?:like|love|want|prefer|need)\\b").containsMatchIn(it)) "Design taste: $it" else it }
  fun add(memory: String, note: String): String? {
    val n = note.trim().replace("\n", " ").take(500); if (n.isEmpty()) return null
    val lines = memory.split("\n").filter { it.isNotBlank() }
    if (lines.any { it.equals(n, true) }) return memory
    // A new design taste replaces the old one.
    val keep = if (n.startsWith("Design taste:", true)) lines.filter { !it.startsWith("Design taste:", true) } else lines
    return (keep + n).takeLast(2000).joinToString("\n")
  }
}

data class Persona(val id: String, val label: String, val acts: String, val answers: String)
val Personas = listOf(
  Persona("balanced", "Balanced", "Friendly, capable and honest. Takes initiative on tasks and asks only when a choice really changes the result.", "Clear and well organised. Short for simple questions, thorough for hard ones."),
  Persona("concise", "Concise", "Direct and efficient. Gets on with the work.", "As short as possible. No filler, no restating the question, no long intros."),
  Persona("friendly", "Warm", "Warm, encouraging and patient, like a good friend who knows a lot.", "Conversational, plain words, light touches of humour when it fits."),
  Persona("expert", "Expert", "A senior specialist. Precise, careful about edge cases, explains trade-offs.", "Technical and complete, with reasoning and sources where useful."),
  Persona("coach", "Coach", "Motivating and practical. Breaks goals into steps and checks progress.", "Step by step, with a clear next action at the end.")
)

@Composable
fun ChoiceDialog(st: AppState) {
  val p = LocalPal.current
  val req = st.choice ?: return
  var picked by remember(req) { mutableStateOf(setOf<String>()) }
  var other by remember(req) { mutableStateOf("") }
  androidx.compose.ui.window.Dialog({ st.choose(null) }) {
    Column(Modifier.clip(rs(24)).background(p.surface).border(1.dp, p.line, rs(24)).padding(22.dp).verticalScroll(rememberScrollState())) {
      Text("Nexa has a question", color = p.muted, fontSize = 13.sp)
      Spacer(Modifier.height(Sp.xs))
      Text(req.question, color = p.text, fontSize = 19.sp, fontWeight = FontWeight.Medium, lineHeight = 26.sp)
      Spacer(Modifier.height(Sp.l))
      req.options.forEach { o ->
        val on = o in picked
        Text(o, color = if (on) p.onAccent else p.text, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().padding(bottom = Sp.s).clip(rs(16)).background(if (on) p.accent else p.card)
          .pressable { if (req.multi) picked = if (on) picked - o else picked + o else st.choose(o) }.padding(horizontal = Sp.l, vertical = Sp.m))
      }
      Spacer(Modifier.height(Sp.xs))
      Field("Something else", other) { other = it }
      if (req.multi || other.isNotBlank()) Pill("Send") { st.choose(((picked.toList()) + listOfNotNull(other.trim().ifEmpty { null })).joinToString(", ").ifEmpty { null }) }
      AppTextButton({ st.choose(null) }, Modifier.fillMaxWidth()) { Text("Skip", color = p.muted) }
    }
  }
}

@Composable
fun AskDialog(st: AppState) {
  val req = st.askMany ?: return
  val p = LocalPal.current
  var idx by remember(req) { mutableStateOf(0) }
  val answers = remember(req) { mutableStateListOf<String?>().also { l -> req.items.forEach { l.add(null) } } }
  var picked by remember(req, idx) { mutableStateOf(setOf<String>()) }
  var other by remember(req, idx) { mutableStateOf("") }
  fun commit(v: String?) { answers[idx] = v }
  fun finishOrNext() {
    commit(if (req.items[idx].multi) (picked.toList() + listOfNotNull(other.trim().ifEmpty { null })).joinToString(", ").ifEmpty { null } else answers[idx])
    if (idx < req.items.lastIndex) idx++ else { st.askMany = null; req.answer.complete(answers.toList()) }
  }
  androidx.compose.ui.window.Dialog({ commit(null); st.askMany = null; req.answer.complete(answers.toList()) }) {
    Column(Modifier.clip(rs(24)).background(p.surface).border(1.dp, p.line, rs(24)).padding(22.dp).verticalScroll(rememberScrollState())) {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        if (req.items.size > 1) Text("${idx + 1} of ${req.items.size}", color = p.muted, fontSize = 13.sp) else Text("Nexa has a question", color = p.muted, fontSize = 13.sp)
      }
      Spacer(Modifier.height(Sp.xs))
      Text(req.items[idx].q, color = p.text, fontSize = 19.sp, fontWeight = FontWeight.Medium, lineHeight = 26.sp)
      Spacer(Modifier.height(Sp.l))
      req.items[idx].options.forEach { o ->
        val on = o in picked
        Text(o, color = if (on) p.onAccent else p.text, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().padding(bottom = Sp.s).clip(rs(16)).background(if (on) p.accent else p.card)
          .pressable { if (req.items[idx].multi) picked = if (on) picked - o else picked + o else { commit(o); if (idx < req.items.lastIndex) idx++ else { st.askMany = null; req.answer.complete(answers.toList()) } } }.padding(horizontal = Sp.l, vertical = Sp.m))
      }
      Spacer(Modifier.height(Sp.xs))
      Field("Something else", other) { other = it }
      Spacer(Modifier.height(Sp.m))
      Row(horizontalArrangement = Arrangement.spacedBy(Sp.s)) {
        AppTextButton({ commit(null); if (idx < req.items.lastIndex) idx++ else { st.askMany = null; req.answer.complete(answers.toList()) } }) { Text("Skip", color = p.muted) }
        if (req.items[idx].multi || other.isNotBlank() || req.items.size > 1) Pill(if (idx < req.items.lastIndex) "Next" else "Done") { finishOrNext() }
      }
    }
  }
}

@Composable
fun BehaviorTab(st: AppState) {
  val p = LocalPal.current
  var acts by remember { mutableStateOf(st.personaActs) }
  var ans by remember { mutableStateOf(st.personaAnswers) }
  var sel by remember { mutableStateOf(st.personaPreset) }
  RunWherePicker(st)
  Spacer(Modifier.height(Sp.l))
  GroupCard { ChoiceRow(st, "plan", false, "check", "Plan first", "Nexa reads, shows a plan and waits for your approval before changing anything.") }
  Spacer(Modifier.height(Sp.l))
  var rules by remember { mutableStateOf(st.store.str("rules")) }
  var hooks by remember { mutableStateOf(st.store.str("hooks")) }
  FoldersSection(st)
  ScheduledSection(st)
  Spacer(Modifier.height(Sp.l))
  Text("Permission rules", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
  Text("One per line: deny shell_run rm *, ask web_fetch *, allow files_write notes/*. A deny always wins, then ask, then allow. Safety rules stay on either way.", color = p.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = Sp.xs, bottom = Sp.s))
  AppTextField(rules, { rules = it; st.store.setStr("rules", it) }, Modifier.fillMaxWidth(), label = "Rules", minHeight = 90.dp)
  Spacer(Modifier.height(Sp.l))
  Text("Hooks", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
  Text("One per line: before shell_run: nexa check, or after files_write: ls. They run in Nexa's limited shell inside the project. A failing before hook stops the action.", color = p.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = Sp.xs, bottom = Sp.s))
  AppTextField(hooks, { hooks = it; st.store.setStr("hooks", it) }, Modifier.fillMaxWidth(), label = "Hooks", minHeight = 90.dp)
  Spacer(Modifier.height(Sp.l))
  Text("Who Nexa is", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
  Text("Shape how Nexa acts and how it answers. This changes style only; Nexa's safety rules always stay on.", color = p.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = Sp.xs, bottom = Sp.m))
  val chipScroll = rememberScrollState()
  Row(Modifier.fillMaxWidth().horizontalScroll(chipScroll), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Personas.forEach { pr -> Chip(pr.label, sel == pr.id) { sel = pr.id; acts = pr.acts; ans = pr.answers; st.savePersona(pr.id, acts, ans) } }
    Chip("Custom", sel == "custom") { sel = "custom"; st.savePersona("custom", acts, ans) }
  }
  Spacer(Modifier.height(Sp.l))
  Text("How Nexa acts", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
  AppTextField(acts, { acts = it; sel = "custom"; st.savePersona("custom", acts, ans) }, Modifier.fillMaxWidth().padding(top = Sp.xs), label = "Personality, attitude, how proactive", minHeight = 90.dp)
  Spacer(Modifier.height(Sp.m))
  Text("How Nexa answers", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
  AppTextField(ans, { ans = it; sel = "custom"; st.savePersona("custom", acts, ans) }, Modifier.fillMaxWidth().padding(top = Sp.xs), label = "Length, tone, format, language", minHeight = 90.dp)
  Spacer(Modifier.height(Sp.l))
  Row(verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text("Show sources after research", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.text, fontSize = 16.sp); Text("A small window with the pages Nexa read opens when it finishes researching.", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.muted, fontSize = 13.sp) }
    AppToggle(st.researchWin, { st.saveResearchWin(it) })
  }
}


/** Reads Nexa's replies aloud. */
object Speaker {
  var speaking by androidx.compose.runtime.mutableStateOf(false)
  /** Which message (by its own key, e.g. a chat id + index) is currently playing, if any. Lets several Play buttons share one voice and know which of them is lit up. */
  var nowPlaying by androidx.compose.runtime.mutableStateOf<String?>(null)
  private val main = android.os.Handler(android.os.Looper.getMainLooper())
  private var tts: android.speech.tts.TextToSpeech? = null
  private var ready = false
  private var queued: Pair<String, String>? = null
  fun clean(t: String) = t.replace(Regex("\\[\\[img:.+?]]"), "").replace(Regex("```[\\s\\S]*?```"), " code omitted. ").replace(Regex("\\[([^]]+)]\\([^)]*\\)"), "$1").replace(Regex("https?://\\S+"), "link").replace(Regex("[*_#`>|]"), "").replace(Regex("\\s+"), " ").trim()
  fun say(ctx: android.content.Context, text: String, key: String = "r") {
    val t = clean(text).take(3500); if (t.isEmpty()) return
    nowPlaying = key
    if (tts == null) { queued = key to t; tts = android.speech.tts.TextToSpeech(ctx.applicationContext) { s -> if (s == android.speech.tts.TextToSpeech.SUCCESS) { ready = true; tts?.language = java.util.Locale.getDefault(); tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() { override fun onStart(id: String?) { main.post { speaking = true } }; override fun onDone(id: String?) { main.post { speaking = false; nowPlaying = null } }; @Deprecated("old") override fun onError(id: String?) { main.post { speaking = false; nowPlaying = null } } }); queued?.let { (k, s2) -> tts?.speak(s2, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, k); queued = null } } } }
    else if (ready) tts?.speak(t, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, key) else queued = key to t
  }
  fun stop() { queued = null; speaking = false; nowPlaying = null; try { tts?.stop() } catch (e: Exception) { } }
}
