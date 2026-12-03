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
  private fun get(u: String): String? = try {
    http.newCall(Request.Builder().url(u).header("Accept", "application/vnd.github+json").build()).execute().use { if (it.isSuccessful) it.body!!.string() else null }
  } catch (e: Exception) { null }

  private fun parse(text: String, fallback: String): Skill {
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

  /** Returns the skills found and how many code files sit next to them. The code is never downloaded or run. */
  fun install(input: String): Pair<List<Skill>, Int> {
    val m = Regex("github\\.com/([^/]+)/([^/#?]+?)(?:\\.git)?(?:/tree/([^/]+)(?:/(.*))?)?").matchEntire(input.trim().removeSuffix("/").substringAfter("://"))
      ?: throw IOException("Enter a GitHub address.")
    val o = m.groupValues[1]; val r = m.groupValues[2]; val sub = m.groupValues[4].trim('/')
    val b = m.groupValues[3].ifEmpty {
      JSONObject(get("https://api.github.com/repos/$o/$r") ?: throw IOException("Couldn't open that repository.")).getString("default_branch")
    }
    val tree = JSONObject(get("https://api.github.com/repos/$o/$r/git/trees/$b?recursive=1") ?: throw IOException("Couldn't read that repository.")).getJSONArray("tree")
    val paths = (0 until tree.length()).map { tree.getJSONObject(it) }.filter { it.optString("type") == "blob" }.map { it.getString("path") }.filter { sub.isEmpty() || it.startsWith("$sub/") }
    val skillPaths = paths.filter { it.endsWith("SKILL.md") }.take(20)
    if (skillPaths.isEmpty()) throw IOException("No skills found at that address.")
    val code = paths.count { Regex("\\.(js|mjs|cjs|ts|py|sh|rb|jar|exe)$").containsMatchIn(it) }
    val skills = skillPaths.mapNotNull { p ->
      val text = get("https://raw.githubusercontent.com/$o/$r/$b/${p.replace(" ", "%20")}") ?: return@mapNotNull null
      parse(text, p.substringBeforeLast('/', r).substringAfterLast('/'))
    }
    if (skills.isEmpty()) throw IOException("Couldn't read the skills.")
    return skills to code
  }
}
