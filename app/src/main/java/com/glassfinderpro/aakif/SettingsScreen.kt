package com.glassfinderpro.aakif

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassfinderpro.aakif.ui.*
import com.glassfinderpro.aakif.ui.theme.*
import kotlinx.coroutines.launch
import java.util.Locale

enum class SettingsPage {
    HOME,
    APPEARANCE,
    COPY_AND_SHARE,
    VOICE_SEARCH,
    PERFORMANCE_AND_DATA,
    PRIVACY_AND_SECURITY,
    BACKUP,
    HELP_AND_SUPPORT,
    ABOUT
}

@Composable
fun SettingsScreen(
    themePreferences: ThemePreferences,
    showSnackbar: (String) -> Unit,
    initialPage: SettingsPage = SettingsPage.HOME,
    lastSearchedModel: String = "",
    onUpdateFound: ((AppReleaseInfo) -> Unit)? = null,
    onOpenPhotoTools: (() -> Unit)? = null,
    onBackClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val view = LocalView.current

    var currentPage by remember(initialPage) { mutableStateOf(initialPage) }

    val initialUiConfig = remember { themePreferences.getInitialUiConfig() }
    val uiConfig by themePreferences.appUiConfigFlow.collectAsStateWithLifecycle(initialValue = initialUiConfig)
    val shareMethod by themePreferences.shareMethod.collectAsState(initial = "whatsapp")
    val voiceSearchEnabled by themePreferences.voiceSearchEnabled.collectAsState(initial = true)
    val fastModeEnabled by themePreferences.fastMode.collectAsState(initial = true)
    val appLockEnabled by themePreferences.appLockEnabled.collectAsState(initial = false)

    var storageDisplaySize by remember { mutableStateOf("Calculating...") }

    fun refreshStorageSize() {
        coroutineScope.launch {
            val totalBytes = themePreferences.calculateTotalStorageUsed()
            val mb = (totalBytes / (1024.0 * 1024.0)).coerceAtLeast(0.1)
            storageDisplaySize = String.format(Locale.US, "%.1f MB", mb)
        }
    }

    LaunchedEffect(Unit) {
        refreshStorageSize()
    }

    BackHandler(enabled = currentPage != SettingsPage.HOME) {
        currentPage = SettingsPage.HOME
    }

    val reduceAnimationsEnabled = uiConfig.animationsDisabled
    val transitionDuration = when {
        reduceAnimationsEnabled -> 1
        uiConfig.motionProfile == MotionProfile.SNAPPY_FAST -> 120
        else -> 185
    }

    NeoGrainBackground(modifier = modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = currentPage,
            transitionSpec = {
                if (reduceAnimationsEnabled) {
                    fadeIn(tween(1)).togetherWith(fadeOut(tween(1)))
                } else if (targetState != SettingsPage.HOME) {
                    (slideInHorizontally(
                        animationSpec = tween(transitionDuration, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> (fullWidth * 0.14f).toInt() }
                    ) + fadeIn(tween(transitionDuration, easing = LinearOutSlowInEasing)))
                        .togetherWith(
                            slideOutHorizontally(
                                animationSpec = tween(transitionDuration, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> (-fullWidth * 0.08f).toInt() }
                            ) + fadeOut(tween((transitionDuration - 20).coerceAtLeast(10), easing = FastOutLinearInEasing))
                        )
                } else {
                    (slideInHorizontally(
                        animationSpec = tween(transitionDuration, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> (-fullWidth * 0.10f).toInt() }
                    ) + fadeIn(tween(transitionDuration, easing = LinearOutSlowInEasing)))
                        .togetherWith(
                            slideOutHorizontally(
                                animationSpec = tween(transitionDuration, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> (fullWidth * 0.14f).toInt() }
                            ) + fadeOut(tween((transitionDuration - 20).coerceAtLeast(10), easing = FastOutLinearInEasing))
                        )
                }
            },
            label = "SettingsPageTransition"
        ) { page ->
            when (page) {
                SettingsPage.HOME -> {
                    SettingsHomePage(
                        currentThemeMode = uiConfig.themeMode,
                        currentAccentColor = uiConfig.accentColor,
                        shareMethod = shareMethod,
                        voiceSearchEnabled = voiceSearchEnabled,
                        fastModeEnabled = fastModeEnabled,
                        motionProfile = uiConfig.motionProfile,
                        highRefreshRate = uiConfig.highRefreshRate,
                        storageDisplaySize = storageDisplaySize,
                        appLockEnabled = appLockEnabled,
                        onBackClick = onBackClick,
                        onOpenPhotoTools = onOpenPhotoTools?.let { callback ->
                            {
                                performConfiguredHaptic(view, uiConfig.hapticStrength)
                                callback()
                            }
                        },
                        onOpenPage = { target ->
                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                            currentPage = target
                        },
                        showSnackbar = showSnackbar
                    )
                }

                SettingsPage.APPEARANCE -> {
                    AppearanceSettingsPage(
                        themePreferences = themePreferences,
                        showSnackbar = showSnackbar,
                        onBackClick = { currentPage = SettingsPage.HOME }
                    )
                }

                SettingsPage.COPY_AND_SHARE -> {
                    CopyAndShareSettingsPage(
                        themePreferences = themePreferences,
                        showSnackbar = showSnackbar,
                        onBackClick = { currentPage = SettingsPage.HOME }
                    )
                }

                SettingsPage.VOICE_SEARCH -> {
                    VoiceSearchSettingsPage(
                        themePreferences = themePreferences,
                        showSnackbar = showSnackbar,
                        onBackClick = { currentPage = SettingsPage.HOME }
                    )
                }

                SettingsPage.PERFORMANCE_AND_DATA -> {
                    PerformanceAndDataSettingsPage(
                        themePreferences = themePreferences,
                        storageDisplaySize = storageDisplaySize,
                        onRefreshStorage = { refreshStorageSize() },
                        showSnackbar = showSnackbar,
                        onBackClick = { currentPage = SettingsPage.HOME }
                    )
                }

                SettingsPage.PRIVACY_AND_SECURITY -> {
                    PrivacyAndSecuritySettingsPage(
                        themePreferences = themePreferences,
                        onRefreshStorage = { refreshStorageSize() },
                        showSnackbar = showSnackbar,
                        onBackClick = { currentPage = SettingsPage.HOME }
                    )
                }

                SettingsPage.BACKUP -> {
                    BackupSettingsPage(
                        themePreferences = themePreferences,
                        showSnackbar = showSnackbar,
                        onBackClick = { currentPage = SettingsPage.HOME }
                    )
                }

                SettingsPage.HELP_AND_SUPPORT -> {
                    HelpAndSupportSettingsPage(
                        lastSearchedModel = lastSearchedModel,
                        showSnackbar = showSnackbar,
                        onBackClick = { currentPage = SettingsPage.HOME }
                    )
                }

                SettingsPage.ABOUT -> {
                    AboutSettingsPage(
                        themePreferences = themePreferences,
                        showSnackbar = showSnackbar,
                        onUpdateFound = onUpdateFound,
                        onOpenBackupSettings = { currentPage = SettingsPage.BACKUP },
                        onBackClick = { currentPage = SettingsPage.HOME }
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsHomePage(
    currentThemeMode: String,
    currentAccentColor: String,
    shareMethod: String,
    voiceSearchEnabled: Boolean,
    fastModeEnabled: Boolean,
    motionProfile: MotionProfile,
    highRefreshRate: Boolean,
    storageDisplaySize: String,
    appLockEnabled: Boolean,
    onBackClick: (() -> Unit)?,
    onOpenPhotoTools: (() -> Unit)?,
    onOpenPage: (SettingsPage) -> Unit,
    showSnackbar: (String) -> Unit
) {
    val colors = NeoTheme.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showCrashLogDialog by remember { mutableStateOf(false) }
    var crashLogText by remember { mutableStateOf<String?>(null) }
    val themeLabel = AppThemeMode.fromKey(currentThemeMode).label
    val accentLabel = NeoAccent.fromKey(currentAccentColor).displayName
    val shareLabel = if (shareMethod == "whatsapp") "WhatsApp" else "System Sheet"
    val hzTag = if (highRefreshRate) " · 120Hz" else ""

    SettingsPageScaffold(
        title = "Settings",
        subtitle = "Preferences & Controls",
        onBackClick = onBackClick,
        backButtonTestTag = "settings_back_button"
    ) {
        if (onOpenPhotoTools != null) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "TOOLS",
                    style = androidx.compose.ui.text.TextStyle(
                        fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                        fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        letterSpacing = androidx.compose.ui.unit.TextUnit(0.8f, androidx.compose.ui.unit.TextUnitType.Sp),
                        color = colors.textSecondary
                    ),
                    modifier = Modifier.padding(start = 4.dp)
                )
                SettingsHomeCard(
                    title = "AI Photo Shop Tools",
                    subtitle = "Passport, AI Extend, Eraser & A4 Print in one editor",
                    icon = Icons.Rounded.AutoFixHigh,
                    iconBgColor = colors.accent,
                    iconTintColor = colors.onAccent,
                    testTag = "settings_card_photo_tools",
                    onClick = onOpenPhotoTools
                )
            }
        }

        SettingsHomeCard(
            title = "Appearance",
            subtitle = "$themeLabel · $accentLabel · surface & layout",
            icon = Icons.Default.Palette,
            iconBgColor = colors.accent,
            iconTintColor = colors.onAccent,
            testTag = "settings_card_appearance",
            onClick = { onOpenPage(SettingsPage.APPEARANCE) }
        )

        SettingsHomeCard(
            title = "Copy and Share",
            subtitle = "$shareLabel · copy format & separators",
            icon = Icons.Default.Share,
            iconBgColor = AccentCobalt,
            iconTintColor = contrastOnAccent(AccentCobalt),
            testTag = "settings_card_copy_share",
            onClick = { onOpenPage(SettingsPage.COPY_AND_SHARE) }
        )

        SettingsHomeCard(
            title = "Voice Search",
            subtitle = if (voiceSearchEnabled) "Microphone voice input in search bar is on" else "Microphone voice input in search bar is off",
            icon = Icons.Default.Mic,
            iconBgColor = AccentTeal,
            iconTintColor = contrastOnAccent(AccentTeal),
            testTag = "settings_card_voice_search",
            onClick = { onOpenPage(SettingsPage.VOICE_SEARCH) }
        )

        SettingsHomeCard(
            title = "Performance and Data",
            subtitle = "${motionProfile.label}$hzTag · ${if (fastModeEnabled) "Turbo" else "Std"} · $storageDisplaySize",
            icon = Icons.Default.Speed,
            iconBgColor = AccentAmber,
            iconTintColor = contrastOnAccent(AccentAmber),
            testTag = "settings_card_performance_data",
            onClick = { onOpenPage(SettingsPage.PERFORMANCE_AND_DATA) }
        )

        SettingsHomeCard(
            title = "Privacy and Security",
            subtitle = if (appLockEnabled) "PIN lock active · history & API notice" else "App lock, history privacy & API notice",
            icon = Icons.Default.Security,
            iconBgColor = AccentViolet,
            iconTintColor = contrastOnAccent(AccentViolet),
            testTag = "settings_card_privacy_security",
            onClick = { onOpenPage(SettingsPage.PRIVACY_AND_SECURITY) }
        )

        SettingsHomeCard(
            title = "Backup",
            subtitle = "Export, import & reset all preferences",
            icon = Icons.Default.Backup,
            iconBgColor = AccentCyan,
            iconTintColor = contrastOnAccent(AccentCyan),
            testTag = "settings_card_backup",
            onClick = { onOpenPage(SettingsPage.BACKUP) }
        )

        SettingsHomeCard(
            title = "Help and Support",
            subtitle = "WhatsApp group, FAQ, tips & issue report",
            icon = Icons.AutoMirrored.Filled.HelpOutline,
            iconBgColor = AccentEmerald,
            iconTintColor = contrastOnAccent(AccentEmerald),
            testTag = "settings_card_help_support",
            onClick = { onOpenPage(SettingsPage.HELP_AND_SUPPORT) }
        )

        SettingsHomeCard(
            title = "About",
            subtitle = "Glass Finder v${BuildConfig.VERSION_NAME} · AAKIF",
            icon = Icons.Default.Info,
            iconBgColor = AccentCoral,
            iconTintColor = contrastOnAccent(AccentCoral),
            testTag = "settings_card_about",
            onClick = { onOpenPage(SettingsPage.ABOUT) }
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "DIAGNOSTICS",
                style = androidx.compose.ui.text.TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                    color = colors.textSecondary
                ),
                modifier = Modifier.padding(start = 4.dp)
            )
            SettingsHomeCard(
                title = "View Last Crash Log",
                subtitle = "Local error trace stored on this device",
                icon = Icons.Rounded.BugReport,
                iconBgColor = colors.secondaryCard,
                iconTintColor = colors.textPrimary,
                testTag = "settings_card_crash_log",
                onClick = {
                    crashLogText = GlassFinderApp.readLastCrashLog(context)
                    showCrashLogDialog = true
                }
            )
        }
    }

    if (showCrashLogDialog) {
        val logScroll = rememberScrollState()
        AlertDialog(
            onDismissRequest = { showCrashLogDialog = false },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Last Crash Log",
                    style = androidx.compose.ui.text.TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 16.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        letterSpacing = 0.sp,
                        color = colors.textPrimary
                    )
                )
            },
            text = {
                val trace = crashLogText
                if (trace.isNullOrBlank()) {
                    Text(
                        text = "No crashes recorded on this device.",
                        style = androidx.compose.ui.text.TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 13.sp,
                            letterSpacing = 0.sp,
                            color = colors.textSecondary
                        )
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.background,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                    ) {
                        Text(
                            text = trace,
                            style = androidx.compose.ui.text.TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                                color = colors.textPrimary
                            ),
                            modifier = Modifier
                                .verticalScroll(logScroll)
                                .padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!crashLogText.isNullOrBlank()) {
                        TextButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(crashLogText.orEmpty()))
                                showSnackbar("Crash log copied")
                            },
                            modifier = Modifier.testTag("crash_log_copy_btn")
                        ) {
                            Text("Copy", color = colors.accent)
                        }
                        TextButton(
                            onClick = {
                                GlassFinderApp.clearLastCrashLog(context)
                                crashLogText = null
                                showSnackbar("Crash log cleared")
                            },
                            modifier = Modifier.testTag("crash_log_clear_btn")
                        ) {
                            Text("Clear", color = colors.error)
                        }
                    }
                    TextButton(
                        onClick = { showCrashLogDialog = false },
                        modifier = Modifier.testTag("crash_log_close_btn")
                    ) {
                        Text("Close", color = colors.textPrimary)
                    }
                }
            }
        )
    }
}

