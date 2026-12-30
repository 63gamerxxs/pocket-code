package com.nexaai.app

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** A skill is a set of instructions the model follows. It never runs code. kind "agent" marks a named helper
 * with its own task, meant to be given to run_agents by name, rather than a general-purpose skill. */
data class Skill(val id: String, val name: String, val desc: String, val body: String, val on: Boolean = true, val kind: String = "skill")

fun skillsToJson(l: List<Skill>): String {
  val a = JSONArray()
  l.forEach { a.put(JSONObject().put("id", it.id).put("n", it.name).put("d", it.desc).put("b", it.body).put("on", it.on).put("k", it.kind)) }
  return a.toString()
}

fun skillsFromJson(s: String?): List<Skill> = try {
  val a = JSONArray(s ?: "[]")
  (0 until a.length()).map { val o = a.getJSONObject(it); Skill(o.getString("id"), o.getString("n"), o.optString("d"), o.getString("b"), o.optBoolean("on", true), o.optString("k", "skill")) }
} catch (e: Exception) { emptyList() }

fun slug(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "skill" }

/** Built-in, pre-installed once on first run. The user can turn it off or delete it like any skill; it is never re-added. */
val SETUP_SKILL = Skill(
  id = "nexa-setup",
  name = "Nexa Setup Guide",
  desc = "Helps a new user get Nexa working: permissions, screen control, voice, camera, skills and connectors.",
  body = """
    When the person seems new to Nexa, or asks what Nexa can do, how to set it up, or why something isn't working, use this guide instead of guessing.

    Explain in short, plain steps, only the parts relevant to what they asked:
    - Screen control (open apps, tap, type, navigate): needs Accessibility Service turned on for Nexa in Android Settings. Offer to open that settings screen with phone action open_app or a direct intent if available.
    - Voice: needs the microphone permission. Starts from the call button or by saying "start voice".
    - Live Camera: needs the camera permission. Opens from the + menu or an app shortcut.
    - Files and downloads: Nexa uses Storage Access Framework, not full storage access, so it asks to pick a folder or file the first time it needs one; it never asks for blanket storage permission.
    - Skills: short instruction sets the user can add from Discover > Skills, or by pasting a SKILL.md. Nexa only reads SKILL.md files; it has no way to run an MCP server, so Discover entries that are only an MCP server will not work here.
    - Connectors: let Nexa read or act in another app the user has approved; set up from Discover > Connectors.
    - Models: all answers come from FreeLLMAPI running on-device; there is no other backend and no API key to configure.

    Never claim a capability Nexa doesn't have. If something needs a permission the user hasn't granted yet, say exactly which one and offer to prompt for it, rather than failing silently or pretending it worked.
  """.trimIndent()
)

/** Short in-app log. Never records keys or tokens. */
object Log {
  val lines = mutableStateListOf<String>()
  private val h = Handler(Looper.getMainLooper())
  fun add(s: String) {
    val t = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
    h.post { lines.add("$t  $s"); while (lines.size > 300) lines.removeAt(0) }
  }
  fun clear() { h.post { lines.clear() } }
}

object Gh {
  private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
  /** Plain GET. Calls to the GitHub API carry the person's own token when there is one (a higher limit); the token is never logged. */
  fun get(u: String, accept: String = "application/vnd.github+json"): String? = try {
    val rb = Request.Builder().url(u).header("Accept", accept)
    val tok = Holder.s?.store?.ghToken.orEmpty()
    if (tok.isNotBlank() && u.startsWith("https://api.github.com/")) rb.header("Authorization", "Bearer $tok")
    http.newCall(rb.build()).execute().use { if (it.isSuccessful) it.body!!.string() else null }
  } catch (e: Exception) { null }

