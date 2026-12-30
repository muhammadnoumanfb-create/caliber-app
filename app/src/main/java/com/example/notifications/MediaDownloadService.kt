package com.example.notifications

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.tools.MediaEngineProvider
import com.example.tools.MediaLinkEngine
import com.example.tools.YoutubeDlMediaEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DownloadServiceState(
    val isDownloading: Boolean = false,
    val title: String = "",
    val url: String = "",
    val progressFraction: Float = 0f,
    val statusText: String? = null,
    val isError: Boolean = false,
    val completedFileName: String? = null
)

/**
 * Foreground service keeping media downloads alive in the background with a live
 * progress bar, Cancel action, and completion/error push notification.
 */
class MediaDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        CaliberNotificationHelper.ensureChannel(this)
        if (MediaEngineProvider.overrideFactory == null) {
            MediaEngineProvider.overrideFactory = { ctx -> YoutubeDlMediaEngine(ctx) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                activeJob?.cancel()
                activeJob = null
                _state.value = _state.value.copy(
                    isDownloading = false,
                    statusText = "Download cancelled.",
                    isError = false
                )
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val url = intent.getStringExtra(EXTRA_URL).orEmpty().trim()
                if (url.isBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "Caliber Download"
                val audioOnly = intent.getBooleanExtra(EXTRA_AUDIO_ONLY, false)
                val quality = intent.getStringExtra(EXTRA_QUALITY) ?: "best"

                // Start foreground immediately to satisfy Android 8+/12+ foreground timing rules
                startForegroundProgress(title, "Starting download...", 0)

                activeJob?.cancel()
                _state.value = DownloadServiceState(
                    isDownloading = true,
                    title = title,
                    url = url,
                    progressFraction = 0f,
                    statusText = "Starting download...",
                    isError = false
                )

                activeJob = serviceScope.launch {
                    val engine = MediaEngineProvider.get(applicationContext)
                    var lastNotifyTime = 0L
                    var lastPct = -1

                    val onProgressUpdate: (Float, String) -> Unit = { frac, status ->
                        val clamped = frac.coerceIn(0f, 1f)
                        val pct = (clamped * 100f).toInt().coerceIn(0, 100)
                        _state.value = _state.value.copy(
                            isDownloading = true,
                            progressFraction = clamped,
                            statusText = status,
                            isError = false
                        )
                        val now = System.currentTimeMillis()
                        if (pct != lastPct && (now - lastNotifyTime >= 400L || pct == 100 || pct == 0)) {
                            lastNotifyTime = now
                            lastPct = pct
                            updateProgressNotification(title, status, pct)
                        }
                    }

                    val result = try {
                        if (engine is YoutubeDlMediaEngine) {
                            engine.downloadWithStatus(url, audioOnly, quality, onProgressUpdate)
                        } else {
                            engine.download(url, audioOnly, quality) { frac ->
                                onProgressUpdate(frac, "Downloading · ${(frac * 100f).toInt()}%")
                            }
                        }
                    } catch (e: CancellationException) {
                        _state.value = _state.value.copy(
                            isDownloading = false,
                            statusText = "Download cancelled.",
                            isError = false
                        )
                        stopForegroundCompat()
                        stopSelf()
                        return@launch
                    }

                    result.fold(
                        onSuccess = { file ->
                            val sizeLabel = if (file.length() > 0L) " (${MediaLinkEngine.formatBytes(file.length())})" else ""
                            val folder = if (audioOnly) "Music/Caliber" else "Movies/Caliber"
                            val doneMsg = "Saved ${file.name}$sizeLabel to $folder!"
                            _state.value = DownloadServiceState(
                                isDownloading = false,
                                title = title,
                                url = url,
                                progressFraction = 1f,
                                statusText = doneMsg,
                                isError = false,
                                completedFileName = file.name
                            )
                            stopForegroundCompat()
                            showResultNotification(
                                title = "Download complete",
                                body = "${file.name}$sizeLabel saved to $folder"
                            )
                        },
                        onFailure = { err ->
                            val msg = if (err is CancellationException) {
                                "Download cancelled."
                            } else {
                                err.localizedMessage ?: "Download failed."
                            }
                            _state.value = DownloadServiceState(
                                isDownloading = false,
                                title = title,
                                url = url,
                                progressFraction = 0f,
                                statusText = msg,
                                isError = err !is CancellationException
                            )
                            stopForegroundCompat()
                            if (err !is CancellationException) {
                                showResultNotification(
                                    title = "Download failed",
                                    body = msg
                                )
                            }
                        }
                    )
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        activeJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundProgress(title: String, text: String, progressPct: Int) {
        val notification = buildProgressNotification(title, text, progressPct)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                PROGRESS_NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(PROGRESS_NOTIF_ID, notification)
        }
    }

    private fun updateProgressNotification(title: String, text: String, progressPct: Int) {
        if (!CaliberNotificationHelper.hasNotificationPermission(this)) return
        val notification = buildProgressNotification(title, text, progressPct)
        runCatching {
            NotificationManagerCompat.from(this).notify(PROGRESS_NOTIF_ID, notification)
        }
    }

    private fun buildProgressNotification(title: String, text: String, progressPct: Int) =
        NotificationCompat.Builder(this, CaliberNotificationHelper.DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, progressPct.coerceIn(0, 100), progressPct <= 0)
            .setContentIntent(openAppPendingIntent())
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Cancel",
                cancelPendingIntent()
            )
            .build()

    private fun showResultNotification(title: String, body: String) {
        if (!CaliberNotificationHelper.hasNotificationPermission(this)) return
        val notification = NotificationCompat.Builder(this, CaliberNotificationHelper.DOWNLOAD_DONE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openAppPendingIntent())
            .build()
        runCatching {
            NotificationManagerCompat.from(this).notify(
                DONE_NOTIF_ID_BASE + ((System.currentTimeMillis() % 500).toInt()),
                notification
            )
        }
    }

    private fun openAppPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelPendingIntent(): PendingIntent {
        val intent = Intent(this, MediaDownloadService::class.java).apply {
            action = ACTION_CANCEL
        }
        return PendingIntent.getService(
            this,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    companion object {
        private const val ACTION_START = "com.example.action.MEDIA_DOWNLOAD_START"
        private const val ACTION_CANCEL = "com.example.action.MEDIA_DOWNLOAD_CANCEL"
        private const val EXTRA_URL = "extra_url"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_AUDIO_ONLY = "extra_audio_only"
        private const val EXTRA_QUALITY = "extra_quality"
        private const val PROGRESS_NOTIF_ID = 8401
        private const val DONE_NOTIF_ID_BASE = 8500

        private val _state = MutableStateFlow(DownloadServiceState())
        val state: StateFlow<DownloadServiceState> = _state.asStateFlow()

        fun start(
            context: Context,
            url: String,
            title: String,
            audioOnly: Boolean,
            quality: String
        ) {
            val intent = Intent(context.applicationContext, MediaDownloadService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_AUDIO_ONLY, audioOnly)
                putExtra(EXTRA_QUALITY, quality)
            }
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }

        fun cancel(context: Context) {
            val intent = Intent(context.applicationContext, MediaDownloadService::class.java).apply {
                action = ACTION_CANCEL
            }
            runCatching { context.applicationContext.startService(intent) }
        }
    }
}
