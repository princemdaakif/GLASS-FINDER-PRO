package com.glassfinderpro.aakif.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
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

private object GrainTileCache {
    @Volatile
    private var darkBrush: androidx.compose.ui.graphics.Brush? = null
    @Volatile
    private var lightBrush: androidx.compose.ui.graphics.Brush? = null

    fun getBrush(isDark: Boolean): androidx.compose.ui.graphics.Brush {
        val existing = if (isDark) darkBrush else lightBrush
        if (existing != null) return existing
        synchronized(this) {
            val recheck = if (isDark) darkBrush else lightBrush
            if (recheck != null) return recheck
            val brush: androidx.compose.ui.graphics.Brush = try {
                val tile = generateGrainTileBitmap(isDark = isDark)
                ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
            } catch (_: Throwable) {
                SolidColor(Color.Transparent)
            }
            if (isDark) darkBrush = brush else lightBrush = brush
            return brush
        }
    }
}

/**
 * Generates a deterministic paper/grain noise tile in code (no external image).
 */
private fun generateGrainTileBitmap(isDark: Boolean, sizePx: Int = 128): ImageBitmap {
    val safeSize = sizePx.coerceAtLeast(1)
    val bmp = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(safeSize * safeSize)
    var seed = if (isDark) 0x5EED1234L else 0x5EED4321L
    val darkDot = if (isDark) Color(0xFF000000).copy(alpha = 0.16f).toArgb() else Color(0xFF1A1A1A).copy(alpha = 0.065f).toArgb()
    val lightDot = if (isDark) Color(0xFFF2EBDD).copy(alpha = 0.045f).toArgb() else Color(0xFFFFFFFF).copy(alpha = 0.11f).toArgb()
    val warmFiber = if (isDark) Color(0xFFC9BFA5).copy(alpha = 0.03f).toArgb() else Color(0xFF5C5648).copy(alpha = 0.045f).toArgb()

    for (i in pixels.indices) {
        seed = (seed * 1103515245L + 12345L) and 0x7FFFFFFFL
        val roll = (seed ushr 16) and 0xFFL
        pixels[i] = when {
            roll < 18L -> darkDot
            roll < 30L -> lightDot
            roll < 36L -> warmFiber
            else -> 0x00000000
        }
    }
    bmp.setPixels(pixels, 0, safeSize, 0, 0, safeSize, safeSize)
    return bmp.asImageBitmap()
}

/**
 * Full-screen Neo-Brutalist paper background with cached ShaderBrush noise/grain overlay (single drawRect).
 */
@Composable
fun NeoGrainBackground(
    modifier: Modifier = Modifier,
    backgroundColor: Color = NeoTheme.colors.background,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = NeoTheme.colors.isDark
    val grainBrush = remember(isDark) { GrainTileCache.getBrush(isDark = isDark) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            drawRect(brush = grainBrush)
        }
        content()
    }
}

/**
 * Draws a crisp, zero-blur hard offset shadow behind a rounded rectangle.
 */
fun Modifier.neoHardShadow(
    cornerRadius: Dp,
    shadowColor: Color,
    offsetX: Dp = NeoDimens.ShadowOffsetX,
    offsetY: Dp = NeoDimens.ShadowOffsetY,
    visible: Boolean = true
): Modifier = this.drawBehind {
    if (!visible || size.width <= 0f || size.height <= 0f) return@drawBehind
    val cr = cornerRadius.toPx()
    drawRoundRect(
        color = shadowColor,
        topLeft = Offset(offsetX.toPx(), offsetY.toPx()),
        size = Size(size.width, size.height),
        cornerRadius = CornerRadius(cr, cr)
    )
}

/**
 * Reusable Neo-Brutalist Card with thick 2.5dp border, flat solid color, and hard offset shadow (3, 4).
 */
