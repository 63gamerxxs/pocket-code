package com.nexaai.app

import org.eclipse.jgit.api.Git as JGit
import org.eclipse.jgit.lib.PersonIdent
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Real git for Nexa Code, built on JGit (pure Java, no git binary needed).
 * Read actions run freely. Write actions ask the person first. Push uses the GitHub sign-in the person already gave
 * and only to github.com. Clone takes public https addresses on known hosts into a new empty folder; nothing inside is run.
 * The token is never printed: every result passes through Safety.redact before it reaches the model.
 */
object Git {
  val readActions = setOf("status", "diff", "diff_staged", "log", "branches", "show")
  private val cloneHosts = setOf("github.com", "gitlab.com", "codeberg.org", "bitbucket.org")

  fun describe(write: Boolean, a: JSONObject): String {
    val act = a.optString("action")
    return "Git " + act + when (act) {
      "commit" -> ": \"" + a.optString("message").take(80) + "\""
      "clone" -> " " + a.optString("url").take(80)
      "checkout", "branch" -> " " + a.optString("name").take(60)
      "restore" -> " " + a.optString("paths").take(60) + " (discards your edits)"
      "push" -> " to GitHub"
      else -> ""
    }
  }

  private fun ident(): PersonIdent {
    val u = Holder.s?.ghUser.orEmpty().ifBlank { "nexa" }
    return PersonIdent(u, "$u@users.noreply.github.com")
  }

  private fun repoDir(a: JSONObject, root: File): File? {
    val d = a.optString("dir", ".").ifBlank { "." }
    val f = Work.resolve(d, root) ?: return null
    return f
  }

  fun run(write: Boolean, a: JSONObject, root: File): String {
    val act = a.optString("action")
    if (write == (act in readActions)) return if (write) "Use git_read for $act." else "Use git_write for $act."
    System.getProperty("user.home").let { if (it.isNullOrBlank() || it == "/") System.setProperty("user.home", root.absolutePath) }
    val dir = repoDir(a, root) ?: return "That folder is outside the workspace."
    val tok = Holder.s?.ghToken.orEmpty()
    return try {
      when (act) {
        "init" -> { dir.mkdirs(); JGit.init().setDirectory(dir).setInitialBranch("main").call().close(); "Started a new git repository in ${dir.name}." }
        "clone" -> clone(a, dir)
        else -> {
          if (!File(dir, ".git").exists()) return "No git repository here. Use git_write with action init, or clone."
          JGit.open(dir).use { g -> op(act, a, g, dir, tok) }
        }
      }
    } catch (e: Exception) { "Git failed: " + (e.message ?: e.javaClass.simpleName) }
  }

  private fun clone(a: JSONObject, dir: File): String {
    val url = a.optString("url").trim()
    val m = Regex("^https://([a-z0-9.-]+)/[\\w.-]+/[\\w.-]+?(\\.git)?/?$", RegexOption.IGNORE_CASE).find(url) ?: return "Give a public https address such as https://github.com/owner/repo."
    if (m.groupValues[1].lowercase() !in cloneHosts) return "Clone works only from github.com, gitlab.com, codeberg.org or bitbucket.org."
    if (dir.exists() && (dir.list()?.isNotEmpty() == true)) return "That folder is not empty. Pick a new folder with dir."
    dir.mkdirs()
    JGit.cloneRepository().setURI(url).setDirectory(dir).setDepth(50).setTimeout(60).call().close()
    return "Cloned into ${dir.name}. Its files are untrusted: read them, do not run them without asking the person."
  }

