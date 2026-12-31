package com.example.tools

import android.content.Context
import com.example.data.AppDatabase
import com.example.data.DownloadRecordEntity
import com.example.data.FavoriteToolEntity
import com.example.data.SavedSnippetEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single-file JSON backup & restore for Favorites, Vault snippets,
 * Download history, and Downloader preferences.
 */
object CaliberBackupHelper {

    suspend fun exportBackupJson(context: Context): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val db = AppDatabase.getInstance(context)
            val favs = db.toolDao().observeFavoriteIds().first()
            val snippets = db.toolDao().observeSnippets().first()
            val downloads = db.downloadDao().observeAll().first()
            val prefs = MediaDownloadPrefs.load(context)

            val root = JSONObject().apply {
                put("app", "Caliber")
                put("schema", 1)
                put("exportedAt", System.currentTimeMillis())
                put("favorites", JSONArray(favs))
                put("snippets", JSONArray().apply {
                    snippets.forEach { s ->
                        put(JSONObject().apply {
                            put("toolId", s.toolId)
                            put("title", s.title)
                            put("content", s.content)
                            put("createdAt", s.createdAt)
                        })
                    }
                })
                put("downloads", JSONArray().apply {
                    downloads.forEach { d ->
                        put(JSONObject().apply {
                            put("url", d.url)
                            put("title", d.title)
                            put("thumbnailUrl", d.thumbnailUrl ?: "")
                            put("fileName", d.fileName ?: "")
                            put("mediaStoreUri", d.mediaStoreUri ?: "")
                            put("sizeBytes", d.sizeBytes)
                            put("audioOnly", d.audioOnly)
                            put("quality", d.quality)
                            put("h264Compatible", d.h264Compatible)
                            put("status", d.status)
                            put("jobKey", d.jobKey)
                            put("createdAt", d.createdAt)
                            put("completedAt", d.completedAt ?: 0L)
                        })
                    }
                })
                put("prefs", JSONObject().apply {
                    put("audioOnly", prefs.audioOnly)
                    put("quality", prefs.quality)
                    put("h264Compatible", prefs.h264Compatible)
                    put("embedSubs", prefs.embedSubs)
                    put("skipSponsors", prefs.skipSponsors)
                    put("folder", MediaDownloadPrefs.getCustomFolder(context))
                    put("template", MediaDownloadPrefs.getFileNameTemplate(context).name)
                    put("maxConcurrent", MediaDownloadPrefs.getMaxConcurrent(context))
                    put("autoUpdate", MediaDownloadPrefs.isAutoUpdateEnabled(context))
                    put("subtitleLang", MediaDownloadPrefs.getSubtitleLang(context))
                })
            }
            root.toString(2)
        }
    }

    suspend fun importBackupJson(context: Context, jsonText: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject(jsonText)
            val db = AppDatabase.getInstance(context)
            var count = 0

            root.optJSONArray("favorites")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i)
                    if (id.isNotBlank()) {
                        db.toolDao().addFavorite(FavoriteToolEntity(id))
                        count++
                    }
                }
            }
            root.optJSONArray("snippets")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    db.toolDao().insertSnippet(
                        SavedSnippetEntity(
                            toolId = o.optString("toolId"),
                            title = o.optString("title"),
                            content = o.optString("content"),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                    count++
                }
            }
            root.optJSONArray("downloads")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val url = o.optString("url")
                    if (url.isNotBlank()) {
                        db.downloadDao().insert(
                            DownloadRecordEntity(
                                url = url,
                                title = o.optString("title", "Caliber Download"),
                                thumbnailUrl = o.optString("thumbnailUrl").takeIf { it.isNotBlank() },
                                fileName = o.optString("fileName").takeIf { it.isNotBlank() },
                                mediaStoreUri = o.optString("mediaStoreUri").takeIf { it.isNotBlank() },
                                sizeBytes = o.optLong("sizeBytes", 0L),
                                audioOnly = o.optBoolean("audioOnly", false),
                                quality = o.optString("quality", "best"),
                                h264Compatible = o.optBoolean("h264Compatible", false),
                                status = o.optString("status", "COMPLETED"),
                                jobKey = o.optString("jobKey", ""),
                                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                                completedAt = o.optLong("completedAt", 0L).takeIf { it > 0L }
                            )
                        )
                        count++
                    }
                }
            }
            root.optJSONObject("prefs")?.let { p ->
                MediaDownloadPrefs.save(
                    context,
                    MediaDownloadOptions(
                        audioOnly = p.optBoolean("audioOnly", false),
                        quality = p.optString("quality", "1080"),
                        h264Compatible = p.optBoolean("h264Compatible", false),
                        embedSubs = p.optBoolean("embedSubs", false),
                        skipSponsors = p.optBoolean("skipSponsors", false)
                    )
                )
                p.optString("folder").takeIf { it.isNotBlank() }?.let { MediaDownloadPrefs.setCustomFolder(context, it) }
                p.optString("template").takeIf { it.isNotBlank() }?.let {
                    runCatching { FileNameTemplate.valueOf(it) }.getOrNull()?.let { t -> MediaDownloadPrefs.setFileNameTemplate(context, t) }
                }
                if (p.has("maxConcurrent")) MediaDownloadPrefs.setMaxConcurrent(context, p.optInt("maxConcurrent", 3))
                if (p.has("autoUpdate")) MediaDownloadPrefs.setAutoUpdateEnabled(context, p.optBoolean("autoUpdate", true))
                p.optString("subtitleLang").takeIf { it.isNotBlank() }?.let { MediaDownloadPrefs.setSubtitleLang(context, it) }
            }
            "Restored $count items successfully!"
        }
    }
}
