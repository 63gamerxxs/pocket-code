package com.nexaai.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Steps grouped under the sentence the model wrote before them. Used by the Summary sheet. */
class StepGroup(val title: String, val items: MutableList<Int>)

private val groupNames = listOf("Getting started", "Looking into it", "Working on it", "Digging deeper", "Piecing it together", "Tightening it up", "Final touches")

private fun firstSentence(t: String): String {
  val one = t.replace(Regex("\\s+"), " ").trim()
  val i = Regex("[.!?](\\s|$)").find(one)?.range?.first ?: -1
  val s = if (i in 8..110) one.substring(0, i) else one.take(90).let { if (one.length > 90) it.trimEnd() + "..." else it }
  return s.replaceFirstChar { it.uppercase() }
}

fun groupSteps(steps: List<Step>): List<StepGroup> {
  val g = mutableListOf<StepGroup>()
  steps.forEachIndexed { i, s ->
    when (s.kind) {
      "plan" -> {}
      "think" -> { val t = s.detail.substringBefore("\n\n").trim(); if (t.isNotBlank()) g.add(StepGroup(firstSentence(t), mutableListOf())) }
      else -> { if (g.isEmpty()) g.add(StepGroup(groupNames[0], mutableListOf())); g.last().items.add(i) }
    }
  }
  // Two groups that ended up with the same title are merged, so a name is never shown twice in a row.
  val out = mutableListOf<StepGroup>()
  g.forEach { x -> if (out.isNotEmpty() && out.last().title.equals(x.title, true)) out.last().items.addAll(x.items) else out.add(x) }
  return out.filter { it.items.isNotEmpty() }.also { l -> l.forEachIndexed { n, x -> if (x.title == groupNames[0] && n > 0) {} } }
}

/** The plan Nexa wrote with plan_tasks: lines "[ ] title" or "[x] title". */
fun planOf(steps: List<Step>): List<Pair<Boolean, String>> =
  steps.lastOrNull { it.kind == "plan" }?.detail?.lines()?.filter { it.length > 3 }?.map { (it.startsWith("[x]")) to it.drop(3).trim() }.orEmpty()

@Composable
private fun Dot(state: Int, n: Int, size: Int = 28) {
  // state 0 waiting, 1 active, 2 done, 3 failed
  val p = LocalPal.current
  Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
    when (state) {
      2 -> { Box(Modifier.size(size.dp).clip(rs(size)).background(p.accent), contentAlignment = Alignment.Center) { Lucide("check", p.onAccent, (size * 0.6f).toInt().dp) } }
      1 -> { CircularProgressIndicator(Modifier.size(size.dp), color = p.accent, strokeWidth = 2.dp); Text(n.toString(), color = p.text, fontSize = (size * 0.42f).sp, fontWeight = FontWeight.Medium) }
      3 -> { Box(Modifier.size(size.dp).clip(rs(size)).background(DangerRed), contentAlignment = Alignment.Center) { Lucide("x", androidx.compose.ui.graphics.Color.White, (size * 0.6f).toInt().dp) } }
      else -> Box(Modifier.size(size.dp).clip(rs(size)).border(2.dp, p.muted.copy(alpha = 0.4f), rs(size)))
    }
  }
}

@Composable
fun SummaryList(steps: List<Step>, live: Boolean, hosts: List<String>, pick: (Int) -> Unit) {
  val p = LocalPal.current
  val tone = if (p.dark) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color.Black
  val groups = remember(steps.size, steps.lastOrNull()?.state, steps.lastOrNull()?.detail?.length) { groupSteps(steps) }
  val plan = planOf(steps)
  val uri = androidx.compose.ui.platform.LocalUriHandler.current
  val openSet = remember { mutableStateMapOf<Int, Boolean>() }
  LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    if (plan.isNotEmpty()) item {
      Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(rs(20)).background(androidx.compose.ui.graphics.lerp(p.bg, tone, 0.06f)).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text("Tasks", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
        plan.forEach { (done, t) ->
          Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Dot(if (done || !live) 2 else 0, 0, 22); Spacer(Modifier.width(12.dp))
            Text(t, color = if (done || !live) p.muted else p.text, fontSize = 15.sp, lineHeight = 21.sp)
          }
        }
      }
    }
    itemsIndexed(groups) { gi, g ->
      val states = g.items.map { steps[it].state }
      val lastGroup = gi == groups.lastIndex
      val st = when { "err" in states -> 3; live && lastGroup -> 1; states.all { it == "ok" } -> 2; else -> 1 }
      val expanded = openSet[gi] ?: (live && lastGroup)
      Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clip(rs(18)).pressable { openSet[gi] = !expanded }.padding(horizontal = 6.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
          Dot(st, gi + 1)
          Spacer(Modifier.width(14.dp))
          Text(g.title, color = p.text, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
          Lucide(if (expanded) "chevron-up" else "chevron-down", p.muted, 20.dp)
        }
        AnimatedVisibility(expanded, enter = expandVertically(tween(260, easing = NxEase)) + fadeIn(tween(200)), exit = shrinkVertically(tween(220, easing = NxEase)) + fadeOut(tween(140))) {
          Column(Modifier.fillMaxWidth().padding(start = 20.dp)) {
            g.items.forEachIndexed { k, idx ->
              val s = steps[idx]
              val active = s.state == "run"
              val lastItem = k == g.items.lastIndex
              Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Column(Modifier.width(2.dp).fillMaxHeight().background(if (lastItem) androidx.compose.ui.graphics.Color.Transparent else p.muted.copy(alpha = 0.25f))) {}
                Spacer(Modifier.width(14.dp))
                Row(Modifier.weight(1f).padding(vertical = 3.dp).clip(rs(14)).background(if (active) p.accent.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent).pressable { pick(idx) }.padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                  if (active) Box(Modifier.width(3.dp).height(18.dp).clip(rs(3)).background(p.accent)).also { Spacer(Modifier.width(8.dp)) }
                  Dot(when (s.state) { "run" -> 1; "err" -> 3; else -> 2 }, 0, 20)
                  Spacer(Modifier.width(12.dp))
                  Text(s.title, color = p.text, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
                  Lucide("chevron-right", p.muted, 16.dp)
                }
              }
            }
          }
        }
      }
    }
    if (hosts.isNotEmpty()) item {
      Spacer(Modifier.height(10.dp)); Text("Sites used", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp, bottom = 8.dp))
      Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { hosts.forEach { h -> Row(Modifier.clip(rs(40)).background(androidx.compose.ui.graphics.lerp(p.bg, tone, 0.08f)).pressable { try { uri.openUri("https://" + h.removePrefix("https://").removePrefix("http://")) } catch (e: Exception) { } }.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) { Text(h, color = p.text, fontSize = 13.sp, maxLines = 1); Spacer(Modifier.width(6.dp)); Lucide("external-link", p.muted, 13.dp) } } }
    }
  }
}
