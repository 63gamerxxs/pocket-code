package com.nexaai.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CompletableDeferred
import org.json.JSONArray
import org.json.JSONObject

/** A folder the person picked with the system folder picker. */
data class Granted(val uri: String, val name: String)

/** The model named a folder that isn't shared yet. Waiting for the person to pick it (or decline) with Android's own folder picker. Only shown while chatId is the chat they have open. */
class FolderAsk(val label: String, val chatId: String = "") { val answer = CompletableDeferred<String?>() }

/** A change waiting for the person's Approve or Reject. */
class DiffReq(val folder: String, val path: String, val isNew: Boolean, val lines: List<Pair<Char, String>>, val added: Int, val removed: Int, val chatId: String = "") {
  val answer = CompletableDeferred<Boolean>()
}

/** What folders_write has worked out and will do once approved. */
class WritePlan(val error: String?, val req: DiffReq?, val tree: Uri?, val rel: String, val text: String, val exists: Boolean)

/**
 * Folders the person chose with ACTION_OPEN_DOCUMENT_TREE. Nexa sees only those folders, never the rest of the phone.
 * Reading skips files that usually hold secrets. Every write shows a diff first and needs Approve. Nothing is ever deleted.
 */
object Folders {
  val names = setOf("folders_list", "folders_read", "folders_write")
  const val MAX = 6
  private const val MAX_READ = 200_000
  private const val MAX_WRITE = 400_000

  fun load(s: Store): List<Granted> = try {
    val a = JSONArray(s.str("saf_roots", "[]"))
    (0 until a.length()).map { Granted(a.getJSONObject(it).getString("u"), a.getJSONObject(it).getString("n")) }
  } catch (e: Exception) { emptyList() }

  private fun save(s: Store, l: List<Granted>) { val a = JSONArray(); l.forEach { a.put(JSONObject().put("u", it.uri).put("n", it.name)) }; s.setStr("saf_roots", a.toString()) }

  /** Keeps access to a folder the picker returned. Returns the shared name on success, or an error message. */
  fun add(ctx: Context, s: Store, uri: Uri): Pair<String?, String?> {
    val l = load(s)
    if (l.size >= MAX) return null to "You can share up to $MAX folders. Remove one first."
    if (l.any { it.uri == uri.toString() }) return l.first { it.uri == uri.toString() }.name to null
    try { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
    catch (e: Exception) { return null to "Android did not keep access to that folder. Pick it again." }
    val name = try {
      ctx.contentResolver.query(DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri)), arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (e: Exception) { null } ?: "Folder"
    var n = name.take(40); var k = 2
    while (l.any { it.name.equals(n, true) }) n = name.take(36) + " " + k++
    save(s, l + Granted(uri.toString(), n)); return n to null
  }

  fun remove(ctx: Context, s: Store, uri: String) {
    try { ctx.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } catch (_: Exception) {}
    save(s, load(s).filter { it.uri != uri })
  }

  /** Android may drop a grant (folder moved or deleted). Returns the folders that still work. */
  fun alive(ctx: Context, s: Store): List<Granted> {
    val held = ctx.contentResolver.persistedUriPermissions.filter { it.isReadPermission && it.isWritePermission }.map { it.uri.toString() }.toSet()
    return load(s).filter { it.uri in held }
  }

  // ---- document access (DocumentsContract; no extra library)
  private class Doc(val id: String, val name: String, val mime: String, val size: Long) { val dir get() = mime == DocumentsContract.Document.MIME_TYPE_DIR }

  private fun kids(ctx: Context, tree: Uri, parentId: String): List<Doc> {
    val cu = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
    val out = ArrayList<Doc>()
    ctx.contentResolver.query(cu, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE), null, null, null)?.use { c ->
      while (c.moveToNext() && out.size < 500) out.add(Doc(c.getString(0), c.getString(1) ?: "?", c.getString(2) ?: "", if (c.isNull(3)) -1 else c.getLong(3)))
    }
    return out.sortedWith(compareBy({ !it.dir }, { it.name.lowercase() }))
  }

