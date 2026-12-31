package com.example.data.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import com.example.data.model.ConversionOptions
import com.example.data.model.DocumentFormatters
import com.example.data.model.ExportTypography
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.FileOutputStream

data class ParsedPdf(
    val text: String,
    val pageCount: Int,
    val usedOcrFallback: Boolean,
)

object PdfEngine {

    suspend fun extractText(file: File, allowOcrFallback: Boolean = true): ParsedPdf {
        var pageCount = 1
        val pageTexts = mutableListOf<String>()

        val loadedDoc = runCatching { PDDocument.load(file) }.getOrElse { err ->
            val msg = err.message.orEmpty()
            if (msg.contains("decrypt", ignoreCase = true) || msg.contains("password", ignoreCase = true)) {
                throw IllegalStateException("This PDF is password-protected and cannot be indexed locally.")
            }
            throw IllegalStateException("This PDF could not be parsed (${err.message ?: "invalid structure"}).")
        }

        loadedDoc.use { doc ->
            pageCount = doc.numberOfPages.coerceAtLeast(1)
            val stripper = PDFTextStripper().apply {
                sortByPosition = true
            }
            for (pageNumber in 1..doc.numberOfPages) {
                stripper.startPage = pageNumber
                stripper.endPage = pageNumber
                val rawPage = runCatching { stripper.getText(doc) }.getOrDefault("")
                val cleaned = normalizePdfWhitespace(rawPage)
                if (cleaned.isNotBlank()) {
                    pageTexts.add(cleaned)
                }
            }
        }

        val extracted = if (pageTexts.size > 1) {
            pageTexts.joinToString("\n\n---\n\n")
        } else {
            pageTexts.firstOrNull().orEmpty()
        }

        if (allowOcrFallback && extracted.length < 25 && pageCount > 0) {
            val ocrText = runCatching { extractViaOcr(file, maxPages = 12) }.getOrDefault("")
            if (ocrText.isNotBlank()) {
                return ParsedPdf(text = ocrText, pageCount = pageCount, usedOcrFallback = true)
            }
        }

        return ParsedPdf(
            text = extracted.trim(),
            pageCount = pageCount,
            usedOcrFallback = false,
        )
    }

