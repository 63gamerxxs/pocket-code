package com.nexaai.app

import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService

/**
 * Lets Nexa be chosen as the phone's default digital assistant (Settings, Apps, Default apps, Digital assistant app).
 * Whatever gesture your phone uses for its assistant (hold home, hold power, corner swipe) then opens Nexa.
 */
class NexaAssistService : VoiceInteractionService()

class NexaAssistSessionService : VoiceInteractionSessionService() {
  override fun onNewSession(args: Bundle?): VoiceInteractionSession = NexaSession(this)
}

class NexaSession(private val svc: android.content.Context) : VoiceInteractionSession(svc) {
  override fun onShow(args: Bundle?, showFlags: Int) {
    super.onShow(args, showFlags)
    OverlayService.open(svc, true)
    hide()
  }
}

/** Required by Android for assistant apps; Nexa does its own listening inside the floating panel. */
class NexaRecognitionStub : RecognitionService() {
  override fun onStartListening(i: Intent?, c: Callback?) { try { c?.error(android.speech.SpeechRecognizer.ERROR_CLIENT) } catch (e: Exception) { } }
  override fun onCancel(c: Callback?) {}
  override fun onStopListening(c: Callback?) {}
}
