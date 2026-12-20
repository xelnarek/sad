package com.example.service

import com.example.data.BannerVisualStyle
import com.example.data.CustomLabelDesign
import com.example.data.LabelBarcodeType
import com.example.data.LabelBlock
import com.example.data.LabelBlockType
import com.example.data.LabelBorderStyle
import com.example.data.LabelFontSize
import com.example.data.LabelLayoutStyle
import com.example.data.LabelTextAlign
import com.example.data.PrintLabelDraft
import com.example.data.ZebraPrinterConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

data class ZebraHostStatus(
    val isOnline: Boolean,
    val paused: Boolean = false,
    val paperOut: Boolean = false,
    val ribbonOut: Boolean = false,
    val headUp: Boolean = false,
    val bufferFull: Boolean = false,
    val overTemp: Boolean = false,
    val underTemp: Boolean = false,
    val ramCorrupt: Boolean = false,
    val summaryMessage: String = "",
    val rawLines: List<String> = emptyList()
) {
    val hasBlockingAlert: Boolean
        get() = paused || paperOut || ribbonOut || headUp || bufferFull || overTemp || ramCorrupt

    fun getAlerts(): List<String> {
        val alerts = mutableListOf<String>()
        if (paused) alerts.add("PAUZA DRUKARKI")
        if (paperOut) alerts.add("BRAK ETYKIET (PAPER OUT)")
        if (ribbonOut) alerts.add("BRAK KALKI / TAŚMY (RIBBON OUT)")
        if (headUp) alerts.add("OTWARTA GŁOWICA (HEAD UP)")
        if (bufferFull) alerts.add("BUFOR PEŁNY")
        if (overTemp) alerts.add("PRZEGRZANIE GŁOWICY")
        if (underTemp) alerts.add("ZBYT NISKA TEMPERATURA GŁOWICY")
        if (ramCorrupt) alerts.add("BŁĄD PAMIĘCI RAM")
        return alerts
    }
}

data class ZebraPrintJobResult(
    val ip: String,
    val port: Int,
    val bytesSent: Int,
    val durationMs: Long,
    val encodingName: String,
    val attempts: Int
)

object ZebraSocketService {
    const val DEFAULT_PORT = 9100
    const val DEFAULT_CONNECT_TIMEOUT_MS = 3500
    const val DEFAULT_READ_TIMEOUT_MS = 2500
    private const val WRITE_CHUNK_BYTES = 4096

    private val endpointLocks = ConcurrentHashMap<String, Mutex>()

    private fun mutexFor(ip: String, port: Int): Mutex =
        endpointLocks.computeIfAbsent("$ip:$port") { Mutex() }

