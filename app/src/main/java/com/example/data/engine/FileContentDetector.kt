package com.example.data.engine

import com.example.data.model.DocumentFormat
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import java.util.zip.ZipInputStream

class UnsupportedBinaryFileException(message: String) : IllegalArgumentException(message)

/**
 * Detects real file format from magic bytes and container structure rather than
 * trusting file extensions or MIME types (e.g. a PPTX mislabeled as .pdf).
 */
object FileContentDetector {

    private val PDF_MAGIC = byteArrayOf(0x25, 0x50, 0x44, 0x46) // %PDF
    private val ZIP_LOCAL = byteArrayOf(0x50, 0x4B, 0x03, 0x04) // PK..
    private val ZIP_EMPTY = byteArrayOf(0x50, 0x4B, 0x05, 0x06)
    private val ZIP_SPANNED = byteArrayOf(0x50, 0x4B, 0x07, 0x08)
    private val JPEG_MAGIC = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private val PNG_MAGIC = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val GIF_MAGIC = byteArrayOf(0x47, 0x49, 0x46, 0x38) // GIF8
    private val BMP_MAGIC = byteArrayOf(0x42, 0x4D) // BM
    private val OLE2_MAGIC = byteArrayOf(
        0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(),
        0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte(),
    )
    private val RTF_MAGIC = "{\\rtf".toByteArray(Charsets.US_ASCII)

    fun detectFormat(
        file: File,
        fileName: String? = file.name,
        mimeType: String? = null,
    ): DocumentFormat {
        val header = readHeaderBytes(file, maxBytes = 1024)
        if (header.isEmpty()) {
            throw IllegalArgumentException("The selected file is empty.")
        }

        // 1. Check definitive magic bytes first (ignores misleading extension / MIME)
        if (containsAtStartOrPreamble(header, PDF_MAGIC)) {
            return DocumentFormat.PDF
        }
        if (isZipHeader(header)) {
            return inspectZipContainer(file)
        }
        if (isImageHeader(header)) {
            return DocumentFormat.IMAGE_OCR
        }
        if (startsWith(header, RTF_MAGIC)) {
            return DocumentFormat.RTF
        }
        if (startsWith(header, OLE2_MAGIC)) {
            throw UnsupportedBinaryFileException(
                "Legacy binary Office files (.doc / .ppt / .xls) are not supported directly. Please save as .docx, .pptx, .xlsx, or PDF."
            )
        }

        // 2. Never pass binary content to plain text parsers
        if (isLikelyBinary(header)) {
            throw UnsupportedBinaryFileException(
                "This file contains binary data and cannot be displayed as plain text."
            )
        }

        // 3. Content sniffing for safe UTF-8/UTF-16 text files
        val sampleText = decodeSampleForSniffing(header).trimStart().lowercase(Locale.US)
        val hintFormat = DocumentFormat.detect(fileName, mimeType)

        return when {
            sampleText.startsWith("<!doctype html") || sampleText.startsWith("<html") -> DocumentFormat.HTML
            sampleText.startsWith("<?xml") -> DocumentFormat.XML
            hintFormat in setOf(
                DocumentFormat.TXT,
                DocumentFormat.MARKDOWN,
                DocumentFormat.CSV,
                DocumentFormat.HTML,
                DocumentFormat.XML,
                DocumentFormat.JSON,
                DocumentFormat.RTF,
            ) -> hintFormat
            else -> DocumentFormat.TXT
        }
    }

    /**
     * Checks whether previously extracted text actually looks like raw binary garbage
     * (e.g., an older import stored raw "PK..." or "%PDF..." bytes before magic-byte detection).
     */
    fun looksLikeRawBinaryText(text: String): Boolean {
        if (text.isEmpty()) return false
        val head = text.take(512)
        if (head.startsWith("PK\u0003\u0004") || head.startsWith("PK\u0005\u0006")) return true
        if (head.startsWith("%PDF-")) return true
        if (head.contains("ppt/slides/") && head.contains(".xml")) return true
        if (head.contains("word/document.xml") && head.contains("PK")) return true
        if (head.contains("[Content_Types].xml") && head.contains("PK")) return true
        val sampleLen = head.length
        val replacementOrControl = head.count { c ->
            c == '\uFFFD' || c == '\u0000' || (c.code < 0x09) || (c.code in 0x0E..0x1F)
        }
        return sampleLen >= 16 && replacementOrControl.toDouble() / sampleLen > 0.08
    }

    fun isLikelyBinary(file: File): Boolean {
        val sample = readHeaderBytes(file, maxBytes = 8192)
        return isLikelyBinary(sample)
    }

