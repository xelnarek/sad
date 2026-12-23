package com.example

import com.example.gate.GateDelivery
import com.example.gate.GateDeliveryKind
import com.example.gate.GateSlaStatus
import com.example.gate.computeDeliveryTimeliness
import com.example.gate.computeGlobalDashboardSummary
import com.example.gate.formatGateWeightKg
import com.example.util.WarehouseFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WarehouseFormattersAndAlertsTest {

    @Test
    fun polishPackageCount_handlesAllGrammarForms() {
        assertEquals("0 paczek", WarehouseFormatters.formatPolishPackageCount(0))
        assertEquals("1 paczka", WarehouseFormatters.formatPolishPackageCount(1))
        assertEquals("2 paczki", WarehouseFormatters.formatPolishPackageCount(2))
        assertEquals("4 paczki", WarehouseFormatters.formatPolishPackageCount(4))
        assertEquals("5 paczek", WarehouseFormatters.formatPolishPackageCount(5))
        assertEquals("11 paczek", WarehouseFormatters.formatPolishPackageCount(11))
        assertEquals("12 paczek", WarehouseFormatters.formatPolishPackageCount(12))
        assertEquals("14 paczek", WarehouseFormatters.formatPolishPackageCount(14))
        assertEquals("21 paczek", WarehouseFormatters.formatPolishPackageCount(21))
        assertEquals("22 paczki", WarehouseFormatters.formatPolishPackageCount(22))
        assertEquals("102 paczki", WarehouseFormatters.formatPolishPackageCount(102))
        assertEquals("112 paczek", WarehouseFormatters.formatPolishPackageCount(112))
    }

    @Test
    fun cleanWeightFormatting_stripsTrailingZeros() {
        assertEquals("0", WarehouseFormatters.formatCleanWeightNumber(0.0))
        assertEquals("0", WarehouseFormatters.formatCleanWeightNumber(0.001))
        assertEquals("12", WarehouseFormatters.formatCleanWeightNumber(12.0))
        assertEquals("12.5", WarehouseFormatters.formatCleanWeightNumber(12.50))
        assertEquals("12.25", WarehouseFormatters.formatCleanWeightNumber(12.25))
        assertEquals("12 kg", WarehouseFormatters.formatCleanWeightKg(12.0))
        assertEquals("12.5 kg", WarehouseFormatters.formatCleanWeightKg(12.5))
        assertEquals("45", formatGateWeightKg(45.0))
        assertEquals("45.3", formatGateWeightKg(45.30))
    }

    @Test
    fun normalizeCarrier_unifiesAliasesAndFallsBackToInne() {
        assertEquals("DHL", WarehouseFormatters.normalizeCarrier(" dhl express "))
        assertEquals("DHL", WarehouseFormatters.normalizeCarrier(awb = "1234567890"))
        assertEquals("DHL", WarehouseFormatters.normalizeCarrier(awb = "JJD000123456789"))
        assertEquals("FEDEX", WarehouseFormatters.normalizeCarrier("fdx"))
        assertEquals("FEDEX", WarehouseFormatters.normalizeCarrier("FedEx Ground"))
        assertEquals("FEDEX", WarehouseFormatters.normalizeCarrier(awb = "794801750851"))
        assertEquals("INNE", WarehouseFormatters.normalizeCarrier("DPD"))
        assertEquals("INNE", WarehouseFormatters.normalizeCarrier(rawCarrier = "inny", awb = "ABC123"))
        assertEquals("INNE", WarehouseFormatters.normalizeCarrier(null, "999"))
    }

    @Test
    fun demoDeliveries_doNotTriggerSlaOrProductionAlerts() {
        val now = 1_700_000_000_000L
        val past = now - 3_600_000L * 4

        val demoExplicit = GateDelivery(
            id = "d_demo_1",
            reference = "EXP-100",
            kind = GateDeliveryKind.EXPORT,
            supplier = "Test",
            plannedUnits = 2,
            actualUnits = 2,
            grossWeightKg = 100.0,
            alley = "ML-10",
            notes = "",
            createdAt = past,
            closedAt = now - 1000L,
            plannedAt = past,
            bookingRef = "BK-DUP",
            isTest = true
        )
        val demoNamed = demoExplicit.copy(
            id = "d_demo_2",
            reference = "[DEMO] EXP-101",
            isTest = false
        )
        val realDelivery = demoExplicit.copy(
            id = "d_real_1",
            reference = "EXP-200",
            bookingRef = "BK-REAL",
            isTest = false
        )

        assertTrue(demoExplicit.isDemoOrTest())
        assertTrue(demoNamed.isDemoOrTest())
        assertFalse(realDelivery.isDemoOrTest())

        val demoSla = computeDeliveryTimeliness(demoNamed.copy(closedAt = null), now)
        assertEquals(GateSlaStatus.NO_SCHEDULE, demoSla.status)
        assertEquals("TEST / DEMO", demoSla.label)

        val realSla = computeDeliveryTimeliness(realDelivery.copy(closedAt = null), now)
        assertEquals(GateSlaStatus.OVERDUE_WAITING, realSla.status)

        val summary = computeGlobalDashboardSummary(
            deliveries = listOf(demoExplicit, demoNamed, realDelivery),
            allUnits = emptyList(),
            dispatches = emptyList(),
            nowMillis = now
        )
        assertEquals(0, summary.duplicateBookingAlerts.size)
        assertEquals(1, summary.unreportedExportAlerts.size)
        assertEquals("d_real_1", summary.unreportedExportAlerts.first().deliveryId)
    }

    @Test
    fun escapeCsvCell_handlesQuotesNewlinesAndFormulaInjection() {
        assertEquals("ABC123", WarehouseFormatters.escapeCsvCell("ABC123"))
        assertEquals("\"a;b\"", WarehouseFormatters.escapeCsvCell("a;b"))
        assertEquals("\"a,b\"", WarehouseFormatters.escapeCsvCell("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", WarehouseFormatters.escapeCsvCell("say \"hi\""))
        assertEquals("line1 line2", WarehouseFormatters.escapeCsvCell("line1\r\nline2"))
        assertEquals("'=SUM(A1:A2)", WarehouseFormatters.escapeCsvCell("=SUM(A1:A2)"))
        assertEquals("'+cmd|' /C calc", WarehouseFormatters.escapeCsvCell("+cmd|' /C calc"))
        assertEquals("'@alert", WarehouseFormatters.escapeCsvCell("@alert"))
        assertEquals("-12.5", WarehouseFormatters.escapeCsvCell("-12.5"))
        assertEquals("'-cmd", WarehouseFormatters.escapeCsvCell("-cmd"))
        assertEquals("\uFEFF", WarehouseFormatters.CSV_UTF8_BOM)
    }

    @Test
    fun buildCarrierTrackingUrl_percentEncodesAwb() {
        assertEquals(
            "https://www.fedex.com/fedextrack/?trknbr=123%2045%26x%3D1",
            WarehouseFormatters.buildCarrierTrackingUrl(WarehouseFormatters.CARRIER_FEDEX, " 123 45&x=1 ")
        )
        assertEquals(
            "https://www.dhl.com/pl-pl/home/tracking.html?tracking-id=JJD%23999",
            WarehouseFormatters.buildCarrierTrackingUrl(WarehouseFormatters.CARRIER_DHL, "JJD#999")
        )
    }

    @Test
    fun gateSignals_cutOffPriorityDiscrepanciesAndStrictDateParser() {
        val now = 1_700_000_000_000L
        val base = GateDelivery(
            id = "sig-base",
            reference = "EXP-SIG-1",
            kind = GateDeliveryKind.EXPORT,
            supplier = "Carrier",
            plannedUnits = 5,
            actualUnits = 3,
            grossWeightKg = 500.0,
            alley = "ML-10",
            notes = "",
            createdAt = now - 60_000L,
            priority = com.example.gate.GateDeliveryPriority.URGENT,
            containerType = "40'HC",
            containerNumber = "MSCU1234567",
            cutOffAt = now - 30L * 60_000L
        )
        val overdueEval = com.example.gate.evaluateDeliveryAlerts(base, now)
        assertEquals(com.example.gate.GateCutOffSeverity.OVERDUE, overdueEval.cutOff.severity)
        assertEquals(com.example.gate.GateAlertSeverity.CRITICAL, overdueEval.worstSeverity)
        assertTrue(overdueEval.badges.any { it.code == "URGENT" })
        assertTrue(overdueEval.badges.any { it.code == "CUTOFF_OVERDUE" })
        assertTrue(overdueEval.missingSlot)
        assertTrue(com.example.gate.isStandardIsoContainerNumber("MSCU1234567"))
        assertFalse(com.example.gate.isStandardIsoContainerNumber("DW-123"))

        val soonDelivery = base.copy(
            id = "sig-soon",
            priority = com.example.gate.GateDeliveryPriority.HIGH,
            cutOffAt = now + 45L * 60_000L,
            ramp = "R-01",
            slotStartTime = now
        )
        val soonEval = com.example.gate.evaluateDeliveryAlerts(soonDelivery, now)
        assertEquals(com.example.gate.GateCutOffSeverity.SOON, soonEval.cutOff.severity)
        assertTrue(soonEval.badges.any { it.code == "HIGH" })
        assertTrue(soonEval.badges.any { it.code == "CUTOFF_SOON" })
        assertFalse(soonEval.missingSlot)

        val closedDiscrepancy = base.copy(
            id = "sig-disc",
            priority = com.example.gate.GateDeliveryPriority.NORMAL,
            closedAt = now,
            reportSentAt = now,
            cutOffAt = now + 5L * 3_600_000L
        )
        val discEval = com.example.gate.evaluateDeliveryAlerts(closedDiscrepancy, now)
        assertTrue(discEval.hasDiscrepancy)
        assertTrue(discEval.badges.any { it.code == "DISCREPANCY" })

        val summary = computeGlobalDashboardSummary(
            deliveries = listOf(base, soonDelivery, closedDiscrepancy),
            allUnits = emptyList(),
            dispatches = emptyList(),
            nowMillis = now
        )
        assertEquals(2, summary.urgentOpenCount)
        assertEquals(2, summary.cutOffAlertCount)
        assertEquals(1, summary.discrepancyAlertCount)
        assertEquals(1, summary.missingSlotCount)
        assertTrue(summary.totalCriticalAlertsCount >= 6)

        assertTrue(com.example.gate.matchesDeliveryQuickFilter(base, com.example.gate.GateDeliveryQuickFilter.URGENT, now))
        assertTrue(com.example.gate.matchesDeliveryQuickFilter(soonDelivery, com.example.gate.GateDeliveryQuickFilter.CUT_OFF, now))
        assertTrue(com.example.gate.matchesDeliveryQuickFilter(base, com.example.gate.GateDeliveryQuickFilter.NO_SLOT, now))
        assertFalse(com.example.gate.matchesDeliveryQuickFilter(soonDelivery, com.example.gate.GateDeliveryQuickFilter.NO_SLOT, now))

        assertTrue(com.example.gate.parseGateDateStrict("   ") is com.example.gate.GateDateParseResult.Empty)
        assertTrue(com.example.gate.parseGateDateStrict("24.05.2026 14:30") is com.example.gate.GateDateParseResult.Valid)
        assertTrue(com.example.gate.parseGateDateStrict("99.99.2026") is com.example.gate.GateDateParseResult.Invalid)
    }
}

