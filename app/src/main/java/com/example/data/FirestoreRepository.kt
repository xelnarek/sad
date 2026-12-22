package com.example.data

import com.google.firebase.FirebaseApp
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.channels.awaitClose
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import com.google.firebase.firestore.MetadataChanges
import android.util.Log
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

internal fun isSnapshotServerConfirmed(isFromCache: Boolean): Boolean = !isFromCache

internal fun isSnapshotCleanBaseline(
    isFromCache: Boolean,
    hasPendingWrites: Boolean
): Boolean = !isFromCache && !hasPendingWrites

data class PackageSyncAcknowledgement(
    val uploadedIds: Set<String> = emptySet(),
    val deletedIds: Set<String> = emptySet(),
    val rejectedInvalidIds: Set<String> = emptySet()
)

data class FirestorePackageSnapshot(
    val packages: List<PackageModel>,
    val serverConfirmed: Boolean,
    val cleanBaseline: Boolean = serverConfirmed
)

data class GateUserRoleEntry(
    val username: String = "",
    val roles: List<String> = emptyList(),
    val updatedAt: Long = 0L
)

data class ActiveUserPresence(
    val id: String,
    val username: String,
    val lastActive: Long,
    val uid: String = "",
    val email: String = "",
    val installationId: String = "",
    val sessionId: String = "",
    val deviceName: String = "",
    val appPackage: String = "",
    val appVersion: String = "",
    val connectionState: String = "LIVE",
    val syncState: String = "SYNCED",
    val pendingCount: Int = 0
)

data class ActiveUsersSnapshot(
    val users: List<ActiveUserPresence>,
    val serverConfirmed: Boolean
)

class FirestoreRepository {
    private val _lastRealtimeError = MutableStateFlow<String?>(null)
    val lastRealtimeError: StateFlow<String?> = _lastRealtimeError.asStateFlow()

    private val _invalidatedSessionDiagnostic = MutableStateFlow<String?>(null)
    val invalidatedSessionDiagnostic: StateFlow<String?> = _invalidatedSessionDiagnostic.asStateFlow()

    fun clearInvalidatedSessionDiagnostic() {
        _invalidatedSessionDiagnostic.value = null
    }

    fun resetDiagnosticsForReconnect() {
        perStreamErrors.clear()
        _lastRealtimeError.value = null
        _invalidatedSessionDiagnostic.value = null
        _streamHealthMap.value = _streamHealthMap.value.mapValues { (_, existing) ->
            if (existing.state == SnapshotHealthState.ERROR || !existing.errorMessage.isNullOrBlank()) {
                existing.copy(
                    state = if (existing.state == SnapshotHealthState.ERROR) SnapshotHealthState.CONNECTING else existing.state,
                    confirmedSubStreams = if (existing.state == SnapshotHealthState.ERROR) 0 else existing.confirmedSubStreams,
                    errorMessage = null
                )
            } else {
                existing
            }
        }
    }

    private val perStreamErrors = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val _streamHealthMap = MutableStateFlow(
        mapOf(
            STREAM_PACKAGES to SnapshotStreamHealth(STREAM_PACKAGES, "PACZKI", SnapshotHealthState.OFFLINE),
            STREAM_ACTIVE_USERS to SnapshotStreamHealth(STREAM_ACTIVE_USERS, "OBECNOŚĆ", SnapshotHealthState.OFFLINE),
            STREAM_GATE_ROLES to SnapshotStreamHealth(STREAM_GATE_ROLES, "ROLE GATE", SnapshotHealthState.OFFLINE)
        )
    )
    val streamHealthMap: StateFlow<Map<String, SnapshotStreamHealth>> = _streamHealthMap.asStateFlow()

    private fun streamDisplayLabel(streamKey: String): String = when (streamKey) {
        STREAM_PACKAGES -> "PACZKI"
        STREAM_ACTIVE_USERS -> "OBECNOŚĆ"
        STREAM_GATE_ROLES -> "ROLE GATE"
        STREAM_AUDIT_LOGS -> "AUDYT"
        else -> streamKey
    }

    private fun updateStreamHealth(
        streamKey: String,
        state: SnapshotHealthState,
        isFromCache: Boolean,
        hasPendingWrites: Boolean,
        itemCount: Int? = null,
        errorMessage: String? = null
    ) {
        val now = System.currentTimeMillis()
        if (errorMessage.isNullOrBlank()) {
            perStreamErrors.remove(streamKey)
        } else {
            perStreamErrors[streamKey] = errorMessage
        }
        _lastRealtimeError.value = perStreamErrors.values.firstOrNull()

        val prev = _streamHealthMap.value[streamKey]
        val next = SnapshotStreamHealth(
            streamKey = streamKey,
            label = prev?.label ?: streamDisplayLabel(streamKey),
            state = state,
            isFromCache = isFromCache,
            hasPendingWrites = hasPendingWrites,
            confirmedSubStreams = if (state == SnapshotHealthState.SERVER_LIVE) 1 else 0,
            totalSubStreams = 1,
            itemCount = itemCount ?: prev?.itemCount ?: 0,
            lastEventAtMs = now,
            lastServerConfirmedAtMs = if (state == SnapshotHealthState.SERVER_LIVE) now else prev?.lastServerConfirmedAtMs,
            errorMessage = errorMessage
        )
        _streamHealthMap.value = _streamHealthMap.value + (streamKey to next)
    }

