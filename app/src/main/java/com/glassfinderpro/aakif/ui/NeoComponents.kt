package com.glassfinderpro.aakif.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Brightness2
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.glassfinderpro.aakif.ui.theme.*

@Composable
fun rememberNeoPressProgress(isPressed: Boolean): State<Float> {
    val uiConfig = NeoTheme.uiConfig
    if (uiConfig.animationsDisabled) {
        return remember(isPressed) { mutableFloatStateOf(if (isPressed) 1f else 0f) }
    }
    val spec = when (uiConfig.motionProfile) {
        MotionProfile.ULTRA_SMOOTH -> spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        )
        MotionProfile.SNAPPY_FAST -> tween<Float>(durationMillis = 90)
        MotionProfile.ZERO_MOTION -> snap()
    }
    return animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = spec,
        label = "PressScale"
    )
}

/**
 * Deep Midnight surface canvas with a soft top-left blue radial glow in dark themes
 * (zero per-frame allocations via drawWithCache).
 */
@Composable
fun NeoGrainBackground(
    modifier: Modifier = Modifier,
    backgroundColor: Color = NeoTheme.colors.background,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = NeoTheme.colors
    val showGlow = colors.isDark && !colors.isAmoled
    val glowColor = if (showGlow) colors.accent.copy(alpha = 0.22f) else Color.Transparent

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .drawWithCache {
                val glowRadius = size.maxDimension * 0.62f
                val glowBrush = if (showGlow && glowRadius > 0f) {
                    Brush.radialGradient(
                        colors = listOf(glowColor, Color.Transparent),
                        center = Offset(size.width * 0.06f, size.height * 0.02f),
                        radius = glowRadius
                    )
                } else null
                onDrawBehind {
                    if (glowBrush != null) {
                        drawRect(brush = glowBrush)
                    }
                }
            }
    ) {
        content()
    }
}

/**
 * Premium main card container: vertical dark gradient (#10182A -> #0C1322),
 * 1.dp hairline border (#1C2740), 26.dp radius, and soft drop shadow.
 */
