package com.example.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.tools.CryptoEngines
import com.example.tools.NetworkMathTextDataEngines
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SuccessDark
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

@Composable
fun Ipv4SubnetScreen() {
    var cidr by remember { mutableStateOf("192.168.10.42/24") }
    val res = remember(cidr) { NetworkMathTextDataEngines.calculateSubnet(cidr) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(cidr, { cidr = it }, "IPv4 / CIDR", singleLine = true, placeholder = "192.168.1.0/24")
        res.fold(
            onSuccess = { s ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricBadge("Usable Hosts", "%,d".format(s.usableHosts), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    MetricBadge("Total IPs", "%,d".format(s.totalHosts), MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                }
                KeyValueRow("Normalized CIDR", s.cidr)
                KeyValueRow("Network Address", s.network)
                KeyValueRow("Broadcast Address", s.broadcast)
                KeyValueRow("Subnet Mask", s.mask)
                KeyValueRow("Wildcard Mask", s.wildcard)
                KeyValueRow("Usable Host Range", "${s.firstHost}  →  ${s.lastHost}")
                KeyValueRow("Class & Scope", "${s.ipClass} · ${if (s.isPrivate) "Private (RFC 1918)" else "Public"}")
                KeyValueRow("Binary IPv4", s.binaryIp)
            },
            onFailure = { ResultOutputCard("Invalid CIDR", it.message ?: "Bad address", isError = true, mono = false) }
        )
    }
}

@Composable
fun Ipv4ConverterScreen() {
    var ip by remember { mutableStateOf("192.168.1.1") }
    val res = remember(ip) { NetworkMathTextDataEngines.convertIpv4(ip) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(ip, { ip = it }, "IPv4 Address", singleLine = true)
        res.fold(
            onSuccess = { map -> map.forEach { (k, v) -> KeyValueRow(k, v) } },
            onFailure = { ResultOutputCard("Invalid IPv4", it.message ?: "", isError = true, mono = false) }
        )
    }
}

@Composable
fun Ipv4RangeExpanderScreen(onSave: (String, String) -> Unit) {
    var startIp by remember { mutableStateOf("192.168.1.0") }
    var endIp by remember { mutableStateOf("192.168.1.190") }
    val res = remember(startIp, endIp) { NetworkMathTextDataEngines.expandIpv4RangeToCidrs(startIp, endIp) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(startIp, { startIp = it }, "Start IPv4", singleLine = true)
        LabeledInputField(endIp, { endIp = it }, "End IPv4", singleLine = true)
        res.fold(
            onSuccess = { cidrs ->
                ResultOutputCard("Covering CIDR Blocks (${cidrs.size})", cidrs.joinToString("\n"), onSaveSnippet = onSave)
            },
            onFailure = { ResultOutputCard("Range Error", it.message ?: "", isError = true, mono = false) }
        )
    }
}

@Composable
fun Ipv6UlaGeneratorScreen() {
    var seed by remember { mutableIntStateOf(0) }
    val map = remember(seed) { NetworkMathTextDataEngines.generateIpv6Ula() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = { seed++ }, modifier = Modifier.fillMaxWidth().height(50.dp)) {
            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Generate New RFC 4193 Prefix")
        }
        map.forEach { (k, v) -> KeyValueRow(k, v) }
    }
}

@Composable
fun MacGeneratorScreen(onSave: (String, String) -> Unit) {
    var prefix by remember { mutableStateOf("DC:A6:32") }
    var count by remember { mutableFloatStateOf(5f) }
    var sepIdx by remember { mutableIntStateOf(0) }
    val seps = listOf(":", "-", ".", "")
    val sepLabels = listOf("Colon :", "Dash -", "Cisco .", "None")
    var upper by remember { mutableStateOf(true) }
    var seed by remember { mutableIntStateOf(0) }

    val macs = remember(prefix, count.toInt(), sepIdx, upper, seed) {
        NetworkMathTextDataEngines.generateMacAddresses(count.toInt(), prefix, seps[sepIdx], upper)
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(prefix, { prefix = it }, "Optional OUI Prefix", singleLine = true)
        SelectablePillRow(sepLabels, sepIdx, { sepIdx = it })
        Text("Quantity: ${count.toInt()}", style = MaterialTheme.typography.titleSmall)
        Slider(count, { count = it }, valueRange = 1f..30f)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Uppercase hex", style = MaterialTheme.typography.bodyMedium)
            Switch(upper, { upper = it })
        }
        Button(onClick = { seed++ }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Regenerate MACs")
        }
        ResultOutputCard("MAC Addresses", macs.joinToString("\n"), onSaveSnippet = onSave)
    }
}

