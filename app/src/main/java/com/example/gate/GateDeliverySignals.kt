package com.example.gate

import java.util.Locale

enum class GateDeliveryPriority(val label: String, val shortLabel: String) {
    NORMAL("Normalny", "STD"),
    HIGH("Wysoki", "WYSOKI"),
    URGENT("Pilny", "PILNE");

    companion object {
        fun fromRaw(raw: String?): GateDeliveryPriority =
            values().firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: NORMAL
    }
}

enum class GateContainerType(val label: String) {
    C20_DC("20'DC"),
    C40_HC("40'HC"),
    TIR("TIR"),
    BUS("BUS"),
    LCL("LCL");

    companion object {
        fun fromRaw(raw: String?): GateContainerType? {
            val clean = raw?.trim().orEmpty()
            if (clean.isBlank()) return null
            return values().firstOrNull {
                it.name.equals(clean, ignoreCase = true) ||
                    it.label.equals(clean, ignoreCase = true)
            }
        }
    }
}

enum class GateCutOffSeverity {
    NONE,
    OK,
    SOON,
    OVERDUE
}

data class GateCutOffStatus(
    val severity: GateCutOffSeverity,
    val remainingMinutes: Long,
    val label: String
)

enum class GateAlertSeverity {
    INFO,
    WARNING,
    CRITICAL
}

data class GateDeliveryAlertBadge(
    val code: String,
    val label: String,
    val severity: GateAlertSeverity
)

data class GateDeliveryAlertEvaluation(
    val timeliness: GateDeliveryTimeliness,
    val cutOff: GateCutOffStatus,
    val hasDiscrepancy: Boolean,
    val hasCirIrregularity: Boolean,
    val missingAdminReport: Boolean,
    val missingSlot: Boolean,
    val badges: List<GateDeliveryAlertBadge>,
    val worstSeverity: GateAlertSeverity?
) {
    val isUrgentOrCritical: Boolean
        get() = worstSeverity == GateAlertSeverity.CRITICAL
}

private const val CUT_OFF_SOON_MINUTES = 120L
private const val MILLIS_PER_MIN = 60_000L

fun normalizeGateContainerNumber(raw: String?): String? {
    val cleaned = raw?.trim()?.uppercase(Locale.ROOT)?.replace(Regex("\\s+"), " ")
    return cleaned?.takeIf { it.isNotBlank() }?.take(32)
}

/** Light ISO 6346 / trailer plate sanity hint (warns without blocking unusual trailers). */
fun isStandardIsoContainerNumber(number: String): Boolean {
    val compact = number.uppercase(Locale.ROOT).filter(Char::isLetterOrDigit)
    return compact.matches(Regex("^[A-Z]{4}[0-9]{7}$"))
}

fun formatGateContainerSummary(containerType: String?, containerNumber: String?): String {
    val typeLabel = GateContainerType.fromRaw(containerType)?.label ?: containerType?.trim()?.takeIf { it.isNotBlank() }
    val num = normalizeGateContainerNumber(containerNumber)
    return listOfNotNull(typeLabel, num).joinToString(" • ")
}

fun computeDeliveryCutOffStatus(
    delivery: GateDelivery,
    nowMillis: Long = System.currentTimeMillis()
): GateCutOffStatus {
    val cutOff = delivery.cutOffAt ?: return GateCutOffStatus(
        severity = GateCutOffSeverity.NONE,
        remainingMinutes = Long.MAX_VALUE,
        label = ""
    )
    if (delivery.closedAt != null || delivery.isDemoOrTest()) {
        return GateCutOffStatus(
            severity = GateCutOffSeverity.OK,
            remainingMinutes = (cutOff - (delivery.closedAt ?: nowMillis)) / MILLIS_PER_MIN,
            label = "CUT-OFF ${formatGateTimeShort(cutOff)}"
        )
    }
    val remainingMin = (cutOff - nowMillis) / MILLIS_PER_MIN
    return when {
        remainingMin < 0L -> GateCutOffStatus(
            severity = GateCutOffSeverity.OVERDUE,
            remainingMinutes = remainingMin,
            label = "CUT-OFF -${formatCompactMinutes(-remainingMin)}"
        )
        remainingMin <= CUT_OFF_SOON_MINUTES -> GateCutOffStatus(
            severity = GateCutOffSeverity.SOON,
            remainingMinutes = remainingMin,
            label = "CUT-OFF za ${formatCompactMinutes(remainingMin)}"
        )
        else -> GateCutOffStatus(
            severity = GateCutOffSeverity.OK,
            remainingMinutes = remainingMin,
            label = "CUT-OFF ${formatGateTimeShort(cutOff)}"
        )
    }
}

private fun formatCompactMinutes(totalMinutes: Long): String {
    val mins = totalMinutes.coerceAtLeast(0L)
    val days = mins / (24L * 60L)
    val hours = (mins % (24L * 60L)) / 60L
    val rem = mins % 60L
    return when {
        days > 0L -> "${days}d ${hours}h"
        hours > 0L -> "${hours}h ${rem}m"
        else -> "${rem} min"
    }
}

