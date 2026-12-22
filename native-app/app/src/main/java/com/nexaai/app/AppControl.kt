package com.nexaai.app

import org.json.JSONArray
import org.json.JSONObject

/**
 * Lets Nexa change a short list of the app's own settings, start chats and make projects when the person asks.
 * Every change shows a plain approval first. Safety, keys, folders, connectors and legal settings are not on the list.
 */
object AppControl {
  val names = setOf("app_control")
  val keys = listOf("language", "effort", "model", "memory", "chime", "haptics", "style")

  fun defs(): List<JSONObject> {
    fun str(d: String) = JSONObject().put("type", "string").put("description", d)
    val props = JSONObject()
      .put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("get", "set", "new_chat", "new_project"))).put("description", "get lists the settings you may change. set changes one. new_chat opens an empty chat. new_project makes a project."))
      .put("key", str("Setting: " + keys.joinToString(", ")))
      .put("value", str("New value. language: a language name or code. effort: auto, low, medium or high. memory, chime, haptics: on or off."))
      .put("name", str("Project name for new_project"))
    return listOf(JSONObject().put("type", "function").put("function", JSONObject().put("name", "app_control")
      .put("description", "Change the Nexa app itself when the person asks: a few settings, a new chat or a new project. The person must approve each change. Security, keys, folders and connectors cannot be changed this way. It cannot control other apps or the screen.")
      .put("parameters", JSONObject().put("type", "object").put("properties", props).put("required", JSONArray(listOf("action"))))))
  }

  fun describe(a: JSONObject) = when (a.optString("action")) { "set" -> "Change setting " + a.optString("key"); "new_chat" -> "Open a new chat"; "new_project" -> "Make a project"; else -> "Read settings" }

  fun current(st: AppState): String = listOf(
    "language: " + (Languages.firstOrNull { it.first == st.lang }?.second ?: "not set"),
    "effort: " + st.effort, "model: " + st.model, "memory: " + (if (st.memOn) "on" else "off"),
    "chime: " + (if (st.flag("chime", true)) "on" else "off"), "haptics: " + (if (st.flag("haptics", true)) "on" else "off"),
    "style: " + Styles.current(st.store).id).joinToString("\n")

  private fun onOff(v: String) = when (v.trim().lowercase()) { "on", "true", "yes", "1" -> true; "off", "false", "no", "0" -> false; else -> null }

  /** Applies one approved change. Returns what happened. */
  fun apply(st: AppState, key: String, value: String): String {
    val v = value.trim()
    return when (key) {
      "language" -> { val l = Languages.firstOrNull { it.first.equals(v, true) || it.second.equals(v, true) } ?: return "Unknown language. Choose from: " + Languages.joinToString { it.second }; st.pickLang(l.first); "Language set to " + l.second }
      "effort" -> { if (v.lowercase() !in setOf("auto", "low", "medium", "high")) return "Effort must be auto, low, medium or high."; st.pickEffort(v.lowercase()); "Effort set to " + v.lowercase() }
      "model" -> { if (v.isBlank() || v.length > 80) return "Give a model name."; st.pickModel(v); "Model set to $v" }
      "memory" -> { val b = onOff(v) ?: return "Use on or off."; st.memOn = b; st.store.memOn = b; "Memory " + (if (b) "on" else "off") }
      "chime" -> { val b = onOff(v) ?: return "Use on or off."; st.setFlag("chime", b); "Chime " + (if (b) "on" else "off") }
      "haptics" -> { val b = onOff(v) ?: return "Use on or off."; st.setFlag("haptics", b); "Haptics " + (if (b) "on" else "off") }
      "style" -> { val sy = Styles.all(st.store).firstOrNull { it.id.equals(v, true) || it.name.equals(v, true) } ?: return "Unknown style. Choose from: " + Styles.all(st.store).joinToString { it.id }; st.store.setStr("style", sy.id); "Style set to " + sy.name }
      else -> "That setting cannot be changed here. Allowed: " + keys.joinToString()
    }
  }
}
