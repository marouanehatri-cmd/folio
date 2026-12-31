package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.FolioThemeExtras
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NewsreaderFontFamily

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Bullet(val text: String) : MdBlock
    data class Numbered(val prefix: String, val text: String) : MdBlock
    data class CodeBlock(val code: String) : MdBlock
    data object Rule : MdBlock
}

@Composable
fun MarkdownReaderView(
    content: String,
    fontScale: Float = 1.0f,
    searchQuery: String = "",
    activeMatchIndex: Int = 0,
    onMatchCountChanged: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(content) { parseMarkdownBlocks(content) }
    val listState = rememberLazyListState()
    val highlightBg = FolioThemeExtras.colors.searchHighlight
    val highlightInk = MaterialTheme.colorScheme.onSurface
    val codeBg = MaterialTheme.colorScheme.surfaceVariant
    val terms = remember(searchQuery) {
        searchQuery.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    }

    val matchBlockIndices = remember(blocks, terms) {
        if (terms.isEmpty()) emptyList()
        else {
            val indices = mutableListOf<Int>()
            blocks.forEachIndexed { idx, block ->
                val raw = when (block) {
                    is MdBlock.Heading -> block.text
                    is MdBlock.Paragraph -> block.text
                    is MdBlock.Quote -> block.text
                    is MdBlock.Bullet -> block.text
                    is MdBlock.Numbered -> block.text
                    is MdBlock.CodeBlock -> block.code
                    MdBlock.Rule -> ""
                }
                if (terms.any { term -> raw.contains(term, ignoreCase = true) }) {
                    indices.add(idx)
                }
            }
            indices
        }
    }

    LaunchedEffect(matchBlockIndices.size) {
        onMatchCountChanged?.invoke(matchBlockIndices.size)
    }

    LaunchedEffect(activeMatchIndex, matchBlockIndices) {
        if (matchBlockIndices.isNotEmpty()) {
            val safeIdx = activeMatchIndex.coerceIn(0, matchBlockIndices.lastIndex)
            listState.animateScrollToItem(matchBlockIndices[safeIdx])
        }
    }

    if (content.isBlank()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            Text(
                text = "No text content yet. Switch to Edit to start writing.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(blocks) { _, block ->
            when (block) {
                is MdBlock.Heading -> {
                    val size = when (block.level) {
                        1 -> 26f
                        2 -> 21f
                        else -> 17.5f
                    } * fontScale
                    Text(
                        text = formatInlineMarkdown(block.text, terms, highlightBg, highlightInk, codeBg),
                        style = TextStyle(
                            fontFamily = NewsreaderFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = size.sp,
                            lineHeight = (size * 1.25f).sp,
                            color = if (block.level == 2) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onBackground,
                        ),
                        modifier = Modifier.padding(top = if (block.level == 1) 8.dp else 4.dp),
                    )
                }
                is MdBlock.Paragraph -> {
                    val size = 16.5f * fontScale
                    Text(
                        text = formatInlineMarkdown(block.text, terms, highlightBg, highlightInk, codeBg),
                        style = TextStyle(
                            fontFamily = NewsreaderFontFamily,
                            fontSize = size.sp,
                            lineHeight = (size * 1.62f).sp,
                            color = MaterialTheme.colorScheme.onBackground,
                        ),
                    )
                }
                is MdBlock.Quote -> {
                    val size = 15.5f * fontScale
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height((size * 2.1f).dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.primary),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = formatInlineMarkdown(block.text, terms, highlightBg, highlightInk, codeBg),
                            style = TextStyle(
                                fontFamily = NewsreaderFontFamily,
                                fontStyle = FontStyle.Italic,
                                fontSize = size.sp,
                                lineHeight = (size * 1.55f).sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
                is MdBlock.Bullet -> {
                    val size = 16f * fontScale
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "•",
                            style = TextStyle(
                                fontFamily = NewsreaderFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = size.sp,
                                color = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.width(18.dp),
                        )
                        Text(
                            text = formatInlineMarkdown(block.text, terms, highlightBg, highlightInk, codeBg),
                            style = TextStyle(
                                fontFamily = NewsreaderFontFamily,
                                fontSize = size.sp,
                                lineHeight = (size * 1.58f).sp,
                                color = MaterialTheme.colorScheme.onBackground,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                is MdBlock.Numbered -> {
                    val size = 16f * fontScale
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = block.prefix,
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = (size * 0.85f).sp,
                                color = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.width(26.dp),
                        )
                        Text(
                            text = formatInlineMarkdown(block.text, terms, highlightBg, highlightInk, codeBg),
                            style = TextStyle(
                                fontFamily = NewsreaderFontFamily,
                                fontSize = size.sp,
                                lineHeight = (size * 1.58f).sp,
                                color = MaterialTheme.colorScheme.onBackground,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                is MdBlock.CodeBlock -> {
                    val size = 13f * fontScale
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(codeBg)
                            .padding(14.dp),
                    ) {
                        Text(
                            text = block.code,
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = size.sp,
                                lineHeight = (size * 1.45f).sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                        )
                    }
                }
                MdBlock.Rule -> {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }
        }
        item { Spacer(modifier = Modifier.height(64.dp)) }
    }
}

private fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    val blocks = mutableListOf<MdBlock>()
    val lines = raw.replace("\r\n", "\n").split('\n')
    var inCode = false
    val codeBuf = StringBuilder()

    for (line in lines) {
        val trimmed = line.trimEnd()
        if (trimmed.startsWith("```")) {
            if (inCode) {
                blocks.add(MdBlock.CodeBlock(codeBuf.toString().trimEnd()))
                codeBuf.setLength(0)
                inCode = false
            } else {
                inCode = true
            }
            continue
        }
        if (inCode) {
            codeBuf.append(line).append('\n')
            continue
        }
        when {
            trimmed.isBlank() -> Unit
            trimmed == "---" -> blocks.add(MdBlock.Rule)
            trimmed.startsWith("### ") -> blocks.add(MdBlock.Heading(3, trimmed.removePrefix("### ").trim()))
            trimmed.startsWith("## ") -> blocks.add(MdBlock.Heading(2, trimmed.removePrefix("## ").trim()))
            trimmed.startsWith("# ") -> blocks.add(MdBlock.Heading(1, trimmed.removePrefix("# ").trim()))
            trimmed.startsWith("> ") -> blocks.add(MdBlock.Quote(trimmed.removePrefix("> ").trim()))
            Regex("^[-*]\\s+").containsMatchIn(trimmed) ->
                blocks.add(MdBlock.Bullet(trimmed.replaceFirst(Regex("^[-*]\\s+"), "")))
            Regex("^(\\d+\\.)\\s+(.+)$").matches(trimmed) -> {
                val match = Regex("^(\\d+\\.)\\s+(.+)$").find(trimmed)
                if (match != null) {
                    blocks.add(MdBlock.Numbered(match.groupValues[1], match.groupValues[2]))
                }
            }
            else -> blocks.add(MdBlock.Paragraph(trimmed))
        }
    }
    if (inCode && codeBuf.isNotEmpty()) {
        blocks.add(MdBlock.CodeBlock(codeBuf.toString().trimEnd()))
    }
    return blocks
}

private fun formatInlineMarkdown(
    text: String,
    searchTerms: List<String>,
    highlightBg: Color,
    highlightInk: Color,
    codeBg: Color,
): AnnotatedString {
    val tokenRegex = Regex("""(\*\*\*.+?\*\*\*|\*\*.+?\*\*|<u>.+?</u>|`[^`]+`|\*[^*]+\*)""")
    val styled = buildAnnotatedString {
        var cursor = 0
        for (match in tokenRegex.findAll(text)) {
            if (match.range.first > cursor) {
                append(text.substring(cursor, match.range.first))
            }
            val token = match.value
            when {
                token.length > 6 && token.startsWith("***") && token.endsWith("***") ->
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) {
                        append(token.substring(3, token.length - 3))
                    }
                token.length > 4 && token.startsWith("**") && token.endsWith("**") ->
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(token.substring(2, token.length - 2))
                    }
                token.length > 7 && token.startsWith("<u>") && token.endsWith("</u>") ->
                    withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) {
                        append(token.substring(3, token.length - 4))
                    }
                token.length > 2 && token.startsWith("`") && token.endsWith("`") ->
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg)) {
                        append(token.substring(1, token.length - 1))
                    }
                token.length > 2 && token.startsWith("*") && token.endsWith("*") ->
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(token.substring(1, token.length - 1))
                    }
                else -> append(token)
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) append(text.substring(cursor))
    }

    if (searchTerms.isEmpty()) return styled
    val pattern = searchTerms.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
    val regex = Regex(pattern, RegexOption.IGNORE_CASE)
    val plain = styled.text
    return buildAnnotatedString {
        append(styled)
        for (m in regex.findAll(plain)) {
            addStyle(
                SpanStyle(background = highlightBg, color = highlightInk, fontWeight = FontWeight.SemiBold),
                m.range.first,
                m.range.last + 1,
            )
        }
    }
}
