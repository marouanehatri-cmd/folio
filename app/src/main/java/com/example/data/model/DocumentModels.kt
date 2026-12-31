package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.FolioExtendedColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

enum class DocumentFormat(
    val extension: String,
    val displayName: String,
    val shortBadge: String,
    val mimeType: String,
    val canExportTo: Boolean,
    val filterGroup: LibraryFilter,
) {
    PDF(
        extension = "pdf",
        displayName = "PDF Document",
        shortBadge = "PDF",
        mimeType = "application/pdf",
        canExportTo = true,
        filterGroup = LibraryFilter.PDF,
    ),
    DOCX(
        extension = "docx",
        displayName = "Word Document",
        shortBadge = "DOCX",
        mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        canExportTo = true,
        filterGroup = LibraryFilter.WORD,
    ),
    PPTX(
        extension = "pptx",
        displayName = "PowerPoint Presentation",
        shortBadge = "PPTX",
        mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        canExportTo = false,
        filterGroup = LibraryFilter.OTHER,
    ),
    XLSX(
        extension = "xlsx",
        displayName = "Excel Spreadsheet",
        shortBadge = "XLSX",
        mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        canExportTo = false,
        filterGroup = LibraryFilter.CSV,
    ),
    TXT(
        extension = "txt",
        displayName = "Plain Text",
        shortBadge = "TXT",
        mimeType = "text/plain",
        canExportTo = true,
        filterGroup = LibraryFilter.TEXT,
    ),
    MARKDOWN(
        extension = "md",
        displayName = "Markdown",
        shortBadge = "MD",
        mimeType = "text/markdown",
        canExportTo = true,
        filterGroup = LibraryFilter.TEXT,
    ),
    CSV(
        extension = "csv",
        displayName = "CSV Spreadsheet",
        shortBadge = "CSV",
        mimeType = "text/csv",
        canExportTo = true,
        filterGroup = LibraryFilter.CSV,
    ),
    HTML(
        extension = "html",
        displayName = "HTML Document",
        shortBadge = "HTML",
        mimeType = "text/html",
        canExportTo = true,
        filterGroup = LibraryFilter.OTHER,
    ),
    RTF(
        extension = "rtf",
        displayName = "Rich Text Format",
        shortBadge = "RTF",
        mimeType = "application/rtf",
        canExportTo = false,
        filterGroup = LibraryFilter.OTHER,
    ),
    ODT(
        extension = "odt",
        displayName = "OpenDocument Text",
        shortBadge = "ODT",
        mimeType = "application/vnd.oasis.opendocument.text",
        canExportTo = false,
        filterGroup = LibraryFilter.OTHER,
    ),
    EPUB(
        extension = "epub",
        displayName = "EPUB E-Book",
        shortBadge = "EPUB",
        mimeType = "application/epub+zip",
        canExportTo = false,
        filterGroup = LibraryFilter.OTHER,
    ),
    JSON(
        extension = "json",
        displayName = "JSON Data",
        shortBadge = "JSON",
        mimeType = "application/json",
        canExportTo = false,
        filterGroup = LibraryFilter.TEXT,
    ),
    XML(
        extension = "xml",
        displayName = "XML Document",
        shortBadge = "XML",
        mimeType = "application/xml",
        canExportTo = false,
        filterGroup = LibraryFilter.OTHER,
    ),
    IMAGE_OCR(
        extension = "jpg",
        displayName = "Scanned OCR Page",
        shortBadge = "OCR",
        mimeType = "image/jpeg",
        canExportTo = false,
        filterGroup = LibraryFilter.SCANS,
    );

    fun stampColors(extended: FolioExtendedColors): Pair<Color, Color> = when (this) {
        PDF -> extended.stampPdf to extended.stampPdfBg
        DOCX -> extended.stampWord to extended.stampWordBg
        TXT, MARKDOWN, JSON -> extended.stampText to extended.stampTextBg
        CSV, XLSX -> extended.stampCsv to extended.stampCsvBg
        IMAGE_OCR -> extended.stampOcr to extended.stampOcrBg
        PPTX, HTML, RTF, ODT, EPUB, XML -> extended.stampOther to extended.stampOtherBg
    }

    companion object {
        val exportTargets: List<DocumentFormat> = listOf(PDF, DOCX, TXT, MARKDOWN, HTML, CSV)

        fun fromStorage(raw: String): DocumentFormat =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TXT

        fun detect(fileName: String?, mimeType: String?): DocumentFormat {
            val ext = fileName?.substringAfterLast('.', "")?.lowercase(Locale.US).orEmpty()
            val mime = mimeType?.lowercase(Locale.US).orEmpty()

            return when {
                ext == "pdf" || mime == "application/pdf" -> PDF
                ext == "docx" || mime.contains("wordprocessingml") -> DOCX
                ext == "pptx" || mime.contains("presentationml") -> PPTX
                ext == "xlsx" || mime.contains("spreadsheetml") -> XLSX
                ext == "md" || ext == "markdown" || mime == "text/markdown" -> MARKDOWN
                ext == "csv" || mime == "text/csv" || mime == "text/comma-separated-values" -> CSV
                ext == "html" || ext == "htm" || mime == "text/html" -> HTML
                ext == "rtf" || mime.contains("rtf") -> RTF
                ext == "odt" || mime.contains("opendocument.text") -> ODT
                ext == "epub" || mime.contains("epub") -> EPUB
                ext == "json" || mime == "application/json" -> JSON
                ext == "xml" || mime == "application/xml" || mime == "text/xml" -> XML
                ext in setOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "gif") || mime.startsWith("image/") -> IMAGE_OCR
                else -> TXT
            }
        }
    }
}