@Composable
fun PremiumGradientCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = NeoTheme.colors
    val shape = RoundedCornerShape(cornerRadius)
    val cardBrush = if (colors.isDark && !colors.isAmoled) {
        Brush.verticalGradient(listOf(PremiumCardTop, PremiumCardBottom))
    } else {
        Brush.verticalGradient(listOf(colors.card, colors.card))
    }
    val borderColor = if (colors.isDark && !colors.isAmoled) PremiumCardBorder else colors.border
    val shadowModifier = if (colors.isDark && !colors.isAmoled) {
        Modifier.shadow(
            elevation = 22.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = 0.45f),
            spotColor = Color.Black.copy(alpha = 0.35f)
        )
    } else {
        Modifier.shadow(
            elevation = 4.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = 0.06f),
            spotColor = Color.Black.copy(alpha = 0.08f)
        )
    }

    Box(
        modifier = modifier
            .then(shadowModifier)
            .clip(shape)
            .background(cardBrush)
            .border(1.dp, borderColor, shape)
            .padding(contentPadding)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

/**
 * Full-width primary action button with horizontal blue gradient (#2563EB -> #3B82F6),
 * 56.dp height, 16.dp radius, soft blue glow shadow, and smooth 200ms scale(0.97f) press motion.
 */
@Composable
fun PremiumPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    height: Dp = 56.dp,
    cornerRadius: Dp = 16.dp
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed && !uiConfig.animationsDisabled) 0.97f else 1f,
        animationSpec = tween(durationMillis = if (uiConfig.animationsDisabled) 0 else 200),
        label = "premium_btn_scale"
    )

    val startColor = lerp(colors.accent, Color(0xFF1D4ED8), 0.35f)
    val endColor = lerp(colors.accent, Color(0xFF60A5FA), 0.10f)
    val gradient = if (enabled) {
        Brush.horizontalGradient(listOf(startColor, endColor))
    } else {
        Brush.horizontalGradient(listOf(startColor.copy(alpha = 0.42f), endColor.copy(alpha = 0.42f)))
    }
    val glowModifier = if (enabled) {
        Modifier.shadow(
            elevation = if (colors.isDark) 16.dp else 8.dp,
            shape = shape,
            clip = false,
            ambientColor = colors.accent.copy(alpha = 0.42f),
            spotColor = colors.accent.copy(alpha = 0.48f)
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(glowModifier)
            .clip(shape)
            .background(gradient)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White),
                onClick = {
                    performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                    onClick()
                }
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = if (enabled) 1f else 0.72f),
                    modifier = Modifier.size(19.dp)
                )
            }
            Text(
                text = text,
                style = NeoTextStyles.Button.copy(
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = Color.White.copy(alpha = if (enabled) 1f else 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Legacy modifier kept as zero-overdraw no-op so existing screens stay fast & clean Material 3.
 */
@Suppress("UNUSED_PARAMETER")
fun Modifier.neoHardShadow(
    cornerRadius: Dp,
    shadowColor: Color,
    offsetX: Dp = 0.dp,
    offsetY: Dp = 0.dp,
    visible: Boolean = false
): Modifier = this

/**
 * Modern Material 3 Card supporting Elevated Soft, Clean Outlined (1dp), and Tonal Flat presets.
 */
@Composable
fun NeoPressableCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = NeoTheme.uiConfig.cornerRadiusDp.coerceIn(8, 24).dp,
    backgroundColor: Color = NeoTheme.colors.card,
    borderColor: Color = NeoTheme.colors.border,
    shadowColor: Color = NeoTheme.colors.shadow,
    borderWidth: Dp = NeoTheme.uiConfig.borderWidth,
    shadowOffsetX: Dp = 0.dp,
    shadowOffsetY: Dp = 0.dp,
    contentPadding: PaddingValues = PaddingValues(NeoDimens.CardInnerPadding),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressed = onClick != null && isPressed
    val pressProgress by rememberNeoPressProgress(pressed)

    val effectiveBorderWidth = when (uiConfig.neoStylePreset) {
        NeoStylePreset.CLEAN_FLAT -> 0.dp
        NeoStylePreset.BOLD_BRUTAL -> if (borderWidth > 1.dp) 0.5.dp else borderWidth
        NeoStylePreset.SLEEK_MODERN -> borderWidth.coerceAtMost(1.2.dp)
    }
    val effectiveElevation = if (uiConfig.neoStylePreset == NeoStylePreset.BOLD_BRUTAL && !NeoTheme.colors.isAmoled) {
        2.dp
    } else {
        0.dp
    }
    val stroke = if (effectiveBorderWidth > 0.dp) BorderStroke(effectiveBorderWidth, borderColor) else null

    val cardModifier = modifier
        .graphicsLayer {
            if (pressProgress > 0f) {
                val s = 1f - (0.012f * pressProgress)
                scaleX = s
                scaleY = s
            }
        }

    if (onClick != null) {
        Surface(
            onClick = {
                performConfiguredHaptic(view, uiConfig.hapticStrength)
                onClick()
            },
            modifier = cardModifier,
            shape = shape,
            color = backgroundColor,
            contentColor = NeoTheme.colors.textPrimary,
            border = stroke,
            shadowElevation = effectiveElevation,
            interactionSource = interactionSource
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content
            )
        }
    } else {
        Surface(
            modifier = cardModifier,
            shape = shape,
            color = backgroundColor,
            contentColor = NeoTheme.colors.textPrimary,
            border = stroke,
            shadowElevation = effectiveElevation
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content
            )
        }
    }
}

