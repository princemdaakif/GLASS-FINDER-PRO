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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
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
 * Top-level 3-Section Super-App Shell destinations for **Glass Finder by AAKIF**.
 * Adapts cleanly across all 7 existing app themes and 10 accent colors via `NeoTheme.colors`.
 */
@Immutable
enum class AppSection(
    val label: String,
    val icon: ImageVector,
    val testTag: String
) {
    GLASS_FINDER(
        label = "Glass Finder",
        icon = Icons.Default.Search,
        testTag = "mode_tile_glass_finder"
    ),
    SPARE_PARTS(
        label = "Spare Parts",
        icon = Icons.Default.Build,
        testTag = "mode_tile_spare_parts"
    ),
    PHOTO_TOOLS(
        label = "Photo Tools",
        icon = Icons.Default.AutoFixHigh,
        testTag = "mode_tile_photo_tools"
    )
}

private fun shellTextStyle(
    sizeSp: Float,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Color.Unspecified,
    tabular: Boolean = false
) = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = sizeSp.sp,
    fontWeight = weight,
    letterSpacing = 0.sp,
    color = color,
    fontFeatureSettings = if (tabular) "tnum" else null
)

/**
 * Pinned compact header housing the slim `44.dp` brand identity bar + contextual action pill
 * (`Scan` or `AI • {readyCount}`) + `Settings` gear icon + equal-width 3-tile mode switcher row.
 *
 * Collapses smoothly with [AnimatedVisibility] whenever a photo is loaded inside `Photo Tools`
 * or when a full-screen overlay (Settings / Deal Details / Feed View All) is open.
 */
@Composable
fun AppModeHeader(
    activeSection: AppSection,
    visible: Boolean,
    applyStatusBarPadding: Boolean,
    photoReadyModelCount: Int,
    onSelectSection: (AppSection) -> Unit,
    onTitleClick: () -> Unit,
    onScanClick: () -> Unit,
    onOpenModelsFolder: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val haptic = LocalHapticFeedback.current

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
                // Slim 44.dp Top Identity Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Logo + Glass Finder + muted section dot (only when not default)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onTitleClick)
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                            .testTag("app_mode_brand_title"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.app_logo),
                            contentDescription = "Glass Finder logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Text(
                                text = "Glass Finder",
                                style = shellTextStyle(16f, FontWeight.SemiBold, colors.textPrimary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (activeSection != AppSection.GLASS_FINDER) {
                                Text(
                                    text = "• ${activeSection.label}",
                                    style = shellTextStyle(12.5f, FontWeight.Medium, colors.textSecondary),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Right: Contextual Pill (Scan OR AI • {readyCount})
                    if (activeSection == AppSection.PHOTO_TOOLS) {
                        val readyDotColor = if (photoReadyModelCount > 0) Color(0xFF22C55E) else colors.textSecondary
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenModelsFolder()
                            },
                            shape = CircleShape,
                            color = colors.secondaryCard,
                            border = BorderStroke(0.8.dp, colors.border),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("app_mode_ai_models_pill")
                        ) {
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(readyDotColor)
                                )
                                Text(
                                    text = "AI • $photoReadyModelCount",
                                    style = shellTextStyle(12f, FontWeight.SemiBold, colors.textPrimary, tabular = true),
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onScanClick()
                            },
                            shape = CircleShape,
                            color = colors.secondaryCard,
                            border = BorderStroke(0.8.dp, colors.border),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("app_mode_scan_pill")
                        ) {
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QrCodeScanner,
                                    contentDescription = "Scan IMEI or phone model",
                                    tint = colors.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Scan",
                                    style = shellTextStyle(12f, FontWeight.SemiBold, colors.textPrimary),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Circular tonal Settings gear icon (unsized IconButton = 48.dp touch target)
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenSettings()
                        },
                        modifier = Modifier.testTag("app_mode_settings_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.secondaryCard),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                // 3-Tile Equal-Width Mode Switcher Row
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
