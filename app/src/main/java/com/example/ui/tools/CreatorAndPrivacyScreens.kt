package com.example.ui.tools

import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tools.ConverterEngines
import com.example.tools.CreatorAndPrivacyEngines
import com.example.ui.components.*
import com.example.ui.theme.ErrorDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PhotoEnhancerScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var diagnosis by remember { mutableStateOf<CreatorAndPrivacyEngines.PhotoDiagnosis?>(null) }
    var enhancedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var splitPos by remember { mutableFloatStateOf(0.5f) }

    val modes = CreatorAndPrivacyEngines.EnhanceMode.entries
    var modeIdx by remember { mutableIntStateOf(0) } // Auto default
    var strength by remember { mutableFloatStateOf(0.72f) }
    var upscale2x by remember { mutableStateOf(false) }

    var showFineTune by remember { mutableStateOf(false) }
    var manualEnabled by remember { mutableStateOf(false) }
    var manualSharpness by remember { mutableFloatStateOf(0.65f) }
    var manualSmoothness by remember { mutableFloatStateOf(0.40f) }
    var manualBrightness by remember { mutableFloatStateOf(0.05f) }

    LaunchedEffect(originalBitmap) {
        val src = originalBitmap
        if (src != null) {
            val diag = withContext(Dispatchers.Default) { CreatorAndPrivacyEngines.analyzePhoto(src) }
            diagnosis = diag
            if (!manualEnabled) {
                manualSharpness = diag.recommendedSharpness
                manualSmoothness = diag.recommendedDenoise
                manualBrightness = diag.recommendedLight
            }
        } else {
            diagnosis = null
            enhancedBitmap = null
        }
    }

    LaunchedEffect(
        originalBitmap, diagnosis, modeIdx, strength, upscale2x,
        manualEnabled, manualSharpness, manualSmoothness, manualBrightness
    ) {
        val src = originalBitmap ?: return@LaunchedEffect
        val diag = diagnosis ?: return@LaunchedEffect
        isProcessing = true
        val out = withContext(Dispatchers.Default) {
            CreatorAndPrivacyEngines.enhancePhoto(
                source = src,
                mode = modes[modeIdx],
                strength = strength,
                manualSharpness = if (manualEnabled) manualSharpness else null,
                manualSmoothness = if (manualEnabled) manualSmoothness else null,
                manualBrightness = if (manualEnabled) manualBrightness else null,
                upscale2x = upscale2x,
                diagnosis = diag,
            )
        }
        enhancedBitmap = out
        isProcessing = false
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                statusMsg = null
                manualEnabled = false
                val loaded = withContext(Dispatchers.IO) {
                    CreatorAndPrivacyEngines.decodeScaledBitmap(context, uri, 1080)
                }
                if (loaded != null) {
                    originalBitmap = loaded
                    splitPos = 0.5f
                } else {
                    statusMsg = "Could not load selected image"
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val orig = originalBitmap
        val enh = enhancedBitmap

        if (orig == null) {
            // Clean empty state focused on uploading a real blurry photo or selfie
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clickable {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Upload a Blurry Photo", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Auto mode detects portraits, soft focus, low light & noise — protecting natural skin tones offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else if (enh != null) {
            val aspect = (orig.width.toFloat() / orig.height.toFloat()).coerceIn(0.65f, 1.8f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspect)
                    .clip(MaterialTheme.shapes.large)
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            splitPos = (change.position.x / size.width).coerceIn(0.05f, 0.95f)
                        }
                    }
            ) {
                Image(
                    bitmap = enh.asImageBitmap(),
                    contentDescription = "Enhanced photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(splitPos)
                        .clipToBounds()
                ) {
                    Image(
                        bitmap = orig.asImageBitmap(),
                        contentDescription = "Original photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val x = size.width * splitPos
                    drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), strokeWidth = 3.5f)
                    drawCircle(Color.White, radius = 18f, center = Offset(x, size.height / 2f))
                    drawCircle(Color(0xFFE04826), radius = 8f, center = Offset(x, size.height / 2f))
                }
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                ) {
                    Text("BEFORE", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                ) {
                    Text(
                        if (upscale2x) "AFTER · 2× HD" else "AFTER · ${modes[modeIdx].label.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (isProcessing) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = Color.White
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    diagnosis?.summary ?: "Drag divider to compare",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "${enh.width}×${enh.height}px",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Primary simple action bar
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.PhotoLibrary, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (orig == null) "Pick Photo" else "Change")
            }
            FilledTonalButton(
                onClick = {
                    val bmp = enhancedBitmap ?: return@FilledTonalButton
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            CreatorAndPrivacyEngines.saveBitmapToGallery(context, bmp, "Enhanced", Bitmap.CompressFormat.PNG, 100)
                        }
                        statusMsg = res.fold(
                            onSuccess = { "Saved to $it" },
                            onFailure = { "Save failed: ${it.message}" }
                        )
                    }
                },
                enabled = enhancedBitmap != null && !isProcessing,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save HD")
            }
            FilledTonalIconButton(
                onClick = {
                    val bmp = enhancedBitmap ?: return@FilledTonalIconButton
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            CreatorAndPrivacyEngines.shareBitmapToApps(context, bmp, "Enhanced", "Share Enhanced Photo")
                        }
                        res.onFailure { statusMsg = "Share failed: ${it.message}" }
                    }
                },
                enabled = enhancedBitmap != null && !isProcessing,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = "Share enhanced photo", modifier = Modifier.size(18.dp))
            }
        }

        if (orig == null) {
            TextButton(
                onClick = {
                    scope.launch {
                        originalBitmap = withContext(Dispatchers.Default) {
                            CreatorAndPrivacyEngines.createSampleBlurryBitmap()
                        }
                    }
                },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Try with demo image")
            }
        }

        statusMsg?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.labelSmall,
                color = if (msg.startsWith("Saved")) SuccessDark else ErrorDark,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }

        // Clean simple controls: 4 modes + 1 Strength slider + 2x HD chip
        SelectablePillRow(
            options = modes.map { it.label },
            selectedIndex = modeIdx,
            onSelected = { idx ->
                modeIdx = idx
                manualEnabled = false
            }
        )

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (manualEnabled) "Custom Strength" else "Strength: ${(strength * 100).toInt()}%",
                        style = MaterialTheme.typography.titleSmall
                    )
                    FilterChip(
                        selected = upscale2x,
                        onClick = { upscale2x = !upscale2x },
                        label = { Text("2× HD") },
                        leadingIcon = if (upscale2x) {
                            { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }
                Slider(
                    value = strength,
                    onValueChange = {
                        strength = it
                        manualEnabled = false
                    },
                    valueRange = 0f..1f
                )

                // Optional collapsed Fine Tune drawer (only 3 sliders)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showFineTune = !showFineTune }
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (manualEnabled) "Fine Tune (Custom)" else "Fine Tune (Optional)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        if (showFineTune) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = "Toggle fine tune",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (showFineTune) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    Text("Sharpness: ${(manualSharpness * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                    Slider(manualSharpness, { manualSharpness = it; manualEnabled = true }, valueRange = 0f..1.4f)
                    Text("Skin / Noise Smooth: ${(manualSmoothness * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                    Slider(manualSmoothness, { manualSmoothness = it; manualEnabled = true }, valueRange = 0f..1f)
                    Text("Light: %+.0f%%".format(manualBrightness * 100), style = MaterialTheme.typography.labelMedium)
                    Slider(manualBrightness, { manualBrightness = it; manualEnabled = true }, valueRange = -0.2f..0.3f)
                    if (manualEnabled) {
                        TextButton(
                            onClick = {
                                manualEnabled = false
                                diagnosis?.let {
                                    manualSharpness = it.recommendedSharpness
                                    manualSmoothness = it.recommendedDenoise
                                    manualBrightness = it.recommendedLight
                                }
                            },
                            modifier = Modifier.align(Alignment.End)
                        ) { Text("Reset to Auto") }
                    }
                }
            }
        }
    }
}

