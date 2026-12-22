package com.example.service

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.example.data.AwbValidator
import com.example.data.OcrParsingDebugReport
import com.example.data.TrackingCandidate
import com.example.util.OcrImageEnhancer
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.ceil

private const val TAG = "GeminiService"

internal const val PRIMARY_GEMINI_MODEL = "gemini-helium"
internal const val FALLBACK_GEMINI_MODEL = "gemini-3.5-flash-lite"
internal const val MAX_OCR_IMAGE_EDGE = 1600
internal const val OCR_JPEG_QUALITY = 82
internal const val MAX_INLINE_IMAGE_BYTES = 7 * 1024 * 1024
internal const val TALL_MANIFEST_ASPECT_RATIO = 2.2f

private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val HIGH_THINKING_TIMEOUT_MS = 30_000L
private const val FALLBACK_TIMEOUT_MS = 30_000L
private const val MAX_MANIFEST_STRIPS = 3
private const val MANIFEST_STRIP_OVERLAP_RATIO = 0.14f
internal const val DEFAULT_QUOTA_COOLDOWN_SECONDS = 60L
private const val MAX_QUOTA_COOLDOWN_SECONDS = 600L

internal const val MSG_QUOTA_EXHAUSTED_PL =
    "Chmura AI chwilowo zajęta — działa lokalny odczyt"

internal fun formatQuotaCooldownMessage(remainingSeconds: Int): String =
    "Chmura AI chwilowo zajęta — działa lokalny odczyt (${remainingSeconds.coerceAtLeast(1)} s)"

private val RETRY_AFTER_REGEX = Regex("retry[-_ ]?(?:after|in)\\s*[:=]?\\s*(\\d+(?:\\.\\d+)?)\\s*s?", RegexOption.IGNORE_CASE)

@VisibleForTesting
internal fun parseRetryAfterSeconds(rawMessage: String?): Long? {
    val msg = rawMessage.orEmpty()
    val match = RETRY_AFTER_REGEX.find(msg) ?: return null
    val parsed = match.groupValues[1].toDoubleOrNull() ?: return null
    return ceil(parsed).toLong().coerceIn(5L, MAX_QUOTA_COOLDOWN_SECONDS)
}

/**
 * Shared circuit-breaker for HTTP 429 / RESOURCE_EXHAUSTED responses so warehouse scanning
 * immediately falls back to local ML Kit without spamming cloud retries.
 */
object AiQuotaCooldown {
    private val _cooldownUntilMs = MutableStateFlow(0L)
    val cooldownUntilMs: StateFlow<Long> = _cooldownUntilMs.asStateFlow()

    fun remainingSeconds(nowMs: Long = System.currentTimeMillis()): Int {
        val diff = _cooldownUntilMs.value - nowMs
        if (diff <= 0L) return 0
        return ceil(diff / 1000.0).toInt().coerceAtLeast(1)
    }

    fun isCoolingDown(nowMs: Long = System.currentTimeMillis()): Boolean =
        remainingSeconds(nowMs) > 0

    fun activateFromError(rawMessage: String?, nowMs: Long = System.currentTimeMillis()): Int {
        val seconds = parseRetryAfterSeconds(rawMessage) ?: DEFAULT_QUOTA_COOLDOWN_SECONDS
        val target = nowMs + seconds * 1000L
        if (target > _cooldownUntilMs.value) {
            _cooldownUntilMs.value = target
        }
        return remainingSeconds(nowMs)
    }

    @VisibleForTesting
    internal fun activateForSeconds(seconds: Long, nowMs: Long = System.currentTimeMillis()) {
        _cooldownUntilMs.value = nowMs + seconds.coerceAtLeast(0L) * 1000L
    }

    @VisibleForTesting
    internal fun clear() {
        _cooldownUntilMs.value = 0L
    }
}

private val HTTP_429_REGEX = Regex("\\b429\\b")
private val HTTP_401_403_REGEX = Regex("\\b(?:401|403)\\b")
private val HTTP_402_REGEX = Regex("\\b402\\b")
private val HTTP_400_REGEX = Regex("\\b400\\b")
private val TRANSIENT_503_504_REGEX = Regex("\\b(?:503|504)\\b")

private val QUOTA_ERROR_PHRASES = listOf(
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests"
)

private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "deadline exceeded",
    "timed out"
)

internal enum class AiFailureCategory {
    QUOTA_429,
    AUTH_401_403,
    BILLING_402,
    INVALID_400,
    TRANSIENT_503_TIMEOUT,
    OFFLINE,
    UNKNOWN
}

private val VISION_LOGISTICS_PROMPT = """
    Jesteś precyzyjnym systemem OCR dla magazynu kurierskiego (etykiety DHL/FedEx oraz tabele/manifesty HAWB, Paczki, Masa [kg]).
    Zwróć WYŁĄCZNIE poprawną tablicę JSON obiektów zgodną ze schematem.

    Zasady odczytu:
    1. Tabele i manifesty (np. kolumny HAWB | Paczki | Masa [kg]): wyodrębnij KAŻDY widoczny wiersz, ściśle pilnując wyrównania HAWB -> Paczki -> Masa [kg].
    2. Waga (weightKg): na jednej stronie mogą mieszać się kropki (21.8, 106.0) oraz przecinki (1,81, 54,44, 0,91, 5,9). Zawsze zwróć liczbę z kropką dziesiętną (lub null gdy brak).
    3. Paczki (colli): liczba całkowita (minimum 1 dla paczki; jeśli na liście widać 2, 4, 5, 8, 11 — zwróć dokładnie tę liczbę). Gdy brak informacji na pojedynczej etykiecie, zwróć null.
    4. Zakreślenia markerem i cienie na zgięciu papieru NIE dyskwalifikują wiersza — odczytaj tekst pod zakreśleniem, jeśli cyfry są widoczne.
    5. Ignoruj ucięte cyfry/fragmenty sąsiednich kolumn przy lewej lub prawej krawędzi zdjęcia (np. samotne 1, 2, 3, 6).
    6. NIE zgaduj brakujących lub nieczytelnych cyfr AWB. Gdy numer jest niepewny lub rozmazany, ustaw confidence: "low" i wpisz krótki powód w notes.
    7. Pola obiektu:
       - awb: oczyszczony kod bez spacji i myślników (DHL: 10 cyfr lub JJD..., FedEx: 12/14/15/20/22 cyfry)
       - carrier: "DHL" | "FEDEX" | "UNKNOWN"
       - colli: integer (min 1) lub null
       - weightKg: number lub null
       - sector: sektor (np. PATON, B25, B10, WC) lub pomiń/BRAK gdy brak
       - confidence: "high" | "low"
       - notes: krótki powód (max 40 znaków) WYŁĄCZNIE gdy confidence = "low"; pomiń dla "high", aby uniknąć ucięcia długiej listy.
""".trimIndent()

