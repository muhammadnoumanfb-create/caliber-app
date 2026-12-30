package com.example.tools

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import kotlin.math.roundToInt

enum class MediaPlatform(val label: String, val isDirectCapable: Boolean) {
    DIRECT_FILE("Direct Media URL", true),
    YOUTUBE("YouTube", false),
    INSTAGRAM("Instagram", false),
    TIKTOK("TikTok", false),
    TWITTER_X("X / Twitter", false),
    FACEBOOK("Facebook", false),
    REDDIT("Reddit", false),
    OTHER_PAGE("Web Page", false),
}

data class InspectedLink(
    val normalizedUrl: String,
    val host: String,
    val platform: MediaPlatform,
    val videoId: String? = null,
    val playlistId: String? = null,
    val startTimestamp: String? = null,
    val publicThumbnailUrl: String? = null,
    val suggestedFileName: String = "caliber_media",
)

data class YtDlpPreset(
    val id: String,
    val label: String,
    val description: String,
    val command: (String) -> String,
)

data class DirectDownloadResult(
    val displayName: String,
    val location: String,
    val bytesWritten: Long,
    val mimeType: String,
)

object MediaLinkEngine {

    private val directMediaExtensions = setOf(
        "mp4", "m4v", "mov", "webm", "mkv", "avi", "3gp",
        "mp3", "m4a", "wav", "ogg", "oga", "opus", "flac", "aac",
        "jpg", "jpeg", "png", "webp", "gif", "pdf", "zip", "srt", "vtt"
    )

    val ytDlpPresets: List<YtDlpPreset> = listOf(
        YtDlpPreset(
            "best_mp4", "Best MP4", "Highest H.264/AAC MP4 compatible everywhere",
            { url -> "yt-dlp -f \"bv*[ext=mp4]+ba[ext=m4a]/b[ext=mp4]/b\" --merge-output-format mp4 -o \"%(title)s.%(ext)s\" \"$url\"" }
        ),
        YtDlpPreset(
            "hd_1080", "1080p Full HD", "Capped at 1080p MP4 for balanced file size",
            { url -> "yt-dlp -f \"bv*[height<=1080][ext=mp4]+ba[ext=m4a]/b[height<=1080]\" -o \"%(title)s.%(ext)s\" \"$url\"" }
        ),
        YtDlpPreset(
            "sd_720", "720p Fast", "Quick lightweight download for mobile",
            { url -> "yt-dlp -f \"bv*[height<=720][ext=mp4]+ba[ext=m4a]/b[height<=720]\" -o \"%(title)s.%(ext)s\" \"$url\"" }
        ),
        YtDlpPreset(
            "audio_mp3", "Audio MP3", "Extract high-quality 320k MP3 audio only",
            { url -> "yt-dlp -x --audio-format mp3 --audio-quality 0 --embed-metadata -o \"%(title)s.%(ext)s\" \"$url\"" }
        ),
        YtDlpPreset(
            "audio_m4a", "Audio M4A", "Extract native AAC/M4A with cover art",
            { url -> "yt-dlp -x --audio-format m4a --embed-thumbnail --embed-metadata -o \"%(title)s.%(ext)s\" \"$url\"" }
        ),
        YtDlpPreset(
            "subs", "Video + Subs", "Download video with embedded English subtitles",
            { url -> "yt-dlp --write-auto-subs --sub-lang en --embed-subs -f \"bv*+ba/b\" -o \"%(title)s.%(ext)s\" \"$url\"" }
        ),
        YtDlpPreset(
            "thumb", "Thumbnail Only", "Save highest-res cover thumbnail as PNG",
            { url -> "yt-dlp --skip-download --write-thumbnail --convert-thumbnails png -o \"%(title)s\" \"$url\"" }
        ),
        YtDlpPreset(
            "sponsorblock", "Skip Sponsors", "Auto-remove sponsor/intro segments via SponsorBlock",
            { url -> "yt-dlp --sponsorblock-remove sponsor,intro,outro -f \"bv*[ext=mp4]+ba[ext=m4a]/b\" \"$url\"" }
        ),
        YtDlpPreset(
            "playlist", "Full Playlist", "Download numbered playlist into its own folder",
            { url -> "yt-dlp -o \"%(playlist_title)s/%(playlist_index)02d - %(title)s.%(ext)s\" \"$url\"" }
        ),
        YtDlpPreset(
            "clip_30s", "Clip 0:30–1:00", "Download only a 30-second section (edit times)",
            { url -> "yt-dlp --download-sections \"*00:30-01:00\" --force-keyframes-at-cuts \"$url\"" }
        ),
    )

