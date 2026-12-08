package com.nexaai.app

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

object WorkClip { var files by mutableStateOf<List<File>>(emptyList()); var cut by mutableStateOf(false) }

object FileOps {
  fun unique(dir: File, name: String): File {
    var f = File(dir, name); if (!f.exists()) return f
    val base = name.substringBeforeLast('.', name); val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
    var n = 2; while (f.exists()) { f = File(dir, "$base ($n)$ext"); n++ }; return f
  }
  fun unzip(z: File, dest: File): Int {
    dest.mkdirs(); var n = 0
    java.util.zip.ZipInputStream(z.inputStream().buffered()).use { zi ->
      var e = zi.nextEntry
      while (e != null) {
        val out = File(dest, e.name).canonicalFile
        if (out.path.startsWith(dest.canonicalPath + "/") || out.path == dest.canonicalPath) {
          if (e.isDirectory) out.mkdirs() else { out.parentFile?.mkdirs(); out.outputStream().use { zi.copyTo(it) }; n++ }
        }
        e = zi.nextEntry
      }
    }
    return n
  }
  fun zipTo(files: List<File>, out: File) {
    java.util.zip.ZipOutputStream(out.outputStream().buffered()).use { zo ->
      fun add(f: File, path: String) {
        if (f.isDirectory) { f.listFiles()?.forEach { add(it, "$path/${it.name}") } }
        else { zo.putNextEntry(java.util.zip.ZipEntry(path)); f.inputStream().use { it.copyTo(zo) }; zo.closeEntry() }
      }
      files.forEach { add(it, it.name) }
    }
  }
  fun size(f: File): Long = if (f.isFile) f.length() else (f.listFiles()?.sumOf { size(it) } ?: 0L)
  fun human(n: Long) = when { n < 1024 -> "$n B"; n < 1024 * 1024 -> "${n / 1024} KB"; n < 1024L * 1024 * 1024 -> "%.1f MB".format(n / 1048576.0); else -> "%.2f GB".format(n / 1073741824.0) }

  fun info(f: File): String {
    val sb = StringBuilder()
    sb.append("Name: ").append(f.name).append('\n')
    sb.append("Type: ").append(if (f.isDirectory) "Folder" else f.extension.uppercase().ifEmpty { "File" }).append('\n')
    sb.append("Size: ").append(human(size(f))).append('\n')
    sb.append("Modified: ").append(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(f.lastModified()))).append('\n')
    if (f.isDirectory) sb.append("Items: ").append(f.listFiles()?.size ?: 0).append('\n')
    val ext = f.extension.lowercase()
    try {
      if (ext in setOf("jpg", "jpeg", "png", "webp", "heic", "bmp", "gif")) {
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }; android.graphics.BitmapFactory.decodeFile(f.path, o)
        if (o.outWidth > 0) sb.append("Dimensions: ").append(o.outWidth).append(" x ").append(o.outHeight).append('\n')
        val ex = android.media.ExifInterface(f.path)
        listOf("Taken" to android.media.ExifInterface.TAG_DATETIME, "Camera make" to android.media.ExifInterface.TAG_MAKE, "Camera model" to android.media.ExifInterface.TAG_MODEL,
          "Exposure" to android.media.ExifInterface.TAG_EXPOSURE_TIME, "Aperture" to android.media.ExifInterface.TAG_F_NUMBER, "ISO" to "ISOSpeedRatings",
          "Focal length" to android.media.ExifInterface.TAG_FOCAL_LENGTH, "Orientation" to android.media.ExifInterface.TAG_ORIENTATION, "Software" to android.media.ExifInterface.TAG_SOFTWARE
        ).forEach { (l, t) -> ex.getAttribute(t)?.let { sb.append(l).append(": ").append(it).append('\n') } }
        val ll = FloatArray(2); if (ex.getLatLong(ll)) sb.append("Location: ").append(ll[0]).append(", ").append(ll[1]).append('\n')
      } else if (ext in setOf("mp4", "mov", "mkv", "webm", "3gp", "m4a", "mp3", "aac", "wav", "ogg")) {
        val r = android.media.MediaMetadataRetriever(); r.setDataSource(f.path)
        r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { sb.append("Duration: ").append(it / 1000).append(" s\n") }
        val w = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH); val h = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
        if (w != null && h != null) sb.append("Dimensions: ").append(w).append(" x ").append(h).append('\n')
        r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.let { sb.append("Bitrate: ").append(it / 1000).append(" kbps\n") }
        r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE)?.let { sb.append("Title: ").append(it).append('\n') }
        r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DATE)?.let { sb.append("Date: ").append(it).append('\n') }
        r.release()
      } else if (ext == "zip") {
        java.util.zip.ZipFile(f).use { z -> sb.append("Entries: ").append(z.size()).append('\n') }
      }
    } catch (e: Exception) { }
    return sb.toString().trim()
  }
}

