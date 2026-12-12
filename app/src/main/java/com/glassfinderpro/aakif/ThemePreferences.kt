package com.glassfinderpro.aakif

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.glassfinderpro.aakif.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "theme_prefs")

@Immutable
data class ScanHistoryRecord(
    val imei: String,
    val make: String?,
    val model: String?,
    val timestamp: Long
)

@Immutable
data class StorageBreakdown(
    val httpCacheBytes: Long = 0L,
    val imageCacheBytes: Long = 0L,
    val searchDbBytes: Long = 0L,
    val aiModelsBytes: Long = 0L,
    val otherBytes: Long = 0L
) {
    val totalBytes: Long
        get() = httpCacheBytes + imageCacheBytes + searchDbBytes + aiModelsBytes + otherBytes
}

@Immutable
data class CachedReleaseHttpMeta(
    val etag: String = "",
    val lastModified: String = "",
    val rawJson: String = ""
)

class ThemePreferences(private val context: Context) {
    companion object {
        private const val BOOT_PREFS_NAME = "glass_finder_boot_ui"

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

        val MOTION_PROFILE_KEY = stringPreferencesKey("motion_profile")
        val HIGH_REFRESH_RATE_KEY = booleanPreferencesKey("high_refresh_rate")
        val NEO_STYLE_PRESET_KEY = stringPreferencesKey("neo_style_preset")
        val GRAIN_TEXTURE_MODE_KEY = stringPreferencesKey("grain_texture_mode")
        val HAP_STRENGTH_KEY = stringPreferencesKey("haptic_strength")
        val IMAGE_LOAD_MODE_KEY = stringPreferencesKey("image_load_mode")
        val CATALOG_LAYOUT_MODE_KEY = stringPreferencesKey("catalog_layout_mode")

        // Appearance
        val LANGUAGE_KEY = stringPreferencesKey("app_language")
        val HAPTIC_ENABLED_KEY = booleanPreferencesKey("haptic_feedback_enabled")

        // Copy & Share
        val INCLUDE_DETAILS_SHARE_KEY = booleanPreferencesKey("include_details_share")
        val SHARE_METHOD_KEY = stringPreferencesKey("share_method")
        val SHARE_ALL_SEPARATOR_KEY = stringPreferencesKey("share_all_separator")

        // Scanner (IMEI)
        val AUTO_SEARCH_AFTER_SCAN_KEY = booleanPreferencesKey("auto_search_after_scan")
        val SCANNER_FLASHLIGHT_KEY = booleanPreferencesKey("scanner_flashlight_default")
        val SCANNER_FEEDBACK_KEY = booleanPreferencesKey("scanner_feedback_enabled")
        val SAVE_SCAN_HISTORY_KEY = booleanPreferencesKey("save_scan_history")
        val SCAN_HISTORY_KEY = stringPreferencesKey("scan_history_json")

        // Performance & Data
        val AUTO_REFRESH_INTERVAL_KEY = stringPreferencesKey("auto_refresh_interval")
        val UPDATE_ON_WIFI_ONLY_KEY = booleanPreferencesKey("update_on_wifi_only")
        val LAST_UPDATED_TIME_KEY = longPreferencesKey("last_updated_time")
        val SHOW_OFFLINE_INDICATOR_KEY = booleanPreferencesKey("show_offline_indicator")

        // Privacy & Security
        val APP_LOCK_ENABLED_KEY = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_PIN_KEY = stringPreferencesKey("app_lock_pin")

        // Voice Search
        val VOICE_SEARCH_ENABLED_KEY = booleanPreferencesKey("voice_search_enabled")

        // Self-Update Checker (unrestricted with conditional ETag/Last-Modified caching)
        val CACHED_RELEASE_ETAG_KEY = stringPreferencesKey("cached_release_etag")
        val CACHED_RELEASE_LAST_MODIFIED_KEY = stringPreferencesKey("cached_release_last_modified")
        val CACHED_RELEASE_JSON_KEY = stringPreferencesKey("cached_release_json")
        val CACHED_RELEASE_NOTES_KEY = stringPreferencesKey("cached_release_notes")
        val CACHED_RELEASE_VERSION_KEY = stringPreferencesKey("cached_release_version")
        val AUTO_BACKGROUND_UPDATE_KEY = booleanPreferencesKey("auto_background_update")

        // AI Response Engine
        val AI_MODEL_PREF_KEY = stringPreferencesKey("ai_model_preference")
        val AI_AUTO_FETCH_KEY = booleanPreferencesKey("ai_auto_fetch_on_tab")
        val AI_CUSTOM_PROVIDER_KEY = stringPreferencesKey("ai_custom_provider")
        val AI_CUSTOM_API_KEY = stringPreferencesKey("ai_custom_api_key")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val DEFAULT_AI_TAB_MODE_KEY = stringPreferencesKey("default_ai_tab_mode")
    }

