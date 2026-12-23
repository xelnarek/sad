package com.example.gate

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * KapiKluska Global (CFS / Magazyn Czasowego Składowania / E-Brama) domain models.
 * Isolated from KapiKluska courier AWB and T1/MRN collections.
 */
enum class GateDeliveryKind { IMPORT, EXPORT }

enum class GateUnitState { IN_STAGING, ASSIGNED_TO_LOAD, LOADED, BLOCKED }

enum class GateSyncStatus { PENDING, SYNCING, SYNCED, ERROR }

enum class GateSlaStatus { ON_TIME, DELAYED, OVERDUE_WAITING, NO_SCHEDULE }

enum class GateStagingAgeSeverity { NORMAL, WARNING, OVERDUE }

enum class GateTransportStatus { CHECKED_IN, AT_RAMP, CHECKED_OUT, BLOCKED }

/** A blocked vehicle remains physically on site until an explicit checkout is recorded. */
internal fun isGateTransportOnSite(status: GateTransportStatus): Boolean =
    status == GateTransportStatus.CHECKED_IN ||
        status == GateTransportStatus.AT_RAMP ||
        status == GateTransportStatus.BLOCKED

/** Compare plates without separators so "DW 12345", "DW-12345" and "DW12345" are equivalent. */
internal fun normalizeGateLicensePlate(value: String): String =
    value.uppercase(Locale.ROOT).filter(Char::isLetterOrDigit)

enum class GatePhotoCategory(val label: String) {
    ON_TRUCK("Zdjęcie na aucie"),
    IN_WAREHOUSE("Zdjęcie na magazynie"),
    MARKING_LABEL("Etykieta oznaczeń"),
    OTHER("Inne zdjęcie")
}

enum class GateTab(val title: String) {
    DASHBOARD("Pulpit"),
    DELIVERIES("Dostawy"),
    DISPATCHES("Wydania"),
    REGISTRY("Stany"),
    TRANSPORT("Brama"),
    TEAM_AND_LOG("Zespół i log")
}

enum class GateDeliveryModeFilter(val label: String) {
    ALL("Wszystkie"),
    EXPORT_CFS("Eksport (CFS)"),
    IMPORT_DEVANNING("Import")
}

enum class GateRegistryViewMode(val label: String) {
    STOCK_TABLE("Stany magazynowe"),
    MOVEMENT_SCHEDULE("Harmonogram ruchów"),
    UNIT_CARDS("Kartoteka E-Bramy")
}

enum class GateWorkSegment(val label: String) {
    PENDING("Oczekujące"),
    RECEIVED("Przyjęte"),
    ARCHIVE("Archiwum")
}

enum class GateDeliveryFilter(val label: String) {
    ALL("Wszystkie"),
    PENDING_ARRIVAL("Oczekujące"),
    AT_RAMP("Przyjęte"),
    CLOSED("Archiwum")
}

enum class GateUnitFilter(val label: String) {
    ALL("Wszystkie"),
    IN_STAGING("Na stanie"),
    ASSIGNED_TO_LOAD("Do wydania"),
    LOADED("Załadowane"),
    BLOCKED("Zablokowane")
}

enum class GateTransportFilter(val label: String) {
    ALL("Wszystkie"),
    ACTIVE("Oczekujące"),
    AT_RAMP("Przyjęte"),
    COMPLETED("Archiwum")
}

enum class GateAuditFilter(val label: String) {
    ALL("Wszystkie"),
    DELIVERY("Dostawy"),
    UNIT("Jednostki"),
    DISPATCH("Wydania"),
    PHOTO("Zdjęcia"),
    TRANSPORT("Transport")
}

data class GateTransportVisit(
    val id: String,
    val licensePlate: String,
    val carrier: String,
    val referenceNumber: String = "",
    val deliveryId: String? = null,
    val dispatchId: String? = null,
    val checkInTime: Long,
    val checkOutTime: Long? = null,
    val status: GateTransportStatus = GateTransportStatus.CHECKED_IN,
    val notes: String = "",
    val updatedAt: Long = checkInTime
)

data class GateDelivery(
    val id: String,
    val reference: String,
    val kind: GateDeliveryKind,
    val supplier: String,
    val plannedUnits: Int,
    val grossWeightKg: Double?,
    val alley: String,
    val notes: String,
    val createdAt: Long,
    val closedAt: Long? = null,
    val actualUnits: Int = 0,
    val ramp: String? = null,
    val arrivedAt: Long? = null,
    val plannedAt: Long? = null,
    val slotStartTime: Long? = null,
    val slotEndTime: Long? = null,
    val updatedAt: Long = createdAt,
    val principal: String = "",
    val bookingRef: String = "",
    val fileHbl: String = "",
    val shipper: String = "",
    val consignee: String = "",
    val etd: String = "",
    val originKind: String = "PIERWOTNE",
    val adrUnCode: String? = null,
    val adrClass: String? = null,
    val adrPackingGroup: String? = null,
    val adrNotes: String = "",
    val sealNumbers: String = "",
    val cirStatus: String? = null,
    val cirNotes: String = "",
    val reportSentAt: Long? = null,
    val reportSentBy: String? = null,
    val priority: GateDeliveryPriority = GateDeliveryPriority.NORMAL,
    val containerType: String? = null,
    val containerNumber: String? = null,
    val cutOffAt: Long? = null,
    val isTest: Boolean = false
) {
    val hasAdr: Boolean
        get() = !adrUnCode.isNullOrBlank() || !adrClass.isNullOrBlank()

    val hasContainerInfo: Boolean
        get() = !containerType.isNullOrBlank() || !containerNumber.isNullOrBlank()

    fun formatContainerLabel(): String = formatGateContainerSummary(containerType, containerNumber)

    fun isDemoOrTest(): Boolean =
        isTest || com.example.util.WarehouseFormatters.isDemoOrTestText(reference, bookingRef, notes)

    fun formatAdrBadge(): String {
        if (!hasAdr) return "--"
        val parts = mutableListOf<String>()
        if (!adrUnCode.isNullOrBlank()) parts += "UN:${adrUnCode.trim()}"
        if (!adrClass.isNullOrBlank()) parts += "C:${adrClass.trim()}"
        if (!adrPackingGroup.isNullOrBlank()) parts += "P:${adrPackingGroup.trim()}"
        return parts.joinToString(", ")
    }

    fun activeSealsList(units: List<GateUnit> = emptyList()): List<String> {
        val fromDelivery = sealNumbers.split(',', ';', ' ')
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val fromUnits = units.mapNotNull { it.sealNumber.trim().takeIf(String::isNotBlank) }
        return (fromDelivery + fromUnits).distinct()
    }
}

