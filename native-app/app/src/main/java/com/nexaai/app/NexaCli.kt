package com.nexaai.app

import org.json.JSONObject

/**
 * Nexa's own commands. They work in the Shell window, in the shell tool Nexa uses, and (with a leading slash) in chat.
 * The package-manager style commands people know from other tools are understood too:
 *   nexa skills add owner/repo            npx skills add owner/repo            npx pm-claude-skills add
 *   nexa marketplace add owner/repo       /plugin marketplace add owner/repo   nexa skills find <words>
 * Only instructions are downloaded and saved. Scripts found in a repository are counted and never run.
 */
object NexaCli {
  val help = """Nexa commands
  nexa skills add <owner/repo[/folder] | github url>   download skills from GitHub
  nexa skills list | remove <name> | find <words>
  nexa plugin add <owner/repo>                          add a plugin's skills
  nexa marketplace add <owner/repo>                     register a GitHub marketplace
  nexa marketplace list | remove <owner/repo> | search <words>
  nexa download <url> [project]                         save a file into the workspace
  nexa mcp add <https url> [name] | list                connect an MCP server
Also understood: npx skills add owner/repo, npx pm-claude-skills add, and in chat /plugin marketplace add owner/repo."""

  private const val PM = "mohitagw15856/pm-claude-skills"

  fun matches(cmd: String): Boolean {
    val t = cmd.trim()
    return t == "nexa" || t.startsWith("nexa ") || Regex("^npx\\s+(?:-\\S+\\s+)*(skills|pm-claude-skills)(\\s|$)").containsMatchIn(t) || t.startsWith("/plugin") || t == "/skills" || t.startsWith("/marketplace")
  }

  /** Turns every accepted spelling into the same words. */
  private fun words(cmd: String): List<String> {
    val raw = cmd.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (raw.isEmpty()) return raw
    if (raw[0] == "npx") {
      val r = raw.drop(1).filterNot { it.startsWith("-") && !it.startsWith("--skill") && !it.startsWith("--list") || it.startsWith("--registry") }
      return when (r.firstOrNull()) {
        "pm-claude-skills" -> listOf("nexa", "skills") + (r.drop(1).ifEmpty { listOf("add") }.let { x -> if (x.size == 1 && x[0] == "add") listOf("add", PM) else x })
        else -> listOf("nexa") + r
      }
    }
    if (raw[0] == "/plugin" || raw[0] == "/plugins") {
      val r = raw.drop(1)
      return when {
        r.firstOrNull() == "marketplace" -> listOf("nexa") + r
        r.firstOrNull() == "install" -> listOf("nexa", "plugin", "add") + r.drop(1)
        r.isEmpty() -> listOf("nexa", "marketplace", "list")
        else -> listOf("nexa", "plugin") + r
      }
    }
    if (raw[0] == "/skills") return listOf("nexa", "skills") + raw.drop(1).ifEmpty { listOf("list") }
    if (raw[0] == "/marketplace") return listOf("nexa", "marketplace") + raw.drop(1)
    return raw
  }

  private fun source(s0: String): Triple<String, String, String>? {
    var s = s0.trim().removeSuffix("/").removeSuffix(".git")
    val u = Regex("^(?:https?://)?(?:www\\.)?github\\.com/([^/]+)/([^/#?]+?)(?:/tree/[^/]+(?:/(.*))?)?$").matchEntire(s)
    if (u != null) return Triple(u.groupValues[1], u.groupValues[2], u.groupValues[3])
    s = s.removePrefix("@")
    val m = Regex("^([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)(?:/(.+))?$").matchEntire(s) ?: return null
    return Triple(m.groupValues[1], m.groupValues[2], m.groupValues[3])
  }

  /** Runs one command and sends its lines to [say]. Blocks until done, so call it off the main thread. */
  fun run(cmd: String, say: (String) -> Unit): Boolean {
    val st = Holder.s ?: run { say("Nexa isn't ready yet."); return true }
    val w = words(cmd)
    if (w.firstOrNull() != "nexa") return false
    val a = w.getOrNull(1) ?: "help"; val b = w.getOrNull(2)
    try {
      when {
        a == "help" || a == "--help" -> say(help)
        a in setOf("skills", "skill", "plugin", "plugins") -> when (b) {
          "add", "install", "i" -> add(st, w.drop(3).filter { !it.startsWith("--") }.firstOrNull(), w.indexOf("--skill").let { if (it > 0) w.getOrNull(it + 1) else null }, say)
          "list", "ls", null -> say(if (st.skills.isEmpty()) "No skills installed. Try: nexa skills add owner/repo" else st.skills.joinToString("\n") { "  " + it.id + (if (it.on) "" else "  (off)") + (if (it.desc.isNotBlank()) "  - " + it.desc.take(70) else "") })
          "remove", "rm", "uninstall" -> { val n = w.getOrNull(3).orEmpty(); val s = st.skills.firstOrNull { it.id == n || it.name.equals(n, true) }; if (s == null) say("No skill called $n") else { st.removeSkill(s); say("Removed ${s.name}") } }
          "find", "search" -> find(st, w.drop(3).joinToString(" "), say)
          else -> if (b != null && source(b) != null) add(st, b, null, say) else say("Try: nexa skills add owner/repo")
        }
        a == "marketplace" || a == "market" -> when (b) {
          "add" -> { val x = source(w.getOrNull(3).orEmpty()); if (x == null) say("Use owner/repo or a GitHub address.") else { val id = x.first + "/" + x.second; st.addMarket(id); say("Marketplace added: $id") } }
          "remove", "rm" -> { val id = w.getOrNull(3).orEmpty(); st.removeMarket(id); say("Removed $id") }
          "search", "find" -> find(st, w.drop(3).joinToString(" "), say)
          else -> say(st.markets.joinToString("\n") { "  $it" })
        }
        a == "download" || a == "get" -> {
          val url = w.getOrNull(2); if (url == null) say("Usage: nexa download <url> [project]") else say(Fetch.download(JSONObject().put("url", url).put("project", w.getOrNull(3).orEmpty())))
        }
        a == "mcp" -> when (b) {
          "add" -> mcpAdd(st, w.drop(3), say)
          "find", "search" -> { val r = kotlinx.coroutines.runBlocking { Market.connectorsAll(w.drop(3).joinToString(" ")) }.take(12); say(if (r.isEmpty()) "Nothing found." else r.joinToString("\n") { "  ${it.name} - ${it.desc.take(80)}\n    nexa mcp add ${it.name.replace(" ", "-").lowercase()} ${it.a}" }) }
          "remove", "rm" -> { val n = w.getOrNull(3).orEmpty(); val c = st.connectors.firstOrNull { it.name.equals(n, true) || it.id == n }; if (c == null) say("No connector called $n") else { st.removeConn(c); say("Removed ${c.name}") } }
          else -> say(if (st.connectors.isEmpty()) "No connectors added" else st.connectors.joinToString("\n") { "  ${it.name}  (${it.tools.size} tools)" })
        }
        source(a) != null -> add(st, a, null, say)
        else -> say("Unknown command. Type: nexa help")
      }
    } catch (e: Exception) { say("Couldn't do that: ${e.message}") }
    return true
  }

