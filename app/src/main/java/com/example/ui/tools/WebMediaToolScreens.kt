package com.example.ui.tools

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Wifi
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
import com.example.tools.ConverterEngines
import com.example.tools.CreatorAndPrivacyEngines
import com.example.tools.NetworkMathTextDataEngines
import com.example.tools.WebAndDevEngines
import com.example.ui.components.*
import com.example.ui.theme.ErrorDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SuccessDark
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun UrlEncoderScreen(onSave: (String, String) -> Unit) {
    var mode by remember { mutableIntStateOf(0) }
    var component by remember { mutableStateOf(true) }
    var input by remember { mutableStateOf("https://example.com/search?q=hello world&tag=dev") }

    val res = remember(input, mode, component) {
        if (mode == 0) Result.success(WebAndDevEngines.encodeUrl(input, component))
        else WebAndDevEngines.decodeUrl(input)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectablePillRow(listOf("Encode", "Decode"), mode, { mode = it })
        if (mode == 0) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Component mode (encode :, /, ?)", style = MaterialTheme.typography.bodyMedium)
                Switch(component, { component = it })
            }
        }
        LabeledInputField(input, { input = it }, "URL / Text")
        res.fold(
            onSuccess = { ResultOutputCard("Output", it, onSaveSnippet = onSave) },
            onFailure = { ResultOutputCard("Decode Error", it.message ?: "Bad URL", isError = true, mono = false) }
        )
    }
}

@Composable
fun HtmlEntitiesScreen(onSave: (String, String) -> Unit) {
    var mode by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("<div class=\"card\">Tom & Jerry ©</div>") }
    val out = remember(input, mode) {
        if (mode == 0) WebAndDevEngines.escapeHtml(input) else WebAndDevEngines.unescapeHtml(input)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectablePillRow(listOf("Escape HTML", "Unescape HTML"), mode, { mode = it })
        LabeledInputField(input, { input = it }, "HTML Input")
        ResultOutputCard("Output", out, onSaveSnippet = onSave)
    }
}

@Composable
fun UrlParserScreen() {
    var input by remember { mutableStateOf("https://user:pass@api.example.com:8443/v2/items?sort=asc&limit=25#top") }
    val parsed = remember(input) { WebAndDevEngines.parseUrl(input) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(input, { input = it }, "URL to Parse", minLines = 2)
        parsed.fold(
            onSuccess = { u ->
                KeyValueRow("Scheme / Protocol", u.scheme)
                if (u.userInfo.isNotEmpty()) KeyValueRow("User Info", u.userInfo)
                KeyValueRow("Host", u.host)
                KeyValueRow("Port", u.port)
                KeyValueRow("Path", u.path)
                if (u.fragment.isNotEmpty()) KeyValueRow("Fragment (#)", u.fragment)
                if (u.queryParams.isNotEmpty()) {
                    SectionTitle("Query Parameters (${u.queryParams.size})")
                    u.queryParams.forEach { (k, v) -> KeyValueRow(k, v.ifEmpty { "(empty)" }) }
                }
            },
            onFailure = { ResultOutputCard("Invalid URL", it.message ?: "Parse failed", isError = true, mono = false) }
        )
    }
}

@Composable
fun JwtParserScreen(onSave: (String, String) -> Unit) {
    val sampleJwt = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjM0NTY3ODkwIiwibmFtZSI6IkRldmVsb3BlciIsInJvbGUiOiJhZG1pbiIsImlhdCI6MTczNTQ1MDAwMCwiZXhwIjoxODkzNDU2MDAwfQ.SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c"
    var token by remember { mutableStateOf(sampleJwt) }
    var secret by remember { mutableStateOf("") }
    val res = remember(token, secret) { WebAndDevEngines.parseJwt(token, secret) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(token, { token = it }, "JWT Token", minLines = 4)
        LabeledInputField(secret, { secret = it }, "Optional HS256 Secret (Verify)", singleLine = true)
        res.fold(
            onSuccess = { j ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricBadge("Algorithm", j.algorithm, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    val status = when (j.isExpired) {
                        true -> "Expired"
                        false -> "Active"
                        null -> "No exp"
                    }
                    MetricBadge(
                        "Status",
                        status,
                        if (j.isExpired == true) ErrorDark else SuccessDark,
                        Modifier.weight(1f)
                    )
                }
                j.signatureValid?.let { valid ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = (if (valid) SuccessDark else ErrorDark).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, if (valid) SuccessDark else ErrorDark)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (valid) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, null, tint = if (valid) SuccessDark else ErrorDark)
                            Spacer(Modifier.width(8.dp))
                            Text(if (valid) "HS256 Signature Verified" else "Invalid HS256 Signature", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
                j.issuedAt?.let { KeyValueRow("Issued At (iat)", it) }
                j.expiresAt?.let { KeyValueRow("Expires At (exp)", it) }
                ResultOutputCard("Header", j.headerPretty, onSaveSnippet = onSave)
                ResultOutputCard("Payload Claims", j.payloadPretty, onSaveSnippet = onSave)
            },
            onFailure = { ResultOutputCard("JWT Error", it.message ?: "Invalid token", isError = true, mono = false) }
        )
    }
}