  private fun segs(rel: String): List<String>? {
    val p = rel.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
    return if (p.any { it == ".." || it.contains('\u0000') }) null else p
  }

  /** The document at a path inside the folder, or null. */
  private fun find(ctx: Context, tree: Uri, rel: String): Doc? {
    val parts = segs(rel) ?: return null
    var id = DocumentsContract.getTreeDocumentId(tree)
    var cur: Doc? = Doc(id, "", DocumentsContract.Document.MIME_TYPE_DIR, -1)
    for (s in parts) {
      val next = kids(ctx, tree, id).firstOrNull { it.name == s } ?: return null
      cur = next; id = next.id
    }
    return cur
  }

  private fun docUri(tree: Uri, id: String) = DocumentsContract.buildDocumentUriUsingTree(tree, id)

  /** Case/whitespace/plural-insensitive, so "Downloads" matches a folder Android itself calls "Download" (and the reverse) instead of counting as a brand-new, unshared folder every time. */
  fun sameFolder(a: String, b: String): Boolean {
    fun norm(x: String) = x.trim().lowercase().removeSuffix("s")
    return norm(a) == norm(b)
  }

  private fun pick(ctx: Context, s: Store, folder: String): Pair<Granted?, String?> {
    val l = alive(ctx, s)
    if (l.isEmpty()) return null to "No folder is shared yet. Name one (for example \"Downloads\") and Nexa will ask the person to pick it."
    val g = l.firstOrNull { sameFolder(it.name, folder) } ?: if (folder.isBlank() && l.size == 1) l[0] else null
    return if (g == null) null to "Choose one of these folders: " + l.joinToString { it.name } else g to null
  }

  // ---- tools
  fun defs(s: Store): List<JSONObject> {
    fun str(d: String) = JSONObject().put("type", "string").put("description", d)
    fun fn(n: String, d: String, props: JSONObject, req: List<String>) = JSONObject().put("type", "function").put("function",
      JSONObject().put("name", n).put("description", d).put("parameters", JSONObject().put("type", "object").put("properties", props).put("required", JSONArray(req))))
    val names = load(s).joinToString { it.name }
    val f = str("Name of a folder on the phone, for example \"Downloads\" or a folder the person named." + (if (names.isNotBlank()) " Already shared: $names." else "") + " A name that isn't shared yet makes Nexa ask the person to pick it with Android's folder picker - that itself is the person giving Nexa permission to it, so just name the folder, there is nothing to set up first.")
    return listOf(
      fn("folders_list", "List the folders shared from the phone, or the files inside one. Give no folder to see the shared folders. Naming an unshared folder asks the person for access to it. You can only see folders the person has approved this way.", JSONObject().put("folder", f).put("path", str("Folder path inside it, empty for the top")), emptyList()),
      fn("folders_read", "Read a text file in a phone folder. Files that usually hold passwords or keys are refused.", JSONObject().put("folder", f).put("path", str("File path inside the folder")), listOf("folder", "path")),
      fn("folders_write", "Create or replace a text file in a phone folder. The person sees a before and after view and must press Approve first, so say clearly what changed. Give the whole new content of the file. Nothing is deleted.", JSONObject().put("folder", f).put("path", str("File path inside the folder")).put("content", str("The whole new content")), listOf("folder", "path", "content"))
    )
  }

  fun describe(name: String, a: JSONObject) = when (name) {
    "folders_list" -> if (a.optString("folder").isBlank()) "List shared folders" else "List ${a.optString("folder")}/${a.optString("path")}"
    "folders_read" -> "Read ${a.optString("folder")}/${a.optString("path")}"
    else -> "Change ${a.optString("folder")}/${a.optString("path")}"
  }

