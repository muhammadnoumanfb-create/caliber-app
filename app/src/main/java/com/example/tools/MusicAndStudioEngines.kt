package com.example.tools

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

object MusicAndStudioEngines {

    // === 1. BEAT & LO-FI MUSIC GENERATOR ===
    enum class BeatGenre(val label: String, val defaultBpm: Int, val subtitle: String) {
        LOFI("Lo-Fi Chill", 82, "Warm Rhodes chords & dusty swing"),
        TRAP("Trap 808", 136, "Deep 808 sub bass & crisp hats"),
        SYNTHWAVE("Synthwave", 108, "Retro 80s pulsing bass & arp"),
        PHONK("Phonk Drift", 128, "Dark cowbell lead & punchy kick"),
        AFROBEAT("Afrobeat", 104, "Bouncy syncopated groove"),
        AMBIENT("Ambient Piano", 72, "Soft dreamy drifting chords"),
    }

    fun generateBeatTrack(
        genre: BeatGenre,
        bpm: Int,
        bars: Int,
        seed: Long = 1L,
        sampleRate: Int = 22050
    ): AudioTrackData {
        val safeBpm = bpm.coerceIn(60, 180)
        val safeBars = bars.coerceIn(2, 16)
        val beatSec = 60.0 / safeBpm
        val totalSec = safeBars * 4.0 * beatSec
        val totalSamples = (totalSec * sampleRate).toInt().coerceAtLeast(sampleRate)
        val out = FloatArray(totalSamples)
        val rng = Random(seed)

        val progressions: Map<BeatGenre, FloatArray> = mapOf(
            BeatGenre.LOFI to floatArrayOf(174.61f, 220.0f, 196.0f, 164.81f),
            BeatGenre.TRAP to floatArrayOf(110.0f, 110.0f, 87.31f, 98.0f),
            BeatGenre.SYNTHWAVE to floatArrayOf(130.81f, 110.0f, 174.61f, 196.0f),
            BeatGenre.PHONK to floatArrayOf(92.50f, 92.50f, 103.83f, 82.41f),
            BeatGenre.AFROBEAT to floatArrayOf(146.83f, 174.61f, 196.0f, 130.81f),
            BeatGenre.AMBIENT to floatArrayOf(196.0f, 164.81f, 146.83f, 174.61f),
        )
        val roots = progressions[genre] ?: progressions.values.first()

        // Slight precomputed white noise buffer for hats/snares/vinyl warmth
        val noiseLen = 4096
        val noise = FloatArray(noiseLen) { (rng.nextFloat() * 2f - 1f) }

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val barIdx = (t / (beatSec * 4.0)).toInt()
            val beatInBar = (t / beatSec) % 4.0
            val step16 = ((t / (beatSec / 4.0)).toInt()) % 16
            val stepPos = (t % (beatSec / 4.0)) / (beatSec / 4.0)
            val root = roots[barIdx % roots.size].toDouble()

            var sample = 0.0

            // Kick patterns by genre
            val kickHit = when (genre) {
                BeatGenre.LOFI -> step16 == 0 || step16 == 7 || step16 == 10
                BeatGenre.TRAP -> step16 == 0 || step16 == 6 || step16 == 10
                BeatGenre.SYNTHWAVE -> step16 % 4 == 0
                BeatGenre.PHONK -> step16 == 0 || step16 == 6 || step16 == 9 || step16 == 12
                BeatGenre.AFROBEAT -> step16 == 0 || step16 == 3 || step16 == 8 || step16 == 14
                BeatGenre.AMBIENT -> false
            }
            if (kickHit) {
                val kt = stepPos * (beatSec / 4.0)
                val baseF = if (genre == BeatGenre.TRAP || genre == BeatGenre.PHONK) 46.0 else 58.0
                val f = baseF + 120.0 * exp(-kt * 26.0)
                val amp = if (genre == BeatGenre.TRAP) 0.72 else 0.58
                sample += sin(2.0 * PI * f * kt) * exp(-kt * 11.0) * amp
            }

            // Snare / clap on 2 & 4
            val snareHit = genre != BeatGenre.AMBIENT && (step16 == 4 || step16 == 12)
            if (snareHit) {
                val st = stepPos * (beatSec / 4.0)
                val env = exp(-st * 22.0)
                sample += (noise[i % noiseLen] * 0.42 + sin(2.0 * PI * 195.0 * st) * 0.25) * env * 0.52
            }

            // Crisp hi-hats
            val hatHit = when (genre) {
                BeatGenre.TRAP, BeatGenre.PHONK -> true
                BeatGenre.LOFI -> step16 % 2 == 0
                BeatGenre.SYNTHWAVE -> step16 % 2 == 1
                BeatGenre.AFROBEAT -> step16 % 2 == 0 || step16 == 15
                BeatGenre.AMBIENT -> false
            }
            if (hatHit) {
                val ht = stepPos * (beatSec / 4.0)
                val hGain = if (step16 % 2 == 0) 0.14 else 0.08
                sample += noise[(i * 3) % noiseLen] * exp(-ht * 48.0) * hGain
            }

            // Chords / pads / bassline
            val barPos = (t % (beatSec * 4.0)) / (beatSec * 4.0)
            when (genre) {
                BeatGenre.LOFI -> {
                    val env = (1.0 - barPos * 0.45) * (1.0 - exp(-barPos * 35.0))
                    val chord = sin(2 * PI * root * t) * 0.4 +
                        sin(2 * PI * (root * 1.2) * t) * 0.28 +
                        sin(2 * PI * (root * 1.5) * t) * 0.25 +
                        sin(2 * PI * (root * 1.8) * t) * 0.18
                    sample += chord * env * 0.36 + noise[i % noiseLen] * 0.012
                }
                BeatGenre.TRAP -> {
                    val subEnv = (1.0 - (beatInBar % 2.0) * 0.35)
                    sample += tanh(sin(2 * PI * (root * 0.5) * t) * 1.9) * subEnv * 0.42
                    val bellEnv = exp(-(stepPos * (beatSec / 4.0)) * 10.0)
                    if (step16 % 3 == 0) sample += sin(2 * PI * (root * 4.0) * t) * bellEnv * 0.16
                }
                BeatGenre.SYNTHWAVE -> {
                    val arpMult = when (step16 % 4) { 0 -> 1.0; 1 -> 1.5; 2 -> 2.0; else -> 1.5 }
                    val env = exp(-(stepPos * (beatSec / 4.0)) * 9.0)
                    sample += tanh(sin(2 * PI * (root * 0.5) * t) * 2.2) * 0.28 +
                        sin(2 * PI * (root * arpMult * 2.0) * t) * env * 0.20
                }
                BeatGenre.PHONK -> {
                    val cowHit = step16 in setOf(0, 2, 4, 7, 10, 12, 14)
                    if (cowHit) {
                        val ct = stepPos * (beatSec / 4.0)
                        val mult = if (step16 >= 10) 1.18 else 1.0
                        val cow = sin(2 * PI * 540.0 * mult * ct) + sin(2 * PI * 800.0 * mult * ct) * 0.6
                        sample += tanh(cow) * exp(-ct * 18.0) * 0.22
                    }
                    sample += sin(2 * PI * (root * 0.5) * t) * 0.26
                }
                BeatGenre.AFROBEAT -> {
                    val pluckHit = step16 in setOf(0, 3, 6, 10, 12)
                    if (pluckHit) {
                        val pt = stepPos * (beatSec / 4.0)
                        val mult = if (step16 == 10) 3.0 else 2.0
                        sample += sin(2 * PI * (root * mult) * t) * exp(-pt * 14.0) * 0.28
                    }
                    sample += sin(2 * PI * root * t) * 0.22
                }
                BeatGenre.AMBIENT -> {
                    val env = sin(PI * barPos).pow(0.6)
                    val shimmer = sin(2 * PI * root * t) * 0.4 +
                        sin(2 * PI * (root * 1.498) * t) * 0.3 +
                        sin(2 * PI * (root * 2.0) * t) * 0.2 +
                        sin(2 * PI * (root * 2.52) * t) * 0.14
                    sample += shimmer * env * 0.44
                }
            }

            out[i] = tanh(sample * 1.15).toFloat().coerceIn(-0.96f, 0.96f)
        }

