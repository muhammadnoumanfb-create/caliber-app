package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightStudioColors = lightColorScheme(
    primary = SignalOrangeLight,
    onPrimary = Color.White,
    primaryContainer = SignalOrangeContainerLight,
    onPrimaryContainer = SignalOrangeOnContainerLight,
    secondary = AcidMossLight,
    onSecondary = Color.White,
    secondaryContainer = AcidMossContainerLight,
    onSecondaryContainer = AcidMossOnContainerLight,
    tertiary = CobaltLight,
    onTertiary = Color.White,
    tertiaryContainer = CobaltContainerLight,
    onTertiaryContainer = CobaltOnContainerLight,
    background = StudioPaper,
    onBackground = StudioInk,
    surface = StudioSurface,
    onSurface = StudioInk,
    surfaceVariant = StudioSurfaceHigh,
    onSurfaceVariant = StudioInkMuted,
    surfaceContainerLowest = StudioSurface,
    surfaceContainerLow = StudioPaper,
    surfaceContainer = StudioSurfaceHigh,
    surfaceContainerHigh = StudioSurfaceHighest,
    surfaceContainerHighest = StudioSurfaceHighest,
    outline = StudioBorder,
    outlineVariant = StudioBorder.copy(alpha = 0.65f),
    error = ErrorDark,
    onError = Color.White,
)

private val DarkEspressoColors = darkColorScheme(
    primary = SignalOrangeDark,
    onPrimary = Color(0xFF280B03),
    primaryContainer = SignalOrangeContainerDark,
    onPrimaryContainer = SignalOrangeOnContainerDark,
    secondary = AcidMossDark,
    onSecondary = Color(0xFF042216),
    secondaryContainer = AcidMossContainerDark,
    onSecondaryContainer = AcidMossOnContainerDark,
    tertiary = CobaltDark,
    onTertiary = Color(0xFF081B38),
    tertiaryContainer = CobaltContainerDark,
    onTertiaryContainer = CobaltOnContainerDark,
    background = EspressoBg,
    onBackground = EspressoInk,
    surface = EspressoSurface,
    onSurface = EspressoInk,
    surfaceVariant = EspressoSurfaceHigh,
    onSurfaceVariant = EspressoInkMuted,
    surfaceContainerLowest = EspressoBg,
    surfaceContainerLow = EspressoSurface,
    surfaceContainer = EspressoSurfaceHigh,
    surfaceContainerHigh = EspressoSurfaceHighest,
    surfaceContainerHighest = EspressoSurfaceHighest,
    outline = EspressoBorder,
    outlineVariant = EspressoBorder.copy(alpha = 0.65f),
    error = ErrorDark,
    onError = Color.White,
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp),
)

@Composable
fun ITToolsTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkEspressoColors else LightStudioColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