  /** Read-only call to the GitHub API with the person's own token. The token never appears in the result. */
  fun api(path: String): String {
    val tok = Holder.s?.store?.ghToken.orEmpty()
    if (tok.isBlank()) return "GitHub is not connected. Ask the person to connect it in Settings."
    if (!path.startsWith("/") || path.contains("..") || path.contains("://")) return "Give a path that starts with / (for example /user/repos)."
    return try {
      val rq = Request.Builder().url("https://api.github.com" + path).header("Accept", "application/vnd.github+json").header("Authorization", "Bearer $tok").header("X-GitHub-Api-Version", "2022-11-28").build()
      http.newCall(rq).execute().use { r ->
        val t = r.body?.string().orEmpty()
        if (!r.isSuccessful) "GitHub answered ${r.code}: " + (try { JSONObject(t).optString("message") } catch (e: Exception) { t.take(120) })
        else if (t.trimStart().startsWith("[")) { val a = org.json.JSONArray(t); (0 until minOf(a.length(), 60)).joinToString("\n") { val o = a.optJSONObject(it); if (o == null) a.optString(it) else (o.optString("full_name").ifEmpty { o.optString("name") }) + (o.optString("description").takeIf { d -> d.isNotBlank() && d != "null" }?.let { d -> " - $d" } ?: "") + (if (o.optString("type") == "dir") " (folder)" else "") } }
        else { val o = JSONObject(t); if (o.has("content") && o.optString("encoding") == "base64") String(android.util.Base64.decode(o.getString("content"), android.util.Base64.DEFAULT)).take(12000) else t.take(6000) }
      }
    } catch (e: Exception) { "Couldn't reach GitHub: " + (e.message ?: "network error") }
  }

  /** True for a path in a Claude Code / Codex style agents/ folder (a subagent definition: name, description, tools, system prompt). */
  fun isAgentPath(path: String) = Regex("(^|/)agents/[^/]+\\.md$", RegexOption.IGNORE_CASE).containsMatchIn(path)

  fun parse(text: String, fallback: String, kind: String = "skill"): Skill {
    var name = fallback; var desc = ""; var body = text; var tools = ""
    if (text.startsWith("---")) {
      val end = text.indexOf("\n---", 3)
      if (end > 0) {
        text.substring(3, end).lines().forEach { l ->
          val k = l.substringBefore(':', "").trim(); val v = l.substringAfter(':', "").trim().trim('"', '\'')
          if (k == "name" && v.isNotEmpty()) name = v else if (k == "description") desc = v else if (k == "tools" && v.isNotEmpty()) tools = v
        }
        body = text.substring(end + 4).trim()
      }
    }
    val d = if (kind == "agent" && tools.isNotBlank()) (desc + (if (desc.isNotBlank()) " " else "") + "(tools: $tools)") else desc
    return Skill(slug(name), name, d, body, kind = kind)
  }

  class Scan(val o: String, val r: String, val b: String, val skills: List<String>, val code: Int, val texts: Map<String, String> = emptyMap(), val agents: List<String> = emptyList())

  /** Looks at a repository folder without downloading any code. Counts script files so the user can be told. */
  fun scan(o: String, r: String, branch: String?, sub: String): Scan {
    try { return scanApi(o, r, branch, sub) } catch (e: IOException) {
      // GitHub limits anonymous API calls (about 60 an hour), which is the usual reason this fails. The zip download has no such limit.
      if (e.message?.startsWith("No skills") == true) throw e
      return scanZip(o, r, branch, sub)
    }
  }

