package com.nexaai.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat

/** Keeps the process alive while Nexa is working, so a reply finishes even when you leave the app. */
class KeepAlive : Service() {
  override fun onBind(i: Intent?): IBinder? = null
  override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (android.os.Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("working", "Working in the background", NotificationManager.IMPORTANCE_LOW))
    val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
    val n: Notification = NotificationCompat.Builder(this, "working").setSmallIcon(android.R.drawable.stat_notify_sync).setContentTitle("Nexa is working").setContentText("Finishing your request in the background").setOngoing(true).setContentIntent(open).build()
    if (android.os.Build.VERSION.SDK_INT >= 29) startForeground(8, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(8, n)
    return START_NOT_STICKY
  }
  companion object {
    fun start(ctx: Context) { try { androidx.core.content.ContextCompat.startForegroundService(ctx, Intent(ctx, KeepAlive::class.java)) } catch (e: Exception) { } }
    fun stop(ctx: Context) { try { ctx.stopService(Intent(ctx, KeepAlive::class.java)) } catch (e: Exception) { } }
  }
}
