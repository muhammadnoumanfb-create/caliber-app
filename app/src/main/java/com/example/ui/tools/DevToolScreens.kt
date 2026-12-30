package com.example.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tools.WebAndDevEngines
import com.example.ui.components.*
import com.example.ui.theme.ErrorDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.SuccessDark

@Composable
fun JsonFormatterScreen(onSave: (String, String) -> Unit) {
    var input by remember { mutableStateOf("""{"app":"Caliber","tools":81,"offline":true,"stack":["Kotlin","Compose","M3"]}""") }
    var indentIdx by remember { mutableIntStateOf(0) }
    var sortKeys by remember { mutableStateOf(false) }
    val indents = listOf(2, 4, 0)
    val labels = listOf("2 Spaces", "4 Spaces", "Minify")

    val res = remember(input, indentIdx, sortKeys) {
        WebAndDevEngines.formatJson(input, indents[indentIdx], sortKeys)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(input, { input = it }, "JSON Input", minLines = 5, maxLines = 12)
        SelectablePillRow(labels, indentIdx, { indentIdx = it })
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Sort object keys alphabetically", style = MaterialTheme.typography.bodyMedium)
            Switch(sortKeys, { sortKeys = it })
        }
        res.fold(
            onSuccess = { out ->
                ResultOutputCard("Formatted JSON", out, onSaveSnippet = onSave, badge = "${out.toByteArray().size} B")
            },
            onFailure = { ResultOutputCard("JSON Syntax Error", it.message ?: "Invalid JSON", isError = true, mono = false) }
        )
    }
}

@Composable
fun JsonDiffScreen(onSave: (String, String) -> Unit) {
    var left by remember { mutableStateOf("""{"name":"it-tools","version":1,"offline":true,"theme":"light"}""") }
    var right by remember { mutableStateOf("""{"name":"it-tools","version":2,"offline":true,"motion":"3d"}""") }
    val res = remember(left, right) { WebAndDevEngines.diffJson(left, right) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(left, { left = it }, "Original JSON", minLines = 3)
        LabeledInputField(right, { right = it }, "Modified JSON", minLines = 3)
        res.fold(
            onSuccess = { changes ->
                if (changes.isEmpty()) {
                    ResultOutputCard("Diff Result", "Both JSON objects are structurally identical.", mono = false)
                } else {
                    ResultOutputCard(
                        "Structural Changes (${changes.size})",
                        changes.joinToString("\n"),
                        onSaveSnippet = onSave
                    )
                }
            },
            onFailure = { ResultOutputCard("JSON Error", it.message ?: "Invalid JSON", isError = true, mono = false) }
        )
    }
}

@Composable
fun SqlFormatterScreen(onSave: (String, String) -> Unit) {
    var input by remember { mutableStateOf("select id, name, email from users inner join orders on users.id = orders.user_id where status = 'active' and total > 100 order by created_at desc limit 20;") }
    var mode by remember { mutableIntStateOf(0) }
    val formatted = remember(input, mode) { WebAndDevEngines.formatSql(input, mode == 1) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectablePillRow(listOf("Prettify", "Minify"), mode, { mode = it })
        LabeledInputField(input, { input = it }, "SQL Query", minLines = 4)
        ResultOutputCard("Formatted SQL", formatted, onSaveSnippet = onSave)
    }
}

@Composable
fun XmlFormatterScreen(onSave: (String, String) -> Unit) {
    var input by remember { mutableStateOf("""<manifest><application label="Caliber"><activity name=".MainActivity" exported="true"/></application></manifest>""") }
    var mode by remember { mutableIntStateOf(0) }
    val formatted = remember(input, mode) { WebAndDevEngines.formatXml(input, mode == 1) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectablePillRow(listOf("Prettify", "Minify"), mode, { mode = it })
        LabeledInputField(input, { input = it }, "XML Input", minLines = 4)
        ResultOutputCard("Formatted XML", formatted, onSaveSnippet = onSave)
    }
}

