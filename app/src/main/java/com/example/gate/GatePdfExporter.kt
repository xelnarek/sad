package com.example.gate

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object GatePdfExporter {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - MARGIN_X * 2f

    fun exportReportPdf(
        context: Context,
        store: GateStore,
        operatorName: String = ""
    ): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(exportDir, "kapikluska_global_raport_$stamp.pdf")
        val now = System.currentTimeMillis()
        val dateFmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())

        val deliveries = store.listDeliveries()
        val allUnits = store.listAllUnits(1000)
        val stagingUnits = store.listAvailableStagingUnits()
        val blockedUnits = allUnits.filter { it.state == GateUnitState.BLOCKED }
        val dispatches = store.listDispatches()
        val transports = store.listTransports()
        val stats = store.getStats()
        val audit = store.listAudit(50)
        val deliveryMap = deliveries.associateBy { it.id }
        val unitsByDelivery = allUnits.groupBy { it.deliveryId }
        val assignedShipments = computeAssignedShipmentsDatabase(deliveries, allUnits, dispatches, now)

        val opLabel = operatorName.trim().ifBlank { "Operator" }
        val collectedLines = mutableListOf<String>()
        collectedLines += "KAPIKLUSKA GLOBAL - RAPORT OPERACYJNY CFS / GATE"
        collectedLines += "Wygenerowano: ${dateFmt.format(Date(now))} | Operator: $opLabel"
        collectedLines += "Dostawy: ${stats.openDeliveries}/${stats.closedDeliveries} | Na stanie: ${stats.stagingUnits} | Transporty: ${stats.activeTransports} | Zdjecia: ${stats.totalPhotos}"
        collectedLines += "Wydania: ${stats.openDispatches} | Zablokowane: ${stats.blockedUnits} | Alerty strefy: ${stats.agingAlertUnits} | Opoznione SLA: ${stats.delayedDeliveries}"

        val agingUnits = stagingUnits.map { it to computeStagingAge(it, now) }
            .filter { it.second.severity != GateStagingAgeSeverity.NORMAL }

        try {
            val document = PdfDocument()
            var activePage: PdfDocument.Page? = null
            try {
                var pageNumber = 1
                var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                activePage = page
                var canvas = page.canvas
                var y = 42f

                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(15, 23, 42)
                    textSize = 16f
                    isFakeBoldText = true
                }
                val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(71, 85, 105)
                    textSize = 9.5f
                }
                val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(14, 116, 144)
                    textSize = 11.5f
                    isFakeBoldText = true
                }
                val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(30, 41, 59)
                    textSize = 9f
                }
                val alertPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(185, 28, 28)
                    textSize = 9f
                    isFakeBoldText = true
                }
                val warnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(180, 83, 9)
                    textSize = 9f
                    isFakeBoldText = true
                }
                val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(203, 213, 225)
                    strokeWidth = 1f
                }
                val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(241, 245, 249)
                    style = Paint.Style.FILL
                }

                fun ensureSpace(neededHeight: Float) {
                    if (y + neededHeight > PAGE_HEIGHT - 36f) {
                        document.finishPage(page)
                        activePage = null
                        pageNumber += 1
                        page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                        activePage = page
                        canvas = page.canvas
                        y = 38f
                        canvas.drawText("KapiKluska Global — Raport operacyjny CFS / GATE (str. $pageNumber)", MARGIN_X, y, subtitlePaint)
                        y += 16f
                        canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, linePaint)
                        y += 14f
                    }
                }

                fun drawWrappedLine(text: String, paint: Paint = bodyPaint, lineHeight: Float = 13f) {
                    val clean = text.replace("\r", " ").replace("\n", " ").trim()
                    if (clean.isEmpty()) return
                    var start = 0
                    while (start < clean.length) {
                        val count = paint.breakText(clean, start, clean.length, true, CONTENT_WIDTH, null)
                            .coerceAtLeast(1)
                        ensureSpace(lineHeight + 2f)
                        canvas.drawText(clean.substring(start, start + count), MARGIN_X, y, paint)
                        y += lineHeight
                        start += count
                    }
                }

                fun drawSectionHeader(title: String) {
                    ensureSpace(28f)
                    y += 6f
                    canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, linePaint)
                    y += 14f
                    canvas.drawText(title, MARGIN_X, y, sectionPaint)
                    y += 14f
                }

                // Cover Header
                canvas.drawText("KAPIKLUSKA GLOBAL — RAPORT OPERACYJNY CFS / GATE", MARGIN_X, y, titlePaint)
                y += 15f
                canvas.drawText("Wygenerowano: ${dateFmt.format(Date(now))}  |  Operator: $opLabel", MARGIN_X, y, subtitlePaint)
                y += 12f

                // KPI Summary Box
                ensureSpace(48f)
                canvas.drawRoundRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 40f, 6f, 6f, boxPaint)
                canvas.drawText(
                    "Dostawy: ${stats.openDeliveries} otw. / ${stats.closedDeliveries} zamkn.  |  Na stanie: ${stats.stagingUnits}  |  Transporty: ${stats.activeTransports}  |  Zdjęcia: ${stats.totalPhotos}",
                    MARGIN_X + 10f,
                    y + 15f,
                    bodyPaint
                )
                canvas.drawText(
                    "Otwarte wydania: ${stats.openDispatches}  |  Zablokowane: ${stats.blockedUnits}  |  Alerty strefy: ${stats.agingAlertUnits}  |  Opóźnione SLA: ${stats.delayedDeliveries}",
                    MARGIN_X + 10f,
                    y + 30f,
                    if (stats.blockedUnits > 0 || stats.agingAlertUnits > 0 || stats.delayedDeliveries > 0) warnPaint else bodyPaint
                )
                y += 50f

                // Section 1: Deliveries & CFS Dossier
                drawSectionHeader("1. KARTOTEKI PRZESYŁEK CFS / ROZFORMOWANIA (${deliveries.size})")
                if (deliveries.isEmpty()) {
                    drawWrappedLine("Brak zarejestrowanych przesyłek w KapiKluska Global.")
                } else {
                    deliveries.take(80).forEach { d ->
                        val sla = computeDeliveryTimeliness(d, now)
                        val wSummary = computeDeliveryCumulativeWeight(d, unitsByDelivery[d.id].orEmpty())
                        val weightPart = when {
                            wSummary.weighedUnitsCount > 0 ->
                                " • Waga sum.: ${formatGateWeightKg(wSummary.unitsGrossWeightSumKg)} kg (${wSummary.weighedUnitsCount}/${wSummary.totalUnitsCount})"
                            d.grossWeightKg != null ->
                                " • Waga dekl.: ${formatGateWeightKg(d.grossWeightKg)} kg"
                            else -> ""
                        }
                        val statusLabel = when {
                            d.reportSentAt != null -> "RAPORT WYSŁANY 100%"
                            d.closedAt != null -> "ZAMKNIĘTA"
                            d.arrivedAt != null -> "RAMPA ${d.ramp ?: "—"}"
                            else -> "OCZEKUJE"
                        }
                        val priorityPart = if (d.priority != GateDeliveryPriority.NORMAL) " • ${d.priority.shortLabel}" else ""
                        val containerPart = d.formatContainerLabel().takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                        val cutOff = computeDeliveryCutOffStatus(d, now)
                        val cutOffPart = if (cutOff.severity != GateCutOffSeverity.NONE) " • ${cutOff.label}" else ""
                        val bookingPart = if (d.bookingRef.isNotBlank()) " • Booking: ${d.bookingRef}" else ""
                        val hblPart = if (d.fileHbl.isNotBlank()) " • HBL: ${d.fileHbl}" else ""
                        val adrPart = if (d.hasAdr) " • ADR(${d.formatAdrBadge()})" else ""
                        val cirPart = if (!d.cirStatus.isNullOrBlank()) " • C.I.R.: ${d.cirStatus}" else ""
                        val line = "${d.kind.name} ${d.reference}$priorityPart$containerPart$cutOffPart$bookingPart$hblPart • ${d.principal.ifBlank { d.supplier.ifBlank { "Brak zleceniodawcy" } }} • " +
                            "Szt: ${d.actualUnits}/${d.plannedUnits}$weightPart • Alejka (bez reg.): ${d.alley}$adrPart$cirPart • $statusLabel • SLA: ${sla.label}"
                        val p = when {
                            d.priority == GateDeliveryPriority.URGENT ||
                                cutOff.severity == GateCutOffSeverity.OVERDUE ||
                                sla.status == GateSlaStatus.DELAYED ||
                                sla.status == GateSlaStatus.OVERDUE_WAITING -> alertPaint
                            d.priority == GateDeliveryPriority.HIGH ||
                                cutOff.severity == GateCutOffSeverity.SOON ||
                                d.hasAdr -> warnPaint
                            else -> bodyPaint
                        }
                        drawWrappedLine(line, p)
                    }
                }

                // Section 2: Staging Age Alerts
                drawSectionHeader("2. ALERTY CZASU SKŁADOWANIA W STREFIE (${agingUnits.size})")
                if (agingUnits.isEmpty()) {
                    drawWrappedLine("Wszystkie jednostki na stanie mieszczą się w bieżącym oknie operacyjnym.")
                } else {
                    agingUnits.forEach { (u, age) ->
                        val delRef = deliveryMap[u.deliveryId]?.reference ?: u.deliveryId.take(8)
                        val p = if (age.severity == GateStagingAgeSeverity.OVERDUE) alertPaint else warnPaint
                        val loc = u.location.ifBlank { deliveryMap[u.deliveryId]?.alley.orEmpty() }
                        drawWrappedLine("${u.externalCode} (${u.unitType}) • Lokacja: $loc • Przesyłka $delRef • ${age.label}", p)
                    }
                }

                // Section 3: Blocked Units
                drawSectionHeader("3. JEDNOSTKI ZABLOKOWANE / KWARANTANNA (${blockedUnits.size})")
                if (blockedUnits.isEmpty()) {
                    drawWrappedLine("Brak zablokowanych jednostek.")
                } else {
                    blockedUnits.forEach { u ->
                        val delRef = deliveryMap[u.deliveryId]?.reference ?: u.deliveryId.take(8)
                        val reason = u.blockedReason ?: "brak opisu"
                        val blockedTime = u.blockedAt?.let { dateFmt.format(Date(it)) } ?: "—"
                        drawWrappedLine("${u.externalCode} ($delRef) • Powód: $reason • Od: $blockedTime", alertPaint)
                    }
                }

                // Section 4: Dispatches + Assigned Shipments DB
                drawSectionHeader("4. BAZA PRZYPISANYCH WYSYŁEK I WYDAŃ (${assignedShipments.size} powiązań / ${dispatches.size} wydań)")
                if (assignedShipments.isNotEmpty()) {
                    assignedShipments.take(40).forEach { row ->
                        val dispText = row.dispatch?.let { "${it.reference} (${it.vehicle}: ${it.loadedCount}/${it.unitCount})" }
                            ?: "W strefie ${row.delivery.alley} (${row.stagingUnitsCount} szt.)"
                        val wText = row.cumulativeWeightKg?.let { " • Waga sum.: ${formatGateWeightKg(it)} kg" }.orEmpty()
                        drawWrappedLine(
                            "${row.delivery.kind.name} ${row.delivery.reference} -> $dispText$wText",
                            if (row.weekAlertSeverity == GateStagingAgeSeverity.OVERDUE) alertPaint else bodyPaint
                        )
                    }
                }
                if (dispatches.isEmpty()) {
                    drawWrappedLine("Brak wydań.")
                } else {
                    dispatches.take(60).forEach { disp ->
                        val status = if (disp.completedAt != null) "ZAMKNIĘTE (${dateFmt.format(Date(disp.completedAt))})" else "AKTYWNE"
                        val rampPart = disp.ramp?.let { " • Slot: $it" }.orEmpty()
                        val slotPart = disp.slotStartTime?.let { " (${formatSlotRange(it, disp.slotEndTime)})" }.orEmpty()
                        drawWrappedLine(
                            "${disp.reference} • Pojazd: ${disp.vehicle} • Przewoźnik: ${disp.carrier.ifBlank { "—" }}$rampPart$slotPart • Załadunek: ${disp.loadedCount}/${disp.unitCount} • $status"
                        )
                    }
                }

                // Section 5: Transport visits
                drawSectionHeader("5. REJESTR POJAZDÓW I TRANSPORTU (${transports.size})")
                if (transports.isEmpty()) {
                    drawWrappedLine("Brak zarejestrowanych pojazdów na bramie.")
                } else {
                    transports.take(50).forEach { visit ->
                        val inTime = dateFmt.format(Date(visit.checkInTime))
                        val outTime = visit.checkOutTime?.let { " -> ${dateFmt.format(Date(it))}" } ?: " (na terenie)"
                        val refPart = visit.referenceNumber.takeIf { it.isNotBlank() }?.let { " • Awiz.: $it" }.orEmpty()
                        drawWrappedLine(
                            "${visit.licensePlate} • ${visit.carrier.ifBlank { "—" }}$refPart • Status: ${visit.status.name} • Czas: $inTime$outTime"
                        )
                    }
                }

                // Section 6: Audit Log
                drawSectionHeader("6. OSTATNIE ZDARZENIA AUDYTOWE (${audit.size})")
                if (audit.isEmpty()) {
                    drawWrappedLine("Brak wpisów w dzienniku audytowym.")
                } else {
                    audit.forEach { ev ->
                        drawWrappedLine("[${dateFmt.format(Date(ev.createdAt))}] ${ev.action}: ${ev.details}")
                    }
                }

                document.finishPage(page)
                activePage = null
                FileOutputStream(file).use { out ->
                    document.writeTo(out)
                }
                return file
            } finally {
                activePage?.let { openPage ->
                    runCatching { document.finishPage(openPage) }
                    activePage = null
                }
                runCatching { document.close() }
            }
        } catch (_: Throwable) {
            deliveries.take(40).forEach { d ->
                val sla = computeDeliveryTimeliness(d, now)
                val prio = if (d.priority != GateDeliveryPriority.NORMAL) " | ${d.priority.shortLabel}" else ""
                val cont = d.formatContainerLabel().takeIf { it.isNotBlank() }?.let { " | $it" }.orEmpty()
                val cutOff = computeDeliveryCutOffStatus(d, now).takeIf { it.severity != GateCutOffSeverity.NONE }?.let { " | ${it.label}" }.orEmpty()
                collectedLines += "${d.kind.name} ${d.reference}$prio$cont$cutOff | Booking:${d.bookingRef} | ${d.actualUnits}/${d.plannedUnits} | ${d.alley} | ${sla.label}"
            }
            agingUnits.take(30).forEach { (u, age) ->
                collectedLines += "ALERT ${u.externalCode}: ${age.label}"
            }
            blockedUnits.take(30).forEach { u ->
                collectedLines += "BLOKADA ${u.externalCode}: ${u.blockedReason ?: "-"}"
            }
            dispatches.take(30).forEach { disp ->
                collectedLines += "WYDANIE ${disp.reference} (${disp.vehicle}): ${disp.loadedCount}/${disp.unitCount}"
            }
            audit.take(25).forEach { ev ->
                collectedLines += "${ev.action}: ${ev.details}"
            }
            writeSimplePdfFallback(file, collectedLines)
            return file
        }
    }

    private fun writeSimplePdfFallback(file: File, lines: List<String>) {
        fun asciiSafe(input: String): String = input
            .replace('ą', 'a').replace('Ą', 'A')
            .replace('ć', 'c').replace('Ć', 'C')
            .replace('ę', 'e').replace('Ę', 'E')
            .replace('ł', 'l').replace('Ł', 'L')
            .replace('ń', 'n').replace('Ń', 'N')
            .replace('ó', 'o').replace('Ó', 'O')
            .replace('ś', 's').replace('Ś', 'S')
            .replace('ź', 'z').replace('Ź', 'Z')
            .replace('ż', 'z').replace('Ż', 'Z')
            .replace('\\', '/')
            .replace("(", "[")
            .replace(")", "]")
            .filter { it.code in 32..126 }

        val contentStream = buildString {
            append("BT\n/F1 9 Tf\n")
            var y = 800
            for (rawLine in lines.take(55)) {
                val safe = asciiSafe(rawLine).take(95)
                append("1 0 0 1 36 $y Tm ($safe) Tj\n")
                y -= 13
                if (y < 40) break
            }
            append("ET\n")
        }
        val streamBytes = contentStream.toByteArray(Charsets.US_ASCII)
        val objects = listOf(
            "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
            "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
            "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>\nendobj\n",
            "4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n",
            "5 0 obj\n<< /Length ${streamBytes.size} >>\nstream\n$contentStream\nendstream\nendobj\n"
        )
        val header = "%PDF-1.4\n"
        val sb = StringBuilder(header)
        val offsets = mutableListOf<Int>()
        for (obj in objects) {
            offsets += sb.length
            sb.append(obj)
        }
        val xrefPos = sb.length
        sb.append("xref\n0 ${objects.size + 1}\n")
        sb.append("0000000000 65535 f \n")
        for (off in offsets) {
            sb.append(String.format(Locale.US, "%010d 00000 n \n", off))
        }
        sb.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        file.writeBytes(sb.toString().toByteArray(Charsets.US_ASCII))
    }

    fun buildShareIntent(context: Context, file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "KapiKluska Global — Raport PDF (${file.name})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
