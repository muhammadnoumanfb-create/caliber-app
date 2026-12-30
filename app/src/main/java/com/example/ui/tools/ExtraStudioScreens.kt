package com.example.ui.tools

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.view.Display
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tools.ConverterEngines
import com.example.tools.NetworkMathTextDataEngines
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// === 1. HARDWARE & DISPLAY DIAGNOSTICS LAB (Zero Dangerous Permissions) ===
@Composable
fun HardwareDiagnosticsScreen() {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }

    val specs = remember(refreshTick) {
        val dm = context.resources.displayMetrics
        val displayMgr = context.getSystemService(DisplayManager::class.java)
        val display = displayMgr?.getDisplay(Display.DEFAULT_DISPLAY)
        val refreshHz = display?.refreshRate ?: 60f

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
        val availRamGb = memInfo.availMem / (1024.0 * 1024.0 * 1024.0)
        val usedRamPct = if (memInfo.totalMem > 0) ((memInfo.totalMem - memInfo.availMem) * 100.0 / memInfo.totalMem) else 0.0

        val storagePair = runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val totalGb = (stat.blockCountLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
            val freeGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
            freeGb to totalGb
        }.getOrDefault(0.0 to 0.0)
        val freeStorageGb = storagePair.first
        val totalStorageGb = storagePair.second

        val batIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batPct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val tempC = (batIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val statusInt = batIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val batStatus = when (statusInt) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            else -> "Unknown"
        }

        val safeDensity = dm.density.coerceAtLeast(0.1f)
        object {
            val device = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
            val android = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
            val abi = Build.SUPPORTED_ABIS.joinToString(", ")
            val cores = Runtime.getRuntime().availableProcessors()
            val resolution = "${dm.widthPixels} × ${dm.heightPixels} px"
            val dpSize = "%.0f × %.0f dp".format(dm.widthPixels / safeDensity, dm.heightPixels / safeDensity)
            val density = "${dm.densityDpi} dpi (×%.2f)".format(dm.density)
            val hz = "%.0f Hz".format(refreshHz)
            val ramLabel = "%.1f / %.1f GB".format(totalRamGb - availRamGb, totalRamGb)
            val ramPct = "%.0f%% used".format(usedRamPct)
            val storageLabel = "%.1f / %.1f GB free".format(freeStorageGb, totalStorageGb)
            val battery = if (batPct >= 0) "$batPct% · $batStatus" else "Unavailable"
            val batTemp = if (tempC > 0f) "%.1f °C".format(tempC) else "—"
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Refresh Rate", specs.hz, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            MetricBadge("CPU Cores", "${specs.cores} cores", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Memory", specs.ramPct, MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
            MetricBadge("Battery", specs.battery.substringBefore(" ·"), SuccessDark, Modifier.weight(1f))
        }
        Button(onClick = { refreshTick++ }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Refresh Live Telemetry")
        }
        SectionTitle("Device & OS")
        KeyValueRow("Model", specs.device)
        KeyValueRow("OS Version", specs.android)
        KeyValueRow("CPU ABI", specs.abi)
        SectionTitle("Display Metrics")
        KeyValueRow("Resolution", specs.resolution)
        KeyValueRow("Logical Viewport", specs.dpSize)
        KeyValueRow("Pixel Density", specs.density)
        SectionTitle("Memory, Storage & Power")
        KeyValueRow("RAM Usage", specs.ramLabel)
        KeyValueRow("Internal Storage", specs.storageLabel)
        KeyValueRow("Battery Status", specs.battery)
        KeyValueRow("Battery Temp", specs.batTemp)
    }
}

