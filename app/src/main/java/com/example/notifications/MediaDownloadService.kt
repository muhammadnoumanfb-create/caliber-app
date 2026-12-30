package com.example.notifications

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AppDatabase
import com.example.data.DownloadRecordEntity
import com.example.tools.MediaDownloadOptions
import com.example.tools.MediaEngineProvider
import com.example.tools.MediaLinkEngine
import com.example.tools.YoutubeDlMediaEngine
import com.example.tools.stableJobKey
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
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

data class DownloadServiceState(
    val isDownloading: Boolean = false,
    val activeRecordId: Long = -1L,
    val title: String = "",
    val url: String = "",
    val progressFraction: Float = 0f,
    val statusText: String? = null,
    val isError: Boolean = false,
    val queueRemaining: Int = 0,
    val completedFileName: String? = null
)

private data class QueuedJob(
    val recordId: Long,
    val url: String,
    val title: String,
    val thumbnailUrl: String?,
    val options: MediaDownloadOptions,
    val jobKey: String
)

/**
 * Foreground service with sequential download queue, Pause/Resume (.part preservation),
 * thumbnail large icons, live speed/ETA progress, and Open/Share completion notifications.
 */
class MediaDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = ConcurrentLinkedQueue<QueuedJob>()
    private val thumbCache = ConcurrentHashMap<String, Bitmap>()
    private val db by lazy { AppDatabase.getInstance(applicationContext) }
    private val downloadDao by lazy { db.downloadDao() }

    @Volatile private var activeJob: Job? = null
    @Volatile private var currentJobInfo: QueuedJob? = null
    @Volatile private var pauseRequested = false
    @Volatile private var cancelRequested = false

    override fun onCreate() {
        super.onCreate()
        CaliberNotificationHelper.ensureChannel(this)
        if (MediaEngineProvider.overrideFactory == null) {
            MediaEngineProvider.overrideFactory = { ctx -> YoutubeDlMediaEngine(ctx) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                val cur = currentJobInfo
                if (cur != null) {
                    pauseRequested = true
                    cancelRequested = false
                    activeJob?.cancel()
                }
                return START_NOT_STICKY
            }

            ACTION_CANCEL -> {
                val cur = currentJobInfo
                if (cur != null) {
                    cancelRequested = true
                    pauseRequested = false
                    activeJob?.cancel()
                } else {
                    stopForegroundCompat()
                    stopSelf()
                }
                return START_NOT_STICKY
            }

            ACTION_RESUME -> {
                val recordId = intent.getLongExtra(EXTRA_RECORD_ID, -1L)
                if (recordId <= 0L) return START_NOT_STICKY
                startForegroundProgress("Resuming download...", "Preparing...", 0, null)
                serviceScope.launch {
                    val rec = downloadDao.getById(recordId) ?: run {
                        if (activeJob == null && queue.isEmpty()) {
                            stopForegroundCompat()
                            stopSelf()
                        }
                        return@launch
                    }
                    val opts = MediaDownloadOptions(
                        audioOnly = rec.audioOnly,
                        quality = rec.quality,
                        h264Compatible = rec.h264Compatible,
                        isPlaylist = rec.isPlaylist,
                        clipStart = rec.clipStart,
                        clipEnd = rec.clipEnd,
                        embedSubs = rec.embedSubs,
                        skipSponsors = rec.skipSponsors,
                        continuePartial = true
                    )
                    val jobKey = rec.jobKey.ifBlank { stableJobKey(rec.url, opts) }
                    downloadDao.updateProgress(rec.id, "QUEUED", rec.progress, null)
                    queue.add(
                        QueuedJob(
                            recordId = rec.id,
                            url = rec.url,
                            title = rec.title,
                            thumbnailUrl = rec.thumbnailUrl,
                            options = opts,
                            jobKey = jobKey
                        )
                    )
                    updateQueueCountState()
                    processNextIfIdle()
                }
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val url = intent.getStringExtra(EXTRA_URL).orEmpty().trim()
                if (url.isBlank()) {
                    if (activeJob == null && queue.isEmpty()) stopSelf()
                    return START_NOT_STICKY
                }
                val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "Caliber Download"
                val thumbUrl = intent.getStringExtra(EXTRA_THUMB_URL)?.takeIf { it.isNotBlank() }
                val opts = MediaDownloadOptions(
                    audioOnly = intent.getBooleanExtra(EXTRA_AUDIO_ONLY, false),
                    quality = intent.getStringExtra(EXTRA_QUALITY) ?: "best",
                    h264Compatible = intent.getBooleanExtra(EXTRA_H264, false),
                    isPlaylist = intent.getBooleanExtra(EXTRA_PLAYLIST, false),
                    clipStart = intent.getStringExtra(EXTRA_CLIP_START).orEmpty(),
                    clipEnd = intent.getStringExtra(EXTRA_CLIP_END).orEmpty(),
                    embedSubs = intent.getBooleanExtra(EXTRA_EMBED_SUBS, false),
                    skipSponsors = intent.getBooleanExtra(EXTRA_SKIP_SPONSORS, false),
                    continuePartial = intent.getBooleanExtra(EXTRA_CONTINUE, false)
                )
                val jobKey = stableJobKey(url, opts)

                // Immediately satisfy Android foreground timing rule
                if (activeJob == null) {
                    startForegroundProgress(title, "Starting download...", 0, null)
                }

                serviceScope.launch {
                    val recordId = downloadDao.insert(
                        DownloadRecordEntity(
                            url = url,
                            title = title,
                            thumbnailUrl = thumbUrl,
                            audioOnly = opts.audioOnly,
                            quality = opts.quality,
                            h264Compatible = opts.h264Compatible,
                            isPlaylist = opts.isPlaylist,
                            clipStart = opts.clipStart,
                            clipEnd = opts.clipEnd,
                            embedSubs = opts.embedSubs,
                            skipSponsors = opts.skipSponsors,
                            status = "QUEUED",
                            jobKey = jobKey
                        )
                    )
                    queue.add(
                        QueuedJob(
                            recordId = recordId,
                            url = url,
                            title = title,
                            thumbnailUrl = thumbUrl,
                            options = opts,
                            jobKey = jobKey
                        )
                    )
                    updateQueueCountState()
                    processNextIfIdle()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun processNextIfIdle() {
        synchronized(this) {
            if (activeJob?.isActive == true) return
            val next = queue.poll()
            if (next == null) {
                currentJobInfo = null
                stopForegroundCompat()
                stopSelf()
                return
            }
            pauseRequested = false
            cancelRequested = false
            currentJobInfo = next
            activeJob = serviceScope.launch {
                runJob(next)
                synchronized(this@MediaDownloadService) {
                    activeJob = null
                    currentJobInfo = null
                }
                processNextIfIdle()
            }
        }
    }

    private suspend fun runJob(job: QueuedJob) {
        val thumbBitmap = job.thumbnailUrl?.let { fetchThumbnail(it) }
        val qLeft = queue.size
        val queuePrefix = if (qLeft > 0) "(+${qLeft} queued) " else ""

        downloadDao.updateProgress(job.recordId, "DOWNLOADING", 0f, null)
        _state.value = DownloadServiceState(
            isDownloading = true,
            activeRecordId = job.recordId,
            title = job.title,
            url = job.url,
            progressFraction = 0f,
            statusText = "${queuePrefix}Starting download...",
            isError = false,
            queueRemaining = qLeft
        )
        updateProgressNotification(job.title, "${queuePrefix}Starting download...", 0, thumbBitmap)

        val engine = MediaEngineProvider.get(applicationContext)
        var lastNotifyTime = 0L
        var lastDbUpdateTime = 0L
        var lastPct = -1

        val onProgress: (Float, String) -> Unit = { frac, status ->
            val clamped = frac.coerceIn(0f, 1f)
            val pct = (clamped * 100f).toInt().coerceIn(0, 100)
            val rem = queue.size
            val text = if (rem > 0) "(+$rem queued) $status" else status
            _state.value = _state.value.copy(
                isDownloading = true,
                activeRecordId = job.recordId,
                progressFraction = clamped,
                statusText = text,
                isError = false,
                queueRemaining = rem
            )
            val now = System.currentTimeMillis()
            if (pct != lastPct && (now - lastNotifyTime >= 400L || pct == 100 || pct == 0)) {
                lastNotifyTime = now
                lastPct = pct
                updateProgressNotification(job.title, text, pct, thumbBitmap)
            }
            if (now - lastDbUpdateTime >= 1500L) {
                lastDbUpdateTime = now
                serviceScope.launch {
                    downloadDao.updateProgress(job.recordId, "DOWNLOADING", clamped, null)
                }
            }
        }

        val result = try {
            if (engine is YoutubeDlMediaEngine) {
                engine.downloadWithOptions(job.url, job.options, job.jobKey, onProgress)
            } else {
                engine.download(job.url, job.options.audioOnly, job.options.quality) { frac ->
                    onProgress(frac, "${(frac * 100f).toInt()}%")
                }.map { f ->
                    com.example.tools.PublishedMedia(
                        file = f,
                        contentUri = null,
                        sizeBytes = f.length(),
                        folderLabel = if (job.options.audioOnly) "Music/Caliber" else "Movies/Caliber"
                    )
                }
            }
        } catch (e: CancellationException) {
            if (pauseRequested) {
                val p = _state.value.progressFraction
                downloadDao.updateProgress(job.recordId, "PAUSED", p, null)
                _state.value = DownloadServiceState(
                    isDownloading = false,
                    activeRecordId = job.recordId,
                    title = job.title,
                    url = job.url,
                    progressFraction = p,
                    statusText = "Paused (${(p * 100).toInt()}%). Tap Resume to continue.",
                    isError = false,
                    queueRemaining = queue.size
                )
                showPausedNotification(job, p, thumbBitmap)
            } else {
                YoutubeDlMediaEngine.deleteTempJobDir(applicationContext, job.jobKey)
                downloadDao.updateProgress(job.recordId, "CANCELLED", 0f, null)
                _state.value = DownloadServiceState(
                    isDownloading = false,
                    activeRecordId = job.recordId,
                    title = job.title,
                    url = job.url,
                    progressFraction = 0f,
                    statusText = "Download cancelled.",
                    isError = false,
                    queueRemaining = queue.size
                )
            }
            return
        }

        result.fold(
            onSuccess = { media ->
                val sizeLabel = if (media.sizeBytes > 0L) " (${MediaLinkEngine.formatBytes(media.sizeBytes)})" else ""
                val displayName = if (media.itemCount > 1) "${media.itemCount} items saved" else media.file.name
                val doneMsg = "Saved $displayName$sizeLabel to ${media.folderLabel}!"
                downloadDao.markFinished(
                    id = job.recordId,
                    title = if (job.title == "Caliber Download" && media.itemCount == 1) media.file.nameWithoutExtension else job.title,
                    fileName = media.file.name,
                    uri = media.contentUri,
                    sizeBytes = media.sizeBytes,
                    status = "COMPLETED",
                    progress = 1f,
                    errorMessage = null,
                    completedAt = System.currentTimeMillis()
                )
                _state.value = DownloadServiceState(
                    isDownloading = queue.isNotEmpty(),
                    activeRecordId = -1L,
                    title = job.title,
                    url = job.url,
                    progressFraction = 1f,
                    statusText = doneMsg,
                    isError = false,
                    queueRemaining = queue.size,
                    completedFileName = media.file.name
                )
                val mime = if (job.options.audioOnly) "audio/*" else "video/*"
                showResultNotification(
                    title = "Download complete",
                    body = "$displayName$sizeLabel saved to ${media.folderLabel}",
                    thumbBitmap = thumbBitmap,
                    contentUri = media.contentUri,
                    mimeType = mime
                )
            },
            onFailure = { err ->
                val msg = err.localizedMessage ?: "Download failed."
                downloadDao.markFinished(
                    id = job.recordId,
                    title = job.title,
                    fileName = null,
                    uri = null,
                    sizeBytes = 0L,
                    status = "FAILED",
                    progress = _state.value.progressFraction,
                    errorMessage = msg,
                    completedAt = System.currentTimeMillis()
                )
                _state.value = DownloadServiceState(
                    isDownloading = queue.isNotEmpty(),
                    activeRecordId = -1L,
                    title = job.title,
                    url = job.url,
                    progressFraction = 0f,
                    statusText = msg,
                    isError = true,
                    queueRemaining = queue.size
                )
                showResultNotification(
                    title = "Download failed",
                    body = msg,
                    thumbBitmap = thumbBitmap,
                    contentUri = null,
                    mimeType = null
                )
            }
        )
    }

    private fun updateQueueCountState() {
        _state.value = _state.value.copy(queueRemaining = queue.size)
    }

    private fun fetchThumbnail(urlString: String): Bitmap? {
        thumbCache[urlString]?.let { return it }
        return runCatching {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3000
                instanceFollowRedirects = true
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val raw = conn.inputStream.use { BitmapFactory.decodeStream(it) } ?: return@runCatching null
                val scaled = Bitmap.createScaledBitmap(raw, 192, 192, true)
                thumbCache[urlString] = scaled
                scaled
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        activeJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundProgress(title: String, text: String, progressPct: Int, largeIcon: Bitmap?) {
        val notification = buildProgressNotification(title, text, progressPct, largeIcon)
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

    private fun updateProgressNotification(title: String, text: String, progressPct: Int, largeIcon: Bitmap?) {
        if (!CaliberNotificationHelper.hasNotificationPermission(this)) return
        runCatching {
            NotificationManagerCompat.from(this).notify(
                PROGRESS_NOTIF_ID,
                buildProgressNotification(title, text, progressPct, largeIcon)
            )
        }
    }

    private fun buildProgressNotification(title: String, text: String, progressPct: Int, largeIcon: Bitmap?) =
        NotificationCompat.Builder(this, CaliberNotificationHelper.DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setLargeIcon(largeIcon)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, progressPct.coerceIn(0, 100), progressPct <= 0)
            .setContentIntent(openAppPendingIntent())
            .addAction(
                android.R.drawable.ic_media_pause,
                "Pause",
                serviceActionPendingIntent(ACTION_PAUSE, 2)
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Cancel",
                serviceActionPendingIntent(ACTION_CANCEL, 1)
            )
            .build()

    private fun showPausedNotification(job: QueuedJob, progress: Float, largeIcon: Bitmap?) {
        if (!CaliberNotificationHelper.hasNotificationPermission(this)) return
        val resumeIntent = Intent(this, MediaDownloadService::class.java).apply {
            action = ACTION_RESUME
            putExtra(EXTRA_RECORD_ID, job.recordId)
        }
        val resumePi = PendingIntent.getService(
            this,
            (job.recordId % 1000).toInt() + 100,
            resumeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CaliberNotificationHelper.DOWNLOAD_DONE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setLargeIcon(largeIcon)
            .setContentTitle("Paused: ${job.title}")
            .setContentText("${(progress * 100).toInt()}% downloaded — tap Resume to continue.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openAppPendingIntent())
            .addAction(android.R.drawable.ic_media_play, "Resume", resumePi)
            .build()
        runCatching {
            NotificationManagerCompat.from(this).notify(
                DONE_NOTIF_ID_BASE + ((job.recordId % 400).toInt()),
                notification
            )
        }
    }

    private fun showResultNotification(
        title: String,
        body: String,
        thumbBitmap: Bitmap?,
        contentUri: String?,
        mimeType: String?
    ) {
        if (!CaliberNotificationHelper.hasNotificationPermission(this)) return
        val builder = NotificationCompat.Builder(this, CaliberNotificationHelper.DOWNLOAD_DONE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setLargeIcon(thumbBitmap)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openAppPendingIntent())

        if (!contentUri.isNullOrBlank() && !mimeType.isNullOrBlank()) {
            val uri = Uri.parse(contentUri)
            val openIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val openPi = PendingIntent.getActivity(
                this,
                ((System.currentTimeMillis() % 10000).toInt()) + 200,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val shareIntent = Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },
                "Share media"
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val sharePi = PendingIntent.getActivity(
                this,
                ((System.currentTimeMillis() % 10000).toInt()) + 300,
                shareIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.ic_media_play, "Open", openPi)
            builder.addAction(android.R.drawable.ic_menu_share, "Share", sharePi)
        }

        runCatching {
            NotificationManagerCompat.from(this).notify(
                DONE_NOTIF_ID_BASE + ((System.currentTimeMillis() % 500).toInt()),
                builder.build()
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

    private fun serviceActionPendingIntent(actionName: String, reqCode: Int): PendingIntent {
        val intent = Intent(this, MediaDownloadService::class.java).apply { action = actionName }
        return PendingIntent.getService(
            this,
            reqCode,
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
        private const val ACTION_PAUSE = "com.example.action.MEDIA_DOWNLOAD_PAUSE"
        private const val ACTION_RESUME = "com.example.action.MEDIA_DOWNLOAD_RESUME"
        private const val ACTION_CANCEL = "com.example.action.MEDIA_DOWNLOAD_CANCEL"

        private const val EXTRA_URL = "extra_url"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_THUMB_URL = "extra_thumb_url"
        private const val EXTRA_RECORD_ID = "extra_record_id"
        private const val EXTRA_AUDIO_ONLY = "extra_audio_only"
        private const val EXTRA_QUALITY = "extra_quality"
        private const val EXTRA_H264 = "extra_h264"
        private const val EXTRA_PLAYLIST = "extra_playlist"
        private const val EXTRA_CLIP_START = "extra_clip_start"
        private const val EXTRA_CLIP_END = "extra_clip_end"
        private const val EXTRA_EMBED_SUBS = "extra_embed_subs"
        private const val EXTRA_SKIP_SPONSORS = "extra_skip_sponsors"
        private const val EXTRA_CONTINUE = "extra_continue"

        private const val PROGRESS_NOTIF_ID = 8401
        private const val DONE_NOTIF_ID_BASE = 8500

        private val _state = MutableStateFlow(DownloadServiceState())
        val state: StateFlow<DownloadServiceState> = _state.asStateFlow()

        fun start(
            context: Context,
            url: String,
            title: String,
            audioOnly: Boolean,
            quality: String,
            thumbnailUrl: String? = null,
            options: MediaDownloadOptions = MediaDownloadOptions(audioOnly = audioOnly, quality = quality)
        ) {
            val intent = Intent(context.applicationContext, MediaDownloadService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_THUMB_URL, thumbnailUrl)
                putExtra(EXTRA_AUDIO_ONLY, options.audioOnly)
                putExtra(EXTRA_QUALITY, options.quality)
                putExtra(EXTRA_H264, options.h264Compatible)
                putExtra(EXTRA_PLAYLIST, options.isPlaylist)
                putExtra(EXTRA_CLIP_START, options.clipStart)
                putExtra(EXTRA_CLIP_END, options.clipEnd)
                putExtra(EXTRA_EMBED_SUBS, options.embedSubs)
                putExtra(EXTRA_SKIP_SPONSORS, options.skipSponsors)
                putExtra(EXTRA_CONTINUE, options.continuePartial)
            }
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }

        fun pause(context: Context) {
            val intent = Intent(context.applicationContext, MediaDownloadService::class.java).apply {
                action = ACTION_PAUSE
            }
            runCatching { context.applicationContext.startService(intent) }
        }

        fun resume(context: Context, recordId: Long) {
            val intent = Intent(context.applicationContext, MediaDownloadService::class.java).apply {
                action = ACTION_RESUME
                putExtra(EXTRA_RECORD_ID, recordId)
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