@Composable
fun NeoCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = NeoDimens.CardRadius,
    backgroundColor: Color = NeoTheme.colors.card,
    borderColor: Color = NeoTheme.colors.border,
    shadowColor: Color = NeoTheme.colors.shadow,
    borderWidth: Dp = NeoDimens.BorderWidth,
    shadowOffsetX: Dp = NeoDimens.ShadowOffsetX,
    shadowOffsetY: Dp = NeoDimens.ShadowOffsetY,
    contentPadding: PaddingValues = PaddingValues(NeoDimens.CardInnerPadding),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressed = onClick != null && isPressed

    Box(
        modifier = modifier
            .padding(end = shadowOffsetX, bottom = shadowOffsetY)
            .neoHardShadow(
                cornerRadius = cornerRadius,
                shadowColor = shadowColor,
                offsetX = shadowOffsetX,
                offsetY = shadowOffsetY,
                visible = !pressed
            )
            .graphicsLayer {
                if (pressed) {
                    translationX = shadowOffsetX.toPx()
                    translationY = shadowOffsetY.toPx()
                }
            }
            .clip(shape)
            .background(backgroundColor)
            .border(borderWidth, borderColor, shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

/**
 * Small rotated sticker pill for section labels (-2°) and badges (+2°).
 */
@Composable
fun NeoStickerLabel(
    text: String,
    modifier: Modifier = Modifier,
    rotationDegrees: Float = -2f,
    backgroundColor: Color = NeoTheme.colors.card,
    textColor: Color = NeoTheme.colors.textPrimary,
    borderColor: Color = NeoTheme.colors.border,
    shadowColor: Color = NeoTheme.colors.shadow,
    icon: ImageVector? = null
) {
    val shape = RoundedCornerShape(NeoDimens.StickerRadius)
    val offsetX = 2.5.dp
    val offsetY = 3.dp

    Box(
        modifier = modifier
            .graphicsLayer { rotationZ = rotationDegrees }
            .padding(end = offsetX, bottom = offsetY)
            .neoHardShadow(
                cornerRadius = NeoDimens.StickerRadius,
                shadowColor = shadowColor,
                offsetX = offsetX,
                offsetY = offsetY
            )
            .clip(shape)
            .background(backgroundColor)
            .border(NeoDimens.BorderWidth, borderColor, shape)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                text = text.uppercase(),
                style = NeoTextStyles.StickerLabel,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Primary Neo-Brutalist Button: accent fill, 2.5dp border, hard shadow (3, 4),
 * bold uppercase dark text, optional leading icon and trailing chevron,
 * translates (3, 4) and hides shadow when pressed.
 */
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
    val colors = NeoTheme.colors
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressed = enabled && isPressed
    val fill = if (enabled) backgroundColor else colors.switchOffTrack
    val fg = if (enabled) textColor else colors.textSecondary

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .padding(end = NeoDimens.ShadowOffsetX, bottom = NeoDimens.ShadowOffsetY)
            .neoHardShadow(
                cornerRadius = cornerRadius,
                shadowColor = colors.shadow,
                visible = !pressed && enabled
            )
            .graphicsLayer {
                if (pressed) {
                    translationX = NeoDimens.ShadowOffsetX.toPx()
                    translationY = NeoDimens.ShadowOffsetY.toPx()
                }
            }
            .clip(shape)
            .background(fill)
            .border(NeoDimens.BorderWidth, colors.border, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Row(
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
                text = text.uppercase(),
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

/**
 * Secondary Neo-Brutalist Button: card fill (or tinted fill), 2.5dp border, hard shadow (3, 4), press translation.
 */
@Composable
fun NeoSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    showChevron: Boolean = false,
    backgroundColor: Color = NeoTheme.colors.card,
    textColor: Color = NeoTheme.colors.textPrimary,
    cornerRadius: Dp = NeoDimens.ButtonRadius,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
) {
    NeoPrimaryButton(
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
 * Square rounded Neo-Brutalist Icon Button (back, settings, camera, refresh, etc.)
 * with 2.5dp border, hard (3, 4) shadow, and press translation.
 */
@Composable
fun NeoIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    backgroundColor: Color = NeoTheme.colors.card,
    iconTint: Color = NeoTheme.colors.textPrimary,
    cornerRadius: Dp = NeoDimens.IconBoxRadius
) {
    val colors = NeoTheme.colors
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressed = enabled && isPressed

    Box(
        modifier = modifier
            .padding(end = NeoDimens.ShadowOffsetX, bottom = NeoDimens.ShadowOffsetY)
            .size(size)
            .neoHardShadow(
                cornerRadius = cornerRadius,
                shadowColor = colors.shadow,
                visible = !pressed && enabled
            )
            .graphicsLayer {
                if (pressed) {
                    translationX = NeoDimens.ShadowOffsetX.toPx()
                    translationY = NeoDimens.ShadowOffsetY.toPx()
                }
            }
            .clip(shape)
            .background(if (enabled) backgroundColor else colors.switchOffTrack)
            .border(NeoDimens.BorderWidth, colors.border, shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) iconTint else colors.textSecondary,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Small tinted square container with thick border used as leading icon in cards & list rows.
 */
@Composable
fun NeoLeadingIconSquare(
    icon: ImageVector,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    tintColor: Color = NeoTheme.colors.accent,
    iconColor: Color = NeoTheme.colors.onAccent
) {
    val colors = NeoTheme.colors
    val shape = RoundedCornerShape(NeoDimens.LeadingIconRadius)

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(tintColor)
            .border(2.dp, colors.border, shape),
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
 * Selectable Neo-Brutalist Chip / Segmented Selector.
 * Unselected = card fill + border + hard shadow.
 * Selected = inverted fill (Light: #1A1A1A/#FFFFFF, Dark: #DDD5BF/#1A1613) + border.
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
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val showShadow = !selected && !isPressed

    val bg = if (selected) colors.selectedChipBg else colors.card
    val fg = if (selected) colors.selectedChipText else colors.textPrimary

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .padding(end = NeoDimens.ShadowOffsetX, bottom = NeoDimens.ShadowOffsetY)
            .neoHardShadow(
                cornerRadius = cornerRadius,
                shadowColor = colors.shadow,
                visible = showShadow
            )
            .graphicsLayer {
                if (isPressed) {
                    translationX = NeoDimens.ShadowOffsetX.toPx()
                    translationY = NeoDimens.ShadowOffsetY.toPx()
                }
            }
            .clip(shape)
            .background(bg)
            .border(NeoDimens.BorderWidth, colors.border, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = NeoTextStyles.MonoSmall.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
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
 * Pill-shaped Neo-Brutalist Switch with thick 2.5dp border, solid bordered knob,
 * accent track when ON, and muted gray track when OFF.
 */
@Composable
fun NeoSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val trackWidth = 56.dp
    val trackHeight = 32.dp
    val knobSize = 22.dp
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) trackWidth - knobSize - 5.dp else 5.dp,
        animationSpec = tween(durationMillis = 150),
        label = "NeoSwitchThumb"
    )
    val trackColor = if (checked) colors.accent else colors.switchOffTrack

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 56.dp, minHeight = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = trackWidth, height = trackHeight)
                .clip(CircleShape)
                .background(trackColor)
                .border(NeoDimens.BorderWidth, colors.border, CircleShape)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = thumbOffset)
                    .size(knobSize)
                    .clip(CircleShape)
                    .background(if (checked) Color.White else colors.switchKnob)
                    .border(2.dp, colors.border, CircleShape)
            )
        }
    }
}

/**
 * Segmented Pill Progress Bar where filled segments use the user's accent color.
 */
@Composable
fun NeoProgressSegments(
    totalSegments: Int,
    filledSegments: Int,
    modifier: Modifier = Modifier,
    segmentHeight: Dp = 12.dp,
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
                    .background(if (isFilled) colors.accent else colors.switchOffTrack)
                    .border(2.dp, colors.border, CircleShape)
            )
        }
    }
}