@Composable
fun ImageCompressorScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var presetIdx by remember { mutableIntStateOf(0) }
    var quality by remember { mutableFloatStateOf(78f) }
    var cropCenter by remember { mutableStateOf(true) }
    var formatIdx by remember { mutableIntStateOf(0) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    val presets = listOf(
        Triple("YouTube 16:9", 1280, 720),
        Triple("Reels 9:16", 1080, 1920),
        Triple("Square 1:1", 1080, 1080),
        Triple("Full HD", 1920, 1080),
    )
    val formatLabels = listOf("JPEG", "WebP", "PNG")
    val formats = remember {
        listOf(
            Bitmap.CompressFormat.JPEG,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP,
            Bitmap.CompressFormat.PNG
        )
    }

    LaunchedEffect(Unit) {
        source = withContext(Dispatchers.Default) { CreatorAndPrivacyEngines.createSampleBlurryBitmap() }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) { CreatorAndPrivacyEngines.decodeScaledBitmap(context, uri, 2000) }
                if (loaded != null) { source = loaded; statusMsg = null }
            }
        }
    }

    var previewBytes by remember { mutableStateOf<ByteArray?>(null) }
    var origBytes by remember { mutableIntStateOf(0) }
    var resizedBmp by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(source, presetIdx, quality.toInt(), cropCenter, formatIdx) {
        val src = source ?: return@LaunchedEffect
        withContext(Dispatchers.Default) {
            val (_, tw, th) = presets[presetIdx]
            val resized = CreatorAndPrivacyEngines.resizeBitmapPreserveRatio(src, tw, th, cropCenter)
            val oB = CreatorAndPrivacyEngines.compressBitmapSizeEstimate(src, Bitmap.CompressFormat.PNG, 100).size
            val cB = CreatorAndPrivacyEngines.compressBitmapSizeEstimate(resized, formats[formatIdx], quality.toInt())
            resizedBmp = resized
            origBytes = oB
            previewBytes = cB
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        resizedBmp?.let { bmp ->
            Surface(
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().height(190.dp)
            ) {
                Image(bmp.asImageBitmap(), "Resized preview", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.weight(1f).height(50.dp)
            ) {
                Icon(Icons.Rounded.PhotoLibrary, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pick Image")
            }
            FilledTonalButton(
                onClick = {
                    val bmp = resizedBmp ?: return@FilledTonalButton
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            CreatorAndPrivacyEngines.saveBitmapToGallery(context, bmp, "Export", formats[formatIdx], quality.toInt())
                        }
                        statusMsg = res.fold({ "Saved to $it" }, { "Error: ${it.message}" })
                    }
                },
                enabled = resizedBmp != null,
                modifier = Modifier.weight(1f).height(50.dp)
            ) {
                Icon(Icons.Rounded.Save, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
                onClick = {
                    presetIdx = 0
                    formatIdx = 1 // WebP compact
                    quality = 82f
                    cropCenter = false
                    statusMsg = "Auto Optimize: balanced quality & crisp smaller file!"
                },
                modifier = Modifier.weight(1f).height(48.dp).testTag("compress_auto_btn")
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Auto Optimize")
            }
            OutlinedButton(
                onClick = {
                    val bmp = resizedBmp ?: return@OutlinedButton
                    val res = CreatorAndPrivacyEngines.shareBitmapToApps(context, bmp, "Caliber_Compressed", "Share Image")
                    if (res.isFailure) statusMsg = "Share failed: ${res.exceptionOrNull()?.message}"
                },
                enabled = resizedBmp != null,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share")
            }
        }
        statusMsg?.let { KeyValueRow("Export Status", it, copyable = false, valueColor = SuccessDark) }
        val compKb = (previewBytes?.size ?: 0) / 1024.0
        val origKb = origBytes / 1024.0
        val savedPct = if (origKb > 0) ((1.0 - compKb / origKb) * 100.0) else 0.0
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Output Size", "%.0f KB".format(compKb), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            MetricBadge("Delta vs PNG", "%+.0f%%".format(-savedPct), if (savedPct >= 0) SuccessDark else MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
        }
        SelectablePillRow(presets.map { it.first }, presetIdx, { presetIdx = it })
        SelectablePillRow(formatLabels, formatIdx, { formatIdx = it })
        if (formatIdx != 2) {
            Text("Quality: ${quality.toInt()}%", style = MaterialTheme.typography.titleSmall)
            Slider(quality, { quality = it }, valueRange = 15f..100f)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Center-crop to exact preset dimensions", style = MaterialTheme.typography.bodyMedium)
            Switch(cropCenter, { cropCenter = it })
        }
    }
}

