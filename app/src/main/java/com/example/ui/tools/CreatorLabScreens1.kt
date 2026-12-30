package com.example.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tools.CreatorLabEngines
import com.example.ui.components.*
import com.example.ui.theme.SuccessDark

// === 1. RANDOM ADDRESS GENERATOR (Synthetic test/mockup formats for 12 countries) ===
@Composable
fun RandomAddressScreen(onSave: (String, String) -> Unit) {
    val context = LocalContext.current
    val countries = CreatorLabEngines.countryNames
    var countryIdx by remember { mutableIntStateOf(0) }
    var seed by remember { mutableLongStateOf(1L) }

    val addr = remember(countryIdx, seed) {
        CreatorLabEngines.generateAddress(countries[countryIdx], seed)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "Generates synthetic placeholder formats for UI testing, forms & demos — not real people or residences.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(10.dp)
            )
        }

        SectionTitle("Select Country (${countries.size})")
        SelectablePillRow(countries, countryIdx, { countryIdx = it; seed++ })

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { seed++ },
                modifier = Modifier.weight(1f).height(48.dp).testTag("gen_address_btn")
            ) {
                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Generate New")
            }
            FilledTonalButton(
                onClick = { copyToClipboard(context, "${addr.countryCode} Address", addr.formattedBlock) },
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy All")
            }
        }

        KeyValueRow("Placeholder Name", addr.fullName)
        KeyValueRow("Street Address", addr.street)
        KeyValueRow("City", addr.city)
        KeyValueRow("State / Region", addr.stateRegion)
        KeyValueRow("Postal / ZIP Code", addr.postalCode)
        KeyValueRow("Sample Phone", addr.phone)

        ResultOutputCard("Full Address (${addr.countryCode})", addr.formattedBlock, onSaveSnippet = onSave)
    }
}

// === 2. SOCIAL USERNAME GENERATOR ===
@Composable
fun UsernameGeneratorScreen(onSave: (String, String) -> Unit) {
    val context = LocalContext.current
    var keyword by remember { mutableStateOf("nouman") }
    val vibes = CreatorLabEngines.usernameVibes
    var vibeIdx by remember { mutableIntStateOf(0) }
    var includeNumbers by remember { mutableStateOf(false) }
    var useSeparator by remember { mutableStateOf(true) }
    var seed by remember { mutableLongStateOf(1L) }
    var copiedMsg by remember { mutableStateOf<String?>(null) }

    val handles = remember(keyword, vibeIdx, includeNumbers, useSeparator, seed) {
        CreatorLabEngines.generateUsernames(keyword, vibes[vibeIdx], includeNumbers, useSeparator, seed)
    }

    val cleanLen = keyword.trim().length
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(
            value = keyword,
            onValueChange = { keyword = it },
            label = "Base Name or Niche Keyword",
            singleLine = true,
            mono = false
        )
        SelectablePillRow(vibes, vibeIdx, { vibeIdx = it; seed++ })
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Include underscore / dot", style = MaterialTheme.typography.bodyMedium)
            Switch(useSeparator, { useSeparator = it; seed++ })
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Add lucky numbers", style = MaterialTheme.typography.bodyMedium)
            Switch(includeNumbers, { includeNumbers = it; seed++ })
        }

        Button(
            onClick = { seed++ },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("gen_usernames_btn")
        ) {
            Icon(Icons.Rounded.Casino, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Generate 12 Fresh Handles")
        }

        copiedMsg?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = SuccessDark) }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            handles.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    pair.forEach { h ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    copyToClipboard(context, "Username", "@$h")
                                    copiedMsg = "Copied @$h"
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "@$h",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.Rounded.ContentCopy, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        OutlinedButton(
            onClick = { onSave("Usernames ($keyword)", handles.joinToString("\n") { "@$it" }) },
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Rounded.BookmarkAdd, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Save List to Vault")
        }

        SectionTitle("Platform Handle Limits")
        KeyValueRow("X / Twitter (max 15)", "${if (cleanLen <= 15) "Fits" else "Shorten"} · base $cleanLen/15", copyable = false)
        KeyValueRow("TikTok (max 24)", "${if (cleanLen <= 24) "Fits" else "Shorten"} · base $cleanLen/24", copyable = false)
        KeyValueRow("Instagram / YouTube (max 30)", "${if (cleanLen <= 30) "Fits" else "Shorten"} · base $cleanLen/30", copyable = false)
    }
}

// === 3. VIDEO HOOK & SCRIPT BUILDER ===
@Composable
fun VideoScriptBuilderScreen(onSave: (String, String) -> Unit) {
    val context = LocalContext.current
    var topic by remember { mutableStateOf("making blurry phone photos sharp") }
    val formats = CreatorLabEngines.scriptFormats
    var formatIdx by remember { mutableIntStateOf(0) }

    val script = remember(topic, formatIdx) {
        CreatorLabEngines.buildVideoScript(topic, formats[formatIdx])
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(
            value = topic,
            onValueChange = { topic = it },
            label = "Video Topic / Idea",
            minLines = 2,
            mono = false
        )
        SelectablePillRow(formats, formatIdx, { formatIdx = it })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Format", script.format, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            MetricBadge("Target Length", script.estDuration, SuccessDark, Modifier.weight(1f))
        }
        SectionTitle("3 Scroll-Stopping Hook Options", "Tap copy to pick your favorite opening line.")
        script.hooks.forEachIndexed { i, hook ->
            KeyValueRow("Hook ${i + 1}", hook)
        }
        ResultOutputCard("Structured Video Script", script.fullScript, mono = false, onSaveSnippet = onSave)
        Button(
            onClick = { shareText(context, "Script: $topic", script.fullScript) },
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Share Script")
        }
    }
}
