package com.example.data.engine

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

data class ParsedTextDocument(
    val editableContent: String,
    val plainText: String,
    val pageEstimate: Int,
)

object TextFormatParsers {

    fun readPlainFile(file: File): ParsedTextDocument {
        if (FileContentDetector.isLikelyBinary(file)) {
            throw UnsupportedBinaryFileException(
                "This file contains binary data and cannot be read as plain text."
            )
        }
        val raw = readTextSmart(file)
        val trimmed = raw.replace("\r\n", "\n").trim()
        val words = trimmed.split(Regex("\\s+")).count { it.isNotBlank() }
        return ParsedTextDocument(
            editableContent = trimmed,
            plainText = trimmed,
            pageEstimate = (words / 350) + 1,
        )
    }

    fun readHtmlFile(file: File): ParsedTextDocument {
        val html = readTextSmart(file)
        val markdown = htmlToMarkdown(html)
        val plain = markdown
            .replace(Regex("(?m)^#{1,6}\\s+"), "")
            .replace(Regex("(?m)^[-*]\\s+"), "• ")
            .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
            .replace(Regex("\\*(.+?)\\*"), "$1")
            .trim()
        val words = plain.split(Regex("\\s+")).count { it.isNotBlank() }
        return ParsedTextDocument(markdown, plain, (words / 320) + 1)
    }

    fun readRtfFile(file: File): ParsedTextDocument {
        val rtf = readTextSmart(file)
        val text = stripRtf(rtf)
        val words = text.split(Regex("\\s+")).count { it.isNotBlank() }
        return ParsedTextDocument(text, text, (words / 320) + 1)
    }

