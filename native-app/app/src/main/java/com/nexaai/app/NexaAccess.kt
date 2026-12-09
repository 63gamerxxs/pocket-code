package com.nexaai.app

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/** Reads the text on screen, only when the floating assistant asks for it. */
class NexaAccess : AccessibilityService() {
  override fun onServiceConnected() { inst = this }
  override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
  override fun onInterrupt() {}
  /** Holding the back button opens Nexa. Short presses pass straight through. Works with the three-button navigation bar. */
  override fun onKeyEvent(e: android.view.KeyEvent): Boolean {
    if (e.keyCode != android.view.KeyEvent.KEYCODE_BACK || Holder.s?.assistOn != true) return false
    if (e.action == android.view.KeyEvent.ACTION_DOWN && e.repeatCount == 1) { OverlayService.open(this, true); held = true; return true }
    if (e.action == android.view.KeyEvent.ACTION_UP && held) { held = false; return true }
    return false
  }
  private var held = false
  override fun onDestroy() { if (inst === this) inst = null; super.onDestroy() }

  companion object {
    @Volatile var inst: NexaAccess? = null
    val enabled get() = inst != null
    fun read(): String {
      val root = inst?.rootInActiveWindow ?: return ""
      val sb = StringBuilder()
      fun walk(n: AccessibilityNodeInfo?, depth: Int) {
        if (n == null || sb.length > 6000 || depth > 40) return
        if (n.isPassword) return
        val t = n.text?.toString() ?: n.contentDescription?.toString()
        if (!t.isNullOrBlank()) sb.append(t.trim().take(300)).append('\n')
        for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
      }
      walk(root, 0)
      return Safety.redact(sb.toString().take(6000))
    }
  }
}
