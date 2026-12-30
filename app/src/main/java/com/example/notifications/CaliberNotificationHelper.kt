package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.util.Calendar

object CaliberNotificationHelper {
    const val CHANNEL_ID = "caliber_daily_reminders"
    const val DOWNLOAD_CHANNEL_ID = "caliber_media_downloads"
    const val DOWNLOAD_DONE_CHANNEL_ID = "caliber_media_downloads_done"
    private const val PREFS_NAME = "caliber_reminder_prefs"
    private const val KEY_ENABLED = "reminder_enabled"
    private const val KEY_HOUR = "reminder_hour"
    private const val KEY_MINUTE = "reminder_minute"
    private const val KEY_TITLE = "reminder_title"
    private const val KEY_BODY = "reminder_body"
    private const val ALARM_REQ_CODE = 4102
    private const val NOTIF_ID_BASE = 7200

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val reminderChannel = NotificationChannel(
                CHANNEL_ID,
                "Caliber Daily Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Offline daily challenges, focus breaks, and custom reminders from Caliber."
            }
            val downloadProgressChannel = NotificationChannel(
                DOWNLOAD_CHANNEL_ID,
                "Active Media Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows live download progress so downloads keep running in the background."
                setShowBadge(false)
            }
            val downloadDoneChannel = NotificationChannel(
                DOWNLOAD_DONE_CHANNEL_ID,
                "Completed & Failed Downloads",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when media downloads finish or fail."
            }
            nm.createNotificationChannel(reminderChannel)
            nm.createNotificationChannel(downloadProgressChannel)
            nm.createNotificationChannel(downloadDoneChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showNotification(
        context: Context,
        title: String,
        body: String,
        notificationId: Int = NOTIF_ID_BASE + ((System.currentTimeMillis() % 1000).toInt())
    ): Boolean {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return false
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }

    data class ReminderConfig(
        val enabled: Boolean = false,
        val hour: Int = 9,
        val minute: Int = 0,
        val title: String = "Caliber Daily Challenge",
        val body: String = "Take 2 minutes for today's mini challenge or focus sprint!"
    )

    fun loadConfig(context: Context): ReminderConfig {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ReminderConfig(
            enabled = sp.getBoolean(KEY_ENABLED, false),
            hour = sp.getInt(KEY_HOUR, 9).coerceIn(0, 23),
            minute = sp.getInt(KEY_MINUTE, 0).coerceIn(0, 59),
            title = sp.getString(KEY_TITLE, "Caliber Daily Challenge") ?: "Caliber Daily Challenge",
            body = sp.getString(KEY_BODY, "Take 2 minutes for today's mini challenge or focus sprint!")
                ?: "Take 2 minutes for today's mini challenge or focus sprint!"
        )
    }

    fun saveAndSchedule(context: Context, config: ReminderConfig) {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sp.edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putInt(KEY_HOUR, config.hour.coerceIn(0, 23))
            .putInt(KEY_MINUTE, config.minute.coerceIn(0, 59))
            .putString(KEY_TITLE, config.title)
            .putString(KEY_BODY, config.body)
            .apply()

        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, DailyReminderReceiver::class.java).apply {
            putExtra(KEY_TITLE, config.title)
            putExtra(KEY_BODY, config.body)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            ALARM_REQ_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (!config.enabled) {
            am.cancel(pi)
            return
        }

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, config.hour.coerceIn(0, 23))
            set(Calendar.MINUTE, config.minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        // Play-policy friendly: inexact repeating alarm requires NO SCHEDULE_EXACT_ALARM permission
        am.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            cal.timeInMillis,
            AlarmManager.INTERVAL_DAY,
            pi
        )
    }
}

class DailyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val cfg = CaliberNotificationHelper.loadConfig(context)
        val title = intent.getStringExtra("reminder_title") ?: cfg.title
        val body = intent.getStringExtra("reminder_body") ?: cfg.body
        CaliberNotificationHelper.showNotification(context, title, body, notificationId = 7201)
    }
}
