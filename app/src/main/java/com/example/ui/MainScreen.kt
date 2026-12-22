package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.PrinterStatusKind
import com.example.data.SnapshotHealthState
import com.example.ui.components.AuditLogDialog
import com.example.ui.components.DetailedNetworkAndSnapshotCard
import com.example.ui.components.LabelPrintEditorDialog
import com.example.ui.components.MultiUserPresenceListCard
import com.example.ui.components.SectorRingGauge
import com.example.ui.components.SettingsSheet
import com.example.ui.components.SharedWarehouseTopBar
import com.example.ui.components.TopBarCloudState
import com.example.ui.components.ZebraPrinterConfigDialog
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.launch

sealed class Screen(
    val route: String,
    val title: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val accentColor: Color,
    val barObsidianColor: Color,
    val barGraphiteColor: Color,
    val barGleamColor: Color
) {
    data object Scan : Screen(
        route = "scan",
        title = "SKANUJ",
        icon = Icons.Outlined.QrCodeScanner,
        accentColor = SegmentEmerald,
        barObsidianColor = BarScanObsidian,
        barGraphiteColor = BarScanGraphite,
        barGleamColor = BarScanGleam
    )
    data object Import : Screen(
        route = "import",
        title = "BUFOR",
        icon = Icons.Outlined.PhotoCamera,
        accentColor = SegmentCyan,
        barObsidianColor = BarImportObsidian,
        barGraphiteColor = BarImportGraphite,
        barGleamColor = BarImportGleam
    )
    data object Atypical : Screen(
        route = "t1",
        title = "T1/MRN",
        icon = Icons.Outlined.Description,
        accentColor = SegmentAmber,
        barObsidianColor = BarT1Obsidian,
        barGraphiteColor = BarT1Graphite,
        barGleamColor = BarT1Gleam
    )
    data object Database : Screen(
        route = "db",
        title = "BAZA",
        icon = Icons.AutoMirrored.Outlined.List,
        accentColor = SegmentViolet,
        barObsidianColor = BarDbObsidian,
        barGraphiteColor = BarDbGraphite,
        barGleamColor = BarDbGleam
    )
    data object Summary : Screen(
        route = "summary",
        title = "RAPORT",
        icon = Icons.Outlined.Summarize,
        accentColor = SegmentCoral,
        barObsidianColor = BarReportObsidian,
        barGraphiteColor = BarReportGraphite,
        barGleamColor = BarReportGleam
    )
    data object WebAdmin : Screen(
        route = "web",
        title = "WEB",
        icon = Icons.Outlined.Language,
        accentColor = SegmentOrchid,
        barObsidianColor = BarWebObsidian,
        barGraphiteColor = BarWebGraphite,
        barGleamColor = BarWebGleam
    )
}

private val SECTOR_WIDGET_KEYS = listOf("PATON", "B25", "B10", "WC")