    private val bootPrefs: SharedPreferences by lazy {
        context.applicationContext.getSharedPreferences(BOOT_PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * Synchronous ~0.1ms snapshot for Frame 1 theme & accent hydration (prevents cold-start flash).
     */
    fun getInitialUiConfig(): AppUiConfig {
        return try {
            val themeMode = AppThemeMode.normalizeKey(bootPrefs.getString("theme_mode", AppThemeMode.SYSTEM.key))
            val accentColor = NeoAccent.normalizeKey(bootPrefs.getString("accent_color", NeoAccent.COBALT.key))
            val cardStyle = bootPrefs.getString("card_style", "sleek") ?: "sleek"
            val cornerRadius = bootPrefs.getInt("corner_radius", 14).coerceIn(8, 24)
            val fontSize = bootPrefs.getString("font_size", "medium") ?: "medium"
            val isCompact = bootPrefs.getBoolean("is_compact", false)
            val motionProfile = MotionProfile.fromKey(bootPrefs.getString("motion_profile", MotionProfile.ULTRA_SMOOTH.key))
            val highRefreshRate = bootPrefs.getBoolean("high_refresh_rate", true)
            val stylePreset = NeoStylePreset.fromKey(bootPrefs.getString("neo_style_preset", NeoStylePreset.SLEEK_MODERN.key))
            val grainMode = GrainTextureMode.fromKey(bootPrefs.getString("grain_texture_mode", GrainTextureMode.OFF.key))
            val hapticStrength = HapticStrength.fromKey(bootPrefs.getString("haptic_strength", HapticStrength.STRONG.key))
            val imageLoadMode = ImageLoadMode.fromKey(bootPrefs.getString("image_load_mode", ImageLoadMode.AUTO_HD.key))
            val layoutMode = CatalogLayoutMode.fromKey(bootPrefs.getString("catalog_layout_mode", CatalogLayoutMode.LIST.key))
            AppUiConfig(
                themeMode = themeMode,
                accentColor = accentColor,
                cardStyle = cardStyle,
                cornerRadiusDp = cornerRadius,
                fontSize = fontSize,
                isCompact = isCompact || layoutMode == CatalogLayoutMode.COMPACT,
                reduceAnimations = motionProfile == MotionProfile.ZERO_MOTION,
                smoothAnimations = motionProfile != MotionProfile.ZERO_MOTION,
                motionProfile = motionProfile,
                highRefreshRate = highRefreshRate,
                neoStylePreset = stylePreset,
                grainTextureMode = grainMode,
                hapticStrength = hapticStrength,
                imageLoadMode = imageLoadMode,
                catalogLayoutMode = layoutMode
            )
        } catch (_: Throwable) {
            AppUiConfig()
        }
    }

    private fun mirrorBootPrefs(prefs: Preferences) {
        try {
            val motionRaw = prefs[MOTION_PROFILE_KEY]
            val reduceAnim = prefs[REDUCE_ANIMATIONS_KEY] ?: false
            val smoothAnim = prefs[SMOOTH_ANIMATIONS_KEY] ?: true
            val resolvedMotion = when {
                motionRaw != null -> MotionProfile.fromKey(motionRaw)
                reduceAnim -> MotionProfile.ZERO_MOTION
                !smoothAnim -> MotionProfile.SNAPPY_FAST
                else -> MotionProfile.ULTRA_SMOOTH
            }
            val hapticEnabled = prefs[HAPTIC_ENABLED_KEY] ?: true
            val hapticRaw = prefs[HAP_STRENGTH_KEY]
            val resolvedHaptic = when {
                hapticRaw != null -> HapticStrength.fromKey(hapticRaw)
                !hapticEnabled -> HapticStrength.OFF
                else -> HapticStrength.STRONG
            }
            val isCompact = prefs[IS_COMPACT_KEY] ?: false
            val layoutRaw = prefs[CATALOG_LAYOUT_MODE_KEY]
            val resolvedLayout = when {
                layoutRaw != null -> CatalogLayoutMode.fromKey(layoutRaw)
                isCompact -> CatalogLayoutMode.COMPACT
                else -> CatalogLayoutMode.LIST
            }
            bootPrefs.edit()
                .putString("theme_mode", AppThemeMode.normalizeKey(prefs[THEME_MODE_KEY]))
                .putString("accent_color", NeoAccent.normalizeKey(prefs[ACCENT_COLOR_KEY]))
                .putString("card_style", prefs[CARD_STYLE_KEY] ?: "sleek")
                .putInt("corner_radius", (prefs[CORNER_RADIUS_KEY] ?: 14).coerceIn(8, 24))
                .putString("font_size", prefs[FONT_SIZE_KEY] ?: "medium")
                .putBoolean("is_compact", isCompact || resolvedLayout == CatalogLayoutMode.COMPACT)
                .putString("motion_profile", resolvedMotion.key)
                .putBoolean("high_refresh_rate", prefs[HIGH_REFRESH_RATE_KEY] ?: true)
                .putString("neo_style_preset", NeoStylePreset.fromKey(prefs[NEO_STYLE_PRESET_KEY]).key)
                .putString("grain_texture_mode", GrainTextureMode.fromKey(prefs[GRAIN_TEXTURE_MODE_KEY]).key)
                .putString("haptic_strength", resolvedHaptic.key)
                .putString("image_load_mode", ImageLoadMode.fromKey(prefs[IMAGE_LOAD_MODE_KEY]).key)
                .putString("catalog_layout_mode", resolvedLayout.key)
                .apply()
        } catch (_: Throwable) {}
    }

    val appUiConfigFlow: Flow<AppUiConfig> = context.dataStore.data.map { prefs ->
        val motionRaw = prefs[MOTION_PROFILE_KEY]
        val reduceAnim = prefs[REDUCE_ANIMATIONS_KEY] ?: false
        val smoothAnim = prefs[SMOOTH_ANIMATIONS_KEY] ?: true
        val resolvedMotion = when {
            motionRaw != null -> MotionProfile.fromKey(motionRaw)
            reduceAnim -> MotionProfile.ZERO_MOTION
            !smoothAnim -> MotionProfile.SNAPPY_FAST
            else -> MotionProfile.ULTRA_SMOOTH
        }

        val hapticEnabled = prefs[HAPTIC_ENABLED_KEY] ?: true
        val hapticRaw = prefs[HAP_STRENGTH_KEY]
        val resolvedHaptic = when {
            hapticRaw != null -> HapticStrength.fromKey(hapticRaw)
            !hapticEnabled -> HapticStrength.OFF
            else -> HapticStrength.STRONG
        }

        val isCompact = prefs[IS_COMPACT_KEY] ?: false
        val layoutRaw = prefs[CATALOG_LAYOUT_MODE_KEY]
        val resolvedLayout = when {
            layoutRaw != null -> CatalogLayoutMode.fromKey(layoutRaw)
            isCompact -> CatalogLayoutMode.COMPACT
            else -> CatalogLayoutMode.LIST
        }

        if (!bootPrefs.contains("theme_mode")) {
            mirrorBootPrefs(prefs)
        }

        AppUiConfig(
            themeMode = AppThemeMode.normalizeKey(prefs[THEME_MODE_KEY]),
            accentColor = NeoAccent.normalizeKey(prefs[ACCENT_COLOR_KEY]),
            cardStyle = prefs[CARD_STYLE_KEY] ?: "sleek",
            cornerRadiusDp = (prefs[CORNER_RADIUS_KEY] ?: 14).coerceIn(8, 24),
            fontSize = prefs[FONT_SIZE_KEY] ?: "medium",
            isCompact = isCompact || resolvedLayout == CatalogLayoutMode.COMPACT,
            reduceAnimations = reduceAnim || resolvedMotion == MotionProfile.ZERO_MOTION,
            smoothAnimations = smoothAnim && resolvedMotion != MotionProfile.ZERO_MOTION,
            motionProfile = resolvedMotion,
            highRefreshRate = prefs[HIGH_REFRESH_RATE_KEY] ?: true,
            neoStylePreset = NeoStylePreset.fromKey(prefs[NEO_STYLE_PRESET_KEY]),
            grainTextureMode = GrainTextureMode.fromKey(prefs[GRAIN_TEXTURE_MODE_KEY]),
            hapticStrength = resolvedHaptic,
            imageLoadMode = ImageLoadMode.fromKey(prefs[IMAGE_LOAD_MODE_KEY]),
            catalogLayoutMode = resolvedLayout
        )
    }

    // Appearance
    val themeMode: Flow<String> = context.dataStore.data.map { preferences ->
        AppThemeMode.normalizeKey(preferences[THEME_MODE_KEY])
    }

    val accentColor: Flow<String> = context.dataStore.data.map { preferences ->
        NeoAccent.normalizeKey(preferences[ACCENT_COLOR_KEY])
    }

    val cardStyle: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[CARD_STYLE_KEY] ?: "sleek"
    }

    val cornerRadius: Flow<Int> = context.dataStore.data.map { preferences ->
        (preferences[CORNER_RADIUS_KEY] ?: 14).coerceIn(8, 24)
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

    val motionProfile: Flow<MotionProfile> = context.dataStore.data.map { preferences ->
        val raw = preferences[MOTION_PROFILE_KEY]
        if (raw != null) MotionProfile.fromKey(raw)
        else if (preferences[REDUCE_ANIMATIONS_KEY] == true) MotionProfile.ZERO_MOTION
        else MotionProfile.ULTRA_SMOOTH
    }

    val highRefreshRate: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[HIGH_REFRESH_RATE_KEY] ?: true
    }

    val neoStylePreset: Flow<NeoStylePreset> = context.dataStore.data.map { preferences ->
        NeoStylePreset.fromKey(preferences[NEO_STYLE_PRESET_KEY])
    }

    val grainTextureMode: Flow<GrainTextureMode> = context.dataStore.data.map { preferences ->
        GrainTextureMode.fromKey(preferences[GRAIN_TEXTURE_MODE_KEY])
    }

    val hapticStrength: Flow<HapticStrength> = context.dataStore.data.map { preferences ->
        val raw = preferences[HAP_STRENGTH_KEY]
        if (raw != null) HapticStrength.fromKey(raw)
        else if (preferences[HAPTIC_ENABLED_KEY] == false) HapticStrength.OFF
        else HapticStrength.STRONG
    }

    val imageLoadMode: Flow<ImageLoadMode> = context.dataStore.data.map { preferences ->
        ImageLoadMode.fromKey(preferences[IMAGE_LOAD_MODE_KEY])
    }

    val catalogLayoutMode: Flow<CatalogLayoutMode> = context.dataStore.data.map { preferences ->
        val raw = preferences[CATALOG_LAYOUT_MODE_KEY]
        if (raw != null) CatalogLayoutMode.fromKey(raw)
        else if (preferences[IS_COMPACT_KEY] == true) CatalogLayoutMode.COMPACT
        else CatalogLayoutMode.LIST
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

    // Self-Update Checker (unrestricted; caches latest release metadata + conditional HTTP headers)
    val cachedReleaseNotes: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[CACHED_RELEASE_NOTES_KEY] ?: ""
    }

    val cachedReleaseVersion: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[CACHED_RELEASE_VERSION_KEY] ?: ""
    }