  /** Accepts the forms people copy from docs: `mcp add NAME URL`, `mcp add --transport http NAME URL`, `mcp add URL`. Waits for the real result. */
  private fun mcpAdd(st: AppState, args: List<String>, say: (String) -> Unit) {
    val pos = mutableListOf<String>(); var i = 0
    while (i < args.size) {
      val x = args[i]
      if (x in setOf("--transport", "-t", "--scope", "-s", "--header", "-H", "--env", "-e")) { if (x == "--header" || x == "-H") say("Custom headers are not supported here. Sign-in happens in the browser when the server asks for it."); i += 2; continue }
      if (x.startsWith("--")) { i++; continue }
      pos.add(x); i++
    }
    val url = pos.firstOrNull { it.startsWith("https://") || it.startsWith("http://") }
    if (url == null) { say("Usage: nexa mcp add [--transport http] <name> <https url>"); return }
    if (url.startsWith("http://") && !url.contains("127.0.0.1") && !url.contains("localhost")) { say("Only https addresses can be connected."); return }
    val name = pos.firstOrNull { it != url && !it.startsWith("http") }.orEmpty()
    say("Contacting $url")
    val ins = st.addConn(name, url)
    if (ins == null) { say(st.notice ?: "Couldn't add that connector."); return }
    var waited = 0
    while (!ins.done && ins.error == null && waited < 60) { Thread.sleep(500); waited++ }
    when {
      ins.error != null -> say("Failed: ${ins.error}")
      ins.done -> say("Connected. ${ins.step}")
      else -> say("Still working: ${ins.step}. If it needs a sign-in, finish it in the browser that opened.")
    }
  }

  private fun add(st: AppState, src: String?, only: String?, say: (String) -> Unit) {
    if (src == null) { say("Usage: nexa skills add owner/repo   (or a GitHub address)"); return }
    var x = source(src)
    if (x == null && Regex("^[A-Za-z0-9_.-]+$").matches(src)) { // a bare name: look in the registered marketplaces
      for (m in st.markets) { val (o, r) = m.split("/"); val hit = try { Gh.scan(o, r, null, "").skills.firstOrNull { it.substringBeforeLast('/').substringAfterLast('/').equals(src, true) } } catch (e: Exception) { null }; if (hit != null) { x = Triple(o, r, hit.substringBeforeLast('/')); break } }
    }
    if (x == null) { say("Couldn't find \"$src\". Use owner/repo, or add a marketplace first."); return }
    say("Reading ${x.first}/${x.second}${if (x.third.isNotEmpty()) "/" + x.third else ""}")
    val sc = Gh.scan(x.first, x.second, null, x.third)
    val picked = if (only != null) Gh.Scan(sc.o, sc.r, sc.b, sc.skills.filter { it.substringBeforeLast('/').substringAfterLast('/').equals(only, true) }, sc.code) else sc
    if (picked.skills.isEmpty()) { say("No skill named $only there."); return }
    say("Downloading ${picked.skills.size} skill file(s)")
    val list = Gh.load(picked)
    st.addSkills(list)
    say("Installed ${list.size}: " + list.joinToString(", ") { it.id })
    if (sc.code > 0) say("${sc.code} script file(s) in that repository were not downloaded and are never run.")
  }

  private fun find(st: AppState, q: String, say: (String) -> Unit) {
    if (q.isBlank()) { say("Usage: nexa skills find <words>"); return }
    val ws = q.lowercase().split(Regex("\\s+")); var n = 0
    for (m in st.markets) {
      val (o, r) = m.split("/")
      val sc = try { Gh.scan(o, r, null, "") } catch (e: Exception) { say("  ($m: ${e.message})"); continue }
      sc.skills.filter { p -> ws.all { p.lowercase().contains(it) } || ws.any { p.lowercase().contains(it) } }.take(12).forEach { p -> say("  ${p.substringBeforeLast('/').substringAfterLast('/')}   nexa skills add $o/$r/${p.substringBeforeLast('/', "")}"); n++ }
    }
    if (n == 0) say("Nothing in your marketplaces. Searching GitHub is available in Tools, Skills and plugins, Discover.")
  }
}
