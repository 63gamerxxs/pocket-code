package com.nexaai.app

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class RemoteResult(val conclusion: String, val dir: File, val files: List<File>, val log: String)

/** Runs jobs on GitHub Actions in a private repository called nexa-render in the signed-in account. */
object Remote {
  private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(90, TimeUnit.SECONDS).followRedirects(false).build()
  private const val REPO = "nexa-render"
  private val JSON = "application/json".toMediaType()

  private fun call(token: String, method: String, url: String, body: JSONObject? = null): Pair<Int, String> {
    val b = Request.Builder().url(url).header("Authorization", "Bearer $token").header("Accept", "application/vnd.github+json").header("X-GitHub-Api-Version", "2022-11-28")
    b.method(method, if (body != null) body.toString().toRequestBody(JSON) else if (method == "GET") null else "".toRequestBody(JSON))
    http.newCall(b.build()).execute().use { return it.code to (it.body?.string() ?: "") }
  }

  /** The account name for a token, or null if GitHub rejects it. */
  fun user(token: String): String? { val (c, b) = call(token, "GET", "https://api.github.com/user"); return if (c == 200) JSONObject(b).optString("login").ifEmpty { null } else null }

  /** True if a package page exists (used to check a CLI plugin name is real). */
  fun exists(url: String): Boolean = try { http.newCall(Request.Builder().url(url).build()).execute().use { it.code == 200 } } catch (e: Exception) { false }

