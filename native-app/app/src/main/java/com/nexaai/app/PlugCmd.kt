package com.nexaai.app

import org.json.JSONObject

/**
 * Claude-style plugin commands typed or pasted into chat:
 *   claude plugin install name@marketplace      /plugin install name@marketplace      /plugin marketplace add owner/repo
 * A marketplace is a GitHub repo with .claude-plugin/marketplace.json. Nexa reads that file, finds where the plugin lives
 * and installs it the same way as any GitHub plugin. Nothing from the repo is run.
 */
object PlugCmd {
  /** Turns pasted shell text into single commands: joins line breaks, splits on && and ;, and unrolls `for x in a b c; do ... $x ...; done`. */
  fun expand(input: String): List<String> {
    var t = input.replace("\r", "").replace(Regex("\\\\\\s*\\n"), " ")
    val forRe = Regex("(?s)for\\s+(\\w+)\\s+in\\s+([^;\\n]+?)\\s*[;\\n]\\s*do\\s+(.*?)\\s*[;\\n]?\\s*done")
    t = forRe.replace(t) { m ->
      val v = m.groupValues[1]; val items = m.groupValues[2].trim().split(Regex("\\s+")); val body = m.groupValues[3].trim().trimEnd(';')
      items.joinToString("\n") { it -> body.replace("\${" + v + "}", it).replace("$" + v, it) }
    }
    return t.split(Regex("\\s*(?:&&|;|\\n)\\s*")).map { it.replace("\"", "").replace("'", "").trim() }
      .filter { it.isNotEmpty() && it != "do" && it != "done" && !it.startsWith("#") }.take(30)
  }
  val installLike = Regex("(?i)^\\s*(?:sudo\\s+)?(npx|(?:(?:claude|codex|chatgpt|openai)\\s+)?/?plugins?\\s+(?:install|add|marketplace\\s+add)|(?:claude|codex)\\s+mcp\\s+add|gemini\\s+extensions?\\s+install|npm\\s+(?:i|install)|pnpm\\s+(?:add|dlx)|uvx?\\s+(?:tool\\s+install|run)?|pip3?\\s+install|pipx\\s+install|bunx)\\s+\\S+")

  private val known = mapOf("claude-plugins-official" to "anthropics/claude-plugins-official")
  class Res(val owner: String = "", val repo: String = "", val root: String = "", val name: String = "", val err: String? = null)

  fun match(t: String): MatchResult? = Regex("(?is)^\\s*/?(?:(?:claude|codex|chatgpt|openai)\\s+)?plugins?\\s+(install|add|marketplace\\s+add)\\s+(\\S+)").find(t.lines().firstOrNull().orEmpty())

  private fun markets(s: Store): Map<String, String> {
    val m = LinkedHashMap(known)
    s.str("plugin_markets").lines().filter { it.contains("|") }.forEach { m[it.substringBefore('|')] = it.substringAfter('|') }
    return m
  }

  private fun manifest(repo: String): JSONObject? {
    val raw = Gh.get("https://api.github.com/repos/$repo/contents/.claude-plugin/marketplace.json", "application/vnd.github.raw") ?: return null
    return try { JSONObject(raw) } catch (e: Exception) { null }
  }

  private fun repoOf(x: String): String? = Regex("(?:https?://github\\.com/|github:|git@github\\.com:)?([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+?)(?:\\.git)?/?$").find(x.trim())?.groupValues?.get(1)

  /** Remembers a marketplace. Returns what to tell the person. */
  fun addMarket(s: Store, arg: String): String {
    val repo = repoOf(arg) ?: return "Give a GitHub repo, for example /plugin marketplace add owner/repo."
    val j = manifest(repo) ?: return "No marketplace file found in $repo."
    val alias = j.optString("name").ifBlank { repo.substringAfter('/') }
    val lines = s.str("plugin_markets").lines().filter { it.contains("|") && it.substringBefore('|') != alias }.takeLast(7)
    s.setStr("plugin_markets", (lines + "$alias|$repo").joinToString("\n"))
    return "Marketplace $alias added (${j.optJSONArray("plugins")?.length() ?: 0} plugins)."
  }

  fun resolve(s: Store, spec: String): Res {
    val name = spec.substringBefore('@'); val alias = spec.substringAfter('@', "")
    val ms = markets(s)
    val repos = if (alias.isNotEmpty()) listOfNotNull(ms[alias] ?: repoOf(alias).takeIf { alias.contains('/') }) else ms.values.toList()
    if (repos.isEmpty()) return Res(err = "I don't know the marketplace $alias. Send /plugin marketplace add owner/repo first.")
    for (repo in repos) {
      val j = manifest(repo) ?: continue
      val arr = j.optJSONArray("plugins") ?: continue
      val pr = j.optJSONObject("metadata")?.optString("pluginRoot").orEmpty().removePrefix("./").trim('/')
      for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        if (!o.optString("name").equals(name, true)) continue
        val src = o.opt("source")
        val (r, root) = when (src) {
          is String -> repo to (if (src.startsWith("./") || pr.isEmpty()) src.removePrefix("./").trim('/', '.') else "$pr/$src")
          is JSONObject -> when (src.optString("source")) {
            "github" -> (repoOf(src.optString("repo")) ?: return Res(err = "That plugin points to an unknown repo.")) to src.optString("path").trim('/')
            "url", "git-subdir" -> (repoOf(src.optString("url")) ?: return Res(err = "That plugin is not on GitHub, so Nexa cannot read it.")) to src.optString("path").trim('/')
            else -> return Res(err = "That plugin source type is not supported.")
          }
          else -> return Res(err = "That marketplace entry has no source.")
        }
        return Res(r.substringBefore('/'), r.substringAfter('/'), root, o.optString("name"))
      }
    }
    return Res(err = "No plugin named $name found" + if (alias.isNotEmpty()) " in $alias." else " in your marketplaces.")
  }
}
