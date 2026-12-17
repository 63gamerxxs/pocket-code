package com.nexaai.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

/** A plugin the person added: where it came from and which skills it brought. Removing the plugin removes those skills. */
data class PluginRec(val name: String, val repo: String, val root: String, val skills: List<String>)

fun pluginsToJson(l: List<PluginRec>): String {
  val a = JSONArray()
  l.forEach { a.put(JSONObject().put("n", it.name).put("r", it.repo).put("t", it.root).put("s", JSONArray(it.skills))) }
  return a.toString()
}

fun pluginsFromJson(s: String?): List<PluginRec> = try {
  val a = JSONArray(s ?: "[]")
  (0 until a.length()).map { i -> val o = a.getJSONObject(i); val sk = o.optJSONArray("s") ?: JSONArray(); PluginRec(o.optString("n"), o.optString("r"), o.optString("t"), (0 until sk.length()).map { sk.getString(it) }) }
} catch (e: Exception) { emptyList() }

/** The plugins Nexa has added, each with the skills it brought. */
@Composable
fun PluginsList(st: AppState) {
  val p = LocalPal.current
  if (st.plugins.isEmpty()) {
    Text("No plugins added yet. Add one from Discover and it shows here with its skills.", color = p.muted, style = Type.secondary, modifier = Modifier.padding(vertical = Sp.s))
    return
  }
  st.plugins.toList().forEach { r ->
    var open by remember(r.repo + r.root) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom = Sp.m).surfaceLook(21).padding(Sp.m)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile("puzzle", 40.dp); Spacer(Modifier.width(Sp.m))
        Column(Modifier.weight(1f).pressable { open = !open }) {
          Text(r.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
          Text(r.skills.size.toString() + " skill" + (if (r.skills.size == 1) "" else "s") + "  ·  " + r.repo, color = p.muted, style = Type.caption, maxLines = 1)
        }
        AppIconButton({ st.confirm("Remove " + r.name + "?", "The plugin and the " + r.skills.size + " skill(s) it brought are deleted from Nexa.", "Remove") { st.removePlugin(r) } }) { Lucide("trash", DangerRed, 18.dp) }
      }
      if (open) Column(Modifier.padding(top = Sp.s)) { r.skills.forEach { Text("/" + it, color = p.text, style = Type.secondary, modifier = Modifier.padding(vertical = 3.dp)) } }
    }
  }
}
