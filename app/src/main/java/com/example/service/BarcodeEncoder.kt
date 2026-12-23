package com.example.service

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
enum class BarcodeSymbology(
    val title: String,
    val description: String,
    val zplCommand: String,
    val is2D: Boolean
) {
    CODE_128("CODE 128", "Uniwersalny 1D (logistyka, AWB, GS1)", "^BC", false),
    CODE_39("CODE 39", "Magazyn, regały, indeksy A-Z / 0-9", "^B3", false),
    EAN_13("EAN-13", "Kod towarowy (12-13 cyfr z sumą)", "^BE", false),
    ITF_14("ITF-14", "Kartony zbiorcze i palety (cyfry)", "^B2", false),
    QR_CODE("QR CODE", "Kod 2D na linki, dane WMS i AWB", "^BQ", true),
    DATA_MATRIX("DATA MATRIX", "Kompaktowy kod 2D przemysłowy", "^BX", true),
    PDF417("PDF417", "Kod stosowy 2D dla długiego tekstu", "^B7", true)
}

data class BarcodeValidationResult(
    val sanitizedValue: String,
    val isValid: Boolean,
    val statusMessage: String,
    val isDensityWarning: Boolean = false,
    val suggestedFixValue: String = ""
)

object BarcodeEncoder {
    // Standard Code 128 patterns (indices 0..106: 103=StartA, 104=StartB, 105=StartC, 106=Stop)
    private val code128Patterns = arrayOf(
        "212222", "222122", "222221", "121223", "121322", "131222", "122213", "122312", "132212", "221213",
        "221312", "231212", "112232", "122132", "122231", "113222", "123122", "123221", "223211", "221132",
        "221231", "213212", "223112", "312131", "311222", "321122", "321221", "312212", "322112", "322211",
        "212123", "212321", "232121", "111323", "131123", "131321", "112313", "132113", "132311", "211313",
        "231113", "231311", "112133", "112331", "132131", "113123", "113321", "133121", "313121", "211331",
        "231131", "213113", "213311", "213131", "311123", "311321", "331121", "312113", "312311", "332111",
        "314111", "221411", "431111", "111224", "111422", "121124", "121421", "141122", "141221", "112214",
        "112412", "122114", "122411", "142112", "142211", "241211", "221114", "413111", "241112", "134111",
        "111242", "121142", "121241", "114212", "124112", "124211", "411212", "421112", "421211", "212141",
        "214121", "412121", "111143", "111341", "131141", "114113", "114311", "411113", "411311", "113141",
        "114131", "311141", "411131", "211412", "211214", "211232", "2331112"
    )

    // Code 39 9-element bar/space patterns (1=narrow, 2=wide)
    private val code39Patterns = mapOf(
        '0' to "111221211", '1' to "211211112", '2' to "112211112", '3' to "212211111",
        '4' to "111221112", '5' to "211221111", '6' to "112221111", '7' to "111211212",
        '8' to "211211211", '9' to "112211211", 'A' to "211112112", 'B' to "112112112",
        'C' to "212112111", 'D' to "111122112", 'E' to "211122111", 'F' to "112122111",
        'G' to "111112212", 'H' to "211112211", 'I' to "112112211", 'J' to "111122211",
        'K' to "211111122", 'L' to "112111122", 'M' to "212111121", 'N' to "111121122",
        'O' to "211121121", 'P' to "112121121", 'Q' to "111111222", 'R' to "211111221",
        'S' to "112111221", 'T' to "111121221", 'U' to "221111112", 'V' to "122111112",
        'W' to "222111111", 'X' to "121121112", 'Y' to "221121111", 'Z' to "122121111",
        '-' to "121111212", '.' to "221111211", ' ' to "122111211", '$' to "121212111",
        '/' to "121211121", '+' to "121112121", '%' to "111212121", '*' to "121121211"
    )

    private val eanL = arrayOf(
        "3211", "2221", "2122", "1411", "1132", "1231", "1114", "1312", "1213", "3112"
    )
    private val eanG = arrayOf(
        "1123", "1222", "2212", "1141", "2311", "1321", "4111", "2131", "3121", "2113"
    )
    private val eanR = eanL
    private val eanParityByFirstDigit = arrayOf(
        "LLLLLL", "LLGLGG", "LLGGLG", "LLGGGL", "LGLLGG", "LGGLLG", "LGGGLL", "LGLGLG", "LGLGGL", "LGGLGL"
    )

    private val itfPatterns = arrayOf(
        "11221", "21112", "12112", "22111", "11212",
        "21211", "12211", "11122", "21121", "12121"
    )

    fun sanitizeCode128(raw: String): String {
        val sb = StringBuilder()
        raw.forEach { ch ->
            if (ch.code in 32..126) sb.append(ch)
        }
        return sb.toString().ifBlank { "1234567890" }
    }

