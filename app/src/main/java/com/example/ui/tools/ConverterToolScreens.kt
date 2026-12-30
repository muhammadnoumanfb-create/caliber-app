package com.example.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.tools.ConverterEngines
import com.example.ui.components.*

@Composable
fun DateTimeConverterScreen(onSave: (String, String) -> Unit) {
    var input by remember { mutableStateOf((System.currentTimeMillis() / 1000L).toString()) }
    val parsed = remember(input) { ConverterEngines.parseFlexibleDate(input) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(
            value = input,
            onValueChange = { input = it },
            label = "Unix Timestamp or ISO Date",
            placeholder = "e.g. 1767000000 or 2026-12-29T10:00:00Z",
            singleLine = true
        )
        Button(onClick = { input = (System.currentTimeMillis() / 1000L).toString() }, modifier = Modifier.fillMaxWidth()) {
            Text("Use Current Time (Now)")
        }
        parsed.fold(
            onSuccess = { ms ->
                val map = ConverterEngines.formatTimestampFormats(ms)
                map.forEach { (k, v) -> KeyValueRow(k, v) }
            },
            onFailure = { ResultOutputCard("Parse Error", it.message ?: "Invalid date", isError = true, mono = false) }
        )
    }
}

@Composable
fun BaseConverterScreen() {
    var input by remember { mutableStateOf("255") }
    var fromIdx by remember { mutableIntStateOf(2) }
    val baseLabels = listOf("Bin (2)", "Oct (8)", "Dec (10)", "Hex (16)", "Base32", "Base36")
    val baseVals = listOf(2, 8, 10, 16, 32, 36)
    var customBase by remember { mutableStateOf("12") }

    val res = remember(input, fromIdx) { ConverterEngines.convertBase(input, baseVals[fromIdx]) }
    val customRes = remember(input, fromIdx, customBase) {
        customBase.toIntOrNull()?.let { b ->
            if (b in 2..36) ConverterEngines.convertToCustomBase(input, baseVals[fromIdx], b).getOrNull() else null
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectablePillRow(baseLabels, fromIdx, { fromIdx = it })
        LabeledInputField(input, { input = it }, "Input Number (Base ${baseVals[fromIdx]})", singleLine = true)
        res.fold(
            onSuccess = { m ->
                KeyValueRow("Binary (Base 2)", m[2].orEmpty())
                KeyValueRow("Octal (Base 8)", m[8].orEmpty())
                KeyValueRow("Decimal (Base 10)", m[10].orEmpty())
                KeyValueRow("Hexadecimal (Base 16)", m[16].orEmpty())
                KeyValueRow("Base 32", m[32].orEmpty())
                KeyValueRow("Base 36", m[36].orEmpty())
            },
            onFailure = { ResultOutputCard("Invalid Number", it.message ?: "Bad input", isError = true, mono = false) }
        )
        LabeledInputField(
            customBase,
            { customBase = it.filter(Char::isDigit).take(2) },
            "Custom Output Base (2–36)",
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
        customRes?.let { KeyValueRow("Custom Base $customBase", it) }
    }
}

@Composable
fun RomanNumeralScreen() {
    var arabic by remember { mutableStateOf("2026") }
    var roman by remember { mutableStateOf("MMXXVI") }

    val toRoman = remember(arabic) {
        arabic.toIntOrNull()?.let { ConverterEngines.arabicToRoman(it) }
            ?: Result.failure(IllegalArgumentException("Enter integer 1–3999"))
    }
    val toArabic = remember(roman) { ConverterEngines.romanToArabic(roman) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionTitle("Arabic → Roman")
        LabeledInputField(
            arabic,
            { arabic = it.filter(Char::isDigit) },
            "Arabic Number (1–3999)",
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
        toRoman.fold(
            onSuccess = { KeyValueRow("Roman Numeral", it) },
            onFailure = { ResultOutputCard("Range Error", it.message ?: "", isError = true, mono = false) }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        SectionTitle("Roman → Arabic")
        LabeledInputField(roman, { roman = it }, "Roman Numeral", singleLine = true)
        toArabic.fold(
            onSuccess = { KeyValueRow("Arabic Value", it.toString()) },
            onFailure = { ResultOutputCard("Invalid Numeral", it.message ?: "", isError = true, mono = false) }
        )
    }
}

@Composable
fun Base64StringScreen(onSave: (String, String) -> Unit) {
    var mode by remember { mutableIntStateOf(0) }
    var urlSafe by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("Hello Caliber 100% Offline!") }

    val out = remember(input, mode, urlSafe) {
        if (mode == 0) Result.success(ConverterEngines.encodeBase64(input, urlSafe))
        else ConverterEngines.decodeBase64(input, urlSafe)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectablePillRow(listOf("Encode", "Decode"), mode, { mode = it })
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("URL-safe alphabet (no padding)", style = MaterialTheme.typography.bodyMedium)
            Switch(urlSafe, { urlSafe = it })
        }
        LabeledInputField(input, { input = it }, if (mode == 0) "Plain Text" else "Base64 String")
        out.fold(
            onSuccess = { ResultOutputCard(if (mode == 0) "Base64 Output" else "Decoded Text", it, onSaveSnippet = onSave) },
            onFailure = { ResultOutputCard("Decode Error", "Invalid Base64 input", isError = true, mono = false) }
        )
    }
}

@Composable
fun ColorConverterScreen() {
    var hexInput by remember { mutableStateOf("#2DD4BF") }
    val parsed = remember(hexInput) { ConverterEngines.parseHexColor(hexInput) }
    val current = parsed.getOrElse { ConverterEngines.fromRgb(45, 212, 191) }
    var rSlider by remember { mutableFloatStateOf(current.r.toFloat()) }
    var gSlider by remember { mutableFloatStateOf(current.g.toFloat()) }
    var bSlider by remember { mutableFloatStateOf(current.b.toFloat()) }
    LaunchedEffect(current.r, current.g, current.b) {
        rSlider = current.r.toFloat()
        gSlider = current.g.toFloat()
        bSlider = current.b.toFloat()
    }

    val liveColor = Color(current.r, current.g, current.b)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Real interactive 3D rotating shaded color cube!
        Surface(
            modifier = Modifier.fillMaxWidth().height(190.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, liveColor.copy(alpha = 0.45f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Interactive3DColorCube(
                    color = liveColor,
                    modifier = Modifier.fillMaxSize()
                )
                Text(
                    text = "Drag to tilt 3D swatch deck",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)
                )
            }
        }
        LabeledInputField(hexInput, { hexInput = it }, "HEX Color", placeholder = "#2DD4BF", singleLine = true)
        Text("Red: ${current.r}", style = MaterialTheme.typography.labelMedium)
        Slider(value = rSlider, onValueChange = {
            rSlider = it
            hexInput = ConverterEngines.fromRgb(it.toInt(), current.g, current.b).hex
        }, valueRange = 0f..255f)
        Text("Green: ${current.g}", style = MaterialTheme.typography.labelMedium)
        Slider(value = gSlider, onValueChange = {
            gSlider = it
            hexInput = ConverterEngines.fromRgb(current.r, it.toInt(), current.b).hex
        }, valueRange = 0f..255f)
        Text("Blue: ${current.b}", style = MaterialTheme.typography.labelMedium)
        Slider(value = bSlider, onValueChange = {
            bSlider = it
            hexInput = ConverterEngines.fromRgb(current.r, current.g, it.toInt()).hex
        }, valueRange = 0f..255f)

        KeyValueRow("HEX", current.hex)
        KeyValueRow("RGB", current.rgb)
        KeyValueRow("HSL", current.hsl)
        KeyValueRow("HSV", current.hsv)
        KeyValueRow("CMYK", current.cmyk)
        KeyValueRow("Compose Color", current.androidColor)
    }
}

@Composable
fun CaseConverterScreen() {
    var input by remember { mutableStateOf("hello world from it tools") }
    val cases = remember(input) { ConverterEngines.convertCases(input) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(input, { input = it }, "Input Text", minLines = 2)
        cases.forEach { (label, value) -> KeyValueRow(label, value) }
    }
}

@Composable
fun NatoAlphabetScreen(onSave: (String, String) -> Unit) {
    var input by remember { mutableStateOf("Caliber 42") }
    val nato = remember(input) { ConverterEngines.textToNato(input) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(input, { input = it }, "Text to Spell")
        ResultOutputCard("NATO Phonetic Alphabet", nato, mono = false, onSaveSnippet = onSave)
    }
}

@Composable
fun TextToBinaryScreen(onSave: (String, String) -> Unit) {
    var mode by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf("Hi!") }
    val result = remember(input, mode) {
        if (mode == 0) Result.success(ConverterEngines.textToBinary(input))
        else ConverterEngines.binaryToText(input)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectablePillRow(listOf("Text → Binary", "Binary → Text"), mode, { mode = it })
        LabeledInputField(input, { input = it }, if (mode == 0) "Plain Text" else "8-bit Binary Bytes")
        result.fold(
            onSuccess = { ResultOutputCard("Result", it, onSaveSnippet = onSave) },
            onFailure = { ResultOutputCard("Error", "Provide valid space-separated 8-bit binary", isError = true, mono = false) }
        )
    }
}

