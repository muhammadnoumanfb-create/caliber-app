package com.example.ui.tools

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tools.FontsAndEmojiEngines
import com.example.ui.components.*
import com.example.ui.theme.ErrorDark
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.launch
import kotlin.random.Random

// === 1. FANCY FONTS STUDIO (27 Unicode Copy-Pasteable Fonts) ===
@Composable
fun FancyFontsStudioScreen(onSave: (String, String) -> Unit) {
    val context = LocalContext.current
    var inputText by remember { mutableStateOf("Caliber Studio") }
    val categories = listOf("All", "Bold/Italic", "Aesthetic", "Bubbles", "Effects")
    var catIdx by remember { mutableIntStateOf(0) }
    var frameIdx by remember { mutableIntStateOf(0) }
    var copiedMsg by remember { mutableStateOf<String?>(null) }

    val samples = listOf("Caliber Studio", "Follow for more", "Stay Curious", "GamerPro99")
    val frame = FontsAndEmojiEngines.framePresets[frameIdx]

    val filteredFonts = remember(catIdx) {
        if (catIdx == 0) FontsAndEmojiEngines.fancyFonts
        else FontsAndEmojiEngines.fancyFonts.filter { it.category == categories[catIdx] }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(
            value = inputText,
            onValueChange = { inputText = it },
            label = "Type or paste any text",
            singleLine = false,
            minLines = 2,
            mono = false,
            modifier = Modifier.testTag("fancy_font_input")
        )

        SelectablePillRow(
            options = samples,
            selectedIndex = -1,
            onSelected = { idx -> inputText = samples[idx] }
        )

        SectionTitle("Style Category (${filteredFonts.size} fonts)")
        SelectablePillRow(categories, catIdx, { catIdx = it })

        SectionTitle("Optional Frame Wrapper")
        SelectablePillRow(
            options = FontsAndEmojiEngines.framePresets.map { it.first },
            selectedIndex = frameIdx,
            onSelected = { frameIdx = it }
        )

        copiedMsg?.let { msg ->
            Text(msg, style = MaterialTheme.typography.labelSmall, color = SuccessDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        val displayBase = inputText.ifBlank { "Preview Text" }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            filteredFonts.forEach { font ->
                val styled = remember(displayBase, font.id, frameIdx) {
                    val core = font.transform(displayBase)
                    if (frameIdx == 0) core else "${frame.second}$core${frame.third}"
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable {
                            copyToClipboard(context, font.name, styled)
                            copiedMsg = "Copied ${font.name}: $styled"
                        }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${font.name} · ${font.category}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = styled,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = { onSave(font.name, styled) }) {
                            Icon(Icons.Rounded.BookmarkAdd, "Save ${font.name}", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { shareText(context, font.name, styled) }) {
                            Icon(Icons.Rounded.Share, "Share ${font.name}", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = {
                            copyToClipboard(context, font.name, styled)
                            copiedMsg = "Copied ${font.name}: $styled"
                        }) {
                            Icon(Icons.Rounded.ContentCopy, "Copy ${font.name}", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

// === 2. BIO SYMBOLS & DIVIDERS LAB ===
@Composable
fun BioSymbolsScreen() {
    val context = LocalContext.current
    val cats = remember { FontsAndEmojiEngines.symbolCategories.keys.toList() }
    var catIdx by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        status?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = SuccessDark)
        }
        SectionTitle("Aesthetic Symbols", "Tap any symbol to copy for bios & captions.")
        SelectablePillRow(cats, catIdx, { catIdx = it })
        val list = FontsAndEmojiEngines.symbolCategories[cats[catIdx]].orEmpty()
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            list.chunked(5).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { sym ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    copyToClipboard(context, "Symbol", sym)
                                    status = "Copied: $sym"
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(sym, fontSize = 20.sp)
                            }
                        }
                    }
                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        SectionTitle("Profile & Caption Dividers", "Tap any line to copy.")
        FontsAndEmojiEngines.bioDividers.forEach { div ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        copyToClipboard(context, "Bio Divider", div)
                        status = "Copied divider!"
                    },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(div, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ContentCopy, "Copy divider", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

// === 3. DICE, COIN & CARD ORACLE ===
@Composable
fun DiceCoinOracleScreen() {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val modes = listOf("Coin Flip", "Dice Roller", "Card Draw")
    var modeIdx by remember { mutableIntStateOf(0) }

    // Coin state
    var coinResult by remember { mutableStateOf("HEADS") }
    val coinSpin = remember { Animatable(0f) }
    var headsCount by remember { mutableIntStateOf(0) }
    var tailsCount by remember { mutableIntStateOf(0) }

    // Dice state
    val dieTypes = listOf(4, 6, 8, 10, 12, 20)
    var dieIdx by remember { mutableIntStateOf(1) }
    var diceCount by remember { mutableIntStateOf(2) }
    var rolls by remember { mutableStateOf(listOf(4, 6)) }

    // Card state
    var card by remember { mutableStateOf("A♠" to false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        SelectablePillRow(modes, modeIdx, { modeIdx = it })

        when (modeIdx) {
            0 -> {
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(80.dp),
                    color = if (coinResult == "HEADS") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    border = BorderStroke(3.dp, Color(0xFF161513)),
                    modifier = Modifier
                        .size(156.dp)
                        .graphicsLayer {
                            rotationY = coinSpin.value
                            cameraDistance = 12f * density
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            coinResult,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricBadge("Heads", "$headsCount", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    MetricBadge("Tails", "$tailsCount", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                }
                Button(
                    onClick = {
                        scope.launch {
                            coinSpin.snapTo(0f)
                            coinSpin.animateTo(1080f, tween(700, easing = FastOutSlowInEasing))
                            val isHeads = Random.nextBoolean()
                            coinResult = if (isHeads) "HEADS" else "TAILS"
                            if (isHeads) headsCount++ else tailsCount++
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("flip_coin_btn")
                ) {
                    Icon(Icons.Rounded.MonetizationOn, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Flip Coin")
                }
            }

            1 -> {
                SelectablePillRow(dieTypes.map { "d$it" }, dieIdx, { dieIdx = it })
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Dice Count: $diceCount", style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(onClick = { if (diceCount > 1) diceCount-- }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Remove, "Fewer dice")
                        }
                        Text("$diceCount", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 12.dp))
                        FilledTonalIconButton(onClick = { if (diceCount < 8) diceCount++ }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Add, "More dice")
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    rolls.forEach { v ->
                        Surface(
                            modifier = Modifier.weight(1f).height(64.dp),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("$v", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                MetricBadge("Total Sum", "${rolls.sum()}", SuccessDark, Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        rolls = FontsAndEmojiEngines.rollDice(diceCount, dieTypes[dieIdx])
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("roll_dice_btn")
                ) {
                    Icon(Icons.Rounded.Casino, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Roll ${diceCount}d${dieTypes[dieIdx]}")
                }
            }

            2 -> {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = Color.White,
                    border = BorderStroke(2.dp, Color(0xFF161513)),
                    modifier = Modifier.width(150.dp).height(210.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            card.first,
                            fontSize = 54.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (card.second) ErrorDark else Color(0xFF161513),
                            textAlign = TextAlign.Center
                        )
                    }
                }
                Button(
                    onClick = {
                        card = FontsAndEmojiEngines.drawRandomCard()
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("draw_card_btn")
                ) {
                    Icon(Icons.Rounded.Style, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Draw Random Card")
                }
            }
        }
    }
}