@Composable
fun MacLookupScreen() {
    var mac by remember { mutableStateOf("DC:A6:32:12:34:56") }
    val vendor = remember(mac) { NetworkMathTextDataEngines.lookupMacVendor(mac) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(mac, { mac = it }, "MAC Address or OUI Prefix", singleLine = true)
        ResultOutputCard("Detected Vendor (Offline OUI DB)", vendor, mono = false, badge = "OUI")
        SectionTitle("Quick Examples")
        SelectablePillRow(
            options = listOf("Raspberry Pi", "Apple", "Espressif", "VMware", "Google"),
            selectedIndex = -1,
            onSelected = { idx ->
                mac = listOf("DC:A6:32:00:00:01", "A4:83:E7:00:00:01", "24:0A:C4:00:00:01", "00:50:56:00:00:01", "3C:5A:B4:00:00:01")[idx]
            }
        )
    }
}

// === MATH ===
@Composable
fun MathEvaluatorScreen() {
    var expr by remember { mutableStateOf("(sqrt(144) + 3^4) * sin(30) + pi") }
    val res = remember(expr) { NetworkMathTextDataEngines.evaluateExpression(expr) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(expr, { expr = it }, "Expression", singleLine = true)
        SelectablePillRow(
            options = listOf("sqrt()", "sin()", "cos()", "log()", "pi", "^"),
            selectedIndex = -1,
            onSelected = { i ->
                expr += listOf("sqrt(16)", "sin(45)", "cos(60)", "log(100)", "pi", "^2")[i]
            }
        )
        res.fold(
            onSuccess = { v ->
                val formatted = if (v == v.toLong().toDouble() && kotlin.math.abs(v) < 1e15) v.toLong().toString() else "%.8g".format(v)
                KeyValueRow("Evaluated Result", formatted, valueColor = MaterialTheme.colorScheme.primary)
            },
            onFailure = { ResultOutputCard("Syntax Error", it.message ?: "Bad expression", isError = true, mono = false) }
        )
    }
}

