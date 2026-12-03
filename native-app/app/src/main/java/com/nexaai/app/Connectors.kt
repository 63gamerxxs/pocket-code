package com.nexaai.app

import android.util.Base64
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

data class Tool(val name: String, val desc: String, val schema: String)

/** perm is "ask", "always" or "never". */
data class Connector(
  val id: String, val name: String, val url: String,
  val token: String = "", val refresh: String = "", val clientId: String = "", val tokenUrl: String = "",
  val perm: String = "ask", val pv: String = "", val ps: String = "", val tools: List<Tool> = emptyList()
)

fun connectorsToJson(l: List<Connector>): String {
  val a = JSONArray()
  l.forEach { c ->
    val t = JSONArray(); c.tools.forEach { t.put(JSONObject().put("n", it.name).put("d", it.desc).put("s", it.schema)) }
    a.put(JSONObject().put("id", c.id).put("n", c.name).put("u", c.url).put("t", Crypto.enc(c.token)).put("r", Crypto.enc(c.refresh))
      .put("cid", c.clientId).put("tu", c.tokenUrl).put("perm", c.perm).put("pv", c.pv).put("ps", c.ps).put("tools", t))
  }
  return a.toString()
}

fun connectorsFromJson(s: String?): List<Connector> = try {
  val a = JSONArray(s ?: "[]")
  (0 until a.length()).map {
    val o = a.getJSONObject(it); val t = o.optJSONArray("tools") ?: JSONArray()
    Connector(o.getString("id"), o.getString("n"), o.getString("u"), Crypto.dec(o.optString("t")), Crypto.dec(o.optString("r")),
      o.optString("cid"), o.optString("tu"), o.optString("perm", "ask"), o.optString("pv"), o.optString("ps"),
      (0 until t.length()).map { i -> val x = t.getJSONObject(i); Tool(x.getString("n"), x.optString("d"), x.optString("s")) })
  }
} catch (e: Exception) { emptyList() }

class AuthNeeded : Exception("sign in needed")

/** A small MCP client over HTTP. It shakes hands on each operation, which is simple and reliable. */
object Mcp {
  private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(90, TimeUnit.SECONDS).build()

  private fun rpc(c: Connector, method: String, params: JSONObject?, id: Int?, sid: String?): Pair<JSONObject?, String?> {
    val b = JSONObject().put("jsonrpc", "2.0").put("method", method)
    if (id != null) b.put("id", id)
    if (params != null) b.put("params", params)
    val rb = Request.Builder().url(c.url).post(b.toString().toRequestBody("application/json".toMediaType()))
      .header("Accept", "application/json, text/event-stream")
    if (c.token.isNotEmpty()) rb.header("Authorization", "Bearer ${c.token}")
    if (sid != null) rb.header("Mcp-Session-Id", sid)
    http.newCall(rb.build()).execute().use { r ->
      if (r.code == 401) throw AuthNeeded()
      if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
      val sid2 = r.header("Mcp-Session-Id") ?: sid
      if (id == null) return Pair(null, sid2)
      val txt = r.body!!.string()
      val obj = if ((r.header("Content-Type") ?: "").contains("text/event-stream"))
        txt.lineSequence().filter { it.startsWith("data:") }
          .mapNotNull { try { JSONObject(it.removePrefix("data:").trim()) } catch (e: Exception) { null } }
          .firstOrNull { it.has("result") || it.has("error") }
      else JSONObject(txt)
      if (obj == null) throw IOException("Empty reply")
      obj.optJSONObject("error")?.let { throw IOException(it.optString("message", "Error")) }
      return Pair(obj, sid2)
    }
  }

  private fun open(c: Connector): String? {
    val init = JSONObject().put("protocolVersion", "2025-03-26").put("capabilities", JSONObject())
      .put("clientInfo", JSONObject().put("name", "Nexa").put("version", "1.0"))
    val (_, sid) = rpc(c, "initialize", init, 1, null)
    rpc(c, "notifications/initialized", null, null, sid)
    return sid
  }

  fun listTools(c: Connector): List<Tool> {
    val sid = open(c)
    val res = rpc(c, "tools/list", JSONObject(), 2, sid).first?.optJSONObject("result")?.optJSONArray("tools") ?: return emptyList()
    return (0 until res.length()).map {
      val t = res.getJSONObject(it)
      Tool(t.getString("name"), t.optString("description"), t.optJSONObject("inputSchema")?.toString() ?: "")
    }
  }

