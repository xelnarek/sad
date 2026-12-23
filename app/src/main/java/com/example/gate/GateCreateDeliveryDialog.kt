package com.example.gate

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.BorderDark
import com.example.ui.theme.BorderLight
import com.example.ui.theme.ButtonPrimaryBg
import com.example.ui.theme.ButtonPrimaryText
import com.example.ui.theme.MicroStatusError
import com.example.ui.theme.MicroStatusWarning
import com.example.ui.theme.OnNeonInk
import com.example.ui.theme.SegmentAmber
import com.example.ui.theme.SegmentEmerald
import com.example.ui.theme.SegmentViolet
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.SteelAccent
import com.example.ui.theme.SteelSurface2
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

internal data class GateNewDeliveryPayload(
    val reference: String,
    val kind: GateDeliveryKind,
    val supplier: String,
    val plannedUnits: Int,
    val grossWeightKg: Double?,
    val alley: String,
    val notes: String,
    val plannedAt: Long?,
    val ramp: String?,
    val slotStartTime: Long?,
    val slotEndTime: Long?,
    val principal: String,
    val bookingRef: String,
    val fileHbl: String,
    val shipper: String,
    val consignee: String,
    val etd: String,
    val originKind: String,
    val adrUnCode: String?,
    val adrClass: String?,
    val adrPackingGroup: String?,
    val adrNotes: String,
    val sealNumbers: String,
    val priority: GateDeliveryPriority,
    val containerType: String?,
    val containerNumber: String?,
    val cutOffAt: Long?
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GateCreateDeliveryDialog(
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    initialModeFilter: GateDeliveryModeFilter,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (GateNewDeliveryPayload) -> Unit
) {
    // Basic fast-entry fields (always visible)
    var kind by remember(initialModeFilter) {
        mutableStateOf(
            if (initialModeFilter == GateDeliveryModeFilter.IMPORT_DEVANNING) GateDeliveryKind.IMPORT else GateDeliveryKind.EXPORT
        )
    }
    var reference by remember { mutableStateOf("") }
    var principal by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(GateDeliveryPriority.NORMAL) }
    var planned by remember { mutableStateOf("1") }
    var weight by remember { mutableStateOf("") }
    var alley by remember { mutableStateOf("ML-10") }

    // Collapsible Section 1: Spedycja i kontener
    var expandShipping by remember { mutableStateOf(false) }
    var supplier by remember { mutableStateOf("") }
    var bookingRef by remember { mutableStateOf("") }
    var fileHbl by remember { mutableStateOf("") }
    var containerType by remember { mutableStateOf<GateContainerType?>(null) }
    var containerNumber by remember { mutableStateOf("") }
    var shipper by remember { mutableStateOf("") }
    var consignee by remember { mutableStateOf("") }
    var etd by remember { mutableStateOf("") }
    var originKind by remember { mutableStateOf("PIERWOTNE") }

    // Collapsible Section 2: ADR, plomby i CUT-OFF
    var expandSafety by remember { mutableStateOf(false) }
    var adrUnCode by remember { mutableStateOf("") }
    var adrClass by remember { mutableStateOf("") }
    var adrPackingGroup by remember { mutableStateOf("") }
    var adrNotes by remember { mutableStateOf("") }
    var sealNumbers by remember { mutableStateOf("") }
    var cutOffText by remember { mutableStateOf("") }

    // Collapsible Section 3: Slot rampy, termin i uwagi
    var expandSchedule by remember { mutableStateOf(false) }
    var slotDayOffset by remember { mutableStateOf<Int?>(null) }
    var slotRamp by remember { mutableStateOf(GATE_STANDARD_RAMPS.first()) }
    var slotWindow by remember { mutableStateOf(GATE_SLOT_WINDOWS[1]) }
    var plannedDateText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    var validationAttempted by remember { mutableStateOf(false) }

    val forecastForCreate = remember(deliveries, dispatches, slotDayOffset) {
        slotDayOffset?.let { offset -> computeForecastSlots(offset, deliveries, dispatches) }.orEmpty()
    }
    val selectedCreateSlotOccupancy = remember(forecastForCreate, slotRamp, slotWindow) {
        forecastForCreate.firstOrNull { it.ramp == slotRamp && it.windowLabel == slotWindow.label }
    }

    val plannedDateResult = remember(plannedDateText) { parseGateDateStrict(plannedDateText, "Planowaną datę") }
    val cutOffDateResult = remember(cutOffText) { parseGateDateStrict(cutOffText, "CUT-OFF") }
    val slotConflict = slotDayOffset != null && selectedCreateSlotOccupancy != null && !selectedCreateSlotOccupancy.isFree
    val invalidAdr = adrUnCode.isNotBlank() && adrUnCode.length != 4
    val invalidPlannedDate = plannedDateResult is GateDateParseResult.Invalid
    val invalidCutOffDate = cutOffDateResult is GateDateParseResult.Invalid
    val missingRef = reference.trim().isBlank()
    val missingAlley = alley.trim().isBlank()

    val validationErrors = remember(
        missingRef, missingAlley, invalidAdr, invalidCutOffDate, invalidPlannedDate, slotConflict,
        cutOffDateResult, plannedDateResult, slotRamp, slotWindow, selectedCreateSlotOccupancy
    ) {
        buildList {
            if (missingRef) add("Podaj numer przesyłki / awizacji.")
            if (missingAlley) add("Podaj alejkę / strefę składowania.")
            if (invalidAdr) add("Kod UN (ADR) musi składać się z 4 cyfr.")
            if (cutOffDateResult is GateDateParseResult.Invalid) add(cutOffDateResult.message)
            if (slotConflict) add("Rampa $slotRamp w oknie ${slotWindow.label} jest zajęta przez ${selectedCreateSlotOccupancy?.occupiedByRef}.")
            if (plannedDateResult is GateDateParseResult.Invalid) add(plannedDateResult.message)
        }
    }

    val shippingFilledCount = listOf(
        supplier, bookingRef, fileHbl, containerType?.label.orEmpty(), containerNumber, shipper, consignee, etd
    ).count { it.isNotBlank() }
    val safetyFilledCount = listOf(adrUnCode, adrClass, adrPackingGroup, sealNumbers, cutOffText).count { it.isNotBlank() }
    val scheduleFilledCount = (if (slotDayOffset != null) 1 else 0) +
        (if (plannedDateText.isNotBlank()) 1 else 0) +
        (if (notes.isNotBlank()) 1 else 0)

    val containerWarning = remember(containerType, containerNumber) {
        val norm = normalizeGateContainerNumber(containerNumber)
        if (norm != null &&
            (containerType == GateContainerType.C20_DC || containerType == GateContainerType.C40_HC) &&
            !isStandardIsoContainerNumber(norm)
        ) {
            "Podpowiedź: standardowy kontener ISO ma format 4 litery + 7 cyfr (np. MSCU1234567)."
        } else {
            null
        }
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
                        Text(
                            text = "NOWA AWIZACJA / PRZESYŁKA CFS",
                            color = TextPrimary,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Szybki tryb podstawowy — detale rozwiniesz poniżej w razie potrzeby.",
                            color = TextMuted,
                            fontSize = 10.5.sp
                        )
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
                    // --- TRYB PODSTAWOWY (zawsze widoczny) ---
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GateChoiceButton("EKSPORT (CFS)", kind == GateDeliveryKind.EXPORT, Modifier.weight(1f), SegmentEmerald) {
                            kind = GateDeliveryKind.EXPORT
                        }
                        GateChoiceButton("IMPORT / ROZF.", kind == GateDeliveryKind.IMPORT, Modifier.weight(1f), SegmentViolet) {
                            kind = GateDeliveryKind.IMPORT
                        }
                    }

                    GateTextField(
                        value = reference,
                        onValueChange = { reference = it },
                        label = "Numer przesyłki / awizacji *",
                        testTagName = "gate_delivery_ref_input"
                    )
                    if (validationAttempted && missingRef) {
                        Text("Pole wymagane — podaj numer referencyjny.", color = MicroStatusError, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    }

                    GateTextField(
                        value = principal,
                        onValueChange = { principal = it },
                        label = "Zleceniodawca (Spedycja / Klient)"
                    )

                    Text("Priorytet operacyjny:", color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GateDeliveryPriority.entries.forEach { p ->
                            val sel = priority == p
                            val accent = when (p) {
                                GateDeliveryPriority.NORMAL -> SteelAccent
                                GateDeliveryPriority.HIGH -> MicroStatusWarning
                                GateDeliveryPriority.URGENT -> MicroStatusError
                            }
                            FilterChip(
                                selected = sel,
                                onClick = { priority = p },
                                label = { Text(p.label, fontSize = 10.5.sp, fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.SemiBold) },
                                colors = gateMonochromeChipColors(),
                                border = BorderStroke(if (sel) 1.5.dp else 1.dp, if (sel) accent else BorderDark),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("gate_priority_chip_${p.name.lowercase()}")
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GateTextField(
                            value = planned,
                            onValueChange = { planned = it.filter(Char::isDigit) },
                            label = "Plan (szt.)",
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
                        label = "Alejka / Strefa kontenerowa *",
                        testTagName = "gate_delivery_alley_input"
                    )
                    if (validationAttempted && missingAlley) {
                        Text("Pole wymagane — wybierz strefę magazynową.", color = MicroStatusError, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        GATE_STANDARD_ALLEYS.take(8).forEach { presetAlley ->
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

                    // --- ROZWIJANA SEKCJA 1: Spedycja i kontener ---
                    GateCollapsibleFormSection(
                        title = "Spedycja i kontener",
                        subtitle = "Typ środka, nr kontenera/naczepy, booking, HBL, nadawca",
                        expanded = expandShipping,
                        statusBadgeText = if (shippingFilledCount > 0) "Uzupełnione: $shippingFilledCount" else null,
                        statusBadgeColor = SteelAccent,
                        testTagName = "gate_section_shipping",
                        onToggle = { expandShipping = !expandShipping }
                    ) {
                        Text("Typ kontenera / pojazdu:", color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            GateContainerType.entries.forEach { ct ->
                                val sel = containerType == ct
                                FilterChip(
                                    selected = sel,
                                    onClick = { containerType = if (sel) null else ct },
                                    label = { Text(ct.label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold) },
                                    colors = gateMonochromeChipColors(),
                                    border = gateMonochromeChipBorder(sel),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("gate_container_type_${ct.name.lowercase()}")
                                )
                            }
                        }
                        GateTextField(
                            value = containerNumber,
                            onValueChange = { containerNumber = it.uppercase().take(32) },
                            label = "Nr kontenera / naczepy (opcj.)",
                            testTagName = "gate_container_number_input"
                        )
                        if (containerWarning != null) {
                            Text(containerWarning, color = MicroStatusWarning, fontSize = 10.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateTextField(bookingRef, { bookingRef = it }, "Booking", Modifier.weight(1f))
                            GateTextField(fileHbl, { fileHbl = it }, "File / HBL", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateTextField(shipper, { shipper = it }, "Nadawca", Modifier.weight(1f))
                            GateTextField(consignee, { consignee = it }, "Odbiorca", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateTextField(supplier, { supplier = it }, "Przewoźnik", Modifier.weight(1f))
                            GateTextField(etd, { etd = it }, "ETD (opcj.)", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateChoiceButton("PIERWOTNE", originKind == "PIERWOTNE", Modifier.weight(1f), ButtonPrimaryBg) { originKind = "PIERWOTNE" }
                            GateChoiceButton("OBCE", originKind == "OBCE", Modifier.weight(1f), SegmentAmber) { originKind = "OBCE" }
                        }
                    }

                    // --- ROZWIJANA SEKCJA 2: ADR, plomby i CUT-OFF ---
                    val safetyHasError = invalidAdr || invalidCutOffDate
                    GateCollapsibleFormSection(
                        title = "ADR, plomby i CUT-OFF",
                        subtitle = "Towar niebezpieczny, plomby oraz graniczny termin odprawy",
                        expanded = expandSafety,
                        statusBadgeText = when {
                            safetyHasError -> "Błąd"
                            adrUnCode.length == 4 -> "ADR UN$adrUnCode"
                            safetyFilledCount > 0 -> "Uzupełnione: $safetyFilledCount"
                            else -> null
                        },
                        statusBadgeColor = if (safetyHasError) MicroStatusError else MicroStatusWarning,
                        testTagName = "gate_section_safety",
                        onToggle = { expandSafety = !expandSafety }
                    ) {
                        GateTextField(
                            value = cutOffText,
                            onValueChange = { cutOffText = it },
                            label = "Termin CUT-OFF (dd.MM.yyyy HH:mm)",
                            testTagName = "gate_cutoff_input"
                        )
                        if (cutOffDateResult is GateDateParseResult.Invalid) {
                            Text(cutOffDateResult.message, color = MicroStatusError, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateTextField(
                                value = adrUnCode,
                                onValueChange = { adrUnCode = it.filter(Char::isDigit).take(4) },
                                label = "UN ADR (4 cyfry)",
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                testTagName = "gate_adr_un_input"
                            )
                            GateTextField(
                                value = adrClass,
                                onValueChange = { adrClass = it.take(12) },
                                label = "Klasa ADR",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (invalidAdr) {
                            Text("Kod UN musi zawierać dokładnie 4 cyfry (np. 3481).", color = MicroStatusError, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateTextField(
                                value = adrPackingGroup,
                                onValueChange = { adrPackingGroup = it.uppercase().take(8) },
                                label = "Grupa pak. (I/II/III)",
                                modifier = Modifier.weight(1f)
                            )
                            GateTextField(
                                value = sealNumbers,
                                onValueChange = { sealNumbers = it },
                                label = "Plomby (opcj.)",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        GateTextField(adrNotes, { adrNotes = it }, "Uwagi ADR (opcj.)", singleLine = false)
                    }

                    // --- ROZWIJANA SEKCJA 3: Slot rampy, termin i uwagi ---
                    val scheduleHasError = slotConflict || invalidPlannedDate
                    GateCollapsibleFormSection(
                        title = "Slot rampy, termin i uwagi",
                        subtitle = "Rezerwacja okna 8–20, planowana data SLA i notatka",
                        expanded = expandSchedule,
                        statusBadgeText = when {
                            scheduleHasError -> "Konflikt / Błąd"
                            slotDayOffset != null -> slotRamp
                            scheduleFilledCount > 0 -> "Uzupełnione: $scheduleFilledCount"
                            else -> null
                        },
                        statusBadgeColor = if (scheduleHasError) MicroStatusError else SteelAccent,
                        testTagName = "gate_section_schedule",
                        onToggle = { expandSchedule = !expandSchedule }
                    ) {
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
                            if (slotConflict) {
                                Text(
                                    text = "Rampa $slotRamp w oknie ${slotWindow.label} zajęta przez ${selectedCreateSlotOccupancy?.occupiedByRef}.",
                                    color = MicroStatusError,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        GateTextField(
                            value = plannedDateText,
                            onValueChange = { plannedDateText = it },
                            label = "Planowana data SLA (dd.MM.yyyy HH:mm)",
                            testTagName = "gate_planned_date_input"
                        )
                        if (plannedDateResult is GateDateParseResult.Invalid) {
                            Text(plannedDateResult.message, color = MicroStatusError, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                        GateTextField(notes, { notes = it }, "Uwagi operacyjne (opcjonalnie)", singleLine = false)
                    }
                }

                // Inline live validation summary banner
                if (validationErrors.isNotEmpty() && (validationAttempted || invalidAdr || invalidCutOffDate || invalidPlannedDate || slotConflict)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MicroStatusError.copy(alpha = 0.11f), RoundedCornerShape(10.dp))
                            .border(1.dp, MicroStatusError.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("gate_delivery_validation_banner"),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        validationErrors.take(2).forEach { msg ->
                            Text("• $msg", color = MicroStatusError, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier
                            .weight(0.38f)
                            .height(48.dp)
                    ) {
                        Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    Button(
                        enabled = !busy,
                        onClick = {
                            if (validationErrors.isNotEmpty()) {
                                validationAttempted = true
                                if (invalidAdr || invalidCutOffDate) expandSafety = true
                                if (slotConflict || invalidPlannedDate) expandSchedule = true
                                return@Button
                            }
                            val bounds = slotDayOffset?.let { slotBoundsForDay(it, slotWindow) }
                            val plannedAtVal = when (plannedDateResult) {
                                is GateDateParseResult.Valid -> plannedDateResult.millis
                                GateDateParseResult.Empty -> bounds?.first
                                is GateDateParseResult.Invalid -> return@Button
                            }
                            val cutOffVal = (cutOffDateResult as? GateDateParseResult.Valid)?.millis
                            onSave(
                                GateNewDeliveryPayload(
                                    reference = reference.trim(),
                                    kind = kind,
                                    supplier = supplier.trim(),
                                    plannedUnits = planned.toIntOrNull() ?: 0,
                                    grossWeightKg = weight.replace(',', '.').toDoubleOrNull(),
                                    alley = alley.trim(),
                                    notes = notes.trim(),
                                    plannedAt = plannedAtVal,
                                    ramp = if (bounds != null) slotRamp else null,
                                    slotStartTime = bounds?.first,
                                    slotEndTime = bounds?.second,
                                    principal = principal.trim(),
                                    bookingRef = bookingRef.trim(),
                                    fileHbl = fileHbl.trim(),
                                    shipper = shipper.trim(),
                                    consignee = consignee.trim(),
                                    etd = etd.trim(),
                                    originKind = originKind,
                                    adrUnCode = adrUnCode.takeIf { it.length == 4 },
                                    adrClass = adrClass.trim().takeIf { it.isNotBlank() && adrUnCode.length == 4 },
                                    adrPackingGroup = adrPackingGroup.trim().takeIf { it.isNotBlank() && adrUnCode.length == 4 },
                                    adrNotes = if (adrUnCode.length == 4) adrNotes.trim() else "",
                                    sealNumbers = sealNumbers.trim(),
                                    priority = priority,
                                    containerType = containerType?.label,
                                    containerNumber = normalizeGateContainerNumber(containerNumber),
                                    cutOffAt = cutOffVal
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (validationErrors.isEmpty()) ButtonPrimaryBg else SteelSurface2,
                            contentColor = if (validationErrors.isEmpty()) ButtonPrimaryText else TextPrimary
                        ),
                        border = if (validationErrors.isEmpty()) null else BorderStroke(1.dp, BorderLight),
                        modifier = Modifier
                            .weight(0.62f)
                            .height(48.dp)
                            .testTag("gate_save_delivery_button")
                    ) {
                        Text(
                            text = if (validationErrors.isEmpty()) "ZAPISZ AWIZACJĘ" else "SPRAWDŹ DANE (${validationErrors.size})",
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}
