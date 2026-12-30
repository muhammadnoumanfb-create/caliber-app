package com.example.ui.tools

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.core.content.ContextCompat
import com.example.tools.AudioDspEngine
import com.example.tools.AudioEditParams
import com.example.tools.AudioTrackData
import com.example.tools.MusicAndStudioEngines
import com.example.ui.components.*
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.roundToInt

// Shared helper to auto-stop UI playback badge after track duration
@Composable
internal fun AudioExportButtonsRow(
    wavPrefix: String,
    isBusy: Boolean,
    onProduceWav: suspend () -> ByteArray?,
    onStatus: (String, Boolean) -> Unit,
    showRingtone: Boolean = true,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    scope.launch {
                        val wav = onProduceWav() ?: return@launch
                        val res = withContext(Dispatchers.IO) {
                            AudioDspEngine.saveWavToMediaStore(context, wav, wavPrefix, asRingtone = false)
                        }
                        res.fold(
                            onSuccess = { onStatus("Downloaded to Music/CaliberStudio ($it)", false) },
                            onFailure = { onStatus("Download failed: ${it.localizedMessage}", true) }
                        )
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.weight(1f).height(48.dp).testTag("audio_download_music_btn")
            ) {
                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Download WAV")
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val wav = onProduceWav() ?: return@launch
                        val res = withContext(Dispatchers.IO) {
                            AudioDspEngine.shareWavAudio(context, wav, wavPrefix)
                        }
                        if (res.isFailure) onStatus("Share failed: ${res.exceptionOrNull()?.localizedMessage}", true)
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
        if (showRingtone) {
            FilledTonalButton(
                onClick = {
                    scope.launch {
                        val wav = onProduceWav() ?: return@launch
                        val res = withContext(Dispatchers.IO) {
                            AudioDspEngine.saveWavToMediaStore(context, wav, "${wavPrefix}_ringtone", asRingtone = true)
                        }
                        res.fold(
                            onSuccess = { onStatus("Saved to Ringtones/CaliberStudio ($it)", false) },
                            onFailure = { onStatus("Save failed: ${it.localizedMessage}", true) }
                        )
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.RingVolume, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save as Phone Ringtone")
            }
        }
    }
}

// === 1. BEAT & LO-FI MUSIC GENERATOR ===
@Composable
fun BeatMakerScreen() {
    val scope = rememberCoroutineScope()
    var genreIdx by remember { mutableIntStateOf(0) }
    val genre = MusicAndStudioEngines.BeatGenre.entries[genreIdx]
    var bpm by remember { mutableFloatStateOf(genre.defaultBpm.toFloat()) }
    var barsIdx by remember { mutableIntStateOf(1) }
    val barOptions = listOf(4, 8, 16)
    val bars = barOptions[barsIdx]
    var seed by remember { mutableLongStateOf(1L) }

    var track by remember { mutableStateOf<AudioTrackData?>(null) }
    var peaks by remember { mutableStateOf(FloatArray(0)) }
    var isBusy by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var activeTrack by remember { mutableStateOf<AudioTrack?>(null) }

    fun stopPlay() {
        runCatching { activeTrack?.pause(); activeTrack?.stop(); activeTrack?.release() }
        activeTrack = null
        isPlaying = false
    }

    DisposableEffect(Unit) { onDispose { stopPlay() } }

    fun generate(newSeed: Long = seed) {
        stopPlay()
        seed = newSeed
        isBusy = true
        scope.launch {
            val t = withContext(Dispatchers.Default) {
                MusicAndStudioEngines.generateBeatTrack(genre, bpm.roundToInt(), bars, newSeed)
            }
            val p = withContext(Dispatchers.Default) { AudioDspEngine.computeWaveformPeaks(t.samples, 72) }
            track = t
            peaks = p
            isBusy = false
            isError = false
            statusMsg = "Generated ${genre.label} (${bpm.roundToInt()} BPM, ${AudioDspEngine.formatSec(t.durationSec)})"
        }
    }

    LaunchedEffect(Unit) { generate(1L) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("Select Music Style")
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MusicAndStudioEngines.BeatGenre.entries.forEachIndexed { idx, item ->
                FilterChip(
                    selected = genreIdx == idx,
                    onClick = {
                        genreIdx = idx
                        bpm = item.defaultBpm.toFloat()
                        generate(seed + 1)
                    },
                    label = { Text(item.label) },
                    modifier = Modifier.height(48.dp)
                )
            }
        }
        Text(genre.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (track != null) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WaveformVisualizer(
                        peaks = peaks,
                        durationSec = track!!.durationSec,
                        startSec = 0f,
                        endSec = track!!.durationSec,
                        accentColor = MaterialTheme.colorScheme.primary,
                        mutedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                if (isPlaying) stopPlay()
                                else {
                                    val t = track ?: return@Button
                                    isBusy = true
                                    scope.launch {
                                        val mix = withContext(Dispatchers.Default) {
                                            AudioDspEngine.processAudio(
                                                t,
                                                AudioEditParams(0f, t.durationSec, reverbWet = if (genre == MusicAndStudioEngines.BeatGenre.AMBIENT) 0.35f else 0.14f, fadeInSec = 0.1f, fadeOutSec = 0.5f, normalize = true)
                                            )
                                        }
                                        val at = withContext(Dispatchers.Default) { AudioDspEngine.buildPlaybackTrack(mix) }
                                        isBusy = false
                                        stopPlay()
                                        activeTrack = at
                                        isPlaying = true
                                        at.play()
                                        delay((mix.durationSec * 1000).toLong() + 120L)
                                        if (activeTrack === at) stopPlay()
                                    }
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("beat_play_btn")
                        ) {
                            Icon(if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isPlaying) "Stop" else "Play Beat")
                        }
                        FilledTonalButton(
                            onClick = { generate(seed + 1) },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Regenerate")
                        }
                    }
                    FilledTonalButton(
                        onClick = {
                            val nextIdx = (genreIdx + 1) % MusicAndStudioEngines.BeatGenre.entries.size
                            val nextGenre = MusicAndStudioEngines.BeatGenre.entries[nextIdx]
                            genreIdx = nextIdx
                            bpm = nextGenre.defaultBpm.toFloat()
                            barsIdx = 1
                            generate(seed + 7)
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("beat_auto_mix_btn")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Auto Mix (Fresh Beat & Tempo)")
                    }
                }
            }
        }

        Text("Tempo: ${bpm.roundToInt()} BPM", style = MaterialTheme.typography.labelMedium)
        Slider(value = bpm, onValueChange = { bpm = it }, valueRange = 65f..165f)

        SectionTitle("Loop Length")
        SelectablePillRow(
            options = barOptions.map { "$it Bars" },
            selectedIndex = barsIdx,
            onSelected = { barsIdx = it; generate(seed) }
        )

        AudioExportButtonsRow(
            wavPrefix = track?.title ?: "caliber_beat",
            isBusy = isBusy || track == null,
            onProduceWav = {
                val t = track ?: return@AudioExportButtonsRow null
                withContext(Dispatchers.Default) {
                    val mix = AudioDspEngine.processAudio(
                        t,
                        AudioEditParams(0f, t.durationSec, reverbWet = if (genre == MusicAndStudioEngines.BeatGenre.AMBIENT) 0.35f else 0.14f, fadeInSec = 0.1f, fadeOutSec = 0.5f, normalize = true)
                    )
                    AudioDspEngine.encodeStereoWavBytes(mix.left, mix.right, mix.sampleRate)
                }
            },
            onStatus = { msg, err -> statusMsg = msg; isError = err },
            showRingtone = true
        )

        if (statusMsg != null) {
            Text(statusMsg!!, style = MaterialTheme.typography.labelSmall, color = if (isError) MaterialTheme.colorScheme.error else SuccessDark)
        }
    }
}

