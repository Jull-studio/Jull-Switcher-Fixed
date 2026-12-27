package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sessionPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "session_switcher_prefs",
)

/**
 * Local DataStore preferences for client-only settings (never stores passwords or cookies).
 */
class AppPreferences(private val context: Context) {

    val appLockEnabled: Flow<Boolean> = context.sessionPrefsDataStore.data.map { prefs ->
        prefs[KEY_APP_LOCK_ENABLED] ?: false
    }

    val keepAliveEnabled: Flow<Boolean> = context.sessionPrefsDataStore.data.map { prefs ->
        prefs[KEY_KEEP_ALIVE_ENABLED] ?: false
    }

    /**
     * Defaults ON when App Lock is enabled unless explicitly configured by the user.
     */
    val flagSecureEnabled: Flow<Boolean> = context.sessionPrefsDataStore.data.map { prefs ->
        val explicit = prefs[KEY_FLAG_SECURE_CONFIGURED] ?: false
        if (explicit) {
            prefs[KEY_FLAG_SECURE_ENABLED] ?: false
        } else {
            prefs[KEY_APP_LOCK_ENABLED] ?: false
        }
    }

    val webDarkModeEnabled: Flow<Boolean> = context.sessionPrefsDataStore.data.map { prefs ->
        prefs[KEY_WEB_DARK_MODE] ?: true
    }

    val thirdPartyCookiesEnabled: Flow<Boolean> = context.sessionPrefsDataStore.data.map { prefs ->
        prefs[KEY_THIRD_PARTY_COOKIES] ?: true
    }

    val starterAppsSeeded: Flow<Boolean> = context.sessionPrefsDataStore.data.map { prefs ->
        prefs[KEY_STARTER_APPS_SEEDED] ?: false
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.sessionPrefsDataStore.edit { prefs ->
            prefs[KEY_APP_LOCK_ENABLED] = enabled
            if (enabled && prefs[KEY_FLAG_SECURE_CONFIGURED] != true) {
                prefs[KEY_FLAG_SECURE_ENABLED] = true
            }
        }
    }

    suspend fun setKeepAliveEnabled(enabled: Boolean) {
        context.sessionPrefsDataStore.edit { prefs ->
            prefs[KEY_KEEP_ALIVE_ENABLED] = enabled
        }
    }

    suspend fun setFlagSecureEnabled(enabled: Boolean) {
        context.sessionPrefsDataStore.edit { prefs ->
            prefs[KEY_FLAG_SECURE_CONFIGURED] = true
            prefs[KEY_FLAG_SECURE_ENABLED] = enabled
        }
    }

    suspend fun setWebDarkModeEnabled(enabled: Boolean) {
        context.sessionPrefsDataStore.edit { prefs ->
            prefs[KEY_WEB_DARK_MODE] = enabled
        }
    }

    suspend fun setThirdPartyCookiesEnabled(enabled: Boolean) {
        context.sessionPrefsDataStore.edit { prefs ->
            prefs[KEY_THIRD_PARTY_COOKIES] = enabled
        }
    }

    suspend fun setStarterAppsSeeded(seeded: Boolean) {
        context.sessionPrefsDataStore.edit { prefs ->
            prefs[KEY_STARTER_APPS_SEEDED] = seeded
        }
    }

    companion object {
        private val KEY_APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        private val KEY_KEEP_ALIVE_ENABLED = booleanPreferencesKey("keep_alive_enabled")
        private val KEY_FLAG_SECURE_ENABLED = booleanPreferencesKey("flag_secure_enabled")
        private val KEY_FLAG_SECURE_CONFIGURED = booleanPreferencesKey("flag_secure_configured")
        private val KEY_WEB_DARK_MODE = booleanPreferencesKey("web_dark_mode_enabled")
        private val KEY_THIRD_PARTY_COOKIES = booleanPreferencesKey("third_party_cookies_enabled")
        private val KEY_STARTER_APPS_SEEDED = booleanPreferencesKey("starter_apps_seeded")
    }
}
