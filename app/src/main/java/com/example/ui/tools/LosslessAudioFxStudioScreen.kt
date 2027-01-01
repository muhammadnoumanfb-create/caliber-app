package com.example.ui.tools

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tools.AudioFxMode
import com.example.tools.MediaLinkEngine
import com.example.tools.VideoToolsEngine
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.launch

@Composable
fun LosslessAudioFxStudioScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedMode by remember { mutableStateOf(AudioFxMode.LOSSLESS_COPY) }
    var strength by remember { mutableFloatStateOf(0.65f) }
    var isWorking by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            statusMsg = null
            isError = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = { picker.launch(arrayOf("video/*", "audio/*")) },
            enabled = !isWorking,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Icon(Icons.Rounded.AudioFile, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (selectedUri == null) "Pick Video or Audio File" else "Pick Another File")
        }

        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Lossless Extract & Audio Remover", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

                AudioFxMode.entries.forEach { mode ->
                    val selected = selectedMode == mode
                    Surface(
                        onClick = { selectedMode = mode },
                        shape = MaterialTheme.shapes.small,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mode.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(mode.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            RadioButton(selected = selected, onClick = { selectedMode = mode })
                        }
                    }
                }

                if (selectedMode == AudioFxMode.NOISE_REMOVER || selectedMode == AudioFxMode.MUSIC_REMOVER) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Reduction Strength: ${(strength * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(value = strength, onValueChange = { strength = it })
                }

                Text(
                    "Runs 100% offline using fast DSP filters — private & instant with zero cloud upload. Stereo recordings work best for Vocal/Music Remover.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = {
                        val uri = selectedUri ?: return@Button
                        isWorking = true
                        statusMsg = "Processing ${selectedMode.label}..."
                        isError = false
                        scope.launch {
                            val res = VideoToolsEngine.processAudioStudio(context, uri, selectedMode, strength)
                            isWorking = false
                            res.fold(
                                onSuccess = { (name, bytes) ->
                                    statusMsg = "Saved to Music/Caliber/$name (${MediaLinkEngine.formatBytes(bytes)})"
                                    Toast.makeText(context, "Saved to Music/Caliber!", Toast.LENGTH_LONG).show()
                                },
                                onFailure = { err ->
                                    isError = true
                                    statusMsg = err.localizedMessage ?: "Audio processing failed."
                                }
                            )
                        }
                    },
                    enabled = selectedUri != null && !isWorking,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    if (isWorking) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Processing Audio...")
                    } else {
                        Icon(Icons.Rounded.GraphicEq, null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Process & Save Audio")
                    }
                }
            }
        }

        statusMsg?.let { msg ->
            Text(
                msg,
                style = MaterialTheme.typography.labelMedium,
                color = if (isError) MaterialTheme.colorScheme.error else SuccessDark
            )
        }
    }
}