/**
 * Crisp thin divider line inside cards between rows.
 */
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

/**
 * Flat Neo-Brutalist text input box with thick border and hard shadow.
 */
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
                text = label.uppercase(),
                style = NeoTextStyles.MonoSmall,
                color = if (isError) colors.error else colors.textSecondary,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = NeoDimens.ShadowOffsetX, bottom = NeoDimens.ShadowOffsetY)
                .neoHardShadow(
                    cornerRadius = NeoDimens.ButtonRadius,
                    shadowColor = colors.shadow
                )
                .clip(shape)
                .background(colors.secondaryCard)
                .border(NeoDimens.BorderWidth, borderColor, shape)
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
                            fontWeight = FontWeight.SemiBold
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
                text = supportingText.uppercase(),
                style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp),
                color = if (isError) colors.error else colors.textSecondary,
                modifier = Modifier.padding(top = 4.dp, start = 2.dp)
            )
        }
    }
}

/**
 * Centered bold screen title header with square Neo-Brutalist back button on the left.
 */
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
    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = NeoDimens.ScreenPadding, vertical = 12.dp)
    ) {
        if (onBackClick != null) {
            NeoIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                onClick = onBackClick,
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
                style = NeoTextStyles.ScreenTitle,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle.uppercase(),
                    style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp),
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
}

