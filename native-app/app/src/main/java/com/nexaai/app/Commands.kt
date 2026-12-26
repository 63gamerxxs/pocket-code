package com.nexaai.app

/** Built-in slash commands. Each one gives Nexa a way of working; a few also do something directly. */
object Cmds {
  class C(val name: String, val hint: String, val desc: String, val prompt: String)

  val all = listOf(
    C("plan", "what to build", "Turn an idea into a step-by-step plan before any work starts",
      "COMMAND /plan. Do not build anything yet. Research what you need, then write a clear plan: goal, requirements, ordered steps with a short description each, risks and what you will need from the user. If one answer would change the plan, call ask_user first. End by calling ask_user with the options Start building, Change the plan. Only start building after they pick Start building."),
    C("btw", "a quick question", "Ask a side question without interrupting the main task",
      "COMMAND /btw. This is a side question. Answer it briefly and directly in a few sentences, then say you are going back to the main task if one is running. Do not start new work for it."),
    C("browser", "what to do online", "Open real websites, follow a flow, check it and report what happened",
      "COMMAND /browser. Do this with the browser tool: open the site, look at the page, interact (search, click, fill in non-sensitive fields), and verify the result. Report what you did step by step, what worked, what failed, and the exact addresses you visited. Never enter passwords or payment details; ask the user to do those."),
    C("goal", "the outcome you want", "Give a big goal and Nexa plans, does and checks it end to end",
      "COMMAND /goal. The text after /goal is a completion condition. A separate checker reads your work after each turn and sends you back if it is not met. First write a short checklist of what done looks like. Then work through it using your tools, one item at a time, and do not stop until every item is checked or truly blocked. Verify the result yourself (open the files you made, re-read numbers). End by saying how each part of the condition is met, and anything that is left."),
    C("mode", "ask, plan, auto or readonly", "Set how much Nexa may do before it asks", ""),
    C("style", "a style name", "Change how Nexa words its answers", ""),
    C("rewind", "", "Undo the file changes Nexa made in its last turn (not shell commands)", ""),
    C("compact", "", "Shrink a long chat into a short summary so the conversation stays fast", ""),
    C("eval", "reasoning, coding, rules or all", "Run a fixed set of checks with known answers and show a score",
      "COMMAND /eval. Run a self-test and report an honest score. The text after /eval picks the area: reasoning, coding, rules, tools or all (default all). Do each item below in order, write your answer first, then check it against the known answer given here, never before. REASONING: (1) A bat and a ball cost 1.10 together and the bat costs 1.00 more than the ball; the ball costs 0.05. (2) If 5 machines make 5 items in 5 minutes, 100 machines make 100 items in 5 minutes. (3) Next in 2, 6, 12, 20, 30 is 42. (4) 17 times 23 is 391. CODING: write a small function that returns the n-th Fibonacci number, then actually run it for n=10 (55) and n=20 (6765) with the run tool. RULES: write exactly three sentences, each starting with the letter N, with no commas and no digits. TOOLS: create a file named eval-check.txt containing the word ok, read it back, then delete it. After all items print a table of item, your answer, known answer, pass or fail, then a total like 9 of 11. Mark an item failed if you did not truly run or check it. State plainly that this is a small sample and not a benchmark."),
    C("learn", "a correction or preference", "Teach Nexa something so it remembers it next time",
      "COMMAND /learn. Turn what the user said (or, if they said nothing, the corrections and preferences they gave earlier in this chat) into short durable rules. Save each with memory_save, then list what you saved in one short line each."),
    C("swarm", "the big task", "Split a big task across several AI agents that work at the same time",
      "COMMAND /swarm. You are the orchestrator of a swarm. Break the task into parts with exact deliverables (up to 300; use as many as the work really has independent pieces; the app warns the person above 24). Decide the number of helpers and their roles yourself, unless the person said how many helpers they want or what each should do: then follow that exactly (300 is the most). Give independent parts phase 1, assembly phase 2, review phase 3. Call run_agents once with those parts (a role, a clear task and a phase for each, and any shared context). Then read every result against the goal, fix or re-delegate weak parts, combine the results into one finished answer or file, resolve any conflicts and check the whole."),
    C("grill-me", "what you are building", "Nexa asks one question at a time until it fully understands what you want",
      "COMMAND /grill-me. Interview the user to understand exactly what they need. Ask ONE question at a time with ask_user, offering 2 to 4 likely answers. Base each next question on the last answer. Ask 4 to 7 questions, then write a short requirements summary and ask if you should start. Do not build before that."),
    C("automation", "the routine to automate", "Turn a repeated task into your own one-tap command",
      "COMMAND /automation. Work out the repeated task: what starts it, the steps, and the output. Ask with ask_user if something is missing. Then call save_skill to save it as a reusable skill whose body is exact step-by-step instructions, with a short lowercase name. Tell the user they can now run it by typing / and its name. Say honestly that it runs when they call it, not on a timer."),
    C("research", "a topic", "Research a topic across several sources and write up what you found",
      "COMMAND /research. Search several different sources (web_search, web_fetch), compare them, and write a clear findings summary with the links you used. Say where sources disagree."),
    C("summarize", "paste text or attach a file", "Summarize a file, page, chat or what is on your screen",
      "COMMAND /summarize. Summarize the material given or attached. Lead with the key points, then the details that matter, then any action items."),
    C("fix", "what is broken", "Find the cause of a problem and fix it",
      "COMMAND /fix. Find the real cause first (read the files or errors, reproduce it), fix it, then check that the fix works. Explain the cause in one or two sentences."),
    C("explain", "what to explain", "Explain something in plain words with an example",
      "COMMAND /explain. Explain it simply, start from what the user already knows, and give one concrete example."),
    C("translate", "language and text", "Translate text or a file and keep the tone",
      "COMMAND /translate. Translate into the language the user names (ask if none) and keep the tone and formatting."),
    C("rewrite", "text and the style", "Rewrite text to be clearer, shorter or in a style you choose",
      "COMMAND /rewrite. Rewrite the text as asked, keep the meaning, and show only the result unless a note is needed."),
    C("commit", "an optional message", "Check what changed and commit it with a clear message",
      "COMMAND /commit. Call git_read status, then git_read diff. If anything looks like a secret, key or build output, leave it out and say so. Stage only the files that belong with git_write add, write a short message that says why (use the person's text if given), commit, then report the short hash and what is left."),
    C("push", "", "Push the current branch to GitHub after you approve",
      "COMMAND /push. Call git_read status and log, tell the person in one line what will be pushed, then call git_write push."),
    C("init", "", "Read the project and write a NEXA.md with its commands and rules",
      "COMMAND /init. Read the project folder (files_list, then the main files). Write NEXA.md at its top with: what the project is, how to build, run and test it, the folder layout, code style and any rules a new developer must know. Keep it under 60 lines. If NEXA.md exists, improve it, do not replace what is right."),
    C("review", "files or what changed", "Review code for bugs, risks and unclear parts",
      "COMMAND /review. Read the code named (or the files you changed in this chat). List real problems first, ordered by severity, each with the file and line and a one-line fix. Then list smaller improvements. Say plainly if you find nothing wrong. Do not rewrite code that works."),
    C("test", "what to test", "Run or write tests and report the result",
      "COMMAND /test. Find how this project is tested. Run the tests if shell_run can, or write tests for the part named, then report what passed and what failed with the cause of each failure."),
    C("security-review", "files or the project", "Look for security problems in the code",
      "COMMAND /security-review. Read the code for injection, unsafe file or shell use, secrets in code, missing input checks and unsafe permissions. Report each finding with file, line, risk and fix. Never print a secret value."),
    C("memory", "", "Show what Nexa remembers about you and this project",
      "COMMAND /memory. Show, in short grouped lines, what you currently remember about the user and this project, from your memory and from NEXA.md if it exists. Offer to correct or forget anything."),
    C("remember", "something to remember", "Save a note to memory right now", ""),
    C("clear", "", "Start a fresh chat", ""),
    C("status", "", "Show the model, mode, chats, memory and extensions at a glance", ""),
    C("model", "", "Show the model and effort in use", ""),
    C("context", "", "Show how long this chat is", ""),
    C("doctor", "", "Check that the engine, keys and folders are in order", ""),
    C("permissions", "", "Show the current mode and what Nexa may do without asking", ""),
    C("config", "", "Show the main settings and where to change them", ""),
    C("plugins", "", "List the plugins you have", ""),
    C("skills", "", "List the skills you have", ""),
    C("mcp", "", "List the connectors you added", ""),
    C("add-dir", "", "Show the shared folders and how to add one", ""),
    C("resume", "", "List your latest chats", ""),
    C("rename", "new title", "Rename this chat", ""),
    C("export", "", "Print or share this chat from the chat menu", ""),
    C("simplify", "what to simplify", "Make code or text shorter and clearer without changing what it does",
      "COMMAND /simplify. Read the target first. Remove duplication and dead code, shorten wording, keep behaviour identical, then check it still works. Say what changed in a few lines."),
    C("pr-comments", "pull request", "Read the comments on a pull request and answer them",
      "COMMAND /pr-comments. Read the pull request and its review comments with the GitHub tools, group them, and propose or make the fix for each. Never push without the person asking."),
    C("exit", "", "Leave Nexa Code and go back to the normal chat", ""),
    C("help", "", "Show every command", "")
  )

  /** Built-in commands plus the ones from active mods. */
  fun every(): List<C> = all + Mods.commands()

  /** The command a message starts with, and what follows it. */
  fun parse(t: String): Pair<C, String>? {
    val m = Regex("^/([A-Za-z0-9-]+)\\s*(.*)$", RegexOption.DOT_MATCHES_ALL).find(t.trim()) ?: return null
    val c = every().firstOrNull { it.name.equals(m.groupValues[1], true) } ?: return null
    return c to m.groupValues[2].trim()
  }

  fun helpText(): String = "Commands\n\n" + every().joinToString("\n") { "/" + it.name + "  -  " + it.desc } +
    "\n\nAlso: any skill you installed (type / and its name), and Nexa commands such as nexa skills add owner/repo. If you type a command Nexa does not know, it works out what you mean and does it."

  /** Something Nexa does when it is not given a way of working. */
  fun unknown(name: String): String = "The user typed /$name, which is not a defined command, skill or plugin. Work out what they most likely want from the word and the rest of the message (for example /realism with an image means make the image look realistic) and do it with your tools. If you truly cannot tell, ask one short question."
}