data class GateUnit(
    val id: String,
    val deliveryId: String,
    val externalCode: String,
    val unitType: String,
    val lengthCm: Double?,
    val widthCm: Double?,
    val heightCm: Double?,
    val state: GateUnitState,
    val dispatchId: String?,
    val createdAt: Long,
    val blockedReason: String? = null,
    val blockedAt: Long? = null,
    val updatedAt: Long = createdAt,
    val origin: String = "OBCE",
    val packageCount: Int = 1,
    val grossWeightKg: Double? = null,
    val location: String = "",
    val sealNumber: String = "",
    val createdBy: String = ""
) {
    fun formatDimensionsStar(): String? {
        if (lengthCm == null || widthCm == null || heightCm == null) return null
        fun fmt(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.1f", v)
        return "${fmt(lengthCm)}*${fmt(widthCm)}*${fmt(heightCm)} cm"
    }
}

data class GateUnitTrace(
    val unit: GateUnit,
    val deliveryReference: String,
    val deliveryKind: GateDeliveryKind,
    val supplier: String,
    val alley: String,
    val ramp: String?,
    val arrivedAt: Long?,
    val dispatchReference: String?,
    val vehicle: String?,
    val loadedAt: Long?,
    val history: List<GateAuditEvent>,
    val photos: List<GatePhoto> = emptyList(),
    val plannedAt: Long? = null
)

data class GateDispatch(
    val id: String,
    val reference: String,
    val vehicle: String,
    val carrier: String,
    val createdAt: Long,
    val completedAt: Long? = null,
    val unitCount: Int = 0,
    val loadedCount: Int = 0,
    val slotStartTime: Long? = null,
    val slotEndTime: Long? = null,
    val ramp: String? = null,
    val updatedAt: Long = createdAt
)

data class GateDispatchUnitItem(
    val unit: GateUnit,
    val loadedAt: Long?
)

data class GateStats(
    val openDeliveries: Int = 0,
    val closedDeliveries: Int = 0,
    val stagingUnits: Int = 0,
    val openDispatches: Int = 0,
    val totalPhotos: Int = 0,
    val blockedUnits: Int = 0,
    val agingAlertUnits: Int = 0,
    val delayedDeliveries: Int = 0,
    val activeTransports: Int = 0,
    val pendingSyncCount: Int = 0
)

data class GateKpiMetrics(
    val totalDeliveries: Int = 0,
    val closedDeliveries: Int = 0,
    val onTimePercent: Int = 100,
    val discrepancyCount: Int = 0,
    val totalUnitsRegistered: Int = 0,
    val totalUnitsLoaded: Int = 0,
    val blockedUnits: Int = 0,
    val activeTransportsCount: Int = 0,
    val avgTransportDwellMinutes: Long = 0L,
    val peakSlotLabel: String = "Brak danych"
)

data class GateDuplicateBookingAlert(
    val bookingRef: String,
    val occurrences: Int,
    val principalOrSupplier: String,
    val deliveryIds: List<String>
)

data class GateUnreportedExportAlert(
    val deliveryId: String,
    val reference: String,
    val bookingRef: String,
    val principalOrSupplier: String,
    val completedDateLabel: String,
    val completedTimeLabel: String
)

data class GateGlobalDashboardSummary(
    // Załadunki (Outbound Dispatches)
    val loadingsPending: Int = 0,
    val loadingsInProgress: Int = 0,
    val loadingsPlanned: Int = 0,
    val loadingsCompleted: Int = 0,
    // Eksport (CFS Export Deliveries)
    val exportToReceive: Int = 0,
    val exportToReport: Int = 0,
    val exportReceivedToday: Int = 0,
    val exportInStock: Int = 0,
    // Rozformowania (Import Devanning)
    val devanningPercent: Int = 0,
    val devanningCompletedCount: Int = 0,
    val devanningTotalCount: Int = 0,
    // Obsługa ADR
    val adrDeliveries: List<GateDelivery> = emptyList(),
    // Informacje i alerty (OUT / EX)
    val remainingAdvisedDispatches: Int = 0,
    val duplicateBookingAlerts: List<GateDuplicateBookingAlert> = emptyList(),
    val unreportedExportAlerts: List<GateUnreportedExportAlert> = emptyList(),
    // Rozszerzona sygnalizacja operacyjna (bez dźwięku)
    val urgentOpenCount: Int = 0,
    val overdueSlaCount: Int = 0,
    val cutOffAlertCount: Int = 0,
    val discrepancyAlertCount: Int = 0,
    val missingSlotCount: Int = 0
) {
    val totalCriticalAlertsCount: Int
        get() = duplicateBookingAlerts.size +
            unreportedExportAlerts.size +
            urgentOpenCount +
            overdueSlaCount +
            cutOffAlertCount +
            discrepancyAlertCount +
            missingSlotCount
}

data class GateUnitPreset(
    val label: String,
    val unitType: String,
    val lengthCm: Double,
    val widthCm: Double,
    val heightCm: Double
)

data class GateSlotWindow(
    val startHour: Int,
    val endHour: Int
) {
    val label: String
        get() = String.format(Locale.US, "%02d:00–%02d:00", startHour, endHour)
}

data class GateSlotOccupancy(
    val ramp: String,
    val startTime: Long,
    val endTime: Long,
    val windowLabel: String,
    val occupiedByRef: String?,
    val isDelivery: Boolean,
    val plannedUnits: Int,
    val windowTotalBookings: Int,
    val isPeakHour: Boolean
) {
    val isFree: Boolean get() = occupiedByRef == null
}

val GATE_STANDARD_RAMPS = listOf("R-01", "R-02", "R-03", "R-04", "R-05", "R-06")

val GATE_SCHEDULE_COLUMNS = listOf(
    "KURIER",
    "Outbound Slot 1",
    "Outbound Slot 2",
    "R-01",
    "R-02",
    "R-03",
    "R-04",
    "R-05",
    "R-06"
)

data class GateAlleyZoneInfo(
    val code: String,
    val title: String,
    val description: String
)

val GATE_ALLEY_ZONES = listOf(
    GateAlleyZoneInfo("ML-10", "Strefa Kontenerowa ML-10", "Bezpośrednie składowanie posadzkowe (bez regałów) • załadunek kontenerowy w tym samym tygodniu"),
    GateAlleyZoneInfo("ML-11", "Strefa Kontenerowa ML-11", "Konsolidacja eksportowa bez regałów • wysyłka w bieżącym tygodniu"),
    GateAlleyZoneInfo("ML-12", "Strefa Kontenerowa ML-12", "Bufor wysokorotacyjny przy bramach (bez regałów) • załadunek w tym samym tygodniu"),
    GateAlleyZoneInfo("ML-13", "Strefa Kontenerowa ML-13", "Dodatkowa strefa posadzkowa dla pełnych ładunków kontenerowych / TIR"),
    GateAlleyZoneInfo("AL-01", "Alejka Kontenerowa AL-01", "Strefa wyładunku i szybkiego cross-docku kontenerowego (bez regałów)"),
    GateAlleyZoneInfo("AL-02", "Alejka Kontenerowa AL-02", "Strefa konsolidacji ładunków LCL pod kontenery tygodniowe"),
    GateAlleyZoneInfo("AL-03", "Alejka Kontenerowa AL-03", "Strefa palet gabarytowych i wielokartonowych (bez regałów)"),
    GateAlleyZoneInfo("AL-04", "Alejka Kontenerowa AL-04", "Rozformowanie importowe i przygotowanie bezpośrednie pod TIR"),
    GateAlleyZoneInfo("EXP-KONTENER-A", "Plac Eksportowy Kontener A", "Gotowe partie eksportowe przypisane pod kontenery morskie tego tygodnia"),
    GateAlleyZoneInfo("EXP-KONTENER-B", "Plac Eksportowy Kontener B", "Rozszerzona strefa konsolidacji kontenerowej (bez regałów)"),
    GateAlleyZoneInfo("BUF-RAMPA", "Bufor Rampa (Bezpośredni)", "Oczekiwanie przed bramą na natychmiastowy załadunek kontenera / TIR"),
    GateAlleyZoneInfo("ADR-STREFA", "Strefa Kontenerowa ADR", "Wydzielona strefa posadzkowa towarów niebezpiecznych (bez regałów)")
)

val GATE_STANDARD_ALLEYS = GATE_ALLEY_ZONES.map { it.code }

fun findGateAlleyZoneInfo(code: String): GateAlleyZoneInfo? {
    val normalized = code.trim()
    if (normalized.isBlank()) return null
    return GATE_ALLEY_ZONES.firstOrNull { it.code.equals(normalized, ignoreCase = true) }
}

val GATE_SLOT_WINDOWS = listOf(
    GateSlotWindow(6, 8),
    GateSlotWindow(8, 10),
    GateSlotWindow(10, 12),
    GateSlotWindow(12, 14),
    GateSlotWindow(14, 16),
    GateSlotWindow(16, 18),
    GateSlotWindow(18, 20)
)

val GATE_UNIT_PRESETS = listOf(
    GateUnitPreset("EUR 120×80×140", "PALETA", 120.0, 80.0, 140.0),
    GateUnitPreset("ISO 120×100×160", "PALETA", 120.0, 100.0, 160.0),
    GateUnitPreset("Półpaleta 80×60×120", "PALETA", 80.0, 60.0, 120.0),
    GateUnitPreset("Skrzynia 120×80×100", "PALETA", 120.0, 80.0, 100.0),
    GateUnitPreset("Karton 40×50×40", "Brak", 40.0, 50.0, 40.0),
    GateUnitPreset("Karton 33×24×50", "Brak", 33.0, 24.0, 50.0)
)

sealed class GateResult<out T> {
    data class Success<T>(val value: T) : GateResult<T>()
    data class Error(val message: String) : GateResult<Nothing>()
}

data class GatePhoto(
    val id: String,
    val deliveryId: String,
    val relativePath: String,
    val displayName: String,
    val createdAt: Long,
    val storagePath: String? = null,
    val remoteUrl: String? = null,
    val syncStatus: GateSyncStatus = GateSyncStatus.PENDING,
    val updatedAt: Long = createdAt,
    val category: GatePhotoCategory = GatePhotoCategory.OTHER
) {
    val synced: Boolean
        get() = syncStatus == GateSyncStatus.SYNCED
}

data class GateAuditEvent(
    val id: String,
    val deliveryId: String?,
    val unitCode: String?,
    val action: String,
    val details: String,
    val createdAt: Long
)

data class GateDispatchReopenEvent(
    val id: String,
    val dispatchId: String,
    val reason: String,
    val reopenedBy: String,
    val previousCompletedAt: Long,
    val reopenedAt: Long
)

data class GateStagingAgeInfo(
    val daysInStaging: Int,
    val sameCalendarWeek: Boolean,
    val severity: GateStagingAgeSeverity,
    val label: String
)

data class GateDeliveryTimeliness(
    val status: GateSlaStatus,
    val delayMinutes: Long,
    val label: String
)

data class GateOutboxItem(
    val id: String,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val createdAt: Long,
    val retryCount: Int = 0,
    val lastError: String? = null
)

data class GateCloudSyncSummary(
    val isSignedIn: Boolean = false,
    val signedInEmail: String? = null,
    val isAnonymousSession: Boolean = false,
    val pendingOperations: Int = 0,
    val pendingPhotos: Int = 0,
    val isSyncing: Boolean = false,
    val isRealtimeActive: Boolean = false,
    val lastRealtimeEventAt: Long? = null,
    val lastSyncedAt: Long? = null,
    val lastError: String? = null,
    val hasPermissionError: Boolean = false,
    val confirmedSourcesCount: Int = if (isRealtimeActive) 8 else 0,
    val expectedSourcesCount: Int = 8,
    val hasPendingWrites: Boolean = false,
    val sourceStates: Map<String, com.example.data.SnapshotHealthState> = emptyMap()
)

data class GateRealtimeUpdate(
    val isConnected: Boolean,
    val source: String,
    val timestamp: Long = System.currentTimeMillis(),
    val errorMessage: String? = null,
    val dataChanged: Boolean = true,
    val isPermissionDenied: Boolean = false,
    val requiresGoogleSignIn: Boolean = false,
    val confirmedSourcesCount: Int = if (isConnected) 8 else 0,
    val expectedSourcesCount: Int = 8,
    val hasPendingWrites: Boolean = false,
    val sourceStates: Map<String, com.example.data.SnapshotHealthState> = emptyMap()
)

private const val SLA_GRACE_MINUTES = 5L
private const val MILLIS_PER_MINUTE = 60_000L
private const val MILLIS_PER_DAY = 86_400_000L

fun formatHandlingDuration(arrivedAt: Long?, closedAt: Long?, nowMillis: Long = System.currentTimeMillis()): String {
    val start = arrivedAt ?: return "—"
    val end = closedAt ?: nowMillis
    val totalSec = ((end - start).coerceAtLeast(0L)) / 1000L
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return when {
        hours > 0L -> "${hours}h ${minutes}m"
        minutes > 0L -> "${minutes}m ${seconds}s"
        else -> "${seconds}s"
    }
}

fun isSameLocalDay(t1: Long, t2: Long): Boolean {
    val c1 = Calendar.getInstance().apply { timeInMillis = t1 }
    val c2 = Calendar.getInstance().apply { timeInMillis = t2 }
    return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
        c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
}

fun computeGlobalDashboardSummary(
    deliveries: List<GateDelivery>,
    allUnits: List<GateUnit>,
    dispatches: List<GateDispatch>,
    nowMillis: Long = System.currentTimeMillis()
): GateGlobalDashboardSummary {
    val loadingsCompleted = dispatches.count { it.completedAt != null }
    val openDispatches = dispatches.filter { it.completedAt == null }
    val loadingsInProgress = openDispatches.count { it.loadedCount > 0 }
    val loadingsPlanned = openDispatches.count { it.loadedCount == 0 && (it.slotStartTime != null || !it.ramp.isNullOrBlank()) }
    val loadingsPending = openDispatches.count { it.loadedCount == 0 && it.slotStartTime == null && it.ramp.isNullOrBlank() }

    val exportDeliveries = deliveries.filter { it.kind == GateDeliveryKind.EXPORT }
    val exportToReceive = exportDeliveries.count { it.closedAt == null && it.arrivedAt == null }
    val exportReceivedToday = exportDeliveries.count { d ->
        val ts = d.arrivedAt ?: d.closedAt ?: d.createdAt
        (d.arrivedAt != null || d.closedAt != null || d.actualUnits > 0) && isSameLocalDay(ts, nowMillis)
    }

    val deliveryKindById = deliveries.associate { it.id to it.kind }
    val exportInStock = allUnits.count { u ->
        u.state == GateUnitState.IN_STAGING && deliveryKindById[u.deliveryId] == GateDeliveryKind.EXPORT
    }

    // Export completed (either closedAt != null OR actualUnits >= plannedUnits && plannedUnits > 0) without admin report
    // Demo/test deliveries never fire production alerts
    val liveExportDeliveries = exportDeliveries.filterNot { it.isDemoOrTest() }
    val unreportedExports = liveExportDeliveries.filter { isExportMissingReport(it) }
    val unreportedAlerts = unreportedExports.map { d ->
        val doneTs = d.closedAt ?: d.updatedAt
        val party = d.principal.ifBlank { d.supplier.ifBlank { "Zleceniodawca" } }
        val bRef = d.bookingRef.ifBlank { d.reference }
        GateUnreportedExportAlert(
            deliveryId = d.id,
            reference = d.reference,
            bookingRef = bRef,
            principalOrSupplier = party,
            completedDateLabel = formatGateIsoDate(doneTs),
            completedTimeLabel = formatGateTime24(doneTs)
        )
    }

    // Duplicate Export Bookings (>= 2 live EXPORT deliveries sharing a non-blank normalized bookingRef)
    val duplicateBookingAlerts = liveExportDeliveries
        .filter { it.bookingRef.trim().isNotBlank() }
        .groupBy { it.bookingRef.trim().uppercase(Locale.ROOT) }
        .filter { (_, group) -> group.size >= 2 }
        .map { (_, group) ->
            val first = group.first()
            val party = first.principal.ifBlank { first.supplier.ifBlank { "Magazyn" } }
            GateDuplicateBookingAlert(
                bookingRef = first.bookingRef.trim(),
                occurrences = group.size,
                principalOrSupplier = party,
                deliveryIds = group.map { it.id }
            )
        }
        .sortedByDescending { it.occurrences }

    // Import Devanning (Rozformowania)
    val importDeliveries = deliveries.filter { it.kind == GateDeliveryKind.IMPORT }
    val devanningTotal = importDeliveries.size
    val devanningDone = importDeliveries.count { it.closedAt != null || it.reportSentAt != null }
    val devanningPercent = if (devanningTotal == 0) {
        0
    } else {
        val plannedSum = importDeliveries.sumOf { it.plannedUnits.coerceAtLeast(1) }
        val actualSum = importDeliveries.sumOf { d ->
            if (d.closedAt != null) d.plannedUnits.coerceAtLeast(d.actualUnits.coerceAtLeast(1))
            else d.actualUnits.coerceAtMost(d.plannedUnits.coerceAtLeast(1))
        }
        ((actualSum * 100) / plannedSum.coerceAtLeast(1)).coerceIn(0, 100)
    }

    val adrDeliveries = deliveries.filter { it.hasAdr }
    val liveDeliveries = deliveries.filterNot { it.isDemoOrTest() }
    val evaluatedLive = liveDeliveries.map { it to evaluateDeliveryAlerts(it, nowMillis) }
    val urgentOpenCount = evaluatedLive.count { (d, _) ->
        d.closedAt == null && d.priority != GateDeliveryPriority.NORMAL
    }
    val overdueSlaCount = evaluatedLive.count { (_, e) ->
        e.timeliness.status == GateSlaStatus.OVERDUE_WAITING || e.timeliness.status == GateSlaStatus.DELAYED
    }
    val cutOffAlertCount = evaluatedLive.count { (_, e) ->
        e.cutOff.severity == GateCutOffSeverity.OVERDUE || e.cutOff.severity == GateCutOffSeverity.SOON
    }
    val discrepancyAlertCount = evaluatedLive.count { (_, e) -> e.hasDiscrepancy }
    val missingSlotCount = evaluatedLive.count { (_, e) -> e.missingSlot }

    return GateGlobalDashboardSummary(
        loadingsPending = loadingsPending,
        loadingsInProgress = loadingsInProgress,
        loadingsPlanned = loadingsPlanned,
        loadingsCompleted = loadingsCompleted,
        exportToReceive = exportToReceive,
        exportToReport = unreportedExports.size,
        exportReceivedToday = exportReceivedToday,
        exportInStock = exportInStock,
        devanningPercent = devanningPercent,
        devanningCompletedCount = devanningDone,
        devanningTotalCount = devanningTotal,
        adrDeliveries = adrDeliveries,
        remainingAdvisedDispatches = openDispatches.size,
        duplicateBookingAlerts = duplicateBookingAlerts,
        unreportedExportAlerts = unreportedAlerts,
        urgentOpenCount = urgentOpenCount,
        overdueSlaCount = overdueSlaCount,
        cutOffAlertCount = cutOffAlertCount,
        discrepancyAlertCount = discrepancyAlertCount,
        missingSlotCount = missingSlotCount
    )
}

fun slotBoundsForDay(dayOffset: Int, window: GateSlotWindow, nowMillis: Long = System.currentTimeMillis()): Pair<Long, Long> {
    val cal = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_YEAR, dayOffset)
        set(Calendar.HOUR_OF_DAY, window.startHour)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val start = cal.timeInMillis
    cal.set(Calendar.HOUR_OF_DAY, window.endHour)
    val end = cal.timeInMillis
    return start to end
}