@Composable
fun TextToUnicodeScreen() {
    var input by remember { mutableStateOf("Hello 🚀") }
    val map = remember(input) { ConverterEngines.textToUnicodeFormats(input) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LabeledInputField(input, { input = it }, "Text or Emoji", singleLine = true)
        map.forEach { (k, v) -> KeyValueRow(k, v) }
    }
}

@Composable
fun JsonYamlTomlScreen(onSave: (String, String) -> Unit) {
    val targets = listOf("JSON → YAML", "JSON → TOML", "JSON → XML", "JSON → CSV", "YAML → JSON")
    var idx by remember { mutableIntStateOf(0) }
    var input by remember {
        mutableStateOf("""[{"name":"Caliber","offline":true,"count":81},{"name":"Compose","offline":true,"count":1}]""")
    }

    val result = remember(input, idx) {
        when (idx) {
            0 -> ConverterEngines.jsonToYaml(input)
            1 -> ConverterEngines.jsonToToml(if (input.trim().startsWith("[")) """{"items":$input}""" else input)
            2 -> ConverterEngines.jsonToXml(input)
            3 -> ConverterEngines.jsonToCsv(input)
            else -> ConverterEngines.yamlSimpleToJson(input)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectablePillRow(targets, idx, {
            idx = it
            if (it == 4 && input.trim().startsWith("[")) {
                input = "name: Caliber\noffline: true\ntools: 81\ntheme: studio"
            }
        })
        LabeledInputField(input, { input = it }, "Source Data", minLines = 5, maxLines = 12)
        result.fold(
            onSuccess = { ResultOutputCard(targets[idx], it, onSaveSnippet = onSave) },
            onFailure = { ResultOutputCard("Conversion Error", it.message ?: "Check input syntax", isError = true, mono = false) }
        )
    }
}

@Composable
fun ListConverterScreen(onSave: (String, String) -> Unit) {
    var input by remember { mutableStateOf("banana\napple\ncherry\napple\n  date  \n") }
    var trim by remember { mutableStateOf(true) }
    var dedupe by remember { mutableStateOf(true) }
    var lower by remember { mutableStateOf(false) }
    var sortMode by remember { mutableIntStateOf(1) }
    var prefix by remember { mutableStateOf("") }
    var suffix by remember { mutableStateOf("") }
    var sepIdx by remember { mutableIntStateOf(0) }
    val sepLabels = listOf("Newline", "Comma", "Comma+Space", "Semicolon", "Space")
    val seps = listOf("\n", ",", ", ", ";", " ")

    val output = remember(input, trim, dedupe, lower, sortMode, prefix, suffix, sepIdx) {
        ConverterEngines.transformList(input, trim, true, dedupe, sortMode, lower, prefix, suffix, seps[sepIdx])
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(input, { input = it }, "Input Lines", minLines = 4)
        SelectablePillRow(listOf("No Sort", "A → Z", "Z → A", "Reverse"), sortMode, { sortMode = it })
        SelectablePillRow(sepLabels, sepIdx, { sepIdx = it })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LabeledInputField(prefix, { prefix = it }, "Prefix", singleLine = true, modifier = Modifier.weight(1f))
            LabeledInputField(suffix, { suffix = it }, "Suffix", singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Trim whitespace", style = MaterialTheme.typography.bodyMedium)
            Switch(trim, { trim = it })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Deduplicate items", style = MaterialTheme.typography.bodyMedium)
            Switch(dedupe, { dedupe = it })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Lowercase all", style = MaterialTheme.typography.bodyMedium)
            Switch(lower, { lower = it })
        }
        ResultOutputCard("Transformed List", output, onSaveSnippet = onSave)
    }
}
