package com.nexaai.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** The folder Nexa works in. Everything the shell, the editor and the AI's file tools touch lives here, and nothing outside it. */
object Work {
  lateinit var root: File

  fun init(ctx: Context) { root = File(ctx.filesDir, "work").also { it.mkdirs() } }

  /** Resolves a path inside the workspace, or null if it would leave it. */
  fun resolve(rel: String, base: File = root): File? {
    val f = (if (rel.startsWith("/")) File(root, rel.removePrefix("/")) else File(base, rel)).canonicalFile
    val r = root.canonicalPath
    return if (f.path == r || f.path.startsWith("$r/")) f else null
  }

  fun rel(f: File): String = f.canonicalPath.removePrefix(root.canonicalPath).removePrefix("/").ifEmpty { "." }

  fun list(dir: File): List<File> = (dir.listFiles() ?: emptyArray()).sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))

  /** Path to last-modified time for every file in the workspace, so new or changed files can be spotted. */
  fun snapshot(): Map<String, Long> = root.walkTopDown().filter { it.isFile }.take(3000).associate { it.path to it.lastModified() }

  fun recent(limit: Int = 100): List<File> = root.walkTopDown().filter { it.isFile }.sortedByDescending { it.lastModified() }.take(limit).toList()

  fun read(f: File, max: Int = 200_000): String = f.inputStream().use { i -> val b = ByteArray(max + 1); val n = i.read(b).coerceAtLeast(0); String(b, 0, minOf(n, max)) + if (n > max) "\n…(file continues)" else "" }

  /** Runs a shell line on this phone in [cwd]. Lines of output go to [onLine] as they arrive. Returns the exit code, or -1 on timeout. */
  fun run(cmd: String, cwd: File, timeoutSec: Long = 120, onLine: (String) -> Unit): Int {
    val pb = ProcessBuilder("/system/bin/sh", "-c", cmd).directory(cwd).redirectErrorStream(true)
    pb.environment().apply { put("HOME", root.path); put("PATH", "/system/bin:/system/xbin"); put("TMPDIR", root.path); put("PWD", cwd.path) }
    val p = pb.start()
    val t = Thread { try { p.inputStream.bufferedReader().forEachLine(onLine) } catch (e: Exception) { } }.also { it.isDaemon = true; it.start() }
    val done = p.waitFor(timeoutSec, TimeUnit.SECONDS)
    if (!done) { p.destroyForcibly(); t.join(500); return -1 }
    t.join(1500); return p.exitValue()
  }

  // ---- tools the AI can use in code mode
  val toolNames = setOf("files_list", "files_read", "files_write", "shell_run", "web_search", "web_fetch")

  fun tools(): JSONArray {
    fun fn(name: String, desc: String, props: JSONObject, req: List<String>) = JSONObject().put("type", "function").put("function",
      JSONObject().put("name", name).put("description", desc).put("parameters", JSONObject().put("type", "object").put("properties", props).put("required", JSONArray(req))))
    fun s(d: String) = JSONObject().put("type", "string").put("description", d)
    return JSONArray()
      .put(fn("files_list", "List files and folders in the project workspace.", JSONObject().put("path", s("Folder path, relative to the workspace. Use . for the top.")), listOf("path")))
      .put(fn("files_read", "Read a text file in the project workspace.", JSONObject().put("path", s("File path")), listOf("path")))
      .put(fn("files_write", "Create or overwrite a file in the project workspace. Folders are created as needed.", JSONObject().put("path", s("File path")).put("content", s("The full new content")), listOf("path", "content")))
      .put(fn("web_search", "Search the web. The search is shown in the browser and logged for the person.", JSONObject().put("query", s("Search query")).put("reason", s("Why this search helps the task, in one short sentence")), listOf("query", "reason")))
      .put(fn("web_fetch", "Open a web page and read its text. It is shown in a browser tab and logged for the person.", JSONObject().put("url", s("Full http or https address")).put("reason", s("Why this page is needed, in one short sentence")), listOf("url", "reason")))
      .put(fn("shell_run", "Run a shell command on the phone inside the workspace. Only the phone's built-in tools exist (ls, cat, grep, sed, cp, mv, mkdir, etc.). No package manager.", JSONObject().put("command", s("The command line")), listOf("command")))
  }

  /** What the person will be asked to approve, in plain words. */
  fun describe(name: String, a: JSONObject) = when (name) {
    "files_write" -> "Write ${a.optString("path")}"
    "shell_run" -> "Run: ${a.optString("command").take(120)}"
    "files_read" -> "Read ${a.optString("path")}"
    "web_search" -> "Search: ${a.optString("query")}"
    "web_fetch" -> "Open ${a.optString("url").take(80)}"
    else -> "List ${a.optString("path", ".")}"
  }

  fun needsApproval(name: String) = name == "files_write" || name == "shell_run"

  fun call(name: String, a: JSONObject): String = try {
    when (name) {
      "web_search" -> Browse.search(a.optString("query"), a.optString("reason"))
      "web_fetch" -> Browse.fetch(a.optString("url"), a.optString("reason"))
      "files_list" -> { val d = resolve(a.optString("path", "."), root) ?: return "That path is outside the workspace."; list(d).joinToString("\n") { (if (it.isDirectory) "[dir] " else "") + it.name }.ifEmpty { "(empty)" } }
      "files_read" -> { val f = resolve(a.optString("path"), root) ?: return "That path is outside the workspace."; if (!f.isFile) "No such file." else read(f) }
      "files_write" -> { val f = resolve(a.optString("path"), root) ?: return "That path is outside the workspace."; f.parentFile?.mkdirs(); f.writeText(a.optString("content")); "Wrote ${rel(f)} (${f.length()} bytes)" }
      "shell_run" -> { val sb = StringBuilder(); val code = run(a.optString("command"), root, 60) { if (sb.length < 8000) sb.append(it).append('\n') }; sb.toString().trimEnd() + if (code != 0) "\n(exit $code)" else "" }
      else -> "Unknown tool."
    }
  } catch (e: Exception) { "Failed: ${e.message}" }
}
