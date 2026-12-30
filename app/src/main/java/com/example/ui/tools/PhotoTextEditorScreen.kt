package com.example.ui.tools

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.Rect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.tools.CreatorAndPrivacyEngines
import com.example.tools.PhotoTextEditorEngine
import com.example.tools.TextAlignMode
import com.example.tools.TextFontStyle
import com.example.tools.TextRegion
import com.example.ui.components.*
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun PhotoTextEditorScreen(onSave: (String, String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var editedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var regions by remember { mutableStateOf<List<TextRegion>>(emptyList()) }
    var selectedRegionId by remember { mutableStateOf<Int?>(null) }
    var showBoxes by remember { mutableStateOf(true) }
    var showOriginal by remember { mutableStateOf(false) }
    var isScanning by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var imageViewSize by remember { mutableStateOf(IntSize.Zero) }
    var showAddBoxDialog by remember { mutableStateOf(false) }

    fun rebuildPreview(src: Bitmap, updated: List<TextRegion>) {
        scope.launch {
            val out = withContext(Dispatchers.Default) {
                PhotoTextEditorEngine.renderEditedBitmap(src, updated)
            }
            editedBitmap = out
        }
    }

    fun updateRegion(id: Int, transform: (TextRegion) -> TextRegion) {
        val src = sourceBitmap ?: return
        val next = regions.map { if (it.id == id) transform(it) else it }
        regions = next
        rebuildPreview(src, next)
    }

    fun loadAndScanBitmap(bmp: Bitmap) {
        sourceBitmap = bmp
        editedBitmap = bmp
        regions = emptyList()
        selectedRegionId = null
        showOriginal = false
        showBoxes = true
        isScanning = true
        isError = false
        statusMsg = "Scanning text on device..."
        scope.launch {
            val result = PhotoTextEditorEngine.detectTextRegions(bmp)
            isScanning = false
            result.onSuccess { detected ->
                regions = detected
                statusMsg = if (detected.isEmpty()) {
                    "No text detected automatically — tap + Add Text Box to edit manually."
                } else {
                    "Found ${detected.size} text line${if (detected.size == 1) "" else "s"} — tap any box on the photo to edit or copy."
                }
            }.onFailure { err ->
                isError = true
                statusMsg = "Scan failed: ${err.localizedMessage ?: "Try another photo"}"
            }
        }
    }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                statusMsg = "Loading photo..."
                val bmp = withContext(Dispatchers.IO) {
                    CreatorAndPrivacyEngines.decodeScaledBitmap(context, uri, maxDim = 1600)
                }
                if (bmp != null) {
                    loadAndScanBitmap(bmp)
                } else {
                    isError = true
                    statusMsg = "Couldn't open that image. Please try a JPG or PNG."
                }
            }
        }
    }

    val selectedRegion = regions.firstOrNull { it.id == selectedRegionId }
    val allTextCombined = remember(regions) {
        regions.filter { !it.isDeleted }.joinToString("\n") { it.editedText }
    }
    val modifiedCount = remember(regions) { regions.count { it.isModified } }

    val colorSwatches = remember {
        listOf(
            null to "Auto",
            AndroidColor.rgb(22, 21, 19) to "Ink",
            AndroidColor.WHITE to "White",
            AndroidColor.rgb(224, 72, 38) to "Red",
            AndroidColor.rgb(29, 78, 216) to "Blue",
            AndroidColor.rgb(21, 128, 61) to "Green",
            AndroidColor.rgb(234, 179, 8) to "Yellow",
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // === EMPTY STATE ===
        if (sourceBitmap == null) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.DocumentScanner,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Text(
                        "Edit or Copy Text Inside Any Photo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Detects every text line offline, copies it in 1 tap, or lets you edit words right inside the image while keeping the rest of the photo unchanged.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Button(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ocr_pick_photo_btn")
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Upload Photo")
                    }
                    TextButton(
                        onClick = { loadAndScanBitmap(PhotoTextEditorEngine.createSamplePosterBitmap()) },
                        modifier = Modifier.height(48.dp).testTag("ocr_try_sample_btn")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Try with sample image")
                    }
                }
            }
        } else {
            val activeBmp = (if (showOriginal) sourceBitmap else editedBitmap) ?: sourceBitmap!!
            val aspect = (activeBmp.width.toFloat() / activeBmp.height.toFloat()).coerceIn(0.6f, 2.2f)

            // === INTERACTIVE IMAGE CANVAS ===
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspect)
                        .clip(MaterialTheme.shapes.large)
                        .onSizeChanged { imageViewSize = it }
                        .pointerInput(regions, showBoxes, activeBmp.width, activeBmp.height, imageViewSize) {
                            detectTapGestures { tap ->
                                if (imageViewSize.width <= 0 || imageViewSize.height <= 0) return@detectTapGestures
                                val scale = min(
                                    imageViewSize.width.toFloat() / activeBmp.width,
                                    imageViewSize.height.toFloat() / activeBmp.height
                                )
                                val offX = (imageViewSize.width - activeBmp.width * scale) / 2f
                                val offY = (imageViewSize.height - activeBmp.height * scale) / 2f
                                val bx = (tap.x - offX) / scale
                                val by = (tap.y - offY) / scale
                                val hit = regions.firstOrNull { r ->
                                    bx >= r.bounds.left - 12 && bx <= r.bounds.right + 12 &&
                                        by >= r.bounds.top - 12 && by <= r.bounds.bottom + 12
                                }
                                selectedRegionId = hit?.id
                            }
                        }
                ) {
                    Image(
                        bitmap = activeBmp.asImageBitmap(),
                        contentDescription = "Uploaded photo with editable text overlays",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                drawContent()
                                if (showBoxes && !showOriginal && regions.isNotEmpty()) {
                                    val scale = min(
                                        size.width / activeBmp.width,
                                        size.height / activeBmp.height
                                    )
                                    val offX = (size.width - activeBmp.width * scale) / 2f
                                    val offY = (size.height - activeBmp.height * scale) / 2f
                                    regions.forEach { r ->
                                        val isSel = r.id == selectedRegionId
                                        val strokeColor = when {
                                            isSel -> Color(0xFFE04826)
                                            r.isModified -> Color(0xFF16A34A)
                                            else -> Color(0xFF38BDF8)
                                        }
                                        val left = offX + r.bounds.left * scale
                                        val top = offY + r.bounds.top * scale
                                        val w = r.bounds.width() * scale
                                        val h = r.bounds.height() * scale
                                        drawRect(
                                            color = strokeColor.copy(alpha = if (isSel) 0.16f else 0.06f),
                                            topLeft = Offset(left, top),
                                            size = Size(w, h)
                                        )
                                        drawRect(
                                            color = strokeColor,
                                            topLeft = Offset(left, top),
                                            size = Size(w, h),
                                            style = Stroke(width = if (isSel) 4f else 2f)
                                        )
                                    }
                                }
                            }
                    )
                    if (isScanning) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.35f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = Color.White)
                        }
                    }
                }
            }

            // === VIEW CONTROLS ROW ===
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = showBoxes,
                    onClick = { showBoxes = !showBoxes },
                    label = { Text(if (showBoxes) "Boxes On" else "Boxes Off") },
                    leadingIcon = { Icon(Icons.Rounded.SelectAll, null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.height(48.dp)
                )
                FilterChip(
                    selected = showOriginal,
                    onClick = { showOriginal = !showOriginal },
                    label = { Text(if (showOriginal) "Original" else "Compare") },
                    leadingIcon = { Icon(Icons.Rounded.Compare, null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.height(48.dp)
                )
                FilterChip(
                    selected = false,
                    onClick = { showAddBoxDialog = true },
                    label = { Text("+ Text Box") },
                    modifier = Modifier.height(48.dp).testTag("ocr_add_box_btn")
                )
                FilterChip(
                    selected = false,
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    label = { Text("New Photo") },
                    leadingIcon = { Icon(Icons.Rounded.PhotoLibrary, null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.height(48.dp)
                )
            }

            // === ACTION BUTTONS: SAVE HD / SHARE / COPY ALL ===
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val bmp = editedBitmap ?: return@Button
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                CreatorAndPrivacyEngines.saveBitmapToGallery(
                                    context,
                                    bmp,
                                    "caliber_edited_text",
                                    Bitmap.CompressFormat.PNG,
                                    100
                                )
                            }
                            isError = res.isFailure
                            statusMsg = res.fold(
                                onSuccess = { "Saved HD PNG to Pictures/CaliberStudio ($it)" },
                                onFailure = { "Save failed: ${it.localizedMessage}" }
                            )
                        }
                    },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("ocr_save_png_btn")
                ) {
                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save PNG")
                }
                OutlinedButton(
                    onClick = {
                        val bmp = editedBitmap ?: return@OutlinedButton
                        val res = CreatorAndPrivacyEngines.shareBitmapToApps(
                            context,
                            bmp,
                            "caliber_edited_text",
                            "Share Edited Photo"
                        )
                        if (res.isFailure) {
                            isError = true
                            statusMsg = "Share failed: ${res.exceptionOrNull()?.localizedMessage}"
                        }
                    },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("ocr_share_btn")
                ) {
                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
            }

            if (statusMsg != null) {
                Text(
                    text = statusMsg!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isError) MaterialTheme.colorScheme.error else SuccessDark
                )
            }

            // === SELECTED REGION EDITOR CARD ===
            if (selectedRegion != null) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Edit Selected Text",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(
                                    onClick = { copyToClipboard(context, "Image Text", selectedRegion.editedText) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy line", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { selectedRegionId = null },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Close editor", modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        OutlinedTextField(
                            value = selectedRegion.editedText,
                            onValueChange = { txt ->
                                updateRegion(selectedRegion.id) { it.copy(editedText = txt, isDeleted = false) }
                            },
                            label = { Text("Replacement text") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("ocr_region_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            FilledTonalButton(
                                onClick = {
                                    updateRegion(selectedRegion.id) {
                                        it.copy(
                                            isDeleted = false,
                                            customFgColor = null,
                                            customBgColor = null,
                                            fontStyle = TextFontStyle.AUTO,
                                            align = TextAlignMode.LEFT,
                                            sizeScale = 1f,
                                            useSmoothPatch = true
                                        )
                                    }
                                    statusMsg = "Auto-matched style & background blend to original photo!"
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("ocr_auto_match_btn")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Auto Match")
                            }
                            OutlinedButton(
                                onClick = {
                                    updateRegion(selectedRegion.id) { it.copy(isDeleted = !it.isDeleted) }
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(
                                    if (selectedRegion.isDeleted) Icons.Rounded.RestoreFromTrash else Icons.Rounded.AutoFixOff,
                                    null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (selectedRegion.isDeleted) "Restore" else "Erase")
                            }
                            TextButton(
                                onClick = {
                                    updateRegion(selectedRegion.id) {
                                        it.copy(
                                            editedText = it.originalText,
                                            isDeleted = false,
                                            customFgColor = null,
                                            customBgColor = null,
                                            fontStyle = TextFontStyle.AUTO,
                                            align = TextAlignMode.LEFT,
                                            sizeScale = 1f,
                                            useSmoothPatch = true
                                        )
                                    }
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Reset")
                            }
                        }

                        SectionTitle("Font Style")
                        val styleLabels = remember { TextFontStyle.entries.map { it.label } }
                        SelectablePillRow(
                            options = styleLabels,
                            selectedIndex = TextFontStyle.entries.indexOf(selectedRegion.fontStyle),
                            onSelected = { idx ->
                                updateRegion(selectedRegion.id) { it.copy(fontStyle = TextFontStyle.entries[idx]) }
                            }
                        )

                        SectionTitle("Text Align")
                        val alignLabels = remember { TextAlignMode.entries.map { it.label } }
                        SelectablePillRow(
                            options = alignLabels,
                            selectedIndex = TextAlignMode.entries.indexOf(selectedRegion.align),
                            onSelected = { idx ->
                                updateRegion(selectedRegion.id) { it.copy(align = TextAlignMode.entries[idx]) }
                            }
                        )

                        Text(
                            "Text Size: ${(selectedRegion.sizeScale * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Slider(
                            value = selectedRegion.sizeScale,
                            onValueChange = { scale ->
                                updateRegion(selectedRegion.id) { it.copy(sizeScale = scale) }
                            },
                            valueRange = 0.6f..1.5f
                        )

                        SectionTitle("Text Color")
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            colorSwatches.forEach { (colInt, label) ->
                                val isChosen = selectedRegion.customFgColor == colInt
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(if (colInt != null) Color(colInt) else Color(selectedRegion.fgColor))
                                        .border(
                                            width = if (isChosen) 3.dp else 1.dp,
                                            color = if (isChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            updateRegion(selectedRegion.id) { it.copy(customFgColor = colInt) }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (colInt == null) {
                                        Text(
                                            "A",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selectedRegion.fgColor == AndroidColor.WHITE) Color.Black else Color.White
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
                                Text("Smooth background blend", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text("Edges blend into gradients & paper", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = selectedRegion.useSmoothPatch,
                                onCheckedChange = { checked ->
                                    updateRegion(selectedRegion.id) { it.copy(useSmoothPatch = checked) }
                                }
                            )
                        }
                    }
                }
            }

            // === DETECTED TEXT LIST ===
            if (regions.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionTitle("Detected Text (${regions.size}${if (modifiedCount > 0) " · $modifiedCount edited" else ""})")
                    TextButton(
                        onClick = {
                            copyToClipboard(context, "All Image Text", allTextCombined)
                            statusMsg = "Copied all ${regions.size} text lines!"
                        },
                        modifier = Modifier.height(48.dp).testTag("ocr_copy_all_btn")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy All")
                    }
                }

                regions.forEach { region ->
                    val isSelected = region.id == selectedRegionId
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            if (isSelected) 1.5.dp else 1.dp,
                            when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                region.isModified -> SuccessDark.copy(alpha = 0.6f)
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { selectedRegionId = region.id }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (region.isDeleted) "(Erased)" else region.editedText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (region.isDeleted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                )
                                if (region.isModified && !region.isDeleted) {
                                    Text(
                                        text = "Was: ${region.originalText}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (region.isModified) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (region.isDeleted) MaterialTheme.colorScheme.error.copy(alpha = 0.14f) else SuccessDark.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = if (region.isDeleted) "ERASED" else "EDITED",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (region.isDeleted) MaterialTheme.colorScheme.error else SuccessDark,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { copyToClipboard(context, "Image Text", region.editedText) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy text", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                ResultOutputCard(
                    title = "Extracted Full Text",
                    value = allTextCombined,
                    onSaveSnippet = onSave
                )
            }
        }
    }

    // === ADD MANUAL TEXT BOX DIALOG ===
    if (showAddBoxDialog && sourceBitmap != null) {
        val src = sourceBitmap!!
        var newText by remember { mutableStateOf("NEW TEXT") }
        var posX by remember { mutableFloatStateOf(0.15f) }
        var posY by remember { mutableFloatStateOf(0.42f) }
        var boxW by remember { mutableFloatStateOf(0.55f) }
        var boxH by remember { mutableFloatStateOf(0.10f) }

        AlertDialog(
            onDismissRequest = { showAddBoxDialog = false },
            title = { Text("Add Text Box") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newText,
                        onValueChange = { newText = it },
                        label = { Text("Text") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Horizontal X: ${(posX * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = posX, onValueChange = { posX = it }, valueRange = 0f..0.8f)
                    Text("Vertical Y: ${(posY * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = posY, onValueChange = { posY = it }, valueRange = 0f..0.88f)
                    Text("Width: ${(boxW * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(value = boxW, onValueChange = { boxW = it }, valueRange = 0.15f..0.95f)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val left = (posX * src.width).roundToInt().coerceIn(0, src.width - 10)
                    val top = (posY * src.height).roundToInt().coerceIn(0, src.height - 10)
                    val right = (left + boxW * src.width).roundToInt().coerceIn(left + 10, src.width)
                    val bottom = (top + boxH * src.height).roundToInt().coerceIn(top + 10, src.height)
                    val rect = Rect(left, top, right, bottom)
                    val colors = PhotoTextEditorEngine.analyzeRegionColors(src, rect)
                    val nextId = (regions.maxOfOrNull { it.id } ?: 0) + 1
                    val manual = TextRegion(
                        id = nextId,
                        originalText = newText,
                        editedText = newText,
                        bounds = rect,
                        bgColor = colors.bgColor,
                        fgColor = colors.fgColor,
                        detectedBold = true,
                        isManual = true,
                        customBgColor = null
                    )
                    val updated = regions + manual
                    regions = updated
                    selectedRegionId = nextId
                    rebuildPreview(src, updated)
                    showAddBoxDialog = false
                }) { Text("Place") }
            },
            dismissButton = {
                TextButton(onClick = { showAddBoxDialog = false }) { Text("Cancel") }
            }
        )
    }
}