private object FirebaseGeminiModels {
    private val packageItemSchema: Schema = Schema.obj(
        properties = mapOf(
            "awb" to Schema.string("Oczyszczony numer AWB/HAWB bez spacji i myślników"),
            "carrier" to Schema.enumeration(
                values = listOf("DHL", "FEDEX", "UNKNOWN"),
                description = "Przewoźnik przesyłki"
            ),
            "colli" to Schema.integer("Liczba paczek (min 1) lub null", nullable = true),
            "weightKg" to Schema.double("Waga w kg (kropka dziesiętna) lub null", nullable = true),
            "sector" to Schema.string("Sektor (PATON, B25, B10, WC) lub BRAK", nullable = true),
            "confidence" to Schema.enumeration(
                values = listOf("high", "low"),
                description = "Pewność odczytu numeru AWB"
            ),
            "notes" to Schema.string("Krótki powód niskiej pewności (tylko dla low)", nullable = true)
        ),
        optionalProperties = listOf(
            "colli",
            "weightKg",
            "sector",
            "notes"
        )
    )

    // Note: firebase-ai:18.1.0 GenerationConfig does not expose mediaResolution yet;
    // image detail & payload size are controlled via 1600px JPEG 0.82 compression and manifest strip tiling.
    // Zero deprecated temperature, topP, or topK parameters are passed to Gemini 4 / Helium models.
    private fun createGeneralModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun createVisionStructuredModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = Schema.array(packageItemSchema)
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    // Primary Free Tier model: gemini-helium (LOW by default, HIGH for automatic background retry).
    val primaryModel: GenerativeModel by lazy {
        createGeneralModel(modelName = PRIMARY_GEMINI_MODEL, level = ThinkingLevel.LOW)
    }

    // Fallback Free Tier model: gemini-3.5-flash-lite (MINIMAL thinking level).
    val fallbackModel: GenerativeModel by lazy {
        createGeneralModel(modelName = FALLBACK_GEMINI_MODEL, level = ThinkingLevel.MINIMAL)
    }

    val primaryVisionModel: GenerativeModel by lazy {
        createVisionStructuredModel(modelName = PRIMARY_GEMINI_MODEL, level = ThinkingLevel.LOW)
    }

    val primaryVisionHighModel: GenerativeModel by lazy {
        createVisionStructuredModel(modelName = PRIMARY_GEMINI_MODEL, level = ThinkingLevel.HIGH)
    }

    val fallbackVisionModel: GenerativeModel by lazy {
        createVisionStructuredModel(modelName = FALLBACK_GEMINI_MODEL, level = ThinkingLevel.MINIMAL)
    }
}

@VisibleForTesting
internal fun classifyAiFailureMessage(rawMessage: String?, isTimeout: Boolean = false, isQuotaException: Boolean = false): AiFailureCategory {
    if (isTimeout) return AiFailureCategory.TRANSIENT_503_TIMEOUT
    val msg = rawMessage.orEmpty().lowercase(Locale.ROOT)
    if (isQuotaException || HTTP_429_REGEX.containsMatchIn(msg) || QUOTA_ERROR_PHRASES.any { it in msg }) {
        return AiFailureCategory.QUOTA_429
    }
    if ("app check" in msg || HTTP_401_403_REGEX.containsMatchIn(msg)) {
        return AiFailureCategory.AUTH_401_403
    }
    if (HTTP_402_REGEX.containsMatchIn(msg) || "billing" in msg || "payment required" in msg) {
        return AiFailureCategory.BILLING_402
    }
    if (HTTP_400_REGEX.containsMatchIn(msg)) {
        return AiFailureCategory.INVALID_400
    }
    if (TRANSIENT_503_504_REGEX.containsMatchIn(msg) || TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }) {
        return AiFailureCategory.TRANSIENT_503_TIMEOUT
    }
    return AiFailureCategory.UNKNOWN
}

@VisibleForTesting
internal fun classifyAiFailure(e: Exception): AiFailureCategory {
    return when (e) {
        is TimeoutCancellationException, is RequestTimeoutException -> AiFailureCategory.TRANSIENT_503_TIMEOUT
        is QuotaExceededException -> AiFailureCategory.QUOTA_429
        is ServerException -> classifyAiFailureMessage(e.message)
        else -> classifyAiFailureMessage(e.localizedMessage ?: e.message)
    }
}

@VisibleForTesting
internal fun formatPolishAiErrorMessage(category: AiFailureCategory, rawMessage: String? = null): String {
    val snippet = rawMessage.orEmpty().replace(Regex("\\s+"), " ").trim().take(120)
    return when (category) {
        AiFailureCategory.QUOTA_429 -> {
            val remaining = AiQuotaCooldown.remainingSeconds()
            if (remaining > 0) formatQuotaCooldownMessage(remaining) else MSG_QUOTA_EXHAUSTED_PL
        }
        AiFailureCategory.AUTH_401_403 ->
            "Błąd uprawnień lub App Check Firebase AI (401/403). Sprawdź rejestrację tokenu debug / uprawnienia projektu Firebase AI Logic." +
                if (snippet.isNotBlank()) " ($snippet)" else ""
        AiFailureCategory.BILLING_402 ->
            "Żądanie zablokowane przez plan / rozliczenia API (402). Aplikacja korzysta wyłącznie z darmowego Free Tier." +
                if (snippet.isNotBlank()) " ($snippet)" else ""
        AiFailureCategory.INVALID_400 ->
            "Nieprawidłowe żądanie AI (400)." + if (snippet.isNotBlank()) " ($snippet)" else ""
        AiFailureCategory.TRANSIENT_503_TIMEOUT ->
            "Serwer Firebase AI chwilowo niedostępny lub przekroczono czas odpowiedzi — spróbuj ponownie lub użyj odczytu lokalnego."
        AiFailureCategory.OFFLINE ->
            "Brak sieci — użyto lokalnego OCR ML Kit (tryb offline)."
        AiFailureCategory.UNKNOWN ->
            if (snippet.isNotBlank()) "Błąd Firebase AI Logic: $snippet" else "Błąd komunikacji z Firebase AI Logic."
    }
}

