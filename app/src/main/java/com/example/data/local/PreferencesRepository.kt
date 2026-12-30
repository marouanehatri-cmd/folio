package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ExportPageSize
import com.example.data.model.ExportTypography
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.folioDataStore by preferencesDataStore(name = "folio_preferences")

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultPageSize: ExportPageSize = ExportPageSize.A4,
    val defaultTypography: ExportTypography = ExportTypography.SERIF,
    val readingFontScale: Float = 1.0f,
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PAGE_SIZE = stringPreferencesKey("default_page_size")
        val TYPOGRAPHY = stringPreferencesKey("default_typography")
        val READING_SCALE = floatPreferencesKey("reading_font_scale")
    }

    val preferences: Flow<UserPreferences> = context.folioDataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]?.let { raw ->
            ThemeMode.entries.firstOrNull { it.name == raw }
        } ?: ThemeMode.SYSTEM
        val pageSize = prefs[Keys.PAGE_SIZE]?.let { raw ->
            ExportPageSize.entries.firstOrNull { it.name == raw }
        } ?: ExportPageSize.A4
        val typography = prefs[Keys.TYPOGRAPHY]?.let { raw ->
            ExportTypography.entries.firstOrNull { it.name == raw }
        } ?: ExportTypography.SERIF
        val scale = (prefs[Keys.READING_SCALE] ?: 1.0f).coerceIn(0.85f, 1.5f)
        UserPreferences(theme, pageSize, typography, scale)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.folioDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultPageSize(size: ExportPageSize) {
        context.folioDataStore.edit { it[Keys.PAGE_SIZE] = size.name }
    }

    suspend fun setDefaultTypography(typography: ExportTypography) {
        context.folioDataStore.edit { it[Keys.TYPOGRAPHY] = typography.name }
    }

    suspend fun setReadingFontScale(scale: Float) {
        context.folioDataStore.edit { it[Keys.READING_SCALE] = scale.coerceIn(0.85f, 1.5f) }
    }
}
