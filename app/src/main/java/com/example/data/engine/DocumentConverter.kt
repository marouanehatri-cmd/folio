package com.example.data.engine

import com.example.data.local.DocumentEntity
import com.example.data.model.ConversionOptions
import com.example.data.model.DocumentFormat
import com.example.data.model.DocumentFormatters
import java.io.File

data class GeneratedExport(
    val outputFile: File,
    val fileName: String,
    val targetFormat: DocumentFormat,
    val pageCount: Int,
    val sizeBytes: Long,
)

object DocumentConverter {

    fun convert(
        document: DocumentEntity,
        options: ConversionOptions,
        exportsDir: File,
    ): GeneratedExport {
        exportsDir.mkdirs()
        val safeBase = DocumentFormatters.sanitizeFileName(document.title)
        val fileName = "$safeBase.${options.targetFormat.extension}"
        val outputFile = File(exportsDir, "${System.currentTimeMillis()}_$fileName")
        val content = document.editableContent.ifBlank { document.plainText }
        var pageCount = 1

        when (options.targetFormat) {
            DocumentFormat.PDF -> {
                pageCount = PdfEngine.generatePdf(
                    outputFile = outputFile,
                    title = document.title,
                    markdownContent = content,
                    options = options,
                )
            }
            DocumentFormat.DOCX -> {
                DocxEngine.write(
                    outputFile = outputFile,
                    title = document.title,
                    markdownContent = content,
                    includeHeader = options.includeHeader,
                )
                pageCount = (DocumentFormatters.countWords(content) / 320) + 1
            }
            DocumentFormat.TXT -> {
                val body = buildString {
                    if (options.includeHeader) {
                        append(document.title)
                        append("\n")
                        append("=".repeat(document.title.length.coerceIn(8, 48)))
                        append("\n\n")
                    }
                    append(DocumentFormatters.stripMarkdownToPlainText(content))
                }.trim()
                outputFile.writeText(body, Charsets.UTF_8)
                pageCount = (DocumentFormatters.countWords(body) / 350) + 1
            }
            DocumentFormat.MARKDOWN -> {
                val body = buildString {
                    val firstNonEmpty = content.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                    if (options.includeHeader && !firstNonEmpty.startsWith("# ")) {
                        append("# ${document.title}\n\n")
                    }
                    append(content)
                }.trim()
                outputFile.writeText(body, Charsets.UTF_8)
                pageCount = (DocumentFormatters.countWords(body) / 320) + 1
            }
            DocumentFormat.HTML -> {
                val html = buildStyledHtml(document.title, content, options)
                outputFile.writeText(html, Charsets.UTF_8)
                pageCount = 1
            }
            DocumentFormat.CSV -> {
                val csv = if (document.docFormat == DocumentFormat.CSV) {
                    content
                } else {
                    convertTextToCsv(content)
                }
                outputFile.writeText(csv, Charsets.UTF_8)
                pageCount = 1
            }
            else -> {
                outputFile.writeText(DocumentFormatters.stripMarkdownToPlainText(content), Charsets.UTF_8)
            }
        }

        return GeneratedExport(
            outputFile = outputFile,
            fileName = fileName,
            targetFormat = options.targetFormat,
            pageCount = pageCount,
            sizeBytes = outputFile.length(),
        )
    }

