package com.example.ui.tools

import android.content.Intent
import android.media.AudioTrack
import android.media.RingtoneManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tools.AudioDspEngine
import com.example.tools.AudioEditParams
import com.example.tools.AudioTrackData
import com.example.tools.ProcessedStereoAudio
import com.example.tools.VibePreset
import com.example.ui.components.*
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
internal fun WaveformVisualizer(
    peaks: FloatArray,
    durationSec: Float,
    startSec: Float,
    endSec: Float,
    accentColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxWidth().height(92.dp)) {
        val barCount = peaks.size.coerceAtLeast(1)
        val gap = 2.dp.toPx()
        val barW = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
        val startFrac = if (durationSec > 0f) (startSec / durationSec).coerceIn(0f, 1f) else 0f
        val endFrac = if (durationSec > 0f) (endSec / durationSec).coerceIn(startFrac, 1f) else 1f

        // Highlight active ringtone selection window
        val selX = startFrac * size.width
        val selW = ((endFrac - startFrac) * size.width).coerceAtLeast(4f)
        drawRoundRect(
            color = accentColor.copy(alpha = 0.14f),
            topLeft = Offset(selX, 0f),
            size = Size(selW, size.height),
            cornerRadius = CornerRadius(10f, 10f)
        )

        peaks.forEachIndexed { idx, peak ->
            val frac = idx.toFloat() / barCount
            val inside = frac in startFrac..endFrac
            val barH = (peak * size.height * 0.82f).coerceAtLeast(6f)
            val x = idx * (barW + gap)
            val y = (size.height - barH) / 2f
            drawRoundRect(
                color = if (inside) accentColor else mutedColor,
                topLeft = Offset(x, y),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
        // Selection boundary rails
        drawRect(accentColor, Offset(selX, 0f), Size(3f, size.height))
        drawRect(accentColor, Offset((selX + selW - 3f).coerceAtLeast(0f), 0f), Size(3f, size.height))
    }
}

@Composable
fun VibeRingtoneStudioScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var track by remember { mutableStateOf<AudioTrackData?>(null) }
    var peaks by remember { mutableStateOf(FloatArray(0)) }
    var selectedPreset by remember { mutableStateOf(VibePreset.AUTO_BEST) }
    var startSec by remember { mutableFloatStateOf(0f) }
    var clipLenSec by remember { mutableFloatStateOf(30f) }
    var isDecoding by remember { mutableStateOf(false) }
    var isRendering by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var activeAudioTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var cachedMix by remember { mutableStateOf<Pair<String, ProcessedStereoAudio>?>(null) }

    fun stopPlayback() {
        runCatching {
            activeAudioTrack?.pause()
            activeAudioTrack?.stop()
            activeAudioTrack?.release()
        }
        activeAudioTrack = null
        isPlaying = false
    }

    DisposableEffect(Unit) {
        onDispose { stopPlayback() }
    }

    fun applyTrack(data: AudioTrackData) {
        stopPlayback()
        track = data
        cachedMix = null
        val targetLen = min(30f, data.durationSec)
        clipLenSec = targetLen.coerceAtLeast(5f)
        val (bestStart, _) = AudioDspEngine.findBestWindow(data.samples, data.sampleRate, targetLen)
        startSec = bestStart
        peaks = AudioDspEngine.computeWaveformPeaks(data.samples, 88)
        selectedPreset = VibePreset.AUTO_BEST
        isError = false
        statusMsg = "Auto-selected loudest ${targetLen.roundToInt()}s drop at ${AudioDspEngine.formatSec(bestStart)}!"
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isDecoding = true
            statusMsg = "Decoding audio locally..."
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    AudioDspEngine.decodeAudioUri(context, uri, maxDurationSec = 120f)
                }
                isDecoding = false
                res.onSuccess { applyTrack(it) }
                    .onFailure {
                        isError = true
                        statusMsg = "Could not decode audio: ${it.localizedMessage}"
                    }
            }
        }
    }

    val currentParams = remember(selectedPreset, startSec, clipLenSec, track) {
        val maxDur = track?.durationSec ?: 30f
        val end = (startSec + clipLenSec).coerceAtMost(maxDur)
        AudioEditParams(
            startSec = startSec.coerceIn(0f, maxDur),
            endSec = end,
            speed = selectedPreset.speed,
            bassDb = selectedPreset.bassDb,
            trebleDb = selectedPreset.trebleDb,
            reverbWet = selectedPreset.reverbWet,
            delayWet = selectedPreset.delayWet,
            lowPassHz = selectedPreset.lowPassHz,
            spatial8D = selectedPreset.spatial8D,
            fadeInSec = selectedPreset.fadeInSec,
            fadeOutSec = selectedPreset.fadeOutSec,
            normalize = selectedPreset.normalize,
        )
    }
    val renderKey = remember(track, selectedPreset, startSec, clipLenSec) {
        "${track?.title}|${selectedPreset.name}|${startSec.roundToInt()}|${clipLenSec.roundToInt()}"
    }

    suspend fun ensureRenderedMix(): ProcessedStereoAudio? {
        val t = track ?: return null
        cachedMix?.let { (k, mix) -> if (k == renderKey) return mix }
        isRendering = true
        val mix = withContext(Dispatchers.Default) {
            AudioDspEngine.processAudio(t, currentParams)
        }
        isRendering = false
        cachedMix = renderKey to mix
        return mix
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (track == null) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.GraphicEq, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                    }
                    Text("One-Tap Vibe & Ringtone Remixer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Pick any MP3/M4A/WAV song. Auto Best finds the loudest 30s drop, then apply Slowed + Reverb, Nightcore, Bass Boost, or 8D Spatial — all offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { audioPicker.launch(arrayOf("audio/*")) },
                        enabled = !isDecoding,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("vibe_pick_audio_btn")
                    ) {
                        if (isDecoding) CircularProgressIndicator(Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                        else Icon(Icons.Rounded.AudioFile, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isDecoding) "Decoding..." else "Pick Song / Audio")
                    }
                    TextButton(
                        onClick = {
                            isDecoding = true
                            scope.launch {
                                val demo = withContext(Dispatchers.Default) { AudioDspEngine.createDemoTrack() }
                                isDecoding = false
                                applyTrack(demo)
                            }
                        },
                        modifier = Modifier.height(48.dp).testTag("vibe_demo_track_btn")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Try with demo drop track")
                    }
                }
            }
        } else {
            val loaded = track!!
            val endSec = (startSec + clipLenSec).coerceAtMost(loaded.durationSec)

            // Track header + change file
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(loaded.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(
                            "${AudioDspEngine.formatSec(loaded.durationSec)} · Clip ${AudioDspEngine.formatSec(startSec)} – ${AudioDspEngine.formatSec(endSec)} (${clipLenSec.roundToInt()}s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = { audioPicker.launch(arrayOf("audio/*")) },
                        modifier = Modifier.height(48.dp)
                    ) { Text("Change") }
                }
            }

            // Live Waveform + Auto Best Drop Window
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WaveformVisualizer(
                        peaks = peaks,
                        durationSec = loaded.durationSec,
                        startSec = startSec,
                        endSec = endSec,
                        accentColor = MaterialTheme.colorScheme.primary,
                        mutedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.30f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(
                            onClick = {
                                val (bestS, _) = AudioDspEngine.findBestWindow(loaded.samples, loaded.sampleRate, clipLenSec)
                                startSec = bestS
                                cachedMix = null
                                statusMsg = "Auto-picked loudest drop at ${AudioDspEngine.formatSec(bestS)}!"
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("vibe_auto_drop_btn")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Auto Best Drop")
                        }
                        Button(
                            onClick = {
                                if (isPlaying) {
                                    stopPlayback()
                                } else {
                                    scope.launch {
                                        val mix = ensureRenderedMix() ?: return@launch
                                        stopPlayback()
                                        val at = withContext(Dispatchers.Default) { AudioDspEngine.buildPlaybackTrack(mix) }
                                        activeAudioTrack = at
                                        isPlaying = true
                                        at.play()
                                        statusMsg = "Playing ${selectedPreset.label} preview (${AudioDspEngine.formatSec(mix.durationSec)})"
                                        delay((mix.durationSec * 1000).toLong() + 140L)
                                        if (activeAudioTrack === at) stopPlayback()
                                    }
                                }
                            },
                            enabled = !isRendering,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("vibe_play_btn")
                        ) {
                            if (isRendering) CircularProgressIndicator(Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                            else Icon(if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isRendering) "Mixing..." else if (isPlaying) "Stop" else "Preview")
                        }
                    }

                    // Simple Start + Length sliders
                    if (loaded.durationSec > clipLenSec + 0.5f) {
                        Text("Start: ${AudioDspEngine.formatSec(startSec)}", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = startSec,
                            onValueChange = { startSec = it; cachedMix = null; stopPlayback() },
                            valueRange = 0f..(loaded.durationSec - clipLenSec).coerceAtLeast(0.5f)
                        )
                    }
                    Text("Ringtone Length: ${clipLenSec.roundToInt()}s", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = clipLenSec,
                        onValueChange = {
                            clipLenSec = it
                            startSec = startSec.coerceAtMost((loaded.durationSec - it).coerceAtLeast(0f))
                            cachedMix = null
                            stopPlayback()
                        },
                        valueRange = 5f..min(60f, loaded.durationSec).coerceAtLeast(6f)
                    )
                }
            }

            // One-Tap Vibe Preset Grid (Suncore / SlowedLab inspired!)
            SectionTitle("One-Tap Vibe Styles")
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VibePreset.entries.forEach { preset ->
                    val selected = preset == selectedPreset
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .width(146.dp)
                            .heightIn(min = 68.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                selectedPreset = preset
                                cachedMix = null
                                stopPlayback()
                                statusMsg = "Style: ${preset.label} — ${preset.subtitle}"
                            }
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                preset.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                preset.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                        }
                    }
                }
            }

            // Export as Ringtone / Music / Share
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        scope.launch {
                            val mix = ensureRenderedMix() ?: return@launch
                            val res = withContext(Dispatchers.IO) {
                                val wav = AudioDspEngine.encodeStereoWavBytes(mix.left, mix.right, mix.sampleRate)
                                AudioDspEngine.saveWavToMediaStore(
                                    context,
                                    wav,
                                    "${loaded.title}_${selectedPreset.name.lowercase()}",
                                    asRingtone = true
                                )
                            }
                            isError = res.isFailure
                            statusMsg = res.fold(
                                onSuccess = { "Saved to Ringtones/CaliberStudio ($it)! Open Ringtone Picker to set it." },
                                onFailure = { "Save failed: ${it.localizedMessage}" }
                            )
                        }
                    },
                    enabled = !isRendering,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("vibe_save_ringtone_btn")
                ) {
                    Icon(Icons.Rounded.RingVolume, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Ringtone")
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val mix = ensureRenderedMix() ?: return@launch
                            val res = withContext(Dispatchers.IO) {
                                val wav = AudioDspEngine.encodeStereoWavBytes(mix.left, mix.right, mix.sampleRate)
                                AudioDspEngine.shareWavAudio(context, wav, "${loaded.title}_${selectedPreset.name.lowercase()}")
                            }
                            if (res.isFailure) {
                                isError = true
                                statusMsg = "Share failed: ${res.exceptionOrNull()?.localizedMessage}"
                            }
                        }
                    },
                    enabled = !isRendering,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("vibe_share_btn")
                ) {
                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share WAV")
                }
            }

            FilledTonalButton(
                onClick = {
                    scope.launch {
                        val mix = ensureRenderedMix() ?: return@launch
                        val res = withContext(Dispatchers.IO) {
                            val wav = AudioDspEngine.encodeStereoWavBytes(mix.left, mix.right, mix.sampleRate)
                            AudioDspEngine.saveWavToMediaStore(
                                context,
                                wav,
                                "${loaded.title}_${selectedPreset.name.lowercase()}",
                                asRingtone = false
                            )
                        }
                        isError = res.isFailure
                        statusMsg = res.fold(
                            onSuccess = { "Downloaded WAV to Music/CaliberStudio ($it)" },
                            onFailure = { "Download failed: ${it.localizedMessage}" }
                        )
                    }
                },
                enabled = !isRendering,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("vibe_download_music_btn")
            ) {
                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Download Music WAV")
            }

            OutlinedButton(
                onClick = {
                    val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose Caliber Ringtone")
                    }
                    runCatching { context.startActivity(intent) }
                        .onFailure { statusMsg = "Open Settings → Sound & vibration → Phone ringtone." }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.Settings, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Phone Ringtone Picker")
            }

            if (statusMsg != null) {
                Text(
                    statusMsg!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isError) MaterialTheme.colorScheme.error else SuccessDark
                )
            }
        }
    }
}
