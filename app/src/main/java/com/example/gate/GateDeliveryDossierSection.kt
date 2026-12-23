package com.example.gate

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.*
import java.util.Locale

@Composable
internal fun GateImportDevanningHeroCard(
    delivery: GateDelivery,
    deliveryUnits: List<GateUnit> = emptyList(),
    deliveryPhotos: List<GatePhoto>,
    linkedTransport: GateTransportVisit? = null,
    isSelected: Boolean,
    canReceive: Boolean = false,
    canDelete: Boolean = false,
    busy: Boolean = false,
    onClick: () -> Unit,
    onQuickRamp: (() -> Unit)? = null,
    onQuickAddPallet: (() -> Unit)? = null,
    onQuickPhoto: (() -> Unit)? = null,
    onQuickClose: (() -> Unit)? = null,
    onPreviewPhoto: (GatePhoto) -> Unit,
    onDeleteDelivery: () -> Unit = {}
) {
    val planned = delivery.plannedUnits.coerceAtLeast(1)
    val actual = delivery.actualUnits.coerceAtLeast(deliveryUnits.size)
    val targetRatio = (actual.toFloat() / planned.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetRatio,
        animationSpec = tween(durationMillis = 550),
        label = "devanningHeroProgress"
    )
    val pct = (targetRatio * 100f).toInt().coerceIn(0, 100)
    val primaryPhoto = remember(deliveryPhotos) { deliveryPhotos.firstOrNull() }
    val segment = deliveryWorkSegment(delivery)
    val nowMillis = rememberGateMinuteTickerMillis()
    val sla = remember(delivery, nowMillis) { computeDeliveryTimeliness(delivery, nowMillis) }
    val statusText = when {
        delivery.reportSentAt != null -> "RAPORT 100%"
        delivery.closedAt != null -> "ZAKOŃCZONE"
        delivery.arrivedAt != null -> "PRZYJĘTE • ${delivery.ramp ?: "—"}"
        else -> "OCZEKUJE"
    }
    val statusColor = when {
        delivery.reportSentAt != null -> TextPrimary
        segment == GateWorkSegment.ARCHIVE -> TextSecondary
        segment == GateWorkSegment.RECEIVED -> MicroStatusLive
        sla.status == GateSlaStatus.OVERDUE_WAITING -> MicroStatusError
        else -> MicroStatusWarning
    }

    GateStatusAccentCard(
        accent = statusColor,
        isSelected = isSelected,
        isArchiveMuted = segment == GateWorkSegment.ARCHIVE,
        isUrgentGlow = sla.status == GateSlaStatus.OVERDUE_WAITING && segment == GateWorkSegment.PENDING,
        testTagName = "gate_devanning_card_${delivery.id}",
        onClick = onClick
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "IMPORT CFS • ${delivery.reference}",
                        color = TextPrimary,
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        append(delivery.principal.ifBlank { delivery.supplier }.ifBlank { "Kontener importowy" })
                        if (delivery.fileHbl.isNotBlank()) append(" • HBL: ${delivery.fileHbl}")
                    }
                    Text(
                        text = meta,
                        color = TextSecondary,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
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
                        contentDescription = "Usuń import ${delivery.reference}",
                        tint = MicroStatusError,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (primaryPhoto != null) {
                GatePhotoThumbnail(
                    photo = primaryPhoto,
                    modifier = Modifier.size(60.dp),
                    onClick = { onPreviewPhoto(primaryPhoto) }
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceInput)
                        .border(1.dp, BorderDark, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CameraAlt,
                        contentDescription = "Brak zdjęcia rozformowania",
                        tint = TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (deliveryPhotos.isEmpty()) {
                    Text(
                        text = "Brak zdjęcia rozformowania",
                        color = TextMuted,
                        fontSize = 10.5.sp
                    )
                } else {
                    val syncedCount = deliveryPhotos.count { it.synced }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudDone,
                            contentDescription = null,
                            tint = SegmentEmerald,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Zdjęcia (${syncedCount}/${deliveryPhotos.size})",
                            color = SegmentEmerald,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Postęp ${pct}% • ${actual}/${planned} szt.",
                        color = TextPrimary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (delivery.plannedAt != null) {
                        GateDeliverySlaBadge(sla)
                    }
                }

                LinearProgressIndicator(
                    progress = { animatedProgress },
                    color = statusColor,
                    trackColor = BorderDark,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }
        }

        val devanningAlertEval = remember(delivery, nowMillis) { evaluateDeliveryAlerts(delivery, nowMillis) }
        GateDeliverySignalBadgesRow(
            evaluation = devanningAlertEval,
            delivery = delivery
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GateContainerZoneBadge(alleyLabel = delivery.alley)
            if (linkedTransport != null) {
                Text(
                    text = "AUTO: ${linkedTransport.licensePlate}",
                    color = TextPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Text(
                    text = "W strefie: ${deliveryUnits.count { it.state == GateUnitState.IN_STAGING }} szt.",
                    color = TextMuted,
                    fontSize = 10.sp
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (canReceive && segment == GateWorkSegment.PENDING && onQuickRamp != null) {
                GateQuickActionButton(
                    label = delivery.ramp?.let { "Rampa $it" } ?: "NA RAMPĘ",
                    accent = ButtonPrimaryBg,
                    icon = Icons.Outlined.LocalShipping,
                    filled = true,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    testTagName = "gate_quick_ramp_btn_${delivery.id}",
                    onClick = onQuickRamp
                )
            } else if (canReceive && segment == GateWorkSegment.RECEIVED) {
                if (onQuickAddPallet != null) {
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
                }
                if (onQuickPhoto != null) {
                    GateQuickActionButton(
                        label = "ZDJĘCIE",
                        accent = TextPrimary,
                        icon = Icons.Outlined.CameraAlt,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        onClick = onQuickPhoto
                    )
                }
                if (onQuickClose != null) {
                    GateQuickActionButton(
                        label = "ZAMKNIJ",
                        accent = TextPrimary,
                        icon = Icons.Outlined.Lock,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        onClick = onQuickClose
                    )
                }
            }
            if (segment != GateWorkSegment.RECEIVED || !canReceive) {
                GateQuickActionButton(
                    label = "OTWÓRZ DOSSIER",
                    accent = SteelAccent,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    onClick = onClick
                )
            }
        }
    }
}

@Composable
internal fun GateShipmentDossierAndNavSection(
    delivery: GateDelivery,
    units: List<GateUnit>,
    photos: List<GatePhoto>,
    dispatches: List<GateDispatch> = emptyList(),
    canEdit: Boolean,
    canEditDossier: Boolean = canEdit,
    busy: Boolean,
    onEditDossier: () -> Unit,
    onPhotoTileClick: (GatePhotoCategory) -> Unit,
    onOpenAdminReport: () -> Unit,
    onOpenCirReport: () -> Unit,
    onFocusAddPallet: () -> Unit,
    onOpenAdrDialog: () -> Unit,
    onOpenRelocateDialog: () -> Unit,
    onPreviewPhoto: (GatePhoto) -> Unit
) {
    val weightSummary = remember(delivery, units) {
        computeDeliveryCumulativeWeight(delivery, units)
    }
    val activeSeals = remember(delivery, units) { delivery.activeSealsList(units) }
    val linkedDispatches = remember(units, dispatches) {
        val ids = units.mapNotNull { it.dispatchId }.toSet()
        dispatches.filter { it.id in ids }
    }

    val dossierReportProgress by animateFloatAsState(
        targetValue = if (delivery.reportSentAt != null) 1f else 0f,
        animationSpec = tween(durationMillis = 500),
        label = "dossierReportBar"
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Card 1: Dossier metadata
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceInput)
                .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (delivery.kind == GateDeliveryKind.EXPORT) {
                        "DANE PRZESYŁKI • DOSTAWA EKSPORTOWA"
                    } else {
                        "DANE PRZESYŁKI • IMPORT CFS"
                    },
                    color = ChromeSilver,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
                if (canEditDossier) {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = onEditDossier,
                        border = BorderStroke(1.dp, BorderLight),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("gate_edit_dossier_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = null,
                            tint = SteelAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("EDYTUJ", color = SteelAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (delivery.reportSentAt != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(SurfaceCardHighlight)
                        .border(1.dp, BorderLight, RoundedCornerShape(9.dp))
                        .padding(9.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Outlined.Verified, contentDescription = null, tint = SegmentEmerald, modifier = Modifier.size(16.dp))
                            Text("Raport wysłany", color = SegmentEmerald, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Text("100.00 %", color = SegmentEmerald, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    }
                    Text(
                        text = "Raport przekazany do administracji.${delivery.reportSentBy?.let { " ($it)" }.orEmpty()}",
                        color = TextPrimary,
                        fontSize = 10.5.sp
                    )
                    LinearProgressIndicator(
                        progress = { dossierReportProgress },
                        color = SegmentEmerald,
                        trackColor = BorderDark,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }

            HorizontalDivider(color = BorderDark)

            DossierKeyValueRow(
                label = "Zleceniodawca:",
                value = delivery.principal.ifBlank { delivery.supplier }.ifBlank { "Nie określono" }
            )
            DossierKeyValueRow(label = "ID / Numer przesyłki:", value = delivery.reference, isMono = true)
            DossierKeyValueRow(label = "Booking:", value = delivery.bookingRef.ifBlank { "Nie określono" }, isMono = true)
            DossierKeyValueRow(label = "File / HBL:", value = delivery.fileHbl.ifBlank { "Nie określono" }, isMono = true)
            DossierKeyValueRow(label = "Nadawca:", value = delivery.shipper.ifBlank { "Nie określono" })
            DossierKeyValueRow(label = "Odbiorca:", value = delivery.consignee.ifBlank { "Nie określono" })

            val statusLabel = when {
                delivery.reportSentAt != null -> "Raport wysłany (100%)"
                delivery.closedAt != null -> "Zamknięta (${formatGateDateTime(delivery.closedAt)})"
                delivery.arrivedAt != null -> "W trakcie obsługi (rampa ${delivery.ramp ?: "—"})"
                else -> "Oczekuje na podstawienie"
            }
            DossierKeyValueRow(
                label = "Status:",
                value = statusLabel,
                valueColor = when {
                    delivery.reportSentAt != null -> SegmentEmerald
                    delivery.arrivedAt != null -> SteelAccent
                    else -> ChromeSilver
                }
            )

            DossierKeyValueRow(
                label = "Łączna ilość:",
                value = "${delivery.plannedUnits} szt. (${units.size} rozłożono na paletach/kartonach)",
                isMono = true
            )

            if (weightSummary.weighedUnitsCount > 0) {
                val diffText = weightSummary.weightDifferenceKg?.let { diff ->
                    val sign = if (diff >= 0.0) "+" else ""
                    " (różnica: $sign${formatWeight(diff)} kg)"
                }.orEmpty()
                DossierKeyValueRow(
                    label = "Waga sumaryczna jednostek (${weightSummary.weighedUnitsCount}/${weightSummary.totalUnitsCount}):",
                    value = "${formatWeight(weightSummary.unitsGrossWeightSumKg)} kg$diffText",
                    valueColor = if ((weightSummary.weightDifferenceKg ?: 0.0) != 0.0) MicroStatusWarning else SegmentEmerald,
                    isMono = true
                )
            }
            if (delivery.grossWeightKg != null) {
                DossierKeyValueRow(
                    label = "Deklarowana waga dostawy:",
                    value = "${formatWeight(delivery.grossWeightKg)} kg",
                    isMono = true
                )
            }

            DossierKeyValueRow(
                label = "Plomby na przesyłce:",
                value = if (activeSeals.isEmpty()) {
                    "0 aktywnych"
                } else {
                    "${activeSeals.size} aktywnych (${activeSeals.joinToString(", ")})"
                }
            )
            DossierKeyValueRow(label = "ETD:", value = delivery.etd.ifBlank { "Nie określono" })
            DossierKeyValueRow(label = "Pochodzenie przesyłki:", value = delivery.originKind.ifBlank { "PIERWOTNE" })
            DossierKeyValueRow(
                label = "Strefa kontenerowa (bez regałów):",
                value = "${delivery.alley} • załadunek w tym samym tygodniu",
                valueColor = SegmentViolet
            )

            val dispatchesValue = when {
                linkedDispatches.isNotEmpty() -> linkedDispatches.joinToString("; ") { disp ->
                    "${disp.reference} (${disp.vehicle}: ${disp.loadedCount}/${disp.unitCount})"
                }
                units.any { it.state == GateUnitState.IN_STAGING } -> "W strefie — gotowe do przypisania"
                else -> "Brak przypisanych wydań"
            }
            DossierKeyValueRow(label = "Przypisane kontenery / TIRY:", value = dispatchesValue)

            DossierKeyValueRow(
                label = "Informacje o ADR:",
                value = if (delivery.hasAdr) {
                    val notesPart = delivery.adrNotes.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
                    "${delivery.formatAdrBadge()}$notesPart"
                } else {
                    "Nie określono"
                },
                valueColor = if (delivery.hasAdr) MicroStatusWarning else TextMuted
            )

            val cirValue = when (delivery.cirStatus) {
                "OK" -> "OK • Bez uwag${delivery.cirNotes.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()}"
                "IRREGULARITY" -> "NIEZGODNOŚĆ${delivery.cirNotes.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()}"
                else -> "Nie uzupełniono"
            }
            DossierKeyValueRow(
                label = "Raport C.I.R.:",
                value = cirValue,
                valueColor = when (delivery.cirStatus) {
                    "OK" -> SegmentEmerald
                    "IRREGULARITY" -> MicroStatusError
                    else -> TextMuted
                }
            )
        }

        // Card 2: 9 Operational Nav Tiles (3x3)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceInput)
                .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "NAWIGACJA OPERACYJNA PRZESYŁKI",
                color = ChromeSilver,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
            )

            val truckPhotos = photos.filter { it.category == GatePhotoCategory.ON_TRUCK }
            val warehousePhotos = photos.filter { it.category == GatePhotoCategory.IN_WAREHOUSE }
            val labelPhotos = photos.filter { it.category == GatePhotoCategory.MARKING_LABEL }
            val otherPhotos = photos.filter { it.category == GatePhotoCategory.OTHER }

            // Row 1: Photos (On Truck, In Warehouse, Marking Label)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DossierPhotoNavTile(
                    title = "Zdjęcie na aucie",
                    latestPhoto = truckPhotos.firstOrNull(),
                    count = truckPhotos.size,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    testTag = "gate_tile_photo_truck",
                    onClick = {
                        val latest = truckPhotos.firstOrNull()
                        if (!canEdit && latest != null) onPreviewPhoto(latest) else onPhotoTileClick(GatePhotoCategory.ON_TRUCK)
                    }
                )
                DossierPhotoNavTile(
                    title = "Zdjęcie na magazynie",
                    latestPhoto = warehousePhotos.firstOrNull(),
                    count = warehousePhotos.size,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    testTag = "gate_tile_photo_warehouse",
                    onClick = {
                        val latest = warehousePhotos.firstOrNull()
                        if (!canEdit && latest != null) onPreviewPhoto(latest) else onPhotoTileClick(GatePhotoCategory.IN_WAREHOUSE)
                    }
                )
                DossierPhotoNavTile(
                    title = "Etykieta oznaczeń",
                    latestPhoto = labelPhotos.firstOrNull(),
                    count = labelPhotos.size,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    testTag = "gate_tile_photo_label",
                    onClick = {
                        val latest = labelPhotos.firstOrNull()
                        if (!canEdit && latest != null) onPreviewPhoto(latest) else onPhotoTileClick(GatePhotoCategory.MARKING_LABEL)
                    }
                )
            }

            // Row 2: Other photo, Admin report, C.I.R.
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DossierPhotoNavTile(
                    title = "Dodaj inne zdjęcie",
                    latestPhoto = otherPhotos.firstOrNull(),
                    count = otherPhotos.size,
                    enabled = !busy && canEdit,
                    modifier = Modifier.weight(1f),
                    showCountBadge = true,
                    testTag = "gate_tile_photo_other",
                    onClick = { onPhotoTileClick(GatePhotoCategory.OTHER) }
                )
                DossierActionNavTile(
                    title = "Dane raportu",
                    subtitle = if (delivery.reportSentAt != null) "Wysłano 100%" else "Wyślij do adm.",
                    accent = SteelAccent,
                    enabled = !busy && canEditDossier,
                    modifier = Modifier.weight(1f),
                    testTag = "gate_tile_admin_report",
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.Assessment,
                            contentDescription = null,
                            tint = SteelAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = onOpenAdminReport
                )
                DossierActionNavTile(
                    title = "Kontrola stanu",
                    subtitle = when (delivery.cirStatus) {
                        "OK" -> "OK • bez uwag"
                        "IRREGULARITY" -> "Niezgodność"
                        else -> "Uzupełnij C.I.R."
                    },
                    accent = when (delivery.cirStatus) {
                        "OK" -> SegmentEmerald
                        "IRREGULARITY" -> MicroStatusError
                        else -> SegmentAmber
                    },
                    enabled = !busy && canEdit,
                    modifier = Modifier.weight(1f),
                    testTag = "gate_tile_cir",
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.Checklist,
                            contentDescription = null,
                            tint = when (delivery.cirStatus) {
                                "OK" -> SegmentEmerald
                                "IRREGULARITY" -> MicroStatusError
                                else -> SegmentAmber
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = onOpenCirReport
                )
            }

            // Row 3: Add pallet, ADR, Relocate
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val stagingCount = units.count { it.state == GateUnitState.IN_STAGING }
                DossierActionNavTile(
                    title = "Dodaj paletę",
                    subtitle = "Na stanie: $stagingCount szt.",
                    accent = SegmentEmerald,
                    enabled = !busy && canEdit && delivery.closedAt == null && delivery.arrivedAt != null,
                    modifier = Modifier.weight(1f),
                    testTag = "gate_tile_add_pallet",
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.AddBox,
                            contentDescription = null,
                            tint = SegmentEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = onFocusAddPallet
                )
                DossierActionNavTile(
                    title = "Towary ADR",
                    subtitle = if (delivery.hasAdr) delivery.formatAdrBadge() else "Uzupełnij UN",
                    accent = if (delivery.hasAdr) MicroStatusWarning else TextSecondary,
                    enabled = !busy && canEdit,
                    modifier = Modifier.weight(1f),
                    testTag = "gate_tile_adr",
                    icon = {
                        if (delivery.hasAdr) {
                            GlobalAdrDiamondBadge(modifier = Modifier.size(22.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Warning,
                                contentDescription = null,
                                tint = MicroStatusWarning,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    onClick = onOpenAdrDialog
                )
                DossierActionNavTile(
                    title = "Zmień lokację",
                    subtitle = "Obecnie: ${delivery.alley}",
                    accent = SegmentViolet,
                    enabled = !busy && canEdit && delivery.closedAt == null,
                    modifier = Modifier.weight(1f),
                    testTag = "gate_tile_relocate",
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.SwapHoriz,
                            contentDescription = null,
                            tint = SegmentViolet,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = onOpenRelocateDialog
                )
            }
        }
    }
}

@Composable
internal fun GateCfsPalletUnitCard(
    unit: GateUnit,
    delivery: GateDelivery,
    canEdit: Boolean,
    canModifyBlock: Boolean,
    canForceDelete: Boolean = false,
    isDeliveryClosed: Boolean,
    onInspectUnit: () -> Unit,
    onOpenSealDialog: () -> Unit,
    onPrintLabel: () -> Unit,
    onToggleBlock: () -> Unit,
    onRemoveStagingUnit: () -> Unit
) {
    val stateColor = gateUnitStateColor(unit.state)
    val effectiveLocation = unit.location.ifBlank { delivery.alley }
    val dims = remember(unit) { unit.formatDimensionsStar() ?: formatUnitDimensions(unit) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gate_unit_card_${unit.id}")
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceInput)
            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
            .clickable(onClick = onInspectUnit)
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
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
                Icon(
                    imageVector = Icons.Outlined.Inventory2,
                    contentDescription = null,
                    tint = stateColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = unit.externalCode,
                    color = TextPrimary,
                    style = AwbMonoStyle,
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            GateStatusBadge(text = gateUnitStateLabel(unit.state), color = stateColor)
        }

        Text(
            text = "Typ: ${unit.unitType} • Wymiary: $dims",
            color = TextSecondary,
            fontSize = 11.sp
        )
        Text(
            text = "Pochodzenie: ${unit.origin} • Liczba opakowań: ${unit.packageCount} szt.",
            color = TextSecondary,
            fontSize = 11.sp
        )
        if (unit.grossWeightKg != null) {
            Text(
                text = "Rzeczywista waga brutto: ${formatWeight(unit.grossWeightKg)} kg",
                color = SteelAccent,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = "Lokacja: $effectiveLocation${if (unit.sealNumber.isNotBlank()) " • Plomby: ${unit.sealNumber}" else ""}",
            color = ChromeSilver,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold
        )
        if (unit.createdBy.isNotBlank()) {
            Text(
                text = "Utworzone przez: ${unit.createdBy} (${formatGateTimeShort(unit.createdAt)})",
                color = TextMuted,
                fontSize = 10.sp
            )
        }
        if (unit.state == GateUnitState.BLOCKED) {
            Text(
                text = "Kwarantanna: ${unit.blockedReason ?: "Brak podanego powodu"}",
                color = MicroStatusError,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            )
        }

        HorizontalDivider(color = BorderDark, modifier = Modifier.padding(vertical = 2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canEdit && !isDeliveryClosed) {
                OutlinedButton(
                    onClick = onOpenSealDialog,
                    border = BorderStroke(1.dp, BorderLight),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("gate_unit_seal_btn_${unit.id}")
                ) {
                    Text(
                        text = if (unit.sealNumber.isBlank()) "Przypisz plombę i lokację" else "PLOMBA",
                        color = SteelAccent,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onPrintLabel,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceCardHighlight)
                    .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
            ) {
                Icon(Icons.Outlined.Print, contentDescription = "Drukuj etykietę Zebra", tint = SegmentViolet, modifier = Modifier.size(18.dp))
            }

            if (canModifyBlock && unit.state != GateUnitState.LOADED) {
                val isBlocked = unit.state == GateUnitState.BLOCKED
                val toggleColor = if (isBlocked) MicroStatusLive else MicroStatusError
                IconButton(
                    onClick = onToggleBlock,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceInput)
                        .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                ) {
                    Icon(
                        imageVector = if (isBlocked) Icons.Outlined.CheckCircle else Icons.Outlined.Block,
                        contentDescription = if (isBlocked) "Odblokuj jednostkę" else "Zablokuj jednostkę",
                        tint = toggleColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if ((canEdit && !isDeliveryClosed && unit.state == GateUnitState.IN_STAGING) || canForceDelete) {
                IconButton(
                    onClick = onRemoveStagingUnit,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceInput)
                        .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                        .testTag("gate_delete_unit_btn_${unit.id}")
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

@Composable
private fun DossierKeyValueRow(
    label: String,
    value: String,
    valueColor: Color = TextPrimary,
    isMono: Boolean = false,
    highlight: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (highlight) {
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(SurfaceCardHighlight)
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                } else {
                    Modifier.padding(vertical = 1.dp)
                }
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "$label ",
            color = TextMuted,
            fontSize = 10.5.sp,
            modifier = Modifier.weight(0.44f)
        )
        Text(
            text = value,
            color = valueColor,
            fontFamily = if (isMono) JetBrainsMonoFontFamily else SpaceGroteskFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.56f)
        )
    }
}

@Composable
private fun DossierPhotoNavTile(
    title: String,
    latestPhoto: GatePhoto?,
    count: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    showCountBadge: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    val hasPhoto = count > 0 || latestPhoto != null
    val ratioLabel = if (count > 0) "$count/$count" else "0/1"
    Column(
        modifier = modifier
            .testTag(testTag)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) SurfaceDark else SurfaceDark.copy(alpha = 0.6f))
            .border(1.dp, if (hasPhoto && enabled) BorderLight else BorderDark, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceInput),
            contentAlignment = Alignment.Center
        ) {
            if (latestPhoto != null) {
                GatePhotoThumbnail(
                    photo = latestPhoto,
                    modifier = Modifier.fillMaxSize(),
                    onClick = onClick
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.CameraAlt,
                    contentDescription = title,
                    tint = if (enabled) TextSecondary else TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(SurfaceDark.copy(alpha = 0.92f))
                    .border(1.dp, BorderDark, RoundedCornerShape(999.dp))
                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
            ) {
                if (hasPhoto) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .background(MicroStatusLive, CircleShape)
                    )
                }
                Text(
                    text = ratioLabel,
                    color = if (hasPhoto) TextPrimary else TextMuted,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            text = title,
            color = if (enabled) TextPrimary else TextMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            lineHeight = 13.sp
        )
        Text(
            text = if (hasPhoto) "Dodano: $count" else "Aparat / Galeria",
            color = if (hasPhoto) TextSecondary else TextMuted,
            fontSize = 9.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DossierActionNavTile(
    title: String,
    subtitle: String,
    accent: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    testTag: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .testTag(testTag)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) SurfaceDark else SurfaceVariantDark)
            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceInput)
                .border(1.dp, BorderDark, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Text(
            text = title,
            color = if (enabled) TextPrimary else TextMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            color = if (enabled) accent else TextMuted,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

private fun formatWeight(weight: Double): String =
    com.example.util.WarehouseFormatters.formatCleanWeightNumber(weight)