@VisibleForTesting
internal fun isTransientServerErrorMessage(rawMessage: String?): Boolean {
    val category = classifyAiFailureMessage(rawMessage)
    return category == AiFailureCategory.QUOTA_429 || category == AiFailureCategory.TRANSIENT_503_TIMEOUT
}

@VisibleForTesting
internal fun isTransientAiFailure(e: Exception): Boolean {
    val category = classifyAiFailure(e)
    return category == AiFailureCategory.QUOTA_429 || category == AiFailureCategory.TRANSIENT_503_TIMEOUT
}

private data class FallbackCallResult<T>(
    val value: T,
    val usedModel: String,
    val usedFallbackModel: Boolean
)

private suspend fun <T> runWithFallbackDetailed(
    primary: GenerativeModel = FirebaseGeminiModels.primaryModel,
    fallback: GenerativeModel = FirebaseGeminiModels.fallbackModel,
    primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
    block: suspend (GenerativeModel) -> T
): FallbackCallResult<T> {
    var primaryFailure: Exception? = null
    try {
        val result = withTimeout(primaryTimeoutMs) { block(primary) }
        return FallbackCallResult(result, PRIMARY_GEMINI_MODEL, usedFallbackModel = false)
    } catch (e: TimeoutCancellationException) {
        currentCoroutineContext().ensureActive()
        primaryFailure = e
        Log.w(TAG, "Primary $PRIMARY_GEMINI_MODEL timed out after ${primaryTimeoutMs}ms; switching to $FALLBACK_GEMINI_MODEL", e)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val category = classifyAiFailure(e)
        if (category == AiFailureCategory.QUOTA_429) {
            // Immediately trip cooldown and stop retrying cloud models to avoid 429 retry loops.
            val waitSec = AiQuotaCooldown.activateFromError(e.localizedMessage ?: e.message)
            Log.w(TAG, "Primary $PRIMARY_GEMINI_MODEL hit HTTP 429; activating cooldown (${waitSec}s) and skipping cloud fallback", e)
            throw e
        } else if (category != AiFailureCategory.TRANSIENT_503_TIMEOUT) {
            throw e
        }
        primaryFailure = e
        Log.w(TAG, "Primary $PRIMARY_GEMINI_MODEL hit transient error ($category); switching to $FALLBACK_GEMINI_MODEL", e)
    }
    try {
        val fallbackResult = withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        return FallbackCallResult(fallbackResult, FALLBACK_GEMINI_MODEL, usedFallbackModel = true)
    } catch (fallbackError: CancellationException) {
        if (fallbackError is TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            throw fallbackError
        }
        throw fallbackError
    } catch (fallbackError: Exception) {
        if (classifyAiFailure(fallbackError) == AiFailureCategory.QUOTA_429) {
            AiQuotaCooldown.activateFromError(fallbackError.localizedMessage ?: fallbackError.message)
        }
        Log.w(TAG, "Fallback $FALLBACK_GEMINI_MODEL also failed (primary=${primaryFailure?.javaClass?.simpleName})", fallbackError)
        throw fallbackError
    }
}

private suspend fun GenerativeModel.generateStreamedText(prompt: String): String {
    val buffer = StringBuilder()
    generateContentStream(prompt).collect { chunk ->
        chunk.text?.let { buffer.append(it) }
    }
    return buffer.toString()
}

private suspend fun GenerativeModel.generateStreamedText(prompt: Content): String {
    val buffer = StringBuilder()
    generateContentStream(prompt).collect { chunk ->
        chunk.text?.let { buffer.append(it) }
    }
    return buffer.toString()
}

data class ImageAnalysisResult(
    val items: List<Map<String, String>>,
    val debugReport: OcrParsingDebugReport? = null,
    val aiDiagnostic: String? = null,
    val usedModel: String? = null,
    val usedFallbackModel: Boolean = false,
    val usedHighThinkingRetry: Boolean = false,
    val usedManifestStrips: Int = 1,
    val isOffline: Boolean = false,
    val errorCategory: String? = null
)

fun scaleBitmapForOcr(source: Bitmap, maxEdge: Int = MAX_OCR_IMAGE_EDGE): Bitmap {
    val w = source.width
    val h = source.height
    if (w <= maxEdge && h <= maxEdge) return source
    val scale = maxEdge.toFloat() / maxOf(w, h).toFloat()
    val newW = (w * scale).toInt().coerceAtLeast(1)
    val newH = (h * scale).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, newW, newH, true)
}

@VisibleForTesting
internal fun compressBitmapForInlineUpload(
    source: Bitmap,
    quality: Int = OCR_JPEG_QUALITY,
    maxBytes: Int = MAX_INLINE_IMAGE_BYTES
): ByteArray {
    var currentQuality = quality.coerceIn(50, 95)
    while (true) {
        val stream = ByteArrayOutputStream()
        source.compress(Bitmap.CompressFormat.JPEG, currentQuality, stream)
        val bytes = stream.toByteArray()
        if (bytes.size <= maxBytes || currentQuality <= 52) {
            return bytes
        }
        currentQuality -= 10
    }
}

@VisibleForTesting
internal fun sliceTallManifestIfNeeded(
    source: Bitmap,
    maxEdge: Int = MAX_OCR_IMAGE_EDGE,
    ratioThreshold: Float = TALL_MANIFEST_ASPECT_RATIO
): List<Bitmap> {
    val w = source.width
    val h = source.height
    if (w <= 0 || h <= 0) return listOf(source)
    val aspectRatio = h.toFloat() / w.toFloat()
    if (aspectRatio <= ratioThreshold) {
        return listOf(scaleBitmapForOcr(source, maxEdge))
    }

    val stripCount = ceil(aspectRatio / 1.4f).toInt().coerceIn(2, MAX_MANIFEST_STRIPS)
    val baseStripHeight = h / stripCount
    val overlap = (baseStripHeight * MANIFEST_STRIP_OVERLAP_RATIO).toInt().coerceAtLeast(1)
    val strips = mutableListOf<Bitmap>()
    for (idx in 0 until stripCount) {
        val top = (idx * baseStripHeight - if (idx > 0) overlap else 0).coerceAtLeast(0)
        val bottom = ((idx + 1) * baseStripHeight + if (idx < stripCount - 1) overlap else 0).coerceAtMost(h)
        val sliceH = (bottom - top).coerceAtLeast(1)
        val cropped = Bitmap.createBitmap(source, 0, top, w, sliceH)
        val scaled = scaleBitmapForOcr(cropped, maxEdge)
        if (scaled !== cropped && !cropped.isRecycled) {
            cropped.recycle()
        }
        strips.add(scaled)
    }
    return strips
}

