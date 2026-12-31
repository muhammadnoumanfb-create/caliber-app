package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.AppDatabase
import com.example.data.DownloadRecordEntity
import com.example.notifications.CaliberNotificationHelper
import com.example.notifications.MediaDownloadService
import com.example.tools.MediaDownloadOptions
import com.example.tools.MediaDownloadPrefs
import com.example.tools.MediaEngineProvider
import com.example.tools.MediaLinkEngine
import com.example.tools.YoutubeDlMediaEngine
import com.example.tools.detectSupportedClipboardUrl
import com.example.tools.isLikelyPlaylistUrl
import com.example.ui.theme.ITToolsTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Simple, fast translucent Share-Sheet / Quick Settings Tile overlay.
 * Tap once to start a parallel turbo download without leaving your current app.
 */
class QuickShareDownloadActivity : ComponentActivity() {

    private var pendingStart: (() -> Unit)? = null

    private val requestNotifPerm = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        pendingStart?.invoke()
        pendingStart = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (MediaEngineProvider.overrideFactory == null) {
            MediaEngineProvider.overrideFactory = { ctx -> YoutubeDlMediaEngine(ctx) }
        }
        CaliberNotificationHelper.ensureChannel(this)

        val fromTile = intent?.getBooleanExtra(EXTRA_FROM_TILE, false) == true
        val rawText = when {
            intent?.action == Intent.ACTION_SEND && intent.type == "text/plain" ->
                intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            fromTile -> detectSupportedClipboardUrl(this).orEmpty()
            else -> ""
        }
        val extractedUrl = MediaLinkEngine.extractFirstUrl(rawText).trim()
        if (extractedUrl.isBlank()) {
            Toast.makeText(
                this,
                if (fromTile) "Copy a video or audio link first." else "No valid link found.",
                Toast.LENGTH_SHORT
            ).show()
            finish()
            return
        }

        val inspected = MediaLinkEngine.inspectLink(extractedUrl).getOrNull()
        val displayTitle = inspected?.videoId?.let { "${inspected.platform.label} · $it" }
            ?: inspected?.platform?.label?.let { "$it Media" }
            ?: "Caliber Download"
        val thumbUrl = inspected?.publicThumbnailUrl
        val remembered = MediaDownloadPrefs.load(this)
        val hasPlaylist = isLikelyPlaylistUrl(extractedUrl)

        setContent {
            ITToolsTheme(darkTheme = false) {
                var h264Safe by remember { mutableStateOf(remembered.h264Compatible) }
                var skipSponsors by remember { mutableStateOf(remembered.skipSponsors) }
                var includePlaylist by remember { mutableStateOf(false) }
                var duplicate by remember { mutableStateOf<DownloadRecordEntity?>(null) }

                LaunchedEffect(extractedUrl) {
                    duplicate = withContext(Dispatchers.IO) {
                        runCatching {
                            AppDatabase.getInstance(applicationContext).downloadDao().findCompletedByUrl(extractedUrl)
                        }.getOrNull()
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { finish() },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        tonalElevation = 6.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            // Header with instant thumbnail
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!thumbUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = thumbUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 76.dp, height = 46.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF1A1816))
                                    )
                                } else {
                                    Icon(Icons.Rounded.Download, null, tint = MaterialTheme.colorScheme.primary)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (fromTile) "Clipboard Quick Download" else "Quick Download",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Text(
                                        extractedUrl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { finish() }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                                }
                            }

                            duplicate?.let { dup ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "Already downloaded (${MediaLinkEngine.formatBytes(dup.sizeBytes)}). Tap below to save again.",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            // 1-Tap Remembered Default
                            val defaultOpts = remembered.copy(
                                h264Compatible = h264Safe,
                                skipSponsors = skipSponsors,
                                isPlaylist = includePlaylist
                            )
                            Button(
                                onClick = { launchBackgroundDownload(extractedUrl, displayTitle, thumbUrl, defaultOpts) },
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("1-Tap: ${defaultOpts.shortLabel()}", maxLines = 1, softWrap = false, fontWeight = FontWeight.SemiBold)
                            }

                            // Clean Video Quality Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("Best" to "best", "1080p" to "1080", "720p" to "720", "480p" to "480").forEach { (label, value) ->
                                    FilledTonalButton(
                                        onClick = {
                                            launchBackgroundDownload(
                                                extractedUrl, displayTitle, thumbUrl,
                                                remembered.copy(
                                                    audioOnly = false,
                                                    quality = value,
                                                    h264Compatible = h264Safe,
                                                    skipSponsors = skipSponsors,
                                                    isPlaylist = includePlaylist
                                                )
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 4.dp),
                                        modifier = Modifier.weight(1f).height(44.dp)
                                    ) {
                                        Text(label, maxLines = 1, softWrap = false)
                                    }
                                }
                            }

                            // Clean Audio Row: Fast M4A (zero re-encode) vs MP3 320k
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        launchBackgroundDownload(
                                            extractedUrl, displayTitle, thumbUrl,
                                            remembered.copy(audioOnly = true, quality = "m4a", skipSponsors = skipSponsors, isPlaylist = includePlaylist)
                                        )
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.weight(1f).height(44.dp)
                                ) {
                                    Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Fast M4A", maxLines = 1, softWrap = false)
                                }
                                FilledTonalButton(
                                    onClick = {
                                        launchBackgroundDownload(
                                            extractedUrl, displayTitle, thumbUrl,
                                            remembered.copy(audioOnly = true, quality = "mp3", skipSponsors = skipSponsors, isPlaylist = includePlaylist)
                                        )
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.weight(1f).height(44.dp)
                                ) {
                                    Icon(Icons.Rounded.Audiotrack, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("MP3 320k", maxLines = 1, softWrap = false)
                                }
                            }

                            // Simple Optional Chips + Full Studio
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = h264Safe,
                                    onClick = { h264Safe = !h264Safe },
                                    label = { Text("H.264", maxLines = 1, softWrap = false) }
                                )
                                FilterChip(
                                    selected = skipSponsors,
                                    onClick = { skipSponsors = !skipSponsors },
                                    label = { Text("Skip Ads", maxLines = 1, softWrap = false) }
                                )
                                if (hasPlaylist) {
                                    FilterChip(
                                        selected = includePlaylist,
                                        onClick = { includePlaylist = !includePlaylist },
                                        label = { Text("Playlist", maxLines = 1, softWrap = false) }
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        startActivity(Intent(this@QuickShareDownloadActivity, MainActivity::class.java).apply {
                                            action = Intent.ACTION_SEND
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, extractedUrl)
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                        })
                                        finish()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Text("Full Studio", maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun launchBackgroundDownload(
        url: String,
        title: String,
        thumbUrl: String?,
        options: MediaDownloadOptions
    ) {
        MediaDownloadPrefs.save(this, options)
        val startAction = {
            MediaDownloadService.start(
                context = applicationContext,
                url = url,
                title = title,
                audioOnly = options.audioOnly,
                quality = options.quality,
                thumbnailUrl = thumbUrl,
                options = options
            )
            Toast.makeText(
                applicationContext,
                "Turbo downloading ${options.shortLabel()}...",
                Toast.LENGTH_SHORT
            ).show()
            finish()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingStart = startAction
            requestNotifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startAction()
        }
    }

    companion object {
        const val EXTRA_FROM_TILE = "extra_from_tile"
    }
}
