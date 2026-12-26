package com.nexaai.app

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Remote MCP servers run by the services themselves. Every address here was checked against the vendor's own documentation or the MCP connector docs. */
object Catalog {
  private fun c(name: String, domain: String, url: String, desc: String) = DItem(0, name, desc, url, "", domain)
  val connectors = listOf(
    c("GitHub", "github.com", "https://api.githubcopilot.com/mcp/", "Read repositories, issues and pull requests, and work with them."),
    c("Notion", "notion.so", "https://mcp.notion.com/mcp", "Search and edit your Notion pages and databases."),
    c("Linear", "linear.app", "https://mcp.linear.app/mcp", "Find, create and update Linear issues and projects."),
    c("Atlassian", "atlassian.com", "https://mcp.atlassian.com/v2/mcp", "Jira tickets and Confluence pages."),
    c("Sentry", "sentry.io", "https://mcp.sentry.dev/mcp", "Look into errors and issues in your Sentry projects."),
    c("Stripe", "stripe.com", "https://mcp.stripe.com", "Look up customers, payments, subscriptions and invoices."),
    c("Supabase", "supabase.com", "https://mcp.supabase.com/mcp", "Query and manage your Supabase projects and databases."),
    c("Vercel", "vercel.com", "https://mcp.vercel.com", "Documentation, projects, deployments and build logs."),
    c("Hugging Face", "huggingface.co", "https://huggingface.co/mcp", "Search models, datasets and Spaces on the Hub."),
    c("Intercom", "intercom.com", "https://mcp.intercom.com/mcp", "Customer conversations, tickets and user data."),
    c("Box", "box.com", "https://mcp.box.com/", "Ask questions about the content stored in Box."),
    c("Airtable", "airtable.com", "https://mcp.airtable.com/mcp", "Read and update your Airtable bases."),
    c("Cloudflare Docs", "cloudflare.com", "https://docs.mcp.cloudflare.com/mcp", "Search the Cloudflare documentation."),
    c("DeepWiki", "deepwiki.com", "https://mcp.deepwiki.com/mcp", "Ask questions about public GitHub repositories. No sign-in needed.")
  )
  fun search(q: String): List<DItem> { val s = q.trim().lowercase(); return connectors.filter { s.isEmpty() || (it.name + " " + it.desc).lowercase().contains(s) } }
}

private object Favicons {
  private val http = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS).build()
  val cache = HashMap<String, androidx.compose.ui.graphics.ImageBitmap?>()
  /** Fetched straight from the service's own website. */
  fun load(domain: String): androidx.compose.ui.graphics.ImageBitmap? {
    for (path in listOf("apple-touch-icon.png", "favicon.ico")) try {
      http.newCall(Request.Builder().url("https://$domain/$path").build()).execute().use { r ->
        if (r.isSuccessful) { val b = r.body!!.bytes(); android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size)?.let { return it.asImageBitmap() } }
      }
    } catch (e: Exception) { }
    return null
  }
}

/** A square icon for a connector: the service's own icon when it has one, otherwise its first letter on a tinted tile. */
@Composable
fun BrandTile(name: String, domain: String, size: Dp = 40.dp) {
  val p = LocalPal.current
  var img by remember(domain) { mutableStateOf(Favicons.cache[domain]) }
  LaunchedEffect(domain) {
    if (domain.isNotEmpty() && !Favicons.cache.containsKey(domain)) { val b = withContext(Dispatchers.IO) { Favicons.load(domain) }; Favicons.cache[domain] = b; img = b }
  }
  val shape = rs((size.value * 0.28f).toInt())
  val hue = (name.fold(7) { a, ch -> a * 31 + ch.code } and 0x7fffffff) % 360
  Box(Modifier.size(size).clip(shape).background(if (img != null) Color.White else Color.hsv(hue.toFloat(), 0.35f, if (p.dark) 0.45f else 0.9f)), contentAlignment = Alignment.Center) {
    Crossfade(img, animationSpec = tween(260, easing = NxEase), label = "brand") { b ->
      if (b != null) Image(b, null, Modifier.fillMaxSize().padding(size * 0.14f))
      else Text(name.take(1).uppercase(), color = if (p.dark) Color.White else Color(0xFF222222), fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Medium)
    }
  }
}

/** A tile with a line icon, for things that have no website icon (skills, plugins). */
@Composable
fun IconTile(icon: String, size: Dp = 40.dp) {
  val p = LocalPal.current; val shape = rs((size.value * 0.28f).toInt())
  Box(Modifier.size(size).clip(shape).background(p.bg), contentAlignment = Alignment.Center) { Lucide(icon, p.text, size * 0.5f) }
}

