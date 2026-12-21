package com.example.gate

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GateDeliveriesTab(
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    transports: List<GateTransportVisit> = emptyList(),
    allUnits: List<GateUnit> = emptyList(),
    selectedDelivery: GateDelivery?,
    units: List<GateUnit>,
    photos: List<GatePhoto>,
    photosByDelivery: Map<String, List<GatePhoto>>,
    modeFilter: GateDeliveryModeFilter,
    onModeFilterChange: (GateDeliveryModeFilter) -> Unit,
    workSegment: GateWorkSegment = GateWorkSegment.PENDING,
    onWorkSegmentChange: (GateWorkSegment) -> Unit = {},
    showDossierModal: Boolean = false,
    dossierInitialTab: GateDossierSubTab = GateDossierSubTab.INFO,
    dossierOpenAddUnit: Boolean = false,
    onOpenDossierModal: (GateDelivery, GateDossierSubTab, Boolean) -> Unit = { _, _, _ -> },
    onCloseDossierModal: () -> Unit = {},
    canReceive: Boolean,
    canCreateDelivery: Boolean = canReceive,
    canEditDossier: Boolean = canCreateDelivery || canReceive,
    canModifyBlock: Boolean,
    canDeleteDelivery: Boolean = false,
    busy: Boolean,
    scannedCodeInput: String,
    onScannedCodeConsumed: () -> Unit,
    onSelectDelivery: (GateDelivery) -> Unit,
    onCreateDelivery: (
        reference: String,
        kind: GateDeliveryKind,
        supplier: String,
        plannedUnits: Int,
        grossWeightKg: Double?,
        alley: String,
        notes: String,
        plannedAt: Long?,
        ramp: String?,
        slotStartTime: Long?,
        slotEndTime: Long?,
        principal: String,
        bookingRef: String,
        fileHbl: String,
        shipper: String,
        consignee: String,
        etd: String,
        originKind: String,
        adrUnCode: String?,
        sealNumbers: String
    ) -> Unit,
    onAssignDeliverySlot: (deliveryId: String, ramp: String, slotStartTime: Long, slotEndTime: Long) -> Unit,
    onConfirmArrival: (deliveryId: String, ramp: String) -> Unit,
    onCloseDelivery: (deliveryId: String) -> Unit,
    onDeleteDelivery: (GateDelivery) -> Unit = {},
    onAddUnit: (
        deliveryId: String,
        code: String,
        unitType: String,
        lengthCm: Double?,
        widthCm: Double?,
        heightCm: Double?,
        origin: String,
        packageCount: Int,
        grossWeightKg: Double?,
        location: String,
        sealNumber: String?
    ) -> Unit,
    onDeleteUnit: (unitId: String, allowForce: Boolean) -> Unit = { _, _ -> },
    onBlockUnit: (GateUnit) -> Unit,
    onUnblockUnit: (GateUnit) -> Unit,
    onScanUnitCode: () -> Unit,
    onPhotoTileClick: (GatePhotoCategory) -> Unit,
    onPhotoTileClickForDelivery: (GateDelivery, GatePhotoCategory) -> Unit = { del, cat ->
        onSelectDelivery(del)
        onPhotoTileClick(cat)
    },
    onOpenEditDossier: (GateDelivery) -> Unit,
    onOpenAdminReport: (GateDelivery) -> Unit,
    onOpenCirReport: (GateDelivery) -> Unit,
    onOpenAdrDialog: (GateDelivery) -> Unit,
    onOpenRelocateDialog: (GateDelivery) -> Unit,
    onOpenUnitSealDialog: (GateUnit) -> Unit,
    onPreviewPhoto: (GatePhoto) -> Unit,
    onInspectUnit: (GateUnit) -> Unit,
    onPrintUnitLabel: (GateUnit, GateDelivery) -> Unit,
    onOpenLinkedDispatch: (GateDispatch) -> Unit = {},
    onOpenLinkedTransport: (GateTransportVisit) -> Unit = {},
    onCreateTransportForPackage: (GateTransportPrefill) -> Unit = {},
    onCreateDispatchForPackage: (GateDispatchPrefill) -> Unit = {},
    onConfirmSuggestedLinks: (GateTransportVisit, GateDelivery?, GateDispatch?) -> Unit = { _, _, _ -> },
    openCreateOnRequest: Boolean = false,
    onCreateRequestConsumed: () -> Unit = {}
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    LaunchedEffect(openCreateOnRequest, canCreateDelivery) {
        if (openCreateOnRequest) {
            if (canCreateDelivery) {
                showCreateDialog = true
            }
            onCreateRequestConsumed()
        }
    }
    var showFiltersPanel by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    var selectedPrincipal by remember { mutableStateOf<String?>(null) }
    var filterDayOffset by remember { mutableStateOf<Int?>(null) }
    var hideTestRecords by remember { mutableStateOf(true) }

    var quickRampDelivery by remember { mutableStateOf<GateDelivery?>(null) }
    var quickCloseDelivery by remember { mutableStateOf<GateDelivery?>(null) }
    var pendingDeleteDelivery by remember { mutableStateOf<GateDelivery?>(null) }

    val demoDeliveriesCount = remember(deliveries) {
        deliveries.count { it.isDemoOrTest() }
    }

    val modeFilteredDeliveries = remember(deliveries, modeFilter, hideTestRecords) {
        deliveries.filter { d ->
            val matchesDemo = !hideTestRecords || !d.isDemoOrTest()
            val matchesMode = when (modeFilter) {
                GateDeliveryModeFilter.ALL -> true
                GateDeliveryModeFilter.EXPORT_CFS -> d.kind == GateDeliveryKind.EXPORT
                GateDeliveryModeFilter.IMPORT_DEVANNING -> d.kind == GateDeliveryKind.IMPORT
            }
            matchesDemo && matchesMode
        }
    }

    val (pendingCount, receivedCount, archiveCount) = remember(modeFilteredDeliveries) {
        var pending = 0
        var received = 0
        var archived = 0
        for (d in modeFilteredDeliveries) {
            when (deliveryWorkSegment(d)) {
                GateWorkSegment.PENDING -> pending++
                GateWorkSegment.RECEIVED -> received++
                GateWorkSegment.ARCHIVE -> archived++
            }
        }
        Triple(pending, received, archived)
    }

    val distinctPrincipals = remember(modeFilteredDeliveries) {
        modeFilteredDeliveries.mapNotNull { d ->
            (d.principal.ifBlank { d.supplier }).trim().takeIf { it.isNotBlank() }
        }.distinct().take(10)
    }

    val filterDateLabel = remember(filterDayOffset) {
        val offset = filterDayOffset ?: return@remember "Wszystkie daty"
        val cal = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
            add(Calendar.DAY_OF_YEAR, offset)
        }
        val dateStr = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(cal.time)
        if (offset == 0) "Dzisiaj ($dateStr)" else dateStr
    }

    val activeFiltersCount = remember(searchText, selectedPrincipal, filterDayOffset) {
        (if (searchText.isNotBlank()) 1 else 0) +
            (if (selectedPrincipal != null) 1 else 0) +
            (if (filterDayOffset != null) 1 else 0)
    }

    val visibleDeliveries = remember(
        modeFilteredDeliveries,
        workSegment,
        searchText,
        selectedPrincipal,
        filterDayOffset
    ) {
        val q = searchText.trim()
        val targetDayMillis = filterDayOffset?.let { offset ->
            Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }.timeInMillis
        }
        modeFilteredDeliveries.filter { d ->
            val matchesSegment = deliveryWorkSegment(d) == workSegment
            val party = (d.principal.ifBlank { d.supplier }).trim()
            val matchesPrincipal = selectedPrincipal == null || party.equals(selectedPrincipal, ignoreCase = true)
            val matchesDay = targetDayMillis == null || isSameLocalDay(d.plannedAt ?: d.arrivedAt ?: d.createdAt, targetDayMillis)
            val matchesQuery = q.isBlank() ||
                d.reference.contains(q, ignoreCase = true) ||
                d.bookingRef.contains(q, ignoreCase = true) ||
                d.fileHbl.contains(q, ignoreCase = true) ||
                d.principal.contains(q, ignoreCase = true) ||
                d.supplier.contains(q, ignoreCase = true) ||
                d.alley.contains(q, ignoreCase = true) ||
                d.ramp.orEmpty().contains(q, ignoreCase = true)
            matchesSegment && matchesPrincipal && matchesDay && matchesQuery
        }
    }

    val unitsByDelivery = remember(allUnits) { allUnits.groupBy { it.deliveryId } }
    val packageIndex = remember(deliveries, allUnits, dispatches, transports) {
        GatePackageIndex(deliveries, allUnits, dispatches, transports)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Unified Segmented Status Sub-Menu + Mode Bar + Filters Toggle & + Nowa Awizacja
        item(key = "gate_deliveries_submenu") {
            GateSegmentedStatusSubMenu(
                selectedSegment = workSegment,
                pendingLabel = "OCZEKUJĄCE",
                pendingCount = pendingCount,
                receivedLabel = "PRZYJĘTE",
                receivedCount = receivedCount,
                archiveCount = archiveCount,
                receivedAccent = MicroStatusLive,
                testTagPrefix = "gate_deliveries_seg",
                onSelectSegment = onWorkSegmentChange,
                secondaryActionLabel = if (activeFiltersCount > 0) "FILTRY ($activeFiltersCount)" else "SZUKAJ / FILTRY",
                secondaryActionSelected = showFiltersPanel || activeFiltersCount > 0,
                secondaryActionAccent = SteelAccent,
                secondaryActionTestTag = "gate_deliveries_toggle_filters",
                onSecondaryAction = { showFiltersPanel = !showFiltersPanel },
                primaryActionLabel = if (canCreateDelivery) "NOWA AWIZACJA" else null,
                primaryActionAccent = ButtonPrimaryBg,
                primaryActionEnabled = !busy,
                primaryActionTestTag = "gate_open_create_delivery_button",
                onPrimaryAction = if (canCreateDelivery) { { showCreateDialog = true } } else null
            ) {
                // Mode Switcher: Wszystkie | Eksport (CFS) | Rozformowania Importowe
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceInput)
                        .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GateDeliveryModeFilter.entries.forEach { mode ->
                        val selected = modeFilter == mode
                        val modeAccent = when (mode) {
                            GateDeliveryModeFilter.ALL -> SteelAccent
                            GateDeliveryModeFilter.EXPORT_CFS -> SegmentEmerald
                            GateDeliveryModeFilter.IMPORT_DEVANNING -> SegmentViolet
                        }
                        val tabBg by animateColorAsState(
                            targetValue = if (selected) modeAccent.copy(alpha = 0.16f) else Color.Transparent,
                            animationSpec = tween(180, easing = FastOutSlowInEasing),
                            label = "delModeBg_${mode.name}"
                        )
                        val tabText by animateColorAsState(
                            targetValue = if (selected) modeAccent else TextSecondary,
                            animationSpec = tween(180),
                            label = "delModeText_${mode.name}"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(tabBg)
                                .then(if (selected) Modifier.border(1.5.dp, modeAccent, RoundedCornerShape(8.dp)) else Modifier)
                                .clickable { onModeFilterChange(mode) }
                                .padding(horizontal = 6.dp)
                                .testTag("gate_mode_${mode.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                color = tabText,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showFiltersPanel,
                    enter = expandVertically() + fadeIn(tween(150)),
                    exit = shrinkVertically() + fadeOut(tween(120))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GateTextField(
                            value = searchText,
                            onValueChange = { searchText = it },
                            label = "Szukaj: ID przesyłki, Booking, HBL, Zleceniodawca, strefa",
                            clearable = true
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { filterDayOffset = (filterDayOffset ?: 0) - 1 },
                                border = BorderStroke(1.dp, BorderDark),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Poprzedni dzień", tint = TextPrimary)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SurfaceInput)
                                    .border(1.dp, if (filterDayOffset != null) SteelAccent else BorderDark, RoundedCornerShape(10.dp))
                                    .clickable { filterDayOffset = if (filterDayOffset == null) 0 else null },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = filterDateLabel,
                                    color = if (filterDayOffset != null) SteelAccent else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            OutlinedButton(
                                onClick = { filterDayOffset = (filterDayOffset ?: 0) + 1 },
                                border = BorderStroke(1.dp, BorderDark),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Następny dzień", tint = TextPrimary)
                            }
                        }
                        if (distinctPrincipals.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = selectedPrincipal == null,
                                    onClick = { selectedPrincipal = null },
                                    label = { Text("Wszyscy zleceniodawcy", fontSize = 10.sp) },
                                    colors = gateMonochromeChipColors(),
                                    border = gateMonochromeChipBorder(selectedPrincipal == null),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                                distinctPrincipals.forEach { p ->
                                    val isSel = selectedPrincipal.equals(p, ignoreCase = true)
                                    FilterChip(
                                        selected = isSel,
                                        onClick = { selectedPrincipal = if (isSel) null else p },
                                        label = { Text(p, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        colors = gateMonochromeChipColors(),
                                        border = gateMonochromeChipBorder(isSel),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                        }
                        if (demoDeliveriesCount > 0) {
                            FilterChip(
                                selected = hideTestRecords,
                                onClick = { hideTestRecords = !hideTestRecords },
                                label = {
                                    Text(
                                        text = if (hideTestRecords) "Ukryj DEMO ($demoDeliveriesCount)" else "Pokaż DEMO ($demoDeliveriesCount)",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                colors = gateMonochromeChipColors(),
                                border = gateMonochromeChipBorder(hideTestRecords),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("gate_deliveries_toggle_demo")
                            )
                        }
                        if (activeFiltersCount > 0) {
                            OutlinedButton(
                                onClick = {
                                    searchText = ""
                                    selectedPrincipal = null
                                    filterDayOffset = null
                                },
                                border = BorderStroke(1.dp, BorderLight),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("WYCZYŚĆ FILTRY ($activeFiltersCount)", color = SteelAccent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // 2. Empty state vs Color-coded Delivery Cards
        if (visibleDeliveries.isEmpty()) {
            item(key = "gate_deliveries_empty") {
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
                                GateWorkSegment.PENDING -> "Brak oczekujących dostaw / awizacji"
                                GateWorkSegment.RECEIVED -> "Brak przyjętych dostaw na rampach"
                                GateWorkSegment.ARCHIVE -> "Brak zamkniętych dostaw w archiwum"
                            },
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = when {
                                activeFiltersCount > 0 -> "Wyczyść aktywne filtry, aby zobaczyć pozostałe rekordy."
                                workSegment == GateWorkSegment.PENDING && canCreateDelivery -> "Dodaj nową awizację lub sprawdź zakładkę PRZYJĘTE."
                                workSegment == GateWorkSegment.PENDING && canReceive -> "Brak awizowanych dostaw. Nowe dostawy wprowadza do systemu dział BIURO."
                                workSegment == GateWorkSegment.RECEIVED -> "Skieruj awizację z OCZEKUJĄCYCH na rampę 1 kliknięciem."
                                else -> "Zamknięte dostawy i raporty 100% pojawiają się tutaj automatycznie."
                            },
                            color = TextMuted,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                        if (activeFiltersCount > 0) {
                            GateQuickActionButton(
                                label = "WYCZYŚĆ FILTRY",
                                accent = SteelAccent,
                                onClick = {
                                    searchText = ""
                                    selectedPrincipal = null
                                    filterDayOffset = null
                                }
                            )
                        } else if (workSegment == GateWorkSegment.PENDING && canCreateDelivery) {
                            GateQuickActionButton(
                                label = "+ DODAJ NOWĄ AWIZACJĘ",
                                accent = TextPrimary,
                                filled = false,
                                onClick = { showCreateDialog = true }
                            )
                        }
                    }
                }
            }
        } else {
            items(
                items = visibleDeliveries,
                key = { it.id },
                contentType = { d ->
                    if (modeFilter == GateDeliveryModeFilter.IMPORT_DEVANNING || (d.kind == GateDeliveryKind.IMPORT && !photosByDelivery[d.id].isNullOrEmpty())) {
                        "import_hero"
                    } else {
                        "delivery_card"
                    }
                }
            ) { d ->
                val isSelected = selectedDelivery?.id == d.id
                val deliveryPhotos = photosByDelivery[d.id].orEmpty()
                val deliveryUnits = unitsByDelivery[d.id].orEmpty()
                val pkg = packageIndex.packageForDelivery(d)
                val linkedTransport = pkg.transport
                val linkedDispatch = pkg.dispatch

                if (modeFilter == GateDeliveryModeFilter.IMPORT_DEVANNING || (d.kind == GateDeliveryKind.IMPORT && deliveryPhotos.isNotEmpty())) {
                    GateImportDevanningHeroCard(
                        delivery = d,
                        deliveryUnits = deliveryUnits,
                        deliveryPhotos = deliveryPhotos,
                        linkedTransport = linkedTransport,
                        isSelected = isSelected,
                        canReceive = canReceive,
                        canDelete = canDeleteDelivery,
                        busy = busy,
                        onClick = {
                            onSelectDelivery(d)
                            onOpenDossierModal(d, GateDossierSubTab.INFO, false)
                        },
                        onQuickRamp = {
                            onSelectDelivery(d)
                            quickRampDelivery = d
                        },
                        onQuickAddPallet = {
                            onSelectDelivery(d)
                            onOpenDossierModal(d, GateDossierSubTab.UNITS, true)
                        },
                        onQuickPhoto = {
                            onPhotoTileClickForDelivery(d, GatePhotoCategory.IN_WAREHOUSE)
                        },
                        onQuickClose = {
                            onSelectDelivery(d)
                            quickCloseDelivery = d
                        },
                        onPreviewPhoto = onPreviewPhoto,
                        onDeleteDelivery = { pendingDeleteDelivery = d }
                    )
                } else {
                    GateDeliverySegmentCard(
                        delivery = d,
                        deliveryUnits = deliveryUnits,
                        deliveryPhotos = deliveryPhotos,
                        linkedTransport = linkedTransport,
                        linkedDispatch = linkedDispatch,
                        isSelected = isSelected,
                        canReceive = canReceive,
                        canEditDossier = canEditDossier,
                        canDelete = canDeleteDelivery,
                        busy = busy,
                        onOpenDossier = {
                            onSelectDelivery(d)
                            onOpenDossierModal(d, GateDossierSubTab.INFO, false)
                        },
                        onQuickRamp = {
                            onSelectDelivery(d)
                            quickRampDelivery = d
                        },
                        onQuickAddPallet = {
                            onSelectDelivery(d)
                            onOpenDossierModal(d, GateDossierSubTab.UNITS, true)
                        },
                        onQuickPhoto = {
                            onPhotoTileClickForDelivery(d, GatePhotoCategory.IN_WAREHOUSE)
                        },
                        onQuickClose = {
                            onSelectDelivery(d)
                            quickCloseDelivery = d
                        },
                        onQuickReport = {
                            onSelectDelivery(d)
                            onOpenAdminReport(d)
                        },
                        onOpenTransport = onOpenLinkedTransport,
                        onOpenDispatch = onOpenLinkedDispatch,
                        onDeleteDelivery = { pendingDeleteDelivery = d }
                    )
                }
            }
        }
    }

    // Full-screen Dossier Modal
    if (showDossierModal && selectedDelivery != null) {
        GateDeliveryDossierModal(
            delivery = selectedDelivery,
            units = units,
            allUnits = allUnits,
            photos = photos,
            dispatches = dispatches,
            transports = transports,
            deliveries = deliveries,
            initialTab = dossierInitialTab,
            openAddUnitExpanded = dossierOpenAddUnit,
            canReceive = canReceive,
            canEditDossier = canEditDossier,
            canModifyBlock = canModifyBlock,
            canDeleteDelivery = canDeleteDelivery,
            busy = busy,
            scannedCodeInput = scannedCodeInput,
            onScannedCodeConsumed = onScannedCodeConsumed,
            onConfirmArrival = onConfirmArrival,
            onAssignDeliverySlot = onAssignDeliverySlot,
            onCloseDelivery = onCloseDelivery,
            onDeleteDelivery = { del ->
                onCloseDossierModal()
                onDeleteDelivery(del)
            },
            onAddUnit = onAddUnit,
            onDeleteUnit = onDeleteUnit,
            onBlockUnit = onBlockUnit,
            onUnblockUnit = onUnblockUnit,
            onScanUnitCode = onScanUnitCode,
            onPhotoTileClick = onPhotoTileClick,
            onOpenEditDossier = onOpenEditDossier,
            onOpenAdminReport = onOpenAdminReport,
            onOpenCirReport = onOpenCirReport,
            onOpenAdrDialog = onOpenAdrDialog,
            onOpenRelocateDialog = onOpenRelocateDialog,
            onOpenUnitSealDialog = onOpenUnitSealDialog,
            onPreviewPhoto = onPreviewPhoto,
            onInspectUnit = onInspectUnit,
            onPrintUnitLabel = onPrintUnitLabel,
            onOpenLinkedDispatch = { disp ->
                onCloseDossierModal()
                onOpenLinkedDispatch(disp)
            },
            onOpenLinkedTransport = { visit ->
                onCloseDossierModal()
                onOpenLinkedTransport(visit)
            },
            onCreateTransportForPackage = { prefill ->
                onCloseDossierModal()
                onCreateTransportForPackage(prefill)
            },
            onCreateDispatchForPackage = { prefill ->
                onCloseDossierModal()
                onCreateDispatchForPackage(prefill)
            },
            onConfirmSuggestedLinks = onConfirmSuggestedLinks,
            onDismiss = onCloseDossierModal
        )
    }

    if (showCreateDialog && canCreateDelivery) {
        GateCreateDeliveryDialog(
            deliveries = deliveries,
            dispatches = dispatches,
            initialModeFilter = modeFilter,
            busy = busy,
            onDismiss = { showCreateDialog = false },
            onSave = { ref, kind, supplier, plannedUnits, weightKg, alley, notes, plannedAt, ramp, slotStart, slotEnd,
                       principal, bookingRef, fileHbl, shipper, consignee, etd, originKind, adrUnCode, sealNumbers ->
                showCreateDialog = false
                onCreateDelivery(
                    ref, kind, supplier, plannedUnits, weightKg, alley, notes, plannedAt, ramp, slotStart, slotEnd,
                    principal, bookingRef, fileHbl, shipper, consignee, etd, originKind, adrUnCode, sealNumbers
                )
            }
        )
    }

    quickRampDelivery?.let { del ->
        GateQuickRampArrivalDialog(
            delivery = del,
            busy = busy,
            onDismiss = { quickRampDelivery = null },
            onConfirm = { chosenRamp ->
                quickRampDelivery = null
                onConfirmArrival(del.id, chosenRamp)
            }
        )
    }

    quickCloseDelivery?.let { del ->
        val diff = del.actualUnits - del.plannedUnits
        AlertDialog(
            onDismissRequest = { quickCloseDelivery = null },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp),
            title = { Text("ZAMKNĄĆ PRZESYŁKĘ?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Przesyłka ${del.reference}: przyjęto ${del.actualUnits} z ${del.plannedUnits} deklarowanych jednostek.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    if (diff != 0) {
                        Text(
                            "Uwaga: rozbieżność ilościowa (${if (diff > 0) "+$diff" else "$diff"} szt.).",
                            color = MicroStatusWarning,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        quickCloseDelivery = null
                        onCloseDelivery(del.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("POTWIERDŹ ZAMKNIĘCIE", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { quickCloseDelivery = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold) }
            }
        )
    }

    pendingDeleteDelivery?.let { del ->
        AlertDialog(
            onDismissRequest = { pendingDeleteDelivery = null },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp),
            title = {
                Text(
                    text = if (del.kind == GateDeliveryKind.IMPORT) "USUNĄĆ IMPORT?" else "USUNĄĆ PRZESYŁKĘ?",
                    color = MicroStatusError,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            },
            text = {
                Text(
                    text = "Usunięcie ${del.kind.name} • ${del.reference} trwale skasuje również wszystkie powiązane jednostki/palety, zdjęcia (lokalnie i w chmurze) oraz odłączy przypisania wydań.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteDelivery = null
                        onDeleteDelivery(del)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MicroStatusError.copy(alpha = 0.2f),
                        contentColor = MicroStatusError
                    ),
                    border = BorderStroke(1.dp, MicroStatusError),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("gate_confirm_delete_delivery_button")
                ) { Text("USUŃ PRZESYŁKĘ", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteDelivery = null },
                    modifier = Modifier.height(48.dp)
                ) { Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold) }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GateDeliverySegmentCard(
    delivery: GateDelivery,
    deliveryUnits: List<GateUnit>,
    deliveryPhotos: List<GatePhoto>,
    linkedTransport: GateTransportVisit?,
    linkedDispatch: GateDispatch?,
    isSelected: Boolean,
    canReceive: Boolean,
    canEditDossier: Boolean = canReceive,
    canDelete: Boolean,
    busy: Boolean,
    onOpenDossier: () -> Unit,
    onQuickRamp: () -> Unit,
    onQuickAddPallet: () -> Unit,
    onQuickPhoto: () -> Unit,
    onQuickClose: () -> Unit,
    onQuickReport: () -> Unit,
    onOpenTransport: (GateTransportVisit) -> Unit,
    onOpenDispatch: (GateDispatch) -> Unit,
    onDeleteDelivery: () -> Unit
) {
    val segment = deliveryWorkSegment(delivery)
    val sla = remember(delivery) { computeDeliveryTimeliness(delivery) }
    val weightSummary = remember(delivery, deliveryUnits) { computeDeliveryCumulativeWeight(delivery, deliveryUnits) }
    val (statusText, statusColor) = when {
        delivery.reportSentAt != null -> "RAPORT 100%" to TextPrimary
        segment == GateWorkSegment.ARCHIVE -> "ZAMKNIĘTA" to TextSecondary
        segment == GateWorkSegment.RECEIVED -> "PRZYJĘTE • ${delivery.ramp ?: "—"}" to MicroStatusLive
        sla.status == GateSlaStatus.OVERDUE_WAITING -> "PO TERMINIE" to MicroStatusError
        else -> "OCZEKUJE" to MicroStatusWarning
    }

    GateStatusAccentCard(
        accent = statusColor,
        isSelected = isSelected,
        isArchiveMuted = segment == GateWorkSegment.ARCHIVE,
        isUrgentGlow = sla.status == GateSlaStatus.OVERDUE_WAITING && segment == GateWorkSegment.PENDING,
        testTagName = "gate_delivery_card_${delivery.id}",
        onClick = onOpenDossier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (delivery.hasAdr) {
                    GlobalAdrDiamondBadge(modifier = Modifier.size(24.dp))
                }
                Text(
                    text = "${delivery.kind.name} • ${delivery.reference}",
                    color = TextPrimary,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(6.dp))
            if (delivery.isDemoOrTest()) {
                GateStatusBadge(text = "DEMO", color = TextMuted)
                Spacer(Modifier.width(4.dp))
            }
            GateStatusBadge(
                text = statusText,
                color = statusColor,
                isPulsing = sla.status == GateSlaStatus.OVERDUE_WAITING && segment == GateWorkSegment.PENDING
            )
            if (canDelete) {
                IconButton(
                    enabled = !busy,
                    onClick = onDeleteDelivery,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("gate_delete_delivery_card_${delivery.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Usuń przesyłkę ${delivery.reference}",
                        tint = MicroStatusError,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        val partyLine = buildString {
            append((delivery.principal.ifBlank { delivery.supplier }).ifBlank { "Brak zleceniodawcy" })
            if (delivery.bookingRef.isNotBlank()) append(" • Booking: ${delivery.bookingRef}")
            if (delivery.fileHbl.isNotBlank()) append(" • HBL: ${delivery.fileHbl}")
        }
        Text(partyLine, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Palety: ${delivery.actualUnits} / Plan: ${delivery.plannedUnits} • Foto: ${deliveryPhotos.size}",
                color = if (delivery.actualUnits != delivery.plannedUnits && delivery.closedAt != null) MicroStatusWarning else SteelAccent,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            )
            if (delivery.plannedAt != null) GateDeliverySlaBadge(sla)
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            GateContainerZoneBadge(alleyLabel = delivery.alley)
            GateCumulativeWeightBadge(weightSummary = weightSummary)
            if (linkedTransport != null) {
                GateQuickActionButton(
                    label = "AUTO ${linkedTransport.licensePlate}",
                    accent = if (linkedTransport.status == GateTransportStatus.AT_RAMP) MicroStatusLive else MicroStatusWarning,
                    onClick = { onOpenTransport(linkedTransport) }
                )
            }
            if (linkedDispatch != null) {
                GateQuickActionButton(
                    label = "WYDANIE ${linkedDispatch.reference}",
                    accent = TextPrimary,
                    onClick = { onOpenDispatch(linkedDispatch) }
                )
            }
        }

        val slotStart = delivery.slotStartTime
        val plannedAt = delivery.plannedAt
        if (plannedAt != null || slotStart != null) {
            val schedText = if (slotStart != null) {
                "Slot: ${formatSlotRange(slotStart, delivery.slotEndTime)}${delivery.ramp?.let { " • $it" }.orEmpty()}"
            } else if (plannedAt != null) {
                "Plan SLA: ${formatGateDateTime(plannedAt)}"
            } else {
                ""
            }
            if (schedText.isNotEmpty()) {
                Text(schedText, color = ChromeSilver, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // 1-tap contextual actions row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when (segment) {
                GateWorkSegment.PENDING -> {
                    if (canReceive) {
                        GateQuickActionButton(
                            label = delivery.ramp?.let { "NA RAMPĘ ($it)" } ?: "NA RAMPĘ",
                            accent = ButtonPrimaryBg,
                            icon = Icons.Outlined.LocalShipping,
                            filled = true,
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                            testTagName = "gate_quick_ramp_btn_${delivery.id}",
                            onClick = onQuickRamp
                        )
                    }
                    GateQuickActionButton(
                        label = "DOSSIER",
                        accent = SteelAccent,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenDossier
                    )
                }

                GateWorkSegment.RECEIVED -> {
                    if (canReceive) {
                        GateQuickActionButton(
                            label = "+ PALETA",
                            accent = ButtonPrimaryBg,
                            icon = Icons.Outlined.AddBox,
                            filled = true,
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                            testTagName = "gate_quick_pallet_btn_${delivery.id}",
                            onClick = onQuickAddPallet
                        )
                        GateQuickActionButton(
                            label = "ZDJĘCIE",
                            accent = SegmentCoral,
                            icon = Icons.Outlined.CameraAlt,
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                            onClick = onQuickPhoto
                        )
                        GateQuickActionButton(
                            label = "ZAMKNIJ",
                            accent = SegmentAmber,
                            icon = Icons.Outlined.Lock,
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                            onClick = onQuickClose
                        )
                    } else {
                        GateQuickActionButton(
                            label = "OTWÓRZ DOSSIER",
                            accent = SteelAccent,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenDossier
                        )
                    }
                }

                GateWorkSegment.ARCHIVE -> {
                    GateQuickActionButton(
                        label = "DOSSIER",
                        accent = SteelAccent,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenDossier
                    )
                    if (canEditDossier && delivery.kind == GateDeliveryKind.EXPORT && delivery.reportSentAt == null) {
                        GateQuickActionButton(
                            label = "RAPORT 100%",
                            accent = ButtonPrimaryBg,
                            icon = Icons.Outlined.Verified,
                            filled = true,
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                            onClick = onQuickReport
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GateQuickRampArrivalDialog(
    delivery: GateDelivery,
    busy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (ramp: String) -> Unit
) {
    var ramp by remember(delivery.id) { mutableStateOf(delivery.ramp?.takeIf { it.isNotBlank() } ?: GATE_STANDARD_RAMPS.first()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp),
        title = {
            Text("PODSTAWIENIE NA RAMPĘ • ${delivery.reference}", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Wybierz rampę, aby przenieść dostawę do PRZYJĘTYCH i automatycznie podstawić powiązany pojazd.",
                    color = TextSecondary,
                    fontSize = 11.5.sp
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GATE_STANDARD_RAMPS.forEach { presetRamp ->
                        val sel = ramp.equals(presetRamp, ignoreCase = true)
                        FilterChip(
                            selected = sel,
                            onClick = { ramp = presetRamp },
                            label = { Text(presetRamp, fontWeight = FontWeight.Bold, fontSize = 10.5.sp) },
                            colors = gateMonochromeChipColors(),
                            border = gateMonochromeChipBorder(sel),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                GateTextField(
                    value = ramp,
                    onValueChange = { ramp = it.uppercase() },
                    label = "Numer rampy *",
                    testTagName = "gate_ramp_input"
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && ramp.isNotBlank(),
                onClick = { onConfirm(ramp) },
                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                modifier = Modifier.heightIn(min = 48.dp).testTag("gate_confirm_arrival_button")
            ) { Text("POTWIERDŹ RAMPĘ", fontWeight = FontWeight.Black) }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GateCreateDeliveryDialog(
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    initialModeFilter: GateDeliveryModeFilter,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        reference: String,
        kind: GateDeliveryKind,
        supplier: String,
        plannedUnits: Int,
        grossWeightKg: Double?,
        alley: String,
        notes: String,
        plannedAt: Long?,
        ramp: String?,
        slotStartTime: Long?,
        slotEndTime: Long?,
        principal: String,
        bookingRef: String,
        fileHbl: String,
        shipper: String,
        consignee: String,
        etd: String,
        originKind: String,
        adrUnCode: String?,
        sealNumbers: String
    ) -> Unit
) {
    var kind by remember(initialModeFilter) {
        mutableStateOf(
            if (initialModeFilter == GateDeliveryModeFilter.IMPORT_DEVANNING) GateDeliveryKind.IMPORT else GateDeliveryKind.EXPORT
        )
    }
    var reference by remember { mutableStateOf("") }
    var principal by remember { mutableStateOf("") }
    var bookingRef by remember { mutableStateOf("") }
    var fileHbl by remember { mutableStateOf("") }
    var shipper by remember { mutableStateOf("") }
    var consignee by remember { mutableStateOf("") }
    var etd by remember { mutableStateOf("") }
    var originKind by remember { mutableStateOf("PIERWOTNE") }
    var adrUnCode by remember { mutableStateOf("") }
    var sealNumbers by remember { mutableStateOf("") }
    var supplier by remember { mutableStateOf("") }
    var planned by remember { mutableStateOf("1") }
    var weight by remember { mutableStateOf("") }
    var alley by remember { mutableStateOf("ML-10") }
    var plannedDateText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var slotDayOffset by remember { mutableStateOf<Int?>(null) }
    var slotRamp by remember { mutableStateOf(GATE_STANDARD_RAMPS.first()) }
    var slotWindow by remember { mutableStateOf(GATE_SLOT_WINDOWS[1]) }

    val forecastForCreate = remember(deliveries, dispatches, slotDayOffset) {
        slotDayOffset?.let { offset -> computeForecastSlots(offset, deliveries, dispatches) }.orEmpty()
    }
    val selectedCreateSlotOccupancy = remember(forecastForCreate, slotRamp, slotWindow) {
        forecastForCreate.firstOrNull { it.ramp == slotRamp && it.windowLabel == slotWindow.label }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 10.dp),
            shape = RoundedCornerShape(20.dp),
            color = SurfaceDark,
            border = BorderStroke(1.dp, BorderDark)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("NOWA AWIZACJA / PRZESYŁKA CFS", color = TextPrimary, fontFamily = SpaceGroteskFontFamily, fontWeight = FontWeight.Black, fontSize = 14.sp)
                        Text("Utworzona awizacja pojawi się w zakładce OCZEKUJĄCE.", color = TextMuted, fontSize = 10.5.sp)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Zamknij okno", tint = TextPrimary)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GateChoiceButton("EKSPORT (CFS)", kind == GateDeliveryKind.EXPORT, Modifier.weight(1f), SegmentEmerald) {
                            kind = GateDeliveryKind.EXPORT
                        }
                        GateChoiceButton("ROZFORMOWANIE IMP.", kind == GateDeliveryKind.IMPORT, Modifier.weight(1f), SegmentViolet) {
                            kind = GateDeliveryKind.IMPORT
                        }
                    }
                    GateTextField(reference, { reference = it }, "Numer przesyłki / awizacji *", testTagName = "gate_delivery_ref_input")
                    GateTextField(principal, { principal = it }, "Zleceniodawca (Spedycja / Klient)")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GateTextField(bookingRef, { bookingRef = it }, "Booking", Modifier.weight(1f))
                        GateTextField(fileHbl, { fileHbl = it }, "File / HBL", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GateTextField(shipper, { shipper = it }, "Nadawca", Modifier.weight(1f))
                        GateTextField(consignee, { consignee = it }, "Odbiorca", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GateTextField(etd, { etd = it }, "ETD (opcj.)", Modifier.weight(1f))
                        GateTextField(
                            value = adrUnCode,
                            onValueChange = { adrUnCode = it.filter(Char::isDigit).take(4) },
                            label = "UN ADR (4 cyfry, opcj.)",
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GateChoiceButton("PIERWOTNE", originKind == "PIERWOTNE", Modifier.weight(1f), ButtonPrimaryBg) { originKind = "PIERWOTNE" }
                        GateChoiceButton("OBCE", originKind == "OBCE", Modifier.weight(1f), SegmentAmber) { originKind = "OBCE" }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GateTextField(supplier, { supplier = it }, "Przewoźnik / Transport", Modifier.weight(1f))
                        GateTextField(sealNumbers, { sealNumbers = it }, "Plomby (opcj.)", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GateTextField(
                            value = planned,
                            onValueChange = { planned = it.filter(Char::isDigit) },
                            label = "Deklarowana ilość (szt.)",
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        GateTextField(
                            value = weight,
                            onValueChange = { weight = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                            label = "Waga brutto (kg)",
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                    GateTextField(
                        value = alley,
                        onValueChange = { alley = it.uppercase() },
                        label = "Alejka / Strefa kontenerowa (np. ML-10) *",
                        testTagName = "gate_delivery_alley_input"
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        GATE_STANDARD_ALLEYS.forEach { presetAlley ->
                            val sel = alley.equals(presetAlley, ignoreCase = true)
                            FilterChip(
                                selected = sel,
                                onClick = { alley = presetAlley },
                                label = { Text(presetAlley, fontSize = 10.sp, fontWeight = FontWeight.SemiBold) },
                                colors = gateMonochromeChipColors(),
                                border = gateMonochromeChipBorder(sel),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    Text("Okno czasowe rampy (Forecast E-Bramy):", color = ChromeSilver, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(selected = slotDayOffset == null, onClick = { slotDayOffset = null }, label = { Text("Bez slotu", fontSize = 10.sp) }, colors = gateMonochromeChipColors(), border = gateMonochromeChipBorder(slotDayOffset == null), modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = slotDayOffset == 0, onClick = { slotDayOffset = 0 }, label = { Text("Dziś", fontSize = 10.sp) }, colors = gateMonochromeChipColors(), border = gateMonochromeChipBorder(slotDayOffset == 0), modifier = Modifier.heightIn(min = 48.dp))
                        FilterChip(selected = slotDayOffset == 1, onClick = { slotDayOffset = 1 }, label = { Text("Jutro", fontSize = 10.sp) }, colors = gateMonochromeChipColors(), border = gateMonochromeChipBorder(slotDayOffset == 1), modifier = Modifier.heightIn(min = 48.dp))
                    }
                    if (slotDayOffset != null) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            GATE_STANDARD_RAMPS.forEach { r ->
                                val occ = forecastForCreate.firstOrNull { it.ramp == r && it.windowLabel == slotWindow.label }
                                val isBusy = occ != null && !occ.isFree
                                val sel = slotRamp == r
                                FilterChip(
                                    selected = sel,
                                    onClick = { slotRamp = r },
                                    label = { Text(if (isBusy) "$r (zaj.)" else r, fontSize = 10.sp, color = if (isBusy && !sel) MicroStatusError else if (sel) OnNeonInk else TextPrimary) },
                                    colors = gateMonochromeChipColors(),
                                    border = gateMonochromeChipBorder(sel),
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
                                val windowPeak = forecastForCreate.firstOrNull { it.windowLabel == w.label }?.isPeakHour == true
                                val sel = slotWindow == w
                                FilterChip(
                                    selected = sel,
                                    onClick = { slotWindow = w },
                                    label = { Text(if (windowPeak) "${w.label} ★" else w.label, fontSize = 10.sp) },
                                    colors = gateMonochromeChipColors(),
                                    border = gateMonochromeChipBorder(sel),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                        if (selectedCreateSlotOccupancy != null && !selectedCreateSlotOccupancy.isFree) {
                            Text(
                                text = "Rampa $slotRamp w oknie ${slotWindow.label} zajęta przez ${selectedCreateSlotOccupancy.occupiedByRef}.",
                                color = MicroStatusError,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    GateTextField(
                        value = plannedDateText,
                        onValueChange = { plannedDateText = it },
                        label = "Planowana data/godz. (opcj., np. 30.11.2026 14:00)"
                    )
                    GateTextField(notes, { notes = it }, "Uwagi operacyjne (opcjonalnie)", singleLine = false)
                }

                val slotConflict = slotDayOffset != null && selectedCreateSlotOccupancy != null && !selectedCreateSlotOccupancy.isFree
                val invalidAdr = adrUnCode.isNotBlank() && adrUnCode.length != 4
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier.weight(0.4f).height(48.dp)
                    ) {
                        Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    Button(
                        enabled = !busy && reference.isNotBlank() && alley.isNotBlank() && !slotConflict && !invalidAdr,
                        onClick = {
                            val bounds = slotDayOffset?.let { slotBoundsForDay(it, slotWindow) }
                            val parsedPlannedAt = parsePlannedDateMillis(plannedDateText) ?: bounds?.first
                            onSave(
                                reference,
                                kind,
                                supplier,
                                planned.toIntOrNull() ?: 0,
                                weight.replace(',', '.').toDoubleOrNull(),
                                alley,
                                notes,
                                parsedPlannedAt,
                                if (bounds != null) slotRamp else null,
                                bounds?.first,
                                bounds?.second,
                                principal,
                                bookingRef,
                                fileHbl,
                                shipper,
                                consignee,
                                etd,
                                originKind,
                                adrUnCode.takeIf { it.length == 4 },
                                sealNumbers
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                        modifier = Modifier
                            .weight(0.6f)
                            .height(48.dp)
                            .testTag("gate_save_delivery_button")
                    ) {
                        Text("ZAPISZ AWIZACJĘ", fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GateAssignDeliverySlotDialog(
    delivery: GateDelivery,
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    onDismiss: () -> Unit,
    onConfirm: (ramp: String, slotStartTime: Long, slotEndTime: Long) -> Unit
) {
    var dayOffset by remember { mutableIntStateOf(0) }
    var selectedRamp by remember { mutableStateOf(delivery.ramp?.takeIf { it in GATE_STANDARD_RAMPS } ?: GATE_STANDARD_RAMPS.first()) }
    var selectedWindow by remember { mutableStateOf(GATE_SLOT_WINDOWS[1]) }

    val forecast = remember(deliveries, dispatches, dayOffset) {
        computeForecastSlots(dayOffset, deliveries, dispatches)
    }
    val occupancy = remember(forecast, selectedRamp, selectedWindow) {
        forecast.firstOrNull { it.ramp == selectedRamp && it.windowLabel == selectedWindow.label }
    }
    val hasConflict = occupancy != null && !occupancy.isFree && occupancy.occupiedByRef != delivery.reference

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp),
        title = { Text("SLOT RAMPY • ${delivery.reference}", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateChoiceButton("DZIŚ", dayOffset == 0, Modifier.weight(1f), ButtonPrimaryBg) { dayOffset = 0 }
                    GateChoiceButton("JUTRO", dayOffset == 1, Modifier.weight(1f), SegmentViolet) { dayOffset = 1 }
                }
                Text("Rampa:", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GATE_STANDARD_RAMPS.forEach { r ->
                        val occ = forecast.firstOrNull { it.ramp == r && it.windowLabel == selectedWindow.label }
                        val busyOther = occ != null && !occ.isFree && occ.occupiedByRef != delivery.reference
                        val rampSel = selectedRamp == r
                        FilterChip(
                            selected = rampSel,
                            onClick = { selectedRamp = r },
                            label = {
                                Text(
                                    if (busyOther) "$r (zaj.)" else r,
                                    fontSize = 10.sp,
                                    color = if (rampSel) OnNeonInk else if (busyOther) MicroStatusError else TextPrimary
                                )
                            },
                            colors = gateMonochromeChipColors(),
                            border = gateMonochromeChipBorder(rampSel),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Text("Okno czasowe:", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GATE_SLOT_WINDOWS.forEach { w ->
                        val peak = forecast.firstOrNull { it.windowLabel == w.label }?.isPeakHour == true
                        FilterChip(
                            selected = selectedWindow == w,
                            onClick = { selectedWindow = w },
                            label = { Text(if (peak) "${w.label} ★" else w.label, fontSize = 10.sp) },
                            colors = gateMonochromeChipColors(),
                            border = gateMonochromeChipBorder(selectedWindow == w),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                if (hasConflict) {
                    Text("Konflikt: rampa zajęta przez ${occupancy.occupiedByRef}.", color = MicroStatusError, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !hasConflict,
                onClick = {
                    val (sStart, sEnd) = slotBoundsForDay(dayOffset, selectedWindow)
                    onConfirm(selectedRamp, sStart, sEnd)
                },
                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                modifier = Modifier.height(48.dp)
            ) { Text("REZERWUJ SLOT", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
            }
        }
    )
}

internal fun parsePlannedDateMillis(input: String): Long? {
    val clean = input.trim()
    if (clean.isBlank()) return null
    val patterns = listOf("dd.MM.yyyy HH:mm", "yyyy-MM-dd HH:mm", "dd.MM.yyyy")
    for (pattern in patterns) {
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.getDefault()).apply { isLenient = false }.parse(clean)?.time
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return null
}
