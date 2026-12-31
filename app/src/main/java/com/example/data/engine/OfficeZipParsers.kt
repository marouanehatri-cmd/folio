package com.example.data.engine

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import java.util.zip.ZipInputStream

data class ParsedPptx(
    val slides: List<String>,
    val markdown: String,
    val plainText: String,
    val pageCount: Int,
)

data class ParsedXlsx(
    val csvText: String,
    val plainText: String,
    val sheetCount: Int,
)

/**
 * Pure Kotlin/Android ZipInputStream + XmlPullParser extractors for OpenXML
 * presentations (.pptx) and spreadsheets (.xlsx). Never exposes raw PK bytes or XML.
 */
object OfficeZipParsers {
    private const val MAX_ENTRY_BYTES = 16 * 1024 * 1024
    private const val DRAWING_NS = "http://schemas.openxmlformats.org/drawingml/2006/main"
    private val SLIDE_REGEX = Regex("""^ppt/slides/slide(\d+)\.xml$""", RegexOption.IGNORE_CASE)
    private val SHEET_REGEX = Regex("""^xl/worksheets/sheet(\d+)\.xml$""", RegexOption.IGNORE_CASE)

    fun readPptx(file: File): ParsedPptx {
        val rawSlides = mutableListOf<Pair<Int, ByteArray>>()
        ZipInputStream(FileInputStream(file)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val normalized = entry.name.replace('\\', '/')
                    val match = SLIDE_REGEX.matchEntire(normalized)
                    if (match != null) {
                        val slideNum = match.groupValues[1].toIntOrNull()
                        if (slideNum != null) {
                            rawSlides.add(slideNum to readEntryBounded(zip))
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        if (rawSlides.isEmpty()) {
            throw IllegalArgumentException("This presentation does not contain any readable slides.")
        }

        val ordered = rawSlides.sortedBy { it.first }
        val slideTexts = ordered.map { (_, xmlBytes) -> extractSlideText(xmlBytes) }
        val markdown = buildSlideMarkdown(slideTexts)
        val plain = slideTexts.filter { it.isNotBlank() }.joinToString("\n\n").trim()

        return ParsedPptx(
            slides = slideTexts,
            markdown = markdown,
            plainText = plain,
            pageCount = slideTexts.size.coerceAtLeast(1),
        )
    }

    /**
     * Parses a slide's XML and extracts only text inside <a:t> tags, joining
     * paragraphs (<a:p>) with line breaks.
     */
    private fun extractSlideText(xmlBytes: ByteArray): String {
        val parser = newXmlParser(xmlBytes)
        val paragraphs = mutableListOf<String>()
        val currentParagraph = StringBuilder()
        var inParagraph = false
        var inText = false
        var event = parser.eventType

        while (event != XmlPullParser.END_DOCUMENT) {
            val local = parser.name?.lowercase(Locale.US).orEmpty()
            val ns = parser.namespace.orEmpty()
            val prefix = parser.prefix?.lowercase(Locale.US).orEmpty()
            val isDrawing = ns == DRAWING_NS || prefix == "a" || ns.isEmpty()

            when (event) {
                XmlPullParser.START_TAG -> {
                    when {
                        local == "p" && isDrawing -> {
                            inParagraph = true
                            currentParagraph.setLength(0)
                        }
                        local == "t" && isDrawing -> inText = true
                        local == "br" && isDrawing && inParagraph -> currentParagraph.append('\n')
                        local == "tab" && isDrawing && inParagraph -> currentParagraph.append('\t')
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inText) {
                        currentParagraph.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    when {
                        local == "t" && isDrawing -> inText = false
                        local == "p" && isDrawing -> {
                            val line = currentParagraph.toString().trim()
                            if (line.isNotEmpty()) {
                                paragraphs.add(line)
                            }
                            currentParagraph.setLength(0)
                            inParagraph = false
                        }
                    }
                }
            }
            event = parser.next()
        }

        // Flush any <a:t> text that appeared outside an explicit <a:p>
        val leftover = currentParagraph.toString().trim()
        if (leftover.isNotEmpty()) {
            paragraphs.add(leftover)
        }
        return paragraphs.joinToString("\n").trim()
    }

    fun buildSlideMarkdown(slides: List<String>): String {
        return slides.mapIndexed { idx, body ->
            val header = "## Slide ${idx + 1}"
            if (body.isBlank()) header else "$header\n\n$body"
        }.joinToString("\n\n---\n\n").trim()
    }

    /**
     * Splits slide-formatted Markdown back into individual slide pages for the
     * Pages viewer while keeping Edit/Read synchronized.
     */
    fun splitSlidesFromContent(content: String): List<String> {
        val normalized = content.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) return listOf("")
        val chunks = normalized.split(Regex("""\n{2,}---\n{2,}"""))
            .map { chunk ->
                chunk.replace(Regex("""^##\s+Slide\s+\d+\s*\n*""", RegexOption.IGNORE_CASE), "").trim()
            }
        return if (chunks.isEmpty()) listOf(normalized) else chunks
    }

    fun readXlsx(file: File): ParsedXlsx {
        var sharedStringsBytes: ByteArray? = null
        val rawSheets = mutableListOf<Pair<Int, ByteArray>>()
        ZipInputStream(FileInputStream(file)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val normalized = entry.name.replace('\\', '/')
                    val lower = normalized.lowercase(Locale.US)
                    if (lower == "xl/sharedstrings.xml") {
                        sharedStringsBytes = readEntryBounded(zip)
                    } else {
                        val match = SHEET_REGEX.matchEntire(normalized)
                        val idx = match?.groupValues?.get(1)?.toIntOrNull()
                        if (idx != null) {
                            rawSheets.add(idx to readEntryBounded(zip))
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        if (rawSheets.isEmpty()) {
            throw IllegalArgumentException("This workbook does not contain any readable worksheets.")
        }
        val sharedStrings = sharedStringsBytes?.let(::parseSharedStrings).orEmpty()
        val ordered = rawSheets.sortedBy { it.first }
        val allRows = mutableListOf<List<String>>()
        ordered.forEachIndexed { i, (_, bytes) ->
            val rows = parseWorksheet(bytes, sharedStrings)
            if (rows.isNotEmpty()) {
                if (ordered.size > 1) {
                    allRows.add(listOf("Sheet ${i + 1}"))
                }
                allRows.addAll(rows)
            }
        }
        val csv = TextFormatParsers.serializeCsv(allRows)
        val plain = allRows.joinToString("\n") { it.joinToString(" | ") }.trim()
        return ParsedXlsx(csvText = csv, plainText = plain, sheetCount = ordered.size)
    }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val parser = newXmlParser(xmlBytes)
        val strings = mutableListOf<String>()
        val buf = StringBuilder()
        var inSi = false
        var inT = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            val local = parser.name?.lowercase(Locale.US).orEmpty()
            when (event) {
                XmlPullParser.START_TAG -> when (local) {
                    "si" -> {
                        inSi = true
                        buf.setLength(0)
                    }
                    "t" -> if (inSi) inT = true
                }
                XmlPullParser.TEXT -> if (inT) buf.append(parser.text.orEmpty())
                XmlPullParser.END_TAG -> when (local) {
                    "t" -> inT = false
                    "si" -> {
                        strings.add(buf.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return strings
    }

    private fun parseWorksheet(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val parser = newXmlParser(xmlBytes)
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val valueBuf = StringBuilder()
        var cellType = ""
        var inCell = false
        var inValue = false
        var inInlineText = false
        var event = parser.eventType

        while (event != XmlPullParser.END_DOCUMENT) {
            val local = parser.name?.lowercase(Locale.US).orEmpty()
            when (event) {
                XmlPullParser.START_TAG -> when (local) {
                    "row" -> currentRow.clear()
                    "c" -> {
                        inCell = true
                        cellType = parser.getAttributeValue(null, "t").orEmpty()
                        valueBuf.setLength(0)
                    }
                    "v" -> if (inCell) inValue = true
                    "t" -> if (inCell && cellType == "inlineStr") inInlineText = true
                }
                XmlPullParser.TEXT -> if (inValue || inInlineText) {
                    valueBuf.append(parser.text.orEmpty())
                }
                XmlPullParser.END_TAG -> when (local) {
                    "v" -> inValue = false
                    "t" -> inInlineText = false
                    "c" -> {
                        val raw = valueBuf.toString().trim()
                        val resolved = if (cellType == "s") {
                            raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                        } else {
                            raw
                        }
                        currentRow.add(resolved)
                        inCell = false
                    }
                    "row" -> {
                        if (currentRow.any { it.isNotBlank() }) {
                            rows.add(currentRow.toList())
                        }
                        currentRow.clear()
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun newXmlParser(xmlBytes: ByteArray): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = true
        return factory.newPullParser().apply {
            setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        }
    }

    private fun readEntryBounded(zip: ZipInputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = zip.read(buffer)
            if (read <= 0) break
            total += read
            if (total > MAX_ENTRY_BYTES) {
                throw IllegalArgumentException("Document XML entry is too large to parse safely.")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }
}
