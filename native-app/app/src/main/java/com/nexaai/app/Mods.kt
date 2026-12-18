package com.nexaai.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Output styles: a way of answering the person picks once. A style only changes how Nexa words things.
 * It is added to the system prompt below the safety rules, so it can never switch them off.
 */
object Styles {
  class S(val id: String, val name: String, val desc: String, val prompt: String)

  val builtin = listOf(
    S("default", "Default", "Nexa's normal way of answering", ""),
    S("concise", "Concise", "Short and direct, no filler", "Output style: concise. Give the answer first in as few words as possible. No preamble, no recap, no filler. Use a list only when the answer is a list. Still do the full work with your tools."),
    S("explain", "Explanatory", "Says why while it works", "Output style: explanatory. While you work and in your answer, add short Why notes for the choices you make, so the person learns how it is done. One or two sentences each."),
    S("learning", "Learning", "Teaches, and leaves small parts to you", "Output style: learning. Work like a teacher. Do the routine work yourself, but for one small meaningful piece (a function body, a decision) ask the person to try it first with ask_user, then give feedback. Explain ideas in plain words."),
    S("plain", "Plain words", "Simple words, short sentences", "Output style: plain words. Use common short words, short sentences and no jargon. If a technical word is needed, explain it in the same sentence."),
    S("terse", "Terse", "Fragments, fewest words", "Output style: terse. Short sentences of three to six words. No filler words. Result first. Fragments are fine.")
  )

  fun custom(store: Store): S? = store.str("style_custom").trim().takeIf { it.isNotEmpty() }?.let { S("custom", "Your own", "Written by you", "Output style set by the person: " + it.take(800)) }
  fun all(store: Store): List<S> = builtin + listOfNotNull(custom(store)) + Mods.styles()
  fun current(store: Store): S = all(store).firstOrNull { it.id == store.str("style", "default") } ?: builtin[0]
  /** Text added to the system prompt, or empty for the default style. */
  fun prompt(store: Store): String { val s = current(store); return if (s.prompt.isBlank()) "" else "\n\n" + s.prompt + "\nA style only changes your wording. It never changes the safety rules." }
}

/** Permission modes. One setting that decides how much Nexa may do before asking. */
object Modes {
  class M(val id: String, val name: String, val desc: String)
  val all = listOf(
    M("ask", "Ask first", "Asks before commands and publishing. Default."),
    M("plan", "Plan only", "Reads and researches, then shows a plan. Changes nothing until you approve."),
    M("auto", "Auto", "Runs commands in Nexa's workspace without asking. Publishing, folders and your deny and ask rules still stop it."),
    M("readonly", "Read only", "Nexa can look and search but cannot write files, run commands, publish or use connected apps.")
  )
  fun current(st: AppState): String = when {
    st.store.str("permmode") == "readonly" -> "readonly"
    st.flag("plan", false) -> "plan"
    !st.askOn -> "auto"
    else -> "ask"
  }
  fun readOnly(store: Store) = store.str("permmode") == "readonly"
}

/**
 * Mods, made of data only. A mod is one small JSON file: an accent colour, a band with buttons above the message box,
 * a status line, slash commands, deny and ask rules, an output style and a toast. Nothing in a mod is ever run as code.
 * Claude Code mods that carry code (a hooks module) are not run by Nexa.
 */
class Mod(
  val id: String, val name: String, val desc: String, val accent: Color?, val accentDark: Color?, val accentLight: Color?,
  val bandText: String, val buttons: List<Pair<String, String>>, val status: String, val commands: List<Cmds.C>,
  val rules: List<String>, val style: Styles.S?, val toast: String, val raw: String, val on: Boolean = true, val term: Term? = null
)

/** How the Nexa Code terminal looks. Data only: a mod can change these and nothing else. Null fields keep the app's own colours. */
class Term(val prompt: String = ">", val bullet: String = "*", val header: String = "Nexa Code", val size: Int = 13, val bg: Color? = null, val fg: Color? = null, val accent: Color? = null)

object Mods {
  val items = mutableStateListOf<Mod>()
  const val MAX = 12
  private val codeKeys = setOf("modules", "hooks", "script", "scripts", "exec", "command", "shell", "eval", "js", "code", "url", "run")
  private val hex = Regex("^#[0-9A-Fa-f]{6}$")

  private fun dir(ctx: Context) = File(ctx.filesDir, "mods").also { it.mkdirs() }
  private fun col(s: String): Color? = if (hex.matches(s)) Color(android.graphics.Color.parseColor(s)) else null

