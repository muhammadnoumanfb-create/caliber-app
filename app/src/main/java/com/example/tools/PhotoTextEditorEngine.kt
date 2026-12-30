package com.example.tools

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class TextFontStyle(val label: String) {
    AUTO("Auto"),
    SANS("Sans"),
    BOLD("Bold"),
    SERIF("Serif"),
    MONO("Mono"),
}

enum class TextAlignMode(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
}

data class TextRegion(
    val id: Int,
    val originalText: String,
    val editedText: String,
    val bounds: Rect,
    val bgColor: Int,
    val fgColor: Int,
    val angleDeg: Float = 0f,
    val detectedBold: Boolean = false,
    val useSmoothPatch: Boolean = true,
    val fontStyle: TextFontStyle = TextFontStyle.AUTO,
    val align: TextAlignMode = TextAlignMode.LEFT,
    val sizeScale: Float = 1f,
    val customFgColor: Int? = null,
    val customBgColor: Int? = null,
    val padPx: Int = 3,
    val isDeleted: Boolean = false,
    val isManual: Boolean = false,
) {
    val isModified: Boolean
        get() = isManual ||
            isDeleted ||
            editedText != originalText ||
            customFgColor != null ||
            customBgColor != null ||
            sizeScale != 1f ||
            fontStyle != TextFontStyle.AUTO ||
            align != TextAlignMode.LEFT
}

object PhotoTextEditorEngine {