        val track = AudioTrackData(
            title = "${genre.label.replace(" ", "_")}_${safeBpm}bpm",
            sampleRate = sampleRate,
            samples = out
        )
        return track
    }

    // === 2. TONE & SPEAKER CLEANER FREQUENCY GENERATOR ===
    enum class WaveType(val label: String) {
        SINE("Sine"),
        TRIANGLE("Triangle"),
        SQUARE("Square"),
        PINK_NOISE("Pink Rain"),
        BROWN_NOISE("Brown Sleep"),
    }

    fun generateToneTrack(
        freqHz: Float,
        wave: WaveType,
        durationSec: Float = 8f,
        sampleRate: Int = 22050
    ): AudioTrackData {
        val safeDur = durationSec.coerceIn(1f, 30f)
        val n = (safeDur * sampleRate).toInt()
        val out = FloatArray(n)
        val rng = Random(42L)
        val f = freqHz.coerceIn(20f, 16000f).toDouble()
        var b0 = 0.0; var b1 = 0.0; var b2 = 0.0
        var brown = 0.0

        for (i in 0 until n) {
            val t = i.toDouble() / sampleRate
            val phase = (t * f) % 1.0
            val raw = when (wave) {
                WaveType.SINE -> sin(2.0 * PI * f * t)
                WaveType.TRIANGLE -> 2.0 * abs(2.0 * phase - 1.0) - 1.0
                WaveType.SQUARE -> if (phase < 0.5) 0.65 else -0.65
                WaveType.PINK_NOISE -> {
                    val white = rng.nextDouble(-1.0, 1.0)
                    b0 = 0.997 * b0 + white * 0.029
                    b1 = 0.985 * b1 + white * 0.032
                    b2 = 0.950 * b2 + white * 0.048
                    (b0 + b1 + b2 + white * 0.18).coerceIn(-1.0, 1.0)
                }
                WaveType.BROWN_NOISE -> {
                    val white = rng.nextDouble(-1.0, 1.0)
                    brown = (brown + 0.03 * white) / 1.02
                    (brown * 3.5).coerceIn(-1.0, 1.0)
                }
            }
            // Tiny click-free fade in/out
            val edge = min(i, n - 1 - i).toFloat() / (sampleRate * 0.05f)
            val env = edge.coerceIn(0f, 1f)
            out[i] = (raw * 0.72 * env).toFloat().coerceIn(-0.95f, 0.95f)
        }
        val tag = if (wave == WaveType.PINK_NOISE || wave == WaveType.BROWN_NOISE) wave.label.replace(" ", "_") else "${freqHz.roundToInt()}Hz"
        return AudioTrackData("Tone_$tag", sampleRate, out)
    }

    // === 3. VOICE STUDIO EFFECTS ===
    enum class VoiceEffect(val label: String, val speed: Float, val bassDb: Float, val trebleDb: Float, val reverb: Float, val delay: Float) {
        PODCAST("Podcast Clean", 1.0f, 3.0f, 3.5f, 0.05f, 0f),
        NORMAL("Original", 1.0f, 0f, 0f, 0f, 0f),
        DEEP("Deep Voice", 0.78f, 6.0f, -2.0f, 0.12f, 0f),
        CHIPMUNK("Chipmunk", 1.38f, -3.0f, 4.0f, 0.05f, 0f),
        ROBOT("Echo Robot", 0.96f, 2.0f, 3.0f, 0.25f, 0.42f),
        HALL("Hall Reverb", 1.0f, 1.5f, 1.0f, 0.56f, 0.16f),
    }

    // === 4. NATIVE PDF DOCUMENT BUILDER (Photo + Notes -> Real PDF!) ===
    fun buildPdfBytes(
        title: String,
        body: String,
        photos: List<Bitmap>,
        pageWidth: Int = 595,   // A4 points
        pageHeight: Int = 842,
    ): ByteArray {
        val doc = PdfDocument()
        try {
            val margin = 44f
            val contentW = (pageWidth - margin * 2).toInt().coerceAtLeast(100)
            var pageNum = 1

            // Page 1: Title + body text + first photo if space permits
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum++).create()
            var page = doc.startPage(pageInfo)
            var c = page.canvas
            var y = margin + 12f

            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E04826")
                style = Paint.Style.FILL
            }
            c.drawRect(margin, margin - 8f, margin + 44f, margin - 3f, headerPaint)

            if (title.isNotBlank()) {
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#161513")
                    textSize = 22f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val layout = StaticLayout.Builder.obtain(title.trim(), 0, title.trim().length, tp, contentW)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .build()
                c.save()
                c.translate(margin, y)
                layout.draw(c)
                c.restore()
                y += layout.height + 16f
            }

            if (body.isNotBlank()) {
                val bp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#2E2B27")
                    textSize = 12f
                    typeface = Typeface.SANS_SERIF
                }
                val layout = StaticLayout.Builder.obtain(body.trim(), 0, body.trim().length, bp, contentW)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(4f, 1.15f)
                    .build()
                c.save()
                c.translate(margin, y)
                layout.draw(c)
                c.restore()
                y += layout.height + 20f
            }

            val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#8A8378")
                textSize = 9f
            }
            c.drawText("Created with Caliber Studio", margin, pageHeight - 22f, footPaint)

            // Draw photos neatly on remaining space or new pages
            photos.forEach { photo ->
                val availH = pageHeight - y - margin
                val aspect = photo.height.toFloat() / photo.width.toFloat().coerceAtLeast(1f)
                var drawW = contentW.toFloat()
                var drawH = drawW * aspect
                if (availH < 180f || drawH > pageHeight - margin * 2 - 20f) {
                    doc.finishPage(page)
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum++).create()
                    page = doc.startPage(pageInfo)
                    c = page.canvas
                    y = margin
                    c.drawText("Created with Caliber Studio", margin, pageHeight - 22f, footPaint)
                }
                val maxH = (pageHeight - y - margin - 20f).coerceAtLeast(100f)
                if (drawH > maxH) {
                    drawH = maxH
                    drawW = drawH / aspect.coerceAtLeast(0.1f)
                }
                val left = margin + (contentW - drawW) / 2f
                val dest = RectF(left, y, left + drawW, y + drawH)
                c.drawBitmap(photo, null, dest, Paint(Paint.FILTER_BITMAP_FLAG))
                y += drawH + 18f
            }

            doc.finishPage(page)
            val baos = ByteArrayOutputStream()
            doc.writeTo(baos)
            return baos.toByteArray()
        } finally {
            doc.close()
        }
    }

    fun savePdfToDownloads(context: Context, pdfBytes: ByteArray, filePrefix: String): Result<String> = runCatching {
        val safe = filePrefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(30).ifBlank { "caliber_doc" }
        val fileName = "${safe}_${System.currentTimeMillis()}.pdf"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/CaliberStudio")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Unable to create PDF file.")
            resolver.openOutputStream(uri)?.use { it.write(pdfBytes) } ?: error("Unable to write PDF.")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "CaliberStudio").apply { mkdirs() }
            FileOutputStream(File(dir, fileName)).use { it.write(pdfBytes) }
        }
        fileName
    }

    fun sharePdfFile(context: Context, pdfBytes: ByteArray, filePrefix: String): Result<Unit> = runCatching {
        val dir = File(context.cacheDir, "shared_files").apply { mkdirs() }
        val safe = filePrefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(26).ifBlank { "caliber_doc" }
        val file = File(dir, "${safe}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { it.write(pdfBytes) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share PDF Document"))
    }

    // === 5. PHOTO COLLAGE RENDERER (2–4 Photos -> Crisp HD PNG!) ===
    enum class CollageLayout(val label: String) {
        SIDE_BY_SIDE("2 Side"),
        STACKED("2 Stack"),
        FEATURE_3("3 Hero"),
        GRID_4("4 Grid"),
    }

    fun renderCollage(
        photos: List<Bitmap>,
        layout: CollageLayout,
        gapPx: Int,
        bgColor: Int,
        outputSize: Int = 1080
    ): Bitmap {
        val bmp = Bitmap.createBitmap(outputSize, outputSize, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(bgColor)
        if (photos.isEmpty()) return bmp

        val g = gapPx.coerceIn(0, 64).toFloat()
        val s = outputSize.toFloat()

        val slots: List<RectF> = when (layout) {
            CollageLayout.SIDE_BY_SIDE -> listOf(
                RectF(g, g, (s - g) / 2f - g / 2f, s - g),
                RectF((s + g) / 2f, g, s - g, s - g),
            )
            CollageLayout.STACKED -> listOf(
                RectF(g, g, s - g, (s - g) / 2f - g / 2f),
                RectF(g, (s + g) / 2f, s - g, s - g),
            )
            CollageLayout.FEATURE_3 -> listOf(
                RectF(g, g, s - g, s * 0.56f - g / 2f),
                RectF(g, s * 0.56f + g / 2f, (s - g) / 2f - g / 2f, s - g),
                RectF((s + g) / 2f, s * 0.56f + g / 2f, s - g, s - g),
            )
            CollageLayout.GRID_4 -> listOf(
                RectF(g, g, (s - g) / 2f - g / 2f, (s - g) / 2f - g / 2f),
                RectF((s + g) / 2f, g, s - g, (s - g) / 2f - g / 2f),
                RectF(g, (s + g) / 2f, (s - g) / 2f - g / 2f, s - g),
                RectF((s + g) / 2f, (s + g) / 2f, s - g, s - g),
            )
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        slots.forEachIndexed { idx, rect ->
            val srcBmp = photos[idx % photos.size]
            drawCenterCrop(c, srcBmp, rect, paint)
        }
        return bmp
    }

    private fun drawCenterCrop(canvas: Canvas, bitmap: Bitmap, dest: RectF, paint: Paint) {
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        val dw = dest.width()
        val dh = dest.height()
        if (bw <= 0 || bh <= 0 || dw <= 0 || dh <= 0) return

        val bAspect = bw / bh
        val dAspect = dw / dh
        val srcRect = if (bAspect > dAspect) {
            val cropW = bh * dAspect
            val left = ((bw - cropW) / 2f).toInt()
            Rect(left, 0, left + cropW.toInt(), bh.toInt())
        } else {
            val cropH = bw / dAspect
            val top = ((bh - cropH) / 2f).toInt()
            Rect(0, top, bw.toInt(), top + cropH.toInt())
        }
        canvas.drawBitmap(bitmap, srcRect, dest, paint)
    }

    // === 6. SVG PLACEHOLDER -> REAL PNG BITMAP ===
    fun renderPlaceholderBitmap(width: Int, height: Int, bgHex: String, fgHex: String, label: String): Bitmap {
        val w = width.coerceIn(100, 1600)
        val h = height.coerceIn(100, 1600)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bgCol = runCatching { Color.parseColor(bgHex) }.getOrDefault(Color.parseColor("#182235"))
        val fgCol = runCatching { Color.parseColor(fgHex) }.getOrDefault(Color.parseColor("#2DD4BF"))
        c.drawColor(bgCol)
        val txt = label.ifBlank { "$w × $h" }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgCol
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = min(w, h) * 0.14f
        }
        val fm = p.fontMetrics
        val y = h / 2f - (fm.ascent + fm.descent) / 2f
        c.drawText(txt, w / 2f, y, p)
        return bmp
    }
}
