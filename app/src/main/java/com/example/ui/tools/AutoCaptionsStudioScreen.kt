package com.example.ui.tools

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.tools.AutoCaptionsEngine
import com.example.tools.CaptionCue
import com.example.tools.CaptionStylePreset
import com.example.tools.VideoToolsEngine
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.launch

@Composable
fun AutoCaptionsStudioScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var durationSec by remember { mutableDoubleStateOf(10.0) }
    var selectedStyle by remember { mutableStateOf(CaptionStylePreset.HORMOZI) }
    var selectedLang by remember { mutableStateOf("en-US") }
    var scriptInput by remember { mutableStateOf("") }
    var cues by remember { mutableStateOf<List<CaptionCue>>(emptyList()) }
    var wordsPerLine by remember { mutableIntStateOf(4) }
    var bottomMargin by remember { mutableFloatStateOf(0.22f) }
    var isRendering by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    val languages = remember {
        listOf(
            "en-US" to "English",
            "ur-PK" to "Urdu",
            "hi-IN" to "Hindi",
            "ar-SA" to "Arabic",
            "es-ES" to "Spanish",
            "fr-FR" to "French",
            "tr-TR" to "Turkish"
        )
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            videoUri = uri
            durationSec = VideoToolsEngine.getVideoDurationSec(context, uri)
            statusMsg = "Video loaded (${"%.1f".format(durationSec)}s). Dictate, import .SRT, or paste script below!"
            isError = false
        }
    }

    val srtPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
                val parsed = AutoCaptionsEngine.parseSrt(text)
                if (parsed.isNotEmpty()) {
                    cues = parsed
                    statusMsg = "Imported ${parsed.size} timed caption lines from .SRT!"
                    isError = false
                } else {
                    isError = true
                    statusMsg = "Could not find valid .SRT timestamps in that file."
                }
            }.onFailure {
                isError = true
                statusMsg = it.localizedMessage ?: "Failed to read .SRT file."
            }
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull().orEmpty().trim()
            if (spoken.isNotBlank()) {
                scriptInput = if (scriptInput.isBlank()) spoken else "$scriptInput $spoken"
                cues = AutoCaptionsEngine.autoSplitScript(scriptInput, durationSec, wordsPerLine)
                statusMsg = "Transcribed & timed ${cues.size} caption chunks!"
                isError = false
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
            enabled = !isRendering,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Icon(Icons.Rounded.VideoFile, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (videoUri == null) "Pick Video for Auto Captions" else "Change Video (${"%.1f".format(durationSec)}s)")
        }

        // Live CapCut Style Preview Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF14171A),
            modifier = Modifier.fillMaxWidth().height(110.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(12.dp)) {
                val sample = cues.firstOrNull()?.text ?: "YOUR VIRAL CAPTION"
                val shown = if (selectedStyle.uppercase) sample.uppercase() else sample
                Box(
                    modifier = Modifier
                        .background(
                            color = selectedStyle.bgColor?.let { Color(it) } ?: Color.Transparent,
                            shape = RoundedCornerShape((selectedStyle.cornerRadius / 2f).dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = shown,
                        color = Color(selectedStyle.textColor),
                        fontWeight = if (selectedStyle.bold) FontWeight.ExtraBold else FontWeight.Medium,
                        fontFamily = if (selectedStyle.monospace) FontFamily.Monospace else FontFamily.Default,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                }
            }
        }

        // 12 CapCut Style Presets
        Text("12 CapCut-Style Presets", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CaptionStylePreset.entries.forEach { preset ->
                FilterChip(
                    selected = selectedStyle == preset,
                    onClick = { selectedStyle = preset },
                    label = { Text(preset.label, maxLines = 1, softWrap = false) }
                )
            }
        }

        // Language picker for Mic Dictate
        Text("Speech Language", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            languages.forEach { (code, name) ->
                FilterChip(
                    selected = selectedLang == code,
                    onClick = { selectedLang = code },
                    label = { Text(name, maxLines = 1, softWrap = false) }
                )
            }
        }

        // Input buttons: Mic Dictate + Import .SRT
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, selectedLang)
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your video captions...")
                    }
                    runCatching { speechLauncher.launch(intent) }.onFailure {
                        Toast.makeText(context, "Speech recognition not available on this device.", Toast.LENGTH_LONG).show()
                    }
                },
                modifier = Modifier.weight(1f).height(46.dp)
            ) {
                Icon(Icons.Rounded.Mic, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Mic Dictate", maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = { srtPicker.launch(arrayOf("*/*")) },
                modifier = Modifier.weight(1f).height(46.dp)
            ) {
                Icon(Icons.Rounded.Description, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Import .SRT", maxLines = 1, softWrap = false)
            }
        }

        OutlinedTextField(
            value = scriptInput,
            onValueChange = { scriptInput = it },
            label = { Text("Paste script/lyrics (English, Urdu, Hindi, Arabic...)") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Words/caption: $wordsPerLine", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(2, 3, 4, 6).forEach { w ->
                    FilterChip(
                        selected = wordsPerLine == w,
                        onClick = { wordsPerLine = w },
                        label = { Text("$w") }
                    )
                }
            }
        }

        OutlinedButton(
            onClick = {
                if (scriptInput.isBlank()) {
                    Toast.makeText(context, "Dictate or paste text first.", Toast.LENGTH_SHORT).show()
                    return@OutlinedButton
                }
                cues = AutoCaptionsEngine.autoSplitScript(scriptInput, durationSec, wordsPerLine)
                statusMsg = "Generated ${cues.size} timed captions across ${"%.1f".format(durationSec)}s!"
                isError = false
            },
            modifier = Modifier.fillMaxWidth().height(44.dp)
        ) {
            Icon(Icons.Rounded.AutoFixHigh, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Auto-Time Script to Video")
        }

        Text("Vertical Position (${(bottomMargin * 100).toInt()}% from bottom)", style = MaterialTheme.typography.labelSmall)
        Slider(value = bottomMargin, onValueChange = { bottomMargin = it }, valueRange = 0.08f..0.75f)

        if (cues.isNotEmpty()) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Timed Lines (${cues.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    cues.take(8).forEach { cue ->
                        Text(
                            "[${"%.1f".format(cue.startSec)}s → ${"%.1f".format(cue.endSec)}s]  ${cue.text}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (cues.size > 8) {
                        Text("...and ${cues.size - 8} more lines", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        Button(
            onClick = {
                val uri = videoUri ?: return@Button
                if (cues.isEmpty()) {
                    Toast.makeText(context, "Add captions first (Mic, .SRT, or Auto-Time).", Toast.LENGTH_SHORT).show()
                    return@Button
                }
                isRendering = true
                statusMsg = "Burning styled captions into MP4 (supports Urdu/Arabic RTL!)..."
                isError = false
                scope.launch {
                    val res = AutoCaptionsEngine.burnCaptionsIntoVideo(context, uri, cues, selectedStyle, bottomMargin)
                    isRendering = false
                    res.fold(
                        onSuccess = { name ->
                            statusMsg = "Saved $name to Movies/Caliber + .SRT to Download/Caliber!"
                            Toast.makeText(context, "Captioned video saved!", Toast.LENGTH_LONG).show()
                        },
                        onFailure = { err ->
                            isError = true
                            statusMsg = err.localizedMessage ?: "Caption burn-in failed."
                        }
                    )
                }
            },
            enabled = videoUri != null && cues.isNotEmpty() && !isRendering,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            if (isRendering) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(8.dp))
                Text("Rendering Captions...")
            } else {
                Icon(Icons.Rounded.ClosedCaption, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Burn Captions into Video + .SRT")
            }
        }

        statusMsg?.let { msg ->
            Text(msg, style = MaterialTheme.typography.labelMedium, color = if (isError) MaterialTheme.colorScheme.error else SuccessDark)
        }
    }
}