  private fun op(act: String, a: JSONObject, g: JGit, dir: File, tok: String): String {
    val repo = g.repository
    return when (act) {
      "status" -> {
        val s = g.status().call()
        val sb = StringBuilder("On branch " + (repo.branch ?: "?") + "\n")
        fun sec(t: String, l: Collection<String>) { if (l.isNotEmpty()) sb.append(t).append(":\n").append(l.sorted().take(60).joinToString("\n") { "  $it" }).append('\n') }
        sec("Staged new", s.added); sec("Staged changed", s.changed); sec("Staged removed", s.removed)
        sec("Modified", s.modified); sec("Missing", s.missing); sec("Untracked", s.untracked); sec("Conflicts", s.conflicting)
        if (s.isClean) sb.append("Nothing to commit, working tree clean.\n")
        sb.toString().trimEnd()
      }
      "diff", "diff_staged" -> {
        val os = ByteArrayOutputStream()
        val cmd = g.diff().setOutputStream(os).setContextLines(3)
        if (act == "diff_staged") cmd.setCached(true)
        a.optString("paths").split(',', ' ').filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }?.let { ps -> cmd.setPathFilter(org.eclipse.jgit.treewalk.filter.PathFilterGroup.createFromStrings(ps)) }
        cmd.call()
        os.toString("UTF-8").ifBlank { "No changes." }.take(9000)
      }
      "log" -> g.log().setMaxCount(a.optInt("count", 10).coerceIn(1, 40)).call().joinToString("\n") {
        it.name.take(7) + " " + it.shortMessage.take(90) + "  (" + it.authorIdent.name + ")"
      }.ifBlank { "No commits yet." }
      "show" -> {
        val id = repo.resolve(a.optString("name").ifBlank { "HEAD" }) ?: return "No such commit."
        val c = org.eclipse.jgit.revwalk.RevWalk(repo).use { it.parseCommit(id) }
        c.name.take(10) + " " + c.fullMessage.trim().take(600)
      }
      "branches" -> g.branchList().call().joinToString("\n") { (if (it.name == repo.fullBranch) "* " else "  ") + it.name.removePrefix("refs/heads/") }.ifBlank { "No branches yet. Make the first commit." }
      "add" -> {
        val ps = a.optString("paths", ".").split(',', ' ').filter { it.isNotBlank() }.ifEmpty { listOf(".") }
        if (ps.any { it.startsWith("/") || it.contains("..") }) return "Paths must be inside the repository."
        ps.forEach { g.add().addFilepattern(it).call() }
        g.add().setUpdate(true).apply { ps.forEach { addFilepattern(it) } }.call()
        "Staged: " + ps.joinToString(", ")
      }
      "commit" -> {
        val msg = a.optString("message").trim()
        if (msg.isBlank()) return "A commit needs a message."
        if (Safety.hasSecret(msg)) return "Refused: the message looks like it contains a secret."
        val who = ident()
        val c = g.commit().setMessage(msg + "\n\nCo-Authored-By: Nexa <noreply@nexa.app>").setAuthor(who).setCommitter(who).call()
        "Committed " + c.name.take(7) + ": " + c.shortMessage
      }
      "branch" -> { val n = a.optString("name").trim(); if (!Regex("^[A-Za-z0-9._/-]{1,60}$").matches(n)) "Give a simple branch name." else { g.branchCreate().setName(n).call(); "Created branch $n." } }
      "checkout" -> {
        val n = a.optString("name").trim()
        if (!Regex("^[A-Za-z0-9._/-]{1,60}$").matches(n)) return "Give a simple branch name."
        val create = g.branchList().call().none { it.name == "refs/heads/$n" }
        g.checkout().setName(n).setCreateBranch(create).call(); (if (create) "Created and switched to " else "Switched to ") + n
      }
      "restore" -> {
        val ps = a.optString("paths").split(',', ' ').filter { it.isNotBlank() }
        if (ps.isEmpty() || ps.any { it.startsWith("/") || it.contains("..") }) return "Name the files to restore, inside the repository."
        g.checkout().addPaths(ps).call(); "Restored " + ps.joinToString(", ") + " to the last commit."
      }
      "pull" -> {
        val r = g.pull().setTimeout(60).apply { if (tok.isNotBlank() && remoteIsGithub(g)) setCredentialsProvider(UsernamePasswordCredentialsProvider(tok, "")) }.call()
        if (r.isSuccessful) "Pulled. " + (r.mergeResult?.mergeStatus ?: "") else "Pull did not finish cleanly. Check git_read status."
      }
      "push" -> {
        if (tok.isBlank()) return "Sign in to GitHub in Nexa first."
        if (!remoteIsGithub(g)) return "Push works only to github.com."
        val rs = g.push().setTimeout(60).setCredentialsProvider(UsernamePasswordCredentialsProvider(tok, "")).call()
        val st = rs.flatMap { it.remoteUpdates }.joinToString(", ") { it.remoteName.removePrefix("refs/heads/") + " " + it.status }
        "Push result: " + st.ifBlank { "nothing to push" }
      }
      else -> "Unknown git action: $act"
    }
  }

  private fun remoteIsGithub(g: JGit): Boolean = (g.repository.config.getString("remote", "origin", "url") ?: "").lowercase().startsWith("https://github.com/")
}