@Composable
fun TotpGeneratorScreen() {
    var secret by remember { mutableStateOf("JBSWY3DPEHPK3PXP") }
    var digitsIdx by remember { mutableIntStateOf(0) }
    val digitsList = listOf(6, 8)
    var tick by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }

    LaunchedEffect(Unit) {
        while (true) {
            tick = System.currentTimeMillis() / 1000L
            delay(500)
        }
    }

    val res = remember(secret, digitsIdx, tick) {
        WebAndDevEngines.generateTotp(secret, 30, digitsList[digitsIdx], "HmacSHA1", tick)
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        LabeledInputField(secret, { secret = it }, "Base32 Secret Key", singleLine = true)
        SelectablePillRow(listOf("6 Digits", "8 Digits"), digitsIdx, { digitsIdx = it })
        res.fold(
            onSuccess = { (code, remaining) ->
                val progress by animateFloatAsState(remaining / 30f, label = "totpBar")
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("CURRENT TOTP CODE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val grouped = if (code.length == 6) "${code.take(3)} ${code.drop(3)}" else "${code.take(4)} ${code.drop(4)}"
                            Text(
                                text = grouped,
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.width(8.dp))
                            CopyButton(code, "TOTP Code")
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                            color = if (remaining <= 6) ErrorDark else MaterialTheme.colorScheme.primary
                        )
                        Text("Refreshes in ${remaining}s · Offline RFC 6238", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            onFailure = { ResultOutputCard("Secret Error", it.message ?: "Invalid Base32", isError = true, mono = false) }
        )
    }
}

@Composable
fun HttpStatusCodesScreen() {
    var query by remember { mutableStateOf("") }
    var filterIdx by remember { mutableIntStateOf(0) }
    val filters = listOf("All", "1xx", "2xx", "3xx", "4xx", "5xx")

    val items = remember(query, filterIdx) {
        WebAndDevEngines.httpStatuses.filter { info ->
            val groupOk = filterIdx == 0 || (info.code / 100) == filterIdx
            val q = query.trim().lowercase()
            groupOk && (q.isEmpty() || info.code.toString().contains(q) || info.title.lowercase().contains(q) || info.desc.lowercase().contains(q))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(query, { query = it }, "Search Status Code or Meaning", singleLine = true)
        SelectablePillRow(filters, filterIdx, { filterIdx = it })
        items.forEach { st ->
            val badgeColor = when (st.code / 100) {
                2 -> SuccessDark
                3 -> MaterialTheme.colorScheme.secondary
                4 -> MaterialTheme.colorScheme.tertiary
                5 -> ErrorDark
                else -> MaterialTheme.colorScheme.primary
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = badgeColor.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
                        Text(
                            st.code.toString(),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(st.title, style = MaterialTheme.typography.titleSmall)
                        Text(st.desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun UserAgentParserScreen() {
    var ua by remember { mutableStateOf("Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36") }
    val info = remember(ua) { WebAndDevEngines.parseUserAgent(ua) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(ua, { ua = it }, "User-Agent Header", minLines = 3)
        info.forEach { (k, v) -> KeyValueRow(k, v) }
    }
}

@Composable
fun MimeTypesScreen() {
    var query by remember { mutableStateOf("") }
    val items = remember(query) {
        val q = query.trim().lowercase().removePrefix(".")
        WebAndDevEngines.mimeTypes.filter { (ext, mime) ->
            q.isEmpty() || ext.contains(q) || mime.contains(q)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LabeledInputField(query, { query = it }, "Search extension or MIME type", singleLine = true)
        items.forEach { (ext, mime) -> KeyValueRow(".$ext", mime) }
    }
}

@Composable
fun MetaTagGeneratorScreen(onSave: (String, String) -> Unit) {
    var title by remember { mutableStateOf("Caliber — Offline Studio") }
    var desc by remember { mutableStateOf("100 precision tools running locally with zero tracking.") }
    var url by remember { mutableStateOf("https://caliber.app") }
    var image by remember { mutableStateOf("https://caliber.app/og-image.png") }

    val html = remember(title, desc, url, image) {
        """
        <!-- Primary Meta Tags -->
        <title>$title</title>
        <meta name="title" content="$title" />
        <meta name="description" content="$desc" />

        <!-- Open Graph / Facebook -->
        <meta property="og:type" content="website" />
        <meta property="og:url" content="$url" />
        <meta property="og:title" content="$title" />
        <meta property="og:description" content="$desc" />
        <meta property="og:image" content="$image" />

        <!-- Twitter / X -->
        <meta name="twitter:card" content="summary_large_image" />
        <meta name="twitter:title" content="$title" />
        <meta name="twitter:description" content="$desc" />
        <meta name="twitter:image" content="$image" />
        """.trimIndent()
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(title, { title = it }, "Page Title", singleLine = true)
        LabeledInputField(desc, { desc = it }, "Description", minLines = 2)
        LabeledInputField(url, { url = it }, "Canonical URL", singleLine = true)
        LabeledInputField(image, { image = it }, "Preview Image URL", singleLine = true)
        ResultOutputCard("Generated HTML Tags", html, onSaveSnippet = onSave)
    }
}

@Composable
fun BasicAuthGeneratorScreen(onSave: (String, String) -> Unit) {
    var user by remember { mutableStateOf("admin") }
    var pass by remember { mutableStateOf("secret-token") }
    val header = remember(user, pass) {
        "Authorization: Basic ${ConverterEngines.encodeBase64("$user:$pass", false)}"
    }
    val curl = remember(header) { "curl -H \"$header\" https://api.example.com/v1/status" }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(user, { user = it }, "Username", singleLine = true)
        LabeledInputField(pass, { pass = it }, "Password", singleLine = true)
        ResultOutputCard("HTTP Header", header, onSaveSnippet = onSave)
        ResultOutputCard("cURL Example", curl, onSaveSnippet = onSave)
    }
}

// === IMAGES & CODES ===
@Composable
internal fun QrDownloadShareRow(
    filePrefix: String,
    shareTitle: String,
    generateHighRes: () -> Result<Bitmap>,
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var statusMsg by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            val bmp = generateHighRes().getOrElse { return@withContext Result.failure<String>(it) }
                            CreatorAndPrivacyEngines.saveBitmapToGallery(
                                context = context,
                                bitmap = bmp,
                                displayName = filePrefix,
                                format = Bitmap.CompressFormat.PNG,
                                quality = 100
                            )
                        }
                        statusMsg = res.fold(
                            onSuccess = { "Saved to $it" },
                            onFailure = { "Save failed: ${it.message}" }
                        )
                    }
                },
                enabled = enabled,
                modifier = Modifier.weight(1f).height(48.dp).testTag("qr_download_button")
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Download PNG")
            }
            FilledTonalButton(
                onClick = {
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            val bmp = generateHighRes().getOrElse { return@withContext Result.failure<Unit>(it) }
                            CreatorAndPrivacyEngines.shareBitmapToApps(
                                context = context,
                                bitmap = bmp,
                                filePrefix = filePrefix,
                                chooserTitle = shareTitle,
                                format = Bitmap.CompressFormat.PNG,
                                quality = 100
                            )
                        }
                        res.onFailure { statusMsg = "Share failed: ${it.message}" }
                    }
                },
                enabled = enabled,
                modifier = Modifier.weight(0.75f).height(48.dp).testTag("qr_share_button")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share")
            }
        }
        statusMsg?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.labelSmall,
                color = if (msg.startsWith("Saved")) SuccessDark else ErrorDark
            )
        }
    }
}

