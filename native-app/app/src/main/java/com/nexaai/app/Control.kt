package com.nexaai.app

import android.content.Context
import org.json.JSONObject
import java.io.File

/** Permission rules, one per line: "deny shell_run rm *", "ask web_fetch *", "allow files_write notes/*". A deny always wins, then ask, then allow. */
object Rules {
  fun lines(raw: String) = raw.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
  private fun glob(p: String, s: String): Boolean = Regex("^" + p.split("*").joinToString(".*") { Regex.escape(it) } + "$", RegexOption.IGNORE_CASE).matches(s)
  fun target(args: JSONObject): String = listOf("command", "cmd", "url", "path", "file", "name", "query").firstNotNullOfOrNull { k -> args.optString(k).takeIf { it.isNotBlank() } } ?: args.toString()
  /** Returns the kind and the rule line that matched, or null. */
  fun decide(raw: String, tool: String, args: JSONObject): Pair<String, String>? {
    val t = target(args); var ask: String? = null; var allow: String? = null
    for (l in lines(raw)) {
      val p = l.split(Regex("\\s+"), 3); if (p.size < 2) continue
      val kind = p[0].lowercase(); if (kind != "deny" && kind != "ask" && kind != "allow") continue
      if (!glob(p[1], tool)) continue
      val pat = p.getOrElse(2) { "*" }
      if (!glob(pat, t)) continue
      if (kind == "deny") return "deny" to l
      if (kind == "ask" && ask == null) ask = l
      if (kind == "allow" && allow == null) allow = l
    }
    return ask?.let { "ask" to it } ?: allow?.let { "allow" to it }
  }
}

/** Checkpoints: before Nexa changes a file, the old version is kept so /rewind can put it back. Shell commands are not tracked. */
object Checkpoint {
  private fun dir(ctx: Context, chat: String) = File(ctx.filesDir, "checkpoints/" + chat.replace(Regex("[^A-Za-z0-9_-]"), ""))
  private fun idx(d: File) = File(d, "index.json")
  /** Starts a new step for this chat. Keeps the last 5. */
  @Synchronized fun begin(ctx: Context, chat: String) {
    val d = dir(ctx, chat); d.mkdirs()
    val steps = (d.listFiles { f -> f.isDirectory }?.sortedBy { it.name } ?: emptyList())
    val n = (steps.lastOrNull()?.name?.toIntOrNull() ?: 0) + 1
    File(d, n.toString()).mkdirs()
    steps.dropLast(4).forEach { it.deleteRecursively() }
  }
  @Synchronized fun save(ctx: Context, chat: String, f: File) {
    try {
      val d = dir(ctx, chat); val cur = d.listFiles { x -> x.isDirectory }?.maxByOrNull { it.name.toIntOrNull() ?: 0 } ?: return
      val ix = File(cur, "index.json"); val j = if (ix.isFile) JSONObject(ix.readText()) else JSONObject()
      if (j.has(f.absolutePath)) return
      if (f.isFile && f.length() < 8_000_000) { val copy = File(cur, "f" + j.length()); f.copyTo(copy, true); j.put(f.absolutePath, copy.name) } else j.put(f.absolutePath, "")
      ix.writeText(j.toString())
    } catch (_: Exception) { }
  }
  /** Puts back every file changed in the latest step. Returns how many were restored or removed. */
  @Synchronized fun rewind(ctx: Context, chat: String): Int {
    val d = dir(ctx, chat); val steps = d.listFiles { x -> x.isDirectory }?.sortedBy { it.name.toIntOrNull() ?: 0 } ?: return 0
    for (s in steps.reversed()) {
      val ix = File(s, "index.json"); if (!ix.isFile) { s.deleteRecursively(); continue }
      val j = JSONObject(ix.readText()); var n = 0
      j.keys().forEach { path ->
        val t = File(path); val c = j.optString(path)
        try { if (c.isEmpty()) { if (t.isFile) { t.delete(); n++ } } else { t.parentFile?.mkdirs(); File(s, c).copyTo(t, true); n++ } } catch (_: Exception) { }
      }
      s.deleteRecursively(); return n
    }
    return 0
  }
}

/** Hooks, one per line: "before shell_run: nexa check" or "after files_write: ls". They run in the same limited shell as any command, inside the project folder. A failing before-hook stops the tool. */
object Hooks {
  private fun match(raw: String, when_: String, tool: String) = Rules.lines(raw).mapNotNull { l ->
    val m = Regex("^(before|after)\\s+(\\S+)\\s*:\\s*(.+)$", RegexOption.IGNORE_CASE).find(l) ?: return@mapNotNull null
    if (!m.groupValues[1].equals(when_, true)) return@mapNotNull null
    val g = m.groupValues[2]; if (g != "*" && g != tool) return@mapNotNull null
    m.groupValues[3].trim()
  }
  /** Runs matching hooks. Returns the output, and whether a hook failed. */
  fun run(raw: String, when_: String, tool: String, cwd: File): Pair<String, Boolean> {
    val cmds = match(raw, when_, tool).take(3); if (cmds.isEmpty()) return "" to false
    val out = StringBuilder(); var failed = false
    for (c in cmds) {
      if (Safety.shellBlocked(c) != null) { out.append("Hook blocked by safety: $c\n"); failed = true; continue }
      val code = try { Work.run(c, cwd, 30) { out.append(it.take(300)).append('\n') } } catch (e: Exception) { out.append("Hook failed: ${e.message}\n"); -1 }
      if (code != 0) failed = true
    }
    return Safety.redact(out.toString().take(1500)) to failed
  }
}
