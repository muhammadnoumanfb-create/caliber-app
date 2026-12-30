package com.example.tools

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min

data class LocalMediaInfo(
    val uri: Uri,
    val title: String,
    val durationSec: Float,
    val width: Int,
    val height: Int,
    val audioMime: String?,
    val sampleRate: Int,
    val channelCount: Int,
    val thumbnail: Bitmap?
)

data class ExtractedAudioResult(
    val file: File,
    val mimeType: String,
    val durationSec: Float,
    val usedLosslessMux: Boolean
)

sealed interface RingtoneSetResult {
    data class Applied(val message: String) : RingtoneSetResult
    data object NeedsWriteSettingsPermission : RingtoneSetResult
    data class Failed(val reason: String) : RingtoneSetResult
}

/**
 * Offline native Android Video-to-Audio Extractor & Smart Ringtone Trimmer.
 * Uses zero-loss [MediaExtractor] + [MediaMuxer] for AAC/M4A tracks, with automatic
 * WAV fallback via [AudioDspEngine] for non-MP4-muxable codecs.
 */
object LocalVideoAudioExtractor {

    suspend fun inspectLocalMedia(context: Context, uri: Uri): Result<LocalMediaInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                var title = "Local Video"
                var durationMs = 0L
                var width = 0
                var height = 0
                var thumb: Bitmap? = null
                try {
                    retriever.setDataSource(context, uri)
                    title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        ?.takeIf { it.isNotBlank() }
                        ?: queryDisplayName(context, uri)
                        ?: "Local Video"
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                        ?.toIntOrNull() ?: 0
                    height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                        ?.toIntOrNull() ?: 0
                    thumb = runCatching {
                        retriever.getFrameAtTime((durationMs * 500L).coerceAtLeast(0L), MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }.getOrNull()
                } finally {
                    runCatching { retriever.release() }
                }

                var audioMime: String? = null
                var sampleRate = 0
                var channels = 0
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(context, uri, null)
                    val trackIdx = findAudioTrack(extractor)
                    if (trackIdx >= 0) {
                        val fmt = extractor.getTrackFormat(trackIdx)
                        audioMime = fmt.getString(MediaFormat.KEY_MIME)
                        sampleRate = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 0
                        channels = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 0
                        if (durationMs <= 0L && fmt.containsKey(MediaFormat.KEY_DURATION)) {
                            durationMs = fmt.getLong(MediaFormat.KEY_DURATION) / 1000L
                        }
                    }
                } finally {
                    extractor.release()
                }

