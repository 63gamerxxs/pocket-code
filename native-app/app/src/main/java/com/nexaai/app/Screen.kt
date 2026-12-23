package com.nexaai.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

/** The Android accessibility service. It does nothing until the person turns it on in Android settings. */
class ScreenService : AccessibilityService() {
  companion object { @Volatile var inst: ScreenService? = null }
  override fun onServiceConnected() { inst = this }
  override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
  override fun onInterrupt() {}
  override fun onUnbind(intent: Intent?): Boolean { inst = null; return super.onUnbind(intent) }
  override fun onDestroy() { inst = null; super.onDestroy() }
}

/**
 * Screen control for chats. Works only while the service is on, after the person allows it for that task, and never in
 * banking, payment, password or system settings apps. Password fields are never read or typed into. Sending, paying
 * and deleting ask again. Nexa's own windows are off limits so it cannot press its own Allow buttons.
 */
object Screen {
  val names = setOf("screen")
  private const val MAX_STEPS = 80
  private val steps = HashMap<Int, Int>()
  private val nodes = ArrayList<AccessibilityNodeInfo>()

  private val blockWords = listOf("bank", "wallet", "gcash", "paymaya", "maya", "paypal", "binance", "crypto", "coinbase", "authenticator", "lastpass",
    "bitwarden", "1password", "keepass", "dashlane", "keeper", "revolut", "venmo", "cashapp", "stripe", "payment", "pay.", "finance", "vending", "password")
  private val blockExact = setOf("com.nexaai.app", "com.android.settings", "com.android.systemui", "com.android.packageinstaller", "com.google.android.packageinstaller",
    "com.google.android.permissioncontroller", "com.android.permissioncontroller", "com.google.android.gms", "com.samsung.android.app.settings")
  private val riskyWords = Regex("\\b(send|pay|buy|purchase|order|checkout|delete|remove|erase|clear|confirm|submit|post|publish|transfer|withdraw|subscribe|uninstall|sign out|log out|reset|format)\\b", RegexOption.IGNORE_CASE)

