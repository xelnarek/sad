package com.example.gate

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.util.UUID

internal fun Cursor.toGateTransportVisit(): GateTransportVisit {
    val rawName = getString(1)
    val rawCompany = getString(2)
    val carrier = rawCompany.ifBlank { rawName }
    return GateTransportVisit(
        id = getString(0),
        licensePlate = getString(3),
        carrier = carrier,
        referenceNumber = getString(5),
        deliveryId = if (isNull(6)) null else getString(6),
        dispatchId = if (isNull(7)) null else getString(7),
        checkInTime = getLong(8),
        checkOutTime = if (isNull(9)) null else getLong(9),
        status = runCatching { GateTransportStatus.valueOf(getString(10)) }.getOrDefault(GateTransportStatus.CHECKED_IN),
        notes = getString(11),
        updatedAt = getLong(12)
    )
}

internal object GateStoreTransportDelegate {

    fun checkInTransport(
        store: GateStore,
        db: SQLiteDatabase,
        licensePlate: String,
        carrier: String,
        referenceNumber: String,
        deliveryId: String?,
        dispatchId: String?,
        notes: String,
        operatorName: String
    ): GateResult<GateTransportVisit> {
        val plate = licensePlate.trim().replace(Regex("\\s+"), " ").uppercase()
        val normalizedPlate = normalizeGateLicensePlate(plate)
        if (normalizedPlate.isBlank()) {
            return GateResult.Error("Podaj prawidłowy numer rejestracyjny pojazdu.")
        }
        val cleanCarrier = carrier.trim()
        if (cleanCarrier.isBlank()) {
            return GateResult.Error("Podaj nazwę przewoźnika / firmy transportowej.")
        }
        val cleanRef = referenceNumber.trim()
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val bySuffix = operatorName.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        val displaySummary = "$plate • $cleanCarrier"
        var resolvedDeliveryId = deliveryId?.takeIf { it.isNotBlank() }
        var resolvedDispatchId = dispatchId?.takeIf { it.isNotBlank() }
        var effectiveRef = cleanRef
        return try {
            db.beginTransaction()
            try {
                val alreadyActive = db.rawQuery(
                    "SELECT company, name, license_plate FROM gate_drivers WHERE status IN (?,?,?)",
                    arrayOf(
                        GateTransportStatus.CHECKED_IN.name,
                        GateTransportStatus.AT_RAMP.name,
                        GateTransportStatus.BLOCKED.name
                    )
                ).use { c ->
                    var duplicateLabel: String? = null
                    while (c.moveToNext()) {
                        if (normalizeGateLicensePlate(c.getString(2)) == normalizedPlate) {
                            duplicateLabel = c.getString(0).ifBlank { c.getString(1) }
                            break
                        }
                    }
                    duplicateLabel
                }
                if (alreadyActive != null) {
                    return GateResult.Error("Pojazd $plate jest już zameldowany na terenie ($alreadyActive). Najpierw zarejestruj jego wyjazd.")
                }

                if (resolvedDeliveryId != null) {
                    val deliveryIsOpen = db.rawQuery(
                        "SELECT 1 FROM gate_deliveries WHERE id=? AND closed_at IS NULL",
                        arrayOf(resolvedDeliveryId)
                    ).use { it.moveToFirst() }
                    if (!deliveryIsOpen) {
                        return GateResult.Error("Nie znaleziono otwartej dostawy do powiązania z transportem.")
                    }
                }
                if (resolvedDispatchId != null) {
                    val dispatchIsOpen = db.rawQuery(
                        "SELECT 1 FROM gate_dispatches WHERE id=? AND completed_at IS NULL",
                        arrayOf(resolvedDispatchId)
                    ).use { it.moveToFirst() }
                    if (!dispatchIsOpen) {
                        return GateResult.Error("Nie znaleziono otwartego wydania do powiązania z transportem.")
                    }
                }

                if (resolvedDispatchId == null) {
                    resolvedDispatchId = db.rawQuery(
                        "SELECT id,reference,vehicle FROM gate_dispatches WHERE completed_at IS NULL ORDER BY created_at DESC",
                        null
                    ).use { c ->
                        var matchedDispId: String? = null
                        var matchedDispRef: String? = null
                        while (c.moveToNext()) {
                            val dId = c.getString(0)
                            val dRef = c.getString(1) ?: ""
                            val dVehicle = c.getString(2) ?: ""
                            val plateMatches = normalizedPlate.length >= 4 && normalizeGateLicensePlate(dVehicle) == normalizedPlate
                            val refMatches = cleanRef.isNotBlank() && dRef.equals(cleanRef, ignoreCase = true)
                            if (plateMatches || refMatches) {
                                matchedDispId = dId
                                matchedDispRef = dRef
                                break
                            }
                        }
                        if (effectiveRef.isBlank() && !matchedDispRef.isNullOrBlank()) {
                            effectiveRef = matchedDispRef
                        }
                        matchedDispId
                    }
                }

                if (resolvedDeliveryId == null && effectiveRef.isNotBlank()) {
                    resolvedDeliveryId = db.rawQuery(
                        "SELECT id,reference,booking_ref,file_hbl FROM gate_deliveries WHERE closed_at IS NULL ORDER BY (arrival_at IS NOT NULL) ASC, created_at DESC",
                        null
                    ).use { c ->
                        var matchedDelId: String? = null
                        while (c.moveToNext()) {
                            val dId = c.getString(0)
                            val dRef = c.getString(1) ?: ""
                            val dBook = c.getString(2) ?: ""
                            val dHbl = c.getString(3) ?: ""
                            if (dRef.equals(effectiveRef, ignoreCase = true) ||
                                (dBook.isNotBlank() && dBook.equals(effectiveRef, ignoreCase = true)) ||
                                (dHbl.isNotBlank() && dHbl.equals(effectiveRef, ignoreCase = true))
                            ) {
                                matchedDelId = dId
                                break
                            }
                        }
                        matchedDelId
                    }
                }

                if (resolvedDeliveryId == null && resolvedDispatchId != null) {
                    resolvedDeliveryId = db.rawQuery(
                        """SELECT DISTINCT u.delivery_id
                           FROM gate_units u
                           JOIN gate_deliveries d ON d.id = u.delivery_id
                           WHERE u.dispatch_id=? AND d.closed_at IS NULL
                           ORDER BY d.created_at DESC
                           LIMIT 2""",
                        arrayOf(resolvedDispatchId)
                    ).use { c ->
                        if (c.moveToFirst() && c.count == 1) c.getString(0) else null
                    }
                }
                if (resolvedDispatchId == null && resolvedDeliveryId != null) {
                    resolvedDispatchId = db.rawQuery(
                        """SELECT DISTINCT u.dispatch_id
                           FROM gate_units u
                           JOIN gate_dispatches dp ON dp.id = u.dispatch_id
                           WHERE u.delivery_id=? AND u.dispatch_id IS NOT NULL AND dp.completed_at IS NULL
                           ORDER BY dp.created_at DESC
                           LIMIT 1""",
                        arrayOf(resolvedDeliveryId)
                    ).use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }

                if (effectiveRef.isBlank() && resolvedDeliveryId != null) {
                    effectiveRef = db.rawQuery(
                        "SELECT reference,booking_ref FROM gate_deliveries WHERE id=?",
                        arrayOf(resolvedDeliveryId)
                    ).use { c ->
                        if (c.moveToFirst()) {
                            c.getString(1)?.takeIf { it.isNotBlank() } ?: c.getString(0).orEmpty()
                        } else ""
                    }
                }

                db.insertOrThrow("gate_drivers", null, ContentValues().apply {
                    put("id", id)
                    put("name", displaySummary)
                    put("company", cleanCarrier)
                    put("license_plate", plate)
                    put("phone", "")
                    put("badge_number", effectiveRef)
                    if (resolvedDeliveryId != null) put("delivery_id", resolvedDeliveryId)
                    if (resolvedDispatchId != null) put("dispatch_id", resolvedDispatchId)
                    put("check_in_time", now)
                    put("status", GateTransportStatus.CHECKED_IN.name)
                    put("notes", notes.trim())
                    put("updated_at", now)
                })
                store.enqueueOutbox(db, GateStore.ENTITY_TRANSPORT, id, GateStore.OP_UPSERT, now)
                val refPart = if (effectiveRef.isNotBlank()) ", awizacja: $effectiveRef" else ""
                val linkTag = when {
                    resolvedDeliveryId != null && resolvedDispatchId != null -> " • auto-pakiet (Awizacja + Wydanie)"
                    resolvedDeliveryId != null -> " • powiązano z dostawą"
                    resolvedDispatchId != null -> " • powiązano z wydaniem"
                    else -> ""
                }
                store.writeAudit(db, resolvedDeliveryId, null, "TRANSPORT_CHECKED_IN", "Zarejestrowano transport $plate ($cleanCarrier$refPart)$linkTag$bySuffix", now)
                db.setTransactionSuccessful()
            } finally {
                if (db.inTransaction()) db.endTransaction()
            }
            GateResult.Success(
                GateTransportVisit(
                    id = id,
                    licensePlate = plate,
                    carrier = cleanCarrier,
                    referenceNumber = effectiveRef,
                    deliveryId = resolvedDeliveryId,
                    dispatchId = resolvedDispatchId,
                    checkInTime = now,
                    checkOutTime = null,
                    status = GateTransportStatus.CHECKED_IN,
                    notes = notes.trim(),
                    updatedAt = now
                )
            )
        } catch (e: Exception) {
            GateResult.Error(e.message ?: "Nie udało się zarejestrować wjazdu pojazdu.")
        }
    }

