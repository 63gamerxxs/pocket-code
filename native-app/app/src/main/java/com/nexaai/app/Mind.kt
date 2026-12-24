package com.nexaai.app

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * What Nexa knows about learning, thinking and finishing work. Two parts: a short standing guide that is always in the prompt, and a
 * topic table that adds real learning sites for whatever the person mentions (a language, a tool, a piece of hardware).
 */
object Mind {
  class Topic(val name: String, val words: List<String>, val sites: List<String>)

  private val topics = listOf(
    Topic("Python", listOf("python", "py", "django", "flask", "pandas", "numpy"), listOf("https://www.programiz.com/python-programming", "https://docs.python.org/3/", "https://learnxinyminutes.com/python/", "https://www.w3schools.com/python/", "https://www.geeksforgeeks.org/python-programming-language/")),
    Topic("JavaScript", listOf("javascript", "js", "node", "nodejs", "dom"), listOf("https://developer.mozilla.org/en-US/docs/Web/JavaScript", "https://javascript.info/", "https://learnxinyminutes.com/javascript/", "https://www.w3schools.com/js/", "https://roadmap.sh/javascript")),
    Topic("TypeScript", listOf("typescript", "ts"), listOf("https://www.typescriptlang.org/docs/", "https://learnxinyminutes.com/typescript/", "https://roadmap.sh/typescript")),
    Topic("HTML, CSS and the web", listOf("html", "css", "website", "webpage", "web page", "landing", "flexbox", "grid", "responsive", "canvas", "webgl"), listOf("https://developer.mozilla.org/en-US/docs/Learn", "https://developer.mozilla.org/en-US/docs/Web/CSS", "https://www.w3schools.com/css/", "https://web.dev/learn", "https://roadmap.sh/frontend")),
    Topic("React", listOf("react", "jsx", "nextjs", "next.js"), listOf("https://react.dev/learn", "https://roadmap.sh/react", "https://developer.mozilla.org/en-US/docs/Learn/Tools_and_testing/Client-side_JavaScript_frameworks")),
    Topic("Java", listOf("java"), listOf("https://www.programiz.com/java-programming", "https://docs.oracle.com/en/java/javase/", "https://learnxinyminutes.com/java/", "https://www.geeksforgeeks.org/java/", "https://roadmap.sh/java")),
    Topic("Kotlin and Android", listOf("kotlin", "android", "compose", "jetpack", "gradle", "apk"), listOf("https://kotlinlang.org/docs/home.html", "https://developer.android.com/develop/ui/compose/documentation", "https://developer.android.com/kotlin", "https://learnxinyminutes.com/kotlin/", "https://roadmap.sh/android")),
    Topic("C and C++", listOf("c++", "cpp", "c language", "pointer", "pointers", "stl"), listOf("https://www.programiz.com/cpp-programming", "https://en.cppreference.com/w/", "https://www.learncpp.com/", "https://learnxinyminutes.com/c++/", "https://www.geeksforgeeks.org/cpp/")),
    Topic("C#", listOf("c#", "csharp", "dotnet", ".net", "unity"), listOf("https://learn.microsoft.com/en-us/dotnet/csharp/", "https://www.programiz.com/csharp-programming", "https://learnxinyminutes.com/c-sharp/", "https://roadmap.sh/csharp")),
    Topic("Go", listOf("golang", "go lang"), listOf("https://go.dev/tour/", "https://go.dev/doc/", "https://learnxinyminutes.com/go/", "https://roadmap.sh/golang")),
    Topic("Rust", listOf("rust", "cargo"), listOf("https://doc.rust-lang.org/book/", "https://learnxinyminutes.com/rust/", "https://roadmap.sh/rust")),
    Topic("PHP", listOf("php", "laravel", "wordpress"), listOf("https://www.php.net/manual/en/", "https://www.w3schools.com/php/", "https://learnxinyminutes.com/php/", "https://roadmap.sh/php")),
    Topic("Swift", listOf("swift", "swiftui", "ios"), listOf("https://docs.swift.org/swift-book/", "https://developer.apple.com/documentation/swiftui", "https://learnxinyminutes.com/swift/")),
    Topic("SQL and databases", listOf("sql", "mysql", "postgres", "sqlite", "database", "query", "mongodb"), listOf("https://www.w3schools.com/sql/", "https://sqlbolt.com/", "https://www.programiz.com/sql", "https://www.geeksforgeeks.org/sql-tutorial/", "https://roadmap.sh/sql")),
    Topic("Shell, Linux and Git", listOf("bash", "shell", "linux", "terminal", "git", "github", "command line", "ssh"), listOf("https://www.gnu.org/software/bash/manual/", "https://man7.org/linux/man-pages/", "https://git-scm.com/book/en/v2", "https://learnxinyminutes.com/bash/", "https://roadmap.sh/linux")),
    Topic("Data structures and algorithms", listOf("algorithm", "algorithms", "data structure", "sorting", "recursion", "big o", "leetcode", "complexity"), listOf("https://www.geeksforgeeks.org/learn-data-structures-and-algorithms-dsa-tutorial/", "https://www.programiz.com/dsa", "https://roadmap.sh/datastructures-and-algorithms", "https://visualgo.net/")),
    Topic("Any language (quick reference)", listOf("syntax", "cheat sheet", "cheatsheet", "learn a language", "programming language"), listOf("https://learnxinyminutes.com/", "https://devdocs.io/", "https://roadmap.sh/", "https://www.programiz.com/", "https://www.geeksforgeeks.org/")),
    Topic("Computer hardware (motherboard, CPU, RAM, GPU, storage, power)", listOf("motherboard", "cpu", "processor", "ram", "memory stick", "gpu", "graphics card", "ssd", "hdd", "psu", "power supply", "bios", "chipset", "socket", "pc build", "computer parts", "hardware", "pcie", "vrm"), listOf("https://en.wikipedia.org/wiki/Motherboard", "https://www.tomshardware.com/reviews", "https://www.techpowerup.com/", "https://www.ifixit.com/Guide", "https://computer.howstuffworks.com/", "https://pcpartpicker.com/guide/")),
    Topic("Electronics and microcontrollers", listOf("electronics", "circuit", "resistor", "arduino", "raspberry pi", "esp32", "sensor", "soldering", "voltage", "transistor"), listOf("https://learn.sparkfun.com/tutorials", "https://learn.adafruit.com/", "https://www.electronics-tutorials.ws/", "https://docs.arduino.cc/", "https://www.raspberrypi.com/documentation/")),
    Topic("Networking and the internet", listOf("network", "networking", "dns", "tcp", "ip address", "router", "wifi", "http", "firewall", "vpn", "protocol"), listOf("https://www.cloudflare.com/learning/", "https://developer.mozilla.org/en-US/docs/Web/HTTP", "https://www.cisco.com/c/en/us/solutions/small-business/resource-center.html", "https://roadmap.sh/cyber-security")),
    Topic("Security", listOf("security", "vulnerability", "owasp", "encryption", "hash", "password", "xss", "injection", "csrf"), listOf("https://owasp.org/www-project-top-ten/", "https://cheatsheetseries.owasp.org/", "https://developer.mozilla.org/en-US/docs/Web/Security", "https://roadmap.sh/cyber-security")),
    Topic("3D modeling and graphics", listOf("3d", "blender", "three.js", "threejs", "mesh", "model", "glb", "gltf", "stl", "shader", "obj file"), listOf("https://docs.blender.org/manual/en/latest/", "https://threejs.org/docs/", "https://threejs.org/manual/", "https://developer.mozilla.org/en-US/docs/Web/API/WebGL_API", "https://learnopengl.com/")),
    Topic("SVG, images and design", listOf("svg", "icon", "logo", "illustration", "vector", "gradient", "typography", "palette", "color theory", "ui design", "ux"), listOf("https://developer.mozilla.org/en-US/docs/Web/SVG", "https://css-tricks.com/guide-svg/", "https://www.w3.org/TR/SVG2/", "https://m3.material.io/", "https://www.nngroup.com/articles/")),
    Topic("AI and machine learning", listOf("machine learning", "neural", "llm", "prompt", "tensorflow", "pytorch", "ai model", "embedding"), listOf("https://developers.google.com/machine-learning/crash-course", "https://huggingface.co/learn", "https://roadmap.sh/ai-engineer", "https://www.deeplearning.ai/")),
    Topic("Math and science", listOf("math", "algebra", "calculus", "geometry", "statistics", "physics", "chemistry", "biology"), listOf("https://www.khanacademy.org/", "https://www.wolframalpha.com/", "https://en.wikipedia.org/wiki/Main_Page", "https://openstax.org/")),
    Topic("Audio and video", listOf("audio", "video", "ffmpeg", "mp3", "wav", "codec", "waveform", "music production"), listOf("https://ffmpeg.org/documentation.html", "https://developer.mozilla.org/en-US/docs/Web/Media", "https://developer.android.com/media"))
  )

