package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.NetworkCell
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.VpnLock
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ActiveUserPresence
import com.example.data.NetworkTransportInfo
import com.example.data.NetworkTransportKind
import com.example.data.SnapshotHealthState
import com.example.data.SnapshotStreamHealth
import com.example.data.formatRelativeAgeShort
import com.example.ui.theme.BorderDark
import com.example.ui.theme.BorderLight
import com.example.ui.theme.ChromePlatinum
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MicroStatusError
import com.example.ui.theme.MicroStatusLive
import com.example.ui.theme.MicroStatusWarning
import com.example.ui.theme.OnNeonInk
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceDarkElevated
import com.example.ui.theme.SurfaceInput
import com.example.ui.theme.SurfaceVariantDark
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

internal fun colorForSnapshotState(state: SnapshotHealthState): Color = when (state) {
    SnapshotHealthState.SERVER_LIVE -> MicroStatusLive
    SnapshotHealthState.CACHE_ONLY, SnapshotHealthState.CONNECTING -> MicroStatusWarning
    SnapshotHealthState.ERROR, SnapshotHealthState.OFFLINE -> MicroStatusError
}

internal fun hasAuthOrPermissionDiagnostic(
    cloudConnectionStatus: String,
    hasActiveDeviceSession: Boolean,
    diagnostic: String?
): Boolean {
    if (cloudConnectionStatus == "AUTH_REQUIRED" || !hasActiveDeviceSession) return true
    val msg = diagnostic?.trim().orEmpty()
    if (msg.isBlank()) return false
    return msg.contains("PERMISSION_DENIED", ignoreCase = true) ||
        msg.contains("klon", ignoreCase = true) ||
        msg.contains("uprawnień", ignoreCase = true) ||
        msg.contains("token", ignoreCase = true) ||
        msg.contains("zaloguj", ignoreCase = true)
}