    fun sanitizeCode39(raw: String): String {
        val clean = raw.uppercase()
            .filter { it in code39Patterns && it != '*' }
        return clean.ifBlank { "WMS-001" }
    }

    fun computeEan13CheckDigit(digits12: String): Int {
        val clean = digits12.filter { it.isDigit() }.padStart(12, '0').take(12)
        var sum = 0
        clean.forEachIndexed { idx, ch ->
            val d = ch - '0'
            sum += if (idx % 2 == 0) d else d * 3
        }
        return (10 - (sum % 10)) % 10
    }

    fun normalizeEan13(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        if (digits.isEmpty()) return "5901234567894"
        val base12 = digits.padEnd(12, '0').take(12)
        return base12 + computeEan13CheckDigit(base12)
    }

    fun normalizeItfDigits(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        if (digits.isEmpty()) return "12345678901231"
        val padded = if (digits.length < 14) digits.padStart(14, '0') else digits
        return if (padded.length % 2 == 0) padded else "0$padded"
    }

    fun sanitizeForZpl(symbology: BarcodeSymbology, raw: String): String {
        val noCtrl = raw.replace("^", " ").replace("~", " ").trim()
        return when (symbology) {
            BarcodeSymbology.CODE_128 -> sanitizeCode128(noCtrl)
            BarcodeSymbology.CODE_39 -> sanitizeCode39(noCtrl)
            BarcodeSymbology.EAN_13 -> normalizeEan13(noCtrl)
            BarcodeSymbology.ITF_14 -> normalizeItfDigits(noCtrl)
            BarcodeSymbology.QR_CODE, BarcodeSymbology.DATA_MATRIX, BarcodeSymbology.PDF417 ->
                noCtrl.ifBlank { "1234567890" }
        }
    }

    fun formatSerialToken(baseValue: Int, index: Int, step: Int, padDigits: Int): String {
        val num = baseValue + (index * step)
        return num.toString().padStart(padDigits.coerceIn(1, 10), '0')
    }

    fun validateBarcodePayload(
        symbology: BarcodeSymbology,
        data: String,
        moduleWidth: Int = 2,
        labelWidthMm: Int = 100,
        dpi: Int = 203
    ): BarcodeValidationResult {
        val raw = data.trim()
        if (raw.isEmpty()) {
            return BarcodeValidationResult(
                sanitizedValue = sanitizeForZpl(symbology, "1234567890"),
                isValid = false,
                statusMessage = "Puste dane kodu kreskowego",
                suggestedFixValue = "1234567890"
            )
        }
        return when (symbology) {
            BarcodeSymbology.EAN_13 -> {
                val digits = raw.filter { it.isDigit() }
                val fixed = normalizeEan13(digits)
                val valid = digits.length in 12..13 && raw.all { it.isDigit() }
                BarcodeValidationResult(
                    sanitizedValue = fixed,
                    isValid = valid,
                    statusMessage = if (valid) "EAN-13 poprawny ($fixed)" else "EAN-13 wymaga 12-13 cyfr (auto-suma: $fixed)",
                    suggestedFixValue = fixed
                )
            }
            BarcodeSymbology.ITF_14 -> {
                val digits = raw.filter { it.isDigit() }
                val fixed = normalizeItfDigits(digits)
                val valid = raw.all { it.isDigit() } && digits.isNotEmpty() && digits.length % 2 == 0
                BarcodeValidationResult(
                    sanitizedValue = fixed,
                    isValid = valid,
                    statusMessage = if (valid) "ITF-14 poprawny (${digits.length} cyfr)" else "ITF-14 wymaga parzystej liczby cyfr",
                    suggestedFixValue = fixed
                )
            }
            BarcodeSymbology.CODE_39 -> {
                val fixed = sanitizeCode39(raw)
                val valid = raw.uppercase().all { it in code39Patterns && it != '*' }
                val dotBudget = ((labelWidthMm * (dpi / 25.4)) * 0.85).toInt()
                val estDots = (fixed.length + 2) * 16 * moduleWidth.coerceIn(1, 6)
                val dense = estDots > dotBudget
                BarcodeValidationResult(
                    sanitizedValue = fixed,
                    isValid = valid,
                    statusMessage = when {
                        !valid -> "CODE 39 akceptuje A-Z, 0-9 oraz -.$/+%"
                        dense -> "Uwaga: kod CODE 39 może być zbyt szeroki ($estDots/${dotBudget} px)"
                        else -> "CODE 39 OK (${fixed.length} zn.)"
                    },
                    isDensityWarning = dense,
                    suggestedFixValue = fixed
                )
            }
            BarcodeSymbology.CODE_128 -> {
                val fixed = sanitizeCode128(raw)
                val valid = raw.all { it.code in 32..126 }
                val dotBudget = ((labelWidthMm * (dpi / 25.4)) * 0.88).toInt()
                val estDots = (fixed.length + 3) * 11 * moduleWidth.coerceIn(1, 6)
                val dense = estDots > dotBudget
                BarcodeValidationResult(
                    sanitizedValue = fixed,
                    isValid = valid,
                    statusMessage = when {
                        !valid -> "CODE 128 obsługuje znaki ASCII 32..126"
                        dense -> "Uwaga: kod CODE 128 jest bardzo gęsty ($estDots/${dotBudget} px)"
                        else -> "CODE 128 OK (${fixed.length} zn.)"
                    },
                    isDensityWarning = dense,
                    suggestedFixValue = fixed
                )
            }
            BarcodeSymbology.QR_CODE, BarcodeSymbology.DATA_MATRIX, BarcodeSymbology.PDF417 -> {
                val clean = sanitizeForZpl(symbology, raw)
                BarcodeValidationResult(
                    sanitizedValue = clean,
                    isValid = true,
                    statusMessage = "${symbology.title} OK (${clean.length} zn.)"
                )
            }
        }
    }

