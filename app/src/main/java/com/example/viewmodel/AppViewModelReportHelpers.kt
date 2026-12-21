package com.example.viewmodel

import com.aistudio.kapikluska.kf5f.BuildConfig
import com.example.data.AwbValidator
import com.example.data.PackageModel
import com.example.util.WarehouseFormatters
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

internal data class ParsedBackupPayload(
    val inbound: List<PackageModel>,
    val hasHistoryArray: Boolean,
    val history: List<PackageModel>
)

internal object AppViewModelReportHelpers {

    fun buildWarehouseReportText(
        inbound: List<PackageModel>,
        history: List<PackageModel>,
        dateStr: String
    ): String {
        val physicalBaseStock = inbound.filter { it.status == "ZOSTAJE" }
        val virtualPendingStock = inbound.filter { it.status == "OCZEKIWANIE" }
        val sb = StringBuilder()

        sb.append("=== DTA KAPIKLUSKA - RAPORT MAGAZYNOWY ===\n")
        sb.append("Data i czas generowania: ").append(dateStr).append("\n\n")

        sb.append("=========================================\n")
        sb.append("1. PACZKI BAZOWE (Stan Fizyczny - ZOSTAJE)\n")
        sb.append("-----------------------------------------\n")
        sb.append("Suma przesyłek na stanie fizycznym: ").append(physicalBaseStock.size)
            .append(" szt. | Masa: ").append(String.format(Locale.US, "%.1f", physicalBaseStock.sumOf { it.weight ?: 0.0 })).append(" kg\n\n")
        if (physicalBaseStock.isEmpty()) {
            sb.append("  (Brak przesyłek w bazie fizycznej)\n\n")
        } else {
            physicalBaseStock.forEachIndexed { index, p ->
                val colliDisplay = p.colli?.toString() ?: "—"
                val colliStr = if (p.scanned > 0) "${p.scanned}/$colliDisplay" else colliDisplay
                val sectorStr = if (p.dest != "BRAK") " | Sektor: ${p.dest}" else ""
                val weightStr = p.weight?.let { "${it}kg" } ?: "—"
                sb.append("  ${index + 1}. AWB: ${p.awb} | Colli: $colliStr | Masa: $weightStr | Przyjęcie: ${p.dateIn}$sectorStr\n")
            }
            sb.append("\n")
        }

        sb.append("=========================================\n")
        sb.append("2. PACZKI OCZEKUJĄCE (Stan Wirtualny - OCZEKIWANIE)\n")
        sb.append("-----------------------------------------\n")
        sb.append("Suma przesyłek oczekujących: ").append(virtualPendingStock.size)
            .append(" szt. | Masa: ").append(String.format(Locale.US, "%.1f", virtualPendingStock.sumOf { it.weight ?: 0.0 })).append(" kg\n\n")
        if (virtualPendingStock.isEmpty()) {
            sb.append("  (Brak przesyłek w strefie oczekiwania)\n\n")
        } else {
            virtualPendingStock.forEachIndexed { index, p ->
                val colliStr = p.colli?.toString() ?: "—"
                val weightStr = p.weight?.let { "${it}kg" } ?: "—"
                sb.append("  ${index + 1}. AWB: ${p.awb} | Colli: $colliStr | Masa: $weightStr | Data wpisu: ${p.dateIn}\n")
            }
            sb.append("\n")
        }

        sb.append("=========================================\n")
        sb.append("3. SEKTORY (Paczki Wydane w Sektorach Wywozu)\n")
        sb.append("-----------------------------------------\n")
        sb.append("Łącznie wydano dzisiaj: ").append(history.size)
            .append(" przesyłek | Masa: ").append(WarehouseFormatters.formatCleanWeightKg(history.sumOf { it.weight ?: 0.0 })).append("\n\n")

        val sectors = listOf("PATON", "B25", "B10", "WC")
        val sectorGrouped = history.groupBy { it.dest.uppercase() }

        sectors.forEach { sector ->
            val sectorPkgs = sectorGrouped[sector] ?: emptyList()
            sb.append("--- SEKTOR $sector (${WarehouseFormatters.formatPolishPackageCount(sectorPkgs.size)}) ---\n")
            if (sectorPkgs.isEmpty()) {
                sb.append("  (Brak przesyłek w sektorze $sector)\n")
            } else {
                sectorPkgs.forEachIndexed { idx, h ->
                    val time = h.historyTime ?: "--:--"
                    val colliDisplay = h.colli?.toString() ?: "—"
                    val weightDisplay = h.weight?.let { WarehouseFormatters.formatCleanWeightKg(it) } ?: "—"
                    sb.append("  ${idx + 1}. AWB: ${h.awb} | Colli: $colliDisplay | Masa: $weightDisplay | Czas wywozu: $time\n")
                }
            }
            sb.append("\n")
        }

        val otherHistory = history.filter { it.dest.uppercase() !in sectors }
        if (otherHistory.isNotEmpty()) {
            sb.append("--- INNE SEKTORY / BEZ SEKTORA (${WarehouseFormatters.formatPolishPackageCount(otherHistory.size)}) ---\n")
            otherHistory.forEachIndexed { idx, h ->
                val time = h.historyTime ?: "--:--"
                val colliDisplay = h.colli?.toString() ?: "—"
                val weightDisplay = h.weight?.let { WarehouseFormatters.formatCleanWeightKg(it) } ?: "—"
                sb.append("  ${idx + 1}. AWB: ${h.awb} | Colli: $colliDisplay | Masa: $weightDisplay | Sektor: ${h.dest} | Czas: $time\n")
            }
            sb.append("\n")
        }

        sb.append("=========================================\n")
        sb.append("Automatyczny raport wygenerowany w systemie DTA Kapikluska.\n")
        return sb.toString()
    }