    fun assignTransportToRamp(
        store: GateStore,
        db: SQLiteDatabase,
        transportId: String,
        ramp: String,
        deliveryId: String?,
        operatorName: String
    ): GateResult<GateTransportVisit> {
        val cleanRamp = ramp.trim()
        if (cleanRamp.isBlank()) return GateResult.Error("Wybierz numer rampy.")
        val now = System.currentTimeMillis()
        val bySuffix = operatorName.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        var updatedVisit: GateTransportVisit? = null
        db.beginTransaction()
        try {
            val visit = db.rawQuery("SELECT ${GateStore.TRANSPORT_SELECT_COLS} FROM gate_drivers WHERE id=?", arrayOf(transportId)).use { c ->
                if (!c.moveToFirst()) return GateResult.Error("Nie znaleziono pojazdu.")
                c.toGateTransportVisit()
            }
            if (visit.status == GateTransportStatus.CHECKED_OUT) {
                return GateResult.Error("Pojazd opuścił już teren.")
            }
            if (visit.status == GateTransportStatus.BLOCKED) {
                return GateResult.Error("Pojazd jest zablokowany na bramie.")
            }
            val normPlate = normalizeGateLicensePlate(visit.licensePlate)
            var effectiveDispatchId = visit.dispatchId?.takeIf { it.isNotBlank() }
            if (effectiveDispatchId == null) {
                effectiveDispatchId = db.rawQuery(
                    "SELECT id,reference,vehicle FROM gate_dispatches WHERE completed_at IS NULL ORDER BY created_at DESC",
                    null
                ).use { c ->
                    var matched: String? = null
                    while (c.moveToNext()) {
                        val dId = c.getString(0)
                        val dRef = c.getString(1) ?: ""
                        val dVeh = c.getString(2) ?: ""
                        if ((normPlate.length >= 4 && normalizeGateLicensePlate(dVeh) == normPlate) ||
                            (visit.referenceNumber.isNotBlank() && dRef.equals(visit.referenceNumber, ignoreCase = true))
                        ) {
                            matched = dId
                            break
                        }
                    }
                    matched
                }
            }

            var effectiveDeliveryId = deliveryId?.takeIf { it.isNotBlank() } ?: visit.deliveryId?.takeIf { it.isNotBlank() }
            if (effectiveDeliveryId == null && visit.referenceNumber.isNotBlank()) {
                effectiveDeliveryId = db.rawQuery(
                    "SELECT id,reference,booking_ref,file_hbl FROM gate_deliveries WHERE closed_at IS NULL ORDER BY (arrival_at IS NOT NULL) ASC, created_at DESC",
                    null
                ).use { c ->
                    var matched: String? = null
                    while (c.moveToNext()) {
                        val dId = c.getString(0)
                        val dRef = c.getString(1) ?: ""
                        val dBook = c.getString(2) ?: ""
                        val dHbl = c.getString(3) ?: ""
                        if (dRef.equals(visit.referenceNumber, ignoreCase = true) ||
                            (dBook.isNotBlank() && dBook.equals(visit.referenceNumber, ignoreCase = true)) ||
                            (dHbl.isNotBlank() && dHbl.equals(visit.referenceNumber, ignoreCase = true))
                        ) {
                            matched = dId
                            break
                        }
                    }
                    matched
                }
            }
            if (effectiveDeliveryId == null && effectiveDispatchId != null) {
                effectiveDeliveryId = db.rawQuery(
                    """SELECT DISTINCT u.delivery_id
                       FROM gate_units u
                       JOIN gate_deliveries d ON d.id = u.delivery_id
                       WHERE u.dispatch_id=? AND d.closed_at IS NULL
                       ORDER BY d.created_at DESC
                       LIMIT 2""",
                    arrayOf(effectiveDispatchId)
                ).use { c ->
                    if (c.moveToFirst() && c.count == 1) c.getString(0) else null
                }
            }
            if (effectiveDispatchId == null && effectiveDeliveryId != null) {
                effectiveDispatchId = db.rawQuery(
                    """SELECT DISTINCT u.dispatch_id
                       FROM gate_units u
                       JOIN gate_dispatches dp ON dp.id = u.dispatch_id
                       WHERE u.delivery_id=? AND u.dispatch_id IS NOT NULL AND dp.completed_at IS NULL
                       ORDER BY dp.created_at DESC
                       LIMIT 1""",
                    arrayOf(effectiveDeliveryId)
                ).use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }

            val cleanedNotes = visit.notes
                .split(" • ")
                .filterNot { it.startsWith("Rampa:") }
                .plus("Rampa: $cleanRamp")
                .filter { it.isNotBlank() }
                .joinToString(" • ")
            val rows = db.update(
                "gate_drivers",
                ContentValues().apply {
                    put("status", GateTransportStatus.AT_RAMP.name)
                    if (effectiveDeliveryId != null) put("delivery_id", effectiveDeliveryId)
                    if (effectiveDispatchId != null) put("dispatch_id", effectiveDispatchId)
                    put("notes", cleanedNotes)
                    put("updated_at", now)
                },
                "id=?",
                arrayOf(transportId)
            )
            if (rows != 1) return GateResult.Error("Nie udało się skierować pojazdu na rampę.")
            store.enqueueOutbox(db, GateStore.ENTITY_TRANSPORT, transportId, GateStore.OP_UPSERT, now)
            store.writeAudit(
                db,
                effectiveDeliveryId,
                null,
                "TRANSPORT_AT_RAMP",
                "Skierowano transport ${visit.licensePlate} (${visit.carrier}) na rampę $cleanRamp$bySuffix",
                now
            )

            if (effectiveDeliveryId != null) {
                db.rawQuery(
                    "SELECT reference,arrival_at,closed_at,ramp FROM gate_deliveries WHERE id=?",
                    arrayOf(effectiveDeliveryId)
                ).use { c ->
                    if (c.moveToFirst()) {
                        val delRef = c.getString(0) ?: ""
                        val arrivedAt = if (c.isNull(1)) null else c.getLong(1)
                        val closedAt = if (c.isNull(2)) null else c.getLong(2)
                        val curRamp = if (c.isNull(3)) null else c.getString(3)
                        if (closedAt == null && (arrivedAt == null || !curRamp.equals(cleanRamp, ignoreCase = true))) {
                            db.update(
                                "gate_deliveries",
                                ContentValues().apply {
                                    put("ramp", cleanRamp)
                                    if (arrivedAt == null) put("arrival_at", now)
                                    put("updated_at", now)
                                },
                                "id=? AND closed_at IS NULL",
                                arrayOf(effectiveDeliveryId)
                            )
                            store.enqueueOutbox(db, GateStore.ENTITY_DELIVERY, effectiveDeliveryId, GateStore.OP_UPSERT, now)
                            if (arrivedAt == null) {
                                store.writeAudit(
                                    db,
                                    effectiveDeliveryId,
                                    null,
                                    "ARRIVAL_CONFIRMED",
                                    "Auto-potwierdzono przyjazd dostawy $delRef (Rampa: $cleanRamp) z modułu Transport$bySuffix",
                                    now
                                )
                            }
                        }
                    }
                }
            }

            if (!effectiveDispatchId.isNullOrBlank()) {
                db.rawQuery(
                    "SELECT reference,completed_at,ramp FROM gate_dispatches WHERE id=?",
                    arrayOf(effectiveDispatchId)
                ).use { c ->
                    if (c.moveToFirst()) {
                        val dispRef = c.getString(0) ?: ""
                        val completedAt = if (c.isNull(1)) null else c.getLong(1)
                        val curRamp = if (c.isNull(2)) "" else c.getString(2).orEmpty()
                        if (completedAt == null && curRamp.isBlank()) {
                            db.update(
                                "gate_dispatches",
                                ContentValues().apply {
                                    put("ramp", cleanRamp)
                                    put("updated_at", now)
                                },
                                "id=? AND completed_at IS NULL",
                                arrayOf(effectiveDispatchId)
                            )
                            store.enqueueOutbox(db, GateStore.ENTITY_DISPATCH, effectiveDispatchId, GateStore.OP_UPSERT, now)
                            store.writeAudit(
                                db,
                                effectiveDeliveryId,
                                null,
                                "DISPATCH_RAMP_LINKED",
                                "Auto-przypisano rampę $cleanRamp do wydania $dispRef z pojazdu ${visit.licensePlate}$bySuffix",
                                now
                            )
                        }
                    }
                }
            }

            updatedVisit = visit.copy(
                status = GateTransportStatus.AT_RAMP,
                deliveryId = effectiveDeliveryId,
                dispatchId = effectiveDispatchId,
                notes = cleanedNotes,
                updatedAt = now
            )
            db.setTransactionSuccessful()
        } finally {
            if (db.inTransaction()) db.endTransaction()
        }
        return updatedVisit.let { GateResult.Success(it) }
    }