    @Volatile
    private var lastKnownNetworkOnline: Boolean = true

    fun updateStreamAuthOrNetworkStatus(
        isNetworkOnline: Boolean,
        isCloudEnabled: Boolean,
        isAuthenticated: Boolean
    ) {
        lastKnownNetworkOnline = isNetworkOnline
        val targetState = when {
            !isCloudEnabled || !isNetworkOnline || !isAuthenticated -> SnapshotHealthState.OFFLINE
            else -> SnapshotHealthState.CONNECTING
        }
        val current = _streamHealthMap.value
        val updated = current.mapValues { (key, existing) ->
            if (targetState == SnapshotHealthState.OFFLINE) {
                perStreamErrors.remove(key)
                existing.copy(
                    state = SnapshotHealthState.OFFLINE,
                    isFromCache = true,
                    confirmedSubStreams = 0,
                    errorMessage = null
                )
            } else if (existing.state == SnapshotHealthState.OFFLINE) {
                existing.copy(
                    state = SnapshotHealthState.CONNECTING,
                    confirmedSubStreams = 0,
                    errorMessage = null
                )
            } else {
                existing
            }
        }
        _lastRealtimeError.value = perStreamErrors.values.firstOrNull()
        _streamHealthMap.value = updated
    }

    private val isFirebaseInitialized: Boolean by lazy {
        try {
            FirebaseApp.getInstance()
            true
        } catch (e: Throwable) {
            false
        }
    }

    fun currentAuthenticatedUid(): String? {
        if (!isFirebaseInitialized) return null
        return DeviceAuthManager.currentDeviceUid()
    }

