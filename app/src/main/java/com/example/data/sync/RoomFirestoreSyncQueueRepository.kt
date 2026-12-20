package com.example.data.sync

import android.content.Context
import com.example.data.AtypicalPendingOperation
import com.example.data.AtypicalRecord
import com.example.data.AtypicalRepository
import com.example.data.PackageModel
import com.example.data.WarehouseLogEntry
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.min

class RoomFirestoreSyncQueueRepository(
    private val dao: FirestoreWriteQueueDao
) {
    constructor(context: Context) : this(SyncQueueDatabase.getInstance(context).firestoreWriteQueueDao())

    val allPendingOps: Flow<List<FirestoreWriteOpEntity>> = dao.observeAll()
    val totalPendingCount: Flow<Int> = dao.observeTotalCount()
    val packagesPendingCount: Flow<Int> = dao.observeCountForCollection(FirestoreWriteOpEntity.COLLECTION_PACKAGES)
    val atypicalPendingCount: Flow<Int> = dao.observeCountForCollection(FirestoreWriteOpEntity.COLLECTION_ATYPICAL)
    val auditPendingCount: Flow<Int> = dao.observeCountForCollection(FirestoreWriteOpEntity.COLLECTION_AUDIT_LOGS)
    val failedCount: Flow<Int> = dao.observeFailedCount()

    private fun nextRevision(): String = UUID.randomUUID().toString()

    private fun computeNextRetryAt(nowMillis: Long, retryCount: Int): Long {
        val exp = min(retryCount.coerceAtLeast(0), 6)
        val delayMs = (2_000L shl exp).coerceAtMost(120_000L)
        return nowMillis + delayMs
    }

    suspend fun enqueuePackageUpsert(pkg: PackageModel, deviceId: String = "") {
        val docId = pkg.id.ifBlank { pkg.awb }
        if (docId.isBlank()) return
        dao.upsert(
            FirestoreWriteOpEntity(
                opKey = "${FirestoreWriteOpEntity.COLLECTION_PACKAGES}:$docId",
                collection = FirestoreWriteOpEntity.COLLECTION_PACKAGES,
                documentId = docId,
                operationType = FirestoreWriteOpEntity.OP_UPSERT,
                payloadJson = encodePackage(pkg.copy(id = docId)),
                revisionId = nextRevision(),
                clientTimestamp = System.currentTimeMillis(),
                deviceId = deviceId
            )
        )
    }

    suspend fun enqueuePackageUpserts(packages: List<PackageModel>, deviceId: String = "") {
        val now = System.currentTimeMillis()
        val entities = packages.mapIndexedNotNull { idx, pkg ->
            val docId = pkg.id.ifBlank { pkg.awb }
            if (docId.isBlank()) return@mapIndexedNotNull null
            FirestoreWriteOpEntity(
                opKey = "${FirestoreWriteOpEntity.COLLECTION_PACKAGES}:$docId",
                collection = FirestoreWriteOpEntity.COLLECTION_PACKAGES,
                documentId = docId,
                operationType = FirestoreWriteOpEntity.OP_UPSERT,
                payloadJson = encodePackage(pkg.copy(id = docId)),
                revisionId = nextRevision(),
                clientTimestamp = now + idx,
                deviceId = deviceId
            )
        }
        if (entities.isNotEmpty()) dao.upsertAll(entities)
    }

    suspend fun enqueuePackageDelete(documentId: String, deviceId: String = "") {
        if (documentId.isBlank()) return
        dao.upsert(
            FirestoreWriteOpEntity(
                opKey = "${FirestoreWriteOpEntity.COLLECTION_PACKAGES}:$documentId",
                collection = FirestoreWriteOpEntity.COLLECTION_PACKAGES,
                documentId = documentId,
                operationType = FirestoreWriteOpEntity.OP_DELETE,
                payloadJson = "",
                revisionId = nextRevision(),
                clientTimestamp = System.currentTimeMillis(),
                deviceId = deviceId
            )
        )
    }

    suspend fun enqueueClearPackages(deviceId: String = "") {
        dao.enqueueClearCollection(
            FirestoreWriteOpEntity(
                opKey = "${FirestoreWriteOpEntity.COLLECTION_PACKAGES}:${FirestoreWriteOpEntity.CLEAR_DOC_ID}",
                collection = FirestoreWriteOpEntity.COLLECTION_PACKAGES,
                documentId = FirestoreWriteOpEntity.CLEAR_DOC_ID,
                operationType = FirestoreWriteOpEntity.OP_CLEAR_COLLECTION,
                payloadJson = "",
                revisionId = nextRevision(),
                clientTimestamp = System.currentTimeMillis(),
                deviceId = deviceId
            )
        )
    }

    suspend fun enqueueAtypicalUpserts(records: List<AtypicalRecord>, deviceId: String = "") {
        val now = System.currentTimeMillis()
        val entities = records.mapIndexedNotNull { idx, record ->
            if (record.id.isBlank()) return@mapIndexedNotNull null
            FirestoreWriteOpEntity(
                opKey = "${FirestoreWriteOpEntity.COLLECTION_ATYPICAL}:${record.id}",
                collection = FirestoreWriteOpEntity.COLLECTION_ATYPICAL,
                documentId = record.id,
                operationType = FirestoreWriteOpEntity.OP_UPSERT,
                payloadJson = encodeAtypicalRecord(record),
                revisionId = nextRevision(),
                clientTimestamp = now + idx,
                deviceId = deviceId
            )
        }
        if (entities.isNotEmpty()) dao.upsertAll(entities)
    }

    suspend fun enqueueAtypicalDelete(recordId: String, deviceId: String = "") {
        if (recordId.isBlank()) return
        dao.upsert(
            FirestoreWriteOpEntity(
                opKey = "${FirestoreWriteOpEntity.COLLECTION_ATYPICAL}:$recordId",
                collection = FirestoreWriteOpEntity.COLLECTION_ATYPICAL,
                documentId = recordId,
                operationType = FirestoreWriteOpEntity.OP_DELETE,
                payloadJson = "",
                revisionId = nextRevision(),
                clientTimestamp = System.currentTimeMillis(),
                deviceId = deviceId
            )
        )
    }

    suspend fun migrateLegacyAtypicalPendingIfEmpty(
        operations: List<AtypicalPendingOperation>,
        deviceId: String = ""
    ) {
        if (operations.isEmpty()) return
        val existing = dao.getForCollection(FirestoreWriteOpEntity.COLLECTION_ATYPICAL)
        if (existing.isEmpty()) {
            operations.forEach { op ->
                when (op.kind) {
                    AtypicalRepository.OP_DELETE -> enqueueAtypicalDelete(op.recordId, deviceId)
                    AtypicalRepository.OP_UPSERT -> op.record?.let { rec ->
                        enqueueAtypicalUpserts(listOf(rec), deviceId)
                    }
                }
            }
        }
    }

    suspend fun enqueueAuditLog(entry: WarehouseLogEntry, deviceId: String = "") {
        val docId = entry.id.ifBlank { UUID.randomUUID().toString() }
        dao.upsert(
            FirestoreWriteOpEntity(
                opKey = "${FirestoreWriteOpEntity.COLLECTION_AUDIT_LOGS}:$docId",
                collection = FirestoreWriteOpEntity.COLLECTION_AUDIT_LOGS,
                documentId = docId,
                operationType = FirestoreWriteOpEntity.OP_UPSERT,
                payloadJson = encodeAuditLog(entry.copy(id = docId)),
                revisionId = nextRevision(),
                clientTimestamp = System.currentTimeMillis(),
                deviceId = deviceId
            )
        )
    }

    suspend fun enqueueGateUserRole(username: String, roles: Set<String>, deviceId: String = "") {
        val clean = username.trim()
        if (clean.isBlank()) return
        val json = JSONObject().apply {
            put("username", clean)
            put("roles", JSONArray(roles.toList()))
        }.toString()
        dao.upsert(
            FirestoreWriteOpEntity(
                opKey = "${FirestoreWriteOpEntity.COLLECTION_GATE_USER_ROLES}:$clean",
                collection = FirestoreWriteOpEntity.COLLECTION_GATE_USER_ROLES,
                documentId = clean,
                operationType = FirestoreWriteOpEntity.OP_UPSERT,
                payloadJson = json,
                revisionId = nextRevision(),
                clientTimestamp = System.currentTimeMillis(),
                deviceId = deviceId
            )
        )
    }

    suspend fun getAllPackageOperations(): List<FirestoreWriteOpEntity> =
        dao.getForCollection(FirestoreWriteOpEntity.COLLECTION_PACKAGES)

    suspend fun getReadyPackageOperations(
        nowMillis: Long = System.currentTimeMillis(),
        limit: Int = 200
    ): List<FirestoreWriteOpEntity> =
        dao.getReadyForCollection(FirestoreWriteOpEntity.COLLECTION_PACKAGES, nowMillis, limit)

    suspend fun getAllAtypicalOperations(): List<Pair<FirestoreWriteOpEntity, AtypicalPendingOperation>> =
        dao.getForCollection(FirestoreWriteOpEntity.COLLECTION_ATYPICAL)
            .mapNotNull { entity -> entity.toAtypicalPendingPair() }

    suspend fun getReadyAtypicalOperations(
        nowMillis: Long = System.currentTimeMillis(),
        limit: Int = 200
    ): List<Pair<FirestoreWriteOpEntity, AtypicalPendingOperation>> =
        dao.getReadyForCollection(FirestoreWriteOpEntity.COLLECTION_ATYPICAL, nowMillis, limit)
            .mapNotNull { entity -> entity.toAtypicalPendingPair() }

    private fun FirestoreWriteOpEntity.toAtypicalPendingPair(): Pair<FirestoreWriteOpEntity, AtypicalPendingOperation>? {
        return when (operationType) {
            FirestoreWriteOpEntity.OP_DELETE -> this to AtypicalPendingOperation(
                operationId = revisionId,
                recordId = documentId,
                kind = AtypicalRepository.OP_DELETE,
                record = null,
                timestamp = clientTimestamp
            )
            FirestoreWriteOpEntity.OP_UPSERT -> {
                val decoded = decodeAtypicalRecord(payloadJson) ?: return null
                this to AtypicalPendingOperation(
                    operationId = revisionId,
                    recordId = decoded.id.ifBlank { documentId },
                    kind = AtypicalRepository.OP_UPSERT,
                    record = decoded,
                    timestamp = clientTimestamp
                )
            }
            else -> null
        }
    }

    suspend fun getReadyAuditLogs(
        nowMillis: Long = System.currentTimeMillis(),
        limit: Int = 100
    ): List<Pair<FirestoreWriteOpEntity, WarehouseLogEntry>> {
        return dao.getReadyForCollection(FirestoreWriteOpEntity.COLLECTION_AUDIT_LOGS, nowMillis, limit)
            .mapNotNull { entity ->
                decodeAuditLog(entity.payloadJson)?.let { entity to it }
            }
    }

    suspend fun getReadyGateUserRoles(
        nowMillis: Long = System.currentTimeMillis(),
        limit: Int = 100
    ): List<PendingGateRoleEntry> {
        return dao.getReadyForCollection(FirestoreWriteOpEntity.COLLECTION_GATE_USER_ROLES, nowMillis, limit)
            .mapNotNull { entity ->
                runCatching {
                    val obj = JSONObject(entity.payloadJson)
                    val uname = obj.optString("username", entity.documentId)
                    val arr = obj.optJSONArray("roles") ?: JSONArray()
                    val roles = (0 until arr.length()).mapNotNull { idx -> arr.optString(idx).takeIf { it.isNotBlank() } }.toSet()
                    PendingGateRoleEntry(
                        opKey = entity.opKey,
                        revisionId = entity.revisionId,
                        username = uname,
                        roles = roles,
                        retryCount = entity.retryCount
                    )
                }.getOrNull()
            }
    }

    suspend fun getPendingPackageOverlay(): PendingPackageOverlay {
        val ops = dao.getForCollection(FirestoreWriteOpEntity.COLLECTION_PACKAGES)
        if (ops.isEmpty()) return PendingPackageOverlay()
        val upserts = linkedMapOf<String, PackageModel>()
        val deletes = linkedSetOf<String>()
        var clearCutoff: Long? = null
        for (op in ops) {
            when (op.operationType) {
                FirestoreWriteOpEntity.OP_CLEAR_COLLECTION -> clearCutoff = op.clientTimestamp
                FirestoreWriteOpEntity.OP_DELETE -> {
                    upserts.remove(op.documentId)
                    deletes.add(op.documentId)
                }
                FirestoreWriteOpEntity.OP_UPSERT -> {
                    decodePackagePayload(op.payloadJson)?.let { pkg ->
                        deletes.remove(pkg.id)
                        upserts[pkg.id] = pkg
                    }
                }
            }
        }
        return PendingPackageOverlay(
            upsertsById = upserts,
            deleteIds = deletes,
            clearCutoffTimestamp = clearCutoff
        )
    }

    suspend fun markConfirmed(confirmed: List<Pair<String, String>>) {
        if (confirmed.isNotEmpty()) {
            dao.deleteConfirmedRevisions(confirmed)
        }
    }

    suspend fun markBatchFailed(ops: List<FirestoreWriteOpEntity>, error: String) {
        if (ops.isEmpty()) return
        val now = System.currentTimeMillis()
        dao.markBatchFailed(ops.map { it to computeNextRetryAt(now, it.retryCount) }, error)
    }

    suspend fun markSingleFailed(opKey: String, revisionId: String, retryCount: Int, error: String) {
        val next = computeNextRetryAt(System.currentTimeMillis(), retryCount)
        dao.markFailedIfRevisionMatches(opKey, revisionId, error, next)
    }

    suspend fun resetBackoffForReconnect() {
        dao.resetBackoffForReconnect()
    }

    suspend fun resetCollectionBackoffForReconnect(collection: String) {
        dao.resetCollectionBackoffForReconnect(collection)
    }

    fun decodePackagePayload(json: String): PackageModel? = decodePackage(json)

    fun encodePackage(pkg: PackageModel): String = JSONObject().apply {
        put("id", pkg.id)
        put("awb", pkg.awb)
        if (pkg.colli != null) put("colli", pkg.colli) else put("colli", JSONObject.NULL)
        if (pkg.weight != null) put("weight", pkg.weight) else put("weight", JSONObject.NULL)
        put("scanned", pkg.scanned)
        put("status", pkg.status)
        put("dest", pkg.dest)
        put("dateIn", pkg.dateIn)
        put("historyTime", pkg.historyTime ?: JSONObject.NULL)
        put("source", pkg.source)
        put("colliSource", pkg.colliSource)
        put("weightSource", pkg.weightSource)
    }.toString()

    fun decodePackage(json: String): PackageModel? = runCatching {
        if (json.isBlank()) return@runCatching null
        val obj = JSONObject(json)
        PackageModel(
            id = obj.optString("id", ""),
            awb = obj.optString("awb", ""),
            colli = if (obj.isNull("colli")) null else obj.optInt("colli"),
            weight = if (obj.isNull("weight")) null else obj.optDouble("weight"),
            scanned = obj.optInt("scanned", 0),
            status = obj.optString("status", "OCZEKIWANIE"),
            dest = obj.optString("dest", "BRAK"),
            dateIn = obj.optString("dateIn", ""),
            historyTime = if (obj.isNull("historyTime")) null else obj.optString("historyTime"),
            source = obj.optString("source", ""),
            colliSource = obj.optString("colliSource", ""),
            weightSource = obj.optString("weightSource", "")
        )
    }.getOrNull()

    fun encodeAtypicalRecord(record: AtypicalRecord): String = JSONObject().apply {
        put("id", record.id)
        put("documentGroupId", record.documentGroupId)
        put("documentNumber", record.documentNumber)
        put("documentType", record.documentType)
        put("carrierSide", record.carrierSide)
        put("packageIndex", record.packageIndex)
        put("packageTotal", record.packageTotal)
        put("status", record.status)
        put("notes", record.notes)
        put("photoUri", record.photoUri)
        put("createdAt", record.createdAt)
        put("updatedAt", record.updatedAt)
        put("createdBy", record.createdBy)
    }.toString()

    fun decodeAtypicalRecord(json: String): AtypicalRecord? = runCatching {
        if (json.isBlank()) return@runCatching null
        val obj = JSONObject(json)
        AtypicalRecord(
            id = obj.optString("id", ""),
            documentGroupId = obj.optString("documentGroupId", ""),
            documentNumber = obj.optString("documentNumber", ""),
            documentType = obj.optString("documentType", "T1"),
            carrierSide = obj.optString("carrierSide", "DHL"),
            packageIndex = obj.optInt("packageIndex", 1).coerceAtLeast(1),
            packageTotal = obj.optInt("packageTotal", 1).coerceAtLeast(1),
            status = obj.optString("status", "W MAGAZYNIE"),
            notes = obj.optString("notes", ""),
            photoUri = obj.optString("photoUri", ""),
            createdAt = obj.optLong("createdAt", 0L),
            updatedAt = obj.optLong("updatedAt", 0L),
            createdBy = obj.optString("createdBy", "")
        )
    }.getOrNull()

    fun encodeAuditLog(entry: WarehouseLogEntry): String = JSONObject().apply {
        put("id", entry.id)
        put("timestamp", entry.timestamp)
        put("type", entry.type)
        put("message", entry.message)
        put("details", entry.details)
        put("user", entry.user)
    }.toString()

    fun decodeAuditLog(json: String): WarehouseLogEntry? = runCatching {
        if (json.isBlank()) return@runCatching null
        val obj = JSONObject(json)
        WarehouseLogEntry(
            id = obj.optString("id", ""),
            timestamp = obj.optString("timestamp", ""),
            type = obj.optString("type", ""),
            message = obj.optString("message", ""),
            details = obj.optString("details", ""),
            user = obj.optString("user", "")
        )
    }.getOrNull()
}
