package com.nexaai.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.graphics.PixelFormat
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
  val names = setOf("screen", "guide_screen")
  private const val MAX_STEPS = 80
  private val steps = HashMap<Int, Int>()
  private val nodes = ArrayList<AccessibilityNodeInfo>()

  /** Installed launcher apps rarely change mid-task, so find_app and open_app share one scan instead of re-querying PackageManager every call. */
  private var appCache: List<android.content.pm.ResolveInfo>? = null
  private var appCacheAt = 0L
  private fun launcherApps(pm: android.content.pm.PackageManager): List<android.content.pm.ResolveInfo> {
    val now = System.currentTimeMillis()
    appCache?.let { if (now - appCacheAt < 120_000L) return it }
    val l = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).distinctBy { it.activityInfo.packageName }
    appCache = l; appCacheAt = now
    return l
  }

  /**
   * One task of keep-working mode. The person sets a time budget in place of the 80 step cap and names the task and the apps.
   * It stops by itself when the time ends, when it repeats itself or makes no progress, when it leaves the apps, or when risky presses go unanswered.
   */
  class Sess(val task: String, val apps: List<String>, val minutes: Int, val standing: Boolean) {
    val start = System.currentTimeMillis()
    val deadline = if (minutes > 0) start + minutes * 60_000L else 0L
    val pkgs = HashSet<String>(); val hist = ArrayList<String>(); val reads = ArrayList<Int>()
    var stuck = 0; var off = 0; var skipped = 0; var stopped: String? = null; var lastNote = start
  }
  private val sess = HashMap<Int, Sess>()
  private val plans = HashMap<Int, String>()
  fun begin(key: Int, minutes: Int, apps: List<String>, task: String, standing: Boolean = false) { sess[key] = Sess(task, apps, minutes, standing); steps.remove(key) }
  fun end(key: Int) { sess.remove(key); steps.remove(key); plans.remove(key) }
  fun keeping(key: Int): Boolean = sess[key]?.let { it.deadline > 0 && it.stopped == null && System.currentTimeMillis() < it.deadline } == true
  fun standing(key: Int): Boolean = sess[key]?.standing == true
  fun brief(key: Int): String? = sess[key]?.let { "Task: " + it.task + ". Approved apps: " + it.apps.joinToString() + "." + (if (it.deadline > 0) " Minutes left: " + maxOf(0, (it.deadline - System.currentTimeMillis()) / 60000) + "." else "") }
  private fun halt(svc: android.content.Context?, s: Sess, why: String): String {
    s.stopped = why
    if (svc != null) Notify.alert(svc, "Nexa stopped", "Because $why. Task: " + s.task.take(80))
    return "Stopped: $why. Tell the person what was done and what is left."
  }
  /** A risky press went unanswered or was refused while nobody could answer. Three of them end the task. */
  fun noteSkip(key: Int) { val s = sess[key] ?: return; s.skipped++; if (s.skipped >= 3 && s.stopped == null) halt(ScreenService.inst, s, "three risky steps were skipped with nobody to answer") }
  private fun isLauncher(svc: ScreenService, pk: String): Boolean = try { svc.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName == pk } catch (e: Exception) { false }

  private val blockWords = listOf("bank", "wallet", "gcash", "paymaya", "maya", "paypal", "binance", "crypto", "coinbase", "authenticator", "lastpass",
    "bitwarden", "1password", "keepass", "dashlane", "keeper", "revolut", "venmo", "cashapp", "stripe", "payment", "pay.", "finance", "vending", "password")
  private val blockExact = setOf("com.nexaai.app", "com.android.settings", "com.android.systemui", "com.android.packageinstaller", "com.google.android.packageinstaller",
    "com.google.android.permissioncontroller", "com.android.permissioncontroller", "com.google.android.gms", "com.samsung.android.app.settings")
  private val riskyWords = Regex("\\b(send|pay|buy|purchase|order|checkout|delete|remove|erase|clear|confirm|submit|post|publish|transfer|withdraw|subscribe|uninstall|sign out|log out|reset|format)\\b", RegexOption.IGNORE_CASE)

  fun defs(): List<JSONObject> {
    fun str(d: String) = JSONObject().put("type", "string").put("description", d)
    val props = JSONObject()
      .put("action", JSONObject().put("type", "string").put("enum", JSONArray(listOf("status", "open_app", "read", "tap", "type", "scroll", "back", "home", "wait", "tap_at", "long_press", "swipe", "drag", "plan", "find_app"))).put("description", "plan: FIRST step of every task, write what you will do as numbered steps in plan. find_app: look up installed apps by query (name, package, version) before opening one. tap_at: press a spot by x,y. long_press: hold an item or a spot. swipe: slide from x,y to x2,y2. drag: pick up at x,y and drag to x2,y2 (game pieces, sliders, home screen icons). Spots are fractions of the screen from 0 to 1, x to the right and y down. For games use tap_at with times and interval_ms to tap fast. status: is screen control on. open_app: open an app by name. read: list what is on screen with numbers. tap: press an item by number or by its text. type: write text into a field. scroll: up or down. back and home: system buttons. wait: pause."))
      .put("app", str("App name for open_app"))
      .put("plan", str("For plan: numbered steps, then the app facts you researched (what the app is, where its buttons are)."))
      .put("query", str("For find_app: part of an app name"))
      .put("task", str("Only in your first call: what you are going to do, in one line. The person approves exactly this."))
      .put("apps", JSONObject().put("type", "array").put("items", JSONObject().put("type", "string")).put("description", "Only in your first call: the names of the apps you will use. You may only use these."))
      .put("index", JSONObject().put("type", "integer").put("description", "Item number from the latest read"))
      .put("text", str("For tap: visible text to press. For type: the text to write."))
      .put("direction", str("up or down for scroll"))
      .put("ms", JSONObject().put("type", "integer").put("description", "Wait time, at most 3000. For swipe and drag: how long the move takes, 100 to 2000"))
      .put("x", JSONObject().put("type", "number").put("description", "Fraction 0 to 1 across the screen"))
      .put("y", JSONObject().put("type", "number").put("description", "Fraction 0 to 1 down the screen"))
      .put("x2", JSONObject().put("type", "number").put("description", "End x for swipe and drag"))
      .put("y2", JSONObject().put("type", "number").put("description", "End y for swipe and drag"))
      .put("times", JSONObject().put("type", "integer").put("description", "tap_at: how many taps, 1 to 30"))
      .put("interval_ms", JSONObject().put("type", "integer").put("description", "tap_at: pause between taps, 40 to 2000"))
    return listOf(JSONObject().put("type", "function").put("function", JSONObject().put("name", "screen")
      .put("description", "Operate apps on the phone like a person: open an app, read the screen, tap, type, scroll. Every step except read returns the new screen, so do not call read again right after one. Work fast like a person: several steps in a row, no commentary between them. Only use it when the person asks for something that needs it, and prefer the other tools when they can do the job. Needs the person's approval for the task. It never works in banking, payment, password or system settings apps. Before sending, paying, posting or deleting, say what you are about to do. Stop and tell the person if the screen is locked, a login or CAPTCHA appears, or the app asks for a password.")
      .put("parameters", JSONObject().put("type", "object").put("properties", props).put("required", JSONArray(listOf("action"))))),
      JSONObject().put("type", "function").put("function", JSONObject().put("name", "guide_screen")
        .put("description", "Draw on top of the phone screen to show the person where to look or what to press: a glowing box or circle around an item, a line or arrow between two spots, with a short label. It never touches anything, so it needs no approval. Use it when the person asks where something is, how to do something on their phone, or to be guided step by step. Find items by their visible text, or give a spot as fractions 0 to 1. Highlights fade by themselves after the seconds given (default 10).")
        .put("parameters", JSONObject().put("type", "object").put("properties", JSONObject()
            .put("action", str("show or clear"))
            .put("seconds", JSONObject().put("type", "integer").put("description", "How long to keep it, 2 to 60"))
            .put("items", JSONObject().put("type", "array").put("items", JSONObject().put("type", "object").put("properties", JSONObject()
              .put("kind", str("box, circle, line or arrow"))
              .put("text", str("Visible text of the item to mark (box, circle)"))
              .put("x", JSONObject().put("type", "number")).put("y", JSONObject().put("type", "number"))
              .put("w", JSONObject().put("type", "number")).put("h", JSONObject().put("type", "number"))
              .put("x2", JSONObject().put("type", "number")).put("y2", JSONObject().put("type", "number"))
              .put("label", str("Short note shown next to it"))))))
          .put("required", JSONArray(listOf("action"))))))
  }

  fun describe(a: JSONObject) = when (a.optString("action")) {
    "open_app" -> "Open " + a.optString("app").take(30); "read" -> "Read the screen"
    "tap" -> "Tap " + (a.optString("text").ifBlank { "#" + a.optInt("index", -1) }.take(30)); "type" -> "Type text"
    "show" -> "Mark it on your screen"; "clear" -> "Clear the marks"
    "tap_at" -> "Tap the screen"; "long_press" -> "Hold"; "swipe" -> "Swipe"; "drag" -> "Drag"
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

  /** The screen after a step, so one call does the step and shows the result. Checks the same limits as read. */
  private fun peek(svc: ScreenService, s: Sess?): String {
    val pk = currentPkg(svc)
    if (s != null && s.apps.isNotEmpty() && pk.isNotEmpty() && pk !in s.pkgs && !isLauncher(svc, pk)) return "The screen is now in an app that is not approved. Go back or home."
    return read(svc)
  }

  /** A swipe, or a drag when [hold] is above 0: it holds still for that many milliseconds first, then moves. */
  private suspend fun gesture(svc: ScreenService, x: Float, y: Float, x2: Float, y2: Float, ms: Long, hold: Long): Boolean {
    suspend fun go(g: GestureDescription): Boolean = suspendCancellableCoroutine { k ->
      val ok = svc.dispatchGesture(g, object : AccessibilityService.GestureResultCallback() {
        override fun onCompleted(d: GestureDescription?) { if (k.isActive) k.resume(true) }
        override fun onCancelled(d: GestureDescription?) { if (k.isActive) k.resume(false) }
      }, null)
      if (!ok && k.isActive) k.resume(false)
    }
    if (hold <= 0L) {
      val p = Path().apply { moveTo(x, y); if (x2 != x || y2 != y) lineTo(x2, y2) else lineTo(x + 0.5f, y) }
      return go(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, ms)).build())
    }
    val first = GestureDescription.StrokeDescription(Path().apply { moveTo(x, y); lineTo(x + 0.5f, y) }, 0, hold, true)
    if (!go(GestureDescription.Builder().addStroke(first).build())) return false
    val move = first.continueStroke(Path().apply { moveTo(x + 0.5f, y); lineTo(x2, y2) }, 0, ms, false)
    return go(GestureDescription.Builder().addStroke(move).build())
  }

  // ---- Guide: marks drawn on top of the screen. They never take touches and fade out by themselves.
  private class Mark(val kind: String, val r: RectF, val x2: Float, val y2: Float, val label: String)
  private class Overlay(c: android.content.Context, val marks: List<Mark>) : View(c) {
    private val sky = 0xFF56B6F7.toInt()
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = sky; strokeWidth = 5f * c.resources.displayMetrics.density; strokeCap = Paint.Cap.ROUND }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = sky }
    private val chip = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xEE1E1E1E.toInt() }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEDEDF2.toInt(); textSize = 15f * c.resources.displayMetrics.density }
    private val anim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply { duration = 1400; repeatCount = android.animation.ValueAnimator.INFINITE; addUpdateListener { invalidate() } }
    private var born = System.currentTimeMillis()
    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }
    override fun onDraw(cv: Canvas) {
      val d = resources.displayMetrics.density
      val fade = ((System.currentTimeMillis() - born) / 260f).coerceIn(0f, 1f)
      val pulse = (Math.sin(System.currentTimeMillis() / 1400.0 * 2 * Math.PI).toFloat() + 1f) / 2f
      for (m in marks) {
        stroke.alpha = (255 * fade).toInt(); glow.alpha = ((28 + 30 * pulse) * fade).toInt()
        var lx = m.r.left; var ly = m.r.bottom + 8 * d
        when (m.kind) {
          "circle" -> { val rad = maxOf(m.r.width(), m.r.height()) / 2f + 8 * d + 4 * d * pulse; cv.drawCircle(m.r.centerX(), m.r.centerY(), rad, glow); cv.drawCircle(m.r.centerX(), m.r.centerY(), rad, stroke); ly = m.r.centerY() + rad + 8 * d }
          "line", "arrow" -> {
            cv.drawLine(m.r.left, m.r.top, m.x2, m.y2, stroke)
            if (m.kind == "arrow") {
              val ang = Math.atan2((m.y2 - m.r.top).toDouble(), (m.x2 - m.r.left).toDouble()); val len = 18 * d
              for (s in listOf(-0.5, 0.5)) cv.drawLine(m.x2, m.y2, (m.x2 - len * Math.cos(ang + s)).toFloat(), (m.y2 - len * Math.sin(ang + s)).toFloat(), stroke)
            }
            lx = m.r.left; ly = m.r.top - 28 * d
          }
          else -> { val g = RectF(m.r.left - 6 * d, m.r.top - 6 * d, m.r.right + 6 * d, m.r.bottom + 6 * d); cv.drawRoundRect(g, 14 * d, 14 * d, glow); cv.drawRoundRect(g, 14 * d, 14 * d, stroke); lx = g.left; ly = g.bottom + 8 * d }
        }
        if (m.label.isNotBlank()) {
          val w = txt.measureText(m.label) + 24 * d; val h = 34 * d
          val x = lx.coerceIn(8 * d, width - w - 8 * d); val y = (if (ly + h > height - 8 * d) ly - h - 70 * d else ly).coerceIn(8 * d, height - h - 8 * d)
          chip.alpha = (238 * fade).toInt(); txt.alpha = (255 * fade).toInt()
          cv.drawRoundRect(RectF(x, y, x + w, y + h), 17 * d, 17 * d, chip); cv.drawText(m.label, x + 12 * d, y + h / 2f + txt.textSize / 3f, txt)
        }
      }
    }
  }
  private var overlay: View? = null
  private val handler = android.os.Handler(android.os.Looper.getMainLooper())
  private fun dropOverlay() {
    val v = overlay ?: return; overlay = null
    try { (v.context.getSystemService(android.content.Context.WINDOW_SERVICE) as WindowManager).removeView(v) } catch (_: Exception) { }
  }

  private fun findRect(root: AccessibilityNodeInfo?, text: String, out: Rect): Boolean {
    if (root == null) return false
    val hits = try { root.findAccessibilityNodeInfosByText(text) } catch (_: Exception) { null }
    val n = hits?.firstOrNull { it.isVisibleToUser && !it.isPassword } ?: return false
    n.getBoundsInScreen(out); return !out.isEmpty
  }

  /** Marks things on screen. Needs the accessibility service for the overlay layer, not for touching anything. */
  fun guide(a: JSONObject): String {
    val svc = ScreenService.inst ?: return "Screen control is off, so nothing can be drawn. The person can turn it on in Settings, Extend Nexa, Screen control."
    if (a.optString("action") == "clear") { handler.post { dropOverlay() }; return "Cleared." }
    val arr = a.optJSONArray("items") ?: return "Give items to mark."
    val dm = svc.resources.displayMetrics; val w = dm.widthPixels.toFloat(); val h = dm.heightPixels.toFloat()
    val marks = ArrayList<Mark>(); val missing = ArrayList<String>()
    for (i in 0 until minOf(arr.length(), 8)) {
      val o = arr.optJSONObject(i) ?: continue
      val kind = o.optString("kind", "box").lowercase().let { if (it in setOf("box", "circle", "line", "arrow")) it else "box" }
      val label = o.optString("label").take(60)
      if (kind == "line" || kind == "arrow") {
        val x = o.optDouble("x", -1.0).toFloat(); val y = o.optDouble("y", -1.0).toFloat(); val x2 = o.optDouble("x2", -1.0).toFloat(); val y2 = o.optDouble("y2", -1.0).toFloat()
        if (listOf(x, y, x2, y2).any { it !in 0f..1f }) { missing.add("a $kind needs x, y, x2, y2 between 0 and 1"); continue }
        marks.add(Mark(kind, RectF(x * w, y * h, x * w, y * h), x2 * w, y2 * h, label)); continue
      }
      val r = Rect(); val tx = o.optString("text").trim()
      if (tx.isNotEmpty()) {
        if (!findRect(svc.rootInActiveWindow, tx, r)) { missing.add("\"$tx\" is not visible"); continue }
        marks.add(Mark(kind, RectF(r), 0f, 0f, label))
      } else {
        val x = o.optDouble("x", -1.0).toFloat(); val y = o.optDouble("y", -1.0).toFloat()
        if (x !in 0f..1f || y !in 0f..1f) { missing.add("give text or x and y"); continue }
        val bw = o.optDouble("w", 0.12).toFloat().coerceIn(0.02f, 1f) * w; val bh = o.optDouble("h", 0.06).toFloat().coerceIn(0.02f, 1f) * h
        marks.add(Mark(kind, RectF(x * w - bw / 2, y * h - bh / 2, x * w + bw / 2, y * h + bh / 2), 0f, 0f, label))
      }
    }
    if (marks.isEmpty()) return "Nothing drawn: " + missing.joinToString("; ") + "."
    val secs = a.optInt("seconds", 10).coerceIn(2, 60)
    handler.post {
      dropOverlay()
      try {
        val v = Overlay(svc, marks)
        val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
          WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.START
        (svc.getSystemService(android.content.Context.WINDOW_SERVICE) as WindowManager).addView(v, lp); overlay = v
        handler.postDelayed({ if (overlay === v) dropOverlay() }, secs * 1000L)
      } catch (_: Exception) { }
    }
    return "Marked " + marks.size + " thing(s) on the screen for $secs seconds." + (if (missing.isEmpty()) "" else " Skipped: " + missing.joinToString("; ") + ".")
  }

  private fun currentPkg(svc: ScreenService) = svc.rootInActiveWindow?.packageName?.toString().orEmpty()

  /** Runs one step. [ask] shows an approval and returns true if allowed. [key] counts steps per run. */
  suspend fun run(a: JSONObject, ask: suspend (String) -> Boolean, key: Int): String {
    val act = a.optString("action")
    val svc = ScreenService.inst
    if (act == "status") return if (svc == null) "Screen control is off. The person can turn it on in Settings, Extend Nexa, Screen control." else "Screen control is on. Current app: " + currentPkg(svc).ifEmpty { "unknown" }
    if (svc == null) return "Screen control is off. Tell the person to turn it on in Settings, Extend Nexa, Screen control."
    if (act == "find_app") {
      val q = a.optString("query").trim().lowercase(); val pm = svc.packageManager
      val all = launcherApps(pm)
      val hits = all.filter { q.isEmpty() || it.loadLabel(pm).toString().lowercase().contains(q) || it.activityInfo.packageName.lowercase().contains(q) }.take(12)
      return if (hits.isEmpty()) "No installed app matches \"$q\". Say so, or search the web for the app to learn its exact name." else hits.joinToString("\n") { h -> val v = try { pm.getPackageInfo(h.activityInfo.packageName, 0).versionName } catch (e: Exception) { null }; h.loadLabel(pm).toString() + " (" + h.activityInfo.packageName + (if (v != null) ", v$v" else "") + ")" }
    }
    if (act == "plan") {
      val pl = a.optString("plan").trim()
      if (pl.length < 12) return "Write the plan: numbered steps, then what you know about the app."
      plans[key] = pl.take(1500); if (plans.size > 20) plans.keys.firstOrNull { it != key }?.let { plans.remove(it) }
      return "Plan saved. Now do every step in order, fast. Do not stop to re-plan unless a step fails."
    }
    if (act != "wait" && plans[key] == null) return "Plan first. If the app is new to you, use find_app and search the web for how it works. Then call screen with action plan and numbered steps. Then act."
    val n = (steps[key] ?: 0) + 1; steps[key] = n
    if (steps.size > 20) steps.keys.firstOrNull { it != key }?.let { steps.remove(it) }
    val s = sess[key]; val now = System.currentTimeMillis()
    if (s != null) {
      s.stopped?.let { return "Stopped: $it. Tell the person what was done and what is left." }
      if (s.deadline > 0 && now > s.deadline) return halt(svc, s, "the time budget ended")
      if (s.deadline > 0 && now - s.lastNote > 15 * 60_000L) { s.lastNote = now; Notify.done(svc, "Nexa is still working", s.task.take(60) + " · " + maxOf(0, (s.deadline - now) / 60000) + " min left") }
    }
    if ((s == null || s.deadline == 0L) && n > MAX_STEPS) return "Step limit reached for this task. Ask the person if they want to continue."
    if (s != null && act != "wait") {
      val sig = act + "|" + a.optInt("index", -1) + "|" + a.optString("text").take(30) + "|" + a.optString("direction") + "|" + a.optString("app").lowercase()
      s.hist.add(sig); if (s.hist.size > 8) s.hist.removeAt(0)
      if (act !in setOf("read", "tap_at", "swipe", "drag", "long_press") && s.hist.count { it == sig } >= 4) {
        s.hist.clear(); s.stuck++
        return if (s.stuck >= 2) halt(svc, s, "it kept repeating the same step") else "Stuck check: you repeated the same step 4 times with no change. Try a different way, or stop and tell the person."
      }
    }
    when (act) {
      "read" -> {
        val pkR = currentPkg(svc)
        if (s != null && s.apps.isNotEmpty() && pkR.isNotEmpty() && pkR !in s.pkgs && !isLauncher(svc, pkR)) {
          s.off++
          return if (s.off >= 3) halt(svc, s, "it left the approved apps") else "Off task: this app is not one of the approved apps (" + s.apps.joinToString() + "). Go back or home, then open an approved app. Nothing was read."
        }
        val r = read(svc)
        if (s != null) {
          s.reads.add(r.hashCode()); if (s.reads.size > 5) s.reads.removeAt(0)
          if (s.reads.size == 5 && s.reads.all { it == s.reads[0] } && s.hist.count { !it.startsWith("read") } >= 3) {
            s.reads.clear(); s.stuck++
            return if (s.stuck >= 2) halt(svc, s, "the screen stopped changing") else "Stuck check: the screen has not changed over several steps. Try something different, or stop and tell the person."
          }
        }
        return r
      }
      "back" -> { svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK); delay(350); return "Done.\n" + peek(svc, s) }
      "home" -> { svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME); delay(350); return "Done.\n" + peek(svc, s) }
      "wait" -> { delay(a.optLong("ms", 1000).coerceIn(100, 3000)); return "Done." }
      "open_app" -> {
        val want = a.optString("app").trim().lowercase()
        if (want.isEmpty()) return "Give the app name."
        val pm = svc.packageManager
        val list = launcherApps(pm)
        val hit = list.firstOrNull { it.loadLabel(pm).toString().equals(want, true) } ?: list.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(want) }
          ?: list.firstOrNull { l -> val lb = l.loadLabel(pm).toString().lowercase(); want.split(" ", "-").filter { it.length > 2 }.let { tk -> tk.isNotEmpty() && tk.all { lb.contains(it) } } }
          ?: return "No app named \"$want\" was found. Use find_app with part of the name."
        val pk = hit.activityInfo.packageName
        blocked(pk)?.let { return it }
        if (s != null && s.apps.isNotEmpty()) {
          val lb = hit.loadLabel(pm).toString().lowercase()
          if (s.apps.none { lb.contains(it) || it.contains(lb) }) { s.off++; return if (s.off >= 3) halt(svc, s, "it tried to open apps that were not approved") else "Not approved: " + hit.loadLabel(pm) + " is not in the approved list (" + s.apps.joinToString() + ")." }
        }
        s?.pkgs?.add(pk)
        val i = pm.getLaunchIntentForPackage(pk) ?: return "That app cannot be opened."
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { svc.startActivity(i); delay(450); "Opened " + hit.loadLabel(pm) + ".\n" + peek(svc, s) } catch (e: Exception) { "Android blocked opening the app from the background. Ask the person to open it, or try the home screen and tap its icon." }
      }
    }
    val pk = currentPkg(svc)
    if (pk.isEmpty()) return "Nothing on screen. The screen may be off or locked."
    blocked(pk)?.let { return it }
    if (s != null && s.apps.isNotEmpty() && pk !in s.pkgs && !isLauncher(svc, pk)) {
      s.off++
      return if (s.off >= 3) halt(svc, s, "it left the approved apps") else "Off task: this app is not one of the approved apps (" + s.apps.joinToString() + "). Go back or home, then open an approved app."
    }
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
        delay(300)
        return if (ok) "Tapped.\n" + peek(svc, s) else "The tap did not work. Read again and try another item."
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
        delay(150)
        return if (ok) "Typed.\n" + peek(svc, s) else "Typing failed. Tap the field first."
      }
      "scroll" -> {
        val sc = nodes.firstOrNull { it.isScrollable } ?: return "Nothing scrolls here. Read the screen first."
        val ok = sc.performAction(if (a.optString("direction").lowercase() == "up") AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
        delay(280)
        return if (ok) "Scrolled.\n" + peek(svc, s) else "Could not scroll further."
      }
      "tap_at", "long_press", "swipe", "drag" -> {
        val dm = svc.resources.displayMetrics; val w = dm.widthPixels.toFloat(); val h = dm.heightPixels.toFloat()
        var fx = a.optDouble("x", -1.0).toFloat(); var fy = a.optDouble("y", -1.0).toFloat()
        if (act == "long_press" && fx < 0) {
          val idx = a.optInt("index", -1); val tg = if (idx >= 0) nodes.getOrNull(idx) else null
          if (tg != null) { val r = Rect(); tg.getBoundsInScreen(r); fx = r.exactCenterX() / w; fy = r.exactCenterY() / h }
        }
        if (fx !in 0f..1f || fy !in 0f..1f) return "Give x and y as fractions of the screen from 0 to 1."
        val px = fx * w; val py = fy * h
        val ms = a.optLong("ms", if (act == "long_press") 700 else 350).coerceIn(60, 2500)
        val ok: Boolean = when (act) {
          "tap_at" -> {
            val times = a.optInt("times", 1).coerceIn(1, 30); val gap = a.optLong("interval_ms", 120).coerceIn(40, 2000)
            var good = true
            for (i in 0 until times) { if (!gestureTap(svc, px, py)) good = false; if (i < times - 1) delay(gap) }
            good
          }
          "long_press" -> gesture(svc, px, py, px, py, ms.coerceAtLeast(500), 0)
          "swipe" -> { val x2 = a.optDouble("x2", -1.0).toFloat(); val y2 = a.optDouble("y2", -1.0).toFloat(); if (x2 !in 0f..1f || y2 !in 0f..1f) return "Give x2 and y2 for the end point."; gesture(svc, px, py, x2 * w, y2 * h, ms, 0) }
          else -> { val x2 = a.optDouble("x2", -1.0).toFloat(); val y2 = a.optDouble("y2", -1.0).toFloat(); if (x2 !in 0f..1f || y2 !in 0f..1f) return "Give x2 and y2 for the end point."; gesture(svc, px, py, x2 * w, y2 * h, ms.coerceAtLeast(200), 380) }
        }
        delay(if (act == "tap_at" && a.optInt("times", 1) > 3) 60 else 220)
        return if (ok) "Done.\n" + peek(svc, s) else "The gesture did not work here. Some apps block touches from other apps."
      }
    }
    return "Unknown action."
  }
}
