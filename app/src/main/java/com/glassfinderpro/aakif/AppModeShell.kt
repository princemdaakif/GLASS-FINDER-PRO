package com.glassfinderpro.aakif

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
    val pillLabel: String,
    val headerSubtitle: String,
    val icon: ImageVector,
    val testTag: String
) {
    GLASS_FINDER(
        label = "Glass Finder",
        pillLabel = "Glass",
        headerSubtitle = "Tempered glass finder",
        icon = Icons.Rounded.Search,
        testTag = "mode_tile_glass_finder"
    ),
    SPARE_PARTS(
        label = "Spare Parts",
        pillLabel = "Spare Parts",
        headerSubtitle = "Spare parts finder",
        icon = Icons.Rounded.Build,
        testTag = "mode_tile_spare_parts"
    ),
    COVERS(
        label = "Covers",
        pillLabel = "Covers",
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
 * Custom scanner-frame + barcode + "IMEI" logo matching the top-right action button
 * across all light and dark mockups.
 */
@Composable
fun ImeiScannerIcon(
    tint: Color,
    modifier: Modifier = Modifier.size(26.dp)
) {
    val textPaint = remember(tint) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tint.toArgb()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val stroke = (w * 0.095f).coerceIn(1.5.dp.toPx(), 2.4.dp.toPx())
        val left = w * 0.12f
        val right = w * 0.88f
        val top = h * 0.10f
        val bottom = h * 0.62f
        val cornerLen = w * 0.20f

        // 4 scanner frame corners
        drawLine(tint, Offset(left, top), Offset(left + cornerLen, top), stroke, StrokeCap.Round)
        drawLine(tint, Offset(left, top), Offset(left, top + cornerLen), stroke, StrokeCap.Round)

        drawLine(tint, Offset(right - cornerLen, top), Offset(right, top), stroke, StrokeCap.Round)
        drawLine(tint, Offset(right, top), Offset(right, top + cornerLen), stroke, StrokeCap.Round)

        drawLine(tint, Offset(left, bottom), Offset(left + cornerLen, bottom), stroke, StrokeCap.Round)
        drawLine(tint, Offset(left, bottom - cornerLen), Offset(left, bottom), stroke, StrokeCap.Round)

        drawLine(tint, Offset(right - cornerLen, bottom), Offset(right, bottom), stroke, StrokeCap.Round)
        drawLine(tint, Offset(right, bottom - cornerLen), Offset(right, bottom), stroke, StrokeCap.Round)

        // Inner vertical barcode bars
        val barTop = h * 0.24f
        val barBottom = h * 0.50f
        val barXs = floatArrayOf(0.32f, 0.44f, 0.56f, 0.68f)
        for (i in barXs.indices) {
            val x = w * barXs[i]
            val barStroke = if (i == 1 || i == 3) stroke * 1.05f else stroke * 0.85f
            drawLine(tint, Offset(x, barTop), Offset(x, barBottom), barStroke, StrokeCap.Round)
        }

        // Crisp "IMEI" label tucked directly under scanner bracket
        textPaint.color = tint.toArgb()
        textPaint.textSize = (h * 0.28f).coerceAtLeast(7.5f)
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawText("IMEI", w * 0.5f, h * 0.94f, textPaint)
        }
    }
}