fun hourSlotBoundsForDay(dayOffset: Int, hour: Int, nowMillis: Long = System.currentTimeMillis()): Pair<Long, Long> {
    val cal = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_YEAR, dayOffset)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val start = cal.timeInMillis
    cal.set(Calendar.HOUR_OF_DAY, hour + 1)
    val end = cal.timeInMillis
    return start to end
}

fun formatSlotRange(startTime: Long?, endTime: Long?): String {
    if (startTime == null) return ""
    val calStart = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply { timeInMillis = startTime }
    val datePart = String.format(
        Locale.US,
        "%02d.%02d",
        calStart.get(Calendar.DAY_OF_MONTH),
        calStart.get(Calendar.MONTH) + 1
    )
    val startStr = String.format(Locale.US, "%02d:%02d", calStart.get(Calendar.HOUR_OF_DAY), calStart.get(Calendar.MINUTE))
    return if (endTime != null) {
        val calEnd = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply { timeInMillis = endTime }
        val endStr = String.format(Locale.US, "%02d:%02d", calEnd.get(Calendar.HOUR_OF_DAY), calEnd.get(Calendar.MINUTE))
        "$datePart $startStr–$endStr"
    } else {
        "$datePart $startStr"
    }
}

fun computeForecastSlots(
    dayOffset: Int,
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    nowMillis: Long = System.currentTimeMillis()
): List<GateSlotOccupancy> {
    val activeDeliveries = deliveries.filter { it.closedAt == null && it.slotStartTime != null && !it.ramp.isNullOrBlank() }
    val activeDispatches = dispatches.filter { it.completedAt == null && it.slotStartTime != null && !it.ramp.isNullOrBlank() }

    val result = mutableListOf<GateSlotOccupancy>()
    for (window in GATE_SLOT_WINDOWS) {
        val (wStart, wEnd) = slotBoundsForDay(dayOffset, window, nowMillis)
        val matchingDeliveries = activeDeliveries.filter { d ->
            val ds = d.slotStartTime ?: return@filter false
            val de = d.slotEndTime ?: (ds + 7_200_000L)
            ds < wEnd && de > wStart
        }
        val matchingDispatches = activeDispatches.filter { disp ->
            val ds = disp.slotStartTime ?: return@filter false
            val de = disp.slotEndTime ?: (ds + 7_200_000L)
            ds < wEnd && de > wStart
        }
        val windowTotalBookings = matchingDeliveries.size + matchingDispatches.size
        val totalWindowUnits = matchingDeliveries.sumOf { it.plannedUnits } + matchingDispatches.sumOf { it.unitCount }
        val isPeak = windowTotalBookings >= 3 || totalWindowUnits >= 40

        for (ramp in GATE_STANDARD_RAMPS) {
            val delMatch = matchingDeliveries.firstOrNull { it.ramp.equals(ramp, ignoreCase = true) }
            val dispMatch = matchingDispatches.firstOrNull { it.ramp.equals(ramp, ignoreCase = true) }
            val occupiedRef = delMatch?.reference ?: dispMatch?.reference
            val units = delMatch?.plannedUnits ?: dispMatch?.unitCount ?: 0
            result += GateSlotOccupancy(
                ramp = ramp,
                startTime = wStart,
                endTime = wEnd,
                windowLabel = window.label,
                occupiedByRef = occupiedRef,
                isDelivery = delMatch != null,
                plannedUnits = units,
                windowTotalBookings = windowTotalBookings,
                isPeakHour = isPeak
            )
        }
    }
    return result
}

