package com.nexa.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Msg(val role: String, val text: String)
data class Chat(val id: String = UUID.randomUUID().toString(), val title: String = "New chat", val msgs: List<Msg> = emptyList())

const val POLICY_VERSION = "2026-12-03"

class Store(ctx: Context) {
  private val p = ctx.getSharedPreferences("nexa", Context.MODE_PRIVATE)
  var base: String get() = p.getString("base", "http://127.0.0.1:3001/v1")!!; set(v) = p.edit().putString("base", v.trim().trimEnd('/')).apply()
  var key: String get() = p.getString("key", "")!!; set(v) = p.edit().putString("key", v.trim()).apply()
  var model: String get() = p.getString("model", "auto")!!; set(v) = p.edit().putString("model", v.trim()).apply()
  var accent: Int get() = p.getInt("accent", 0); set(v) = p.edit().putInt("accent", v).apply()
  var name: String get() = p.getString("name", "")!!; set(v) = p.edit().putString("name", v.trim()).apply()
  var accepted: Boolean get() = p.getString("policy", "") == POLICY_VERSION; set(v) = p.edit().putString("policy", if (v) POLICY_VERSION else "").apply()

  fun loadChats(): List<Chat> = try {
    val a = JSONArray(p.getString("chats", "[]"))
    (0 until a.length()).map { i ->
      val o = a.getJSONObject(i); val m = o.getJSONArray("m")
      Chat(o.getString("id"), o.getString("t"), (0 until m.length()).map { Msg(m.getJSONObject(it).getString("r"), m.getJSONObject(it).getString("x")) })
    }
  } catch (e: Exception) { emptyList() }

  fun saveChats(list: List<Chat>) {
    val a = JSONArray()
    list.forEach { c ->
      val m = JSONArray(); c.msgs.forEach { m.put(JSONObject().put("r", it.role).put("x", it.text)) }
      a.put(JSONObject().put("id", c.id).put("t", c.title).put("m", m))
    }
    p.edit().putString("chats", a.toString()).apply()
  }

  fun wipe() { p.edit().clear().apply() }
}
