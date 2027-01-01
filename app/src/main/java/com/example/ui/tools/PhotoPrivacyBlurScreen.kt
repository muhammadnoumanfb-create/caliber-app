package com.example.ui.tools

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

private enum class CensorMode(val label: String) {
    PIXELATE("Pixelate"),
    BLACKOUT("Blackout Bar")
}

private data class NormBox(val left: Float, val top: Float, val right: Float, val bottom: Float)

@Composable
fun PhotoPrivacyBlurScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBmp by remember { mutableStateOf<Bitmap?>(null) }
    var boxes by remember { mutableStateOf<List<NormBox>>(emptyList()) }
    var dragStart by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var dragEnd by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var imgSize by remember { mutableStateOf(IntSize.Zero) }
    var mode by remember { mutableStateOf(CensorMode.PIXELATE) }
    var pixelSize by remember { mutableIntStateOf(24) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, b) }
                    val sample = maxOf(1, maxOf(b.outWidth, b.outHeight) / 1400)
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                    }
                }
                sourceBmp = bmp
                boxes = emptyList()
                statusMsg = "Drag over any face, phone number or address to hide it!"
            }
        }
    }

    val renderedBmp = remember(sourceBmp, boxes, dragStart, dragEnd, mode, pixelSize) {
        val src = sourceBmp ?: return@remember null
        val previewBoxes = boxes.toMutableList()
        if (dragStart != null && dragEnd != null) {
            val (x1, y1) = dragStart!!
            val (x2, y2) = dragEnd!!
            previewBoxes.add(NormBox(minOf(x1, x2), minOf(y1, y2), maxOf(x1, x2), maxOf(y1, y2)))
        }
        applyCensorBoxes(src, previewBoxes, mode, pixelSize)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Icon(Icons.Rounded.BlurOn, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (sourceBmp == null) "Pick Photo or Screenshot" else "Pick Another Photo")
        }

        if (sourceBmp != null) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CensorMode.entries.forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { mode = m },
                        label = { Text(m.label) }
                    )
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { if (boxes.isNotEmpty()) boxes = boxes.dropLast(1) }) {
                    Text("Undo")
                }
                TextButton(onClick = { boxes = emptyList() }) {
                    Text("Clear")
                }
            }

            renderedBmp?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Censored preview",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .onSizeChanged { imgSize = it }
                        .pointerInput(imgSize) {
                            detectDragGestures(
                                onDragStart = { off ->
                                    if (imgSize.width > 0 && imgSize.height > 0) {
                                        val nx = (off.x / imgSize.width).coerceIn(0f, 1f)
                                        val ny = (off.y / imgSize.height).coerceIn(0f, 1f)
                                        dragStart = nx to ny
                                        dragEnd = nx to ny
                                    }
                                },
                                onDrag = { change, _ ->
                                    if (imgSize.width > 0 && imgSize.height > 0) {
                                        val nx = (change.position.x / imgSize.width).coerceIn(0f, 1f)
                                        val ny = (change.position.y / imgSize.height).coerceIn(0f, 1f)
                                        dragEnd = nx to ny
                                    }
                                },
                                onDragEnd = {
                                    val s = dragStart
                                    val e = dragEnd
                                    if (s != null && e != null) {
                                        val box = NormBox(minOf(s.first, e.first), minOf(s.second, e.second), maxOf(s.first, e.first), maxOf(s.second, e.second))
                                        if (box.right - box.left > 0.015f && box.bottom - box.top > 0.015f) {
                                            boxes = boxes + box
                                        }
                                    }
                                    dragStart = null
                                    dragEnd = null
                                }
                            )
                        }
                )
            }

            Button(
                onClick = {
                    val out = renderedBmp ?: return@Button
                    scope.launch {
                        val res = withContext(Dispatchers.IO) { saveCensoredJpg(context, out) }
                        res.fold(
                            onSuccess = { name ->
                                statusMsg = "Saved censored photo to Pictures/Caliber/$name"
                                Toast.makeText(context, "Saved to Gallery!", Toast.LENGTH_LONG).show()
                            },
                            onFailure = { statusMsg = it.localizedMessage ?: "Save failed." }
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Rounded.Save, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save Clean Censored Photo")
            }
        }

        statusMsg?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = SuccessDark) }
    }
}

private fun applyCensorBoxes(src: Bitmap, boxes: List<NormBox>, mode: CensorMode, block: Int): Bitmap {
    val out = src.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(out)
    val paint = Paint()
    boxes.forEach { b ->
        val l = (b.left * out.width).toInt().coerceIn(0, out.width - 1)
        val t = (b.top * out.height).toInt().coerceIn(0, out.height - 1)
        val r = (b.right * out.width).toInt().coerceIn(l + 1, out.width)
        val bt = (b.bottom * out.height).toInt().coerceIn(t + 1, out.height)
        if (mode == CensorMode.BLACKOUT) {
            paint.color = Color.BLACK
            canvas.drawRect(Rect(l, t, r, bt), paint)
        } else {
            val crop = Bitmap.createBitmap(src, l, t, r - l, bt - t)
            val sw = maxOf(1, (r - l) / block)
            val sh = maxOf(1, (bt - t) / block)
            val tiny = Bitmap.createScaledBitmap(crop, sw, sh, true)
            val pix = Bitmap.createScaledBitmap(tiny, r - l, bt - t, false)
            canvas.drawBitmap(pix, l.toFloat(), t.toFloat(), null)
            crop.recycle()
            tiny.recycle()
            pix.recycle()
        }
    }
    return out
}

private fun saveCensoredJpg(context: Context, bmp: Bitmap): Result<String> = runCatching {
    val bytes = ByteArrayOutputStream().use { bos ->
        bmp.compress(Bitmap.CompressFormat.JPEG, 95, bos)
        bos.toByteArray()
    }
    val name = "Caliber_censored_${System.currentTimeMillis()}.jpg"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val vals = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Caliber")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val res = context.contentResolver
        val uri = res.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, vals) ?: error("Could not save.")
        res.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Could not write.")
        vals.clear()
        vals.put(MediaStore.MediaColumns.IS_PENDING, 0)
        res.update(uri, vals, null, null)
    } else {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Caliber").apply { mkdirs() }
        File(dir, name).writeBytes(bytes)
    }
    name
}
