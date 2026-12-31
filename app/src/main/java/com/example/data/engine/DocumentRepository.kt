package com.example.data.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.data.local.ConversionJobEntity
import com.example.data.local.DocumentDao
import com.example.data.local.DocumentEntity
import com.example.data.model.ConversionOptions
import com.example.data.model.ConversionResult
import com.example.data.model.DocumentFormat
import com.example.data.model.DocumentFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class DocumentRepository(
    private val context: Context,
    private val dao: DocumentDao,
) {
    private val documentsDir: File
        get() = File(context.filesDir, "documents").apply { mkdirs() }

    private val exportsDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    private val scansCacheDir: File
        get() = File(context.cacheDir, "scans").apply { mkdirs() }

    fun observeAllDocuments(): Flow<List<DocumentEntity>> = dao.observeAllDocuments()

    fun observeDocumentById(id: Long): Flow<DocumentEntity?> = dao.observeDocumentById(id)

    fun observeDocumentCount(): Flow<Int> = dao.observeDocumentCount()

    fun observeRecentConversions(): Flow<List<ConversionJobEntity>> = dao.observeRecentConversions()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun searchDocuments(rawQuery: String): Flow<List<DocumentEntity>> {
        val cleaned = rawQuery.trim()
        if (cleaned.isEmpty()) return flowOf(emptyList())

        val ftsQuery = buildFtsPrefixQuery(cleaned)
        return if (ftsQuery.isBlank()) {
            dao.searchDocumentsFallback(cleaned)
        } else {
            dao.searchDocumentsFts(ftsQuery)
                .catch {
                    emit(emptyList())
                }
                .flatMapLatest { ftsMatches ->
                    if (ftsMatches.isNotEmpty()) flowOf(ftsMatches)
                    else dao.searchDocumentsFallback(cleaned)
                }
        }
    }

    private fun buildFtsPrefixQuery(raw: String): String {
        val tokens = raw.split(Regex("\\s+"))
            .map { it.replace(Regex("[^\\p{L}\\p{N}_]"), "") }
            .filter { it.isNotBlank() }
        return tokens.joinToString(" ") { "$it*" }
    }

    suspend fun importFromUri(uri: Uri): Result<DocumentEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val (displayName, mimeType) = resolveUriMetadata(uri)
            val tempFile = File(documentsDir, "${UUID.randomUUID()}.tmp")

            val inputStream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Could not open the selected file.")
            inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            }

            if (tempFile.length() == 0L) {
                tempFile.delete()
                throw IllegalStateException("The selected file is empty.")
            }

            // Detect TRUE format from magic bytes & container contents, never trusting extension/MIME alone
            val format = try {
                FileContentDetector.detectFormat(tempFile, displayName, mimeType)
            } catch (e: Throwable) {
                tempFile.delete()
                throw e
            }

            val storedFile = File(documentsDir, "${tempFile.nameWithoutExtension}.${format.extension}")
            val finalFile = if (tempFile.renameTo(storedFile)) storedFile else tempFile

            val title = displayName
                .substringBeforeLast('.')
                .replace('_', ' ')
                .replace('-', ' ')
                .trim()
                .ifBlank { "Untitled Document" }

            val entity = try {
                parseStoredFileToEntity(
                    file = finalFile,
                    title = title,
                    originalFileName = displayName,
                    format = format,
                    mimeType = format.mimeType,
                )
            } catch (e: Throwable) {
                finalFile.delete()
                throw e
            }
            val id = dao.insertDocument(entity)
            entity.copy(id = id)
        }
    }

    /**
     * Re-detects and re-extracts an existing library item if it was previously imported
     * with raw binary garbage (such as a PPTX mislabeled as .pdf).
     */
    suspend fun repairCorruptedDocumentIfNeeded(doc: DocumentEntity): DocumentEntity =
        withContext(Dispatchers.IO) {
            val path = doc.localFilePath ?: return@withContext doc
            val file = File(path)
            if (!file.exists() || file.length() == 0L) return@withContext doc
            val needsRepair = FileContentDetector.looksLikeRawBinaryText(doc.editableContent) ||
                FileContentDetector.looksLikeRawBinaryText(doc.plainText)
            if (!needsRepair) return@withContext doc

            runCatching {
                val trueFormat = FileContentDetector.detectFormat(file, doc.originalFileName, doc.mimeType)
                val parsed = parseStoredFileToEntity(
                    file = file,
                    title = doc.title,
                    originalFileName = doc.originalFileName,
                    format = trueFormat,
                    mimeType = trueFormat.mimeType,
                )
                val updated = doc.copy(
                    format = parsed.format,
                    formatLabel = parsed.formatLabel,
                    mimeType = parsed.mimeType,
                    editableContent = parsed.editableContent,
                    plainText = parsed.plainText,
                    tags = if (doc.tags.isNotBlank()) doc.tags else parsed.tags,
                    wordCount = parsed.wordCount,
                    pageCount = parsed.pageCount,
                    modifiedAt = System.currentTimeMillis(),
                )
                dao.insertDocument(updated)
                updated
            }.getOrDefault(doc)
        }

    suspend fun importScannedImageFile(imageFile: File, customTitle: String? = null): Result<DocumentEntity> =
        withContext(Dispatchers.IO) {
            runCatching {
                val targetFile = File(documentsDir, "${UUID.randomUUID()}.jpg")
                imageFile.copyTo(targetFile, overwrite = true)

                val recognized = OcrEngine.extractTextFromFile(targetFile)
                val title = customTitle?.takeIf { it.isNotBlank() }
                    ?: "Scan ${DocumentFormatters.formatDate(System.currentTimeMillis())}"

                val content = if (recognized.isNotBlank()) recognized else ""
                val entity = DocumentEntity(
                    title = title,
                    format = DocumentFormat.IMAGE_OCR.name,
                    formatLabel = "OCR SCAN IMAGE TEXT",
                    originalFileName = "$title.jpg",
                    localFilePath = targetFile.absolutePath,
                    mimeType = "image/jpeg",
                    editableContent = content,
                    plainText = recognized,
                    tags = "scan,ocr",
                    wordCount = DocumentFormatters.countWords(recognized),
                    pageCount = 1,
                    sizeBytes = targetFile.length(),
                )
                val id = dao.insertDocument(entity)
                entity.copy(id = id)
            }
        }

    suspend fun rerunOcrForDocument(docId: Long): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val doc = dao.getDocumentById(docId) ?: throw IllegalStateException("Document not found.")
            val path = doc.localFilePath ?: throw IllegalStateException("No source file available for OCR.")
            val file = File(path)
            if (!file.exists()) throw IllegalStateException("Source file is missing on device.")

            val recognized = when (doc.docFormat) {
                DocumentFormat.IMAGE_OCR -> OcrEngine.extractTextFromFile(file)
                DocumentFormat.PDF -> PdfEngine.extractText(file, allowOcrFallback = true).text
                else -> doc.plainText
            }
            if (recognized.isBlank()) {
                throw IllegalStateException("No readable text was detected in this file.")
            }
            val updatedBytes = maxOf(doc.sizeBytes, recognized.toByteArray(Charsets.UTF_8).size.toLong())
            dao.updateContent(
                id = doc.id,
                content = recognized,
                plainText = recognized,
                wordCount = DocumentFormatters.countWords(recognized),
                sizeBytes = updatedBytes,
            )
            recognized
        }
    }

    suspend fun createNewDocument(
        title: String,
        format: DocumentFormat,
        initialContent: String,
        tags: String = "",
    ): Long = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim().ifBlank { "Untitled" }
        val plain = DocumentFormatters.stripMarkdownToPlainText(initialContent)
        val entity = DocumentEntity(
            title = cleanTitle,
            format = format.name,
            formatLabel = "${format.shortBadge} ${format.displayName}",
            originalFileName = "${DocumentFormatters.sanitizeFileName(cleanTitle)}.${format.extension}",
            localFilePath = null,
            mimeType = format.mimeType,
            editableContent = initialContent,
            plainText = plain,
            tags = tags,
            wordCount = DocumentFormatters.countWords(plain),
            pageCount = 1,
            sizeBytes = initialContent.toByteArray(Charsets.UTF_8).size.toLong(),
        )
        dao.insertDocument(entity)
    }

    suspend fun saveDocumentContent(docId: Long, newContent: String) = withContext(Dispatchers.IO) {
        val plain = DocumentFormatters.stripMarkdownToPlainText(newContent)
        val existing = dao.getDocumentById(docId) ?: return@withContext
        val contentBytes = newContent.toByteArray(Charsets.UTF_8).size.toLong()
        dao.updateContent(
            id = docId,
            content = newContent,
            plainText = plain,
            wordCount = DocumentFormatters.countWords(plain),
            sizeBytes = if (existing.localFilePath == null) contentBytes else maxOf(existing.sizeBytes, contentBytes),
        )
    }

    suspend fun convertDocument(
        document: DocumentEntity,
        options: ConversionOptions,
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        runCatching {
            val content = document.editableContent.ifBlank { document.plainText }
            if (content.isBlank() && options.targetFormat != DocumentFormat.PDF) {
                throw IllegalStateException("This document has no text content to convert yet.")
            }
            val exported = DocumentConverter.convert(document, options, exportsDir)
            var savedDocId: Long? = null

            if (options.saveToLibrary) {
                val plain = DocumentFormatters.stripMarkdownToPlainText(content)
                val newEntity = DocumentEntity(
                    title = "${document.title} (${options.targetFormat.shortBadge})",
                    format = options.targetFormat.name,
                    formatLabel = "${options.targetFormat.shortBadge} ${options.targetFormat.displayName} CONVERTED",
                    originalFileName = exported.fileName,
                    localFilePath = exported.outputFile.absolutePath,
                    mimeType = options.targetFormat.mimeType,
                    editableContent = content,
                    plainText = plain,
                    tags = document.tags,
                    wordCount = DocumentFormatters.countWords(plain),
                    pageCount = exported.pageCount,
                    sizeBytes = exported.sizeBytes,
                    originDocumentId = document.id,
                )
                savedDocId = dao.insertDocument(newEntity)
            }

            dao.insertConversionJob(
                ConversionJobEntity(
                    sourceDocumentId = document.id,
                    sourceTitle = document.title,
                    sourceFormat = document.format,
                    targetFormat = options.targetFormat.name,
                    outputFileName = exported.fileName,
                    outputPath = exported.outputFile.absolutePath,
                    outputSizeBytes = exported.sizeBytes,
                    savedDocumentId = savedDocId,
                )
            )

            ConversionResult(
                fileName = exported.fileName,
                targetFormat = options.targetFormat,
                outputPath = exported.outputFile.absolutePath,
                sizeBytes = exported.sizeBytes,
                savedDocumentId = savedDocId,
            )
        }
    }

    suspend fun writeFileToUri(sourcePath: String, destinationUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val source = File(sourcePath)
                if (!source.exists()) throw IllegalStateException("Converted file is no longer available.")
                val output = context.contentResolver.openOutputStream(destinationUri)
                    ?: throw IllegalStateException("Could not write to the chosen location.")
                output.use { out ->
                    source.inputStream().use { inp -> inp.copyTo(out) }
                }
                Unit
            }
        }

    suspend fun exportDocumentDirectly(document: DocumentEntity, format: DocumentFormat, uri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val generated = DocumentConverter.convert(
                    document = document,
                    options = ConversionOptions(targetFormat = format, saveToLibrary = false),
                    exportsDir = exportsDir,
                )
                val output = context.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Could not open destination file.")
                output.use { out ->
                    generated.outputFile.inputStream().use { inp -> inp.copyTo(out) }
                }
                generated.outputFile.delete()
                Unit
            }
        }

    fun createShareIntent(filePath: String, mimeType: String, title: String): Intent? {
        val file = File(filePath)
        if (!file.exists()) return null
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun shareDocument(document: DocumentEntity): Intent? = withContext(Dispatchers.IO) {
        val existingPath = document.localFilePath
        if (existingPath != null && File(existingPath).exists()) {
            return@withContext createShareIntent(existingPath, document.mimeType, document.title)
        }
        val exported = DocumentConverter.convert(
            document = document,
            options = ConversionOptions(targetFormat = document.docFormat, saveToLibrary = false),
            exportsDir = File(context.cacheDir, "shares").apply { mkdirs() },
        )
        createShareIntent(exported.outputFile.absolutePath, exported.targetFormat.mimeType, document.title)
    }

    fun createCameraCaptureTarget(): Pair<File, Uri> {
        val file = File(scansCacheDir, "scan_${System.currentTimeMillis()}.jpg")
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        return file to uri
    }

    suspend fun setPinned(docId: Long, pinned: Boolean) = withContext(Dispatchers.IO) {
        dao.setPinned(docId, pinned)
    }

    suspend fun renameDocument(docId: Long, newTitle: String) = withContext(Dispatchers.IO) {
        val trimmed = newTitle.trim()
        if (trimmed.isNotEmpty()) dao.renameDocument(docId, trimmed)
    }

    suspend fun updateTags(docId: Long, tags: String) = withContext(Dispatchers.IO) {
        dao.updateTags(docId, tags.trim())
    }

    suspend fun updateReadOffset(docId: Long, offset: Int) = withContext(Dispatchers.IO) {
        dao.updateReadOffset(docId, offset)
    }

    suspend fun deleteDocument(doc: DocumentEntity, deleteBackingFile: Boolean = true) =
        withContext(Dispatchers.IO) {
            dao.deleteDocument(doc)
            if (deleteBackingFile) {
                doc.localFilePath?.let { path ->
                    runCatching {
                        val file = File(path)
                        if (file.exists() && file.parentFile?.absolutePath == documentsDir.absolutePath) {
                            file.delete()
                        }
                    }
                }
            }
        }

    suspend fun restoreDocument(doc: DocumentEntity): Long = withContext(Dispatchers.IO) {
        dao.insertDocument(doc)
    }

    suspend fun deleteConversionJob(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteConversionJob(id)
    }

    private suspend fun parseStoredFileToEntity(
        file: File,
        title: String,
        originalFileName: String,
        format: DocumentFormat,
        mimeType: String,
    ): DocumentEntity {
        var editableContent = ""
        var plainText = ""
        var pageCount = 1
        var tags = ""

        when (format) {
            DocumentFormat.PDF -> {
                val parsed = PdfEngine.extractText(file, allowOcrFallback = true)
                editableContent = parsed.text
                plainText = parsed.text
                pageCount = parsed.pageCount
                if (parsed.usedOcrFallback) tags = "ocr"
            }
            DocumentFormat.DOCX -> {
                val parsed = DocxEngine.read(file)
                editableContent = parsed.markdown
                plainText = parsed.plainText
                pageCount = parsed.pageEstimate
            }
            DocumentFormat.PPTX -> {
                val parsed = OfficeZipParsers.readPptx(file)
                editableContent = parsed.markdown
                plainText = parsed.plainText
                pageCount = parsed.pageCount
                tags = "slides,pptx"
            }
            DocumentFormat.XLSX -> {
                val parsed = OfficeZipParsers.readXlsx(file)
                editableContent = parsed.csvText
                plainText = parsed.plainText
                pageCount = parsed.sheetCount
                tags = "sheet,xlsx"
            }
            DocumentFormat.HTML -> {
                val parsed = TextFormatParsers.readHtmlFile(file)
                editableContent = parsed.editableContent
                plainText = parsed.plainText
                pageCount = parsed.pageEstimate
            }
            DocumentFormat.RTF -> {
                val parsed = TextFormatParsers.readRtfFile(file)
                editableContent = parsed.editableContent
                plainText = parsed.plainText
                pageCount = parsed.pageEstimate
            }
            DocumentFormat.ODT -> {
                val parsed = TextFormatParsers.readOdtFile(file)
                editableContent = parsed.editableContent
                plainText = parsed.plainText
                pageCount = parsed.pageEstimate
            }
            DocumentFormat.EPUB -> {
                val parsed = TextFormatParsers.readEpubFile(file)
                editableContent = parsed.editableContent
                plainText = parsed.plainText
                pageCount = parsed.pageEstimate
            }
            DocumentFormat.XML -> {
                val parsed = TextFormatParsers.readXmlFile(file)
                editableContent = parsed.editableContent
                plainText = parsed.plainText
                pageCount = parsed.pageEstimate
            }
            DocumentFormat.IMAGE_OCR -> {
                val text = OcrEngine.extractTextFromFile(file)
                editableContent = text
                plainText = text
                pageCount = 1
                tags = "scan,ocr"
            }
            DocumentFormat.TXT, DocumentFormat.MARKDOWN, DocumentFormat.CSV, DocumentFormat.JSON -> {
                val parsed = TextFormatParsers.readPlainFile(file)
                editableContent = parsed.editableContent
                plainText = if (format == DocumentFormat.MARKDOWN) {
                    DocumentFormatters.stripMarkdownToPlainText(parsed.editableContent)
                } else {
                    parsed.plainText
                }
                pageCount = parsed.pageEstimate
            }
        }

        // Final safety net: never persist raw binary bytes as readable text
        if (FileContentDetector.looksLikeRawBinaryText(plainText)) {
            throw UnsupportedBinaryFileException(
                "Could not extract clean text from this binary file."
            )
        }

        val words = DocumentFormatters.countWords(plainText)
        return DocumentEntity(
            title = title,
            format = format.name,
            formatLabel = "${format.shortBadge} ${format.displayName}",
            originalFileName = originalFileName,
            localFilePath = file.absolutePath,
            mimeType = mimeType,
            editableContent = editableContent,
            plainText = plainText,
            tags = tags,
            wordCount = words,
            pageCount = pageCount,
            sizeBytes = file.length(),
        )
    }

    private fun resolveUriMetadata(uri: Uri): Pair<String, String?> {
        var displayName: String? = null
        val mimeType = context.contentResolver.getType(uri)
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) displayName = cursor.getString(idx)
                }
            }
        }
        val finalName = displayName
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "imported_document"
        return finalName to mimeType
    }
}
