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
}
