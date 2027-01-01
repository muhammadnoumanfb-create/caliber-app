package com.example.ui.tools

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.tools.AutoCaptionsEngine
import com.example.tools.WatermarkPosition
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.launch

@Composable
fun ClipJoinerWatermarkScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var modeTab by remember { mutableIntStateOf(0) } // 0 = Join, 1 = Watermark
    var joinUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var wmUri by remember { mutableStateOf<Uri?>(null) }
    var wmText by remember { mutableStateOf("@Caliber") }
    var wmPos by remember { mutableStateOf(WatermarkPosition.BOTTOM_RIGHT) }
    var wmOpacity by remember { mutableFloatStateOf(0.85f) }
    var isWorking by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    val multiPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(6)
    ) { picked ->
        if (picked.isNotEmpty()) {
            joinUris = picked
            statusMsg = "${picked.size} clips selected to merge."
            isError = false
        }
    }

    val singlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            wmUri = uri
            statusMsg = "Video selected for watermark."
            isError = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = modeTab == 0,
                onClick = { modeTab = 0; statusMsg = null },
                label = { Text("Join Clips (Merge)") },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = modeTab == 1,
                onClick = { modeTab = 1; statusMsg = null },
                label = { Text("Add Watermark") },
                modifier = Modifier.weight(1f)
            )
        }

        if (modeTab == 0) {
            Button(
                onClick = { multiPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                enabled = !isWorking,
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Rounded.VideoLibrary, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (joinUris.isEmpty()) "Pick 2–6 Clips to Merge" else "Selected ${joinUris.size} Clips (Change)")
            }
            Button(
                onClick = {
                    isWorking = true
                    statusMsg = "Merging clips offline..."
                    isError = false
                    scope.launch {
                        val res = AutoCaptionsEngine.joinVideos(context, joinUris)
                        isWorking = false
                        res.fold(
                            onSuccess = { name ->
                                statusMsg = "Saved merged video to Movies/Caliber/$name"
                                Toast.makeText(context, "Merged video saved!", Toast.LENGTH_LONG).show()
                            },
                            onFailure = { err ->
                                isError = true
                                statusMsg = err.localizedMessage ?: "Merge failed."
                            }
                        )
                    }
                },
                enabled = joinUris.size >= 2 && !isWorking,
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                if (isWorking) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Merging...")
                } else {
                    Icon(Icons.Rounded.Merge, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Merge into One MP4")
                }
            }
        } else {
            Button(
                onClick = { singlePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                enabled = !isWorking,
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Rounded.VideoFile, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (wmUri == null) "Pick Video to Watermark" else "Change Video")
            }
            OutlinedTextField(
                value = wmText,
                onValueChange = { wmText = it },
                label = { Text("Watermark text / handle (supports Urdu/Arabic/Emoji)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WatermarkPosition.entries.forEach { p ->
                    FilterChip(
                        selected = wmPos == p,
                        onClick = { wmPos = p },
                        label = { Text(p.label, maxLines = 1, softWrap = false) }
                    )
                }
            }
            Text("Opacity: ${(wmOpacity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            Slider(value = wmOpacity, onValueChange = { wmOpacity = it }, valueRange = 0.25f..1f)

            Button(
                onClick = {
                    val uri = wmUri ?: return@Button
                    isWorking = true
                    statusMsg = "Applying watermark offline..."
                    isError = false
                    scope.launch {
                        val res = AutoCaptionsEngine.addWatermarkToVideo(context, uri, wmText, wmPos, wmOpacity)
                        isWorking = false
                        res.fold(
                            onSuccess = { name ->
                                statusMsg = "Saved to Movies/Caliber/$name"
                                Toast.makeText(context, "Watermarked video saved!", Toast.LENGTH_LONG).show()
                            },
                            onFailure = { err ->
                                isError = true
                                statusMsg = err.localizedMessage ?: "Watermark failed."
                            }
                        )
                    }
                },
                enabled = wmUri != null && wmText.isNotBlank() && !isWorking,
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                if (isWorking) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Watermarking...")
                } else {
                    Icon(Icons.Rounded.BrandingWatermark, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Apply Watermark & Save MP4")
                }
            }
        }

        statusMsg?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = if (isError) MaterialTheme.colorScheme.error else SuccessDark) }
    }
}
