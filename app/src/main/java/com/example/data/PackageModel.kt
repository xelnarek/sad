package com.example.data

import com.example.data.sync.PendingPackageOverlay
import com.example.util.OcrFuzzyMatcher
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
data class PackageModel(
    val id: String = "",
    val awb: String = "",
    val colli: Int? = 1,
    val weight: Double? = null,
    val scanned: Int = 0,
    val status: String = "OCZEKIWANIE",
    val dest: String = "BRAK",
    val dateIn: String = "",
    val historyTime: String? = null,
    val source: String = "",
    val colliSource: String = "",
    val weightSource: String = ""
)

@Serializable
data class StagedItem(
    val id: String = "",
    val type: String = "inbound",
    val awb: String = "",
    val colli: Int? = null,
    val weight: Double? = null,
    val dest: String = "BRAK",
    val sourceKind: String = "manual",
    val flowStatus: String = "OCZEKIWANIE",
    val status: String = "ok",
    val note: String = "",
    val issues: List<String> = emptyList(),
    val colliSource: String = "",
    val weightSource: String = ""
)

@Serializable
data class WarehouseLogEntry(
    val id: String = "",
    val timestamp: String = "",
    val type: String = "",
    val message: String = "",
    val details: String = "",
    val user: String = ""
)

@Serializable
data class GalleryImage(
    val id: Long = 0L,
    val time: String = "",
    val base64Data: String = ""
)

data class TrackingCandidate(
    val carrier: String = "UNKNOWN",
    val trackingNumber: String = "",
    val confidence: Double = 0.0,
    val score: Int = 0,
    val source: String = "OCR",
    val context: String? = null,
    val rejectionReason: String = "",
    val isValid: Boolean = false,
    val colli: Int? = null,
    val weight: Double? = null,
    val dest: String? = null
) {
    val contextExcerpt: String
        get() = context.orEmpty().replace('\n', ' ').trim().take(120)
}

data class ParsedPackageEntry(
    val awb: String,
    val colli: Int = 0,
    val weight: Double = 0.0,
    val dest: String = "BRAK",
    val status: String = "OCZEKIWANIE",
    val awbSource: String = "PARSER",
    val colliSource: String = "",
    val weightSource: String = "",
    val carrier: String = "UNKNOWN",
    val confidence: Double = 0.9,
    val score: Int = 90,
    val rejectionReason: String = ""
)

data class OcrParsingDebugReport(
    val detectedCarrier: String = "UNKNOWN",
    val carrierConfidence: Double = 0.0,
    val rawTextSnippet: String = "",
    val allCandidates: List<TrackingCandidate> = emptyList(),
    val selectedCandidate: TrackingCandidate? = null,
    val statusSummary: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val parsedEntries: List<ParsedPackageEntry> = emptyList()
) {
    val candidates: List<TrackingCandidate>
        get() = allCandidates

    val chosenTrackingNumber: String
        get() = selectedCandidate?.trackingNumber.orEmpty()
}

data class AwbValidationResult(
    val valid: Boolean,
    val carrier: String?,
    val cleanedAwb: String
)

data class PackageOfflineSnapshot(
    val inbound: List<PackageModel>,
    val history: List<PackageModel>,
    val acknowledged: List<PackageModel>
)

object PackageOfflineSnapshotMerger {
    fun merge(
        localInbound: List<PackageModel>,
        localHistory: List<PackageModel>,
        acknowledged: List<PackageModel>,
        remote: List<PackageModel>
    ): PackageOfflineSnapshot {
        return mergeWithPendingQueue(
            localInbound = localInbound,
            localHistory = localHistory,
            acknowledged = acknowledged,
            remote = remote,
            pendingOverlay = PendingPackageOverlay()
        )
    }

