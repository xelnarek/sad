package com.example.gate

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.components.uhdAmbientBackdrop
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.*

internal enum class GateDossierSubTab(val label: String) {
    INFO("KARTOTEKA"),
    UNITS("PALETY"),
    PHOTOS("ZDJĘCIA")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GateDeliveryDossierModal(
    delivery: GateDelivery,
    units: List<GateUnit>,
    allUnits: List<GateUnit> = units,
    photos: List<GatePhoto>,
    dispatches: List<GateDispatch>,
    transports: List<GateTransportVisit>,
    deliveries: List<GateDelivery>,
    initialTab: GateDossierSubTab = GateDossierSubTab.INFO,
    openAddUnitExpanded: Boolean = false,
    canReceive: Boolean,
    canEditDossier: Boolean = canReceive,
    canModifyBlock: Boolean,
    canDeleteDelivery: Boolean,
    busy: Boolean,
    scannedCodeInput: String,
    onScannedCodeConsumed: () -> Unit,
    onConfirmArrival: (deliveryId: String, ramp: String) -> Unit,
    onAssignDeliverySlot: (deliveryId: String, ramp: String, slotStartTime: Long, slotEndTime: Long) -> Unit,
    onCloseDelivery: (deliveryId: String) -> Unit,
    onDeleteDelivery: (GateDelivery) -> Unit,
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
    onDeleteUnit: (unitId: String, allowForce: Boolean) -> Unit,
    onBlockUnit: (GateUnit) -> Unit,
    onUnblockUnit: (GateUnit) -> Unit,
    onScanUnitCode: () -> Unit,
    onPhotoTileClick: (GatePhotoCategory) -> Unit,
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
    onDismiss: () -> Unit
) {
    var activeTab by remember(delivery.id, initialTab) { mutableStateOf(initialTab) }
    var ramp by remember(delivery.id, delivery.ramp) { mutableStateOf(delivery.ramp.orEmpty()) }
    var showAddPalletForm by remember(delivery.id, openAddUnitExpanded) {
        mutableStateOf(openAddUnitExpanded || units.isEmpty())
    }
    var unitCode by remember(delivery.id) { mutableStateOf("") }
    var unitType by remember(delivery.id) { mutableStateOf("PALETA") }
    var length by remember(delivery.id) { mutableStateOf("") }
    var width by remember(delivery.id) { mutableStateOf("") }
    var height by remember(delivery.id) { mutableStateOf("") }
    var unitOrigin by remember(delivery.id) { mutableStateOf("OBCE") }
    var unitPackageCount by remember(delivery.id) { mutableStateOf("1") }
    var unitWeight by remember(delivery.id) { mutableStateOf("") }
    var unitLocation by remember(delivery.id, delivery.alley) { mutableStateOf(delivery.alley) }
    var unitSeal by remember(delivery.id) { mutableStateOf("") }

    var showCloseDialog by remember { mutableStateOf(false) }
    var showSlotDialog by remember { mutableStateOf(false) }
    var showDeleteDeliveryDialog by remember { mutableStateOf(false) }
    var pendingDeleteUnit by remember { mutableStateOf<GateUnit?>(null) }

    LaunchedEffect(scannedCodeInput) {
        if (scannedCodeInput.isNotBlank()) {
            unitCode = scannedCodeInput
            activeTab = GateDossierSubTab.UNITS
            showAddPalletForm = true
            onScannedCodeConsumed()
        }
    }

    val isClosed = delivery.closedAt != null
    val segment = deliveryWorkSegment(delivery)
    val accent = when {
        delivery.reportSentAt != null -> TextPrimary
        segment == GateWorkSegment.ARCHIVE -> TextSecondary
        segment == GateWorkSegment.RECEIVED -> MicroStatusLive
        else -> MicroStatusWarning
    }
    val statusText = when {
        delivery.reportSentAt != null -> "RAPORT 100%"
        isClosed -> "ZAMKNIĘTA"
        delivery.arrivedAt != null -> "PRZYJĘTE • ${delivery.ramp ?: "—"}"
        else -> "OCZEKUJE"
    }

    val logisticsPackage = remember(delivery, deliveries, allUnits, units, dispatches, transports) {
        resolvePackageForDelivery(
            delivery = delivery,
            deliveries = deliveries,
            allUnits = if (allUnits.isNotEmpty()) allUnits else units,
            dispatches = dispatches,
            transports = transports
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = DarkBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .uhdAmbientBackdrop(primaryGlow = ChromePlatinum, secondaryGlow = ChromeSilver)
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Sticky Full-Screen Dossier Top Bar (full-width meta line prevents "Str..." truncation)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = 4.dp,
                            shape = RoundedCornerShape(14.dp),
                            ambientColor = Color.Black.copy(alpha = 0.28f),
                            spotColor = Color.Black.copy(alpha = 0.34f)
                        )
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceDark)
                        .border(1.dp, BorderDark, RoundedCornerShape(14.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, BorderLight),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = SurfaceVariantDark,
                                contentColor = ChromePlatinum
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("gate_dossier_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wróć do listy", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("LISTA", fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }

                        Text(
                            text = "${if (delivery.kind == GateDeliveryKind.EXPORT) "EKSPORT" else "IMPORT"} • ${delivery.reference}",
                            color = TextPrimary,
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        if (canDeleteDelivery) {
                            IconButton(
                                enabled = !busy,
                                onClick = { showDeleteDeliveryDialog = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("gate_delete_selected_delivery_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Usuń przesyłkę ${delivery.reference}",
                                    tint = MicroStatusError,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Czas: ${formatHandlingDuration(delivery.arrivedAt ?: delivery.createdAt, delivery.closedAt)} • Strefa: ${delivery.alley}",
                            color = TextSecondary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        GateStatusBadge(text = statusText, color = accent)
                    }
                }

                // 3-Tab Sub-Menu Inside Dossier
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = 3.dp,
                            shape = RoundedCornerShape(12.dp),
                            ambientColor = Color.Black.copy(alpha = 0.25f),
                            spotColor = Color.Black.copy(alpha = 0.30f)
                        )
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceInput)
                        .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val tabs = listOf(
                        Triple(GateDossierSubTab.INFO, "KARTOTEKA", "gate_dossier_tab_info"),
                        Triple(GateDossierSubTab.UNITS, "PALETY (${units.size})", "gate_dossier_tab_units"),
                        Triple(GateDossierSubTab.PHOTOS, "ZDJĘCIA (${photos.size})", "gate_dossier_tab_photos")
                    )
                    tabs.forEach { (tab, label, tag) ->
                        val selected = activeTab == tab
                        val bg by animateColorAsState(if (selected) SurfaceVariantDark else Color.Transparent, tween(160), label = "dosTabBg_${tab.name}")
                        val fg by animateColorAsState(if (selected) TextPrimary else TextSecondary, tween(160), label = "dosTabFg_${tab.name}")
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(bg)
                                .then(if (selected) Modifier.border(1.dp, BorderActive, RoundedCornerShape(9.dp)) else Modifier)
                                .clickable { activeTab = tab }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                .testTag(tag),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = fg,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(90)) },
                    modifier = Modifier.weight(1f),
                    label = "dossierSubTabBody"
                ) { currentSubTab ->
                    when (currentSubTab) {
                        GateDossierSubTab.INFO -> LazyColumn(
                            modifier = Modifier.fillMaxSize().imePadding(),
                            contentPadding = PaddingValues(bottom = 32.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Arrival / Ramp Strip + Linked Vehicles & Dispatches
                            item(key = "dossier_ramp_and_links") {
                                GateStatusAccentCard(accent = accent, isArchiveMuted = isClosed) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (delivery.arrivedAt == null) "PODSTAWIENIE NA RAMPĘ" else "PODSTAWIONO • RAMPA ${delivery.ramp ?: "—"}",
                                            color = accent,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        if (delivery.slotStartTime != null) {
                                            Text(
                                                text = formatSlotRange(delivery.slotStartTime, delivery.slotEndTime),
                                                color = ChromeSilver,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    if (canEditDossier && !isClosed) {
                                        OutlinedButton(
                                            onClick = { showSlotDialog = true },
                                            enabled = !busy,
                                            border = BorderStroke(1.dp, BorderLight),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("gate_assign_delivery_slot_btn")
                                        ) {
                                            Icon(Icons.Filled.Schedule, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = if (delivery.slotStartTime != null) "ZMIEŃ OKNO CZASOWE RAMPY" else "ZAREZERWUJ SLOT RAMPY (E-BRAMA)",
                                                color = ChromePlatinum,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.5.sp
                                            )
                                        }
                                    }

                                    if (delivery.arrivedAt == null) {
                                        Text(
                                            "Potwierdź podstawienie auta na rampę (automatycznie przestawi powiązany pojazd z bramy na rampę i odblokuje palety/zdjęcia).",
                                            color = TextSecondary,
                                            fontSize = 11.sp
                                        )
                                        if (canReceive && !isClosed) {
                                            FlowRow(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                GATE_STANDARD_RAMPS.forEach { presetRamp ->
                                                    val rampSelected = ramp.equals(presetRamp, ignoreCase = true)
                                                    FilterChip(
                                                        selected = rampSelected,
                                                        onClick = { ramp = presetRamp },
                                                        label = { Text(presetRamp, fontWeight = FontWeight.Bold, fontSize = 10.5.sp) },
                                                        colors = gateMonochromeChipColors(),
                                                        border = gateMonochromeChipBorder(rampSelected),
                                                        modifier = Modifier.heightIn(min = 48.dp)
                                                    )
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                GateTextField(
                                                    value = ramp,
                                                    onValueChange = { ramp = it },
                                                    label = "Numer rampy",
                                                    modifier = Modifier.weight(1f),
                                                    testTagName = "gate_ramp_input"
                                                )
                                                Button(
                                                    enabled = !busy && ramp.isNotBlank(),
                                                    onClick = { onConfirmArrival(delivery.id, ramp) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                                                    modifier = Modifier
                                                        .height(52.dp)
                                                        .testTag("gate_confirm_arrival_button")
                                                ) {
                                                    Text("POTWIERDŹ", fontWeight = FontWeight.Black, fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    } else {
                                        Text(
                                            "Przyjęto na magazyn: ${formatGateDateTime(delivery.arrivedAt)}",
                                            color = TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }

                            item(key = "dossier_logistics_package") {
                                val stagingUnits = remember(units) {
                                    units.filter { it.state == GateUnitState.IN_STAGING }
                                }
                                GateLogisticsPackageCard(
                                    pkg = logisticsPackage,
                                    currentFocus = GateLogisticsCurrentFocus.DELIVERY,
                                    canModify = canReceive && !isClosed,
                                    onOpenTransport = { visit -> onOpenLinkedTransport(visit) },
                                    onOpenDispatch = { disp -> onOpenLinkedDispatch(disp) },
                                    onCreateTransportForPackage = {
                                        onCreateTransportForPackage(
                                            GateTransportPrefill(
                                                licensePlate = logisticsPackage.effectivePlate.orEmpty(),
                                                carrier = logisticsPackage.effectiveCarrier.orEmpty(),
                                                referenceNumber = delivery.bookingRef.ifBlank { delivery.reference },
                                                deliveryId = delivery.id,
                                                dispatchId = logisticsPackage.dispatch?.id
                                            )
                                        )
                                    },
                                    onCreateDispatchForPackage = if (stagingUnits.isNotEmpty()) {
                                        {
                                            onCreateDispatchForPackage(
                                                GateDispatchPrefill(
                                                    reference = "WYD-${delivery.reference}",
                                                    vehicle = logisticsPackage.effectivePlate.orEmpty(),
                                                    carrier = logisticsPackage.effectiveCarrier.orEmpty(),
                                                    codesText = stagingUnits.joinToString(", ") { it.externalCode },
                                                    ramp = logisticsPackage.effectiveRamp
                                                )
                                            )
                                        }
                                    } else null,
                                    onConfirmSuggestedLinks = onConfirmSuggestedLinks
                                )
                            }

                            // Dossier + 9 Action Tiles
                            item(key = "dossier_details_grid") {
                                GateShipmentDossierAndNavSection(
                                    delivery = delivery,
                                    units = units,
                                    photos = photos,
                                    dispatches = dispatches,
                                    canEdit = canReceive,
                                    canEditDossier = canEditDossier,
                                    busy = busy,
                                    onEditDossier = { onOpenEditDossier(delivery) },
                                    onPhotoTileClick = onPhotoTileClick,
                                    onOpenAdminReport = { onOpenAdminReport(delivery) },
                                    onOpenCirReport = { onOpenCirReport(delivery) },
                                    onFocusAddPallet = {
                                        activeTab = GateDossierSubTab.UNITS
                                        showAddPalletForm = true
                                    },
                                    onOpenAdrDialog = { onOpenAdrDialog(delivery) },
                                    onOpenRelocateDialog = { onOpenRelocateDialog(delivery) },
                                    onPreviewPhoto = onPreviewPhoto
                                )
                            }

                            // Close Delivery CTA / Completed footer
                            item(key = "dossier_close_action") {
                                if (canReceive && !isClosed && delivery.arrivedAt != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        GateQuickActionButton(
                                            label = "ZAMKNIJ PRZYJĘCIE",
                                            accent = ChromePlatinum,
                                            icon = Icons.Filled.Lock,
                                            enabled = !busy,
                                            modifier = Modifier.weight(1f),
                                            testTagName = "gate_close_delivery_button",
                                            onClick = { showCloseDialog = true }
                                        )
                                        if (delivery.kind == GateDeliveryKind.EXPORT && delivery.reportSentAt == null) {
                                            GateQuickActionButton(
                                                label = "RAPORT 100%",
                                                accent = ButtonPrimaryBg,
                                                icon = Icons.Filled.Verified,
                                                filled = true,
                                                enabled = !busy,
                                                modifier = Modifier.weight(1f),
                                                onClick = { onOpenAdminReport(delivery) }
                                            )
                                        }
                                    }
                                } else if (delivery.closedAt != null) {
                                    GateStatusAccentCard(accent = if (delivery.reportSentAt != null) TextPrimary else TextSecondary, isArchiveMuted = true) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                            Text(
                                                text = "Obsługa zakończona ${formatGateDateTime(delivery.closedAt)}",
                                                color = TextSecondary,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (delivery.kind == GateDeliveryKind.EXPORT && delivery.reportSentAt == null && canEditDossier) {
                                                GateQuickActionButton(
                                                    label = "WYŚLIJ 100%",
                                                    accent = ButtonPrimaryBg,
                                                    filled = true,
                                                    onClick = { onOpenAdminReport(delivery) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        GateDossierSubTab.UNITS -> LazyColumn(
                            modifier = Modifier.fillMaxSize().imePadding(),
                            contentPadding = PaddingValues(bottom = 32.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (canReceive && !isClosed) {
                                item(key = "dossier_units_header_bar") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "PALETY / OPAKOWANIA (${units.size}/${delivery.plannedUnits})",
                                                color = ChromePlatinum,
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Text("1 kod E-Bramy = 1 paleta lub karton", color = TextMuted, fontSize = 10.sp)
                                        }
                                        if (delivery.arrivedAt != null) {
                                            GateQuickActionButton(
                                                label = if (showAddPalletForm) "ZWIŃ FORMULARZ" else "+ DODAJ PALETĘ",
                                                accent = ButtonPrimaryBg,
                                                filled = !showAddPalletForm,
                                                onClick = { showAddPalletForm = !showAddPalletForm }
                                            )
                                        }
                                    }
                                }

                                if (delivery.arrivedAt == null) {
                                    item(key = "dossier_units_need_ramp") {
                                        GateStatusAccentCard(accent = MicroStatusWarning) {
                                            Text(
                                                "Przesyłka jest w segmencie OCZEKUJĄCE. Potwierdź podstawienie na rampę w zakładce KARTOTEKA, aby skanować palety.",
                                                color = TextPrimary,
                                                fontSize = 11.5.sp
                                            )
                                            GateQuickActionButton(
                                                label = "PRZEJDŹ DO PODSTAWIENIA NA RAMPĘ",
                                                accent = ButtonPrimaryBg,
                                                filled = true,
                                                onClick = { activeTab = GateDossierSubTab.INFO }
                                            )
                                        }
                                    }
                                } else if (showAddPalletForm) {
                                    item(key = "dossier_add_unit_form") {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(SurfaceDark)
                                                .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                GateTextField(
                                                    value = unitCode,
                                                    onValueChange = { unitCode = it },
                                                    label = "Kod palety / E-Bramy (np. 0001596257)",
                                                    modifier = Modifier.weight(1f),
                                                    testTagName = "gate_unit_code_input"
                                                )
                                                IconButton(
                                                    onClick = onScanUnitCode,
                                                    modifier = Modifier
                                                        .size(50.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(ChromePlatinum)
                                                        .border(1.dp, ChromePlatinum, RoundedCornerShape(12.dp))
                                                        .testTag("gate_scan_unit_code_button")
                                                ) {
                                                    Icon(Icons.Filled.QrCodeScanner, contentDescription = "Skanuj kod E-Bramy aparatem", tint = OnNeonInk)
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                listOf("PALETA", "KARTON", "Brak").forEach { option ->
                                                    GateChoiceButton(
                                                        label = if (option == "Brak") "TYP: BRAK" else option,
                                                        selected = unitType == option,
                                                        modifier = Modifier.weight(1f),
                                                        accent = ChromePlatinum
                                                    ) { unitType = option }
                                                }
                                            }
                                            Column(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                GATE_UNIT_PRESETS.chunked(2).forEach { pair ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        pair.forEach { preset ->
                                                            val lenInt = preset.lengthCm.toInt().toString()
                                                            val widInt = preset.widthCm.toInt().toString()
                                                            val heiInt = preset.heightCm.toInt().toString()
                                                            val isChosen = unitType == preset.unitType && length == lenInt && width == widInt && height == heiInt
                                                            Box(
                                                                modifier = Modifier
                                                                    .weight(1f)
                                                                    .heightIn(min = 48.dp)
                                                                    .clip(RoundedCornerShape(10.dp))
                                                                    .background(if (isChosen) SurfaceCardHighlight else SurfaceInput)
                                                                    .border(
                                                                        width = if (isChosen) 1.5.dp else 1.dp,
                                                                        color = if (isChosen) ChromePlatinum else BorderDark,
                                                                        shape = RoundedCornerShape(10.dp)
                                                                    )
                                                                    .clickable {
                                                                        unitType = preset.unitType
                                                                        length = lenInt
                                                                        width = widInt
                                                                        height = heiInt
                                                                    }
                                                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Text(
                                                                    text = preset.label,
                                                                    color = if (isChosen) TextPrimary else TextSecondary,
                                                                    fontSize = 11.sp,
                                                                    fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                GateTextField(
                                                    length,
                                                    { length = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                                                    "Dł. cm",
                                                    Modifier.weight(1f),
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                                )
                                                GateTextField(
                                                    width,
                                                    { width = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                                                    "Szer. cm",
                                                    Modifier.weight(1f),
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                                )
                                                GateTextField(
                                                    height,
                                                    { height = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                                                    "Wys. cm",
                                                    Modifier.weight(1f),
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                GateTextField(
                                                    value = unitPackageCount,
                                                    onValueChange = { unitPackageCount = it.filter(Char::isDigit) },
                                                    label = "Ilość opakowań",
                                                    modifier = Modifier.weight(1f),
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                                )
                                                GateTextField(
                                                    value = unitWeight,
                                                    onValueChange = { unitWeight = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                                                    label = "Waga brutto (kg)",
                                                    modifier = Modifier.weight(1f),
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                GateTextField(
                                                    value = unitLocation,
                                                    onValueChange = { unitLocation = it.uppercase() },
                                                    label = "Lokacja (np. ML-10)",
                                                    modifier = Modifier.weight(1f)
                                                )
                                                GateTextField(
                                                    value = unitSeal,
                                                    onValueChange = { unitSeal = it },
                                                    label = "Plomba (opcj.)",
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                GateChoiceButton("POCH.: OBCE", unitOrigin == "OBCE", Modifier.weight(1f), ChromePlatinum) { unitOrigin = "OBCE" }
                                                GateChoiceButton("POCH.: PIERWOTNE", unitOrigin == "PIERWOTNE", Modifier.weight(1f), ChromePlatinum) { unitOrigin = "PIERWOTNE" }
                                            }
                                            val missingFields = buildList {
                                                if (unitCode.isBlank()) add("kod palety")
                                                if (unitWeight.isBlank()) add("waga brutto")
                                            }
                                            if (missingFields.isNotEmpty()) {
                                                Text(
                                                    text = if (unitCode.isBlank()) {
                                                        "Wymagane: ${missingFields.joinToString(", ")}"
                                                    } else {
                                                        "Zalecane: waga brutto (możesz już zapisać)"
                                                    },
                                                    color = if (unitCode.isBlank()) MicroStatusWarning else TextMuted,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.padding(top = 2.dp)
                                                )
                                            }
                                            Button(
                                                enabled = !busy && unitCode.isNotBlank(),
                                                onClick = {
                                                    onAddUnit(
                                                        delivery.id,
                                                        unitCode,
                                                        unitType,
                                                        length.replace(',', '.').toDoubleOrNull(),
                                                        width.replace(',', '.').toDoubleOrNull(),
                                                        height.replace(',', '.').toDoubleOrNull(),
                                                        unitOrigin,
                                                        unitPackageCount.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                                                        unitWeight.replace(',', '.').toDoubleOrNull(),
                                                        unitLocation.ifBlank { delivery.alley },
                                                        unitSeal.trim().ifBlank { null }
                                                    )
                                                    unitCode = ""
                                                    length = ""
                                                    width = ""
                                                    height = ""
                                                    unitWeight = ""
                                                    unitSeal = ""
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = ChromePlatinum,
                                                    contentColor = OnNeonInk,
                                                    disabledContainerColor = SurfaceCardHighlight,
                                                    disabledContentColor = TextMuted
                                                ),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(48.dp)
                                                    .testTag("gate_add_unit_button")
                                            ) {
                                                Text("ZAREJESTRUJ PALETĘ / OPAKOWANIE", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                                            }
                                        }
                                    }
                                }
                            }

                            if (units.isEmpty()) {
                                item(key = "dossier_units_empty") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .uhdGlassSurface(shape = RoundedCornerShape(14.dp), accentColor = BorderDark)
                                            .padding(16.dp)
                                    ) {
                                        Text("Brak zarejestrowanych palet / opakowań dla tej przesyłki.", color = TextSecondary, fontSize = 12.sp)
                                    }
                                }
                            } else {
                                items(units, key = { it.id }) { u ->
                                    GateCfsPalletUnitCard(
                                        unit = u,
                                        delivery = delivery,
                                        canEdit = canReceive,
                                        canModifyBlock = canModifyBlock,
                                        canForceDelete = canDeleteDelivery,
                                        isDeliveryClosed = isClosed,
                                        onInspectUnit = { onInspectUnit(u) },
                                        onOpenSealDialog = { onOpenUnitSealDialog(u) },
                                        onPrintLabel = { onPrintUnitLabel(u, delivery) },
                                        onToggleBlock = { if (u.state == GateUnitState.BLOCKED) onUnblockUnit(u) else onBlockUnit(u) },
                                        onRemoveStagingUnit = { pendingDeleteUnit = u }
                                    )
                                }
                            }
                        }

                        GateDossierSubTab.PHOTOS -> LazyColumn(
                            modifier = Modifier.fillMaxSize().imePadding(),
                            contentPadding = PaddingValues(bottom = 32.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item(key = "dossier_photo_actions") {
                                GateStatusAccentCard(accent = ChromePlatinum) {
                                    Text("KATEGORIE DOKUMENTACJI ZDJĘCIOWEJ", color = ChromePlatinum, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                    val canAddPhoto = canReceive && !isClosed && delivery.arrivedAt != null
                                    if (!canAddPhoto) {
                                        Text(
                                            text = if (isClosed) "Przesyłka zamknięta — podgląd archiwalny zdjęć." else "Potwierdź podstawienie na rampę, aby dodawać zdjęcia.",
                                            color = TextMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                    GatePhotoCategory.entries.chunked(2).forEach { pair ->
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            pair.forEach { cat ->
                                                val count = photos.count { it.category == cat }
                                                val hasPhoto = count > 0
                                                val tileEnabled = !busy && (canAddPhoto || hasPhoto)
                                                val ratioLabel = if (hasPhoto) "$count/$count" else "0/1"
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 60.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(if (hasPhoto) SurfaceDarkElevated else SurfaceDark)
                                                        .border(1.dp, if (hasPhoto) BorderLight else BorderDark, RoundedCornerShape(12.dp))
                                                        .clickable(enabled = tileEnabled) { onPhotoTileClick(cat) }
                                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                                    verticalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.CameraAlt,
                                                            contentDescription = null,
                                                            tint = if (tileEnabled) TextPrimary else TextMuted,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(999.dp))
                                                                .background(SurfaceInput)
                                                                .border(1.dp, BorderDark, RoundedCornerShape(999.dp))
                                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                                        ) {
                                                            if (hasPhoto) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .size(6.dp)
                                                                        .background(MicroStatusLive, CircleShape)
                                                                )
                                                            }
                                                            Text(
                                                                text = ratioLabel,
                                                                color = if (hasPhoto) TextPrimary else TextMuted,
                                                                fontFamily = JetBrainsMonoFontFamily,
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    }
                                                    Spacer(Modifier.height(6.dp))
                                                    Text(
                                                        text = cat.label,
                                                        color = if (tileEnabled) TextPrimary else TextMuted,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }

                            if (photos.isEmpty()) {
                                item(key = "dossier_photos_empty") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .uhdGlassSurface(shape = RoundedCornerShape(14.dp), accentColor = BorderDark)
                                            .padding(16.dp)
                                    ) {
                                        Text("Brak dodanych zdjęć dla tej przesyłki.", color = TextSecondary, fontSize = 12.sp)
                                    }
                                }
                            } else {
                                items(photos.chunked(2), key = { row -> row.joinToString("_") { it.id } }) { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        pair.forEach { photo ->
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(SurfaceDark)
                                                    .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                                                    .clickable { onPreviewPhoto(photo) }
                                                    .padding(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                GatePhotoThumbnail(
                                                    photo = photo,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(120.dp),
                                                    onClick = { onPreviewPhoto(photo) }
                                                )
                                                Text(
                                                    text = photo.category.label,
                                                    color = ChromePlatinum,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${photo.syncStatus.name} • ${formatGateTimeShort(photo.createdAt)}",
                                                    color = TextMuted,
                                                    fontSize = 9.5.sp,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCloseDialog) {
        val diff = delivery.actualUnits - delivery.plannedUnits
        AlertDialog(
            onDismissRequest = { showCloseDialog = false },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp),
            title = { Text("ZAMKNĄĆ PRZESYŁKĘ?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Przesyłka ${delivery.reference}: przyjęto ${delivery.actualUnits} z ${delivery.plannedUnits} deklarowanych jednostek.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    if (diff != 0) {
                        Text(
                            "Uwaga: wykryto rozbieżność ilościową (${if (diff > 0) "+$diff" else "$diff"} szt.).",
                            color = MicroStatusWarning,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (delivery.kind == GateDeliveryKind.EXPORT && delivery.reportSentAt == null) {
                        Text(
                            "Pamiętaj: po zamknięciu wyślij jeszcze 'Dane raportu (100%)' do administracji / klienta, aby usunąć alert EX.",
                            color = ChromeSilver,
                            fontSize = 11.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCloseDialog = false
                        onCloseDelivery(delivery.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ChromePlatinum, contentColor = OnNeonInk),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("POTWIERDŹ ZAMKNIĘCIE", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCloseDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold) }
            }
        )
    }

    if (showSlotDialog) {
        GateAssignDeliverySlotDialog(
            delivery = delivery,
            deliveries = deliveries,
            dispatches = dispatches,
            onDismiss = { showSlotDialog = false },
            onConfirm = { chosenRamp, sStart, sEnd ->
                showSlotDialog = false
                onAssignDeliverySlot(delivery.id, chosenRamp, sStart, sEnd)
            }
        )
    }

    if (showDeleteDeliveryDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDeliveryDialog = false },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp),
            title = {
                Text(
                    text = if (delivery.kind == GateDeliveryKind.IMPORT) "USUNĄĆ IMPORT?" else "USUNĄĆ PRZESYŁKĘ?",
                    color = MicroStatusError,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            },
            text = {
                Text(
                    text = "Usunięcie ${delivery.kind.name} • ${delivery.reference} trwale skasuje również wszystkie powiązane jednostki/palety, zdjęcia (lokalnie i w chmurze) oraz odłączy przypisania wydań.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDeliveryDialog = false
                        onDeleteDelivery(delivery)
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
                    onClick = { showDeleteDeliveryDialog = false },
                    modifier = Modifier.height(48.dp)
                ) { Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold) }
            }
        )
    }

    pendingDeleteUnit?.let { u ->
        AlertDialog(
            onDismissRequest = { pendingDeleteUnit = null },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp),
            title = {
                Text(
                    text = "USUNĄĆ JEDNOSTKĘ ${u.externalCode}?",
                    color = MicroStatusError,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Jednostka ${u.externalCode} (${u.unitType}) zostanie trwale usunięta z przesyłki oraz chmury.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    if (u.state != GateUnitState.IN_STAGING) {
                        Text(
                            text = "Uwaga: obecny status to ${gateUnitStateLabel(u.state)} — usunięcie odłączy ją również od wydania.",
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
                        pendingDeleteUnit = null
                        onDeleteUnit(u.id, canDeleteDelivery)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MicroStatusError.copy(alpha = 0.2f),
                        contentColor = MicroStatusError
                    ),
                    border = BorderStroke(1.dp, MicroStatusError),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("gate_confirm_delete_unit_in_delivery_button")
                ) { Text("USUŃ JEDNOSTKĘ", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteUnit = null },
                    modifier = Modifier.height(48.dp)
                ) { Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold) }
            }
        )
    }
}
