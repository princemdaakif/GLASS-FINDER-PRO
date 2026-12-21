package com.glassfinderpro.aakif

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassfinderpro.aakif.ui.NeoDivider
import com.glassfinderpro.aakif.ui.theme.InterFontFamily
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.PremiumCardBottom
import com.glassfinderpro.aakif.ui.theme.PremiumCardTop

/**
 * Top-level 3-Section Shell destinations for **Glass Finder** (*Developed by Mohammed Aakif*).
 * Adapts cleanly across all 7 existing app themes and 10 accent colors via `NeoTheme.colors`.
 */
@Immutable
enum class AppSection(
    val label: String,
    val headerSubtitle: String,
    val icon: ImageVector,
    val testTag: String
) {
    GLASS_FINDER(
        label = "Glass Finder",
        headerSubtitle = "Tempered glass finder",
        icon = Icons.Rounded.Search,
        testTag = "mode_tile_glass_finder"
    ),
    SPARE_PARTS(
        label = "Spare Parts",
        headerSubtitle = "Spare parts finder",
        icon = Icons.Rounded.Build,
        testTag = "mode_tile_spare_parts"
    ),
    COVERS(
        label = "Covers",
        headerSubtitle = "Back & flip cover finder",
        icon = Icons.Rounded.Smartphone,
        testTag = "mode_tile_covers"
    )
}

private fun shellTextStyle(
    sizeSp: Float,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified,
    tabular: Boolean = false,
    letterSpacingSp: Float = 0f
) = TextStyle(
    fontFamily = InterFontFamily,
    fontSize = sizeSp.sp,
    fontWeight = weight,
    letterSpacing = letterSpacingSp.sp,
    color = color,
    fontFeatureSettings = if (tabular) "tnum" else null
)

/**
 * Sleek transparent top header featuring the glowing rounded-square app logo, `"Glass Finder"`
 * (`19.sp` bold) with active tab subtitle, rounded-tile `⋮` overflow menu (`Settings` +
 * `AI Photo Shop Tools`), and clean underline tabs with a smooth `200ms` sliding `3.dp` blue bar.
 */
