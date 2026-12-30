package com.example.tools

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class WallpaperTarget(val label: String) {
    HOME("Home Screen"),
    LOCK("Lock Screen"),
    BOTH("Home + Lock")
}

enum class WallpaperResolution(val label: String, val width: Int, val height: Int) {
    FHD("1080p FHD", 1080, 1920),
    QHD("1440p QHD", 1440, 2560),
    UHD_4K("4K UHD", 2160, 3840)
}

enum class WallpaperStyle(val label: String, val tagline: String) {
    AURORA_BLURS("Aurora Blurs", "Flowing northern-lights ribbons & ambient glow"),
    GRADIENT_MESH("Gradient Mesh", "Organic multi-point silk color blends"),
    PARTICLE_WAVES("Particle Waves", "Depth-layered undulating starlight dots"),
    NEURAL_CURVES("Neural Curves", "Interwoven luminous Bezier ribbons"),
    BOKEH_BLOOM("Bokeh Bloom", "Soft-focus cinematic optical light orbs"),
    LAYERED_WAVES("Layered Waves", "Minimalist horizon paper strata"),
    SPECTRUM_DOTS("Spectrum Dots", "Chromatic radial halftone energy field"),
    SOFT_GRADIENT("Soft Gradient", "Ultra-clean velvet studio dusk wash"),
    SNOWFLAKES("Snowflakes", "Calm winter crystalline drift on dusk sky")
}

enum class PatternStyle(val label: String, val tagline: String) {
    ISOMETRIC_CUBES("Isometric Cubes", "3D shaded tumbling architectural blocks"),
    HEX_GRID("Hex Grid", "Precision honeycomb facets with subtle sheen"),
    BAUHAUS_TILES("Bauhaus Tiles", "Playful modernist quarter-circle geometry"),
    CONCENTRIC_ARCS("Concentric Arcs", "Rhythmic Swiss overlapping rings"),
    DIAGONAL_STRIPES("Diagonal Stripes", "Crisp angled ribbon bands with depth"),
    DOT_MATRIX("Dot Matrix", "Wave-scaled minimalist halftone dots"),
    MINIMAL_GRID("Minimal Grid", "Blueprint micro-grid with accent nodes"),
    FLOW_WAVES("Flow Waves", "Clean vector contour wave lines")
}

data class WallpaperPalette(
    val id: String,
    val name: String,
    val colors: List<Int> // 4-5 ARGB colors; index 0 is deepest backdrop
)

data class MeshPreset(
    val id: String,
    val name: String,
    val colors: List<Int>, // 5 ARGB colors
    val defaultGrain: Float = 0.14f,
    val defaultSoftness: Float = 0.72f
)

data class WallpaperFilterParams(
    val blurStrength: Float = 0f,     // 0f..1f
    val brightness: Float = 0f,       // -0.45f..0.45f
    val saturation: Float = 1f,       // 0f..2f
    val amoledDim: Float = 0f         // 0f..0.85f
)

object WallpaperEngine {

    val curatedPalettes: List<WallpaperPalette> = listOf(
        WallpaperPalette("studio_ember", "Studio Ember", listOf(0xFF151210.toInt(), 0xFF4A1E15.toInt(), 0xFFE04826.toInt(), 0xFFF29B4B.toInt(), 0xFFF6E7CE.toInt())),
        WallpaperPalette("aurora_pine", "Aurora Pine", listOf(0xFF071318.toInt(), 0xFF0E3B43.toInt(), 0xFF1FA37E.toInt(), 0xFF67E8B5.toInt(), 0xFF38BDF8.toInt())),
        WallpaperPalette("tokyo_dusk", "Tokyo Dusk", listOf(0xFF0B0A1F.toInt(), 0xFF281A4D.toInt(), 0xFFE13A8E.toInt(), 0xFF4CC9F0.toInt(), 0xFFFFB703.toInt())),
        WallpaperPalette("nordic_mist", "Nordic Mist", listOf(0xFF131B24.toInt(), 0xFF294156.toInt(), 0xFF5D8AA8.toInt(), 0xFFA3C9DC.toInt(), 0xFFE8F1F5.toInt())),
        WallpaperPalette("sage_paper", "Sage Paper", listOf(0xFF14211D.toInt(), 0xFF2F5246.toInt(), 0xFF6C9A8B.toInt(), 0xFFBFD4C5.toInt(), 0xFFF4F1E8.toInt())),
        WallpaperPalette("amber_noir", "Amber Noir", listOf(0xFF09090B.toInt(), 0xFF271C0F.toInt(), 0xFFD97706.toInt(), 0xFFFBBF24.toInt(), 0xFFFFF3C4.toInt())),
        WallpaperPalette("ocean_glass", "Ocean Glass", listOf(0xFF040D1A.toInt(), 0xFF0A2E5C.toInt(), 0xFF0077B6.toInt(), 0xFF00B4D8.toInt(), 0xFF90E0EF.toInt())),
        WallpaperPalette("sunset_peach", "Sunset Peach", listOf(0xFF2A1424.toInt(), 0xFF7B2848.toInt(), 0xFFE55D5B.toInt(), 0xFFF6A170.toInt(), 0xFFFFDFC3.toInt())),
        WallpaperPalette("royal_velvet", "Royal Velvet", listOf(0xFF0D0916.toInt(), 0xFF2F1854.toInt(), 0xFF6D28D9.toInt(), 0xFFA78BFA.toInt(), 0xFFF472B6.toInt())),
        WallpaperPalette("espresso_gold", "Espresso Gold", listOf(0xFF120D0A.toInt(), 0xFF332318.toInt(), 0xFF7C5332.toInt(), 0xFFCFA268.toInt(), 0xFFF5E6C8.toInt())),
        WallpaperPalette("mint_soda", "Mint Soda", listOf(0xFF0B1F1E.toInt(), 0xFF134E4A.toInt(), 0xFF2DD4BF.toInt(), 0xFF99F6E4.toInt(), 0xFFFEF08A.toInt())),
        WallpaperPalette("crimson_mono", "Crimson Mono", listOf(0xFF0A0A0A.toInt(), 0xFF261214.toInt(), 0xFF991B1B.toInt(), 0xFFEF4444.toInt(), 0xFFFCA5A5.toInt())),
    )