@Composable
fun PaletteFilterLabScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val filters = listOf("Original", "Teal & Orange", "Matte Film", "Golden Hour", "Noir B&W", "Punchy Vivid")
    var filterIdx by remember { mutableIntStateOf(1) }
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var filtered by remember { mutableStateOf<Bitmap?>(null) }
    var palette by remember { mutableStateOf<List<String>>(emptyList()) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        source = withContext(Dispatchers.Default) { CreatorAndPrivacyEngines.createSampleBlurryBitmap() }
    }
    LaunchedEffect(source, filterIdx) {
        val s = source ?: return@LaunchedEffect
        val out = withContext(Dispatchers.Default) {
            if (filterIdx == 0) s else CreatorAndPrivacyEngines.applyCreatorFilter(s, filters[filterIdx])
        }
        filtered = out
        palette = withContext(Dispatchers.Default) { CreatorAndPrivacyEngines.extractDominantPalette(out) }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { CreatorAndPrivacyEngines.decodeScaledBitmap(context, uri, 960) }
                if (bmp != null) { source = bmp; statusMsg = null }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        filtered?.let { bmp ->
            Surface(
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().height(210.dp)
            ) {
                Image(bmp.asImageBitmap(), "Graded preview", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        SelectablePillRow(filters, filterIdx, { filterIdx = it })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.weight(1f).height(50.dp)
            ) { Text("Pick Photo") }
            FilledTonalButton(
                onClick = {
                    val bmp = filtered ?: return@FilledTonalButton
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            CreatorAndPrivacyEngines.saveBitmapToGallery(context, bmp, "Graded_${filters[filterIdx].replace(" ", "")}")
                        }
                        statusMsg = res.fold({ "Saved to $it" }, { "Error: ${it.message}" })
                    }
                },
                enabled = filtered != null,
                modifier = Modifier.weight(1f).height(50.dp)
            ) { Text("Save Look") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
                onClick = {
                    filterIdx = if (filterIdx == filters.lastIndex) 1 else filterIdx + 1
                    statusMsg = "Auto Look: ${filters[filterIdx]}"
                },
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Auto Look")
            }
            OutlinedButton(
                onClick = {
                    val bmp = filtered ?: return@OutlinedButton
                    val res = CreatorAndPrivacyEngines.shareBitmapToApps(context, bmp, "Caliber_Look", "Share Graded Photo")
                    if (res.isFailure) statusMsg = "Share failed: ${res.exceptionOrNull()?.message}"
                },
                enabled = filtered != null,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share")
            }
        }
        statusMsg?.let { KeyValueRow("Gallery", it, copyable = false, valueColor = SuccessDark) }
        if (palette.isNotEmpty()) {
            SectionTitle("Extracted Thumbnail Palette", "Tap any swatch to copy its HEX code.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                palette.forEach { hex ->
                    val c = ConverterEngines.parseHexColor(hex).getOrNull()?.let { Color(it.r, it.g, it.b) } ?: Color.Gray
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f).clickable {
                            copyToClipboard(context, "Palette Color", hex)
                            statusMsg = "Copied $hex"
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(c)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(hex, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
fun TeleprompterScreen() {
    var script by remember {
        mutableStateOf("Hey everyone! Welcome back to the channel.\n\nToday we're testing 3 offline creator tools that run completely on your phone with zero subscriptions.\n\nFirst up: instant blurry photo sharpening with a live before-and-after wipe.\n\nHit subscribe if this saved you time!")
    }
    var wpm by remember { mutableFloatStateOf(140f) }
    var fontSizeSp by remember { mutableFloatStateOf(24f) }
    var mirror by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()

    val wordCount = remember(script) { script.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.size }
    val durationSec = (wordCount / wpm * 60f).toInt()

    LaunchedEffect(playing, wpm) {
        while (playing) {
            delay(30)
            val pxStep = ((wpm / 140f) * 2.1f).toInt().coerceAtLeast(1)
            val next = scroll.value + pxStep
            if (next >= scroll.maxValue) {
                playing = false
            } else {
                scroll.scrollTo(next)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Words", "$wordCount", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            MetricBadge("Est. Duration", "${durationSec / 60}m ${durationSec % 60}s", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
        }
        Surface(
            shape = MaterialTheme.shapes.large,
            color = Color(0xFF141210),
            border = BorderStroke(2.dp, if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth().height(230.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scroll)
                        .padding(horizontal = 18.dp, vertical = 72.dp)
                        .graphicsLayer { scaleX = if (mirror) -1f else 1f }
                ) {
                    Text(
                        text = script.ifBlank { "Enter your video script below..." },
                        color = Color(0xFFF6F3EC),
                        fontSize = fontSizeSp.sp,
                        lineHeight = (fontSizeSp * 1.38f).sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                // Eye-line reading bar indicator
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .align(Alignment.Center)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { playing = !playing }, modifier = Modifier.weight(1f).height(50.dp)) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
                Spacer(Modifier.width(6.dp))
                Text(if (playing) "Pause" else "Auto-Scroll")
            }
            OutlinedButton(onClick = { playing = false }, modifier = Modifier.height(50.dp)) {
                Text("Stop")
            }
        }
        Text("Scroll Speed: ${wpm.toInt()} WPM", style = MaterialTheme.typography.titleSmall)
        Slider(wpm, { wpm = it }, valueRange = 70f..260f)
        Text("Font Size: ${fontSizeSp.toInt()} sp", style = MaterialTheme.typography.titleSmall)
        Slider(fontSizeSp, { fontSizeSp = it }, valueRange = 16f..40f)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Mirror horizontally (beam-splitter rig)", style = MaterialTheme.typography.bodyMedium)
            Switch(mirror, { mirror = it })
        }
        LabeledInputField(script, { script = it }, "Script Text", minLines = 5, mono = false)
    }
}

@Composable
fun SafeZoneAndBitrateScreen() {
    val formats = listOf("Shorts / Reels 9:16", "YouTube 16:9", "Instagram 4:5")
    var fIdx by remember { mutableIntStateOf(0) }
    var minutes by remember { mutableStateOf("10") }
    var resIdx by remember { mutableIntStateOf(1) }
    val resLabels = listOf("1080p 30fps", "1080p 60fps", "4K 30fps", "4K 60fps")
    val bitratesMbps = listOf(8.0, 12.0, 40.0, 60.0)
    val mins = minutes.toDoubleOrNull() ?: 0.0
    val mbTotal = bitratesMbps[resIdx] / 8.0 * mins * 60.0

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectablePillRow(formats, fIdx, { fIdx = it })
        val frameAspect = when (fIdx) { 0 -> 9f / 16f; 1 -> 16f / 9f; else -> 4f / 5f }
        Box(
            modifier = Modifier.fillMaxWidth().height(230.dp),
            contentAlignment = Alignment.Center
        ) {
            val safeColor = MaterialTheme.colorScheme.primary
            val uiDanger = Color.Red.copy(alpha = 0.25f)
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(frameAspect)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1D1B18))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    when (fIdx) {
                        0 -> {
                            // Top status + bottom caption + right action buttons
                            drawRect(uiDanger, topLeft = Offset.Zero, size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.12f))
                            drawRect(uiDanger, topLeft = Offset(0f, size.height * 0.74f), size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.26f))
                            drawRect(uiDanger, topLeft = Offset(size.width * 0.80f, size.height * 0.42f), size = androidx.compose.ui.geometry.Size(size.width * 0.20f, size.height * 0.32f))
                            drawRect(safeColor, topLeft = Offset(size.width * 0.06f, size.height * 0.14f), size = androidx.compose.ui.geometry.Size(size.width * 0.72f, size.height * 0.58f), style = Stroke(3f))
                        }
                        1 -> {
                            drawRect(uiDanger, topLeft = Offset(0f, size.height * 0.85f), size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.15f))
                            drawRect(safeColor, topLeft = Offset(size.width * 0.08f, size.height * 0.08f), size = androidx.compose.ui.geometry.Size(size.width * 0.84f, size.height * 0.74f), style = Stroke(3f))
                        }
                        else -> {
                            drawRect(safeColor, topLeft = Offset(size.width * 0.08f, size.height * 0.10f), size = androidx.compose.ui.geometry.Size(size.width * 0.84f, size.height * 0.80f), style = Stroke(3f))
                        }
                    }
                }
                Text(
                    "SAFE\nTITLE ZONE",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
        Text("Keep faces, captions & logos inside the orange dashed safe frame; red zones are covered by app UI.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider()
        SectionTitle("Upload Bitrate & Export Size Calculator")
        SelectablePillRow(resLabels, resIdx, { resIdx = it })
        LabeledInputField(minutes, { minutes = it }, "Video Duration (minutes)", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Target Bitrate", "${bitratesMbps[resIdx].toInt()} Mbps", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            MetricBadge("Est. File Size", if (mbTotal >= 1000) "%.2f GB".format(mbTotal / 1000.0) else "%.0f MB".format(mbTotal), MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
        }
    }
}

