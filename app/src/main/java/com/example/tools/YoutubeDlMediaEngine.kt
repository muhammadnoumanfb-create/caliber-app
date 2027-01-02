package com.example.tools

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext

/**
 * Turbo [MediaEngine] backed by youtubedl-android (yt-dlp + FFmpeg + aria2c).
 * Features:
 * - aria2c 16-connection acceleration with seamless native -N 8 fallback
 * - Pre-warmed background initialization + silent 7-day auto-update check
 * - In-memory preview cache for instant repeat/toggle lookups
 * - Fast M4A (zero re-encode) + MP3 320k + WhatsApp-Safe H.264 + 480p/720p/1080p/Best
 * - Playlists, Clip/Trim sections, Subtitles, SponsorBlock, Rename templates & Custom folder
 * - Pause/Resume (.part persistence) + Scoped-storage MediaStore publishing
 */
class YoutubeDlMediaEngine(private val context: Context) : MediaEngine {

    private val appContext: Context = context.applicationContext

    override suspend fun fetchPreview(url: String): MediaPreview = withContext(Dispatchers.IO) {
        val targetUrl = MediaLinkEngine.extractFirstUrl(url).trim()
        require(targetUrl.isNotBlank()) { "Paste or share a valid link first." }
        previewCache[targetUrl]?.let { return@withContext it }

        ensureInitialized(appContext)
        val info = fetchInfoWithFallback(targetUrl)
        val title = info.title?.takeIf { it.isNotBlank() }
            ?: info.fulltitle?.takeIf { it.isNotBlank() }
            ?: "Media"
        val sourceLabel = info.extractorKey?.takeIf { it.isNotBlank() }
            ?: info.extractor?.takeIf { it.isNotBlank() }
            ?: "Media"

        val preview = MediaPreview(
            url = targetUrl,
            title = title,
            thumbnailUrl = info.thumbnail?.takeIf { it.isNotBlank() },
            durationSec = info.duration.takeIf { it > 0 }?.toLong(),
            sourceLabel = sourceLabel,
            isDirectDownloadable = true
        )
        previewCache[targetUrl] = preview
        preview
    }

    override suspend fun download(
        url: String,
        audioOnly: Boolean,
        quality: String,
        onProgress: (Float) -> Unit
    ): Result<File> = downloadWithOptions(
        url = url,
        options = MediaDownloadOptions(audioOnly = audioOnly, quality = quality),
        jobKey = stableJobKey(url, MediaDownloadOptions(audioOnly = audioOnly, quality = quality)),
        onProgress = { pct, _ -> onProgress(pct) }
    ).map { it.file }

    suspend fun downloadWithStatus(
        url: String,
        audioOnly: Boolean,
        quality: String,
        onProgress: (Float, String) -> Unit
    ): Result<File> = downloadWithOptions(
        url = url,
        options = MediaDownloadOptions(audioOnly = audioOnly, quality = quality),
        jobKey = stableJobKey(url, MediaDownloadOptions(audioOnly = audioOnly, quality = quality)),
        onProgress = onProgress
    ).map { it.file }