    // 27 smooth presets inspired by firecmsco/neat
    val meshPresets: List<MeshPreset> = listOf(
        MeshPreset("neat_01", "Coral Dusk", listOf(0xFF1D1B38.toInt(), 0xFF5D2E46.toInt(), 0xFFE04826.toInt(), 0xFFF79D65.toInt(), 0xFFFCEADE.toInt()), 0.14f, 0.78f),
        MeshPreset("neat_02", "Northern Tide", listOf(0xFF051923.toInt(), 0xFF003554.toInt(), 0xFF006494.toInt(), 0xFF0582CA.toInt(), 0xFF56CFE1.toInt()), 0.12f, 0.80f),
        MeshPreset("neat_03", "Matcha Cream", listOf(0xFF1B3022.toInt(), 0xFF3F6A4A.toInt(), 0xFF7CA982.toInt(), 0xFFC2D8B9.toInt(), 0xFFF1F7ED.toInt()), 0.16f, 0.75f),
        MeshPreset("neat_04", "Cyber Iris", listOf(0xFF0F0C29.toInt(), 0xFF302B63.toInt(), 0xFF7F00FF.toInt(), 0xFFE100FF.toInt(), 0xFF00D4FF.toInt()), 0.10f, 0.82f),
        MeshPreset("neat_05", "Warm Paper", listOf(0xFFEDE4D3.toInt(), 0xFFE6C79C.toInt(), 0xFFD99B66.toInt(), 0xFFE07A5F.toInt(), 0xFFF6F3EC.toInt()), 0.20f, 0.85f),
        MeshPreset("neat_06", "Obsidian Gold", listOf(0xFF08080A.toInt(), 0xFF1E1912.toInt(), 0xFF6B4F1D.toInt(), 0xFFD4A24C.toInt(), 0xFFFDE68A.toInt()), 0.15f, 0.70f),
        MeshPreset("neat_07", "Berry Haze", listOf(0xFF210B2C.toInt(), 0xFF55286F.toInt(), 0xFFBC96E6.toInt(), 0xFFD8B4E2.toInt(), 0xFFFF8FAB.toInt()), 0.12f, 0.76f),
        MeshPreset("neat_08", "Emerald Silk", listOf(0xFF021A14.toInt(), 0xFF054A37.toInt(), 0xFF0F8B6D.toInt(), 0xFF34D399.toInt(), 0xFFA7F3D0.toInt()), 0.13f, 0.78f),
        MeshPreset("neat_09", "Desert Rose", listOf(0xFF2C1810.toInt(), 0xFF6D3B47.toInt(), 0xFFA26769.toInt(), 0xFFD5B9B2.toInt(), 0xFFECE2D0.toInt()), 0.18f, 0.80f),
        MeshPreset("neat_10", "Electric Citrus", listOf(0xFF102542.toInt(), 0xFF00A896.toInt(), 0xFF02C39A.toInt(), 0xFFF0F3BD.toInt(), 0xFFFFBE0B.toInt()), 0.11f, 0.74f),
        MeshPreset("neat_11", "Midnight Pine", listOf(0xFF060E12.toInt(), 0xFF112A30.toInt(), 0xFF1F575D.toInt(), 0xFF4B9490.toInt(), 0xFF8FD3C8.toInt()), 0.15f, 0.76f),
        MeshPreset("neat_12", "Peach Sorbet", listOf(0xFFFFE5D9.toInt(), 0xFFFFCAD4.toInt(), 0xFFF4ACB7.toInt(), 0xFFF79D65.toInt(), 0xFFFFB5A7.toInt()), 0.18f, 0.86f),
        MeshPreset("neat_13", "Cobalt Pulse", listOf(0xFF020617.toInt(), 0xFF0F172A.toInt(), 0xFF1D4ED8.toInt(), 0xFF3B82F6.toInt(), 0xFF93C5FD.toInt()), 0.10f, 0.75f),
        MeshPreset("neat_14", "Lava Lamp", listOf(0xFF190A05.toInt(), 0xFF5A0F0A.toInt(), 0xFFB91C1C.toInt(), 0xFFF97316.toInt(), 0xFFFACC15.toInt()), 0.13f, 0.72f),
        MeshPreset("neat_15", "Arctic Sky", listOf(0xFF0F172A.toInt(), 0xFF334155.toInt(), 0xFF64748B.toInt(), 0xFF94A3B8.toInt(), 0xFFE2E8F0.toInt()), 0.14f, 0.84f),
        MeshPreset("neat_16", "Sakura Glow", listOf(0xFF2B192E.toInt(), 0xFF70305E.toInt(), 0xFFDB5A9A.toInt(), 0xFFFF99C8.toInt(), 0xFFFFF0F6.toInt()), 0.14f, 0.79f),
        MeshPreset("neat_17", "Mint Vapor", listOf(0xFF16213E.toInt(), 0xFF0F3460.toInt(), 0xFF16C79A.toInt(), 0xFF5DFDCB.toInt(), 0xFF8BE9FD.toInt()), 0.12f, 0.78f),
        MeshPreset("neat_18", "Terracotta", listOf(0xFF221410.toInt(), 0xFF612B1C.toInt(), 0xFFB85032.toInt(), 0xFFE07A5F.toInt(), 0xFFF2CC8F.toInt()), 0.20f, 0.80f),
        MeshPreset("neat_19", "Plum Velvet", listOf(0xFF110714.toInt(), 0xFF3A1245.toInt(), 0xFF7B1E7A.toInt(), 0xFFD14081.toInt(), 0xFFFFB5A7.toInt()), 0.12f, 0.76f),
        MeshPreset("neat_20", "Solar Flare", listOf(0xFF1A0933.toInt(), 0xFF4A154B.toInt(), 0xFFBD2A4E.toInt(), 0xFFF46036.toInt(), 0xFFFFE66D.toInt()), 0.12f, 0.74f),
        MeshPreset("neat_21", "Deep Lagoon", listOf(0xFF031926.toInt(), 0xFF0D4F5C.toInt(), 0xFF2A9D8F.toInt(), 0xFF76C893.toInt(), 0xFFD9ED92.toInt()), 0.13f, 0.79f),
        MeshPreset("neat_22", "Steel Blue", listOf(0xFF0B132B.toInt(), 0xFF1C2541.toInt(), 0xFF3A506B.toInt(), 0xFF5BC0BE.toInt(), 0xFFCFFAFE.toInt()), 0.14f, 0.80f),
        MeshPreset("neat_23", "Honey Mist", listOf(0xFF3E2723.toInt(), 0xFF795548.toInt(), 0xFFD4A373.toInt(), 0xFFFAEDCD.toInt(), 0xFFFEFAE0.toInt()), 0.18f, 0.84f),
        MeshPreset("neat_24", "Neon Mint", listOf(0xFF05080F.toInt(), 0xFF0B253A.toInt(), 0xFF00F5D4.toInt(), 0xFF00BBF9.toInt(), 0xFF9B5DE5.toInt()), 0.10f, 0.75f),
        MeshPreset("neat_25", "Ruby Frost", listOf(0xFF14050B.toInt(), 0xFF4C0519.toInt(), 0xFF9F1239.toInt(), 0xFFF43F5E.toInt(), 0xFFFECDD3.toInt()), 0.14f, 0.78f),
        MeshPreset("neat_26", "Lavender Air", listOf(0xFF231942.toInt(), 0xFF5E548E.toInt(), 0xFF9F86C0.toInt(), 0xFFBE95C4.toInt(), 0xFFE0B1CB.toInt()), 0.14f, 0.82f),
        MeshPreset("neat_27", "AMOLED Glow", listOf(0xFF000000.toInt(), 0xFF08080D.toInt(), 0xFF1E1B4B.toInt(), 0xFF0F766E.toInt(), 0xFFE04826.toInt()), 0.12f, 0.68f),
    )