@Composable
fun TitleHashtagStudioScreen(onSave: (String, String) -> Unit) {
    var title by remember { mutableStateOf("5 Honest Camera Tips That Fix Blurry Videos (2026 Guide)") }
    var niche by remember { mutableStateOf("android, creator, video, tech, editing") }
    val audit = remember(title) { CreatorAndPrivacyEngines.auditCreatorTitle(title) }
    val hashtags = remember(niche) {
        niche.split(Regex("[,\\s]+")).map { it.trim().lowercase().replace(Regex("[^a-z0-9]"), "") }
            .filter { it.isNotEmpty() }.distinct().joinToString(" ") { "#$it" }
    }
    val scoreColor = when {
        audit.score >= 85 -> SuccessDark
        audit.score >= 60 -> MaterialTheme.colorScheme.primary
        else -> ErrorDark
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(title, { title = it }, "Video / Post Title", minLines = 2, mono = false)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("CTR Score", "${audit.score}/100 · ${audit.verdict}", scoreColor, Modifier.weight(1.3f))
            MetricBadge("Length", "${audit.charCount}/65", MaterialTheme.colorScheme.tertiary, Modifier.weight(0.7f))
        }
        if (audit.tips.isNotEmpty()) {
            ResultOutputCard("Optimization Tips", audit.tips.joinToString("\n• ", prefix = "• "), mono = false)
        }
        KeyValueRow("Platform Limits", "YT: ${audit.charCount}/100 · X: ${audit.charCount}/280 · Reels: ${audit.charCount}/2200", copyable = false)
        HorizontalDivider()
        LabeledInputField(niche, { niche = it }, "Keywords (comma-separated)", singleLine = true, mono = false)
        ResultOutputCard("Formatted Hashtags", hashtags, onSaveSnippet = onSave, mono = false)
    }
}

