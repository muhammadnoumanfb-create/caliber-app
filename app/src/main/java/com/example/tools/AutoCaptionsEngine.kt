package com.example.tools

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

data class CaptionCue(
    val id: Int,
    val startSec: Double,
    val endSec: Double,
    val text: String
)

enum class CaptionStylePreset(
    val label: String,
    val textColor: Int,
    val strokeColor: Int,
    val bgColor: Int?,
    val bold: Boolean,
    val uppercase: Boolean,
    val cornerRadius: Float,
    val strokeWidth: Float,
    val monospace: Boolean = false
) {
    HORMOZI("Hormozi Bold", Color.parseColor("#FFE500"), Color.BLACK, null, true, true, 0f, 10f),
    CAPCUT_PILL("CapCut Pop", Color.WHITE, Color.TRANSPARENT, Color.parseColor("#E6000000"), true, false, 24f, 0f),
    NEON_CYAN("Neon Glow", Color.parseColor("#00F5FF"), Color.parseColor("#0A192F"), Color.parseColor("#6604101E"), true, true, 18f, 8f),
    MINIMAL("Minimal Clean", Color.WHITE, Color.parseColor("#CC000000"), null, false, false, 0f, 6f),
    GOLD_LUX("Gold Luxury", Color.parseColor("#FFD166"), Color.BLACK, Color.parseColor("#B31A1200"), true, true, 14f, 6f),
    FIRE_VIRAL("Fire Viral", Color.WHITE, Color.TRANSPARENT, Color.parseColor("#EBFF4500"), true, true, 20f, 0f),
    EMERALD_TAG("Emerald Tag", Color.parseColor("#042216"), Color.TRANSPARENT, Color.parseColor("#F02EE69A"), true, true, 20f, 0f),
    PASTEL_SOFT("Pastel Soft", Color.parseColor("#1F2421"), Color.TRANSPARENT, Color.parseColor("#F0FFF4E8"), true, false, 26f, 0f),
    RED_ALERT("Red Banner", Color.WHITE, Color.TRANSPARENT, Color.parseColor("#F0D90429"), true, true, 10f, 0f),
    TYPEWRITER("Tech Mono", Color.parseColor("#A7F3D0"), Color.TRANSPARENT, Color.parseColor("#E60F172A"), true, false, 12f, 0f, true),
    GLASS_DARK("Glass Pill", Color.WHITE, Color.TRANSPARENT, Color.parseColor("#88000000"), true, false, 36f, 0f),
    ELECTRIC_PINK("Pink Vibe", Color.WHITE, Color.parseColor("#FF007F"), Color.parseColor("#99240014"), true, true, 22f, 7f)
}

enum class WatermarkPosition(val label: String) {
    TOP_LEFT("Top Left"),
    TOP_RIGHT("Top Right"),
    BOTTOM_LEFT("Bottom Left"),
    BOTTOM_RIGHT("Bottom Right"),
    CENTER("Center")
}

/**
 * Pure on-device Auto-Captions burn-in + Clip Joiner + Watermark engine.
 * Renders every caption via Android Canvas + StaticLayout onto transparent PNGs
 * for PERFECT English, Urdu (RTL), Arabic (RTL), Hindi & Emoji shaping — zero libass dependency!
 */
object AutoCaptionsEngine {

    private fun ffmpegEnv(appContext: Context): Map<String, String> {
        val base = File(appContext.noBackupFilesDir, "youtubedl-android")
        val ffmpegLibDir = File(base, "packages/ffmpeg/usr/lib").absolutePath
        val pythonLibDir = File(base, "packages/python/usr/lib").absolutePath
        return mapOf("LD_LIBRARY_PATH" to "$ffmpegLibDir:$pythonLibDir")
    }

    private fun ffmpegBinary(appContext: Context): File =
        File(appContext.applicationInfo.nativeLibraryDir, "libffmpeg.so")

    private fun copyUriToTemp(context: Context, uri: Uri, ext: String, dir: File): File {
        val outFile = File(dir, "cap_${UUID.randomUUID()}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { out -> input.copyTo(out, 64 * 1024) }
        } ?: error("Could not read selected file.")
        return outFile
    }

