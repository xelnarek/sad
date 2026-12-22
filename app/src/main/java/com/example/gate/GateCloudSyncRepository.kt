package com.example.gate

import android.content.Context
import android.net.Uri
import android.util.Log
import com.aistudio.kapikluska.kf5f.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.util.Collections

private const val MAX_PHOTO_DOWNLOAD_BYTES = 5L * 1024L * 1024L
private const val TOKEN_REFRESH_THROTTLE_MS = 5_000L

internal data class GateErrorClassification(
    val isPermissionDenied: Boolean,
    val requiresGoogleSignIn: Boolean,
    val userMessage: String
)

internal fun classifyGateFirestoreError(
    isPermissionDenied: Boolean,
    isAnonymous: Boolean,
    googleEmail: String?,
    source: String,
    rawMessage: String?,
    retryWaitSec: Long? = null
): GateErrorClassification {
    if (isPermissionDenied) {
        val retrySuffix = retryWaitSec?.let { " Ponawiam za ${it}s." } ?: ""
        return if (isAnonymous) {
            GateErrorClassification(
                isPermissionDenied = true,
                requiresGoogleSignIn = true,
                userMessage = "Brak uprawnień chmury ($source) dla sesji anonimowej — połącz konto Google lub kliknij PONÓW.$retrySuffix"
            )
        } else {
            val who = googleEmail?.takeIf { it.isNotBlank() } ?: "aktywnej sesji"
            GateErrorClassification(
                isPermissionDenied = true,
                requiresGoogleSignIn = false,
                userMessage = "Brak uprawnień Firestore ($source) dla $who — sprawdź konto lub kliknij PONÓW.$retrySuffix"
            )
        }
    }
    val detail = rawMessage?.takeIf { it.isNotBlank() }?.take(80) ?: "błąd sieci"
    val msg = if (retryWaitSec != null) {
        "Nasłuch $source przerwany; ponawiam za ${retryWaitSec}s ($detail)."
    } else {
        "Błąd synchronizacji chmury ($source): $detail"
    }
    return GateErrorClassification(
        isPermissionDenied = false,
        requiresGoogleSignIn = false,
        userMessage = msg
    )
}

class GateCloudSyncRepository(context: Context) {
    private val appContext = context.applicationContext
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val firestore: FirebaseFirestore
        get() = com.example.data.FirestoreDatabaseProvider.getDatabase(appContext)
    private val storage: FirebaseStorage = FirebaseStorage.getInstance()
    private val tokenRefreshMutex = Mutex()
    private val mergeMutex = Mutex()
    @Volatile
    private var lastTokenRefreshMs = 0L
    @Volatile
    private var wipeInProgress = false
    @Volatile
    private var wipeGeneration = 0L
    @Volatile
    private var auditClearGeneration = 0L

    /** True only when a verified Google Sign-In session is active. */
    fun hasAuthenticatedSession(): Boolean =
        com.example.data.DeviceAuthManager.isVerifiedGoogleUser(auth.currentUser)

    fun isAnonymousSession(): Boolean =
        auth.currentUser?.isAnonymous == true

    fun currentGoogleEmail(): String? =
        auth.currentUser?.takeIf { com.example.data.DeviceAuthManager.isVerifiedGoogleUser(it) }
            ?.email?.takeIf { it.isNotBlank() }

    fun currentAuthDiagnosticLabel(): String {
        val user = auth.currentUser ?: return "Wymagane logowanie Google"
        if (!com.example.data.DeviceAuthManager.isVerifiedGoogleUser(user)) {
            return if (user.isAnonymous) {
                "Sesja anonimowa zablokowana — zaloguj się kontem Google"
            } else {
                "Niezweryfikowana sesja — zaloguj się kontem Google"
            }
        }
        return "Konto Google: ${user.email ?: user.displayName ?: user.uid}"
    }

    private fun cloudIdentityLabel(user: com.google.firebase.auth.FirebaseUser?): String? {
        if (!com.example.data.DeviceAuthManager.isVerifiedGoogleUser(user)) return null
        return user?.email ?: user?.displayName ?: user?.uid
    }

    fun currentSignedInEmail(): String? = cloudIdentityLabel(auth.currentUser)

    fun authStateFlow(): Flow<String?> = callbackFlow {
        trySend(cloudIdentityLabel(auth.currentUser))
        val listener = FirebaseAuth.AuthStateListener { fa ->
            trySend(cloudIdentityLabel(fa.currentUser))
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    /**
     * Forces a Firebase ID token refresh (throttled across concurrent listeners) and retries full sync.
     */
    suspend fun refreshSessionAndSync(store: GateStore): GateResult<String> {
        refreshAuthTokenThrottled(force = true)
        return syncNow(store)
    }

    private fun isDeviceNetworkOnline(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        return com.example.data.readNetworkTransportInfo(cm).isOnline
    }

    private suspend fun refreshAuthTokenThrottled(force: Boolean = false): Boolean {
        val user = auth.currentUser ?: return false
        if (!com.example.data.DeviceAuthManager.isVerifiedGoogleUser(user)) return false
        return tokenRefreshMutex.withLock {
            val now = System.currentTimeMillis()
            if (!force && now - lastTokenRefreshMs < TOKEN_REFRESH_THROTTLE_MS) {
                return@withLock false
            }
            val outcome = com.example.data.DeviceAuthManager.verifyOrInvalidateSessionOnPermissionDenied(
                isNetworkOnline = isDeviceNetworkOnline()
            )
            if (outcome.refreshedValid) {
                lastTokenRefreshMs = System.currentTimeMillis()
                true
            } else {
                false
            }
        }
    }

    /**
     * Pushes pending local outbox changes and photos to Firestore/Storage without full collection re-reads.
     * Ideal while [observeRealtimeUpdates] is active for instant cross-device propagation.
     */
    suspend fun flushOutboxAndPhotos(store: GateStore): GateResult<String> = withContext(Dispatchers.IO) {
        val user = auth.currentUser
        if (!com.example.data.DeviceAuthManager.isVerifiedGoogleUser(user) || user == null) {
            return@withContext GateResult.Error("Wymagane zalogowanie kontem Google — dane GATE zostały bezpiecznie zapisane lokalnie.")
        }
        val uid = user.uid
        try {
            val (pushedOps, uploadedPhotos, photoWarnings) = pushOutboxAndPhotosInternal(store, uid)
            val summaryMsg = buildString {
                append("Wysłano do chmury LIVE (operacje: $pushedOps")
                if (uploadedPhotos > 0) append(", zdjęcia: +$uploadedPhotos")
                if (photoWarnings > 0) append(", błędy zdjęć: $photoWarnings")
                append(")")
            }
            GateResult.Success(summaryMsg)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "PUSH_OUTBOX", "gate_*")
            val firestoreEx = findFirestoreException(e)
            val isPermDenied = firestoreEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            if (isPermDenied) {
                val recovery = com.example.data.DeviceAuthManager.verifyOrInvalidateSessionOnPermissionDenied(
                    isNetworkOnline = isDeviceNetworkOnline()
                )
                if (recovery.sessionInvalidated && !recovery.diagnosticMessage.isNullOrBlank()) {
                    return@withContext GateResult.Error(recovery.diagnosticMessage)
                }
            }
            val classified = classifyGateFirestoreError(
                isPermissionDenied = isPermDenied,
                isAnonymous = isAnonymousSession(),
                googleEmail = currentGoogleEmail(),
                source = "outbox",
                rawMessage = e.message
            )
            GateResult.Error(classified.userMessage)
        }
    }

    /**
     * Subscribes to all 8 GATE Firestore collections in real time via first-party Query.snapshots().
     * Never attaches listeners without Firebase Auth; anonymous warehouse sessions are valid.
     * Re-merges cached child collections whenever parent deliveries/dispatches update so FK
     * constraints never drop rows on out-of-order initial snapshots.
     */
    fun observeRealtimeUpdates(store: GateStore): Flow<GateRealtimeUpdate> {
        val allSources = listOf(
            COL_DELIVERIES,
            COL_DISPATCHES,
            COL_UNITS,
            COL_DISPATCH_UNITS,
            COL_PHOTOS,
            COL_TRANSPORTS,
            COL_AUDIT,
            COL_REOPEN
        )
        if (!hasAuthenticatedSession()) {
            return flowOf(
                GateRealtimeUpdate(
                    isConnected = false,
                    source = "auth",
                    errorMessage = null,
                    confirmedSourcesCount = 0,
                    expectedSourcesCount = allSources.size,
                    hasPendingWrites = false,
                    sourceStates = allSources.associateWith { com.example.data.SnapshotHealthState.OFFLINE }
                )
            )
        }

        val healthMutex = Mutex()
        val healthySources = mutableSetOf<String>()
        val sourcePendingMap = mutableMapOf<String, Boolean>()
        val sourceStateMap = allSources.associateWith { com.example.data.SnapshotHealthState.CONNECTING }.toMutableMap()
        val expectedSources = allSources.size

        data class GateHealthSnapshot(
            val allHealthy: Boolean,
            val confirmedCount: Int,
            val anyPendingWrites: Boolean,
            val states: Map<String, com.example.data.SnapshotHealthState>
        )

        suspend fun updateSourceHealth(
            source: String,
            serverConfirmed: Boolean,
            hasPendingWrites: Boolean = false,
            explicitState: com.example.data.SnapshotHealthState? = null
        ): GateHealthSnapshot = healthMutex.withLock {
            if (serverConfirmed) {
                healthySources.add(source)
            } else {
                healthySources.remove(source)
            }
            sourcePendingMap[source] = hasPendingWrites
            if (source in sourceStateMap) {
                sourceStateMap[source] = explicitState ?: if (serverConfirmed) {
                    com.example.data.SnapshotHealthState.SERVER_LIVE
                } else {
                    com.example.data.SnapshotHealthState.CACHE_ONLY
                }
            }
            GateHealthSnapshot(
                allHealthy = healthySources.size == expectedSources,
                confirmedCount = healthySources.size,
                anyPendingWrites = sourcePendingMap.values.any { it },
                states = sourceStateMap.toMap()
            )
        }

        suspend fun currentHealthSnapshot(): GateHealthSnapshot = healthMutex.withLock {
            GateHealthSnapshot(
                allHealthy = healthySources.size == expectedSources,
                confirmedCount = healthySources.size,
                anyPendingWrites = sourcePendingMap.values.any { it },
                states = sourceStateMap.toMap()
            )
        }

        var cachedUnits: List<GateUnit> = emptyList()
        var cachedDispatchUnits: List<Triple<String, String, Long?>> = emptyList()
        var cachedPhotos: List<GatePhoto> = emptyList()

        var deliveriesPruneAllowed = false
        var dispatchesPruneAllowed = false
        var unitsPruneAllowed = false
        var dispatchUnitsPruneAllowed = false
        var photosPruneAllowed = false
        var auditPruneAllowed = false
        var reopenPruneAllowed = false

        var lastDeliveries: List<GateDelivery>? = null
        var lastDispatches: List<GateDispatch>? = null
        var lastUnits: List<GateUnit>? = null
        var lastDispatchUnits: List<Triple<String, String, Long?>>? = null
        var lastPhotos: List<GatePhoto>? = null
        var lastTransports: List<GateTransportVisit>? = null
        var lastAudit: List<GateAuditEvent>? = null
        var lastReopen: List<GateDispatchReopenEvent>? = null

        val deliveriesFlow = firestore.collection(COL_DELIVERIES).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val wipeEpochAtEmit = wipeGeneration
            val remoteDeliveries = snap.documents.mapNotNull(GateFirestoreMapper::docToDelivery)
            val allowPrune = !snap.metadata.isFromCache && !snap.metadata.hasPendingWrites()
            val changed = !wipeInProgress && (lastDeliveries == null || remoteDeliveries != lastDeliveries || (allowPrune && !deliveriesPruneAllowed))
            var dbChanged = false
            if (changed) {
                mergeMutex.withLock {
                    if (!wipeInProgress && wipeEpochAtEmit == wipeGeneration) {
                        deliveriesPruneAllowed = allowPrune
                        dbChanged = store.mergeRemoteDeliveries(remoteDeliveries, allowPrune = allowPrune)
                        lastDeliveries = remoteDeliveries
                        if (cachedUnits.isNotEmpty() || unitsPruneAllowed) {
                            dbChanged = store.mergeRemoteUnits(cachedUnits, allowPrune = unitsPruneAllowed) || dbChanged
                        }
                        if (cachedDispatchUnits.isNotEmpty() || dispatchUnitsPruneAllowed) {
                            dbChanged = store.mergeRemoteDispatchUnits(cachedDispatchUnits, allowPrune = dispatchUnitsPruneAllowed) || dbChanged
                        }
                        if (cachedPhotos.isNotEmpty() || photosPruneAllowed) {
                            dbChanged = store.mergeRemotePhotos(cachedPhotos, allowPrune = photosPruneAllowed) || dbChanged
                        }
                    }
                }
            }
            val meaningfulChange = !wipeInProgress && wipeEpochAtEmit == wipeGeneration &&
                (dbChanged || (lastDeliveries != null && remoteDeliveries != lastDeliveries))
            val health = updateSourceHealth(COL_DELIVERIES, !snap.metadata.isFromCache, snap.metadata.hasPendingWrites())
            GateRealtimeUpdate(
                isConnected = health.allHealthy,
                source = COL_DELIVERIES,
                errorMessage = null,
                dataChanged = meaningfulChange,
                confirmedSourcesCount = health.confirmedCount,
                expectedSourcesCount = expectedSources,
                hasPendingWrites = health.anyPendingWrites,
                sourceStates = health.states
            )
        }

        val dispatchesFlow = firestore.collection(COL_DISPATCHES).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val wipeEpochAtEmit = wipeGeneration
            val remoteDispatches = snap.documents.mapNotNull(GateFirestoreMapper::docToDispatch)
            val allowPrune = !snap.metadata.isFromCache && !snap.metadata.hasPendingWrites()
            val changed = !wipeInProgress && (lastDispatches == null || remoteDispatches != lastDispatches || (allowPrune && !dispatchesPruneAllowed))
            var dbChanged = false
            if (changed) {
                mergeMutex.withLock {
                    if (!wipeInProgress && wipeEpochAtEmit == wipeGeneration) {
                        dispatchesPruneAllowed = allowPrune
                        dbChanged = store.mergeRemoteDispatches(remoteDispatches, allowPrune = allowPrune)
                        lastDispatches = remoteDispatches
                        if (cachedDispatchUnits.isNotEmpty() || dispatchUnitsPruneAllowed) {
                            dbChanged = store.mergeRemoteDispatchUnits(cachedDispatchUnits, allowPrune = dispatchUnitsPruneAllowed) || dbChanged
                        }
                    }
                }
            }
            val meaningfulChange = !wipeInProgress && wipeEpochAtEmit == wipeGeneration &&
                (dbChanged || (lastDispatches != null && remoteDispatches != lastDispatches))
            val health = updateSourceHealth(COL_DISPATCHES, !snap.metadata.isFromCache, snap.metadata.hasPendingWrites())
            GateRealtimeUpdate(
                isConnected = health.allHealthy,
                source = COL_DISPATCHES,
                errorMessage = null,
                dataChanged = meaningfulChange,
                confirmedSourcesCount = health.confirmedCount,
                expectedSourcesCount = expectedSources,
                hasPendingWrites = health.anyPendingWrites,
                sourceStates = health.states
            )
        }