    /** Emits the signed-in verified Google UID and every subsequent auth change. */
    fun authStateFlow(): Flow<String?> {
        if (!isFirebaseInitialized) return flowOf(null)
        return callbackFlow {
            val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull()
            if (auth == null) {
                trySend(null)
                close()
                return@callbackFlow
            }
            val initialUid = auth.currentUser
                ?.takeIf { DeviceAuthManager.isVerifiedGoogleUser(it) }
                ?.uid
            trySend(initialUid)

            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                val user = firebaseAuth.currentUser
                val uid = user?.takeIf { DeviceAuthManager.isVerifiedGoogleUser(it) }?.uid
                trySend(uid)
            }
            auth.addAuthStateListener(listener)
            awaitClose { auth.removeAuthStateListener(listener) }
        }
    }

    /**
     * Refreshes the verified Google Firebase ID token if signed in.
     * Anonymous authentication is intentionally disabled.
     */
    suspend fun refreshAuthToken(forceRefresh: Boolean = true): Boolean =
        DeviceAuthManager.refreshTokenIfSignedIn(
            forceRefresh = forceRefresh,
            isNetworkOnline = lastKnownNetworkOnline
        )

    suspend fun verifyOrInvalidateSessionOnPermissionDenied(): PermissionDeniedRecoveryOutcome =
        DeviceAuthManager.verifyOrInvalidateSessionOnPermissionDenied(isNetworkOnline = lastKnownNetworkOnline)

    // Cloud sync requires a verified Google Firebase Auth UID.
    fun isAvailable(): Boolean = currentAuthenticatedUid() != null

    suspend fun ensureNetworkActive() {
        runCatching {
            withTimeoutOrNull(3_000L) {
                db?.enableNetwork()?.await()
            }
        }
    }

    val db: FirebaseFirestore?
        get() {
            if (!isFirebaseInitialized) return null
            return try {
                val app = FirebaseApp.getInstance()
                FirestoreDatabaseProvider.getDatabase(app.applicationContext)
            } catch (e: Throwable) {
                null
            }
        }

    val packagesRef get() = db?.collection("packages")
    val usersRef get() = db?.collection("active_users")
    val logsRef get() = db?.collection("audit_logs")
    val gateUserRolesRef get() = db?.collection("gate_user_roles")

    private fun gateRoleDocId(username: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(username.trim().lowercase(java.util.Locale.ROOT).toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "role_${hex.take(24)}"
    }

    private fun normalizeGateRoles(roles: Iterable<String>): Set<String> {
        return buildSet {
            roles.forEach { raw ->
                when (raw.trim().uppercase(java.util.Locale.ROOT)) {
                    "OFFICE", "BIURO" -> add("OFFICE")
                    "WAREHOUSE", "MAGAZYN", "RECEIVING", "DISPATCH" -> add("WAREHOUSE")
                    "MANAGER", "KIEROWNIK" -> add("MANAGER")
                }
            }
        }
    }

    fun observeGateUserRoles(): Flow<List<GateUserRoleEntry>> {
        val ref = gateUserRolesRef ?: return flowOf(emptyList())
        return reconnectingFlow(
            tag = STREAM_GATE_ROLES,
            createUpstream = {
                ref.snapshots(MetadataChanges.INCLUDE).map { snapshot ->
                    val serverConfirmed = isSnapshotServerConfirmed(snapshot.metadata.isFromCache)
                    val hasPending = snapshot.metadata.hasPendingWrites()
                    val entries = snapshot.documents.mapNotNull { doc ->
                        val username = doc.getString("username")?.trim().orEmpty()
                        if (username.isBlank()) return@mapNotNull null
                        val rawRoles = (doc.get("roles") as? List<*>)
                            ?.mapNotNull { it as? String }
                            .orEmpty()
                        val roles = normalizeGateRoles(rawRoles).sorted()
                        val updatedAt = doc.getLong("updatedAt") ?: 0L
                        GateUserRoleEntry(username = username, roles = roles, updatedAt = updatedAt)
                    }
                    updateStreamHealth(
                        streamKey = STREAM_GATE_ROLES,
                        state = if (serverConfirmed) SnapshotHealthState.SERVER_LIVE else SnapshotHealthState.CACHE_ONLY,
                        isFromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = hasPending,
                        itemCount = entries.size,
                        errorMessage = null
                    )
                    ReconnectEmission(value = entries, serverConfirmed = serverConfirmed)
                }
            },
            isHealthy = { it.serverConfirmed }
        ).map { it.value }
    }

    suspend fun upsertGateUserRole(username: String, roles: Set<String>): Result<Unit> {
        val uid = currentAuthenticatedUid()
            ?: return Result.failure(IllegalStateException("Wymagane zalogowanie kontem Google."))
        val ref = gateUserRolesRef
            ?: return Result.failure(IllegalStateException("Firestore nie jest dostępny."))
        val cleanName = username.trim()
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Nazwa użytkownika nie może być pusta."))
        }
        val validRoles = normalizeGateRoles(roles).sorted()
        return try {
            val payload = mapOf(
                "username" to cleanName,
                "roles" to validRoles,
                "updatedAt" to System.currentTimeMillis(),
                "updatedByUid" to uid,
                "serverUpdatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            )
            ref.document(gateRoleDocId(cleanName)).set(payload).await()
            Result.success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e("FirestoreRoles", "Nie udało się zapisać ról GATE dla $cleanName", error)
            Result.failure(error)
        }
    }

    suspend fun logAuditEntriesBatch(entries: List<WarehouseLogEntry>) {
        logAuditEntriesBatchChecked(entries)
    }

    suspend fun logAuditEntriesBatchChecked(entries: List<WarehouseLogEntry>): Result<Set<String>> {
        if (!isAvailable() || entries.isEmpty()) {
            return Result.success(emptySet())
        }
        val database = db ?: return Result.failure(IllegalStateException("Firestore nie jest dostępny"))
        val collection = logsRef ?: return Result.failure(IllegalStateException("Brak kolekcji audit_logs"))
        val confirmedIds = linkedSetOf<String>()
        val normalizedPairs = entries.map { raw ->
            raw.id to AwbValidator.sanitizeAuditLogForFirestore(raw)
        }
        return try {
            normalizedPairs.chunked(400).forEach { chunk ->
                try {
                    database.runBatch { batch ->
                        chunk.forEach { (_, sanitized) ->
                            batch.set(collection.document(sanitized.id), sanitized)
                        }
                    }.await()
                    confirmedIds.addAll(chunk.map { it.first })
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (batchErr: Exception) {
                    // A lost batch acknowledgement can leave immutable create-only audit records
                    // already stored remotely. A normal set() retry would be evaluated as an
                    // update and denied by Firestore Rules. Retry only duplicate/permission
                    // conflicts, reading each document in a transaction before creating it.
                    val batchCode = (batchErr as? com.google.firebase.firestore.FirebaseFirestoreException)?.code
                    if (batchCode != com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED &&
                        batchCode != com.google.firebase.firestore.FirebaseFirestoreException.Code.ALREADY_EXISTS
                    ) {
                        throw batchErr
                    }

                    chunk.forEach { (origId, sanitized) ->
                        try {
                            val document = collection.document(sanitized.id)
                            database.runTransaction { transaction ->
                                val existing = transaction.get(document)
                                if (!existing.exists()) {
                                    transaction.set(document, sanitized)
                                }
                                true
                            }.await()
                            confirmedIds.add(origId)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (singleErr: Exception) {
                            Log.w("FirestoreAudit", "Nie udało się potwierdzić wpisu audytu ${sanitized.id}", singleErr)
                        }
                    }
                }
            }
            Result.success(confirmedIds)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    fun getAuditLogsStream(): Flow<List<WarehouseLogEntry>> {
        val ref = logsRef ?: return flowOf(emptyList())
        return reconnectingFlow(
            tag = STREAM_AUDIT_LOGS,
            createUpstream = {
                ref.limit(150).snapshots(MetadataChanges.INCLUDE).map { snapshot ->
                    val serverConfirmed = isSnapshotServerConfirmed(snapshot.metadata.isFromCache)
                    val entries = snapshot.toObjects(WarehouseLogEntry::class.java)
                    ReconnectEmission(value = entries, serverConfirmed = serverConfirmed)
                }
            },
            isHealthy = { it.serverConfirmed }
        ).map { it.value }
    }

    private fun buildPresenceDocId(uid: String?, username: String, deviceId: String): String {
        val cleanUser = username.trim().ifBlank { "Operator" }
        val sanitizedName = cleanUser.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "op" }
        val sanitizedUid = uid?.replace(Regex("[^a-zA-Z0-9_-]"), "_")?.takeIf { it.isNotBlank() }
        val cleanDevice = deviceId.replace(Regex("[^a-zA-Z0-9_-]"), "").take(24)
        return when {
            sanitizedUid != null && cleanDevice.isNotBlank() -> "${sanitizedUid.take(20)}_$cleanDevice".take(140)
            sanitizedUid != null -> "${sanitizedUid.take(28)}_$sanitizedName".take(140)
            cleanDevice.isNotBlank() -> "${cleanDevice}_$sanitizedName".take(140)
            else -> sanitizedName.take(140)
        }
    }

    suspend fun updateUserPresence(
        username: String,
        deviceId: String = "",
        identity: InstallationIdentitySnapshot? = null,
        connectionState: String = "LIVE",
        syncState: String = "SYNCED",
        pendingCount: Int = 0
    ): Result<Unit> {
        if (!isAvailable()) {
            return Result.failure(IllegalStateException("Wymagane zalogowanie kontem Google."))
        }
        val ref = usersRef ?: return Result.failure(IllegalStateException("Baza Firestore niedostępna."))
        val user = DeviceAuthManager.currentGoogleUser()
            ?: return Result.failure(IllegalStateException("Brak aktywnego użytkownika Google."))
        val cleanUser = username.trim().ifBlank { user.displayName ?: user.email ?: "Operator" }
        val installId = (identity?.installationId ?: deviceId).replace(Regex("[^a-zA-Z0-9_-]"), "").take(32)
        val cleanId = buildPresenceDocId(user.uid, cleanUser, installId.ifBlank { deviceId })

        fun buildPayload(): Map<String, Any> = buildMap {
            put("uid", user.uid.take(128))
            user.email?.trim()?.takeIf { it.isNotBlank() }?.let { put("email", it.take(140)) }
            put("username", cleanUser.take(140))
            if (installId.isNotBlank()) put("installationId", installId)
            identity?.sessionId?.takeIf { it.isNotBlank() }?.let { put("sessionId", it.take(32)) }
            identity?.deviceName?.takeIf { it.isNotBlank() }?.let { put("deviceName", it.take(80)) }
            identity?.appPackage?.takeIf { it.isNotBlank() }?.let { put("appPackage", it.take(120)) }
            identity?.appVersion?.takeIf { it.isNotBlank() }?.let { put("appVersion", it.take(40)) }
            put("connectionState", connectionState.take(32))
            put("syncState", syncState.take(64))
            put("pendingCount", pendingCount.coerceIn(0, 100_000))
            put("lastActive", System.currentTimeMillis())
        }

        return try {
            val completed = withTimeoutOrNull(12_000L) {
                ref.document(cleanId).set(buildPayload()).await()
                true
            } ?: false
            if (!completed) {
                val timeoutMsg = "Obecność (TIMEOUT): oczekiwanie na potwierdzenie serwera Firestore."
                perStreamErrors["presence_write"] = timeoutMsg
                _lastRealtimeError.value = timeoutMsg
                return Result.failure(IllegalStateException(timeoutMsg))
            }
            perStreamErrors.remove("presence_write")
            _lastRealtimeError.value = perStreamErrors.values.firstOrNull()
            Result.success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val firestoreEx = error as? com.google.firebase.firestore.FirebaseFirestoreException
            if (firestoreEx?.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                val recovery = runCatching { verifyOrInvalidateSessionOnPermissionDenied() }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrNull()
                if (recovery?.refreshedValid == true) {
                    return try {
                        val retried = withTimeoutOrNull(12_000L) {
                            ref.document(cleanId).set(buildPayload()).await()
                            true
                        } ?: false
                        if (!retried) {
                            val timeoutMsg = "Obecność (TIMEOUT): brak potwierdzenia po odświeżeniu tokenu."
                            perStreamErrors["presence_write"] = timeoutMsg
                            _lastRealtimeError.value = timeoutMsg
                            return Result.failure(IllegalStateException(timeoutMsg))
                        }
                        perStreamErrors.remove("presence_write")
                        _lastRealtimeError.value = perStreamErrors.values.firstOrNull()
                        Result.success(Unit)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (retryError: Exception) {
                        val retryCode = (retryError as? com.google.firebase.firestore.FirebaseFirestoreException)?.code?.name ?: "ERR"
                        val diag = recovery.serverRejectionReason
                            ?: "Obecność ($retryCode): brak uprawnień mimo sesji Google (sprawdź reguły Firestore / App Check w Dual App)."
                        perStreamErrors["presence_write"] = diag
                        _lastRealtimeError.value = diag
                        Log.w("FirestorePresence", "Nie udało się zapisać obecności active_users po odświeżeniu tokenu: ${retryError.message}")
                        Result.failure(IllegalStateException(diag, retryError))
                    }
                } else if (recovery?.sessionInvalidated == true) {
                    val diag = recovery.diagnosticMessage
                        ?: "Sesja Google wymaga ponownego zalogowania w tym profilu (klon Dual App)."
                    _invalidatedSessionDiagnostic.value = diag
                    perStreamErrors["presence_write"] = diag
                    _lastRealtimeError.value = diag
                    Log.w("FirestorePresence", "Unieważniono niespójną/sklonowaną sesję po PERMISSION_DENIED: $diag")
                    return Result.failure(IllegalStateException(diag, error))
                }
            }
            val code = firestoreEx?.code?.name ?: "ERR"
            perStreamErrors["presence_write"] = "Obecność ($code): ${error.localizedMessage?.take(90) ?: "błąd zapisu"}"
            _lastRealtimeError.value = perStreamErrors.values.firstOrNull()
            Log.w("FirestorePresence", "Nie udało się zapisać obecności active_users: ${error.message}")
            Result.failure(error)
        }
    }

    suspend fun clearUserPresence(
        username: String,
        deviceId: String = "",
        identity: InstallationIdentitySnapshot? = null
    ) {
        if (!isAvailable()) return
        try {
            val user = DeviceAuthManager.currentGoogleUser() ?: return
            val cleanUser = username.trim().ifBlank { "Operator" }
            val installId = (identity?.installationId ?: deviceId).replace(Regex("[^a-zA-Z0-9_-]"), "").take(32)
            val cleanId = buildPresenceDocId(user.uid, cleanUser, installId.ifBlank { deviceId })
            val data = buildMap<String, Any> {
                put("uid", user.uid.take(128))
                user.email?.trim()?.takeIf { it.isNotBlank() }?.let { put("email", it.take(140)) }
                put("username", cleanUser.take(140))
                if (installId.isNotBlank()) put("installationId", installId)
                identity?.sessionId?.takeIf { it.isNotBlank() }?.let { put("sessionId", it.take(32)) }
                identity?.deviceName?.takeIf { it.isNotBlank() }?.let { put("deviceName", it.take(80)) }
                identity?.appPackage?.takeIf { it.isNotBlank() }?.let { put("appPackage", it.take(120)) }
                identity?.appVersion?.takeIf { it.isNotBlank() }?.let { put("appVersion", it.take(40)) }
                put("connectionState", "OFFLINE")
                put("syncState", "DISCONNECTED")
                put("pendingCount", 0)
                put("lastActive", 0L)
            }
            usersRef?.document(cleanId)?.set(data)?.await()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("FirestorePresence", "Nie udało się wyczyścić obecności active_users: ${error.message}")
        }
    }

    fun observeActiveUsersWithMetadata(activeThresholdMs: Long = 60_000L): Flow<ActiveUsersSnapshot> {
        val ref = usersRef ?: return flowOf(ActiveUsersSnapshot(emptyList(), serverConfirmed = false))
        return reconnectingFlow(
            tag = STREAM_ACTIVE_USERS,
            createUpstream = {
                ref.snapshots(MetadataChanges.INCLUDE).map { snapshot ->
                    val now = System.currentTimeMillis()
                    val serverConfirmed = isSnapshotServerConfirmed(snapshot.metadata.isFromCache)
                    val hasPending = snapshot.metadata.hasPendingWrites()
                    val activeList = snapshot.documents.mapNotNull { doc ->
                        val lastActive = doc.getLong("lastActive") ?: 0L
                        val ageMs = now - lastActive
                        if (lastActive <= 0L || ageMs > activeThresholdMs || ageMs < -300_000L) {
                            return@mapNotNull null
                        }
                        val uname = doc.getString("username")?.trim().orEmpty().ifBlank { "Operator" }
                        ActiveUserPresence(
                            id = doc.id,
                            username = uname,
                            lastActive = lastActive,
                            uid = doc.getString("uid").orEmpty(),
                            email = doc.getString("email").orEmpty(),
                            installationId = doc.getString("installationId").orEmpty(),
                            sessionId = doc.getString("sessionId").orEmpty(),
                            deviceName = doc.getString("deviceName").orEmpty(),
                            appPackage = doc.getString("appPackage").orEmpty(),
                            appVersion = doc.getString("appVersion").orEmpty(),
                            connectionState = doc.getString("connectionState") ?: "LIVE",
                            syncState = doc.getString("syncState") ?: "SYNCED",
                            pendingCount = (doc.getLong("pendingCount") ?: 0L).toInt().coerceAtLeast(0)
                        )
                    }.sortedByDescending { it.lastActive }
                    updateStreamHealth(
                        streamKey = STREAM_ACTIVE_USERS,
                        state = if (serverConfirmed) SnapshotHealthState.SERVER_LIVE else SnapshotHealthState.CACHE_ONLY,
                        isFromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = hasPending,
                        itemCount = activeList.size,
                        errorMessage = null
                    )
                    ReconnectEmission(
                        value = ActiveUsersSnapshot(
                            users = activeList,
                            serverConfirmed = serverConfirmed
                        ),
                        serverConfirmed = serverConfirmed
                    )
                }
            },
            isHealthy = { it.serverConfirmed }
        ).map { it.value }
    }

    fun getActiveUsersCount(): Flow<Int> =
        observeActiveUsersWithMetadata().map { it.users.size }

    /**
     * Emits complete package snapshots together with Firestore's cache/server metadata.
     * Consumers must only advance their durable server baseline on server-confirmed snapshots.
     */
    fun getAllPackagesWithMetadata(): Flow<FirestorePackageSnapshot> {
        val ref = packagesRef ?: return flowOf(FirestorePackageSnapshot(emptyList(), serverConfirmed = false))
        return reconnectingFlow(
            tag = STREAM_PACKAGES,
            createUpstream = {
                ref.snapshots(MetadataChanges.INCLUDE).map { snapshot ->
                    val serverConfirmed = isSnapshotServerConfirmed(snapshot.metadata.isFromCache)
                    val hasPending = snapshot.metadata.hasPendingWrites()
                    val cleanBaseline = isSnapshotCleanBaseline(
                        isFromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = hasPending
                    )
                    val packagesList = snapshot.toObjects(PackageModel::class.java)
                    updateStreamHealth(
                        streamKey = STREAM_PACKAGES,
                        state = if (serverConfirmed) SnapshotHealthState.SERVER_LIVE else SnapshotHealthState.CACHE_ONLY,
                        isFromCache = snapshot.metadata.isFromCache,
                        hasPendingWrites = hasPending,
                        itemCount = packagesList.size,
                        errorMessage = null
                    )
                    ReconnectEmission(
                        value = FirestorePackageSnapshot(
                            packages = packagesList,
                            serverConfirmed = serverConfirmed,
                            cleanBaseline = cleanBaseline
                        ),
                        serverConfirmed = serverConfirmed
                    )
                }
            },
            isHealthy = { it.serverConfirmed }
        ).map { it.value }
    }

    fun getAllPackages(): Flow<List<PackageModel>> =
        getAllPackagesWithMetadata().map { it.packages }

    fun getPackagesInbound(): Flow<List<PackageModel>> {
        return getAllPackages().map { list ->
            list.filter { it.historyTime.isNullOrBlank() }
        }
    }

    fun getPackagesHistory(): Flow<List<PackageModel>> {
        return getAllPackages().map { list ->
            list.filter { !it.historyTime.isNullOrBlank() }
        }
    }

    // Isolated Inventory Status Queries
    fun getPhysicalStockPackages(): Flow<List<PackageModel>> {
        return getAllPackages().map { list ->
            list.filter { it.status == "ZOSTAJE" && it.historyTime.isNullOrBlank() }
        }
    }

    fun getPendingIncomingPackages(): Flow<List<PackageModel>> {
        return getAllPackages().map { list ->
            list.filter { it.status == "OCZEKIWANIE" && it.historyTime.isNullOrBlank() }
        }
    }

    // Isolated Sector Registry Queries
    fun getPackagesBySector(sector: String): Flow<List<PackageModel>> {
        return getAllPackages().map { list ->
            val normSector = AwbValidator.normalizeSectorName(sector)
            list.filter { it.dest == normSector }
        }
    }

    suspend fun getPackageById(id: String): PackageModel? {
        if (!isAvailable()) return null
        val cleanId = AwbValidator.cleanAwb(id)
        val targetId = if (cleanId.isNotEmpty()) cleanId else id
        return runCatching {
            packagesRef?.document(targetId)?.get()?.await()?.toObject(PackageModel::class.java)
        }.getOrNull()
    }

    suspend fun insertPackage(pkg: PackageModel) {
        if (!isAvailable()) return
        try {
            val sanitized = AwbValidator.sanitizePackageForFirestore(pkg) ?: return
            packagesRef?.document(sanitized.id)?.set(sanitized)?.await()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("FirestorePackages", "insertPackage failed (${pkg.id}): ${error.message}")
        }
    }

    suspend fun insertPackagesBatch(packages: List<PackageModel>) {
        if (!isAvailable() || packages.isEmpty()) return
        try {
            val validPackages = packages.mapNotNull { AwbValidator.sanitizePackageForFirestore(it) }
            if (validPackages.isEmpty()) return
            db?.runBatch { batch ->
                validPackages.forEach { pkg ->
                    val docRef = packagesRef?.document(pkg.id)
                    if (docRef != null) {
                        batch.set(docRef, pkg)
                    }
                }
            }?.await()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("FirestorePackages", "insertPackagesBatch failed (${packages.size}): ${error.message}")
        }
    }


    /**
     * Uploads the persistent PACZKI local snapshot in idempotent Firestore batches.
     * A returned ID means the corresponding batch received a server acknowledgement.
     * Unacknowledged rows must remain in the local snapshot and be retried later.
     */
    suspend fun syncPackagesBatch(
        packages: List<PackageModel>,
        deleteIds: Set<String> = emptySet()
    ): PackageSyncAcknowledgement {
        if (!isAvailable() || (packages.isEmpty() && deleteIds.isEmpty())) {
            return PackageSyncAcknowledgement()
        }
        val database = db ?: return PackageSyncAcknowledgement()
        val collection = packagesRef ?: return PackageSyncAcknowledgement()
        val rejectedInvalidIds = linkedSetOf<String>()
        val validPackages = linkedMapOf<String, PackageModel>()
        // Last value wins when an AWB occurs in both inbound and history snapshots.
        packages.asReversed().forEach { rawPkg ->
            val sanitized = AwbValidator.sanitizePackageForFirestore(rawPkg)
            if (sanitized == null) {
                val fallbackId = rawPkg.id.ifBlank { rawPkg.awb }
                if (fallbackId.isNotBlank()) rejectedInvalidIds.add(fallbackId)
            } else if (sanitized.id !in validPackages) {
                validPackages[sanitized.id] = sanitized
            }
        }
        val safeDeleteRegex = Regex("^[a-zA-Z0-9_-]{1,140}$")
        val safeDeleteIds = deleteIds.filter { id ->
            val ok = id.matches(safeDeleteRegex)
            if (!ok && id.isNotBlank()) rejectedInvalidIds.add(id)
            ok
        }.toSet()

        val uploadedIds = linkedSetOf<String>()
        val deletedIds = linkedSetOf<String>()

        validPackages.values.toList().chunked(400).forEach { chunk ->
            try {
                database.runBatch { batch ->
                    chunk.forEach { pkg ->
                        batch.set(collection.document(pkg.id), pkg)
                    }
                }.await()
                uploadedIds.addAll(chunk.map { it.id })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("FirestorePackages", "PACZKI batch upload failed (" + chunk.size + " records)", error)
            }
        }

        safeDeleteIds.toList().chunked(400).forEach { chunk ->
            try {
                database.runBatch { batch ->
                    chunk.forEach { id -> batch.delete(collection.document(id)) }
                }.await()
                deletedIds.addAll(chunk)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("FirestorePackages", "PACZKI delete batch failed (" + chunk.size + " records)", error)
            }
        }

        return PackageSyncAcknowledgement(uploadedIds, deletedIds, rejectedInvalidIds)
    }

    suspend fun updatePackage(pkg: PackageModel) {
        if (!isAvailable()) return
        try {
            val sanitized = AwbValidator.sanitizePackageForFirestore(pkg) ?: return
            packagesRef?.document(sanitized.id)?.set(sanitized)?.await()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("FirestorePackages", "updatePackage failed (${pkg.id}): ${error.message}")
        }
    }

    suspend fun updatePackageStatus(id: String, scanned: Int, status: String, dest: String) {
        if (!isAvailable()) return
        try {
            val cleanId = AwbValidator.cleanAwb(id).ifEmpty { id }
                .filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '-' }
                .take(40)
            if (cleanId.length < 6) return
            val cleanDest = AwbValidator.normalizeFirestoreSector(dest)
            val cleanStatus = AwbValidator.normalizeFirestoreStatus(status)
            val updates = mutableMapOf<String, Any>(
                "scanned" to scanned.coerceIn(0, 100_000),
                "status" to cleanStatus,
                "dest" to cleanDest
            )
            if (cleanStatus == "WYDANE") {
                val currentTime = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
                updates["historyTime"] = currentTime.take(80)
            } else {
                updates["historyTime"] = ""
            }
            packagesRef?.document(cleanId)?.update(updates)?.await()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("FirestorePackages", "updatePackageStatus failed ($id): ${error.message}")
        }
    }
    
    suspend fun issuePackage(id: String, time: String, dest: String) {
        if (!isAvailable()) return
        try {
            val cleanId = AwbValidator.cleanAwb(id).ifEmpty { id }
                .filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '-' }
                .take(40)
            if (cleanId.length < 6) return
            val cleanDest = AwbValidator.normalizeFirestoreSector(dest)
            packagesRef?.document(cleanId)?.update(
                "historyTime", time.trim().take(80),
                "dest", cleanDest,
                "status", "WYDANE"
            )?.await()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("FirestorePackages", "issuePackage failed ($id): ${error.message}")
        }
    }

    suspend fun deletePackage(id: String) {
        if (!isAvailable()) return
        try {
            val cleanId = AwbValidator.cleanAwb(id)
            val targetId = if (cleanId.isNotEmpty()) cleanId else id
            packagesRef?.document(targetId)?.delete()?.await()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("FirestorePackages", "deletePackage failed ($id): ${error.message}")
        }
    }
    
    suspend fun clearDatabase() {
        clearPackagesCollectionResult()
    }

    suspend fun clearPackagesCollectionResult(): Result<Unit> {
        if (!isAvailable()) {
            return Result.failure(IllegalStateException("Wymagane zalogowanie przez konto Google."))
        }
        val database = db ?: return Result.failure(IllegalStateException("Firestore nie jest dostępny."))
        val collection = packagesRef ?: return Result.failure(IllegalStateException("Brak kolekcji packages."))
        return try {
            val result = collection.get().await()
            // Firestore batch write supports up to 500 operations per batch
            val docs = result.documents
            for (chunk in docs.chunked(400)) {
                database.runBatch { batch ->
                    chunk.forEach { doc ->
                        batch.delete(doc.reference)
                    }
                }.await()
            }
            Result.success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e("FirestorePackages", "Nie udało się wyczyścić kolekcji packages", error)
            Result.failure(error)
        }
    }

    suspend fun wipeEntireFirestoreDatabase() {
        if (!isAvailable()) return
        runCatching {
            clearDatabase()
            // Also wipe audit logs
            val logs = logsRef?.get()?.await()
            logs?.documents?.chunked(400)?.forEach { chunk ->
                db?.runBatch { batch ->
                    chunk.forEach { doc ->
                        batch.delete(doc.reference)
                    }
                }?.await()
            }
            // Clear offline persistence cache in Firestore SDK
            runCatching { db?.clearPersistence()?.await() }
                .onFailure { if (it is CancellationException) throw it }
        }
    }
    private data class ReconnectEmission<T>(
        val value: T,
        val serverConfirmed: Boolean
    )

    /**
     * Re-attaches a Firestore snapshot listener after transient failures.
     * Cache-only emissions keep the last-known data but do not reset backoff.
     */
    private fun <T> reconnectingFlow(
        tag: String,
        createUpstream: () -> Flow<T>,
        isHealthy: (T) -> Boolean
    ): Flow<T> {
        val networkRetryDelaysMs = longArrayOf(1000L, 2500L, 5000L, 12000L)
        val permissionRetryDelaysMs = longArrayOf(8000L, 20000L, 45000L, 90000L)
        return flow {
            var retryAttempt = 0
            var tokenRefreshTried = false
            while (currentCoroutineContext().isActive) {
                if (!isAvailable()) {
                    val recoveredAuth = withTimeoutOrNull(1_500L) {
                        while (!isAvailable()) {
                            delay(150L)
                        }
                        true
                    } ?: false
                    if (!recoveredAuth) break
                }
                var serverConfirmed = false
                var isPermissionDenied = false
                if (tag != STREAM_AUDIT_LOGS) {
                    val existing = _streamHealthMap.value[tag]
                    if (existing?.state != SnapshotHealthState.SERVER_LIVE) {
                        updateStreamHealth(
                            streamKey = tag,
                            state = SnapshotHealthState.CONNECTING,
                            isFromCache = true,
                            hasPendingWrites = existing?.hasPendingWrites ?: false,
                            itemCount = existing?.itemCount,
                            errorMessage = null
                        )
                    }
                }
                try {
                    createUpstream().collect { value ->
                        emit(value)
                        if (isHealthy(value)) {
                            serverConfirmed = true
                            retryAttempt = 0
                            tokenRefreshTried = false
                            _invalidatedSessionDiagnostic.value = null
                            perStreamErrors.remove(tag)
                            _lastRealtimeError.value = perStreamErrors.values.firstOrNull()
                        }
                    }
                    if (!currentCoroutineContext().isActive || !isAvailable()) break
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    val firestoreEx = error as? com.google.firebase.firestore.FirebaseFirestoreException
                    isPermissionDenied = firestoreEx?.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
                    var permDiagnosticOverride: String? = null
                    if (isPermissionDenied) {
                        val recovery = runCatching { verifyOrInvalidateSessionOnPermissionDenied() }
                            .onFailure { if (it is CancellationException) throw it }
                            .getOrNull()
                        if (recovery?.refreshedValid == true && !tokenRefreshTried) {
                            tokenRefreshTried = true
                            continue
                        }
                        if (recovery?.sessionInvalidated == true) {
                            val diag = recovery.diagnosticMessage
                                ?: "Sesja Google wymaga ponownego zalogowania w tym profilu."
                            _invalidatedSessionDiagnostic.value = diag
                            if (tag != STREAM_AUDIT_LOGS) {
                                updateStreamHealth(
                                    streamKey = tag,
                                    state = SnapshotHealthState.ERROR,
                                    isFromCache = true,
                                    hasPendingWrites = false,
                                    errorMessage = diag
                                )
                            } else {
                                perStreamErrors[tag] = diag
                                _lastRealtimeError.value = diag
                            }
                            Log.w("FirestoreRealtime", "$tag zatrzymany z powodu unieważnionego tokenu: $diag")
                            break
                        }
                        if (recovery?.refreshedValid == true) {
                            permDiagnosticOverride = recovery.serverRejectionReason
                                ?: "Odmowa Firestore ($tag / PERMISSION_DENIED) mimo aktywnej sesji Google — sprawdź reguły Firestore lub App Check w profilu Dual App."
                        }
                    }
                    val codeLabel = firestoreEx?.code?.name ?: "ERR"
                    val errText = permDiagnosticOverride
                        ?: "Nasłuch $tag ($codeLabel): ${error.localizedMessage?.take(90) ?: "ponawiam połączenie"}"
                    if (tag != STREAM_AUDIT_LOGS) {
                        updateStreamHealth(
                            streamKey = tag,
                            state = SnapshotHealthState.ERROR,
                            isFromCache = true,
                            hasPendingWrites = false,
                            errorMessage = errText
                        )
                    } else {
                        perStreamErrors[tag] = errText
                        _lastRealtimeError.value = perStreamErrors.values.firstOrNull()
                    }
                    Log.e("FirestoreRealtime", "$tag listener failed ($codeLabel); reconnecting", error)
                    if (serverConfirmed) retryAttempt = 0
                }

                val schedule = if (isPermissionDenied) permissionRetryDelaysMs else networkRetryDelaysMs
                val waitMs = schedule[minOf(retryAttempt, schedule.lastIndex)]
                retryAttempt++
                if (!serverConfirmed && retryAttempt == 2) {
                    Log.w("FirestoreRealtime", "$tag: brak potwierdzenia serwera dla skonfigurowanej bazy; ponawiam połączenie z tą samą bazą.")
                }
                delay(waitMs)
            }
        }.flowOn(Dispatchers.IO)
    }

    companion object {
        const val STREAM_PACKAGES = "packages"
        const val STREAM_ACTIVE_USERS = "active_users"
        const val STREAM_GATE_ROLES = "gate_user_roles"
        const val STREAM_AUDIT_LOGS = "audit_logs"
    }
}