// === 2. VCARD CONTACT QR STUDIO ===
@Composable
fun VcardQrStudioScreen(onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf("M Nouman") }
    var role by remember { mutableStateOf("Developer & Creator") }
    var org by remember { mutableStateOf("Caliber Studio") }
    var phone by remember { mutableStateOf("+1-555-019-2834") }
    var email by remember { mutableStateOf("hello@caliber.app") }
    var website by remember { mutableStateOf("https://caliber.app") }

    val vcard = remember(name, role, org, phone, email, website) {
        buildString {
            appendLine("BEGIN:VCARD")
            appendLine("VERSION:3.0")
            appendLine("FN:$name")
            if (org.isNotBlank()) appendLine("ORG:$org")
            if (role.isNotBlank()) appendLine("TITLE:$role")
            if (phone.isNotBlank()) appendLine("TEL:$phone")
            if (email.isNotBlank()) appendLine("EMAIL:$email")
            if (website.isNotBlank()) appendLine("URL:$website")
            append("END:VCARD")
        }
    }
    val bmpRes = remember(vcard) {
        NetworkMathTextDataEngines.generateQrBitmap(vcard, 512, AndroidColor.parseColor("#161513"), AndroidColor.WHITE)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        bmpRes.onSuccess { bmp ->
            Tilt3DSurface(
                onClick = {},
                modifier = Modifier.size(230.dp),
                containerColor = Color.White,
                border = BorderStroke(1.5.dp, Color(0xFF161513))
            ) {
                Image(bitmap = bmp.asImageBitmap(), contentDescription = "vCard contact QR", modifier = Modifier.fillMaxSize().padding(14.dp))
            }
            QrDownloadShareRow(
                filePrefix = "Caliber_vCard_QR",
                shareTitle = "Share Contact QR",
                generateHighRes = {
                    NetworkMathTextDataEngines.generateQrBitmap(
                        vcard, 1024, AndroidColor.parseColor("#161513"), AndroidColor.WHITE
                    )
                }
            )
        }
        Text("Scan with any camera to save contact card offline", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LabeledInputField(name, { name = it }, "Full Name", singleLine = true, mono = false)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LabeledInputField(org, { org = it }, "Organization", singleLine = true, mono = false, modifier = Modifier.weight(1f))
            LabeledInputField(role, { role = it }, "Title", singleLine = true, mono = false, modifier = Modifier.weight(1f))
        }
        LabeledInputField(phone, { phone = it }, "Phone Number", singleLine = true)
        LabeledInputField(email, { email = it }, "Email", singleLine = true)
        LabeledInputField(website, { website = it }, "Website / Social URL", singleLine = true)
        ResultOutputCard("vCard 3.0 Payload", vcard, onSaveSnippet = onSave)
    }
}

