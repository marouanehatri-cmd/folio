package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.engine.OfficeZipParsers
import com.example.data.model.DocumentFormatters
import com.example.ui.theme.NewsreaderFontFamily

/**
 * Editorial page-by-page slide viewer for PPTX files where one slide = one page.
 * Displays only clean extracted slide text with the same navigation chrome as PdfPageViewer.
 */
@Composable
fun SlidePageViewer(
    content: String,
    fontScale: Float = 1.0f,
    modifier: Modifier = Modifier,
) {
    val slides = remember(content) { OfficeZipParsers.splitSlidesFromContent(content) }
    var currentSlide by remember(slides.size) { mutableIntStateOf(0) }
    val safeIndex = currentSlide.coerceIn(0, (slides.size - 1).coerceAtLeast(0))
    val slideText = slides.getOrElse(safeIndex) { "" }
    val wordCount = DocumentFormatters.countWords(slideText)

    Column(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 22.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "SLIDE ${safeIndex + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = if (wordCount == 1) "1 word" else "$wordCount words",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(16.dp))
                    if (slideText.isBlank()) {
                        Text(
                            text = "This slide has no text content.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val paragraphs = remember(slideText) {
                            slideText.split('\n').map { it.trimEnd() }
                        }
                        paragraphs.forEachIndexed { idx, line ->
                            if (line.isBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                            } else {
                                val isTitle = idx == 0 && paragraphs.size > 1 && line.length <= 90
                                val fontSize = (if (isTitle) 21f else 16f) * fontScale
                                Text(
                                    text = line,
                                    style = TextStyle(
                                        fontFamily = NewsreaderFontFamily,
                                        fontSize = fontSize.sp,
                                        lineHeight = (fontSize * 1.52f).sp,
                                        fontWeight = if (isTitle) {
                                            androidx.compose.ui.text.font.FontWeight.SemiBold
                                        } else {
                                            androidx.compose.ui.text.font.FontWeight.Normal
                                        },
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                )
                                if (idx < paragraphs.lastIndex) {
                                    Spacer(modifier = Modifier.height(if (isTitle) 14.dp else 8.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = { if (safeIndex > 0) currentSlide = safeIndex - 1 },
                    enabled = safeIndex > 0,
                    modifier = Modifier.testTag("slide_prev_page"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous slide")
                }
                if (slides.size > 1) {
                    Slider(
                        value = safeIndex.toFloat(),
                        onValueChange = { currentSlide = it.toInt().coerceIn(0, slides.lastIndex) },
                        valueRange = 0f..slides.lastIndex.toFloat(),
                        steps = (slides.size - 2).coerceAtLeast(0),
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                Text(
                    text = "${safeIndex + 1} / ${slides.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(
                    onClick = { if (safeIndex < slides.lastIndex) currentSlide = safeIndex + 1 },
                    enabled = safeIndex < slides.lastIndex,
                    modifier = Modifier.testTag("slide_next_page"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next slide")
                }
            }
        }
    }
}
