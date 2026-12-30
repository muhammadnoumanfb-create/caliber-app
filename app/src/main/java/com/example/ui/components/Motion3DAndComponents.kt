package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.SuccessDark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

data class Vec3(val x: Float, val y: Float, val z: Float)

private fun rotate3D(v: Vec3, ax: Float, ay: Float): Vec3 {
    val cosY = cos(ay)
    val sinY = sin(ay)
    val x1 = v.x * cosY + v.z * sinY
    val z1 = -v.x * sinY + v.z * cosY
    val cosX = cos(ax)
    val sinX = sin(ax)
    val y2 = v.y * cosX - z1 * sinX
    val z2 = v.y * sinX + z1 * cosX
    return Vec3(x1, y2, z2)
}

private fun project3D(v: Vec3, w: Float, h: Float, scale: Float, distance: Float = 3.6f): Triple<Float, Float, Float> {
    val factor = distance / (distance - v.z)
    val px = w / 2f + v.x * factor * scale
    val py = h / 2f + v.y * factor * scale
    return Triple(px, py, factor)
}

/**
 * Interactive real 3D perspective-projected OP-1 style topographic signal wave terrain.
 * Zero cubes or prisms — reacts smoothly to drag gestures to tilt pitch & yaw in 3D space.
 */
@Composable
fun Interactive3DCubeCanvas(
    modifier: Modifier = Modifier,
    primaryColor: Color = MaterialTheme.colorScheme.primary,
    secondaryColor: Color = MaterialTheme.colorScheme.secondary,
    accentColor: Color = MaterialTheme.colorScheme.tertiary,
) {
    var tiltX by remember { mutableFloatStateOf(0.72f) }
    var tiltY by remember { mutableFloatStateOf(-0.28f) }
    val infinite = rememberInfiniteTransition(label = "wave3d")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            detectDragGestures { change, drag ->
                change.consume()
                tiltY = (tiltY + drag.x * 0.008f).coerceIn(-0.9f, 0.9f)
                tiltX = (tiltX - drag.y * 0.008f).coerceIn(0.25f, 1.25f)
            }
        }
    ) {
        val rows = 7
        val cols = 11
        val scale = size.minDimension * 0.42f
        val grid = Array(rows) { r ->
            val zNorm = (r / (rows - 1f)) * 2f - 1f
            Array(cols) { c ->
                val xNorm = (c / (cols - 1f)) * 2f - 1f
                val dist = kotlin.math.sqrt(xNorm * xNorm + zNorm * zNorm)
                val yWave = sin(xNorm * 2.6f + phase) * 0.22f +
                    cos(zNorm * 2.2f - phase * 0.8f) * 0.16f +
                    sin(dist * 3.5f - phase * 1.2f) * 0.14f
                val rotated = rotate3D(Vec3(xNorm * 1.15f, yWave, zNorm * 0.95f), tiltX, tiltY)
                project3D(rotated, size.width, size.height, scale, 3.8f) to yWave
            }
        }

        // Draw cross-sectional wave ribbons with depth alpha
        for (r in 0 until rows) {
            val depthFrac = r / (rows - 1f)
            val lineColor = when {
                r == rows / 2 -> primaryColor
                r % 2 == 0 -> Color(0xFF161513).copy(alpha = 0.22f + depthFrac * 0.55f)
                else -> secondaryColor.copy(alpha = 0.35f + depthFrac * 0.45f)
            }
            val path = Path()
            for (c in 0 until cols) {
                val (p, _) = grid[r][c]
                if (c == 0) path.moveTo(p.first, p.second) else path.lineTo(p.first, p.second)
            }
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = if (r == rows / 2) 3.4f else 1.8f, cap = StrokeCap.Round)
            )
            // Tactile dot nodes along the primary signal crest
            for (c in 0 until cols) {
                val (p, yW) = grid[r][c]
                if (r == rows / 2 || (r % 2 == 0 && c % 3 == 0)) {
                    drawCircle(
                        color = if (yW > 0.12f) primaryColor else accentColor.copy(alpha = 0.75f),
                        radius = if (r == rows / 2) 4.2f else 2.5f,
                        center = Offset(p.first, p.second)
                    )
                }
            }
        }
        // Subtle vertical rib connectors
        for (c in 0 until cols step 2) {
            val rib = Path()
            for (r in 0 until rows) {
                val (p, _) = grid[r][c]
                if (r == 0) rib.moveTo(p.first, p.second) else rib.lineTo(p.first, p.second)
            }
            drawPath(rib, color = primaryColor.copy(alpha = 0.16f), style = Stroke(width = 1.1f))
        }
    }
}

/**
 * Interactive 3D fanned Pantone-style Color Swatch Deck (replaces old rotating cube).
 */
@Composable
fun Interactive3DColorCube(
    color: Color,
    modifier: Modifier = Modifier,
) {
    var tiltY by remember { mutableFloatStateOf(-12f) }
    var tiltX by remember { mutableFloatStateOf(8f) }
    val lightTint = Color(
        red = (color.red + (1f - color.red) * 0.35f).coerceIn(0f, 1f),
        green = (color.green + (1f - color.green) * 0.35f).coerceIn(0f, 1f),
        blue = (color.blue + (1f - color.blue) * 0.35f).coerceIn(0f, 1f),
    )
    val darkShade = Color(
        red = (color.red * 0.65f).coerceIn(0f, 1f),
        green = (color.green * 0.65f).coerceIn(0f, 1f),
        blue = (color.blue * 0.65f).coerceIn(0f, 1f),
    )
    val cards = listOf(-14f to lightTint, 0f to color, 14f to darkShade)

    Box(
        modifier = modifier.pointerInput(Unit) {
            detectDragGestures { change, drag ->
                change.consume()
                tiltY = (tiltY + drag.x * 0.25f).coerceIn(-38f, 38f)
                tiltX = (tiltX - drag.y * 0.2f).coerceIn(-25f, 25f)
            }
        },
        contentAlignment = Alignment.Center
    ) {
        cards.forEachIndexed { idx, (fanAngle, swatch) ->
            Surface(
                modifier = Modifier
                    .width(96.dp)
                    .height(128.dp)
                    .graphicsLayer {
                        rotationZ = fanAngle
                        rotationY = tiltY + (idx - 1) * 8f
                        rotationX = tiltX
                        translationX = (idx - 1) * 44f
                        cameraDistance = 12f * density
                    },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = (4 + idx * 3).dp
            ) {
                Column(modifier = Modifier.padding(6.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(swatch)
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f))
                    )
                }
            }
        }
    }
}