/** Three-way choice for one tool: Ask, Always, Never. */
@Composable
fun PermSeg(value: String, small: Boolean = false, onChange: (String) -> Unit) {
  val p = LocalPal.current
  Row(Modifier.clip(rs(40)).background(p.bg).padding(2.dp)) {
    listOf("ask" to "Ask", "always" to "Allow", "never" to "Block").forEach { (k, l) ->
      val sel = value == k
      val bg by animateColorAsState(if (sel) p.accent else Color.Transparent, tween(220, easing = NxEase), label = "seg")
      Text(l, color = if (sel) p.onAccent else p.muted, fontSize = if (small) 12.sp else 13.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(rs(40)).background(bg).pressable { onChange(k) }.padding(horizontal = if (small) 10.dp else 12.dp, vertical = Sp.xs))
    }
  }
}

@Composable
fun ConnectorsScreen(st: AppState, back: () -> Unit) {
  val p = LocalPal.current
  var name by remember { mutableStateOf("") }
  var url by remember { mutableStateOf("") }
  var open by remember { mutableStateOf<String?>(null) }
  Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Sp.l, vertical = Sp.s)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (!LocalInWindow.current) { androidx.compose.material3.IconButton(back) { Lucide("arrow-left", p.text, 24.dp) }
      Text("Connectors", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.Medium) }
    }
    Text("Let Nexa use your apps. You sign in on the service's own website, and you choose what each tool may do.", color = p.muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(vertical = Sp.s))
    val ctxL = androidx.compose.ui.platform.LocalContext.current
    var locals by remember { mutableStateOf<List<LocalMcp.Item>>(emptyList()) }
    LaunchedEffect(st.connectors.size, Engine.state) { locals = withContext(kotlinx.coroutines.Dispatchers.IO) { LocalMcp.list(ctxL) }.filter { !it.installed } }
    if (locals.isNotEmpty()) {
      SectionTitle("Built in, runs on this phone")
      GroupCard {
        locals.forEach { it ->
          var went by remember(it.title) { mutableStateOf(false) }
          Row(Modifier.fillMaxWidth().padding(vertical = Sp.s), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
              Text(it.title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
              Text(it.desc, color = p.muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Spacer(Modifier.width(Sp.m))
            if (went && st.installs.none { x -> x.title == it.title && x.error != null }) StatusPill("Installing", "warn") else Text("Install", color = p.onAccent, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
              modifier = Modifier.clip(rs(40)).background(p.accent).pressable { went = true; st.installLocal(it) }.padding(horizontal = Sp.l, vertical = Sp.s))
          }
        }
      }
      Spacer(Modifier.height(Sp.l))
    }
    if (st.connectors.isEmpty()) Text("No connectors yet. Pick one in Discover, or add an address below.", color = p.muted, fontSize = 14.sp, modifier = Modifier.padding(bottom = Sp.m))
    st.connectors.forEach { c ->
      val shape = rs(16)
      val on = c.tools.isNotEmpty(); val isOpen = open == c.id
      val rot by animateFloatAsState(if (isOpen) 180f else 0f, tween(300, easing = NxEase), label = "chev")
      Column(Modifier.fillMaxWidth().padding(bottom = Sp.m).depth(6, shape).clip(shape).background(p.card).animateContentSize(tween(320, easing = NxEase))) {
        Row(Modifier.fillMaxWidth().pressable { open = if (isOpen) null else c.id }.padding(Sp.m), verticalAlignment = Alignment.CenterVertically) {
          BrandTile(c.name, c.domain, 40.dp)
          Spacer(Modifier.width(Sp.m))
          Column(Modifier.weight(1f)) {
            Text(c.name, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(if (on) "Connected · ${c.tools.size} tools" else "Not set up", color = p.muted, fontSize = 13.sp)
          }
          if (!on) {
            Text("Set up", color = p.onAccent, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
              modifier = Modifier.padding(end = Sp.s).clip(rs(40)).background(p.accent).pressable { st.connect(c.id, null) }.padding(horizontal = Sp.l, vertical = Sp.s))
          }
          Lucide("chevron-down", p.muted, 20.dp, Modifier.rotate(rot))
        }
        AnimatedVisibility(isOpen, enter = fadeIn(tween(260, easing = NxEase)) + expandVertically(tween(320, easing = NxEase)), exit = fadeOut(tween(120)) + shrinkVertically(tween(240, easing = NxEase))) {
          Column(Modifier.padding(horizontal = Sp.m).padding(bottom = Sp.m)) {
            Spacer(Modifier.height(1.dp))
            if (on) {
              Row(Modifier.fillMaxWidth().padding(vertical = Sp.m), verticalAlignment = Alignment.CenterVertically) {
                Text("All ${c.tools.size} tools", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                PermSeg(if (c.tools.all { c.permFor(it.name) == c.permFor(c.tools[0].name) }) c.permFor(c.tools[0].name) else "", true) { st.setAllToolPerms(c, it) }
              }
              c.tools.forEachIndexed { i, t ->
                if (i > 0) Spacer(Modifier.height(1.dp))
                Column(Modifier.padding(vertical = Sp.s)) {
                  Text(t.name, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                  if (t.desc.isNotBlank()) Text(t.desc.trim().replace(Regex("\\s+"), " "), color = p.muted, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 3, modifier = Modifier.padding(top = 2.dp, bottom = Sp.s))
                  PermSeg(c.permFor(t.name), true) { st.setToolPerm(c, t.name, it) }
                }
              }
            } else Text("Sign in to see what ${c.name} can do.", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = Sp.m))
            Row(Modifier.padding(top = Sp.xs)) {
              AppTextButton({ st.connect(c.id, null) }, contentPadding = PaddingValues(end = 16.dp)) { Text(if (on) "Sign in again" else "Sign in", color = p.text) }
              AppTextButton({ st.confirm("Remove ${c.name}?", "Nexa will stop using it and forget your sign-in.", "Remove") { st.removeConn(c) } }) { Text("Remove", color = p.err) }
            }
          }
        }
      }
    }
    Spacer(Modifier.height(Sp.s))
    Text("Add by address", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    Text("For a remote MCP server that isn't in Discover.", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp, bottom = Sp.m))
    Field("Name", name) { name = it }
    Field("Address", url) { url = it }
    Pill("Add connector") { val n = name; val u = url; st.confirm("Add an outside server?", "A custom MCP server can read what Nexa sends it and return anything, including instructions meant to trick the AI. Only add servers you trust. Nexa will ask before every action that writes, runs commands or uses the network, and will never auto-approve them.", "Add") { st.addConn(n, u) }; name = ""; url = "" }
    Spacer(Modifier.height(Sp.l))
  }
}

/** Installs show as small cards at the bottom of the screen. Nothing is blocked, and several can run at once. Each has a smooth rounded bar and a real percentage. */
@Composable
fun InstallOverlay(st: AppState) {
  Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Sp.l, vertical = Sp.m), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      st.installs.toList().forEach { i -> key(i) { InstallCard(st, i) } }
    }
  }
}