    fun mergeWithPendingQueue(
        localInbound: List<PackageModel>,
        localHistory: List<PackageModel>,
        acknowledged: List<PackageModel>,
        remote: List<PackageModel>,
        pendingOverlay: PendingPackageOverlay
    ): PackageOfflineSnapshot {
        val ackById = acknowledged.associateBy { it.id }
        val localAll = (localInbound + localHistory).associateBy { it.id }
        val remoteById = remote.associateBy { it.id }

        val mergedMap = linkedMapOf<String, PackageModel>()

        val clearPending = pendingOverlay.clearCutoffTimestamp != null

        // 1. Start from confirmed server state unless masked by pending clear, delete, or local unsynced change
        if (!clearPending) {
            for (pkg in remote) {
                if (pkg.id !in pendingOverlay.deleteIds) {
                    mergedMap[pkg.id] = pkg
                }
            }

            // 2. Preserve local unsynced diffs (entries modified or created locally vs last acknowledged baseline)
            for ((id, localPkg) in localAll) {
                if (id in pendingOverlay.deleteIds) continue
                val ackPkg = ackById[id]
                val remotePkg = remoteById[id]
                val isLocallyDirty = ackPkg == null || ackPkg != localPkg
                if (isLocallyDirty && remotePkg == null) {
                    mergedMap[id] = localPkg
                } else if (isLocallyDirty && remotePkg == ackPkg) {
                    mergedMap[id] = localPkg
                }
            }
        }

        // 3. Apply explicit Room pending queue upserts & deletes with highest priority
        pendingOverlay.deleteIds.forEach { delId ->
            mergedMap.remove(delId)
        }
        pendingOverlay.upsertsById.forEach { (id, pkg) ->
            if (id !in pendingOverlay.deleteIds) {
                mergedMap[id] = pkg
            }
        }

        val combined = mergedMap.values.toList()
        val nextInbound = combined.filter { !it.status.equals("WYDANE", ignoreCase = true) }
        val nextHistory = combined.filter { it.status.equals("WYDANE", ignoreCase = true) }
        val nextAck = if (clearPending) {
            emptyList()
        } else {
            remote.filter { it.id !in pendingOverlay.deleteIds }
        }
        return PackageOfflineSnapshot(
            inbound = nextInbound,
            history = nextHistory,
            acknowledged = nextAck
        )
    }
}

object AwbValidator {
    private val jjdRegex = Regex("JJD[0-9]{8,22}", RegexOption.IGNORE_CASE)
    private val digitsRegex = Regex("[0-9]{10,22}")

    fun cleanAwb(raw: String?): String {
        val upper = raw.orEmpty().trim().uppercase(Locale.US)
        val noSpaces = upper.replace(Regex("[\\s\\-_:/]+"), "")
        val jjd = jjdRegex.find(noSpaces)
        if (jjd != null) return jjd.value.uppercase(Locale.US)
        val digitsOnly = noSpaces.filter { it.isDigit() }
        if (digitsOnly.length >= 10) return digitsOnly
        return noSpaces.filter { it.isLetterOrDigit() }
    }

    fun cleanDhlOnly(raw: String): String {
        val cleaned = cleanAwb(raw)
        if (isDhl(cleaned)) return cleaned
        val jjd = jjdRegex.find(raw.uppercase(Locale.US).replace(Regex("\\s+"), ""))
        if (jjd != null) return jjd.value.uppercase(Locale.US)
        val d10 = Regex("(?:^|\\D)([0-9]{10})(?:\\D|$)").find(raw)?.groupValues?.getOrNull(1)
        return d10 ?: cleaned
    }

    fun isDhl(awb: String?): Boolean {
        val clean = cleanAwb(awb)
        if (clean.isEmpty()) return false
        if (clean.startsWith("JJD") && clean.length in 11..25 && clean.drop(3).all { it.isDigit() }) {
            return true
        }
        if (clean.all { it.isDigit() } && clean.length == 10) {
            return true
        }
        return false
    }

    fun isFedEx(awb: String?): Boolean {
        val clean = cleanAwb(awb)
        if (!clean.all { it.isDigit() }) return false
        return clean.length in setOf(12, 14, 15, 20, 22)
    }

    fun validateAwbCarrier(awb: String?): AwbValidationResult {
        val clean = cleanAwb(awb)
        return when {
            isDhl(clean) -> AwbValidationResult(valid = true, carrier = "DHL", cleanedAwb = clean)
            isFedEx(clean) -> AwbValidationResult(valid = true, carrier = "FEDEX", cleanedAwb = clean)
            clean.length in 8..26 && clean.any { it.isDigit() } ->
                AwbValidationResult(valid = false, carrier = "UNKNOWN", cleanedAwb = clean)
            else -> AwbValidationResult(valid = false, carrier = null, cleanedAwb = clean)
        }
    }

