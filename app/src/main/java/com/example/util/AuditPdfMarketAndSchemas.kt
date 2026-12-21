package com.example.util

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface

/**
 * Dodatkowe wektorowe schematy Canvas oraz rozdzialy audytu PDF:
 * - Graficzny schemat topologii i przeplywu danych
 * - Rozszerzone porownanie 8 platform komercyjnych + matryca funkcji
 * - Rzetelny rejestr zrodel cennikowych i dokumentacji producentow
 * - Ocena zadatkow / potencjalu rozwojowego (0-10) i bariery komercjalizacji
 */
internal object AuditPdfMarketAndSchemas {

    private val COLOR_PRIMARY = Color.rgb(15, 23, 42)
    private val COLOR_ACCENT = Color.rgb(2, 132, 199)
    private val COLOR_ACCENT_LIGHT = Color.rgb(224, 242, 254)
    private val COLOR_TEXT_MAIN = Color.rgb(30, 41, 59)
    private val COLOR_TEXT_MUTED = Color.rgb(100, 116, 139)
    private val COLOR_BORDER = Color.rgb(226, 232, 240)
    private val COLOR_BG_ROW_EVEN = Color.rgb(248, 250, 252)
    private val COLOR_SUCCESS = Color.rgb(22, 163, 74)
    private val COLOR_WARNING = Color.rgb(217, 119, 6)
    private val COLOR_ALERT = Color.rgb(220, 38, 38)
    private val COLOR_PURPLE = Color.rgb(124, 58, 237)

    fun drawVectorSystemTopologyDiagram(canvas: Canvas, bounds: RectF) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val innerL = bounds.left + 12f
        val innerW = bounds.width() - 24f
        val gapX = 12f
        val colW = (innerW - gapX * 2f) / 3f

        val row1Y = bounds.top + 30f
        val rowH = 38f
        val row2Y = row1Y + rowH + 18f
        val row3Y = row2Y + rowH + 18f

        // Vertical arrows between layers
        for (c in 0..2) {
            val cx = innerL + c * (colW + gapX) + colW / 2f
            drawPdfArrow(canvas, cx, row1Y + rowH, cx, row2Y, COLOR_ACCENT)
            drawPdfArrow(canvas, cx, row2Y + rowH, cx, row3Y, COLOR_SUCCESS)
        }
        // Cross arrows in persistence layer
        drawPdfArrow(canvas, innerL + colW, row2Y + rowH / 2f, innerL + colW + gapX, row2Y + rowH / 2f, COLOR_WARNING)
        drawPdfArrow(canvas, innerL + colW * 2f + gapX, row2Y + rowH / 2f, innerL + colW * 2f + gapX * 2f, row2Y + rowH / 2f, COLOR_WARNING)

        // Row 1: UI Layer
        drawVectorNode(canvas, innerL, row1Y, colW, rowH, COLOR_ACCENT, Color.rgb(240, 249, 255), "KapiKluska Global (Gate)", "Pulpit KPI + <- MENU + 6 sekcji")
        drawVectorNode(canvas, innerL + colW + gapX, row1Y, colW, rowH, COLOR_SUCCESS, Color.rgb(240, 253, 244), "Moduł Paczki (Compose)", "MainScreen + Zwijany Header")
        drawVectorNode(canvas, innerL + (colW + gapX) * 2f, row1Y, colW, rowH, COLOR_PURPLE, Color.rgb(245, 243, 255), "Rejestr Celny T1 / MRN", "AtypicalTab (kod KK-NST)")

        // Row 2: Domain & Offline Persistence
        drawVectorNode(canvas, innerL, row2Y, colW, rowH, COLOR_SUCCESS, Color.rgb(240, 253, 244), "GateStore (SQLite WAL)", "Tabela gate_outbox (RPO=0s)")
        drawVectorNode(canvas, innerL + colW + gapX, row2Y, colW, rowH, COLOR_WARNING, Color.rgb(255, 251, 235), "AppViewModel + Room", "SyncQueue + SnapshotMerger")
        drawVectorNode(canvas, innerL + (colW + gapX) * 2f, row2Y, colW, rowH, COLOR_ACCENT, Color.rgb(240, 249, 255), "AtypicalRepository", "Izolowane kolekcje celne")

