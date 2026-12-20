package com.example.gate

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.components.HudReticleCornerOverlay
import com.example.ui.components.SectorRingGauge
import com.example.ui.components.pulseGlowBorder
import com.example.ui.components.uhdAmbientBackdrop
import com.example.ui.theme.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GateDispatchLoadingModal(
    dispatch: GateDispatch,
    dispatchUnits: List<GateDispatchUnitItem>,
    allUnits: List<GateUnit> = dispatchUnits.map { it.unit },
    deliveries: List<GateDelivery>,
    transports: List<GateTransportVisit>,
    lastLoadOutcome: GateDispatchScanOutcome?,
    reopenHistory: List<GateDispatchReopenEvent>,
    canDispatch: Boolean,
    canManage: Boolean,
    busy: Boolean,
    scannedLoadCode: String,
    onScannedLoadCodeConsumed: () -> Unit,
    onScanForDispatch: (dispatchId: String, code: String) -> Unit,
    onRequestScanForLoad: () -> Unit,
    onCompleteDispatch: (dispatchId: String) -> Unit,
    onPrintDispatchManifest: (GateDispatch) -> Unit,
    onReopenDispatch: (dispatchId: String, reason: String) -> Unit,
    onDeleteDispatch: (GateDispatch) -> Unit,
    onOpenLinkedDelivery: (GateDelivery) -> Unit,
    onOpenLinkedTransport: (GateTransportVisit) -> Unit,
    onCreateTransportForPackage: (GateTransportPrefill) -> Unit = {},
    onConfirmSuggestedLinks: (GateTransportVisit, GateDelivery?, GateDispatch?) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit
) {
    var loadCode by remember(dispatch.id) { mutableStateOf("") }
    var reopenReason by remember(dispatch.id) { mutableStateOf("") }

    LaunchedEffect(scannedLoadCode, dispatch.id) {
        if (scannedLoadCode.isNotBlank()) {
            loadCode = scannedLoadCode
            onScannedLoadCodeConsumed()
            onScanForDispatch(dispatch.id, scannedLoadCode)
        }
    }

    val isClosed = dispatch.completedAt != null
    val isAllLoaded = dispatch.unitCount > 0 && dispatch.loadedCount >= dispatch.unitCount
    val segment = dispatchWorkSegment(dispatch)
    val modalAccent = when {
        isClosed -> TextSecondary
        isAllLoaded -> MicroStatusLive
        segment == GateWorkSegment.RECEIVED -> TextPrimary
        else -> MicroStatusWarning
    }
    val deliveriesById = remember(deliveries) { deliveries.associateBy { it.id } }
    val resolvedUnits = remember(allUnits, dispatchUnits) {
        if (allUnits.isNotEmpty()) allUnits else dispatchUnits.map { it.unit }
    }
    val logisticsPackage = remember(dispatch, deliveries, resolvedUnits, transports) {
        resolvePackageForDispatch(
            dispatch = dispatch,
            deliveries = deliveries,
            allUnits = resolvedUnits,
            dispatches = listOf(dispatch),
            transports = transports
        )
    }
    val totalKg = remember(dispatchUnits) { dispatchUnits.mapNotNull { it.unit.grossWeightKg }.sum() }
    val loadedKg = remember(dispatchUnits) { dispatchUnits.filter { it.loadedAt != null }.mapNotNull { it.unit.grossWeightKg }.sum() }
    val loadRatio = if (dispatch.unitCount > 0) (dispatch.loadedCount.toFloat() / dispatch.unitCount.toFloat()).coerceIn(0f, 1f) else 0f
    val animatedRatio by animateFloatAsState(
        targetValue = loadRatio,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "modalDispatchRatio_${dispatch.id}"
    )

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
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Sticky Modal Header
                Row(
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
                        .padding(horizontal = 6.dp, vertical = 6.dp),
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
                            .testTag("gate_dispatch_loading_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Powrót do listy", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("LISTA", fontSize = 11.sp, fontWeight = FontWeight.Black)
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dispatch.reference,
                            color = TextPrimary,
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(dispatch.vehicle)
                                if (dispatch.carrier.isNotBlank()) append(" • ${dispatch.carrier}")
                                dispatch.ramp?.let { append(" • $it") }
                            },
                            color = modalAccent,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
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
                        color = modalAccent,
                        isPulsing = !isClosed && dispatch.loadedCount > 0
                    )

                    if (canDispatch || canManage) {
                        IconButton(
                            enabled = !busy,
                            onClick = { onDeleteDispatch(dispatch) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("gate_delete_active_dispatch_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Usuń wydanie ${dispatch.reference}",
                                tint = MicroStatusError,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Progress & Linked Entities Overview
                    item(key = "modal_dispatch_summary") {
                        GateStatusAccentCard(
                            accent = modalAccent,
                            isArchiveMuted = isClosed
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SectorRingGauge(
                                    progress = loadRatio,
                                    accentColor = modalAccent,
                                    centerLabel = "${dispatch.loadedCount}/${dispatch.unitCount}",
                                    size = 52.dp,
                                    strokeWidth = 4.dp,
                                    isComplete = isAllLoaded || isClosed
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = when {
                                                isClosed -> "WYDANIE ZAKOŃCZONE"
                                                isAllLoaded -> "KOMPLET DO ZAMKNIĘCIA"
                                                else -> "POSTĘP ZAŁADUNKU"
                                            },
                                            color = TextPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = "${dispatch.loadedCount}/${dispatch.unitCount} szt.",
                                            color = modalAccent,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { animatedRatio },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        color = modalAccent,
                                        trackColor = SurfaceInput
                                    )
                                    if (totalKg > 0.0) {
                                        Text(
                                            text = "Waga załadowana: ${formatGateWeightKg(loadedKg)} / ${formatGateWeightKg(totalKg)} kg",
                                            color = TextSecondary,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp
                                        )
                                    }
                                    dispatch.slotStartTime?.let { slotStart ->
                                        Text(
                                            text = "Slot rampowy: ${dispatch.ramp ?: "—"} • ${formatSlotRange(slotStart, dispatch.slotEndTime)}",
                                            color = ChromeSilver,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                        }
                    }

                    item(key = "modal_dispatch_package") {
                        GateLogisticsPackageCard(
                            pkg = logisticsPackage,
                            currentFocus = GateLogisticsCurrentFocus.DISPATCH,
                            canModify = (canDispatch || canManage) && !isClosed,
                            onOpenDelivery = { del ->
                                onDismiss()
                                onOpenLinkedDelivery(del)
                            },
                            onOpenTransport = { tr ->
                                onDismiss()
                                onOpenLinkedTransport(tr)
                            },
                            onCreateTransportForPackage = {
                                onDismiss()
                                onCreateTransportForPackage(
                                    GateTransportPrefill(
                                        licensePlate = dispatch.vehicle,
                                        carrier = dispatch.carrier.ifBlank { logisticsPackage.effectiveCarrier.orEmpty() },
                                        referenceNumber = dispatch.reference,
                                        deliveryId = logisticsPackage.primaryDelivery?.id,
                                        dispatchId = dispatch.id
                                    )
                                )
                            },
                            onConfirmSuggestedLinks = onConfirmSuggestedLinks
                        )
                    }

                    // Active Loading Scan Form
                    if (!isClosed && canDispatch) {
                        item(key = "modal_dispatch_scan_hud") {
                            GateSectionCard(
                                title = "WERYFIKACJA SKANU ZAŁADUNKU",
                                subtitle = "Zeskanuj paletę/karton przy bramie przed wjazdem na naczepę lub kontener.",
                                accent = modalAccent
                            ) {
                                if (lastLoadOutcome != null && lastLoadOutcome.dispatchId == dispatch.id) {
                                    val outcomeColor = when (lastLoadOutcome.verdict) {
                                        GateDispatchScanVerdict.LOADED_OK -> MicroStatusLive
                                        GateDispatchScanVerdict.DUPLICATE_LOADED, GateDispatchScanVerdict.UNASSIGNED_IN_STAGING -> MicroStatusWarning
                                        GateDispatchScanVerdict.WRONG_DISPATCH, GateDispatchScanVerdict.BLOCKED, GateDispatchScanVerdict.UNKNOWN_CODE -> MicroStatusError
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(SurfaceInput)
                                            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                                    ) {
                                        HudReticleCornerOverlay(
                                            accentColor = outcomeColor,
                                            cornerLength = 10.dp,
                                            strokeWidth = 1.5.dp,
                                            modifier = Modifier.matchParentSize()
                                        )
                                        AnimatedContent(
                                            targetState = Triple(lastLoadOutcome.scannedCode, lastLoadOutcome.verdict, lastLoadOutcome.message),
                                            transitionSpec = {
                                                (fadeIn(tween(180)) + scaleIn(
                                                    initialScale = 0.96f,
                                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                                )) togetherWith fadeOut(tween(120))
                                            },
                                            label = "dispatchLoadOutcomeHud"
                                        ) { _ ->
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "WERYFIKACJA: ${lastLoadOutcome.scannedCode}",
                                                        color = TextPrimary,
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                    GateStatusBadge(
                                                        text = when (lastLoadOutcome.verdict) {
                                                            GateDispatchScanVerdict.LOADED_OK -> "ZGODNE"
                                                            GateDispatchScanVerdict.DUPLICATE_LOADED -> "DUPLIKAT"
                                                            GateDispatchScanVerdict.WRONG_DISPATCH -> "INNE WYDANIE"
                                                            GateDispatchScanVerdict.UNASSIGNED_IN_STAGING -> "W STREFIE"
                                                            GateDispatchScanVerdict.BLOCKED -> "BLOKADA"
                                                            GateDispatchScanVerdict.UNKNOWN_CODE -> "NIEZNANY"
                                                        },
                                                        color = outcomeColor
                                                    )
                                                }
                                                Text(lastLoadOutcome.message, color = outcomeColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
                                        value = loadCode,
                                        onValueChange = { loadCode = it },
                                        label = "Kod E-Bramy do załadunku",
                                        modifier = Modifier.weight(1f),
                                        clearable = true,
                                        testTagName = "gate_load_scan_input"
                                    )
                                    IconButton(
                                        onClick = onRequestScanForLoad,
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(ButtonPrimaryBg)
                                            .border(1.dp, ButtonPrimaryBg, RoundedCornerShape(12.dp))
                                            .testTag("gate_scan_load_camera_button")
                                    ) {
                                        Icon(Icons.Filled.QrCodeScanner, contentDescription = "Skanuj załadunek aparatem", tint = ButtonPrimaryText)
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        enabled = !busy && loadCode.isNotBlank(),
                                        onClick = {
                                            onScanForDispatch(dispatch.id, loadCode)
                                            loadCode = ""
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("gate_confirm_load_button")
                                    ) {
                                        Text("POTWIERDŹ SKAN", fontWeight = FontWeight.Black, fontSize = 11.sp)
                                    }
                                    Button(
                                        enabled = !busy && isAllLoaded,
                                        onClick = { onCompleteDispatch(dispatch.id) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ButtonPrimaryBg,
                                            contentColor = ButtonPrimaryText,
                                            disabledContainerColor = SurfaceInput,
                                            disabledContentColor = TextMuted
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("gate_complete_dispatch_button")
                                    ) {
                                        Text("ZAMKNIJ WYDANIE", fontWeight = FontWeight.Black, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    // Zebra Manifest Action + Manager Reopen
                    item(key = "modal_dispatch_manifest_and_reopen") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = !busy && dispatch.unitCount > 0,
                                onClick = { onPrintDispatchManifest(dispatch) },
                                border = BorderStroke(1.dp, BorderLight),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("gate_dispatch_manifest_zebra_button")
                            ) {
                                Icon(Icons.Filled.Print, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ETYKIETA ZBIORCZA ZEBRA (MANIFEST)", color = ChromePlatinum, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }

                            if (isClosed && canManage) {
                                GateStatusAccentCard(accent = MicroStatusWarning) {
                                    Text(
                                        "KONTROLA KIEROWNIKA — PONOWNE OTWARCIE",
                                        color = MicroStatusWarning,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                    Text(
                                        "Ponowne otwarcie resetuje skany załadunku. Wymagane uzasadnienie (min. 8 znaków).",
                                        color = TextSecondary,
                                        fontSize = 10.5.sp
                                    )
                                    GateTextField(
                                        value = reopenReason,
                                        onValueChange = { reopenReason = it },
                                        label = "Powód ponownego otwarcia (min. 8 znaków)",
                                        singleLine = false,
                                        testTagName = "gate_reopen_reason_input"
                                    )
                                    Button(
                                        enabled = !busy && reopenReason.trim().length >= 8,
                                        onClick = {
                                            onReopenDispatch(dispatch.id, reopenReason)
                                            reopenReason = ""
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = MicroStatusWarning, contentColor = OnNeonInk),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("gate_reopen_dispatch_button")
                                    ) {
                                        Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("OTWÓRZ PONOWNIE JAKO KIEROWNIK", fontWeight = FontWeight.Black, fontSize = 11.sp)
                                    }
                                    if (reopenHistory.isNotEmpty()) {
                                        HorizontalDivider(color = BorderDark)
                                        reopenHistory.forEach { ev ->
                                            Text(
                                                "${ev.reopenedBy} • ${ev.reason} • ${formatGateDateTime(ev.reopenedAt)}",
                                                color = TextMuted,
                                                fontSize = 10.5.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Unit List
                    item(key = "modal_dispatch_units_header") {
                        Text(
                            text = "LISTA JEDNOSTEK WYDANIA (${dispatchUnits.size})",
                            color = ChromeSilver,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    items(dispatchUnits, key = { it.unit.id }) { item ->
                        val isLoaded = item.loadedAt != null
                        val unitAccent = if (isLoaded) MicroStatusLive else MicroStatusWarning
                        val delRef = deliveriesById[item.unit.deliveryId]?.reference
                        val weightInfo = item.unit.grossWeightKg?.let { "${formatGateWeightKg(it)} kg" }
                        val locInfo = item.unit.location.takeIf { it.isNotBlank() }?.let { "Strefa $it" }
                        val subInfo = listOfNotNull(delRef, item.unit.unitType, weightInfo, locInfo).joinToString(" • ")

                        GateStatusAccentCard(accent = unitAccent) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isLoaded) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = unitAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(item.unit.externalCode, color = TextPrimary, style = AwbMonoStyle, fontSize = 12.sp)
                                    if (subInfo.isNotBlank()) {
                                        Text(subInfo, color = TextMuted, fontSize = 10.sp)
                                    }
                                }
                                GateStatusBadge(
                                    text = if (isLoaded) "ZAŁADOWANO" else "OCZEKUJE",
                                    color = unitAccent
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