  fun load(ctx: Context, store: Store) {
    val list = ArrayList<Mod>()
    dir(ctx).listFiles()?.filter { it.extension == "json" }?.sortedBy { it.name }?.forEach { f ->
      try { parse(f.readText(), store.flag("mod_" + f.nameWithoutExtension, true)).first?.let { list.add(it) } } catch (_: Exception) { }
    }
    items.clear(); items.addAll(list)
  }

  /** Reads and checks a mod. Returns the mod, or the reason it was refused. */
  fun parse(rawIn: String, on: Boolean = true): Pair<Mod?, String?> {
    val raw = rawIn.trim()
    if (raw.length > 12000) return null to "That file is too big for a mod."
    val o = try { JSONObject(raw) } catch (e: Exception) { return null to "That is not valid JSON." }
    for (k in o.keys()) if (k.lowercase() in codeKeys) return null to "Mods here hold data only. Nexa never runs code from a mod, so \"$k\" is not allowed."
    val name = o.optString("name").trim()
    if (name.isEmpty() || name.length > 40) return null to "A mod needs a name of 1 to 40 characters."
    val id = slug(name).take(30)
    var accent: Color? = null; var aD: Color? = null; var aL: Color? = null
    o.optJSONObject("theme")?.let { t ->
      for (k in listOf("accent", "accentDark", "accentLight")) { val v = t.optString(k); if (v.isNotEmpty() && col(v) == null) return null to "Colours must look like #60A5FA." }
      accent = col(t.optString("accent")); aD = col(t.optString("accentDark")); aL = col(t.optString("accentLight"))
    }
    var bandText = ""; val buttons = ArrayList<Pair<String, String>>()
    o.optJSONObject("band")?.let { b ->
      bandText = b.optString("text").take(60)
      val arr = b.optJSONArray("buttons") ?: JSONArray()
      if (arr.length() > 6) return null to "A band holds at most 6 buttons."
      for (i in 0 until arr.length()) {
        val bo = arr.optJSONObject(i) ?: continue
        val l = bo.optString("label").trim(); val ins = bo.optString("insert")
        if (l.isEmpty() || l.length > 18) return null to "Button labels are 1 to 18 characters."
        if (ins.length > 300) return null to "A button inserts at most 300 characters."
        if (Safety.hasSecret(ins)) return null to "A button holds something that looks like a key. Remove it."
        buttons.add(l to ins)
      }
    }
    val status = o.optString("status").take(80)
    val cmds = ArrayList<Cmds.C>()
    o.optJSONArray("commands")?.let { arr ->
      if (arr.length() > 8) return null to "A mod holds at most 8 commands."
      for (i in 0 until arr.length()) {
        val co = arr.optJSONObject(i) ?: continue
        val n = co.optString("name").lowercase().trim(); val d = co.optString("desc").take(80); val pr = co.optString("prompt")
        if (!Regex("^[a-z0-9-]{2,20}$").matches(n)) return null to "Command names use a to z, 0 to 9 and dashes, 2 to 20 characters."
        if (Cmds.all.any { it.name == n }) return null to "/$n is already a Nexa command."
        if (pr.isBlank() || pr.length > 1500) return null to "/$n needs a prompt of up to 1500 characters."
        if (Safety.hasSecret(pr)) return null to "/$n holds something that looks like a key. Remove it."
        cmds.add(Cmds.C(n, "", d.ifBlank { "From the mod $name" }, "COMMAND /$n (from the mod $name). $pr"))
      }
    }
    val rules = ArrayList<String>()
    o.optJSONArray("rules")?.let { arr ->
      if (arr.length() > 10) return null to "A mod holds at most 10 rules."
      for (i in 0 until arr.length()) {
        val r = arr.optString(i).trim()
        if (r.length > 120) return null to "A rule is at most 120 characters."
        val kind = r.substringBefore(' ').lowercase()
        if (kind != "deny" && kind != "ask") return null to "A mod can only add deny and ask rules. Allow rules are not accepted from a mod."
        rules.add(r)
      }
    }
    var style: Styles.S? = null
    o.optJSONObject("style")?.let { s ->
      val sn = s.optString("name").trim(); val sp = s.optString("prompt")
      if (sn.isNotEmpty() && sp.isNotBlank()) {
        if (sn.length > 24 || sp.length > 800) return null to "A style has a name up to 24 and a prompt up to 800 characters."
        style = Styles.S("mod-$id", sn, "From the mod $name", "Output style: $sp")
      }
    }
    val toast = o.optJSONObject("toast")?.optString("onDone").orEmpty().take(60)
    var term: Term? = null
    o.optJSONObject("terminal")?.let { t ->
      for (k in listOf("bg", "fg", "accent")) { val v = t.optString(k); if (v.isNotEmpty() && col(v) == null) return null to "Terminal colours must look like #0B0F14." }
      val pr = t.optString("prompt", ">").ifBlank { ">" }; val bu = t.optString("bullet", "*").ifBlank { "*" }
      if (pr.length > 3 || bu.length > 2) return null to "The terminal prompt is up to 3 characters and the bullet up to 2."
      term = Term(pr, bu, t.optString("header", "Nexa Code").take(40), t.optInt("size", 13).coerceIn(11, 16), col(t.optString("bg")), col(t.optString("fg")), col(t.optString("accent")))
    }
    return Mod(id, name, o.optString("description").take(100), accent, aD, aL, bandText, buttons, status, cmds, rules, style, toast, raw, on, term) to null
  }