    suspend fun isPrinterReachable(
        ip: String,
        port: Int = DEFAULT_PORT,
        connectTimeoutMs: Int = 1800,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ): Boolean = withContext(dispatcher) {
        val cleanIp = ip.trim()
        if (cleanIp.isBlank()) return@withContext false
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(cleanIp, port), connectTimeoutMs)
            }
            true
        }.getOrDefault(false)
    }

    suspend fun queryHostStatus(
        ip: String,
        port: Int = DEFAULT_PORT,
        connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ): Result<ZebraHostStatus> = withContext(dispatcher) {
        val cleanIp = ip.trim()
        if (cleanIp.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Adres IP drukarki jest pusty."))
        }
        mutexFor(cleanIp, port).withLock {
            executeHostStatusQuery(cleanIp, port, connectTimeoutMs, readTimeoutMs)
        }
    }

    private fun executeHostStatusQuery(
        ip: String,
        port: Int,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): Result<ZebraHostStatus> {
        return try {
            Socket().use { socket ->
                socket.soTimeout = readTimeoutMs
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(ip, port), connectTimeoutMs)
                val out = socket.getOutputStream()
                out.write("~HS\r\n".toByteArray(StandardCharsets.US_ASCII))
                out.flush()

                val input = socket.getInputStream()
                val buf = ByteArrayOutputStream()
                val tmp = ByteArray(1024)
                val deadline = System.currentTimeMillis() + readTimeoutMs
                while (System.currentTimeMillis() < deadline) {
                    val avail = runCatching { input.available() }.getOrDefault(0)
                    if (avail > 0) {
                        val read = input.read(tmp, 0, minOf(avail, tmp.size))
                        if (read <= 0) break
                        buf.write(tmp, 0, read)
                        val str = buf.toString(StandardCharsets.US_ASCII.name())
                        if (str.lines().count { it.isNotBlank() } >= 3) break
                    } else {
                        val b = runCatching { input.read() }.getOrDefault(-1)
                        if (b == -1) break
                        buf.write(b)
                        val str = buf.toString(StandardCharsets.US_ASCII.name())
                        if (str.lines().count { it.isNotBlank() } >= 3) break
                    }
                }
                val lines = buf.toString(StandardCharsets.US_ASCII.name())
                    .replace("\u0002", "")
                    .replace("\u0003", "")
                    .lines()
                    .map { it.trim() }
                    .filter { it.isNotBlank() }

                Result.success(parseHostStatus(lines))
            }
        } catch (e: Exception) {
            Result.failure(IOException("Brak połączenia z drukarką $ip:$port (${e.message ?: "brak odpowiedzi"})", e))
        }
    }

    internal fun parseHostStatus(lines: List<String>): ZebraHostStatus {
        if (lines.isEmpty()) {
            return ZebraHostStatus(
                isOnline = true,
                summaryMessage = "Połączono z portem 9100 (gotowa do przyjęcia ZPL)"
            )
        }
        val line1 = lines.getOrNull(0).orEmpty().split(',')
        val line2 = lines.getOrNull(1).orEmpty().split(',')
        val line3 = lines.getOrNull(2).orEmpty().split(',')

        val paperOut = line1.getOrNull(1)?.trim() == "1"
        val paused = line1.getOrNull(2)?.trim() == "1"
        val bufferFull = line1.getOrNull(5)?.trim() == "1"
        val underTemp = line1.getOrNull(9)?.trim() == "1"
        val overTemp = line1.getOrNull(10)?.trim() == "1"
        val ramCorrupt = line1.getOrNull(11)?.trim() == "1"
        val headUp = line2.getOrNull(2)?.trim() == "1"
        val ribbonOut = line2.getOrNull(3)?.trim() == "1"

        val status = ZebraHostStatus(
            isOnline = true,
            paused = paused,
            paperOut = paperOut,
            ribbonOut = ribbonOut,
            headUp = headUp,
            bufferFull = bufferFull,
            overTemp = overTemp,
            underTemp = underTemp,
            ramCorrupt = ramCorrupt,
            rawLines = lines + listOfNotNull(line3.takeIf { it.isNotEmpty() }?.joinToString(","))
        )
        val alerts = status.getAlerts()
        val msg = if (alerts.isEmpty()) {
            "Drukarka gotowa (ZM600 ONLINE)"
        } else {
            "Uwaga: ${alerts.joinToString(" • ")}"
        }
        return status.copy(summaryMessage = msg)
    }

    suspend fun sendZpl(
        ip: String,
        port: Int = DEFAULT_PORT,
        zpl: String,
        useUtf8Polish: Boolean = true,
        connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
        retries: Int = 1,
        verifyBeforePrint: Boolean = false,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ): Result<ZebraPrintJobResult> = withContext(dispatcher) {
        val cleanIp = ip.trim()
        if (cleanIp.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Podaj poprawny adres IP drukarki Zebra."))
        }
        if (zpl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Pusty bufor ZPL do wysłania."))
        }

        val charset: Charset = if (useUtf8Polish) StandardCharsets.UTF_8 else StandardCharsets.US_ASCII
        val normalizedZpl = if (useUtf8Polish) zpl else ZebraZplService.transliteratePolishAscii(zpl)
        val payload = normalizedZpl.toByteArray(charset)
        val started = System.currentTimeMillis()

        mutexFor(cleanIp, port).withLock {
            if (verifyBeforePrint) {
                val statusRes = executeHostStatusQuery(cleanIp, port, connectTimeoutMs, readTimeoutMs)
                statusRes.getOrNull()?.let { host ->
                    if (host.hasBlockingAlert) {
                        return@withLock Result.failure(
                            IllegalStateException(host.summaryMessage)
                        )
                    }
                }
            }

            var lastError: Throwable? = null
            val maxAttempts = (retries + 1).coerceIn(1, 4)
            for (attempt in 1..maxAttempts) {
                val writeRes = streamBytesOverSocket(cleanIp, port, payload, connectTimeoutMs, readTimeoutMs)
                if (writeRes.isSuccess) {
                    val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
                    return@withLock Result.success(
                        ZebraPrintJobResult(
                            ip = cleanIp,
                            port = port,
                            bytesSent = payload.size,
                            durationMs = elapsed,
                            encodingName = charset.name(),
                            attempts = attempt
                        )
                    )
                }
                lastError = writeRes.exceptionOrNull()
                if (attempt < maxAttempts) {
                    delay(220L * attempt)
                }
            }
            Result.failure(lastError ?: IOException("Nie udało się wysłać etykiety na $cleanIp:$port"))
        }
    }

    private fun streamBytesOverSocket(
        ip: String,
        port: Int,
        payload: ByteArray,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): Result<Unit> {
        return try {
            Socket().use { socket ->
                socket.soTimeout = readTimeoutMs
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(ip, port), connectTimeoutMs)
                val out = socket.getOutputStream()
                var offset = 0
                while (offset < payload.size) {
                    val chunk = minOf(WRITE_CHUNK_BYTES, payload.size - offset)
                    out.write(payload, offset, chunk)
                    offset += chunk
                }
                out.flush()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

object ZebraZplService {
    private val polishCharMap = mapOf(
        'ą' to 'a', 'ć' to 'c', 'ę' to 'e', 'ł' to 'l', 'ń' to 'n',
        'ó' to 'o', 'ś' to 's', 'ź' to 'z', 'ż' to 'z',
        'Ą' to 'A', 'Ć' to 'C', 'Ę' to 'E', 'Ł' to 'L', 'Ń' to 'N',
        'Ó' to 'O', 'Ś' to 'S', 'Ź' to 'Z', 'Ż' to 'Z'
    )

    fun dotsWidth(config: ZebraPrinterConfig): Int {
        val dpmm = config.dpi / 25.4f
        return (config.labelWidthMm * dpmm).roundToInt().coerceAtLeast(100)
    }

    fun dotsHeight(config: ZebraPrinterConfig): Int {
        val dpmm = config.dpi / 25.4f
        return (config.labelHeightMm * dpmm).roundToInt().coerceAtLeast(100)
    }

    fun transliteratePolishAscii(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(polishCharMap[ch] ?: ch)
        }
        return sb.toString()
    }

    fun sanitizeZplField(input: String, useUtf8Polish: Boolean): String {
        val clean = input
            .replace("^", " ")
            .replace("~", " ")
            .replace("\r", " ")
            .replace("\n", " ")
            .trim()
        return if (useUtf8Polish) clean else transliteratePolishAscii(clean)
    }

    fun resolveTokens(
        template: String,
        draft: PrintLabelDraft,
        useUtf8Polish: Boolean,
        batchIndex: Int? = null,
        batchTotal: Int? = null
    ): String {
        val cleanAwb = sanitizeZplField(draft.awb.ifBlank { "BRAK-AWB" }, useUtf8Polish)
        val cleanSector = sanitizeZplField(draft.sector.ifBlank { "BRAK" }, useUtf8Polish)
        val cleanCarrier = sanitizeZplField(draft.carrier.ifBlank { "KURIER" }, useUtf8Polish)
        val cleanHeader = sanitizeZplField(draft.headerText.ifBlank { "KAPIKLUSKA WMS" }, useUtf8Polish)
        val cleanOperator = sanitizeZplField(draft.operatorName.ifBlank { "---" }, useUtf8Polish)
        val cleanTime = sanitizeZplField(
            draft.timestamp.ifBlank {
                SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
            },
            useUtf8Polish
        )
        val wVal = draft.weightKg
        val cleanWeight = if (wVal != null && wVal > 0.0) {
            String.format(Locale.US, "%.1f kg", wVal)
        } else "---"
        val cleanColli = if (draft.colliTotal > 1) {
            "${draft.colliIndex.coerceAtLeast(1)}/${draft.colliTotal} szt."
        } else {
            "${draft.colliTotal.coerceAtLeast(1)} szt."
        }
        val cleanNote = sanitizeZplField(draft.note, useUtf8Polish)
        val cleanLocation = sanitizeZplField(draft.locationSlot.ifBlank { "---" }, useUtf8Polish)
        val cleanRef = sanitizeZplField(draft.referenceCode.ifBlank { "---" }, useUtf8Polish)
        val flagsList = buildList {
            if (draft.isPriority) add("PRIORYTET")
            if (draft.isFragile) add("OSTROZNIE SZKLO")
        }
        val cleanFlags = flagsList.joinToString(" • ")
        val seq = if (batchIndex != null && batchTotal != null && batchTotal > 1) {
            "$batchIndex/$batchTotal"
        } else {
            "1/1"
        }

        return template
            .replace("{{AWB}}", cleanAwb)
            .replace("{{SECTOR}}", cleanSector)
            .replace("{{CARRIER}}", cleanCarrier)
            .replace("{{COLLI}}", cleanColli)
            .replace("{{WEIGHT}}", cleanWeight)
            .replace("{{NOTE}}", cleanNote)
            .replace("{{LOCATION}}", cleanLocation)
            .replace("{{REF}}", cleanRef)
            .replace("{{FLAGS}}", cleanFlags)
            .replace("{{TIME}}", cleanTime)
            .replace("{{HEADER}}", cleanHeader)
            .replace("{{OPERATOR}}", cleanOperator)
            .replace("{{SEQ}}", seq)
    }

    internal fun parseHostStatusLines(lines: List<String>): String =
        ZebraSocketService.parseHostStatus(lines).summaryMessage

    suspend fun testConnection(ip: String, port: Int = ZebraSocketService.DEFAULT_PORT): Result<String> {
        return ZebraSocketService.queryHostStatus(ip, port).map { it.summaryMessage }
    }

    suspend fun sendRawZpl(
        ip: String,
        port: Int = ZebraSocketService.DEFAULT_PORT,
        zpl: String,
        useUtf8Polish: Boolean = true
    ): Result<Unit> {
        return ZebraSocketService.sendZpl(ip, port, zpl, useUtf8Polish).map { }
    }

    fun buildTestLabelZpl(config: ZebraPrinterConfig): String {
        val now = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
        val draft = PrintLabelDraft(
            awb = "1234567890",
            carrier = "DHL",
            sector = "ZM600 OK",
            colliIndex = 1,
            colliTotal = 1,
            weightKg = 12.5,
            note = "IP: ${config.ipAddress}:${config.port}",
            operatorName = "TEST",
            timestamp = now,
            headerText = "TEST DRUKARKI ZEBRA ZM600",
            referenceCode = "CAL-${config.labelWidthMm}x${config.labelHeightMm}",
            locationSlot = "${config.dpi} DPI / SD${config.darkness}"
        )
        return buildLabelZpl(draft, config)
    }

    fun buildBatchZpl(draft: PrintLabelDraft, config: ZebraPrinterConfig): String {
        if (draft.useCustomRawZpl && draft.rawZplOverride.isNotBlank()) {
            return resolveTokens(draft.rawZplOverride, draft, config.useUtf8Polish)
        }
        if (draft.printAllMultiColliSeries && draft.colliTotal > 1) {
            val total = draft.colliTotal.coerceIn(1, 50)
            return (1..total).joinToString("\n") { idx ->
                buildLabelZpl(draft.copy(colliIndex = idx, copies = 1), config, idx, total)
            }
        }
        val copies = draft.copies.coerceIn(1, 50)
        return if (copies == 1 || draft.isCustomBlockMode) {
            buildLabelZpl(draft, config)
        } else {
            (1..copies).joinToString("\n") { idx ->
                buildLabelZpl(draft.copy(copies = 1), config, idx, copies)
            }
        }
    }

    fun buildMultiPackageBatchZpl(
        drafts: List<PrintLabelDraft>,
        config: ZebraPrinterConfig
    ): String {
        val expanded = mutableListOf<PrintLabelDraft>()
        for (draft in drafts) {
            if (draft.printAllMultiColliSeries && draft.colliTotal > 1) {
                val total = draft.colliTotal.coerceIn(1, 50)
                for (i in 1..total) {
                    expanded.add(draft.copy(colliIndex = i, copies = 1))
                }
            } else {
                val copies = draft.copies.coerceIn(1, 50)
                repeat(copies) {
                    expanded.add(draft.copy(copies = 1))
                }
            }
        }
        val total = expanded.size.coerceAtLeast(1)
        return expanded.mapIndexed { idx, d ->
            buildLabelZpl(d, config, idx + 1, total)
        }.joinToString("\n")
    }

    fun buildLabelZpl(
        draft: PrintLabelDraft,
        config: ZebraPrinterConfig,
        batchIndex: Int? = null,
        batchTotal: Int? = null
    ): String {
        if (draft.useCustomRawZpl && draft.rawZplOverride.isNotBlank()) {
            return resolveTokens(draft.rawZplOverride, draft, config.useUtf8Polish, batchIndex, batchTotal)
        }
        if (draft.isCustomBlockMode) {
            return buildCustomDesignZpl(draft, config, batchIndex, batchTotal)
        }

        val pw = dotsWidth(config)
        val ll = dotsHeight(config)
        val dpiScale = if (config.dpi >= 300) 1.5f else 1.0f
        val rx = pw / 800f
        val ry = ll / 1200f
        fun sx(v: Float): Int = (v * rx).roundToInt().coerceAtLeast(1)
        fun sy(v: Float): Int = (v * ry).roundToInt().coerceAtLeast(1)

        val ox = config.offsetX.coerceIn(-150, 150)
        val oy = config.offsetY.coerceIn(-150, 150)

        val utf8 = config.useUtf8Polish
        val cleanAwb = sanitizeZplField(draft.awb.ifBlank { "1234567890" }, utf8)
        val cleanSector = sanitizeZplField(draft.sector.ifBlank { "BRAK" }, utf8)
        val cleanCarrier = sanitizeZplField(draft.carrier.ifBlank { "KURIER" }, utf8)
        val cleanHeader = sanitizeZplField(draft.headerText.ifBlank { "KAPIKLUSKA WMS" }, utf8)
        val cleanTime = sanitizeZplField(
            draft.timestamp.ifBlank { SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date()) },
            utf8
        )
        val cleanRef = sanitizeZplField(draft.referenceCode.ifBlank { "---" }, utf8)
        val cleanLoc = sanitizeZplField(draft.locationSlot.ifBlank { "---" }, utf8)
        val cleanOp = sanitizeZplField(draft.operatorName.ifBlank { "---" }, utf8)
        val cleanNote = sanitizeZplField(draft.note, utf8)
        val wVal = draft.weightKg
        val cleanWeight = if (wVal != null && wVal > 0.0) String.format(Locale.US, "%.1f kg", wVal) else "---"
        val cleanColli = if (draft.colliTotal > 1) {
            "${draft.colliIndex.coerceAtLeast(1)}/${draft.colliTotal} szt."
        } else {
            "${draft.colliTotal.coerceAtLeast(1)} szt."
        }

        val sb = StringBuilder()
        sb.appendLine("^XA")
        sb.appendLine(if (utf8) "^CI28" else "^CI0")
        sb.appendLine("^PW$pw")
        sb.appendLine("^LL$ll")
        sb.appendLine("^LH$ox,$oy")
        sb.appendLine(if (config.invertOrientation) "^POI" else "^PON")
        sb.appendLine("^PR${config.printSpeed.coerceIn(2, 12)}")
        sb.appendLine("~SD${config.darkness.coerceIn(5, 30)}")

        val margin = sx(24f)
        val innerW = pw - margin * 2

        when (draft.layoutStyle) {
            LabelLayoutStyle.EXPRESS_BOLD -> {
                sb.appendLine("^FO$margin,${sy(20f)}^GB$innerW,${ll - sy(40f)},5^FS")
                sb.appendLine("^FO$margin,${sy(20f)}^GB$innerW,${sy(70f)},${sy(70f)}^FS")
                sb.appendLine("^FO${margin + sx(16f)},${sy(36f)}^FR^A0N,${(34 * dpiScale).roundToInt()},${(28 * dpiScale).roundToInt()}^FB${innerW - sx(32f)},1,0,C^FD$cleanHeader • $cleanCarrier^FS")
                if (draft.showSectorBanner) {
                    sb.appendLine("^FO${margin + sx(16f)},${sy(115f)}^GB${innerW - sx(32f)},${sy(210f)},${sy(210f)}^FS")
                    sb.appendLine("^FO${margin + sx(16f)},${sy(148f)}^FR^A0N,${(140 * dpiScale).roundToInt()},${(120 * dpiScale).roundToInt()}^FB${innerW - sx(32f)},1,0,C^FD$cleanSector^FS")
                }
                sb.appendLine("^FO${margin + sx(16f)},${sy(355f)}^A0N,${(48 * dpiScale).roundToInt()},${(40 * dpiScale).roundToInt()}^FB${innerW - sx(32f)},1,0,C^FD$cleanAwb^FS")
                sb.appendLine("^FO$margin,${sy(425f)}^GB$innerW,3,3^FS")
                sb.appendLine("^FO${margin + sx(16f)},${sy(450f)}^A0N,${(34 * dpiScale).roundToInt()},${(28 * dpiScale).roundToInt()}^FB${innerW - sx(32f)},1,0,L^FDSZTUK: $cleanColli  |  WAGA: $cleanWeight^FS")
                appendBarcodeZpl(sb, draft.barcodeType, cleanAwb, margin + sx(48f), sy(520f), innerW - sx(96f), sy(180f), config.dpi)
            }
            LabelLayoutStyle.STANDARD, LabelLayoutStyle.PALLET_FULL -> {
                sb.appendLine("^FO$margin,${sy(20f)}^GB$innerW,${ll - sy(40f)},4^FS")
                val hdrText = if (draft.showCarrierBadge) "$cleanHeader  |  $cleanCarrier" else cleanHeader
                sb.appendLine("^FO${margin + sx(16f)},${sy(34f)}^A0N,${(30 * dpiScale).roundToInt()},${(24 * dpiScale).roundToInt()}^FB${innerW - sx(32f)},1,0,L^FD$hdrText^FS")
                sb.appendLine("^FO$margin,${sy(80f)}^GB$innerW,3,3^FS")

                var yCursor = sy(96f)
                if (draft.isPriority || draft.isFragile) {
                    val flags = buildList {
                        if (draft.isPriority) add("!!! PRIORYTET !!!")
                        if (draft.isFragile) add("OSTROZNIE - SZKLO")
                    }.joinToString("  •  ")
                    sb.appendLine("^FO${margin + sx(16f)},$yCursor^GB${innerW - sx(32f)},${sy(44f)},${sy(44f)}^FS")
                    sb.appendLine("^FO${margin + sx(16f)},${yCursor + sy(10f)}^FR^A0N,${(24 * dpiScale).roundToInt()},${(20 * dpiScale).roundToInt()}^FB${innerW - sx(32f)},1,0,C^FD$flags^FS")
                    yCursor += sy(56f)
                }

                if (draft.showSectorBanner) {
                    val sectorH = sy(150f)
                    sb.appendLine("^FO${margin + sx(16f)},$yCursor^GB${innerW - sx(32f)},$sectorH,$sectorH^FS")
                    sb.appendLine("^FO${margin + sx(16f)},${yCursor + sy(22f)}^FR^A0N,${(105 * dpiScale).roundToInt()},${(90 * dpiScale).roundToInt()}^FB${innerW - sx(32f)},1,0,C^FD$cleanSector^FS")
                    yCursor += sectorH + sy(20f)
                }

                sb.appendLine("^FO${margin + sx(16f)},$yCursor^A0N,${(22 * dpiScale).roundToInt()},${(18 * dpiScale).roundToInt()}^FDNUMER PRZESYLKI AWB:^FS")
                yCursor += sy(28f)
                sb.appendLine("^FO${margin + sx(16f)},$yCursor^A0N,${(42 * dpiScale).roundToInt()},${(34 * dpiScale).roundToInt()}^FB${innerW - sx(32f)},1,0,C^FD$cleanAwb^FS")
                yCursor += sy(54f)

                when (draft.barcodeType) {
                    LabelBarcodeType.BOTH -> {
                        val qrScale = (config.dpi / 50).coerceIn(3, 8)
                        sb.appendLine("^FO${pw - margin - sx(180f)},$yCursor^BQN,2,$qrScale^FDQA,$cleanAwb^FS")
                        appendBarcodeZpl(sb, LabelBarcodeType.CODE128, cleanAwb, margin + sx(24f), yCursor, innerW - sx(220f), sy(155f), config.dpi)
                    }
                    LabelBarcodeType.CODE128_DATA_MATRIX -> {
                        val dmMod = (config.dpi / 40).coerceIn(4, 9)
                        sb.appendLine("^FO${pw - margin - sx(180f)},$yCursor^BXN,$dmMod,200^FD$cleanAwb^FS")
                        appendBarcodeZpl(sb, LabelBarcodeType.CODE128, cleanAwb, margin + sx(24f), yCursor, innerW - sx(220f), sy(155f), config.dpi)
                    }
                    else -> {
                        appendBarcodeZpl(sb, draft.barcodeType, cleanAwb, margin + sx(24f), yCursor, innerW - sx(60f), sy(155f), config.dpi)
                    }
                }
                yCursor += sy(185f)

                if (draft.showColliBox || draft.showWeightBox) {
                    sb.appendLine("^FO$margin,$yCursor^GB$innerW,2,2^FS")
                    yCursor += sy(14f)
                    val colW = innerW / 2
                    if (draft.showColliBox) {
                        sb.appendLine("^FO${margin + sx(16f)},$yCursor^A0N,${(20 * dpiScale).roundToInt()},${(16 * dpiScale).roundToInt()}^FDLICZBA SZTUK (COLLI)^FS")
                    }
                    if (draft.showWeightBox) {
                        sb.appendLine("^FO${margin + colW + sx(16f)},$yCursor^A0N,${(20 * dpiScale).roundToInt()},${(16 * dpiScale).roundToInt()}^FDWAGA BRUTTO^FS")
                    }
                    yCursor += sy(24f)
                    if (draft.showColliBox) {
                        sb.appendLine("^FO${margin + sx(16f)},$yCursor^A0N,${(34 * dpiScale).roundToInt()},${(28 * dpiScale).roundToInt()}^FD$cleanColli^FS")
                    }
                    if (draft.showWeightBox) {
                        sb.appendLine("^FO${margin + colW + sx(16f)},$yCursor^A0N,${(34 * dpiScale).roundToInt()},${(28 * dpiScale).roundToInt()}^FD$cleanWeight^FS")
                    }
                    yCursor += sy(48f)
                }

                if (draft.layoutStyle == LabelLayoutStyle.PALLET_FULL || draft.showTimestamp) {
                    val colW = innerW / 2
                    sb.appendLine("^FO$margin,$yCursor^GB$innerW,2,2^FS")
                    yCursor += sy(14f)
                    sb.appendLine("^FO${margin + sx(16f)},$yCursor^A0N,${(20 * dpiScale).roundToInt()},${(16 * dpiScale).roundToInt()}^FDDATA I GODZINA^FS")
                    sb.appendLine("^FO${margin + colW + sx(16f)},$yCursor^A0N,${(20 * dpiScale).roundToInt()},${(16 * dpiScale).roundToInt()}^FDZLECENIE / REF^FS")
                    yCursor += sy(24f)
                    sb.appendLine("^FO${margin + sx(16f)},$yCursor^A0N,${(26 * dpiScale).roundToInt()},${(22 * dpiScale).roundToInt()}^FD$cleanTime^FS")
                    sb.appendLine("^FO${margin + colW + sx(16f)},$yCursor^A0N,${(26 * dpiScale).roundToInt()},${(22 * dpiScale).roundToInt()}^FD$cleanRef^FS")
                    yCursor += sy(40f)
                }

                if (cleanNote.isNotBlank()) {
                    sb.appendLine("^FO${margin + sx(16f)},$yCursor^A0N,${(22 * dpiScale).roundToInt()},${(18 * dpiScale).roundToInt()}^FB${innerW - sx(32f)},2,0,L^FDUWAGI: $cleanNote^FS")
                }

                val footerY = (ll - sy(64f)).coerceAtLeast(yCursor + sy(20f))
                sb.appendLine("^FO${margin + sx(16f)},$footerY^A0N,${(18 * dpiScale).roundToInt()},${(15 * dpiScale).roundToInt()}^FDETYKIETA SEKTOROWA KAPIKLUSKA WMS (${config.labelWidthMm}x${config.labelHeightMm}mm)^FS")
                val batchSuffix = if (batchIndex != null && batchTotal != null && batchTotal > 1) "  |  $batchIndex/$batchTotal" else ""
                sb.appendLine("^FO${margin + sx(16f)},${footerY + sy(22f)}^A0N,${(18 * dpiScale).roundToInt()},${(15 * dpiScale).roundToInt()}^FDOP: $cleanOp  |  LOC: $cleanLoc  |  ${config.labelWidthMm}x${config.labelHeightMm}mm  |  ${config.dpi} DPI$batchSuffix^FS")
            }
        }

        sb.appendLine("^PQ${draft.copies.coerceIn(1, 50)},0,1,Y")
        sb.appendLine("^XZ")
        return sb.toString()
    }

    private fun appendBarcodeZpl(
        sb: StringBuilder,
        type: LabelBarcodeType,
        data: String,
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        dpi: Int
    ) {
        when (type) {
            LabelBarcodeType.CODE128, LabelBarcodeType.BOTH, LabelBarcodeType.CODE128_DATA_MATRIX -> {
                val mod = if (dpi >= 300) 3 else 2
                sb.appendLine("^FO$x,$y^BY$mod,2.5,$height^BCN,$height,Y,N,N^FD$data^FS")
            }
            LabelBarcodeType.QR -> {
                val scale = (dpi / 50).coerceIn(3, 8)
                sb.appendLine("^FO$x,$y^BQN,2,$scale^FDQA,$data^FS")
            }
            LabelBarcodeType.DATA_MATRIX -> {
                val mod = (dpi / 40).coerceIn(4, 9)
                sb.appendLine("^FO$x,$y^BXN,$mod,200^FD$data^FS")
            }
        }
    }

    fun buildCustomDesignZpl(
        draft: PrintLabelDraft,
        config: ZebraPrinterConfig,
        batchIndex: Int? = null,
        batchTotal: Int? = null
    ): String {
        val design: CustomLabelDesign = draft.customDesign
        val pw = dotsWidth(config)
        val ll = dotsHeight(config)
        val dpiScale = if (config.dpi >= 300) 1.5f else 1.0f
        val rx = pw / 800f
        val ry = ll / 1200f
        fun sx(v: Float): Int = (v * rx).roundToInt().coerceAtLeast(1)
        fun sy(v: Float): Int = (v * ry).roundToInt().coerceAtLeast(1)
        fun sd(v: Float): Int = (v * dpiScale).roundToInt().coerceAtLeast(12)

        val ox = config.offsetX.coerceIn(-150, 150)
        val oy = config.offsetY.coerceIn(-150, 150)
        val utf8 = config.useUtf8Polish

        val sb = StringBuilder()
        sb.appendLine("^XA")
        sb.appendLine(if (utf8) "^CI28" else "^CI0")
        sb.appendLine("^PW$pw")
        sb.appendLine("^LL$ll")
        sb.appendLine("^LH$ox,$oy")
        sb.appendLine(if (config.invertOrientation) "^POI" else "^PON")
        sb.appendLine("^PR${config.printSpeed.coerceIn(2, 12)}")
        sb.appendLine("~SD${config.darkness.coerceIn(5, 30)}")

        val margin = sx(design.marginDots.coerceIn(10, 60).toFloat())
        val innerW = pw - margin * 2
        val borderThickness = when (design.borderStyle) {
            LabelBorderStyle.NONE -> 0
            LabelBorderStyle.THIN -> 3
            LabelBorderStyle.DOUBLE -> 4
            LabelBorderStyle.CORNERS_ONLY -> 2
        }
        if (borderThickness > 0) {
            sb.appendLine("^FO$margin,${sy(18f)}^GB$innerW,${ll - sy(36f)},$borderThickness^FS")
            if (design.borderStyle == LabelBorderStyle.DOUBLE) {
                sb.appendLine("^FO${margin + 8},${sy(18f) + 8}^GB${innerW - 16},${ll - sy(36f) - 16},2^FS")
            }
        }

        var yCursor = sy(34f)
        val contentX = margin + sx(16f)
        val contentW = (innerW - sx(32f)).coerceAtLeast(80)
        val stepGap = sy(design.density.spacingDots.toFloat())

        for (block in design.blocks) {
            if (!block.isVisible) continue
            val alignChar = block.align.zplCode
            val fontH = sd(block.fontSize.heightDots.toFloat())
            val fontW = sd(block.fontSize.widthDots.toFloat())

            when (block.type) {
                LabelBlockType.HEADER_BANNER -> {
                    val txt = resolveTokens(block.text.ifBlank { "NAGŁÓWEK" }, draft, utf8, batchIndex, batchTotal)
                    val boxH = (fontH + sy(22f)).coerceAtLeast(sy(48f))
                    when (block.bannerStyle) {
                        BannerVisualStyle.INVERTED_SOLID -> {
                            sb.appendLine("^FO$contentX,$yCursor^GB$contentW,$boxH,$boxH^FS")
                            sb.appendLine("^FO$contentX,${yCursor + sy(10f)}^FR^A0N,$fontH,$fontW^FB$contentW,1,0,$alignChar^FD$txt^FS")
                        }
                        BannerVisualStyle.BORDERED_BOX -> {
                            sb.appendLine("^FO$contentX,$yCursor^GB$contentW,$boxH,3^FS")
                            sb.appendLine("^FO$contentX,${yCursor + sy(10f)}^A0N,$fontH,$fontW^FB$contentW,1,0,$alignChar^FD$txt^FS")
                        }
                        BannerVisualStyle.PLAIN_BOLD -> {
                            sb.appendLine("^FO$contentX,$yCursor^A0N,$fontH,$fontW^FB$contentW,1,0,$alignChar^FD$txt^FS")
                        }
                    }
                    yCursor += boxH + stepGap
                }
                LabelBlockType.TEXT -> {
                    val txt = resolveTokens(block.text, draft, utf8, batchIndex, batchTotal)
                    if (txt.isNotBlank()) {
                        sb.appendLine("^FO$contentX,$yCursor^A0N,$fontH,$fontW^FB$contentW,2,0,$alignChar^FD$txt^FS")
                        yCursor += fontH + stepGap
                    }
                }
                LabelBlockType.KEY_VALUE_ROW -> {
                    val leftLabel = resolveTokens(block.text, draft, utf8, batchIndex, batchTotal)
                    val secLabel = resolveTokens(block.secondaryLabel, draft, utf8, batchIndex, batchTotal)
                    val rawSecVal = block.secondaryValue
                    val parts = rawSecVal.split("|", limit = 2)
                    val halfW = (contentW / 2) - sx(8f)
                    val smallH = sd(18f)
                    val smallW = sd(15f)
                    val valH = fontH.coerceAtMost(sd(38f))
                    val valW = (valH * 0.85f).roundToInt()

                    if (parts.size == 2) {
                        val rightLabel = resolveTokens(parts[0].trim(), draft, utf8, batchIndex, batchTotal)
                        val rightValue = resolveTokens(parts[1].trim(), draft, utf8, batchIndex, batchTotal)
                        sb.appendLine("^FO$contentX,$yCursor^A0N,$smallH,$smallW^FB$halfW,1,0,L^FD$leftLabel^FS")
                        sb.appendLine("^FO${contentX + halfW + sx(16f)},$yCursor^A0N,$smallH,$smallW^FB$halfW,1,0,L^FD$rightLabel^FS")
                        yCursor += smallH + sy(4f)
                        sb.appendLine("^FO$contentX,$yCursor^A0N,$valH,$valW^FB$halfW,1,0,L^FD$secLabel^FS")
                        sb.appendLine("^FO${contentX + halfW + sx(16f)},$yCursor^A0N,$valH,$valW^FB$halfW,1,0,L^FD$rightValue^FS")
                    } else {
                        val leftVal = resolveTokens(block.barcodeData.ifBlank { secLabel }, draft, utf8, batchIndex, batchTotal)
                        val rightVal = resolveTokens(rawSecVal, draft, utf8, batchIndex, batchTotal)
                        sb.appendLine("^FO$contentX,$yCursor^A0N,$smallH,$smallW^FB$halfW,1,0,L^FD$leftLabel^FS")
                        sb.appendLine("^FO${contentX + halfW + sx(16f)},$yCursor^A0N,$smallH,$smallW^FB$halfW,1,0,L^FD$secLabel^FS")
                        yCursor += smallH + sy(4f)
                        sb.appendLine("^FO$contentX,$yCursor^A0N,$valH,$valW^FB$halfW,1,0,L^FD$leftVal^FS")
                        sb.appendLine("^FO${contentX + halfW + sx(16f)},$yCursor^A0N,$valH,$valW^FB$halfW,1,0,L^FD$rightVal^FS")
                    }
                    yCursor += valH + stepGap
                }
                LabelBlockType.BARCODE -> {
                    yCursor = appendCustomBarcodeBlockZpl(
                        sb = sb,
                        block = block,
                        draft = draft,
                        config = config,
                        contentX = contentX,
                        contentW = contentW,
                        yCursor = yCursor,
                        pw = pw,
                        ll = ll,
                        dpiScale = dpiScale,
                        sx = ::sx,
                        sy = ::sy,
                        batchIndex = batchIndex,
                        batchTotal = batchTotal
                    )
                }
                LabelBlockType.DIVIDER -> {
                    val thick = block.dividerThicknessDots.coerceIn(1, 10)
                    sb.appendLine("^FO$contentX,$yCursor^GB$contentW,$thick,$thick^FS")
                    yCursor += thick + stepGap
                }
            }
        }

        sb.appendLine("^PQ${draft.copies.coerceIn(1, 50)},0,1,Y")
        sb.appendLine("^XZ")
        return sb.toString()
    }

    private fun appendCustomBarcodeBlockZpl(
        sb: StringBuilder,
        block: LabelBlock,
        draft: PrintLabelDraft,
        config: ZebraPrinterConfig,
        contentX: Int,
        contentW: Int,
        yCursor: Int,
        pw: Int,
        ll: Int,
        dpiScale: Float,
        sx: (Float) -> Int,
        sy: (Float) -> Int,
        batchIndex: Int?,
        batchTotal: Int?
    ): Int {
        val utf8 = config.useUtf8Polish
        val data = resolveTokens(block.barcodeData.ifBlank { "{{AWB}}" }, draft, utf8, batchIndex, batchTotal)
        val caption = resolveTokens(block.secondaryLabel, draft, utf8, batchIndex, batchTotal)
        var y = yCursor
        if (caption.isNotBlank()) {
            val ch = (20 * dpiScale).roundToInt()
            val cw = (16 * dpiScale).roundToInt()
            sb.appendLine("^FO$contentX,$y^A0N,$ch,$cw^FB$contentW,1,0,C^FD$caption^FS")
            y += ch + sy(6f)
        }
        val bcH = sy(block.barcodeHeightDots.coerceIn(60, 260).toFloat())
        val mod = block.barcodeModuleWidth.coerceIn(1, 5)
        val humanFlag = if (block.barcodeShowHumanText) "Y" else "N"
        when (block.barcodeSymbology) {
            BarcodeSymbology.CODE_128 -> {
                sb.appendLine("^FO${contentX + sx(12f)},$y^BY$mod,2.5,$bcH^BCN,$bcH,$humanFlag,N,N^FD$data^FS")
                y += bcH + sy(30f)
            }
            BarcodeSymbology.CODE_39 -> {
                sb.appendLine("^FO${contentX + sx(12f)},$y^BY$mod,2.5,$bcH^B3N,N,$bcH,$humanFlag,N^FD$data^FS")
                y += bcH + sy(30f)
            }
            BarcodeSymbology.ITF_14 -> {
                sb.appendLine("^FO${contentX + sx(12f)},$y^BY$mod,2.5,$bcH^B2N,$bcH,$humanFlag,N,N^FD$data^FS")
                y += bcH + sy(30f)
            }
            BarcodeSymbology.EAN_13 -> {
                sb.appendLine("^FO${contentX + sx(12f)},$y^BY$mod,2.5,$bcH^BEN,$bcH,$humanFlag,N^FD$data^FS")
                y += bcH + sy(30f)
            }
            BarcodeSymbology.QR_CODE -> {
                val scale = (mod + 3).coerceIn(3, 9)
                val xPos = when (block.align) {
                    LabelTextAlign.LEFT -> contentX
                    LabelTextAlign.RIGHT -> (pw - contentX - scale * 30).coerceAtLeast(contentX)
                    LabelTextAlign.CENTER -> (pw / 2 - scale * 15).coerceAtLeast(contentX)
                }
                sb.appendLine("^FO$xPos,$y^BQN,2,$scale^FDQA,$data^FS")
                y += bcH.coerceAtLeast(sy(150f))
            }
            BarcodeSymbology.DATA_MATRIX -> {
                val dmMod = (mod + 4).coerceIn(4, 10)
                sb.appendLine("^FO${pw / 2 - dmMod * 12},$y^BXN,$dmMod,200^FD$data^FS")
                y += sy(130f)
            }
            BarcodeSymbology.PDF417 -> {
                sb.appendLine("^FO${contentX + sx(12f)},$y^BY$mod,2,$bcH^B7N,4,2,0,10,N^FD$data^FS")
                y += bcH + sy(24f)
            }
        }
        return y.coerceAtMost(ll - sy(30f))
    }
}
