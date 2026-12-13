package com.nexaai.app

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** Real pictures and videos from an AI model, when the person has added a key for one. If there is none, the model is told to use the internet instead. */
object AiMedia {
  private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(180, TimeUnit.SECONDS).build()

  fun available(store: Store, kind: String): List<FlProv> = try {
    FlApi.providers(store).filter { it.kind.contains(kind, true) && (it.keyless || it.keyCount > 0) }
  } catch (e: Exception) { emptyList() }

  fun generate(store: Store?, kind: String, prompt: String, out: File): String {
    if (store == null) return "NO_MODEL: not ready. Use image_search or draw it as SVG."
    val k = if (kind.startsWith("v", true)) "video" else "image"
    val have = available(store, k)
    if (have.isEmpty()) return "NO_MODEL: no $k model has a key in Provider keys. Fall back to the internet: image_search for free-licence pictures, or draw it with SVG or make_image. Tell the person which you used."
    val base = store.providers.first().base.removeSuffix("/").removeSuffix("/v1")
    val path = if (k == "video") "/v1/videos/generations" else "/v1/images/generations"
    val body = JSONObject().put("model", "auto").put("prompt", prompt.take(4000)).put("n", 1).put("response_format", "b64_json")
    return try {
      val rq = Request.Builder().url(base + path).header("Authorization", "Bearer " + store.providers.first().key).post(body.toString().toRequestBody("application/json".toMediaType())).build()
      http.newCall(rq).execute().use { r ->
        val t = r.body?.string().orEmpty()
        if (!r.isSuccessful) return "NO_MODEL: the $k model answered ${r.code} (${t.take(160)}). Fall back to image_search or SVG and say so."
        val d = JSONObject(t).optJSONArray("data")?.optJSONObject(0) ?: return "NO_MODEL: the $k model returned nothing. Fall back to image_search or SVG."
        out.parentFile?.mkdirs()
        val b64 = d.optString("b64_json")
        if (b64.isNotEmpty()) out.writeBytes(android.util.Base64.decode(b64, android.util.Base64.DEFAULT))
        else if (d.optString("url").startsWith("https://")) http.newCall(Request.Builder().url(d.getString("url")).build()).execute().use { x -> if (!x.isSuccessful) return "NO_MODEL: could not download the result (${x.code})."; out.writeBytes(x.body!!.bytes()) }
        else return "NO_MODEL: the $k model gave no file. Fall back to image_search or SVG."
        if (out.length() < 2000) { out.delete(); return "The result was too small to be a real $k. Fall back to image_search or SVG." }
        "Saved ${out.name} (${out.length() / 1024} KB) made by an AI $k model. Look at it with view_image before you say it is done."
      }
    } catch (e: Exception) { "NO_MODEL: the $k request failed (${e.message}). Fall back to image_search or SVG and say so." }
  }
}