    fun generateRandomPalette(seed: Long): WallpaperPalette {
        val rng = Random(seed)
        val baseHue = rng.nextFloat() * 360f
        val scheme = rng.nextInt(3) // analogous, triadic, split-comp
        val hues = when (scheme) {
            0 -> listOf(baseHue, baseHue + 28f, baseHue + 54f, baseHue + 84f, baseHue - 24f)
            1 -> listOf(baseHue, baseHue + 120f, baseHue + 240f, baseHue + 145f, baseHue + 26f)
            else -> listOf(baseHue, baseHue + 150f, baseHue + 210f, baseHue + 35f, baseHue + 180f)
        }.map { ((it % 360f) + 360f) % 360f }
        val colors = listOf(
            Color.HSVToColor(floatArrayOf(hues[0], 0.55f, 0.08f + rng.nextFloat() * 0.08f)),
            Color.HSVToColor(floatArrayOf(hues[1], 0.65f, 0.24f + rng.nextFloat() * 0.14f)),
            Color.HSVToColor(floatArrayOf(hues[2], 0.78f, 0.62f + rng.nextFloat() * 0.22f)),
            Color.HSVToColor(floatArrayOf(hues[3], 0.68f, 0.82f + rng.nextFloat() * 0.16f)),
            Color.HSVToColor(floatArrayOf(hues[4], 0.35f, 0.94f))
        )
        return WallpaperPalette("custom_$seed", "Mix #${abs(seed % 999)}", colors)
    }

