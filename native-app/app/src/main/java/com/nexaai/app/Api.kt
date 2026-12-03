package com.nexaai.app

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Streams an OpenAI-compatible chat completion and reports each text piece as it arrives. */
object Api {
  class Http(val code: Int) : IOException("HTTP $code")
  private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(0, TimeUnit.SECONDS).build()

  suspend fun stream(base: String, key: String, model: String, history: List<Msg>, onDelta: (String) -> Unit) =
    suspendCancellableCoroutine<Unit> { cont ->
      val msgs = JSONArray(); history.forEach { msgs.put(JSONObject().put("role", it.role).put("content", it.text)) }
      val body = JSONObject().put("model", model).put("stream", true).put("messages", msgs).toString()
      val rb = Request.Builder().url("$base/chat/completions").post(body.toRequestBody("application/json".toMediaType()))
      if (key.isNotEmpty()) rb.header("Authorization", "Bearer $key")
      val call = http.newCall(rb.build())
      cont.invokeOnCancellation { call.cancel() }
      call.enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) { if (cont.isActive) cont.resumeWithException(e) }
        override fun onResponse(call: Call, r: Response) {
          r.use {
            try {
              if (!r.isSuccessful) throw Http(r.code)
              val src = r.body!!.source()
              while (true) {
                val line = src.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val d = line.removePrefix("data:").trim()
                if (d == "[DONE]") break
                val ch = JSONObject(d).optJSONArray("choices")?.optJSONObject(0) ?: continue
                val t = ch.optJSONObject("delta")?.optString("content", "") ?: ""
                if (t.isNotEmpty()) onDelta(t)
              }
              if (cont.isActive) cont.resume(Unit)
            } catch (e: Exception) { if (cont.isActive) cont.resumeWithException(e) }
          }
        }
      })
    }
}