  fun defs(): List<JSONObject> {
    fun str(d: String) = JSONObject().put("type", "string").put("description", d)
    val props = JSONObject()
      .put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("status", "open_app", "read", "tap", "type", "scroll", "back", "home", "wait"))).put("description", "status: is screen control on. open_app: open an app by name. read: list what is on screen with numbers. tap: press an item by number or by its text. type: write text into a field. scroll: up or down. back and home: system buttons. wait: pause."))
      .put("app", str("App name for open_app"))
      .put("index", JSONObject().put("type", "integer").put("description", "Item number from the latest read"))
      .put("text", str("For tap: visible text to press. For type: the text to write."))
      .put("direction", str("up or down for scroll"))
      .put("ms", JSONObject().put("type", "integer").put("description", "Wait time, at most 3000"))
    return listOf(JSONObject().put("type", "function").put("function", JSONObject().put("name", "screen")
      .put("description", "Operate apps on the phone like a person: open an app, read the screen, tap, type, scroll. Always read after each step to see the result. Do one small step at a time. Only use it when the person asks for something that needs it, and prefer the other tools when they can do the job. Needs the person's approval for the task. It never works in banking, payment, password or system settings apps. Before sending, paying, posting or deleting, say what you are about to do. Stop and tell the person if the screen is locked, a login or CAPTCHA appears, or the app asks for a password.")
      .put("parameters", JSONObject().put("type", "object").put("properties", props).put("required", JSONArray(listOf("action"))))))
  }

  fun describe(a: JSONObject) = when (a.optString("action")) {
    "open_app" -> "Open " + a.optString("app").take(30); "read" -> "Read the screen"
    "tap" -> "Tap " + (a.optString("text").ifBlank { "#" + a.optInt("index", -1) }.take(30)); "type" -> "Type text"
    "scroll" -> "Scroll " + a.optString("direction"); "back" -> "Go back"; "home" -> "Go home"; "wait" -> "Wait"; else -> "Screen status"
  }

  private fun blocked(pkg: String): String? {
    val p = pkg.lowercase()
    if (p in blockExact || blockWords.any { it in p }) return "Blocked: Nexa never controls this app ($pkg)."
    return null
  }

  private fun lbl(n: AccessibilityNodeInfo): String =
    (n.text?.toString() ?: n.contentDescription?.toString() ?: n.hintText?.toString() ?: "").replace(Regex("\\s+"), " ").trim()

  private fun walk(n: AccessibilityNodeInfo?, depth: Int, sb: StringBuilder) {
    if (n == null || depth > 30 || nodes.size >= 120) return
    if (n.isVisibleToUser) {
      val t = lbl(n)
      if (n.isPassword) { nodes.add(n); sb.append("[").append(nodes.size - 1).append("] password field (hidden)\n") }
      else if (t.isNotEmpty() || n.isClickable || n.isEditable || n.isScrollable) {
        nodes.add(n)
        val f = listOfNotNull(if (n.isEditable) "field" else null, if (n.isClickable) "button" else null, if (n.isScrollable) "scrolls" else null, if (n.isChecked) "checked" else null).joinToString(", ")
        sb.append("[").append(nodes.size - 1).append("] ").append(Safety.redact(t).take(80).ifEmpty { "(no text)" }).append(if (f.isNotEmpty()) "  ($f)" else "").append('\n')
      }
    }
    for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1, sb)
  }

  private fun read(svc: ScreenService): String {
    val root = svc.rootInActiveWindow ?: return "Nothing to read. The screen may be off or locked."
    val pk = root.packageName?.toString().orEmpty()
    blocked(pk)?.let { return it }
    nodes.clear()
    val sb = StringBuilder("App: ").append(pk).append('\n')
    walk(root, 0, sb)
    if (nodes.isEmpty()) sb.append("(nothing readable here)")
    return sb.toString().take(6000)
  }

  private fun clickable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
    var c: AccessibilityNodeInfo? = n; var d = 0
    while (c != null && d < 6) { if (c.isClickable) return c; c = c.parent; d++ }
    return null
  }

  private suspend fun gestureTap(svc: ScreenService, x: Float, y: Float): Boolean = suspendCancellableCoroutine { k ->
    val path = Path().apply { moveTo(x, y) }
    val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, 60)).build()
    val ok = svc.dispatchGesture(g, object : AccessibilityService.GestureResultCallback() {
      override fun onCompleted(d: GestureDescription?) { if (k.isActive) k.resume(true) }
      override fun onCancelled(d: GestureDescription?) { if (k.isActive) k.resume(false) }
    }, null)
    if (!ok && k.isActive) k.resume(false)
  }

  private fun currentPkg(svc: ScreenService) = svc.rootInActiveWindow?.packageName?.toString().orEmpty()

  /** Runs one step. [ask] shows an approval and returns true if allowed. [key] counts steps per run. */
  suspend fun run(a: JSONObject, ask: suspend (String) -> Boolean, key: Int): String {
    val act = a.optString("action")
    val svc = ScreenService.inst
    if (act == "status") return if (svc == null) "Screen control is off. The person can turn it on in Settings, Extend Nexa, Screen control." else "Screen control is on. Current app: " + currentPkg(svc).ifEmpty { "unknown" }
    if (svc == null) return "Screen control is off. Tell the person to turn it on in Settings, Extend Nexa, Screen control."
    val n = (steps[key] ?: 0) + 1; steps[key] = n
    if (steps.size > 20) steps.keys.firstOrNull { it != key }?.let { steps.remove(it) }
    if (n > MAX_STEPS) return "Step limit reached for this task. Ask the person if they want to continue."
    when (act) {
      "read" -> return read(svc)
      "back" -> { svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK); delay(500); return "Done." }
      "home" -> { svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME); delay(500); return "Done." }
      "wait" -> { delay(a.optLong("ms", 1000).coerceIn(100, 3000)); return "Done." }
      "open_app" -> {
        val want = a.optString("app").trim().lowercase()
        if (want.isEmpty()) return "Give the app name."
        val pm = svc.packageManager
        val list = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val hit = list.firstOrNull { it.loadLabel(pm).toString().equals(want, true) } ?: list.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(want) }
          ?: return "No app named \"$want\" was found."
        val pk = hit.activityInfo.packageName
        blocked(pk)?.let { return it }
        val i = pm.getLaunchIntentForPackage(pk) ?: return "That app cannot be opened."
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { svc.startActivity(i); delay(1200); "Opened " + hit.loadLabel(pm) + ". Read the screen next." } catch (e: Exception) { "Android blocked opening the app from the background. Ask the person to open it, or try the home screen and tap its icon." }
      }
    }
    val pk = currentPkg(svc)
    if (pk.isEmpty()) return "Nothing on screen. The screen may be off or locked."
    blocked(pk)?.let { return it }
    when (act) {
      "tap" -> {
        val idx = a.optInt("index", -1); val txt = a.optString("text").trim()
        val target = if (idx >= 0) nodes.getOrNull(idx) else if (txt.isNotEmpty()) nodes.firstOrNull { lbl(it).contains(txt, true) } else null
        if (target == null) return "Nothing matches. Read the screen again to get fresh numbers."
        if (target.isPassword) return "That is a password field. Nexa does not use it."
        val label = lbl(target)
        if (riskyWords.containsMatchIn(label) && !ask("Nexa wants to press \"" + label.take(50) + "\" in this app. Allow it?")) return "The person did not allow that press."
        val c = clickable(target)
        val ok = if (c != null) c.performAction(AccessibilityNodeInfo.ACTION_CLICK) else { val r = Rect(); target.getBoundsInScreen(r); gestureTap(svc, r.exactCenterX(), r.exactCenterY()) }
        delay(700)
        return if (ok) "Tapped. Read the screen to see the result." else "The tap did not work. Read again and try another item."
      }
      "type" -> {
        val text = a.optString("text").take(2000)
        if (text.isEmpty()) return "Nothing to type."
        if (Safety.hasSecret(text)) return "Not typed: the text looks like a key or secret."
        val idx = a.optInt("index", -1)
        val f = (if (idx >= 0) nodes.getOrNull(idx) else svc.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)) ?: return "No field is selected. Tap a field first, or give its number."
        if (f.isPassword) return "That is a password field. Nexa does not type into it."
        if (!f.isEditable) return "That item is not a text field."
        val b = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        val ok = f.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)
        delay(400)
        return if (ok) "Typed." else "Typing failed. Tap the field first."
      }
      "scroll" -> {
        val sc = nodes.firstOrNull { it.isScrollable } ?: return "Nothing scrolls here. Read the screen first."
        val ok = sc.performAction(if (a.optString("direction").lowercase() == "up") AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
        delay(500)
        return if (ok) "Scrolled. Read the screen again." else "Could not scroll further."
      }
    }
    return "Unknown action."
  }
}
