package com.example.gate

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BorderDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MicroStatusError
import com.example.ui.theme.MicroStatusWarning
import com.example.ui.theme.SteelAccent
import com.example.ui.theme.SteelSurface1
import com.example.ui.theme.SteelSurface2
import com.example.ui.theme.SteelTextMuted
import com.example.ui.theme.SteelTextPrimary
import com.example.ui.theme.SteelTextSecondary

internal fun gateAlertColor(severity: GateAlertSeverity): Color = when (severity) {
    GateAlertSeverity.CRITICAL -> MicroStatusError
    GateAlertSeverity.WARNING -> MicroStatusWarning
    GateAlertSeverity.INFO -> SteelAccent
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GateDeliverySignalBadgesRow(
    evaluation: GateDeliveryAlertEvaluation,
    delivery: GateDelivery,
    modifier: Modifier = Modifier
) {
    val containerLabel = delivery.formatContainerLabel()
    if (evaluation.badges.isEmpty() && containerLabel.isBlank()) return

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (containerLabel.isNotBlank()) {
            GateSilentSignalChip(
                text = containerLabel,
                color = SteelTextSecondary,
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.LocalShipping,
                        contentDescription = null,
                        tint = SteelTextSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                },
                mono = true
            )
        }
        evaluation.badges.forEach { badge ->
            val color = gateAlertColor(badge.severity)
            GateSilentSignalChip(
                text = badge.label,
                color = color,
                icon = {
                    when (badge.code) {
                        "URGENT", "HIGH" -> Icon(
                            imageVector = Icons.Outlined.PriorityHigh,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(12.dp)
                        )
                        "CUTOFF_OVERDUE", "CUTOFF_SOON", "SLA" -> Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(12.dp)
                        )
                        "ADR", "CIR", "DISCREPANCY", "REPORT" -> Icon(
                            imageVector = Icons.Outlined.Warning,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(12.dp)
                        )
                        else -> Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                },
                mono = badge.code.startsWith("CUTOFF")
            )
        }
    }
}

@Composable
internal fun GateSilentSignalChip(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
    icon: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.42f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            icon?.invoke()
            Text(
                text = text,
                color = color,
                fontFamily = if (mono) JetBrainsMonoFontFamily else null,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun GateSilentAlertStrip(
    title: String,
    subtitle: String,
    severity: GateAlertSeverity,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    testTagName: String? = null,
    onAction: (() -> Unit)? = null
) {
    val accent = gateAlertColor(severity)
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(accent.copy(alpha = 0.11f))
            .border(1.dp, accent.copy(alpha = 0.45f), shape)
            .then(
                if (onAction != null) Modifier.clickable(onClick = onAction) else Modifier
            )
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (severity == GateAlertSeverity.CRITICAL) Icons.Outlined.PriorityHigh else Icons.Outlined.Warning,
            contentDescription = title,
            tint = accent,
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                color = accent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = SteelTextSecondary,
                fontSize = 10.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!actionLabel.isNullOrBlank()) {
            Spacer(Modifier.width(2.dp))
            Text(
                text = actionLabel,
                color = accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun GateQuickAlertFilterRow(
    selectedFilter: GateDeliveryQuickFilter,
    counts: Map<GateDeliveryQuickFilter, Int>,
    onSelect: (GateDeliveryQuickFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        GateDeliveryQuickFilter.entries.forEach { filter ->
            val count = counts[filter] ?: 0
            val selected = selectedFilter == filter
            val isMutedEmpty = !selected && count == 0 && filter != GateDeliveryQuickFilter.ALL
            val labelText = if (filter == GateDeliveryQuickFilter.ALL) filter.label else "${filter.label} ($count)"
            FilterChip(
                selected = selected,
                onClick = { onSelect(filter) },
                label = {
                    Text(
                        text = labelText,
                        fontSize = 10.5.sp,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        maxLines = 1
                    )
                },
                colors = gateMonochromeChipColors(),
                border = gateMonochromeChipBorder(selected),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .alpha(if (isMutedEmpty) 0.58f else 1f)
                    .testTag("gate_quick_filter_${filter.name.lowercase()}")
            )
        }
    }
}

@Composable
internal fun GateCollapsibleFormSection(
    title: String,
    subtitle: String,
    expanded: Boolean,
    statusBadgeText: String? = null,
    statusBadgeColor: Color = SteelAccent,
    testTagName: String? = null,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(SteelSurface1)
            .border(1.dp, if (expanded) statusBadgeColor.copy(alpha = 0.45f) else BorderDark, shape)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(onClick = onToggle)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    color = SteelTextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = SteelTextMuted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!statusBadgeText.isNullOrBlank()) {
                GateSilentSignalChip(text = statusBadgeText, color = statusBadgeColor)
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "Zwiń sekcję $title" else "Rozwiń sekcję $title",
                tint = SteelTextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(170)) + fadeIn(tween(150)),
            exit = shrinkVertically(tween(140)) + fadeOut(tween(110))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SteelSurface2.copy(alpha = 0.35f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content
            )
        }
    }
}