    suspend fun downloadWithOptions(
        url: String,
        options: MediaDownloadOptions,
        jobKey: String,
        onProgress: (Float, String) -> Unit
    ): Result<PublishedMedia> = withContext(Dispatchers.IO) {
        var shouldCleanTemp = false
        runCatching {
            ensureInitialized(appContext)
            val targetUrl = MediaLinkEngine.extractFirstUrl(url).trim()
            require(targetUrl.isNotBlank()) { "Paste or share a valid link first." }

            val jobDir = tempJobDir(appContext, jobKey).apply { mkdirs() }
            val folderName = MediaDownloadPrefs.getCustomFolder(appContext)

            // Instant (<1s) YouTube thumbnail download over HTTP (skips Python/yt-dlp startup!)
            if (options.thumbnailOnly) {
                tryInstantYouTubeThumbnail(appContext, targetUrl, folderName, onProgress)?.let { instant ->
                    shouldCleanTemp = true
                    return@runCatching instant
                }
            }

            val strategies = buildClientStrategies(targetUrl, appContext)
            val hasClip = options.clipStart.isNotBlank() || options.clipEnd.isNotBlank()
            val isBatch = options.isPlaylist || options.isAccountBatch
            val canUseAria = aria2cReady && !hasClip && !isBatch && !options.thumbnailOnly && !options.subtitlesOnly
            val template = MediaDownloadPrefs.getFileNameTemplate(appContext)
            var lastFailure: Throwable? = null
            var currentItemIndex = 0
            var totalItems = 0

            for ((index, extractorArgs) in strategies.withIndex()) {
                val tryAria = canUseAria && index == 0
                if (index > 0) {
                    onProgress(0.02f, "Retrying with alternate client (${index + 1}/${strategies.size})...")
                } else {
                    onProgress(
                        if (options.continuePartial) 0.05f else 0.01f,
                        when {
                            options.continuePartial -> "Resuming download..."
                            else -> "Starting download..."
                        }
                    )
                }

                if (index > 0 && !options.continuePartial) {
                    jobDir.walkBottomUp().forEach { f ->
                        if (f != jobDir && f.isFile) runCatching { f.delete() }
                    }
                }

                var lastUiUpdateMs = 0L
                val attemptOutcome = executeAttempt(
                    targetUrl = targetUrl,
                    jobDir = jobDir,
                    options = options,
                    extractorArgs = extractorArgs,
                    useAria2c = tryAria,
                    namePattern = template.pattern,
                    onDiskProgress = { frac, text ->
                        val now = System.currentTimeMillis()
                        if (now - lastUiUpdateMs >= 450L) {
                            lastUiUpdateMs = now
                            val overallFrac = if (options.isPlaylist && totalItems > 1 && currentItemIndex > 0) {
                                (((currentItemIndex - 1) + frac) / totalItems.toFloat()).coerceIn(0f, 1f)
                            } else {
                                frac
                            }
                            val itemPrefix = if (totalItems > 1 && currentItemIndex > 0) "$currentItemIndex/$totalItems · " else ""
                            onProgress(overallFrac, "$itemPrefix$text")
                        }
                    },
                    onLine = { progress, eta, line ->
                        itemRegex.find(line)?.let { match ->
                            currentItemIndex = match.groupValues[1].toIntOrNull() ?: currentItemIndex
                            totalItems = match.groupValues[2].toIntOrNull() ?: totalItems
                        }
                        val parsed = parseAnyProgress(progress, eta, line)
                        if (parsed != null) {
                            val now = System.currentTimeMillis()
                            if (parsed.frac >= 0.99f || now - lastUiUpdateMs >= 350L || line.contains("[Merger]", true) || line.contains("[ExtractAudio]", true)) {
                                lastUiUpdateMs = now
                                val overallFrac = if (options.isPlaylist && totalItems > 1 && currentItemIndex > 0) {
                                    (((currentItemIndex - 1) + parsed.frac) / totalItems.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    parsed.frac
                                }
                                onProgress(overallFrac, formatRichProgressStatus(parsed, line, currentItemIndex, totalItems))
                            }
                        } else if (line.contains("[Merger]", true) || line.contains("[ExtractAudio]", true) || line.contains("[EmbedThumbnail]", true) || line.contains("[EmbedSubtitle]", true) || line.contains("[SponsorBlock]", true)) {
                            onProgress(0.95f, formatStageStatus(line, currentItemIndex, totalItems))
                        }
                    }
                )

                // If aria2c exited with a downloader error on first try, silently fall back to native -N 12 once
                val finalOutcome = if (attemptOutcome.isFailure && tryAria) {
                    onProgress(0.02f, "Retrying faster connection...")
                    var lastFallbackMs = 0L
                    executeAttempt(
                        targetUrl = targetUrl,
                        jobDir = jobDir,
                        options = options,
                        extractorArgs = extractorArgs,
                        useAria2c = false,
                        namePattern = template.pattern,
                        onDiskProgress = { frac, text ->
                            val now = System.currentTimeMillis()
                            if (now - lastFallbackMs >= 450L) {
                                lastFallbackMs = now
                                onProgress(frac, text)
                            }
                        },
                        onLine = { progress, eta, line ->
                            val parsed = parseAnyProgress(progress, eta, line)
                            if (parsed != null) {
                                val now = System.currentTimeMillis()
                                if (parsed.frac >= 0.99f || now - lastFallbackMs >= 350L) {
                                    lastFallbackMs = now
                                    onProgress(parsed.frac, formatRichProgressStatus(parsed, line, currentItemIndex, totalItems))
                                }
                            } else if (line.contains("[Merger]", true) || line.contains("[ExtractAudio]", true) || line.contains("[EmbedThumbnail]", true) || line.contains("[EmbedSubtitle]", true)) {
                                onProgress(0.95f, formatStageStatus(line, currentItemIndex, totalItems))
                            }
                        }
                    )
                } else {
                    attemptOutcome
                }

                if (finalOutcome.isSuccess) {
                    val mediaFiles = findDownloadedFiles(
                        outputDir = jobDir,
                        preferredExt = when {
                            options.subtitlesOnly -> "srt"
                            options.thumbnailOnly -> "jpg"
                            options.isFastM4a -> "m4a"
                            options.audioOnly -> "mp3"
                            else -> "mp4"
                        },
                        isPlaylist = isBatch,
                        thumbnailOnly = options.thumbnailOnly,
                        subtitlesOnly = options.subtitlesOnly
                    )
                    if (mediaFiles.isEmpty()) {
                        lastFailure = IllegalStateException(
                            if (options.subtitlesOnly) "No subtitles found for this video/language."
                            else "Download completed, but output file was missing."
                        )
                        break
                    }

                    val saveDirLabel = when {
                        options.subtitlesOnly -> "Download"
                        options.thumbnailOnly -> "Pictures"
                        options.audioOnly -> "Music"
                        else -> "Movies"
                    }
                    onProgress(0.98f, "Saving to $saveDirLabel/$folderName...")
                    var lastPublished: PublishedMedia? = null
                    var totalBytes = 0L
                    for (file in mediaFiles) {
                        val subFolder = if (isBatch && file.parentFile != jobDir) {
                            file.parentFile?.name?.replace(Regex("[\\\\/:*?\"<>|]"), "_")?.take(40)
                        } else null
                        val pub = publishToPublicDownloads(appContext, file, options.audioOnly, folderName, subFolder)
                        totalBytes += pub.sizeBytes
                        lastPublished = pub
                        // Also save clean readable plain-text transcript alongside .srt
                        if (options.subtitlesOnly && file.extension.equals("srt", true)) {
                            runCatching {
                                val plain = stripSrtToPlainText(file.readText())
                                if (plain.isNotBlank()) {
                                    val txtFile = File(file.parentFile, file.nameWithoutExtension + "_transcript.txt")
                                    txtFile.writeText(plain)
                                    val txtPub = publishToPublicDownloads(appContext, txtFile, false, folderName, subFolder)
                                    totalBytes += txtPub.sizeBytes
                                }
                            }
                        }
                    }
                    shouldCleanTemp = true
                    val finalMedia = (lastPublished ?: error("Could not save output file.")).copy(
                        sizeBytes = totalBytes,
                        itemCount = mediaFiles.size
                    )
                    onProgress(1f, if (mediaFiles.size > 1) "Saved ${mediaFiles.size} items" else "Saved ${finalMedia.file.name}")
                    return@runCatching finalMedia
                } else {
                    val err = finalOutcome.exceptionOrNull()!!
                    lastFailure = err
                    if (!shouldRetryWithNextClient(targetUrl, err.message.orEmpty()) || index == strategies.lastIndex) {
                        throw IllegalStateException(friendlyErrorMessage(err.message.orEmpty()), err)
                    }
                }
            }

            throw IllegalStateException(
                friendlyErrorMessage(lastFailure?.message.orEmpty()),
                lastFailure
            )
        }.also {
            if (shouldCleanTemp) {
                runCatching { tempJobDir(appContext, jobKey).deleteRecursively() }
            }
        }
    }

    private suspend fun executeAttempt(
        targetUrl: String,
        jobDir: File,
        options: MediaDownloadOptions,
        extractorArgs: String?,
        useAria2c: Boolean,
        namePattern: String,
        onDiskProgress: (Float, String) -> Unit = { _, _ -> },
        onLine: (Float, Long, String) -> Unit
    ): Result<Unit> = coroutineScope {
        val request = buildDownloadRequest(
            targetUrl = targetUrl,
            outputDir = jobDir,
            options = options,
            extractorArgs = extractorArgs,
            useAria2c = useAria2c,
            namePattern = namePattern,
            cookiesFile = cookiesFile(appContext).takeIf { it.exists() && it.length() > 0L }
        )
        val processId = "caliber-${UUID.randomUUID()}"
        val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
            }
        }
        val lastLineProgressMs = AtomicLong(0L)
        val wrappedOnLine: (Float, Long, String) -> Unit = { p, eta, line ->
            if (p >= 0f || ariaProgressRegex.containsMatchIn(line) || ytdlpPctRegex.containsMatchIn(line)) {
                lastLineProgressMs.set(System.currentTimeMillis())
            }
            onLine(p, eta, line)
        }