    fun readOdtFile(file: File): ParsedTextDocument {
        var contentXml: ByteArray? = null
        ZipInputStream(FileInputStream(file)).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                if (entry.name == "content.xml") {
                    contentXml = zip.readBytes()
                    break
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val bytes = contentXml ?: throw IllegalArgumentException("Invalid OpenDocument file (missing content.xml).")
        val text = extractXmlTextBlocks(bytes, setOf("p", "h", "list-item"))
        val words = text.split(Regex("\\s+")).count { it.isNotBlank() }
        return ParsedTextDocument(text, text, (words / 320) + 1)
    }

    fun readEpubFile(file: File): ParsedTextDocument {
        val chapters = mutableListOf<Pair<String, String>>()
        ZipInputStream(FileInputStream(file)).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                val lower = entry.name.lowercase()
                if (!entry.isDirectory && (lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm"))) {
                    if (!lower.contains("nav.") && !lower.contains("toc.")) {
                        val content = zip.readBytes().toString(Charsets.UTF_8)
                        val parsed = htmlToMarkdown(content)
                        if (parsed.isNotBlank()) {
                            chapters.add(entry.name to parsed)
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        if (chapters.isEmpty()) {
            throw IllegalArgumentException("No readable chapters were found inside this EPUB archive.")
        }
        val combined = chapters.sortedBy { it.first }.joinToString("\n\n---\n\n") { it.second }.trim()
        val plain = combined.replace(Regex("(?m)^#{1,6}\\s+"), "").trim()
        val words = plain.split(Regex("\\s+")).count { it.isNotBlank() }
        return ParsedTextDocument(combined, plain, (words / 300) + 1)
    }

    fun readXmlFile(file: File): ParsedTextDocument {
        val raw = readTextSmart(file)
        val plain = raw.replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val words = plain.split(Regex("\\s+")).count { it.isNotBlank() }
        return ParsedTextDocument(raw, plain, (words / 350) + 1)
    }

    private fun extractXmlTextBlocks(bytes: ByteArray, blockTags: Set<String>): String {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = true
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        val lines = mutableListOf<String>()
        val buf = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name?.lowercase().orEmpty()
                    if (tag == "h") buf.append("## ")
                    if (tag == "line-break") buf.append('\n')
                    if (tag == "tab") buf.append('\t')
                }
                XmlPullParser.TEXT -> buf.append(parser.text.orEmpty())
                XmlPullParser.END_TAG -> {
                    val tag = parser.name?.lowercase().orEmpty()
                    if (tag in blockTags) {
                        val line = buf.toString().trim()
                        if (line.isNotEmpty()) lines.add(line)
                        buf.setLength(0)
                    }
                }
            }
            event = parser.next()
        }
        return lines.joinToString("\n\n").trim()
    }

    fun htmlToMarkdown(html: String): String {
        var text = html
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), "")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), "")
            .replace(Regex("(?is)<head[^>]*>.*?</head>"), "")
            .replace(Regex("(?i)<h1[^>]*>"), "\n\n# ")
            .replace(Regex("(?i)<h2[^>]*>"), "\n\n## ")
            .replace(Regex("(?i)<h3[^>]*>"), "\n\n### ")
            .replace(Regex("(?i)</h[1-6]>"), "\n")
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</p>|</div>|</tr>|</section>|</blockquote>"), "\n\n")
            .replace(Regex("(?i)<li[^>]*>"), "\n- ")
            .replace(Regex("(?i)<(strong|b)[^>]*>"), "**")
            .replace(Regex("(?i)</(strong|b)>"), "**")
            .replace(Regex("(?i)<(em|i)[^>]*>"), "*")
            .replace(Regex("(?i)</(em|i)>"), "*")
            .replace(Regex("(?i)<td[^>]*>|<th[^>]*>"), " | ")
            .replace(Regex("<[^>]+>"), "")

        text = decodeHtmlEntities(text)
        return text
            .replace(Regex("[ \\t]+\n"), "\n")
            .replace(Regex("\n[ \\t]+"), "\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    fun decodeHtmlEntities(input: String): String =
        input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
            .replace(Regex("&#(\\d+);")) { m ->
                m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
            }

    fun stripRtf(rtf: String): String {
        val result = StringBuilder()
        var i = 0
        var depth = 0
        val skipDepths = ArrayDeque<Boolean>()
        var skipping = false
        while (i < rtf.length) {
            val c = rtf[i]
            when (c) {
                '{' -> {
                    skipDepths.addLast(skipping)
                    depth++
                    i++
                    if (i < rtf.length && rtf[i] == '\\' && i + 1 < rtf.length && rtf[i + 1] == '*') {
                        skipping = true
                    }
                }
                '}' -> {
                    depth = (depth - 1).coerceAtLeast(0)
                    skipping = if (skipDepths.isNotEmpty()) skipDepths.removeLast() else false
                    i++
                }
                '\\' -> {
                    i++
                    if (i >= rtf.length) break
                    val next = rtf[i]
                    if (next == '\\' || next == '{' || next == '}') {
                        if (!skipping) result.append(next)
                        i++
                    } else if (next == '\'') {
                        if (i + 2 < rtf.length) {
                            val hex = rtf.substring(i + 1, i + 3).toIntOrNull(16)
                            if (hex != null && !skipping) result.append(hex.toChar())
                            i += 3
                        } else {
                            i++
                        }
                    } else if (next == '\n' || next == '\r') {
                        if (!skipping) result.append('\n')
                        i++
                    } else {
                        val wordStart = i
                        while (i < rtf.length && rtf[i].isLetter()) i++
                        val word = rtf.substring(wordStart, i)
                        val numStart = i
                        if (i < rtf.length && (rtf[i] == '-' || rtf[i].isDigit())) {
                            i++
                            while (i < rtf.length && rtf[i].isDigit()) i++
                        }
                        val num = rtf.substring(numStart, i).toIntOrNull()
                        if (i < rtf.length && rtf[i] == ' ') i++

                        when (word) {
                            "fonttbl", "colortbl", "stylesheet", "info", "pict", "object", "header", "footer" ->
                                skipping = true
                            "par", "line" -> if (!skipping) result.append('\n')
                            "tab" -> if (!skipping) result.append('\t')
                            "u" -> if (!skipping && num != null) {
                                val code = if (num < 0) num + 65536 else num
                                result.append(code.toChar())
                            }
                            "emdash" -> if (!skipping) result.append('—')
                            "endash" -> if (!skipping) result.append('–')
                            "bullet" -> if (!skipping) result.append("• ")
                        }
                    }
                }
                '\n', '\r' -> i++
                else -> {
                    if (!skipping) result.append(c)
                    i++
                }
            }
        }
        return result.toString().replace(Regex("\n{3,}"), "\n\n").trim()
    }

    fun readTextSmart(file: File): String {
        val bytes = file.readBytes()
        if (bytes.isEmpty()) return ""
        if (FileContentDetector.isLikelyBinary(bytes)) {
            throw UnsupportedBinaryFileException(
                "This file contains binary data and cannot be read as plain text."
            )
        }
        val hasUtf8Bom = bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        if (hasUtf8Bom) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        val hasUtf16LeBom = bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()
        if (hasUtf16LeBom) {
            return String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16LE"))
        }
        val hasUtf16BeBom = bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()
        if (hasUtf16BeBom) {
            return String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16BE"))
        }
        return String(bytes, Charsets.UTF_8)
    }

    // RFC 4180 CSV helpers
    fun parseCsv(csvText: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val currentCell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < csvText.length) {
            val c = csvText[i]
            when {
                inQuotes -> {
                    if (c == '"') {
                        if (i + 1 < csvText.length && csvText[i + 1] == '"') {
                            currentCell.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        currentCell.append(c)
                    }
                }
                c == '"' -> inQuotes = true
                c == ',' -> {
                    currentRow.add(currentCell.toString())
                    currentCell.setLength(0)
                }
                c == '\n' -> {
                    currentRow.add(currentCell.toString())
                    currentCell.setLength(0)
                    if (currentRow.any { it.isNotEmpty() }) rows.add(currentRow.toList())
                    currentRow.clear()
                }
                c == '\r' -> Unit
                else -> currentCell.append(c)
            }
            i++
        }
        if (currentCell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentCell.toString())
            if (currentRow.any { it.isNotEmpty() }) rows.add(currentRow.toList())
        }
        return rows
    }

    fun serializeCsv(rows: List<List<String>>): String {
        return rows.joinToString("\n") { row ->
            row.joinToString(",") { cell ->
                if (cell.contains(',') || cell.contains('"') || cell.contains('\n')) {
                    "\"${cell.replace("\"", "\"\"")}\""
                } else {
                    cell
                }
            }
        }
    }
}