    private suspend fun extractViaOcr(file: File, maxPages: Int): String {
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val pagesText = mutableListOf<String>()
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val count = renderer.pageCount.coerceAtMost(maxPages)
                for (index in 0 until count) {
                    renderer.openPage(index).use { page ->
                        val scale = (1500f / page.width.coerceAtLeast(1)).coerceIn(1f, 2.2f)
                        val width = (page.width * scale).toInt().coerceAtLeast(1)
                        val height = (page.height * scale).toInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        try {
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val recognized = OcrEngine.extractTextFromBitmap(bitmap)
                            if (recognized.isNotBlank()) {
                                pagesText.add(recognized)
                            }
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        }
        return pagesText.joinToString("\n\n").trim()
    }

    private fun normalizePdfWhitespace(raw: String): String {
        return raw
            .replace("\r\n", "\n")
            .replace(Regex("[ \\t]+\n"), "\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    fun generatePdf(
        outputFile: File,
        title: String,
        markdownContent: String,
        options: ConversionOptions,
    ): Int {
        outputFile.parentFile?.mkdirs()
        val pageWidth = options.pageSize.widthPt
        val pageHeight = options.pageSize.heightPt
        val marginX = 52f
        val marginTop = 56f
        val marginBottom = 56f
        val contentWidth = (pageWidth - marginX * 2).toInt()
        val maxY = pageHeight - marginBottom

        val baseTypeface = when (options.typography) {
            ExportTypography.SERIF -> Typeface.SERIF
            ExportTypography.SANS -> Typeface.SANS_SERIF
            ExportTypography.MONO -> Typeface.MONOSPACE
        }
        val baseSize = 11f * options.fontScale.coerceIn(0.8f, 1.4f)
        val inkColor = Color.rgb(28, 36, 48)
        val mutedColor = Color.rgb(100, 108, 120)
        val accentColor = Color.rgb(36, 87, 166)
        val ruleColor = Color.rgb(214, 207, 194)

        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ruleColor
            strokeWidth = 0.8f
        }
        val quoteBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            strokeWidth = 2.5f
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 8.5f
            typeface = Typeface.SANS_SERIF
            textAlign = Paint.Align.CENTER
        }
        val codeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(241, 237, 229)
        }

        val document = PdfDocument()
        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas: Canvas = page.canvas
        var cursorY = marginTop

        fun finishPage() {
            if (options.includePageNumbers) {
                canvas.drawLine(marginX, pageHeight - 40f, pageWidth - marginX, pageHeight - 40f, rulePaint)
                canvas.drawText(pageNumber.toString(), pageWidth / 2f, pageHeight - 24f, footerPaint)
            }
            document.finishPage(page)
        }

        fun newPage() {
            finishPage()
            pageNumber++
            page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            canvas = page.canvas
            cursorY = marginTop
        }

        fun ensureSpace(needed: Float) {
            if (cursorY + needed > maxY && cursorY > marginTop + 10f) {
                newPage()
            }
        }

        fun drawTextLayout(
            text: CharSequence,
            paint: TextPaint,
            width: Int = contentWidth,
            offsetX: Float = marginX,
            spacingMult: Float = 1.28f,
            extraAfter: Float = 6f,
            leftBar: Boolean = false,
            backgroundFill: Boolean = false,
        ) {
            val layout = StaticLayout.Builder
                .obtain(text, 0, text.length, paint, width.coerceAtLeast(40))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, spacingMult)
                .setIncludePad(false)
                .build()

            var lineIdx = 0
            while (lineIdx < layout.lineCount) {
                val available = maxY - cursorY
                val firstLineHeight = layout.getLineBottom(lineIdx) - layout.getLineTop(lineIdx)
                if (available < firstLineHeight && cursorY > marginTop + 10f) {
                    newPage()
                }
                val startTop = layout.getLineTop(lineIdx)
                var endIdx = lineIdx
                while (endIdx + 1 < layout.lineCount) {
                    val nextBottom = layout.getLineBottom(endIdx + 1) - startTop
                    if (cursorY + nextBottom <= maxY) endIdx++ else break
                }
                val sliceHeight = (layout.getLineBottom(endIdx) - startTop).toFloat()

                if (backgroundFill) {
                    canvas.drawRect(
                        marginX - 4f,
                        cursorY - 3f,
                        marginX + contentWidth + 4f,
                        cursorY + sliceHeight + 3f,
                        codeBgPaint,
                    )
                }
                if (leftBar) {
                    canvas.drawLine(marginX + 2f, cursorY, marginX + 2f, cursorY + sliceHeight, quoteBarPaint)
                }

                canvas.save()
                canvas.translate(offsetX, cursorY - startTop)
                canvas.clipRect(0f, startTop.toFloat(), width.toFloat(), layout.getLineBottom(endIdx).toFloat())
                layout.draw(canvas)
                canvas.restore()

                cursorY += sliceHeight
                lineIdx = endIdx + 1
                if (lineIdx < layout.lineCount) newPage()
            }
            cursorY += extraAfter
        }

