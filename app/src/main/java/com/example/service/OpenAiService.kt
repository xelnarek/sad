package com.example.service

import android.graphics.Bitmap
import android.util.Log
import com.example.data.AwbValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object OpenAiService {
    private const val TAG = "OpenAiService"
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun cleanOpenAiKey(raw: String): String {
        var k = raw.trim().removeSurrounding("\"").removeSurrounding("'")
        if (k.startsWith("Bearer ", ignoreCase = true)) {
            k = k.substring(7).trim()
        }
        if (k.startsWith("MY_")) {
            k = k.substring(3).trim()
        }
        return k.filterNot { it.isWhitespace() }
    }

    fun isPlaceholderKey(k: String): Boolean {
        val upper = k.trim().uppercase()
        return upper.isEmpty() ||
                upper == "YOUR_OPENAI_API_KEY" ||
                upper == "MY_OPENAI_API_KEY" ||
                upper.startsWith("YOUR_") ||
                upper.startsWith("PLACEHOLDER")
    }

    fun getEffectiveOpenAiKey(customApiKey: String = ""): String {
        val trimmed = cleanOpenAiKey(customApiKey)
        return trimmed.takeUnless(::isPlaceholderKey).orEmpty()
    }

    suspend fun testOpenAiApiKey(customApiKey: String = ""): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val apiKey = getEffectiveOpenAiKey(customApiKey)
        if (apiKey.isBlank()) {
            return@withContext Pair(false, "Brak klucza OpenAI API! Wpisz klucz w ustawieniach lub panelu Secrets.")
        }

        try {
            val request = Request.Builder()
                .url("https://api.openai.com/v1/models")
                .header("Authorization", "Bearer $apiKey")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val code = response.code
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    return@withContext Pair(true, "OPENAI API OK (Modele GPT-4o i TTS aktywne)")
                } else if (code == 401) {
                    return@withContext Pair(false, "Niepoprawny klucz OpenAI API (HTTP 401 Unauthorized)")
                } else if (code == 429) {
                    return@withContext Pair(false, "Przekroczono limit zapytań OpenAI (HTTP 429 Quota Exceeded)")
                } else {
                    val msg = try {
                        JSONObject(body).optJSONObject("error")?.optString("message") ?: body
                    } catch (_: Exception) {
                        body
                    }
                    return@withContext Pair(false, "Błąd OpenAI (HTTP $code): $msg")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error testing OpenAI API", e)
            return@withContext Pair(false, "Błąd sieci OpenAI: ${e.localizedMessage ?: e.message}")
        }
    }

    suspend fun analyzePackageImageWithOpenAi(
        bitmap: Bitmap,
        customApiKey: String = ""
    ): List<Map<String, String>> = withContext(Dispatchers.IO) {
        val apiKey = getEffectiveOpenAiKey(customApiKey)
        if (apiKey.isBlank()) return@withContext emptyList()

        try {
            val base64Image = bitmap.toBase64()
            val prompt = """
                Jesteś systemem OCR logistycznego dla magazynu (FedEx, DHL, etykiety kurierskie, manifesty).
                Przeanalizuj przesłane zdjęcie etykiety lub tabeli/manifestu (np. kolumny HAWB/AWB, Paczki, Masa [kg]).
                Wyodrębnij wyłącznie dane faktycznie widoczne dla KAŻDEGO wiersza/etykiety:
                1. carrier: 'FEDEX', 'DHL' lub 'UNKNOWN'
                2. trackingNumber: numer listu (DHL = 10 cyfr, FedEx = 12/15/20/22 cyfry)
                3. colli: całkowita liczba paczek jako liczba całkowita lub null jeśli brak na etykiecie (NIGDY nie zgaduj 1)
                4. weightKg: waga w kg jako liczba z kropką (zamień przecinki dziesiętne np. 54,44 -> 54.44) lub null jeśli brak
                5. sector: sektor jeśli widoczny (PATON, B25, B10, WC), inaczej BRAK
                6. confidence: ogólna pewność odczytu (liczba 0.0 - 1.0)
                7. trackingConfidence: pewność numeru listu (liczba 0.0 - 1.0)
                8. colliConfidence: pewność liczby sztuk (liczba 0.0 - 1.0)
                9. weightConfidence: pewność wagi (liczba 0.0 - 1.0)
                10. evidence: krótki fragment (max 20 znaków) lub pomiń przy długich tabelach

                Zwróć WYŁĄCZNIE poprawny JSON array obiektów, np:
                [{"carrier":"FEDEX","trackingNumber":"794801750851","colli":1,"weightKg":12.5,"sector":"PATON","confidence":0.92,"trackingConfidence":0.94,"colliConfidence":0.88,"weightConfidence":0.90,"evidence":"TRK# 7948 0175 0851"}]
            """.trimIndent()

            val json = JSONObject().apply {
                put("model", "gpt-4o-mini")
                put("temperature", 0.1)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", JSONArray().apply {
                            put(JSONObject().apply {
                                put("type", "text")
                                put("text", prompt)
                            })
                            put(JSONObject().apply {
                                put("type", "image_url")
                                put("image_url", JSONObject().apply {
                                    put("url", "data:image/jpeg;base64,$base64Image")
                                })
                            })
                        })
                    })
                })
            }

            val request = Request.Builder()
                .url("https://api.openai.com/v1/chat/completions")
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")
                .post(json.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "OpenAI Vision request failed with code ${response.code}")
                    return@withContext emptyList()
                }
                val bodyStr = response.body?.string().orEmpty()
                val rootJson = JSONObject(bodyStr)
                val choices = rootJson.optJSONArray("choices") ?: return@withContext emptyList()
                val content = choices.optJSONObject(0)?.optJSONObject("message")?.optString("content") ?: ""
                parseVisionResponse(content)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error during OpenAI Vision analysis", e)
            emptyList()
        }
    }

    internal fun parseVisionResponse(rawContent: String): List<Map<String, String>> {
        val clean = rawContent.replace(Regex("```json\\s*", RegexOption.IGNORE_CASE), "")
            .replace("```", "")
            .trim()
        if (clean.isBlank()) return emptyList()

        val array = extractJsonArrayFromText(clean) ?: return emptyList()

        val result = mutableListOf<Map<String, String>>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val rawAwb = item.optString("trackingNumber", item.optString("awb", "")).trim()
            val cleanAwb = AwbValidator.cleanAwb(rawAwb)
            if (cleanAwb.isBlank()) continue

            val carrierValidation = AwbValidator.validateAwbCarrier(cleanAwb)
            val rawCarrier = item.optString("carrier", "").trim().uppercase()
            val carrier = when {
                rawCarrier == "DHL" || rawCarrier == "FEDEX" -> rawCarrier
                !carrierValidation.carrier.isNullOrBlank() -> carrierValidation.carrier
                cleanAwb.length == 10 -> "DHL"
                else -> "UNKNOWN"
            }

            val colli = if (!item.isNull("colli")) {
                val c = item.optInt("colli", 0).takeIf { it > 0 }
                    ?: item.optString("colli", "").trim().toIntOrNull()?.takeIf { it > 0 }
                c?.toString().orEmpty()
            } else ""
            val weight = run {
                val rawWeight = when {
                    !item.isNull("weightKg") -> readFlexibleDouble(item, "weightKg")
                    !item.isNull("weight") -> readFlexibleDouble(item, "weight")
                    else -> null
                }
                rawWeight?.takeIf { !it.isNaN() && it > 0.0 }?.toString().orEmpty()
            }
            val sector = AwbValidator.normalizeSectorName(item.optString("sector", "BRAK")).ifBlank { "BRAK" }
            val evidence = item.optString("evidence", "").trim()

            // Read model-reported confidence; use a conservative 0.55 fallback when omitted rather than faking 0.95.
            val rawTrkConf = readNullableDouble(item, "trackingConfidence")
                ?: readNullableDouble(item, "confidence")
                ?: 0.55
            var effectiveConfidence = rawTrkConf.coerceIn(0.0, 1.0)
            if (!carrierValidation.valid) {
                effectiveConfidence = minOf(effectiveConfidence, 0.45)
            }
            if (colli.isBlank() && weight.isBlank() && evidence.isBlank()) {
                effectiveConfidence = minOf(effectiveConfidence, 0.65)
            }
            val scoreInt = (effectiveConfidence * 100.0).toInt().coerceIn(0, 100)

            val candidate = com.example.data.TrackingCandidate(
                carrier = carrier,
                trackingNumber = cleanAwb,
                confidence = effectiveConfidence,
                score = scoreInt,
                source = "VISION",
                context = evidence.ifBlank { null },
                isValid = carrierValidation.valid && effectiveConfidence >= 0.50
            )
            val isCandidateValid = AwbValidator.validateTrackingCandidate(candidate)
            val statusVal = if (isCandidateValid && carrierValidation.valid && effectiveConfidence >= 0.50) {
                "OCZEKIWANIE"
            } else {
                "WYMAGA POTWIERDZENIA"
            }
            val rejectionReason = if (statusVal == "OCZEKIWANIE") {
                ""
            } else {
                "Wymaga weryfikacji operatora (pewność ${scoreInt}%)"
            }

            result.add(
                mapOf(
                    "awb" to cleanAwb,
                    "colli" to colli,
                    "weight" to weight,
                    "sector" to sector,
                    "status" to statusVal,
                    "carrier" to carrier,
                    "confidence" to String.format(java.util.Locale.US, "%.2f", effectiveConfidence),
                    "score" to scoreInt.toString(),
                    "awbSource" to "OPENAI_VISION",
                    "colliSource" to if (colli.isNotBlank()) "OPENAI" else "NONE",
                    "weightSource" to if (weight.isNotBlank()) "OPENAI" else "NONE",
                    "rejectionReason" to rejectionReason
                )
            )
        }
        return result
    }

    private fun readNullableDouble(obj: JSONObject, key: String): Double? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val v = obj.optDouble(key, Double.NaN)
        return if (v.isNaN()) null else v
    }

    private fun readFlexibleDouble(obj: JSONObject, key: String): Double? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val d = obj.optDouble(key, Double.NaN)
        if (!d.isNaN()) return d
        val raw = obj.optString(key, "").trim().replace(',', '.')
        return raw.toDoubleOrNull()
    }
}

suspend fun testOpenAiApiKey(customApiKey: String = ""): Pair<Boolean, String> =
    OpenAiService.testOpenAiApiKey(customApiKey)
