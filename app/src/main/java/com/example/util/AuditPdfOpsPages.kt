package com.example.util

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.util.AuditReportPdfGenerator.COLOR_ACCENT
import com.example.util.AuditReportPdfGenerator.COLOR_ACCENT_LIGHT
import com.example.util.AuditReportPdfGenerator.COLOR_ALERT
import com.example.util.AuditReportPdfGenerator.COLOR_BG_ROW_EVEN
import com.example.util.AuditReportPdfGenerator.COLOR_CARD_BG
import com.example.util.AuditReportPdfGenerator.COLOR_PRIMARY
import com.example.util.AuditReportPdfGenerator.COLOR_PURPLE
import com.example.util.AuditReportPdfGenerator.COLOR_SUCCESS
import com.example.util.AuditReportPdfGenerator.COLOR_TEXT_MAIN
import com.example.util.AuditReportPdfGenerator.COLOR_WARNING
import com.example.util.AuditReportPdfGenerator.PAGE_HEIGHT
import com.example.util.AuditReportPdfGenerator.PAGE_WIDTH
import com.example.util.AuditReportPdfGenerator.drawBadge
import com.example.util.AuditReportPdfGenerator.drawCard
import com.example.util.AuditReportPdfGenerator.renderFooter
import com.example.util.AuditReportPdfGenerator.renderHeader

/**
 * Strony 6–12 audytu technicznego PDF:
 * Skaner & Firebase AI Logic, Audio PCM/TTS & Poczta, Bazy danych,
 * Serwer HTTP :8080, Zebra ZM600, Cyberbezpieczenstwo oraz Plan BCP/DR.
 */
internal object AuditPdfOpsPages {

    // =========================================================================
    // STRONA 6: SKANER CAMERAX + ML KIT & DUAL-AI OCR
    // =========================================================================
    fun renderPage6ScannerAndDualAiVision(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 315f, 18f, "ROZDZIAŁ 5: SKANER ML KIT & FIREBASE AI LOGIC", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Silnik skanera oraz pipeline Firebase AI Logic", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 290f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("5.1. Optoelektroniczny Skaner Kodów (Wspólny w Paczkach i Gate E-Brama)", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val scLines = listOf(
            "• Silnik: Google CameraX ResolutionSelector (720p / 1080p HD) + ML Kit Barcode (<45 ms).",
            "• Formaty: Code 128, Code 39, EAN-13, EAN-8, QR Code, Data Matrix, PDF417, ITF.",
            "• Ergonomia skanera v1.4: pojedynczy / ciągły tryb, ujednolicony odstęp 1–5s (bez duplikatu),",
            "  rememberUpdatedState w analizatorze klatek, latarka LED i cichy celownik HUD bez migotania.",
            "• Gate E-Brama bez AI Foto: szybka weryfikacja kodów 1D/2D bez narzutu analizy obrazu."
        )
        var y1 = 150f
        for (l in scLines) {
            canvas.drawText(l, 52f, y1, paint)
            y1 += 15f
        }
        AuditPdfMarketAndSchemas.drawVectorDataPipelineStrip(canvas, 52f, 244f, 491f)

        val boxChart = RectF(40f, 302f, 555f, 476f)
        drawCard(canvas, boxChart)
        paint.color = COLOR_PRIMARY
        paint.textSize = 8.6f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("ORIENTACYJNE CZASY DEKODOWANIA SDK (SZACUNEK — BEZ POMIARU NA HALI)", 52f, 322f, paint)

        val chartData = listOf(
            Triple("KapiKluska CameraX + ML Kit", 45f, COLOR_SUCCESS),
            Triple("Sprzętowy Laser (typowy kolektor)", 35f, COLOR_ACCENT),
            Triple("Starsze biblioteki ZXing", 180f, COLOR_ALERT),
            Triple("Skaner JS w przeglądarce", 260f, COLOR_WARNING)
        )
        var cy = 340f
        for (item in chartData) {
            paint.color = COLOR_TEXT_MAIN
            paint.textSize = 8f
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(item.first, 52f, cy + 12f, paint)
            val barW = (item.second / 300f) * 280f
            paint.color = item.third
            canvas.drawRoundRect(RectF(220f, cy, 220f + barW, cy + 16f), 3f, 3f, paint)
            paint.color = COLOR_PRIMARY
            canvas.drawText("~${item.second.toInt()} ms (szac.)", 228f + barW, cy + 12f, paint)
            cy += 29f
        }