    fun detectCarrier(rawText: String): Pair<String, Double> {
        val upper = rawText.uppercase(Locale.US)
        var dhlScore = 0
        var fedexScore = 0
        if (upper.contains("DHL") || upper.contains("JJD") || upper.contains("EXPRESS")) dhlScore += 2
        if (upper.contains("FEDEX") || upper.contains("FDX") || upper.contains("TRK#")) fedexScore += 2
        if (Regex("\\b[0-9]{10}\\b").containsMatchIn(upper)) dhlScore += 1
        if (Regex("\\b[0-9]{12}\\b|\\b[0-9]{15}\\b").containsMatchIn(upper)) fedexScore += 1
        return when {
            dhlScore > fedexScore && dhlScore > 0 -> "DHL" to minOf(0.99, 0.55 + dhlScore * 0.14)
            fedexScore > dhlScore && fedexScore > 0 -> "FEDEX" to minOf(0.99, 0.55 + fedexScore * 0.14)
            dhlScore == fedexScore && dhlScore > 0 -> "DHL" to 0.6
            else -> "UNKNOWN" to 0.0
        }
    }

    fun normalizeSectorName(raw: String?): String {
        val trimmed = raw.orEmpty().trim().uppercase(Locale.US)
        if (trimmed.isBlank()) return "BRAK"
        return when (trimmed) {
            "B-25", "B 25", "SEKTOR B25" -> "B25"
            "W-C", "W C", "SEKTOR WC" -> "WC"
            "PAT-ON", "SEKTOR PATON" -> "PATON"
            "ZOSTAJE", "MAGAZYN", "BUFOR" -> "ZOSTAJE"
            "BRAK", "NONE", "-", "---", "NULL" -> "BRAK"
            else -> trimmed.replace(Regex("\\s+"), " ")
        }
    }

    fun normalizePackageStatus(raw: String?): String {
        val upper = raw.orEmpty().trim().uppercase(Locale.US)
        return when {
            upper.contains("WYDAN") || upper.contains("SHIPPED") || upper.contains("RELEASED") -> "WYDANE"
            upper.contains("ZOSTAJE") || upper.contains("HOLD") || upper.contains("MAGAZYN") || upper.contains("NA STANIE") -> "ZOSTAJE"
            upper.contains("WYMAGA") || upper.contains("REVIEW") -> "WYMAGA POTWIERDZENIA"
            upper.contains("OCZEK") || upper.contains("DOSTARCZ") || upper.contains("INBOUND") || upper.contains("PENDING") || upper.isBlank() -> "OCZEKIWANIE"
            else -> upper
        }
    }

    fun sanitizePackageForIngestion(pkg: PackageModel): PackageModel? {
        val clean = cleanAwb(pkg.awb.ifBlank { pkg.id })
        if (clean.length < 3) return null
        val normDest = normalizeSectorName(pkg.dest)
        val normStatus = normalizePackageStatus(pkg.status)
        return pkg.copy(
            id = clean,
            awb = clean,
            colli = pkg.colli?.coerceAtLeast(1),
            weight = pkg.weight?.takeIf { it > 0.0 },
            scanned = pkg.scanned.coerceAtLeast(0),
            dest = normDest,
            status = normStatus
        )
    }

    fun normalizeFirestoreSector(raw: String?): String {
        val normalized = normalizeSectorName(raw)
        return if (normalized in setOf("PATON", "B25", "B10", "WC", "BRAK")) normalized else "BRAK"
    }

    fun normalizeFirestoreStatus(raw: String?): String {
        val normalized = normalizePackageStatus(raw)
        return if (normalized in setOf("ZOSTAJE", "OCZEKIWANIE", "WYDANE")) normalized else "OCZEKIWANIE"
    }

