package com.example.gate

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Scale
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ui.components.CameraScannerView
import com.example.ui.components.HudReticleCornerOverlay
import com.example.ui.components.pulseGlowBorder
import com.example.ui.components.pulseLoading
import com.example.ui.components.tactilePressScale
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun gateTabAccent(tab: GateTab): Color = when (tab) {
    GateTab.DASHBOARD -> SteelAccent
    GateTab.DELIVERIES -> SegmentEmerald
    GateTab.DISPATCHES -> SteelAccentHover
    GateTab.REGISTRY -> SegmentViolet
    GateTab.TRANSPORT -> SegmentAmber
    GateTab.TEAM_AND_LOG -> SegmentCoral
}

@Composable
internal fun GateSectionCard(
    title: String,
    subtitle: String? = null,
    accent: Color = ChromeSilver,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .uhdGlassSurface(
                shape = RoundedCornerShape(17.dp),
                accentColor = accent
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(15.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(accent)
                        )
                        Text(
                            text = title,
                            color = accent,
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        )
                    }
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            color = TextMuted,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
                headerAction?.invoke()
            }
            HorizontalDivider(thickness = 1.dp, color = BorderDark)
            content()
        }
    }
}

@Composable
internal fun GateTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailingIcon: (@Composable () -> Unit)? = null,
    clearable: Boolean = false,
    testTagName: String? = null
) {
    val resolvedTrailing: (@Composable () -> Unit)? = trailingIcon ?: if (clearable && value.isNotEmpty()) {
        {
            IconButton(
                onClick = { onValueChange("") },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Wyczyść pole",
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    } else null

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier),
        label = { Text(label, fontSize = 11.sp) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        keyboardOptions = keyboardOptions,
        trailingIcon = resolvedTrailing,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = SurfaceInput,
            unfocusedContainerColor = SurfaceInput,
            focusedBorderColor = SteelAccent,
            unfocusedBorderColor = BorderLight.copy(alpha = 0.65f),
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedLabelColor = SteelAccent,
            unfocusedLabelColor = TextSecondary.copy(alpha = 0.85f),
            cursorColor = SteelAccent
        )
    )
}

@Composable
internal fun gateMonochromeChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = SurfaceInput,
    labelColor = TextSecondary,
    iconColor = ChromeSilver,
    selectedContainerColor = ButtonPrimaryBg,
    selectedLabelColor = ButtonPrimaryText,
    selectedLeadingIconColor = ButtonPrimaryText,
    selectedTrailingIconColor = ButtonPrimaryText,
    disabledContainerColor = SurfaceDark,
    disabledLabelColor = TextMuted
)

@Composable
internal fun gateMonochromeChipBorder(selected: Boolean) = FilterChipDefaults.filterChipBorder(
    enabled = true,
    selected = selected,
    borderColor = BorderLight.copy(alpha = 0.65f),
    selectedBorderColor = SteelAccent,
    borderWidth = 1.dp,
    selectedBorderWidth = 1.5.dp
)

