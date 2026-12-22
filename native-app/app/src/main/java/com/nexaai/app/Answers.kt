package com.nexaai.app

/**
 * Instant answers to simple questions about the app itself. They come from what is on the phone, so no AI call is made
 * and nothing leaves the device. Only clear, narrow questions match; anything else goes to Nexa as usual.
 */
object Answers {
  private fun list(title: String, l: List<String>, none: String) = if (l.isEmpty()) none else title + "\n" + l.joinToString("\n") { "- $it" }

  fun plugins(st: AppState) = list("Plugins you have (${st.plugins.size}):", st.plugins.map { it.name + " (" + it.skills.size + " skills)" }, "You have no plugins installed. Find some in Extensions.")
  fun skills(st: AppState): String {
    val mine = st.skills.filter { !Coding.isBuiltIn(it.id) }
    val built = st.skills.size - mine.size
    return list("Skills you installed or made (${mine.size}):", mine.map { it.name + if (it.on) "" else " (off)" }, "You have no skills of your own yet.") + "\nBuilt in: $built."
  }
  fun connectors(st: AppState) = list("Connectors (${st.connectors.size}):", st.connectors.map { it.name + " (" + it.perm + ")" }, "No connectors are added. Add one in Extensions.")
  fun folders(st: AppState) = list("Shared folders:", Folders.load(st.store).map { it.name }, "No folder is shared. Add one in Settings, Your folders.")
  fun memory(st: AppState): String {
    val n = st.memory.split("\n").count { it.isNotBlank() }
    return if (!st.memOn) "Memory is off. $n note(s) are kept." else "Memory is on with $n note(s)."
  }
  fun chats(st: AppState) = "You have ${st.chats.size} chat(s) and ${st.projects.size} project(s)."
  fun model(st: AppState) = "Model: ${st.model}. Effort: ${st.effort}. Mode: ${Modes.current(st)}."
  fun status(st: AppState) = listOf(model(st), chats(st), memory(st), "Plugins: ${st.plugins.size}. Skills: ${st.skills.size}. Connectors: ${st.connectors.size}.", "Incognito: " + (if (st.incognito) "on" else "off") + ".").joinToString("\n")
  fun about() = "Nexa is an assistant that runs on your phone. It writes code, makes files, researches the web and builds tech. It was built by Rezc and answers through FreeLLMAPI. Contact: 63gamerxd@gmail.com."

  /** The reply for a plain question, or null to let Nexa handle it. */
  fun reply(st: AppState, text: String): String? {
    val t = text.trim().lowercase().trimEnd('?', '.', '!')
    if (t.length > 90 || t.startsWith("/")) return null
    fun has(vararg w: String) = w.all { it in t }
    val asks = Regex("^(what|which|show|list|do i have|how many|who|tell me)\\b|\\b(do i have|i have|are installed|installed)\\b").containsMatchIn(t)
    if (!asks) return null
    return when {
      has("plugin") && Regex("have|install|download|my|list|show").containsMatchIn(t) -> plugins(st)
      has("skill") && Regex("have|install|download|my|list|show").containsMatchIn(t) -> skills(st)
      has("connector") && Regex("have|connected|my|list|show").containsMatchIn(t) -> connectors(st)
      (has("folder") && Regex("shared|share|access").containsMatchIn(t)) -> folders(st)
      has("memor") && Regex("how many|what|show").containsMatchIn(t) && !t.contains("remember") -> memory(st)
      has("how many", "chat") -> chats(st)
      Regex("(what|which) model").containsMatchIn(t) -> model(st)
      Regex("^(who are you|what are you|what is nexa|who made you|who built you)$").matches(t) -> about()
      else -> null
    }
  }
}
