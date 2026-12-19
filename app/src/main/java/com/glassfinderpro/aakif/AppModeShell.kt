package com.glassfinderpro.aakif

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassfinderpro.aakif.ui.NeoDivider
import com.glassfinderpro.aakif.ui.theme.NeoTheme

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
        headerSubtitle = "",
        icon = Icons.Default.Search,
        testTag = "mode_tile_glass_finder"
    ),
    SPARE_PARTS(
        label = "Spare Parts",
        headerSubtitle = "SPARE PARTS",
        icon = Icons.Default.Build,
        testTag = "mode_tile_spare_parts"
    ),
    COVERS(
        label = "Covers",
        headerSubtitle = "BACK & FLIP COVER",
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
    fontFamily = FontFamily.SansSerif,
    fontSize = sizeSp.sp,
    fontWeight = weight,
    letterSpacing = letterSpacingSp.sp,
    color = color,
    fontFeatureSettings = if (tabular) "tnum" else null
)

/**
 * Pinned compact header housing the quiet brand identity bar (`Glass Finder` + active section
 * micro-subtitle) + circular `⋮` (3-dot) menu (`Settings` + `AI Photo Shop Tools`) + equal-width
 * 3-tile mode switcher row (`Glass Finder`, `Spare Parts`, `Covers`).
 *
 * Collapses smoothly with [AnimatedVisibility] whenever a full-screen overlay
 * (`AI Photo Shop Tools` / `Settings` / `Deal Details` / `Feed View All`) is active.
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
    val haptic = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(160)) + expandVertically(tween(180), expandFrom = Alignment.Top),
        exit = fadeOut(tween(130)) + shrinkVertically(tween(150), shrinkTowards = Alignment.Top),
        modifier = modifier
    ) {
        Surface(
            color = colors.background,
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
                // Clean, quiet top identity bar (NO PRO badge, NO Scan pill)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(start = 12.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onTitleClick)
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                            .testTag("app_mode_brand_title"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.app_logo),
                            contentDescription = "Glass Finder logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Text(
                                text = "Glass Finder",
                                style = shellTextStyle(16f, FontWeight.SemiBold, colors.textPrimary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (activeSection.headerSubtitle.isNotEmpty()) {
                                Text(
                                    text = activeSection.headerSubtitle,
                                    style = shellTextStyle(
                                        sizeSp = 9.5f,
                                        weight = FontWeight.SemiBold,
                                        color = colors.accent,
                                        letterSpacingSp = 0.7f
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Top-right circular tonal ⋮ (3-dot) menu button (48.dp touch target)
                    Box {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                menuExpanded = true
                            },
                            modifier = Modifier.testTag("app_mode_overflow_menu_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colors.secondaryCard,
                                border = BorderStroke(1.dp, colors.border.copy(alpha = 0.85f)),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "More options",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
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

                // 3-Tile Equal-Width Mode Switcher Row: Glass Finder | Spare Parts | Covers
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppSection.entries.forEach { section ->
                        ModeSwitcherTile(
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

                NeoDivider()
            }
        }
    }
}

@Composable
private fun ModeSwitcherTile(
    section: AppSection,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val tileShape = RoundedCornerShape(14.dp)

    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.accent.copy(alpha = 0.16f) else colors.secondaryCard,
        animationSpec = tween(durationMillis = 160),
        label = "mode_tile_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.accent else colors.border.copy(alpha = 0.55f),
        animationSpec = tween(durationMillis = 160),
        label = "mode_tile_border"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.accent else colors.textSecondary,
        animationSpec = tween(durationMillis = 160),
        label = "mode_tile_fg"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (selected) 1.5.dp else 1.dp,
        animationSpec = tween(durationMillis = 160),
        label = "mode_tile_border_width"
    )
    val indicatorWidth by animateDpAsState(
        targetValue = if (selected) 24.dp else 0.dp,
        animationSpec = tween(durationMillis = 160),
        label = "mode_tile_indicator_width"
    )

    Surface(
        onClick = onClick,
        shape = tileShape,
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
        modifier = modifier
            .height(60.dp)
            .testTag(section.testTag)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = section.icon,
                    contentDescription = section.label,
                    tint = contentColor,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = section.label,
                    style = shellTextStyle(
                        sizeSp = 11.5f,
                        weight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) colors.accent else colors.textSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (indicatorWidth > 0.dp) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 3.dp)
                        .width(indicatorWidth)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(colors.accent)
                )
            }
        }
    }
}
