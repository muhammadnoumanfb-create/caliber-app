package com.example.ui.tools

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Geocoder
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.tools.MediaLinkEngine
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class PhotoMetaReport(
    val preview: Bitmap?,
    val sections: List<Pair<String, List<Pair<String, String>>>>,
    val gpsLat: Double?,
    val gpsLon: Double?,
    val placeName: String?,
    val rawSummary: String
)

@Composable
fun PhotoMetadataInspectorScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var report by remember { mutableStateOf<PhotoMetaReport?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var hasMediaLocPerm by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_MEDIA_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMediaLocPerm = granted
        val existing = selectedUri
        if (granted && existing != null) {
            isLoading = true
            scope.launch {
                val res = withContext(Dispatchers.IO) { runCatching { inspectPhotoMetadata(context, existing) } }
                isLoading = false
                res.onSuccess { report = it }
            }
        }
    }

    // Use OpenDocument instead of PickVisualMedia because Android 13's Photo Picker
    // intentionally strips GPS location EXIF even when ACCESS_MEDIA_LOCATION is granted!
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            report = null
            statusMsg = null
            isError = false
            isLoading = true
            scope.launch {
                val res = withContext(Dispatchers.IO) { runCatching { inspectPhotoMetadata(context, uri) } }
                isLoading = false
                res.fold(
                    onSuccess = { report = it },
                    onFailure = { err ->
                        isError = true
                        statusMsg = err.localizedMessage ?: "Could not read image metadata."
                    }
                )
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!hasMediaLocPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.LocationOn, null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        "Grant Media Location access so Android doesn't hide GPS coordinates.",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { permLauncher.launch(Manifest.permission.ACCESS_MEDIA_LOCATION) }) {
                        Text("Allow")
                    }
                }
            }
        }

        Button(
            onClick = {
                if (!hasMediaLocPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    permLauncher.launch(Manifest.permission.ACCESS_MEDIA_LOCATION)
                }
                picker.launch(arrayOf("image/*"))
            },
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Icon(Icons.Rounded.ImageSearch, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (selectedUri == null) "Pick Original Photo (Full EXIF & GPS)" else "Inspect Another Photo")
        }

        Text(
            "Note: Original camera photos keep full GPS & shot time. WhatsApp, Instagram & downloaded screenshots strip location data when saved.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (isLoading) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Text("Analyzing EXIF, GPS & camera tags...", style = MaterialTheme.typography.bodySmall)
            }
        }

        report?.let { r ->
            r.preview?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Selected photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(14.dp))
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Photo Metadata", r.rawSummary))
                        Toast.makeText(context, "Full metadata copied!", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy Report", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = {
                        val uri = selectedUri ?: return@OutlinedButton
                        scope.launch {
                            val cleaned = withContext(Dispatchers.IO) { stripExifAndSave(context, uri) }
                            cleaned.fold(
                                onSuccess = { name ->
                                    isError = false
                                    statusMsg = "Saved clean copy (no GPS/EXIF) to Pictures/Caliber/$name"
                                    Toast.makeText(context, "Metadata stripped & saved!", Toast.LENGTH_LONG).show()
                                },
                                onFailure = { err ->
                                    isError = true
                                    statusMsg = err.localizedMessage ?: "Failed to strip metadata."
                                }
                            )
                        }
                    },
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Icon(Icons.Rounded.PrivacyTip, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Strip EXIF", maxLines = 1, softWrap = false)
                }
            }

            if (r.gpsLat != null && r.gpsLon != null) {
                Button(
                    onClick = {
                        val geo = Uri.parse("geo:${r.gpsLat},${r.gpsLon}?q=${r.gpsLat},${r.gpsLon}(Photo+Location)")
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, geo)) }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.LocationOn, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Location in Maps (${"%.5f".format(r.gpsLat)}, ${"%.5f".format(r.gpsLon)})")
                }
            }

            r.sections.forEach { (sectionTitle, rows) ->
                if (rows.isNotEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(sectionTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            rows.forEach { (k, v) ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(k, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.40f))
                                    Text(
                                        v,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(0.60f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        statusMsg?.let { msg ->
            Text(msg, style = MaterialTheme.typography.labelMedium, color = if (isError) MaterialTheme.colorScheme.error else SuccessDark)
        }
    }
}

private fun openOriginalStream(context: Context, uri: Uri) = run {
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val permGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_MEDIA_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (permGranted) {
            val origTry = runCatching {
                val origUri = MediaStore.setRequireOriginal(uri)
                resolver.openInputStream(origUri)
            }.getOrNull()
            if (origTry != null) return@run origTry
        }
    }
    resolver.openInputStream(uri)
}

@Suppress("DEPRECATION")
private fun reverseGeocode(context: Context, lat: Double, lon: Double): String? = runCatching {
    if (!Geocoder.isPresent()) return null
    val list = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)
    val a = list?.firstOrNull() ?: return null
    listOfNotNull(
        a.getAddressLine(0)
            ?: listOfNotNull(a.subLocality, a.locality, a.adminArea, a.countryName).joinToString(", ").takeIf { it.isNotBlank() }
    ).firstOrNull()
}.getOrNull()

private fun inspectPhotoMetadata(context: Context, uri: Uri): PhotoMetaReport {
    val resolver = context.contentResolver
    var fileName = "Unknown"
    var fileSize = -1L
    var lastMod = 0L
    val mime = resolver.getType(uri) ?: "image/*"

    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            fileName = c.getString(0) ?: fileName
            if (!c.isNull(1)) fileSize = c.getLong(1)
        }
    }
    runCatching {
        resolver.query(uri, arrayOf(MediaStore.MediaColumns.DATE_MODIFIED), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) lastMod = c.getLong(0) * 1000L
        }
    }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val width = bounds.outWidth
    val height = bounds.outHeight
    val mp = if (width > 0 && height > 0) "%.2f MP".format((width.toLong() * height) / 1_000_000.0) else "—"

    val thumbOpts = BitmapFactory.Options().apply {
        inSampleSize = maxOf(1, maxOf(width, height) / 720)
    }
    val preview = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, thumbOpts) }

    val fileRows = mutableListOf(
        "File Name" to fileName,
        "Format / MIME" to mime,
        "File Size" to if (fileSize >= 0L) "${MediaLinkEngine.formatBytes(fileSize)} ($fileSize B)" else "Unknown",
        "Dimensions" to if (width > 0 && height > 0) "$width × $height px ($mp)" else "Unknown",
        "Aspect Ratio" to if (width > 0 && height > 0) aspectLabel(width, height) else "—"
    )
    if (lastMod > 0L) {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(lastMod))
        fileRows.add("File Modified" to fmt)
    }

    val dateRows = mutableListOf<Pair<String, String>>()
    val cameraRows = mutableListOf<Pair<String, String>>()
    val exposureRows = mutableListOf<Pair<String, String>>()
    val gpsRows = mutableListOf<Pair<String, String>>()
    var lat: Double? = null
    var lon: Double? = null
    var place: String? = null

    openOriginalStream(context, uri)?.use { stream ->
        val exif = ExifInterface(stream)
        fun addIf(list: MutableList<Pair<String, String>>, label: String, tag: String, suffix: String = "") {
            exif.getAttribute(tag)?.takeIf { it.isNotBlank() && it != "null" }?.let {
                list.add(label to "$it$suffix")
            }
        }
        addIf(dateRows, "Date Shot", ExifInterface.TAG_DATETIME_ORIGINAL)
        addIf(dateRows, "Date Digitized", ExifInterface.TAG_DATETIME_DIGITIZED)
        addIf(dateRows, "Date Modified", ExifInterface.TAG_DATETIME)
        addIf(dateRows, "Sub-Second", ExifInterface.TAG_SUBSEC_TIME_ORIGINAL)
        addIf(dateRows, "UTC Offset", "OffsetTimeOriginal")

        addIf(cameraRows, "Device Make", ExifInterface.TAG_MAKE)
        addIf(cameraRows, "Device Model", ExifInterface.TAG_MODEL)
        addIf(cameraRows, "Software / App", ExifInterface.TAG_SOFTWARE)
        addIf(cameraRows, "Orientation", ExifInterface.TAG_ORIENTATION)
        addIf(cameraRows, "Color Space", ExifInterface.TAG_COLOR_SPACE)
        addIf(cameraRows, "X Resolution", ExifInterface.TAG_X_RESOLUTION)
        addIf(cameraRows, "Y Resolution", ExifInterface.TAG_Y_RESOLUTION)
        addIf(cameraRows, "Copyright", ExifInterface.TAG_COPYRIGHT)
        addIf(cameraRows, "Artist / Author", ExifInterface.TAG_ARTIST)

        addIf(exposureRows, "Aperture", ExifInterface.TAG_F_NUMBER)
        addIf(exposureRows, "Shutter Speed", ExifInterface.TAG_EXPOSURE_TIME, " s")
        addIf(exposureRows, "ISO", ExifInterface.TAG_ISO_SPEED_RATINGS)
        addIf(exposureRows, "Focal Length", ExifInterface.TAG_FOCAL_LENGTH)
        addIf(exposureRows, "Digital Zoom", ExifInterface.TAG_DIGITAL_ZOOM_RATIO, "×")
        addIf(exposureRows, "Flash", ExifInterface.TAG_FLASH)
        addIf(exposureRows, "White Balance", ExifInterface.TAG_WHITE_BALANCE)
        addIf(exposureRows, "Metering Mode", ExifInterface.TAG_METERING_MODE)
        addIf(exposureRows, "Exposure Program", ExifInterface.TAG_EXPOSURE_PROGRAM)

        val latLong = FloatArray(2)
        if (exif.getLatLong(latLong)) {
            lat = latLong[0].toDouble()
            lon = latLong[1].toDouble()
            gpsRows.add("Latitude" to "%.6f°".format(lat))
            gpsRows.add("Longitude" to "%.6f°".format(lon))
            place = reverseGeocode(context, lat!!, lon!!)
            if (!place.isNullOrBlank()) {
                gpsRows.add("Address / Place" to place!!)
            }
        }
        addIf(gpsRows, "GPS Altitude", ExifInterface.TAG_GPS_ALTITUDE)
        addIf(gpsRows, "GPS Datestamp", ExifInterface.TAG_GPS_DATESTAMP)
        addIf(gpsRows, "GPS Timestamp", ExifInterface.TAG_GPS_TIMESTAMP)
        addIf(gpsRows, "GPS Direction", ExifInterface.TAG_GPS_IMG_DIRECTION)
        if (gpsRows.isEmpty()) {
            gpsRows.add("Location Data" to "No GPS coordinates in this file (WhatsApp/IG strip GPS, or Camera Location tag was OFF when shot)")
        }
    }

    val sections = listOf(
        "File & Image" to fileRows,
        "Date & Time Taken" to (dateRows.ifEmpty { listOf("EXIF Date" to "Not embedded (common on WhatsApp/social images)") }),
        "Location (GPS)" to gpsRows,
        "Camera & Device" to (cameraRows.ifEmpty { listOf("Camera Tags" to "None embedded") }),
        "Exposure & Lens" to exposureRows
    )

    val raw = buildString {
        appendLine("=== Caliber Photo Metadata Report ===")
        sections.forEach { (title, rows) ->
            if (rows.isNotEmpty()) {
                appendLine("\n[$title]")
                rows.forEach { (k, v) -> appendLine("$k: $v") }
            }
        }
    }

    return PhotoMetaReport(preview, sections, lat, lon, place, raw.trim())
}

private fun aspectLabel(w: Int, h: Int): String {
    fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
    val g = gcd(w, h).coerceAtLeast(1)
    return "${w / g}:${h / g}"
}

private fun stripExifAndSave(context: Context, uri: Uri): Result<String> = runCatching {
    val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        ?: error("Could not decode image.")
    val outBytes = ByteArrayOutputStream().use { bos ->
        bmp.compress(Bitmap.CompressFormat.JPEG, 96, bos)
        bos.toByteArray()
    }
    val name = "Caliber_clean_${System.currentTimeMillis()}.jpg"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Caliber")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val outUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("Could not save clean photo.")
        resolver.openOutputStream(outUri)?.use { it.write(outBytes) } ?: error("Could not write clean photo.")
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(outUri, values, null, null)
    } else {
        val dir = java.io.File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Caliber").apply { mkdirs() }
        java.io.File(dir, name).writeBytes(outBytes)
    }
    name
}