@Composable
fun SectorWidgetPanel(viewModel: AppViewModel, onClose: (() -> Unit)? = null) {
    val inbound by viewModel.inboundPackages.collectAsStateWithLifecycle()
    val history by viewModel.historyPackages.collectAsStateWithLifecycle()

    val (totals, done) = remember(inbound, history) {
        val nextTotals = mutableMapOf("PATON" to 0, "B25" to 0, "B10" to 0, "WC" to 0)
        inbound.forEach { pkg ->
            val count = nextTotals[pkg.dest]
            if (count != null) {
                nextTotals[pkg.dest] = count + 1
            }
        }

        val nextDone = mutableMapOf("PATON" to 0, "B25" to 0, "B10" to 0, "WC" to 0)
        history.forEach { h ->
            val count = nextDone[h.dest]
            if (count != null) {
                nextDone[h.dest] = count + 1
            }
        }
        nextTotals to nextDone
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceDark)
            .border(1.dp, BorderDark)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(MicroStatusLive, CircleShape)
                )
                Text(
                    text = "STATUS SEKTORÓW DZIŚ",
                    color = TextPrimary,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }

            if (onClose != null) {
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = "Zamknij panel", tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val sectorCols = if (maxWidth < 360.dp) 2 else 4
            val rows = remember(sectorCols) { SECTOR_WIDGET_KEYS.chunked(sectorCols) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { rowSectors ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowSectors.forEach { sector ->
                            val t = totals[sector] ?: 0
                            val d = done[sector] ?: 0
                            val totalAll = t + d
                            val isComplete = totalAll > 0 && d >= totalAll
                            val progress = if (totalAll > 0) (d.toFloat() / totalAll.toFloat()).coerceIn(0f, 1f) else 0f

                            val sectorColor = if (isComplete) MicroStatusLive else TextPrimary

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(SurfaceDarkElevated, RoundedCornerShape(12.dp))
                                    .border(1.dp, if (isComplete) MicroStatusLive.copy(alpha = 0.5f) else BorderDark, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 8.dp, vertical = 9.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = sector,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        letterSpacing = 0.4.sp
                                    )
                                    if (isComplete) {
                                        Icon(Icons.Outlined.Check, contentDescription = null, tint = MicroStatusLive, modifier = Modifier.size(12.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                SectorRingGauge(
                                    progress = progress,
                                    accentColor = sectorColor,
                                    centerLabel = "${(progress * 100).toInt()}%",
                                    size = 40.dp,
                                    strokeWidth = 3.5.dp,
                                    isComplete = isComplete
                                )
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = "$d/$totalAll",
                                    color = TextPrimary,
                                    style = MetricMonoStyle,
                                    fontSize = 10.5.sp
                                )
                            }
                        }
                        repeat(sectorCols - rowSectors.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: AppViewModel = viewModel(),
    onLogout: () -> Unit = { viewModel.logout() },
    onSwitchToGlobal: () -> Unit = {}
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showSectorWidget by remember { mutableStateOf(false) }
    var showAuditLogDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showOnlineUsersDialog by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var isFullScreen by remember { mutableStateOf(false) }

    fun toggleFullScreen() {
        val window = (context as? android.app.Activity)?.window ?: return
        isFullScreen = !isFullScreen
        val insetsController = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        if (isFullScreen) {
            insetsController.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            insetsController.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            insetsController.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }

    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        viewModel.onAppForegroundResume()
    }

    val primaryTabs = remember {
        listOf(
            Screen.Scan,
            Screen.Import,
            Screen.Atypical,
            Screen.Database,
            Screen.Summary
        )
    }
    val allItems = remember { primaryTabs + Screen.WebAdmin }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: Screen.Scan.route
    val currentScreen = remember(currentRoute) {
        allItems.firstOrNull { it.route == currentRoute } ?: Screen.Scan
    }

    val stagingList by viewModel.stagingList.collectAsStateWithLifecycle()
    val inboundPackages by viewModel.inboundPackages.collectAsStateWithLifecycle()
    val stagingCount by remember { derivedStateOf { stagingList.size } }
    val inboundCount by remember { derivedStateOf { inboundPackages.size } }

    fun navigateTo(screen: Screen) {
        if (currentRoute != screen.route) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            viewModel.playUiTap()
        }
        navController.navigate(screen.route) {
            popUpTo(navController.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(currentRoute) {
        showSectorWidget = false
    }

    BackHandler(enabled = showSectorWidget || isFullScreen || currentRoute == Screen.WebAdmin.route) {
        when {
            showSectorWidget -> showSectorWidget = false
            isFullScreen -> toggleFullScreen()
            currentRoute == Screen.WebAdmin.route -> navigateTo(Screen.Scan)
        }
    }

    ApplySystemBarIconStyle(lightStatusBars = false, lightNavigationBars = false)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasBackdropBrush)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 600.dp
            val isExpandedTablet = maxWidth >= 840.dp

            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Transparent)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ChromeBarSurface)
                                .statusBarsPadding()
                        ) {
                            PaczkiSingleTopBar(
                                viewModel = viewModel,
                                screenTitle = if (currentScreen == Screen.WebAdmin) "Panel WWW" else currentScreen.title,
                                isFullScreen = isFullScreen,
                                showSectorWidget = showSectorWidget,
                                onOpenAuditLog = { showAuditLogDialog = true },
                                onOpenSettings = { showSettingsSheet = true },
                                onToggleFullScreen = { toggleFullScreen() },
                                onToggleSectorWidget = { showSectorWidget = !showSectorWidget },
                                onOpenWebAdmin = { navigateTo(Screen.WebAdmin) },
                                onOpenProfile = { showProfileDialog = true },
                                onOpenOnlineUsers = { showOnlineUsersDialog = true },
                                onSwitchToGlobal = onSwitchToGlobal,
                                onLogout = onLogout
                            )
                        }
                        PaczkiInlineSyncBanner(
                            viewModel = viewModel,
                            onOpenOnlineUsers = { showOnlineUsersDialog = true }
                        )
                        DtaEasterEggBanner(viewModel = viewModel)
                        AnimatedVisibility(
                            visible = showSectorWidget,
                            enter = expandVertically(tween(160, easing = FastOutSlowInEasing)) + fadeIn(tween(150)),
                            exit = shrinkVertically(tween(140, easing = FastOutSlowInEasing)) + fadeOut(tween(100))
                        ) {
                            SectorWidgetPanel(viewModel = viewModel, onClose = { showSectorWidget = false })
                        }
                    }
                },
                bottomBar = {
                    if (!isExpandedTablet) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ChromeBarSurface)
                        ) {
                            HorizontalDivider(thickness = 1.dp, color = ChromeBarBorder)
                            NavigationBar(
                                containerColor = ChromeBarSurface,
                                contentColor = ChromeBarText,
                                tonalElevation = 0.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                            ) {
                                primaryTabs.forEach { screen ->
                                    val isSelected = currentRoute == screen.route
                                    val tabAccent = screen.barGleamColor
                                    val badgeCount = when (screen) {
                                        Screen.Import -> stagingCount
                                        Screen.Database -> inboundCount
                                        else -> 0
                                    }
                                    NavigationBarItem(
                                        selected = isSelected,
                                        onClick = { navigateTo(screen) },
                                        modifier = Modifier.testTag("paczki_tab_${screen.route}"),
                                        icon = {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(24.dp)
                                                        .height(2.dp)
                                                        .background(if (isSelected) tabAccent else Color.Transparent, RoundedCornerShape(1.dp))
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(if (isSelected) tabAccent.copy(alpha = 0.14f) else Color.Transparent)
                                                        .padding(horizontal = 10.dp, vertical = 3.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    BadgedBox(
                                                        badge = {
                                                            if (badgeCount > 0) {
                                                                Badge(
                                                                    containerColor = if (isSelected) tabAccent else SteelSurface2,
                                                                    contentColor = if (isSelected) SteelOnAccent else SteelTextPrimary
                                                                ) {
                                                                    Text(
                                                                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                                                                        fontFamily = JetBrainsMonoFontFamily,
                                                                        fontSize = 9.sp,
                                                                        fontWeight = FontWeight.SemiBold
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    ) {
                                                        Icon(
                                                            imageVector = screen.icon,
                                                            contentDescription = screen.title,
                                                            tint = if (isSelected) tabAccent else SteelTextMuted,
                                                            modifier = Modifier.size(21.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = screen.title,
                                                color = if (isSelected) SteelTextPrimary else SteelTextMuted,
                                                fontSize = 10.sp,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = tabAccent,
                                            selectedTextColor = SteelTextPrimary,
                                            indicatorColor = Color.Transparent,
                                            unselectedIconColor = SteelTextMuted,
                                            unselectedTextColor = SteelTextMuted
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .padding(innerPadding)
                        .fillMaxSize()
                        .then(if (isExpandedTablet) Modifier.navigationBarsPadding() else Modifier)
                ) {
                    if (isExpandedTablet) {
                        NavigationRail(
                            containerColor = ChromeBarSurface,
                            contentColor = ChromeBarText,
                            modifier = Modifier
                                .fillMaxHeight()
                                .border(width = 1.dp, color = ChromeBarBorder)
                        ) {
                            Spacer(Modifier.height(8.dp))
                            allItems.forEach { screen ->
                                val isSelected = currentRoute == screen.route
                                val tabAccent = screen.barGleamColor
                                val badgeCount = when (screen) {
                                    Screen.Import -> stagingCount
                                    Screen.Database -> inboundCount
                                    else -> 0
                                }
                                NavigationRailItem(
                                    selected = isSelected,
                                    modifier = Modifier.testTag("paczki_tab_${screen.route}"),
                                    onClick = { navigateTo(screen) },
                                    icon = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(2.dp)
                                                    .height(22.dp)
                                                    .background(
                                                        if (isSelected) tabAccent else Color.Transparent,
                                                        RoundedCornerShape(1.dp)
                                                    )
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (isSelected) tabAccent.copy(alpha = 0.14f) else Color.Transparent)
                                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                BadgedBox(
                                                    badge = {
                                                        if (badgeCount > 0) {
                                                            Badge(
                                                                containerColor = if (isSelected) tabAccent else SteelSurface2,
                                                                contentColor = if (isSelected) SteelOnAccent else SteelTextPrimary
                                                            ) {
                                                                Text(
                                                                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                                                                    fontFamily = JetBrainsMonoFontFamily,
                                                                    fontSize = 9.sp,
                                                                    fontWeight = FontWeight.SemiBold
                                                                )
                                                            }
                                                        }
                                                    }
                                                ) {
                                                    Icon(
                                                        imageVector = screen.icon,
                                                        contentDescription = screen.title,
                                                        tint = if (isSelected) tabAccent else SteelTextMuted,
                                                        modifier = Modifier.size(21.dp)
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = screen.title,
                                            color = if (isSelected) SteelTextPrimary else SteelTextMuted,
                                            fontSize = 10.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = tabAccent,
                                        selectedTextColor = SteelTextPrimary,
                                        indicatorColor = Color.Transparent,
                                        unselectedIconColor = SteelTextMuted,
                                        unselectedTextColor = SteelTextMuted
                                    )
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val tabEnterEasing = remember { CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f) }
                        NavHost(
                            navController = navController,
                            startDestination = Screen.Scan.route,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(if (isWideScreen) Modifier.widthIn(max = 900.dp) else Modifier),
                            enterTransition = {
                                val fromIdx = allItems.indexOfFirst { it.route == initialState.destination.route }
                                val toIdx = allItems.indexOfFirst { it.route == targetState.destination.route }
                                val forward = fromIdx == -1 || toIdx == -1 || toIdx >= fromIdx
                                fadeIn(tween(150, easing = tabEnterEasing)) +
                                    slideInHorizontally(tween(170, easing = tabEnterEasing)) { w ->
                                        val offset = (w / 28).coerceAtLeast(10)
                                        if (forward) offset else -offset
                                    }
                            },
                            exitTransition = {
                                fadeOut(tween(110, easing = FastOutLinearInEasing))
                            },
                            popEnterTransition = {
                                fadeIn(tween(150, easing = tabEnterEasing)) +
                                    slideInHorizontally(tween(170, easing = tabEnterEasing)) { w -> -(w / 28).coerceAtLeast(10) }
                            },
                            popExitTransition = {
                                fadeOut(tween(110, easing = FastOutLinearInEasing))
                            }
                        ) {
                            composable(Screen.Scan.route) { ScanTab(viewModel) }
                            composable(Screen.Import.route) { ImportTab(viewModel) }
                            composable(Screen.Atypical.route) { AtypicalTab(viewModel) }
                            composable(Screen.Database.route) { DatabaseTab(viewModel) }
                            composable(Screen.Summary.route) {
                                SummaryTab(viewModel = viewModel, onOpenSettings = { showSettingsSheet = true })
                            }
                            composable(Screen.WebAdmin.route) { WebAdminTab(viewModel) }
                        }
                    }
                }
            }
        }
    }

    if (showOnlineUsersDialog) {
        val isNetworkOnline by viewModel.isNetworkOnline.collectAsStateWithLifecycle()
        val cloudConnectionStatus by viewModel.cloudConnectionStatus.collectAsStateWithLifecycle()
        val cloudDiagnosticError by viewModel.cloudDiagnosticError.collectAsStateWithLifecycle()
        val activeUsersCount by viewModel.activeUsersCount.collectAsStateWithLifecycle()
        val onlineUsersList by viewModel.onlineUsersList.collectAsStateWithLifecycle()
        val networkTransportInfo by viewModel.networkTransportInfo.collectAsStateWithLifecycle()
        val realtimeStreamsHealth by viewModel.realtimeStreamsHealth.collectAsStateWithLifecycle()
        val pendingLocalPackageSyncCount by viewModel.pendingLocalPackageSyncCount.collectAsStateWithLifecycle()
        val pendingAtypicalCount by viewModel.atypicalViewModel.pendingCount.collectAsStateWithLifecycle()
        val isLive = cloudConnectionStatus == "LIVE"
        val authDiagnostic = remember(cloudConnectionStatus, cloudDiagnosticError) { com.example.data.DeviceAuthManager.currentDiagnosticLabel() }
        val activeDbName = remember(context) { runCatching { viewModel.getActiveFirestoreDatabaseName() }.getOrDefault("—") }
        val needsAuthRecovery = com.example.ui.components.hasAuthOrPermissionDiagnostic(
            cloudConnectionStatus = cloudConnectionStatus,
            hasActiveDeviceSession = com.example.data.DeviceAuthManager.isDeviceSessionActive(),
            diagnostic = cloudDiagnosticError
        )
        AlertDialog(
            onDismissRequest = { showOnlineUsersDialog = false },
            containerColor = SurfaceDark,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        Icons.Outlined.Group,
                        contentDescription = null,
                        tint = if (isLive) TextPrimary else MicroStatusError,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        "STATUS SIECI I SYNCHRONIZACJI",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = TextPrimary
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DetailedNetworkAndSnapshotCard(
                        transportInfo = networkTransportInfo,
                        cloudConnectionStatus = cloudConnectionStatus,
                        streams = realtimeStreamsHealth,
                        activeDbName = activeDbName,
                        authDiagnostic = authDiagnostic,
                        pendingPackagesCount = pendingLocalPackageSyncCount,
                        pendingAtypicalCount = pendingAtypicalCount,
                        activeUsersCount = activeUsersCount,
                        cloudDiagnosticError = cloudDiagnosticError,
                        onGoogleSignIn = if (needsAuthRecovery) {
                            {
                                showOnlineUsersDialog = false
                                coroutineScope.launch {
                                    performGoogleSignIn(
                                        context = context,
                                        onSuccess = { _, email ->
                                            viewModel.reportAuthDiagnostic(null)
                                            if (!email.isNullOrBlank()) viewModel.setUserEmail(email)
                                            coroutineScope.launch {
                                                viewModel.restoreVerifiedGoogleSession(
                                                    forceTokenRefresh = true,
                                                    autoEnterIfLoggedOut = false
                                                )
                                                viewModel.retryCloudSync()
                                            }
                                            android.widget.Toast.makeText(context, "Połączono konto Google LIVE", android.widget.Toast.LENGTH_SHORT).show()
                                        },
                                        onError = { err ->
                                            viewModel.reportAuthDiagnostic(err)
                                            android.widget.Toast.makeText(context, err, android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    )
                                }
                            }
                        } else null,
                        onBrowserGoogleSignIn = if (needsAuthRecovery) {
                            {
                                showOnlineUsersDialog = false
                                coroutineScope.launch {
                                    performBrowserGoogleSignIn(
                                        context = context,
                                        onSuccess = { _, email ->
                                            viewModel.reportAuthDiagnostic(null)
                                            if (!email.isNullOrBlank()) viewModel.setUserEmail(email)
                                            coroutineScope.launch {
                                                viewModel.restoreVerifiedGoogleSession(
                                                    forceTokenRefresh = true,
                                                    autoEnterIfLoggedOut = false
                                                )
                                                viewModel.retryCloudSync()
                                            }
                                            android.widget.Toast.makeText(context, "Połączono konto Google LIVE", android.widget.Toast.LENGTH_SHORT).show()
                                        },
                                        onError = { err ->
                                            viewModel.reportAuthDiagnostic(err)
                                            android.widget.Toast.makeText(context, err, android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    )
                                }
                            }
                        } else null,
                        compactMode = false
                    )

                    MultiUserPresenceListCard(
                        users = onlineUsersList,
                        isNetworkOnline = isNetworkOnline,
                        isCloudLive = isLive,
                        emptyMessage = if (!isNetworkOnline) {
                            "Brak internetu — licznik użytkowników online wynosi 0."
                        } else if (!isLive) {
                            "Połącz chmurę Google LIVE (lub użyj logowania w przeglądarce dla klona Dual App), aby widzieć aktywnych użytkowników w czasie rzeczywistym."
                        } else {
                            "Oczekiwanie na pierwszy sygnał obecności z chmury..."
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showOnlineUsersDialog = false
                        viewModel.retryCloudSync()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ODŚWIEŻ SYNC", color = ChromePlatinum, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showOnlineUsersDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ZAMKNIJ", color = ChromePlatinum, fontWeight = FontWeight.Bold)
                }
            },
            shape = RoundedCornerShape(18.dp)
        )
    }

    if (showAuditLogDialog) {
        AuditLogDialog(
            viewModel = viewModel,
            onDismissRequest = { showAuditLogDialog = false }
        )
    }

    if (showSettingsSheet) {
        SettingsSheet(
            viewModel = viewModel,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showProfileDialog) {
        val activeUser by viewModel.activeUser.collectAsStateWithLifecycle()
        val userEmail by viewModel.userEmail.collectAsStateWithLifecycle()
        val isAdmin by viewModel.isAdminState.collectAsStateWithLifecycle()
        var editEmailText by remember { mutableStateOf(userEmail ?: "") }
        var isEditingEmail by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            containerColor = SurfaceDark,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.Person, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(20.dp))
                    Text("PROFIL I KONTO GOOGLE", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceVariantDark, RoundedCornerShape(10.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("ZALOGOWANY OPERATOR", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                            Text(activeUser, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ChromePlatinum)
                            Text(
                                text = if (isAdmin) "Rola: Operator Zespołu (Pełny dostęp)" else "Rola: Operator Zespołu",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ChromeSilver
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceVariantDark, RoundedCornerShape(10.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("ADRES E-MAIL / KONTO GOOGLE", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TextMuted)

                            if (isEditingEmail) {
                                OutlinedTextField(
                                    value = editEmailText,
                                    onValueChange = { editEmailText = it },
                                    label = { Text("E-mail powiadomień / Google", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = SteelAccent,
                                        unfocusedBorderColor = BorderDark,
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary
                                    )
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(onClick = { isEditingEmail = false }) {
                                        Text("Anuluj", fontSize = 11.sp, color = TextSecondary)
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Button(
                                        onClick = {
                                            viewModel.setUserEmail(editEmailText.trim().ifBlank { null })
                                            isEditingEmail = false
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("ZAPISZ", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ButtonPrimaryText)
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = userEmail ?: "Brak przypisanego adresu e-mail",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (userEmail != null) TextPrimary else TextSecondary
                                    )
                                    IconButton(
                                        onClick = {
                                            editEmailText = userEmail ?: ""
                                            isEditingEmail = true
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Outlined.Edit, contentDescription = "Edytuj e-mail", tint = ChromePlatinum, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Button(
                        onClick = {
                            showProfileDialog = false
                            onLogout()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                        border = BorderStroke(1.dp, BorderLight),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = ChromePlatinum, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("PRZEŁĄCZ OPERATORA (CHMURA LIVE)", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            showProfileDialog = false
                            viewModel.disconnectGoogleCloud()
                            onLogout()
                        },
                        border = BorderStroke(1.dp, MicroStatusError.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("ROZŁĄCZ / ZMIEŃ KONTO GOOGLE", color = MicroStatusError, fontWeight = FontWeight.Bold, fontSize = 10.5.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showProfileDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ZAMKNIJ", color = ChromePlatinum, fontWeight = FontWeight.Bold)
                }
            },
            shape = RoundedCornerShape(18.dp)
        )
    }

    val activePrintDraft by viewModel.activePrintDraft.collectAsStateWithLifecycle()
    val showPrinterConfigDialog by viewModel.showPrinterConfigDialog.collectAsStateWithLifecycle()
    val zebraConfigDialogState by viewModel.zebraConfig.collectAsStateWithLifecycle()
    val zebraTemplatesDialogState by viewModel.labelTemplates.collectAsStateWithLifecycle()
    val printerStatusDialogState by viewModel.printerStatus.collectAsStateWithLifecycle()

    activePrintDraft?.let { draft ->
        LabelPrintEditorDialog(
            draft = draft,
            templates = zebraTemplatesDialogState,
            printerConfig = zebraConfigDialogState,
            connectionState = printerStatusDialogState,
            onUpdateDraft = { viewModel.updatePrintDraft(it) },
            onApplyTemplate = { viewModel.applyTemplateToDraft(it) },
            onSaveTemplate = { name -> viewModel.saveCurrentDraftAsTemplate(name) },
            onDeleteTemplate = { id -> viewModel.deleteLabelTemplate(id) },
            onOpenPrinterConfig = { viewModel.openPrinterConfigDialog() },
            onPrint = { viewModel.printCurrentLabelDraft() },
            onDismiss = { viewModel.closePrintEditor() }
        )
    }

    if (showPrinterConfigDialog) {
        ZebraPrinterConfigDialog(
            config = zebraConfigDialogState,
            connectionState = printerStatusDialogState,
            onDismiss = { viewModel.closePrinterConfigDialog() },
            onSaveConfig = { viewModel.saveZebraConfig(it) },
            onAddProfile = { name, ip, port -> viewModel.addZebraProfile(name, ip, port) },
            onSelectProfile = { viewModel.selectZebraProfile(it) },
            onDeleteProfile = { viewModel.deleteZebraProfile(it) },
            onTestConnection = { ip, port -> viewModel.testZebraConnection(ip, port) },
            onPrintTestLabel = { cfg -> viewModel.printTestZebraLabel(cfg) }
        )
    }
}

@Composable
private fun PaczkiSingleTopBar(
    viewModel: AppViewModel,
    screenTitle: String,
    isFullScreen: Boolean,
    showSectorWidget: Boolean,
    onOpenAuditLog: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onToggleSectorWidget: () -> Unit,
    onOpenWebAdmin: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenOnlineUsers: () -> Unit,
    onSwitchToGlobal: () -> Unit,
    onLogout: () -> Unit
) {
    val audioEnabled by viewModel.audioEnabled.collectAsStateWithLifecycle()
    val isNetworkOnline by viewModel.isNetworkOnline.collectAsStateWithLifecycle()
    val cloudConnectionStatus by viewModel.cloudConnectionStatus.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val zebraConfig by viewModel.zebraConfig.collectAsStateWithLifecycle()
    val printerStatus by viewModel.printerStatus.collectAsStateWithLifecycle()

    var showZebraMenu by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    val isLive = isNetworkOnline && cloudConnectionStatus == "LIVE"
    val cloudState = when {
        isSyncing -> TopBarCloudState.SYNC
        isLive -> TopBarCloudState.LIVE
        else -> TopBarCloudState.OFFLINE
    }

    SharedWarehouseTopBar(
        title = screenTitle,
        cloudState = cloudState,
        onStatusClick = onOpenOnlineUsers,
        printerStatus = printerStatus,
        zebraIp = zebraConfig.ipAddress,
        onPrinterClick = { showZebraMenu = true },
        audioEnabled = audioEnabled,
        onToggleAudio = { viewModel.toggleAudio() },
        overflowExpanded = showOverflowMenu,
        onOverflowExpandedChange = { showOverflowMenu = it },
        statusPillTestTag = "header_cloud_status_pill",
        printerTestTag = "header_zebra_config_chip",
        audioTestTag = "paczki_audio_toggle_button",
        overflowTestTag = "paczki_overflow_menu_button",
        zebraMenuExpanded = showZebraMenu,
        onZebraMenuDismiss = { showZebraMenu = false },
        zebraMenuContent = {
            DropdownMenuItem(
                text = {
                    Text(
                        text = if (zebraConfig.ipAddress.isNotBlank()) "Drukarka Zebra (${zebraConfig.ipAddress})" else "Konfiguracja drukarki Zebra",
                        color = TextPrimary,
                        fontSize = 13.sp
                    )
                },
                leadingIcon = { Icon(Icons.Outlined.Print, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                onClick = {
                    showZebraMenu = false
                    viewModel.openPrinterConfigDialog()
                }
            )
            DropdownMenuItem(
                text = { Text("Kody i etykiety Zebra", color = TextPrimary, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Outlined.QrCode2, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                onClick = {
                    showZebraMenu = false
                    viewModel.openManualPrintEditor()
                }
            )
        },
        overflowMenuContent = {
            DropdownMenuItem(
                text = { Text("Ustawienia", color = TextPrimary, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                onClick = {
                    showOverflowMenu = false
                    onOpenSettings()
                },
                modifier = Modifier.testTag("paczki_menu_settings")
            )
            DropdownMenuItem(
                text = { Text("Historia zdarzeń", color = TextPrimary, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Outlined.History, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                onClick = {
                    showOverflowMenu = false
                    onOpenAuditLog()
                }
            )
            DropdownMenuItem(
                text = { Text(if (showSectorWidget) "Ukryj statystyki sektorów" else "Statystyki sektorów", color = TextPrimary, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Outlined.BarChart, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                onClick = {
                    showOverflowMenu = false
                    onToggleSectorWidget()
                }
            )
            DropdownMenuItem(
                text = { Text(if (isFullScreen) "Wyjdź z pełnego ekranu" else "Pełny ekran", color = TextPrimary, fontSize = 13.sp) },
                leadingIcon = {
                    Icon(
                        if (isFullScreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                onClick = {
                    showOverflowMenu = false
                    onToggleFullScreen()
                }
            )
            DropdownMenuItem(
                text = { Text("Panel WWW (Control Tower)", color = TextPrimary, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Outlined.Language, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                onClick = {
                    showOverflowMenu = false
                    onOpenWebAdmin()
                },
                modifier = Modifier.testTag("paczki_menu_web_admin")
            )
            DropdownMenuItem(
                text = { Text("Profil i konto Google", color = TextPrimary, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                onClick = {
                    showOverflowMenu = false
                    onOpenProfile()
                }
            )
            HorizontalDivider(color = BorderDark)
            DropdownMenuItem(
                text = { Text("Przełącz na Global", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp)) },
                onClick = {
                    showOverflowMenu = false
                    onSwitchToGlobal()
                },
                modifier = Modifier.testTag("paczki_switch_to_global")
            )
            DropdownMenuItem(
                text = { Text("Wyloguj", color = MicroStatusError, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = MicroStatusError, modifier = Modifier.size(18.dp)) },
                onClick = {
                    showOverflowMenu = false
                    onLogout()
                },
                modifier = Modifier.testTag("paczki_logout_button")
            )
        }
    )
}

@Composable
private fun PaczkiInlineSyncBanner(
    viewModel: AppViewModel,
    onOpenOnlineUsers: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isNetworkOnline by viewModel.isNetworkOnline.collectAsStateWithLifecycle()
    val cloudConnectionStatus by viewModel.cloudConnectionStatus.collectAsStateWithLifecycle()
    val cloudDiagnosticError by viewModel.cloudDiagnosticError.collectAsStateWithLifecycle()
    val realtimeStreamsHealth by viewModel.realtimeStreamsHealth.collectAsStateWithLifecycle()
    val pendingPackagesCount by viewModel.pendingLocalPackageSyncCount.collectAsStateWithLifecycle()
    val pendingAtypicalCount by viewModel.atypicalViewModel.pendingCount.collectAsStateWithLifecycle()
    val totalPendingSyncCount = pendingPackagesCount + pendingAtypicalCount

    val isCloudAuthRequired = cloudConnectionStatus == "AUTH_REQUIRED"
    val isCloudReconnecting = cloudConnectionStatus == "RECONNECTING"
    val hasStreamError = realtimeStreamsHealth.any { it.state == SnapshotHealthState.ERROR }
    val inlineSyncDiag = remember(
        cloudConnectionStatus,
        cloudDiagnosticError,
        realtimeStreamsHealth,
        isNetworkOnline,
        totalPendingSyncCount
    ) {
        when {
            !isNetworkOnline && totalPendingSyncCount > 0 ->
                "Offline • W kolejce: $totalPendingSyncCount (auto-sync po powrocie sieci)"
            isNetworkOnline && totalPendingSyncCount > 0 && cloudConnectionStatus != "OFFLINE" && !isCloudAuthRequired ->
                "Kolejka chmury: $totalPendingSyncCount — trwa auto-ponawianie"
            else -> com.example.viewmodel.buildCompactSyncDiagnosticSummary(
                cloudConnectionStatus = cloudConnectionStatus,
                cloudDiagnosticError = cloudDiagnosticError,
                streams = realtimeStreamsHealth
            )
        }
    }

    // Automatic background retry loop when device is back online with queued Room operations
    LaunchedEffect(isNetworkOnline, totalPendingSyncCount, cloudConnectionStatus) {
        if (!isNetworkOnline || totalPendingSyncCount <= 0 || cloudConnectionStatus == "OFFLINE" || isCloudAuthRequired) {
            return@LaunchedEffect
        }
        var backoffMs = 15_000L
        while (isNetworkOnline && totalPendingSyncCount > 0 && cloudConnectionStatus != "OFFLINE" && !isCloudAuthRequired) {
            kotlinx.coroutines.delay(backoffMs)
            viewModel.retryCloudSync()
            backoffMs = (backoffMs * 2L).coerceAtMost(60_000L)
        }
    }

    val showOfflineQueueBanner = !isNetworkOnline && totalPendingSyncCount > 0
    val showOnlinePendingBanner = isNetworkOnline && totalPendingSyncCount > 0 && cloudConnectionStatus != "OFFLINE"
    val showInlineSyncBanner = showOfflineQueueBanner || showOnlinePendingBanner || (
        isNetworkOnline &&
            cloudConnectionStatus != "OFFLINE" &&
            (isCloudReconnecting || isCloudAuthRequired || hasStreamError || !cloudDiagnosticError.isNullOrBlank()) &&
            !inlineSyncDiag.isNullOrBlank()
        )

    AnimatedVisibility(
        visible = showInlineSyncBanner,
        enter = expandVertically(tween(160)) + fadeIn(tween(160)),
        exit = shrinkVertically(tween(140)) + fadeOut(tween(140))
    ) {
        val hasActiveDeviceSession = com.example.data.DeviceAuthManager.isDeviceSessionActive()
        val requiresSignInAction = isNetworkOnline && (isCloudAuthRequired || !hasActiveDeviceSession)
        val isPermissionOrAuthDiag = com.example.ui.components.hasAuthOrPermissionDiagnostic(
            cloudConnectionStatus = cloudConnectionStatus,
            hasActiveDeviceSession = hasActiveDeviceSession,
            diagnostic = cloudDiagnosticError ?: inlineSyncDiag
        )
        val bannerAccent = when {
            showOfflineQueueBanner -> MicroStatusWarning
            hasStreamError || isPermissionOrAuthDiag || !cloudDiagnosticError.isNullOrBlank() -> MicroStatusError
            else -> MicroStatusWarning
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(SurfaceDark)
                .border(1.dp, bannerAccent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenOnlineUsers)
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag(if (totalPendingSyncCount > 0) "offline_queue_banner" else "inline_cloud_diagnostic_banner"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (bannerAccent == MicroStatusError) Icons.Outlined.Warning else Icons.Outlined.Sync,
                contentDescription = "Diagnostyka chmury",
                tint = bannerAccent,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = inlineSyncDiag.orEmpty(),
                color = TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (totalPendingSyncCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(bannerAccent.copy(alpha = 0.2f))
                        .border(1.dp, bannerAccent.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("offline_queue_count_badge")
                ) {
                    Text(
                        text = "$totalPendingSyncCount",
                        color = bannerAccent,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .clickable {
                        if (requiresSignInAction) {
                            coroutineScope.launch {
                                performGoogleSignIn(
                                    context = context,
                                    onSuccess = { _, email ->
                                        viewModel.reportAuthDiagnostic(null)
                                        if (!email.isNullOrBlank()) {
                                            viewModel.setUserEmail(email)
                                        }
                                        coroutineScope.launch {
                                            viewModel.restoreVerifiedGoogleSession(
                                                forceTokenRefresh = true,
                                                autoEnterIfLoggedOut = false
                                            )
                                            viewModel.retryCloudSync()
                                        }
                                    },
                                    onError = { err ->
                                        viewModel.reportAuthDiagnostic(err)
                                        onOpenOnlineUsers()
                                    }
                                )
                            }
                        } else {
                            viewModel.retryCloudSync()
                        }
                    }
                    .testTag("inline_cloud_diagnostic_action"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (requiresSignInAction) "POŁĄCZ" else "PONÓW",
                    color = ChromePlatinum,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(SurfaceDarkElevated)
                        .border(1.dp, BorderLight, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun DtaEasterEggBanner(viewModel: AppViewModel) {
    val active by viewModel.easterEggActive.collectAsStateWithLifecycle()
    val motto by viewModel.easterEggMotto.collectAsStateWithLifecycle()

    AnimatedVisibility(
        visible = active,
        enter = expandVertically(tween(180, easing = FastOutSlowInEasing)) + fadeIn(tween(160)),
        exit = shrinkVertically(tween(150, easing = FastOutSlowInEasing)) + fadeOut(tween(120))
    ) {
        val pulseTransition = rememberInfiniteTransition(label = "dta_badge_pulse")
        val pulseAlpha by pulseTransition.animateFloat(
            initialValue = 0.42f,
            targetValue = 0.92f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1250, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dta_badge_alpha"
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ChromeBarSurface)
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(SurfaceDarkElevated)
                .border(1.dp, SegmentCyan.copy(alpha = pulseAlpha), RoundedCornerShape(10.dp))
                .clickable { viewModel.deactivateEasterEgg() }
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("dta_easter_egg_badge"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(SegmentCyan.copy(alpha = pulseAlpha), CircleShape)
                )
                Text(
                    text = "TRYB DTA",
                    color = ChromePlatinum,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .background(SurfaceInput, RoundedCornerShape(6.dp))
                        .border(1.dp, BorderLight.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
                Text(
                    text = motto ?: "DTA do boju!",
                    color = TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Wyłącz tryb DTA",
                tint = TextSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
