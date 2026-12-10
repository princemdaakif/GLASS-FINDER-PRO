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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.glassfinderpro.aakif.ui.*
import com.glassfinderpro.aakif.ui.theme.*
import kotlinx.coroutines.launch
import java.util.Locale

enum class SettingsPage {
    HOME,
    APPEARANCE,
    COPY_AND_SHARE,
    SCANNER_AND_VOICE,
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
    onUpdateFound: ((AppReleaseInfo) -> Unit)? = null,
    onBackClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var currentPage by remember { mutableStateOf(SettingsPage.HOME) }

    // Collect preferences used for home subtitles & transition preferences
    val currentThemeMode by themePreferences.themeMode.collectAsState(initial = "system")
    val currentAccentColor by themePreferences.accentColor.collectAsState(initial = "coral")
    val shareMethod by themePreferences.shareMethod.collectAsState(initial = "whatsapp")
    val voiceSearchEnabled by themePreferences.voiceSearchEnabled.collectAsState(initial = true)
    val fastModeEnabled by themePreferences.fastMode.collectAsState(initial = true)
    val reduceAnimationsEnabled by themePreferences.reduceAnimations.collectAsState(initial = false)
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

    // Intercept system back button when viewing any sub-page to return to Settings Home
    BackHandler(enabled = currentPage != SettingsPage.HOME) {
        currentPage = SettingsPage.HOME
    }

    val transitionDuration = if (reduceAnimationsEnabled) 40 else 190

