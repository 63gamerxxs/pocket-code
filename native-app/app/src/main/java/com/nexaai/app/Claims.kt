package com.nexaai.app

import org.json.JSONObject

/**
 * File claims for chats that work in the same project at the same time.
 * Keyed by chat id (titles can change or repeat). A claim expires after 20 minutes without use, and every claim
 * of a chat is dropped when its run ends, so a crashed or finished chat never locks a file.
 */
object Claims {
  private const val TTL = 20 * 60 * 1000L
  private fun file(pid: String) = java.io.File(java.io.File(Work.dirFor(pid), ".nexa").also { it.mkdirs() }, "claims.json")
  private fun load(pid: String): JSONObject = try { val f = file(pid); if (f.isFile) JSONObject(f.readText()) else JSONObject() } catch (e: Exception) { JSONObject() }
  private fun save(pid: String, o: JSONObject) { try { file(pid).writeText(o.toString()) } catch (e: Exception) {} }
  private fun live(e: JSONObject) = System.currentTimeMillis() - e.optLong("at") < TTL

  /** The title of whoever holds a live claim on this path, if it is not this chat. */
  @Synchronized fun owner(pid: String, chatId: String, path: String): String? {
    if (pid.isBlank() || path.isBlank()) return null
    val e = load(pid).optJSONObject(path) ?: return null
    return if (e.optString("chat") == chatId || !live(e)) null else e.optString("title", "another chat")
  }
  /** Takes the claim, or returns who holds it. Claiming again refreshes the time. */
  @Synchronized fun take(pid: String, chatId: String, title: String, path: String): String? {
    if (pid.isBlank() || path.isBlank()) return null
    val o = load(pid); val e = o.optJSONObject(path)
    if (e != null && e.optString("chat") != chatId && live(e)) return e.optString("title", "another chat")
    o.put(path, JSONObject().put("chat", chatId).put("title", title).put("at", System.currentTimeMillis()))
    val ks = o.keys().asSequence().toList(); for (k in ks) if (!live(o.getJSONObject(k))) o.remove(k)
    save(pid, o); return null
  }
  @Synchronized fun release(pid: String, chatId: String, path: String) {
    if (pid.isBlank()) return
    val o = load(pid); if (o.optJSONObject(path)?.optString("chat") == chatId) { o.remove(path); save(pid, o) }
  }
  @Synchronized fun releaseAll(pid: String, chatId: String) {
    if (pid.isBlank()) return
    val o = load(pid); val ks = o.keys().asSequence().toList(); var n = 0
    for (k in ks) if (o.getJSONObject(k).optString("chat") == chatId) { o.remove(k); n++ }
    if (n > 0) save(pid, o)
  }
  /** Who holds what right now, for the board. */
  @Synchronized fun summary(pid: String): String {
    val o = load(pid); val sb = StringBuilder()
    for (k in o.keys().asSequence().toList()) { val e = o.getJSONObject(k); if (live(e)) sb.append("- ").append(k).append(" held by ").append(e.optString("title")).append('\n') }
    return sb.toString().trim()
  }
}