@VisibleForTesting
internal fun shouldTriggerHighThinkingRetry(items: List<Map<String, String>>, rawResponse: String): Boolean {
    if (rawResponse.isBlank()) return true
    if (items.isEmpty()) return true
    val hasConfidentValidItem = items.any { item ->
        val cleanAwb = AwbValidator.cleanAwb(item["awb"])
        val validCarrier = AwbValidator.validateAwbCarrier(cleanAwb).valid
        val confStr = item["confidence"].orEmpty().lowercase(Locale.ROOT)
        val isHigh = confStr == "high" || (confStr.toDoubleOrNull() ?: 0.0) >= 0.70
        val statusOk = item["status"] != "WYMAGA POTWIERDZENIA"
        validCarrier && isHigh && statusOk
    }
    return !hasConfidentValidItem
}

@VisibleForTesting
internal fun mergeDeduplicatedOcrItems(
    batches: List<List<Map<String, String>>>
): List<Map<String, String>> {
    val merged = linkedMapOf<String, Map<String, String>>()
    batches.flatten().forEach { item ->
        val awb = AwbValidator.cleanAwb(item["awb"])
        if (awb.isBlank()) return@forEach
        val existing = merged[awb]
        if (existing == null) {
            merged[awb] = item
        } else {
            val existingOk = existing["status"] != "WYMAGA POTWIERDZENIA"
            val incomingOk = item["status"] != "WYMAGA POTWIERDZENIA"
            val existingScore = existing["score"]?.toIntOrNull() ?: 0
            val incomingScore = item["score"]?.toIntOrNull() ?: 0
            val chosen = existing.toMutableMap()
            val takeIncomingBase = (incomingOk && !existingOk) ||
                (incomingOk == existingOk && incomingScore > existingScore)
            if (takeIncomingBase) {
                chosen.clear()
                chosen.putAll(item)
            }
            if (chosen["colli"].isNullOrBlank() && !existing["colli"].isNullOrBlank()) {
                chosen["colli"] = existing["colli"].orEmpty()
                chosen["colliSource"] = existing["colliSource"].orEmpty()
            }
            if (chosen["colli"].isNullOrBlank() && !item["colli"].isNullOrBlank()) {
                chosen["colli"] = item["colli"].orEmpty()
                chosen["colliSource"] = item["colliSource"].orEmpty()
            }
            if (chosen["weight"].isNullOrBlank() && !existing["weight"].isNullOrBlank()) {
                chosen["weight"] = existing["weight"].orEmpty()
                chosen["weightSource"] = existing["weightSource"].orEmpty()
            }
            if (chosen["weight"].isNullOrBlank() && !item["weight"].isNullOrBlank()) {
                chosen["weight"] = item["weight"].orEmpty()
                chosen["weightSource"] = item["weightSource"].orEmpty()
            }
            if ((chosen["sector"].isNullOrBlank() || chosen["sector"] == "BRAK") &&
                !item["sector"].isNullOrBlank() && item["sector"] != "BRAK"
            ) {
                chosen["sector"] = item["sector"].orEmpty()
            }
            merged[awb] = chosen
        }
    }
    return merged.values.toList()
}

@VisibleForTesting
internal fun formatGoogleHttpError(code: Int, rawBody: String): String {
    val parsedMsg = runCatching {
        val err = JSONObject(rawBody).optJSONObject("error")
        val msg = err?.optString("message").orEmpty().trim()
        val status = err?.optString("status").orEmpty().trim()
        when {
            msg.isNotBlank() && status.isNotBlank() -> "$status: $msg"
            msg.isNotBlank() -> msg
            else -> rawBody.trim().take(180)
        }
    }.getOrDefault(rawBody.trim().take(180)).trim()
    return if (parsedMsg.isNotBlank()) "HTTP $code ($parsedMsg)" else "HTTP $code"
}

suspend fun testFirebaseAiLogicConnection(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    val activeCooldownSec = AiQuotaCooldown.remainingSeconds()
    if (activeCooldownSec > 0) {
        return@withContext false to formatQuotaCooldownMessage(activeCooldownSec)
    }
    try {
        val call = runWithFallbackDetailed(
            primary = FirebaseGeminiModels.primaryModel,
            fallback = FirebaseGeminiModels.fallbackModel
        ) { model ->
            model.generateStreamedText("Odpowiedz krótko: OK").trim()
        }
        val fbText = call.value
        if (fbText.isNotBlank()) {
            val fallbackNote = if (call.usedFallbackModel) " [fallback]" else ""
            true to "Chmura AI gotowa (${call.usedModel}$fallbackNote, odpowiedź: ${fbText.take(30)})"
        } else {
            false to "Chmura AI zwróciła pustą odpowiedź."
        }
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Firebase AI Logic test timed out", e)
        false to formatPolishAiErrorMessage(AiFailureCategory.TRANSIENT_503_TIMEOUT, e.message)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Firebase AI Logic test failed", e)
        val category = classifyAiFailure(e)
        if (category == AiFailureCategory.QUOTA_429) {
            val waitSec = AiQuotaCooldown.activateFromError(e.localizedMessage ?: e.message)
            false to formatQuotaCooldownMessage(waitSec)
        } else {
            false to formatPolishAiErrorMessage(category, e.localizedMessage ?: e.message)
        }
    }
}

suspend fun analyzePackageImage(
    bitmap: Bitmap,
    openAiKey: String = "",
    allowOpenAiVisionFallback: Boolean = false,
    skipCloud: Boolean = false
): List<Map<String, String>> = analyzePackageImageWithDebug(
    bitmap = bitmap,
    openAiKey = openAiKey,
    allowOpenAiVisionFallback = allowOpenAiVisionFallback,
    skipCloud = skipCloud
).items