@Composable
fun NeoCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = NeoTheme.uiConfig.cornerRadiusDp.coerceIn(8, 24).dp,
    backgroundColor: Color = NeoTheme.colors.card,
    borderColor: Color = NeoTheme.colors.border,
    shadowColor: Color = NeoTheme.colors.shadow,
    borderWidth: Dp = NeoTheme.uiConfig.borderWidth,
    shadowOffsetX: Dp = 0.dp,
    shadowOffsetY: Dp = 0.dp,
    contentPadding: PaddingValues = PaddingValues(NeoDimens.CardInnerPadding),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    NeoPressableCard(
        modifier = modifier,
        cornerRadius = cornerRadius,
        backgroundColor = backgroundColor,
        borderColor = borderColor,
        shadowColor = shadowColor,
        borderWidth = borderWidth,
        shadowOffsetX = shadowOffsetX,
        shadowOffsetY = shadowOffsetY,
        contentPadding = contentPadding,
        onClick = onClick,
        content = content
    )
}

/**
 * Clean 0-degree Material 3 tonal status/badge pill.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun NeoStickerLabel(
    text: String,
    modifier: Modifier = Modifier,
    rotationDegrees: Float = 0f,
    backgroundColor: Color = NeoTheme.colors.accentContainer,
    textColor: Color = NeoTheme.colors.onAccentContainer,
    borderColor: Color = NeoTheme.colors.border,
    shadowColor: Color = Color.Transparent,
    icon: ImageVector? = null
) {
    val shape = RoundedCornerShape(NeoDimens.StickerRadius)
    Surface(
        modifier = modifier,
        shape = shape,
        color = backgroundColor,
        contentColor = textColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = text,
                style = NeoTextStyles.StickerLabel,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Material 3 rounded action button with native ripple, subtle press feedback, and >=48dp touch height.
 */
@Composable
fun NeoActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    showChevron: Boolean = false,
    backgroundColor: Color = NeoTheme.colors.accent,
    textColor: Color = NeoTheme.colors.onAccent,
    cornerRadius: Dp = NeoDimens.ButtonRadius,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressProgress by rememberNeoPressProgress(enabled && isPressed)

    val fill = if (enabled) backgroundColor else colors.switchOffTrack.copy(alpha = 0.6f)
    val fg = if (enabled) textColor else colors.textSecondary
    val needsOutline = backgroundColor == colors.card || backgroundColor == colors.secondaryCard
    val stroke = if (needsOutline) BorderStroke(1.dp, colors.border) else null

    Surface(
        onClick = {
            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
            onClick()
        },
        enabled = enabled,
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                if (pressProgress > 0f) {
                    val s = 1f - (0.015f * pressProgress)
                    scaleX = s
                    scaleY = s
                }
            },
        shape = shape,
        color = fill,
        contentColor = fg,
        border = stroke,
        interactionSource = interactionSource
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = NeoTextStyles.Button,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showChevron) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun NeoPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    showChevron: Boolean = false,
    backgroundColor: Color = NeoTheme.colors.accent,
    textColor: Color = NeoTheme.colors.onAccent,
    cornerRadius: Dp = NeoDimens.ButtonRadius,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
) {
    NeoActionButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
        showChevron = showChevron,
        backgroundColor = backgroundColor,
        textColor = textColor,
        cornerRadius = cornerRadius,
        contentPadding = contentPadding
    )
}

@Composable
fun NeoSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    showChevron: Boolean = false,
    backgroundColor: Color = NeoTheme.colors.secondaryCard,
    textColor: Color = NeoTheme.colors.textPrimary,
    cornerRadius: Dp = NeoDimens.ButtonRadius,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
) {
    NeoActionButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
        showChevron = showChevron,
        backgroundColor = backgroundColor,
        textColor = textColor,
        cornerRadius = cornerRadius,
        contentPadding = contentPadding
    )
}

/**
 * Clean Material 3 Icon Button with >=48dp minimum interactive touch target and hairline outline when needed.
 */
@Composable
fun NeoIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp,
    backgroundColor: Color = NeoTheme.colors.secondaryCard,
    iconTint: Color = NeoTheme.colors.textPrimary,
    cornerRadius: Dp = NeoDimens.IconBoxRadius
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val shape = RoundedCornerShape(cornerRadius)
    val needsBorder = backgroundColor == colors.card || backgroundColor == colors.secondaryCard

    Surface(
        onClick = {
            performConfiguredHaptic(view, uiConfig.hapticStrength)
            onClick()
        },
        enabled = enabled,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size),
        shape = shape,
        color = if (enabled) backgroundColor else colors.switchOffTrack.copy(alpha = 0.5f),
        contentColor = if (enabled) iconTint else colors.textSecondary,
        border = if (needsBorder) BorderStroke(1.dp, colors.border.copy(alpha = 0.85f)) else null
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) iconTint else colors.textSecondary,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Rounded tonal icon badge used as leading icon in cards & list rows.
 */
