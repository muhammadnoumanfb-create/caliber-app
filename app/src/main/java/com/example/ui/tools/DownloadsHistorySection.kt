package com.example.ui.tools

import android.content.Intent
import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.data.AppDatabase
import com.example.data.DownloadRecordEntity
import com.example.notifications.MediaDownloadService
import com.example.tools.MediaDownloadOptions
import com.example.tools.MediaLinkEngine
import com.example.tools.YoutubeDlMediaEngine
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.launch

@Composable
fun DownloadsHistorySection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember(context) { AppDatabase.getInstance(context).downloadDao() }
    val records by dao.observeAll().collectAsState(initial = emptyList())
    val serviceState by MediaDownloadService.state.collectAsState()
    var previewRecord by remember { mutableStateOf<DownloadRecordEntity?>(null) }

    // Built-in Mini Video & Audio Player Dialog
    previewRecord?.let { rec ->
        val uriString = rec.mediaStoreUri
        if (!uriString.isNullOrBlank()) {
            Dialog(onDismissRequest = { previewRecord = null }) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                rec.title,
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (rec.audioOnly) 120.dp else 240.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(8.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    val mime = if (rec.audioOnly) "audio/*" else "video/*"
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW).apply {
                                                setDataAndType(Uri.parse(uriString), mime)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                        )
                                    }
                                }
                            ) { Text("External Player", color = Color.White) }
                        }
                    }
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "Queue & History (${records.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (serviceState.activeCount > 0 || serviceState.queueRemaining > 0) {
                    Text(
                        "${serviceState.activeCount} active · ${serviceState.queueRemaining} waiting",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (records.any { it.status in setOf("COMPLETED", "FAILED", "CANCELLED") }) {
                TextButton(
                    onClick = { scope.launch { dao.clearFinished() } },
                    modifier = Modifier.height(40.dp)
                ) {
                    Text("Clear Finished")
                }
            }
        }

        if (records.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
                    Text("No downloads yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Up to 3 parallel downloads run at full speed via aria2c & yt-dlp.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return@Column
        }

        records.forEach { rec ->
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!rec.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = rec.thumbnailUrl,
                                contentDescription = rec.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 64.dp, height = 40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF1A1816))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(width = 48.dp, height = 40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (rec.audioOnly) Icons.Rounded.Audiotrack else Icons.Rounded.Movie,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                rec.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = buildString {
                                append(
                                    when {
                                        rec.audioOnly && rec.quality.equals("m4a", true) -> "M4A"
                                        rec.audioOnly -> "MP3"
                                        else -> rec.quality.uppercase()
                                    }
                                )
                                if (rec.h264Compatible && !rec.audioOnly) append(" H.264")
                                if (rec.sizeBytes > 0L) append(" · ${MediaLinkEngine.formatBytes(rec.sizeBytes)}")
                            }
                            Text(
                                liveJob?.status ?: meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = statusColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                rec.status,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (isActive || rec.status == "PAUSED") {
                        LinearProgressIndicator(
                            progress = { liveProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (!rec.errorMessage.isNullOrBlank() && rec.status == "FAILED") {
                        Text(
                            rec.errorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (rec.status) {
                            "DOWNLOADING" -> {
                                OutlinedButton(
                                    onClick = { MediaDownloadService.pause(context, rec.id) },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.height(38.dp)
                                ) {
                                    Icon(Icons.Rounded.Pause, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Pause", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { MediaDownloadService.cancel(context, rec.id) },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.height(38.dp)
                                ) { Text("Cancel", maxLines = 1) }
                            }
                            "PAUSED" -> {
                                FilledTonalButton(
                                    onClick = { MediaDownloadService.resume(context, rec.id) },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.height(38.dp)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Resume", maxLines = 1)
                                }
                            }
                            "COMPLETED" -> {
                                if (!rec.mediaStoreUri.isNullOrBlank()) {
                                    val mime = if (rec.audioOnly) "audio/*" else "video/*"
                                    FilledTonalButton(
                                        onClick = { previewRecord = rec },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier.height(38.dp)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Play", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent.createChooser(
                                                        Intent(Intent.ACTION_SEND).apply {
                                                            type = mime
                                                            putExtra(Intent.EXTRA_STREAM, Uri.parse(rec.mediaStoreUri))
                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        },
                                                        "Share media"
                                                    )
                                                )
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier.height(38.dp)
                                    ) {
                                        Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Share", maxLines = 1)
                                    }
                                }
                            }
                            "FAILED", "CANCELLED" -> {
                                FilledTonalButton(
                                    onClick = {
                                        val opts = MediaDownloadOptions(
                                            audioOnly = rec.audioOnly,
                                            quality = rec.quality,
                                            h264Compatible = rec.h264Compatible,
                                            isPlaylist = rec.isPlaylist,
                                            clipStart = rec.clipStart,
                                            clipEnd = rec.clipEnd,
                                            embedSubs = rec.embedSubs,
                                            skipSponsors = rec.skipSponsors,
                                            continuePartial = true
                                        )
                                        MediaDownloadService.start(
                                            context = context,
                                            url = rec.url,
                                            title = rec.title,
                                            audioOnly = opts.audioOnly,
                                            quality = opts.quality,
                                            thumbnailUrl = rec.thumbnailUrl,
                                            options = opts
                                        )
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.height(38.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retry", maxLines = 1)
                                }
                            }
                        }

                        Spacer(Modifier.weight(1f))
                        IconButton(
                            onClick = {
                                scope.launch {
                                    if (rec.jobKey.isNotBlank() && rec.status != "DOWNLOADING") {
                                        YoutubeDlMediaEngine.deleteTempJobDir(context, rec.jobKey)
                                    }
                                    dao.deleteById(rec.id)
                                }
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete record", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
