package com.example.util

import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.util.AuditReportPdfGenerator.COLOR_ACCENT
import com.example.util.AuditReportPdfGenerator.COLOR_ACCENT_LIGHT
import com.example.util.AuditReportPdfGenerator.COLOR_ALERT
import com.example.util.AuditReportPdfGenerator.COLOR_BG_ROW_EVEN
import com.example.util.AuditReportPdfGenerator.COLOR_BORDER
import com.example.util.AuditReportPdfGenerator.COLOR_CARD_BG
import com.example.util.AuditReportPdfGenerator.COLOR_PRIMARY
import com.example.util.AuditReportPdfGenerator.COLOR_PURPLE
import com.example.util.AuditReportPdfGenerator.COLOR_SUCCESS
import com.example.util.AuditReportPdfGenerator.COLOR_TEXT_MAIN
import com.example.util.AuditReportPdfGenerator.COLOR_TEXT_MUTED
import com.example.util.AuditReportPdfGenerator.COLOR_WARNING
import com.example.util.AuditReportPdfGenerator.PAGE_HEIGHT
import com.example.util.AuditReportPdfGenerator.PAGE_WIDTH
import com.example.util.AuditReportPdfGenerator.drawBadge
import com.example.util.AuditReportPdfGenerator.drawCard
import com.example.util.AuditReportPdfGenerator.renderFooter
import com.example.util.AuditReportPdfGenerator.renderHeader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.Normalizer
import java.util.Locale

/**
 * Strony 16–18 audytu technicznego PDF (kosztorys TCO, SLA/QA, porównanie z baseline)
 * oraz fallback tekstowy/PDF dla testów JVM Robolectric.
 */
internal object AuditPdfSummaryAndHandoverPages {

