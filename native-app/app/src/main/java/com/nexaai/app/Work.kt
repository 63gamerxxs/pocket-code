package com.nexaai.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** The folder Nexa works in. Everything the shell, the editor and the AI's file tools touch lives here, and nothing outside it. */
object Work {
  lateinit var root: File
  private lateinit var base: Context

  fun init(ctx: Context) { base = ctx.applicationContext; root = File(ctx.filesDir, "work").also { it.mkdirs() } }

  /** Each project has its own folder; chats outside projects share the general one. Nothing crosses between them. */
  fun dirFor(id: String): File = (if (id.isEmpty()) File(base.filesDir, "work") else File(base.filesDir, "work-projects/" + id.replace(Regex("[^A-Za-z0-9_-]"), "_"))).also { it.mkdirs() }
  fun useProject(id: String) { root = dirFor(id) }

  /** Resolves a path inside the workspace, or null if it would leave it. */
  fun resolve(rel: String, base: File = root): File? {
    val f = (if (rel.startsWith("/")) File(root, rel.removePrefix("/")) else File(base, rel)).canonicalFile
    val r = root.canonicalPath
    return if (f.path == r || f.path.startsWith("$r/")) f else null
  }

  fun rel(f: File): String = f.canonicalPath.removePrefix(root.canonicalPath).removePrefix("/").ifEmpty { "." }

