package com.example.gate

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase

internal object GateStoreSyncMergeDelegate {

    fun mergeRemoteDeliveries(
        store: GateStore,
        db: SQLiteDatabase,
        items: List<GateDelivery>,
        allowPrune: Boolean
    ): Boolean {
        if (items.isEmpty() && !allowPrune) return false
        var modified = false
        db.beginTransaction()
        try {
            val pendingIds = store.pendingEntityIds(db, GateStore.ENTITY_DELIVERY)
            val remoteIds = items.map { it.id }.toSet()
            items.forEach { remote ->
                if (remote.id in pendingIds) return@forEach
                val localUpdatedAt = db.rawQuery(
                    "SELECT updated_at FROM gate_deliveries WHERE id=?",
                    arrayOf(remote.id)
                ).use { c -> if (c.moveToFirst()) c.getLong(0) else null }

                val values = ContentValues().apply {
                    put("id", remote.id)
                    put("reference", remote.reference)
                    put("kind", remote.kind.name)
                    put("supplier", remote.supplier)
                    put("planned_units", remote.plannedUnits)
                    if (remote.grossWeightKg != null) put("gross_weight_kg", remote.grossWeightKg) else putNull("gross_weight_kg")
                    put("alley", remote.alley)
                    put("notes", remote.notes)
                    put("created_at", remote.createdAt)
                    if (remote.closedAt != null) put("closed_at", remote.closedAt) else putNull("closed_at")
                    if (remote.ramp != null) put("ramp", remote.ramp) else putNull("ramp")
                    if (remote.arrivedAt != null) put("arrival_at", remote.arrivedAt) else putNull("arrival_at")
                    if (remote.plannedAt != null) put("planned_at", remote.plannedAt) else putNull("planned_at")
                    if (remote.slotStartTime != null) put("slot_start_time", remote.slotStartTime) else putNull("slot_start_time")
                    if (remote.slotEndTime != null) put("slot_end_time", remote.slotEndTime) else putNull("slot_end_time")
                    put("principal", remote.principal)
                    put("booking_ref", remote.bookingRef)
                    put("file_hbl", remote.fileHbl)
                    put("shipper", remote.shipper)
                    put("consignee", remote.consignee)
                    put("etd", remote.etd)
                    put("origin_kind", remote.originKind.ifBlank { "PIERWOTNE" })
                    if (!remote.adrUnCode.isNullOrBlank()) put("adr_un_code", remote.adrUnCode) else putNull("adr_un_code")
                    if (!remote.adrClass.isNullOrBlank()) put("adr_class", remote.adrClass) else putNull("adr_class")
                    if (!remote.adrPackingGroup.isNullOrBlank()) put("adr_packing_group", remote.adrPackingGroup) else putNull("adr_packing_group")
                    put("adr_notes", remote.adrNotes)
                    put("seal_numbers", remote.sealNumbers)
                    if (!remote.cirStatus.isNullOrBlank()) put("cir_status", remote.cirStatus) else putNull("cir_status")
                    put("cir_notes", remote.cirNotes)
                    if (remote.reportSentAt != null) put("report_sent_at", remote.reportSentAt) else putNull("report_sent_at")
                    if (!remote.reportSentBy.isNullOrBlank()) put("report_sent_by", remote.reportSentBy) else putNull("report_sent_by")
                    put("priority", remote.priority.name)
                    if (!remote.containerType.isNullOrBlank()) put("container_type", remote.containerType) else putNull("container_type")
                    if (!remote.containerNumber.isNullOrBlank()) put("container_number", remote.containerNumber) else putNull("container_number")
                    if (remote.cutOffAt != null) put("cut_off_at", remote.cutOffAt) else putNull("cut_off_at")
                    put("updated_at", remote.updatedAt)
                }
                if (localUpdatedAt == null) {
                    if (db.insertWithOnConflict("gate_deliveries", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L) {
                        modified = true
                    }
                } else if (remote.updatedAt >= localUpdatedAt) {
                    if (db.update("gate_deliveries", values, "id=?", arrayOf(remote.id)) > 0) {
                        modified = true
                    }
                }
            }
            if (allowPrune) {
                val localIds = db.rawQuery("SELECT id FROM gate_deliveries", null).use { c ->
                    buildList { while (c.moveToNext()) add(c.getString(0)) }
                }
                localIds.forEach { localId ->
                    if (localId !in remoteIds && localId !in pendingIds) {
                        val hasChildren = db.rawQuery(
                            "SELECT 1 FROM gate_units WHERE delivery_id=? UNION ALL SELECT 1 FROM gate_photos WHERE delivery_id=? LIMIT 1",
                            arrayOf(localId, localId)
                        ).use { it.moveToFirst() }
                        if (!hasChildren && db.delete("gate_deliveries", "id=?", arrayOf(localId)) > 0) {
                            modified = true
                        }
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            if (db.inTransaction()) db.endTransaction()
        }
        return modified
    }

    fun mergeRemoteUnits(
        store: GateStore,
        db: SQLiteDatabase,
        items: List<GateUnit>,
        allowPrune: Boolean
    ): Boolean {
        if (items.isEmpty() && !allowPrune) return false
        var modified = false
        db.beginTransaction()
        try {
            val pendingIds = store.pendingEntityIds(db, GateStore.ENTITY_UNIT)
            val remoteIds = items.map { it.id }.toSet()
            items.forEach { remote ->
                if (remote.id in pendingIds) return@forEach
                val deliveryExists = db.rawQuery("SELECT 1 FROM gate_deliveries WHERE id=?", arrayOf(remote.deliveryId)).use { it.moveToFirst() }
                if (!deliveryExists) return@forEach

                val localUpdatedAt = db.rawQuery(
                    "SELECT updated_at FROM gate_units WHERE id=?",
                    arrayOf(remote.id)
                ).use { c -> if (c.moveToFirst()) c.getLong(0) else null }

                val values = ContentValues().apply {
                    put("id", remote.id)
                    put("delivery_id", remote.deliveryId)
                    put("external_code", remote.externalCode)
                    put("unit_type", remote.unitType)
                    if (remote.lengthCm != null) put("length_cm", remote.lengthCm) else putNull("length_cm")
                    if (remote.widthCm != null) put("width_cm", remote.widthCm) else putNull("width_cm")
                    if (remote.heightCm != null) put("height_cm", remote.heightCm) else putNull("height_cm")
                    put("state", remote.state.name)
                    if (remote.dispatchId != null) put("dispatch_id", remote.dispatchId) else putNull("dispatch_id")
                    put("created_at", remote.createdAt)
                    if (remote.blockedReason != null) put("blocked_reason", remote.blockedReason) else putNull("blocked_reason")
                    if (remote.blockedAt != null) put("blocked_at", remote.blockedAt) else putNull("blocked_at")
                    put("origin", remote.origin.ifBlank { "OBCE" })
                    put("package_count", remote.packageCount.coerceAtLeast(0))
                    if (remote.grossWeightKg != null) put("gross_weight_kg", remote.grossWeightKg) else putNull("gross_weight_kg")
                    put("location", remote.location)
                    if (!remote.sealNumber.isNullOrBlank()) put("seal_number", remote.sealNumber) else putNull("seal_number")
                    put("created_by", remote.createdBy)
                    put("updated_at", remote.updatedAt)
                }
                if (localUpdatedAt == null) {
                    if (db.insertWithOnConflict("gate_units", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L) {
                        modified = true
                    }
                } else if (remote.updatedAt >= localUpdatedAt) {
                    if (db.update("gate_units", values, "id=?", arrayOf(remote.id)) > 0) {
                        modified = true
                    }
                }
            }
            if (allowPrune) {
                val localIds = db.rawQuery("SELECT id FROM gate_units", null).use { c ->
                    buildList { while (c.moveToNext()) add(c.getString(0)) }
                }
                localIds.forEach { localId ->
                    if (localId !in remoteIds && localId !in pendingIds) {
                        val hasDispatchLink = db.rawQuery(
                            "SELECT 1 FROM gate_dispatch_units WHERE unit_id=? LIMIT 1",
                            arrayOf(localId)
                        ).use { it.moveToFirst() }
                        if (!hasDispatchLink && db.delete("gate_units", "id=?", arrayOf(localId)) > 0) {
                            modified = true
                        }
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            if (db.inTransaction()) db.endTransaction()
        }
        return modified
    }

    fun mergeRemoteDispatches(
        store: GateStore,
        db: SQLiteDatabase,
        items: List<GateDispatch>,
        allowPrune: Boolean
    ): Boolean {
        if (items.isEmpty() && !allowPrune) return false
        var modified = false
        db.beginTransaction()
        try {
            val pendingIds = store.pendingEntityIds(db, GateStore.ENTITY_DISPATCH)
            val remoteIds = items.map { it.id }.toSet()
            items.forEach { remote ->
                if (remote.id in pendingIds) return@forEach
                val localUpdatedAt = db.rawQuery(
                    "SELECT updated_at FROM gate_dispatches WHERE id=?",
                    arrayOf(remote.id)
                ).use { c -> if (c.moveToFirst()) c.getLong(0) else null }

                val values = ContentValues().apply {
                    put("id", remote.id)
                    put("reference", remote.reference)
                    put("vehicle", remote.vehicle)
                    put("driver", remote.carrier)
                    put("created_at", remote.createdAt)
                    if (remote.completedAt != null) put("completed_at", remote.completedAt) else putNull("completed_at")
                    if (remote.slotStartTime != null) put("slot_start_time", remote.slotStartTime) else putNull("slot_start_time")
                    if (remote.slotEndTime != null) put("slot_end_time", remote.slotEndTime) else putNull("slot_end_time")
                    if (remote.ramp != null) put("ramp", remote.ramp) else putNull("ramp")
                    put("updated_at", remote.updatedAt)
                }
                if (localUpdatedAt == null) {
                    if (db.insertWithOnConflict("gate_dispatches", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L) {
                        modified = true
                    }
                } else if (remote.updatedAt >= localUpdatedAt) {
                    if (db.update("gate_dispatches", values, "id=?", arrayOf(remote.id)) > 0) {
                        modified = true
                    }
                }
            }
            if (allowPrune) {
                val localIds = db.rawQuery("SELECT id FROM gate_dispatches", null).use { c ->
                    buildList { while (c.moveToNext()) add(c.getString(0)) }
                }
                localIds.forEach { localId ->
                    if (localId !in remoteIds && localId !in pendingIds) {
                        val hasChildren = db.rawQuery(
                            "SELECT 1 FROM gate_dispatch_units WHERE dispatch_id=? UNION ALL SELECT 1 FROM gate_dispatch_reopen_history WHERE dispatch_id=? LIMIT 1",
                            arrayOf(localId, localId)
                        ).use { it.moveToFirst() }
                        if (!hasChildren && db.delete("gate_dispatches", "id=?", arrayOf(localId)) > 0) {
                            modified = true
                        }
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            if (db.inTransaction()) db.endTransaction()
        }
        return modified
    }

    fun mergeRemoteDispatchUnits(
        store: GateStore,
        db: SQLiteDatabase,
        items: List<Triple<String, String, Long?>>,
        allowPrune: Boolean
    ): Boolean {
        if (items.isEmpty() && !allowPrune) return false
        var modified = false
        db.beginTransaction()
        try {
            val pendingIds = store.pendingEntityIds(db, GateStore.ENTITY_DISPATCH_UNIT)
            val pendingUnitIds = store.pendingEntityIds(db, GateStore.ENTITY_UNIT)
            val remotePairs = items.map { it.first to it.second }.toSet()
            items.forEach { (dispatchId, unitId, loadedAt) ->
                if (GateStore.assignmentDocId(dispatchId, unitId) in pendingIds) return@forEach
                val dispatchExists = db.rawQuery("SELECT 1 FROM gate_dispatches WHERE id=?", arrayOf(dispatchId)).use { it.moveToFirst() }
                val unitExists = db.rawQuery("SELECT 1 FROM gate_units WHERE id=?", arrayOf(unitId)).use { it.moveToFirst() }
                if (!dispatchExists || !unitExists) return@forEach
                db.insertWithOnConflict(
                    "gate_dispatch_units",
                    null,
                    ContentValues().apply {
                        put("dispatch_id", dispatchId)
                        put("unit_id", unitId)
                        if (loadedAt != null) put("loaded_at", loadedAt) else putNull("loaded_at")
                    },
                    SQLiteDatabase.CONFLICT_REPLACE
                )
                modified = true
            }
            if (allowPrune) {
                val localPairs = db.rawQuery("SELECT dispatch_id, unit_id FROM gate_dispatch_units", null).use { c ->
                    buildList { while (c.moveToNext()) add(c.getString(0) to c.getString(1)) }
                }
                localPairs.forEach { (dispatchId, unitId) ->
                    val docId = GateStore.assignmentDocId(dispatchId, unitId)
                    if ((dispatchId to unitId) !in remotePairs &&
                        docId !in pendingIds &&
                        unitId !in pendingUnitIds
                    ) {
                        if (db.delete("gate_dispatch_units", "dispatch_id=? AND unit_id=?", arrayOf(dispatchId, unitId)) > 0) {
                            modified = true
                        }
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            if (db.inTransaction()) db.endTransaction()
        }
        return modified
    }

    fun mergeRemotePhotos(
        store: GateStore,
        db: SQLiteDatabase,
        items: List<GatePhoto>,
        allowPrune: Boolean
    ): Boolean {
        if (items.isEmpty() && !allowPrune) return false
        var modified = false
        db.beginTransaction()
        try {
            val pendingIds = store.pendingEntityIds(db, GateStore.ENTITY_PHOTO)
            val remoteIds = items.map { it.id }.toSet()
            items.forEach { remote ->
                if (remote.id in pendingIds) return@forEach
                val deliveryExists = db.rawQuery("SELECT 1 FROM gate_deliveries WHERE id=?", arrayOf(remote.deliveryId)).use { it.moveToFirst() }
                if (!deliveryExists) return@forEach

                val existing = db.rawQuery(
                    "SELECT updated_at, relative_path FROM gate_photos WHERE id=?",
                    arrayOf(remote.id)
                ).use { c ->
                    if (c.moveToFirst()) c.getLong(0) to c.getString(1) else null
                }
                val relPath = existing?.second ?: remote.relativePath.ifBlank { "gate/photos/${remote.id}.jpg" }
                val values = ContentValues().apply {
                    put("id", remote.id)
                    put("delivery_id", remote.deliveryId)
                    put("relative_path", relPath)
                    put("display_name", remote.displayName)
                    put("created_at", remote.createdAt)
                    if (!remote.storagePath.isNullOrBlank()) put("storage_path", remote.storagePath)
                    if (!remote.remoteUrl.isNullOrBlank()) put("remote_url", remote.remoteUrl)
                    put("sync_status", remote.syncStatus.name)
                    put("category", remote.category.name)
                    put("updated_at", remote.updatedAt)
                }
                if (existing == null) {
                    if (db.insertWithOnConflict("gate_photos", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L) {
                        modified = true
                    }
                } else if (remote.updatedAt >= existing.first) {
                    if (db.update("gate_photos", values, "id=?", arrayOf(remote.id)) > 0) {
                        modified = true
                    }
                }
            }
            if (allowPrune) {
                val localIds = db.rawQuery("SELECT id FROM gate_photos", null).use { c ->
                    buildList { while (c.moveToNext()) add(c.getString(0)) }
                }
                localIds.forEach { localId ->
                    if (localId !in remoteIds && localId !in pendingIds) {
                        if (db.delete("gate_photos", "id=?", arrayOf(localId)) > 0) {
                            modified = true
                        }
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            if (db.inTransaction()) db.endTransaction()
        }
        return modified
    }

    fun clearAuditLog(
        store: GateStore,
        db: SQLiteDatabase,
        queueCloudDeletes: Boolean
    ): List<String> {
        val now = System.currentTimeMillis()
        var deletedIds: List<String> = emptyList()
        db.beginTransaction()
        try {
            deletedIds = db.rawQuery("SELECT id FROM gate_audit", null).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0)) }
            }
            db.delete("gate_audit", null, null)
            db.delete("gate_sync_outbox", "entity_type=?", arrayOf(GateStore.ENTITY_AUDIT))
            if (queueCloudDeletes) {
                deletedIds.forEach { auditId ->
                    store.enqueueOutbox(db, GateStore.ENTITY_AUDIT, auditId, GateStore.OP_DELETE, now)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            if (db.inTransaction()) db.endTransaction()
        }
        return deletedIds
    }

    fun wipeAllGateData(
        store: GateStore,
        db: SQLiteDatabase,
        queueCloudDeletes: Boolean
    ): GateWipeSummary {
        val now = System.currentTimeMillis()
        val summary: GateWipeSummary
        db.beginTransaction()
        try {
            val deliveryIds = db.rawQuery("SELECT id FROM gate_deliveries", null).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0)) }
            }
            val unitIds = db.rawQuery("SELECT id FROM gate_units", null).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0)) }
            }
            val dispatchIds = db.rawQuery("SELECT id FROM gate_dispatches", null).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0)) }
            }
            val dispatchUnitIds = db.rawQuery("SELECT dispatch_id, unit_id FROM gate_dispatch_units", null).use { c ->
                buildList { while (c.moveToNext()) add(GateStore.assignmentDocId(c.getString(0), c.getString(1))) }
            }
            val photosData = db.rawQuery("SELECT id, relative_path, storage_path FROM gate_photos", null).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(Triple(c.getString(0), c.getString(1), if (c.isNull(2)) null else c.getString(2)))
                    }
                }
            }
            val transportIds = db.rawQuery("SELECT id FROM gate_drivers", null).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0)) }
            }
            val auditIds = db.rawQuery("SELECT id FROM gate_audit", null).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0)) }
            }
            val reopenIds = db.rawQuery("SELECT id FROM gate_dispatch_reopen_history", null).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0)) }
            }

            db.delete("gate_dispatch_units", null, null)
            db.delete("gate_dispatch_reopen_history", null, null)
            db.delete("gate_photos", null, null)
            db.delete("gate_units", null, null)
            db.delete("gate_drivers", null, null)
            db.delete("gate_deliveries", null, null)
            db.delete("gate_dispatches", null, null)
            db.delete("gate_audit", null, null)
            db.delete("gate_sync_outbox", null, null)

            if (queueCloudDeletes) {
                dispatchUnitIds.forEach { store.enqueueOutbox(db, GateStore.ENTITY_DISPATCH_UNIT, it, GateStore.OP_DELETE, now) }
                reopenIds.forEach { store.enqueueOutbox(db, GateStore.ENTITY_REOPEN, it, GateStore.OP_DELETE, now) }
                photosData.forEach { store.enqueueOutbox(db, GateStore.ENTITY_PHOTO, it.first, GateStore.OP_DELETE, now) }
                unitIds.forEach { store.enqueueOutbox(db, GateStore.ENTITY_UNIT, it, GateStore.OP_DELETE, now) }
                transportIds.forEach { store.enqueueOutbox(db, GateStore.ENTITY_TRANSPORT, it, GateStore.OP_DELETE, now) }
                deliveryIds.forEach { store.enqueueOutbox(db, GateStore.ENTITY_DELIVERY, it, GateStore.OP_DELETE, now) }
                dispatchIds.forEach { store.enqueueOutbox(db, GateStore.ENTITY_DISPATCH, it, GateStore.OP_DELETE, now) }
                auditIds.forEach { store.enqueueOutbox(db, GateStore.ENTITY_AUDIT, it, GateStore.OP_DELETE, now) }
            }

            summary = GateWipeSummary(
                deliveriesCount = deliveryIds.size,
                unitsCount = unitIds.size,
                dispatchesCount = dispatchIds.size,
                photosCount = photosData.size,
                transportsCount = transportIds.size,
                auditCount = auditIds.size,
                reopenCount = reopenIds.size,
                photoPaths = photosData.mapNotNull { it.second.takeIf { p -> p.isNotBlank() } },
                storagePaths = photosData.mapNotNull { it.third?.takeIf { p -> p.isNotBlank() } }
            )
            db.setTransactionSuccessful()
        } finally {
            if (db.inTransaction()) db.endTransaction()
        }
        return summary
    }

    fun mergeRemoteAudit(
        store: GateStore,
        db: SQLiteDatabase,
        items: List<GateAuditEvent>,
        allowPrune: Boolean
    ): Boolean {
        if (items.isEmpty() && !allowPrune) return false
        var modified = false
        db.beginTransaction()
        try {
            val pendingIds = store.pendingEntityIds(db, GateStore.ENTITY_AUDIT)
            val remoteIds = items.map { it.id }.toSet()
            items.forEach { remote ->
                if (remote.id in pendingIds) return@forEach
                val inserted = db.insertWithOnConflict(
                    "gate_audit",
                    null,
                    ContentValues().apply {
                        put("id", remote.id)
                        if (remote.deliveryId != null) put("delivery_id", remote.deliveryId)
                        if (remote.unitCode != null) put("unit_code", remote.unitCode)
                        put("action", remote.action)
                        put("details", remote.details)
                        put("created_at", remote.createdAt)
                    },
                    SQLiteDatabase.CONFLICT_IGNORE
                )
                if (inserted != -1L) modified = true
            }
            if (allowPrune) {
                val localIds = db.rawQuery("SELECT id FROM gate_audit", null).use { c ->
                    buildList { while (c.moveToNext()) add(c.getString(0)) }
                }
                localIds.forEach { localId ->
                    if (localId !in remoteIds && localId !in pendingIds) {
                        if (db.delete("gate_audit", "id=?", arrayOf(localId)) > 0) {
                            modified = true
                        }
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            if (db.inTransaction()) db.endTransaction()
        }
        return modified
    }

    fun mergeRemoteReopenHistory(
        store: GateStore,
        db: SQLiteDatabase,
        items: List<GateDispatchReopenEvent>,
        allowPrune: Boolean
    ): Boolean {
        if (items.isEmpty() && !allowPrune) return false
        var modified = false
        db.beginTransaction()
        try {
            val pendingIds = store.pendingEntityIds(db, GateStore.ENTITY_REOPEN)
            val remoteIds = items.map { it.id }.toSet()
            items.forEach { remote ->
                if (remote.id in pendingIds) return@forEach
                val dispatchExists = db.rawQuery("SELECT 1 FROM gate_dispatches WHERE id=?", arrayOf(remote.dispatchId)).use { it.moveToFirst() }
                if (!dispatchExists) return@forEach
                val inserted = db.insertWithOnConflict(
                    "gate_dispatch_reopen_history",
                    null,
                    ContentValues().apply {
                        put("id", remote.id)
                        put("dispatch_id", remote.dispatchId)
                        put("reason", remote.reason)
                        put("reopened_by", remote.reopenedBy)
                        put("previous_completed_at", remote.previousCompletedAt)
                        put("reopened_at", remote.reopenedAt)
                    },
                    SQLiteDatabase.CONFLICT_IGNORE
                )
                if (inserted != -1L) modified = true
            }
            if (allowPrune) {
                val localIds = db.rawQuery("SELECT id FROM gate_dispatch_reopen_history", null).use { c ->
                    buildList { while (c.moveToNext()) add(c.getString(0)) }
                }
                localIds.forEach { localId ->
                    if (localId !in remoteIds && localId !in pendingIds) {
                        if (db.delete("gate_dispatch_reopen_history", "id=?", arrayOf(localId)) > 0) {
                            modified = true
                        }
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            if (db.inTransaction()) db.endTransaction()
        }
        return modified
    }
}