    fun linkTransportEntities(
        store: GateStore,
        db: SQLiteDatabase,
        transportId: String,
        deliveryId: String?,
        dispatchId: String?,
        operatorName: String
    ): GateResult<GateTransportVisit> {
        val now = System.currentTimeMillis()
        val bySuffix = operatorName.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        var updatedVisit: GateTransportVisit? = null
        db.beginTransaction()
        try {
            val visit = db.rawQuery("SELECT ${GateStore.TRANSPORT_SELECT_COLS} FROM gate_drivers WHERE id=?", arrayOf(transportId)).use { c ->
                if (!c.moveToFirst()) return GateResult.Error("Nie znaleziono pojazdu.")
                c.toGateTransportVisit()
            }
            val cleanDelId = deliveryId?.takeIf { it.isNotBlank() }
            val cleanDispId = dispatchId?.takeIf { it.isNotBlank() }

            if (cleanDelId != null) {
                val deliveryExists = db.rawQuery(
                    "SELECT 1 FROM gate_deliveries WHERE id=?",
                    arrayOf(cleanDelId)
                ).use { it.moveToFirst() }
                if (!deliveryExists) return GateResult.Error("Nie znaleziono dostawy do powiązania z transportem.")
            }
            if (cleanDispId != null) {
                val dispatchExists = db.rawQuery(
                    "SELECT 1 FROM gate_dispatches WHERE id=?",
                    arrayOf(cleanDispId)
                ).use { it.moveToFirst() }
                if (!dispatchExists) return GateResult.Error("Nie znaleziono wydania do powiązania z transportem.")
            }

            var newStatus = visit.status
            var newNotes = visit.notes
            val tRamp = extractRampFromTransportNotes(visit.notes)
            var effectiveRampForDispatch: String? = if (visit.status == GateTransportStatus.AT_RAMP) tRamp else null

            if (visit.status == GateTransportStatus.AT_RAMP && !tRamp.isNullOrBlank()) {
                if (cleanDelId != null) {
                    db.rawQuery(
                        "SELECT reference,arrival_at,closed_at,ramp FROM gate_deliveries WHERE id=?",
                        arrayOf(cleanDelId)
                    ).use { c ->
                        if (c.moveToFirst()) {
                            val delRef = c.getString(0) ?: ""
                            val arrivedAt = if (c.isNull(1)) null else c.getLong(1)
                            val closedAt = if (c.isNull(2)) null else c.getLong(2)
                            val curRamp = if (c.isNull(3)) null else c.getString(3)
                            if (closedAt == null && (arrivedAt == null || curRamp.isNullOrBlank())) {
                                db.update(
                                    "gate_deliveries",
                                    ContentValues().apply {
                                        put("ramp", tRamp)
                                        if (arrivedAt == null) put("arrival_at", now)
                                        put("updated_at", now)
                                    },
                                    "id=? AND closed_at IS NULL",
                                    arrayOf(cleanDelId)
                                )
                                store.enqueueOutbox(db, GateStore.ENTITY_DELIVERY, cleanDelId, GateStore.OP_UPSERT, now)
                                if (arrivedAt == null) {
                                    store.writeAudit(
                                        db,
                                        cleanDelId,
                                        null,
                                        "ARRIVAL_CONFIRMED",
                                        "Auto-potwierdzono przyjazd dostawy $delRef (Rampa: $tRamp) przy powiązaniu z pojazdem ${visit.licensePlate}$bySuffix",
                                        now
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (visit.status == GateTransportStatus.CHECKED_IN && cleanDelId != null) {
                db.rawQuery(
                    "SELECT reference,arrival_at,closed_at,ramp FROM gate_deliveries WHERE id=?",
                    arrayOf(cleanDelId)
                ).use { c ->
                    if (c.moveToFirst()) {
                        val delRef = c.getString(0) ?: ""
                        val arrivedAt = if (c.isNull(1)) null else c.getLong(1)
                        val closedAt = if (c.isNull(2)) null else c.getLong(2)
                        val delRamp = if (c.isNull(3)) null else c.getString(3)?.takeIf { it.isNotBlank() }
                        if (closedAt == null && arrivedAt != null && delRamp != null) {
                            newStatus = GateTransportStatus.AT_RAMP
                            newNotes = visit.notes
                                .split(" • ")
                                .filterNot { it.startsWith("Rampa:") }
                                .plus("Rampa: $delRamp")
                                .filter { it.isNotBlank() }
                                .joinToString(" • ")
                            effectiveRampForDispatch = delRamp
                            store.writeAudit(
                                db,
                                cleanDelId,
                                null,
                                "TRANSPORT_AT_RAMP",
                                "Auto-skierowano pojazd ${visit.licensePlate} na rampę $delRamp (dostawa $delRef już podstawiona)$bySuffix",
                                now
                            )
                        }
                    }
                }
            }

            if (cleanDispId != null && !effectiveRampForDispatch.isNullOrBlank()) {
                db.rawQuery(
                    "SELECT reference,completed_at,ramp FROM gate_dispatches WHERE id=?",
                    arrayOf(cleanDispId)
                ).use { c ->
                    if (c.moveToFirst()) {
                        val dispRef = c.getString(0) ?: ""
                        val completedAt = if (c.isNull(1)) null else c.getLong(1)
                        val curRamp = if (c.isNull(2)) "" else c.getString(2).orEmpty()
                        if (completedAt == null && curRamp.isBlank()) {
                            db.update(
                                "gate_dispatches",
                                ContentValues().apply {
                                    put("ramp", effectiveRampForDispatch)
                                    put("updated_at", now)
                                },
                                "id=? AND completed_at IS NULL",
                                arrayOf(cleanDispId)
                            )
                            store.enqueueOutbox(db, GateStore.ENTITY_DISPATCH, cleanDispId, GateStore.OP_UPSERT, now)
                            store.writeAudit(
                                db,
                                cleanDelId,
                                null,
                                "DISPATCH_RAMP_LINKED",
                                "Auto-przypisano rampę $effectiveRampForDispatch do wydania $dispRef z powiązanego transportu ${visit.licensePlate}$bySuffix",
                                now
                            )
                        }
                    }
                }
            }

            val rows = db.update(
                "gate_drivers",
                ContentValues().apply {
                    if (cleanDelId != null) put("delivery_id", cleanDelId) else putNull("delivery_id")
                    if (cleanDispId != null) put("dispatch_id", cleanDispId) else putNull("dispatch_id")
                    put("status", newStatus.name)
                    put("notes", newNotes)
                    put("updated_at", now)
                },
                "id=?",
                arrayOf(transportId)
            )
            if (rows != 1) return GateResult.Error("Nie udało się powiązać transportu.")
            store.enqueueOutbox(db, GateStore.ENTITY_TRANSPORT, transportId, GateStore.OP_UPSERT, now)
            store.writeAudit(
                db,
                cleanDelId,
                null,
                "TRANSPORT_LINKED",
                "Zaktualizowano powiązanie transportu ${visit.licensePlate}$bySuffix",
                now
            )
            updatedVisit = visit.copy(
                deliveryId = cleanDelId,
                dispatchId = cleanDispId,
                status = newStatus,
                notes = newNotes,
                updatedAt = now
            )
            db.setTransactionSuccessful()
        } finally {
            if (db.inTransaction()) db.endTransaction()
        }
        return updatedVisit.let { GateResult.Success(it) }
    }

    fun blockTransport(
        store: GateStore,
        db: SQLiteDatabase,
        transportId: String,
        reason: String,
        operatorName: String
    ): GateResult<GateTransportVisit> {
        val cleanReason = reason.trim()
        if (cleanReason.length < 5) return GateResult.Error("Podaj powód blokady (min. 5 znaków).")
        val now = System.currentTimeMillis()
        val bySuffix = operatorName.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        var updatedVisit: GateTransportVisit? = null
        db.beginTransaction()
        try {
            val visit = db.rawQuery("SELECT ${GateStore.TRANSPORT_SELECT_COLS} FROM gate_drivers WHERE id=?", arrayOf(transportId)).use { c ->
                if (!c.moveToFirst()) return GateResult.Error("Nie znaleziono pojazdu.")
                c.toGateTransportVisit()
            }
            if (visit.status == GateTransportStatus.CHECKED_OUT) {
                return GateResult.Error("Pojazd opuścił już teren.")
            }
            val updatedNotes = listOf(visit.notes.trim(), "BLOKADA: $cleanReason")
                .filter { it.isNotBlank() }
                .joinToString(" • ")
            val rows = db.update(
                "gate_drivers",
                ContentValues().apply {
                    put("status", GateTransportStatus.BLOCKED.name)
                    put("notes", updatedNotes)
                    put("updated_at", now)
                },
                "id=?",
                arrayOf(transportId)
            )
            if (rows != 1) return GateResult.Error("Nie udało się zablokować pojazdu.")
            store.enqueueOutbox(db, GateStore.ENTITY_TRANSPORT, transportId, GateStore.OP_UPSERT, now)
            store.writeAudit(
                db,
                visit.deliveryId,
                null,
                "TRANSPORT_BLOCKED",
                "Zablokowano wjazd pojazdu ${visit.licensePlate} (${visit.carrier}): $cleanReason$bySuffix",
                now
            )
            updatedVisit = visit.copy(status = GateTransportStatus.BLOCKED, notes = updatedNotes, updatedAt = now)
            db.setTransactionSuccessful()
        } finally {
            if (db.inTransaction()) db.endTransaction()
        }
        return updatedVisit.let { GateResult.Success(it) }
    }

    fun checkOutTransport(
        store: GateStore,
        db: SQLiteDatabase,
        transportId: String,
        operatorName: String
    ): GateResult<GateTransportVisit> {
        val now = System.currentTimeMillis()
        val bySuffix = operatorName.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        var updatedVisit: GateTransportVisit? = null
        db.beginTransaction()
        try {
            val visit = db.rawQuery("SELECT ${GateStore.TRANSPORT_SELECT_COLS} FROM gate_drivers WHERE id=?", arrayOf(transportId)).use { c ->
                if (!c.moveToFirst()) return GateResult.Error("Nie znaleziono pojazdu.")
                c.toGateTransportVisit()
            }
            if (visit.status == GateTransportStatus.CHECKED_OUT) {
                return GateResult.Error("Pojazd opuścił już teren.")
            }
            val updatedRows = db.update(
                "gate_drivers",
                ContentValues().apply {
                    put("status", GateTransportStatus.CHECKED_OUT.name)
                    put("check_out_time", now)
                    put("updated_at", now)
                },
                "id=?",
                arrayOf(transportId)
            )
            if (updatedRows != 1) return GateResult.Error("Nie udało się zarejestrować wyjazdu pojazdu.")
            store.enqueueOutbox(db, GateStore.ENTITY_TRANSPORT, transportId, GateStore.OP_UPSERT, now)
            store.writeAudit(db, visit.deliveryId, null, "TRANSPORT_CHECKED_OUT", "Pojazd ${visit.licensePlate} (${visit.carrier}) opuścił teren$bySuffix", now)
            updatedVisit = visit.copy(status = GateTransportStatus.CHECKED_OUT, checkOutTime = now, updatedAt = now)
            db.setTransactionSuccessful()
        } finally {
            if (db.inTransaction()) db.endTransaction()
        }
        return updatedVisit.let { GateResult.Success(it) }
    }

    fun deleteTransport(
        store: GateStore,
        db: SQLiteDatabase,
        transportId: String,
        operatorName: String
    ): GateResult<GateTransportVisit> {
        val now = System.currentTimeMillis()
        val bySuffix = operatorName.trim().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        var deletedVisit: GateTransportVisit? = null
        db.beginTransaction()
        try {
            val visit = db.rawQuery(
                "SELECT ${GateStore.TRANSPORT_SELECT_COLS} FROM gate_drivers WHERE id=?",
                arrayOf(transportId)
            ).use { c ->
                if (!c.moveToFirst()) return GateResult.Error("Nie znaleziono wizyty transportu.")
                c.toGateTransportVisit()
            }
            val deleted = db.delete("gate_drivers", "id=?", arrayOf(transportId))
            if (deleted != 1) return GateResult.Error("Nie udało się usunąć wizyty transportu.")
            store.enqueueOutbox(db, GateStore.ENTITY_TRANSPORT, transportId, GateStore.OP_DELETE, now)
            store.writeAudit(
                db,
                visit.deliveryId,
                null,
                "TRANSPORT_DELETED",
                "Usunięto wizytę transportu ${visit.licensePlate} (${visit.carrier})$bySuffix",
                now
            )
            deletedVisit = visit
            db.setTransactionSuccessful()
        } finally {
            if (db.inTransaction()) db.endTransaction()
        }
        return deletedVisit.let { GateResult.Success(it) }
    }

    fun listTransports(db: SQLiteDatabase): List<GateTransportVisit> {
        val result = mutableListOf<GateTransportVisit>()
        db.rawQuery(
            "SELECT ${GateStore.TRANSPORT_SELECT_COLS} FROM gate_drivers ORDER BY check_in_time DESC",
            null
        ).use { c ->
            while (c.moveToNext()) result += c.toGateTransportVisit()
        }
        return result
    }

    fun getTransportById(db: SQLiteDatabase, transportId: String): GateTransportVisit? {
        return db.rawQuery(
            "SELECT ${GateStore.TRANSPORT_SELECT_COLS} FROM gate_drivers WHERE id=?",
            arrayOf(transportId)
        ).use { c -> if (c.moveToFirst()) c.toGateTransportVisit() else null }
    }

    fun mergeRemoteTransports(
        store: GateStore,
        db: SQLiteDatabase,
        items: List<GateTransportVisit>,
        allowPrune: Boolean
    ): Boolean {
        if (items.isEmpty() && !allowPrune) return false
        var modified = false
        db.beginTransaction()
        try {
            val pendingIds = store.pendingEntityIds(db, GateStore.ENTITY_TRANSPORT) + store.pendingEntityIds(db, "driver")
            val remoteIds = items.map { it.id }.toSet()
            items.forEach { remote ->
                if (remote.id in pendingIds) return@forEach
                val existing = db.rawQuery(
                    "SELECT updated_at FROM gate_drivers WHERE id=?",
                    arrayOf(remote.id)
                ).use { c -> if (c.moveToFirst()) c.getLong(0) else null }

                val values = ContentValues().apply {
                    put("id", remote.id)
                    put("name", "${remote.licensePlate} • ${remote.carrier}".trim(' ', '•'))
                    put("company", remote.carrier)
                    put("license_plate", remote.licensePlate)
                    put("phone", "")
                    put("badge_number", remote.referenceNumber)
                    if (remote.deliveryId != null) put("delivery_id", remote.deliveryId) else putNull("delivery_id")
                    if (remote.dispatchId != null) put("dispatch_id", remote.dispatchId) else putNull("dispatch_id")
                    put("check_in_time", remote.checkInTime)
                    if (remote.checkOutTime != null) put("check_out_time", remote.checkOutTime) else putNull("check_out_time")
                    put("status", remote.status.name)
                    put("notes", remote.notes)
                    put("updated_at", remote.updatedAt)
                }
                if (existing == null) {
                    if (db.insertWithOnConflict("gate_drivers", null, values, SQLiteDatabase.CONFLICT_IGNORE) != -1L) {
                        modified = true
                    }
                } else if (remote.updatedAt >= existing) {
                    if (db.update("gate_drivers", values, "id=?", arrayOf(remote.id)) > 0) {
                        modified = true
                    }
                }
            }
            if (allowPrune) {
                val localIds = db.rawQuery("SELECT id FROM gate_drivers", null).use { c ->
                    buildList { while (c.moveToNext()) add(c.getString(0)) }
                }
                localIds.forEach { localId ->
                    if (localId !in remoteIds && localId !in pendingIds) {
                        if (db.delete("gate_drivers", "id=?", arrayOf(localId)) > 0) {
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
