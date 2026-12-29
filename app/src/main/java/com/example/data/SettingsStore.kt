package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "board_arena_prefs")

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val extraRollOnSixSnakes: Boolean = true,
    val playerName: String = "Player 1"
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val EXTRA_ROLL_SNAKES = booleanPreferencesKey("extra_roll_snakes")
        val PLAYER_NAME = stringPreferencesKey("player_name")
    }

    val preferencesFlow: Flow<UserPreferences> = context.settingsDataStore.data.map { prefs ->
        val rawTheme = prefs[Keys.THEME_MODE]
        UserPreferences(
            themeMode = ThemeMode.entries.firstOrNull { it.name == rawTheme } ?: ThemeMode.DARK,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            extraRollOnSixSnakes = prefs[Keys.EXTRA_ROLL_SNAKES] ?: true,
            playerName = prefs[Keys.PLAYER_NAME] ?: "Player 1"
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setExtraRollOnSixSnakes(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.EXTRA_ROLL_SNAKES] = enabled }
    }

    suspend fun setPlayerName(name: String) {
        val clean = name.trim().ifBlank { "Player 1" }.take(24)
        context.settingsDataStore.edit { it[Keys.PLAYER_NAME] = clean }
    }
}