        val unitsFlow = firestore.collection(COL_UNITS).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val wipeEpochAtEmit = wipeGeneration
            val remoteUnits = snap.documents.mapNotNull(GateFirestoreMapper::docToUnit)
            val allowPrune = !snap.metadata.isFromCache && !snap.metadata.hasPendingWrites()
            val changed = !wipeInProgress && (lastUnits == null || remoteUnits != lastUnits || (allowPrune && !unitsPruneAllowed))
            var dbChanged = false
            if (changed) {
                mergeMutex.withLock {
                    if (!wipeInProgress && wipeEpochAtEmit == wipeGeneration) {
                        unitsPruneAllowed = allowPrune
                        cachedUnits = remoteUnits
                        dbChanged = store.mergeRemoteUnits(remoteUnits, allowPrune = allowPrune)
                        lastUnits = remoteUnits
                        if (cachedDispatchUnits.isNotEmpty() || dispatchUnitsPruneAllowed) {
                            dbChanged = store.mergeRemoteDispatchUnits(cachedDispatchUnits, allowPrune = dispatchUnitsPruneAllowed) || dbChanged
                        }
                        val prevDeliveries = lastDeliveries
                        if (allowPrune && deliveriesPruneAllowed && prevDeliveries != null) {
                            dbChanged = store.mergeRemoteDeliveries(prevDeliveries, allowPrune = true) || dbChanged
                        }
                    }
                }
            }
            val meaningfulChange = !wipeInProgress && wipeEpochAtEmit == wipeGeneration &&
                (dbChanged || (lastUnits != null && remoteUnits != lastUnits))
            val health = updateSourceHealth(COL_UNITS, !snap.metadata.isFromCache, snap.metadata.hasPendingWrites())
            GateRealtimeUpdate(
                isConnected = health.allHealthy,
                source = COL_UNITS,
                errorMessage = null,
                dataChanged = meaningfulChange,
                confirmedSourcesCount = health.confirmedCount,
                expectedSourcesCount = expectedSources,
                hasPendingWrites = health.anyPendingWrites,
                sourceStates = health.states
            )
        }

        val dispatchUnitsFlow = firestore.collection(COL_DISPATCH_UNITS).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val wipeEpochAtEmit = wipeGeneration
            val remoteDispatchUnits = snap.documents.mapNotNull(GateFirestoreMapper::docToDispatchUnit)
            val allowPrune = !snap.metadata.isFromCache && !snap.metadata.hasPendingWrites()
            val changed = !wipeInProgress && (lastDispatchUnits == null || remoteDispatchUnits != lastDispatchUnits || (allowPrune && !dispatchUnitsPruneAllowed))
            var dbChanged = false
            if (changed) {
                mergeMutex.withLock {
                    if (!wipeInProgress && wipeEpochAtEmit == wipeGeneration) {
                        dispatchUnitsPruneAllowed = allowPrune
                        cachedDispatchUnits = remoteDispatchUnits
                        dbChanged = store.mergeRemoteDispatchUnits(remoteDispatchUnits, allowPrune = allowPrune)
                        lastDispatchUnits = remoteDispatchUnits
                        val prevUnits = lastUnits
                        if (allowPrune && unitsPruneAllowed && prevUnits != null) {
                            dbChanged = store.mergeRemoteUnits(prevUnits, allowPrune = true) || dbChanged
                        }
                        val prevDispatches = lastDispatches
                        if (allowPrune && dispatchesPruneAllowed && prevDispatches != null) {
                            dbChanged = store.mergeRemoteDispatches(prevDispatches, allowPrune = true) || dbChanged
                        }
                    }
                }
            }
            val meaningfulChange = !wipeInProgress && wipeEpochAtEmit == wipeGeneration &&
                (dbChanged || (lastDispatchUnits != null && remoteDispatchUnits != lastDispatchUnits))
            val health = updateSourceHealth(COL_DISPATCH_UNITS, !snap.metadata.isFromCache, snap.metadata.hasPendingWrites())
            GateRealtimeUpdate(
                isConnected = health.allHealthy,
                source = COL_DISPATCH_UNITS,
                errorMessage = null,
                dataChanged = meaningfulChange,
                confirmedSourcesCount = health.confirmedCount,
                expectedSourcesCount = expectedSources,
                hasPendingWrites = health.anyPendingWrites,
                sourceStates = health.states
            )
        }

        val photosFlow = firestore.collection(COL_PHOTOS).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val wipeEpochAtEmit = wipeGeneration
            val remotePhotos = snap.documents.mapNotNull(GateFirestoreMapper::docToPhoto)
            val allowPrune = !snap.metadata.isFromCache && !snap.metadata.hasPendingWrites()
            val changed = !wipeInProgress && (lastPhotos == null || remotePhotos != lastPhotos || (allowPrune && !photosPruneAllowed))
            var dbChanged = false
            if (changed) {
                mergeMutex.withLock {
                    if (!wipeInProgress && wipeEpochAtEmit == wipeGeneration) {
                        photosPruneAllowed = allowPrune
                        cachedPhotos = remotePhotos
                        dbChanged = store.mergeRemotePhotos(remotePhotos, allowPrune = allowPrune)
                        lastPhotos = remotePhotos
                        val prevDeliveries = lastDeliveries
                        if (allowPrune && deliveriesPruneAllowed && prevDeliveries != null) {
                            dbChanged = store.mergeRemoteDeliveries(prevDeliveries, allowPrune = true) || dbChanged
                        }
                    }
                }
            }
            val meaningfulChange = !wipeInProgress && wipeEpochAtEmit == wipeGeneration &&
                (dbChanged || (lastPhotos != null && remotePhotos != lastPhotos))
            val health = updateSourceHealth(COL_PHOTOS, !snap.metadata.isFromCache, snap.metadata.hasPendingWrites())
            GateRealtimeUpdate(
                isConnected = health.allHealthy,
                source = COL_PHOTOS,
                errorMessage = null,
                dataChanged = meaningfulChange,
                confirmedSourcesCount = health.confirmedCount,
                expectedSourcesCount = expectedSources,
                hasPendingWrites = health.anyPendingWrites,
                sourceStates = health.states
            )
        }

        val transportsFlow = firestore.collection(COL_TRANSPORTS).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val wipeEpochAtEmit = wipeGeneration
            val remoteTransports = snap.documents.mapNotNull(GateFirestoreMapper::docToTransport)
            val allowPrune = !snap.metadata.isFromCache && !snap.metadata.hasPendingWrites()
            val changed = !wipeInProgress && (lastTransports == null || remoteTransports != lastTransports || allowPrune)
            var dbChanged = false
            if (changed) {
                mergeMutex.withLock {
                    if (!wipeInProgress && wipeEpochAtEmit == wipeGeneration) {
                        dbChanged = store.mergeRemoteTransports(remoteTransports, allowPrune = allowPrune)
                        lastTransports = remoteTransports
                    }
                }
            }
            val meaningfulChange = !wipeInProgress && wipeEpochAtEmit == wipeGeneration &&
                (dbChanged || (lastTransports != null && remoteTransports != lastTransports))
            val health = updateSourceHealth(COL_TRANSPORTS, !snap.metadata.isFromCache, snap.metadata.hasPendingWrites())
            GateRealtimeUpdate(
                isConnected = health.allHealthy,
                source = COL_TRANSPORTS,
                errorMessage = null,
                dataChanged = meaningfulChange,
                confirmedSourcesCount = health.confirmedCount,
                expectedSourcesCount = expectedSources,
                hasPendingWrites = health.anyPendingWrites,
                sourceStates = health.states
            )
        }

        val auditFlow = firestore.collection(COL_AUDIT).limit(200).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val wipeEpochAtEmit = wipeGeneration
            val auditEpochAtEmit = auditClearGeneration
            val remoteAudit = snap.documents.mapNotNull(GateFirestoreMapper::docToAudit)
            val allowPrune = !snap.metadata.isFromCache && !snap.metadata.hasPendingWrites() && snap.documents.size < 200
            val changed = !wipeInProgress && (lastAudit == null || remoteAudit != lastAudit || (allowPrune && !auditPruneAllowed))
            var dbChanged = false
            if (changed) {
                mergeMutex.withLock {
                    if (!wipeInProgress && wipeEpochAtEmit == wipeGeneration && auditEpochAtEmit == auditClearGeneration) {
                        auditPruneAllowed = allowPrune
                        dbChanged = store.mergeRemoteAudit(remoteAudit, allowPrune = allowPrune)
                        lastAudit = remoteAudit
                    }
                }
            }
            val meaningfulChange = !wipeInProgress && wipeEpochAtEmit == wipeGeneration && auditEpochAtEmit == auditClearGeneration &&
                (dbChanged || (lastAudit == null && remoteAudit.isNotEmpty()) || (lastAudit != null && remoteAudit != lastAudit))
            val health = updateSourceHealth(COL_AUDIT, !snap.metadata.isFromCache, snap.metadata.hasPendingWrites())
            GateRealtimeUpdate(
                isConnected = health.allHealthy,
                source = COL_AUDIT,
                errorMessage = null,
                dataChanged = meaningfulChange,
                confirmedSourcesCount = health.confirmedCount,
                expectedSourcesCount = expectedSources,
                hasPendingWrites = health.anyPendingWrites,
                sourceStates = health.states
            )
        }

        val reopenFlow = firestore.collection(COL_REOPEN).limit(100).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val wipeEpochAtEmit = wipeGeneration
            val remoteReopen = snap.documents.mapNotNull(GateFirestoreMapper::docToReopen)
            val allowPrune = !snap.metadata.isFromCache && !snap.metadata.hasPendingWrites() && snap.documents.size < 100
            val changed = !wipeInProgress && (lastReopen == null || remoteReopen != lastReopen || (allowPrune && !reopenPruneAllowed))
            var dbChanged = false
            if (changed) {
                mergeMutex.withLock {
                    if (!wipeInProgress && wipeEpochAtEmit == wipeGeneration) {
                        reopenPruneAllowed = allowPrune
                        dbChanged = store.mergeRemoteReopenHistory(remoteReopen, allowPrune = allowPrune)
                        lastReopen = remoteReopen
                    }
                }
            }
            val meaningfulChange = !wipeInProgress && wipeEpochAtEmit == wipeGeneration &&
                (dbChanged || (lastReopen == null && remoteReopen.isNotEmpty()) || (lastReopen != null && remoteReopen != lastReopen))
            val health = updateSourceHealth(COL_REOPEN, !snap.metadata.isFromCache, snap.metadata.hasPendingWrites())
            GateRealtimeUpdate(
                isConnected = health.allHealthy,
                source = COL_REOPEN,
                errorMessage = null,
                dataChanged = meaningfulChange,
                confirmedSourcesCount = health.confirmedCount,
                expectedSourcesCount = expectedSources,
                hasPendingWrites = health.anyPendingWrites,
                sourceStates = health.states
            )
        }

        val outboxRecoveryFlow = flow<GateRealtimeUpdate> {
            // Wake immediately when local outbox receives a write (180ms coalesce window),
            // with a short 6s fallback heartbeat if a previous attempt needs retry.
            while (currentCoroutineContext().isActive) {
                val triggered = withTimeoutOrNull(6_000L) {
                    store.outboxEvents.first()
                }
                if (triggered != null) {
                    // Drain brief burst of rapid scans before flushing
                    delay(180L)
                }
                if (!currentCoroutineContext().isActive) break
                if (wipeInProgress) continue
                val user = auth.currentUser
                if (com.example.data.DeviceAuthManager.isVerifiedGoogleUser(user) && user != null) {
                    try {
                        val (pushedOps, uploadedPhotos, _) = pushOutboxAndPhotosInternal(store, user.uid)
                        if (pushedOps > 0 || uploadedPhotos > 0) {
                            val health = currentHealthSnapshot()
                            emit(
                                GateRealtimeUpdate(
                                    isConnected = health.allHealthy,
                                    source = "outbox_recovery",
                                    errorMessage = null,
                                    dataChanged = true,
                                    confirmedSourcesCount = health.confirmedCount,
                                    expectedSourcesCount = expectedSources,
                                    hasPendingWrites = health.anyPendingWrites,
                                    sourceStates = health.states
                                )
                            )
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        handleFirestoreError(error, "OUTBOX_RETRY", "gate_outbox")
                    }
                }
                if (triggered == null && !currentCoroutineContext().isActive) break
            }
        }

        suspend fun onSourceDisconnected(source: String, failedWithError: Boolean): GateRealtimeUpdate {
            val health = updateSourceHealth(
                source = source,
                serverConfirmed = false,
                hasPendingWrites = false,
                explicitState = if (failedWithError) {
                    com.example.data.SnapshotHealthState.ERROR
                } else {
                    com.example.data.SnapshotHealthState.CONNECTING
                }
            )
            return GateRealtimeUpdate(
                isConnected = health.allHealthy,
                source = source,
                errorMessage = null,
                dataChanged = false,
                confirmedSourcesCount = health.confirmedCount,
                expectedSourcesCount = expectedSources,
                hasPendingWrites = health.anyPendingWrites,
                sourceStates = health.states
            )
        }

        return merge(
            deliveriesFlow.keepRealtimeListener(COL_DELIVERIES) { failed -> onSourceDisconnected(COL_DELIVERIES, failed) },
            dispatchesFlow.keepRealtimeListener(COL_DISPATCHES) { failed -> onSourceDisconnected(COL_DISPATCHES, failed) },
            unitsFlow.keepRealtimeListener(COL_UNITS) { failed -> onSourceDisconnected(COL_UNITS, failed) },
            dispatchUnitsFlow.keepRealtimeListener(COL_DISPATCH_UNITS) { failed -> onSourceDisconnected(COL_DISPATCH_UNITS, failed) },
            photosFlow.keepRealtimeListener(COL_PHOTOS) { failed -> onSourceDisconnected(COL_PHOTOS, failed) },
            transportsFlow.keepRealtimeListener(COL_TRANSPORTS) { failed -> onSourceDisconnected(COL_TRANSPORTS, failed) },
            auditFlow.keepRealtimeListener(COL_AUDIT) { failed -> onSourceDisconnected(COL_AUDIT, failed) },
            reopenFlow.keepRealtimeListener(COL_REOPEN) { failed -> onSourceDisconnected(COL_REOPEN, failed) },
            outboxRecoveryFlow
        ).flowOn(Dispatchers.IO)

    }

    /**
     * Reconnects a single GATE collection without cancelling sibling listeners.
     * Refreshes Firebase Auth ID tokens once on PERMISSION_DENIED before backing off.
     */
    private fun Flow<GateRealtimeUpdate>.keepRealtimeListener(
        source: String,
        markDisconnected: suspend (failedWithError: Boolean) -> GateRealtimeUpdate
    ): Flow<GateRealtimeUpdate> = flow {
        val networkRetryDelaysMs = longArrayOf(1000L, 2500L, 5000L, 15000L)
        val permissionRetryDelaysMs = longArrayOf(8000L, 20000L, 45000L, 90000L)
        var retryAttempt = 0
        var tokenRefreshTriedAfterDeny = false

        while (currentCoroutineContext().isActive) {
            try {
                this@keepRealtimeListener.collect { update ->
                    emit(update)
                    if (update.sourceStates[source] == com.example.data.SnapshotHealthState.SERVER_LIVE) {
                        retryAttempt = 0
                        tokenRefreshTriedAfterDeny = false
                    }
                }
                if (!currentCoroutineContext().isActive) break

                val snapshot = markDisconnected(false)
                val waitMs = networkRetryDelaysMs[minOf(retryAttempt, networkRetryDelaysMs.lastIndex)]
                retryAttempt++
                emit(
                    snapshot.copy(
                        source = "$source-reopen",
                        errorMessage = "Nasłuch $source zakończył się; ponawiam za ${waitMs / 1000}s.",
                        dataChanged = false
                    )
                )
                delay(waitMs)
            } catch (throwable: Throwable) {
                val firestoreEx = findFirestoreException(throwable)
                if (throwable is CancellationException && firestoreEx == null) throw throwable
                val handled = firestoreEx ?: (throwable as? Exception ?: Exception(throwable.message, throwable))
                val isPermissionDenied = firestoreEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                var sessionInvalidatedMsg: String? = null
                if (isPermissionDenied) {
                    val outcome = com.example.data.DeviceAuthManager.verifyOrInvalidateSessionOnPermissionDenied(
                        isNetworkOnline = isDeviceNetworkOnline()
                    )
                    if (outcome.refreshedValid && !tokenRefreshTriedAfterDeny) {
                        tokenRefreshTriedAfterDeny = true
                        continue
                    }
                    if (outcome.sessionInvalidated) {
                        sessionInvalidatedMsg = outcome.diagnosticMessage
                    }
                }

                val snapshot = markDisconnected(true)
                if (sessionInvalidatedMsg != null) {
                    handleFirestoreError(handled, "REALTIME_LISTEN_AUTH", source)
                    emit(
                        snapshot.copy(
                            source = "$source-auth",
                            errorMessage = sessionInvalidatedMsg,
                            dataChanged = false,
                            isPermissionDenied = true,
                            requiresGoogleSignIn = true
                        )
                    )
                    break
                }

                val schedule = if (isPermissionDenied) permissionRetryDelaysMs else networkRetryDelaysMs
                val waitMs = schedule[minOf(retryAttempt, schedule.lastIndex)]
                retryAttempt++
                handleFirestoreError(handled, "REALTIME_LISTEN", source)
                val classified = classifyGateFirestoreError(
                    isPermissionDenied = isPermissionDenied,
                    isAnonymous = isAnonymousSession(),
                    googleEmail = currentGoogleEmail(),
                    source = source,
                    rawMessage = handled.localizedMessage,
                    retryWaitSec = waitMs / 1000L
                )
                emit(
                    snapshot.copy(
                        source = "$source-reconnect",
                        errorMessage = classified.userMessage,
                        dataChanged = false,
                        isPermissionDenied = classified.isPermissionDenied,
                        requiresGoogleSignIn = classified.requiresGoogleSignIn
                    )
                )
                delay(waitMs)
            }
        }
    }
    private fun findFirestoreException(throwable: Throwable?): FirebaseFirestoreException? {
        var cursor: Throwable? = throwable
        while (cursor != null) {
            if (cursor is FirebaseFirestoreException) return cursor
            cursor = cursor.cause
        }
        return null
    }

    private suspend fun pushOutboxAndPhotosInternal(
        store: GateStore,
        uid: String
    ): Triple<Int, Int, Int> {
        var pushedOps = 0
        var uploadedPhotos = 0
        var photoWarnings = 0

        // 1. Coalesce outbox items by (entityType, entityId), keeping the latest operation per document
        // and recording superseded outbox IDs so they are cleared in one SQLite transaction.
        val rawOutboxItems = store.listPendingOutbox(400)
        val doneIds = Collections.synchronizedList(mutableListOf<String>())
        val latestByKey = LinkedHashMap<String, GateOutboxItem>()
        for (item in rawOutboxItems) {
            val key = "${item.entityType}/${item.entityId}"
            val prev = latestByKey.put(key, item)
            if (prev != null) {
                doneIds.add(prev.id)
            }
        }
        val coalescedItems = latestByKey.values.toList()

        // Ordered dependency phases preserve Firestore referential integrity while allowing high concurrency
        val phase1Parents = coalescedItems.filter {
            it.operation != GateStore.OP_DELETE && (
                it.entityType == GateStore.ENTITY_DELIVERY ||
                    it.entityType == GateStore.ENTITY_DISPATCH ||
                    it.entityType == GateStore.ENTITY_TRANSPORT ||
                    it.entityType == "driver"
                )
        }
        val phase2Children = coalescedItems.filter {
            it.operation != GateStore.OP_DELETE && (
                it.entityType == GateStore.ENTITY_UNIT ||
                    it.entityType == GateStore.ENTITY_DISPATCH_UNIT ||
                    it.entityType == GateStore.ENTITY_PHOTO ||
                    it.entityType == GateStore.ENTITY_REOPEN
                )
        }
        val phase3AuditUpserts = coalescedItems.filter {
            it.operation != GateStore.OP_DELETE && it.entityType == GateStore.ENTITY_AUDIT
        }
        val phase4Deletes = coalescedItems.filter { it.operation == GateStore.OP_DELETE }

        val opSemaphore = Semaphore(6)
        suspend fun runPhaseParallel(items: List<GateOutboxItem>) {
            if (items.isEmpty()) return
            coroutineScope {
                items.map { item ->
                    async {
                        opSemaphore.withPermit {
                            try {
                                pushOutboxItem(store, item, uid)
                                doneIds.add(item.id)
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                handleFirestoreError(e, item.operation, "${item.entityType}/${item.entityId}")
                                store.markOutboxFailed(item.id, e.message ?: "Błąd synchronizacji")
                            }
                        }
                    }
                }.forEach { it.await() }
            }
        }

        runPhaseParallel(phase1Parents)
        runPhaseParallel(phase2Children)

        // Audit upserts are append-only UUID docs -> send in Firestore WriteBatch chunks (up to 400 ops/commit)
        if (phase3AuditUpserts.isNotEmpty()) {
            val auditById = runCatching { store.listAudit(1000).associateBy { it.id } }.getOrDefault(emptyMap())
            phase3AuditUpserts.chunked(400).forEach { chunk ->
                val batch = firestore.batch()
                val batchIds = mutableListOf<String>()
                chunk.forEach { item ->
                    val ev = auditById[item.entityId]
                    if (ev == null) {
                        batchIds.add(item.id)
                    } else {
                        val docRef = firestore.collection(COL_AUDIT).document(item.entityId)
                        val data = buildMap<String, Any> {
                            ev.deliveryId?.trim()?.takeIf { it.isNotBlank() }?.let { put("deliveryId", it.take(140)) }
                            ev.unitCode?.trim()?.takeIf { it.isNotBlank() }?.let { put("unitCode", it.take(120)) }
                            put("action", ev.action.trim().ifBlank { "EVENT" }.take(80))
                            put("details", ev.details.trim().take(1000))
                            put("createdAt", ev.createdAt.coerceAtLeast(0L))
                            put("createdByUid", uid)
                            put("serverCreatedAt", FieldValue.serverTimestamp())
                        }
                        batch.set(docRef, data)
                        batchIds.add(item.id)
                    }
                }
                try {
                    batch.commit().await()
                    doneIds.addAll(batchIds)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    // Fallback to individual writes so one bad audit entry cannot stall the queue
                    runPhaseParallel(chunk)
                }
            }
        }

        runPhaseParallel(phase4Deletes)

        val uniqueDoneIds = doneIds.distinct()
        if (uniqueDoneIds.isNotEmpty()) {
            store.markOutboxBatchDone(uniqueDoneIds)
            pushedOps = uniqueDoneIds.size
        }

        // 2. Upload pending local JPEG photos concurrently (max 3 simultaneous uploads)
        val pendingPhotos = store.listPendingPhotoUploads()
        val photoSemaphore = Semaphore(3)
        if (pendingPhotos.isNotEmpty()) {
            val photoResults = coroutineScope {
                pendingPhotos.map { photo ->
                    async {
                        photoSemaphore.withPermit {
            val localFile = resolveGatePhotoFile(appContext, photo.relativePath) ?: return@withPermit Pair(0, 0)
            val targetPath = photo.storagePath?.takeIf { it.isNotBlank() }
                ?: buildGateStoragePath(photo.deliveryId, photo.id)
            try {
                store.updatePhotoSyncState(photo.id, GateSyncStatus.SYNCING, targetPath, photo.remoteUrl)
                val ref = storage.reference.child(targetPath)
                var uploaded = false
                try {
                    ref.putFile(Uri.fromFile(localFile)).await()
                    uploaded = true
                } catch (ce: CancellationException) {
                    throw ce
                } catch (stEx: Exception) {
                    handleFirestoreError(stEx, "UPLOAD_STORAGE", targetPath)
                }

                val downloadUrl = if (uploaded) {
                    runCatching { ref.downloadUrl.await().toString() }
                        .onFailure { if (it is CancellationException) throw it }
                        .getOrNull()
                } else null
                updateRemotePhotoSyncMetadata(photo, uid, targetPath, downloadUrl)

                // Also publish Base64 blob to Firestore so photos sync reliably even when Firebase Storage bucket is restricted or uninitialized
                val base64Content = readGatePhotoBase64(appContext, photo.relativePath)
                if (!base64Content.isNullOrBlank()) {
                    val blobDoc = mapOf<String, Any>(
                        "photoId" to photo.id,
                        "deliveryId" to photo.deliveryId,
                        "base64Data" to base64Content,
                        "sizeBytes" to localFile.length(),
                        "createdAt" to photo.createdAt,
                        "updatedAt" to System.currentTimeMillis(),
                        "createdByUid" to uid,
                        "updatedByUid" to uid,
                        "serverCreatedAt" to FieldValue.serverTimestamp(),
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                    runCatching {
                        firestore.collection("gate_photo_blobs").document(photo.id).set(blobDoc).await()
                    }.onFailure { if (it is CancellationException) throw it }
                }

                            store.updatePhotoSyncState(photo.id, GateSyncStatus.SYNCED, targetPath, downloadUrl)
                            Pair(1, 0)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            handleFirestoreError(e, "UPLOAD", targetPath)
                            store.updatePhotoSyncState(photo.id, GateSyncStatus.ERROR, targetPath, photo.remoteUrl)
                            Pair(0, 1)
                        }
                        }
                    }
                }.map { it.await() }
            }
            uploadedPhotos = photoResults.sumOf { it.first }
            photoWarnings = photoResults.sumOf { it.second }
        }

        return Triple(pushedOps, uploadedPhotos, photoWarnings)
    }

    suspend fun syncNow(store: GateStore): GateResult<String> = withContext(Dispatchers.IO) {
        val user = auth.currentUser
        if (!com.example.data.DeviceAuthManager.isVerifiedGoogleUser(user) || user == null) {
            return@withContext GateResult.Error("Wymagane zalogowanie kontem Google — nie można zsynchronizować danych GATE.")
        }
        val uid = user.uid

        try {
            val (pushedOps, uploadedPhotos, photoWarnings) = pushOutboxAndPhotosInternal(store, uid)

            val wipeEpochAtStart = wipeGeneration
            val auditEpochAtStart = auditClearGeneration

            // 3. Fetch all 8 collections in parallel, then merge parents before children so FK constraints always pass
            coroutineScope {
                val deliveriesDeferred = async { firestore.collection(COL_DELIVERIES).get().await() }
                val dispatchesDeferred = async { firestore.collection(COL_DISPATCHES).get().await() }
                val unitsDeferred = async { firestore.collection(COL_UNITS).get().await() }
                val dispatchUnitsDeferred = async { firestore.collection(COL_DISPATCH_UNITS).get().await() }
                val photosDeferred = async { firestore.collection(COL_PHOTOS).get().await() }
                val auditDeferred = async { firestore.collection(COL_AUDIT).limit(200).get().await() }
                val reopenDeferred = async { firestore.collection(COL_REOPEN).limit(100).get().await() }
                val transportsDeferred = async { firestore.collection(COL_TRANSPORTS).get().await() }

                val remoteDeliveries = deliveriesDeferred.await().documents.mapNotNull(GateFirestoreMapper::docToDelivery)
                val remoteDispatches = dispatchesDeferred.await().documents.mapNotNull(GateFirestoreMapper::docToDispatch)
                val remoteUnits = unitsDeferred.await().documents.mapNotNull(GateFirestoreMapper::docToUnit)
                val remoteDispatchUnits = dispatchUnitsDeferred.await().documents.mapNotNull(GateFirestoreMapper::docToDispatchUnit)
                val remotePhotos = photosDeferred.await().documents.mapNotNull(GateFirestoreMapper::docToPhoto)
                val remoteAudit = auditDeferred.await().documents.mapNotNull(GateFirestoreMapper::docToAudit)
                val remoteReopen = reopenDeferred.await().documents.mapNotNull(GateFirestoreMapper::docToReopen)
                val remoteTransports = transportsDeferred.await().documents.mapNotNull(GateFirestoreMapper::docToTransport)

                mergeMutex.withLock {
                    if (!wipeInProgress && wipeEpochAtStart == wipeGeneration) {
                        store.mergeRemoteDeliveries(remoteDeliveries, allowPrune = false)
                        store.mergeRemoteDispatches(remoteDispatches, allowPrune = false)
                        store.mergeRemoteDispatchUnits(remoteDispatchUnits, allowPrune = true)
                        store.mergeRemoteUnits(remoteUnits, allowPrune = true)
                        store.mergeRemotePhotos(remotePhotos, allowPrune = true)
                        store.mergeRemoteDeliveries(remoteDeliveries, allowPrune = true)
                        store.mergeRemoteDispatches(remoteDispatches, allowPrune = true)
                        if (auditEpochAtStart == auditClearGeneration) {
                            store.mergeRemoteAudit(remoteAudit, allowPrune = remoteAudit.size < 200)
                        }
                        store.mergeRemoteReopenHistory(remoteReopen, allowPrune = remoteReopen.size < 100)
                        store.mergeRemoteTransports(remoteTransports, allowPrune = true)
                    }
                }
            }

            val summaryMsg = buildString {
                append("Synchronizacja zakończona (wysłano: $pushedOps")
                if (uploadedPhotos > 0) append(", zdjęcia: +$uploadedPhotos")
                if (photoWarnings > 0) append(", błędy zdjęć Storage: $photoWarnings")
                append(")")
            }
            GateResult.Success(summaryMsg)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "SYNC", "gate_*")
            val firestoreEx = findFirestoreException(e)
            val isPermDenied = firestoreEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            if (isPermDenied) {
                val recovery = com.example.data.DeviceAuthManager.verifyOrInvalidateSessionOnPermissionDenied(
                    isNetworkOnline = isDeviceNetworkOnline()
                )
                if (recovery.sessionInvalidated && !recovery.diagnosticMessage.isNullOrBlank()) {
                    return@withContext GateResult.Error(recovery.diagnosticMessage)
                }
            }
            val classified = classifyGateFirestoreError(
                isPermissionDenied = isPermDenied,
                isAnonymous = isAnonymousSession(),
                googleEmail = currentGoogleEmail(),
                source = "gate_*",
                rawMessage = e.message
            )
            GateResult.Error(classified.userMessage)
        }
    }

    suspend fun ensurePhotoLocalFile(store: GateStore, photo: GatePhoto): File? = withContext(Dispatchers.IO) {
        resolveGatePhotoFile(appContext, photo.relativePath)?.let { return@withContext it }
        if (!hasAuthenticatedSession()) return@withContext null
        val storagePath = photo.storagePath?.takeIf { it.isNotBlank() }
            ?: buildGateStoragePath(photo.deliveryId, photo.id)
        
        // 1. Try Firebase Storage download
        val downloadedFile = runCatching {
            val bytes = storage.reference.child(storagePath).getBytes(MAX_PHOTO_DOWNLOAD_BYTES).await()
            saveDownloadedGatePhotoBytes(appContext, photo.relativePath, bytes)
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()

        if (downloadedFile != null) {
            store.updatePhotoSyncState(photo.id, GateSyncStatus.SYNCED, storagePath, photo.remoteUrl)
            return@withContext downloadedFile
        }

        // 2. Fallback to Firestore gate_photo_blobs Base64 document
        return@withContext try {
            val docSnap = firestore.collection("gate_photo_blobs").document(photo.id).get().await()
            val base64 = docSnap.getString("base64Data")
            if (!base64.isNullOrBlank()) {
                val saved = saveGatePhotoFromBase64(appContext, photo.relativePath, base64)
                if (saved != null) {
                    store.updatePhotoSyncState(photo.id, GateSyncStatus.SYNCED, storagePath, photo.remoteUrl)
                }
                saved
            } else null
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "DOWNLOAD_BLOB", photo.id)
            null
        }
    }

    suspend fun wipeAllRemoteAndLocalGateData(store: GateStore): GateResult<Pair<GateWipeSummary, Boolean>> = withContext(Dispatchers.IO) {
        val user = auth.currentUser
        val isOnline = isDeviceNetworkOnline()
        val hasVerifiedAuth = com.example.data.DeviceAuthManager.isVerifiedGoogleUser(user)
        if (!hasVerifiedAuth || !isOnline || user == null) {
            val summary = store.wipeAllGateData(queueCloudDeletes = true)
            clearAllGatePhotoFiles(appContext)
            return@withContext GateResult.Success(summary to false)
        }
        val uid = user.uid
        wipeInProgress = true
        try {
            mergeMutex.withLock {
                wipeGeneration++
                auditClearGeneration++
                deleteRemoteCollection(COL_DISPATCH_UNITS)
                deleteRemoteCollection(COL_REOPEN)
                val remoteStoragePaths = deleteRemotePhotosCollection()
                deleteRemoteUnitsCollection(uid)
                deleteRemoteCollection(COL_TRANSPORTS)
                deleteRemoteCollection(COL_DELIVERIES)
                deleteRemoteCollection(COL_DISPATCHES)
                deleteRemoteCollection(COL_AUDIT)

                val summary = store.wipeAllGateData(queueCloudDeletes = false)
                (remoteStoragePaths + summary.storagePaths).distinct().forEach { sp ->
                    runCatching { storage.reference.child(sp).delete().await() }
                        .onFailure { if (it is CancellationException) throw it }
                }
                clearAllGatePhotoFiles(appContext)
                GateResult.Success(summary to true)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "WIPE_ALL", "gate_*")
            val firestoreEx = findFirestoreException(e)
            val isPermDenied = firestoreEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            if (isPermDenied) {
                val recovery = com.example.data.DeviceAuthManager.verifyOrInvalidateSessionOnPermissionDenied(
                    isNetworkOnline = isDeviceNetworkOnline()
                )
                if (recovery.sessionInvalidated && !recovery.diagnosticMessage.isNullOrBlank()) {
                    return@withContext GateResult.Error(recovery.diagnosticMessage)
                }
            }
            val classified = classifyGateFirestoreError(
                isPermissionDenied = isPermDenied,
                isAnonymous = isAnonymousSession(),
                googleEmail = currentGoogleEmail(),
                source = "wipe_gate",
                rawMessage = e.message
            )
            GateResult.Error(classified.userMessage)
        } finally {
            wipeInProgress = false
        }
    }

    suspend fun clearAuditLogRemoteAndLocal(store: GateStore): GateResult<Pair<Int, Boolean>> = withContext(Dispatchers.IO) {
        val user = auth.currentUser
        val isOnline = isDeviceNetworkOnline()
        val hasVerifiedAuth = com.example.data.DeviceAuthManager.isVerifiedGoogleUser(user) && user != null
        if (!hasVerifiedAuth || !isOnline) {
            val ids = store.clearAuditLog(queueCloudDeletes = true)
            return@withContext GateResult.Success(ids.size to false)
        }
        try {
            mergeMutex.withLock {
                auditClearGeneration++
                val remoteDeleted = deleteRemoteCollection(COL_AUDIT)
                val localDeleted = store.clearAuditLog(queueCloudDeletes = false)
                GateResult.Success(maxOf(remoteDeleted, localDeleted.size) to true)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "CLEAR_AUDIT", COL_AUDIT)
            val firestoreEx = findFirestoreException(e)
            val isPermDenied = firestoreEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            if (isPermDenied) {
                val recovery = com.example.data.DeviceAuthManager.verifyOrInvalidateSessionOnPermissionDenied(
                    isNetworkOnline = isDeviceNetworkOnline()
                )
                if (recovery.sessionInvalidated && !recovery.diagnosticMessage.isNullOrBlank()) {
                    return@withContext GateResult.Error(recovery.diagnosticMessage)
                }
            }
            val classified = classifyGateFirestoreError(
                isPermissionDenied = isPermDenied,
                isAnonymous = isAnonymousSession(),
                googleEmail = currentGoogleEmail(),
                source = COL_AUDIT,
                rawMessage = e.message
            )
            GateResult.Error(classified.userMessage)
        }
    }

    private suspend fun deleteRemoteCollection(colName: String): Int {
        var totalDeleted = 0
        while (true) {
            val snap = firestore.collection(colName).limit(400).get().await()
            if (snap.isEmpty) break
            val batch = firestore.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            totalDeleted += snap.size()
            if (snap.size() < 400) break
        }
        return totalDeleted
    }

    private suspend fun deleteRemotePhotosCollection(): List<String> {
        val paths = mutableListOf<String>()
        while (true) {
            val snap = firestore.collection(COL_PHOTOS).limit(400).get().await()
            if (snap.isEmpty) break
            val batch = firestore.batch()
            snap.documents.forEach { doc ->
                doc.getString("storagePath")?.takeIf { it.isNotBlank() }?.let { paths += it }
                batch.delete(doc.reference)
            }
            batch.commit().await()
            if (snap.size() < 400) break
        }
        return paths
    }

    private suspend fun deleteRemoteUnitsCollection(uid: String): Int {
        var totalDeleted = 0
        while (true) {
            val snap = firestore.collection(COL_UNITS).limit(400).get().await()
            if (snap.isEmpty) break
            val deleteBatch = firestore.batch()
            snap.documents.forEach { deleteBatch.delete(it.reference) }
            try {
                deleteBatch.commit().await()
            } catch (e: Exception) {
                val firestoreEx = findFirestoreException(e)
                if (firestoreEx?.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
                // Non-admin operators cannot delete units unless state == IN_STAGING; reset non-staging units first.
                val nonStaging = snap.documents.filter { it.getString("state") != GateUnitState.IN_STAGING.name }
                if (nonStaging.isNotEmpty()) {
                    val resetBatch = firestore.batch()
                    val now = System.currentTimeMillis()
                    nonStaging.forEach { doc ->
                        resetBatch.update(
                            doc.reference,
                            mapOf(
                                "state" to GateUnitState.IN_STAGING.name,
                                "dispatchId" to FieldValue.delete(),
                                "blockedReason" to FieldValue.delete(),
                                "blockedAt" to FieldValue.delete(),
                                "updatedAt" to now,
                                "updatedByUid" to uid,
                                "serverUpdatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    resetBatch.commit().await()
                }
                val retryBatch = firestore.batch()
                snap.documents.forEach { retryBatch.delete(it.reference) }
                retryBatch.commit().await()
            }
            totalDeleted += snap.size()
            if (snap.size() < 400) break
        }
        return totalDeleted
    }

    private suspend fun pushOutboxItem(store: GateStore, item: GateOutboxItem, uid: String) {
        when (item.entityType) {
            GateStore.ENTITY_DELIVERY -> {
                val docRef = firestore.collection(COL_DELIVERIES).document(item.entityId)
                if (item.operation == GateStore.OP_DELETE) {
                    val existing = docRef.get().await()
                    if (existing.exists()) docRef.delete().await()
                    return
                }
                val delivery = store.getDeliveryById(item.entityId) ?: return
                val cleanOrigin = delivery.originKind.takeIf { it == "OBCE" || it == "PIERWOTNE" } ?: "PIERWOTNE"
                val cleanCir = delivery.cirStatus?.takeIf { it == "OK" || it == "IRREGULARITY" }
                val cleanRef = delivery.reference.trim().ifBlank { delivery.id }.take(120)
                val cleanSupplier = delivery.supplier.trim().take(200)
                val cleanPlannedUnits = delivery.plannedUnits.coerceIn(0, 100_000)
                val cleanGrossWeight = delivery.grossWeightKg?.takeIf { it.isFinite() && it >= 0.0 }
                val cleanAlley = delivery.alley.trim().ifBlank { "ML-10" }.take(100)
                val cleanNotes = delivery.notes.trim().take(1000)
                val cleanCreatedAt = delivery.createdAt.coerceAtLeast(0L)
                val cleanUpdatedAt = delivery.updatedAt.coerceAtLeast(0L)
                val cleanRamp = delivery.ramp?.trim()?.takeIf { it.isNotBlank() }?.take(50)
                val cleanAdrUn = delivery.adrUnCode?.trim()?.takeIf { it.isNotBlank() }?.take(20)
                val cleanAdrClass = delivery.adrClass?.trim()?.takeIf { it.isNotBlank() }?.take(20)
                val cleanAdrPack = delivery.adrPackingGroup?.trim()?.takeIf { it.isNotBlank() }?.take(20)
                val cleanAdrNotes = delivery.adrNotes.trim().take(500)
                val cleanSealNumbers = delivery.sealNumbers.trim().take(300)
                val cleanCirNotes = delivery.cirNotes.trim().take(1000)
                val cleanReportSentBy = delivery.reportSentBy?.trim()?.takeIf { it.isNotBlank() }?.take(140)
                val existing = docRef.get().await()
                if (!existing.exists()) {
                    val data = buildMap<String, Any> {
                        put("reference", cleanRef)
                        put("kind", delivery.kind.name)
                        put("supplier", cleanSupplier)
                        put("plannedUnits", cleanPlannedUnits)
                        cleanGrossWeight?.let { put("grossWeightKg", it) }
                        put("alley", cleanAlley)
                        put("notes", cleanNotes)
                        put("createdAt", cleanCreatedAt)
                        put("updatedAt", cleanUpdatedAt)
                        delivery.closedAt?.coerceAtLeast(0L)?.let { put("closedAt", it) }
                        cleanRamp?.let { put("ramp", it) }
                        delivery.arrivedAt?.coerceAtLeast(0L)?.let { put("arrivedAt", it) }
                        delivery.plannedAt?.coerceAtLeast(0L)?.let { put("plannedAt", it) }
                        delivery.slotStartTime?.coerceAtLeast(0L)?.let { put("slotStartTime", it) }
                        delivery.slotEndTime?.coerceAtLeast(0L)?.let { put("slotEndTime", it) }
                        put("principal", delivery.principal.trim().take(160))
                        put("bookingRef", delivery.bookingRef.trim().take(120))
                        put("fileHbl", delivery.fileHbl.trim().take(120))
                        put("shipper", delivery.shipper.trim().take(200))
                        put("consignee", delivery.consignee.trim().take(200))
                        put("etd", delivery.etd.trim().take(80))
                        put("originKind", cleanOrigin)
                        cleanAdrUn?.let { put("adrUnCode", it) }
                        cleanAdrClass?.let { put("adrClass", it) }
                        cleanAdrPack?.let { put("adrPackingGroup", it) }
                        put("adrNotes", cleanAdrNotes)
                        put("sealNumbers", cleanSealNumbers)
                        cleanCir?.let { put("cirStatus", it) }
                        put("cirNotes", cleanCirNotes)
                        delivery.reportSentAt?.coerceAtLeast(0L)?.let { put("reportSentAt", it) }
                        cleanReportSentBy?.let { put("reportSentBy", it) }
                        put("createdByUid", uid)
                        put("updatedByUid", uid)
                        put("serverCreatedAt", FieldValue.serverTimestamp())
                        put("serverUpdatedAt", FieldValue.serverTimestamp())
                    }
                    docRef.set(data).await()
                } else {
                    val updates = mapOf<String, Any>(
                        "reference" to cleanRef,
                        "kind" to delivery.kind.name,
                        "supplier" to cleanSupplier,
                        "plannedUnits" to cleanPlannedUnits,
                        "grossWeightKg" to (cleanGrossWeight ?: FieldValue.delete()),
                        "alley" to cleanAlley,
                        "notes" to cleanNotes,
                        "updatedAt" to cleanUpdatedAt,
                        "closedAt" to (delivery.closedAt?.coerceAtLeast(0L) ?: FieldValue.delete()),
                        "ramp" to (cleanRamp ?: FieldValue.delete()),
                        "arrivedAt" to (delivery.arrivedAt?.coerceAtLeast(0L) ?: FieldValue.delete()),
                        "plannedAt" to (delivery.plannedAt?.coerceAtLeast(0L) ?: FieldValue.delete()),
                        "slotStartTime" to (delivery.slotStartTime?.coerceAtLeast(0L) ?: FieldValue.delete()),
                        "slotEndTime" to (delivery.slotEndTime?.coerceAtLeast(0L) ?: FieldValue.delete()),
                        "principal" to delivery.principal.trim().take(160),
                        "bookingRef" to delivery.bookingRef.trim().take(120),
                        "fileHbl" to delivery.fileHbl.trim().take(120),
                        "shipper" to delivery.shipper.trim().take(200),
                        "consignee" to delivery.consignee.trim().take(200),
                        "etd" to delivery.etd.trim().take(80),
                        "originKind" to cleanOrigin,
                        "adrUnCode" to (cleanAdrUn ?: FieldValue.delete()),
                        "adrClass" to (cleanAdrClass ?: FieldValue.delete()),
                        "adrPackingGroup" to (cleanAdrPack ?: FieldValue.delete()),
                        "adrNotes" to cleanAdrNotes,
                        "sealNumbers" to cleanSealNumbers,
                        "cirStatus" to (cleanCir ?: FieldValue.delete()),
                        "cirNotes" to cleanCirNotes,
                        "reportSentAt" to (delivery.reportSentAt?.coerceAtLeast(0L) ?: FieldValue.delete()),
                        "reportSentBy" to (cleanReportSentBy ?: FieldValue.delete()),
                        "updatedByUid" to uid,
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.update(updates).await()
                }
            }

            GateStore.ENTITY_UNIT -> {
                val docRef = firestore.collection(COL_UNITS).document(item.entityId)
                if (item.operation == GateStore.OP_DELETE) {
                    val existing = docRef.get().await()
                    if (existing.exists()) {
                        try {
                            docRef.delete().await()
                        } catch (ex: FirebaseFirestoreException) {
                            if (ex.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw ex
                            docRef.update(
                                mapOf(
                                    "state" to GateUnitState.IN_STAGING.name,
                                    "dispatchId" to FieldValue.delete(),
                                    "blockedReason" to FieldValue.delete(),
                                    "blockedAt" to FieldValue.delete(),
                                    "updatedAt" to System.currentTimeMillis(),
                                    "updatedByUid" to uid,
                                    "serverUpdatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                            docRef.delete().await()
                        }
                    }
                    return
                }
                val unit = store.getUnitById(item.entityId) ?: return
                val cleanOrigin = unit.origin.takeIf { it == "OBCE" || it == "PIERWOTNE" } ?: "OBCE"
                val cleanDeliveryId = unit.deliveryId.trim().take(140)
                if (cleanDeliveryId.isBlank()) return
                val cleanExternalCode = unit.externalCode.trim().ifBlank { unit.id }.take(120)
                val cleanUnitType = unit.unitType.trim().ifBlank { "PALETA" }.take(60)
                val cleanPackageCount = unit.packageCount.coerceIn(1, 100000)
                val cleanLengthCm = unit.lengthCm?.takeIf { it.isFinite() && it > 0.0 }
                val cleanWidthCm = unit.widthCm?.takeIf { it.isFinite() && it > 0.0 }
                val cleanHeightCm = unit.heightCm?.takeIf { it.isFinite() && it > 0.0 }
                val cleanWeight = unit.grossWeightKg?.takeIf { it.isFinite() && it >= 0.0 }
                val cleanLocation = unit.location.trim().take(100)
                val cleanSeal = unit.sealNumber.trim().takeIf { it.isNotBlank() }?.take(120)
                val cleanCreatedBy = unit.createdBy.trim().take(140)
                val cleanDispatchId = unit.dispatchId?.trim()?.takeIf { it.isNotBlank() }?.take(140)
                val cleanBlockedReason = unit.blockedReason?.trim()?.take(300)
                val existing = docRef.get().await()
                if (!existing.exists()) {
                    val data = buildMap<String, Any> {
                        put("deliveryId", cleanDeliveryId)
                        put("externalCode", cleanExternalCode)
                        put("unitType", cleanUnitType)
                        cleanLengthCm?.let { put("lengthCm", it) }
                        cleanWidthCm?.let { put("widthCm", it) }
                        cleanHeightCm?.let { put("heightCm", it) }
                        put("state", unit.state.name)
                        cleanDispatchId?.let { put("dispatchId", it) }
                        cleanBlockedReason?.let { put("blockedReason", it) }
                        unit.blockedAt?.coerceAtLeast(0L)?.let { put("blockedAt", it) }
                        put("origin", cleanOrigin)
                        put("packageCount", cleanPackageCount)
                        cleanWeight?.let { put("grossWeightKg", it) }
                        put("location", cleanLocation)
                        cleanSeal?.let { put("sealNumber", it) }
                        put("createdBy", cleanCreatedBy)
                        put("createdAt", unit.createdAt.coerceAtLeast(0L))
                        put("updatedAt", unit.updatedAt.coerceAtLeast(0L))
                        put("createdByUid", uid)
                        put("updatedByUid", uid)
                        put("serverCreatedAt", FieldValue.serverTimestamp())
                        put("serverUpdatedAt", FieldValue.serverTimestamp())
                    }
                    docRef.set(data).await()
                } else {
                    val updates = mapOf<String, Any>(
                        "deliveryId" to cleanDeliveryId,
                        "externalCode" to cleanExternalCode,
                        "unitType" to cleanUnitType,
                        "lengthCm" to (cleanLengthCm ?: FieldValue.delete()),
                        "widthCm" to (cleanWidthCm ?: FieldValue.delete()),
                        "heightCm" to (cleanHeightCm ?: FieldValue.delete()),
                        "state" to unit.state.name,
                        "dispatchId" to (cleanDispatchId ?: FieldValue.delete()),
                        "blockedReason" to (cleanBlockedReason ?: FieldValue.delete()),
                        "blockedAt" to (unit.blockedAt?.coerceAtLeast(0L) ?: FieldValue.delete()),
                        "origin" to cleanOrigin,
                        "packageCount" to cleanPackageCount,
                        "grossWeightKg" to (cleanWeight ?: FieldValue.delete()),
                        "location" to cleanLocation,
                        "sealNumber" to (cleanSeal ?: FieldValue.delete()),
                        "createdBy" to cleanCreatedBy,
                        "updatedAt" to unit.updatedAt.coerceAtLeast(0L),
                        "updatedByUid" to uid,
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.update(updates).await()
                }
            }

            GateStore.ENTITY_DISPATCH -> {
                val docRef = firestore.collection(COL_DISPATCHES).document(item.entityId)
                if (item.operation == GateStore.OP_DELETE) {
                    val existing = docRef.get().await()
                    if (existing.exists()) docRef.delete().await()
                    return
                }
                val dispatch = store.getDispatchById(item.entityId) ?: return
                val cleanRef = dispatch.reference.trim().ifBlank { dispatch.id }.take(120)
                val cleanVehicle = dispatch.vehicle.trim().ifBlank { "AUTO" }.take(120)
                val cleanDriver = dispatch.carrier.trim().take(120)
                val cleanRamp = dispatch.ramp?.trim()?.takeIf { it.isNotBlank() }?.take(50)
                val existing = docRef.get().await()
                if (!existing.exists()) {
                    val data = buildMap<String, Any> {
                        put("reference", cleanRef)
                        put("vehicle", cleanVehicle)
                        put("driver", cleanDriver)
                        put("createdAt", dispatch.createdAt.coerceAtLeast(0L))
                        put("updatedAt", dispatch.updatedAt.coerceAtLeast(0L))
                        dispatch.completedAt?.coerceAtLeast(0L)?.let { put("completedAt", it) }
                        cleanRamp?.let { put("ramp", it) }
                        dispatch.slotStartTime?.coerceAtLeast(0L)?.let { put("slotStartTime", it) }
                        dispatch.slotEndTime?.coerceAtLeast(0L)?.let { put("slotEndTime", it) }
                        put("createdByUid", uid)
                        put("updatedByUid", uid)
                        put("serverCreatedAt", FieldValue.serverTimestamp())
                        put("serverUpdatedAt", FieldValue.serverTimestamp())
                    }
                    docRef.set(data).await()
                } else {
                    val updates = mapOf<String, Any>(
                        "reference" to cleanRef,
                        "vehicle" to cleanVehicle,
                        "driver" to cleanDriver,
                        "updatedAt" to dispatch.updatedAt.coerceAtLeast(0L),
                        "completedAt" to (dispatch.completedAt?.coerceAtLeast(0L) ?: FieldValue.delete()),
                        "ramp" to (cleanRamp ?: FieldValue.delete()),
                        "slotStartTime" to (dispatch.slotStartTime?.coerceAtLeast(0L) ?: FieldValue.delete()),
                        "slotEndTime" to (dispatch.slotEndTime?.coerceAtLeast(0L) ?: FieldValue.delete()),
                        "updatedByUid" to uid,
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.update(updates).await()
                }
            }

            GateStore.ENTITY_DISPATCH_UNIT -> {
                val docRef = firestore.collection(COL_DISPATCH_UNITS).document(item.entityId)
                if (item.operation == GateStore.OP_DELETE) {
                    val existing = docRef.get().await()
                    if (existing.exists()) docRef.delete().await()
                    return
                }
                val parts = item.entityId.split("_")
                if (parts.size < 2) return
                val dispatchId = parts[0]
                val unitId = parts.drop(1).joinToString("_")
                val row = store.getDispatchUnitRaw(dispatchId, unitId) ?: return
                val cleanDispatchId = row.first.trim().take(140)
                val cleanUnitId = row.second.trim().take(140)
                if (cleanDispatchId.isBlank() || cleanUnitId.isBlank()) return
                val existing = docRef.get().await()
                if (!existing.exists()) {
                    val data = buildMap<String, Any> {
                        put("dispatchId", cleanDispatchId)
                        put("unitId", cleanUnitId)
                        row.third?.coerceAtLeast(0L)?.let { put("loadedAt", it) }
                        put("createdByUid", uid)
                        put("updatedByUid", uid)
                        put("serverCreatedAt", FieldValue.serverTimestamp())
                        put("serverUpdatedAt", FieldValue.serverTimestamp())
                    }
                    docRef.set(data).await()
                } else {
                    val updates = mapOf<String, Any>(
                        "dispatchId" to cleanDispatchId,
                        "unitId" to cleanUnitId,
                        "loadedAt" to (row.third?.coerceAtLeast(0L) ?: FieldValue.delete()),
                        "updatedByUid" to uid,
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.update(updates).await()
                }
            }

            GateStore.ENTITY_PHOTO -> {
                val docRef = firestore.collection(COL_PHOTOS).document(item.entityId)
                if (item.operation == GateStore.OP_DELETE) {
                    val existing = docRef.get().await()
                    if (existing.exists()) {
                        val sp = existing.getString("storagePath")
                        if (!sp.isNullOrBlank()) {
                            runCatching { storage.reference.child(sp).delete().await() }
                                .onFailure { if (it is CancellationException) throw it }
                        }
                        docRef.delete().await()
                    }
                    return
                }
                val photo = store.getPhotoById(item.entityId) ?: return
                val cleanDeliveryId = photo.deliveryId.trim().take(140)
                val cleanRelPath = photo.relativePath.trim().take(300)
                val cleanDisplayName = photo.displayName.trim().ifBlank { "photo.jpg" }.take(160)
                if (cleanDeliveryId.isBlank() || cleanRelPath.isBlank()) return
                val cleanStoragePath = photo.storagePath?.trim()?.takeIf { it.isNotBlank() }?.take(400)
                val cleanRemoteUrl = photo.remoteUrl?.trim()?.takeIf { it.isNotBlank() }?.take(1000)
                val existing = docRef.get().await()
                if (!existing.exists()) {
                    val data = buildMap<String, Any> {
                        put("deliveryId", cleanDeliveryId)
                        put("relativePath", cleanRelPath)
                        put("displayName", cleanDisplayName)
                        cleanStoragePath?.let { put("storagePath", it) }
                        cleanRemoteUrl?.let { put("remoteUrl", it) }
                        put("syncStatus", photo.syncStatus.name)
                        put("category", photo.category.name)
                        put("createdAt", photo.createdAt.coerceAtLeast(0L))
                        put("updatedAt", photo.updatedAt.coerceAtLeast(0L))
                        put("createdByUid", uid)
                        put("updatedByUid", uid)
                        put("serverCreatedAt", FieldValue.serverTimestamp())
                        put("serverUpdatedAt", FieldValue.serverTimestamp())
                    }
                    docRef.set(data).await()
                } else {
                    val updates = mapOf<String, Any>(
                        "deliveryId" to cleanDeliveryId,
                        "relativePath" to cleanRelPath,
                        "displayName" to cleanDisplayName,
                        "storagePath" to (cleanStoragePath ?: FieldValue.delete()),
                        "remoteUrl" to (cleanRemoteUrl ?: FieldValue.delete()),
                        "syncStatus" to photo.syncStatus.name,
                        "category" to photo.category.name,
                        "updatedAt" to photo.updatedAt.coerceAtLeast(0L),
                        "updatedByUid" to uid,
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.update(updates).await()
                }
            }

            GateStore.ENTITY_AUDIT -> {
                val docRef = firestore.collection(COL_AUDIT).document(item.entityId)
                val existing = docRef.get().await()
                if (item.operation == GateStore.OP_DELETE) {
                    if (existing.exists()) docRef.delete().await()
                    return
                }
                if (existing.exists()) return
                val ev = store.getAuditById(item.entityId) ?: return
                val data = buildMap<String, Any> {
                    ev.deliveryId?.trim()?.takeIf { it.isNotBlank() }?.take(140)?.let { put("deliveryId", it) }
                    ev.unitCode?.trim()?.takeIf { it.isNotBlank() }?.take(120)?.let { put("unitCode", it) }
                    put("action", ev.action.trim().ifBlank { "GATE_EVENT" }.take(80))
                    put("details", ev.details.trim().ifBlank { "—" }.take(1000))
                    put("createdAt", ev.createdAt.coerceAtLeast(0L))
                    put("createdByUid", uid)
                    put("serverCreatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(data).await()
            }

            GateStore.ENTITY_REOPEN -> {
                val docRef = firestore.collection(COL_REOPEN).document(item.entityId)
                val existing = docRef.get().await()
                if (item.operation == GateStore.OP_DELETE) {
                    if (existing.exists()) docRef.delete().await()
                    return
                }
                if (existing.exists()) return
                val ev = store.getReopenById(item.entityId) ?: return
                val cleanDispatchId = ev.dispatchId.trim().take(140)
                if (cleanDispatchId.isBlank()) return
                val rawReason = ev.reason.trim().take(500)
                val safeReason = if (rawReason.length >= 8) rawReason else rawReason.padEnd(8, '.')
                val data = mapOf<String, Any>(
                    "dispatchId" to cleanDispatchId,
                    "reason" to safeReason,
                    "reopenedBy" to ev.reopenedBy.trim().ifBlank { "Operator" }.take(120),
                    "previousCompletedAt" to ev.previousCompletedAt.coerceAtLeast(0L),
                    "reopenedAt" to ev.reopenedAt.coerceAtLeast(0L),
                    "createdByUid" to uid,
                    "serverCreatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(data).await()
            }

            GateStore.ENTITY_TRANSPORT, "driver" -> {
                val docRef = firestore.collection(COL_TRANSPORTS).document(item.entityId)
                if (item.operation == GateStore.OP_DELETE) {
                    val existing = docRef.get().await()
                    if (existing.exists()) docRef.delete().await()
                    return
                }
                val visit = store.getTransportById(item.entityId) ?: return
                val cleanPlate = visit.licensePlate.trim().ifBlank { "BRAK" }.take(40)
                val cleanCarrier = visit.carrier.trim().take(160)
                val cleanName = "$cleanPlate • $cleanCarrier".trim(' ', '•').ifBlank { cleanPlate }.take(140)
                val cleanBadge = visit.referenceNumber.trim().take(60)
                val cleanNotes = visit.notes.trim().take(1000)
                val cleanDeliveryId = visit.deliveryId?.trim()?.takeIf { it.isNotBlank() }?.take(140)
                val cleanDispatchId = visit.dispatchId?.trim()?.takeIf { it.isNotBlank() }?.take(140)
                val existing = docRef.get().await()
                if (!existing.exists()) {
                    val data = buildMap<String, Any> {
                        put("name", cleanName)
                        put("company", cleanCarrier)
                        put("licensePlate", cleanPlate)
                        put("phone", "")
                        put("badgeNumber", cleanBadge)
                        cleanDeliveryId?.let { put("deliveryId", it) }
                        cleanDispatchId?.let { put("dispatchId", it) }
                        put("checkInTime", visit.checkInTime.coerceAtLeast(0L))
                        visit.checkOutTime?.coerceAtLeast(0L)?.let { put("checkOutTime", it) }
                        put("status", visit.status.name)
                        put("notes", cleanNotes)
                        put("createdAt", visit.checkInTime.coerceAtLeast(0L))
                        put("updatedAt", visit.updatedAt.coerceAtLeast(0L))
                        put("createdByUid", uid)
                        put("updatedByUid", uid)
                        put("serverCreatedAt", FieldValue.serverTimestamp())
                        put("serverUpdatedAt", FieldValue.serverTimestamp())
                    }
                    docRef.set(data).await()
                } else {
                    val updates = mapOf<String, Any>(
                        "name" to cleanName,
                        "company" to cleanCarrier,
                        "licensePlate" to cleanPlate,
                        "phone" to "",
                        "badgeNumber" to cleanBadge,
                        "deliveryId" to (cleanDeliveryId ?: FieldValue.delete()),
                        "dispatchId" to (cleanDispatchId ?: FieldValue.delete()),
                        "checkInTime" to visit.checkInTime.coerceAtLeast(0L),
                        "checkOutTime" to (visit.checkOutTime?.coerceAtLeast(0L) ?: FieldValue.delete()),
                        "status" to visit.status.name,
                        "notes" to cleanNotes,
                        "updatedAt" to visit.updatedAt.coerceAtLeast(0L),
                        "updatedByUid" to uid,
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.update(updates).await()
                }
            }
        }
    }

    private suspend fun updateRemotePhotoSyncMetadata(
        photo: GatePhoto,
        uid: String,
        storagePath: String,
        downloadUrl: String?
    ) {
        val docRef = firestore.collection(COL_PHOTOS).document(photo.id)
        val existing = docRef.get().await()
        val now = System.currentTimeMillis()
        val cleanStoragePath = storagePath.trim().take(400)
        val cleanRemoteUrl = downloadUrl?.trim()?.takeIf { it.isNotBlank() }?.take(1000)
        if (!existing.exists()) {
            val data = buildMap<String, Any> {
                put("deliveryId", photo.deliveryId.trim().take(140))
                put("relativePath", photo.relativePath.trim().take(300))
                put("displayName", photo.displayName.trim().ifBlank { "photo.jpg" }.take(160))
                put("storagePath", cleanStoragePath)
                cleanRemoteUrl?.let { put("remoteUrl", it) }
                put("syncStatus", GateSyncStatus.SYNCED.name)
                put("category", photo.category.name)
                put("createdAt", photo.createdAt.coerceAtLeast(0L))
                put("updatedAt", now)
                put("createdByUid", uid)
                put("updatedByUid", uid)
                put("serverCreatedAt", FieldValue.serverTimestamp())
                put("serverUpdatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(data).await()
        } else {
            docRef.update(
                mapOf<String, Any>(
                    "storagePath" to cleanStoragePath,
                    "remoteUrl" to (cleanRemoteUrl ?: FieldValue.delete()),
                    "syncStatus" to GateSyncStatus.SYNCED.name,
                    "category" to photo.category.name,
                    "updatedAt" to now,
                    "updatedByUid" to uid,
                    "serverUpdatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private fun handleFirestoreError(exception: Exception, operationType: String, path: String) {
        val currentUser = auth.currentUser
        val providerInfo = currentUser?.providerData?.map {
            mapOf(
                "providerId" to it.providerId,
                "displayName" to it.displayName,
                "email" to it.email
            )
        } ?: emptyList()

        val errorJson = JSONObject().apply {
            put("error", exception.message ?: exception.javaClass.simpleName)
            put("operationType", operationType)
            put("path", path)
            if (exception is FirebaseFirestoreException) {
                put("code", exception.code.name)
            }
            put("authInfo", JSONObject().apply {
                put("userId", currentUser?.uid)
                put("email", currentUser?.email)
                put("emailVerified", currentUser?.isEmailVerified)
                put("isAnonymous", currentUser?.isAnonymous)
                put("providerInfo", providerInfo)
            })
        }
        Log.e("FirestoreError", errorJson.toString())
    }

    companion object {
        private const val COL_DELIVERIES = "gate_deliveries"
        private const val COL_UNITS = "gate_units"
        private const val COL_DISPATCHES = "gate_dispatches"
        private const val COL_DISPATCH_UNITS = "gate_dispatch_units"
        private const val COL_PHOTOS = "gate_photos"
        private const val COL_AUDIT = "gate_audit"
        private const val COL_REOPEN = "gate_dispatch_reopen_history"
        private const val COL_TRANSPORTS = "gate_drivers"
    }
}