@Composable
fun NeoLeadingIconSquare(
    icon: ImageVector,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    tintColor: Color = NeoTheme.colors.accentContainer,
    iconColor: Color = NeoTheme.colors.onAccentContainer
) {
    val shape = RoundedCornerShape(NeoDimens.LeadingIconRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(tintColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconColor,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Material 3 Filter / Segmented Chip.
 */
@Composable
fun NeoChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    cornerRadius: Dp = NeoDimens.ChipRadius,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val shape = RoundedCornerShape(cornerRadius)

    val bg by animateColorAsState(
        targetValue = if (selected) colors.accent else colors.card,
        animationSpec = if (uiConfig.animationsDisabled) snap() else tween(140),
        label = "ChipBg"
    )
    val fg = if (selected) colors.onAccent else colors.textPrimary
    val stroke = if (selected) null else BorderStroke(1.dp, colors.border)

    Surface(
        onClick = {
            performConfiguredHaptic(view, uiConfig.hapticStrength)
            onClick()
        },
        modifier = modifier.defaultMinSize(minHeight = 38.dp),
        shape = shape,
        color = bg,
        contentColor = fg,
        border = stroke
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = NeoTextStyles.MonoSmall.copy(
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    letterSpacing = 0.2.sp
                ),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (trailingContent != null) {
                Spacer(modifier = Modifier.width(6.dp))
                trailingContent()
            }
        }
    }
}

/**
 * Sleek Material 3 Switch with smooth thumb animation and 48dp accessible hit area.
 */
@Composable
fun NeoSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val trackWidth = 52.dp
    val trackHeight = 30.dp
    val knobSize = if (checked) 22.dp else 18.dp

    val thumbOffset by animateDpAsState(
        targetValue = if (checked) trackWidth - 22.dp - 4.dp else 6.dp,
        animationSpec = if (uiConfig.animationsDisabled) snap() else tween(durationMillis = 150),
        label = "SwitchThumb"
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.accent else colors.switchOffTrack,
        animationSpec = if (uiConfig.animationsDisabled) snap() else tween(durationMillis = 150),
        label = "SwitchTrack"
    )

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 52.dp, minHeight = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onClick = {
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    onCheckedChange(!checked)
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = trackWidth, height = trackHeight)
                .clip(CircleShape)
                .background(trackColor)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                    .size(knobSize)
                    .clip(CircleShape)
                    .background(if (checked) colors.onAccent else colors.switchKnob)
            )
        }
    }
}

@Composable
fun NeoProgressSegments(
    totalSegments: Int,
    filledSegments: Int,
    modifier: Modifier = Modifier,
    segmentHeight: Dp = 8.dp,
    spacing: Dp = 6.dp
) {
    val colors = NeoTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until totalSegments) {
            val isFilled = i < filledSegments
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(segmentHeight)
                    .clip(CircleShape)
                    .background(if (isFilled) colors.accent else colors.surfaceContainerHigh)
            )
        }
    }
}

@Composable
fun NeoSkeletonShimmerCard(
    shimmerProgress: Float,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val baseColor = colors.secondaryCard
    val highlightColor = colors.surfaceContainerHigh

    val shimmerModifier = if (uiConfig.animationsDisabled) {
        Modifier.background(baseColor)
    } else {
        Modifier.drawWithCache {
            val width = size.width.coerceAtLeast(1f)
            val brush = Brush.linearGradient(
                colors = listOf(baseColor, highlightColor, baseColor),
                start = Offset(0f, 0f),
                end = Offset(width * 0.65f, size.height)
            )
            onDrawBehind {
                drawRect(color = baseColor)
                val shiftX = (shimmerProgress * 2f - 0.5f) * width
                translate(left = shiftX) {
                    drawRect(brush = brush)
                }
            }
        }
    }

    NeoCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = uiConfig.cornerRadiusDp.coerceIn(8, 24).dp,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .then(shimmerModifier)
            )
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(16.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .then(shimmerModifier)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.45f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .then(shimmerModifier)
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        NeoDivider()
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .width(76.dp)
                        .height(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .then(shimmerModifier)
                )
            }
        }
    }
}

