package com.example.ui.tools

import android.Manifest
import android.graphics.Paint
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.notifications.CaliberNotificationHelper
import com.example.tools.EverydayFunEngines
import com.example.ui.components.*
import com.example.ui.theme.ErrorDark
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// === 5. ANIMATED SPIN WHEEL / DECISION MAKER ===
@Composable
fun DecisionWheelScreen() {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val presets = remember { EverydayFunEngines.wheelPresets.keys.toList() }
    var presetIdx by remember { mutableIntStateOf(0) }
    var itemsText by remember {
        mutableStateOf(EverydayFunEngines.wheelPresets[presets[0]]!!.joinToString("\n"))
    }
    var winner by remember { mutableStateOf<String?>(null) }
    var spinning by remember { mutableStateOf(false) }
    val rotation = remember { Animatable(0f) }

    val options = remember(itemsText) {
        itemsText.lines().map { it.trim() }.filter { it.isNotEmpty() }.take(12)
            .ifEmpty { listOf("Option A", "Option B") }
    }

    val sliceColors = remember {
        listOf(
            Color(0xFFE04826),
            Color(0xFF18865A),
            Color(0xFF1D4ED8),
            Color(0xFFB45309),
            Color(0xFF9F1239),
            Color(0xFF0F766E),
            Color(0xFF4338CA),
            Color(0xFF57534E),
        )
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SelectablePillRow(
            options = presets,
            selectedIndex = presetIdx,
            onSelected = { idx ->
                presetIdx = idx
                itemsText = EverydayFunEngines.wheelPresets[presets[idx]]!!.joinToString("\n")
                winner = null
            }
        )

        Box(
            modifier = Modifier.size(278.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                val diameter = size.minDimension
                val radius = diameter / 2f
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                val sweep = 360f / options.size

                options.forEachIndexed { i, label ->
                    val startAngle = rotation.value + i * sweep
                    val color = sliceColors[i % sliceColors.size]
                    drawArc(
                        color = color,
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = true,
                        topLeft = topLeft,
                        size = Size(diameter, diameter)
                    )
                    drawArc(
                        color = Color(0xFFF6F3EC),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = true,
                        topLeft = topLeft,
                        size = Size(diameter, diameter),
                        style = Stroke(width = 3.5f)
                    )

                    val midRad = (startAngle + sweep / 2f) * PI / 180.0
                    val tx = center.x + (radius * 0.62f * cos(midRad)).toFloat()
                    val ty = center.y + (radius * 0.62f * sin(midRad)).toFloat()
                    drawContext.canvas.nativeCanvas.apply {
                        save()
                        translate(tx, ty)
                        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            this.color = android.graphics.Color.WHITE
                            textAlign = Paint.Align.CENTER
                            textSize = if (options.size > 7) 26f else 31f
                            isFakeBoldText = true
                        }
                        drawText(label.take(10), 0f, 10f, p)
                        restore()
                    }
                }

                // Outer Swiss ink ring + center hub
                drawCircle(Color(0xFF161513), radius = radius, style = Stroke(width = 6f))
                drawCircle(Color(0xFF161513), radius = 20f, center = center)
                drawCircle(Color(0xFFF6F3EC), radius = 9f, center = center)

                // Top pointer triangle
                val pointer = Path().apply {
                    moveTo(center.x, topLeft.y + 18f)
                    lineTo(center.x - 16f, topLeft.y - 12f)
                    lineTo(center.x + 16f, topLeft.y - 12f)
                    close()
                }
                drawPath(pointer, color = Color(0xFF161513))
            }
        }

        winner?.let { w ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.EmojiEvents, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Winner: $w",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Button(
            onClick = {
                if (spinning) return@Button
                spinning = true
                winner = null
                val extraSpins = 4 + Random.nextInt(3)
                val targetAngle = rotation.value + extraSpins * 360f + Random.nextFloat() * 360f
                scope.launch {
                    rotation.animateTo(
                        targetValue = targetAngle,
                        animationSpec = tween(durationMillis = 2800, easing = FastOutSlowInEasing)
                    )
                    // Pointer sits at -90 deg (270 deg in Canvas space)
                    val normRot = ((rotation.value % 360f) + 360f) % 360f
                    val pointerAngle = ((270f - normRot) % 360f + 360f) % 360f
                    val sweep = 360f / options.size
                    val winnerIdx = (pointerAngle / sweep).toInt().coerceIn(0, options.lastIndex)
                    winner = options[winnerIdx]
                    spinning = false
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            },
            enabled = !spinning,
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("spin_wheel_btn")
        ) {
            Icon(Icons.Rounded.Casino, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (spinning) "Spinning..." else "Spin the Wheel")
        }

        LabeledInputField(
            value = itemsText,
            onValueChange = { itemsText = it; winner = null },
            label = "Wheel Options (one per line, up to 12)",
            minLines = 4,
            mono = false
        )
    }
}

