package com.nexaai.app

import android.content.Context
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Built-in local MCP servers. They run inside Nexa's own Node engine and only from a fixed, checked list
 * (exact versions, every file checksum verified, no install scripts). The engine listens on 127.0.0.1 and needs a token only this app can read.
 * Not an OS sandbox: a server runs with the app's own permissions, narrowed on a best-effort basis.
 */
object LocalMcp {
  data class Item(val id: String, val title: String, val desc: String, val version: String, val packages: Int, val installed: Boolean)
  const val BASE = "http://127.0.0.1:3002"
  private val http = OkHttpClient.Builder().connectTimeout(5, TimeUnit.SECONDS).readTimeout(180, TimeUnit.SECONDS).build()

  fun token(ctx: Context): String = try { File(ctx.filesDir, "data/mcp/token").readText().trim() } catch (e: Exception) { "" }
  fun urlOf(id: String) = "$BASE/mcp/$id"

  private fun call(ctx: Context, path: String, body: JSONObject?): String {
    val t = token(ctx); if (t.isEmpty()) throw java.io.IOException("The engine is not running yet")
    val rb = Request.Builder().url(BASE + path).header("Authorization", "Bearer $t")
    if (body != null) rb.post(body.toString().toRequestBody("application/json".toMediaType())) else rb.get()
    http.newCall(rb.build()).execute().use { r ->
      val txt = r.body?.string().orEmpty()
      if (!r.isSuccessful) throw java.io.IOException(try { JSONObject(txt).optString("error", "HTTP ${r.code}") } catch (e: Exception) { "HTTP ${r.code}" })
      return txt
    }
  }

  fun list(ctx: Context): List<Item> = try {
    val a = JSONArray(call(ctx, "/list", null))
    (0 until a.length()).map { val o = a.getJSONObject(it); Item(o.getString("id"), o.optString("title"), o.optString("desc"), o.optString("version"), o.optInt("packages"), o.optBoolean("installed")) }
  } catch (e: Exception) { emptyList() }

  fun install(ctx: Context, id: String) { call(ctx, "/install", JSONObject().put("id", id).put("work", Work.root.absolutePath)) }
  fun remove(ctx: Context, id: String) { try { call(ctx, "/remove", JSONObject().put("id", id)) } catch (e: Exception) { } }
}
