package com.nexaai.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews

/** Opens Nexa with a new chat and the keyboard ready. It starts nothing in the background and reads nothing. */
object QuickTile {
  const val ACTION = "com.nexaai.app.QUICK"
  fun intent(ctx: Context): Intent = Intent(ctx, MainActivity::class.java).setAction(ACTION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
}

/** Quick Settings tile: pull down the shade, tap Ask Nexa. */
class NexaTile : TileService() {
  override fun onStartListening() { qsTile?.let { it.state = Tile.STATE_INACTIVE; it.updateTile() } }
  @Suppress("DEPRECATION")
  override fun onClick() {
    val i = QuickTile.intent(this)
    if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    else startActivityAndCollapse(i)
  }
}

/** Home screen widget: one tap opens a new chat. */
class NexaWidget : AppWidgetProvider() {
  override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
    val pi = PendingIntent.getActivity(ctx, 1, QuickTile.intent(ctx), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    ids.forEach { id -> val v = RemoteViews(ctx.packageName, R.layout.widget_ask); v.setOnClickPendingIntent(R.id.widget_root, pi); mgr.updateAppWidget(id, v) }
  }
}
