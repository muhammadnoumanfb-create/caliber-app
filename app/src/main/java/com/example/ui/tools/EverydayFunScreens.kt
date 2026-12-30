package com.example.ui.tools

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notifications.CaliberNotificationHelper
import com.example.tools.EverydayFunEngines
import com.example.ui.components.*
import com.example.ui.theme.ErrorDark
import com.example.ui.theme.SuccessDark

// EmojiGeneratorScreen lives in EmojiLabScreen.kt



// === 2. DAILY & FUN CHALLENGE GENERATOR ===
@Composable
fun ChallengeGeneratorScreen(onSave: (String, String) -> Unit) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val prefs = remember { context.getSharedPreferences("caliber_challenge_prefs", Context.MODE_PRIVATE) }

    val categories = listOf("All", "Fitness", "Creative", "Focus", "Social", "Mini-Quest")
    val difficulties = listOf("All", "Easy", "Medium", "Spicy")
    var catIdx by remember { mutableIntStateOf(0) }
    var diffIdx by remember { mutableIntStateOf(0) }
    var completedCount by remember { mutableIntStateOf(prefs.getInt("completed_count", 0)) }
    var current by remember {
        mutableStateOf(EverydayFunEngines.pickChallenge("All", "All"))
    }
    var notifyMsg by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Completed", "$completedCount done", SuccessDark, Modifier.weight(1f))
            MetricBadge("Mode", current.difficulty, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
        }

        SelectablePillRow(categories, catIdx, { idx ->
            catIdx = idx
            current = EverydayFunEngines.pickChallenge(categories[idx], difficulties[diffIdx], current.title)
        })
        SelectablePillRow(difficulties, diffIdx, { idx ->
            diffIdx = idx
            current = EverydayFunEngines.pickChallenge(categories[catIdx], difficulties[idx], current.title)
        })

        AnimatedContent(
            targetState = current,
            transitionSpec = { fadeIn().togetherWith(fadeOut()) },
            label = "challengeCard"
        ) { ch ->
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${ch.category.uppercase()} · ${ch.duration}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                ch.difficulty.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(ch.title, style = MaterialTheme.typography.headlineSmall)
                    Text(ch.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    current = EverydayFunEngines.pickChallenge(categories[catIdx], difficulties[diffIdx], current.title)
                },
                modifier = Modifier.weight(1f).height(48.dp).testTag("challenge_shuffle_btn")
            ) {
                Icon(Icons.Rounded.Casino, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("New One")
            }
            FilledTonalButton(
                onClick = {
                    completedCount++
                    prefs.edit().putInt("completed_count", completedCount).apply()
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    notifyMsg = "Nice! Challenge #$completedCount completed."
                    current = EverydayFunEngines.pickChallenge(categories[catIdx], difficulties[diffIdx], current.title)
                },
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Mark Done")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = {
                    val sent = CaliberNotificationHelper.showNotification(
                        context,
                        "Challenge: ${current.title}",
                        current.description
                    )
                    notifyMsg = if (sent) {
                        "Sent to your notification bar!"
                    } else {
                        "Enable Notifications in the Reminders tool first."
                    }
                },
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.NotificationsActive, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Notify Me")
            }
            OutlinedButton(
                onClick = { onSave("Challenge: ${current.title}", current.description) },
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Rounded.BookmarkAdd, "Save challenge", modifier = Modifier.size(18.dp))
            }
        }

        notifyMsg?.let { msg ->
            Text(msg, style = MaterialTheme.typography.labelSmall, color = SuccessDark)
        }
    }
}

