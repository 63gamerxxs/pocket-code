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
    Engine.boot(applicationContext)
    st = Holder.s ?: AppState(Store(applicationContext), applicationContext).also { Holder.s = it }
    setContent { NexaTheme(st.accent, st.customAccent, st.customBg, st.themeMode, st.round) { Root(st) } }
    handle(intent)
  }

  override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

  private fun handle(i: Intent?) {
    val u = i?.data ?: return
    if (u.scheme == "nexaai" && u.host == "oauth") st.onRedirect(u)
  }
}
