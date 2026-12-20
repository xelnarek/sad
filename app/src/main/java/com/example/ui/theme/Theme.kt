package com.example.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val ArchitecturalGraphiteWhiteScheme = lightColorScheme(
    primary = ButtonPrimaryBg,
    onPrimary = ButtonPrimaryText,
    primaryContainer = SurfaceCardHighlight,
    onPrimaryContainer = TextPrimary,
    secondary = ChromeSilver,
    onSecondary = ButtonPrimaryText,
    secondaryContainer = SurfaceVariantDark,
    onSecondaryContainer = TextPrimary,
    tertiary = TextMuted,
    onTertiary = ButtonPrimaryText,
    background = DarkBackground,
    onBackground = CanvasTextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = SurfaceDark,
    surfaceContainerLow = SurfaceInput,
    surfaceContainer = SurfaceVariantDark,
    surfaceContainerHigh = SurfaceDark,
    surfaceContainerHighest = DarkBackgroundElevated,
    outline = BorderDark,
    outlineVariant = BorderSecondary,
    error = MicroStatusError,
    onError = ButtonPrimaryText,
    scrim = ModalScrimColor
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
    uncheckedTrackColor = SurfaceCardHighlight,
    uncheckedBorderColor = BorderSecondary,
    disabledCheckedThumbColor = SurfaceDark,
    disabledCheckedTrackColor = TextMuted,
    disabledUncheckedThumbColor = TextMuted,
    disabledUncheckedTrackColor = SurfaceVariantDark
)

@Composable
fun ApplySystemBarIconStyle(
    lightStatusBars: Boolean,
    lightNavigationBars: Boolean
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? ComponentActivity ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(activity.window, view)
            controller.isAppearanceLightStatusBars = lightStatusBars
            controller.isAppearanceLightNavigationBars = lightNavigationBars
        }
    }
}

@Composable
fun KapiTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ArchitecturalGraphiteWhiteScheme,
        typography = Typography,
        shapes = KapiShapes,
        content = content
    )
}