    /**
     * Extracts the first HTTP/HTTPS URL from any shared text snippet (e.g. Android Share Sheet).
     */
    fun extractFirstUrl(rawText: String): String {
        val regex = Regex("""https?://[^\s<>"{}|\\^`\[\]]+""", RegexOption.IGNORE_CASE)
        return regex.find(rawText)?.value?.trimEnd('.', ',', ';', ')', ']') ?: rawText.trim()
    }

    /**
     * Parses a link to detect platform, video ID, playlist ID, timestamp, public thumbnail URL,
     * and whether it points directly to a downloadable media file.
     */
    fun inspectLink(raw: String): Result<InspectedLink> = runCatching {
        val extracted = extractFirstUrl(raw)
        require(extracted.isNotBlank()) { "Paste or share a valid link first." }
        val normalized = if (extracted.startsWith("http://", true) || extracted.startsWith("https://", true)) {
            extracted
        } else {
            "https://$extracted"
        }
        val uri = URI(normalized)
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: error("Invalid URL host.")
        val path = uri.path.orEmpty()
        val params = parseQueryParams(uri.rawQuery.orEmpty())
        val ext = path.substringAfterLast('/', "").substringAfterLast('.', "").lowercase()

        var videoId: String? = null
        var playlistId: String? = params["list"]
        val startTs = params["t"] ?: params["start"]
        var publicThumb: String? = null

        val platform = when {
            ext in directMediaExtensions -> MediaPlatform.DIRECT_FILE
            host == "youtu.be" -> {
                videoId = path.trim('/').substringBefore('/').takeIf { it.length >= 6 }
                publicThumb = videoId?.let { "https://img.youtube.com/vi/$it/hqdefault.jpg" }
                MediaPlatform.YOUTUBE
            }
            host.endsWith("youtube.com") || host.endsWith("music.youtube.com") -> {
                videoId = params["v"]
                    ?: Regex("""/(shorts|live|embed)/([A-Za-z0-9_-]{6,})""").find(path)?.groupValues?.get(2)
                publicThumb = videoId?.let { "https://img.youtube.com/vi/$it/hqdefault.jpg" }
                MediaPlatform.YOUTUBE
            }
            host.contains("instagram.com") -> MediaPlatform.INSTAGRAM
            host.contains("tiktok.com") -> MediaPlatform.TIKTOK
            host == "x.com" || host.contains("twitter.com") -> MediaPlatform.TWITTER_X
            host.contains("facebook.com") || host == "fb.watch" -> MediaPlatform.FACEBOOK
            host.contains("reddit.com") || host == "redd.it" -> MediaPlatform.REDDIT
            else -> MediaPlatform.OTHER_PAGE
        }

        val rawName = path.substringAfterLast('/').ifBlank { videoId ?: host.replace('.', '_') }
        val safeName = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(48).ifBlank { "caliber_media" }

        InspectedLink(
            normalizedUrl = normalized,
            host = host,
            platform = platform,
            videoId = videoId,
            playlistId = playlistId,
            startTimestamp = startTs,
            publicThumbnailUrl = publicThumb,
            suggestedFileName = safeName
        )
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        return query.split('&').mapNotNull { part ->
            val eq = part.indexOf('=')
            if (eq <= 0) null
            else part.substring(0, eq) to part.substring(eq + 1)
        }.toMap()
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return "${kb.roundToInt()} KB"
        val mb = kb / 1024.0
        if (mb < 1024) return "${"%.1f".format(mb)} MB"
        return "${"%.2f".format(mb / 1024.0)} GB"
    }