  /** Reads the repository's zip in memory. Nothing is written to disk and nothing in it is run. Only SKILL.md files are kept. */
  private fun scanZip(o: String, r: String, branch: String?, sub: String): Scan {
    val u = "https://codeload.github.com/$o/$r/zip/" + (branch?.ifEmpty { null } ?: "HEAD")
    val rb = Request.Builder().url(u)
    val resp = try { http.newCall(rb.build()).execute() } catch (e: Exception) { throw IOException("No connection to GitHub right now. Check the internet and try again.") }
    resp.use { x ->
      if (x.code == 404) throw IOException("That repository was not found, or it is private.")
      if (!x.isSuccessful) throw IOException("GitHub answered ${x.code}. Try again in a few minutes.")
      val s = sub.trim('/'); val texts = LinkedHashMap<String, String>(); val agentPaths = ArrayList<String>(); var code = 0; var total = 0L
      java.util.zip.ZipInputStream(x.body!!.byteStream()).use { z ->
        while (true) {
          val e = z.nextEntry ?: break
          if (e.isDirectory) continue
          val path = e.name.substringAfter('/')
          if (path.isEmpty() || path.contains("..") || (s.isNotEmpty() && !path.startsWith("$s/"))) continue
          if (Regex("\\.(js|mjs|cjs|ts|py|sh|rb|jar|exe)$").containsMatchIn(path)) code++
          val isAgent = isAgentPath(path)
          if ((path.endsWith("SKILL.md") || isAgent) && texts.size < 40) {
            val buf = java.io.ByteArrayOutputStream(); val chunk = ByteArray(8192); var n: Int
            while (z.read(chunk).also { n = it } > 0) { total += n; if (buf.size() < 300_000) buf.write(chunk, 0, n); if (total > 60_000_000L) throw IOException("That repository is too large to read here.") }
            texts[path] = buf.toString("UTF-8")
            if (isAgent) agentPaths.add(path)
          }
        }
      }
      if (texts.isEmpty()) throw IOException("This plugin only wires up an MCP server; Nexa cannot connect to MCP servers, so there is nothing here for it to use.")
      return Scan(o, r, branch?.ifEmpty { null } ?: "HEAD", texts.keys.filter { it !in agentPaths }, code, texts, agentPaths)
    }
  }

  private fun scanApi(o: String, r: String, branch: String?, sub: String): Scan {
    val b = branch?.ifEmpty { null } ?: JSONObject(get("https://api.github.com/repos/$o/$r") ?: throw IOException("Couldn't open that repository.")).getString("default_branch")
    val tree = JSONObject(get("https://api.github.com/repos/$o/$r/git/trees/$b?recursive=1") ?: throw IOException("Couldn't read that repository.")).getJSONArray("tree")
    val s = sub.trim('/')
    val paths = (0 until tree.length()).map { tree.getJSONObject(it) }.filter { it.optString("type") == "blob" }.map { it.getString("path") }.filter { s.isEmpty() || it.startsWith("$s/") }
    val skillPaths = paths.filter { it.endsWith("SKILL.md") }.take(20)
    val agentPaths = paths.filter { isAgentPath(it) }.take(20)
    if (skillPaths.isEmpty() && agentPaths.isEmpty()) throw IOException("This plugin only wires up an MCP server; Nexa cannot connect to MCP servers, so there is nothing here for it to use.")
    return Scan(o, r, b, skillPaths, paths.count { Regex("\\.(js|mjs|cjs|ts|py|sh|rb|jar|exe)$").containsMatchIn(it) }, emptyMap(), agentPaths)
  }

  fun load(sc: Scan, onStep: (Int, Int, String) -> Unit = { _, _, _ -> }): List<Skill> {
    var n = 0; val total = sc.skills.size + sc.agents.size
    val skills = sc.skills.mapNotNull { p ->
      onStep(n++, total, p.substringBeforeLast('/', sc.r).substringAfterLast('/'))
      val text = sc.texts[p] ?: get("https://raw.githubusercontent.com/${sc.o}/${sc.r}/${sc.b}/${p.replace(" ", "%20")}") ?: return@mapNotNull null
      parse(text, p.substringBeforeLast('/', sc.r).substringAfterLast('/'))
    }
    val agents = sc.agents.mapNotNull { p ->
      onStep(n++, total, p.substringBeforeLast('.').substringAfterLast('/'))
      val text = sc.texts[p] ?: get("https://raw.githubusercontent.com/${sc.o}/${sc.r}/${sc.b}/${p.replace(" ", "%20")}") ?: return@mapNotNull null
      parse(text, p.substringBeforeLast('.').substringAfterLast('/'), kind = "agent")
    }
    if (skills.isEmpty() && agents.isEmpty()) throw IOException("Couldn't read the skills.")
    return skills + agents
  }

  fun install(input: String): Pair<List<Skill>, Int> {
    val m = Regex("github\\.com/([^/]+)/([^/#?]+?)(?:\\.git)?(?:/tree/([^/]+)(?:/(.*))?)?").matchEntire(input.trim().removeSuffix("/").substringAfter("://"))
      ?: throw IOException("Enter a GitHub address.")
    val sc = scan(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4])
    return load(sc) to sc.code
  }
}
