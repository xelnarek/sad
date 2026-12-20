package com.example.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.kapikluska.kf5f.R
import com.example.ui.components.AuditVisualSection
import com.example.ui.components.DetailedNetworkAndSnapshotCard
import com.example.ui.components.HudReticleCornerOverlay
import com.example.ui.components.MultiUserPresenceListCard
import com.example.ui.components.ProcessingHUDIndicator
import com.example.ui.components.ShiftSectorDonutChart
import com.example.ui.components.pulseGlowBorder
import com.example.ui.components.pulseLoading
import com.example.ui.components.shimmerLoading
import com.example.ui.components.tactilePressScale
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SummaryTab(
    viewModel: AppViewModel,
    onOpenSettings: () -> Unit = {}
) {
    val inboundPackages by viewModel.inboundPackages.collectAsStateWithLifecycle()
    val historyPackages by viewModel.historyPackages.collectAsStateWithLifecycle()
    val isGeneratingAuditPdf by viewModel.isGeneratingAuditPdf.collectAsStateWithLifecycle()
    val isSendingReportEmail by viewModel.isSendingReportEmail.collectAsStateWithLifecycle()

    val activeUser by viewModel.activeUser.collectAsStateWithLifecycle()
    val isNetworkOnline by viewModel.isNetworkOnline.collectAsStateWithLifecycle()
    val cloudConnectionStatus by viewModel.cloudConnectionStatus.collectAsStateWithLifecycle()
    val cloudDiagnosticError by viewModel.cloudDiagnosticError.collectAsStateWithLifecycle()
    val cooldownUntilMs by viewModel.aiCooldownUntilMs.collectAsStateWithLifecycle()
    val cloudAuthScope = rememberCoroutineScope()

    val totalPackages = remember(inboundPackages, historyPackages) { inboundPackages.size + historyPackages.size }
    val totalInboundWeight = remember(inboundPackages) { inboundPackages.sumOf { it.weight ?: 0.0 } }
    val totalHistoryWeight = remember(historyPackages) { historyPackages.sumOf { it.weight ?: 0.0 } }
    val totalInboundColli = remember(inboundPackages) { inboundPackages.sumOf { it.colli ?: 1 } }
    val totalHistoryColli = remember(historyPackages) { historyPackages.sumOf { it.colli ?: 1 } }
    val totalAllColli = remember(totalInboundColli, totalHistoryColli) { totalInboundColli + totalHistoryColli }
    val dispatchRate = remember(totalPackages, historyPackages) {
        if (totalPackages > 0) (historyPackages.size.toFloat() / totalPackages.toFloat()) * 100f else 0f
    }
    val sectorGroups = remember(historyPackages) { historyPackages.groupBy { it.dest } }

    val isAdmin by viewModel.isAdminState.collectAsStateWithLifecycle()
    val userEmail by viewModel.userEmail.collectAsStateWithLifecycle()
    val imapUserVal by viewModel.imapUser.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var jsonImportText by remember { mutableStateOf("") }
    var showImportModal by remember { mutableStateOf(false) }
    var showDecryptedCodeModal by remember { mutableStateOf(false) }
    var showAuditLogModal by remember { mutableStateOf(false) }
    var showSummaryUsersDialog by remember { mutableStateOf(false) }
    var newAllowedUserName by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("summary_list"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item(key = "summary_hero") {
            // Command Center Hero Banner (Ultra-HD Optical Framing)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp)
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        accentColor = ChromePlatinum,
                        highlighted = true
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_wms_hero_banner_1790634552699),
                    contentDescription = "WMS Command Center",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    ChromeBarSurface.copy(alpha = 0.14f),
                                    ChromeBarSurface.copy(alpha = 0.65f),
                                    ChromeBarSurface.copy(alpha = 0.94f)
                                )
                            )
                        )
                )
                HudReticleCornerOverlay(
                    accentColor = ChromeBarText.copy(alpha = 0.72f),
                    cornerLength = 14.dp,
                    strokeWidth = 1.6.dp,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    contentAlignment = Alignment.BottomStart
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                "KAPITAN KLUSKA WMS",
                                color = ChromeBarText,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                "Centrala Danych & Analityka Magazynowa",
                                color = ChromeBarSecondary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .background(SegmentCoral.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                                .border(1.dp, SegmentCoral.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                "ENGINE V10",
                                color = SegmentCoral,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }

        item(key = "summary_network") {
            val networkTransportInfo by viewModel.networkTransportInfo.collectAsStateWithLifecycle()
            val realtimeStreamsHealth by viewModel.realtimeStreamsHealth.collectAsStateWithLifecycle()
            val pendingLocalPackageSyncCount by viewModel.pendingLocalPackageSyncCount.collectAsStateWithLifecycle()
            val pendingAtypicalCount by viewModel.atypicalViewModel.pendingCount.collectAsStateWithLifecycle()
            val activeUsersCount by viewModel.activeUsersCount.collectAsStateWithLifecycle()

            Text(
                "Analityka i Diagnostyka Engine",
                color = CanvasTextPrimary,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))

            val summaryNeedsAuthRecovery = com.example.ui.components.hasAuthOrPermissionDiagnostic(
                cloudConnectionStatus = cloudConnectionStatus,
                hasActiveDeviceSession = com.example.data.DeviceAuthManager.isDeviceSessionActive(),
                diagnostic = cloudDiagnosticError
            )
            DetailedNetworkAndSnapshotCard(
                transportInfo = networkTransportInfo,
                cloudConnectionStatus = cloudConnectionStatus,
                streams = realtimeStreamsHealth,
                activeDbName = viewModel.getActiveFirestoreDatabaseName(),
                authDiagnostic = com.example.data.DeviceAuthManager.currentDiagnosticLabel(),
                pendingPackagesCount = pendingLocalPackageSyncCount,
                pendingAtypicalCount = pendingAtypicalCount,
                activeUsersCount = if (cloudConnectionStatus == "LIVE" && isNetworkOnline) activeUsersCount else 0,
                cloudDiagnosticError = cloudDiagnosticError,
                onRefreshSync = {
                    viewModel.retryCloudSync()
                    Toast.makeText(context, "Ponowiono synchronizację z Firebase", Toast.LENGTH_SHORT).show()
                },
                onOpenMultiUserDialog = { showSummaryUsersDialog = true },
                onGoogleSignIn = if (summaryNeedsAuthRecovery) {
                    {
                        cloudAuthScope.launch {
                            performGoogleSignIn(
                                context = context,
                                onSuccess = { _, email ->
                                    viewModel.reportAuthDiagnostic(null)
                                    if (!email.isNullOrBlank()) viewModel.setUserEmail(email)
                                    viewModel.enterWorkspaceWithVerifiedGoogle()
                                },
                                onError = { msg ->
                                    viewModel.reportAuthDiagnostic(msg)
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                    }
                } else null,
                onBrowserGoogleSignIn = if (summaryNeedsAuthRecovery) {
                    {
                        cloudAuthScope.launch {
                            performBrowserGoogleSignIn(
                                context = context,
                                onSuccess = { _, email ->
                                    viewModel.reportAuthDiagnostic(null)
                                    if (!email.isNullOrBlank()) viewModel.setUserEmail(email)
                                    viewModel.enterWorkspaceWithVerifiedGoogle()
                                },
                                onError = { msg ->
                                    viewModel.reportAuthDiagnostic(msg)
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                    }
                } else null,
                compactMode = false,
                modifier = Modifier.testTag("network_detail_card")
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        item(key = "summary_ai_status") {
            var cooldownSec by remember(cooldownUntilMs) { mutableIntStateOf(com.example.service.AiQuotaCooldown.remainingSeconds()) }
            LaunchedEffect(cooldownUntilMs) {
                while (true) {
                    val left = com.example.service.AiQuotaCooldown.remainingSeconds()
                    cooldownSec = left
                    if (left <= 0) break
                    kotlinx.coroutines.delay(1_000L)
                }
            }
            val aiStatusLabel = when {
                cooldownSec > 0 -> com.example.service.formatQuotaCooldownMessage(cooldownSec)
                isNetworkOnline -> "Chmura AI"
                else -> "Tryb lokalny OCR"
            }
            val aiStatusDot = when {
                cooldownSec > 0 -> MicroStatusWarning
                isNetworkOnline -> MicroStatusLive
                else -> TextMuted
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceDark)
                    .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("summary_ai_status_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(Modifier.size(7.dp).background(aiStatusDot, CircleShape))
                Text(
                    text = aiStatusLabel,
                    color = if (cooldownSec > 0) MicroStatusWarning else TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        item(key = "summary_kpi") {
            // KPI Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiCard(
                    title = "W BUFORZE",
                    value = "${inboundPackages.size} ($totalInboundColli)",
                    subtext = "${String.format(Locale.US, "%.1f", totalInboundWeight)} kg",
                    color = ChromePlatinum,
                    modifier = Modifier.weight(1f)
                )

                KpiCard(
                    title = "WYDANE DZIŚ",
                    value = "${historyPackages.size} ($totalHistoryColli)",
                    subtext = "${String.format(Locale.US, "%.1f", totalHistoryWeight)} kg",
                    color = ChromeSilver,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiCard(
                    title = "SUMA PRZESYŁEK",
                    value = "$totalPackages ($totalAllColli)",
                    subtext = "AWB (Paczki)",
                    color = ChromeSilver,
                    modifier = Modifier.weight(1f)
                )

                KpiCard(
                    title = "WSKAŹNIK WYDAŃ",
                    value = "${String.format(Locale.US, "%.0f", dispatchRate)}%",
                    subtext = "Kompletacja shiftu",
                    color = ChromePlatinum,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
        }

        item(key = "summary_diag") {
            // Diagnostics Panel
            val testResults by viewModel.testResults.collectAsStateWithLifecycle()
            val isDiagRunning = remember(testResults) { testResults.any { it.status == "RUNNING" } }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        accentColor = ChromeSilver,
                        highlighted = isDiagRunning
                    )
                    .then(
                        if (isDiagRunning) {
                            Modifier.pulseGlowBorder(
                                isPulsing = true,
                                glowColor = ChromePlatinum,
                                minWidth = 1.dp,
                                maxWidth = 2.4.dp,
                                shape = RoundedCornerShape(16.dp)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .shimmerLoading(isLoading = isDiagRunning)
                    .padding(16.dp)
            ) {
                Column {
                    AnimatedVisibility(visible = isDiagRunning) {
                        Column {
                            ProcessingHUDIndicator(
                                text = "DIAGNOSTYKA MODUŁÓW W TOKU...",
                                detail = "Weryfikacja Room, Firestore, TTS, OCR i parsera",
                                accentColor = ChromePlatinum
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "DIAGNOSTYKA KAPIKLUSKA ENGINE",
                            color = SegmentCoral,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            letterSpacing = 0.5.sp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showAuditLogModal = true },
                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .border(1.dp, SegmentCoral.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Outlined.History, null, tint = SegmentCoral, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("REJESTR AUDYTU", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                            }

                            Button(
                                onClick = { viewModel.runSystemTests() },
                                enabled = !isDiagRunning,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ButtonPrimaryBg,
                                    contentColor = ButtonPrimaryText,
                                    disabledContainerColor = ButtonPrimaryBg.copy(alpha = 0.45f)
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Outlined.PlayArrow, null, tint = ButtonPrimaryText, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    if (isDiagRunning) "TESTOWANIE..." else "TESTY",
                                    color = ButtonPrimaryText,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (testResults.isEmpty()) {
                        Text(
                            "Kliknij TESTY, aby uruchomić pełną diagnostykę modułów.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            testResults.forEach { test ->
                                val isRunning = test.status == "RUNNING"
                                val isFail = test.status != "PASS" && !isRunning
                                val badgeColor = when (test.status) {
                                    "PASS" -> SegmentEmerald
                                    "RUNNING" -> SegmentAmber
                                    else -> MicroStatusError
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SurfaceInput)
                                        .border(
                                            1.dp,
                                            if (isRunning) ChromePlatinum.copy(alpha = 0.55f) else BorderDark,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .shimmerLoading(isLoading = isRunning)
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(test.name, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Text(test.detail, color = TextSecondary, fontSize = 10.sp)
                                    }

                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isFail) MicroStatusError.copy(alpha = 0.16f) else SurfaceDarkElevated)
                                            .border(1.dp, if (isFail) MicroStatusError.copy(alpha = 0.5f) else BorderLight, RoundedCornerShape(6.dp))
                                            .pulseLoading(isPulsing = isRunning, minScale = 0.94f, maxScale = 1.06f, durationMillis = 650)
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            test.status,
                                            color = badgeColor,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }

        item(key = "summary_donut") {
            // Sector Progress Breakdown Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceDark)
                    .border(1.dp, BorderDark, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Column {
                    Text(
                        "PODZIAŁ WYDAŃ NA SEKTORY",
                        color = TextPrimary,
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    ShiftSectorDonutChart(
                        sectorCounts = sectorGroups.mapValues { it.value.size },
                        totalIssued = historyPackages.size
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    listOf("PATON", "B25", "B10", "WC").forEach { s ->
                        val count = sectorGroups[s]?.size ?: 0
                        val targetPercent = if (historyPackages.isNotEmpty()) (count.toFloat() / historyPackages.size.toFloat()) else 0f
                        val percent by animateFloatAsState(
                            targetValue = targetPercent,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "sectorProgress_$s"
                        )
                        val sColor = when (s) {
                            "PATON" -> NeonPaton
                            "B25" -> NeonB25
                            "B10" -> NeonB10
                            "WC" -> NeonWc
                            else -> ChromeSilver
                        }

                        Column(modifier = Modifier.padding(vertical = 5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(s, color = sColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text(
                                    com.example.util.WarehouseFormatters.formatPolishPackageCount(count),
                                    color = TextPrimary,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(5.dp))
                            LinearProgressIndicator(
                                progress = { percent },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(CircleShape),
                                color = sColor,
                                trackColor = SurfaceInput,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }

        item(key = "summary_access") {
            // User Management Panel
            val allowedUsers by viewModel.allowedUsers.collectAsStateWithLifecycle()
            val canManageWorkspace = isAdmin || cloudConnectionStatus == "LIVE" || !userEmail.isNullOrBlank()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceDark)
                    .border(1.dp, BorderLight, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = "User Mgmt",
                            tint = ChromePlatinum,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                "KONTROLA DOSTĘPU OPERATORÓW",
                                color = ChromePlatinum,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Lista pracowników z prawem do logowania",
                                color = TextSecondary,
                                fontSize = 10.sp
                            )
                        }
                    }
                }

                Text(
                    "UPRAWNIENI OPERATORZY SYSTEMU:",
                    color = TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allowedUsers.forEach { user ->
                        Box(
                            modifier = Modifier
                                .background(SurfaceInput, RoundedCornerShape(8.dp))
                                .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
                                .padding(start = 10.dp, end = if (canManageWorkspace && user != "Użytkownik" && user != "Użytkownik2") 2.dp else 10.dp, top = 2.dp, bottom = 2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Outlined.Person, contentDescription = null, tint = ChromeSilver, modifier = Modifier.size(14.dp))
                                Text(user, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                if (canManageWorkspace && user != "Użytkownik" && user != "Użytkownik2") {
                                    IconButton(
                                        onClick = { viewModel.removeAllowedUser(user) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = "Usuń użytkownika $user",
                                            tint = MicroStatusError,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newAllowedUserName,
                        onValueChange = { newAllowedUserName = it },
                        placeholder = { Text("Dodaj nazwisko/ID (np. Marek)", color = TextMuted, fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SteelAccent,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    Button(
                        onClick = {
                            if (newAllowedUserName.isNotBlank()) {
                                viewModel.addAllowedUser(newAllowedUserName)
                                newAllowedUserName = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("+ DODAJ", color = ButtonPrimaryText, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }

        item(key = "summary_code") {
            // Code & Database Manifest Card
            val canManageWorkspace = isAdmin || cloudConnectionStatus == "LIVE" || !userEmail.isNullOrBlank()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        accentColor = BorderLight,
                        highlighted = canManageWorkspace
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Code,
                            contentDescription = "Code Decrypt",
                            tint = ChromePlatinum,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                "ODSZYFROWANIE KODU APKI I BAZY",
                                color = ChromePlatinum,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Pełny dostęp do zdekodowanego manifestu i bazy",
                                color = TextSecondary,
                                fontSize = 10.sp
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.copyFullAppCodeAndDataToClipboard(context) },
                        enabled = canManageWorkspace,
                        colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                        modifier = Modifier.weight(1.3f).height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.ContentCopy, null, tint = ButtonPrimaryText, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("KOPIUJ KOD I BAZĘ", fontSize = 10.5.sp, color = ButtonPrimaryText, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = { showDecryptedCodeModal = true },
                        enabled = canManageWorkspace,
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                        border = BorderStroke(1.dp, BorderLight),
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.Visibility, null, tint = ChromePlatinum, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("PODGLĄD", fontSize = 10.5.sp, color = ChromePlatinum, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }

        item(key = "summary_reports") {
            // Centrum Raportów (Unified Dark Slate Card with Shimmer/Pulse Processing)
            val isReportProcessing by viewModel.isReportProcessing.collectAsStateWithLifecycle()
            val isReportBusy = isReportProcessing || isSendingReportEmail
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(SurfaceVariantDark.copy(alpha = 0.45f), SurfaceDark)
                        )
                    )
                    .then(
                        if (isReportBusy) {
                            Modifier.pulseGlowBorder(
                                isPulsing = true,
                                glowColor = ChromePlatinum,
                                minWidth = 1.dp,
                                maxWidth = 2.4.dp,
                                shape = RoundedCornerShape(16.dp)
                            )
                        } else {
                            Modifier.border(1.dp, BorderDark, RoundedCornerShape(16.dp))
                        }
                    )
                    .shimmerLoading(isLoading = isReportBusy)
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AnimatedVisibility(visible = isReportBusy) {
                        ProcessingHUDIndicator(
                            text = if (isGeneratingAuditPdf) "GENEROWANIE DOKUMENTU PDF..." else "PRZYGOTOWANIE RAPORTU / E-MAIL...",
                            detail = "Kompilacja stanów magazynowych i załączników CSV",
                            accentColor = ChromePlatinum
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "CENTRUM RAPORTÓW, EKSPORTU I WYSYŁKI E-MAIL",
                            color = ChromeSilver,
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val recipient = userEmail?.trim()?.ifBlank { null } ?: imapUserVal.trim().ifBlank { null }
                                viewModel.sendWarehouseReportViaEmail(context, recipient)
                            },
                            enabled = !isReportBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ButtonPrimaryBg,
                                contentColor = ButtonPrimaryText,
                                disabledContainerColor = ButtonPrimaryBg.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Outlined.Email, null, tint = ButtonPrimaryText, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (isSendingReportEmail) "PRZYGOTOWANIE..." else "WYŚLIJ RAPORT E-MAIL",
                                fontSize = 10.sp,
                                color = ButtonPrimaryText,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = {
                                val recipient = userEmail?.trim()?.ifBlank { null } ?: imapUserVal.trim().ifBlank { null }
                                viewModel.sendCsvExportViaEmail(context, recipient)
                            },
                            enabled = !isReportBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SurfaceVariantDark,
                                disabledContainerColor = SurfaceVariantDark.copy(alpha = 0.6f)
                            ),
                            border = BorderStroke(1.dp, BorderLight),
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Outlined.Download, null, tint = ChromePlatinum, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (isSendingReportEmail) "GENEROWANIE..." else "WYŚLIJ CSV E-MAIL",
                                fontSize = 10.sp,
                                color = ChromePlatinum,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.copyReportToClipboard(context) },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput),
                            modifier = Modifier.weight(1f).height(48.dp).border(1.dp, BorderDark, RoundedCornerShape(10.dp)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Outlined.ContentCopy, null, tint = ChromeSilver, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("KOPIUJ TEKST", fontSize = 9.5.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                val json = viewModel.exportBackupJSON()
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("Kopia JSON KapiKluska", json)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "Kopia JSON bazy skopiowana do schowka!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput),
                            modifier = Modifier.weight(1.1f).height(48.dp).border(1.dp, BorderDark, RoundedCornerShape(10.dp)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Outlined.Download, null, tint = ChromePlatinum, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("KOPIA JSON", fontSize = 9.5.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { showImportModal = true },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput),
                            modifier = Modifier.weight(1f).height(48.dp).border(1.dp, BorderDark, RoundedCornerShape(10.dp)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Outlined.Upload, null, tint = ChromeSilver, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("PRZYWRÓĆ", fontSize = 9.5.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }

        item(key = "summary_master_audit") {
            // Card: AUDYT BASELINE VS CURRENT (PDF - 18 STRON)
            val isMasterAuditBusy = isGeneratingAuditPdf || isSendingReportEmail
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(SurfaceVariantDark.copy(alpha = 0.65f), SurfaceDark)
                        )
                    )
                    .then(
                        if (isMasterAuditBusy) {
                            Modifier.pulseGlowBorder(
                                isPulsing = true,
                                glowColor = ChromePlatinum,
                                minWidth = 1.dp,
                                maxWidth = 2.4.dp,
                                shape = RoundedCornerShape(16.dp)
                            )
                        } else {
                            Modifier.border(1.dp, BorderLight, RoundedCornerShape(16.dp))
                        }
                    )
                    .shimmerLoading(isLoading = isMasterAuditBusy)
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isGeneratingAuditPdf || isSendingReportEmail) {
                        ProcessingHUDIndicator(
                            text = if (isGeneratingAuditPdf) "GENEROWANIE AUDYTU PDF (18 STRON)..." else "WYSYŁANIE RAPORTU E-MAIL...",
                            detail = "Kompresja graficzna Canvas i szyfrowanie SMTPS",
                            accentColor = ChromePlatinum
                        )
                    }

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
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(20.dp))
                            Text(
                                "AUDYT: BASELINE vs OBECNA WERSJA (18 STRON)",
                                color = TextPrimary,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .background(SurfaceDarkElevated, RoundedCornerShape(6.dp))
                                .border(1.dp, BorderLight, RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text("v1.4 • 12.2026", color = ChromeSilver, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    AuditVisualSection(modifier = Modifier.fillMaxWidth())

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.generateAndOpenAuditPdf(context) },
                            enabled = !isGeneratingAuditPdf,
                            colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                            modifier = Modifier
                                .weight(1.1f)
                                .heightIn(min = 48.dp)
                                .testTag("download_audit_pdf_button"),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Outlined.Download, null, tint = ButtonPrimaryText, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(if (isGeneratingAuditPdf) "TWORZENIE..." else "POBIERZ MASTER PDF", fontSize = 10.5.sp, color = ButtonPrimaryText, fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        Button(
                            onClick = { viewModel.sendAuditPdfViaEmail(context) },
                            enabled = !isSendingReportEmail,
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput),
                            border = BorderStroke(1.dp, BorderSpecular),
                            modifier = Modifier
                                .weight(1.2f)
                                .heightIn(min = 48.dp)
                                .testTag("email_audit_pdf_button"),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Outlined.Email, null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(if (isSendingReportEmail) "WYSYŁANIE..." else "WYŚLIJ NA E-MAIL", fontSize = 10.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))
        }

        item(key = "summary_history_header") {
            Text(
                "OSTATNIE ZREALIZOWANE WYDANIA",
                color = CanvasTextPrimary,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth(),
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (historyPackages.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .uhdGlassSurface(shape = RoundedCornerShape(14.dp), accentColor = BorderDark)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Brak wydanych przesyłek dzisiaj",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else {
            itemsIndexed(
                items = historyPackages.take(15),
                key = { _, h -> "${h.id}_${h.awb}" },
                contentType = { _, _ -> "history_row" }
            ) { _, h ->
                val sColor = when (h.dest) {
                    "PATON" -> NeonPaton
                    "B25" -> NeonB25
                    "B10" -> NeonB10
                    "WC" -> NeonWc
                    else -> SteelTextSecondary
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.5.dp)
                        .uhdGlassSurface(shape = RoundedCornerShape(12.dp), accentColor = sColor),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(52.dp)
                            .background(sColor)
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                h.awb,
                                color = TextPrimary,
                                style = AwbMonoStyle,
                                fontSize = 13.sp
                            )
                            Text("Czas wydania: ${h.historyTime ?: "--:--"}", color = TextSecondary, fontSize = 10.sp)
                        }

                        Box(
                            modifier = Modifier
                                .background(sColor.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                                .border(1.dp, sColor.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(h.dest, color = sColor, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, letterSpacing = 0.4.sp)
                        }
                    }
                }
            }
        }

        item(key = "summary_settings_link") {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceDark)
                    .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("summary_open_settings_link"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Ustawienia poczty, AI i głosu →",
                    color = TextSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showImportModal) {
        AlertDialog(
            onDismissRequest = { showImportModal = false },
            title = { Text("Wczytaj Kopię Zapasową (JSON)", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = jsonImportText,
                    onValueChange = { jsonImportText = it },
                    placeholder = { Text("Wklej zawartość pliku JSON...") },
                    modifier = Modifier.fillMaxWidth().height(140.dp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (jsonImportText.isNotBlank()) {
                            viewModel.importBackupJSON(jsonImportText)
                            jsonImportText = ""
                            showImportModal = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText)
                ) {
                    Text("PRZYWRÓĆ", color = ButtonPrimaryText, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportModal = false }) {
                    Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }

    if (showAuditLogModal) {
        com.example.ui.components.AuditLogDialog(
            viewModel = viewModel,
            onDismissRequest = { showAuditLogModal = false }
        )
    }

    if (showDecryptedCodeModal) {
        val decryptedText = remember(inboundPackages, historyPackages, activeUser, userEmail, cloudConnectionStatus) {
            viewModel.generateFullDecryptedAppCodeAndDataReport()
        }
        AlertDialog(
            onDismissRequest = { showDecryptedCodeModal = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Code, null, tint = SteelAccent)
                    Text("ODSZYFROWANY KOD I MANIFEST APKI", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text("Odszyfrowana struktura kodu, opis modułów oraz baza danych dla Admina Piotr:", fontSize = 11.sp, color = TextSecondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = decryptedText,
                        onValueChange = {},
                        readOnly = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                        textStyle = LocalTextStyle.current.copy(fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = SteelAccent,
                            unfocusedBorderColor = BorderDark
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.copyFullAppCodeAndDataToClipboard(context)
                        showDecryptedCodeModal = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText)
                ) {
                    Text("KOPIUJ DO SCHOWKA", fontWeight = FontWeight.Bold, color = ButtonPrimaryText)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDecryptedCodeModal = false }) {
                    Text("ZAMKNIJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }

    if (showSummaryUsersDialog) {
        val activeUsersCount by viewModel.activeUsersCount.collectAsStateWithLifecycle()
        val onlineUsersList by viewModel.onlineUsersList.collectAsStateWithLifecycle()
        val isLive = cloudConnectionStatus == "LIVE"
        val summaryNeedsAuthRecovery = com.example.ui.components.hasAuthOrPermissionDiagnostic(
            cloudConnectionStatus = cloudConnectionStatus,
            hasActiveDeviceSession = com.example.data.DeviceAuthManager.isDeviceSessionActive(),
            diagnostic = cloudDiagnosticError
        )
        AlertDialog(
            onDismissRequest = { showSummaryUsersDialog = false },
            title = {
                Text("UŻYTKOWNICY ONLINE I SESJE", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MultiUserPresenceListCard(
                        users = onlineUsersList,
                        isNetworkOnline = isNetworkOnline,
                        isCloudLive = isLive,
                        emptyMessage = if (!isNetworkOnline) {
                            "Brak internetu — licznik użytkowników online wynosi 0."
                        } else if (!isLive) {
                            "Połącz chmurę Google LIVE (lub przez przeglądarkę w klonie Dual App), aby widzieć aktywnych użytkowników w czasie rzeczywistym."
                        } else {
                            "Oczekiwanie na pierwszy sygnał obecności z chmury..."
                        }
                    )
                    if (summaryNeedsAuthRecovery) {
                        OutlinedButton(
                            onClick = {
                                showSummaryUsersDialog = false
                                cloudAuthScope.launch {
                                    performBrowserGoogleSignIn(
                                        context = context,
                                        onSuccess = { _, email ->
                                            viewModel.reportAuthDiagnostic(null)
                                            if (!email.isNullOrBlank()) viewModel.setUserEmail(email)
                                            viewModel.enterWorkspaceWithVerifiedGoogle()
                                        },
                                        onError = { msg ->
                                            viewModel.reportAuthDiagnostic(msg)
                                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        }
                                    )
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, BorderLight),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceVariantDark),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("summary_users_browser_google_button")
                        ) {
                            Text(
                                text = "ZALOGUJ PRZEZ PRZEGLĄDARKĘ (KLON)",
                                color = ChromePlatinum,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showSummaryUsersDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ZAMKNIJ", color = ChromePlatinum, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }
}

@Composable
fun KpiCard(
    title: String,
    value: String,
    subtext: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .uhdGlassSurface(
                shape = RoundedCornerShape(16.dp),
                accentColor = color,
                highlighted = true
            )
            .padding(16.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(color, CircleShape)
                )
                Text(
                    text = title,
                    color = color,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                color = TextPrimary,
                fontSize = 22.sp,
                style = MetricMonoStyle
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtext,
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