@Composable
fun rememberNeoShimmerProgress(): Float {
    val uiConfig = NeoTheme.uiConfig
    if (uiConfig.animationsDisabled) return 0f
    val transition: InfiniteTransition = rememberInfiniteTransition(label = "Shimmer")
    val anim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ShimmerOffset"
    )
    return anim
}

@Composable
fun NeoDivider(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(NeoDimens.ThinDividerWidth)
            .background(NeoTheme.colors.divider)
    )
}

@Composable
fun NeoTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 6,
    isError: Boolean = false,
    supportingText: String? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val colors = NeoTheme.colors
    val shape = RoundedCornerShape(NeoDimens.ButtonRadius)
    val borderColor = if (isError) colors.error else colors.border

    Column(modifier = modifier.fillMaxWidth()) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = NeoTextStyles.MonoSmall,
                color = if (isError) colors.error else colors.textSecondary,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.secondaryCard)
                .border(1.dp, borderColor, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            style = NeoTextStyles.Body,
                            color = colors.textSecondary.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = singleLine,
                        maxLines = maxLines,
                        textStyle = NeoTextStyles.Body.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(colors.accent),
                        visualTransformation = visualTransformation,
                        keyboardOptions = keyboardOptions,
                        keyboardActions = keyboardActions,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (trailingContent != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    trailingContent()
                }
            }
        }

        if (!supportingText.isNullOrBlank()) {
            Text(
                text = supportingText,
                style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp),
                color = if (isError) colors.error else colors.textSecondary,
                modifier = Modifier.padding(top = 4.dp, start = 2.dp)
            )
        }
    }
}

val LocalStatusBarConsumedByBanner = compositionLocalOf { false }

@Composable
fun NeoTopHeader(
    title: String,
    subtitle: String? = null,
    onBackClick: (() -> Unit)? = null,
    backButtonTestTag: String = "back_button",
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val statusBarConsumed = LocalStatusBarConsumedByBanner.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (!statusBarConsumed) Modifier.statusBarsPadding() else Modifier)
                .padding(horizontal = NeoDimens.ScreenPadding, vertical = 10.dp)
        ) {
            if (onBackClick != null) {
                NeoIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBackClick,
                    size = 40.dp,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .testTag(backButtonTestTag)
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 56.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    style = NeoTextStyles.ScreenTitle.copy(fontSize = 19.sp),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 10.5.sp),
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (trailingContent != null) {
                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    content = trailingContent
                )
            }
        }
        NeoDivider()
    }
}

private data class ThemePaletteTile(
    val mode: AppThemeMode,
    val previewBg: Color,
    val previewCard: Color,
    val previewText: Color,
    val icon: ImageVector
)

