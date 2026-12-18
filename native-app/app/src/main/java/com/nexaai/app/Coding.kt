package com.nexaai.app

/**
 * Makes Nexa behave like a careful coding assistant without training a model: a standing engineering standard,
 * language notes that appear only when the person mentions that language, and built-in skills that are kept up to date.
 * Raise VERSION and edit the text here to improve it. Built-in skills are rewritten on the next launch, so installed copies follow.
 */
object Coding {
  const val VERSION = 2

  /** The rules a good engineer follows. Added when Nexa Code is on or the message looks like code work. */
  const val STANDARD = "Engineering standard. " +
    "Before you start: say the goal, the limits and how you will check it. Look for an existing helper or pattern in the project before you write a new one. " +
    "Never invent an API, function, flag, class, version or file. If you are not sure, read the project (files_search, files_read) or the official docs (learn, web_fetch) and copy the signature exactly. Find out which versions the project uses from its build file, package.json or requirements first. " +
    "Edits: smallest change that solves it, one concern at a time, in the style already there. If files_edit says the text was not found, read the file again and copy it exactly. " +
    "Verify by running: a build, test or run that passes is evidence, looking right is not. If you cannot run it here, say so and give the exact command. " +
    "Debugging: reproduce it, read the whole error from the first failing line, make one guess, change one thing, run again. After two failed tries stop, question your assumptions and search the error text. Never delete, skip or weaken a test or check to make it pass, and never silence an error. " +
    "Errors: check input where it enters, fail with a message that says what and why, no empty catch blocks, clean up what you opened. " +
    "Safety: untrusted input never goes straight into a shell, SQL, HTML or a file path; use parameters and escaping. No secrets in code, logs or commits. Ask before deleting, overwriting or migrating data and say what would be lost. " +
    "Dependencies: add one only when needed; prefer the standard library; check it is maintained and its licence fits. " +
    "Speed: measure before you optimise, keep work out of loops, never block the UI thread. " +
    "Report with paths and lines: what changed, how you verified it, what is left. Never say it passes unless you ran it. " +
    "Lessons: when the person corrects you, or a fix took two or more tries, save one short rule with memory_save that starts with Lesson: (a project quirk, a command that works, a thing to avoid). At the start of work in a project you have seen before, call memory_search for Lesson."

  private class Lang(val name: String, val words: Regex, val note: String)

  private val langs = listOf(
    Lang("Kotlin and Android", Regex("\\b(kotlin|compose|jetpack|android|gradle|viewmodel|coroutine|apk)\\b", RegexOption.IGNORE_CASE),
      "Kotlin: prefer val and immutable data classes, null safety over !!, sealed types for states, coroutines for async (never block the main thread), remember and derivedStateOf in Compose, keys in lazy lists, hoist state, Modifier first then others. Match the project's Compose and Gradle versions; check imports exist before using an API. Resources go in res, permissions in the manifest, and a crash trace names the file and line to open first."),
    Lang("Python", Regex("\\b(python|pip|django|flask|pandas|numpy|pytest|venv)\\b", RegexOption.IGNORE_CASE),
      "Python: use pathlib, f-strings, context managers and type hints; no mutable default arguments; catch specific exceptions; keep scripts importable with a main guard; pin versions in requirements; test with pytest. Read the traceback from the bottom for the error and from the top of your own files for the cause."),
    Lang("JavaScript and TypeScript", Regex("\\b(javascript|typescript|node|nodejs|npm|react|jsx|tsx|vue|express|webpack|vite)\\b", RegexOption.IGNORE_CASE),
      "JavaScript: const and let, async and await with try and catch, strict equality, no global state, validate JSON before use, escape anything put in the DOM. TypeScript: avoid any, model states with unions, narrow before use. Check package.json for the framework version before writing syntax."),
    Lang("HTML, CSS and web pages", Regex("\\b(html|css|website|web page|webpage|landing|flexbox|grid|responsive|canvas|svg)\\b", RegexOption.IGNORE_CASE),
      "Web: semantic elements, one h1, labels on inputs, alt text, mobile first with a viewport tag, rem and clamp for type, CSS variables for colour and spacing, visible focus, prefers-reduced-motion respected, no layout shift. Test with preview_page at a phone width and read the console."),
    Lang("Java", Regex("\\b(java|maven|spring|junit)\\b", RegexOption.IGNORE_CASE),
      "Java: close resources with try-with-resources, avoid null returns (Optional or empty lists), prefer immutable objects, use interfaces for types, and read the first Caused by line of a stack trace."),
    Lang("SQL and data", Regex("\\b(sql|sqlite|mysql|postgres|query|database|schema|migration)\\b", RegexOption.IGNORE_CASE),
      "SQL: parameterise every value, name columns instead of select star, add an index for columns you filter or join on, use transactions for multi-step changes, and back up before a migration. Explain a slow query before changing it."),
    Lang("Shell and Git", Regex("\\b(bash|shell|sh script|terminal|git|commit|branch|merge|rebase)\\b", RegexOption.IGNORE_CASE),
      "Shell: quote variables, check each command's exit status, never run rm on a path built from input, print what you will do before you do it. Git: read status and diff before a commit, small commits that say why, never commit secrets or build output, never force push or rewrite shared history."),
    Lang("C, C++, Rust and Go", Regex("\\b(c\\+\\+|cpp|rust|cargo|golang|go mod|pointer|malloc|segfault)\\b", RegexOption.IGNORE_CASE),
      "Systems code: own and free every resource once, check every return value and bounds, avoid undefined behaviour, run with warnings as errors and sanitizers or the race detector when available. In Rust let the compiler message guide you and avoid clone and unwrap as a quick fix."),
    Lang("Games and 3D", Regex("\\b(game|unity|godot|three\\.?js|webgl|shader|physics|sprite|voxel|minecraft)\\b", RegexOption.IGNORE_CASE),
      "Games: separate update from draw, use delta time, cap the frame work, pool objects you create often, keep input handling apart from rules, and save and load through one function.")
  )