@Composable
private fun transportIconForKind(kind: NetworkTransportKind) = when (kind) {
    NetworkTransportKind.WIFI -> Icons.Outlined.Wifi
    NetworkTransportKind.CELLULAR -> Icons.Outlined.NetworkCell
    NetworkTransportKind.ETHERNET -> Icons.Outlined.Lan
    NetworkTransportKind.VPN -> Icons.Outlined.VpnLock
    NetworkTransportKind.OTHER -> Icons.Outlined.Wifi
    NetworkTransportKind.OFFLINE -> Icons.Outlined.WifiOff
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailedNetworkAndSnapshotCard(
    transportInfo: NetworkTransportInfo,
    cloudConnectionStatus: String,
    streams: List<SnapshotStreamHealth>,
    activeDbName: String,
    authDiagnostic: String,
    pendingPackagesCount: Int = 0,
    pendingAtypicalCount: Int = 0,
    pendingGateOpsCount: Int = 0,
    pendingGatePhotosCount: Int = 0,
    activeUsersCount: Int = 0,
    cloudDiagnosticError: String? = null,
    onRefreshSync: (() -> Unit)? = null,
    onOpenMultiUserDialog: (() -> Unit)? = null,
    onGoogleSignIn: (() -> Unit)? = null,
    onBrowserGoogleSignIn: (() -> Unit)? = null,
    compactMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val liveCount = streams.count { it.isServerConfirmed }
    val errorStream = streams.firstOrNull { it.state == SnapshotHealthState.ERROR && !it.errorMessage.isNullOrBlank() }
    val effectiveError = cloudDiagnosticError?.takeIf { it.isNotBlank() } ?: errorStream?.errorMessage
    val overallDotColor = when {
        !transportInfo.isOnline -> MicroStatusError
        effectiveError != null || streams.any { it.state == SnapshotHealthState.ERROR } -> MicroStatusError
        cloudConnectionStatus == "LIVE" && liveCount > 0 -> MicroStatusLive
        streams.any { it.state == SnapshotHealthState.SERVER_LIVE } -> MicroStatusLive
        cloudConnectionStatus == "OFFLINE" -> MicroStatusError
        else -> MicroStatusWarning
    }
    val hasPendingWrites = streams.any { it.hasPendingWrites } ||
        pendingPackagesCount > 0 || pendingAtypicalCount > 0 || pendingGateOpsCount > 0

    Column(
        modifier = modifier
            .fillMaxWidth()
            .uhdGlassSurface(
                shape = RoundedCornerShape(12.dp),
                accentColor = if (cloudConnectionStatus == "LIVE") ChromePlatinum else BorderLight,
                highlighted = cloudConnectionStatus == "LIVE"
            )
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (transportInfo.isOnline) {
                        transportIconForKind(transportInfo.transportKind)
                    } else {
                        Icons.Outlined.CloudOff
                    },
                    contentDescription = "Transport sieciowy",
                    tint = ChromePlatinum,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "SIEĆ & FIRESTORE ON-SNAPSHOT",
                    color = TextPrimary,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(SurfaceInput)
                    .border(1.dp, BorderLight, RoundedCornerShape(7.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(overallDotColor, CircleShape)
                )
                Text(
                    text = "${transportInfo.transportKind.shortBadge} • $liveCount/${streams.size} LIVE",
                    color = TextPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Text(
            text = transportInfo.detailedSummary(),
            color = if (transportInfo.isOnline) TextPrimary else MicroStatusError,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )

        if (!compactMode) {
            Text(
                text = "Baza: $activeDbName",
                color = TextMuted,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Sesja: $authDiagnostic",
                color = TextSecondary,
                fontSize = 11.sp
            )
        }

        // Real-time queue and telemetry metrics
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            MiniTelemetryTag(
                label = "Room PACZKI",
                value = pendingPackagesCount.toString(),
                accent = if (pendingPackagesCount > 0) MicroStatusWarning else TextPrimary
            )
            MiniTelemetryTag(
                label = "Room T1",
                value = pendingAtypicalCount.toString(),
                accent = if (pendingAtypicalCount > 0) MicroStatusWarning else TextPrimary
            )
            MiniTelemetryTag(
                label = "Kolejka Gate",
                value = pendingGateOpsCount.toString(),
                accent = if (pendingGateOpsCount > 0) MicroStatusWarning else TextPrimary
            )
            if (pendingGatePhotosCount > 0) {
                MiniTelemetryTag(
                    label = "Foto",
                    value = pendingGatePhotosCount.toString(),
                    accent = MicroStatusWarning
                )
            }
            MiniTelemetryTag(
                label = "Zapis SDK",
                value = if (hasPendingWrites) "OCZEKUJE" else "CZYSTY",
                accent = if (hasPendingWrites) MicroStatusWarning else ChromeSilver
            )
        }

        // Per-stream onSnapshot verification chips (Neutral Graphite + tiny status dot)
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("snapshot_health_streams_list"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val now = System.currentTimeMillis()
            streams.forEach { stream ->
                val dotColor = colorForSnapshotState(stream.state)
                val age = formatRelativeAgeShort(stream.lastServerConfirmedAtMs ?: stream.lastEventAtMs, now)
                val detailSuffix = when {
                    stream.state == SnapshotHealthState.ERROR -> "BŁĄD"
                    stream.state == SnapshotHealthState.OFFLINE -> "OFFLINE"
                    stream.state == SnapshotHealthState.CONNECTING -> "ŁĄCZENIE"
                    stream.hasPendingWrites -> "ZAPIS"
                    stream.isServerConfirmed && stream.totalSubStreams > 1 ->
                        "${stream.confirmedSubStreams}/${stream.totalSubStreams} • $age"
                    stream.isServerConfirmed -> "${stream.itemCount} • $age"
                    else -> "CACHE SDK"
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(SurfaceInput)
                        .border(
                            1.dp,
                            if (stream.state == SnapshotHealthState.ERROR) MicroStatusError.copy(alpha = 0.45f) else BorderDark,
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(dotColor, CircleShape)
                    )
                    Text(
                        text = "${stream.label}: $detailSuffix",
                        color = if (stream.state == SnapshotHealthState.ERROR) MicroStatusError else TextPrimary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        if (!effectiveError.isNullOrBlank()) {
            Text(
                text = "Diagnostyka: $effectiveError",
                color = MicroStatusError,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (onRefreshSync != null || onOpenMultiUserDialog != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onRefreshSync != null) {
                    OutlinedButton(
                        onClick = onRefreshSync,
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, BorderLight),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceDarkElevated),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("network_panel_refresh_button")
                    ) {
                        Icon(Icons.Outlined.Sync, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "ODŚWIEŻ SYNC",
                            color = ChromePlatinum,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
                if (onOpenMultiUserDialog != null) {
                    OutlinedButton(
                        onClick = onOpenMultiUserDialog,
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, BorderDark),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceDark),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("network_panel_users_button")
                    ) {
                        Icon(Icons.Outlined.Group, contentDescription = null, tint = ChromeSilver, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "ONLINE ($activeUsersCount)",
                            color = TextPrimary,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (onGoogleSignIn != null || onBrowserGoogleSignIn != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onGoogleSignIn != null) {
                    OutlinedButton(
                        onClick = onGoogleSignIn,
                        shape = RoundedCornerShape(9.dp),
                        border = null,
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = com.example.ui.theme.ButtonPrimaryBg,
                            contentColor = com.example.ui.theme.ButtonPrimaryText
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("network_panel_google_button")
                    ) {
                        Text(
                            text = "ZALOGUJ GOOGLE",
                            color = com.example.ui.theme.ButtonPrimaryText,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
                if (onBrowserGoogleSignIn != null) {
                    OutlinedButton(
                        onClick = onBrowserGoogleSignIn,
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, BorderLight),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceDarkElevated),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("network_panel_browser_google_button")
                    ) {
                        Text(
                            text = "PRZEGLĄDARKA (KLON)",
                            color = TextPrimary,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniTelemetryTag(label: String, value: String, accent: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(SurfaceInput)
            .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, color = TextMuted, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
        Text(
            value,
            color = accent,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GateCollectionsSnapshotBreakdown(
    sourceStates: Map<String, SnapshotHealthState>,
    modifier: Modifier = Modifier
) {
    if (sourceStates.isEmpty()) return
    val labels = listOf(
        "gate_deliveries" to "Dostawy",
        "gate_units" to "Palety",
        "gate_dispatches" to "Wydania",
        "gate_dispatch_units" to "Załad.",
        "gate_photos" to "Foto",
        "gate_drivers" to "Transp.",
        "gate_audit" to "Audyt",
        "gate_dispatch_reopen_history" to "Reopen"
    )
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("gate_collections_snapshot_breakdown"),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        labels.forEach { (key, title) ->
            val state = sourceStates[key] ?: SnapshotHealthState.CONNECTING
            val dotColor = colorForSnapshotState(state)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(SurfaceInput)
                    .border(
                        1.dp,
                        if (state == SnapshotHealthState.ERROR) MicroStatusError.copy(alpha = 0.45f) else BorderDark,
                        RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(modifier = Modifier.size(5.dp).background(dotColor, CircleShape))
                Text(
                    text = "$title:${state.badgeLabel}",
                    color = if (state == SnapshotHealthState.ERROR) MicroStatusError else TextPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun MultiUserPresenceListCard(
    users: List<ActiveUserPresence>,
    isNetworkOnline: Boolean,
    isCloudLive: Boolean,
    emptyMessage: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentPackage = context.packageName
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "AKTYWNI W CHMURZE (${if (isCloudLive && isNetworkOnline) users.size else 0}):",
            color = ChromeSilver,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )

        if (!isCloudLive || !isNetworkOnline || users.isEmpty()) {
            Text(
                text = emptyMessage,
                color = TextSecondary,
                fontSize = 11.sp
            )
        } else {
            val now = System.currentTimeMillis()
            users.forEach { user ->
                val agoSec = ((now - user.lastActive) / 1000L).coerceAtLeast(0L)
                val isCloneProfile = (user.appPackage.isNotBlank() &&
                    !user.appPackage.equals(currentPackage, ignoreCase = true)) ||
                    user.deviceName.contains("Dual App", ignoreCase = true)
                val deviceLabel = user.deviceName.ifBlank { user.installationId.take(10) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceVariantDark, RoundedCornerShape(9.dp))
                        .border(1.dp, BorderDark, RoundedCornerShape(9.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(
                                        if (user.pendingCount > 0) MicroStatusWarning else MicroStatusLive,
                                        CircleShape
                                    )
                            )
                            Text(
                                text = user.username,
                                color = TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isCloneProfile) {
                                Text(
                                    text = "DUAL APP",
                                    color = ChromePlatinum,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .background(SurfaceDarkElevated, RoundedCornerShape(4.dp))
                                        .border(1.dp, BorderLight, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Text(
                            text = if (agoSec <= 5L) "teraz" else "${agoSec}s temu",
                            color = TextSecondary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = buildString {
                                if (deviceLabel.isNotBlank()) append(deviceLabel)
                                if (user.appVersion.isNotBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append("v${user.appVersion}")
                                }
                                if (user.pendingCount > 0) {
                                    if (isNotEmpty()) append(" • ")
                                    append("kolejka:${user.pendingCount}")
                                }
                            }.ifBlank { "Sesja aktywna" },
                            color = TextMuted,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = user.connectionState,
                            color = if (user.connectionState.equals("LIVE", ignoreCase = true)) ChromePlatinum else MicroStatusWarning,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
