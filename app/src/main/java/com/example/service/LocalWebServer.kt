package com.example.service

import android.content.Context
import android.util.Log
import com.example.data.AwbValidator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.BindException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

class LocalWebServer(
    private val context: Context,
    private val port: Int = 8080,
    private val packagesJsonProvider: () -> String,
    private val logsJsonProvider: () -> String,
    private val onUpdateStatus: ((id: String, status: String, dest: String) -> Unit)? = null,
    private val onDeletePackage: ((id: String) -> Unit)? = null,
    private val onAddPackage: ((awb: String, colli: Int, weight: Double, dest: String, status: String) -> Unit)? = null,
    private val onStateChanged: ((running: Boolean, boundPort: Int) -> Unit)? = null,
    private val gateStateJsonProvider: (() -> String)? = null,
    private val gatePhotoBytesProvider: ((photoId: String) -> ByteArray?)? = null,
    private val gateCsvProvider: (() -> String)? = null,
    private val onGateAction: ((action: String, payloadJson: String) -> Pair<Int, String>)? = null,
    private val t1StateJsonProvider: (() -> String)? = null,
    private val onT1Action: ((action: String, payloadJson: String) -> Pair<Int, String>)? = null,
    private val isAdminProvider: () -> Boolean = { false },
    authToken: String? = null
) {
    private val tag = "LocalWebServer"
    private val lock = Any()
    @Volatile
    private var serverSocket: ServerSocket? = null
    private val activeClientSockets = mutableSetOf<Socket>()
    private var serverJob: Job? = null
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val sessionToken: String = authToken?.trim()?.takeIf { it.isNotBlank() } ?: generateSessionToken()

    @Volatile
    var isRunning = false
        private set

    @Volatile
    var activePort: Int = port
        private set

    companion object {
        private val activeRegistryLock = Any()
        private val activeServers = mutableMapOf<Int, LocalWebServer>()
        private val secureRandom = SecureRandom()

        private fun generateSessionToken(): String {
            val bytes = ByteArray(24)
            secureRandom.nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }

        internal fun org.json.JSONObject.optSafeInt(key: String, default: Int): Int {
            if (!has(key) || isNull(key)) return default
            val raw = opt(key) ?: return default
            return when (raw) {
                is Number -> raw.toInt().coerceAtLeast(1)
                is String -> raw.trim().toIntOrNull()?.coerceAtLeast(1) ?: default
                else -> default
            }
        }

        internal fun org.json.JSONObject.optSafeDouble(key: String, default: Double): Double {
            if (!has(key) || isNull(key)) return default
            val raw = opt(key) ?: return default
            val parsed = when (raw) {
                is Number -> raw.toDouble()
                is String -> raw.trim().replace(',', '.').toDoubleOrNull() ?: default
                else -> default
            }
            return if (parsed.isFinite() && parsed >= 0.0) parsed else default
        }
    }

    private fun openReusableSocket(): ServerSocket {
        if (port > 0) {
            val previous = synchronized(activeRegistryLock) { activeServers[port] }
            if (previous != null && previous !== this) {
                Log.w(tag, "Closing previous LocalWebServer instance holding port $port")
                previous.stop()
            }
        }

        val candidates = if (port > 0) {
            (port..(port + 10)).toList() + listOf(0)
        } else {
            listOf(0)
        }

        var lastBindException: BindException? = null
        for (candidate in candidates) {
            var socket: ServerSocket? = null
            try {
                socket = ServerSocket()
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(candidate))
                if (candidate != port && port > 0) {
                    Log.w(tag, "Port $port busy (EADDRINUSE); LocalWebServer bound to fallback port ${socket.localPort}")
                }
                return socket
            } catch (e: BindException) {
                lastBindException = e
                runCatching { socket?.close() }
                if (candidate == port) {
                    Log.w(tag, "Port $port in use, trying fallback port...")
                }
            } catch (e: Exception) {
                runCatching { socket?.close() }
                throw e
            }
        }
        throw lastBindException ?: BindException("Unable to bind LocalWebServer on port $port")
    }

    fun start() {
        synchronized(lock) {
            if (isRunning || serverJob?.isActive == true) return
            if (scope.coroutineContext[Job]?.isActive != true) {
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            }
            serverJob = scope.launch {
                var boundPort = port
                try {
                    val socket = openReusableSocket()
                    synchronized(lock) {
                        serverSocket = socket
                        boundPort = socket.localPort
                        activePort = boundPort
                        isRunning = true
                    }
                    synchronized(activeRegistryLock) {
                        activeServers[boundPort] = this@LocalWebServer
                    }
                    onStateChanged?.invoke(true, boundPort)
                    Log.i(tag, "Local Web Server started on port $boundPort")
                    while (isActive && isRunning) {
                        try {
                            val clientSocket = serverSocket?.accept() ?: break
                            launch {
                                handleClient(clientSocket)
                            }
                        } catch (e: Exception) {
                            if (!isRunning) break
                            Log.e(tag, "Accept error", e)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(tag, "Local Web Server unavailable on port $port: ${e.message}")
                } finally {
                    synchronized(activeRegistryLock) {
                        if (activeServers[boundPort] === this@LocalWebServer) {
                            activeServers.remove(boundPort)
                        }
                    }
                    synchronized(lock) {
                        runCatching { serverSocket?.close() }
                        serverSocket = null
                        isRunning = false
                    }
                    onStateChanged?.invoke(false, activePort)
                }
            }
        }
    }

    fun stop() {
        val jobToCancel: Job?
        val socketToClose: ServerSocket?
        val clientsToClose: List<Socket>
        val boundPort: Int
        synchronized(lock) {
            isRunning = false
            socketToClose = serverSocket
            serverSocket = null
            clientsToClose = activeClientSockets.toList()
            activeClientSockets.clear()
            jobToCancel = serverJob
            serverJob = null
            boundPort = activePort
        }
        synchronized(activeRegistryLock) {
            if (activeServers[boundPort] === this) {
                activeServers.remove(boundPort)
            }
        }
        runCatching { socketToClose?.close() }
        clientsToClose.forEach { client -> runCatching { client.close() } }
        jobToCancel?.cancel()
        scope.coroutineContext[Job]?.cancelChildren()
        onStateChanged?.invoke(false, boundPort)
    }

    private fun handleClient(socket: Socket) {
        synchronized(lock) {
            if (!isRunning) {
                runCatching { socket.close() }
                return
            }
            activeClientSockets.add(socket)
        }
        try {
            socket.use { s ->
            try {
                s.soTimeout = 8000
                val input = BufferedInputStream(s.getInputStream())
                val firstLine = readAsciiLine(input) ?: return
                val parts = firstLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase(Locale.ROOT)
                val rawTarget = parts[1]
                val path = rawTarget.substringBefore("?")
                val rawQuery = rawTarget.substringAfter("?", "")

                var contentLength = 0
                val headers = mutableMapOf<String, String>()
                var line = readAsciiLine(input)
                while (!line.isNullOrEmpty()) {
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val key = line.substring(0, colon).trim().lowercase(Locale.ROOT)
                        val value = line.substring(colon + 1).trim()
                        headers[key] = value
                        if (key == "content-length") {
                            contentLength = value.toIntOrNull() ?: 0
                        }
                    }
                    line = readAsciiLine(input)
                }

                val body = if (contentLength > 0) {
                    val safeLen = minOf(contentLength, 2 * 1024 * 1024)
                    val buffer = ByteArray(safeLen)
                    var readTotal = 0
                    while (readTotal < safeLen) {
                        val r = input.read(buffer, readTotal, safeLen - readTotal)
                        if (r <= 0) break
                        readTotal += r
                    }
                    String(buffer, 0, readTotal, StandardCharsets.UTF_8)
                } else ""

                val output = s.getOutputStream()
                val originHeader = headers["origin"]
                val hostHeader = headers["host"]
                val allowedOrigin = resolveAllowedOrigin(originHeader, hostHeader)

                if (!originHeader.isNullOrBlank() && allowedOrigin == null) {
                    sendJsonError(
                        output,
                        statusCode = "403 Forbidden",
                        message = "Niedozwolone żądanie cross-origin (Origin odrzucony).",
                        allowedOrigin = null
                    )
                    return
                }

                if (method == "OPTIONS") {
                    sendCorsResponse(output, allowedOrigin)
                    return
                }

                val requiresAuth = isProtectedPath(method, path)
                if (requiresAuth && !isAuthorizedRequest(headers["authorization"], rawQuery)) {
                    sendJsonError(
                        output,
                        statusCode = "401 Unauthorized",
                        message = "Wymagana autoryzacja tokenem sesji Control Tower (Bearer lub parametr token).",
                        allowedOrigin = allowedOrigin
                    )
                    return
                }

                if (method == "POST") {
                    when (path) {
                        "/api/update_status" -> {
                            val json = parseJsonObjectOrNull(body)
                            if (json == null) {
                                sendJsonError(output, "400 Bad Request", "Nieprawidłowy payload JSON.", allowedOrigin)
                                return
                            }
                            val id = json.optString("id")
                            val status = json.optString("status")
                            val dest = json.optString("dest")
                            if (id.isNotBlank()) onUpdateStatus?.invoke(id, status, dest)
                            sendResponse(output, "application/json; charset=utf-8", """{"status":"ok"}""".toByteArray(StandardCharsets.UTF_8), allowedOrigin = allowedOrigin)
                            return
                        }
                        "/api/bulk_update" -> {
                            val json = parseJsonObjectOrNull(body)
                            if (json == null) {
                                sendJsonError(output, "400 Bad Request", "Nieprawidłowy payload JSON.", allowedOrigin)
                                return
                            }
                            val ids = json.optJSONArray("ids")
                            val status = json.optString("status")
                            val dest = json.optString("dest")
                            if (ids != null) {
                                for (i in 0 until ids.length()) {
                                    val id = ids.optString(i)
                                    if (id.isNotBlank()) onUpdateStatus?.invoke(id, status, dest)
                                }
                            }
                            sendResponse(output, "application/json; charset=utf-8", """{"status":"ok"}""".toByteArray(StandardCharsets.UTF_8), allowedOrigin = allowedOrigin)
                            return
                        }
                        "/api/delete" -> {
                            if (!isAdminProvider()) {
                                sendJsonError(output, "403 Forbidden", "Usuwanie przesyłek wymaga uprawnień administratora.", allowedOrigin)
                                return
                            }
                            val json = parseJsonObjectOrNull(body)
                            if (json == null) {
                                sendJsonError(output, "400 Bad Request", "Nieprawidłowy payload JSON.", allowedOrigin)
                                return
                            }
                            val id = json.optString("id")
                            if (id.isNotBlank()) onDeletePackage?.invoke(id)
                            sendResponse(output, "application/json; charset=utf-8", """{"status":"ok"}""".toByteArray(StandardCharsets.UTF_8), allowedOrigin = allowedOrigin)
                            return
                        }
                        "/api/bulk_delete" -> {
                            if (!isAdminProvider()) {
                                sendJsonError(output, "403 Forbidden", "Masowe usuwanie przesyłek wymaga uprawnień administratora.", allowedOrigin)
                                return
                            }
                            val json = parseJsonObjectOrNull(body)
                            if (json == null) {
                                sendJsonError(output, "400 Bad Request", "Nieprawidłowy payload JSON.", allowedOrigin)
                                return
                            }
                            val ids = json.optJSONArray("ids")
                            if (ids != null) {
                                for (i in 0 until ids.length()) {
                                    val id = ids.optString(i)
                                    if (id.isNotBlank()) onDeletePackage?.invoke(id)
                                }
                            }
                            sendResponse(output, "application/json; charset=utf-8", """{"status":"ok"}""".toByteArray(StandardCharsets.UTF_8), allowedOrigin = allowedOrigin)
                            return
                        }
                        "/api/add" -> {
                            val json = parseJsonObjectOrNull(body)
                            if (json == null) {
                                sendJsonError(output, "400 Bad Request", "Nieprawidłowy payload JSON.", allowedOrigin)
                                return
                            }
                            val awb = json.optString("awb")
                            val colli = json.optSafeInt("colli", 1)
                            val weight = json.optSafeDouble("weight", 0.0)
                            val rawDest = json.optString("dest").ifBlank { "PATON" }
                            val dest = AwbValidator.normalizeSectorName(rawDest)
                            val status = AwbValidator.normalizePackageStatus(json.optString("status"))
                            if (awb.isNotBlank()) onAddPackage?.invoke(awb, colli, weight, dest, status)
                            sendResponse(output, "application/json; charset=utf-8", """{"status":"ok"}""".toByteArray(StandardCharsets.UTF_8), allowedOrigin = allowedOrigin)
                            return
                        }
                        "/api/bulk_add" -> {
                            val json = parseJsonObjectOrNull(body)
                            if (json == null) {
                                sendJsonError(output, "400 Bad Request", "Nieprawidłowy payload JSON.", allowedOrigin)
                                return
                            }
                            val items = json.optJSONArray("items")
                            if (items != null) {
                                for (i in 0 until items.length()) {
                                    val obj = items.optJSONObject(i) ?: continue
                                    val awb = obj.optString("awb")
                                    val colli = obj.optSafeInt("colli", 1)
                                    val weight = obj.optSafeDouble("weight", 0.0)
                                    val rawDest = obj.optString("dest", "PATON").ifBlank { "PATON" }
                                    val dest = AwbValidator.normalizeSectorName(rawDest)
                                    val status = AwbValidator.normalizePackageStatus(obj.optString("status", "OCZEKIWANIE"))
                                    if (awb.isNotBlank()) onAddPackage?.invoke(awb, colli, weight, dest, status)
                                }
                            }
                            sendResponse(output, "application/json; charset=utf-8", """{"status":"ok"}""".toByteArray(StandardCharsets.UTF_8), allowedOrigin = allowedOrigin)
                            return
                        }
                        "/api/gate/action" -> {
                            val json = parseJsonObjectOrNull(body)
                            if (json == null) {
                                sendJsonError(output, "400 Bad Request", "Nieprawidłowy payload JSON.", allowedOrigin)
                                return
                            }
                            val action = json.optString("action")
                            val payloadObj = json.optJSONObject("payload")?.toString() ?: body.ifBlank { "{}" }
                            val result = onGateAction?.invoke(action, payloadObj)
                                ?: (503 to """{"ok":false,"message":"Moduł Gate nie jest podpięty do serwera."}""")
                            sendResponse(
                                output,
                                "application/json; charset=utf-8",
                                result.second.toByteArray(StandardCharsets.UTF_8),
                                statusCode = mapHttpStatus(result.first),
                                allowedOrigin = allowedOrigin
                            )
                            return
                        }
                        "/api/t1/action" -> {
                            val json = parseJsonObjectOrNull(body)
                            if (json == null) {
                                sendJsonError(output, "400 Bad Request", "Nieprawidłowy payload JSON.", allowedOrigin)
                                return
                            }
                            val action = json.optString("action")
                            val payloadObj = json.optJSONObject("payload")?.toString() ?: body.ifBlank { "{}" }
                            val result = onT1Action?.invoke(action, payloadObj)
                                ?: (503 to """{"ok":false,"message":"Moduł T1/MRN nie jest podpięty do serwera."}""")
                            sendResponse(
                                output,
                                "application/json; charset=utf-8",
                                result.second.toByteArray(StandardCharsets.UTF_8),
                                statusCode = mapHttpStatus(result.first),
                                allowedOrigin = allowedOrigin
                            )
                            return
                        }
                    }
                }

                when (path) {
                    "/", "/index.html", "/admin_panel.html" -> {
                        val html = getHtmlContent()
                        sendResponse(output, "text/html; charset=utf-8", html.toByteArray(StandardCharsets.UTF_8), allowedOrigin = allowedOrigin)
                    }
                    "/api/packages" -> {
                        val json = packagesJsonProvider()
                        sendResponse(output, "application/json; charset=utf-8", json.toByteArray(StandardCharsets.UTF_8), allowedOrigin = allowedOrigin)
                    }
                    "/api/logs" -> {
                        val json = logsJsonProvider()
                        sendResponse(output, "application/json; charset=utf-8", json.toByteArray(StandardCharsets.UTF_8), allowedOrigin = allowedOrigin)
                    }
                    "/api/gate/state" -> {
                        val json = gateStateJsonProvider?.invoke() ?: """{"deliveries":[],"units":[],"dispatches":[],"transports":[],"photos":[],"audit":[],"reopenHistory":[]}"""
                        sendResponse(output, "application/json; charset=utf-8", json.toByteArray(StandardCharsets.UTF_8), allowedOrigin = allowedOrigin)
                    }
                    "/api/gate/photo" -> {
                        val photoId = parseQueryParam(rawQuery, "id").orEmpty()
                        val bytes = if (photoId.isNotBlank()) gatePhotoBytesProvider?.invoke(photoId) else null
                        if (bytes != null && bytes.isNotEmpty()) {
                            sendResponse(output, "image/jpeg", bytes, allowedOrigin = allowedOrigin)
                        } else {
                            sendResponse(
                                output,
                                "application/json; charset=utf-8",
                                """{"ok":false,"message":"Zdjęcie niedostępne"}""".toByteArray(StandardCharsets.UTF_8),
                                statusCode = "404 Not Found",
                                allowedOrigin = allowedOrigin
                            )
                        }
                    }
                    "/api/gate/export.csv" -> {
                        val csv = gateCsvProvider?.invoke() ?: ""
                        sendResponse(
                            output,
                            "text/csv; charset=utf-8",
                            csv.toByteArray(StandardCharsets.UTF_8),
                            extraHeaders = "Content-Disposition: attachment; filename=\"KapiKluska_Gate_CFS.csv\"\r\n",
                            allowedOrigin = allowedOrigin
                        )
                    }
                    "/api/t1" -> {
                        val json = t1StateJsonProvider?.invoke() ?: """{"records":[],"syncState":"OFFLINE","pendingCount":0}"""
                        sendResponse(output, "application/json; charset=utf-8", json.toByteArray(StandardCharsets.UTF_8), allowedOrigin = allowedOrigin)
                    }
                    "/api/status" -> {
                        val status = """{"status":"ok","app":"KapiKluska WMS Control Tower","port":$activePort,"gateSupported":true,"t1Supported":true,"authRequired":true}"""
                        sendResponse(output, "application/json; charset=utf-8", status.toByteArray(StandardCharsets.UTF_8), allowedOrigin = allowedOrigin)
                    }
                    "/audyt.pdf", "/api/audyt.pdf", "/audit.pdf" -> {
                        try {
                            val pdfBytes = getAuditPdfBytes()
                            sendResponse(
                                output,
                                "application/pdf",
                                pdfBytes,
                                extraHeaders = "Content-Disposition: attachment; filename=\"Audyt_Techniczny_KapiKluska_WMS.pdf\"\r\n",
                                allowedOrigin = allowedOrigin
                            )
                        } catch (e: Exception) {
                            Log.e(tag, "Failed to generate audit PDF", e)
                            sendResponse(
                                output,
                                "application/json; charset=utf-8",
                                """{"ok":false,"message":"Nie udało się wygenerować prawidłowego PDF audytu."}""".toByteArray(StandardCharsets.UTF_8),
                                statusCode = "500 Internal Server Error",
                                allowedOrigin = allowedOrigin
                            )
                        }
                    }
                    else -> {
                        if (path.startsWith("/vendor/")) {
                            val assetBytes = getVendorAssetBytes(path)
                            if (assetBytes != null) {
                                sendResponse(output, getMimeType(path), assetBytes, allowedOrigin = allowedOrigin)
                                return
                            }
                        }
                        val notFound = "<html><body><h1>404 Not Found</h1></body></html>"
                        sendResponse(output, "text/html; charset=utf-8", notFound.toByteArray(StandardCharsets.UTF_8), statusCode = "404 Not Found", allowedOrigin = allowedOrigin)
                    }
                }
            } catch (e: Exception) {
                Log.e(tag, "Client handle error", e)
            }
            }
        } finally {
            synchronized(lock) {
                activeClientSockets.remove(socket)
            }
        }
    }

    private fun isProtectedPath(method: String, path: String): Boolean {
        if (method == "POST") return true
        return path != "/" &&
            path != "/index.html" &&
            path != "/admin_panel.html" &&
            path != "/api/status" &&
            !path.startsWith("/vendor/")
    }

    private fun isAuthorizedRequest(authHeader: String?, rawQuery: String): Boolean {
        val bearer = authHeader
            ?.trim()
            ?.takeIf { it.startsWith("Bearer ", ignoreCase = true) }
            ?.substring(7)
            ?.trim()
        val candidate = bearer?.takeIf { it.isNotBlank() } ?: parseQueryParam(rawQuery, "token")?.trim()
        if (candidate.isNullOrBlank()) return false
        return MessageDigest.isEqual(
            candidate.toByteArray(StandardCharsets.UTF_8),
            sessionToken.toByteArray(StandardCharsets.UTF_8)
        )
    }

    private fun resolveAllowedOrigin(originHeader: String?, hostHeader: String?): String? {
        if (originHeader.isNullOrBlank()) return null
        val originUri = runCatching { URI(originHeader.trim()) }.getOrNull() ?: return null
        val scheme = originUri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "http" && scheme != "https") return null
        val originHost = originUri.host?.lowercase(Locale.ROOT)?.trim() ?: return null

        val requestHost = hostHeader?.substringBefore(":")?.lowercase(Locale.ROOT)?.trim()
        val localHosts = collectLocalHosts()
        val isLoopbackOrigin = originHost == "localhost" || originHost == "127.0.0.1" || originHost == "::1"
        val isSameDeviceOrigin = (!requestHost.isNullOrBlank() && originHost == requestHost) || localHosts.contains(originHost)
        if (!isLoopbackOrigin && !isSameDeviceOrigin) {
            return null
        }

        val originPort = if (originUri.port > 0) originUri.port else activePort
        val requestPort = hostHeader?.substringAfter(":", "")?.toIntOrNull()
        if (requestPort != null && originPort != requestPort && originUri.port > 0) {
            return null
        }
        return originHeader.trim()
    }

    private fun collectLocalHosts(): Set<String> {
        val hosts = mutableSetOf("localhost", "127.0.0.1")
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address) {
                        addr.hostAddress?.lowercase(Locale.ROOT)?.let { hosts.add(it) }
                    }
                }
            }
        }
        return hosts
    }

    private fun parseJsonObjectOrNull(raw: String): org.json.JSONObject? {
        if (raw.isBlank()) return null
        return runCatching { org.json.JSONObject(raw) }.getOrNull()
    }

    private fun mapHttpStatus(code: Int): String = when (code) {
        200 -> "200 OK"
        401 -> "401 Unauthorized"
        403 -> "403 Forbidden"
        404 -> "404 Not Found"
        503 -> "503 Service Unavailable"
        else -> "400 Bad Request"
    }

    private fun sendJsonError(
        output: OutputStream,
        statusCode: String,
        message: String,
        allowedOrigin: String?
    ) {
        val escaped = message.replace("\\", "\\\\").replace("\"", "\\\"")
        val payload = """{"ok":false,"message":"$escaped"}""".toByteArray(StandardCharsets.UTF_8)
        sendResponse(
            output = output,
            contentType = "application/json; charset=utf-8",
            body = payload,
            statusCode = statusCode,
            allowedOrigin = allowedOrigin
        )
    }

    private fun getAuditPdfBytes(): ByteArray {
        val file = com.example.util.AuditReportPdfGenerator.generateAuditReportPdf(context)
        check(file.exists() && file.length() > 500) { "Audit PDF was not written." }
        val bytes = file.readBytes()
        check(bytes.size >= 4 && bytes.copyOfRange(0, 4).decodeToString() == "%PDF") {
            "Audit generator returned an invalid PDF."
        }
        return bytes
    }

    private fun getHtmlContent(): String {
        return try {
            context.assets.open("admin_panel.html").bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        } catch (e: Exception) {
            "<html><body><h1>KapiKluska Control Tower</h1><p>Błąd odczytu zasobu admin_panel.html: ${e.message}</p></body></html>"
        }
    }

    private fun getVendorAssetBytes(requestPath: String): ByteArray? {
        val cleanPath = requestPath.removePrefix("/").trim()
        if (!cleanPath.startsWith("vendor/") || cleanPath.contains("..") || cleanPath.contains("\\")) {
            return null
        }
        return try {
            context.assets.open(cleanPath).use { it.readBytes() }
        } catch (_: Exception) {
            null
        }
    }

    private fun getMimeType(path: String): String = when {
        path.endsWith(".js", ignoreCase = true) -> "application/javascript; charset=utf-8"
        path.endsWith(".css", ignoreCase = true) -> "text/css; charset=utf-8"
        path.endsWith(".ttf", ignoreCase = true) -> "font/ttf"
        path.endsWith(".woff2", ignoreCase = true) -> "font/woff2"
        path.endsWith(".svg", ignoreCase = true) -> "image/svg+xml"
        path.endsWith(".json", ignoreCase = true) -> "application/json; charset=utf-8"
        else -> "application/octet-stream"
    }

    private fun sendCorsResponse(output: OutputStream, allowedOrigin: String?) {
        val originHeaderLine = if (!allowedOrigin.isNullOrBlank()) {
            "Access-Control-Allow-Origin: $allowedOrigin\r\nVary: Origin\r\n"
        } else {
            ""
        }
        val headers = "HTTP/1.1 204 No Content\r\n" +
                originHeaderLine +
                "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n" +
                "Access-Control-Allow-Headers: Content-Type, Authorization\r\n" +
                "Connection: close\r\n\r\n"
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        output.flush()
    }

    private fun sendResponse(
        output: OutputStream,
        contentType: String,
        body: ByteArray,
        statusCode: String = "200 OK",
        extraHeaders: String = "",
        allowedOrigin: String? = null
    ) {
        val originHeaderLine = if (!allowedOrigin.isNullOrBlank()) {
            "Access-Control-Allow-Origin: $allowedOrigin\r\nVary: Origin\r\n"
        } else {
            ""
        }
        val headers = "HTTP/1.1 $statusCode\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${body.size}\r\n" +
                originHeaderLine +
                extraHeaders +
                "Cache-Control: no-cache, no-store, must-revalidate\r\n" +
                "Connection: close\r\n\r\n"
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        output.write(body)
        output.flush()
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val baos = ByteArrayOutputStream(128)
        var b = input.read()
        if (b == -1) return null
        while (b != -1) {
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
            b = input.read()
        }
        return baos.toString(StandardCharsets.UTF_8.name())
    }

    private fun parseQueryParam(query: String, key: String): String? {
        if (query.isBlank()) return null
        return query.split("&").firstNotNullOfOrNull { pair ->
            val idx = pair.indexOf('=')
            val rawKey = if (idx >= 0) pair.substring(0, idx) else pair
            if (rawKey == key) {
                val rawVal = if (idx >= 0) pair.substring(idx + 1) else ""
                runCatching { java.net.URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
            } else {
                null
            }
        }
    }
}