        // Row 3: Cloud + Edge Hardware
        drawVectorNode(canvas, innerL, row3Y, colW, rowH, COLOR_WARNING, Color.rgb(255, 251, 235), "Firestore LIVE + Storage", "8 kol. Gate + Paczki + OAuth")
        drawVectorNode(canvas, innerL + colW + gapX, row3Y, colW, rowH, COLOR_ACCENT, Color.rgb(240, 249, 255), "LocalWebServer :8080", "LAN Control Tower (/vendor/*)")
        drawVectorNode(canvas, innerL + (colW + gapX) * 2f, row3Y, colW, rowH, COLOR_PURPLE, Color.rgb(245, 243, 255), "Zebra ZPL II + ML Kit", "TCP 9100 / 720p-1080p / AI")

        // Subtle footer caption inside diagram
        paint.color = COLOR_TEXT_MUTED
        paint.textSize = 6.8f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        canvas.drawText(
            "Warstwa bezpieczeństwa poprzeczna: Keystore AES-256-GCM (SecureVault) • DeviceInstallationIdentity (Dual App) • App Check",
            innerL,
            row3Y + rowH + 12f,
            paint
        )
    }

    fun drawVectorDataPipelineStrip(canvas: Canvas, x: Float, y: Float, width: Float) {
        val boxW = (width - 36f) / 4f
        val boxH = 32f
        val gap = 12f
        val nodes = listOf(
            Triple("1. CAMERA / AI", "CameraX + Firebase AI Logic", COLOR_ACCENT),
            Triple("2. WALIDATOR", "AwbValidator + 1/N", COLOR_SUCCESS),
            Triple("3. OUTBOX WAL", "SQLite / Room RPO=0s", COLOR_WARNING),
            Triple("4. SYNC & ZEBRA", "Firestore LIVE + TCP 9100", COLOR_PURPLE)
        )
        for (i in nodes.indices) {
            val nx = x + i * (boxW + gap)
            drawVectorNode(canvas, nx, y, boxW, boxH, nodes[i].third, Color.rgb(248, 250, 252), nodes[i].first, nodes[i].second)
            if (i < nodes.lastIndex) {
                drawPdfArrow(canvas, nx + boxW, y + boxH / 2f, nx + boxW + gap, y + boxH / 2f, COLOR_ACCENT)
            }
        }
    }

    fun renderPage13ExpandedBenchmarking(
        doc: android.graphics.pdf.PdfDocument,
        pageNum: Int,
        renderHeader: (Canvas) -> Unit,
        renderFooter: (Canvas, Int) -> Unit,
        drawBadge: (Canvas, Float, Float, Float, Float, String, Int, Int) -> Unit,
        drawCard: (Canvas, RectF, Int, Int) -> Unit
    ) {
        val page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 345f, 18f, "ROZDZIAŁ 12: PORÓWNANIE 8 SYSTEMÓW KOMERCYJNYCH (2026)", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 13.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("KapiKluska vs Komercyjne Programy WMS, E-Commerce i ERP", 40f, 96f, paint)

        // Visual Feature Matrix Table
        val matBox = RectF(40f, 108f, 555f, 294f)
        drawCard(canvas, matBox, Color.rgb(248, 250, 252), COLOR_ACCENT)
        paint.color = COLOR_PRIMARY
        paint.textSize = 8.4f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("MATRYCA MOŻLIWOŚCI TECHNICZNYCH I MODELI CENOWYCH (STAN NA 2025/2026):", 50f, 123f, paint)

        val headerY = 132f
        paint.color = Color.rgb(226, 232, 240)
        canvas.drawRect(48f, headerY, 547f, headerY + 16f, paint)
        paint.color = COLOR_PRIMARY
        paint.textSize = 6.8f
        canvas.drawText("PLATFORMA", 54f, headerY + 11f, paint)
        canvas.drawText("OFFLINE", 198f, headerY + 11f, paint)
        canvas.drawText("CFS/PLOMBY", 242f, headerY + 11f, paint)
        canvas.drawText("AI OCR", 298f, headerY + 11f, paint)
        canvas.drawText("ZPL/ET.", 342f, headerY + 11f, paint)
        canvas.drawText("ERP/FK", 386f, headerY + 11f, paint)
        canvas.drawText("MODEL CENOWY", 434f, headerY + 11f, paint)

        val matrixRows = listOf(
            MatrixPdfRow("KapiKluska WMS & Global v1.4", true, true, true, true, false, "0 zł lic./stan.*"),
            MatrixPdfRow("Base.com (dawniej BaseLinker)", false, false, false, true, false, "279 zł+0,99/zam."),
            MatrixPdfRow("InsERT Sello NX", false, false, false, true, false, "299 zł/rok + pkt"),
            MatrixPdfRow("Odoo Enterprise (Inv.+Barcode)", false, false, false, true, true, "~25–61$/uż/mc"),
            MatrixPdfRow("Comarch WMS (Optima / XL)", true, false, false, true, true, "Wycena partnera"),
            MatrixPdfRow("Streamsoft Verto / Prestiż WMS", true, false, false, true, true, "50–150k+ wdroż."),
            MatrixPdfRow("Qguar WMS Pro / Asseco WMS", true, true, false, true, true, "100–500k+ wdroż."),
            MatrixPdfRow("SAP EWM (S/4HANA Embedded)", true, true, false, true, true, "Enterprise EUR")
        )
        var my = headerY + 16f
        for (i in matrixRows.indices) {
            val r = matrixRows[i]
            paint.color = if (i == 0) Color.rgb(220, 252, 231) else if (i % 2 == 1) Color.WHITE else COLOR_BG_ROW_EVEN
            canvas.drawRect(48f, my, 547f, my + 16.5f, paint)

            paint.color = if (i == 0) COLOR_SUCCESS else COLOR_TEXT_MAIN
            paint.textSize = 6.9f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, if (i == 0) Typeface.BOLD else Typeface.NORMAL)
            canvas.drawText(r.name, 54f, my + 11f, paint)

            drawStatusDot(canvas, 212f, my + 8.5f, r.offline)
            drawStatusDot(canvas, 260f, my + 8.5f, r.cfs)
            drawStatusDot(canvas, 311f, my + 8.5f, r.ai)
            drawStatusDot(canvas, 355f, my + 8.5f, r.zpl)
            drawStatusDot(canvas, 400f, my + 8.5f, r.erp)

            paint.color = if (i == 0) COLOR_SUCCESS else COLOR_TEXT_MUTED
            paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            paint.textSize = 6.6f
            canvas.drawText(r.price, 434f, my + 11f, paint)
            my += 16.5f
        }
        paint.color = COLOR_TEXT_MUTED
        paint.textSize = 6.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        canvas.drawText("* KapiKluska ma 0 zł opłat licencyjnych za stanowisko; koszt obejmuje wytworzenie kodu (~75k AI) i zużycie Firebase/Gemini powyżej limitu Free.", 50f, 286f, paint)

        // Detailed 8 Comparator Summaries (2 columns x 4 rows)
        val cards = listOf(
            Triple("1. Base.com (BaseLinker) [e-commerce SaaS]", "279 zł + 0,99 zł/zam. (Freemium <=100 zam.).\n+ Integracje kurier/sklep, Asystent Pakowania.\n- Koszt rośnie z wolumenem; brak Gate CFS/offline.", COLOR_ACCENT),
            Triple("2. InsERT Sello NX [mikro / MŚP handel]", "299 zł netto/rok + InsPunkty (0,5 pkt/zam.).\n+ Bardzo niski próg startowy dla paczek w PL.\n- Brak obsługi kontenerów CFS/T1, zależne od ERP.", COLOR_SUCCESS),
            Triple("3. Odoo Enterprise (Inventory + Barcode)", "~24,9–61 USD/uż./mc (Light ~8,9 USD); TCO ~95–160k.\n+ Moduł Barcode w pakiecie, pełny ERP i API.\n- Wymaga prac wdrożeniowych przy CFS i pracy offline.", COLOR_WARNING),
            Triple("4. Comarch WMS (Zarządzanie + Magazynier)", "Chmura od ~500–600 zł/mc + wdrożenie 60–130 tys. zł.\n+ Ścisłe powiązanie z Comarch ERP, GS1/SSCC.\n- Uzależnienie od ERP Comarch, wysoki koszt zmian.", COLOR_ACCENT),
            Triple("5. Streamsoft Verto / Prestiż WMS", "Wdrożenie ERP+WMS typowo 50–150+ tys. zł netto.\n+ Wspólna baza ERP+WMS, Android, obsługa RTLS.\n- Ciężkie jako punktowe narzędzie dla 6 stanowisk.", COLOR_PURPLE),
            Triple("6. Qguar WMS Pro / Asseco Softlab WMS", "Qguar od ~100–150k, Asseco 60–500+ tys. zł netto.\n+ Automatyka high-bay, 3PL, złożone reguły FEFO.\n- Przewymiarowane budżetowo i czasowo dla 6 tel.", COLOR_ALERT),
            Triple("7. Zebra TC22 + Zebra DNA Cloud MDM", "TC22 ~3 200–4 500 zł/szt. + DNA Cloud ~50–65 USD/3l.\n+ Fizyczny laser 1D/2D i obudowa IP65/68 na rampę.\n- Podnosi TCO floty 6 urządzeń o ~25–35 tys. zł.", COLOR_WARNING),
            Triple("8. SAP EWM (S/4HANA Basic / Advanced)", "Basic w core S/4HANA; Advanced osobna licencja.\n+ Globalny standard korporacyjny i MFS automatyki.\n- Całkowicie poza budżetem małego/średniego CFS.", COLOR_ALERT)
        )

        val colWidth = 252f
        val cardH = 112f
        val startY = 304f
        for (idx in cards.indices) {
            val col = idx % 2
            val row = idx / 2
            val cx = 40f + col * (colWidth + 11f)
            val cy = startY + row * (cardH + 8f)
            drawCard(canvas, RectF(cx, cy, cx + colWidth, cy + cardH), Color.WHITE, cards[idx].third)
            paint.color = cards[idx].third
            paint.textSize = 7.6f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(cards[idx].first, cx + 8f, cy + 16f, paint)

            paint.color = COLOR_TEXT_MAIN
            paint.textSize = 6.9f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            val lines = cards[idx].second.split("\n")
            var ly = cy + 34f
            for (line in lines) {
                canvas.drawText(line, cx + 8f, ly, paint)
                ly += 21f
            }
        }

        doc.finishPage(page)
    }

    fun renderPage14SourcesAndMethodology(
        doc: android.graphics.pdf.PdfDocument,
        pageNum: Int,
        renderHeader: (Canvas) -> Unit,
        renderFooter: (Canvas, Int) -> Unit,
        drawBadge: (Canvas, Float, Float, Float, Float, String, Int, Int) -> Unit,
        drawCard: (Canvas, RectF, Int, Int) -> Unit
    ) {
        val page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 345f, 18f, "ROZDZIAŁ 13: RZETELNE ŹRÓDŁA, CENNIKI I METODOLOGIA", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 13.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Weryfikowalny Wykaz Źródeł Danych i Granice Szacunków", 40f, 96f, paint)

        val boxMethod = RectF(40f, 110f, 555f, 224f)
        drawCard(canvas, boxMethod, Color.rgb(248, 250, 252), COLOR_SUCCESS)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.0f
        canvas.drawText("Zasady Rzetelności Audytu (Rozdział Faktów od Estymacji):", 52f, 128f, paint)
        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 7.7f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val mLines = listOf(
            "• Fakty z repozytorium: baseline ed32174 → 9cdea5a (17 commitów, 39 plików); hist. CI 50435194671 PASS.",
            "  Weryfikacja lokalna 21.12.2026: build-web-panels, validate-firestore-config (7/7), compile_applet, testy JVM.",
            "  Uwaga: plik .github/workflows/pages.yml został usunięty z repozytorium (brak aktywnego deployu Pages).",
            "• Cenniki publiczne dostawców: użyto oficjalnie publikowanych stawek SaaS/Cloud (Base.com, Sello NX, Odoo,",
            "  Firebase Blaze, Gemini API, katalogów dystrybucji Zebra TC22 / DNA Cloud).",
            "• Wyceny ofertowe WMS: Comarch, Streamsoft, Qguar, Asseco i SAP nie publikują cenników detalicznych — podane kwoty",
            "  to orientacyjne widełki wdrożeń partnerskich w Polsce (2025/2026), zawsze wymagające indywidualnej oferty."
        )
        var my = 145f
        for (l in mLines) {
            canvas.drawText(l, 52f, my, paint)
            my += 13.5f
        }

        // Sources Table
        val tableY = 238f
        paint.color = COLOR_PRIMARY
        canvas.drawRect(40f, tableY, 555f, tableY + 20f, paint)
        paint.color = Color.WHITE
        paint.textSize = 7.4f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("OBSZAR / SYSTEM", 48f, tableY + 13f, paint)
        canvas.drawText("KLASA DANYCH", 185f, tableY + 13f, paint)
        canvas.drawText("KONKRETNE ŹRÓDŁO / PUBLIKACJA", 285f, tableY + 13f, paint)

        val srcRows = listOf(
            Triple("KapiKluska WMS", "FAKT Z KODU", "stan 21.12.2026 + hist. CI run 50435194671 (9cdea5a); pages.yml usunięty"),
            Triple("Firebase Blaze & Firestore", "CENNIK PUBL.", "firebase.google.com/pricing (Free: 50k reads, 20k writes, 1 GiB/dzień)"),
            Triple("Google Gemini API", "CENNIK PUBL.", "ai.google.dev/pricing (płatność per 1M tokenów, bez trenowania w Paid Tier)"),
            Triple("Base.com (BaseLinker)", "CENNIK PUBL.", "base.com / openlinker.io / easyitem.com (279 zł + 0,99 zł/zam. Business)"),
            Triple("InsERT Sello NX", "CENNIK PUBL.", "insert.com.pl / sello.pl (299 zł netto/rok + 0,5 InsPunkta / zamówienie)"),
            Triple("Odoo Enterprise WMS", "CENNIK PUBL.", "odoo.com/pricing & odoo.com/documentation (Standard/Custom per user)"),
            Triple("Comarch WMS", "DOK. + PARTNER", "pomoc.comarch.pl/wms + systemy-mobilne.pl / kotrak.com (wycena partnera)"),
            Triple("Streamsoft Verto / Prestiż", "DOK. + PARTNER", "streamsoft.pl (specyfikacja ERP+WMS, RTLS) + estymacje integratorów PL"),
            Triple("Qguar WMS / Asseco WMS", "DOK. + PARTNER", "quantum-software.com & assecobs.pl + budżety projektowe integratorów PL"),
            Triple("SAP EWM (S/4HANA)", "DOK. OFICJALNA", "sap.com (podział Embedded Basic vs płatny Advanced / Decentralized)"),
            Triple("Zebra TC22 & DNA Cloud", "DYSTRYBUCJA", "zebrasklep.pl, bcmarket.pl (TC22 PL) & ers-online.co.uk (DNA Cloud 3YR)")
        )
        var sy = tableY + 20f
        for (i in srcRows.indices) {
            val row = srcRows[i]
            paint.color = if (i % 2 == 0) COLOR_BG_ROW_EVEN else Color.WHITE
            canvas.drawRect(40f, sy, 555f, sy + 24f, paint)

            paint.color = COLOR_PRIMARY
            paint.textSize = 7.0f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(row.first, 48f, sy + 15f, paint)

            paint.color = if (row.second == "FAKT Z KODU" || row.second == "CENNIK PUBL.") COLOR_SUCCESS else COLOR_ACCENT
            paint.textSize = 6.7f
            canvas.drawText(row.second, 185f, sy + 15f, paint)

            paint.color = COLOR_TEXT_MAIN
            paint.textSize = 6.9f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(row.third, 285f, sy + 15f, paint)
            sy += 24f
        }

        val boxDisclaimer = RectF(40f, sy + 16f, 555f, 775f)
        drawCard(canvas, boxDisclaimer, Color.rgb(255, 251, 235), COLOR_WARNING)
        paint.color = COLOR_WARNING
        paint.textSize = 8.8f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Czego Audyt Świadomie NIE Zmyśla (Transparentne Luki Danych):", 52f, sy + 36f, paint)
        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 7.6f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        canvas.drawText("1. Brak zwrotu ROI w miesiącach — nie wykonano jeszcze chronometrażu czasu pakowania przed i po wdrożeniu.", 52f, sy + 56f, paint)
        canvas.drawText("2. Brak realnych rachunków Firebase/Gemini z 6-telefonowej zmiany — podano limity Free Tier + rezerwy TCO.", 52f, sy + 72f, paint)
        canvas.drawText("3. Brak certyfikacji bezpieczeństwa 3P (pentest/RODO) — ocena bezpieczeństwa bazuje wyłącznie na kodzie.", 52f, sy + 88f, paint)
        canvas.drawText("4. Kurs USD/PLN (~4,0 zł) dla Odoo/Firebase/Zebra DNA Cloud ma charakter orientacyjny na 12.2026.", 52f, sy + 104f, paint)

        doc.finishPage(page)
    }

    fun renderPage15PotentialAndScalingAssessment(
        doc: android.graphics.pdf.PdfDocument,
        pageNum: Int,
        renderHeader: (Canvas) -> Unit,
        renderFooter: (Canvas, Int) -> Unit,
        drawBadge: (Canvas, Float, Float, Float, Float, String, Int, Int) -> Unit,
        drawCard: (Canvas, RectF, Int, Int) -> Unit
    ) {
        val page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 345f, 18f, "ROZDZIAŁ 14: OCENA ZADATKÓW & POTENCJAŁ ROZWOJOWY", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 13.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Ocena Zadatków Architektonicznych i Mapa Skalowania Produktu", 40f, 96f, paint)

        // Overall Potential Card + Bar Chart
        val boxChart = RectF(40f, 110f, 555f, 340f)
        drawCard(canvas, boxChart, Color.rgb(248, 250, 252), COLOR_SUCCESS)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.0f
        canvas.drawText("OCENA ZADATKÓW W 6 WYMIARACH (ŚREDNIA WAŻONA POTENCJAŁU: 8.2 / 10):", 52f, 129f, paint)

        val dims = listOf(
            Triple("1. Ekonomia skalowania na stanowiska (0 zł/seat)", 9.2f, COLOR_SUCCESS),
            Triple("2. Architektura Offline-First (WAL + Room SyncQueue)", 9.0f, COLOR_SUCCESS),
            Triple("3. AI Vision & Dual App ID (samoocena)", 8.5f, COLOR_ACCENT),
            Triple("4. Warstwa IoT, ZPL II TCP 9100 & HTTP :8080", 8.4f, COLOR_ACCENT),
            Triple("5. Higiena Security / Play (Keystore + Zero-Trust)", 7.8f, COLOR_PURPLE),
            Triple("6. Gotowość Multi-Tenant SaaS & Dwukierunkowe ERP", 5.8f, COLOR_WARNING)
        )
        var cy = 144f
        for (d in dims) {
            paint.color = COLOR_TEXT_MAIN
            paint.textSize = 7.6f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(d.first, 52f, cy + 11f, paint)

            val trackLeft = 310f
            val trackW = 190f
            paint.color = Color.rgb(226, 232, 240)
            canvas.drawRoundRect(RectF(trackLeft, cy, trackLeft + trackW, cy + 14f), 4f, 4f, paint)
            paint.color = d.third
            canvas.drawRoundRect(RectF(trackLeft, cy, trackLeft + (d.second / 10f) * trackW, cy + 14f), 4f, 4f, paint)

            paint.color = COLOR_PRIMARY
            paint.textSize = 7.8f
            canvas.drawText("${d.second} / 10", trackLeft + trackW + 8f, cy + 11f, paint)
            cy += 30f
        }

        // Strengths vs Bottlenecks to Commercialize
        val boxStrengths = RectF(40f, 352f, 555f, 558f)
        drawCard(canvas, boxStrengths, Color.rgb(241, 245, 249), COLOR_BORDER)
        paint.color = COLOR_SUCCESS
        paint.textSize = 9.2f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("14.1. Gdzie Aplikacja Ma Najmocniejsze Zadatki (Realna Przewaga):", 52f, 372f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 7.8f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val sLines = listOf(
            "• Wyspecjalizowana nisza Gate CFS + Paczki + T1/MRN: Poza dużymi systemami klasy Qguar/SAP większość",
            "  programów MŚP nie ma gotowej obsługi alejek kontenerowych, plomb, C.I.R., wag sumarycznych i T1 w 1 aplikacji.",
            "• Odporność na halę bez Wi-Fi: Podwójny Outbox (SQLite WAL + Room SyncQueue) bije webowe panele SaaS na rampie.",
            "• Brak podatku od rozwoju zespołu: Dodanie 10. czy 15. operatora na Androidzie nie generuje opłaty licencyjnej/seat.",
            "• Szybka adopcja w terenie: Polski TTS, 7-PCM AudioTrack, skaner 720p/1080p i motyw Obsidian Steel ułatwiają pracę.",
            "• Architektura gotowa pod rozbudowę IoT: Moduł ZPL i LAN :8080 można łatwo rozszerzyć o wagi BLE GATT i bramy RFID."
        )
        var sy = 392f
        for (l in sLines) {
            canvas.drawText(l, 52f, sy, paint)
            sy += 24f
        }

        val boxRoadmap = RectF(40f, 570f, 555f, 775f)
        drawCard(canvas, boxRoadmap, Color.rgb(248, 250, 252), COLOR_WARNING)
        paint.color = COLOR_WARNING
        paint.textSize = 9.2f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("14.2. Co Domknąć, Aby Wykorzystać Pełny Potencjał (Kamienie Milowe):", 52f, 590f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 7.8f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val rLines = listOf(
            "1. Pilotaż 8h na fizycznej hali (priorytet #1): test 6 smartfonów + klona Dual App + realny wydruk Zebra ZM600.",
            "2. Konektor ERP API (priorytet #2): mostek REST/Webhook do Comarch Optima / Subiekt nexo / SAP zamiast ręcznego CSV.",
            "3. Izolacja Multi-Tenant (priorytet #3): prefiks tenantId w Firestore/Storage, jeśli produkt ma trafić do wielu firm.",
            "4. Pomiar KPI przed/po + zewnętrzny pentest 3P: zebranie realnych metryk czasu pracy oraz audyt RODO/NIS-2."
        )
        var ry = 614f
        for (l in rLines) {
            canvas.drawText(l, 52f, ry, paint)
            ry += 28f
        }
        drawBadge(canvas, 52f, 738f, 330f, 18f, "WERDYKT ZADATKÓW: WYSOKI POTENCJAŁ NISZOWY (8.2 / 10)", COLOR_SUCCESS, Color.WHITE)

        doc.finishPage(page)
    }

    private fun drawVectorNode(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        borderColor: Int,
        bgColor: Int,
        title: String,
        subtitle: String
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(x, y, x + w, y + h)
        paint.color = bgColor
        canvas.drawRoundRect(rect, 5f, 5f, paint)

        paint.color = borderColor
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.2f
        canvas.drawRoundRect(rect, 5f, 5f, paint)

        // Left vertical accent stripe
        paint.style = Paint.Style.FILL
        paint.color = borderColor
        canvas.drawRoundRect(RectF(x, y, x + 4f, y + h), 3f, 3f, paint)

        paint.color = COLOR_PRIMARY
        paint.textSize = 7.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText(title, x + 8f, y + 14f, paint)

        paint.color = COLOR_TEXT_MUTED
        paint.textSize = 6.3f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        canvas.drawText(subtitle, x + 8f, y + 26.5f, paint)
    }

    private fun drawPdfArrow(
        canvas: Canvas,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        color: Int
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            strokeWidth = 1.4f
            style = Paint.Style.STROKE
        }
        canvas.drawLine(x1, y1, x2, y2, paint)

        val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        val path = Path()
        val dx = x2 - x1
        val dy = y2 - y1
        if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) {
            val dir = if (dx >= 0f) 1f else -1f
            path.moveTo(x2, y2)
            path.lineTo(x2 - 5f * dir, y2 - 3f)
            path.lineTo(x2 - 5f * dir, y2 + 3f)
        } else {
            val dir = if (dy >= 0f) 1f else -1f
            path.moveTo(x2, y2)
            path.lineTo(x2 - 3f, y2 - 5f * dir)
            path.lineTo(x2 + 3f, y2 - 5f * dir)
        }
        path.close()
        canvas.drawPath(path, headPaint)
    }

    private fun drawStatusDot(canvas: Canvas, cx: Float, cy: Float, supported: Boolean) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = if (supported) COLOR_SUCCESS else Color.rgb(203, 213, 225)
        canvas.drawCircle(cx, cy, 4.2f, paint)
    }

    private data class MatrixPdfRow(
        val name: String,
        val offline: Boolean,
        val cfs: Boolean,
        val ai: Boolean,
        val zpl: Boolean,
        val erp: Boolean,
        val price: String
    )
}