@Composable
fun BpmTimecodeStudioScreen() {
    var bpm by remember { mutableStateOf("120") }
    var taps by remember { mutableStateOf<List<Long>>(emptyList()) }
    var fpsIdx by remember { mutableIntStateOf(2) }
    val fpsList = listOf(24, 25, 30, 60)
    var secs by remember { mutableStateOf("125.5") }

    val bpmVal = bpm.toDoubleOrNull() ?: 120.0
    val delays = remember(bpmVal) { CreatorAndPrivacyEngines.delayTimesMs(bpmVal) }
    val tc = remember(secs, fpsIdx) {
        CreatorAndPrivacyEngines.formatSmpte(secs.toDoubleOrNull() ?: 0.0, fpsList[fpsIdx])
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LabeledInputField(bpm, { bpm = it }, "BPM", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            Button(
                onClick = {
                    val now = System.currentTimeMillis()
                    val recent = (taps + now).takeLast(6).filter { now - it < 3000L }
                    taps = recent
                    if (recent.size >= 2) {
                        val avgGap = (recent.last() - recent.first()).toDouble() / (recent.size - 1)
                        if (avgGap > 0) bpm = "%.1f".format(60_000.0 / avgGap)
                    }
                },
                modifier = Modifier.height(54.dp)
            ) {
                Text("TAP TEMPO")
            }
        }
        SectionTitle("Delay & Reverb Sync Times")
        delays.forEach { (note, ms) -> KeyValueRow(note, ms) }
        HorizontalDivider()
        SectionTitle("SMPTE Video Timecode")
        SelectablePillRow(fpsList.map { "$it FPS" }, fpsIdx, { fpsIdx = it })
        LabeledInputField(secs, { secs = it }, "Seconds", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        KeyValueRow("Timecode (HH:MM:SS:FF)", tc, valueColor = MaterialTheme.colorScheme.primary)
    }
}

// === PRIVACY & AD-SHIELD UTILITIES ===
@Composable
fun CleanLinkStripperScreen(onSave: (String, String) -> Unit) {
    var rawUrl by remember {
        mutableStateOf("https://www.youtube.com/watch?v=dQw4w9WgXcQ&si=trackingXYZ123&utm_source=share&utm_campaign=mobile&fbclid=IwAR0fake123")
    }
    val res = remember(rawUrl) { CreatorAndPrivacyEngines.stripTrackingParams(rawUrl) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(rawUrl, { rawUrl = it }, "Link with Tracking Parameters", minLines = 3)
        res.fold(
            onSuccess = { out ->
                MetricBadge(
                    "Trackers Removed",
                    "${out.removedParams.size} stripped",
                    if (out.removedParams.isNotEmpty()) SuccessDark else MaterialTheme.colorScheme.onSurfaceVariant,
                    Modifier.fillMaxWidth()
                )
                if (out.removedParams.isNotEmpty()) {
                    KeyValueRow("Removed Keys", out.removedParams.joinToString(", "), copyable = false, valueColor = MaterialTheme.colorScheme.primary)
                }
                ResultOutputCard("Clean Shareable URL", out.cleanedUrl, onSaveSnippet = onSave, badge = "PRIVATE")
            },
            onFailure = { ResultOutputCard("Invalid URL", it.message ?: "Enter full https:// URL", isError = true, mono = false) }
        )
    }
}

@Composable
fun DnsHostsShieldScreen(onSave: (String, String) -> Unit) {
    val context = LocalContext.current
    var modeIdx by remember { mutableIntStateOf(0) }
    val modes = listOf("Hosts", "uBlock", "AdGuard", "Dnsmasq")
    var domainsText by remember {
        mutableStateOf(CreatorAndPrivacyEngines.commonAdDomains.joinToString("\n"))
    }
    var newDomain by remember { mutableStateOf("") }
    var checkedSteps by remember { mutableStateOf(setOf<Int>()) }

    val blocklist = remember(domainsText, modeIdx) {
        CreatorAndPrivacyEngines.buildHostsBlocklist(domainsText.lines(), modes[modeIdx])
    }

    val presetPacks = listOf(
        "Core Ads" to listOf("doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com", "taboola.com", "outbrain.com"),
        "Social Track" to listOf("graph.instagram.com", "analytics.tiktok.com", "ads-api.twitter.com", "pixel.facebook.com", "tr.snapchat.com"),
        "Telemetry" to listOf("app-measurement.com", "crashlyticsreports-pa.googleapis.com", "events.data.microsoft.com", "telemetry.mozilla.org", "scorecardresearch.com"),
        "All Packs" to CreatorAndPrivacyEngines.commonAdDomains
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // One-tap shortcut straight to Android Network / Private DNS Settings
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Shield, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Activate System-Wide Ad-Shield", style = MaterialTheme.typography.titleMedium)
                }
                val steps = listOf(
                    "Copy a DNS hostname below (e.g. AdGuard DNS)",
                    "Tap \"Open Network Settings\" right below",
                    "Go to Private DNS → Provider hostname",
                    "Paste the hostname & tap Save"
                )
                steps.forEachIndexed { idx, txt ->
                    val done = checkedSteps.contains(idx)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                checkedSteps = if (done) checkedSteps - idx else checkedSteps + idx
                            }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (done) SuccessDark else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(txt, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                Button(
                    onClick = {
                        checkedSteps = checkedSteps + 1
                        val intent = android.content.Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)
                        runCatching { context.startActivity(intent) }
                            .onFailure {
                                runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_SETTINGS)) }
                            }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.Settings, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open Network / Private DNS Settings")
                }
            }
        }

        // Honest Blocks vs Doesn't Block card
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.medium,
                color = SuccessDark.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, SuccessDark.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("DNS BLOCKS", style = MaterialTheme.typography.labelSmall, color = SuccessDark)
                    Text("• Browser banner ads\n• In-app trackers\n• Pop-up ad domains\n• Telemetry & analytics", style = MaterialTheme.typography.bodySmall)
                }
            }
            Surface(
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.medium,
                color = ErrorDark.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, ErrorDark.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("DOESN'T BLOCK", style = MaterialTheme.typography.labelSmall, color = ErrorDark)
                    Text("• YouTube app video ads (same host)\n• Sponsored creator reads\n• First-party feed promos", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        SectionTitle("One-Tap Private DNS Hostnames")
        CreatorAndPrivacyEngines.privateDnsProviders.forEach { p ->
            KeyValueRow("${p.name} · ${p.note}", p.hostname)
        }
        HorizontalDivider()
        SectionTitle("Custom Blocklist Generator", "Load a preset or add your own domains.")
        SelectablePillRow(
            options = presetPacks.map { it.first },
            selectedIndex = -1,
            onSelected = { idx ->
                domainsText = presetPacks[idx].second.joinToString("\n")
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LabeledInputField(
                value = newDomain,
                onValueChange = { newDomain = it },
                label = "Add domain (e.g. ads.site.com)",
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    val d = newDomain.trim().lowercase()
                    if (d.contains(".")) {
                        domainsText = (domainsText.lines() + d).filter { it.isNotBlank() }.distinct().joinToString("\n")
                        newDomain = ""
                    }
                },
                modifier = Modifier.height(54.dp)
            ) { Text("Add") }
        }
        SelectablePillRow(modes, modeIdx, { modeIdx = it })
        LabeledInputField(domainsText, { domainsText = it }, "Domains to block (one per line)", minLines = 5)
        ResultOutputCard("${modes[modeIdx]} Blocklist Output", blocklist, onSaveSnippet = onSave)
    }
}
