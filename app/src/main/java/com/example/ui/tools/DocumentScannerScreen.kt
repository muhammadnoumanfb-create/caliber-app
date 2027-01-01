package com.example.ui.tools

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

private enum class ScanFilterMode(val label: String) {
    MAGIC_BW("Magic B&W"),
    COLOR_BOOST("Sharp Color"),
    ORIGINAL("Original")
}

@Composable
fun DocumentScannerScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var uris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var filterMode by remember { mutableStateOf(ScanFilterMode.MAGIC_BW) }
    var previewBmp by remember { mutableStateOf<Bitmap?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(12)
    ) { picked ->
        if (picked.isNotEmpty()) {
            uris = picked
            statusMsg = "${picked.size} page(s) selected."
        }
    }

    LaunchedEffect(uris, filterMode) {
        val first = uris.firstOrNull() ?: return@LaunchedEffect
        previewBmp = withContext(Dispatchers.IO) {
            loadAndEnhanceBitmap(context, first, filterMode, 960)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            enabled = !isExporting,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Icon(Icons.Rounded.DocumentScanner, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (uris.isEmpty()) "Pick Document Photos (up to 12)" else "Pick Pages Again (${uris.size})")
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ScanFilterMode.entries.forEach { m ->
                FilterChip(
                    selected = filterMode == m,
                    onClick = { filterMode = m },
                    label = { Text(m.label, maxLines = 1, softWrap = false) }
                )
            }
        }

        previewBmp?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Enhanced document preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(12.dp))
            )
        }

        Button(
            onClick = {
                isExporting = true
                statusMsg = "Building crisp A4 PDF..."
                scope.launch {
                    val res = withContext(Dispatchers.IO) { exportScanPdf(context, uris, filterMode) }
                    isExporting = false
                    res.fold(
                        onSuccess = { name ->
                            statusMsg = "Saved ${uris.size}-page scan to Download/Caliber/$name"
                            Toast.makeText(context, "Scanned PDF saved!", Toast.LENGTH_LONG).show()
                        },
                        onFailure = { err ->
                            statusMsg = err.localizedMessage ?: "PDF export failed."
                        }
                    )
                }
            },
            enabled = uris.isNotEmpty() && !isExporting,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            if (isExporting) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(8.dp))
                Text("Exporting PDF...")
            } else {
                Icon(Icons.Rounded.PictureAsPdf, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save Crisp A4 PDF (${uris.size} page${if (uris.size == 1) "" else "s"})")
            }
        }

        statusMsg?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = SuccessDark) }
    }
}

private fun loadAndEnhanceBitmap(context: Context, uri: Uri, mode: ScanFilterMode, maxDim: Int): Bitmap? {
    val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, optsBounds) }
    val sample = maxOf(1, maxOf(optsBounds.outWidth, optsBounds.outHeight) / maxDim)
    val raw = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null

    if (mode == ScanFilterMode.ORIGINAL) return raw

    val out = Bitmap.createBitmap(raw.width, raw.height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val cm = if (mode == ScanFilterMode.MAGIC_BW) {
        val bw = ColorMatrix().apply { setSaturation(0f) }
        val contrast = 1.65f
        val shift = (-0.5f * contrast + 0.5f) * 255f + 22f
        val cMat = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, shift,
                0f, contrast, 0f, 0f, shift,
                0f, 0f, contrast, 0f, shift,
                0f, 0f, 0f, 1f, 0f
            )
        )
        bw.postConcat(cMat)
        bw
    } else {
        ColorMatrix().apply {
            setSaturation(1.18f)
            val c = 1.25f
            val s = (-0.5f * c + 0.5f) * 255f + 10f
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, s,
                        0f, c, 0f, 0f, s,
                        0f, 0f, c, 0f, s,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
    }
    paint.colorFilter = ColorMatrixColorFilter(cm)
    canvas.drawBitmap(raw, 0f, 0f, paint)
    raw.recycle()
    return out
}

private fun exportScanPdf(context: Context, uris: List<Uri>, mode: ScanFilterMode): Result<String> = runCatching {
    val pdf = PdfDocument()
    val pageW = 595
    val pageH = 842
    uris.forEachIndexed { idx, uri ->
        val bmp = loadAndEnhanceBitmap(context, uri, mode, 1400) ?: return@forEachIndexed
        val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
        val page = pdf.startPage(pageInfo)
        val c = page.canvas
        c.drawColor(android.graphics.Color.WHITE)
        val scale = minOf((pageW - 36f) / bmp.width, (pageH - 36f) / bmp.height)
        val dw = bmp.width * scale
        val dh = bmp.height * scale
        val left = (pageW - dw) / 2f
        val top = (pageH - dh) / 2f
        c.drawBitmap(bmp, null, android.graphics.RectF(left, top, left + dw, top + dh), null)
        pdf.finishPage(page)
        bmp.recycle()
    }
    val bos = ByteArrayOutputStream()
    pdf.writeTo(bos)
    pdf.close()
    val bytes = bos.toByteArray()
    val name = "Caliber_Scan_${System.currentTimeMillis()}.pdf"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val vals = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Caliber")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val res = context.contentResolver
        val outUri = res.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, vals) ?: error("Could not create PDF.")
        res.openOutputStream(outUri)?.use { it.write(bytes) } ?: error("Could not write PDF.")
        vals.clear()
        vals.put(MediaStore.MediaColumns.IS_PENDING, 0)
        res.update(outUri, vals, null, null)
    } else {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Caliber").apply { mkdirs() }
        FileOutputStream(File(dir, name)).use { it.write(bytes) }
    }
    name
}
