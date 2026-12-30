package com.example.tools

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class MediaPreview(
    val url: String,
    val title: String,
    val thumbnailUrl: String? = null,
    val durationSec: Long? = null,
    val sourceLabel: String = "Direct Media",
    val isDirectDownloadable: Boolean = false
)

/**
 * Clean pluggable media engine interface.
 * Ships with [DirectUrlMediaEngine] (direct .mp4/.mp3 URLs + Internet Archive).
 * Swap your own implementation into [MediaEngineProvider.overrideFactory] after exporting.
 */
interface MediaEngine {
    suspend fun fetchPreview(url: String): MediaPreview
    suspend fun download(
        url: String,
        audioOnly: Boolean,
        quality: String,
        onProgress: (Float) -> Unit
    ): Result<File>
}

object MediaEngineProvider {
    @Volatile
    var overrideFactory: ((Context) -> MediaEngine)? = null

    fun get(context: Context): MediaEngine =
        overrideFactory?.invoke(context.applicationContext)
            ?: DirectUrlMediaEngine(context.applicationContext)
}

class DirectUrlMediaEngine(private val context: Context) : MediaEngine {

    private val videoExts = setOf("mp4", "m4v", "mov", "webm", "mkv")
    private val audioExts = setOf("mp3", "m4a", "wav", "ogg", "opus", "flac", "aac")

    override suspend fun fetchPreview(url: String): MediaPreview = withContext(Dispatchers.IO) {
        val inspected = MediaLinkEngine.inspectLink(url).getOrThrow()
        val archiveId = extractArchiveIdentifier(inspected.normalizedUrl)
        if (archiveId != null) {
            val typeGuess = if (inspected.normalizedUrl.contains("/audio", true)) {
                ArchiveMediaType.AUDIO
            } else {
                ArchiveMediaType.VIDEO
            }
            val meta = runCatching {
                OpenMediaArchiveClient.fetchDownloadFiles(
                    ArchiveItem(archiveId, archiveId, "Internet Archive", typeGuess, "https://archive.org/services/img/$archiveId", 0L)
                ).getOrNull()
            }.getOrNull()
            val hasMedia = !meta.isNullOrEmpty()
            return@withContext MediaPreview(
                url = inspected.normalizedUrl,
                title = archiveId.replace('_', ' ').replace('-', ' ').trim().ifBlank { "Internet Archive Media" },
                thumbnailUrl = "https://archive.org/services/img/$archiveId",
                durationSec = null,
                sourceLabel = "Internet Archive",
                isDirectDownloadable = hasMedia || inspected.platform.isDirectCapable
            )
        }

        if (inspected.platform == MediaPlatform.DIRECT_FILE) {
            val prettyName = inspected.suggestedFileName
                .substringBeforeLast('.')
                .replace('_', ' ')
                .replace('-', ' ')
                .trim()
                .ifBlank { "Direct Media File" }
            val ext = inspected.normalizedUrl.substringBefore('?').substringAfterLast('.', "").lowercase()
            return@withContext MediaPreview(
                url = inspected.normalizedUrl,
                title = prettyName,
                thumbnailUrl = if (ext in setOf("jpg", "jpeg", "png", "webp", "gif")) inspected.normalizedUrl else null,
                durationSec = null,
                sourceLabel = "Direct ${ext.uppercase().ifBlank { "Media" }}",
                isDirectDownloadable = true
            )
        }

        MediaPreview(
            url = inspected.normalizedUrl,
            title = inspected.videoId?.let { "${inspected.platform.label} · $it" } ?: inspected.platform.label,
            thumbnailUrl = inspected.publicThumbnailUrl,
            durationSec = null,
            sourceLabel = inspected.platform.label,
            isDirectDownloadable = false
        )
    }

