package com.example.notifications

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.QuickShareDownloadActivity
import com.example.R

/**
 * Home screen 4x1 widget providing 1-tap Clipboard Download & Caliber launch.
 */
class CaliberWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.caliber_widget_layout)

            val dlIntent = Intent(context, QuickShareDownloadActivity::class.java).apply {
                putExtra(QuickShareDownloadActivity.EXTRA_FROM_TILE, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val dlPi = PendingIntent.getActivity(
                context,
                91,
                dlIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_download_btn, dlPi)

            val frameIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("open_tool_id", "video_frame_grabber")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val framePi = PendingIntent.getActivity(
                context,
                92,
                frameIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_frame_btn, framePi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
