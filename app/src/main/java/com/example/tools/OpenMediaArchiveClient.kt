package com.example.tools

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

enum class ArchiveMediaType(val label: String, val queryFilter: String) {
    VIDEO("Videos", "movies"),
    AUDIO("Audio", "audio")
}

data class ArchiveItem(
    val identifier: String,
    val title: String,
    val creator: String,
    val mediaType: ArchiveMediaType,
    val thumbUrl: String,
    val downloads: Long
)

data class ArchiveDownloadFile(
    val fileName: String,
    val downloadUrl: String,
    val format: String,
    val sizeBytes: Long
)

/**
 * Keyless public-domain & Creative Commons media client backed by Internet Archive.
 * Zero API keys, zero custom server required.
 */
object OpenMediaArchiveClient {

    val quickTopics: List<Pair<String, String>> = listOf(
        "Trending" to "",
        "Nature" to "nature",
        "Space" to "nasa space",
        "Music" to "music instrumental",
        "Lo-Fi" to "lofi beats",
        "Vintage" to "vintage classic",
        "Sound FX" to "sound effects",
        "Documentary" to "documentary"
    )

    private val videoExts = setOf("mp4", "m4v", "webm", "mov")
    private val audioExts = setOf("mp3", "m4a", "wav", "ogg", "flac")

    fun search(
        query: String,
        type: ArchiveMediaType,
        rows: Int = 16
    ): Result<List<ArchiveItem>> = runCatching {
        val base = buildString {
            append("mediatype:(").append(type.queryFilter).append(")")
            val q = query.trim()
            if (q.isNotBlank()) {
                val safe = q.replace(Regex("[\"()\\\\]"), " ").trim()
                append(" AND (title:(").append(safe).append(") OR subject:(").append(safe).append("))")
            }
            if (type == ArchiveMediaType.VIDEO) {
                append(" AND format:(\"MPEG4\" OR \"h.264\")")
            } else {
                append(" AND format:(\"VBR MP3\" OR \"MP3\" OR \"FLAC\" OR \"WAVE\")")
            }
        }
        val encoded = URLEncoder.encode(base, "UTF-8")
        val url = "https://archive.org/advancedsearch.php?q=$encoded" +
            "&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=downloads" +
            "&sort[]=downloads+desc&rows=${rows.coerceIn(4, 30)}&page=1&output=json"
        val body = httpGet(url)
        parseSearchJson(body, type)
    }

    fun parseSearchJson(json: String, type: ArchiveMediaType): List<ArchiveItem> {
        val root = JSONObject(json)
        val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
        return buildList {
            for (i in 0 until docs.length()) {
                val d = docs.optJSONObject(i) ?: continue
                val id = d.optString("identifier").trim()
                if (id.isBlank()) continue
                val title = d.optString("title").trim().ifBlank { id }
                val rawCreator = d.opt("creator")
                val creator = when (rawCreator) {
                    is org.json.JSONArray -> rawCreator.optString(0).ifBlank { "Internet Archive" }
                    is String -> rawCreator.ifBlank { "Internet Archive" }
                    else -> "Internet Archive"
                }
                add(
                    ArchiveItem(
                        identifier = id,
                        title = title,
                        creator = creator,
                        mediaType = type,
                        thumbUrl = "https://archive.org/services/img/$id",
                        downloads = d.optLong("downloads", 0L)
                    )
                )
            }
        }
    }

    fun fetchDownloadFiles(item: ArchiveItem): Result<List<ArchiveDownloadFile>> = runCatching {
        val url = "https://archive.org/metadata/${URLEncoder.encode(item.identifier, "UTF-8")}"
        val body = httpGet(url)
        parseMetadataJson(item.identifier, body, item.mediaType)
    }

    fun parseMetadataJson(identifier: String, json: String, type: ArchiveMediaType): List<ArchiveDownloadFile> {
        val root = JSONObject(json)
        val files = root.optJSONArray("files") ?: return emptyList()
        val allowed = if (type == ArchiveMediaType.VIDEO) videoExts else audioExts
        val result = mutableListOf<ArchiveDownloadFile>()
        for (i in 0 until files.length()) {
            val f = files.optJSONObject(i) ?: continue
            val name = f.optString("name").trim()
            if (name.isBlank() || name.endsWith("_thumb.mp4", true)) continue
            val ext = name.substringAfterLast('.', "").lowercase()
            if (ext !in allowed) continue
            val size = f.optString("size").toLongOrNull() ?: f.optLong("size", 0L)
            val encodedName = name.split('/').joinToString("/") { part ->
                URLEncoder.encode(part, "UTF-8").replace("+", "%20")
            }
            result += ArchiveDownloadFile(
                fileName = name.substringAfterLast('/'),
                downloadUrl = "https://archive.org/download/$identifier/$encodedName",
                format = ext.uppercase(),
                sizeBytes = size
            )
        }
        return result.sortedWith(
            compareByDescending<ArchiveDownloadFile> {
                when (it.format) {
                    "MP4", "MP3" -> 2
                    "M4A", "WEBM", "WAV" -> 1
                    else -> 0
                }
            }.thenBy { if (it.sizeBytes > 0) it.sizeBytes else Long.MAX_VALUE }
        ).take(8)
    }

    private fun httpGet(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 14_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "CaliberAndroid/1.0")
        }
        return try {
            val code = conn.responseCode
            require(code in 200..299) { "Archive returned HTTP $code. Check your internet connection." }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