@Composable
fun QrCodeGeneratorScreen() {
    var text by remember { mutableStateOf("https://caliber.app") }
    var eccIdx by remember { mutableIntStateOf(1) }
    val eccLevels = listOf(ErrorCorrectionLevel.L, ErrorCorrectionLevel.M, ErrorCorrectionLevel.Q, ErrorCorrectionLevel.H)
    var colorIdx by remember { mutableIntStateOf(0) }
    val fgChoices = listOf(AndroidColor.BLACK, AndroidColor.parseColor("#0F766E"), AndroidColor.parseColor("#E04826"))
    val fgNames = listOf("Ink", "Teal", "Vermilion")

    val bitmapRes = remember(text, eccIdx, colorIdx) {
        NetworkMathTextDataEngines.generateQrBitmap(text, 512, fgChoices[colorIdx], AndroidColor.WHITE, eccLevels[eccIdx])
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        LabeledInputField(text, { text = it }, "Content (URL, text, vCard)", minLines = 2)
        SelectablePillRow(listOf("ECC L", "ECC M", "ECC Q", "ECC H"), eccIdx, { eccIdx = it })
        SelectablePillRow(fgNames, colorIdx, { colorIdx = it })
        bitmapRes.fold(
            onSuccess = { bmp ->
                Tilt3DSurface(onClick = {}, modifier = Modifier.size(250.dp), containerColor = Color.White) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Generated QR code",
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        contentScale = ContentScale.Fit
                    )
                }
                QrDownloadShareRow(
                    filePrefix = "Caliber_QR",
                    shareTitle = "Share QR Code",
                    generateHighRes = {
                        NetworkMathTextDataEngines.generateQrBitmap(
                            text, 1024, fgChoices[colorIdx], AndroidColor.WHITE, eccLevels[eccIdx]
                        )
                    }
                )
                Text("Exports crisp 1024×1024px PNG offline via ZXing", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            onFailure = { ResultOutputCard("QR Error", it.message ?: "Cannot encode", isError = true, mono = false) }
        )
    }
}

