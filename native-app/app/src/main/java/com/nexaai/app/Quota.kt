package com.nexaai.app

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat

/** Shown when the free quota is used up: when it refills, and, when the engine tells us, how much and from how many models. */
class Quota(val resetAt: Long, val tokens: Long? = null, val agents: Int? = null)

object QuotaInfo {
  fun looksLikeQuota(m: String?): Boolean { val s = m.orEmpty().lowercase(); return Regex("429|rate.?limit|quota|exhaust|too many requests|no (available )?(model|key|provider)|limit reached|all (providers|keys)").containsMatchIn(s) }
  /** FreeLLMAPI counts its daily limits from midnight UTC. */
  fun nextReset(now: Long = System.currentTimeMillis()): Long { val d = 86_400_000L; return (now / d + 1) * d }

  /** When the service says how long to wait ("retry in 34s", "try again in 2 minutes"), that is the real reset. Otherwise the daily UTC midnight. */
  fun resetFor(msg: String?, now: Long = System.currentTimeMillis()): Long {
    val m = Regex("(?i)(?:retry|try again|reset|comes? back|back in|available again|resum\\w*|again in|wait)[^0-9]{0,24}(\\d+(?:\\.\\d+)?|an?)\\s*(ms|milliseconds?|s|secs?|seconds?|m|mins?|minutes?|h|hrs?|hours?)?").find(msg.orEmpty())
    if (m != null) {
      val n = m.groupValues[1].toDoubleOrNull() ?: 1.0
      val u = m.groupValues[2].lowercase()
      val ms = when { u.startsWith("ms") || u.startsWith("milli") -> n; u.startsWith("h") -> n * 3_600_000; u.startsWith("m") -> n * 60_000; else -> n * 1000 }
      if (ms in 500.0..86_400_000.0) return now + ms.toLong() + 500
    }
    if (Regex("(?i)paused|cooling|temporarily").containsMatchIn(msg.orEmpty())) return now + 60_000L
    return nextReset(now)
  }

  /** Reads the daily token limits the engine reports, if it reports them. Returns nulls when it does not, so nothing is invented. */
  fun details(store: Store): Pair<Long?, Int?> {
    val raw = try { FlApi.get(store, "/api/models") } catch (e: Exception) { return null to null }
    val arr: JSONArray = try { if (raw.trim().startsWith("[")) JSONArray(raw) else JSONObject(raw).let { o -> o.optJSONArray("models") ?: o.optJSONArray("data") ?: JSONArray() } } catch (e: Exception) { return null to null }
    var total = 0L; var n = 0
    for (i in 0 until arr.length()) {
      val o = arr.optJSONObject(i) ?: continue
      if (o.has("enabled") && !o.optBoolean("enabled", true)) continue
      val key = o.keys().asSequence().firstOrNull { Regex("(?i)tpd|tokens_?per_?day|daily_?tokens|token_?limit_?day").containsMatchIn(it) } ?: continue
      val v = o.optLong(key, 0L); if (v > 0) { total += v; n++ }
    }
    return if (n > 0) total to n else null to null
  }
}

private fun span(ms: Long): String {
  val t = (ms / 1000).coerceAtLeast(0); val h = t / 3600; val m = (t % 3600) / 60; val sec = t % 60
  return when { h > 0 -> "${h}h ${"%02d".format(m)}m ${"%02d".format(sec)}s"; m > 0 -> "${m}m ${"%02d".format(sec)}s"; else -> "${sec}s" }
}

/** Text whose changing part rolls like a counter. */
@Composable
fun Roll(text: String, color: androidx.compose.ui.graphics.Color, size: Int = 14, bold: Boolean = false) {
  androidx.compose.material3.Text(text, color = color, fontSize = size.sp, fontWeight = if (bold) androidx.compose.ui.text.font.FontWeight.Medium else null, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
}

@Composable
fun QuotaBanner(st: AppState) {
  val p = LocalPal.current
  var now by remember { mutableStateOf(System.currentTimeMillis()) }
  val q = st.quota
  LaunchedEffect(q) { while (q != null) { kotlinx.coroutines.delay(1000); now = System.currentTimeMillis(); if (now >= q.resetAt) { st.quota = null; break } } }
  AnimatedVisibility(q != null, enter = expandVertically(spring(0.8f, 380f)) + fadeIn(tween(240)), exit = shrinkVertically(tween(260, easing = NxEase)) + fadeOut(tween(180))) {
    val c = q ?: return@AnimatedVisibility
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(rs(20)).background(androidx.compose.ui.graphics.lerp(p.bg, if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black, 0.1f)).padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      Lucide("clock", p.accent, 20.dp)
      Spacer(Modifier.width(10.dp))
      FlowRowCompat(Modifier.weight(1f)) {
        androidx.compose.material3.Text("Your usage will reset in ", color = p.text, fontSize = 14.sp)
        Roll(span(c.resetAt - now), p.accent, 14, true)
        if (c.tokens != null && c.agents != null) {
          androidx.compose.material3.Text(" with ", color = p.text, fontSize = 14.sp)
          Roll(NumberFormat.getIntegerInstance().format(c.tokens), p.accent, 14, true)
          androidx.compose.material3.Text(" tokens from ", color = p.text, fontSize = 14.sp)
          Roll(c.agents.toString(), p.accent, 14, true)
          androidx.compose.material3.Text(" AI models", color = p.text, fontSize = 14.sp)
        }
      }
      androidx.compose.material3.IconButton({ st.quota = null }, Modifier.size(36.dp)) { Lucide("x", p.muted, 18.dp) }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowCompat(mod: Modifier, content: @Composable () -> Unit) { FlowRow(mod, verticalArrangement = Arrangement.Center) { content() } }
