package com.example.data.sync

import com.example.data.PackageModel

data class PendingGateRoleEntry(
    val opKey: String,
    val revisionId: String,
    val username: String,
    val roles: Set<String>,
    val retryCount: Int
)

data class PendingPackageOverlay(
    val upsertsById: Map<String, PackageModel> = emptyMap(),
    val deleteIds: Set<String> = emptySet(),
    val clearCutoffTimestamp: Long? = null
)
