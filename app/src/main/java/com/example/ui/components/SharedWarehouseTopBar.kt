package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.foundation.BorderStroke
import com.example.data.PrinterConnectionState
import com.example.data.PrinterStatusKind
import com.example.ui.theme.BorderDark
import com.example.ui.theme.ChromeBarBorder
import com.example.ui.theme.ChromeBarBorderLight
import com.example.ui.theme.ChromeBarElevated
import com.example.ui.theme.ChromeBarMuted
import com.example.ui.theme.ChromeBarSurface
import com.example.ui.theme.ChromeBarText
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MicroStatusError
import com.example.ui.theme.MicroStatusLive
import com.example.ui.theme.MicroStatusWarning
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextMuted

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
    printerStatus.status == PrinterStatusKind.ONLINE -> MicroStatusLive
    printerStatus.status == PrinterStatusKind.ERROR -> MicroStatusError
    printerStatus.status == PrinterStatusKind.CHECKING || printerStatus.status == PrinterStatusKind.PRINTING -> MicroStatusWarning
    configuredIp.isNotBlank() -> TextMuted
    else -> TextMuted
}

/**
 * Shared 56dp industrial dark graphite TopBar used identically in PACZKI and GLOBAL.
 * Right-hand icon order is strictly fixed: Status pill -> Zebra printer -> TTS -> Overflow "⋮".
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
        TopBarCloudState.LIVE -> MicroStatusLive
        TopBarCloudState.SYNC -> MicroStatusWarning
        TopBarCloudState.OFFLINE -> MicroStatusError
    }
    val statusLabel = when (cloudState) {
        TopBarCloudState.LIVE -> "LIVE"
        TopBarCloudState.SYNC -> "SYNC"
        TopBarCloudState.OFFLINE -> "OFFLINE"
    }
    val zebraDotColor = resolveZebraDotColor(printerStatus = printerStatus, configuredIp = zebraIp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ChromeBarSurface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(start = if (showBackButton && onBackClick != null) 0.dp else 10.dp, end = 2.dp),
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
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Powrót",
                        tint = ChromeBarText,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Text(
                text = title,
                color = ChromeBarText,
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                letterSpacing = (-0.2).sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 2.dp)
                    .testTag(titleTestTag)
            )

            // Compact status pill ("LIVE" / "SYNC" / "OFFLINE" + 6dp dot)
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onStatusClick)
                    .padding(horizontal = 2.dp)
                    .testTag(statusPillTestTag),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(ChromeBarElevated)
                        .border(1.dp, ChromeBarBorderLight, RoundedCornerShape(999.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(statusDotColor, CircleShape)
                    )
                    Text(
                        text = statusLabel,
                        color = ChromeBarText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (showRightControls) {
                // 1) Zebra printer + live dot (same state in PACZKI and GLOBAL)
                Box {
                    IconButton(
                        onClick = onPrinterClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag(printerTestTag)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Print,
                                contentDescription = "Drukarka Zebra i etykiety",
                                tint = ChromeBarText,
                                modifier = Modifier.size(20.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 2.dp, y = (-2).dp)
                                    .size(7.dp)
                                    .background(zebraDotColor, CircleShape)
                                    .border(1.dp, ChromeBarSurface, CircleShape)
                            )
                        }
                    }
                    if (zebraMenuContent != null) {
                        DropdownMenu(
                            expanded = zebraMenuExpanded,
                            onDismissRequest = onZebraMenuDismiss,
                            containerColor = SurfaceDark,
                            border = BorderStroke(1.dp, BorderDark),
                            content = zebraMenuContent
                        )
                    }
                }

                // 2) TTS speaker toggle
                if (onToggleAudio != null) {
                    IconButton(
                        onClick = onToggleAudio,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag(audioTestTag)
                    ) {
                        Icon(
                            imageVector = if (audioEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = if (audioEnabled) "Wycisz głos TTS" else "Włącz głos TTS",
                            tint = if (audioEnabled) ChromeBarText else ChromeBarMuted,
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
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Więcej opcji",
                            tint = ChromeBarText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = { onOverflowExpandedChange(false) },
                        containerColor = SurfaceDark,
                        border = BorderStroke(1.dp, BorderDark),
                        content = overflowMenuContent
                    )
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(thickness = 1.dp, color = ChromeBarBorder)
        }
    }
}
