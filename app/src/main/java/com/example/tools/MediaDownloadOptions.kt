package com.example.tools

import android.content.ClipboardManager
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

enum class FileNameTemplate(val label: String, val pattern: String) {
    TITLE("Title", "%(title).80s.%(ext)s"),
    CHANNEL_TITLE("Channel - Title", "%(uploader).25s - %(title).55s.%(ext)s"),
    DATE_TITLE("Date - Title", "%(upload_date)s - %(title).60s.%(ext)s")
}

data class MediaDownloadOptions(
    val audioOnly: Boolean = false,
    val quality: String = "1080",
    val h264Compatible: Boolean = false,
    val isPlaylist: Boolean = false,
    val clipStart: String = "",
    val clipEnd: String = "",
    val embedSubs: Boolean = false,
    val skipSponsors: Boolean = false,
    val continuePartial: Boolean = false,
    val thumbnailOnly: Boolean = false,
    val isAccountBatch: Boolean = false,
    val accountMaxItems: Int = 25,
    val subtitleLang: String = "en",
    val subtitlesOnly: Boolean = false,
    val skipArchived: Boolean = true
) {
    val isFastM4a: Boolean get() = audioOnly && quality.equals("m4a", ignoreCase = true)

    fun shortLabel(): String = when {
        subtitlesOnly -> "Transcript (${subtitleLang.uppercase()})"
        thumbnailOnly -> "Cover Thumbnail"
        audioOnly && isFastM4a -> "Audio (M4A)"
        audioOnly -> "Audio (MP3)"
        else -> buildString {
            append(
                when (quality.lowercase()) {
                    "best" -> "Max HD Video"
                    "1080", "1080p" -> "Full HD (1080p)"
                    "720", "720p" -> "HD (720p)"
                    "480", "480p" -> "Small (480p)"
                    else -> "${quality.removeSuffix("p")}p Video"
                }
            )
            if (h264Compatible) append(" · WhatsApp")
            if (isAccountBatch) append(if (accountMaxItems > 0) " · Account($accountMaxItems)" else " · Account(ALL)")
            if (isPlaylist) append(" · Playlist")
            if (clipStart.isNotBlank() || clipEnd.isNotBlank()) append(" · Clip")
        }
    }
}

data class PublishedMedia(
    val file: File,
    val contentUri: String?,
    val sizeBytes: Long,
    val folderLabel: String,
    val itemCount: Int = 1
)

object MediaDownloadPrefs {
    private const val PREFS = "caliber_media_download_prefs"
    private const val KEY_AUDIO_ONLY = "last_audio_only"
    private const val KEY_QUALITY = "last_quality"
    private const val KEY_H264 = "last_h264"
    private const val KEY_EMBED_SUBS = "last_embed_subs"
    private const val KEY_SKIP_SPONSORS = "last_skip_sponsors"
    private const val KEY_LAST_DISMISSED_CLIP = "last_dismissed_clip"
    private const val KEY_NAME_TEMPLATE = "file_name_template"
    private const val KEY_CUSTOM_FOLDER = "custom_folder_name"
    private const val KEY_AUTO_UPDATE = "auto_update_engine"
    private const val KEY_LAST_AUTO_UPDATE_MS = "last_auto_update_ms"
    private const val KEY_LAST_AUTO_UPDATE_STATUS = "last_auto_update_status"
    private const val KEY_MAX_CONCURRENT = "max_concurrent_downloads"
    private const val KEY_SUB_LANG = "subtitle_lang"
    private const val KEY_STATS_COUNT = "stats_total_count"
    private const val KEY_STATS_BYTES = "stats_total_bytes"
    private const val KEY_STATS_PEAK = "stats_peak_speed"

    fun load(context: Context): MediaDownloadOptions {
        val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return MediaDownloadOptions(
            audioOnly = sp.getBoolean(KEY_AUDIO_ONLY, false),
            quality = sp.getString(KEY_QUALITY, "1080") ?: "1080",
            h264Compatible = sp.getBoolean(KEY_H264, false),
            embedSubs = sp.getBoolean(KEY_EMBED_SUBS, false),
            skipSponsors = sp.getBoolean(KEY_SKIP_SPONSORS, false)
        )
    }

