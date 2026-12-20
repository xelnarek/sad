package com.example.util

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

object FileImportHelper {
    private val xmlGarbageTokens = listOf(
        "[Content_Types].xml",
        "<worksheet",
        "<sst",
        "schemas.openxmlformats.org",
        "schemas.microsoft.com/office",
        "<Workbook",
        "PK\u0003\u0004"
    )

    fun isXmlGarbage(text: String): Boolean {
        val sample = text.take(4096)
        if (sample.isBlank()) return false
        if (xmlGarbageTokens.any { sample.contains(it, ignoreCase = true) }) return true
        val xmlTagCount = Regex("<[a-zA-Z:/_-]+[^>]*>").findAll(sample).count()
        return xmlTagCount >= 8 && (sample.contains("<?xml", ignoreCase = true) || sample.contains("xmlns=", ignoreCase = true))
    }

    fun readStreamToText(inputStream: InputStream): String {
        val buffered = BufferedInputStream(inputStream)
        buffered.mark(8)
        val header = ByteArray(4)
        val readCount = buffered.read(header)
        buffered.reset()

        val isZipArchive = readCount >= 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()

        if (isZipArchive) {
            return parseXlsxZip(buffered)
        }

        val rawBytes = buffered.readBytes()
        val utf8 = rawBytes.toString(StandardCharsets.UTF_8)
        if (isXmlGarbage(utf8)) {
            return ""
        }
        return utf8.replace("\uFEFF", "")
    }

    fun parseXlsxZip(inputStream: InputStream): String {
        val sharedStrings = mutableListOf<String>()
        val sheetBytes = mutableListOf<Pair<String, ByteArray>>()
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }

        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name.lowercase()
                if (!entry.isDirectory) {
                    when {
                        name == "xl/sharedstrings.xml" -> {
                            val bytes = zip.readBytes()
                            parseSharedStringsXml(ByteArrayInputStream(bytes), sharedStrings, factory)
                        }
                        name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml") -> {
                            sheetBytes.add(name to zip.readBytes())
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val lines = mutableListOf<String>()
        sheetBytes
            .sortedBy { it.first }
            .forEach { (_, bytes) ->
                parseSheetXml(ByteArrayInputStream(bytes), sharedStrings, lines, factory)
            }
        return lines.joinToString("\n")
    }

    private fun parseSharedStringsXml(
        stream: InputStream,
        sharedStrings: MutableList<String>,
        factory: XmlPullParserFactory
    ) {
        val parser = factory.newPullParser()
        parser.setInput(stream, "UTF-8")
        var inSi = false
        var inText = false
        val current = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name?.substringAfter(':')
                    if (tag == "si") {
                        inSi = true
                        current.setLength(0)
                    } else if (inSi && tag == "t") {
                        inText = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inSi && inText) {
                        current.append(parser.text ?: "")
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name?.substringAfter(':')
                    if (tag == "t") {
                        inText = false
                    } else if (tag == "si") {
                        sharedStrings.add(current.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
    }

    private fun parseSheetXml(
        stream: InputStream,
        sharedStrings: List<String>,
        outLines: MutableList<String>,
        factory: XmlPullParserFactory
    ) {
        val parser = factory.newPullParser()
        parser.setInput(stream, "UTF-8")
        var inRow = false
        var currentRow = mutableListOf<String>()
        var currentCellType: String? = null
        var inValue = false
        var inInlineText = false
        val cellText = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name?.substringAfter(':')
                    when (tag) {
                        "row" -> {
                            inRow = true
                            currentRow = mutableListOf()
                        }
                        "c" -> {
                            currentCellType = parser.getAttributeValue(null, "t")
                            cellText.setLength(0)
                        }
                        "v" -> {
                            inValue = true
                            cellText.setLength(0)
                        }
                        "t" -> {
                            if (inRow) {
                                inInlineText = true
                            }
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inValue || inInlineText) {
                        cellText.append(parser.text ?: "")
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name?.substringAfter(':')
                    when (tag) {
                        "v" -> inValue = false
                        "t" -> inInlineText = false
                        "c" -> {
                            val rawVal = cellText.toString().trim()
                            val resolved = if (currentCellType == "s") {
                                val idx = rawVal.toIntOrNull()
                                if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else rawVal
                            } else {
                                rawVal
                            }
                            if (resolved.isNotBlank()) {
                                currentRow.add(resolved.replace('\n', ' ').trim())
                            }
                            currentCellType = null
                        }
                        "row" -> {
                            if (currentRow.isNotEmpty()) {
                                outLines.add(currentRow.joinToString("\t"))
                            }
                            inRow = false
                        }
                    }
                }
            }
            event = parser.next()
        }
    }
}