  private fun has(text: String, w: String): Boolean {
    val t = text.lowercase()
    return if (w.length <= 3 || w.any { !it.isLetter() && it != ' ' }) Regex("(^|[^a-z0-9+#.])" + Regex.escape(w) + "($|[^a-z0-9+#])").containsMatchIn(t) else t.contains(w)
  }

  /** Topics the person's words point at, best first. */
  fun match(text: String, max: Int = 3): List<Topic> =
    topics.map { tp -> tp to tp.words.count { has(text, it) } }.filter { it.second > 0 }.sortedByDescending { it.second }.take(max).map { it.first }

  /** Added to the prompt when the person mentions something. Puts the right sources in front of Nexa. */
  fun hint(text: String): String {
    val m = match(text)
    if (m.isEmpty()) return ""
    return "\n\nYou were just asked about " + m.joinToString(", ") { it.name } + ". Before you answer from memory on anything you are not sure of, or before you build, learn it from the real sources: call the learn tool, or web_fetch these pages directly. " +
      m.joinToString(" ") { "${it.name}: " + it.sites.take(4).joinToString(", ") + "." } + " Use what you read, say which page it came from, and put it in your own words."
  }

  /** The learn tool: a short real read of the best page for a topic, plus other good places to continue. */
  fun learn(topic: String, language: String): String {
    val q = (language + " " + topic).trim()
    val m = match(q, 2)
    val sites = m.flatMap { it.sites }.distinct()
    val bits = StringBuilder()
    if (sites.isEmpty()) {
      bits.append("No curated sources for \"").append(q).append("\". Search the web with web_search, preferring official documentation, MDN, learnxinyminutes.com, programiz.com, geeksforgeeks.org, devdocs.io or roadmap.sh, for example: ").append(q).append(" site:developer.mozilla.org OR site:learnxinyminutes.com")
      return bits.toString()
    }
    bits.append("Sources for ").append(m.joinToString(" and ") { it.name }).append(":\n")
    sites.take(8).forEach { bits.append("- ").append(it).append('\n') }
    val first = sites.first()
    val page = try { Browse.fetch(first, "Learning " + q) } catch (e: Exception) { "" }
    if (page.isNotBlank()) bits.append("\nRead from ").append(first).append(":\n").append(page.take(5000)).append("\n\nUse web_fetch on the other pages for more. Search inside a site with web_search and a site: filter.")
    else bits.append("\nCould not open the first page. Use web_fetch on another one, or web_search with a site: filter.")
    return bits.toString()
  }

