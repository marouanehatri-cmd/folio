package com.example.data.engine

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

data class SearchSnippet(
    val text: AnnotatedString,
    val matchCount: Int,
)

object SearchSnippetHelper {

    fun countOccurrences(source: String, query: String): Int {
        val q = query.trim()
        if (q.isEmpty() || source.isEmpty()) return 0
        val terms = q.split(Regex("\\s+")).filter { it.isNotBlank() }
        var total = 0
        for (term in terms) {
            var idx = source.indexOf(term, ignoreCase = true)
            while (idx >= 0) {
                total++
                idx = source.indexOf(term, idx + term.length, ignoreCase = true)
            }
        }
        return total
    }

    fun buildSnippet(
        source: String,
        query: String,
        highlightColor: Color,
        highlightInk: Color,
        windowChars: Int = 64,
    ): SearchSnippet {
        val cleanSource = source.replace(Regex("\\s+"), " ").trim()
        val terms = query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (cleanSource.isEmpty() || terms.isEmpty()) {
            return SearchSnippet(
                text = AnnotatedString(cleanSource.take(140)),
                matchCount = 0,
            )
        }

        val firstMatchIdx = terms
            .mapNotNull { term ->
                val i = cleanSource.indexOf(term, ignoreCase = true)
                if (i >= 0) i else null
            }
            .minOrNull()

        val snippetRaw = if (firstMatchIdx == null) {
            cleanSource.take(windowChars * 2) + if (cleanSource.length > windowChars * 2) "…" else ""
        } else {
            val start = (firstMatchIdx - windowChars).coerceAtLeast(0)
            val end = (firstMatchIdx + windowChars * 2).coerceAtMost(cleanSource.length)
            val prefix = if (start > 0) "…" else ""
            val suffix = if (end < cleanSource.length) "…" else ""
            prefix + cleanSource.substring(start, end) + suffix
        }

        val totalMatches = countOccurrences(cleanSource, query)
        val annotated = highlightTerms(snippetRaw, terms, highlightColor, highlightInk)
        return SearchSnippet(text = annotated, matchCount = totalMatches)
    }

    fun highlightTerms(
        text: String,
        terms: List<String>,
        highlightColor: Color,
        highlightInk: Color,
    ): AnnotatedString {
        if (terms.isEmpty() || text.isEmpty()) return AnnotatedString(text)
        val pattern = terms
            .filter { it.isNotBlank() }
            .sortedByDescending { it.length }
            .joinToString("|") { Regex.escape(it) }
        if (pattern.isEmpty()) return AnnotatedString(text)

        val regex = Regex(pattern, RegexOption.IGNORE_CASE)
        return buildAnnotatedString {
            var cursor = 0
            for (match in regex.findAll(text)) {
                if (match.range.first > cursor) {
                    append(text.substring(cursor, match.range.first))
                }
                withStyle(
                    SpanStyle(
                        background = highlightColor,
                        color = highlightInk,
                        fontWeight = FontWeight.SemiBold,
                    )
                ) {
                    append(match.value)
                }
                cursor = match.range.last + 1
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        }
    }
}
