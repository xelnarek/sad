package com.example.data

import com.google.firebase.FirebaseApp
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * T1/MRN cloud access requires a verified Google Firebase Authentication session.
 */
internal fun hasValidWarehouseSession(uid: String?): Boolean {
    if (uid.isNullOrBlank()) return false
    val googleUser = DeviceAuthManager.currentGoogleUser() ?: return false
    return googleUser.uid == uid
}

/**
 * Isolated repository for the T1 / MRN register.
 * It never reads or writes the standard "packages" collection.
 */
class AtypicalRepository(
    private val isNetworkOnlineProvider: () -> Boolean = { true }
) {
    private val firestore: FirebaseFirestore?
        get() = runCatching {
            val app = FirebaseApp.getInstance()
            FirestoreDatabaseProvider.getDatabase(app.applicationContext)
        }.getOrNull()

    private val recordsRef get() = firestore?.collection(COLLECTION)

    /** Emits whether a valid verified Google account is currently authenticated. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun authStateFlow(): Flow<Boolean> = callbackFlow {
        val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull()
        if (auth == null) {
            trySend(false)
            close()
            return@callbackFlow
        }
        trySend(DeviceAuthManager.isVerifiedGoogleUser(auth.currentUser))
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(DeviceAuthManager.isVerifiedGoogleUser(firebaseAuth.currentUser))
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    /**
     * T1/MRN synchronizes as soon as a verified Google Firebase session is present.
     */
    fun isAvailable(): Boolean {
        if (firestore == null) return false
        return runCatching {
            DeviceAuthManager.isVerifiedGoogleUser(FirebaseAuth.getInstance().currentUser)
        }.getOrDefault(false)
    }

    suspend fun ensureNetworkActive() {
        runCatching {
            withTimeoutOrNull(3_000L) {
                firestore?.enableNetwork()?.await()
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeRecords(): Flow<AtypicalRemoteSnapshot> {
        val collection = recordsRef
            ?: return flowOf(AtypicalRemoteSnapshot(emptyList(), isFromCache = true, isConnected = false,
                errorMessage = "Firestore nie jest dostępny."))

        val retryDelaysMs = longArrayOf(1000L, 2000L, 4000L, 10000L)
        return flow {
            var retryAttempt = 0
            var tokenRefreshTried = false
            var lastRecords = emptyList<AtypicalRecord>()

            // Keep the stream alive while auth is being restored. This allows T1/MRN
            // to reconnect after Google sign-in without requiring an app restart.
            while (currentCoroutineContext().isActive) {
                if (!isAvailable()) {
                    delay(1500L)
                    continue
                }

                var serverConfirmed = false
                try {
                    callbackFlow {
                        val registration = collection.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                            if (error != null) {
                                close(error)
                            } else if (snapshot != null) {
                                val records = snapshot.documents.mapNotNull { it.toAtypicalRecord() }
                                trySend(
                                    AtypicalRemoteSnapshot(
                                        records = records,
                                        isFromCache = snapshot.metadata.isFromCache,
                                        hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                                        isConnected = true
                                    )
                                )
                            }
                        }
                        awaitClose { registration.remove() }
                    }.collect { snapshot ->
                        lastRecords = snapshot.records
                        emit(snapshot)
                        if (!snapshot.isFromCache) {
                            serverConfirmed = true
                            retryAttempt = 0
                            tokenRefreshTried = false
                        }
                    }

                    if (!currentCoroutineContext().isActive) break
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    val firestoreEx = error as? com.google.firebase.firestore.FirebaseFirestoreException
                    val isPermissionDenied = firestoreEx?.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
                    var permDiagnosticOverride: String? = null
                    if (isPermissionDenied) {
                        val recovery = runCatching {
                            DeviceAuthManager.verifyOrInvalidateSessionOnPermissionDenied(
                                isNetworkOnline = isNetworkOnlineProvider()
                            )
                        }.onFailure { if (it is CancellationException) throw it }.getOrNull()
                        if (recovery?.refreshedValid == true && !tokenRefreshTried) {
                            tokenRefreshTried = true
                            continue
                        }
                        if (recovery?.sessionInvalidated == true) {
                            val diag = recovery.diagnosticMessage
                                ?: "Sesja Google wygasła lub pochodzi ze sklonowanego profilu — zaloguj się ponownie."
                            emit(
                                AtypicalRemoteSnapshot(
                                    records = lastRecords,
                                    isFromCache = true,
                                    isConnected = false,
                                    errorMessage = diag
                                )
                            )
                            break
                        }
                        if (recovery?.refreshedValid == true) {
                            permDiagnosticOverride = recovery.serverRejectionReason
                                ?: "Odmowa Firestore T1/MRN (PERMISSION_DENIED) mimo sesji Google — sprawdź App Check lub reguły Firestore."
                        }
                    }
                    Log.e("AtypicalRealtime", "T1/MRN listener failed; reconnecting", error)
                    emit(
                        AtypicalRemoteSnapshot(
                            records = lastRecords,
                            isFromCache = true,
                            isConnected = false,
                            errorMessage = permDiagnosticOverride
                                ?: error.localizedMessage
                                ?: "Utracono połączenie z rejestrem T1/MRN."
                        )
                    )
                    if (serverConfirmed) retryAttempt = 0
                }

                val waitMs = retryDelaysMs[minOf(retryAttempt, retryDelaysMs.lastIndex)]
                retryAttempt++
                delay(waitMs)
            }
        }.flowOn(Dispatchers.IO)
    }

    /**
     * Applies at most 450 operations atomically. The ViewModel coalesces
     * pending operations by record ID before sending them.
     */
    suspend fun applyPendingOperations(operations: List<AtypicalPendingOperation>) {
        if (operations.isEmpty()) return
        require(operations.size <= MAX_BATCH_OPERATIONS) {
            "Batch T1 przekracza bezpieczny limit $MAX_BATCH_OPERATIONS operacji."
        }

        if (!isAvailable()) error("Brak aktywnej sesji Firebase — włącz połączenie z chmurą, aby synchronizować T1.")
        val db = firestore ?: error("Firebase Firestore nie jest dostępny.")
        val collection = db.collection(COLLECTION)
        val batch = db.batch()

        operations.forEach { operation ->
            val document = collection.document(operation.recordId)
            when (operation.kind) {
                OP_DELETE -> batch.delete(document)
                OP_UPSERT -> {
                    val record = operation.record
                        ?: error("Brak danych rekordu dla operacji ${operation.operationId}.")
                    batch.set(document, record.toCloudMap())
                }
                else -> error("Nieznany typ operacji T1: ${operation.kind}")
            }
        }

        batch.commit().await()
    }

    private fun DocumentSnapshot.toAtypicalRecord(): AtypicalRecord? {
        val idValue = getString("id") ?: id
        if (idValue.isBlank()) return null

        return AtypicalRecord(
            id = idValue,
            documentGroupId = getString("documentGroupId").orEmpty(),
            documentNumber = getString("documentNumber").orEmpty(),
            documentType = getString("documentType") ?: "T1",
            carrierSide = getString("carrierSide") ?: "DHL",
            packageIndex = (getLong("packageIndex") ?: 1L).toInt().coerceAtLeast(1),
            packageTotal = (getLong("packageTotal") ?: 1L).toInt().coerceAtLeast(1),
            status = getString("status") ?: "W MAGAZYNIE",
            notes = getString("notes").orEmpty(),
            // Images stay on the device; do not reconstruct a remote URI.
            photoUri = "",
            createdAt = getLong("createdAt") ?: 0L,
            updatedAt = getLong("updatedAt") ?: 0L,
            createdBy = getString("createdBy").orEmpty()
        )
    }

    private fun AtypicalRecord.toCloudMap(): Map<String, Any> {
        val safeId = id.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").take(140).ifBlank { "KK-NST-0" }
        return mapOf(
            "id" to safeId,
            "documentGroupId" to documentGroupId.trim().take(140),
            "documentNumber" to documentNumber.trim().ifBlank { "—" }.take(120),
            "documentType" to documentType.trim().ifBlank { "T1" }.take(40),
            "carrierSide" to carrierSide.trim().ifBlank { "DHL" }.take(40),
            "packageIndex" to packageIndex.coerceIn(1, 10_000),
            "packageTotal" to packageTotal.coerceIn(1, 10_000),
            "status" to status.trim().ifBlank { "W MAGAZYNIE" }.take(60),
            "notes" to notes.trim().take(1000),
            "createdAt" to createdAt.coerceAtLeast(0L),
            "updatedAt" to updatedAt.coerceAtLeast(0L),
            "createdBy" to createdBy.trim().take(140)
        )
    }

    companion object {
        const val COLLECTION = "atypical_records"
        const val OP_UPSERT = "UPSERT"
        const val OP_DELETE = "DELETE"
        const val MAX_BATCH_OPERATIONS = 450
    }
}