  fun list(dir: File): List<File> = (dir.listFiles() ?: emptyArray()).sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))

  /** Path to last-modified time for every file in the workspace, so new or changed files can be spotted. */
  fun snapshot(): Map<String, Long> = root.walkTopDown().filter { it.isFile }.take(3000).associate { it.path to it.lastModified() }

  fun recent(limit: Int = 100): List<File> = root.walkTopDown().filter { it.isFile }.sortedByDescending { it.lastModified() }.take(limit).toList()

  fun read(f: File, max: Int = 200_000): String = f.inputStream().use { i -> val b = ByteArray(max + 1); val n = i.read(b).coerceAtLeast(0); String(b, 0, minOf(n, max)) + if (n > max) "\n…(file continues)" else "" }

  /** Runs a shell line on this phone in [cwd]. Lines of output go to [onLine] as they arrive. Returns the exit code, or -1 on timeout. */
  fun run(cmd: String, cwd: File, timeoutSec: Long = 120, onLine: (String) -> Unit): Int {
    if (NexaCli.matches(cmd)) { NexaCli.run(cmd) { onLine(it) }; return 0 }
    if (Regex("^\\s*(npx|npm|node|pnpm|yarn|bun|deno)(\\s|$)").containsMatchIn(cmd)) {
      onLine("This phone has no Node.js command line, so npx and npm cannot run in the shell. Do this instead:")
      onLine("1. Skills and plugins: use `npx skills add owner/repo` or `nexa skills add owner/repo`. Those work here.")
      onLine("2. Any other npm package or script: use the render tool and choose GitHub. It runs on Linux with Node, npm and npx, then returns the files.")
      onLine("3. Plain JavaScript for a web page: write it into the page and check it with preview_page.")
      return 127
    }
    Safety.shellBlocked(cmd)?.let { onLine("Blocked: $it"); return 126 }
    val pb = ProcessBuilder("/system/bin/sh", "-c", cmd).directory(cwd).redirectErrorStream(true)
    pb.environment().apply { put("HOME", root.path); put("PATH", "/system/bin:/system/xbin"); put("TMPDIR", root.path); put("PWD", cwd.path) }
    val p = pb.start()
    val t = Thread { try { p.inputStream.bufferedReader().forEachLine(onLine) } catch (e: Exception) { } }.also { it.isDaemon = true; it.start() }
    val done = p.waitFor(timeoutSec, TimeUnit.SECONDS)
    if (!done) { p.destroyForcibly(); t.join(500); return -1 }
    t.join(1500); return p.exitValue()
  }

  // ---- tools the AI can use in code mode
  @Volatile var mediaStore: Store? = null
  val toolNames = setOf("define_word", "learn", "preview_page", "audio_info", "publish_site", "file_info", "files_list", "files_read", "files_write", "shell_run", "git_read", "git_write", "web_search", "web_fetch", "make_presentation", "make_document", "make_zip", "image_edit", "video_trim", "convert_file", "browser", "download_file", "phone", "image_search", "make_media", "make_image", "make_chart", "make_spreadsheet", "files_edit", "files_search", "use_skill", "save_skill", "run_agents", "view_image", "github", "list_extensions", "install_extension", "project_board", "exit_plan_mode")

  /** Tools that produce a file; the person gets a card for each. */
  val writers = setOf("make_media", "make_image", "make_chart", "make_spreadsheet", "files_edit", "files_write", "make_presentation", "make_document", "make_zip", "image_edit", "video_trim", "convert_file")
  fun outPath(a: JSONObject): String = a.optString("path").ifEmpty { a.optString("output") }
  val codeOnly = setOf("shell_run", "git_read", "git_write")
  /** Git actions that leave the phone, discard work or switch branches always ask first, even when Ask is off. */
  fun gitRisky(a: JSONObject) = a.optString("action") in setOf("push", "pull", "clone", "restore", "checkout")

  fun tools(code: Boolean = true): JSONArray {
    fun fn(name: String, desc: String, props: JSONObject, req: List<String>) = JSONObject().put("type", "function").put("function",
      JSONObject().put("name", name).put("description", desc).put("parameters", JSONObject().put("type", "object").put("properties", props).put("required", JSONArray(req))))
    fun s(d: String) = JSONObject().put("type", "string").put("description", d)
    val all = JSONArray()
      .put(fn("plan_tasks", "Write down everything the person asked for as a short checklist (3 to 8 items, plain words). Call it first when a request has several parts or needs several steps. Then call task_done as each item is finished.", JSONObject().put("tasks", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")).put("description", "The tasks, in order")), listOf("tasks")))
      .put(fn("task_done", "Tick off one task on the checklist you wrote with plan_tasks.", JSONObject().put("number", JSONObject().put("type", "integer").put("description", "Task number, starting at 1")), listOf("number")))
      .put(fn("run_team", "Send the finished work to a team of 7 reviewers who work at the same time: Designer, Commenter, Reviewer, Gap checker (what is missing), Bug checker (what is wrong), Tester and Security checker. Use it after you create or change code or files, then apply the fixes that matter. Give the goal and the workspace files to check.", JSONObject().put("goal", s("What the work is supposed to do")).put("files", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")).put("description", "Workspace file paths to check, at most 8")), listOf("goal", "files")))
      .put(fn("define_word", "Look up what a word, slang term or tech term means in real dictionaries (never guess). Remembers it for next time.", JSONObject().put("word", s("The word or short phrase")), listOf("word")))
      .put(fn("learn", "Learn a topic from real sources before you answer or build. Give the topic (and the language if it is about code). It opens the best matching page from sites such as programiz.com, geeksforgeeks.org, learnxinyminutes.com, w3schools.com, devdocs.io, developer.mozilla.org, roadmap.sh and official docs, and lists more pages to open with web_fetch. Works for hardware and other tech too.", JSONObject().put("topic", s("What to learn, for example flexbox, pointers, motherboard VRM, SQL joins")).put("language", s("Programming language or field, optional")), listOf("topic")))
      .put(fn("preview_page", "Look at a web page you made: opens an HTML file from the workspace in a hidden browser, waits for it to run and returns a measured report: layout size, headings, controls and their positions, overflow, broken images, font sizes, visible text and every console error. Use it after building any page, game or web app, rate the result against what was asked, and fix what the report shows.", JSONObject().put("path", s("Path of the .html file in the workspace")), listOf("path")))
      .put(fn("audio_info", "Listen to a sound or video file you made: returns its length, type, loudness, how much of it is silent, and warns about clipping, silence or a broken file. Exact for WAV; other formats return length and type.", JSONObject().put("path", s("Path of the audio or video file in the workspace")), listOf("path")))
      .put(fn("publish_site", "Publish a finished website folder on the person's own GitHub account with GitHub Pages and return its address. The folder needs an index.html. Test it with preview_page first. The person is always asked before it publishes. Files that look like secrets are refused.", JSONObject().put("folder", s("Folder in the workspace that holds index.html")).put("name", s("Repository name, lowercase letters, numbers and dashes")).put("description", s("One line about the site")), listOf("folder", "name")))
      .put(fn("file_info", "Find out what a file is: its size, what its extension means, what its first bytes say, and readable strings inside. Use it for any file you do not recognise (for example .sparkprofile, .nbt, .dat). If it is still unknown, search the web for the extension, then try to open it with shell_run.", JSONObject().put("path", s("Workspace path of the file")), listOf("path")))
      .put(fn("make_presentation", "Create a designed PowerPoint (.pptx). Themes: midnight, light, ocean, sunset, forest, paper. Slide layouts: title (first slide, optional image on the right), section, bullets (optional image beside text), image (full-bleed photo with caption), quote, cards (2-4 columns). Keep bullets short (max about 5 per slide). Images can be workspace paths or http(s) URLs (use image_search or download_file first to get real pictures).", JSONObject().put("path", s("Output path ending in .pptx")).put("title", s("Deck title")).put("theme", s("Theme name, default midnight")).put("slides", JSONObject().put("type", "array").put("description", "Slides in order").put("items", JSONObject().put("type", "object").put("properties", JSONObject().put("layout", s("title, section, bullets, image, quote or cards; omit to pick automatically")).put("title", s("Slide title")).put("subtitle", s("Subtitle or caption")).put("text", s("Short paragraph above the bullets")).put("bullets", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string"))).put("image", s("Workspace path or URL of a picture")).put("quote", s("Quote text for the quote layout")).put("author", s("Quote author")).put("cards", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object").put("properties", JSONObject().put("title", s("Card heading")).put("text", s("Card text")))))))), listOf("path", "title", "slides")))
      .put(fn("image_search", "Search the internet for free-licence pictures (photos, illustrations). Returns direct image URLs with author and licence. Then call download_file to save one to the workspace, and use it in slides or documents.", JSONObject().put("query", s("What the picture should show, in a few words")), listOf("query")))
      .put(fn("ask_user", "Ask the person one or a few questions with answer choices, only when you truly cannot continue without the answer. Almost always build first with sensible defaults and let them adjust afterwards. Use it when the answer changes what you build (style, audience, version, which option) and you cannot reasonably decide yourself. For one question, fill question and options. For a few related questions in one card (the person pages through them, with Skip and Next), fill questions instead: each item needs q, options and optionally multiple; question/options are then ignored.", JSONObject().put("question", s("The question")).put("options", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")).put("description", "2 to 5 answer choices")).put("multiple", JSONObject().put("type", "boolean").put("description", "True if they may pick several")).put("questions", JSONObject().put("type", "array").put("description", "2 to 4 questions for one paged card, each {q, options, multiple}").put("items", JSONObject().put("type", "object").put("properties", JSONObject().put("q", s("The question")).put("options", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string"))).put("multiple", JSONObject().put("type", "boolean"))))), listOf("question", "options")))
      .put(fn("exit_plan_mode", "Show the person your plan and ask for approval. Required before any change when plan mode is on.", JSONObject().put("plan", s("Short numbered plan")), listOf("plan")))
      .put(fn("list_extensions", "List every skill, connector (MCP) and plugin the person has installed, with whether each is on and what login or setup it still needs. Call it before you install anything and whenever the person asks what they have.", JSONObject(), emptyList()))
      .put(fn("install_extension", "Install a skill, plugin or MCP connector from a GitHub link or owner/repo name, an https connector address, or an npx/npm/pip/uv command. Then read the new skill with use_skill, find what it still needs (logins, keys, other plugins), compare with list_extensions and tell the person step by step.", JSONObject().put("link", s("GitHub link, owner/repo, connector https address or install command")), listOf("link")))
      .put(fn("project_board", "Shared notes for every chat in this project. Actions: read (see what other chats are doing and which files they claimed), release (give a file back), post (tell the others what you did or plan; give role and text), claim (reserve a file path so another chat does not edit it). Read it before editing project files and claim files you will change.", JSONObject().put("action", s("read, post or claim")).put("role", s("Your job in this project, a few words")).put("text", s("Note to post")).put("path", s("File path to claim")), listOf("action")))
      .put(fn("use_skill", "Load the full instructions of one installed skill. Call it as soon as the user's request matches a skill in the installed list, before doing the work. Never ask permission first; the user already allowed it by installing the skill.", JSONObject().put("name", s("Skill name from the installed list")), listOf("name")))
      .put(fn("save_skill", "Save a reusable skill the user can run later by typing / and its name. Use it for routines the user wants to repeat (an automation). The body must be exact, complete step-by-step instructions.", JSONObject().put("name", s("Short lowercase name, letters and dashes")).put("description", s("One line: when to use it")).put("body", s("The full instructions")), listOf("name", "description", "body")))
      .put(fn("run_agents", "Swarm: run up to 300 helper agents on one big task (more than 24 helpers makes the app warn the person first). You are the orchestrator. Helpers in the same phase run at the same time (12 at once by default for big swarms, 3 for small ones); a helper with a higher phase starts after the lower phases finish and receives their results. Use phase 1 for research and building parts, phase 2 for assembling, phase 3 for review. Each helper can read and search project files, edit files no other chat claimed, and search the web. A task may set agent to the name of an installed skill or a named agent (made by the person, or from a plugin's agents/ folder) to give that helper its fixed instructions instead of writing a role and task from scratch; several named agents can run together in one call. Returns every helper's result. Choose the number of helpers and what each does yourself, unless the person asks: if they name a number of helpers, a role or what a helper should do, follow that exactly (the most is 300; if they ask for more, use 300 and say so). Many small helpers are faster than a few big ones: split finely when the work has many independent pieces. If they ask how many should work at the same time, set at_once (1 to 30).", JSONObject().put("at_once", JSONObject().put("type", "integer").put("description", "How many helpers work at the same time, 1 to 30. Default 3, or 12 when there are more than 8 helpers")).put("context", s("Shared background every helper needs")).put("tasks", JSONObject().put("type", "array").put("description", "The parts").put("items", JSONObject().put("type", "object").put("properties", JSONObject().put("role", s("Short role, e.g. Researcher")).put("task", s("What this helper must produce, with the exact files or format")).put("phase", JSONObject().put("type", "integer").put("description", "1, 2 or 3. Default 1"))).put("required", JSONArray(listOf("role", "task"))))), listOf("tasks")))
      .put(fn("view_image", "Look at a picture: a web image address (https) or an image file in the workspace (for example a screenshot from the browser tool, a poster you made, or a photo the user sent). The picture is shown to you in the next message. Use it to check your own visual work, read a design, or understand an image on a website.", JSONObject().put("source", s("https address or workspace path of a .png, .jpg or .webp")), listOf("source")))
      .put(fn("memory_search", "Look through the person's saved private notes for something relevant (their preferences, facts about them, earlier decisions). Only call this when a past detail would change your answer.", JSONObject().put("query", s("Keywords to look for")), listOf("query")))
      .put(fn("memory_save", "Save one short durable note about the person (a preference, a fact they told you, a standing decision). Not for temporary things, secrets, passwords or sensitive identification.", JSONObject().put("note", s("One short sentence")), listOf("note")))
      .put(fn("app_setting", "Turn one of Nexa's own app settings on or off right away, and show a small on/off switch for it in the chat. Use this the moment the person asks to turn something on or off, or to change an app setting, in plain words (\"turn on voice replies\", \"stop remembering things\", \"enable notifications\") - never say you cannot change a setting before trying this first.", JSONObject().put("name", JSONObject().put("type", "string").put("description", "memory, notifications, voice_reply, code_mode, incognito or full_control (full_control=true means act right away without asking first; a few things still always confirm regardless: publishing a site, risky git actions, a web form that pays or submits something, and any file change shown as a diff)").put("enum", JSONArray(listOf("memory", "notifications", "voice_reply", "code_mode", "incognito", "full_control")))).put("on", JSONObject().put("type", "boolean").put("description", "true to turn it on, false to turn it off")), listOf("name", "on")))
      .put(fn("make_media", "Make a real picture or short video with an AI image or video model, if one has a key in Settings > Models > Provider keys. Use this for photos, realistic or painted pictures, characters and videos. It returns NO_MODEL if no such model exists; then fall back to image_search (free-licence pictures from the internet) or draw it with SVG or make_image. Never fake a photo with code.", JSONObject().put("kind", s("image or video")).put("prompt", s("A detailed description of the picture or video")).put("path", s("Output path such as art/hero.png or clips/intro.mp4")), listOf("kind", "prompt", "path")))
      .put(fn("make_image", "Design a picture (poster, banner, social post, thumbnail, diagram, logo sketch, cover) by drawing it from elements on a canvas, saved as .png or .jpg. Coordinates are pixels from the top left. Plan the layout first: margins of at least 5% of the width, a clear hierarchy, 2 or 3 colours, large readable text.", JSONObject().put("path", s("Output path ending in .png or .jpg")).put("width", JSONObject().put("type", "number").put("description", "Pixels, default 1280")).put("height", JSONObject().put("type", "number").put("description", "Pixels, default 720")).put("background", s("Hex colour like 0F1020, or an array of two hex colours for a gradient")).put("svg", s("Alternative to elements: a complete SVG document string (rect, circle, ellipse, line, polyline, polygon, path, text, g, linearGradient, radialGradient; use fill and stroke attributes, no CSS classes or scripts). Best for diagrams, logos, graphs and illustrations")).put("elements", JSONObject().put("type", "array").put("description", "Drawn in order. rect {x,y,w,h,fill,stroke,strokeWidth,radius,opacity}; circle {x,y,r,fill,stroke}; line {x1,y1,x2,y2,color,width}; text {x,y,w,text,size,color,bold,font sans|serif|mono,align left|center|right}; image {x,y,w,h,path,fit cover|contain,radius,opacity} using a workspace picture").put("items", JSONObject().put("type", "object"))), listOf("path")))
      .put(fn("make_chart", "Draw a bar, line or pie chart as a .png picture from real data.", JSONObject().put("path", s("Output path ending in .png")).put("type", s("bar, line or pie")).put("title", s("Chart title")).put("theme", s("dark or light")).put("labels", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")).put("description", "Category names along the bottom, or the slices of a pie")).put("series", JSONObject().put("type", "array").put("description", "One or more {name, values[]}; values line up with labels. A pie uses only the first series").put("items", JSONObject().put("type", "object"))), listOf("path", "type", "labels", "series")))
      .put(fn("make_spreadsheet", "Create an Excel (.xlsx) workbook. The first row of each sheet is styled as the header and frozen. Numbers become numeric cells. A cell that starts with = is a live formula (for example =SUM(B2:B9)).", JSONObject().put("path", s("Output path ending in .xlsx")).put("sheets", JSONObject().put("type", "array").put("description", "Each sheet: {name, rows: [[cell, cell], ...]}").put("items", JSONObject().put("type", "object"))), listOf("path", "sheets")))
      .put(fn("files_edit", "Change a text or code file by replacing exact text. Read the file first and copy the text to find exactly, with enough surrounding lines to be unique. Prefer this over rewriting the whole file; use files_write only for new files. If it says not found, read the file again; do not retry the same text.", JSONObject().put("path", s("File path")).put("find", s("Exact text to replace, with enough surrounding lines to be unique")).put("replace", s("New text")).put("all", JSONObject().put("type", "boolean").put("description", "Replace every occurrence")), listOf("path", "find", "replace")))
      .put(fn("files_search", "Search the workspace's text and code files for words or a regular expression. Returns file:line matches. Use it to find where something is defined or used before you change it, instead of reading every file.", JSONObject().put("query", s("Text or regex")), listOf("query")))
      .put(fn("make_document", "Create a Word (.docx) document.", JSONObject().put("path", s("Output path ending in .docx")).put("title", s("Document title")).put("blocks", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object").put("properties", JSONObject().put("type", s("heading, paragraph or bullet")).put("text", s("Text"))))), listOf("path", "title", "blocks")))
      .put(fn("make_zip", "Put workspace files or folders into a .zip file.", JSONObject().put("output", s("Output path ending in .zip")).put("paths", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string"))), listOf("output", "paths")))
      .put(fn("image_edit", "Edit a photo in the workspace. ops run in order: resize(width,height), crop(x,y,width,height), rotate(degrees), flip(axis horizontal|vertical), grayscale, brightness(value -100..100), contrast(value -100..100), saturation(value, 1 is normal), text(text,x,y,size,color).", JSONObject().put("input", s("Source image path")).put("output", s("Output path .jpg or .png")).put("ops", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object"))), listOf("input", "output", "ops")))
      .put(fn("video_trim", "Cut a video to a time range without re-encoding.", JSONObject().put("input", s("Source video path")).put("output", s("Output .mp4 path")).put("start", JSONObject().put("type", "number").put("description", "Start in seconds")).put("end", JSONObject().put("type", "number").put("description", "End in seconds, 0 for the end")), listOf("input", "output", "start")))
      .put(fn("files_list", "List files and folders in the project workspace.", JSONObject().put("path", s("Folder path, relative to the workspace. Use . for the top.")), listOf("path")))
      .put(fn("files_read", "Read a text file in the project workspace. Read a file before you change it, and read it only once; keep what you learned.", JSONObject().put("path", s("File path")), listOf("path")))
      .put(fn("files_write", "Create or overwrite a file in the project workspace. Folders are created as needed. Keep each call under about 150 lines: for a bigger file write the first part, then call again with append = true for each next part. A call that is too long gets cut off and fails.", JSONObject().put("path", s("File path")).put("content", s("The new content, or the next part when append is true")).put("append", JSONObject().put("type", "boolean").put("description", "Add to the end of the file instead of replacing it")), listOf("path", "content")))
      .put(fn("web_search", "Search the web. The search is shown in the browser and logged for the person.", JSONObject().put("query", s("Search query")).put("reason", s("Why this search helps the task, in one short sentence")), listOf("query", "reason")))
      .put(fn("web_fetch", "Open a web page and read its text. It is shown in a browser tab and logged for the person.", JSONObject().put("url", s("Full http or https address")).put("reason", s("Why this page is needed, in one short sentence")), listOf("url", "reason")))
      .put(fn("git_read", "Read the git repository in the project folder (Nexa Code). Actions: status, diff (unstaged, optional paths), diff_staged, log (count), show (name = commit), branches. Use status and diff before every commit.", JSONObject().put("action", s("status, diff, diff_staged, log, show or branches")).put("dir", s("Repository folder, default the workspace root")).put("paths", s("Optional files, comma separated")).put("count", JSONObject().put("type", "integer")).put("name", s("Commit for show")), listOf("action")))
      .put(fn("git_write", "Change the git repository (Nexa Code). Actions: init, clone (url, dir = a new empty folder), add (paths, default all), commit (message), branch (name), checkout (name), restore (paths, discards edits), pull, push (GitHub only). Always run git_read status and diff first, write a short message that says why, and never commit secrets or build output. The person approves push, pull, clone, restore and checkout.", JSONObject().put("action", s("init, clone, add, commit, branch, checkout, restore, pull or push")).put("dir", s("Repository folder, default the workspace root")).put("paths", s("Files, comma separated")).put("message", s("Commit message")).put("name", s("Branch name")).put("url", s("https address for clone")), listOf("action")))
      .put(fn("shell_run", "Run a shell command on the phone inside the workspace. Only the phone's built-in tools exist (ls, cat, grep, sed, cp, mv, mkdir, etc.). No package manager. Use it to run code, scripts and tests and read their output and exit status; one command per call, and read the whole error before you try again.", JSONObject().put("command", s("The command line")), listOf("command")))
    all.put(fn("github", "Read from the GitHub account the person connected. Read only. Give a path of the GitHub REST API, for example /user/repos, /repos/OWNER/REPO, /repos/OWNER/REPO/contents/PATH, /repos/OWNER/REPO/issues, /repos/OWNER/REPO/commits. Use it to find the person's own repositories instead of asking them for the owner name.", JSONObject().put("path", s("API path that starts with /")), listOf("path")))
    all.put(fn("browser", "Use a real browser Nexa controls in the background: open a page, read it, list its links, click something, or type into a field. Pages are checked first and never shown on screen. Actions: open (url), read, links, click (text or selector), type (selector, value, optional submit), back.", JSONObject().put("action", s("open, read, links, click, type or back")).put("url", s("Address for open")).put("text", s("Visible text of the thing to click")).put("selector", s("CSS selector")).put("value", s("Text to type")).put("submit", JSONObject().put("type", "boolean")), listOf("action")))
    all.put(fn("phone", "Do what a phone assistant does. Actions: info (date, time, battery), alarm (hour, minute, label), timer (seconds, label), open_app (name), dial (number), sms (number, text; drafted, the person presses send), navigate (query), open_url (url), search (query), camera, event (title, start as ISO date-time; opens the calendar to save), flashlight (on), volume (level 0-100, up, down or mute), media (what: play, pause, next, previous), settings (page: wifi, bluetooth, display, sound, battery, airplane, location).", JSONObject().put("action", s("The action")).put("hour", JSONObject().put("type", "integer")).put("minute", JSONObject().put("type", "integer")).put("seconds", JSONObject().put("type", "integer")).put("label", s("Label")).put("name", s("App name")).put("number", s("Phone number")).put("text", s("Message text")).put("query", s("Search or place")).put("url", s("Address")).put("title", s("Event title")).put("start", s("ISO date-time")).put("on", JSONObject().put("type", "boolean")).put("level", s("Volume")).put("what", s("Media command")).put("page", s("Settings page")), listOf("action")))
    all.put(fn("download_file", "Download a file or a whole GitHub repository (a github.com/owner/repo address) into a workspace. Set project to the name of one of the user's projects to put it there, otherwise it goes to the current workspace. Set extract to unpack a zip. Use this for plugins, skills and other files the user asks for.", JSONObject().put("url", s("Address of the file or GitHub repo")).put("path", s("Where to save it inside the workspace, e.g. plugins/graphify.zip")).put("project", s("Project name; leave empty for the current workspace")).put("extract", JSONObject().put("type", "boolean")), listOf("url")))
    all.put(fn("convert_file", "Convert a workspace file to another format. On the phone: txt, md, csv, json or html to pdf or docx; docx or pptx to txt; png, jpg, webp or bmp to each other or to pdf; video or audio to m4a (audio only); zip to a folder (output is the folder name). mp3 and office formats not listed need the render tool on GitHub.", JSONObject().put("input", s("Source file path")).put("output", s("Output path; the extension picks the format")), listOf("input", "output")))
    all.put(fn("render", "Run a script for work a phone cannot do: encoding video, heavy image rendering, or command-line tools such as graphify. The person is asked whether to run it on GitHub (Linux with Python, Node, pip, apt) or on the phone, and must confirm. On GitHub the script runs with bash in a folder where the input files are under in/ with their workspace paths, and it must write results to out/ (these come back to the workspace). On the phone it runs as a plain shell command in the workspace with only built-in tools.", JSONObject().put("script", s("Shell script to run")).put("inputs", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")).put("description", "Workspace files the script needs")), listOf("script")))
    if (code) return all
    val keep = JSONArray(); for (k in 0 until all.length()) { val n = all.getJSONObject(k).getJSONObject("function").getString("name"); if (n !in codeOnly) keep.put(all.get(k)) }
    return keep
  }

  /** What the person will be asked to approve, in plain words. */
  fun describe(name: String, a: JSONObject) = when (name) {
    "define_word" -> "Look up: ${a.optString("word").take(40)}"
    "learn" -> "Learn: ${a.optString("topic").take(60)}"
    "preview_page" -> "Preview ${a.optString("path").takeLast(60)}"
    "audio_info" -> "Listen to ${a.optString("path").takeLast(60)}"
    "publish_site" -> "Publish ${a.optString("folder")} as a public website at ${Holder.s?.ghUser.orEmpty()}.github.io/${a.optString("name")}"
    "file_info" -> "Identify ${a.optString("path")}"
    "plan_tasks" -> "Write the task list"
    "task_done" -> "Finish task ${a.optInt("number")}"
    "run_team" -> "Checking the work"
    "files_write" -> "Write ${a.optString("path")}"
    "shell_run" -> "Run: ${a.optString("command").take(120)}"
    "git_read", "git_write" -> Git.describe(name == "git_write", a)
    "files_read" -> "Read ${a.optString("path")}"
    "make_presentation", "make_document" -> "Create ${a.optString("path")}"
    "make_zip", "image_edit", "video_trim", "convert_file" -> "Create ${a.optString("output")}"
    "github" -> "GitHub: ${a.optString("path").take(60)}"
    "web_search" -> "Search: ${a.optString("query")}"
    "web_fetch" -> "Open ${a.optString("url").take(80)}"
    "browser" -> "Browser: ${a.optString("action")} ${a.optString("url", a.optString("text")).take(70)}"
    "download_file" -> "Download ${a.optString("url").take(80)}"
    "phone" -> "Phone: ${a.optString("action")}"
    "make_media" -> "Make ${a.optString("kind")}: ${a.optString("path")}"
    "make_image", "make_spreadsheet", "make_chart", "files_edit" -> "Create ${a.optString("path")}"
    "files_search" -> "Search files: ${a.optString("query").take(50)}"
    "image_search" -> "Find images: ${a.optString("query").take(60)}"
    "ask_user" -> "Ask: ${a.optString("question").take(70)}"
    "memory_search" -> "Check memory: ${a.optString("query").take(50)}"
    "memory_save" -> "Save a note"
    "app_setting" -> "Turn ${a.optString("name").replace("_", " ")} ${if (a.optBoolean("on")) "on" else "off"}"
    "view_image" -> "Look at image: ${a.optString("source").takeLast(60)}"
    "save_skill" -> "Save skill: ${a.optString("name").take(40)}"
    "run_agents" -> "Run ${a.optJSONArray("tasks")?.length() ?: 0} agents together"
    "exit_plan_mode" -> "Plan for approval"
    "list_extensions" -> "List installed skills, connectors and plugins"
    "install_extension" -> "Install ${a.optString("link").take(60)}"
    "project_board" -> "Project board: ${a.optString("action")}"
    "use_skill" -> "Use skill: ${a.optString("name").take(40)}"
    else -> "List ${a.optString("path", ".")}"
  }

  fun needsApproval(name: String) = name == "shell_run" || name == "publish_site" || name == "git_write"

  fun call(name: String, a: JSONObject): String = try {
    when (name) {
      "define_word" -> Words.define(Holder.s!!.store, a.optString("word"))
      "learn" -> Mind.learn(a.optString("topic"), a.optString("language"))
      "preview_page" -> { val f = resolve(a.optString("path"), root); if (f == null || !f.isFile) "No such file in the workspace." else AgentBrowser.testPage(f) }
      "audio_info" -> { val f = resolve(a.optString("path"), root); if (f == null) "That path is outside the workspace." else Hear.inspect(f) }
      "publish_site" -> Publish.run(a)
      "github" -> Gh.api(a.optString("path"))
      "web_search" -> Browse.search(a.optString("query"), a.optString("reason"))
      "web_fetch" -> Browse.fetch(a.optString("url"), a.optString("reason"))
      "browser" -> AgentBrowser.run(a)
      "download_file" -> Fetch.download(a)
      "phone" -> Phone.run(base, a)
      "image_search" -> ImageSearch.run(a.optString("query"))
      "make_media" -> { val f = resolve(a.optString("path"), root) ?: return "That path is outside the workspace."; AiMedia.generate(mediaStore, a.optString("kind"), a.optString("prompt"), f) }
      "make_image" -> { val f = resolve(a.optString("path"), root) ?: return "That path is outside the workspace."; Studio.image(f, a) { r -> resolve(r, root) } }
      "make_chart" -> { val f = resolve(a.optString("path"), root) ?: return "That path is outside the workspace."; Studio.chart(f, a) }
      "make_spreadsheet" -> { val f = resolve(a.optString("path"), root) ?: return "That path is outside the workspace."; Studio.spreadsheet(f, a.optJSONArray("sheets") ?: JSONArray()) }
      "files_edit" -> { val f = resolve(a.optString("path"), root) ?: return "That path is outside the workspace."; Studio.edit(f, a.optString("find"), a.optString("replace"), a.optBoolean("all")) }
      "files_search" -> Studio.search(root, a.optString("query")) { rel(it) }
      "make_presentation" -> { val f = resolve(a.optString("path"), root) ?: return "That path is outside the workspace."; Make.presentation(f, a.optString("title"), a.optJSONArray("slides") ?: JSONArray(), base, a.optString("theme", "midnight"), { r -> resolve(r, root) }) }
      "make_document" -> { val f = resolve(a.optString("path"), root) ?: return "That path is outside the workspace."; Make.document(f, a.optString("title"), a.optJSONArray("blocks") ?: JSONArray()) }
      "make_zip" -> { val f = resolve(a.optString("output"), root) ?: return "That path is outside the workspace."; val ps = a.optJSONArray("paths") ?: JSONArray(); Make.zipFiles(f, (0 until ps.length()).mapNotNull { resolve(ps.optString(it), root) }.filter { it.exists() }) }
      "convert_file" -> { val i = resolve(a.optString("input"), root); val o = resolve(a.optString("output"), root); if (i == null || o == null || !i.isFile) "Input or output path is not valid inside the workspace." else { o.parentFile?.mkdirs(); Convert.run(i, o) } }
      "image_edit" -> { val i = resolve(a.optString("input"), root); val o = resolve(a.optString("output"), root); if (i == null || o == null || !i.isFile) "Input or output path is not in the workspace." else Make.image(i, o, a.optJSONArray("ops") ?: JSONArray()) }
      "video_trim" -> { val i = resolve(a.optString("input"), root); val o = resolve(a.optString("output"), root); if (i == null || o == null || !i.isFile) "Input or output path is not in the workspace." else Make.trim(i, o, a.optDouble("start", 0.0), a.optDouble("end", 0.0)) }
      "files_list" -> { val d = resolve(a.optString("path", "."), root) ?: return "That path is outside the workspace."; list(d).joinToString("\n") { (if (it.isDirectory) "[dir] " else "") + it.name }.ifEmpty { "(empty)" } }
      "file_info" -> { val f = resolve(a.optString("path"), root) ?: return "That path is outside the workspace."; if (!f.isFile) "No such file." else Sniff.describe(f.inputStream().use { i -> val b = ByteArray(65536); val n = i.read(b).coerceAtLeast(0); b.copyOf(n) }, f.name, f.length()) }
      "files_read" -> { val f = resolve(a.optString("path"), root) ?: return "That path is outside the workspace."; if (!f.isFile) "No such file." else read(f) }
      "files_write" -> if (a.optString("content").isBlank() && !a.optBoolean("append")) "Refused: the content is empty. Do not create empty placeholder files such as .gitkeep. Write the real content, or tell the person what is missing." else { val f = resolve(a.optString("path"), root) ?: return "That path is outside the workspace."; f.parentFile?.mkdirs(); if (a.optBoolean("append")) f.appendText(a.optString("content")) else f.writeText(a.optString("content")); "Wrote ${rel(f)} (${f.length()} bytes)" }
      "git_read" -> Git.run(false, a, root)
      "git_write" -> Git.run(true, a, root)
      "shell_run" -> { val sb = StringBuilder(); val code = run(a.optString("command"), root, 60) { if (sb.length < 8000) sb.append(it).append('\n') }; sb.toString().trimEnd() + if (code != 0) "\n(exit $code)" else "" }
      else -> "Unknown tool."
    }
  } catch (e: Exception) { "Failed: ${e.message}" }
}
