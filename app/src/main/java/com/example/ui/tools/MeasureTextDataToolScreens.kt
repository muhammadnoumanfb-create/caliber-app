package com.example.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tools.CryptoEngines
import com.example.tools.NetworkMathTextDataEngines
import com.example.ui.components.*
import com.example.ui.theme.ErrorDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.delay

// === MEASUREMENT ===
@Composable
fun ChronometerScreen() {
    var running by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var laps by remember { mutableStateOf<List<Long>>(emptyList()) }

    LaunchedEffect(running) {
        var last = System.nanoTime()
        while (running) {
            delay(33)
            val now = System.nanoTime()
            elapsedMs += (now - last) / 1_000_000L
            last = now
        }
    }

    fun fmt(ms: Long): String {
        val h = ms / 3_600_000L
        val m = (ms % 3_600_000L) / 60_000L
        val s = (ms % 60_000L) / 1000L
        val cs = (ms % 1000L) / 10L
        return if (h > 0) "%02d:%02d:%02d.%02d".format(h, m, s, cs) else "%02d:%02d.%02d".format(m, s, cs)
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            border = BorderStroke(1.dp, if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
        ) {
            Box(modifier = Modifier.padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                Text(
                    fmt(elapsedMs),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 44.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { running = !running },
                modifier = Modifier.weight(1f).height(52.dp)
            ) {
                Icon(if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
                Spacer(Modifier.width(6.dp))
                Text(if (running) "Pause" else "Start")
            }
            FilledTonalButton(
                onClick = { if (elapsedMs > 0) laps = listOf(elapsedMs) + laps },
                enabled = elapsedMs > 0,
                modifier = Modifier.weight(1f).height(52.dp)
            ) {
                Icon(Icons.Rounded.Flag, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Lap")
            }
            OutlinedButton(
                onClick = { running = false; elapsedMs = 0L; laps = emptyList() },
                modifier = Modifier.height(52.dp)
            ) {
                Icon(Icons.Rounded.Refresh, "Reset stopwatch")
            }
        }
        laps.forEachIndexed { i, t ->
            KeyValueRow("Lap #${laps.size - i}", fmt(t))
        }
    }
}

@Composable
fun TemperatureConverterScreen() {
    var value by remember { mutableStateOf("25") }
    var unitIdx by remember { mutableIntStateOf(0) }
    val units = listOf("Celsius (°C)", "Fahrenheit (°F)", "Kelvin (K)")
    val v = value.toDoubleOrNull() ?: 0.0
    val celsius = when (unitIdx) {
        1 -> (v - 32.0) * 5.0 / 9.0
        2 -> v - 273.15
        else -> v
    }
    val map = remember(celsius) { NetworkMathTextDataEngines.convertTemperaturesFromCelsius(celsius) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SelectablePillRow(units, unitIdx, { unitIdx = it })
        LabeledInputField(value, { value = it }, "Temperature Value", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        map.forEach { (k, out) -> KeyValueRow(k, out) }
    }
}

@Composable
fun UnitConverterScreen() {
    val groupNames = remember { NetworkMathTextDataEngines.unitGroups.keys.toList() }
    var gIdx by remember { mutableIntStateOf(0) }
    val unitsMap = NetworkMathTextDataEngines.unitGroups[groupNames[gIdx]]!!
    val unitNames = remember(gIdx) { unitsMap.keys.toList() }
    var fromIdx by remember(gIdx) { mutableIntStateOf(0) }
    var value by remember { mutableStateOf("1") }

    val inputNum = value.toDoubleOrNull() ?: 0.0
    val baseVal = inputNum * (unitsMap[unitNames.getOrElse(fromIdx) { unitNames.first() }] ?: 1.0)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SelectablePillRow(groupNames, gIdx, { gIdx = it })
        SelectablePillRow(unitNames, fromIdx, { fromIdx = it })
        LabeledInputField(value, { value = it }, "Value (${unitNames.getOrElse(fromIdx) { unitNames.first() }})", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        unitNames.forEach { name ->
            val factor = unitsMap[name] ?: 1.0
            val converted = baseVal / factor
            KeyValueRow(name, "%.6g".format(converted))
        }
    }
}

@Composable
fun BandwidthConverterScreen() {
    var speedMbps by remember { mutableStateOf("100") }
    var fileGb by remember { mutableStateOf("5") }
    val mbps = speedMbps.toDoubleOrNull() ?: 0.0
    val gb = fileGb.toDoubleOrNull() ?: 0.0
    val mBytesPerSec = mbps / 8.0
    val secs = if (mBytesPerSec > 0) (gb * 1000.0) / mBytesPerSec else 0.0

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(speedMbps, { speedMbps = it }, "Network Speed (Mbps)", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        LabeledInputField(fileGb, { fileGb = it }, "File Size (GB)", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        KeyValueRow("Kilobits / sec (Kbps)", "%.2f Kbps".format(mbps * 1000))
        KeyValueRow("Gigabits / sec (Gbps)", "%.4f Gbps".format(mbps / 1000))
        KeyValueRow("Megabytes / sec (MB/s)", "%.2f MB/s".format(mBytesPerSec))
        KeyValueRow("Kilobytes / sec (KB/s)", "%.0f KB/s".format(mBytesPerSec * 1000))
        if (secs > 0) {
            MetricBadge("Estimated Download Time", CryptoEngines.formatDurationSeconds(secs), MaterialTheme.colorScheme.primary, Modifier.fillMaxWidth())
        }
    }
}

// === TEXT ===
@Composable
fun LoremIpsumScreen(onSave: (String, String) -> Unit) {
    val modes = listOf("Paragraphs", "Sentences", "Words")
    var modeIdx by remember { mutableIntStateOf(0) }
    var count by remember { mutableFloatStateOf(3f) }
    var classic by remember { mutableStateOf(true) }
    var seed by remember { mutableIntStateOf(0) }

    val text = remember(modeIdx, count.toInt(), classic, seed) {
        NetworkMathTextDataEngines.generateLorem(count.toInt(), modes[modeIdx], classic)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectablePillRow(modes, modeIdx, { modeIdx = it })
        Text("Count: ${count.toInt()}", style = MaterialTheme.typography.titleSmall)
        Slider(count, { count = it }, valueRange = 1f..(if (modeIdx == 2) 100f else 12f))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Start with \"Lorem ipsum...\"", style = MaterialTheme.typography.bodyMedium)
            Switch(classic, { classic = it })
        }
        Button(onClick = { seed++ }, modifier = Modifier.fillMaxWidth()) {
            Text("Regenerate Text")
        }
        ResultOutputCard("Generated Placeholder", text, mono = false, onSaveSnippet = onSave)
    }
}

@Composable
fun TextStatisticsScreen() {
    var text by remember { mutableStateOf("Caliber puts 81 offline developer, creator, and privacy tools into one precision studio. Fast search, zero tracking, instant copy.") }
    val words = remember(text) { text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() } }
    val sentences = remember(text) { text.split(Regex("[.!?]+")).filter { it.isNotBlank() }.size }
    val paragraphs = remember(text) { text.split(Regex("\\n\\s*\\n")).filter { it.isNotBlank() }.size }
    val readMin = words.size / 220.0
    val topWords = remember(words) {
        words.map { it.lowercase().replace(Regex("[^a-z0-9]"), "") }
            .filter { it.length > 2 }
            .groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }.take(5)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(text, { text = it }, "Text to Analyze", minLines = 5, mono = false)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Characters", "${text.length}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            MetricBadge("Words", "${words.size}", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Sentences", "$sentences", MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
            MetricBadge("UTF-8 Bytes", "${text.toByteArray(Charsets.UTF_8).size} B", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
        }
        KeyValueRow("Characters (no spaces)", text.count { !it.isWhitespace() }.toString(), copyable = false)
        KeyValueRow("Lines / Paragraphs", "${text.lines().size} / $paragraphs", copyable = false)
        KeyValueRow("Reading Time (~220 wpm)", CryptoEngines.formatDurationSeconds(readMin * 60.0), copyable = false)
        if (topWords.isNotEmpty()) {
            KeyValueRow("Top Keywords", topWords.joinToString(", ") { "${it.key} (${it.value})" }, copyable = false)
        }
    }
}

@Composable
fun EmojiPickerScreen() {
    var query by remember { mutableStateOf("") }
    var lastCopied by remember { mutableStateOf("") }
    val context = LocalContext.current
    val items = remember(query) {
        val q = query.trim().lowercase()
        NetworkMathTextDataEngines.curatedEmojis.filter { (_, desc) -> q.isEmpty() || desc.contains(q) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(query, { query = it }, "Search emojis (rocket, key, chart...)", singleLine = true)
        if (lastCopied.isNotEmpty()) {
            KeyValueRow("Copied Emoji", lastCopied, copyable = false, valueColor = SuccessDark)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.chunked(5).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (emoji, name) ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    copyToClipboard(context, name, emoji)
                                    val cp = emoji.codePointAt(0)
                                    lastCopied = "$emoji  U+%04X  ($name)".format(cp)
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(emoji, fontSize = 26.sp)
                            }
                        }
                    }
                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
fun StringObfuscatorScreen(onSave: (String, String) -> Unit) {
    var input by remember { mutableStateOf("tok_demo_51N9xYz1234567890SecretToken") }
    var keepFirst by remember { mutableFloatStateOf(7f) }
    var keepLast by remember { mutableFloatStateOf(4f) }
    var keepSpaces by remember { mutableStateOf(true) }
    val masked = remember(input, keepFirst.toInt(), keepLast.toInt(), keepSpaces) {
        NetworkMathTextDataEngines.obfuscateString(input, keepFirst.toInt(), keepLast.toInt(), keepSpaces, '•')
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(input, { input = it }, "Secret / Sensitive String")
        Text("Keep first: ${keepFirst.toInt()} · Keep last: ${keepLast.toInt()}", style = MaterialTheme.typography.titleSmall)
        Slider(keepFirst, { keepFirst = it }, valueRange = 0f..16f)
        Slider(keepLast, { keepLast = it }, valueRange = 0f..16f)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Keep whitespace visible", style = MaterialTheme.typography.bodyMedium)
            Switch(keepSpaces, { keepSpaces = it })
        }
        ResultOutputCard("Obfuscated Output", masked, onSaveSnippet = onSave)
    }
}

@Composable
fun TextDiffScreen() {
    var original by remember { mutableStateOf("fun greet() {\n  println(\"Hello\")\n  val mode = \"online\"\n}") }
    var modified by remember { mutableStateOf("fun greet(name: String) {\n  println(\"Hello \$name\")\n  val mode = \"offline\"\n}") }
    val diff = remember(original, modified) { NetworkMathTextDataEngines.computeLineDiff(original, modified) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(original, { original = it }, "Original Text", minLines = 4)
        LabeledInputField(modified, { modified = it }, "Modified Text", minLines = 4)
        SectionTitle("Line-by-Line Diff")
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                diff.forEach { line ->
                    val (prefix, bg, fg) = when (line.type) {
                        NetworkMathTextDataEngines.DiffType.ADDED -> Triple("+", SuccessDark.copy(alpha = 0.16f), SuccessDark)
                        NetworkMathTextDataEngines.DiffType.REMOVED -> Triple("-", ErrorDark.copy(alpha = 0.16f), ErrorDark)
                        NetworkMathTextDataEngines.DiffType.SAME -> Triple(" ", androidx.compose.ui.graphics.Color.Transparent, MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(bg)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("$prefix ", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold), color = fg)
                        Text(line.text, style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily), color = fg)
                    }
                }
            }
        }
    }
}

