package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.academyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "life_science_academy_prefs"
)

data class ReaderPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val readerFontScale: Int = 100,
    val recentSearches: List<String> = emptyList()
)

class UserPreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.academyDataStore

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val READER_FONT_SCALE = intPreferencesKey("reader_font_scale")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
    }

    val preferencesFlow: Flow<ReaderPreferences> = dataStore.data.map { prefs ->
        val mode = ThemeMode.fromStored(prefs[Keys.THEME_MODE])
        val scale = (prefs[Keys.READER_FONT_SCALE] ?: 100).coerceIn(85, 140)
        val rawSearches = prefs[Keys.RECENT_SEARCHES].orEmpty()
        val searches = rawSearches
            .split("|")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(6)
        ReaderPreferences(
            themeMode = mode,
            readerFontScale = scale,
            recentSearches = searches
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setReaderFontScale(scale: Int) {
        dataStore.edit { it[Keys.READER_FONT_SCALE] = scale.coerceIn(85, 140) }
    }

    suspend fun addRecentSearch(query: String) {
        val cleaned = query.trim().replace("|", "")
        if (cleaned.length < 2) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_SEARCHES]
                .orEmpty()
                .split("|")
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals(cleaned, ignoreCase = true) }
            val updated = (listOf(cleaned) + current).take(6)
            prefs[Keys.RECENT_SEARCHES] = updated.joinToString("|")
        }
    }

    suspend fun clearRecentSearches() {
        dataStore.edit { it.remove(Keys.RECENT_SEARCHES) }
    }
}
