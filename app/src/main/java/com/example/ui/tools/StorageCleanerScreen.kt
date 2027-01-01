package com.example.ui.tools

import android.widget.Toast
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
import com.example.tools.StorageAnalyzerEngine
import com.example.tools.StorageScanReport
import com.example.tools.YoutubeDlMediaEngine
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.launch

@Composable
fun StorageCleanerScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var report by remember { mutableStateOf<StorageScanReport?>(null) }
    var isScanning by remember { mutableStateOf(false) }
    var isCleaning by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    fun runScan() {
        isScanning = true
        scope.launch {
            report = StorageAnalyzerEngine.scan(context)
            isScanning = false
        }
    }

    LaunchedEffect(Unit) { runScan() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { runScan() },
                enabled = !isScanning && !isCleaning,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                if (isScanning) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Scanning...")
                } else {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Rescan Storage")
                }
            }
            OutlinedButton(
                onClick = {
                    isCleaning = true
                    scope.launch {
                        val freed = YoutubeDlMediaEngine.cleanTempCache(context)
                        statusMsg = "Cleaned ${MediaLinkEngine.formatBytes(freed)} temp cache."
                        Toast.makeText(context, statusMsg, Toast.LENGTH_SHORT).show()
                        isCleaning = false
                        runScan()
                    }
                },
                enabled = !isScanning && !isCleaning && (report?.tempBytes ?: 0L) > 0L,
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Rounded.CleaningServices, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Clean Temp", maxLines = 1, softWrap = false)
            }
        }

        report?.let { r ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Total Caliber Usage", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(MediaLinkEngine.formatBytes(r.totalBytes), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Media Files", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${r.totalFiles}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    r.folders.forEach { folder ->
                        val frac = if (r.totalBytes > 0L) (folder.totalBytes.toFloat() / r.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(folder.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text(
                                    "${folder.fileCount} · ${MediaLinkEngine.formatBytes(folder.totalBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LinearProgressIndicator(
                                progress = { frac },
                                modifier = Modifier.fillMaxWidth().height(6.dp)
                            )
                        }
                    }
                }
            }

            val extraDupCount = r.duplicates.sumOf { (it.items.size - 1).coerceAtLeast(0) }
            val extraDupBytes = r.duplicates.sumOf { (it.items.size - 1).coerceAtLeast(0) * it.sizeBytes }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (extraDupCount > 0) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (extraDupCount > 0) "Found $extraDupCount duplicate file(s) (${MediaLinkEngine.formatBytes(extraDupBytes)})"
                        else "No duplicate media files found!",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    r.duplicates.take(6).forEach { grp ->
                        Text(
                            "• ${grp.items.first().name}  (${grp.items.size} copies · ${MediaLinkEngine.formatBytes(grp.sizeBytes)} each)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (extraDupCount > 0) {
                        Button(
                            onClick = {
                                isCleaning = true
                                scope.launch {
                                    val count = StorageAnalyzerEngine.deleteDuplicates(context, r.duplicates)
                                    statusMsg = "Removed $count duplicate file(s) & reclaimed ${MediaLinkEngine.formatBytes(extraDupBytes)}!"
                                    Toast.makeText(context, statusMsg, Toast.LENGTH_LONG).show()
                                    isCleaning = false
                                    runScan()
                                }
                            },
                            enabled = !isCleaning,
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Remove Duplicates & Free ${MediaLinkEngine.formatBytes(extraDupBytes)}")
                        }
                    }
                }
            }
        }

        statusMsg?.let { msg ->
            Text(msg, style = MaterialTheme.typography.labelMedium, color = SuccessDark)
        }
    }
}
