package com.nexaai.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** Looks words up in real dictionaries (never from memory) and keeps what it learned on the phone, so the same word is instant next time. */
object Words {
  private const val KEEP = 200

  fun define(store: Store, raw: String): String {
    val w = raw.trim().lowercase().take(60)
    if (w.isEmpty() || w.any { it == '/' || it == '\\' || it == '?' || it == '#' }) return "Give one word or short phrase."
    store.str("w_$w").takeIf { it.isNotBlank() }?.let { return "$it\n(remembered from an earlier lookup)" }
    val q = URLEncoder.encode(w, "UTF-8").replace("+", "%20")
    var out = ""; var src = ""
    Gh.get("https://api.dictionaryapi.dev/api/v2/entries/en/$q", "application/json")?.let { t ->
      try {
        val a = JSONArray(t); val sb = StringBuilder()
        val e = a.getJSONObject(0)
        val ms = e.optJSONArray("meanings")
        if (ms != null) for (i in 0 until minOf(ms.length(), 4)) {
          val m = ms.getJSONObject(i); val d = m.optJSONArray("definitions")?.optJSONObject(0) ?: continue
          sb.append("- (").append(m.optString("partOfSpeech")).append(") ").append(d.optString("definition"))
          d.optString("example").takeIf { it.isNotBlank() }?.let { sb.append(" Example: ").append(it) }; sb.append('\n')
        }
        out = sb.toString().trim(); src = "dictionaryapi.dev"
      } catch (_: Exception) {}
    }
    if (out.isEmpty()) Gh.get("https://en.wiktionary.org/api/rest_v1/page/definition/$q", "application/json")?.let { t ->
      try {
        val o = JSONObject(t); val sb = StringBuilder(); val k = o.keys().asSequence().toList()
        for (lang in k.filter { it == "en" }.ifEmpty { k.take(1) }) {
          val arr = o.getJSONArray(lang)
          for (i in 0 until minOf(arr.length(), 4)) {
            val e = arr.getJSONObject(i); val d = e.optJSONArray("definitions")?.optJSONObject(0)?.optString("definition").orEmpty()
            if (d.isNotBlank()) sb.append("- (").append(e.optString("partOfSpeech")).append(") ").append(d.replace(Regex("<[^>]+>"), "")).append('\n')
          }
        }
        out = sb.toString().trim(); src = "en.wiktionary.org"
      } catch (_: Exception) {}
    }
    if (out.isEmpty()) return "No dictionary had \"$w\". Search the web for it with web_search (slang and new words often appear on urbandictionary.com or in recent articles) and say which source you used. Do not guess a meaning."
    val full = "$w ($src)\n$out".take(1500)
    store.setStr("w_$w", full)
    val idx = store.str("words_idx").lines().filter { it.isNotBlank() && it != w } + w
    idx.dropLast(KEEP).forEach { store.setStr("w_$it", "") }
    store.setStr("words_idx", idx.takeLast(KEEP).joinToString("\n").takeLast(3900))
    return full
  }
}