    fun save(context: Context, options: MediaDownloadOptions) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUDIO_ONLY, options.audioOnly)
            .putString(KEY_QUALITY, options.quality)
            .putBoolean(KEY_H264, options.h264Compatible)
            .putBoolean(KEY_EMBED_SUBS, options.embedSubs)
            .putBoolean(KEY_SKIP_SPONSORS, options.skipSponsors)
            .apply()
    }

    fun getFileNameTemplate(context: Context): FileNameTemplate {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_NAME_TEMPLATE, FileNameTemplate.TITLE.name)
        return runCatching { FileNameTemplate.valueOf(raw ?: FileNameTemplate.TITLE.name) }
            .getOrDefault(FileNameTemplate.TITLE)
    }

    fun setFileNameTemplate(context: Context, template: FileNameTemplate) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_NAME_TEMPLATE, template.name).apply()
    }

    fun getCustomFolder(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_FOLDER, "Caliber")
            ?.replace(Regex("[^a-zA-Z0-9_-]"), "")
            ?.take(24)
            ?.ifBlank { "Caliber" } ?: "Caliber"

    fun setCustomFolder(context: Context, folder: String) {
        val clean = folder.replace(Regex("[^a-zA-Z0-9_-]"), "").take(24).ifBlank { "Caliber" }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_CUSTOM_FOLDER, clean).apply()
    }

    fun isAutoUpdateEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_UPDATE, true)

    fun setAutoUpdateEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTO_UPDATE, enabled).apply()
    }

    fun getLastAutoUpdateMs(context: Context): Long =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_AUTO_UPDATE_MS, 0L)

    fun getLastAutoUpdateStatus(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LAST_AUTO_UPDATE_STATUS, "") ?: ""

    fun recordEngineUpdate(context: Context, status: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_AUTO_UPDATE_MS, System.currentTimeMillis())
            .putString(KEY_LAST_AUTO_UPDATE_STATUS, status)
            .apply()
    }

    fun getMaxConcurrent(context: Context): Int =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_MAX_CONCURRENT, 3).coerceIn(1, 3)

    fun setMaxConcurrent(context: Context, count: Int) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_MAX_CONCURRENT, count.coerceIn(1, 3)).apply()
    }

    fun getSubtitleLang(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SUB_LANG, "en") ?: "en"

    fun setSubtitleLang(context: Context, lang: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_SUB_LANG, lang.ifBlank { "en" }).apply()
    }

    fun recordCompletedDownload(context: Context, bytes: Long) {
        val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        sp.edit()
            .putInt(KEY_STATS_COUNT, sp.getInt(KEY_STATS_COUNT, 0) + 1)
            .putLong(KEY_STATS_BYTES, sp.getLong(KEY_STATS_BYTES, 0L) + bytes.coerceAtLeast(0L))
            .apply()
    }

    fun getTotalDownloads(context: Context): Int =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_STATS_COUNT, 0)

    fun getTotalBytesSaved(context: Context): Long =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_STATS_BYTES, 0L)

    fun recordPeakSpeed(context: Context, speedLabel: String) {
        if (speedLabel.isBlank()) return
        val sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val cur = sp.getString(KEY_STATS_PEAK, "") ?: ""
        if (parseSpeedKbps(speedLabel) > parseSpeedKbps(cur)) {
            sp.edit().putString(KEY_STATS_PEAK, speedLabel).apply()
        }
    }

    fun getPeakSpeed(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_STATS_PEAK, "") ?: ""

    private fun parseSpeedKbps(raw: String): Double {
        val m = Regex("""([0-9.]+)\s*([KMG])""", RegexOption.IGNORE_CASE).find(raw) ?: return 0.0
        val v = m.groupValues[1].toDoubleOrNull() ?: return 0.0
        return when (m.groupValues[2].uppercase()) {
            "G" -> v * 1_000_000.0
            "M" -> v * 1_000.0
            else -> v
        }
    }

    fun getLastDismissedClip(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LAST_DISMISSED_CLIP, "") ?: ""

    fun setLastDismissedClip(context: Context, url: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_DISMISSED_CLIP, url)
            .apply()
    }
}

fun stableJobKey(url: String, options: MediaDownloadOptions): String {
    val raw = listOf(
        url.trim(),
        options.audioOnly,
        options.thumbnailOnly,
        options.quality.lowercase(),
        options.h264Compatible,
        options.isPlaylist,
        options.clipStart.trim(),
        options.clipEnd.trim(),
        options.embedSubs,
        options.skipSponsors
    ).joinToString("|")
    val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
    return digest.take(8).joinToString("") { "%02x".format(it) }
}