@Composable
fun AppModeHeader(
    activeSection: AppSection,
    visible: Boolean,
    applyStatusBarPadding: Boolean,
    onSelectSection: (AppSection) -> Unit,
    onTitleClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPhotoTools: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val haptic = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    val logoStart = lerp(colors.accent, Color(0xFF1D4ED8), 0.35f)
    val logoEnd = lerp(colors.accent, Color(0xFF60A5FA), 0.18f)
    val headerBg = if (colors.isDark && !colors.isAmoled) Color.Transparent else colors.background

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)) + expandVertically(tween(200), expandFrom = Alignment.Top),
        exit = fadeOut(tween(150)) + shrinkVertically(tween(160), shrinkTowards = Alignment.Top),
        modifier = modifier
    ) {
        Surface(
            color = headerBg,
            tonalElevation = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("app_mode_header")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (applyStatusBarPadding) Modifier.statusBarsPadding() else Modifier)
            ) {
                // Top Brand Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onTitleClick)
                            .padding(vertical = 3.dp, horizontal = 4.dp)
                            .testTag("app_mode_brand_title"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .shadow(
                                    elevation = if (colors.isDark) 14.dp else 6.dp,
                                    shape = RoundedCornerShape(13.dp),
                                    clip = false,
                                    ambientColor = colors.accent.copy(alpha = 0.45f),
                                    spotColor = colors.accent.copy(alpha = 0.55f)
                                )
                                .clip(RoundedCornerShape(13.dp))
                                .background(Brush.linearGradient(listOf(logoStart, logoEnd)))
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(13.dp)
                                )
                                .padding(2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.app_logo),
                                contentDescription = "Glass Finder logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(11.dp))
                            )
                        }

                        Column(
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Text(
                                text = "Glass Finder",
                                style = shellTextStyle(
                                    sizeSp = 19f,
                                    weight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    letterSpacingSp = -0.3f
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = activeSection.headerSubtitle,
                                style = shellTextStyle(
                                    sizeSp = 12f,
                                    weight = FontWeight.Normal,
                                    color = colors.textSecondary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Top-right 3-dot overflow menu button inside a rounded surface tile (48.dp touch target)
                    Box {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                menuExpanded = true
                            },
                            modifier = Modifier.testTag("app_mode_overflow_menu_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (colors.isDark && !colors.isAmoled) {
                                            Brush.verticalGradient(listOf(PremiumCardTop, PremiumCardBottom))
                                        } else {
                                            Brush.verticalGradient(listOf(colors.secondaryCard, colors.secondaryCard))
                                        }
                                    )
                                    .border(1.dp, colors.border, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "More options",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            shape = RoundedCornerShape(16.dp),
                            containerColor = colors.card,
                            tonalElevation = 0.dp,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .widthIn(min = 236.dp)
                                .testTag("app_mode_overflow_dropdown")
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Settings",
                                            style = shellTextStyle(14f, FontWeight.SemiBold, colors.textPrimary)
                                        )
                                        Text(
                                            text = "Theme, accent & updates",
                                            style = shellTextStyle(11.5f, color = colors.textSecondary)
                                        )
                                    }
                                },
                                leadingIcon = {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.secondaryCard,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Settings,
                                                contentDescription = null,
                                                tint = colors.textPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    menuExpanded = false
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenSettings()
                                },
                                modifier = Modifier.testTag("overflow_menu_settings")
                            )

                            NeoDivider(modifier = Modifier.padding(horizontal = 12.dp))

                            DropdownMenuItem(
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "AI Photo Shop Tools",
                                            style = shellTextStyle(14f, FontWeight.SemiBold, colors.textPrimary)
                                        )
                                        Text(
                                            text = "Passport, AI Extend & Print",
                                            style = shellTextStyle(11.5f, color = colors.textSecondary)
                                        )
                                    }
                                },
                                leadingIcon = {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.accent.copy(alpha = 0.16f),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoFixHigh,
                                                contentDescription = null,
                                                tint = colors.accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    menuExpanded = false
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenPhotoTools()
                                },
                                modifier = Modifier.testTag("overflow_menu_photo_tools")
                            )
                        }
                    }
                }

                // Clean Underline Tabs: Icon above Label + thin divider + animated 3.dp blue bar
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                ) {
                    val tabCount = AppSection.entries.size
                    val tabWidth = maxWidth / tabCount
                    val activeIndex = AppSection.entries.indexOf(activeSection).coerceAtLeast(0)
                    val indicatorWidth = (tabWidth * 0.62f).coerceIn(48.dp, 88.dp)
                    val indicatorOffset by animateDpAsState(
                        targetValue = tabWidth * activeIndex + (tabWidth - indicatorWidth) / 2,
                        animationSpec = tween(durationMillis = if (uiConfig.animationsDisabled) 0 else 200),
                        label = "shell_tab_indicator_offset"
                    )

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppSection.entries.forEach { section ->
                                UnderlineModeTab(
                                    section = section,
                                    selected = section == activeSection,
                                    onClick = {
                                        if (section != activeSection) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectSection(section)
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Thin divider + sliding 3.dp rounded blue underline
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colors.divider.copy(alpha = 0.85f))
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .offset(x = indicatorOffset)
                                    .width(indicatorWidth)
                                    .height(3.dp)
                                    .shadow(
                                        elevation = 8.dp,
                                        shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp),
                                        clip = false,
                                        ambientColor = colors.accent.copy(alpha = 0.6f),
                                        spotColor = colors.accent.copy(alpha = 0.6f)
                                    )
                                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(
                                                lerp(colors.accent, Color(0xFF1D4ED8), 0.2f),
                                                colors.accent
                                            )
                                        )
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnderlineModeTab(
    section: AppSection,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !uiConfig.animationsDisabled) 0.97f else 1f,
        animationSpec = tween(durationMillis = if (uiConfig.animationsDisabled) 0 else 200),
        label = "tab_press_scale"
    )
    val inactiveTabFg = if (colors.isDark) Color(0xFFA8B5CC) else colors.textSecondary
    val iconColor by animateColorAsState(
        targetValue = if (selected) colors.accent else inactiveTabFg,
        animationSpec = tween(durationMillis = if (uiConfig.animationsDisabled) 0 else 200),
        label = "tab_icon_color"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) colors.textPrimary else inactiveTabFg,
        animationSpec = tween(durationMillis = if (uiConfig.animationsDisabled) 0 else 200),
        label = "tab_label_color"
    )

    Column(
        modifier = modifier
            .height(58.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = colors.accent.copy(alpha = 0.2f)),
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .testTag(section.testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = section.icon,
            contentDescription = section.label,
            tint = iconColor,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = section.label,
            style = shellTextStyle(
                sizeSp = 12f,
                weight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = labelColor
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