    /**
     * Renders any of the 9 photoprism/wallpaper-generator inspired procedural engines.
     */
    fun renderProceduralWallpaper(
        style: WallpaperStyle,
        palette: WallpaperPalette,
        width: Int,
        height: Int,
        seed: Long,
        grain: Float = 0.14f,
        glow: Float = 0.70f,
        amoledDark: Boolean = false
    ): Bitmap {
        val w = width.coerceIn(120, 2400)
        val h = height.coerceIn(120, 4096)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val rng = Random(seed)
        val cols = palette.colors.ifEmpty { curatedPalettes.first().colors }
        val bgTop = if (amoledDark) Color.BLACK else cols[0]
        val bgBot = if (amoledDark) darkenColor(cols[1.coerceAtMost(cols.lastIndex)], 0.28f) else cols[1.coerceAtMost(cols.lastIndex)]

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w * 0.2f, h.toFloat(), bgTop, bgBot, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        val wf = w.toFloat()
        val hf = h.toFloat()
        val minDim = min(wf, hf)

        when (style) {
            WallpaperStyle.AURORA_BLURS -> {
                // Soft northern-light curtains flowing vertically & diagonally
                val layers = 6
                for (i in 0 until layers) {
                    val col = cols[(i + 1) % cols.size]
                    val path = Path()
                    val baseX = wf * (0.12f + 0.76f * (i / (layers - 1f))) + (rng.nextFloat() - 0.5f) * wf * 0.18f
                    val ribbonW = wf * (0.28f + rng.nextFloat() * 0.28f)
                    val steps = 16
                    val phase = rng.nextFloat() * 6.28f
                    val amp = wf * (0.08f + rng.nextFloat() * 0.14f)
                    path.moveTo(baseX - ribbonW * 0.5f, -hf * 0.05f)
                    for (s in 0..steps) {
                        val t = s / steps.toFloat()
                        val x = baseX + sin(t * PI * 2.1 + phase).toFloat() * amp - ribbonW * 0.5f
                        path.lineTo(x, t * hf * 1.1f - hf * 0.05f)
                    }
                    for (s in steps downTo 0) {
                        val t = s / steps.toFloat()
                        val x = baseX + sin(t * PI * 2.1 + phase + 0.5f).toFloat() * amp + ribbonW * 0.5f
                        path.lineTo(x, t * hf * 1.1f - hf * 0.05f)
                    }
                    path.close()
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            baseX, hf * 0.05f, baseX, hf * 0.92f,
                            intArrayOf(
                                withAlpha(col, 0),
                                withAlpha(col, (85 + glow * 100).roundToInt().coerceIn(40, 195)),
                                withAlpha(cols[(i + 2) % cols.size], (60 + glow * 70).roundToInt().coerceIn(25, 160)),
                                withAlpha(col, 0)
                            ),
                            floatArrayOf(0f, 0.35f, 0.70f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawPath(path, p)
                }
                // Ambient radial glow blooms
                drawSoftOrbs(canvas, wf, hf, cols, rng, count = 4, glow = glow * 0.75f, minR = 0.45f, maxR = 0.85f)
            }

            WallpaperStyle.GRADIENT_MESH -> {
                drawSoftOrbs(canvas, wf, hf, cols, rng, count = 7, glow = glow, minR = 0.48f, maxR = 0.95f)
            }

            WallpaperStyle.PARTICLE_WAVES -> {
                drawSoftOrbs(canvas, wf, hf, cols, rng, count = 3, glow = glow * 0.45f, minR = 0.5f, maxR = 0.9f)
                val bands = 5
                val colsCount = 46
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                for (b in 0 until bands) {
                    val col = cols[(b + 2) % cols.size]
                    val yBase = hf * (0.24f + b * 0.14f)
                    val phase = rng.nextFloat() * 6.28f
                    val amp = hf * (0.04f + b * 0.012f)
                    val rows = 6
                    for (r in 0 until rows) {
                        val rRatio = r / rows.toFloat()
                        for (c in 0 until colsCount) {
                            val t = c / (colsCount - 1f)
                            val x = t * wf
                            val wave = sin(t * PI * 3.2 + phase + r * 0.25f).toFloat() * amp
                            val wave2 = cos(t * PI * 1.6 - phase * 0.7f + r * 0.18f).toFloat() * (amp * 0.45f)
                            val y = yBase + wave + wave2 + r * minDim * 0.022f
                            val radius = (minDim * (0.0045f + (1f - rRatio) * 0.0055f)) * (0.7f + glow * 0.55f)
                            val alpha = ((1f - rRatio * 0.65f) * (150 + glow * 95)).roundToInt().coerceIn(30, 245)
                            dotPaint.color = withAlpha(col, alpha)
                            canvas.drawCircle(x, y, radius, dotPaint)
                        }
                    }
                }
            }

            WallpaperStyle.NEURAL_CURVES -> {
                drawSoftOrbs(canvas, wf, hf, cols, rng, count = 3, glow = glow * 0.4f, minR = 0.4f, maxR = 0.85f)
                val lineCount = 26
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                }
                for (i in 0 until lineCount) {
                    val t = i / (lineCount - 1f)
                    val col = lerpColor(cols[2 % cols.size], cols[4 % cols.size], t)
                    val p = Path()
                    val yStart = hf * (0.12f + t * 0.76f)
                    val yEnd = hf * (0.08f + (1f - t) * 0.84f)
                    val cx1 = wf * (0.28f + sin(seed + i * 0.19).toFloat() * 0.18f)
                    val cy1 = hf * (0.22f + cos(seed * 0.5 + i * 0.14).toFloat() * 0.25f)
                    val cx2 = wf * (0.72f + cos(seed + i * 0.17).toFloat() * 0.18f)
                    val cy2 = hf * (0.75f + sin(seed * 0.3 + i * 0.16).toFloat() * 0.22f)
                    p.moveTo(-wf * 0.08f, yStart)
                    p.cubicTo(cx1, cy1, cx2, cy2, wf * 1.08f, yEnd)
                    paint.strokeWidth = max(1.5f, minDim * (0.0025f + glow * 0.0045f))
                    paint.color = withAlpha(col, (65 + glow * 105).roundToInt().coerceIn(30, 190))
                    canvas.drawPath(p, paint)
                }
            }

            WallpaperStyle.BOKEH_BLOOM -> {
                drawSoftOrbs(canvas, wf, hf, cols, rng, count = 4, glow = glow * 0.55f, minR = 0.45f, maxR = 0.9f)
                val orbs = 28
                val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE }
                for (i in 0 until orbs) {
                    val cx = rng.nextFloat() * wf
                    val cy = rng.nextFloat() * hf
                    val r = minDim * (0.04f + rng.nextFloat() * 0.16f)
                    val col = cols[(i % (cols.size - 1)) + 1]
                    val fillAlpha = (24 + rng.nextFloat() * 58 * glow).roundToInt().coerceIn(14, 110)
                    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(
                            cx, cy, r,
                            intArrayOf(withAlpha(col, fillAlpha), withAlpha(col, (fillAlpha * 0.35f).roundToInt()), withAlpha(col, 0)),
                            floatArrayOf(0f, 0.72f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawCircle(cx, cy, r, fill)
                    if (rng.nextFloat() > 0.35f) {
                        ringPaint.color = withAlpha(col, (fillAlpha * 0.75f).roundToInt().coerceIn(12, 95))
                        ringPaint.strokeWidth = max(1.2f, r * 0.035f)
                        canvas.drawCircle(cx, cy, r * 0.92f, ringPaint)
                    }
                }
            }

            WallpaperStyle.LAYERED_WAVES -> {
                // Glow sun/moon disc behind layered horizon waves
                val sunX = wf * (0.28f + rng.nextFloat() * 0.44f)
                val sunY = hf * (0.26f + rng.nextFloat() * 0.14f)
                val sunR = minDim * 0.20f
                canvas.drawCircle(
                    sunX, sunY, sunR * 2.1f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(
                            sunX, sunY, sunR * 2.1f,
                            withAlpha(cols.last(), (90 * glow + 40).roundToInt().coerceIn(25, 160)),
                            Color.TRANSPARENT,
                            Shader.TileMode.CLAMP
                        )
                    }
                )
                canvas.drawCircle(
                    sunX, sunY, sunR,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(
                            sunX, sunY - sunR, sunX, sunY + sunR,
                            cols.last(), cols[(cols.size - 2).coerceAtLeast(1)], Shader.TileMode.CLAMP
                        )
                    }
                )
                val layerCount = 7
                for (i in 0 until layerCount) {
                    val ratio = i / (layerCount - 1f)
                    val baseY = hf * (0.40f + ratio * 0.50f)
                    val amp = hf * (0.045f + (1f - ratio) * 0.025f)
                    val phase = rng.nextFloat() * 6.28f
                    val path = Path().apply {
                        moveTo(0f, hf)
                        lineTo(0f, baseY)
                        val steps = 18
                        for (s in 0..steps) {
                            val t = s / steps.toFloat()
                            val y = baseY +
                                sin(t * PI * (1.8 + (i % 2) * 0.9) + phase).toFloat() * amp +
                                cos(t * PI * 3.1 - phase).toFloat() * (amp * 0.35f)
                            lineTo(t * wf, y)
                        }
                        lineTo(wf, hf)
                        close()
                    }
                    val c = lerpColor(cols[cols.size - 1], if (amoledDark) Color.BLACK else cols[0], 0.15f + ratio * 0.80f)
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(0f, baseY - amp, 0f, hf, c, darkenColor(c, 0.55f), Shader.TileMode.CLAMP)
                    }
                    canvas.drawPath(path, p)
                }
            }

