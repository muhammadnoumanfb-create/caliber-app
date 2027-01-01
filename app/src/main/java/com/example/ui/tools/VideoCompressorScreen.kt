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
import com.example.tools.MediaLinkEngine
import com.example.tools.VideoCompressionResult
import com.example.tools.VideoToolsEngine
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.launch

@Composable
fun VideoCompressorScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var targetMb by remember { mutableIntStateOf(15) }
    var customMbText by remember { mutableStateOf("15") }
    var scaleWidth by remember { mutableIntStateOf(1280) }
    var isWorking by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var lastResult by remember { mutableStateOf<VideoCompressionResult?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            lastResult = null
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
            Icon(Icons.Rounded.VideoFile, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (selectedUri == null) "Pick Video to Compress" else "Pick Another Video")
        }

        if (selectedUri != null) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Target File Size (MB)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(5, 10, 15, 25, 50).forEach { mb ->
                            FilterChip(
                                selected = targetMb == mb,
                                onClick = {
                                    targetMb = mb
                                    customMbText = mb.toString()
                                },
                                label = { Text("${mb}MB", maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customMbText,
                        onValueChange = { raw ->
                            customMbText = raw.filter { it.isDigit() }.take(3)
                            customMbText.toIntOrNull()?.coerceIn(1, 500)?.let { targetMb = it }
                        },
                        label = { Text("Custom target MB (e.g. 16 for WhatsApp)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Max Resolution", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(720 to "720p Small", 1280 to "HD", 0 to "Original").forEach { (w, lbl) ->
                            FilterChip(
                                selected = scaleWidth == w,
                                onClick = { scaleWidth = w },
                                label = { Text(lbl, maxLines = 1, softWrap = false) }
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val uri = selectedUri ?: return@Button
                            isWorking = true
                            statusMsg = "Compressing offline with FFmpeg..."
                            isError = false
                            scope.launch {
                                val res = VideoToolsEngine.compressVideoToTargetSize(context, uri, targetMb, scaleWidth)
                                isWorking = false
                                res.fold(
                                    onSuccess = { r ->
                                        lastResult = r
                                        val pct = if (r.originalBytes > 0) {
                                            ((1.0 - r.compressedBytes.toDouble() / r.originalBytes) * 100).toInt()
                                        } else 0
                                        statusMsg = "Saved to Movies/Caliber (${pct}% smaller!)"
                                        Toast.makeText(context, "Compressed video saved!", Toast.LENGTH_LONG).show()
                                    },
                                    onFailure = { err ->
                                        isError = true
                                        statusMsg = err.localizedMessage ?: "Compression failed."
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
                            Text("Compressing...")
                        } else {
                            Icon(Icons.Rounded.Compress, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Compress to ~${targetMb} MB")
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

        lastResult?.let { r ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(r.outputName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "Before: ${MediaLinkEngine.formatBytes(r.originalBytes)}  →  After: ${MediaLinkEngine.formatBytes(r.compressedBytes)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}