        val boxAi = RectF(40f, 488f, 555f, 775f)
        drawCard(canvas, boxAi)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("5.2. Firebase AI Logic (Gemini Helium & 3.5 Flash Lite) — Free Tier", 52f, 508f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.0f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val aiLines = listOf(
            "• Firebase AI Logic SDK: Główny model gemini-helium (ThinkingLevel.LOW, Schema.array(",
            "  Schema.obj), maxOutputTokens=8192, auto-retry HIGH przy błędach/niskiej pewności).",
            "• Automatyczny Fallback Modelowy: Przy błędach 429/503/504/timeout przełącza",
            "  na gemini-3.5-flash-lite (ThinkingLevel.MINIMAL, 35 s), bez retry na błędach 400/403.",
            "• Kompresja & Manifesty: max 1600 px, JPEG 0.82 (<7 MB) i nakładkowe paski dla",
            "  wysokich tabel (height/width > 2.2), bez przestarzałych temperature/top_p/top_k.",
            "• Firebase App Check (Debug/reCAPTCHA): Synchroniczny zapis tokena debugowego (.commit()).",
            "• RODO OpenAI Vision Opt-In + Uczciwy Confidence: Wysyłka do OpenAI wyłączona domyślnie,",
            "  a parser blokuje niepewne odczyty statusem WYMAGA POTWIERDZENIA (DO POTW.)."
        )
        var ay = 528f
        for (l in aiLines) {
            canvas.drawText(l, 52f, ay, paint)
            ay += 17f
        }

        paint.color = COLOR_PRIMARY
        paint.textSize = 8.2f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("BUDŻET CZASOWY I ODPORNOŚĆ PIPELINE'U FIREBASE AI LOGIC:", 52f, 704f, paint)
        val stages = listOf(
            Triple("1. Primary Stream (25s)", 145f, COLOR_ACCENT),
            Triple("2. Fallback 3.5-Flash-Lite (35s)", 175f, COLOR_SUCCESS),
            Triple("3. REST AIza/AQ. (60s)", 125f, COLOR_PURPLE)
        )
        var sx = 52f
        for (st in stages) {
            drawBadge(canvas, sx, 718f, st.second, 20f, st.first, COLOR_ACCENT_LIGHT, st.third)
            sx += st.second + 14f
        }

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 7: AKUSTYKA AUDIOTRACK PCM, TTS PL & POCZTA IMAP/SMTPS
    // =========================================================================
    fun renderPage7AudioPcmTtsAndMail(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 290f, 18f, "ROZDZIAŁ 6: AKUSTYKA PCM, TTS PL & POCZTA", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Silnik AudioTrack PCM, Komunikaty Głosowe TTS i Poczta Mail", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 380f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("6.1. Synteza AudioTrack PCM, TTS oraz Usunięcie Nasłuchu Mikrofonowego (STT)", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val audioLines = listOf(
            "• Studyjna Synteza 6-Waveform AudioTrack PCM (44.1 kHz): Zserializowany pojedynczy slot",
            "  odtwarzania (zero wyczerpania miksera), wstępny pre-warm buforów IO, miękka saturacja tanh",
            "  oraz płynne obwiednie cosinusowe bez trzasków i opóźnień I/O:",
            "  - SUKCES / SYNC / COMPLETE: harmoniczne akordy z nakładającym się wybrzmieniem.",
            "  - TAP (playBeepTap): subtelny impuls dotykowy zsynchronizowany z haptyką interfejsu.",
            "  - DUPLIKAT / OSTRZEŻENIE / BŁĄD: dwuton ostrzegawczy lub niski alarm z mocną wibracją.",
            "• Ujednolicony Polski Syntezator Mowy (TextToSpeech): Czyta destynacje ('PATON', 'B25',",
            "  'ZOSTAJE'), postęp załadunku ('Załadowano 3 z 5') oraz komunikaty błędów rampy.",
            "• Świadome Usunięcie Nasłuchu STT (RECORD_AUDIO): Brak uprawnienia mikrofonu eliminuje",
            "  fałszywe komendy w głośnym środowisku przeładunkowym i wzmacnia zgodność z RODO/Play."
        )
        var y1 = 152f
        for (l in audioLines) {
            canvas.drawText(l, 52f, y1, paint)
            y1 += 17f
        }

        val box2 = RectF(40f, 395f, 555f, 600f)
        drawCard(canvas, box2)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("6.2. Automatyzacja Poczty Operacyjnej (IMAP SSL 993 & SMTPS 465)", 52f, 415f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val mailLines = listOf(
            "• Odbiór Awizacji IMAP (ImapService): Połączenie SSL/TLS na porcie 993 (Gmail, Outlook, Onet/WP),",
            "  filtrowanie po temacie, treści i załącznikach z automatycznym parsowaniem list AWB do bufora.",
            "• Wysyłka Raportów Dobowych i Audytów PDF: Załączniki CSV (UTF-8 z BOM dla MS Excel) oraz",
            "  natywne raporty PDF przesyłane bezpośrednio z aplikacji lub lokalnego serwera.",
            "• Ochrona Danych Logowania: Hasła aplikacji IMAP są szyfrowane w Android Keystore (SecureVault)",
            "  i całkowicie wykluczone z raportów diagnostycznych oraz eksportu konfiguracji."
        )
        var y2 = 435f
        for (l in mailLines) {
            canvas.drawText(l, 52f, y2, paint)
            y2 += 17f
        }

        val box3 = RectF(40f, 615f, 555f, 775f)
        drawCard(canvas, box3, Color.rgb(248, 250, 252), COLOR_SUCCESS)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Porównanie Spójności Audio Pomiędzy Modułami:", 52f, 635f, paint)
        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        canvas.drawText("• Wspólny przełącznik wyciszenia i głośności TTS zsynchronizowany między Paczki i GateScreen.", 52f, 656f, paint)
        canvas.drawText("• Opcjonalna synteza OpenAI TTS (po wpisaniu klucza w SecureVault) z automatycznym cache 24h.", 52f, 674f, paint)
        canvas.drawText("• Zero alokacji ciężkich zasobów audio podczas pracy wielogodzinnej — brak wycieków AudioTrack.", 52f, 692f, paint)

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 8: TRWAŁOŚĆ DANYCH, SCHEMATY BAZ I HIGIENA CACHE
    // =========================================================================
    fun renderPage8DatabaseIntegrityAndCache(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 285f, 18f, "ROZDZIAŁ 7: BAZY DANYCH & HIGIENA PAMIĘCI", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Trwałość Danych (SQLite WAL + Firestore) i Zarządzanie Cache", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 325f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("7.1. Dwuwarstwowa Pamięć Hybrydowa: SQLite WAL + Cloud Firestore", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val dbLines = listOf(
            "• GateStore (SQLiteOpenHelper w trybie WAL): Relacyjna baza operacji kontenerowych z indeksami",
            "  na kodach jednostek oraz tabelą gate_outbox zapewniającą atomowość offline.",
            "• Paczki (Room SyncQueueDatabase + FirestoreRepository): Trwała kolejka SyncQueueDao z retry/",
            "  backoff oraz deterministyczny PackageOfflineSnapshotMerger chroniący niezsynchronizowane zmiany.",
            "• AtypicalRepository: Izolowana kolekcja atypical_records dla zgłoszeń celnych T1/MRN.",
            "• Ochrona przed kolizjami: Weryfikacja duplikatów AWB i E-Bramy oraz równoległe scalanie",
            "  zdalnych zmian pod Mutex w kolejności bezpiecznej dla relacji dostawa -> jednostka -> wydanie."
        )
        var y1 = 152f
        for (l in dbLines) {
            canvas.drawText(l, 52f, y1, paint)
            y1 += 17f
        }

        val boxSchema = RectF(40f, 340f, 555f, 555f)
        drawCard(canvas, boxSchema, Color.rgb(248, 250, 252), COLOR_ACCENT)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.2f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("SCHEMAT KLUCZOWYCH MODELI DANYCH (KOTLIN DATA CLASSES):", 52f, 360f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 7.3f
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        val schema = listOf(
            "data class PackageModel(id, awb, colli, weight, scanned, status, dest, dateIn, dateOut, source)",
            "data class GateDelivery(id, refCode, mode /* EXPORT|IMPORT */, fileRef, hbl, shipper, alley,",
            "                        totalWeightKg, hasAdr, adrUn, cirStatus, createdBy, updatedAt)",
            "data class GateUnit(id, deliveryId, barcode, unitType, weightKg, alley, sealNo, state, updatedAt)",
            "data class GateDispatch(id, deliveryId, dispatchRef, trailerNo, containerNo, sealNo, ramp,",
            "                        totalWeightKg, completedAt, reopenedCount, updatedAt)",
            "data class AtypicalRecord(id, groupCode /* KK-NST */, trackingNo, mrn, notes, createdAt)"
        )
        var sy = 382f
        for (l in schema) {
            canvas.drawText(l, 50f, sy, paint)
            sy += 17f
        }

        val boxCache = RectF(40f, 570f, 555f, 775f)
        drawCard(canvas, boxCache)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("7.2. Automatyczna Higiena Pamięci Podręcznej (24h TTL) & Odświeżanie", 52f, 590f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val cacheLines = listOf(
            "• Automatyczne Czyszczenie Przy Starcie (pruneTempCacheFiles): Usuwa tymczasowe pliki starsze",
            "  niż 24h (tts_openai_*.mp3, tymczasowe raporty PDF/HTML w cacheDir oraz stare eksporty CSV).",
            "• Ochrona Dowodów Gate (gate_camera_cache): Katalog zdjęć przed wysłaniem do Firebase Storage",
            "  jest bezwzględnie chroniony przed automatycznym usunięciem aż do potwierdzenia uploadu.",
            "• Przycisk 'Odśwież pamięć podręczną' (SummaryTab): Pozwala operatorowi bezpiecznie odświeżyć",
            "  cache i ponownie pobrać aktualne dane chmurowe bez wylogowywania ani utraty bazy."
        )
        var cy = 612f
        for (l in cacheLines) {
            canvas.drawText(l, 52f, cy, paint)
            cy += 17f
        }

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 9: SERWER HTTP :8080 & CONTROL TOWER
    // =========================================================================
    fun renderPage9HttpServerAndControlTower(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 275f, 18f, "ROZDZIAŁ 8: SERWER HTTP :8080 & WEB PANEL", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Wbudowany Serwer HTTP :8080 i Offline Control Tower", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 325f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("8.1. Autonomiczna Dyspozytornia PC w Sieci LAN bez Zewnętrznego Chmury WWW", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val httpLines = listOf(
            "• Demon gniazdowy ServerSocket HTTP/1.1 na porcie 8080 (LocalWebServer.kt) obsługujący równolegle",
            "  przeglądarki dyspozytorów (Chrome/Edge) w sieci Wi-Fi magazynu oraz lokalny WebView w aplikacji.",
            "• 100% Zasoby Offline (/vendor/*): Tailwind CSS, Lucide Icons, Chart.js, JsBarcode oraz fonty",
            "  Plus Jakarta Sans i JetBrains Mono serwowane są z lokalnego katalogu assets/vendor (zero CDN).",
            "• Pełne wsparcie UTF-8 (np. polskie znaki w żądaniach POST /api/bulk_update) i nagłówki CORS.",
            "• Dynamiczny Audyt PDF (/audyt.pdf): Endpoint generuje i strumieniuje zawsze bieżącą,",
            "  18-stronicową wersję raportu technicznego bezpośrednio do przeglądarki lub do pobrania."
        )
        var y1 = 152f
        for (l in httpLines) {
            canvas.drawText(l, 52f, y1, paint)
            y1 += 17f
        }

        val boxEp = RectF(40f, 340f, 555f, 575f)
        drawCard(canvas, boxEp)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Specyfikacja Punktów Końcowych REST API Control Tower:", 52f, 360f, paint)

        val eps = listOf(
            Triple("GET /", "Pulpit dyspozytora HTML5 (admin_panel.html)", "200 OK"),
            Triple("GET /api/packages", "Lista JSON przesyłek + statystyki sektorów", "200 OK"),
            Triple("GET /api/logs", "Chronologiczny dziennik audytu operacyjnego", "200 OK"),
            Triple("POST /api/bulk_update", "Masowa zmiana statusów i sektorów z poziomu PC", "200 OK"),
            Triple("POST /api/add /delete", "Dodawanie i usuwanie pozycji przez dyspozytora", "200 OK"),
            Triple("GET /vendor/*", "Lokalne paczki JS i fonty (.js, .ttf)", "200 OK"),
            Triple("GET /audyt.pdf", "Aktualny 18-stronicowy Master Audyt PDF", "200 OK")
        )
        var epy = 384f
        for (ep in eps) {
            paint.color = COLOR_ACCENT
            paint.textSize = 7.8f
            paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            canvas.drawText(ep.first, 52f, epy, paint)
            paint.color = COLOR_TEXT_MAIN
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(ep.second, 210f, epy, paint)
            paint.color = COLOR_SUCCESS
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(ep.third, 495f, epy, paint)
            epy += 24f
        }

        val boxSec = RectF(40f, 590f, 555f, 775f)
        drawCard(canvas, boxSec, Color.rgb(248, 250, 252), COLOR_SUCCESS)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("Utwardzenie WebView & Mostka JS (WebAppBridge):", 52f, 610f, paint)
        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        canvas.drawText("• Wyłączone allowFileAccess i allowUniversalAccessFromFileURLs — brak dostępu do plików systemu.", 52f, 632f, paint)
        canvas.drawText("• Blokada nawigacji do obcych domen — WebView otwiera wyłącznie lokalny loopback 127.0.0.1.", 52f, 650f, paint)
        canvas.drawText("• Sanityzacja XSS (escapeHtml) po stronie panelu HTML oraz bezpieczny eksport CSV z BOM.", 52f, 668f, paint)

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 10: STEROWNIK ZEBRA ZM600 (ZPL II, SOCKET 9100) & IOT
    // =========================================================================
    fun renderPage10ZebraZm600AndIot(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 285f, 18f, "ROZDZIAŁ 9: STEROWNIK ZEBRA ZM600 ZPL II & IOT", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Przemysłowy Druk ZPL II (TCP 9100), Telemetria ~HS i Manifesty", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 355f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("9.1. Natywny Sterownik ZebraSocketService & Kreator Etykiet WYSIWYG", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val zLines = listOf(
            "• Kompilator ZPL II (203 DPI / 300 DPI): Bezpośrednia generacja komend ^XA...^XZ bez obcych SDK.",
            "• Formaty etykiet: 100x150 mm (kurier/paleta), 100x100 mm (jednostka Gate), 100x50 mm (regał/T1).",
            "• Kolejka Mutex TCP/IP 9100: Bezpieczny druk seryjny (wszystkie paczki widoku lub wielopaczki 1/N)",
            "  oraz druk etykiet jednostek E-Bramy i zbiorczych manifestów załadunku bezpośrednio z modułu Gate.",
            "• Diagnostyka sprzętowa ~HS (Host Status): Wykrywanie braku papieru, otwartej głowicy, braku",
            "  taśmy barwiącej (ribbon out) i pauzy drukarki przed wysłaniem zadania.",
            "• 7 Symbologii 1D/2D z Auto-Walidacją: Code 128 (^BC), Code 39 (^B3), EAN-13 (^BE), ITF-14 (^B2),",
            "  QR Code (^BQ), Data Matrix (^BX) i PDF417 (^B7) + podgląd Canvas WYSIWYG z numeracją {{SEQ}}.",
            "• Gotowość IoT BLE/RFID: Warstwa domenowa przystosowana do podłączenia wag BLE GATT oraz UHF RFID."
        )
        var y1 = 152f
        for (l in zLines) {
            canvas.drawText(l, 52f, y1, paint)
            y1 += 17f
        }

        val boxZpl = RectF(40f, 370f, 555f, 775f)
        drawCard(canvas, boxZpl, Color.rgb(248, 250, 252), COLOR_ACCENT)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.2f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("PRZYKŁAD WYGENEROWANEGO KODU ZPL II (ZEBRA ZM600 203 DPI):", 52f, 390f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 7.4f
        paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        val zpl = listOf(
            "^XA^CI28^PW800^LL1200^LH0,0^PON^PR4~SD20",
            "^FO24,24^GB752,1152,4^FS",
            "^FO42,42^A0N,34,32^FB560,1,0,L^FDKAPIKLUSKA GLOBAL & WMS^FS",
            "^FO24,110^GB752,186,186^FS^FO24,134^FR^A0N,132,132^FB752,1,0,C^FDGATE A3^FS",
            "^FO42,324^A0N,24,24^FDKOD E-BRAMY / AWB:^FS",
            "^FO36,352^A0N,56,52^FB728,1,0,C^FD794801750851^FS",
            "^FO135,420^BY3,2.5,184^BCN,184,Y,N,N^FD794801750851^FS",
            "^FO42,650^GB474,88,3^FS^FO56,660^A0N,22,22^FDWAGA / COLLI^FS",
            "^FO56,688^A0N,40,38^FD420.5 kg | 1/3 szt.^FS",
            "^FO546,650^BQN,2,6^FDQA,794801750851^FS",
            "^FO42,860^GB350,68,3^FS^FO54,868^A0N,20,20^FDDATA I GODZINA^FS",
            "^FO54,892^A0N,28,26^FD03.12.2026 14:30^FS",
            "^XZ"
        )
        var zy = 414f
        for (l in zpl) {
            canvas.drawText(l, 52f, zy, paint)
            zy += 20f
        }

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 11: CYBERBEZPIECZEŃSTWO, SECUREVAULT, ZERO-TRUST & PLAY POLICY
    // =========================================================================
    fun renderPage11SecurityVaultRulesNis2(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 295f, 18f, "ROZDZIAŁ 10: CYBERBEZPIECZEŃSTWO, NIS-2 & RODO", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("SecureVault AES-GCM, Zero-Trust Rules, NIS-2 i Google Play", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 345f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("10.1. Ochrona Sekretów (SecureVault) & Reguły Chmurowe Zero-Trust", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val secLines = listOf(
            "• Android Keystore AES-256-GCM (CredentialVault + SecureVault): Klucze Gemini, OpenAI i IMAP",
            "  są synchronizowane w sprzętowym schowku, a starsze wpisy plaintext zostają usunięte.",
            "• Pełne Wykluczenie z Kopii Zapasowych: Plik dta_secure_vault.xml oraz starsze magazyny są",
            "  wykluczone w backup_rules.xml i data_extraction_rules.xml (ochrona przed eksportem do chmury).",
            "• Zero Wycieku w Raportach Diagnostycznych: Raporty systemowe i logi maskują wszelkie sekrety",
            "  (brak nawet prefiksów kluczy API w raportach tekstowych i eksportach ustawień).",
            "• Zero-Trust Firestore & Storage Rules: Uwierzytelnienie Google Sign-In, ochrona /admins/{uid},",
            "  kontrola własności createdBy/updatedBy i limity zdjęć (<5 MB) zweryfikowane w emulatorze (9/9).",
            "• Auto Token-Refresh: Przy PERMISSION_DENIED aplikacja odświeża token ID i ponawia bezpiecznie."
        )
        var y1 = 152f
        for (l in secLines) {
            canvas.drawText(l, 52f, y1, paint)
            y1 += 17f
        }

        val box2 = RectF(40f, 360f, 555f, 540f)
        drawCard(canvas, box2)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("10.2. Zgodność z Dyrektywą NIS-2, RODO oraz Google Play Policy", 52f, 380f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        val nisLines = listOf(
            "• Minimalizacja Uprawnień (Least Privilege): Wyłącznie CAMERA, INTERNET, ACCESS_NETWORK_STATE,",
            "  ACCESS_WIFI_STATE i VIBRATE. Wybór zdjęć używa bezuprawnieniowego Android Photo Picker.",
            "• Wyłączone Aktualizacje z GitHuba: Usunięto REQUEST_INSTALL_PACKAGES i zewnętrzne pobieranie APK.",
            "• Brak RECORD_AUDIO i Brak Trackerów Reklamowych: Zero zewnętrznych SDK śledzących poza EOG.",
            "• Minimalizacja PII (RODO) i Ślad Audytowy NIS-2: Logi operacji w Paczkach oraz Gate (gate_audit)."
        )
        var y2 = 400f
        for (l in nisLines) {
            canvas.drawText(l, 52f, y2, paint)
            y2 += 17f
        }

        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Matryca Kontroli Bezpieczeństwa (Fakty w Kodzie vs Luki 3P):", 40f, 560f, paint)

        val tableY = 572f
        paint.color = COLOR_CARD_BG
        canvas.drawRect(40f, tableY, 555f, tableY + 20f, paint)
        paint.color = COLOR_PRIMARY
        paint.textSize = 7.8f
        canvas.drawText("OBSZAR KONTROLI", 48f, tableY + 13f, paint)
        canvas.drawText("IMPLEMENTACJA TECHNICZNA", 195f, tableY + 13f, paint)
        canvas.drawText("STAN FAKTYCZNY", 455f, tableY + 13f, paint)

        val checks = listOf(
            listOf("Magazyn Sekretów", "CredentialVault + SecureVault (AES-256-GCM) + brak backupu", "W KODZIE / TEST JVM"),
            listOf("Autoryzacja & App Check", "CredentialManager + Browser OAuth + Auto-Token + App Check", "W KODZIE"),
            listOf("Reguły Firestore/Storage", "Zero-Trust (admins/{uid}, Storage <5MB), 9/9 emulatora", "TEST EMULATOR"),
            listOf("Uprawnienia Android", "Photo Picker, brak RECORD_AUDIO, brak REQUEST_INSTALL_PACKAGES", "W MANIFEŚCIE"),
            listOf("WebView & Mostek JS", "Zablokowany file://, kontrola pochodzenia, brak PII w logach", "W KODZIE"),
            listOf("Pentest 3P & Audyt RODO", "Brak niezależnego testu penetracyjnego firmy trzeciej", "DO WYKONANIA")
        )
        var rY = tableY + 20f
        for (i in checks.indices) {
            val row = checks[i]
            paint.color = if (i % 2 == 0) COLOR_BG_ROW_EVEN else Color.WHITE
            canvas.drawRect(40f, rY, 555f, rY + 20f, paint)
            paint.color = COLOR_TEXT_MAIN
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(row[0], 48f, rY + 13f, paint)
            canvas.drawText(row[1], 195f, rY + 13f, paint)
            paint.color = if (row[2].contains("DO WYKONANIA")) COLOR_ALERT else COLOR_SUCCESS
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(row[2], 455f, rY + 13f, paint)
            rY += 20f
        }

        doc.finishPage(page)
    }

    // =========================================================================
    // STRONA 12: PLAN CIĄGŁOŚCI DZIAŁANIA (BCP & DISASTER RECOVERY)
    // =========================================================================
    fun renderPage12BcpDisasterRecovery(doc: PdfDocument, pageNum: Int) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        val canvas = page.canvas
        renderHeader(canvas)
        renderFooter(canvas, pageNum)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        drawBadge(canvas, 40f, 62f, 275f, 18f, "ROZDZIAŁ 11: CIĄGŁOŚĆ DZIAŁANIA (BCP) & DR", COLOR_ACCENT_LIGHT, COLOR_ACCENT)

        paint.color = COLOR_PRIMARY
        paint.textSize = 14f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Plan Ciągłości Działania (BCP) i Procedury Disaster Recovery", 40f, 98f, paint)

        val box1 = RectF(40f, 112f, 555f, 245f)
        drawCard(canvas, box1)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        canvas.drawText("11.1. Twarde Parametry Odporności Operacyjnej (RPO & RTO)", 52f, 132f, paint)

        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.1f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        canvas.drawText("• RPO (Recovery Point Objective): 0 sekund — każda operacja trafia do SQLite WAL / Outbox", 52f, 154f, paint)
        canvas.drawText("  przed sygnałem sukcesu i jest synchronizowana do Firestore przy pierwszym połączeniu.", 52f, 170f, paint)
        canvas.drawText("• RTO (Recovery Time Objective): < 3 minuty — po zalogowaniu Google Sign-In na zapasowym", 52f, 188f, paint)
        canvas.drawText("  terminalu Android cała baza Paczek, Gate CFS i ról odtwarza się automatycznie z chmury.", 52f, 204f, paint)
        canvas.drawText("• Autonomia Strefowa: Skaner ML Kit, druk Zebra ZPL, TTS i Outbox działają bez internetu.", 52f, 222f, paint)

        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("Tabela: Macierz Zagrożeń Operacyjnych i Mechanizmy Mitygacji", 40f, 268f, paint)

        val tableY = 280f
        paint.color = COLOR_CARD_BG
        canvas.drawRect(40f, tableY, 555f, tableY + 20f, paint)
        paint.color = COLOR_PRIMARY
        paint.textSize = 7.8f
        canvas.drawText("SCENARIUSZ AWARII", 48f, tableY + 13f, paint)
        canvas.drawText("WPŁYW", 205f, tableY + 13f, paint)
        canvas.drawText("MECHANIZM ODPORNOŚCI KAPIKLUSKA", 275f, tableY + 13f, paint)

        val risks = listOf(
            listOf("Zanik Wi-Fi / LTE na rampie", "BRAK (0%)", "Kolejka SQLite Outbox + auto-reconnect + push po powrocie sieci"),
            listOf("Rozładowanie / upadek telefonu", "< 3 min", "Zalogowanie Google na zapasowym smartfonie odtwarza dane LIVE"),
            listOf("Brak etykiety w drukarce Zebra", "0 strat", "Telemetria ~HS wstrzymuje kolejkę Mutex przed wydrukiem"),
            listOf("Hałas na hali przeładunkowej", "BRAK", "Akustyka AudioTrack PCM + TTS PL + haptyka (brak STT)"),
            listOf("Błędny załadunek do kontenera", "BLOKADA", "Skaner E-Bramy alarmuje WRONG_DISPATCH i odrzuca jednostkę")
        )
        var rY = tableY + 20f
        for (i in risks.indices) {
            val row = risks[i]
            paint.color = if (i % 2 == 0) COLOR_BG_ROW_EVEN else Color.WHITE
            canvas.drawRect(40f, rY, 555f, rY + 22f, paint)
            paint.color = COLOR_TEXT_MAIN
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(row[0], 48f, rY + 14f, paint)
            paint.color = COLOR_SUCCESS
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            canvas.drawText(row[1], 205f, rY + 14f, paint)
            paint.color = COLOR_TEXT_MAIN
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            canvas.drawText(row[2], 275f, rY + 14f, paint)
            rY += 22f
        }

        val boxDr = RectF(40f, 430f, 555f, 775f)
        drawCard(canvas, boxDr)
        paint.color = COLOR_PRIMARY
        paint.textSize = 9.5f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        canvas.drawText("11.2. Procedura Stanowiskowa Odtworzenia Pracy (Checklist Brygadzisty):", 52f, 452f, paint)

        val steps = listOf(
            "Krok 1: Pobierz zapasowy terminal Android z zainstalowanym APK KapiKluska.",
            "Krok 2: Zaloguj się kontem Google (Credential Manager) — role RBAC i dane Gate/Paczki",
            "        zostaną pobrane z Firestore w czasie poniżej 15 sekund.",
            "Krok 3: W przypadku pracy w całkowitym odcięciu od internetu zaimportuj ostatni plik CSV.",
            "Krok 4: Włącz serwer HTTP :8080 w zakładce Admin Web — dyspozytornia PC odzyskuje podgląd.",
            "Krok 5: Po powrocie sieci sprawdź licznik kolejki Outbox w zakładce Zespół & Log (0 oczekujących)."
        )
        var sY = 478f
        paint.color = COLOR_TEXT_MAIN
        paint.textSize = 8.2f
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        for (step in steps) {
            canvas.drawText(step, 52f, sY, paint)
            sY += 21f
        }

        doc.finishPage(page)
    }
}
