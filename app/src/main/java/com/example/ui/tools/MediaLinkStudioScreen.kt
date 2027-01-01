package com.example.ui.tools

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.notifications.CaliberNotificationHelper
import com.example.notifications.MediaDownloadService
import com.example.notifications.ScheduledDownloadReceiver
import com.example.tools.*
import java.util.Calendar
import com.example.ui.components.*
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class MediaStudioTab(val label: String) {
    LINK("Paste / Share Link"),
    DOWNLOADS("Downloads"),
    ARCHIVE("Free Video & Audio")
}

private enum class VideoQualityOption(val label: String, val value: String) {
    Q1080("1080p", "1080"),
    Q720("720p", "720"),
    Q480("480p", "480"),
    BEST("Best", "best")
}

@Composable
fun MediaLinkStudioScreen(
    sharedUrl: String?,
    onConsumeSharedUrl: () -> Unit,
    onSave: (String, String) -> Unit,
    mediaEngine: MediaEngine? = null,
    onOpenFrameGrabber: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember(context, mediaEngine) { mediaEngine ?: MediaEngineProvider.get(context) }

    var activeTab by remember { mutableStateOf(MediaStudioTab.LINK) }

    // Background foreground-service download state (survives leaving screen/app)
    val serviceState by MediaDownloadService.state.collectAsState()
    val isDownloading = serviceState.isDownloading
    val progressFraction = serviceState.progressFraction
    var isUpdatingEngine by remember { mutableStateOf(false) }
    var cookiesLoaded by remember { mutableStateOf(YoutubeDlMediaEngine.hasCookies(context)) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    LaunchedEffect(serviceState.statusText, serviceState.isError, serviceState.isDownloading) {
        if (serviceState.statusText != null) {
            statusMsg = serviceState.statusText
            isError = serviceState.isError
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val cookiesPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val res = YoutubeDlMediaEngine.importCookies(context, uri)
            cookiesLoaded = YoutubeDlMediaEngine.hasCookies(context)
            val msg = res.fold(
                onSuccess = { count ->
                    isError = false
                    "Imported $count cookies for YouTube verification."
                },
                onFailure = { err ->
                    isError = true
                    err.localizedMessage ?: "Failed to import cookies.txt."
                }
            )
            statusMsg = msg
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    // Link tab state (initialized from remembered preferences)
    val initialPrefs = remember(context) { MediaDownloadPrefs.load(context) }
    var urlInput by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<MediaPreview?>(null) }
    var loadingPreview by remember { mutableStateOf(false) }
    var audioOnly by remember { mutableStateOf(initialPrefs.audioOnly) }
    var fastM4a by remember { mutableStateOf(initialPrefs.isFastM4a) }
    var quality by remember {
        mutableStateOf(
            VideoQualityOption.entries.firstOrNull { it.value.equals(initialPrefs.quality, true) }
                ?: VideoQualityOption.Q1080
        )
    }
    var h264Compatible by remember { mutableStateOf(initialPrefs.h264Compatible) }
    var isPlaylist by remember { mutableStateOf(false) }
    var isAccountBatch by remember { mutableStateOf(false) }
    var accountMaxItems by remember { mutableIntStateOf(25) }
    var skipArchived by remember { mutableStateOf(true) }
    var embedSubs by remember { mutableStateOf(initialPrefs.embedSubs) }
    var subtitleLang by remember { mutableStateOf(MediaDownloadPrefs.getSubtitleLang(context)) }
    var skipSponsors by remember { mutableStateOf(initialPrefs.skipSponsors) }
    var showClipSection by remember { mutableStateOf(false) }
    var clipStart by remember { mutableStateOf("") }
    var clipEnd by remember { mutableStateOf("") }
    var clipboardUrl by remember { mutableStateOf<String?>(null) }
    var showCookiesHelp by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val found = detectSupportedClipboardUrl(context)
                val dismissed = MediaDownloadPrefs.getLastDismissedClip(context)
                clipboardUrl = if (found != null && found != dismissed && found != urlInput.trim()) found else null
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Free Archive tab state (Internet Archive, zero API key)
    var archiveType by remember { mutableStateOf(ArchiveMediaType.VIDEO) }
    var archiveTopic by remember { mutableStateOf("") }
    var archiveQuery by remember { mutableStateOf("") }
    var archiveItems by remember { mutableStateOf<List<ArchiveItem>>(emptyList()) }
    var loadingArchive by remember { mutableStateOf(false) }
    var archiveError by remember { mutableStateOf<String?>(null) }
    var selectedArchiveItem by remember { mutableStateOf<ArchiveItem?>(null) }
    var archiveFiles by remember { mutableStateOf<List<ArchiveDownloadFile>>(emptyList()) }
    var loadingFiles by remember { mutableStateOf(false) }

    fun triggerPreview(rawUrl: String) {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            preview = null
            return
        }
        loadingPreview = true
        isError = false
        scope.launch {
            val res = runCatching { engine.fetchPreview(trimmed) }
            loadingPreview = false
            res.fold(
                onSuccess = { preview = it },
                onFailure = {
                    preview = null
                    isError = true
                    statusMsg = it.localizedMessage ?: "Invalid link."
                }
            )
        }
    }

    fun startEngineDownload(targetUrl: String, forceAudioOnly: Boolean = audioOnly, q: String = quality.value) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !CaliberNotificationHelper.hasNotificationPermission(context)
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val effectiveQuality = if (forceAudioOnly) (if (fastM4a) "m4a" else "mp3") else q
        val opts = MediaDownloadOptions(
            audioOnly = forceAudioOnly,
            quality = effectiveQuality,
            h264Compatible = h264Compatible,
            isPlaylist = isPlaylist,
            clipStart = clipStart.trim(),
            clipEnd = clipEnd.trim(),
            embedSubs = embedSubs,
            skipSponsors = skipSponsors,
            isAccountBatch = isAccountBatch || isLikelyAccountUrl(targetUrl),
            accountMaxItems = accountMaxItems,
            subtitleLang = subtitleLang,
            skipArchived = skipArchived
        )
        MediaDownloadPrefs.save(context, opts)
        val allUrls = extractAllUrls(targetUrl)
        val batch = if (allUrls.size > 1) allUrls else listOf(targetUrl)
        isError = false
        statusMsg = if (batch.size > 1) {
            "Queued ${batch.size} parallel turbo downloads!"
        } else if (isDownloading) {
            "Queued alongside ${serviceState.activeCount} active download(s)!"
        } else {
            "Starting turbo download in background..."
        }
        batch.forEach { link ->
            val label = if (batch.size == 1) preview?.title?.takeIf { it.isNotBlank() } ?: "Caliber Download" else "Batch Download"
            MediaDownloadService.start(
                context = context,
                url = link,
                title = label,
                audioOnly = forceAudioOnly,
                quality = effectiveQuality,
                thumbnailUrl = if (batch.size == 1) preview?.thumbnailUrl else null,
                options = opts
            )
        }
    }

    LaunchedEffect(sharedUrl) {
        if (!sharedUrl.isNullOrBlank()) {
            activeTab = MediaStudioTab.LINK
            val extracted = MediaLinkEngine.extractFirstUrl(sharedUrl)
            urlInput = extracted
            statusMsg = "Received link from Share menu!"
            isError = false
            onConsumeSharedUrl()
            triggerPreview(extracted)
        }
    }

    fun loadArchive() {
        loadingArchive = true
        archiveError = null
        scope.launch {
            val q = archiveQuery.trim().ifBlank { archiveTopic }
            val res = withContext(Dispatchers.IO) {
                OpenMediaArchiveClient.search(q, archiveType, rows = 16)
            }
            loadingArchive = false
            res.fold(
                onSuccess = { archiveItems = it },
                onFailure = {
                    archiveItems = emptyList()
                    archiveError = it.localizedMessage ?: "Could not load free media archive."
                }
            )
        }
    }

    LaunchedEffect(activeTab, archiveType, archiveTopic) {
        if (activeTab == MediaStudioTab.ARCHIVE) {
            selectedArchiveItem = null
            archiveFiles = emptyList()
            loadArchive()
        }
    }

    LaunchedEffect(selectedArchiveItem) {
        val target = selectedArchiveItem ?: return@LaunchedEffect
        loadingFiles = true
        archiveFiles = emptyList()
        val res = withContext(Dispatchers.IO) { OpenMediaArchiveClient.fetchDownloadFiles(target) }
        loadingFiles = false
        res.fold(
            onSuccess = { archiveFiles = it },
            onFailure = {
                isError = true
                statusMsg = it.localizedMessage ?: "Could not read files for this item."
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Tab Switcher
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MediaStudioTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { activeTab = tab; statusMsg = null },
                    label = { Text(tab.label) },
                    leadingIcon = {
                        Icon(
                            when (tab) {
                                MediaStudioTab.LINK -> Icons.Rounded.Link
                                MediaStudioTab.DOWNLOADS -> Icons.Rounded.DownloadDone
                                MediaStudioTab.ARCHIVE -> Icons.Rounded.VideoLibrary
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.height(48.dp)
                )
            }
        }

        // Live Percentage LinearProgressIndicator (shared across both tabs)
        if (isDownloading) {
            val pctInt = (progressFraction * 100f).roundToInt().coerceIn(0, 100)
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            serviceState.statusText ?: "Downloading · $pctInt%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { MediaDownloadService.pause(context) },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.height(40.dp).testTag("media_pause_download_btn")
                        ) { Text("Pause") }
                        TextButton(
                            onClick = { MediaDownloadService.cancel(context) },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.height(40.dp).testTag("media_cancel_download_btn")
                        ) { Text("Cancel") }
                    }
                    LinearProgressIndicator(
                        progress = { progressFraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().testTag("media_download_progress")
                    )
                }
            }
        }

        if (activeTab == MediaStudioTab.LINK) {
            // === SMART CLIPBOARD AUTO-DETECT ===
            clipboardUrl?.let { clip ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.ContentPaste, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Link detected in clipboard", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(clip, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(
                                onClick = {
                                    MediaDownloadPrefs.setLastDismissedClip(context, clip)
                                    clipboardUrl = null
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    urlInput = clip
                                    clipboardUrl = null
                                    triggerPreview(clip)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier.height(38.dp)
                            ) { Text("Preview", maxLines = 1) }
                            Button(
                                onClick = {
                                    urlInput = clip
                                    clipboardUrl = null
                                    startEngineDownload(clip, forceAudioOnly = false, q = quality.value)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier.height(38.dp)
                            ) { Text("MP4", maxLines = 1) }
                            FilledTonalButton(
                                onClick = {
                                    urlInput = clip
                                    clipboardUrl = null
                                    startEngineDownload(clip, forceAudioOnly = true, q = "best")
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier.height(38.dp)
                            ) { Text("MP3", maxLines = 1) }
                        }
                    }
                }
            }

            // === TAB 1: MEDIAENGINE DIRECT LINK & SHARE-TO-CALIBER ===
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Rounded.NotificationsActive, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                    Text(
                        "Downloads keep running in the background with a live progress notification and save directly to Movies/Caliber or Music/Caliber.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Paste or share media URL") },
                    placeholder = { Text("Paste 1 link or multiple links (one per line)") },
                    singleLine = false,
                    maxLines = 4,
                    trailingIcon = {
                        if (urlInput.isNotEmpty()) {
                            IconButton(
                                onClick = { urlInput = ""; preview = null; statusMsg = null },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear URL")
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("media_link_input")
                )
                FilledTonalIconButton(
                    onClick = { triggerPreview(urlInput) },
                    enabled = urlInput.isNotBlank() && !loadingPreview,
                    modifier = Modifier.size(48.dp).testTag("media_fetch_preview_btn")
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "Fetch preview")
                }
            }

            if (loadingPreview) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (statusMsg != null && !isDownloading) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = (if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer).copy(alpha = 0.55f),
                    border = BorderStroke(
                        1.dp,
                        (if (isError) MaterialTheme.colorScheme.error else SuccessDark).copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircleOutline,
                            contentDescription = null,
                            tint = if (isError) MaterialTheme.colorScheme.error else SuccessDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            statusMsg!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Video Thumbnail & Title Preview Card
            val currentPreview = preview
            if (currentPreview != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().testTag("media_preview_card")
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!currentPreview.thumbnailUrl.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF1A1816))
                            ) {
                                AsyncImage(
                                    model = currentPreview.thumbnailUrl,
                                    contentDescription = currentPreview.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                val dur = DirectUrlMediaEngine.formatDuration(currentPreview.durationSec)
                                if (dur.isNotEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color.Black.copy(alpha = 0.7f),
                                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                                    ) {
                                        Text(
                                            dur,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    currentPreview.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    currentPreview.sourceLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = (if (currentPreview.isDirectDownloadable) SuccessDark else MaterialTheme.colorScheme.primary).copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = if (currentPreview.isDirectDownloadable) "READY" else "PREVIEW",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (currentPreview.isDirectDownloadable) SuccessDark else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        // Save Cover Thumbnail shortcut if available
                        if (!currentPreview.thumbnailUrl.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = { startEngineDownload(currentPreview.thumbnailUrl, forceAudioOnly = false, q = "best") },
                                enabled = !isDownloading,
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Image, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save Cover Thumbnail")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    copyToClipboard(context, currentPreview.title, currentPreview.url)
                                    statusMsg = "Link copied."
                                    isError = false
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("media_copy_link_btn")
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy link", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy", maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = {
                                    val opened = runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentPreview.url)))
                                    }.isSuccess
                                    if (!opened) {
                                        statusMsg = "Could not open link."
                                        isError = true
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("media_open_link_btn")
                            ) {
                                Icon(Icons.Rounded.OpenInBrowser, contentDescription = "Open link", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open", maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = {
                                    onSave(currentPreview.title, currentPreview.url)
                                    statusMsg = "Saved link to Vault."
                                    isError = false
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("media_save_link_btn")
                            ) {
                                Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Save link", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Save", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }

            // Format Toggle: Video (1080p / 720p / Best) vs. Audio Only (MP3)
            SectionTitle("Format & Quality")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !audioOnly,
                    onClick = { audioOnly = false },
                    label = { Text("Video") },
                    leadingIcon = { Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("media_mode_video_chip")
                )
                FilterChip(
                    selected = audioOnly,
                    onClick = { audioOnly = true },
                    label = { Text("Audio Only (MP3)") },
                    leadingIcon = { Icon(Icons.Rounded.Audiotrack, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.weight(1.25f).height(48.dp).testTag("media_mode_audio_chip")
                )
            }

            if (!audioOnly) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoQualityOption.entries.forEach { opt ->
                        FilterChip(
                            selected = quality == opt,
                            onClick = { quality = opt },
                            label = { Text(opt.label) },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                    FilterChip(
                        selected = h264Compatible,
                        onClick = { h264Compatible = !h264Compatible },
                        label = { Text("WhatsApp H.264", maxLines = 1, softWrap = false) },
                        leadingIcon = if (h264Compatible) {
                            { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier.height(48.dp)
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = fastM4a,
                        onClick = { fastM4a = true },
                        label = { Text("Fast M4A (No Re-Encode)", maxLines = 1, softWrap = false) },
                        leadingIcon = { Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1.25f).height(46.dp)
                    )
                    FilterChip(
                        selected = !fastM4a,
                        onClick = { fastM4a = false },
                        label = { Text("MP3 320k", maxLines = 1, softWrap = false) },
                        modifier = Modifier.weight(1f).height(46.dp)
                    )
                }
            }

            // Advanced Pro Options Row: Account Batch, Playlist, Subtitles, SponsorBlock, Clip/Trim
            val urlHasAccount = isLikelyAccountUrl(urlInput)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = isAccountBatch || urlHasAccount,
                    onClick = { isAccountBatch = !isAccountBatch },
                    label = { Text(if (urlHasAccount) "Whole Account Detected" else "Whole Account", maxLines = 1, softWrap = false) },
                    leadingIcon = { Icon(Icons.Rounded.PersonSearch, null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.height(44.dp)
                )
                val urlHasPlaylist = isLikelyPlaylistUrl(urlInput)
                FilterChip(
                    selected = isPlaylist,
                    onClick = { isPlaylist = !isPlaylist },
                    label = { Text(if (urlHasPlaylist) "Playlist Detected" else "Full Playlist", maxLines = 1, softWrap = false) },
                    leadingIcon = { Icon(Icons.Rounded.PlaylistPlay, null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.height(44.dp)
                )
                if (!audioOnly) {
                    FilterChip(
                        selected = embedSubs,
                        onClick = { embedSubs = !embedSubs },
                        label = { Text("Embed Subs (${subtitleLang.uppercase()})", maxLines = 1, softWrap = false) },
                        leadingIcon = { Icon(Icons.Rounded.Subtitles, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.height(44.dp)
                    )
                }
                FilterChip(
                    selected = skipSponsors,
                    onClick = { skipSponsors = !skipSponsors },
                    label = { Text("Skip Sponsors", maxLines = 1, softWrap = false) },
                    leadingIcon = { Icon(Icons.Rounded.FastForward, null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.height(44.dp)
                )
                FilterChip(
                    selected = showClipSection || clipStart.isNotBlank() || clipEnd.isNotBlank(),
                    onClick = { showClipSection = !showClipSection },
                    label = { Text("Clip / Trim", maxLines = 1, softWrap = false) },
                    leadingIcon = { Icon(Icons.Rounded.ContentCut, null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.height(44.dp)
                )
            }

            if (isAccountBatch || urlHasAccount) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Account limit:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    listOf(10 to "10", 25 to "25", 50 to "50", 0 to "All videos").forEach { (limit, label) ->
                        FilterChip(
                            selected = accountMaxItems == limit,
                            onClick = { accountMaxItems = limit },
                            label = { Text(label, maxLines = 1, softWrap = false) }
                        )
                    }
                    FilterChip(
                        selected = skipArchived,
                        onClick = { skipArchived = !skipArchived },
                        label = { Text("Only New", maxLines = 1, softWrap = false) }
                    )
                }
            }

            if (embedSubs && !audioOnly) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Subs:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    listOf("en" to "English", "ur" to "Urdu", "hi" to "Hindi", "ar" to "Arabic", "es" to "Spanish").forEach { (code, label) ->
                        FilterChip(
                            selected = subtitleLang == code,
                            onClick = {
                                subtitleLang = code
                                MediaDownloadPrefs.setSubtitleLang(context, code)
                            },
                            label = { Text(label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
            }

            if (showClipSection) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = clipStart,
                        onValueChange = { clipStart = it },
                        label = { Text("Start (e.g. 0:30)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = clipEnd,
                        onValueChange = { clipEnd = it },
                        label = { Text("End (e.g. 1:00)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            val detectedBatchCount = remember(urlInput) { extractAllUrls(urlInput).size }
            Button(
                onClick = {
                    val target = if (detectedBatchCount > 1) urlInput.trim() else (preview?.url ?: urlInput.trim())
                    if (target.isNotBlank()) startEngineDownload(target)
                },
                enabled = urlInput.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("media_direct_download_btn")
            ) {
                Icon(if (isDownloading || detectedBatchCount > 1) Icons.Rounded.Queue else Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        detectedBatchCount > 1 -> "Download All ($detectedBatchCount links)"
                        isDownloading && audioOnly -> "Queue Audio (${if (fastM4a) "M4A" else "MP3"})"
                        isDownloading -> "Queue Video (${quality.label})"
                        audioOnly -> if (fastM4a) "Fast Download Audio (M4A)" else "Download Audio (MP3)"
                        else -> "Download Video (${quality.label})"
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val target = preview?.url ?: urlInput.trim()
                        if (target.isBlank()) {
                            Toast.makeText(context, "Paste a link first.", Toast.LENGTH_SHORT).show()
                            return@OutlinedButton
                        }
                        val cal = Calendar.getInstance().apply {
                            set(Calendar.HOUR_OF_DAY, 2)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
                        }
                        val opts = MediaDownloadOptions(
                            audioOnly = audioOnly,
                            quality = if (audioOnly) (if (fastM4a) "m4a" else "mp3") else quality.value,
                            h264Compatible = h264Compatible,
                            isPlaylist = isPlaylist,
                            isAccountBatch = isAccountBatch || isLikelyAccountUrl(target),
                            accountMaxItems = accountMaxItems,
                            embedSubs = embedSubs,
                            subtitleLang = subtitleLang,
                            skipSponsors = skipSponsors
                        )
                        ScheduledDownloadReceiver.schedule(context, cal.timeInMillis, target, preview?.title ?: "Scheduled Download", opts)
                        Toast.makeText(context, "Scheduled for 2:00 AM!", Toast.LENGTH_LONG).show()
                    },
                    enabled = urlInput.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Icon(Icons.Rounded.Schedule, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Schedule 2AM", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = {
                        val target = preview?.url ?: urlInput.trim()
                        if (target.isBlank()) {
                            Toast.makeText(context, "Paste a link first.", Toast.LENGTH_SHORT).show()
                            return@OutlinedButton
                        }
                        val trigger = System.currentTimeMillis() + 60L * 60L * 1000L
                        val opts = MediaDownloadOptions(
                            audioOnly = audioOnly,
                            quality = if (audioOnly) (if (fastM4a) "m4a" else "mp3") else quality.value,
                            h264Compatible = h264Compatible,
                            isPlaylist = isPlaylist,
                            isAccountBatch = isAccountBatch || isLikelyAccountUrl(target),
                            accountMaxItems = accountMaxItems,
                            embedSubs = embedSubs,
                            subtitleLang = subtitleLang,
                            skipSponsors = skipSponsors
                        )
                        ScheduledDownloadReceiver.schedule(context, trigger, target, preview?.title ?: "Scheduled Download", opts)
                        Toast.makeText(context, "Scheduled in 1 hour!", Toast.LENGTH_LONG).show()
                    },
                    enabled = urlInput.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Icon(Icons.Rounded.Timer, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("In 1 Hour", maxLines = 1, softWrap = false)
                }
            }

            OutlinedButton(
                onClick = {
                    val target = urlInput.trim()
                    if (target.isBlank()) return@OutlinedButton
                    MediaDownloadService.start(
                        context = context,
                        url = target,
                        title = preview?.title ?: "Transcript",
                        thumbnailUrl = preview?.thumbnailUrl,
                        audioOnly = false,
                        quality = "srt",
                        options = MediaDownloadOptions(
                            subtitleLang = subtitleLang,
                            subtitlesOnly = true
                        )
                    )
                    Toast.makeText(context, "Saving transcript (.srt + .txt) to Download/Caliber...", Toast.LENGTH_LONG).show()
                },
                enabled = urlInput.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Icon(Icons.Rounded.Description, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save Subtitles / Transcript Only (${subtitleLang.uppercase()})", maxLines = 1, softWrap = false)
            }

            OutlinedButton(
                onClick = {
                    val intent = Intent(context, com.example.YouTubeCookieLoginActivity::class.java)
                    context.startActivity(intent)
                },
                enabled = !isDownloading,
                modifier = Modifier.fillMaxWidth().height(46.dp)
            ) {
                Icon(Icons.Rounded.Login, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Sign in to YouTube (Auto Cookies)")
            }

            OutlinedButton(
                onClick = {
                    if (isUpdatingEngine) return@OutlinedButton
                    isUpdatingEngine = true
                    statusMsg = "Checking for download engine updates..."
                    isError = false
                    scope.launch {
                        val updater = (engine as? YoutubeDlMediaEngine) ?: YoutubeDlMediaEngine(context)
                        val res = updater.updateEngine()
                        isUpdatingEngine = false
                        val msg = res.fold(
                            onSuccess = { status ->
                                isError = false
                                status
                            },
                            onFailure = { err ->
                                isError = true
                                err.localizedMessage ?: "Engine update failed."
                            }
                        )
                        statusMsg = msg
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                },
                enabled = !isUpdatingEngine && !isDownloading,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("media_update_engine_btn")
            ) {
                if (isUpdatingEngine) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Updating Engine...")
                } else {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Update Engine")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { cookiesPickerLauncher.launch(arrayOf("text/plain", "*/*")) },
                    enabled = !isDownloading,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("media_import_cookies_btn")
                ) {
                    Icon(
                        if (cookiesLoaded) Icons.Rounded.VerifiedUser else Icons.Rounded.Key,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (cookiesLoaded) "Cookies Active" else "Import cookies.txt")
                }
                if (cookiesLoaded) {
                    TextButton(
                        onClick = {
                            YoutubeDlMediaEngine.clearCookies(context)
                            cookiesLoaded = false
                            statusMsg = "Cleared YouTube cookies."
                            isError = false
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Clear")
                    }
                }
                IconButton(
                    onClick = { showCookiesHelp = true },
                    modifier = Modifier.size(48.dp).testTag("media_cookies_help_btn")
                ) {
                    Icon(
                        Icons.Rounded.HelpOutline,
                        contentDescription = "cookies.txt guide",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (showCookiesHelp) {
                AlertDialog(
                    onDismissRequest = { showCookiesHelp = false },
                    title = { Text("YouTube Bot Check Fix") },
                    text = {
                        Text(
                            "If YouTube blocks anonymous downloads on your Wi-Fi:\n\n" +
                                "1. Try switching briefly to Mobile Data or tap Update Engine.\n" +
                                "2. Or export Netscape cookies.txt from YouTube in Chrome/Firefox (e.g. 'Get cookies.txt LOCALLY' extension).\n" +
                                "3. Tap Import cookies.txt and pick that file — Caliber stores it privately on your device only."
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { showCookiesHelp = false }) { Text("Got it") }
                    }
                )
            }
        } else if (activeTab == MediaStudioTab.DOWNLOADS) {
            DownloadsHistorySection(onOpenFrameGrabber = onOpenFrameGrabber)
        } else {
            // === TAB 3: FREE PUBLIC-DOMAIN VIDEO & AUDIO ARCHIVE (INTERNET ARCHIVE) ===
            if (statusMsg != null && !isDownloading) {
                Text(
                    statusMsg!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isError) MaterialTheme.colorScheme.error else SuccessDark
                )
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Public, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                    Text(
                        "Search & download free open-license videos and audio from Internet Archive — no API key, no server, no login.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ArchiveMediaType.entries.forEach { t ->
                    FilterChip(
                        selected = archiveType == t,
                        onClick = { archiveType = t },
                        label = { Text(t.label) },
                        leadingIcon = {
                            Icon(
                                if (t == ArchiveMediaType.VIDEO) Icons.Rounded.Movie else Icons.Rounded.MusicNote,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = archiveQuery,
                    onValueChange = { archiveQuery = it },
                    label = { Text("Search free ${archiveType.label.lowercase()}") },
                    placeholder = { Text("e.g. ocean waves, lofi, space") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("archive_search_input")
                )
                FilledTonalIconButton(
                    onClick = { loadArchive() },
                    modifier = Modifier.size(48.dp).testTag("archive_search_btn")
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search free archive")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OpenMediaArchiveClient.quickTopics.forEach { (label, query) ->
                    FilterChip(
                        selected = archiveTopic == query && archiveQuery.isBlank(),
                        onClick = {
                            archiveQuery = ""
                            archiveTopic = query
                        },
                        label = { Text(label) },
                        modifier = Modifier.height(48.dp)
                    )
                }
            }

            val sel = selectedArchiveItem
            if (sel != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sel.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(sel.creator, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            IconButton(onClick = { selectedArchiveItem = null }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close item")
                            }
                        }
                        if (loadingFiles) {
                            Box(modifier = Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            }
                        } else if (archiveFiles.isEmpty()) {
                            Text("No direct MP4/MP3 files available for this entry.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            archiveFiles.forEach { file ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(file.fileName, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${file.format}${if (file.sizeBytes > 0) " · ${MediaLinkEngine.formatBytes(file.sizeBytes)}" else ""}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                copyToClipboard(context, file.fileName, file.downloadUrl)
                                                statusMsg = "Copied direct file link!"
                                                isError = false
                                            }
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy file URL", modifier = Modifier.size(18.dp))
                                        }
                                        FilledTonalButton(
                                            onClick = { startEngineDownload(file.downloadUrl, forceAudioOnly = archiveType == ArchiveMediaType.AUDIO, q = quality.value) },
                                            enabled = !isDownloading,
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Save")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            when {
                loadingArchive -> {
                    Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                archiveError != null -> {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(archiveError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            OutlinedButton(onClick = { loadArchive() }, modifier = Modifier.height(48.dp)) {
                                Text("Retry")
                            }
                        }
                    }
                }
                archiveItems.isEmpty() -> {
                    Text(
                        "No free media found for that search. Try \"nature\" or \"music\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        archiveItems.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { item ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(
                                            if (selectedArchiveItem?.identifier == item.identifier) 2.dp else 1.dp,
                                            if (selectedArchiveItem?.identifier == item.identifier) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { selectedArchiveItem = item }
                                    ) {
                                        Column {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(16f / 10f)
                                                    .background(Color(0xFF1A1816)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                AsyncImage(
                                                    model = item.thumbUrl,
                                                    contentDescription = item.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color.Black.copy(alpha = 0.62f),
                                                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                                                ) {
                                                    Text(
                                                        if (item.mediaType == ArchiveMediaType.VIDEO) "VIDEO" else "AUDIO",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color.White,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    item.title,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    item.creator,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