suspend fun analyzePackageImageWithDebug(
    bitmap: Bitmap,
    openAiKey: String = "",
    allowOpenAiVisionFallback: Boolean = false,
    skipCloud: Boolean = false
): ImageAnalysisResult = withContext(Dispatchers.IO) {
    val scaledRgb = scaleBitmapForOcr(bitmap, MAX_OCR_IMAGE_EDGE)
    val activeCooldownSec = if (!skipCloud) AiQuotaCooldown.remainingSeconds() else 0
    val skipCloudEffective = skipCloud || activeCooldownSec > 0
    val manifestStrips = if (!skipCloudEffective) sliceTallManifestIfNeeded(bitmap, MAX_OCR_IMAGE_EDGE) else emptyList()
    val enhancedMono = OcrImageEnhancer.enhanceForOcr(scaledRgb)
    try {
        val (localText, localBarcodes) = coroutineScope {
            val textDeferred = async { recognizeLocalMlKitText(enhancedMono) }
            val barcodeDeferred = async { recognizeLocalMlKitBarcodes(scaledRgb) }
            textDeferred.await() to barcodeDeferred.await()
        }
        val localReport = if (localText.isNotBlank() || localBarcodes.isNotEmpty()) {
            AwbValidator.parseDocumentCandidatesWithDebug(
                rawText = localText,
                barcodeStrings = localBarcodes,
                defaultStatus = "OCZEKIWANIE"
            )
        } else null

        val localCandidates = localReport?.candidates.orEmpty()
        var usedModel: String? = null
        var usedFallbackModel = false
        var usedHighThinkingRetry = false
        var firebaseAiError: String? = null
        var failureCategory: AiFailureCategory? = null
        val stripBatches = mutableListOf<List<Map<String, String>>>()

        if (skipCloud) {
            usedModel = "ML Kit offline"
            failureCategory = AiFailureCategory.OFFLINE
            firebaseAiError = formatPolishAiErrorMessage(AiFailureCategory.OFFLINE)
        } else if (activeCooldownSec > 0) {
            usedModel = "ML Kit lokalny"
            failureCategory = AiFailureCategory.QUOTA_429
            firebaseAiError = formatQuotaCooldownMessage(activeCooldownSec)
        } else {
            val stripsToProcess = manifestStrips.ifEmpty { listOf(scaledRgb) }
            for (strip in stripsToProcess) {
                val jpegBytes = compressBitmapForInlineUpload(strip, OCR_JPEG_QUALITY, MAX_INLINE_IMAGE_BYTES)
                val promptContent = content {
                    inlineData(jpegBytes, "image/jpeg")
                    text(VISION_LOGISTICS_PROMPT)
                }
                try {
                    val primaryCall = runWithFallbackDetailed(
                        primary = FirebaseGeminiModels.primaryVisionModel,
                        fallback = FirebaseGeminiModels.fallbackVisionModel,
                        primaryTimeoutMs = PRIMARY_TIMEOUT_MS
                    ) { model ->
                        model.generateStreamedText(promptContent)
                    }
                    usedModel = primaryCall.usedModel
                    if (primaryCall.usedFallbackModel) {
                        usedFallbackModel = true
                    }
                    var bestItems = parseVisionJsonItems(primaryCall.value, localCandidates, localReport = null)

                    // Automatic background "Dokładny odczyt" (ThinkingLevel.HIGH) ONLY when LOW returns empty/invalid/all-low items.
                    if (!primaryCall.usedFallbackModel && shouldTriggerHighThinkingRetry(bestItems, primaryCall.value)) {
                        try {
                            usedHighThinkingRetry = true
                            val highText = withTimeout(HIGH_THINKING_TIMEOUT_MS) {
                                FirebaseGeminiModels.primaryVisionHighModel.generateStreamedText(promptContent)
                            }
                            val highItems = parseVisionJsonItems(highText, localCandidates, localReport = null)
                            val mergedCandidate = mergeDeduplicatedOcrItems(listOf(bestItems, highItems))
                            val highConfidentCount = highItems.count { it["status"] != "WYMAGA POTWIERDZENIA" }
                            val bestConfidentCount = bestItems.count { it["status"] != "WYMAGA POTWIERDZENIA" }
                            bestItems = if (highConfidentCount >= bestConfidentCount && highItems.isNotEmpty()) {
                                highItems
                            } else if (mergedCandidate.size > bestItems.size) {
                                mergedCandidate
                            } else {
                                bestItems
                            }
                        } catch (e: TimeoutCancellationException) {
                            currentCoroutineContext().ensureActive()
                            Log.w(TAG, "Background HIGH thinking retry timed out; keeping LOW result", e)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w(TAG, "Background HIGH thinking retry failed; keeping LOW result", e)
                        }
                    }

                    if (bestItems.isNotEmpty()) {
                        stripBatches.add(bestItems)
                    }
                } catch (e: TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    failureCategory = AiFailureCategory.TRANSIENT_503_TIMEOUT
                    firebaseAiError = formatPolishAiErrorMessage(AiFailureCategory.TRANSIENT_503_TIMEOUT, e.message)
                    Log.w(TAG, "Firebase AI Logic vision timed out after fallback", e)
                    break
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val category = classifyAiFailure(e)
                    failureCategory = category
                    if (category == AiFailureCategory.QUOTA_429) {
                        val waitSec = AiQuotaCooldown.activateFromError(e.localizedMessage ?: e.message)
                        firebaseAiError = formatQuotaCooldownMessage(waitSec)
                    } else {
                        firebaseAiError = formatPolishAiErrorMessage(category, e.localizedMessage ?: e.message)
                    }
                    Log.w(TAG, "Firebase AI Logic vision failed ($category)", e)
                    // Stop looping further strips on quota/auth/billing errors.
                    if (category == AiFailureCategory.QUOTA_429 ||
                        category == AiFailureCategory.AUTH_401_403 ||
                        category == AiFailureCategory.BILLING_402
                    ) {
                        break
                    }
                }
            }
        }

        val mergedVisionItems = if (stripBatches.isNotEmpty()) {
            enrichVisionItemsWithLocalReport(mergeDeduplicatedOcrItems(stripBatches), localReport)
        } else emptyList()

        if (mergedVisionItems.isNotEmpty()) {
            return@withContext ImageAnalysisResult(
                items = mergedVisionItems,
                debugReport = localReport,
                aiDiagnostic = firebaseAiError,
                usedModel = usedModel,
                usedFallbackModel = usedFallbackModel,
                usedHighThinkingRetry = usedHighThinkingRetry,
                usedManifestStrips = manifestStrips.size.coerceAtLeast(1),
                isOffline = skipCloud,
                errorCategory = failureCategory?.name
            )
        }

        if (!skipCloud && allowOpenAiVisionFallback && OpenAiService.getEffectiveOpenAiKey(openAiKey).isNotBlank()) {
            try {
                val openAiItems = OpenAiService.analyzePackageImageWithOpenAi(scaledRgb, openAiKey)
                if (openAiItems.isNotEmpty()) {
                    Log.i(TAG, "Dual-AI Collaboration: OpenAI Vision processed ${openAiItems.size} entries")
                    return@withContext ImageAnalysisResult(
                        items = enrichVisionItemsWithLocalReport(openAiItems, localReport),
                        debugReport = localReport,
                        aiDiagnostic = firebaseAiError,
                        usedModel = "openai-vision-fallback",
                        usedFallbackModel = true,
                        usedHighThinkingRetry = usedHighThinkingRetry,
                        usedManifestStrips = manifestStrips.size.coerceAtLeast(1),
                        isOffline = false,
                        errorCategory = failureCategory?.name
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "OpenAI fallback failed", e)
            }
        }

        val localEntries = localReport?.parsedEntries.orEmpty()
        val fallbackItems = localEntries.map { entry ->
            val cleanAwb = AwbValidator.cleanAwb(entry.awb)
            val validation = AwbValidator.validateAwbCarrier(cleanAwb)
            val carrier = validation.carrier ?: "UNKNOWN"
            val scoreInt = (entry.confidence * 100.0).toInt().coerceIn(0, 100)
            Log.d(
                "AwbDataFlow",
                "Local OCR Fallback -> AWB: $cleanAwb (src: ${entry.awbSource}), COLLI: ${entry.colli}, WEIGHT: ${entry.weight})"
            )
            mapOf(
                "awb" to cleanAwb,
                "colli" to if (entry.colli > 0) entry.colli.toString() else "",
                "weight" to if (entry.weight > 0.0) entry.weight.toString() else "",
                "sector" to entry.dest.ifBlank { "BRAK" },
                "status" to if (validation.valid && entry.confidence >= 0.50) "OCZEKIWANIE" else "WYMAGA POTWIERDZENIA",
                "carrier" to carrier,
                "confidence" to String.format(Locale.US, "%.2f", entry.confidence),
                "score" to scoreInt.toString(),
                "awbSource" to entry.awbSource.ifBlank { "OCR" },
                "colliSource" to entry.colliSource.ifBlank { "NONE" },
                "weightSource" to entry.weightSource.ifBlank { "NONE" }
            )
        }
        ImageAnalysisResult(
            items = fallbackItems,
            debugReport = localReport,
            aiDiagnostic = firebaseAiError,
            usedModel = usedModel ?: "ML Kit lokalny",
            usedFallbackModel = usedFallbackModel,
            usedHighThinkingRetry = usedHighThinkingRetry,
            usedManifestStrips = manifestStrips.size.coerceAtLeast(1),
            isOffline = skipCloud,
            errorCategory = failureCategory?.name
        )
    } finally {
        manifestStrips.forEach { strip ->
            if (strip !== bitmap && strip !== scaledRgb && !strip.isRecycled) {
                strip.recycle()
            }
        }
        if (enhancedMono !== scaledRgb && enhancedMono !== bitmap && !enhancedMono.isRecycled) {
            enhancedMono.recycle()
        }
        if (scaledRgb !== bitmap && !scaledRgb.isRecycled) {
            scaledRgb.recycle()
        }
    }
}

@VisibleForTesting
internal data class OcrLineBox(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val centerY: Double get() = (top + bottom) / 2.0
    val height: Int get() = (bottom - top).coerceAtLeast(1)
    val width: Int get() = (right - left).coerceAtLeast(1)
}

@VisibleForTesting
internal fun reconstructTableTextFromLines(lines: List<OcrLineBox>): String {
    val validLines = lines.mapNotNull { box ->
        val t = box.text.replace(Regex("\\s+"), " ").trim()
        if (t.isBlank()) null else box.copy(text = t)
    }
    if (validLines.isEmpty()) return ""

    val sortedHeights = validLines.map { it.height }.sorted()
    val medianHeight = sortedHeights[sortedHeights.size / 2].coerceAtLeast(12).toDouble()
    val rowTolerance = maxOf(8.0, medianHeight * 0.72)

    data class TableRow(val items: MutableList<OcrLineBox>, var avgY: Double)

    val rows = mutableListOf<TableRow>()
    val sortedLines = validLines.sortedWith(compareBy<OcrLineBox> { it.centerY }.thenBy { it.left })
    for (box in sortedLines) {
        var bestRow: TableRow? = null
        var bestDist = Double.MAX_VALUE
        for (row in rows) {
            val dist = kotlin.math.abs(box.centerY - row.avgY)
            if (dist <= rowTolerance && dist < bestDist) {
                val overlapsHorizontally = row.items.any { existing ->
                    val overlap = minOf(existing.right, box.right) - maxOf(existing.left, box.left)
                    val minW = minOf(existing.width, box.width).coerceAtLeast(1)
                    overlap > minW * 0.25
                }
                if (!overlapsHorizontally) {
                    bestRow = row
                    bestDist = dist
                }
            }
        }
        if (bestRow != null) {
            bestRow.items.add(box)
            bestRow.avgY = bestRow.items.map { it.centerY }.average()
        } else {
            rows.add(TableRow(items = mutableListOf(box), avgY = box.centerY))
        }
    }

    return rows
        .sortedBy { it.avgY }
        .joinToString("\n") { row ->
            row.items.sortedBy { it.left }.joinToString(" ") { it.text }
        }
}

private suspend fun recognizeLocalMlKitText(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
    val recognizer = try {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    } catch (e: Exception) {
        Log.w(TAG, "Local MLKit OCR init failed", e)
        if (cont.isActive) cont.resume("")
        return@suspendCancellableCoroutine
    }
    try {
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                runCatching { recognizer.close() }
                val boxes = visionText.textBlocks.flatMap { block ->
                    block.lines.mapNotNull { line ->
                        val rect = line.boundingBox ?: return@mapNotNull null
                        val txt = line.text.trim()
                        if (txt.isEmpty()) null else OcrLineBox(
                            text = txt,
                            left = rect.left,
                            top = rect.top,
                            right = rect.right,
                            bottom = rect.bottom
                        )
                    }
                }
                val reconstructed = if (boxes.isNotEmpty()) {
                    reconstructTableTextFromLines(boxes)
                } else {
                    visionText.text.orEmpty()
                }
                if (cont.isActive) cont.resume(reconstructed)
            }
            .addOnFailureListener { e ->
                runCatching { recognizer.close() }
                Log.w(TAG, "Local MLKit OCR failed", e)
                if (cont.isActive) cont.resume("")
            }
    } catch (e: Exception) {
        runCatching { recognizer.close() }
        Log.w(TAG, "Local MLKit OCR failed", e)
        if (cont.isActive) cont.resume("")
    }
}