// === 2. VOICE STUDIO & FX (Mic Recorder + Voice Effects + WAV Download!) ===
@SuppressLint("MissingPermission")
@Composable
fun VoiceMemoStudioScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var hasMicPerm by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var isRecording by remember { mutableStateOf(false) }
    val stopRecFlag = remember { AtomicBoolean(false) }
    var micLevel by remember { mutableFloatStateOf(0f) }
    var recorded by remember { mutableStateOf<AudioTrackData?>(null) }
    var peaks by remember { mutableStateOf(FloatArray(0)) }
    var fxIdx by remember { mutableIntStateOf(0) }
    val fx = MusicAndStudioEngines.VoiceEffect.entries[fxIdx]
    var isPlaying by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var activeTrack by remember { mutableStateOf<AudioTrack?>(null) }

    fun stopPlay() {
        runCatching { activeTrack?.pause(); activeTrack?.stop(); activeTrack?.release() }
        activeTrack = null
        isPlaying = false
    }

    DisposableEffect(Unit) {
        onDispose {
            stopRecFlag.set(true)
            stopPlay()
        }
    }

    fun startRecording() {
        stopPlay()
        stopRecFlag.set(false)
        isRecording = true
        statusMsg = "Recording... tap Stop when finished (max 30s)."
        isError = false
        scope.launch(Dispatchers.IO) {
            val sr = 22050
            val minBuf = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(2048)
            val recorder = runCatching {
                AudioRecord(MediaRecorder.AudioSource.MIC, sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2)
            }.getOrNull()
            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                withContext(Dispatchers.Main) {
                    isRecording = false
                    isError = true
                    statusMsg = "Microphone unavailable on this device."
                }
                return@launch
            }
            val collected = ArrayList<Float>(sr * 10)
            val buf = ShortArray(1024)
            try {
                recorder.startRecording()
                val maxSamples = sr * 30
                while (!stopRecFlag.get() && collected.size < maxSamples) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        var peak = 0f
                        for (i in 0 until read) {
                            val s = buf[i] / 32768f
                            collected.add(s)
                            if (abs(s) > peak) peak = abs(s)
                        }
                        micLevel = peak.coerceIn(0f, 1f)
                    }
                }
            } finally {
                runCatching { recorder.stop(); recorder.release() }
            }
            val arr = FloatArray(collected.size) { collected[it] }
            val data = AudioTrackData("Voice_${System.currentTimeMillis() % 10000}", sr, arr)
            val p = AudioDspEngine.computeWaveformPeaks(arr, 72)
            withContext(Dispatchers.Main) {
                isRecording = false
                micLevel = 0f
                if (arr.size > sr / 3) {
                    recorded = data
                    peaks = p
                    statusMsg = "Recorded ${AudioDspEngine.formatSec(data.durationSec)}! Pick an effect and play or download."
                } else {
                    isError = true
                    statusMsg = "Recording too short — hold and speak for at least 1 second."
                }
            }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMicPerm = granted
        if (granted) startRecording()
        else {
            isError = true
            statusMsg = "Microphone permission is needed to record voice clips."
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (isRecording) "Recording Live..." else "Offline Voice Recorder & FX",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (isRecording) {
                    LinearProgressIndicator(progress = { micLevel }, modifier = Modifier.fillMaxWidth().height(8.dp))
                }
                Button(
                    onClick = {
                        if (isRecording) stopRecFlag.set(true)
                        else if (hasMicPerm) startRecording()
                        else permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    colors = if (isRecording) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else ButtonDefaults.buttonColors(),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("voice_record_btn")
                ) {
                    Icon(if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isRecording) "Stop Recording" else if (recorded == null) "Record Voice" else "Record Again")
                }
            }
        }

        if (recorded != null) {
            WaveformVisualizer(
                peaks = peaks,
                durationSec = recorded!!.durationSec,
                startSec = 0f,
                endSec = recorded!!.durationSec,
                accentColor = MaterialTheme.colorScheme.primary,
                mutedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
            )
            SectionTitle("Voice Effect")
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MusicAndStudioEngines.VoiceEffect.entries.forEachIndexed { idx, effect ->
                    FilterChip(
                        selected = fxIdx == idx,
                        onClick = { fxIdx = idx; stopPlay() },
                        label = { Text(effect.label) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }
            Button(
                onClick = {
                    if (isPlaying) stopPlay()
                    else {
                        val rec = recorded ?: return@Button
                        isBusy = true
                        scope.launch {
                            val mix = withContext(Dispatchers.Default) {
                                AudioDspEngine.processAudio(
                                    rec,
                                    AudioEditParams(0f, rec.durationSec, fx.speed, fx.bassDb, fx.trebleDb, fx.reverb, fx.delay, fadeInSec = 0.05f, fadeOutSec = 0.15f, normalize = true)
                                )
                            }
                            val at = withContext(Dispatchers.Default) { AudioDspEngine.buildPlaybackTrack(mix) }
                            isBusy = false
                            stopPlay()
                            activeTrack = at
                            isPlaying = true
                            at.play()
                            delay((mix.durationSec * 1000).toLong() + 120L)
                            if (activeTrack === at) stopPlay()
                        }
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isPlaying) "Stop" else "Preview (${fx.label})")
            }

            AudioExportButtonsRow(
                wavPrefix = "voice_${fx.name.lowercase()}",
                isBusy = isBusy,
                onProduceWav = {
                    val rec = recorded ?: return@AudioExportButtonsRow null
                    withContext(Dispatchers.Default) {
                        val mix = AudioDspEngine.processAudio(
                            rec,
                            AudioEditParams(0f, rec.durationSec, fx.speed, fx.bassDb, fx.trebleDb, fx.reverb, fx.delay, fadeInSec = 0.05f, fadeOutSec = 0.15f, normalize = true)
                        )
                        AudioDspEngine.encodeStereoWavBytes(mix.left, mix.right, mix.sampleRate)
                    }
                },
                onStatus = { msg, err -> statusMsg = msg; isError = err },
                showRingtone = true
            )
        }

        if (statusMsg != null) {
            Text(statusMsg!!, style = MaterialTheme.typography.labelSmall, color = if (isError) MaterialTheme.colorScheme.error else SuccessDark)
        }
    }
}

