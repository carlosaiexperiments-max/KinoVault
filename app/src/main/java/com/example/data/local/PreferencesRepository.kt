package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "kinovault_prefs")

class PreferencesRepository(private val context: Context) {
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val noticeDismissedKey = booleanPreferencesKey("personal_notice_dismissed")
    private val customUserAgentKey = stringPreferencesKey("custom_user_agent")

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        runCatching {
            ThemeMode.valueOf(prefs[themeModeKey] ?: ThemeMode.DARK.name)
        }.getOrDefault(ThemeMode.DARK)
    }

    val personalNoticeDismissed: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[noticeDismissedKey] ?: false
    }

    val customUserAgent: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[customUserAgentKey] ?: DEFAULT_USER_AGENT
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[themeModeKey] = mode.name }
    }

    suspend fun setPersonalNoticeDismissed(dismissed: Boolean) {
        context.dataStore.edit { it[noticeDismissedKey] = dismissed }
    }

    suspend fun setCustomUserAgent(ua: String) {
        context.dataStore.edit {
            it[customUserAgentKey] = ua.trim().ifEmpty { DEFAULT_USER_AGENT }
        }
    }

    companion object {
        const val DEFAULT_USER_AGENT = "KinoVault/1.0 (Android; Personal On-Device Media Player)"
    }
}
