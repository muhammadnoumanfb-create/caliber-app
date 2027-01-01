package com.example.ui.tools

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import com.example.tools.VideoLoopMode
import com.example.tools.VideoToolsEngine
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.launch

@Composable
fun VideoSpeedLoopLabScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var mode by remember { mutableStateOf(VideoLoopMode.BOOMERANG) }
    var isWorking by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            statusMsg = null
            isError = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            },
            enabled = !isWorking,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Icon(Icons.Rounded.VideoLibrary, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (selectedUri == null) "Pick Video Clip" else "Pick Another Clip")
        }

        if (selectedUri != null) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose Effect", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    VideoLoopMode.entries.forEach { m ->
                        val selected = mode == m
                        Surface(
                            onClick = { mode = m },
                            shape = MaterialTheme.shapes.small,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(m.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                RadioButton(selected = selected, onClick = { mode = m })
                            }
                        }
                    }

                    if (mode == VideoLoopMode.BOOMERANG) {
                        Text(
                            "Tip: Boomerang uses up to the first 10 seconds so it renders quickly and stays smooth.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Button(
                        onClick = {
                            val uri = selectedUri ?: return@Button
                            isWorking = true
                            statusMsg = "Rendering ${mode.label} offline..."
                            isError = false
                            scope.launch {
                                val res = VideoToolsEngine.processVideoSpeedLoop(context, uri, mode)
                                isWorking = false
                                res.fold(
                                    onSuccess = { (name, _) ->
                                        statusMsg = "Saved to Movies/Caliber/$name"
                                        Toast.makeText(context, "${mode.label} saved!", Toast.LENGTH_LONG).show()
                                    },
                                    onFailure = { err ->
                                        isError = true
                                        statusMsg = err.localizedMessage ?: "Export failed."
                                    }
                                )
                            }
                        },
                        enabled = !isWorking,
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        if (isWorking) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Rendering...")
                        } else {
                            Icon(Icons.Rounded.SlowMotionVideo, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Render & Save to Gallery")
                        }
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
