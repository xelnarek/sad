package com.example.service

import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.Locale
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class ImapConfig(
    val host: String = "imap.gmail.com",
    val port: Int = 993,
    val user: String = "",
    val pass: String = "",
    val subjectFilter: String = "",
    val maxEmailsToFetch: Int = 15,
    val markAsRead: Boolean = false
)

data class FetchedEmail(
    val id: String,
    val subject: String,
    val from: String,
    val date: String,
    val content: String
)

object ImapMailService {
    private const val TAG = "ImapMailService"

    private data class ImapConnection(
        val socket: SSLSocket,
        val input: BufferedInputStream,
        val output: OutputStream,
        val greeting: String
    )

    private fun readLineFromStream(input: java.io.InputStream): String? {
        val baos = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (baos.size() == 0) null else baos.toString(StandardCharsets.ISO_8859_1.name())
            }
            if (b == '\n'.code) {
                break
            }
            if (b != '\r'.code) {
                baos.write(b)
            }
        }
        return baos.toString(StandardCharsets.ISO_8859_1.name())
    }

    private fun readExactBytes(input: java.io.InputStream, byteCount: Int): ByteArray {
        val capped = byteCount.coerceIn(0, 16 * 1024 * 1024)
        val out = ByteArrayOutputStream(capped)
        val buffer = ByteArray(8192)
        var remaining = capped
        while (remaining > 0) {
            val read = input.read(buffer, 0, minOf(buffer.size, remaining))
            if (read <= 0) break
            out.write(buffer, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }

    internal fun readImapResponseUntilTag(input: java.io.InputStream, tag: String): List<String> {
        val lines = mutableListOf<String>()
        val literalSuffixRegex = Regex("\\{(\\d+)\\+?\\}\\s*$")
        while (true) {
            val line = readLineFromStream(input) ?: break
            lines.add(line)
            val literalMatch = literalSuffixRegex.find(line)
            if (literalMatch != null) {
                val byteCount = literalMatch.groupValues[1].toIntOrNull() ?: 0
                if (byteCount > 0) {
                    val literalBytes = readExactBytes(input, byteCount)
                    val literalStream = java.io.ByteArrayInputStream(literalBytes)
                    while (true) {
                        val literalLine = readLineFromStream(literalStream) ?: break
                        lines.add(literalLine)
                    }
                }
                continue
            }
            if (line.startsWith("$tag OK") || line.startsWith("$tag NO") || line.startsWith("$tag BAD")) {
                break
            }
        }
        return lines
    }

    private fun sendCommand(output: OutputStream, cmd: String) {
        output.write(cmd.toByteArray(StandardCharsets.UTF_8))
        output.flush()
    }

    private fun escapeImapString(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")

    private fun openImapConnection(
        host: String,
        port: Int,
        bufferSize: Int,
        nextTag: () -> String
    ): ImapConnection {
        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
        if (port == 143) {
            val plain = java.net.Socket()
            try {
                plain.connect(InetSocketAddress(host, port), 15000)
                plain.soTimeout = 15000
                val plainInput = BufferedInputStream(plain.inputStream, bufferSize)
                val plainOutput = plain.outputStream
                val greeting = readLineFromStream(plainInput).orEmpty()
                if (!greeting.startsWith("* OK")) {
                    throw IllegalStateException("Serwer IMAP nie odpowiedział poprawnie: $greeting")
                }
                val startTlsTag = nextTag()
                sendCommand(plainOutput, "$startTlsTag STARTTLS\r\n")
                val tlsResp = readImapResponseUntilTag(plainInput, startTlsTag)
                val tlsStatus = tlsResp.lastOrNull().orEmpty()
                if (!tlsStatus.startsWith("$startTlsTag OK")) {
                    throw IllegalStateException("Serwer IMAP (port 143) odrzucił szyfrowanie STARTTLS: $tlsStatus")
                }
                val upgraded = factory.createSocket(plain, host, port, true) as SSLSocket
                upgraded.soTimeout = 15000
                upgraded.startHandshake()
                return ImapConnection(
                    socket = upgraded,
                    input = BufferedInputStream(upgraded.inputStream, bufferSize),
                    output = upgraded.outputStream,
                    greeting = greeting
                )
            } catch (t: Throwable) {
                runCatching { plain.close() }
                throw t
            }
        }

        val socket = factory.createSocket() as SSLSocket
        try {
            socket.connect(InetSocketAddress(host, port), 15000)
            socket.soTimeout = 15000
            socket.startHandshake()
            val input = BufferedInputStream(socket.inputStream, bufferSize)
            val greeting = readLineFromStream(input).orEmpty()
            return ImapConnection(
                socket = socket,
                input = input,
                output = socket.outputStream,
                greeting = greeting
            )
        } catch (t: Throwable) {
            runCatching { socket.close() }
            throw t
        }
    }

    suspend fun testConnection(config: ImapConfig): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (config.user.isBlank() || config.pass.isBlank()) {
            return@withContext false to "Wpisz login/e-mail i hasło do skrzynki."
        }
        var socket: SSLSocket? = null
        try {
            var tagCounter = 1
            val nextTag = { "A${tagCounter++}" }
            val safePort = config.port.takeIf { it in 1..65535 } ?: 993
            val conn = openImapConnection(config.host.trim(), safePort, 16384, nextTag)
            socket = conn.socket
            val input = conn.input
            val output = conn.output

            val greeting = conn.greeting
            if (!greeting.startsWith("* OK")) {
                return@withContext false to "Serwer IMAP nie odpowiedział poprawnie: $greeting"
            }

            val loginTag = nextTag()
            val loginCmd = "$loginTag LOGIN \"${escapeImapString(config.user.trim())}\" \"${escapeImapString(config.pass)}\"\r\n"
            sendCommand(output, loginCmd)
            val loginResp = readImapResponseUntilTag(input, loginTag)
            val okLine = loginResp.lastOrNull().orEmpty()

            if (okLine.startsWith("$loginTag OK")) {
                val logoutTag = nextTag()
                runCatching { sendCommand(output, "$logoutTag LOGOUT\r\n") }
                return@withContext true to "Połączono ze skrzynką ${config.user.trim()}!"
            }

            val joined = loginResp.joinToString(" ")
            val friendly = if (
                joined.contains("Application-specific password", ignoreCase = true) ||
                joined.contains("Invalid credentials", ignoreCase = true) ||
                joined.contains("AUTHENTICATIONFAILED", ignoreCase = true)
            ) {
                "Błąd logowania. Dla Gmail użyj Hasła do Aplikacji (App Password) z Google Security."
            } else {
                "Błąd IMAP: ${okLine.ifBlank { joined }}"
            }
            false to friendly
        } catch (e: Exception) {
            Log.e(TAG, "IMAP test error", e)
            false to "Błąd połączenia z ${config.host}:${config.port} (${e.localizedMessage ?: e.message})"
        } finally {
            runCatching { socket?.close() }
        }
    }

    suspend fun fetchRecentEmails(config: ImapConfig): Result<List<FetchedEmail>> = withContext(Dispatchers.IO) {
        if (config.host.isBlank() || config.user.isBlank() || config.pass.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Brak skonfigurowanych danych poczty IMAP."))
        }
        var socket: SSLSocket? = null
        try {
            var tagCounter = 1
            val nextTag = { "A${tagCounter++}" }
            val safePort = config.port.takeIf { it in 1..65535 } ?: 993
            val conn = openImapConnection(config.host.trim(), safePort, 32768, nextTag)
            socket = conn.socket
            val input = conn.input
            val output = conn.output

            val greeting = conn.greeting
            if (!greeting.startsWith("* OK")) {
                return@withContext Result.failure(IllegalStateException("Nieoczekiwana odpowiedź IMAP: $greeting"))
            }

            val loginTag = nextTag()
            sendCommand(output, "$loginTag LOGIN \"${escapeImapString(config.user.trim())}\" \"${escapeImapString(config.pass)}\"\r\n")
            val loginResp = readImapResponseUntilTag(input, loginTag)
            val loginStatus = loginResp.lastOrNull().orEmpty()
            if (!loginStatus.startsWith("$loginTag OK")) {
                return@withContext Result.failure(IllegalStateException("Nieudane logowanie IMAP: $loginStatus"))
            }

            val selectTag = nextTag()
            sendCommand(output, "$selectTag SELECT INBOX\r\n")
            val selectResp = readImapResponseUntilTag(input, selectTag)
            if (!selectResp.lastOrNull().orEmpty().startsWith("$selectTag OK")) {
                return@withContext Result.failure(IllegalStateException("Nie udało się otworzyć INBOX."))
            }

            val unseenTag = nextTag()
            sendCommand(output, "$unseenTag SEARCH UNSEEN\r\n")
            val unseenResp = readImapResponseUntilTag(input, unseenTag)
            val unseenIds = extractSearchIds(unseenResp)

            val candidateIds = if (unseenIds.isNotEmpty()) {
                unseenIds
            } else {
                val allTag = nextTag()
                sendCommand(output, "$allTag SEARCH ALL\r\n")
                val allResp = readImapResponseUntilTag(input, allTag)
                extractSearchIds(allResp)
            }

            val selectedIds = candidateIds.takeLast(config.maxEmailsToFetch.coerceIn(1, 50)).reversed()
            val results = mutableListOf<FetchedEmail>()
            val filter = config.subjectFilter.trim()

            for (msgId in selectedIds) {
                val fetchTag = nextTag()
                val section = if (config.markAsRead) "BODY[]" else "BODY.PEEK[]"
                sendCommand(output, "$fetchTag FETCH $msgId $section\r\n")
                val rawLines = readImapResponseUntilTag(input, fetchTag)
                val bodyLines = if (rawLines.isNotEmpty() && rawLines.first().startsWith("* ")) {
                    val trimmed = rawLines.drop(1)
                    if (trimmed.isNotEmpty() && trimmed.last().startsWith("$fetchTag ")) trimmed.dropLast(1) else trimmed
                } else rawLines

                val cleanedLines = if (bodyLines.lastOrNull()?.trim() == ")") bodyLines.dropLast(1) else bodyLines
                val email = parseRawEmailLines(msgId, cleanedLines)
                if (filter.isBlank() ||
                    email.subject.contains(filter, ignoreCase = true) ||
                    email.content.contains(filter, ignoreCase = true) ||
                    email.from.contains(filter, ignoreCase = true)
                ) {
                    results.add(email)
                }
            }

            val logoutTag = nextTag()
            runCatching { sendCommand(output, "$logoutTag LOGOUT\r\n") }
            Result.success(results)
        } catch (e: Exception) {
            Log.e(TAG, "IMAP fetch error", e)
            Result.failure(e)
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun extractSearchIds(lines: List<String>): List<String> {
        val ids = mutableListOf<String>()
        for (line in lines) {
            if (line.startsWith("* SEARCH")) {
                val tokens = line.removePrefix("* SEARCH").trim().split(Regex("\\s+"))
                tokens.filter { it.isNotBlank() && it.all(Char::isDigit) }.forEach { ids.add(it) }
            }
        }
        return ids
    }

    internal fun parseRawEmailLines(id: String, rawLines: List<String>): FetchedEmail {
        val unfoldedHeaders = mutableListOf<String>()
        val bodyLines = mutableListOf<String>()
        var inHeaders = true

        for (line in rawLines) {
            if (inHeaders) {
                if (line.isBlank()) {
                    inHeaders = false
                } else if ((line.startsWith(" ") || line.startsWith("\t")) && unfoldedHeaders.isNotEmpty()) {
                    val last = unfoldedHeaders.removeAt(unfoldedHeaders.lastIndex)
                    unfoldedHeaders.add("$last ${line.trim()}")
                } else {
                    unfoldedHeaders.add(line)
                }
            } else {
                bodyLines.add(line)
            }
        }

        var subject = ""
        var from = ""
        var date = ""
        var contentType = "text/plain"
        var transferEncoding = ""

        for (h in unfoldedHeaders) {
            val colon = h.indexOf(':')
            if (colon <= 0) continue
            val name = h.substring(0, colon).trim().uppercase(Locale.getDefault())
            val value = h.substring(colon + 1).trim()
            when (name) {
                "SUBJECT" -> subject = decodeMimeHeader(value)
                "FROM" -> from = decodeMimeHeader(value)
                "DATE" -> date = value
                "CONTENT-TYPE" -> contentType = value
                "CONTENT-TRANSFER-ENCODING" -> transferEncoding = value.lowercase(Locale.getDefault())
            }
        }

        val parsedContent = parseMimeBody(bodyLines, contentType, transferEncoding)
        return FetchedEmail(
            id = id,
            subject = subject.ifBlank { "Awizacja paczek" },
            from = from,
            date = date,
            content = parsedContent
        )
    }

    private fun parseMimeBody(lines: List<String>, contentType: String, transferEncoding: String): String {
        val boundary = extractBoundary(contentType)
        if (!boundary.isNullOrBlank()) {
            return parseMultipart(lines, boundary)
        }
        val charset = extractCharset(contentType)
        val raw = lines.joinToString("\n")
        val decoded = decodePartContent(raw, transferEncoding, charset)
        return if (contentType.contains("text/html", ignoreCase = true)) {
            convertHtmlToStructuredText(decoded)
        } else {
            decoded
        }
    }

    private fun parseMultipart(lines: List<String>, boundary: String): String {
        val parts = mutableListOf<List<String>>()
        var current = mutableListOf<String>()
        var collecting = false
        val startMarker = "--$boundary"
        val endMarker = "--$boundary--"

        for (line in lines) {
            val trimmed = line.trimEnd()
            if (trimmed == endMarker) {
                if (collecting && current.isNotEmpty()) parts.add(current)
                break
            }
            if (trimmed == startMarker) {
                if (collecting && current.isNotEmpty()) parts.add(current)
                current = mutableListOf()
                collecting = true
                continue
            }
            if (collecting) {
                current.add(line)
            }
        }

        val sb = StringBuilder()
        for (partLines in parts) {
            val headers = mutableListOf<String>()
            val body = mutableListOf<String>()
            var inHdr = true
            for (l in partLines) {
                if (inHdr) {
                    if (l.isBlank()) {
                        inHdr = false
                    } else if ((l.startsWith(" ") || l.startsWith("\t")) && headers.isNotEmpty()) {
                        val last = headers.removeAt(headers.lastIndex)
                        headers.add("$last ${l.trim()}")
                    } else {
                        headers.add(l)
                    }
                } else {
                    body.add(l)
                }
            }

            var partCt = "text/plain"
            var partEnc = ""
            var partDisp = ""
            for (h in headers) {
                val c = h.indexOf(':')
                if (c <= 0) continue
                val name = h.substring(0, c).trim().uppercase(Locale.getDefault())
                val valStr = h.substring(c + 1).trim()
                when (name) {
                    "CONTENT-TYPE" -> partCt = valStr
                    "CONTENT-TRANSFER-ENCODING" -> partEnc = valStr.lowercase(Locale.getDefault())
                    "CONTENT-DISPOSITION" -> partDisp = valStr
                }
            }

            val nestedBoundary = extractBoundary(partCt)
            if (!nestedBoundary.isNullOrBlank()) {
                val nested = parseMultipart(body, nestedBoundary)
                if (nested.isNotBlank()) sb.append(nested).append("\n")
                continue
            }

            val lowerCt = partCt.lowercase(Locale.getDefault())
            val isTextLike = lowerCt.contains("text/plain") ||
                lowerCt.contains("text/html") ||
                lowerCt.contains("text/csv") ||
                lowerCt.contains("text/tab-separated-values") ||
                lowerCt.contains("application/csv")

            val filename = extractFilename(partDisp).ifBlank { extractFilename(partCt) }
            if (isTextLike) {
                val decoded = decodePartContent(body.joinToString("\n"), partEnc, extractCharset(partCt))
                val text = if (lowerCt.contains("text/html")) convertHtmlToStructuredText(decoded) else decoded
                if (filename.isNotBlank()) {
                    sb.append("[ZAŁĄCZNIK: $filename]\n")
                }
                if (text.isNotBlank()) {
                    sb.append(text).append("\n")
                }
            } else if (filename.isNotBlank()) {
                sb.append("[ZAŁĄCZNIK: $filename]\n")
            }
        }
        return sb.toString().trim()
    }

    private fun extractBoundary(contentType: String): String? {
        val regex = Regex("boundary=[\"']?([^\"';\\s]+)[\"']?", RegexOption.IGNORE_CASE)
        return regex.find(contentType)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun extractCharset(contentType: String): Charset {
        val regex = Regex("charset=[\"']?([^\"';\\s]+)[\"']?", RegexOption.IGNORE_CASE)
        val name = regex.find(contentType)?.groupValues?.getOrNull(1)?.trim()
        return if (!name.isNullOrBlank()) {
            runCatching { Charset.forName(name) }.getOrDefault(StandardCharsets.UTF_8)
        } else {
            StandardCharsets.UTF_8
        }
    }

    private fun extractFilename(headerVal: String): String {
        val regex = Regex("(?:name|filename)=[\"']?([^\"';]+)[\"']?", RegexOption.IGNORE_CASE)
        val raw = regex.find(headerVal)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        return if (raw.isNotBlank()) decodeMimeHeader(raw) else ""
    }

    private fun decodePartContent(raw: String, encoding: String, charset: Charset): String {
        return when {
            encoding.contains("base64", ignoreCase = true) -> {
                runCatching {
                    val sanitized = Regex("[^A-Za-z0-9+/=]").replace(raw, "")
                    val bytes = Base64.decode(sanitized, Base64.DEFAULT)
                    String(bytes, charset)
                }.getOrDefault(raw)
            }
            encoding.contains("quoted-printable", ignoreCase = true) -> {
                decodeQuotedPrintable(raw, charset)
            }
            else -> {
                runCatching {
                    String(raw.toByteArray(StandardCharsets.ISO_8859_1), charset)
                }.getOrDefault(raw)
            }
        }
    }

    private fun decodeQuotedPrintable(input: String, charset: Charset = StandardCharsets.UTF_8): String {
        val out = ByteArrayOutputStream()
        val bytes = input.toByteArray(StandardCharsets.ISO_8859_1)
        var i = 0
        while (i < bytes.size) {
            val b = bytes[i].toInt() and 0xFF
            if (b == '='.code) {
                if (i + 1 < bytes.size && (bytes[i + 1].toInt() and 0xFF) == '\r'.code &&
                    i + 2 < bytes.size && (bytes[i + 2].toInt() and 0xFF) == '\n'.code
                ) {
                    i += 3
                    continue
                }
                if (i + 1 < bytes.size && (bytes[i + 1].toInt() and 0xFF) == '\n'.code) {
                    i += 2
                    continue
                }
                if (i + 2 < bytes.size) {
                    val hex = String(byteArrayOf(bytes[i + 1], bytes[i + 2]), StandardCharsets.US_ASCII)
                    val parsed = hex.toIntOrNull(16)
                    if (parsed != null) {
                        out.write(parsed)
                        i += 3
                        continue
                    }
                }
            }
            out.write(b)
            i++
        }
        return runCatching { out.toString(charset.name()) }.getOrDefault(input)
    }

    internal fun decodeMimeHeader(raw: String): String {
        val adjacentWordRegex = Regex("(?<=\\?=)\\s+(?==\\?[^?]+\\?[BQ]\\?[^?]*\\?=)", RegexOption.IGNORE_CASE)
        val collapsed = adjacentWordRegex.replace(raw, "")
        val regex = Regex("=\\?([^?]+)\\?([BQ])\\?([^?]*)\\?=", RegexOption.IGNORE_CASE)
        return regex.replace(collapsed) { match ->
            val charsetName = match.groupValues[1]
            val enc = match.groupValues[2].uppercase(Locale.getDefault())
            val payload = match.groupValues[3]
            val cs = runCatching { Charset.forName(charsetName) }.getOrDefault(StandardCharsets.UTF_8)
            runCatching {
                when (enc) {
                    "B" -> String(Base64.decode(payload, Base64.DEFAULT), cs)
                    "Q" -> decodeQuotedPrintable(payload.replace('_', ' '), cs)
                    else -> match.value
                }
            }.getOrDefault(match.value)
        }
    }

    fun convertHtmlToStructuredText(html: String): String {
        var text = html
            .replace(Regex("(?is)<style.*?>.*?</style>"), "")
            .replace(Regex("(?is)<script.*?>.*?</script>"), "")
            .replace(Regex("(?i)</tr\\s*>"), "\n")
            .replace(Regex("(?i)</p\\s*>"), "\n")
            .replace(Regex("(?i)</div\\s*>"), "\n")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</td\\s*>"), " ")
            .replace(Regex("(?i)</th\\s*>"), " ")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&#160;", " ")
        text = Regex("&#(\\d+);").replace(text) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
        }
        text = Regex("&#x([0-9a-fA-F]+);").replace(text) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
        }
        return text.lines().joinToString("\n") { it.trim() }.trim()
    }
}