/**
 * 7-Palette Professional Material 3 Theme Switcher with live miniature UI swatches.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NeoThemeSwitcher(
    currentThemeMode: String,
    onThemeSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeMode = AppThemeMode.fromKey(currentThemeMode)
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current

    val options = remember {
        listOf(
            ThemePaletteTile(AppThemeMode.SYSTEM, PureLightBackground, ProDarkCard, PureLightTextPrimary, Icons.Default.DesktopWindows),
            ThemePaletteTile(AppThemeMode.PURE_LIGHT, PureLightBackground, PureLightCard, PureLightTextPrimary, Icons.Default.LightMode),
            ThemePaletteTile(AppThemeMode.WARM_PAPER, WarmPaperBackground, WarmPaperCard, WarmPaperTextPrimary, Icons.Default.WbSunny),
            ThemePaletteTile(AppThemeMode.PRO_DARK, ProDarkBackground, ProDarkCard, ProDarkTextPrimary, Icons.Default.DarkMode),
            ThemePaletteTile(AppThemeMode.AMOLED, AmoledBackground, AmoledCard, AmoledTextPrimary, Icons.Default.Brightness2),
            ThemePaletteTile(AppThemeMode.MIDNIGHT_NAVY, MidnightNavyBackground, MidnightNavyCard, MidnightNavyTextPrimary, Icons.Default.NightsStay),
            ThemePaletteTile(AppThemeMode.FOREST_SLATE, ForestSlateBackground, ForestSlateCard, ForestSlateTextPrimary, Icons.Default.Forest)
        )
    }

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        maxItemsInEachRow = 2
    ) {
        options.forEach { opt ->
            val selected = activeMode == opt.mode
            val shape = RoundedCornerShape(14.dp)
            val borderStroke = if (selected) {
                BorderStroke(2.dp, colors.accent)
            } else {
                BorderStroke(1.dp, colors.border)
            }

            Surface(
                onClick = {
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    onThemeSelected(opt.mode.key)
                },
                modifier = Modifier
                    .weight(1f)
                    .widthIn(min = 136.dp)
                    .testTag("theme_tile_${opt.mode.key}"),
                shape = shape,
                color = if (selected) colors.accentContainer else colors.secondaryCard,
                border = borderStroke
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Miniature 2-tone UI preview swatch
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .height(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(opt.previewBg)
                                .border(1.dp, colors.border.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                .padding(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(opt.previewCard)
                                    .padding(horizontal = 4.dp, vertical = 3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(colors.accent)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .height(3.dp)
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(opt.previewText.copy(alpha = 0.35f))
                                    )
                                }
                            }
                        }

                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "${opt.mode.label} selected",
                                    tint = colors.onAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = opt.icon,
                                contentDescription = opt.mode.label,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Column {
                        Text(
                            text = opt.mode.label,
                            style = NeoTextStyles.RowTitle.copy(fontSize = 13.sp),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = opt.mode.subtitle,
                            style = NeoTextStyles.Subtitle.copy(fontSize = 11.sp),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * 5x2 grid of 10 curated Material 3 executive accent swatches.
 */
@Composable
fun NeoAccentColorGrid(
    currentAccentKey: String,
    onAccentSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val activeAccent = NeoAccent.fromKey(currentAccentKey)
    val rows = remember { NeoAccent.entries.chunked(5) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                rowItems.forEach { accent ->
                    val isSelected = accent == activeAccent
                    val checkTint = remember(accent.color) { contrastOnAccent(accent.color) }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                                    onAccentSelected(accent.key)
                                }
                            )
                            .testTag("accent_circle_${accent.key}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(2.dp, accent.color, CircleShape)
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(accent.color),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "${accent.displayName} selected",
                                        tint = checkTint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = accent.displayName,
                            style = NeoTextStyles.Subtitle.copy(
                                fontSize = 10.5.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (isSelected) colors.textPrimary else colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NeoDialogContainer(
    onDismissRequest: () -> Unit,
    title: String,
    badgeText: String? = null,
    icon: ImageVector? = null,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = NeoTheme.colors
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = dismissOnClickOutside,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(horizontal = NeoDimens.ScreenPadding)
        ) {
            NeoCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                backgroundColor = colors.card,
                contentPadding = PaddingValues(20.dp)
            ) {
                if (!badgeText.isNullOrBlank()) {
                    NeoStickerLabel(
                        text = badgeText,
                        backgroundColor = colors.accentContainer,
                        textColor = colors.onAccentContainer,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (icon != null) {
                        NeoLeadingIconSquare(
                            icon = icon,
                            size = 40.dp,
                            iconSize = 20.dp
                        )
                    }
                    Text(
                        text = title,
                        style = NeoTextStyles.CardTitle.copy(fontSize = 18.sp),
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                NeoDivider()
                Spacer(modifier = Modifier.height(14.dp))

                content()
            }
        }
    }
}