    fun isLikelyBinary(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        if (containsAtStartOrPreamble(bytes, PDF_MAGIC)) return true
        if (isZipHeader(bytes)) return true
        if (isImageHeader(bytes)) return true
        if (startsWith(bytes, OLE2_MAGIC)) return true

        // Allow UTF-16 BOM text files (which legitimately contain 0x00 bytes)
        val hasUtf16LeBom = bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()
        val hasUtf16BeBom = bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()
        if (hasUtf16LeBom || hasUtf16BeBom) return false

        val checkLen = bytes.size.coerceAtMost(8192)
        var suspicious = 0
        for (i in 0 until checkLen) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0) return true // null byte in non-UTF-16 stream => binary
            if (b < 0x09 || b in 0x0E..0x1F) {
                suspicious++
            }
        }
        return suspicious.toDouble() / checkLen > 0.12
    }

    private fun inspectZipContainer(file: File): DocumentFormat {
        var hasPptx = false
        var hasDocx = false
        var hasXlsx = false
        var hasOdtContent = false
        var hasOdtManifest = false
        var hasEpubContainer = false
        var entryCount = 0

        val detected = runCatching {
            ZipInputStream(FileInputStream(file)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null && entryCount < 2000) {
                    entryCount++
                    val name = entry.name.replace('\\', '/').lowercase(Locale.US)
                    when {
                        name.startsWith("ppt/slides/") || name == "ppt/presentation.xml" -> hasPptx = true
                        name == "word/document.xml" -> hasDocx = true
                        name == "xl/workbook.xml" || name.startsWith("xl/worksheets/") -> hasXlsx = true
                        name == "content.xml" -> hasOdtContent = true
                        name == "meta-inf/manifest.xml" -> hasOdtManifest = true
                        name == "meta-inf/container.xml" -> hasEpubContainer = true
                    }
                    if (hasPptx || hasDocx || hasXlsx) break
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
        if (detected.isFailure && !hasPptx && !hasDocx && !hasXlsx) {
            throw UnsupportedBinaryFileException("This ZIP-based file appears corrupted and cannot be opened.")
        }

        return when {
            hasPptx -> DocumentFormat.PPTX
            hasDocx -> DocumentFormat.DOCX
            hasXlsx -> DocumentFormat.XLSX
            hasOdtContent && hasOdtManifest -> DocumentFormat.ODT
            hasEpubContainer -> DocumentFormat.EPUB
            else -> throw UnsupportedBinaryFileException(
                "This ZIP archive is not a supported Office, ODT, or EPUB document."
            )
        }
    }

    private fun readHeaderBytes(file: File, maxBytes: Int): ByteArray {
        FileInputStream(file).use { input ->
            val buf = ByteArray(maxBytes)
            var offset = 0
            while (offset < maxBytes) {
                val read = input.read(buf, offset, maxBytes - offset)
                if (read <= 0) break
                offset += read
            }
            return if (offset == buf.size) buf else buf.copyOf(offset)
        }
    }

    private fun isZipHeader(bytes: ByteArray): Boolean =
        startsWith(bytes, ZIP_LOCAL) || startsWith(bytes, ZIP_EMPTY) || startsWith(bytes, ZIP_SPANNED)

    private fun isImageHeader(bytes: ByteArray): Boolean {
        if (startsWith(bytes, JPEG_MAGIC) || startsWith(bytes, PNG_MAGIC) ||
            startsWith(bytes, GIF_MAGIC) || startsWith(bytes, BMP_MAGIC)
        ) {
            return true
        }
        // WEBP: "RIFF".... "WEBP"
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) {
            return true
        }
        return false
    }

    private fun containsAtStartOrPreamble(bytes: ByteArray, magic: ByteArray): Boolean {
        if (bytes.size < magic.size) return false
        val limit = (bytes.size - magic.size).coerceAtMost(1024)
        for (start in 0..limit) {
            if (start > 0) {
                val prev = bytes[start - 1].toInt() and 0xFF
                // Allow leading whitespace / UTF-8 BOM before %PDF
                val isWhitespaceOrBom = prev == 0x20 || prev == 0x09 || prev == 0x0A ||
                    prev == 0x0D || prev == 0xEF || prev == 0xBB || prev == 0xBF
                if (!isWhitespaceOrBom && start < 4) return false
            }
            var matched = true
            for (j in magic.indices) {
                if (bytes[start + j] != magic[j]) {
                    matched = false
                    break
                }
            }
            if (matched) return true
        }
        return false
    }

    private fun startsWith(bytes: ByteArray, prefix: ByteArray): Boolean {
        if (bytes.size < prefix.size) return false
        for (i in prefix.indices) {
            if (bytes[i] != prefix[i]) return false
        }
        return true
    }

    private fun decodeSampleForSniffing(bytes: ByteArray): String {
        val hasUtf8Bom = bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        return if (hasUtf8Bom) {
            String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        } else {
            String(bytes, Charsets.UTF_8)
        }
    }
}
