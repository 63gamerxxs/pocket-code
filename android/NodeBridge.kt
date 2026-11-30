package com.pocketcode.app

import android.content.Context
import java.io.File
import java.util.zip.ZipInputStream

/** Unpacks the bundled Node project once per app version, then runs it on a big-stack thread. */
object NodeBridge {
    private var started = false
    init { System.loadLibrary("node"); System.loadLibrary("native-lib") }
    @JvmStatic external fun setEnv(key: String, value: String)
    @JvmStatic external fun startNode(args: Array<String>): Int

    @Synchronized
    fun boot(ctx: Context) {
        if (started) return
        started = true
        val base = ctx.filesDir
        val proj = File(base, "nodejs-project")
        val data = File(base, "data").apply { mkdirs() }
        val ver = ctx.packageManager.getPackageInfo(ctx.packageName, 0).let { "${it.versionName}-${it.lastUpdateTime}" }
        Thread(null, {
            try {
                val stamp = File(base, "nodejs-project.version")
                if (!proj.exists() || !stamp.exists() || stamp.readText() != ver) {
                    proj.deleteRecursively()
                    ZipInputStream(ctx.assets.open("nodejs-project.zip")).use { z ->
                        var e = z.nextEntry
                        while (e != null) {
                            val f = File(proj, e.name)
                            if (!f.canonicalPath.startsWith(proj.canonicalPath)) { e = z.nextEntry; continue }
                            if (e.isDirectory) f.mkdirs() else { f.parentFile?.mkdirs(); f.outputStream().use { o -> z.copyTo(o) } }
                            e = z.nextEntry
                        }
                    }
                    stamp.writeText(ver)
                }
                setEnv("POCKET_DATA", data.absolutePath)
                setEnv("POCKET_TMP", ctx.cacheDir.absolutePath)
                setEnv("HOME", base.absolutePath)
                setEnv("TMPDIR", ctx.cacheDir.absolutePath)
                startNode(arrayOf("node", File(proj, "main.js").absolutePath))
            } catch (e: Throwable) {
                android.util.Log.e("PocketNode", "Node failed: " + e)
            }
        }, "node", 4 * 1024 * 1024).start()
    }
}
