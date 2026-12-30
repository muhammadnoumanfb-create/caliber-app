package com.example.tools

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.net.URLDecoder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

object CreatorAndPrivacyEngines {

    // === REAL BITMAP LOADING (Zero-Permission Photo Picker Uri) ===
    fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int = 1280): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            while (max(bounds.outWidth / sample, bounds.outHeight / sample) > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null

            // Auto-rotate portrait/selfie photos using EXIF orientation
            val rotation = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f
            }.getOrDefault(0f)

            if (rotation != 0f) {
                val matrix = Matrix().apply { postRotate(rotation) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            } else {
                decoded
            }
        }.getOrNull()
    }

    fun shareBitmapToApps(
        context: Context,
        bitmap: Bitmap,
        filePrefix: String,
        chooserTitle: String = "Share Image",
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG,
        quality: Int = 100
    ): Result<Unit> = runCatching {
        val ext = if (format == Bitmap.CompressFormat.PNG) "png" else "jpg"
        val mime = if (format == Bitmap.CompressFormat.PNG) "image/png" else "image/jpeg"
        val dir = File(context.cacheDir, "shared_images").apply { mkdirs() }
        // Clean old temporary share files
        dir.listFiles()?.forEach { f ->
            if (System.currentTimeMillis() - f.lastModified() > 3_600_000L) f.delete()
        }
        val file = File(dir, "${filePrefix}_${System.currentTimeMillis()}.$ext")
        FileOutputStream(file).use { out -> bitmap.compress(format, quality, out) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        displayName: String,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG,
        quality: Int = 92
    ): Result<String> = runCatching {
        val ext = when (format) {
            Bitmap.CompressFormat.PNG -> "png"
            Bitmap.CompressFormat.WEBP_LOSSY, Bitmap.CompressFormat.WEBP_LOSSLESS -> "webp"
            else -> "jpg"
        }
        val mime = when (ext) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
        val fullName = "${displayName}_${System.currentTimeMillis()}.$ext"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fullName)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/CaliberStudio")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Could not create MediaStore record")
        resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(format, quality, out)
        } ?: throw IllegalStateException("Could not open output stream")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        "Pictures/CaliberStudio/$fullName"
    }

    enum class EnhanceMode(val label: String) {
        AUTO("Auto"),
        PORTRAIT("Portrait"),
        DEBLUR("Deblur HD"),
        LOW_LIGHT("Low Light"),
    }

    data class PhotoDiagnosis(
        val summary: String,
        val isPortrait: Boolean,
        val avgLuminance: Float,
        val blurScore: Float,       // lower = blurrier
        val noiseScore: Float,      // higher = noisier
        val recommendedSharpness: Float,
        val recommendedDenoise: Float,
        val recommendedLight: Float,
        val wbGainR: Float,
        val wbGainG: Float,
        val wbGainB: Float,
    )

    /**
     * Analyzes real photos (including portraits/selfies) on-device to detect:
     * - Skin-tone presence (YCbCr range)
     * - Soft focus / blur (Laplacian edge energy)
     * - Exposure & shadow darkness
     * - ISO grain / noise in flat patches
     * - Subtle color casts (clamped Gray-World white balance)
     */
    fun analyzePhoto(source: Bitmap): PhotoDiagnosis {
        val sampleW = 160.coerceAtMost(source.width)
        val sampleH = (source.height * sampleW / source.width.coerceAtLeast(1)).coerceIn(1, 160)
        val thumb = Bitmap.createScaledBitmap(source, sampleW, sampleH, true)
        val w = thumb.width
        val h = thumb.height
        val px = IntArray(w * h)
        thumb.getPixels(px, 0, w, 0, 0, w, h)

        var sumLum = 0.0
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var skinCount = 0
        val lum = FloatArray(w * h)

        for (i in px.indices) {
            val p = px[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val y = 0.299f * r + 0.587f * g + 0.114f * b
            lum[i] = y
            sumLum += y
            sumR += r
            sumG += g
            sumB += b

            val cb = 128f - 0.168736f * r - 0.331264f * g + 0.5f * b
            val cr = 128f + 0.5f * r - 0.418688f * g - 0.081312f * b
            if (y > 40f && cb in 77f..127f && cr in 133f..173f) skinCount++
        }

        val count = px.size.coerceAtLeast(1).toDouble()
        val avgLum = (sumLum / count).toFloat()
        val skinRatio = (skinCount / count).toFloat()
        val isPortrait = skinRatio > 0.11f

        // Estimate focus sharpness via 4-neighbor Laplacian variance and flat-area noise
        var lapSum = 0.0
        var lapSq = 0.0
        var flatNoiseSum = 0.0
        var flatCount = 0
        var interior = 0
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = lum[idx]
                val lap = abs(4f * c - lum[idx - 1] - lum[idx + 1] - lum[idx - w] - lum[idx + w])
                lapSum += lap
                lapSq += lap * lap
                interior++
                if (lap < 12f) {
                    val dx = abs(c - lum[idx - 1])
                    flatNoiseSum += dx
                    flatCount++
                }
            }
        }
        val nInt = interior.coerceAtLeast(1).toDouble()
        val meanLap = lapSum / nInt
        val lapStd = sqrt((lapSq / nInt - meanLap * meanLap).coerceAtLeast(0.0)).toFloat()
        val noiseScore = if (flatCount > 0) (flatNoiseSum / flatCount).toFloat() else 0f

        // Clamped Gray-World white balance (gentle so warm sunsets/portraits stay authentic)
        val meanR = (sumR / count).toFloat().coerceAtLeast(1f)
        val meanG = (sumG / count).toFloat().coerceAtLeast(1f)
        val meanB = (sumB / count).toFloat().coerceAtLeast(1f)
        val gray = (meanR + meanG + meanB) / 3f
        val gainR = (gray / meanR).coerceIn(0.90f, 1.10f)
        val gainG = (gray / meanG).coerceIn(0.92f, 1.08f)
        val gainB = (gray / meanB).coerceIn(0.90f, 1.12f)

        val blurFactor = ((28f - lapStd) / 20f).coerceIn(0f, 1f)
        val noiseFactor = ((noiseScore - 1.5f) / 4.5f).coerceIn(0f, 1f)
        val darkFactor = ((122f - avgLum) / 68f).coerceIn(0f, 1f)

        val recSharp = (0.38f + blurFactor * 0.50f - if (isPortrait) 0.08f else 0f).coerceIn(0.25f, 0.90f)
        val recDenoise = (0.18f + noiseFactor * 0.45f + if (isPortrait) 0.14f else 0f).coerceIn(0.15f, 0.80f)
        val recLight = (darkFactor * 0.22f + if (avgLum > 190f) -0.06f else 0f).coerceIn(-0.10f, 0.25f)

        val tags = mutableListOf<String>()
        if (isPortrait) tags.add("Portrait")
        if (blurFactor > 0.35f) tags.add("Soft focus")
        if (darkFactor > 0.28f) tags.add("Low light")
        if (noiseFactor > 0.35f) tags.add("Noisy")
        if (abs(gainR - 1f) > 0.05f || abs(gainB - 1f) > 0.05f) tags.add("Auto WB")
        val summary = if (tags.isEmpty()) "Balanced photo · Gentle polish" else "Auto fix: ${tags.joinToString(" · ")}"

        return PhotoDiagnosis(
            summary = summary,
            isPortrait = isPortrait,
            avgLuminance = avgLum,
            blurScore = lapStd,
            noiseScore = noiseScore,
            recommendedSharpness = recSharp,
            recommendedDenoise = recDenoise,
            recommendedLight = recLight,
            wbGainR = gainR,
            wbGainG = gainG,
            wbGainB = gainB,
        )
    }

    /**
     * Face-safe, halo-free multi-scale Photo Enhancer & Deblur pipeline:
     * 1. Optional 2x HD upscale BEFORE multi-scale sharpening
     * 2. Two-scale separable blur (3x3 fine detail + 5x5 local clarity/deblur)
     * 3. YCbCr skin-tone mask: keeps skin smooth & natural while keeping eyes, brows, hair & edges crisp
     * 4. Halo-clamped unsharp mask + edge-aware denoise
     * 5. Gentle Gray-World auto white balance + gamma shadow lift + natural vibrance
     */
    fun enhancePhoto(
        source: Bitmap,
        mode: EnhanceMode = EnhanceMode.AUTO,
        strength: Float = 0.72f,
        manualSharpness: Float? = null,
        manualSmoothness: Float? = null,
        manualBrightness: Float? = null,
        upscale2x: Boolean = false,
        diagnosis: PhotoDiagnosis = analyzePhoto(source),
    ): Bitmap {
        val working = if (upscale2x) {
            val maxSide = 2048f
            val scale = min(2f, maxSide / max(source.width, source.height).coerceAtLeast(1))
            val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val w = working.width
        val h = working.height
        val pixels = IntArray(w * h)
        working.getPixels(pixels, 0, w, 0, 0, w, h)

        val st = strength.coerceIn(0f, 1f)
        val modeParams = when (mode) {
            EnhanceMode.AUTO -> floatArrayOf(
                diagnosis.recommendedSharpness,
                diagnosis.recommendedDenoise,
                diagnosis.recommendedLight,
                if (diagnosis.isPortrait) 0.16f else 0.24f,
                0.55f,
                if (diagnosis.isPortrait) 0.08f else 0.14f,
            )
            EnhanceMode.PORTRAIT -> floatArrayOf(0.56f, 0.52f, 0.08f, 0.12f, 0.45f, 0.06f)
            EnhanceMode.DEBLUR -> floatArrayOf(0.95f, 0.28f, 0.03f, 0.30f, 0.35f, 0.10f)
            EnhanceMode.LOW_LIGHT -> floatArrayOf(0.50f, 0.72f, 0.22f, 0.18f, 0.60f, 0.08f)
        }
        val baseSharp = modeParams[0]
        val baseDenoise = modeParams[1]
        val baseLight = modeParams[2]
        val clarityBoost = modeParams[3]
        val wbBlend = modeParams[4]
        val satBoost = modeParams[5]

        val sharpEff = (manualSharpness ?: (baseSharp * (0.35f + st * 0.95f))).coerceIn(0f, 1.5f)
        val denoiseEff = (manualSmoothness ?: (baseDenoise * (0.35f + st * 0.90f))).coerceIn(0f, 1f)
        val lightEff = (manualBrightness ?: (baseLight * (0.35f + st * 0.85f))).coerceIn(-0.25f, 0.32f)
        val clarityEff = clarityBoost * st
        val wbAmt = wbBlend * st
        val vibAmt = satBoost * st

        // Precompute gamma LUT for smooth shadow lift without clipping highlights
        val gamma = (1f - lightEff * 0.95f).coerceIn(0.62f, 1.35f)
        val gammaLut = FloatArray(256) { i ->
            val v = (i / 255f).pow(gamma) * 255f
            // Subtle S-curve contrast anchored at midtone
            val c = (v - 128f) * (1f + clarityEff * 0.28f) + 128f
            c.coerceIn(0f, 255f)
        }

        // Two-scale blur: fine (3x3) for eyes/hair/text detail, medium (2-pass) for local deblur clarity
        val fineBlur = boxBlur3x3(pixels, w, h)
        val medBlur = if (clarityEff > 0.03f || sharpEff > 0.2f) boxBlur3x3(fineBlur, w, h) else fineBlur

        val wbR = 1f + (diagnosis.wbGainR - 1f) * wbAmt
        val wbG = 1f + (diagnosis.wbGainG - 1f) * wbAmt
        val wbB = 1f + (diagnosis.wbGainB - 1f) * wbAmt
        val protectSkin = mode == EnhanceMode.PORTRAIT || (mode == EnhanceMode.AUTO && diagnosis.isPortrait)

        val out = IntArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            val fb = fineBlur[i]
            val mb = medBlur[i]

            var r = ((p shr 16) and 0xFF).toFloat()
            var g = ((p shr 8) and 0xFF).toFloat()
            var b = (p and 0xFF).toFloat()
            val fr = ((fb shr 16) and 0xFF).toFloat()
            val fg = ((fb shr 8) and 0xFF).toFloat()
            val fbl = (fb and 0xFF).toFloat()
            val mr = ((mb shr 16) and 0xFF).toFloat()
            val mg = ((mb shr 8) and 0xFF).toFloat()
            val mbl = (mb and 0xFF).toFloat()

            // Soft YCbCr skin-tone mask (0 = non-skin/edge, 1 = smooth skin interior)
            val lum = 0.299f * r + 0.587f * g + 0.114f * b
            val skinMask = if (protectSkin) {
                val cb = 128f - 0.168736f * r - 0.331264f * g + 0.5f * b
                val cr = 128f + 0.5f * r - 0.418688f * g - 0.081312f * b
                if (lum > 45f && cb in 77f..127f && cr in 133f..173f) {
                    val distEdge = (abs(r - fr) + abs(g - fg) + abs(b - fbl)) / 3f
                    // Only soften low-edge skin; keep eyes, brows, lips & eyelashes fully crisp!
                    (1f - (distEdge / 18f)).coerceIn(0f, 1f)
                } else 0f
            } else 0f

            // Edge-aware denoise (stronger on flat noisy areas & skin interiors, off on crisp edges)
            if (denoiseEff > 0.02f) {
                val diff = (abs(r - fr) + abs(g - fg) + abs(b - fbl)) / 3f
                val threshold = 18f + skinMask * 10f
                if (diff < threshold) {
                    val wDenoise = denoiseEff * (1f - diff / threshold) * (0.55f + skinMask * 0.30f)
                    r += (fr - r) * wDenoise
                    g += (fg - g) * wDenoise
                    b += (fbl - b) * wDenoise
                }
            }

            // Two-scale halo-clamped unsharp mask (restores blurry facial features without harsh ringing)
            if (sharpEff > 0.02f) {
                val localSharp = sharpEff * (1f - skinMask * 0.62f)
                val fineDeltaR = r - fr
                val fineDeltaG = g - fg
                val fineDeltaB = b - fbl
                val edgeMag = abs(fineDeltaR) + abs(fineDeltaG) + abs(fineDeltaB)
                val fineAmount = if (edgeMag > 5f) localSharp * 1.15f else 0f
                val medAmount = localSharp * 0.45f

                val dr = (fineDeltaR * fineAmount + (r - mr) * medAmount).coerceIn(-28f, 28f)
                val dg = (fineDeltaG * fineAmount + (g - mg) * medAmount).coerceIn(-28f, 28f)
                val db = (fineDeltaB * fineAmount + (b - mbl) * medAmount).coerceIn(-28f, 28f)
                r += dr
                g += dg
                b += db
            }

            // Gentle Auto White Balance
            if (wbAmt > 0.02f) {
                r *= wbR
                g *= wbG
                b *= wbB
            }

            // Smooth gamma shadow lift + subtle S-curve via LUT
            r = gammaLut[r.roundToInt().coerceIn(0, 255)]
            g = gammaLut[g.roundToInt().coerceIn(0, 255)]
            b = gammaLut[b.roundToInt().coerceIn(0, 255)]

            // Skin-safe vibrance boost (boosts muted colors, avoids orange skin)
            if (vibAmt > 0.01f) {
                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val currentSat = (maxC - minC) / 255f
                val localVib = vibAmt * (1f - currentSat) * (1f - skinMask * 0.7f)
                val l2 = 0.299f * r + 0.587f * g + 0.114f * b
                r = l2 + (r - l2) * (1f + localVib)
                g = l2 + (g - l2) * (1f + localVib)
                b = l2 + (b - l2) * (1f + localVib)
            }

            val ir = r.roundToInt().coerceIn(0, 255)
            val ig = g.roundToInt().coerceIn(0, 255)
            val ib = b.roundToInt().coerceIn(0, 255)
            out[i] = (0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun boxBlur3x3(src: IntArray, w: Int, h: Int): IntArray {
        val temp = IntArray(w * h)
        val dst = IntArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val x0 = (x - 1).coerceAtLeast(0)
                val x2 = (x + 1).coerceAtMost(w - 1)
                val p0 = src[row + x0]; val p1 = src[row + x]; val p2 = src[row + x2]
                val r = (((p0 shr 16) and 0xFF) + ((p1 shr 16) and 0xFF) + ((p2 shr 16) and 0xFF)) / 3
                val g = (((p0 shr 8) and 0xFF) + ((p1 shr 8) and 0xFF) + ((p2 shr 8) and 0xFF)) / 3
                val b = ((p0 and 0xFF) + (p1 and 0xFF) + (p2 and 0xFF)) / 3
                temp[row + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        for (y in 0 until h) {
            val y0 = (y - 1).coerceAtLeast(0) * w
            val y1 = y * w
            val y2 = (y + 1).coerceAtMost(h - 1) * w
            for (x in 0 until w) {
                val p0 = temp[y0 + x]; val p1 = temp[y1 + x]; val p2 = temp[y2 + x]
                val r = (((p0 shr 16) and 0xFF) + ((p1 shr 16) and 0xFF) + ((p2 shr 16) and 0xFF)) / 3
                val g = (((p0 shr 8) and 0xFF) + ((p1 shr 8) and 0xFF) + ((p2 shr 8) and 0xFF)) / 3
                val b = ((p0 and 0xFF) + (p1 and 0xFF) + (p2 and 0xFF)) / 3
                dst[y1 + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return dst
    }

    /**
     * Real creator LUT color grading filter presets.
     */
    fun applyCreatorFilter(source: Bitmap, filterName: String): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            var r = ((p shr 16) and 0xFF).toFloat()
            var g = ((p shr 8) and 0xFF).toFloat()
            var b = (p and 0xFF).toFloat()
            val lum = 0.299f * r + 0.587f * g + 0.114f * b
            when (filterName) {
                "Teal & Orange" -> {
                    val t = lum / 255f
                    r = r + (t - 0.35f) * 42f
                    g = g + (0.5f - abs(t - 0.5f)) * 12f
                    b = b + (0.55f - t) * 52f
                }
                "Matte Film" -> {
                    r = 18f + r * 0.88f
                    g = 16f + g * 0.86f
                    b = 20f + b * 0.82f
                }
                "Golden Hour" -> {
                    r = r * 1.12f + 12f
                    g = g * 1.03f + 5f
                    b = b * 0.84f
                }
                "Noir B&W" -> {
                    val bw = ((lum - 128f) * 1.32f + 128f).coerceIn(0f, 255f)
                    r = bw; g = bw; b = bw
                }
                "Punchy Vivid" -> {
                    r = lum + (r - lum) * 1.42f
                    g = lum + (g - lum) * 1.42f
                    b = lum + (b - lum) * 1.42f
                    r = (r - 128f) * 1.15f + 128f
                    g = (g - 128f) * 1.15f + 128f
                    b = (b - 128f) * 1.15f + 128f
                }
            }
            out[i] = (0xFF shl 24) or
                (r.roundToInt().coerceIn(0, 255) shl 16) or
                (g.roundToInt().coerceIn(0, 255) shl 8) or
                b.roundToInt().coerceIn(0, 255)
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Extract top 5 quantized dominant palette colors from a photo.
     */
    fun extractDominantPalette(bitmap: Bitmap): List<String> {
        val tiny = Bitmap.createScaledBitmap(bitmap, 48, 48, true)
        val pixels = IntArray(48 * 48)
        tiny.getPixels(pixels, 0, 48, 0, 0, 48, 48)
        val buckets = mutableMapOf<Int, Int>()
        for (p in pixels) {
            val r = (((p shr 16) and 0xFF) / 32) * 32 + 16
            val g = (((p shr 8) and 0xFF) / 32) * 32 + 16
            val b = ((p and 0xFF) / 32) * 32 + 16
            val key = (r.coerceAtMost(255) shl 16) or (g.coerceAtMost(255) shl 8) or b.coerceAtMost(255)
            buckets[key] = (buckets[key] ?: 0) + 1
        }
        return buckets.entries.sortedByDescending { it.value }.take(5).map { (rgb, _) ->
            "#%06X".format(rgb and 0xFFFFFF)
        }
    }

    fun compressBitmapSizeEstimate(bitmap: Bitmap, format: Bitmap.CompressFormat, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(format, quality.coerceIn(5, 100), out)
        return out.toByteArray()
    }

    fun resizeBitmapPreserveRatio(src: Bitmap, targetW: Int, targetH: Int, cropCenter: Boolean): Bitmap {
        if (!cropCenter) {
            val ratio = min(targetW.toFloat() / src.width, targetH.toFloat() / src.height)
            val nw = (src.width * ratio).roundToInt().coerceAtLeast(1)
            val nh = (src.height * ratio).roundToInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(src, nw, nh, true)
        }
        val targetRatio = targetW.toFloat() / targetH
        val srcRatio = src.width.toFloat() / src.height
        val (cw, ch, cx, cy) = if (srcRatio > targetRatio) {
            val newW = (src.height * targetRatio).roundToInt()
            listOf(newW, src.height, (src.width - newW) / 2, 0)
        } else {
            val newH = (src.width / targetRatio).roundToInt()
            listOf(src.width, newH, 0, (src.height - newH) / 2)
        }
        val cropped = Bitmap.createBitmap(src, cx.coerceAtLeast(0), cy.coerceAtLeast(0), cw.coerceAtLeast(1), ch.coerceAtLeast(1))
        return Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
    }

    /**
     * Generates a built-in demo soft portrait/cityscape graphic so users can test
     * Photo Enhancer immediately even before picking from gallery.
     */
    fun createSampleBlurryBitmap(): Bitmap {
        val w = 360; val h = 240
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val grad = android.graphics.LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(Color.parseColor("#2B4162"), Color.parseColor("#D96B43"), Color.parseColor("#F3D5A5")),
            null, android.graphics.Shader.TileMode.CLAMP
        )
        val paint = android.graphics.Paint().apply { shader = grad }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
        // Architectural skyline silhouettes + sun disk
        paint.color = Color.parseColor("#FFF4DE")
        c.drawCircle(255f, 82f, 34f, paint)
        paint.color = Color.parseColor("#1D1A18")
        c.drawRect(24f, 128f, 84f, 240f, paint)
        c.drawRect(78f, 92f, 134f, 240f, paint)
        c.drawRect(130f, 144f, 198f, 240f, paint)
        c.drawRect(194f, 108f, 250f, 240f, paint)
        c.drawRect(246f, 152f, 336f, 240f, paint)
        // Windows
        paint.color = Color.parseColor("#F9C784")
        for (wy in 108..210 step 18) {
            c.drawRect(90f, wy.toFloat(), 102f, (wy + 8).toFloat(), paint)
            c.drawRect(110f, wy.toFloat(), 122f, (wy + 8).toFloat(), paint)
        }
        // Intentionally soften twice to demonstrate deblur/unsharp mask visibly
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        val soft = boxBlur3x3(boxBlur3x3(pixels, w, h), w, h)
        return Bitmap.createBitmap(soft, w, h, Bitmap.Config.ARGB_8888)
    }

    // === PRIVACY & AD-DOMAIN SHIELD UTILITIES ===
    private val trackerParams = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id",
        "fbclid", "gclid", "dclid", "msclkid", "yclid", "ttclid", "twclid",
        "si", "igshid", "igsh", "feature", "ref", "ref_src", "ref_url",
        "mc_cid", "mc_eid", "_ga", "_gl", "spm", "scm", "tag", "aff_id", "mkt_tok"
    )

    data class CleanLinkResult(val cleanedUrl: String, val removedParams: List<String>)

    fun stripTrackingParams(rawUrl: String): Result<CleanLinkResult> = runCatching {
        val uri = URI(rawUrl.trim())
        val query = uri.rawQuery ?: return@runCatching CleanLinkResult(rawUrl.trim(), emptyList())
        val kept = mutableListOf<String>()
        val removed = mutableListOf<String>()
        query.split("&").filter { it.isNotEmpty() }.forEach { pair ->
            val key = URLDecoder.decode(pair.substringBefore("="), "UTF-8").lowercase()
            if (key in trackerParams || key.startsWith("utm_") || key.startsWith("pk_") || key.startsWith("oly_")) {
                removed.add(key)
            } else {
                kept.add(pair)
            }
        }
        val cleaned = URI(
            uri.scheme,
            uri.authority,
            uri.path,
            if (kept.isEmpty()) null else kept.joinToString("&"),
            uri.fragment
        ).toASCIIString()
        CleanLinkResult(cleaned, removed)
    }

    data class PrivateDnsProvider(val name: String, val hostname: String, val note: String)

    val privateDnsProviders = listOf(
        PrivateDnsProvider("AdGuard DNS", "dns.adguard-dns.com", "Blocks system-wide ad, tracker & telemetry domains via Android Private DNS (DoT)."),
        PrivateDnsProvider("NextDNS (Setup)", "dns.nextdns.io", "Customizable per-app blocklists (create personal ID at nextdns.io)."),
        PrivateDnsProvider("Control D (Ads & Trackers)", "p2.freedns.controld.com", "Free encrypted DoT resolver blocking ads and analytics domains."),
        PrivateDnsProvider("Quad9 (Malware Shield)", "dns.quad9.net", "Blocks phishing & malicious C2 domains with zero logging."),
        PrivateDnsProvider("Mullvad Adblock DNS", "adblock.dns.mullvad.net", "Privacy-first ad & tracker blocking DNS-over-TLS."),
    )

    val commonAdDomains = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "google-analytics.com",
        "adservice.google.com", "pagead2.googlesyndication.com", "ads.youtube.com",
        "graph.instagram.com", "analytics.tiktok.com", "ads-api.twitter.com",
        "scorecardresearch.com", "taboola.com", "outbrain.com", "app-measurement.com",
        "crashlyticsreports-pa.googleapis.com", "events.data.microsoft.com", "telemetry.mozilla.org"
    )

    fun buildHostsBlocklist(domains: List<String>, mode: String): String {
        val clean = domains.map { it.trim().lowercase() }.filter { it.isNotEmpty() && it.contains(".") }.distinct()
        return when (mode) {
            "uBlock" -> clean.joinToString("\n") { "||$it^" }
            "AdGuard" -> clean.joinToString("\n") { "||$it^\$important" }
            "Dnsmasq" -> clean.joinToString("\n") { "address=/$it/0.0.0.0" }
            else -> buildString {
                appendLine("# Custom Offline Hosts Blocklist (${clean.size} domains)")
                clean.forEach { appendLine("0.0.0.0 $it") }
            }.trimEnd()
        }
    }

    // === CREATOR SEO TITLE ANALYZER ===
    data class TitleAudit(
        val score: Int,
        val verdict: String,
        val tips: List<String>,
        val hasNumber: Boolean,
        val hasPowerWord: Boolean,
        val charCount: Int,
    )

    private val powerWords = setOf(
        "free", "best", "secret", "ultimate", "fast", "easy", "guide", "tutorial", "hack", "tips",
        "mistakes", "proven", "complete", "step", "new", "honest", "review", "truth", "never", "stop",
        "why", "how", "vs", "top", "fix", "clean", "pro", "real", "offline", "save"
    )

    fun auditCreatorTitle(title: String): TitleAudit {
        val t = title.trim()
        val len = t.length
        val lower = t.lowercase()
        val words = lower.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        val hasNumber = t.any { it.isDigit() }
        val hasPower = words.any { it in powerWords }
        val hasHook = t.contains("?") || t.contains(":") || t.contains("—") || t.contains("|") || t.contains("(")
        var score = 40
        val tips = mutableListOf<String>()
        if (len in 35..65) score += 20 else tips.add("Ideal YouTube title length is 35–65 chars (currently $len).")
        if (hasNumber) score += 15 else tips.add("Add a number (e.g. \"5 Tips\", \"2026\", \"in 60s\") to boost CTR.")
        if (hasPower) score += 15 else tips.add("Include a hook/power word (Guide, Honest, Mistakes, Pro, Secret).")
        if (hasHook) score += 10 else tips.add("Use a separator (: | —) or question mark to create curiosity.")
        val clamped = score.coerceIn(0, 100)
        val verdict = when {
            clamped >= 85 -> "High-CTR Hook"
            clamped >= 65 -> "Solid Title"
            clamped >= 45 -> "Needs Polish"
            else -> "Too Generic"
        }
        return TitleAudit(clamped, verdict, tips, hasNumber, hasPower, len)
    }

    // === AUDIO / BPM / TIMECODE ===
    fun delayTimesMs(bpm: Double): Map<String, String> {
        if (bpm <= 0) return emptyMap()
        val quarter = 60_000.0 / bpm
        return linkedMapOf(
            "1/1 Whole Note" to "%.1f ms".format(quarter * 4.0),
            "1/2 Half Note" to "%.1f ms".format(quarter * 2.0),
            "1/4 Quarter Note" to "%.1f ms".format(quarter),
            "1/8 Eighth Note" to "%.1f ms".format(quarter / 2.0),
            "1/8 Dotted" to "%.1f ms".format(quarter * 0.75),
            "1/8 Triplet" to "%.1f ms".format(quarter / 3.0),
            "1/16 Sixteenth" to "%.1f ms".format(quarter / 4.0),
            "Pre-Delay / Slapback" to "%.1f ms".format(quarter / 8.0),
        )
    }

    fun formatSmpte(totalSeconds: Double, fps: Int): String {
        val totalFrames = (totalSeconds.coerceAtLeast(0.0) * fps).roundToInt()
        val f = totalFrames % fps
        val s = (totalFrames / fps) % 60
        val m = (totalFrames / (fps * 60)) % 60
        val h = totalFrames / (fps * 3600)
        return "%02d:%02d:%02d:%02d".format(h, m, s, f)
    }
}