fun findNearestFreeSlot(
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    nowMillis: Long = System.currentTimeMillis()
): GateSlotOccupancy? {
    for (dayOffset in 0..2) {
        val daySlots = computeForecastSlots(dayOffset, deliveries, dispatches, nowMillis)
        val candidate = daySlots.firstOrNull { it.isFree && it.endTime > nowMillis + 15 * MILLIS_PER_MINUTE }
        if (candidate != null) return candidate
    }
    return null
}

fun isExportMissingReport(delivery: GateDelivery): Boolean {
    if (delivery.kind != GateDeliveryKind.EXPORT || delivery.isDemoOrTest()) return false
    val isFormingDone = delivery.closedAt != null || (delivery.plannedUnits > 0 && delivery.actualUnits >= delivery.plannedUnits)
    return isFormingDone && delivery.reportSentAt == null
}

fun computeDeliveryTimeliness(
    delivery: GateDelivery,
    nowMillis: Long = System.currentTimeMillis()
): GateDeliveryTimeliness {
    if (delivery.isDemoOrTest()) {
        return GateDeliveryTimeliness(
            status = GateSlaStatus.NO_SCHEDULE,
            delayMinutes = 0L,
            label = "TEST / DEMO"
        )
    }
    val planned = delivery.plannedAt ?: return GateDeliveryTimeliness(
        status = GateSlaStatus.NO_SCHEDULE,
        delayMinutes = 0L,
        label = "Brak terminu SLA"
    )
    val arrived = delivery.arrivedAt
    if (arrived != null) {
        val diffMin = (arrived - planned) / MILLIS_PER_MINUTE
        return if (diffMin > SLA_GRACE_MINUTES) {
            GateDeliveryTimeliness(
                status = GateSlaStatus.DELAYED,
                delayMinutes = diffMin,
                label = "OPÓŹNIONA (+${formatDelayDuration(diffMin)})"
            )
        } else {
            GateDeliveryTimeliness(
                status = GateSlaStatus.ON_TIME,
                delayMinutes = diffMin,
                label = "NA CZAS"
            )
        }
    }
    val waitDiffMin = (nowMillis - planned) / MILLIS_PER_MINUTE
    return if (delivery.closedAt == null && waitDiffMin > SLA_GRACE_MINUTES) {
        GateDeliveryTimeliness(
            status = GateSlaStatus.OVERDUE_WAITING,
            delayMinutes = waitDiffMin,
            label = "PO TERMINIE (+${formatDelayDuration(waitDiffMin)})"
        )
    } else {
        GateDeliveryTimeliness(
            status = GateSlaStatus.ON_TIME,
            delayMinutes = waitDiffMin,
            label = "PLANOWO"
        )
    }
}

fun computeStagingAge(
    unit: GateUnit,
    nowMillis: Long = System.currentTimeMillis()
): GateStagingAgeInfo {
    if (unit.state != GateUnitState.IN_STAGING) {
        return GateStagingAgeInfo(
            daysInStaging = 0,
            sameCalendarWeek = true,
            severity = GateStagingAgeSeverity.NORMAL,
            label = ""
        )
    }
    val elapsedMs = (nowMillis - unit.createdAt).coerceAtLeast(0L)
    val days = (elapsedMs / MILLIS_PER_DAY).toInt()
    val calCreated = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
        firstDayOfWeek = Calendar.MONDAY
        minimalDaysInFirstWeek = 4
        timeInMillis = unit.createdAt
    }
    val calNow = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
        firstDayOfWeek = Calendar.MONDAY
        minimalDaysInFirstWeek = 4
        timeInMillis = nowMillis
    }
    val sameWeek = calCreated.get(Calendar.WEEK_OF_YEAR) == calNow.get(Calendar.WEEK_OF_YEAR) &&
        calCreated.get(Calendar.YEAR) == calNow.get(Calendar.YEAR)

    return when {
        !sameWeek || days >= 5 -> GateStagingAgeInfo(
            daysInStaging = days,
            sameCalendarWeek = sameWeek,
            severity = GateStagingAgeSeverity.OVERDUE,
            label = if (!sameWeek) "ALERT: z poprz. tyg. (${days}d)" else "ALERT: ${days}d w strefie"
        )
        days >= 3 -> GateStagingAgeInfo(
            daysInStaging = days,
            sameCalendarWeek = sameWeek,
            severity = GateStagingAgeSeverity.WARNING,
            label = "UWAGA: ${days}d w strefie"
        )
        else -> GateStagingAgeInfo(
            daysInStaging = days,
            sameCalendarWeek = sameWeek,
            severity = GateStagingAgeSeverity.NORMAL,
            label = "${days}d • ten tydzień"
        )
    }
}

data class GateDeliveryWeightSummary(
    val totalUnitsCount: Int,
    val weighedUnitsCount: Int,
    val unitsGrossWeightSumKg: Double,
    val declaredGrossWeightKg: Double?,
    val weightDifferenceKg: Double?
) {
    val effectiveTotalWeightKg: Double?
        get() = if (weighedUnitsCount > 0) unitsGrossWeightSumKg else declaredGrossWeightKg
}

data class GateAssignedShipmentSummary(
    val delivery: GateDelivery,
    val dispatch: GateDispatch?,
    val totalUnits: Int,
    val stagingUnitsCount: Int,
    val assignedUnitsCount: Int,
    val loadedUnitsCount: Int,
    val blockedUnitsCount: Int,
    val cumulativeWeightKg: Double?,
    val sameWeekDue: Boolean,
    val weekAlertSeverity: GateStagingAgeSeverity
)

enum class GateDispatchScanVerdict {
    LOADED_OK,
    DUPLICATE_LOADED,
    WRONG_DISPATCH,
    UNASSIGNED_IN_STAGING,
    BLOCKED,
    UNKNOWN_CODE
}

data class GateDispatchScanOutcome(
    val verdict: GateDispatchScanVerdict,
    val scannedCode: String,
    val dispatchId: String,
    val message: String,
    val unit: GateUnit? = null,
    val conflictingDispatchRef: String? = null,
    val conflictingVehicle: String? = null,
    val loadedCount: Int = 0,
    val totalCount: Int = 0,
    val loadedWeightKg: Double = 0.0,
    val totalWeightKg: Double = 0.0
) {
    val isSuccess: Boolean get() = verdict == GateDispatchScanVerdict.LOADED_OK
}

fun formatGateWeightKg(value: Double): String =
    com.example.util.WarehouseFormatters.formatCleanWeightNumber(value)

fun computeDeliveryCumulativeWeight(
    delivery: GateDelivery,
    unitsForDelivery: List<GateUnit>
): GateDeliveryWeightSummary {
    val matching = unitsForDelivery.filter { it.deliveryId == delivery.id }
    val weights = matching.mapNotNull { it.grossWeightKg }
    val sumKg = weights.sum()
    val diff = if (weights.isNotEmpty() && delivery.grossWeightKg != null) {
        sumKg - delivery.grossWeightKg
    } else {
        null
    }
    return GateDeliveryWeightSummary(
        totalUnitsCount = matching.size,
        weighedUnitsCount = weights.size,
        unitsGrossWeightSumKg = sumKg,
        declaredGrossWeightKg = delivery.grossWeightKg,
        weightDifferenceKg = diff
    )
}

