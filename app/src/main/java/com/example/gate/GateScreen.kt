package com.example.gate

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoveToInbox
import androidx.compose.material.icons.outlined.Outbox
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.data.FirestoreDatabaseProvider
import com.example.data.NetworkTransportInfo
import com.example.data.SnapshotHealthState
import com.example.data.SnapshotStreamHealth
import com.example.ui.attemptSilentGoogleSignIn
import com.example.ui.components.DetailedNetworkAndSnapshotCard
import com.example.ui.components.GateCollectionsSnapshotBreakdown
import com.example.ui.components.HudReticleCornerOverlay
import com.example.ui.components.MultiUserPresenceListCard
import com.example.ui.components.SharedWarehouseTopBar
import com.example.ui.components.TopBarCloudState
import com.example.ui.components.opticalSweepSheen
import com.example.ui.components.pulseLoading
import com.example.ui.components.shimmerLoading
import com.example.ui.components.tactilePressScale
import com.example.ui.components.uhdAmbientBackdrop
import com.example.ui.components.uhdGlassSurface
import com.example.ui.performBrowserGoogleSignIn
import com.example.ui.performGoogleSignIn
import com.example.ui.performGoogleSignOut
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class GateUiSnapshot(
    val deliveries: List<GateDelivery>,
    val selectedDelivery: GateDelivery?,
    val dispatches: List<GateDispatch>,
    val transports: List<GateTransportVisit>,
    val activeDispatchId: String?,
    val units: List<GateUnit>,
    val allUnits: List<GateUnit>,
    val photos: List<GatePhoto>,
    val photosByDelivery: Map<String, List<GatePhoto>>,
    val availableStagingUnits: List<GateUnit>,
    val activeDispatchUnits: List<GateDispatchUnitItem>,
    val reopenHistory: List<GateDispatchReopenEvent>,
    val allReopenHistory: List<GateDispatchReopenEvent>,
    val auditEvents: List<GateAuditEvent>,
    val stats: GateStats,
    val kpiMetrics: GateKpiMetrics,
    val registryUnits: List<GateUnit>
)

private enum class GateScannerTarget {
    RECEIVE_UNIT,
    DISPATCH_CREATE,
    DISPATCH_LOAD,
    REGISTRY_SEARCH
}

private enum class GateCameraAction {
    NONE,
    BARCODE_SCANNER,
    TAKE_PHOTO
}