        // Exact binary .aria2 control file monitor: reads real chunk bitfield + totalLength every 500ms
        // so notification ALWAYS shows exact live %, MB downloaded, total MB, speed & ETA even when aria2c buffers stdout!
        val monitorJob = launch(Dispatchers.IO) {
            var prevDoneBytes = 0L
            var prevSampleMs = System.currentTimeMillis()
            var emaSpeedBps = 0.0
            while (isActive) {
                delay(500L)
                if (System.currentTimeMillis() - lastLineProgressMs.get() < 1_200L) continue
                val snapshot = readAriaOrPartProgress(jobDir) ?: continue
                val now = System.currentTimeMillis()
                val dtSec = ((now - prevSampleMs) / 1000.0).coerceAtLeast(0.1)
                if (snapshot.downloadedBytes > prevDoneBytes) {
                    val instSpeed = (snapshot.downloadedBytes - prevDoneBytes) / dtSec
                    emaSpeedBps = if (emaSpeedBps <= 0.0) instSpeed else (emaSpeedBps * 0.6 + instSpeed * 0.4)
                    prevDoneBytes = snapshot.downloadedBytes
                    prevSampleMs = now
                }
                val speedStr = if (emaSpeedBps > 1024.0) "${formatBytesCompact(emaSpeedBps.toLong())}/s" else null
                if (snapshot.totalBytes > 0L) {
                    val frac = (snapshot.downloadedBytes.toDouble() / snapshot.totalBytes.toDouble()).toFloat().coerceIn(0.01f, 0.99f)
                    val pct = (frac * 100f).toInt().coerceIn(1, 99)
                    val etaStr = if (emaSpeedBps > 4096.0 && snapshot.totalBytes > snapshot.downloadedBytes) {
                        val secs = ((snapshot.totalBytes - snapshot.downloadedBytes) / emaSpeedBps).toLong().coerceIn(1L, 86399L)
                        if (secs >= 60) "${secs / 60}m${secs % 60}s" else "${secs}s"
                    } else null
                    val text = buildString {
                        append("$pct% · ${formatBytesCompact(snapshot.downloadedBytes)} / ${formatBytesCompact(snapshot.totalBytes)}")
                        if (!speedStr.isNullOrBlank()) append(" · $speedStr")
                        if (!etaStr.isNullOrBlank()) append(" · ETA $etaStr")
                    }
                    onDiskProgress(frac, text)
                } else if (snapshot.downloadedBytes > 64_000L) {
                    val text = buildString {
                        append("${formatBytesCompact(snapshot.downloadedBytes)} downloaded")
                        if (!speedStr.isNullOrBlank()) append(" · $speedStr")
                    }
                    onDiskProgress(0.05f, text)
                }
            }
        }