    suspend fun getCachedReleaseHttpMeta(): CachedReleaseHttpMeta {
        val prefs = context.dataStore.data.first()
        return CachedReleaseHttpMeta(
            etag = prefs[CACHED_RELEASE_ETAG_KEY] ?: "",
            lastModified = prefs[CACHED_RELEASE_LAST_MODIFIED_KEY] ?: "",
            rawJson = prefs[CACHED_RELEASE_JSON_KEY] ?: ""
        )
    }

    // Setters
    suspend fun setMotionProfile(profile: MotionProfile) {
        context.dataStore.edit { preferences ->
            preferences[MOTION_PROFILE_KEY] = profile.key
            when (profile) {
                MotionProfile.ULTRA_SMOOTH, MotionProfile.SNAPPY_FAST -> {
                    preferences[SMOOTH_ANIMATIONS_KEY] = true
                    preferences[REDUCE_ANIMATIONS_KEY] = false
                }
                MotionProfile.ZERO_MOTION -> {
                    preferences[SMOOTH_ANIMATIONS_KEY] = false
                    preferences[REDUCE_ANIMATIONS_KEY] = true
                }
            }
            mirrorBootPrefs(preferences)
        }
    }

    suspend fun setHighRefreshRate(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[HIGH_REFRESH_RATE_KEY] = enabled
            mirrorBootPrefs(preferences)
        }
    }

    suspend fun setNeoStylePreset(preset: NeoStylePreset) {
        context.dataStore.edit { preferences ->
            preferences[NEO_STYLE_PRESET_KEY] = preset.key
            preferences[CARD_STYLE_KEY] = when (preset) {
                NeoStylePreset.BOLD_BRUTAL -> "elevated"
                NeoStylePreset.SLEEK_MODERN -> "sleek"
                NeoStylePreset.CLEAN_FLAT -> "flat"
            }
            mirrorBootPrefs(preferences)
        }
    }

    suspend fun setGrainTextureMode(mode: GrainTextureMode) {
        context.dataStore.edit { preferences ->
            preferences[GRAIN_TEXTURE_MODE_KEY] = mode.key
            mirrorBootPrefs(preferences)
        }
    }

    suspend fun setHapticStrength(strength: HapticStrength) {
        context.dataStore.edit { preferences ->
            preferences[HAP_STRENGTH_KEY] = strength.key
            preferences[HAPTIC_ENABLED_KEY] = strength != HapticStrength.OFF
            mirrorBootPrefs(preferences)
        }
    }

    suspend fun setImageLoadMode(mode: ImageLoadMode) {
        context.dataStore.edit { preferences ->
            preferences[IMAGE_LOAD_MODE_KEY] = mode.key
            mirrorBootPrefs(preferences)
        }
    }

    suspend fun setCatalogLayoutMode(mode: CatalogLayoutMode) {
        context.dataStore.edit { preferences ->
            preferences[CATALOG_LAYOUT_MODE_KEY] = mode.key
            preferences[IS_COMPACT_KEY] = mode == CatalogLayoutMode.COMPACT
            mirrorBootPrefs(preferences)
        }
    }

    suspend fun setCachedReleaseHttpMeta(
        etag: String,
        lastModified: String,
        rawJson: String,
        version: String,
        notes: String
    ) {
        context.dataStore.edit { preferences ->
            if (etag.isNotBlank()) preferences[CACHED_RELEASE_ETAG_KEY] = etag.trim()
            if (lastModified.isNotBlank()) preferences[CACHED_RELEASE_LAST_MODIFIED_KEY] = lastModified.trim()
            if (rawJson.isNotBlank()) preferences[CACHED_RELEASE_JSON_KEY] = rawJson
            if (version.isNotBlank()) preferences[CACHED_RELEASE_VERSION_KEY] = version.trim()
            if (notes.isNotBlank()) preferences[CACHED_RELEASE_NOTES_KEY] = notes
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
        val normalized = AppThemeMode.normalizeKey(mode)
        context.dataStore.edit { preferences ->
            preferences[THEME_MODE_KEY] = normalized
            mirrorBootPrefs(preferences)
        }
    }

    suspend fun setAccentColor(color: String) {
        val normalized = NeoAccent.normalizeKey(color)
        context.dataStore.edit { preferences ->
            preferences[ACCENT_COLOR_KEY] = normalized
            mirrorBootPrefs(preferences)
        }
    }

    suspend fun setCardStyle(style: String) {
        context.dataStore.edit { preferences ->
            preferences[CARD_STYLE_KEY] = style
            mirrorBootPrefs(preferences)
        }
    }

    suspend fun setCornerRadius(radius: Int) {
        context.dataStore.edit { preferences ->
            preferences[CORNER_RADIUS_KEY] = radius.coerceIn(8, 24)
            mirrorBootPrefs(preferences)
        }
    }

    suspend fun setFontSize(size: String) {
        context.dataStore.edit { preferences ->
            preferences[FONT_SIZE_KEY] = size
            mirrorBootPrefs(preferences)
        }
    }

    suspend fun setIsCompact(compact: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[IS_COMPACT_KEY] = compact
            preferences[CATALOG_LAYOUT_MODE_KEY] =
                if (compact) CatalogLayoutMode.COMPACT.key else CatalogLayoutMode.LIST.key
            mirrorBootPrefs(preferences)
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
            preferences[HAP_STRENGTH_KEY] =
                if (enabled) HapticStrength.STRONG.key else HapticStrength.OFF.key
            mirrorBootPrefs(preferences)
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
                preferences[MOTION_PROFILE_KEY] = MotionProfile.ULTRA_SMOOTH.key
            } else {
                preferences[MOTION_PROFILE_KEY] = MotionProfile.SNAPPY_FAST.key
            }
            mirrorBootPrefs(preferences)
        }
    }

    suspend fun setReduceAnimations(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[REDUCE_ANIMATIONS_KEY] = enabled
            if (enabled) {
                preferences[SMOOTH_ANIMATIONS_KEY] = false
                preferences[MOTION_PROFILE_KEY] = MotionProfile.ZERO_MOTION.key
            } else {
                preferences[SMOOTH_ANIMATIONS_KEY] = true
                preferences[MOTION_PROFILE_KEY] = MotionProfile.ULTRA_SMOOTH.key
            }
            mirrorBootPrefs(preferences)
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

    suspend fun applyTurboSpeedBoost(): Long = withContext(Dispatchers.IO) {
        context.dataStore.edit { prefs ->
            prefs[FAST_MODE_KEY] = true
            prefs[HIGH_REFRESH_RATE_KEY] = true
            prefs[MOTION_PROFILE_KEY] = MotionProfile.SNAPPY_FAST.key
            prefs[SMOOTH_ANIMATIONS_KEY] = true
            prefs[REDUCE_ANIMATIONS_KEY] = false
            prefs[GRAIN_TEXTURE_MODE_KEY] = GrainTextureMode.OFF.key
            prefs[IMAGE_LOAD_MODE_KEY] = ImageLoadMode.FAST_LIGHT.key
            mirrorBootPrefs(prefs)
        }
        clearCache()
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

    suspend fun calculateStorageBreakdown(): StorageBreakdown = withContext(Dispatchers.IO) {
        fun getDirSize(dir: File?): Long {
            if (dir == null || !dir.exists()) return 0L
            var total = 0L
            dir.listFiles()?.forEach { file ->
                total += if (file.isDirectory) getDirSize(file) else file.length()
            }
            return total
        }

        val httpBytes = getDirSize(File(context.cacheDir, "http_cache"))
        val imgBytes = getDirSize(File(context.cacheDir, "image_cache"))
        val aiBytes = getDirSize(File(context.filesDir, "ai_models"))

        val dbDir = context.getDatabasePath("glassfinder_db").parentFile
        val dbBytes = getDirSize(dbDir)

        val totalCache = getDirSize(context.cacheDir) + getDirSize(context.externalCacheDir)
        val totalFiles = getDirSize(context.filesDir)
        val otherBytes = ((totalCache - httpBytes - imgBytes).coerceAtLeast(0L)) +
                ((totalFiles - aiBytes).coerceAtLeast(0L))

        StorageBreakdown(
            httpCacheBytes = httpBytes,
            imageCacheBytes = imgBytes,
            searchDbBytes = dbBytes,
            aiModelsBytes = aiBytes,
            otherBytes = otherBytes
        )
    }

    suspend fun calculateTotalStorageUsed(): Long = withContext(Dispatchers.IO) {
        calculateStorageBreakdown().totalBytes
    }

    suspend fun exportSettingsJson(): String = withContext(Dispatchers.IO) {
        val prefs = context.dataStore.data.first()
        val json = JSONObject()
        json.put("theme_mode", AppThemeMode.normalizeKey(prefs[THEME_MODE_KEY]))
        json.put("accent_color", NeoAccent.normalizeKey(prefs[ACCENT_COLOR_KEY]))
        json.put("card_style", prefs[CARD_STYLE_KEY] ?: "sleek")
        json.put("corner_radius", (prefs[CORNER_RADIUS_KEY] ?: 14).coerceIn(8, 24))
        json.put("font_size", prefs[FONT_SIZE_KEY] ?: "medium")
        json.put("is_compact", prefs[IS_COMPACT_KEY] ?: false)
        json.put("motion_profile", prefs[MOTION_PROFILE_KEY] ?: MotionProfile.ULTRA_SMOOTH.key)
        json.put("high_refresh_rate", prefs[HIGH_REFRESH_RATE_KEY] ?: true)
        json.put("neo_style_preset", prefs[NEO_STYLE_PRESET_KEY] ?: NeoStylePreset.SLEEK_MODERN.key)
        json.put("grain_texture_mode", prefs[GRAIN_TEXTURE_MODE_KEY] ?: GrainTextureMode.OFF.key)
        json.put("haptic_strength", prefs[HAP_STRENGTH_KEY] ?: HapticStrength.STRONG.key)
        json.put("image_load_mode", prefs[IMAGE_LOAD_MODE_KEY] ?: ImageLoadMode.AUTO_HD.key)
        json.put("catalog_layout_mode", prefs[CATALOG_LAYOUT_MODE_KEY] ?: CatalogLayoutMode.LIST.key)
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
        json.put("auto_background_update", prefs[AUTO_BACKGROUND_UPDATE_KEY] ?: false)
        json.put("default_ai_tab_mode", AiTabMode.fromKey(prefs[DEFAULT_AI_TAB_MODE_KEY]).key)
        json.toString(2)
    }

    suspend fun importSettingsJson(jsonStr: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject(jsonStr)
            context.dataStore.edit { prefs ->
                if (json.has("theme_mode")) prefs[THEME_MODE_KEY] = AppThemeMode.normalizeKey(json.getString("theme_mode"))
                if (json.has("accent_color")) prefs[ACCENT_COLOR_KEY] = NeoAccent.normalizeKey(json.getString("accent_color"))
                if (json.has("card_style")) prefs[CARD_STYLE_KEY] = json.getString("card_style")
                if (json.has("corner_radius")) prefs[CORNER_RADIUS_KEY] = json.getInt("corner_radius").coerceIn(8, 24)
                if (json.has("font_size")) prefs[FONT_SIZE_KEY] = json.getString("font_size")
                if (json.has("is_compact")) prefs[IS_COMPACT_KEY] = json.getBoolean("is_compact")
                if (json.has("motion_profile")) prefs[MOTION_PROFILE_KEY] = json.getString("motion_profile")
                if (json.has("high_refresh_rate")) prefs[HIGH_REFRESH_RATE_KEY] = json.getBoolean("high_refresh_rate")
                if (json.has("neo_style_preset")) prefs[NEO_STYLE_PRESET_KEY] = json.getString("neo_style_preset")
                if (json.has("grain_texture_mode")) prefs[GRAIN_TEXTURE_MODE_KEY] = json.getString("grain_texture_mode")
                if (json.has("haptic_strength")) prefs[HAP_STRENGTH_KEY] = json.getString("haptic_strength")
                if (json.has("image_load_mode")) prefs[IMAGE_LOAD_MODE_KEY] = json.getString("image_load_mode")
                if (json.has("catalog_layout_mode")) prefs[CATALOG_LAYOUT_MODE_KEY] = json.getString("catalog_layout_mode")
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
                if (json.has("auto_background_update")) prefs[AUTO_BACKGROUND_UPDATE_KEY] = json.getBoolean("auto_background_update")
                if (json.has("default_ai_tab_mode")) {
                    prefs[DEFAULT_AI_TAB_MODE_KEY] = AiTabMode.fromKey(json.getString("default_ai_tab_mode")).key
                }
                mirrorBootPrefs(prefs)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun resetToDefaults() {
        context.dataStore.edit { prefs ->
            prefs[THEME_MODE_KEY] = AppThemeMode.SYSTEM.key
            prefs[ACCENT_COLOR_KEY] = NeoAccent.COBALT.key
            prefs[CARD_STYLE_KEY] = "sleek"
            prefs[CORNER_RADIUS_KEY] = 14
            prefs[FONT_SIZE_KEY] = "medium"
            prefs[IS_COMPACT_KEY] = false
            prefs[MOTION_PROFILE_KEY] = MotionProfile.ULTRA_SMOOTH.key
            prefs[HIGH_REFRESH_RATE_KEY] = true
            prefs[NEO_STYLE_PRESET_KEY] = NeoStylePreset.SLEEK_MODERN.key
            prefs[GRAIN_TEXTURE_MODE_KEY] = GrainTextureMode.OFF.key
            prefs[HAP_STRENGTH_KEY] = HapticStrength.STRONG.key
            prefs[IMAGE_LOAD_MODE_KEY] = ImageLoadMode.AUTO_HD.key
            prefs[CATALOG_LAYOUT_MODE_KEY] = CatalogLayoutMode.LIST.key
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
            prefs[AI_MODEL_PREF_KEY] = AiModelPreference.AUTO.key
            prefs[AI_AUTO_FETCH_KEY] = true
            prefs[AI_CUSTOM_PROVIDER_KEY] = "none"
            prefs[AI_CUSTOM_API_KEY] = ""
            prefs[GEMINI_API_KEY] = ""
            prefs[DEFAULT_AI_TAB_MODE_KEY] = AiTabMode.SERVER_MERGE.key
            prefs[AUTO_BACKGROUND_UPDATE_KEY] = false
            mirrorBootPrefs(prefs)
        }
    }

    // Auto-download & install updates in background preference
    val autoBackgroundUpdate: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[AUTO_BACKGROUND_UPDATE_KEY] ?: false
    }

    suspend fun setAutoBackgroundUpdate(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[AUTO_BACKGROUND_UPDATE_KEY] = enabled
        }
    }

    // AI Response Engine & Gemini Real-Time preferences
    val aiModelPreference: Flow<AiModelPreference> = context.dataStore.data.map { prefs ->
        AiModelPreference.fromKey(prefs[AI_MODEL_PREF_KEY])
    }

    val aiAutoFetchOnTab: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[AI_AUTO_FETCH_KEY] ?: true
    }

    val defaultAiTabMode: Flow<AiTabMode> = context.dataStore.data.map { prefs ->
        AiTabMode.fromKey(prefs[DEFAULT_AI_TAB_MODE_KEY])
    }

    val geminiApiKey: Flow<String> = context.dataStore.data.map { prefs ->
        val dedicated = (prefs[GEMINI_API_KEY] ?: "").trim()
        if (dedicated.isNotEmpty()) {
            dedicated
        } else {
            val legacyProvider = (prefs[AI_CUSTOM_PROVIDER_KEY] ?: "none").trim().lowercase()
            if (legacyProvider == "gemini") (prefs[AI_CUSTOM_API_KEY] ?: "").trim() else ""
        }
    }

    val customAiProvider: Flow<String> = context.dataStore.data.map { prefs ->
        when ((prefs[AI_CUSTOM_PROVIDER_KEY] ?: "none").trim().lowercase()) {
            "gemini", "groq" -> (prefs[AI_CUSTOM_PROVIDER_KEY] ?: "none").trim().lowercase()
            else -> "none"
        }
    }

    val customAiApiKey: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[AI_CUSTOM_API_KEY] ?: ""
    }

    suspend fun getGeminiApiKey(): String {
        val prefs = context.dataStore.data.first()
        val dedicated = (prefs[GEMINI_API_KEY] ?: "").trim()
        if (dedicated.isNotEmpty()) return dedicated
        val legacyProvider = (prefs[AI_CUSTOM_PROVIDER_KEY] ?: "none").trim().lowercase()
        return if (legacyProvider == "gemini") (prefs[AI_CUSTOM_API_KEY] ?: "").trim() else ""
    }

    suspend fun setGeminiApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        context.dataStore.edit { prefs ->
            prefs[GEMINI_API_KEY] = trimmed
            val curLegacy = (prefs[AI_CUSTOM_PROVIDER_KEY] ?: "none").trim().lowercase()
            if (trimmed.isEmpty() && curLegacy == "gemini") {
                prefs[AI_CUSTOM_PROVIDER_KEY] = "none"
                prefs[AI_CUSTOM_API_KEY] = ""
            }
        }
    }

    suspend fun getDefaultAiTabMode(): AiTabMode {
        val prefs = context.dataStore.data.first()
        return AiTabMode.fromKey(prefs[DEFAULT_AI_TAB_MODE_KEY])
    }

    suspend fun setDefaultAiTabMode(mode: AiTabMode) {
        context.dataStore.edit { prefs ->
            prefs[DEFAULT_AI_TAB_MODE_KEY] = mode.key
        }
    }

    suspend fun getCustomAiOverride(): Pair<String, String> {
        val prefs = context.dataStore.data.first()
        val rawProvider = (prefs[AI_CUSTOM_PROVIDER_KEY] ?: "none").trim().lowercase()
        val provider = if (rawProvider == "gemini" || rawProvider == "groq") rawProvider else "none"
        val key = (prefs[AI_CUSTOM_API_KEY] ?: "").trim()
        return provider to key
    }

    suspend fun setAiModelPreference(preference: AiModelPreference) {
        context.dataStore.edit { prefs ->
            prefs[AI_MODEL_PREF_KEY] = preference.key
        }
    }

    suspend fun setAiAutoFetchOnTab(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[AI_AUTO_FETCH_KEY] = enabled
        }
    }

    suspend fun setCustomAiOverride(provider: String, apiKey: String) {
        val cleanProvider = when (provider.trim().lowercase()) {
            "gemini", "groq" -> provider.trim().lowercase()
            else -> "none"
        }
        val cleanKey = if (cleanProvider == "none") "" else apiKey.trim()
        context.dataStore.edit { prefs ->
            prefs[AI_CUSTOM_PROVIDER_KEY] = cleanProvider
            prefs[AI_CUSTOM_API_KEY] = cleanKey
            if (cleanProvider == "gemini") {
                prefs[GEMINI_API_KEY] = cleanKey
            }
        }
    }
}
