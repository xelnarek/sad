package com.example.gate

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FirestoreDatabaseProvider
import com.example.data.NetworkTransportInfo
import com.example.data.SnapshotHealthState
import com.example.data.SnapshotStreamHealth
import com.example.ui.components.DetailedNetworkAndSnapshotCard
import com.example.ui.components.GateCollectionsSnapshotBreakdown
import com.example.ui.components.MultiUserPresenceListCard
import com.example.ui.theme.BorderLight
import com.example.ui.theme.ButtonPrimaryBg
import com.example.ui.theme.ButtonPrimaryText
import com.example.ui.theme.ChromePlatinum
import com.example.ui.theme.ChromeSilver
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MicroStatusError
import com.example.ui.theme.MicroStatusLive
import com.example.ui.theme.OnNeonInk
import com.example.ui.theme.SteelAccent
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceDarkElevated
import com.example.ui.theme.SurfaceVariantDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
internal fun GatePhotoSourceChooserDialog(
    category: GatePhotoCategory,
    deliveryReference: String,
    existingInCategory: GatePhoto?,
    onDismiss: () -> Unit,
    onTakeCameraPhoto: (GatePhotoCategory) -> Unit,
    onPickFromGallery: (GatePhotoCategory) -> Unit,
    onPreviewExisting: (GatePhoto) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp),
        title = {
            Text(category.label.uppercase(), color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Wybierz źródło zdjęcia dla przesyłki $deliveryReference:",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                Button(
                    onClick = { onTakeCameraPhoto(category) },
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("gate_take_photo_button")
                ) {
                    Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("ZRÓB ZDJĘCIE APARATEM", fontWeight = FontWeight.ExtraBold)
                }
                OutlinedButton(
                    onClick = { onPickFromGallery(category) },
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("gate_pick_photo_button")
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, tint = SteelAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("WYBIERZ Z GALERII", color = SteelAccent, fontWeight = FontWeight.Bold)
                }
                if (existingInCategory != null) {
                    TextButton(
                        onClick = { onPreviewExisting(existingInCategory) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            "PODGLĄD OSTATNIEGO ZDJĘCIA W TEJ KATEGORII",
                            color = TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
internal fun GateOnlineUsersDialog(
    isNetworkOnline: Boolean,
    signedInCloudAccount: String?,
    isRealtimeConnected: Boolean,
    hasPermissionError: Boolean,
    requiresGoogleConnectForSync: Boolean,
    cloudConnectionStatus: String,
    activeUsersCount: Int,
    gateConfirmedSourcesCount: Int,
    gateExpectedSourcesCount: Int,
    gateHasPendingWrites: Boolean,
    lastRealtimeEventAt: Long?,
    lastCloudSyncAt: Long?,
    lastCloudSyncError: String?,
    networkTransportInfo: NetworkTransportInfo,
    syncRepo: GateCloudSyncRepository,
    stats: GateStats,
    cloudSyncSummary: GateCloudSyncSummary,
    gateSourceStates: Map<String, SnapshotHealthState>,
    onlineUsers: List<com.example.data.ActiveUserPresence>,
    onDismiss: () -> Unit,
    onTriggerGoogleCloudConnect: () -> Unit,
    onTriggerBrowserGoogleCloudConnect: () -> Unit,
    onRefreshSync: () -> Unit
) {
    val context = LocalContext.current
    val isLiveDialog = isNetworkOnline && !signedInCloudAccount.isNullOrBlank() && isRealtimeConnected && !hasPermissionError
    val dialogVisibleOnlineCount = if (
        isNetworkOnline &&
        !signedInCloudAccount.isNullOrBlank() &&
        (isRealtimeConnected || cloudConnectionStatus == "LIVE") &&
        !hasPermissionError
    ) {
        activeUsersCount
    } else {
        0
    }
    val activeDbName = remember(context) {
        runCatching { FirestoreDatabaseProvider.getActiveDatabaseName(context) }.getOrDefault("—")
    }
    val gateStreamState = when {
        !isNetworkOnline || signedInCloudAccount.isNullOrBlank() -> SnapshotHealthState.OFFLINE
        hasPermissionError -> SnapshotHealthState.ERROR
        isRealtimeConnected -> SnapshotHealthState.SERVER_LIVE
        gateConfirmedSourcesCount > 0 -> SnapshotHealthState.CACHE_ONLY
        else -> SnapshotHealthState.CONNECTING
    }
    val gateSummaryStream = SnapshotStreamHealth(
        streamKey = "gate",
        label = "GATE $gateConfirmedSourcesCount/$gateExpectedSourcesCount",
        state = gateStreamState,
        isFromCache = !isRealtimeConnected,
        hasPendingWrites = gateHasPendingWrites,
        confirmedSubStreams = gateConfirmedSourcesCount,
        totalSubStreams = gateExpectedSourcesCount,
        itemCount = gateConfirmedSourcesCount,
        lastEventAtMs = lastRealtimeEventAt ?: lastCloudSyncAt,
        lastServerConfirmedAtMs = if (isRealtimeConnected) lastRealtimeEventAt ?: lastCloudSyncAt else null,
        errorMessage = lastCloudSyncError
    )
    val gateNeedsAuthRecovery = syncRepo.isAnonymousSession() ||
        !syncRepo.hasAuthenticatedSession() ||
        hasPermissionError ||
        requiresGoogleConnectForSync

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(if (isLiveDialog) MicroStatusLive else MicroStatusError, CircleShape)
                )
                Icon(Icons.Outlined.Group, contentDescription = null, tint = SteelAccent)
                Text("SIEĆ, GATE 8/8 ON-SNAPSHOT", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailedNetworkAndSnapshotCard(
                    transportInfo = networkTransportInfo,
                    cloudConnectionStatus = when {
                        !isNetworkOnline -> "NO_NETWORK"
                        isLiveDialog -> "LIVE"
                        signedInCloudAccount.isNullOrBlank() || hasPermissionError -> "AUTH_REQUIRED"
                        else -> "RECONNECTING"
                    },
                    streams = listOf(gateSummaryStream),
                    activeDbName = activeDbName,
                    authDiagnostic = syncRepo.currentAuthDiagnosticLabel(),
                    pendingGateOpsCount = stats.pendingSyncCount,
                    pendingGatePhotosCount = cloudSyncSummary.pendingPhotos,
                    activeUsersCount = dialogVisibleOnlineCount,
                    cloudDiagnosticError = lastCloudSyncError,
                    onGoogleSignIn = if (gateNeedsAuthRecovery) {
                        {
                            onDismiss()
                            onTriggerGoogleCloudConnect()
                        }
                    } else {
                        null
                    },
                    onBrowserGoogleSignIn = if (gateNeedsAuthRecovery) {
                        {
                            onDismiss()
                            onTriggerBrowserGoogleCloudConnect()
                        }
                    } else {
                        null
                    },
                    compactMode = false
                )

                if (gateNeedsAuthRecovery) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onTriggerBrowserGoogleCloudConnect()
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceDarkElevated),
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("gate_dialog_browser_google_button")
                    ) {
                        Text(
                            text = "ZALOGUJ PRZEZ PRZEGLĄDARKĘ (KLON DUAL APP)",
                            color = SteelAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp
                        )
                    }
                }

                GateCollectionsSnapshotBreakdown(sourceStates = gateSourceStates)

                MultiUserPresenceListCard(
                    users = onlineUsers,
                    isNetworkOnline = isNetworkOnline,
                    isCloudLive = isLiveDialog || cloudConnectionStatus == "LIVE",
                    emptyMessage = if (!isNetworkOnline) {
                        "Brak internetu — praca w trybie offline SQLite."
                    } else if (isLiveDialog) {
                        "Synchronizacja aktywnej sesji obecności z Firestore — kliknij ODŚWIEŻ SYNC, aby wymusić odczyt."
                    } else {
                        "Brak aktywnych sesji w chmurze lub oczekiwanie na synchronizację."
                    }
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onRefreshSync,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("ODŚWIEŻ SYNC", color = ChromeSilver, fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("ZAMKNIJ", fontWeight = FontWeight.Bold)
            }
        },
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp)
    )
}

@Composable
internal fun GateStatChip(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = color,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(label, color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
internal fun GateStatChip(label: String, count: Int, color: Color) {
    val animatedCount by animateIntAsState(
        targetValue = count,
        animationSpec = tween(durationMillis = 280),
        label = "gateStatChip_$label"
    )
    GateStatChip(label = label, value = animatedCount.toString(), color = color)
}

internal fun gateRoleLabel(
    isAdmin: Boolean,
    canManage: Boolean,
    canCreateDelivery: Boolean,
    canOperateWarehouse: Boolean
): String = when {
    isAdmin -> "ADMINISTRATOR"
    canManage -> "KIEROWNIK"
    canCreateDelivery && canOperateWarehouse -> "BIURO + MAGAZYN"
    canCreateDelivery -> "BIURO"
    canOperateWarehouse -> "MAGAZYN"
    else -> "BRAK RÓL"
}
