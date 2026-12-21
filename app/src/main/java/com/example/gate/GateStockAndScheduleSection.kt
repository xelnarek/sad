package com.example.gate

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
internal fun GateWarehouseStockTable(
    deliveries: List<GateDelivery>,
    allUnits: List<GateUnit>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSelectDelivery: (GateDelivery) -> Unit
) {
    var adrOnly by remember { mutableStateOf(false) }

    val unitsByDelivery = remember(allUnits) {
        allUnits.groupBy { it.deliveryId }
    }

    val filteredRows = remember(deliveries, unitsByDelivery, searchQuery, adrOnly) {
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        deliveries.filter { d ->
            val delUnits = unitsByDelivery[d.id].orEmpty()
            val stagingOrOpen = d.closedAt == null || delUnits.any { it.state == GateUnitState.IN_STAGING || it.state == GateUnitState.ASSIGNED_TO_LOAD || it.state == GateUnitState.BLOCKED }
            val matchesAdr = !adrOnly || d.hasAdr
            val matchesQuery = q.isBlank() ||
                d.reference.lowercase(Locale.getDefault()).contains(q) ||
                d.fileHbl.lowercase(Locale.getDefault()).contains(q) ||
                d.bookingRef.lowercase(Locale.getDefault()).contains(q) ||
                d.principal.lowercase(Locale.getDefault()).contains(q) ||
                d.supplier.lowercase(Locale.getDefault()).contains(q) ||
                d.alley.lowercase(Locale.getDefault()).contains(q) ||
                d.adrUnCode.orEmpty().contains(q) ||
                delUnits.any { it.location.lowercase(Locale.getDefault()).contains(q) || it.externalCode.lowercase(Locale.getDefault()).contains(q) }
            stagingOrOpen && matchesAdr && matchesQuery
        }
    }

    GateSectionCard(
        title = "STANY MAGAZYNOWE CFS (${filteredRows.size})",
        subtitle = "Zestawienie przesyłek w strefach kontenerowych (bez regałów) • ADR, File/HBL, Ilość i Waga sumaryczna",
        accent = SegmentEmerald
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stackControls = maxWidth < 390.dp
            if (stackControls) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GateTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        label = "Szukaj: nr przesyłki, File/HBL, UN, ML-10",
                        modifier = Modifier.fillMaxWidth(),
                        clearable = true,
                        testTagName = "gate_stock_search_input"
                    )
                    FilterChip(
                        selected = adrOnly,
                        onClick = { adrOnly = !adrOnly },
                        label = {
                            Text(
                                text = "TYLKO PRZESYŁKI ADR",
                                color = if (adrOnly) ButtonPrimaryText else MicroStatusWarning,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        },
                        colors = gateMonochromeChipColors(),
                        border = gateMonochromeChipBorder(adrOnly),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GateTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        label = "Szukaj: nr przesyłki, File/HBL, UN, lokacja (ML-10)",
                        modifier = Modifier.weight(1f),
                        clearable = true,
                        testTagName = "gate_stock_search_input"
                    )
                    FilterChip(
                        selected = adrOnly,
                        onClick = { adrOnly = !adrOnly },
                        label = {
                            Text(
                                text = "TYLKO ADR",
                                color = if (adrOnly) ButtonPrimaryText else MicroStatusWarning,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        },
                        colors = gateMonochromeChipColors(),
                        border = gateMonochromeChipBorder(adrOnly),
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        if (filteredRows.isEmpty()) {
            val hasActiveFilters = searchQuery.isNotBlank() || adrOnly
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.Inventory2, contentDescription = null, tint = TextMuted, modifier = Modifier.size(28.dp))
                Text("Brak przesyłek na stanie magazynowym dla wybranych filtrów", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                if (hasActiveFilters) {
                    OutlinedButton(
                        onClick = {
                            onSearchQueryChange("")
                            adrOnly = false
                        },
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("WYCZYŚĆ FILTRY", color = SteelAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            val hScroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                    .horizontalScroll(hScroll)
            ) {
                // Table Header
                Row(
                    modifier = Modifier
                        .background(SurfaceVariantDark)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StockHeaderCell("ADR", 132.dp)
                    StockHeaderCell("Numer przesyłki", 136.dp)
                    StockHeaderCell("File / HBL", 122.dp)
                    StockHeaderCell("Ilość", 82.dp)
                    StockHeaderCell("Lokacja", 126.dp)
                    StockHeaderCell("Waga sum.", 116.dp)
                }
                HorizontalDivider(color = BorderDark)

                filteredRows.forEachIndexed { idx, d ->
                    val delUnits = unitsByDelivery[d.id].orEmpty()
                    val distinctLocs = (listOf(d.alley) + delUnits.map { it.location })
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .joinToString(", ")
                        .ifBlank { "—" }
                    val wSummary = computeDeliveryCumulativeWeight(d, delUnits)
                    val rowBg = if (idx % 2 == 0) SurfaceDark else SurfaceInput.copy(alpha = 0.7f)

                    Row(
                        modifier = Modifier
                            .background(rowBg)
                            .clickable { onSelectDelivery(d) }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // ADR column
                        Box(modifier = Modifier.width(132.dp), contentAlignment = Alignment.CenterStart) {
                            if (d.hasAdr) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    GlobalAdrDiamondBadge(modifier = Modifier.size(28.dp))
                                    Text(
                                        text = "UN:${d.adrUnCode}\n${listOfNotNull(d.adrClass?.takeIf { it.isNotBlank() }?.let { "C:$it" }, d.adrPackingGroup?.takeIf { it.isNotBlank() }?.let { "P:$it" }).joinToString(", ")}",
                                        color = MicroStatusWarning,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        lineHeight = 12.sp
                                    )
                                }
                            } else {
                                Text("--", color = TextMuted, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp)
                            }
                        }

                        // Numer przesyłki
                        Column(modifier = Modifier.width(136.dp)) {
                            Text(
                                text = d.reference,
                                color = TextPrimary,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = (d.principal.ifBlank { d.supplier }).ifBlank { d.kind.name },
                                color = TextMuted,
                                fontSize = 9.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // File / HBL
                        Text(
                            text = d.fileHbl.ifBlank { d.bookingRef.ifBlank { "--" } },
                            color = TextPrimary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(122.dp)
                        )

                        // Ilość
                        Text(
                            text = "${d.actualUnits}/${d.plannedUnits}",
                            color = if (d.actualUnits >= d.plannedUnits && d.plannedUnits > 0) SegmentEmerald else MicroStatusWarning,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            modifier = Modifier.width(82.dp)
                        )

                        // Lokacja
                        Box(
                            modifier = Modifier
                                .width(126.dp)
                                .padding(end = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            GateContainerZoneBadge(alleyLabel = distinctLocs)
                        }

                        // Waga sumaryczna
                        Column(modifier = Modifier.width(116.dp)) {
                            Text(
                                text = when {
                                    wSummary.weighedUnitsCount > 0 -> "${formatGateWeightKg(wSummary.unitsGrossWeightSumKg)} kg"
                                    wSummary.declaredGrossWeightKg != null -> "${formatGateWeightKg(wSummary.declaredGrossWeightKg)} kg"
                                    else -> "--"
                                },
                                color = if (wSummary.weighedUnitsCount > 0) SteelAccent else TextSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                            if (wSummary.weighedUnitsCount > 0) {
                                Text(
                                    text = "zważ. ${wSummary.weighedUnitsCount}/${wSummary.totalUnitsCount}" +
                                        (wSummary.declaredGrossWeightKg?.let { " (dekl. ${formatGateWeightKg(it)})" }.orEmpty()),
                                    color = TextMuted,
                                    fontSize = 9.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else if (wSummary.declaredGrossWeightKg != null) {
                                Text("deklarowana", color = TextMuted, fontSize = 9.5.sp)
                            }
                        }
                    }
                    HorizontalDivider(color = BorderDark.copy(alpha = 0.55f))
                }
            }
        }
    }
}

@Composable
private fun StockHeaderCell(title: String, width: androidx.compose.ui.unit.Dp) {
    Text(
        text = title,
        color = SteelAccent,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.width(width)
    )
}

private data class HourlyMovementCardModel(
    val id: String,
    val isDelivery: Boolean,
    val column: String,
    val hour: Int,
    val refTitle: String,
    val statusText: String,
    val isCompleted: Boolean,
    val isActive: Boolean,
    val palletCount: Int,
    val colliCount: Int,
    val weightKg: Double?,
    val vehicleOrBooking: String,
    val partyLabel: String,
    val delivery: GateDelivery? = null,
    val dispatch: GateDispatch? = null
)

@Composable
internal fun GateHourlyMovementSchedule(
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    allUnits: List<GateUnit>,
    onSelectDelivery: (GateDelivery) -> Unit,
    onSelectDispatch: (GateDispatch) -> Unit
) {
    var dayOffset by remember { mutableIntStateOf(0) }
    val dayDateStr = remember(dayOffset) {
        val cal = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
            add(Calendar.DAY_OF_YEAR, dayOffset)
        }
        SimpleDateFormat("dd.MM.yyyy (EEEE)", Locale.forLanguageTag("pl-PL")).format(cal.time)
    }

    val unitsByDelivery = remember(allUnits) { allUnits.groupBy { it.deliveryId } }
    val unitsByDispatch = remember(allUnits) {
        allUnits.mapNotNull { u -> u.dispatchId?.takeIf(String::isNotBlank)?.let { it to u } }
            .groupBy({ it.first }, { it.second })
    }

    val movements = remember(deliveries, dispatches, unitsByDelivery, unitsByDispatch, dayOffset) {
        val dayStart = hourSlotBoundsForDay(dayOffset, 0).first
        val dayEnd = hourSlotBoundsForDay(dayOffset, 23).second
        val cal = Calendar.getInstance(Locale.forLanguageTag("pl-PL"))

        val list = mutableListOf<HourlyMovementCardModel>()

        deliveries.forEach { d ->
            val anchor = d.slotStartTime ?: d.plannedAt ?: d.arrivedAt ?: d.createdAt
            if (anchor in dayStart..dayEnd) {
                cal.timeInMillis = anchor
                val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(8, 20)
                val col = when {
                    !d.ramp.isNullOrBlank() && GATE_SCHEDULE_COLUMNS.any { it.equals(d.ramp, ignoreCase = true) } ->
                        GATE_SCHEDULE_COLUMNS.first { it.equals(d.ramp, ignoreCase = true) }
                    d.supplier.contains("KURIER", ignoreCase = true) || d.supplier.contains("DHL", ignoreCase = true) || d.supplier.contains("DPD", ignoreCase = true) ->
                        "KURIER"
                    d.kind == GateDeliveryKind.EXPORT -> "R-01"
                    else -> "R-02"
                }
                val delUnits = unitsByDelivery[d.id].orEmpty()
                val colli = delUnits.sumOf { it.packageCount }.takeIf { it > 0 } ?: d.plannedUnits
                val pallets = if (d.actualUnits > 0) d.actualUnits else d.plannedUnits
                val statusLabel = when {
                    d.closedAt != null -> "Obsługa zakończona"
                    d.arrivedAt != null -> "W trakcie obsługi"
                    else -> "Planowane przyjęcie"
                }
                list += HourlyMovementCardModel(
                    id = "del_${d.id}",
                    isDelivery = true,
                    column = col,
                    hour = hour,
                    refTitle = "${d.reference} :: 1",
                    statusText = statusLabel,
                    isCompleted = d.closedAt != null,
                    isActive = d.arrivedAt != null && d.closedAt == null,
                    palletCount = pallets,
                    colliCount = colli,
                    weightKg = d.grossWeightKg,
                    vehicleOrBooking = d.bookingRef.ifBlank { d.fileHbl.ifBlank { d.alley } },
                    partyLabel = "*${(d.principal.ifBlank { d.supplier }).ifBlank { d.kind.name }.uppercase()}",
                    delivery = d
                )
            }
        }

        dispatches.forEachIndexed { idx, disp ->
            val anchor = disp.slotStartTime ?: disp.createdAt
            if (anchor in dayStart..dayEnd) {
                cal.timeInMillis = anchor
                val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(8, 20)
                val col = when {
                    !disp.ramp.isNullOrBlank() && GATE_SCHEDULE_COLUMNS.any { it.equals(disp.ramp, ignoreCase = true) } ->
                        GATE_SCHEDULE_COLUMNS.first { it.equals(disp.ramp, ignoreCase = true) }
                    idx % 2 == 0 -> "Outbound Slot 1"
                    else -> "Outbound Slot 2"
                }
                val dispUnits = unitsByDispatch[disp.id].orEmpty()
                val weightSum = dispUnits.mapNotNull { it.grossWeightKg }.takeIf { it.isNotEmpty() }?.sum()
                val statusLabel = when {
                    disp.completedAt != null -> "Obsługa zakończona"
                    disp.loadedCount > 0 -> "Załadunek (${disp.loadedCount}/${disp.unitCount})"
                    else -> "Planowane wydanie"
                }
                list += HourlyMovementCardModel(
                    id = "disp_${disp.id}",
                    isDelivery = false,
                    column = col,
                    hour = hour,
                    refTitle = "${disp.reference} :: 1",
                    statusText = statusLabel,
                    isCompleted = disp.completedAt != null,
                    isActive = disp.completedAt == null && disp.loadedCount > 0,
                    palletCount = disp.unitCount,
                    colliCount = dispUnits.sumOf { it.packageCount }.takeIf { it > 0 } ?: disp.unitCount,
                    weightKg = weightSum,
                    vehicleOrBooking = disp.vehicle,
                    partyLabel = "*${disp.carrier.ifBlank { "PRZEWOŹNIK" }.uppercase()}",
                    dispatch = disp
                )
            }
        }
        list
    }

    GateSectionCard(
        title = "HARMONOGRAM RUCHÓW 08:00 – 20:00",
        subtitle = "Siatka godzinowa awizacji, slotów wydań (Outbound Slot 1/2, Kurier) i ramp R-01..R-06",
        accent = ChromeSilver
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { dayOffset -= 1 },
                border = BorderStroke(1.dp, BorderDark),
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Poprzedni dzień", tint = TextPrimary)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(dayDateStr, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                if (dayOffset != 0) {
                    Text(
                        text = "Wróć do dzisiaj",
                        color = SteelAccent,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { dayOffset = 0 }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                } else {
                    Text("Dzisiaj • Ruchy: ${movements.size}", color = SteelAccent, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            OutlinedButton(
                onClick = { dayOffset += 1 },
                border = BorderStroke(1.dp, BorderDark),
                contentPadding = PaddingValues(horizontal = 10.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Następny dzień", tint = TextPrimary)
            }
        }

        val hScroll = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                .horizontalScroll(hScroll)
                .testTag("gate_hourly_schedule_grid")
        ) {
            // Top Column Header Row
            Row(
                modifier = Modifier
                    .background(SurfaceVariantDark)
                    .padding(vertical = 8.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.width(106.dp)) {
                    Text("Godzina / Suma", color = SteelAccent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                }
                GATE_SCHEDULE_COLUMNS.forEach { colName ->
                    Box(
                        modifier = Modifier
                            .width(164.dp)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = colName,
                            color = if (colName.startsWith("Outbound")) SegmentViolet else SteelAccentHover,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
            }
            HorizontalDivider(color = BorderDark)

            // Hourly Rows 08:00..20:00
            for (hour in 8..20) {
                val hourMovements = movements.filter { it.hour == hour }
                val totalAwiz = hourMovements.size
                val totalPal = hourMovements.sumOf { it.palletCount }
                val hourStr = String.format(Locale.US, "%02d:00", hour)

                Row(
                    modifier = Modifier
                        .background(if (hour % 2 == 0) SurfaceDark else SurfaceInput.copy(alpha = 0.55f))
                        .padding(vertical = 8.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier
                            .width(106.dp)
                            .padding(end = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = hourStr,
                            color = TextPrimary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Suma: $totalAwiz awiz / $totalPal pal",
                            color = if (totalAwiz > 0) SegmentEmerald else TextMuted,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    GATE_SCHEDULE_COLUMNS.forEach { colName ->
                        val cellCards = hourMovements.filter { it.column == colName }
                        Column(
                            modifier = Modifier
                                .width(164.dp)
                                .padding(horizontal = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (cellCards.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(SurfaceInput)
                                        .border(1.dp, BorderDark, RoundedCornerShape(7.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Wolny", color = TextMuted, fontSize = 9.5.sp)
                                }
                            } else {
                                cellCards.forEach { card ->
                                    val accent = when {
                                        card.isCompleted -> ChromeSilver
                                        card.isActive -> SegmentEmerald
                                        else -> TextSecondary
                                    }
                                    val cardBg = when {
                                        card.isActive -> SurfaceCardHighlight
                                        card.isCompleted -> SurfaceDarkElevated
                                        else -> SurfaceInput
                                    }
                                    val cardBorder = when {
                                        card.isActive -> SegmentEmerald
                                        card.isCompleted -> BorderLight
                                        else -> BorderDark
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(cardBg)
                                            .border(1.dp, cardBorder, RoundedCornerShape(8.dp))
                                            .clickable {
                                                card.delivery?.let(onSelectDelivery)
                                                card.dispatch?.let(onSelectDispatch)
                                            }
                                            .padding(7.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = card.refTitle,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 10.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = card.statusText,
                                            color = accent,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "Przes:1 / Palet:${card.palletCount}",
                                            color = TextSecondary,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.5.sp
                                        )
                                        Text(
                                            text = "${card.colliCount} colli / ${card.weightKg?.toInt() ?: 0} kg",
                                            color = TextMuted,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.5.sp
                                        )
                                        if (card.vehicleOrBooking.isNotBlank()) {
                                            Text(
                                                text = card.vehicleOrBooking,
                                                color = ChromeSilver,
                                                fontSize = 9.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = card.partyLabel,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = BorderDark.copy(alpha = 0.45f))
            }
        }
    }
}
