package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "downloader_prefs")

enum class ThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System")
}

data class EngineSettings(
    val maxConcurrentDownloads: Int = 2,
    val autoResumeOnNetworkRecovery: Boolean = true,
    val wifiOnlyDownloads: Boolean = false,
    val autoExportToGallery: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val lastNotifiedUpdateTag: String = ""
)

class AppPreferencesRepository(private val context: Context) {

    private object Keys {
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent_downloads")
        val AUTO_RESUME_NETWORK = booleanPreferencesKey("auto_resume_network")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only_downloads")
        val AUTO_EXPORT_GALLERY = booleanPreferencesKey("auto_export_gallery")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAST_NOTIFIED_UPDATE_TAG = stringPreferencesKey("last_notified_update_tag")
    }

    val settingsFlow: Flow<EngineSettings> = context.dataStore.data.map { prefs ->
        val rawTheme = prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.name
        val themeMode = runCatching { ThemeMode.valueOf(rawTheme) }.getOrDefault(ThemeMode.LIGHT)
        EngineSettings(
            maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT] ?: 2).coerceIn(1, 4),
            autoResumeOnNetworkRecovery = prefs[Keys.AUTO_RESUME_NETWORK] ?: true,
            wifiOnlyDownloads = prefs[Keys.WIFI_ONLY] ?: false,
            autoExportToGallery = prefs[Keys.AUTO_EXPORT_GALLERY] ?: true,
            themeMode = themeMode,
            lastNotifiedUpdateTag = prefs[Keys.LAST_NOTIFIED_UPDATE_TAG].orEmpty()
        )
    }

    suspend fun setMaxConcurrentDownloads(count: Int) {
        context.dataStore.edit { it[Keys.MAX_CONCURRENT] = count.coerceIn(1, 4) }
    }

    suspend fun setAutoResumeOnNetworkRecovery(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_RESUME_NETWORK] = enabled }
    }

    suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WIFI_ONLY] = enabled }
    }

    suspend fun setAutoExportToGallery(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_EXPORT_GALLERY] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLastNotifiedUpdateTag(tag: String) {
        context.dataStore.edit { it[Keys.LAST_NOTIFIED_UPDATE_TAG] = tag }
    }
}
