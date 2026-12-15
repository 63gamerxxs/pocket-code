package com.nexaai.app

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloat
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.IOException

/** kind: 0 connector, 1 skill, 2 plugin. For connectors a is the address. For skills and plugins a is owner/repo and b is the folder. */
class DItem(val kind: Int, val name: String, val desc: String, val a: String, val b: String = "", val tag: String = "")

object Market {
  private var skillCache: List<DItem>? = null
  private var pluginCache: List<DItem>? = null

  fun connectors(q: String): List<DItem> = Catalog.search(q)

  /** Built-in list first, then the official MCP registry, so the person can find far more than the short list. */
  suspend fun connectorsAll(q: String): List<DItem> {
    val local = Catalog.search(q)
    val net = try { registry(q) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
    return local + net.filter { n -> local.none { it.a == n.a } }
  }

  /** Remote MCP servers listed in the official registry (registry.modelcontextprotocol.io). Only servers with an https address can be connected. */
  suspend fun registry(q: String): List<DItem> = withContext(Dispatchers.IO) {
    val url = "https://registry.modelcontextprotocol.io/v0/servers?limit=60" + (if (q.isNotBlank()) "&search=" + java.net.URLEncoder.encode(q.trim(), "UTF-8") else "")
    val t = Gh.get(url, "application/json") ?: return@withContext emptyList()
    val arr = JSONObject(t).optJSONArray("servers") ?: return@withContext emptyList()
    val out = ArrayList<DItem>()
    for (i in 0 until arr.length()) {
      val e = arr.optJSONObject(i) ?: continue
      val srv = e.optJSONObject("server") ?: e
      val remotes = srv.optJSONArray("remotes") ?: continue
      var addr = ""
      for (k in 0 until remotes.length()) { val u = remotes.optJSONObject(k)?.optString("url").orEmpty(); if (u.startsWith("https://")) { addr = u; break } }
      if (addr.isEmpty()) continue
      val name = srv.optString("title").ifBlank { srv.optString("name").substringAfterLast('/') }
      out.add(DItem(0, name, srv.optString("description").take(300), addr, "", "MCP Registry"))
    }
    out.distinctBy { it.a }
  }

  /** Repositories on GitHub carrying a topic that skills and plugins are published under. Searched in parallel. */
  suspend fun topics(q: String, kind: Int, known: List<DItem>): List<DItem> = coroutineScope {
    val tops = if (kind == 1) listOf("claude-skills", "agent-skills", "claude-code-skills", "skill-md") else listOf("claude-code-plugin", "claude-plugins", "claude-code-plugins")
    tops.map { tp -> async(Dispatchers.IO) {
      try {
        val qq = java.net.URLEncoder.encode("topic:$tp" + (if (q.isNotBlank()) " " + q.trim() else ""), "UTF-8")
        val t = Gh.get("https://api.github.com/search/repositories?q=$qq&sort=stars&per_page=20", "application/vnd.github+json") ?: return@async emptyList<DItem>()
        val arr = JSONObject(t).optJSONArray("items") ?: return@async emptyList<DItem>()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map { o -> DItem(kind, o.optString("name"), (o.optString("description").takeIf { d -> d.isNotBlank() && d != "null" } ?: "").take(300), o.optString("full_name"), "", "GitHub " + o.optInt("stargazers_count") + " stars") }
      } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
    } }.awaitAll().flatten().distinctBy { it.a }.filter { n -> known.none { it.a == n.a } }
  }

  /** Skill repositories worth offering first. Each is read live from GitHub; nothing is bundled or assumed. */
  private val featuredRepos = listOf("obra/superpowers", "mattpocock/skills", "pbakaus/impeccable", "nextlevelbuilder/ui-ux-pro-max-skill", "leonxlnx/taste-skill", "meodai/skill.color-expert", "garrytan/gstack", "bmad-code-org/BMAD-METHOD", "tt-a1i/archify", "Egonex-AI/Understand-Anything", "kubai087/kubai-icons", "zhuyansen/awesome-claude-design-skills")
  private var featuredCache: List<DItem>? = null
  private suspend fun featured(): List<DItem> = featuredCache ?: coroutineScope {
    featuredRepos.map { rp -> async(Dispatchers.IO) {
      try {
        val o = rp.substringBefore('/'); val r = rp.substringAfter('/')
        val sc = Gh.scan(o, r, null, "")
        sc.skills.take(8).mapNotNull { path ->
          val t = Gh.get("https://raw.githubusercontent.com/$o/$r/${sc.b}/${path.replace(" ", "%20")}", "text/plain") ?: return@mapNotNull null
          val sk = Gh.parse(t.take(6000), path.substringBeforeLast('/', "skill").substringAfterLast('/'))
          DItem(1, sk.name, sk.desc.take(300), rp, path.substringBeforeLast('/', ""), "Recommended")
        }
      } catch (e: Exception) { emptyList() }
    } }.awaitAll().flatten()
  }.also { featuredCache = it }

  suspend fun skills(q: String): List<DItem> {
    val all = skillCache ?: coroutineScope {
      val sc = withContext(Dispatchers.IO) { Gh.scan("anthropics", "skills", null, "") }
      sc.skills.map { path -> async(Dispatchers.IO) {
        val t = Gh.get("https://raw.githubusercontent.com/anthropics/skills/${sc.b}/${path.replace(" ", "%20")}", "text/plain") ?: return@async null
        val sk = Gh.parse(t.take(6000), path.substringBeforeLast('/', "skill").substringAfterLast('/'))
        DItem(1, sk.name, sk.desc.take(300), "anthropics/skills", path.substringBeforeLast('/', ""))
      } }.awaitAll().filterNotNull()
    }.also { skillCache = it }
    val ql = q.trim().lowercase()
    val pool = featured() + all
    val base = pool.filter { ql.isEmpty() || (it.name + " " + it.desc).lowercase().contains(ql) }
    return base + topics(q, 1, pool) + web(q, 1, pool + base)
  }

  /** Repositories found by searching the internet, for skills (kind 1) and plugins (kind 2). */
  suspend fun web(q: String, kind: Int, known: List<DItem>): List<DItem> {
    if (q.isBlank()) return emptyList()
    val query = q.trim() + (if (kind == 1) " claude agent skill SKILL.md" else " claude code plugin") + " site:github.com"
    return withContext(Dispatchers.IO) {
      Browse.webResults(query).mapNotNull { (title, link, snip) ->
        val m = Regex("https?://github\\.com/([\\w.-]+)/([\\w.-]+)").find(link) ?: return@mapNotNull null
        val repo = m.groupValues[1] + "/" + m.groupValues[2].removeSuffix(".git")
        if (known.any { it.a == repo }) null else DItem(kind, m.groupValues[2], snip.take(300).ifEmpty { title }, repo, "", "web")
      }.distinctBy { it.a }
    }
  }

  suspend fun plugins(q: String): List<DItem> {
    val all = pluginCache ?: withContext(Dispatchers.IO) {
      val j = JSONObject(Gh.get("https://raw.githubusercontent.com/anthropics/claude-plugins-official/main/.claude-plugin/marketplace.json", "application/json") ?: throw IOException("Couldn't reach the plugin list."))
      val arr = j.optJSONArray("plugins") ?: return@withContext emptyList()
      val out = ArrayList<DItem>()
      for (i in 0 until arr.length()) {
        val p = arr.getJSONObject(i); val src = p.opt("source")
        var repo = ""; var root = ""
        if (src is String) { repo = "anthropics/claude-plugins-official"; root = src.removePrefix("./").trim('/') }
        else if (src is JSONObject) {
          val url = src.optString("url"); val m = Regex("github\\.com[/:]([\\w.-]+)/([\\w.-]+?)(?:\\.git)?/?$").find(url)
          if (m != null) { repo = m.groupValues[1] + "/" + m.groupValues[2]; root = src.optString("path").removePrefix("./").trim('/') }
          else if (src.optString("repo").isNotEmpty()) { repo = src.optString("repo"); root = src.optString("path").removePrefix("./").trim('/') }
        }
        if (repo.isEmpty()) continue
        out.add(DItem(2, p.optString("displayName").ifEmpty { p.optString("name") }, p.optString("description").take(300), repo, root, p.optString("category")))
      }
      out.sortedBy { it.name.lowercase() }
    }.also { pluginCache = it }
    val ql = q.trim().lowercase()
    val base = all.filter { ql.isEmpty() || (it.name + " " + it.desc + " " + it.tag).lowercase().contains(ql) }
    return base + topics(q, 2, all) + web(q, 2, all)
  }
}

@Composable
fun DiscoverScreen(st: AppState, back: () -> Unit) {
  val p = LocalPal.current
  var tab by remember { mutableStateOf(0) }
  var q by remember { mutableStateOf("") }
  var items by remember { mutableStateOf<List<DItem>>(emptyList()) }
  var loading by remember { mutableStateOf(true) }
  var err by remember { mutableStateOf<String?>(null) }
  var cat by remember { mutableStateOf("All") }
  var shownN by remember { mutableStateOf(30) }
  var openP by remember { mutableStateOf<String?>(null) }
  var custom by remember { mutableStateOf("") }
  val cats = listOf("All", "Popular", "Developer", "Productivity", "Design", "Data", "Communication", "Finance", "Search", "Custom")
  val kw = mapOf("Developer" to listOf("git", "code", "dev", "api", "sdk", "database", "sql", "deploy", "cloud", "test", "docker", "lint"), "Productivity" to listOf("notion", "calendar", "task", "todo", "docs", "note", "project", "asana", "linear", "jira", "drive", "mail"),
    "Design" to listOf("design", "figma", "canva", "image", "ui", "css", "svg", "video", "art", "color"), "Data" to listOf("data", "analytics", "sheet", "csv", "chart", "report", "database", "vector", "graph"),
    "Communication" to listOf("slack", "chat", "email", "gmail", "message", "discord", "teams", "sms", "whatsapp"), "Finance" to listOf("stripe", "payment", "finance", "invoice", "bank", "stock", "crypto", "accounting"),
    "Search" to listOf("search", "web", "browser", "crawl", "scrape", "fetch", "research", "docs", "wiki"))
  val famous = listOf("github", "google", "gmail", "drive", "slack", "notion", "figma", "linear", "jira", "atlassian", "stripe", "canva", "asana", "context7", "playwright", "supabase", "vercel", "sentry", "cloudflare", "postgres", "filesystem", "memory", "sequential", "puppeteer", "brave", "fetch", "zapier", "airtable", "hubspot")
  LaunchedEffect(tab, q) {
    if (q.isNotEmpty()) delay(400)
    loading = true; err = null
    try {
      items = when (tab) { 0 -> Market.connectorsAll(q); 1 -> Market.skills(q); else -> Market.plugins(q) }
      shownN = 30
    } catch (e: CancellationException) { throw e } catch (e: Exception) { items = emptyList(); err = e.message ?: "Couldn't load this list." }
    loading = false
  }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (!LocalInWindow.current) { androidx.compose.material3.IconButton(back) { Lucide("arrow-left", p.text) }
      Text("Discover", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium) }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf("Connectors", "Skills", "Plugins").forEachIndexed { i, l -> Chip(l, tab == i, Modifier.weight(1f)) { tab = i } }
    }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { cats.forEach { c -> Chip(c, cat == c) { cat = c; shownN = 30 } } }
    Spacer(Modifier.height(10.dp))
    if (cat == "Custom") {
      Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Text("Add your own", color = p.text, style = Type.title)
        Text("Paste a command (npx, npm, uv, pip), a GitHub name like owner/repo, or the https address of a connector. Nexa looks it up first and tells you if it doesn't exist.", color = p.muted, style = Type.secondary, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        Field("Command, name or link", custom) { custom = it }
        Pill("Add") { st.addCommand(custom); custom = "" }
        SectionTitle("Design skills")
        Text("Public design skill collections on GitHub. Tap one to add its skills. Only their instructions are added.", color = p.muted, style = Type.secondary, modifier = Modifier.padding(bottom = 8.dp))
        GroupCard {
          listOf(
            "leonxlnx/taste-skill" to "Taste: avoids generic, template looks",
            "nextlevelbuilder/ui-ux-pro-max-skill" to "UI and UX rules and patterns",
            "pbakaus/impeccable" to "Polish, critique and refine interfaces",
            "charlie947/motion-graphics-skills" to "Motion and animation craft",
            "Owl-Listener/designer-skills" to "Design systems, research and UX writing"
          ).forEach { (repo, sub) -> ActionRow("sparkles", repo.substringAfter('/'), sub) { st.addCommand(repo) } }
        }
        Spacer(Modifier.height(16.dp))
      }
      return@Column
    }
    SearchBox("Search", q) { q = it }
    val view = remember(items, cat) {
      val base = if (cat == "All" || cat == "Popular") items else items.filter { d -> val t = (d.name + " " + d.desc + " " + d.tag).lowercase(); kw[cat].orEmpty().any { t.contains(it) } }
      val pop = { d: DItem -> val n = d.name.lowercase(); famous.indexOfFirst { n.contains(it) }.let { if (it < 0) 999 else it } }
      val sorted = base.sortedBy(pop)
      if (cat == "Popular") sorted.filter { pop(it) < 999 } else sorted
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
      if (loading) Column(Modifier.fillMaxSize().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { repeat(5) { Skeleton() } }
      else if (err != null || view.isEmpty()) Text(err ?: "Nothing found.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
      else LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
        items(view.take(shownN), key = { it.kind.toString() + it.a + it.b + it.name }) { d ->
          val added = when (d.kind) { 0 -> st.connectors.any { it.url == d.a }; 1 -> st.skills.any { it.id == slug(d.name) }; else -> false }
          val shape = rs(24)
          Column(Modifier.fillMaxWidth().animateItem().clip(shape).background(p.surface).padding(Sp.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (d.kind == 0) BrandTile(d.name, d.tag, 40.dp) else IconTile(if (d.kind == 1) "sparkles" else "puzzle", 40.dp)
              Spacer(Modifier.width(12.dp))
              Column(Modifier.weight(1f)) {
                Text(d.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                if (d.tag.isNotBlank() && d.kind != 0) Text(d.tag, color = p.muted, fontSize = 12.sp, maxLines = 1)
              }
              Spacer(Modifier.width(10.dp))
              if (added) Text("Added", color = p.muted, fontSize = 14.sp)
              else Text("Add", color = p.onAccent, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(rs(40)).background(p.accent).pressable {
                if (d.kind == 0) st.addConn(d.name, d.a, d.tag) else st.installRepo(d.a.substringBefore('/'), d.a.substringAfter('/'), d.b, d.name)
              }.padding(horizontal = 18.dp, vertical = 8.dp))
            }
            if (d.desc.isNotEmpty()) Text(d.desc, color = p.muted, fontSize = 13.sp, lineHeight = 19.sp, maxLines = 3, modifier = Modifier.padding(top = 6.dp))
            val setup = when (d.kind) { 0 -> "Setup: sign in to " + d.a.substringAfter("://").substringBefore('/') + " when asked. Each tool asks before it runs."; 1 -> "Setup: none. Instructions only."; else -> "Setup: skills only. Scripts inside are never run. Some need a login or other plugins." }
            Text(setup, color = p.muted, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp))
            if (!added) Text("Ask Nexa to set it up", color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp).clip(rs(40)).pressable { st.starter = "Install " + (if (d.kind == 0) d.a else d.a) + " and tell me step by step what it still needs"; st.notice = "Written in your chat box. Open chat and send." }.padding(vertical = 8.dp))
            if (d.kind == 2) {
              val key = d.a + d.b + d.name; val isOpen = openP == key
              var cmds by remember(key) { mutableStateOf<List<String>?>(null) }
              LaunchedEffect(isOpen) { if (isOpen && cmds == null) cmds = withContext(Dispatchers.IO) { try { Gh.scan(d.a.substringBefore('/'), d.a.substringAfter('/'), null, d.b).skills.map { it.substringBeforeLast('/', "").substringAfterLast('/').ifEmpty { it } } } catch (e: Exception) { emptyList() } } }
              Row(Modifier.padding(top = 8.dp).clip(rs(40)).pressable { openP = if (isOpen) null else key }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (isOpen) "Hide commands" else "Show commands", color = p.muted, fontSize = 13.sp); Spacer(Modifier.width(4.dp))
                Lucide(if (isOpen) "chevron-up" else "chevron-down", p.muted, 16.dp)
              }
              AnimatedVisibility(isOpen, enter = expandVertically(tween(260, easing = NxEase)) + fadeIn(tween(200)), exit = shrinkVertically(tween(220, easing = NxEase)) + fadeOut(tween(120))) {
                Column(Modifier.padding(top = 4.dp)) {
                  val l = cmds
                  if (l == null) Text("Looking inside the plugin", color = p.muted, fontSize = 13.sp)
                  else if (l.isEmpty()) Text("This plugin lists no separate commands.", color = p.muted, fontSize = 13.sp)
                  else l.distinct().forEach { Text("/" + it, color = p.text, fontSize = 14.sp, modifier = Modifier.padding(vertical = 3.dp)) }
                }
              }
            }
          }
        }
        if (shownN < view.size) item(key = "more") { LaunchedEffect(shownN) { shownN += 30 }; Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) { Text("Loading more", color = p.muted, fontSize = 13.sp) } }
      }
    }
  }
}

