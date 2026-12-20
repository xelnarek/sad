package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AtypicalPendingOperation
import com.example.data.AtypicalRecord
import com.example.data.AtypicalRepository
import com.example.data.SnapshotHealthState
import com.example.data.SnapshotStreamHealth
import com.example.data.sync.FirestoreWriteOpEntity
import com.example.data.sync.RoomFirestoreSyncQueueRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Independent T1/MRN state store backed by Room persistent write queue for bulletproof
 * offline durability and multi-device synchronization.
 */
class AtypicalViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val repository = AtypicalRepository(isNetworkOnlineProvider = { hasInternet() })
    private val syncQueueRepository = RoomFirestoreSyncQueueRepository(application)

    val isCloudAuthenticated: StateFlow<Boolean> = repository.authStateFlow().stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        repository.isAvailable()
    )
    private val syncMutex = Mutex()
    private val localQueueWriteMutex = Mutex()
    private val streamRetryTrigger = MutableStateFlow(0)
    private val inFlightUpserts = java.util.concurrent.ConcurrentHashMap<String, AtypicalRecord>()
    private val inFlightDeleteIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val connectivity = application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _records = MutableStateFlow(loadRecords())
    val records: StateFlow<List<AtypicalRecord>> = _records.asStateFlow()

    private val _pendingCount = MutableStateFlow(0)
    val pendingCount: StateFlow<Int> = _pendingCount.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncState = MutableStateFlow(
        if (repository.isAvailable()) "OCZEKUJE NA SERWER" else "WYMAGA LOGOWANIA GOOGLE"
    )
    val syncState: StateFlow<String> = _syncState.asStateFlow()

    private val _syncError = MutableStateFlow("")
    val syncError: StateFlow<String> = _syncError.asStateFlow()

    private val _streamHealth = MutableStateFlow(
        SnapshotStreamHealth(
            streamKey = AtypicalRepository.COLLECTION,
            label = "T1 / MRN",
            state = SnapshotHealthState.OFFLINE
        )
    )
    val streamHealth: StateFlow<SnapshotStreamHealth> = _streamHealth.asStateFlow()

    @Volatile
    private var cloudEnabled = true

    @Volatile
    private var serverSnapshotConfirmed = false

    @Volatile
    private var networkCallbackRegistered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        private var lastAvailable = false
        override fun onAvailable(network: android.net.Network) {
            val online = hasInternet()
            if (!lastAvailable && online && cloudEnabled) {
                reconnectStreams()
            }
            lastAvailable = online
        }
        override fun onLost(network: android.net.Network) {
            lastAvailable = hasInternet()
            if (!lastAvailable) {
                serverSnapshotConfirmed = false
                if (cloudEnabled) {
                    _syncState.value = "OFFLINE — KOLEJKA ZACHOWANA"
                }
                updateStreamHealth(
                    state = SnapshotHealthState.OFFLINE,
                    isFromCache = true,
                    hasPendingWrites = _pendingCount.value > 0,
                    errorMessage = null
                )
            }
        }
        override fun onCapabilitiesChanged(network: android.net.Network, capabilities: NetworkCapabilities) {
            val online = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            if (!online) {
                serverSnapshotConfirmed = false
                if (cloudEnabled) {
                    _syncState.value = "OFFLINE — KOLEJKA ZACHOWANA"
                }
                updateStreamHealth(
                    state = SnapshotHealthState.OFFLINE,
                    isFromCache = true,
                    hasPendingWrites = _pendingCount.value > 0,
                    errorMessage = null
                )
            } else if (!lastAvailable && cloudEnabled) {
                reconnectStreams()
            }
            lastAvailable = online
        }
    }

    private fun updateStreamHealth(
        state: SnapshotHealthState,
        isFromCache: Boolean,
        hasPendingWrites: Boolean,
        errorMessage: String? = null
    ) {
        val now = System.currentTimeMillis()
        val prev = _streamHealth.value
        _streamHealth.value = SnapshotStreamHealth(
            streamKey = AtypicalRepository.COLLECTION,
            label = "T1 / MRN",
            state = state,
            isFromCache = isFromCache,
            hasPendingWrites = hasPendingWrites,
            confirmedSubStreams = if (state == SnapshotHealthState.SERVER_LIVE) 1 else 0,
            totalSubStreams = 1,
            itemCount = _records.value.size,
            lastEventAtMs = now,
            lastServerConfirmedAtMs = if (state == SnapshotHealthState.SERVER_LIVE) now else prev.lastServerConfirmedAtMs,
            errorMessage = errorMessage
        )
    }

    init {
        // Migrate legacy SharedPreferences pending operations into Room queue if empty
        viewModelScope.launch {
            val legacy = loadPendingOperations()
            if (legacy.isNotEmpty()) {
                syncQueueRepository.migrateLegacyAtypicalPendingIfEmpty(legacy)
                // Clear legacy prefs once migrated to Room
                prefs.edit().remove(KEY_PENDING).apply()
            }
        }

        // Observe Room queue pending count
        viewModelScope.launch {
            syncQueueRepository.atypicalPendingCount.collect { count ->
                _pendingCount.value = count
            }
        }

        // Register connectivity callback for instant retry on network reconnection
        try {
            connectivity?.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = connectivity != null
        } catch (_: Exception) {
            networkCallbackRegistered = false
        }

        // Keep T1's auth state explicit: anonymous terminal sessions are not a Google operator.
        // On Google sign-in/out, update the status immediately and resume the persistent outbox.
        viewModelScope.launch {
            isCloudAuthenticated.collect { googleAuthenticated ->
                if (!googleAuthenticated) {
                    serverSnapshotConfirmed = false
                    _syncError.value = ""
                    if (cloudEnabled) {
                        _syncState.value = "WYMAGA LOGOWANIA GOOGLE — kolejka lokalna zachowana"
                    }
                    updateStreamHealth(
                        state = SnapshotHealthState.OFFLINE,
                        isFromCache = true,
                        hasPendingWrites = _pendingCount.value > 0
                    )
                } else if (cloudEnabled) {
                    _syncError.value = ""
                    _syncState.value = "ŁĄCZENIE Z FIRESTORE"
                    updateStreamHealth(
                        state = if (hasInternet()) SnapshotHealthState.CONNECTING else SnapshotHealthState.OFFLINE,
                        isFromCache = true,
                        hasPendingWrites = _pendingCount.value > 0
                    )
                    synchronizePending()
                }
            }
        }

        // Start observing before Google auth is restored. The repository waits for a
        // valid Google session and reattaches automatically after sign-in or reconnect.
        @OptIn(ExperimentalCoroutinesApi::class)
        viewModelScope.launch {
            combine(isCloudAuthenticated, streamRetryTrigger) { authOk, nonce ->
                authOk to nonce
            }.flatMapLatest { (authOk, _) ->
                if (!authOk) {
                    flowOf(
                        com.example.data.AtypicalRemoteSnapshot(
                            records = emptyList(),
                            isFromCache = true,
                            isConnected = false
                        )
                    )
                } else {
                    repository.observeRecords()
                }
            }
                .catch { error ->
                    serverSnapshotConfirmed = false
                    val errMsg = error.message ?: "Błąd połączenia z Firestore."
                    _syncError.value = errMsg
                    _syncState.value = "PONAWIANIE POŁĄCZENIA"
                    updateStreamHealth(
                        state = SnapshotHealthState.ERROR,
                        isFromCache = true,
                        hasPendingWrites = _pendingCount.value > 0,
                        errorMessage = errMsg
                    )
                }
                .collect { snapshot ->
                    if (!cloudEnabled) return@collect
                    if (!snapshot.isConnected) {
                        serverSnapshotConfirmed = false
                        val errMsg = snapshot.errorMessage.orEmpty()
                        _syncError.value = errMsg
                        _syncState.value = if (hasInternet()) "PONAWIANIE POŁĄCZENIA" else "OFFLINE — KOLEJKA ZACHOWANA"
                        updateStreamHealth(
                            state = if (hasInternet()) SnapshotHealthState.ERROR else SnapshotHealthState.OFFLINE,
                            isFromCache = true,
                            hasPendingWrites = snapshot.hasPendingWrites || _pendingCount.value > 0,
                            errorMessage = errMsg.ifBlank { null }
                        )
                        return@collect
                    }

                    _syncError.value = ""
                    if (snapshot.isFromCache) {
                        if (!serverSnapshotConfirmed) _syncState.value = "OCZEKUJE NA SERWER"
                        updateStreamHealth(
                            state = if (serverSnapshotConfirmed) SnapshotHealthState.SERVER_LIVE else SnapshotHealthState.CACHE_ONLY,
                            isFromCache = !serverSnapshotConfirmed,
                            hasPendingWrites = snapshot.hasPendingWrites || _pendingCount.value > 0
                        )
                    } else {
                        serverSnapshotConfirmed = true
                        mergeConfirmedRemoteSnapshot(snapshot.records)
                        updateStreamHealth(
                            state = SnapshotHealthState.SERVER_LIVE,
                            isFromCache = false,
                            hasPendingWrites = snapshot.hasPendingWrites || _pendingCount.value > 0
                        )
                        synchronizePending()
                    }
                }
        }

        // Retry the local outbox periodically; it is retained until Firestore confirms writes.
        viewModelScope.launch {
            while (isActive) {
                if (cloudEnabled) synchronizePending()
                delay(SYNC_INTERVAL_MS)
            }
        }
    }

    fun setCloudEnabled(enabled: Boolean) {
        cloudEnabled = enabled
        if (!enabled) {
            serverSnapshotConfirmed = false
            _syncState.value = "TRYB LOKALNY"
            updateStreamHealth(
                state = SnapshotHealthState.OFFLINE,
                isFromCache = true,
                hasPendingWrites = _pendingCount.value > 0
            )
        } else {
            synchronizeNow()
        }
    }

    fun reconnectStreams() {
        viewModelScope.launch {
            if (cloudEnabled && hasInternet()) {
                repository.ensureNetworkActive()
            }
            streamRetryTrigger.value += 1
            syncQueueRepository.resetCollectionBackoffForReconnect(FirestoreWriteOpEntity.COLLECTION_ATYPICAL)
            synchronizePending()
        }
    }

    fun synchronizeNow() {
        reconnectStreams()
    }

    fun addDocument(
        documentNumberInput: String,
        packageCount: Int,
        documentType: String,
        carrierSide: String,
        notes: String,
        operator: String
    ): Boolean {
        val documentNumber = documentNumberInput.trim().uppercase(Locale.ROOT).take(120)
        if (documentNumber.isBlank() || packageCount !in 1..MAX_PACKAGES_PER_DOCUMENT) return false

        val now = System.currentTimeMillis()
        val groupId = UUID.randomUUID().toString()
        val datePart = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(now))
        val created = (1..packageCount).map { index ->
            val suffix = UUID.randomUUID().toString().replace("-", "").take(8).uppercase(Locale.US)
            AtypicalRecord(
                id = "KK-NST-$datePart-$suffix",
                documentGroupId = groupId,
                documentNumber = documentNumber,
                documentType = documentType.trim().uppercase(Locale.ROOT).ifBlank { "T1" }.take(40),
                carrierSide = carrierSide.trim().uppercase(Locale.ROOT).ifBlank { "DHL" }.take(40),
                packageIndex = index,
                packageTotal = packageCount,
                status = STATUS_IN_WAREHOUSE,
                notes = notes.trim().take(1000),
                createdAt = now,
                updatedAt = now,
                createdBy = operator.trim().ifBlank { "Użytkownik" }.take(140)
            )
        }

        enqueueUpserts(created)
        return true
    }

    fun updateDocumentGroup(
        groupId: String,
        documentNumberInput: String,
        documentType: String,
        carrierSide: String,
        notes: String
    ): Boolean {
        val documentNumber = documentNumberInput.trim().uppercase(Locale.ROOT).take(120)
        if (groupId.isBlank() || documentNumber.isBlank()) return false

        val now = System.currentTimeMillis()
        val updated = _records.value
            .filter { it.documentGroupId == groupId }
            .map {
                it.copy(
                    documentNumber = documentNumber,
                    documentType = documentType.trim().uppercase(Locale.ROOT).ifBlank { "T1" }.take(40),
                    carrierSide = carrierSide.trim().uppercase(Locale.ROOT).ifBlank { "DHL" }.take(40),
                    notes = notes.trim().take(1000),
                    updatedAt = now
                )
            }

        if (updated.isEmpty()) return false
        enqueueUpserts(updated)
        return true
    }

    fun updatePackageStatus(recordId: String, status: String) {
        if (status !in setOf(STATUS_IN_WAREHOUSE, STATUS_RELEASED)) return
        val now = System.currentTimeMillis()
        val updated = _records.value.find { it.id == recordId }?.copy(
            status = status,
            updatedAt = now
        ) ?: return
        enqueueUpserts(listOf(updated))
    }

    fun attachPhoto(recordId: String, photoUri: String) {
        if (photoUri.isBlank()) return
        val updated = _records.value.find { it.id == recordId }?.copy(
            photoUri = photoUri,
            updatedAt = System.currentTimeMillis()
        ) ?: return
        enqueueUpserts(listOf(updated))
    }

    fun deletePackage(recordId: String, isAdmin: Boolean): Boolean {
        if (!isAdmin || recordId.isBlank()) return false
        val removed = _records.value.find { it.id == recordId } ?: return false
        val groupRecords = _records.value.filter { it.documentGroupId == removed.documentGroupId }
        val remainingIds = groupRecords.map { it.id }.filterNot { it == recordId }.toSet()
        val now = System.currentTimeMillis()
        val remainingInGroup = groupRecords
            .filterNot { it.id == recordId }
            .sortedBy { it.packageIndex }
            .mapIndexed { index, record ->
                record.copy(
                    packageIndex = index + 1,
                    packageTotal = remainingIds.size,
                    updatedAt = now
                )
            }

        val unaffected = _records.value.filter { it.documentGroupId != removed.documentGroupId }
        _records.value = (unaffected + remainingInGroup).sortedByDescending { it.createdAt }
        inFlightUpserts.remove(recordId)
        inFlightDeleteIds.add(recordId)
        remainingInGroup.forEach { rec ->
            inFlightDeleteIds.remove(rec.id)
            inFlightUpserts[rec.id] = rec
        }

        viewModelScope.launch {
            localQueueWriteMutex.withLock {
                try {
                    syncQueueRepository.enqueueAtypicalDelete(recordId)
                    syncQueueRepository.enqueueAtypicalUpserts(remainingInGroup)
                } finally {
                    inFlightDeleteIds.remove(recordId)
                    remainingInGroup.forEach { inFlightUpserts.remove(it.id) }
                }
            }
            if (cloudEnabled && hasInternet() && repository.isAvailable()) {
                synchronizePending()
            }
        }
        persistRecordsLocally()
        return true
    }

    fun deleteDocumentGroup(groupId: String, isAdmin: Boolean): Int {
        if (!isAdmin || groupId.isBlank()) return 0
        val removedRecords = _records.value.filter { it.documentGroupId == groupId }
        if (removedRecords.isEmpty()) return 0

        val removedIds = removedRecords.map { it.id }
        _records.value = _records.value.filterNot { it.documentGroupId == groupId }
        removedIds.forEach { recordId ->
            inFlightUpserts.remove(recordId)
            inFlightDeleteIds.add(recordId)
        }

        viewModelScope.launch {
            localQueueWriteMutex.withLock {
                try {
                    removedIds.forEach { recordId ->
                        syncQueueRepository.enqueueAtypicalDelete(recordId)
                    }
                } finally {
                    removedIds.forEach { inFlightDeleteIds.remove(it) }
                }
            }
            if (cloudEnabled && hasInternet() && repository.isAvailable()) {
                synchronizePending()
            }
        }
        persistRecordsLocally()
        return removedRecords.size
    }

    private fun enqueueUpserts(updatedRecords: List<AtypicalRecord>) {
        if (updatedRecords.isEmpty()) return
        val byId = updatedRecords.associateBy { it.id }
        _records.value = (_records.value.filterNot { it.id in byId.keys } + byId.values)
            .sortedByDescending { it.createdAt }
        updatedRecords.forEach { rec ->
            inFlightDeleteIds.remove(rec.id)
            inFlightUpserts[rec.id] = rec
        }

        viewModelScope.launch {
            localQueueWriteMutex.withLock {
                try {
                    syncQueueRepository.enqueueAtypicalUpserts(updatedRecords)
                } finally {
                    updatedRecords.forEach { inFlightUpserts.remove(it.id) }
                }
            }
            if (cloudEnabled && hasInternet() && repository.isAvailable()) {
                synchronizePending()
            }
        }
        persistRecordsLocally()
    }

    private suspend fun mergeConfirmedRemoteSnapshot(remoteRecords: List<AtypicalRecord>) {
        syncMutex.withLock {
            localQueueWriteMutex.withLock {
                val localById = _records.value.associateBy { it.id }
                val merged = remoteRecords.associate { remote ->
                    val local = localById[remote.id]
                    val preservedPhoto = local?.photoUri.orEmpty()
                    val chosen = if (local != null && local.updatedAt > remote.updatedAt) {
                        local
                    } else {
                        remote.copy(photoUri = preservedPhoto)
                    }
                    remote.id to chosen
                }.toMutableMap()

                // Apply any pending offline overlay from Room queue + synchronous in-flight edits
                val pendingOps = syncQueueRepository.getAllAtypicalOperations()
                pendingOps.forEach { (_, op) ->
                    when (op.kind) {
                        AtypicalRepository.OP_DELETE -> merged.remove(op.recordId)
                        AtypicalRepository.OP_UPSERT -> op.record?.let { pendingRecord ->
                            val existing = merged[pendingRecord.id]
                            if (existing == null || pendingRecord.updatedAt >= existing.updatedAt) {
                                merged[pendingRecord.id] = pendingRecord
                            }
                        }
                    }
                }
                inFlightDeleteIds.forEach { merged.remove(it) }
                inFlightUpserts.values.forEach { pendingRecord ->
                    val existing = merged[pendingRecord.id]
                    if (existing == null || pendingRecord.updatedAt >= existing.updatedAt) {
                        merged[pendingRecord.id] = pendingRecord
                    }
                }

                val nextSorted = merged.values.sortedByDescending { it.createdAt }
                if (_records.value != nextSorted) {
                    _records.value = nextSorted
                    persistRecordsLocally()
                }
                _syncState.value = "ONLINE"
            }
        }
    }

    private suspend fun synchronizePending() {
        if (!cloudEnabled) {
            _syncState.value = "TRYB LOKALNY"
            return
        }
        if (!repository.isAvailable()) {
            _syncState.value = "WYMAGA LOGOWANIA GOOGLE — kolejka lokalna zachowana"
            return
        }
        if (!hasInternet()) {
            _syncState.value = "OFFLINE — KOLEJKA ZACHOWANA"
            return
        }

        syncMutex.withLock {
            val readyOps = syncQueueRepository.getReadyAtypicalOperations()
            if (readyOps.isEmpty()) {
                _syncError.value = ""
                _syncState.value = if (serverSnapshotConfirmed) "ONLINE" else "OCZEKUJE NA SERWER"
                return@withLock
            }

            _isSyncing.value = true
            _syncState.value = "SYNCHRONIZACJA"
            try {
                val batch = readyOps.take(AtypicalRepository.MAX_BATCH_OPERATIONS)
                val atypicalOps = batch.map { it.second }
                repository.applyPendingOperations(atypicalOps)

                val confirmedPairs = batch.map { (entity, _) -> entity.opKey to entity.revisionId }
                syncQueueRepository.markConfirmed(confirmedPairs)

                _syncError.value = ""
                _syncState.value = "ONLINE"
            } catch (error: Exception) {
                _syncError.value = error.message ?: "Nie udało się zsynchronizować rejestru T1."
                _syncState.value = "BŁĄD — OPERACJE ZACHOWANE"
                val failedEntities = readyOps.take(AtypicalRepository.MAX_BATCH_OPERATIONS).map { it.first }
                syncQueueRepository.markBatchFailed(failedEntities, error.localizedMessage ?: "Błąd sieci")
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private fun hasInternet(): Boolean {
        val manager = connectivity ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun persistRecordsLocally() {
        val recordsJson = json.encodeToString(_records.value)
        prefs.edit()
            .putString(KEY_RECORDS, recordsJson)
            .apply()
    }

    private fun loadRecords(): List<AtypicalRecord> {
        val value = prefs.getString(KEY_RECORDS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<AtypicalRecord>>(value) }
            .getOrDefault(emptyList())
    }

    private fun loadPendingOperations(): List<AtypicalPendingOperation> {
        val value = prefs.getString(KEY_PENDING, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<AtypicalPendingOperation>>(value) }
            .getOrDefault(emptyList())
    }

    internal fun dispose() {
        if (networkCallbackRegistered) {
            runCatching { connectivity?.unregisterNetworkCallback(networkCallback) }
            networkCallbackRegistered = false
        }
    }

    override fun onCleared() {
        super.onCleared()
        dispose()
    }

    companion object {
        const val STATUS_IN_WAREHOUSE = "W MAGAZYNIE"
        const val STATUS_RELEASED = "WYDANA"
        const val MAX_PACKAGES_PER_DOCUMENT = 999
        private const val PREFS_NAME = "kapi_t1_register_v4"
        private const val KEY_RECORDS = "records_json"
        private const val KEY_PENDING = "pending_operations_json"
        private const val SYNC_INTERVAL_MS = 10_000L
    }
}
