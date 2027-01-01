package com.example.tools

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

data class VideoCompressionResult(
    val outputName: String,
    val outputUri: String,
    val originalBytes: Long,
    val compressedBytes: Long,
    val durationSec: Double
)

data class MediaFolderStat(
    val label: String,
    val fileCount: Int,
    val totalBytes: Long
)

data class DuplicateMediaGroup(
    val sizeBytes: Long,
    val hashShort: String,
    val items: List<ScannedMediaItem>
)

data class ScannedMediaItem(
    val name: String,
    val folder: String,
    val sizeBytes: Long,
    val uriString: String,
    val isMediaStore: Boolean
)

data class StorageScanReport(
    val folders: List<MediaFolderStat>,
    val totalBytes: Long,
    val totalFiles: Int,
    val duplicates: List<DuplicateMediaGroup>,
    val tempBytes: Long
)

enum class AudioFxMode(val label: String, val subtitle: String, val ext: String, val mime: String) {
    LOSSLESS_COPY("Lossless Extract (M4A/AAC)", "Best quality copy / clean 256k AAC audio", "m4a", "audio/mp4"),
    LOSSLESS_FLAC("Lossless Studio (FLAC)", "Uncompressed studio-grade lossless audio", "flac", "audio/flac"),
    LOSSLESS_WAV("Lossless PCM (WAV)", "Raw uncompressed 44.1kHz stereo WAV", "wav", "audio/wav"),
    HIGH_MP3("Max Quality MP3 (320k)", "Universal 320 kbps CBR MP3", "mp3", "audio/mpeg"),
    NOISE_REMOVER("Noise Remover (Clean Voice)", "Cuts hum, hiss, fan & wind + levels volume", "m4a", "audio/mp4"),
    VOCAL_REMOVER("Vocal Remover (Karaoke)", "Reduces centered vocals, keeps stereo music", "m4a", "audio/mp4"),
    MUSIC_REMOVER("Music Remover (Voice Only)", "Isolates speech/dialogue & attenuates music", "m4a", "audio/mp4")
}

enum class VideoLoopMode(val label: String, val subtitle: String) {
    BOOMERANG("Boomerang Loop", "Smooth forward + reverse replay"),
    REVERSE("Reverse Video", "Plays clip completely backwards"),
    SPEED_025("0.25× Ultra Slow-Mo", "4× slower cinematic motion"),
    SPEED_05("0.5× Smooth Slow-Mo", "2× slower with smooth audio"),
    SPEED_15("1.5× Fast", "Brisk pace with natural pitch"),
    SPEED_2("2× Fast Forward", "Double speed edit"),
    SPEED_4("4× Timelapse", "Ultra-fast hyperlapse speed")
}

/**
 * Bundled FFmpeg & MediaStore toolkit for Caliber v10 offline creator tools.
 * Zero extra dependencies, 100% on-device.
 */
object VideoToolsEngine {

    private fun ffmpegEnv(appContext: Context): Map<String, String> {
        val base = File(appContext.noBackupFilesDir, "youtubedl-android")
        val ffmpegLibDir = File(base, "packages/ffmpeg/usr/lib").absolutePath
        val pythonLibDir = File(base, "packages/python/usr/lib").absolutePath
        return mapOf("LD_LIBRARY_PATH" to "$ffmpegLibDir:$pythonLibDir")
    }

    private fun ffmpegBinary(appContext: Context): File =
        File(appContext.applicationInfo.nativeLibraryDir, "libffmpeg.so")

    private fun copyUriToTemp(context: Context, uri: Uri, ext: String, dir: File): File {
        val outFile = File(dir, "in_${UUID.randomUUID()}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { out -> input.copyTo(out, 64 * 1024) }
        } ?: error("Could not open selected media file.")
        return outFile
    }

    private fun runFfmpeg(context: Context, args: List<String>) {
        YoutubeDlMediaEngine.preWarm(context)
        val bin = ffmpegBinary(context)
        check(bin.exists()) { "FFmpeg engine not initialized yet. Open Media Link Studio once and retry." }
        val cmd = mutableListOf(bin.absolutePath, "-y")
        cmd.addAll(args)
        val pb = ProcessBuilder(cmd)
        pb.environment().putAll(ffmpegEnv(context))
        pb.redirectErrorStream(true)
        val proc = pb.start()
        val log = proc.inputStream.bufferedReader().readText()
        val code = proc.waitFor()
        if (code != 0) {
            val tail = log.lines().filter { it.isNotBlank() }.takeLast(4).joinToString(" ").trim()
            error("FFmpeg failed ($code): $tail")
        }
    }

