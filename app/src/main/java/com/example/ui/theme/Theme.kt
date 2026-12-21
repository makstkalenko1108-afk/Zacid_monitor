package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp

val LocalIsLightTheme = compositionLocalOf { false }

private val DarkSkyRadarColorScheme = darkColorScheme(
    primary = RadarCyan,
    onPrimary = DarkAppBg,
    primaryContainer = RadarCyanDim,
    onPrimaryContainer = TextPrimary,
    secondary = RadarTeal,
    onSecondary = DarkAppBg,
    secondaryContainer = DarkAppSurfaceElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = ThreatUavAmber,
    onTertiary = DarkAppBg,
    background = DarkAppBg,
    onBackground = TextPrimary,
    surface = DarkAppSurface,
    onSurface = TextPrimary,
    surfaceVariant = DarkAppSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = DarkAppBorder,
    outlineVariant = RadarBorderBright,
    error = ThreatBallisticRed,
    onError = TextPrimary
)

private val LightSkyRadarColorScheme = lightColorScheme(
    primary = LightAccentBlue,
    onPrimary = LightAppSurface,
    primaryContainer = LightAccentBlueContainer,
    onPrimaryContainer = LightTextPrimary,
    secondary = LightAccentTeal,
    onSecondary = LightAppSurface,
    secondaryContainer = LightAppSurfaceElevated,
    onSecondaryContainer = LightTextPrimary,
    tertiary = RadarAmber,
    onTertiary = LightTextPrimary,
    background = LightAppBg,
    onBackground = LightTextPrimary,
    surface = LightAppSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightAppSurfaceElevated,
    onSurfaceVariant = LightTextSecondary,
    outline = LightAppBorder,
    outlineVariant = LightMapNeighborBorderStroke,
    error = LightThreatRed,
    onError = LightAppSurface
)

val SkyRadarShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SkyRadarTheme(
    isLightTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalIsLightTheme provides isLightTheme) {
        MaterialTheme(
            colorScheme = if (isLightTheme) LightSkyRadarColorScheme else DarkSkyRadarColorScheme,
            typography = SkyRadarTypography,
            shapes = SkyRadarShapes,
            content = content
        )
    }
}