    override suspend fun download(
        url: String,
        audioOnly: Boolean,
        quality: String,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val inspected = MediaLinkEngine.inspectLink(url).getOrThrow()
            val resolvedTarget = resolveDownloadTarget(inspected.normalizedUrl, audioOnly, quality)

            val conn = (URL(resolvedTarget.url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "CaliberAndroid/1.0")
            }
            try {
                val code = conn.responseCode
                require(code in 200..299) { "Server returned HTTP $code." }

                val contentType = conn.contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
                require(!contentType.startsWith("text/html")) {
                    "This link points to a web page, not a direct media file. Use a direct .mp4/.mp3 link, Internet Archive link, or swap in your custom MediaEngine locally."
                }

                val totalBytes = conn.contentLengthLong.coerceAtLeast(-1L)
                val ext = guessExtension(contentType, resolvedTarget.fileName, audioOnly)
                val baseName = resolvedTarget.fileName
                    .substringBeforeLast('.')
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    .take(40)
                    .ifBlank { "caliber_media" }
                val fileName = "${baseName}_${System.currentTimeMillis()}.$ext"
                val mime = contentType.ifBlank { mimeForExt(ext) }

                val outDir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
                    "CaliberStudio"
                ).apply { mkdirs() }
                val destFile = File(outDir, fileName)

                var written = 0L
                val buf = ByteArray(16 * 1024)
                try {
                    FileOutputStream(destFile).use { out ->
                        conn.inputStream.use { input ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                written += n
                                if (totalBytes > 0L) {
                                    onProgress((written.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                                } else {
                                    // Smooth indeterminate ramp capped below 95% until complete
                                    onProgress((written.toFloat() / (written + 512_000f)).coerceIn(0.05f, 0.95f))
                                }
                            }
                        }
                    }
                } catch (t: Throwable) {
                    runCatching { destFile.delete() }
                    throw t
                }

                // Also publish into Android MediaStore so the file appears in Gallery/Music/Downloads
                runCatching { publishToMediaStore(destFile, fileName, mime) }
                onProgress(1f)
                destFile
            } finally {
                conn.disconnect()
            }
        }
    }

    private data class ResolvedTarget(val url: String, val fileName: String)

    private fun resolveDownloadTarget(url: String, audioOnly: Boolean, quality: String): ResolvedTarget {
        val archiveId = extractArchiveIdentifier(url)
        if (archiveId != null && !url.contains("/download/", true)) {
            val type = if (audioOnly) ArchiveMediaType.AUDIO else ArchiveMediaType.VIDEO
            val files = OpenMediaArchiveClient.fetchDownloadFiles(
                ArchiveItem(archiveId, archiveId, "Internet Archive", type, "", 0L)
            ).getOrThrow()
            require(files.isNotEmpty()) { "No direct ${if (audioOnly) "audio" else "video"} files found in this Internet Archive item." }
            val chosen = if (audioOnly) {
                files.firstOrNull { it.format == "MP3" } ?: files.first()
            } else {
                when (quality.lowercase()) {
                    "720" -> files.firstOrNull { it.fileName.contains("720") } ?: files.first()
                    "1080" -> files.firstOrNull { it.fileName.contains("1080") } ?: files.first()
                    else -> files.maxByOrNull { it.sizeBytes } ?: files.first()
                }
            }
            return ResolvedTarget(chosen.downloadUrl, chosen.fileName)
        }
        val name = runCatching { URI(url).path.substringAfterLast('/') }.getOrDefault("caliber_media")
        return ResolvedTarget(url, name.ifBlank { "caliber_media" })
    }

    internal fun extractArchiveIdentifier(url: String): String? {
        val match = Regex("""archive\.org/(details|download)/([A-Za-z0-9._-]+)""", RegexOption.IGNORE_CASE).find(url)
        return match?.groupValues?.getOrNull(2)
    }

    private fun publishToMediaStore(file: File, fileName: String, mime: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val (collection, relDir) = when {
            mime.startsWith("video/") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/CaliberStudio"
            mime.startsWith("audio/") -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MUSIC}/CaliberStudio"
            mime.startsWith("image/") -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/CaliberStudio"
            else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_DOWNLOADS}/CaliberStudio"
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values) ?: return
        try {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(file).use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (_: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
        }
    }

    private fun guessExtension(mime: String, fileName: String, audioOnly: Boolean): String {
        val fromName = fileName.substringAfterLast('.', "").lowercase()
        if (fromName in videoExts || fromName in audioExts || fromName in setOf("jpg", "jpeg", "png", "webp", "pdf")) {
            return fromName
        }
        return when {
            mime.startsWith("audio/mpeg") -> "mp3"
            mime.startsWith("audio/mp4") -> "m4a"
            mime.startsWith("audio/wav") -> "wav"
            mime.startsWith("audio/ogg") -> "ogg"
            mime.startsWith("video/webm") -> "webm"
            mime.startsWith("video/") -> "mp4"
            mime.startsWith("image/png") -> "png"
            mime.startsWith("image/webp") -> "webp"
            mime.startsWith("image/") -> "jpg"
            audioOnly -> "mp3"
            else -> "mp4"
        }
    }

    private fun mimeForExt(ext: String): String = when (ext.lowercase()) {
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "wav" -> "audio/wav"
        "ogg", "opus" -> "audio/ogg"
        "flac" -> "audio/flac"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "jpg", "jpeg" -> "image/jpeg"
        else -> "application/octet-stream"
    }

    companion object {
        fun formatDuration(seconds: Long?): String {
            if (seconds == null || seconds <= 0L) return ""
            val h = seconds / 3600
            val m = (seconds % 3600) / 60
            val s = seconds % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
        }
    }
}
