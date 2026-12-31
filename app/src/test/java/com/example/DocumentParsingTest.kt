package com.example

import com.example.data.engine.DocxEngine
import com.example.data.engine.FileContentDetector
import com.example.data.engine.OfficeZipParsers
import com.example.data.engine.PdfEngine
import com.example.data.engine.TextFormatParsers
import com.example.data.engine.UnsupportedBinaryFileException
import com.example.data.model.DocumentFormat
import com.example.data.model.DocumentFormatters
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DocumentParsingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `pptx mislabeled as pdf is detected as PPTX and extracts ordered slide text without PK garbage`() {
        val fakePdfFile = tempFolder.newFile("quarterly_report.pdf")
        writeZip(
            fakePdfFile,
            mapOf(
                "[Content_Types].xml" to """<?xml version="1.0"?><Types/>""",
                "ppt/presentation.xml" to """<?xml version="1.0"?><p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"/>""",
                // Deliberately insert slide10 before slide2 to verify numeric ordering
                "ppt/slides/slide10.xml" to slideXml("Slide Ten Summary", "Final revenue target reached."),
                "ppt/slides/slide1.xml" to slideXml("Welcome to Folio", "Clean offline presentations."),
                "ppt/slides/slide2.xml" to slideXml("Roadmap Q2", "Search everything locally."),
            ),
        )

        // Detection must use magic bytes / ZIP contents, ignoring .pdf extension & application/pdf MIME
        val detected = FileContentDetector.detectFormat(
            file = fakePdfFile,
            fileName = "quarterly_report.pdf",
            mimeType = "application/pdf",
        )
        assertEquals(DocumentFormat.PPTX, detected)

        val parsed = OfficeZipParsers.readPptx(fakePdfFile)
        assertEquals(3, parsed.pageCount)
        assertEquals(3, parsed.slides.size)

        // Verify numeric order: slide 1, slide 2, slide 10
        assertEquals("Welcome to Folio\nClean offline presentations.", parsed.slides[0])
        assertEquals("Roadmap Q2\nSearch everything locally.", parsed.slides[1])
        assertEquals("Slide Ten Summary\nFinal revenue target reached.", parsed.slides[2])

        // Ensure zero binary/ZIP/XML garbage leaked into extracted text
        assertFalse(parsed.plainText.contains("PK"))
        assertFalse(parsed.plainText.contains("ppt/slides/"))
        assertFalse(parsed.plainText.contains("<a:t>"))
        assertFalse(parsed.plainText.contains(".xml"))
        assertFalse(parsed.plainText.contains("IGNORED_ATTRIBUTE"))
        assertFalse(FileContentDetector.looksLikeRawBinaryText(parsed.plainText))

        // Word count and reading time come from clean extracted text
        assertTrue(DocumentFormatters.countWords(parsed.plainText) >= 12)
        assertEquals(1, DocumentFormatters.readingTimeMinutes(DocumentFormatters.countWords(parsed.plainText)))
    }

    @Test
    fun `docx mislabeled as txt is detected as DOCX and extracts only w_t text`() {
        val mislabeledDocx = tempFolder.newFile("contract.txt")
        writeZip(
            mislabeledDocx,
            mapOf(
                "[Content_Types].xml" to """<?xml version="1.0"?><Types/>""",
                "word/document.xml" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                      <w:body>
                        <w:p><w:r><w:t>Master Agreement</w:t></w:r></w:p>
                        <w:p><w:r><w:t>Payment terms are net 30 days.</w:t></w:r></w:p>
                      </w:body>
                    </w:document>
                """.trimIndent(),
            ),
        )

        val detected = FileContentDetector.detectFormat(mislabeledDocx, "contract.txt", "text/plain")
        assertEquals(DocumentFormat.DOCX, detected)

        val parsed = DocxEngine.read(mislabeledDocx)
        assertTrue(parsed.plainText.contains("Master Agreement"))
        assertTrue(parsed.plainText.contains("Payment terms are net 30 days."))
        assertFalse(parsed.plainText.contains("PK"))
        assertFalse(parsed.plainText.contains("<w:t>"))
    }

    @Test
    fun `pdf mislabeled as txt is detected by magic bytes and extracted page by page`() = runTest {
        val mislabeledPdf = tempFolder.newFile("book.txt")
        PDDocument().use { doc ->
            val p1 = PDPage()
            doc.addPage(p1)
            PDPageContentStream(doc, p1).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 12f)
                cs.newLineAtOffset(72f, 700f)
                cs.showText("Hello from PDF page one")
                cs.endText()
            }
            val p2 = PDPage()
            doc.addPage(p2)
            PDPageContentStream(doc, p2).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 12f)
                cs.newLineAtOffset(72f, 700f)
                cs.showText("Second PDF page content")
                cs.endText()
            }
            doc.save(mislabeledPdf)
        }

        val detected = FileContentDetector.detectFormat(mislabeledPdf, "book.txt", "text/plain")
        assertEquals(DocumentFormat.PDF, detected)

        val parsed = PdfEngine.extractText(mislabeledPdf, allowOcrFallback = false)
        assertEquals(2, parsed.pageCount)
        assertTrue(parsed.text.contains("Hello from PDF page one"))
        assertTrue(parsed.text.contains("Second PDF page content"))
        assertFalse(parsed.text.contains("%PDF-"))
    }

    @Test(expected = UnsupportedBinaryFileException::class)
    fun `plain text reader rejects binary bytes`() {
        val binaryFile = tempFolder.newFile("mystery.txt")
        binaryFile.writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x00, 0x01, 0x02, 0x03, 0x10))
        TextFormatParsers.readPlainFile(binaryFile)
    }

    @Test
    fun `plain utf8 txt md and csv files are read cleanly`() {
        val txtFile = tempFolder.newFile("notes.txt")
        txtFile.writeText("Hello Folio\nPlain UTF-8 text — café", Charsets.UTF_8)
        assertEquals(DocumentFormat.TXT, FileContentDetector.detectFormat(txtFile, "notes.txt", "text/plain"))
        val parsedTxt = TextFormatParsers.readPlainFile(txtFile)
        assertEquals("Hello Folio\nPlain UTF-8 text — café", parsedTxt.plainText)

        val mdFile = tempFolder.newFile("draft.md")
        mdFile.writeText("# Title\n\nSome markdown", Charsets.UTF_8)
        assertEquals(DocumentFormat.MARKDOWN, FileContentDetector.detectFormat(mdFile, "draft.md", "text/markdown"))

        val csvFile = tempFolder.newFile("table.csv")
        csvFile.writeText("Name,Score\nAda,99", Charsets.UTF_8)
        assertEquals(DocumentFormat.CSV, FileContentDetector.detectFormat(csvFile, "table.csv", "text/csv"))
    }

    @Test
    fun `binary text detector catches corrupted PK and PDF dumps`() {
        assertTrue(FileContentDetector.looksLikeRawBinaryText("PK\u0003\u0004...ppt/slides/slide1.xml"))
        assertTrue(FileContentDetector.looksLikeRawBinaryText("%PDF-1.7\n1 0 obj"))
        assertFalse(FileContentDetector.looksLikeRawBinaryText("Slide 1\nClean readable presentation text."))
    }

    @Test
    fun `pdf and docx inline formatting safely handle overlapping asterisks and edge markdown tokens`() {
        val edgeCases = listOf(
            "*****",
            "****",
            "***",
            "**",
            "<u></u>",
            "Section ***** divider and ***bold italic*** plus **bold** and *italic*",
        )
        for (line in edgeCases) {
            val spanned = PdfEngine.parseInlineSpans(line)
            assertTrue("Expected non-null output for: $line", spanned.isNotEmpty())
        }
        val parsedMixed = PdfEngine.parseInlineSpans(edgeCases.last()).toString()
        assertTrue(parsedMixed.contains("Section"))
        assertTrue(parsedMixed.contains("divider"))
        assertTrue(parsedMixed.contains("bold italic"))
        assertTrue(parsedMixed.contains("bold"))
        assertTrue(parsedMixed.contains("italic"))

        val outDocx = tempFolder.newFile("tricky.docx")
        DocxEngine.write(
            outputFile = outDocx,
            title = "Tricky ***** Title",
            markdownContent = edgeCases.joinToString("\n"),
            includeHeader = true,
        )
        val roundTripped = DocxEngine.read(outDocx)
        assertTrue(roundTripped.plainText.contains("bold italic"))
        assertTrue(roundTripped.plainText.contains("bold"))
    }

    private fun slideXml(vararg paragraphs: String): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" """)
        append("""xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">""")
        append("""<p:cSld name="IGNORED_ATTRIBUTE"><p:spTree><p:sp><p:txBody>""")
        for (p in paragraphs) {
            append("""<a:p><a:r><a:rPr lang="en-US"/><a:t>$p</a:t></a:r></a:p>""")
        }
        append("""</p:txBody></p:sp></p:spTree></p:cSld></p:sld>""")
    }

    private fun writeZip(target: File, entries: Map<String, String>) {
        ZipOutputStream(FileOutputStream(target)).use { zip ->
            for ((name, content) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
    }
}
