package com.example.gate

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

internal object GateFirestoreMapper {

    fun deliveryCreateMap(delivery: GateDelivery, uid: String): Map<String, Any> {
        val cleanOrigin = delivery.originKind.takeIf { it == "OBCE" || it == "PIERWOTNE" } ?: "PIERWOTNE"
        val cleanCir = delivery.cirStatus?.takeIf { it == "OK" || it == "IRREGULARITY" }
        return buildMap {
            put("reference", delivery.reference)
            put("kind", delivery.kind.name)
            put("supplier", delivery.supplier)
            put("plannedUnits", delivery.plannedUnits)
            delivery.grossWeightKg?.let { put("grossWeightKg", it) }
            put("alley", delivery.alley)
            put("notes", delivery.notes)
            put("createdAt", delivery.createdAt)
            put("updatedAt", delivery.updatedAt)
            delivery.closedAt?.let { put("closedAt", it) }
            delivery.ramp?.let { put("ramp", it) }
            delivery.arrivedAt?.let { put("arrivedAt", it) }
            delivery.plannedAt?.let { put("plannedAt", it) }
            delivery.slotStartTime?.let { put("slotStartTime", it) }
            delivery.slotEndTime?.let { put("slotEndTime", it) }
            put("principal", delivery.principal)
            put("bookingRef", delivery.bookingRef)
            put("fileHbl", delivery.fileHbl)
            put("shipper", delivery.shipper)
            put("consignee", delivery.consignee)
            put("etd", delivery.etd)
            put("originKind", cleanOrigin)
            delivery.adrUnCode?.takeIf { it.isNotBlank() }?.let { put("adrUnCode", it) }
            delivery.adrClass?.takeIf { it.isNotBlank() }?.let { put("adrClass", it) }
            delivery.adrPackingGroup?.takeIf { it.isNotBlank() }?.let { put("adrPackingGroup", it) }
            put("adrNotes", delivery.adrNotes)
            put("sealNumbers", delivery.sealNumbers)
            cleanCir?.let { put("cirStatus", it) }
            put("cirNotes", delivery.cirNotes)
            delivery.reportSentAt?.let { put("reportSentAt", it) }
            delivery.reportSentBy?.takeIf { it.isNotBlank() }?.let { put("reportSentBy", it) }
            put("priority", delivery.priority.name)
            delivery.containerType?.takeIf { it.isNotBlank() }?.let { put("containerType", it) }
            delivery.containerNumber?.takeIf { it.isNotBlank() }?.let { put("containerNumber", it) }
            delivery.cutOffAt?.let { put("cutOffAt", it) }
            put("createdByUid", uid)
            put("updatedByUid", uid)
            put("serverCreatedAt", FieldValue.serverTimestamp())
            put("serverUpdatedAt", FieldValue.serverTimestamp())
        }
    }

