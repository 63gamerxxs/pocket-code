package com.nexaai.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Step(val kind: String, val title: String, val detail: String = "", val state: String = "ok")
data class Msg(val role: String, val text: String, val trace: List<Step> = emptyList(), val ms: Long = 0L, val at: Long = System.currentTimeMillis(), val id: String = UUID.randomUUID().toString())
data class Chat(val id: String = UUID.randomUUID().toString(), val title: String = "New chat", val msgs: List<Msg> = emptyList(), val project: String = "")
data class Project(val id: String = UUID.randomUUID().toString().take(8), val name: String, val instructions: String = "")

const val POLICY_VERSION = "2026-12-26"

class Store(ctx: Context) {
  private val p = ctx.getSharedPreferences("nexa", Context.MODE_PRIVATE)
  var lockedChats: Set<String> get() = p.getStringSet("locked_chats", emptySet()) ?: emptySet(); set(v) = p.edit().putStringSet("locked_chats", v).apply()
  fun draft(id: String): String = p.getString("draft_$id", "") ?: ""
  fun setDraft(id: String, t: String) { if (t.isEmpty()) p.edit().remove("draft_$id").apply() else p.edit().putString("draft_$id", t).apply() }
  var providers: List<Provider> get() = providersFromJson(p.getString("providers", null)); set(v) = p.edit().putString("providers", providersToJson(v)).apply()
  var connectors: List<Connector> get() = connectorsFromJson(p.getString("connectors", null)); set(v) = p.edit().putString("connectors", connectorsToJson(v)).apply()
  var plugins: List<PluginRec> get() = pluginsFromJson(p.getString("plugins_v1", null)); set(v) = p.edit().putString("plugins_v1", pluginsToJson(v)).apply()
  var skills: List<Skill> get() = skillsFromJson(p.getString("skills", null)); set(v) = p.edit().putString("skills", skillsToJson(v)).apply()
  var seededSetupSkill: Boolean get() = p.getBoolean("seeded_setup_skill", false); set(v) = p.edit().putBoolean("seeded_setup_skill", v).apply()
  var allowedTools: Set<String> get() = p.getStringSet("allowed_tools", emptySet()) ?: emptySet(); set(v) = p.edit().putStringSet("allowed_tools", v).apply()
  var themeMode: Int get() = p.getInt("mode", 0); set(v) = p.edit().putInt("mode", v).apply()
  var flPass: String get() = Crypto.dec(p.getString("flPass", "")!!); set(v) = p.edit().putString("flPass", Crypto.enc(v)).apply()
  var lang: String get() = p.getString("lang", "")!!; set(v) = p.edit().putString("lang", v).apply()
  var runWhere: Int get() = p.getInt("runWhere", 0); set(v) = p.edit().putInt("runWhere", v).apply()
  var notify: Boolean get() = p.getBoolean("notify", false); set(v) = p.edit().putBoolean("notify", v).apply()
  var model: String get() = p.getString("model", "auto")!!; set(v) = p.edit().putString("model", v).apply()
  var effort: String get() = p.getString("effort", "auto")!!; set(v) = p.edit().putString("effort", v).apply()
  var about: String get() = p.getString("about", "")!!; set(v) = p.edit().putString("about", v).apply()
  var memory: String get() = p.getString("memory", "")!!; set(v) = p.edit().putString("memory", v).apply()
  var relatedOn: Boolean get() = p.getBoolean("relatedOn", true); set(v) = p.edit().putBoolean("relatedOn", v).apply()
  var memOn: Boolean get() = p.getBoolean("memOn", true); set(v) = p.edit().putBoolean("memOn", v).apply()
  var runningChat: String get() = p.getString("running", "") ?: ""; set(v) = p.edit().putString("running", v).commit().let { }
  var sent: Int get() = p.getInt("sent", 0); set(v) = p.edit().putInt("sent", v).apply()
  var replies: Int get() = p.getInt("replies", 0); set(v) = p.edit().putInt("replies", v).apply()
  private fun secret(k: String): String { val raw = p.getString(k, "").orEmpty(); if (raw.isEmpty()) return ""; val d = Crypto.dec(raw); if (d.isNotEmpty()) return d; p.edit().putString(k, Crypto.enc(raw)).apply(); return raw } // older versions stored these as plain text; encrypt on first read
  var ghToken: String get() = secret("ghToken"); set(v) = p.edit().putString("ghToken", Crypto.enc(v)).apply()
  var ghUser: String get() = p.getString("ghUser", "")!!; set(v) = p.edit().putString("ghUser", v).apply()
  var ghAsked: Boolean get() = p.getBoolean("ghAsked", false); set(v) = p.edit().putBoolean("ghAsked", v).apply()
  var vtKey: String get() = secret("vtKey"); set(v) = p.edit().putString("vtKey", Crypto.enc(v.trim())).apply()
  var vtOn: Boolean get() = p.getBoolean("vtOn", true); set(v) = p.edit().putBoolean("vtOn", v).apply()
  var askOn: Boolean get() = p.getBoolean("askOn", true); set(v) = p.edit().putBoolean("askOn", v).apply()
  var personaPreset: String get() = p.getString("pPreset", "balanced")!!; set(v) = p.edit().putString("pPreset", v).apply()
  var personaActs: String get() = p.getString("pActs", Personas[0].acts)!!; set(v) = p.edit().putString("pActs", v).apply()
  var personaAnswers: String get() = p.getString("pAns", Personas[0].answers)!!; set(v) = p.edit().putString("pAns", v).apply()
  var voiceReply: Boolean get() = p.getBoolean("voiceReply", false); set(v) = p.edit().putBoolean("voiceReply", v).apply()
  fun str(k: String, d: String = ""): String = p.getString("s_$k", d) ?: d
  fun setStr(k: String, v: String) { p.edit().putString("s_$k", v.take(4000)).apply() }
  fun flag(k: String, d: Boolean): Boolean = p.getBoolean("f_$k", d)
  fun setFlag(k: String, v: Boolean) { p.edit().putBoolean("f_$k", v).apply() }
  var fontPick: String get() = p.getString("fontPick", "")!!; set(v) = p.edit().putString("fontPick", v).apply()
  var researchWin: Boolean get() = p.getBoolean("researchWin", false); set(v) = p.edit().putBoolean("researchWin", v).apply()
  var assistScreen: Boolean get() = p.getBoolean("assistScreen", true); set(v) = p.edit().putBoolean("assistScreen", v).apply()
  var markets: String get() = p.getString("markets", "anthropics/skills\nmohitagw15856/pm-claude-skills")!!; set(v) = p.edit().putString("markets", v).apply()
  var wakeOn: Boolean get() = p.getBoolean("wakeOn", false); set(v) = p.edit().putBoolean("wakeOn", v).apply()
  var assistOn: Boolean get() = p.getBoolean("assistOn", false); set(v) = p.edit().putBoolean("assistOn", v).apply()
  var nameAsked: Boolean get() = p.getBoolean("nameAsked", false); set(v) = p.edit().putBoolean("nameAsked", v).apply()
  var name: String get() = p.getString("name", "")!!; set(v) = p.edit().putString("name", v.trim()).apply()
  var accepted: Boolean get() = p.getString("policy", "") == POLICY_VERSION; set(v) = p.edit().putString("policy", if (v) POLICY_VERSION else "").apply()