@Composable
fun EtaCalculatorScreen() {
    var total by remember { mutableStateOf("10000") }
    var rate by remember { mutableStateOf("250") }
    var unitIdx by remember { mutableIntStateOf(0) }
    val units = listOf("per sec", "per min", "per hour")
    val mult = listOf(1.0, 1.0 / 60.0, 1.0 / 3600.0)

    val t = total.toDoubleOrNull() ?: 0.0
    val r = rate.toDoubleOrNull() ?: 0.0
    val secs = if (r > 0) t / (r * mult[unitIdx]) else 0.0
    val sdf = remember { SimpleDateFormat("EEE, MMM dd · HH:mm:ss", Locale.getDefault()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(total, { total = it }, "Total Items / MB", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        LabeledInputField(rate, { rate = it }, "Processing Rate", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        SelectablePillRow(units, unitIdx, { unitIdx = it })
        if (secs > 0) {
            MetricBadge("Estimated Duration", CryptoEngines.formatDurationSeconds(secs), MaterialTheme.colorScheme.primary, Modifier.fillMaxWidth())
            KeyValueRow("Completion Timestamp", sdf.format(Date(System.currentTimeMillis() + (secs * 1000).toLong())))
        }
    }
}

@Composable
fun PercentageCalculatorScreen() {
    var a1 by remember { mutableStateOf("15") }
    var b1 by remember { mutableStateOf("240") }
    var a2 by remember { mutableStateOf("45") }
    var b2 by remember { mutableStateOf("180") }
    var a3 by remember { mutableStateOf("80") }
    var b3 by remember { mutableStateOf("120") }

    val r1 = (a1.toDoubleOrNull() ?: 0.0) / 100.0 * (b1.toDoubleOrNull() ?: 0.0)
    val r2 = (b2.toDoubleOrNull() ?: 0.0).let { if (it == 0.0) 0.0 else (a2.toDoubleOrNull() ?: 0.0) / it * 100.0 }
    val r3 = (a3.toDoubleOrNull() ?: 0.0).let { if (it == 0.0) 0.0 else ((b3.toDoubleOrNull() ?: 0.0) - it) / it * 100.0 }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("What is X% of Y?")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LabeledInputField(a1, { a1 = it }, "X (%)", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            LabeledInputField(b1, { b1 = it }, "Y", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
        }
        KeyValueRow("Result", "%.4g".format(r1))

        HorizontalDivider()
        SectionTitle("X is what % of Y?")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LabeledInputField(a2, { a2 = it }, "X", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            LabeledInputField(b2, { b2 = it }, "Y", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
        }
        KeyValueRow("Percentage", "%.2f%%".format(r2))

        HorizontalDivider()
        SectionTitle("Percentage Change (From → To)")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LabeledInputField(a3, { a3 = it }, "From", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            LabeledInputField(b3, { b3 = it }, "To", singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
        }
        KeyValueRow("Delta", "%+.2f%%".format(r3), valueColor = if (r3 >= 0) SuccessDark else MaterialTheme.colorScheme.error)
    }
}

@Composable
fun BenchmarkBuilderScreen() {
    var samplesText by remember { mutableStateOf("12.4, 11.8, 13.1, 12.0, 11.5, 14.2, 12.2") }
    var suiteB by remember { mutableStateOf("18.6, 17.9, 19.4, 18.2, 20.1, 17.5") }

    fun stats(raw: String): Triple<Double, Double, Double> {
        val nums = raw.split(Regex("[,\\s]+")).mapNotNull { it.toDoubleOrNull() }.sorted()
        if (nums.isEmpty()) return Triple(0.0, 0.0, 0.0)
        val mean = nums.average()
        val median = if (nums.size % 2 == 0) (nums[nums.size / 2 - 1] + nums[nums.size / 2]) / 2.0 else nums[nums.size / 2]
        val variance = nums.sumOf { (it - mean) * (it - mean) } / nums.size
        return Triple(mean, median, sqrt(variance))
    }

    val (meanA, medA, stdA) = remember(samplesText) { stats(samplesText) }
    val (meanB, medB, stdB) = remember(suiteB) { stats(suiteB) }
    val maxMean = maxOf(meanA, meanB, 0.001)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(samplesText, { samplesText = it }, "Suite A timings (ms, comma-separated)")
        LabeledInputField(suiteB, { suiteB = it }, "Suite B timings (ms, comma-separated)")
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Relative Latency Comparison (lower is faster)", style = MaterialTheme.typography.titleSmall)
                BarRow("Suite A", meanA, (meanA / maxMean).toFloat(), MaterialTheme.colorScheme.primary)
                BarRow("Suite B", meanB, (meanB / maxMean).toFloat(), MaterialTheme.colorScheme.secondary)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("A Mean / Med", "%.2f / %.2f".format(meanA, medA), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            MetricBadge("A Std Dev", "±%.2f ms".format(stdA), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("B Mean / Med", "%.2f / %.2f".format(meanB, medB), MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
            MetricBadge("B Std Dev", "±%.2f ms".format(stdB), MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
        }
        if (meanA > 0 && meanB > 0) {
            val winner = if (meanA < meanB) "Suite A is %.2f× faster".format(meanB / meanA) else "Suite B is %.2f× faster".format(meanA / meanB)
            KeyValueRow("Verdict", winner, copyable = false, valueColor = SuccessDark)
        }
    }
}

@Composable
private fun BarRow(label: String, value: Double, fraction: Float, color: androidx.compose.ui.graphics.Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text("%.2f ms".format(value), style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.background)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .clip(RoundedCornerShape(50))
                    .background(color)
            )
        }
    }
}
