package com.example.util

import com.example.data.AwbValidator
import java.util.Locale
import kotlin.math.abs

/**
 * Wspólne helpery formatowania, normalizacji przewoźników i wykrywania rekordów testowych (DEMO).
 */
object WarehouseFormatters {

    const val CARRIER_DHL = "DHL"
    const val CARRIER_FEDEX = "FEDEX"
    const val CARRIER_OTHER = "INNE"

    private val DEMO_TOKEN_REGEX = Regex(
        pattern = "(?:^|[\\s_\\-\\[\\(])(DEMO|TEST|MOCK)(?:$|[\\s_\\-\\]\\)])",
        option = RegexOption.IGNORE_CASE
    )

    /**
     * Polska odmiana liczebników dla słowa "paczka":
     * 1 -> "1 paczka", 2-4 -> "2 paczki", 5+ / 0 / 12-14 -> "5 paczek".
     */
    fun formatPolishPackageCount(count: Int): String {
        val absCount = abs(count)
        val mod100 = absCount % 100
        val mod10 = absCount % 10
        val noun = when {
            absCount == 1 -> "paczka"
            mod100 in 12..14 -> "paczek"
            mod10 in 2..4 -> "paczki"
            else -> "paczek"
        }
        return "$count $noun"
    }

    /**
     * Formatuje liczbę wagi bez zbędnych zer dziesiętnych (".0" / ".00").
     * Przykłady: 12.0 -> "12", 12.50 -> "12.5", 12.25 -> "12.25".
     */
    fun formatCleanWeightNumber(weight: Double): String {
        val normalized = if (abs(weight) < 0.005) 0.0 else weight
        val formatted = String.format(Locale.US, "%.2f", normalized)
        return if (formatted.contains('.')) {
            formatted.trimEnd('0').trimEnd('.')
        } else {
            formatted
        }
    }

    fun formatCleanWeightKg(weight: Double): String = "${formatCleanWeightNumber(weight)} kg"

    /**
     * Normalizuje nazwę przewoźnika do spójnego zestawu: DHL, FEDEX lub INNE.
     * Zapewnia zgodność sumy filtrów: DHL + FEDEX + INNE == WSZYSTKIE.
     */
    fun normalizeCarrier(rawCarrier: String? = null, awb: String? = null): String {
        val token = rawCarrier.orEmpty().trim().uppercase(Locale.ROOT)
        if (token.isNotEmpty()) {
            when {
                token == "DHL" ||
                    token.startsWith("DHL ") ||
                    token.startsWith("DHL-") ||
                    token.contains("JJD") ||
                    token.contains("DEUTSCHE POST") -> return CARRIER_DHL
                token == "FEDEX" ||
                    token == "FDX" ||
                    token == "TNT" ||
                    token.startsWith("FEDEX ") ||
                    token.startsWith("FEDEX-") ||
                    token.contains("FEDERAL EXPRESS") -> return CARRIER_FEDEX
                token == "INNE" || token == "INNY" || token == "OTHER" || token == "UNKNOWN" -> return CARRIER_OTHER
            }
        }
        if (!awb.isNullOrBlank()) {
            if (AwbValidator.isDhl(awb)) return CARRIER_DHL
            if (AwbValidator.isFedEx(awb)) return CARRIER_FEDEX
        }
        return CARRIER_OTHER
    }

    /**
     * Wykrywa rekordy testowe/DEMO, które nie powinny generować alertów SLA na produkcji.
     */
    fun isDemoOrTestText(vararg values: String?): Boolean =
        values.any { value ->
            val trimmed = value.orEmpty().trim()
            trimmed.isNotEmpty() && DEMO_TOKEN_REGEX.containsMatchIn(trimmed)
        }
}