enum class LibraryFilter(val label: String) {
    ALL("All"),
    PDF("PDF"),
    WORD("Word"),
    TEXT("Text & MD"),
    CSV("CSV"),
    SCANS("Scans"),
    OTHER("Other"),
    PINNED("Pinned"),
}

enum class SortOrder(val label: String) {
    RECENT("Recently modified"),
    TITLE("Title A–Z"),
    SIZE("File size"),
    FORMAT("Format"),
}

enum class ExportPageSize(val label: String, val widthPt: Int, val heightPt: Int) {
    A4("A4", 595, 842),
    LETTER("Letter", 612, 792),
}

enum class ExportTypography(val label: String) {
    SERIF("Editorial Serif"),
    SANS("Clean Sans"),
    MONO("Compact Mono"),
}

data class ConversionOptions(
    val targetFormat: DocumentFormat = DocumentFormat.PDF,
    val pageSize: ExportPageSize = ExportPageSize.A4,
    val typography: ExportTypography = ExportTypography.SERIF,
    val fontScale: Float = 1.0f,
    val includeHeader: Boolean = true,
    val includePageNumbers: Boolean = true,
    val saveToLibrary: Boolean = true,
)

data class ConversionResult(
    val fileName: String,
    val targetFormat: DocumentFormat,
    val outputPath: String,
    val sizeBytes: Long,
    val savedDocumentId: Long?,
)

data class NewDocumentType(
    val label: String,
    val format: DocumentFormat,
    val template: String,
) {
    companion object {
        val defaults = listOf(
            NewDocumentType(
                label = "Rich Text Note",
                format = DocumentFormat.TXT,
                template = "",
            ),
            NewDocumentType(
                label = "Markdown Draft",
                format = DocumentFormat.MARKDOWN,
                template = "# Title\n\nWrite your thoughts here…\n",
            ),
            NewDocumentType(
                label = "CSV Table",
                format = DocumentFormat.CSV,
                template = "Item,Category,Notes\n",
            ),
        )
    }
}

sealed interface OperationState {
    data object Idle : OperationState
    data class Processing(val message: String) : OperationState
    data class Success(val message: String, val documentId: Long? = null) : OperationState
    data class Error(val message: String) : OperationState
}

object DocumentFormatters {
    fun countWords(text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        return trimmed.split(Regex("\\s+")).count { it.isNotBlank() }
    }

    fun readingTimeMinutes(wordCount: Int): Int {
        if (wordCount <= 0) return 0
        return ceil(wordCount / 220.0).toInt().coerceAtLeast(1)
    }

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }

    fun formatDate(millis: Long): String {
        val sdf = SimpleDateFormat("MMM d, yyyy", Locale.US)
        return sdf.format(Date(millis))
    }

    fun formatRelativeShort(millis: Long): String {
        val diff = System.currentTimeMillis() - millis
        return when {
            diff < 60_000L -> "Just now"
            diff < 3_600_000L -> "${diff / 60_000L}m ago"
            diff < 86_400_000L -> "${diff / 3_600_000L}h ago"
            diff < 7 * 86_400_000L -> "${diff / 86_400_000L}d ago"
            else -> formatDate(millis)
        }
    }

    fun stripMarkdownToPlainText(markdown: String): String {
        return markdown
            .replace(Regex("(?m)^#{1,6}\\s+"), "")
            .replace(Regex("(?m)^>\\s?"), "")
            .replace(Regex("(?m)^[-*]\\s+"), "• ")
            .replace(Regex("```[a-zA-Z]*\\n?"), "")
            .replace("```", "")
            .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
            .replace(Regex("__(.+?)__"), "$1")
            .replace(Regex("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)"), "$1")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("<u>(.+?)</u>", RegexOption.IGNORE_CASE), "$1")
            .trim()
    }

    fun sanitizeFileName(raw: String): String =
        raw.trim()
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .replace(Regex("\\s+"), " ")
            .take(64)
            .ifBlank { "document" }
}