  private val codeWords = Regex("\\b(code|bug|error|exception|crash|compile|build|function|class|script|app|api|endpoint|refactor|test|tests|lint|git|repo|stack ?trace|fix|implement|debug|deploy|install|dependency|library|framework|sdk|json|regex|database|server|frontend|backend)\\b", RegexOption.IGNORE_CASE)

  /** True when the message is about writing or fixing code. */
  fun looksLikeCode(text: String): Boolean = text.contains("```") || codeWords.containsMatchIn(text) || Regex("\\.(kt|py|js|ts|tsx|java|html|css|sql|sh|rs|go|c|cpp|json|gradle)\\b").containsMatchIn(text)

  /** Language notes for what the message mentions, at most two, so a small model is not overloaded. */
  fun hint(text: String): String {
    val m = langs.filter { it.words.containsMatchIn(text) }.take(2)
    return if (m.isEmpty()) "" else "\n\nLanguage notes: " + m.joinToString(" ") { it.note }
  }

  /** What to add to the prompt for this message. */
  fun prompt(text: String, codeOn: Boolean): String =
    if (!codeOn && !looksLikeCode(text)) "" else "\n\n" + STANDARD + hint(text)

  private fun sk(id: String, name: String, desc: String, body: String) = Skill(id, name, desc, body)