  /** Saves a mod from its text. Returns null when it worked, or the reason it did not. */
  fun install(ctx: Context, store: Store, raw: String): String? {
    val (m, err) = parse(raw)
    if (m == null) return err ?: "Could not read that mod."
    if (items.none { it.id == m.id } && items.size >= MAX) return "You can keep $MAX mods. Remove one first."
    return try { File(dir(ctx), m.id + ".json").writeText(m.raw); store.setFlag("mod_" + m.id, true); load(ctx, store); null } catch (e: Exception) { "Could not save the mod." }
  }
  fun remove(ctx: Context, store: Store, id: String) { try { File(dir(ctx), "$id.json").delete() } catch (_: Exception) { }; load(ctx, store) }
  fun toggle(ctx: Context, store: Store, id: String, v: Boolean) { store.setFlag("mod_$id", v); load(ctx, store) }

  private fun live() = items.filter { it.on }
  fun commands(): List<Cmds.C> = live().flatMap { it.commands }
  fun rules(): String = live().flatMap { it.rules }.joinToString("\n")
  fun styles(): List<Styles.S> = live().mapNotNull { it.style }
  fun accentFor(dark: Boolean): Color? = live().firstNotNullOfOrNull { if (dark) it.accentDark ?: it.accent else it.accentLight ?: it.accent }
  fun statusLine(): String = live().map { it.status }.filter { it.isNotBlank() }.joinToString("  ·  ")
  fun bands(): List<Mod> = live().filter { it.bandText.isNotBlank() || it.buttons.isNotEmpty() }
  fun term(): Term = live().firstNotNullOfOrNull { it.term } ?: Term()
  fun doneToast(): String? = live().map { it.toast }.firstOrNull { it.isNotBlank() }

  const val EXAMPLE = "{\n  \"name\": \"Focus\",\n  \"description\": \"Quick buttons and a calmer accent\",\n  \"theme\": { \"accentDark\": \"#60A5FA\", \"accentLight\": \"#2563EB\" },\n  \"band\": { \"text\": \"Focus\", \"buttons\": [\n    { \"label\": \"Plan\", \"insert\": \"/plan \" },\n    { \"label\": \"Fix\", \"insert\": \"/fix \" },\n    { \"label\": \"Research\", \"insert\": \"/research \" }\n  ] },\n  \"status\": \"Focus mod on\",\n  \"commands\": [ { \"name\": \"review\", \"desc\": \"Review my last change\", \"prompt\": \"Review the files you changed in this chat. List bugs first, then small improvements.\" } ],\n  \"rules\": [ \"ask shell_run rm *\" ],\n  \"terminal\": { \"prompt\": \"$\", \"bullet\": \">\", \"header\": \"Focus Code\", \"accent\": \"#60A5FA\", \"size\": 13 },\n  \"toast\": { \"onDone\": \"Done\" }\n}"
}