/**
 * Top shell header featuring:
 * - Rounded-square app logo + `"Glass Finder"` (`19.sp` bold) + active mode subtitle
 * - Scanner-frame IMEI Check button BEFORE the `⋮` overflow menu button (`Settings` + `AI Photo Shop Tools`)
 * - Rounded mode switcher pills (`Glass`, `Spare Parts`, `Covers`), smoothly hidden when IMEI Check is active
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
    isImeiActive: Boolean = false,
    onOpenImeiCheck: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val haptic = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    val logoStart = lerp(colors.accent, Color(0xFF1D4ED8), 0.30f)
    val logoEnd = lerp(colors.accent, Color(0xFF60A5FA), 0.16f)
    val headerBg = if (colors.isDark && !colors.isAmoled) Color.Transparent else colors.background
    val subtitleText = if (isImeiActive) "IMEI check" else activeSection.headerSubtitle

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
                        .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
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
                                    color = Color.White.copy(alpha = 0.22f),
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
                                    sizeSp = 19.5f,
                                    weight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    letterSpacingSp = -0.35f
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitleText,
                                style = shellTextStyle(
                                    sizeSp = 12.5f,
                                    weight = FontWeight.Normal,
                                    color = colors.textSecondary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // IMEI Check scanner-frame icon button BEFORE the 3-dot overflow menu
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenImeiCheck()
                        },
                        modifier = Modifier
                            .semantics { selected = isImeiActive }
                            .testTag("app_mode_imei_button")
                    ) {
                        val imeiTileBg = when {
                            isImeiActive -> colors.accent.copy(alpha = if (colors.isDark) 0.26f else 0.16f)
                            colors.isDark -> Color(0xFF19243B)
                            else -> Color(0xFFE3ECFD)
                        }
                        val imeiTileBorder = if (isImeiActive) {
                            colors.accent.copy(alpha = 0.85f)
                        } else if (colors.isDark) {
                            colors.border
                        } else {
                            Color.Transparent
                        }
                        val imeiTint = if (colors.isDark) Color(0xFF3B82F6) else colors.accent
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(imeiTileBg)
                                .then(
                                    if (imeiTileBorder != Color.Transparent) {
                                        Modifier.border(1.dp, imeiTileBorder, RoundedCornerShape(12.dp))
                                    } else {
                                        Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            ImeiScannerIcon(
                                tint = imeiTint,
                                modifier = Modifier.size(27.dp)
                            )
                        }
                    }

                    // Top-right 3-dot overflow menu button (48.dp touch target)
                    Box {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                menuExpanded = true
                            },
                            modifier = Modifier.testTag("app_mode_overflow_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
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

                // Rounded Mode Pills: Glass | Spare Parts | Covers (hidden when IMEI Check is active)
                AnimatedVisibility(
                    visible = !isImeiActive,
                    enter = fadeIn(tween(180)) + expandVertically(tween(180)),
                    exit = fadeOut(tween(140)) + shrinkVertically(tween(160))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppSection.entries.forEach { section ->
                            RoundedModePillTab(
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
                }
            }
        }
    }
}

@Composable
private fun RoundedModePillTab(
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
        animationSpec = tween(durationMillis = if (uiConfig.animationsDisabled) 0 else 180),
        label = "mode_pill_scale"
    )
    val inactiveBg = if (colors.isDark && !colors.isAmoled) {
        Color(0xFF152036)
    } else if (colors.isDark) {
        colors.card
    } else {
        Color.White
    }
    val bg by animateColorAsState(
        targetValue = if (selected) colors.accent else inactiveBg,
        animationSpec = tween(durationMillis = if (uiConfig.animationsDisabled) 0 else 180),
        label = "mode_pill_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colors.onAccent else colors.textPrimary,
        animationSpec = tween(durationMillis = if (uiConfig.animationsDisabled) 0 else 180),
        label = "mode_pill_fg"
    )
    val pillShape = RoundedCornerShape(13.dp)

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(pillShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = colors.accent.copy(alpha = 0.22f)),
                role = Role.Tab,
                onClick = onClick
            )
            .semantics { this.selected = selected }
            .testTag(section.testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .then(
                    if (selected) {
                        Modifier.shadow(
                            elevation = if (colors.isDark) 10.dp else 4.dp,
                            shape = pillShape,
                            clip = false,
                            ambientColor = colors.accent.copy(alpha = 0.35f),
                            spotColor = colors.accent.copy(alpha = 0.45f)
                        )
                    } else {
                        Modifier
                    }
                )
                .clip(pillShape)
                .background(bg)
                .then(
                    if (!selected && colors.isDark) {
                        Modifier.border(1.dp, colors.border.copy(alpha = 0.65f), pillShape)
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = section.pillLabel,
                style = shellTextStyle(
                    sizeSp = 13.5f,
                    weight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
