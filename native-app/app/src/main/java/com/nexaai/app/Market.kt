package com.nexaai.app

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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


  /** Connectors come only from the live official MCP registry, never from a list stored in the app. Without internet this fails and the screen says so. */
  suspend fun connectorsAll(q: String): List<DItem> = registry(q)

  /** Remote MCP servers listed in the official registry (registry.modelcontextprotocol.io). Only servers with an https address can be connected. Up to 3 pages of 100 when browsing. */
  suspend fun registry(q: String): List<DItem> = withContext(Dispatchers.IO) {
    val out = ArrayList<DItem>(); var cursor = ""; var page = 0; var reached = false
    val maxPages = if (q.isBlank()) 3 else 1
    while (page++ < maxPages) {
      val url = "https://registry.modelcontextprotocol.io/v0/servers?limit=100" + (if (q.isNotBlank()) "&search=" + java.net.URLEncoder.encode(q.trim(), "UTF-8") else "") + (if (cursor.isNotEmpty()) "&cursor=" + java.net.URLEncoder.encode(cursor, "UTF-8") else "")
      val t = Gh.get(url, "application/json")
      if (t == null) { if (!reached) throw IOException("No internet connection, so the live connector list can't load. Connect to Wi-Fi or mobile data and try again."); break }
      reached = true
      val root = JSONObject(t)
      val arr = root.optJSONArray("servers") ?: break
      for (i in 0 until arr.length()) {
        val e = arr.optJSONObject(i) ?: continue
        val srv = e.optJSONObject("server") ?: e
        val remotes = srv.optJSONArray("remotes") ?: continue
        var addr = ""
        for (k in 0 until remotes.length()) { val u = remotes.optJSONObject(k)?.optString("url").orEmpty(); if (u.startsWith("https://")) { addr = u; break } }
        if (addr.isEmpty()) continue
        val name = srv.optString("title").ifBlank { srv.optString("name").substringAfterLast('/') }
        val host = try { java.net.URI(addr).host.orEmpty().removePrefix("mcp.").removePrefix("api.") } catch (e2: Exception) { "" }
        out.add(DItem(0, name, srv.optString("description").take(300), addr, "", host.ifBlank { "MCP Registry" }))
      }
      cursor = root.optJSONObject("metadata")?.optString("nextCursor").orEmpty()
      if (cursor.isEmpty() || cursor == "null") break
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
  var shownN by remember { mutableStateOf(30) }
  var openP by remember { mutableStateOf<String?>(null) }
  var cat by remember { mutableStateOf("") }
  var kcat by remember { mutableStateOf("") }
  var catSheet by remember { mutableStateOf(false) }
  val tapped = remember { mutableStateListOf<String>() }
  var custom by remember { mutableStateOf("") }
  val famous = listOf("github", "google", "gmail", "drive", "slack", "notion", "figma", "linear", "jira", "atlassian", "stripe", "canva", "asana", "context7", "playwright", "supabase", "vercel", "sentry", "cloudflare", "postgres", "filesystem", "memory", "sequential", "puppeteer", "brave", "fetch", "zapier", "airtable", "hubspot")
  LaunchedEffect(tab, q) {
    if (tab == 3) { loading = false; return@LaunchedEffect }
    if (q.isNotEmpty()) delay(400)
    loading = true; err = null
    try {
      items = when (tab) { 0 -> Market.connectorsAll(q); 1 -> Market.skills(q); 2 -> Market.plugins(q); else -> emptyList() }
      shownN = 30
    } catch (e: CancellationException) { throw e } catch (e: Exception) { items = emptyList(); err = e.message ?: "Couldn't load this list." }
    loading = false
  }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = Sp.l, vertical = Sp.s)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (!LocalInWindow.current) { AppIconButton(back) { Lucide("arrow-left", p.text) }
      Text("Discover", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium) }
    }
    Spacer(Modifier.height(Sp.s))
    AppTabs(listOf("Connectors", "Skills", "Plugins", "Custom"), tab) { tab = it; shownN = 30; cat = "" }
    Spacer(Modifier.height(Sp.m))
    if (tab == 3) {
      Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Text("Add your own", color = p.text, style = Type.title)
        Text("Paste a command (npx, npm, uv, pip), a GitHub name like owner/repo, or the https address of a connector. Nexa looks it up first and tells you if it doesn't exist.", color = p.muted, style = Type.secondary, modifier = Modifier.padding(top = Sp.xs, bottom = Sp.m))
        Field("Command, name or link", custom) { custom = it }
        Pill("Add") { st.addCommands(custom); custom = "" }
        Spacer(Modifier.height(Sp.l))
      }
      return@Column
    }
    SearchBox("Search", q) { q = it }
    val cats = remember(items) { items.filter { it.kind != 0 }.map { it.tag }.filter { it.isNotBlank() && it != "web" && it != "MCP Registry" }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(14).map { it.key } }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = Sp.m), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Chip(if (kcat.isEmpty()) "Categories" else kcat, kcat.isNotEmpty()) { catSheet = true }
      Chip("All", cat.isEmpty()) { cat = ""; shownN = 30 }
      cats.forEach { c -> Chip(c.replaceFirstChar { it.uppercase() }, cat == c) { cat = c; shownN = 30 } }
    }
    val view = remember(items, cat, kcat) {
      val pop = { d: DItem -> val n = d.name.lowercase(); famous.indexOfFirst { n.contains(it) }.let { if (it < 0) 999 else it } }
      val words = MarketCats.all.firstOrNull { it.name == kcat }?.words
      items.filter { (cat.isEmpty() || it.tag == cat) && (words == null || (it.name + " " + it.desc + " " + it.tag).lowercase().let { s -> words.any { w -> s.contains(w) } }) }.sortedBy(pop)
    }
    if (catSheet) MarketCategories(kcat, { catSheet = false }) { kcat = it; shownN = 30; catSheet = false }
    Box(Modifier.weight(1f).fillMaxWidth()) {
      if (loading) Column(Modifier.fillMaxSize().padding(top = Sp.m), verticalArrangement = Arrangement.spacedBy(12.dp)) { repeat(5) { Skeleton() } }
      else if (err != null || view.isEmpty()) Text(err ?: "Nothing found.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(top = Sp.m))
      else LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(top = Sp.m, bottom = 24.dp)) {
        if (tab == 1 && q.isEmpty() && cat.isEmpty()) item(key = "design") {
          Column(Modifier.fillMaxWidth().surfaceLook(21).padding(Sp.m)) {
            Text("Design collections", color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text("Public GitHub collections. Only their instructions are added.", color = p.muted, style = Type.secondary, modifier = Modifier.padding(top = 2.dp, bottom = Sp.s))
            listOf(
              "leonxlnx/taste-skill" to "Avoids generic, template looks",
              "nextlevelbuilder/ui-ux-pro-max-skill" to "UI and UX rules and patterns",
              "pbakaus/impeccable" to "Polish, critique and refine interfaces",
              "charlie947/motion-graphics-skills" to "Motion and animation craft",
              "Owl-Listener/designer-skills" to "Design systems, research and UX writing"
            ).forEach { (repo, sub) -> ActionRow("sparkles", repo.substringAfter('/'), sub) { st.addCommands(repo) } }
          }
        }
        itemsIndexed(view.take(shownN), key = { _, it -> it.kind.toString() + it.a + it.b + it.name }) { idx, d ->
          val added = when (d.kind) { 0 -> st.connectors.any { it.url == d.a }; 1 -> st.skills.any { it.id == slug(d.name) }; else -> st.plugins.any { it.repo == d.a && it.root == d.b.trim('/') } || st.installs.any { it.title == d.name && !it.done && it.error == null } }
          val tkey = d.kind.toString() + d.a + d.b + d.name
          val failed = st.installs.any { it.title == d.name && it.error != null }
          LaunchedEffect(failed) { if (failed) tapped.remove(tkey) }
          val working = tkey in tapped && !added
          Column(Modifier.fillMaxWidth().animateItem().then(if (idx < 8) Modifier.enter(Mx.stagger(idx), dyDp = 10f) else Modifier).surfaceLook(21).padding(Sp.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (d.kind == 0 || d.kind == 2) BrandTile(d.name, d.tag, 40.dp) else IconTile("sparkles", 40.dp)
              Spacer(Modifier.width(Sp.m))
              Column(Modifier.weight(1f)) {
                Text(d.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                if (d.tag.isNotBlank() && d.kind != 0) Text(d.tag + (if (d.kind == 2 && Regex("(?i)\\bmcp\\s*server\\b").containsMatchIn(d.desc)) "  ·  needs an MCP connection Nexa doesn't have" else ""), color = p.muted, fontSize = 12.sp, maxLines = 1)
              }
              Spacer(Modifier.width(Sp.s))
              if (added) StatusPill("Added", "ok")
              else if (working) StatusPill("Adding", "warn")
              else Text("Add", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(rs(40)).background(p.recess).pressable { tapped.add(tkey); if (d.kind == 0) st.addConn(d.name, d.a, d.tag) else st.installRepo(d.a.substringBefore('/'), d.a.substringAfter('/'), d.b, d.name, d.kind == 2) }.padding(horizontal = 18.dp, vertical = 9.dp))
            }
            if (d.desc.isNotEmpty()) Text(d.desc, color = p.muted, fontSize = 13.sp, lineHeight = 19.sp, maxLines = 3, modifier = Modifier.padding(top = Sp.xs))
            val key = d.a + d.b + d.name; val isOpen = openP == key
            var cmds by remember(key) { mutableStateOf<List<String>?>(null) }
            val setup = when (d.kind) { 0 -> "Setup: sign in to " + d.a.substringAfter("://").substringBefore('/') + " when asked. Each tool asks before it runs."; 1 -> "Setup: none. Instructions only."; else -> "Setup: skills only. Scripts inside are never run. Some need a login or other plugins." }
            if (d.kind == 2) LaunchedEffect(isOpen) { if (isOpen && cmds == null) cmds = withContext(Dispatchers.IO) { try { Gh.scan(d.a.substringBefore('/'), d.a.substringAfter('/'), null, d.b).skills.map { it.substringBeforeLast('/', "").substringAfterLast('/').ifEmpty { it } } } catch (e: Exception) { emptyList() } } }
            Row(Modifier.padding(top = Sp.s).clip(rs(8)).pressable { openP = if (isOpen) null else key }.padding(vertical = Sp.xs), verticalAlignment = Alignment.CenterVertically) {
              Text(if (isOpen) "Hide details" else "Details", color = p.muted, style = Type.secondary); Spacer(Modifier.width(Sp.xs))
              Lucide(if (isOpen) "chevron-up" else "chevron-down", p.muted, 16.dp)
            }
            AnimatedVisibility(isOpen, enter = expandVertically(tween(260, easing = NxEase)) + fadeIn(tween(200)), exit = shrinkVertically(tween(220, easing = NxEase)) + fadeOut(tween(120))) {
              Column(Modifier.padding(top = Sp.xs)) {
                Text(setup, color = p.muted, style = Type.caption)
                if (!added) Text("Ask Nexa to set it up", color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = Sp.xs).clip(rs(40)).pressable { st.starter = "Install " + (if (d.kind == 0) d.a else d.a) + " and tell me step by step what it still needs"; st.notice = "Written in your chat box. Open chat and send." }.padding(vertical = Sp.s))
                if (d.kind == 2) {
                  val l = cmds
                  Spacer(Modifier.height(Sp.s))
                  if (l == null) Text("Looking inside the plugin", color = p.muted, style = Type.secondary)
                  else if (l.isEmpty()) Text("This plugin lists no separate commands.", color = p.muted, style = Type.secondary)
                  else l.distinct().forEach { Text("/" + it, color = p.text, style = Type.secondary, modifier = Modifier.padding(vertical = 3.dp)) }
                }
              }
            }
          }
        }
        if (shownN < view.size) item(key = "more") { LaunchedEffect(shownN) { shownN += 30 }; Box(Modifier.fillMaxWidth().padding(Sp.s), contentAlignment = Alignment.Center) { Text("Loading more", color = p.muted, fontSize = 13.sp) } }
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
  Column(Modifier.fillMaxWidth().surfaceLook(21).padding(Sp.m)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.size(40.dp).clip(rs(12)).background(br))
      Spacer(Modifier.width(Sp.m))
      Column(Modifier.weight(1f)) { bar(Modifier.fillMaxWidth(0.5f).height(16.dp)) }
      Spacer(Modifier.width(Sp.s))
      Box(Modifier.width(62.dp).height(36.dp).clip(rs(40)).background(br))
    }
    bar(Modifier.padding(top = Sp.s).fillMaxWidth().height(13.dp))
    bar(Modifier.padding(top = Sp.xs).fillMaxWidth(0.7f).height(13.dp))
    bar(Modifier.padding(top = Sp.s).fillMaxWidth(0.85f).height(12.dp))
  }
}

