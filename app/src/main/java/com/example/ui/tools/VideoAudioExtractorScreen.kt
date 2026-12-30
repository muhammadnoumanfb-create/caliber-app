package com.example.ui.tools

import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun VideoAudioExtractorScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mediaInfo by remember { mutableStateOf<LocalMediaInfo?>(null) }
    var trimStart by remember { mutableFloatStateOf(0f) }
    var trimEnd by remember { mutableFloatStateOf(30f) }
    var isDetecting by remember { mutableStateOf(false) }
    var isExtracting by remember { mutableStateOf(false) }
    var extractProgress by remember { mutableFloatStateOf(0f) }
    var extracted by remember { mutableStateOf<ExtractedAudioResult?>(null) }
    var savedRingtoneUri by remember { mutableStateOf<Uri?>(null) }
    var needsWriteSettings by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopPlayback() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        isPlaying = false
    }

    DisposableEffect(Unit) {
        onDispose { stopPlayback() }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        stopPlayback()
        extracted = null
        savedRingtoneUri = null
        needsWriteSettings = false
        statusMsg = "Reading video metadata..."
        isError = false
        scope.launch {
            val res = LocalVideoAudioExtractor.inspectLocalMedia(context, uri)
            res.fold(
                onSuccess = { info ->
                    mediaInfo = info
                    trimStart = 0f
                    trimEnd = min(30f, info.durationSec.coerceAtLeast(1f))
                    statusMsg = "Loaded ${info.title}"
                    isError = false
                },
                onFailure = {
                    mediaInfo = null
                    isError = true
                    statusMsg = it.localizedMessage ?: "Could not inspect selected video."
                }
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Pick Local Video (Zero-permission Android Photo/Video Picker)
        Button(
            onClick = {
                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            },
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("extractor_pick_video_btn")
        ) {
            Icon(Icons.Rounded.VideoFile, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (mediaInfo == null) "Pick Video from Phone" else "Choose Different Video")
        }

        val info = mediaInfo
        if (info == null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        "Extract clean audio from any local video offline — smart 30s ringtone detector, lossless trim & one-tap RingtoneManager setup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            // Video Metadata Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 92.dp, height = 68.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1A1816)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (info.thumbnail != null) {
                            Image(
                                bitmap = info.thumbnail.asImageBitmap(),
                                contentDescription = info.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Rounded.Movie, contentDescription = null, tint = Color.White)
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(info.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "Duration: ${LocalVideoAudioExtractor.formatSec(info.durationSec)}" +
                                if (info.width > 0 && info.height > 0) " · ${info.width}×${info.height}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            (info.audioMime?.substringAfter("/")?.uppercase() ?: "No audio") +
                                if (info.sampleRate > 0) " · ${info.sampleRate / 1000} kHz" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Smart Trim Controls
            val maxDur = info.durationSec.coerceAtLeast(1f)
            SectionTitle(
                "Trim Clip (${LocalVideoAudioExtractor.formatSec(trimStart)} → ${LocalVideoAudioExtractor.formatSec(trimEnd)})"
            )
            RangeSlider(
                value = trimStart.coerceIn(0f, maxDur)..trimEnd.coerceIn(0f, maxDur),
                onValueChange = { range ->
                    trimStart = range.start.coerceIn(0f, maxDur - 0.5f)
                    trimEnd = range.endInclusive.coerceAtLeast(trimStart + 0.5f).coerceAtMost(maxDur)
                },
                valueRange = 0f..maxDur,
                modifier = Modifier.fillMaxWidth().testTag("extractor_trim_slider")
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        if (isDetecting) return@FilledTonalButton
                        isDetecting = true
                        statusMsg = "Scanning audio energy for best 30s hook..."
                        isError = false
                        scope.launch {
                            val (s, e) = LocalVideoAudioExtractor.smartDetectBestClip(context, info.uri, info.durationSec, 30f)
                            trimStart = s
                            trimEnd = e
                            isDetecting = false
                            statusMsg = "Smart picked ${LocalVideoAudioExtractor.formatSec(s)} – ${LocalVideoAudioExtractor.formatSec(e)}!"
                        }
                    },
                    enabled = !isDetecting && info.durationSec > 1f,
                    modifier = Modifier.height(48.dp).testTag("extractor_auto_best_btn")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isDetecting) "Scanning..." else "Auto Best 30s")
                }
                listOf("15s" to 15f, "30s" to 30f, "45s" to 45f, "Full" to maxDur).forEach { (label, len) ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            trimEnd = if (label == "Full") {
                                trimStart = 0f
                                maxDur
                            } else {
                                (trimStart + len).coerceAtMost(maxDur)
                            }
                        },
                        label = { Text(label) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }

            // Extract Button
            Button(
                onClick = {
                    if (isExtracting) return@Button
                    stopPlayback()
                    isExtracting = true
                    isError = false
                    extractProgress = 0f
                    statusMsg = "Extracting audio track..."
                    scope.launch {
                        val res = LocalVideoAudioExtractor.extractAndTrimAudio(
                            context = context,
                            uri = info.uri,
                            startSec = trimStart,
                            endSec = trimEnd,
                            onProgress = { extractProgress = it }
                        )
                        isExtracting = false
                        res.fold(
                            onSuccess = { out ->
                                extracted = out
                                savedRingtoneUri = null
                                val mode = if (out.usedLosslessMux) "Lossless M4A" else "HD WAV"
                                statusMsg = "Extracted ${LocalVideoAudioExtractor.formatSec(out.durationSec)} ($mode)!"
                            },
                            onFailure = {
                                isError = true
                                statusMsg = it.localizedMessage ?: "Audio extraction failed."
                            }
                        )
                    }
                },
                enabled = !isExtracting && info.audioMime != null,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("extractor_run_btn")
            ) {
                Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isExtracting) "Extracting ${(extractProgress * 100).roundToInt()}%" else "Extract & Trim Audio")
            }

            if (isExtracting) {
                LinearProgressIndicator(
                    progress = { extractProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().testTag("extractor_progress")
                )
            }
        }

        // Extracted Audio Preview, Save & RingtoneManager Actions
        val out = extracted
        if (out != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, SuccessDark.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (out.usedLosslessMux) "Lossless M4A Ready" else "HD WAV Ready",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SuccessDark
                            )
                            Text(
                                "${LocalVideoAudioExtractor.formatSec(out.durationSec)} · ${MediaLinkEngine.formatBytes(out.file.length())}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalIconButton(
                            onClick = {
                                if (isPlaying) {
                                    stopPlayback()
                                } else {
                                    val started = runCatching {
                                        MediaPlayer().apply {
                                            setDataSource(out.file.absolutePath)
                                            setOnCompletionListener { stopPlayback() }
                                            prepare()
                                            start()
                                        }
                                    }
                                    started.fold(
                                        onSuccess = { mediaPlayer = it; isPlaying = true },
                                        onFailure = { isError = true; statusMsg = "Preview failed: ${it.localizedMessage}" }
                                    )
                                }
                            },
                            modifier = Modifier.size(48.dp).testTag("extractor_play_btn")
                        ) {
                            Icon(if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, contentDescription = if (isPlaying) "Stop preview" else "Play preview")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val res = LocalVideoAudioExtractor.saveExtractedToMediaStore(
                                        context, out, mediaInfo?.title ?: "caliber_audio", asRingtone = false
                                    )
                                    isError = res.isFailure
                                    statusMsg = res.fold(
                                        onSuccess = { "Saved to Music/CaliberStudio!" },
                                        onFailure = { it.localizedMessage ?: "Save failed." }
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("extractor_save_music_btn")
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save Audio")
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val res = LocalVideoAudioExtractor.saveExtractedToMediaStore(
                                        context, out, mediaInfo?.title ?: "caliber_ringtone", asRingtone = true
                                    )
                                    res.fold(
                                        onSuccess = { uri ->
                                            savedRingtoneUri = uri
                                            isError = false
                                            statusMsg = "Saved to Ringtones/CaliberStudio!"
                                        },
                                        onFailure = {
                                            isError = true
                                            statusMsg = it.localizedMessage ?: "Ringtone save failed."
                                        }
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("extractor_save_ringtone_btn")
                        ) {
                            Icon(Icons.Rounded.LibraryMusic, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("To Ringtones")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val targetUri = savedRingtoneUri ?: LocalVideoAudioExtractor.saveExtractedToMediaStore(
                                        context, out, mediaInfo?.title ?: "caliber_ringtone", asRingtone = true
                                    ).getOrElse {
                                        isError = true
                                        statusMsg = it.localizedMessage ?: "Could not save ringtone."
                                        return@launch
                                    }
                                    savedRingtoneUri = targetUri
                                    when (val setRes = LocalVideoAudioExtractor.trySetAsRingtone(context, targetUri)) {
                                        is RingtoneSetResult.Applied -> {
                                            needsWriteSettings = false
                                            isError = false
                                            statusMsg = setRes.message
                                        }
                                        RingtoneSetResult.NeedsWriteSettingsPermission -> {
                                            needsWriteSettings = true
                                            isError = false
                                            statusMsg = "Allow 'Modify system settings' once, or open the Ringtone Picker below."
                                        }
                                        is RingtoneSetResult.Failed -> {
                                            isError = true
                                            statusMsg = setRes.reason
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("extractor_set_ringtone_btn")
                        ) {
                            Icon(Icons.Rounded.RingVolume, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Set Ringtone")
                        }
                        OutlinedIconButton(
                            onClick = {
                                val res = LocalVideoAudioExtractor.shareExtractedAudio(context, out)
                                if (res.isFailure) {
                                    isError = true
                                    statusMsg = res.exceptionOrNull()?.localizedMessage ?: "Share failed."
                                }
                            },
                            modifier = Modifier.size(48.dp).testTag("extractor_share_btn")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share audio", modifier = Modifier.size(18.dp))
                        }
                    }

                    if (needsWriteSettings) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            FilledTonalButton(
                                onClick = { LocalVideoAudioExtractor.openWriteSettingsScreen(context) },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text("Allow Settings Access") }
                            OutlinedButton(
                                onClick = { LocalVideoAudioExtractor.openSystemRingtonePicker(context, savedRingtoneUri) },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text("Open Picker") }
                        }
                    }
                }
            }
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
