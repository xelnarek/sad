package com.example.data.sync

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "firestore_write_queue",
    indices = [
        Index(value = ["collection", "clientTimestamp"]),
        Index(value = ["status", "nextRetryAt", "clientTimestamp"])
    ]
)
data class FirestoreWriteOpEntity(
    @PrimaryKey val opKey: String,
    val collection: String,
    val documentId: String,
    val operationType: String,
    val payloadJson: String,
    val revisionId: String,
    val clientTimestamp: Long,
    val deviceId: String = "",
    val retryCount: Int = 0,
    val lastError: String = "",
    val nextRetryAt: Long = 0L,
    val status: String = STATUS_PENDING
) {
    companion object {
        const val CLEAR_DOC_ID = "__CLEAR_ALL__"
        const val COLLECTION_ATYPICAL = "atypical_records"
        const val COLLECTION_AUDIT_LOGS = "audit_logs"
        const val COLLECTION_GATE_USER_ROLES = "gate_user_roles"
        const val COLLECTION_PACKAGES = "packages"

        const val OP_CLEAR_COLLECTION = "CLEAR_COLLECTION"
        const val OP_DELETE = "DELETE"
        const val OP_UPSERT = "UPSERT"

        const val STATUS_FAILED = "FAILED"
        const val STATUS_IN_FLIGHT = "IN_FLIGHT"
        const val STATUS_PENDING = "PENDING"
    }
}