@Composable
fun WifiQrGeneratorScreen(onSave: (String, String) -> Unit) {
    var ssid by remember { mutableStateOf("HomeStudio_5G") }
    var pass by remember { mutableStateOf("ConnectMe2026") }
    var encIdx by remember { mutableIntStateOf(0) }
    val encs = listOf("WPA", "WEP", "nopass")
    var hidden by remember { mutableStateOf(false) }

    val payload = remember(ssid, pass, encIdx, hidden) {
        val escSsid = ssid.replace(";", "\\;").replace(":", "\\:")
        val escPass = pass.replace(";", "\\;").replace(":", "\\:")
        "WIFI:T:${encs[encIdx]};S:$escSsid;P:${if (encIdx == 2) "" else escPass};H:$hidden;;"
    }
    val bmpRes = remember(payload) { NetworkMathTextDataEngines.generateQrBitmap(payload, 512) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        LabeledInputField(ssid, { ssid = it }, "Wi-Fi Network Name (SSID)", singleLine = true)
        SelectablePillRow(listOf("WPA / WPA2 / WPA3", "WEP", "Open"), encIdx, { encIdx = it })
        if (encIdx != 2) {
            LabeledInputField(pass, { pass = it }, "Wi-Fi Password", singleLine = true)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Hidden Network", style = MaterialTheme.typography.bodyMedium)
            Switch(hidden, { hidden = it })
        }
        bmpRes.onSuccess { bmp ->
            Tilt3DSurface(onClick = {}, modifier = Modifier.size(230.dp), containerColor = Color.White) {
                Image(bitmap = bmp.asImageBitmap(), contentDescription = "Wi-Fi QR Code", modifier = Modifier.fillMaxSize().padding(14.dp))
            }
            QrDownloadShareRow(
                filePrefix = "Caliber_WiFi_QR",
                shareTitle = "Share Wi-Fi QR",
                generateHighRes = { NetworkMathTextDataEngines.generateQrBitmap(payload, 1024) }
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Wifi, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Scan with phone camera to join instantly", style = MaterialTheme.typography.labelMedium)
        }
        ResultOutputCard("Wi-Fi URI Payload", payload, onSaveSnippet = onSave)
    }
}

@Composable
fun SvgPlaceholderScreen(onSave: (String, String) -> Unit) {
    var w by remember { mutableFloatStateOf(600f) }
    var h by remember { mutableFloatStateOf(360f) }
    var bg by remember { mutableStateOf("#182235") }
    var fg by remember { mutableStateOf("#2DD4BF") }
    var label by remember { mutableStateOf("") }
    var fontSize by remember { mutableFloatStateOf(36f) }

    val svg = remember(w.toInt(), h.toInt(), bg, fg, label, fontSize.toInt()) {
        NetworkMathTextDataEngines.generateSvgPlaceholder(w.toInt(), h.toInt(), bg, fg, label, fontSize.toInt())
    }
    val bgColor = ConverterEngines.parseHexColor(bg).getOrNull()?.let { Color(it.r, it.g, it.b) } ?: MaterialTheme.colorScheme.surfaceVariant
    val fgColor = ConverterEngines.parseHexColor(fg).getOrNull()?.let { Color(it.r, it.g, it.b) } ?: MaterialTheme.colorScheme.primary

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio((w / h).coerceIn(0.6f, 2.5f))
                .clip(MaterialTheme.shapes.medium)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label.ifBlank { "${w.toInt()}×${h.toInt()}" },
                color = fgColor,
                style = MaterialTheme.typography.headlineMedium
            )
        }
        Text("Width: ${w.toInt()}px · Height: ${h.toInt()}px", style = MaterialTheme.typography.labelMedium)
        Slider(w, { w = it }, valueRange = 100f..1600f)
        Slider(h, { h = it }, valueRange = 100f..1200f)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LabeledInputField(bg, { bg = it }, "BG HEX", singleLine = true, modifier = Modifier.weight(1f))
            LabeledInputField(fg, { fg = it }, "Text HEX", singleLine = true, modifier = Modifier.weight(1f))
        }
        LabeledInputField(label, { label = it }, "Custom Label (optional)", singleLine = true)
        QrDownloadShareRow(
            filePrefix = "Caliber_Placeholder_${w.toInt()}x${h.toInt()}",
            shareTitle = "Share Placeholder PNG",
            generateHighRes = {
                Result.success(
                    com.example.tools.MusicAndStudioEngines.renderPlaceholderBitmap(
                        w.toInt(), h.toInt(), bg, fg, label
                    )
                )
            }
        )
        ResultOutputCard("SVG Markup", svg, onSaveSnippet = onSave)
    }
}