@Composable
fun SlugGeneratorScreen() {
    var input by remember { mutableStateOf("Internationalization & Accessibility Guide 2026!") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(input, { input = it }, "Source Phrase", minLines = 2, mono = false)
        KeyValueRow("URL-Safe Slug", NetworkMathTextDataEngines.slugify(input))
        KeyValueRow("Numeronym (i18n style)", NetworkMathTextDataEngines.numeronym(input))
    }
}

// === DATA ===
@Composable
fun PhoneParserScreen() {
    var raw by remember { mutableStateOf("+1 (415) 555-0198") }
    val digitsOnly = raw.filter { it.isDigit() }
    val hasPlus = raw.trim().startsWith("+")
    val country = when {
        digitsOnly.startsWith("1") && digitsOnly.length == 11 -> "US / Canada (+1)"
        digitsOnly.startsWith("44") -> "United Kingdom (+44)"
        digitsOnly.startsWith("49") -> "Germany (+49)"
        digitsOnly.startsWith("33") -> "France (+33)"
        digitsOnly.startsWith("91") -> "India (+91)"
        digitsOnly.startsWith("92") -> "Pakistan (+92)"
        digitsOnly.startsWith("81") -> "Japan (+81)"
        else -> if (hasPlus) "International" else "Local / Unspecified"
    }
    val e164 = if (digitsOnly.isNotEmpty()) "+$digitsOnly" else ""
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(raw, { raw = it }, "Phone Number", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
        KeyValueRow("Detected Region", country, copyable = false)
        KeyValueRow("Digit Length", "${digitsOnly.length} digits (${if (digitsOnly.length in 7..15) "ITU-T E.164 Valid" else "Check length"})", copyable = false, valueColor = if (digitsOnly.length in 7..15) SuccessDark else ErrorDark)
        KeyValueRow("E.164 Format", e164)
        KeyValueRow("RFC 3966 URI", "tel:$e164")
    }
}

