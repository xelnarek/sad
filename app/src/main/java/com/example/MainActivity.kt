package com.example

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.os.Build
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.gate.GateScreen
import com.example.ui.LoginScreen
import com.example.ui.MainScreen
import com.example.ui.attemptSilentGoogleSignIn
import com.example.ui.recoverPendingBrowserGoogleSignIn
import com.example.ui.components.LabelPrintEditorDialog
import com.example.ui.components.ZebraPrinterConfigDialog
import com.example.ui.theme.KapiTheme
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()

    private val workspaceEnterEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    override fun onResume() {
        super.onResume()
        enableMaximumDisplayRefreshRate()
        appViewModel.onAppForegroundResume()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enableMaximumDisplayRefreshRate()
        }
    }

    private fun enableMaximumDisplayRefreshRate() {
        runCatching {
            val activeDisplay: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            }
            val currentMode = activeDisplay?.mode
            val supportedModes = activeDisplay?.supportedModes
            if (currentMode != null && !supportedModes.isNullOrEmpty()) {
                val sameResolutionModes = supportedModes.filter { mode ->
                    mode.physicalWidth == currentMode.physicalWidth &&
                        mode.physicalHeight == currentMode.physicalHeight
                }
                val bestMode = (if (sameResolutionModes.isNotEmpty()) sameResolutionModes else supportedModes.toList())
                    .maxByOrNull { it.refreshRate }
                if (bestMode != null) {
                    val attrs = window.attributes
                    if (attrs.preferredDisplayModeId != bestMode.modeId || attrs.preferredRefreshRate != bestMode.refreshRate) {
                        attrs.preferredDisplayModeId = bestMode.modeId
                        attrs.preferredRefreshRate = bestMode.refreshRate
                        window.attributes = attrs
                    }
                }
            } else {
                val attrs = window.attributes
                if (attrs.preferredRefreshRate < 120f) {
                    attrs.preferredRefreshRate = 120f
                    window.attributes = attrs
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                window.isFrameRatePowerSavingsBalanced = false
                window.setFrameRateBoostOnTouchEnabled(true)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        FirebaseAppBootstrap.initialize(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        enableMaximumDisplayRefreshRate()
        setContent {
            KapiTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val context = LocalContext.current
                    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
                    val isLoggedIn by appViewModel.isLoggedIn.collectAsStateWithLifecycle()
                    var selectedModule by rememberSaveable { mutableStateOf(appViewModel.getSavedWorkspaceModule()) }
                    var hasExplicitlyLoggedOut by rememberSaveable { mutableStateOf(false) }

                    // Online-first & offline-resilient startup:
                    // 1) If a verified Google session already exists (including admin emails from DeviceAuthManager.ADMIN_EMAILS or employee Google account),
                    //    refresh token when online and enter the workspace automatically.
                    // 2) Otherwise attempt silent Google Sign-In via Credential Manager if authorized on device.
                    LaunchedEffect(Unit) {
                        if (!hasExplicitlyLoggedOut && !appViewModel.isExplicitlyLoggedOut()) {
                            recoverPendingBrowserGoogleSignIn(
                                context = context,
                                onSuccess = { _, email ->
                                    appViewModel.reportAuthDiagnostic(null)
                                    if (!email.isNullOrBlank()) {
                                        appViewModel.setUserEmail(email)
                                    }
                                },
                                onError = { err ->
                                    if (err.isNotBlank()) {
                                        appViewModel.reportAuthDiagnostic(err)
                                    }
                                }
                            )
                            val restored = appViewModel.restoreVerifiedGoogleSession(
                                forceTokenRefresh = true,
                                autoEnterIfLoggedOut = true
                            )
                            if (!restored) {
                                attemptSilentGoogleSignIn(
                                    context = context,
                                    onSuccess = { _, _ ->
                                        coroutineScope.launch {
                                            appViewModel.restoreVerifiedGoogleSession(
                                                forceTokenRefresh = true,
                                                autoEnterIfLoggedOut = true
                                            )
                                        }
                                    },
                                    onUnauthenticated = {
                                        // Stay cleanly on LoginScreen for first-time account selection
                                    }
                                )
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = if (isLoggedIn) selectedModule else "LOGIN",
                        transitionSpec = {
                            fadeIn(tween(130, easing = workspaceEnterEasing))
                                .togetherWith(fadeOut(tween(85, easing = FastOutLinearInEasing)))
                        },
                        label = "rootWorkspaceTransition"
                    ) { workspaceState ->
                        if (workspaceState != "LOGIN") {
                            if (workspaceState == "GATE") {
                            val gateRolesRev by appViewModel.gateRolesRevision.collectAsStateWithLifecycle()
                            val activeUser by appViewModel.activeUser.collectAsStateWithLifecycle()
                            val userEmail by appViewModel.userEmail.collectAsStateWithLifecycle()
                            val isAdmin by appViewModel.isAdminState.collectAsStateWithLifecycle()
                            val allowedUsers by appViewModel.allowedUsers.collectAsStateWithLifecycle()
                            val zebraConfig by appViewModel.zebraConfig.collectAsStateWithLifecycle()
                            val zebraTemplates by appViewModel.labelTemplates.collectAsStateWithLifecycle()
                            val activePrintDraft by appViewModel.activePrintDraft.collectAsStateWithLifecycle()
                            val showPrinterConfigDialog by appViewModel.showPrinterConfigDialog.collectAsStateWithLifecycle()
                            val printerStatus by appViewModel.printerStatus.collectAsStateWithLifecycle()
                            val audioEnabled by appViewModel.audioEnabled.collectAsStateWithLifecycle()
                            val activeUsersCount by appViewModel.activeUsersCount.collectAsStateWithLifecycle()
                            val isNetworkOnline by appViewModel.isNetworkOnline.collectAsStateWithLifecycle()
                            val networkTransportInfo by appViewModel.networkTransportInfo.collectAsStateWithLifecycle()
                            val cloudConnectionStatus by appViewModel.cloudConnectionStatus.collectAsStateWithLifecycle()
                            val onlineUsersList by appViewModel.onlineUsersList.collectAsStateWithLifecycle()
                            var showGateSettingsSheet by remember { mutableStateOf(false) }

                            val usersList = remember(allowedUsers, activeUser) {
                                (allowedUsers + activeUser).distinct().sorted()
                            }
                            val assignments = remember(usersList, gateRolesRev, userEmail) {
                                usersList.associateWith { appViewModel.gateRolesFor(it) }
                            }
                            val canCreateDelivery = remember(activeUser, isAdmin, gateRolesRev, userEmail) {
                                isAdmin || appViewModel.canCreateDeliveryGate(activeUser)
                            }
                            val canOperateWarehouse = remember(activeUser, isAdmin, gateRolesRev, userEmail) {
                                isAdmin || appViewModel.canOperateWarehouseGate(activeUser)
                            }
                            val canManage = remember(activeUser, isAdmin, gateRolesRev, userEmail) {
                                isAdmin || appViewModel.canManageGate(activeUser)
                            }

                            GateScreen(
                                onLogout = {
                                    hasExplicitlyLoggedOut = true
                                    appViewModel.logout()
                                },
                                onSwitchToPaczki = {
                                    selectedModule = "PACZKI"
                                    appViewModel.setSavedWorkspaceModule("PACZKI")
                                },
                                activeUser = activeUser,
                                isAdmin = isAdmin,
                                canCreateDelivery = canCreateDelivery,
                                canOperateWarehouse = canOperateWarehouse,
                                canReceive = canOperateWarehouse,
                                canDispatch = canOperateWarehouse,
                                canManage = canManage,
                                users = usersList,
                                roleAssignments = assignments,
                                onAssignRoles = { user, roles -> appViewModel.assignGateRoles(user, roles) },
                                showStandaloneHeader = true,
                                activeUsersCount = activeUsersCount,
                                isNetworkOnline = isNetworkOnline,
                                networkTransportInfo = networkTransportInfo,
                                cloudConnectionStatus = cloudConnectionStatus,
                                onlineUsers = onlineUsersList,
                                zebraIp = zebraConfig.ipAddress,
                                printerStatus = printerStatus,
                                audioEnabled = audioEnabled,
                                onToggleAudio = { appViewModel.toggleAudio() },
                                onPlayTone = { kind -> appViewModel.playGateTone(kind) },
                                onSpeak = { text -> appViewModel.speak(text) },
                                onOpenPrinterConfig = { appViewModel.openPrinterConfigDialog() },
                                onOpenSettings = { showGateSettingsSheet = true },
                                onPrintUnitLabel = { code, unitType, sector, weightKg, note ->
                                    appViewModel.openPrintEditorForGate(code, unitType, sector, weightKg, note)
                                },
                                onPrintDispatchManifest = { dispatch, dispatchUnits ->
                                    appViewModel.openPrintEditorForGateDispatch(dispatch, dispatchUnits)
                                },
                                onCloudAccountConnected = { email ->
                                    val trimmed = email?.trim().orEmpty()
                                    if (trimmed.contains("@")) {
                                        appViewModel.setUserEmail(trimmed)
                                        coroutineScope.launch {
                                            appViewModel.restoreVerifiedGoogleSession(
                                                forceTokenRefresh = false,
                                                autoEnterIfLoggedOut = false
                                            )
                                            appViewModel.ensureCloudOnlineAndRefreshPresence(liveInGate = true)
                                        }
                                    }
                                },
                                onEnsureCloudPresence = {
                                    appViewModel.ensureCloudOnlineAndRefreshPresence(liveInGate = true)
                                },
                                onRealtimeHealthChanged = { isLive, diagnostic ->
                                    appViewModel.notifyGateRealtimeHealth(isLive, diagnostic)
                                },
                                onDetailedRealtimeHealthChanged = { isLive, confirmedCount, expectedCount, hasPendingWrites, diagnostic ->
                                    appViewModel.notifyGateRealtimeHealthDetailed(
                                        isLive = isLive,
                                        confirmedCount = confirmedCount,
                                        expectedCount = expectedCount,
                                        hasPendingWrites = hasPendingWrites,
                                        diagnostic = diagnostic
                                    )
                                }
                            )

                            activePrintDraft?.let { draft ->
                                LabelPrintEditorDialog(
                                    draft = draft,
                                    templates = zebraTemplates,
                                    printerConfig = zebraConfig,
                                    connectionState = printerStatus,
                                    onUpdateDraft = { appViewModel.updatePrintDraft(it) },
                                    onApplyTemplate = { appViewModel.applyTemplateToDraft(it) },
                                    onSaveTemplate = { name -> appViewModel.saveCurrentDraftAsTemplate(name) },
                                    onDeleteTemplate = { id -> appViewModel.deleteLabelTemplate(id) },
                                    onOpenPrinterConfig = { appViewModel.openPrinterConfigDialog() },
                                    onPrint = { appViewModel.printCurrentLabelDraft() },
                                    onDismiss = { appViewModel.closePrintEditor() }
                                )
                            }

                            if (showPrinterConfigDialog) {
                                ZebraPrinterConfigDialog(
                                    config = zebraConfig,
                                    connectionState = printerStatus,
                                    onDismiss = { appViewModel.closePrinterConfigDialog() },
                                    onSaveConfig = { appViewModel.saveZebraConfig(it) },
                                    onAddProfile = { name, ip, port -> appViewModel.addZebraProfile(name, ip, port) },
                                    onSelectProfile = { appViewModel.selectZebraProfile(it) },
                                    onDeleteProfile = { appViewModel.deleteZebraProfile(it) },
                                    onTestConnection = { ip, port -> appViewModel.testZebraConnection(ip, port) },
                                    onPrintTestLabel = { cfg -> appViewModel.printTestZebraLabel(cfg) }
                                )
                            }

                            if (showGateSettingsSheet) {
                                com.example.ui.components.SettingsSheet(
                                    viewModel = appViewModel,
                                    onDismiss = { showGateSettingsSheet = false }
                                )
                            }
                        } else {
                            MainScreen(
                                viewModel = appViewModel,
                                onLogout = {
                                    hasExplicitlyLoggedOut = true
                                    appViewModel.logout()
                                },
                                onSwitchToGlobal = {
                                    selectedModule = "GATE"
                                    appViewModel.setSavedWorkspaceModule("GATE")
                                }
                            )
                        }
                    } else {
                        LoginScreen(
                            viewModel = appViewModel,
                            selectedModule = selectedModule,
                            onModuleSelected = {
                                selectedModule = it
                                appViewModel.setSavedWorkspaceModule(it)
                            }
                        )
                    }
                    }
                }
            }
        }
    }
}