    fun validateSymbologies(
        symbologies: List<BarcodeSymbology>,
        data: String,
        moduleWidth: Int = 2,
        labelWidthMm: Int = 100,
        dpi: Int = 203
    ): BarcodeValidationResult {
        if (symbologies.isEmpty()) {
            return validateBarcodePayload(BarcodeSymbology.CODE_128, data, moduleWidth, labelWidthMm, dpi)
        }
        val results = symbologies.map { validateBarcodePayload(it, data, moduleWidth, labelWidthMm, dpi) }
        val firstInvalid = results.firstOrNull { !it.isValid }
        if (firstInvalid != null) return firstInvalid
        val firstDense = results.firstOrNull { it.isDensityWarning }
        return firstDense ?: results.first()
    }

    fun encode1DBars(symbology: BarcodeSymbology, rawValue: String): List<Int> {
        val data = sanitizeForZpl(symbology, rawValue)
        return when (symbology) {
            BarcodeSymbology.CODE_128 -> encodeCode128B(data)
            BarcodeSymbology.CODE_39 -> encodeCode39(data)
            BarcodeSymbology.EAN_13 -> encodeEan13(data)
            BarcodeSymbology.ITF_14 -> encodeItf(data)
            BarcodeSymbology.QR_CODE, BarcodeSymbology.DATA_MATRIX, BarcodeSymbology.PDF417 -> encodeCode128B(data)
        }
    }

    private fun encodeCode128B(data: String): List<Int> {
        val result = mutableListOf<Int>()
        fun appendPattern(patternIdx: Int) {
            val pat = code128Patterns[patternIdx.coerceIn(0, 106)]
            pat.forEach { ch -> result.add(ch - '0') }
        }
        appendPattern(104) // Start Code B
        var checksum = 104
        data.forEachIndexed { idx, ch ->
            val codeVal = (ch.code - 32).coerceIn(0, 95)
            checksum += (idx + 1) * codeVal
            appendPattern(codeVal)
        }
        appendPattern(checksum % 103)
        appendPattern(106) // Stop
        return result
    }

    private fun encodeCode39(data: String): List<Int> {
        val result = mutableListOf<Int>()
        val full = "*$data*"
        full.forEachIndexed { idx, ch ->
            val pat = code39Patterns[ch] ?: code39Patterns['-'] ?: "111221211"
            pat.forEach { w -> result.add(w - '0') }
            if (idx < full.lastIndex) {
                result.add(1) // inter-character narrow gap
            }
        }
        return result
    }

    private fun encodeEan13(data: String): List<Int> {
        val digits = normalizeEan13(data)
        val result = mutableListOf<Int>()
        // Start guard 101 (bar, space, bar)
        result.add(1); result.add(1); result.add(1)
        val first = (digits[0] - '0').coerceIn(0, 9)
        val parity = eanParityByFirstDigit[first]
        // Left 6 digits (2..7 in 1-based) -> each starts with SPACE in standard EAN? Wait: alternating bar/space starts after bar: space, bar, space, bar
        for (i in 0 until 6) {
            val d = (digits[i + 1] - '0').coerceIn(0, 9)
            val pat = if (parity[i] == 'L') eanL[d] else eanG[d]
            pat.forEach { result.add(it - '0') }
        }
        // Center guard 01010 -> S B S B S
        result.add(1); result.add(1); result.add(1); result.add(1); result.add(1)
        // Right 6 digits
        for (i in 7 until 13) {
            val d = (digits[i] - '0').coerceIn(0, 9)
            eanR[d].forEach { result.add(it - '0') }
        }
        // End guard 101
        result.add(1); result.add(1); result.add(1)
        return result
    }