    /**
     * Streams a real direct HTTP/HTTPS media file (video, audio, image, document) into
     * Android's zero-permission MediaStore (Movies/Music/Pictures/Downloads -> CaliberStudio).
     * Rejects HTML web pages so users get clear honest feedback instead of corrupted .mp4 files.
     */
    fun downloadDirectMedia(
        context: Context,
        urlString: String,
        preferredName: String,
        onProgress: (downloaded: Long, total: Long) -> Unit,
        isCancelled: () -> Boolean,
    ): Result<DirectDownloadResult> = runCatching {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 25_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "CaliberAndroid/1.0")
        }
        try {
            val code = conn.responseCode
            require(code in 200..299) { "Server returned HTTP $code." }

            val contentType = conn.contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
            require(!contentType.startsWith("text/html")) {
                "That link points to a web page, not a direct video or audio file. Only direct media links (.mp4, .mp3, .m4a, .wav, .webm, images) can be downloaded here."
            }

            val total = conn.contentLengthLong.coerceAtLeast(-1L)
            val finalMime = contentType.ifBlank { guessMimeFromUrl(urlString) }
            val ext = guessExtension(finalMime, urlString)
            val baseName = preferredName.substringBeforeLast('.').ifBlank { "caliber_media" }
            val fileName = "${baseName}_${System.currentTimeMillis()}.$ext"

            val (collection, relDir, locationLabel) = when {
                finalMime.startsWith("video/") -> Triple(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else null,
                    "${Environment.DIRECTORY_MOVIES}/CaliberStudio",
                    "Movies/CaliberStudio"
                )
                finalMime.startsWith("audio/") -> Triple(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Audio.Media.EXTERNAL_CONTENT_URI else null,
                    "${Environment.DIRECTORY_MUSIC}/CaliberStudio",
                    "Music/CaliberStudio"
                )
                finalMime.startsWith("image/") -> Triple(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Images.Media.EXTERNAL_CONTENT_URI else null,
                    "${Environment.DIRECTORY_PICTURES}/CaliberStudio",
                    "Pictures/CaliberStudio"
                )
                else -> Triple(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Downloads.EXTERNAL_CONTENT_URI else null,
                    "${Environment.DIRECTORY_DOWNLOADS}/CaliberStudio",
                    "Downloads/CaliberStudio"
                )
            }

            var written = 0L
            val buf = ByteArray(16 * 1024)

            if (collection != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, finalMime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri: Uri = resolver.insert(collection, values) ?: error("Could not create destination file.")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        conn.inputStream.use { input ->
                            while (true) {
                                if (isCancelled()) error("Download cancelled.")
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                written += n
                                onProgress(written, total)
                            }
                        }
                    } ?: error("Could not open output stream.")
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (t: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw t
                }
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "CaliberStudio").apply { mkdirs() }
                val dest = File(dir, fileName)
                try {
                    FileOutputStream(dest).use { out ->
                        conn.inputStream.use { input ->
                            while (true) {
                                if (isCancelled()) error("Download cancelled.")
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                written += n
                                onProgress(written, total)
                            }
                        }
                    }
                } catch (t: Throwable) {
                    runCatching { dest.delete() }
                    throw t
                }
            }

            DirectDownloadResult(fileName, locationLabel, written, finalMime)
        } finally {
            conn.disconnect()
        }
    }

    private fun guessMimeFromUrl(url: String): String {
        val ext = url.substringBefore('?').substringAfterLast('.', "").lowercase()
        return when (ext) {
            "mp4", "m4v" -> "video/mp4"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            "ogg", "oga", "opus" -> "audio/ogg"
            "flac" -> "audio/flac"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "pdf" -> "application/pdf"
            else -> "application/octet-stream"
        }
    }

    private fun guessExtension(mime: String, url: String): String {
        val fromUrl = url.substringBefore('?').substringAfterLast('/', "").substringAfterLast('.', "").lowercase()
        if (fromUrl in directMediaExtensions) return fromUrl
        return when {
            mime == "video/mp4" -> "mp4"
            mime == "video/webm" -> "webm"
            mime == "audio/mpeg" -> "mp3"
            mime == "audio/mp4" -> "m4a"
            mime == "audio/wav" -> "wav"
            mime == "audio/ogg" -> "ogg"
            mime == "image/jpeg" -> "jpg"
            mime == "image/png" -> "png"
            mime == "image/webp" -> "webp"
            mime == "application/pdf" -> "pdf"
            else -> "bin"
        }
    }
}
