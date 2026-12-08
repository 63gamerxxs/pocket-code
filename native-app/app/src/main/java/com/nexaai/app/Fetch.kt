package com.nexaai.app

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Downloads files and GitHub repositories into a workspace, never outside it. */
object Fetch {
  var projects: () -> List<Pair<String, String>> = { emptyList() } // name to id
  private val http = OkHttpClient.Builder().addNetworkInterceptor { c ->
    Safety.privateBlock(c.request().url.toString())?.let { throw IOException(it) }
    c.proceed(c.request())
  }.build()

  private fun normalize(u: String): String {
    val gh = Regex("^https?://github\\.com/([\\w.-]+)/([\\w.-]+?)(?:\\.git)?/?(?:tree/([\\w./-]+))?$").find(u.trim())
    if (gh != null) return "https://github.com/${gh.groupValues[1]}/${gh.groupValues[2]}/archive/" + (gh.groupValues[3].ifEmpty { "HEAD" }) + ".zip"
    val blob = Regex("^https?://github\\.com/([\\w.-]+)/([\\w.-]+)/blob/(.+)$").find(u.trim())
    if (blob != null) return "https://raw.githubusercontent.com/${blob.groupValues[1]}/${blob.groupValues[2]}/${blob.groupValues[3]}"
    return u.trim()
  }

  fun download(a: JSONObject): String {
    val url = normalize(a.optString("url"))
    (Safety.check(url))?.let { return "Blocked: $it" }
    val projectName = a.optString("project").trim()
    val root: File = if (projectName.isEmpty()) Work.root else {
      val hit = projects().firstOrNull { it.first.equals(projectName, true) } ?: return "There is no project named \"$projectName\". Projects: " + projects().joinToString { it.first }.ifEmpty { "none" }
      Work.dirFor(hit.second)
    }
    val name = a.optString("path").ifBlank { url.substringBefore('?').substringAfterLast('/').ifBlank { "download" } }
    val out = File(root, name).canonicalFile
    if (!out.path.startsWith(root.canonicalPath + "/")) return "That path is outside the workspace."
    out.parentFile?.mkdirs()
    return try {
      http.newCall(Request.Builder().url(url).header("User-Agent", "Nexa").build()).execute().use { r ->
        if (!r.isSuccessful) return "The download failed (HTTP ${r.code})."
        val len = r.body?.contentLength() ?: -1
        if (len > 60_000_000) return "That file is larger than 60 MB."
        var n = 0L
        out.outputStream().use { o -> r.body!!.byteStream().use { i -> val buf = ByteArray(65536); while (true) { val k = i.read(buf); if (k < 0) break; n += k; if (n > 60_000_000) throw IOException("The file is larger than 60 MB."); o.write(buf, 0, k) } } }
        val where = (if (projectName.isEmpty()) "the workspace" else "project $projectName") + ", " + out.relativeTo(root).path
        if (a.optBoolean("extract") && out.extension.equals("zip", true)) {
          val d = File(out.parentFile, out.nameWithoutExtension); val c = FileOps.unzip(out, d)
          "Saved to $where (${FileOps.human(n)}) and extracted $c files into ${d.relativeTo(root).path}."
        } else "Saved to $where (${FileOps.human(n)})."
      }
    } catch (e: Exception) { out.delete(); "The download failed: ${e.message}" }
  }
}
