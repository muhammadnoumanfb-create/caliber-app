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

private val PureOledColors = DarkEspressoColors.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF0A0A0A),
    surfaceVariant = Color(0xFF141414),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF080808),
    surfaceContainer = Color(0xFF111111),
    surfaceContainerHigh = Color(0xFF181818),
    surfaceContainerHighest = Color(0xFF202020),
    outline = Color(0xFF2C2C2C),
    outlineVariant = Color(0xFF1F1F1F),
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
    pureOled: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        pureOled -> PureOledColors
        darkTheme -> DarkEspressoColors
        else -> LightStudioColors
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
