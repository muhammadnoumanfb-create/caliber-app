package com.example.ui.tools

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.tools.CreatorAndPrivacyEngines
import com.example.tools.CreatorLabEngines
import com.example.ui.components.*
import com.example.ui.theme.ErrorDark
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// === 4. THUMBNAIL TEXT & COVER MOCKUP LAB (Real 1280x720 PNG Export!) ===
@Composable
fun ThumbnailLabScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var headline by remember { mutableStateOf("STOP DOING THIS") }
    var subline by remember { mutableStateOf("3× Faster Results") }
    val styles = listOf(
        Triple("Vermilion Pop", "#E04826" to "#161513", "#FFFFFF"),
        Triple("Acid Volt", "#0F291E" to "#18865A", "#D9F99D"),
        Triple("Ink Minimal", "#F6F3EC" to "#E7E0D0", "#161513"),
        Triple("Cobalt Strike", "#0F172A" to "#1D4ED8", "#FFFFFF"),
        Triple("Golden Hook", "#1C1917" to "#451A03", "#FACC15"),
    )
    var styleIdx by remember { mutableIntStateOf(0) }
    var fontScale by remember { mutableFloatStateOf(1f) }
    var showBadge by remember { mutableStateOf(true) }
    var badgeText by remember { mutableStateOf("2026 GUIDE") }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    fun renderThumbnail(w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)
        val (_, bgPair, fgHex) = styles[styleIdx]
        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                AndroidColor.parseColor(bgPair.first),
                AndroidColor.parseColor(bgPair.second),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Subtle geometric studio accent bar
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor(fgHex)
            alpha = 38
        }
        c.drawCircle(w * 0.88f, h * 0.22f, h * 0.38f, accentPaint)

        val fg = AndroidColor.parseColor(fgHex)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fg
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            textSize = (h * 0.165f) * fontScale
            setShadowLayer(10f, 0f, 5f, AndroidColor.argb(110, 0, 0, 0))
        }

        val leftPad = w * 0.065f
        var y = h * 0.44f
        if (showBadge && badgeText.isNotBlank()) {
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (styleIdx == 2) AndroidColor.parseColor("#E04826") else fg
            }
            val bTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (styleIdx == 2) AndroidColor.WHITE else AndroidColor.parseColor("#161513")
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = h * 0.052f
            }
            val bw = bTextPaint.measureText(badgeText.uppercase()) + h * 0.08f
            val bh = h * 0.10f
            val by = h * 0.14f
            c.drawRoundRect(leftPad, by, leftPad + bw, by + bh, 14f, 14f, badgePaint)
            c.drawText(badgeText.uppercase(), leftPad + h * 0.04f, by + bh * 0.68f, bTextPaint)
            y = h * 0.50f
        }

        val words = headline.trim().ifEmpty { "YOUR TITLE" }.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var current = ""
        words.forEach { wStr ->
            val test = if (current.isEmpty()) wStr else "$current $wStr"
            if (textPaint.measureText(test) > w * 0.86f && current.isNotEmpty()) {
                lines.add(current)
                current = wStr
            } else current = test
        }
        if (current.isNotEmpty()) lines.add(current)

        lines.take(3).forEachIndexed { idx, line ->
            c.drawText(line, leftPad, y + idx * textPaint.textSize * 1.06f, textPaint)
        }

        if (subline.isNotBlank()) {
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fg
                alpha = 225
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                textSize = h * 0.072f
            }
            c.drawText(subline.trim(), leftPad, h * 0.88f, subPaint)
        }
        return bmp
    }

    val preview = remember(headline, subline, styleIdx, fontScale, showBadge, badgeText) {
        renderThumbnail(640, 360)
    }
    val wordCount = headline.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.size

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
        ) {
            Image(
                bitmap = preview.asImageBitmap(),
                contentDescription = "Thumbnail preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge(
                "Word Count",
                "$wordCount words",
                if (wordCount in 1..4) SuccessDark else MaterialTheme.colorScheme.primary,
                Modifier.weight(1f)
            )
            MetricBadge("Export Size", "1280 × 720", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
        }

        LabeledInputField(headline, { headline = it }, "Big Thumbnail Text (2–4 words ideal)", singleLine = true, mono = false)
        LabeledInputField(subline, { subline = it }, "Subtitle Line (Optional)", singleLine = true, mono = false)
        SelectablePillRow(styles.map { it.first }, styleIdx, { styleIdx = it })
        FilledTonalButton(
            onClick = {
                styleIdx = (styleIdx + 1) % styles.size
                fontScale = if (wordCount <= 3) 1.08f else 0.92f
                showBadge = true
                statusMsg = "Auto Style applied: ${styles[styleIdx].first}"
            },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("thumb_auto_style_btn")
        ) {
            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Auto Best Style & Fit")
        }
        Text("Headline Size: ${(fontScale * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
        Slider(fontScale, { fontScale = it }, valueRange = 0.65f..1.35f)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Show Top Hook Badge", style = MaterialTheme.typography.bodyMedium)
            Switch(showBadge, { showBadge = it })
        }
        if (showBadge) {
            LabeledInputField(badgeText, { badgeText = it }, "Badge Text", singleLine = true, mono = false)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            CreatorAndPrivacyEngines.saveBitmapToGallery(
                                context, renderThumbnail(1280, 720), "Caliber_Thumb", Bitmap.CompressFormat.PNG, 100
                            )
                        }
                        statusMsg = res.fold({ "Saved HD thumbnail to $it" }, { "Error: ${it.message}" })
                    }
                },
                modifier = Modifier.weight(1f).height(48.dp).testTag("save_thumb_btn")
            ) {
                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save 720p PNG")
            }
            FilledTonalIconButton(
                onClick = {
                    scope.launch {
                        CreatorAndPrivacyEngines.shareBitmapToApps(
                            context, renderThumbnail(1280, 720), "Caliber_Thumb", "Share Thumbnail"
                        )
                    }
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Rounded.Share, "Share thumbnail", modifier = Modifier.size(18.dp))
            }
        }
        statusMsg?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = if (it.startsWith("Saved")) SuccessDark else ErrorDark) }
    }
}

