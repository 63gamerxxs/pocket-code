package com.nexaai.app

import android.content.Context
import android.content.Intent
import android.os.Process
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.*
import java.net.InetSocketAddress
import java.net.Socket
import java.util.zip.ZipInputStream

/**
 * Runs FreeLLMAPI inside the app (Node via nodejs-mobile) on 127.0.0.1:3001.
 * Unpacks the bundled files once per install, starts Node on a big-stack thread and reports progress to the Terminal.
 * state: off, unpacking, starting, ready, error.
 */
object Engine {
  var state by mutableStateOf("off"); private set
  var message by mutableStateOf("Not started"); private set
  private var started = false

  @JvmStatic external fun setEnv(key: String, value: String)
  @JvmStatic external fun startNode(args: Array<String>): Int

  /** Called from the native logger thread with Node's raw output. */
  @JvmStatic fun onNativeLog(b: ByteArray) {
    String(b, Charsets.UTF_8).split('\n').forEach { l -> if (l.isNotBlank()) Log.add(l.trim().take(400)) }
  }

  private fun set(s: String, m: String) { state = s; message = m; Log.add("engine: $m") }

  @Synchronized
  fun boot(ctx: Context) {
    if (started) return
    val has = try { ctx.assets.list("")?.contains("nodejs-project.zip") == true } catch (e: Exception) { false }
    if (!has) { set("off", "This build has no built-in engine"); return }
    started = true
    val base = ctx.filesDir
    Thread(null, {
      try {
        System.loadLibrary("node"); System.loadLibrary("native-lib")
        val proj = File(base, "nodejs-project"); val tmp = File(base, "nodejs-project.tmp")
        val data = File(base, "data").apply { mkdirs() }
        val ver = ctx.packageManager.getPackageInfo(ctx.packageName, 0).let { "${it.versionName}-${it.lastUpdateTime}" }
        val stamp = File(base, "nodejs-project.version")
        if (!proj.exists() || !stamp.exists() || stamp.readText() != ver) {
          set("unpacking", "Unpacking the engine (first start takes a while)")
          stamp.delete(); proj.deleteRecursively(); tmp.deleteRecursively(); tmp.mkdirs()
          var count = 0
          ZipInputStream(BufferedInputStream(ctx.assets.open("nodejs-project.zip"), 1 shl 16)).use { z ->
            var e = z.nextEntry
            while (e != null) {
              val f = File(tmp, e.name)
              if (f.canonicalPath.startsWith(tmp.canonicalPath)) {
                if (e.isDirectory) f.mkdirs() else {
                  f.parentFile?.mkdirs()
                  BufferedOutputStream(FileOutputStream(f), 1 shl 16).use { o -> z.copyTo(o, 1 shl 16) }
                  count++
                  if (count % 200 == 0) message = "Unpacking the engine ($count files)"
                }
              }
              e = z.nextEntry
            }
          }
          if (!tmp.renameTo(proj)) throw IOException("could not move the unpacked files into place")
          stamp.writeText(ver); Log.add("unpacked $count files")
        }
        set("starting", "Starting FreeLLMAPI")
        watch()
        setEnv("POCKET_DATA", data.absolutePath); setEnv("POCKET_TMP", ctx.cacheDir.absolutePath)
        setEnv("HOME", base.absolutePath); setEnv("TMPDIR", ctx.cacheDir.absolutePath)
        val code = startNode(arrayOf("node", File(proj, "main.js").absolutePath))
        set("error", "The engine stopped (code $code). Restart the app.")
      } catch (e: Throwable) {
        set("error", "The engine could not start: ${e.message ?: e.javaClass.simpleName}")
        Log.add(android.util.Log.getStackTraceString(e).take(1500))
      }
    }, "node", 4 * 1024 * 1024).start()
  }

  /** Marks the engine ready once port 3001 answers. */
  private fun watch() {
    Thread({
      while (true) {
        try {
          Socket().use { it.connect(InetSocketAddress("127.0.0.1", 3001), 500) }
          if (state != "ready") set("ready", "FreeLLMAPI is running")
        } catch (_: Throwable) { if (state == "ready") set("starting", "FreeLLMAPI is not responding") }
        try { Thread.sleep(1500) } catch (_: InterruptedException) {}
      }
    }, "engine-watch").apply { isDaemon = true }.start()
  }

  /** Node cannot restart inside a running process, so restart the whole app. */
  fun restartApp(ctx: Context) {
    val i = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: return
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    ctx.startActivity(i)
    Process.killProcess(Process.myPid())
  }
}
