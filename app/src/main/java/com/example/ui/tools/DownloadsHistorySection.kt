package com.example.ui.tools

import android.content.Intent
import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.data.AppDatabase
import com.example.data.DownloadRecordEntity
import com.example.notifications.MediaDownloadService
import com.example.tools.MediaDownloadOptions
import com.example.tools.MediaDownloadPrefs
import com.example.tools.MediaLinkEngine
import com.example.tools.MediaPostProcessorEngine
import com.example.tools.PrivateVaultHelper
import com.example.tools.YoutubeDlMediaEngine
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun DownloadsHistorySection(
    onOpenFrameGrabber: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember(context) { AppDatabase.getInstance(context).downloadDao() }
    val records by dao.observeAll().collectAsState(initial = emptyList())
    var searchQuery by remember { mutableStateOf("") }
    var filterTab by remember { mutableStateOf("All") }
    val filteredRecords = remember(records, searchQuery, filterTab) {
        records.filter { rec ->
            val qOk = searchQuery.isBlank() ||
                rec.title.contains(searchQuery, ignoreCase = true) ||
                rec.url.contains(searchQuery, ignoreCase = true)
            val fOk = when (filterTab) {
                "Video" -> !rec.audioOnly && !rec.quality.equals("image", true) && !rec.quality.equals("thumbnail", true)
                "Audio" -> rec.audioOnly
                "Images" -> rec.quality.equals("image", true) || rec.quality.equals("thumbnail", true) || rec.fileName?.endsWith(".gif", true) == true
                "Failed" -> rec.status == "FAILED"
                else -> true
            }
            qOk && fOk
        }
    }
    val serviceState by MediaDownloadService.state.collectAsState()

    var previewRecord by remember { mutableStateOf<DownloadRecordEntity?>(null) }
    var tagEditRecord by remember { mutableStateOf<DownloadRecordEntity?>(null) }
    var busyLabel by remember { mutableStateOf<String?>(null) }
    var tempBytes by remember { mutableLongStateOf(0L) }
    var showVault by remember { mutableStateOf(false) }
    var vaultUnlocked by remember { mutableStateOf(false) }
    var vaultPinInput by remember { mutableStateOf("") }
    var vaultFiles by remember { mutableStateOf<List<File>>(emptyList()) }

    val totalCount = remember(records.size) { MediaDownloadPrefs.getTotalDownloads(context) }
    val totalBytes = remember(records.size) { MediaDownloadPrefs.getTotalBytesSaved(context) }
    val peakSpeed = remember(serviceState.activeCount, records.size) { MediaDownloadPrefs.getPeakSpeed(context) }

    LaunchedEffect(records.size, serviceState.activeCount) {
        tempBytes = withContext(Dispatchers.IO) { YoutubeDlMediaEngine.tempCacheSizeBytes(context) }
    }

    // Mini Video & Audio Player Dialog
    previewRecord?.let { rec ->
        val uriString = rec.mediaStoreUri
        if (!uriString.isNullOrBlank()) {
            Dialog(onDismissRequest = { previewRecord = null }) {
                Surface(shape = RoundedCornerShape(16.dp), color = Color.Black, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(rec.title, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            IconButton(onClick = { previewRecord = null }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close player", tint = Color.White)
                            }
                        }
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    val mc = MediaController(ctx)
                                    mc.setAnchorView(this)
                                    setMediaController(mc)
                                    setVideoURI(Uri.parse(uriString))
                                    setOnPreparedListener { start() }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(if (rec.audioOnly) 120.dp else 240.dp)
                        )
                        Row(modifier = Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.End) {
                            TextButton(
                                onClick = {
                                    val mime = if (rec.audioOnly) "audio/*" else "video/*"
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(Uri.parse(uriString), mime)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        })
                                    }
                                }
                            ) { Text("External Player", color = Color.White) }
                        }
                    }
                }
            }
        }
    }

    // Audio ID3 Tag Editor Dialog
    tagEditRecord?.let { rec ->
        var editTitle by remember(rec.id) { mutableStateOf(rec.title) }
        var editArtist by remember(rec.id) { mutableStateOf("") }
        var editAlbum by remember(rec.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { tagEditRecord = null },
            title = { Text("Edit Audio Tags") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(editTitle, { editTitle = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(editArtist, { editArtist = it }, label = { Text("Artist") }, singleLine = true)
                    OutlinedTextField(editAlbum, { editAlbum = it }, label = { Text("Album") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uriStr = rec.mediaStoreUri ?: return@Button
                        val ext = if (rec.quality.equals("m4a", true)) "m4a" else "mp3"
                        tagEditRecord = null
                        busyLabel = "Updating audio tags..."
                        scope.launch {
                            val res = MediaPostProcessorEngine.editAudioTags(context, Uri.parse(uriStr), ext, editTitle, editArtist, editAlbum)
                            busyLabel = null
                            Toast.makeText(
                                context,
                                res.fold(onSuccess = { "Saved tagged file: $it" }, onFailure = { it.localizedMessage ?: "Tag edit failed." }),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                ) { Text("Save Tags") }
            },
            dismissButton = { TextButton(onClick = { tagEditRecord = null }) { Text("Cancel") } }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Stats & Storage Cleaner Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Files Saved", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("$totalCount", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Column {
                        Text("Total Size", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(MediaLinkEngine.formatBytes(totalBytes), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Peak Speed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(peakSpeed.ifBlank { "—" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
                if (tempBytes > 0L && serviceState.activeCount == 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Temp cache: ${MediaLinkEngine.formatBytes(tempBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = {
                                scope.launch {
                                    val freed = withContext(Dispatchers.IO) { YoutubeDlMediaEngine.cleanTempCache(context) }
                                    tempBytes = 0L
                                    Toast.makeText(context, "Freed ${MediaLinkEngine.formatBytes(freed)}!", Toast.LENGTH_SHORT).show()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.height(34.dp)
                        ) { Text("Clean Temp") }
                    }
                }
            }
        }

        busyLabel?.let { label ->
            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(label, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search history by title or site...") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("All", "Video", "Audio", "Images", "Failed").forEach { tab ->
                FilterChip(
                    selected = filterTab == tab,
                    onClick = { filterTab = tab },
                    label = { Text(tab, maxLines = 1, softWrap = false) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Queue & History (${filteredRecords.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (serviceState.activeCount > 0 || serviceState.queueRemaining > 0) {
                    Text("${serviceState.activeCount} active · ${serviceState.queueRemaining} waiting", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (records.any { it.status in setOf("COMPLETED", "FAILED", "CANCELLED") }) {
                TextButton(onClick = { scope.launch { dao.clearFinished() } }, modifier = Modifier.height(40.dp)) {
                    Text("Clear Finished")
                }
            }
        }

        if (records.isEmpty()) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
                    Text("No downloads yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("Up to 3 parallel downloads run at full speed via aria2c & yt-dlp.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        filteredRecords.forEach { rec ->
            val liveJob = serviceState.activeJobs[rec.id]
            val isActive = liveJob != null
            val liveProgress = liveJob?.progress ?: rec.progress
            val statusColor = when (rec.status) {
                "COMPLETED" -> SuccessDark
                "FAILED" -> MaterialTheme.colorScheme.error
                "PAUSED" -> MaterialTheme.colorScheme.tertiary
                "DOWNLOADING", "QUEUED" -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!rec.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = rec.thumbnailUrl,
                                contentDescription = rec.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(width = 64.dp, height = 40.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1A1816))
                            )
                        } else {
                            Box(
                                modifier = Modifier.size(width = 48.dp, height = 40.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(if (rec.audioOnly) Icons.Rounded.Audiotrack else Icons.Rounded.Movie, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(rec.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val meta = buildString {
                                append(
                                    when {
                                        rec.audioOnly && rec.quality.equals("m4a", true) -> "M4A"
                                        rec.audioOnly -> "MP3"
                                        rec.quality.equals("jpg", true) -> "IMAGE"
                                        else -> rec.quality.uppercase()
                                    }
                                )
                                if (rec.h264Compatible && !rec.audioOnly) append(" H.264")
                                if (rec.sizeBytes > 0L) append(" · ${MediaLinkEngine.formatBytes(rec.sizeBytes)}")
                            }
                            Text(liveJob?.status ?: meta, style = MaterialTheme.typography.labelSmall, color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }

                        Surface(shape = RoundedCornerShape(6.dp), color = statusColor.copy(alpha = 0.14f)) {
                            Text(rec.status, style = MaterialTheme.typography.labelSmall, color = statusColor, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }

                    if (isActive || rec.status == "PAUSED") {
                        LinearProgressIndicator(progress = { liveProgress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    }
                    if (!rec.errorMessage.isNullOrBlank() && (rec.status == "FAILED" || rec.status == "PAUSED")) {
                        Text(rec.errorMessage, style = MaterialTheme.typography.labelSmall, color = if (rec.status == "FAILED") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (rec.status) {
                            "DOWNLOADING" -> {
                                OutlinedButton(onClick = { MediaDownloadService.pause(context, rec.id) }, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.height(36.dp)) {
                                    Text("Pause", maxLines = 1)
                                }
                                OutlinedButton(onClick = { MediaDownloadService.cancel(context, rec.id) }, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.height(36.dp)) {
                                    Text("Cancel", maxLines = 1)
                                }
                            }
                            "PAUSED" -> {
                                FilledTonalButton(onClick = { MediaDownloadService.resume(context, rec.id) }, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.height(36.dp)) {
                                    Text("Resume", maxLines = 1)
                                }
                            }
                            "COMPLETED" -> {
                                val uriStr = rec.mediaStoreUri
                                val isImage = rec.quality.equals("jpg", true) || rec.fileName?.endsWith(".jpg", true) == true
                                if (!uriStr.isNullOrBlank()) {
                                    val mime = when { isImage -> "image/*"; rec.audioOnly -> "audio/*"; else -> "video/*" }
                                    FilledTonalButton(
                                        onClick = {
                                            if (isImage) {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW).apply { setDataAndType(Uri.parse(uriStr), mime); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) })
                                                }
                                            } else previewRecord = rec
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier.height(36.dp)
                                    ) { Text(if (isImage) "Open" else "Play", maxLines = 1) }

                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = mime; putExtra(Intent.EXTRA_STREAM, Uri.parse(uriStr)); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }, "Share media"))
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier.height(36.dp)
                                    ) { Text("Share", maxLines = 1) }

                                    if (!rec.audioOnly && !isImage) {
                                        OutlinedButton(
                                            onClick = { onOpenFrameGrabber(uriStr) },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier.height(36.dp)
                                        ) { Text("4K Frame", maxLines = 1) }

                                        OutlinedButton(
                                            onClick = {
                                                busyLabel = "Splitting into 30s WhatsApp Status clips..."
                                                scope.launch {
                                                    val res = MediaPostProcessorEngine.splitForWhatsAppStatus(context, Uri.parse(uriStr), rec.title)
                                                    busyLabel = null
                                                    Toast.makeText(context, res.fold(onSuccess = { "Saved $it clips to Movies/CaliberStatus!" }, onFailure = { it.localizedMessage ?: "Split failed." }), Toast.LENGTH_LONG).show()
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier.height(36.dp)
                                        ) { Text("Status 30s", maxLines = 1) }

                                        OutlinedButton(
                                            onClick = {
                                                busyLabel = "Converting to animated GIF..."
                                                scope.launch {
                                                    val res = MediaPostProcessorEngine.convertVideoToGif(context, Uri.parse(uriStr), rec.title)
                                                    busyLabel = null
                                                    Toast.makeText(context, res.fold(onSuccess = { "Saved GIF ($it) to Pictures/Caliber!" }, onFailure = { it.localizedMessage ?: "GIF failed." }), Toast.LENGTH_LONG).show()
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier.height(36.dp)
                                        ) { Text("GIF", maxLines = 1) }
                                    }

                                    if (rec.audioOnly) {
                                        OutlinedButton(onClick = { tagEditRecord = rec }, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.height(36.dp)) {
                                            Text("Tags", maxLines = 1)
                                        }
                                        val nextFmt = if (rec.quality.equals("m4a", true)) "mp3" else "m4a"
                                        OutlinedButton(
                                            onClick = {
                                                busyLabel = "Converting to ${nextFmt.uppercase()}..."
                                                scope.launch {
                                                    val res = MediaPostProcessorEngine.convertAudioFormat(context, Uri.parse(uriStr), rec.title, nextFmt)
                                                    busyLabel = null
                                                    Toast.makeText(context, res.fold(onSuccess = { "Saved $it to Music/Caliber!" }, onFailure = { it.localizedMessage ?: "Convert failed." }), Toast.LENGTH_LONG).show()
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                            modifier = Modifier.height(36.dp)
                                        ) { Text("→ ${nextFmt.uppercase()}", maxLines = 1) }
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            busyLabel = "Moving to Private Vault..."
                                            scope.launch {
                                                val res = PrivateVaultHelper.moveToVault(context, uriStr, rec.fileName ?: "${rec.title}.mp4")
                                                busyLabel = null
                                                res.fold(
                                                    onSuccess = {
                                                        vaultFiles = PrivateVaultHelper.listVaultFiles(context)
                                                        dao.deleteById(rec.id)
                                                        Toast.makeText(context, "Moved to Private Vault (hidden from Gallery)!", Toast.LENGTH_SHORT).show()
                                                    },
                                                    onFailure = { Toast.makeText(context, it.localizedMessage ?: "Lock failed.", Toast.LENGTH_LONG).show() }
                                                )
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier.height(36.dp)
                                    ) { Text("Lock", maxLines = 1) }
                                }
                            }
                            "FAILED", "CANCELLED" -> {
                                FilledTonalButton(
                                    onClick = {
                                        val opts = MediaDownloadOptions(
                                            audioOnly = rec.audioOnly, quality = rec.quality, h264Compatible = rec.h264Compatible,
                                            isPlaylist = rec.isPlaylist, clipStart = rec.clipStart, clipEnd = rec.clipEnd,
                                            embedSubs = rec.embedSubs, skipSponsors = rec.skipSponsors, continuePartial = true
                                        )
                                        MediaDownloadService.start(context, rec.url, rec.title, opts.audioOnly, opts.quality, rec.thumbnailUrl, opts)
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.height(36.dp)
                                ) { Text("Retry", maxLines = 1) }
                            }
                        }

                        IconButton(
                            onClick = {
                                scope.launch {
                                    if (rec.jobKey.isNotBlank() && rec.status != "DOWNLOADING") {
                                        YoutubeDlMediaEngine.deleteTempJobDir(context, rec.jobKey)
                                    }
                                    dao.deleteById(rec.id)
                                }
                            },
                            modifier = Modifier.size(36.dp)
                        ) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(18.dp)) }
                    }
                }
            }
        }

        // Private PIN-Locked Vault Section
        OutlinedButton(
            onClick = {
                showVault = !showVault
                if (showVault) vaultFiles = PrivateVaultHelper.listVaultFiles(context)
            },
            modifier = Modifier.fillMaxWidth().height(46.dp)
        ) {
            Icon(Icons.Rounded.Lock, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (showVault) "Hide Private Vault" else "Open Private Vault (Hidden Media)")
        }

        if (showVault) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!vaultUnlocked) {
                        val pinSet = PrivateVaultHelper.isPinSet(context)
                        Text(if (pinSet) "Enter PIN to unlock vault" else "Create a 4-digit PIN for your Private Vault", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = vaultPinInput,
                                onValueChange = { if (it.length <= 6) vaultPinInput = it.filter(Char::isDigit) },
                                label = { Text("PIN") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    if (!pinSet && vaultPinInput.length >= 4) {
                                        PrivateVaultHelper.setPin(context, vaultPinInput)
                                        vaultUnlocked = true
                                        vaultPinInput = ""
                                    } else if (pinSet && PrivateVaultHelper.verifyPin(context, vaultPinInput)) {
                                        vaultUnlocked = true
                                        vaultPinInput = ""
                                    } else {
                                        Toast.makeText(context, "Invalid PIN (min 4 digits).", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            ) { Text(if (pinSet) "Unlock" else "Set PIN") }
                        }
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Private Files (${vaultFiles.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            TextButton(onClick = { vaultUnlocked = false }) { Text("Lock") }
                        }
                        if (vaultFiles.isEmpty()) {
                            Text("Tap 'Lock' on any downloaded file above to hide it from Gallery & WhatsApp.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            vaultFiles.forEach { file ->
                                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(file.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(MediaLinkEngine.formatBytes(file.length()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                val res = PrivateVaultHelper.restoreToGallery(context, file)
                                                vaultFiles = PrivateVaultHelper.listVaultFiles(context)
                                                Toast.makeText(context, res.getOrElse { it.localizedMessage ?: "Restore failed." }, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    ) { Text("Restore") }
                                    IconButton(onClick = { PrivateVaultHelper.deleteVaultFile(file); vaultFiles = PrivateVaultHelper.listVaultFiles(context) }) {
                                        Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