    private fun encodeItf(data: String): List<Int> {
        val digits = normalizeItfDigits(data)
        val result = mutableListOf<Int>()
        // Start guard: narrow B S B S
        result.add(1); result.add(1); result.add(1); result.add(1)
        var i = 0
        while (i + 1 < digits.length) {
            val d1 = (digits[i] - '0').coerceIn(0, 9)
            val d2 = (digits[i + 1] - '0').coerceIn(0, 9)
            val p1 = itfPatterns[d1]
            val p2 = itfPatterns[d2]
            for (k in 0 until 5) {
                result.add(p1[k] - '0') // bar
                result.add(p2[k] - '0') // space
            }
            i += 2
        }
        // Stop guard: wide bar, narrow space, narrow bar
        result.add(2); result.add(1); result.add(1)
        return result
    }

    fun build2DMatrix(symbology: BarcodeSymbology, data: String): Array<BooleanArray> {
        val clean = sanitizeForZpl(symbology, data)
        return when (symbology) {
            BarcodeSymbology.QR_CODE -> buildQrPreview(clean)
            BarcodeSymbology.DATA_MATRIX -> buildDataMatrixPreview(clean)
            BarcodeSymbology.PDF417 -> buildPdf417Preview(clean)
            else -> buildQrPreview(clean)
        }
    }

    private fun buildQrPreview(data: String): Array<BooleanArray> {
        val size = if (data.length > 48) 29 else 25
        val matrix = Array(size) { BooleanArray(size) }

        fun drawFinder(row0: Int, col0: Int) {
            for (r in 0 until 7) {
                for (c in 0 until 7) {
                    val border = r == 0 || r == 6 || c == 0 || c == 6
                    val core = r in 2..4 && c in 2..4
                    matrix[row0 + r][col0 + c] = border || core
                }
            }
        }
        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        // Timing patterns
        for (i in 8 until size - 8) {
            val v = i % 2 == 0
            matrix[6][i] = v
            matrix[i][6] = v
        }

        // Deterministic payload fill outside finder/quiet zones
        var hash = data.hashCode()
        val bytes = data.toByteArray()
        var idx = 0
        for (r in 0 until size) {
            for (c in 0 until size) {
                val inTopLeft = r < 8 && c < 8
                val inTopRight = r < 8 && c >= size - 8
                val inBottomLeft = r >= size - 8 && c < 8
                val inTiming = r == 6 || c == 6
                if (!inTopLeft && !inTopRight && !inBottomLeft && !inTiming) {
                    val b = bytes.getOrNull(idx % bytes.size.coerceAtLeast(1))?.toInt() ?: 0
                    hash = hash * 31 + b + r * 7 + c * 13
                    matrix[r][c] = abs(hash) % 2 == 0
                    idx++
                }
            }
        }
        return matrix
    }

    private fun buildDataMatrixPreview(data: String): Array<BooleanArray> {
        val size = 18
        val matrix = Array(size) { BooleanArray(size) }
        for (i in 0 until size) {
            matrix[i][0] = true
            matrix[size - 1][i] = true
            matrix[0][i] = (i % 2 == 0)
            matrix[i][size - 1] = ((size - 1 - i) % 2 == 0)
        }
        var seed = data.hashCode()
        val bytes = data.toByteArray()
        for (r in 1 until size - 1) {
            for (c in 1 until size - 1) {
                val b = bytes.getOrNull((r * size + c) % bytes.size.coerceAtLeast(1))?.toInt() ?: 0
                seed = seed * 17 + b + r * 3 + c
                matrix[r][c] = (seed and 1) == 0
            }
        }
        return matrix
    }

    private fun buildPdf417Preview(data: String): Array<BooleanArray> {
        val rows = 10
        val cols = 38
        val matrix = Array(rows) { BooleanArray(cols) }
        val startPattern = booleanArrayOf(true, true, true, true, true, true, true, true, false, true, false, true, false, true, false, false, false)
        var seed = data.hashCode()
        val bytes = data.toByteArray()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (c < 6) {
                    matrix[r][c] = startPattern[c % startPattern.size]
                } else if (c >= cols - 6) {
                    matrix[r][c] = c == cols - 6 || c == cols - 4 || c == cols - 1
                } else {
                    val b = bytes.getOrNull((r * cols + c) % bytes.size.coerceAtLeast(1))?.toInt() ?: 0
                    seed = seed * 31 + b + r + c
                    matrix[r][c] = abs(seed) % 3 != 0
                }
            }
        }
        return matrix
    }
}