/** A file manager for the project workspace (or, with [global], for every workspace at once). */
@Composable
fun WorkspaceWindow(st: AppState, global: Boolean) {
  val p = LocalPal.current
  val ctx = androidx.compose.ui.platform.LocalContext.current
  val tone = if (p.dark) Color.White else Color.Black
  val roots = remember(global, st.projects.toList()) { if (global) listOf("General" to Work.dirFor("")) + st.projects.map { it.name to Work.dirFor(it.id) } else emptyList() }
  var rootDir by remember { mutableStateOf<File?>(if (global) null else Work.root) }
  var cwd by remember { mutableStateOf<File?>(if (global) null else Work.root) }
  var version by remember { mutableStateOf(0) }
  var viewing by remember { mutableStateOf<File?>(null) }
  val sel = remember { mutableStateListOf<File>() }
  var dialog by remember { mutableStateOf<String?>(null) } // newfile, newfolder, rename, info
  var field by remember { mutableStateOf("") }
  val entries = remember(cwd, version) { cwd?.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList() }
  val import = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetMultipleContents()) { us ->
    val d = cwd ?: return@rememberLauncherForActivityResult
    us.forEach { u ->
      try {
        var name = u.lastPathSegment?.substringAfterLast('/') ?: "file"
        ctx.contentResolver.query(u, null, null, null, null)?.use { c -> if (c.moveToFirst()) { val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME); if (i >= 0) name = c.getString(i) } }
        ctx.contentResolver.openInputStream(u)?.use { i -> FileOps.unique(d, name).outputStream().use { o -> i.copyTo(o) } }
      } catch (e: Exception) { st.notice = "Couldn't add a file" }
    }
    version++
  }
  fun up() { val c = cwd ?: return; if (c.path == rootDir?.path) { if (global) { cwd = null; rootDir = null } } else cwd = c.parentFile }
  fun paste() {
    val d = cwd ?: return
    WorkClip.files.forEach { f ->
      try {
        if (f.isDirectory && d.canonicalPath.startsWith(f.canonicalPath)) { st.notice = "Can't paste a folder into itself"; return@forEach }
        val t = FileOps.unique(d, f.name)
        if (WorkClip.cut) { if (!f.renameTo(t)) { f.copyRecursively(t); f.deleteRecursively() } } else f.copyRecursively(t)
      } catch (e: Exception) { st.notice = "Couldn't paste ${f.name}" }
    }
    if (WorkClip.cut) WorkClip.files = emptyList(); version++
  }
  fun iconBtn(ic: String, enabled: Boolean = true, onClick: () -> Unit): @Composable () -> Unit = {
    Box(Modifier.size(40.dp).clip(rs(40)).pressable { if (enabled) onClick() }, contentAlignment = Alignment.Center) { Lucide(ic, if (enabled) p.text else p.muted.copy(alpha = 0.4f), 20.dp) }
  }

  Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
      if (viewing == null) {
        if (sel.isEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
          iconBtn("arrow-left", cwd != null && !(cwd?.path == rootDir?.path && !global)) { up() }()
          Text(if (cwd == null) "All workspaces" else (if (global) roots.firstOrNull { it.second.path == rootDir?.path }?.first.orEmpty() else "Workspace") + (cwd!!.path.removePrefix(rootDir?.path ?: "").ifEmpty { "" }), color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f).padding(horizontal = 6.dp))
          iconBtn("file-plus", cwd != null) { field = ""; dialog = "newfile" }()
          iconBtn("folder-plus", cwd != null) { field = ""; dialog = "newfolder" }()
          iconBtn("clipboard", cwd != null && WorkClip.files.isNotEmpty()) { paste() }()
          iconBtn("upload", cwd != null) { import.launch("*/*") }()
          iconBtn("refresh-cw") { version++ }()
        } else Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
          iconBtn("x") { sel.clear() }()
          Text("${sel.size} selected", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(horizontal = 6.dp))
          iconBtn("copy") { WorkClip.files = sel.toList(); WorkClip.cut = false; st.notice = "Copied ${sel.size}"; sel.clear() }()
          iconBtn("scissors") { WorkClip.files = sel.toList(); WorkClip.cut = true; st.notice = "Cut ${sel.size}"; sel.clear() }()
          iconBtn("file-archive") { val d = cwd; if (d != null) { val out = FileOps.unique(d, (if (sel.size == 1) sel[0].nameWithoutExtension else "Archive") + ".zip"); try { FileOps.zipTo(sel.toList(), out); st.notice = "Created ${out.name}" } catch (e: Exception) { st.notice = "Couldn't zip" }; sel.clear(); version++ } }()
          iconBtn("pencil", sel.size == 1) { field = sel[0].name; dialog = "rename" }()
          iconBtn("info", sel.size == 1) { dialog = "info" }()
          iconBtn("trash") { val l = sel.toList(); st.confirm("Delete ${l.size} item${if (l.size == 1) "" else "s"}?", "They will be removed from the workspace.", "Delete") { l.forEach { it.deleteRecursively() }; sel.clear(); version++ } }()
        }
        if (cwd == null) LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
          items(roots, key = { it.second.path }) { (name, dir) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(rs(16)).background(lerp(p.bg, tone, 0.06f)).pressable { rootDir = dir; cwd = dir }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
              Lucide("folder", p.text, 22.dp); Spacer(Modifier.width(14.dp))
              Column(Modifier.weight(1f)) { Text(name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1); Text((dir.listFiles()?.size ?: 0).toString() + " items, " + FileOps.human(FileOps.size(dir)), color = p.muted, fontSize = 12.sp) }
            }
          }
        } else {
          if (entries.isEmpty()) Text("This folder is empty. Add a file or folder with the buttons above, or ask Nexa to make something.", color = p.muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(20.dp))
          LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
            items(entries, key = { it.path }) { f ->
              val on = f in sel
              val rowBg by animateColorAsState(if (on) lerp(p.bg, p.accent, 0.3f) else Color.Transparent, tween(220, easing = NxEase), label = "row")
              Row(Modifier.fillMaxWidth().animateItem().padding(vertical = 2.dp).clip(rs(14)).background(rowBg).pressableLong({ if (!on) sel.add(f) }) {
                if (sel.isNotEmpty()) { if (on) sel.remove(f) else sel.add(f) } else if (f.isDirectory) cwd = f else viewing = f
              }.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Lucide(if (f.isDirectory) "folder" else fileIcon(f.name), p.text, 22.dp); Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                  Text(f.name, color = p.text, fontSize = 15.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                  Text((if (f.isDirectory) (f.listFiles()?.size ?: 0).toString() + " items" else FileOps.human(f.length())) + "  ·  " + java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT).format(java.util.Date(f.lastModified())), color = p.muted, fontSize = 12.sp)
                }
                if (sel.isNotEmpty()) Box(Modifier.size(22.dp).clip(rs(7)).background(if (on) p.accent else lerp(p.bg, tone, 0.18f)), contentAlignment = Alignment.Center) { if (on) Lucide("check", p.onAccent, 14.dp) }
              }
            }
          }
        }
      } else {
        val f = viewing!!
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
          iconBtn("arrow-left") { viewing = null; version++ }()
          Text(f.name, color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f).padding(horizontal = 6.dp))
          iconBtn("info") { sel.clear(); sel.add(f); dialog = "info" }()
          iconBtn("share") { Downloads.share(ctx, f) }()
          iconBtn("external-link") {
            try {
              val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
              val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"
              ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) { st.notice = "No app can open this file" }
          }()
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
          if (f.extension.lowercase() in setOf("zip", "jar", "apk")) ArchivePanel(st, f, cwd) { version++ } else key(f.path) { Editor(ctx, f) }
        }
      }
    }
    // Clipboard hint
    AnimatedVisibility(WorkClip.files.isNotEmpty() && viewing == null, Modifier.align(Alignment.BottomCenter).padding(10.dp), enter = fadeIn(tween(220)) + slideInVertically(tween(300, easing = NxEase)) { it }, exit = fadeOut(tween(160)) + slideOutVertically(tween(220, easing = NxEase)) { it }) {
      Text((if (WorkClip.cut) "Cut " else "Copied ") + WorkClip.files.size + " - open a folder and tap the clipboard button", color = p.text, fontSize = 13.sp, modifier = Modifier.clip(rs(40)).background(lerp(p.bg, tone, 0.2f)).padding(horizontal = 16.dp, vertical = 10.dp))
    }
  }

  when (dialog) {
    "newfile", "newfolder" -> AlertDialog({ dialog = null }, title = { Text(if (dialog == "newfolder") "New folder" else "New file") }, text = { Field("Name", field) { field = it } },
      confirmButton = { TextButton({
        val d = cwd; val t = if (d != null && field.isNotBlank()) File(d, field.trim()).canonicalFile else null
        if (t != null && !t.path.startsWith(rootDir!!.canonicalPath + "/")) st.notice = "That name is outside this workspace"
        else if (t != null) { try { if (dialog == "newfolder") t.mkdirs() else { t.parentFile?.mkdirs(); t.createNewFile() }; version++ } catch (e: Exception) { st.notice = "Couldn't create it" } }
        dialog = null
      }) { Text("Create") } }, dismissButton = { TextButton({ dialog = null }) { Text("Cancel") } })
    "rename" -> AlertDialog({ dialog = null }, title = { Text("Rename") }, text = { Field("Name", field) { field = it } },
      confirmButton = { TextButton({
        val f = sel.firstOrNull(); val n = field.trim()
        if (f != null && n.isNotEmpty() && !n.contains('/')) { if (!f.renameTo(File(f.parentFile, n))) st.notice = "Couldn't rename" }
        sel.clear(); version++; dialog = null
      }) { Text("Rename") } }, dismissButton = { TextButton({ dialog = null }) { Text("Cancel") } })
    "info" -> AlertDialog({ dialog = null; if (viewing == null) sel.clear() }, title = { Text("Info") },
      text = { Text(sel.firstOrNull()?.let { FileOps.info(it) } ?: "", fontSize = 13.sp, lineHeight = 19.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.verticalScroll(rememberScrollState())) },
      confirmButton = { TextButton({ dialog = null; if (viewing == null) sel.clear() }) { Text("Close") } })
  }
}