/** One browse category: its name, icon, icon colour and the words that put an item in it. */
class MarketCat(val name: String, val icon: String, val tone: androidx.compose.ui.graphics.Color, val words: List<String>)

object MarketCats {
  val all = listOf(
    MarketCat("AI models & agents", "cpu", Tone.sky, listOf("ai", "llm", "model", "agent", "gpt", "claude", "gemini", "openai", "prompt", "mcp")),
    MarketCat("APIs", "plug", Tone.teal, listOf("api", "rest", "graphql", "webhook", "openapi", "sdk", "swagger")),
    MarketCat("Automation & workflows", "zap", Tone.amber, listOf("automation", "workflow", "zapier", "n8n", "cron", "schedule", "pipeline", "ci/cd", "actions")),
    MarketCat("Chat history", "clock", Tone.slate, listOf("history", "transcript", "conversation", "session", "log of chats")),
    MarketCat("Code", "code", Tone.green, listOf("code", "git", "github", "gitlab", "lint", "test", "debug", "refactor", "compiler", "programming", "developer", "typescript", "python", "kotlin")),
    MarketCat("Contacts & leads", "user", Tone.pink, listOf("contact", "lead", "crm", "hubspot", "people", "prospect", "salesforce")),
    MarketCat("Databases", "table", Tone.orange, listOf("database", "sql", "postgres", "mysql", "sqlite", "mongo", "supabase", "redis", "firebase", "vector")),
    MarketCat("Designs & media", "palette", Tone.pink, listOf("design", "figma", "image", "video", "audio", "media", "ui", "ux", "svg", "animation", "photo", "css", "color")),
    MarketCat("Email & messages", "message-square", Tone.sky, listOf("email", "gmail", "outlook", "slack", "discord", "telegram", "sms", "message", "chat", "teams")),
    MarketCat("Engineering", "settings", Tone.slate, listOf("engineering", "architecture", "devops", "docker", "kubernetes", "infrastructure", "performance", "security", "review")),
    MarketCat("Files & documents", "file-text", Tone.green, listOf("file", "document", "pdf", "docx", "xlsx", "pptx", "drive", "dropbox", "markdown", "spreadsheet", "slides")),
    MarketCat("Finances", "gauge", Tone.amber, listOf("finance", "stripe", "payment", "invoice", "bank", "accounting", "quickbooks", "stock", "crypto", "budget")),
    MarketCat("Logs & errors", "activity", Tone.red, listOf("log", "error", "sentry", "monitor", "observability", "trace", "datadog", "crash", "incident")),
    MarketCat("Marketing", "star", Tone.orange, listOf("marketing", "seo", "ads", "campaign", "social", "analytics", "brand", "content", "copywriting")),
    MarketCat("Notes & memory", "bookmark", Tone.lime, listOf("note", "memory", "notion", "obsidian", "journal", "knowledge", "wiki", "todo")),
    MarketCat("Reference docs", "clipboard", Tone.teal, listOf("docs", "documentation", "reference", "guide", "manual", "cheatsheet", "spec", "tutorial", "learn")),
    MarketCat("Sales", "badge-check", Tone.green, listOf("sales", "deal", "pipeline", "quote", "proposal", "outreach", "customer")),
    MarketCat("Servers & cloud", "cloud", Tone.sky, listOf("server", "cloud", "aws", "azure", "gcp", "cloudflare", "vercel", "deploy", "hosting", "linux", "nginx")),
    MarketCat("Tickets & tasks", "circle-check", Tone.amber, listOf("ticket", "task", "jira", "linear", "asana", "trello", "issue", "project management", "kanban")),
    MarketCat("Websites", "globe", Tone.teal, listOf("website", "web", "html", "browser", "scrape", "landing", "seo", "frontend", "react", "page"))
  )
}