    NeoGrainBackground(modifier = modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = currentPage,
            transitionSpec = {
                if (reduceAnimationsEnabled) {
                    fadeIn(tween(40)).togetherWith(fadeOut(tween(40)))
                } else if (targetState != SettingsPage.HOME) {
                    // Navigating forward into a sub-page
                    (slideInHorizontally(
                        animationSpec = tween(transitionDuration, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> (fullWidth * 0.14f).toInt() }
                    ) + fadeIn(tween(transitionDuration, easing = LinearOutSlowInEasing)))
                        .togetherWith(
                            slideOutHorizontally(
                                animationSpec = tween(transitionDuration, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> (-fullWidth * 0.08f).toInt() }
                            ) + fadeOut(tween(transitionDuration - 20, easing = FastOutLinearInEasing))
                        )
                } else {
                    // Navigating back to Settings Home
                    (slideInHorizontally(
                        animationSpec = tween(transitionDuration, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> (-fullWidth * 0.10f).toInt() }
                    ) + fadeIn(tween(transitionDuration, easing = LinearOutSlowInEasing)))
                        .togetherWith(
                            slideOutHorizontally(
                                animationSpec = tween(transitionDuration, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> (fullWidth * 0.14f).toInt() }
                            ) + fadeOut(tween(transitionDuration - 20, easing = FastOutLinearInEasing))
                        )
                }
            },
            label = "SettingsPageTransition"
        ) { page ->
            when (page) {
                SettingsPage.HOME -> {
                    SettingsHomePage(
                        currentThemeMode = currentThemeMode,
                        currentAccentColor = currentAccentColor,
                        shareMethod = shareMethod,
                        voiceSearchEnabled = voiceSearchEnabled,
                        fastModeEnabled = fastModeEnabled,
                        storageDisplaySize = storageDisplaySize,
                        appLockEnabled = appLockEnabled,
                        onBackClick = onBackClick,
                        onOpenPage = { target ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentPage = target
                        }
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

                SettingsPage.SCANNER_AND_VOICE -> {
                    ScannerAndVoiceSettingsPage(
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
                        showSnackbar = showSnackbar,
                        onBackClick = { currentPage = SettingsPage.HOME }
                    )
                }

                SettingsPage.ABOUT -> {
                    AboutSettingsPage(
                        themePreferences = themePreferences,
                        showSnackbar = showSnackbar,
                        onUpdateFound = onUpdateFound,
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
    storageDisplaySize: String,
    appLockEnabled: Boolean,
    onBackClick: (() -> Unit)?,
    onOpenPage: (SettingsPage) -> Unit
) {
    val colors = NeoTheme.colors
    val themeLabel = when (currentThemeMode) {
        "light" -> "Light"
        "dark" -> "Dark"
        else -> "System"
    }
    val accentLabel = NeoAccent.fromKey(currentAccentColor).displayName
    val shareLabel = if (shareMethod == "whatsapp") "WhatsApp" else "System Sheet"

    SettingsPageScaffold(
        title = "Settings",
        subtitle = "Preferences & Controls",
        onBackClick = onBackClick,
        backButtonTestTag = "settings_back_button"
    ) {
        // 1. Appearance
        SettingsHomeCard(
            title = "Appearance",
            subtitle = "$themeLabel theme · $accentLabel accent · layout",
            icon = Icons.Default.Palette,
            iconBgColor = colors.accent,
            iconTintColor = colors.onAccent,
            testTag = "settings_card_appearance",
            onClick = { onOpenPage(SettingsPage.APPEARANCE) }
        )

        // 2. Copy and Share
        SettingsHomeCard(
            title = "Copy and Share",
            subtitle = "$shareLabel · copy format & separators",
            icon = Icons.Default.Share,
            iconBgColor = AccentBlue,
            iconTintColor = NeoInkDark,
            testTag = "settings_card_copy_share",
            onClick = { onOpenPage(SettingsPage.COPY_AND_SHARE) }
        )

        // 3. Scanner and Voice
        SettingsHomeCard(
            title = "Scanner and Voice",
            subtitle = if (voiceSearchEnabled) "IMEI camera, torch, history & voice on" else "IMEI camera, torch & scan history",
            icon = Icons.Default.CameraAlt,
            iconBgColor = AccentTeal,
            iconTintColor = NeoInkDark,
            testTag = "settings_card_scanner_voice",
            onClick = { onOpenPage(SettingsPage.SCANNER_AND_VOICE) }
        )

        // 4. Performance and Data
        SettingsHomeCard(
            title = "Performance and Data",
            subtitle = "${if (fastModeEnabled) "Fast mode" else "Standard"} · sync & $storageDisplaySize cache",
            icon = Icons.Default.Speed,
            iconBgColor = AccentAmber,
            iconTintColor = NeoInkDark,
            testTag = "settings_card_performance_data",
            onClick = { onOpenPage(SettingsPage.PERFORMANCE_AND_DATA) }
        )

        // 5. Privacy and Security
        SettingsHomeCard(
            title = "Privacy and Security",
            subtitle = if (appLockEnabled) "PIN lock active · history & API notice" else "App lock, history privacy & API notice",
            icon = Icons.Default.Security,
            iconBgColor = AccentPurple,
            iconTintColor = NeoInkDark,
            testTag = "settings_card_privacy_security",
            onClick = { onOpenPage(SettingsPage.PRIVACY_AND_SECURITY) }
        )

        // 6. Backup
        SettingsHomeCard(
            title = "Backup",
            subtitle = "Export, import & reset all preferences",
            icon = Icons.Default.Backup,
            iconBgColor = AccentCyan,
            iconTintColor = NeoInkDark,
            testTag = "settings_card_backup",
            onClick = { onOpenPage(SettingsPage.BACKUP) }
        )

        // 7. Help and Support
        SettingsHomeCard(
            title = "Help and Support",
            subtitle = "WhatsApp group, FAQ, tips & issue report",
            icon = Icons.AutoMirrored.Filled.HelpOutline,
            iconBgColor = AccentGreen,
            iconTintColor = NeoInkDark,
            testTag = "settings_card_help_support",
            onClick = { onOpenPage(SettingsPage.HELP_AND_SUPPORT) }
        )

        // 8. About
        SettingsHomeCard(
            title = "About",
            subtitle = "A2Z GlassFinder Pro v${BuildConfig.VERSION_NAME} · Mohammed Aakif",
            icon = Icons.Default.Info,
            iconBgColor = AccentOrange,
            iconTintColor = NeoInkDark,
            testTag = "settings_card_about",
            onClick = { onOpenPage(SettingsPage.ABOUT) }
        )
    }
}

/**
 * Shared scaffold for the Settings Home screen and all 8 Settings sub-pages.
 * Includes centered bold title, square Neo-Brutalist back button, thick header divider,
 * and scrollable 20dp padded content column with 16dp card spacing.
 */
@Composable
fun SettingsPageScaffold(
    title: String,
    subtitle: String? = null,
    onBackClick: (() -> Unit)?,
    backButtonTestTag: String = "settings_subpage_back_button",
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = NeoTheme.colors
    val scrollState = rememberScrollState()

    Column(modifier = Modifier.fillMaxSize()) {
        NeoTopHeader(
            title = title,
            subtitle = subtitle,
            onBackClick = onBackClick,
            backButtonTestTag = backButtonTestTag
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(NeoDimens.BorderWidth)
                .background(colors.border)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .navigationBarsPadding()
                .padding(horizontal = NeoDimens.ScreenPadding, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(NeoDimens.CardSpacing)
        ) {
            content()
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

/**
 * Large tappable Neo-Brutalist category card used on the Settings Home screen.
 * Leading icon in small bordered square, bold title, gray subtitle, and trailing chevron.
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
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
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
                size = 46.dp,
                iconSize = 22.dp,
                tintColor = iconBgColor,
                iconColor = iconTintColor
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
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
                tint = colors.textPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Neo-Brutalist Section Card with -2° rotated sticker pill header.
 */
@Composable
fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = NeoTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        NeoStickerLabel(
            text = title,
            icon = icon,
            rotationDegrees = -2f,
            backgroundColor = colors.card,
            textColor = colors.textPrimary,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
        )
        NeoCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = NeoDimens.CardRadius,
            backgroundColor = colors.card,
            contentPadding = PaddingValues(18.dp),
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
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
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
            .padding(vertical = 10.dp),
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
                    tintColor = if (checked) colors.accent else colors.secondaryCard,
                    iconColor = if (checked) colors.onAccent else colors.textPrimary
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
            .padding(vertical = 12.dp, horizontal = 2.dp),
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
                tintColor = if (isDestructive) colors.error else colors.secondaryCard,
                iconColor = if (isDestructive) NeoInkDark else colors.textPrimary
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
            tint = colors.textPrimary,
            modifier = Modifier.size(20.dp)
        )
    }
}