    private fun convertTextToCsv(content: String): String {
        val rows = mutableListOf<List<String>>()
        rows.add(listOf("Line", "Section", "Content"))
        var currentSection = "Document"
        var index = 1
        content.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            if (trimmed.startsWith("#")) {
                currentSection = trimmed.trimStart('#').trim()
            } else if (trimmed.contains(" | ")) {
                rows.add(trimmed.split(" | ").map { it.trim() })
            } else {
                rows.add(
                    listOf(
                        index.toString(),
                        currentSection,
                        DocumentFormatters.stripMarkdownToPlainText(trimmed),
                    )
                )
                index++
            }
        }
        return TextFormatParsers.serializeCsv(rows)
    }

    private fun buildStyledHtml(
        title: String,
        markdown: String,
        options: ConversionOptions,
    ): String {
        val fontFamily = when (options.typography) {
            com.example.data.model.ExportTypography.SERIF -> "'Georgia', 'Times New Roman', serif"
            com.example.data.model.ExportTypography.SANS -> "-apple-system, 'Segoe UI', sans-serif"
            com.example.data.model.ExportTypography.MONO -> "'Courier New', monospace"
        }
        val bodyHtml = StringBuilder()
        var inCode = false
        var inList = false

        fun closeList() {
            if (inList) {
                bodyHtml.append("</ul>\n")
                inList = false
            }
        }

        for (rawLine in markdown.replace("\r\n", "\n").split('\n')) {
            val trimmed = rawLine.trimEnd()
            if (trimmed.startsWith("```")) {
                closeList()
                if (!inCode) {
                    bodyHtml.append("<pre><code>")
                    inCode = true
                } else {
                    bodyHtml.append("</code></pre>\n")
                    inCode = false
                }
                continue
            }
            if (inCode) {
                bodyHtml.append(htmlEscape(rawLine)).append("\n")
                continue
            }
            when {
                trimmed.isBlank() -> closeList()
                trimmed == "---" -> {
                    closeList()
                    bodyHtml.append("<hr/>\n")
                }
                trimmed.startsWith("### ") -> {
                    closeList()
                    bodyHtml.append("<h3>${formatInlineHtml(trimmed.removePrefix("### "))}</h3>\n")
                }
                trimmed.startsWith("## ") -> {
                    closeList()
                    bodyHtml.append("<h2>${formatInlineHtml(trimmed.removePrefix("## "))}</h2>\n")
                }
                trimmed.startsWith("# ") -> {
                    closeList()
                    bodyHtml.append("<h1>${formatInlineHtml(trimmed.removePrefix("# "))}</h1>\n")
                }
                trimmed.startsWith("> ") -> {
                    closeList()
                    bodyHtml.append("<blockquote>${formatInlineHtml(trimmed.removePrefix("> "))}</blockquote>\n")
                }
                Regex("^[-*]\\s+").containsMatchIn(trimmed) -> {
                    if (!inList) {
                        bodyHtml.append("<ul>\n")
                        inList = true
                    }
                    bodyHtml.append("<li>${formatInlineHtml(trimmed.replaceFirst(Regex("^[-*]\\s+"), ""))}</li>\n")
                }
                else -> {
                    closeList()
                    bodyHtml.append("<p>${formatInlineHtml(trimmed)}</p>\n")
                }
            }
        }
        closeList()
        if (inCode) bodyHtml.append("</code></pre>\n")

        val headerBlock = if (options.includeHeader) {
            "<header><h1>${htmlEscape(title)}</h1>" +
                "<p class=\"meta\">Exported from Folio · ${DocumentFormatters.formatDate(System.currentTimeMillis())}</p></header>\n"
        } else {
            ""
        }

        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="utf-8"/>
              <meta name="viewport" content="width=device-width, initial-scale=1"/>
              <title>${htmlEscape(title)}</title>
              <style>
                body {
                  background: #f7f4ee;
                  color: #1c2430;
                  font-family: $fontFamily;
                  font-size: ${(16 * options.fontScale).toInt()}px;
                  line-height: 1.68;
                  margin: 0;
                  padding: 40px 20px;
                }
                main {
                  max-width: 720px;
                  margin: 0 auto;
                  background: #ffffff;
                  padding: 48px 52px;
                  border: 1px solid #ddd6c8;
                  border-radius: 10px;
                }
                header { border-bottom: 1px solid #ddd6c8; padding-bottom: 16px; margin-bottom: 24px; }
                h1 { font-size: 2em; margin: 0 0 8px 0; }
                h2 { color: #2457a6; margin-top: 1.5em; }
                .meta { color: #67707d; font-size: 0.85em; font-family: sans-serif; margin: 0; }
                blockquote { border-left: 3px solid #2457a6; margin: 16px 0; padding-left: 16px; color: #525b68; font-style: italic; }
                pre { background: #efeae0; padding: 14px; border-radius: 6px; overflow-x: auto; font-size: 0.88em; }
                code { font-family: 'Courier New', monospace; }
                hr { border: none; border-top: 1px solid #ddd6c8; margin: 24px 0; }
              </style>
            </head>
            <body>
              <main>
                $headerBlock
                $bodyHtml
              </main>
            </body>
            </html>
        """.trimIndent()
    }

    private fun formatInlineHtml(text: String): String {
        val escaped = htmlEscape(text)
        return escaped
            .replace(Regex("\\*\\*\\*(.+?)\\*\\*\\*"), "<strong><em>$1</em></strong>")
            .replace(Regex("\\*\\*(.+?)\\*\\*"), "<strong>$1</strong>")
            .replace(Regex("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)"), "<em>$1</em>")
            .replace(Regex("`([^`]+)`"), "<code>$1</code>")
            .replace("&lt;u&gt;", "<u>")
            .replace("&lt;/u&gt;", "</u>")
    }

    private fun htmlEscape(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