@Composable
fun ContrastCheckerScreen() {
    var fgHex by remember { mutableStateOf("#F1F5F9") }
    var bgHex by remember { mutableStateOf("#0F172A") }
    val fg = ConverterEngines.parseHexColor(fgHex).getOrElse { ConverterEngines.fromRgb(241, 245, 249) }
    val bg = ConverterEngines.parseHexColor(bgHex).getOrElse { ConverterEngines.fromRgb(15, 23, 42) }
    val ratio = ConverterEngines.wcagContrastRatio(fg, bg)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = Color(bg.r, bg.g, bg.b),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text("Preview Headline Aa", style = MaterialTheme.typography.headlineMedium, color = Color(fg.r, fg.g, fg.b))
                Spacer(Modifier.height(6.dp))
                Text("The quick brown fox jumps over the lazy dog.", style = MaterialTheme.typography.bodyLarge, color = Color(fg.r, fg.g, fg.b))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LabeledInputField(fgHex, { fgHex = it }, "Foreground HEX", singleLine = true, modifier = Modifier.weight(1f))
            LabeledInputField(bgHex, { bgHex = it }, "Background HEX", singleLine = true, modifier = Modifier.weight(1f))
        }
        Button(onClick = { val t = fgHex; fgHex = bgHex; bgHex = t }, modifier = Modifier.fillMaxWidth()) {
            Text("Swap Foreground & Background")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Ratio", "%.2f : 1".format(ratio), if (ratio >= 4.5) SuccessDark else ErrorDark, Modifier.weight(1f))
            MetricBadge("AA Normal", if (ratio >= 4.5) "PASS" else "FAIL", if (ratio >= 4.5) SuccessDark else ErrorDark, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("AA Large", if (ratio >= 3.0) "PASS" else "FAIL", if (ratio >= 3.0) SuccessDark else ErrorDark, Modifier.weight(1f))
            MetricBadge("AAA Normal", if (ratio >= 7.0) "PASS" else "FAIL", if (ratio >= 7.0) SuccessDark else ErrorDark, Modifier.weight(1f))
        }
    }
}
