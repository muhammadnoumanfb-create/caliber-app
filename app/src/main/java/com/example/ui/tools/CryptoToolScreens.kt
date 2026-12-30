package com.example.ui.tools

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tools.ConverterEngines
import com.example.tools.CryptoEngines
import com.example.ui.components.*
import com.example.ui.theme.ErrorDark
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TokenGeneratorScreen(onSave: (String, String) -> Unit) {
    var length by remember { mutableFloatStateOf(24f) }
    var upper by remember { mutableStateOf(true) }
    var lower by remember { mutableStateOf(true) }
    var digits by remember { mutableStateOf(true) }
    var symbols by remember { mutableStateOf(false) }
    var seed by remember { mutableIntStateOf(0) }

    val (token, entropy) = remember(length.toInt(), upper, lower, digits, symbols, seed) {
        CryptoEngines.generateToken(length.toInt(), upper, lower, digits, symbols)
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Length", "${length.toInt()}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            MetricBadge("Entropy", "%.0f bits".format(entropy), MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
        }
        ResultOutputCard(
            title = "Generated Token",
            value = token.ifEmpty { "Select at least one character set" },
            isError = token.isEmpty(),
            onSaveSnippet = onSave,
            badge = "CSPRNG"
        )
        Button(
            onClick = { seed++ },
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("regenerate_token_btn")
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Generate New Token")
        }
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Length: ${length.toInt()}", style = MaterialTheme.typography.titleSmall)
                Slider(value = length, onValueChange = { length = it }, valueRange = 4f..128f)
                ToggleRow("Uppercase (A-Z)", upper) { upper = it }
                ToggleRow("Lowercase (a-z)", lower) { lower = it }
                ToggleRow("Numbers (0-9)", digits) { digits = it }
                ToggleRow("Symbols (!@#$...)", symbols) { symbols = it }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun HashTextScreen(onSave: (String, String) -> Unit) {
    var input by remember { mutableStateOf("Hello Caliber") }
    var encIdx by remember { mutableIntStateOf(0) }
    val encodings = listOf("Hex lower", "Hex UPPER", "Base64", "Base64URL")
    val encKeys = listOf("HEX", "HEX_UPPER", "BASE64", "BASE64_URL")
    val algos = listOf("MD5", "SHA-1", "SHA-224", "SHA-256", "SHA-384", "SHA-512")

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(input, { input = it }, "Input Text", placeholder = "Type text to hash...")
        SelectablePillRow(encodings, encIdx, { encIdx = it })
        algos.forEach { algo ->
            val digest = remember(input, algo, encIdx) {
                if (input.isEmpty()) "" else CryptoEngines.hashText(input, algo, encKeys[encIdx])
            }
            KeyValueRow(label = algo, value = digest.ifEmpty { "—" }, copyable = digest.isNotEmpty())
        }
        if (input.isNotEmpty()) {
            Button(
                onClick = {
                    val all = algos.joinToString("\n") { "$it: ${CryptoEngines.hashText(input, it, encKeys[encIdx])}" }
                    onSave("Hashes (${encodings[encIdx]})", all)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save All Hashes Offline")
            }
        }
    }
}

@Composable
fun PasswordHashScreen(onSave: (String, String) -> Unit) {
    var mode by remember { mutableIntStateOf(0) }
    var password by remember { mutableStateOf("SuperSecret!42") }
    var iterations by remember { mutableFloatStateOf(100_000f) }
    var hashOut by remember { mutableStateOf("") }
    var verifyHash by remember { mutableStateOf("") }
    var verifyResult by remember { mutableStateOf<String?>(null) }
    var isWorking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectablePillRow(listOf("Generate Hash", "Verify Match"), mode, { mode = it; verifyResult = null })
        if (mode == 0) {
            LabeledInputField(password, { password = it }, "Password / Secret", singleLine = true)
            Text("PBKDF2 Iterations: ${iterations.toInt()}", style = MaterialTheme.typography.titleSmall)
            Slider(value = iterations, onValueChange = { iterations = it }, valueRange = 10_000f..300_000f, steps = 5)
            Button(
                onClick = {
                    isWorking = true
                    scope.launch {
                        val h = withContext(Dispatchers.Default) {
                            CryptoEngines.hashPasswordPbkdf2(password, iterations.toInt())
                        }
                        hashOut = h
                        verifyHash = h
                        isWorking = false
                    }
                },
                enabled = password.isNotEmpty() && !isWorking,
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                if (isWorking) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text("Hash with Salted PBKDF2-SHA256")
            }
            if (hashOut.isNotEmpty()) {
                ResultOutputCard("Salted Hash Output", hashOut, onSaveSnippet = onSave, badge = "PBKDF2")
            }
        } else {
            LabeledInputField(password, { password = it }, "Plain Password", singleLine = true)
            LabeledInputField(verifyHash, { verifyHash = it }, "Encoded Hash", placeholder = "\$pbkdf2-sha256\$i=...")
            Button(
                onClick = {
                    isWorking = true
                    scope.launch {
                        val res = withContext(Dispatchers.Default) {
                            CryptoEngines.verifyPasswordPbkdf2(password, verifyHash)
                        }
                        verifyResult = res.fold(
                            onSuccess = { if (it) "MATCH — Password verified successfully" else "NO MATCH — Password does not match hash" },
                            onFailure = { "Error: ${it.message}" }
                        )
                        isWorking = false
                    }
                },
                enabled = !isWorking && verifyHash.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("Verify Password")
            }
            verifyResult?.let { msg ->
                val ok = msg.startsWith("MATCH")
                ResultOutputCard("Verification Result", msg, isError = !ok, mono = false)
            }
        }
    }
}

@Composable
fun UuidGeneratorScreen(onSave: (String, String) -> Unit) {
    val versions = listOf("V4", "V7", "V1", "NIL")
    var verIdx by remember { mutableIntStateOf(0) }
    var count by remember { mutableFloatStateOf(5f) }
    var uppercase by remember { mutableStateOf(false) }
    var hyphens by remember { mutableStateOf(true) }
    var seed by remember { mutableIntStateOf(0) }

    val output = remember(verIdx, count.toInt(), uppercase, hyphens, seed) {
        List(count.toInt()) {
            var id = CryptoEngines.generateUuid(versions[verIdx])
            if (!hyphens) id = id.replace("-", "")
            if (uppercase) id = id.uppercase()
            id
        }.joinToString("\n")
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectablePillRow(listOf("UUID v4", "UUID v7 (Sortable)", "UUID v1", "NIL"), verIdx, { verIdx = it })
        Text("Quantity: ${count.toInt()}", style = MaterialTheme.typography.titleSmall)
        Slider(value = count, onValueChange = { count = it }, valueRange = 1f..50f)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Text("Uppercase", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(uppercase, { uppercase = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Text("Hyphens", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(hyphens, { hyphens = it })
            }
        }
        Button(onClick = { seed++ }, modifier = Modifier.fillMaxWidth().height(50.dp)) {
            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Generate ${count.toInt()} UUIDs")
        }
        ResultOutputCard("Generated UUIDs", output, onSaveSnippet = onSave, badge = versions[verIdx])
    }
}

@Composable
fun UlidGeneratorScreen(onSave: (String, String) -> Unit) {
    var count by remember { mutableFloatStateOf(5f) }
    var seed by remember { mutableIntStateOf(0) }
    var decodeInput by remember { mutableStateOf("") }

    val list = remember(count.toInt(), seed) {
        List(count.toInt()) { CryptoEngines.generateUlid() }
    }
    LaunchedEffect(list) { if (decodeInput.isEmpty() && list.isNotEmpty()) decodeInput = list.first() }
    val decodedMs = remember(decodeInput) { CryptoEngines.decodeUlidTimestamp(decodeInput) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Quantity: ${count.toInt()}", style = MaterialTheme.typography.titleSmall)
        Slider(value = count, onValueChange = { count = it }, valueRange = 1f..25f)
        Button(onClick = { seed++ }, modifier = Modifier.fillMaxWidth().height(50.dp)) {
            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Generate ULIDs")
        }
        ResultOutputCard("Sortable ULIDs", list.joinToString("\n"), onSaveSnippet = onSave, badge = "BASE32")
        SectionTitle("Decode ULID Timestamp", "Inspect the embedded 48-bit Unix millisecond timestamp.")
        LabeledInputField(decodeInput, { decodeInput = it }, "ULID String", singleLine = true)
        if (decodedMs != null) {
            val formats = ConverterEngines.formatTimestampFormats(decodedMs)
            KeyValueRow("ISO 8601 (UTC)", formats["ISO 8601 (UTC)"].orEmpty())
            KeyValueRow("Unix Milliseconds", decodedMs.toString())
        } else if (decodeInput.isNotBlank()) {
            ResultOutputCard("Invalid ULID", "Expected 26 Crockford Base32 characters", isError = true, mono = false)
        }
    }
}

@Composable
fun EncryptDecryptScreen(onSave: (String, String) -> Unit) {
    var mode by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("Sensitive payload to protect offline") }
    var passphrase by remember { mutableStateOf("my-strong-key") }
    var output by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectablePillRow(listOf("Encrypt (AES-GCM)", "Decrypt (AES-GCM)"), mode, { mode = it; errorMsg = null })
        LabeledInputField(input, { input = it }, if (mode == 0) "Plaintext" else "Base64 Ciphertext")
        LabeledInputField(passphrase, { passphrase = it }, "Passphrase", singleLine = true)
        Button(
            onClick = {
                busy = true; errorMsg = null
                scope.launch {
                    val res = withContext(Dispatchers.Default) {
                        if (mode == 0) CryptoEngines.encryptAesGcm(input, passphrase)
                        else CryptoEngines.decryptAesGcm(input, passphrase)
                    }
                    res.fold(
                        onSuccess = { output = it },
                        onFailure = { errorMsg = it.message ?: "Operation failed" }
                    )
                    busy = false
                }
            },
            enabled = !busy && input.isNotEmpty() && passphrase.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text(if (mode == 0) "Encrypt with AES-256-GCM" else "Decrypt Payload")
        }
        if (errorMsg != null) {
            ResultOutputCard("Error", errorMsg!!, isError = true, mono = false)
        } else if (output.isNotEmpty()) {
            ResultOutputCard(
                title = if (mode == 0) "Encrypted Ciphertext (Salt+IV+Tag)" else "Decrypted Plaintext",
                value = output,
                onSaveSnippet = onSave,
                badge = "AES-256"
            )
        }
    }
}

@Composable
fun HmacGeneratorScreen(onSave: (String, String) -> Unit) {
    val algos = listOf("HmacSHA256", "HmacSHA512", "HmacSHA1", "HmacMD5", "HmacSHA384")
    val algoLabels = listOf("SHA-256", "SHA-512", "SHA-1", "MD5", "SHA-384")
    val encodings = listOf("Hex", "Hex UPPER", "Base64", "Base64URL")
    val encKeys = listOf("HEX", "HEX_UPPER", "BASE64", "BASE64_URL")

    var message by remember { mutableStateOf("{\"event\":\"payment.succeeded\"}") }
    var secret by remember { mutableStateOf("whsec_offline_key") }
    var algoIdx by remember { mutableIntStateOf(0) }
    var encIdx by remember { mutableIntStateOf(0) }

    val mac = remember(message, secret, algoIdx, encIdx) {
        if (secret.isEmpty()) "" else CryptoEngines.hmac(message, secret, algos[algoIdx], encKeys[encIdx])
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(message, { message = it }, "Message / Payload")
        LabeledInputField(secret, { secret = it }, "Secret Key", singleLine = true)
        SelectablePillRow(algoLabels, algoIdx, { algoIdx = it })
        SelectablePillRow(encodings, encIdx, { encIdx = it })
        ResultOutputCard(
            title = "HMAC-${algoLabels[algoIdx]} Signature",
            value = mac,
            onSaveSnippet = onSave,
            badge = encodings[encIdx]
        )
    }
}

@Composable
fun RsaKeyPairScreen(onSave: (String, String) -> Unit) {
    val bitOptions = listOf(1024, 2048, 4096)
    var bitIdx by remember { mutableIntStateOf(1) }
    var pubKey by remember { mutableStateOf("") }
    var privKey by remember { mutableStateOf("") }
    var generating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectablePillRow(bitOptions.map { "$it-bit" }, bitIdx, { bitIdx = it })
        Button(
            onClick = {
                generating = true
                scope.launch {
                    val pair = withContext(Dispatchers.Default) {
                        CryptoEngines.generateRsaKeyPairPem(bitOptions[bitIdx])
                    }
                    pubKey = pair.first
                    privKey = pair.second
                    generating = false
                }
            },
            enabled = !generating,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            if (generating) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Generating Keys Locally...")
            } else {
                Text("Generate RSA-${bitOptions[bitIdx]} Key Pair")
            }
        }
        if (pubKey.isNotEmpty()) {
            ResultOutputCard("Public Key (PEM)", pubKey, onSaveSnippet = onSave, maxLines = 10, badge = "X.509")
            ResultOutputCard("Private Key (PEM)", privKey, onSaveSnippet = onSave, maxLines = 10, badge = "PKCS#8")
        } else {
            ResultOutputCard(
                "Offline Generation",
                "Tap above to generate a genuine RSA public/private key pair using your device's hardware-backed CSPRNG.",
                mono = false
            )
        }
    }
}

