package com.example.gate

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.example.ui.theme.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GateRegistryTab(
    viewMode: GateRegistryViewMode,
    onViewModeChange: (GateRegistryViewMode) -> Unit,
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    allUnits: List<GateUnit>,
    units: List<GateUnit>,
    photosByDelivery: Map<String, List<GatePhoto>>,
    searchQuery: String,
    unitFilter: GateUnitFilter,
    canModifyBlock: Boolean,
    canDeleteUnits: Boolean = false,
    canWipeAll: Boolean = false,
    busy: Boolean,
    zebraIp: String,
    onSearchQueryChange: (String) -> Unit,
    onUnitFilterChange: (GateUnitFilter) -> Unit,
    onScanForSearch: () -> Unit,
    onInspectUnit: (GateUnit) -> Unit,
    onSelectDelivery: (GateDelivery) -> Unit,
    onSelectDispatch: (GateDispatch) -> Unit,
    onPreviewPhoto: (GatePhoto) -> Unit,
    onBlockUnit: (GateUnit) -> Unit,
    onUnblockUnit: (GateUnit) -> Unit,
    onDeleteUnit: (GateUnit) -> Unit = {},
    onWipeAllGateData: () -> Unit = {},
    onPrintUnitLabel: (GateUnit, GateDelivery?) -> Unit,
    onOpenPrinterConfig: () -> Unit,
    onExportCsv: () -> Unit,
    onExportPdf: () -> Unit
) {
    val deliveryMap = remember(deliveries) { deliveries.associateBy { it.id } }
    val nowMillis = rememberGateMinuteTickerMillis()
    var pendingDeleteUnit by remember { mutableStateOf<GateUnit?>(null) }
    var showWipeAllDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 3-Way View Switcher: Stany magazynowe | Harmonogram ruchów | Kartoteka E-Bramy
        item(key = "gate_registry_mode_switcher") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceDark)
                        .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GateRegistryViewMode.entries.forEach { mode ->
                        val selected = viewMode == mode
                        val modeAccent = when (mode) {
                            GateRegistryViewMode.STOCK_TABLE -> SegmentViolet
                            GateRegistryViewMode.MOVEMENT_SCHEDULE -> SegmentAmber
                            GateRegistryViewMode.UNIT_CARDS -> SteelAccent
                        }
                        val modeBg by animateColorAsState(
                            targetValue = if (selected) modeAccent.copy(alpha = 0.16f) else Color.Transparent,
                            animationSpec = tween(200, easing = FastOutSlowInEasing),
                            label = "regModeBg_${mode.name}"
                        )
                        val modeBorder by animateColorAsState(
                            targetValue = if (selected) modeAccent else Color.Transparent,
                            animationSpec = tween(200, easing = FastOutSlowInEasing),
                            label = "regModeBorder_${mode.name}"
                        )
                        val modeText by animateColorAsState(
                            targetValue = if (selected) modeAccent else TextSecondary,
                            animationSpec = tween(200),
                            label = "regModeText_${mode.name}"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(modeBg)
                                .border(1.dp, modeBorder, RoundedCornerShape(9.dp))
                                .clickable { onViewModeChange(mode) }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                .testTag("gate_registry_mode_${mode.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                color = modeText,
                                fontSize = 9.5.sp,
                                lineHeight = 12.sp,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Export CSV / PDF / Zebra quick bar available across all views
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = onExportCsv,
                        border = BorderStroke(1.dp, SegmentEmerald.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("gate_export_csv_button")
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, tint = SegmentEmerald, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CSV", color = SegmentEmerald, fontWeight = FontWeight.Bold, fontSize = 10.5.sp)
                    }
                    OutlinedButton(
                        enabled = !busy,
                        onClick = onExportPdf,
                        border = BorderStroke(1.dp, SteelAccent.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("gate_export_pdf_button")
                    ) {
                        Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, tint = SteelAccent, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF", color = SteelAccent, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onOpenPrinterConfig,
                        border = BorderStroke(1.dp, SegmentViolet.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("gate_zebra_config_button")
                    ) {
                        Icon(Icons.Outlined.Print, contentDescription = null, tint = SegmentViolet, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (zebraIp.isNotBlank()) "ZEBRA" else "IP ZEBRA",
                            color = SegmentViolet,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (canWipeAll) {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = { showWipeAllDialog = true },
                        border = BorderStroke(1.dp, MicroStatusError.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MicroStatusError.copy(alpha = 0.08f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("gate_registry_wipe_all_button")
                    ) {
                        Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = MicroStatusError, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("WYCZYŚĆ CAŁĄ BAZĘ GATE (WSZYSTKO)", color = MicroStatusError, fontWeight = FontWeight.ExtraBold, fontSize = 10.5.sp)
                    }
                }
            }
        }

        when (viewMode) {
            GateRegistryViewMode.STOCK_TABLE -> {
                item(key = "gate_stock_table_section") {
                    GateWarehouseStockTable(
                        deliveries = deliveries,
                        allUnits = allUnits,
                        searchQuery = searchQuery,
                        onSearchQueryChange = onSearchQueryChange,
                        onSelectDelivery = onSelectDelivery
                    )
                }
            }

            GateRegistryViewMode.MOVEMENT_SCHEDULE -> {
                item(key = "gate_hourly_schedule_section") {
                    GateHourlyMovementSchedule(
                        deliveries = deliveries,
                        dispatches = dispatches,
                        allUnits = allUnits,
                        onSelectDelivery = onSelectDelivery,
                        onSelectDispatch = onSelectDispatch
                    )
                }
            }

            GateRegistryViewMode.UNIT_CARDS -> {
                item(key = "gate_registry_controls") {
                    Box {
                        GateSectionCard(
                            title = "KARTOTEKA I WYSZUKIWARKA E-BRAMY (${units.size})",
                            subtitle = "Miniatury zdjęć dostaw, plomby, lokacje (ML-10), alerty składowania i kwarantanna.",
                            accent = SegmentViolet
                        ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GateTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                label = "Szukaj: kod E-Bramy, przesyłka, Booking, HBL, plomba, ML-10",
                                modifier = Modifier.weight(1f),
                                clearable = true,
                                testTagName = "gate_registry_search_input"
                            )
                            IconButton(
                                onClick = onScanForSearch,
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ButtonPrimaryBg)
                                    .border(1.dp, SteelAccent, RoundedCornerShape(12.dp))
                                    .testTag("gate_registry_scan_search_button")
                            ) {
                                Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Skanuj kod do wyszukania", tint = ButtonPrimaryText)
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            GateUnitFilter.entries.forEach { item ->
                                FilterChip(
                                    selected = unitFilter == item,
                                    onClick = { onUnitFilterChange(item) },
                                    label = { Text(item.label, fontSize = 10.5.sp) },
                                    colors = gateMonochromeChipColors(),
                                    border = gateMonochromeChipBorder(unitFilter == item),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                    }
                }

                if (units.isEmpty()) {
                    item(key = "gate_registry_empty") {
                        val hasActiveFilters = searchQuery.isNotBlank() || unitFilter != GateUnitFilter.ALL
                        GateSectionCard(title = "BRAK WYNIKÓW") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(28.dp))
                                Text("Nie znaleziono jednostek w rejestrze KapiKluska Global", color = TextSecondary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                Text("Wpisz lub zeskanuj kod E-Bramy albo zmień filtr statusu.", color = TextMuted, fontSize = 11.sp)
                                if (hasActiveFilters) {
                                    OutlinedButton(
                                        onClick = {
                                            onSearchQueryChange("")
                                            onUnitFilterChange(GateUnitFilter.ALL)
                                        },
                                        border = BorderStroke(1.dp, BorderLight),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("WYCZYŚĆ FILTRY", color = SteelAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(units, key = { it.id }) { unit ->
                        val delivery = deliveryMap[unit.deliveryId]
                        val deliveryPhotos = photosByDelivery[unit.deliveryId].orEmpty()
                        val leadPhoto = deliveryPhotos.firstOrNull()
                        val stagingAge = remember(unit, nowMillis) { computeStagingAge(unit, nowMillis) }
                        val deliverySla = remember(delivery, nowMillis) { delivery?.let { computeDeliveryTimeliness(it, nowMillis) } }
                        val locLabel = unit.location.ifBlank { delivery?.alley.orEmpty() }.ifBlank { "—" }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceDark)
                                .border(
                                    1.dp,
                                    if (unit.state == GateUnitState.BLOCKED) MicroStatusError.copy(alpha = 0.6f) else BorderDark,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onInspectUnit(unit) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GatePhotoThumbnail(
                                photo = leadPhoto,
                                extraCount = (deliveryPhotos.size - 1).coerceAtLeast(0),
                                modifier = Modifier.size(56.dp),
                                onClick = if (leadPhoto != null) {
                                    { onPreviewPhoto(leadPhoto) }
                                } else null
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(unit.externalCode, color = TextPrimary, style = AwbMonoStyle, fontSize = 13.sp)
                                    Text(
                                        text = locLabel,
                                        color = ChromeSilver,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp
                                    )
                                }
                                Text(
                                    text = "${unit.unitType} • Przes.: ${delivery?.reference ?: unit.deliveryId.take(8)} • Poch.: ${unit.origin}",
                                    color = TextSecondary,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${unit.formatDimensionsStar() ?: formatUnitDimensions(unit)} • Plomba: ${unit.sealNumber.ifBlank { "brak" }}",
                                    color = TextMuted,
                                    fontSize = 10.sp
                                )
                                if (unit.state == GateUnitState.BLOCKED && !unit.blockedReason.isNullOrBlank()) {
                                    Text(
                                        text = "Kwarantanna: ${unit.blockedReason}",
                                        color = MicroStatusError,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(SteelSurface2)
                                            .border(1.dp, SteelBorder, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PhotoCamera,
                                            contentDescription = "Liczba zdjęć",
                                            tint = if (deliveryPhotos.isNotEmpty()) SteelAccent else SteelTextMuted,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = deliveryPhotos.size.toString(),
                                            color = if (deliveryPhotos.isNotEmpty()) SteelTextPrimary else SteelTextMuted,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    if (unit.state == GateUnitState.IN_STAGING && stagingAge.label.isNotBlank()) {
                                        GateStagingAgeBadge(stagingAge)
                                    }
                                    if (deliverySla != null && (deliverySla.status == GateSlaStatus.DELAYED || deliverySla.status == GateSlaStatus.OVERDUE_WAITING)) {
                                        GateDeliverySlaBadge(deliverySla)
                                    }
                                }
                            }

                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                GateStatusBadge(gateUnitStateLabel(unit.state), gateUnitStateColor(unit.state))
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (canModifyBlock && unit.state != GateUnitState.LOADED) {
                                        val isBlocked = unit.state == GateUnitState.BLOCKED
                                        IconButton(
                                            onClick = { if (isBlocked) onUnblockUnit(unit) else onBlockUnit(unit) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isBlocked) Icons.Outlined.CheckCircle else Icons.Outlined.Block,
                                                contentDescription = if (isBlocked) "Odblokuj jednostkę" else "Zablokuj jednostkę",
                                                tint = if (isBlocked) MicroStatusLive else MicroStatusError,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onPrintUnitLabel(unit, delivery) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Outlined.Print, contentDescription = "Drukuj etykietę Zebra", tint = SteelAccent, modifier = Modifier.size(18.dp))
                                    }
                                    if (canDeleteUnits) {
                                        IconButton(
                                            enabled = !busy,
                                            onClick = { pendingDeleteUnit = unit },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("gate_registry_delete_unit_${unit.id}")
                                        ) {
                                            Icon(
                                                Icons.Outlined.DeleteOutline,
                                                contentDescription = "Usuń jednostkę ${unit.externalCode}",
                                                tint = MicroStatusError,
                                                modifier = Modifier.size(18.dp)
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
                        text = "Jednostka ${u.externalCode} (${u.unitType}) zostanie trwale usunięta z rejestru i chmury.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    if (u.state != GateUnitState.IN_STAGING) {
                        Text(
                            text = "Uwaga: status to ${gateUnitStateLabel(u.state)} — zostanie również odłączona od wydania.",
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
                        onDeleteUnit(u)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MicroStatusError.copy(alpha = 0.2f),
                        contentColor = MicroStatusError
                    ),
                    border = BorderStroke(1.dp, MicroStatusError),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("gate_registry_confirm_delete_unit_button")
                ) {
                    Text("USUŃ JEDNOSTKĘ", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteUnit = null },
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
                    "Usunie WSZYSTKIE dostawy, importy, palety/jednostki, wydania, transporty, zdjęcia (lokalne i chmurę Storage) oraz audyt.",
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
                        .testTag("gate_registry_confirm_wipe_all_button")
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
