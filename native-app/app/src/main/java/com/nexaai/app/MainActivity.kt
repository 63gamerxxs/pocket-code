package com.nexaai.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
  private lateinit var st: AppState

  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
    val crash = java.io.File(filesDir, "crash.txt")
    if (crash.exists()) { val tx = crash.readText().take(2500); Log.add("Last time the app closed unexpectedly:\n" + tx); CrashInfo.text = tx; crash.delete() }
    val old = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { t, e -> try { crash.writeText(android.util.Log.getStackTraceString(e)) } catch (_: Exception) {}; old?.uncaughtException(t, e) }
    Engine.boot(applicationContext)
    st = Holder.s ?: AppState(Store(applicationContext), applicationContext).also { Holder.s = it }
    setContent { NexaTheme(st.accent, st.customAccent, st.customBg, st.themeMode, st.round, st.theme, st.font) { Root(st) } }
    handle(intent)
  }

  override fun onStart() { super.onStart(); AppFlags.fg = true; if ((Holder.s?.assistOn == true) && android.provider.Settings.canDrawOverlays(this)) OverlayService.start(this) }
  override fun onStop() { super.onStop(); AppFlags.fg = false }

  override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

  private fun handle(i: Intent?) {
    val u = i?.data ?: return
    if (u.scheme == "nexaai" && (u.host == "oauth" || u.query?.contains("code=") == true)) st.onRedirect(u)
  }
}
