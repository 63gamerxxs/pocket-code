package com.nexaai.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
    val st = Holder.s ?: AppState(Store(applicationContext)).also { Holder.s = it }
    setContent { NexaTheme(st.accent) { Root(st) } }
  }
}
