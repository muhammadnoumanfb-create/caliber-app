package com.example.notifications

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.BuildConfig
import com.example.R
import com.example.tools.checkGitHubUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Checks GitHub Releases silently at most once per 24 hours on launch.
 * Posts a single notification per new release tag that opens GitHub directly.
 */
object AppUpdateNotifier {
    private const val PREFS = "caliber_app_update_prefs"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"
    private const val KEY_LAST_NOTIFIED_TAG = "last_notified_tag"
    private const val CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
    private const val NOTIF_ID = 8899

    suspend fun maybeNotifyNewRelease(context: Context) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val sp = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val last = sp.getLong(KEY_LAST_CHECK_MS, 0L)
        if (last > 0L && (now - last) < CHECK_INTERVAL_MS) return@withContext
        sp.edit().putLong(KEY_LAST_CHECK_MS, now).apply()

        if (!CaliberNotificationHelper.hasNotificationPermission(appCtx)) return@withContext
        val info = checkGitHubUpdate(BuildConfig.VERSION_NAME).getOrNull() ?: return@withContext
        if (!info.updateAvailable || !info.url.contains("/releases/")) return@withContext
        val lastTag = sp.getString(KEY_LAST_NOTIFIED_TAG, "") ?: ""
        if (info.title == lastTag) return@withContext
        sp.edit().putString(KEY_LAST_NOTIFIED_TAG, info.title).apply()

        CaliberNotificationHelper.ensureChannel(appCtx)
        val openIntent = Intent(Intent.ACTION_VIEW, Uri.parse(info.url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val pi = PendingIntent.getActivity(
            appCtx,
            NOTIF_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(appCtx, CaliberNotificationHelper.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Caliber Update Available")
            .setContentText("${info.title} — tap to download from GitHub.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching { NotificationManagerCompat.from(appCtx).notify(NOTIF_ID, notif) }
    }
}
