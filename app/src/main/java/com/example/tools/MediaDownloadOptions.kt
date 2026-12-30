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

data class MediaDownloadOptions(
    val audioOnly: Boolean = false,
    val quality: String = "1080",
    val h264Compatible: Boolean = false,
    val isPlaylist: Boolean = false,
    val clipStart: String = "",
    val clipEnd: String = "",
    val embedSubs: Boolean = false,
    val skipSponsors: Boolean = false,
    val continuePartial: Boolean = false
) {
    fun shortLabel(): String = buildString {
        if (audioOnly) {
            append("Audio MP3")
        } else {
            append(if (quality.equals("best", true)) "Best MP4" else "${quality.removeSuffix("p")}p")
            if (h264Compatible) append(" H.264")
        }
        if (isPlaylist) append(" · Playlist")
        if (clipStart.isNotBlank() || clipEnd.isNotBlank()) append(" · Clip")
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

fun isLikelyPlaylistUrl(url: String): Boolean {
    val lower = url.lowercase()
    return lower.contains("list=") || lower.contains("/playlist")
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
        // Check GitHub Releases first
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

        // Fallback: latest successful GitHub Actions APK build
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