// === 3. EMAIL ALIAS & PRIVACY GENERATOR ===
@Composable
fun EmailAliasToolScreen(onSave: (String, String) -> Unit) {
    var baseEmail by remember { mutableStateOf("alex.rivera@gmail.com") }
    var tag by remember { mutableStateOf("shopping") }
    var seed by remember { mutableLongStateOf(1L) }

    val quickTags = listOf("shopping", "newsletter", "gaming", "trial", "social", "travel")
    val res = remember(baseEmail, tag, seed) {
        EverydayFunEngines.generateEmailAliases(baseEmail, tag, seed)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(baseEmail, { baseEmail = it }, "Your Real Email Address", singleLine = true)
        LabeledInputField(tag, { tag = it }, "Website / Service Tag", singleLine = true)
        SelectablePillRow(
            options = quickTags,
            selectedIndex = quickTags.indexOf(tag.trim().lowercase()),
            onSelected = { idx -> tag = quickTags[idx]; seed++ }
        )

        if (!res.valid) {
            ResultOutputCard("Email Error", res.error ?: "Invalid email", isError = true, mono = false)
        } else {
            KeyValueRow("Plus-Tag Alias (Works on Gmail, Outlook, iCloud)", res.plusAlias)
            KeyValueRow("Private Random Alias (Harder to trace)", res.randomTagAlias)
            KeyValueRow("Custom Domain Catch-All Idea", res.domainCatchAll)

            if (res.isGmail && res.gmailDotVariants.isNotEmpty()) {
                SectionTitle("Gmail Dot-Trick Variants", "All deliver to the exact same Gmail inbox.")
                res.gmailDotVariants.forEachIndexed { i, v ->
                    KeyValueRow("Variant ${i + 1}", v)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { seed++ },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Random Code")
                }
                FilledTonalButton(
                    onClick = {
                        onSave("Alias: $tag", res.randomTagAlias)
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save")
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
            ) {
                Text(
                    "Why use aliases? Every email still arrives in your normal inbox, and if a site leaks your address you'll know the exact sender tag and can filter it in 1 click.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

// === 4. BILL & TIP SPLITTER ===
@Composable
fun BillSplitterScreen() {
    val context = LocalContext.current
    var billStr by remember { mutableStateOf("84.50") }
    var taxStr by remember { mutableStateOf("8") }
    val tipPresets = listOf(0, 10, 15, 18, 20)
    var tipIdx by remember { mutableIntStateOf(2) }
    var people by remember { mutableIntStateOf(4) }
    var roundUp by remember { mutableStateOf(false) }
    var currencyIdx by remember { mutableIntStateOf(0) }
    val currencies = listOf("$", "€", "£", "Rs ")

    val calc = remember(billStr, taxStr, tipIdx, people, roundUp, currencyIdx) {
        EverydayFunEngines.calculateSplit(
            billAmount = billStr.toDoubleOrNull() ?: 0.0,
            taxPercent = taxStr.toDoubleOrNull() ?: 0.0,
            tipPercent = tipPresets[tipIdx].toDouble(),
            people = people,
            roundUp = roundUp,
            currency = currencies[currencyIdx]
        )
    }
    val cur = currencies[currencyIdx]

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SelectablePillRow(currencies.map { it.trim() }, currencyIdx, { currencyIdx = it })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LabeledInputField(
                value = billStr,
                onValueChange = { billStr = it },
                label = "Bill Amount ($cur)",
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1.4f)
            )
            LabeledInputField(
                value = taxStr,
                onValueChange = { taxStr = it },
                label = "Tax %",
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
        }
        SectionTitle("Tip Preset")
        SelectablePillRow(tipPresets.map { "$it%" }, tipIdx, { tipIdx = it })

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Split Between: $people people", style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(
                    onClick = { if (people > 1) people-- },
                    modifier = Modifier.size(48.dp)
                ) { Icon(Icons.Rounded.Remove, "Decrease people") }
                Text("$people", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 12.dp))
                FilledTonalIconButton(
                    onClick = { if (people < 50) people++ },
                    modifier = Modifier.size(48.dp)
                ) { Icon(Icons.Rounded.Add, "Increase people") }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Round up each share", style = MaterialTheme.typography.bodyMedium)
            Switch(roundUp, { roundUp = it })
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Per Person", "$cur%.2f".format(calc.perPerson), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            MetricBadge("Total Bill", "$cur%.2f".format(calc.grandTotal), SuccessDark, Modifier.weight(1f))
        }
        KeyValueRow("Subtotal", "$cur%.2f".format(calc.subtotal), copyable = false)
        KeyValueRow("Tax + Tip", "$cur%.2f".format(calc.taxAmount + calc.tipAmount), copyable = false)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { shareText(context, "Bill Split", calc.summaryText) },
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share Split")
            }
            FilledTonalButton(
                onClick = { copyToClipboard(context, "Bill Split", calc.summaryText) },
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy")
            }
        }
    }
}
