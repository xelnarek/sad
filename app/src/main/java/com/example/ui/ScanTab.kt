package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aistudio.kapikluska.kf5f.R
import com.example.data.AwbValidator
import com.example.ui.components.CameraScannerView
import com.example.ui.components.HudReticleCornerOverlay
import com.example.ui.components.ProcessingHUDIndicator
import com.example.ui.components.SectorRingGauge
import com.example.ui.components.pulseGlowBorder
import com.example.ui.components.shimmerLoading
import com.example.ui.components.tactilePressScale
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import kotlinx.coroutines.launch

import com.example.util.WarehouseFormatters
private val SCAN_STATUS_OPTIONS = listOf("OCZEKIWANIE", "ZOSTAJE")
private val SCAN_SECTOR_GRID_PAIRS = listOf(listOf("PATON", "B25"), listOf("B10", "WC"))
private val SCAN_HISTORY_FILTERS = listOf("WSZYSTKIE", "DHL", "FEDEX", "INNE", "PATON", "B25", "B10", "WC", "ZOSTAJE")
private val SCAN_SECTOR_KEYS = listOf("PATON", "B25", "B10", "WC")
private val VALID_SCAN_DESTS = setOf("PATON", "B25", "B10", "WC", "ZOSTAJE")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class, ExperimentalLayoutApi::class)
@Composable
fun ScanTab(viewModel: AppViewModel) {
    var barcode by remember { mutableStateOf("") }
    var isLiveCameraActive by remember { mutableStateOf(false) }
    var cameraScanBehavior by remember { mutableStateOf("continuous") }
    var scanDelayMs by remember { mutableLongStateOf(2000L) }
    var useHighRes1080p by remember { mutableStateOf(false) }
    var showQuickPasteDialog by remember { mutableStateOf(false) }
    var quickPasteText by remember { mutableStateOf("") }
    var quickPasteStatus by remember { mutableStateOf("OCZEKIWANIE") }

    var historyFilter by remember { mutableStateOf("WSZYSTKIE") }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val cameraPermissionState = rememberPermissionState(android.Manifest.permission.CAMERA)

    val isScanProcessing by viewModel.isScanProcessing.collectAsStateWithLifecycle()
    val scanStatus by viewModel.scanStatus.collectAsStateWithLifecycle()
    val recentHistory by viewModel.recentScanHistory.collectAsStateWithLifecycle()
    val inboundPackages by viewModel.inboundPackages.collectAsStateWithLifecycle()
    val historyPackages by viewModel.historyPackages.collectAsStateWithLifecycle()
    val carrierScanFilter by viewModel.carrierScanFilter.collectAsStateWithLifecycle()
    val multiColliStepByStep by viewModel.multiColliStepByStep.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdminState.collectAsStateWithLifecycle()
    val hasAdminAccess = isAdmin || viewModel.isAdmin()

    val (pendingCount, zostajeCount) = remember(inboundPackages) {
        var pending = 0
        var zostaje = 0
        for (pkg in inboundPackages) {
            when (pkg.status) {
                "OCZEKIWANIE" -> pending++
                "ZOSTAJE" -> zostaje++
            }
        }
        pending to zostaje
    }
    val issuedCount = historyPackages.size
    val inboundByAwb = remember(inboundPackages) { inboundPackages.associateBy { it.awb } }
    val doneCounts = remember(historyPackages) { historyPackages.groupBy { it.dest } }
    val totalCounts = remember(inboundPackages) { inboundPackages.groupBy { it.dest } }
    val doneColli = remember(doneCounts) { doneCounts.mapValues { entry -> entry.value.sumOf { it.colli ?: 1 } } }
    val totalInboundColli = remember(totalCounts) { totalCounts.mapValues { entry -> entry.value.sumOf { it.colli ?: 1 } } }

    val historyCounts = remember(recentHistory) {
        val counts = mutableMapOf<String, Int>()
        counts["WSZYSTKIE"] = recentHistory.size
        for (entry in recentHistory) {
            val carrier = WarehouseFormatters.normalizeCarrier(awb = entry.awb)
            counts[carrier] = (counts[carrier] ?: 0) + 1
            if (entry.dest in VALID_SCAN_DESTS) {
                counts[entry.dest] = (counts[entry.dest] ?: 0) + 1
            }
        }
        counts
    }

    val filteredHistory = remember(recentHistory, historyFilter) {
        recentHistory.filter { entry ->
            when (historyFilter) {
                "WSZYSTKIE" -> true
                "DHL" -> WarehouseFormatters.normalizeCarrier(awb = entry.awb) == WarehouseFormatters.CARRIER_DHL
                "FEDEX" -> WarehouseFormatters.normalizeCarrier(awb = entry.awb) == WarehouseFormatters.CARRIER_FEDEX
                "INNE" -> WarehouseFormatters.normalizeCarrier(awb = entry.awb) == WarehouseFormatters.CARRIER_OTHER
                "PATON" -> entry.dest == "PATON"
                "B25" -> entry.dest == "B25"
                "B10" -> entry.dest == "B10"
                "WC" -> entry.dest == "WC"
                "ZOSTAJE" -> entry.dest == "ZOSTAJE"
                else -> true
            }
        }
    }

    val statusColor by animateColorAsState(
        targetValue = when {
            scanStatus.isError || scanStatus.dest == "ERROR" -> MicroStatusError
            scanStatus.dest == "PATON" -> NeonPaton
            scanStatus.dest == "B25" -> NeonB25
            scanStatus.dest == "B10" -> NeonB10
            scanStatus.dest == "WC" -> NeonWc
            scanStatus.dest == "ZOSTAJE" -> SegmentEmerald
            scanStatus.dest.isNotBlank() -> SegmentEmerald
            else -> BorderDark
        },
        label = "statusColor"
    )

    if (showQuickPasteDialog) {
        AlertDialog(
            onDismissRequest = { showQuickPasteDialog = false },
            title = {
                Text(
                    "Wklejanie Paczek Masowo",
                    color = TextPrimary,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Wklej listę numerów lub treść z maila. Wybierz status docelowy:",
                        fontSize = 11.sp,
                        color = TextSecondary,
                        lineHeight = 14.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SCAN_STATUS_OPTIONS.forEach { st ->
                            val isSel = quickPasteStatus == st
                            val stAccent = if (st == "OCZEKIWANIE") SegmentAmber else SegmentEmerald
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSel) stAccent.copy(alpha = 0.14f) else SurfaceInput)
                                    .border(1.dp, if (isSel) stAccent else BorderDark, RoundedCornerShape(8.dp))
                                    .clickable { quickPasteStatus = st },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Icon(
                                        imageVector = if (st == "OCZEKIWANIE") Icons.Outlined.Schedule else Icons.Outlined.Inventory2,
                                        contentDescription = null,
                                        tint = if (isSel) stAccent else TextSecondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        st,
                                        color = if (isSel) stAccent else TextSecondary,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = quickPasteText,
                        onValueChange = { quickPasteText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(126.dp),
                        placeholder = {
                            Text(
                                "Wklej numery lub wiersze:\n1234567890\n0987654321;2;15.5\n1122334455;PATON",
                                color = TextMuted,
                                fontSize = 11.sp,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        },
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = TextPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = SteelAccent,
                            unfocusedBorderColor = BorderDark,
                            focusedContainerColor = SurfaceInput,
                            unfocusedContainerColor = SurfaceInput
                        ),
                        shape = RoundedCornerShape(10.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                val clip = clipboard.getText()?.text
                                if (!clip.isNullOrBlank()) {
                                    quickPasteText = clip
                                }
                            }
                        ) {
                            Icon(Icons.Outlined.ContentPaste, contentDescription = null, tint = SteelAccent, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("WKLEJ ZE SCHOWKA", color = SteelAccent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (quickPasteText.isNotBlank()) {
                            viewModel.parseAndImportFlexible(quickPasteText, importTarget = "package", directToDb = true, defaultStatus = quickPasteStatus)
                            quickPasteText = ""
                            showQuickPasteDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        if (quickPasteStatus == "OCZEKIWANIE") "ZAPISZ (OCZEKIWANIE)" else "ZAPISZ (ZOSTAJE)",
                        color = ButtonPrimaryText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showQuickPasteDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item(key = "scan_stats") {
                // Single concise workflow summary strip (top-bar B:/W: duplicate removed in ETAP 2)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WorkflowStatCard(
                        label = "OCZEKUJE",
                        count = pendingCount,
                        accent = MicroStatusWarning,
                        modifier = Modifier.weight(1f)
                    )
                    WorkflowStatCard(
                        label = "ZOSTAJE",
                        count = zostajeCount,
                        accent = MicroStatusLive,
                        modifier = Modifier.weight(1f)
                    )
                    WorkflowStatCard(
                        label = "WYDANE",
                        count = issuedCount,
                        accent = SteelAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item(key = "scan_camera") {
                // Embedded Camera Scanner Box
                AnimatedVisibility(
                    visible = isLiveCameraActive,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .background(SurfaceDark, RoundedCornerShape(14.dp))
                            .border(1.dp, BorderLight, RoundedCornerShape(14.dp))
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.CameraAlt, "Kamera", tint = ChromePlatinum, modifier = Modifier.size(18.dp))
                                Column {
                                    Text(
                                        "KAMERA LIVE SKANER",
                                        color = ChromePlatinum,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        letterSpacing = 0.4.sp
                                    )
                                    Text(
                                        text = if (cameraScanBehavior == "single") {
                                            "Tryb pojedynczy • ${if (useHighRes1080p) "1080p" else "720p"}"
                                        } else {
                                            "Tryb ciągły • ${if (useHighRes1080p) "1080p" else "720p"} • odstęp ${scanDelayMs / 1000}s"
                                        },
                                        color = ChromeSilver,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Button(
                                onClick = { isLiveCameraActive = false },
                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceDarkElevated),
                                border = BorderStroke(1.dp, MicroStatusError.copy(alpha = 0.7f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = null, tint = MicroStatusError, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ZAMKNIJ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MicroStatusError)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val stackControls = maxWidth < 305.dp
                            val modeSwitcher: @Composable (Modifier) -> Unit = { mod ->
                                Row(
                                    modifier = mod
                                        .background(SurfaceInput, RoundedCornerShape(10.dp))
                                        .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    listOf(
                                        "single" to "POJEDYNCZY",
                                        "continuous" to "CIĄGŁY"
                                    ).forEach { (modeKey, modeLabel) ->
                                        val isSelected = cameraScanBehavior == modeKey
                                        val modeBg by animateColorAsState(
                                            targetValue = if (isSelected) SteelAccentSoft else Color.Transparent,
                                            animationSpec = tween(180),
                                            label = "cameraModeBg"
                                        )
                                        val modeBorder by animateColorAsState(
                                            targetValue = if (isSelected) SteelAccent else Color.Transparent,
                                            animationSpec = tween(180),
                                            label = "cameraModeBorder"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(modeBg)
                                                .border(1.dp, modeBorder, RoundedCornerShape(8.dp))
                                                .clickable { cameraScanBehavior = modeKey }
                                                .testTag("scanner_mode_$modeKey")
                                                .padding(horizontal = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = modeLabel,
                                                color = if (isSelected) SteelAccent else TextSecondary,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            val resolutionSwitcher: @Composable (Modifier) -> Unit = { mod ->
                                Row(
                                    modifier = mod
                                        .background(SurfaceInput, RoundedCornerShape(10.dp))
                                        .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    listOf(
                                        false to "720p",
                                        true to "1080p"
                                    ).forEach { (highRes, resLabel) ->
                                        val isSelected = useHighRes1080p == highRes
                                        val resBg by animateColorAsState(
                                            targetValue = if (isSelected) SteelAccentSoft else Color.Transparent,
                                            animationSpec = tween(180),
                                            label = "cameraResBg"
                                        )
                                        val resBorder by animateColorAsState(
                                            targetValue = if (isSelected) SteelAccent else Color.Transparent,
                                            animationSpec = tween(180),
                                            label = "cameraResBorder"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(resBg)
                                                .border(1.dp, resBorder, RoundedCornerShape(8.dp))
                                                .clickable { useHighRes1080p = highRes }
                                                .testTag("scanner_res_$resLabel")
                                                .padding(horizontal = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = resLabel,
                                                color = if (isSelected) SteelAccent else TextSecondary,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            if (stackControls) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    modeSwitcher(Modifier.fillMaxWidth())
                                    resolutionSwitcher(Modifier.fillMaxWidth())
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    modeSwitcher(Modifier.weight(1.35f))
                                    resolutionSwitcher(Modifier.weight(0.85f))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        CameraScannerView(
                            isScanningActive = isLiveCameraActive,
                            scanMode = cameraScanBehavior,
                            scanDelayMs = scanDelayMs,
                            useHighRes1080p = useHighRes1080p,
                            feedbackColor = if (scanStatus.isError || scanStatus.dest == "ERROR") MicroStatusError else if (scanStatus.dest.isNotBlank()) MicroStatusLive else ChromePlatinum,
                            feedbackTriggerKey = scanStatus.timestamp.takeIf { it.isNotBlank() },
                            feedbackLabel = if (scanStatus.timestamp.isNotBlank()) {
                                if (scanStatus.isError) scanStatus.title else scanStatus.dest
                            } else null,
                            onDelayChanged = { scanDelayMs = it },
                            onBarcodeScanned = { scannedCode ->
                                viewModel.processScan(scannedCode)
                                if (cameraScanBehavior == "single") {
                                    coroutineScope.launch {
                                        kotlinx.coroutines.delay(2500L)
                                        isLiveCameraActive = false
                                    }
                                }
                            }
                        )
                    }
                }
            }

            item(key = "scan_filters") {
                // Carrier Scan Filter Selector (DHL / FEDEX / WSZYSTKIE) + Multi-Colli Mode (adaptive width & 48dp touch targets)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    val stackMultiColli = maxWidth < 380.dp
                    val carrierChips: @Composable RowScope.() -> Unit = {
                        listOf(
                            "ALL" to "WSZYSTKIE",
                            "DHL" to "DHL",
                            "FEDEX" to "FEDEX"
                        ).forEach { (filterKey, label) ->
                            val isSelected = carrierScanFilter == filterKey
                            val chipDotColor = when (filterKey) {
                                "DHL" -> CarrierDhlYellow
                                "FEDEX" -> CarrierFedExPurple
                                else -> null
                            }
                            val chipAccent = chipDotColor ?: SegmentEmerald
                            val chipBg = if (isSelected) chipAccent.copy(alpha = 0.14f) else SurfaceDark
                            val chipBorder = if (isSelected) chipAccent.copy(alpha = 0.85f) else BorderDark
                            Box(
                                modifier = Modifier
                                    .weight(if (stackMultiColli) 1f else if (filterKey == "ALL") 0.95f else 0.8f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(chipBg)
                                    .border(if (isSelected) 1.2.dp else 1.dp, chipBorder, RoundedCornerShape(10.dp))
                                    .clickable { viewModel.setCarrierScanFilter(filterKey) }
                                    .padding(horizontal = 6.dp)
                                    .testTag("carrier_filter_${filterKey.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (chipDotColor != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .background(chipDotColor, CircleShape)
                                        )
                                    }
                                    Text(
                                        text = label,
                                        color = if (isSelected) TextPrimary else TextSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    val multiBg = if (multiColliStepByStep) SegmentEmerald.copy(alpha = 0.14f) else SurfaceDark
                    val multiBorder = if (multiColliStepByStep) SegmentEmerald.copy(alpha = 0.78f) else BorderDark

                    if (stackMultiColli) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                content = carrierChips
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(multiBg)
                                    .border(1.dp, multiBorder, RoundedCornerShape(10.dp))
                                    .clickable { viewModel.toggleMultiColliMode() }
                                    .padding(horizontal = 10.dp)
                                    .testTag("multi_colli_toggle"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (multiColliStepByStep) "TRYB WIELOPACZEK: 1/N (KROKOWO)" else "TRYB WIELOPACZEK: 1 SKAN = CAŁOŚĆ",
                                    color = if (multiColliStepByStep) SegmentEmerald else TextSecondary,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            carrierChips()
                            Box(
                                modifier = Modifier
                                    .weight(1.45f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(multiBg)
                                    .border(1.dp, multiBorder, RoundedCornerShape(10.dp))
                                    .clickable { viewModel.toggleMultiColliMode() }
                                    .padding(horizontal = 6.dp)
                                    .testTag("multi_colli_toggle"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (multiColliStepByStep) "WIELOPACZKI: 1/N" else "1 SKAN = CAŁOŚĆ",
                                    color = if (multiColliStepByStep) SegmentEmerald else TextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            item(key = "scan_input") {
                // One-handed AWB Input + APARAT / WKLEJ / SKANUJ row
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it.uppercase() },
                        placeholder = {
                            Text(
                                "Wpisz lub zeskanuj AWB...",
                                color = TextMuted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        },
                        trailingIcon = {
                            if (barcode.isNotEmpty()) {
                                IconButton(
                                    onClick = { barcode = "" },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("clear_awb_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Wyczyść numer AWB",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("awb_input"),
                        textStyle = TextStyle(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = TextPrimary
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = SteelAccent,
                            unfocusedBorderColor = BorderDark,
                            focusedContainerColor = SurfaceInput,
                            unfocusedContainerColor = SurfaceDark
                        ),
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (barcode.isNotBlank()) {
                                    viewModel.processScan(barcode)
                                    barcode = ""
                                }
                                keyboardController?.hide()
                                focusManager.clearFocus()
                            }
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (cameraPermissionState.status.isGranted) {
                                    isLiveCameraActive = !isLiveCameraActive
                                } else {
                                    cameraPermissionState.launchPermissionRequest()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("camera_toggle_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SurfaceDarkElevated,
                                contentColor = if (isLiveCameraActive) MicroStatusError else TextPrimary
                            ),
                            border = BorderStroke(1.dp, if (isLiveCameraActive) MicroStatusError.copy(alpha = 0.7f) else BorderLight),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                Icons.Outlined.CameraAlt,
                                contentDescription = "Aparat",
                                tint = if (isLiveCameraActive) MicroStatusError else SegmentEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                if (isLiveCameraActive) "ZAMKNIJ" else "APARAT",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = { showQuickPasteDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("quick_paste_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SurfaceDarkElevated,
                                contentColor = TextPrimary
                            ),
                            border = BorderStroke(1.dp, BorderLight),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                Icons.Outlined.ContentPaste,
                                contentDescription = "Wklej masowo",
                                tint = SegmentViolet,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                "WKLEJ",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = {
                                if (barcode.isNotBlank()) {
                                    viewModel.processScan(barcode)
                                    barcode = ""
                                }
                                keyboardController?.hide()
                                focusManager.clearFocus()
                            },
                            enabled = !isScanProcessing,
                            modifier = Modifier
                                .weight(1.25f)
                                .height(48.dp)
                                .testTag("scan_submit_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ButtonPrimaryBg,
                                contentColor = ButtonPrimaryText,
                                disabledContainerColor = SurfaceCardHighlight,
                                disabledContentColor = TextMuted
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                "SKANUJ",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.5.sp,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
            }

            item(key = "scan_status") {
                // Flat Industrial Dark Graphite Status Panel
                val panelAccentColor = when {
                    scanStatus.isError || scanStatus.dest == "ERROR" -> MicroStatusError
                    scanStatus.dest.isNotBlank() -> statusColor
                    scanStatus.awb.isNotBlank() -> SteelAccent
                    else -> BorderDark
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .uhdGlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            accentColor = panelAccentColor
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        androidx.compose.animation.AnimatedVisibility(visible = isScanProcessing) {
                            Column {
                                ProcessingHUDIndicator(
                                    text = "PRZETWARZANIE SKANU AWB...",
                                    detail = "Weryfikacja przewoźnika i sektorów",
                                    accentColor = SteelAccent
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (scanStatus.isError) {
                                    Icon(Icons.Outlined.Warning, contentDescription = null, tint = MicroStatusError, modifier = Modifier.size(14.dp))
                                } else {
                                    Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                                }
                                Text(
                                    if (scanStatus.isError) "BŁĄD SKANU" else "STATUS SKANU",
                                    color = if (scanStatus.isError) MicroStatusError else TextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                )
                                if (scanStatus.timestamp.isNotEmpty()) {
                                    Text(
                                        text = "• ${scanStatus.timestamp}",
                                        color = if (scanStatus.isError) MicroStatusError else TextMuted,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            TextButton(
                                onClick = { viewModel.undoLastScan() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("undo_last_scan_button")
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Cofnij ostatni skan", tint = TextSecondary, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("COFNIJ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        AnimatedContent(
                            targetState = Triple(scanStatus.awb, scanStatus.dest, scanStatus.title),
                            transitionSpec = {
                                fadeIn(tween(140)) togetherWith fadeOut(tween(90))
                            },
                            label = "scanStatusContentTransition"
                        ) { _ ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = scanStatus.title,
                                    color = if (scanStatus.isError) MicroStatusError else TextPrimary,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 17.5.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                if (scanStatus.detail.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = scanStatus.detail,
                                        color = if (scanStatus.isError) TextPrimary else TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                if (scanStatus.awb.isNotBlank() && !scanStatus.isError) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (hasAdminAccess) {
                                            Button(
                                                onClick = { viewModel.copySingleAwb(context, scanStatus.awb) },
                                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceDarkElevated),
                                                border = BorderStroke(1.dp, BorderLight),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Icon(Icons.Outlined.ContentCopy, "Kopiuj AWB", tint = SteelAccent, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text("KOPIUJ AWB", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                            }
                                        }

                                        Button(
                                            onClick = { viewModel.openPrintEditorFromScan() },
                                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput),
                                            border = BorderStroke(1.dp, SteelAccent.copy(alpha = 0.65f)),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("scan_print_label_button"),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Icon(Icons.Outlined.Print, "Drukuj etykietę", tint = SteelAccent, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("DRUKUJ ETYKIETĘ", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                        }
                                    }
                                }

                                if (scanStatus.dest.isNotEmpty() && scanStatus.dest != "ERROR") {
                                    val isDhl = AwbValidator.isDhl(scanStatus.awb)
                                    val isFedex = AwbValidator.isFedEx(scanStatus.awb)
                                    val cColor = if (isDhl) CarrierDhlYellow else CarrierFedExPurple
                                    Spacer(modifier = Modifier.height(12.dp))

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (isDhl || isFedex) {
                                            Box(
                                                modifier = Modifier
                                                    .background(cColor.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                                                    .border(1.dp, cColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                                            ) {
                                                Text(
                                                    text = if (isDhl) "DHL EXPRESS" else "FEDEX GROUND",
                                                    color = cColor,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                    letterSpacing = 0.4.sp
                                                )
                                            }
                                        }

                                        Box(
                                            modifier = Modifier
                                                .background(statusColor.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                                                .border(1.2.dp, statusColor.copy(alpha = 0.78f), RoundedCornerShape(10.dp))
                                                .padding(horizontal = 18.dp, vertical = 7.dp)
                                        ) {
                                            Text(
                                                text = if (scanStatus.dest == "ZOSTAJE") "STAN: ZOSTAJE" else "SEKTOR: ${scanStatus.dest}",
                                                color = statusColor,
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.5.sp,
                                                letterSpacing = 0.8.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (scanStatus.awb.isNotBlank() && scanStatus.dest == "ZOSTAJE" && !scanStatus.isError) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Szybkie wydanie do sektora:", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SCAN_SECTOR_KEYS.forEach { sec ->
                                    val secAccent = when (sec) {
                                        "PATON" -> NeonPaton
                                        "B25" -> NeonB25
                                        "B10" -> NeonB10
                                        "WC" -> NeonWc
                                        else -> ChromePlatinum
                                    }
                                    val sectorBtnInteraction = remember { MutableInteractionSource() }
                                    Button(
                                        onClick = {
                                            viewModel.updateDestination(scanStatus.awb, sec)
                                            viewModel.processScan(scanStatus.awb)
                                        },
                                        interactionSource = sectorBtnInteraction,
                                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceDarkElevated),
                                        border = BorderStroke(1.dp, secAccent.copy(alpha = 0.65f)),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .tactilePressScale(sectorBtnInteraction),
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Text(sec, color = secAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 0.4.sp)
                                    }
                                }
                            }
                        }

                        if (scanStatus.colliTotal > 0) {
                            val safeScanned = maxOf(1, scanStatus.colliScanned)
                            val safeTotal = maxOf(1, scanStatus.colliTotal)
                            Spacer(modifier = Modifier.height(10.dp))

                            if (safeTotal > 1 && safeScanned < safeTotal && scanStatus.awb.isNotBlank() && !scanStatus.isError) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .uhdGlassSurface(
                                            shape = RoundedCornerShape(12.dp),
                                            accentColor = ChromeSilver,
                                            borderWidth = 1.dp
                                        )
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                Icon(Icons.Outlined.Inventory2, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(14.dp))
                                                Text(
                                                    "WIELOPACZKA: $safeScanned z $safeTotal szt.",
                                                    color = ChromePlatinum,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.5.sp
                                                )
                                            }
                                            Text(
                                                "Całość OK?",
                                                color = ChromeSilver,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp
                                            )
                                        }

                                        val colliFraction by animateFloatAsState(
                                            targetValue = (safeScanned.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f),
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                            label = "multiColliProgress"
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        LinearProgressIndicator(
                                            progress = { colliFraction },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp)),
                                            color = SteelAccent,
                                            trackColor = SurfaceInput
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = if (scanStatus.dest == "ZOSTAJE" || scanStatus.dest.isBlank())
                                                "Zjazd na stan (ZOSTAJE). Skanuj kolejną sztukę lub zatwierdź całość:"
                                            else
                                                "Wydanie do sektora ${scanStatus.dest}. Skanuj kolejną sztukę lub zatwierdź całość:",
                                            fontSize = 10.sp,
                                            color = TextSecondary,
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        Spacer(modifier = Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Button(
                                                onClick = { viewModel.acceptFullPackage(scanStatus.awb) },
                                                colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .weight(1.3f)
                                                    .minimumInteractiveComponentSize()
                                                    .heightIn(min = 48.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp)
                                            ) {
                                                Text(
                                                    "CAŁOŚĆ OK ($safeTotal/$safeTotal)",
                                                    color = ButtonPrimaryText,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            Button(
                                                onClick = { viewModel.processScan(scanStatus.awb) },
                                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                                                border = BorderStroke(1.dp, BorderLight),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .weight(1.1f)
                                                    .minimumInteractiveComponentSize()
                                                    .heightIn(min = 48.dp),
                                                contentPadding = PaddingValues(horizontal = 6.dp)
                                            ) {
                                                Text(
                                                    "+1 SZTUKA (${safeScanned + 1}/$safeTotal)",
                                                    color = TextPrimary,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "COLLI: $safeScanned/$safeTotal szt.",
                                        color = SteelAccent,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp
                                    )

                                    if (scanStatus.awb.isNotBlank() && safeScanned < safeTotal) {
                                        Button(
                                            onClick = { viewModel.acceptFullPackage(scanStatus.awb) },
                                            colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                        ) {
                                            Text(
                                                "WPROWADŹ CAŁOŚĆ ($safeTotal/$safeTotal)",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = ButtonPrimaryText
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }

            item(key = "scan_sector_grid") {
                // Shift Sector Stats Grid with Canvas Ring Gauges
                Text(
                    "PODSUMOWANIE WYDAŃ I SEKTORÓW",
                    color = CanvasTextSecondary,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth(),
                    letterSpacing = 0.6.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SCAN_SECTOR_GRID_PAIRS.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { sec ->
                                val sColor = when (sec) {
                                    "PATON" -> NeonPaton
                                    "B25" -> NeonB25
                                    "B10" -> NeonB10
                                    "WC" -> NeonWc
                                    else -> ChromeSilver
                                }
                                val issued = doneCounts[sec]?.size ?: 0
                                val total = (totalCounts[sec]?.size ?: 0) + issued
                                val issuedC = doneColli[sec] ?: 0
                                val totalC = (totalInboundColli[sec] ?: 0) + issuedC
                                val complete = issued > 0 && issued == total
                                val progress = if (total > 0) issued.toFloat() / total.toFloat() else 0f
                                val pct = (progress * 100f).toInt()

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .uhdGlassSurface(
                                            shape = RoundedCornerShape(14.dp),
                                            accentColor = if (complete) SegmentEmerald else sColor
                                        )
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SectorRingGauge(
                                        progress = progress,
                                        accentColor = sColor,
                                        centerLabel = "$pct%",
                                        size = 44.dp,
                                        strokeWidth = 4.5.dp,
                                        isComplete = complete
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = sec,
                                            color = if (complete) SegmentEmerald else sColor,
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.6.sp
                                        )
                                        Text(
                                            text = "$issued/$total szt.",
                                            color = TextPrimary,
                                            style = MetricMonoStyle,
                                            fontSize = 13.5.sp
                                        )
                                        Text(
                                            text = "colli $issuedC/$totalC",
                                            color = TextSecondary,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }

            item(key = "scan_history_filters") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "OSTATNIE OPERACJE SKANOWANIA",
                        color = CanvasTextPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        "${filteredHistory.size} z ${recentHistory.size}",
                        color = CanvasTextSecondary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SCAN_HISTORY_FILTERS.forEach { chip ->
                        val isSelected = historyFilter == chip
                        val chipCount = historyCounts[chip] ?: 0
                        val chipAccent = when (chip) {
                            "PATON" -> NeonPaton
                            "B25" -> NeonB25
                            "B10" -> NeonB10
                            "WC" -> NeonWc
                            "ZOSTAJE" -> NeonZostaje
                            "BŁĄD" -> MicroStatusError
                            else -> SteelAccent
                        }
                        val histChipBg = if (isSelected) chipAccent.copy(alpha = 0.16f) else SurfaceDark
                        val histChipBorder = if (isSelected) chipAccent.copy(alpha = 0.85f) else BorderDark
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(histChipBg)
                                .border(1.dp, histChipBorder, RoundedCornerShape(8.dp))
                                .clickable { historyFilter = chip }
                                .testTag("scan_history_filter_${chip.lowercase()}")
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$chip ($chipCount)",
                                color = if (isSelected) chipAccent else TextSecondary,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (filteredHistory.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, BorderLight, RoundedCornerShape(16.dp))
                        ) {
                            androidx.compose.foundation.Image(
                                painter = painterResource(id = R.drawable.img_scanner_hud_1790634564601),
                                contentDescription = "Terminal gotowy do skanowania",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            HudReticleCornerOverlay(
                                accentColor = ChromeSilver,
                                cornerLength = 10.dp,
                                strokeWidth = 1.5.dp,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "TERMINAL SKANERA GOTOWY",
                            color = CanvasTextPrimary,
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Wpisz numer AWB powyżej lub kliknij APARAT aby skanować.",
                            color = CanvasTextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = filteredHistory,
                    key = { index, entry -> "${filteredHistory.size - index}_${entry.time}_${entry.awb}_${entry.dest}" },
                    contentType = { _, _ -> "scan_history_row" }
                ) { _, entry ->
                    val entryIsError = entry.dest !in VALID_SCAN_DESTS
                    val entryColor = when (entry.dest) {
                        "PATON" -> NeonPaton
                        "B25" -> NeonB25
                        "B10" -> NeonB10
                        "WC" -> NeonWc
                        "ZOSTAJE" -> NeonZostaje
                        else -> MicroStatusError
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .uhdGlassSurface(
                                shape = RoundedCornerShape(13.dp),
                                accentColor = if (entryIsError) MicroStatusError else BorderDark
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(60.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(entryColor, entryColor.copy(alpha = 0.35f))
                                    )
                                )
                        )

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(enabled = hasAdminAccess) {
                                        viewModel.copySingleAwb(context, entry.awb)
                                    }
                            ) {
                                val isDhl = AwbValidator.isDhl(entry.awb)
                                val isFedex = AwbValidator.isFedEx(entry.awb)
                                val cCircleColor = when {
                                    isDhl -> CarrierDhlYellow
                                    isFedex -> CarrierFedExPurple
                                    else -> ChromeSilver
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(cCircleColor.copy(alpha = 0.12f), CircleShape)
                                        .border(1.dp, cCircleColor.copy(alpha = 0.50f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isDhl || isFedex) {
                                        Text(
                                            if (isDhl) "DHL" else "FDX",
                                            fontSize = 9.5.sp,
                                            color = cCircleColor,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        )
                                    } else {
                                        Icon(Icons.Outlined.Inventory2, contentDescription = null, tint = ChromeSilver, modifier = Modifier.size(15.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))

                                Column {
                                    Text(
                                        entry.time,
                                        color = TextMuted,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        entry.awb,
                                        color = TextPrimary,
                                        style = AwbMonoStyle,
                                        fontSize = 14.sp
                                    )
                                }
                                if (hasAdminAccess) {
                                    Spacer(modifier = Modifier.width(2.dp))
                                    IconButton(
                                        onClick = { viewModel.copySingleAwb(context, entry.awb) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.ContentCopy,
                                            contentDescription = "Kopiuj AWB",
                                            tint = ChromeSilver,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            val matchedInbound = inboundByAwb[entry.awb]
                            val hasPendingMultiColli = matchedInbound != null && (matchedInbound.colli ?: 1) > 1 && matchedInbound.scanned < (matchedInbound.colli ?: 1)
                            val multiTotal = matchedInbound?.colli ?: 1

                            if (hasPendingMultiColli) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Button(
                                    onClick = { viewModel.acceptFullPackage(entry.awb) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                ) {
                                    Text("$multiTotal/$multiTotal OK", color = ButtonPrimaryText, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }

                            Box(
                                modifier = Modifier
                                    .background(entryColor.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                                    .border(1.dp, entryColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = entry.dest,
                                    color = entryColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    letterSpacing = 0.4.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkflowStatCard(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .uhdGlassSurface(
                shape = RoundedCornerShape(12.dp),
                accentColor = accent
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(accent.copy(alpha = 0.85f))
        )
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(accent, CircleShape)
                )
                Text(
                    text = label,
                    fontSize = 10.sp,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "$count",
                fontSize = 22.sp,
                style = MetricMonoStyle,
                color = TextPrimary
            )
        }
    }
}
