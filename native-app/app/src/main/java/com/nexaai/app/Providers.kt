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

/** Starting points only. Model names change over time, so each one can be edited in Settings. */
val DefaultProviders = listOf(
  Provider("groq", "Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
  Provider("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "meta-llama/llama-3.3-70b-instruct:free"),
  Provider("cerebras", "Cerebras", "https://api.cerebras.ai/v1", "llama-3.3-70b"),
  Provider("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.0-flash"),
  Provider("mistral", "Mistral", "https://api.mistral.ai/v1", "mistral-small-latest"),
  Provider("custom", "Custom endpoint", "http://127.0.0.1:3001/v1", "auto", on = false)
)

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
} catch (e: Exception) { DefaultProviders }

class NoProvider : Exception("no provider")

/** Tries providers in order. A rate-limited or failing one is skipped and rested for a minute. */
object Router {
  private val rest = ConcurrentHashMap<String, Long>()
  suspend fun stream(list: List<Provider>, msgs: org.json.JSONArray, tools: org.json.JSONArray?, onDelta: (String) -> Unit): List<Api.ToolCall> {
    val now = System.currentTimeMillis()
    val cands = list.filter { it.on && (it.key.isNotEmpty() || it.id == "custom") && (rest[it.id] ?: 0L) < now }
    if (cands.isEmpty()) throw NoProvider()
    var last: Exception? = null
    for (p in cands) {
      var started = false
      try { return Api.stream(p.base, p.key, p.model, msgs, tools) { started = true; onDelta(it) } }
      catch (e: CancellationException) { throw e }
      catch (e: Exception) { Log.add("${p.name} failed: ${e.message}"); if (started) throw e; last = e; rest[p.id] = System.currentTimeMillis() + 60_000 }
    }
    throw last ?: NoProvider()
  }
}