/** The band above the message box: goal progress and the buttons of active mods. A button only types text into the box. */
@Composable
fun ModBand(st: AppState, chatId: String, onInsert: (String) -> Unit) {
  val p = LocalPal.current
  val bands = Mods.bands(); val status = Mods.statusLine(); val goal = st.goals[chatId]; val code = st.codeChats[chatId] == true
  if (bands.isEmpty() && status.isBlank() && goal == null && !code) return
  Column(Modifier.fillMaxWidth().padding(horizontal = Sp.l, vertical = Sp.xs)) {
    if (goal != null) Row(Modifier.fillMaxWidth().padding(bottom = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
      Lucide("flag", p.muted, 16.dp); Spacer(Modifier.width(Sp.s))
      Text("Goal: " + goal.cond.take(70) + "  ·  turn " + goal.turns + " of " + AppState.GOAL_MAX, color = p.muted, fontSize = 13.sp, maxLines = 2, modifier = Modifier.weight(1f))
      Text("Stop", color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(rs(40)).background(p.recess).pressable { st.clearGoal(chatId) }.padding(horizontal = Sp.m, vertical = Sp.xs))
    }
    if (code) Row(Modifier.fillMaxWidth().padding(bottom = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
      Lucide("terminal", p.muted, 16.dp); Spacer(Modifier.width(Sp.s))
      Text("Nexa Code is on: files, terminal and checks", color = p.muted, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
      Text("Turn off", color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(rs(40)).background(p.recess).pressable { st.toggleCode() }.padding(horizontal = Sp.m, vertical = Sp.xs))
    }
    bands.forEach { m ->
      Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (m.bandText.isNotBlank()) Text(m.bandText, color = p.muted, fontSize = 13.sp, maxLines = 1)
        m.buttons.forEach { (l, ins) -> Text(l, color = p.text, fontSize = 14.sp, maxLines = 1, modifier = Modifier.clip(rs(40)).background(p.recess).pressable { onInsert(ins) }.padding(horizontal = Sp.m, vertical = Sp.s)) }
      }
    }
    if (status.isNotBlank()) Text(status, color = p.muted, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = Sp.xs))
  }
}

/** Settings: permission mode, output style and mods. */
@Composable
fun ControlSection(st: AppState) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  var tick by remember { mutableStateOf(0) }
  val mode = remember(tick, st.askOn, st.flags.size) { Modes.current(st) }
  val style = remember(tick) { Styles.current(st.store).id }
  var custom by remember { mutableStateOf(st.store.str("style_custom")) }
  SectionTitle("Permission mode")
  Text("How much Nexa may do before it asks. Your deny and ask rules always apply.", color = p.muted, style = Type.secondary, modifier = Modifier.padding(horizontal = Sp.xs, vertical = Sp.xs))
  GroupCard {
    Modes.all.forEach { m ->
      ActionRow(if (m.id == "readonly") "lock" else if (m.id == "plan") "eye" else if (m.id == "auto") "zap" else "shield-check", m.name, m.desc, trailing = { if (mode == m.id) Lucide("check", p.text, 20.dp) }) { st.pickPermMode(m.id); tick++ }
    }
  }
  SectionTitle("Output style")
  Text("Changes how Nexa words its answers. It never changes the safety rules.", color = p.muted, style = Type.secondary, modifier = Modifier.padding(horizontal = Sp.xs, vertical = Sp.xs))
  GroupCard {
    Styles.all(st.store).forEach { s ->
      ActionRow("type", s.name, s.desc, trailing = { if (style == s.id) Lucide("check", p.text, 20.dp) }) { st.store.setStr("style", s.id); tick++ }
    }
  }
  Spacer(Modifier.height(Sp.s))
  AppTextField(custom, { custom = it.take(800); st.store.setStr("style_custom", custom) }, Modifier.fillMaxWidth(), label = "Your own style (optional)", placeholder = "For example: friendly, one example for every idea", minHeight = 72.dp)
  ModsSection(st, ctx) { tick++ }
}

