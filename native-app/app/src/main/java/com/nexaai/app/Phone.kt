package com.nexaai.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONObject

/** Things a phone assistant does: alarms, timers, opening apps, calls, messages, directions, settings, media. */
object Phone {
  private fun go(ctx: Context, i: Intent): Boolean = try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (e: Exception) { false }

  fun run(ctx: Context, a: JSONObject): String = try {
    when (val act = a.optString("action")) {
      "info" -> {
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
        "Now: " + java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.FULL, java.text.DateFormat.LONG).format(java.util.Date()) + ", time zone " + java.util.TimeZone.getDefault().id + ". Battery " + bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) + "%."
      }
      "alarm" -> if (go(ctx, Intent(android.provider.AlarmClock.ACTION_SET_ALARM).putExtra(android.provider.AlarmClock.EXTRA_HOUR, a.optInt("hour")).putExtra(android.provider.AlarmClock.EXTRA_MINUTES, a.optInt("minute")).putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, a.optString("label")).putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, true))) "Alarm set for %02d:%02d.".format(a.optInt("hour"), a.optInt("minute")) else "No clock app could set the alarm."
      "timer" -> if (go(ctx, Intent(android.provider.AlarmClock.ACTION_SET_TIMER).putExtra(android.provider.AlarmClock.EXTRA_LENGTH, a.optInt("seconds")).putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, a.optString("label")).putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, true))) "Timer started for ${a.optInt("seconds")} seconds." else "No clock app could start the timer."
      "open_app" -> {
        val q = a.optString("name").lowercase().trim()
        val pm = ctx.packageManager
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        val hit = apps.firstOrNull { it.loadLabel(pm).toString().lowercase() == q } ?: apps.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(q) }
        if (hit == null) "No app called \"$q\" is installed." else { val i = pm.getLaunchIntentForPackage(hit.activityInfo.packageName); if (i != null && go(ctx, i)) "Opened ${hit.loadLabel(pm)}." else "Couldn't open it." }
      }
      "dial" -> if (go(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(a.optString("number")))))) "The dialer is open with that number. Press call to place it." else "Couldn't open the dialer."
      "sms" -> if (go(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(a.optString("number")))).putExtra("sms_body", a.optString("text")))) "A message to that number is drafted. Press send to send it." else "Couldn't open messages."
      "navigate" -> if (go(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(a.optString("query")))))) "Opened maps for ${a.optString("query")}." else "No maps app found."
      "open_url" -> { val u = a.optString("url"); Safety.privateBlock(u)?.let { return "Blocked: $it" }; Safety.publicOnlyLink(u)?.let { return "Blocked: $it" }; val st = Holder.s ?: return "Couldn't ask the person."; android.os.Handler(android.os.Looper.getMainLooper()).post { st.askLink(u) }; "Asked the person to confirm opening the link. It opens only if they agree." }
      "search" -> if (go(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(a.optString("query")))))) "Opened a search." else "Couldn't open the browser."
      "camera" -> if (go(ctx, Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE))) "Camera opened." else "No camera app found."
      "event" -> {
        val start = try { java.time.Instant.parse(a.optString("start")).toEpochMilli() } catch (e: Exception) { try { java.time.LocalDateTime.parse(a.optString("start")).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() } catch (e2: Exception) { System.currentTimeMillis() } }
        if (go(ctx, Intent(Intent.ACTION_INSERT, android.provider.CalendarContract.Events.CONTENT_URI).putExtra(android.provider.CalendarContract.Events.TITLE, a.optString("title")).putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, start).putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, start + 3600_000))) "The calendar is open with that event. Press save to keep it." else "No calendar app found."
      }
      "flashlight" -> { val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager; val id = cm.cameraIdList.first { cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }; cm.setTorchMode(id, a.optBoolean("on", true)); "Flashlight " + (if (a.optBoolean("on", true)) "on." else "off.") }
      "volume" -> {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        val max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
        val v = a.optString("level").lowercase()
        val target = when { v == "up" -> (am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) + 1).coerceAtMost(max); v == "down" -> (am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) - 1).coerceAtLeast(0); v == "mute" -> 0; else -> (v.toIntOrNull() ?: 50).coerceIn(0, 100) * max / 100 }
        am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, target, 0); "Media volume set to ${target * 100 / max}%."
      }
      "media" -> {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        val k = when (a.optString("what")) { "pause", "play" -> android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE; "next" -> android.view.KeyEvent.KEYCODE_MEDIA_NEXT; "previous" -> android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS; else -> return "Unknown media command." }
        am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, k)); am.dispatchMediaKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, k)); "Sent ${a.optString("what")} to the media player."
      }
      "settings" -> {
        val act2 = when (a.optString("page")) { "wifi" -> android.provider.Settings.ACTION_WIFI_SETTINGS; "bluetooth" -> android.provider.Settings.ACTION_BLUETOOTH_SETTINGS; "display" -> android.provider.Settings.ACTION_DISPLAY_SETTINGS; "sound" -> android.provider.Settings.ACTION_SOUND_SETTINGS; "battery" -> android.provider.Settings.ACTION_BATTERY_SAVER_SETTINGS; "airplane" -> android.provider.Settings.ACTION_AIRPLANE_MODE_SETTINGS; "location" -> android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS; else -> android.provider.Settings.ACTION_SETTINGS }
        if (go(ctx, Intent(act2))) "Opened ${a.optString("page", "settings")} settings." else "Couldn't open settings."
      }
      else -> "Unknown phone action: $act"
    }
  } catch (e: Exception) { "Phone action failed: ${e.message}" }
}
