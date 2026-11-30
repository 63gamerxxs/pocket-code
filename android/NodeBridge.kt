package com.pocketcode.app

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.webkit.WebView
import java.lang.ref.WeakReference
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.zip.ZipInputStream

/**
 * Unpacks the bundled Node project once per app version, then runs it on a big-stack thread.
 *
 * - The unpack goes to a temp folder that is renamed when complete, so an interrupted unpack
 *   can never leave a half-built install behind.
 * - A tiny status endpoint (127.0.0.1:8079) tells the splash screen what is happening, including errors.
 * - Node can only be started once per process, so if it fails or stops the app restarts its own
 *   process (at most twice in a row) instead of staying stuck.
 * - Everything is also written to files/pocket.log.
 */
object NodeBridge {
    private var started = false
    @Volatile private var state = "starting"
    @Volatile private var message = "Starting..."
    @Volatile private var logFile: File? = null

    @JvmStatic external fun setEnv(key: String, value: String)
    @JvmStatic external fun startNode(args: Array<String>): Int

    private fun log(m: String) {
        android.util.Log.i("PocketNode", m)
        try { logFile?.appendText(m + "\n") } catch (_: Throwable) {}
    }

    private fun set(s: String, m: String) { state = s; message = m; log("$s: $m") }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\"", "'").replace("\r", " ").replace("\n", " ")

    private var web: WeakReference<WebView>? = null
    private var attachGen = 0
    private fun jsEsc(s: String) = s.replace("\\", "\\\\").replace("'", "\\'").replace("\r", " ").replace("\n", " ")

    /**
     * Talks to the splash page directly (no network request from the page): pushes status text into it and,
     * once the server answers on 8080, opens the app. This works even if the page is not allowed to fetch http://127.0.0.1.
     */
    fun attach(w: WebView) {
        web = WeakReference(w)
        val gen = ++attachGen
        val h = Handler(Looper.getMainLooper())
        h.post(object : Runnable {
            override fun run() {
                if (gen != attachGen) return
                val v = web?.get() ?: return
                if (state == "ready") { log("opening http://127.0.0.1:8080/"); v.loadUrl("http://127.0.0.1:8080/"); return }
                try { v.evaluateJavascript("window.__status&&window.__status('" + state + "','" + jsEsc(message) + "')", null) } catch (_: Throwable) {}
                h.postDelayed(this, 700)
            }
        })
    }

    /** Answers every request on 127.0.0.1:8079 with the current state as JSON (CORS open, so the splash can read it). */
    private fun serveStatus() {
        Thread({
            try {
                val ss = ServerSocket(8079, 8, InetAddress.getByName("127.0.0.1"))
                while (true) {
                    val c = ss.accept()
                    try {
                        c.soTimeout = 2000
                        val r = c.getInputStream().bufferedReader()
                        while (true) { val l = r.readLine() ?: break; if (l.isEmpty()) break }
                        val body = "{\"state\":\"$state\",\"message\":\"${esc(message)}\"}".toByteArray()
                        val head = ("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nAccess-Control-Allow-Origin: *\r\n" +
                            "Cache-Control: no-store\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n").toByteArray()
                        c.getOutputStream().apply { write(head); write(body); flush() }
                    } catch (_: Throwable) {
                    } finally { try { c.close() } catch (_: Throwable) {} }
                }
            } catch (e: Throwable) { log("status server not available: $e") }
        }, "pocket-status").apply { isDaemon = true }.start()
    }

    /** Watches port 8080; marks the app ready (and clears the restart counter) once the server answers. */
    private fun watch(prefs: android.content.SharedPreferences) {
        Thread({
            while (true) {
                try {
                    Socket().use { it.connect(InetSocketAddress("127.0.0.1", 8080), 500) }
                    if (state != "ready") { set("ready", "Server is running"); prefs.edit().putInt("restarts", 0).apply() }
                } catch (_: Throwable) {
                    if (state == "ready") set("starting", "Server is not responding")
                }
                try { Thread.sleep(1000) } catch (_: InterruptedException) {}
            }
        }, "pocket-watch").apply { isDaemon = true }.start()
    }

    /** Node cannot be restarted inside a running process, so restart the whole process (max 2 tries in a row). */
    private fun restartProcess(ctx: Context, prefs: android.content.SharedPreferences, why: String) {
        val n = prefs.getInt("restarts", 0)
        if (n >= 2) { set("error", "$why (gave up after $n automatic restarts - close the app from recent apps and open it again)"); return }
        set("error", "$why - restarting the app (${n + 1}/2)...")
        prefs.edit().putInt("restarts", n + 1).commit()
        val i = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: return
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        try { Thread.sleep(2500) } catch (_: InterruptedException) {}
        try { ctx.startActivity(i) } catch (e: Throwable) { log("could not relaunch: $e"); return }
        try { Thread.sleep(500) } catch (_: InterruptedException) {}
        Process.killProcess(Process.myPid())
    }

    @Synchronized
    fun boot(ctx: Context) {
        if (started) return
        started = true
        val base = ctx.filesDir
        logFile = File(base, "pocket.log").also { try { it.writeText("") } catch (_: Throwable) {} }
        serveStatus()
        val prefs = ctx.getSharedPreferences("pocket", Context.MODE_PRIVATE)
        Thread(null, {
            try {
                System.loadLibrary("node"); System.loadLibrary("native-lib")
                val proj = File(base, "nodejs-project")
                val tmp = File(base, "nodejs-project.tmp")
                val data = File(base, "data").apply { mkdirs() }
                val ver = ctx.packageManager.getPackageInfo(ctx.packageName, 0).let { "${it.versionName}-${it.lastUpdateTime}" }
                val stamp = File(base, "nodejs-project.version")
                if (!proj.exists() || !stamp.exists() || stamp.readText() != ver) {
                    set("unpacking", "Unpacking files (first start after install takes a while - keep the app open)...")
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
                                    if (count % 100 == 0) set("unpacking", "Unpacking files ($count so far)...")
                                }
                            }
                            e = z.nextEntry
                        }
                    }
                    if (!tmp.renameTo(proj)) throw IOException("could not move the unpacked files into place")
                    stamp.writeText(ver)
                    log("unpacked $count files")
                }
                set("starting", "Starting the server...")
                watch(prefs)
                setEnv("POCKET_DATA", data.absolutePath)
                setEnv("POCKET_TMP", ctx.cacheDir.absolutePath)
                setEnv("HOME", base.absolutePath)
                setEnv("TMPDIR", ctx.cacheDir.absolutePath)
                val code = startNode(arrayOf("node", File(proj, "main.js").absolutePath))
                restartProcess(ctx, prefs, "Node stopped (code $code)")
            } catch (e: Throwable) {
                log("Node failed: " + android.util.Log.getStackTraceString(e))
                restartProcess(ctx, prefs, "Startup failed: $e")
            }
        }, "node", 4 * 1024 * 1024).start()
    }
}
