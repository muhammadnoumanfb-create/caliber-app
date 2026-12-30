package com.example.tools

import android.content.Context
import android.os.Environment
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.coroutines.coroutineContext

/**
 * [MediaEngine] implementation backed by youtubedl-android (yt-dlp + FFmpeg).
 * Supports previews and downloads across YouTube and other yt-dlp-supported sites.
 */
class YoutubeDlMediaEngine(private val context: Context) : MediaEngine {

    private val appContext: Context = context.applicationContext

    override suspend fun fetchPreview(url: String): MediaPreview = withContext(Dispatchers.IO) {
        ensureInitialized(appContext)
        val targetUrl = MediaLinkEngine.extractFirstUrl(url).trim()
        require(targetUrl.isNotBlank()) { "Paste or share a valid link first." }

        val info = YoutubeDL.getInstance().getInfo(targetUrl)
        val title = info.title?.takeIf { it.isNotBlank() }
            ?: info.fulltitle?.takeIf { it.isNotBlank() }
            ?: "Media"
        val sourceLabel = info.extractorKey?.takeIf { it.isNotBlank() }
            ?: info.extractor?.takeIf { it.isNotBlank() }
            ?: "yt-dlp"

        MediaPreview(
            url = targetUrl,
            title = title,
            thumbnailUrl = info.thumbnail?.takeIf { it.isNotBlank() },
            durationSec = info.duration.takeIf { it > 0 }?.toLong(),
            sourceLabel = sourceLabel,
            isDirectDownloadable = true
        )
    }

    override suspend fun download(
        url: String,
        audioOnly: Boolean,
        quality: String,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized(appContext)
            val targetUrl = MediaLinkEngine.extractFirstUrl(url).trim()
            require(targetUrl.isNotBlank()) { "Paste or share a valid link first." }

            val outputDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "Caliber"
            )
            if (!outputDir.exists()) {
                outputDir.mkdirs()
            }

            val beforeSnapshot = outputDir.listFiles()
                ?.associate { it.absolutePath to it.lastModified() }
                .orEmpty()
            val startedAt = System.currentTimeMillis() - 1_000L

            val request = YoutubeDLRequest(targetUrl).apply {
                addOption("-o", File(outputDir, "%(title).80s.%(ext)s").absolutePath)
                addOption("--no-mtime")
                addOption("--extractor-args", "youtube:player_client=android,ios")

                if (audioOnly) {
                    addOption("-x")
                    addOption("--audio-format", "mp3")
                    addOption("--audio-quality", "0")
                    addOption("--embed-thumbnail")
                    addOption("--add-metadata")
                } else {
                    val numericHeight = quality.trim().lowercase().removeSuffix("p").toIntOrNull()
                    val formatSelector = if (numericHeight != null && numericHeight > 0) {
                        "bestvideo[height<=$numericHeight]+bestaudio/best"
                    } else {
                        "bestvideo+bestaudio/best"
                    }
                    addOption("-f", formatSelector)
                    addOption("--merge-output-format", "mp4")
                }
            }

            val processId = "caliber-${UUID.randomUUID()}"
            val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
                if (cause != null) {
                    runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
                }
            }

            try {
                YoutubeDL.getInstance().execute(request, processId) { progress, _, _ ->
                    if (progress >= 0f) {
                        onProgress((progress / 100f).coerceIn(0f, 1f))
                    }
                }
            } finally {
                cancelHandle?.dispose()
            }

            val downloadedFile = findDownloadedFile(
                outputDir = outputDir,
                beforeSnapshot = beforeSnapshot,
                startedAt = startedAt,
                preferredExt = if (audioOnly) "mp3" else "mp4"
            ) ?: error("Download finished, but output file could not be located in ${outputDir.absolutePath}.")

            onProgress(1f)
            downloadedFile
        }
    }

    suspend fun updateEngine(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized(appContext)
            when (YoutubeDL.getInstance().updateYoutubeDL(appContext, YoutubeDL.UpdateChannel.NIGHTLY)) {
                YoutubeDL.UpdateStatus.DONE -> "Updated to latest version"
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Already up to date"
                null -> "Update check finished"
            }
        }
    }

    private fun findDownloadedFile(
        outputDir: File,
        beforeSnapshot: Map<String, Long>,
        startedAt: Long,
        preferredExt: String
    ): File? {
        val candidates = outputDir.listFiles()
            ?.filter { file ->
                file.isFile &&
                    !file.name.endsWith(".part", ignoreCase = true) &&
                    !file.name.endsWith(".ytdl", ignoreCase = true) &&
                    !file.name.endsWith(".temp", ignoreCase = true)
            }
            .orEmpty()

        val createdOrUpdated = candidates.filter { file ->
            val previousMod = beforeSnapshot[file.absolutePath]
            previousMod == null || file.lastModified() > previousMod || file.lastModified() >= startedAt
        }

        return createdOrUpdated
            .filter { it.extension.equals(preferredExt, ignoreCase = true) }
            .maxByOrNull { it.lastModified() }
            ?: createdOrUpdated.maxByOrNull { it.lastModified() }
            ?: candidates.maxByOrNull { it.lastModified() }
    }

    companion object {
        private val initLock = Any()

        @Volatile
        private var initialized = false

        private fun ensureInitialized(appContext: Context) {
            if (initialized) return
            synchronized(initLock) {
                if (initialized) return
                YoutubeDL.getInstance().init(appContext)
                FFmpeg.getInstance().init(appContext)
                initialized = true
            }
        }
    }
}