private suspend fun recognizeLocalMlKitBarcodes(bitmap: Bitmap): List<String> = suspendCancellableCoroutine { cont ->
    val scanner = try {
        BarcodeScanning.getClient()
    } catch (e: Exception) {
        Log.w(TAG, "Local MLKit Barcode init failed", e)
        if (cont.isActive) cont.resume(emptyList())
        return@suspendCancellableCoroutine
    }
    try {
        val image = InputImage.fromBitmap(bitmap, 0)
        scanner.process(image)
            .addOnSuccessListener { barcodes ->
                runCatching { scanner.close() }
                val values = barcodes.mapNotNull { it.rawValue?.trim()?.takeIf { v -> v.isNotBlank() } }.distinct()
                if (cont.isActive) cont.resume(values)
            }
            .addOnFailureListener { e ->
                runCatching { scanner.close() }
                Log.w(TAG, "Local MLKit Barcode scan failed", e)
                if (cont.isActive) cont.resume(emptyList())
            }
    } catch (e: Exception) {
        runCatching { scanner.close() }
        Log.w(TAG, "Local MLKit Barcode scan failed", e)
        if (cont.isActive) cont.resume(emptyList())
    }
}

internal fun extractJsonArrayFromText(rawText: String): JSONArray? {
    val clean = rawText.replace(Regex("```json\\s*", RegexOption.IGNORE_CASE), "")
        .replace("```", "")
        .trim()
    if (clean.isBlank()) return null
    try {
        return JSONArray(clean)
    } catch (_: Exception) {
    }
    val arrStart = clean.indexOf('[')
    val arrEnd = clean.lastIndexOf(']')
    if (arrStart >= 0 && arrEnd > arrStart) {
        val slice = clean.substring(arrStart, arrEnd + 1)
        try {
            return JSONArray(slice)
        } catch (_: Exception) {
        }
    }
    // Recover complete JSON objects even if a long manifest array was truncated mid-stream
    if (arrStart >= 0) {
        val recovered = JSONArray()
        var depth = 0
        var inString = false
        var escaped = false
        var objStart = -1
        for (idx in arrStart until clean.length) {
            val ch = clean[idx]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (inString) continue
            if (ch == '{') {
                if (depth == 0) objStart = idx
                depth++
            } else if (ch == '}' && depth > 0) {
                depth--
                if (depth == 0 && objStart >= 0) {
                    val objSlice = clean.substring(objStart, idx + 1)
                    runCatching { JSONObject(objSlice) }.getOrNull()?.let { recovered.put(it) }
                    objStart = -1
                }
            }
        }
        if (recovered.length() > 0) return recovered
    }
    try {
        return JSONArray().put(JSONObject(clean))
    } catch (_: Exception) {
    }
    val objStart = clean.indexOf('{')
    val objEnd = clean.lastIndexOf('}')
    if (objStart >= 0 && objEnd > objStart) {
        val slice = clean.substring(objStart, objEnd + 1)
        try {
            return JSONArray().put(JSONObject(slice))
        } catch (_: Exception) {
        }
    }
    return null
}