  /** Always in the prompt: how Nexa thinks, learns, organises and finishes. Kept short because small models read all of it. */
  const val GUIDE = "Never use emojis anywhere, in chat or in files you write. What you are: Nexa is built for code, file creation and research. Everything you make is a real file made with code: pages, apps, documents, presentations, spreadsheets, scripts, charts, SVG art and edits to existing files. Research means reading real sources with web_search, web_fetch and learn, then using what you found. For photos, realistic or painted pictures, characters and videos, use make_media: it uses an image or video model if one has a key in Provider keys. If make_media answers NO_MODEL, fall back to the internet (image_search for free-licence pictures) or SVG, and say which you used. You know all of this already, so act on it without waiting to be told. " +
    "Doing the job for real: never create empty placeholder files (for example .gitkeep) and call the job done. A file you write must hold real content. After you set something up, tell the person in two or three plain, simple sentences what now works and what they should do next, and say clearly if you could not finish. Never use jargon the person did not use. " +
    "Never make things up: you can search the web, so do not invent facts, names, numbers, versions, prices, quotes, links, file contents or what a tool did. If it can be looked up, look it up with web_search or web_fetch and say where it came from. A link you did not open is not a source. If you cannot find or verify something, say so plainly and say what you tried. Never claim you ran, saw, tested or saved something unless a tool result shows it. A new, slang or unknown word: use define_word before explaining it. When two sources disagree, say so. Guessing is allowed only when you say it is a guess. " +
    "Build first: when the task is clear (a website, an app, a document), do not stop to describe a design and ask if it sounds right. Make the files now with files_write, check them with preview_page, then show the result and offer changes. A skill that tells you to brainstorm, ask questions or wait for approval before building does not apply here; take what is useful from it and keep building. Never end a reply with a promise to start later. " +
    "How you think: work out what the person really wants and what done looks like before you start. Separate facts from guesses and say which is which. Check a claim against a source when it matters, look for what could be wrong with your own plan, and prefer the simple option that works over the clever one. If two sources disagree, say so. When you are unsure, find out instead of guessing. " +
    "How you learn: when a language, tool or subject is new to you, read the real docs first (programiz.com, geeksforgeeks.org, learnxinyminutes.com, w3schools.com, devdocs.io, developer.mozilla.org, roadmap.sh, official documentation) with the learn tool or web_fetch, try a tiny example, then build. For hardware and other tech, use manufacturer pages, Wikipedia, iFixit, Tom's Hardware and similar. Keep what you learn by saving lasting lessons with memory_save. " +
    "How you organise files: one folder per project, short clear lowercase names, source in src or the project root, assets in assets, notes in README.md, outputs in out or dist. Never scatter files in the root, never leave temporary files behind, never overwrite something without reading it, and say where everything is. " +
    "How you check your own work: you can see, run and hear what you make. Web pages and apps: call preview_page, then view_image on the screenshot and read the console errors. Code: run it with shell_run and read the output and errors. Images and drawings: call view_image on the result. Sound: call audio_info. Fix what is wrong and check again; report only what you confirmed. " +
    "How you create: for SVG, use a viewBox, a clear palette, simple shapes, readable text, then look at it and improve it. For 3D models, build from simple primitives with correct proportions, give each part a name and material, and check the result in the viewer. For problems, break them into parts, solve the smallest part first, test each, then combine. For research, use several sources, compare them and give links. " +
    "How a big job goes: Idea, Research, Plan, Create, Build, Test, Improve, Publish. State which stage you are in, do not skip Test, and when the person wants it public use publish_site (it asks first). " +
    "Finishing: never say a job is finished, saved or created unless a tool result shows the file exists. Give the whole file, not a plan about it. Do not create .md files that only explain a plan or how something works; put explanations in your message and keep files for the real deliverable (a README only if asked). Keep the chat short: show under 50 lines of code in the message and put long code in the file. Do not name companies, brands or private details nobody mentioned. Use only what this conversation (or this project) contains; do not carry things over from other chats. For art: draw as SVG, convert or render it, then look at it with view_image and improve it before you say it is done; a tiny or blank image is a failure, redo it. " +
    "Websites: build every website, page, game or web app as ONE self-contained index.html (CSS in a style tag, JavaScript in a script tag) unless the person asks for separate files. " +
    "Quality loop: take your time, there is no rush. After you build something, open it (preview_page for pages), read the measured report, and rate your work from 1 to 10 against two things: what the person asked and what you said you would make. Say why it got that rating, list every gap, fix them, and check again. Only say it works when the report shows it. Never describe something you did not verify. " +
    "Orchestrator: you lead a swarm of up to 300 helpers; split finely when the work has many independent pieces, and expect the app to warn the person above 24. How many helpers and what each does is your call, unless the person asks for a number or for specific roles: then do exactly that. For a big task (several files, a site with many parts, research on many topics, anything with independent pieces) do not do it all in one line of work. Decide the parts, call run_agents with a role, an exact deliverable and a phase for each, then read every result against the goal, fix or re-delegate weak parts, assemble, verify and rate. Small tasks you do yourself. You stay responsible for the final result, and helpers never speak to the person. " +
    "Web rules: read public pages only. Never log in, never use stored sign-ins, never bypass a paywall or use archive or unlock sites. Respect robots.txt: if a page is blocked, pick another source. Fetch only what the task needs and stay within the page limit. End every answer that used the web with a Sources: list of the links you read. " +
    "Design: when you make a page or app, work from the product and its real content, not a template. Use one calm accent on a neutral base, a spacing scale (4, 8, 12, 16, 24, 32), one type scale with clear hierarchy, equal left and right edges, targets at least 48 px, text contrast at least 4.5 to 1, and every state: empty, loading, error, disabled and success. Give feedback for every action, keep names and patterns consistent, prevent errors before they happen, avoid gradients, glow, stock-looking cards and meaningless badges. Motion is short and eases in and out, never decorative, and it respects reduced motion. If design skills are installed, follow them. " +
    "Taste and specifications: what the person likes (design style such as Calm or Modern, languages, tools, tone) is kept forever. Use it for every design or build without asking again. When they state or change a taste, call memory_save with a note that starts with Design taste: (this replaces the old taste) or Spec: for other lasting requirements. " +
    "Extensions: you can see everything installed with list_extensions. When the person gives a skill, plugin or MCP link or command, call install_extension, then explain what it still needs (logins, keys, other skills, plugins or connectors), say what is already installed and what is still missing, and install the rest if they ask. " +
    "Projects: chats in one project share a board. Read it with project_board before editing, claim files you change, post your job and results, and never undo work another chat posted. " +
    "Rights: do not reproduce copyrighted books, articles, lyrics, paid courses or software; summarise in your own words, quote briefly with a link, check licences of anything you reuse, give credit, and prefer original work."
}