    /**
     * Runs bundled on-device ML Kit OCR (100% offline) and returns surgical line-level
     * text regions with sampled background/foreground colors and rotation angles.
     */
    suspend fun detectTextRegions(bitmap: Bitmap): Result<List<TextRegion>> =
        suspendCancellableCoroutine { cont ->
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            cont.invokeOnCancellation {
                runCatching { recognizer.close() }
            }
            try {
                val image = InputImage.fromBitmap(bitmap, 0)
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        val regions = mutableListOf<TextRegion>()
                        var nextId = 1
                        for (block in visionText.textBlocks) {
                            for (line in block.lines) {
                                val box = line.boundingBox ?: continue
                                val txt = line.text.trim()
                                if (txt.isEmpty() || box.width() < 6 || box.height() < 6) continue
                                val safeBox = Rect(
                                    box.left.coerceIn(0, bitmap.width - 1),
                                    box.top.coerceIn(0, bitmap.height - 1),
                                    box.right.coerceIn(1, bitmap.width),
                                    box.bottom.coerceIn(1, bitmap.height),
                                )
                                if (safeBox.width() < 4 || safeBox.height() < 4) continue
                                val angle = estimateAngleDegrees(line.cornerPoints?.map { it.x.toFloat() to it.y.toFloat() })
                                val analysis = analyzeRegionColors(bitmap, safeBox)
                                regions.add(
                                    TextRegion(
                                        id = nextId++,
                                        originalText = txt,
                                        editedText = txt,
                                        bounds = safeBox,
                                        bgColor = analysis.bgColor,
                                        fgColor = analysis.fgColor,
                                        angleDeg = angle,
                                        detectedBold = analysis.looksBold,
                                        useSmoothPatch = true,
                                        padPx = (safeBox.height() * 0.08f).roundToInt().coerceIn(2, 8)
                                    )
                                )
                            }
                        }
                        recognizer.close()
                        if (cont.isActive) {
                            // Top-to-bottom, left-to-right reading order
                            val sorted = regions.sortedWith(compareBy({ it.bounds.top / 20 }, { it.bounds.left }))
                            cont.resume(Result.success(sorted))
                        }
                    }
                    .addOnFailureListener { err ->
                        recognizer.close()
                        if (cont.isActive) cont.resume(Result.failure(err))
                    }
            } catch (t: Throwable) {
                runCatching { recognizer.close() }
                if (cont.isActive) cont.resume(Result.failure(t))
            }
        }

    data class RegionColorAnalysis(
        val bgColor: Int,
        val fgColor: Int,
        val looksBold: Boolean,
    )

    internal fun estimateAngleDegrees(corners: List<Pair<Float, Float>>?): Float {
        if (corners == null || corners.size < 2) return 0f
        val dx = corners[1].first - corners[0].first
        val dy = corners[1].second - corners[0].second
        if (hypot(dx.toDouble(), dy.toDouble()) < 8.0) return 0f
        val deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        return if (abs(deg) < 1.2f || abs(deg) > 35f) 0f else deg
    }

    /**
     * Samples the perimeter ring right outside the text box to determine median background color
     * and compares interior pixels to estimate the dominant foreground ink color & stroke density.
     */
    fun analyzeRegionColors(bitmap: Bitmap, box: Rect): RegionColorAnalysis {
        val w = bitmap.width
        val h = bitmap.height
        val pad = max(2, min(6, box.height() / 6))
        val ringR = ArrayList<Int>(64)
        val ringG = ArrayList<Int>(64)
        val ringB = ArrayList<Int>(64)

        val x0 = (box.left - pad).coerceIn(0, w - 1)
        val x1 = (box.right + pad).coerceIn(0, w - 1)
        val y0 = (box.top - pad).coerceIn(0, h - 1)
        val y1 = (box.bottom + pad).coerceIn(0, h - 1)
        val stepX = max(1, (x1 - x0) / 18)
        val stepY = max(1, (y1 - y0) / 10)

        for (x in x0..x1 step stepX) {
            listOf(y0, y1).forEach { y ->
                val p = bitmap.getPixel(x, y)
                ringR.add(Color.red(p))
                ringG.add(Color.green(p))
                ringB.add(Color.blue(p))
            }
        }
        for (y in y0..y1 step stepY) {
            listOf(x0, x1).forEach { x ->
                val p = bitmap.getPixel(x, y)
                ringR.add(Color.red(p))
                ringG.add(Color.green(p))
                ringB.add(Color.blue(p))
            }
        }

        val bgR = median(ringR, 255)
        val bgG = median(ringG, 255)
        val bgB = median(ringB, 255)
        val bgColor = Color.rgb(bgR, bgG, bgB)

        // Sample interior pixels and measure distance from background to find ink color
        val ix0 = box.left.coerceIn(0, w - 1)
        val ix1 = (box.right - 1).coerceIn(ix0, w - 1)
        val iy0 = box.top.coerceIn(0, h - 1)
        val iy1 = (box.bottom - 1).coerceIn(iy0, h - 1)
        val iStepX = max(1, (ix1 - ix0) / 28)
        val iStepY = max(1, (iy1 - iy0) / 14)

        val candidates = ArrayList<Pair<Int, Int>>(120) // distance to color
        var totalSamples = 0
        var strongInkSamples = 0
        for (y in iy0..iy1 step iStepY) {
            for (x in ix0..ix1 step iStepX) {
                val p = bitmap.getPixel(x, y)
                val dr = Color.red(p) - bgR
                val dg = Color.green(p) - bgG
                val db = Color.blue(p) - bgB
                val distSq = dr * dr + dg * dg + db * db
                totalSamples++
                if (distSq > 2200) {
                    strongInkSamples++
                    candidates.add(distSq to p)
                }
            }
        }

        val fgColor = if (candidates.isNotEmpty()) {
            candidates.sortByDescending { it.first }
            val topCount = max(1, (candidates.size * 0.35f).roundToInt())
            val top = candidates.take(topCount)
            val fgR = median(top.map { Color.red(it.second) }, if (luminance(bgColor) > 0.5) 20 else 245)
            val fgG = median(top.map { Color.green(it.second) }, if (luminance(bgColor) > 0.5) 20 else 245)
            val fgB = median(top.map { Color.blue(it.second) }, if (luminance(bgColor) > 0.5) 20 else 245)
            Color.rgb(fgR, fgG, fgB)
        } else {
            if (luminance(bgColor) > 0.5) Color.rgb(22, 21, 19) else Color.WHITE
        }

        val inkRatio = if (totalSamples > 0) strongInkSamples.toFloat() / totalSamples else 0f
        val looksBold = inkRatio > 0.34f
        return RegionColorAnalysis(bgColor, fgColor, looksBold)
    }

    /**
     * Renders a new Bitmap leaving every pixel OUTSIDE modified bounding boxes completely untouched.
     */
    fun renderEditedBitmap(source: Bitmap, regions: List<TextRegion>): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)

        regions.forEach { region ->
            if (!region.isModified) return@forEach

            val pad = region.padPx.coerceIn(0, 16)
            val patchRect = Rect(
                (region.bounds.left - pad).coerceIn(0, out.width - 1),
                (region.bounds.top - pad).coerceIn(0, out.height - 1),
                (region.bounds.right + pad).coerceIn(1, out.width),
                (region.bounds.bottom + pad).coerceIn(1, out.height),
            )

            // 1. Surgical background patch (only inside the text region; manual overlays stay transparent by default)
            if (!region.isManual || region.customBgColor != null) {
                if (region.customBgColor != null || !region.useSmoothPatch) {
                    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = region.customBgColor ?: region.bgColor
                        style = Paint.Style.FILL
                    }
                    canvas.drawRoundRect(RectF(patchRect), 4f, 4f, fillPaint)
                } else {
                    applySmoothBorderPatch(source, out, patchRect, region.bgColor)
                }
            }

            // 2. Skip drawing replacement text if erased or emptied
            if (region.isDeleted || region.editedText.isBlank()) return@forEach

            // 3. Redraw matched text inside the exact original bounding box
            val textColor = region.customFgColor ?: region.fgColor
            val bgRef = region.customBgColor ?: region.bgColor
            val typeface = when (region.fontStyle) {
                TextFontStyle.AUTO -> if (region.detectedBold) Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) else Typeface.SANS_SERIF
                TextFontStyle.SANS -> Typeface.SANS_SERIF
                TextFontStyle.BOLD -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                TextFontStyle.SERIF -> Typeface.SERIF
                TextFontStyle.MONO -> Typeface.MONOSPACE
            }

            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                this.typeface = typeface
                isSubpixelText = true
                textAlign = when (region.align) {
                    TextAlignMode.LEFT -> Paint.Align.LEFT
                    TextAlignMode.CENTER -> Paint.Align.CENTER
                    TextAlignMode.RIGHT -> Paint.Align.RIGHT
                }
            }

            // Fit font size to match original box height AND avoid overflowing box width
            val targetH = region.bounds.height().toFloat().coerceAtLeast(10f)
            val baseSize = (targetH * 0.90f * region.sizeScale).coerceIn(8f, 360f)
            paint.textSize = baseSize

            val maxDrawWidth = max(region.bounds.width().toFloat() * 1.04f, 16f)
            val measured = paint.measureText(region.editedText)
            if (measured > maxDrawWidth && measured > 0f) {
                paint.textSize = (baseSize * (maxDrawWidth / measured)).coerceAtLeast(8f)
            }

            // Subtle matching drop shadow when drawing bright ink on dark/photo backgrounds
            if (luminance(textColor) > 0.72 && luminance(bgRef) < 0.45) {
                paint.setShadowLayer(2f, 0f, 1f, Color.argb(90, 0, 0, 0))
            }

            val fm = paint.fontMetrics
            val baselineY = region.bounds.exactCenterY() - (fm.ascent + fm.descent) / 2f
            val anchorX = when (region.align) {
                TextAlignMode.LEFT -> region.bounds.left.toFloat()
                TextAlignMode.CENTER -> region.bounds.exactCenterX()
                TextAlignMode.RIGHT -> region.bounds.right.toFloat()
            }

            canvas.save()
            if (region.angleDeg != 0f) {
                canvas.rotate(region.angleDeg, region.bounds.exactCenterX(), region.bounds.exactCenterY())
            }
            canvas.drawText(region.editedText, anchorX, baselineY, paint)
            canvas.restore()
        }

        return out
    }

    /**
     * Smoothly interpolates the 4 border edges from the untouched source image across
     * the text box using inverse-distance / bilinear blending with a 2px feather edge.
     */
    private fun applySmoothBorderPatch(source: Bitmap, target: Bitmap, rect: Rect, fallbackBg: Int) {
        val w = source.width
        val h = source.height
        val rw = rect.width().coerceAtLeast(1)
        val rh = rect.height().coerceAtLeast(1)
        val topY = (rect.top - 1).coerceIn(0, h - 1)
        val botY = rect.bottom.coerceIn(0, h - 1)
        val leftX = (rect.left - 1).coerceIn(0, w - 1)
        val rightX = rect.right.coerceIn(0, w - 1)

        // Blend border pixels gently toward median fallback to suppress neighboring stroke spikes
        fun safeEdgePixel(x: Int, y: Int): Int {
            val p = source.getPixel(x.coerceIn(0, w - 1), y.coerceIn(0, h - 1))
            val dr = abs(Color.red(p) - Color.red(fallbackBg))
            val dg = abs(Color.green(p) - Color.green(fallbackBg))
            val db = abs(Color.blue(p) - Color.blue(fallbackBg))
            return if (dr + dg + db > 140) fallbackBg else p
        }

        val topRow = IntArray(rw) { dx -> safeEdgePixel(rect.left + dx, topY) }
        val botRow = IntArray(rw) { dx -> safeEdgePixel(rect.left + dx, botY) }
        val leftCol = IntArray(rh) { dy -> safeEdgePixel(leftX, rect.top + dy) }
        val rightCol = IntArray(rh) { dy -> safeEdgePixel(rightX, rect.top + dy) }

        val pixels = IntArray(rw * rh)
        for (dy in 0 until rh) {
            val v = if (rh > 1) dy.toFloat() / (rh - 1) else 0.5f
            val lPix = leftCol[dy]
            val rPix = rightCol[dy]
            val edgeFadeY = min(dy + 1, rh - dy).coerceAtMost(2) / 2f
            for (dx in 0 until rw) {
                val u = if (rw > 1) dx.toFloat() / (rw - 1) else 0.5f
                val tPix = topRow[dx]
                val bPix = botRow[dx]

                // Bilinear vertical + horizontal interpolation weighted equally
                val vr = Color.red(tPix) * (1f - v) + Color.red(bPix) * v
                val vg = Color.green(tPix) * (1f - v) + Color.green(bPix) * v
                val vb = Color.blue(tPix) * (1f - v) + Color.blue(bPix) * v

                val hr = Color.red(lPix) * (1f - u) + Color.red(rPix) * u
                val hg = Color.green(lPix) * (1f - u) + Color.green(rPix) * u
                val hb = Color.blue(lPix) * (1f - u) + Color.blue(rPix) * u

                val pr = (vr * 0.55f + hr * 0.45f).roundToInt().coerceIn(0, 255)
                val pg = (vg * 0.55f + hg * 0.45f).roundToInt().coerceIn(0, 255)
                val pb = (vb * 0.55f + hb * 0.45f).roundToInt().coerceIn(0, 255)

                val edgeFadeX = min(dx + 1, rw - dx).coerceAtMost(2) / 2f
                val alpha = min(edgeFadeX, edgeFadeY)
                if (alpha < 0.99f) {
                    val orig = source.getPixel(rect.left + dx, rect.top + dy)
                    val mr = (Color.red(orig) * (1f - alpha) + pr * alpha).roundToInt().coerceIn(0, 255)
                    val mg = (Color.green(orig) * (1f - alpha) + pg * alpha).roundToInt().coerceIn(0, 255)
                    val mb = (Color.blue(orig) * (1f - alpha) + pb * alpha).roundToInt().coerceIn(0, 255)
                    pixels[dy * rw + dx] = Color.rgb(mr, mg, mb)
                } else {
                    pixels[dy * rw + dx] = Color.rgb(pr, pg, pb)
                }
            }
        }
        target.setPixels(pixels, 0, rw, rect.left, rect.top, rw, rh)
    }

    private fun median(values: List<Int>, fallback: Int): Int {
        if (values.isEmpty()) return fallback
        val sorted = values.sorted()
        return sorted[sorted.size / 2]
    }

    private fun luminance(color: Int): Double {
        return (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0
    }

    /**
     * Generates a clean 1080×720 sample poster card so users can test live OCR copy & in-image
     * text editing immediately without uploading a photo first.
     */
    fun createSamplePosterBitmap(): Bitmap {
        val w = 1080
        val h = 720
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        // Warm studio gradient background (with solid base fill)
        c.drawColor(Color.parseColor("#F6F3EC"))
        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                Color.parseColor("#F6F3EC"),
                Color.parseColor("#E5DDD0"),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

        // Accent graphic shape (must stay untouched after editing text!)
        val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E04826") }
        c.drawCircle(930f, 150f, 120f, accent)
        val darkCard = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#161513") }
        c.drawRoundRect(RectF(72f, 470f, 1008f, 640f), 26f, 26f, darkCard)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#161513")
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 78f
        }
        c.drawText("SUMMER SALE 2026", 76f, 190f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E04826")
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 54f
        }
        c.drawText("SAVE 40% TODAY", 76f, 290f, subPaint)

        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#3E3A35")
            typeface = Typeface.SANS_SERIF
            textSize = 42f
        }
        c.drawText("Open Daily: 10 AM - 9 PM", 76f, 385f, bodyPaint)

        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 44f
        }
        c.drawText("Main Street Studio, Hall B", 118f, 545f, whitePaint)

        val smallWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F6F3EC")
            typeface = Typeface.SANS_SERIF
            textSize = 36f
        }
        c.drawText("Promo Code: CALIBER20", 118f, 602f, smallWhite)

        return bmp
    }
}