    // =========================================================================
    // STRONA 16: REALNY KOSZTORYS (AI ~335 H vs SOFTWARE HOUSE ~1 250 H) & TCO
    // =========================================================================
    fun renderPage16FinancialWbsAndTco(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 345f, 18f, "ROZDZIAŁ 15: KOSZT REALNY (AI) VS SOFTWARE HOUSE (12.2026)", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 13.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Koszt Odtworzenia (PL 12.2026) i Realistyczne TCO 3-Letnie", 40f, 98f, paint)

        val boxTco = RectF(40f, 108f, 555f, 276f)
        drawCard(canvas, boxTco)
        paint.color = COLOR_PRIMARY
        paint.textSize = 8.4f
        canvas.drawText("SZACUNKOWE TCO PO 3 LATACH DLA 6 STANOWISK (KOD / LICENCJE + SPRZĘT + UTRZYMANIE)", 52f, 124f, paint)

        val tcoData = listOf(
            Triple("Base.com Business (2.5k zam/mc, bez CFS)", 110000f, COLOR_PURPLE),
            Triple("Odoo Enterprise (6 stan. + wdroż. partnera)", 132000f, COLOR_WARNING),
            Triple("KapiKluska (AI + Tel. + Utrzymanie 3 lata)", 158000f, COLOR_SUCCESS),
            Triple("Comarch WMS (MŚP 6 stan. + kolektory)", 175000f, COLOR_ACCENT),
            Triple("Kolektory Zebra TC22 + DNA Cloud + WMS", 220000f, COLOR_ACCENT),
            Triple("KapiKluska (gdyby pisał Software House)", 320000f, COLOR_WARNING),
            Triple("Qguar / Asseco / SAP EWM (Enterprise)", 420000f, COLOR_ALERT)
        )
        var ty = 136f
        for (item in tcoData) {
            paint.color = COLOR_TEXT_MAIN
            paint.textSize = 7.1f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(item.first, 52f, ty + 9f, paint)
            val barW = (item.second / 480000f) * 255f
            paint.color = item.third
            canvas.drawRoundRect(RectF(238f, ty, 238f + barW, ty + 11.5f), 3f, 3f, paint)
            paint.color = COLOR_PRIMARY
            canvas.drawText("~${(item.second / 1000).toInt()} tys. zł", 244f + barW, ty + 9f, paint)
            ty += 19.2f
        }

        paint.color = COLOR_PRIMARY
        paint.textSize = 8.4f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("PODZIAŁ REALNEGO NAKŁADU Z POMOCĄ AI (~335 H = ~75 000 PLN NETTO):", 40f, 291f, paint)

        val segments = listOf(
            Triple("Sync/DualApp", 20.45f, COLOR_ACCENT),
            Triple("Gate/Paczki", 19.80f, COLOR_SUCCESS),
            Triple("AI/UX/Audio", 15.65f, COLOR_WARNING),
            Triple("ZPL/Web", 9.90f, COLOR_PURPLE),
            Triple("Sec/QA", 9.20f, COLOR_PRIMARY)
        )
        val segTotal = 75.0f
        var segX = 40f
        for (seg in segments) {
            val w = (seg.second / segTotal) * 515f
            paint.color = seg.third
            canvas.drawRect(segX, 297f, segX + w - 2f, 311f, paint)
            paint.color = Color.WHITE
            paint.textSize = 6.3f
            if (w > 54f) {
                canvas.drawText("${seg.first} ${seg.second.toInt()}k", segX + 4f, 307f, paint)
            }
            segX += w
        }

        val tableY = 320f
        paint.color = COLOR_PRIMARY
        canvas.drawRect(40f, tableY, 555f, tableY + 19f, paint)
        paint.color = Color.WHITE
        paint.textSize = 7.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("MODUŁ / ETAP (MODEL SENIOR INŻYNIER + AI, PL 12.2026)", 48f, tableY + 13f, paint)
        canvas.drawText("CZAS AI", 375f, tableY + 13f, paint)
        canvas.drawText("STAWKA B2B", 425f, tableY + 13f, paint)
        canvas.drawText("KOSZT NETTO", 488f, tableY + 13f, paint)

        val costRows = listOf(
            listOf("1. Architektura, Dual-App Identity & Browser Google OAuth", "25 h", "220 zł", "5 500 zł"),
            listOf("2. KapiKluska Global (Gate CFS, Pulpit Menu, <- MENU, Rampy)", "60 h", "220 zł", "13 200 zł"),
            listOf("3. Room SyncQueue + SQLite Outbox + Firestore LIVE", "65 h", "230 zł", "14 950 zł"),
            listOf("4. Moduł Paczki + Skaner 720p/1080p ML Kit + T1/MRN", "30 h", "220 zł", "6 600 zł"),
            listOf("5. Firebase AI Logic / integracja AI (szacunek).", "25 h", "230 zł", "5 750 zł"),
            listOf("6. UX Compose (Zwijany Header, FlowRow, Bez Migotania), PCM", "45 h", "220 zł", "9 900 zł"),
            listOf("7. Serwer HTTP :8080, Control Tower & /vendor/* Offline", "25 h", "220 zł", "5 500 zł"),
            listOf("8. Sterownik Zebra ZM600 (ZPL II, TCP 9100, ~HS, 7 kodów)", "20 h", "220 zł", "4 400 zł"),
            listOf("9. Vault AES-GCM, Reguły Zero-Trust (9) & Play Policy", "20 h", "230 zł", "4 600 zł"),
            listOf("10. Testy JVM/Robolectric UI (70), KSP 2.3.6 & Generator PDF", "20 h", "230 zł", "4 600 zł")
        )
        var cY = tableY + 19f
        for (i in costRows.indices) {
            val r = costRows[i]
            paint.color = if (i % 2 == 0) COLOR_BG_ROW_EVEN else Color.WHITE
            canvas.drawRect(40f, cY, 555f, cY + 17.5f, paint)
            paint.color = COLOR_TEXT_MAIN
            paint.textSize = 6.9f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(r[0], 48f, cY + 12f, paint)
            canvas.drawText(r[1], 378f, cY + 12f, paint)
            canvas.drawText(r[2], 432f, cY + 12f, paint)
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(r[3], 492f, cY + 12f, paint)
            cY += 17.5f
        }

        val summaryY = cY + 8f
        paint.color = COLOR_CARD_BG
        canvas.drawRect(40f, summaryY, 555f, summaryY + 26f, paint)
        paint.color = COLOR_PRIMARY
        paint.textSize = 8.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Z AI: ~335 H (ŚR. ~224 ZŁ/H) = ~75 000 ZŁ", 48f, summaryY + 17f, paint)
        paint.color = COLOR_ACCENT
        canvas.drawText("SOFTWARE HOUSE BEZ AI (~1 250 H): ~250 000 ZŁ", 310f, summaryY + 17f, paint)

        val noteBox = RectF(40f, summaryY + 34f, 555f, 775f)
        drawCard(canvas, noteBox)
        paint.color = COLOR_PRIMARY
        paint.textSize = 8.8f
        canvas.drawText("Rzetelne Rozgraniczenie Rynku PL (12.2026) — Bez Obietnic Bez Pokrycia:", 52f, summaryY + 52f, paint)
        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 7.6f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        canvas.drawText("• Odtworzenie przez 1 seniora z AI (~260–460 h @ 200–250 zł/h): realistycznie 52 000 – 115 000 zł netto.", 52f, summaryY + 70f, paint)
        canvas.drawText("• Tradycyjny Software House w Polsce (PM+UX+Dev+QA, blended 160–240 zł/h, ~1 250 h): ~250 000 zł.", 52f, summaryY + 86f, paint)
        canvas.drawText("• Utrzymanie przez 3 lata to realnie ok. 10–20% rocznie + poprawki na hali + 6 tel. + Zebra + Firebase/AI.", 52f, summaryY + 102f, paint)
        canvas.drawText("• Zwrot ROI: nie podano w miesiącach, bo brak chronometrażu czasu pracy/strat przed i po na magazynie.", 52f, summaryY + 118f, paint)

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 17: KOSZTY UTRZYMANIA (SLA), STAN TESTÓW & BRAKI TERENOWE
    // =========================================================================
    fun renderPage17SlaQaAndHandover(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 315f, 18f, "ROZDZIAŁ 16: UTRZYMANIE SLA, QA & LUKI WDROŻENIOWE", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 13.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Status walidacji i ograniczenia", 40f, 98f, paint)

        val slaCardWidth = 165f
        val slaCardHeight = 135f
        val slaStartY = 114f
        val slaTiers = listOf(
            Triple(
                "UTRZYMANIE BASIC (B2B)",
                listOf("Aktualizacje Android/SDK", "Poprawki błędów krytycznych", "Bez dyżuru zmianowego", "1 800 – 3 000 zł / mc"),
                COLOR_TEXT_MUTED
            ),
            Triple(
                "OPIEKA STANDARD (8/5)",
                listOf("Dni robocze 08:00 - 16:00", "Reakcja zdalna do 4h", "Zmiany w szablonach ZPL", "3 500 – 5 500 zł / mc"),
                COLOR_ACCENT
            ),
            Triple(
                "DYŻUR ROZSZERZONY",
                listOf("Wsparcie zmianowe / soboty", "Monitorowanie Firebase/AI", "Priorytetowe poprawki APK", "7 000 – 11 000 zł / mc"),
                COLOR_WARNING
            )
        )

        for (i in slaTiers.indices) {
            val sx = 40f + i * (slaCardWidth + 10f)
            drawCard(canvas, RectF(sx, slaStartY, sx + slaCardWidth, slaStartY + slaCardHeight))
            paint.color = slaTiers[i].third
            paint.strokeWidth = 2.5f
            canvas.drawLine(sx, slaStartY, sx + slaCardWidth, slaStartY, paint)
            paint.textSize = 8.2f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(slaTiers[i].first, sx + 8f, slaStartY + 18f, paint)
            paint.color = COLOR_TEXT_MAIN
            paint.textSize = 7.3f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            var py = slaStartY + 38f
            for (line in slaTiers[i].second) {
                canvas.drawText("• $line", sx + 8f, py, paint)
                py += 19f
            }
        }

        val boxQa = RectF(40f, 268f, 555f, 515f)
        drawCard(canvas, boxQa)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.2f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("16.1. Stan Weryfikacji: Co Przetestowano Lokalnie vs Czego Brakuje:", 52f, 288f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 7.9f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val qaLines = listOf(
            "✓ Weryfikacja lokalna 21.12.2026: build-web-panels, validate-firestore-config (7/7 PASS).",
            "✓ Build Android debug (compile_applet) oraz WarehouseFormattersAndAlertsTest: PASS.",
            "✓ Historyczny CI run 50435194671 (19.12.2026, SHA 9cdea5a): testy JVM, lint, reguły — PASS.",
            "⚠ Plik .github/workflows/pages.yml usunięto z repo — brak aktywnego deployu GitHub Pages.",
            "⚠ APK wstrzymany bez starego keystore; release wymaga oryginalnego certyfikatu w Secrets.",
            "⚠ Alert google_api_key wymaga potwierdzenia restrykcji klucza w konsoli Firebase/GCP.",
            "✗ Brak testów z fizyczną drukarką Zebra ZM600: kompilator ZPL wymaga próbnych wydruków na hali.",
            "✗ Brak testów obciążeniowych pełnej zmiany (6 telefonów + Dual App Xiaomi przez 8 godzin).",
            "✗ Brak niezależnego pentestu / audytu RODO firmy trzeciej — bezpieczeństwo ocenione własnoręcznie."
        )
        var qy = 310f
        for (l in qaLines) {
            paint.color = if (l.startsWith("✗")) COLOR_ALERT else COLOR_TEXT_MAIN
            canvas.drawText(l, 52f, qy, paint)
            qy += 21f
        }

        val boxSign = RectF(40f, 535f, 555f, 775f)
        drawCard(canvas, boxSign, Color.rgb(248, 250, 252), COLOR_WARNING)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("16.2. Raport z Wdrożeń i Uczciwy Werdykt Wdrożeniowy:", 52f, 558f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 7.8f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        canvas.drawText("Kod po utwardzeniu 21.12.2026 ma zielony build debug, walidację konfiguracji i testy JVM.", 52f, 580f, paint)
        canvas.drawText("Nie jest to certyfikat produkcyjny ani potwierdzenie działania na fizycznym sprzęcie.", 52f, 595f, paint)
        canvas.drawText("Koszty i oceny na stronach 13–16 są estymacjami, nie ofertą ani niezależną wyceną.", 52f, 610f, paint)
        canvas.drawText("Historyczny CI 50435194671 (9cdea5a) potwierdził testy regresji GATE; pages.yml usunięto.", 52f, 625f, paint)

        paint.color = COLOR_BORDER
        paint.strokeWidth = 1f
        canvas.drawLine(55f, 700f, 260f, 700f, paint)
        canvas.drawLine(325f, 700f, 535f, 700f, paint)

        paint.color = COLOR_TEXT_MUTED
        paint.textSize = 7.5f
        canvas.drawText("Autor Audytu / Weryfikacja Kodu", 65f, 715f, paint)
        canvas.drawText("Kierownik Magazynu / Pilotaż Operacyjny", 335f, 715f, paint)

        drawBadge(canvas, 55f, 738f, 350f, 18f, "CI PASS • GATE PASS • APK WSTRZYMANY BEZ STAREGO PODPISU", COLOR_WARNING, Color.WHITE)

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 18: PORÓWNANIE BASELINE Z WERSJĄ OBECNĄ
    // =========================================================================
    fun renderPage18BaselineComparison(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        drawBadge(canvas, 40f, 62f, 360f, 18f, "UZUPEŁNIENIE AUDYTU: PORÓWNANIE BASELINE / OBECNA WERSJA", COLOR_ACCENT_LIGHT, COLOR_ACCENT)
        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Co się zmieniło i co faktycznie zweryfikowano", 40f, 98f, paint)

        drawCard(canvas, RectF(40f, 112f, 555f, 194f), COLOR_CARD_BG, COLOR_ACCENT)
        paint.color = COLOR_PRIMARY
        paint.textSize = 8.6f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("PUNKT ODNIESIENIA", 52f, 132f, paint)
        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 7.8f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        listOf(
            "Baseline repozytorium: ed32174 (historia w checkout jest płytka/grafted).",
            "Historyczny SHA zweryfikowany w CI: 9cdea5a62eb27d78a3c53d88fb02c029c5fd2744 (17 commitów, 39 plików).",
            "Stan bieżący audytu: 21.12.2026 — zaktualizowano opis 'po co i jak' pod kątem realnego kodu.",
            "Zmiana infrastrukturalna: plik .github/workflows/pages.yml został usunięty z repozytorium."
        ).forEachIndexed { index, text -> canvas.drawText(text, 52f, 150f + index * 12f, paint) }

        drawCard(canvas, RectF(40f, 207f, 555f, 424f), Color.WHITE, COLOR_BORDER)
        paint.color = COLOR_PRIMARY
        paint.textSize = 8.8f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("KLUCZOWE ZMIANY I UTWARDZENIA DO 21.12.2026", 52f, 228f, paint)
        val changes = listOf(
            "• Backup Android: wykluczono ustawienia, paczki, T1 XML oraz bazy gate_operations.db / sync_queue (-wal/-shm).",
            "• Eksport CSV: wspólny WarehouseFormatters.escapeCsvCell (UTF-8 BOM, ';', ochrona formuł Excela).",
            "• Bezpieczny tracking URL: UTF-8 percent-encoding dla DHL/FedEx (runCatching) i neutralne etykiety admina.",
            "• Web Admin offline: escaping HTML (protokół, trace, zdjęcia, T1) + null-guard; przebudowano assets/admin_panel.",
            "• Motyw Obsidian Steel: scentralizowane tokeny etykiet termicznych (#F6F6F2/#101318/#4B5563), zero bieli w UI.",
            "• GATE & Pages: walidacja powiązań (4e9512b) zachowana; workflow .github/workflows/pages.yml usunięty."
        )
        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 7.6f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        changes.forEachIndexed { index, text -> canvas.drawText(text, 52f, 252f + index * 25f, paint) }

        drawCard(canvas, RectF(40f, 437f, 555f, 635f), Color.WHITE, COLOR_SUCCESS)
        paint.color = COLOR_PRIMARY
        paint.textSize = 8.8f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("DOWODY WERYFIKACJI (21.12.2026 + HIST. CI)", 52f, 458f, paint)
        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 7.6f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        listOf(
            "21.12.2026 lokalnie: build-web-panels.js oraz validate-firestore-config.js (7/7 PASS).",
            "21.12.2026 lokalnie: compile_applet (debug APK) oraz WarehouseFormattersAndAlertsTest (PASS).",
            "Hist. CI run 50435194671 (19.12.2026, SHA 9cdea5a): testy JVM, lint, debug, reguły — PASS.",
            "Uwaga: dawny deploy GitHub Pages nie jest już aktywny (usunięto .github/workflows/pages.yml).",
            "Żaden APK nie jest publikowany bez zweryfikowanego, poprzedniego certyfikatu SHA-1.",
            "Kanon. projekt gen-lang-client-0133869074; paczka com.aistudio.kapikluska.kf5f.svotlh.",
            "OpenAI API key nie jest bundlowany; unieważnienia poprzedniego klucza nie potwierdzono.",
            "Release wymaga oryginalnego keystore; klucz debug nie jest używany jako zamiennik."
        ).forEachIndexed { index, text -> canvas.drawText(text, 52f, 482f + index * 15f, paint) }

        drawCard(canvas, RectF(40f, 648f, 555f, 775f), Color.rgb(255, 251, 235), COLOR_WARNING)
        paint.color = COLOR_PRIMARY
        paint.textSize = 8.8f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("WNIOSKI I OGRANICZENIA", 52f, 670f, paint)
        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 7.6f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        listOf(
            "• Kod ma spójny build debug, testy jednostkowe i reguły; brak jeszcze testów terenowych 8h.",
            "• Korekta audytu 21.12: usunięto nieaktualne opisy DPD/GLS/InPost, 6-PCM, 35s fallback i pages.yml.",
            "• Brak testu fizycznej drukarki Zebra ZM600 oraz niezależnego pentestu / audytu RODO 3P.",
            "• Wyceny na stronach 13–16 są orientacyjnymi estymacjami; nie stanowią oferty rynkowej."
        ).forEachIndexed { index, text -> canvas.drawText(text, 52f, 692f + index * 14f, paint) }

        doc.finishPage(page)
    }

    fun generateFallbackReportText(): String = """
        KAPIKLUSKA WMS & GLOBAL — AUDYT TECHNICZNY (18 STRON, PO CO I JAK DZIAŁA)

        BASELINE REPOZYTORIUM: ed32174 (historia checkoutu jest płytka/grafted)
        SHA ZWERYFIKOWANY W HIST. CI: 9cdea5a62eb27d78a3c53d88fb02c029c5fd2744
        ZMIANY OD BASELINE: 17 commitów, 39 plików, +1074 / -642 linii.
        AKTUALIZACJA AUDYTU: 21.12.2026 (zgodność z realnym kodem; .github/workflows/pages.yml usunięty).

        ZMIANY 21.12.2026: wykluczenia backupu DB/XML, wspólny escapeCsvCell (UTF-8 BOM + ochrona formuł),
        kodowanie URL trackingowych DHL/FedEx, escaping XSS w Web Admin (offline vendor), motyw Obsidian Steel.
        Korekty merytoryczne audytu: AwbValidator (DHL/FedEx/GS1), 7-PCM AudioTrack, Gemini 25s/30s/60s, SQLite v7.

        WERYFIKACJA LOKALNA (21.12.2026): build-web-panels, validate-firestore-config (7/7), compile_applet, JVM PASS.
        CI run 50435194671 (19.12.2026) dla 9cdea5a: success (historyczny dowód CI; pages.yml został usunięty).
        Testy JVM, Android Lint, build debug APK i reguły Firestore/Storage: PASS.
        BIEŻĄCY DEBUG SHA-1: 96:74:1E:5B:04:7A:09:3E:14:99:54:0D:05:F4:6D:74:54:32:0E:27
        POPRZEDNI SHA-1: FB:68:7A:1E:98:6E:3D:8E:4F:C7:08:4C:09:E1:4E:92:39:98:E4:33
        Certyfikaty różnią się; APK wymaga keystore potwierdzającego poprzedni certyfikat.
        APK nie jest dystrybuowany bez keystore potwierdzającego poprzedni certyfikat.
        Release APK nie jest budowany bez oryginalnego release keystore; klucz debug nie zastępuje release.
        GitHub ma otwarty alert google_api_key; ograniczenia klucza Firebase wymagają sprawdzenia.

        GATE: walidacja powiązań z istniejącymi/otwartymi rekordami jest w commicie 4e9512b.
        Testy regresji GateStore przeszły w CI dla 9cdea5a; wymagane są dalsze testy na urządzeniach.
        OPENAI_API_KEY usunięto z BuildConfig i szablonu env; unieważnienia wcześniejszego klucza nie potwierdzono.

        OGRANICZENIA: brak testów fizycznej drukarki/pełnej zmiany magazynowej i pentestu 3P.
        Wyceny na stronach 13–16 to estymacje orientacyjne, nie oferty rynkowe.
    """.trimIndent()

    fun writeRobolectricFallbackPdf(outputFile: File) {
        val asciiLines = (sequenceOf(
            "Robolectric-only one-page summary; the full 18-page layout uses Android's PDF renderer."
        ) + generateFallbackReportText().lineSequence())
            .map { line ->
                Normalizer.normalize(line, Normalizer.Form.NFD)
                    .replace(Regex("\\p{Mn}+"), "")
                    .replace("ł", "l")
                    .replace("Ł", "L")
                    .replace("→", "->")
                    .replace("•", "-")
                    .replace(Regex("[^\\x20-\\x7E]"), "")
            }
            .toList()
        val content = buildString {
            append("BT\n/F1 8 Tf\n40 800 Td\n11 TL\n")
            asciiLines.forEach { line ->
                val escaped = line.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
                append("($escaped) Tj\nT*\n")
            }
            append("ET\n")
        }.toByteArray(Charsets.US_ASCII)

        val objects = listOf(
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Kids [4 0 R] /Count 1 >>",
            "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 3 0 R >> >> /Contents 5 0 R >>",
            "<< /Length ${content.size} >>\nstream\n${content.toString(Charsets.US_ASCII)}endstream"
        )
        val output = ByteArrayOutputStream()
        output.write("%PDF-1.4\n".toByteArray(Charsets.US_ASCII))
        val offsets = mutableListOf(0)
        objects.forEachIndexed { index, body ->
            offsets += output.size()
            output.write("${index + 1} 0 obj\n$body\nendobj\n".toByteArray(Charsets.US_ASCII))
        }
        val xrefOffset = output.size()
        output.write("xref\n0 ${offsets.size}\n0000000000 65535 f \n".toByteArray(Charsets.US_ASCII))
        offsets.drop(1).forEach { offset ->
            output.write(String.format(Locale.US, "%010d 00000 n \n", offset).toByteArray(Charsets.US_ASCII))
        }
        output.write("trailer\n<< /Size ${offsets.size} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n".toByteArray(Charsets.US_ASCII))
        FileOutputStream(outputFile).use { it.write(output.toByteArray()) }
    }
}
