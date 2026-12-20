package com.example.ui.theme

import androidx.activity.ComponentActivity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePickerColors
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButtonColors
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Shapes
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

// Obsidian Steel Material 3 dark color scheme — strictly zero white, zero purple, flat graphite layers.
private val ObsidianSteelColorScheme = darkColorScheme(
    primary = SteelAccent,
    onPrimary = SteelOnAccent,
    primaryContainer = SteelAccentSoft,
    onPrimaryContainer = SteelTextPrimary,
    secondary = SteelTextSecondary,
    onSecondary = SteelOnAccent,
    secondaryContainer = SteelSurface2,
    onSecondaryContainer = SteelTextPrimary,
    tertiary = SteelTextMuted,
    onTertiary = SteelOnAccent,
    tertiaryContainer = SteelSurface2,
    onTertiaryContainer = SteelTextPrimary,
    background = SteelCanvas,
    onBackground = SteelTextPrimary,
    surface = SteelSurface1,
    onSurface = SteelTextPrimary,
    surfaceVariant = SteelSurface2,
    onSurfaceVariant = SteelTextSecondary,
    surfaceContainerLowest = SteelCanvas,
    surfaceContainerLow = SteelChrome,
    surfaceContainer = SteelSurface1,
    surfaceContainerHigh = SteelSurface2,
    surfaceContainerHighest = SteelSurface3,
    outline = SteelBorder,
    outlineVariant = SteelBorderOverlay,
    error = SteelDanger,
    onError = SteelOnAccent,
    errorContainer = SteelDangerSoft,
    onErrorContainer = SteelDanger,
    scrim = SteelScrim
)

val KapiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(14.dp)
)

@Composable
fun kapiSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = SteelOnAccent,
    checkedTrackColor = SteelAccent,
    checkedBorderColor = SteelAccent,
    uncheckedThumbColor = SteelTextMuted,
    uncheckedTrackColor = SteelSurface2,
    uncheckedBorderColor = SteelBorderOverlay,
    disabledCheckedThumbColor = SteelSurface2,
    disabledCheckedTrackColor = SteelTextDisabled,
    disabledUncheckedThumbColor = SteelTextDisabled,
    disabledUncheckedTrackColor = SteelSurface1,
    disabledUncheckedBorderColor = SteelBorder
)

@Composable
fun kapiCheckboxColors(): CheckboxColors = CheckboxDefaults.colors(
    checkedColor = SteelAccent,
    uncheckedColor = SteelBorderOverlay,
    checkmarkColor = SteelOnAccent,
    disabledCheckedColor = SteelTextDisabled,
    disabledUncheckedColor = SteelBorder,
    disabledIndeterminateColor = SteelTextDisabled
)

@Composable
fun kapiRadioButtonColors(): RadioButtonColors = RadioButtonDefaults.colors(
    selectedColor = SteelAccent,
    unselectedColor = SteelBorderOverlay,
    disabledSelectedColor = SteelTextDisabled,
    disabledUnselectedColor = SteelBorder
)

@Composable
fun kapiOutlinedTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = SteelTextPrimary,
    unfocusedTextColor = SteelTextPrimary,
    disabledTextColor = SteelTextDisabled,
    errorTextColor = SteelTextPrimary,
    focusedContainerColor = SteelSurface2,
    unfocusedContainerColor = SteelSurface2,
    disabledContainerColor = SteelSurface1,
    errorContainerColor = SteelSurface2,
    cursorColor = SteelAccent,
    errorCursorColor = SteelDanger,
    focusedBorderColor = SteelBorderFocus,
    unfocusedBorderColor = SteelBorder,
    disabledBorderColor = SteelBorder,
    errorBorderColor = SteelDanger,
    focusedLeadingIconColor = SteelAccent,
    unfocusedLeadingIconColor = SteelTextMuted,
    focusedTrailingIconColor = SteelTextSecondary,
    unfocusedTrailingIconColor = SteelTextMuted,
    focusedLabelColor = SteelAccent,
    unfocusedLabelColor = SteelTextMuted,
    focusedPlaceholderColor = SteelTextMuted,
    unfocusedPlaceholderColor = SteelTextMuted,
    disabledPlaceholderColor = SteelTextDisabled
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun kapiDatePickerColors(): DatePickerColors = DatePickerDefaults.colors(
    containerColor = SteelSurface1,
    titleContentColor = SteelTextMuted,
    headlineContentColor = SteelTextPrimary,
    weekdayContentColor = SteelTextMuted,
    subheadContentColor = SteelTextSecondary,
    navigationContentColor = SteelTextSecondary,
    yearContentColor = SteelTextSecondary,
    disabledYearContentColor = SteelTextDisabled,
    currentYearContentColor = SteelAccent,
    selectedYearContentColor = SteelOnAccent,
    selectedYearContainerColor = SteelAccent,
    dayContentColor = SteelTextPrimary,
    disabledDayContentColor = SteelTextDisabled,
    selectedDayContentColor = SteelOnAccent,
    selectedDayContainerColor = SteelAccent,
    todayContentColor = SteelAccent,
    todayDateBorderColor = SteelAccentBorder,
    dayInSelectionRangeContentColor = SteelTextPrimary,
    dayInSelectionRangeContainerColor = SteelAccentSoft,
    dividerColor = SteelBorder
)

@Composable
fun ApplySystemBarIconStyle(
    lightStatusBars: Boolean = false,
    lightNavigationBars: Boolean = false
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KapiTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val steelRipple = RippleConfiguration(color = SteelSurface3)
    MaterialTheme(
        colorScheme = ObsidianSteelColorScheme,
        typography = Typography,
        shapes = KapiShapes
    ) {
        CompositionLocalProvider(LocalRippleConfiguration provides steelRipple) {
            content()
        }
    }
}