fun computeAssignedShipmentsDatabase(
    deliveries: List<GateDelivery>,
    allUnits: List<GateUnit>,
    dispatches: List<GateDispatch>,
    nowMillis: Long = System.currentTimeMillis()
): List<GateAssignedShipmentSummary> {
    val unitsByDelivery = allUnits.groupBy { it.deliveryId }
    val dispatchById = dispatches.associateBy { it.id }
    val rows = mutableListOf<GateAssignedShipmentSummary>()

    deliveries.forEach { delivery ->
        val delUnits = unitsByDelivery[delivery.id].orEmpty()
        val stagingUnits = delUnits.filter { it.state == GateUnitState.IN_STAGING }
        val blockedCount = delUnits.count { it.state == GateUnitState.BLOCKED }
        val linkedDispatchIds = delUnits.mapNotNull { it.dispatchId }.distinct()
        val weightSummary = computeDeliveryCumulativeWeight(delivery, delUnits)
        val ages = stagingUnits.map { computeStagingAge(it, nowMillis) }
        val deliveryOwnSameWeek = run {
            val calCreated = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
                firstDayOfWeek = Calendar.MONDAY
                minimalDaysInFirstWeek = 4
                timeInMillis = delivery.createdAt
            }
            val calNow = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
                firstDayOfWeek = Calendar.MONDAY
                minimalDaysInFirstWeek = 4
                timeInMillis = nowMillis
            }
            calCreated.get(Calendar.WEEK_OF_YEAR) == calNow.get(Calendar.WEEK_OF_YEAR) &&
                calCreated.get(Calendar.YEAR) == calNow.get(Calendar.YEAR)
        }
        val worstSeverity = ages.maxByOrNull { it.severity.ordinal }?.severity
            ?: if (!deliveryOwnSameWeek && (stagingUnits.isNotEmpty() || delivery.closedAt == null)) {
                GateStagingAgeSeverity.OVERDUE
            } else {
                GateStagingAgeSeverity.NORMAL
            }
        val allSameWeek = ages.all { it.sameCalendarWeek } && deliveryOwnSameWeek

        if (linkedDispatchIds.isEmpty()) {
            if (delivery.kind == GateDeliveryKind.EXPORT || delUnits.isNotEmpty()) {
                rows += GateAssignedShipmentSummary(
                    delivery = delivery,
                    dispatch = null,
                    totalUnits = delUnits.size.coerceAtLeast(delivery.actualUnits),
                    stagingUnitsCount = stagingUnits.size,
                    assignedUnitsCount = 0,
                    loadedUnitsCount = 0,
                    blockedUnitsCount = blockedCount,
                    cumulativeWeightKg = weightSummary.effectiveTotalWeightKg,
                    sameWeekDue = allSameWeek,
                    weekAlertSeverity = worstSeverity
                )
            }
        } else {
            linkedDispatchIds.forEach { dispId ->
                val disp = dispatchById[dispId]
                val dispUnits = delUnits.filter { it.dispatchId == dispId }
                val assignedCnt = dispUnits.count { it.state == GateUnitState.ASSIGNED_TO_LOAD }
                val loadedCnt = dispUnits.count { it.state == GateUnitState.LOADED }
                val dispWeighed = dispUnits.mapNotNull { it.grossWeightKg }
                val dispWeight = if (dispWeighed.isNotEmpty()) dispWeighed.sum() else weightSummary.effectiveTotalWeightKg
                rows += GateAssignedShipmentSummary(
                    delivery = delivery,
                    dispatch = disp,
                    totalUnits = delUnits.size.coerceAtLeast(delivery.actualUnits),
                    stagingUnitsCount = stagingUnits.size,
                    assignedUnitsCount = assignedCnt,
                    loadedUnitsCount = loadedCnt,
                    blockedUnitsCount = blockedCount,
                    cumulativeWeightKg = dispWeight,
                    sameWeekDue = allSameWeek,
                    weekAlertSeverity = worstSeverity
                )
            }
            if (stagingUnits.isNotEmpty() && delivery.kind == GateDeliveryKind.EXPORT) {
                rows += GateAssignedShipmentSummary(
                    delivery = delivery,
                    dispatch = null,
                    totalUnits = delUnits.size,
                    stagingUnitsCount = stagingUnits.size,
                    assignedUnitsCount = 0,
                    loadedUnitsCount = 0,
                    blockedUnitsCount = blockedCount,
                    cumulativeWeightKg = stagingUnits.mapNotNull { it.grossWeightKg }.takeIf { it.isNotEmpty() }?.sum()
                        ?: weightSummary.effectiveTotalWeightKg,
                    sameWeekDue = allSameWeek,
                    weekAlertSeverity = worstSeverity
                )
            }
        }
    }

    return rows.sortedWith(
        compareBy<GateAssignedShipmentSummary>(
            { it.dispatch?.completedAt != null },
            { -it.weekAlertSeverity.ordinal },
            { it.dispatch != null },
            { -it.delivery.createdAt }
        )
    )
}

private fun formatDelayDuration(minutes: Long): String {
    val absMin = abs(minutes)
    val hours = absMin / 60
    val remMin = absMin % 60
    return when {
        hours >= 24 -> "${hours / 24}d ${hours % 24}h"
        hours > 0 -> "${hours}h ${remMin}m"
        else -> "${remMin} min"
    }
}

data class GateDeletedDeliverySummary(
    val delivery: GateDelivery,
    val deletedUnitsCount: Int,
    val deletedPhotos: List<GatePhoto>,
    val updatedDispatchesCount: Int
)

data class GateDeletedDispatchSummary(
    val dispatch: GateDispatch,
    val restoredUnitsCount: Int,
    val removedReopenEventsCount: Int
)

data class GateWipeSummary(
    val deliveriesCount: Int,
    val unitsCount: Int,
    val dispatchesCount: Int,
    val photosCount: Int,
    val transportsCount: Int,
    val auditCount: Int,
    val reopenCount: Int,
    val photoPaths: List<String>,
    val storagePaths: List<String>
) {
    val totalRecords: Int
        get() = deliveriesCount + unitsCount + dispatchesCount + photosCount + transportsCount + auditCount + reopenCount
}

fun deliveryWorkSegment(delivery: GateDelivery): GateWorkSegment = when {
    delivery.closedAt != null -> GateWorkSegment.ARCHIVE
    delivery.arrivedAt != null -> GateWorkSegment.RECEIVED
    else -> GateWorkSegment.PENDING
}

fun transportWorkSegment(visit: GateTransportVisit): GateWorkSegment = when (visit.status) {
    GateTransportStatus.CHECKED_OUT -> GateWorkSegment.ARCHIVE
    GateTransportStatus.AT_RAMP -> GateWorkSegment.RECEIVED
    GateTransportStatus.CHECKED_IN,
    GateTransportStatus.BLOCKED -> GateWorkSegment.PENDING
}

fun dispatchWorkSegment(dispatch: GateDispatch): GateWorkSegment = when {
    dispatch.completedAt != null -> GateWorkSegment.ARCHIVE
    dispatch.loadedCount > 0 -> GateWorkSegment.RECEIVED
    else -> GateWorkSegment.PENDING
}

fun extractRampFromTransportNotes(notes: String): String? =
    notes.split("•")
        .map { it.trim() }
        .firstOrNull { it.startsWith("Rampa:", ignoreCase = true) }
        ?.substringAfter(":")
        ?.trim()
        ?.takeIf { it.isNotBlank() }

fun findSuggestedDeliveryForTransport(
    referenceNumber: String,
    carrierOrSupplier: String,
    deliveries: List<GateDelivery>
): GateDelivery? {
    val openDeliveries = deliveries.filter { it.closedAt == null }
    if (openDeliveries.isEmpty()) return null
    val qRef = referenceNumber.trim()
    val qCarrier = carrierOrSupplier.trim()
    if (qRef.isBlank() && qCarrier.isBlank()) return null

    var best: GateDelivery? = null
    var bestScore = 0
    for (d in openDeliveries) {
        var score = 0
        if (qRef.isNotBlank()) {
            if (d.reference.equals(qRef, ignoreCase = true) ||
                d.bookingRef.equals(qRef, ignoreCase = true) ||
                d.fileHbl.equals(qRef, ignoreCase = true)
            ) {
                score += 100
            } else if (d.reference.contains(qRef, ignoreCase = true) ||
                (d.bookingRef.isNotBlank() && d.bookingRef.contains(qRef, ignoreCase = true)) ||
                (d.fileHbl.isNotBlank() && d.fileHbl.contains(qRef, ignoreCase = true))
            ) {
                score += 55
            }
        }
        if (qCarrier.isNotBlank()) {
            if (d.supplier.equals(qCarrier, ignoreCase = true) || d.principal.equals(qCarrier, ignoreCase = true)) {
                score += 30
            } else if (d.supplier.contains(qCarrier, ignoreCase = true) || d.principal.contains(qCarrier, ignoreCase = true)) {
                score += 15
            }
        }
        if (d.arrivedAt == null && score > 0) score += 10
        if (score > bestScore) {
            bestScore = score
            best = d
        }
    }
    return best?.takeIf { bestScore >= 30 }
}

fun findSuggestedDispatchForTransport(
    licensePlate: String,
    referenceNumber: String,
    carrier: String,
    dispatches: List<GateDispatch>
): GateDispatch? {
    val openDispatches = dispatches.filter { it.completedAt == null }
    if (openDispatches.isEmpty()) return null
    val normPlate = normalizeGateLicensePlate(licensePlate)
    val qRef = referenceNumber.trim()
    val qCarrier = carrier.trim()
    if (normPlate.isBlank() && qRef.isBlank() && qCarrier.isBlank()) return null

    var best: GateDispatch? = null
    var bestScore = 0
    for (disp in openDispatches) {
        var score = 0
        if (normPlate.length >= 4 && normalizeGateLicensePlate(disp.vehicle) == normPlate) {
            score += 110
        }
        if (qRef.isNotBlank()) {
            if (disp.reference.equals(qRef, ignoreCase = true)) score += 90
            else if (disp.reference.contains(qRef, ignoreCase = true)) score += 45
        }
        if (qCarrier.isNotBlank() && disp.carrier.equals(qCarrier, ignoreCase = true)) {
            score += 20
        }
        if (score > bestScore) {
            bestScore = score
            best = disp
        }
    }
    return best?.takeIf { bestScore >= 45 }
}