@Composable
fun PasswordStrengthScreen() {
    var pw by remember { mutableStateOf("Tr0ub4dor&3!Galaxy") }
    val analysis = remember(pw) { CryptoEngines.analyzePassword(pw) }
    val barColor by animateColorAsState(
        when (analysis.score) {
            0 -> ErrorDark
            1 -> Color(0xFFFB923C)
            2 -> Color(0xFFFBBF24)
            3 -> Color(0xFF34D399)
            else -> MaterialTheme.colorScheme.primary
        },
        label = "strengthColor"
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(pw, { pw = it }, "Password to Analyse", singleLine = true)
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, barColor.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Shield, null, tint = barColor, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(analysis.label, style = MaterialTheme.typography.titleMedium, color = barColor)
                    }
                    Text("%.1f bits".format(analysis.entropyBits), style = MaterialTheme.typography.labelLarge)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(((analysis.score + 1) / 5f).coerceIn(0.05f, 1f))
                            .clip(RoundedCornerShape(50))
                            .background(barColor)
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Offline Attack", analysis.crackTimeOffline, barColor, Modifier.weight(1f))
            MetricBadge("Online Attack", analysis.crackTimeOnline, MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Length", "${analysis.length} chars", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            MetricBadge("Charset Pool", "${analysis.charsetSize}", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
        }
        KeyValueRow("Character Mix", buildString {
            append(if (analysis.hasLower) "✓ a-z  " else "✗ a-z  ")
            append(if (analysis.hasUpper) "✓ A-Z  " else "✗ A-Z  ")
            append(if (analysis.hasDigit) "✓ 0-9  " else "✗ 0-9  ")
            append(if (analysis.hasSymbol) "✓ #\$%" else "✗ #\$%")
        }, copyable = false, valueColor = if (analysis.score >= 3) SuccessDark else MaterialTheme.colorScheme.onSurface)
        if (analysis.warnings.isNotEmpty()) {
            ResultOutputCard("Security Suggestions", analysis.warnings.joinToString("\n• ", prefix = "• "), isError = analysis.score <= 1, mono = false)
        }
    }
}