  fun list(ctx: Context, s: Store, a: JSONObject): String {
    val l = alive(ctx, s)
    if (a.optString("folder").isBlank()) return if (l.isEmpty()) "No folder is shared." else "Shared folders: " + l.joinToString { it.name }
    val (g, err) = pick(ctx, s, a.optString("folder")); if (g == null) return err!!
    val tree = Uri.parse(g.uri); val d = find(ctx, tree, a.optString("path")) ?: return "No such folder."
    if (!d.dir) return "That is a file, not a folder."
    val k = kids(ctx, tree, d.id)
    return k.joinToString("\n") { (if (it.dir) "[dir] " else "") + it.name + if (!it.dir && it.size >= 0) " (${it.size} bytes)" else "" }.ifEmpty { "(empty)" }
  }

  fun read(ctx: Context, s: Store, a: JSONObject): String {
    val (g, err) = pick(ctx, s, a.optString("folder")); if (g == null) return err!!
    val tree = Uri.parse(g.uri); val d = find(ctx, tree, a.optString("path")) ?: return "No such file."
    if (d.dir) return "That is a folder."
    if (Safety.secretFile(d.name)) return "That file usually holds passwords or keys, so it is not read."
    ctx.contentResolver.openInputStream(docUri(tree, d.id))?.use { i ->
      val b = ByteArray(MAX_READ + 1); var n = 0
      while (n < b.size) { val r = i.read(b, n, b.size - n); if (r < 0) break; n += r }
      if (b.take(minOf(n, 2048)).any { it == 0.toByte() }) return "That is not a text file."
      return String(b, 0, minOf(n, MAX_READ)) + if (n > MAX_READ) "\n…(file continues)" else ""
    }
    return "Could not open that file."
  }

  /** Works out what a write would change. Nothing is written here. */
  fun prepare(ctx: Context, s: Store, a: JSONObject, chatId: String = ""): WritePlan {
    fun bad(m: String) = WritePlan(m, null, null, "", "", false)
    val (g, err) = pick(ctx, s, a.optString("folder")); if (g == null) return bad(err!!)
    val rel = a.optString("path"); val parts = segs(rel) ?: return bad("That path is not allowed.")
    if (parts.isEmpty()) return bad("Give a file path.")
    if (Safety.secretFile(parts.last())) return bad("Files that usually hold passwords or keys are never written.")
    val text = a.optString("content")
    if (text.length > MAX_WRITE) return bad("That file is too large to write in one go.")
    if (Safety.hasSecret(text)) return bad("The content looks like it holds a key or token, so it was not written.")
    val tree = Uri.parse(g.uri); val d = find(ctx, tree, rel)
    if (d != null && d.dir) return bad("That path is a folder.")
    val old = if (d == null) "" else read(ctx, s, JSONObject().put("folder", g.name).put("path", rel))
    if (d != null && (old.startsWith("That is not a text") || old.startsWith("Could not"))) return bad("The current file is not a text file, so it will not be replaced.")
    if (d != null && old.endsWith("…(file continues)")) return bad("The current file is too large to compare, so it will not be replaced.")
    val lines = Diff.lines(old, text)
    return WritePlan(null, DiffReq(g.name, parts.joinToString("/"), d == null, lines, lines.count { it.first == '+' }, lines.count { it.first == '-' }, chatId), tree, parts.joinToString("/"), text, d != null)
  }

  /** Writes after the person pressed Approve. */
  fun commit(ctx: Context, w: WritePlan): String {
    val tree = w.tree ?: return "Nothing to write."
    val parts = segs(w.rel) ?: return "That path is not allowed."
    val cr = ctx.contentResolver
    var id = DocumentsContract.getTreeDocumentId(tree)
    for (s in parts.dropLast(1)) {
      val next = kids(ctx, tree, id).firstOrNull { it.name == s }
      id = if (next != null) { if (!next.dir) return "$s is a file, not a folder."; next.id }
      else DocumentsContract.getDocumentId(DocumentsContract.createDocument(cr, docUri(tree, id), DocumentsContract.Document.MIME_TYPE_DIR, s) ?: return "Could not create the folder $s.")
    }
    val name = parts.last()
    val existing = kids(ctx, tree, id).firstOrNull { it.name == name }
    val uri = if (existing != null) docUri(tree, existing.id) else {
      val ext = name.substringAfterLast('.', "").lowercase()
      val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
      DocumentsContract.createDocument(cr, docUri(tree, id), mime, name) ?: return "Could not create the file."
    }
    cr.openOutputStream(uri, "wt")?.use { it.write(w.text.toByteArray()) } ?: return "Could not write the file."
    return (if (existing == null) "Created " else "Replaced ") + w.rel + " (${w.text.length} characters)."
  }
}