        if (options.includeHeader && title.isNotBlank()) {
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor
                textSize = baseSize * 1.95f
                typeface = Typeface.create(baseTypeface, Typeface.BOLD)
            }
            drawTextLayout(title, titlePaint, spacingMult = 1.15f, extraAfter = 6f)

            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedColor
                textSize = 9f
                typeface = Typeface.SANS_SERIF
            }
            val meta = "Exported from Folio · ${DocumentFormatters.formatDate(System.currentTimeMillis())} · ${DocumentFormatters.countWords(markdownContent)} words"
            drawTextLayout(meta, metaPaint, spacingMult = 1.1f, extraAfter = 10f)
            canvas.drawLine(marginX, cursorY, pageWidth - marginX, cursorY, rulePaint)
            cursorY += 16f
        }

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = baseSize
            typeface = baseTypeface
        }
        val h1Paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = baseSize * 1.55f
            typeface = Typeface.create(baseTypeface, Typeface.BOLD)
        }
        val h2Paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = baseSize * 1.28f
            typeface = Typeface.create(baseTypeface, Typeface.BOLD)
        }
        val h3Paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = baseSize * 1.12f
            typeface = Typeface.create(baseTypeface, Typeface.BOLD)
        }
        val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = baseSize * 0.98f
            typeface = Typeface.create(baseTypeface, Typeface.ITALIC)
        }
        val codePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = baseSize * 0.88f
            typeface = Typeface.MONOSPACE
        }

        var inCodeBlock = false
        val lines = markdownContent.replace("\r\n", "\n").split('\n')
        for (rawLine in lines) {
            val trimmed = rawLine.trimEnd()
            if (trimmed.startsWith("```")) {
                inCodeBlock = !inCodeBlock
                cursorY += 4f
                continue
            }
            if (inCodeBlock) {
                drawTextLayout(
                    text = rawLine.ifEmpty { " " },
                    paint = codePaint,
                    width = contentWidth - 12,
                    offsetX = marginX + 6f,
                    spacingMult = 1.2f,
                    extraAfter = 2f,
                    backgroundFill = true,
                )
                continue
            }
            when {
                trimmed.isBlank() -> cursorY += 8f
                trimmed == "---" -> {
                    ensureSpace(16f)
                    cursorY += 6f
                    canvas.drawLine(marginX, cursorY, pageWidth - marginX, cursorY, rulePaint)
                    cursorY += 10f
                }
                trimmed.startsWith("### ") -> {
                    ensureSpace(26f)
                    cursorY += 4f
                    drawTextLayout(parseInlineSpans(trimmed.removePrefix("### ")), h3Paint, spacingMult = 1.18f, extraAfter = 5f)
                }
                trimmed.startsWith("## ") -> {
                    ensureSpace(32f)
                    cursorY += 6f
                    drawTextLayout(parseInlineSpans(trimmed.removePrefix("## ")), h2Paint, spacingMult = 1.18f, extraAfter = 6f)
                }
                trimmed.startsWith("# ") -> {
                    ensureSpace(38f)
                    cursorY += 8f
                    drawTextLayout(parseInlineSpans(trimmed.removePrefix("# ")), h1Paint, spacingMult = 1.15f, extraAfter = 8f)
                }
                trimmed.startsWith("> ") -> {
                    drawTextLayout(
                        text = parseInlineSpans(trimmed.removePrefix("> ")),
                        paint = quotePaint,
                        width = contentWidth - 18,
                        offsetX = marginX + 14f,
                        spacingMult = 1.26f,
                        extraAfter = 7f,
                        leftBar = true,
                    )
                }
                Regex("^[-*]\\s+").containsMatchIn(trimmed) -> {
                    val item = "•  " + trimmed.replaceFirst(Regex("^[-*]\\s+"), "")
                    drawTextLayout(
                        text = parseInlineSpans(item),
                        paint = bodyPaint,
                        width = contentWidth - 14,
                        offsetX = marginX + 14f,
                        extraAfter = 4f,
                    )
                }
                Regex("^\\d+\\.\\s+").containsMatchIn(trimmed) -> {
                    drawTextLayout(
                        text = parseInlineSpans(trimmed),
                        paint = bodyPaint,
                        width = contentWidth - 14,
                        offsetX = marginX + 14f,
                        extraAfter = 4f,
                    )
                }
                else -> {
                    drawTextLayout(parseInlineSpans(trimmed), bodyPaint, extraAfter = 6f)
                }
            }
        }

        finishPage()
        FileOutputStream(outputFile).use { document.writeTo(it) }
        document.close()
        return pageNumber
    }

    internal fun parseInlineSpans(line: String): CharSequence {
        val builder = SpannableStringBuilder()
        val tokenRegex = Regex("""(\*\*\*.+?\*\*\*|\*\*.+?\*\*|<u>.+?</u>|`[^`]+`|\*[^*]+\*)""")
        var cursor = 0
        for (match in tokenRegex.findAll(line)) {
            if (match.range.first > cursor) {
                builder.append(line.substring(cursor, match.range.first))
            }
            val token = match.value
            val start = builder.length
            when {
                token.length > 6 && token.startsWith("***") && token.endsWith("***") -> {
                    builder.append(token.substring(3, token.length - 3))
                    builder.setSpan(StyleSpan(Typeface.BOLD_ITALIC), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                token.length > 4 && token.startsWith("**") && token.endsWith("**") -> {
                    builder.append(token.substring(2, token.length - 2))
                    builder.setSpan(StyleSpan(Typeface.BOLD), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                token.length > 7 && token.startsWith("<u>") && token.endsWith("</u>") -> {
                    builder.append(token.substring(3, token.length - 4))
                    builder.setSpan(UnderlineSpan(), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                token.length > 2 && token.startsWith("`") && token.endsWith("`") -> {
                    builder.append(token.substring(1, token.length - 1))
                }
                token.length > 2 && token.startsWith("*") && token.endsWith("*") -> {
                    builder.append(token.substring(1, token.length - 1))
                    builder.setSpan(StyleSpan(Typeface.ITALIC), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                else -> builder.append(token)
            }
            cursor = match.range.last + 1
        }
        if (cursor < line.length) {
            builder.append(line.substring(cursor))
        }
        return builder
    }
}
