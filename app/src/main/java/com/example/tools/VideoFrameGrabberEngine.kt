package com.example.tools

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class VideoFrameInfo(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val thumbnails: List<Bitmap>
)

/**
 * Offline 4K Video Frame Grabber powered by native Android [MediaMetadataRetriever].
 * Extracts exact full-resolution frames and saves lossless PNG or high-quality JPEG (98%)
 * directly to Pictures/CaliberFrames so they show up immediately in Gallery.
 */
object VideoFrameGrabberEngine {

    const val FRAME_STEP_US: Long = 33_333L // ~30 fps single-frame step

    suspend fun loadVideoInfo(context: Context, uri: Uri): Result<VideoFrameInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val durationMs = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                    ?.coerceAtLeast(0L) ?: 0L
                val rawWidth = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 0
                val rawHeight = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 0
                val rotation = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0

                val (width, height) = if (rotation == 90 || rotation == 270) {
                    rawHeight to rawWidth
                } else {
                    rawWidth to rawHeight
                }

                val targetThumbWidth = 160
                val targetThumbHeight = if (width > 0 && height > 0) {
                    ((height.toFloat() / width.toFloat()) * targetThumbWidth).toInt().coerceIn(90, 280)
                } else {
                    90
                }

                val thumbs = mutableListOf<Bitmap>()
                val count = 8
                val durationUs = durationMs * 1000L
                for (i in 0 until count) {
                    val timeUs = if (durationUs > 0L) {
                        ((durationUs * i) / count.coerceAtLeast(1)).coerceIn(0L, durationUs)
                    } else {
                        0L
                    }
                    val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        retriever.getScaledFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            targetThumbWidth,
                            targetThumbHeight
                        )
                    } else {
                        retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { full ->
                            Bitmap.createScaledBitmap(full, targetThumbWidth, targetThumbHeight, true).also {
                                if (it != full) full.recycle()
                            }
                        }
                    }
                    if (bmp != null) thumbs.add(bmp)
                }

                VideoFrameInfo(
                    durationMs = durationMs,
                    width = width,
                    height = height,
                    thumbnails = thumbs
                )
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    suspend fun extractExactFrame(context: Context, uri: Uri, timeUs: Long): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.getFrameAtTime(timeUs.coerceAtLeast(0L), MediaMetadataRetriever.OPTION_CLOSEST)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun saveFrameToGallery(
        context: Context,
        bitmap: Bitmap,
        format: String = "PNG"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val isJpeg = format.equals("JPG", ignoreCase = true) || format.equals("JPEG", ignoreCase = true)
            val ext = if (isJpeg) "jpg" else "png"
            val mime = if (isJpeg) "image/jpeg" else "image/png"
            val compressFormat = if (isJpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
            val quality = if (isJpeg) 98 else 100
            val fileName = "CaliberFrame_${System.currentTimeMillis()}.$ext"

            val publicDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "CaliberFrames"
            )
            val destFile = File(publicDir, fileName)

            // Try MediaStore first on Android 10+ (scoped-storage safe, zero permission prompts)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/CaliberFrames")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Could not create Gallery entry.")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        check(bitmap.compress(compressFormat, quality, out)) { "Failed to encode frame." }
                    } ?: error("Could not open Gallery output stream.")
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (t: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw t
                }
                return@runCatching destFile
            }

            if (!publicDir.exists()) publicDir.mkdirs()
            FileOutputStream(destFile).use { out ->
                check(bitmap.compress(compressFormat, quality, out)) { "Failed to encode frame." }
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(destFile.absolutePath),
                arrayOf(mime),
                null
            )
            destFile
        }
    }

    fun formatTimestampMs(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSec = safe / 1000L
        val millis = safe % 1000L
        val minutes = totalSec / 60L
        val seconds = totalSec % 60L
        val hours = minutes / 60L
        return if (hours > 0L) {
            "%d:%02d:%02d.%03d".format(hours, minutes % 60L, seconds, millis)
        } else {
            "%02d:%02d.%03d".format(minutes, seconds, millis)
        }
    }
}