  private fun put(token: String, repo: String, path: String, bytes: ByteArray, msg: String): String? {
    // Secret guard: never upload files that look like they hold keys or tokens.
    if (Safety.secretFile(path)) throw IOException("Blocked: $path looks like a secrets file and was not uploaded.")
    val asText = try { String(bytes, Charsets.UTF_8) } catch (e: Exception) { "" }
    if (asText.length < 2_000_000 && Safety.hasSecret(asText)) throw IOException("Blocked: $path contains something that looks like an API key or token, so nothing was uploaded.")
    val url = "https://api.github.com/repos/$repo/contents/$path"
    val (gc, gb) = call(token, "GET", url)
    val o = JSONObject().put("message", msg).put("content", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))
    if (gc == 200) o.put("sha", JSONObject(gb).optString("sha"))
    val (c, b) = call(token, "PUT", url, o)
    if (c !in 200..201) throw IOException("GitHub refused a file upload ($c).")
    return JSONObject(b).optJSONObject("content")?.optString("sha")
  }

  private const val YML = """name: render
run-name: render ${'$'}{{ inputs.id }}
on:
  workflow_dispatch:
    inputs:
      id:
        required: true
        type: string
jobs:
  run:
    runs-on: ubuntu-latest
    timeout-minutes: 20
    steps:
      - uses: actions/checkout@v4
      - name: Run job
        shell: bash
        working-directory: job/${'$'}{{ inputs.id }}
        run: |
          mkdir -p out
          bash run.sh 2>&1 | tee out/_log.txt
      - uses: actions/upload-artifact@v4
        if: always()
        with:
          name: out-${'$'}{{ inputs.id }}
          path: job/${'$'}{{ inputs.id }}/out
          if-no-files-found: warn
"""

  fun run(token: String, id: String, inputs: Map<String, ByteArray>, script: String, step: (String) -> Unit): RemoteResult {
    val login = user(token) ?: throw IOException("GitHub rejected the saved token. Connect GitHub again.")
    val repo = "$login/$REPO"
    step("Preparing your GitHub repository")
    var (rc, rb) = call(token, "GET", "https://api.github.com/repos/$repo")
    if (rc == 404) {
      val (cc, cb) = call(token, "POST", "https://api.github.com/user/repos", JSONObject().put("name", REPO).put("private", true).put("auto_init", true).put("description", "Render jobs started by Nexa"))
      if (cc !in 200..201) throw IOException("Couldn't create the repository ($cc). The token needs the repo scope.")
      rb = cb; Thread.sleep(3000)
    } else if (rc != 200) throw IOException("Couldn't open the repository ($rc).")
    val branch = JSONObject(rb).optString("default_branch", "main")
    put(token, repo, ".github/workflows/render.yml", YML.toByteArray(), "Nexa: workflow")
    step("Uploading the job")
    val shas = HashMap<String, String>()
    fun up(path: String, bytes: ByteArray) { put(token, repo, path, bytes, "Nexa: job $id")?.let { shas[path] = it } }
    up("job/$id/run.sh", script.toByteArray())
    inputs.forEach { (rel, bytes) -> up("job/$id/in/$rel", bytes) }
    step("Starting on GitHub")
    var started = false
    for (i in 0 until 6) {
      val (c, _) = call(token, "POST", "https://api.github.com/repos/$repo/actions/workflows/render.yml/dispatches", JSONObject().put("ref", branch).put("inputs", JSONObject().put("id", id)))
      if (c == 204) { started = true; break }
      Thread.sleep(3000)
    }
    if (!started) throw IOException("GitHub wouldn't start the job. The token needs the workflow scope.")
    var runId = 0L; var conclusion = ""
    val t0 = System.currentTimeMillis()
    while (System.currentTimeMillis() - t0 < 25 * 60_000L) {
      Thread.sleep(4000)
      val (c, b) = call(token, "GET", "https://api.github.com/repos/$repo/actions/runs?event=workflow_dispatch&per_page=10")
      if (c != 200) continue
      val arr = JSONObject(b).optJSONArray("workflow_runs") ?: continue
      for (k in 0 until arr.length()) {
        val r = arr.getJSONObject(k)
        if (r.optString("display_title") == "render $id") {
          runId = r.getLong("id")
          val st = r.optString("status")
          step(if (st == "completed") "Collecting the results" else if (st == "in_progress") "Running on GitHub" else "Waiting for GitHub to start")
          if (st == "completed") conclusion = r.optString("conclusion", "unknown")
        }
      }
      if (conclusion.isNotEmpty()) break
    }
    if (conclusion.isEmpty()) throw IOException("The job took too long. It is still on GitHub in $repo.")
    val dir = File(Work.root, "render-$id").also { it.mkdirs() }
    val files = ArrayList<File>(); var log = ""
    val (ac, ab) = call(token, "GET", "https://api.github.com/repos/$repo/actions/runs/$runId/artifacts")
    if (ac == 200) {
      val arts = JSONObject(ab).optJSONArray("artifacts")
      if (arts != null) for (k in 0 until arts.length()) {
        val a = arts.getJSONObject(k)
        if (a.optString("name") != "out-$id") continue
        val first = http.newCall(Request.Builder().url(a.getString("archive_download_url")).header("Authorization", "Bearer $token").build()).execute()
        val loc = first.use { it.header("Location") } ?: throw IOException("Couldn't download the results.")
        http.newCall(Request.Builder().url(loc).build()).execute().use { resp ->
          java.util.zip.ZipInputStream(resp.body!!.byteStream()).use { z ->
            var e = z.nextEntry
            while (e != null) {
              if (!e.isDirectory) {
                val out = File(dir, e.name).canonicalFile
                if (out.path.startsWith(dir.canonicalPath + "/")) { out.parentFile?.mkdirs(); out.outputStream().use { z.copyTo(it) }; if (out.name == "_log.txt") log = out.readText() else files.add(out) }
              }
              e = z.nextEntry
            }
          }
        }
      }
    }
    // The job's input files and script don't stay in the repository.
    shas.forEach { (path, sha) -> try { call(token, "DELETE", "https://api.github.com/repos/$repo/contents/$path", JSONObject().put("message", "Nexa: clean up").put("sha", sha)) } catch (e: Exception) { } }
    return RemoteResult(conclusion, dir, files, log)
  }
}
