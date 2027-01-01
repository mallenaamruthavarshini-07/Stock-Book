package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.ui.theme.AmbienceMode
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.stockBookDataStore: DataStore<Preferences> by preferencesDataStore(name = "mystockbook_prefs")

data class UserSettings(
    val activeUserId: String? = null,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val languageCode: String = "bi", // "te", "en", or "bi"
    val ambienceMode: AmbienceMode = AmbienceMode.SUBTLE,
    val currencySymbol: String = "₹",
    val currencyCode: String = "INR",
    val defaultReorderLevel: Double = 5.0,
    val autoSyncEnabled: Boolean = true,
    val serverBaseUrl: String = BuildConfig.DEFAULT_API_BASE_URL,
    val lastSyncTimestamp: Long = 0L,
    val lastPullCursor: String = ""
)

class UserPreferences(private val context: Context) {

    private object Keys {
        val ACTIVE_USER_ID = stringPreferencesKey("active_user_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language_code")
        val AMBIENCE = stringPreferencesKey("ambience_mode")
        val CURRENCY_SYMBOL = stringPreferencesKey("currency_symbol")
        val CURRENCY_CODE = stringPreferencesKey("currency_code")
        val DEFAULT_REORDER = doublePreferencesKey("default_reorder_level")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync_enabled")
        val SERVER_URL = stringPreferencesKey("server_base_url")
        val LAST_SYNC_TS = longPreferencesKey("last_sync_timestamp")
        val LAST_PULL_CURSOR = stringPreferencesKey("last_pull_cursor")

        fun userCursorKey(userId: String) = stringPreferencesKey("pull_cursor_$userId")
        fun userSyncTsKey(userId: String) = longPreferencesKey("sync_ts_$userId")
    }

    val settingsFlow: Flow<UserSettings> = context.stockBookDataStore.data.map { prefs ->
        val activeUid = prefs[Keys.ACTIVE_USER_ID]
        val configuredUrl = prefs[Keys.SERVER_URL]
        val resolvedUrl = if (configuredUrl.isNullOrBlank()) BuildConfig.DEFAULT_API_BASE_URL else configuredUrl
        UserSettings(
            activeUserId = activeUid,
            themeMode = AppThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            languageCode = when (prefs[Keys.LANGUAGE]) { "en" -> "en"; "te" -> "bi"; "bi" -> "bi"; else -> "bi" },
            ambienceMode = AmbienceMode.fromKey(prefs[Keys.AMBIENCE]),
            currencySymbol = prefs[Keys.CURRENCY_SYMBOL] ?: "₹",
            currencyCode = prefs[Keys.CURRENCY_CODE] ?: "INR",
            defaultReorderLevel = prefs[Keys.DEFAULT_REORDER] ?: 5.0,
            autoSyncEnabled = prefs[Keys.AUTO_SYNC] ?: true,
            serverBaseUrl = resolvedUrl,
            lastSyncTimestamp = activeUid?.let { prefs[Keys.userSyncTsKey(it)] } ?: (prefs[Keys.LAST_SYNC_TS] ?: 0L),
            lastPullCursor = activeUid?.let { prefs[Keys.userCursorKey(it)] } ?: ""
        )
    }

    suspend fun getSyncCursor(userId: String): String {
        val prefs = context.stockBookDataStore.data.first()
        return prefs[Keys.userCursorKey(userId)] ?: "0"
    }

    suspend fun updateSyncCursor(userId: String, timestamp: Long, cursor: String) {
        context.stockBookDataStore.edit {
            it[Keys.userSyncTsKey(userId)] = timestamp
            it[Keys.userCursorKey(userId)] = cursor
            it[Keys.LAST_SYNC_TS] = timestamp
            it[Keys.LAST_PULL_CURSOR] = cursor
        }
    }

    suspend fun clearSyncCursor(userId: String) {
        context.stockBookDataStore.edit {
            it.remove(Keys.userCursorKey(userId))
            it.remove(Keys.userSyncTsKey(userId))
        }
    }

    suspend fun setActiveUserId(userId: String?) {
        context.stockBookDataStore.edit {
            if (userId == null) it.remove(Keys.ACTIVE_USER_ID)
            else it[Keys.ACTIVE_USER_ID] = userId
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.stockBookDataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setLanguage(code: String) {
        context.stockBookDataStore.edit { it[Keys.LANGUAGE] = code }
    }

    suspend fun setAmbienceMode(mode: AmbienceMode) {
        context.stockBookDataStore.edit { it[Keys.AMBIENCE] = mode.key }
    }

    suspend fun setCurrency(code: String, symbol: String) {
        context.stockBookDataStore.edit {
            it[Keys.CURRENCY_CODE] = code
            it[Keys.CURRENCY_SYMBOL] = symbol
        }
    }

    suspend fun setDefaultReorderLevel(level: Double) {
        context.stockBookDataStore.edit { it[Keys.DEFAULT_REORDER] = level.coerceAtLeast(0.0) }
    }

    suspend fun setAutoSync(enabled: Boolean) {
        context.stockBookDataStore.edit { it[Keys.AUTO_SYNC] = enabled }
    }

    suspend fun setServerUrl(url: String) {
        context.stockBookDataStore.edit { it[Keys.SERVER_URL] = url.trim().trimEnd('/') }
    }

    suspend fun updateSyncCursor(timestamp: Long, cursor: String) {
        val activeUid = context.stockBookDataStore.data.first()[Keys.ACTIVE_USER_ID]
        if (activeUid != null) {
            updateSyncCursor(activeUid, timestamp, cursor)
        } else {
            context.stockBookDataStore.edit {
                it[Keys.LAST_SYNC_TS] = timestamp
                it[Keys.LAST_PULL_CURSOR] = cursor
            }
        }
    }
}
