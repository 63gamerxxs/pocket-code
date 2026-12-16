package com.nexaai.app

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * The short sound Nexa plays when it has finished a reply. It is made in code (two soft notes), so there is no sound file to ship.
 * It uses the notification sound stream, so it follows the phone's volume and stays quiet in silent mode.
 */
object Chime {
  private val pcm: ShortArray by lazy {
    val rate = 22050
    fun note(hz: Double, sec: Double, amp: Double): ShortArray {
      val n = (rate * sec).toInt()
      return ShortArray(n) { i ->
        val t = i.toDouble() / rate
        val env = (1 - exp(-t * 90)) * exp(-t * 7.5)
        (sin(2 * PI * hz * t) * env * amp * Short.MAX_VALUE).toInt().toShort()
      }
    }
    note(659.25, 0.14, 0.30) + note(880.0, 0.34, 0.30)
  }

  fun play() {
    Thread {
      try {
        val data = pcm
        val track = AudioTrack.Builder()
          .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
          .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(22050).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
          .setBufferSizeInBytes(data.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
        track.write(data, 0, data.size)
        track.setNotificationMarkerPosition(data.size - 1)
        track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
          override fun onMarkerReached(t: AudioTrack) { try { t.release() } catch (_: Exception) {} }
          override fun onPeriodicNotification(t: AudioTrack) {}
        })
        track.play()
      } catch (_: Exception) {}
    }.start()
  }
}