// === 6. REAL LOCAL NOTIFICATIONS & DAILY REMINDERS ===
@Composable
fun DailyReminderStudioScreen() {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(CaliberNotificationHelper.hasNotificationPermission(context)) }
    val saved = remember { CaliberNotificationHelper.loadConfig(context) }

    var enabled by remember { mutableStateOf(saved.enabled) }
    var hour by remember { mutableIntStateOf(saved.hour) }
    var minute by remember { mutableIntStateOf(saved.minute) }
    var title by remember { mutableStateOf(saved.title) }
    var body by remember { mutableStateOf(saved.body) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    val topics = listOf(
        "Daily Challenge" to "Take 2 minutes for today's fun mini challenge in Caliber!",
        "Hydration Break" to "Pause and drink a fresh glass of water right now.",
        "Focus Sprint" to "Ready for a 25-minute distraction-free focus block?",
        "Evening Check-In" to "Save one quick win or idea to your offline Vault.",
    )

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        statusMsg = if (granted) "Notifications enabled!" else "Permission denied — enable in Android App Settings."
    }

    val amPm = if (hour >= 12) "PM" else "AM"
    val hour12 = when {
        hour == 0 -> 12
        hour > 12 -> hour - 12
        else -> hour
    }
    val timeDisplay = "%02d:%02d %s".format(hour12, minute, amPm)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Permission status banner
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = if (hasPermission) SuccessDark.copy(alpha = 0.12f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, if (hasPermission) SuccessDark.copy(alpha = 0.45f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        if (hasPermission) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                        null,
                        tint = if (hasPermission) SuccessDark else MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            if (hasPermission) "Notifications Allowed" else "Allow Notifications",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            if (hasPermission) "Offline local alerts ready." else "Tap to grant Android 13+ alert access.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Button(onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                        Text("Allow")
                    }
                }
            }
        }

        Button(
            onClick = {
                if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    return@Button
                }
                val ok = CaliberNotificationHelper.showNotification(context, title, body)
                statusMsg = if (ok) "Test notification sent! Check your shade." else "Could not post notification."
            },
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("send_test_notif_btn")
        ) {
            Icon(Icons.Rounded.Notifications, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Send Test Notification Now")
        }

        statusMsg?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = if (it.contains("denied") || it.contains("Could not")) ErrorDark else SuccessDark
            )
        }

        SectionTitle("Quick Topic Presets")
        SelectablePillRow(
            options = topics.map { it.first },
            selectedIndex = topics.indexOfFirst { it.first == title },
            onSelected = { idx ->
                title = topics[idx].first
                body = topics[idx].second
            }
        )

        LabeledInputField(title, { title = it }, "Notification Title", singleLine = true, mono = false)
        LabeledInputField(body, { body = it }, "Reminder Message", minLines = 2, mono = false)

        // Tactile Time Selector
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Daily Reminder Time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(timeDisplay, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { on ->
                            if (on && !hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            enabled = on
                            CaliberNotificationHelper.saveAndSchedule(
                                context,
                                CaliberNotificationHelper.ReminderConfig(on, hour, minute, title, body)
                            )
                            statusMsg = if (on) "Daily reminder scheduled around $timeDisplay" else "Daily reminder turned off."
                        }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                        FilledTonalIconButton(onClick = { hour = (hour + 23) % 24 }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Remove, "Decrease hour")
                        }
                        Text("Hr $hour", style = MaterialTheme.typography.labelLarge)
                        FilledTonalIconButton(onClick = { hour = (hour + 1) % 24 }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Add, "Increase hour")
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                        FilledTonalIconButton(onClick = { minute = (minute + 55) % 60 }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Remove, "Decrease minute")
                        }
                        Text("Min %02d".format(minute), style = MaterialTheme.typography.labelLarge)
                        FilledTonalIconButton(onClick = { minute = (minute + 5) % 60 }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Add, "Increase minute")
                        }
                    }
                }
                FilledTonalButton(
                    onClick = {
                        enabled = true
                        CaliberNotificationHelper.saveAndSchedule(
                            context,
                            CaliberNotificationHelper.ReminderConfig(true, hour, minute, title, body)
                        )
                        statusMsg = "Saved! Daily alert scheduled around $timeDisplay (100% offline)."
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.AlarmAdd, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Daily Reminder")
                }
            }
        }
        Text(
            "Uses Android's battery-friendly repeating offline alarm — zero internet, zero tracking.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
