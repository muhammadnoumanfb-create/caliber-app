package com.example.ui.tools

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import com.example.tools.CreatorAndPrivacyEngines
import com.example.tools.MusicAndStudioEngines
import com.example.ui.components.*
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// === 4. PDF STUDIO (Photos + Notes -> Real Downloadable PDF!) ===
@Composable
fun PdfStudioScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("Caliber Document") }
    var notes by remember { mutableStateOf("Write notes, summaries, recipes, or attach photos below to build a crisp offline PDF.") }
    var photos by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var pageIdx by remember { mutableIntStateOf(0) }
    var isBusy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    val pageSizes = listOf("A4 (Standard)" to (595 to 842), "US Letter" to (612 to 792))

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(6)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    uris.mapNotNull { CreatorAndPrivacyEngines.decodeScaledBitmap(context, it, maxDim = 1200) }
                }
                photos = photos + loaded
                statusMsg = "Attached ${photos.size} photo(s)!"
                isError = false
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(title, { title = it }, "Document Title", singleLine = true)
        LabeledInputField(notes, { notes = it }, "Notes / Body Text", minLines = 4)

        SectionTitle("Page Size")
        SelectablePillRow(pageSizes.map { it.first }, pageIdx, { pageIdx = it })

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
                onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Photos (${photos.size})")
            }
            if (photos.isNotEmpty()) {
                OutlinedButton(
                    onClick = { photos = emptyList() },
                    modifier = Modifier.height(48.dp)
                ) { Text("Clear") }
            }
        }

        if (photos.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                photos.forEachIndexed { idx, bmp ->
                    Box {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "PDF photo ${idx + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(72.dp).clip(RoundedCornerShape(8.dp))
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    isBusy = true
                    scope.launch {
                        val (pw, ph) = pageSizes[pageIdx].second
                        val res = withContext(Dispatchers.IO) {
                            val bytes = MusicAndStudioEngines.buildPdfBytes(title, notes, photos, pw, ph)
                            MusicAndStudioEngines.savePdfToDownloads(context, bytes, title.ifBlank { "caliber_doc" })
                        }
                        isBusy = false
                        isError = res.isFailure
                        statusMsg = res.fold(
                            onSuccess = { "Downloaded PDF to Downloads/CaliberStudio ($it)" },
                            onFailure = { "PDF error: ${it.localizedMessage}" }
                        )
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.weight(1f).height(48.dp).testTag("pdf_download_btn")
            ) {
                Icon(Icons.Rounded.PictureAsPdf, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isBusy) "Building..." else "Download PDF")
            }
            OutlinedButton(
                onClick = {
                    isBusy = true
                    scope.launch {
                        val (pw, ph) = pageSizes[pageIdx].second
                        val res = withContext(Dispatchers.IO) {
                            val bytes = MusicAndStudioEngines.buildPdfBytes(title, notes, photos, pw, ph)
                            MusicAndStudioEngines.sharePdfFile(context, bytes, title.ifBlank { "caliber_doc" })
                        }
                        isBusy = false
                        if (res.isFailure) {
                            isError = true
                            statusMsg = "Share failed: ${res.exceptionOrNull()?.localizedMessage}"
                        }
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share PDF")
            }
        }

        if (statusMsg != null) {
            Text(statusMsg!!, style = MaterialTheme.typography.labelSmall, color = if (isError) MaterialTheme.colorScheme.error else SuccessDark)
        }
    }
}

// === 5. PHOTO COLLAGE MAKER (2–4 Photos -> HD PNG!) ===
@Composable
fun PhotoCollageScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var photos by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var layoutIdx by remember { mutableIntStateOf(3) }
    var gapPx by remember { mutableFloatStateOf(16f) }
    val bgPalette = listOf(
        AndroidColor.parseColor("#F6F3EC"),
        AndroidColor.WHITE,
        AndroidColor.parseColor("#161513"),
        AndroidColor.parseColor("#E04826"),
        AndroidColor.parseColor("#1E3A8A"),
    )
    var bgIdx by remember { mutableIntStateOf(0) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    val layout = MusicAndStudioEngines.CollageLayout.entries[layoutIdx]

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(4)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    uris.mapNotNull { CreatorAndPrivacyEngines.decodeScaledBitmap(context, it, maxDim = 900) }
                }
                photos = loaded
                layoutIdx = when (loaded.size) {
                    2 -> 0
                    3 -> 2
                    else -> 3
                }
                statusMsg = "Loaded ${loaded.size} photo(s)!"
                isError = false
            }
        }
    }

    val previewBmp = remember(photos, layoutIdx, gapPx.roundToInt(), bgIdx) {
        if (photos.isEmpty()) null
        else MusicAndStudioEngines.renderCollage(photos, layout, gapPx.roundToInt(), bgPalette[bgIdx], 640)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (previewBmp == null) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.GridView, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                    Text("Grid Photo Collage Maker", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Combine 2 to 4 photos into a crisp square HD collage with custom borders and export as PNG.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("collage_pick_btn")
                    ) {
                        Icon(Icons.Rounded.Collections, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pick 2–4 Photos")
                    }
                }
            }
        } else {
            Surface(
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth().aspectRatio(1f)
            ) {
                Image(bitmap = previewBmp.asImageBitmap(), contentDescription = "Collage preview", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }

            SelectablePillRow(
                options = MusicAndStudioEngines.CollageLayout.entries.map { it.label },
                selectedIndex = layoutIdx,
                onSelected = { layoutIdx = it }
            )
            FilledTonalButton(
                onClick = {
                    layoutIdx = when (photos.size) {
                        2 -> if (layoutIdx == 0) 1 else 0
                        3 -> 2
                        else -> 3
                    }
                    gapPx = 14f
                    bgIdx = 0
                    statusMsg = "Auto Layout applied for ${photos.size} photo(s)!"
                },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("collage_auto_btn")
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Auto Best Layout & Frame")
            }

            Text("Border Gap: ${gapPx.roundToInt()} px", style = MaterialTheme.typography.labelSmall)
            Slider(value = gapPx, onValueChange = { gapPx = it }, valueRange = 0f..48f)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Frame:", style = MaterialTheme.typography.labelSmall)
                bgPalette.forEachIndexed { idx, col ->
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(col))
                            .border(if (bgIdx == idx) 3.dp else 1.dp, if (bgIdx == idx) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable { bgIdx = idx }
                    )
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.height(48.dp)) {
                    Text("Change")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                val hd = MusicAndStudioEngines.renderCollage(photos, layout, gapPx.roundToInt(), bgPalette[bgIdx], 1080)
                                CreatorAndPrivacyEngines.saveBitmapToGallery(context, hd, "Caliber_Collage", Bitmap.CompressFormat.PNG, 100)
                            }
                            isError = res.isFailure
                            statusMsg = res.fold(
                                onSuccess = { "Downloaded HD collage to Pictures/CaliberStudio ($it)" },
                                onFailure = { "Save failed: ${it.localizedMessage}" }
                            )
                        }
                    },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("collage_save_btn")
                ) {
                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Download PNG")
                }
                OutlinedButton(
                    onClick = {
                        val hd = MusicAndStudioEngines.renderCollage(photos, layout, gapPx.roundToInt(), bgPalette[bgIdx], 1080)
                        val res = CreatorAndPrivacyEngines.shareBitmapToApps(context, hd, "Caliber_Collage", "Share Collage")
                        if (res.isFailure) {
                            isError = true
                            statusMsg = "Share failed: ${res.exceptionOrNull()?.localizedMessage}"
                        }
                    },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
            }

            if (statusMsg != null) {
                Text(statusMsg!!, style = MaterialTheme.typography.labelSmall, color = if (isError) MaterialTheme.colorScheme.error else SuccessDark)
            }
        }
    }
}