// === 3. DIETER RAMS STUDIO FOCUS TIMER ===
@Composable
fun FocusPomodoroScreen() {
    val haptics = LocalHapticFeedback.current
    val presets = listOf(
        Triple("Pomodoro", 25 * 60, "25m focus"),
        Triple("Deep Work", 50 * 60, "50m block"),
        Triple("Sprint", 15 * 60, "15m burst"),
        Triple("Short Break", 5 * 60, "5m rest"),
    )
    var presetIdx by remember { mutableIntStateOf(0) }
    var remainingSec by remember { mutableIntStateOf(presets[0].second) }
    var running by remember { mutableStateOf(false) }
    var completedSessions by remember { mutableIntStateOf(0) }
    val totalSec = presets[presetIdx].second

    LaunchedEffect(running) {
        while (running && remainingSec > 0) {
            delay(1000)
            remainingSec--
            if (remainingSec == 0) {
                running = false
                completedSessions++
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    val progress by animateFloatAsState(
        targetValue = if (totalSec > 0) remainingSec.toFloat() / totalSec.toFloat() else 0f,
        label = "focusSweep"
    )
    val mins = remainingSec / 60
    val secs = remainingSec % 60
    val ringColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    val tickColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        SelectablePillRow(
            options = presets.map { it.first },
            selectedIndex = presetIdx,
            onSelected = { idx ->
                presetIdx = idx
                running = false
                remainingSec = presets[idx].second
            }
        )

        // Tactile analog radial dial inspired by Braun/Dieter Rams timers
        Surface(
            modifier = Modifier.size(252.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
            tonalElevation = 2.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                    val r = size.minDimension / 2f
                    // 60 dial tick marks
                    for (i in 0 until 60) {
                        val angle = (i * 6.0 - 90.0) * PI / 180.0
                        val major = i % 5 == 0
                        val inner = r - if (major) 18f else 9f
                        drawLine(
                            color = if (major) ringColor.copy(alpha = 0.65f) else tickColor,
                            start = Offset(center.x + (inner * cos(angle)).toFloat(), center.y + (inner * sin(angle)).toFloat()),
                            end = Offset(center.x + (r * cos(angle)).toFloat(), center.y + (r * sin(angle)).toFloat()),
                            strokeWidth = if (major) 3.2f else 1.5f,
                            cap = StrokeCap.Round
                        )
                    }
                    // Progress arc
                    val arcInset = 26f
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(arcInset, arcInset),
                        size = Size(size.width - arcInset * 2, size.height - arcInset * 2),
                        style = Stroke(width = 12f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = Offset(arcInset, arcInset),
                        size = Size(size.width - arcInset * 2, size.height - arcInset * 2),
                        style = Stroke(width = 12f, cap = StrokeCap.Round)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        presets[presetIdx].third.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "%02d:%02d".format(mins, secs),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 46.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    if (remainingSec == 0) remainingSec = totalSec
                    running = !running
                },
                modifier = Modifier.weight(1f).height(52.dp)
            ) {
                Icon(if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
                Spacer(Modifier.width(6.dp))
                Text(if (running) "Pause" else "Start Focus")
            }
            OutlinedButton(
                onClick = { running = false; remainingSec = totalSec },
                modifier = Modifier.height(52.dp)
            ) {
                Icon(Icons.Rounded.Refresh, "Reset timer")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricBadge("Sessions Done", "$completedSessions", SuccessDark, Modifier.weight(1f))
            MetricBadge("State", if (running) "RUNNING" else "READY", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
        }
    }
}

// === 4. BRAND PALETTE & HARMONY GENERATOR ===
@Composable
fun BrandPaletteStudioScreen() {
    val context = LocalContext.current
    var baseHex by remember { mutableStateOf("#E04826") }
    var copiedMsg by remember { mutableStateOf<String?>(null) }

    val baseDetails = ConverterEngines.parseHexColor(baseHex).getOrElse { ConverterEngines.fromRgb(224, 72, 38) }
    val hsv = remember(baseDetails.r, baseDetails.g, baseDetails.b) {
        FloatArray(3).also { AndroidColor.RGBToHSV(baseDetails.r, baseDetails.g, baseDetails.b, it) }
    }

    fun hslShift(deg: Float, sMult: Float = 1f, vMult: Float = 1f): String {
        val shifted = floatArrayOf(((hsv[0] + deg) % 360f + 360f) % 360f, (hsv[1] * sMult).coerceIn(0f, 1f), (hsv[2] * vMult).coerceIn(0f, 1f))
        val c = AndroidColor.HSVToColor(shifted)
        return "#%06X".format(c and 0xFFFFFF)
    }

    val harmonies = remember(hsv[0], hsv[1], hsv[2]) {
        linkedMapOf(
            "Complementary" to listOf(hslShift(0f), hslShift(180f)),
            "Analogous" to listOf(hslShift(-30f), hslShift(0f), hslShift(30f)),
            "Triadic" to listOf(hslShift(0f), hslShift(120f), hslShift(240f)),
            "Split-Comp" to listOf(hslShift(0f), hslShift(150f), hslShift(210f)),
        )
    }
    val shades = remember(hsv[0], hsv[1], hsv[2]) {
        listOf(
            "100" to hslShift(0f, 0.25f, 0.98f),
            "300" to hslShift(0f, 0.60f, 0.94f),
            "500" to hslShift(0f, 1.00f, 0.88f),
            "700" to hslShift(0f, 1.00f, 0.62f),
            "900" to hslShift(0f, 1.00f, 0.36f),
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LabeledInputField(baseHex, { baseHex = it }, "Base Brand Color (HEX)", singleLine = true)
        copiedMsg?.let { KeyValueRow("Copied Swatch", it, copyable = false, valueColor = SuccessDark) }
        SectionTitle("Tonal Shade Scale", "Tap any swatch to copy HEX.")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            shades.forEach { (step, hex) ->
                val col = ConverterEngines.parseHexColor(hex).getOrNull()?.let { Color(it.r, it.g, it.b) } ?: Color.Gray
                Column(
                    modifier = Modifier.weight(1f).clickable {
                        copyToClipboard(context, "Shade $step", hex)
                        copiedMsg = "$step → $hex"
                    },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(8.dp)).background(col))
                    Spacer(Modifier.height(4.dp))
                    Text(step, style = MaterialTheme.typography.labelSmall)
                    Text(hex.removePrefix("#"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        harmonies.forEach { (title, list) ->
            SectionTitle(title)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                list.forEach { hex ->
                    val col = ConverterEngines.parseHexColor(hex).getOrNull()?.let { Color(it.r, it.g, it.b) } ?: Color.Gray
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(62.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                copyToClipboard(context, title, hex)
                                copiedMsg = "$title → $hex"
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = col,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    ) {
                        Box(contentAlignment = Alignment.BottomStart, modifier = Modifier.padding(8.dp)) {
                            Surface(color = Color.Black.copy(alpha = 0.55f), shape = RoundedCornerShape(4.dp)) {
                                Text(hex, style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
