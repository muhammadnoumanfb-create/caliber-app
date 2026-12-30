package com.example.ui.tools

import android.media.AudioTrack
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tools.AudioDspEngine
import com.example.tools.AudioEditParams
import com.example.tools.AudioTrackData
import com.example.ui.components.*
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun WaveformAudioLabScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var track by remember { mutableStateOf<AudioTrackData?>(null) }
    var peaks by remember { mutableStateOf(FloatArray(0)) }
    var startFrac by remember { mutableFloatStateOf(0f) }
    var endFrac by remember { mutableFloatStateOf(1f) }
    var speed by remember { mutableFloatStateOf(1.0f) }
    var bassDb by remember { mutableFloatStateOf(0f) }
    var trebleDb by remember { mutableFloatStateOf(0f) }
    var reverbWet by remember { mutableFloatStateOf(0f) }
    var delayWet by remember { mutableFloatStateOf(0f) }
    var drive by remember { mutableFloatStateOf(0f) }
    var fadeInSec by remember { mutableFloatStateOf(0.4f) }
    var fadeOutSec by remember { mutableFloatStateOf(1.0f) }
    var reverse by remember { mutableStateOf(false) }
    var spatial8D by remember { mutableStateOf(false) }
    var normalize by remember { mutableStateOf(true) }

    var isBusy by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var activeAudioTrack by remember { mutableStateOf<AudioTrack?>(null) }

    fun stopPlayback() {
        runCatching {
            activeAudioTrack?.pause()
            activeAudioTrack?.stop()
            activeAudioTrack?.release()
        }
        activeAudioTrack = null
        isPlaying = false
    }

    DisposableEffect(Unit) { onDispose { stopPlayback() } }

    fun loadTrack(data: AudioTrackData) {
        stopPlayback()
        track = data
        peaks = AudioDspEngine.computeWaveformPeaks(data.samples, 96)
        startFrac = 0f
        endFrac = 1f
        isError = false
        statusMsg = "Loaded ${data.title} (${AudioDspEngine.formatSec(data.durationSec)}, ${data.sampleRate} Hz)"
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isBusy = true
            statusMsg = "Decoding PCM waveform..."
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    AudioDspEngine.decodeAudioUri(context, uri, maxDurationSec = 120f)
                }
                isBusy = false
                res.onSuccess { loadTrack(it) }
                    .onFailure {
                        isError = true
                        statusMsg = "Decode failed: ${it.localizedMessage}"
                    }
            }
        }
    }

    fun buildParams(loaded: AudioTrackData): AudioEditParams {
        val dur = loaded.durationSec
        val s = (startFrac * dur).coerceIn(0f, (dur - 0.5f).coerceAtLeast(0f))
        val e = (endFrac * dur).coerceIn((s + 0.5f).coerceAtMost(dur), dur)
        return AudioEditParams(
            startSec = s,
            endSec = e,
            speed = speed,
            bassDb = bassDb,
            trebleDb = trebleDb,
            reverbWet = reverbWet,
            delayWet = delayWet,
            drive = drive,
            spatial8D = spatial8D,
            reverse = reverse,
            fadeInSec = fadeInSec,
            fadeOutSec = fadeOutSec,
            normalize = normalize
        )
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
                        Icon(Icons.Rounded.Tune, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                    }
                    Text("Waveform Audio Lab", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Full mobile audio workstation: trim waveform, Fade In/Out, Speed/Pitch, Bass & Treble EQ, Reverb, Echo Delay, Drive, Reverse & WAV export.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { audioPicker.launch(arrayOf("audio/*")) },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wave_pick_btn")
                    ) {
                        Icon(Icons.Rounded.AudioFile, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isBusy) "Loading..." else "Open Audio File")
                    }
                    TextButton(
                        onClick = {
                            isBusy = true
                            scope.launch {
                                val demo = withContext(Dispatchers.Default) { AudioDspEngine.createDemoTrack() }
                                isBusy = false
                                loadTrack(demo)
                            }
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Load demo track")
                    }
                }
            }
        } else {
            val loaded = track!!
            val sSec = startFrac * loaded.durationSec
            val eSec = endFrac * loaded.durationSec

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${loaded.title} · ${AudioDspEngine.formatSec(sSec)}–${AudioDspEngine.formatSec(eSec)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }, modifier = Modifier.height(48.dp)) {
                            Text("Replace")
                        }
                    }

                    WaveformVisualizer(
                        peaks = peaks,
                        durationSec = loaded.durationSec,
                        startSec = sSec,
                        endSec = eSec,
                        accentColor = MaterialTheme.colorScheme.primary,
                        mutedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)
                    )

                    Text("Trim Window (${AudioDspEngine.formatSec(eSec - sSec)})", style = MaterialTheme.typography.labelSmall)
                    RangeSlider(
                        value = startFrac..endFrac,
                        onValueChange = { r ->
                            if (r.endInclusive - r.start >= 0.05f) {
                                startFrac = r.start
                                endFrac = r.endInclusive
                                stopPlayback()
                            }
                        }
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                if (isPlaying) stopPlayback()
                                else {
                                    isBusy = true
                                    scope.launch {
                                        val mix = withContext(Dispatchers.Default) {
                                            AudioDspEngine.processAudio(loaded, buildParams(loaded))
                                        }
                                        val at = withContext(Dispatchers.Default) { AudioDspEngine.buildPlaybackTrack(mix) }
                                        isBusy = false
                                        stopPlayback()
                                        activeAudioTrack = at
                                        isPlaying = true
                                        at.play()
                                        delay((mix.durationSec * 1000).toLong() + 140L)
                                        if (activeAudioTrack === at) stopPlayback()
                                    }
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("wave_play_btn")
                        ) {
                            Icon(if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isBusy) "Working..." else if (isPlaying) "Stop" else "Preview")
                        }
                        FilledTonalButton(
                            onClick = {
                                val (bestS, bestE) = AudioDspEngine.findBestWindow(loaded.samples, loaded.sampleRate, 30f)
                                startFrac = (bestS / loaded.durationSec).coerceIn(0f, 1f)
                                endFrac = (bestE / loaded.durationSec).coerceIn(0f, 1f)
                                statusMsg = "Auto-trimmed to loudest 30s peak!"
                            },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Auto 30s")
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            val (bestS, bestE) = AudioDspEngine.findBestWindow(loaded.samples, loaded.sampleRate, 30f)
                            startFrac = (bestS / loaded.durationSec).coerceIn(0f, 1f)
                            endFrac = (bestE / loaded.durationSec).coerceIn(0f, 1f)
                            speed = 1.0f
                            bassDb = 2.5f
                            trebleDb = 2.0f
                            reverbWet = 0.10f
                            delayWet = 0f
                            drive = 0.12f
                            fadeInSec = 0.4f
                            fadeOutSec = 1.4f
                            reverse = false
                            spatial8D = false
                            normalize = true
                            stopPlayback()
                            statusMsg = "Auto Master applied! Loudest 30s + balanced Bass/Treble + smooth fades."
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("wave_auto_master_btn")
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Auto Master (Best Cut + Clean Sound)")
                    }
                }
            }

            // DSP Controls Card
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionTitle("EQ, Effects & Dynamics")
                        TextButton(
                            onClick = {
                                speed = 1f; bassDb = 0f; trebleDb = 0f; reverbWet = 0f
                                delayWet = 0f; drive = 0f; fadeInSec = 0.4f; fadeOutSec = 1f
                                reverse = false; spatial8D = false; normalize = true
                            },
                            modifier = Modifier.height(48.dp)
                        ) { Text("Reset FX") }
                    }

                    Text("Speed / Pitch: ${"%.2f".format(speed)}×", style = MaterialTheme.typography.labelSmall)
                    Slider(value = speed, onValueChange = { speed = it }, valueRange = 0.6f..1.6f)

                    Text("Bass EQ (95 Hz): ${if (bassDb >= 0) "+" else ""}${bassDb.roundToInt()} dB", style = MaterialTheme.typography.labelSmall)
                    Slider(value = bassDb, onValueChange = { bassDb = it }, valueRange = -10f..12f)

                    Text("Treble EQ (4.2 kHz): ${if (trebleDb >= 0) "+" else ""}${trebleDb.roundToInt()} dB", style = MaterialTheme.typography.labelSmall)
                    Slider(value = trebleDb, onValueChange = { trebleDb = it }, valueRange = -10f..12f)

                    Text("Stereo Reverb: ${(reverbWet * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = reverbWet, onValueChange = { reverbWet = it }, valueRange = 0f..0.75f)

                    Text("Delay Echo: ${(delayWet * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = delayWet, onValueChange = { delayWet = it }, valueRange = 0f..0.55f)

                    Text("Warm Drive / Punch: ${(drive * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = drive, onValueChange = { drive = it }, valueRange = 0f..0.60f)

                    Text("Fade In: ${"%.1f".format(fadeInSec)}s · Fade Out: ${"%.1f".format(fadeOutSec)}s", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Slider(value = fadeInSec, onValueChange = { fadeInSec = it }, valueRange = 0f..4f, modifier = Modifier.weight(1f))
                        Slider(value = fadeOutSec, onValueChange = { fadeOutSec = it }, valueRange = 0f..5f, modifier = Modifier.weight(1f))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = normalize,
                            onClick = { normalize = !normalize },
                            label = { Text("Normalize") },
                            modifier = Modifier.height(48.dp)
                        )
                        FilterChip(
                            selected = spatial8D,
                            onClick = { spatial8D = !spatial8D },
                            label = { Text("8D Pan") },
                            modifier = Modifier.height(48.dp)
                        )
                        FilterChip(
                            selected = reverse,
                            onClick = { reverse = !reverse },
                            label = { Text("Reverse") },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        isBusy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                val mix = AudioDspEngine.processAudio(loaded, buildParams(loaded))
                                val wav = AudioDspEngine.encodeStereoWavBytes(mix.left, mix.right, mix.sampleRate)
                                AudioDspEngine.saveWavToMediaStore(context, wav, "${loaded.title}_edit", asRingtone = false)
                            }
                            isBusy = false
                            isError = res.isFailure
                            statusMsg = res.fold(
                                onSuccess = { "Saved WAV to Music/CaliberStudio ($it)" },
                                onFailure = { "Export failed: ${it.localizedMessage}" }
                            )
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("wave_export_btn")
                ) {
                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export WAV")
                }
                OutlinedButton(
                    onClick = {
                        isBusy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                val mix = AudioDspEngine.processAudio(loaded, buildParams(loaded))
                                val wav = AudioDspEngine.encodeStereoWavBytes(mix.left, mix.right, mix.sampleRate)
                                AudioDspEngine.shareWavAudio(context, wav, "${loaded.title}_edit")
                            }
                            isBusy = false
                            if (res.isFailure) {
                                isError = true
                                statusMsg = "Share failed: ${res.exceptionOrNull()?.localizedMessage}"
                            }
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
            }

            FilledTonalButton(
                onClick = {
                    isBusy = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            val mix = AudioDspEngine.processAudio(loaded, buildParams(loaded))
                            val wav = AudioDspEngine.encodeStereoWavBytes(mix.left, mix.right, mix.sampleRate)
                            AudioDspEngine.saveWavToMediaStore(context, wav, "${loaded.title}_ringtone", asRingtone = true)
                        }
                        isBusy = false
                        isError = res.isFailure
                        statusMsg = res.fold(
                            onSuccess = { "Saved to Ringtones/CaliberStudio ($it)" },
                            onFailure = { "Save failed: ${it.localizedMessage}" }
                        )
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("wave_save_ringtone_btn")
            ) {
                Icon(Icons.Rounded.RingVolume, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save as Phone Ringtone")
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