    fun buildBackupJson(inbound: List<PackageModel>, history: List<PackageModel>): String {
        val root = JSONObject()
        val inArray = JSONArray()
        inbound.forEach { pkg ->
            inArray.put(JSONObject().apply {
                put("awb", pkg.awb)
                if (pkg.colli != null) put("colli", pkg.colli) else put("colli", JSONObject.NULL)
                if (pkg.weight != null) put("weight", pkg.weight) else put("weight", JSONObject.NULL)
                put("scanned", pkg.scanned)
                put("status", pkg.status)
                put("dest", pkg.dest)
                put("dateIn", pkg.dateIn)
            })
        }
        val histArray = JSONArray()
        history.forEach { h ->
            histArray.put(JSONObject().apply {
                put("awb", h.awb)
                if (h.colli != null) put("colli", h.colli) else put("colli", JSONObject.NULL)
                if (h.weight != null) put("weight", h.weight) else put("weight", JSONObject.NULL)
                put("dest", h.dest)
                put("historyTime", h.historyTime)
            })
        }
        root.put("inbound", inArray)
        root.put("history", histArray)
        return root.toString(2)
    }

    fun parseBackupJson(
        jsonStr: String,
        defaultDate: String,
        defaultTime: String
    ): ParsedBackupPayload {
        val root = JSONObject(jsonStr)
        val inArray = root.optJSONArray("inbound") ?: JSONArray()
        val newIn = mutableListOf<PackageModel>()
        for (i in 0 until inArray.length()) {
            val obj = inArray.optJSONObject(i) ?: continue
            val colliVal = if (obj.has("colli") && !obj.isNull("colli")) obj.optInt("colli", 1) else null
            val weightVal = if (obj.has("weight") && !obj.isNull("weight")) obj.optDouble("weight", 0.0) else null
            val rawAwb = obj.optString("awb", "")
            val rawModel = PackageModel(
                id = rawAwb,
                awb = rawAwb,
                colli = colliVal,
                weight = weightVal,
                scanned = obj.optInt("scanned", 0),
                status = obj.optString("status", "ZOSTAJE"),
                dest = obj.optString("dest", "BRAK"),
                dateIn = obj.optString("dateIn", defaultDate).ifBlank { defaultDate },
                source = "BACKUP"
            )
            AwbValidator.sanitizePackageForFirestore(rawModel)?.let { newIn.add(it) }
        }

        val hasHistoryArray = root.has("history")
        val histArray = root.optJSONArray("history") ?: JSONArray()
        val newHist = mutableListOf<PackageModel>()
        for (i in 0 until histArray.length()) {
            val obj = histArray.optJSONObject(i) ?: continue
            val colliVal = if (obj.has("colli") && !obj.isNull("colli")) obj.optInt("colli", 1) else null
            val weightVal = if (obj.has("weight") && !obj.isNull("weight")) obj.optDouble("weight", 0.0) else null
            val rawAwb = obj.optString("awb", "")
            val histTime = obj.optString("historyTime", "").takeIf { it.isNotBlank() } ?: defaultTime
            val rawModel = PackageModel(
                id = rawAwb,
                awb = rawAwb,
                colli = colliVal,
                weight = weightVal,
                scanned = obj.optInt("scanned", colliVal ?: 1),
                status = "WYDANE",
                dest = obj.optString("dest", "BRAK"),
                dateIn = obj.optString("dateIn", defaultDate).ifBlank { defaultDate },
                historyTime = histTime,
                source = "BACKUP"
            )
            AwbValidator.sanitizePackageForFirestore(rawModel)?.let { newHist.add(it) }
        }

        val dedupedHistMap = LinkedHashMap<String, PackageModel>()
        newHist.forEach { pkg ->
            val key = pkg.id.ifBlank { pkg.awb }
            if (key.isNotBlank()) dedupedHistMap[key] = pkg.copy(id = key)
        }
        val dedupedInMap = LinkedHashMap<String, PackageModel>()
        newIn.forEach { pkg ->
            val key = pkg.id.ifBlank { pkg.awb }
            if (key.isNotBlank() && !dedupedHistMap.containsKey(key)) {
                dedupedInMap[key] = pkg.copy(id = key)
            }
        }

        return ParsedBackupPayload(
            inbound = dedupedInMap.values.toList(),
            hasHistoryArray = hasHistoryArray,
            history = dedupedHistMap.values.toList()
        )
    }

