package com.nexaai.app

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

class FlProv(val platform: String, val name: String, val kind: String, val keyless: Boolean, val keyCount: Int)
class FlKey(val id: String, val platform: String, val label: String, val masked: String, val enabled: Boolean, val status: String = "")

/** Talks to FreeLLMAPI's own admin API on the phone. Nexa creates the owner account itself and keeps the password in the Keystore. */
object FlApi {
  private val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
  private const val EMAIL = "owner@nexa.app"
  private val JSON = "application/json".toMediaType()
  private var token = ""
  private var root = "http://127.0.0.1:3001"

  private fun send(method: String, path: String, body: JSONObject?, auth: Boolean): Pair<Int, String> {
    val rb = Request.Builder().url(root + path)
    if (auth && token.isNotEmpty()) rb.header("Authorization", "Bearer $token")
    val rq = body?.toString()?.toRequestBody(JSON)
    rb.method(method, rq ?: if (method == "GET" || method == "DELETE") null else "".toRequestBody(JSON))
    http.newCall(rb.build()).execute().use { return it.code to (it.body?.string() ?: "") }
  }

  private fun errMsg(t: String) = try { JSONObject(t).optJSONObject("error")?.optString("message") ?: t.take(120) } catch (e: Exception) { t.take(120) }

  private fun tokenOf(t: String) = try { JSONObject(t).optString("token") } catch (e: Exception) { "" }