fun evaluateDeliveryAlerts(
    delivery: GateDelivery,
    nowMillis: Long = System.currentTimeMillis()
): GateDeliveryAlertEvaluation {
    val timeliness = computeDeliveryTimeliness(delivery, nowMillis)
    val cutOff = computeDeliveryCutOffStatus(delivery, nowMillis)
    val isLive = !delivery.isDemoOrTest()
    val hasUnitDiscrepancy = delivery.closedAt != null &&
        delivery.plannedUnits > 0 &&
        delivery.actualUnits != delivery.plannedUnits
    val hasCirIssue = delivery.cirStatus.equals("IRREGULARITY", ignoreCase = true)
    val hasDiscrepancy = hasUnitDiscrepancy || hasCirIssue
    val missingReport = isLive && isExportMissingReport(delivery)
    val missingSlot = isLive && delivery.closedAt == null && delivery.arrivedAt == null &&
        (delivery.ramp.isNullOrBlank() || delivery.slotStartTime == null)

    val badges = buildList {
        if (delivery.priority == GateDeliveryPriority.URGENT) {
            add(GateDeliveryAlertBadge("URGENT", "PILNE", GateAlertSeverity.CRITICAL))
        } else if (delivery.priority == GateDeliveryPriority.HIGH) {
            add(GateDeliveryAlertBadge("HIGH", "WYSOKI", GateAlertSeverity.WARNING))
        }
        when (cutOff.severity) {
            GateCutOffSeverity.OVERDUE ->
                add(GateDeliveryAlertBadge("CUTOFF_OVERDUE", cutOff.label, GateAlertSeverity.CRITICAL))
            GateCutOffSeverity.SOON ->
                add(GateDeliveryAlertBadge("CUTOFF_SOON", cutOff.label, GateAlertSeverity.WARNING))
            else -> Unit
        }
        if (isLive && (timeliness.status == GateSlaStatus.OVERDUE_WAITING || timeliness.status == GateSlaStatus.DELAYED)) {
            add(GateDeliveryAlertBadge("SLA", timeliness.label, GateAlertSeverity.CRITICAL))
        }
        if (delivery.hasAdr) {
            val adrShort = delivery.adrClass?.takeIf { it.isNotBlank() }?.let { "ADR kl. $it" }
                ?: delivery.adrUnCode?.takeIf { it.isNotBlank() }?.let { "ADR UN$it" }
                ?: "ADR"
            add(GateDeliveryAlertBadge("ADR", adrShort, GateAlertSeverity.WARNING))
        }
        if (hasCirIssue) {
            add(GateDeliveryAlertBadge("CIR", "CIR: niezgodność", GateAlertSeverity.CRITICAL))
        } else if (hasUnitDiscrepancy) {
            add(
                GateDeliveryAlertBadge(
                    "DISCREPANCY",
                    "Rozbieżność ${delivery.actualUnits}/${delivery.plannedUnits}",
                    GateAlertSeverity.WARNING
                )
            )
        }
        if (missingReport) {
            add(GateDeliveryAlertBadge("REPORT", "Brak raportu", GateAlertSeverity.WARNING))
        }
        if (missingSlot && delivery.priority != GateDeliveryPriority.NORMAL) {
            add(GateDeliveryAlertBadge("NO_SLOT", "Brak slotu", GateAlertSeverity.INFO))
        }
    }

    val worst = badges.maxByOrNull { it.severity.ordinal }?.severity
    return GateDeliveryAlertEvaluation(
        timeliness = timeliness,
        cutOff = cutOff,
        hasDiscrepancy = hasDiscrepancy,
        hasCirIrregularity = hasCirIssue,
        missingAdminReport = missingReport,
        missingSlot = missingSlot,
        badges = badges,
        worstSeverity = worst
    )
}

sealed class GateDateParseResult {
    data object Empty : GateDateParseResult()
    data class Valid(val millis: Long) : GateDateParseResult()
    data class Invalid(val message: String) : GateDateParseResult()
}

fun parseGateDateStrict(input: String, fieldLabel: String = "Datę"): GateDateParseResult {
    val clean = input.trim()
    if (clean.isBlank()) return GateDateParseResult.Empty
    val parsed = parseGatePlannedDateMillis(clean)
    return if (parsed != null) {
        GateDateParseResult.Valid(parsed)
    } else {
        GateDateParseResult.Invalid("$fieldLabel wpisz w formacie dd.MM.yyyy HH:mm (np. 24.05.2026 14:30).")
    }
}

enum class GateDeliveryQuickFilter(val label: String) {
    ALL("Wszystkie"),
    ALERTS("Alerty"),
    URGENT("Pilne"),
    CUT_OFF("CUT-OFF / SLA"),
    ADR("ADR"),
    NO_SLOT("Bez slotu")
}

fun matchesDeliveryQuickFilter(
    delivery: GateDelivery,
    filter: GateDeliveryQuickFilter,
    nowMillis: Long = System.currentTimeMillis()
): Boolean {
    if (filter == GateDeliveryQuickFilter.ALL) return true
    val eval = evaluateDeliveryAlerts(delivery, nowMillis)
    return when (filter) {
        GateDeliveryQuickFilter.ALL -> true
        GateDeliveryQuickFilter.ALERTS ->
            eval.badges.isNotEmpty() || eval.missingSlot
        GateDeliveryQuickFilter.URGENT ->
            delivery.priority == GateDeliveryPriority.URGENT || delivery.priority == GateDeliveryPriority.HIGH
        GateDeliveryQuickFilter.CUT_OFF ->
            eval.cutOff.severity == GateCutOffSeverity.OVERDUE ||
                eval.cutOff.severity == GateCutOffSeverity.SOON ||
                eval.timeliness.status == GateSlaStatus.OVERDUE_WAITING ||
                eval.timeliness.status == GateSlaStatus.DELAYED
        GateDeliveryQuickFilter.ADR -> delivery.hasAdr
        GateDeliveryQuickFilter.NO_SLOT -> eval.missingSlot
    }
}
