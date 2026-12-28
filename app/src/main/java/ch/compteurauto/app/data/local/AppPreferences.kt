package ch.compteurauto.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import ch.compteurauto.app.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "compteur_prefs")

data class DisplayPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val keepScreenOn: Boolean = true
)

class AppPreferencesRepository(private val context: Context) {

    private val keyTheme = stringPreferencesKey("theme_mode")
    private val keyKeepScreenOn = booleanPreferencesKey("keep_screen_on")

    val preferencesFlow: Flow<DisplayPreferences> = context.dataStore.data.map { prefs ->
        val mode = prefs[keyTheme]?.let { raw ->
            runCatching { ThemeMode.valueOf(raw) }.getOrNull()
        } ?: ThemeMode.SYSTEM
        val keepOn = prefs[keyKeepScreenOn] ?: true
        DisplayPreferences(themeMode = mode, keepScreenOn = keepOn)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[keyTheme] = mode.name }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.dataStore.edit { it[keyKeepScreenOn] = enabled }
    }
}