  /** Creates the owner account on first run, otherwise signs in. */
  @Volatile private var pausedUntil = 0L
  @Volatile var fails = 0
  fun session(store: Store, address: String) {
    val left = pausedUntil - System.currentTimeMillis()
    if (left > 0) throw IOException("The engine's sign-in is paused for " + ((left + 59_999) / 60_000) + " more minute(s) after too many tries. Restarting the app clears it.")
    try { sessionNow(store, address); fails = 0 } catch (e: IOException) {
      fails++
      val m = (e.message ?: "")
      if (m.contains("Too many attempts", true)) pausedUntil = System.currentTimeMillis() + (Regex("(\\d+)\\s*minute").find(m)?.groupValues?.get(1)?.toLongOrNull() ?: 15L) * 60_000L + 5_000L
      else if (fails >= 4) pausedUntil = System.currentTimeMillis() + minOf(300_000L, 15_000L * fails)
      throw e
    }
  }
  private fun sessionNow(store: Store, address: String) {
    root = address.removeSuffix("/").removeSuffix("/v1")
    var pw = store.flPass
    if (pw.isEmpty()) { pw = ByteArray(18).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }; store.flPass = pw }
    val body = JSONObject().put("email", EMAIL).put("password", pw)
    var (c, t) = send("POST", "/api/auth/setup", body, false)
    if (c == 409) { val r = send("POST", "/api/auth/login", body, false); c = r.first; t = r.second }
    if (c !in 200..201) throw IOException(errMsg(t).ifEmpty { "FreeLLMAPI answered $c" })
    token = tokenOf(t)
    if (token.isEmpty()) throw IOException("FreeLLMAPI gave no session")
  }

  private fun call(store: Store, method: String, path: String, body: JSONObject? = null): String {
    if (token.isEmpty()) session(store, store.providers.first().base)
    var r = send(method, path, body, true)
    if (r.first == 401) { session(store, store.providers.first().base); r = send(method, path, body, true) }
    if (r.first !in 200..299) throw IOException(errMsg(r.second).ifEmpty { "FreeLLMAPI answered ${r.first}" })
    return r.second
  }

  /** A login token for FreeLLMAPI's own dashboard, so it opens already signed in. */
  fun dashboardToken(store: Store): String { if (token.isEmpty()) session(store, store.providers.first().base); return token }

  fun apiKey(store: Store): String = JSONObject(call(store, "GET", "/api/settings/api-key")).optString("apiKey")

  fun providers(store: Store): List<FlProv> {
    val a = JSONObject(call(store, "GET", "/api/keys/providers")).optJSONArray("providers") ?: JSONArray()
    return (0 until a.length()).map { val o = a.getJSONObject(it); FlProv(o.optString("platform"), o.optString("name"), o.optString("kind", "chat"), o.optBoolean("keyless"), o.optInt("keyCount")) }
  }

  fun keys(store: Store): List<FlKey> {
    val t = call(store, "GET", "/api/keys").trim()
    val a = if (t.startsWith("[")) JSONArray(t) else JSONObject(t).let { it.optJSONArray("keys") ?: it.optJSONArray("data") ?: JSONArray() }
    return (0 until a.length()).map { val o = a.getJSONObject(it)
      FlKey(o.opt("id").toString(), o.optString("platform"), o.optString("label"), o.optString("maskedKey", o.optString("masked_key")), o.optBoolean("enabled", true), (o.optString("status").ifBlank { o.optString("health") }).lowercase()) }
  }

  /** Models FreeLLMAPI can serve right now (needs the unified API key). */
  fun models(store: Store): List<String> {
    val key = store.providers.first().key
    val rb = Request.Builder().url("$root/v1/models?available=true")
    if (key.isNotEmpty()) rb.header("Authorization", "Bearer $key")
    http.newCall(rb.build()).execute().use { r ->
      if (!r.isSuccessful) throw IOException("FreeLLMAPI answered ${r.code}")
      val a = JSONObject(r.body?.string() ?: "{}").optJSONArray("data") ?: JSONArray()
      return (0 until a.length()).map { a.getJSONObject(it).optString("id") }.filter { it.isNotBlank() && it != "auto" }.distinct()
    }
  }

  /** Request and token totals from the engine's own log. */
  fun usage(store: Store): List<Pair<String, String>> {
    val o = JSONObject(call(store, "GET", "/api/analytics/summary?range=all"))
    return listOf("Requests" to o.optLong("totalRequests").toString(), "Success rate" to "${o.optDouble("successRate")}%",
      "Tokens in" to o.optLong("totalInputTokens").toString(), "Tokens out" to o.optLong("totalOutputTokens").toString(),
      "Average speed" to "${o.optLong("avgLatencyMs")} ms")
  }

  fun get(store: Store, path: String): String = call(store, "GET", path)

  /** Turns on every chat provider that works without an API key and is not on yet. Returns how many it turned on. */
  fun enableKeyless(store: Store): Int {
    var n = 0
    for (p in providers(store)) {
      if (!p.keyless || p.keyCount > 0 || p.kind != "chat") continue
      try { call(store, "POST", "/api/keys", JSONObject().put("platform", p.platform).put("key", "")); n++ } catch (e: Exception) { /* leave it off; the list shows it */ }
    }
    return n
  }

  /** Rejects keys that cannot be real, adds the rest, then asks the engine to test the new key and removes it if the provider refuses it. */
  fun addKey(store: Store, platform: String, key: String) {
    val k = key.trim()
    if (k.isNotEmpty()) {
      if (k.any { it.isWhitespace() }) throw IOException("That key has spaces in it. Paste only the key.")
      if (k.contains("*") || k.contains("\u2022")) throw IOException("That looks like a hidden copy of a key, not the key itself.")
      if (k.length < 12) throw IOException("That key is too short to be real. Check that you copied all of it.")
    }
    val before = try { keys(store).map { it.id }.toSet() } catch (e: Exception) { emptySet() }
    call(store, "POST", "/api/keys", JSONObject().put("platform", platform).put("key", k))
    val made = try { keys(store).firstOrNull { it.id !in before && it.platform == platform } } catch (e: Exception) { null } ?: return
    val verdict = test(store, made.id)
    if (verdict != null) { try { deleteKey(store, made.id) } catch (e: Exception) {}; throw IOException("The provider did not accept this key: $verdict") }
  }

  /** Null when the key works or the engine has no way to test it. Otherwise the reason it failed. */
  private fun test(store: Store, id: String): String? {
    for (path in listOf("/api/keys/$id/test", "/api/keys/$id/check", "/api/keys/$id/validate")) {
      try {
        if (token.isEmpty()) session(store, store.providers.first().base)
        val (c, t) = send("POST", path, null, true)
        if (c == 404 || c == 405) continue
        val o = try { JSONObject(t) } catch (e: Exception) { null }
        val bad = o != null && (o.optBoolean("ok", true).not() || o.optBoolean("valid", true).not() || o.optString("status").equals("invalid", true) || o.optString("status").equals("error", true))
        if (c in 200..299 && !bad) return null
        val why = o?.optString("error")?.ifBlank { null } ?: o?.optString("message")?.ifBlank { null } ?: errMsg(t).ifBlank { "status $c" }
        if (c in 200..299 || c == 400 || c == 401 || c == 403) return why
        return null
      } catch (e: Exception) { return null }
    }
    return null
  }
  fun deleteKey(store: Store, id: String) { call(store, "DELETE", "/api/keys/$id") }
}