@Composable
private fun ModsSection(st: AppState, ctx: Context, changed: () -> Unit) {
  val p = LocalPal.current
  var paste by remember { mutableStateOf(false) }
  var text by remember { mutableStateOf("") }
  var err by remember { mutableStateOf<String?>(null) }
  val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { u ->
    if (u != null) {
      val raw = try { ctx.contentResolver.openInputStream(u)?.use { s -> String(s.readBytes()).take(13000) }.orEmpty() } catch (e: Exception) { "" }
      val r = Mods.install(ctx, st.store, raw); if (r != null) st.notice = r else { st.notice = "Mod added"; changed() }
    }
  }
  SectionTitle("Mods")
  Text("A mod changes Nexa's look and shortcuts with a small data file: accent colour, a button band, a status line, slash commands, deny and ask rules, an output style. Nexa never runs code from a mod. Claude Code mods that carry code are not run here.", color = p.muted, style = Type.secondary, modifier = Modifier.padding(horizontal = Sp.xs, vertical = Sp.xs))
  GroupCard {
    Mods.items.toList().forEach { m ->
      ActionRow("puzzle", m.name, m.desc.ifBlank { m.commands.size.toString() + " command(s), " + m.rules.size + " rule(s)" }, trailing = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          AppToggle(m.on, { v -> Mods.toggle(ctx, st.store, m.id, v); changed() })
          AppIconButton({ Mods.remove(ctx, st.store, m.id); changed() }) { Lucide("trash", DangerRed, 18.dp) }
        }
      })
    }
    ActionRow("plus", "Add from a file", "A .json mod file. It is only read.") { pick.launch(arrayOf("application/json", "text/plain", "*/*")) }
    ActionRow("sparkles", "Paste a mod", "Or start from the example") { text = ""; err = null; paste = true }
  }
  if (paste) AppDialog(onDismissRequest = { paste = false }, title = { Text("Add a mod") },
    text = {
      Column {
        AppTextField(text, { text = it.take(12000); err = null }, Modifier.fillMaxWidth(), placeholder = "{ \"name\": \"My mod\", ... }", minHeight = 160.dp)
        err?.let { Text(it, color = p.err, style = Type.secondary, modifier = Modifier.padding(top = Sp.s)) }
        Text("Use example", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = Sp.s).clip(rs(40)).background(p.recess).pressable { text = Mods.EXAMPLE; err = null }.padding(horizontal = Sp.m, vertical = Sp.s))
      }
    },
    confirmButton = { AppTextButton({ val r = Mods.install(ctx, st.store, text); if (r == null) { paste = false; st.notice = "Mod added"; changed() } else err = r }) { Text("Add") } },
    dismissButton = { AppTextButton({ paste = false }) { Text("Cancel") } })
}


/** Nexa Code: the chat drawn as a terminal. Monospace, a prompt before what you typed, one line per action Nexa took. A mod can restyle it. */
@Composable
fun CodeTerminal(st: AppState, c: Chat, state: androidx.compose.foundation.lazy.LazyListState) {
  val p = LocalPal.current
  val t = Mods.term()
  val fg = t.fg ?: p.text; val acc = t.accent ?: p.accent; val dim = fg.copy(alpha = 0.55f)
  val mono = androidx.compose.ui.text.font.FontFamily.Monospace
  val fs = t.size.sp; val lh = (t.size + 7).sp
  val busy = st.busyHere
  val mode = Modes.current(st)
  androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize().background(t.bg ?: p.bg), state = state, contentPadding = PaddingValues(horizontal = Sp.l, vertical = Sp.m), verticalArrangement = Arrangement.spacedBy(Sp.m)) {
    item(key = "head") {
      Column {
        Text(t.header, color = acc, fontFamily = mono, fontSize = fs, fontWeight = FontWeight.Bold)
        Text("mode: " + mode + "   model: " + st.model.substringAfterLast('/').ifBlank { "auto" }, color = dim, fontFamily = mono, fontSize = (t.size - 1).sp)
      }
    }
    items(c.msgs.size, key = { it }) { i ->
      val m = c.msgs[i]
      val last = i == c.msgs.lastIndex
      if (m.role == "user") {
        val body = m.text.replace(Regex("\\[\\[img:.+?]]"), "").replace(Regex("(?s)\n*File: [^\n]+\n```\n.*?\n```"), "").trim()
        Row { Text(t.prompt + " ", color = acc, fontFamily = mono, fontSize = fs, lineHeight = lh, fontWeight = FontWeight.Bold); Text(body, color = fg, fontFamily = mono, fontSize = fs, lineHeight = lh) }
      } else Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        m.trace.filter { it.kind != "links" }.forEach { s ->
          val run = s.state == "run" && busy && last
          val bad = s.state == "err" || s.state == "error"
          Row {
            Text(t.bullet + " ", color = if (bad) p.err else if (run) acc else dim, fontFamily = mono, fontSize = fs, lineHeight = lh)
            Text(s.title, color = if (run) fg else dim, fontFamily = mono, fontSize = fs, lineHeight = lh, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
          }
        }
        if (m.text.isNotBlank()) Text(m.text.trim(), color = fg, fontFamily = mono, fontSize = fs, lineHeight = lh, modifier = Modifier.fadeInLtr("t$i", enabled = busy && last))
        else if (busy && last && m.trace.none { it.state == "run" }) Text(t.bullet + " " + (st.activity ?: "Thinking") + "_", color = acc, fontFamily = mono, fontSize = fs, lineHeight = lh)
      }
    }
  }
}