// === 5. CAPTION & HASHTAG FORMATTER ===
@Composable
fun CaptionHashtagLabScreen(onSave: (String, String) -> Unit) {
    val context = LocalContext.current
    var raw by remember { mutableStateOf("Just upgraded my editing setup.\nNo more blurry exports!\nWhich look do you prefer?") }
    val niches = remember { CreatorLabEngines.hashtagPacks.keys.toList() }
    var nicheIdx by remember { mutableIntStateOf(1) }
    var tagCount by remember { mutableFloatStateOf(5f) }
    var addCta by remember { mutableStateOf(true) }

    val formatted = remember(raw, nicheIdx, tagCount.toInt(), addCta) {
        CreatorLabEngines.formatCreatorCaption(raw, niches[nicheIdx], tagCount.toInt(), addCta)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(raw, { raw = it }, "Paste your raw caption lines", minLines = 3, mono = false)
        SectionTitle("Hashtag Niche Pack")
        SelectablePillRow(niches, nicheIdx, { nicheIdx = it })
        Text("Hashtags included: ${tagCount.toInt()}", style = MaterialTheme.typography.labelMedium)
        Slider(tagCount, { tagCount = it }, valueRange = 0f..8f, steps = 7)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Add engagement CTA line", style = MaterialTheme.typography.bodyMedium)
            Switch(addCta, { addCta = it })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Characters", "${formatted.length}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            MetricBadge("X Limit", "${formatted.length}/280", if (formatted.length <= 280) SuccessDark else ErrorDark, Modifier.weight(1f))
        }
        ResultOutputCard("Clean Formatted Caption", formatted, mono = false, onSaveSnippet = onSave)
        Button(
            onClick = { shareText(context, "Post Caption", formatted) },
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Share Caption")
        }
    }
}

// === 6. YOUTUBE CHAPTER & TIMESTAMP MAKER ===
@Composable
fun ChapterMakerScreen(onSave: (String, String) -> Unit) {
    var raw by remember {
        mutableStateOf(
            """
            0:00 Quick Hook & Result
            0:25 Settings Overview
            1:40 Live Before / After Test
            3:10 Common Mistakes to Avoid
            4:05 Final Verdict & Tips
            """.trimIndent()
        )
    }

    val report = remember(raw) { CreatorLabEngines.parseAndValidateChapters(raw) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(raw, { raw = it }, "Chapters (MM:SS Title, one per line)", minLines = 6)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Chapters", "${report.count}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            MetricBadge(
                "YouTube Check",
                if (report.valid) "READY" else "FIX RULES",
                if (report.valid) SuccessDark else ErrorDark,
                Modifier.weight(1f)
            )
        }
        if (report.issues.isNotEmpty()) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = ErrorDark.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, ErrorDark.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    report.issues.forEach { issue ->
                        Text("• $issue", style = MaterialTheme.typography.bodySmall, color = ErrorDark)
                    }
                }
            }
        }
        ResultOutputCard("Sorted Description Chapters", report.formatted, onSaveSnippet = onSave)
    }
}