fun extractAllUrls(rawText: String): List<String> {
    val regex = Regex("""https?://[^\s<>"{}|\\^`\[\]]+""", RegexOption.IGNORE_CASE)
    return regex.findAll(rawText)
        .map { it.value.trimEnd('.', ',', ';', ')', ']') }
        .distinct()
        .toList()
}

fun isLikelyPlaylistUrl(url: String): Boolean {
    val lower = url.lowercase()
    return lower.contains("list=") || lower.contains("/playlist")
}

fun isLikelyAccountUrl(url: String): Boolean {
    val lower = url.lowercase()
    return when {
        (lower.contains("youtube.com/@") || lower.contains("youtube.com/channel/") || lower.contains("youtube.com/c/") || lower.contains("youtube.com/user/")) &&
            !lower.contains("/watch") && !lower.contains("/shorts/") -> true
        lower.contains("tiktok.com/@") && !lower.contains("/video/") -> true
        Regex("""instagram\.com/[A-Za-z0-9._]+/?(\?|$)""").containsMatchIn(lower) &&
            !lower.contains("/p/") && !lower.contains("/reel/") && !lower.contains("/stories/") -> true
        else -> false
    }
}

fun detectSupportedClipboardUrl(context: Context): String? {
    val cm = context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        ?: return null
    val text = runCatching {
        cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
    }.getOrNull()?.trim().orEmpty()
    if (text.isBlank()) return null
    val extracted = MediaLinkEngine.extractFirstUrl(text).trim()
    if (!extracted.startsWith("http://", true) && !extracted.startsWith("https://", true)) return null
    val inspected = MediaLinkEngine.inspectLink(extracted).getOrNull() ?: return null
    return when (inspected.platform) {
        MediaPlatform.YOUTUBE,
        MediaPlatform.TIKTOK,
        MediaPlatform.INSTAGRAM,
        MediaPlatform.TWITTER_X,
        MediaPlatform.FACEBOOK,
        MediaPlatform.REDDIT,
        MediaPlatform.DIRECT_FILE -> inspected.normalizedUrl
        MediaPlatform.OTHER_PAGE -> null
    }
}

data class AppUpdateInfo(
    val title: String,
    val detail: String,
    val url: String,
    val updateAvailable: Boolean
)

suspend fun checkGitHubUpdate(currentVersion: String): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
    runCatching {
        val repo = "muhammadnoumanfb-create/caliber-app"
        val relUrl = "https://api.github.com/repos/$repo/releases/latest"
        val relConn = (URL(relUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "CaliberAndroid/$currentVersion")
        }
        try {
            if (relConn.responseCode == 200) {
                val obj = JSONObject(relConn.inputStream.bufferedReader().readText())
                val tag = obj.optString("tag_name", "").trim()
                val htmlUrl = obj.optString("html_url", "https://github.com/$repo/releases")
                val newer = tag.isNotBlank() && !tag.equals(currentVersion, true) && !tag.equals("v$currentVersion", true)
                return@runCatching AppUpdateInfo(
                    title = if (newer) "New release: $tag" else "Up to date ($tag)",
                    detail = if (newer) "Tap to download the latest APK release from GitHub." else "You're running the latest published release.",
                    url = htmlUrl,
                    updateAvailable = newer
                )
            }
        } finally {
            relConn.disconnect()
        }

        val runsUrl = "https://api.github.com/repos/$repo/actions/runs?status=success&per_page=1"
        val runsConn = (URL(runsUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "CaliberAndroid/$currentVersion")
        }
        try {
            require(runsConn.responseCode == 200) { "GitHub returned HTTP ${runsConn.responseCode}." }
            val obj = JSONObject(runsConn.inputStream.bufferedReader().readText())
            val runs = obj.optJSONArray("workflow_runs") ?: JSONArray()
            if (runs.length() == 0) {
                return@runCatching AppUpdateInfo(
                    title = "No cloud builds found",
                    detail = "Push to GitHub Actions to generate an APK.",
                    url = "https://github.com/$repo/actions",
                    updateAvailable = false
                )
            }
            val latest = runs.getJSONObject(0)
            val runId = latest.optLong("id")
            val sha = latest.optString("head_sha").take(7)
            val htmlUrl = latest.optString("html_url", "https://github.com/$repo/actions")
            val created = latest.optString("created_at").take(10)
            AppUpdateInfo(
                title = "Latest cloud build #$runId ($sha)",
                detail = "Built on $created · Tap to open GitHub Actions and download Caliber-Debug-APK.",
                url = htmlUrl,
                updateAvailable = true
            )
        } finally {
            runsConn.disconnect()
        }
    }
}
