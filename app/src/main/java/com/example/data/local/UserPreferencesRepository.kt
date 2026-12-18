package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import com.example.data.remote.TargetExam
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.academyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "life_science_academy_prefs"
)

data class ReaderPreferences(
    val themeMode: ThemeMode = ThemeMode.HIGH_CONTRAST_DARK,
    val readerFontScale: Int = 100,
    val recentSearches: List<String> = emptyList(),
    val targetExam: TargetExam = TargetExam.CSIR_NET,
    val dailyGoalMinutes: Int = 45
)

class UserPreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.academyDataStore

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TARGET_EXAM = stringPreferencesKey("local_target_exam")
        val DAILY_GOAL = intPreferencesKey("local_daily_goal")
        val READER_FONT_SCALE = intPreferencesKey("reader_font_scale")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
        val HAS_SEEN_INTRO = booleanPreferencesKey("has_seen_intro_video")
        val HAS_SEEN_TESTIMONIALS = booleanPreferencesKey("has_seen_testimonials")
    }

    val hasSeenIntroFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.HAS_SEEN_INTRO] ?: false
    }

    suspend fun markIntroSeen() {
        dataStore.edit { it[Keys.HAS_SEEN_INTRO] = true }
    }

    // Existing installs default to "seen"; only the first intro completion queues this new screen.
    val hasSeenTestimonialsFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.HAS_SEEN_TESTIMONIALS] ?: true
    }

    suspend fun completeIntroAndQueueTestimonials() {
        dataStore.edit { prefs ->
            prefs[Keys.HAS_SEEN_INTRO] = true
            prefs[Keys.HAS_SEEN_TESTIMONIALS] = false
        }
    }

    suspend fun markTestimonialsSeen() {
        dataStore.edit { it[Keys.HAS_SEEN_TESTIMONIALS] = true }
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
            recentSearches = searches,
            targetExam = TargetExam.fromWire(prefs[Keys.TARGET_EXAM]),
            dailyGoalMinutes = (prefs[Keys.DAILY_GOAL] ?: 45).coerceIn(15,480)
        )
    }

    suspend fun setTargetExam(exam: TargetExam) { dataStore.edit { it[Keys.TARGET_EXAM] = exam.name } }
    suspend fun setDailyGoal(minutes: Int) { dataStore.edit { it[Keys.DAILY_GOAL] = minutes.coerceIn(15,480) } }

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