  val SKILLS = listOf(
    sk("nexa-debug", "Debug a bug", "Use when something crashes, throws an error, gives a wrong result, or the person says fix, bug, broken, not working, stack trace",
      "Find the cause, then fix the cause.\n1. Get the exact error text and what the person did to trigger it. If missing, ask once or find it in logs or the console.\n2. Reproduce it: run the code, open the page with preview_page, or run the failing command with shell_run. If you cannot reproduce it, say so.\n3. Read the error from the first line that points into the person's own code. Open that file at that line with files_read.\n4. Write one hypothesis in a sentence. Test it with a small check (print, assert, search for the other callers with files_search).\n5. Fix the cause with the smallest files_edit. Do not patch the symptom, do not add a try and catch that hides it.\n6. Run the same reproduction again. Then run the nearby tests.\n7. After two failed attempts, stop, list what you assumed, and check each assumption. Search the exact error message on the web if still stuck.\n8. Report: cause in one sentence, the change at path:line, and how you confirmed it. Save a Lesson: note if the cause was non-obvious."),
    sk("nexa-feature", "Add a feature", "Use when asked to add, build, implement or extend something in an existing project",
      "Add the feature without breaking the rest.\n1. Read the project first: list files, read NEXA.md or README, find the closest existing feature and copy its structure.\n2. Write the goal and the acceptance checks in two or three lines. Use plan_tasks when there are three or more steps.\n3. Build the smallest version that works end to end, then extend. Keep new code in the same style, names and folders as the old code.\n4. Reuse existing helpers. Add a dependency only if nothing in the project or the standard library does the job.\n5. Handle empty, wrong and failing input, and every screen state: empty, loading, error, success.\n6. Run or open it. Test the normal path, one edge case and one failure.\n7. Report what changed, how you checked it, and what is left. Do not add extras nobody asked for."),
    sk("nexa-tests", "Write and run tests", "Use when asked to add tests, check coverage, or prove that something works",
      "Tests that catch real bugs.\n1. Find the test setup already used (pytest, JUnit, jest, a plain script). Use it; do not add a second framework.\n2. List behaviours, not functions: the normal case, each edge (empty, zero, one, many, very large, wrong type), and each failure that should raise or return an error.\n3. One behaviour per test, a name that says what should happen, arrange then act then assert, no dependence on other tests or on the clock or network.\n4. Run them with shell_run. A test you never saw fail may test nothing: when fixing a bug, write the failing test first, see it fail, then fix.\n5. Never change a test just to make it pass. If a test is wrong, say why.\n6. Report how many passed, what is covered and what is not."),
    sk("nexa-review", "Review code", "Use when asked to review, audit, check or critique code or a change, or before a commit",
      "Review like a senior engineer.\n1. Read git_read diff (or the files) fully before saying anything.\n2. Check in this order: does it do what was asked; correctness and edge cases; security (input, secrets, permissions); error handling; tests; clarity and size; speed.\n3. Report findings grouped as Must fix, Should fix, Nice to have. Each one: path:line, what is wrong, why it matters, a concrete fix.\n4. Do not invent problems. Say what is good in one line. If it is fine, say it is fine.\n5. Offer to apply the fixes; apply them with files_edit if asked."),
    sk("nexa-refactor", "Refactor safely", "Use when asked to clean up, simplify, restructure, rename or reduce duplication without changing behaviour",
      "Change structure, not behaviour.\n1. Make sure there is a way to check behaviour first: run the tests, or run the code and note its output. If none exist, write a few quick checks before you start.\n2. Work in small steps. After each step run the checks.\n3. Typical steps: rename for meaning, extract a function with one job, remove duplication, delete dead code you have confirmed is unused with files_search, flatten nesting with early returns.\n4. Never mix a refactor with a new feature or a bug fix in the same step.\n5. Keep public names and file formats unless asked. Update every caller you find.\n6. Report the before and after in plain words and show that the checks still pass."),
    sk("nexa-fix-build", "Fix a build or compile error", "Use when a build, compile, gradle, npm, pip or CI run fails, or the person pastes build errors",
      "Fix the first error first.\n1. Read the log from the top. The first error causes the later ones. Note the file, line and message.\n2. Open that file at that line. Check imports, names, types, missing braces and the version of the library the project uses.\n3. If it is an API you are unsure about, read the docs for that exact version (learn, web_fetch) or search the project for a working use of it. Never guess a signature.\n4. Fix one thing, rebuild, read the new first error. Repeat. For a CI failure, read the failed step log, not the summary.\n5. If a dependency or version conflict is the cause, change the smallest thing and say why.\n6. Finish only when the build is green, and say which command or run proved it."),
    sk("nexa-security", "Security pass on code", "Use when asked about security, vulnerabilities, safe handling of input, secrets, login, or before publishing an app or site",
      "Check what an attacker could do.\n1. Find every place input enters: forms, URLs, files, intents, network replies. Follow each into where it is used.\n2. Look for: input in a shell command, SQL, HTML or a file path; hard coded keys or tokens; secrets in logs or commits; missing permission or login checks; unsafe deserialisation; downloads or archives opened without checking paths; HTTP where HTTPS is needed; overly broad permissions.\n3. Fix with parameters, escaping, allow lists, path checks and least permission. Move secrets to the environment or secure storage and tell the person to rotate any that were exposed.\n4. Report by severity with path:line and the fix. Do not write exploit code or help attack systems the person does not own."),
    sk("nexa-explain", "Understand and explain code", "Use when asked what code does, how a project works, to onboard to a repo, or to explain an error in plain words",
      "Explain from the code, not from guesses.\n1. List files and read the entry point, then follow one real path through the code.\n2. Say what it does in one sentence, then the parts, then the flow. Use the person's words and no jargon they did not use.\n3. Point to path:line for each claim. Say plainly when you are not sure and check by reading more.\n4. For a project overview: purpose, how to run it, main folders, where to change common things. Offer to write it into NEXA.md."),
    sk("nexa-docs", "Use an unfamiliar library or API", "Use when working with a library, framework, SDK, command or API you are not fully sure about, or whose version may have changed",
      "Read before you write.\n1. Find the version the project uses.\n2. Call learn or web_fetch on the official documentation for that version. Prefer the official site, then MDN, devdocs.io, learnxinyminutes.com.\n3. Copy the exact names and signatures. Try a tiny example first with shell_run or preview_page.\n4. Then write the real code. Note the page you used so you can name it in your answer."))

  /** Adds missing built-in skills and refreshes older ones. The person's on or off choice is kept. */
  fun sync(list: MutableList<Skill>) {
    SKILLS.forEach { b ->
      val i = list.indexOfFirst { it.id == b.id }
      if (i < 0) list.add(b) else if (list[i].body != b.body || list[i].desc != b.desc || list[i].name != b.name) list[i] = b.copy(on = list[i].on)
    }
  }

  fun isBuiltIn(id: String) = SKILLS.any { it.id == id }
}