@Composable
fun CrontabGeneratorScreen(onSave: (String, String) -> Unit) {
    var expr by remember { mutableStateOf("*/15 9-17 * * 1-5") }
    val presets = listOf(
        "Every min" to "* * * * *",
        "Every 15m" to "*/15 * * * *",
        "Daily 9AM" to "0 9 * * *",
        "Weekdays" to "0 9 * * 1-5",
        "Weekly" to "0 0 * * 0",
    )
    val res = remember(expr) { WebAndDevEngines.describeCron(expr) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(expr, { expr = it }, "Cron Expression (min hr dom mon dow)", singleLine = true)
        SelectablePillRow(presets.map { it.first }, -1, { idx -> expr = presets[idx].second })
        res.fold(
            onSuccess = { (desc, next) ->
                ResultOutputCard("Human Description", desc, mono = false, onSaveSnippet = onSave, badge = "5-FIELD")
                SectionTitle("Next 5 Scheduled Runs")
                next.forEachIndexed { idx, run -> KeyValueRow("Run #${idx + 1}", run, copyable = false) }
            },
            onFailure = { ResultOutputCard("Invalid Cron", it.message ?: "Check syntax", isError = true, mono = false) }
        )
    }
}

@Composable
fun RegexTesterScreen() {
    var pattern by remember { mutableStateOf("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Z|a-z]{2,}\\b") }
    var sample by remember { mutableStateOf("Contact dev@example.com or support@it-tools.tech for offline builds. Invalid: test@") }
    var ignoreCase by remember { mutableStateOf(true) }
    var multiline by remember { mutableStateOf(false) }

    val regexRes = remember(pattern, ignoreCase, multiline) {
        runCatching {
            val opts = buildSet {
                if (ignoreCase) add(RegexOption.IGNORE_CASE)
                if (multiline) add(RegexOption.MULTILINE)
            }
            Regex(pattern, opts)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(pattern, { pattern = it }, "Regular Expression", singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Text("Ignore case (i)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(ignoreCase, { ignoreCase = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Text("Multiline (m)", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(multiline, { multiline = it })
            }
        }
        LabeledInputField(sample, { sample = it }, "Test String", minLines = 3)
        regexRes.fold(
            onSuccess = { regex ->
                val matches = remember(regex, sample) { regex.findAll(sample).toList() }
                MetricBadge("Matches Found", "${matches.size}", if (matches.isNotEmpty()) SuccessDark else MaterialTheme.colorScheme.onSurfaceVariant)
                val highlightBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                val highlightFg = MaterialTheme.colorScheme.primary
                val annotated = remember(sample, matches, highlightBg, highlightFg) {
                    buildAnnotatedString {
                        append(sample)
                        matches.forEach { m ->
                            addStyle(
                                SpanStyle(background = highlightBg, color = highlightFg, fontWeight = FontWeight.Bold),
                                m.range.first,
                                m.range.last + 1
                            )
                        }
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(annotated, style = MonoTextStyle, modifier = Modifier.padding(14.dp))
                }
                matches.take(15).forEachIndexed { idx, m ->
                    KeyValueRow("Match #${idx + 1} [${m.range.first}..${m.range.last}]", m.value)
                }
            },
            onFailure = { ResultOutputCard("Regex Error", it.message ?: "Bad pattern", isError = true, mono = false) }
        )
    }
}

@Composable
fun ChmodCalculatorScreen() {
    var ownerR by remember { mutableStateOf(true) }
    var ownerW by remember { mutableStateOf(true) }
    var ownerX by remember { mutableStateOf(true) }
    var groupR by remember { mutableStateOf(true) }
    var groupW by remember { mutableStateOf(false) }
    var groupX by remember { mutableStateOf(true) }
    var otherR by remember { mutableStateOf(true) }
    var otherW by remember { mutableStateOf(false) }
    var otherX by remember { mutableStateOf(true) }

    fun oct(r: Boolean, w: Boolean, x: Boolean) = (if (r) 4 else 0) + (if (w) 2 else 0) + (if (x) 1 else 0)
    fun sym(r: Boolean, w: Boolean, x: Boolean) = "${if (r) 'r' else '-'}${if (w) 'w' else '-'}${if (x) 'x' else '-'}"

    val octal = "${oct(ownerR, ownerW, ownerX)}${oct(groupR, groupW, groupX)}${oct(otherR, otherW, otherX)}"
    val symbolic = "${sym(ownerR, ownerW, ownerX)}${sym(groupR, groupW, groupX)}${sym(otherR, otherW, otherX)}"

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Octal", octal, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            MetricBadge("Symbolic", symbolic, MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
        }
        KeyValueRow("CLI Command", "chmod $octal filename")
        PermCard("Owner (User)", ownerR, ownerW, ownerX, { ownerR = it }, { ownerW = it }, { ownerX = it })
        PermCard("Group", groupR, groupW, groupX, { groupR = it }, { groupW = it }, { groupX = it })
        PermCard("Public (Others)", otherR, otherW, otherX, { otherR = it }, { otherW = it }, { otherX = it })
    }
}

