package com.example.notifications

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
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
import com.example.tools.MediaDownloadPrefs
import com.example.tools.MediaEngineProvider
import com.example.tools.MediaLinkEngine
import com.example.tools.PublishedMedia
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

data class ActiveJobProgress(
    val recordId: Long,
    val title: String,
    val progress: Float,
    val status: String
)

data class DownloadServiceState(
    val isDownloading: Boolean = false,
    val activeRecordId: Long = -1L,
    val activeCount: Int = 0,
    val title: String = "",
    val url: String = "",
    val progressFraction: Float = 0f,
    val statusText: String? = null,
    val isError: Boolean = false,
    val queueRemaining: Int = 0,
    val completedFileName: String? = null,
    val activeJobs: Map<Long, ActiveJobProgress> = emptyMap()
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
 * Parallel multi-download foreground service (up to 3 simultaneous fast downloads).
 * Supports per-job Pause/Resume (.part preservation), Cancel, thumbnail large icons,
 * live speed/ETA progress, and Open/Share completion notifications.
 */
class MediaDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = ConcurrentLinkedQueue<QueuedJob>()
    private val runningJobs = ConcurrentHashMap<Long, Job>()
    private val runningInfo = ConcurrentHashMap<Long, QueuedJob>()
    private val runningProgress = ConcurrentHashMap<Long, ActiveJobProgress>()
    private val pauseFlags = ConcurrentHashMap<Long, Boolean>()
    private val cancelFlags = ConcurrentHashMap<Long, Boolean>()
    private val notifSlots = ConcurrentHashMap<Long, Int>()
    private val thumbCache = ConcurrentHashMap<String, Bitmap>()
    private val pendingNetworkRetryIds = ConcurrentLinkedQueue<Long>()
    private val db by lazy { AppDatabase.getInstance(applicationContext) }
    private val downloadDao by lazy { db.downloadDao() }

    private var foregroundStarted = false
    private var networkCallbackRegistered = false
    private val speedExtractRegex = Regex("""([0-9.]+\s*[KMGTP]?i?B/s)""", RegexOption.IGNORE_CASE)

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            while (true) {
                val id = pendingNetworkRetryIds.poll() ?: break
                resume(applicationContext, id)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        CaliberNotificationHelper.ensureChannel(this)
        if (MediaEngineProvider.overrideFactory == null) {
            MediaEngineProvider.overrideFactory = { ctx -> YoutubeDlMediaEngine(ctx) }
        }
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                val targetId = intent.getLongExtra(EXTRA_RECORD_ID, -1L)
                val ids = if (targetId > 0L) listOf(targetId) else runningJobs.keys().toList()
                ids.forEach { id ->
                    pauseFlags[id] = true
                    cancelFlags[id] = false
                    runningJobs[id]?.cancel()
                }
                return START_NOT_STICKY
            }

            ACTION_CANCEL -> {
                val targetId = intent.getLongExtra(EXTRA_RECORD_ID, -1L)
                val ids = if (targetId > 0L) listOf(targetId) else runningJobs.keys().toList()
                if (ids.isEmpty()) {
                    queue.clear()
                    stopAllAndSelf()
                } else {
                    ids.forEach { id ->
                        cancelFlags[id] = true
                        pauseFlags[id] = false
                        runningJobs[id]?.cancel()
                    }
                }
                return START_NOT_STICKY
            }

            ACTION_RESUME -> {
                val recordId = intent.getLongExtra(EXTRA_RECORD_ID, -1L)
                if (recordId <= 0L) return START_NOT_STICKY
                ensureForeground("Resuming download...", "Preparing...")
                serviceScope.launch {
                    val rec = downloadDao.getById(recordId) ?: run {
                        checkIdleShutdown()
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
                    queue.add(QueuedJob(rec.id, rec.url, rec.title, rec.thumbnailUrl, opts, jobKey))
                    publishAggregateState()
                    dispatchAvailableSlots()
                }
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val url = intent.getStringExtra(EXTRA_URL).orEmpty().trim()
                if (url.isBlank()) {
                    checkIdleShutdown()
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
                    continuePartial = intent.getBooleanExtra(EXTRA_CONTINUE, false),
                    thumbnailOnly = intent.getBooleanExtra(EXTRA_THUMB_ONLY, false),
                    isAccountBatch = intent.getBooleanExtra(EXTRA_ACCOUNT_BATCH, false),
                    accountMaxItems = intent.getIntExtra(EXTRA_ACCOUNT_MAX, 25),
                    subtitleLang = intent.getStringExtra(EXTRA_SUB_LANG) ?: MediaDownloadPrefs.getSubtitleLang(applicationContext),
                    subtitlesOnly = intent.getBooleanExtra(EXTRA_SUBS_ONLY, false),
                    skipArchived = intent.getBooleanExtra(EXTRA_SKIP_ARCHIVED, true)
                )
                val jobKey = stableJobKey(url, opts)
                ensureForeground(title, "Starting download...")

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
                    queue.add(QueuedJob(recordId, url, title, thumbUrl, opts, jobKey))
                    publishAggregateState()
                    dispatchAvailableSlots()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun dispatchAvailableSlots() {
        val maxParallel = MediaDownloadPrefs.getMaxConcurrent(applicationContext)
        synchronized(this) {
            while (runningJobs.size < maxParallel) {
                val next = queue.poll() ?: break
                val slot = allocateNotifSlot()
                notifSlots[next.recordId] = slot
                runningInfo[next.recordId] = next
                pauseFlags[next.recordId] = false
                cancelFlags[next.recordId] = false
                runningProgress[next.recordId] = ActiveJobProgress(next.recordId, next.title, 0f, "Starting...")
                val job = serviceScope.launch {
                    try {
                        runJob(next, slot)
                    } finally {
                        runningJobs.remove(next.recordId)
                        runningInfo.remove(next.recordId)
                        runningProgress.remove(next.recordId)
                        pauseFlags.remove(next.recordId)
                        cancelFlags.remove(next.recordId)
                        val oldSlot = notifSlots.remove(next.recordId)
                        if (oldSlot != null && oldSlot != SUMMARY_NOTIF_ID) {
                            runCatching { NotificationManagerCompat.from(this@MediaDownloadService).cancel(oldSlot) }
                        }
                        publishAggregateState()
                        dispatchAvailableSlots()
                        checkIdleShutdown()
                    }
                }
                runningJobs[next.recordId] = job
            }
        }
        publishAggregateState()
    }

    private fun allocateNotifSlot(): Int {
        val used = notifSlots.values.toSet()
        for (i in 1..6) {
            val id = SLOT_NOTIF_BASE + i
            if (id !in used) return id
        }
        return SLOT_NOTIF_BASE + 7
    }

    private fun checkIdleShutdown() {
        synchronized(this) {
            if (runningJobs.isEmpty() && queue.isEmpty()) {
                stopAllAndSelf()
            }
        }
    }

    private fun stopAllAndSelf() {
        foregroundStarted = false
        stopForegroundCompat()
        stopSelf()
    }

    private suspend fun runJob(job: QueuedJob, notifId: Int) {
        val thumbBitmap = job.thumbnailUrl?.let { fetchThumbnail(it) }
        downloadDao.updateProgress(job.recordId, "DOWNLOADING", 0f, null)
        updateJobNotification(notifId, job, "Starting download...", 0, thumbBitmap)
        publishAggregateState()

        val engine = MediaEngineProvider.get(applicationContext)
        var lastNotifyTime = 0L
        var lastDbUpdateTime = 0L
        var lastPct = -1

        val onProgress: (Float, String) -> Unit = { frac, status ->
            val clamped = frac.coerceIn(0f, 1f)
            val pct = (clamped * 100f).toInt().coerceIn(0, 100)
            speedExtractRegex.find(status)?.groupValues?.getOrNull(1)?.let { spd ->
                MediaDownloadPrefs.recordPeakSpeed(applicationContext, spd)
            }
            runningProgress[job.recordId] = ActiveJobProgress(job.recordId, job.title, clamped, status)
            publishAggregateState()

            val now = System.currentTimeMillis()
            if (pct != lastPct && (now - lastNotifyTime >= 450L || pct == 100 || pct == 0)) {
                lastNotifyTime = now
                lastPct = pct
                updateJobNotification(notifId, job, status, pct, thumbBitmap)
                updateForegroundSummary()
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
                    PublishedMedia(
                        file = f,
                        contentUri = null,
                        sizeBytes = f.length(),
                        folderLabel = if (job.options.audioOnly) "Music/Caliber" else "Movies/Caliber"
                    )
                }
            }
        } catch (e: CancellationException) {
            val isPause = pauseFlags[job.recordId] == true
            val p = runningProgress[job.recordId]?.progress ?: 0f
            if (isPause) {
                downloadDao.updateProgress(job.recordId, "PAUSED", p, null)
                showPausedNotification(job, p, thumbBitmap)
                _state.value = _state.value.copy(
                    statusText = "Paused ${job.title} (${(p * 100).toInt()}%)",
                    isError = false
                )
            } else {
                YoutubeDlMediaEngine.deleteTempJobDir(applicationContext, job.jobKey)
                downloadDao.updateProgress(job.recordId, "CANCELLED", 0f, null)
                _state.value = _state.value.copy(
                    statusText = "Cancelled ${job.title}",
                    isError = false
                )
            }
            return
        }

        result.fold(
            onSuccess = { media ->
                val sizeLabel = if (media.sizeBytes > 0L) " (${MediaLinkEngine.formatBytes(media.sizeBytes)})" else ""
                val displayName = if (media.itemCount > 1) "${media.itemCount} items saved" else media.file.name
                val doneMsg = "Saved $displayName$sizeLabel to ${media.folderLabel}!"
                MediaDownloadPrefs.recordCompletedDownload(applicationContext, media.sizeBytes)
                downloadDao.markFinished(
                    id = job.recordId,
                    title = if ((job.title == "Caliber Download" || job.title.endsWith("Media")) && media.itemCount == 1) media.file.nameWithoutExtension else job.title,
                    fileName = media.file.name,
                    uri = media.contentUri,
                    sizeBytes = media.sizeBytes,
                    status = "COMPLETED",
                    progress = 1f,
                    errorMessage = null,
                    completedAt = System.currentTimeMillis()
                )
                _state.value = _state.value.copy(
                    statusText = doneMsg,
                    isError = false,
                    completedFileName = media.file.name
                )
                val mime = when {
                    job.options.thumbnailOnly -> "image/*"
                    job.options.audioOnly -> "audio/*"
                    else -> "video/*"
                }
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
                val lower = msg.lowercase()
                val isNetDrop = lower.contains("unable to resolve") ||
                    lower.contains("timed out") ||
                    lower.contains("connection reset") ||
                    lower.contains("network is unreachable") ||
                    lower.contains("temporary failure")
                val p = runningProgress[job.recordId]?.progress ?: 0f
                if (isNetDrop) {
                    pendingNetworkRetryIds.add(job.recordId)
                    downloadDao.updateProgress(job.recordId, "PAUSED", p, "Waiting for network to auto-resume...")
                    _state.value = _state.value.copy(statusText = "Network dropped — will auto-resume when back online.", isError = false)
                } else {
                    downloadDao.markFinished(
                        id = job.recordId,
                        title = job.title,
                        fileName = null,
                        uri = null,
                        sizeBytes = 0L,
                        status = "FAILED",
                        progress = p,
                        errorMessage = msg,
                        completedAt = System.currentTimeMillis()
                    )
                    _state.value = _state.value.copy(statusText = msg, isError = true)
                    showResultNotification(
                        title = "Download failed: ${job.title}",
                        body = msg,
                        thumbBitmap = thumbBitmap,
                        contentUri = null,
                        mimeType = null
                    )
                }
            }
        )
    }

    private fun publishAggregateState() {
        val snap = runningProgress.toMap()
        val first = snap.values.firstOrNull()
        val avgProgress = if (snap.isNotEmpty()) snap.values.map { it.progress }.average().toFloat() else _state.value.progressFraction
        _state.value = _state.value.copy(
            isDownloading = snap.isNotEmpty(),
            activeRecordId = first?.recordId ?: -1L,
            activeCount = snap.size,
            title = if (snap.size > 1) "${snap.size} active downloads" else first?.title ?: _state.value.title,
            progressFraction = avgProgress.coerceIn(0f, 1f),
            statusText = when {
                snap.size > 1 -> "${snap.size} active" + (if (queue.isNotEmpty()) " · ${queue.size} queued" else "") + " · ${(avgProgress * 100).toInt()}%"
                first != null -> first.status + (if (queue.isNotEmpty()) " (+${queue.size} queued)" else "")
                else -> _state.value.statusText
            },
            queueRemaining = queue.size,
            activeJobs = snap
        )
    }

    private fun ensureForeground(title: String, text: String) {
        if (foregroundStarted) return
        val notification = NotificationCompat.Builder(this, CaliberNotificationHelper.DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppPendingIntent())
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(SUMMARY_NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(SUMMARY_NOTIF_ID, notification)
        }
        foregroundStarted = true
    }

    private fun updateForegroundSummary() {
        if (!CaliberNotificationHelper.hasNotificationPermission(this)) return
        val count = runningProgress.size
        val queued = queue.size
        val title = if (count <= 1) runningProgress.values.firstOrNull()?.title ?: "Caliber Downloads" else "$count downloads running"
        val avg = if (count > 0) (runningProgress.values.map { it.progress }.average() * 100).toInt().coerceIn(0, 100) else 0
        val singleJobStatus = runningProgress.values.firstOrNull()?.status
        val text = buildString {
            append(if (count <= 1) (singleJobStatus ?: "$avg%") else "$avg% overall")
            if (queued > 0) append(" · $queued queued")
        }
        val builder = NotificationCompat.Builder(this, CaliberNotificationHelper.DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, avg, avg <= 0)
            .setContentIntent(openAppPendingIntent())
        if (avg > 0) {
            builder.setSubText("$avg%")
        }
        runCatching { NotificationManagerCompat.from(this).notify(SUMMARY_NOTIF_ID, builder.build()) }
    }

    private fun updateJobNotification(
        notifId: Int,
        job: QueuedJob,
        text: String,
        progressPct: Int,
        largeIcon: Bitmap?
    ) {
        if (!CaliberNotificationHelper.hasNotificationPermission(this)) return
        val pausePi = PendingIntent.getService(
            this,
            (job.recordId % 1000).toInt() + 1000,
            Intent(this, MediaDownloadService::class.java).apply {
                action = ACTION_PAUSE
                putExtra(EXTRA_RECORD_ID, job.recordId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val cancelPi = PendingIntent.getService(
            this,
            (job.recordId % 1000).toInt() + 2000,
            Intent(this, MediaDownloadService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_RECORD_ID, job.recordId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val clampedPct = progressPct.coerceIn(0, 100)
        val n = NotificationCompat.Builder(this, CaliberNotificationHelper.DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setLargeIcon(largeIcon)
            .setContentTitle(job.title)
            .setContentText(text)
            .setSubText(if (clampedPct > 0) "$clampedPct%" else null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, clampedPct, clampedPct <= 0)
            .setContentIntent(openAppPendingIntent())
            .addAction(android.R.drawable.ic_media_pause, "Pause", pausePi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelPi)
            .build()
        runCatching { NotificationManagerCompat.from(this).notify(notifId, n) }
    }

    private fun showPausedNotification(job: QueuedJob, progress: Float, largeIcon: Bitmap?) {
        if (!CaliberNotificationHelper.hasNotificationPermission(this)) return
        val resumePi = PendingIntent.getService(
            this,
            (job.recordId % 1000).toInt() + 3000,
            Intent(this, MediaDownloadService::class.java).apply {
                action = ACTION_RESUME
                putExtra(EXTRA_RECORD_ID, job.recordId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(this, CaliberNotificationHelper.DOWNLOAD_DONE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setLargeIcon(largeIcon)
            .setContentTitle("Paused: ${job.title}")
            .setContentText("${(progress * 100).toInt()}% saved — tap Resume to continue.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openAppPendingIntent())
            .addAction(android.R.drawable.ic_media_play, "Resume", resumePi)
            .build()
        runCatching {
            NotificationManagerCompat.from(this).notify(DONE_NOTIF_ID_BASE + ((job.recordId % 400).toInt()), n)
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
            val openPi = PendingIntent.getActivity(
                this,
                ((System.currentTimeMillis() % 10000).toInt()) + 200,
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mimeType)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val sharePi = PendingIntent.getActivity(
                this,
                ((System.currentTimeMillis() % 10000).toInt()) + 300,
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = mimeType
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    },
                    "Share media"
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) },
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

    private fun openAppPendingIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (networkCallbackRegistered) {
            runCatching {
                val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(networkCallback)
            }
        }
        runningJobs.values.forEach { it.cancel() }
        serviceScope.cancel()
        super.onDestroy()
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
        private const val EXTRA_THUMB_ONLY = "extra_thumb_only"
        private const val EXTRA_ACCOUNT_BATCH = "extra_account_batch"
        private const val EXTRA_ACCOUNT_MAX = "extra_account_max"
        private const val EXTRA_SUBS_ONLY = "extra_subs_only"
        private const val EXTRA_SKIP_ARCHIVED = "extra_skip_archived"
        private const val EXTRA_SUB_LANG = "extra_sub_lang"

        private const val SUMMARY_NOTIF_ID = 8400
        private const val SLOT_NOTIF_BASE = 8410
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
                putExtra(EXTRA_THUMB_ONLY, options.thumbnailOnly)
                putExtra(EXTRA_ACCOUNT_BATCH, options.isAccountBatch)
                putExtra(EXTRA_ACCOUNT_MAX, options.accountMaxItems)
                putExtra(EXTRA_SUB_LANG, options.subtitleLang)
                putExtra(EXTRA_SUBS_ONLY, options.subtitlesOnly)
                putExtra(EXTRA_SKIP_ARCHIVED, options.skipArchived)
            }
            ContextCompat.startForegroundService(context.applicationContext, intent)
        }

        fun pause(context: Context, recordId: Long = -1L) {
            val intent = Intent(context.applicationContext, MediaDownloadService::class.java).apply {
                action = ACTION_PAUSE
                putExtra(EXTRA_RECORD_ID, recordId)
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

        fun cancel(context: Context, recordId: Long = -1L) {
            val intent = Intent(context.applicationContext, MediaDownloadService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_RECORD_ID, recordId)
            }
            runCatching { context.applicationContext.startService(intent) }
        }
    }
}
