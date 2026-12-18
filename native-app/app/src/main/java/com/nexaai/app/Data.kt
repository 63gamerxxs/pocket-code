package com.nexaai.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val Languages = listOf(
  "" to "Same as phone", "en" to "English", "fil" to "Filipino", "es" to "Espanol", "fr" to "Francais", "de" to "Deutsch", "pt" to "Portugues", "it" to "Italiano",
  "id" to "Bahasa Indonesia", "tr" to "Turkce", "ru" to "Russian", "ar" to "Arabic", "hi" to "Hindi", "ja" to "Japanese", "ko" to "Korean", "zh" to "Chinese"
)

/** Language Nexa answers in and that voice input and read-aloud use. Menus and buttons stay in English. */
@Composable
fun LanguagePicker(st: AppState) {
  val p = LocalPal.current
  Text("Language", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
  Text("Nexa answers in this language, and voice input and read-aloud use it. Buttons and menus stay in English.", color = p.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = Sp.xs, bottom = Sp.s))
  Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Languages.forEach { (code, label) -> Chip(label, st.lang == code) { st.pickLang(code) } }
  }
}

/** Where code and commands run: on the phone, on GitHub, or ask each time. */
@Composable
fun RunWherePicker(st: AppState) {
  val p = LocalPal.current
  Text("Where code runs", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
  Text("Shell commands and scripts. On GitHub needs your GitHub account connected and uploads the script to your private nexa-render repository.", color = p.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = Sp.xs, bottom = Sp.s))
  SegRow { listOf(0 to "Ask me", 1 to "On the phone", 2 to "On GitHub").forEachIndexed { i, (v, l) -> Seg(l, st.runWhere == v, first = i == 0) { st.pickRunWhere(v) } } }
  StateNote(when (st.runWhere) { 1 -> "Runs on this phone, inside Nexa's workspace."; 2 -> "Runs on GitHub in your private nexa-render repository."; else -> "Nexa asks each time where to run it." })
}

/** Each thing the person shared can be removed on its own. */
@Composable
fun YourData(st: AppState) {
  val p = LocalPal.current
  val scope = rememberCoroutineScope()
  Text("Your data", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Medium)
  Text("Delete anything you shared with Nexa, one thing at a time.", color = p.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = Sp.xs, bottom = Sp.xs))
  @Composable fun item(icon: String, title: String, sub: String, has: Boolean, danger: Boolean = true, act: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = Sp.xs).clip(rs(16)).pressable { if (has) st.confirm("Delete $title?", sub, "Delete") { act(); st.notice = "$title deleted" } else st.notice = "Nothing to delete" }.padding(horizontal = Sp.xs, vertical = Sp.s), verticalAlignment = Alignment.CenterVertically) {
      Lucide(icon, if (has) p.text else p.muted, 20.dp); Spacer(Modifier.width(Sp.m))
      Column(Modifier.weight(1f)) { Text(title, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = if (has) p.text else p.muted, fontSize = 15.sp); Text(if (has) sub else "Nothing saved", maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = p.muted, fontSize = 12.sp, lineHeight = 17.sp) }
      if (has) Lucide("trash", DangerRed, 18.dp)
    }
  }
  item("key-round", "Provider keys", "The API keys you added for AI providers.", true) {
    scope.launch { withContext(Dispatchers.IO) { try { FlApi.keys(st.store).forEach { FlApi.deleteKey(st.store, it.id) } } catch (e: Exception) {} } }
  }
  item("github", "GitHub sign-in", "Your GitHub token on this phone.", st.ghToken.isNotBlank()) { st.ghSignOut() }
  item("shield", "VirusTotal key", "The key used to check links.", st.vtKey.isNotBlank()) { st.saveVt("", st.vtOn) }
  item("plug", "Connectors and their sign-ins", "Every connector and the tokens saved for it.", st.connectors.isNotEmpty()) { st.connectors.toList().forEach { st.removeConn(it) } }
  item("folder", "Memory", "Every note Nexa kept about you.", st.memory.isNotBlank()) { st.saveMemory("") }
  item("message-square", "All chats", "Every chat and project conversation.", st.chats.isNotEmpty()) { st.deleteAllChats() }
  item("globe", "Browser cookies and site data", "Cookies and storage from the in-app browser.", true) {
    android.webkit.CookieManager.getInstance().removeAllCookies(null); android.webkit.CookieManager.getInstance().flush(); android.webkit.WebStorage.getInstance().deleteAllData()
  }
}