    fun sanitizePackageForFirestore(pkg: PackageModel): PackageModel? {
        val clean = cleanAwb(pkg.awb.ifBlank { pkg.id })
            .filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '-' }
            .take(40)
        if (clean.length < 6) return null
        val safeWeight = pkg.weight?.takeIf { it.isFinite() && it >= 0.0 }?.coerceAtMost(100_000.0)
        return pkg.copy(
            id = clean,
            awb = clean,
            colli = pkg.colli?.coerceIn(0, 100_000),
            weight = safeWeight,
            scanned = pkg.scanned.coerceIn(0, 100_000),
            status = normalizeFirestoreStatus(pkg.status),
            dest = normalizeFirestoreSector(pkg.dest),
            dateIn = pkg.dateIn.trim().take(80),
            historyTime = pkg.historyTime?.trim()?.takeIf { it.isNotBlank() }?.take(80),
            source = pkg.source.trim().take(40),
            colliSource = pkg.colliSource.trim().take(40),
            weightSource = pkg.weightSource.trim().take(40)
        )
    }

    fun sanitizeAuditLogForFirestore(entry: WarehouseLogEntry): WarehouseLogEntry {
        val safeId = entry.id.trim()
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(140)
            .ifBlank { "log_${System.currentTimeMillis()}" }
        return entry.copy(
            id = safeId,
            timestamp = entry.timestamp.trim().ifBlank { "—" }.take(80),
            type = entry.type.trim().ifBlank { "INFO" }.take(40),
            message = entry.message.trim().ifBlank { "Zdarzenie magazynowe" }.take(500),
            details = entry.details.trim().take(2000),
            user = entry.user.trim().ifBlank { "Operator" }.take(140)
        )
    }

    fun splitLineTokens(line: String): List<String> {
        return line.split(Regex("[;,\t|\\s]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }

    fun extractColliFromText(text: String): Int? {
        val patterns = listOf(
            Regex("(?:COLLI|SZT\\.?|PCS|PACZEK|PACKS?)\\s*[:=]?\\s*(\\d{1,4})", RegexOption.IGNORE_CASE),
            Regex("\\b(\\d{1,4})\\s*(?:SZT\\.?|PCS|COLLI)\\b", RegexOption.IGNORE_CASE),
            Regex("\\b\\d+\\s*/\\s*(\\d{1,4})\\b")
        )
        for (regex in patterns) {
            val match = regex.find(text)
            val n = match?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (n != null && n in 1..999) return n
        }
        return null
    }

    fun extractWeightFromText(text: String): Double? {
        val patterns = listOf(
            Regex("(?:WAGA|WEIGHT|WT|BRUTTO|KG)\\s*[:=]?\\s*(\\d{1,5}(?:[.,]\\d{1,3})?)", RegexOption.IGNORE_CASE),
            Regex("\\b(\\d{1,5}(?:[.,]\\d{1,3})?)\\s*KG\\b", RegexOption.IGNORE_CASE)
        )
        for (regex in patterns) {
            val match = regex.find(text)
            val raw = match?.groupValues?.getOrNull(1)?.replace(',', '.')
            val w = raw?.toDoubleOrNull()
            if (w != null && w > 0.0 && w < 50000.0) return w
        }
        return null
    }

    private val NON_SECTOR_KEYWORDS = setOf(
        "COLLI", "SZT", "PCS", "PACZKI", "PACZEK", "PACKS", "WAGA", "MASA",
        "WEIGHT", "KG", "G", "BRUTTO", "NETTO", "WT", "HAWB", "AWB", "TRK",
        "LP", "NO", "NR", "DHL", "FEDEX", "FDX", "EXPRESS", "UNKNOWN", "BRAK",
        "TRACKING", "NUMBER", "NUMER", "LICZBA"
    )

    private fun normalizeDecimalCommasForLine(line: String): String {
        val usesExplicitNonCommaDelimiter = line.contains(';') || line.contains('\t') || line.contains('|')
        val commaCount = line.count { it == ',' }
        // Convert European decimal commas (e.g., 54,44 or 0,91) when comma isn't the column separator
        return if (usesExplicitNonCommaDelimiter || commaCount <= 1) {
            line.replace(Regex("(?<![\\d,])(\\d{1,5}),(\\d{1,3})(?![\\d,])"), "$1.$2")
        } else {
            line
        }
    }

    fun parseSingleStructuredLine(line: String, defaultStatus: String = "OCZEKIWANIE"): ParsedPackageEntry? {
        val cleanLine = normalizeDecimalCommasForLine(line.trim())
        if (cleanLine.isBlank()) return null

        val tokens = if (cleanLine.contains(';') || cleanLine.contains('\t') || cleanLine.contains('|') || cleanLine.contains(',')) {
            cleanLine.split(Regex("[;\t|,]")).map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            splitLineTokens(cleanLine)
        }
        if (tokens.isEmpty()) return null

        var detectedAwb = ""
        var awbIdx = -1
        var carrier = "UNKNOWN"
        for ((idx, tok) in tokens.withIndex()) {
            val cleaned = cleanAwb(tok)
            val check = validateAwbCarrier(cleaned)
            if (check.valid) {
                detectedAwb = check.cleanedAwb
                carrier = check.carrier ?: "UNKNOWN"
                awbIdx = idx
                break
            }
        }
        if (detectedAwb.isEmpty()) {
            // Try first token if length >= 8 digits/alnum
            val firstClean = cleanAwb(tokens.first())
            if (firstClean.length in 8..24 && firstClean.any { it.isDigit() }) {
                detectedAwb = firstClean
                awbIdx = 0
            } else {
                return null
            }
        }

        var colli: Int? = null
        var weight: Double? = null
        var dest = "BRAK"
        var status = normalizePackageStatus(defaultStatus)
        val knownSectors = setOf("PATON", "B25", "B10", "WC", "ZOSTAJE")

        tokens.forEachIndexed { idx, tok ->
            if (idx == awbIdx) return@forEachIndexed
            val cleanedTok = tok.trim().trimEnd(':')
            if (cleanedTok.isEmpty()) return@forEachIndexed
            val upper = cleanedTok.uppercase(Locale.US)
            val normalizedDecimalTok = cleanedTok.replace(',', '.')
            val asInt = cleanedTok.toIntOrNull()
            val asDouble = normalizedDecimalTok.toDoubleOrNull()

            when {
                upper in listOf("ZOSTAJE", "OCZEKIWANIE", "WYDANE") -> {
                    status = normalizePackageStatus(upper)
                }
                asInt != null && colli == null && asInt in 1..999 && !cleanedTok.contains('.') && !cleanedTok.contains(',') -> {
                    colli = asInt
                }
                colli == null && cleanedTok in listOf("I", "l", "|") -> {
                    // Common OCR misread of thin "1" in dense Paczki columns
                    colli = 1
                }
                asDouble != null && weight == null && asDouble > 0.0 -> {
                    weight = asDouble
                }
                upper.endsWith("KG") && weight == null -> {
                    weight = upper.removeSuffix("KG").trim().replace(',', '.').toDoubleOrNull()
                }
                upper in NON_SECTOR_KEYWORDS -> {
                    // Ignore header/measurement labels such as COLLI, WAGA, KG, MASA
                }
                normalizeSectorName(cleanedTok) in knownSectors -> {
                    dest = normalizeSectorName(cleanedTok)
                }
                dest == "BRAK" && cleanedTok.any { it.isLetter() } && !upper.endsWith("KG") -> {
                    val candidateDest = normalizeSectorName(cleanedTok)
                    if (candidateDest !in NON_SECTOR_KEYWORDS) {
                        dest = candidateDest
                    }
                }
            }
        }

        val detectedColli = colli ?: extractColliFromText(cleanLine) ?: 0
        val detectedWeight = weight ?: extractWeightFromText(cleanLine) ?: 0.0
        return ParsedPackageEntry(
            awb = detectedAwb,
            colli = detectedColli,
            weight = detectedWeight,
            dest = dest,
            status = status,
            awbSource = "STRUCTURED",
            colliSource = if (detectedColli > 0) "TEXT" else "",
            weightSource = if (detectedWeight > 0.0) "TEXT" else "",
            carrier = carrier
        )
    }

    fun extractPackageEntriesFromText(text: String, defaultStatus: String = "OCZEKIWANIE"): List<ParsedPackageEntry> {
        if (text.isBlank()) return emptyList()
        val result = linkedMapOf<String, ParsedPackageEntry>()
        for (line in text.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val parsed = parseSingleStructuredLine(trimmed, defaultStatus)
            if (parsed != null && parsed.awb !in result) {
                result[parsed.awb] = parsed
                continue
            }
            // Fallback regex scan for AWB tokens inside unstructured line
            val jjdMatches = jjdRegex.findAll(trimmed)
            val digitMatches = digitsRegex.findAll(trimmed)
            val foundAwbs = (jjdMatches.map { it.value.uppercase(Locale.US) } + digitMatches.map { it.value }).toList()
            for (cand in foundAwbs) {
                val check = validateAwbCarrier(cand)
                if (check.valid && check.cleanedAwb !in result) {
                    val normLine = normalizeDecimalCommasForLine(trimmed)
                    val col = extractColliFromText(normLine) ?: 0
                    val wt = extractWeightFromText(normLine) ?: 0.0
                    result[check.cleanedAwb] = ParsedPackageEntry(
                        awb = check.cleanedAwb,
                        colli = col,
                        weight = wt,
                        dest = "BRAK",
                        status = normalizePackageStatus(defaultStatus),
                        awbSource = "TEXT_REGEX",
                        colliSource = if (col > 0) "TEXT" else "",
                        weightSource = if (wt > 0.0) "TEXT" else "",
                        carrier = check.carrier ?: "UNKNOWN"
                    )
                }
            }
        }
        return result.values.toList()
    }

    fun extractSmartPackageEntriesFromText(
        text: String,
        candidates: List<TrackingCandidate> = emptyList(),
        defaultStatus: String = "OCZEKIWANIE"
    ): List<ParsedPackageEntry> {
        val base = extractPackageEntriesFromText(text, defaultStatus).associateBy { it.awb }.toMutableMap()
        candidates.filter { validateTrackingCandidate(it) }.forEach { cand ->
            val existing = base[cand.trackingNumber]
            if (existing == null) {
                base[cand.trackingNumber] = ParsedPackageEntry(
                    awb = cand.trackingNumber,
                    colli = cand.colli ?: 0,
                    weight = cand.weight ?: 0.0,
                    dest = normalizeSectorName(cand.dest.orEmpty()),
                    status = normalizePackageStatus(defaultStatus),
                    awbSource = cand.source,
                    colliSource = if ((cand.colli ?: 0) > 0) cand.source else "",
                    weightSource = if ((cand.weight ?: 0.0) > 0.0) cand.source else "",
                    carrier = cand.carrier,
                    confidence = cand.confidence,
                    score = cand.score,
                    rejectionReason = cand.rejectionReason
                )
            } else {
                base[cand.trackingNumber] = existing.copy(
                    colli = if (existing.colli > 0) existing.colli else (cand.colli ?: 0),
                    weight = if (existing.weight > 0.0) existing.weight else (cand.weight ?: 0.0),
                    awbSource = if (cand.source == "BARCODE") "BARCODE" else existing.awbSource,
                    confidence = maxOf(existing.confidence, cand.confidence),
                    score = maxOf(existing.score, cand.score)
                )
            }
        }
        return base.values.toList()
    }

    fun evaluateCandidate(
        rawNumber: String,
        carrierHint: String = "UNKNOWN",
        source: String = "OCR",
        context: String = "",
        rawLine: String = ""
    ): TrackingCandidate {
        val corrected = OcrFuzzyMatcher.correctOcrArtifacts(rawNumber)
        val check = validateAwbCarrier(corrected)
        val colli = extractColliFromText(rawLine.ifBlank { context })
        val weight = extractWeightFromText(rawLine.ifBlank { context })
        val effCarrier = check.carrier ?: carrierHint
        val score = when {
            check.valid && effCarrier == "DHL" -> 92
            check.valid && effCarrier == "FEDEX" -> 88
            check.cleanedAwb.length >= 10 -> 55
            else -> 25
        }
        val conf = score / 100.0
        return TrackingCandidate(
            carrier = effCarrier,
            trackingNumber = check.cleanedAwb,
            confidence = conf,
            score = score,
            source = source,
            context = context.ifBlank { rawLine }.ifBlank { null },
            rejectionReason = if (check.valid) "" else "Nieznany format AWB",
            isValid = check.valid,
            colli = colli,
            weight = weight
        )
    }

    fun extractTrackingFromBarcode(rawBarcode: String): String {
        val cleaned = cleanAwb(rawBarcode)
        if (validateAwbCarrier(cleaned).valid) return cleaned
        val jjd = jjdRegex.find(rawBarcode.uppercase(Locale.US).replace(Regex("\\s+"), ""))
        if (jjd != null) return jjd.value.uppercase(Locale.US)
        val digitsOnly = rawBarcode.filter { it.isDigit() }
        // Long GS1 / FedEx 1D barcodes (e.g., 32-34 digits) typically encode the 12-digit tracking number at the tail.
        if (digitsOnly.length >= 26) {
            val tail12 = digitsOnly.takeLast(12)
            if (isFedEx(tail12)) return tail12
        }
        return cleaned
    }

    fun evaluateTrackingCandidates(
        rawText: String,
        barcodeStrings: List<String> = emptyList(),
        source: String = "OCR"
    ): List<TrackingCandidate> {
        val (carrierHint, _) = detectCarrier(rawText)
        val seen = linkedMapOf<String, TrackingCandidate>()

        barcodeStrings.forEach { code ->
            val normalizedCode = extractTrackingFromBarcode(code)
            val cand = evaluateCandidate(normalizedCode, carrierHint, "BARCODE", rawText, code)
            if (cand.trackingNumber.isNotBlank()) {
                val boosted = if (cand.isValid) {
                    cand.copy(score = maxOf(cand.score, 96), confidence = maxOf(cand.confidence, 0.96))
                } else {
                    cand
                }
                val existing = seen[cand.trackingNumber]
                if (existing == null || boosted.score > existing.score) {
                    seen[cand.trackingNumber] = boosted
                }
            }
        }

        rawText.lines().forEach { line ->
            val tokens = splitLineTokens(line)
            tokens.forEach { tok ->
                val cleaned = cleanAwb(OcrFuzzyMatcher.correctOcrArtifacts(tok))
                if (cleaned.length >= 10) {
                    val cand = evaluateCandidate(cleaned, carrierHint, source, line, line)
                    if (cand.isValid && cand.trackingNumber !in seen) {
                        seen[cand.trackingNumber] = cand
                    }
                }
            }
        }
        return seen.values.sortedByDescending { it.score }
    }

    fun validateTrackingCandidate(candidate: TrackingCandidate): Boolean {
        if (candidate.trackingNumber.isBlank()) return false
        val check = validateAwbCarrier(candidate.trackingNumber)
        return check.valid && candidate.confidence >= 0.45
    }

    fun parseDocumentCandidatesWithDebug(
        rawText: String,
        defaultStatus: String
    ): OcrParsingDebugReport = parseDocumentCandidatesWithDebug(
        rawText = rawText,
        barcodeStrings = emptyList(),
        defaultStatus = defaultStatus
    )

    fun parseDocumentCandidatesWithDebug(
        rawText: String,
        barcodeStrings: List<String> = emptyList(),
        defaultStatus: String = "OCZEKIWANIE"
    ): OcrParsingDebugReport {
        val (carrier, conf) = detectCarrier(rawText)
        val candidates = evaluateTrackingCandidates(rawText, barcodeStrings, "OCR")
        val selected = candidates.firstOrNull { validateTrackingCandidate(it) } ?: candidates.firstOrNull()
        val parsed = extractSmartPackageEntriesFromText(rawText, candidates, defaultStatus)
        val summary = if (selected != null) {
            "Wybrano ${selected.trackingNumber} (${selected.carrier}, ${selected.score}%)"
        } else {
            "Nie wykryto poprawnego numeru AWB"
        }
        return OcrParsingDebugReport(
            detectedCarrier = carrier,
            carrierConfidence = conf,
            rawTextSnippet = rawText.take(400),
            allCandidates = candidates,
            selectedCandidate = selected,
            statusSummary = summary,
            parsedEntries = parsed
        )
    }
}