/**
 * Shared scaffold for the Settings Home screen and all 8 Settings sub-pages.
 */
@Composable
fun SettingsPageScaffold(
    title: String,
    subtitle: String? = null,
    onBackClick: (() -> Unit)?,
    backButtonTestTag: String = "settings_subpage_back_button",
    content: @Composable ColumnScope.() -> Unit
) {
    val scrollState = rememberScrollState()

    Column(modifier = Modifier.fillMaxSize()) {
        NeoTopHeader(
            title = title,
            subtitle = subtitle,
            onBackClick = onBackClick,
            backButtonTestTag = backButtonTestTag
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .navigationBarsPadding()
                .padding(horizontal = NeoDimens.ScreenPadding, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(NeoDimens.CardSpacing)
        ) {
            content()
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

/**
 * Large tappable Material 3 category card used on the Settings Home screen.
 */
@Composable
fun SettingsHomeCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconBgColor: Color,
    iconTintColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = NeoTheme.colors

    NeoCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        cornerRadius = NeoDimens.CardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            NeoLeadingIconSquare(
                icon = icon,
                contentDescription = title,
                size = 44.dp,
                iconSize = 22.dp,
                tintColor = iconBgColor,
                iconColor = iconTintColor
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = NeoTextStyles.CardTitle,
                    color = colors.textPrimary
                )
                Text(
                    text = subtitle,
                    style = NeoTextStyles.Subtitle,
                    color = colors.textSecondary
                )
            }

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "Open $title",
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Clean Material 3 Section Card with a tonal pill header.
 */
@Composable
fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    headerTrailingContent: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = NeoTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 2.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            NeoStickerLabel(
                text = title,
                icon = icon,
                backgroundColor = colors.accentContainer,
                textColor = colors.onAccentContainer
            )
            headerTrailingContent?.invoke()
        }
        NeoCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = NeoDimens.CardRadius,
            backgroundColor = colors.card,
            contentPadding = PaddingValues(16.dp),
            content = content
        )
    }
}