/** A plain line diff: unchanged lines at the edges are trimmed, the middle is compared line by line. */
object Diff {
  fun lines(old: String, new: String): List<Pair<Char, String>> {
    val a = if (old.isEmpty()) emptyList() else old.split("\n"); val b = if (new.isEmpty()) emptyList() else new.split("\n")
    var s = 0; while (s < a.size && s < b.size && a[s] == b[s]) s++
    var e = 0; while (e < a.size - s && e < b.size - s && a[a.size - 1 - e] == b[b.size - 1 - e]) e++
    val ma = a.subList(s, a.size - e); val mb = b.subList(s, b.size - e)
    val out = ArrayList<Pair<Char, String>>()
    if (s > 0) { if (s > 3) out.add(' ' to "… ${s - 3} unchanged lines"); a.subList(maxOf(0, s - 3), s).forEach { out.add(' ' to it) } }
    if (ma.size * mb.size > 640_000) { ma.forEach { out.add('-' to it) }; mb.forEach { out.add('+' to it) } }
    else {
      val dp = Array(ma.size + 1) { IntArray(mb.size + 1) }
      for (i in ma.size - 1 downTo 0) for (j in mb.size - 1 downTo 0) dp[i][j] = if (ma[i] == mb[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
      var i = 0; var j = 0
      while (i < ma.size && j < mb.size) {
        if (ma[i] == mb[j]) { out.add(' ' to ma[i]); i++; j++ } else if (dp[i + 1][j] >= dp[i][j + 1]) { out.add('-' to ma[i]); i++ } else { out.add('+' to mb[j]); j++ }
      }
      while (i < ma.size) out.add('-' to ma[i++]); while (j < mb.size) out.add('+' to mb[j++])
    }
    if (e > 0) { a.subList(a.size - e, minOf(a.size, a.size - e + 3)).forEach { out.add(' ' to it) }; if (e > 3) out.add(' ' to "… ${e - 3} unchanged lines") }
    return out.take(2000)
  }
}

/** Before and after view of a file change. The change is written only after Approve. */
@Composable
fun DiffDialog(st: AppState) {
  val r = st.diff ?: return
  if (r.chatId.isNotEmpty() && r.chatId != st.current.id) return
  val p = LocalPal.current
  androidx.compose.ui.window.Dialog({ r.answer.complete(false) }) {
    Column(Modifier.clip(rs(21)).background(p.pop).border(1.dp, p.line, rs(21)).padding(Sp.l)) {
      Text(if (r.isNew) "Create a file?" else "Change a file?", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
      Spacer(Modifier.height(Sp.s))
      Text("${r.folder}/${r.path}", color = p.muted, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
      Spacer(Modifier.height(Sp.xs))
      Text("+${r.added} added, -${r.removed} removed. Nothing changes until you approve.", color = p.muted, fontSize = 13.sp)
      Spacer(Modifier.height(Sp.m))
      LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp).clip(rs(13)).background(Color(0xFF181818)).border(1.dp, Color(0xFF313338), rs(13)).padding(vertical = Sp.s)) {
        items(r.lines.size) { i ->
          val (k, t) = r.lines[i]
          val bg = when (k) { '+' -> Color(0x334ADE80); '-' -> Color(0x33F87171); else -> Color.Transparent }
          Row(Modifier.fillMaxWidth().background(bg).padding(horizontal = Sp.s, vertical = 1.dp)) {
            Text(if (k == ' ') "  " else "$k ", color = when (k) { '+' -> Color(0xFF4ADE80); '-' -> Color(0xFFF87171); else -> Color(0xFFA0A0A0) }, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            Text(t.ifEmpty { " " }, color = Color(0xFFE0E0E0), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
          }
        }
      }
      Spacer(Modifier.height(Sp.l))
      Pill("Approve") { r.answer.complete(true) }
      AppTextButton({ r.answer.complete(false) }, Modifier.fillMaxWidth()) { Text("Reject", color = p.text) }
    }
  }
}

/** Shown when Nexa wants a folder that isn't shared yet. "Choose a folder" opens Android's own picker; picking one IS the permission grant. */
@Composable
fun FolderAskDialog(st: AppState) {
  val a = st.folderAsk ?: return
  if (a.chatId.isNotEmpty() && a.chatId != st.current.id) return
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { u ->
    val req = st.folderAsk
    if (u != null) { val (name, err) = Folders.add(ctx, st.store, u); if (err != null) st.notice = err; req?.answer?.complete(name) }
    else req?.answer?.complete(null)
    st.folderAsk = null
  }
  androidx.compose.ui.window.Dialog({ a.answer.complete(null); st.folderAsk = null }) {
    Column(Modifier.clip(rs(21)).background(p.pop).border(1.dp, p.line, rs(21)).padding(Sp.l)) {
      Text("Share a folder with Nexa?", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
      Spacer(Modifier.height(Sp.s))
      Text("Nexa wants to look at \"${a.label}\". Pick it with Android's own folder picker and Nexa can read it, and write files in it after you approve each change. What is in the files you share goes to the AI provider you chose. Avoid folders with passwords, .env files or other private records.", color = p.muted, fontSize = 14.sp, lineHeight = 21.sp)
      Spacer(Modifier.height(Sp.l))
      Pill("Choose a folder") { pick.launch(null) }
      AppTextButton({ a.answer.complete(null); st.folderAsk = null }, Modifier.fillMaxWidth()) { Text("Not now", color = p.text) }
    }
  }
}

/** Settings list of shared folders. The first time, a notice explains where the contents go. */
@Composable
fun FoldersSection(st: AppState) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  var tick by remember { mutableStateOf(0) }
  val list = remember(tick) { Folders.alive(ctx, st.store) }
  var notice by remember { mutableStateOf(false) }
  val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { u ->
    if (u != null) { val (_, err) = Folders.add(ctx, st.store, u); if (err != null) st.notice = err; tick++ }
  }
  SectionTitle("Your folders")
  Text("Pick a folder and Nexa can read it and, after you approve each change, write files in it. Nexa sees only the folders you share here. Remove one at any time.", color = p.muted, style = Type.secondary, modifier = Modifier.padding(horizontal = Sp.xs, vertical = Sp.xs))
  GroupCard {
    list.forEach { g ->
      ActionRow("folder", g.name, "Shared with Nexa", trailing = { AppIconButton({ Folders.remove(ctx, st.store, g.uri); tick++ }) { Lucide("trash", DangerRed, 18.dp) } })
    }
    if (list.size < Folders.MAX) ActionRow("plus", "Share a folder", "Up to ${Folders.MAX}. Avoid folders with passwords or private records.") { if (st.flag("ack_files", false)) pick.launch(null) else notice = true }
  }
  if (notice) AppDialog(onDismissRequest = { notice = false }, title = { Text("Before you share a folder") },
    text = { Text("What is in the files Nexa reads goes to the AI provider you chose, so it can answer. Do not share folders with passwords, .env files, bank details or other people's private records. Text that looks like a key or card number is hidden first, but no filter is perfect. Nexa never deletes files, and shows you every change before it is written.", color = p.muted, fontSize = 14.sp, lineHeight = 21.sp) },
    confirmButton = { AppTextButton({ st.setFlag("ack_files", true); notice = false; pick.launch(null) }) { Text("I understand, pick a folder") } },
    dismissButton = { AppTextButton({ notice = false }) { Text("Cancel") } })
}