    fun buildCsvContent(inbound: List<PackageModel>, history: List<PackageModel>): String {
        val combined = (history + inbound).distinctBy { it.id }
        val sb = StringBuilder()
        sb.append(WarehouseFormatters.CSV_UTF8_BOM)
        sb.append("AWB;KURIER;COLLI;WAGA_KG;STATUS;SEKTOR;DATA;CZAS\n")
        combined.forEach { p ->
            val carrier = WarehouseFormatters.normalizeCarrier(awb = p.awb)
            val colli = p.colli ?: 1
            val weightStr = p.weight?.let { String.format(Locale.US, "%.2f", it) } ?: ""
            val row = listOf(
                p.awb,
                carrier,
                colli.toString(),
                weightStr,
                p.status,
                p.dest,
                p.dateIn,
                p.historyTime ?: ""
            ).joinToString(";") { WarehouseFormatters.escapeCsvCell(it) }
            sb.append(row).append('\n')
        }
        return sb.toString()
    }

    fun buildFullDecryptedAppCodeAndDataReport(
        inbound: List<PackageModel>,
        history: List<PackageModel>,
        activeUser: String,
        dateStr: String,
        timeStr: String,
        isCloudOnline: Boolean,
        activeUsersCount: Int,
        hasOpenAiKey: Boolean,
        voiceMode: String,
        ttsMode: String,
        backupJson: String,
        auditLogsText: String
    ): String {
        val sb = StringBuilder()
        sb.appendLine("=========================================================================")
        sb.appendLine("   KAPIKLUSKA ARCHITECTURE & MANIFEST - RAPORT ADMINISTRATORA")
        sb.appendLine("   Wygenerowano: $dateStr $timeStr")
        sb.appendLine("   Operator / Admin: $activeUser (Dostęp Administratora Odblokowany)")
        sb.appendLine("=========================================================================\n")

        sb.appendLine("--- 1. INFORMACJE ARCHITEKTONICZNE I KONFIGURACJA APLIKACJI ---")
        sb.appendLine("Nazwa Aplikacji: KapiKluska")
        sb.appendLine("Pakiet Główny Namespace: com.aistudio.kapikluska.kf5f")
        sb.appendLine("Application ID: ${BuildConfig.APPLICATION_ID}")
        sb.appendLine("Stan Chmury Firestore: ${if (isCloudOnline) "ONLINE (Połączono z bazą)" else "OFFLINE (Tryb Lokalny)"}")
        sb.appendLine("Liczba Aktywnych Skanerów: $activeUsersCount")
        sb.appendLine("Silnik Gemini Vision/OCR: FIREBASE AI LOGIC (BEZ KLUCZA API)")
        sb.appendLine("Klucz OpenAI TTS API: ${if (hasOpenAiKey) "SKONFIGUROWANY (UKRYTY)" else "BRAK (KORZYSTA Z SILNIKA ANDROID TTS PL)"}")
        sb.appendLine("Tryb Głosu TTS: ${voiceMode.uppercase()} ($ttsMode)")
        sb.appendLine()

        sb.appendLine("--- 2. OPIS ARCHITEKTURY KODU APKI (MODUŁY APLIKACJI) ---")
        sb.appendLine("[MODULE 1] MainActivity.kt -> Główny kontener Android, viewport Jetpack Compose, obsługa kamery i nawigacji tabów.")
        sb.appendLine("[MODULE 2] AppViewModel.kt -> ViewModel stanu aplikacji, silnik synchronizacji Firestore, transakcje statusów OCZEKIWANIE -> ZOSTAJE -> WYDANE, synteza TTS PL.")
        sb.appendLine("[MODULE 3] ScanTab.kt -> Skaner barwnych sektorów (Wydania: PATON/B25/B10/WC, Przyjęcie: ZOSTAJE, Oczekiwanie: Stan Wirtualny), wsparcie skanera wizyjnego MLKit z podglądem na żywo.")
        sb.appendLine("[MODULE 4] DatabaseTab.kt -> Baza danych z filtrami sektorów i statusów OCZEKIWANIE / ZOSTAJE, wyszukiwarka AWB, szybka zmiana statusu i usuwanie dla administratora.")
        sb.appendLine("[MODULE 5] ImportTab.kt -> Smart Paste 3-kolumnowy, skaner OCR z kamery (Gemini/MLKit), bufor staging i masowe przypisywanie sektorów.")
        sb.appendLine("[MODULE 6] SummaryTab.kt -> Panel wskaźników KPI, diagnostyka systemu, zapis i odczyt kopii JSON oraz eksport manifestu dla administratora.")
        sb.appendLine("[MODULE 7] FirestoreRepository.kt -> Repozytorium chmury Google Firestore, kolejkowanie zdarzeń audytowych i synchronizacja stanu offline.")
        sb.appendLine()

        sb.appendLine("--- 3. PEŁNA BAZA DANYCH W CZASIE RZECZYWISTYM (STATUS OCZEKIWANIE I ZOSTAJE) ---")
        sb.appendLine("W Buforze (Przychodzące / Oczekujące): ${inbound.size} szt. (Masa: ${String.format(Locale.US, "%.1f", inbound.sumOf { it.weight ?: 0.0 })} kg)")
        sb.appendLine(" - Podział statusów w buforze: OCZEKIWANIE: ${inbound.count { it.status == "OCZEKIWANIE" }} szt. | ZOSTAJE: ${inbound.count { it.status == "ZOSTAJE" }} szt.")
        sb.appendLine("Wydane Dzisiaj: ${history.size} szt. (Masa: ${String.format(Locale.US, "%.1f", history.sumOf { it.weight ?: 0.0 })} kg)")
        sb.appendLine()

        sb.appendLine("--- 4. PEŁNY DUMP BAZY DANYCH (JSON FORMAT) ---")
        sb.appendLine(backupJson)
        sb.appendLine()

        sb.appendLine("--- 5. DUMP REJESTRU AUDYTOWEGO ZDARZEŃ (AUDIT LOGS) ---")
        sb.appendLine(auditLogsText)

        return sb.toString()
    }
}
