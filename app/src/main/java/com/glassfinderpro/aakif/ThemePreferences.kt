package com.glassfinderpro.aakif

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.runtime.Immutable
import java.io.File

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "theme_prefs")

@Immutable
data class ScanHistoryRecord(
    val imei: String,
    val make: String?,
    val model: String?,
    val timestamp: Long
)

class ThemePreferences(private val context: Context) {
    companion object {
        val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        val ACCENT_COLOR_KEY = stringPreferencesKey("accent_color")
        val CARD_STYLE_KEY = stringPreferencesKey("card_style")
        val CORNER_RADIUS_KEY = intPreferencesKey("corner_radius")
        val FONT_SIZE_KEY = stringPreferencesKey("font_size")
        val IS_COMPACT_KEY = booleanPreferencesKey("is_compact")
        val FAST_MODE_KEY = booleanPreferencesKey("fast_mode")
        val SMOOTH_ANIMATIONS_KEY = booleanPreferencesKey("smooth_animations")
        val REDUCE_ANIMATIONS_KEY = booleanPreferencesKey("reduce_animations")
        val NO_SEARCH_HISTORY_KEY = booleanPreferencesKey("no_search_history")
        val HAS_SEEN_TIPS_KEY = booleanPreferencesKey("has_seen_tips")

        // Part 4 Appearance
        val LANGUAGE_KEY = stringPreferencesKey("app_language")
        val HAPTIC_ENABLED_KEY = booleanPreferencesKey("haptic_feedback_enabled")

        // Part 4 Copy & Share
        val INCLUDE_DETAILS_SHARE_KEY = booleanPreferencesKey("include_details_share")
        val SHARE_METHOD_KEY = stringPreferencesKey("share_method") // "whatsapp" or "system"
        val SHARE_ALL_SEPARATOR_KEY = stringPreferencesKey("share_all_separator") // "blank", "line", "numbered"

        // Part 4 Scanner (IMEI)
        val AUTO_SEARCH_AFTER_SCAN_KEY = booleanPreferencesKey("auto_search_after_scan")
        val SCANNER_FLASHLIGHT_KEY = booleanPreferencesKey("scanner_flashlight_default")
        val SCANNER_FEEDBACK_KEY = booleanPreferencesKey("scanner_feedback_enabled")
        val SAVE_SCAN_HISTORY_KEY = booleanPreferencesKey("save_scan_history")
        val SCAN_HISTORY_KEY = stringPreferencesKey("scan_history_json")

        // Part 4 Performance & Data
        val AUTO_REFRESH_INTERVAL_KEY = stringPreferencesKey("auto_refresh_interval") // "off", "daily", "weekly"
        val UPDATE_ON_WIFI_ONLY_KEY = booleanPreferencesKey("update_on_wifi_only")
        val LAST_UPDATED_TIME_KEY = longPreferencesKey("last_updated_time")
        val SHOW_OFFLINE_INDICATOR_KEY = booleanPreferencesKey("show_offline_indicator")

        // Part 4 Privacy & Security
        val APP_LOCK_ENABLED_KEY = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_PIN_KEY = stringPreferencesKey("app_lock_pin")

        // Voice Search
        val VOICE_SEARCH_ENABLED_KEY = booleanPreferencesKey("voice_search_enabled")

        // Self-Update Checker
        val LAST_UPDATE_CHECK_TIME_KEY = longPreferencesKey("last_update_check_time")
        val SKIPPED_VERSION_KEY = stringPreferencesKey("skipped_version")
        val CACHED_RELEASE_NOTES_KEY = stringPreferencesKey("cached_release_notes")
        val CACHED_RELEASE_VERSION_KEY = stringPreferencesKey("cached_release_version")
    }