    private fun hasAudioTrack(context: Context, uri: Uri): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
        } catch (_: Exception) {
            false
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun getVideoDurationSec(context: Context, uri: Uri): Double {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            (ms / 1000.0).coerceAtLeast(0.5)
        } catch (_: Exception) {
            1.0
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun publishOutput(
        context: Context,
        source: File,
        displayName: String,
        mime: String,
        baseDir: String,
        subFolder: String
    ): String {
        val rel = "$baseDir/$subFolder"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = when {
                mime.startsWith("image/") -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                mime.startsWith("audio/") -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                else -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, rel)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(collection, values) ?: error("Could not save to $rel.")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(source).use { input -> input.copyTo(out, 64 * 1024) }
                } ?: error("Could not write MediaStore output.")
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
            return uri.toString()
        }
        val destDir = File(Environment.getExternalStoragePublicDirectory(baseDir), subFolder).apply { mkdirs() }
        val dest = File(destDir, displayName)
        FileInputStream(source).use { input ->
            FileOutputStream(dest).use { out -> input.copyTo(out, 64 * 1024) }
        }
        return Uri.fromFile(dest).toString()
    }

    /** Compresses any video to hit approximately [targetMb] megabytes using exact bitrate math. */
    suspend fun compressVideoToTargetSize(
        context: Context,
        sourceUri: Uri,
        targetMb: Int,
        scaleWidth: Int = 0
    ): Result<VideoCompressionResult> = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "compress_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            runCatching {
                val input = copyUriToTemp(context, sourceUri, "mp4", workDir)
                val originalBytes = input.length()
                val durationSec = getVideoDurationSec(context, sourceUri)
                val audioPresent = hasAudioTrack(context, sourceUri)
                val audioKbps = if (audioPresent) 96 else 0
                // Leave ~6% headroom for MP4 container overhead
                val targetTotalKbps = ((targetMb * 8192.0 * 0.94) / durationSec).toInt()
                val videoKbps = (targetTotalKbps - audioKbps).coerceIn(180, 12000)

                val outName = "Caliber_compressed_${targetMb}MB_${System.currentTimeMillis()}.mp4"
                val outFile = File(workDir, outName)
                val args = mutableListOf(
                    "-i", input.absolutePath,
                    "-c:v", "libx264",
                    "-preset", "veryfast",
                    "-b:v", "${videoKbps}k",
                    "-maxrate", "${(videoKbps * 1.25).toInt()}k",
                    "-bufsize", "${videoKbps * 2}k",
                    "-pix_fmt", "yuv420p",
                    "-movflags", "+faststart"
                )
                if (scaleWidth > 0) {
                    args.addAll(listOf("-vf", "scale='min($scaleWidth,iw)':-2"))
                }
                if (audioPresent) {
                    args.addAll(listOf("-c:a", "aac", "-b:a", "${audioKbps}k"))
                } else {
                    args.add("-an")
                }
                args.add(outFile.absolutePath)

                runFfmpeg(context, args)
                check(outFile.exists() && outFile.length() > 0L) { "Compression produced an empty file." }
                val savedUri = publishOutput(context, outFile, outName, "video/mp4", Environment.DIRECTORY_MOVIES, "Caliber")
                VideoCompressionResult(
                    outputName = outName,
                    outputUri = savedUri,
                    originalBytes = originalBytes,
                    compressedBytes = outFile.length(),
                    durationSec = durationSec
                )
            }
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    /** Creates Boomerang, Reverse, Slow-Mo, or Timelapse edits offline via bundled FFmpeg. */
    suspend fun processVideoSpeedLoop(
        context: Context,
        sourceUri: Uri,
        mode: VideoLoopMode
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "vfx_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            runCatching {
                val input = copyUriToTemp(context, sourceUri, "mp4", workDir)
                val audioPresent = hasAudioTrack(context, sourceUri)
                val outName = "Caliber_${mode.name.lowercase()}_${System.currentTimeMillis()}.mp4"
                val outFile = File(workDir, outName)
                val args = when (mode) {
                    VideoLoopMode.BOOMERANG -> listOf(
                        "-i", input.absolutePath,
                        "-t", "10",
                        "-filter_complex", "[0:v]split[f][r];[r]reverse[rev];[f][rev]concat=n=2:v=1:a=0[v]",
                        "-map", "[v]", "-an",
                        "-c:v", "libx264", "-preset", "veryfast", "-pix_fmt", "yuv420p", "-movflags", "+faststart",
                        outFile.absolutePath
                    )
                    VideoLoopMode.REVERSE -> {
                        val a = mutableListOf("-i", input.absolutePath, "-vf", "reverse")
                        if (audioPresent) a.addAll(listOf("-af", "areverse", "-c:a", "aac", "-b:a", "128k"))
                        else a.add("-an")
                        a.addAll(listOf("-c:v", "libx264", "-preset", "veryfast", "-pix_fmt", "yuv420p", "-movflags", "+faststart", outFile.absolutePath))
                        a
                    }
                    else -> {
                        val speed = when (mode) {
                            VideoLoopMode.SPEED_025 -> 0.25
                            VideoLoopMode.SPEED_05 -> 0.5
                            VideoLoopMode.SPEED_15 -> 1.5
                            VideoLoopMode.SPEED_2 -> 2.0
                            VideoLoopMode.SPEED_4 -> 4.0
                            else -> 1.0
                        }
                        val pts = 1.0 / speed
                        val atempoChain = buildAtempoFilter(speed)
                        val a = mutableListOf("-i", input.absolutePath, "-vf", "setpts=${"%.4f".format(pts)}*PTS")
                        if (audioPresent) a.addAll(listOf("-af", atempoChain, "-c:a", "aac", "-b:a", "128k"))
                        else a.add("-an")
                        a.addAll(listOf("-c:v", "libx264", "-preset", "veryfast", "-pix_fmt", "yuv420p", "-movflags", "+faststart", outFile.absolutePath))
                        a
                    }
                }
                runFfmpeg(context, args)
                check(outFile.exists() && outFile.length() > 0L) { "Video export failed." }
                val uri = publishOutput(context, outFile, outName, "video/mp4", Environment.DIRECTORY_MOVIES, "Caliber")
                outName to uri
            }
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    private fun buildAtempoFilter(speed: Double): String {
        val parts = mutableListOf<String>()
        var rem = speed
        while (rem < 0.5) {
            parts.add("atempo=0.5")
            rem /= 0.5
        }
        while (rem > 2.0) {
            parts.add("atempo=2.0")
            rem /= 2.0
        }
        parts.add("atempo=${"%.4f".format(rem)}")
        return parts.joinToString(",")
    }

    /** Lossless video→audio extraction + DSP noise/vocal/music removal via bundled FFmpeg. */
    suspend fun processAudioStudio(
        context: Context,
        sourceUri: Uri,
        mode: AudioFxMode,
        strength: Float = 0.7f
    ): Result<Pair<String, Long>> = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "afxs_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            runCatching {
                val input = copyUriToTemp(context, sourceUri, "media", workDir)
                val outName = "Caliber_${mode.name.lowercase()}_${System.currentTimeMillis()}.${mode.ext}"
                val outFile = File(workDir, outName)
                val nfDb = (-12 - (strength.coerceIn(0f, 1f) * 20)).toInt()

                val args = when (mode) {
                    AudioFxMode.LOSSLESS_COPY -> listOf(
                        "-i", input.absolutePath, "-vn", "-c:a", "aac", "-b:a", "256k", "-movflags", "+faststart", outFile.absolutePath
                    )
                    AudioFxMode.LOSSLESS_FLAC -> listOf(
                        "-i", input.absolutePath, "-vn", "-c:a", "flac", outFile.absolutePath
                    )
                    AudioFxMode.LOSSLESS_WAV -> listOf(
                        "-i", input.absolutePath, "-vn", "-c:a", "pcm_s16le", "-ar", "44100", outFile.absolutePath
                    )
                    AudioFxMode.HIGH_MP3 -> listOf(
                        "-i", input.absolutePath, "-vn", "-c:a", "libmp3lame", "-b:a", "320k", outFile.absolutePath
                    )
                    AudioFxMode.NOISE_REMOVER -> listOf(
                        "-i", input.absolutePath, "-vn",
                        "-af", "highpass=f=80,lowpass=f=12000,afftdn=nf=$nfDb,loudnorm=I=-16:TP=-1.5:LRA=11",
                        "-c:a", "aac", "-b:a", "256k", outFile.absolutePath
                    )
                    AudioFxMode.VOCAL_REMOVER -> listOf(
                        "-i", input.absolutePath, "-vn",
                        "-af", "pan=stereo|c0=c0-c1|c1=c1-c0,highpass=f=60,loudnorm=I=-16:TP=-1.5:LRA=11",
                        "-c:a", "aac", "-b:a", "256k", outFile.absolutePath
                    )
                    AudioFxMode.MUSIC_REMOVER -> listOf(
                        "-i", input.absolutePath, "-vn",
                        "-af", "pan=mono|c0=0.5*c0+0.5*c1,highpass=f=180,lowpass=f=3600,afftdn=nf=$nfDb,loudnorm=I=-16:TP=-1.5:LRA=11",
                        "-c:a", "aac", "-b:a", "256k", outFile.absolutePath
                    )
                }

                // For Lossless M4A try direct stream copy first when source is already MP4/M4A/AAC
                if (mode == AudioFxMode.LOSSLESS_COPY) {
                    val copyTry = runCatching {
                        runFfmpeg(context, listOf("-i", input.absolutePath, "-vn", "-c:a", "copy", "-movflags", "+faststart", outFile.absolutePath))
                    }
                    if (copyTry.isFailure || !outFile.exists() || outFile.length() == 0L) {
                        runFfmpeg(context, args)
                    }
                } else {
                    runFfmpeg(context, args)
                }
                check(outFile.exists() && outFile.length() > 0L) { "Audio processing failed — source may not contain an audio track." }
                publishOutput(context, outFile, outName, mode.mime, Environment.DIRECTORY_MUSIC, "Caliber")
                outName to outFile.length()
            }
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }
}

