package com.example.ui.tools

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tools.*
import com.example.ui.components.SectionTitle
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.random.Random

@Composable
internal fun WallpaperResolutionChips(
    selected: WallpaperResolution,
    onSelect: (WallpaperResolution) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        WallpaperResolution.entries.forEach { res ->
            FilterChip(
                selected = selected == res,
                onClick = { onSelect(res) },
                label = { Text(res.label) },
                modifier = Modifier.height(48.dp)
            )
        }
    }
}

@Composable
internal fun WallpaperPaletteRow(
    selectedId: String,
    customPalette: WallpaperPalette? = null,
    onSelect: (WallpaperPalette) -> Unit,
    onShuffle: () -> Unit
) {
    val palettes = remember(customPalette) {
        if (customPalette != null) listOf(customPalette) + WallpaperEngine.curatedPalettes
        else WallpaperEngine.curatedPalettes
    }
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedIconButton(
            onClick = onShuffle,
            modifier = Modifier.size(48.dp).testTag("wallpaper_shuffle_palette_btn")
        ) {
            Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle random palette", modifier = Modifier.size(20.dp))
        }
        palettes.forEach { pal ->
            val isSelected = pal.id == selectedId
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                ),
                modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(pal) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        pal.colors.take(4).forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(c))
                                    .border(0.5.dp, Color.Black.copy(alpha = 0.15f), CircleShape)
                            )
                        }
                    }
                    Text(
                        pal.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun WallpaperExportBar(
    busy: Boolean,
    statusMsg: String?,
    isError: Boolean,
    onApply: (WallpaperTarget) -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit
) {
    var showTargetMenu by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1.55f)) {
                Button(
                    onClick = { showTargetMenu = true },
                    enabled = !busy,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("wallpaper_apply_btn")
                ) {
                    Icon(Icons.Rounded.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (busy) "Working..." else "Set Wallpaper", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(
                    expanded = showTargetMenu,
                    onDismissRequest = { showTargetMenu = false }
                ) {
                    WallpaperTarget.entries.forEach { target ->
                        DropdownMenuItem(
                            text = { Text(target.label) },
                            leadingIcon = {
                                Icon(
                                    when (target) {
                                        WallpaperTarget.HOME -> Icons.Rounded.Home
                                        WallpaperTarget.LOCK -> Icons.Rounded.Lock
                                        WallpaperTarget.BOTH -> Icons.Rounded.Smartphone
                                    },
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                showTargetMenu = false
                                onApply(target)
                            }
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = onDownload,
                enabled = !busy,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier.weight(0.9f).height(48.dp).testTag("wallpaper_download_btn")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save", maxLines = 1)
            }
            OutlinedIconButton(
                onClick = onShare,
                enabled = !busy,
                modifier = Modifier.size(48.dp).testTag("wallpaper_share_btn")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = "Share wallpaper PNG", modifier = Modifier.size(18.dp))
            }
        }
        if (busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (statusMsg != null) {
            Text(
                statusMsg,
                style = MaterialTheme.typography.labelSmall,
                color = if (isError) MaterialTheme.colorScheme.error else SuccessDark
            )
        }
    }
}

@Composable
private fun WallpaperPreviewCard(
    bitmap: Bitmap?,
    badge: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF141210),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .height(340.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Generated wallpaper preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                CircularProgressIndicator()
            }
            // Subtle mock lock-screen clock overlay hint so user feels how it looks on phone
            Column(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "09:41",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.88f)
                )
                Text(
                    "Tue, Dec 29",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.52f),
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)
            ) {
                Text(
                    badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

// =========================================================================
// 1. WALLPAPER FACTORY (9 photoprism/wallpaper-generator engines)
// =========================================================================
@Composable
fun WallpaperFactoryScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var style by remember { mutableStateOf(WallpaperStyle.AURORA_BLURS) }
    var palette by remember { mutableStateOf(WallpaperEngine.curatedPalettes.first()) }
    var customPalette by remember { mutableStateOf<WallpaperPalette?>(null) }
    var seed by remember { mutableLongStateOf(42L) }
    var grain by remember { mutableFloatStateOf(0.14f) }
    var glow by remember { mutableFloatStateOf(0.72f) }
    var amoledDark by remember { mutableStateOf(false) }
    var resolution by remember { mutableStateOf(WallpaperResolution.FHD) }

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    LaunchedEffect(style, palette, seed, grain, glow, amoledDark) {
        val bmp = withContext(Dispatchers.Default) {
            WallpaperEngine.renderProceduralWallpaper(
                style = style,
                palette = palette,
                width = 450,
                height = 800,
                seed = seed,
                grain = grain,
                glow = glow,
                amoledDark = amoledDark
            )
        }
        previewBitmap = bmp
    }

    fun exportOrApply(action: (Bitmap) -> Result<String>) {
        if (busy) return
        busy = true
        statusMsg = "Rendering ${resolution.label}..."
        isError = false
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                val hd = WallpaperEngine.renderProceduralWallpaper(
                    style = style,
                    palette = palette,
                    width = resolution.width,
                    height = resolution.height,
                    seed = seed,
                    grain = grain,
                    glow = glow,
                    amoledDark = amoledDark
                )
                try {
                    action(hd)
                } finally {
                    hd.recycle()
                }
            }
            busy = false
            isError = result.isFailure
            statusMsg = result.fold(
                onSuccess = { it },
                onFailure = { it.localizedMessage ?: "Export failed." }
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WallpaperPreviewCard(
            bitmap = previewBitmap,
            badge = "${style.label} · ${resolution.label}"
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = {
                    val nextSeed = Random.nextLong(1, 999_999)
                    seed = nextSeed
                    style = WallpaperStyle.entries[Random.nextInt(WallpaperStyle.entries.size)]
                    val pick = WallpaperEngine.curatedPalettes[Random.nextInt(WallpaperEngine.curatedPalettes.size)]
                    palette = pick
                    glow = 0.55f + Random.nextFloat() * 0.40f
                    grain = 0.08f + Random.nextFloat() * 0.16f
                    statusMsg = "Auto-generated fresh ${style.label} (${pick.name})"
                    isError = false
                },
                modifier = Modifier.weight(1f).height(48.dp).testTag("wallpaper_auto_btn")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Auto Design")
            }
            OutlinedButton(
                onClick = { seed = Random.nextLong(1, 999_999) },
                modifier = Modifier.weight(1f).height(48.dp).testTag("wallpaper_reseed_btn")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("New Pattern")
            }
        }

        WallpaperExportBar(
            busy = busy,
            statusMsg = statusMsg,
            isError = isError,
            onApply = { target ->
                exportOrApply { hd -> WallpaperEngine.applyWallpaper(context, hd, target) }
            },
            onDownload = {
                exportOrApply { hd ->
                    CreatorAndPrivacyEngines.saveBitmapToGallery(
                        context, hd, "Caliber_${style.name.lowercase()}", Bitmap.CompressFormat.PNG, 100
                    ).map { "Saved ${resolution.label} to $it" }
                }
            },
            onShare = {
                exportOrApply { hd ->
                    CreatorAndPrivacyEngines.shareBitmapToApps(
                        context, hd, "Caliber_Wallpaper", "Share Wallpaper"
                    ).map { "Ready to share!" }
                }
            }
        )

        SectionTitle("9 Procedural Engines")
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WallpaperStyle.entries.forEach { st ->
                FilterChip(
                    selected = style == st,
                    onClick = { style = st },
                    label = { Text(st.label, maxLines = 1) },
                    modifier = Modifier.height(48.dp)
                )
            }
        }
        Text(style.tagline, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        SectionTitle("Color Palette")
        WallpaperPaletteRow(
            selectedId = palette.id,
            customPalette = customPalette,
            onSelect = { palette = it },
            onShuffle = {
                val p = WallpaperEngine.generateRandomPalette(Random.nextLong(1, 999_999))
                customPalette = p
                palette = p
            }
        )

        SectionTitle("Fine Controls")
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("AMOLED Deep Dark Backdrop", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = amoledDark, onCheckedChange = { amoledDark = it })
        }
        Text("Glow & Energy: ${(glow * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
        Slider(value = glow, onValueChange = { glow = it }, valueRange = 0.2f..1f)
        Text("Film Grain: ${(grain * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
        Slider(value = grain, onValueChange = { grain = it }, valueRange = 0f..0.45f)

        SectionTitle("Export Resolution")
        WallpaperResolutionChips(resolution) { resolution = it }
    }
}

// =========================================================================
// 2. MESH GRADIENT LAB (27 firecmsco/neat presets + live motion preview)
// =========================================================================
@Composable
fun MeshGradientStudioScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var presetIdx by remember { mutableIntStateOf(0) }
    val preset = WallpaperEngine.meshPresets[presetIdx]
    var phase by remember { mutableFloatStateOf(0.18f) }
    var playing by remember { mutableStateOf(true) }
    var speed by remember { mutableFloatStateOf(0.45f) }
    var grain by remember { mutableFloatStateOf(preset.defaultGrain) }
    var softness by remember { mutableFloatStateOf(preset.defaultSoftness) }
    var saturation by remember { mutableFloatStateOf(1.05f) }
    var resolution by remember { mutableStateOf(WallpaperResolution.FHD) }

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    LaunchedEffect(playing, speed) {
        while (playing) {
            phase = (phase + 0.008f + speed * 0.018f) % 1f
            delay(65L)
        }
    }

    LaunchedEffect(presetIdx, phase, grain, softness, saturation) {
        val bmp = withContext(Dispatchers.Default) {
            WallpaperEngine.renderMeshGradient(
                preset = preset,
                width = 360,
                height = 640,
                phase = phase,
                grain = grain,
                softness = softness,
                saturationShift = saturation
            )
        }
        previewBitmap = bmp
    }

    fun exportOrApply(action: (Bitmap) -> Result<String>) {
        if (busy) return
        busy = true
        statusMsg = "Rendering ${resolution.label} mesh..."
        isError = false
        val snapPhase = phase
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                val hd = WallpaperEngine.renderMeshGradient(
                    preset = preset,
                    width = resolution.width,
                    height = resolution.height,
                    phase = snapPhase,
                    grain = grain,
                    softness = softness,
                    saturationShift = saturation
                )
                try {
                    action(hd)
                } finally {
                    hd.recycle()
                }
            }
            busy = false
            isError = result.isFailure
            statusMsg = result.fold(onSuccess = { it }, onFailure = { it.localizedMessage ?: "Export failed." })
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WallpaperPreviewCard(
            bitmap = previewBitmap,
            badge = "${preset.name} · ${if (playing) "LIVE" else "PAUSED"}"
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = { playing = !playing },
                modifier = Modifier.weight(1f).height(48.dp).testTag("mesh_play_toggle_btn")
            ) {
                Icon(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (playing) "Pause Drift" else "Play Drift")
            }
            OutlinedButton(
                onClick = {
                    val next = Random.nextInt(WallpaperEngine.meshPresets.size)
                    presetIdx = next
                    val p = WallpaperEngine.meshPresets[next]
                    grain = p.defaultGrain
                    softness = p.defaultSoftness
                    phase = Random.nextFloat()
                    saturation = 0.95f + Random.nextFloat() * 0.3f
                    statusMsg = "Remixed to ${p.name}"
                    isError = false
                },
                modifier = Modifier.weight(1f).height(48.dp).testTag("mesh_remix_btn")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Auto Remix")
            }
        }

        WallpaperExportBar(
            busy = busy,
            statusMsg = statusMsg,
            isError = isError,
            onApply = { target -> exportOrApply { hd -> WallpaperEngine.applyWallpaper(context, hd, target) } },
            onDownload = {
                exportOrApply { hd ->
                    CreatorAndPrivacyEngines.saveBitmapToGallery(
                        context, hd, "Caliber_mesh_${preset.id}", Bitmap.CompressFormat.PNG, 100
                    ).map { "Saved ${resolution.label} to $it" }
                }
            },
            onShare = {
                exportOrApply { hd ->
                    CreatorAndPrivacyEngines.shareBitmapToApps(
                        context, hd, "Caliber_Mesh", "Share Mesh Gradient"
                    ).map { "Ready to share!" }
                }
            }
        )

        SectionTitle("27 Smooth Presets")
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WallpaperEngine.meshPresets.forEachIndexed { idx, item ->
                val isSelected = idx == presetIdx
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        if (isSelected) 2.dp else 1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            presetIdx = idx
                            grain = item.defaultGrain
                            softness = item.defaultSoftness
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(Color(item.colors[2]))
                                .border(2.dp, Color(item.colors[3]), CircleShape)
                        )
                        Text(item.name, style = MaterialTheme.typography.labelSmall, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }

        SectionTitle("Mesh Tuning")
        Text("Motion Speed: ${(speed * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
        Slider(value = speed, onValueChange = { speed = it }, valueRange = 0.1f..1f)
        Text("Softness: ${(softness * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
        Slider(value = softness, onValueChange = { softness = it }, valueRange = 0.35f..1f)
        Text("Grain Texture: ${(grain * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
        Slider(value = grain, onValueChange = { grain = it }, valueRange = 0f..0.45f)
        Text("Vibrance: ${(saturation * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
        Slider(value = saturation, onValueChange = { saturation = it }, valueRange = 0.4f..1.5f)

        SectionTitle("Snapshot Resolution")
        WallpaperResolutionChips(resolution) { resolution = it }
    }
}

// =========================================================================
// 3. PATTERN WALLPAPERS (8 chrokh/svg-and-canvas-pattern-generator styles)
// =========================================================================
@Composable
fun PatternWallpaperScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var style by remember { mutableStateOf(PatternStyle.ISOMETRIC_CUBES) }
    var palette by remember { mutableStateOf(WallpaperEngine.curatedPalettes[0]) }
    var customPalette by remember { mutableStateOf<WallpaperPalette?>(null) }
    var density by remember { mutableFloatStateOf(0.45f) }
    var strokeScale by remember { mutableFloatStateOf(0.45f) }
    var angleDeg by remember { mutableFloatStateOf(0f) }
    var grain by remember { mutableFloatStateOf(0.08f) }
    var amoledDark by remember { mutableStateOf(false) }
    var resolution by remember { mutableStateOf(WallpaperResolution.FHD) }

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    LaunchedEffect(style, palette, density, strokeScale, angleDeg, grain, amoledDark) {
        val bmp = withContext(Dispatchers.Default) {
            WallpaperEngine.renderPatternWallpaper(
                style = style,
                palette = palette,
                width = 450,
                height = 800,
                density = density,
                strokeScale = strokeScale,
                angleDeg = angleDeg,
                grain = grain,
                amoledDark = amoledDark
            )
        }
        previewBitmap = bmp
    }

    fun exportOrApply(action: (Bitmap) -> Result<String>) {
        if (busy) return
        busy = true
        statusMsg = "Rendering crisp ${resolution.label} pattern..."
        isError = false
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                val hd = WallpaperEngine.renderPatternWallpaper(
                    style = style,
                    palette = palette,
                    width = resolution.width,
                    height = resolution.height,
                    density = density,
                    strokeScale = strokeScale,
                    angleDeg = angleDeg,
                    grain = grain,
                    amoledDark = amoledDark
                )
                try {
                    action(hd)
                } finally {
                    hd.recycle()
                }
            }
            busy = false
            isError = result.isFailure
            statusMsg = result.fold(onSuccess = { it }, onFailure = { it.localizedMessage ?: "Export failed." })
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WallpaperPreviewCard(
            bitmap = previewBitmap,
            badge = "${style.label} · ${resolution.label}"
        )

        FilledTonalButton(
            onClick = {
                style = PatternStyle.entries[Random.nextInt(PatternStyle.entries.size)]
                palette = WallpaperEngine.curatedPalettes[Random.nextInt(WallpaperEngine.curatedPalettes.size)]
                density = 0.25f + Random.nextFloat() * 0.5f
                strokeScale = 0.25f + Random.nextFloat() * 0.55f
                angleDeg = listOf(0f, 15f, -15f, 30f, 45f)[Random.nextInt(5)]
                statusMsg = "Auto balanced ${style.label}!"
                isError = false
            },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pattern_auto_btn")
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Auto Balance Pattern")
        }

        WallpaperExportBar(
            busy = busy,
            statusMsg = statusMsg,
            isError = isError,
            onApply = { target -> exportOrApply { hd -> WallpaperEngine.applyWallpaper(context, hd, target) } },
            onDownload = {
                exportOrApply { hd ->
                    CreatorAndPrivacyEngines.saveBitmapToGallery(
                        context, hd, "Caliber_pattern_${style.name.lowercase()}", Bitmap.CompressFormat.PNG, 100
                    ).map { "Saved ${resolution.label} to $it" }
                }
            },
            onShare = {
                exportOrApply { hd ->
                    CreatorAndPrivacyEngines.shareBitmapToApps(
                        context, hd, "Caliber_Pattern", "Share Pattern Wallpaper"
                    ).map { "Ready to share!" }
                }
            }
        )

        SectionTitle("8 Geometric Styles")
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PatternStyle.entries.forEach { st ->
                FilterChip(
                    selected = style == st,
                    onClick = { style = st },
                    label = { Text(st.label, maxLines = 1) },
                    modifier = Modifier.height(48.dp)
                )
            }
        }
        Text(style.tagline, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        SectionTitle("Color Palette")
        WallpaperPaletteRow(
            selectedId = palette.id,
            customPalette = customPalette,
            onSelect = { palette = it },
            onShuffle = {
                val p = WallpaperEngine.generateRandomPalette(Random.nextLong(1, 999_999))
                customPalette = p
                palette = p
            }
        )

        SectionTitle("Geometry Controls")
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("AMOLED Black Base", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = amoledDark, onCheckedChange = { amoledDark = it })
        }
        Text("Density / Scale: ${(density * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
        Slider(value = density, onValueChange = { density = it }, valueRange = 0.12f..1f)
        Text("Weight / Thickness: ${(strokeScale * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
        Slider(value = strokeScale, onValueChange = { strokeScale = it }, valueRange = 0.1f..1f)
        Text("Rotation: ${angleDeg.roundToInt()}°", style = MaterialTheme.typography.labelSmall)
        Slider(value = angleDeg, onValueChange = { angleDeg = it }, valueRange = -45f..45f)
        Text("Paper Grain: ${(grain * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
        Slider(value = grain, onValueChange = { grain = it }, valueRange = 0f..0.35f)

        SectionTitle("Export Resolution")
        WallpaperResolutionChips(resolution) { resolution = it }
    }
}