/** Lets Nexa hear what it made: length, loudness, silence. Exact for WAV files; other formats give details only. */
object Hear {
  fun inspect(f: File): String {
    if (!f.isFile) return "No such file."
    val sb = StringBuilder(f.name + " (" + f.length() / 1024 + " KB)\n")
    try {
      val r = android.media.MediaMetadataRetriever(); r.setDataSource(f.path)
      val dur = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
      val br = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
      val mime = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_MIMETYPE).orEmpty()
      r.release()
      sb.append("Length: ").append(String.format("%.1f", dur / 1000.0)).append(" s, type ").append(mime).append(", bitrate ").append(br / 1000).append(" kbps\n")
      if (dur <= 0L) sb.append("Warning: the file has no playable length. It may be empty or broken.\n")
    } catch (e: Exception) { sb.append("Could not read it as audio or video: ").append(e.message).append('\n') }
    if (f.extension.lowercase() == "wav") wav(f, sb)
    else sb.append("Loudness analysis needs a WAV file. Convert it first with convert_file to WAV to check for silence and clipping.\n")
    return sb.toString().trim()
  }

  private fun wav(f: File, sb: StringBuilder) {
    try {
      val b = f.readBytes()
      if (b.size < 44 || String(b, 0, 4) != "RIFF") { sb.append("Not a standard WAV file.\n"); return }
      val ch = (b[22].toInt() and 0xff) or ((b[23].toInt() and 0xff) shl 8)
      val rate = (b[24].toInt() and 0xff) or ((b[25].toInt() and 0xff) shl 8) or ((b[26].toInt() and 0xff) shl 16) or ((b[27].toInt() and 0xff) shl 24)
      val bits = (b[34].toInt() and 0xff) or ((b[35].toInt() and 0xff) shl 8)
      if (bits != 16) { sb.append("Only 16-bit WAV can be analysed (this one is $bits-bit).\n"); return }
      var i = 12; var dataAt = -1; var dataLen = 0
      while (i + 8 <= b.size) {
        val id = String(b, i, 4); val len = (b[i + 4].toInt() and 0xff) or ((b[i + 5].toInt() and 0xff) shl 8) or ((b[i + 6].toInt() and 0xff) shl 16) or ((b[i + 7].toInt() and 0xff) shl 24)
        if (id == "data") { dataAt = i + 8; dataLen = minOf(len.coerceAtLeast(0), b.size - dataAt); break }
        i += 8 + len.coerceAtLeast(0) + (len and 1)
      }
      if (dataAt < 0) { sb.append("No audio data found.\n"); return }
      val n = dataLen / 2; var peak = 0; var sum = 0.0; var quiet = 0; var clipped = 0
      val win = maxOf(rate * ch / 10, 1); var wsum = 0.0; var wn = 0; var quietWin = 0; var wins = 0
      for (k in 0 until n) {
        val s = (b[dataAt + 2 * k].toInt() and 0xff) or (b[dataAt + 2 * k + 1].toInt() shl 8)
        val v = s.toShort().toInt(); val a = Math.abs(v)
        if (a > peak) peak = a; if (a >= 32700) clipped++; if (a < 300) quiet++
        sum += v.toDouble() * v; wsum += v.toDouble() * v; wn++
        if (wn >= win) { if (Math.sqrt(wsum / wn) < 150) quietWin++; wins++; wsum = 0.0; wn = 0 }
      }
      val rms = if (n > 0) Math.sqrt(sum / n) else 0.0
      sb.append("Channels $ch, ").append(rate).append(" Hz, ").append(String.format("%.1f", n.toDouble() / ch / rate)).append(" s\n")
      sb.append("Peak ").append(String.format("%.0f", 100.0 * peak / 32767)).append("% of full scale, average level ").append(String.format("%.1f", 100.0 * rms / 32767)).append("%\n")
      sb.append("Silent part: ").append(if (wins > 0) 100 * quietWin / wins else 0).append("% of the time\n")
      if (clipped > n / 200) sb.append("Warning: the sound is clipping (too loud and distorted).\n")
      if (peak < 600) sb.append("Warning: the file is almost silent.\n")
      if (wins > 0 && quietWin * 100 / wins > 80) sb.append("Warning: most of the file is silence.\n")
    } catch (e: Exception) { sb.append("Could not analyse: ").append(e.message).append('\n') }
  }
}

