package com.nexaai.app

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.InputType
import android.text.util.Linkify
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat

/** The floating Nexa button: tap to type or speak, with the screen text attached if screen reading is on. */
class OverlayService : Service() {
  private lateinit var wm: WindowManager
  private var bubble: TextView? = null
  private var panel: LinearLayout? = null
  private val ui = Handler(Looper.getMainLooper())
  private var reco: SpeechRecognizer? = null
  private var tts: android.speech.tts.TextToSpeech? = null
  private var screen = ""
  private var useScreen = true
  private var spoken = false
  private var reply: TextView? = null
  private val d get() = resources.displayMetrics.density

  override fun onBind(i: Intent?): IBinder? = null

  override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.createNotificationChannel(NotificationChannel("assistant", "Floating assistant", NotificationManager.IMPORTANCE_LOW))
    val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    val n: Notification = NotificationCompat.Builder(this, "assistant").setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Nexa assistant is on").setContentText("Tap the floating button to ask Nexa").setOngoing(true).setContentIntent(open).build()
    try {
      if (android.os.Build.VERSION.SDK_INT >= 29) startForeground(9, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(9, n)
    } catch (e: Exception) { startForeground(9, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) }
    if (!android.provider.Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY }
    wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    if (bubble == null) addBubble()
    return START_STICKY
  }

  private fun round(color: Int, r: Float) = GradientDrawable().apply { setColor(color); cornerRadius = r * d }

