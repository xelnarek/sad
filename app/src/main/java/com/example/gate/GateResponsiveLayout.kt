package com.example.gate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Breakpoints based on physical UI width, independent from device density. */
object GateLayoutBreakpoints {
    const val COMPACT_WIDTH_DP = 380
    const val MEDIUM_WIDTH_DP = 600

    fun shouldUseTwoColumns(widthDp: Float): Boolean = widthDp >= COMPACT_WIDTH_DP

    fun shouldUseThreeColumns(widthDp: Float): Boolean = widthDp >= MEDIUM_WIDTH_DP

    fun horizontalPadding(widthDp: Float): Dp = when {
        widthDp >= 840f -> 24.dp
        widthDp >= MEDIUM_WIDTH_DP -> 16.dp
        else -> 10.dp
    }

    fun verticalSpacing(widthDp: Float): Dp = when {
        widthDp >= MEDIUM_WIDTH_DP -> 12.dp
        else -> 8.dp
    }

    fun columnCount(widthDp: Float): Int = when {
        widthDp >= 840f -> 4
        widthDp >= MEDIUM_WIDTH_DP -> 3
        shouldUseTwoColumns(widthDp) -> 2
        else -> 1
    }

    /** Number of always-visible primary tabs for the GATE shell. */
    fun navigationColumnCount(widthDp: Float): Int = when {
        widthDp >= 840f -> 6
        widthDp >= 600f -> 3
        widthDp >= 320f -> 2
        else -> 2
    }

    /** Six compact operational KPIs use three columns on phones and one row on wide screens. */
    fun headerMetricColumnCount(widthDp: Float): Int = if (widthDp >= 840f) 6 else 3

    /** Dashboard cards stay large enough to scan quickly on a phone. */
    fun dashboardMetricColumnCount(widthDp: Float): Int = if (widthDp < 560f) 2 else 4

    /** Transport filters and ramp occupancy use 2 columns on phones, 4 on wide screens. */
    fun transportGridColumnCount(widthDp: Float): Int = if (widthDp < 560f) 2 else 4
}

/** Adaptively places compact operation tiles without horizontal scrolling. */
@Composable
fun GateAdaptiveColumns(
    widthDp: Float,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val count = GateLayoutBreakpoints.columnCount(widthDp)
    if (count <= 1) {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(GateLayoutBreakpoints.verticalSpacing(widthDp)), content = content)
    } else {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(GateLayoutBreakpoints.verticalSpacing(widthDp))) {
            // Callers decide row grouping; this overload keeps a stable base for one-column fallback.
            content()
        }
    }
}

/** A readable two-row shell for GATE primary controls on narrow displays. */
@Composable
fun GateControlRow(
    widthDp: Float,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val spacing = GateLayoutBreakpoints.verticalSpacing(widthDp)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        content = content
    )
}
