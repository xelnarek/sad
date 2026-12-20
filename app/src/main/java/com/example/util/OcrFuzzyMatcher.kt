package com.example.util

import kotlin.math.min

object OcrFuzzyMatcher {
    fun correctOcrArtifacts(input: String): String {
        if (input.isBlank()) return ""
        val trimmed = input.trim().uppercase()
        // If mostly digits or prefixed with common DHL/FedEx patterns, fix common OCR confusions
        val digitLike = trimmed.count { it.isDigit() || it in "OQDIZSBG" }
        return if (digitLike >= (trimmed.length * 0.6f)) {
            buildString(trimmed.length) {
                trimmed.forEachIndexed { idx, ch ->
                    val mapped = when (ch) {
                        'O', 'Q', 'D' -> if (idx >= 3 || trimmed.all { it.isDigit() || it in "OQDIlZS|" }) '0' else ch
                        'I', 'l', '|' -> '1'
                        'Z' -> '2'
                        'S' -> '5'
                        'G' -> '6'
                        'B' -> '8'
                        else -> ch
                    }
                    append(mapped)
                }
            }
        } else {
            trimmed
        }
    }

    fun levenshteinDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length

        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            for (j in 0..b.length) {
                prev[j] = curr[j]
            }
        }
        return prev[b.length]
    }

    fun similarityScore(a: String, b: String): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        val maxLen = maxOf(a.length, b.length)
        if (maxLen == 0) return 1.0
        val dist = levenshteinDistance(a.uppercase(), b.uppercase())
        return (1.0 - dist.toDouble() / maxLen.toDouble()).coerceIn(0.0, 1.0)
    }

    fun fuzzyMatchCandidate(query: String, candidates: List<String>): Pair<String, Double>? {
        val cleanedQuery = query.trim()
        if (cleanedQuery.isBlank() || candidates.isEmpty()) return null
        var bestCandidate: String? = null
        var bestScore = -1.0
        for (cand in candidates) {
            val score = similarityScore(cleanedQuery, cand)
            if (score > bestScore) {
                bestScore = score
                bestCandidate = cand
            }
        }
        return if (bestCandidate != null && bestScore >= 0.65) {
            bestCandidate to bestScore
        } else {
            null
        }
    }
}
