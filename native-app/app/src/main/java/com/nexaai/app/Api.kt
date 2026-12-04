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

  class ToolCall(val id: String, val name: String, val args: String)
  private class Acc(var id: String = "", var name: String = "", val args: StringBuilder = StringBuilder())

  /** Streams a chat completion. Text goes to onDelta as it arrives. Returns any tool calls the model asked for. */
  suspend fun stream(base: String, key: String, model: String, effort: String, msgs: JSONArray, tools: JSONArray?, onDelta: (String) -> Unit) =
    suspendCancellableCoroutine<List<ToolCall>> { cont ->
      val bj = JSONObject().put("model", model).put("stream", true).put("messages", msgs)
      if (effort != "auto") bj.put("reasoning_effort", effort)
      if (tools != null && tools.length() > 0) bj.put("tools", tools)
      val rb = Request.Builder().url("$base/chat/completions").post(bj.toString().toRequestBody("application/json".toMediaType()))
      if (key.isNotEmpty()) rb.header("Authorization", "Bearer $key")
      val call = http.newCall(rb.build())
      cont.invokeOnCancellation { call.cancel() }
      call.enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) { if (cont.isActive) cont.resumeWithException(e) }
        override fun onResponse(call: Call, r: Response) {
          r.use {
            try {
              if (!r.isSuccessful) throw Http(r.code)
              val acc = java.util.TreeMap<Int, Acc>()
              val src = r.body!!.source()
              while (true) {
                val line = src.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val d = line.removePrefix("data:").trim()
                if (d == "[DONE]") break
                val delta = JSONObject(d).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta") ?: continue
                val t = delta.optString("content", "")
                if (t.isNotEmpty() && t != "null") onDelta(t)
                val tcs = delta.optJSONArray("tool_calls") ?: continue
                for (i in 0 until tcs.length()) {
                  val tc = tcs.getJSONObject(i); val a = acc.getOrPut(tc.optInt("index", i)) { Acc() }
                  tc.optString("id").takeIf { it.isNotEmpty() }?.let { a.id = it }
                  val fn = tc.optJSONObject("function") ?: continue
                  fn.optString("name").takeIf { it.isNotEmpty() }?.let { a.name = it }
                  a.args.append(fn.optString("arguments", ""))
                }
              }
              if (cont.isActive) cont.resume(acc.entries.filter { it.value.name.isNotEmpty() }.map { ToolCall(it.value.id.ifEmpty { "call_${it.key}" }, it.value.name, it.value.args.toString()) })
            } catch (e: Exception) { if (cont.isActive) cont.resumeWithException(e) }
          }
        }
      })
    }
}
