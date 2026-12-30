package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class FolioExtendedColors(
    val isDark: Boolean,
    val ruleSubtle: Color,
    val ruleStrong: Color,
    val searchHighlight: Color,
    val stampPdf: Color,
    val stampPdfBg: Color,
    val stampWord: Color,
    val stampWordBg: Color,
    val stampText: Color,
    val stampTextBg: Color,
    val stampCsv: Color,
    val stampCsvBg: Color,
    val stampOcr: Color,
    val stampOcrBg: Color,
    val stampOther: Color,
    val stampOtherBg: Color,
)

private val LightExtendedColors = FolioExtendedColors(
    isDark = false,
    ruleSubtle = PaperRule,
    ruleStrong = PaperRuleStrong,
    searchHighlight = SearchHighlightLight,
    stampPdf = StampPdf,
    stampPdfBg = StampPdfBg,
    stampWord = StampWord,
    stampWordBg = StampWordBg,
    stampText = StampText,
    stampTextBg = StampTextBg,
    stampCsv = StampCsv,
    stampCsvBg = StampCsvBg,
    stampOcr = StampOcr,
    stampOcrBg = StampOcrBg,
    stampOther = StampOther,
    stampOtherBg = StampOtherBg,
)

private val DarkExtendedColors = FolioExtendedColors(
    isDark = true,
    ruleSubtle = NightRule,
    ruleStrong = Color(0xFF474E5B),
    searchHighlight = SearchHighlightDark,
    stampPdf = StampPdfDark,
    stampPdfBg = StampPdfDarkBg,
    stampWord = StampWordDark,
    stampWordBg = StampWordDarkBg,
    stampText = StampTextDark,
    stampTextBg = StampTextDarkBg,
    stampCsv = StampCsvDark,
    stampCsvBg = StampCsvDarkBg,
    stampOcr = StampOcrDark,
    stampOcrBg = StampOcrDarkBg,
    stampOther = StampOtherDark,
    stampOtherBg = StampOtherDarkBg,
)

val LocalFolioColors = staticCompositionLocalOf { LightExtendedColors }

private val FolioLightColorScheme = lightColorScheme(
    primary = InkCobalt,
    onPrimary = Color.White,
    primaryContainer = InkCobaltContainer,
    onPrimaryContainer = InkCobaltOnContainer,
    secondary = InkPrimary,
    onSecondary = Color.White,
    secondaryContainer = PaperManila,
    onSecondaryContainer = InkPrimary,
    tertiary = SealVermilion,
    onTertiary = Color.White,
    tertiaryContainer = SealVermilionContainer,
    onTertiaryContainer = Color(0xFF4C1414),
    background = PaperCanvas,
    onBackground = InkPrimary,
    surface = PaperSheet,
    onSurface = InkPrimary,
    surfaceVariant = PaperManila,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = PaperSheet,
    surfaceContainerLow = Color(0xFFFAF8F4),
    surfaceContainer = PaperManila,
    surfaceContainerHigh = PaperStone,
    surfaceContainerHighest = Color(0xFFDFD8CA),
    outline = PaperRuleStrong,
    outlineVariant = PaperRule,
    error = SealVermilion,
    onError = Color.White,
)

private val FolioDarkColorScheme = darkColorScheme(
    primary = NightCobalt,
    onPrimary = Color(0xFF0E2346),
    primaryContainer = NightCobaltContainer,
    onPrimaryContainer = Color(0xFFD5E4FF),
    secondary = NightInk,
    onSecondary = NightCanvas,
    secondaryContainer = NightSurfaceHigh,
    onSecondaryContainer = NightInk,
    tertiary = StampPdfDark,
    onTertiary = Color(0xFF4A1414),
    tertiaryContainer = StampPdfDarkBg,
    onTertiaryContainer = Color(0xFFFCDAD8),
    background = NightCanvas,
    onBackground = NightInk,
    surface = NightSheet,
    onSurface = NightInk,
    surfaceVariant = NightSurfaceHigh,
    onSurfaceVariant = NightInkMuted,
    surfaceContainerLowest = Color(0xFF101215),
    surfaceContainerLow = NightSheet,
    surfaceContainer = NightSurfaceHigh,
    surfaceContainerHigh = Color(0xFF2E333B),
    surfaceContainerHighest = Color(0xFF383E48),
    outline = Color(0xFF4E5562),
    outlineVariant = NightRule,
    error = StampPdfDark,
    onError = Color(0xFF4A1414),
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Composable
fun FolioTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = if (darkTheme) FolioDarkColorScheme else FolioLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalFolioColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FolioTypography,
            shapes = FolioShapes,
            content = content,
        )
    }
}

object FolioThemeExtras {
    val colors: FolioExtendedColors
        @Composable get() = LocalFolioColors.current
}
