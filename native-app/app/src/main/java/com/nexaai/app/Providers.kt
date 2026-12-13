package com.nexaai.app

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class Provider(val id: String, val name: String, val base: String, val model: String, val key: String = "", val on: Boolean = true)

/** Nexa only talks to FreeLLMAPI. */
val DefaultProviders = listOf(Provider("freellm", "FreeLLMAPI", "http://127.0.0.1:3001/v1", "auto"))

/** AES-GCM with a key that never leaves the Android Keystore. */
object Crypto {
  private const val ALIAS = "nexa_provider_keys"
  private fun key(): SecretKey {
    val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
    val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
    return g.generateKey()
  }
  fun enc(s: String): String {
    if (s.isEmpty()) return ""
    val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, key())
    return Base64.encodeToString(c.iv + c.doFinal(s.toByteArray()), Base64.NO_WRAP)
  }
  fun dec(s: String): String {
    if (s.isEmpty()) return ""
    return try {
      val b = Base64.decode(s, Base64.NO_WRAP)
      val c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12))
      String(c.doFinal(b, 12, b.size - 12))
    } catch (e: Exception) { "" }
  }
}

fun providersToJson(l: List<Provider>): String {
  val a = JSONArray()
  l.forEach { a.put(JSONObject().put("id", it.id).put("n", it.name).put("b", it.base).put("m", it.model).put("k", Crypto.enc(it.key)).put("on", it.on)) }
  return a.toString()
}

fun providersFromJson(s: String?): List<Provider> = try {
  val a = JSONArray(s ?: "")
  (0 until a.length()).map { val o = a.getJSONObject(it); Provider(o.getString("id"), o.getString("n"), o.getString("b"), o.getString("m"), Crypto.dec(o.optString("k")), o.optBoolean("on", true)) }
.let { l -> listOf(l.firstOrNull { it.id == "freellm" } ?: DefaultProviders[0]) }
} catch (e: Exception) { DefaultProviders }

class NoProvider : Exception("no provider")

/** Tries providers in order. A rate-limited or failing one is skipped and rested for a minute. */
object Router {
  private val rest = ConcurrentHashMap<String, Long>()
  /** Called after a provider fails so the app can re-read the engine's state (models, keys) before the next try. */
  @Volatile var onRefresh: (() -> Unit)? = null

  private fun transient(e: Exception): Boolean {
    if (e is Api.Http) return e.code == 429 || e.code == 408 || e.code >= 500 || e.code == 401 || e.code == 403 || e.code == 404
    return e is java.io.IOException
  }

  /**
   * Tries every configured provider. When one runs out of quota or fails, it moves on to the next. When all of them have failed
   * it refreshes from the engine, waits a moment and goes round again (up to 4 passes) instead of giving up, so a provider that
   * ran dry never shows the "add a key" message while others still work.
   */
  suspend fun stream(list: List<Provider>, model: String, effort: String, msgs: org.json.JSONArray, tools: org.json.JSONArray?, onReset: () -> Unit = {}, onTool: ((String, String) -> Unit)? = null, onDelta: (String) -> Unit): List<Api.ToolCall> {
    val usable = list.filter { it.on && (it.key.isNotEmpty() || it.id == "freellm") }
    if (usable.isEmpty()) throw NoProvider()
    var last: Exception? = null
    for (pass in 0 until 4) {
      val now = System.currentTimeMillis()
      val fresh = usable.filter { (rest[it.id] ?: 0L) < now }
      val cands = if (fresh.isEmpty()) usable else fresh
      for (p in cands) {
        var started = false
        try {
          val r = try { Api.stream(p.base, p.key, model.ifBlank { p.model }, effort, msgs, tools, onTool) { started = true; onDelta(it) } }
          catch (e: Api.Http) { if (!started && (e.code == 400 || e.code == 404) && model.isNotBlank() && model != "auto" && p.id == "freellm") Api.stream(p.base, p.key, "auto", effort, msgs, tools, onTool) { started = true; onDelta(it) } else throw e }
          rest.remove(p.id); return r }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) {
          Log.add("${p.name} failed: ${e.message}")
          if (started) { if (e !is Api.Http || !transient(e)) { if (e !is java.io.IOException) throw e }; try { onReset() } catch (x: Exception) { }; started = false }
          last = e
          rest[p.id] = System.currentTimeMillis() + (if ((e as? Api.Http)?.code == 429) 120_000L else 30_000L)
          if (!transient(e)) throw e
        }
      }
      try { onRefresh?.invoke() } catch (e: Exception) { }
      kotlinx.coroutines.delay(1200L * (pass + 1))
    }
    throw last ?: NoProvider()
  }
}
