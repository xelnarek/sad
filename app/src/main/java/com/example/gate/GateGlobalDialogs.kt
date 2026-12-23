package com.example.gate

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.*
import java.util.Locale

private data class AdrPreset(
    val label: String,
    val unCode: String,
    val adrClass: String,
    val packingGroup: String
)

private val ADR_PRESETS = listOf(
    AdrPreset(label = "UN 3481 • Li-Ion (C:9, P:II)", unCode = "3481", adrClass = "9", packingGroup = "II"),
    AdrPreset(label = "UN 1263 • Farby (C:3, P:II)", unCode = "1263", adrClass = "3", packingGroup = "II"),
    AdrPreset(label = "UN 1950 • Aerozole (C:2.1)", unCode = "1950", adrClass = "2.1", packingGroup = ""),
    AdrPreset(label = "UN 3082 • Środow. (C:9, P:III)", unCode = "3082", adrClass = "9", packingGroup = "III"),
    AdrPreset(label = "UN 1993 • Ciecz palna (C:3, P:III)", unCode = "1993", adrClass = "3", packingGroup = "III")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GateEditDossierDialog(
    delivery: GateDelivery,
    onDismiss: () -> Unit,
    onSave: (
        principal: String,
        bookingRef: String,
        fileHbl: String,
        shipper: String,
        consignee: String,
        etd: String,
        originKind: String,
        sealNumbers: String,
        supplier: String,
        plannedUnits: Int,
        grossWeightKg: Double?,
        notes: String,
        priority: GateDeliveryPriority,
        containerType: String?,
        containerNumber: String?,
        cutOffAt: Long?
    ) -> Unit
) {
    var principal by remember(delivery) { mutableStateOf(delivery.principal) }
    var bookingRef by remember(delivery) { mutableStateOf(delivery.bookingRef) }
    var fileHbl by remember(delivery) { mutableStateOf(delivery.fileHbl) }
    var shipper by remember(delivery) { mutableStateOf(delivery.shipper) }
    var consignee by remember(delivery) { mutableStateOf(delivery.consignee) }
    var etd by remember(delivery) { mutableStateOf(delivery.etd) }
    var originKind by remember(delivery) { mutableStateOf(delivery.originKind.ifBlank { "PIERWOTNE" }) }
    var sealNumbers by remember(delivery) { mutableStateOf(delivery.sealNumbers) }
    var supplier by remember(delivery) { mutableStateOf(delivery.supplier) }
    var plannedUnits by remember(delivery) { mutableStateOf(delivery.plannedUnits.toString()) }
    var grossWeight by remember(delivery) { mutableStateOf(delivery.grossWeightKg?.let { formatGateWeightKg(it) }.orEmpty()) }
    var notes by remember(delivery) { mutableStateOf(delivery.notes) }
    var priority by remember(delivery) { mutableStateOf(delivery.priority) }
    var containerType by remember(delivery) { mutableStateOf(GateContainerType.fromRaw(delivery.containerType)) }
    var containerNumber by remember(delivery) { mutableStateOf(delivery.containerNumber.orEmpty()) }
    var cutOffText by remember(delivery) { mutableStateOf(delivery.cutOffAt?.let { formatGateDateTime(it) }.orEmpty()) }
    val cutOffParse = remember(cutOffText) { parseGateDateStrict(cutOffText, "CUT-OFF") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .navigationBarsPadding()
                .imePadding()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceCard)
                .border(1.dp, BorderLight, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, tint = SteelAccent, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("KARTOTEKA PRZESYŁKI CFS", color = SteelAccent, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        Text("Przesyłka ${delivery.reference} • ${delivery.kind.name}", color = TextMuted, fontSize = 10.5.sp)
                    }
                }

                GateTextField(principal, { principal = it }, "Zleceniodawca (Spedycja / Klient)", Modifier.fillMaxWidth())

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GateTextField(bookingRef, { bookingRef = it }, "Booking", Modifier.weight(1f))
                    GateTextField(fileHbl, { fileHbl = it }, "File / HBL", Modifier.weight(1f))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GateTextField(shipper, { shipper = it }, "Nadawca", Modifier.weight(1f))
                    GateTextField(consignee, { consignee = it }, "Odbiorca", Modifier.weight(1f))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GateTextField(etd, { etd = it }, "ETD (np. 2026-12-05)", Modifier.weight(1f))
                    GateTextField(sealNumbers, { sealNumbers = it }, "Plomby (oddziel przecinkiem)", Modifier.weight(1f))
                }

                Text("Pochodzenie przesyłki:", color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateChoiceButton("PIERWOTNE", originKind == "PIERWOTNE", Modifier.weight(1f), ButtonPrimaryBg) { originKind = "PIERWOTNE" }
                    GateChoiceButton("OBCE", originKind == "OBCE", Modifier.weight(1f), SegmentViolet) { originKind = "OBCE" }
                }

                GateTextField(supplier, { supplier = it }, "Przewoźnik / Transport", Modifier.fillMaxWidth())

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GateTextField(
                        value = plannedUnits,
                        onValueChange = { plannedUnits = it.filter(Char::isDigit) },
                        label = "Deklarowana ilość (szt.)",
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    GateTextField(
                        value = grossWeight,
                        onValueChange = { grossWeight = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = "Deklarowana waga (kg)",
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }

                Text("Priorytet i kontener / CUT-OFF:", color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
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
                            label = { Text(p.label, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                            colors = gateMonochromeChipColors(),
                            border = androidx.compose.foundation.BorderStroke(if (sel) 1.5.dp else 1.dp, if (sel) accent else BorderDark),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        )
                    }
                }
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
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                GateTextField(
                    value = containerNumber,
                    onValueChange = { containerNumber = it.uppercase().take(32) },
                    label = "Nr kontenera / naczepy (opcj.)",
                    modifier = Modifier.fillMaxWidth()
                )
                GateTextField(
                    value = cutOffText,
                    onValueChange = { cutOffText = it },
                    label = "Termin CUT-OFF (dd.MM.yyyy HH:mm)",
                    modifier = Modifier.fillMaxWidth()
                )
                if (cutOffParse is GateDateParseResult.Invalid) {
                    Text(cutOffParse.message, color = MicroStatusError, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }

                GateTextField(notes, { notes = it }, "Uwagi operacyjne", Modifier.fillMaxWidth())

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("ANULUJ", color = TextMuted, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        enabled = cutOffParse !is GateDateParseResult.Invalid,
                        onClick = {
                            onSave(
                                principal.trim(),
                                bookingRef.trim(),
                                fileHbl.trim(),
                                shipper.trim(),
                                consignee.trim(),
                                etd.trim(),
                                originKind,
                                sealNumbers.trim(),
                                supplier.trim(),
                                plannedUnits.toIntOrNull()?.coerceAtLeast(1) ?: delivery.plannedUnits,
                                grossWeight.replace(',', '.').toDoubleOrNull(),
                                notes.trim(),
                                priority,
                                containerType?.label,
                                normalizeGateContainerNumber(containerNumber),
                                (cutOffParse as? GateDateParseResult.Valid)?.millis
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("gate_save_dossier_btn")
                    ) {
                        Text("ZAPISZ KARTOTEKĘ", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GateAdrDialog(
    delivery: GateDelivery,
    onDismiss: () -> Unit,
    onSaveAdr: (unCode: String?, adrClass: String?, packingGroup: String?, adrNotes: String) -> Unit
) {
    var unCode by remember(delivery) { mutableStateOf(delivery.adrUnCode.orEmpty()) }
    var adrClass by remember(delivery) { mutableStateOf(delivery.adrClass.orEmpty()) }
    var packingGroup by remember(delivery) { mutableStateOf(delivery.adrPackingGroup.orEmpty()) }
    var adrNotes by remember(delivery) { mutableStateOf(delivery.adrNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlobalAdrDiamondBadge(modifier = Modifier.size(28.dp))
                Column {
                    Text("UZUPEŁNIJ UN / ADR", color = TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    Text("Przesyłka ${delivery.reference}", color = TextMuted, fontSize = 10.5.sp)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Szybkie szablony ADR:", color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ADR_PRESETS.forEach { preset ->
                        val isPresetSelected = unCode == preset.unCode && adrClass == preset.adrClass
                        FilterChip(
                            selected = isPresetSelected,
                            onClick = {
                                unCode = preset.unCode
                                adrClass = preset.adrClass
                                packingGroup = preset.packingGroup
                            },
                            label = { Text(preset.label, fontSize = 10.sp) },
                            colors = gateMonochromeChipColors(),
                            border = gateMonochromeChipBorder(isPresetSelected),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                GateTextField(
                    value = unCode,
                    onValueChange = { unCode = it.filter(Char::isDigit).take(4) },
                    label = "4-cyfrowy numer UN (np. 3481) *",
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTagName = "gate_adr_un_input"
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GateTextField(
                        value = adrClass,
                        onValueChange = { adrClass = it },
                        label = "Klasa ADR (np. 9, 3)",
                        modifier = Modifier.weight(1f)
                    )
                    GateTextField(
                        value = packingGroup,
                        onValueChange = { packingGroup = it.uppercase(Locale.ROOT) },
                        label = "Grupa pak. (I / II / III)",
                        modifier = Modifier.weight(1f)
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("I", "II", "III").forEach { grp ->
                        val isGrpSelected = packingGroup.equals(grp, ignoreCase = true)
                        FilterChip(
                            selected = isGrpSelected,
                            onClick = { packingGroup = grp },
                            label = { Text("Grupa $grp", fontSize = 10.sp) },
                            colors = gateMonochromeChipColors(),
                            border = gateMonochromeChipBorder(isGrpSelected),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                GateTextField(
                    value = adrNotes,
                    onValueChange = { adrNotes = it },
                    label = "Opis techniczny / nalepki ostrzegawcze",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveAdr(
                        unCode.trim().ifBlank { null },
                        adrClass.trim().ifBlank { null },
                        packingGroup.trim().ifBlank { null },
                        adrNotes.trim()
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                modifier = Modifier.height(48.dp).testTag("gate_save_adr_btn")
            ) {
                Text("ZAPISZ ADR", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
internal fun GateCirReportDialog(
    delivery: GateDelivery,
    onDismiss: () -> Unit,
    onSaveCir: (cirStatus: String, cirNotes: String) -> Unit
) {
    var cirStatus by remember(delivery) { mutableStateOf(delivery.cirStatus?.takeIf { it == "OK" || it == "IRREGULARITY" } ?: "OK") }
    var cirNotes by remember(delivery) { mutableStateOf(delivery.cirNotes) }
    val valid = cirStatus == "OK" || cirNotes.trim().length >= 3

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Checklist, contentDescription = null, tint = SteelAccent, modifier = Modifier.size(22.dp))
                Column {
                    Text("RAPORT C.I.R.", color = SteelAccent, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    Text("Kontrola stanu przesyłki ${delivery.reference}", color = TextMuted, fontSize = 10.5.sp)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateChoiceButton("OK • BEZ UWAG", cirStatus == "OK", Modifier.weight(1f), SegmentEmerald) {
                        cirStatus = "OK"
                    }
                    GateChoiceButton("NIEZGODNOŚĆ", cirStatus == "IRREGULARITY", Modifier.weight(1f), MicroStatusError) {
                        cirStatus = "IRREGULARITY"
                    }
                }
                GateTextField(
                    value = cirNotes,
                    onValueChange = { cirNotes = it },
                    label = if (cirStatus == "IRREGULARITY") {
                        "Opis uszkodzeń / braków (min. 3 znaki) *"
                    } else {
                        "Uwagi kontrolne C.I.R. (opcjonalnie)"
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTagName = "gate_cir_notes_input"
                )
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = { onSaveCir(cirStatus, cirNotes.trim()) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (cirStatus == "OK") ButtonPrimaryBg else MicroStatusError,
                    contentColor = ButtonPrimaryText
                ),
                modifier = Modifier.height(48.dp).testTag("gate_save_cir_btn")
            ) {
                Text("ZAPISZ C.I.R.", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
internal fun GateAdminReportDialog(
    delivery: GateDelivery,
    units: List<GateUnit>,
    photos: List<GatePhoto>,
    onDismiss: () -> Unit,
    onConfirmSendReport: (reportNote: String) -> Unit
) {
    var reportNote by remember(delivery) { mutableStateOf("") }
    val weightSummary = remember(delivery, units) { computeDeliveryCumulativeWeight(delivery, units) }
    val unitDiscrepancy = units.size - delivery.plannedUnits

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Assessment, contentDescription = null, tint = SteelAccent, modifier = Modifier.size(22.dp))
                Column {
                    Text("DANE RAPORTU ADMINISTRACJI", color = SteelAccent, fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
                    Text("Weryfikacja 100% i przekazanie do spedycji", color = TextMuted, fontSize = 10.5.sp)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Przesyłka: ${delivery.reference} (${delivery.kind.name})", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                Text(
                    "Booking: ${delivery.bookingRef.ifBlank { "—" }} • HBL: ${delivery.fileHbl.ifBlank { "—" }}",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
                Text(
                    "Ilość na paletach: ${units.size} / deklarowano ${delivery.plannedUnits} szt.",
                    color = if (unitDiscrepancy == 0) SegmentEmerald else MicroStatusWarning,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                )
                Text(
                    "Rzeczywista waga brutto: ${weightSummary.effectiveTotalWeightKg?.let { "${formatGateWeightKg(it)} kg" } ?: "nie podano"}",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
                Text(
                    "Dokumentacja zdjęciowa: ${photos.size} zdj. • C.I.R.: ${delivery.cirStatus ?: "nie uzupełniono"}",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
                Text(
                    "ADR: ${if (delivery.hasAdr) delivery.formatAdrBadge() else "Brak"}",
                    color = if (delivery.hasAdr) MicroStatusWarning else TextMuted,
                    fontSize = 11.sp
                )

                if (unitDiscrepancy != 0) {
                    val sign = if (unitDiscrepancy > 0) "+" else ""
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(SurfaceInput)
                            .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Warning, contentDescription = null, tint = MicroStatusWarning, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Rozbieżność ilościowa ($sign$unitDiscrepancy szt.) zostanie uwzględniona w raporcie.",
                            color = MicroStatusWarning,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                GateTextField(
                    value = reportNote,
                    onValueChange = { reportNote = it },
                    label = "Adnotacja dla administracji / spedytora (opcjonalnie)",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmSendReport(reportNote.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                modifier = Modifier.height(48.dp).testTag("gate_confirm_send_report_btn")
            ) {
                Text("PRZEKAŻ RAPORT 100%", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GateRelocateDeliveryDialog(
    delivery: GateDelivery,
    stagingUnitsCount: Int,
    onDismiss: () -> Unit,
    onConfirmRelocate: (newLocation: String, applyToUnits: Boolean) -> Unit
) {
    var newLocation by remember(delivery) { mutableStateOf(delivery.alley) }
    var applyToUnits by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = SegmentViolet, modifier = Modifier.size(22.dp))
                Column {
                    Text("ZMIEŃ LOKACJĘ MAGAZYNOWĄ", color = SegmentViolet, fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
                    Text("Przesyłka ${delivery.reference} • Obecnie: ${delivery.alley}", color = TextMuted, fontSize = 10.5.sp)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GateTextField(
                    value = newLocation,
                    onValueChange = { newLocation = it.uppercase(Locale.ROOT) },
                    label = "Nowa alejka / strefa kontenerowa (bez regałów, np. ML-10) *",
                    modifier = Modifier.fillMaxWidth(),
                    testTagName = "gate_relocate_input"
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GATE_STANDARD_ALLEYS.forEach { alley ->
                        val isAlleySelected = newLocation.equals(alley, ignoreCase = true)
                        FilterChip(
                            selected = isAlleySelected,
                            onClick = { newLocation = alley },
                            label = { Text(alley, fontWeight = FontWeight.Bold, fontSize = 10.sp) },
                            colors = gateMonochromeChipColors(),
                            border = gateMonochromeChipBorder(isAlleySelected),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                if (stagingUnitsCount > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = applyToUnits,
                            onCheckedChange = { applyToUnits = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = ButtonPrimaryBg,
                                checkmarkColor = ButtonPrimaryText,
                                uncheckedColor = TextMuted
                            )
                        )
                        Text(
                            text = "Przenieś również palety na stanie ($stagingUnitsCount szt.) do tej lokacji",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = newLocation.isNotBlank(),
                onClick = { onConfirmRelocate(newLocation.trim(), applyToUnits) },
                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                modifier = Modifier.height(48.dp).testTag("gate_confirm_relocate_btn")
            ) {
                Text("ZMIEŃ LOKACJĘ", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GateUnitSealDialog(
    unit: GateUnit,
    defaultLocation: String,
    onDismiss: () -> Unit,
    onSave: (
        sealNumber: String,
        location: String,
        packageCount: Int,
        grossWeightKg: Double?,
        origin: String
    ) -> Unit
) {
    var sealNumber by remember(unit) { mutableStateOf(unit.sealNumber) }
    var location by remember(unit, defaultLocation) { mutableStateOf(unit.location.ifBlank { defaultLocation }) }
    var packageCount by remember(unit) { mutableStateOf(unit.packageCount.coerceAtLeast(1).toString()) }
    var grossWeight by remember(unit) { mutableStateOf(unit.grossWeightKg?.let { formatGateWeightKg(it) }.orEmpty()) }
    var origin by remember(unit) { mutableStateOf(unit.origin.ifBlank { "OBCE" }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = SegmentAmber, modifier = Modifier.size(20.dp))
                Column {
                    Text("PLOMBA I PARAMETRY PALETY", color = SegmentAmber, fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
                    Text(
                        text = "${unit.externalCode} • ${unit.formatDimensionsStar() ?: "brak wymiarów"}",
                        color = TextMuted,
                        fontSize = 10.5.sp
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GateTextField(
                    value = sealNumber,
                    onValueChange = { sealNumber = it },
                    label = "Numer plomby zabezpieczającej (np. PL-984120)",
                    modifier = Modifier.fillMaxWidth(),
                    testTagName = "gate_unit_seal_input"
                )
                GateTextField(
                    value = location,
                    onValueChange = { location = it.uppercase(Locale.ROOT) },
                    label = "Lokacja palety (np. ML-10)",
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GATE_STANDARD_ALLEYS.forEach { alley ->
                        val isAlleySelected = location.equals(alley, ignoreCase = true)
                        FilterChip(
                            selected = isAlleySelected,
                            onClick = { location = alley },
                            label = { Text(alley, fontWeight = FontWeight.Bold, fontSize = 10.sp) },
                            colors = gateMonochromeChipColors(),
                            border = gateMonochromeChipBorder(isAlleySelected),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GateTextField(
                        value = packageCount,
                        onValueChange = { packageCount = it.filter(Char::isDigit) },
                        label = "Liczba opakowań",
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    GateTextField(
                        value = grossWeight,
                        onValueChange = { grossWeight = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = "Waga brutto (kg)",
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateChoiceButton("OBCE", origin == "OBCE", Modifier.weight(1f), SegmentViolet) { origin = "OBCE" }
                    GateChoiceButton("PIERWOTNE", origin == "PIERWOTNE", Modifier.weight(1f), ButtonPrimaryBg) { origin = "PIERWOTNE" }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        sealNumber.trim(),
                        location.trim().ifBlank { defaultLocation },
                        packageCount.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                        grossWeight.replace(',', '.').toDoubleOrNull(),
                        origin
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                modifier = Modifier.height(48.dp).testTag("gate_save_unit_seal_btn")
            ) {
                Text("ZAPISZ PLOMBĘ", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
            }
        }
    )
}