data class GateTransportPrefill(
    val licensePlate: String = "",
    val carrier: String = "",
    val referenceNumber: String = "",
    val deliveryId: String? = null,
    val dispatchId: String? = null,
    val notes: String = "",
    val requestKey: Long = System.currentTimeMillis()
)

data class GateDispatchPrefill(
    val reference: String = "",
    val vehicle: String = "",
    val carrier: String = "",
    val codesText: String = "",
    val ramp: String? = null,
    val requestKey: Long = System.currentTimeMillis()
)

/**
 * Cohesive 3-way operational bundle merging Awizacja (GateDelivery),
 * Transport (GateTransportVisit), and Wydanie (GateDispatch) via explicit IDs,
 * shared pallet assignments, or strong reference / plate matching.
 */
data class GateLogisticsPackage(
    val deliveries: List<GateDelivery>,
    val primaryDelivery: GateDelivery?,
    val transport: GateTransportVisit?,
    val dispatch: GateDispatch?,
    val linkedDispatches: List<GateDispatch>,
    val units: List<GateUnit>,
    val effectiveRamp: String?,
    val effectivePlate: String?,
    val effectiveCarrier: String?,
    val effectiveReference: String?,
    val totalWeightKg: Double?,
    val isDeliverySuggestedOnly: Boolean = false,
    val isDispatchSuggestedOnly: Boolean = false
) {
    val linkedNodesCount: Int
        get() = (if (primaryDelivery != null) 1 else 0) +
            (if (transport != null) 1 else 0) +
            (if (dispatch != null) 1 else 0)

    val isFullyConnected: Boolean
        get() = primaryDelivery != null && transport != null && dispatch != null &&
            !isDeliverySuggestedOnly && !isDispatchSuggestedOnly
}

private fun deliveryMatchesTransportRef(delivery: GateDelivery, ref: String): Boolean {
    val cleanRef = ref.trim()
    if (cleanRef.isBlank()) return false
    return delivery.reference.equals(cleanRef, ignoreCase = true) ||
        (delivery.bookingRef.isNotBlank() && delivery.bookingRef.equals(cleanRef, ignoreCase = true)) ||
        (delivery.fileHbl.isNotBlank() && delivery.fileHbl.equals(cleanRef, ignoreCase = true))
}

private fun selectPreferredTransport(candidates: List<GateTransportVisit>): GateTransportVisit? {
    if (candidates.isEmpty()) return null
    return candidates.sortedWith(
        compareBy<GateTransportVisit>(
            { it.status == GateTransportStatus.CHECKED_OUT },
            { it.status != GateTransportStatus.AT_RAMP },
            { -it.checkInTime }
        )
    ).firstOrNull()
}

private fun selectPreferredDispatch(candidates: List<GateDispatch>): GateDispatch? {
    if (candidates.isEmpty()) return null
    return candidates.sortedWith(
        compareBy<GateDispatch>(
            { it.completedAt != null },
            { -it.createdAt }
        )
    ).firstOrNull()
}

fun resolvePackageForDelivery(
    delivery: GateDelivery,
    deliveries: List<GateDelivery>,
    allUnits: List<GateUnit>,
    dispatches: List<GateDispatch>,
    transports: List<GateTransportVisit>
): GateLogisticsPackage {
    val delUnits = allUnits.filter { it.deliveryId == delivery.id }
    val unitDispatchIds = delUnits.mapNotNull { it.dispatchId }.toSet()
    val dispatchesById = dispatches.associateBy { it.id }

    // Direct, unit-dispatch, or unlinked-ref transport matches
    val transportCandidates = transports.filter { t ->
        t.deliveryId == delivery.id ||
            (t.dispatchId != null && t.dispatchId in unitDispatchIds) ||
            (t.deliveryId.isNullOrBlank() && deliveryMatchesTransportRef(delivery, t.referenceNumber))
    }
    val preferredTransport = selectPreferredTransport(transportCandidates)
    val transportDeliverySuggestionOnly = preferredTransport != null &&
        preferredTransport.deliveryId != delivery.id &&
        (preferredTransport.dispatchId == null || preferredTransport.dispatchId !in unitDispatchIds)

    val linkedDispatchIds = buildList {
        addAll(unitDispatchIds)
        preferredTransport?.dispatchId?.let { add(it) }
    }.distinct()

    val linkedDispatches = linkedDispatchIds.mapNotNull { dispatchesById[it] }
        .ifEmpty {
            // Also check plate-based match if delivery's transport already has a dispatch plate
            preferredTransport?.let { tr ->
                findSuggestedDispatchForTransport(tr.licensePlate, tr.referenceNumber, tr.carrier, dispatches)
            }?.let { listOf(it) }.orEmpty()
        }
        .sortedWith(compareBy<GateDispatch>({ it.completedAt != null }, { -it.createdAt }))

    val primaryDispatch = selectPreferredDispatch(linkedDispatches)
    val allRelatedDeliveries = buildList {
        add(delivery)
        primaryDispatch?.let { disp ->
            val siblingDeliveryIds = allUnits.filter { it.dispatchId == disp.id }.map { it.deliveryId }.toSet()
            deliveries.filter { it.id in siblingDeliveryIds && it.id != delivery.id }.forEach(::add)
        }
    }

    val effectiveRamp = delivery.ramp?.takeIf { it.isNotBlank() }
        ?: preferredTransport?.let { extractRampFromTransportNotes(it.notes) }
        ?: primaryDispatch?.ramp?.takeIf { it.isNotBlank() }

    val effectivePlate = preferredTransport?.licensePlate?.takeIf { it.isNotBlank() }
        ?: primaryDispatch?.vehicle?.takeIf { it.isNotBlank() }

    val effectiveCarrier = preferredTransport?.carrier?.takeIf { it.isNotBlank() }
        ?: primaryDispatch?.carrier?.takeIf { it.isNotBlank() }
        ?: delivery.supplier.ifBlank { delivery.principal }.takeIf { it.isNotBlank() }

    val weightSummary = computeDeliveryCumulativeWeight(delivery, delUnits)

    return GateLogisticsPackage(
        deliveries = allRelatedDeliveries,
        primaryDelivery = delivery,
        transport = preferredTransport,
        dispatch = primaryDispatch,
        linkedDispatches = linkedDispatches,
        units = delUnits,
        effectiveRamp = effectiveRamp,
        effectivePlate = effectivePlate,
        effectiveCarrier = effectiveCarrier,
        effectiveReference = delivery.reference,
        totalWeightKg = weightSummary.effectiveTotalWeightKg,
        isDeliverySuggestedOnly = transportDeliverySuggestionOnly,
        isDispatchSuggestedOnly = false
    )
}

fun resolvePackageForDispatch(
    dispatch: GateDispatch,
    deliveries: List<GateDelivery>,
    allUnits: List<GateUnit>,
    dispatches: List<GateDispatch>,
    transports: List<GateTransportVisit>
): GateLogisticsPackage {
    val dispUnits = allUnits.filter { it.dispatchId == dispatch.id }
    val deliveriesById = deliveries.associateBy { it.id }
    val unitDeliveryIds = dispUnits.mapNotNull { deliveriesById[it.deliveryId] }.distinctBy { it.id }.map { it.id }.toSet()
    val normDispPlate = normalizeGateLicensePlate(dispatch.vehicle)

    val transportCandidates = transports.filter { t ->
        t.dispatchId == dispatch.id ||
            (t.dispatchId.isNullOrBlank() && normDispPlate.length >= 4 && normalizeGateLicensePlate(t.licensePlate) == normDispPlate) ||
            (t.dispatchId.isNullOrBlank() && t.referenceNumber.isNotBlank() && t.referenceNumber.equals(dispatch.reference, ignoreCase = true)) ||
            (t.dispatchId.isNullOrBlank() && t.deliveryId != null && t.deliveryId in unitDeliveryIds)
    }
    val preferredTransport = selectPreferredTransport(transportCandidates)
        ?: transports.filter { t ->
            normDispPlate.length >= 4 && normalizeGateLicensePlate(t.licensePlate) == normDispPlate
        }.let(::selectPreferredTransport)

    val linkedDeliveries = buildList {
        unitDeliveryIds.mapNotNull { deliveriesById[it] }.forEach(::add)
        preferredTransport?.deliveryId?.let { tid ->
            deliveriesById[tid]?.takeIf { d -> none { it.id == d.id } }?.let(::add)
        }
    }.sortedWith(compareBy<GateDelivery>({ it.closedAt != null }, { -it.createdAt }))

    val primaryDelivery = linkedDeliveries.firstOrNull()
    val effectiveRamp = dispatch.ramp?.takeIf { it.isNotBlank() }
        ?: preferredTransport?.let { extractRampFromTransportNotes(it.notes) }
        ?: primaryDelivery?.ramp?.takeIf { it.isNotBlank() }

    val effectivePlate = preferredTransport?.licensePlate?.takeIf { it.isNotBlank() }
        ?: dispatch.vehicle.takeIf { it.isNotBlank() }

    val effectiveCarrier = dispatch.carrier.takeIf { it.isNotBlank() }
        ?: preferredTransport?.carrier?.takeIf { it.isNotBlank() }
        ?: primaryDelivery?.supplier?.ifBlank { primaryDelivery.principal }?.takeIf { it.isNotBlank() }

    val weighedSum = dispUnits.mapNotNull { it.grossWeightKg }.takeIf { it.isNotEmpty() }?.sum()
        ?: primaryDelivery?.grossWeightKg

    return GateLogisticsPackage(
        deliveries = linkedDeliveries,
        primaryDelivery = primaryDelivery,
        transport = preferredTransport,
        dispatch = dispatch,
        linkedDispatches = listOf(dispatch),
        units = dispUnits,
        effectiveRamp = effectiveRamp,
        effectivePlate = effectivePlate,
        effectiveCarrier = effectiveCarrier,
        effectiveReference = dispatch.reference,
        totalWeightKg = weighedSum,
        isDeliverySuggestedOnly = false,
        isDispatchSuggestedOnly = preferredTransport != null && preferredTransport.dispatchId != dispatch.id
    )
}