    fun deliveryUpdateMap(delivery: GateDelivery, uid: String): Map<String, Any> {
        val cleanOrigin = delivery.originKind.takeIf { it == "OBCE" || it == "PIERWOTNE" } ?: "PIERWOTNE"
        val cleanCir = delivery.cirStatus?.takeIf { it == "OK" || it == "IRREGULARITY" }
        return mapOf(
            "reference" to delivery.reference,
            "kind" to delivery.kind.name,
            "supplier" to delivery.supplier,
            "plannedUnits" to delivery.plannedUnits,
            "grossWeightKg" to (delivery.grossWeightKg ?: FieldValue.delete()),
            "alley" to delivery.alley,
            "notes" to delivery.notes,
            "updatedAt" to delivery.updatedAt,
            "closedAt" to (delivery.closedAt ?: FieldValue.delete()),
            "ramp" to (delivery.ramp ?: FieldValue.delete()),
            "arrivedAt" to (delivery.arrivedAt ?: FieldValue.delete()),
            "plannedAt" to (delivery.plannedAt ?: FieldValue.delete()),
            "slotStartTime" to (delivery.slotStartTime ?: FieldValue.delete()),
            "slotEndTime" to (delivery.slotEndTime ?: FieldValue.delete()),
            "principal" to delivery.principal,
            "bookingRef" to delivery.bookingRef,
            "fileHbl" to delivery.fileHbl,
            "shipper" to delivery.shipper,
            "consignee" to delivery.consignee,
            "etd" to delivery.etd,
            "originKind" to cleanOrigin,
            "adrUnCode" to (delivery.adrUnCode?.takeIf { it.isNotBlank() } ?: FieldValue.delete()),
            "adrClass" to (delivery.adrClass?.takeIf { it.isNotBlank() } ?: FieldValue.delete()),
            "adrPackingGroup" to (delivery.adrPackingGroup?.takeIf { it.isNotBlank() } ?: FieldValue.delete()),
            "adrNotes" to delivery.adrNotes,
            "sealNumbers" to delivery.sealNumbers,
            "cirStatus" to (cleanCir ?: FieldValue.delete()),
            "cirNotes" to delivery.cirNotes,
            "reportSentAt" to (delivery.reportSentAt ?: FieldValue.delete()),
            "reportSentBy" to (delivery.reportSentBy?.takeIf { it.isNotBlank() } ?: FieldValue.delete()),
            "priority" to delivery.priority.name,
            "containerType" to (delivery.containerType?.takeIf { it.isNotBlank() } ?: FieldValue.delete()),
            "containerNumber" to (delivery.containerNumber?.takeIf { it.isNotBlank() } ?: FieldValue.delete()),
            "cutOffAt" to (delivery.cutOffAt ?: FieldValue.delete()),
            "updatedByUid" to uid,
            "serverUpdatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun unitCreateMap(unit: GateUnit, uid: String): Map<String, Any> {
        val cleanOrigin = unit.origin.takeIf { it == "OBCE" || it == "PIERWOTNE" } ?: "OBCE"
        val cleanUnitType = unit.unitType.trim().ifBlank { "PALETA" }.take(60)
        val cleanPackageCount = unit.packageCount.coerceIn(1, 100000)
        val cleanLengthCm = unit.lengthCm?.takeIf { it > 0.0 }
        val cleanWidthCm = unit.widthCm?.takeIf { it > 0.0 }
        val cleanHeightCm = unit.heightCm?.takeIf { it > 0.0 }
        return buildMap {
            put("deliveryId", unit.deliveryId)
            put("externalCode", unit.externalCode)
            put("unitType", cleanUnitType)
            cleanLengthCm?.let { put("lengthCm", it) }
            cleanWidthCm?.let { put("widthCm", it) }
            cleanHeightCm?.let { put("heightCm", it) }
            put("state", unit.state.name)
            unit.dispatchId?.let { put("dispatchId", it) }
            unit.blockedReason?.let { put("blockedReason", it) }
            unit.blockedAt?.let { put("blockedAt", it) }
            put("origin", cleanOrigin)
            put("packageCount", cleanPackageCount)
            unit.grossWeightKg?.takeIf { it >= 0.0 }?.let { put("grossWeightKg", it) }
            put("location", unit.location)
            unit.sealNumber.takeIf { it.isNotBlank() }?.let { put("sealNumber", it) }
            put("createdBy", unit.createdBy)
            put("createdAt", unit.createdAt)
            put("updatedAt", unit.updatedAt)
            put("createdByUid", uid)
            put("updatedByUid", uid)
            put("serverCreatedAt", FieldValue.serverTimestamp())
            put("serverUpdatedAt", FieldValue.serverTimestamp())
        }
    }

    fun unitUpdateMap(unit: GateUnit, uid: String): Map<String, Any> {
        val cleanOrigin = unit.origin.takeIf { it == "OBCE" || it == "PIERWOTNE" } ?: "OBCE"
        val cleanUnitType = unit.unitType.trim().ifBlank { "PALETA" }.take(60)
        val cleanPackageCount = unit.packageCount.coerceIn(1, 100000)
        val cleanLengthCm = unit.lengthCm?.takeIf { it > 0.0 }
        val cleanWidthCm = unit.widthCm?.takeIf { it > 0.0 }
        val cleanHeightCm = unit.heightCm?.takeIf { it > 0.0 }
        return mapOf(
            "deliveryId" to unit.deliveryId,
            "externalCode" to unit.externalCode,
            "unitType" to cleanUnitType,
            "lengthCm" to (cleanLengthCm ?: FieldValue.delete()),
            "widthCm" to (cleanWidthCm ?: FieldValue.delete()),
            "heightCm" to (cleanHeightCm ?: FieldValue.delete()),
            "state" to unit.state.name,
            "dispatchId" to (unit.dispatchId ?: FieldValue.delete()),
            "blockedReason" to (unit.blockedReason ?: FieldValue.delete()),
            "blockedAt" to (unit.blockedAt ?: FieldValue.delete()),
            "origin" to cleanOrigin,
            "packageCount" to cleanPackageCount,
            "grossWeightKg" to (unit.grossWeightKg?.takeIf { it >= 0.0 } ?: FieldValue.delete()),
            "location" to unit.location,
            "sealNumber" to (unit.sealNumber.takeIf { it.isNotBlank() } ?: FieldValue.delete()),
            "createdBy" to unit.createdBy,
            "updatedAt" to unit.updatedAt,
            "updatedByUid" to uid,
            "serverUpdatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun dispatchCreateMap(dispatch: GateDispatch, uid: String): Map<String, Any> = buildMap {
        put("reference", dispatch.reference)
        put("vehicle", dispatch.vehicle)
        put("driver", dispatch.carrier)
        put("createdAt", dispatch.createdAt)
        put("updatedAt", dispatch.updatedAt)
        dispatch.completedAt?.let { put("completedAt", it) }
        dispatch.ramp?.let { put("ramp", it) }
        dispatch.slotStartTime?.let { put("slotStartTime", it) }
        dispatch.slotEndTime?.let { put("slotEndTime", it) }
        put("createdByUid", uid)
        put("updatedByUid", uid)
        put("serverCreatedAt", FieldValue.serverTimestamp())
        put("serverUpdatedAt", FieldValue.serverTimestamp())
    }

    fun dispatchUpdateMap(dispatch: GateDispatch, uid: String): Map<String, Any> = mapOf(
        "reference" to dispatch.reference,
        "vehicle" to dispatch.vehicle,
        "driver" to dispatch.carrier,
        "updatedAt" to dispatch.updatedAt,
        "completedAt" to (dispatch.completedAt ?: FieldValue.delete()),
        "ramp" to (dispatch.ramp ?: FieldValue.delete()),
        "slotStartTime" to (dispatch.slotStartTime ?: FieldValue.delete()),
        "slotEndTime" to (dispatch.slotEndTime ?: FieldValue.delete()),
        "updatedByUid" to uid,
        "serverUpdatedAt" to FieldValue.serverTimestamp()
    )

    fun dispatchUnitCreateMap(row: Triple<String, String, Long?>, uid: String): Map<String, Any> = buildMap {
        put("dispatchId", row.first)
        put("unitId", row.second)
        row.third?.let { put("loadedAt", it) }
        put("createdByUid", uid)
        put("updatedByUid", uid)
        put("serverCreatedAt", FieldValue.serverTimestamp())
        put("serverUpdatedAt", FieldValue.serverTimestamp())
    }

    fun dispatchUnitUpdateMap(row: Triple<String, String, Long?>, uid: String): Map<String, Any> = mapOf(
        "dispatchId" to row.first,
        "unitId" to row.second,
        "loadedAt" to (row.third ?: FieldValue.delete()),
        "updatedByUid" to uid,
        "serverUpdatedAt" to FieldValue.serverTimestamp()
    )

    fun photoCreateMap(photo: GatePhoto, uid: String): Map<String, Any> = buildMap {
        put("deliveryId", photo.deliveryId)
        put("relativePath", photo.relativePath)
        put("displayName", photo.displayName)
        photo.storagePath?.let { put("storagePath", it) }
        photo.remoteUrl?.let { put("remoteUrl", it) }
        put("syncStatus", photo.syncStatus.name)
        put("category", photo.category.name)
        put("createdAt", photo.createdAt)
        put("updatedAt", photo.updatedAt)
        put("createdByUid", uid)
        put("updatedByUid", uid)
        put("serverCreatedAt", FieldValue.serverTimestamp())
        put("serverUpdatedAt", FieldValue.serverTimestamp())
    }

    fun photoUpdateMap(photo: GatePhoto, uid: String): Map<String, Any> = mapOf(
        "deliveryId" to photo.deliveryId,
        "relativePath" to photo.relativePath,
        "displayName" to photo.displayName,
        "storagePath" to (photo.storagePath ?: FieldValue.delete()),
        "remoteUrl" to (photo.remoteUrl ?: FieldValue.delete()),
        "syncStatus" to photo.syncStatus.name,
        "category" to photo.category.name,
        "updatedAt" to photo.updatedAt,
        "updatedByUid" to uid,
        "serverUpdatedAt" to FieldValue.serverTimestamp()
    )

    fun photoSyncedCreateMap(
        photo: GatePhoto,
        uid: String,
        storagePath: String,
        downloadUrl: String?,
        now: Long
    ): Map<String, Any> = buildMap {
        put("deliveryId", photo.deliveryId)
        put("relativePath", photo.relativePath)
        put("displayName", photo.displayName)
        put("storagePath", storagePath)
        if (!downloadUrl.isNullOrBlank()) put("remoteUrl", downloadUrl)
        put("syncStatus", GateSyncStatus.SYNCED.name)
        put("category", photo.category.name)
        put("createdAt", photo.createdAt)
        put("updatedAt", now)
        put("createdByUid", uid)
        put("updatedByUid", uid)
        put("serverCreatedAt", FieldValue.serverTimestamp())
        put("serverUpdatedAt", FieldValue.serverTimestamp())
    }

    fun photoSyncedUpdateMap(
        photo: GatePhoto,
        uid: String,
        storagePath: String,
        downloadUrl: String?,
        now: Long
    ): Map<String, Any> = mapOf(
        "storagePath" to storagePath,
        "remoteUrl" to (downloadUrl ?: FieldValue.delete()),
        "syncStatus" to GateSyncStatus.SYNCED.name,
        "category" to photo.category.name,
        "updatedAt" to now,
        "updatedByUid" to uid,
        "serverUpdatedAt" to FieldValue.serverTimestamp()
    )

    fun auditCreateMap(ev: GateAuditEvent, uid: String): Map<String, Any> = buildMap {
        ev.deliveryId?.let { put("deliveryId", it) }
        ev.unitCode?.let { put("unitCode", it) }
        put("action", ev.action)
        put("details", ev.details)
        put("createdAt", ev.createdAt)
        put("createdByUid", uid)
        put("serverCreatedAt", FieldValue.serverTimestamp())
    }

    fun reopenCreateMap(ev: GateDispatchReopenEvent, uid: String): Map<String, Any> = mapOf(
        "dispatchId" to ev.dispatchId,
        "reason" to ev.reason,
        "reopenedBy" to ev.reopenedBy,
        "previousCompletedAt" to ev.previousCompletedAt,
        "reopenedAt" to ev.reopenedAt,
        "createdByUid" to uid,
        "serverCreatedAt" to FieldValue.serverTimestamp()
    )

    fun transportCreateMap(visit: GateTransportVisit, uid: String): Map<String, Any> = buildMap {
        put("name", "${visit.licensePlate} • ${visit.carrier}".trim(' ', '•'))
        put("company", visit.carrier)
        put("licensePlate", visit.licensePlate)
        put("phone", "")
        put("badgeNumber", visit.referenceNumber)
        visit.deliveryId?.let { put("deliveryId", it) }
        visit.dispatchId?.let { put("dispatchId", it) }
        put("checkInTime", visit.checkInTime)
        visit.checkOutTime?.let { put("checkOutTime", it) }
        put("status", visit.status.name)
        put("notes", visit.notes)
        put("createdAt", visit.checkInTime)
        put("updatedAt", visit.updatedAt)
        put("createdByUid", uid)
        put("updatedByUid", uid)
        put("serverCreatedAt", FieldValue.serverTimestamp())
        put("serverUpdatedAt", FieldValue.serverTimestamp())
    }

    fun transportUpdateMap(visit: GateTransportVisit, uid: String): Map<String, Any> = mapOf(
        "name" to "${visit.licensePlate} • ${visit.carrier}".trim(' ', '•'),
        "company" to visit.carrier,
        "licensePlate" to visit.licensePlate,
        "phone" to "",
        "badgeNumber" to visit.referenceNumber,
        "deliveryId" to (visit.deliveryId ?: FieldValue.delete()),
        "dispatchId" to (visit.dispatchId ?: FieldValue.delete()),
        "checkInTime" to visit.checkInTime,
        "checkOutTime" to (visit.checkOutTime ?: FieldValue.delete()),
        "status" to visit.status.name,
        "notes" to visit.notes,
        "updatedAt" to visit.updatedAt,
        "updatedByUid" to uid,
        "serverUpdatedAt" to FieldValue.serverTimestamp()
    )

    fun docToDelivery(doc: DocumentSnapshot): GateDelivery? {
        val ref = doc.getString("reference") ?: return null
        val kindStr = doc.getString("kind") ?: return null
        val kind = runCatching { GateDeliveryKind.valueOf(kindStr) }.getOrNull() ?: return null
        val createdAt = doc.getLong("createdAt")
            ?: doc.getTimestamp("serverCreatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: return null
        return GateDelivery(
            id = doc.id,
            reference = ref,
            kind = kind,
            supplier = doc.getString("supplier").orEmpty(),
            plannedUnits = (doc.getLong("plannedUnits") ?: 0L).toInt(),
            grossWeightKg = doc.getDouble("grossWeightKg"),
            alley = doc.getString("alley").orEmpty(),
            notes = doc.getString("notes").orEmpty(),
            createdAt = createdAt,
            closedAt = doc.getLong("closedAt"),
            ramp = doc.getString("ramp"),
            arrivedAt = doc.getLong("arrivedAt"),
            plannedAt = doc.getLong("plannedAt"),
            slotStartTime = doc.getLong("slotStartTime"),
            slotEndTime = doc.getLong("slotEndTime"),
            updatedAt = doc.getLong("updatedAt") ?: createdAt,
            principal = doc.getString("principal").orEmpty(),
            bookingRef = doc.getString("bookingRef").orEmpty(),
            fileHbl = doc.getString("fileHbl").orEmpty(),
            shipper = doc.getString("shipper").orEmpty(),
            consignee = doc.getString("consignee").orEmpty(),
            etd = doc.getString("etd").orEmpty(),
            originKind = doc.getString("originKind")?.takeIf { it.isNotBlank() } ?: "PIERWOTNE",
            adrUnCode = doc.getString("adrUnCode"),
            adrClass = doc.getString("adrClass"),
            adrPackingGroup = doc.getString("adrPackingGroup"),
            adrNotes = doc.getString("adrNotes").orEmpty(),
            sealNumbers = doc.getString("sealNumbers").orEmpty(),
            cirStatus = doc.getString("cirStatus"),
            cirNotes = doc.getString("cirNotes").orEmpty(),
            reportSentAt = doc.getLong("reportSentAt"),
            reportSentBy = doc.getString("reportSentBy"),
            priority = GateDeliveryPriority.fromRaw(doc.getString("priority")),
            containerType = doc.getString("containerType"),
            containerNumber = doc.getString("containerNumber"),
            cutOffAt = doc.getLong("cutOffAt")
        )
    }

    fun docToUnit(doc: DocumentSnapshot): GateUnit? {
        val deliveryId = doc.getString("deliveryId") ?: return null
        val externalCode = doc.getString("externalCode") ?: return null
        val stateStr = doc.getString("state") ?: return null
        val state = runCatching { GateUnitState.valueOf(stateStr) }.getOrNull() ?: return null
        val createdAt = doc.getLong("createdAt")
            ?: doc.getTimestamp("serverCreatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: return null
        return GateUnit(
            id = doc.id,
            deliveryId = deliveryId,
            externalCode = externalCode,
            unitType = doc.getString("unitType") ?: "PALETA",
            lengthCm = doc.getDouble("lengthCm"),
            widthCm = doc.getDouble("widthCm"),
            heightCm = doc.getDouble("heightCm"),
            state = state,
            dispatchId = doc.getString("dispatchId"),
            createdAt = createdAt,
            blockedReason = doc.getString("blockedReason"),
            blockedAt = doc.getLong("blockedAt"),
            updatedAt = doc.getLong("updatedAt") ?: createdAt,
            origin = doc.getString("origin")?.takeIf { it.isNotBlank() } ?: "OBCE",
            packageCount = (doc.getLong("packageCount") ?: 1L).toInt(),
            grossWeightKg = doc.getDouble("grossWeightKg"),
            location = doc.getString("location").orEmpty(),
            sealNumber = doc.getString("sealNumber").orEmpty(),
            createdBy = doc.getString("createdBy").orEmpty()
        )
    }

    fun docToDispatch(doc: DocumentSnapshot): GateDispatch? {
        val ref = doc.getString("reference") ?: return null
        val vehicle = doc.getString("vehicle") ?: return null
        val createdAt = doc.getLong("createdAt")
            ?: doc.getTimestamp("serverCreatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: return null
        return GateDispatch(
            id = doc.id,
            reference = ref,
            vehicle = vehicle,
            carrier = doc.getString("driver").orEmpty(),
            createdAt = createdAt,
            completedAt = doc.getLong("completedAt"),
            slotStartTime = doc.getLong("slotStartTime"),
            slotEndTime = doc.getLong("slotEndTime"),
            ramp = doc.getString("ramp"),
            updatedAt = doc.getLong("updatedAt") ?: createdAt
        )
    }

    fun docToDispatchUnit(doc: DocumentSnapshot): Triple<String, String, Long?>? {
        val dId = doc.getString("dispatchId") ?: return null
        val uId = doc.getString("unitId") ?: return null
        val loadedAt = doc.getLong("loadedAt")
        return Triple(dId, uId, loadedAt)
    }

    fun docToPhoto(doc: DocumentSnapshot): GatePhoto? {
        val deliveryId = doc.getString("deliveryId") ?: return null
        val createdAt = doc.getLong("createdAt")
            ?: doc.getTimestamp("serverCreatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: return null
        val syncStatus = runCatching { GateSyncStatus.valueOf(doc.getString("syncStatus") ?: "SYNCED") }
            .getOrDefault(GateSyncStatus.SYNCED)
        val category = runCatching { GatePhotoCategory.valueOf(doc.getString("category") ?: "OTHER") }
            .getOrDefault(GatePhotoCategory.OTHER)
        return GatePhoto(
            id = doc.id,
            deliveryId = deliveryId,
            relativePath = doc.getString("relativePath").orEmpty(),
            displayName = doc.getString("displayName") ?: "Zdjęcie dostawy",
            createdAt = createdAt,
            storagePath = doc.getString("storagePath"),
            remoteUrl = doc.getString("remoteUrl"),
            syncStatus = syncStatus,
            updatedAt = doc.getLong("updatedAt") ?: createdAt,
            category = category
        )
    }

    fun docToAudit(doc: DocumentSnapshot): GateAuditEvent? {
        val action = doc.getString("action") ?: return null
        val details = doc.getString("details") ?: return null
        val createdAt = doc.getLong("createdAt")
            ?: doc.getTimestamp("serverCreatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: return null
        return GateAuditEvent(
            id = doc.id,
            deliveryId = doc.getString("deliveryId"),
            unitCode = doc.getString("unitCode"),
            action = action,
            details = details,
            createdAt = createdAt
        )
    }

    fun docToReopen(doc: DocumentSnapshot): GateDispatchReopenEvent? {
        val dispatchId = doc.getString("dispatchId") ?: return null
        val reason = doc.getString("reason") ?: return null
        val reopenedBy = doc.getString("reopenedBy") ?: return null
        val previousCompletedAt = doc.getLong("previousCompletedAt") ?: return null
        val reopenedAt = doc.getLong("reopenedAt") ?: return null
        return GateDispatchReopenEvent(
            id = doc.id,
            dispatchId = dispatchId,
            reason = reason,
            reopenedBy = reopenedBy,
            previousCompletedAt = previousCompletedAt,
            reopenedAt = reopenedAt
        )
    }

    fun docToTransport(doc: DocumentSnapshot): GateTransportVisit? {
        val rawName = doc.getString("name")
        val licensePlate = doc.getString("licensePlate") ?: return null
        val company = doc.getString("company").orEmpty()
        val carrier = company.ifBlank { rawName.orEmpty() }
        if (carrier.isBlank() && rawName == null) return null
        val checkInTime = doc.getLong("checkInTime")
            ?: doc.getTimestamp("serverCreatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: return null
        val statusStr = doc.getString("status") ?: GateTransportStatus.CHECKED_IN.name
        val status = runCatching { GateTransportStatus.valueOf(statusStr) }.getOrDefault(GateTransportStatus.CHECKED_IN)
        return GateTransportVisit(
            id = doc.id,
            licensePlate = licensePlate,
            carrier = carrier,
            referenceNumber = doc.getString("badgeNumber").orEmpty(),
            deliveryId = doc.getString("deliveryId"),
            dispatchId = doc.getString("dispatchId"),
            checkInTime = checkInTime,
            checkOutTime = doc.getLong("checkOutTime"),
            status = status,
            notes = doc.getString("notes").orEmpty(),
            updatedAt = doc.getLong("updatedAt") ?: checkInTime
        )
    }
}
