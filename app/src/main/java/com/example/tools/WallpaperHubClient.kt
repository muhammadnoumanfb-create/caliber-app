package com.example.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.max

data class RemoteWallpaper(
    val id: String,
    val title: String,
    val source: String,       // "Bing Daily" or "Wallhaven"
    val thumbUrl: String,
    val fullUrl: String,
    val resolution: String,
    val author: String = ""
)

object WallpaperHubClient {

    private const val BING_ENDPOINT =
        "https://www.bing.com/HPImageArchive.aspx?format=js&idx=0&n=8&mkt=en-US"
    private const val PREFS_NAME = "caliber_wallpaper_favorites"
    private const val KEY_FAVORITES = "favorites_json"

    val wallhavenCategories = listOf(
        "Toplist" to "",
        "Minimal" to "minimalist",
        "Nature" to "nature landscape",
        "Abstract" to "abstract gradient",
        "AMOLED" to "amoled dark",
        "Space" to "space nebula"
    )

    fun fetchBingDaily(): Result<List<RemoteWallpaper>> = runCatching {
        val body = httpGetText(BING_ENDPOINT)
        parseBingJson(body)
    }

    fun parseBingJson(json: String): List<RemoteWallpaper> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("images") ?: return emptyList()
        val list = mutableListOf<RemoteWallpaper>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val urlBase = obj.optString("urlbase").ifBlank { obj.optString("url").substringBefore("_") }
            if (urlBase.isBlank()) continue
            val fullUrl = "https://www.bing.com${urlBase}_UHD.jpg"
            val thumbUrl = "https://www.bing.com${urlBase}_1080x1920.jpg"
            val rawTitle = obj.optString("title").ifBlank {
                obj.optString("copyright").substringBefore("(").trim()
            }.ifBlank { "Bing Daily #${i + 1}" }
            val author = obj.optString("copyright").substringAfter("(", "").substringBefore(")").trim()
            val startDate = obj.optString("startdate", "$i")
            list += RemoteWallpaper(
                id = "bing_$startDate",
                title = rawTitle,
                source = "Bing Daily",
                thumbUrl = thumbUrl,
                fullUrl = fullUrl,
                resolution = "UHD / Portrait",
                author = author
            )
        }
        return list
    }

    fun fetchWallhaven(query: String, page: Int = 1): Result<List<RemoteWallpaper>> = runCatching {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val url = buildString {
            append("https://wallhaven.cc/api/v1/search?purity=100&categories=111")
            append("&ratios=9x16,9x19,10x16,portrait")
            append("&sorting=")
            append(if (query.isBlank()) "toplist" else "relevance")
            if (query.isNotBlank()) append("&q=").append(q)
            append("&page=").append(page.coerceAtLeast(1))
        }
        val body = httpGetText(url)
        parseWallhavenJson(body)
    }

    fun parseWallhavenJson(json: String): List<RemoteWallpaper> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("data") ?: return emptyList()
        val list = mutableListOf<RemoteWallpaper>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            val fullUrl = obj.optString("path")
            val thumbs = obj.optJSONObject("thumbs")
            val thumbUrl = thumbs?.optString("large").orEmpty().ifBlank {
                thumbs?.optString("small").orEmpty().ifBlank { fullUrl }
            }
            if (id.isBlank() || fullUrl.isBlank()) continue
            val res = obj.optString("resolution", "HD")
            val cat = obj.optString("category", "Wallpaper").replaceFirstChar { it.uppercase() }
            list += RemoteWallpaper(
                id = "wh_$id",
                title = "$cat · $id",
                source = "Wallhaven",
                thumbUrl = thumbUrl,
                fullUrl = fullUrl,
                resolution = res,
                author = obj.optString("file_type", "image/jpeg").substringAfter("/").uppercase()
            )
        }
        return list
    }

    fun downloadBitmap(urlString: String, maxDimension: Int = 2160): Result<Bitmap> = runCatching {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 25_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "CaliberAndroid/1.0")
        }
        try {
            val code = conn.responseCode
            require(code in 200..299) { "Server returned HTTP $code" }
            val bytes = conn.inputStream.use { it.readBytes() }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val maxSide = max(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (maxSide / sample > maxDimension) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                ?: throw IllegalStateException("Could not decode wallpaper image")
        } finally {
            conn.disconnect()
        }
    }

    private fun httpGetText(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 18_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "CaliberAndroid/1.0")
        }
        return try {
            val code = conn.responseCode
            require(code in 200..299) { "Feed returned HTTP $code. Check your internet connection." }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    // === Favorites Persistence (SharedPreferences, zero permissions) ===

    fun loadFavorites(context: Context): List<RemoteWallpaper> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FAVORITES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        RemoteWallpaper(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            source = o.optString("source"),
                            thumbUrl = o.optString("thumbUrl"),
                            fullUrl = o.optString("fullUrl"),
                            resolution = o.optString("resolution"),
                            author = o.optString("author")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun toggleFavorite(context: Context, item: RemoteWallpaper): List<RemoteWallpaper> {
        val current = loadFavorites(context).toMutableList()
        val idx = current.indexOfFirst { it.id == item.id }
        if (idx >= 0) current.removeAt(idx) else current.add(0, item)
        val arr = JSONArray()
        current.forEach { w ->
            arr.put(
                JSONObject().apply {
                    put("id", w.id)
                    put("title", w.title)
                    put("source", w.source)
                    put("thumbUrl", w.thumbUrl)
                    put("fullUrl", w.fullUrl)
                    put("resolution", w.resolution)
                    put("author", w.author)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FAVORITES, arr.toString())
            .apply()
        return current
    }
}