  fun callTool(c: Connector, name: String, args: JSONObject): String {
    val sid = open(c)
    val res = rpc(c, "tools/call", JSONObject().put("name", name).put("arguments", args), 3, sid).first?.optJSONObject("result")
      ?: return "No result."
    val content = res.optJSONArray("content")
    val text = if (content == null) res.toString() else (0 until content.length()).joinToString("\n") { content.getJSONObject(it).optString("text") }.trim()
    return if (res.optBoolean("isError")) "Error: $text" else text.ifEmpty { "Done." }
  }
}

/** OAuth for connectors: discovery, dynamic client registration and PKCE. The sign-in page opens in the phone's browser. */
object Oauth {
  const val REDIRECT = "nexaai://oauth"
  private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).build()

  private fun getJson(u: String): JSONObject? = try {
    http.newCall(Request.Builder().url(u).header("Accept", "application/json").build()).execute().use { if (it.isSuccessful) JSONObject(it.body!!.string()) else null }
  } catch (e: Exception) { null }

  private fun postJson(u: String, b: FormBody): JSONObject? = try {
    http.newCall(Request.Builder().url(u).header("Accept", "application/json").post(b).build()).execute().use { if (it.isSuccessful) JSONObject(it.body!!.string()) else null }
  } catch (e: Exception) { null }

  private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
  private fun rand(n: Int) = b64(ByteArray(n).also { SecureRandom().nextBytes(it) })

  private fun origin(u: String): String {
    val h = u.toHttpUrl()
    return "${h.scheme}://${h.host}" + if (h.port != HttpUrl.defaultPort(h.scheme)) ":${h.port}" else ""
  }

  /** Returns the connector with sign-in state saved, and the page address to open. */
  fun begin(c: Connector): Pair<Connector, String> {
    val o = origin(c.url)
    val asBase = getJson("$o/.well-known/oauth-protected-resource")?.optJSONArray("authorization_servers")?.optString(0)
      ?.takeIf { it.isNotEmpty() }?.trimEnd('/') ?: o
    val meta = getJson("$asBase/.well-known/oauth-authorization-server") ?: getJson("$asBase/.well-known/openid-configuration")
      ?: throw IOException("Nexa can't sign in to this service.")
    val authz = meta.optString("authorization_endpoint"); val token = meta.optString("token_endpoint")
    if (authz.isEmpty() || token.isEmpty()) throw IOException("Nexa can't sign in to this service.")
    var cid = c.clientId
    if (cid.isEmpty() || c.tokenUrl != token) {
      val reg = meta.optString("registration_endpoint")
      if (reg.isEmpty()) throw IOException("This service needs a client ID that Nexa doesn't have.")
      val body = JSONObject().put("client_name", "Nexa").put("redirect_uris", JSONArray().put(REDIRECT))
        .put("grant_types", JSONArray().put("authorization_code").put("refresh_token")).put("response_types", JSONArray().put("code"))
        .put("token_endpoint_auth_method", "none")
      val r = try { http.newCall(Request.Builder().url(reg).post(body.toString().toRequestBody("application/json".toMediaType())).build()).execute().use { if (it.isSuccessful) JSONObject(it.body!!.string()) else null } } catch (e: Exception) { null }
      cid = r?.optString("client_id").orEmpty()
      if (cid.isEmpty()) throw IOException("The service refused to register Nexa.")
    }
    val verifier = rand(48); val state = rand(16)
    val challenge = b64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
    val url = authz.toHttpUrl().newBuilder().addQueryParameter("response_type", "code").addQueryParameter("client_id", cid)
      .addQueryParameter("redirect_uri", REDIRECT).addQueryParameter("code_challenge", challenge)
      .addQueryParameter("code_challenge_method", "S256").addQueryParameter("state", state).build().toString()
    return c.copy(clientId = cid, tokenUrl = token, pv = verifier, ps = state) to url
  }

  fun finish(c: Connector, code: String): Connector {
    val r = postJson(c.tokenUrl, FormBody.Builder().add("grant_type", "authorization_code").add("code", code)
      .add("redirect_uri", REDIRECT).add("client_id", c.clientId).add("code_verifier", c.pv).build()) ?: throw IOException("Sign-in failed.")
    val t = r.optString("access_token"); if (t.isEmpty()) throw IOException("Sign-in failed.")
    return c.copy(token = t, refresh = r.optString("refresh_token", c.refresh), pv = "", ps = "")
  }

  fun refresh(c: Connector): Connector? {
    if (c.refresh.isEmpty() || c.tokenUrl.isEmpty()) return null
    val r = postJson(c.tokenUrl, FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", c.refresh).add("client_id", c.clientId).build()) ?: return null
    val t = r.optString("access_token"); if (t.isEmpty()) return null
    return c.copy(token = t, refresh = r.optString("refresh_token", c.refresh))
  }
}