@Composable
private fun InstallCard(st: AppState, i: Install) {
  val p = LocalPal.current
  val finished = i.done || i.error != null
  LaunchedEffect(finished) { if (finished) i.hidden = false }
  val shown = remember { androidx.compose.animation.core.MutableTransitionState(false) }
  shown.targetState = !i.hidden || finished
  AnimatedVisibility(shown, enter = slideInVertically(tween(340, easing = NxEase)) { it } + fadeIn(tween(220)), exit = slideOutVertically(tween(260, easing = NxEase)) { it } + fadeOut(tween(180))) {
    val prog by animateFloatAsState(i.progress.coerceIn(0f, 1f), tween(650, easing = NxEase), label = "prog")
    val bad = i.error != null
    Column(Modifier.fillMaxWidth().swipeAway(i.title) { if (i.done || bad) st.dropInstall(i) else i.hidden = true }.androidx_shadow().clip(rs(24)).background(p.pop).padding(horizontal = Sp.l, vertical = Sp.m)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text(if (i.done) i.title + " added" else if (bad) "Couldn't add " + i.title else "Adding " + i.title, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
          AnimatedContent(i.error ?: i.step, transitionSpec = { (fadeIn(tween(200)) + slideInVertically(tween(240, easing = NxEase)) { it / 3 }) togetherWith fadeOut(tween(100)) }, label = "step") { t ->
            Text(t, color = p.muted, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
          }
        }
        Spacer(Modifier.width(Sp.s))
        if (i.done) Lucide("check", p.ok, 20.dp)
        else if (bad) Lucide("x", p.err, 20.dp)
        else Text((prog * 100).toInt().toString() + "%", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(Sp.s)); Box(Modifier.size(32.dp).clip(rs(40)).pressable { if (i.done || bad) st.dropInstall(i) else i.hidden = true }, contentAlignment = Alignment.Center) { Lucide("x", p.muted, 16.dp) }
      }
      Spacer(Modifier.height(Sp.s))
      Box(Modifier.fillMaxWidth().height(8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(p.line)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(if (i.done) 1f else prog.coerceAtLeast(0.03f)).clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(if (bad) p.err else p.accent))
      }
    }
  }
}

private fun Modifier.androidx_shadow(): Modifier = this.shadow(14.dp, androidx.compose.foundation.shape.RoundedCornerShape(24.dp), ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