@Composable
internal fun GateChoiceButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    accent: Color = ButtonPrimaryBg,
    testTagName: String? = null,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val resolvedBg by animateColorAsState(
        targetValue = if (selected) accent else SurfaceDarkElevated,
        animationSpec = tween(160),
        label = "gateChoiceBgColor"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) ButtonPrimaryText else TextSecondary,
        animationSpec = tween(160),
        label = "gateChoiceLabelColor"
    )
    val borderColor = if (selected) accent else BorderLight.copy(alpha = 0.65f)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .tactilePressScale(interactionSource)
            .clip(RoundedCornerShape(11.dp))
            .background(resolvedBg)
            .border(if (selected) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(11.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = labelColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun GateStatusBadge(
    text: String,
    color: Color,
    isPulsing: Boolean = false
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (isPulsing) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(color, CircleShape)
                    .pulseLoading(isPulsing = true, minScale = 0.78f, maxScale = 1.25f, durationMillis = 900)
            )
        }
        Text(
            text = text,
            color = color,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
internal fun GateContainerZoneBadge(
    alleyLabel: String,
    showNoRackTag: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(SurfaceDarkElevated)
            .border(1.dp, BorderLight.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(Icons.Outlined.Place, contentDescription = null, tint = ChromeSilver, modifier = Modifier.size(11.dp))
        Text(
            text = if (showNoRackTag) "STREFA $alleyLabel • BEZ REGAŁÓW" else "STREFA $alleyLabel",
            color = ChromePlatinum,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun GateCumulativeWeightBadge(
    weightSummary: GateDeliveryWeightSummary,
    modifier: Modifier = Modifier
) {
    val hasWeighed = weightSummary.weighedUnitsCount > 0
    val effectiveWeight = weightSummary.effectiveTotalWeightKg
    val accentColor = if (hasWeighed) ChromePlatinum else if (effectiveWeight != null) ChromeSilver else TextMuted
    val labelText = when {
        hasWeighed -> {
            val deltaText = weightSummary.weightDifferenceKg?.let { diff ->
                val sign = if (diff >= 0) "+" else ""
                " ($sign${formatGateWeightKg(diff)})"
            }.orEmpty()
            "SUMA ${formatGateWeightKg(weightSummary.unitsGrossWeightSumKg)} kg • ${weightSummary.weighedUnitsCount}/${weightSummary.totalUnitsCount}$deltaText"
        }
        effectiveWeight != null -> "DEKL. ${formatGateWeightKg(effectiveWeight)} kg"
        else -> "WAGA: —"
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(SurfaceDarkElevated)
            .border(1.dp, if (hasWeighed) BorderLight else BorderDark, RoundedCornerShape(7.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(Icons.Outlined.Scale, contentDescription = null, tint = accentColor, modifier = Modifier.size(11.dp))
        Text(
            text = labelText,
            color = accentColor,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun GateStagingAgeBadge(age: GateStagingAgeInfo) {
    if (age.label.isBlank()) return
    val color = when (age.severity) {
        GateStagingAgeSeverity.OVERDUE -> MicroStatusError
        GateStagingAgeSeverity.WARNING -> MicroStatusWarning
        GateStagingAgeSeverity.NORMAL -> ChromeSilver
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (age.severity == GateStagingAgeSeverity.NORMAL) SurfaceDarkElevated else color.copy(alpha = 0.14f))
            .border(1.dp, if (age.severity == GateStagingAgeSeverity.NORMAL) BorderDark else color.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (age.severity != GateStagingAgeSeverity.NORMAL) {
            Icon(Icons.Outlined.Warning, contentDescription = null, tint = color, modifier = Modifier.size(11.dp))
        }
        Text(
            text = age.label,
            color = color,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
internal fun GateDeliverySlaBadge(timeliness: GateDeliveryTimeliness) {
    if (timeliness.status == GateSlaStatus.NO_SCHEDULE) return
    val color = when (timeliness.status) {
        GateSlaStatus.DELAYED, GateSlaStatus.OVERDUE_WAITING -> MicroStatusError
        GateSlaStatus.ON_TIME -> ChromeSilver
        GateSlaStatus.NO_SCHEDULE -> TextMuted
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (timeliness.status == GateSlaStatus.ON_TIME) SurfaceDarkElevated else color.copy(alpha = 0.14f))
            .border(1.dp, if (timeliness.status == GateSlaStatus.ON_TIME) BorderDark else color.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(Icons.Outlined.Schedule, contentDescription = null, tint = color, modifier = Modifier.size(11.dp))
        Text(
            text = timeliness.label,
            color = color,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
internal fun GatePhotoThumbnail(
    photo: GatePhoto?,
    extraCount: Int = 0,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val localFile by produceState<File?>(initialValue = null, photo?.id, photo?.relativePath) {
        value = if (photo == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                resolveGatePhotoFile(context, photo.relativePath)
            }
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceInput)
            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (localFile != null) {
            val imageRequest = remember(localFile, context) {
                ImageRequest.Builder(context)
                    .data(localFile)
                    .crossfade(160)
                    .build()
            }
            AsyncImage(
                model = imageRequest,
                contentDescription = photo?.displayName ?: "Miniaturka zdjęcia",
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.CameraAlt,
                    contentDescription = if (photo == null) "Brak zdjęcia" else photo.displayName,
                    tint = if (photo == null) TextMuted.copy(alpha = 0.5f) else ChromeSilver,
                    modifier = Modifier.size(18.dp)
                )
                if (photo != null) {
                    Text(
                        text = if (photo.syncStatus == GateSyncStatus.SYNCED) "CHMURA" else "BRAK",
                        color = TextMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        if (extraCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(com.example.ui.theme.ScannerViewfinderHudBg)
                    .border(1.dp, com.example.ui.theme.ScannerViewfinderBorder, RoundedCornerShape(5.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = "+$extraCount",
                    color = com.example.ui.theme.ScannerViewfinderText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

internal enum class GateScannerStatus { OK, DUPLICATE, ERROR, INFO }

internal data class GateScannerFeedback(
    val code: String,
    val status: GateScannerStatus,
    val message: String,
    val progressLabel: String = ""
)

@Composable
internal fun GateScannerDialog(
    title: String,
    subtitle: String,
    continuousCapable: Boolean = false,
    defaultContinuousMode: Boolean = false,
    feedback: GateScannerFeedback? = null,
    progressBadge: String? = null,
    onCodeScanned: (code: String, isContinuous: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var isContinuous by remember(continuousCapable, defaultContinuousMode) {
        mutableStateOf(continuousCapable && defaultContinuousMode)
    }
    var scanDelayMs by remember { mutableLongStateOf(3000L) }
    var useHighRes1080p by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .uhdGlassSurface(
                    shape = RoundedCornerShape(20.dp),
                    accentColor = SteelAccent,
                    borderWidth = 1.dp
                )
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, tint = SteelAccent, modifier = Modifier.size(20.dp))
                        Column {
                            Text(title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(subtitle, color = TextMuted, fontSize = 11.sp)
                        }
                    }
                    if (!progressBadge.isNullOrBlank()) {
                        GateStatusBadge(progressBadge, SteelAccent)
                        Spacer(Modifier.width(4.dp))
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("gate_scanner_close_button")
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "Zamknij skaner", tint = TextPrimary)
                    }
                }

                if (continuousCapable) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GateChoiceButton(
                            label = "POJEDYNCZY",
                            selected = !isContinuous,
                            modifier = Modifier.weight(1f),
                            accent = SteelAccent,
                            testTagName = "gate_scanner_mode_single"
                        ) { isContinuous = false }
                        GateChoiceButton(
                            label = "CIĄGŁY",
                            selected = isContinuous,
                            modifier = Modifier.weight(1f),
                            accent = SegmentEmerald,
                            testTagName = "gate_scanner_mode_continuous"
                        ) { isContinuous = true }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GateChoiceButton(
                        label = "720p",
                        selected = !useHighRes1080p,
                        modifier = Modifier.weight(1f),
                        accent = SteelAccent,
                        testTagName = "gate_scanner_res_720p"
                    ) { useHighRes1080p = false }
                    GateChoiceButton(
                        label = "1080p HD",
                        selected = useHighRes1080p,
                        modifier = Modifier.weight(1f),
                        accent = SegmentViolet,
                        testTagName = "gate_scanner_res_1080p"
                    ) { useHighRes1080p = true }
                }

                val feedbackAccent by animateColorAsState(
                    targetValue = when (feedback?.status) {
                        GateScannerStatus.OK -> MicroStatusLive
                        GateScannerStatus.DUPLICATE -> MicroStatusWarning
                        GateScannerStatus.ERROR -> MicroStatusError
                        GateScannerStatus.INFO, null -> SteelAccent
                    },
                    label = "gateScannerFeedbackColor"
                )
                val feedbackVerdictLabel = when (feedback?.status) {
                    GateScannerStatus.OK -> "OK • ZGODNE"
                    GateScannerStatus.DUPLICATE -> "DUPLIKAT / UWAGA"
                    GateScannerStatus.ERROR -> "BŁĄD / ODRZUCONO"
                    GateScannerStatus.INFO -> "INFO"
                    null -> null
                }

                CameraScannerView(
                    isScanningActive = true,
                    scanMode = if (isContinuous) "continuous" else "single",
                    scanDelayMs = scanDelayMs,
                    useHighRes1080p = useHighRes1080p,
                    feedbackColor = if (feedback != null) feedbackAccent else null,
                    feedbackTriggerKey = feedback,
                    feedbackLabel = feedbackVerdictLabel,
                    onDelayChanged = { scanDelayMs = it },
                    onBarcodeScanned = { code -> onCodeScanned(code, isContinuous) }
                )

                AnimatedVisibility(
                    visible = feedback != null,
                    enter = expandVertically() + fadeIn(tween(180)),
                    exit = shrinkVertically() + fadeOut(tween(140))
                ) {
                    feedback?.let { fb ->
                        val fbColor = when (fb.status) {
                            GateScannerStatus.OK -> MicroStatusLive
                            GateScannerStatus.DUPLICATE -> MicroStatusWarning
                            GateScannerStatus.ERROR -> MicroStatusError
                            GateScannerStatus.INFO -> SteelAccent
                        }
                        val fbLabel = when (fb.status) {
                            GateScannerStatus.OK -> "OK"
                            GateScannerStatus.DUPLICATE -> "DUPLIKAT"
                            GateScannerStatus.ERROR -> "BŁĄD"
                            GateScannerStatus.INFO -> "INFO"
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(fbColor.copy(alpha = 0.14f))
                                .pulseGlowBorder(
                                    isPulsing = true,
                                    glowColor = fbColor,
                                    minWidth = 1.dp,
                                    maxWidth = 2.dp,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .border(1.dp, fbColor.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                        ) {
                            HudReticleCornerOverlay(
                                accentColor = fbColor,
                                cornerLength = 10.dp,
                                strokeWidth = 1.5.dp,
                                modifier = Modifier.matchParentSize()
                            )
                            AnimatedContent(
                                targetState = Triple(fb.code, fb.status, fb.message),
                                transitionSpec = {
                                    (fadeIn(tween(180)) + scaleIn(
                                        initialScale = 0.96f,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                    )) togetherWith fadeOut(tween(120))
                                },
                                label = "gateScannerFeedbackTransition"
                            ) { _ ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = fb.code,
                                            color = TextPrimary,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.5.sp
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            if (fb.progressLabel.isNotBlank()) {
                                                Text(
                                                    text = fb.progressLabel,
                                                    color = ChromeSilver,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            GateStatusBadge(fbLabel, fbColor)
                                        }
                                    }
                                    Text(
                                        text = fb.message,
                                        color = fbColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput, contentColor = TextPrimary),
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("gate_scanner_done_button")
                ) {
                    Text(if (isContinuous) "GOTOWE / ZAMKNIJ SKANER" else "ZAMKNIJ", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                }
            }
        }
    }
}

@Composable
internal fun GatePhotoPreviewDialog(
    photo: GatePhoto,
    canDelete: Boolean,
    onEnsureLocalFile: (suspend (GatePhoto) -> File?)? = null,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var resolvedFile by remember(photo.id, photo.relativePath) {
        mutableStateOf<File?>(null)
    }
    var checkedLocal by remember(photo.id, photo.relativePath) { mutableStateOf(false) }
    var downloading by remember(photo.id) { mutableStateOf(false) }

    LaunchedEffect(photo.id, photo.relativePath) {
        val local = withContext(Dispatchers.IO) {
            resolveGatePhotoFile(context, photo.relativePath)
        }
        resolvedFile = local
        checkedLocal = true
        if (local == null && onEnsureLocalFile != null) {
            downloading = true
            resolvedFile = withContext(Dispatchers.IO) {
                onEnsureLocalFile(photo)
            }
            downloading = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .uhdGlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    accentColor = ChromeSilver,
                    borderWidth = 1.dp
                )
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(photo.displayName, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(formatGateDateTime(photo.createdAt), color = TextMuted, fontSize = 10.sp)
                            Icon(
                                imageVector = if (photo.syncStatus == GateSyncStatus.SYNCED) Icons.Outlined.CloudDone else Icons.Outlined.CloudUpload,
                                contentDescription = photo.syncStatus.name,
                                tint = when (photo.syncStatus) {
                                    GateSyncStatus.SYNCED -> MicroStatusLive
                                    GateSyncStatus.ERROR -> MicroStatusError
                                    else -> ChromeSilver
                                },
                                modifier = Modifier.size(13.dp)
                            )
                            Text(photo.syncStatus.name, color = TextMuted, fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Zamknij podgląd", tint = TextPrimary)
                    }
                }
                if (resolvedFile != null) {
                    val previewRequest = remember(resolvedFile, context) {
                        ImageRequest.Builder(context)
                            .data(resolvedFile)
                            .crossfade(160)
                            .build()
                    }
                    AsyncImage(
                        model = previewRequest,
                        contentDescription = photo.displayName,
                        contentScale = ContentScale.Fit,
                        filterQuality = FilterQuality.High,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp, max = 420.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ChromeBarSurface)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceInput),
                        contentAlignment = Alignment.Center
                    ) {
                        if (downloading) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(color = SteelAccent, modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                                Text("Pobieranie zdjęcia z chmury Firebase...", color = TextSecondary, fontSize = 11.sp)
                            }
                        } else {
                            Text("Plik zdjęcia niedostępny na urządzeniu.", color = TextMuted, fontSize = 12.sp)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canDelete) {
                        OutlinedButton(
                            onClick = onDelete,
                            border = BorderStroke(1.dp, MicroStatusError.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("gate_photo_delete_button")
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MicroStatusError, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("USUŃ ZDJĘCIE", color = MicroStatusError, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("ZAMKNIJ", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun GateBlockUnitDialog(
    unit: GateUnit,
    onConfirmBlock: (reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    var reason by remember(unit.id) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(18.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Block, contentDescription = null, tint = MicroStatusError, modifier = Modifier.size(20.dp))
                Text("ZABLOKUJ JEDNOSTKĘ", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Jednostka ${unit.externalCode} zostanie oznaczona jako uszkodzona / zablokowana i odpięta od aktywnego wydania.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                GateTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = "Powód blokady (min. 3 znaki) *",
                    singleLine = false,
                    testTagName = "gate_block_reason_input"
                )
            }
        },
        confirmButton = {
            Button(
                enabled = reason.trim().length >= 3,
                onClick = { onConfirmBlock(reason.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = MicroStatusError, contentColor = OnNeonInk),
                modifier = Modifier.heightIn(min = 48.dp).testTag("gate_confirm_block_button")
            ) {
                Text("ZABLOKUJ", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, BorderLight),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
internal fun GateUnitTraceDialog(
    trace: GateUnitTrace,
    canModifyBlock: Boolean = false,
    onToggleBlockUnit: () -> Unit = {},
    onPreviewPhoto: (GatePhoto) -> Unit = {},
    onPrintLabel: () -> Unit,
    onOpenDelivery: () -> Unit,
    onDismiss: () -> Unit
) {
    val nowMillis = rememberGateMinuteTickerMillis()
    val stagingAge = remember(trace.unit, nowMillis) { computeStagingAge(trace.unit, nowMillis) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
                .uhdGlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    accentColor = gateUnitStateColor(trace.unit.state),
                    borderWidth = 1.dp
                )
        ) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ŚLEDZENIE JEDNOSTKI E-BRAMY", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(trace.unit.externalCode, color = TextPrimary, style = AwbMonoStyle, fontSize = 16.sp)
                    }
                    GateStatusBadge(
                        text = gateUnitStateLabel(trace.unit.state),
                        color = gateUnitStateColor(trace.unit.state)
                    )
                }

                if (trace.unit.state == GateUnitState.BLOCKED) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MicroStatusError.copy(alpha = 0.14f))
                            .border(1.dp, MicroStatusError.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Block, contentDescription = null, tint = MicroStatusError, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("JEDNOSTKA ZABLOKOWANA (KWARANTANNA)", color = MicroStatusError, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = trace.unit.blockedReason ?: "Brak podanego powodu",
                                color = TextPrimary,
                                fontSize = 11.sp
                            )
                            trace.unit.blockedAt?.let {
                                Text("Od: ${formatGateDateTime(it)}", color = TextMuted, fontSize = 10.5.sp)
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceInput)
                        .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Typ: ${trace.unit.unitType} • Wymiary: ${formatUnitDimensions(trace.unit)}", color = TextPrimary, fontSize = 11.5.sp)
                    Text("Dostawa: ${trace.deliveryKind.name} • ${trace.deliveryReference} (${trace.supplier.ifBlank { "brak dostawcy" }})", color = TextSecondary, fontSize = 11.sp)
                    Text("Strefa / alejka: ${trace.alley} • Rampa: ${trace.ramp ?: "—"}", color = SteelAccent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text("Przyjęcie: ${trace.arrivedAt?.let(::formatGateDateTime) ?: "niepotwierdzony"}", color = TextMuted, fontSize = 10.5.sp)
                    trace.plannedAt?.let { planned ->
                        Text("Planowane SLA dostawy: ${formatGateDateTime(planned)}", color = TextMuted, fontSize = 10.5.sp)
                    }
                    if (trace.unit.state == GateUnitState.IN_STAGING && stagingAge.label.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        GateStagingAgeBadge(stagingAge)
                    }
                    if (!trace.dispatchReference.isNullOrBlank()) {
                        Text("Wydanie: ${trace.dispatchReference} • Pojazd: ${trace.vehicle ?: "—"}", color = ChromeSilver, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text("Załadunek: ${trace.loadedAt?.let(::formatGateDateTime) ?: "oczekuje na skan załadunku"}", color = TextMuted, fontSize = 10.5.sp)
                    } else if (trace.unit.state != GateUnitState.BLOCKED) {
                        Text("Wydanie: nieprzypisana (dostępna w strefie)", color = ChromeSilver, fontSize = 10.5.sp)
                    }
                }

                if (trace.photos.isNotEmpty()) {
                    Text("ZDJĘCIA DOSTAWY (${trace.photos.size})", color = ChromeSilver, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(trace.photos, key = { it.id }) { photo ->
                            GatePhotoThumbnail(
                                photo = photo,
                                modifier = Modifier.size(64.dp),
                                onClick = { onPreviewPhoto(photo) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenDelivery,
                        border = BorderStroke(1.dp, BorderDark),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("OTWÓRZ DOSTAWĘ", color = TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onPrintLabel,
                        colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("DRUKUJ ZEBRA", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (canModifyBlock && trace.unit.state != GateUnitState.LOADED) {
                    val isBlocked = trace.unit.state == GateUnitState.BLOCKED
                    OutlinedButton(
                        onClick = onToggleBlockUnit,
                        border = BorderStroke(1.dp, if (isBlocked) SegmentEmerald.copy(alpha = 0.65f) else MicroStatusError.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("gate_trace_block_toggle")
                    ) {
                        Icon(
                            imageVector = if (isBlocked) Icons.Outlined.CheckCircle else Icons.Outlined.Block,
                            contentDescription = null,
                            tint = if (isBlocked) SegmentEmerald else MicroStatusError,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isBlocked) "ODBLOKUJ JEDNOSTKĘ DO STREFY" else "ZABLOKUJ USZKODZONĄ JEDNOSTKĘ",
                            color = if (isBlocked) SegmentEmerald else MicroStatusError,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                HorizontalDivider(color = BorderDark)
                Text("HISTORIA OPERACYJNA", color = ChromeSilver, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                if (trace.history.isEmpty()) {
                    Text("Brak zapisanych zdarzeń dla tej jednostki.", color = TextMuted, fontSize = 11.sp)
                } else {
                    trace.history.take(12).forEach { ev ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(formatGateTimeShort(ev.createdAt), color = TextMuted, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.5.sp)
                            Text("${ev.action}: ${ev.details}", color = TextSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .minimumInteractiveComponentSize()
                ) {
                    Text("ZAMKNIJ", color = SteelAccent, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

internal fun gateUnitStateLabel(state: GateUnitState): String = when (state) {
    GateUnitState.IN_STAGING -> "W STREFIE"
    GateUnitState.ASSIGNED_TO_LOAD -> "DO WYDANIA"
    GateUnitState.LOADED -> "ZAŁADOWANA"
    GateUnitState.BLOCKED -> "ZABLOKOWANA"
}

internal fun gateUnitStateColor(state: GateUnitState): Color = when (state) {
    GateUnitState.IN_STAGING -> SegmentEmerald
    GateUnitState.ASSIGNED_TO_LOAD -> SteelAccent
    GateUnitState.LOADED -> TextMuted
    GateUnitState.BLOCKED -> MicroStatusError
}

internal fun formatUnitDimensions(unit: GateUnit): String {
    val parts = listOf(unit.lengthCm, unit.widthCm, unit.heightCm)
    return if (parts.all { it == null }) {
        "brak wymiarów"
    } else {
        "${unit.lengthCm?.toInt() ?: "?"}×${unit.widthCm?.toInt() ?: "?"}×${unit.heightCm?.toInt() ?: "?"} cm"
    }
}

@Composable
internal fun GateSegmentedStatusSubMenu(
    selectedSegment: GateWorkSegment,
    pendingLabel: String,
    pendingCount: Int,
    receivedLabel: String,
    receivedCount: Int,
    archiveCount: Int,
    receivedAccent: Color,
    testTagPrefix: String,
    onSelectSegment: (GateWorkSegment) -> Unit,
    archiveLabel: String = "ARCHIWUM",
    primaryActionLabel: String? = null,
    primaryActionAccent: Color = ButtonPrimaryBg,
    primaryActionEnabled: Boolean = true,
    primaryActionTestTag: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    secondaryActionSelected: Boolean = false,
    secondaryActionAccent: Color = ChromeSilver,
    secondaryActionTestTag: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    bottomContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceDark, RoundedCornerShape(14.dp))
            .border(1.dp, BorderDark, RoundedCornerShape(14.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val narrowPhone = maxWidth < 360.dp
            val archiveSelected = selectedSegment == GateWorkSegment.ARCHIVE
            val archiveBg by animateColorAsState(
                targetValue = if (archiveSelected) SurfaceVariantDark else SurfaceDark,
                animationSpec = tween(160),
                label = "gateSubMenuArchiveBg"
            )
            val archiveBorder = if (archiveSelected) BorderActive else BorderDark
            val archiveFg = if (archiveSelected) TextPrimary else TextSecondary

            @Composable
            fun PrimaryTabsBar(modifier: Modifier = Modifier) {
                Row(
                    modifier = modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceInput)
                        .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        Triple(GateWorkSegment.PENDING, pendingLabel, pendingCount to MicroStatusWarning),
                        Triple(GateWorkSegment.RECEIVED, receivedLabel, receivedCount to receivedAccent)
                    ).forEach { (segment, title, countPair) ->
                        val (count, dotColor) = countPair
                        val selected = selectedSegment == segment
                        val bg by animateColorAsState(
                            targetValue = if (selected) SurfaceVariantDark else SurfaceDark,
                            animationSpec = tween(170),
                            label = "segBg_${segment.name}"
                        )
                        val fg = if (selected) TextPrimary else TextSecondary
                        val borderColor = if (selected) BorderActive else BorderDark
                        val interaction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .tactilePressScale(interaction, pressedScale = 0.96f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(bg)
                                .border(1.dp, borderColor, RoundedCornerShape(9.dp))
                                .clickable(
                                    interactionSource = interaction,
                                    indication = LocalIndication.current
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectSegment(segment)
                                }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                                .testTag("${testTagPrefix}_${segment.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (count > 0) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(dotColor, CircleShape)
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                text = title,
                                color = fg,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) SurfaceCardHighlight else SurfaceInput)
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = count.toString(),
                                    color = if (count > 0 && selected) dotColor else if (selected) TextPrimary else TextSecondary,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            @Composable
            fun ArchivePillButton(modifier: Modifier = Modifier) {
                val archiveInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = modifier
                        .heightIn(min = 48.dp)
                        .tactilePressScale(archiveInteraction, pressedScale = 0.95f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(archiveBg)
                        .border(1.dp, archiveBorder, RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = archiveInteraction,
                            indication = LocalIndication.current
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectSegment(GateWorkSegment.ARCHIVE)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("${testTagPrefix}_archive"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = archiveLabel,
                        tint = archiveFg,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = archiveLabel,
                        color = archiveFg,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (archiveSelected) SurfaceCardHighlight else SurfaceInput)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = archiveCount.toString(),
                            color = archiveFg,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (narrowPhone) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PrimaryTabsBar(modifier = Modifier.fillMaxWidth())
                    ArchivePillButton(modifier = Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PrimaryTabsBar(modifier = Modifier.weight(1f))
                    ArchivePillButton()
                }
            }
        }

        if (primaryActionLabel != null || secondaryActionLabel != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (secondaryActionLabel != null && onSecondaryAction != null) {
                    OutlinedButton(
                        onClick = onSecondaryAction,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = ButtonSecondaryBg,
                            contentColor = if (secondaryActionSelected) TextPrimary else TextSecondary
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (secondaryActionSelected) BorderActive else ButtonSecondaryBorder
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .then(if (secondaryActionTestTag != null) Modifier.testTag(secondaryActionTestTag) else Modifier)
                    ) {
                        Text(
                            text = secondaryActionLabel,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (primaryActionLabel != null && onPrimaryAction != null) {
                    Button(
                        enabled = primaryActionEnabled,
                        onClick = onPrimaryAction,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ButtonPrimaryBg,
                            contentColor = ButtonPrimaryText
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .then(if (primaryActionTestTag != null) Modifier.testTag(primaryActionTestTag) else Modifier)
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = primaryActionLabel,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        bottomContent?.invoke(this)
    }
}

@Composable
internal fun GateStatusAccentCard(
    accent: Color,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    isArchiveMuted: Boolean = false,
    isUrgentGlow: Boolean = false,
    testTagName: String? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val borderColor = when {
        isSelected -> SteelAccent
        isUrgentGlow -> MicroStatusError
        else -> accent
    }
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.tactilePressScale(interactionSource, pressedScale = 0.985f) else Modifier)
            .uhdGlassSurface(
                shape = shape,
                accentColor = borderColor,
                highlighted = isSelected || isUrgentGlow
            )
            .drawBehind {
                drawRect(
                    color = accent.copy(alpha = if (isArchiveMuted) 0.4f else 0.85f),
                    size = Size(3.5.dp.toPx(), size.height)
                )
            }
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = onClick
                    )
                } else Modifier
            )
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 15.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
            content = content
        )
    }
}

@Composable
internal fun GateQuickActionButton(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    filled: Boolean = false,
    enabled: Boolean = true,
    testTagName: String? = null,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    if (filled) {
        Button(
            enabled = enabled,
            onClick = onClick,
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = ButtonPrimaryBg,
                contentColor = ButtonPrimaryText,
                disabledContainerColor = SurfaceInput,
                disabledContentColor = TextMuted
            ),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = modifier
                .heightIn(min = 48.dp)
                .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    } else {
        OutlinedButton(
            enabled = enabled,
            onClick = onClick,
            shape = shape,
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = ButtonSecondaryBg,
                contentColor = ButtonSecondaryText,
                disabledContentColor = TextMuted
            ),
            border = BorderStroke(1.dp, if (enabled) ButtonSecondaryBorder else BorderDark),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = modifier
                .heightIn(min = 48.dp)
                .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = if (enabled) TextPrimary else TextMuted, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

internal enum class GateLogisticsCurrentFocus { DELIVERY, TRANSPORT, DISPATCH }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GateLogisticsPackageCard(
    pkg: GateLogisticsPackage,
    currentFocus: GateLogisticsCurrentFocus,
    canModify: Boolean = true,
    onOpenDelivery: ((GateDelivery) -> Unit)? = null,
    onOpenTransport: ((GateTransportVisit) -> Unit)? = null,
    onOpenDispatch: ((GateDispatch) -> Unit)? = null,
    onCreateTransportForPackage: (() -> Unit)? = null,
    onCreateDispatchForPackage: (() -> Unit)? = null,
    onConfirmSuggestedLinks: ((GateTransportVisit, GateDelivery?, GateDispatch?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cardAccent = if (pkg.isFullyConnected) SegmentEmerald else SegmentAmber
    val del = pkg.primaryDelivery
    val tr = pkg.transport
    val disp = pkg.dispatch
    val hasSuggestedOnly = pkg.isDeliverySuggestedOnly || pkg.isDispatchSuggestedOnly

    GateSectionCard(
        title = "PAKIET LOGISTYCZNY",
        subtitle = buildString {
            append("Rampa: ${pkg.effectiveRamp ?: "—"}")
            append(" • Pojazd: ${pkg.effectivePlate ?: "—"}")
            pkg.effectiveCarrier?.let { append(" • $it") }
            pkg.totalWeightKg?.let { if (it > 0.0) append(" • ${formatGateWeightKg(it)} kg") }
        },
        accent = cardAccent,
        headerAction = {
            GateStatusBadge(
                text = when {
                    pkg.isFullyConnected -> "PEŁNY 3/3"
                    hasSuggestedOnly -> "${pkg.linkedNodesCount}/3 SUGESTIA"
                    else -> "${pkg.linkedNodesCount}/3 POŁĄCZONE"
                },
                color = if (pkg.isFullyConnected) MicroStatusLive else if (hasSuggestedOnly) MicroStatusWarning else TextSecondary
            )
        }
    ) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GatePackageNodePill(
                title = "AWIZACJA",
                value = del?.reference ?: "Brak",
                statusLabel = when {
                    del == null -> "NIEPOŁĄCZONA"
                    pkg.isDeliverySuggestedOnly -> "SUGESTIA"
                    del.closedAt != null -> "ZAMKNIĘTA"
                    del.arrivedAt != null -> "PRZYJĘTA"
                    else -> "OCZEKUJE"
                },
                accent = when {
                    del == null -> TextMuted
                    pkg.isDeliverySuggestedOnly -> MicroStatusWarning
                    del.arrivedAt != null -> MicroStatusLive
                    else -> MicroStatusWarning
                },
                isPresent = del != null,
                isCurrent = currentFocus == GateLogisticsCurrentFocus.DELIVERY,
                testTagName = "gate_pkg_node_delivery",
                modifier = Modifier.weight(1f),
                onClick = if (del != null && currentFocus != GateLogisticsCurrentFocus.DELIVERY && onOpenDelivery != null) {
                    { onOpenDelivery(del) }
                } else null
            )

            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = null,
                tint = BorderLight,
                modifier = Modifier.size(14.dp)
            )

            GatePackageNodePill(
                title = "TRANSPORT",
                value = tr?.licensePlate ?: "Brak auta",
                statusLabel = when (tr?.status) {
                    GateTransportStatus.AT_RAMP -> "NA RAMPIE"
                    GateTransportStatus.CHECKED_IN -> "NA BRAMIE"
                    GateTransportStatus.BLOCKED -> "BLOKADA"
                    GateTransportStatus.CHECKED_OUT -> "WYJECHAŁ"
                    null -> "NIEZAMELDOWANY"
                },
                accent = when (tr?.status) {
                    GateTransportStatus.AT_RAMP -> MicroStatusLive
                    GateTransportStatus.CHECKED_IN -> MicroStatusWarning
                    GateTransportStatus.BLOCKED -> MicroStatusError
                    GateTransportStatus.CHECKED_OUT -> TextSecondary
                    null -> TextMuted
                },
                isPresent = tr != null,
                isCurrent = currentFocus == GateLogisticsCurrentFocus.TRANSPORT,
                testTagName = "gate_pkg_node_transport",
                modifier = Modifier.weight(1f),
                onClick = if (tr != null && currentFocus != GateLogisticsCurrentFocus.TRANSPORT && onOpenTransport != null) {
                    { onOpenTransport(tr) }
                } else null
            )

            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = null,
                tint = BorderLight,
                modifier = Modifier.size(14.dp)
            )

            GatePackageNodePill(
                title = "WYDANIE",
                value = disp?.reference ?: "Brak",
                statusLabel = when {
                    disp == null -> "NIEUTWORZONE"
                    pkg.isDispatchSuggestedOnly -> "SUGESTIA"
                    disp.completedAt != null -> "ZAMKNIĘTE"
                    disp.loadedCount > 0 -> "${disp.loadedCount}/${disp.unitCount} ZAŁ."
                    else -> "0/${disp.unitCount} OCZ."
                },
                accent = when {
                    disp == null -> TextMuted
                    pkg.isDispatchSuggestedOnly -> MicroStatusWarning
                    disp.completedAt != null -> TextSecondary
                    disp.loadedCount > 0 -> MicroStatusLive
                    else -> MicroStatusWarning
                },
                isPresent = disp != null,
                isCurrent = currentFocus == GateLogisticsCurrentFocus.DISPATCH,
                testTagName = "gate_pkg_node_dispatch",
                modifier = Modifier.weight(1f),
                onClick = if (disp != null && currentFocus != GateLogisticsCurrentFocus.DISPATCH && onOpenDispatch != null) {
                    { onOpenDispatch(disp) }
                } else null
            )
        }

        val showConfirmSuggested = canModify && tr != null && hasSuggestedOnly && onConfirmSuggestedLinks != null
        val showAddTransport = canModify && tr == null && onCreateTransportForPackage != null
        val showAddDispatch = canModify && disp == null && onCreateDispatchForPackage != null
        if (showConfirmSuggested || showAddTransport || showAddDispatch || pkg.linkedDispatches.size > 1 || pkg.deliveries.size > 1) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (canModify && tr != null && hasSuggestedOnly && onConfirmSuggestedLinks != null) {
                    GateQuickActionButton(
                        label = "POŁĄCZ PAKIET NA STAŁE",
                        accent = ButtonPrimaryBg,
                        filled = true,
                        icon = Icons.Outlined.Link,
                        testTagName = "gate_pkg_confirm_link_btn",
                        onClick = { onConfirmSuggestedLinks(tr, del, disp) }
                    )
                }
                if (canModify && tr == null && onCreateTransportForPackage != null) {
                    GateQuickActionButton(
                        label = "+ ZAMELDUJ AUTO",
                        accent = TextPrimary,
                        icon = Icons.Outlined.LocalShipping,
                        testTagName = "gate_pkg_checkin_transport_btn",
                        onClick = onCreateTransportForPackage
                    )
                }
                if (canModify && disp == null && onCreateDispatchForPackage != null) {
                    GateQuickActionButton(
                        label = "+ UTWÓRZ WYDANIE",
                        accent = TextPrimary,
                        icon = Icons.Outlined.Inventory2,
                        testTagName = "gate_pkg_create_dispatch_btn",
                        onClick = onCreateDispatchForPackage
                    )
                }
                if (pkg.deliveries.size > 1 && onOpenDelivery != null) {
                    pkg.deliveries.drop(1).take(3).forEach { extraDel ->
                        GateQuickActionButton(
                            label = "AWIZ: ${extraDel.reference}",
                            accent = ChromeSilver,
                            onClick = { onOpenDelivery(extraDel) }
                        )
                    }
                }
                if (pkg.linkedDispatches.size > 1 && onOpenDispatch != null) {
                    pkg.linkedDispatches.drop(1).take(3).forEach { extraDisp ->
                        GateQuickActionButton(
                            label = "WYD: ${extraDisp.reference}",
                            accent = ChromeSilver,
                            onClick = { onOpenDispatch(extraDisp) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GatePackageNodePill(
    title: String,
    value: String,
    statusLabel: String,
    accent: Color,
    isPresent: Boolean,
    isCurrent: Boolean,
    testTagName: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(11.dp)
    val bg = when {
        isCurrent -> SurfaceVariantDark
        isPresent -> SurfaceDark
        else -> SurfaceInput
    }
    val borderColor = when {
        isCurrent -> BorderActive
        isPresent -> BorderDark
        else -> BorderDark
    }
    Column(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(bg)
            .border(if (isCurrent) 1.5.dp else 1.dp, borderColor, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 7.dp)
            .testTag(testTagName),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .background(accent, CircleShape)
            )
            Text(
                text = if (isCurrent) "$title • TU" else title,
                color = accent,
                fontSize = 9.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = value,
            color = if (isPresent) TextPrimary else TextMuted,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = statusLabel,
            color = if (isPresent) accent else TextMuted,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}