  fun loadChats(): List<Chat> = try {
    val a = JSONArray(p.getString("chats", "[]"))
    (0 until a.length()).map { i ->
      val o = a.getJSONObject(i); val m = o.getJSONArray("m")
      Chat(o.getString("id"), o.getString("t"), (0 until m.length()).map { m.getJSONObject(it).let { mo -> Msg(mo.getString("r"), mo.getString("x"), mo.optJSONArray("tr")?.let { ta -> (0 until ta.length()).map { k -> ta.getJSONObject(k).let { so -> Step(so.optString("k"), so.optString("t"), so.optString("d"), so.optString("s", "ok")) } } } ?: emptyList(), mo.optLong("ms", 0L), mo.optLong("at", 0L), mo.optString("id").ifBlank { UUID.randomUUID().toString() }) } }, o.optString("pj"))
    }
  } catch (e: Exception) { emptyList() }

  fun saveChats(list: List<Chat>) {
    val a = JSONArray()
    list.forEach { c ->
      val m = JSONArray(); c.msgs.forEach { m.put(JSONObject().put("r", it.role).put("x", it.text).put("id", it.id).apply { if (it.ms > 0) put("ms", it.ms); if (it.at > 0) put("at", it.at); if (it.trace.isNotEmpty()) put("tr", JSONArray().also { ta -> it.trace.takeLast(40).forEach { s -> ta.put(JSONObject().put("k", s.kind).put("t", s.title).put("d", s.detail.take(3000)).put("s", if (s.state == "run") "ok" else s.state)) } }) }) }
      a.put(JSONObject().put("id", c.id).put("t", c.title).put("m", m).put("pj", c.project))
    }
    p.edit().putString("chats", a.toString()).apply()
  }

  fun loadProjects(): List<Project> = try {
    val a = JSONArray(p.getString("projects", "[]"))
    (0 until a.length()).map { val o = a.getJSONObject(it); Project(o.getString("id"), o.getString("n"), o.optString("i")) }
  } catch (e: Exception) { emptyList() }
  fun saveProjects(l: List<Project>) {
    val a = JSONArray(); l.forEach { a.put(JSONObject().put("id", it.id).put("n", it.name).put("i", it.instructions)) }
    p.edit().putString("projects", a.toString()).apply()
  }

  fun wipe() { p.edit().clear().apply() }
}
