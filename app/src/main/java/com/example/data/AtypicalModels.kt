package com.example.data

import kotlinx.serialization.Serializable

@Serializable
data class AtypicalRecord(
    val id: String = "",
    val documentGroupId: String = "",
    val documentNumber: String = "",
    val documentType: String = "T1",
    val carrierSide: String = "DHL",
    val packageIndex: Int = 1,
    val packageTotal: Int = 1,
    val status: String = "W MAGAZYNIE",
    val notes: String = "",
    val photoUri: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val createdBy: String = ""
)

data class AtypicalRemoteSnapshot(
    val records: List<AtypicalRecord> = emptyList(),
    val isFromCache: Boolean = false,
    val hasPendingWrites: Boolean = false,
    val isConnected: Boolean = true,
    val errorMessage: String? = null
)

@Serializable
data class AtypicalPendingOperation(
    val operationId: String = "",
    val recordId: String = "",
    val kind: String = AtypicalRepository.OP_UPSERT,
    val record: AtypicalRecord? = null,
    val timestamp: Long = System.currentTimeMillis()
)