@Composable
private fun ArchivePanel(st: AppState, f: File, dir: File?, changed: () -> Unit) {
  val p = LocalPal.current
  val names = remember(f.path) { try { java.util.zip.ZipFile(f).use { z -> z.entries().toList().take(300).map { it.name + (if (it.isDirectory) "" else "   " + FileOps.human(it.size.coerceAtLeast(0))) } } } catch (e: Exception) { listOf("This archive can't be read.") } }
  Column(Modifier.fillMaxSize().padding(14.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Box(Modifier.weight(1f).clip(rs(40)).background(p.accent).pressable {
        val d = dir ?: f.parentFile!!; val n = try { FileOps.unzip(f, FileOps.unique(d, f.nameWithoutExtension)) } catch (e: Exception) { -1 }
        st.notice = if (n >= 0) "Extracted $n files" else "Couldn't extract"; changed()
      }.padding(vertical = 13.dp), contentAlignment = Alignment.Center) { Text("Extract to folder", color = p.onAccent, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
      Box(Modifier.weight(1f).clip(rs(40)).background(lerp(p.bg, if (p.dark) Color.White else Color.Black, 0.14f)).pressable {
        val d = dir ?: f.parentFile!!; val n = try { FileOps.unzip(f, d) } catch (e: Exception) { -1 }
        st.notice = if (n >= 0) "Extracted $n files here" else "Couldn't extract"; changed()
      }.padding(vertical = 13.dp), contentAlignment = Alignment.Center) { Text("Extract here", color = p.text, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
    }
    Spacer(Modifier.height(12.dp))
    LazyColumn(Modifier.fillMaxSize()) { items(names) { Text(it, color = p.text, fontSize = 13.sp, fontFamily = FontFamily.Monospace, maxLines = 1, modifier = Modifier.padding(vertical = 4.dp)) } }
  }
}
