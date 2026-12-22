package com.example.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

class TextToSpeechHelper(private val context: Context) : TextToSpeech.OnInitListener {

    companion object {
        const val SAMPLE_RATE = 44100
        private val TANH_NORM = tanh(1.15)
        private const val MAX_PENDING_SPEECHES = 4
    }

    private var tts: TextToSpeech? = null
    private var isReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var toneGenerator: ToneGenerator? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pendingLock = Any()
    private val pendingSpeeches = ArrayDeque<Pair<String, String>>()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioTrackLock = Any()
    private var activeAudioTrack: AudioTrack? = null
    private var activeToneReleaseJob: Job? = null
    private var activeOnlineTtsJob: Job? = null
    private var cachedTapTrack: AudioTrack? = null
    @Volatile
    private var lastTapAtMs: Long = 0L
    private val speechDelayLock = Any()
    private var pendingSpeechRunnable: Runnable? = null
    @Volatile
    private var lastSignalToneEndAtMs: Long = 0L

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val successPcmBuffer by lazy { generateSuccessPcm() }
    private val stepPcmBuffer by lazy { generateStepPcm() }
    private val duplicatePcmBuffer by lazy { generateDuplicatePcm() }
    private val errorPcmBuffer by lazy { generateErrorPcm() }
    private val completePcmBuffer by lazy { generateCompletePcm() }
    private val syncPcmBuffer by lazy { generateSyncPcm() }
    private val tapPcmBuffer by lazy { generateTapPcm() }

    init {
        initTtsEngine()
        ioScope.launch {
            runCatching {
                val gen = ToneGenerator(AudioManager.STREAM_MUSIC, 100)
                if (isActive) {
                    toneGenerator = gen
                } else {
                    gen.release()
                }
            }.onFailure {
                Log.w("AudioEngine", "ToneGenerator unavailable in environment: ${it.message}")
            }
        }
    }