            WallpaperStyle.SPECTRUM_DOTS -> {
                val cell = max(14f, minDim / 26f)
                val colsN = (wf / cell).toInt() + 2
                val rowsN = (hf / cell).toInt() + 2
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                val cx0 = wf * (0.35f + rng.nextFloat() * 0.3f)
                val cy0 = hf * (0.30f + rng.nextFloat() * 0.4f)
                val maxD = sqrt(wf * wf + hf * hf) * 0.72f
                for (r in 0 until rowsN) {
                    for (c in 0 until colsN) {
                        val x = c * cell
                        val y = r * cell
                        val d = sqrt((x - cx0) * (x - cx0) + (y - cy0) * (y - cy0)) / maxD
                        val pulse = (sin(d * 11f - seed * 0.01f) * 0.5f + 0.5f)
                        val radius = cell * (0.14f + 0.32f * pulse * (1f - d * 0.4f).coerceIn(0.25f, 1f))
                        val colorT = (d + (y / hf) * 0.3f).coerceIn(0f, 1f)
                        val col = samplePalette(cols, colorT)
                        dotPaint.color = withAlpha(col, (110 + glow * 135).roundToInt().coerceIn(50, 245))
                        canvas.drawCircle(x, y, radius, dotPaint)
                    }
                }
            }

