package com.playwithmy.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.hubDataStore by preferencesDataStore(name = "playwithmy_hub_prefs")

enum class HubLanguage { PL, EN }

enum class HubTheme { SYSTEM, LIGHT, DARK, SEPIA, AMOLED }

data class HubSettings(
    val language: HubLanguage = HubLanguage.PL,
    val theme: HubTheme = HubTheme.SYSTEM
)

class HubRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("hub_language")
        val THEME = stringPreferencesKey("hub_theme")
    }

    val settingsFlow: Flow<HubSettings> = context.hubDataStore.data.map { prefs ->
        HubSettings(
            language = prefs[Keys.LANGUAGE]?.let { runCatching { HubLanguage.valueOf(it) }.getOrNull() }
                ?: HubLanguage.PL,
            theme = prefs[Keys.THEME]?.let { runCatching { HubTheme.valueOf(it) }.getOrNull() }
                ?: HubTheme.SYSTEM
        )
    }

    suspend fun updateSettings(settings: HubSettings) {
        context.hubDataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = settings.language.name
            prefs[Keys.THEME] = settings.theme.name
        }
    }
}
