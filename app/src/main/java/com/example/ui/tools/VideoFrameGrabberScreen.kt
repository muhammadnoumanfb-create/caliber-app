package com.example.ui.tools

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tools.VideoFrameGrabberEngine
import com.example.tools.VideoFrameInfo
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun VideoFrameGrabberScreen(
    initialVideoUri: String? = null,
    onConsumeInitialUri: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var videoInfo by remember { mutableStateOf<VideoFrameInfo?>(null) }
    var currentFrame by remember { mutableStateOf<Bitmap?>(null) }
    var positionUs by remember { mutableLongStateOf(0L) }
    var loadingInfo by remember { mutableStateOf(false) }
    var extractingFrame by remember { mutableStateOf(false) }
    var busyAction by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            videoUri = uri
            videoInfo = null
            currentFrame = null
            positionUs = 0L
            statusMsg = null
            isError = false
            loadingInfo = true
            scope.launch {
                val res = VideoFrameGrabberEngine.loadVideoInfo(context, uri)
                loadingInfo = false
                res.fold(
                    onSuccess = { info ->
                        videoInfo = info
                        val initialFrame = VideoFrameGrabberEngine.extractExactFrame(context, uri, 0L)
                        currentFrame = initialFrame
                    },
                    onFailure = { err ->
                        isError = true
                        statusMsg = err.localizedMessage ?: "Could not load video metadata."
                    }
                )
            }
        }
    }

    // Auto-load video handed off from Downloads -> "4K Frame" shortcut.
    // Launch on scope so clearing initialVideoUri doesn't cancel the in-flight load.
    LaunchedEffect(initialVideoUri) {
        val raw = initialVideoUri ?: return@LaunchedEffect
        val parsed = runCatching { Uri.parse(raw) }.getOrNull() ?: return@LaunchedEffect
        onConsumeInitialUri()
        scope.launch {
            videoUri = parsed
            videoInfo = null
            currentFrame = null
            positionUs = 0L
            statusMsg = null
            isError = false
            loadingInfo = true
            val res = VideoFrameGrabberEngine.loadVideoInfo(context, parsed)
            loadingInfo = false
            res.fold(
                onSuccess = { info ->
                    videoInfo = info
                    currentFrame = VideoFrameGrabberEngine.extractExactFrame(context, parsed, 0L)
                },
                onFailure = { err ->
                    isError = true
                    statusMsg = err.localizedMessage ?: "Could not load video metadata."
                }
            )
        }
    }

    // Debounced exact full-resolution frame extraction as the scrubber moves
    LaunchedEffect(videoUri, positionUs) {
        val uri = videoUri ?: return@LaunchedEffect
        if (videoInfo == null) return@LaunchedEffect
        delay(60L)
        extractingFrame = true
        val frame = VideoFrameGrabberEngine.extractExactFrame(context, uri, positionUs)
        if (frame != null) {
            currentFrame = frame
        }
        extractingFrame = false
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            },
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("frame_pick_video_btn")
        ) {
            Icon(Icons.Rounded.VideoFile, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (videoUri == null) "Pick Video (Up to 4K)" else "Pick Another Video")
        }

        if (loadingInfo) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text("Loading video timeline & thumbnails...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        val info = videoInfo
        if (info != null) {
            val frame = currentFrame
            val aspect = if (info.width > 0 && info.height > 0) {
                (info.width.toFloat() / info.height.toFloat()).coerceIn(0.6f, 2.2f)
            } else {
                16f / 9f
            }

            // Live Full-Res Frame Preview Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF141210),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().aspectRatio(aspect),
                    contentAlignment = Alignment.Center
                ) {
                    if (frame != null) {
                        Image(
                            bitmap = frame.asImageBitmap(),
                            contentDescription = "Extracted video frame",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        CircularProgressIndicator(color = Color.White)
                    }

                    // Resolution Chip
                    val resW = frame?.width ?: info.width
                    val resH = frame?.height ?: info.height
                    if (resW > 0 && resH > 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.Black.copy(alpha = 0.72f),
                            modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                        ) {
                            Text(
                                text = "$resW × $resH",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    if (extractingFrame) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(18.dp)
                        )
                    }

                    // Timestamp Chip
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                    ) {
                        Text(
                            text = VideoFrameGrabberEngine.formatTimestampMs(positionUs / 1000L),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Filmstrip + Precision Slider Scrubber
            val maxUs = (info.durationMs * 1000L).coerceAtLeast(1L)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Timeline Scrubber",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "${VideoFrameGrabberEngine.formatTimestampMs(positionUs / 1000L)} / ${VideoFrameGrabberEngine.formatTimestampMs(info.durationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1A1816)),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            info.thumbnails.forEach { thumb ->
                                Image(
                                    bitmap = thumb.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                            }
                        }
                        Slider(
                            value = (positionUs.toFloat() / maxUs.toFloat()).coerceIn(0f, 1f),
                            onValueChange = { frac ->
                                positionUs = (frac * maxUs.toFloat()).toLong().coerceIn(0L, maxUs)
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                        )
                    }

                    // -1 Frame / +1 Frame precision step controls (~30 fps = 33,333 us)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                positionUs = (positionUs - VideoFrameGrabberEngine.FRAME_STEP_US).coerceAtLeast(0L)
                            },
                            enabled = positionUs > 0L,
                            modifier = Modifier.weight(1f).height(46.dp).testTag("frame_prev_btn")
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("-1 Frame", maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = {
                                positionUs = (positionUs + VideoFrameGrabberEngine.FRAME_STEP_US).coerceAtMost(maxUs)
                            },
                            enabled = positionUs < maxUs,
                            modifier = Modifier.weight(1f).height(46.dp).testTag("frame_next_btn")
                        ) {
                            Text("+1 Frame", maxLines = 1, softWrap = false)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Rounded.SkipNext, null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Action Buttons: Save 4K PNG, Save JPG, Set as Wallpaper
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val bmp = currentFrame ?: return@Button
                        busyAction = true
                        scope.launch {
                            val res = VideoFrameGrabberEngine.saveFrameToGallery(context, bmp, "PNG")
                            busyAction = false
                            val msg = res.fold(
                                onSuccess = { f ->
                                    isError = false
                                    "Saved PNG (${f.name}) to Pictures/CaliberFrames"
                                },
                                onFailure = { err ->
                                    isError = true
                                    err.localizedMessage ?: "Failed to save PNG."
                                }
                            )
                            statusMsg = msg
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                    enabled = currentFrame != null && !busyAction,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("frame_save_png_btn")
                ) {
                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save 4K PNG", maxLines = 1, softWrap = false)
                }

                FilledTonalButton(
                    onClick = {
                        val bmp = currentFrame ?: return@FilledTonalButton
                        busyAction = true
                        scope.launch {
                            val res = VideoFrameGrabberEngine.saveFrameToGallery(context, bmp, "JPG")
                            busyAction = false
                            val msg = res.fold(
                                onSuccess = { f ->
                                    isError = false
                                    "Saved JPG (${f.name}) to Pictures/CaliberFrames"
                                },
                                onFailure = { err ->
                                    isError = true
                                    err.localizedMessage ?: "Failed to save JPG."
                                }
                            )
                            statusMsg = msg
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                    enabled = currentFrame != null && !busyAction,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("frame_save_jpg_btn")
                ) {
                    Icon(Icons.Rounded.Image, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save JPG", maxLines = 1, softWrap = false)
                }
            }

            OutlinedButton(
                onClick = {
                    val bmp = currentFrame ?: return@OutlinedButton
                    busyAction = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching {
                                WallpaperManager.getInstance(context.applicationContext).setBitmap(bmp)
                            }
                        }
                        busyAction = false
                        val msg = res.fold(
                            onSuccess = {
                                isError = false
                                "Wallpaper updated!"
                            },
                            onFailure = { err ->
                                isError = true
                                err.localizedMessage ?: "Could not set wallpaper."
                            }
                        )
                        statusMsg = msg
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                },
                enabled = currentFrame != null && !busyAction,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("frame_set_wallpaper_btn")
            ) {
                Icon(Icons.Rounded.Wallpaper, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Set as Wallpaper", maxLines = 1, softWrap = false)
            }
        } else if (!loadingInfo) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.BurstMode,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                    Text("Exact Frame Capture", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Pick any local video to scrub frame-by-frame, save full-res PNG/JPG to Gallery, or set any scene straight as your wallpaper.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        statusMsg?.let { msg ->
            Text(
                msg,
                style = MaterialTheme.typography.labelSmall,
                color = if (isError) MaterialTheme.colorScheme.error else SuccessDark
            )
        }
    }
}
