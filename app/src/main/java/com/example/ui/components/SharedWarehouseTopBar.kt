package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PrinterConnectionState
import com.example.data.PrinterStatusKind
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.SteelAccent
import com.example.ui.theme.SteelBorder
import com.example.ui.theme.SteelBorderOverlay
import com.example.ui.theme.SteelChrome
import com.example.ui.theme.SteelDanger
import com.example.ui.theme.SteelSuccess
import com.example.ui.theme.SteelSurface1
import com.example.ui.theme.SteelSurface2
import com.example.ui.theme.SteelTextMuted
import com.example.ui.theme.SteelTextPrimary
import com.example.ui.theme.SteelTextSecondary
import com.example.ui.theme.SteelWarning

enum class TopBarCloudState {
    LIVE,
    SYNC,
    OFFLINE
}

/**
 * Resolves the live dot color for the shared Zebra printer icon across both PACZKI and GLOBAL.
 */
fun resolveZebraDotColor(
    printerStatus: PrinterConnectionState,
    configuredIp: String
): Color = when {
    printerStatus.status == PrinterStatusKind.ONLINE -> SteelSuccess
    printerStatus.status == PrinterStatusKind.ERROR -> SteelDanger
    printerStatus.status == PrinterStatusKind.CHECKING || printerStatus.status == PrinterStatusKind.PRINTING -> SteelWarning
    configuredIp.isNotBlank() -> SteelTextMuted
    else -> SteelTextMuted
}

/**
 * Shared 56dp Obsidian Steel TopBar (#0F1318, bottom 1dp #26303D).
 * Right-hand control order: compact "LIVE" pill -> [Zebra + dot] -> [TTS] -> [⋮].
 * Below 380dp width, TTS moves automatically into the overflow menu so tab labels never truncate at 360dp / 1.15x font.
 */
@Composable
fun SharedWarehouseTopBar(
    title: String,
    cloudState: TopBarCloudState,
    onStatusClick: () -> Unit,
    printerStatus: PrinterConnectionState,
    zebraIp: String,
    onPrinterClick: () -> Unit,
    audioEnabled: Boolean,
    onToggleAudio: (() -> Unit)?,
    overflowExpanded: Boolean,
    onOverflowExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    showBackButton: Boolean = false,
    onBackClick: (() -> Unit)? = null,
    backButtonTestTag: String = "topbar_back_button",
    titleTestTag: String = "topbar_title",
    statusPillTestTag: String = "header_cloud_status_pill",
    printerTestTag: String = "header_zebra_config_chip",
    audioTestTag: String = "topbar_audio_toggle_button",
    overflowTestTag: String = "topbar_overflow_menu_button",
    zebraMenuContent: (@Composable ColumnScope.() -> Unit)? = null,
    zebraMenuExpanded: Boolean = false,
    onZebraMenuDismiss: () -> Unit = {},
    showRightControls: Boolean = true,
    showDivider: Boolean = true,
    overflowMenuContent: @Composable ColumnScope.() -> Unit
) {
    val statusDotColor = when (cloudState) {
        TopBarCloudState.LIVE -> SteelSuccess
        TopBarCloudState.SYNC -> SteelWarning
        TopBarCloudState.OFFLINE -> SteelDanger
    }
    val statusLabel = when (cloudState) {
        TopBarCloudState.LIVE -> "LIVE"
        TopBarCloudState.SYNC -> "SYNC"
        TopBarCloudState.OFFLINE -> "OFF"
    }
    val zebraDotColor = resolveZebraDotColor(printerStatus = printerStatus, configuredIp = zebraIp)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(SteelChrome)
    ) {
        val compactWidth = maxWidth < 380.dp
        val showInlineTts = onToggleAudio != null && !compactWidth

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(start = if (showBackButton && onBackClick != null) 0.dp else 12.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                if (showBackButton && onBackClick != null) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag(backButtonTestTag)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Powrót",
                            tint = SteelTextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Text(
                    text = title,
                    color = SteelTextPrimary,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (compactWidth) 15.sp else 17.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp)
                        .testTag(titleTestTag)
                )

                // Compact status pill ("LIVE" / "SYNC" / "OFF" + 6dp dot)
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onStatusClick)
                        .padding(horizontal = 2.dp)
                        .testTag(statusPillTestTag),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(SteelSurface2)
                            .border(1.dp, SteelBorderOverlay, RoundedCornerShape(8.dp))
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(statusDotColor, CircleShape)
                        )
                        Text(
                            text = statusLabel,
                            color = SteelTextPrimary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (showRightControls) {
                    // 1) Zebra printer + 6dp status dot
                    Box {
                        IconButton(
                            onClick = onPrinterClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag(printerTestTag)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Print,
                                    contentDescription = "Drukarka Zebra i etykiety",
                                    tint = SteelTextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 3.dp, y = (-2).dp)
                                        .size(6.dp)
                                        .background(zebraDotColor, CircleShape)
                                        .border(1.dp, SteelChrome, CircleShape)
                                )
                            }
                        }
                        if (zebraMenuContent != null) {
                            DropdownMenu(
                                expanded = zebraMenuExpanded,
                                onDismissRequest = onZebraMenuDismiss,
                                containerColor = SteelSurface1,
                                border = BorderStroke(1.dp, SteelBorderOverlay),
                                content = zebraMenuContent
                            )
                        }
                    }

                    // 2) Inline TTS speaker toggle (hidden below 380dp; moved automatically into overflow menu)
                    if (showInlineTts) {
                        IconButton(
                            onClick = { onToggleAudio?.invoke() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag(audioTestTag)
                        ) {
                            Icon(
                                imageVector = if (audioEnabled) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                                contentDescription = if (audioEnabled) "Wycisz głos TTS" else "Włącz głos TTS",
                                tint = if (audioEnabled) SteelAccent else SteelTextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // 3) Overflow menu "⋮"
                    Box {
                        IconButton(
                            onClick = { onOverflowExpandedChange(true) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag(overflowTestTag)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "Więcej opcji",
                                tint = SteelTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = overflowExpanded,
                            onDismissRequest = { onOverflowExpandedChange(false) },
                            containerColor = SteelSurface1,
                            border = BorderStroke(1.dp, SteelBorderOverlay)
                        ) {
                            if (compactWidth && onToggleAudio != null) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (audioEnabled) "Wycisz głos TTS" else "Włącz głos TTS",
                                            color = SteelTextPrimary,
                                            fontSize = 13.sp
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (audioEnabled) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                                            contentDescription = null,
                                            tint = if (audioEnabled) SteelAccent else SteelTextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        onOverflowExpandedChange(false)
                                        onToggleAudio()
                                    },
                                    modifier = Modifier.testTag(audioTestTag)
                                )
                                HorizontalDivider(color = SteelBorder)
                            }
                            overflowMenuContent()
                        }
                    }
                }
            }
            if (showDivider) {
                HorizontalDivider(thickness = 1.dp, color = SteelBorder)
            }
        }
    }
}