/** A placeholder card shown while Discover loads. It has the same boxes, sizes and gaps as the real card: tile, name, Add button, description lines. */
@Composable
fun Skeleton() {
  val p = LocalPal.current
  val tr = androidx.compose.animation.core.rememberInfiniteTransition(label = "sk")
  val x by tr.animateFloat(-1f, 2f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1300, easing = androidx.compose.animation.core.LinearEasing)), label = "x")
  val br = androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(p.text.copy(alpha = 0.06f), p.text.copy(alpha = 0.12f), p.text.copy(alpha = 0.06f)), startX = 800f * (x - 0.5f), endX = 800f * (x + 0.5f))
  @Composable fun bar(m: Modifier) { Box(m.clip(rs(8)).background(br)) }
  Column(Modifier.fillMaxWidth().clip(rs(24)).background(p.surface).padding(Sp.m)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.size(40.dp).clip(rs(12)).background(br))
      Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)) { bar(Modifier.fillMaxWidth(0.5f).height(16.dp)) }
      Spacer(Modifier.width(10.dp))
      Box(Modifier.width(62.dp).height(36.dp).clip(rs(40)).background(br))
    }
    bar(Modifier.padding(top = 10.dp).fillMaxWidth().height(13.dp))
    bar(Modifier.padding(top = 6.dp).fillMaxWidth(0.7f).height(13.dp))
    bar(Modifier.padding(top = 10.dp).fillMaxWidth(0.85f).height(12.dp))
  }
}