  @SuppressLint("ClickableViewAccessibility")
  private fun addBubble() {
    val b = TextView(this).apply { text = "N"; setTextColor(Color.WHITE); textSize = 22f; gravity = Gravity.CENTER; typeface = android.graphics.Typeface.DEFAULT_BOLD; background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF7C5CFF.toInt()) }; elevation = 8 * d }
    val lp = WindowManager.LayoutParams((56 * d).toInt(), (56 * d).toInt(), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT)
    lp.gravity = Gravity.TOP or Gravity.START; lp.x = (resources.displayMetrics.widthPixels - 70 * d).toInt(); lp.y = (resources.displayMetrics.heightPixels * 0.4).toInt()
    var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
    b.setOnTouchListener { v, e ->
      when (e.action) {
        MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; ox = lp.x; oy = lp.y; moved = false }
        MotionEvent.ACTION_MOVE -> { val dx = e.rawX - sx; val dy = e.rawY - sy; if (Math.abs(dx) > 8 * d || Math.abs(dy) > 8 * d) moved = true; if (moved) { lp.x = (ox + dx).toInt().coerceIn(0, resources.displayMetrics.widthPixels - v.width); lp.y = (oy + dy).toInt().coerceIn(0, resources.displayMetrics.heightPixels - v.height); wm.updateViewLayout(v, lp) } }
        MotionEvent.ACTION_UP -> if (!moved) togglePanel() else { val mid = resources.displayMetrics.widthPixels / 2; lp.x = if (lp.x + v.width / 2 < mid) 0 else resources.displayMetrics.widthPixels - v.width; wm.updateViewLayout(v, lp) }
      }
      true
    }
    wm.addView(b, lp); bubble = b
  }

  private fun togglePanel() {
    if (panel != null) { closePanel(); return }
    screen = if (NexaAccess.enabled) NexaAccess.read() else ""
    val w = minOf(resources.displayMetrics.widthPixels - (24 * d).toInt(), (420 * d).toInt())
    val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = round(0xF2161618.toInt(), 24f); setPadding((16 * d).toInt(), (14 * d).toInt(), (16 * d).toInt(), (12 * d).toInt()); elevation = 12 * d }
    val r = TextView(this).apply { setTextColor(0xFFEDEDED.toInt()); textSize = 15f; setLineSpacing(0f, 1.15f); text = if (NexaAccess.enabled) "Ask anything. I can also see this screen." else "Ask anything. Turn on screen reading in Nexa, Tools, Assistant, to let me see your screen." }
    reply = r
    col.addView(ScrollView(this).apply { addView(r) }, LinearLayout.LayoutParams(-1, -2).also { it.bottomMargin = (10 * d).toInt() })
    val input = EditText(this).apply { hint = "Ask Nexa"; setHintTextColor(0xFF8E8E93.toInt()); setTextColor(Color.WHITE); textSize = 15f; background = round(0xFF2C2C2E.toInt(), 20f); setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt()); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES; imeOptions = EditorInfo.IME_ACTION_SEND; maxLines = 3 }
    fun chip(t: String, bg: Int, fg: Int, onClick: () -> Unit) = TextView(this).apply { text = t; setTextColor(fg); textSize = 14f; gravity = Gravity.CENTER; background = round(bg, 20f); setPadding((14 * d).toInt(), (9 * d).toInt(), (14 * d).toInt(), (9 * d).toInt()); setOnClickListener { onClick() } }
    val send = { val t = input.text.toString().trim(); if (t.isNotEmpty()) { input.setText(""); ask(t) } }
    input.setOnEditorActionListener { _, _, _ -> send(); true }
    col.addView(input, LinearLayout.LayoutParams(-1, -2))
    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
    fun lp() = LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = (8 * d).toInt(); it.topMargin = (10 * d).toInt() }
    row.addView(chip("Screen: " + (if (useScreen) "on" else "off"), 0xFF2C2C2E.toInt(), 0xFFEDEDED.toInt()) { useScreen = !useScreen; (row.getChildAt(0) as TextView).text = "Screen: " + (if (useScreen) "on" else "off") }, lp())
    row.addView(chip("Voice", 0xFF2C2C2E.toInt(), 0xFFEDEDED.toInt()) { listen(input) }, lp())
    row.addView(chip("Open Nexa", 0xFF2C2C2E.toInt(), 0xFFEDEDED.toInt()) { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); closePanel() }, lp())
    row.addView(chip("Send", 0xFF7C5CFF.toInt(), Color.WHITE) { send() }, lp())
    row.addView(chip("Close", 0xFF2C2C2E.toInt(), 0xFFEDEDED.toInt()) { closePanel() }, lp())
    col.addView(row)
    val lp = WindowManager.LayoutParams(w, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT)
    lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; lp.y = (24 * d).toInt(); lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
    wm.addView(col, lp); panel = col
  }

  private fun closePanel() { reco?.destroy(); reco = null; panel?.let { try { wm.removeView(it) } catch (e: Exception) { } }; panel = null; reply = null }

  private fun listen(input: EditText) {
    if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) { reply?.text = "Allow the microphone in Nexa, Tools, Assistant, first."; return }
    reco?.destroy(); reco = SpeechRecognizer.createSpeechRecognizer(this)
    reco!!.setRecognitionListener(object : RecognitionListener {
      override fun onResults(b: android.os.Bundle?) { val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull(); if (!t.isNullOrBlank()) { spoken = true; ask(t) } else reply?.text = "I didn't catch that." }
      override fun onError(e: Int) { reply?.text = "I didn't catch that." }
      override fun onReadyForSpeech(p: android.os.Bundle?) { reply?.text = "Listening..." }
      override fun onBeginningOfSpeech() {}; override fun onRmsChanged(r: Float) {}; override fun onBufferReceived(b: ByteArray?) {}; override fun onEndOfSpeech() {}
      override fun onPartialResults(b: android.os.Bundle?) { b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { input.setText(it) } }
      override fun onEvent(t: Int, b: android.os.Bundle?) {}
    })
    reco!!.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
  }

  private fun ask(text: String) {
    val s = Holder.s
    if (s == null) { reply?.text = "Open Nexa once so it can start."; return }
    if (s.busy) { reply?.text = "Nexa is still working on something. Wait a moment."; return }
    val shown = reply
    shown?.text = "Thinking..."
    s.newChat("")
    s.send((if (useScreen && screen.isNotBlank()) "The user is looking at this screen right now. Use it as context:\n<screen>\n" + screen + "\n</screen>\n\n" else "") + text)
    val wasSpoken = spoken; spoken = false
    ui.postDelayed(object : Runnable {
      override fun run() {
        val t = s.current.msgs.lastOrNull()?.takeIf { it.role == "assistant" }?.text.orEmpty().replace(Regex("\\[\\[(file|img):.+?]]"), "").trim()
        reply?.let { v -> if (t.isNotEmpty()) { v.text = t; Linkify.addLinks(v, Linkify.WEB_URLS); v.movementMethod = android.text.method.LinkMovementMethod.getInstance() } else if (s.busy) v.text = (s.activity ?: "Thinking") + "..." }
        if (s.busy) ui.postDelayed(this, 500) else if (wasSpoken && t.isNotEmpty()) speak(t.take(600))
      }
    }, 600)
  }

  private fun speak(t: String) {
    if (tts == null) tts = android.speech.tts.TextToSpeech(this) { st -> if (st == android.speech.tts.TextToSpeech.SUCCESS) tts?.speak(t, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "n") } else tts?.speak(t, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "n")
  }

  override fun onDestroy() {
    closePanel(); bubble?.let { try { wm.removeView(it) } catch (e: Exception) { } }; bubble = null; tts?.shutdown(); super.onDestroy()
  }

  companion object {
    fun start(ctx: Context) { try { androidx.core.content.ContextCompat.startForegroundService(ctx, Intent(ctx, OverlayService::class.java)) } catch (e: Exception) { } }
    fun stop(ctx: Context) { ctx.stopService(Intent(ctx, OverlayService::class.java)) }
  }
}
