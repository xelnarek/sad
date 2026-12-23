package com.example.gate

import android.content.Context
import android.util.Base64
import com.example.data.AtypicalRecord
import com.example.util.WarehouseFormatters
import com.example.viewmodel.AtypicalViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GateWebActionResult(
    val ok: Boolean,
    val message: String,
    val httpStatus: Int = if (ok) 200 else 400,
    val dataJson: JSONObject? = null
) {
    fun toJsonString(): String = JSONObject().apply {
        put("ok", ok)
        put("message", message)
        if (dataJson != null) put("data", dataJson)
    }.toString()
}

/**
 * Shared Control Tower facade bridging GateStore (SQLite + Outbox), GateCloudSyncRepository
 * photo resolution, and T1/MRN register actions to both LocalWebServer HTTP routes and
 * WebView WebAppBridge without duplicating domain validation or bypassing sync hooks.
 */
class GateWebFacade(
    private val context: Context,
    private val store: GateStore,
    private val syncRepository: GateCloudSyncRepository,
    private val operatorNameProvider: () -> String,
    private val isAdminProvider: () -> Boolean = { false },
    private val rolesProvider: () -> Set<String> = { setOf("OFFICE", "WAREHOUSE", "MANAGER") },
    private val onAfterGateMutation: (action: String, details: String) -> Unit
) {
    fun buildGateStateJson(): String {
        return try {
            val now = System.currentTimeMillis()
            val deliveries = store.listDeliveries()
            val dispatches = store.listDispatches()
            val allUnits = store.listAllUnits(1000)
            val transports = store.listTransports()
            val photosByDelivery = store.listPhotosByDeliveryMap()
            val allPhotos = photosByDelivery.values.flatten().sortedByDescending { it.createdAt }
            val audit = store.listAudit(200)
            val reopenHistory = store.listRecentDispatchReopenHistory(60)
            val stats = store.getStats()
            val kpi = store.getKpiMetrics(now)
            val summary = computeGlobalDashboardSummary(deliveries, allUnits, dispatches, now)

            val deliveryRefById = deliveries.associate { it.id to it.reference }
            val dispatchRefById = dispatches.associate { it.id to it.reference }
            val unitsByDelivery = allUnits.groupBy { it.deliveryId }

            val opName = operatorNameProvider().ifBlank { "Dyspozytor Web" }
            val isAdmin = isAdminProvider()
            val normalizedRoles = normalizeWebGateRoles(rolesProvider())
            val canCreateDelivery = isAdmin || "OFFICE" in normalizedRoles || "MANAGER" in normalizedRoles
            val canOperateWarehouse = isAdmin || "WAREHOUSE" in normalizedRoles || "MANAGER" in normalizedRoles
            val roleLabel = when {
                isAdmin -> "ADMIN • PEŁNY DOSTĘP"
                "MANAGER" in normalizedRoles -> "KIEROWNIK"
                canCreateDelivery && canOperateWarehouse -> "BIURO + MAGAZYN"
                canCreateDelivery -> "BIURO"
                canOperateWarehouse -> "MAGAZYN"
                else -> "PODGLĄD"
            }

            JSONObject().apply {
                put("generatedAt", now)
                put("operator", JSONObject().apply {
                    put("name", opName)
                    put("isAdmin", isAdmin)
                    put("roles", JSONArray(normalizedRoles.sorted()))
                    put("roleLabel", roleLabel)
                    put("canCreateDelivery", canCreateDelivery)
                    put("canOperateWarehouse", canOperateWarehouse)
                })
                put("stats", JSONObject().apply {
                    put("openDeliveries", stats.openDeliveries)
                    put("closedDeliveries", stats.closedDeliveries)
                    put("stagingUnits", stats.stagingUnits)
                    put("openDispatches", stats.openDispatches)
                    put("totalPhotos", stats.totalPhotos)
                    put("blockedUnits", stats.blockedUnits)
                    put("agingAlertUnits", stats.agingAlertUnits)
                    put("delayedDeliveries", stats.delayedDeliveries)
                    put("activeTransports", stats.activeTransports)
                    put("pendingSyncCount", stats.pendingSyncCount)
                })
                put("kpi", JSONObject().apply {
                    put("totalDeliveries", kpi.totalDeliveries)
                    put("closedDeliveries", kpi.closedDeliveries)
                    put("onTimePercent", kpi.onTimePercent)
                    put("discrepancyCount", kpi.discrepancyCount)
                    put("totalUnitsRegistered", kpi.totalUnitsRegistered)
                    put("totalUnitsLoaded", kpi.totalUnitsLoaded)
                    put("blockedUnits", kpi.blockedUnits)
                    put("activeTransportsCount", kpi.activeTransportsCount)
                    put("avgTransportDwellMinutes", kpi.avgTransportDwellMinutes)
                    put("peakSlotLabel", kpi.peakSlotLabel)
                })
                put("dashboardSummary", JSONObject().apply {
                    put("loadingsPending", summary.loadingsPending)
                    put("loadingsInProgress", summary.loadingsInProgress)
                    put("loadingsPlanned", summary.loadingsPlanned)
                    put("loadingsCompleted", summary.loadingsCompleted)
                    put("exportToReceive", summary.exportToReceive)
                    put("exportToReport", summary.exportToReport)
                    put("exportReceivedToday", summary.exportReceivedToday)
                    put("exportInStock", summary.exportInStock)
                    put("devanningPercent", summary.devanningPercent)
                    put("devanningCompletedCount", summary.devanningCompletedCount)
                    put("devanningTotalCount", summary.devanningTotalCount)
                    put("remainingAdvisedDispatches", summary.remainingAdvisedDispatches)
                    put("adrCount", summary.adrDeliveries.size)
                    put("duplicateBookingAlerts", JSONArray().apply {
                        summary.duplicateBookingAlerts.forEach { alert ->
                            put(JSONObject().apply {
                                put("bookingRef", alert.bookingRef)
                                put("occurrences", alert.occurrences)
                                put("principalOrSupplier", alert.principalOrSupplier)
                                put("deliveryIds", JSONArray(alert.deliveryIds))
                            })
                        }
                    })
                    put("unreportedExportAlerts", JSONArray().apply {
                        summary.unreportedExportAlerts.forEach { alert ->
                            put(JSONObject().apply {
                                put("deliveryId", alert.deliveryId)
                                put("reference", alert.reference)
                                put("bookingRef", alert.bookingRef)
                                put("principalOrSupplier", alert.principalOrSupplier)
                                put("completedDateLabel", alert.completedDateLabel)
                                put("completedTimeLabel", alert.completedTimeLabel)
                            })
                        }
                    })
                })
                put("deliveries", JSONArray().apply {
                    deliveries.forEach { d ->
                        val delUnits = unitsByDelivery[d.id].orEmpty()
                        val delPhotos = photosByDelivery[d.id].orEmpty()
                        val sla = computeDeliveryTimeliness(d, now)
                        val weightSummary = computeDeliveryCumulativeWeight(d, delUnits)
                        put(JSONObject().apply {
                            put("id", d.id)
                            put("reference", d.reference)
                            put("kind", d.kind.name)
                            put("supplier", d.supplier)
                            put("plannedUnits", d.plannedUnits)
                            put("actualUnits", d.actualUnits)
                            put("grossWeightKg", d.grossWeightKg ?: JSONObject.NULL)
                            put("effectiveWeightKg", weightSummary.effectiveTotalWeightKg ?: JSONObject.NULL)
                            put("alley", d.alley)
                            put("notes", d.notes)
                            put("createdAt", d.createdAt)
                            put("closedAt", d.closedAt ?: JSONObject.NULL)
                            put("ramp", d.ramp ?: JSONObject.NULL)
                            put("arrivedAt", d.arrivedAt ?: JSONObject.NULL)
                            put("plannedAt", d.plannedAt ?: JSONObject.NULL)
                            put("slotStartTime", d.slotStartTime ?: JSONObject.NULL)
                            put("slotEndTime", d.slotEndTime ?: JSONObject.NULL)
                            put("slotLabel", formatSlotRange(d.slotStartTime, d.slotEndTime))
                            put("updatedAt", d.updatedAt)
                            put("principal", d.principal)
                            put("bookingRef", d.bookingRef)
                            put("fileHbl", d.fileHbl)
                            put("shipper", d.shipper)
                            put("consignee", d.consignee)
                            put("etd", d.etd)
                            put("originKind", d.originKind)
                            put("adrUnCode", d.adrUnCode ?: JSONObject.NULL)
                            put("adrClass", d.adrClass ?: JSONObject.NULL)
                            put("adrPackingGroup", d.adrPackingGroup ?: JSONObject.NULL)
                            put("adrNotes", d.adrNotes)
                            put("hasAdr", d.hasAdr)
                            put("adrBadge", d.formatAdrBadge())
                            put("sealNumbers", d.sealNumbers)
                            put("activeSeals", JSONArray(d.activeSealsList(delUnits)))
                            put("cirStatus", d.cirStatus ?: JSONObject.NULL)
                            put("cirNotes", d.cirNotes)
                            put("reportSentAt", d.reportSentAt ?: JSONObject.NULL)
                            put("reportSentBy", d.reportSentBy ?: JSONObject.NULL)
                            val cutOff = computeDeliveryCutOffStatus(d, now)
                            put("priority", d.priority.name)
                            put("containerType", d.containerType ?: JSONObject.NULL)
                            put("containerNumber", d.containerNumber ?: JSONObject.NULL)
                            put("cutOffAt", d.cutOffAt ?: JSONObject.NULL)
                            put("cutOffSeverity", cutOff.severity.name)
                            put("cutOffLabel", cutOff.label)
                            put("slaStatus", sla.status.name)
                            put("slaLabel", sla.label)
                            put("delayMinutes", sla.delayMinutes)
                            put("handlingDuration", formatHandlingDuration(d.arrivedAt, d.closedAt, now))
                            put("photosCount", delPhotos.size)
                            put("isTest", d.isDemoOrTest())
                        })
                    }
                })
                put("units", JSONArray().apply {
                    allUnits.forEach { u ->
                        val age = computeStagingAge(u, now)
                        put(JSONObject().apply {
                            put("id", u.id)
                            put("deliveryId", u.deliveryId)
                            put("deliveryRef", deliveryRefById[u.deliveryId] ?: "")
                            put("externalCode", u.externalCode)
                            put("unitType", u.unitType)
                            put("lengthCm", u.lengthCm ?: JSONObject.NULL)
                            put("widthCm", u.widthCm ?: JSONObject.NULL)
                            put("heightCm", u.heightCm ?: JSONObject.NULL)
                            put("dimensionsLabel", u.formatDimensionsStar().orEmpty())
                            put("state", u.state.name)
                            put("dispatchId", u.dispatchId ?: JSONObject.NULL)
                            put("dispatchRef", u.dispatchId?.let { dispatchRefById[it] } ?: JSONObject.NULL)
                            put("createdAt", u.createdAt)
                            put("blockedReason", u.blockedReason ?: JSONObject.NULL)
                            put("blockedAt", u.blockedAt ?: JSONObject.NULL)
                            put("updatedAt", u.updatedAt)
                            put("origin", u.origin)
                            put("packageCount", u.packageCount)
                            put("grossWeightKg", u.grossWeightKg ?: JSONObject.NULL)
                            put("location", u.location)
                            put("sealNumber", u.sealNumber)
                            put("createdBy", u.createdBy)
                            put("ageDays", age.daysInStaging)
                            put("ageSeverity", age.severity.name)
                            put("ageLabel", age.label)
                        })
                    }
                })
                put("dispatches", JSONArray().apply {
                    dispatches.forEach { disp ->
                        val dispUnits = store.listDispatchUnits(disp.id)
                        val loadedWeight = dispUnits.filter { it.loadedAt != null }.sumOf { it.unit.grossWeightKg ?: 0.0 }
                        val totalWeight = dispUnits.sumOf { it.unit.grossWeightKg ?: 0.0 }
                        put(JSONObject().apply {
                            put("id", disp.id)
                            put("reference", disp.reference)
                            put("vehicle", disp.vehicle)
                            put("carrier", disp.carrier)
                            put("createdAt", disp.createdAt)
                            put("completedAt", disp.completedAt ?: JSONObject.NULL)
                            put("unitCount", disp.unitCount)
                            put("loadedCount", disp.loadedCount)
                            put("loadedWeightKg", loadedWeight)
                            put("totalWeightKg", totalWeight)
                            put("slotStartTime", disp.slotStartTime ?: JSONObject.NULL)
                            put("slotEndTime", disp.slotEndTime ?: JSONObject.NULL)
                            put("slotLabel", formatSlotRange(disp.slotStartTime, disp.slotEndTime))
                            put("ramp", disp.ramp ?: JSONObject.NULL)
                            put("updatedAt", disp.updatedAt)
                            put("units", JSONArray().apply {
                                dispUnits.forEach { item ->
                                    put(JSONObject().apply {
                                        put("unitId", item.unit.id)
                                        put("externalCode", item.unit.externalCode)
                                        put("unitType", item.unit.unitType)
                                        put("state", item.unit.state.name)
                                        put("location", item.unit.location)
                                        put("sealNumber", item.unit.sealNumber)
                                        put("grossWeightKg", item.unit.grossWeightKg ?: JSONObject.NULL)
                                        put("packageCount", item.unit.packageCount)
                                        put("deliveryId", item.unit.deliveryId)
                                        put("deliveryRef", deliveryRefById[item.unit.deliveryId] ?: "")
                                        put("loadedAt", item.loadedAt ?: JSONObject.NULL)
                                    })
                                }
                            })
                        })
                    }
                })
                put("transports", JSONArray().apply {
                    transports.forEach { visit ->
                        val dwellMin = ((visit.checkOutTime ?: now) - visit.checkInTime).coerceAtLeast(0L) / 60_000L
                        put(JSONObject().apply {
                            put("id", visit.id)
                            put("licensePlate", visit.licensePlate)
                            put("carrier", visit.carrier)
                            put("referenceNumber", visit.referenceNumber)
                            put("deliveryId", visit.deliveryId ?: JSONObject.NULL)
                            put("deliveryRef", visit.deliveryId?.let { deliveryRefById[it] } ?: JSONObject.NULL)
                            put("dispatchId", visit.dispatchId ?: JSONObject.NULL)
                            put("dispatchRef", visit.dispatchId?.let { dispatchRefById[it] } ?: JSONObject.NULL)
                            put("checkInTime", visit.checkInTime)
                            put("checkOutTime", visit.checkOutTime ?: JSONObject.NULL)
                            put("status", visit.status.name)
                            put("onSite", isGateTransportOnSite(visit.status))
                            put("dwellMinutes", dwellMin)
                            put("notes", visit.notes)
                            put("updatedAt", visit.updatedAt)
                        })
                    }
                })
                put("photos", JSONArray().apply {
                    allPhotos.forEach { p ->
                        val localExists = resolveGatePhotoFile(context, p.relativePath) != null
                        put(JSONObject().apply {
                            put("id", p.id)
                            put("deliveryId", p.deliveryId)
                            put("deliveryRef", deliveryRefById[p.deliveryId] ?: "")
                            put("displayName", p.displayName)
                            put("category", p.category.name)
                            put("categoryLabel", p.category.label)
                            put("syncStatus", p.syncStatus.name)
                            put("createdAt", p.createdAt)
                            put("updatedAt", p.updatedAt)
                            put("hasLocalFile", localExists)
                            put("remoteUrl", p.remoteUrl ?: JSONObject.NULL)
                        })
                    }
                })
                put("audit", JSONArray().apply {
                    audit.forEach { ev ->
                        put(JSONObject().apply {
                            put("id", ev.id)
                            put("deliveryId", ev.deliveryId ?: JSONObject.NULL)
                            put("deliveryRef", ev.deliveryId?.let { deliveryRefById[it] } ?: JSONObject.NULL)
                            put("unitCode", ev.unitCode ?: JSONObject.NULL)
                            put("action", ev.action)
                            put("details", ev.details)
                            put("createdAt", ev.createdAt)
                        })
                    }
                })
                put("reopenHistory", JSONArray().apply {
                    reopenHistory.forEach { rev ->
                        put(JSONObject().apply {
                            put("id", rev.id)
                            put("dispatchId", rev.dispatchId)
                            put("dispatchRef", dispatchRefById[rev.dispatchId] ?: rev.dispatchId)
                            put("reason", rev.reason)
                            put("reopenedBy", rev.reopenedBy)
                            put("previousCompletedAt", rev.previousCompletedAt)
                            put("reopenedAt", rev.reopenedAt)
                        })
                    }
                })
                put("alleys", JSONArray().apply {
                    GATE_ALLEY_ZONES.forEach { z ->
                        put(JSONObject().apply {
                            put("code", z.code)
                            put("title", z.title)
                            put("description", z.description)
                        })
                    }
                })
                put("ramps", JSONArray(GATE_STANDARD_RAMPS))
                put("slotWindows", JSONArray().apply {
                    GATE_SLOT_WINDOWS.forEach { w ->
                        put(JSONObject().apply {
                            put("startHour", w.startHour)
                            put("endHour", w.endHour)
                            put("label", w.label)
                        })
                    }
                })
                put("unitPresets", JSONArray().apply {
                    GATE_UNIT_PRESETS.forEach { pr ->
                        put(JSONObject().apply {
                            put("label", pr.label)
                            put("unitType", pr.unitType)
                            put("lengthCm", pr.lengthCm)
                            put("widthCm", pr.widthCm)
                            put("heightCm", pr.heightCm)
                        })
                    }
                })
            }.toString()
        } catch (e: Exception) {
            JSONObject().apply {
                put("error", e.message ?: "Błąd odczytu GateStore")
                put("deliveries", JSONArray())
                put("units", JSONArray())
                put("dispatches", JSONArray())
                put("transports", JSONArray())
                put("photos", JSONArray())
                put("audit", JSONArray())
                put("reopenHistory", JSONArray())
            }.toString()
        }
    }

    fun resolvePhotoBytes(photoId: String): ByteArray? {
        val cleanId = photoId.trim()
        if (cleanId.isBlank() || cleanId.contains("/") || cleanId.contains("\\") || cleanId.contains("..")) {
            return null
        }
        val photo = store.getPhotoById(cleanId) ?: return null
        resolveGatePhotoFile(context, photo.relativePath)?.let { file ->
            return runCatching { file.readBytes() }.getOrNull()
        }
        val fetchedFile = runCatching {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(4500L) {
                    syncRepository.ensurePhotoLocalFile(store, photo)
                }
            }
        }.getOrNull()
        return fetchedFile?.let { file -> runCatching { file.readBytes() }.getOrNull() }
    }

    fun getPhotoDataUrl(photoId: String): String {
        val bytes = resolvePhotoBytes(photoId) ?: return ""
        return "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun buildGateCsv(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val deliveries = store.listDeliveries()
        val units = store.listAllUnits(2000)
        val deliveryRefById = deliveries.associate { it.id to it.reference }
        val lines = mutableListOf<String>()
        lines += "Sekcja;Referencja / Kod;Typ;Status / Stan;Rampa / Lokacja;Plan / Opak.;Rzeczywiste / Waga KG;Booking / Plomba;ADR / Powód blokady;Zleceniodawca / Dostawca;C.I.R.;Data utworzenia"
        deliveries.forEach { d ->
            val status = when {
                d.closedAt != null -> "ZAMKNIĘTA"
                d.arrivedAt != null -> "NA RAMPIE"
                else -> "OCZEKUJĄCA"
            }
            lines += listOf(
                "DOSTAWA",
                d.reference,
                d.kind.name,
                status,
                listOfNotNull(d.ramp, d.alley).joinToString(" / "),
                d.plannedUnits.toString(),
                "${d.actualUnits} szt / ${d.grossWeightKg?.let { formatGateWeightKg(it) } ?: "--"}",
                listOf(d.bookingRef, d.sealNumbers).filter { it.isNotBlank() }.joinToString(" | "),
                d.formatAdrBadge(),
                d.principal.ifBlank { d.supplier },
                d.cirStatus ?: "--",
                fmt.format(Date(d.createdAt))
            ).joinToString(";") { escapeCsvCell(it) }
        }
        units.forEach { u ->
            lines += listOf(
                "E-BRAMA",
                u.externalCode,
                u.unitType,
                u.state.name,
                u.location,
                "${u.packageCount} op (${u.origin})",
                u.grossWeightKg?.let { formatGateWeightKg(it) } ?: "--",
                u.sealNumber,
                u.blockedReason ?: "",
                deliveryRefById[u.deliveryId] ?: "",
                u.formatDimensionsStar() ?: "",
                fmt.format(Date(u.createdAt))
            ).joinToString(";") { escapeCsvCell(it) }
        }
        return WarehouseFormatters.CSV_UTF8_BOM + lines.joinToString("\n")
    }

    fun executeGateAction(action: String, payload: JSONObject): GateWebActionResult {
        val op = payload.optNullableString("operatorName") ?: operatorNameProvider().ifBlank { "Dyspozytor Web" }
        return when (action.trim().lowercase(Locale.ROOT)) {
            "create_delivery" -> {
                val kindRaw = payload.optCleanString("kind").uppercase(Locale.ROOT)
                val kind = runCatching { GateDeliveryKind.valueOf(kindRaw) }.getOrDefault(GateDeliveryKind.EXPORT)
                val (slotStart, slotEnd) = resolveSlotWindow(payload)
                val plannedAt = payload.optNullableLong("plannedAt") ?: slotStart
                val unCode = payload.optNullableString("adrUnCode") ?: payload.optNullableString("unCode")
                val packingGroup = payload.optNullableString("adrPackingGroup") ?: payload.optNullableString("packingGroup")
                var res = store.createDelivery(
                    reference = payload.optCleanString("reference"),
                    kind = kind,
                    supplier = payload.optCleanString("supplier"),
                    plannedUnits = payload.optSafeInt("plannedUnits", 0),
                    grossWeightKg = payload.optNullableDouble("grossWeightKg"),
                    alley = payload.optCleanString("alley").ifBlank { "ML-10" },
                    notes = payload.optCleanString("notes"),
                    plannedAt = plannedAt,
                    operatorName = op,
                    ramp = payload.optNullableString("ramp"),
                    slotStartTime = slotStart,
                    slotEndTime = slotEnd,
                    principal = payload.optCleanString("principal"),
                    bookingRef = payload.optCleanString("bookingRef"),
                    fileHbl = payload.optCleanString("fileHbl"),
                    shipper = payload.optCleanString("shipper"),
                    consignee = payload.optCleanString("consignee"),
                    etd = payload.optCleanString("etd"),
                    originKind = payload.optCleanString("originKind").ifBlank { "PIERWOTNE" },
                    adrUnCode = unCode,
                    adrClass = payload.optNullableString("adrClass"),
                    adrPackingGroup = packingGroup,
                    adrNotes = payload.optCleanString("adrNotes"),
                    sealNumbers = payload.optCleanString("sealNumbers"),
                    priority = GateDeliveryPriority.fromRaw(payload.optNullableString("priority")),
                    containerType = payload.optNullableString("containerType"),
                    containerNumber = payload.optNullableString("containerNumber"),
                    cutOffAt = payload.optNullableLong("cutOffAt")
                )
                if (res is GateResult.Success) {
                    val cirStatus = payload.optNullableString("cirStatus")?.uppercase(Locale.ROOT)
                    if (cirStatus == "OK" || cirStatus == "IRREGULARITY") {
                        val cirNotes = payload.optCleanString("cirNotes")
                            .ifBlank { payload.optCleanString("notes") }
                            .ifBlank { if (cirStatus == "IRREGULARITY") "Niezgodność C.I.R. (Control Tower Web)" else "" }
                        val cirRes = store.updateDeliveryCir(res.value.id, cirStatus, cirNotes, op)
                        if (cirRes is GateResult.Success) {
                            res = cirRes
                        } else if (cirRes is GateResult.Error) {
                            res = cirRes
                        }
                    }
                }
                wrapResult(res, "Utworzono dostawę Gate.") { d ->
                    onAfterGateMutation("GATE_DELIVERY_CREATE", d.reference)
                    JSONObject().put("id", d.id).put("reference", d.reference)
                }
            }

            "update_delivery_dossier" -> {
                val id = payload.optCleanString("deliveryId")
                var res = store.updateDeliveryDossier(
                    deliveryId = id,
                    principal = payload.optCleanString("principal"),
                    bookingRef = payload.optCleanString("bookingRef"),
                    fileHbl = payload.optCleanString("fileHbl"),
                    shipper = payload.optCleanString("shipper"),
                    consignee = payload.optCleanString("consignee"),
                    etd = payload.optCleanString("etd"),
                    originKind = payload.optCleanString("originKind").ifBlank { "PIERWOTNE" },
                    sealNumbers = payload.optCleanString("sealNumbers"),
                    supplier = payload.optCleanString("supplier"),
                    plannedUnits = payload.optSafeInt("plannedUnits", 0),
                    grossWeightKg = payload.optNullableDouble("grossWeightKg"),
                    notes = payload.optCleanString("notes"),
                    operatorName = op,
                    priority = payload.optNullableString("priority")?.let { GateDeliveryPriority.fromRaw(it) },
                    containerType = payload.optNullableString("containerType"),
                    containerNumber = payload.optNullableString("containerNumber"),
                    cutOffAt = payload.optNullableLong("cutOffAt"),
                    updateLogisticsFields = payload.has("priority") || payload.has("containerType") || payload.has("containerNumber") || payload.has("cutOffAt")
                )
                if (res is GateResult.Success) {
                    val requestedAlley = payload.optCleanString("alley")
                    if (requestedAlley.isNotBlank() && !requestedAlley.equals(res.value.alley, ignoreCase = true)) {
                        val relocRes = store.relocateDeliveryAndUnits(
                            deliveryId = id,
                            newLocation = requestedAlley,
                            applyToStagingUnits = true,
                            operatorName = op
                        )
                        if (relocRes is GateResult.Success) {
                            res = relocRes
                        } else if (relocRes is GateResult.Error) {
                            res = relocRes
                        }
                    }
                }
                if (res is GateResult.Success &&
                    (payload.has("unCode") || payload.has("adrUnCode") || payload.has("adrClass") ||
                        payload.has("packingGroup") || payload.has("adrPackingGroup") || payload.has("adrNotes"))
                ) {
                    val reqUn = (payload.optNullableString("adrUnCode") ?: payload.optNullableString("unCode"))
                        ?.trim()?.filter(Char::isDigit)?.takeIf { it.isNotBlank() }
                    val reqClass = payload.optNullableString("adrClass")
                    val reqPg = payload.optNullableString("adrPackingGroup") ?: payload.optNullableString("packingGroup")
                    val reqAdrNotes = payload.optCleanString("adrNotes")
                    val cur = res.value
                    val adrChanged = reqUn != cur.adrUnCode ||
                        (reqUn != null && (reqClass != cur.adrClass || !reqPg.equals(cur.adrPackingGroup, ignoreCase = true) || reqAdrNotes != cur.adrNotes))
                    if (adrChanged) {
                        val adrRes = store.updateDeliveryAdr(
                            deliveryId = id,
                            unCode = reqUn,
                            adrClass = reqClass,
                            packingGroup = reqPg,
                            adrNotes = reqAdrNotes,
                            operatorName = op
                        )
                        if (adrRes is GateResult.Success) {
                            res = adrRes
                        } else if (adrRes is GateResult.Error) {
                            res = adrRes
                        }
                    }
                }
                if (res is GateResult.Success && payload.has("cirStatus")) {
                    val reqCir = payload.optNullableString("cirStatus")?.uppercase(Locale.ROOT)
                    val curCir = res.value.cirStatus?.uppercase(Locale.ROOT)
                    val hasExplicitCirNotes = payload.has("cirNotes")
                    val rawCirNotes = payload.optCleanString("cirNotes")
                        .ifBlank { payload.optCleanString("notes") }
                        .ifBlank { if (reqCir == "IRREGULARITY" && !hasExplicitCirNotes) "Niezgodność C.I.R. (Control Tower Web)" else "" }
                    if (reqCir != curCir || hasExplicitCirNotes) {
                        val cirRes = store.updateDeliveryCir(
                            deliveryId = id,
                            cirStatus = reqCir,
                            cirNotes = rawCirNotes,
                            operatorName = op
                        )
                        if (cirRes is GateResult.Success) {
                            res = cirRes
                        } else if (cirRes is GateResult.Error) {
                            res = cirRes
                        }
                    }
                }
                wrapResult(res, "Zaktualizowano kartotekę dostawy.") { d ->
                    onAfterGateMutation("GATE_DELIVERY_DOSSIER", d.reference)
                    JSONObject().put("id", d.id)
                }
            }

            "update_delivery_adr" -> {
                val res = store.updateDeliveryAdr(
                    deliveryId = payload.optCleanString("deliveryId"),
                    unCode = payload.optNullableString("unCode"),
                    adrClass = payload.optNullableString("adrClass"),
                    packingGroup = payload.optNullableString("packingGroup"),
                    adrNotes = payload.optCleanString("adrNotes"),
                    operatorName = op
                )
                wrapResult(res, "Zaktualizowano dane ADR dostawy.") { d ->
                    onAfterGateMutation("GATE_DELIVERY_ADR", d.reference)
                    JSONObject().put("id", d.id)
                }
            }

            "update_delivery_cir" -> {
                val res = store.updateDeliveryCir(
                    deliveryId = payload.optCleanString("deliveryId"),
                    cirStatus = payload.optNullableString("cirStatus"),
                    cirNotes = payload.optCleanString("cirNotes"),
                    operatorName = op
                )
                wrapResult(res, "Zaktualizowano raport C.I.R.") { d ->
                    onAfterGateMutation("GATE_DELIVERY_CIR", d.reference)
                    JSONObject().put("id", d.id)
                }
            }

            "send_delivery_report" -> {
                val res = store.sendDeliveryAdminReport(
                    deliveryId = payload.optCleanString("deliveryId"),
                    operatorName = op,
                    reportNote = payload.optCleanString("reportNote")
                )
                wrapResult(res, "Przekazano raport 100% do administracji.") { d ->
                    onAfterGateMutation("GATE_DELIVERY_REPORT", d.reference)
                    JSONObject().put("id", d.id)
                }
            }

            "relocate_delivery" -> {
                val res = store.relocateDeliveryAndUnits(
                    deliveryId = payload.optCleanString("deliveryId"),
                    newLocation = payload.optCleanString("newLocation"),
                    applyToStagingUnits = payload.optBoolean("applyToStagingUnits", true),
                    operatorName = op
                )
                wrapResult(res, "Zmieniono alejkę / lokację dostawy.") { d ->
                    onAfterGateMutation("GATE_DELIVERY_RELOCATE", "${d.reference} -> ${d.alley}")
                    JSONObject().put("id", d.id).put("alley", d.alley)
                }
            }

            "assign_delivery_slot" -> {
                val (slotStart, slotEnd) = resolveSlotWindow(payload)
                if (slotStart == null || slotEnd == null) {
                    return GateWebActionResult(false, "Wybierz poprawne okno czasowe slotu.")
                }
                val res = store.assignDeliverySlot(
                    deliveryId = payload.optCleanString("deliveryId"),
                    ramp = payload.optCleanString("ramp"),
                    slotStartTime = slotStart,
                    slotEndTime = slotEnd,
                    operatorName = op
                )
                wrapResult(res, "Przypisano okno czasowe na rampie.") { d ->
                    onAfterGateMutation("GATE_DELIVERY_SLOT", "${d.reference} @ ${d.ramp}")
                    JSONObject().put("id", d.id)
                }
            }

            "confirm_arrival" -> {
                val res = store.confirmArrival(
                    deliveryId = payload.optCleanString("deliveryId"),
                    ramp = payload.optCleanString("ramp"),
                    operatorName = op
                )
                wrapResult(res, "Potwierdzono przyjazd na rampę.") { d ->
                    onAfterGateMutation("GATE_DELIVERY_ARRIVAL", "${d.reference} @ ${d.ramp}")
                    JSONObject().put("id", d.id)
                }
            }

            "close_delivery" -> {
                val res = store.closeDelivery(
                    deliveryId = payload.optCleanString("deliveryId"),
                    closedBy = op
                )
                wrapResult(res, "Zamknięto dostawę.") { d ->
                    onAfterGateMutation("GATE_DELIVERY_CLOSE", d.reference)
                    JSONObject().put("id", d.id)
                }
            }

            "add_unit" -> {
                val res = store.addUnit(
                    deliveryId = payload.optCleanString("deliveryId"),
                    scannedExternalCode = payload.optCleanString("externalCode"),
                    unitType = payload.optCleanString("unitType").ifBlank { "PALETA" },
                    lengthCm = payload.optNullableDouble("lengthCm"),
                    widthCm = payload.optNullableDouble("widthCm"),
                    heightCm = payload.optNullableDouble("heightCm"),
                    operatorName = op,
                    origin = payload.optCleanString("origin").ifBlank { "OBCE" },
                    packageCount = payload.optSafeInt("packageCount", 1),
                    grossWeightKg = payload.optNullableDouble("grossWeightKg"),
                    location = payload.optCleanString("location"),
                    sealNumber = payload.optNullableString("sealNumber")
                )
                wrapResult(res, "Zarejestrowano jednostkę E-Bramy.") { u ->
                    onAfterGateMutation("GATE_UNIT_ADD", u.externalCode)
                    JSONObject().put("id", u.id).put("externalCode", u.externalCode)
                }
            }

            "update_unit" -> {
                val res = store.updateUnitSealAndLocation(
                    unitId = payload.optCleanString("unitId"),
                    sealNumber = payload.optNullableString("sealNumber"),
                    location = payload.optCleanString("location"),
                    packageCount = payload.optSafeInt("packageCount", 1),
                    grossWeightKg = payload.optNullableDouble("grossWeightKg"),
                    origin = payload.optCleanString("origin").ifBlank { "OBCE" },
                    operatorName = op
                )
                wrapResult(res, "Zaktualizowano parametry jednostki.") { u ->
                    onAfterGateMutation("GATE_UNIT_UPDATE", u.externalCode)
                    JSONObject().put("id", u.id)
                }
            }

            "remove_staging_unit" -> {
                val unitId = payload.optCleanString("unitId")
                val res = store.removeStagingUnit(unitId, operatorName = op)
                wrapResult(res, "Usunięto jednostkę ze strefy.") {
                    onAfterGateMutation("GATE_UNIT_REMOVE", unitId)
                    JSONObject().put("id", unitId)
                }
            }

            "block_unit" -> {
                val res = store.blockUnit(
                    unitId = payload.optCleanString("unitId"),
                    reason = payload.optCleanString("reason"),
                    operatorName = op
                )
                wrapResult(res, "Zablokowano jednostkę (kwarantanna).") { u ->
                    onAfterGateMutation("GATE_UNIT_BLOCK", u.externalCode)
                    JSONObject().put("id", u.id)
                }
            }

            "unblock_unit" -> {
                val res = store.unblockUnit(
                    unitId = payload.optCleanString("unitId"),
                    note = payload.optCleanString("note"),
                    operatorName = op
                )
                wrapResult(res, "Odblokowano jednostkę do strefy.") { u ->
                    onAfterGateMutation("GATE_UNIT_UNBLOCK", u.externalCode)
                    JSONObject().put("id", u.id)
                }
            }

            "unit_trace" -> {
                val trace = store.getUnitTrace(payload.optCleanString("unitId"))
                    ?: return GateWebActionResult(false, "Nie znaleziono śladu jednostki.", httpStatus = 404)
                val traceJson = JSONObject().apply {
                    put("externalCode", trace.unit.externalCode)
                    put("unitType", trace.unit.unitType)
                    put("state", trace.unit.state.name)
                    put("location", trace.unit.location)
                    put("sealNumber", trace.unit.sealNumber)
                    put("dimensions", trace.unit.formatDimensionsStar() ?: "—")
                    put("deliveryId", trace.unit.deliveryId)
                    put("deliveryReference", trace.deliveryReference)
                    put("deliveryKind", trace.deliveryKind.name)
                    put("supplier", trace.supplier)
                    put("alley", trace.alley)
                    put("ramp", trace.ramp ?: JSONObject.NULL)
                    put("arrivedAt", trace.arrivedAt ?: JSONObject.NULL)
                    put("plannedAt", trace.plannedAt ?: JSONObject.NULL)
                    put("dispatchReference", trace.dispatchReference ?: JSONObject.NULL)
                    put("vehicle", trace.vehicle ?: JSONObject.NULL)
                    put("loadedAt", trace.loadedAt ?: JSONObject.NULL)
                    put("history", JSONArray().apply {
                        trace.history.forEach { ev ->
                            put(JSONObject().apply {
                                put("id", ev.id)
                                put("action", ev.action)
                                put("details", ev.details)
                                put("createdAt", ev.createdAt)
                            })
                        }
                    })
                    put("photos", JSONArray().apply {
                        trace.photos.forEach { p ->
                            put(JSONObject().apply {
                                put("id", p.id)
                                put("displayName", p.displayName)
                                put("category", p.category.name)
                                put("categoryLabel", p.category.label)
                                put("createdAt", p.createdAt)
                            })
                        }
                    })
                }
                GateWebActionResult(true, "Pobrano historię śledzenia palety.", dataJson = traceJson)
            }

            "create_dispatch" -> {
                val codesArr = payload.optJSONArray("scannedCodes")
                val codes = mutableListOf<String>()
                if (codesArr != null) {
                    for (i in 0 until codesArr.length()) {
                        codesArr.optString(i).trim().takeIf { it.isNotBlank() }?.let { codes += it }
                    }
                } else {
                    payload.optCleanString("codesText")
                        .split('\n', ',', ';', ' ')
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .forEach { codes += it }
                }
                val (slotStart, slotEnd) = resolveSlotWindow(payload)
                val carrierVal = payload.optCleanString("carrier").ifBlank { payload.optCleanString("driver") }
                val res = store.createDispatch(
                    reference = payload.optCleanString("reference"),
                    vehicle = payload.optCleanString("vehicle"),
                    carrier = carrierVal,
                    scannedCodes = codes,
                    operatorName = op,
                    ramp = payload.optNullableString("ramp"),
                    slotStartTime = slotStart,
                    slotEndTime = slotEnd
                )
                wrapResult(res, "Utworzono wydanie TIR / kontenerowe.") { disp ->
                    onAfterGateMutation("GATE_DISPATCH_CREATE", disp.reference)
                    JSONObject().put("id", disp.id).put("reference", disp.reference)
                }
            }

            "scan_dispatch_unit" -> {
                val outcome = store.verifyAndLoadForDispatch(
                    dispatchId = payload.optCleanString("dispatchId"),
                    externalCode = payload.optCleanString("externalCode"),
                    operatorName = op
                )
                if (outcome.isSuccess) {
                    onAfterGateMutation("GATE_DISPATCH_LOAD", outcome.scannedCode)
                }
                val data = JSONObject().apply {
                    put("verdict", outcome.verdict.name)
                    put("loadedCount", outcome.loadedCount)
                    put("totalCount", outcome.totalCount)
                    put("loadedWeightKg", outcome.loadedWeightKg)
                    put("totalWeightKg", outcome.totalWeightKg)
                }
                GateWebActionResult(
                    ok = outcome.isSuccess,
                    message = outcome.message,
                    httpStatus = if (outcome.isSuccess) 200 else 400,
                    dataJson = data
                )
            }

            "complete_dispatch" -> {
                val dispatchId = payload.optCleanString("dispatchId")
                val res = store.completeDispatch(dispatchId, operatorName = op)
                wrapResult(res, "Zamknięto wydanie TIR / kontenerowe.") {
                    onAfterGateMutation("GATE_DISPATCH_COMPLETE", dispatchId)
                    JSONObject().put("id", dispatchId)
                }
            }

            "reopen_dispatch" -> {
                val res = store.reopenDispatch(
                    dispatchId = payload.optCleanString("dispatchId"),
                    reason = payload.optCleanString("reason"),
                    reopenedBy = op
                )
                wrapResult(res, "Otwarto ponownie zamknięte wydanie.") { disp ->
                    onAfterGateMutation("GATE_DISPATCH_REOPEN", disp.reference)
                    JSONObject().put("id", disp.id)
                }
            }

            "checkin_transport" -> {
                val res = store.checkInTransport(
                    licensePlate = payload.optCleanString("licensePlate"),
                    carrier = payload.optCleanString("carrier"),
                    referenceNumber = payload.optCleanString("referenceNumber"),
                    deliveryId = payload.optNullableString("deliveryId"),
                    dispatchId = payload.optNullableString("dispatchId"),
                    notes = payload.optCleanString("notes"),
                    operatorName = op
                )
                wrapResult(res, "Zarejestrowano transport na bramie.") { visit ->
                    onAfterGateMutation("GATE_TRANSPORT_CHECKIN", "${visit.licensePlate} (${visit.carrier})")
                    JSONObject().put("id", visit.id)
                }
            }

            "assign_transport_ramp" -> {
                val res = store.assignTransportToRamp(
                    transportId = payload.optCleanString("transportId"),
                    ramp = payload.optCleanString("ramp"),
                    deliveryId = payload.optNullableString("deliveryId"),
                    operatorName = op
                )
                wrapResult(res, "Skierowano pojazd na rampę.") { visit ->
                    onAfterGateMutation("GATE_TRANSPORT_RAMP", visit.licensePlate)
                    JSONObject().put("id", visit.id)
                }
            }

            "block_transport" -> {
                val res = store.blockTransport(
                    transportId = payload.optCleanString("transportId"),
                    reason = payload.optCleanString("reason"),
                    operatorName = op
                )
                wrapResult(res, "Zablokowano pojazd na bramie.") { visit ->
                    onAfterGateMutation("GATE_TRANSPORT_BLOCK", visit.licensePlate)
                    JSONObject().put("id", visit.id)
                }
            }

            "checkout_transport" -> {
                val res = store.checkOutTransport(
                    transportId = payload.optCleanString("transportId"),
                    operatorName = op
                )
                wrapResult(res, "Zarejestrowano wyjazd pojazdu.") { visit ->
                    onAfterGateMutation("GATE_TRANSPORT_CHECKOUT", visit.licensePlate)
                    JSONObject().put("id", visit.id)
                }
            }

            "delete_photo" -> {
                val photoId = payload.optCleanString("photoId")
                val res = store.deleteDeliveryPhoto(photoId, operatorName = op)
                wrapResult(res, "Usunięto zdjęcie dowodowe.") { photo ->
                    deleteGatePhotoFile(context, photo.relativePath)
                    onAfterGateMutation("GATE_PHOTO_DELETE", photo.displayName)
                    JSONObject().put("id", photo.id)
                }
            }

            "sync_cloud" -> {
                onAfterGateMutation("GATE_MANUAL_SYNC", "Wymuszenie synchronizacji z panelu Web")
                GateWebActionResult(true, "Uruchomiono synchronizację kolejki Gate z chmurą.")
            }

            else -> GateWebActionResult(false, "Nieznana akcja Gate: $action", httpStatus = 400)
        }
    }

    private fun resolveSlotWindow(payload: JSONObject): Pair<Long?, Long?> {
        val explicitStart = payload.optNullableLong("slotStartTime")?.takeIf { it > 0L }
        val explicitEnd = payload.optNullableLong("slotEndTime")?.takeIf { it > 0L }
        if (explicitStart != null) {
            return explicitStart to (explicitEnd ?: (explicitStart + 7_200_000L))
        }
        val startHour = when {
            !payload.isNull("slotStartHour") -> payload.optSafeInt("slotStartHour", -1)
            !payload.isNull("startHour") -> payload.optSafeInt("startHour", -1)
            else -> -1
        }
        val dayOffset = if (!payload.isNull("slotDayOffset")) {
            payload.optSafeInt("slotDayOffset", -1)
        } else if (startHour in 0..23) {
            0
        } else {
            -1
        }
        val endHour = if (!payload.isNull("slotEndHour")) payload.optSafeInt("slotEndHour", startHour + 2) else (startHour + 2)
        if (dayOffset in 0..7 && startHour in 0..23 && endHour > startHour && endHour <= 24) {
            return slotBoundsForDay(dayOffset, GateSlotWindow(startHour, endHour))
        }
        return null to null
    }

    private inline fun <T> wrapResult(
        result: GateResult<T>,
        successMessage: String,
        onSuccess: (T) -> JSONObject
    ): GateWebActionResult = when (result) {
        is GateResult.Success -> GateWebActionResult(
            ok = true,
            message = successMessage,
            httpStatus = 200,
            dataJson = onSuccess(result.value)
        )
        is GateResult.Error -> GateWebActionResult(
            ok = false,
            message = result.message,
            httpStatus = 400
        )
    }

    companion object {
        internal fun normalizeWebGateRoles(rawRoles: Set<String>): Set<String> = buildSet {
            rawRoles.forEach { raw ->
                when (raw.trim().uppercase(Locale.ROOT)) {
                    "OFFICE", "BIURO" -> add("OFFICE")
                    "WAREHOUSE", "MAGAZYN", "RECEIVING", "DISPATCH" -> add("WAREHOUSE")
                    "MANAGER", "KIEROWNIK", "MANAGE" -> add("MANAGER")
                }
            }
        }

        fun buildT1StateJson(t1ViewModel: AtypicalViewModel): String {
            return try {
                val records = t1ViewModel.records.value
                JSONObject().apply {
                    put("syncState", t1ViewModel.syncState.value)
                    put("syncError", t1ViewModel.syncError.value)
                    put("pendingCount", t1ViewModel.pendingCount.value)
                    put("isCloudAuthenticated", t1ViewModel.isCloudAuthenticated.value)
                    put("records", JSONArray().apply {
                        records.forEach { r: AtypicalRecord ->
                            put(JSONObject().apply {
                                put("id", r.id)
                                put("documentGroupId", r.documentGroupId)
                                put("documentNumber", r.documentNumber)
                                put("documentType", r.documentType)
                                put("carrierSide", r.carrierSide)
                                put("packageIndex", r.packageIndex)
                                put("packageTotal", r.packageTotal)
                                put("status", r.status)
                                put("notes", r.notes)
                                put("createdAt", r.createdAt)
                                put("updatedAt", r.updatedAt)
                                put("createdBy", r.createdBy)
                            })
                        }
                    })
                }.toString()
            } catch (e: Exception) {
                JSONObject().apply {
                    put("syncState", "BŁĄD")
                    put("syncError", e.message ?: "Błąd odczytu T1/MRN")
                    put("pendingCount", 0)
                    put("records", JSONArray())
                }.toString()
            }
        }

        fun executeT1Action(
            t1ViewModel: AtypicalViewModel,
            action: String,
            payload: JSONObject,
            defaultOperator: String,
            isAdmin: Boolean = false,
            onAfterMutation: (action: String, details: String) -> Unit
        ): GateWebActionResult {
            val op = payload.optNullableString("operator") ?: defaultOperator.ifBlank { "Dyspozytor Web" }
            return when (action.trim().lowercase(Locale.ROOT)) {
                "t1_add", "add" -> {
                    val docNum = payload.optCleanString("documentNumber")
                    val pkgCount = payload.optSafeInt("packageCount", 1)
                    val docType = payload.optCleanString("documentType").ifBlank { "T1" }
                    val carrier = payload.optCleanString("carrierSide").ifBlank { "DHL" }
                    val notes = payload.optCleanString("notes")
                    val ok = t1ViewModel.addDocument(docNum, pkgCount, docType, carrier, notes, op)
                    if (!ok) {
                        GateWebActionResult(false, "Podaj poprawny numer dokumentu T1/MRN oraz liczbę paczek (1–999).")
                    } else {
                        onAfterMutation("T1_ADD", "$docType $docNum ($pkgCount szt.)")
                        GateWebActionResult(true, "Dodano zgłoszenie $docType $docNum ($pkgCount szt.).")
                    }
                }

                "t1_update_group", "update_group" -> {
                    val groupId = payload.optCleanString("groupId")
                    val docNum = payload.optCleanString("documentNumber")
                    val docType = payload.optCleanString("documentType").ifBlank { "T1" }
                    val carrier = payload.optCleanString("carrierSide").ifBlank { "DHL" }
                    val notes = payload.optCleanString("notes")
                    val ok = t1ViewModel.updateDocumentGroup(groupId, docNum, docType, carrier, notes)
                    if (!ok) {
                        GateWebActionResult(false, "Nie udało się zaktualizować dokumentu T1/MRN.")
                    } else {
                        onAfterMutation("T1_UPDATE_GROUP", "$docType $docNum")
                        GateWebActionResult(true, "Zaktualizowano grupę dokumentu $docNum.")
                    }
                }

                "t1_update_status", "update_status" -> {
                    val recordId = payload.optCleanString("recordId")
                    val status = payload.optCleanString("status").uppercase(Locale.ROOT)
                    if (status != AtypicalViewModel.STATUS_IN_WAREHOUSE && status != AtypicalViewModel.STATUS_RELEASED) {
                        return GateWebActionResult(false, "Nieprawidłowy status T1/MRN: $status")
                    }
                    t1ViewModel.updatePackageStatus(recordId, status)
                    onAfterMutation("T1_STATUS", "$recordId -> $status")
                    GateWebActionResult(true, "Zmieniono status paczki $recordId na $status.")
                }

                "t1_bulk_group_status", "bulk_group_status" -> {
                    val groupId = payload.optCleanString("groupId")
                    val status = payload.optCleanString("status").uppercase(Locale.ROOT)
                    if (status != AtypicalViewModel.STATUS_IN_WAREHOUSE && status != AtypicalViewModel.STATUS_RELEASED) {
                        return GateWebActionResult(false, "Nieprawidłowy status grupy T1/MRN: $status")
                    }
                    val matching = t1ViewModel.records.value.filter { it.documentGroupId == groupId }
                    if (matching.isEmpty()) {
                        return GateWebActionResult(false, "Nie znaleziono dokumentu T1/MRN.")
                    }
                    matching.forEach { rec ->
                        t1ViewModel.updatePackageStatus(rec.id, status)
                    }
                    onAfterMutation("T1_GROUP_STATUS", "$groupId (${matching.size} szt.) -> $status")
                    GateWebActionResult(true, "Zaktualizowano status ${matching.size} paczek na $status.")
                }

                "t1_delete_package", "delete_package" -> {
                    if (!isAdmin) {
                        return GateWebActionResult(
                            false,
                            "Usuwanie pozycji T1/MRN wymaga uprawnień administratora.",
                            httpStatus = 403
                        )
                    }
                    val recordId = payload.optCleanString("recordId")
                    val ok = t1ViewModel.deletePackage(recordId, isAdmin = true)
                    if (!ok) {
                        GateWebActionResult(false, "Nie znaleziono paczki do usunięcia.", httpStatus = 404)
                    } else {
                        onAfterMutation("T1_DELETE", recordId)
                        GateWebActionResult(true, "Usunięto pozycję $recordId z rejestru T1/MRN.")
                    }
                }

                "t1_delete_group", "delete_group" -> {
                    if (!isAdmin) {
                        return GateWebActionResult(
                            false,
                            "Usuwanie zgłoszeń T1/MRN wymaga uprawnień administratora.",
                            httpStatus = 403
                        )
                    }
                    val groupId = payload.optCleanString("groupId")
                    val deletedCount = t1ViewModel.deleteDocumentGroup(groupId, isAdmin = true)
                    if (deletedCount <= 0) {
                        GateWebActionResult(false, "Nie znaleziono dokumentu T1/MRN do usunięcia.", httpStatus = 404)
                    } else {
                        onAfterMutation("T1_DELETE_GROUP", "$groupId ($deletedCount szt.)")
                        GateWebActionResult(true, "Usunięto zgłoszenie T1/MRN ($deletedCount pozycji).")
                    }
                }

                "t1_sync", "sync" -> {
                    t1ViewModel.synchronizeNow()
                    GateWebActionResult(true, "Uruchomiono synchronizację T1/MRN.")
                }

                else -> GateWebActionResult(false, "Nieznana akcja T1/MRN: $action")
            }
        }

        private fun escapeCsvCell(value: String): String = WarehouseFormatters.escapeCsvCell(value)
    }
}

private fun JSONObject.optCleanString(key: String): String =
    if (!has(key) || isNull(key)) "" else optString(key, "").trim()

private fun JSONObject.optNullableString(key: String): String? =
    optCleanString(key).takeIf { it.isNotBlank() }

private fun JSONObject.optNullableDouble(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    val raw = opt(key) ?: return null
    return when (raw) {
        is Number -> raw.toDouble().takeIf { !it.isNaN() && !it.isInfinite() }
        is String -> raw.trim().replace(',', '.').toDoubleOrNull()?.takeIf { !it.isNaN() && !it.isInfinite() }
        else -> null
    }
}

private fun JSONObject.optNullableLong(key: String): Long? {
    if (!has(key) || isNull(key)) return null
    val raw = opt(key) ?: return null
    return when (raw) {
        is Number -> raw.toLong()
        is String -> raw.trim().toLongOrNull()
        else -> null
    }
}

private fun JSONObject.optSafeInt(key: String, default: Int = 0): Int {
    if (!has(key) || isNull(key)) return default
    val raw = opt(key) ?: return default
    return when (raw) {
        is Number -> raw.toInt()
        is String -> raw.trim().toIntOrNull() ?: default
        else -> default
    }
}