/** The categories as a pull-up sheet: two columns of coloured tiles. */
@Composable
fun MarketCategories(current: String, onClose: () -> Unit, onPick: (String) -> Unit) {
  val p = LocalPal.current
  AppSheet(onClose) {
    Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(horizontal = Sp.l, vertical = Sp.l)) {
      Text("Categories", color = p.text, style = Type.title)
      Text("Show only one kind of extension.", color = p.muted, style = Type.secondary, modifier = Modifier.padding(top = 2.dp, bottom = Sp.l))
      val all = listOf<MarketCat?>(null) + MarketCats.all
      all.chunked(2).forEachIndexed { r, pair ->
        Row(Modifier.fillMaxWidth().padding(bottom = Sp.m).enter(Mx.stagger(r), dyDp = 8f), horizontalArrangement = Arrangement.spacedBy(Sp.m)) {
          pair.forEach { c ->
            val name = c?.name ?: ""
            val sel = name == current
            Row(Modifier.weight(1f).heightIn(min = 56.dp).clip(rs(16)).background(if (sel) p.accent.copy(alpha = 0.16f) else p.surface).pressable { Haptic.select(); onPick(name) }.padding(horizontal = Sp.m, vertical = Sp.s), verticalAlignment = Alignment.CenterVertically) {
              val tone = c?.tone ?: p.text
              Box(Modifier.size(34.dp).clip(rs(11)).background(tone.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { Lucide(c?.icon ?: "layout-grid", tone, 19.dp) }
              Spacer(Modifier.width(Sp.s))
              Text(c?.name ?: "All", color = p.text, fontSize = 14.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, lineHeight = 18.sp, modifier = Modifier.weight(1f))
            }
          }
          if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
      }
    }
  }
}
