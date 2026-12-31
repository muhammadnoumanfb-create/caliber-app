package com.example.tools

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

/**
 * Bundled FFmpeg creator tools powered by youtubedl-android's native libffmpeg.so.
 * Zero extra dependencies.
 */
object MediaPostProcessorEngine {

    private fun ffmpegEnv(appContext: Context): Map<String, String> {
        val base = File(appContext.noBackupFilesDir, "youtubedl-android")
        val ffmpegLibDir = File(base, "packages/ffmpeg/usr/lib").absolutePath
        val pythonLibDir = File(base, "packages/python/usr/lib").absolutePath
        return mapOf("LD_LIBRARY_PATH" to "$ffmpegLibDir:$pythonLibDir")
    }

    private fun ffmpegBinary(appContext: Context): File {
        return File(appContext.applicationInfo.nativeLibraryDir, "libffmpeg.so")
    }

    private fun copyUriToTemp(context: Context, uri: Uri, ext: String, dir: File): File {
        val outFile = File(dir, "input_${UUID.randomUUID()}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { out -> input.copyTo(out, 64 * 1024) }
        } ?: error("Could not read media file.")
        return outFile
    }

    private fun runFfmpeg(context: Context, args: List<String>) {
        YoutubeDlMediaEngine.preWarm(context)
        val bin = ffmpegBinary(context)
        check(bin.exists()) { "FFmpeg binary not initialized yet." }
        val cmd = mutableListOf(bin.absolutePath, "-y")
        cmd.addAll(args)
        val pb = ProcessBuilder(cmd)
        pb.environment().putAll(ffmpegEnv(context))
        pb.redirectErrorStream(true)
        val proc = pb.start()
        val log = proc.inputStream.bufferedReader().readText()
        val code = proc.waitFor()
        if (code != 0) {
            val tail = log.lines().takeLast(4).joinToString(" ").trim()
            error("FFmpeg failed ($code): $tail")
        }
    }

    private fun publishMediaFile(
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
            val uri = resolver.insert(collection, values) ?: error("Could not create MediaStore entry.")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(source).use { input -> input.copyTo(out, 64 * 1024) }
                } ?: error("Could not open MediaStore stream.")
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

    /** Splits any video into 30-second MP4 clips ready for WhatsApp Status / Stories. */
    suspend fun splitForWhatsAppStatus(
        context: Context,
        sourceUri: Uri,
        baseName: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "status_split_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            runCatching {
                val input = copyUriToTemp(context, sourceUri, "mp4", workDir)
                val safeBase = baseName.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(28).ifBlank { "Status" }
                val outPattern = File(workDir, "${safeBase}_part_%02d.mp4").absolutePath
                runFfmpeg(
                    context,
                    listOf(
                        "-i", input.absolutePath,
                        "-c", "copy",
                        "-map", "0",
                        "-segment_time", "30",
                        "-f", "segment",
                        "-reset_timestamps", "1",
                        outPattern
                    )
                )
                val parts = workDir.listFiles()
                    ?.filter { it.isFile && it.name.contains("_part_") && it.length() > 0L }
                    ?.sortedBy { it.name }
                    .orEmpty()
                check(parts.isNotEmpty()) { "No status clips were generated." }
                parts.forEach { part ->
                    publishMediaFile(context, part, part.name, "video/mp4", Environment.DIRECTORY_MOVIES, "CaliberStatus")
                }
                parts.size
            }
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    /** Converts the first [durationSec] seconds of a video into an animated GIF saved to Gallery. */
    suspend fun convertVideoToGif(
        context: Context,
        sourceUri: Uri,
        baseName: String,
        durationSec: Int = 6
    ): Result<String> = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "gif_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            runCatching {
                val input = copyUriToTemp(context, sourceUri, "mp4", workDir)
                val safeBase = baseName.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(28).ifBlank { "Caliber" }
                val outFile = File(workDir, "${safeBase}_${System.currentTimeMillis()}.gif")
                runFfmpeg(
                    context,
                    listOf(
                        "-t", durationSec.coerceIn(1, 15).toString(),
                        "-i", input.absolutePath,
                        "-vf", "fps=12,scale=480:-1:flags=lanczos",
                        outFile.absolutePath
                    )
                )
                check(outFile.exists() && outFile.length() > 0L) { "GIF export failed." }
                publishMediaFile(context, outFile, outFile.name, "image/gif", Environment.DIRECTORY_PICTURES, "Caliber")
                outFile.name
            }
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    /** Updates Title / Artist / Album metadata tags losslessly (-c copy) on MP3 or M4A audio. */
    suspend fun editAudioTags(
        context: Context,
        sourceUri: Uri,
        ext: String,
        title: String,
        artist: String,
        album: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "tags_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            runCatching {
                val safeExt = if (ext.equals("m4a", true)) "m4a" else "mp3"
                val mime = if (safeExt == "m4a") "audio/mp4" else "audio/mpeg"
                val input = copyUriToTemp(context, sourceUri, safeExt, workDir)
                val safeBase = title.replace(Regex("[^a-zA-Z0-9 _-]"), "_").trim().take(36).ifBlank { "Track" }
                val outFile = File(workDir, "${safeBase}_tagged.$safeExt")
                val args = mutableListOf("-i", input.absolutePath, "-c", "copy")
                if (title.isNotBlank()) { args.add("-metadata"); args.add("title=$title") }
                if (artist.isNotBlank()) { args.add("-metadata"); args.add("artist=$artist") }
                if (album.isNotBlank()) { args.add("-metadata"); args.add("album=$album") }
                args.add(outFile.absolutePath)
                runFfmpeg(context, args)
                check(outFile.exists() && outFile.length() > 0L) { "Tag update failed." }
                publishMediaFile(context, outFile, outFile.name, mime, Environment.DIRECTORY_MUSIC, "Caliber")
                outFile.name
            }
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    /** Converts audio between MP3 and M4A using bundled FFmpeg. */
    suspend fun convertAudioFormat(
        context: Context,
        sourceUri: Uri,
        baseName: String,
        targetExt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "audconv_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            runCatching {
                val toM4a = targetExt.equals("m4a", true)
                val outExt = if (toM4a) "m4a" else "mp3"
                val mime = if (toM4a) "audio/mp4" else "audio/mpeg"
                val input = copyUriToTemp(context, sourceUri, if (toM4a) "mp3" else "m4a", workDir)
                val safeBase = baseName.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "Audio" }
                val outFile = File(workDir, "${safeBase}_${System.currentTimeMillis()}.$outExt")
                val args = if (toM4a) {
                    listOf("-i", input.absolutePath, "-c:a", "aac", "-b:a", "192k", outFile.absolutePath)
                } else {
                    listOf("-i", input.absolutePath, "-c:a", "libmp3lame", "-q:a", "0", outFile.absolutePath)
                }
                runFfmpeg(context, args)
                check(outFile.exists() && outFile.length() > 0L) { "Audio conversion failed." }
                publishMediaFile(context, outFile, outFile.name, mime, Environment.DIRECTORY_MUSIC, "Caliber")
                outFile.name
            }
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }
}
