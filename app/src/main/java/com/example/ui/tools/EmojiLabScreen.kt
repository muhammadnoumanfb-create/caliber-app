package com.example.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tools.EverydayFunEngines
import com.example.tools.FontsAndEmojiEngines
import com.example.ui.components.*
import com.example.ui.theme.SuccessDark

@Composable
fun EmojiGeneratorScreen(onSave: (String, String) -> Unit) {
    val context = LocalContext.current
    val tabs = listOf("Combo", "Browse (300+)", "Decorate", "Kaomoji")
    var tabIdx by remember { mutableIntStateOf(0) }

    val moodKeys = remember { FontsAndEmojiEngines.emojiMoodPacks.keys.toList() }
    var moodIdx by remember { mutableIntStateOf(0) }
    var count by remember { mutableFloatStateOf(5f) }
    val sepLabels = listOf("Space", "None", "• Dot", "— Dash", "✨")
    val sepValues = listOf(" ", "", " • ", " — ", " ✨ ")
    var sepIdx by remember { mutableIntStateOf(0) }
    var uniqueOnly by remember { mutableStateOf(true) }
    var seed by remember { mutableLongStateOf(1L) }
    var storySeed by remember { mutableLongStateOf(3L) }

    var searchQuery by remember { mutableStateOf("") }
    var browseMoodIdx by remember { mutableIntStateOf(0) }
    val browseMoods = remember { listOf("All") + moodKeys }
    var tray by remember { mutableStateOf("") }
    var recent by remember { mutableStateOf<List<String>>(emptyList()) }

    var decorateInput by remember { mutableStateOf("Good morning everyone") }
    var betweenWords by remember { mutableStateOf(true) }
    var decSeed by remember { mutableLongStateOf(5L) }

    var statusNote by remember { mutableStateOf<String?>(null) }

    fun markCopied(label: String, text: String, trackRecent: String? = null) {
        copyToClipboard(context, label, text)
        statusNote = "Copied: $text"
        if (trackRecent != null) {
            recent = (listOf(trackRecent) + recent).distinct().take(10)
        }
    }

    val combo = remember(moodIdx, count.toInt(), sepIdx, uniqueOnly, seed) {
        FontsAndEmojiEngines.generateEmojiCombo(moodKeys[moodIdx], count.toInt(), sepValues[sepIdx], uniqueOnly, seed)
    }
    val story = remember(storySeed) { EverydayFunEngines.generateEmojiStory(storySeed) }
    val decorated = remember(decorateInput, moodIdx, betweenWords, decSeed) {
        FontsAndEmojiEngines.decorateTextWithEmojis(decorateInput, moodKeys[moodIdx], betweenWords, decSeed)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectablePillRow(tabs, tabIdx, { tabIdx = it })

        statusNote?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = SuccessDark, maxLines = 1)
        }

        when (tabIdx) {
            0 -> {
                // === COMBO GENERATOR ===
                SelectablePillRow(moodKeys, moodIdx, { moodIdx = it; seed++ })
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = combo,
                            fontSize = 28.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { seed++ },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("emoji_shuffle_btn")
                            ) {
                                Icon(Icons.Rounded.Casino, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Shuffle")
                            }
                            FilledTonalButton(
                                onClick = { markCopied("Emoji Combo", combo) },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy")
                            }
                            FilledTonalIconButton(
                                onClick = { shareText(context, "Emoji Combo", combo) },
                                modifier = Modifier.size(48.dp)
                            ) { Icon(Icons.Rounded.Share, "Share combo", modifier = Modifier.size(18.dp)) }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        Text("Count: ${count.toInt()} emojis", style = MaterialTheme.typography.labelMedium)
                        Slider(count, { count = it }, valueRange = 2f..12f, steps = 9)
                        Text("Separator", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SelectablePillRow(sepLabels, sepIdx, { sepIdx = it })
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("No duplicate emojis", style = MaterialTheme.typography.bodyMedium)
                            Switch(uniqueOnly, { uniqueOnly = it })
                        }
                    }
                }

                SectionTitle("Random Emoji Story", "Fun 4-step caption or reel prompt.")
                ResultOutputCard(title = story.second, value = story.first, mono = false, onSaveSnippet = onSave)
                OutlinedButton(onClick = { storySeed++ }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Emoji Story")
                }
            }

            1 -> {
                // === SEARCH & BROWSE 300+ EMOJIS + BUILD TRAY ===
                if (tray.isNotEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(tray, fontSize = 22.sp, modifier = Modifier.weight(1f), maxLines = 2)
                            IconButton(onClick = { markCopied("Emoji Mix", tray) }) {
                                Icon(Icons.Rounded.ContentCopy, "Copy tray", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { tray = "" }) {
                                Icon(Icons.Rounded.Backspace, "Clear tray")
                            }
                        }
                    }
                }
                if (recent.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Recent:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        recent.forEach { e ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        tray += e
                                        markCopied("Emoji", e)
                                    }
                            ) {
                                Text(e, fontSize = 20.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }
                        }
                    }
                }
                LabeledInputField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = "Search emoji (fire, pizza, heart, cat...)",
                    singleLine = true,
                    mono = false
                )
                SelectablePillRow(browseMoods, browseMoodIdx, { browseMoodIdx = it })
                val results = remember(searchQuery, browseMoodIdx) {
                    FontsAndEmojiEngines.searchEmojis(searchQuery, browseMoods[browseMoodIdx])
                }
                Text("${results.size} emojis · tap to add & copy", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    results.chunked(6).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { entry ->
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            tray += entry.emoji
                                            markCopied(entry.mood, entry.emoji, entry.emoji)
                                        },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(entry.emoji, fontSize = 22.sp)
                                    }
                                }
                            }
                            repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }

            2 -> {
                // === EMOJI TEXT DECORATOR ===
                LabeledInputField(
                    value = decorateInput,
                    onValueChange = { decorateInput = it },
                    label = "Type or paste your text",
                    minLines = 2,
                    mono = false
                )
                SelectablePillRow(moodKeys, moodIdx, { moodIdx = it; decSeed++ })
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Place emojis between every word", style = MaterialTheme.typography.bodyMedium)
                    Switch(betweenWords, { betweenWords = it })
                }
                ResultOutputCard(
                    title = "Decorated Caption",
                    value = decorated,
                    mono = false,
                    onSaveSnippet = onSave
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { decSeed++ }, modifier = Modifier.weight(1f).height(48.dp)) {
                        Icon(Icons.Rounded.Casino, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Remix Emojis")
                    }
                    FilledTonalButton(
                        onClick = { shareText(context, "Decorated Text", decorated) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }

            3 -> {
                // === 24+ KAOMOJI FACES ===
                SectionTitle("24 Expressive Kaomoji Faces", "Tap any face to copy instantly.")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FontsAndEmojiEngines.expandedKaomoji.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            pair.forEach { (label, face) ->
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 56.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { markCopied(label, face) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(face, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