/**
 * Interactive 3D perspective card container with press-tilt spring response.
 */
@Composable
fun Tilt3DSurface(
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = MaterialTheme.shapes.large,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    border: BorderStroke? = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
    tonalElevation: Dp = 2.dp,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val rotX = remember { Animatable(0f) }
    val rotY = remember { Animatable(0f) }
    val scale = remember { Animatable(1f) }
    val haptics = LocalHapticFeedback.current

    Surface(
        modifier = modifier
            .graphicsLayer {
                if (enabled) {
                    rotationX = rotX.value
                    rotationY = rotY.value
                    scaleX = scale.value
                    scaleY = scale.value
                    cameraDistance = 14f * density
                }
            }
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = androidx.compose.material3.ripple(bounded = true),
                onClick = {
                    if (enabled) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scope.launch {
                            launch { scale.animateTo(0.95f, tween(80)); scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy)) }
                            launch { rotX.animateTo(6f, tween(80)); rotX.animateTo(0f, spring(Spring.DampingRatioMediumBouncy)) }
                            launch { rotY.animateTo(-4f, tween(80)); rotY.animateTo(0f, spring(Spring.DampingRatioMediumBouncy)) }
                        }
                    }
                    onClick()
                }
            ),
        shape = shape,
        color = containerColor,
        border = border,
        tonalElevation = tonalElevation,
    ) {
        content()
    }
}

fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

fun shareText(context: Context, title: String, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, title))
}

@Composable
fun CopyButton(
    text: String,
    label: String = "Caliber Output",
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }

    val iconColor by animateColorAsState(
        targetValue = if (copied) SuccessDark else tint,
        label = "copyTint"
    )

    IconButton(
        onClick = {
            if (text.isNotEmpty()) {
                copyToClipboard(context, label, text)
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                copied = true
            }
        },
        modifier = modifier.testTag("copy_button")
    ) {
        AnimatedContent(
            targetState = copied,
            transitionSpec = { (fadeIn() + scaleIn()).togetherWith(fadeOut() + scaleOut()) },
            label = "copyAnim"
        ) { isCopied ->
            Icon(
                imageVector = if (isCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                contentDescription = if (isCopied) "Copied" else "Copy to clipboard",
                tint = iconColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun ResultOutputCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    mono: Boolean = true,
    isError: Boolean = false,
    onSaveSnippet: ((String, String) -> Unit)? = null,
    badge: String? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var saved by remember { mutableStateOf(false) }

    LaunchedEffect(saved) {
        if (saved) {
            delay(1500)
            saved = false
        }
    }

    val borderColor = if (isError) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (isError) {
            MaterialTheme.colorScheme.error.copy(alpha = 0.08f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        },
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!badge.isNullOrBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (value.isNotEmpty() && !isError) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onSaveSnippet != null) {
                            IconButton(
                                onClick = {
                                    onSaveSnippet(title, value)
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    saved = true
                                }
                            ) {
                                Icon(
                                    imageVector = if (saved) Icons.Rounded.Check else Icons.Rounded.BookmarkAdd,
                                    contentDescription = "Save snippet offline",
                                    tint = if (saved) SuccessDark else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = { shareText(context, title, value) }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share output",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        CopyButton(text = value, label = title)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f))
                    .padding(12.dp)
            ) {
                Text(
                    text = value.ifEmpty { "—" },
                    style = if (mono) MonoTextStyle else MaterialTheme.typography.bodyMedium,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun LabeledInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    mono: Boolean = true,
    singleLine: Boolean = false,
    minLines: Int = if (singleLine) 1 else 3,
    maxLines: Int = if (singleLine) 1 else 8,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailingIcon: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    supportingText: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label, style = MaterialTheme.typography.bodyMedium) },
        placeholder = if (placeholder.isNotEmpty()) {
            { Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)) }
        } else null,
        textStyle = if (mono) MonoTextStyle.copy(color = MaterialTheme.colorScheme.onSurface)
        else MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        keyboardOptions = keyboardOptions,
        trailingIcon = trailingIcon,
        isError = isError,
        supportingText = supportingText?.let { { Text(it) } },
        shape = MaterialTheme.shapes.medium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
        )
    )
}

@Composable
fun KeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    copyable: Boolean = true,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = if (copyable) 2.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = value,
                    style = MonoTextStyle.copy(fontWeight = FontWeight.Medium),
                    color = valueColor
                )
            }
            if (copyable && value.isNotEmpty()) {
                CopyButton(text = value, label = label)
            }
        }
    }
}

@Composable
fun SelectablePillRow(
    options: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onSelected(idx) },
                shape = RoundedCornerShape(50),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                )
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun MetricBadge(
    label: String,
    value: String,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SectionTitle(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun StatusDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
