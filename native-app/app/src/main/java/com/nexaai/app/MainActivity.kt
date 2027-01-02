package com.nexaai.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloat

class MainActivity : ComponentActivity() {
  private lateinit var st: AppState

  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
    // MIUI and some other skins invert apps in their own dark mode and break the colours. Nexa has its own dark theme, so opt out.
    if (android.os.Build.VERSION.SDK_INT >= 29) { try { window.decorView.isForceDarkAllowed = false } catch (_: Throwable) { } }
    val crash = java.io.File(filesDir, "crash.txt")
    if (crash.exists()) { val tx = crash.readText().take(2500); Log.add("Last time the app closed unexpectedly:\n" + tx); CrashInfo.text = tx; crash.delete() }
    val old = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { t, e -> try { crash.writeText(android.util.Log.getStackTraceString(e)) } catch (_: Exception) {}; old?.uncaughtException(t, e) }
    // Compose can throw "ActiveParent with no focused child" when a text field is tapped while the focus tree is being rebuilt.
    // It is harmless (the tap is just dropped), so that one error is swallowed and the app keeps running. Anything else still crashes normally.
    android.os.Handler(android.os.Looper.getMainLooper()).post {
      while (true) {
        try { android.os.Looper.loop() }
        catch (e: Throwable) {
          val focus = e is IllegalArgumentException && (e.message ?: "").contains("ActiveParent with no focused child")
          if (focus) { Log.add("Ignored a focus glitch: ${e.message}"); continue } else throw e
        }
      }
    }
    Engine.boot(applicationContext)
    st = Holder.s ?: AppState(Store(applicationContext), applicationContext).also { Holder.s = it }
    setContent { NexaTheme(st.themeMode) { ImmersiveEffect(st.flag("immersive", false)); Root(st); LoadingScreen() } }
    handle(intent)
  }

  override fun onStart() { super.onStart(); AppFlags.fg = true; checkSched() }
  /** Every time the app opens: confirm the background-task approvals still hold, and put the alarms back. If one fails, everything is switched off and the person is asked again. */
  private fun checkSched() {
    try {
      val s = Store(applicationContext)
      if (Sched.load(s).none { it.on }) return
      val bad = Sched.load(s).firstNotNullOfOrNull { t -> if (t.on) Sched.gate(applicationContext, s, t) else null }
      if (bad != null) Sched.shutOff(applicationContext, s, bad) else Sched.arm(applicationContext, s)
    } catch (_: Exception) {}
  }
  override fun onStop() { super.onStop(); AppFlags.fg = false; Ears.killAll() }

  override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

  private fun handle(i: Intent?) {
    if (i?.action == QuickTile.ACTION) { st.quickAsk(); i.action = null; return }
    val u = i?.data ?: return
    if (u.scheme == "nexaai" && (u.host == "oauth" || u.query?.contains("code=") == true)) st.onRedirect(u)
    if (u.scheme == "nexaai" && u.host == "new") st.open(com.nexaai.app.Chat())
    if (u.scheme == "nexaai" && u.host == "voice") { if (!st.limited()) st.callOn = true }
    if (u.scheme == "nexaai" && u.host == "camera") { if (!st.limited()) st.cameraOn = true }
  }
}

@androidx.compose.runtime.Composable
fun ImmersiveEffect(on: Boolean) {
  val v = androidx.compose.ui.platform.LocalView.current
  androidx.compose.runtime.SideEffect { Haptic.view = v }
  androidx.compose.runtime.SideEffect {
    val w = (v.context as? android.app.Activity)?.window ?: return@SideEffect
    val c = androidx.core.view.WindowCompat.getInsetsController(w, v)
    if (on) { c.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; c.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
    else c.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
  }
}

/** Shown for a moment at launch while the first screen is built, then fades away. */
@androidx.compose.runtime.Composable
fun LoadingScreen() {
  val p = LocalPal.current
  var on by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }
  androidx.compose.runtime.LaunchedEffect(Unit) { val t0 = System.currentTimeMillis(); while (Engine.state != "ready" && Engine.state != "error" && System.currentTimeMillis() - t0 < 15000) kotlinx.coroutines.delay(150); kotlinx.coroutines.delay(300); on = false }
  androidx.compose.animation.AnimatedVisibility(on, exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(320))) {
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(p.bg), contentAlignment = androidx.compose.ui.Alignment.Center) {
      androidx.compose.foundation.layout.Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
        Logo(72.dp, roam = true)
        androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.height(28.dp))
        androidx.compose.material3.Text(Engine.message, color = p.muted, fontSize = 14.sp)
      }
    }
  }
}