@Composable
fun GateScreen(
    onLogout: () -> Unit = {},
    onSwitchToPaczki: () -> Unit = {},
    activeUser: String = "Użytkownik",
    isAdmin: Boolean = false,
    canReceive: Boolean = false,
    canDispatch: Boolean = false,
    canManage: Boolean = false,
    canCreateDelivery: Boolean = isAdmin || canManage,
    canOperateWarehouse: Boolean = isAdmin || canReceive || canDispatch || canManage,
    users: List<String> = emptyList(),
    roleAssignments: Map<String, Set<String>> = emptyMap(),
    onAssignRoles: (String, Set<String>) -> Boolean = { _, _ -> false },
    showStandaloneHeader: Boolean = true,
    activeUsersCount: Int = 0,
    isNetworkOnline: Boolean = true,
    networkTransportInfo: NetworkTransportInfo = NetworkTransportInfo(
        isOnline = isNetworkOnline,
        hasInternetCapability = isNetworkOnline,
        isValidated = isNetworkOnline
    ),
    cloudConnectionStatus: String = "OFFLINE",
    onlineUsers: List<com.example.data.ActiveUserPresence> = emptyList(),
    zebraIp: String = "",
    printerStatus: com.example.data.PrinterConnectionState = com.example.data.PrinterConnectionState(),
    audioEnabled: Boolean = true,
    onToggleAudio: (() -> Unit)? = null,
    onPlayTone: ((String) -> Unit)? = null,
    onSpeak: ((String) -> Unit)? = null,
    onOpenPrinterConfig: () -> Unit = {},
    onOpenSettings: (() -> Unit)? = null,
    onPrintUnitLabel: (code: String, unitType: String, sector: String, weightKg: Double?, note: String) -> Unit = { _, _, _, _, _ -> },
    onPrintDispatchManifest: (dispatch: GateDispatch, units: List<GateDispatchUnitItem>) -> Unit = { _, _ -> },
    onCloudAccountConnected: (String?) -> Unit = {},
    onEnsureCloudPresence: () -> Unit = {},
    onRealtimeHealthChanged: (Boolean, String?) -> Unit = { _, _ -> },
    onDetailedRealtimeHealthChanged: ((Boolean, Int, Int, Boolean, String?) -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val store = remember(context) { GateStore(context) }
    val syncRepo = remember(context) { GateCloudSyncRepository(context) }
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(GateTab.DASHBOARD) }
    var deliveryModeFilter by remember { mutableStateOf(GateDeliveryModeFilter.ALL) }
    var deliveryWorkSegment by remember { mutableStateOf(GateWorkSegment.PENDING) }
    var showDeliveryDossierModal by remember { mutableStateOf(false) }
    var openCreateDeliveryFromDashboard by remember { mutableStateOf(false) }
    var dossierInitialTab by remember { mutableStateOf(GateDossierSubTab.INFO) }
    var dossierOpenAddUnit by remember { mutableStateOf(false) }
    var dispatchWorkSegment by remember { mutableStateOf(GateWorkSegment.PENDING) }
    var showDispatchLoadingModal by remember { mutableStateOf(false) }
    var transportWorkSegment by remember { mutableStateOf(GateWorkSegment.PENDING) }
    var focusedTransportId by remember { mutableStateOf<String?>(null) }
    var prefillTransportCheckIn by remember { mutableStateOf<GateTransportPrefill?>(null) }
    var prefillDispatchCreate by remember { mutableStateOf<GateDispatchPrefill?>(null) }
    var registryViewMode by remember { mutableStateOf(GateRegistryViewMode.STOCK_TABLE) }

    var deliveries by remember { mutableStateOf(emptyList<GateDelivery>()) }
    var selectedDelivery by remember { mutableStateOf<GateDelivery?>(null) }
    var units by remember { mutableStateOf(emptyList<GateUnit>()) }
    var allUnits by remember { mutableStateOf(emptyList<GateUnit>()) }
    var photos by remember { mutableStateOf(emptyList<GatePhoto>()) }
    var photosByDelivery by remember { mutableStateOf<Map<String, List<GatePhoto>>>(emptyMap()) }
    var dispatches by remember { mutableStateOf(emptyList<GateDispatch>()) }
    var transports by remember { mutableStateOf(emptyList<GateTransportVisit>()) }
    var availableStagingUnits by remember { mutableStateOf(emptyList<GateUnit>()) }
    var activeDispatchId by remember { mutableStateOf<String?>(null) }
    var activeDispatchUnits by remember { mutableStateOf(emptyList<GateDispatchUnitItem>()) }
    var reopenHistory by remember { mutableStateOf(emptyList<GateDispatchReopenEvent>()) }
    var allReopenHistory by remember { mutableStateOf(emptyList<GateDispatchReopenEvent>()) }
    var auditEvents by remember { mutableStateOf(emptyList<GateAuditEvent>()) }
    var stats by remember { mutableStateOf(GateStats()) }
    var kpiMetrics by remember { mutableStateOf(GateKpiMetrics()) }

    val signedInCloudAccount by syncRepo.authStateFlow().collectAsStateWithLifecycle(initialValue = syncRepo.currentSignedInEmail())
    var isSyncingCloud by remember { mutableStateOf(false) }
    var isConnectingCloud by remember { mutableStateOf(false) }
    var isRealtimeConnected by remember { mutableStateOf(false) }
    var gateConfirmedSourcesCount by remember { mutableIntStateOf(0) }
    var gateExpectedSourcesCount by remember { mutableIntStateOf(8) }
    var gateHasPendingWrites by remember { mutableStateOf(false) }
    var gateSourceStates by remember { mutableStateOf<Map<String, SnapshotHealthState>>(emptyMap()) }
    var hasPermissionError by remember { mutableStateOf(false) }
    var requiresGoogleConnectForSync by remember { mutableStateOf(false) }
    var syncReconnectNonce by remember { mutableIntStateOf(0) }
    var lastRealtimeEventAt by remember { mutableStateOf<Long?>(null) }
    var lastCloudSyncAt by remember { mutableStateOf<Long?>(null) }
    var lastCloudSyncError by remember { mutableStateOf<String?>(null) }
    var showGateOnlineUsersDialog by remember { mutableStateOf(false) }

    var registryQuery by remember { mutableStateOf("") }
    var registryFilter by remember { mutableStateOf(GateUnitFilter.ALL) }
    var registryUnits by remember { mutableStateOf(emptyList<GateUnit>()) }

    var message by remember {
        mutableStateOf(
            if (syncRepo.hasAuthenticatedSession()) "KapiKluska Global ONLINE — łączenie synchronizacji w czasie rzeczywistym..."
            else "KapiKluska Global gotowy — oczekiwanie na sesję Firebase."
        )
    }
    var isErrorMessage by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var statusPulseSeq by remember { mutableIntStateOf(0) }
    var showTransientSubmoduleStatus by remember { mutableStateOf(false) }

    LaunchedEffect(statusPulseSeq) {
        if (statusPulseSeq > 0) {
            showTransientSubmoduleStatus = true
            kotlinx.coroutines.delay(3800L)
            showTransientSubmoduleStatus = false
        }
    }

    // Camera scanner, categorized photo capture, quarantine block & trace dialogs
    var scannerTarget by remember { mutableStateOf<GateScannerTarget?>(null) }
    var scannerFeedback by remember { mutableStateOf<GateScannerFeedback?>(null) }
    var lastDispatchScanOutcome by remember { mutableStateOf<GateDispatchScanOutcome?>(null) }
    var scannedReceiveCode by remember { mutableStateOf("") }
    var scannedDispatchCreateCode by remember { mutableStateOf("") }
    var scannedDispatchLoadCode by remember { mutableStateOf("") }
    var previewPhoto by remember { mutableStateOf<GatePhoto?>(null) }
    var inspectedTrace by remember { mutableStateOf<GateUnitTrace?>(null) }
    var blockDialogUnit by remember { mutableStateOf<GateUnit?>(null) }

    var pendingPhotoCategory by remember { mutableStateOf(GatePhotoCategory.OTHER) }
    var photoTargetDelivery by remember { mutableStateOf<GateDelivery?>(null) }
    var photoSourceDialogCategory by remember { mutableStateOf<GatePhotoCategory?>(null) }

    // KapiKluska Global CFS Operational Dialogs
    var editDossierDelivery by remember { mutableStateOf<GateDelivery?>(null) }
    var adminReportDelivery by remember { mutableStateOf<GateDelivery?>(null) }
    var cirDialogDelivery by remember { mutableStateOf<GateDelivery?>(null) }
    var adrDialogDelivery by remember { mutableStateOf<GateDelivery?>(null) }
    var relocateDialogDelivery by remember { mutableStateOf<GateDelivery?>(null) }
    var sealDialogUnit by remember { mutableStateOf<GateUnit?>(null) }

    var pendingCameraAction by remember { mutableStateOf(GateCameraAction.NONE) }
    var pendingCameraTarget by remember { mutableStateOf<GateScannerTarget?>(null) }
    var pendingCameraPhotoFile by remember { mutableStateOf<File?>(null) }
    var pendingCameraPhotoUri by remember { mutableStateOf<Uri?>(null) }

    val canCreateDeliveryEffective = isAdmin || canCreateDelivery || canManage
    val canOperateWarehouseEffective = isAdmin || canOperateWarehouse || canReceive || canDispatch || canManage
    val canEditDossierEffective = canCreateDeliveryEffective || canOperateWarehouseEffective
    val canModifyBlock = canOperateWarehouseEffective
    val canDeleteGateEntities = isAdmin || canManage

    fun postStatus(text: String, isError: Boolean = false) {
        message = text
        isErrorMessage = isError
        statusPulseSeq++
    }

    fun emitAudioFeedback(toneKind: String?, speech: String? = null) {
        when (toneKind?.uppercase(java.util.Locale.US)) {
            "ERROR", "DUPLICATE" -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            "COMPLETE" -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            "SUCCESS", "STEP" -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        if (!toneKind.isNullOrBlank()) onPlayTone?.invoke(toneKind)
        if (!audioEnabled) return
        if (!speech.isNullOrBlank()) onSpeak?.invoke(speech)
    }

    fun speakDispatchOutcome(outcome: GateDispatchScanOutcome) {
        when (outcome.verdict) {
            GateDispatchScanVerdict.LOADED_OK -> {
                val isAllLoaded = outcome.totalCount > 0 && outcome.loadedCount >= outcome.totalCount
                val toneKind = if (isAllLoaded) "COMPLETE" else "SUCCESS"
                val ttsMsg = if (isAllLoaded) {
                    "Załadowano komplet, ${outcome.loadedCount} z ${outcome.totalCount} sztuk. Gotowe do zamknięcia."
                } else {
                    "Załadowano ${outcome.loadedCount} z ${outcome.totalCount}."
                }
                emitAudioFeedback(toneKind, ttsMsg)
            }
            GateDispatchScanVerdict.DUPLICATE_LOADED -> {
                emitAudioFeedback("DUPLICATE", "Duplikat. Kod już załadowany.")
            }
            GateDispatchScanVerdict.WRONG_DISPATCH -> {
                val otherRef = outcome.conflictingDispatchRef ?: "innego wydania"
                emitAudioFeedback("ERROR", "Uwaga! Błędny załadunek. Kod należy do wydania $otherRef.")
            }
            GateDispatchScanVerdict.UNASSIGNED_IN_STAGING -> {
                emitAudioFeedback("DUPLICATE", "Kod nieprzypisany do tego załadunku. Pozostaje w strefie.")
            }
            GateDispatchScanVerdict.BLOCKED -> {
                emitAudioFeedback("ERROR", "Uwaga! Jednostka zablokowana.")
            }
            GateDispatchScanVerdict.UNKNOWN_CODE -> {
                emitAudioFeedback("ERROR", "Nieznany kod E-Bramy.")
            }
        }
    }

    var refreshJob by remember { mutableStateOf<Job?>(null) }

    fun refresh(overrideActiveDispatchId: String? = activeDispatchId) {
        refreshJob?.cancel()
        val stateEnum = when (registryFilter) {
            GateUnitFilter.ALL -> null
            GateUnitFilter.IN_STAGING -> GateUnitState.IN_STAGING
            GateUnitFilter.ASSIGNED_TO_LOAD -> GateUnitState.ASSIGNED_TO_LOAD
            GateUnitFilter.LOADED -> GateUnitState.LOADED
            GateUnitFilter.BLOCKED -> GateUnitState.BLOCKED
        }
        val prevSelectedId = selectedDelivery?.id
        val querySnapshot = registryQuery
        refreshJob = scope.launch {
            val snap = withContext(Dispatchers.IO) {
                val loadedDeliveries = store.listDeliveries()
                val loadedDispatches = store.listDispatches()
                val currentDelivery = prevSelectedId?.let { oldId -> loadedDeliveries.firstOrNull { it.id == oldId } }
                val effectiveActiveDispatchId = overrideActiveDispatchId?.takeIf { id ->
                    loadedDispatches.any { it.id == id && it.completedAt == null }
                } ?: loadedDispatches.firstOrNull { it.completedAt == null }?.id

                GateUiSnapshot(
                    deliveries = loadedDeliveries,
                    selectedDelivery = currentDelivery,
                    dispatches = loadedDispatches,
                    transports = store.listTransports(),
                    activeDispatchId = effectiveActiveDispatchId,
                    units = if (currentDelivery == null) emptyList() else store.listUnits(currentDelivery.id),
                    allUnits = store.listAllUnits(1500),
                    photos = if (currentDelivery == null) emptyList() else store.listDeliveryPhotos(currentDelivery.id),
                    photosByDelivery = store.listPhotosByDeliveryMap(),
                    availableStagingUnits = store.listAvailableStagingUnits(),
                    activeDispatchUnits = if (effectiveActiveDispatchId == null) emptyList() else store.listDispatchUnits(effectiveActiveDispatchId),
                    reopenHistory = if (effectiveActiveDispatchId == null) emptyList() else store.listDispatchReopenHistory(effectiveActiveDispatchId),
                    allReopenHistory = store.listRecentDispatchReopenHistory(),
                    auditEvents = store.listAudit(),
                    stats = store.getStats(),
                    kpiMetrics = store.getKpiMetrics(),
                    registryUnits = store.searchUnits(querySnapshot, stateEnum)
                )
            }

            deliveries = snap.deliveries
            selectedDelivery = snap.selectedDelivery
            dispatches = snap.dispatches
            transports = snap.transports
            activeDispatchId = snap.activeDispatchId
            units = snap.units
            allUnits = snap.allUnits
            photos = snap.photos
            photosByDelivery = snap.photosByDelivery
            availableStagingUnits = snap.availableStagingUnits
            activeDispatchUnits = snap.activeDispatchUnits
            reopenHistory = snap.reopenHistory
            allReopenHistory = snap.allReopenHistory
            auditEvents = snap.auditEvents
            stats = snap.stats
            kpiMetrics = snap.kpiMetrics
            registryUnits = snap.registryUnits
        }
    }

    fun selectAndFocusDelivery(
        delivery: GateDelivery,
        initialTab: GateDossierSubTab = GateDossierSubTab.INFO,
        openAddUnit: Boolean = false
    ) {
        selectedDelivery = delivery
        deliveryWorkSegment = deliveryWorkSegment(delivery)
        dossierInitialTab = initialTab
        dossierOpenAddUnit = openAddUnit
        showDeliveryDossierModal = true
        selectedTab = GateTab.DELIVERIES
        scope.launch {
            val (loadedUnits, loadedPhotos) = withContext(Dispatchers.IO) {
                store.listUnits(delivery.id) to store.listDeliveryPhotos(delivery.id)
            }
            units = loadedUnits
            photos = loadedPhotos
        }
    }

    fun openDispatchModal(dispatch: GateDispatch) {
        activeDispatchId = dispatch.id
        dispatchWorkSegment = dispatchWorkSegment(dispatch)
        showDispatchLoadingModal = true
        lastDispatchScanOutcome = null
        selectedTab = GateTab.DISPATCHES
        scope.launch {
            activeDispatchUnits = withContext(Dispatchers.IO) { store.listDispatchUnits(dispatch.id) }
        }
    }

    fun openPhotoForDelivery(delivery: GateDelivery, category: GatePhotoCategory) {
        val deliveryPhotos = photosByDelivery[delivery.id]
            ?: if (selectedDelivery?.id == delivery.id) photos else emptyList()
        if (delivery.closedAt != null || !canOperateWarehouseEffective) {
            val existingPhoto = deliveryPhotos.firstOrNull { it.category == category }
            if (existingPhoto != null) previewPhoto = existingPhoto
            else postStatus("Przesyłka jest zamknięta lub brak uprawnień MAGAZYN do dodawania zdjęć.", isError = true)
        } else if (delivery.arrivedAt == null) {
            postStatus("Najpierw potwierdź podstawienie auta na rampę, aby dodać zdjęcie (${category.label}).", isError = true)
        } else {
            selectedDelivery = delivery
            photoTargetDelivery = delivery
            photoSourceDialogCategory = category
            scope.launch {
                val (loadedUnits, loadedPhotos) = withContext(Dispatchers.IO) {
                    store.listUnits(delivery.id) to store.listDeliveryPhotos(delivery.id)
                }
                units = loadedUnits
                photos = loadedPhotos
            }
        }
    }

    fun syncCloudNow(silentIfNotSignedIn: Boolean = false) {
        if (isSyncingCloud) return
        if (!syncRepo.hasAuthenticatedSession()) {
            if (!silentIfNotSignedIn) {
                postStatus("Brak sesji Firebase — włącz połączenie z chmurą, aby synchronizować KapiKluska Global.", isError = true)
            }
            return
        }
        scope.launch {
            isSyncingCloud = true
            lastCloudSyncError = null
            val res = if (silentIfNotSignedIn && isRealtimeConnected) {
                syncRepo.flushOutboxAndPhotos(store)
            } else {
                syncRepo.refreshSessionAndSync(store)
            }
            isSyncingCloud = false
            when (res) {
                is GateResult.Success -> {
                    lastCloudSyncAt = System.currentTimeMillis()
                    lastCloudSyncError = null
                    hasPermissionError = false
                    requiresGoogleConnectForSync = false
                    onEnsureCloudPresence()
                    if (!silentIfNotSignedIn) {
                        postStatus(res.value)
                        emitAudioFeedback("SYNC", "Synchronizacja chmury KapiKluska Global zakończona.")
                    }
                    refresh()
                }
                is GateResult.Error -> {
                    lastCloudSyncError = res.message
                    val permDenied = res.message.contains("Brak uprawnień", ignoreCase = true)
                    hasPermissionError = permDenied
                    requiresGoogleConnectForSync = permDenied && syncRepo.isAnonymousSession()
                    if (!silentIfNotSignedIn) {
                        postStatus(res.message, isError = true)
                        emitAudioFeedback("ERROR", res.message)
                    }
                    refresh()
                }
            }
        }
    }

    fun confirmSuggestedPackageLinks(
        visit: GateTransportVisit,
        del: GateDelivery?,
        disp: GateDispatch?
    ) {
        val targetDeliveryId = del?.id ?: visit.deliveryId
        val targetDispatchId = disp?.id ?: visit.dispatchId
        busy = true
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                store.linkTransportEntities(
                    transportId = visit.id,
                    deliveryId = targetDeliveryId,
                    dispatchId = targetDispatchId,
                    operatorName = activeUser
                )
            }
            busy = false
            when (res) {
                is GateResult.Success -> {
                    postStatus("Połączono pakiet logistyczny dla ${res.value.licensePlate}.")
                    emitAudioFeedback("SUCCESS", "Połączono pakiet logistyczny.")
                    refresh()
                    syncCloudNow(silentIfNotSignedIn = true)
                }
                is GateResult.Error -> {
                    postStatus(res.message, isError = true)
                    emitAudioFeedback("ERROR", res.message)
                }
            }
        }
    }

    fun triggerGoogleCloudConnect() {
        if (isConnectingCloud) return
        isConnectingCloud = true
        scope.launch {
            performGoogleSignIn(
                context = context,
                onSuccess = { _, email ->
                    isConnectingCloud = false
                    if (!email.isNullOrBlank()) onCloudAccountConnected(email)
                    postStatus("Połączono konto Google LIVE: ${email ?: "aktywne"}")
                    emitAudioFeedback("SYNC", "Połączono z chmurą na żywo.")
                },
                onError = { err ->
                    isConnectingCloud = false
                    postStatus(err, isError = true)
                    emitAudioFeedback("ERROR", err)
                }
            )
        }
    }

    fun triggerBrowserGoogleCloudConnect() {
        if (isConnectingCloud) return
        isConnectingCloud = true
        scope.launch {
            performBrowserGoogleSignIn(
                context = context,
                onSuccess = { _, email ->
                    isConnectingCloud = false
                    if (!email.isNullOrBlank()) onCloudAccountConnected(email)
                    postStatus("Połączono konto Google (przeglądarka): ${email ?: "aktywne"}")
                    emitAudioFeedback("SYNC", "Połączono z chmurą przez przeglądarkę.")
                },
                onError = { err ->
                    isConnectingCloud = false
                    postStatus(err, isError = true)
                    emitAudioFeedback("ERROR", err)
                }
            )
        }
    }

    LaunchedEffect(Unit) {
        refresh()
        if (com.example.data.DeviceAuthManager.isDeviceSessionActive()) {
            onEnsureCloudPresence()
            syncCloudNow(silentIfNotSignedIn = true)
        }
    }

    LaunchedEffect(isRealtimeConnected, isNetworkOnline, signedInCloudAccount) {
        if (isNetworkOnline && !signedInCloudAccount.isNullOrBlank() && isRealtimeConnected) {
            onEnsureCloudPresence()
        }
    }

    LaunchedEffect(
        isRealtimeConnected,
        gateConfirmedSourcesCount,
        gateExpectedSourcesCount,
        gateHasPendingWrites,
        lastCloudSyncError
    ) {
        onRealtimeHealthChanged(isRealtimeConnected, lastCloudSyncError)
        onDetailedRealtimeHealthChanged?.invoke(
            isRealtimeConnected,
            gateConfirmedSourcesCount,
            gateExpectedSourcesCount,
            gateHasPendingWrites,
            lastCloudSyncError
        )
    }

    DisposableEffect(context, signedInCloudAccount) {
        val connectivityManager = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            private var lastValidatedOnline = com.example.data.readNetworkTransportInfo(connectivityManager).isOnline
            private fun handleNetworkOnlineTransition(nowValidated: Boolean) {
                if (nowValidated && !lastValidatedOnline && !signedInCloudAccount.isNullOrBlank()) {
                    syncReconnectNonce++
                    syncCloudNow(silentIfNotSignedIn = true)
                }
                if (!nowValidated && lastValidatedOnline) {
                    isRealtimeConnected = false
                    gateConfirmedSourcesCount = 0
                    gateHasPendingWrites = false
                    gateSourceStates = gateSourceStates.mapValues { SnapshotHealthState.OFFLINE }
                }
                lastValidatedOnline = nowValidated
            }
            override fun onAvailable(network: android.net.Network) {
                val nowOnline = com.example.data.readNetworkTransportInfo(connectivityManager).isOnline
                handleNetworkOnlineTransition(nowOnline)
            }
            override fun onCapabilitiesChanged(
                network: android.net.Network,
                capabilities: android.net.NetworkCapabilities
            ) {
                val nowOnline = capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                handleNetworkOnlineTransition(nowOnline)
            }
            override fun onLost(network: android.net.Network) {
                val stillOnline = com.example.data.readNetworkTransportInfo(connectivityManager).isOnline
                handleNetworkOnlineTransition(stillOnline)
            }
        }
        try {
            connectivityManager?.registerDefaultNetworkCallback(callback)
        } catch (e: Exception) {
            android.util.Log.w("GateScreen", "Failed to register network callback", e)
        }
        onDispose {
            try {
                connectivityManager?.unregisterNetworkCallback(callback)
            } catch (_: Exception) {}
        }
    }

    var wasHostNetworkOnline by remember { mutableStateOf(isNetworkOnline) }
    LaunchedEffect(isNetworkOnline, signedInCloudAccount) {
        if (!wasHostNetworkOnline && isNetworkOnline && !signedInCloudAccount.isNullOrBlank()) {
            syncReconnectNonce++
            syncCloudNow(silentIfNotSignedIn = true)
        }
        wasHostNetworkOnline = isNetworkOnline
    }

    LaunchedEffect(signedInCloudAccount, syncReconnectNonce) {
        if (signedInCloudAccount.isNullOrBlank()) {
            isRealtimeConnected = false
            gateConfirmedSourcesCount = 0
            gateHasPendingWrites = false
            gateSourceStates = emptyMap()
            hasPermissionError = false
            requiresGoogleConnectForSync = false
            lastRealtimeEventAt = null
            return@LaunchedEffect
        }
        syncRepo.currentGoogleEmail()?.let { verifiedEmail ->
            onCloudAccountConnected(verifiedEmail)
        }

        // 1. Push any queued local outbox operations and photos before listening;
        //    realtime snapshot listeners immediately deliver the initial cloud state without duplicate .get() reads.
        isSyncingCloud = true
        val outboxFlush = syncRepo.flushOutboxAndPhotos(store)
        isSyncingCloud = false
        when (outboxFlush) {
            is GateResult.Success -> {
                lastCloudSyncAt = System.currentTimeMillis()
                lastCloudSyncError = null
                hasPermissionError = false
                requiresGoogleConnectForSync = false
            }
            is GateResult.Error -> {
                lastCloudSyncError = outboxFlush.message
                val permDenied = outboxFlush.message.contains("Brak uprawnień", ignoreCase = true)
                hasPermissionError = permDenied
                requiresGoogleConnectForSync = permDenied && syncRepo.isAnonymousSession()
                postStatus(outboxFlush.message, isError = true)
            }
        }

        // 2. Attach bounded real-time Firestore snapshot listeners with automatic token refresh & backoff recovery
        var announcedLive = false
        syncRepo.observeRealtimeUpdates(store).collect { update ->
            isRealtimeConnected = update.isConnected
            gateConfirmedSourcesCount = update.confirmedSourcesCount
            gateExpectedSourcesCount = update.expectedSourcesCount
            gateHasPendingWrites = update.hasPendingWrites
            if (update.sourceStates.isNotEmpty()) {
                gateSourceStates = update.sourceStates
            }
            if (update.isConnected) {
                lastRealtimeEventAt = update.timestamp
                lastCloudSyncAt = update.timestamp
                lastCloudSyncError = null
                hasPermissionError = false
                requiresGoogleConnectForSync = false
                if (!announcedLive || isErrorMessage) {
                    announcedLive = true
                    postStatus("KapiKluska Global ONLINE • Synchronizacja LIVE (${update.confirmedSourcesCount}/${update.expectedSourcesCount}) aktywna.")
                }
            } else if (!update.errorMessage.isNullOrBlank()) {
                lastCloudSyncError = update.errorMessage
                hasPermissionError = update.isPermissionDenied
                requiresGoogleConnectForSync = update.requiresGoogleSignIn
                postStatus(update.errorMessage, isError = update.source != "reconnect")
            }
            if (update.dataChanged) {
                refresh()
            }
        }
    }

    LaunchedEffect(registryQuery, registryFilter) {
        val stateEnum = when (registryFilter) {
            GateUnitFilter.ALL -> null
            GateUnitFilter.IN_STAGING -> GateUnitState.IN_STAGING
            GateUnitFilter.ASSIGNED_TO_LOAD -> GateUnitState.ASSIGNED_TO_LOAD
            GateUnitFilter.LOADED -> GateUnitState.LOADED
            GateUnitFilter.BLOCKED -> GateUnitState.BLOCKED
        }
        registryUnits = withContext(Dispatchers.IO) { store.searchUnits(registryQuery, stateEnum) }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        val deliveryId = photoTargetDelivery?.id ?: selectedDelivery?.id
        photoTargetDelivery = null
        val chosenCat = pendingPhotoCategory
        if (uri != null && deliveryId != null) {
            scope.launch {
                busy = true
                val result = withContext(Dispatchers.IO) {
                    val relativePath = copyGatePhotoToPrivateStorage(context, uri)
                    if (relativePath == null) GateResult.Error("Nie udało się zapisać skompresowanego zdjęcia.")
                    else store.addDeliveryPhoto(deliveryId, relativePath, chosenCat.label, activeUser, chosenCat)
                }
                busy = false
                when (result) {
                    is GateResult.Success -> {
                        postStatus("Dodano dokumentację (${chosenCat.label}).")
                        refresh()
                        syncCloudNow(silentIfNotSignedIn = true)
                    }
                    is GateResult.Error -> {
                        postStatus(result.message, isError = true)
                        refresh()
                    }
                }
            }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val deliveryId = photoTargetDelivery?.id ?: selectedDelivery?.id
        photoTargetDelivery = null
        val chosenCat = pendingPhotoCategory
        val capturedUri = pendingCameraPhotoUri
        val tempFile = pendingCameraPhotoFile
        pendingCameraPhotoUri = null
        pendingCameraPhotoFile = null
        if (saved && deliveryId != null && capturedUri != null) {
            scope.launch {
                busy = true
                val result = withContext(Dispatchers.IO) {
                    val relativePath = copyGatePhotoToPrivateStorage(context, capturedUri)
                    runCatching { tempFile?.delete() }
                    if (relativePath == null) GateResult.Error("Nie udało się zapisać zdjęcia z aparatu.")
                    else store.addDeliveryPhoto(deliveryId, relativePath, chosenCat.label, activeUser, chosenCat)
                }
                busy = false
                when (result) {
                    is GateResult.Success -> {
                        postStatus("Zapisano zdjęcie (${chosenCat.label}).")
                        refresh()
                        syncCloudNow(silentIfNotSignedIn = true)
                    }
                    is GateResult.Error -> {
                        postStatus(result.message, isError = true)
                        refresh()
                    }
                }
            }
        } else {
            runCatching { tempFile?.delete() }
        }
    }

    fun launchCameraPhotoInternal() {
        val pair = createGateCameraTempUri(context)
        if (pair == null) {
            postStatus("Nie udało się przygotować pliku zdjęcia.", isError = true)
            return
        }
        pendingCameraPhotoUri = pair.first
        pendingCameraPhotoFile = pair.second
        takePictureLauncher.launch(pair.first)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pendingCameraAction
        val target = pendingCameraTarget
        pendingCameraAction = GateCameraAction.NONE
        pendingCameraTarget = null
        if (!granted) {
            if (action == GateCameraAction.TAKE_PHOTO) {
                photoTargetDelivery = null
            }
            postStatus("Brak uprawnienia do aparatu — użyj wpisu ręcznego lub galerii.", isError = true)
            return@rememberLauncherForActivityResult
        }
        when (action) {
            GateCameraAction.BARCODE_SCANNER -> {
                scannerFeedback = null
                scannerTarget = target
            }
            GateCameraAction.TAKE_PHOTO -> launchCameraPhotoInternal()
            GateCameraAction.NONE -> Unit
        }
    }

    fun requestCameraBarcodeScanner(target: GateScannerTarget) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            scannerFeedback = null
            scannerTarget = target
        } else {
            pendingCameraAction = GateCameraAction.BARCODE_SCANNER
            pendingCameraTarget = target
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun requestCameraPhotoCapture(category: GatePhotoCategory = pendingPhotoCategory) {
        pendingPhotoCategory = category
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCameraPhotoInternal()
        } else {
            pendingCameraAction = GateCameraAction.TAKE_PHOTO
            pendingCameraTarget = null
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun openUnitTrace(unit: GateUnit) {
        scope.launch {
            inspectedTrace = withContext(Dispatchers.IO) { store.getUnitTrace(unit.id) }
        }
    }

    fun handleUnblockUnit(unit: GateUnit) {
        busy = true
        scope.launch {
            val res = withContext(Dispatchers.IO) { store.unblockUnit(unit.id, "Odblokowano w KapiKluska Global", activeUser) }
            busy = false
            when (res) {
                is GateResult.Success -> {
                    postStatus("Odblokowano jednostkę ${res.value.externalCode} do strefy.")
                    emitAudioFeedback("SUCCESS", "Odblokowano jednostkę ${res.value.externalCode}.")
                    inspectedTrace = inspectedTrace?.takeIf { it.unit.id == unit.id }?.let {
                        withContext(Dispatchers.IO) { store.getUnitTrace(unit.id) }
                    }
                    refresh()
                    syncCloudNow(silentIfNotSignedIn = true)
                }
                is GateResult.Error -> {
                    postStatus(res.message, isError = true)
                    emitAudioFeedback("ERROR", res.message)
                }
            }
        }
    }

    fun handleDeleteUnit(unitId: String, allowForce: Boolean) {
        busy = true
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                store.deleteUnit(unitId, allowForce = allowForce, operatorName = activeUser)
            }
            busy = false
            when (res) {
                is GateResult.Success -> {
                    val code = res.value.externalCode
                    postStatus("Usunięto jednostkę $code z bazy GATE.")
                    emitAudioFeedback("SUCCESS", "Usunięto jednostkę $code.")
                    if (inspectedTrace?.unit?.id == unitId) inspectedTrace = null
                    if (sealDialogUnit?.id == unitId) sealDialogUnit = null
                    if (blockDialogUnit?.id == unitId) blockDialogUnit = null
                    refresh()
                    syncCloudNow(silentIfNotSignedIn = true)
                }
                is GateResult.Error -> {
                    postStatus(res.message, isError = true)
                    emitAudioFeedback("ERROR", res.message)
                }
            }
        }
    }

    fun triggerWipeAllGateData() {
        busy = true
        isSyncingCloud = true
        scope.launch {
            val res = syncRepo.wipeAllRemoteAndLocalGateData(store)
            busy = false
            isSyncingCloud = false
            when (res) {
                is GateResult.Success -> {
                    val (summary, isRemoteWiped) = res.value
                    selectedDelivery = null
                    showDeliveryDossierModal = false
                    units = emptyList()
                    photos = emptyList()
                    activeDispatchId = null
                    showDispatchLoadingModal = false
                    activeDispatchUnits = emptyList()
                    reopenHistory = emptyList()
                    inspectedTrace = null
                    lastDispatchScanOutcome = null
                    previewPhoto = null
                    blockDialogUnit = null
                    editDossierDelivery = null
                    adminReportDelivery = null
                    cirDialogDelivery = null
                    adrDialogDelivery = null
                    relocateDialogDelivery = null
                    sealDialogUnit = null

                    refresh(overrideActiveDispatchId = null)
                    val note = if (isRemoteWiped) {
                        "Wyczyszczono całą bazę GATE (chmura + lokalna SQLite: ${summary.deliveriesCount} dostaw, ${summary.unitsCount} jednostek, ${summary.dispatchesCount} wydań)."
                    } else {
                        "Wyczyszczono lokalną bazę GATE i zakolejkowano usunięcie w chmurze (${summary.deliveriesCount} dostaw, ${summary.unitsCount} jednostek)."
                    }
                    postStatus(note)
                    emitAudioFeedback("COMPLETE", "Wyczyszczono całą bazę GATE.")
                }
                is GateResult.Error -> {
                    postStatus(res.message, isError = true)
                    emitAudioFeedback("ERROR", res.message)
                    refresh()
                }
            }
        }
    }

    fun triggerPrintUnit(unit: GateUnit, delivery: GateDelivery?) {
        val sector = buildString {
            append(unit.location.ifBlank { delivery?.alley?.ifBlank { "GLOBAL" } ?: "GLOBAL" })
            delivery?.ramp?.takeIf { it.isNotBlank() }?.let { append(" R:$it") }
        }
        val weightVal = unit.grossWeightKg ?: delivery?.grossWeightKg
        val note = buildString {
            append("Jednostka ${unit.unitType} • Przesyłka ${delivery?.reference ?: unit.deliveryId.take(8)}")
            unit.formatDimensionsStar()?.let { append(" • $it") }
            if (unit.sealNumber.isNotBlank()) append(" • Plomba:${unit.sealNumber}")
        }
        onPrintUnitLabel(unit.externalCode, unit.unitType, sector, weightVal, note)
    }

    fun triggerPrintDispatchManifest(dispatch: GateDispatch) {
        scope.launch {
            val dispUnits = withContext(Dispatchers.IO) { store.listDispatchUnits(dispatch.id) }
            onPrintDispatchManifest(dispatch, dispUnits)
        }
    }

    val pendingPhotosCount = remember(photosByDelivery) {
        photosByDelivery.values.sumOf { list -> list.count { it.syncStatus != GateSyncStatus.SYNCED } }
    }

    // Automatic background retry loop for queued outbox operations and photos whenever network is online
    LaunchedEffect(
        isNetworkOnline,
        signedInCloudAccount,
        stats.pendingSyncCount,
        pendingPhotosCount,
        hasPermissionError
    ) {
        val hasPending = stats.pendingSyncCount > 0 || pendingPhotosCount > 0
        if (!isNetworkOnline || signedInCloudAccount.isNullOrBlank() || !hasPending || hasPermissionError) {
            return@LaunchedEffect
        }
        var backoffMs = 350L
        val retryStepMs = longArrayOf(1_500L, 3_000L, 6_000L, 15_000L)
        var attempt = 0
        while (isNetworkOnline && !signedInCloudAccount.isNullOrBlank() && !hasPermissionError) {
            kotlinx.coroutines.delay(backoffMs)
            if (!isSyncingCloud) {
                syncCloudNow(silentIfNotSignedIn = true)
            }
            backoffMs = retryStepMs[minOf(attempt, retryStepMs.lastIndex)]
            attempt++
        }
    }
    val cloudSyncSummary = GateCloudSyncSummary(
        isSignedIn = !signedInCloudAccount.isNullOrBlank(),
        signedInEmail = signedInCloudAccount,
        isAnonymousSession = syncRepo.isAnonymousSession(),
        pendingOperations = stats.pendingSyncCount,
        pendingPhotos = pendingPhotosCount,
        isSyncing = isSyncingCloud,
        isRealtimeActive = isRealtimeConnected,
        lastRealtimeEventAt = lastRealtimeEventAt,
        lastSyncedAt = lastCloudSyncAt,
        lastError = lastCloudSyncError,
        hasPermissionError = hasPermissionError,
        confirmedSourcesCount = gateConfirmedSourcesCount,
        expectedSourcesCount = gateExpectedSourcesCount,
        hasPendingWrites = gateHasPendingWrites,
        sourceStates = gateSourceStates
    )

    val hasAnyAccess = isAdmin || canCreateDeliveryEffective || canOperateWarehouseEffective || canManage

    if (showStandaloneHeader) {
        ApplySystemBarIconStyle(lightStatusBars = false, lightNavigationBars = false)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (showStandaloneHeader) {
                    Modifier
                        .uhdAmbientBackdrop(primaryGlow = SteelAccent, secondaryGlow = SegmentViolet)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.TopCenter
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 1040.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val isHomeMenu = selectedTab == GateTab.DASHBOARD
        val effectivelyLive = isNetworkOnline && isRealtimeConnected && !signedInCloudAccount.isNullOrBlank() && !hasPermissionError
        val cloudDotColor by animateColorAsState(
            targetValue = when {
                !isNetworkOnline -> MicroStatusError
                hasPermissionError -> MicroStatusError
                isSyncingCloud -> MicroStatusWarning
                effectivelyLive -> MicroStatusLive
                signedInCloudAccount != null -> MicroStatusWarning
                else -> MicroStatusError
            },
            animationSpec = tween(260),
            label = "gateHeaderCloudAccent"
        )
        val cloudTextColor = when {
            !isNetworkOnline || hasPermissionError || signedInCloudAccount == null -> MicroStatusError
            effectivelyLive -> SegmentEmerald
            else -> ChromeSilver
        }
        val isTrulyOnline = isNetworkOnline && !signedInCloudAccount.isNullOrBlank() && isRealtimeConnected && !hasPermissionError
        val visibleOnlineCount = if (isNetworkOnline && !signedInCloudAccount.isNullOrBlank() && (isRealtimeConnected || cloudConnectionStatus == "LIVE") && !hasPermissionError) {
            activeUsersCount
        } else 0
        val presenceDotColor by animateColorAsState(
            targetValue = when {
                !isNetworkOnline || signedInCloudAccount.isNullOrBlank() || hasPermissionError -> MicroStatusError
                isTrulyOnline && visibleOnlineCount > 0 -> MicroStatusLive
                else -> MicroStatusWarning
            },
            animationSpec = tween(260),
            label = "gateHeaderPresenceAccent"
        )

        val cloudState = when {
            isSyncingCloud -> TopBarCloudState.SYNC
            !isNetworkOnline || hasPermissionError -> TopBarCloudState.OFFLINE
            isTrulyOnline -> TopBarCloudState.LIVE
            else -> TopBarCloudState.OFFLINE
        }
        var showGateOverflowMenu by remember { mutableStateOf(false) }

        SharedWarehouseTopBar(
            title = if (isHomeMenu) "KapiKluska Global" else selectedTab.title,
            cloudState = cloudState,
            onStatusClick = { showGateOnlineUsersDialog = true },
            printerStatus = printerStatus,
            zebraIp = zebraIp,
            onPrinterClick = onOpenPrinterConfig,
            audioEnabled = audioEnabled,
            onToggleAudio = if (showStandaloneHeader) onToggleAudio else null,
            overflowExpanded = showGateOverflowMenu,
            onOverflowExpandedChange = { showGateOverflowMenu = it },
            showBackButton = !isHomeMenu,
            onBackClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (audioEnabled) onPlayTone?.invoke("TAP")
                focusedTransportId = null
                selectedTab = GateTab.DASHBOARD
            },
            backButtonTestTag = "gate_back_to_menu_button",
            titleTestTag = "gate_topbar_title",
            statusPillTestTag = "gate_header_online_users_pill",
            printerTestTag = "gate_printer_config_button",
            audioTestTag = "gate_audio_toggle_button",
            overflowTestTag = "gate_overflow_menu_button",
            showRightControls = showStandaloneHeader,
            showDivider = true,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, ChromeBarBorder, RoundedCornerShape(12.dp)),
            overflowMenuContent = {
                if (onOpenSettings != null) {
                    DropdownMenuItem(
                        text = { Text("Ustawienia", color = TextPrimary, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Outlined.Settings, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showGateOverflowMenu = false
                            onOpenSettings()
                        },
                        modifier = Modifier.testTag("gate_menu_settings")
                    )
                }
                DropdownMenuItem(
                    text = { Text("Odśwież synchronizację", color = TextPrimary, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Outlined.Refresh, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        showGateOverflowMenu = false
                        when {
                            signedInCloudAccount.isNullOrBlank() || requiresGoogleConnectForSync -> triggerGoogleCloudConnect()
                            else -> {
                                hasPermissionError = false
                                syncReconnectNonce++
                                onEnsureCloudPresence()
                                syncCloudNow(silentIfNotSignedIn = false)
                            }
                        }
                    },
                    modifier = Modifier.testTag("gate_cloud_status_button")
                )
                DropdownMenuItem(
                    text = { Text("Szczegóły połączenia", color = TextPrimary, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Outlined.Group, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        showGateOverflowMenu = false
                        showGateOnlineUsersDialog = true
                    }
                )
                DropdownMenuItem(
                    text = { Text("Zespół i log", color = TextPrimary, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        showGateOverflowMenu = false
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (audioEnabled) onPlayTone?.invoke("TAP")
                        showDeliveryDossierModal = false
                        showDispatchLoadingModal = false
                        selectedTab = GateTab.TEAM_AND_LOG
                    },
                    modifier = Modifier.testTag("gate_menu_team_log")
                )
                HorizontalDivider(color = BorderDark)
                DropdownMenuItem(
                    text = { Text("Przełącz na Paczki", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                    leadingIcon = { Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        showGateOverflowMenu = false
                        onSwitchToPaczki()
                    },
                    modifier = Modifier.testTag("gate_switch_to_paczki")
                )
                DropdownMenuItem(
                    text = { Text("Wyloguj", color = MicroStatusError, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = MicroStatusError, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        showGateOverflowMenu = false
                        onLogout()
                    },
                    modifier = Modifier.testTag("gate_logout_button")
                )
            }
        )

        if (!hasAnyAccess) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                GateSectionCard(
                    title = "BRAK UPRAWNIEŃ DO KAPIKLUSKA GLOBAL",
                    subtitle = "Konto $activeUser nie ma przypisanej roli operacyjnej.",
                    accent = MicroStatusError
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = MicroStatusError, modifier = Modifier.size(20.dp))
                        Text(
                            "Poproś administratora o przypisanie roli BIURO, MAGAZYN lub KIEROWNIK.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    if (showStandaloneHeader) {
                        Button(
                            onClick = onLogout,
                            colors = ButtonDefaults.buttonColors(containerColor = ButtonPrimaryBg, contentColor = ButtonPrimaryText),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) { Text("WRÓĆ DO LOGOWANIA", fontWeight = FontWeight.Bold) }
                    }
                }
            }
            return@Column
        }

        // Status Feedback Banner: only shown when error, syncing, pending queue, or transient action occurs
        val showStatusBanner = isErrorMessage ||
            isSyncingCloud ||
            busy ||
            stats.pendingSyncCount > 0 ||
            showTransientSubmoduleStatus

        AnimatedVisibility(
            visible = showStatusBanner,
            enter = expandVertically() + fadeIn(tween(150)),
            exit = shrinkVertically() + fadeOut(tween(120))
        ) {
            val bannerBorder = if (isErrorMessage) MicroStatusError else BorderDark
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark, RoundedCornerShape(10.dp))
                    .border(1.dp, bannerBorder, RoundedCornerShape(10.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedContent(
                        targetState = message to isErrorMessage,
                        transitionSpec = {
                            fadeIn(tween(120)) togetherWith fadeOut(tween(80))
                        },
                        modifier = Modifier.weight(1f),
                        label = "gateStatusBannerText"
                    ) { (msgText, isErr) ->
                        Text(
                            text = msgText,
                            color = if (isErr) MicroStatusError else TextSecondary,
                            fontSize = 11.sp,
                            maxLines = if (isErr) 3 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isErrorMessage && (hasPermissionError || !lastCloudSyncError.isNullOrBlank()) && !signedInCloudAccount.isNullOrBlank()) {
                        Spacer(Modifier.width(6.dp))
                        OutlinedButton(
                            enabled = !isSyncingCloud,
                            onClick = {
                                hasPermissionError = false
                                syncReconnectNonce++
                                syncCloudNow(silentIfNotSignedIn = false)
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MicroStatusError),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("gate_banner_retry_sync")
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Ponów synchronizację", tint = MicroStatusError, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PONÓW", color = MicroStatusError, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    val totalGateQueue = stats.pendingSyncCount + pendingPhotosCount
                    if (totalGateQueue > 0 || isSyncingCloud) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                isSyncingCloud -> "SYNC..."
                                else -> "KOLEJKA: $totalGateQueue"
                            },
                            color = if (!isNetworkOnline) MicroStatusWarning else TextSecondary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("gate_banner_outbox_badge")
                        )
                    }
                }
            }
        }

        BackHandler(
            enabled = selectedTab != GateTab.DASHBOARD &&
                !showDeliveryDossierModal &&
                !showDispatchLoadingModal &&
                scannerTarget == null &&
                previewPhoto == null &&
                inspectedTrace == null &&
                blockDialogUnit == null &&
                !showGateOnlineUsersDialog &&
                editDossierDelivery == null &&
                adminReportDelivery == null &&
                cirDialogDelivery == null &&
                adrDialogDelivery == null &&
                relocateDialogDelivery == null &&
                sealDialogUnit == null &&
                photoSourceDialogCategory == null
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (audioEnabled) onPlayTone?.invoke("TAP")
            focusedTransportId = null
            selectedTab = GateTab.DASHBOARD
        }

        val gateTabEasing = remember { CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f) }
        val gatePrimaryNavTabs = remember {
            listOf(
                GateTab.DASHBOARD,
                GateTab.DELIVERIES,
                GateTab.DISPATCHES,
                GateTab.REGISTRY,
                GateTab.TRANSPORT
            )
        }
        val gateAllNavTabs = remember { GateTab.entries }
        val navigateGateTab: (GateTab) -> Unit = { targetTab ->
            if (targetTab != selectedTab) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (audioEnabled) onPlayTone?.invoke("TAP")
                showDeliveryDossierModal = false
                showDispatchLoadingModal = false
                selectedTab = targetTab
            }
        }
        val gateTabIcon: (GateTab) -> androidx.compose.ui.graphics.vector.ImageVector = { tab ->
            when (tab) {
                GateTab.DASHBOARD -> Icons.Outlined.Dashboard
                GateTab.DELIVERIES -> Icons.Outlined.MoveToInbox
                GateTab.DISPATCHES -> Icons.Outlined.Outbox
                GateTab.REGISTRY -> Icons.Outlined.ViewModule
                GateTab.TRANSPORT -> Icons.Outlined.LocalShipping
                GateTab.TEAM_AND_LOG -> Icons.Outlined.AdminPanelSettings
            }
        }
        val gateTabBadge: (GateTab) -> Int = { tab ->
            when (tab) {
                GateTab.DASHBOARD -> 0
                GateTab.DELIVERIES -> stats.openDeliveries
                GateTab.DISPATCHES -> stats.openDispatches
                GateTab.REGISTRY -> stats.blockedUnits
                GateTab.TRANSPORT -> stats.activeTransports
                GateTab.TEAM_AND_LOG -> stats.agingAlertUnits + stats.blockedUnits
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isGateTablet = maxWidth >= 840.dp
            Row(modifier = Modifier.fillMaxSize()) {
                if (isGateTablet) {
                    NavigationRail(
                        containerColor = SteelChrome,
                        contentColor = SteelTextPrimary,
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(end = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, SteelBorder, RoundedCornerShape(12.dp))
                    ) {
                        Spacer(Modifier.height(8.dp))
                        gateAllNavTabs.forEach { tab ->
                            val isSelected = selectedTab == tab
                            val badgeCount = gateTabBadge(tab)
                            val tabAccent = gateTabAccent(tab)
                            NavigationRailItem(
                                selected = isSelected,
                                onClick = { navigateGateTab(tab) },
                                modifier = Modifier.testTag("gate_nav_${tab.name.lowercase()}"),
                                icon = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(2.5.dp)
                                                .height(22.dp)
                                                .background(
                                                    if (isSelected) tabAccent else Color.Transparent,
                                                    RoundedCornerShape(1.5.dp)
                                                )
                                        )
                                        BadgedBox(
                                            badge = {
                                                if (badgeCount > 0) {
                                                    Badge(
                                                        containerColor = if (isSelected) tabAccent else if (tab == GateTab.REGISTRY) SteelDangerSoft else tabAccent.copy(alpha = 0.16f),
                                                        contentColor = if (isSelected) ButtonPrimaryText else if (tab == GateTab.REGISTRY) SteelDanger else tabAccent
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
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (isSelected) tabAccent.copy(alpha = 0.14f) else Color.Transparent)
                                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = gateTabIcon(tab),
                                                    contentDescription = tab.title,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                },
                                label = {
                                    Text(
                                        text = if (tab == GateTab.TEAM_AND_LOG) "Zespół" else tab.title,
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = tabAccent,
                                    selectedTextColor = tabAccent,
                                    indicatorColor = Color.Transparent,
                                    unselectedIconColor = SteelTextMuted,
                                    unselectedTextColor = SteelTextMuted
                                )
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                val enteringSubModule = initialState == GateTab.DASHBOARD && targetState != GateTab.DASHBOARD
                val returningHome = initialState != GateTab.DASHBOARD && targetState == GateTab.DASHBOARD
                val forward = targetState.ordinal >= initialState.ordinal
                val enterSlide = when {
                    enteringSubModule -> slideInHorizontally(tween(135, easing = gateTabEasing)) { w -> (w / 18).coerceAtLeast(12) }
                    returningHome -> slideInHorizontally(tween(135, easing = gateTabEasing)) { w -> -(w / 18).coerceAtLeast(12) }
                    else -> slideInHorizontally(tween(130, easing = gateTabEasing)) { w ->
                        val offset = (w / 20).coerceAtLeast(10)
                        if (forward) offset else -offset
                    }
                }
                (fadeIn(tween(115, easing = gateTabEasing)) + enterSlide)
                    .togetherWith(fadeOut(tween(80, easing = FastOutLinearInEasing)))
            },
            modifier = Modifier.weight(1f),
            label = "gateTabContentTransition"
        ) { currentTab ->
            when (currentTab) {
                GateTab.DASHBOARD -> GateDashboardTab(
                    deliveries = deliveries,
                    dispatches = dispatches,
                    allUnits = allUnits,
                    transports = transports,
                    stats = stats,
                    networkTransportInfo = networkTransportInfo,
                    cloudSyncSummary = cloudSyncSummary,
                    activeUsersCount = visibleOnlineCount,
                    onOpenNetworkDetails = { showGateOnlineUsersDialog = true },
                    showCloudConnectBanner = signedInCloudAccount.isNullOrBlank() || requiresGoogleConnectForSync || hasPermissionError,
                    requiresGoogleConnectForSync = requiresGoogleConnectForSync || hasPermissionError,
                    isConnectingCloud = isConnectingCloud,
                    isDualAppProfile = com.example.data.DeviceInstallationIdentity.isDualAppProfile(context),
                    onConnectGoogle = { triggerGoogleCloudConnect() },
                    onConnectBrowserGoogle = { triggerBrowserGoogleCloudConnect() },
                    onOpenDualAppGoogleSettings = {
                        if (!com.example.ui.openAddGoogleAccountSettings(context)) {
                            postStatus("System Dual App blokuje ustawienia kont Google — napraw Web client secret w Firebase Console.", isError = true)
                        }
                    },
                    onSelectTab = { targetTab ->
                        if (targetTab != selectedTab) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (audioEnabled) onPlayTone?.invoke("TAP")
                            showDeliveryDossierModal = false
                            showDispatchLoadingModal = false
                            selectedTab = targetTab
                        }
                    },
                    onOpenExportDeliveries = {
                        deliveryModeFilter = GateDeliveryModeFilter.EXPORT_CFS
                        deliveryWorkSegment = GateWorkSegment.PENDING
                        showDeliveryDossierModal = false
                        selectedTab = GateTab.DELIVERIES
                    },
                    onOpenImportDevanning = {
                        deliveryModeFilter = GateDeliveryModeFilter.IMPORT_DEVANNING
                        deliveryWorkSegment = GateWorkSegment.PENDING
                        showDeliveryDossierModal = false
                        selectedTab = GateTab.DELIVERIES
                    },
                    onOpenDispatches = {
                        dispatchWorkSegment = GateWorkSegment.PENDING
                        showDispatchLoadingModal = false
                        selectedTab = GateTab.DISPATCHES
                    },
                    onOpenDeliveriesSegment = { mode, seg ->
                        deliveryModeFilter = mode
                        deliveryWorkSegment = seg
                        showDeliveryDossierModal = false
                        selectedTab = GateTab.DELIVERIES
                    },
                    onOpenDispatchesSegment = { seg ->
                        dispatchWorkSegment = seg
                        showDispatchLoadingModal = false
                        selectedTab = GateTab.DISPATCHES
                    },
                    onOpenStockTable = {
                        registryViewMode = GateRegistryViewMode.STOCK_TABLE
                        selectedTab = GateTab.REGISTRY
                    },
                    onOpenSchedule = {
                        registryViewMode = GateRegistryViewMode.MOVEMENT_SCHEDULE
                        selectedTab = GateTab.REGISTRY
                    },
                    onSelectDelivery = { delivery ->
                        deliveryModeFilter = if (delivery.kind == GateDeliveryKind.EXPORT) {
                            GateDeliveryModeFilter.EXPORT_CFS
                        } else {
                            GateDeliveryModeFilter.IMPORT_DEVANNING
                        }
                        selectAndFocusDelivery(delivery)
                    },
                    onOpenTransport = { visit ->
                        focusedTransportId = visit.id
                        transportWorkSegment = transportWorkSegment(visit)
                        selectedTab = GateTab.TRANSPORT
                    },
                    onOpenDispatch = { disp ->
                        openDispatchModal(disp)
                    },
                    onConfirmSuggestedLinks = { visit, del, disp ->
                        confirmSuggestedPackageLinks(visit, del, disp)
                    },
                    canCreateDelivery = canCreateDeliveryEffective,
                    canOperateWarehouse = canOperateWarehouseEffective,
                    isAdmin = isAdmin,
                    onQuickCreateDelivery = {
                        deliveryModeFilter = GateDeliveryModeFilter.ALL
                        deliveryWorkSegment = GateWorkSegment.PENDING
                        showDeliveryDossierModal = false
                        openCreateDeliveryFromDashboard = true
                        selectedTab = GateTab.DELIVERIES
                    },
                    onOpenTransports = {
                        transportWorkSegment = GateWorkSegment.PENDING
                        focusedTransportId = null
                        selectedTab = GateTab.TRANSPORT
                    }
                )

                GateTab.DELIVERIES -> GateDeliveriesTab(
                    deliveries = deliveries,
                    dispatches = dispatches,
                    transports = transports,
                    allUnits = allUnits,
                    selectedDelivery = selectedDelivery,
                    units = units,
                    photos = photos,
                    photosByDelivery = photosByDelivery,
                    modeFilter = deliveryModeFilter,
                    onModeFilterChange = { deliveryModeFilter = it },
                    workSegment = deliveryWorkSegment,
                    onWorkSegmentChange = { deliveryWorkSegment = it },
                    showDossierModal = showDeliveryDossierModal,
                    dossierInitialTab = dossierInitialTab,
                    dossierOpenAddUnit = dossierOpenAddUnit,
                    onOpenDossierModal = { del, subTab, openAdd ->
                        selectAndFocusDelivery(del, subTab, openAdd)
                    },
                    onCloseDossierModal = {
                        showDeliveryDossierModal = false
                        dossierOpenAddUnit = false
                    },
                    canReceive = canOperateWarehouseEffective,
                    canCreateDelivery = canCreateDeliveryEffective,
                    canEditDossier = canEditDossierEffective,
                    canModifyBlock = canModifyBlock,
                    canDeleteDelivery = canDeleteGateEntities,
                    busy = busy,
                    scannedCodeInput = scannedReceiveCode,
                    onScannedCodeConsumed = { scannedReceiveCode = "" },
                    onSelectDelivery = { delivery ->
                        selectedDelivery = delivery
                        scope.launch {
                            units = withContext(Dispatchers.IO) { store.listUnits(delivery.id) }
                            photos = withContext(Dispatchers.IO) { store.listDeliveryPhotos(delivery.id) }
                        }
                    },
                    onCreateDelivery = { payload ->
                        if (!canCreateDeliveryEffective) {
                            val err = "Brak uprawnień — nowe dostawy i awizacje wprowadza wyłącznie BIURO lub KIEROWNIK."
                            postStatus(err, isError = true)
                            emitAudioFeedback("ERROR", err)
                            return@GateDeliveriesTab
                        }
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                store.createDelivery(
                                    reference = payload.reference,
                                    kind = payload.kind,
                                    supplier = payload.supplier,
                                    plannedUnits = payload.plannedUnits,
                                    grossWeightKg = payload.grossWeightKg,
                                    alley = payload.alley,
                                    notes = payload.notes,
                                    plannedAt = payload.plannedAt,
                                    operatorName = activeUser,
                                    ramp = payload.ramp,
                                    slotStartTime = payload.slotStartTime,
                                    slotEndTime = payload.slotEndTime,
                                    principal = payload.principal,
                                    bookingRef = payload.bookingRef,
                                    fileHbl = payload.fileHbl,
                                    shipper = payload.shipper,
                                    consignee = payload.consignee,
                                    etd = payload.etd,
                                    originKind = payload.originKind,
                                    adrUnCode = payload.adrUnCode,
                                    adrClass = payload.adrClass,
                                    adrPackingGroup = payload.adrPackingGroup,
                                    adrNotes = payload.adrNotes,
                                    sealNumbers = payload.sealNumbers,
                                    priority = payload.priority,
                                    containerType = payload.containerType,
                                    containerNumber = payload.containerNumber,
                                    cutOffAt = payload.cutOffAt
                                )
                            }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    selectedDelivery = result.value
                                    deliveryWorkSegment = deliveryWorkSegment(result.value)
                                    postStatus("Zapisano przesyłkę ${result.value.reference}.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(result.message, isError = true)
                            }
                        }
                    },
                    onAssignDeliverySlot = { deliveryId, ramp, slotStart, slotEnd ->
                        busy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                store.assignDeliverySlot(deliveryId, ramp, slotStart, slotEnd, activeUser)
                            }
                            busy = false
                            when (res) {
                                is GateResult.Success -> {
                                    selectedDelivery = res.value
                                    postStatus("Zarezerwowano slot na rampie $ramp.")
                                    emitAudioFeedback("SUCCESS", "Zarezerwowano slot na rampie $ramp.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    postStatus(res.message, isError = true)
                                    emitAudioFeedback("ERROR", res.message)
                                }
                            }
                        }
                    },
                    onConfirmArrival = { deliveryId, ramp ->
                        if (!canOperateWarehouseEffective) {
                            val err = "Brak uprawnień MAGAZYN do obsługi przyjęć na rampie."
                            postStatus(err, isError = true)
                            emitAudioFeedback("ERROR", err)
                            return@GateDeliveriesTab
                        }
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { store.confirmArrival(deliveryId, ramp, activeUser) }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    selectedDelivery = result.value
                                    deliveryWorkSegment = GateWorkSegment.RECEIVED
                                    postStatus("Potwierdzono podstawienie • Rampa: $ramp")
                                    emitAudioFeedback("SUCCESS", "Potwierdzono podstawienie na rampę $ramp.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    postStatus(result.message, isError = true)
                                    emitAudioFeedback("ERROR", result.message)
                                }
                            }
                        }
                    },
                    onCloseDelivery = { deliveryId ->
                        if (!canOperateWarehouseEffective) {
                            val err = "Brak uprawnień MAGAZYN do zamknięcia dostawy."
                            postStatus(err, isError = true)
                            emitAudioFeedback("ERROR", err)
                            return@GateDeliveriesTab
                        }
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { store.closeDelivery(deliveryId, activeUser) }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    selectedDelivery = result.value
                                    deliveryWorkSegment = GateWorkSegment.ARCHIVE
                                    postStatus("Zakończono obsługę przesyłki ${result.value.reference}.")
                                    emitAudioFeedback("COMPLETE", "Zamknięto przesyłkę ${result.value.reference}.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    postStatus(result.message, isError = true)
                                    emitAudioFeedback("ERROR", result.message)
                                }
                            }
                        }
                    },
                    onDeleteDelivery = { delivery ->
                        busy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                val result = store.deleteDelivery(delivery.id, activeUser)
                                if (result is GateResult.Success) {
                                    result.value.deletedPhotos.forEach { photo ->
                                        deleteGatePhotoFile(context, photo.relativePath)
                                    }
                                }
                                result
                            }
                            busy = false
                            when (res) {
                                is GateResult.Success -> {
                                    postStatus("Usunięto przesyłkę ${delivery.reference} (${res.value.deletedUnitsCount} jednostek).")
                                    emitAudioFeedback("SUCCESS", "Usunięto przesyłkę ${delivery.reference}.")
                                    if (selectedDelivery?.id == delivery.id) {
                                        selectedDelivery = null
                                        showDeliveryDossierModal = false
                                        units = emptyList()
                                        photos = emptyList()
                                    }
                                    if (inspectedTrace?.unit?.deliveryId == delivery.id) {
                                        inspectedTrace = null
                                    }
                                    if (editDossierDelivery?.id == delivery.id) editDossierDelivery = null
                                    if (adminReportDelivery?.id == delivery.id) adminReportDelivery = null
                                    if (cirDialogDelivery?.id == delivery.id) cirDialogDelivery = null
                                    if (adrDialogDelivery?.id == delivery.id) adrDialogDelivery = null
                                    if (relocateDialogDelivery?.id == delivery.id) relocateDialogDelivery = null
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    postStatus(res.message, isError = true)
                                    emitAudioFeedback("ERROR", res.message)
                                }
                            }
                        }
                    },
                    onAddUnit = { deliveryId, code, type, len, wid, hei, origin, pkgCount, grossKg, loc, seal ->
                        if (!canOperateWarehouseEffective) {
                            val err = "Brak uprawnień MAGAZYN do rejestrowania palet."
                            postStatus(err, isError = true)
                            emitAudioFeedback("ERROR", err)
                            return@GateDeliveriesTab
                        }
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                store.addUnit(
                                    deliveryId = deliveryId,
                                    scannedExternalCode = code,
                                    unitType = type,
                                    lengthCm = len,
                                    widthCm = wid,
                                    heightCm = hei,
                                    operatorName = activeUser,
                                    origin = origin,
                                    packageCount = pkgCount,
                                    grossWeightKg = grossKg,
                                    location = loc,
                                    sealNumber = seal
                                )
                            }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    val locLabel = result.value.location.ifBlank { "strefa" }
                                    postStatus("Zarejestrowano jednostkę ${result.value.externalCode} ($locLabel).")
                                    emitAudioFeedback("SUCCESS", "Przyjęto kod ${result.value.externalCode}, alejka $locLabel.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    val isDup = result.message.contains("już", ignoreCase = true)
                                    postStatus(result.message, isError = true)
                                    emitAudioFeedback(if (isDup) "DUPLICATE" else "ERROR", result.message)
                                }
                            }
                        }
                    },
                    onDeleteUnit = { unitId, allowForce ->
                        handleDeleteUnit(unitId, allowForce)
                    },
                    onBlockUnit = { unit -> blockDialogUnit = unit },
                    onUnblockUnit = { unit -> handleUnblockUnit(unit) },
                    onScanUnitCode = { requestCameraBarcodeScanner(GateScannerTarget.RECEIVE_UNIT) },
                    onPhotoTileClick = { category ->
                        selectedDelivery?.let { openPhotoForDelivery(it, category) }
                    },
                    onPhotoTileClickForDelivery = { del, category ->
                        openPhotoForDelivery(del, category)
                    },
                    onOpenEditDossier = { editDossierDelivery = it },
                    onOpenAdminReport = { adminReportDelivery = it },
                    onOpenCirReport = { cirDialogDelivery = it },
                    onOpenAdrDialog = { adrDialogDelivery = it },
                    onOpenRelocateDialog = { relocateDialogDelivery = it },
                    onOpenUnitSealDialog = { sealDialogUnit = it },
                    onPreviewPhoto = { previewPhoto = it },
                    onInspectUnit = { openUnitTrace(it) },
                    onPrintUnitLabel = { unit, delivery -> triggerPrintUnit(unit, delivery) },
                    onOpenLinkedDispatch = { disp -> openDispatchModal(disp) },
                    onOpenLinkedTransport = { visit ->
                        showDeliveryDossierModal = false
                        focusedTransportId = visit.id
                        transportWorkSegment = transportWorkSegment(visit)
                        selectedTab = GateTab.TRANSPORT
                    },
                    onCreateTransportForPackage = { prefill ->
                        showDeliveryDossierModal = false
                        prefillTransportCheckIn = prefill
                        transportWorkSegment = GateWorkSegment.PENDING
                        selectedTab = GateTab.TRANSPORT
                    },
                    onCreateDispatchForPackage = { prefill ->
                        showDeliveryDossierModal = false
                        prefillDispatchCreate = prefill
                        dispatchWorkSegment = GateWorkSegment.PENDING
                        selectedTab = GateTab.DISPATCHES
                    },
                    onConfirmSuggestedLinks = { visit, del, disp ->
                        confirmSuggestedPackageLinks(visit, del, disp)
                    },
                    openCreateOnRequest = openCreateDeliveryFromDashboard,
                    onCreateRequestConsumed = { openCreateDeliveryFromDashboard = false }
                )

                GateTab.DISPATCHES -> GateDispatchesTab(
                    dispatches = dispatches,
                    deliveries = deliveries,
                    transports = transports,
                    allUnits = allUnits,
                    availableStagingUnits = availableStagingUnits,
                    activeDispatchId = activeDispatchId,
                    activeDispatchUnits = activeDispatchUnits,
                    lastLoadOutcome = lastDispatchScanOutcome,
                    reopenHistory = reopenHistory,
                    allReopenHistory = allReopenHistory,
                    workSegment = dispatchWorkSegment,
                    onWorkSegmentChange = { dispatchWorkSegment = it },
                    showLoadingModal = showDispatchLoadingModal,
                    onOpenLoadingModal = { disp -> openDispatchModal(disp) },
                    onCloseLoadingModal = { showDispatchLoadingModal = false },
                    canDispatch = canOperateWarehouseEffective,
                    canManage = canManage,
                    busy = busy,
                    scannedCreateCode = scannedDispatchCreateCode,
                    scannedLoadCode = scannedDispatchLoadCode,
                    onScannedCreateCodeConsumed = { scannedDispatchCreateCode = "" },
                    onScannedLoadCodeConsumed = { scannedDispatchLoadCode = "" },
                    onSelectActiveDispatch = { id ->
                        activeDispatchId = id
                        lastDispatchScanOutcome = null
                        scope.launch {
                            activeDispatchUnits = if (id == null) emptyList() else withContext(Dispatchers.IO) { store.listDispatchUnits(id) }
                        }
                    },
                    onCreateDispatch = { ref, vehicle, carrier, codes, ramp, slotStart, slotEnd ->
                        if (!canOperateWarehouseEffective) {
                            val err = "Brak uprawnień MAGAZYN do tworzenia wydań."
                            postStatus(err, isError = true)
                            emitAudioFeedback("ERROR", err)
                            return@GateDispatchesTab
                        }
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                store.createDispatch(ref, vehicle, carrier, codes, activeUser, ramp, slotStart, slotEnd)
                            }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    dispatchWorkSegment = GateWorkSegment.PENDING
                                    showDispatchLoadingModal = true
                                    postStatus("Utworzono wydanie ${result.value.reference} (${result.value.unitCount} jedn.).")
                                    emitAudioFeedback("SUCCESS", "Utworzono wydanie ${result.value.reference}, ${result.value.unitCount} jednostek.")
                                    refresh(overrideActiveDispatchId = result.value.id)
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    postStatus(result.message, isError = true)
                                    emitAudioFeedback("ERROR", result.message)
                                }
                            }
                        }
                    },
                    onScanForDispatch = { dispatchId, code ->
                        if (!canOperateWarehouseEffective) {
                            val err = "Brak uprawnień MAGAZYN do skanowania załadunku."
                            postStatus(err, isError = true)
                            emitAudioFeedback("ERROR", err)
                            return@GateDispatchesTab
                        }
                        busy = true
                        scope.launch {
                            val outcome = withContext(Dispatchers.IO) { store.verifyAndLoadForDispatch(dispatchId, code, activeUser) }
                            busy = false
                            lastDispatchScanOutcome = outcome
                            postStatus(outcome.message, isError = !outcome.isSuccess)
                            speakDispatchOutcome(outcome)
                            if (outcome.isSuccess) {
                                if (outcome.loadedCount > 0) dispatchWorkSegment = GateWorkSegment.RECEIVED
                                refresh(overrideActiveDispatchId = dispatchId)
                                syncCloudNow(silentIfNotSignedIn = true)
                            }
                        }
                    },
                    onCompleteDispatch = { dispatchId ->
                        if (!canOperateWarehouseEffective) {
                            val err = "Brak uprawnień MAGAZYN do zamykania wydania."
                            postStatus(err, isError = true)
                            emitAudioFeedback("ERROR", err)
                            return@GateDispatchesTab
                        }
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { store.completeDispatch(dispatchId, activeUser) }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    lastDispatchScanOutcome = null
                                    showDispatchLoadingModal = false
                                    dispatchWorkSegment = GateWorkSegment.ARCHIVE
                                    postStatus("Zamknięto wydanie — załadunek kompletny.")
                                    emitAudioFeedback("COMPLETE", "Zamknięto wydanie. Załadunek kontenera kompletny.")
                                    refresh(overrideActiveDispatchId = null)
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    postStatus(result.message, isError = true)
                                    emitAudioFeedback("ERROR", result.message)
                                }
                            }
                        }
                    },
                    onPrintDispatchManifest = { disp -> triggerPrintDispatchManifest(disp) },
                    onDeleteDispatch = { disp ->
                        busy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                store.deleteDispatch(disp.id, activeUser)
                            }
                            busy = false
                            when (res) {
                                is GateResult.Success -> {
                                    postStatus("Usunięto wydanie ${disp.reference} (przywrócono ${res.value.restoredUnitsCount} jednostek do bufora).")
                                    emitAudioFeedback("SUCCESS", "Usunięto wydanie ${disp.reference}.")
                                    if (activeDispatchId == disp.id) {
                                        activeDispatchId = null
                                        showDispatchLoadingModal = false
                                        activeDispatchUnits = emptyList()
                                    }
                                    if (lastDispatchScanOutcome?.dispatchId == disp.id) {
                                        lastDispatchScanOutcome = null
                                    }
                                    if (inspectedTrace?.unit?.dispatchId == disp.id) {
                                        inspectedTrace = null
                                    }
                                    refresh(overrideActiveDispatchId = null)
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    postStatus(res.message, isError = true)
                                    emitAudioFeedback("ERROR", res.message)
                                }
                            }
                        }
                    },
                    onSelectReopenDispatch = { dispatch ->
                        scope.launch {
                            reopenHistory = if (dispatch == null) emptyList() else withContext(Dispatchers.IO) { store.listDispatchReopenHistory(dispatch.id) }
                        }
                    },
                    onReopenDispatch = { dispatchId, reason ->
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { store.reopenDispatch(dispatchId, reason, activeUser) }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    dispatchWorkSegment = GateWorkSegment.PENDING
                                    showDispatchLoadingModal = true
                                    postStatus("Wydanie ponownie otwarte — wymagane ponowne skanowanie.")
                                    emitAudioFeedback("DUPLICATE", "Wydanie ponownie otwarte. Wymagane ponowne skanowanie.")
                                    refresh(overrideActiveDispatchId = dispatchId)
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    postStatus(result.message, isError = true)
                                    emitAudioFeedback("ERROR", result.message)
                                }
                            }
                        }
                    },
                    onRequestScanForCreate = { requestCameraBarcodeScanner(GateScannerTarget.DISPATCH_CREATE) },
                    onRequestScanForLoad = { requestCameraBarcodeScanner(GateScannerTarget.DISPATCH_LOAD) },
                    onOpenLinkedDelivery = { del ->
                        deliveryModeFilter = if (del.kind == GateDeliveryKind.EXPORT) GateDeliveryModeFilter.EXPORT_CFS else GateDeliveryModeFilter.IMPORT_DEVANNING
                        showDispatchLoadingModal = false
                        selectAndFocusDelivery(del)
                    },
                    onOpenLinkedTransport = { visit ->
                        showDispatchLoadingModal = false
                        focusedTransportId = visit.id
                        transportWorkSegment = transportWorkSegment(visit)
                        selectedTab = GateTab.TRANSPORT
                    },
                    prefillCreateDispatch = prefillDispatchCreate,
                    onPrefillCreateConsumed = { prefillDispatchCreate = null },
                    onCreateTransportForPackage = { prefill ->
                        showDispatchLoadingModal = false
                        prefillTransportCheckIn = prefill
                        transportWorkSegment = GateWorkSegment.PENDING
                        selectedTab = GateTab.TRANSPORT
                    },
                    onConfirmSuggestedLinks = { visit, del, disp ->
                        confirmSuggestedPackageLinks(visit, del, disp)
                    }
                )

                GateTab.REGISTRY -> GateRegistryTab(
                    viewMode = registryViewMode,
                    onViewModeChange = { registryViewMode = it },
                    deliveries = deliveries,
                    dispatches = dispatches,
                    allUnits = allUnits,
                    units = registryUnits,
                    photosByDelivery = photosByDelivery,
                    searchQuery = registryQuery,
                    unitFilter = registryFilter,
                    canModifyBlock = canModifyBlock,
                    canDeleteUnits = canDeleteGateEntities,
                    canWipeAll = canDeleteGateEntities,
                    busy = busy,
                    zebraIp = zebraIp,
                    onSearchQueryChange = { registryQuery = it },
                    onUnitFilterChange = { registryFilter = it },
                    onScanForSearch = { requestCameraBarcodeScanner(GateScannerTarget.REGISTRY_SEARCH) },
                    onInspectUnit = { openUnitTrace(it) },
                    onSelectDelivery = { selectAndFocusDelivery(it) },
                    onSelectDispatch = { disp -> openDispatchModal(disp) },
                    onPreviewPhoto = { previewPhoto = it },
                    onBlockUnit = { unit -> blockDialogUnit = unit },
                    onUnblockUnit = { unit -> handleUnblockUnit(unit) },
                    onDeleteUnit = { unit -> handleDeleteUnit(unit.id, allowForce = true) },
                    onWipeAllGateData = { triggerWipeAllGateData() },
                    onPrintUnitLabel = { unit, delivery -> triggerPrintUnit(unit, delivery) },
                    onOpenPrinterConfig = onOpenPrinterConfig,
                    onExportCsv = {
                        busy = true
                        scope.launch {
                            val exportResult = withContext(Dispatchers.IO) {
                                runCatching { GateCsvExporter.exportReportCsv(context, store) }
                            }
                            busy = false
                            exportResult.onSuccess { file ->
                                val shareIntent = GateCsvExporter.buildShareIntent(context, file)
                                runCatching {
                                    context.startActivity(Intent.createChooser(shareIntent, "Eksport raportu KapiKluska Global CSV"))
                                }.onFailure {
                                    postStatus("Zapisano raport CSV w pamięci cache: ${file.name}")
                                }
                                postStatus("Wygenerowano raport CSV: ${file.name}")
                            }.onFailure { err ->
                                postStatus("Błąd eksportu CSV: ${err.message}", isError = true)
                            }
                        }
                    },
                    onExportPdf = {
                        busy = true
                        scope.launch {
                            val exportResult = withContext(Dispatchers.IO) {
                                runCatching { GatePdfExporter.exportReportPdf(context, store, activeUser) }
                            }
                            busy = false
                            exportResult.onSuccess { file ->
                                val shareIntent = GatePdfExporter.buildShareIntent(context, file)
                                runCatching {
                                    context.startActivity(Intent.createChooser(shareIntent, "Eksport raportu KapiKluska Global PDF"))
                                }.onFailure {
                                    postStatus("Zapisano raport PDF w pamięci cache: ${file.name}")
                                }
                                postStatus("Wygenerowano raport PDF: ${file.name}")
                            }.onFailure { err ->
                                postStatus("Błąd eksportu PDF: ${err.message}", isError = true)
                            }
                        }
                    }
                )

                GateTab.TRANSPORT -> GateTransportTab(
                    transports = transports,
                    deliveries = deliveries,
                    dispatches = dispatches,
                    allUnits = allUnits,
                    workSegment = transportWorkSegment,
                    onWorkSegmentChange = { transportWorkSegment = it },
                    focusedTransportId = focusedTransportId,
                    onClearFocusedTransport = { focusedTransportId = null },
                    prefillCheckIn = prefillTransportCheckIn,
                    onPrefillCheckInConsumed = { prefillTransportCheckIn = null },
                    canReceive = canOperateWarehouseEffective,
                    canDeleteTransport = canDeleteGateEntities,
                    busy = busy,
                    onCheckInTransport = { plate, carrier, refNum, delId, dispId, notes ->
                        if (!canOperateWarehouseEffective) {
                            postStatus("Brak uprawnień MAGAZYN do odprawy transportu.", isError = true)
                            return@GateTransportTab
                        }
                        busy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                store.checkInTransport(plate, carrier, refNum, delId, dispId, notes, activeUser)
                            }
                            busy = false
                            when (res) {
                                is GateResult.Success -> {
                                    transportWorkSegment = GateWorkSegment.PENDING
                                    postStatus("Zarejestrowano transport ${res.value.licensePlate} (${res.value.carrier}).")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(res.message, isError = true)
                            }
                        }
                    },
                    onAssignTransportToRamp = { transportId, ramp, delId ->
                        if (!canOperateWarehouseEffective) {
                            postStatus("Brak uprawnień MAGAZYN do kierowania transportu na rampę.", isError = true)
                            return@GateTransportTab
                        }
                        busy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                store.assignTransportToRamp(transportId, ramp, delId, activeUser)
                            }
                            busy = false
                            when (res) {
                                is GateResult.Success -> {
                                    transportWorkSegment = GateWorkSegment.RECEIVED
                                    postStatus("Pojazd ${res.value.licensePlate} na rampie $ramp — powiązania zaktualizowane.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(res.message, isError = true)
                            }
                        }
                    },
                    onLinkTransportEntities = { transportId, delId, dispId ->
                        if (!canOperateWarehouseEffective) {
                            postStatus("Brak uprawnień MAGAZYN do łączenia pakietu transportowego.", isError = true)
                            return@GateTransportTab
                        }
                        busy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                store.linkTransportEntities(transportId, delId, dispId, activeUser)
                            }
                            busy = false
                            when (res) {
                                is GateResult.Success -> {
                                    postStatus("Zaktualizowano powiązania pojazdu ${res.value.licensePlate}.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(res.message, isError = true)
                            }
                        }
                    },
                    onBlockTransport = { transportId, reason ->
                        if (!canOperateWarehouseEffective) {
                            postStatus("Brak uprawnień MAGAZYN do blokowania pojazdu.", isError = true)
                            return@GateTransportTab
                        }
                        busy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                store.blockTransport(transportId, reason, activeUser)
                            }
                            busy = false
                            when (res) {
                                is GateResult.Success -> {
                                    transportWorkSegment = GateWorkSegment.PENDING
                                    postStatus("Zablokowano pojazd ${res.value.licensePlate}.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(res.message, isError = true)
                            }
                        }
                    },
                    onCheckOutTransport = { transportId ->
                        if (!canOperateWarehouseEffective) {
                            postStatus("Brak uprawnień MAGAZYN do wyjazdu pojazdu.", isError = true)
                            return@GateTransportTab
                        }
                        busy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) { store.checkOutTransport(transportId, activeUser) }
                            busy = false
                            when (res) {
                                is GateResult.Success -> {
                                    transportWorkSegment = GateWorkSegment.ARCHIVE
                                    postStatus("Zatwierdzono wyjazd pojazdu ${res.value.licensePlate}.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(res.message, isError = true)
                            }
                        }
                    },
                    onDeleteTransport = { visit ->
                        busy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                store.deleteTransport(visit.id, activeUser)
                            }
                            busy = false
                            when (res) {
                                is GateResult.Success -> {
                                    postStatus("Usunięto transport pojazdu ${visit.licensePlate}.")
                                    emitAudioFeedback("SUCCESS", "Usunięto transport ${visit.licensePlate}.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    postStatus(res.message, isError = true)
                                    emitAudioFeedback("ERROR", res.message)
                                }
                            }
                        }
                    },
                    onOpenLinkedDelivery = { del ->
                        deliveryModeFilter = if (del.kind == GateDeliveryKind.EXPORT) GateDeliveryModeFilter.EXPORT_CFS else GateDeliveryModeFilter.IMPORT_DEVANNING
                        selectAndFocusDelivery(del)
                    },
                    onOpenLinkedDispatch = { disp -> openDispatchModal(disp) },
                    onMessage = { postStatus(it) }
                )

                GateTab.TEAM_AND_LOG -> GateTeamAndLogTab(
                    isAdmin = isAdmin,
                    canManage = canManage,
                    users = users,
                    roleAssignments = roleAssignments,
                    auditEvents = auditEvents,
                    kpiMetrics = kpiMetrics,
                    cloudSyncSummary = cloudSyncSummary,
                    networkTransportInfo = networkTransportInfo,
                    activeUsersCount = visibleOnlineCount,
                    totalGateRecordsCount = deliveries.size + allUnits.size + dispatches.size + transports.size + photosByDelivery.values.sumOf { it.size },
                    busy = busy,
                    onOpenNetworkDetails = { showGateOnlineUsersDialog = true },
                    onConnectGoogleAccount = { triggerGoogleCloudConnect() },
                    onDisconnectGoogleAccount = {
                        scope.launch {
                            performGoogleSignOut(context)
                            isRealtimeConnected = false
                            lastRealtimeEventAt = null
                            postStatus("Rozłączono konto Google — KapiKluska Global działa w trybie lokalnym.")
                        }
                    },
                    onSyncCloudNow = { syncCloudNow(silentIfNotSignedIn = false) },
                    onAssignRoles = onAssignRoles,
                    onClearAuditLog = {
                        busy = true
                        isSyncingCloud = true
                        scope.launch {
                            val res = syncRepo.clearAuditLogRemoteAndLocal(store)
                            busy = false
                            isSyncingCloud = false
                            when (res) {
                                is GateResult.Success -> {
                                    val (count, isRemote) = res.value
                                    postStatus(if (isRemote) "Wyczyszczono dziennik audytu ($count zdarzeń w chmurze i lokalnie)." else "Wyczyszczono lokalny dziennik audytu ($count zdarzeń).")
                                    emitAudioFeedback("COMPLETE", "Wyczyszczono dziennik audytu.")
                                    refresh()
                                }
                                is GateResult.Error -> {
                                    postStatus(res.message, isError = true)
                                    emitAudioFeedback("ERROR", res.message)
                                    refresh()
                                }
                            }
                        }
                    },
                    onWipeAllGateData = { triggerWipeAllGateData() },
                    onMessage = { postStatus(it) }
                )
            }
        }
                    if (!isGateTablet) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, SteelBorder, RoundedCornerShape(14.dp))
                                .background(SteelChrome)
                        ) {
                            NavigationBar(
                                containerColor = SteelChrome,
                                contentColor = SteelTextPrimary,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets(0, 0, 0, 0),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                gatePrimaryNavTabs.forEach { tab ->
                                    val isSelected = selectedTab == tab
                                    val badgeCount = gateTabBadge(tab)
                                    val tabAccent = gateTabAccent(tab)
                                    NavigationBarItem(
                                        selected = isSelected,
                                        onClick = { navigateGateTab(tab) },
                                        modifier = Modifier.testTag("gate_nav_${tab.name.lowercase()}"),
                                        icon = {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(24.dp)
                                                        .height(2.5.dp)
                                                        .background(
                                                            if (isSelected) tabAccent else Color.Transparent,
                                                            RoundedCornerShape(1.5.dp)
                                                        )
                                                )
                                                BadgedBox(
                                                    badge = {
                                                        if (badgeCount > 0) {
                                                            Badge(
                                                                containerColor = if (isSelected) tabAccent else if (tab == GateTab.REGISTRY) SteelDangerSoft else tabAccent.copy(alpha = 0.16f),
                                                                contentColor = if (isSelected) ButtonPrimaryText else if (tab == GateTab.REGISTRY) SteelDanger else tabAccent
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
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(if (isSelected) tabAccent.copy(alpha = 0.14f) else Color.Transparent)
                                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = gateTabIcon(tab),
                                                            contentDescription = tab.title,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = tab.title,
                                                fontSize = 10.sp,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = tabAccent,
                                            selectedTextColor = tabAccent,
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
            }
        }
    }
    }

    // Categorized Photo Capture Chooser Dialog (Aparat vs Galeria)
    val chosenPhotoCategory = photoSourceDialogCategory
    if (chosenPhotoCategory != null) {
        val activePhotoTarget = photoTargetDelivery ?: selectedDelivery
        val targetPhotos = activePhotoTarget?.id?.let { id ->
            photosByDelivery[id] ?: if (selectedDelivery?.id == id) photos else null
        } ?: photos
        val existingInCategory = targetPhotos.firstOrNull { it.category == chosenPhotoCategory }
        GatePhotoSourceChooserDialog(
            category = chosenPhotoCategory,
            deliveryReference = activePhotoTarget?.reference.orEmpty(),
            existingInCategory = existingInCategory,
            onDismiss = {
                photoSourceDialogCategory = null
                photoTargetDelivery = null
            },
            onTakeCameraPhoto = { cat ->
                photoSourceDialogCategory = null
                requestCameraPhotoCapture(cat)
            },
            onPickFromGallery = { cat ->
                photoSourceDialogCategory = null
                pendingPhotoCategory = cat
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onPreviewExisting = { photo ->
                photoSourceDialogCategory = null
                photoTargetDelivery = null
                previewPhoto = photo
            }
        )
    }

    // KapiKluska Global Operational Dialogs
    editDossierDelivery?.let { target ->
        GateEditDossierDialog(
            delivery = target,
            onDismiss = { editDossierDelivery = null },
            onSave = { principal, bookingRef, fileHbl, shipper, consignee, etd, originKind, sealNumbers, supplier, plannedUnits, grossWeightKg, notes,
                       priority, containerType, containerNumber, cutOffAt ->
                editDossierDelivery = null
                busy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        store.updateDeliveryDossier(
                            deliveryId = target.id,
                            principal = principal,
                            bookingRef = bookingRef,
                            fileHbl = fileHbl,
                            shipper = shipper,
                            consignee = consignee,
                            etd = etd,
                            originKind = originKind,
                            sealNumbers = sealNumbers,
                            supplier = supplier,
                            plannedUnits = plannedUnits,
                            grossWeightKg = grossWeightKg,
                            notes = notes,
                            operatorName = activeUser,
                            priority = priority,
                            containerType = containerType,
                            containerNumber = containerNumber,
                            cutOffAt = cutOffAt,
                            updateLogisticsFields = true
                        )
                    }
                    busy = false
                    when (res) {
                        is GateResult.Success -> {
                            selectedDelivery = res.value
                            postStatus("Zaktualizowano kartotekę przesyłki ${res.value.reference}.")
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> postStatus(res.message, isError = true)
                    }
                }
            }
        )
    }

    adrDialogDelivery?.let { target ->
        GateAdrDialog(
            delivery = target,
            onDismiss = { adrDialogDelivery = null },
            onSaveAdr = { unCode, adrClass, packingGroup, adrNotes ->
                adrDialogDelivery = null
                busy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        store.updateDeliveryAdr(target.id, unCode, adrClass, packingGroup, adrNotes, activeUser)
                    }
                    busy = false
                    when (res) {
                        is GateResult.Success -> {
                            selectedDelivery = res.value
                            postStatus(if (res.value.hasAdr) "Zapisano dane ADR (${res.value.formatAdrBadge()})." else "Usunięto oznaczenie ADR.")
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> postStatus(res.message, isError = true)
                    }
                }
            }
        )
    }

    cirDialogDelivery?.let { target ->
        GateCirReportDialog(
            delivery = target,
            onDismiss = { cirDialogDelivery = null },
            onSaveCir = { cirStatus, cirNotes ->
                cirDialogDelivery = null
                busy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        store.updateDeliveryCir(target.id, cirStatus, cirNotes, activeUser)
                    }
                    busy = false
                    when (res) {
                        is GateResult.Success -> {
                            selectedDelivery = res.value
                            postStatus("Zapisano raport C.I.R. dla ${res.value.reference}.")
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> postStatus(res.message, isError = true)
                    }
                }
            }
        )
    }

    adminReportDelivery?.let { target ->
        GateAdminReportDialog(
            delivery = target,
            units = units,
            photos = photos,
            onDismiss = { adminReportDelivery = null },
            onConfirmSendReport = { reportNote ->
                adminReportDelivery = null
                busy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        store.sendDeliveryAdminReport(target.id, activeUser, reportNote)
                    }
                    busy = false
                    when (res) {
                        is GateResult.Success -> {
                            selectedDelivery = res.value
                            postStatus("Raport przekazany do administracji. 100.00 % (${res.value.reference})")
                            emitAudioFeedback("COMPLETE", "Raport 100 procent przekazany do administracji.")
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> {
                            postStatus(res.message, isError = true)
                            emitAudioFeedback("ERROR", res.message)
                        }
                    }
                }
            }
        )
    }

    relocateDialogDelivery?.let { target ->
        val stagingCount = units.count { it.state == GateUnitState.IN_STAGING }
        GateRelocateDeliveryDialog(
            delivery = target,
            stagingUnitsCount = stagingCount,
            onDismiss = { relocateDialogDelivery = null },
            onConfirmRelocate = { newLocation, applyToUnits ->
                relocateDialogDelivery = null
                busy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        store.relocateDeliveryAndUnits(target.id, newLocation, applyToUnits, activeUser)
                    }
                    busy = false
                    when (res) {
                        is GateResult.Success -> {
                            selectedDelivery = res.value
                            postStatus("Zmieniono lokację przesyłki ${res.value.reference} na ${res.value.alley}.")
                            emitAudioFeedback("SUCCESS", "Zmieniono strefę na ${res.value.alley}.")
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> {
                            postStatus(res.message, isError = true)
                            emitAudioFeedback("ERROR", res.message)
                        }
                    }
                }
            }
        )
    }

    sealDialogUnit?.let { targetUnit ->
        GateUnitSealDialog(
            unit = targetUnit,
            defaultLocation = selectedDelivery?.alley.orEmpty(),
            onDismiss = { sealDialogUnit = null },
            onSave = { sealNumber, location, packageCount, grossWeightKg, origin ->
                sealDialogUnit = null
                busy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        store.updateUnitSealAndLocation(
                            unitId = targetUnit.id,
                            sealNumber = sealNumber,
                            location = location,
                            packageCount = packageCount,
                            grossWeightKg = grossWeightKg,
                            origin = origin,
                            operatorName = activeUser
                        )
                    }
                    busy = false
                    when (res) {
                        is GateResult.Success -> {
                            postStatus("Zapisano plombę i parametry palety ${res.value.externalCode}.")
                            emitAudioFeedback("SUCCESS", "Zapisano plombę i parametry.")
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> {
                            postStatus(res.message, isError = true)
                            emitAudioFeedback("ERROR", res.message)
                        }
                    }
                }
            }
        )
    }

    val activeScannerTarget = scannerTarget
    if (activeScannerTarget != null) {
        val activeDispatchForProgress = dispatches.firstOrNull { it.id == activeDispatchId }
        val progressBadgeText = when (activeScannerTarget) {
            GateScannerTarget.DISPATCH_LOAD -> activeDispatchForProgress?.let { "${it.loadedCount}/${it.unitCount}" }
            GateScannerTarget.RECEIVE_UNIT -> selectedDelivery?.let { "${it.actualUnits}/${it.plannedUnits}" }
            else -> null
        }
        GateScannerDialog(
            title = "SKANER E-BRAMY • KAPIKLUSKA GLOBAL",
            subtitle = when (activeScannerTarget) {
                GateScannerTarget.RECEIVE_UNIT -> "Zeskanuj kod E-Bramy (1 kod = 1 paleta / karton)"
                GateScannerTarget.DISPATCH_CREATE -> "Dodaj kolejne kody E-Bramy do nowego wydania"
                GateScannerTarget.DISPATCH_LOAD -> "Skanuj i weryfikuj załadunek na kontener / TIR"
                GateScannerTarget.REGISTRY_SEARCH -> "Wyszukaj jednostkę w rejestrze E-Bramy"
            },
            continuousCapable = activeScannerTarget != GateScannerTarget.REGISTRY_SEARCH,
            defaultContinuousMode = activeScannerTarget == GateScannerTarget.DISPATCH_LOAD || activeScannerTarget == GateScannerTarget.DISPATCH_CREATE,
            feedback = scannerFeedback,
            progressBadge = progressBadgeText,
            onCodeScanned = { code, isContinuous ->
                val clean = code.trim()
                if (clean.isBlank()) return@GateScannerDialog
                when (activeScannerTarget) {
                    GateScannerTarget.RECEIVE_UNIT -> {
                        val curDel = selectedDelivery
                        if (isContinuous && curDel != null && curDel.arrivedAt != null && curDel.closedAt == null) {
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    store.addUnit(
                                        deliveryId = curDel.id,
                                        scannedExternalCode = clean,
                                        unitType = "PALETA",
                                        lengthCm = null,
                                        widthCm = null,
                                        heightCm = null,
                                        operatorName = activeUser,
                                        location = curDel.alley
                                    )
                                }
                                when (res) {
                                    is GateResult.Success -> {
                                        scannerFeedback = GateScannerFeedback(
                                            code = clean,
                                            status = GateScannerStatus.OK,
                                            message = "Dodano paletę w alejce ${curDel.alley}",
                                            progressLabel = "${curDel.actualUnits + 1}/${curDel.plannedUnits}"
                                        )
                                        postStatus("Zarejestrowano ${res.value.externalCode} (${curDel.alley}).")
                                        emitAudioFeedback("SUCCESS", "Dodano kod $clean, alejka ${curDel.alley}.")
                                        refresh()
                                        syncCloudNow(silentIfNotSignedIn = true)
                                    }
                                    is GateResult.Error -> {
                                        val isDup = res.message.contains("już", ignoreCase = true)
                                        scannerFeedback = GateScannerFeedback(
                                            code = clean,
                                            status = if (isDup) GateScannerStatus.DUPLICATE else GateScannerStatus.ERROR,
                                            message = res.message
                                        )
                                        emitAudioFeedback(if (isDup) "DUPLICATE" else "ERROR", res.message)
                                    }
                                }
                            }
                        } else {
                            scannedReceiveCode = clean
                            scannerTarget = null
                            emitAudioFeedback("SUCCESS", "Zeskanowano kod $clean")
                        }
                    }

                    GateScannerTarget.DISPATCH_CREATE -> {
                        scannedDispatchCreateCode = if (scannedDispatchCreateCode.isBlank()) {
                            clean
                        } else {
                            "$scannedDispatchCreateCode,$clean"
                        }
                        scannerFeedback = GateScannerFeedback(
                            code = clean,
                            status = GateScannerStatus.OK,
                            message = "Dodano kod E-Bramy do listy nowego wydania"
                        )
                        emitAudioFeedback("SUCCESS", "Dodano kod $clean")
                        if (!isContinuous) scannerTarget = null
                    }

                    GateScannerTarget.DISPATCH_LOAD -> {
                        val dispId = activeDispatchId
                        if (dispId == null) {
                            scannedDispatchLoadCode = clean
                            scannerTarget = null
                            emitAudioFeedback("ERROR", "Wybierz aktywne wydanie przed skanowaniem.")
                        } else {
                            scope.launch {
                                val outcome = withContext(Dispatchers.IO) {
                                    store.verifyAndLoadForDispatch(dispId, clean, activeUser)
                                }
                                lastDispatchScanOutcome = outcome
                                scannerFeedback = GateScannerFeedback(
                                    code = clean,
                                    status = when (outcome.verdict) {
                                        GateDispatchScanVerdict.LOADED_OK -> GateScannerStatus.OK
                                        GateDispatchScanVerdict.DUPLICATE_LOADED,
                                        GateDispatchScanVerdict.UNASSIGNED_IN_STAGING -> GateScannerStatus.DUPLICATE
                                        GateDispatchScanVerdict.WRONG_DISPATCH,
                                        GateDispatchScanVerdict.BLOCKED,
                                        GateDispatchScanVerdict.UNKNOWN_CODE -> GateScannerStatus.ERROR
                                    },
                                    message = outcome.message,
                                    progressLabel = if (outcome.totalCount > 0) "${outcome.loadedCount}/${outcome.totalCount}" else ""
                                )
                                postStatus(outcome.message, isError = !outcome.isSuccess)
                                speakDispatchOutcome(outcome)
                                if (outcome.isSuccess) {
                                    refresh(overrideActiveDispatchId = dispId)
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                if (!isContinuous) scannerTarget = null
                            }
                        }
                    }

                    GateScannerTarget.REGISTRY_SEARCH -> {
                        registryQuery = clean
                        emitAudioFeedback("SUCCESS", "Wyszukano kod $clean")
                        scannerTarget = null
                    }
                }
            },
            onDismiss = {
                scannerFeedback = null
                scannerTarget = null
            }
        )
    }

    val currentPreviewPhoto = previewPhoto
    if (currentPreviewPhoto != null) {
        val deliveryForPhoto = deliveries.firstOrNull { it.id == currentPreviewPhoto.deliveryId }
        val canDeletePhoto = canOperateWarehouseEffective && deliveryForPhoto?.closedAt == null
        GatePhotoPreviewDialog(
            photo = currentPreviewPhoto,
            canDelete = canDeletePhoto,
            onEnsureLocalFile = { photoToFetch -> syncRepo.ensurePhotoLocalFile(store, photoToFetch) },
            onDelete = {
                previewPhoto = null
                busy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        val deleted = store.deleteDeliveryPhoto(currentPreviewPhoto.id, activeUser)
                        if (deleted is GateResult.Success) {
                            deleteGatePhotoFile(context, deleted.value.relativePath)
                        }
                        deleted
                    }
                    busy = false
                    when (res) {
                        is GateResult.Success -> {
                            postStatus("Usunięto zdjęcie dokumentacji.")
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> {
                            postStatus(res.message, isError = true)
                            refresh()
                        }
                    }
                }
            },
            onDismiss = { previewPhoto = null }
        )
    }

    val currentTrace = inspectedTrace
    if (currentTrace != null) {
        val deliveryForTrace = deliveries.firstOrNull { it.id == currentTrace.unit.deliveryId }
        GateUnitTraceDialog(
            trace = currentTrace,
            canModifyBlock = canModifyBlock,
            onToggleBlockUnit = {
                if (currentTrace.unit.state == GateUnitState.BLOCKED) {
                    handleUnblockUnit(currentTrace.unit)
                } else {
                    blockDialogUnit = currentTrace.unit
                }
            },
            onPreviewPhoto = { photo -> previewPhoto = photo },
            onPrintLabel = {
                inspectedTrace = null
                triggerPrintUnit(currentTrace.unit, deliveryForTrace)
            },
            onOpenDelivery = {
                inspectedTrace = null
                if (deliveryForTrace != null) {
                    selectAndFocusDelivery(deliveryForTrace)
                }
            },
            onDismiss = { inspectedTrace = null }
        )
    }

    val currentBlockTarget = blockDialogUnit
    if (currentBlockTarget != null) {
        GateBlockUnitDialog(
            unit = currentBlockTarget,
            onConfirmBlock = { reason ->
                blockDialogUnit = null
                busy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) { store.blockUnit(currentBlockTarget.id, reason, activeUser) }
                    busy = false
                    when (res) {
                        is GateResult.Success -> {
                            postStatus("Zablokowano jednostkę ${res.value.externalCode}.")
                            emitAudioFeedback("DUPLICATE", "Zablokowano jednostkę ${res.value.externalCode}.")
                            if (inspectedTrace?.unit?.id == currentBlockTarget.id) {
                                inspectedTrace = withContext(Dispatchers.IO) { store.getUnitTrace(currentBlockTarget.id) }
                            }
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> {
                            postStatus(res.message, isError = true)
                            emitAudioFeedback("ERROR", res.message)
                        }
                    }
                }
            },
            onDismiss = { blockDialogUnit = null }
        )
    }

    if (showGateOnlineUsersDialog) {
        GateOnlineUsersDialog(
            isNetworkOnline = isNetworkOnline,
            signedInCloudAccount = signedInCloudAccount,
            isRealtimeConnected = isRealtimeConnected,
            hasPermissionError = hasPermissionError,
            requiresGoogleConnectForSync = requiresGoogleConnectForSync,
            cloudConnectionStatus = cloudConnectionStatus,
            activeUsersCount = activeUsersCount,
            gateConfirmedSourcesCount = gateConfirmedSourcesCount,
            gateExpectedSourcesCount = gateExpectedSourcesCount,
            gateHasPendingWrites = gateHasPendingWrites,
            lastRealtimeEventAt = lastRealtimeEventAt,
            lastCloudSyncAt = lastCloudSyncAt,
            lastCloudSyncError = lastCloudSyncError,
            networkTransportInfo = networkTransportInfo,
            syncRepo = syncRepo,
            stats = stats,
            cloudSyncSummary = cloudSyncSummary,
            gateSourceStates = gateSourceStates,
            onlineUsers = onlineUsers,
            onDismiss = { showGateOnlineUsersDialog = false },
            onTriggerGoogleCloudConnect = { triggerGoogleCloudConnect() },
            onTriggerBrowserGoogleCloudConnect = { triggerBrowserGoogleCloudConnect() },
            onRefreshSync = {
                showGateOnlineUsersDialog = false
                hasPermissionError = false
                syncReconnectNonce++
                onEnsureCloudPresence()
                syncCloudNow(silentIfNotSignedIn = false)
            }
        )
    }
}