    private fun runFfmpeg(context: Context, args: List<String>) {
        YoutubeDlMediaEngine.preWarm(context)
        val bin = ffmpegBinary(context)
        check(bin.exists()) { "FFmpeg not initialized yet. Open Media Link Studio once first." }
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
            error("FFmpeg error ($code): $tail")
        }
    }

    private fun getVideoDimensionsAndDuration(context: Context, uri: Uri): Triple<Int, Int, Double> {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 720
            val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1280
            val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val durMs = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5000L
            val realW = if (rot == 90 || rot == 270) h else w
            val realH = if (rot == 90 || rot == 270) w else h
            Triple(realW.coerceAtLeast(160), realH.coerceAtLeast(160), (durMs / 1000.0).coerceAtLeast(1.0))
        } catch (_: Exception) {
            Triple(720, 1280, 10.0)
        } finally {
            runCatching { r.release() }
        }
    }

    fun formatSrtTime(sec: Double): String {
        val totalMs = (sec.coerceAtLeast(0.0) * 1000.0).toLong()
        val h = totalMs / 3_600_000
        val m = (totalMs % 3_600_000) / 60_000
        val s = (totalMs % 60_000) / 1000
        val ms = totalMs % 1000
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, ms)
    }

    fun exportToSrt(cues: List<CaptionCue>): String = buildString {
        cues.forEachIndexed { idx, cue ->
            appendLine(idx + 1)
            appendLine("${formatSrtTime(cue.startSec)} --> ${formatSrtTime(cue.endSec)}")
            appendLine(cue.text.trim())
            appendLine()
        }
    }

    fun parseSrt(raw: String): List<CaptionCue> {
        val blocks = raw.replace("\r\n", "\n").trim().split(Regex("\n\\s*\n"))
        val result = mutableListOf<CaptionCue>()
        val timeRe = Regex("""(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})""")
        var id = 1
        blocks.forEach { block ->
            val lines = block.lines().map { it.trim() }.filter { it.isNotBlank() }
            val timeIdx = lines.indexOfFirst { timeRe.containsMatchIn(it) }
            if (timeIdx >= 0) {
                val m = timeRe.find(lines[timeIdx])!!
                val s = m.groupValues[1].toInt() * 3600.0 + m.groupValues[2].toInt() * 60.0 + m.groupValues[3].toInt() + m.groupValues[4].padEnd(3, '0').toInt() / 1000.0
                val e = m.groupValues[5].toInt() * 3600.0 + m.groupValues[6].toInt() * 60.0 + m.groupValues[7].toInt() + m.groupValues[8].padEnd(3, '0').toInt() / 1000.0
                val txt = lines.drop(timeIdx + 1).joinToString(" ").replace(Regex("<[^>]+>"), "").trim()
                if (txt.isNotBlank() && e > s) {
                    result.add(CaptionCue(id++, s, e, txt))
                }
            }
        }
        return result
    }

    /** Automatically splits a plain script into timed caption chunks matching video duration. */
    fun autoSplitScript(script: String, durationSec: Double, wordsPerCaption: Int = 4): List<CaptionCue> {
        val words = script.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        val chunkSize = wordsPerCaption.coerceIn(1, 10)
        val chunks = words.chunked(chunkSize).map { it.joinToString(" ") }
        val step = (durationSec.coerceAtLeast(1.0) / chunks.size).coerceAtLeast(0.4)
        return chunks.mapIndexed { idx, text ->
            val start = idx * step
            val end = ((idx + 1) * step).coerceAtMost(durationSec.coerceAtLeast(start + 0.4))
            CaptionCue(idx + 1, start, end, text)
        }
    }

    private fun renderCaptionPng(
        width: Int,
        height: Int,
        text: String,
        style: CaptionStylePreset,
        bottomMarginFrac: Float,
        outFile: File
    ) {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val displayText = if (style.uppercase) text.uppercase(Locale.getDefault()) else text
        val fontSize = (width * 0.068f).coerceIn(26f, 88f)
        val maxTextWidth = (width * 0.84f).toInt().coerceAtLeast(120)

        val tf = when {
            style.monospace -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            style.bold -> Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            else -> Typeface.DEFAULT
        }

        val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = style.textColor
            textSize = fontSize
            typeface = tf
        }

        val fillLayout = StaticLayout.Builder.obtain(displayText, 0, displayText.length, fillPaint, maxTextWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(4f, 1.12f)
            .build()

        val textW = (0 until fillLayout.lineCount).maxOfOrNull { fillLayout.getLineWidth(it) } ?: maxTextWidth.toFloat()
        val textH = fillLayout.height.toFloat()
        val xStart = (width - maxTextWidth) / 2f
        val centerY = height * (1f - bottomMarginFrac)
        val topY = (centerY - textH / 2f).coerceIn(24f, (height - textH - 24f).coerceAtLeast(24f))

        // Background pill/box (if style uses one)
        style.bgColor?.let { bg ->
            val padH = fontSize * 0.55f
            val padV = fontSize * 0.28f
            val rect = RectF(
                (width - textW) / 2f - padH,
                topY - padV,
                (width + textW) / 2f + padH,
                topY + textH + padV
            )
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg }
            canvas.drawRoundRect(rect, style.cornerRadius, style.cornerRadius, bgPaint)
        }

        canvas.save()
        canvas.translate(xStart, topY)

        // Stroke outline (if style uses one)
        if (style.strokeWidth > 0f && style.strokeColor != Color.TRANSPARENT) {
            val strokePaint = TextPaint(fillPaint).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = style.strokeWidth
                strokeJoin = Paint.Join.ROUND
                color = style.strokeColor
            }
            val strokeLayout = StaticLayout.Builder.obtain(displayText, 0, displayText.length, strokePaint, maxTextWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(4f, 1.12f)
                .build()
            strokeLayout.draw(canvas)
        }

        fillLayout.draw(canvas)
        canvas.restore()

        FileOutputStream(outFile).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
    }

    private fun publishFile(context: Context, source: File, name: String, mime: String, baseDir: String, sub: String): String {
        val rel = "$baseDir/$sub"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val col = when {
                mime.startsWith("video/") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                mime.startsWith("image/") -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                mime.startsWith("audio/") -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
            }
            val vals = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, rel)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val res = context.contentResolver
            val uri = res.insert(col, vals) ?: error("Could not create MediaStore file.")
            res.openOutputStream(uri)?.use { out ->
                FileInputStream(source).use { it.copyTo(out, 64 * 1024) }
            } ?: error("Could not write file.")
            vals.clear()
            vals.put(MediaStore.MediaColumns.IS_PENDING, 0)
            res.update(uri, vals, null, null)
            return uri.toString()
        }
        val dir = File(Environment.getExternalStoragePublicDirectory(baseDir), sub).apply { mkdirs() }
        val dst = File(dir, name)
        FileInputStream(source).use { inp -> FileOutputStream(dst).use { inp.copyTo(it, 64 * 1024) } }
        return Uri.fromFile(dst).toString()
    }

    /** Burns styled captions into MP4 and also saves matching .srt to Download/Caliber/. */
    suspend fun burnCaptionsIntoVideo(
        context: Context,
        videoUri: Uri,
        cues: List<CaptionCue>,
        style: CaptionStylePreset,
        bottomMarginFrac: Float = 0.22f
    ): Result<String> = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "autocap_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            runCatching {
                check(cues.isNotEmpty()) { "Add at least one caption line first." }
                val input = copyUriToTemp(context, videoUri, "mp4", workDir)
                val (w, h, _) = getVideoDimensionsAndDuration(context, videoUri)
                // Keep overlay dimensions compact for ultra-fast rendering on mobile CPUs
                val usableCues = cues.take(40)
                val pngFiles = usableCues.mapIndexed { idx, cue ->
                    val png = File(workDir, "ov_$idx.png")
                    renderCaptionPng(w, h, cue.text, style, bottomMarginFrac, png)
                    cue to png
                }

                val args = mutableListOf("-i", input.absolutePath)
                pngFiles.forEach { (_, png) ->
                    args.addAll(listOf("-i", png.absolutePath))
                }

                val filterChain = buildString {
                    var last = "0:v"
                    pngFiles.forEachIndexed { idx, (cue, _) ->
                        val next = if (idx == pngFiles.lastIndex) "vout" else "v$idx"
                        val s = String.format(Locale.US, "%.2f", cue.startSec)
                        val e = String.format(Locale.US, "%.2f", cue.endSec.coerceAtLeast(cue.startSec + 0.2))
                        append("[$last][${idx + 1}:v]overlay=0:0:enable='between(t,$s,$e)'[$next]")
                        if (idx != pngFiles.lastIndex) append(";")
                        last = next
                    }
                }

                val stamp = System.currentTimeMillis()
                val outName = "Caliber_captioned_$stamp.mp4"
                val outFile = File(workDir, outName)
                args.addAll(
                    listOf(
                        "-filter_complex", filterChain,
                        "-map", "[vout]",
                        "-map", "0:a?",
                        "-c:v", "libx264",
                        "-preset", "veryfast",
                        "-crf", "22",
                        "-pix_fmt", "yuv420p",
                        "-c:a", "copy",
                        "-movflags", "+faststart",
                        outFile.absolutePath
                    )
                )
                runFfmpeg(context, args)
                check(outFile.exists() && outFile.length() > 0L) { "Caption burn-in failed." }
                publishFile(context, outFile, outName, "video/mp4", Environment.DIRECTORY_MOVIES, "Caliber")

                // Also save reusable .srt file
                val srtFile = File(workDir, "Caliber_captions_$stamp.srt")
                srtFile.writeText(exportToSrt(usableCues))
                publishFile(context, srtFile, srtFile.name, "application/x-subrip", Environment.DIRECTORY_DOWNLOADS, "Caliber")
                outName
            }
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    /** Joins 2+ videos into a single MP4 (scaled cleanly to the first video's aspect). */
    suspend fun joinVideos(context: Context, videoUris: List<Uri>): Result<String> = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "join_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            runCatching {
                check(videoUris.size >= 2) { "Pick at least 2 videos to join." }
                val inputs = videoUris.map { copyUriToTemp(context, it, "mp4", workDir) }
                val (targetW, targetH, _) = getVideoDimensionsAndDuration(context, videoUris.first())
                val w = (targetW / 2) * 2
                val h = (targetH / 2) * 2

                val args = mutableListOf<String>()
                inputs.forEach { args.addAll(listOf("-i", it.absolutePath)) }
                val filterParts = inputs.indices.joinToString(";") { i ->
                    "[$i:v]scale=$w:$h:force_original_aspect_ratio=decrease,pad=$w:$h:(ow-iw)/2:(oh-ih)/2,setsar=1,fps=30[v$i]"
                }
                val concatInputs = inputs.indices.joinToString("") { "[v$it]" }
                val filter = "$filterParts;${concatInputs}concat=n=${inputs.size}:v=1:a=0[vout]"

                val outName = "Caliber_joined_${System.currentTimeMillis()}.mp4"
                val outFile = File(workDir, outName)
                args.addAll(
                    listOf(
                        "-filter_complex", filter,
                        "-map", "[vout]",
                        "-c:v", "libx264",
                        "-preset", "veryfast",
                        "-pix_fmt", "yuv420p",
                        "-movflags", "+faststart",
                        outFile.absolutePath
                    )
                )
                runFfmpeg(context, args)
                check(outFile.exists() && outFile.length() > 0L) { "Join failed." }
                publishFile(context, outFile, outName, "video/mp4", Environment.DIRECTORY_MOVIES, "Caliber")
                outName
            }
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    /** Burns a crisp text watermark badge (supports Urdu/Arabic/Emoji!) onto any video. */
    suspend fun addWatermarkToVideo(
        context: Context,
        videoUri: Uri,
        text: String,
        position: WatermarkPosition,
        opacity: Float = 0.85f
    ): Result<String> = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "wm_${UUID.randomUUID()}").apply { mkdirs() }
        try {
            runCatching {
                check(text.isNotBlank()) { "Enter watermark text first." }
                val input = copyUriToTemp(context, videoUri, "mp4", workDir)
                val (w, h, _) = getVideoDimensionsAndDuration(context, videoUri)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                val fontSize = (w * 0.045f).coerceIn(20f, 54f)
                val alphaInt = (opacity.coerceIn(0.2f, 1f) * 255).toInt()
                val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(alphaInt, 255, 255, 255)
                    textSize = fontSize
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val tw = textPaint.measureText(text)
                val th = fontSize * 1.2f
                val pad = fontSize * 0.45f
                val margin = w * 0.04f
                val (rx, ry) = when (position) {
                    WatermarkPosition.TOP_LEFT -> margin to margin
                    WatermarkPosition.TOP_RIGHT -> (w - tw - pad * 2 - margin) to margin
                    WatermarkPosition.BOTTOM_LEFT -> margin to (h - th - pad * 2 - margin)
                    WatermarkPosition.BOTTOM_RIGHT -> (w - tw - pad * 2 - margin) to (h - th - pad * 2 - margin)
                    WatermarkPosition.CENTER -> ((w - tw - pad * 2) / 2f) to ((h - th - pad * 2) / 2f)
                }
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((alphaInt * 0.55f).toInt(), 0, 0, 0)
                }
                canvas.drawRoundRect(RectF(rx, ry, rx + tw + pad * 2, ry + th + pad * 2), 18f, 18f, bgPaint)
                canvas.drawText(text, rx + pad, ry + pad + fontSize * 0.9f, textPaint)
                val wmPng = File(workDir, "wm.png")
                FileOutputStream(wmPng).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bmp.recycle()

                val outName = "Caliber_watermark_${System.currentTimeMillis()}.mp4"
                val outFile = File(workDir, outName)
                runFfmpeg(
                    context,
                    listOf(
                        "-i", input.absolutePath,
                        "-i", wmPng.absolutePath,
                        "-filter_complex", "[0:v][1:v]overlay=0:0[vout]",
                        "-map", "[vout]",
                        "-map", "0:a?",
                        "-c:v", "libx264",
                        "-preset", "veryfast",
                        "-crf", "22",
                        "-pix_fmt", "yuv420p",
                        "-c:a", "copy",
                        "-movflags", "+faststart",
                        outFile.absolutePath
                    )
                )
                check(outFile.exists() && outFile.length() > 0L) { "Watermark failed." }
                publishFile(context, outFile, outName, "video/mp4", Environment.DIRECTORY_MOVIES, "Caliber")
                outName
            }
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }
}
