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

/** A skill is a set of instructions the model follows. It never runs code. */
data class Skill(val id: String, val name: String, val desc: String, val body: String, val on: Boolean = true)

fun skillsToJson(l: List<Skill>): String {
  val a = JSONArray()
  l.forEach { a.put(JSONObject().put("id", it.id).put("n", it.name).put("d", it.desc).put("b", it.body).put("on", it.on)) }
  return a.toString()
}

fun skillsFromJson(s: String?): List<Skill> = try {
  val a = JSONArray(s ?: "[]")
  (0 until a.length()).map { val o = a.getJSONObject(it); Skill(o.getString("id"), o.getString("n"), o.optString("d"), o.getString("b"), o.optBoolean("on", true)) }
} catch (e: Exception) { emptyList() }

fun slug(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "skill" }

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
  fun get(u: String, accept: String = "application/vnd.github+json"): String? = try {
    http.newCall(Request.Builder().url(u).header("Accept", accept).build()).execute().use { if (it.isSuccessful) it.body!!.string() else null }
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

  fun parse(text: String, fallback: String): Skill {
    var name = fallback; var desc = ""; var body = text
    if (text.startsWith("---")) {
      val end = text.indexOf("\n---", 3)
      if (end > 0) {
        text.substring(3, end).lines().forEach { l ->
          val k = l.substringBefore(':', "").trim(); val v = l.substringAfter(':', "").trim().trim('"', '\'')
          if (k == "name" && v.isNotEmpty()) name = v else if (k == "description") desc = v
        }
        body = text.substring(end + 4).trim()
      }
    }
    return Skill(slug(name), name, desc, body)
  }

  class Scan(val o: String, val r: String, val b: String, val skills: List<String>, val code: Int)

  /** Looks at a repository folder without downloading any code. Counts script files so the user can be told. */
  fun scan(o: String, r: String, branch: String?, sub: String): Scan {
    val b = branch?.ifEmpty { null } ?: JSONObject(get("https://api.github.com/repos/$o/$r") ?: throw IOException("Couldn't open that repository.")).getString("default_branch")
    val tree = JSONObject(get("https://api.github.com/repos/$o/$r/git/trees/$b?recursive=1") ?: throw IOException("Couldn't read that repository.")).getJSONArray("tree")
    val s = sub.trim('/')
    val paths = (0 until tree.length()).map { tree.getJSONObject(it) }.filter { it.optString("type") == "blob" }.map { it.getString("path") }.filter { s.isEmpty() || it.startsWith("$s/") }
    val skillPaths = paths.filter { it.endsWith("SKILL.md") }.take(20)
    if (skillPaths.isEmpty()) throw IOException("No skills found there.")
    return Scan(o, r, b, skillPaths, paths.count { Regex("\\.(js|mjs|cjs|ts|py|sh|rb|jar|exe)$").containsMatchIn(it) })
  }

  fun load(sc: Scan, onStep: (Int, Int, String) -> Unit = { _, _, _ -> }): List<Skill> {
    var n = 0
    val skills = sc.skills.mapNotNull { p ->
      onStep(n++, sc.skills.size, p.substringBeforeLast('/', sc.r).substringAfterLast('/'))
      val text = get("https://raw.githubusercontent.com/${sc.o}/${sc.r}/${sc.b}/${p.replace(" ", "%20")}") ?: return@mapNotNull null
      parse(text, p.substringBeforeLast('/', sc.r).substringAfterLast('/'))
    }
    if (skills.isEmpty()) throw IOException("Couldn't read the skills.")
    return skills
  }

  fun install(input: String): Pair<List<Skill>, Int> {
    val m = Regex("github\\.com/([^/]+)/([^/#?]+?)(?:\\.git)?(?:/tree/([^/]+)(?:/(.*))?)?").matchEntire(input.trim().removeSuffix("/").substringAfter("://"))
      ?: throw IOException("Enter a GitHub address.")
    val sc = scan(m.groupValues[1], m.groupValues[2], m.groupValues[3], m.groupValues[4])
    return load(sc) to sc.code
  }
}
