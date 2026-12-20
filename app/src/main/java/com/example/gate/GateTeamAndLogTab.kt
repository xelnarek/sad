package com.example.gate

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.ui.theme.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GateTeamAndLogTab(
    isAdmin: Boolean,
    canManage: Boolean = false,
    users: List<String>,
    roleAssignments: Map<String, Set<String>>,
    auditEvents: List<GateAuditEvent>,
    kpiMetrics: GateKpiMetrics,
    cloudSyncSummary: GateCloudSyncSummary,
    networkTransportInfo: NetworkTransportInfo = NetworkTransportInfo(),
    activeUsersCount: Int = 0,
    totalGateRecordsCount: Int = 0,
    busy: Boolean = false,
    onOpenNetworkDetails: () -> Unit = {},
    onConnectGoogleAccount: () -> Unit,
    onDisconnectGoogleAccount: () -> Unit = {},
    onSyncCloudNow: () -> Unit,
    onAssignRoles: (String, Set<String>) -> Boolean,
    onClearAuditLog: () -> Unit = {},
    onWipeAllGateData: () -> Unit = {},
    onMessage: (String) -> Unit
) {
    var roleAssignmentsLocal by remember(roleAssignments) { mutableStateOf(roleAssignments) }
    var roleUser by remember(users) { mutableStateOf(users.firstOrNull().orEmpty()) }
    val normalizedSelectedRoles = remember(roleUser, roleAssignmentsLocal) {
        val raw = roleAssignmentsLocal[roleUser].orEmpty()
        buildSet {
            raw.forEach { role ->
                when (role.trim().uppercase(java.util.Locale.ROOT)) {
                    "OFFICE", "BIURO" -> add("OFFICE")
                    "WAREHOUSE", "MAGAZYN", "RECEIVING", "DISPATCH" -> add("WAREHOUSE")
                    "MANAGER", "KIEROWNIK" -> add("MANAGER")
                }
            }
        }
    }
    var roleOffice by remember(roleUser, normalizedSelectedRoles) { mutableStateOf("OFFICE" in normalizedSelectedRoles) }
    var roleWarehouse by remember(roleUser, normalizedSelectedRoles) { mutableStateOf("WAREHOUSE" in normalizedSelectedRoles) }
    var roleManager by remember(roleUser, normalizedSelectedRoles) { mutableStateOf("MANAGER" in normalizedSelectedRoles) }
    var auditFilter by remember { mutableStateOf(GateAuditFilter.ALL) }
    var showClearAuditDialog by remember { mutableStateOf(false) }
    var showWipeAllDialog by remember { mutableStateOf(false) }
    val canDestructiveMaintenance = isAdmin || canManage

    val filteredAudit = remember(auditEvents, auditFilter) {
        auditEvents.filter { ev ->
            when (auditFilter) {
                GateAuditFilter.ALL -> true
                GateAuditFilter.DELIVERY -> ev.action.startsWith("DELIVERY") || ev.action.startsWith("ARRIVAL")
                GateAuditFilter.UNIT -> ev.action.startsWith("UNIT")
                GateAuditFilter.DISPATCH -> ev.action.startsWith("DISPATCH")
                GateAuditFilter.PHOTO -> ev.action.startsWith("PHOTO")
                GateAuditFilter.TRANSPORT -> ev.action.startsWith("TRANSPORT") || ev.action.startsWith("DRIVER")
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "gate_kpi_management_card") {
            GateSectionCard(
                title = "ZARZĄDZANIE — KPI I STATYSTYKI E-BRAMY",
                subtitle = "Bieżąca skuteczność operacyjna terminalu, terminowość SLA i obciążenie ramp.",
                accent = SteelAccent,
                headerAction = {
                    Icon(
                        imageVector = Icons.Outlined.Analytics,
                        contentDescription = null,
                        tint = SteelAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val columns = if (maxWidth < 460.dp) 2 else 4
                    val metrics = listOf(
                        Triple("SLA NA CZAS", "${kpiMetrics.onTimePercent}%", if (kpiMetrics.onTimePercent >= 85) SegmentEmerald else MicroStatusWarning),
                        Triple("DOSTAWY", "${kpiMetrics.closedDeliveries}/${kpiMetrics.totalDeliveries}", SteelAccent),
                        Triple("ROZBIEŻN.", kpiMetrics.discrepancyCount.toString(), if (kpiMetrics.discrepancyCount > 0) MicroStatusWarning else TextMuted),
                        Triple("BLOKADY", kpiMetrics.blockedUnits.toString(), if (kpiMetrics.blockedUnits > 0) MicroStatusError else TextMuted),
                        Triple("JEDN. ZAŁAD.", "${kpiMetrics.totalUnitsLoaded}/${kpiMetrics.totalUnitsRegistered}", SegmentViolet),
                        Triple("TRANSP. NA TER.", kpiMetrics.activeTransportsCount.toString(), SegmentAmber),
                        Triple("ŚR. POBYT", "${kpiMetrics.avgTransportDwellMinutes}m", TextPrimary)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        metrics.chunked(columns).forEach { rowMetrics ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowMetrics.forEach { (label, valStr, color) ->
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        GateStatChip(label, valStr, color)
                                    }
                                }
                                repeat(columns - rowMetrics.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                Text(
                    text = "Szczyt obłożenia (dziś): ${kpiMetrics.peakSlotLabel}",
                    color = ChromeSilver,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        item(key = "gate_cloud_sync_card") {
            val statusAccent = when {
                cloudSyncSummary.isRealtimeActive -> SegmentEmerald
                cloudSyncSummary.hasPermissionError -> MicroStatusError
                cloudSyncSummary.isSignedIn -> SteelAccent
                else -> MicroStatusWarning
            }
            GateSectionCard(
                title = "CHMURA GATE • CZAS RZECZYWISTY (LIVE)",
                subtitle = "Automatyczna synchronizacja na żywo Firestore (snapshots) i Storage w bazie KapiKluska Global.",
                accent = statusAccent,
                headerAction = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .background(SurfaceDarkElevated, RoundedCornerShape(8.dp))
                            .border(1.dp, BorderLight, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        if (cloudSyncSummary.isRealtimeActive) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(MicroStatusLive, CircleShape)
                            )
                        } else {
                            Icon(
                                imageVector = if (cloudSyncSummary.isSignedIn && !cloudSyncSummary.hasPermissionError) {
                                    Icons.Outlined.CloudDone
                                } else {
                                    Icons.Outlined.CloudOff
                                },
                                contentDescription = null,
                                tint = statusAccent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = when {
                                cloudSyncSummary.isRealtimeActive -> "LIVE AKTYWNY"
                                cloudSyncSummary.hasPermissionError -> "BRAK UPRAWNIEŃ"
                                cloudSyncSummary.isSignedIn -> "ŁĄCZENIE LIVE..."
                                else -> "OFFLINE"
                            },
                            color = statusAccent,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            ) {
                if (cloudSyncSummary.isSignedIn) {
                    Text(
                        text = if (cloudSyncSummary.isAnonymousSession) {
                            "Tryb sesji: SESJA MAGAZYNOWA (anonimowa)"
                        } else {
                            "Konto chmury Google: ${cloudSyncSummary.signedInEmail ?: "Połączono"}"
                        },
                        color = if (cloudSyncSummary.hasPermissionError) MicroStatusWarning else SegmentEmerald,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when {
                            cloudSyncSummary.isRealtimeActive ->
                                "Zmiany dostaw, palet, wydań, transportu i zdjęć odświeżają się natychmiast na wszystkich urządzeniach."
                            cloudSyncSummary.hasPermissionError && cloudSyncSummary.isAnonymousSession ->
                                "Połącz konto Google lub kliknij synchronizację, aby odnowić uprawnienia sesji chmury."
                            cloudSyncSummary.hasPermissionError ->
                                "Wystąpił błąd uprawnień Firestore — odśwież połączenie lub przełącz konto Google."
                            else ->
                                "Inicjalizowanie strumienia czasu rzeczywistego Firestore..."
                        },
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                } else {
                    Text(
                        text = "Brak aktywnej sesji chmury — zmiany zapisują się lokalnie i zostaną wysłane natychmiast po połączeniu.",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
                val context = LocalContext.current
                val gateStreamState = when {
                    !networkTransportInfo.isOnline -> SnapshotHealthState.OFFLINE
                    cloudSyncSummary.hasPermissionError -> SnapshotHealthState.ERROR
                    cloudSyncSummary.isRealtimeActive -> SnapshotHealthState.SERVER_LIVE
                    cloudSyncSummary.confirmedSourcesCount > 0 -> SnapshotHealthState.CACHE_ONLY
                    cloudSyncSummary.isSignedIn -> SnapshotHealthState.CONNECTING
                    else -> SnapshotHealthState.OFFLINE
                }
                val gateStream = SnapshotStreamHealth(
                    streamKey = "gate",
                    label = "GATE ${cloudSyncSummary.confirmedSourcesCount}/${cloudSyncSummary.expectedSourcesCount}",
                    state = gateStreamState,
                    isFromCache = !cloudSyncSummary.isRealtimeActive,
                    hasPendingWrites = cloudSyncSummary.hasPendingWrites,
                    confirmedSubStreams = cloudSyncSummary.confirmedSourcesCount,
                    totalSubStreams = cloudSyncSummary.expectedSourcesCount,
                    itemCount = cloudSyncSummary.confirmedSourcesCount,
                    lastEventAtMs = cloudSyncSummary.lastRealtimeEventAt ?: cloudSyncSummary.lastSyncedAt,
                    lastServerConfirmedAtMs = if (cloudSyncSummary.isRealtimeActive) {
                        cloudSyncSummary.lastRealtimeEventAt ?: cloudSyncSummary.lastSyncedAt
                    } else null,
                    errorMessage = cloudSyncSummary.lastError
                )
                DetailedNetworkAndSnapshotCard(
                    transportInfo = networkTransportInfo,
                    cloudConnectionStatus = when {
                        !networkTransportInfo.isOnline -> "NO_NETWORK"
                        cloudSyncSummary.isRealtimeActive -> "LIVE"
                        cloudSyncSummary.isSignedIn -> "RECONNECTING"
                        else -> "AUTH_REQUIRED"
                    },
                    streams = listOf(gateStream),
                    activeDbName = remember(context) {
                        runCatching { FirestoreDatabaseProvider.getActiveDatabaseName(context) }.getOrDefault("—")
                    },
                    authDiagnostic = if (cloudSyncSummary.isSignedIn) {
                        if (cloudSyncSummary.isAnonymousSession) "SESJA MAGAZYNOWA (ograniczona)" else "Google LIVE (${cloudSyncSummary.signedInEmail ?: "OK"})"
                    } else "Brak aktywnej sesji Google",
                    pendingGateOpsCount = cloudSyncSummary.pendingOperations,
                    pendingGatePhotosCount = cloudSyncSummary.pendingPhotos,
                    activeUsersCount = activeUsersCount,
                    cloudDiagnosticError = cloudSyncSummary.lastError,
                    onRefreshSync = if (cloudSyncSummary.isSignedIn && !cloudSyncSummary.isSyncing) onSyncCloudNow else null,
                    onOpenMultiUserDialog = onOpenNetworkDetails,
                    compactMode = false
                )
                GateCollectionsSnapshotBreakdown(sourceStates = cloudSyncSummary.sourceStates)
                val liveTimestamp = cloudSyncSummary.lastRealtimeEventAt ?: cloudSyncSummary.lastSyncedAt
                Text(
                    text = "Kolejka zapisu: ${cloudSyncSummary.pendingOperations} oper. • Zdjęcia: ${cloudSyncSummary.pendingPhotos}" +
                        (liveTimestamp?.let { " • Ostatni impuls LIVE: ${formatGateTimeShort(it)}" } ?: ""),
                    color = TextMuted,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp
                )
                if (!cloudSyncSummary.isSignedIn) {
                    Button(
                        enabled = !cloudSyncSummary.isSyncing,
                        onClick = onConnectGoogleAccount,
                        colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("gate_connect_google_button")
                    ) {
                        Icon(Icons.Outlined.AccountCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("POŁĄCZ KONTO GOOGLE (TRYB LIVE)", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !cloudSyncSummary.isSyncing,
                            onClick = onSyncCloudNow,
                            colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("gate_sync_now_button")
                        ) {
                            Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (cloudSyncSummary.isSyncing) "SYNCHRONIZACJA..." else "WYMUSZ PEŁNĄ SYNCHRONIZACJĘ",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                enabled = !cloudSyncSummary.isSyncing,
                                onClick = onConnectGoogleAccount,
                                border = BorderStroke(1.dp, if (cloudSyncSummary.isAnonymousSession) SteelAccent.copy(alpha = 0.65f) else BorderDark),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gate_switch_google_button")
                            ) {
                                Text(
                                    text = if (cloudSyncSummary.isAnonymousSession) "POŁĄCZ GOOGLE" else "ZMIEŃ KONTO",
                                    color = if (cloudSyncSummary.isAnonymousSession) SteelAccent else TextSecondary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            OutlinedButton(
                                enabled = !cloudSyncSummary.isSyncing,
                                onClick = onDisconnectGoogleAccount,
                                border = BorderStroke(1.dp, MicroStatusError.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gate_disconnect_google_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Logout,
                                    contentDescription = null,
                                    tint = MicroStatusError,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text("WYLOGUJ CHMURĘ", color = MicroStatusError, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (isAdmin) {
            item(key = "gate_admin_roles") {
                GateSectionCard(
                    title = "ADMINISTRACJA RÓL GATE",
                    subtitle = "Uprawnienia działają natychmiast w zakładce GATE i trybie bramowym oraz synchronizują się z chmurą (wymagane konto Google administratora).",
                    accent = SegmentViolet
                ) {
                    if (users.isEmpty()) {
                        Text("Brak zdefiniowanych operatorów.", color = TextMuted, fontSize = 11.sp)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            users.forEach { user ->
                                val currentRoles = roleAssignmentsLocal[user].orEmpty()
                                val normalizedForSummary = buildSet {
                                    currentRoles.forEach { r ->
                                        when (r.trim().uppercase(java.util.Locale.ROOT)) {
                                            "OFFICE", "BIURO" -> add("BIURO")
                                            "WAREHOUSE", "MAGAZYN", "RECEIVING", "DISPATCH" -> add("MAGAZYN")
                                            "MANAGER", "KIEROWNIK" -> add("KIEROWNIK")
                                        }
                                    }
                                }
                                val roleSummary = if (normalizedForSummary.isEmpty()) "BRAK DOSTĘPU" else normalizedForSummary.sorted().joinToString(" + ")
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (roleUser == user) SurfaceCardHighlight else SurfaceInput)
                                        .border(1.dp, if (roleUser == user) SegmentViolet else BorderDark, RoundedCornerShape(10.dp))
                                        .clickable { roleUser = user }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(user, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text(roleSummary, color = if (normalizedForSummary.isEmpty()) TextMuted else SegmentViolet, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        if (roleUser.isNotBlank()) {
                            HorizontalDivider(color = BorderDark)
                            Text("ROLE DLA: $roleUser", color = SegmentViolet, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            val checkColors = CheckboxDefaults.colors(
                                checkedColor = ButtonPrimaryBg,
                                checkmarkColor = ButtonPrimaryText,
                                uncheckedColor = TextMuted
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { roleOffice = !roleOffice }
                            ) {
                                Checkbox(checked = roleOffice, onCheckedChange = { roleOffice = it }, colors = checkColors)
                                Text("BIURO (wprowadzanie dostaw, awizacje i raporty 100%)", color = TextPrimary, fontSize = 12.sp)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { roleWarehouse = !roleWarehouse }
                            ) {
                                Checkbox(checked = roleWarehouse, onCheckedChange = { roleWarehouse = it }, colors = checkColors)
                                Text("MAGAZYN (przyjęcia, palety, zdjęcia, wydania i transport)", color = TextPrimary, fontSize = 12.sp)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { roleManager = !roleManager }
                            ) {
                                Checkbox(checked = roleManager, onCheckedChange = { roleManager = it }, colors = checkColors)
                                Text("KIEROWNIK (pełna kontrola, ponowne otwarcia i utrzymanie)", color = TextPrimary, fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    val roles = buildSet {
                                        if (roleOffice) add("OFFICE")
                                        if (roleWarehouse) add("WAREHOUSE")
                                        if (roleManager) add("MANAGER")
                                    }
                                    if (onAssignRoles(roleUser, roles)) {
                                        roleAssignmentsLocal = roleAssignmentsLocal + (roleUser to roles)
                                        onMessage("Zapisano uprawnienia GATE dla: $roleUser")
                                    } else {
                                        onMessage("Nie udało się zapisać ról GATE.")
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("gate_save_roles_button")
                            ) {
                                Text("ZAPISZ UPRAWNIENIA GATE", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        if (canDestructiveMaintenance) {
            item(key = "gate_database_maintenance") {
                GateSectionCard(
                    title = "CZYSZCZENIE I RESET BAZY GATE",
                    subtitle = "Trwałe usuwanie danych operacyjnych GATE (dostawy, importy, palety, wydania, transport, zdjęcia i audyt) lokalnie oraz w chmurze.",
                    accent = MicroStatusError
                ) {
                    Text(
                        text = "Rekordy operacyjne w bazie: $totalGateRecordsCount • Wpisy dziennika audytu: ${auditEvents.size}",
                        color = TextSecondary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Button(
                        enabled = !busy && !cloudSyncSummary.isSyncing,
                        onClick = { showWipeAllDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MicroStatusError.copy(alpha = 0.16f),
                            contentColor = MicroStatusError
                        ),
                        border = BorderStroke(1.dp, MicroStatusError.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("gate_wipe_all_button")
                    ) {
                        Icon(Icons.Outlined.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "WYCZYŚĆ CAŁĄ BAZĘ GATE (WSZYSTKO)",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp
                        )
                    }
                    OutlinedButton(
                        enabled = !busy && !cloudSyncSummary.isSyncing && auditEvents.isNotEmpty(),
                        onClick = { showClearAuditDialog = true },
                        border = BorderStroke(1.dp, MicroStatusError.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("gate_clear_audit_button")
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MicroStatusError, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "WYCZYŚĆ DZIENNIK AUDYTU (${auditEvents.size})",
                            color = MicroStatusError,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        item(key = "gate_audit_header") {
            GateSectionCard(
                title = "DZIENNIK OPERACYJNY GATE (${filteredAudit.size})",
                subtitle = "Niezależny rejestr audytowy operacji bramowych.",
                headerAction = if (canDestructiveMaintenance && auditEvents.isNotEmpty()) {
                    {
                        TextButton(
                            enabled = !busy && !cloudSyncSummary.isSyncing,
                            onClick = { showClearAuditDialog = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("gate_header_clear_audit_button")
                        ) {
                            Text("USUŃ LOG", color = MicroStatusError, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else null
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GateAuditFilter.entries.forEach { item ->
                        FilterChip(
                            selected = auditFilter == item,
                            onClick = { auditFilter = item },
                            label = { Text(item.label, fontSize = 10.5.sp) },
                            colors = gateMonochromeChipColors(),
                            border = gateMonochromeChipBorder(auditFilter == item),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        if (filteredAudit.isEmpty()) {
            item(key = "gate_audit_empty") {
                GateSectionCard(title = "BRAK ZDARZEŃ") {
                    Text("Brak wpisów dla wybranego filtra.", color = TextMuted, fontSize = 11.sp)
                }
            }
        } else {
            items(filteredAudit, key = { it.id }) { event ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceDark)
                        .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = formatGateTimeShort(event.createdAt),
                        color = TextMuted,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(event.action, color = SteelAccent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        Text(event.details, color = TextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }
    }

    if (showClearAuditDialog) {
        AlertDialog(
            onDismissRequest = { showClearAuditDialog = false },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp),
            title = { Text("WYCZYŚCIĆ DZIENNIK AUDYTU?", color = MicroStatusError, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
            text = {
                Text(
                    "Usunie wszystkie wpisy dziennika audytu (${auditEvents.size}) z urządzenia i chmury Firestore. Dostawy, palety, wydania i transport pozostaną nietknięte.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearAuditDialog = false
                        onClearAuditLog()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MicroStatusError.copy(alpha = 0.2f),
                        contentColor = MicroStatusError
                    ),
                    border = BorderStroke(1.dp, MicroStatusError),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("gate_confirm_clear_audit_button")
                ) {
                    Text("USUŃ DZIENNIK", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearAuditDialog = false },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showWipeAllDialog) {
        AlertDialog(
            onDismissRequest = { showWipeAllDialog = false },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp),
            title = { Text("WYCZYŚCIĆ CAŁĄ BAZĘ GATE?", color = MicroStatusError, fontWeight = FontWeight.Black, fontSize = 14.sp) },
            text = {
                Text(
                    "Operacja nieodwracalnie usunie WSZYSTKIE dostawy, rozformowania importowe, palety/opakowania, wydania, transporty, zdjęcia (lokalne i Storage) oraz dziennik audytu — z tego urządzenia i chmury Firebase.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWipeAllDialog = false
                        onWipeAllGateData()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MicroStatusError.copy(alpha = 0.22f),
                        contentColor = MicroStatusError
                    ),
                    border = BorderStroke(1.dp, MicroStatusError),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("gate_confirm_wipe_all_button")
                ) {
                    Text("TAK, USUŃ WSZYSTKO", fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showWipeAllDialog = false },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