@Composable
fun IbanValidatorScreen() {
    var iban by remember { mutableStateOf("DE89 3704 0044 0532 0130 00") }
    val res = remember(iban) { NetworkMathTextDataEngines.validateIban(iban) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(iban, { iban = it }, "IBAN String", singleLine = true)
        MetricBadge(
            "Validation Status",
            if (res.valid) "VALID IBAN" else "INVALID",
            if (res.valid) SuccessDark else ErrorDark,
            Modifier.fillMaxWidth()
        )
        KeyValueRow("Details", res.note, copyable = false, valueColor = if (res.valid) SuccessDark else ErrorDark)
        KeyValueRow("Formatted (4-char groups)", res.formatted)
        if (res.country.isNotEmpty()) KeyValueRow("Country Code", res.country)
        if (res.checkDigits.isNotEmpty()) KeyValueRow("Check Digits", res.checkDigits)
        if (res.bban.isNotEmpty()) KeyValueRow("BBAN (Account)", res.bban)
    }
}

@Composable
fun RandomPortGeneratorScreen() {
    var seed by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    val randPort = remember(seed) { (1024..65535).random() }
    val filtered = remember(search) {
        val q = search.trim().lowercase()
        NetworkMathTextDataEngines.wellKnownPorts.filter { (port, svc) ->
            q.isEmpty() || port.toString().contains(q) || svc.lowercase().contains(q)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MetricBadge("Random Port", randPort.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            Button(onClick = { seed++ }, modifier = Modifier.height(58.dp)) {
                Icon(Icons.Rounded.Refresh, null)
                Spacer(Modifier.width(6.dp))
                Text("Roll")
            }
        }
        SectionTitle("IANA Well-Known Ports")
        LabeledInputField(search, { search = it }, "Filter port or service", singleLine = true)
        filtered.forEach { (port, svc) -> KeyValueRow("Port $port", svc) }
    }
}