@Composable
private fun PermCard(
    title: String,
    r: Boolean, w: Boolean, x: Boolean,
    onR: (Boolean) -> Unit, onW: (Boolean) -> Unit, onX: (Boolean) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                PermChip("Read (4)", r) { onR(!r) }
                PermChip("Write (2)", w) { onW(!w) }
                PermChip("Exec (1)", x) { onX(!x) }
            }
        }
    }
}

@Composable
private fun PermChip(label: String, active: Boolean, onToggle: () -> Unit) {
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onToggle),
        shape = RoundedCornerShape(10.dp),
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun DockerRunComposeScreen(onSave: (String, String) -> Unit) {
    var input by remember {
        mutableStateOf("docker run -d --name redis-cache -p 6379:6379 -v redis_data:/data -e REDIS_PASSWORD=secret --restart unless-stopped redis:7-alpine")
    }
    val yaml = remember(input) { WebAndDevEngines.dockerRunToCompose(input) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(input, { input = it }, "docker run Command", minLines = 3)
        ResultOutputCard("docker-compose.yml", yaml, onSaveSnippet = onSave)
    }
}

@Composable
fun GitCheatsheetScreen() {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        val q = query.trim().lowercase()
        WebAndDevEngines.gitCheatsheet.filter {
            q.isEmpty() || it.group.lowercase().contains(q) || it.desc.lowercase().contains(q) || it.cmd.lowercase().contains(q)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LabeledInputField(query, { query = it }, "Search Git commands", singleLine = true)
        filtered.forEach { g ->
            KeyValueRow("${g.group} · ${g.desc}", g.cmd)
        }
    }
}

@Composable
fun KeycodeInfoScreen() {
    var input by remember { mutableStateOf("A") }
    val ch = input.firstOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(input, { input = it.take(1) }, "Single Character / Key", singleLine = true)
        if (ch != null) {
            val code = ch.code
            KeyValueRow("Character", ch.toString())
            KeyValueRow("Decimal (ASCII / Code Point)", code.toString())
            KeyValueRow("Hexadecimal", "0x${code.toString(16).uppercase()}")
            KeyValueRow("Octal", "0${code.toString(8)}")
            KeyValueRow("Binary (8-bit+)", code.toString(2).padStart(8, '0'))
            KeyValueRow("Unicode Escape", "\\u%04x".format(code))
            KeyValueRow("HTML Entity", "&#$code;")
        }
    }
}

@Composable
fun EmailNormalizerScreen() {
    var input by remember { mutableStateOf("John.Doe+newsletter@Googlemail.com") }
    val normalized = remember(input) { WebAndDevEngines.normalizeEmail(input) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(input, { input = it }, "Email Address", singleLine = true)
        ResultOutputCard("Normalized Canonical Email", normalized, badge = "CANONICAL")
    }
}