@Composable
fun SegmentButton(
    label: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    NeoChip(
        label = label,
        selected = isSelected,
        onClick = onClick,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp)
    )
}

@Composable
fun ModernSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null
) {
    val colors = NeoTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (icon != null) {
                NeoLeadingIconSquare(
                    icon = icon,
                    tintColor = if (checked) colors.accentContainer else colors.secondaryCard,
                    iconColor = if (checked) colors.onAccentContainer else colors.textPrimary
                )
            }
            Column {
                Text(
                    text = title,
                    style = NeoTextStyles.RowTitle,
                    color = colors.textPrimary
                )
                Text(
                    text = subtitle,
                    style = NeoTextStyles.Subtitle,
                    color = colors.textSecondary
                )
            }
        }
        NeoSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
fun ModernSettingsLinkRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val colors = NeoTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NeoLeadingIconSquare(
                icon = icon,
                tintColor = if (isDestructive) colors.error.copy(alpha = 0.14f) else colors.secondaryCard,
                iconColor = if (isDestructive) colors.error else colors.textPrimary
            )
            Column {
                Text(
                    text = title,
                    style = NeoTextStyles.RowTitle,
                    color = if (isDestructive) colors.error else colors.textPrimary
                )
                Text(
                    text = subtitle,
                    style = NeoTextStyles.Subtitle,
                    color = colors.textSecondary
                )
            }
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}