object StorageAnalyzerEngine {

    private fun queryCollection(
        context: Context,
        collection: Uri,
        pathContains: String,
        label: String
    ): List<ScannedMediaItem> {
        val list = mutableListOf<ScannedMediaItem>()
        val proj = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.RELATIVE_PATH
        )
        runCatching {
            context.contentResolver.query(collection, proj, null, null, null)?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val relCol = c.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                while (c.moveToNext()) {
                    val rel = if (relCol >= 0) c.getString(relCol).orEmpty() else ""
                    if (rel.contains(pathContains, ignoreCase = true)) {
                        val id = c.getLong(idCol)
                        val name = c.getString(nameCol).orEmpty()
                        val size = c.getLong(sizeCol).coerceAtLeast(0L)
                        val uri = ContentUris.withAppendedId(collection, id)
                        list.add(ScannedMediaItem(name, label, size, uri.toString(), true))
                    }
                }
            }
        }
        return list
    }

    private fun sha256Uri(context: Context, uri: Uri): String? = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(32 * 1024)
        context.contentResolver.openInputStream(uri)?.use { input ->
            var read = 0
            while (input.read(buf).also { read = it } != -1) {
                md.update(buf, 0, read)
            }
        } ?: return null
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    suspend fun scan(context: Context): StorageScanReport = withContext(Dispatchers.IO) {
        val videos = queryCollection(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "Caliber", "Movies / Caliber")
        val music = queryCollection(context, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "Caliber", "Music / Caliber")
        val images = queryCollection(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "Caliber", "Pictures / Caliber")
        val all = videos + music + images
        val tempBytes = YoutubeDlMediaEngine.tempCacheSizeBytes(context)

        val folders = listOf(
            MediaFolderStat("Videos (Movies/Caliber*)", videos.size, videos.sumOf { it.sizeBytes }),
            MediaFolderStat("Audio (Music/Caliber)", music.size, music.sumOf { it.sizeBytes }),
            MediaFolderStat("Images (Pictures/Caliber*)", images.size, images.sumOf { it.sizeBytes }),
            MediaFolderStat("Temp Download Cache", if (tempBytes > 0L) 1 else 0, tempBytes)
        )

        val dupGroups = all
            .filter { it.sizeBytes > 1024L }
            .groupBy { it.sizeBytes }
            .filter { it.value.size > 1 }
            .flatMap { (size, candidates) ->
                candidates.mapNotNull { item ->
                    val h = sha256Uri(context, Uri.parse(item.uriString)) ?: return@mapNotNull null
                    h to item
                }
                    .groupBy({ it.first }, { it.second })
                    .filter { it.value.size > 1 }
                    .map { (hash, items) ->
                        DuplicateMediaGroup(size, hash.take(10), items)
                    }
            }

        StorageScanReport(
            folders = folders,
            totalBytes = all.sumOf { it.sizeBytes } + tempBytes,
            totalFiles = all.size,
            duplicates = dupGroups,
            tempBytes = tempBytes
        )
    }

    suspend fun deleteDuplicates(context: Context, groups: List<DuplicateMediaGroup>): Int = withContext(Dispatchers.IO) {
        var deleted = 0
        groups.forEach { group ->
            // Keep the first file in each duplicate group, delete the extra copies
            group.items.drop(1).forEach { dup ->
                val ok = runCatching {
                    context.contentResolver.delete(Uri.parse(dup.uriString), null, null) > 0
                }.getOrDefault(false)
                if (ok) deleted++
            }
        }
        deleted
    }
}