private fun enrichVisionItemsWithLocalReport(
    visionItems: List<Map<String, String>>,
    localReport: OcrParsingDebugReport?
): List<Map<String, String>> {
    if (localReport == null) return visionItems
    val localByAwb = localReport.parsedEntries.associateBy { AwbValidator.cleanAwb(it.awb) }
    val seenAwbs = mutableSetOf<String>()
    val merged = visionItems.map { item ->
        val awb = AwbValidator.cleanAwb(item["awb"])
        seenAwbs.add(awb)
        val local = localByAwb[awb] ?: return@map item
        val enriched = item.toMutableMap()
        if (enriched["colli"].isNullOrBlank() && local.colli > 0) {
            enriched["colli"] = local.colli.toString()
            enriched["colliSource"] = local.colliSource.ifBlank { "OCR" }
        }
        if (enriched["weight"].isNullOrBlank() && local.weight > 0.0) {
            enriched["weight"] = local.weight.toString()
            enriched["weightSource"] = local.weightSource.ifBlank { "OCR" }
        }
        if ((enriched["sector"].isNullOrBlank() || enriched["sector"] == "BRAK") &&
            local.dest.isNotBlank() && local.dest != "BRAK"
        ) {
            enriched["sector"] = local.dest
        }
        enriched
    }.toMutableList()

    // Append validated local BARCODE or structured manifest entries missed by Vision
    localReport.parsedEntries.forEach { entry ->
        val cleanAwb = AwbValidator.cleanAwb(entry.awb)
        val validation = AwbValidator.validateAwbCarrier(cleanAwb)
        val isHighConfidenceLocal = entry.awbSource.contains("BARCODE", ignoreCase = true) ||
            (entry.awbSource == "STRUCTURED" && (entry.colli > 0 || entry.weight > 0.0))
        if (isHighConfidenceLocal && validation.valid && cleanAwb !in seenAwbs) {
            seenAwbs.add(cleanAwb)
            val scoreInt = (entry.confidence * 100.0).toInt().coerceIn(0, 100)
            merged.add(
                mapOf(
                    "awb" to cleanAwb,
                    "colli" to if (entry.colli > 0) entry.colli.toString() else "",
                    "weight" to if (entry.weight > 0.0) entry.weight.toString() else "",
                    "sector" to entry.dest.ifBlank { "BRAK" },
                    "status" to if (entry.confidence >= 0.50) "OCZEKIWANIE" else "WYMAGA POTWIERDZENIA",
                    "carrier" to (validation.carrier ?: "UNKNOWN"),
                    "confidence" to String.format(Locale.US, "%.2f", entry.confidence),
                    "score" to scoreInt.toString(),
                    "awbSource" to entry.awbSource.ifBlank { "OCR" },
                    "colliSource" to entry.colliSource.ifBlank { "NONE" },
                    "weightSource" to entry.weightSource.ifBlank { "NONE" },
                    "rejectionReason" to ""
                )
            )
        }
    }
    return merged
}

private fun readFlexibleDoubleFromJson(obj: JSONObject, key: String): Double? {
    if (!obj.has(key) || obj.isNull(key)) return null
    val d = obj.optDouble(key, Double.NaN)
    if (!d.isNaN()) return d
    return obj.optString(key, "").trim().replace(',', '.').toDoubleOrNull()
}

private fun parseConfidenceFromJson(obj: JSONObject): Pair<Double, Boolean> {
    val rawLabel = obj.optString("confidence", "").trim().lowercase(Locale.ROOT)
    if (rawLabel == "high") return 0.92 to false
    if (rawLabel == "low") return 0.40 to true

    val numeric = readFlexibleDoubleFromJson(obj, "trackingConfidence")
        ?: readFlexibleDoubleFromJson(obj, "confidence")
        ?: 0.72
    val clamped = numeric.coerceIn(0.0, 1.0)
    return clamped to (clamped < 0.50)
}

