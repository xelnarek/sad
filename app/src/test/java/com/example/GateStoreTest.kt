package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.gate.GateCsvExporter
import com.example.gate.GateDelivery
import com.example.gate.GateDeliveryKind
import com.example.gate.GatePdfExporter
import com.example.gate.GateResult
import com.example.gate.GateSlaStatus
import com.example.gate.GateStagingAgeSeverity
import com.example.gate.GateStore
import com.example.gate.GateLayoutBreakpoints
import com.example.gate.GateUnit
import com.example.gate.GateUnitState
import com.example.gate.computeDeliveryTimeliness
import com.example.gate.computeStagingAge
import com.example.gate.resolveGatePhotoFile
import com.example.gate.saveDownloadedGatePhotoBytes
import com.example.gate.GateTransportStatus
import com.example.gate.GateTransportVisit
import com.example.gate.GateWorkSegment
import com.example.gate.isGateTransportOnSite
import com.example.gate.normalizeGateLicensePlate
import com.example.gate.GATE_ALLEY_ZONES
import com.example.gate.GATE_SLOT_WINDOWS
import com.example.gate.GATE_STANDARD_ALLEYS
import com.example.gate.GateDispatchScanVerdict
import com.example.gate.computeAssignedShipmentsDatabase
import com.example.gate.computeDeliveryCumulativeWeight
import com.example.gate.computeForecastSlots
import com.example.gate.findGateAlleyZoneInfo
import com.example.gate.findNearestFreeSlot
import com.example.gate.slotBoundsForDay
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GateStoreTest {
    private lateinit var context: Context
    private lateinit var store: GateStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase("gate_operations.db")
        store = GateStore(context)
    }

    @After
    fun tearDown() {
        store.close()
        context.deleteDatabase("gate_operations.db")
    }

    @Test
    fun `GATE responsive breakpoints keep primary navigation and operation grids usable`() {
        assertEquals(2, GateLayoutBreakpoints.navigationColumnCount(300f))
        assertEquals(2, GateLayoutBreakpoints.navigationColumnCount(411f))
        assertEquals(3, GateLayoutBreakpoints.navigationColumnCount(600f))
        assertEquals(6, GateLayoutBreakpoints.navigationColumnCount(900f))
        assertEquals(3, GateLayoutBreakpoints.headerMetricColumnCount(411f))
        assertEquals(6, GateLayoutBreakpoints.headerMetricColumnCount(900f))

        assertEquals(2, GateLayoutBreakpoints.dashboardMetricColumnCount(411f))
        assertEquals(4, GateLayoutBreakpoints.dashboardMetricColumnCount(600f))

        assertEquals(2, GateLayoutBreakpoints.transportGridColumnCount(411f))
        assertEquals(4, GateLayoutBreakpoints.transportGridColumnCount(600f))
    }

    @Test
    fun `verify full delivery receiving discrepancy close and duplicate E-Brama rejection`() {
        val plannedTime = System.currentTimeMillis() + 3_600_000L
        val createdRes = store.createDelivery(
            reference = "AWZ-2026-01",
            kind = GateDeliveryKind.IMPORT,
            supplier = "Kontrahent Alfa",
            plannedUnits = 3,
            grossWeightKg = 450.5,
            alley = "AL-04",
            notes = "Kontener poniedziałkowy",
            plannedAt = plannedTime,
            operatorName = "Jan"
        )
        assertTrue(createdRes is GateResult.Success)
        val delivery = (createdRes as GateResult.Success).value
        assertEquals(plannedTime, delivery.plannedAt)

        // Cannot add unit before arrival is confirmed
        val earlyUnit = store.addUnit(delivery.id, "EB-1001", "PALETA", 120.0, 80.0, 140.0, "Jan")
        assertTrue(earlyUnit is GateResult.Error)

        val arrivalRes = store.confirmArrival(delivery.id, "R-02", "Jan")
        assertTrue(arrivalRes is GateResult.Success)
        assertEquals("R-02", (arrivalRes as GateResult.Success).value.ramp)

        val u1 = store.addUnit(delivery.id, "EB-1001", "PALETA", 120.0, 80.0, 140.0, "Jan")
        val u2 = store.addUnit(delivery.id, "EB-1002", "KARTON", null, null, null, "Jan")
        val u3 = store.addUnit(delivery.id, "EB-9999", "PALETA", null, null, null, "Jan")
        assertTrue(u1 is GateResult.Success)
        assertTrue(u2 is GateResult.Success)
        assertTrue(u3 is GateResult.Success)

        // Duplicate E-Brama code must be rejected
        val duplicate = store.addUnit(delivery.id, "EB-1001", "PALETA", null, null, null, "Jan")
        assertTrue(duplicate is GateResult.Error)

        // Remove mis-scanned staging unit before closing
        val removed = store.removeStagingUnit((u3 as GateResult.Success).value.id, "Jan")
        assertTrue(removed is GateResult.Success)

        // Close delivery even when actual (2) != planned (3)
        val closed = store.closeDelivery(delivery.id, "Jan")
        assertTrue(closed is GateResult.Success)
        val closedDelivery = (closed as GateResult.Success).value
        assertNotNull(closedDelivery.closedAt)
        assertEquals(2, closedDelivery.actualUnits)
        assertEquals(3, closedDelivery.plannedUnits)

        // Adding unit after delivery is closed must fail
        val afterClose = store.addUnit(delivery.id, "EB-1003", "PALETA", null, null, null, "Jan")
        assertTrue(afterClose is GateResult.Error)
    }

    @Test
    fun `verify dispatch loading partial blocking reopen and unit traceability`() {
        val d = (store.createDelivery("EXP-77", GateDeliveryKind.EXPORT, "Trans", 2, 120.0, "ST-2", "", null, "Anna") as GateResult.Success).value
        store.confirmArrival(d.id, "R-05", "Anna")
        val u1 = (store.addUnit(d.id, "EB-2001", "PALETA", 120.0, 80.0, 100.0, "Anna") as GateResult.Success).value
        store.addUnit(d.id, "EB-2002", "PALETA", 120.0, 80.0, 100.0, "Anna")

        val staging = store.listAvailableStagingUnits()
        assertEquals(2, staging.size)

        val dispRes = store.createDispatch("WYD-01", "WA-12345", "DHL Freight", listOf("EB-2001", "EB-2002"), "Marek")
        assertTrue(dispRes is GateResult.Success)
        val dispatch = (dispRes as GateResult.Success).value

        // Staging list is now empty
        assertTrue(store.listAvailableStagingUnits().isEmpty())

        // Cannot assign same unit to another active dispatch
        val secondDisp = store.createDispatch("WYD-02", "WA-99999", "", listOf("EB-2001"), "Marek")
        assertTrue(secondDisp is GateResult.Error)

        // Unknown / foreign code rejected during loading scan
        assertTrue(store.scanForDispatch(dispatch.id, "EB-FOREIGN", "Marek") is GateResult.Error)

        // Scan first unit
        assertTrue(store.scanForDispatch(dispatch.id, "EB-2001", "Marek") is GateResult.Success)
        // Re-scanning already loaded unit rejected
        assertTrue(store.scanForDispatch(dispatch.id, "EB-2001", "Marek") is GateResult.Error)
        // Partial complete rejected
        assertTrue(store.completeDispatch(dispatch.id, "Marek") is GateResult.Error)

        val checklist = store.listDispatchUnits(dispatch.id)
        assertEquals(2, checklist.size)
        assertEquals(1, checklist.count { it.loadedAt != null })

        // Complete after scanning second unit
        assertTrue(store.scanForDispatch(dispatch.id, "EB-2002", "Marek") is GateResult.Success)
        assertTrue(store.completeDispatch(dispatch.id, "Marek") is GateResult.Success)

        // Traceability check
        val trace = store.getUnitTrace(u1.id)
        assertNotNull(trace)
        assertEquals("EXP-77", trace?.deliveryReference)
        assertEquals("ST-2", trace?.alley)
        assertEquals("R-05", trace?.ramp)
        assertEquals("WYD-01", trace?.dispatchReference)
        assertEquals(GateUnitState.LOADED, trace?.unit?.state)
        assertTrue((trace?.history?.size ?: 0) >= 2)

        // Search + filter check
        assertEquals(1, store.searchUnits("EB-2001", GateUnitState.LOADED).size)
        assertTrue(store.searchUnits("EB-2001", GateUnitState.IN_STAGING).isEmpty())

        // Manager reopen resets loaded state
        assertTrue(store.reopenDispatch(dispatch.id, "short", "Piotr") is GateResult.Error)
        val reopenRes = store.reopenDispatch(dispatch.id, "Korekta załadunku przy rampie", "Piotr")
        assertTrue(reopenRes is GateResult.Success)
        val reopened = (reopenRes as GateResult.Success).value
        assertNull(reopened.completedAt)
        assertEquals(0, reopened.loadedCount)
        assertEquals(1, store.listDispatchReopenHistory(dispatch.id).size)
    }

    @Test
    fun `verify photo registration deletion path safety and CSV and PDF export`() {
        val d = (store.createDelivery("IMP-CSV", GateDeliveryKind.IMPORT, "Dostawca X", 1, 50.0, "AL-1", "Uwagi", null, "Operator") as GateResult.Success).value
        store.confirmArrival(d.id, "R-1", "Operator")
        store.addUnit(d.id, "EB-3001", "KARTON", null, null, null, "Operator")

        // Create a real file inside private gate/photos
        val dir = File(context.filesDir, "gate/photos").apply { mkdirs() }
        val photoFile = File(dir, "test_photo.jpg").apply { writeText("jpeg-bytes") }
        val addedPhoto = (store.addDeliveryPhoto(d.id, "gate/photos/test_photo.jpg", "Paleta 1", "Operator") as GateResult.Success).value

        assertNotNull(resolveGatePhotoFile(context, addedPhoto.relativePath))
        assertNull(resolveGatePhotoFile(context, "../../outside.txt"))
        assertNull(saveDownloadedGatePhotoBytes(context, "../../outside.jpg", byteArrayOf(1, 2, 3)))
        val downloaded = saveDownloadedGatePhotoBytes(context, "gate/photos/remote_copy.jpg", byteArrayOf(1, 2, 3, 4))
        assertNotNull(downloaded)
        assertTrue(downloaded!!.exists())

        val photoMap = store.listPhotosByDeliveryMap()
        assertEquals(1, photoMap[d.id]?.size)

        val statsBeforeDelete = store.getStats()
        assertEquals(1, statsBeforeDelete.openDeliveries)
        assertEquals(1, statsBeforeDelete.stagingUnits)
        assertEquals(1, statsBeforeDelete.totalPhotos)

        val csvFile = GateCsvExporter.exportReportCsv(context, store)
        assertTrue(csvFile.exists())
        val csvText = csvFile.readText(Charsets.UTF_8)
        assertTrue(csvText.contains("IMP-CSV"))
        assertTrue(csvText.contains("EB-3001"))

        val pdfFile = GatePdfExporter.exportReportPdf(context, store, "Operator Test")
        assertTrue(pdfFile.exists())
        assertTrue(pdfFile.length() > 200L)
        assertTrue(pdfFile.readBytes().copyOfRange(0, 4).decodeToString() == "%PDF")

        val deletedPhoto = store.deleteDeliveryPhoto(addedPhoto.id, "Operator")
        assertTrue(deletedPhoto is GateResult.Success)
        assertTrue(store.listDeliveryPhotos(d.id).isEmpty())
        photoFile.delete()
        downloaded.delete()
        pdfFile.delete()
        csvFile.delete()
    }

    @Test
    fun `verify quarantine blocking detaches open dispatch rejects loaded and unblocks cleanly`() {
        val d = (store.createDelivery("IMP-BLK", GateDeliveryKind.IMPORT, "Dostawca Q", 3, 200.0, "AL-2", "", null, "Jan") as GateResult.Success).value
        store.confirmArrival(d.id, "R-03", "Jan")
        val uStaging = (store.addUnit(d.id, "EB-B1", "PALETA", null, null, null, "Jan") as GateResult.Success).value
        val uAssigned = (store.addUnit(d.id, "EB-B2", "PALETA", null, null, null, "Jan") as GateResult.Success).value
        val uLoaded = (store.addUnit(d.id, "EB-B3", "PALETA", null, null, null, "Jan") as GateResult.Success).value

        // Short reason must fail
        assertTrue(store.blockUnit(uStaging.id, "ok", "Jan") is GateResult.Error)

        // Block staging unit
        val blockedStaging = store.blockUnit(uStaging.id, "Zalany karton na palecie", "Jan")
        assertTrue(blockedStaging is GateResult.Success)
        assertEquals(GateUnitState.BLOCKED, (blockedStaging as GateResult.Success).value.state)
        assertEquals(1, store.getStats().blockedUnits)

        // Dispatch cannot include blocked unit
        assertTrue(store.createDispatch("WYD-BLK-ERR", "WA-11", "", listOf("EB-B1"), "Jan") is GateResult.Error)

        // Create dispatch with B2 and B3, load B3, leave B2 assigned
        val disp = (store.createDispatch("WYD-BLK", "WA-22", "Kier", listOf("EB-B2", "EB-B3"), "Jan") as GateResult.Success).value
        assertTrue(store.scanForDispatch(disp.id, "EB-B3", "Jan") is GateResult.Success)

        // Loaded unit cannot be blocked
        assertTrue(store.blockUnit(uLoaded.id, "Uszkodzenie po załadunku", "Jan") is GateResult.Error)

        // Blocking assigned (not yet loaded) unit detaches it from dispatch
        val blockedAssigned = store.blockUnit(uAssigned.id, "Pęknięta folia stretch", "Jan")
        assertTrue(blockedAssigned is GateResult.Success)
        assertNull((blockedAssigned as GateResult.Success).value.dispatchId)
        assertNull(store.getDispatchUnitRaw(disp.id, uAssigned.id))
        assertEquals(1, store.listDispatchUnits(disp.id).size)

        // Unblock returns unit to IN_STAGING
        val unblocked = store.unblockUnit(uStaging.id, "Przepakowano", "Kierownik")
        assertTrue(unblocked is GateResult.Success)
        assertEquals(GateUnitState.IN_STAGING, (unblocked as GateResult.Success).value.state)
        assertNull(unblocked.value.blockedReason)
        assertTrue(store.listAvailableStagingUnits().any { it.id == uStaging.id })
    }

    @Test
    fun `verify SLA timeliness and same-week staging age alerts`() {
        val base = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
            set(2026, Calendar.MAY, 13, 10, 0, 0) // Wednesday
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val noSched = GateDelivery("d0", "R0", GateDeliveryKind.IMPORT, "S", 1, null, "A", "", base, plannedAt = null)
        assertEquals(GateSlaStatus.NO_SCHEDULE, computeDeliveryTimeliness(noSched, base).status)

        val onTime = GateDelivery("d1", "R1", GateDeliveryKind.IMPORT, "S", 1, null, "A", "", base, arrivedAt = base + 4 * 60_000L, plannedAt = base)
        assertEquals(GateSlaStatus.ON_TIME, computeDeliveryTimeliness(onTime, base + 5 * 60_000L).status)

        val delayed = GateDelivery("d2", "R2", GateDeliveryKind.IMPORT, "S", 1, null, "A", "", base, arrivedAt = base + 35 * 60_000L, plannedAt = base)
        assertEquals(GateSlaStatus.DELAYED, computeDeliveryTimeliness(delayed, base + 40 * 60_000L).status)

        val overdueWaiting = GateDelivery("d3", "R3", GateDeliveryKind.IMPORT, "S", 1, null, "A", "", base, arrivedAt = null, plannedAt = base)
        assertEquals(GateSlaStatus.OVERDUE_WAITING, computeDeliveryTimeliness(overdueWaiting, base + 20 * 60_000L).status)

        val mondayMorning = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
            set(2026, Calendar.MAY, 11, 8, 0, 0) // Monday
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val uFresh = GateUnit("u1", "d1", "EB-1", "PALETA", null, null, null, GateUnitState.IN_STAGING, null, mondayMorning)
        // +1 day (Tuesday) -> NORMAL
        assertEquals(GateStagingAgeSeverity.NORMAL, computeStagingAge(uFresh, mondayMorning + 86_400_000L).severity)
        // +3 days (Thursday same week) -> WARNING
        assertEquals(GateStagingAgeSeverity.WARNING, computeStagingAge(uFresh, mondayMorning + 3 * 86_400_000L).severity)
        // +5 days (Saturday same week) -> OVERDUE
        assertEquals(GateStagingAgeSeverity.OVERDUE, computeStagingAge(uFresh, mondayMorning + 5 * 86_400_000L).severity)

        // Created Sunday night (prev week), checked Monday morning (<12h later) -> OVERDUE due to week rollover
        val sundayNight = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
            set(2026, Calendar.MAY, 10, 22, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val uPrevWeek = GateUnit("u2", "d1", "EB-2", "PALETA", null, null, null, GateUnitState.IN_STAGING, null, sundayNight)
        val crossWeekAge = computeStagingAge(uPrevWeek, mondayMorning)
        assertFalse(crossWeekAge.sameCalendarWeek)
        assertEquals(GateStagingAgeSeverity.OVERDUE, crossWeekAge.severity)
    }

    @Test
    fun `verify transactional outbox coalescing and conflict-safe remote merge`() {
        val d = (store.createDelivery("IMP-SYNC", GateDeliveryKind.IMPORT, "Dostawca S", 2, 100.0, "AL-9", "", null, "Jan") as GateResult.Success).value
        store.confirmArrival(d.id, "R-08", "Jan")

        val pendingBefore = store.listPendingOutbox(50)
        // Delivery should be coalesced to 1 outbox row, plus audit events
        assertEquals(1, pendingBefore.count { it.entityType == GateStore.ENTITY_DELIVERY && it.entityId == d.id })

        // Remote delivery update must NOT overwrite local changes while delivery is still in outbox
        store.mergeRemoteDeliveries(listOf(d.copy(alley = "REMOTE-ALLEY", updatedAt = d.updatedAt + 60_000L)))
        assertEquals("AL-9", store.getDeliveryById(d.id)?.alley)

        // Drain outbox, then remote newer update should apply
        pendingBefore.forEach { store.markOutboxDone(it.id) }
        assertEquals(0, store.countPendingOutbox())

        store.mergeRemoteDeliveries(listOf(d.copy(alley = "REMOTE-ALLEY", updatedAt = d.updatedAt + 60_000L)))
        assertEquals("REMOTE-ALLEY", store.getDeliveryById(d.id)?.alley)
    }

    @Test
    fun `verify transport visit registration carrier validation duplicate plate rejection ramp assignment blocking and checkout`() {
        // Blank carrier must be rejected
        val missingCarrier = store.checkInTransport(
            licensePlate = "DW 99999",
            carrier = "   ",
            referenceNumber = "AWZ-00",
            operatorName = "Jan"
        )
        assertTrue(missingCarrier is GateResult.Error)

        val checkInRes = store.checkInTransport(
            licensePlate = "DW 12345",
            carrier = "TransLogistyka",
            referenceNumber = "AWZ-42",
            deliveryId = null,
            dispatchId = null,
            notes = "Naczepa chłodnia",
            operatorName = "Jan"
        )
        assertTrue(checkInRes is GateResult.Success)
        val transport = (checkInRes as GateResult.Success).value
        assertEquals("DW 12345", transport.licensePlate)
        assertEquals("TransLogistyka", transport.carrier)
        assertEquals("AWZ-42", transport.referenceNumber)
        assertEquals(GateTransportStatus.CHECKED_IN, transport.status)
        assertEquals(1, store.getStats().activeTransports)

        // Duplicate active license plate must be rejected
        val dupPlateRes = store.checkInTransport(
            licensePlate = "DW 12345",
            carrier = "Inny Przewoźnik",
            referenceNumber = "",
            deliveryId = null,
            dispatchId = null,
            notes = "",
            operatorName = "Jan"
        )
        assertTrue(dupPlateRes is GateResult.Error)

        // Formatting differences must not allow the same vehicle to enter twice.
        val dupFormattedPlateRes = store.checkInTransport(
            licensePlate = "DW-12345",
            carrier = "Inny Przewoźnik",
            referenceNumber = "",
            deliveryId = null,
            dispatchId = null,
            notes = "",
            operatorName = "Jan"
        )
        assertTrue(dupFormattedPlateRes is GateResult.Error)
        assertEquals(normalizeGateLicensePlate("DW 12345"), normalizeGateLicensePlate("dw-12345"))
        assertTrue(isGateTransportOnSite(GateTransportStatus.CHECKED_IN))
        assertTrue(isGateTransportOnSite(GateTransportStatus.AT_RAMP))
        assertTrue(isGateTransportOnSite(GateTransportStatus.BLOCKED))
        assertFalse(isGateTransportOnSite(GateTransportStatus.CHECKED_OUT))

        // Assign transport to ramp
        val assignRes = store.assignTransportToRamp(transport.id, "R-02", null, "Jan")
        assertTrue(assignRes is GateResult.Success)
        val atRampTransport = (assignRes as GateResult.Success).value
        assertEquals(GateTransportStatus.AT_RAMP, atRampTransport.status)
        assertTrue(atRampTransport.notes.contains("R-02"))

        // Check out transport
        val checkOutRes = store.checkOutTransport(transport.id, "Jan")
        assertTrue(checkOutRes is GateResult.Success)
        val checkedOutTransport = (checkOutRes as GateResult.Success).value
        assertEquals(GateTransportStatus.CHECKED_OUT, checkedOutTransport.status)
        assertNotNull(checkedOutTransport.checkOutTime)
        assertEquals(0, store.getStats().activeTransports)

        // After checkout, the same license plate can enter again
        val reEnterRes = store.checkInTransport(
            licensePlate = "DW 12345",
            carrier = "TransLogistyka",
            referenceNumber = "",
            deliveryId = null,
            dispatchId = null,
            notes = "Kolejny kurs",
            operatorName = "Jan"
        )
        assertTrue(reEnterRes is GateResult.Success)
        val secondVisitId = (reEnterRes as GateResult.Success).value.id

        // Block transport entry
        val blockRes = store.blockTransport(secondVisitId, "Brak uprawnień ADR", "Jan")
        assertTrue(blockRes is GateResult.Success)
        assertEquals(GateTransportStatus.BLOCKED, (blockRes as GateResult.Success).value.status)

        // A blocked vehicle is still physically on site, so both operational KPIs count it.
        assertEquals(1, store.getStats().activeTransports)
        assertEquals(1, store.getKpiMetrics().activeTransportsCount)

        // A blocked vehicle is still on site until an operator records its exit.
        val blockedReentry = store.checkInTransport(
            licensePlate = "DW12345",
            carrier = "TransLogistyka",
            referenceNumber = "",
            deliveryId = null,
            dispatchId = null,
            notes = "Próba ponownego wjazdu",
            operatorName = "Jan"
        )
        assertTrue(blockedReentry is GateResult.Error)

        val blockedCheckout = store.checkOutTransport(secondVisitId, "Jan")
        assertTrue(blockedCheckout is GateResult.Success)
        assertEquals(GateTransportStatus.CHECKED_OUT, (blockedCheckout as GateResult.Success).value.status)
        assertEquals(0, store.getStats().activeTransports)
        assertEquals(0, store.getKpiMetrics().activeTransportsCount)

        // Once checkout is recorded, the same vehicle may enter again despite another plate format.
        val reenterAfterBlockedCheckout = store.checkInTransport(
            licensePlate = "DW12345",
            carrier = "TransLogistyka",
            referenceNumber = "",
            deliveryId = null,
            dispatchId = null,
            notes = "Nowa wizyta po wyjeździe",
            operatorName = "Jan"
        )
        assertTrue(reenterAfterBlockedCheckout is GateResult.Success)
        assertEquals(1, store.getStats().activeTransports)
        assertEquals(1, store.getKpiMetrics().activeTransportsCount)
    }

    @Test
    fun `check in rejects missing or closed operation links without registering transport`() {
        val missingDelivery = store.checkInTransport(
            licensePlate = "DW 90001",
            carrier = "Transport",
            deliveryId = "missing-delivery",
            operatorName = "Jan"
        )
        assertTrue(missingDelivery is GateResult.Error)

        val missingDispatch = store.checkInTransport(
            licensePlate = "DW 90002",
            carrier = "Transport",
            dispatchId = "missing-dispatch",
            operatorName = "Jan"
        )
        assertTrue(missingDispatch is GateResult.Error)

        val delivery = (store.createDelivery(
            reference = "AWZ-CLOSED-LINK",
            kind = GateDeliveryKind.IMPORT,
            supplier = "Dostawca",
            plannedUnits = 1,
            grossWeightKg = 100.0,
            alley = "AL-01",
            notes = "",
            operatorName = "Jan"
        ) as GateResult.Success).value
        store.confirmArrival(delivery.id, "R-01", "Jan")
        assertTrue(store.closeDelivery(delivery.id, "Jan") is GateResult.Success)

        val closedDelivery = store.checkInTransport(
            licensePlate = "DW 90003",
            carrier = "Transport",
            deliveryId = delivery.id,
            operatorName = "Jan"
        )
        assertTrue(closedDelivery is GateResult.Error)
        assertTrue(store.listTransports().isEmpty())
    }

    @Test
    fun `verify ramp time slot reservations and conflict rejection on overlapping windows`() {
        val (slotStart, slotEnd) = slotBoundsForDay(0, GATE_SLOT_WINDOWS[1])

        val del1 = store.createDelivery(
            reference = "AWZ-SLOT-01",
            kind = GateDeliveryKind.IMPORT,
            supplier = "Dostawca A",
            plannedUnits = 10,
            grossWeightKg = 200.0,
            alley = "AL-01",
            notes = "",
            plannedAt = slotStart,
            operatorName = "Jan",
            ramp = "R-01",
            slotStartTime = slotStart,
            slotEndTime = slotEnd
        )
        assertTrue(del1 is GateResult.Success)
        val createdDel = (del1 as GateResult.Success).value
        assertEquals("R-01", createdDel.ramp)
        assertEquals(slotStart, createdDel.slotStartTime)
        assertEquals(slotEnd, createdDel.slotEndTime)

        // Overlapping reservation on the same ramp R-01 must be rejected
        val delConflict = store.createDelivery(
            reference = "AWZ-SLOT-02",
            kind = GateDeliveryKind.IMPORT,
            supplier = "Dostawca B",
            plannedUnits = 5,
            grossWeightKg = 100.0,
            alley = "AL-01",
            notes = "",
            plannedAt = slotStart,
            operatorName = "Jan",
            ramp = "R-01",
            slotStartTime = slotStart,
            slotEndTime = slotEnd
        )
        assertTrue(delConflict is GateResult.Error)

        // Same slot on a different ramp R-03 succeeds
        val delDifferentRamp = store.createDelivery(
            reference = "AWZ-SLOT-03",
            kind = GateDeliveryKind.IMPORT,
            supplier = "Dostawca C",
            plannedUnits = 8,
            grossWeightKg = 150.0,
            alley = "AL-02",
            notes = "",
            plannedAt = slotStart,
            operatorName = "Jan",
            ramp = "R-03",
            slotStartTime = slotStart,
            slotEndTime = slotEnd
        )
        assertTrue(delDifferentRamp is GateResult.Success)

        // Reschedule delivery slot to free ramp R-04
        val reassignRes = store.assignDeliverySlot((delDifferentRamp as GateResult.Success).value.id, "R-04", slotStart, slotEnd, "Jan")
        assertTrue(reassignRes is GateResult.Success)
        assertEquals("R-04", (reassignRes as GateResult.Success).value.ramp)
    }

    @Test
    fun `verify forecast calculation peak hour detection and nearest free slot`() {
        val now = System.currentTimeMillis()
        val (wStart, wEnd) = slotBoundsForDay(0, GATE_SLOT_WINDOWS[2], now)

        val del = (store.createDelivery(
            reference = "PEAK-DEL-1",
            kind = GateDeliveryKind.IMPORT,
            supplier = "MegaTrans",
            plannedUnits = 45, // >= 40 triggers dynamic peak-hour heuristic
            grossWeightKg = 2500.0,
            alley = "AL-03",
            notes = "",
            plannedAt = wStart,
            operatorName = "Jan",
            ramp = "R-01",
            slotStartTime = wStart,
            slotEndTime = wEnd
        ) as GateResult.Success).value

        val deliveries = store.listDeliveries()
        val dispatches = store.listDispatches()
        val slots = computeForecastSlots(0, deliveries, dispatches, now)

        val r1Slot = slots.firstOrNull { it.ramp == "R-01" && it.startTime == wStart }
        assertNotNull(r1Slot)
        assertFalse(r1Slot!!.isFree)
        assertEquals("PEAK-DEL-1", r1Slot.occupiedByRef)
        assertTrue(r1Slot.isPeakHour)

        // Nearest free slot suggestion
        val nearest = findNearestFreeSlot(deliveries, dispatches, now)
        assertNotNull(nearest)
        assertTrue(nearest!!.isFree)

        // KPI metrics
        val kpis = store.getKpiMetrics(now)
        assertEquals(1, kpis.totalDeliveries)
        assertTrue(kpis.peakSlotLabel.contains("SZCZYT"))
    }

    @Test
    fun `verify KapiKluska Global CFS dossier ADR CIR admin report relocation seals and dashboard alerts`() {
        val exp1 = (store.createDelivery(
            reference = "EX-2026-901",
            kind = GateDeliveryKind.EXPORT,
            supplier = "DTA Trans",
            plannedUnits = 2,
            grossWeightKg = 320.0,
            alley = "ML-10",
            notes = "Konsolidacja morska",
            operatorName = "Piotr Goździecki",
            principal = "Global Spedycja",
            bookingRef = "BK-778899",
            fileHbl = "HBL-GDN-01",
            shipper = "Nadawca Alfa",
            consignee = "Odbiorca Beta",
            etd = "2026-12-10",
            originKind = "PIERWOTNE",
            adrUnCode = "3481",
            adrClass = "9",
            adrPackingGroup = "II",
            sealNumbers = "PL-100"
        ) as GateResult.Success).value

        assertTrue(exp1.hasAdr)
        assertEquals("UN:3481, C:9, P:II", exp1.formatAdrBadge())

        // Duplicate booking detection with second EXPORT sharing BK-778899
        val exp2 = (store.createDelivery(
            reference = "EX-2026-902",
            kind = GateDeliveryKind.EXPORT,
            supplier = "DTA Trans",
            plannedUnits = 1,
            grossWeightKg = 110.0,
            alley = "ML-11",
            notes = "",
            operatorName = "Piotr Goździecki",
            principal = "Global Spedycja",
            bookingRef = "bk-778899"
        ) as GateResult.Success).value
        assertNotNull(exp2)

        store.confirmArrival(exp1.id, "R-01", "Piotr Goździecki")
        val u1 = (store.addUnit(
            deliveryId = exp1.id,
            scannedExternalCode = "0001596257",
            unitType = "Brak",
            lengthCm = 33.0,
            widthCm = 24.0,
            heightCm = 50.0,
            operatorName = "Piotr Goździecki",
            origin = "OBCE",
            packageCount = 1,
            grossWeightKg = 155.0,
            location = "ML-10",
            sealNumber = null
        ) as GateResult.Success).value
        assertEquals("33*24*50 cm", u1.formatDimensionsStar())
        assertEquals("ML-10", u1.location)

        val u2 = (store.addUnit(
            deliveryId = exp1.id,
            scannedExternalCode = "0001596256",
            unitType = "Brak",
            lengthCm = 40.0,
            widthCm = 50.0,
            heightCm = 40.0,
            operatorName = "Piotr Goździecki",
            origin = "OBCE",
            packageCount = 1,
            grossWeightKg = 165.0,
            location = "ML-10",
            sealNumber = "PL-200"
        ) as GateResult.Success).value
        assertEquals("40*50*40 cm", u2.formatDimensionsStar())

        // Update seal on u1
        val sealedU1 = (store.updateUnitSealAndLocation(u1.id, "PL-101", "ML-10", 2, 160.0, "OBCE", "Piotr") as GateResult.Success).value
        assertEquals("PL-101", sealedU1.sealNumber)
        assertEquals(2, sealedU1.packageCount)

        // Relocate delivery and staging units to ML-12
        val relocated = (store.relocateDeliveryAndUnits(exp1.id, "ML-12", true, "Piotr") as GateResult.Success).value
        assertEquals("ML-12", relocated.alley)
        assertTrue(store.listUnits(exp1.id).all { it.location == "ML-12" })

        // C.I.R. validation: IRREGULARITY with < 3 chars must fail
        assertTrue(store.updateDeliveryCir(exp1.id, "IRREGULARITY", "x", "Piotr") is GateResult.Error)
        val cirUpdated = (store.updateDeliveryCir(exp1.id, "OK", "Opakowania nienaruszone", "Piotr") as GateResult.Success).value
        assertEquals("OK", cirUpdated.cirStatus)

        // Categorized photo
        val dir = File(context.filesDir, "gate/photos").apply { mkdirs() }
        val f = File(dir, "truck_cat.jpg").apply { writeText("jpeg") }
        val catPhoto = (store.addDeliveryPhoto(
            exp1.id,
            "gate/photos/truck_cat.jpg",
            "Auto",
            "Piotr",
            com.example.gate.GatePhotoCategory.ON_TRUCK
        ) as GateResult.Success).value
        assertEquals(com.example.gate.GatePhotoCategory.ON_TRUCK, catPhoto.category)
        f.delete()

        // Before admin report: exp1 has 2/2 units -> unreported export alert + duplicate booking alert
        val summaryBefore = com.example.gate.computeGlobalDashboardSummary(
            deliveries = store.listDeliveries(),
            allUnits = store.listAllUnits(),
            dispatches = store.listDispatches()
        )
        assertEquals(1, summaryBefore.duplicateBookingAlerts.size)
        assertEquals(2, summaryBefore.duplicateBookingAlerts.first().occurrences)
        assertEquals(1, summaryBefore.unreportedExportAlerts.size)
        assertEquals(1, summaryBefore.adrDeliveries.size)

        // Send 100% admin report -> clears unreported alert
        val reported = (store.sendDeliveryAdminReport(exp1.id, "Piotr Goździecki", "Komplet na ML-12") as GateResult.Success).value
        assertNotNull(reported.reportSentAt)

        val summaryAfter = com.example.gate.computeGlobalDashboardSummary(
            deliveries = store.listDeliveries(),
            allUnits = store.listAllUnits(),
            dispatches = store.listDispatches()
        )
        assertEquals(0, summaryAfter.unreportedExportAlerts.size)
    }

    @Test
    fun `verify dispatch loading scan verification verdicts and weight tracking`() {
        val d1 = (store.createDelivery("EXP-A", GateDeliveryKind.EXPORT, "Trans A", 3, 450.0, "ML-10", "", null, "Jan") as GateResult.Success).value
        store.confirmArrival(d1.id, "R-01", "Jan")
        store.addUnit(d1.id, "EB-V1", "PALETA", 120.0, 80.0, 140.0, "Jan", grossWeightKg = 150.0, location = "ML-10")
        store.addUnit(d1.id, "EB-V2", "KARTON", 40.0, 50.0, 40.0, "Jan", grossWeightKg = 50.0, location = "ML-10")
        val uBlocked = (store.addUnit(d1.id, "EB-VBLK", "PALETA", null, null, null, "Jan", grossWeightKg = 100.0) as GateResult.Success).value
        store.addUnit(d1.id, "EB-VSTAG", "PALETA", null, null, null, "Jan", grossWeightKg = 90.0)
        store.blockUnit(uBlocked.id, "Uszkodzona paleta", "Jan")

        val d2 = (store.createDelivery("EXP-B", GateDeliveryKind.EXPORT, "Trans B", 1, 200.0, "ML-11", "", null, "Jan") as GateResult.Success).value
        store.confirmArrival(d2.id, "R-02", "Jan")
        store.addUnit(d2.id, "EB-VOTHER", "PALETA", null, null, null, "Jan", grossWeightKg = 200.0)

        val disp1 = (store.createDispatch("WYD-CONT-1", "MSKU-111", "TransPol 1", listOf("EB-V1", "EB-V2"), "Jan") as GateResult.Success).value
        store.createDispatch("WYD-CONT-2", "TIR-222", "TransPol 2", listOf("EB-VOTHER"), "Jan")

        // 1. UNKNOWN_CODE
        val unknown = store.verifyAndLoadForDispatch(disp1.id, "EB-NOPE", "Jan")
        assertEquals(GateDispatchScanVerdict.UNKNOWN_CODE, unknown.verdict)
        assertFalse(unknown.isSuccess)

        // 2. BLOCKED
        val blocked = store.verifyAndLoadForDispatch(disp1.id, "EB-VBLK", "Jan")
        assertEquals(GateDispatchScanVerdict.BLOCKED, blocked.verdict)
        assertFalse(blocked.isSuccess)

        // 3. UNASSIGNED_IN_STAGING
        val staging = store.verifyAndLoadForDispatch(disp1.id, "EB-VSTAG", "Jan")
        assertEquals(GateDispatchScanVerdict.UNASSIGNED_IN_STAGING, staging.verdict)
        assertFalse(staging.isSuccess)

        // 4. WRONG_DISPATCH (belongs to WYD-CONT-2)
        val wrong = store.verifyAndLoadForDispatch(disp1.id, "EB-VOTHER", "Jan")
        assertEquals(GateDispatchScanVerdict.WRONG_DISPATCH, wrong.verdict)
        assertEquals("WYD-CONT-2", wrong.conflictingDispatchRef)
        assertEquals("TIR-222", wrong.conflictingVehicle)
        assertFalse(wrong.isSuccess)

        // 5. LOADED_OK
        val ok1 = store.verifyAndLoadForDispatch(disp1.id, "EB-V1", "Jan")
        assertEquals(GateDispatchScanVerdict.LOADED_OK, ok1.verdict)
        assertTrue(ok1.isSuccess)
        assertEquals(1, ok1.loadedCount)
        assertEquals(2, ok1.totalCount)
        assertEquals(150.0, ok1.loadedWeightKg, 0.01)
        assertEquals(200.0, ok1.totalWeightKg, 0.01)

        // 6. DUPLICATE_LOADED
        val dup = store.verifyAndLoadForDispatch(disp1.id, "EB-V1", "Jan")
        assertEquals(GateDispatchScanVerdict.DUPLICATE_LOADED, dup.verdict)
        assertFalse(dup.isSuccess)
    }

    @Test
    fun `verify cumulative delivery weights assigned shipments database and no-rack container alleys`() {
        assertTrue(GATE_STANDARD_ALLEYS.size >= 10)
        assertTrue(GATE_ALLEY_ZONES.none { it.description.contains("regałow", ignoreCase = true) && !it.description.contains("bez regałów", ignoreCase = true) })
        assertNotNull(findGateAlleyZoneInfo("ml-10"))
        assertNotNull(findGateAlleyZoneInfo("EXP-KONTENER-A"))

        val now = System.currentTimeMillis()
        val delExp = (store.createDelivery(
            reference = "EX-CUM-1",
            kind = GateDeliveryKind.EXPORT,
            supplier = "Export Sped",
            plannedUnits = 3,
            grossWeightKg = 500.0,
            alley = "EXP-KONTENER-A",
            notes = "",
            operatorName = "Piotr",
            bookingRef = "BK-CUM-01"
        ) as GateResult.Success).value
        store.confirmArrival(delExp.id, "R-01", "Piotr")
        store.addUnit(delExp.id, "EB-C1", "PALETA", null, null, null, "Piotr", grossWeightKg = 180.0, location = "EXP-KONTENER-A")
        store.addUnit(delExp.id, "EB-C2", "KARTON", null, null, null, "Piotr", grossWeightKg = 140.0, location = "EXP-KONTENER-A")
        store.addUnit(delExp.id, "EB-C3", "PALETA", null, null, null, "Piotr", grossWeightKg = null, location = "EXP-KONTENER-A")

        val units = store.listUnits(delExp.id)
        val wSummary = computeDeliveryCumulativeWeight(delExp, units)
        assertEquals(3, wSummary.totalUnitsCount)
        assertEquals(2, wSummary.weighedUnitsCount)
        assertEquals(320.0, wSummary.unitsGrossWeightSumKg, 0.01)
        assertEquals(-180.0, wSummary.weightDifferenceKg!!, 0.01)

        // Dispatch 2 of the 3 units, leaving 1 in staging
        val disp = (store.createDispatch("CONT-99", "HLXU-888", "Rhenus Logistics", listOf("EB-C1", "EB-C2"), "Piotr") as GateResult.Success).value
        store.verifyAndLoadForDispatch(disp.id, "EB-C1", "Piotr")

        val assignedDb = computeAssignedShipmentsDatabase(
            deliveries = store.listDeliveries(),
            allUnits = store.listAllUnits(),
            dispatches = store.listDispatches(),
            nowMillis = now
        )
        val linkedRow = assignedDb.firstOrNull { it.delivery.id == delExp.id && it.dispatch?.id == disp.id }
        assertNotNull(linkedRow)
        assertEquals(1, linkedRow!!.assignedUnitsCount)
        assertEquals(1, linkedRow.loadedUnitsCount)
        assertEquals(1, linkedRow.stagingUnitsCount)
        assertEquals(320.0, linkedRow.cumulativeWeightKg!!, 0.01)
        assertTrue(linkedRow.sameWeekDue)

        val remainingStagingRow = assignedDb.firstOrNull { it.delivery.id == delExp.id && it.dispatch == null }
        assertNotNull(remainingStagingRow)
        assertEquals(1, remainingStagingRow!!.stagingUnitsCount)
    }

    @Test
    fun `classifyGateFirestoreError distinguishes anonymous permission denied Google permission denied and transient errors`() {
        val anonDenied = com.example.gate.classifyGateFirestoreError(
            isPermissionDenied = true,
            isAnonymous = true,
            googleEmail = null,
            source = "gate_dispatch_units",
            rawMessage = "PERMISSION_DENIED: Missing or insufficient permissions.",
            retryWaitSec = 10L
        )
        assertTrue(anonDenied.isPermissionDenied)
        assertTrue(anonDenied.requiresGoogleSignIn)
        assertTrue(anonDenied.userMessage.contains("sesji anonimowej"))
        assertTrue(anonDenied.userMessage.contains("połącz konto Google"))

        val googleDenied = com.example.gate.classifyGateFirestoreError(
            isPermissionDenied = true,
            isAnonymous = false,
            googleEmail = "xelnarek2@gmail.com",
            source = "gate_dispatch_units",
            rawMessage = "PERMISSION_DENIED",
            retryWaitSec = 10L
        )
        assertTrue(googleDenied.isPermissionDenied)
        assertFalse(googleDenied.requiresGoogleSignIn)
        assertTrue(googleDenied.userMessage.contains("xelnarek2@gmail.com"))

        val transientNet = com.example.gate.classifyGateFirestoreError(
            isPermissionDenied = false,
            isAnonymous = true,
            googleEmail = null,
            source = "gate_deliveries",
            rawMessage = "UNAVAILABLE: Unable to resolve host",
            retryWaitSec = 5L
        )
        assertFalse(transientNet.isPermissionDenied)
        assertFalse(transientNet.requiresGoogleSignIn)
        assertTrue(transientNet.userMessage.contains("ponawiam za 5s"))

        val defaultRealtime = com.example.gate.GateRealtimeUpdate(isConnected = false, source = "gate_units")
        assertTrue(defaultRealtime.dataChanged)
        assertFalse(defaultRealtime.isPermissionDenied)
        assertFalse(defaultRealtime.requiresGoogleSignIn)
    }
    @Test
    fun `concurrent check ins from separate store instances cannot register the same normalized plate twice`() {
        val secondStore = GateStore(context)
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)

        try {
            val first = executor.submit<GateResult<GateTransportVisit>> {
                ready.countDown()
                check(start.await(5, TimeUnit.SECONDS))
                store.checkInTransport(
                    licensePlate = "DW 77777",
                    carrier = "Carrier A",
                    operatorName = "Operator A"
                )
            }
            val second = executor.submit<GateResult<GateTransportVisit>> {
                ready.countDown()
                check(start.await(5, TimeUnit.SECONDS))
                secondStore.checkInTransport(
                    licensePlate = "DW-77777",
                    carrier = "Carrier B",
                    operatorName = "Operator B"
                )
            }

            assertTrue("Both concurrent check-in tasks should be ready", ready.await(5, TimeUnit.SECONDS))
            start.countDown()

            val results = listOf(
                first.get(10, TimeUnit.SECONDS),
                second.get(10, TimeUnit.SECONDS)
            )
            assertEquals("Exactly one concurrent check-in must be accepted", 1, results.count { it is GateResult.Success<*> })
            assertEquals("Only one active transport with this normalized plate may exist", 1, store.listTransports().count {
                isGateTransportOnSite(it.status) && normalizeGateLicensePlate(it.licensePlate) == "DW77777"
            })
        } finally {
            start.countDown()
            executor.shutdownNow()
            secondStore.close()
        }
    }

    @Test
    fun `closed delayed delivery does not trigger active ALERTY badge while open delayed delivery does`() {
        val pastPlannedAt = System.currentTimeMillis() - 3_600_000L
        val created = store.createDelivery(
            reference = "DELAYED-HIST-01",
            kind = GateDeliveryKind.IMPORT,
            supplier = "Kierowca Test",
            plannedUnits = 1,
            grossWeightKg = 100.0,
            alley = "AL-01",
            notes = "",
            plannedAt = pastPlannedAt,
            operatorName = "Lobo x"
        )
        assertTrue(created is GateResult.Success)
        val delivery = (created as GateResult.Success).value

        val arrived = store.confirmArrival(delivery.id, "R-01", "Lobo x")
        assertTrue(arrived is GateResult.Success)
        assertEquals(GateSlaStatus.DELAYED, computeDeliveryTimeliness((arrived as GateResult.Success).value).status)
        assertEquals("Open late delivery must increment live ALERTY counter", 1, store.getStats().delayedDeliveries)

        val closed = store.closeDelivery(delivery.id, "Lobo x")
        assertTrue(closed is GateResult.Success)

        val statsAfterClose = store.getStats()
        assertEquals(0, statsAfterClose.openDeliveries)
        assertEquals("Closed historical late delivery must not stay in active header ALERTY", 0, statsAfterClose.delayedDeliveries)
        assertEquals("Historical KPI on-time percent must still reflect late closed arrival", 0, store.getKpiMetrics().onTimePercent)
    }

    @Test
    fun `mergeRemote with allowPrune removes remotely deleted rows while protecting pending outbox records`() {
        val now = System.currentTimeMillis()
        // 1. Offline local delivery not yet synced -> protected in gate_sync_outbox
        val localDel = (store.createDelivery("LOCAL-PENDING", GateDeliveryKind.EXPORT, "Sup", 1, 10.0, "AL-01", "", null, "Piotr") as GateResult.Success).value

        // 2. Confirmed remote delivery + unit + dispatch + transport previously merged into SQLite
        val remoteDel = GateDelivery(
            id = "del-remote-1",
            reference = "REM-01",
            kind = GateDeliveryKind.EXPORT,
            supplier = "DHL",
            plannedUnits = 1,
            grossWeightKg = 50.0,
            alley = "AL-02",
            notes = "",
            createdAt = now - 10_000L,
            updatedAt = now - 5_000L
        )
        val remoteUnit = GateUnit(
            id = "unit-remote-1",
            deliveryId = remoteDel.id,
            externalCode = "EB-REM-1",
            unitType = "PALETA",
            lengthCm = null,
            widthCm = null,
            heightCm = null,
            state = GateUnitState.ASSIGNED_TO_LOAD,
            dispatchId = "disp-remote-1",
            createdAt = now - 9_000L,
            updatedAt = now - 5_000L
        )
        val remoteDispatch = com.example.gate.GateDispatch(
            id = "disp-remote-1",
            reference = "DISP-REM-1",
            vehicle = "DW-99999",
            carrier = "DHL",
            createdAt = now - 8_000L,
            unitCount = 1,
            loadedCount = 0,
            updatedAt = now - 5_000L
        )
        val remoteLink = Triple<String, String, Long?>(
            remoteDispatch.id,
            remoteUnit.id,
            null
        )
        val remoteTransport = GateTransportVisit(
            id = "tr-remote-1",
            licensePlate = "DW 12345",
            carrier = "DHL",
            checkInTime = now - 7_000L,
            updatedAt = now - 5_000L
        )

        assertTrue(store.mergeRemoteDeliveries(listOf(remoteDel), allowPrune = false))
        assertTrue(store.mergeRemoteUnits(listOf(remoteUnit), allowPrune = false))
        assertTrue(store.mergeRemoteDispatches(listOf(remoteDispatch), allowPrune = false))
        assertTrue(store.mergeRemoteDispatchUnits(listOf(remoteLink), allowPrune = false))
        assertTrue(store.mergeRemoteTransports(listOf(remoteTransport), allowPrune = false))

        assertTrue(store.listDeliveries().any { it.id == remoteDel.id })
        assertTrue(store.listDispatches().any { it.id == remoteDispatch.id })
        assertTrue(store.listTransports().any { it.id == remoteTransport.id })

        // 3. Remote deletes dispatch link, dispatch, unit, delivery, and transport -> allowPrune = true on empty remote lists
        assertTrue(store.mergeRemoteDispatchUnits(emptyList(), allowPrune = true))
        assertTrue(store.mergeRemoteDispatches(emptyList(), allowPrune = true))
        assertTrue(store.mergeRemoteUnits(emptyList(), allowPrune = true))
        assertTrue(store.mergeRemoteDeliveries(emptyList(), allowPrune = true))
        assertTrue(store.mergeRemoteTransports(emptyList(), allowPrune = true))

        assertFalse("Deleted remote dispatch link must be removed", store.listDispatchUnits(remoteDispatch.id).any())
        assertFalse("Deleted remote dispatch must be removed", store.listDispatches().any { it.id == remoteDispatch.id })
        assertFalse("Deleted remote unit must be removed", store.listAllUnits().any { it.id == remoteUnit.id })
        assertFalse("Deleted remote delivery must be removed", store.listDeliveries().any { it.id == remoteDel.id })
        assertFalse("Deleted remote transport must be removed", store.listTransports().any { it.id == remoteTransport.id })
        assertTrue("Offline pending delivery in gate_sync_outbox must remain protected", store.listDeliveries().any { it.id == localDel.id })
    }

    @Test
    fun `GateWebFacade create_delivery update_delivery_dossier and create_dispatch honor web payload aliases`() {
        if (!FirebaseAppBootstrap.initialize(context) && com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
            com.google.firebase.FirebaseApp.initializeApp(
                context,
                com.google.firebase.FirebaseOptions.Builder()
                    .setApplicationId("1:145518545798:android:402171429ead1dacc13a07")
                    .setApiKey("test-api-key")
                    .setProjectId("gen-lang-client-0133869074")
                    .build()
            )
        }
        val facade = com.example.gate.GateWebFacade(
            context = context,
            store = store,
            syncRepository = com.example.gate.GateCloudSyncRepository(context),
            operatorNameProvider = { "Piotr" },
            isAdminProvider = { true },
            onAfterGateMutation = { _, _ -> }
        )

        val createRes = facade.executeGateAction(
            "create_delivery",
            org.json.JSONObject()
                .put("reference", "WEB-DEL-01")
                .put("kind", "EXPORT")
                .put("supplier", "Partner Web")
                .put("plannedUnits", 2)
                .put("alley", "ML-10")
                .put("unCode", "UN3481")
                .put("adrClass", "9")
                .put("packingGroup", "II")
                .put("cirStatus", "OK")
        )
        assertTrue(createRes.message, createRes.ok)
        val delId = createRes.dataJson!!.getString("id")
        val created = store.getDeliveryById(delId)!!
        assertEquals("3481", created.adrUnCode)
        assertEquals("II", created.adrPackingGroup)
        assertEquals("OK", created.cirStatus)

        val updateRes = facade.executeGateAction(
            "update_delivery_dossier",
            org.json.JSONObject()
                .put("deliveryId", delId)
                .put("supplier", "Partner Web Zaktualizowany")
                .put("plannedUnits", 3)
                .put("alley", "B-02")
                .put("unCode", "1263")
                .put("adrClass", "3")
                .put("packingGroup", "I")
                .put("cirStatus", "IRREGULARITY")
                .put("notes", "Uszkodzona folia kontenera")
        )
        assertTrue(updateRes.message, updateRes.ok)
        val updated = store.getDeliveryById(delId)!!
        assertEquals("B-02", updated.alley)
        assertEquals("1263", updated.adrUnCode)
        assertEquals("I", updated.adrPackingGroup)
        assertEquals("IRREGULARITY", updated.cirStatus)

        assertTrue(store.confirmArrival(delId, "R-01", "Piotr") is GateResult.Success)
        assertTrue(store.addUnit(delId, "EB-WEB-01", "PALETA", 120.0, 80.0, 140.0, "Piotr") is GateResult.Success)

        val dispRes = facade.executeGateAction(
            "create_dispatch",
            org.json.JSONObject()
                .put("reference", "WEB-TIR-01")
                .put("vehicle", "DW-55555")
                .put("carrier", "DHL")
                .put("codesText", "EB-WEB-01")
                .put("startHour", 10)
        )
        assertTrue(dispRes.message, dispRes.ok)
        val disp = store.listDispatches().first { it.reference == "WEB-TIR-01" }
        assertNotNull(disp.slotStartTime)
        assertNotNull(disp.slotEndTime)
    }

    @Test
    fun `verify deleteUnit deleteDelivery deleteDispatch and deleteTransport with cascade and outbox safety`() {
        val now = System.currentTimeMillis()
        val delRes = store.createDelivery("AWZ-DEL-01", GateDeliveryKind.IMPORT, "Dostawca Del", 2, 200.0, "AL-01", "", now, "Operator")
        assertTrue(delRes is GateResult.Success)
        val delivery = (delRes as GateResult.Success).value

        store.confirmArrival(delivery.id, "R-01", "Operator")
        val u1 = (store.addUnit(delivery.id, "EB-D1", "PALETA", null, null, null, "Operator") as GateResult.Success).value
        val u2 = (store.addUnit(delivery.id, "EB-D2", "PALETA", null, null, null, "Operator") as GateResult.Success).value

        // Create photo
        val dir = File(context.filesDir, "gate/photos").apply { mkdirs() }
        val pFile = File(dir, "del_test.jpg").apply { writeText("photo-bytes") }
        val photo = (store.addDeliveryPhoto(delivery.id, "gate/photos/del_test.jpg", "Paleta D1", "Operator") as GateResult.Success).value

        // Create dispatch with u1 and u2
        val dispRes = store.createDispatch("WYD-DEL-01", "DW-11111", "DPD", listOf("EB-D1", "EB-D2"), "Operator")
        assertTrue(dispRes is GateResult.Success)
        val dispatch = (dispRes as GateResult.Success).value
        assertEquals(2, dispatch.unitCount)

        // Load u1
        assertTrue(store.verifyAndLoadForDispatch(dispatch.id, "EB-D1", "Operator").isSuccess)

        // Check in transport linked to delivery and dispatch
        val transRes = store.checkInTransport(
            licensePlate = "DW 11111",
            carrier = "DPD",
            referenceNumber = "REF-T1",
            deliveryId = delivery.id,
            dispatchId = dispatch.id,
            notes = "Test transport",
            operatorName = "Operator"
        )
        assertTrue(transRes is GateResult.Success)
        val transport = (transRes as GateResult.Success).value

        // 1. Cannot delete assigned/loaded unit without allowForce
        val delUnitNoForce = store.deleteUnit(u1.id, allowForce = false, operatorName = "Operator")
        assertTrue(delUnitNoForce is GateResult.Error)

        // 2. Force delete u1 removes it from dispatch and recalculates dispatch counts
        val delUnitForce = store.deleteUnit(u1.id, allowForce = true, operatorName = "Operator")
        assertTrue(delUnitForce is GateResult.Success)
        assertNull(store.getUnitById(u1.id))
        val dispAfterUnitDel = store.getDispatchById(dispatch.id)!!
        assertEquals(1, dispAfterUnitDel.unitCount)
        assertEquals(0, dispAfterUnitDel.loadedCount)
        assertTrue(store.listPendingOutbox(50).any { it.entityType == GateStore.ENTITY_UNIT && it.entityId == u1.id && it.operation == GateStore.OP_DELETE })

        // 3. Delete dispatch restores remaining u2 to IN_STAGING and unlinks transport
        val delDispRes = store.deleteDispatch(dispatch.id, operatorName = "Operator")
        assertTrue(delDispRes is GateResult.Success)
        val dispSummary = (delDispRes as GateResult.Success).value
        assertEquals(1, dispSummary.restoredUnitsCount)
        assertNull(store.getDispatchById(dispatch.id))
        val u2Restored = store.getUnitById(u2.id)!!
        assertEquals(GateUnitState.IN_STAGING, u2Restored.state)
        assertNull(u2Restored.dispatchId)
        val transAfterDispDel = store.listTransports().first { it.id == transport.id }
        assertNull(transAfterDispDel.dispatchId)
        assertEquals(delivery.id, transAfterDispDel.deliveryId)

        // 4. Delete transport
        val delTransRes = store.deleteTransport(transport.id, operatorName = "Operator")
        assertTrue(delTransRes is GateResult.Success)
        assertTrue(store.listTransports().none { it.id == transport.id })
        assertTrue(store.listPendingOutbox(50).any { it.entityType == GateStore.ENTITY_TRANSPORT && it.entityId == transport.id && it.operation == GateStore.OP_DELETE })

        // 5. Delete delivery cascades to remaining units, photos, and queues delete ops
        val delDelivRes = store.deleteDelivery(delivery.id, operatorName = "Operator")
        assertTrue(delDelivRes is GateResult.Success)
        val delSummary = (delDelivRes as GateResult.Success).value
        assertEquals(1, delSummary.deletedUnitsCount) // u2
        assertEquals(1, delSummary.deletedPhotos.size)
        assertEquals(photo.id, delSummary.deletedPhotos.first().id)
        assertNull(store.getDeliveryById(delivery.id))
        assertNull(store.getUnitById(u2.id))
        assertTrue(store.listDeliveryPhotos(delivery.id).isEmpty())
        assertTrue(store.listPendingOutbox(50).any { it.entityType == GateStore.ENTITY_DELIVERY && it.entityId == delivery.id && it.operation == GateStore.OP_DELETE })
        pFile.delete()
    }

    @Test
    fun `verify clearAuditLog and wipeAllGateData complete database reset`() {
        // Create delivery, unit, dispatch, transport, and audit events
        val d = (store.createDelivery("AWZ-WIPE", GateDeliveryKind.EXPORT, "TransWipe", 1, 100.0, "AL-05", "", null, "Admin") as GateResult.Success).value
        store.confirmArrival(d.id, "R-02", "Admin")
        val u = (store.addUnit(d.id, "EB-W1", "PALETA", null, null, null, "Admin") as GateResult.Success).value
        val disp = (store.createDispatch("WYD-WIPE", "WA-77777", "DHL", listOf("EB-W1"), "Admin") as GateResult.Success).value
        val tr = (store.checkInTransport("WA 77777", "DHL", "WIPE-REF", d.id, disp.id, "", "Admin") as GateResult.Success).value

        // Check audit log has items
        val auditBefore = store.listAudit()
        assertTrue(auditBefore.isNotEmpty())

        // 1. Clear audit log only with queueCloudDeletes = false
        val clearedAuditIds = store.clearAuditLog(queueCloudDeletes = false)
        assertTrue(clearedAuditIds.isNotEmpty())
        assertTrue(store.listAudit().isEmpty())
        // Deliveries and units still intact
        assertEquals(1, store.listDeliveries().size)
        assertEquals(1, store.listAllUnits().size)

        // Remote merge with allowPrune on audit
        val mockAudit = com.example.gate.GateAuditEvent("aud-1", "d1", "EB-W1", "UNIT_ADDED", "Dodano", System.currentTimeMillis())
        assertTrue(store.mergeRemoteAudit(listOf(mockAudit), allowPrune = false))
        assertEquals(1, store.listAudit().size)
        assertTrue(store.mergeRemoteAudit(emptyList(), allowPrune = true))
        assertEquals(0, store.listAudit().size)

        // 2. Wipe All Gate Data with queueCloudDeletes = false
        val wipeSummaryNoQueue = store.wipeAllGateData(queueCloudDeletes = false)
        assertEquals(1, wipeSummaryNoQueue.deliveriesCount)
        assertEquals(1, wipeSummaryNoQueue.unitsCount)
        assertEquals(1, wipeSummaryNoQueue.dispatchesCount)
        assertEquals(1, wipeSummaryNoQueue.transportsCount)

        // All Gate collections in SQLite must now be empty
        assertEquals(0, store.listDeliveries().size)
        assertEquals(0, store.listAllUnits().size)
        assertEquals(0, store.listDispatches().size)
        assertEquals(0, store.listTransports().size)
        assertEquals(0, store.listAudit().size)
        assertEquals(0, store.countPendingOutbox())

        // 3. Test wipeAllGateData with queueCloudDeletes = true (offline queueing for Firestore sync)
        val d2 = (store.createDelivery("AWZ-WIPE-2", GateDeliveryKind.IMPORT, "Trans2", 1, null, "AL-01", "", null, "Admin") as GateResult.Success).value
        store.confirmArrival(d2.id, "R-01", "Admin")
        store.addUnit(d2.id, "EB-W2", "KARTON", null, null, null, "Admin")
        val wipeSummaryQueued = store.wipeAllGateData(queueCloudDeletes = true)
        assertEquals(1, wipeSummaryQueued.deliveriesCount)
        assertEquals(1, wipeSummaryQueued.unitsCount)
        assertTrue(store.countPendingOutbox() >= 2)
        val pendingOutbox = store.listPendingOutbox(100)
        assertTrue(pendingOutbox.any { it.entityType == GateStore.ENTITY_DELIVERY && it.operation == GateStore.OP_DELETE })
        assertTrue(pendingOutbox.any { it.entityType == GateStore.ENTITY_UNIT && it.operation == GateStore.OP_DELETE })
    }

    @Test
    fun `verify bidirectional auto-linking and GateWorkSegment helpers`() {
        val del1 = (store.createDelivery(
            reference = "EXP-AUTO-01",
            kind = GateDeliveryKind.EXPORT,
            supplier = "Raben",
            plannedUnits = 2,
            grossWeightKg = 500.0,
            alley = "ML-10",
            notes = "",
            plannedAt = null,
            operatorName = "Admin",
            bookingRef = "BK-9001"
        ) as GateResult.Success).value
        assertEquals(GateWorkSegment.PENDING, com.example.gate.deliveryWorkSegment(del1))

        // Check in transport with matching bookingRef (without explicit deliveryId yet)
        val tr1 = (store.checkInTransport(
            licensePlate = "PO 88990",
            carrier = "Raben",
            referenceNumber = "BK-9001",
            deliveryId = null,
            dispatchId = null,
            notes = "Czeka przed szlabanem",
            operatorName = "Admin"
        ) as GateResult.Success).value
        assertEquals(GateWorkSegment.PENDING, com.example.gate.transportWorkSegment(tr1))
        assertEquals(del1.id, com.example.gate.findSuggestedDeliveryForTransport(tr1.referenceNumber, tr1.carrier, listOf(del1))?.id)

        // 1. Confirming arrival on Delivery auto-links & advances matching CHECKED_IN transport to AT_RAMP
        val confirmedDel1 = (store.confirmArrival(del1.id, "R-04", "Admin") as GateResult.Success).value
        assertEquals(GateWorkSegment.RECEIVED, com.example.gate.deliveryWorkSegment(confirmedDel1))
        val tr1After = store.listTransports().first { it.id == tr1.id }
        assertEquals(GateTransportStatus.AT_RAMP, tr1After.status)
        assertEquals(del1.id, tr1After.deliveryId)
        assertEquals("R-04", com.example.gate.extractRampFromTransportNotes(tr1After.notes))
        assertEquals(GateWorkSegment.RECEIVED, com.example.gate.transportWorkSegment(tr1After))

        // 2. Assigning transport to ramp auto-confirms unarrived Delivery and populates open Dispatch ramp
        val del2 = (store.createDelivery(
            reference = "EXP-AUTO-02",
            kind = GateDeliveryKind.EXPORT,
            supplier = "Kuehne",
            plannedUnits = 1,
            grossWeightKg = 300.0,
            alley = "ML-11",
            notes = "",
            plannedAt = null,
            operatorName = "Admin"
        ) as GateResult.Success).value
        store.confirmArrival(del1.id, "R-04", "Admin")
        val unit1 = (store.addUnit(del1.id, "EB-AUTO-U1", "PALETA", null, null, null, "Admin") as GateResult.Success).value
        val disp1 = (store.createDispatch(
            reference = "WYD-AUTO-01",
            vehicle = "DW 77441",
            carrier = "Kuehne",
            scannedCodes = listOf(unit1.externalCode),
            operatorName = "Admin"
        ) as GateResult.Success).value
        assertEquals(GateWorkSegment.PENDING, com.example.gate.dispatchWorkSegment(disp1))

        val tr2 = (store.checkInTransport(
            licensePlate = "DW-77441",
            carrier = "Kuehne",
            referenceNumber = "EXP-AUTO-02",
            deliveryId = del2.id,
            dispatchId = disp1.id,
            notes = "",
            operatorName = "Admin"
        ) as GateResult.Success).value
        assertEquals(disp1.id, com.example.gate.findSuggestedDispatchForTransport(tr2.licensePlate, tr2.referenceNumber, tr2.carrier, listOf(disp1))?.id)

        val assignedTr2 = (store.assignTransportToRamp(tr2.id, "R-02", del2.id, "Admin") as GateResult.Success).value
        assertEquals(GateTransportStatus.AT_RAMP, assignedTr2.status)
        val del2After = store.getDeliveryById(del2.id)!!
        assertEquals("R-02", del2After.ramp)
        assertNotNull(del2After.arrivedAt)
        val disp1After = store.getDispatchById(disp1.id)!!
        assertEquals("R-02", disp1After.ramp)

        // 3. Load dispatch -> RECEIVED, complete dispatch -> ARCHIVE, checkout transport -> ARCHIVE, close delivery -> ARCHIVE
        assertTrue(store.verifyAndLoadForDispatch(disp1.id, unit1.externalCode, "Admin").isSuccess)
        assertEquals(GateWorkSegment.RECEIVED, com.example.gate.dispatchWorkSegment(store.getDispatchById(disp1.id)!!))
        assertTrue(store.completeDispatch(disp1.id, "Admin") is GateResult.Success)
        assertEquals(GateWorkSegment.ARCHIVE, com.example.gate.dispatchWorkSegment(store.getDispatchById(disp1.id)!!))
        assertTrue(store.checkOutTransport(tr2.id, "Admin") is GateResult.Success)
        assertEquals(GateWorkSegment.ARCHIVE, com.example.gate.transportWorkSegment(store.listTransports().first { it.id == tr2.id }))
        assertTrue(store.closeDelivery(del1.id, "Admin") is GateResult.Success)
        assertEquals(GateWorkSegment.ARCHIVE, com.example.gate.deliveryWorkSegment(store.getDeliveryById(del1.id)!!))
    }

    @Test
    fun `createDelivery and createDispatch auto-link already checked-in or at-ramp transport with outbox sync`() {
        // 1. Truck checks in BEFORE delivery (awizacja) or dispatch exists
        val preTransport = (store.checkInTransport(
            licensePlate = "GD 9102A",
            carrier = "Baltic Carrier",
            referenceNumber = "HBL-PKG-77",
            deliveryId = null,
            dispatchId = null,
            notes = "Czeka przed bramą",
            operatorName = "Gate"
        ) as GateResult.Success).value
        store.assignTransportToRamp(preTransport.id, "R-06", null, "Gate")

        // Drain initial outbox so we can assert fresh outbox coalescing on auto-link
        store.listPendingOutbox(100).forEach { store.markOutboxDone(it.id) }

        // 2. Create delivery matching HBL-PKG-77 -> auto-links transport & inherits AT_RAMP R-06 arrival
        val del = (store.createDelivery(
            reference = "EX-PKG-100",
            kind = GateDeliveryKind.EXPORT,
            supplier = "Baltic Supplier",
            plannedUnits = 1,
            grossWeightKg = 250.0,
            alley = "ML-10",
            notes = "",
            operatorName = "Admin",
            fileHbl = "HBL-PKG-77"
        ) as GateResult.Success).value

        assertEquals("R-06", del.ramp)
        assertNotNull("Delivery must inherit arrivalAt from already AT_RAMP transport", del.arrivedAt)
        val linkedTrAfterDel = store.listTransports().first { it.id == preTransport.id }
        assertEquals(del.id, linkedTrAfterDel.deliveryId)

        val outboxAfterDel = store.listPendingOutbox(100)
        assertTrue(outboxAfterDel.any { it.entityType == GateStore.ENTITY_DELIVERY && it.entityId == del.id })
        assertTrue(outboxAfterDel.any { it.entityType == GateStore.ENTITY_TRANSPORT && it.entityId == preTransport.id })

        // Add pallet unit and create dispatch with matching plate "GD-9102A" (no explicit ramp)
        val unit = (store.addUnit(del.id, "EB-PKG-01", "PALETA", 120.0, 80.0, 100.0, "Admin", grossWeightKg = 250.0) as GateResult.Success).value
        store.listPendingOutbox(100).forEach { store.markOutboxDone(it.id) }

        val disp = (store.createDispatch(
            reference = "WYD-PKG-100",
            vehicle = "GD-9102A",
            carrier = "",
            scannedCodes = listOf(unit.externalCode),
            operatorName = "Admin"
        ) as GateResult.Success).value

        assertEquals("R-06", disp.ramp)
        assertEquals("Baltic Carrier", disp.carrier)
        val linkedTrAfterDisp = store.listTransports().first { it.id == preTransport.id }
        assertEquals(del.id, linkedTrAfterDisp.deliveryId)
        assertEquals(disp.id, linkedTrAfterDisp.dispatchId)
        assertTrue(store.listPendingOutbox(100).any { it.entityType == GateStore.ENTITY_TRANSPORT && it.entityId == preTransport.id })

        // Pure package resolvers from all 3 entry points must show 3/3 fully connected package
        val deliveries = store.listDeliveries()
        val dispatches = store.listDispatches()
        val transports = store.listTransports()
        val allUnits = store.listAllUnits()

        val pkgFromDel = com.example.gate.resolvePackageForDelivery(del, deliveries, allUnits, dispatches, transports)
        val pkgFromDisp = com.example.gate.resolvePackageForDispatch(disp, deliveries, allUnits, dispatches, transports)
        val pkgFromTr = com.example.gate.resolvePackageForTransport(linkedTrAfterDisp, deliveries, allUnits, dispatches, transports)

        assertTrue(pkgFromDel.isFullyConnected)
        assertEquals(3, pkgFromDel.linkedNodesCount)
        assertFalse(pkgFromDel.isDeliverySuggestedOnly)
        assertFalse(pkgFromDel.isDispatchSuggestedOnly)
        assertEquals("R-06", pkgFromDel.effectiveRamp)
        assertEquals(disp.id, pkgFromDel.dispatch?.id)
        assertEquals(preTransport.id, pkgFromDel.transport?.id)

        assertTrue(pkgFromDisp.isFullyConnected)
        assertEquals(del.id, pkgFromDisp.primaryDelivery?.id)
        assertEquals(preTransport.id, pkgFromDisp.transport?.id)

        assertTrue(pkgFromTr.isFullyConnected)
        assertEquals(del.id, pkgFromTr.primaryDelivery?.id)
        assertEquals(disp.id, pkgFromTr.dispatch?.id)
    }

    @Test
    fun `checkInTransport resolves transitive Delivery and Dispatch links via shared units and syncs ramps`() {
        val del = (store.createDelivery(
            reference = "IMP-TRANS-1",
            kind = GateDeliveryKind.IMPORT,
            supplier = "Nordic",
            plannedUnits = 1,
            grossWeightKg = 180.0,
            alley = "AL-01",
            notes = "",
            operatorName = "Admin",
            fileHbl = "HBL-TRANS-9"
        ) as GateResult.Success).value
        store.confirmArrival(del.id, "R-03", "Admin")
        val u1 = (store.addUnit(del.id, "EB-TR-1", "PALETA", null, null, null, "Admin", grossWeightKg = 180.0) as GateResult.Success).value
        val disp = (store.createDispatch(
            reference = "WYD-TRANS-1",
            vehicle = "KR 5544C",
            carrier = "Nordic Freight",
            scannedCodes = listOf(u1.externalCode),
            operatorName = "Admin"
        ) as GateResult.Success).value

        // Truck checks in providing ONLY plate matching Dispatch -> should transitively resolve Delivery too!
        val checkedIn = (store.checkInTransport(
            licensePlate = "KR-5544C",
            carrier = "Nordic Freight",
            referenceNumber = "",
            deliveryId = null,
            dispatchId = null,
            notes = "",
            operatorName = "Gate"
        ) as GateResult.Success).value

        assertEquals(disp.id, checkedIn.dispatchId)
        assertEquals(del.id, checkedIn.deliveryId)
        assertEquals("WYD-TRANS-1", checkedIn.referenceNumber)

        // Linking a CHECKED_IN transport to a delivery that is already at R-03 advances transport to AT_RAMP R-03
        val standaloneTr = (store.checkInTransport(
            licensePlate = "WA 1010X",
            carrier = "Standalone",
            referenceNumber = "",
            operatorName = "Gate"
        ) as GateResult.Success).value
        val linkedStandalone = (store.linkTransportEntities(standaloneTr.id, del.id, disp.id, "Gate") as GateResult.Success).value
        assertEquals(GateTransportStatus.AT_RAMP, linkedStandalone.status)
        assertEquals("R-03", com.example.gate.extractRampFromTransportNotes(linkedStandalone.notes))
        assertEquals("R-03", store.getDispatchById(disp.id)?.ramp)
    }

    @Test
    fun `resolvePackage exposes suggested links when FKs are missing and confirms permanently`() {
        val del = (store.createDelivery(
            reference = "EXP-SUG-1",
            kind = GateDeliveryKind.EXPORT,
            supplier = "Partner",
            plannedUnits = 1,
            grossWeightKg = 100.0,
            alley = "ML-10",
            notes = "",
            operatorName = "Admin"
        ) as GateResult.Success).value
        store.confirmArrival(del.id, "R-05", "Admin")
        store.addUnit(del.id, "EB-SUG-1", "PALETA", null, null, null, "Admin")
        val disp = (store.createDispatch(
            reference = "WYD-SUG-1",
            vehicle = "PO 1122K",
            carrier = "Partner",
            scannedCodes = listOf("EB-SUG-1"),
            operatorName = "Admin"
        ) as GateResult.Success).value

        // Unlinked transport with plate "PO1122K" (no FK columns populated)
        val unlinkedTr = GateTransportVisit(
            id = "tr-sug-1",
            licensePlate = "PO1122K",
            carrier = "Partner",
            referenceNumber = "",
            status = GateTransportStatus.CHECKED_IN,
            checkInTime = System.currentTimeMillis()
        )
        val pkg = com.example.gate.resolvePackageForTransport(
            visit = unlinkedTr,
            deliveries = listOf(del),
            allUnits = store.listAllUnits(),
            dispatches = listOf(disp),
            transports = listOf(unlinkedTr)
        )
        assertEquals(disp.id, pkg.dispatch?.id)
        assertEquals(del.id, pkg.primaryDelivery?.id)
        assertTrue(pkg.isDispatchSuggestedOnly)
        assertTrue(pkg.isDeliverySuggestedOnly)
    }

    @Test
    fun `GateDateFormatters format and parse dates safely without null assertions`() {
        val ms = requireNotNull(com.example.gate.parseGatePlannedDateMillis("21.12.2026 14:35"))
        assertEquals("2026-12-21", com.example.gate.formatGateIsoDate(ms))
        assertEquals("14:35", com.example.gate.formatGateTime24(ms))
        assertEquals("21.12.2026", com.example.gate.formatGateDayLabel(java.util.Date(ms)))
        assertTrue(com.example.gate.formatGateDayWithWeekday(java.util.Date(ms)).startsWith("21.12.2026"))
        assertNull(com.example.gate.parseGatePlannedDateMillis("   "))
        assertNull(com.example.gate.parseGatePlannedDateMillis("99.99.2026"))
    }

    @Test
    fun `delivery priority container and cutOffAt persist across create dossier update and v7 to v8 migration`() {
        val cutOff = System.currentTimeMillis() + 90L * 60_000L
        val created = (store.createDelivery(
            reference = "EXP-LOG-8",
            kind = GateDeliveryKind.EXPORT,
            supplier = "MSC Carrier",
            plannedUnits = 12,
            grossWeightKg = 2400.0,
            alley = "EXP-KONTENER-A",
            notes = "Pilny kontener",
            operatorName = "Biuro",
            priority = com.example.gate.GateDeliveryPriority.URGENT,
            containerType = "40'HC",
            containerNumber = "  mscu 1234567  ",
            cutOffAt = cutOff
        ) as GateResult.Success).value

        val loaded = requireNotNull(store.getDeliveryById(created.id))
        assertEquals(com.example.gate.GateDeliveryPriority.URGENT, loaded.priority)
        assertEquals("40'HC", loaded.containerType)
        assertEquals("MSCU 1234567", loaded.containerNumber)
        assertEquals(cutOff, loaded.cutOffAt)

        val updated = (store.updateDeliveryDossier(
            deliveryId = loaded.id,
            principal = "Klient A",
            bookingRef = "BK-8",
            fileHbl = "HBL-8",
            shipper = "S",
            consignee = "C",
            etd = "2026-12-30",
            originKind = "PIERWOTNE",
            sealNumbers = "PL123",
            supplier = "MSC Carrier",
            plannedUnits = 14,
            grossWeightKg = 2600.0,
            notes = "Zmiana na HIGH",
            operatorName = "Kierownik",
            priority = com.example.gate.GateDeliveryPriority.HIGH,
            containerType = "TIR",
            containerNumber = "dw-99887",
            cutOffAt = null,
            updateLogisticsFields = true
        ) as GateResult.Success).value
        assertEquals(com.example.gate.GateDeliveryPriority.HIGH, updated.priority)
        assertEquals("TIR", updated.containerType)
        assertEquals("DW-99887", updated.containerNumber)
        assertNull(updated.cutOffAt)

        // Verify v7 -> v8 additive upgrade preserves legacy delivery with safe defaults
        store.close()
        val db = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(
            context.getDatabasePath("gate_v7_test.db"),
            null
        )
        try {
            db.execSQL(
                """CREATE TABLE gate_deliveries(
                    id TEXT PRIMARY KEY NOT NULL, reference TEXT NOT NULL, kind TEXT NOT NULL,
                    supplier TEXT NOT NULL, planned_units INTEGER NOT NULL, gross_weight_kg REAL,
                    alley TEXT NOT NULL, notes TEXT NOT NULL, created_at INTEGER NOT NULL, closed_at INTEGER,
                    ramp TEXT, arrival_at INTEGER, planned_at INTEGER, slot_start_time INTEGER, slot_end_time INTEGER,
                    updated_at INTEGER NOT NULL DEFAULT 0, principal TEXT NOT NULL DEFAULT '',
                    booking_ref TEXT NOT NULL DEFAULT '', file_hbl TEXT NOT NULL DEFAULT '',
                    shipper TEXT NOT NULL DEFAULT '', consignee TEXT NOT NULL DEFAULT '', etd TEXT NOT NULL DEFAULT '',
                    origin_kind TEXT NOT NULL DEFAULT 'PIERWOTNE', adr_un_code TEXT, adr_class TEXT,
                    adr_packing_group TEXT, adr_notes TEXT NOT NULL DEFAULT '', seal_numbers TEXT NOT NULL DEFAULT '',
                    cir_status TEXT, cir_notes TEXT NOT NULL DEFAULT '', report_sent_at INTEGER, report_sent_by TEXT
                )"""
            )
            db.execSQL(
                "INSERT INTO gate_deliveries(id,reference,kind,supplier,planned_units,alley,notes,created_at,updated_at) " +
                    "VALUES('legacy-1','LEG-01','IMPORT','Sup',2,'AL-01','',1000,1000)"
            )
            val migrator = GateStore(context)
            migrator.onUpgrade(db, 7, 8)
            migrator.close()

            db.rawQuery(
                "SELECT reference, priority, container_type, container_number, cut_off_at FROM gate_deliveries WHERE id='legacy-1'",
                null
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("LEG-01", c.getString(0))
                assertEquals("NORMAL", c.getString(1))
                assertTrue(c.isNull(2))
                assertTrue(c.isNull(3))
                assertTrue(c.isNull(4))
            }
        } finally {
            db.close()
            context.deleteDatabase("gate_v7_test.db")
        }
    }

}