    // Appearance
    val themeMode: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[THEME_MODE_KEY] ?: "system"
    }

    val accentColor: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[ACCENT_COLOR_KEY] ?: "coral"
    }

    val cardStyle: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[CARD_STYLE_KEY] ?: "neo"
    }

    val cornerRadius: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[CORNER_RADIUS_KEY] ?: 24
    }

    val fontSize: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[FONT_SIZE_KEY] ?: "medium"
    }

    val isCompact: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[IS_COMPACT_KEY] ?: false
    }

    val language: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[LANGUAGE_KEY] ?: "en"
    }

    val hapticEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[HAPTIC_ENABLED_KEY] ?: true
    }

    // Copy & Share
    val includeDetailsShare: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[INCLUDE_DETAILS_SHARE_KEY] ?: false
    }

    val shareMethod: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[SHARE_METHOD_KEY] ?: "whatsapp"
    }

    val shareAllSeparator: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[SHARE_ALL_SEPARATOR_KEY] ?: "blank"
    }

    // Scanner
    val autoSearchAfterScan: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[AUTO_SEARCH_AFTER_SCAN_KEY] ?: false
    }

    val scannerFlashlight: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[SCANNER_FLASHLIGHT_KEY] ?: false
    }

    val scannerFeedback: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[SCANNER_FEEDBACK_KEY] ?: true
    }

    val saveScanHistory: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[SAVE_SCAN_HISTORY_KEY] ?: true
    }

    val scanHistory: Flow<List<ScanHistoryRecord>> = context.dataStore.data.map { preferences ->
        val raw = preferences[SCAN_HISTORY_KEY] ?: "[]"
        try {
            val arr = JSONArray(raw)
            val list = mutableListOf<ScanHistoryRecord>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    ScanHistoryRecord(
                        imei = obj.getString("imei"),
                        make = if (obj.has("make") && !obj.isNull("make")) obj.getString("make") else null,
                        model = if (obj.has("model") && !obj.isNull("model")) obj.getString("model") else null,
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    // Performance & Data
    val fastMode: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[FAST_MODE_KEY] ?: true
    }

    val smoothAnimations: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[SMOOTH_ANIMATIONS_KEY] ?: true
    }

    val reduceAnimations: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[REDUCE_ANIMATIONS_KEY] ?: false
    }

    val autoRefreshInterval: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[AUTO_REFRESH_INTERVAL_KEY] ?: "off"
    }

    val updateOnWifiOnly: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[UPDATE_ON_WIFI_ONLY_KEY] ?: false
    }

    val lastUpdatedTime: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[LAST_UPDATED_TIME_KEY] ?: System.currentTimeMillis()
    }

    val showOfflineIndicator: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[SHOW_OFFLINE_INDICATOR_KEY] ?: true
    }

    // Privacy & Security
    val noSearchHistory: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[NO_SEARCH_HISTORY_KEY] ?: false
    }

    val appLockEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[APP_LOCK_ENABLED_KEY] ?: false
    }

    val appLockPin: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[APP_LOCK_PIN_KEY] ?: ""
    }

    // First time tips
    val hasSeenTips: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[HAS_SEEN_TIPS_KEY] ?: false
    }

    // Voice Search
    val voiceSearchEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[VOICE_SEARCH_ENABLED_KEY] ?: true
    }

    // Self-Update Checker
    val lastUpdateCheckTime: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[LAST_UPDATE_CHECK_TIME_KEY] ?: 0L
    }

    val skippedVersion: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[SKIPPED_VERSION_KEY] ?: ""
    }

    val cachedReleaseNotes: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[CACHED_RELEASE_NOTES_KEY] ?: ""
    }

    val cachedReleaseVersion: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[CACHED_RELEASE_VERSION_KEY] ?: ""
    }

    // Setters
    suspend fun setLastUpdateCheckTime(timestamp: Long) {
        context.dataStore.edit { preferences ->
            preferences[LAST_UPDATE_CHECK_TIME_KEY] = timestamp
        }
    }

    suspend fun setSkippedVersion(version: String) {
        context.dataStore.edit { preferences ->
            preferences[SKIPPED_VERSION_KEY] = version.trim()
        }
    }

    suspend fun setCachedReleaseInfo(version: String, notes: String) {
        context.dataStore.edit { preferences ->
            preferences[CACHED_RELEASE_VERSION_KEY] = version.trim()
            preferences[CACHED_RELEASE_NOTES_KEY] = notes
        }
    }

    suspend fun setVoiceSearchEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[VOICE_SEARCH_ENABLED_KEY] = enabled
        }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { preferences ->
            preferences[THEME_MODE_KEY] = mode
        }
    }

    suspend fun setAccentColor(color: String) {
        context.dataStore.edit { preferences ->
            preferences[ACCENT_COLOR_KEY] = color
        }
    }

    suspend fun setCardStyle(style: String) {
        context.dataStore.edit { preferences ->
            preferences[CARD_STYLE_KEY] = style
        }
    }

    suspend fun setCornerRadius(radius: Int) {
        context.dataStore.edit { preferences ->
            preferences[CORNER_RADIUS_KEY] = radius
        }
    }

    suspend fun setFontSize(size: String) {
        context.dataStore.edit { preferences ->
            preferences[FONT_SIZE_KEY] = size
        }
    }

    suspend fun setIsCompact(compact: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[IS_COMPACT_KEY] = compact
        }
    }

    suspend fun setLanguage(lang: String) {
        context.dataStore.edit { preferences ->
            preferences[LANGUAGE_KEY] = lang
        }
    }

    suspend fun setHapticEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[HAPTIC_ENABLED_KEY] = enabled
        }
    }

    suspend fun setIncludeDetailsShare(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[INCLUDE_DETAILS_SHARE_KEY] = enabled
        }
    }

    suspend fun setShareMethod(method: String) {
        context.dataStore.edit { preferences ->
            preferences[SHARE_METHOD_KEY] = method
        }
    }

    suspend fun setShareAllSeparator(separator: String) {
        context.dataStore.edit { preferences ->
            preferences[SHARE_ALL_SEPARATOR_KEY] = separator
        }
    }

    suspend fun setAutoSearchAfterScan(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[AUTO_SEARCH_AFTER_SCAN_KEY] = enabled
        }
    }

    suspend fun setScannerFlashlight(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SCANNER_FLASHLIGHT_KEY] = enabled
        }
    }

    suspend fun setScannerFeedback(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SCANNER_FEEDBACK_KEY] = enabled
        }
    }

    suspend fun setSaveScanHistory(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SAVE_SCAN_HISTORY_KEY] = enabled
        }
    }

    suspend fun addScanHistoryRecord(record: ScanHistoryRecord) {
        context.dataStore.edit { preferences ->
            val raw = preferences[SCAN_HISTORY_KEY] ?: "[]"
            try {
                val arr = JSONArray(raw)
                val newArr = JSONArray()
                val newObj = JSONObject().apply {
                    put("imei", record.imei)
                    put("make", record.make ?: "")
                    put("model", record.model ?: "")
                    put("timestamp", record.timestamp)
                }
                newArr.put(newObj)
                // keep up to 50 entries
                for (i in 0 until minOf(arr.length(), 49)) {
                    val item = arr.getJSONObject(i)
                    if (item.getString("imei") != record.imei) {
                        newArr.put(item)
                    }
                }
                preferences[SCAN_HISTORY_KEY] = newArr.toString()
            } catch (_: Exception) {}
        }
    }

    suspend fun clearScanHistory() {
        context.dataStore.edit { preferences ->
            preferences[SCAN_HISTORY_KEY] = "[]"
        }
    }

    suspend fun setFastMode(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[FAST_MODE_KEY] = enabled
        }
    }

    suspend fun setSmoothAnimations(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SMOOTH_ANIMATIONS_KEY] = enabled
            if (enabled) {
                preferences[REDUCE_ANIMATIONS_KEY] = false
            }
        }
    }

    suspend fun setReduceAnimations(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[REDUCE_ANIMATIONS_KEY] = enabled
            if (enabled) {
                preferences[SMOOTH_ANIMATIONS_KEY] = false
            }
        }
    }

    suspend fun setAutoRefreshInterval(interval: String) {
        context.dataStore.edit { preferences ->
            preferences[AUTO_REFRESH_INTERVAL_KEY] = interval
        }
    }

    suspend fun setUpdateOnWifiOnly(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[UPDATE_ON_WIFI_ONLY_KEY] = enabled
        }
    }

    suspend fun setLastUpdatedTime(timestamp: Long) {
        context.dataStore.edit { preferences ->
            preferences[LAST_UPDATED_TIME_KEY] = timestamp
        }
    }

    suspend fun setShowOfflineIndicator(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SHOW_OFFLINE_INDICATOR_KEY] = enabled
        }
    }

    suspend fun setNoSearchHistory(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[NO_SEARCH_HISTORY_KEY] = enabled
        }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[APP_LOCK_ENABLED_KEY] = enabled
        }
    }

    suspend fun setAppLockPin(pin: String) {
        context.dataStore.edit { preferences ->
            preferences[APP_LOCK_PIN_KEY] = pin
        }
    }

    suspend fun setHasSeenTips(seen: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[HAS_SEEN_TIPS_KEY] = seen
        }
    }

    suspend fun clearCache(): Long = withContext(Dispatchers.IO) {
        var bytesFreed = 0L
        fun getDirSize(dir: File): Long {
            var size = 0L
            dir.listFiles()?.forEach { file ->
                size += if (file.isDirectory) getDirSize(file) else file.length()
            }
            return size
        }

        try {
            bytesFreed += getDirSize(context.cacheDir)
            context.cacheDir.deleteRecursively()
            context.cacheDir.mkdirs()
        } catch (_: Exception) {}

        try {
            context.externalCacheDir?.let { extCache ->
                bytesFreed += getDirSize(extCache)
                extCache.deleteRecursively()
                extCache.mkdirs()
            }
        } catch (_: Exception) {}

        bytesFreed
    }

    suspend fun clearAppData() = withContext(Dispatchers.IO) {
        try {
            AppDatabase.getDatabase(context).searchDao().clearAll()
        } catch (_: Exception) {}
        try {
            context.cacheDir.deleteRecursively()
            context.cacheDir.mkdirs()
        } catch (_: Exception) {}
    }

    suspend fun calculateTotalStorageUsed(): Long = withContext(Dispatchers.IO) {
        var size = 0L
        fun getDirSize(dir: File?): Long {
            if (dir == null || !dir.exists()) return 0L
            var total = 0L
            dir.listFiles()?.forEach { file ->
                total += if (file.isDirectory) getDirSize(file) else file.length()
            }
            return total
        }
        size += getDirSize(context.cacheDir)
        size += getDirSize(context.externalCacheDir)
        size += getDirSize(context.filesDir)
        size
    }

    suspend fun exportSettingsJson(): String = withContext(Dispatchers.IO) {
        val prefs = context.dataStore.data.first()
        val json = JSONObject()
        json.put("theme_mode", prefs[THEME_MODE_KEY] ?: "system")
        json.put("accent_color", prefs[ACCENT_COLOR_KEY] ?: "coral")
        json.put("card_style", prefs[CARD_STYLE_KEY] ?: "neo")
        json.put("corner_radius", prefs[CORNER_RADIUS_KEY] ?: 24)
        json.put("font_size", prefs[FONT_SIZE_KEY] ?: "medium")
        json.put("is_compact", prefs[IS_COMPACT_KEY] ?: false)
        json.put("app_language", prefs[LANGUAGE_KEY] ?: "en")
        json.put("haptic_feedback_enabled", prefs[HAPTIC_ENABLED_KEY] ?: true)
        json.put("include_details_share", prefs[INCLUDE_DETAILS_SHARE_KEY] ?: false)
        json.put("share_method", prefs[SHARE_METHOD_KEY] ?: "whatsapp")
        json.put("share_all_separator", prefs[SHARE_ALL_SEPARATOR_KEY] ?: "blank")
        json.put("auto_search_after_scan", prefs[AUTO_SEARCH_AFTER_SCAN_KEY] ?: false)
        json.put("scanner_flashlight_default", prefs[SCANNER_FLASHLIGHT_KEY] ?: false)
        json.put("scanner_feedback_enabled", prefs[SCANNER_FEEDBACK_KEY] ?: true)
        json.put("save_scan_history", prefs[SAVE_SCAN_HISTORY_KEY] ?: true)
        json.put("fast_mode", prefs[FAST_MODE_KEY] ?: true)
        json.put("smooth_animations", prefs[SMOOTH_ANIMATIONS_KEY] ?: true)
        json.put("reduce_animations", prefs[REDUCE_ANIMATIONS_KEY] ?: false)
        json.put("no_search_history", prefs[NO_SEARCH_HISTORY_KEY] ?: false)
        json.put("auto_refresh_interval", prefs[AUTO_REFRESH_INTERVAL_KEY] ?: "off")
        json.put("update_on_wifi_only", prefs[UPDATE_ON_WIFI_ONLY_KEY] ?: false)
        json.put("show_offline_indicator", prefs[SHOW_OFFLINE_INDICATOR_KEY] ?: true)
        json.put("voice_search_enabled", prefs[VOICE_SEARCH_ENABLED_KEY] ?: true)
        json.toString(2)
    }

    suspend fun importSettingsJson(jsonStr: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject(jsonStr)
            context.dataStore.edit { prefs ->
                if (json.has("theme_mode")) prefs[THEME_MODE_KEY] = json.getString("theme_mode")
                if (json.has("accent_color")) prefs[ACCENT_COLOR_KEY] = json.getString("accent_color")
                if (json.has("card_style")) prefs[CARD_STYLE_KEY] = json.getString("card_style")
                if (json.has("corner_radius")) prefs[CORNER_RADIUS_KEY] = json.getInt("corner_radius")
                if (json.has("font_size")) prefs[FONT_SIZE_KEY] = json.getString("font_size")
                if (json.has("is_compact")) prefs[IS_COMPACT_KEY] = json.getBoolean("is_compact")
                if (json.has("app_language")) prefs[LANGUAGE_KEY] = json.getString("app_language")
                if (json.has("haptic_feedback_enabled")) prefs[HAPTIC_ENABLED_KEY] = json.getBoolean("haptic_feedback_enabled")
                if (json.has("include_details_share")) prefs[INCLUDE_DETAILS_SHARE_KEY] = json.getBoolean("include_details_share")
                if (json.has("share_method")) prefs[SHARE_METHOD_KEY] = json.getString("share_method")
                if (json.has("share_all_separator")) prefs[SHARE_ALL_SEPARATOR_KEY] = json.getString("share_all_separator")
                if (json.has("auto_search_after_scan")) prefs[AUTO_SEARCH_AFTER_SCAN_KEY] = json.getBoolean("auto_search_after_scan")
                if (json.has("scanner_flashlight_default")) prefs[SCANNER_FLASHLIGHT_KEY] = json.getBoolean("scanner_flashlight_default")
                if (json.has("scanner_feedback_enabled")) prefs[SCANNER_FEEDBACK_KEY] = json.getBoolean("scanner_feedback_enabled")
                if (json.has("save_scan_history")) prefs[SAVE_SCAN_HISTORY_KEY] = json.getBoolean("save_scan_history")
                if (json.has("fast_mode")) prefs[FAST_MODE_KEY] = json.getBoolean("fast_mode")
                if (json.has("smooth_animations")) prefs[SMOOTH_ANIMATIONS_KEY] = json.getBoolean("smooth_animations")
                if (json.has("reduce_animations")) prefs[REDUCE_ANIMATIONS_KEY] = json.getBoolean("reduce_animations")
                if (json.has("no_search_history")) prefs[NO_SEARCH_HISTORY_KEY] = json.getBoolean("no_search_history")
                if (json.has("auto_refresh_interval")) prefs[AUTO_REFRESH_INTERVAL_KEY] = json.getString("auto_refresh_interval")
                if (json.has("update_on_wifi_only")) prefs[UPDATE_ON_WIFI_ONLY_KEY] = json.getBoolean("update_on_wifi_only")
                if (json.has("show_offline_indicator")) prefs[SHOW_OFFLINE_INDICATOR_KEY] = json.getBoolean("show_offline_indicator")
                if (json.has("voice_search_enabled")) prefs[VOICE_SEARCH_ENABLED_KEY] = json.getBoolean("voice_search_enabled")
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun resetToDefaults() {
        context.dataStore.edit { prefs ->
            prefs[THEME_MODE_KEY] = "system"
            prefs[ACCENT_COLOR_KEY] = "coral"
            prefs[CARD_STYLE_KEY] = "neo"
            prefs[CORNER_RADIUS_KEY] = 24
            prefs[FONT_SIZE_KEY] = "medium"
            prefs[IS_COMPACT_KEY] = false
            prefs[LANGUAGE_KEY] = "en"
            prefs[HAPTIC_ENABLED_KEY] = true
            prefs[INCLUDE_DETAILS_SHARE_KEY] = false
            prefs[SHARE_METHOD_KEY] = "whatsapp"
            prefs[SHARE_ALL_SEPARATOR_KEY] = "blank"
            prefs[AUTO_SEARCH_AFTER_SCAN_KEY] = false
            prefs[SCANNER_FLASHLIGHT_KEY] = false
            prefs[SCANNER_FEEDBACK_KEY] = true
            prefs[SAVE_SCAN_HISTORY_KEY] = true
            prefs[FAST_MODE_KEY] = true
            prefs[SMOOTH_ANIMATIONS_KEY] = true
            prefs[REDUCE_ANIMATIONS_KEY] = false
            prefs[NO_SEARCH_HISTORY_KEY] = false
            prefs[AUTO_REFRESH_INTERVAL_KEY] = "off"
            prefs[UPDATE_ON_WIFI_ONLY_KEY] = false
            prefs[SHOW_OFFLINE_INDICATOR_KEY] = true
            prefs[VOICE_SEARCH_ENABLED_KEY] = true
        }
    }
}
