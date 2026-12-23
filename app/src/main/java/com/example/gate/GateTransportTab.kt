package com.example.gate

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Warehouse
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun GateTransportTab(
    transports: List<GateTransportVisit>,
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    allUnits: List<GateUnit> = emptyList(),
    workSegment: GateWorkSegment = GateWorkSegment.PENDING,
    onWorkSegmentChange: (GateWorkSegment) -> Unit = {},
    focusedTransportId: String? = null,
    onClearFocusedTransport: () -> Unit = {},
    prefillCheckIn: GateTransportPrefill? = null,
    onPrefillCheckInConsumed: () -> Unit = {},
    canReceive: Boolean,
    canDeleteTransport: Boolean = false,
    busy: Boolean,
    onCheckInTransport: (
        licensePlate: String,
        carrier: String,
        referenceNumber: String,
        deliveryId: String?,
        dispatchId: String?,
        notes: String
    ) -> Unit,
    onAssignTransportToRamp: (transportId: String, ramp: String, deliveryId: String?) -> Unit,
    onLinkTransportEntities: (transportId: String, deliveryId: String?, dispatchId: String?) -> Unit = { _, _, _ -> },
    onBlockTransport: (transportId: String, reason: String) -> Unit,
    onCheckOutTransport: (transportId: String) -> Unit,
    onDeleteTransport: (GateTransportVisit) -> Unit = {},
    onOpenLinkedDelivery: (GateDelivery) -> Unit = {},
    onOpenLinkedDispatch: (GateDispatch) -> Unit = {},
    onMessage: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showCheckInDialog by remember { mutableStateOf(false) }
    var activePrefillCheckIn by remember { mutableStateOf<GateTransportPrefill?>(null) }
    var showForecast by remember { mutableStateOf(false) }
    var forecastDayOffset by remember { mutableIntStateOf(0) }
    var rampAssignTarget by remember { mutableStateOf<GateTransportVisit?>(null) }
    var linkTarget by remember { mutableStateOf<GateTransportVisit?>(null) }
    var blockTarget by remember { mutableStateOf<GateTransportVisit?>(null) }
    var deleteTarget by remember { mutableStateOf<GateTransportVisit?>(null) }

    LaunchedEffect(prefillCheckIn) {
        if (prefillCheckIn != null) {
            activePrefillCheckIn = prefillCheckIn
            showCheckInDialog = true
            onPrefillCheckInConsumed()
        }
    }

    val nowMillis = rememberGateMinuteTickerMillis()
    val forecastSlots = remember(deliveries, dispatches, forecastDayOffset, nowMillis) {
        computeForecastSlots(forecastDayOffset, deliveries, dispatches, nowMillis)
    }
    val nearestFreeSlot = remember(deliveries, dispatches, nowMillis) {
        findNearestFreeSlot(deliveries, dispatches, nowMillis)
    }

    val pendingAll = remember(transports) {
        transports.filter { transportWorkSegment(it) == GateWorkSegment.PENDING }
            .sortedWith(compareBy<GateTransportVisit>({ it.status != GateTransportStatus.BLOCKED }, { -it.checkInTime }))
    }
    val atRampAll = remember(transports) {
        transports.filter { transportWorkSegment(it) == GateWorkSegment.RECEIVED }
    }
    val archivedAll = remember(transports) {
        transports.filter { transportWorkSegment(it) == GateWorkSegment.ARCHIVE }
    }

    val visibleTransports = remember(workSegment, pendingAll, atRampAll, archivedAll, searchQuery, focusedTransportId) {
        val base = when (workSegment) {
            GateWorkSegment.PENDING -> pendingAll
            GateWorkSegment.RECEIVED -> atRampAll
            GateWorkSegment.ARCHIVE -> archivedAll
        }
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        val filtered = if (q.isBlank()) base else {
            base.filter { t ->
                t.licensePlate.lowercase(Locale.getDefault()).contains(q) ||
                    t.carrier.lowercase(Locale.getDefault()).contains(q) ||
                    t.referenceNumber.lowercase(Locale.getDefault()).contains(q) ||
                    t.notes.lowercase(Locale.getDefault()).contains(q)
            }
        }
        if (focusedTransportId.isNullOrBlank()) filtered
        else filtered.sortedByDescending { it.id == focusedTransportId }
    }

    val packageIndex = remember(deliveries, allUnits, dispatches, transports) {
        GatePackageIndex(deliveries, allUnits, dispatches, transports)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Unified Segmented Sub-Menu
        item(key = "gate_transport_submenu") {
            GateSegmentedStatusSubMenu(
                selectedSegment = workSegment,
                pendingLabel = "OCZEKUJĄCE",
                pendingCount = pendingAll.size,
                receivedLabel = "PRZYJĘTE",
                receivedCount = atRampAll.size,
                archiveCount = archivedAll.size,
                receivedAccent = MicroStatusLive,
                testTagPrefix = "gate_transport_seg",
                onSelectSegment = onWorkSegmentChange,
                primaryActionLabel = if (canReceive) "POJAZD NA BRAMĘ" else null,
                primaryActionAccent = ButtonPrimaryBg,
                primaryActionEnabled = !busy,
                primaryActionTestTag = "gate_check_in_transport_btn",
                onPrimaryAction = {
                    activePrefillCheckIn = null
                    showCheckInDialog = true
                },
                secondaryActionLabel = if (showForecast) "UKRYJ FORECAST" else "FORECAST RAMP",
                secondaryActionSelected = showForecast,
                secondaryActionAccent = SegmentAmber,
                secondaryActionTestTag = "gate_toggle_forecast_btn",
                onSecondaryAction = { showForecast = !showForecast }
            ) {
                GateTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = "Szukaj tablicy rejestracyjnej, przewoźnika, CMR lub nr awizacji",
                    clearable = true,
                    testTagName = "gate_transport_search_input"
                )
            }
        }

        // 2. Collapsible Forecast & Nearest Slot Banner
        if (showForecast || nearestFreeSlot != null) {
            item(key = "gate_forecast_card") {
                if (showForecast) {
                    GateSectionCard(
                        title = "FORECAST — OBŁOŻENIE RAMP I SZCZYTY",
                        subtitle = "Kliknij wolną lub zajętą rampę, aby podejrzeć szczegóły okna czasowego.",
                        accent = ChromeSilver
                    ) {
                        if (nearestFreeSlot != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(SurfaceCardHighlight)
                                    .border(1.dp, BorderLight, RoundedCornerShape(9.dp))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MicroStatusLive, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Najbliższy wolny slot: ${nearestFreeSlot.ramp} • ${formatSlotRange(nearestFreeSlot.startTime, nearestFreeSlot.endTime)}",
                                    color = SegmentEmerald,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateChoiceButton("DZIŚ", forecastDayOffset == 0, Modifier.weight(1f), ButtonPrimaryBg) {
                                forecastDayOffset = 0
                            }
                            GateChoiceButton("JUTRO", forecastDayOffset == 1, Modifier.weight(1f), SegmentViolet) {
                                forecastDayOffset = 1
                            }
                        }

                        val groupedByWindow = remember(forecastSlots) {
                            forecastSlots.groupBy { it.windowLabel }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            groupedByWindow.forEach { (windowLabel, slots) ->
                                val isPeak = slots.firstOrNull()?.isPeakHour == true
                                val busyCount = slots.count { !it.isFree }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(SurfaceInput)
                                        .border(
                                            1.dp,
                                            if (isPeak) MicroStatusWarning.copy(alpha = 0.6f) else BorderDark,
                                            RoundedCornerShape(9.dp)
                                        )
                                        .padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = windowLabel,
                                            color = TextPrimary,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            if (isPeak) GateStatusBadge("GODZINA SZCZYTU", MicroStatusWarning)
                                            Text(
                                                text = "Zajęte: $busyCount/${GATE_STANDARD_RAMPS.size}",
                                                color = if (busyCount > 0) SegmentAmber else TextMuted,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                        val columns = GateLayoutBreakpoints.transportGridColumnCount(maxWidth.value)
                                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            slots.chunked(columns).forEach { rowSlots ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    rowSlots.forEach { slot ->
                                                        val bg = if (slot.isFree) SurfaceDarkElevated else if (slot.isDelivery) SurfaceCardHighlight else SurfaceInput
                                                        val border = if (slot.isFree) BorderDark else BorderActive
                                                        val fg = if (slot.isFree) MicroStatusLive else if (slot.isDelivery) MicroStatusWarning else TextPrimary
                                                        Column(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .heightIn(min = 48.dp)
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(bg)
                                                                .border(1.dp, border, RoundedCornerShape(8.dp))
                                                                .clickable {
                                                                    val info = if (slot.isFree) {
                                                                        "Rampa ${slot.ramp} wolna w oknie $windowLabel"
                                                                    } else {
                                                                        "Rampa ${slot.ramp} ($windowLabel): ${slot.occupiedByRef} (${slot.plannedUnits} jedn.)"
                                                                    }
                                                                    onMessage(info)
                                                                }
                                                                .padding(horizontal = 8.dp, vertical = 7.dp),
                                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                                        ) {
                                                            Text(
                                                                text = slot.ramp,
                                                                color = fg,
                                                                fontFamily = JetBrainsMonoFontFamily,
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.ExtraBold
                                                            )
                                                            Text(
                                                                text = if (slot.isFree) "WOLNA" else slot.occupiedByRef?.takeIf { it.isNotBlank() } ?: "ZAJĘTA",
                                                                color = fg,
                                                                fontSize = 9.5.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                    repeat(columns - rowSlots.size) {
                                                        Spacer(Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (nearestFreeSlot != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(SurfaceDark)
                            .border(1.dp, BorderDark, RoundedCornerShape(11.dp))
                            .clickable { showForecast = true }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MicroStatusLive, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Najbliższa wolna rampa: ${nearestFreeSlot.ramp} • ${formatSlotRange(nearestFreeSlot.startTime, nearestFreeSlot.endTime)}",
                            color = TextSecondary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text("FORECAST", color = SegmentAmber, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }

        // 3. Segmented Transport Visits List
        if (visibleTransports.isEmpty()) {
            item(key = "gate_transport_empty") {
                GateStatusAccentCard(
                    accent = when (workSegment) {
                        GateWorkSegment.PENDING -> MicroStatusWarning
                        GateWorkSegment.RECEIVED -> MicroStatusLive
                        GateWorkSegment.ARCHIVE -> TextSecondary
                    },
                    isArchiveMuted = workSegment == GateWorkSegment.ARCHIVE
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.LocalShipping, contentDescription = null, tint = TextMuted, modifier = Modifier.size(30.dp))
                        Text(
                            text = when (workSegment) {
                                GateWorkSegment.PENDING -> "Brak pojazdów oczekujących na bramie"
                                GateWorkSegment.RECEIVED -> "Brak pojazdów przyjętych na rampach"
                                GateWorkSegment.ARCHIVE -> "Brak zrealizowanych wyjazdów w archiwum"
                            },
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = when {
                                searchQuery.isNotBlank() -> "Wyczyść wyszukiwanie, aby zobaczyć pozostałe pojazdy."
                                workSegment == GateWorkSegment.PENDING && canReceive -> "Zarejestruj nowy pojazd na bramie i przypisz rampę lub awizację."
                                workSegment == GateWorkSegment.RECEIVED -> "Skieruj oczekujący pojazd na rampę z zakładki OCZEKUJĄCE."
                                else -> "Pojazdy po potwierdzeniu wyjazdu automatycznie trafiają do archiwum."
                            },
                            color = TextMuted,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                        if (searchQuery.isNotBlank()) {
                            GateQuickActionButton(label = "WYCZYŚĆ WYSZUKIWANIE", accent = SteelAccent, onClick = { searchQuery = "" })
                        } else if (workSegment == GateWorkSegment.PENDING && canReceive) {
                            GateQuickActionButton(
                                label = "+ POJAZD NA BRAMĘ",
                                accent = TextPrimary,
                                filled = false,
                                onClick = {
                                    activePrefillCheckIn = null
                                    showCheckInDialog = true
                                }
                            )
                        }
                    }
                }
            }
        } else {
            items(
                items = visibleTransports,
                key = { it.id },
                contentType = { "transport_card" }
            ) { visit ->
                GateTransportSegmentCard(
                    visit = visit,
                    resolvedPackage = packageIndex.packageForTransport(visit),
                    isFocused = visit.id == focusedTransportId,
                    canReceive = canReceive,
                    canDelete = canDeleteTransport,
                    busy = busy,
                    nowMillis = nowMillis,
                    onFocusConsumed = onClearFocusedTransport,
                    onAssignRamp = {
                        onClearFocusedTransport()
                        rampAssignTarget = visit
                    },
                    onLinkEntities = {
                        onClearFocusedTransport()
                        linkTarget = visit
                    },
                    onConfirmSuggestedLink = { del, disp ->
                        onClearFocusedTransport()
                        onLinkTransportEntities(visit.id, del?.id ?: visit.deliveryId, disp?.id ?: visit.dispatchId)
                    },
                    onBlock = {
                        onClearFocusedTransport()
                        blockTarget = visit
                    },
                    onCheckOut = {
                        onClearFocusedTransport()
                        onCheckOutTransport(visit.id)
                    },
                    onDelete = { deleteTarget = visit },
                    onOpenLinkedDelivery = {
                        onClearFocusedTransport()
                        onOpenLinkedDelivery(it)
                    },
                    onOpenLinkedDispatch = {
                        onClearFocusedTransport()
                        onOpenLinkedDispatch(it)
                    }
                )
            }
        }
    }

    if (showCheckInDialog) {
        GateCheckInTransportDialog(
            deliveries = deliveries.filter { it.closedAt == null },
            dispatches = dispatches.filter { it.completedAt == null },
            prefill = activePrefillCheckIn,
            onDismiss = {
                showCheckInDialog = false
                activePrefillCheckIn = null
            },
            onConfirm = { plate, carrier, refNum, delId, dispId, notes ->
                showCheckInDialog = false
                activePrefillCheckIn = null
                onCheckInTransport(plate, carrier, refNum, delId, dispId, notes)
            }
        )
    }

    rampAssignTarget?.let { target ->
        GateAssignTransportRampDialog(
            visit = target,
            deliveries = deliveries.filter { it.closedAt == null },
            dispatches = dispatches.filter { it.completedAt == null },
            onDismiss = { rampAssignTarget = null },
            onConfirm = { ramp, deliveryId ->
                rampAssignTarget = null
                onAssignTransportToRamp(target.id, ramp, deliveryId)
            }
        )
    }

    linkTarget?.let { target ->
        GateLinkTransportDialog(
            visit = target,
            deliveries = deliveries.filter { it.closedAt == null },
            dispatches = dispatches.filter { it.completedAt == null },
            onDismiss = { linkTarget = null },
            onConfirm = { deliveryId, dispatchId ->
                linkTarget = null
                onLinkTransportEntities(target.id, deliveryId, dispatchId)
            }
        )
    }

    blockTarget?.let { target ->
        GateBlockTransportDialog(
            visit = target,
            onDismiss = { blockTarget = null },
            onConfirm = { reason ->
                blockTarget = null
                onBlockTransport(target.id, reason)
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp),
            title = {
                Text(
                    text = "USUNĄĆ TRANSPORT ${target.licensePlate}?",
                    color = MicroStatusError,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            },
            text = {
                Text(
                    text = "Wizyta pojazdu ${target.licensePlate} (${target.carrier.ifBlank { "brak przewoźnika" }}) zostanie trwale usunięta z rejestru oraz chmury.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteTarget = null
                        onDeleteTransport(target)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MicroStatusError.copy(alpha = 0.2f),
                        contentColor = MicroStatusError
                    ),
                    border = BorderStroke(1.dp, MicroStatusError),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("gate_confirm_delete_transport_button")
                ) {
                    Text("USUŃ TRANSPORT", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deleteTarget = null },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GateTransportSegmentCard(
    visit: GateTransportVisit,
    resolvedPackage: GateLogisticsPackage,
    isFocused: Boolean = false,
    canReceive: Boolean,
    canDelete: Boolean = false,
    busy: Boolean,
    nowMillis: Long,
    onFocusConsumed: () -> Unit = {},
    onAssignRamp: () -> Unit,
    onLinkEntities: () -> Unit,
    onConfirmSuggestedLink: (GateDelivery?, GateDispatch?) -> Unit = { _, _ -> },
    onBlock: () -> Unit,
    onCheckOut: () -> Unit,
    onDelete: () -> Unit = {},
    onOpenLinkedDelivery: (GateDelivery) -> Unit,
    onOpenLinkedDispatch: (GateDispatch) -> Unit
) {
    val pkg = resolvedPackage
    val delivery = pkg.primaryDelivery
    val dispatch = pkg.dispatch
    val extractedRamp = pkg.effectiveRamp
    val dwellMin = (((visit.checkOutTime ?: nowMillis) - visit.checkInTime).coerceAtLeast(0L)) / 60_000L
    val dwellText = if (dwellMin >= 60) "${dwellMin / 60}h ${dwellMin % 60}m" else "$dwellMin min"

    val statusColor = when (visit.status) {
        GateTransportStatus.CHECKED_IN -> MicroStatusWarning
        GateTransportStatus.AT_RAMP -> MicroStatusLive
        GateTransportStatus.CHECKED_OUT -> TextSecondary
        GateTransportStatus.BLOCKED -> MicroStatusError
    }

    val statusLabel = when (visit.status) {
        GateTransportStatus.CHECKED_IN -> "NA BRAMIE"
        GateTransportStatus.AT_RAMP -> "NA RAMPIE"
        GateTransportStatus.CHECKED_OUT -> "WYJECHAŁ"
        GateTransportStatus.BLOCKED -> "ZABLOKOWANY"
    }

    GateStatusAccentCard(
        accent = statusColor,
        isSelected = isFocused,
        isArchiveMuted = visit.status == GateTransportStatus.CHECKED_OUT,
        isUrgentGlow = visit.status == GateTransportStatus.BLOCKED,
        testTagName = "gate_transport_card_${visit.id}",
        onClick = if (isFocused) onFocusConsumed else null
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.DirectionsCar, contentDescription = null, tint = statusColor, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = visit.licensePlate,
                        color = TextPrimary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 14.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = visit.carrier.ifBlank { "Przewoźnik niezdefiniowany" },
                        color = TextSecondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!extractedRamp.isNullOrBlank()) {
                    GateStatusBadge(extractedRamp, MicroStatusLive)
                }
                GateStatusBadge(statusLabel, statusColor, isPulsing = visit.status == GateTransportStatus.AT_RAMP)
            }
            if (canDelete) {
                IconButton(
                    enabled = !busy,
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("gate_transport_delete_${visit.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Usuń transport ${visit.licensePlate}",
                        tint = MicroStatusError,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Wjazd: ${formatGateTimeShort(visit.checkInTime)}" +
                    (visit.checkOutTime?.let { " • Wyj: ${formatGateTimeShort(it)}" } ?: "") +
                    " • Pobyt: $dwellText",
                color = TextMuted,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                modifier = Modifier.weight(1f)
            )
            if (visit.referenceNumber.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.ConfirmationNumber, contentDescription = null, tint = ChromeSilver, modifier = Modifier.size(13.dp))
                    Text(visit.referenceNumber, color = SteelAccent, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (delivery != null || dispatch != null) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (delivery != null && !pkg.isDeliverySuggestedOnly) {
                    GateQuickActionButton(
                        label = "AWIZACJA: ${delivery.reference} →",
                        accent = if (delivery.arrivedAt != null) MicroStatusLive else MicroStatusWarning,
                        onClick = { onOpenLinkedDelivery(delivery) }
                    )
                } else if (delivery != null) {
                    GateStatusBadge("Sugestia awiz.: ${delivery.reference}", MicroStatusWarning)
                }

                if (dispatch != null && !pkg.isDispatchSuggestedOnly) {
                    GateQuickActionButton(
                        label = "WYDANIE: ${dispatch.reference} →",
                        accent = TextPrimary,
                        onClick = { onOpenLinkedDispatch(dispatch) }
                    )
                } else if (dispatch != null) {
                    GateStatusBadge("Sugestia wyd.: ${dispatch.reference}", TextPrimary)
                }

                if (canReceive && visit.status != GateTransportStatus.CHECKED_OUT &&
                    (pkg.isDeliverySuggestedOnly || pkg.isDispatchSuggestedOnly)
                ) {
                    GateQuickActionButton(
                        label = "POŁĄCZ PAKIET",
                        accent = ButtonPrimaryBg,
                        filled = true,
                        icon = Icons.Outlined.Link,
                        enabled = !busy,
                        onClick = { onConfirmSuggestedLink(delivery, dispatch) }
                    )
                }
            }
        }

        if (visit.notes.isNotBlank()) {
            Text(
                text = visit.notes,
                color = if (visit.status == GateTransportStatus.BLOCKED) MicroStatusError else TextSecondary,
                fontSize = 10.5.sp
            )
        }

        if (canReceive && visit.status != GateTransportStatus.CHECKED_OUT) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (visit.status == GateTransportStatus.CHECKED_IN) {
                    GateQuickActionButton(
                        label = "NA RAMPĘ",
                        accent = ButtonPrimaryBg,
                        filled = true,
                        icon = Icons.Outlined.Warehouse,
                        enabled = !busy,
                        modifier = Modifier.weight(1.1f),
                        testTagName = "gate_transport_assign_ramp_${visit.id}",
                        onClick = onAssignRamp
                    )
                }
                GateQuickActionButton(
                    label = if (delivery != null || dispatch != null) "ZMIEŃ POW." else "POWIĄŻ",
                    accent = ChromeSilver,
                    icon = Icons.Outlined.Link,
                    enabled = !busy,
                    modifier = Modifier.weight(0.95f),
                    testTagName = "gate_transport_link_${visit.id}",
                    onClick = onLinkEntities
                )
                if (visit.status != GateTransportStatus.BLOCKED) {
                    GateQuickActionButton(
                        label = "BLOKUJ",
                        accent = MicroStatusWarning,
                        icon = Icons.Outlined.Block,
                        enabled = !busy,
                        modifier = Modifier.weight(0.85f),
                        testTagName = "gate_transport_block_${visit.id}",
                        onClick = onBlock
                    )
                }
                GateQuickActionButton(
                    label = "WYJAZD",
                    accent = MicroStatusError,
                    icon = Icons.AutoMirrored.Outlined.ExitToApp,
                    enabled = !busy,
                    modifier = Modifier.weight(0.9f),
                    testTagName = "gate_transport_checkout_${visit.id}",
                    onClick = onCheckOut
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GateCheckInTransportDialog(
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    prefill: GateTransportPrefill? = null,
    onDismiss: () -> Unit,
    onConfirm: (
        licensePlate: String,
        carrier: String,
        referenceNumber: String,
        deliveryId: String?,
        dispatchId: String?,
        notes: String
    ) -> Unit
) {
    var licensePlate by remember(prefill?.requestKey) { mutableStateOf(prefill?.licensePlate.orEmpty()) }
    var carrier by remember(prefill?.requestKey) { mutableStateOf(prefill?.carrier.orEmpty()) }
    var referenceNumber by remember(prefill?.requestKey) { mutableStateOf(prefill?.referenceNumber.orEmpty()) }
    var notes by remember(prefill?.requestKey) { mutableStateOf(prefill?.notes.orEmpty()) }
    var selectedDelId by remember(prefill?.requestKey) { mutableStateOf(prefill?.deliveryId) }
    var selectedDispId by remember(prefill?.requestKey) { mutableStateOf(prefill?.dispatchId) }

    val suggestedDelivery = remember(referenceNumber, carrier, deliveries) {
        findSuggestedDeliveryForTransport(referenceNumber, carrier, deliveries)
    }
    val suggestedDispatch = remember(licensePlate, referenceNumber, carrier, dispatches) {
        findSuggestedDispatchForTransport(licensePlate, referenceNumber, carrier, dispatches)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rejestracja Pojazdu / Transportu", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GateTextField(
                    value = licensePlate,
                    onValueChange = { licensePlate = it },
                    label = "Nr rejestracyjny pojazdu (np. DW 12345) *",
                    testTagName = "gate_transport_plate_input"
                )
                GateTextField(
                    value = carrier,
                    onValueChange = { carrier = it },
                    label = "Przewoźnik / Firma transportowa *",
                    testTagName = "gate_transport_carrier_input"
                )
                GateTextField(
                    value = referenceNumber,
                    onValueChange = { referenceNumber = it },
                    label = "Nr awizacji / booking / CMR",
                    testTagName = "gate_transport_ref_input"
                )

                if ((suggestedDelivery != null && suggestedDelivery.id != selectedDelId) ||
                    (suggestedDispatch != null && suggestedDispatch.id != selectedDispId)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceInput)
                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("AUTO-DOPASOWANIE:", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        if (suggestedDelivery != null && suggestedDelivery.id != selectedDelId) {
                            GateQuickActionButton(
                                label = "POŁĄCZ AWIZACJĘ: ${suggestedDelivery.reference}",
                                accent = ButtonPrimaryBg,
                                filled = true,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    selectedDelId = suggestedDelivery.id
                                    if (carrier.isBlank() && suggestedDelivery.supplier.isNotBlank()) carrier = suggestedDelivery.supplier
                                    if (referenceNumber.isBlank()) referenceNumber = suggestedDelivery.bookingRef.ifBlank { suggestedDelivery.reference }
                                }
                            )
                        }
                        if (suggestedDispatch != null && suggestedDispatch.id != selectedDispId) {
                            GateQuickActionButton(
                                label = "POŁĄCZ WYDANIE: ${suggestedDispatch.reference} (${suggestedDispatch.vehicle})",
                                accent = ButtonPrimaryBg,
                                filled = true,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    selectedDispId = suggestedDispatch.id
                                    if (licensePlate.isBlank()) licensePlate = suggestedDispatch.vehicle
                                    if (carrier.isBlank() && suggestedDispatch.carrier.isNotBlank()) carrier = suggestedDispatch.carrier
                                    if (referenceNumber.isBlank()) referenceNumber = suggestedDispatch.reference
                                }
                            )
                        }
                    }
                }

                if (deliveries.isNotEmpty()) {
                    Text("Powiązana dostawa / awizacja:", color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selectedDelId == null,
                            onClick = { selectedDelId = null },
                            label = { Text("Brak", fontSize = 10.sp) },
                            colors = gateMonochromeChipColors(),
                            border = gateMonochromeChipBorder(selectedDelId == null),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        deliveries.take(12).forEach { del ->
                            FilterChip(
                                selected = selectedDelId == del.id,
                                onClick = {
                                    selectedDelId = if (selectedDelId == del.id) null else del.id
                                    if (carrier.isBlank() && del.supplier.isNotBlank()) carrier = del.supplier
                                    if (referenceNumber.isBlank() && del.bookingRef.isNotBlank()) referenceNumber = del.bookingRef
                                },
                                label = { Text("${del.reference}${del.ramp?.let { " ($it)" }.orEmpty()}", fontSize = 10.sp) },
                                colors = gateMonochromeChipColors(),
                                border = gateMonochromeChipBorder(selectedDelId == del.id),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                if (dispatches.isNotEmpty()) {
                    Text("Powiązane wydanie / załadunek:", color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selectedDispId == null,
                            onClick = { selectedDispId = null },
                            label = { Text("Brak", fontSize = 10.sp) },
                            colors = gateMonochromeChipColors(),
                            border = gateMonochromeChipBorder(selectedDispId == null),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        dispatches.take(12).forEach { disp ->
                            FilterChip(
                                selected = selectedDispId == disp.id,
                                onClick = {
                                    selectedDispId = if (selectedDispId == disp.id) null else disp.id
                                    if (licensePlate.isBlank() && disp.vehicle.isNotBlank()) licensePlate = disp.vehicle
                                    if (carrier.isBlank() && disp.carrier.isNotBlank()) carrier = disp.carrier
                                    if (referenceNumber.isBlank() && disp.reference.isNotBlank()) referenceNumber = disp.reference
                                },
                                label = { Text("${disp.reference} (${disp.vehicle})", fontSize = 10.sp) },
                                colors = gateMonochromeChipColors(),
                                border = gateMonochromeChipBorder(selectedDispId == disp.id),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                GateTextField(notes, { notes = it }, "Uwagi transportowe", singleLine = false)
            }
        },
        confirmButton = {
            Button(
                enabled = normalizeGateLicensePlate(licensePlate).isNotBlank() && carrier.isNotBlank(),
                onClick = { onConfirm(licensePlate, carrier, referenceNumber, selectedDelId, selectedDispId, notes) },
                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                modifier = Modifier.height(48.dp).testTag("gate_transport_save_checkin_btn")
            ) {
                Text("ZAPISZ WJAZD", fontWeight = FontWeight.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Anuluj", color = TextSecondary, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GateAssignTransportRampDialog(
    visit: GateTransportVisit,
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    onDismiss: () -> Unit,
    onConfirm: (ramp: String, deliveryId: String?) -> Unit
) {
    val suggestedDel = remember(visit, deliveries) {
        if (visit.deliveryId != null) deliveries.firstOrNull { it.id == visit.deliveryId }
        else findSuggestedDeliveryForTransport(visit.referenceNumber, visit.carrier, deliveries)
    }
    val linkedDisp = remember(visit, dispatches) {
        dispatches.firstOrNull { it.id == visit.dispatchId }
            ?: findSuggestedDispatchForTransport(visit.licensePlate, visit.referenceNumber, visit.carrier, dispatches)
    }
    val initialRamp = remember(visit, suggestedDel, linkedDisp) {
        suggestedDel?.ramp
            ?: linkedDisp?.ramp
            ?: extractRampFromTransportNotes(visit.notes)
            ?: GATE_STANDARD_RAMPS.first()
    }
    var selectedRamp by remember(visit.id) { mutableStateOf(initialRamp) }
    var selectedDeliveryId by remember(visit.id) { mutableStateOf(visit.deliveryId ?: suggestedDel?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp),
        title = { Text("SKIERUJ POJAZD NA RAMPĘ", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("${visit.licensePlate} • ${visit.carrier}", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("Wybierz rampę (automatycznie potwierdzi podstawienie powiązanej dostawy):", color = TextSecondary, fontSize = 11.sp)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GATE_STANDARD_RAMPS.forEach { ramp ->
                        FilterChip(
                            selected = selectedRamp == ramp,
                            onClick = { selectedRamp = ramp },
                            label = { Text(ramp, fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                            colors = gateMonochromeChipColors(),
                            border = gateMonochromeChipBorder(selectedRamp == ramp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                if (deliveries.isNotEmpty()) {
                    Text("Powiąż z dostawą / awizacją:", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selectedDeliveryId == null,
                            onClick = { selectedDeliveryId = null },
                            label = { Text("Brak", fontSize = 10.sp) },
                            colors = gateMonochromeChipColors(),
                            border = gateMonochromeChipBorder(selectedDeliveryId == null),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        deliveries.take(10).forEach { del ->
                            FilterChip(
                                selected = selectedDeliveryId == del.id,
                                onClick = { selectedDeliveryId = if (selectedDeliveryId == del.id) null else del.id },
                                label = { Text("${del.reference}${del.ramp?.let { " ($it)" }.orEmpty()}", fontSize = 10.sp) },
                                colors = gateMonochromeChipColors(),
                                border = gateMonochromeChipBorder(selectedDeliveryId == del.id),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedRamp, selectedDeliveryId) },
                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                modifier = Modifier.height(48.dp)
            ) { Text("POTWIERDŹ RAMPĘ $selectedRamp", fontWeight = FontWeight.Black) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Anuluj", color = TextSecondary, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GateLinkTransportDialog(
    visit: GateTransportVisit,
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    onDismiss: () -> Unit,
    onConfirm: (deliveryId: String?, dispatchId: String?) -> Unit
) {
    val suggestedDel = remember(visit, deliveries) {
        findSuggestedDeliveryForTransport(visit.referenceNumber, visit.carrier, deliveries)
    }
    val suggestedDisp = remember(visit, dispatches) {
        findSuggestedDispatchForTransport(visit.licensePlate, visit.referenceNumber, visit.carrier, dispatches)
    }
    var selectedDeliveryId by remember(visit.id) { mutableStateOf(visit.deliveryId ?: suggestedDel?.id) }
    var selectedDispatchId by remember(visit.id) { mutableStateOf(visit.dispatchId ?: suggestedDisp?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp),
        title = { Text("POWIĄŻ TRANSPORT: ${visit.licensePlate}", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Dostawa / Awizacja (Rozładunek):", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = selectedDeliveryId == null,
                        onClick = { selectedDeliveryId = null },
                        label = { Text("Brak", fontSize = 10.sp) },
                        colors = gateMonochromeChipColors(),
                        border = gateMonochromeChipBorder(selectedDeliveryId == null),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    deliveries.take(12).forEach { del ->
                        FilterChip(
                            selected = selectedDeliveryId == del.id,
                            onClick = { selectedDeliveryId = if (selectedDeliveryId == del.id) null else del.id },
                            label = { Text(del.reference, fontSize = 10.sp) },
                            colors = gateMonochromeChipColors(),
                            border = gateMonochromeChipBorder(selectedDeliveryId == del.id),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Text("Wydanie / Załadunek (Kontener / TIR):", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = selectedDispatchId == null,
                        onClick = { selectedDispatchId = null },
                        label = { Text("Brak", fontSize = 10.sp) },
                        colors = gateMonochromeChipColors(),
                        border = gateMonochromeChipBorder(selectedDispatchId == null),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    dispatches.take(12).forEach { disp ->
                        FilterChip(
                            selected = selectedDispatchId == disp.id,
                            onClick = { selectedDispatchId = if (selectedDispatchId == disp.id) null else disp.id },
                            label = { Text("${disp.reference} (${disp.vehicle})", fontSize = 10.sp) },
                            colors = gateMonochromeChipColors(),
                            border = gateMonochromeChipBorder(selectedDispatchId == disp.id),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedDeliveryId, selectedDispatchId) },
                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                modifier = Modifier.height(48.dp)
            ) { Text("ZAPISZ POWIĄZANIA", fontWeight = FontWeight.Black) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Anuluj", color = TextSecondary, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GateBlockTransportDialog(
    visit: GateTransportVisit,
    onDismiss: () -> Unit,
    onConfirm: (reason: String) -> Unit
) {
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp),
        title = { Text("ZABLOKUJ WJAZD POJAZDU", color = MicroStatusError, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${visit.licensePlate} • ${visit.carrier}", color = TextPrimary, fontSize = 12.sp)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("Brak awizacji / szczyt", "Błędne dokumenty", "Uszkodzony pojazd").forEach { preset ->
                        AssistChip(
                            onClick = { reason = preset },
                            label = { Text(preset, fontSize = 10.sp) },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = SurfaceInput,
                                labelColor = TextPrimary
                            ),
                            border = BorderStroke(1.dp, BorderDark),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                GateTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = "Powód blokady (min. 5 znaków)",
                    singleLine = false
                )
            }
        },
        confirmButton = {
            Button(
                enabled = reason.trim().length >= 5,
                onClick = { onConfirm(reason) },
                colors = ButtonDefaults.buttonColors(containerColor = MicroStatusError, contentColor = OnNeonInk),
                modifier = Modifier.height(48.dp)
            ) { Text("ZABLOKUJ", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier.height(48.dp)
            ) {
                Text("Anuluj", color = TextSecondary, fontWeight = FontWeight.Bold)
            }
        }
    )
}
