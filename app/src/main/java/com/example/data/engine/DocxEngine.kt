package com.example.data.engine

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ParsedDocx(
    val markdown: String,
    val plainText: String,
    val pageEstimate: Int,
)

object DocxEngine {
    private const val W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"

    fun read(file: File): ParsedDocx {
        var documentXmlBytes: ByteArray? = null
        var hasNumbering = false
        ZipInputStream(FileInputStream(file)).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                val normalized = entry.name.replace('\\', '/')
                when {
                    normalized.equals("word/document.xml", ignoreCase = true) -> documentXmlBytes = zip.readBytes()
                    normalized.equals("word/numbering.xml", ignoreCase = true) -> hasNumbering = true
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val xmlBytes = documentXmlBytes
            ?: throw IllegalArgumentException("This file does not contain valid Word document content.")

        val markdown = parseDocumentXml(xmlBytes, hasNumbering)
        val plain = markdown
            .replace(Regex("(?m)^#{1,6}\\s+"), "")
            .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
            .replace(Regex("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)"), "$1")
            .replace(Regex("<u>(.+?)</u>"), "$1")
            .trim()
        val words = plain.split(Regex("\\s+")).count { it.isNotBlank() }
        val pages = (words / 320).coerceAtLeast(0) + 1
        return ParsedDocx(markdown = markdown, plainText = plain, pageEstimate = pages)
    }

    private fun parseDocumentXml(xmlBytes: ByteArray, hasNumbering: Boolean): String {
        val factory = XmlPullParserFactory.newInstance()
        factory.isNamespaceAware = true
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        val outputLines = mutableListOf<String>()
        var inParagraph = false
        var inRun = false
        var inText = false
        var inPPr = false
        var inRPr = false
        var inNumPr = false
        var paragraphStyle = ""
        var isListParagraph = false
        var listIlvl = 0
        var runBold = false
        var runItalic = false
        var runUnderline = false
        var inTableCell = false
        val currentParagraph = StringBuilder()
        val currentRun = StringBuilder()
        val currentTableRow = mutableListOf<String>()

        fun flushRun() {
            val raw = currentRun.toString()
            currentRun.setLength(0)
            if (raw.isEmpty()) return
            val formatted = buildString {
                val leading = raw.takeWhile { it == ' ' }
                val trailing = raw.takeLastWhile { it == ' ' }
                val core = raw.trim(' ')
                if (core.isEmpty()) {
                    append(raw)
                } else {
                    append(leading)
                    var wrapped = core
                    if (runBold && runItalic) wrapped = "***$wrapped***"
                    else if (runBold) wrapped = "**$wrapped**"
                    else if (runItalic) wrapped = "*$wrapped*"
                    if (runUnderline) wrapped = "<u>$wrapped</u>"
                    append(wrapped)
                    append(trailing)
                }
            }
            currentParagraph.append(formatted)
        }

        fun flushParagraph() {
            flushRun()
            val text = currentParagraph.toString().trim()
            currentParagraph.setLength(0)
            if (inTableCell) {
                currentTableRow.add(text)
                return
            }
            if (text.isEmpty()) {
                if (outputLines.isNotEmpty() && outputLines.last().isNotEmpty()) {
                    outputLines.add("")
                }
                return
            }
            val lowerStyle = paragraphStyle.lowercase()
            val line = when {
                lowerStyle.contains("heading1") || lowerStyle == "title" -> "# $text"
                lowerStyle.contains("heading2") || lowerStyle == "subtitle" -> "## $text"
                lowerStyle.contains("heading3") -> "### $text"
                lowerStyle.contains("quote") -> "> $text"
                isListParagraph -> {
                    val indent = "  ".repeat(listIlvl.coerceIn(0, 3))
                    "$indent- $text"
                }
                else -> text
            }
            outputLines.add(line)
        }

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            val local = parser.name ?: ""
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (local) {
                        "tr" -> currentTableRow.clear()
                        "tc" -> inTableCell = true
                        "p" -> {
                            inParagraph = true
                            paragraphStyle = ""
                            isListParagraph = false
                            listIlvl = 0
                            currentParagraph.setLength(0)
                        }
                        "pPr" -> if (inParagraph) inPPr = true
                        "numPr" -> if (inPPr) {
                            inNumPr = true
                            isListParagraph = hasNumbering || true
                        }
                        "ilvl" -> if (inNumPr) {
                            listIlvl = parser.getAttributeValue(W_NS, "val")?.toIntOrNull()
                                ?: parser.getAttributeValue(null, "w:val")?.toIntOrNull() ?: 0
                        }
                        "pStyle" -> if (inPPr) {
                            paragraphStyle = parser.getAttributeValue(W_NS, "val")
                                ?: parser.getAttributeValue(null, "w:val").orEmpty()
                        }
                        "r" -> if (inParagraph) {
                            inRun = true
                            runBold = false
                            runItalic = false
                            runUnderline = false
                            currentRun.setLength(0)
                        }
                        "rPr" -> if (inRun) inRPr = true
                        "b" -> if (inRPr) {
                            val v = parser.getAttributeValue(W_NS, "val")
                            runBold = v == null || (v != "0" && v != "false")
                        }
                        "i" -> if (inRPr) {
                            val v = parser.getAttributeValue(W_NS, "val")
                            runItalic = v == null || (v != "0" && v != "false")
                        }
                        "u" -> if (inRPr) {
                            val v = parser.getAttributeValue(W_NS, "val")
                            runUnderline = v != "none" && v != "0"
                        }
                        "t" -> if (inRun || inParagraph) inText = true
                        "tab" -> if (inRun || inParagraph) currentRun.append("\t")
                        "br" -> if (inRun || inParagraph) currentRun.append("\n")
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inText) currentRun.append(parser.text.orEmpty())
                }
                XmlPullParser.END_TAG -> {
                    when (local) {
                        "t" -> inText = false
                        "rPr" -> inRPr = false
                        "r" -> {
                            flushRun()
                            inRun = false
                        }
                        "numPr" -> inNumPr = false
                        "pPr" -> inPPr = false
                        "p" -> {
                            flushParagraph()
                            inParagraph = false
                        }
                        "tc" -> inTableCell = false
                        "tr" -> {
                            if (currentTableRow.any { it.isNotBlank() }) {
                                outputLines.add(currentTableRow.joinToString(" | "))
                            }
                            currentTableRow.clear()
                        }
                    }
                }
            }
            event = parser.next()
        }

        return outputLines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()
    }

    fun write(
        outputFile: File,
        title: String,
        markdownContent: String,
        includeHeader: Boolean = true,
    ) {
        outputFile.parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", CONTENT_TYPES_XML)
            writeZipEntry(zip, "_rels/.rels", ROOT_RELS_XML)
            writeZipEntry(zip, "word/_rels/document.xml.rels", DOCUMENT_RELS_XML)
            writeZipEntry(zip, "word/styles.xml", STYLES_XML)
            writeZipEntry(zip, "word/document.xml", buildDocumentXml(title, markdownContent, includeHeader))
        }
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildDocumentXml(title: String, markdown: String, includeHeader: Boolean): String {
        val sb = StringBuilder()
        sb.append(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
                """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>"""
        )
        if (includeHeader && title.isNotBlank()) {
            val firstLine = markdown.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
            if (!firstLine.startsWith("# ") || firstLine.removePrefix("# ").trim() != title.trim()) {
                sb.append(buildParagraphXml(title, style = "Title"))
            }
        }

        var inCodeBlock = false
        val lines = markdown.replace("\r\n", "\n").split('\n')
        for (rawLine in lines) {
            val trimmed = rawLine.trimEnd()
            if (trimmed.startsWith("```")) {
                inCodeBlock = !inCodeBlock
                continue
            }
            if (inCodeBlock) {
                sb.append(buildParagraphXml(rawLine, style = "Code"))
                continue
            }
            when {
                trimmed.isBlank() -> sb.append("""<w:p/>""")
                trimmed.startsWith("### ") -> sb.append(buildParagraphXml(trimmed.removePrefix("### "), style = "Heading3"))
                trimmed.startsWith("## ") -> sb.append(buildParagraphXml(trimmed.removePrefix("## "), style = "Heading2"))
                trimmed.startsWith("# ") -> sb.append(buildParagraphXml(trimmed.removePrefix("# "), style = "Heading1"))
                trimmed.startsWith("> ") -> sb.append(buildParagraphXml(trimmed.removePrefix("> "), style = "Quote"))
                Regex("^[-*]\\s+").containsMatchIn(trimmed) -> {
                    val body = trimmed.replaceFirst(Regex("^[-*]\\s+"), "")
                    sb.append(buildParagraphXml("• $body", indentLeftTwips = 420))
                }
                Regex("^\\d+\\.\\s+").containsMatchIn(trimmed) -> {
                    sb.append(buildParagraphXml(trimmed, indentLeftTwips = 420))
                }
                else -> sb.append(buildParagraphXml(trimmed))
            }
        }

        sb.append(
            """<w:sectPr><w:pgSz w:w="11906" w:h="16838"/>""" +
                """<w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440"/></w:sectPr>""" +
                """</w:body></w:document>"""
        )
        return sb.toString()
    }

    private fun buildParagraphXml(
        text: String,
        style: String? = null,
        indentLeftTwips: Int = 0,
    ): String {
        val pPr = buildString {
            if (style != null || indentLeftTwips > 0) {
                append("<w:pPr>")
                if (style != null) append("""<w:pStyle w:val="$style"/>""")
                if (indentLeftTwips > 0) append("""<w:ind w:left="$indentLeftTwips"/>""")
                append("</w:pPr>")
            }
        }
        val runs = if (style == "Code") {
            """<w:r><w:rPr><w:rFonts w:ascii="Courier New" w:hAnsi="Courier New"/><w:sz w:val="20"/></w:rPr>""" +
                """<w:t xml:space="preserve">${xmlEscape(text)}</w:t></w:r>"""
        } else {
            parseInlineRunsToWordXml(text)
        }
        return "<w:p>$pPr$runs</w:p>"
    }

    private fun parseInlineRunsToWordXml(line: String): String {
        val tokenRegex = Regex("""(\*\*\*.+?\*\*\*|\*\*.+?\*\*|<u>.+?</u>|`[^`]+`|\*[^*]+\*)""")
        val sb = StringBuilder()
        var cursor = 0
        for (match in tokenRegex.findAll(line)) {
            if (match.range.first > cursor) {
                val plain = line.substring(cursor, match.range.first)
                sb.append(runXml(plain))
            }
            val token = match.value
            when {
                token.length > 6 && token.startsWith("***") && token.endsWith("***") ->
                    sb.append(runXml(token.substring(3, token.length - 3), bold = true, italic = true))
                token.length > 4 && token.startsWith("**") && token.endsWith("**") ->
                    sb.append(runXml(token.substring(2, token.length - 2), bold = true))
                token.length > 7 && token.startsWith("<u>") && token.endsWith("</u>") ->
                    sb.append(runXml(token.substring(3, token.length - 4), underline = true))
                token.length > 2 && token.startsWith("`") && token.endsWith("`") ->
                    sb.append(runXml(token.substring(1, token.length - 1), mono = true))
                token.length > 2 && token.startsWith("*") && token.endsWith("*") ->
                    sb.append(runXml(token.substring(1, token.length - 1), italic = true))
                else -> sb.append(runXml(token))
            }
            cursor = match.range.last + 1
        }
        if (cursor < line.length) {
            sb.append(runXml(line.substring(cursor)))
        }
        return sb.toString()
    }

    private fun runXml(
        text: String,
        bold: Boolean = false,
        italic: Boolean = false,
        underline: Boolean = false,
        mono: Boolean = false,
    ): String {
        val rPr = buildString {
            if (bold || italic || underline || mono) {
                append("<w:rPr>")
                if (bold) append("<w:b/>")
                if (italic) append("<w:i/>")
                if (underline) append("""<w:u w:val="single"/>""")
                if (mono) append("""<w:rFonts w:ascii="Courier New" w:hAnsi="Courier New"/>""")
                append("</w:rPr>")
            }
        }
        return """<w:r>$rPr<w:t xml:space="preserve">${xmlEscape(text)}</w:t></w:r>"""
    }

    private fun xmlEscape(value: String): String =
        value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private const val CONTENT_TYPES_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
            """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
            """<Default Extension="xml" ContentType="application/xml"/>""" +
            """<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>""" +
            """<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>""" +
            """</Types>"""

    private const val ROOT_RELS_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>""" +
            """</Relationships>"""

    private const val DOCUMENT_RELS_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""" +
            """</Relationships>"""

    private const val STYLES_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""" +
            """<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Georgia" w:hAnsi="Georgia"/><w:sz w:val="22"/><w:color w:val="1C2430"/></w:rPr></w:rPrDefault>""" +
            """<w:pPrDefault><w:pPr><w:spacing w:after="140" w:line="300" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults>""" +
            """<w:style w:type="paragraph" w:styleId="Title"><w:name w:val="Title"/><w:pPr><w:spacing w:after="220"/></w:pPr><w:rPr><w:b/><w:sz w:val="40"/><w:color w:val="1C2430"/></w:rPr></w:style>""" +
            """<w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:pPr><w:spacing w:before="240" w:after="120"/></w:pPr><w:rPr><w:b/><w:sz w:val="32"/><w:color w:val="1C2430"/></w:rPr></w:style>""" +
            """<w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="heading 2"/><w:pPr><w:spacing w:before="200" w:after="100"/></w:pPr><w:rPr><w:b/><w:sz w:val="26"/><w:color w:val="2457A6"/></w:rPr></w:style>""" +
            """<w:style w:type="paragraph" w:styleId="Heading3"><w:name w:val="heading 3"/><w:pPr><w:spacing w:before="160" w:after="80"/></w:pPr><w:rPr><w:b/><w:sz w:val="23"/><w:color w:val="1C2430"/></w:rPr></w:style>""" +
            """<w:style w:type="paragraph" w:styleId="Quote"><w:name w:val="Quote"/><w:pPr><w:ind w:left="420"/><w:spacing w:before="80" w:after="120"/></w:pPr><w:rPr><w:i/><w:color w:val="525B68"/></w:rPr></w:style>""" +
            """<w:style w:type="paragraph" w:styleId="Code"><w:name w:val="Code"/><w:pPr><w:ind w:left="280"/><w:spacing w:after="60"/></w:pPr><w:rPr><w:rFonts w:ascii="Courier New" w:hAnsi="Courier New"/><w:sz w:val="19"/></w:rPr></w:style>""" +
            """</w:styles>"""
}
