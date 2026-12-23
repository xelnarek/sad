package com.example.gate

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.util.WarehouseFormatters
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object GateCsvExporter {
    fun exportReportCsv(context: Context, store: GateStore): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(exportDir, "kapikluska_global_raport_$stamp.csv")
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

        val deliveries = store.listDeliveries()
        val allUnits = store.listAllUnits()
        val dispatches = store.listDispatches()
        val transports = store.listTransports()
        val reopenHistory = store.listRecentDispatchReopenHistory(200)
        val audit = store.listAudit(500)
        val deliveryById = deliveries.associateBy { it.id }

        val unitsByDelivery = allUnits.groupBy { it.deliveryId }
        val assignedDb = computeAssignedShipmentsDatabase(deliveries, allUnits, dispatches)

        val sb = StringBuilder()
        sb.append(WarehouseFormatters.CSV_UTF8_BOM) // UTF-8 BOM for Polish characters in Excel

        sb.appendLine("# SEKCJA: PRZESYLKI KAPIKLUSKA GLOBAL (CFS / GATE)")
        sb.appendLine("id;referencja;typ;priorytet;typ_kontenera;nr_kontenera;cut_off;zleceniodawca;dostawca;booking;file_hbl;nadawca;odbiorca;etd;pochodzenie;planowane_szt;rzeczywiste_szt;waga_deklarowana_kg;waga_sumaryczna_jednostek_kg;zwazone_jednostki;lokacja;rampa;adr_un;adr_klasa;adr_pakowanie;plomby;cir_status;raport_wyslano;slot_od;slot_do;przyjazd;zamkniecie;utworzono;uwagi")
        deliveries.forEach { d ->
            val wSummary = computeDeliveryCumulativeWeight(d, unitsByDelivery[d.id].orEmpty())
            sb.appendLine(
                listOf(
                    d.id,
                    d.reference,
                    d.kind.name,
                    d.priority.name,
                    d.containerType.orEmpty(),
                    d.containerNumber.orEmpty(),
                    d.cutOffAt?.let { dateFmt.format(Date(it)) }.orEmpty(),
                    d.principal,
                    d.supplier,
                    d.bookingRef,
                    d.fileHbl,
                    d.shipper,
                    d.consignee,
                    d.etd,
                    d.originKind,
                    d.plannedUnits.toString(),
                    d.actualUnits.toString(),
                    d.grossWeightKg?.toString().orEmpty(),
                    if (wSummary.weighedUnitsCount > 0) formatGateWeightKg(wSummary.unitsGrossWeightSumKg) else "",
                    "${wSummary.weighedUnitsCount}/${wSummary.totalUnitsCount}",
                    d.alley,
                    d.ramp.orEmpty(),
                    d.adrUnCode.orEmpty(),
                    d.adrClass.orEmpty(),
                    d.adrPackingGroup.orEmpty(),
                    d.sealNumbers,
                    d.cirStatus.orEmpty(),
                    d.reportSentAt?.let { dateFmt.format(Date(it)) }.orEmpty(),
                    d.slotStartTime?.let { dateFmt.format(Date(it)) }.orEmpty(),
                    d.slotEndTime?.let { dateFmt.format(Date(it)) }.orEmpty(),
                    d.arrivedAt?.let { dateFmt.format(Date(it)) }.orEmpty(),
                    d.closedAt?.let { dateFmt.format(Date(it)) }.orEmpty(),
                    dateFmt.format(Date(d.createdAt)),
                    d.notes
                ).joinToString(";") { escapeCsv(it) }
            )
        }

        sb.appendLine()
        sb.appendLine("# SEKCJA: PALETY I OPAKOWANIA E-BRAMY")
        sb.appendLine("id;kod_ebrama;typ;pochodzenie;ilosc_opakowan;waga_brutto_kg;lokacja;plomba;utworzone_przez;status;referencja_dostawy;id_wydania;dlugosc_cm;szerokosc_cm;wysokosc_cm;utworzono")
        allUnits.forEach { u ->
            sb.appendLine(
                listOf(
                    u.id,
                    u.externalCode,
                    u.unitType,
                    u.origin,
                    u.packageCount.toString(),
                    u.grossWeightKg?.toString().orEmpty(),
                    u.location.ifBlank { deliveryById[u.deliveryId]?.alley.orEmpty() },
                    u.sealNumber,
                    u.createdBy,
                    u.state.name,
                    deliveryById[u.deliveryId]?.reference ?: u.deliveryId,
                    u.dispatchId.orEmpty(),
                    u.lengthCm?.toString().orEmpty(),
                    u.widthCm?.toString().orEmpty(),
                    u.heightCm?.toString().orEmpty(),
                    dateFmt.format(Date(u.createdAt))
                ).joinToString(";") { escapeCsv(it) }
            )
        }

        sb.appendLine()
        sb.appendLine("# SEKCJA: BAZA PRZYPISANYCH WYSYLEK (DOSTAWY -> KONTENERY / TIRY)")
        sb.appendLine("dostawa;typ;booking;alejka_bez_regalow;kontener_tir;pojazd;w_strefie_szt;przypisane_szt;zaladowane_szt;waga_sumaryczna_kg;ten_sam_tydzien")
        assignedDb.forEach { row ->
            sb.appendLine(
                listOf(
                    row.delivery.reference,
                    row.delivery.kind.name,
                    row.delivery.bookingRef,
                    row.delivery.alley,
                    row.dispatch?.reference ?: "BRAK_W_STREFIE",
                    row.dispatch?.vehicle.orEmpty(),
                    row.stagingUnitsCount.toString(),
                    row.assignedUnitsCount.toString(),
                    row.loadedUnitsCount.toString(),
                    row.cumulativeWeightKg?.let(::formatGateWeightKg).orEmpty(),
                    if (row.sameWeekDue) "TAK" else "PRZETERMINOWANE"
                ).joinToString(";") { escapeCsv(it) }
            )
        }

        sb.appendLine()
        sb.appendLine("# SEKCJA: WYDANIA I ZALADUNEK")
        sb.appendLine("id;referencja;pojazd;przewoznik;rampa;slot_od;slot_do;liczba_jednostek;zaladowano;utworzono;zamknieto")
        dispatches.forEach { disp ->
            sb.appendLine(
                listOf(
                    disp.id,
                    disp.reference,
                    disp.vehicle,
                    disp.carrier,
                    disp.ramp.orEmpty(),
                    disp.slotStartTime?.let { dateFmt.format(Date(it)) }.orEmpty(),
                    disp.slotEndTime?.let { dateFmt.format(Date(it)) }.orEmpty(),
                    disp.unitCount.toString(),
                    disp.loadedCount.toString(),
                    dateFmt.format(Date(disp.createdAt)),
                    disp.completedAt?.let { dateFmt.format(Date(it)) }.orEmpty()
                ).joinToString(";") { escapeCsv(it) }
            )
        }

        sb.appendLine()
        sb.appendLine("# SEKCJA: REJESTR TRANSPORTU I POJAZDOW")
        sb.appendLine("id;tablica_rejestracyjna;przewoznik;nr_awizacji;status;wjazd;wyjscie;dostawa;wydanie;uwagi")
        transports.forEach { visit ->
            sb.appendLine(
                listOf(
                    visit.id,
                    visit.licensePlate,
                    visit.carrier,
                    visit.referenceNumber,
                    visit.status.name,
                    dateFmt.format(Date(visit.checkInTime)),
                    visit.checkOutTime?.let { dateFmt.format(Date(it)) }.orEmpty(),
                    visit.deliveryId.orEmpty(),
                    visit.dispatchId.orEmpty(),
                    visit.notes
                ).joinToString(";") { escapeCsv(it) }
            )
        }

        if (reopenHistory.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("# SEKCJA: PONOWNE OTWARCIA WYDAN")
            sb.appendLine("id;id_wydania;kierownik;powod;poprzednie_zamkniecie;otwarto_ponownie")
            reopenHistory.forEach { ev ->
                sb.appendLine(
                    listOf(
                        ev.id,
                        ev.dispatchId,
                        ev.reopenedBy,
                        ev.reason,
                        dateFmt.format(Date(ev.previousCompletedAt)),
                        dateFmt.format(Date(ev.reopenedAt))
                    ).joinToString(";") { escapeCsv(it) }
                )
            }
        }

        sb.appendLine()
        sb.appendLine("# SEKCJA: DZIENNIK OPERACYJNY KAPIKLUSKA GLOBAL")
        sb.appendLine("czas;akcja;kod_ebrama;id_dostawy;szczegoly")
        audit.forEach { ev ->
            sb.appendLine(
                listOf(
                    dateFmt.format(Date(ev.createdAt)),
                    ev.action,
                    ev.unitCode.orEmpty(),
                    ev.deliveryId.orEmpty(),
                    ev.details
                ).joinToString(";") { escapeCsv(it) }
            )
        }

        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    fun buildShareIntent(context: Context, file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "KapiKluska Global — Raport operacyjny (${file.name})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun escapeCsv(raw: String): String = WarehouseFormatters.escapeCsvCell(raw)
}