        try {
            YoutubeDL.getInstance().execute(request, processId, wrappedOnLine)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            monitorJob.cancel()
            cancelHandle?.dispose()
        }
    }

    suspend fun updateEngine(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized(appContext)
            val msg = when (YoutubeDL.getInstance().updateYoutubeDL(appContext, YoutubeDL.UpdateChannel.NIGHTLY)) {
                YoutubeDL.UpdateStatus.DONE -> "Updated to latest version"
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Already up to date"
                null -> "Update check finished"
            }
            MediaDownloadPrefs.recordEngineUpdate(appContext, msg)
            msg
        }
    }

    private fun fetchInfoWithFallback(targetUrl: String): com.yausername.youtubedl_android.mapper.VideoInfo {
        val strategies = buildClientStrategies(targetUrl, appContext)
        val cookieFile = cookiesFile(appContext).takeIf { it.exists() && it.length() > 0L }
        var lastError: Throwable? = null

        for ((index, extractorArgs) in strategies.withIndex()) {
            val request = YoutubeDLRequest(targetUrl).apply {
                addOption("--no-playlist")
                addOption("--no-warnings")
                addOption("--socket-timeout", "15")
                if (extractorArgs != null) {
                    addOption("--extractor-args", extractorArgs)
                }
                if (cookieFile != null) {
                    addOption("--cookies", cookieFile.absolutePath)
                }
            }
            try {
                return YoutubeDL.getInstance().getInfo(request)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                lastError = t
                if (!shouldRetryWithNextClient(targetUrl, t.message.orEmpty()) || index == strategies.lastIndex) {
                    throw IllegalStateException(friendlyErrorMessage(t.message.orEmpty()), t)
                }
            }
        }
        throw IllegalStateException(friendlyErrorMessage(lastError?.message.orEmpty()), lastError)
    }

    private fun buildDownloadRequest(
        targetUrl: String,
        outputDir: File,
        options: MediaDownloadOptions,
        extractorArgs: String?,
        useAria2c: Boolean,
        namePattern: String,
        cookiesFile: File?
    ): YoutubeDLRequest = YoutubeDLRequest(targetUrl).apply {
        val isBatch = options.isPlaylist || options.isAccountBatch
        val template = when {
            options.isAccountBatch -> "%(uploader).35s/%(upload_date)s - %(title).55s.%(ext)s"
            options.isPlaylist -> "%(playlist_title).40s/%(playlist_index)02d - $namePattern"
            else -> namePattern
        }
        addOption("-o", File(outputDir, template).absolutePath)
        addOption("--no-mtime")
        addOption("--no-warnings")
        addOption("--continue")
        if (isBatch) {
            addOption("--yes-playlist")
            addOption("--ignore-errors")
            if (options.isAccountBatch && options.accountMaxItems > 0) {
                addOption("--playlist-end", options.accountMaxItems.toString())
            }
            if (options.skipArchived) {
                val archive = File(appContext.filesDir, "caliber_download_archive.txt")
                addOption("--download-archive", archive.absolutePath)
            }
        } else {
            addOption("--no-playlist")
        }

        // Fast multi-connection download with 1-second live progress reporting
        if (useAria2c) {
            addOption("--downloader", "libaria2c.so")
            addOption(
                "--downloader-args",
                "aria2c:-x 16 -s 16 -k 1M --file-allocation=none --max-connection-per-server=16 --summary-interval=1 --console-log-level=notice --connect-timeout=10 --timeout=20 --retry-wait=1"
            )
        } else {
            addOption("--newline")
            addOption("--concurrent-fragments", "12")
            addOption("--http-chunk-size", "10M")
        }
        addOption("--buffer-size", "64K")
        addOption("--retries", "10")
        addOption("--fragment-retries", "10")
        addOption("--socket-timeout", "15")

        if (extractorArgs != null) {
            addOption("--extractor-args", extractorArgs)
        }
        if (cookiesFile != null) {
            addOption("--cookies", cookiesFile.absolutePath)
        }

        val start = options.clipStart.trim()
        val end = options.clipEnd.trim()
        if (start.isNotBlank() || end.isNotBlank()) {
            val s = start.ifBlank { "0:00" }
            val e = end.ifBlank { "inf" }
            addOption("--download-sections", "*$s-$e")
            addOption("--force-keyframes-at-cuts")
        }

        if (options.skipSponsors) {
            addOption("--sponsorblock-remove", "sponsor,intro,outro")
        }

        if (options.subtitlesOnly) {
            val subLang = options.subtitleLang.ifBlank { MediaDownloadPrefs.getSubtitleLang(appContext) }
            addOption("--skip-download")
            addOption("--write-subs")
            addOption("--write-auto-subs")
            addOption("--sub-lang", subLang)
            addOption("--convert-subs", "srt")
        } else if (options.thumbnailOnly) {
            addOption("--skip-download")
            addOption("--write-thumbnail")
            addOption("--convert-thumbnails", "jpg")
        } else if (options.audioOnly) {
            if (options.isFastM4a) {
                // Prefer native m4a audio-only stream; -x ensures even /best fallbacks extract audio only (~3MB, not 54MB video!)
                addOption("-f", "bestaudio[ext=m4a]/bestaudio[acodec^=mp4a]/bestaudio/best")
                addOption("-x")
                addOption("--audio-format", "m4a")
                addOption("--audio-quality", "0")
                addOption("--embed-thumbnail")
                addOption("--add-metadata")
            } else {
                addOption("-x")
                addOption("--audio-format", "mp3")
                addOption("--audio-quality", "0")
                addOption("--embed-thumbnail")
                addOption("--add-metadata")
            }
        } else {
            val numericHeight = options.quality.trim().lowercase().removeSuffix("p").toIntOrNull()
            val formatSelector = when {
                options.h264Compatible && numericHeight != null && numericHeight > 0 ->
                    "bestvideo[vcodec^=avc1][height<=$numericHeight]+bestaudio[acodec^=mp4a]/bestvideo[ext=mp4][height<=$numericHeight]+bestaudio[ext=m4a]/best[ext=mp4][height<=$numericHeight]/best"
                options.h264Compatible ->
                    "bestvideo[vcodec^=avc1]+bestaudio[acodec^=mp4a]/bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best"
                numericHeight != null && numericHeight > 0 ->
                    "bestvideo[height<=$numericHeight]+bestaudio/best[height<=$numericHeight]/best"
                else ->
                    "bestvideo+bestaudio/best"
            }
            addOption("-f", formatSelector)
            addOption("--merge-output-format", "mp4")

            if (options.embedSubs) {
                val subLang = options.subtitleLang.ifBlank { MediaDownloadPrefs.getSubtitleLang(appContext) }
                addOption("--write-subs")
                addOption("--write-auto-subs")
                addOption("--sub-lang", subLang)
                addOption("--embed-subs")
            }
        }
    }

    private fun findDownloadedFiles(
        outputDir: File,
        preferredExt: String,
        isPlaylist: Boolean,
        thumbnailOnly: Boolean = false,
        subtitlesOnly: Boolean = false
    ): List<File> {
        val ignoredExts = when {
            subtitlesOnly -> setOf("part", "ytdl", "temp", "json", "description", "aria2", "jpg", "jpeg", "png", "webp", "mp4", "mkv", "webm", "mp3", "m4a")
            thumbnailOnly -> setOf("part", "ytdl", "temp", "vtt", "srt", "json", "description", "aria2")
            else -> setOf("part", "ytdl", "temp", "webp", "vtt", "srt", "json", "description", "aria2")
        }
        val all = outputDir.walkTopDown()
            .filter { file ->
                file.isFile &&
                    !file.name.endsWith(".part", ignoreCase = true) &&
                    !file.name.endsWith(".ytdl", ignoreCase = true) &&
                    !file.name.endsWith(".aria2", ignoreCase = true) &&
                    !file.name.endsWith(".temp", ignoreCase = true) &&
                    file.extension.lowercase() !in ignoredExts &&
                    file.length() > 0L
            }
            .toList()
        if (isPlaylist) {
            return all.sortedBy { it.name }
        }
        val best = all
            .filter { it.extension.equals(preferredExt, ignoreCase = true) }
            .maxByOrNull { it.lastModified() }
            ?: all.maxByOrNull { it.lastModified() }
        return listOfNotNull(best)
    }

    private fun publishToPublicDownloads(
        context: Context,
        tempFile: File,
        audioOnly: Boolean,
        folderName: String,
        subFolder: String? = null
    ): PublishedMedia {
        val safeName = tempFile.name
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .ifBlank { "caliber_media.${if (audioOnly) "mp3" else "mp4"}" }
        val mime = guessMime(tempFile.extension, audioOnly)
        val sizeBytes = tempFile.length()

        val baseDirName = when {
            mime.startsWith("image/") -> Environment.DIRECTORY_PICTURES
            mime.startsWith("audio/") -> Environment.DIRECTORY_MUSIC
            mime.startsWith("video/") -> Environment.DIRECTORY_MOVIES
            else -> Environment.DIRECTORY_DOWNLOADS
        }
        val folderRel = if (!subFolder.isNullOrBlank()) "$baseDirName/$folderName/$subFolder" else "$baseDirName/$folderName"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = when {
                mime.startsWith("image/") -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                mime.startsWith("audio/") -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                mime.startsWith("video/") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, folderRel)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(collection, values)
                ?: throw IllegalStateException("Could not save file to MediaStore.")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(tempFile).use { input -> input.copyTo(out, 64 * 1024) }
                } ?: throw IllegalStateException("Could not open output stream for $safeName.")
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
            val handle = tempFileCopyInfo(context, safeName, sizeBytes)
            return PublishedMedia(
                file = handle,
                contentUri = uri.toString(),
                sizeBytes = sizeBytes,
                folderLabel = folderRel
            )
        }

        val publicDir = File(
            Environment.getExternalStoragePublicDirectory(baseDirName),
            if (!subFolder.isNullOrBlank()) "$folderName/$subFolder" else folderName
        ).apply { if (!exists()) mkdirs() }
        val destFile = File(publicDir, safeName)
        FileInputStream(tempFile).use { input ->
            FileOutputStream(destFile).use { out -> input.copyTo(out, 64 * 1024) }
        }
        return PublishedMedia(
            file = destFile,
            contentUri = null,
            sizeBytes = destFile.length(),
            folderLabel = folderRel
        )
    }

    private fun stripSrtToPlainText(srt: String): String {
        val seen = LinkedHashSet<String>()
        srt.lines().forEach { raw ->
            val line = raw.trim()
            if (line.isBlank()) return@forEach
            if (line.all { it.isDigit() }) return@forEach
            if (line.contains("-->")) return@forEach
            val cleaned = line.replace(Regex("<[^>]+>"), "").trim()
            if (cleaned.isNotBlank()) seen.add(cleaned)
        }
        return seen.joinToString("\n")
    }

    private fun tempFileCopyInfo(context: Context, name: String, sizeBytes: Long): File {
        val dir = File(context.cacheDir, "last_download_meta").apply { mkdirs() }
        return object : File(dir, name) {
            override fun length(): Long = sizeBytes
        }
    }

    private fun tryInstantYouTubeThumbnail(
        context: Context,
        targetUrl: String,
        folderName: String,
        onProgress: (Float, String) -> Unit
    ): PublishedMedia? {
        val inspected = MediaLinkEngine.inspectLink(targetUrl).getOrNull() ?: return null
        if (inspected.platform != MediaPlatform.YOUTUBE) return null
        val vid = inspected.videoId ?: return null
        onProgress(0.2f, "Fetching HD thumbnail...")
        val candidates = listOf(
            "https://img.youtube.com/vi/$vid/maxresdefault.jpg",
            "https://img.youtube.com/vi/$vid/sddefault.jpg",
            "https://img.youtube.com/vi/$vid/hqdefault.jpg"
        )
        for (url in candidates) {
            val res = runCatching {
                val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    instanceFollowRedirects = true
                }
                try {
                    if (conn.responseCode !in 200..299) return@runCatching null
                    val bytes = conn.inputStream.readBytes()
                    if (bytes.size < 4096) return@runCatching null
                    val tmp = File(context.cacheDir, "thumb_${vid}_${System.currentTimeMillis()}.jpg")
                    tmp.writeBytes(bytes)
                    try {
                        publishToPublicDownloads(context, tmp, audioOnly = false, folderName = folderName, subFolder = null)
                    } finally {
                        runCatching { tmp.delete() }
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
            if (res != null) {
                onProgress(1f, "Saved ${res.file.name}")
                return res
            }
        }
        return null
    }

    private fun guessMime(ext: String, audioOnly: Boolean): String = when (ext.lowercase()) {
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "opus", "ogg" -> "audio/ogg"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        else -> if (audioOnly) "audio/mpeg" else "video/mp4"
    }

    companion object {
        private val initLock = Any()

        @Volatile private var initialized = false
        @Volatile private var aria2cReady = false

        private const val COOKIES_FILE_NAME = "youtube_cookies.txt"
        private const val AUTO_UPDATE_INTERVAL_MS = 7L * 24L * 60L * 60L * 1000L

        private val previewCache = ConcurrentHashMap<String, MediaPreview>()
        private val itemRegex = Regex("""Downloading item\s+(\d+)\s+of\s+(\d+)""", RegexOption.IGNORE_CASE)
        private val speedRegex = Regex("""\bat\s+([0-9.]+\s*[KMGTP]?i?B/s)""", RegexOption.IGNORE_CASE)
        private val ytdlpPctRegex = Regex("""(\d+(?:\.\d+)?)%\s+of\s+~?\s*([0-9.]+\s*[KMGTP]?i?B)""", RegexOption.IGNORE_CASE)
        private val ariaProgressRegex = Regex(
            """([0-9.]+[KMGTP]?i?B)/([0-9.]+[KMGTP]?i?B)\s*\((\d{1,3})%\)(?:.*?DL:([0-9.]+[KMGTP]?i?B(?:/s)?))?(?:.*?ETA:([0-9hms]+))?""",
            RegexOption.IGNORE_CASE
        )

        private data class DiskProgress(val downloadedBytes: Long, val totalBytes: Long)

        private fun formatBytesCompact(bytes: Long): String {
            return when {
                bytes >= 1_073_741_824L -> String.format("%.2f GB", bytes / 1_073_741_824.0)
                bytes >= 1_048_576L -> String.format("%.1f MB", bytes / 1_048_576.0)
                bytes >= 1_024L -> String.format("%.0f KB", bytes / 1_024.0)
                else -> "$bytes B"
            }
        }

        /**
         * Reads exact downloadedBytes & totalBytes directly from aria2 v1 control files (*.aria2):
         * version(2) + ext(4) + infoHashLen(4) + infoHash + pieceLen(4) + totalLen(8) + uploadLen(8) + bfLen(4) + bitfield.
         * Falls back to raw *.part size if no .aria2 control file is present.
         */
        private fun readAriaOrPartProgress(jobDir: File): DiskProgress? {
            if (!jobDir.exists()) return null
            val ariaFiles = jobDir.walkTopDown().filter { it.isFile && it.extension.equals("aria2", true) }.toList()
            if (ariaFiles.isNotEmpty()) {
                var sumDone = 0L
                var sumTotal = 0L
                for (af in ariaFiles) {
                    runCatching {
                        val bytes = af.readBytes()
                        if (bytes.size < 34) return@runCatching
                        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
                        val version = bb.getShort(0).toInt() and 0xFFFF
                        if (version != 1) return@runCatching
                        val ihLen = bb.getInt(6)
                        if (ihLen < 0 || ihLen > 1024) return@runCatching
                        val off = 10 + ihLen
                        if (bytes.size < off + 24) return@runCatching
                        val pieceLen = bb.getInt(off).toLong() and 0xFFFFFFFFL
                        val totalLen = bb.getLong(off + 4)
                        val bfLen = bb.getInt(off + 20)
                        if (pieceLen <= 0L || totalLen <= 0L || bfLen <= 0 || bytes.size < off + 24 + bfLen) return@runCatching
                        var donePieces = 0L
                        val bfStart = off + 24
                        for (i in 0 until bfLen) {
                            donePieces += Integer.bitCount(bytes[bfStart + i].toInt() and 0xFF)
                        }
                        val doneBytes = (donePieces * pieceLen).coerceAtMost(totalLen)
                        sumDone += doneBytes
                        sumTotal += totalLen
                    }
                }
                if (sumTotal > 0L) return DiskProgress(sumDone, sumTotal)
            }
            val partBytes = jobDir.walkTopDown()
                .filter { it.isFile && (it.name.endsWith(".part", true) || it.extension.lowercase() in setOf("mp4", "m4a", "webm", "mkv")) }
                .sumOf { it.length() }
            return if (partBytes > 0L) DiskProgress(partBytes, 0L) else null
        }

        private data class ParsedProgress(
            val frac: Float,
            val sizeText: String?,
            val speedText: String?,
            val etaText: String?,
        )

        private fun parseAnyProgress(callbackProgress: Float, etaSec: Long, line: String): ParsedProgress? {
            // 1. aria2c format: "12MiB/45MiB(26%) CN:16 DL:3.2MiB ETA:10s"
            ariaProgressRegex.find(line)?.let { m ->
                val done = m.groupValues[1].replace("iB", "B")
                val total = m.groupValues[2].replace("iB", "B")
                val pct = (m.groupValues[3].toIntOrNull() ?: 0).coerceIn(0, 100)
                val dl = m.groupValues[4].takeIf { it.isNotBlank() }?.let { raw ->
                    val cleaned = raw.replace("iB", "B")
                    if (cleaned.endsWith("/s", true)) cleaned else "$cleaned/s"
                }
                val eta = m.groupValues[5].takeIf { it.isNotBlank() }
                val sizeStr = if (total.startsWith("0")) done else "$done / $total"
                return ParsedProgress(pct / 100f, sizeStr, dl, eta)
            }

            // 2. Native yt-dlp format: "[download] 26.5% of 45.20MiB at 2.10MiB/s ETA 00:10"
            val ytMatch = ytdlpPctRegex.find(line)
            if (ytMatch != null || callbackProgress >= 0f) {
                val pctFloat = ytMatch?.groupValues?.getOrNull(1)?.toFloatOrNull() ?: callbackProgress
                val frac = (pctFloat / 100f).coerceIn(0f, 1f)
                val totalClean = ytMatch?.groupValues?.getOrNull(2)?.replace(" ", "")?.replace("iB", "B")
                val speed = speedRegex.find(line)?.groupValues?.getOrNull(1)?.replace(" ", "")?.replace("iB", "B")
                val etaText = if (etaSec in 1..86399) {
                    val mins = etaSec / 60
                    val secs = etaSec % 60
                    if (mins > 0) "${mins}m${secs}s" else "${secs}s"
                } else null
                return ParsedProgress(frac, totalClean?.let { "of $it" }, speed, etaText)
            }
            return null
        }

        private fun formatStageStatus(line: String, itemIdx: Int, totalItems: Int): String {
            val itemPrefix = if (totalItems > 1 && itemIdx > 0) "$itemIdx/$totalItems · " else ""
            return when {
                line.contains("[ExtractAudio]", true) -> "${itemPrefix}Converting audio..."
                line.contains("[Merger]", true) -> "${itemPrefix}Finishing video..."
                line.contains("[EmbedThumbnail]", true) -> "${itemPrefix}Adding cover art..."
                line.contains("[EmbedSubtitle]", true) -> "${itemPrefix}Adding subtitles..."
                line.contains("[SponsorBlock]", true) -> "${itemPrefix}Skipping sponsors..."
                else -> "${itemPrefix}Processing..."
            }
        }

        private fun formatRichProgressStatus(
            p: ParsedProgress,
            line: String,
            itemIdx: Int,
            totalItems: Int
        ): String {
            if (line.contains("[ExtractAudio]", true) || line.contains("[Merger]", true) || line.contains("[EmbedThumbnail]", true) || line.contains("[EmbedSubtitle]", true) || line.contains("[SponsorBlock]", true)) {
                return formatStageStatus(line, itemIdx, totalItems)
            }
            val itemPrefix = if (totalItems > 1 && itemIdx > 0) "$itemIdx/$totalItems · " else ""
            val pct = (p.frac * 100f).toInt().coerceIn(0, 100)
            return buildString {
                append(itemPrefix)
                append("$pct%")
                if (!p.sizeText.isNullOrBlank()) append(" · ${p.sizeText}")
                if (!p.speedText.isNullOrBlank()) append(" · ${p.speedText}")
                if (!p.etaText.isNullOrBlank()) append(" · ETA ${p.etaText}")
            }
        }

        fun preWarm(context: Context) {
            runCatching { ensureInitialized(context.applicationContext) }
        }

        fun engineVersionLabel(context: Context): String {
            val raw = runCatching {
                YoutubeDL.getInstance().versionName(context.applicationContext)
                    ?: YoutubeDL.getInstance().version(context.applicationContext)
            }.getOrNull()?.trim().orEmpty()
            if (raw.isBlank()) return "Built-in"
            val dateMatch = Regex("""\d{4}\.\d{2}\.\d{2}""").find(raw)
            if (dateMatch != null) return dateMatch.value
            val cleaned = raw
                .replace(Regex("""\b(yt-?dlp|nightly|stable|master|channel)\b""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s+"""), " ")
                .trim()
            return cleaned.ifBlank { "Built-in" }
        }

        fun maybeAutoUpdateEngine(context: Context) {
            val appCtx = context.applicationContext
            if (!MediaDownloadPrefs.isAutoUpdateEnabled(appCtx)) return
            val last = MediaDownloadPrefs.getLastAutoUpdateMs(appCtx)
            if (last > 0L && (System.currentTimeMillis() - last) < AUTO_UPDATE_INTERVAL_MS) return
            runCatching {
                ensureInitialized(appCtx)
                val status = YoutubeDL.getInstance().updateYoutubeDL(appCtx, YoutubeDL.UpdateChannel.NIGHTLY)
                val msg = when (status) {
                    YoutubeDL.UpdateStatus.DONE -> "Auto-updated (${engineVersionLabel(appCtx)})"
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Up to date"
                    null -> "Checked"
                }
                MediaDownloadPrefs.recordEngineUpdate(appCtx, msg)
            }
        }

        fun tempJobDir(appContext: Context, jobKey: String): File {
            val base = File(
                appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir,
                "CaliberTemp"
            )
            return File(base, jobKey.ifBlank { "default" })
        }

        fun deleteTempJobDir(appContext: Context, jobKey: String) {
            runCatching { tempJobDir(appContext, jobKey).deleteRecursively() }
        }

        fun tempCacheSizeBytes(appContext: Context): Long {
            val base = File(
                appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir,
                "CaliberTemp"
            )
            if (!base.exists()) return 0L
            return base.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }

        fun cleanTempCache(appContext: Context): Long {
            val freed = tempCacheSizeBytes(appContext)
            val base = File(
                appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir,
                "CaliberTemp"
            )
            runCatching { base.deleteRecursively() }
            return freed
        }

        private fun ensureInitialized(appContext: Context) {
            if (initialized) return
            synchronized(initLock) {
                if (initialized) return
                YoutubeDL.getInstance().init(appContext)
                FFmpeg.getInstance().init(appContext)
                aria2cReady = runCatching {
                    Aria2c.getInstance().init(appContext)
                    true
                }.getOrDefault(false)
                initialized = true
            }
        }

        fun cookiesFile(context: Context): File =
            File(context.applicationContext.filesDir, COOKIES_FILE_NAME)

        fun hasCookies(context: Context): Boolean =
            cookiesFile(context).let { it.exists() && it.length() > 0L }

        fun importCookies(context: Context, uri: Uri): Result<Int> = runCatching {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Could not read selected file.")
            val validLines = text.lineSequence().count { line ->
                val trimmed = line.trim()
                trimmed.isNotEmpty() && !trimmed.startsWith("#")
            }
            require(validLines > 0) { "File appears empty or is not a valid cookies.txt export." }
            cookiesFile(context).writeText(text)
            validLines
        }

        fun clearCookies(context: Context) {
            runCatching { cookiesFile(context).delete() }
        }

        private fun isYouTubeUrl(url: String): Boolean {
            val lower = url.lowercase()
            return lower.contains("youtube.com") || lower.contains("youtu.be")
        }

        private fun buildClientStrategies(url: String, context: Context): List<String?> {
            if (!isYouTubeUrl(url)) return listOf(null)
            if (hasCookies(context)) {
                return listOf(
                    null,
                    "youtube:player_client=mweb,web_safari",
                    "youtube:player_client=tv,mweb"
                )
            }
            return listOf(
                "youtube:player_client=mweb,web_safari",
                "youtube:player_client=tv,mweb",
                "youtube:player_client=android_vr,web_safari",
                null
            )
        }

        private fun formatProgressStatus(
            frac: Float,
            etaSec: Long,
            line: String,
            itemIdx: Int,
            totalItems: Int
        ): String {
            val itemPrefix = if (totalItems > 1 && itemIdx > 0) "Item $itemIdx/$totalItems · " else ""
            return when {
                line.contains("[ExtractAudio]", true) -> "${itemPrefix}Converting to MP3..."
                line.contains("[Merger]", true) -> "${itemPrefix}Merging video & audio..."
                line.contains("[EmbedThumbnail]", true) -> "${itemPrefix}Embedding cover art..."
                line.contains("[EmbedSubtitle]", true) -> "${itemPrefix}Embedding subtitles..."
                line.contains("[SponsorBlock]", true) -> "${itemPrefix}Skipping sponsors..."
                else -> {
                    val pct = (frac * 100f).toInt().coerceIn(0, 100)
                    val speed = speedRegex.find(line)?.groupValues?.getOrNull(1)?.replace(" ", "")
                    val etaText = if (etaSec in 1..86399) {
                        val m = etaSec / 60
                        val s = etaSec % 60
                        if (m > 0) "${m}m${s}s" else "${s}s"
                    } else null
                    buildString {
                        append(itemPrefix)
                        append("$pct%")
                        if (!speed.isNullOrBlank()) append(" · $speed")
                        if (!etaText.isNullOrBlank()) append(" · ETA $etaText")
                    }
                }
            }
        }

        private fun shouldRetryWithNextClient(url: String, message: String): Boolean {
            if (!isYouTubeUrl(url)) return false
            val lower = message.lowercase()
            return lower.contains("not a bot") ||
                lower.contains("sign in to confirm") ||
                lower.contains("sabr") ||
                lower.contains("missing a url") ||
                lower.contains("http error 403") ||
                lower.contains("requested format is not available") ||
                lower.contains("unable to extract")
        }

        fun friendlyErrorMessage(raw: String): String {
            val lower = raw.lowercase()
            return when {
                lower.contains("not a bot") || lower.contains("sign in to confirm") ->
                    "YouTube asked for verification. Sign in to YouTube or tap Update Engine."
                lower.contains("sabr") ->
                    "YouTube blocked this stream. Sign in to YouTube or tap Update Engine."
                lower.contains("requested format is not available") ->
                    "Selected quality isn't available. Try 'Best' or turn off WhatsApp-safe mode."
                lower.contains("permission denied") || lower.contains("eacces") ->
                    "Storage write denied. Please update to the latest build and retry."
                raw.isBlank() -> "Download failed."
                else -> raw.lines()
                    .lastOrNull { it.trim().startsWith("ERROR:", ignoreCase = true) }
                    ?.trim()
                    ?: raw.take(260)
            }
        }
    }
}