fun resolvePackageForTransport(
    visit: GateTransportVisit,
    deliveries: List<GateDelivery>,
    allUnits: List<GateUnit>,
    dispatches: List<GateDispatch>,
    transports: List<GateTransportVisit> = listOf(visit)
): GateLogisticsPackage {
    val deliveriesById = deliveries.associateBy { it.id }
    val dispatchesById = dispatches.associateBy { it.id }

    var delivery = visit.deliveryId?.let { deliveriesById[it] }
    var dispatch = visit.dispatchId?.let { dispatchesById[it] }
    var deliverySuggested = false
    var dispatchSuggested = false

    // Transitive unit traversal when one side of the link already exists
    if (delivery == null && dispatch != null) {
        val unitDeliveryIds = allUnits.filter { it.dispatchId == dispatch.id }.map { it.deliveryId }.distinct()
        delivery = unitDeliveryIds.mapNotNull { deliveriesById[it] }
            .sortedWith(compareBy<GateDelivery>({ it.closedAt != null }, { -it.createdAt }))
            .firstOrNull()
    }
    if (dispatch == null && delivery != null) {
        val unitDispatchIds = allUnits.filter { it.deliveryId == delivery.id }.mapNotNull { it.dispatchId }.distinct()
        dispatch = selectPreferredDispatch(unitDispatchIds.mapNotNull { dispatchesById[it] })
    }

    // Fallback suggestion matching (when not yet linked via FK or shared units)
    if (delivery == null && visit.status != GateTransportStatus.CHECKED_OUT) {
        val suggested = findSuggestedDeliveryForTransport(visit.referenceNumber, visit.carrier, deliveries)
        if (suggested != null) {
            delivery = suggested
            deliverySuggested = true
        }
    }
    if (dispatch == null && visit.status != GateTransportStatus.CHECKED_OUT) {
        val suggested = findSuggestedDispatchForTransport(visit.licensePlate, visit.referenceNumber, visit.carrier, dispatches)
        if (suggested != null) {
            dispatch = suggested
            dispatchSuggested = true
        }
    }

    val relatedDeliveries = buildList {
        delivery?.let(::add)
        dispatch?.let { disp ->
            allUnits.filter { it.dispatchId == disp.id }
                .mapNotNull { deliveriesById[it.deliveryId] }
                .distinctBy { it.id }
                .filter { d -> none { it.id == d.id } }
                .forEach(::add)
        }
    }

    val relatedUnits = when {
        dispatch != null -> allUnits.filter { it.dispatchId == dispatch.id }
        delivery != null -> allUnits.filter { it.deliveryId == delivery.id }
        else -> emptyList()
    }

    val effectiveRamp = extractRampFromTransportNotes(visit.notes)
        ?: delivery?.ramp?.takeIf { it.isNotBlank() }
        ?: dispatch?.ramp?.takeIf { it.isNotBlank() }

    val effectiveCarrier = visit.carrier.takeIf { it.isNotBlank() }
        ?: dispatch?.carrier?.takeIf { it.isNotBlank() }
        ?: delivery?.supplier?.ifBlank { delivery.principal }?.takeIf { it.isNotBlank() }

    val weightKg = relatedUnits.mapNotNull { it.grossWeightKg }.takeIf { it.isNotEmpty() }?.sum()
        ?: delivery?.grossWeightKg

    return GateLogisticsPackage(
        deliveries = relatedDeliveries,
        primaryDelivery = delivery,
        transport = visit,
        dispatch = dispatch,
        linkedDispatches = listOfNotNull(dispatch),
        units = relatedUnits,
        effectiveRamp = effectiveRamp,
        effectivePlate = visit.licensePlate.takeIf { it.isNotBlank() },
        effectiveCarrier = effectiveCarrier,
        effectiveReference = visit.referenceNumber.ifBlank { delivery?.reference ?: dispatch?.reference },
        totalWeightKg = weightKg,
        isDeliverySuggestedOnly = deliverySuggested,
        isDispatchSuggestedOnly = dispatchSuggested
    )
}

/**
 * Pre-indexed O(N) lookup cache for Gate logistics package resolution so LazyColumn
 * items never perform repeated full-list scans during scrolling.
 */