    private fun initTtsEngine() {
        runCatching {
            tts = TextToSpeech(context.applicationContext, this)
        }.onFailure {
            Log.e("AudioEngine", "TextToSpeech instantiation failed: ${it.message}")
            isReady = false
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            var langResult = engine.setLanguage(Locale.forLanguageTag("pl-PL"))
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                langResult = engine.setLanguage(Locale.forLanguageTag("pl"))
            }
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.w("AudioEngine", "Polish TTS language not fully supported: code=$langResult")
            }
            isReady = true
            val queued = synchronized(pendingLock) {
                val list = pendingSpeeches.toList()
                pendingSpeeches.clear()
                list
            }
            queued.forEachIndexed { index, (msg, mode) ->
                val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                speakLocal(msg, mode, queueMode)
            }
        } else {
            Log.w("AudioEngine", "TextToSpeech init returned status=$status")
            isReady = false
        }
    }

    fun isEngineReady(): Boolean = isReady && tts != null

    fun isPcmAudioAvailable(): Boolean = toneGenerator != null || !isReady

    internal fun shouldPreferOnlineTts(ttsMode: String, openAiKey: String): Boolean {
        return ttsMode.equals("ONLINE", ignoreCase = true) && cleanApiKey(openAiKey).isNotBlank()
    }

    internal fun pendingQueueCountForTest(): Int = synchronized(pendingLock) { pendingSpeeches.size }

    private fun cleanApiKey(raw: String): String {
        var k = raw.trim().removeSurrounding("\"").removeSurrounding("'")
        if (k.startsWith("Bearer ", ignoreCase = true)) {
            k = k.substring(7).trim()
        }
        return k
    }

    internal fun normalizeSpeechForTest(text: String, voiceMode: String = "short"): String =
        normalizeTextForSpeech(text, voiceMode)

    private fun enqueuePendingSpeech(text: String, voiceMode: String) {
        synchronized(pendingLock) {
            while (pendingSpeeches.size >= MAX_PENDING_SPEECHES) {
                pendingSpeeches.removeFirst()
            }
            pendingSpeeches.addLast(text to voiceMode)
        }
    }

    private fun normalizeTextForSpeech(text: String, voiceMode: String): String {
        val raw = text.trim()
        val isLong = voiceMode.equals("long", ignoreCase = true)
        val upper = raw.uppercase(Locale.getDefault())

        return when (upper) {
            "WYDANE WC", "WC" -> if (isLong) "Sektor Wu Ce, przesyłka skierowana do wywozu" else "Sektor Wu Ce"
            "WYDANE B10", "B10" -> if (isLong) "Sektor Be dziesięć, przesyłka skierowana do wywozu" else "Sektor Be dziesięć"
            "WYDANE B25", "B25" -> if (isLong) "Sektor Be dwadzieścia pięć, przesyłka skierowana do wywozu" else "Sektor Be dwadzieścia pięć"
            "WYDANE PATON", "PATON" -> if (isLong) "Sektor Paton, przesyłka skierowana do wywozu" else "Sektor Paton"
            "ZOSTAJE", "PRZYJĘTO ZOSTAJE" -> if (isLong) "Przyjęto przesyłkę na stan magazynowy, status zostaje" else "Przyjęto: Zostaje"
            "OCZEKIWANIE" -> if (isLong) "Przesyłka zarejestrowana na stanie wirtualnym w oczekiwaniu na przyjęcie" else "Oczekiwanie"
            "PACZKA JUŻ NA STANIE", "JUŻ NA STANIE" -> if (isLong) "Przesyłka znajduje się już na stanie fizycznym magazynu" else "Paczka na stanie"
            "BŁĄD FORMATU AWB" -> if (isLong) "Błąd formatu listu przewozowego. Wymagany numer DHL lub FedEx" else "Błąd formatu AWB"
            "BRAK PACZKI W BAZIE" -> if (isLong) "Ostrzeżenie! Brak przesyłki w bazie danych magazynu" else "Brak paczki w bazie"
            "BRAK WYZNACZONEGO SEKTORA", "BRAK WYZNACZONEGO SEKTOA", "BRAK WYWOZU" ->
                if (isLong) "Przesyłka na stanie magazynowym. Brak wyznaczonego sektora wywozu" else "Brak sektora wywozu"
            "WYMAGANE PRZYJĘCIE" ->
                if (isLong) "Przesyłka w stanie wirtualnym. Wymagane przeskanowanie w trybie przyjęcia" else "Wymagane przyjęcie"
            "ZAŁADOWANO KOMPLET" -> "Komplet załadowany"
            "BŁĘDNY ZAŁADUNEK", "ZŁY KONTENER" -> "Uwaga! Błędny załadunek"
            "JEDNOSTKA ZABLOKOWANA" ->
                if (isLong) "Uwaga! Jednostka zablokowana w kwarantannie" else "Jednostka zablokowana"
            "ZABLOKOWANO JEDNOSTKĘ" -> "Zablokowano jednostkę"
            "ODBLOKOWANO JEDNOSTKĘ" -> "Odblokowano"
            "NIEZNANY KOD" ->
                if (isLong) "Nieznany kod E-Bramy" else "Nieznany kod"
            "ZAMKNIĘTO WYDANIE" -> "Zamknięto wydanie"
            "RAPORT 100 PROCENT" -> "Raport sto procent"
            "SYNCHRONIZACJA CHMURY" -> "Synchronizacja gotowa"
            "COFNIĘTO OSTATNI SKAN", "COFNIĘTO SKAN" ->
                if (isLong) "Cofnięto operację ostatniego skanowania" else "Cofnięto skan"
            "DOSTĘP ZABLOKOWANY" ->
                if (isLong) "Dostęp zablokowany. Wymagane uprawnienia administratora systemowego" else "Brak uprawnień administratora"
            "DUPLIKAT. KOD JUŻ ZAŁADOWANY.", "DUPLIKAT. KOD JUŻ ZAŁADOWANY" ->
                "Duplikat, kod już załadowany"
            "KOD NIEPRZYPISANY DO TEGO ZAŁADUNKU. POZOSTAJE W STREFIE.", "KOD NIEPRZYPISANY" ->
                "Kod nieprzypisany, pozostaje w strefie"
            "RAMPA R-1", "RAMPA R1" -> "Rampa er jeden"
            "RAMPA R-2", "RAMPA R2" -> "Rampa er dwa"
            "RAMPA R-3", "RAMPA R3" -> "Rampa er trzy"
            "RAMPA R-4", "RAMPA R4" -> "Rampa er cztery"
            "RAMPA R-5", "RAMPA R5" -> "Rampa er pięć"
            else -> {
                if (upper.startsWith("ZAIMPORTOWANO")) {
                    raw.replace("przesyłek", "przesyłek", ignoreCase = true)
                        .replace("przebywa", "przebywa", ignoreCase = true)
                } else if (upper.startsWith("ROZPOZNANO") && upper.contains("ZDJĘCIU")) {
                    raw.replace("na zdjęciu", "", ignoreCase = true)
                } else {
                    normalizeGenericSpeechText(raw)
                }
            }
        }
    }

    private fun normalizeGenericSpeechText(raw: String): String {
        var result = raw
            .replace("E-BRAMA", "e brama", ignoreCase = true)
            .replace("KK-NST", "ka ka en es te", ignoreCase = true)
        result = Regex("\\bT1\\b", RegexOption.IGNORE_CASE).replace(result, "te jeden")
        result = Regex("\\bMRN\\b", RegexOption.IGNORE_CASE).replace(result, "em er en")
        result = Regex("\\bTTS\\b", RegexOption.IGNORE_CASE).replace(result, "lektor te te es")
        result = Regex("\\bLIVE\\b", RegexOption.IGNORE_CASE).replace(result, "na żywo")
        result = Regex("\\bR-(\\d+)\\b", RegexOption.IGNORE_CASE).replace(result) { matchResult ->
            val num = matchResult.groupValues[1]
            val spokenNum = when (num) {
                "1" -> "jeden"
                "2" -> "dwa"
                "3" -> "trzy"
                "4" -> "cztery"
                "5" -> "pięć"
                "6" -> "sześć"
                "7" -> "siedem"
                "8" -> "osiem"
                else -> num
            }
            "er $spokenNum"
        }
        return result
            .replace("B25", "be dwadzieścia pięć", ignoreCase = true)
            .replace("B10", "be dziesięć", ignoreCase = true)
            .replace("WC", "wu ce", ignoreCase = true)
            .replace("ZOSTAJE", "zostaje", ignoreCase = true)
            .replace("PATON", "paton", ignoreCase = true)
            .replace("AWB", "ał bi", ignoreCase = true)
            .replace("DHL", "de ha el", ignoreCase = true)
            .replace("FEDEX", "fed eks", ignoreCase = true)
            .replace("DTA", "de te a", ignoreCase = true)
            .replace("TIR", "tir", ignoreCase = true)
            .replace("CFS", "ce ef es", ignoreCase = true)
            .replace("ADR", "a de er", ignoreCase = true)
            .replace(" kg", " kilogramów", ignoreCase = true)
    }

    fun speak(
        text: String,
        voiceMode: String = "short",
        ttsMode: String = "AUTO",
        openAiKey: String = "",
        openAiModel: String = "tts-1",
        openAiVoice: String = "nova"
    ) {
        if (text.isBlank()) return
        activeOnlineTtsJob?.cancel()
        activeOnlineTtsJob = null
        val normalized = normalizeTextForSpeech(text, voiceMode)
        if (shouldPreferOnlineTts(ttsMode, openAiKey)) {
            val cleanKey = cleanApiKey(openAiKey)
            activeOnlineTtsJob = ioScope.launch {
                val ok = speakWithOpenAi(normalized, cleanKey, openAiModel, openAiVoice)
                if (!ok) {
                    mainHandler.post { speakLocal(normalized, voiceMode, TextToSpeech.QUEUE_FLUSH) }
                }
            }
        } else {
            speakLocal(normalized, voiceMode, TextToSpeech.QUEUE_FLUSH)
        }
    }

    private fun cancelPendingDelayedSpeech() {
        synchronized(speechDelayLock) {
            pendingSpeechRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingSpeechRunnable = null
        }
    }

    private fun speakNow(
        engine: TextToSpeech,
        normalizedText: String,
        voiceMode: String,
        queueMode: Int
    ) {
        runCatching {
            val rate = if (voiceMode.equals("long", ignoreCase = true)) 1.0f else 1.12f
            engine.setSpeechRate(rate)
            engine.speak(normalizedText, queueMode, null, "kk_tts_${System.currentTimeMillis()}")
        }.onFailure {
            Log.w("AudioEngine", "TTS speak failed: ${it.message}")
        }
    }

    private fun speakLocal(
        normalizedText: String,
        voiceMode: String,
        queueMode: Int = TextToSpeech.QUEUE_FLUSH
    ) {
        val engine = tts
        if (!isReady || engine == null) {
            enqueuePendingSpeech(normalizedText, voiceMode)
            return
        }
        if (queueMode == TextToSpeech.QUEUE_FLUSH) {
            val remainingToneMs = (lastSignalToneEndAtMs - SystemClock.uptimeMillis()).coerceIn(0L, 140L)
            if (remainingToneMs > 25L) {
                cancelPendingDelayedSpeech()
                val task = Runnable {
                    val currentEngine = tts
                    if (isReady && currentEngine != null) {
                        speakNow(currentEngine, normalizedText, voiceMode, queueMode)
                    }
                }
                synchronized(speechDelayLock) {
                    pendingSpeechRunnable = task
                }
                mainHandler.postDelayed(task, remainingToneMs)
                return
            }
            cancelPendingDelayedSpeech()
        }
        speakNow(engine, normalizedText, voiceMode, queueMode)
    }

    private suspend fun speakWithOpenAi(
        text: String,
        apiKey: String,
        model: String,
        voice: String
    ): Boolean {
        return try {
            val json = JSONObject().apply {
                put("model", model.ifBlank { "tts-1" })
                put("input", text)
                put("voice", voice.ifBlank { "nova" })
                put("response_format", "mp3")
            }
            val req = Request.Builder()
                .url("https://api.openai.com/v1/audio/speech")
                .header("Authorization", "Bearer $apiKey")
                .header("Content-Type", "application/json")
                .post(json.toString().toRequestBody("application/json".toMediaType()))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return false
                val bytes = resp.body?.bytes() ?: return false
                if (bytes.isEmpty()) return false
                val tempMp3 = File(context.cacheDir, "tts_openai_tmp.mp3")
                FileOutputStream(tempMp3).use { it.write(bytes) }
                mainHandler.post { playAudioFile(tempMp3) }
                true
            }
        } catch (e: Exception) {
            Log.w("AudioEngine", "OpenAI TTS error: ${e.message}")
            false
        }
    }

    private fun playAudioFile(file: File) {
        runCatching {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setOnCompletionListener { player ->
                    runCatching { player.release() }
                    if (mediaPlayer === player) {
                        mediaPlayer = null
                    }
                }
                setOnErrorListener { player, _, _ ->
                    runCatching { player.release() }
                    if (mediaPlayer === player) {
                        mediaPlayer = null
                    }
                    true
                }
                setDataSource(file.absolutePath)
                prepare()
                start()
            }
        }.onFailure {
            Log.w("AudioEngine", "MediaPlayer failed: ${it.message}")
        }
    }

    private fun softMaster(rawSample: Double, edgeFade: Double, gain: Double): Short {
        val shaped = tanh(1.15 * rawSample) / TANH_NORM
        val scaled = (shaped * edgeFade).coerceIn(-1.0, 1.0) * 32767.0 * gain
        return scaled.toInt().toShort()
    }

    private fun raisedCosineEdgeFade(
        index: Int,
        totalSamples: Int,
        fadeInSamples: Int,
        fadeOutSamples: Int
    ): Double {
        return when {
            index < fadeInSamples && fadeInSamples > 0 -> {
                0.5 * (1.0 - cos(PI * index / fadeInSamples.toDouble()))
            }
            index > totalSamples - fadeOutSamples && fadeOutSamples > 0 -> {
                val rem = (totalSamples - index).coerceAtLeast(0)
                0.5 * (1.0 - cos(PI * rem / fadeOutSamples.toDouble()))
            }
            else -> 1.0
        }
    }

    // 1. SUCCESS: Crisp dual harmonic bell chime (175ms)
    private fun generateSuccessPcm(): ShortArray {
        val totalDurationMs = 175
        val totalSamples = (SAMPLE_RATE * totalDurationMs) / 1000
        val buffer = ShortArray(totalSamples)
        val note2Start = 1587
        val note2Mid = 3175
        val fadeIn = 132
        val fadeOut = 529

        for (i in 0 until totalSamples) {
            val t = i / SAMPLE_RATE.toDouble()
            val sample = if (i < note2Start) {
                val env = minOf(1.0, i / 176.4) * exp(-t * 13.0)
                val freq = 1046.50
                (0.72 * sin(2.0 * PI * freq * t) + 0.20 * sin(2.0 * PI * freq * 2.0 * t)) * env * 0.65
            } else {
                val localI = i - note2Start
                val localT = localI / SAMPLE_RATE.toDouble()
                val env = minOf(1.0, localI / 176.4) * exp(-localT * 18.0)
                val freq = if (i < note2Mid) 1480.0 else 1975.5
                val fundamental = 0.72 * sin(2.0 * PI * freq * localT)
                val overtone = 0.20 * sin(2.0 * PI * freq * 2.0 * localT)
                val sparkle = 0.12 * sin(18598.0 * localT)
                (fundamental + overtone + sparkle) * env * 0.90
            }
            val fade = raisedCosineEdgeFade(i, totalSamples, fadeIn, fadeOut)
            buffer[i] = softMaster(sample, fade, 0.68)
        }
        return buffer
    }

    // 2. DUPLICATE: Warm double low alert tone (190ms)
    private fun generateDuplicatePcm(): ShortArray {
        val totalDurationMs = 190
        val totalSamples = (SAMPLE_RATE * totalDurationMs) / 1000
        val buffer = ShortArray(totalSamples)
        val p1End = 2469
        val p2Start = 4321
        val fadeIn = 132
        val fadeOut = 352

        for (i in 0 until totalSamples) {
            val raw = when {
                i < p1End -> {
                    val localT = i / SAMPLE_RATE.toDouble()
                    val env = minOf(1.0, i / 176.4) * exp(-localT * 18.0)
                    (0.82 * sin(2.0 * PI * 1318.5 * localT) + 0.18 * sin(2.0 * PI * 1318.5 * 2.0 * localT)) * env * 0.42
                }
                i >= p2Start -> {
                    val localI = i - p2Start
                    val localT = localI / SAMPLE_RATE.toDouble()
                    val env = minOf(1.0, localI / 176.4) * exp(-localT * 16.0)
                    (0.80 * sin(2.0 * PI * 987.77 * localT) + 0.22 * sin(2.0 * PI * 987.77 * 2.0 * localT)) * env * 0.85
                }
                else -> 0.0
            }
            val fade = raisedCosineEdgeFade(i, totalSamples, fadeIn, fadeOut)
            buffer[i] = softMaster(raw, fade, 0.90)
        }
        return buffer
    }

    // 3. ERROR: Descending resonant alarm chime (240ms)
    private fun generateErrorPcm(): ShortArray {
        val totalDurationMs = 240
        val totalSamples = (SAMPLE_RATE * totalDurationMs) / 1000
        val buffer = ShortArray(totalSamples)
        val switchIdx = 3616
        val fadeIn = 132
        val fadeOut = 441

        for (i in 0 until totalSamples) {
            val raw = if (i < switchIdx) {
                val localT = i / SAMPLE_RATE.toDouble()
                val env = minOf(1.0, i / 220.5) * exp(-localT * 14.0)
                (0.54 * sin(1845.12 * localT) +
                    0.44 * sin(1304.7 * localT) +
                    0.18 * sin(3690.3 * localT)) * env * 0.30
            } else {
                val localI = i - switchIdx
                val localT = localI / SAMPLE_RATE.toDouble()
                val progress = localI.toDouble() / (totalSamples - switchIdx).coerceAtLeast(1)
                val freq = 370.0 - 137.0 * progress
                val env = minOf(1.0, localI / 220.5) * exp(-localT * 9.5)
                (0.60 * sin(2.0 * PI * freq * localT) +
                    0.30 * sin(2.0 * PI * freq * 2.0 * localT) +
                    0.10 * sin(2.0 * PI * freq * 3.0 * localT)) * env
            }
            val fade = raisedCosineEdgeFade(i, totalSamples, fadeIn, fadeOut)
            buffer[i] = softMaster(raw, fade, 0.90)
        }
        return buffer
    }

    // 3b. STEP: Compact ascending dual pip for partial multi-colli scans (105ms)
    private fun generateStepPcm(): ShortArray {
        val totalDurationMs = 105
        val totalSamples = (SAMPLE_RATE * totalDurationMs) / 1000
        val buffer = ShortArray(totalSamples)
        val switchIdx = 1764
        val fadeIn = 110
        val fadeOut = 420

        for (i in 0 until totalSamples) {
            val raw = if (i < switchIdx) {
                val localT = i / SAMPLE_RATE.toDouble()
                val env = minOf(1.0, i / 132.0) * exp(-localT * 20.0)
                (0.82 * sin(2.0 * PI * 880.0 * localT) + 0.18 * sin(2.0 * PI * 1760.0 * localT)) * env * 0.58
            } else {
                val localI = i - switchIdx
                val localT = localI / SAMPLE_RATE.toDouble()
                val env = minOf(1.0, localI / 132.0) * exp(-localT * 17.0)
                (0.80 * sin(2.0 * PI * 1318.5 * localT) + 0.20 * sin(2.0 * PI * 2637.0 * localT)) * env * 0.85
            }
            val fade = raisedCosineEdgeFade(i, totalSamples, fadeIn, fadeOut)
            buffer[i] = softMaster(raw, fade, 0.72)
        }
        return buffer
    }

    // 4. COMPLETE: 4-note ascending harmonic arpeggio (280ms)
    private fun generateCompletePcm(): ShortArray {
        val totalDurationMs = 280
        val totalSamples = (SAMPLE_RATE * totalDurationMs) / 1000
        val buffer = ShortArray(totalSamples)
        val notes = doubleArrayOf(587.33, 739.99, 880.0, 1174.66)
        val step = 2293
        val fadeIn = 132
        val fadeOut = 705

        for (i in 0 until totalSamples) {
            var acc = 0.0
            for (nIdx in notes.indices) {
                if (i >= nIdx * step) {
                    val localI = i - nIdx * step
                    val localT = localI / SAMPLE_RATE.toDouble()
                    val decay = if (nIdx == notes.lastIndex) 9.5 else 15.0
                    val env = minOf(1.0, localI / 176.4) * exp(-localT * decay)
                    val freq = notes[nIdx]
                    val tone = 0.78 * sin(2.0 * PI * freq * localT) +
                        0.22 * sin(2.0 * PI * freq * 2.0 * localT)
                    val amp = if (nIdx == notes.lastIndex) 0.92 else 0.62
                    acc += tone * env * amp
                }
            }
            val fade = raisedCosineEdgeFade(i, totalSamples, fadeIn, fadeOut)
            buffer[i] = softMaster(acc * 0.62, fade, 0.90)
        }
        return buffer
    }

    // 5. SYNC: Bright dual ascending telemetry chime (140ms)
    private fun generateSyncPcm(): ShortArray {
        val totalDurationMs = 140
        val totalSamples = (SAMPLE_RATE * totalDurationMs) / 1000
        val buffer = ShortArray(totalSamples)
        val switchIdx = 2116
        val fadeIn = 132
        val fadeOut = 441

        for (i in 0 until totalSamples) {
            val t = i / SAMPLE_RATE.toDouble()
            val raw = if (i < switchIdx) {
                val env = minOf(1.0, i / 176.4) * exp(-t * 18.0)
                (0.85 * sin(7380.61 * t) + 0.15 * sin(14761.2 * t)) * env * 0.70
            } else {
                val localI = i - switchIdx
                val localT = localI / SAMPLE_RATE.toDouble()
                val env = minOf(1.0, localI / 176.4) * exp(-localT * 14.0)
                (0.84 * sin(11058.4 * localT) + 0.16 * sin(22116.8 * localT)) * env
            }
            val fade = raisedCosineEdgeFade(i, totalSamples, fadeIn, fadeOut)
            buffer[i] = softMaster(raw, fade, 0.82)
        }
        return buffer
    }

    // 6. TAP: Subtle crisp tactile click (32ms)
    private fun generateTapPcm(): ShortArray {
        val totalDurationMs = 32
        val totalSamples = (SAMPLE_RATE * totalDurationMs) / 1000
        val buffer = ShortArray(totalSamples)
        val fadeIn = 88
        val fadeOut = 352

        for (i in 0 until totalSamples) {
            val progress = i / totalSamples.toDouble()
            val localT = i / SAMPLE_RATE.toDouble()
            val freq = 1880.0 + 620.0 * progress
            val env = exp(-localT * 68.0)
            val sample = sin(2.0 * PI * freq * localT) * env
            val fade = raisedCosineEdgeFade(i, totalSamples, fadeIn, fadeOut)
            buffer[i] = softMaster(sample, fade, 0.42)
        }
        return buffer
    }

    internal fun synthesizedWaveformsForTest(): Map<String, ShortArray> = mapOf(
        "SUCCESS" to successPcmBuffer,
        "DUPLICATE" to duplicatePcmBuffer,
        "ERROR" to errorPcmBuffer,
        "COMPLETE" to completePcmBuffer,
        "SYNC" to syncPcmBuffer,
        "TAP" to tapPcmBuffer
    )

    internal fun stepWaveformForTest(): ShortArray = stepPcmBuffer

    fun playBeepSuccess() {
        playPcmTone(successPcmBuffer) {
            runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_ACK, 150) }
        }
    }

    fun playBeepStep() {
        playPcmTone(stepPcmBuffer) {
            runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 95) }
        }
    }

    fun playBeepDuplicate() {
        playPcmTone(duplicatePcmBuffer) {
            runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 180) }
        }
    }

    fun playBeepError() {
        playPcmTone(errorPcmBuffer) {
            runCatching { toneGenerator?.startTone(ToneGenerator.TONE_SUP_ERROR, 240) }
        }
    }

    fun playBeepComplete() {
        playPcmTone(completePcmBuffer) {
            runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 220) }
        }
    }

    fun playBeepSync() {
        playPcmTone(syncPcmBuffer) {
            runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_PROMPT, 120) }
        }
    }

    fun playBeepTap() {
        val now = SystemClock.uptimeMillis()
        if ((now - lastTapAtMs) in 0L until 45L) return
        lastTapAtMs = now
        val samples = tapPcmBuffer
        ioScope.launch {
            try {
                synchronized(audioTrackLock) {
                    val existing = cachedTapTrack
                    val track = if (existing != null && existing.state == AudioTrack.STATE_INITIALIZED) {
                        if (existing.playState == AudioTrack.PLAYSTATE_PLAYING) {
                            existing.pause()
                            existing.flush()
                        } else {
                            existing.stop()
                        }
                        existing.setPlaybackHeadPosition(0)
                        existing
                    } else {
                        runCatching { existing?.release() }
                        val created = AudioTrack.Builder()
                            .setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                    .build()
                            )
                            .setAudioFormat(
                                AudioFormat.Builder()
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setSampleRate(SAMPLE_RATE)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                    .build()
                            )
                            .setTransferMode(AudioTrack.MODE_STATIC)
                            .setBufferSizeInBytes(samples.size * 2)
                            .build()
                        created.write(samples, 0, samples.size)
                        cachedTapTrack = created
                        created
                    }
                    track.play()
                }
            } catch (_: Throwable) {
                runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 25) }
            }
        }
    }

    private fun releaseActiveAudioTrackLocked() {
        activeToneReleaseJob?.cancel()
        activeToneReleaseJob = null
        activeAudioTrack?.let { track ->
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
                track.release()
            }
        }
        activeAudioTrack = null
    }

    private fun releaseCachedTapTrackLocked() {
        cachedTapTrack?.let { track ->
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
                track.release()
            }
        }
        cachedTapTrack = null
    }

    private fun playPcmTone(
        samples: ShortArray,
        interruptCurrent: Boolean = true,
        fallbackTone: () -> Unit = {}
    ) {
        val toneDurationMs = (samples.size * 1000L) / SAMPLE_RATE
        if (interruptCurrent) {
            lastSignalToneEndAtMs = SystemClock.uptimeMillis() + toneDurationMs
        }
        ioScope.launch {
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(samples.size * 2)
                    .build()

                track.write(samples, 0, samples.size)
                synchronized(audioTrackLock) {
                    releaseActiveAudioTrackLocked()
                    activeAudioTrack = track
                }
                track.play()
                val releaseDelayMs = toneDurationMs + 60L
                val job = ioScope.launch {
                    delay(releaseDelayMs)
                    synchronized(audioTrackLock) {
                        if (activeAudioTrack === track) {
                            releaseActiveAudioTrackLocked()
                        } else {
                            runCatching { track.release() }
                        }
                    }
                }
                synchronized(audioTrackLock) {
                    activeToneReleaseJob = job
                }
            } catch (_: Throwable) {
                fallbackTone()
            }
        }
    }

    fun shutdown() {
        ioScope.cancel()
        activeOnlineTtsJob?.cancel()
        activeOnlineTtsJob = null
        cancelPendingDelayedSpeech()
        synchronized(pendingLock) {
            pendingSpeeches.clear()
        }
        synchronized(audioTrackLock) {
            releaseActiveAudioTrackLocked()
            releaseCachedTapTrackLocked()
        }
        runCatching { toneGenerator?.release() }
        toneGenerator = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isReady = false
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        runCatching {
            httpClient.dispatcher.cancelAll()
            httpClient.connectionPool.evictAll()
            httpClient.dispatcher.executorService.shutdown()
        }
    }
}