                LocalMediaInfo(
                    uri = uri,
                    title = title,
                    durationSec = (durationMs / 1000f).coerceAtLeast(0f),
                    width = width,
                    height = height,
                    audioMime = audioMime,
                    sampleRate = sampleRate,
                    channelCount = channels,
                    thumbnail = thumb
                )
            }
        }

    /**
     * Scans the video's audio energy using [AudioDspEngine] to find the loudest/best hook window.
     */
    suspend fun smartDetectBestClip(
        context: Context,
        uri: Uri,
        durationSec: Float,
        clipLengthSec: Float = 30f
    ): Pair<Float, Float> = withContext(Dispatchers.IO) {
        val targetLen = clipLengthSec.coerceAtMost(durationSec.coerceAtLeast(1f))
        if (durationSec <= targetLen + 0.5f) {
            return@withContext 0f to durationSec.coerceAtLeast(1f)
        }
        val decoded = AudioDspEngine.decodeAudioUri(context, uri)
        decoded.fold(
            onSuccess = { track ->
                AudioDspEngine.findBestWindow(track.samples, track.sampleRate, targetLen)
            },
            onFailure = {
                // Safe midpoint heuristic if codec can't be decoded directly
                val start = ((durationSec - targetLen) * 0.35f).coerceAtLeast(0f)
                start to (start + targetLen).coerceAtMost(durationSec)
            }
        )
    }

    /**
     * Extracts & trims the audio track from a local video or audio URI using native
     * [MediaExtractor] + [MediaMuxer] (lossless M4A). Falls back cleanly to WAV if the
     * source track is not directly MP4-muxable.
     */
    suspend fun extractAndTrimAudio(
        context: Context,
        uri: Uri,
        startSec: Float,
        endSec: Float,
        onProgress: (Float) -> Unit
    ): Result<ExtractedAudioResult> = withContext(Dispatchers.IO) {
        runCatching {
            val safeStart = startSec.coerceAtLeast(0f)
            val safeEnd = max(safeStart + 0.5f, endSec)
            val startUs = (safeStart * 1_000_000L).toLong()
            val endUs = (safeEnd * 1_000_000L).toLong()
            val spanUs = (endUs - startUs).coerceAtLeast(1L)

            val outDir = File(context.cacheDir, "shared_audio").apply { mkdirs() }
            // Attempt lossless MediaExtractor -> MediaMuxer first (AAC/MP4-compatible)
            val muxAttempt = runCatching {
                val outFile = File(outDir, "caliber_extract_${System.currentTimeMillis()}.m4a")
                val extractor = MediaExtractor()
                var muxer: MediaMuxer? = null
                try {
                    extractor.setDataSource(context, uri, null)
                    val audioIdx = findAudioTrack(extractor)
                    require(audioIdx >= 0) { "This video has no audio track." }
                    val format = extractor.getTrackFormat(audioIdx)
                    val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    require(mime == MediaFormat.MIMETYPE_AUDIO_AAC) { "Non-AAC track ($mime)" }

                    extractor.selectTrack(audioIdx)
                    extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

                    val maxInput = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(64 * 1024)
                    } else 256 * 1024
                    val buffer = ByteBuffer.allocate(maxInput)
                    val info = MediaCodec.BufferInfo()

                    muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                    val muxTrack = muxer.addTrack(format)
                    muxer.start()

                    var firstPtsUs = -1L
                    var lastRelUs = 0L
                    while (true) {
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) break
                        val pts = extractor.sampleTime
                        if (pts < 0) break
                        if (pts < startUs) {
                            extractor.advance()
                            continue
                        }
                        if (pts > endUs) break
                        if (firstPtsUs < 0L) firstPtsUs = pts
                        val relPts = (pts - firstPtsUs).coerceAtLeast(0L)
                        lastRelUs = relPts
                        info.offset = 0
                        info.size = size
                        info.presentationTimeUs = relPts
                        info.flags = extractor.sampleFlags
                        muxer.writeSampleData(muxTrack, buffer, info)
                        onProgress((relPts.toFloat() / spanUs.toFloat()).coerceIn(0f, 0.99f))
                        extractor.advance()
                    }
                    require(lastRelUs > 100_000L || outFile.length() > 1024L) { "Empty audio trim." }
                    muxer.stop()
                    muxer.release()
                    muxer = null
                    onProgress(1f)
                    ExtractedAudioResult(
                        file = outFile,
                        mimeType = "audio/mp4",
                        durationSec = max(0.5f, lastRelUs / 1_000_000f),
                        usedLosslessMux = true
                    )
                } catch (t: Throwable) {
                    runCatching { muxer?.release() }
                    runCatching { outFile.delete() }
                    throw t
                } finally {
                    extractor.release()
                }
            }

            if (muxAttempt.isSuccess) return@runCatching muxAttempt.getOrThrow()

            // Fallback: decode with AudioDspEngine -> trim -> crisp WAV
            onProgress(0.25f)
            val track = AudioDspEngine.decodeAudioUri(context, uri).getOrThrow()
            onProgress(0.60f)
            val processed = AudioDspEngine.processAudio(
                track,
                AudioEditParams(
                    startSec = safeStart,
                    endSec = min(safeEnd, track.durationSec),
                    fadeInSec = 0.08f,
                    fadeOutSec = 0.25f,
                    normalize = true
                )
            )
            val wavBytes = AudioDspEngine.encodeStereoWavBytes(processed.left, processed.right, processed.sampleRate)
            val wavFile = File(outDir, "caliber_extract_${System.currentTimeMillis()}.wav")
            FileOutputStream(wavFile).use { it.write(wavBytes) }
            onProgress(1f)
            ExtractedAudioResult(
                file = wavFile,
                mimeType = "audio/wav",
                durationSec = processed.durationSec,
                usedLosslessMux = false
            )
        }
    }

    fun saveExtractedToMediaStore(
        context: Context,
        result: ExtractedAudioResult,
        displayPrefix: String,
        asRingtone: Boolean
    ): Result<Uri> = runCatching {
        val ext = result.file.extension.ifBlank { if (result.usedLosslessMux) "m4a" else "wav" }
        val safe = displayPrefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "caliber_clip" }
        val fileName = "${safe}_${System.currentTimeMillis()}.$ext"
        val relDir = if (asRingtone) "${Environment.DIRECTORY_RINGTONES}/CaliberStudio"
        else "${Environment.DIRECTORY_MUSIC}/CaliberStudio"

        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Audio.Media.TITLE, safe.replace('_', ' '))
            put(MediaStore.Audio.Media.MIME_TYPE, result.mimeType)
            put(MediaStore.Audio.Media.IS_RINGTONE, if (asRingtone) 1 else 0)
            put(MediaStore.Audio.Media.IS_MUSIC, if (asRingtone) 0 else 1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Audio.Media.RELATIVE_PATH, relDir)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create MediaStore audio entry.")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(result.file).use { input -> input.copyTo(out) }
            } ?: error("Could not open audio output stream.")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    fun trySetAsRingtone(context: Context, audioUri: Uri): RingtoneSetResult {
        if (!Settings.System.canWrite(context)) {
            return RingtoneSetResult.NeedsWriteSettingsPermission
        }
        return runCatching {
            RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, audioUri)
            RingtoneSetResult.Applied("Phone ringtone updated!")
        }.getOrElse {
            RingtoneSetResult.Failed(it.localizedMessage ?: "Could not update default ringtone.")
        }
    }

    fun openWriteSettingsScreen(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        runCatching { context.startActivity(intent) }
    }

    fun openSystemRingtonePicker(context: Context, currentUri: Uri? = null) {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose Caliber Ringtone")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            if (currentUri != null) {
                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentUri)
            }
        }
        runCatching { context.startActivity(intent) }
    }

    fun shareExtractedAudio(context: Context, result: ExtractedAudioResult): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", result.file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = result.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Extracted Audio"))
    }

    fun formatSec(sec: Float): String {
        val total = sec.toInt().coerceAtLeast(0)
        return "%d:%02d".format(total / 60, total % 60)
    }

    private fun findAudioTrack(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) return i
        }
        return -1
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.substringBeforeLast('.') else null
        }
    }.getOrNull()
}