            WallpaperStyle.SOFT_GRADIENT -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, wf, hf,
                        intArrayOf(
                            if (amoledDark) Color.BLACK else cols[0],
                            cols[1 % cols.size],
                            cols[2 % cols.size],
                            cols[3 % cols.size]
                        ),
                        floatArrayOf(0f, 0.38f, 0.74f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, wf, hf, p)
                drawSoftOrbs(canvas, wf, hf, cols, rng, count = 3, glow = glow * 0.65f, minR = 0.65f, maxR = 1.15f)
            }

            WallpaperStyle.SNOWFLAKES -> {
                drawSoftOrbs(canvas, wf, hf, cols, rng, count = 3, glow = glow * 0.42f, minR = 0.5f, maxR = 0.9f)
                val flakePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
                val count = 130
                for (i in 0 until count) {
                    val x = rng.nextFloat() * wf
                    val y = rng.nextFloat() * hf
                    val depth = rng.nextFloat()
                    val r = minDim * (0.004f + depth * 0.015f)
                    val alpha = (70 + depth * 170).roundToInt().coerceIn(45, 240)
                    val col = if (i % 5 == 0) cols.last() else Color.WHITE
                    flakePaint.color = withAlpha(col, alpha)
                    if (depth > 0.72f) {
                        // Crisp 6-point crystal snowflake
                        flakePaint.style = Paint.Style.STROKE
                        flakePaint.strokeWidth = max(1.2f, r * 0.14f)
                        for (a in 0 until 3) {
                            val rad = (a * 60.0) * PI / 180.0
                            val dx = (cos(rad) * r).toFloat()
                            val dy = (sin(rad) * r).toFloat()
                            canvas.drawLine(x - dx, y - dy, x + dx, y + dy, flakePaint)
                        }
                    } else {
                        flakePaint.style = Paint.Style.FILL
                        canvas.drawCircle(x, y, r * 0.6f, flakePaint)
                    }
                }
            }
        }

        if (amoledDark) {
            applyTopBottomVignette(canvas, wf, hf, 0.42f)
        }
        if (grain > 0.01f) {
            applySubtleGrain(bitmap, grain, seed + 17L)
        }
        return bitmap
    }

    /**
     * Renders firecmsco/neat inspired smooth animated mesh gradient wallpapers.
     */
    fun renderMeshGradient(
        preset: MeshPreset,
        width: Int,
        height: Int,
        phase: Float = 0f, // 0f..1f loopable phase
        grain: Float = preset.defaultGrain,
        softness: Float = preset.defaultSoftness,
        saturationShift: Float = 1f
    ): Bitmap {
        val w = width.coerceIn(120, 2400)
        val h = height.coerceIn(120, 4096)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val wf = w.toFloat()
        val hf = h.toFloat()
        val cols = preset.colors.map { adjustColorSaturation(it, saturationShift) }

        // Smooth diagonal base
        canvas.drawRect(
            0f, 0f, wf, hf,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, wf, hf,
                    intArrayOf(cols[0], cols[1], cols[2]),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
        )

        val angle = phase * (2f * PI.toFloat())
        val radiusBase = max(wf, hf) * (0.46f + softness * 0.42f)

        val anchors = listOf(
            Triple(0.18f + 0.16f * cos(angle), 0.18f + 0.14f * sin(angle), cols[1]),
            Triple(0.84f + 0.12f * sin(angle + 1.2f), 0.24f + 0.16f * cos(angle + 0.8f), cols[2]),
            Triple(0.26f + 0.20f * sin(angle + 2.4f), 0.72f + 0.14f * cos(angle + 1.9f), cols[3]),
            Triple(0.76f + 0.16f * cos(angle + 3.5f), 0.78f + 0.14f * sin(angle + 3.1f), cols[4]),
            Triple(0.50f + 0.20f * cos(angle + 4.7f), 0.46f + 0.20f * sin(angle + 4.1f), cols[3]),
            Triple(0.10f + 0.14f * cos(angle + 5.2f), 0.52f + 0.18f * sin(angle + 2.2f), cols[4]),
        )

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        anchors.forEachIndexed { idx, (ax, ay, col) ->
            val cx = ax * wf
            val cy = ay * hf
            val r = radiusBase * (0.78f + (idx % 3) * 0.14f)
            paint.shader = RadialGradient(
                cx, cy, r,
                intArrayOf(withAlpha(col, 225), withAlpha(col, 130), withAlpha(col, 0)),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, wf, hf, paint)
        }

        if (grain > 0.01f) {
            applySubtleGrain(bitmap, grain, preset.id.hashCode().toLong())
        }
        return bitmap
    }

    /**
     * Renders crisp geometric vector/canvas pattern wallpapers inspired by chrokh/svg-and-canvas-pattern-generator.
     */
    fun renderPatternWallpaper(
        style: PatternStyle,
        palette: WallpaperPalette,
        width: Int,
        height: Int,
        density: Float = 0.5f,     // 0.1..1.0
        strokeScale: Float = 0.5f, // 0.1..1.0
        angleDeg: Float = 0f,
        grain: Float = 0.08f,
        amoledDark: Boolean = false
    ): Bitmap {
        val w = width.coerceIn(120, 2400)
        val h = height.coerceIn(120, 4096)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val wf = w.toFloat()
        val hf = h.toFloat()
        val cols = palette.colors.ifEmpty { curatedPalettes.first().colors }
        val bg = if (amoledDark) Color.BLACK else cols[0]
        canvas.drawColor(bg)

        val cell = (min(wf, hf) / (4f + density * 11f)).coerceAtLeast(18f)
        val strokeW = max(1.2f, cell * (0.025f + strokeScale * 0.12f))
        val rng = Random((style.ordinal * 997 + palette.id.hashCode()).toLong())

        canvas.save()
        if (abs(angleDeg) > 0.1f) {
            canvas.rotate(angleDeg, wf * 0.5f, hf * 0.5f)
        }
        val pad = max(wf, hf) * 0.45f
        val left = -pad
        val top = -pad
        val right = wf + pad
        val bottom = hf + pad

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        when (style) {
            PatternStyle.ISOMETRIC_CUBES -> {
                val r = cell * 0.7f
                val dx = r * sqrt(3f)
                val dy = r * 1.5f
                var row = 0
                var y = top
                while (y <= bottom + dy) {
                    val xOff = if (row % 2 == 0) 0f else dx * 0.5f
                    var x = left + xOff
                    while (x <= right + dx) {
                        val cTop = cols[3 % cols.size]
                        val cLeft = darkenColor(cols[2 % cols.size], if (amoledDark) 0.55f else 0.78f)
                        val cRight = darkenColor(cols[1 % cols.size], if (amoledDark) 0.45f else 0.65f)
                        val hw = r * sqrt(3f) * 0.5f
                        val hh = r * 0.5f
                        // Top diamond
                        fillPaint.color = withAlpha(cTop, if (amoledDark) 170 else 235)
                        canvas.drawPath(Path().apply {
                            moveTo(x, y - r); lineTo(x + hw, y - hh); lineTo(x, y); lineTo(x - hw, y - hh); close()
                        }, fillPaint)
                        // Left face
                        fillPaint.color = withAlpha(cLeft, if (amoledDark) 160 else 235)
                        canvas.drawPath(Path().apply {
                            moveTo(x - hw, y - hh); lineTo(x, y); lineTo(x, y + r); lineTo(x - hw, y + hh); close()
                        }, fillPaint)
                        // Right face
                        fillPaint.color = withAlpha(cRight, if (amoledDark) 150 else 235)
                        canvas.drawPath(Path().apply {
                            moveTo(x + hw, y - hh); lineTo(x, y); lineTo(x, y + r); lineTo(x + hw, y + hh); close()
                        }, fillPaint)
                        strokePaint.color = withAlpha(bg, 140)
                        strokePaint.strokeWidth = max(1f, strokeW * 0.35f)
                        canvas.drawLine(x, y, x, y + r, strokePaint)
                        x += dx
                    }
                    row++
                    y += dy
                }
            }

            PatternStyle.HEX_GRID -> {
                val r = cell * 0.62f
                val dx = r * sqrt(3f)
                val dy = r * 1.5f
                var row = 0
                var y = top
                while (y <= bottom + dy) {
                    val xOff = if (row % 2 == 0) 0f else dx * 0.5f
                    var x = left + xOff
                    while (x <= right + dx) {
                        val hex = Path()
                        for (i in 0 until 6) {
                            val a = ((60 * i - 30) * PI / 180.0)
                            val px = x + (cos(a) * r * 0.92f).toFloat()
                            val py = y + (sin(a) * r * 0.92f).toFloat()
                            if (i == 0) hex.moveTo(px, py) else hex.lineTo(px, py)
                        }
                        hex.close()
                        val col = cols[1 + rng.nextInt((cols.size - 1).coerceAtLeast(1))]
                        val filled = rng.nextFloat() > 0.42f
                        if (filled) {
                            fillPaint.color = withAlpha(col, if (amoledDark) 95 + rng.nextInt(90) else 120 + rng.nextInt(100))
                            canvas.drawPath(hex, fillPaint)
                        }
                        strokePaint.color = withAlpha(cols.last(), if (amoledDark) 130 else 160)
                        strokePaint.strokeWidth = max(1.2f, strokeW * 0.4f)
                        canvas.drawPath(hex, strokePaint)
                        x += dx
                    }
                    row++
                    y += dy
                }
            }

            PatternStyle.BAUHAUS_TILES -> {
                var y = top
                while (y <= bottom) {
                    var x = left
                    while (x <= right) {
                        val colA = cols[1 + rng.nextInt((cols.size - 1).coerceAtLeast(1))]
                        val colB = cols[1 + rng.nextInt((cols.size - 1).coerceAtLeast(1))]
                        fillPaint.color = withAlpha(colA, if (amoledDark) 115 else 210)
                        canvas.drawRect(x, y, x + cell, y + cell, fillPaint)
                        fillPaint.color = withAlpha(colB, if (amoledDark) 190 else 245)
                        when (rng.nextInt(4)) {
                            0 -> canvas.drawArc(RectF(x - cell, y - cell, x + cell, y + cell), 0f, 90f, true, fillPaint)
                            1 -> canvas.drawArc(RectF(x, y - cell, x + cell * 2, y + cell), 90f, 90f, true, fillPaint)
                            2 -> canvas.drawCircle(x + cell * 0.5f, y + cell * 0.5f, cell * 0.36f, fillPaint)
                            else -> canvas.drawPath(Path().apply {
                                moveTo(x, y + cell); lineTo(x + cell, y); lineTo(x + cell, y + cell); close()
                            }, fillPaint)
                        }
                        x += cell
                    }
                    y += cell
                }
            }

            PatternStyle.CONCENTRIC_ARCS -> {
                val rStep = cell * 0.45f
                var y = top
                var rIdx = 0
                while (y <= bottom + cell) {
                    var x = left
                    while (x <= right + cell) {
                        val baseCol = cols[1 + ((rIdx) % (cols.size - 1).coerceAtLeast(1))]
                        for (ring in 1..4) {
                            strokePaint.color = withAlpha(lerpColor(baseCol, cols.last(), ring / 4f), if (amoledDark) 150 else 200)
                            canvas.drawCircle(x, y, ring * rStep * 0.52f, strokePaint)
                        }
                        x += cell * 1.85f
                    }
                    rIdx++
                    y += cell * 1.85f
                }
            }

            PatternStyle.DIAGONAL_STRIPES -> {
                val stripeW = cell * 0.65f
                var x = left - (bottom - top)
                var idx = 0
                while (x <= right + (bottom - top)) {
                    val col = cols[(idx % (cols.size - 1).coerceAtLeast(1)) + 1]
                    fillPaint.color = withAlpha(col, if (idx % 2 == 0) 210 else 105)
                    val p = Path().apply {
                        moveTo(x, top)
                        lineTo(x + stripeW, top)
                        lineTo(x + stripeW + (bottom - top) * 0.65f, bottom)
                        lineTo(x + (bottom - top) * 0.65f, bottom)
                        close()
                    }
                    canvas.drawPath(p, fillPaint)
                    idx++
                    x += stripeW * 1.35f
                }
            }

            PatternStyle.DOT_MATRIX -> {
                val step = cell * 0.55f
                var y = top
                while (y <= bottom) {
                    var x = left
                    while (x <= right) {
                        val wave = (sin(x / wf * PI * 3.0) * cos(y / hf * PI * 3.0)).toFloat() * 0.5f + 0.5f
                        val rad = step * (0.12f + wave * 0.34f * (0.5f + strokeScale * 0.8f))
                        val col = samplePalette(cols, (y / hf).coerceIn(0f, 1f))
                        fillPaint.color = withAlpha(col, if (amoledDark) 180 else 235)
                        canvas.drawCircle(x, y, rad, fillPaint)
                        x += step
                    }
                    y += step
                }
            }

            PatternStyle.MINIMAL_GRID -> {
                strokePaint.color = withAlpha(cols[2 % cols.size], if (amoledDark) 95 else 115)
                strokePaint.strokeWidth = max(1f, strokeW * 0.35f)
                var x = left
                while (x <= right) {
                    canvas.drawLine(x, top, x, bottom, strokePaint)
                    x += cell
                }
                var y = top
                while (y <= bottom) {
                    canvas.drawLine(left, y, right, y, strokePaint)
                    // Accent nodes on intersections
                    var nx = left
                    while (nx <= right) {
                        if (rng.nextFloat() > 0.72f) {
                            fillPaint.color = cols.last()
                            canvas.drawCircle(nx, y, max(3f, strokeW * 0.8f), fillPaint)
                        }
                        nx += cell
                    }
                    y += cell
                }
            }

            PatternStyle.FLOW_WAVES -> {
                var y = top
                var idx = 0
                val amp = cell * (0.28f + strokeScale * 0.35f)
                while (y <= bottom + cell) {
                    val path = Path()
                    val steps = 30
                    val span = right - left
                    for (s in 0..steps) {
                        val t = s / steps.toFloat()
                        val px = left + t * span
                        val py = y + sin(t * PI * 6.0 + idx * 0.35).toFloat() * amp
                        if (s == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    strokePaint.color = withAlpha(samplePalette(cols, (idx % 12) / 11f), if (amoledDark) 185 else 225)
                    canvas.drawPath(path, strokePaint)
                    idx++
                    y += cell * 0.42f
                }
            }
        }
        canvas.restore()

        if (amoledDark) {
            applyTopBottomVignette(canvas, wf, hf, 0.36f)
        }
        if (grain > 0.01f) {
            applySubtleGrain(bitmap, grain, style.ordinal.toLong() + 99L)
        }
        return bitmap
    }

    /**
     * Applies on-device filter overlays (Blur, Brightness, Saturation, AMOLED Dim) for Wallpaper Hub.
     */
    fun applyWallpaperFilters(source: Bitmap, params: WallpaperFilterParams): Bitmap {
        val work = if (params.blurStrength > 0.02f) {
            val scale = (1f - params.blurStrength * 0.78f).coerceIn(0.14f, 1f)
            val sw = (source.width * scale).roundToInt().coerceAtLeast(16)
            val sh = (source.height * scale).roundToInt().coerceAtLeast(16)
            val tiny = Bitmap.createScaledBitmap(source, sw, sh, true)
            val blurred = Bitmap.createScaledBitmap(tiny, source.width, source.height, true)
            if (tiny != blurred) tiny.recycle()
            blurred
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }

        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val satMatrix = ColorMatrix().apply { setSaturation(params.saturation.coerceIn(0f, 2f)) }
        val b = (params.brightness.coerceIn(-0.45f, 0.45f) * 255f)
        val brightMatrix = ColorMatrix(
            floatArrayOf(
                1f, 0f, 0f, 0f, b,
                0f, 1f, 0f, 0f, b,
                0f, 0f, 1f, 0f, b,
                0f, 0f, 0f, 1f, 0f
            )
        )
        satMatrix.postConcat(brightMatrix)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(satMatrix)
        }
        canvas.drawBitmap(work, 0f, 0f, paint)
        work.recycle()

        if (params.amoledDim > 0.01f) {
            val alpha = (params.amoledDim.coerceIn(0f, 0.85f) * 255f).roundToInt()
            canvas.drawColor(Color.argb(alpha, 0, 0, 0))
            applyTopBottomVignette(canvas, out.width.toFloat(), out.height.toFloat(), params.amoledDim * 0.45f)
        }
        return out
    }

    /**
     * Native Android WallpaperManager bridge — sets Home, Lock, or Both in one tap.
     */
    fun applyWallpaper(context: Context, bitmap: Bitmap, target: WallpaperTarget): Result<String> = runCatching {
        val wm = WallpaperManager.getInstance(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val flag = when (target) {
                WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
                WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
                WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            }
            wm.setBitmap(bitmap, null, true, flag)
        } else {
            wm.setBitmap(bitmap)
        }
        "Applied to ${target.label}!"
    }

    // === Helpers ===

    private fun drawSoftOrbs(
        canvas: Canvas,
        wf: Float,
        hf: Float,
        cols: List<Int>,
        rng: Random,
        count: Int,
        glow: Float,
        minR: Float,
        maxR: Float
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until count) {
            val cx = rng.nextFloat() * wf
            val cy = rng.nextFloat() * hf
            val r = max(wf, hf) * (minR + rng.nextFloat() * (maxR - minR))
            val col = cols[1 + (i % (cols.size - 1).coerceAtLeast(1))]
            val alpha = (115 + glow * 115).roundToInt().coerceIn(40, 230)
            paint.shader = RadialGradient(
                cx, cy, r,
                intArrayOf(withAlpha(col, alpha), withAlpha(col, (alpha * 0.45f).roundToInt()), Color.TRANSPARENT),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, wf, hf, paint)
        }
    }

    private fun applyTopBottomVignette(canvas: Canvas, wf: Float, hf: Float, strength: Float) {
        val a = (strength.coerceIn(0f, 0.85f) * 255f).roundToInt()
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, hf,
                intArrayOf(Color.argb(a, 0, 0, 0), Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(a, 0, 0, 0)),
                floatArrayOf(0f, 0.25f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, wf, hf, p)
    }

    private fun applySubtleGrain(bitmap: Bitmap, amount: Float, seed: Long) {
        val w = bitmap.width
        val h = bitmap.height
        val count = w * h
        // Keep fast on huge 4K exports by processing in clean rows/tiles
        if (count > 2_500_000) {
            val canvas = Canvas(bitmap)
            val rng = Random(seed)
            val p = Paint()
            val speckles = 18_000
            val alpha = (amount * 48f).roundToInt().coerceIn(6, 36)
            for (i in 0 until speckles) {
                p.color = if (rng.nextBoolean()) Color.argb(alpha, 255, 255, 255) else Color.argb(alpha, 0, 0, 0)
                val x = rng.nextFloat() * w
                val y = rng.nextFloat() * h
                canvas.drawRect(x, y, x + 2.5f, y + 2.5f, p)
            }
            return
        }
        val pixels = IntArray(count)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        var s = seed xor 0x5DEECE66DL
        val amp = (amount * 34f).roundToInt().coerceAtLeast(1)
        for (i in 0 until count) {
            s = s * 6364136223846793005L + 1442695040888963407L
            val delta = (((s ushr 32).toInt() and 0xFF) * (amp * 2) / 255) - amp
            val px = pixels[i]
            val r = (Color.red(px) + delta).coerceIn(0, 255)
            val g = (Color.green(px) + delta).coerceIn(0, 255)
            val b = (Color.blue(px) + delta).coerceIn(0, 255)
            pixels[i] = Color.argb(Color.alpha(px), r, g, b)
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun darkenColor(color: Int, factor: Float): Int {
        val f = factor.coerceIn(0f, 1f)
        return Color.argb(
            Color.alpha(color),
            (Color.red(color) * f).roundToInt(),
            (Color.green(color) * f).roundToInt(),
            (Color.blue(color) * f).roundToInt()
        )
    }

    private fun lerpColor(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        return Color.argb(
            (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * f).roundToInt(),
            (Color.red(a) + (Color.red(b) - Color.red(a)) * f).roundToInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * f).roundToInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).roundToInt()
        )
    }

    private fun adjustColorSaturation(color: Int, factor: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[1] = (hsv[1] * factor).coerceIn(0f, 1f)
        return Color.HSVToColor(hsv)
    }

    private fun samplePalette(cols: List<Int>, t: Float): Int {
        if (cols.size == 1) return cols[0]
        val scaled = t.coerceIn(0f, 1f) * (cols.size - 1)
        val i = scaled.toInt().coerceIn(0, cols.size - 2)
        return lerpColor(cols[i], cols[i + 1], scaled - i)
    }
}