/**
 * 3-tile Neo-Brutalist Theme Switcher: System (monitor), Light (sun), Dark (moon).
 */
@Composable
fun NeoThemeSwitcher(
    currentThemeMode: String,
    onThemeSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val normalized = when (currentThemeMode.lowercase()) {
        "light" -> "light"
        "dark", "amoled" -> "dark"
        else -> "system"
    }

    val options = listOf(
        Triple("system", "SYSTEM", Icons.Default.DesktopWindows),
        Triple("light", "LIGHT", Icons.Default.LightMode),
        Triple("dark", "DARK", Icons.Default.DarkMode)
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        options.forEach { (key, label, icon) ->
            val selected = normalized == key
            val colors = NeoTheme.colors
            val shape = RoundedCornerShape(18.dp)
            val interactionSource = remember { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()
            val showShadow = !selected && !isPressed

            val bg = if (selected) colors.selectedChipBg else colors.secondaryCard
            val fg = if (selected) colors.selectedChipText else colors.textPrimary

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = NeoDimens.ShadowOffsetX, bottom = NeoDimens.ShadowOffsetY)
                    .height(82.dp)
                    .neoHardShadow(
                        cornerRadius = 18.dp,
                        shadowColor = colors.shadow,
                        visible = showShadow
                    )
                    .graphicsLayer {
                        if (isPressed) {
                            translationX = NeoDimens.ShadowOffsetX.toPx()
                            translationY = NeoDimens.ShadowOffsetY.toPx()
                        }
                    }
                    .clip(shape)
                    .background(bg)
                    .border(NeoDimens.BorderWidth, colors.border, shape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onThemeSelected(key) }
                    )
                    .testTag("theme_tile_$key"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (selected) colors.accent else fg,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = label,
                        style = NeoTextStyles.MonoSmall,
                        color = fg
                    )
                }
            }
        }
    }
}

/**
 * 5x2 grid of 10 Neo-Brutalist accent color circles with thick 2.5dp borders.
 * Selected circle displays a white checkmark and an outer ring.
 */
@Composable
fun NeoAccentColorGrid(
    currentAccentKey: String,
    onAccentSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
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
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onAccentSelected(accent.key) }
                            )
                            .testTag("accent_circle_${accent.key}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(2.5.dp, colors.border, CircleShape)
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
                                    .background(accent.color)
                                    .border(NeoDimens.BorderWidth, colors.border, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "${accent.displayName} selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = accent.displayName.uppercase(),
                            style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp, letterSpacing = 0.5.sp),
                            color = if (isSelected) colors.textPrimary else colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Reusable Neo-Brutalist Dialog container matching the global style.
 */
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
                .padding(horizontal = NeoDimens.ScreenPadding)
        ) {
            NeoCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = NeoDimens.CardRadius,
                backgroundColor = colors.card,
                contentPadding = PaddingValues(20.dp)
            ) {
                if (!badgeText.isNullOrBlank()) {
                    NeoStickerLabel(
                        text = badgeText,
                        rotationDegrees = 2f,
                        backgroundColor = colors.accent,
                        textColor = colors.onAccent,
                        modifier = Modifier.padding(bottom = 12.dp)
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