class GatePackageIndex(
    val deliveries: List<GateDelivery>,
    val allUnits: List<GateUnit>,
    val dispatches: List<GateDispatch>,
    val transports: List<GateTransportVisit>
) {
    private val deliveriesById: Map<String, GateDelivery> = deliveries.associateBy { it.id }
    private val dispatchesById: Map<String, GateDispatch> = dispatches.associateBy { it.id }
    private val unitsByDeliveryId: Map<String, List<GateUnit>> = allUnits.groupBy { it.deliveryId }
    private val unitsByDispatchId: Map<String, List<GateUnit>> =
        allUnits.mapNotNull { u -> u.dispatchId?.takeIf(String::isNotBlank)?.let { it to u } }
            .groupBy({ it.first }, { it.second })
    private val transportsByDeliveryId: Map<String, List<GateTransportVisit>> =
        transports.mapNotNull { t -> t.deliveryId?.takeIf(String::isNotBlank)?.let { it to t } }
            .groupBy({ it.first }, { it.second })
    private val transportsByDispatchId: Map<String, List<GateTransportVisit>> =
        transports.mapNotNull { t -> t.dispatchId?.takeIf(String::isNotBlank)?.let { it to t } }
            .groupBy({ it.first }, { it.second })
    private val transportsByNormPlate: Map<String, List<GateTransportVisit>> =
        transports.mapNotNull { t ->
            val p = normalizeGateLicensePlate(t.licensePlate)
            if (p.length >= 4) p to t else null
        }.groupBy({ it.first }, { it.second })
    private val unlinkedTransportsByRef: Map<String, List<GateTransportVisit>> =
        transports.filter { it.deliveryId.isNullOrBlank() && it.referenceNumber.isNotBlank() }
            .groupBy { it.referenceNumber.trim().uppercase(Locale.ROOT) }
    private val unlinkedDispatchTransportsByRef: Map<String, List<GateTransportVisit>> =
        transports.filter { it.dispatchId.isNullOrBlank() && it.referenceNumber.isNotBlank() }
            .groupBy { it.referenceNumber.trim().uppercase(Locale.ROOT) }
    private val unlinkedDispatchTransportsByDeliveryId: Map<String, List<GateTransportVisit>> =
        transports.mapNotNull { t ->
            if (!t.dispatchId.isNullOrBlank()) null
            else t.deliveryId?.takeIf(String::isNotBlank)?.let { it to t }
        }.groupBy({ it.first }, { it.second })

    private val deliveryPackageCache = HashMap<String, GateLogisticsPackage>(deliveries.size)
    private val dispatchPackageCache = HashMap<String, GateLogisticsPackage>(dispatches.size)
    private val transportPackageCache = HashMap<String, GateLogisticsPackage>(transports.size)

    fun packageForDelivery(delivery: GateDelivery): GateLogisticsPackage =
        deliveryPackageCache.getOrPut(delivery.id) {
            val delUnits = unitsByDeliveryId[delivery.id].orEmpty()
            val unitDispatchIds = delUnits.mapNotNull { it.dispatchId }.toSet()

            val transportCandidates = LinkedHashSet<GateTransportVisit>()
            transportsByDeliveryId[delivery.id]?.let(transportCandidates::addAll)
            for (dId in unitDispatchIds) {
                transportsByDispatchId[dId]?.let(transportCandidates::addAll)
            }
            for (ref in listOf(delivery.reference, delivery.bookingRef, delivery.fileHbl)) {
                val key = ref.trim().uppercase(Locale.ROOT)
                if (key.isNotEmpty()) {
                    unlinkedTransportsByRef[key]?.let(transportCandidates::addAll)
                }
            }
            val preferredTransport = selectPreferredTransport(transportCandidates.toList())
            val transportDeliverySuggestionOnly = preferredTransport != null &&
                preferredTransport.deliveryId != delivery.id &&
                (preferredTransport.dispatchId == null || preferredTransport.dispatchId !in unitDispatchIds)

            val linkedDispatchIds = LinkedHashSet<String>()
            linkedDispatchIds.addAll(unitDispatchIds)
            preferredTransport?.dispatchId?.let(linkedDispatchIds::add)

            val linkedDispatches = linkedDispatchIds.mapNotNull { dispatchesById[it] }
                .ifEmpty {
                    preferredTransport?.let { tr ->
                        findSuggestedDispatchForTransport(tr.licensePlate, tr.referenceNumber, tr.carrier, dispatches)
                    }?.let { listOf(it) }.orEmpty()
                }
                .sortedWith(compareBy<GateDispatch>({ it.completedAt != null }, { -it.createdAt }))

            val primaryDispatch = selectPreferredDispatch(linkedDispatches)
            val allRelatedDeliveries = buildList {
                add(delivery)
                primaryDispatch?.let { disp ->
                    val seen = hashSetOf(delivery.id)
                    unitsByDispatchId[disp.id].orEmpty().forEach { u ->
                        if (seen.add(u.deliveryId)) {
                            deliveriesById[u.deliveryId]?.let(::add)
                        }
                    }
                }
            }

            val effectiveRamp = delivery.ramp?.takeIf { it.isNotBlank() }
                ?: preferredTransport?.let { extractRampFromTransportNotes(it.notes) }
                ?: primaryDispatch?.ramp?.takeIf { it.isNotBlank() }

            val effectivePlate = preferredTransport?.licensePlate?.takeIf { it.isNotBlank() }
                ?: primaryDispatch?.vehicle?.takeIf { it.isNotBlank() }

            val effectiveCarrier = preferredTransport?.carrier?.takeIf { it.isNotBlank() }
                ?: primaryDispatch?.carrier?.takeIf { it.isNotBlank() }
                ?: delivery.supplier.ifBlank { delivery.principal }.takeIf { it.isNotBlank() }

            val weightSummary = computeDeliveryCumulativeWeight(delivery, delUnits)

            GateLogisticsPackage(
                deliveries = allRelatedDeliveries,
                primaryDelivery = delivery,
                transport = preferredTransport,
                dispatch = primaryDispatch,
                linkedDispatches = linkedDispatches,
                units = delUnits,
                effectiveRamp = effectiveRamp,
                effectivePlate = effectivePlate,
                effectiveCarrier = effectiveCarrier,
                effectiveReference = delivery.reference,
                totalWeightKg = weightSummary.effectiveTotalWeightKg,
                isDeliverySuggestedOnly = transportDeliverySuggestionOnly,
                isDispatchSuggestedOnly = false
            )
        }

    fun packageForDispatch(dispatch: GateDispatch): GateLogisticsPackage =
        dispatchPackageCache.getOrPut(dispatch.id) {
            val dispUnits = unitsByDispatchId[dispatch.id].orEmpty()
            val unitDeliveryIds = LinkedHashSet<String>()
            for (u in dispUnits) {
                if (deliveriesById.containsKey(u.deliveryId)) {
                    unitDeliveryIds.add(u.deliveryId)
                }
            }
            val normDispPlate = normalizeGateLicensePlate(dispatch.vehicle)
            val normRef = dispatch.reference.trim().uppercase(Locale.ROOT)

            val transportCandidates = LinkedHashSet<GateTransportVisit>()
            transportsByDispatchId[dispatch.id]?.let(transportCandidates::addAll)
            if (normDispPlate.length >= 4) {
                transportsByNormPlate[normDispPlate]?.forEach { t ->
                    if (t.dispatchId.isNullOrBlank()) transportCandidates.add(t)
                }
            }
            if (normRef.isNotEmpty()) {
                unlinkedDispatchTransportsByRef[normRef]?.let(transportCandidates::addAll)
            }
            for (delId in unitDeliveryIds) {
                unlinkedDispatchTransportsByDeliveryId[delId]?.let(transportCandidates::addAll)
            }

            val preferredTransport = selectPreferredTransport(transportCandidates.toList())
                ?: if (normDispPlate.length >= 4) {
                    transportsByNormPlate[normDispPlate]?.let(::selectPreferredTransport)
                } else null

            val linkedDeliveries = buildList {
                unitDeliveryIds.mapNotNull { deliveriesById[it] }.forEach(::add)
                preferredTransport?.deliveryId?.let { tid ->
                    deliveriesById[tid]?.takeIf { d -> none { it.id == d.id } }?.let(::add)
                }
            }.sortedWith(compareBy<GateDelivery>({ it.closedAt != null }, { -it.createdAt }))

            val primaryDelivery = linkedDeliveries.firstOrNull()
            val effectiveRamp = dispatch.ramp?.takeIf { it.isNotBlank() }
                ?: preferredTransport?.let { extractRampFromTransportNotes(it.notes) }
                ?: primaryDelivery?.ramp?.takeIf { it.isNotBlank() }

            val effectivePlate = preferredTransport?.licensePlate?.takeIf { it.isNotBlank() }
                ?: dispatch.vehicle.takeIf { it.isNotBlank() }

            val effectiveCarrier = dispatch.carrier.takeIf { it.isNotBlank() }
                ?: preferredTransport?.carrier?.takeIf { it.isNotBlank() }
                ?: primaryDelivery?.supplier?.ifBlank { primaryDelivery.principal }?.takeIf { it.isNotBlank() }

            val weighedSum = dispUnits.mapNotNull { it.grossWeightKg }.takeIf { it.isNotEmpty() }?.sum()
                ?: primaryDelivery?.grossWeightKg

            GateLogisticsPackage(
                deliveries = linkedDeliveries,
                primaryDelivery = primaryDelivery,
                transport = preferredTransport,
                dispatch = dispatch,
                linkedDispatches = listOf(dispatch),
                units = dispUnits,
                effectiveRamp = effectiveRamp,
                effectivePlate = effectivePlate,
                effectiveCarrier = effectiveCarrier,
                effectiveReference = dispatch.reference,
                totalWeightKg = weighedSum,
                isDeliverySuggestedOnly = false,
                isDispatchSuggestedOnly = preferredTransport != null && preferredTransport.dispatchId != dispatch.id
            )
        }

    fun packageForTransport(visit: GateTransportVisit): GateLogisticsPackage =
        transportPackageCache.getOrPut(visit.id) {
            var delivery = visit.deliveryId?.let { deliveriesById[it] }
            var dispatch = visit.dispatchId?.let { dispatchesById[it] }
            var deliverySuggested = false
            var dispatchSuggested = false

            if (delivery == null && dispatch != null) {
                delivery = unitsByDispatchId[dispatch.id].orEmpty()
                    .mapNotNull { deliveriesById[it.deliveryId] }
                    .distinctBy { it.id }
                    .sortedWith(compareBy<GateDelivery>({ it.closedAt != null }, { -it.createdAt }))
                    .firstOrNull()
            }
            if (dispatch == null && delivery != null) {
                val unitDispatchIds = unitsByDeliveryId[delivery.id].orEmpty().mapNotNull { it.dispatchId }.distinct()
                dispatch = selectPreferredDispatch(unitDispatchIds.mapNotNull { dispatchesById[it] })
            }

            if (delivery == null && visit.status != GateTransportStatus.CHECKED_OUT) {
                val suggested = findSuggestedDeliveryForTransport(visit.referenceNumber, visit.carrier, deliveries)
                if (suggested != null) {
                    delivery = suggested
                    deliverySuggested = true
                }
            }
            if (dispatch == null && visit.status != GateTransportStatus.CHECKED_OUT) {
                val suggested = findSuggestedDispatchForTransport(visit.licensePlate, visit.referenceNumber, visit.carrier, dispatches)
                if (suggested != null) {
                    dispatch = suggested
                    dispatchSuggested = true
                }
            }

            val relatedDeliveries = buildList {
                val seen = hashSetOf<String>()
                delivery?.let {
                    if (seen.add(it.id)) add(it)
                }
                dispatch?.let { disp ->
                    unitsByDispatchId[disp.id].orEmpty().forEach { u ->
                        if (seen.add(u.deliveryId)) {
                            deliveriesById[u.deliveryId]?.let(::add)
                        }
                    }
                }
            }

            val relatedUnits = when {
                dispatch != null -> unitsByDispatchId[dispatch.id].orEmpty()
                delivery != null -> unitsByDeliveryId[delivery.id].orEmpty()
                else -> emptyList()
            }

            val effectiveRamp = extractRampFromTransportNotes(visit.notes)
                ?: delivery?.ramp?.takeIf { it.isNotBlank() }
                ?: dispatch?.ramp?.takeIf { it.isNotBlank() }

            val effectiveCarrier = visit.carrier.takeIf { it.isNotBlank() }
                ?: dispatch?.carrier?.takeIf { it.isNotBlank() }
                ?: delivery?.supplier?.ifBlank { delivery.principal }?.takeIf { it.isNotBlank() }

            val weightKg = relatedUnits.mapNotNull { it.grossWeightKg }.takeIf { it.isNotEmpty() }?.sum()
                ?: delivery?.grossWeightKg

            GateLogisticsPackage(
                deliveries = relatedDeliveries,
                primaryDelivery = delivery,
                transport = visit,
                dispatch = dispatch,
                linkedDispatches = listOfNotNull(dispatch),
                units = relatedUnits,
                effectiveRamp = effectiveRamp,
                effectivePlate = visit.licensePlate.takeIf { it.isNotBlank() },
                effectiveCarrier = effectiveCarrier,
                effectiveReference = visit.referenceNumber.ifBlank { delivery?.reference ?: dispatch?.reference },
                totalWeightKg = weightKg,
                isDeliverySuggestedOnly = deliverySuggested,
                isDispatchSuggestedOnly = dispatchSuggested
            )
        }
}