// === 3. SPEAKER CLEANER & FREQUENCY TONE LAB ===
@Composable
fun ToneFrequencyLabScreen() {
    val scope = rememberCoroutineScope()
    var freqHz by remember { mutableFloatStateOf(165f) }
    var waveIdx by remember { mutableIntStateOf(0) }
    val wave = MusicAndStudioEngines.WaveType.entries[waveIdx]
    var isPlaying by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var activeTrack by remember { mutableStateOf<AudioTrack?>(null) }

    val presets = listOf(
        Triple("Speaker Cleaner", 165f, MusicAndStudioEngines.WaveType.SINE),
        Triple("432 Hz Warm", 432f, MusicAndStudioEngines.WaveType.SINE),
        Triple("440 Hz A4 Tune", 440f, MusicAndStudioEngines.WaveType.TRIANGLE),
        Triple("528 Hz Calm", 528f, MusicAndStudioEngines.WaveType.SINE),
        Triple("Pink Rain", 440f, MusicAndStudioEngines.WaveType.PINK_NOISE),
        Triple("Brown Sleep", 440f, MusicAndStudioEngines.WaveType.BROWN_NOISE),
    )

    fun stopPlay() {
        runCatching { activeTrack?.pause(); activeTrack?.stop(); activeTrack?.release() }
        activeTrack = null
        isPlaying = false
    }

    DisposableEffect(Unit) { onDispose { stopPlay() } }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("Quick Presets")
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { (label, f, w) ->
                FilterChip(
                    selected = (wave == w && (w == MusicAndStudioEngines.WaveType.PINK_NOISE || w == MusicAndStudioEngines.WaveType.BROWN_NOISE || abs(freqHz - f) < 1f)),
                    onClick = {
                        stopPlay()
                        freqHz = f
                        waveIdx = MusicAndStudioEngines.WaveType.entries.indexOf(w)
                    },
                    label = { Text(label) },
                    modifier = Modifier.height(48.dp)
                )
            }
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (wave == MusicAndStudioEngines.WaveType.PINK_NOISE || wave == MusicAndStudioEngines.WaveType.BROWN_NOISE) wave.label
                    else "${freqHz.roundToInt()} Hz · ${wave.label} Wave",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (wave != MusicAndStudioEngines.WaveType.PINK_NOISE && wave != MusicAndStudioEngines.WaveType.BROWN_NOISE) {
                    Slider(value = freqHz, onValueChange = { freqHz = it; stopPlay() }, valueRange = 40f..2000f)
                }
                SelectablePillRow(
                    options = MusicAndStudioEngines.WaveType.entries.map { it.label },
                    selectedIndex = waveIdx,
                    onSelected = { waveIdx = it; stopPlay() }
                )
                Button(
                    onClick = {
                        if (isPlaying) stopPlay()
                        else {
                            isBusy = true
                            scope.launch {
                                val t = withContext(Dispatchers.Default) {
                                    MusicAndStudioEngines.generateToneTrack(freqHz, wave, durationSec = 8f)
                                }
                                val mix = withContext(Dispatchers.Default) {
                                    AudioDspEngine.processAudio(t, AudioEditParams(0f, t.durationSec, normalize = false))
                                }
                                val at = withContext(Dispatchers.Default) { AudioDspEngine.buildPlaybackTrack(mix) }
                                isBusy = false
                                stopPlay()
                                activeTrack = at
                                isPlaying = true
                                at.play()
                                statusMsg = "Playing 8s tone..."
                                delay(8150L)
                                if (activeTrack === at) stopPlay()
                            }
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("tone_play_btn")
                ) {
                    Icon(if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.VolumeUp, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (isPlaying) "Stop Tone" else "Play 8s Tone")
                }
            }
        }

        AudioExportButtonsRow(
            wavPrefix = "tone_${if (wave == MusicAndStudioEngines.WaveType.PINK_NOISE || wave == MusicAndStudioEngines.WaveType.BROWN_NOISE) wave.name.lowercase() else "${freqHz.roundToInt()}hz"}",
            isBusy = isBusy,
            onProduceWav = {
                withContext(Dispatchers.Default) {
                    val t = MusicAndStudioEngines.generateToneTrack(freqHz, wave, durationSec = 10f)
                    val mix = AudioDspEngine.processAudio(t, AudioEditParams(0f, t.durationSec, normalize = false))
                    AudioDspEngine.encodeStereoWavBytes(mix.left, mix.right, mix.sampleRate)
                }
            },
            onStatus = { msg, err -> statusMsg = msg; isError = err },
            showRingtone = true
        )

        if (statusMsg != null) {
            Text(statusMsg!!, style = MaterialTheme.typography.labelSmall, color = if (isError) MaterialTheme.colorScheme.error else SuccessDark)
        }
    }
}
