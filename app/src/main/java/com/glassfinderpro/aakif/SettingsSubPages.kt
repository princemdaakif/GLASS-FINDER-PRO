package com.glassfinderpro.aakif

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassfinderpro.aakif.ui.*
import com.glassfinderpro.aakif.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// =========================================================================
// 1. APPEARANCE PAGE
// =========================================================================
@Composable
fun AppearanceSettingsPage(
    themePreferences: ThemePreferences,
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val colors = NeoTheme.colors

    val initialUiConfig = remember { themePreferences.getInitialUiConfig() }
    val uiConfig by themePreferences.appUiConfigFlow.collectAsStateWithLifecycle(initialValue = initialUiConfig)
    val currentLanguage by themePreferences.language.collectAsState(initial = "en")

    val currentThemeMode = uiConfig.themeMode
    val currentAccentColor = uiConfig.accentColor
    val currentCardStyle = uiConfig.cardStyle
    val currentCornerRadius = uiConfig.cornerRadiusDp
    val currentFontSize = uiConfig.fontSize
    val currentIsCompact = uiConfig.isCompact
    val currentStylePreset = uiConfig.neoStylePreset
    val currentHapticStrength = uiConfig.hapticStrength
    val currentLayoutMode = uiConfig.catalogLayoutMode

    SettingsPageScaffold(
        title = "Appearance",
        subtitle = "7 Themes, Accents & Layout",
        onBackClick = onBackClick,
        backButtonTestTag = "appearance_back_button"
    ) {
        SettingsSectionCard(
            title = "Theme & Palette",
            icon = Icons.Default.Palette
        ) {
            Text(
                text = "Live Preview",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            SettingsPreviewCard(
                cardStyle = currentCardStyle,
                accentColor = currentAccentColor,
                cornerRadiusDp = currentCornerRadius,
                fontSize = currentFontSize,
                isCompact = currentIsCompact,
                modifier = Modifier.padding(bottom = 14.dp)
            )

            NeoDivider()
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Theme Palette (7 Modes)",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            NeoThemeSwitcher(
                currentThemeMode = currentThemeMode,
                onThemeSelected = { mode ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    coroutineScope.launch { themePreferences.setThemeMode(mode) }
                }
            )

            Spacer(modifier = Modifier.height(16.dp))
            NeoDivider()
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Accent Color (10 Palettes)",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            NeoAccentColorGrid(
                currentAccentKey = currentAccentColor,
                onAccentSelected = { key ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    coroutineScope.launch { themePreferences.setAccentColor(key) }
                }
            )
        }

        SettingsSectionCard(
            title = "Surface & Catalog Layout",
            icon = Icons.Default.Layers
        ) {
            Text(
                text = "Card Surface Style",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NeoStylePreset.entries.forEach { preset ->
                    SegmentButton(
                        label = preset.label,
                        isSelected = currentStylePreset == preset,
                        modifier = Modifier.weight(1f)
                    ) {
                        coroutineScope.launch {
                            themePreferences.setNeoStylePreset(preset)
                            showSnackbar("Surface style: ${preset.label}")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            NeoDivider()
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Catalog View Mode",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CatalogLayoutMode.entries.forEach { mode ->
                    SegmentButton(
                        label = mode.label,
                        isSelected = currentLayoutMode == mode,
                        modifier = Modifier.weight(1f)
                    ) {
                        coroutineScope.launch {
                            themePreferences.setCatalogLayoutMode(mode)
                            showSnackbar("Catalog view: ${mode.label}")
                        }
                    }
                }
            }
        }

        SettingsSectionCard(
            title = "Typography, Radius & Haptics",
            icon = Icons.Default.Tune
        ) {
            Text(
                text = "Card Corner Radius",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SegmentButton("8dp Sharp", currentCornerRadius <= 10, Modifier.weight(1f)) {
                    coroutineScope.launch { themePreferences.setCornerRadius(8) }
                }
                SegmentButton("14dp Smooth", currentCornerRadius in 11..16, Modifier.weight(1f)) {
                    coroutineScope.launch { themePreferences.setCornerRadius(14) }
                }
                SegmentButton("20dp Soft", currentCornerRadius >= 17, Modifier.weight(1f)) {
                    coroutineScope.launch { themePreferences.setCornerRadius(20) }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            NeoDivider()
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Font Size",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SegmentButton("Small", currentFontSize == "small", Modifier.weight(1f)) {
                    coroutineScope.launch { themePreferences.setFontSize("small") }
                }
                SegmentButton("Medium", currentFontSize == "medium", Modifier.weight(1f)) {
                    coroutineScope.launch { themePreferences.setFontSize("medium") }
                }
                SegmentButton("Large", currentFontSize == "large", Modifier.weight(1f)) {
                    coroutineScope.launch { themePreferences.setFontSize("large") }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            NeoDivider()

            ModernSwitchRow(
                title = "Compact Mode",
                subtitle = "Tighter card padding to display more results",
                icon = Icons.Default.ViewAgenda,
                checked = currentIsCompact,
                onCheckedChange = { compact ->
                    coroutineScope.launch {
                        themePreferences.setIsCompact(compact)
                        showSnackbar(if (compact) "Compact mode enabled" else "Comfortable mode enabled")
                    }
                }
            )

            NeoDivider()
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Haptic Feedback Strength",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HapticStrength.entries.forEach { strength ->
                    SegmentButton(
                        label = strength.label,
                        isSelected = currentHapticStrength == strength,
                        modifier = Modifier.weight(1f)
                    ) {
                        coroutineScope.launch {
                            themePreferences.setHapticStrength(strength)
                            showSnackbar("Haptics: ${strength.label}")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            NeoDivider()
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Language",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SegmentButton("English", currentLanguage == "en", Modifier.weight(1f)) {
                    coroutineScope.launch {
                        themePreferences.setLanguage("en")
                        showSnackbar("Language set to English")
                    }
                }
                SegmentButton("தமிழ்", currentLanguage == "ta", Modifier.weight(1f)) {
                    coroutineScope.launch {
                        themePreferences.setLanguage("ta")
                        showSnackbar("மொழி: தமிழ் தேர்ந்தெடுக்கப்பட்டது")
                    }
                }
                SegmentButton("हिन्दी", currentLanguage == "hi", Modifier.weight(1f)) {
                    coroutineScope.launch {
                        themePreferences.setLanguage("hi")
                        showSnackbar("भाषा: हिन्दी चुनी गई")
                    }
                }
            }
        }
    }
}

// =========================================================================
// 2. COPY AND SHARE PAGE
// =========================================================================
@Composable
fun CopyAndShareSettingsPage(
    themePreferences: ThemePreferences,
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val colors = NeoTheme.colors

    val includeDetailsShare by themePreferences.includeDetailsShare.collectAsState(initial = false)
    val shareMethod by themePreferences.shareMethod.collectAsState(initial = "whatsapp")
    val shareAllSeparator by themePreferences.shareAllSeparator.collectAsState(initial = "blank")

    SettingsPageScaffold(
        title = "Copy and Share",
        subtitle = "Formatting & Share Target",
        onBackClick = onBackClick,
        backButtonTestTag = "copy_share_back_button"
    ) {
        SettingsSectionCard(
            title = "COPY & SHARE",
            icon = Icons.Default.Share
        ) {
            ModernSwitchRow(
                title = "Include Model Code & Category",
                subtitle = "Add product title and category code in copied text",
                icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                checked = includeDetailsShare,
                onCheckedChange = { enabled ->
                    coroutineScope.launch {
                        themePreferences.setIncludeDetailsShare(enabled)
                        showSnackbar(if (enabled) "Product details included in shares" else "Outputting Compatible line only")
                    }
                }
            )

            NeoDivider()
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "SHARE METHOD",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SegmentButton("WHATSAPP", shareMethod == "whatsapp", Modifier.weight(1f)) {
                    coroutineScope.launch {
                        themePreferences.setShareMethod("whatsapp")
                        showSnackbar("Direct WhatsApp sharing selected")
                    }
                }
                SegmentButton("SYSTEM SHEET", shareMethod == "system", Modifier.weight(1f)) {
                    coroutineScope.launch {
                        themePreferences.setShareMethod("system")
                        showSnackbar("System share sheet selected")
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            NeoDivider()
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "SEPARATOR FOR SHARE ALL",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SegmentButton("BLANK", shareAllSeparator == "blank", Modifier.weight(1f)) {
                    coroutineScope.launch {
                        themePreferences.setShareAllSeparator("blank")
                        showSnackbar("Blank line separator selected")
                    }
                }
                SegmentButton("DASHES", shareAllSeparator == "line", Modifier.weight(1f)) {
                    coroutineScope.launch {
                        themePreferences.setShareAllSeparator("line")
                        showSnackbar("Dashed line separator selected")
                    }
                }
                SegmentButton("1. 2. 3.", shareAllSeparator == "numbered", Modifier.weight(1f)) {
                    coroutineScope.launch {
                        themePreferences.setShareAllSeparator("numbered")
                        showSnackbar("Numbered list separator selected")
                    }
                }
            }
        }
    }
}

// =========================================================================
// 3. SCANNER AND VOICE PAGE
// =========================================================================
@Composable
fun ScannerAndVoiceSettingsPage(
    themePreferences: ThemePreferences,
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val colors = NeoTheme.colors

    val voiceSearchEnabled by themePreferences.voiceSearchEnabled.collectAsState(initial = true)
    val autoSearchAfterScan by themePreferences.autoSearchAfterScan.collectAsState(initial = false)
    val scannerFlashlight by themePreferences.scannerFlashlight.collectAsState(initial = false)
    val scannerFeedback by themePreferences.scannerFeedback.collectAsState(initial = true)
    val saveScanHistory by themePreferences.saveScanHistory.collectAsState(initial = true)
    val scanHistoryList by themePreferences.scanHistory.collectAsState(initial = emptyList())

    var showClearScanHistoryDialog by remember { mutableStateOf(false) }

    SettingsPageScaffold(
        title = "Scanner and Voice",
        subtitle = "IMEI Camera & Voice Input",
        onBackClick = onBackClick,
        backButtonTestTag = "scanner_voice_back_button"
    ) {
        SettingsSectionCard(
            title = "VOICE SEARCH",
            icon = Icons.Default.Mic
        ) {
            ModernSwitchRow(
                title = "Voice Search",
                subtitle = "Show microphone button in search bar",
                icon = Icons.Default.Mic,
                checked = voiceSearchEnabled,
                onCheckedChange = { enabled ->
                    coroutineScope.launch {
                        themePreferences.setVoiceSearchEnabled(enabled)
                        showSnackbar(if (enabled) "Voice search enabled" else "Voice search disabled")
                    }
                }
            )
        }

        SettingsSectionCard(
            title = "IMEI SCANNER",
            icon = Icons.Default.CameraAlt
        ) {
            ModernSwitchRow(
                title = "Auto-Search After Scan",
                subtitle = "Immediately search compatibility without popup",
                icon = Icons.Default.Bolt,
                checked = autoSearchAfterScan,
                onCheckedChange = { enabled ->
                    coroutineScope.launch {
                        themePreferences.setAutoSearchAfterScan(enabled)
                        showSnackbar(if (enabled) "Auto-search enabled" else "Confirmation popup will appear after scan")
                    }
                }
            )

            NeoDivider()

            ModernSwitchRow(
                title = "Flashlight On By Default",
                subtitle = "Turn on torch automatically when camera opens",
                icon = Icons.Default.FlashOn,
                checked = scannerFlashlight,
                onCheckedChange = { enabled ->
                    coroutineScope.launch {
                        themePreferences.setScannerFlashlight(enabled)
                    }
                }
            )

            NeoDivider()

            ModernSwitchRow(
                title = "Beep / Vibrate on Scan",
                subtitle = "Give tactile vibration on valid 15-digit IMEI scan",
                icon = Icons.Default.NotificationsActive,
                checked = scannerFeedback,
                onCheckedChange = { enabled ->
                    coroutineScope.launch {
                        themePreferences.setScannerFeedback(enabled)
                    }
                }
            )

            NeoDivider()

            ModernSwitchRow(
                title = "Save Scan History",
                subtitle = "Keep a local log of scanned IMEIs (${scanHistoryList.size} saved)",
                icon = Icons.Default.History,
                checked = saveScanHistory,
                onCheckedChange = { enabled ->
                    coroutineScope.launch {
                        themePreferences.setSaveScanHistory(enabled)
                    }
                }
            )

            if (scanHistoryList.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                NeoSecondaryButton(
                    text = "Clear Scan History (${scanHistoryList.size})",
                    leadingIcon = Icons.Default.DeleteOutline,
                    onClick = { showClearScanHistoryDialog = true },
                    backgroundColor = colors.error,
                    textColor = NeoInkDark,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showClearScanHistoryDialog) {
        NeoDialogContainer(
            onDismissRequest = { showClearScanHistoryDialog = false },
            title = "Clear Scan History?",
            badgeText = "DELETE LOGS",
            icon = Icons.Default.DeleteOutline
        ) {
            Text(
                text = "This will permanently delete all saved IMEI scan records from local storage.",
                style = NeoTextStyles.Body,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoSecondaryButton(
                    text = "Cancel",
                    onClick = { showClearScanHistoryDialog = false },
                    backgroundColor = colors.secondaryCard,
                    modifier = Modifier.weight(1f)
                )
                NeoPrimaryButton(
                    text = "Clear",
                    backgroundColor = colors.error,
                    textColor = NeoInkDark,
                    onClick = {
                        coroutineScope.launch {
                            themePreferences.clearScanHistory()
                            showSnackbar("Scan history cleared ✓")
                        }
                        showClearScanHistoryDialog = false
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// =========================================================================
// 3B. SMART SEARCH & CLOUD AI PAGE
// =========================================================================
@Composable
fun SmartSearchSettingsPage(
    themePreferences: ThemePreferences,
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val colors = NeoTheme.colors
    val aiRepository = remember(context) { AiResponseRepository(context) }

    val aiModelPref by themePreferences.aiModelPreference.collectAsStateWithLifecycle(initialValue = AiModelPreference.AUTO)
    val defaultAiTabMode by themePreferences.defaultAiTabMode.collectAsStateWithLifecycle(initialValue = AiTabMode.SERVER_MERGE)
    val aiAutoFetchOnTab by themePreferences.aiAutoFetchOnTab.collectAsStateWithLifecycle(initialValue = true)
    val savedGeminiKey by themePreferences.geminiApiKey.collectAsStateWithLifecycle(initialValue = "")
    val hasGeminiKey = savedGeminiKey.isNotBlank()

    SettingsPageScaffold(
        title = "Smart Search",
        subtitle = "Server Merge & Gemini Real-Time AI",
        onBackClick = onBackClick,
        backButtonTestTag = "smart_search_back_button"
    ) {
        SettingsSectionCard(
            title = "AI RESPONSE ENGINE",
            icon = Icons.Default.AutoAwesome
        ) {
            Text(
                text = "DEFAULT AI MODE",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SegmentButton(
                    label = "SERVER MERGE",
                    isSelected = defaultAiTabMode == AiTabMode.SERVER_MERGE,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_default_ai_server_merge")
                ) {
                    coroutineScope.launch {
                        themePreferences.setDefaultAiTabMode(AiTabMode.SERVER_MERGE)
                        showSnackbar("Default AI: Server Merge (Free & Instant)")
                    }
                }
                SegmentButton(
                    label = "GEMINI REAL-TIME",
                    isSelected = defaultAiTabMode == AiTabMode.GEMINI_REALTIME,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_default_ai_gemini_realtime")
                ) {
                    coroutineScope.launch {
                        themePreferences.setDefaultAiTabMode(AiTabMode.GEMINI_REALTIME)
                        showSnackbar(
                            if (hasGeminiKey) "Default AI: Gemini Real-Time"
                            else "Default AI: Gemini Real-Time (Add key below)"
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (defaultAiTabMode == AiTabMode.GEMINI_REALTIME) {
                    "Starts searches on Gemini 2.5 Flash + live Google Search grounding when a key is saved. You can switch anytime inside the AI card."
                } else {
                    "Starts searches on Server Merge (Meibo + NE-Minute + GSMArena physical lock, 100% keyless & instant). You can switch to Gemini Real-Time inside the AI card."
                },
                style = NeoTextStyles.Subtitle,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(14.dp))
            NeoDivider()
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "SERVER MERGE CONSENSUS PROFILE",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiModelPreference.entries.forEach { pref ->
                    SegmentButton(
                        label = pref.shortLabel.uppercase(),
                        isSelected = aiModelPref == pref,
                        modifier = Modifier.weight(1f)
                    ) {
                        coroutineScope.launch {
                            themePreferences.setAiModelPreference(pref)
                            showSnackbar("AI profile: ${pref.primaryDisplayName}")
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Active: ${aiModelPref.primaryDisplayName} (Free keyless Meibo + NE-Minute + GSMArena merge)",
                style = NeoTextStyles.Subtitle,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(14.dp))
            NeoDivider()

            ModernSwitchRow(
                title = "Auto-Load on AI Tab Switch",
                subtitle = "Automatically compute AI Response for the current search when switching modes",
                icon = Icons.Default.AutoAwesome,
                checked = aiAutoFetchOnTab,
                onCheckedChange = { enabled ->
                    coroutineScope.launch {
                        themePreferences.setAiAutoFetchOnTab(enabled)
                        showSnackbar(if (enabled) "Auto-load AI response enabled" else "Manual AI trigger mode")
                    }
                }
            )
        }

        SettingsSectionCard(
            title = "GEMINI REAL-TIME AI",
            icon = Icons.Default.Key,
            headerTrailingContent = {
                androidx.compose.material3.Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = if (hasGeminiKey) AccentEmerald.copy(alpha = 0.16f) else colors.secondaryCard,
                    modifier = Modifier.testTag("settings_gemini_status_badge")
                ) {
                    Text(
                        text = if (hasGeminiKey) "CONNECTED" else "NOT SET",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                        ),
                        color = if (hasGeminiKey) AccentEmerald else colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        ) {
            GeminiSetupCard(
                initialApiKey = savedGeminiKey,
                isKeyConfigured = hasGeminiKey,
                onVerifyAndSaveKey = { keyInput ->
                    val res = aiRepository.verifyGeminiApiKey(keyInput)
                    if (res.isSuccess) {
                        themePreferences.setGeminiApiKey(keyInput.trim())
                        aiRepository.clearGeminiCache()
                    }
                    res
                },
                onRemoveKey = {
                    coroutineScope.launch {
                        themePreferences.setGeminiApiKey("")
                        aiRepository.clearGeminiCache()
                        showSnackbar("Gemini API key removed")
                    }
                },
                showHeaderBanner = false,
                showSnackbar = showSnackbar
            )
        }

        CloudAiKeySettingsCard(
            themePreferences = themePreferences,
            showSnackbar = showSnackbar
        )
    }
}

@Composable
fun CloudAiKeySettingsCard(
    themePreferences: ThemePreferences,
    showSnackbar: (String) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val colors = NeoTheme.colors

    val savedProvider by themePreferences.customAiProvider.collectAsStateWithLifecycle(initialValue = "none")
    val savedApiKey by themePreferences.customAiApiKey.collectAsStateWithLifecycle(initialValue = "")

    var selectedProvider by remember(savedProvider) { mutableStateOf(savedProvider) }
    var apiKeyInput by remember(savedApiKey) { mutableStateOf(savedApiKey) }
    var showKey by remember { mutableStateOf(false) }

    SettingsSectionCard(
        title = "OPTIONAL GROQ FALLBACK KEY",
        icon = Icons.Default.Speed
    ) {
        Text(
            text = "FALLBACK WHEN SERVER MERGE HAS NO FACTORY MOLD",
            style = NeoTextStyles.MonoSmall,
            color = colors.textSecondary,
            modifier = Modifier.padding(bottom = 10.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SegmentButton(
                label = "OFF",
                isSelected = selectedProvider != "groq",
                modifier = Modifier.weight(1f)
            ) {
                selectedProvider = "none"
                apiKeyInput = ""
                coroutineScope.launch {
                    themePreferences.setCustomAiOverride("none", "")
                    showSnackbar("Groq fallback disabled")
                }
            }
            SegmentButton(
                label = "GROQ LLAMA",
                isSelected = selectedProvider == "groq",
                modifier = Modifier.weight(1f)
            ) {
                selectedProvider = "groq"
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = if (selectedProvider == "groq") {
                "Groq Cloud Free API (llama-3.3-70b-versatile) — ultra-fast free fallback for Server Merge when no local factory mold matches."
            } else {
                "Server Merge runs automatically (< 1.5s) via Meibo + NE-Minute molds & GSMArena dimensions. For live web-grounded Gemini Search, use the Gemini Real-Time AI card above."
            },
            style = NeoTextStyles.Subtitle,
            color = colors.textSecondary
        )

        if (selectedProvider == "groq") {
            Spacer(modifier = Modifier.height(12.dp))
            NeoTextField(
                value = apiKeyInput,
                onValueChange = { apiKeyInput = it },
                label = "GROQ API KEY (gsk_...)",
                placeholder = "Paste Groq Console key...",
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.testTag("cloud_ai_api_key_input"),
                trailingContent = {
                    IconButton(
                        onClick = { showKey = !showKey },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showKey) "Hide API key" else "Show API key",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            )

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoSecondaryButton(
                    text = "Clear",
                    leadingIcon = Icons.Default.Close,
                    onClick = {
                        selectedProvider = "none"
                        apiKeyInput = ""
                        coroutineScope.launch {
                            themePreferences.setCustomAiOverride("none", "")
                            showSnackbar("Groq fallback key cleared")
                        }
                    },
                    backgroundColor = colors.secondaryCard,
                    modifier = Modifier
                        .weight(0.65f)
                        .testTag("clear_cloud_ai_key_button")
                )
                NeoPrimaryButton(
                    text = "Save Key",
                    leadingIcon = Icons.Default.Check,
                    onClick = {
                        val trimmed = apiKeyInput.trim()
                        if (trimmed.isEmpty()) {
                            showSnackbar("Enter a valid Groq API key")
                        } else {
                            coroutineScope.launch {
                                themePreferences.setCustomAiOverride("groq", trimmed)
                                showSnackbar("Saved Groq Llama 3.3 70B key ✓")
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_cloud_ai_key_button")
                )
            }
        }
    }
}

// =========================================================================
// 4. PERFORMANCE AND DATA PAGE
// =========================================================================
@Composable
fun PerformanceAndDataSettingsPage(
    themePreferences: ThemePreferences,
    storageDisplaySize: String,
    onRefreshStorage: () -> Unit,
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val colors = NeoTheme.colors

    val fastModeEnabled by themePreferences.fastMode.collectAsState(initial = true)
    val motionProfile by themePreferences.motionProfile.collectAsStateWithLifecycle(initialValue = MotionProfile.ULTRA_SMOOTH)
    val highRefreshRate by themePreferences.highRefreshRate.collectAsStateWithLifecycle(initialValue = true)
    val imageLoadMode by themePreferences.imageLoadMode.collectAsStateWithLifecycle(initialValue = ImageLoadMode.AUTO_HD)
    val autoRefreshInterval by themePreferences.autoRefreshInterval.collectAsState(initial = "off")
    val updateOnWifiOnly by themePreferences.updateOnWifiOnly.collectAsState(initial = false)
    val lastUpdatedTime by themePreferences.lastUpdatedTime.collectAsState(initial = System.currentTimeMillis())
    val showOfflineIndicator by themePreferences.showOfflineIndicator.collectAsState(initial = true)
    val aiModelPref by themePreferences.aiModelPreference.collectAsStateWithLifecycle(initialValue = AiModelPreference.AUTO)
    val aiAutoFetchOnTab by themePreferences.aiAutoFetchOnTab.collectAsStateWithLifecycle(initialValue = true)

    val settingsContext = LocalContext.current
    val gsmArenaRepo = remember(settingsContext) { GsmArenaRepository.getInstance(settingsContext) }
    val cachedSpecCount by gsmArenaRepo.observeCachedDeviceCount().collectAsStateWithLifecycle(initialValue = 0)
    val specSyncProgress by gsmArenaRepo.syncProgress.collectAsStateWithLifecycle()

    var breakdown by remember { mutableStateOf(StorageBreakdown()) }
    fun reloadBreakdown() {
        coroutineScope.launch {
            breakdown = themePreferences.calculateStorageBreakdown()
            onRefreshStorage()
        }
    }

    LaunchedEffect(Unit) {
        breakdown = themePreferences.calculateStorageBreakdown()
    }

    SettingsPageScaffold(
        title = "Performance and Data",
        subtitle = "Smoothness, Speed & Cache",
        onBackClick = onBackClick,
        backButtonTestTag = "performance_data_back_button"
    ) {
        // 1-Tap Turbo Speed Boost Preset
        NeoCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = NeoDimens.CardRadius,
            backgroundColor = colors.secondaryCard,
            contentPadding = PaddingValues(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeoLeadingIconSquare(
                        icon = Icons.Default.Bolt,
                        tintColor = colors.accent,
                        iconColor = colors.onAccent,
                        size = 44.dp,
                        iconSize = 22.dp
                    )
                    Column {
                        Text(
                            text = "1-Tap Turbo Speed Boost",
                            style = NeoTextStyles.CardTitle,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Snappy 120Hz motion + lightweight thumbs + cache trim",
                            style = NeoTextStyles.Subtitle,
                            color = colors.textSecondary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            NeoPrimaryButton(
                text = "Apply Turbo Speed Boost",
                leadingIcon = Icons.Default.RocketLaunch,
                showChevron = true,
                onClick = {
                    coroutineScope.launch {
                        val freed = themePreferences.applyTurboSpeedBoost()
                        reloadBreakdown()
                        val mb = freed / (1024.0 * 1024.0)
                        showSnackbar(String.format(Locale.US, "Turbo Boost active (freed %.1f MB) ✓", mb))
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        SettingsSectionCard(
            title = "SMOOTHNESS & MOTION ENGINE",
            icon = Icons.Default.Speed
        ) {
            Text(
                text = "ANIMATION & MOTION PROFILE",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MotionProfile.entries.forEach { profile ->
                    SegmentButton(
                        label = profile.label.uppercase(),
                        isSelected = motionProfile == profile,
                        modifier = Modifier.weight(1f)
                    ) {
                        coroutineScope.launch {
                            themePreferences.setMotionProfile(profile)
                            showSnackbar("Motion engine: ${profile.label}")
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = when (motionProfile) {
                    MotionProfile.ULTRA_SMOOTH -> "Spring physics tuned for fluid 90Hz/120Hz interaction."
                    MotionProfile.SNAPPY_FAST -> "Crisp 100ms fast tweens for instant counter speed."
                    MotionProfile.ZERO_MOTION -> "Disables UI motion & list transitions for zero overhead."
                },
                style = NeoTextStyles.Subtitle,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(14.dp))
            NeoDivider()

            ModernSwitchRow(
                title = "High Refresh Rate (90Hz / 120Hz)",
                subtitle = "Request maximum display refresh rate when supported",
                icon = Icons.Default.DisplaySettings,
                checked = highRefreshRate,
                onCheckedChange = { enabled ->
                    coroutineScope.launch {
                        themePreferences.setHighRefreshRate(enabled)
                        showSnackbar(if (enabled) "High refresh rate enabled" else "System default refresh rate")
                    }
                }
            )

            NeoDivider()

            ModernSwitchRow(
                title = "Fast Mode",
                subtitle = "Aggressive local caching & background refresh",
                icon = Icons.Default.RocketLaunch,
                checked = fastModeEnabled,
                onCheckedChange = { enabled ->
                    coroutineScope.launch {
                        themePreferences.setFastMode(enabled)
                        showSnackbar(if (enabled) "Fast Mode activated" else "Standard caching mode")
                    }
                }
            )

            NeoDivider()
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "IMAGE & DATA SAVER MODE",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ImageLoadMode.entries.forEach { mode ->
                    SegmentButton(
                        label = mode.label.uppercase(),
                        isSelected = imageLoadMode == mode,
                        modifier = Modifier.weight(1f)
                    ) {
                        coroutineScope.launch {
                            themePreferences.setImageLoadMode(mode)
                            showSnackbar("Image mode: ${mode.label}")
                        }
                    }
                }
            }
        }

        SettingsSectionCard(
            title = "AI RESPONSE ENGINE",
            icon = Icons.Default.AutoAwesome
        ) {
            Text(
                text = "PRIMARY AI MODEL",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiModelPreference.entries.forEach { pref ->
                    SegmentButton(
                        label = pref.shortLabel.uppercase(),
                        isSelected = aiModelPref == pref,
                        modifier = Modifier.weight(1f)
                    ) {
                        coroutineScope.launch {
                            themePreferences.setAiModelPreference(pref)
                            showSnackbar("AI model: ${pref.primaryDisplayName}")
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Selected: ${aiModelPref.primaryDisplayName} (Works offline/local with zero key)",
                style = NeoTextStyles.Subtitle,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(14.dp))
            NeoDivider()

            ModernSwitchRow(
                title = "Auto-Load on AI Tab Switch",
                subtitle = "Automatically query AI Response for the current search when switching tabs",
                icon = Icons.Default.AutoAwesome,
                checked = aiAutoFetchOnTab,
                onCheckedChange = { enabled ->
                    coroutineScope.launch {
                        themePreferences.setAiAutoFetchOnTab(enabled)
                        showSnackbar(if (enabled) "Auto-load AI response enabled" else "Manual AI trigger mode")
                    }
                }
            )
        }

        CloudAiKeySettingsCard(
            themePreferences = themePreferences,
            showSnackbar = showSnackbar
        )

        SettingsSectionCard(
            title = "LIVE GSMArena DEVICE CACHE",
            icon = Icons.Default.CloudDownload
        ) {
            Text(
                text = "CACHED SEARCHED DEVICES: $cachedSpecCount MODEL(S)",
                style = NeoTextStyles.MonoSmall,
                color = colors.accent
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = specSyncProgress.statusMessage,
                style = NeoTextStyles.Subtitle,
                color = colors.textSecondary
            )

            if (specSyncProgress.isRunning && specSyncProgress.total > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                val fraction = (specSyncProgress.completed.toFloat() / specSyncProgress.total.toFloat())
                    .coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = colors.accent,
                    trackColor = colors.secondaryCard
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${specSyncProgress.completed} / ${specSyncProgress.total} • ${(fraction * 100).toInt()}%",
                    style = NeoTextStyles.MonoSmall.copy(fontSize = 10.5.sp),
                    color = colors.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            if (specSyncProgress.isRunning) {
                NeoSecondaryButton(
                    text = "Stop Spec Refresh",
                    leadingIcon = Icons.Default.Close,
                    onClick = {
                        gsmArenaRepo.cancelCachedSpecsRefresh()
                        showSnackbar("Spec refresh stopped")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stop_cached_specs_refresh_button")
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NeoPrimaryButton(
                        text = "Refresh Cached",
                        leadingIcon = Icons.Default.Sync,
                        onClick = {
                            coroutineScope.launch {
                                gsmArenaRepo.refreshCachedDeviceSpecs()
                                reloadBreakdown()
                                showSnackbar("Cached GSMArena specs refreshed ✓")
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("refresh_cached_specs_button")
                    )
                    NeoSecondaryButton(
                        text = "Clear",
                        leadingIcon = Icons.Default.DeleteSweep,
                        onClick = {
                            coroutineScope.launch {
                                gsmArenaRepo.clearAllCachedSpecs()
                                reloadBreakdown()
                                showSnackbar("Cached GSMArena specs cleared")
                            }
                        },
                        modifier = Modifier
                            .weight(0.65f)
                            .testTag("clear_cached_specs_button")
                    )
                }
            }
        }

        SettingsSectionCard(
            title = "SYNC & REFRESH",
            icon = Icons.Default.Sync
        ) {
            Text(
                text = "AUTO-REFRESH INTERVAL",
                style = NeoTextStyles.MonoSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SegmentButton("OFF", autoRefreshInterval == "off", Modifier.weight(1f)) {
                    coroutineScope.launch {
                        themePreferences.setAutoRefreshInterval("off")
                        showSnackbar("Auto-refresh disabled")
                    }
                }
                SegmentButton("DAILY", autoRefreshInterval == "daily", Modifier.weight(1f)) {
                    coroutineScope.launch {
                        themePreferences.setAutoRefreshInterval("daily")
                        showSnackbar("Data will refresh daily")
                    }
                }
                SegmentButton("WEEKLY", autoRefreshInterval == "weekly", Modifier.weight(1f)) {
                    coroutineScope.launch {
                        themePreferences.setAutoRefreshInterval("weekly")
                        showSnackbar("Data will refresh weekly")
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            NeoDivider()

            ModernSwitchRow(
                title = "Update on Wi-Fi Only",
                subtitle = "Save mobile data by updating catalog on Wi-Fi",
                icon = Icons.Default.Wifi,
                checked = updateOnWifiOnly,
                onCheckedChange = { enabled ->
                    coroutineScope.launch {
                        themePreferences.setUpdateOnWifiOnly(enabled)
                    }
                }
            )

            NeoDivider()

            ModernSwitchRow(
                title = "Offline Mode Indicator",
                subtitle = "Show top banner when disconnected",
                icon = Icons.Default.CloudOff,
                checked = showOfflineIndicator,
                onCheckedChange = { enabled ->
                    coroutineScope.launch {
                        themePreferences.setShowOfflineIndicator(enabled)
                    }
                }
            )
        }

        SettingsSectionCard(
            title = "LIVE CACHE & STORAGE BREAKDOWN",
            icon = Icons.Default.Storage
        ) {
            StorageBreakdownRow("Catalog HTTP Cache", breakdown.httpCacheBytes)
            Spacer(modifier = Modifier.height(6.dp))
            StorageBreakdownRow("Image Cache (Coil)", breakdown.imageCacheBytes)
            Spacer(modifier = Modifier.height(6.dp))
            StorageBreakdownRow("Search History Database", breakdown.searchDbBytes)
            Spacer(modifier = Modifier.height(6.dp))
            StorageBreakdownRow("Offline AI ONNX Models", breakdown.aiModelsBytes)

            Spacer(modifier = Modifier.height(10.dp))
            NeoDivider()
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Total App Storage",
                        style = NeoTextStyles.RowTitle,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${formatBytesHuman(breakdown.totalBytes)} ($storageDisplaySize cache & data)",
                        style = NeoTextStyles.Subtitle,
                        color = colors.textSecondary
                    )
                }

                NeoSecondaryButton(
                    text = "Clear Cache",
                    onClick = {
                        coroutineScope.launch {
                            val freed = themePreferences.clearCache()
                            reloadBreakdown()
                            val mb = freed / (1024.0 * 1024.0)
                            showSnackbar(String.format(Locale.US, "Cleared %.1f MB cache ✓", mb))
                        }
                    },
                    backgroundColor = colors.secondaryCard,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            NeoDivider()

            val dateStr = remember(lastUpdatedTime) {
                val sdf = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
                sdf.format(Date(lastUpdatedTime))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NeoLeadingIconSquare(
                        icon = Icons.Default.Update,
                        tintColor = colors.secondaryCard,
                        iconColor = colors.textPrimary
                    )
                    Column {
                        Text(
                            text = "Last Catalog Update",
                            style = NeoTextStyles.RowTitle,
                            color = colors.textPrimary
                        )
                        Text(
                            text = dateStr,
                            style = NeoTextStyles.Subtitle,
                            color = colors.textSecondary
                        )
                    }
                }

                NeoPrimaryButton(
                    text = "Sync",
                    leadingIcon = Icons.Default.Refresh,
                    onClick = {
                        coroutineScope.launch {
                            themePreferences.setLastUpdatedTime(System.currentTimeMillis())
                            showSnackbar("Catalog refreshed successfully ✓")
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        AiModelSettingsCard(
            onRefreshStorage = { reloadBreakdown() },
            showSnackbar = showSnackbar
        )
    }
}

@Composable
private fun StorageBreakdownRow(label: String, bytes: Long) {
    val colors = NeoTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = NeoTextStyles.Subtitle,
            color = colors.textSecondary
        )
        Text(
            text = formatBytesHuman(bytes),
            style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp),
            color = colors.textPrimary
        )
    }
}

private fun formatBytesHuman(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
    val mb = kb / 1024.0
    return String.format(Locale.US, "%.1f MB", mb)
}

@Composable
private fun AiModelSettingsCard(
    onRefreshStorage: () -> Unit,
    showSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val colors = NeoTheme.colors

    LaunchedEffect(Unit) {
        OnDeviceAiModelManager.initStatusOnceAsync(context)
    }

    SettingsSectionCard(
        title = "AI MODELS",
        icon = Icons.Default.AutoFixHigh
    ) {
        OnDeviceAiModel.entries.forEachIndexed { index, model ->
            if (index > 0) {
                Spacer(modifier = Modifier.height(14.dp))
                NeoDivider()
                Spacer(modifier = Modifier.height(14.dp))
            }

            val modelState by OnDeviceAiModelManager.observeState(model).collectAsState()
            val isDownloading = modelState is OnDeviceModelState.Downloading
            val isReady = modelState is OnDeviceModelState.Ready

            val statusText = when (val st = modelState) {
                is OnDeviceModelState.Ready ->
                    "Ready offline • ${OnDeviceAiModelManager.formatMegabytes(st.sizeBytes)}"
                is OnDeviceModelState.Downloading -> {
                    val pct = (st.progress * 100f).toInt().coerceIn(0, 100)
                    "Downloading $pct% (${OnDeviceAiModelManager.formatMegabytes(st.downloadedBytes)} / ${OnDeviceAiModelManager.formatMegabytes(st.totalBytes)})"
                }
                is OnDeviceModelState.Error ->
                    "Download error: ${st.message}"
                OnDeviceModelState.NotDownloaded ->
                    "Not downloaded (~${OnDeviceAiModelManager.formatMegabytes(model.expectedApproxBytes)})"
            }

            val badgeText = when (modelState) {
                is OnDeviceModelState.Ready -> "READY OFFLINE"
                is OnDeviceModelState.Downloading -> "DOWNLOADING"
                is OnDeviceModelState.Error -> "ERROR"
                OnDeviceModelState.NotDownloaded -> "NOT INSTALLED"
            }

            val modelIcon = when (model) {
                OnDeviceAiModel.MIGAN_EXTENDER -> Icons.Default.AutoFixHigh
                OnDeviceAiModel.MODNET_PERSON -> Icons.Default.Person
                OnDeviceAiModel.U2NETP_PRODUCT -> Icons.Default.Inventory2
                OnDeviceAiModel.REALESRGAN_X4 -> Icons.Default.HighQuality
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NeoLeadingIconSquare(
                        icon = modelIcon,
                        tintColor = if (isReady) colors.accent else colors.secondaryCard,
                        iconColor = if (isReady) colors.onAccent else colors.textPrimary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = model.displayName,
                            style = NeoTextStyles.RowTitle,
                            color = colors.textPrimary
                        )
                        Text(
                            text = model.toolLabel,
                            style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp),
                            color = colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = statusText,
                            style = NeoTextStyles.Subtitle,
                            color = if (modelState is OnDeviceModelState.Error) colors.error else colors.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                NeoStickerLabel(
                    text = badgeText,
                    rotationDegrees = -1.5f,
                    backgroundColor = if (isReady) colors.accent else colors.secondaryCard,
                    textColor = if (isReady) colors.onAccent else colors.textPrimary
                )

                if (modelState is OnDeviceModelState.Downloading) {
                    val dl = modelState as OnDeviceModelState.Downloading
                    Spacer(modifier = Modifier.height(10.dp))
                    NeoProgressSegments(
                        totalSegments = 10,
                        filledSegments = (dl.progress * 10f).toInt().coerceIn(0, 10)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeoSecondaryButton(
                        text = "Delete",
                        leadingIcon = Icons.Default.DeleteOutline,
                        enabled = isReady && !isDownloading,
                        backgroundColor = if (isReady && !isDownloading) colors.error else colors.switchOffTrack,
                        textColor = if (isReady && !isDownloading) NeoInkDark else colors.textSecondary,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        onClick = {
                            coroutineScope.launch {
                                OnDeviceAiModelManager.deleteModel(context, model)
                                onRefreshStorage()
                                showSnackbar("${model.displayName} deleted")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )

                    NeoPrimaryButton(
                        text = if (isDownloading) "Cancel" else "Re-download",
                        leadingIcon = if (isDownloading) Icons.Default.Close else Icons.Default.Download,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        onClick = {
                            if (isDownloading) {
                                OnDeviceAiModelManager.cancelDownload(model)
                                showSnackbar("${model.displayName} download cancelled")
                            } else {
                                coroutineScope.launch {
                                    val res = OnDeviceAiModelManager.ensureModelDownloaded(
                                        context = context,
                                        model = model,
                                        forceRedownload = true
                                    )
                                    onRefreshStorage()
                                    res.onSuccess {
                                        showSnackbar("${model.displayName} downloaded ✓")
                                    }.onFailure { err ->
                                        showSnackbar(err.message ?: "${model.displayName} download failed")
                                    }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

// =========================================================================
// 5. PRIVACY AND SECURITY PAGE
// =========================================================================
@Composable
fun PrivacyAndSecuritySettingsPage(
    themePreferences: ThemePreferences,
    onRefreshStorage: () -> Unit,
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val colors = NeoTheme.colors

    val noSearchHistoryEnabled by themePreferences.noSearchHistory.collectAsState(initial = false)
    val appLockEnabled by themePreferences.appLockEnabled.collectAsState(initial = false)
    val appLockPin by themePreferences.appLockPin.collectAsState(initial = "")

    var showSetPinDialog by remember { mutableStateOf(false) }
    var showClearDataDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showTermsDialog by remember { mutableStateOf(false) }

    SettingsPageScaffold(
        title = "Privacy and Security",
        subtitle = "PIN Lock, Data & API Notice",
        onBackClick = onBackClick,
        backButtonTestTag = "privacy_security_back_button"
    ) {
        SettingsSectionCard(
            title = "PRIVACY & LOCK",
            icon = Icons.Default.Security
        ) {
            ModernSwitchRow(
                title = "No Search History",
                subtitle = "Do not save search queries on device",
                icon = Icons.Default.HistoryToggleOff,
                checked = noSearchHistoryEnabled,
                onCheckedChange = { enabled ->
                    coroutineScope.launch {
                        themePreferences.setNoSearchHistory(enabled)
                        showSnackbar(if (enabled) "Search history paused" else "Search history enabled")
                    }
                }
            )

            NeoDivider()

            ModernSwitchRow(
                title = "App Lock (4-Digit PIN)",
                subtitle = if (appLockEnabled) "App requires 4-digit PIN to open" else "Protect app from unauthorized access",
                icon = Icons.Default.Lock,
                checked = appLockEnabled,
                onCheckedChange = { enabled ->
                    if (enabled && appLockPin.isEmpty()) {
                        showSetPinDialog = true
                    } else {
                        coroutineScope.launch {
                            themePreferences.setAppLockEnabled(enabled)
                            showSnackbar(if (enabled) "App Lock enabled" else "App Lock disabled")
                        }
                    }
                }
            )

            if (appLockEnabled) {
                Spacer(modifier = Modifier.height(6.dp))
                NeoSecondaryButton(
                    text = "Change PIN",
                    leadingIcon = Icons.Default.Password,
                    onClick = { showSetPinDialog = true },
                    backgroundColor = colors.secondaryCard,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            NeoDivider()

            ModernSettingsLinkRow(
                title = "Clear App Data",
                subtitle = "Wipe search history, local cache, and saved data",
                icon = Icons.Default.DeleteForever,
                isDestructive = true,
                onClick = { showClearDataDialog = true }
            )
        }

        SettingsSectionCard(
            title = "POLICIES",
            icon = Icons.Default.Policy
        ) {
            ModernSettingsLinkRow(
                title = "Privacy Policy",
                subtitle = "How device specifications and telemetry are handled",
                icon = Icons.Default.Policy,
                onClick = { showPrivacyDialog = true }
            )

            NeoDivider()

            ModernSettingsLinkRow(
                title = "Terms of Service",
                subtitle = "Usage terms, data guarantees & catalog rights",
                icon = Icons.Default.Description,
                onClick = { showTermsDialog = true }
            )
        }

        // Third-Party API Disclaimer
        SettingsSectionCard(
            title = "THIRD-PARTY API DISCLAIMER",
            icon = Icons.Default.Public
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NeoLeadingIconSquare(
                    icon = Icons.Default.CloudQueue,
                    tintColor = colors.secondaryCard,
                    iconColor = colors.textPrimary
                )
                Column {
                    Text(
                        text = "External Catalog & Lookup Services",
                        style = NeoTextStyles.RowTitle,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "NO PERSONAL DATA STORED EXTERNALLY",
                        style = NeoTextStyles.MonoSmall,
                        color = colors.textSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            NeoDivider()
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Glass Finder queries independent third-party servers (Meibo, NE-Minute, Phonecheck IMEI lookup, and optional Google Lens search) solely to retrieve tempered glass compatibility and phone model details. This app is not affiliated with or endorsed by those services, and does not transmit or store personal identity information on external servers.",
                style = NeoTextStyles.Body,
                color = colors.textSecondary
            )
        }
    }

    if (showSetPinDialog) {
        SetPinDialog(
            currentPin = appLockPin,
            onDismiss = { showSetPinDialog = false },
            onPinSet = { newPin ->
                coroutineScope.launch {
                    themePreferences.setAppLockPin(newPin)
                    themePreferences.setAppLockEnabled(true)
                    showSnackbar("App Lock PIN set successfully ✓")
                }
                showSetPinDialog = false
            }
        )
    }

    if (showClearDataDialog) {
        NeoDialogContainer(
            onDismissRequest = { showClearDataDialog = false },
            title = "Clear All App Data?",
            badgeText = "WARNING",
            icon = Icons.Default.DeleteForever
        ) {
            Text(
                text = "This will clear all recent searches, cached compatibility lists, and offline temporary files.",
                style = NeoTextStyles.Body,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoSecondaryButton(
                    text = "Cancel",
                    onClick = { showClearDataDialog = false },
                    backgroundColor = colors.secondaryCard,
                    modifier = Modifier.weight(1f)
                )
                NeoPrimaryButton(
                    text = "Clear Data",
                    backgroundColor = colors.error,
                    textColor = NeoInkDark,
                    onClick = {
                        coroutineScope.launch {
                            themePreferences.clearAppData()
                            onRefreshStorage()
                            showSnackbar("All app data cleared successfully.")
                        }
                        showClearDataDialog = false
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showPrivacyDialog) {
        SettingsInfoDialog(
            title = "Privacy Policy",
            content = "1. Data Collection: Glass Finder operates strictly offline and local-first. We do not sell or collect personal identity data.\n\n2. Camera Usage: Camera access is used exclusively in real-time to scan IMEI barcodes and device labels. No camera photos are stored on cloud servers.\n\n3. Local Storage: Preferences and search history remain on your device and can be cleared at any time.",
            onDismiss = { showPrivacyDialog = false }
        )
    }

    if (showTermsDialog) {
        SettingsInfoDialog(
            title = "Terms of Service",
            content = "1. Acceptance: By using Glass Finder, you agree to these terms.\n\n2. Compatibility Accuracy: Compatibility data is provided for workshop technician assistance. Please verify physical dimensions before installation.\n\n3. Catalog Rights: All brand trademarks (Meibo, NE-Minute) belong to their respective owners.\n\n4. Updates: The application updates catalogs periodically for accuracy.",
            onDismiss = { showTermsDialog = false }
        )
    }
}

// =========================================================================
// 6. BACKUP PAGE
// =========================================================================
@Composable
fun BackupSettingsPage(
    themePreferences: ThemePreferences,
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val colors = NeoTheme.colors

    var showImportDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    SettingsPageScaffold(
        title = "Backup",
        subtitle = "Export, Import & Reset",
        onBackClick = onBackClick,
        backButtonTestTag = "backup_back_button"
    ) {
        SettingsSectionCard(
            title = "BACKUP & RESTORE",
            icon = Icons.Default.Backup
        ) {
            ModernSettingsLinkRow(
                title = "Export Settings",
                subtitle = "Save or share configuration JSON backup",
                icon = Icons.Default.Upload,
                onClick = {
                    coroutineScope.launch {
                        val json = themePreferences.exportSettingsJson()
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, json)
                            putExtra(Intent.EXTRA_TITLE, "Glass Finder Settings Backup")
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Export Settings Backup"))
                    }
                }
            )

            NeoDivider()

            ModernSettingsLinkRow(
                title = "Import Settings",
                subtitle = "Restore preferences from backup JSON",
                icon = Icons.Default.Download,
                onClick = { showImportDialog = true }
            )
        }

        SettingsSectionCard(
            title = "FACTORY RESET",
            icon = Icons.Default.RestartAlt
        ) {
            ModernSettingsLinkRow(
                title = "Reset All Settings",
                subtitle = "Restore factory theme, styles, and scanner defaults",
                icon = Icons.Default.RestartAlt,
                isDestructive = true,
                onClick = { showResetDialog = true }
            )
        }
    }

    if (showImportDialog) {
        ImportSettingsDialog(
            onDismiss = { showImportDialog = false },
            onImport = { jsonStr ->
                coroutineScope.launch {
                    val success = themePreferences.importSettingsJson(jsonStr)
                    if (success) {
                        showSnackbar("Settings imported successfully ✓")
                    } else {
                        showSnackbar("Failed to parse settings JSON")
                    }
                }
                showImportDialog = false
            }
        )
    }

    if (showResetDialog) {
        NeoDialogContainer(
            onDismissRequest = { showResetDialog = false },
            title = "Reset All Settings?",
            badgeText = "FACTORY RESET",
            icon = Icons.Default.RestartAlt
        ) {
            Text(
                text = "All appearance, scanner, and sharing settings will be restored to their factory defaults.",
                style = NeoTextStyles.Body,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeoSecondaryButton(
                    text = "Cancel",
                    onClick = { showResetDialog = false },
                    backgroundColor = colors.secondaryCard,
                    modifier = Modifier.weight(1f)
                )
                NeoPrimaryButton(
                    text = "Reset",
                    backgroundColor = colors.error,
                    textColor = NeoInkDark,
                    onClick = {
                        coroutineScope.launch {
                            themePreferences.resetToDefaults()
                            showSnackbar("All settings reset to defaults ✓")
                        }
                        showResetDialog = false
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// =========================================================================
// 7. HELP AND SUPPORT PAGE
// =========================================================================
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HelpAndSupportSettingsPage(
    showSnackbar: (String) -> Unit,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val clipboardManager = LocalClipboardManager.current
    val colors = NeoTheme.colors

    var showFaqDialog by remember { mutableStateOf(false) }
    var showTipsDialog by remember { mutableStateOf(false) }
    var showReportProblemDialog by remember { mutableStateOf(false) }

    val whatsappLink = "https://chat.whatsapp.com/IqGsESbDNDNHUWuK4d6t85?s=cl&p=a&iam=2"

    fun openWhatsAppGroup() {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(whatsappLink)).apply {
                setPackage("com.whatsapp")
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(whatsappLink))
                context.startActivity(intent)
            } catch (_: Exception) {
                clipboardManager.setText(AnnotatedString(whatsappLink))
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                showSnackbar("Could not open WhatsApp. Link copied instead.")
            }
        }
    }

    SettingsPageScaffold(
        title = "Help and Support",
        subtitle = "Guides, Community & Troubleshooting",
        onBackClick = onBackClick,
        backButtonTestTag = "help_support_back_button"
    ) {
        SettingsSectionCard(
            title = "COMMUNITY",
            icon = Icons.AutoMirrored.Filled.Chat
        ) {
            NeoCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            openWhatsAppGroup()
                        },
                        onLongClick = {
                            clipboardManager.setText(AnnotatedString(whatsappLink))
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showSnackbar("Link copied")
                        }
                    ),
                cornerRadius = NeoDimens.SecondaryCardRadius,
                backgroundColor = colors.secondaryCard,
                contentPadding = PaddingValues(14.dp)
            ) {
                NeoStickerLabel(
                    text = "WHATSAPP GROUP",
                    rotationDegrees = 2f,
                    backgroundColor = AccentGreen,
                    textColor = NeoInkDark
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NeoLeadingIconSquare(
                        icon = Icons.AutoMirrored.Filled.Chat,
                        tintColor = AccentGreen,
                        iconColor = NeoInkDark
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Join WhatsApp Group",
                            style = NeoTextStyles.RowTitle,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "AAKIF Developer Zone · Updates & announcements",
                            style = NeoTextStyles.Subtitle,
                            color = colors.textSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                NeoPrimaryButton(
                    text = "Join Group",
                    showChevron = true,
                    backgroundColor = AccentGreen,
                    textColor = NeoInkDark,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        openWhatsAppGroup()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        SettingsSectionCard(
            title = "HELP GUIDES",
            icon = Icons.AutoMirrored.Filled.HelpOutline
        ) {
            ModernSettingsLinkRow(
                title = "FAQ / How to Use",
                subtitle = "Step-by-step guide on searching, IMEI scanning & sharing",
                icon = Icons.AutoMirrored.Filled.MenuBook,
                onClick = { showFaqDialog = true }
            )

            NeoDivider()

            ModernSettingsLinkRow(
                title = "Show Tips Again",
                subtitle = "View first-time 3-slide introduction guide",
                icon = Icons.Default.Lightbulb,
                onClick = { showTipsDialog = true }
            )

            NeoDivider()

            ModernSettingsLinkRow(
                title = "Report a Problem",
                subtitle = "Report missing phone models or scraper issues",
                icon = Icons.Default.BugReport,
                onClick = { showReportProblemDialog = true }
            )
        }
    }

    if (showFaqDialog) {
        FaqGuideDialog(onDismiss = { showFaqDialog = false })
    }

    if (showTipsDialog) {
        FirstTimeTipsDialog(onDismiss = { showTipsDialog = false })
    }

    if (showReportProblemDialog) {
        ReportProblemDialog(
            onAction = {
                try {
                    val intent = Intent(Intent.ACTION_SENDTO).apply {
                        data = Uri.parse("mailto:bugs@glassfinder.aakif.dev?subject=Glass%20Finder%20Compatibility%20Issue")
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {
                    showSnackbar("No email app found on device.")
                }
            },
            onDismiss = { showReportProblemDialog = false }
        )
    }
}

// =========================================================================
// 8. ABOUT PAGE
// =========================================================================
@Composable
fun AboutSettingsPage(
    themePreferences: ThemePreferences,
    showSnackbar: (String) -> Unit,
    onUpdateFound: ((AppReleaseInfo) -> Unit)? = null,
    onOpenBackupSettings: (() -> Unit)? = null,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = NeoTheme.colors
    val shareMethod by themePreferences.shareMethod.collectAsState(initial = "whatsapp")
    val cachedReleaseNotes by themePreferences.cachedReleaseNotes.collectAsState(initial = "")
    val cachedReleaseVersion by themePreferences.cachedReleaseVersion.collectAsState(initial = "")
    val autoBackgroundUpdate by themePreferences.autoBackgroundUpdate.collectAsStateWithLifecycle(initialValue = false)

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    var showWhatsNewDialog by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var localUpdateRelease by remember { mutableStateOf<AppReleaseInfo?>(null) }
    var upToDateBannerInfo by remember { mutableStateOf<Pair<String, AppReleaseInfo?>?>(null) }
    var latestLogDialogData by remember { mutableStateOf<Pair<String, String>?>(null) }

    val displayChangelog = remember(cachedReleaseNotes, cachedReleaseVersion) {
        if (cachedReleaseNotes.isNotBlank() &&
            AppUpdateManager.normalizeVersionLabel(cachedReleaseVersion) ==
            AppUpdateManager.normalizeVersionLabel(BuildConfig.VERSION_NAME)
        ) {
            cachedReleaseNotes
        } else {
            AppUpdateManager.BUNDLED_V3_6_RELEASE_NOTES
        }
    }

    SettingsPageScaffold(
        title = "About",
        subtitle = "App Info, Credits & Disclaimer",
        onBackClick = onBackClick,
        backButtonTestTag = "about_back_button"
    ) {
        SettingsSectionCard(
            title = "APP INFO",
            icon = Icons.Default.Info
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Glass Finder",
                        style = NeoTextStyles.CardTitle,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "VERSION ${BuildConfig.VERSION_NAME} (BUILD ${BuildConfig.VERSION_CODE})",
                        style = NeoTextStyles.MonoSmall,
                        color = colors.textSecondary
                    )
                }

                NeoStickerLabel(
                    text = "STABLE",
                    rotationDegrees = 2f,
                    backgroundColor = colors.accent,
                    textColor = colors.onAccent
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Developer credit card
            NeoCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = NeoDimens.SecondaryCardRadius,
                backgroundColor = colors.secondaryCard,
                contentPadding = PaddingValues(14.dp),
                onClick = {
                    try {
                        val uri = Uri.parse("https://instagram.com/princemdaakif")
                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                    } catch (_: Exception) {}
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accent)
                            .border(NeoDimens.BorderWidth, colors.border, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "MA",
                            style = NeoTextStyles.Button,
                            color = colors.onAccent
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Developed by Mohammed Aakif",
                            style = NeoTextStyles.RowTitle,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "INSTAGRAM: @PRINCEMDAAKIF",
                            style = NeoTextStyles.MonoSmall,
                            color = colors.textSecondary
                        )
                    }

                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        SettingsSectionCard(
            title = "UPDATES & SHARING",
            icon = Icons.Default.SystemUpdate
        ) {
            ModernSettingsLinkRow(
                title = if (isCheckingUpdate) "Checking for Updates..." else "Check for Updates",
                subtitle = if (isCheckingUpdate) {
                    "Contacting GitHub Releases..."
                } else {
                    "Current v${BuildConfig.VERSION_NAME} • Tap to check GitHub Releases"
                },
                icon = Icons.Default.SystemUpdate,
                onClick = {
                    if (!isCheckingUpdate) {
                        isCheckingUpdate = true
                        upToDateBannerInfo = null
                        scope.launch {
                            when (val result = AppUpdateManager.checkForUpdate(
                                context = context,
                                themePreferences = themePreferences,
                                force = true
                            )) {
                                is UpdateCheckResult.UpdateAvailable -> {
                                    if (onUpdateFound != null) {
                                        onUpdateFound(result.release)
                                    } else {
                                        localUpdateRelease = result.release
                                    }
                                }
                                is UpdateCheckResult.UpToDate -> {
                                    upToDateBannerInfo = result.currentVersion to result.latestRelease
                                    showSnackbar("You're on the latest version (v${result.currentVersion})")
                                }
                                is UpdateCheckResult.Error -> {
                                    showSnackbar("Update check failed: ${result.message}")
                                }
                                UpdateCheckResult.Skipped -> {
                                    upToDateBannerInfo = BuildConfig.VERSION_NAME to null
                                    showSnackbar("You're on the latest version (v${BuildConfig.VERSION_NAME})")
                                }
                            }
                            isCheckingUpdate = false
                        }
                    }
                }
            )

            upToDateBannerInfo?.let { (currentVer, latestRelease) ->
                Spacer(modifier = Modifier.height(10.dp))
                NeoCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("about_up_to_date_card"),
                    cornerRadius = NeoDimens.SecondaryCardRadius,
                    backgroundColor = colors.accentContainer,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Up to date",
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "You're on the latest version",
                                style = NeoTextStyles.RowTitle.copy(fontSize = 13.5.sp),
                                color = colors.onAccentContainer
                            )
                            Text(
                                text = "Installed v$currentVer",
                                style = NeoTextStyles.MonoSmall,
                                color = colors.onAccentContainer.copy(alpha = 0.78f)
                            )
                        }
                        NeoSecondaryButton(
                            text = "View Latest Log",
                            onClick = {
                                val ver = latestRelease?.versionName ?: currentVer
                                val logText = latestRelease?.changelog?.takeIf { it.isNotBlank() }
                                    ?: displayChangelog
                                latestLogDialogData = ver to logText
                            },
                            backgroundColor = colors.card,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("view_latest_log_button")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            NeoDivider()

            ModernSwitchRow(
                title = "Auto-download & install in background",
                subtitle = "Download & install new releases automatically on launch when install permission is granted",
                icon = Icons.Default.CloudDownload,
                checked = autoBackgroundUpdate,
                onCheckedChange = { enabled ->
                    scope.launch {
                        themePreferences.setAutoBackgroundUpdate(enabled)
                        if (enabled) {
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                                !AppUpdateManager.canPostNotifications(context)
                            ) {
                                try {
                                    notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                } catch (_: Exception) {}
                            }
                            if (!AppUpdateManager.canInstallUnknownApps(context)) {
                                showSnackbar("Enabled — grant 'Install unknown apps' once for hands-free updates")
                            } else {
                                showSnackbar("Background auto-updates enabled ✓")
                            }
                        } else {
                            showSnackbar("Background auto-updates disabled")
                        }
                    }
                }
            )

            NeoDivider()

            ModernSettingsLinkRow(
                title = "Rate App",
                subtitle = "Support development with a 5-star review",
                icon = Icons.Default.Star,
                onClick = {
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${context.packageName}"))
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        showSnackbar("Thank you for your rating and support!")
                    }
                }
            )

            NeoDivider()

            ModernSettingsLinkRow(
                title = "What's New in v${BuildConfig.VERSION_NAME}",
                subtitle = "Smart fallback search, speed boosts & self-updater",
                icon = Icons.Default.NewReleases,
                onClick = { showWhatsNewDialog = true }
            )

            NeoDivider()

            ModernSettingsLinkRow(
                title = "Share App",
                subtitle = "Send Glass Finder with all features via WhatsApp",
                icon = Icons.Default.Share,
                onClick = {
                    val shareText = """
🚀 *Glass Finder (v${BuildConfig.VERSION_NAME}) by AAKIF — Tempered Glass Compatibility Finder* 🔥

📱 *Find 100% compatible tempered glasses for any phone model in seconds!*

✨ *Key Features:*
⚡ *Smart Multi-Fallback & Twin Aliases*: Finds matches even with extra suffixes ("5G", "India") and cross-matches twin screens (Vivo/iQOO, Redmi/POCO, Narzo/Realme).
🚀 *Turbo Cached Performance*: Instant stale-while-revalidate caching & offline compatibility search.
🎨 *Neo-Brutalism Paper UI*: Tactile high-contrast Light & Dark themes with 10 live accent colors.
📷 *Smart Barcode & IMEI Scanner*: Point camera at phone box or dial *#06# to auto-detect phone models with Phonecheck.
🔍 *Integrated Google Lens*: 1-tap photo scan redirects to Google Lens and automatically extracts phone model info.
🎙️ *Voice Search*: Hands-free search with instant spoken model recognition.
💬 *WhatsApp 1-Tap Sharing*: Send compatible models directly to customers or colleagues with clean formatting.
🔄 *In-App Self-Updater*: Automatic GitHub release checks with live changelog and 1-tap APK install.
""".trimIndent()
                    executeAppShare(context, shareText, shareMethod)
                }
            )
        }

        // Existing Disclaimer Card
        SettingsSectionCard(
            title = "DISCLAIMER",
            icon = Icons.Default.Gavel
        ) {
            Text(
                text = "Compatibility data is provided for workshop technician assistance. Please verify physical dimensions before installation. All brand trademarks (Meibo, NE-Minute, and device manufacturers) belong to their respective owners.",
                style = NeoTextStyles.Body,
                color = colors.textSecondary
            )
        }
    }

    if (showWhatsNewDialog) {
        WhatsNewChangelogDialog(
            versionName = BuildConfig.VERSION_NAME,
            markdownNotes = displayChangelog,
            onDismiss = { showWhatsNewDialog = false }
        )
    }

    latestLogDialogData?.let { (ver, notes) ->
        WhatsNewChangelogDialog(
            versionName = ver,
            markdownNotes = notes,
            onDismiss = { latestLogDialogData = null }
        )
    }

    localUpdateRelease?.let { release ->
        AppUpdateDialog(
            release = release,
            onDismiss = { localUpdateRelease = null },
            showSnackbar = showSnackbar,
            onOpenBackupSettings = onOpenBackupSettings?.let { openBackup ->
                {
                    localUpdateRelease = null
                    openBackup()
                }
            }
        )
    }
}

// =========================================================================
// DIALOGS
// =========================================================================
@Composable
fun FaqGuideDialog(onDismiss: () -> Unit) {
    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = "FAQ & How to Use",
        badgeText = "GUIDE",
        icon = Icons.AutoMirrored.Filled.MenuBook
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FaqItem(
                q = "How do I search compatible tempered glasses?",
                a = "Type the phone model name (e.g. 'V70Elite' or 'X300') in the search bar. Both Meibo and NE-Minute catalogs search simultaneously."
            )
            FaqItem(
                q = "How does the IMEI Camera Scanner work?",
                a = "Tap the camera icon in the top header. Align the box barcode or 15-digit IMEI number in the frame. The app validates via Luhn check and queries Phonecheck."
            )
            FaqItem(
                q = "How do I copy or share compatibility?",
                a = "Tap the copy icon on any card to copy the 'Compatible: ...' model list. Tap share to send directly to WhatsApp or system share sheet."
            )
            FaqItem(
                q = "Can I use the app offline?",
                a = "Yes! Previously loaded catalogs remain cached locally so you can search anytime."
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        NeoPrimaryButton(
            text = "Got It",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun FaqItem(q: String, a: String) {
    val colors = NeoTheme.colors
    NeoCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        backgroundColor = colors.secondaryCard,
        contentPadding = PaddingValues(12.dp)
    ) {
        Text(
            text = q,
            style = NeoTextStyles.RowTitle.copy(fontSize = 13.5.sp),
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = a,
            style = NeoTextStyles.Subtitle,
            color = colors.textSecondary
        )
    }
}

@Composable
fun SetPinDialog(
    currentPin: String,
    onDismiss: () -> Unit,
    onPinSet: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val colors = NeoTheme.colors

    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = if (currentPin.isEmpty()) "Set 4-Digit PIN" else "Change App Lock PIN",
        badgeText = "SECURITY",
        icon = Icons.Default.Lock
    ) {
        NeoTextField(
            value = pin,
            onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) { pin = it; errorMessage = null } },
            label = "Enter 4-Digit PIN",
            placeholder = "••••",
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
        )
        Spacer(modifier = Modifier.height(12.dp))
        NeoTextField(
            value = confirmPin,
            onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) { confirmPin = it; errorMessage = null } },
            label = "Confirm PIN",
            placeholder = "••••",
            isError = errorMessage != null,
            supportingText = errorMessage,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NeoSecondaryButton(
                text = "Cancel",
                onClick = onDismiss,
                backgroundColor = colors.secondaryCard,
                modifier = Modifier.weight(1f)
            )
            NeoPrimaryButton(
                text = "Save PIN",
                onClick = {
                    if (pin.length != 4) {
                        errorMessage = "PIN must be exactly 4 digits"
                    } else if (pin != confirmPin) {
                        errorMessage = "PINs do not match"
                    } else {
                        onPinSet(pin)
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun ImportSettingsDialog(
    onDismiss: () -> Unit,
    onImport: (String) -> Unit
) {
    var jsonText by remember { mutableStateOf("") }
    val colors = NeoTheme.colors

    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = "Import Settings Backup",
        badgeText = "BACKUP",
        icon = Icons.Default.Download
    ) {
        Text(
            text = "Paste the JSON configuration string exported from another device or backup:",
            style = NeoTextStyles.Subtitle,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        NeoTextField(
            value = jsonText,
            onValueChange = { jsonText = it },
            placeholder = "Paste JSON here...",
            singleLine = false,
            maxLines = 6,
            modifier = Modifier.heightIn(min = 120.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NeoSecondaryButton(
                text = "Cancel",
                onClick = onDismiss,
                backgroundColor = colors.secondaryCard,
                modifier = Modifier.weight(1f)
            )
            NeoPrimaryButton(
                text = "Import",
                enabled = jsonText.trim().isNotEmpty(),
                onClick = { onImport(jsonText.trim()) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun SettingsInfoDialog(
    title: String,
    content: String,
    onDismiss: () -> Unit
) {
    val colors = NeoTheme.colors
    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = title,
        badgeText = "INFO",
        icon = Icons.Default.Info
    ) {
        Text(
            text = content,
            style = NeoTextStyles.Body,
            color = colors.textSecondary,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState())
        )
        Spacer(modifier = Modifier.height(18.dp))
        NeoPrimaryButton(
            text = "Close",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun ReportProblemDialog(
    onAction: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = NeoTheme.colors
    NeoDialogContainer(
        onDismissRequest = onDismiss,
        title = "Report a Problem",
        badgeText = "ISSUE",
        icon = Icons.Default.BugReport
    ) {
        Text(
            text = "Found an incorrect glass model compatibility or server fetch error? Let us know.",
            style = NeoTextStyles.Body,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NeoSecondaryButton(
                text = "Cancel",
                onClick = onDismiss,
                backgroundColor = colors.secondaryCard,
                modifier = Modifier.weight(1f)
            )
            NeoPrimaryButton(
                text = "Report Issue",
                onClick = {
                    onAction()
                    onDismiss()
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}