@VisibleForTesting
internal fun parseVisionJsonItems(
    rawText: String,
    localCandidates: List<TrackingCandidate> = emptyList(),
    localReport: OcrParsingDebugReport? = null
): List<Map<String, String>> {
    val array = extractJsonArrayFromText(rawText) ?: return emptyList()

    val results = mutableListOf<Map<String, String>>()
    for (i in 0 until array.length()) {
        val obj = array.optJSONObject(i) ?: continue
        val rawAwb = obj.optString("awb", obj.optString("trackingNumber", "")).trim()
        val cleanAwb = AwbValidator.cleanAwb(rawAwb)
        if (cleanAwb.isBlank()) continue

        val validation = AwbValidator.validateAwbCarrier(cleanAwb)
        val rawCarrier = obj.optString("carrier", "").trim().uppercase(Locale.getDefault())
        val carrier = when {
            rawCarrier == "DHL" || rawCarrier == "FEDEX" -> rawCarrier
            !validation.carrier.isNullOrBlank() -> validation.carrier
            cleanAwb.length == 10 -> "DHL"
            else -> "UNKNOWN"
        }

        val (parsedConf, explicitLow) = parseConfidenceFromJson(obj)
        var effConf = parsedConf
        val matchingLocal = localCandidates.find { it.trackingNumber == cleanAwb }
        if (matchingLocal != null && !explicitLow) {
            effConf = maxOf(effConf, matchingLocal.confidence)
        }
        if (!validation.valid) effConf = minOf(effConf, 0.45)

        val colliStr = if (obj.has("colli") && !obj.isNull("colli")) {
            val rawColli = obj.optInt("colli", Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }
                ?: obj.optString("colli", "").trim().toIntOrNull()
            rawColli?.let { maxOf(1, it).toString() }.orEmpty()
        } else ""
        val weightStr = run {
            val w = readFlexibleDoubleFromJson(obj, "weightKg")
                ?: readFlexibleDoubleFromJson(obj, "weight")
            w?.takeIf { !it.isNaN() && it > 0.0 }?.toString().orEmpty()
        }
        val sectorRaw = if (obj.has("sector") && !obj.isNull("sector")) obj.optString("sector", "BRAK") else "BRAK"
        val sector = AwbValidator.normalizeSectorName(sectorRaw).ifBlank { "BRAK" }
        val notes = obj.optString("notes", obj.optString("evidence", "")).trim()
        val scoreInt = (effConf * 100.0).toInt().coerceIn(0, 100)

        val candidate = TrackingCandidate(
            carrier = carrier,
            trackingNumber = cleanAwb,
            confidence = effConf,
            score = scoreInt,
            source = "VISION",
            context = notes.ifBlank { null },
            isValid = validation.valid && !explicitLow && effConf >= 0.50
        )
        val validCandidate = AwbValidator.validateTrackingCandidate(candidate)
        val statusVal = if (!explicitLow && validCandidate && validation.valid && effConf >= 0.50) {
            "OCZEKIWANIE"
        } else {
            "WYMAGA POTWIERDZENIA"
        }
        val rejection = if (statusVal == "OCZEKIWANIE") {
            ""
        } else {
            notes.ifBlank { "Wymaga weryfikacji operatora (niska pewność odczytu)" }
        }

        val awbSource = if (matchingLocal != null) {
            if (matchingLocal.source == "BARCODE") "BARCODE+GEMINI" else "OCR+GEMINI"
        } else "GEMINI"
        val colliSource = if (colliStr.isNotBlank()) "GEMINI" else "NONE"
        val weightSource = if (weightStr.isNotBlank()) "GEMINI" else "NONE"

        Log.d(
            "AwbDataFlow",
            "Gemini Pipeline -> AWB: $cleanAwb (src: $awbSource), CARRIER: $carrier, COLLI: $colliStr, WEIGHT: $weightStr, STATUS: $statusVal"
        )

        results.add(
            mapOf(
                "awb" to cleanAwb,
                "colli" to colliStr,
                "weight" to weightStr,
                "sector" to sector,
                "status" to statusVal,
                "carrier" to carrier,
                "confidence" to if (explicitLow) "low" else String.format(Locale.US, "%.2f", effConf),
                "score" to scoreInt.toString(),
                "awbSource" to awbSource,
                "colliSource" to colliSource,
                "weightSource" to weightSource,
                "rejectionReason" to rejection,
                "notes" to if (statusVal == "WYMAGA POTWIERDZENIA") rejection else ""
            )
        )
    }
    return enrichVisionItemsWithLocalReport(results, localReport)
}

suspend fun deepAnalyzeWithHighThinking(prompt: String): String = withContext(Dispatchers.IO) {
    try {
        val call = runWithFallbackDetailed(
            primary = FirebaseGeminiModels.primaryModel,
            fallback = FirebaseGeminiModels.fallbackModel
        ) { model ->
            model.generateStreamedText(prompt)
        }
        call.value.takeIf { it.isNotBlank() } ?: "Model zwrócił pustą odpowiedź."
    } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "deepAnalyzeWithHighThinking timed out", e)
        formatPolishAiErrorMessage(AiFailureCategory.TRANSIENT_503_TIMEOUT, e.message)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "deepAnalyzeWithHighThinking failed", e)
        formatPolishAiErrorMessage(classifyAiFailure(e), e.localizedMessage ?: e.message)
    }
}

suspend fun fastClassifyText(prompt: String): String = withContext(Dispatchers.IO) {
    try {
        withTimeout(FALLBACK_TIMEOUT_MS) {
            FirebaseGeminiModels.fallbackModel.generateStreamedText(prompt)
        }
    } catch (e: TimeoutCancellationException) {
        Log.w(TAG, "fastClassifyText timed out", e)
        ""
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "fastClassifyText failed", e)
        ""
    }
}

suspend fun queryWithSearchGrounding(prompt: String): String = withContext(Dispatchers.IO) {
    try {
        val call = runWithFallbackDetailed(
            primary = FirebaseGeminiModels.primaryModel,
            fallback = FirebaseGeminiModels.fallbackModel
        ) { model ->
            model.generateStreamedText(prompt)
        }
        call.value
    } catch (e: TimeoutCancellationException) {
        Log.w(TAG, "queryWithSearchGrounding timed out", e)
        ""
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "queryWithSearchGrounding failed", e)
        ""
    }
}

internal fun Bitmap.toBase64(quality: Int = OCR_JPEG_QUALITY): String {
    val stream = ByteArrayOutputStream()
    this.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 100), stream)
    return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
}
