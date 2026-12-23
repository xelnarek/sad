package com.example.gate

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.components.SectorRingGauge
import com.example.ui.theme.*
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GateDispatchesTab(
    dispatches: List<GateDispatch>,
    deliveries: List<GateDelivery>,
    transports: List<GateTransportVisit> = emptyList(),
    allUnits: List<GateUnit> = emptyList(),
    availableStagingUnits: List<GateUnit>,
    activeDispatchId: String?,
    activeDispatchUnits: List<GateDispatchUnitItem>,
    lastLoadOutcome: GateDispatchScanOutcome? = null,
    reopenHistory: List<GateDispatchReopenEvent>,
    allReopenHistory: List<GateDispatchReopenEvent>,
    workSegment: GateWorkSegment = GateWorkSegment.PENDING,
    onWorkSegmentChange: (GateWorkSegment) -> Unit = {},
    showLoadingModal: Boolean = false,
    onOpenLoadingModal: (GateDispatch) -> Unit = {},
    onCloseLoadingModal: () -> Unit = {},
    canDispatch: Boolean,
    canManage: Boolean,
    busy: Boolean,
    scannedCreateCode: String,
    scannedLoadCode: String,
    onScannedCreateCodeConsumed: () -> Unit,
    onScannedLoadCodeConsumed: () -> Unit,
    onSelectActiveDispatch: (String?) -> Unit,
    onCreateDispatch: (
        reference: String,
        vehicle: String,
        carrier: String,
        codes: List<String>,
        ramp: String?,
        slotStartTime: Long?,
        slotEndTime: Long?
    ) -> Unit,
    onScanForDispatch: (dispatchId: String, code: String) -> Unit,
    onCompleteDispatch: (dispatchId: String) -> Unit,
    onPrintDispatchManifest: (GateDispatch) -> Unit,
    onDeleteDispatch: (GateDispatch) -> Unit = {},
    onSelectReopenDispatch: (GateDispatch?) -> Unit,
    onReopenDispatch: (dispatchId: String, reason: String) -> Unit,
    onRequestScanForCreate: () -> Unit,
    onRequestScanForLoad: () -> Unit,
    onOpenLinkedDelivery: (GateDelivery) -> Unit = {},
    onOpenLinkedTransport: (GateTransportVisit) -> Unit = {},
    prefillCreateDispatch: GateDispatchPrefill? = null,
    onPrefillCreateConsumed: () -> Unit = {},
    onCreateTransportForPackage: (GateTransportPrefill) -> Unit = {},
    onConfirmSuggestedLinks: (GateTransportVisit, GateDelivery?, GateDispatch?) -> Unit = { _, _, _ -> }
) {
    var searchQuery by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var draftRef by remember { mutableStateOf("") }
    var draftVehicle by remember { mutableStateOf("") }
    var draftCarrier by remember { mutableStateOf("") }
    var draftCodesText by remember { mutableStateOf("") }
    var draftRamp by remember { mutableStateOf<String?>(null) }

    var pendingCompleteDispatch by remember { mutableStateOf<GateDispatch?>(null) }
    var pendingDeleteDispatch by remember { mutableStateOf<GateDispatch?>(null) }
    var reopenTargetDispatch by remember { mutableStateOf<GateDispatch?>(null) }
    var reopenReason by remember { mutableStateOf("") }

    LaunchedEffect(prefillCreateDispatch) {
        if (prefillCreateDispatch != null) {
            draftRef = prefillCreateDispatch.reference
            draftVehicle = prefillCreateDispatch.vehicle
            draftCarrier = prefillCreateDispatch.carrier
            draftCodesText = prefillCreateDispatch.codesText
            draftRamp = prefillCreateDispatch.ramp
            showCreateDialog = true
            onPrefillCreateConsumed()
        }
    }

    LaunchedEffect(scannedCreateCode) {
        if (scannedCreateCode.isNotBlank()) {
            val current = draftCodesText.split(',', '\n').map { it.trim() }.filter { it.isNotBlank() }.toMutableList()
            scannedCreateCode.split(',', '\n').map { it.trim() }.filter { it.isNotBlank() }.forEach { incoming ->
                if (incoming !in current) current.add(incoming)
            }
            draftCodesText = current.joinToString(", ")
            showCreateDialog = true
            onScannedCreateCodeConsumed()
        }
    }

    val deliveriesById = remember(deliveries) { deliveries.associateBy { it.id } }
    val unitsByDispatch = remember(allUnits) {
        allUnits.mapNotNull { u -> u.dispatchId?.takeIf(String::isNotBlank)?.let { it to u } }
            .groupBy({ it.first }, { it.second })
    }
    val nowMillis = rememberGateMinuteTickerMillis()
    val assignedShipmentsDb = remember(deliveries, allUnits, dispatches, nowMillis) {
        computeAssignedShipmentsDatabase(deliveries, allUnits, dispatches, nowMillis)
    }
    val trimmedQuery = searchQuery.trim()
    val unassignedStagingBatches = remember(assignedShipmentsDb, trimmedQuery) {
        assignedShipmentsDb.filter { row ->
            row.dispatch == null && row.stagingUnitsCount > 0 && (
                trimmedQuery.isBlank() ||
                    row.delivery.reference.contains(trimmedQuery, ignoreCase = true) ||
                    row.delivery.bookingRef.contains(trimmedQuery, ignoreCase = true) ||
                    row.delivery.alley.contains(trimmedQuery, ignoreCase = true) ||
                    row.delivery.principal.contains(trimmedQuery, ignoreCase = true) ||
                    row.delivery.supplier.contains(trimmedQuery, ignoreCase = true)
                )
        }
    }

    fun matchesDispatchSearch(d: GateDispatch, q: String): Boolean {
        if (q.isBlank()) return true
        val sourceMatches = unitsByDispatch[d.id].orEmpty().any { u ->
            deliveriesById[u.deliveryId]?.reference?.contains(q, ignoreCase = true) == true
        }
        return d.reference.contains(q, ignoreCase = true) ||
            d.vehicle.contains(q, ignoreCase = true) ||
            d.carrier.contains(q, ignoreCase = true) ||
            (d.ramp?.contains(q, ignoreCase = true) == true) ||
            sourceMatches
    }

    val (waitingDispatchesAll, inLoadingDispatchesAll, archivedDispatchesAll) = remember(dispatches) {
        val waiting = mutableListOf<GateDispatch>()
        val inLoading = mutableListOf<GateDispatch>()
        val archived = mutableListOf<GateDispatch>()
        for (disp in dispatches) {
            when (dispatchWorkSegment(disp)) {
                GateWorkSegment.PENDING -> waiting += disp
                GateWorkSegment.RECEIVED -> inLoading += disp
                GateWorkSegment.ARCHIVE -> archived += disp
            }
        }
        Triple(waiting, inLoading, archived)
    }

    val allStagingBatchCount = remember(assignedShipmentsDb) {
        assignedShipmentsDb.count { it.dispatch == null && it.stagingUnitsCount > 0 }
    }
    val visibleWaitingDispatches = remember(waitingDispatchesAll, trimmedQuery, unitsByDispatch, deliveriesById) {
        waitingDispatchesAll.filter { matchesDispatchSearch(it, trimmedQuery) }
    }
    val visibleInLoadingDispatches = remember(inLoadingDispatchesAll, trimmedQuery, unitsByDispatch, deliveriesById) {
        inLoadingDispatchesAll.filter { matchesDispatchSearch(it, trimmedQuery) }
    }
    val visibleArchivedDispatches = remember(archivedDispatchesAll, trimmedQuery, unitsByDispatch, deliveriesById) {
        archivedDispatchesAll.filter { matchesDispatchSearch(it, trimmedQuery) }
    }

    val activeDispatch = remember(dispatches, activeDispatchId) {
        dispatches.firstOrNull { it.id == activeDispatchId }
    }

    val packageIndex = remember(deliveries, allUnits, dispatches, transports) {
        GatePackageIndex(deliveries, allUnits, dispatches, transports)
    }

    fun openEmptyCreateDispatch() {
        draftRef = ""
        draftVehicle = ""
        draftCarrier = ""
        draftCodesText = ""
        draftRamp = null
        showCreateDialog = true
    }

    fun openCreateForBatch(batch: GateAssignedShipmentSummary) {
        val matchingCodes = availableStagingUnits
            .filter { it.deliveryId == batch.delivery.id }
            .map { it.externalCode }
        val pkg = packageIndex.packageForDelivery(batch.delivery)
        draftCodesText = matchingCodes.joinToString(", ")
        draftRef = "WYD-${batch.delivery.bookingRef.ifBlank { batch.delivery.reference }}"
        draftCarrier = pkg.effectiveCarrier ?: batch.delivery.principal.ifBlank { batch.delivery.supplier }
        draftVehicle = pkg.effectivePlate.orEmpty()
        draftRamp = pkg.effectiveRamp
        showCreateDialog = true
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Unified Segmented Status Sub-Menu
        item(key = "gate_dispatches_submenu") {
            GateSegmentedStatusSubMenu(
                selectedSegment = workSegment,
                pendingLabel = "OCZEKUJĄCE",
                pendingCount = waitingDispatchesAll.size + allStagingBatchCount,
                receivedLabel = "ZAŁADUNEK",
                receivedCount = inLoadingDispatchesAll.size,
                archiveCount = archivedDispatchesAll.size,
                receivedAccent = MicroStatusLive,
                testTagPrefix = "gate_dispatches_seg",
                onSelectSegment = onWorkSegmentChange,
                primaryActionLabel = if (canDispatch) "NOWE WYDANIE" else null,
                primaryActionAccent = ButtonPrimaryBg,
                primaryActionEnabled = !busy,
                primaryActionTestTag = "gate_open_create_dispatch_button",
                onPrimaryAction = { openEmptyCreateDispatch() },
                secondaryActionLabel = if (searchQuery.isNotBlank()) "SZUKAJ •" else "SZUKAJ",
                secondaryActionSelected = showSearchBar || searchQuery.isNotBlank(),
                secondaryActionAccent = ChromeSilver,
                secondaryActionTestTag = "gate_dispatches_search_toggle",
                onSecondaryAction = { showSearchBar = !showSearchBar }
            ) {
                AnimatedVisibility(
                    visible = showSearchBar,
                    enter = expandVertically() + fadeIn(tween(150)),
                    exit = shrinkVertically() + fadeOut(tween(120))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GateTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = "Szukaj: numer wydania, pojazd, przewoźnik, rampa, dostawa",
                            clearable = true,
                            testTagName = "gate_dispatches_search_input"
                        )
                    }
                }
            }
        }

        // 2. Segment Content
        when (workSegment) {
            GateWorkSegment.PENDING -> {
                if (visibleWaitingDispatches.isEmpty() && unassignedStagingBatches.isEmpty()) {
                    item(key = "gate_dispatches_pending_empty") {
                        GateDispatchesEmptyState(
                            segment = GateWorkSegment.PENDING,
                            hasSearch = searchQuery.isNotBlank(),
                            canDispatch = canDispatch,
                            onClearSearch = { searchQuery = "" },
                            onCreateNew = { openEmptyCreateDispatch() }
                        )
                    }
                } else {
                    if (visibleWaitingDispatches.isNotEmpty()) {
                        item(key = "gate_dispatches_waiting_header") {
                            GateSubSectionHeader(
                                title = "UTWORZONE WYDANIA DO ROZPOCZĘCIA (${visibleWaitingDispatches.size})",
                                accent = TextSecondary
                            )
                        }
                        items(
                            items = visibleWaitingDispatches,
                            key = { "wait_${it.id}" },
                            contentType = { "dispatch_card" }
                        ) { disp ->
                            val pkg = packageIndex.packageForDispatch(disp)
                            GateDispatchSegmentCard(
                                dispatch = disp,
                                dispatchUnits = pkg.units,
                                linkedDeliveries = pkg.deliveries,
                                linkedTransport = pkg.transport,
                                isSelected = disp.id == activeDispatchId,
                                canDispatch = canDispatch,
                                canManage = canManage,
                                busy = busy,
                                onOpenLoading = {
                                    onSelectActiveDispatch(disp.id)
                                    onOpenLoadingModal(disp)
                                },
                                onComplete = { pendingCompleteDispatch = disp },
                                onPrintManifest = { onPrintDispatchManifest(disp) },
                                onReopen = {
                                    reopenReason = ""
                                    reopenTargetDispatch = disp
                                    onSelectReopenDispatch(disp)
                                },
                                onDelete = { pendingDeleteDispatch = disp },
                                onOpenTransport = onOpenLinkedTransport,
                                onOpenDelivery = onOpenLinkedDelivery
                            )
                        }
                    }

                    if (unassignedStagingBatches.isNotEmpty()) {
                        item(key = "gate_dispatches_staging_header") {
                            GateSubSectionHeader(
                                title = "STREFY EKSPORTOWE GOTOWE DO ZAŁADUNKU (${unassignedStagingBatches.size})",
                                accent = TextSecondary
                            )
                        }
                        items(
                            items = unassignedStagingBatches,
                            key = { "stage_${it.delivery.id}" },
                            contentType = { "staging_batch" }
                        ) { row ->
                            val pkg = packageIndex.packageForDelivery(row.delivery)
                            GateStagingBatchCard(
                                row = row,
                                rowUnits = pkg.units,
                                linkedTransport = pkg.transport,
                                canDispatch = canDispatch,
                                onCreateDispatchFromBatch = { openCreateForBatch(row) },
                                onOpenDelivery = { onOpenLinkedDelivery(row.delivery) },
                                onOpenTransport = onOpenLinkedTransport
                            )
                        }
                    }
                }
            }

            GateWorkSegment.RECEIVED -> {
                if (visibleInLoadingDispatches.isEmpty()) {
                    item(key = "gate_dispatches_received_empty") {
                        GateDispatchesEmptyState(
                            segment = GateWorkSegment.RECEIVED,
                            hasSearch = searchQuery.isNotBlank(),
                            canDispatch = canDispatch,
                            onClearSearch = { searchQuery = "" },
                            onCreateNew = { onWorkSegmentChange(GateWorkSegment.PENDING) }
                        )
                    }
                } else {
                    items(
                        items = visibleInLoadingDispatches,
                        key = { "loading_${it.id}" },
                        contentType = { "dispatch_card" }
                    ) { disp ->
                        val pkg = packageIndex.packageForDispatch(disp)
                        GateDispatchSegmentCard(
                            dispatch = disp,
                            dispatchUnits = pkg.units,
                            linkedDeliveries = pkg.deliveries,
                            linkedTransport = pkg.transport,
                            isSelected = disp.id == activeDispatchId,
                            canDispatch = canDispatch,
                            canManage = canManage,
                            busy = busy,
                            onOpenLoading = {
                                onSelectActiveDispatch(disp.id)
                                onOpenLoadingModal(disp)
                            },
                            onComplete = { pendingCompleteDispatch = disp },
                            onPrintManifest = { onPrintDispatchManifest(disp) },
                            onReopen = {},
                            onDelete = { pendingDeleteDispatch = disp },
                            onOpenTransport = onOpenLinkedTransport,
                            onOpenDelivery = onOpenLinkedDelivery
                        )
                    }
                }
            }

            GateWorkSegment.ARCHIVE -> {
                if (visibleArchivedDispatches.isEmpty()) {
                    item(key = "gate_dispatches_archive_empty") {
                        GateDispatchesEmptyState(
                            segment = GateWorkSegment.ARCHIVE,
                            hasSearch = searchQuery.isNotBlank(),
                            canDispatch = canDispatch,
                            onClearSearch = { searchQuery = "" },
                            onCreateNew = {}
                        )
                    }
                } else {
                    items(
                        items = visibleArchivedDispatches,
                        key = { "arch_${it.id}" },
                        contentType = { "dispatch_card" }
                    ) { disp ->
                        val pkg = packageIndex.packageForDispatch(disp)
                        GateDispatchSegmentCard(
                            dispatch = disp,
                            dispatchUnits = pkg.units,
                            linkedDeliveries = pkg.deliveries,
                            linkedTransport = pkg.transport,
                            isSelected = disp.id == activeDispatchId,
                            canDispatch = canDispatch,
                            canManage = canManage,
                            busy = busy,
                            onOpenLoading = {
                                onSelectActiveDispatch(disp.id)
                                onOpenLoadingModal(disp)
                            },
                            onComplete = {},
                            onPrintManifest = { onPrintDispatchManifest(disp) },
                            onReopen = {
                                reopenReason = ""
                                reopenTargetDispatch = disp
                                onSelectReopenDispatch(disp)
                            },
                            onDelete = { pendingDeleteDispatch = disp },
                            onOpenTransport = onOpenLinkedTransport,
                            onOpenDelivery = onOpenLinkedDelivery
                        )
                    }

                    if (canManage && allReopenHistory.isNotEmpty()) {
                        item(key = "gate_archive_reopen_log") {
                            GateSectionCard(
                                title = "AUDYT PONOWNYCH OTWARĆ KIEROWNIKA (${allReopenHistory.size})",
                                accent = MicroStatusWarning
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    allReopenHistory.take(8).forEach { ev ->
                                        Text(
                                            text = "${ev.reopenedBy} • ${ev.reason} (${formatGateTimeShort(ev.reopenedAt)})",
                                            color = TextSecondary,
                                            fontSize = 10.5.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Full-screen Active Loading Modal
    if (showLoadingModal && activeDispatch != null) {
        GateDispatchLoadingModal(
            dispatch = activeDispatch,
            dispatchUnits = activeDispatchUnits,
            allUnits = allUnits,
            deliveries = deliveries,
            transports = transports,
            lastLoadOutcome = lastLoadOutcome,
            reopenHistory = reopenHistory,
            canDispatch = canDispatch,
            canManage = canManage,
            busy = busy,
            scannedLoadCode = scannedLoadCode,
            onScannedLoadCodeConsumed = onScannedLoadCodeConsumed,
            onScanForDispatch = onScanForDispatch,
            onRequestScanForLoad = onRequestScanForLoad,
            onCompleteDispatch = onCompleteDispatch,
            onPrintDispatchManifest = onPrintDispatchManifest,
            onReopenDispatch = onReopenDispatch,
            onDeleteDispatch = { d ->
                onCloseLoadingModal()
                pendingDeleteDispatch = d
            },
            onOpenLinkedDelivery = onOpenLinkedDelivery,
            onOpenLinkedTransport = onOpenLinkedTransport,
            onCreateTransportForPackage = onCreateTransportForPackage,
            onConfirmSuggestedLinks = onConfirmSuggestedLinks,
            onDismiss = onCloseLoadingModal
        )
    }

    // Create New Dispatch Modal Dialog
    if (showCreateDialog) {
        GateCreateDispatchDialog(
            deliveries = deliveries,
            dispatches = dispatches,
            transports = transports,
            availableStagingUnits = availableStagingUnits,
            initialRef = draftRef,
            initialVehicle = draftVehicle,
            initialCarrier = draftCarrier,
            initialCodesText = draftCodesText,
            initialRamp = draftRamp,
            busy = busy,
            onRequestScanForCreate = onRequestScanForCreate,
            onDismiss = { showCreateDialog = false },
            onSave = { ref, veh, car, codes, ramp, sStart, sEnd ->
                showCreateDialog = false
                onCreateDispatch(ref, veh, car, codes, ramp, sStart, sEnd)
            }
        )
    }

    pendingCompleteDispatch?.let { disp ->
        AlertDialog(
            onDismissRequest = { pendingCompleteDispatch = null },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp),
            title = { Text("ZAMKNĄĆ WYDANIE ${disp.reference}?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Potwierdzono załadunek ${disp.loadedCount}/${disp.unitCount} jednostek na pojazd ${disp.vehicle}. Wydanie trafi do ARCHIWUM.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingCompleteDispatch = null
                        onCompleteDispatch(disp.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("ZAMKNIJ WYDANIE", fontWeight = FontWeight.Black) }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingCompleteDispatch = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold) }
            }
        )
    }

    reopenTargetDispatch?.let { disp ->
        AlertDialog(
            onDismissRequest = {
                reopenTargetDispatch = null
                reopenReason = ""
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp),
            title = { Text("PONOWNE OTWARCIE: ${disp.reference}", color = MicroStatusWarning, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Ponowne otwarcie przeniesie wydanie z Archiwum i zresetuje skany załadunku. Wymagany powód (min. 8 znaków).",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    GateTextField(
                        value = reopenReason,
                        onValueChange = { reopenReason = it },
                        label = "Powód ponownego otwarcia (min. 8 znaków)",
                        singleLine = false,
                        testTagName = "gate_reopen_reason_input"
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !busy && reopenReason.trim().length >= 8,
                    onClick = {
                        val reasonSnapshot = reopenReason
                        reopenTargetDispatch = null
                        reopenReason = ""
                        onReopenDispatch(disp.id, reasonSnapshot)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MicroStatusWarning, contentColor = OnNeonInk),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("gate_reopen_dispatch_button")
                ) { Text("OTWÓRZ PONOWNIE", fontWeight = FontWeight.Black) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        reopenTargetDispatch = null
                        reopenReason = ""
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold) }
            }
        )
    }

    pendingDeleteDispatch?.let { disp ->
        AlertDialog(
            onDismissRequest = { pendingDeleteDispatch = null },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp),
            title = {
                Text(
                    text = "USUNĄĆ WYDANIE ${disp.reference}?",
                    color = MicroStatusError,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            },
            text = {
                Text(
                    text = "Usunięcie wydania (${disp.vehicle}, ${disp.unitCount} jedn.) usunie również historię jego ponownych otwarć. Powiązane niezablokowane jednostki wrócą do strefy (W STREFIE).",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteDispatch = null
                        onDeleteDispatch(disp)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MicroStatusError.copy(alpha = 0.2f),
                        contentColor = MicroStatusError
                    ),
                    border = BorderStroke(1.dp, MicroStatusError),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("gate_confirm_delete_dispatch_button")
                ) {
                    Text("USUŃ WYDANIE", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteDispatch = null },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun GateSubSectionHeader(
    title: String,
    accent: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .width(10.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent)
        )
        Text(
            text = title,
            color = accent,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
private fun GateDispatchesEmptyState(
    segment: GateWorkSegment,
    hasSearch: Boolean,
    canDispatch: Boolean,
    onClearSearch: () -> Unit,
    onCreateNew: () -> Unit
) {
    GateStatusAccentCard(
        accent = when (segment) {
            GateWorkSegment.PENDING -> MicroStatusWarning
            GateWorkSegment.RECEIVED -> MicroStatusLive
            GateWorkSegment.ARCHIVE -> TextSecondary
        },
        isArchiveMuted = segment == GateWorkSegment.ARCHIVE
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Outlined.Inventory2, contentDescription = null, tint = TextMuted, modifier = Modifier.size(30.dp))
            Text(
                text = when (segment) {
                    GateWorkSegment.PENDING -> "Brak oczekujących wydań ani partii w strefie"
                    GateWorkSegment.RECEIVED -> "Brak aktywnych załadunków w toku"
                    GateWorkSegment.ARCHIVE -> "Brak zakończonych wydań w archiwum"
                },
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            Text(
                text = when {
                    hasSearch -> "Wyczyść wyszukiwanie, aby zobaczyć wszystkie wydania."
                    segment == GateWorkSegment.PENDING && canDispatch -> "Utwórz nowe wydanie i przypisz palety ze strefy eksportowej."
                    segment == GateWorkSegment.RECEIVED -> "Rozpocznij skanowanie wybranego wydania z zakładki OCZEKUJĄCE."
                    else -> "Zakończone i zamknięte kontenery / TIR-y pojawiają się tutaj automatycznie."
                },
                color = TextMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
            if (hasSearch) {
                GateQuickActionButton(label = "WYCZYŚĆ WYSZUKIWANIE", accent = SteelAccent, onClick = onClearSearch)
            } else if (segment == GateWorkSegment.PENDING && canDispatch) {
                GateQuickActionButton(label = "+ UTWÓRZ WYDANIE", accent = TextPrimary, filled = false, onClick = onCreateNew)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GateDispatchSegmentCard(
    dispatch: GateDispatch,
    dispatchUnits: List<GateUnit> = emptyList(),
    linkedDeliveries: List<GateDelivery>,
    linkedTransport: GateTransportVisit?,
    isSelected: Boolean,
    canDispatch: Boolean,
    canManage: Boolean,
    busy: Boolean,
    onOpenLoading: () -> Unit,
    onComplete: () -> Unit,
    onPrintManifest: () -> Unit,
    onReopen: () -> Unit,
    onDelete: () -> Unit,
    onOpenTransport: (GateTransportVisit) -> Unit,
    onOpenDelivery: (GateDelivery) -> Unit
) {
    val isClosed = dispatch.completedAt != null
    val isAllLoaded = dispatch.unitCount > 0 && dispatch.loadedCount >= dispatch.unitCount
    val accent = when {
        isClosed -> TextSecondary
        isAllLoaded -> MicroStatusLive
        dispatch.loadedCount > 0 -> TextPrimary
        else -> MicroStatusWarning
    }
    val ratio = if (dispatch.unitCount > 0) (dispatch.loadedCount.toFloat() / dispatch.unitCount.toFloat()).coerceIn(0f, 1f) else 0f
    val animRatio by animateFloatAsState(
        targetValue = ratio,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dispCardRatio_${dispatch.id}"
    )

    GateStatusAccentCard(
        accent = accent,
        isSelected = isSelected,
        isArchiveMuted = isClosed,
        testTagName = "gate_dispatch_card_${dispatch.id}",
        onClick = onOpenLoading
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectorRingGauge(
                progress = ratio,
                accentColor = accent,
                centerLabel = "${dispatch.loadedCount}/${dispatch.unitCount}",
                size = 44.dp,
                strokeWidth = 3.5.dp,
                isComplete = isAllLoaded || isClosed
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = dispatch.reference,
                    color = TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(dispatch.vehicle)
                        if (dispatch.carrier.isNotBlank()) append(" • ${dispatch.carrier}")
                    },
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            GateStatusBadge(
                text = when {
                    isClosed -> "ZAMKNIĘTE"
                    isAllLoaded -> "GOTOWE"
                    dispatch.loadedCount > 0 -> "ZAŁADUNEK"
                    else -> "OCZEKUJE"
                },
                color = accent,
                isPulsing = !isClosed && dispatch.loadedCount > 0
            )
            if (canDispatch || canManage) {
                IconButton(
                    enabled = !busy,
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag(if (isClosed) "gate_delete_closed_dispatch_${dispatch.id}" else "gate_delete_dispatch_${dispatch.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Usuń wydanie ${dispatch.reference}",
                        tint = MicroStatusError,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        LinearProgressIndicator(
            progress = { animRatio },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = accent,
            trackColor = SurfaceInput
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            dispatch.ramp?.let { GateStatusBadge("RAMPA $it", SteelAccentHover) }
            val dispWeightKg = remember(dispatchUnits) { dispatchUnits.mapNotNull { it.grossWeightKg }.sum() }
            if (dispWeightKg > 0.0) {
                GateStatusBadge("${formatGateWeightKg(dispWeightKg)} kg", ChromeSilver)
            }
            dispatch.slotStartTime?.let { GateStatusBadge(formatSlotRange(it, dispatch.slotEndTime), ChromeSilver) }
            dispatch.completedAt?.let { GateStatusBadge("Zamk. ${formatGateTimeShort(it)}", TextMuted) }
            if (linkedTransport != null) {
                GateQuickActionButton(
                    label = "AUTO: ${linkedTransport.licensePlate}",
                    accent = if (linkedTransport.status == GateTransportStatus.AT_RAMP) MicroStatusLive else MicroStatusWarning,
                    icon = Icons.Outlined.LocalShipping,
                    onClick = { onOpenTransport(linkedTransport) }
                )
            }
            linkedDeliveries.take(2).forEach { del ->
                GateQuickActionButton(
                    label = "AWIZ: ${del.reference}",
                    accent = ChromeSilver,
                    onClick = { onOpenDelivery(del) }
                )
            }
        }

        // 1-tap quick action bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!isClosed) {
                if (canDispatch) {
                    GateQuickActionButton(
                        label = "SKANUJ / ŁADUJ",
                        accent = if (isAllLoaded) SteelAccent else ButtonPrimaryBg,
                        filled = !isAllLoaded,
                        icon = Icons.Outlined.QrCodeScanner,
                        modifier = Modifier.weight(1.2f),
                        testTagName = "gate_dispatch_open_loading_${dispatch.id}",
                        onClick = onOpenLoading
                    )
                }
                if (canDispatch && isAllLoaded) {
                    GateQuickActionButton(
                        label = "ZAMKNIJ",
                        accent = ButtonPrimaryBg,
                        filled = true,
                        icon = Icons.Outlined.CheckCircle,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        onClick = onComplete
                    )
                }
                GateQuickActionButton(
                    label = "ZEBRA",
                    accent = SegmentViolet,
                    icon = Icons.Outlined.Print,
                    enabled = !busy && dispatch.unitCount > 0,
                    modifier = Modifier.weight(0.9f),
                    onClick = onPrintManifest
                )
            } else {
                GateQuickActionButton(
                    label = "PODGLĄD",
                    accent = SteelAccentHover,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenLoading
                )
                GateQuickActionButton(
                    label = "ZEBRA",
                    accent = ChromeSilver,
                    icon = Icons.Outlined.Print,
                    enabled = !busy && dispatch.unitCount > 0,
                    modifier = Modifier.weight(0.9f),
                    onClick = onPrintManifest
                )
                if (canManage) {
                    GateQuickActionButton(
                        label = "OTWÓRZ PON.",
                        accent = MicroStatusWarning,
                        icon = Icons.Outlined.LockOpen,
                        enabled = !busy,
                        modifier = Modifier.weight(1.1f),
                        onClick = onReopen
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GateStagingBatchCard(
    row: GateAssignedShipmentSummary,
    rowUnits: List<GateUnit>,
    linkedTransport: GateTransportVisit? = null,
    canDispatch: Boolean,
    onCreateDispatchFromBatch: () -> Unit,
    onOpenDelivery: () -> Unit,
    onOpenTransport: (GateTransportVisit) -> Unit = {}
) {
    val accent = if (row.weekAlertSeverity == GateStagingAgeSeverity.OVERDUE) MicroStatusError else MicroStatusWarning
    val weightSummary = remember(row.delivery, rowUnits) {
        computeDeliveryCumulativeWeight(row.delivery, rowUnits)
    }

    GateStatusAccentCard(
        accent = accent,
        isUrgentGlow = row.weekAlertSeverity == GateStagingAgeSeverity.OVERDUE,
        onClick = { if (canDispatch) onCreateDispatchFromBatch() else onOpenDelivery() }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${row.delivery.kind.name} • ${row.delivery.reference}",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = row.delivery.principal.ifBlank { row.delivery.supplier.ifBlank { "Eksport CFS" } },
                    color = TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            GateStatusBadge("DO WYDANIA: ${row.stagingUnitsCount}", accent)
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            GateContainerZoneBadge(alleyLabel = row.delivery.alley)
            GateCumulativeWeightBadge(weightSummary = weightSummary)
            if (row.delivery.bookingRef.isNotBlank()) {
                GateStatusBadge("BK:${row.delivery.bookingRef}", ChromeSilver)
            }
            if (linkedTransport != null) {
                GateQuickActionButton(
                    label = "AUTO: ${linkedTransport.licensePlate}",
                    accent = if (linkedTransport.status == GateTransportStatus.AT_RAMP) MicroStatusLive else MicroStatusWarning,
                    icon = Icons.Outlined.LocalShipping,
                    onClick = { onOpenTransport(linkedTransport) }
                )
            }
            if (row.weekAlertSeverity != GateStagingAgeSeverity.NORMAL) {
                GateStatusBadge(
                    text = if (row.weekAlertSeverity == GateStagingAgeSeverity.OVERDUE) "PILNE (TYDZIEŃ)" else "STARY BUFOR",
                    color = accent
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (canDispatch) {
                GateQuickActionButton(
                    label = "+ UTWÓRZ WYDANIE (${row.stagingUnitsCount} SZT.)",
                    accent = ButtonPrimaryBg,
                    filled = true,
                    icon = Icons.Outlined.Add,
                    modifier = Modifier.weight(1.4f),
                    onClick = onCreateDispatchFromBatch
                )
            }
            GateQuickActionButton(
                label = "DOSSIER",
                accent = ChromeSilver,
                modifier = Modifier.weight(0.8f),
                onClick = onOpenDelivery
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GateCreateDispatchDialog(
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    transports: List<GateTransportVisit>,
    availableStagingUnits: List<GateUnit>,
    initialRef: String,
    initialVehicle: String,
    initialCarrier: String,
    initialCodesText: String,
    initialRamp: String? = null,
    busy: Boolean,
    onRequestScanForCreate: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        reference: String,
        vehicle: String,
        carrier: String,
        codes: List<String>,
        ramp: String?,
        slotStartTime: Long?,
        slotEndTime: Long?
    ) -> Unit
) {
    var dispatchRef by remember(initialRef) { mutableStateOf(initialRef) }
    var vehicle by remember(initialVehicle) { mutableStateOf(initialVehicle) }
    var carrier by remember(initialCarrier) { mutableStateOf(initialCarrier) }
    var dispatchCodesText by remember(initialCodesText) { mutableStateOf(initialCodesText) }
    var slotDayOffset by remember(initialRamp) { mutableStateOf<Int?>(null) }
    var slotRamp by remember(initialRamp) {
        mutableStateOf(initialRamp?.takeIf { it in GATE_STANDARD_RAMPS } ?: GATE_STANDARD_RAMPS.first())
    }
    var slotWindow by remember { mutableStateOf(GATE_SLOT_WINDOWS[1]) }

    val selectedCodesSet = remember(dispatchCodesText) {
        dispatchCodesText.split(',', '\n').map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }
    val deliveriesById = remember(deliveries) { deliveries.associateBy { it.id } }
    val forecastForDispatch = remember(deliveries, dispatches, slotDayOffset) {
        slotDayOffset?.let { computeForecastSlots(it, deliveries, dispatches) }.orEmpty()
    }
    val selectedSlotOccupancy = remember(forecastForDispatch, slotRamp, slotWindow) {
        forecastForDispatch.firstOrNull { it.ramp == slotRamp && it.windowLabel == slotWindow.label }
    }
    val waitingVehicles = remember(transports) {
        transports.filter { isGateTransportOnSite(it.status) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 14.dp)
                .heightIn(max = 720.dp)
                .background(SurfaceDark, RoundedCornerShape(20.dp))
                .border(1.dp, BorderDark, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("NOWE WYDANIE / ZAŁADUNEK", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Black)
                        Text(
                            "Wybierz jednostki ze stref kontenerowych (${availableStagingUnits.size} dostępnych) lub zeskanuj.",
                            color = TextMuted,
                            fontSize = 10.5.sp
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Zamknij okno", tint = TextPrimary)
                    }
                }

                GateTextField(dispatchRef, { dispatchRef = it }, "Numer wydania / kontenera *", testTagName = "gate_dispatch_ref_input")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateTextField(vehicle, { vehicle = it }, "Pojazd / TIR *", Modifier.weight(1f), testTagName = "gate_dispatch_vehicle_input")
                    GateTextField(carrier, { carrier = it }, "Przewoźnik / Spedycja", Modifier.weight(1f), testTagName = "gate_dispatch_carrier_input")
                }

                if (waitingVehicles.isNotEmpty()) {
                    Text("Pojazdy aktualnie na bramie / rampie (1 kliknięcie):", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        waitingVehicles.take(8).forEach { v ->
                            val picked = normalizeGateLicensePlate(vehicle) == normalizeGateLicensePlate(v.licensePlate)
                            FilterChip(
                                selected = picked,
                                onClick = {
                                    vehicle = v.licensePlate
                                    if (carrier.isBlank() && v.carrier.isNotBlank()) carrier = v.carrier
                                    if (dispatchRef.isBlank() && v.referenceNumber.isNotBlank()) dispatchRef = "WYD-${v.referenceNumber}"
                                    extractRampFromTransportNotes(v.notes)?.let { r ->
                                        slotRamp = r
                                        if (slotDayOffset == null) slotDayOffset = 0
                                    }
                                },
                                label = { Text("${v.licensePlate} (${v.carrier})", fontSize = 10.sp) },
                                colors = gateMonochromeChipColors(),
                                border = gateMonochromeChipBorder(picked),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                Text("Rezerwacja slotu załadunkowego (opcjonalnie):", color = ChromeSilver, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = slotDayOffset == null,
                        onClick = { slotDayOffset = null },
                        label = { Text("Bez slotu", fontSize = 10.sp) },
                        colors = gateMonochromeChipColors(),
                        border = gateMonochromeChipBorder(slotDayOffset == null),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = slotDayOffset == 0,
                        onClick = { slotDayOffset = 0 },
                        label = { Text("Dziś", fontSize = 10.sp) },
                        colors = gateMonochromeChipColors(),
                        border = gateMonochromeChipBorder(slotDayOffset == 0),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = slotDayOffset == 1,
                        onClick = { slotDayOffset = 1 },
                        label = { Text("Jutro", fontSize = 10.sp) },
                        colors = gateMonochromeChipColors(),
                        border = gateMonochromeChipBorder(slotDayOffset == 1),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                if (slotDayOffset != null) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        GATE_STANDARD_RAMPS.forEach { r ->
                            val occ = forecastForDispatch.firstOrNull { it.ramp == r && it.windowLabel == slotWindow.label }
                            val isBusy = occ != null && !occ.isFree
                            val isRampSelected = slotRamp == r
                            FilterChip(
                                selected = isRampSelected,
                                onClick = { slotRamp = r },
                                label = {
                                    Text(
                                        if (isBusy) "$r (zaj.)" else r,
                                        fontSize = 10.sp,
                                        color = if (isRampSelected) OnNeonInk else if (isBusy) MicroStatusError else TextPrimary
                                    )
                                },
                                colors = gateMonochromeChipColors(),
                                border = gateMonochromeChipBorder(isRampSelected),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        GATE_SLOT_WINDOWS.forEach { w ->
                            val peak = forecastForDispatch.firstOrNull { it.windowLabel == w.label }?.isPeakHour == true
                            FilterChip(
                                selected = slotWindow == w,
                                onClick = { slotWindow = w },
                                label = { Text(if (peak) "${w.label} ★" else w.label, fontSize = 10.sp) },
                                colors = gateMonochromeChipColors(),
                                border = gateMonochromeChipBorder(slotWindow == w),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    if (selectedSlotOccupancy != null && !selectedSlotOccupancy.isFree) {
                        Text(
                            "Rampa $slotRamp zajęta przez ${selectedSlotOccupancy.occupiedByRef}.",
                            color = MicroStatusError,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (availableStagingUnits.isNotEmpty()) {
                    val groupedByDelivery = remember(availableStagingUnits) {
                        availableStagingUnits.groupBy { it.deliveryId }
                    }
                    Text("JEDNOSTKI W STREFACH (kliknij dostawę lub pojedynczy kod):", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        groupedByDelivery.entries.take(8).forEach { (delId, delUnits) ->
                            val del = deliveriesById[delId]
                            val delCodes = delUnits.map { it.externalCode }.toSet()
                            val allSelected = delCodes.isNotEmpty() && delCodes.all { it in selectedCodesSet }
                            val delWeightSum = delUnits.mapNotNull { it.grossWeightKg }.sum()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SurfaceVariantDark)
                                    .border(1.dp, if (allSelected) BorderActive else BorderDark, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = del?.let { "${it.kind.name} • ${it.reference} (${it.alley})" } ?: "Dostawa $delId",
                                        color = TextPrimary,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${delUnits.size} szt. w strefie" +
                                            (if (delWeightSum > 0.0) " • ${formatGateWeightKg(delWeightSum)} kg" else ""),
                                        color = TextMuted,
                                        fontSize = 9.5.sp
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        val updated = selectedCodesSet.toMutableSet()
                                        if (allSelected) updated.removeAll(delCodes) else updated.addAll(delCodes)
                                        dispatchCodesText = updated.joinToString(", ")
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(
                                        text = if (allSelected) "ODZNACZ" else "+ CAŁA DOSTAWA",
                                        color = if (allSelected) TextSecondary else SteelAccent,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                            val dialogNowMillis = rememberGateMinuteTickerMillis()
                            delUnits.take(10).forEach { unit ->
                                val picked = unit.externalCode in selectedCodesSet
                                val age = remember(unit, dialogNowMillis) { computeStagingAge(unit, dialogNowMillis) }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (picked) SurfaceVariantDark else SurfaceInput)
                                        .border(
                                            1.dp,
                                            when {
                                                picked -> BorderActive
                                                age.severity == GateStagingAgeSeverity.OVERDUE -> MicroStatusError
                                                age.severity == GateStagingAgeSeverity.WARNING -> MicroStatusWarning
                                                else -> BorderDark
                                            },
                                            RoundedCornerShape(9.dp)
                                        )
                                        .clickable {
                                            val updated = selectedCodesSet.toMutableSet()
                                            if (picked) updated.remove(unit.externalCode) else updated.add(unit.externalCode)
                                            dispatchCodesText = updated.joinToString(", ")
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(unit.externalCode, color = TextPrimary, style = AwbMonoStyle, fontSize = 11.5.sp)
                                        if (age.label.isNotBlank()) {
                                            GateStagingAgeBadge(age)
                                        }
                                    }
                                    val wt = unit.grossWeightKg?.let { "${formatGateWeightKg(it)} kg • " }.orEmpty()
                                    Text("$wt${unit.unitType}", color = TextMuted, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GateTextField(
                        value = dispatchCodesText,
                        onValueChange = { dispatchCodesText = it },
                        label = "Kody E-Bramy (oddzielone przecinkiem)",
                        modifier = Modifier.weight(1f),
                        singleLine = false,
                        testTagName = "gate_dispatch_codes_input"
                    )
                    IconButton(
                        onClick = onRequestScanForCreate,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceDarkElevated)
                            .border(1.dp, BorderLight, RoundedCornerShape(12.dp))
                            .testTag("gate_scan_dispatch_create_button")
                    ) {
                        Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Skanuj kod do wydania", tint = TextPrimary)
                    }
                }

                val slotConflict = slotDayOffset != null && selectedSlotOccupancy != null && !selectedSlotOccupancy.isFree
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        enabled = !busy && dispatchRef.isNotBlank() && vehicle.isNotBlank() && selectedCodesSet.isNotEmpty() && !slotConflict,
                        onClick = {
                            val bounds = slotDayOffset?.let { slotBoundsForDay(it, slotWindow) }
                            onSave(
                                dispatchRef,
                                vehicle,
                                carrier,
                                selectedCodesSet.toList(),
                                if (bounds != null) slotRamp else null,
                                bounds?.first,
                                bounds?.second
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                            .testTag("gate_create_dispatch_button")
                    ) {
                        Text("UTWÓRZ WYDANIE (${selectedCodesSet.size})", fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
