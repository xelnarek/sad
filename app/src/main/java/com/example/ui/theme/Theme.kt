package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val IndustrialDarkGraphiteScheme = darkColorScheme(
    primary = ButtonPrimaryBg,
    onPrimary = ButtonPrimaryText,
    primaryContainer = SurfaceVariantDark,
    onPrimaryContainer = TextPrimary,
    secondary = ChromeSilver,
    onSecondary = DarkBackground,
    secondaryContainer = SurfaceDark,
    onSecondaryContainer = TextPrimary,
    tertiary = TextMuted,
    onTertiary = DarkBackground,
    background = DarkBackground,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkBackgroundElevated,
    surfaceContainer = SurfaceDark,
    surfaceContainerHigh = SurfaceVariantDark,
    surfaceContainerHighest = SurfaceCardHighlight,
    outline = BorderDark,
    outlineVariant = BorderLight,
    error = MicroStatusError,
    onError = TextPrimary
)

val KapiShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun kapiSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = ButtonPrimaryText,
    checkedTrackColor = ButtonPrimaryBg,
    checkedBorderColor = ButtonPrimaryBg,
    uncheckedThumbColor = ChromeSilver,
    uncheckedTrackColor = SurfaceVariantDark,
    uncheckedBorderColor = BorderLight,
    disabledCheckedThumbColor = SurfaceDark,
    disabledCheckedTrackColor = TextMuted,
    disabledUncheckedThumbColor = TextMuted,
    disabledUncheckedTrackColor = SurfaceDark
)

@Composable
fun KapiTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = IndustrialDarkGraphiteScheme,
        typography = Typography,
        shapes = KapiShapes,
        content = content
    )
}
