package com.example.gate

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material.icons.outlined.Outbox
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.NetworkTransportInfo
import com.example.data.SnapshotHealthState
import com.example.data.formatRelativeAgeShort
import com.example.ui.components.HudReticleCornerOverlay
import com.example.ui.components.SectorRingGauge
import com.example.ui.components.colorForSnapshotState
import com.example.ui.components.opticalSweepSheen
import com.example.ui.components.pulseLoading
import com.example.ui.components.tactilePressScale
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.*

private data class GateDashboardMetric(
    val label: String,
    val count: Int,
    val accent: Color,
    val onClick: () -> Unit
)

private enum class GateDashboardRoleView(val label: String) {
    COMBINED("WSZYSTKO"),
    OFFICE("BIURO"),
    WAREHOUSE("MAGAZYN")
}

@Composable
private fun GlobalKpiGrid(metrics: List<GateDashboardMetric>) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns = GateLayoutBreakpoints.dashboardMetricColumnCount(maxWidth.value)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            metrics.chunked(columns).forEach { rowMetrics ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowMetrics.forEach { metric ->
                        GlobalKpiTile(
                            label = metric.label,
                            count = metric.count,
                            accent = metric.accent,
                            modifier = Modifier.weight(1f),
                            onClick = metric.onClick
                        )
                    }
                    repeat(columns - rowMetrics.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun GateDashboardTab(
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    allUnits: List<GateUnit>,
    transports: List<GateTransportVisit> = emptyList(),
    stats: GateStats = GateStats(),
    networkTransportInfo: NetworkTransportInfo = NetworkTransportInfo(),
    cloudSyncSummary: GateCloudSyncSummary = GateCloudSyncSummary(),
    activeUsersCount: Int = 0,
    onOpenNetworkDetails: () -> Unit = {},
    showCloudConnectBanner: Boolean = false,
    requiresGoogleConnectForSync: Boolean = false,
    isConnectingCloud: Boolean = false,
    isDualAppProfile: Boolean = false,
    onConnectGoogle: () -> Unit = {},
    onConnectBrowserGoogle: () -> Unit = {},
    onOpenDualAppGoogleSettings: () -> Unit = {},
    onSelectTab: (GateTab) -> Unit = {},
    onOpenExportDeliveries: () -> Unit,
    onOpenImportDevanning: () -> Unit,
    onOpenDispatches: () -> Unit,
    onOpenDeliveriesSegment: (GateDeliveryModeFilter, GateWorkSegment) -> Unit = { mode, _ ->
        if (mode == GateDeliveryModeFilter.IMPORT_DEVANNING) onOpenImportDevanning() else onOpenExportDeliveries()
    },
    onOpenDispatchesSegment: (GateWorkSegment) -> Unit = { onOpenDispatches() },
    onOpenStockTable: () -> Unit,
    onOpenSchedule: () -> Unit,
    onSelectDelivery: (GateDelivery) -> Unit,
    onOpenTransport: (GateTransportVisit) -> Unit = {},
    onOpenDispatch: (GateDispatch) -> Unit = {},
    onConfirmSuggestedLinks: (GateTransportVisit, GateDelivery?, GateDispatch?) -> Unit = { _, _, _ -> },
    canCreateDelivery: Boolean = true,
    canOperateWarehouse: Boolean = true,
    isAdmin: Boolean = false,
    onQuickCreateDelivery: () -> Unit = { onOpenDeliveriesSegment(GateDeliveryModeFilter.ALL, GateWorkSegment.PENDING) },
    onOpenTransports: () -> Unit = { onSelectTab(GateTab.TRANSPORT) }
) {
    val nowMillis = rememberGateMinuteTickerMillis()
    val summary = remember(deliveries, allUnits, dispatches, nowMillis) {
        computeGlobalDashboardSummary(
            deliveries = deliveries,
            allUnits = allUnits,
            dispatches = dispatches,
            nowMillis = nowMillis
        )
    }

    val isOfficeOnly = canCreateDelivery && !canOperateWarehouse && !isAdmin
    val isWarehouseOnly = canOperateWarehouse && !canCreateDelivery && !isAdmin
    val defaultRoleView = when {
        isOfficeOnly -> GateDashboardRoleView.OFFICE
        isWarehouseOnly -> GateDashboardRoleView.WAREHOUSE
        else -> GateDashboardRoleView.COMBINED
    }
    var selectedRoleView by remember(defaultRoleView) { mutableStateOf(defaultRoleView) }

    val pendingDeliveries = remember(deliveries) {
        deliveries.filter { deliveryWorkSegment(it) == GateWorkSegment.PENDING }
    }
    val receivedDeliveriesCount = remember(deliveries) {
        deliveries.count { deliveryWorkSegment(it) == GateWorkSegment.RECEIVED }
    }
    val pendingMissingSlotCount = remember(pendingDeliveries) {
        pendingDeliveries.count { it.ramp.isNullOrBlank() || it.slotStartTime == null }
    }
    val openDispatchesCount = remember(dispatches) {
        dispatches.count { it.completedAt == null }
    }

    val totalAlertsCount = summary.totalCriticalAlertsCount
    val devanningActiveCount = (summary.devanningTotalCount - summary.devanningCompletedCount).coerceAtLeast(0)
    val heroAccent = if (summary.urgentOpenCount > 0 || summary.cutOffAlertCount > 0 || summary.overdueSlaCount > 0) {
        MicroStatusError
    } else {
        SteelAccent
    }
    val heroRoleLabel = when (selectedRoleView) {
        GateDashboardRoleView.OFFICE -> "BIURO • AWIZACJE I RAPORTY"
        GateDashboardRoleView.WAREHOUSE -> "MAGAZYN • PRZYJĘCIA I WYDANIA"
        GateDashboardRoleView.COMBINED -> "LIVE CFS • PULPIT OPERACYJNY"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("gate_dashboard_list"),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Dedicated Home Menu Launcher: 6-tile KapiKluska Global module navigation
        item(key = "global_module_menu", contentType = "module_menu") {
            GateHomeModuleLauncherGrid(
                stats = stats,
                onSelectTab = onSelectTab
            )
        }

        // Pulpit-only compact 6-KPI telemetry strip (scrolls with Pulpit so it never squeezes small screens)
        item(key = "global_pulpit_kpis", contentType = "pulpit_kpis") {
            GatePulpitKpiStrip(
                stats = stats,
                alertsCount = totalAlertsCount
            )
        }

        // Silent visual critical alert bar (zero extra sounds)
        if (totalAlertsCount > 0) {
            item(key = "global_silent_alert_strip", contentType = "silent_alert_strip") {
                val hasCritical = summary.urgentOpenCount > 0 ||
                    summary.overdueSlaCount > 0 ||
                    summary.cutOffAlertCount > 0 ||
                    summary.duplicateBookingAlerts.isNotEmpty()
                val alertParts = buildList {
                    if (summary.urgentOpenCount > 0) add("Pilne/wys.: ${summary.urgentOpenCount}")
                    if (summary.cutOffAlertCount > 0) add("CUT-OFF: ${summary.cutOffAlertCount}")
                    if (summary.overdueSlaCount > 0) add("SLA: ${summary.overdueSlaCount}")
                    if (summary.discrepancyAlertCount > 0) add("Niezg.: ${summary.discrepancyAlertCount}")
                    if (summary.unreportedExportAlerts.isNotEmpty()) add("Raporty: ${summary.unreportedExportAlerts.size}")
                    if (summary.duplicateBookingAlerts.isNotEmpty()) add("Duplikaty: ${summary.duplicateBookingAlerts.size}")
                    if (summary.missingSlotCount > 0) add("Bez slotu: ${summary.missingSlotCount}")
                }
                GateSilentAlertStrip(
                    title = "Alerty operacyjne: $totalAlertsCount",
                    subtitle = alertParts.joinToString(" • "),
                    severity = if (hasCritical) GateAlertSeverity.CRITICAL else GateAlertSeverity.WARNING,
                    actionLabel = "DOSTAWY",
                    testTagName = "gate_dashboard_alert_strip",
                    onAction = { onOpenDeliveriesSegment(GateDeliveryModeFilter.ALL, GateWorkSegment.PENDING) }
                )
            }
        }

        // Concise warehouse connection summary (tap opens full technical details)
        item(key = "gate_network_detail_card", contentType = "network_detail") {
            val gateDotColor = when {
                !networkTransportInfo.isOnline || cloudSyncSummary.hasPermissionError -> MicroStatusError
                cloudSyncSummary.isRealtimeActive -> MicroStatusLive
                cloudSyncSummary.isSignedIn -> MicroStatusWarning
                else -> MicroStatusError
            }
            val confirmedCount = cloudSyncSummary.confirmedSourcesCount.coerceIn(0, cloudSyncSummary.expectedSourcesCount)
            val expectedCount = cloudSyncSummary.expectedSourcesCount.coerceAtLeast(1)
            val lastPulseAge = formatRelativeAgeShort(cloudSyncSummary.lastRealtimeEventAt ?: cloudSyncSummary.lastSyncedAt)
            val totalQueuedGate = cloudSyncSummary.pendingOperations + cloudSyncSummary.pendingPhotos
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .background(SurfaceDark, RoundedCornerShape(12.dp))
                    .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenNetworkDetails)
                    .padding(horizontal = 12.dp, vertical = 9.dp)
                    .testTag("gate_network_detail_card"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(gateDotColor, CircleShape)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = when {
                            !networkTransportInfo.isOnline -> "Offline — praca lokalna"
                            cloudSyncSummary.hasPermissionError -> "Wymagane ponowne logowanie Google"
                            cloudSyncSummary.isRealtimeActive -> "Online • $confirmedCount/$expectedCount aktywnych"
                            else -> "Łączenie z serwerem..."
                        },
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append("Online: $activeUsersCount os.")
                            append(" • Sync: $lastPulseAge")
                            if (totalQueuedGate > 0) {
                                append(" • Do wysłania: $totalQueuedGate")
                            }
                        },
                        color = if (totalQueuedGate > 0) MicroStatusWarning else TextSecondary,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val firstBrokenState = cloudSyncSummary.sourceStates.values.firstOrNull { it == SnapshotHealthState.ERROR }
                if (firstBrokenState != null) {
                    Text(
                        text = "BŁĄD",
                        color = MicroStatusError,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = "Szczegóły połączenia i synchronizacji",
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Scrollable Offline Google Connect Banner inside Pulpit
        if (showCloudConnectBanner) {
            item(key = "global_cloud_connect_banner", contentType = "cloud_banner") {
                GatePulpitCloudConnectBanner(
                    requiresGoogleConnectForSync = requiresGoogleConnectForSync,
                    isConnectingCloud = isConnectingCloud,
                    isDualAppProfile = isDualAppProfile,
                    onConnectGoogle = onConnectGoogle,
                    onConnectBrowserGoogle = onConnectBrowserGoogle,
                    onOpenDualAppGoogleSettings = onOpenDualAppGoogleSettings
                )
            }
        }

        // Hero Banner: Dimensional dark graphite summary card with top highlight
        item(key = "global_hero", contentType = "hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .uhdGlassSurface(RoundedCornerShape(15.dp), accentColor = heroAccent)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(if (totalAlertsCount > 0) MicroStatusWarning else MicroStatusLive, CircleShape)
                                )
                                Text(
                                    text = heroRoleLabel,
                                    color = SteelAccent,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                )
                            }
                            Text(
                                text = when (selectedRoleView) {
                                    GateDashboardRoleView.OFFICE -> "Kolejka awizacji, slotów i raportów 100%"
                                    GateDashboardRoleView.WAREHOUSE -> "Obsługa ramp, przyjęć, załadunków i ADR"
                                    GateDashboardRoleView.COMBINED -> "KapiKluska Global — Eksport, Import, ADR i Alerty"
                                },
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        GateStatusBadge(
                            text = if (totalAlertsCount == 0) "Brak alertów" else "Alerty: $totalAlertsCount",
                            color = when {
                                totalAlertsCount == 0 -> SegmentEmerald
                                summary.urgentOpenCount > 0 || summary.overdueSlaCount > 0 || summary.cutOffAlertCount > 0 -> MicroStatusError
                                else -> MicroStatusWarning
                            },
                            isPulsing = false
                        )
                    }

                    // Dual-role / Manager / Admin quick view switcher
                    if (!isOfficeOnly && !isWarehouseOnly) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceInput)
                                .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            GateDashboardRoleView.entries.forEach { roleView ->
                                val isSel = selectedRoleView == roleView
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSel) SteelAccentSoft else Color.Transparent)
                                        .then(
                                            if (isSel) Modifier.border(1.5.dp, SteelAccent, RoundedCornerShape(8.dp))
                                            else Modifier
                                        )
                                        .clickable { selectedRoleView = roleView }
                                        .testTag("dashboard_role_view_${roleView.name.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = roleView.label,
                                        color = if (isSel) SteelAccent else TextSecondary,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Role-specific primary CTA buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (selectedRoleView == GateDashboardRoleView.OFFICE && canCreateDelivery) {
                            Button(
                                onClick = onQuickCreateDelivery,
                                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dashboard_office_create_delivery_btn")
                            ) {
                                Icon(Icons.Outlined.AddBox, contentDescription = null, tint = ButtonPrimaryText, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "NOWA AWIZACJA",
                                    color = ButtonPrimaryText,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                            }
                        } else {
                            OutlinedButton(
                                onClick = onOpenStockTable,
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = ButtonSecondaryBg),
                                border = BorderStroke(1.dp, ButtonSecondaryBorder),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dashboard_open_stock_btn")
                            ) {
                                Icon(Icons.Outlined.Inventory2, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "STANY MAGAZYNOWE",
                                    color = ButtonSecondaryText,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (selectedRoleView == GateDashboardRoleView.WAREHOUSE) {
                            Button(
                                onClick = onOpenDispatches,
                                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dashboard_warehouse_open_dispatches_btn")
                            ) {
                                Icon(Icons.Outlined.LocalShipping, contentDescription = null, tint = ButtonPrimaryText, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "ZAŁADUNKI / WYDANIA",
                                    color = ButtonPrimaryText,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Button(
                                onClick = onOpenSchedule,
                                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dashboard_open_schedule_btn")
                            ) {
                                Icon(Icons.Outlined.Schedule, contentDescription = null, tint = ButtonPrimaryText, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "HARMONOGRAM 8-20",
                                    color = ButtonPrimaryText,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Role-specific Priority Action Queue (BIURO / MAGAZYN / Przekazanie)
        item(key = "global_role_priority_queue") {
            when (selectedRoleView) {
                GateDashboardRoleView.OFFICE -> {
                    val firstUnreportedSeg = summary.unreportedExportAlerts.firstOrNull()?.deliveryId?.let { id ->
                        deliveries.firstOrNull { it.id == id }?.let(::deliveryWorkSegment)
                    } ?: GateWorkSegment.ARCHIVE
                    GateSectionCard(
                        title = "KOLEJKA BIURA (PRIORYTETY)",
                        subtitle = "Brakujące raporty 100%, sloty czasowe i duplikaty bookingów",
                        accent = SteelAccent
                    ) {
                        GlobalKpiGrid(
                            listOf(
                                GateDashboardMetric(
                                    "Do raportu 100%",
                                    summary.exportToReport,
                                    if (summary.exportToReport > 0) MicroStatusWarning else SegmentEmerald
                                ) { onOpenDeliveriesSegment(GateDeliveryModeFilter.EXPORT_CFS, firstUnreportedSeg) },
                                GateDashboardMetric(
                                    "Bez slotu / rampy",
                                    pendingMissingSlotCount,
                                    if (pendingMissingSlotCount > 0) MicroStatusWarning else SegmentViolet
                                ) { onOpenDeliveriesSegment(GateDeliveryModeFilter.ALL, GateWorkSegment.PENDING) },
                                GateDashboardMetric(
                                    "Duplikaty booking",
                                    summary.duplicateBookingAlerts.size,
                                    if (summary.duplicateBookingAlerts.size > 0) MicroStatusError else SteelAccent
                                ) {
                                    val dupId = summary.duplicateBookingAlerts.firstOrNull()?.deliveryIds?.firstOrNull()
                                    val dupDel = deliveries.firstOrNull { it.id == dupId }
                                    if (dupDel != null) onSelectDelivery(dupDel)
                                    else onOpenExportDeliveries()
                                },
                                GateDashboardMetric(
                                    "Czeka na magazyn",
                                    pendingDeliveries.size,
                                    SegmentAmber
                                ) { onOpenDeliveriesSegment(GateDeliveryModeFilter.ALL, GateWorkSegment.PENDING) }
                            )
                        )
                    }
                }
                GateDashboardRoleView.WAREHOUSE -> {
                    GateSectionCard(
                        title = "KOLEJKA MAGAZYNU (PRZYJĘCIA I WYDANIA)",
                        subtitle = "Dostawy od BIURA czekające na rampę, aktywne rozładunki i załadunki",
                        accent = SegmentEmerald
                    ) {
                        GlobalKpiGrid(
                            listOf(
                                GateDashboardMetric(
                                    "Nowe od BIURA",
                                    pendingDeliveries.size,
                                    if (pendingDeliveries.isNotEmpty()) MicroStatusWarning else SegmentEmerald
                                ) { onOpenDeliveriesSegment(GateDeliveryModeFilter.ALL, GateWorkSegment.PENDING) },
                                GateDashboardMetric(
                                    "Na rampie",
                                    receivedDeliveriesCount,
                                    SegmentEmerald
                                ) { onOpenDeliveriesSegment(GateDeliveryModeFilter.ALL, GateWorkSegment.RECEIVED) },
                                GateDashboardMetric(
                                    "Wydania otwarte",
                                    openDispatchesCount,
                                    SteelAccent
                                ) { onOpenDispatchesSegment(GateWorkSegment.PENDING) },
                                GateDashboardMetric(
                                    "Pojazdy na bramie",
                                    stats.activeTransports,
                                    if (stats.activeTransports > 0) SegmentAmber else TextSecondary,
                                    onOpenTransports
                                )
                            )
                        )
                    }
                }
                GateDashboardRoleView.COMBINED -> {
                    GateSectionCard(
                        title = "PRZEKAZANIE BIURO ↔ MAGAZYN",
                        subtitle = "BIURO tworzy dostawy • Jednolita rola MAGAZYN obsługuje przyjęcia i wydania",
                        accent = SteelAccent
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(SurfaceInput)
                                    .border(1.dp, BorderDark, RoundedCornerShape(11.dp))
                                    .clickable { onOpenDeliveriesSegment(GateDeliveryModeFilter.ALL, GateWorkSegment.PENDING) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("dashboard_handoff_office_to_warehouse"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.LocalShipping, contentDescription = null, tint = if (pendingDeliveries.isNotEmpty()) MicroStatusWarning else SteelAccent, modifier = Modifier.size(18.dp))
                                Column {
                                    Text("BIURO → MAGAZYN", color = SteelAccent, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("${pendingDeliveries.size} do przyjęcia", color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(SurfaceInput)
                                    .border(1.dp, BorderDark, RoundedCornerShape(11.dp))
                                    .clickable {
                                        val seg = summary.unreportedExportAlerts.firstOrNull()?.deliveryId?.let { id ->
                                            deliveries.firstOrNull { it.id == id }?.let(::deliveryWorkSegment)
                                        } ?: GateWorkSegment.ARCHIVE
                                        onOpenDeliveriesSegment(GateDeliveryModeFilter.EXPORT_CFS, seg)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("dashboard_handoff_warehouse_to_office"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = if (summary.exportToReport > 0) MicroStatusWarning else MicroStatusLive,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text("MAGAZYN → BIURO", color = SegmentEmerald, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("${summary.exportToReport} do raportu", color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Unified Logistics Packages view: Awizacja -> Transport -> Wydanie on one screen
        item(key = "global_unified_logistics_packages") {
            GateDashboardUnifiedPackagesSection(
                deliveries = deliveries,
                dispatches = dispatches,
                transports = transports,
                allUnits = allUnits,
                canModify = canCreateDelivery || canOperateWarehouse || isAdmin,
                onOpenDelivery = onSelectDelivery,
                onOpenTransport = onOpenTransport,
                onOpenDispatch = onOpenDispatch,
                onConfirmSuggestedLinks = onConfirmSuggestedLinks
            )
        }

        // 1. ZAŁADUNKI + EKSPORT cards modeled on gate.dta.com.pl Strona główna
        item(key = "global_loads_and_export") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GateSectionCard(
                    title = "ZAŁADUNKI (WYDANIA OUTBOUND)",
                    subtitle = "Bieżący status awizacji wydań i załadunków na rampach",
                    accent = SteelAccentHover,
                    headerAction = {
                        TextButton(
                            onClick = onOpenDispatches,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("OTWÓRZ", color = SteelAccentHover, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = SteelAccentHover, modifier = Modifier.size(14.dp))
                        }
                    }
                ) {
                    GlobalKpiGrid(
                        listOf(
                            GateDashboardMetric("Oczekujące", summary.loadingsPending, if (summary.loadingsPending > 0) MicroStatusWarning else TextSecondary) {
                                onOpenDispatchesSegment(GateWorkSegment.PENDING)
                            },
                            GateDashboardMetric("W trakcie", summary.loadingsInProgress, SteelAccent) {
                                onOpenDispatchesSegment(GateWorkSegment.RECEIVED)
                            },
                            GateDashboardMetric("Planowane", summary.loadingsPlanned, SegmentViolet) {
                                onOpenDispatchesSegment(GateWorkSegment.PENDING)
                            },
                            GateDashboardMetric("Zakończone", summary.loadingsCompleted, SegmentEmerald) {
                                onOpenDispatchesSegment(GateWorkSegment.ARCHIVE)
                            }
                        )
                    )
                }

                GateSectionCard(
                    title = "EKSPORT (KONSOLIDACJA CFS)",
                    subtitle = "Przesyłki eksportowe, formowanie palet i raportowanie 100% do administracji",
                    accent = SegmentEmerald,
                    headerAction = {
                        TextButton(
                            onClick = onOpenExportDeliveries,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("DOSTAWY EX", color = SegmentEmerald, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = SegmentEmerald, modifier = Modifier.size(14.dp))
                        }
                    }
                ) {
                    val firstUnreportedSeg = summary.unreportedExportAlerts.firstOrNull()?.deliveryId?.let { id ->
                        deliveries.firstOrNull { it.id == id }?.let(::deliveryWorkSegment)
                    } ?: GateWorkSegment.ARCHIVE
                    GlobalKpiGrid(
                        listOf(
                            GateDashboardMetric("Do przyjęcia", summary.exportToReceive, if (summary.exportToReceive > 0) SegmentAmber else TextSecondary) {
                                onOpenDeliveriesSegment(GateDeliveryModeFilter.EXPORT_CFS, GateWorkSegment.PENDING)
                            },
                            GateDashboardMetric(
                                "Do raportu",
                                summary.exportToReport,
                                if (summary.exportToReport > 0) SegmentCoral else SegmentEmerald
                            ) {
                                onOpenDeliveriesSegment(GateDeliveryModeFilter.EXPORT_CFS, firstUnreportedSeg)
                            },
                            GateDashboardMetric("Przyjęte dziś", summary.exportReceivedToday, SegmentEmerald) {
                                onOpenDeliveriesSegment(GateDeliveryModeFilter.EXPORT_CFS, GateWorkSegment.RECEIVED)
                            },
                            GateDashboardMetric("Na stanie", summary.exportInStock, SegmentViolet, onOpenStockTable)
                        )
                    )
                }
            }
        }

        // 2. ROZFORMOWANIA (Import Devanning) live progress card with SectorRingGauge
        item(key = "global_devanning") {
            val targetProgress = (summary.devanningPercent / 100f).coerceIn(0f, 1f)
            val animatedDevanning by animateFloatAsState(
                targetValue = targetProgress,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "dashboardDevanningProgress"
            )
            val devanningInteraction = remember { MutableInteractionSource() }
            val haptic = LocalHapticFeedback.current
            val devanningComplete = summary.devanningPercent >= 100 && summary.devanningTotalCount > 0
            val devanningAccent = if (devanningComplete) MicroStatusLive else SegmentViolet
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .tactilePressScale(devanningInteraction)
                    .uhdGlassSurface(RoundedCornerShape(15.dp), accentColor = devanningAccent)
                    .clickable(
                        interactionSource = devanningInteraction,
                        indication = androidx.compose.foundation.LocalIndication.current,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenImportDevanning()
                        }
                    )
                    .testTag("dashboard_devanning_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(devanningAccent.copy(alpha = 0.14f))
                                    .border(1.dp, devanningAccent.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Outlined.LocalShipping, contentDescription = null, tint = devanningAccent, modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text(
                                    text = "ROZFORMOWANIA (IMPORT DEVANNING)",
                                    color = devanningAccent,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "W trakcie: $devanningActiveCount • Zakończone i potwierdzone: ${summary.devanningCompletedCount}",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        SectorRingGauge(
                            progress = targetProgress,
                            accentColor = devanningAccent,
                            centerLabel = "${summary.devanningPercent}%",
                            size = 46.dp,
                            strokeWidth = 4.dp,
                            isComplete = devanningComplete
                        )
                    }
                    LinearProgressIndicator(
                        progress = { animatedDevanning },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        color = devanningAccent,
                        trackColor = SurfaceInput
                    )
                }
            }
        }

        // 3. OBSŁUGA ADR (Active Hazmat Shipments)
        item(key = "global_adr_section") {
            GateSectionCard(
                title = "OBSŁUGA ADR (${summary.adrDeliveries.size})",
                subtitle = "Aktywne przesyłki niebezpieczne (UN / Klasa / Grupa pakowania)",
                accent = if (summary.adrDeliveries.isEmpty()) SegmentEmerald else MicroStatusWarning
            ) {
                if (summary.adrDeliveries.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceInput)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = ChromeSilver, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Brak przesyłek z zadeklarowanym towarem ADR na magazynie.",
                            color = TextSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        summary.adrDeliveries.forEach { d ->
                            val adrInteraction = remember(d.id) { MutableInteractionSource() }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tactilePressScale(adrInteraction, pressedScale = 0.975f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SurfaceInput)
                                    .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                                    .clickable(
                                        interactionSource = adrInteraction,
                                        indication = LocalIndication.current,
                                        onClick = { onSelectDelivery(d) }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GlobalAdrDiamondBadge()
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = d.reference,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp
                                        )
                                        GateContainerZoneBadge(alleyLabel = d.alley)
                                    }
                                    Text(
                                        text = d.formatAdrBadge(),
                                        color = MicroStatusWarning,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val sub = listOfNotNull(
                                        d.principal.takeIf { it.isNotBlank() } ?: d.supplier.takeIf { it.isNotBlank() },
                                        d.bookingRef.takeIf { it.isNotBlank() }?.let { "Booking: $it" }
                                    ).joinToString(" • ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            color = TextSecondary,
                                            fontSize = 10.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Outlined.ChevronRight,
                                    contentDescription = "Otwórz dostawę ADR",
                                    tint = MicroStatusWarning,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. INFORMACJE I ALERTY (OUT neutral tile + EX duplicate bookings + EX unreported completed exports)
        item(key = "global_alerts_section") {
            GateSectionCard(
                title = "INFORMACJE I ALERTY",
                subtitle = "Automatyczna kontrola awizacji wydań (OUT), duplikatów bookingów i raportów (EX)",
                accent = if (totalAlertsCount > 0) SegmentCoral else SteelAccent
            ) {
                GlobalAlertBannerTile(
                    codeBadge = "OUT",
                    badgeBg = SteelAccent,
                    containerBg = SurfaceInput,
                    borderColor = BorderDark,
                    title = "Nie wykryto uwag do działu awizacji wydań.",
                    body = "Pozostało ${summary.remainingAdvisedDispatches} awizowanych wydań do obsługi.",
                    onClick = onOpenDispatches
                )

                // EX Warning Tile: Duplicate Export Bookings
                if (summary.duplicateBookingAlerts.isNotEmpty()) {
                    val lines = summary.duplicateBookingAlerts.joinToString("\n") { dup ->
                        "• ${dup.bookingRef} (Wystąpienia: ${dup.occurrences}) - ${dup.principalOrSupplier}"
                    }
                    val firstDupId = summary.duplicateBookingAlerts.first().deliveryIds.firstOrNull()
                    val firstDupDelivery = deliveries.firstOrNull { it.id == firstDupId }
                    GlobalAlertBannerTile(
                        codeBadge = "EX",
                        badgeBg = MicroStatusWarning,
                        containerBg = SurfaceInput,
                        borderColor = BorderDark,
                        title = "Wykryto duplikaty bookingów przesyłek eksportowych",
                        body = lines,
                        onClick = {
                            if (firstDupDelivery != null) onSelectDelivery(firstDupDelivery)
                            else onOpenExportDeliveries()
                        }
                    )
                }

                // EX Warning Tiles: Completed formation without client/admin report
                summary.unreportedExportAlerts.forEach { alert ->
                    val matchingDelivery = deliveries.firstOrNull { it.id == alert.deliveryId }
                    GlobalAlertBannerTile(
                        codeBadge = "EX",
                        badgeBg = MicroStatusWarning,
                        containerBg = SurfaceInput,
                        borderColor = BorderDark,
                        title = "${alert.completedDateLabel} Booking:${alert.bookingRef} - ${alert.principalOrSupplier}",
                        body = "Formowanie zakończono o ${alert.completedTimeLabel}. Lecz nie wysłano raportu do klienta — kliknij, aby otworzyć i wysłać raport 100%.",
                        onClick = {
                            if (matchingDelivery != null) onSelectDelivery(matchingDelivery)
                            else onOpenExportDeliveries()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun GlobalKpiTile(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val animatedCount by animateIntAsState(
        targetValue = count,
        animationSpec = tween(durationMillis = 300),
        label = "globalKpi_$label"
    )
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .tactilePressScale(interactionSource, pressedScale = 0.955f)
            .uhdGlassSurface(RoundedCornerShape(12.dp), accentColor = accent)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(horizontal = 8.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent.copy(alpha = 0.85f))
        )
        Text(
            text = animatedCount.toString(),
            color = accent,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun GlobalAdrDiamondBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(34.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .rotate(45f)
                .background(AdrAmber, RoundedCornerShape(3.dp))
                .border(1.dp, com.example.ui.theme.SteelOnAccent, RoundedCornerShape(3.dp))
        )
        Text(
            text = "ADR",
            color = com.example.ui.theme.SteelOnAccent,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun GlobalAlertBannerTile(
    codeBadge: String,
    badgeBg: Color,
    containerBg: Color,
    borderColor: Color,
    title: String,
    body: String,
    onClick: () -> Unit
) {
    val bannerInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tactilePressScale(bannerInteraction, pressedScale = 0.975f)
            .clip(RoundedCornerShape(12.dp))
            .background(containerBg)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = bannerInteraction,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(11.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 42.dp, minHeight = 36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(badgeBg)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = codeBadge,
                color = OnNeonInk,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Black,
                fontSize = 11.sp
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp
            )
            Text(
                text = body,
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
        Icon(
            imageVector = if (codeBadge == "EX") Icons.Outlined.Warning else Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = badgeBg,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun GateHomeModuleLauncherGrid(
    stats: GateStats,
    onSelectTab: (GateTab) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val tabs = GateTab.entries
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .uhdGlassSurface(RoundedCornerShape(16.dp), accentColor = SteelAccent)
            .padding(12.dp)
    ) {
        val columns = GateLayoutBreakpoints.navigationColumnCount(maxWidth.value)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(SteelAccent)
                    )
                    Text(
                        text = "MODUŁY KAPIKLUSKA GLOBAL",
                        color = SteelAccent,
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.7.sp
                    )
                }
                Text(
                    text = "WYBIERZ SEKCJĘ",
                    color = TextMuted,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            tabs.chunked(columns).forEach { rowTabs ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowTabs.forEach { tab ->
                        val isCurrent = tab == GateTab.DASHBOARD
                        val tabAccent = gateTabAccent(tab)
                        val code = String.format(java.util.Locale.US, "%02d", tab.ordinal + 1)
                        val countInt: Int = when (tab) {
                            GateTab.DASHBOARD -> 0
                            GateTab.DELIVERIES -> stats.openDeliveries
                            GateTab.DISPATCHES -> stats.openDispatches
                            GateTab.REGISTRY -> stats.stagingUnits
                            GateTab.TRANSPORT -> stats.activeTransports
                            GateTab.TEAM_AND_LOG -> stats.agingAlertUnits + stats.blockedUnits
                        }
                        val countBadge: String? = countInt.takeIf { it > 0 }?.toString()
                        val tabIcon = when (tab) {
                            GateTab.DASHBOARD -> Icons.Outlined.Dashboard
                            GateTab.DELIVERIES -> Icons.Outlined.MoveToInbox
                            GateTab.DISPATCHES -> Icons.Outlined.Outbox
                            GateTab.REGISTRY -> Icons.Outlined.ViewModule
                            GateTab.TRANSPORT -> Icons.Outlined.LocalShipping
                            GateTab.TEAM_AND_LOG -> Icons.Outlined.AdminPanelSettings
                        }
                        val tileSubtitle = when (tab) {
                            GateTab.DASHBOARD -> "Alerty i KPI"
                            GateTab.DELIVERIES -> "Przyjęcia CFS"
                            GateTab.DISPATCHES -> "Załadunek i wyjazd"
                            GateTab.REGISTRY -> "Palety i lokacje"
                            GateTab.TRANSPORT -> "Pojazdy i rampy"
                            GateTab.TEAM_AND_LOG -> "Role i dziennik"
                        }
                        val tileShape = RoundedCornerShape(13.dp)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 86.dp)
                                .uhdGlassSurface(
                                    shape = tileShape,
                                    accentColor = tabAccent,
                                    highlighted = isCurrent
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectTab(tab)
                                }
                                .padding(horizontal = 11.dp, vertical = 10.dp)
                                .testTag("gate_tab_${tab.name.lowercase()}"),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(tabAccent.copy(alpha = 0.14f))
                                            .border(1.dp, tabAccent.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = tabIcon,
                                            contentDescription = null,
                                            tint = tabAccent,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    Text(
                                        text = code,
                                        color = tabAccent.copy(alpha = 0.85f),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (countBadge != null) {
                                    val badgeColor = if (tab == GateTab.TEAM_AND_LOG) SteelDanger else tabAccent
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(badgeColor.copy(alpha = 0.16f))
                                            .border(
                                                1.dp,
                                                badgeColor.copy(alpha = 0.45f),
                                                RoundedCornerShape(8.dp)
                                            )
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = countBadge,
                                            color = badgeColor,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = tab.title,
                                    color = SteelTextPrimary,
                                    fontFamily = PlusJakartaSansFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = tileSubtitle,
                                    color = SteelTextMuted,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    repeat(columns - rowTabs.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun GatePulpitKpiStrip(
    stats: GateStats,
    alertsCount: Int
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .uhdGlassSurface(RoundedCornerShape(12.dp), accentColor = BorderLight)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("gate_pulpit_kpi_strip")
    ) {
        val columns = GateLayoutBreakpoints.headerMetricColumnCount(maxWidth.value)
        val metrics = listOf(
            Triple("PRZES.", stats.openDeliveries, SegmentEmerald),
            Triple("NA STANIE", stats.stagingUnits, SegmentViolet),
            Triple("TRANSPORTY", stats.activeTransports, SegmentAmber),
            Triple("ALERTY", alertsCount, if (alertsCount > 0) MicroStatusWarning else TextMuted),
            Triple("ZABLOK.", stats.blockedUnits, if (stats.blockedUnits > 0) MicroStatusError else TextMuted),
            Triple("ZAŁAD.", stats.openDispatches, SteelAccent)
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            metrics.chunked(columns).forEach { rowMetrics ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    rowMetrics.forEach { (label, value, color) ->
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            GateStatChip(label, value, color)
                        }
                    }
                    repeat(columns - rowMetrics.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun GatePulpitCloudConnectBanner(
    requiresGoogleConnectForSync: Boolean,
    isConnectingCloud: Boolean,
    isDualAppProfile: Boolean,
    onConnectGoogle: () -> Unit,
    onConnectBrowserGoogle: () -> Unit,
    onOpenDualAppGoogleSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceDark)
            .border(1.dp, BorderLight, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.CloudOff,
                contentDescription = null,
                tint = MicroStatusWarning,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (requiresGoogleConnectForSync) {
                        "WYMAGANE KONTO GOOGLE DO SYNCHRONIZACJI"
                    } else {
                        "TRYB LOKALNY — BRAK SYNCHRONIZACJI LIVE"
                    },
                    color = MicroStatusWarning,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = if (requiresGoogleConnectForSync) {
                        "Sesja w tym profilu nie ma uprawnień do chmury (klon Dual App lub wygasły token). Połącz konto Google, aby wznowić LIVE."
                    } else {
                        "Połącz konto Google (lub przez przeglądarkę na klonie Dual App), aby włączyć chmurę LIVE."
                    },
                    color = TextSecondary,
                    fontSize = 10.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                enabled = !isConnectingCloud,
                onClick = onConnectGoogle,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("gate_banner_connect_google")
            ) {
                Text(
                    text = if (isConnectingCloud) "..." else "POŁĄCZ GOOGLE",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.5.sp,
                    maxLines = 1
                )
            }
            OutlinedButton(
                enabled = !isConnectingCloud,
                onClick = onConnectBrowserGoogle,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceDarkElevated),
                border = BorderStroke(1.dp, BorderLight),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("gate_banner_connect_google_browser")
            ) {
                Text(
                    text = if (isConnectingCloud) "..." else "PRZEGLĄDARKA (KLON)",
                    color = SteelAccent,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
        }
        if (isDualAppProfile) {
            OutlinedButton(
                enabled = !isConnectingCloud,
                onClick = onOpenDualAppGoogleSettings,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceDarkElevated),
                border = BorderStroke(1.dp, BorderLight),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("gate_banner_add_google_account")
            ) {
                Text(
                    text = "DODAJ KONTO GOOGLE W KLONIE (DUAL APP)",
                    color = ChromeSilver,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
        }
    }
}

private enum class UnifiedPkgFilter(val label: String) {
    ALL("WSZYSTKIE"),
    TO_LINK("DO POŁĄCZ."),
    ACTIVE("W TOKU"),
    DONE("GOTOWE")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GateDashboardUnifiedPackagesSection(
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    transports: List<GateTransportVisit>,
    allUnits: List<GateUnit>,
    canModify: Boolean,
    onOpenDelivery: (GateDelivery) -> Unit,
    onOpenTransport: (GateTransportVisit) -> Unit,
    onOpenDispatch: (GateDispatch) -> Unit,
    onConfirmSuggestedLinks: (GateTransportVisit, GateDelivery?, GateDispatch?) -> Unit
) {
    var filter by remember { mutableStateOf(UnifiedPkgFilter.ALL) }
    var search by remember { mutableStateOf("") }
    var showAll by remember { mutableStateOf(false) }

    val packages = remember(deliveries, dispatches, transports, allUnits) {
        val index = GatePackageIndex(deliveries, allUnits, dispatches, transports)
        val result = mutableListOf<GateLogisticsPackage>()
        val coveredTransportIds = mutableSetOf<String>()
        val coveredDispatchIds = mutableSetOf<String>()

        deliveries.sortedByDescending { it.updatedAt }.forEach { del ->
            val pkg = index.packageForDelivery(del)
            result.add(pkg)
            pkg.transport?.let { coveredTransportIds.add(it.id) }
            pkg.linkedDispatches.forEach { coveredDispatchIds.add(it.id) }
        }
        transports.filter { it.id !in coveredTransportIds }.sortedByDescending { it.checkInTime }.forEach { tr ->
            val pkg = index.packageForTransport(tr)
            result.add(pkg)
            coveredTransportIds.add(tr.id)
            pkg.linkedDispatches.forEach { coveredDispatchIds.add(it.id) }
        }
        dispatches.filter { it.id !in coveredDispatchIds }.sortedByDescending { it.updatedAt }.forEach { disp ->
            result.add(index.packageForDispatch(disp))
        }
        result
    }

    fun needsLink(pkg: GateLogisticsPackage): Boolean =
        pkg.isDeliverySuggestedOnly || pkg.isDispatchSuggestedOnly ||
            (pkg.primaryDelivery != null && pkg.transport == null) ||
            (pkg.primaryDelivery != null && pkg.dispatch == null)

    fun isActive(pkg: GateLogisticsPackage): Boolean =
        (pkg.primaryDelivery != null && pkg.primaryDelivery.closedAt == null) ||
            (pkg.dispatch != null && pkg.dispatch.completedAt == null) ||
            (pkg.transport != null && pkg.transport.status != GateTransportStatus.CHECKED_OUT)

    fun isDone(pkg: GateLogisticsPackage): Boolean = !isActive(pkg)

    val filtered = remember(packages, filter, search) {
        val q = search.trim().lowercase()
        packages.filter { pkg ->
            val matchesFilter = when (filter) {
                UnifiedPkgFilter.ALL -> true
                UnifiedPkgFilter.TO_LINK -> needsLink(pkg)
                UnifiedPkgFilter.ACTIVE -> isActive(pkg)
                UnifiedPkgFilter.DONE -> isDone(pkg)
            }
            val matchesSearch = q.isEmpty() ||
                pkg.effectiveReference.orEmpty().lowercase().contains(q) ||
                pkg.effectivePlate.orEmpty().lowercase().contains(q) ||
                pkg.effectiveCarrier.orEmpty().lowercase().contains(q) ||
                pkg.effectiveRamp.orEmpty().lowercase().contains(q)
            matchesFilter && matchesSearch
        }
    }
    val toLinkCount = remember(packages) { packages.count(::needsLink) }
    val activeCount = remember(packages) { packages.count(::isActive) }
    val doneCount = remember(packages) { packages.count(::isDone) }
    val displayed = if (showAll) filtered else filtered.take(5)

    GateSectionCard(
        title = "PAKIETY LOGISTYCZNE",
        subtitle = "Jeden widok łączący Awizację, Transport i Wydanie (${filtered.size} poz.)",
        accent = SegmentAmber,
        headerAction = {
            if (toLinkCount > 0) {
                GateStatusBadge(
                    text = "DO POŁĄCZ.: $toLinkCount",
                    color = MicroStatusWarning
                )
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Szukaj ref., tablicy, przewoźnika, rampy...", color = TextMuted, fontSize = 11.5.sp) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = ChromeSilver,
                        modifier = Modifier.size(16.dp)
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SurfaceInput,
                    unfocusedContainerColor = SurfaceInput,
                    focusedBorderColor = SteelAccent,
                    unfocusedBorderColor = BorderDark,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = SteelAccent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_unified_pkg_search")
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                UnifiedPkgFilter.entries.forEach { f ->
                    val count = when (f) {
                        UnifiedPkgFilter.ALL -> packages.size
                        UnifiedPkgFilter.TO_LINK -> toLinkCount
                        UnifiedPkgFilter.ACTIVE -> activeCount
                        UnifiedPkgFilter.DONE -> doneCount
                    }
                    val chipAccent = when (f) {
                        UnifiedPkgFilter.ALL -> SteelAccent
                        UnifiedPkgFilter.TO_LINK -> SegmentAmber
                        UnifiedPkgFilter.ACTIVE -> SegmentEmerald
                        UnifiedPkgFilter.DONE -> SegmentViolet
                    }
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = SurfaceInput,
                            labelColor = TextSecondary,
                            selectedContainerColor = chipAccent.copy(alpha = 0.16f),
                            selectedLabelColor = chipAccent
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = filter == f,
                            borderColor = BorderDark,
                            selectedBorderColor = chipAccent
                        ),
                        label = {
                            Text(
                                text = "${f.label} ($count)",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_unified_pkg_filter_${f.name.lowercase()}")
                    )
                }
            }

            if (displayed.isEmpty()) {
                Text(
                    text = "Brak pakietów logistycznych dla wybranego filtra.",
                    color = TextMuted,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                displayed.forEach { pkg ->
                    val focus = when {
                        pkg.primaryDelivery != null -> GateLogisticsCurrentFocus.DELIVERY
                        pkg.transport != null -> GateLogisticsCurrentFocus.TRANSPORT
                        else -> GateLogisticsCurrentFocus.DISPATCH
                    }
                    GateLogisticsPackageCard(
                        pkg = pkg,
                        currentFocus = focus,
                        canModify = canModify,
                        onOpenDelivery = onOpenDelivery,
                        onOpenTransport = onOpenTransport,
                        onOpenDispatch = onOpenDispatch,
                        onConfirmSuggestedLinks = onConfirmSuggestedLinks
                    )
                }
                if (filtered.size > 5) {
                    TextButton(
                        onClick = { showAll = !showAll },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("dashboard_unified_pkg_toggle_all")
                    ) {
                        Text(
                            text = if (showAll) "POKAŻ MNIEJ" else "POKAŻ WSZYSTKIE (${filtered.size})",
                            color = SteelAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