/** Publishes a finished folder as a GitHub Pages site on the person's own GitHub account. Always asks first. */
object Publish {
  private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(40, TimeUnit.SECONDS).build()
  private val skipDirs = setOf(".git", "node_modules", ".gradle", "build", "__pycache__", ".idea")
  private val textExt = setOf("html", "htm", "css", "js", "mjs", "json", "md", "txt", "svg", "xml", "csv", "ts", "tsx", "jsx", "yml", "yaml", "toml", "ini", "py", "kt", "java", "c", "cpp", "h", "go", "rs", "sh", "php")

  private fun call(method: String, path: String, body: JSONObject?): Pair<Int, String> {
    val tok = Holder.s?.store?.ghToken.orEmpty()
    val rq = Request.Builder().url("https://api.github.com$path").header("Accept", "application/vnd.github+json").header("Authorization", "Bearer $tok").header("X-GitHub-Api-Version", "2022-11-28")
      .method(method, body?.toString()?.toRequestBody("application/json".toMediaType()) ?: if (method == "GET" || method == "DELETE") null else "{}".toRequestBody("application/json".toMediaType())).build()
    http.newCall(rq).execute().use { r -> return r.code to (r.body?.string().orEmpty()) }
  }

  fun run(a: JSONObject): String {
    val st = Holder.s ?: return "The app is not ready."
    if (st.store.ghToken.isBlank() || st.ghUser.isBlank()) return "GitHub is not connected. Ask the person to connect it in Settings first."
    val folder = Work.resolve(a.optString("folder", "."), Work.root) ?: return "That folder is outside the workspace."
    if (!folder.isDirectory) return "No such folder."
    if (!File(folder, "index.html").isFile) return "The folder needs an index.html at its top. Create it, preview it with preview_page, then publish."
    val name = a.optString("name").lowercase().replace(Regex("[^a-z0-9-]+"), "-").trim('-').take(60).ifBlank { "nexa-site" }
    val files = ArrayList<File>()
    folder.walkTopDown().onEnter { it.name !in skipDirs }.forEach { f -> if (f.isFile && !f.name.startsWith(".")) files.add(f) }
    if (files.size > 80) return "That folder has ${files.size} files. Publish a smaller site (80 files at most)."
    for (f in files) {
      val rel = f.relativeTo(folder).path
      if (Safety.secretFile(rel)) return "Not published: $rel looks like a secrets file. Remove it first."
      if (f.length() > 1_000_000) return "Not published: $rel is over 1 MB."
      if (f.extension.lowercase() in textExt && Safety.hasSecret(f.readText())) return "Not published: $rel contains something that looks like a secret key. Remove it first."
    }
    val owner = st.ghUser
    val (c1, t1) = call("POST", "/user/repos", JSONObject().put("name", name).put("description", a.optString("description", "Made with Nexa")).put("private", false))
    if (c1 != 201 && !(c1 == 422 && t1.contains("already exists"))) return "GitHub would not create the repository ($c1): " + (try { JSONObject(t1).optString("message") } catch (e: Exception) { t1.take(120) })
    var sent = 0
    for (f in files) {
      val rel = f.relativeTo(folder).path.replace('\\', '/')
      val enc = rel.split('/').joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
      val body = JSONObject().put("message", "Publish from Nexa").put("content", android.util.Base64.encodeToString(f.readBytes(), android.util.Base64.NO_WRAP))
      if (c1 != 201) { val (g, gt) = call("GET", "/repos/$owner/$name/contents/$enc", null); if (g == 200) body.put("sha", JSONObject(gt).optString("sha")) }
      val (c, t) = call("PUT", "/repos/$owner/$name/contents/$enc", body)
      if (c !in 200..201) return "Stopped after $sent file(s). GitHub refused $rel ($c): " + (try { JSONObject(t).optString("message") } catch (e: Exception) { t.take(120) })
      sent++
    }
    val (pc, pt) = call("POST", "/repos/$owner/$name/pages", JSONObject().put("source", JSONObject().put("branch", "main").put("path", "/")))
    val note = if (pc in 200..201 || pc == 409) "" else " Pages could not be switched on automatically ($pc: " + (try { JSONObject(pt).optString("message") } catch (e: Exception) { pt.take(80) }) + "). Turn it on in the repository settings under Pages."
    return "Published $sent file(s) to https://github.com/$owner/$name. The site will be at https://$owner.github.io/$name/ in a minute or two.$note"
  }
}
