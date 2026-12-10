package com.glassfinderpro.aakif.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassfinderpro.aakif.ui.theme.NeoDimens
import com.glassfinderpro.aakif.ui.theme.NeoInkDark
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme

/**
 * Neo-Brutalist vector illustration of a tempered glass sheet + magnifying glass.
 * Adapts to Light/Dark theme and uses the active accent color.
 */
@Composable
fun NeoGlassMagnifierIllustration(
    modifier: Modifier = Modifier.size(88.dp)
) {
    val colors = NeoTheme.colors
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = (w * 0.045f).coerceAtLeast(2.dp.toPx())

        val glassLeft = w * 0.16f
        val glassTop = h * 0.08f
        val glassW = w * 0.48f
        val glassH = h * 0.72f
        val corner = w * 0.10f
        val shadowDx = w * 0.045f
        val shadowDy = h * 0.055f

        // Glass hard shadow
        drawRoundRect(
            color = colors.shadow,
            topLeft = Offset(glassLeft + shadowDx, glassTop + shadowDy),
            size = Size(glassW, glassH),
            cornerRadius = CornerRadius(corner, corner)
        )

        // Glass body (accent fill)
        drawRoundRect(
            color = colors.accent,
            topLeft = Offset(glassLeft, glassTop),
            size = Size(glassW, glassH),
            cornerRadius = CornerRadius(corner, corner)
        )

        // Clipped diagonal glare stripes
        val glassClipPath = Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    rect = Rect(glassLeft, glassTop, glassLeft + glassW, glassTop + glassH),
                    cornerRadius = CornerRadius(corner, corner)
                )
            )
        }
        clipPath(glassClipPath) {
            drawLine(
                color = Color(0xFFFDF8E3).copy(alpha = 0.85f),
                start = Offset(glassLeft - w * 0.06f, glassTop + glassH * 0.72f),
                end = Offset(glassLeft + glassW * 0.76f, glassTop - h * 0.06f),
                strokeWidth = w * 0.085f
            )
            drawLine(
                color = Color(0xFFFDF8E3).copy(alpha = 0.85f),
                start = Offset(glassLeft + glassW * 0.16f, glassTop + glassH * 0.98f),
                end = Offset(glassLeft + glassW * 1.05f, glassTop + glassH * 0.10f),
                strokeWidth = w * 0.04f
            )
        }

        // Glass thick border
        drawRoundRect(
            color = colors.border,
            topLeft = Offset(glassLeft, glassTop),
            size = Size(glassW, glassH),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = strokeW)
        )

        // Top camera notch pill
        val notchW = glassW * 0.28f
        val notchH = h * 0.038f
        drawRoundRect(
            color = NeoInkDark,
            topLeft = Offset(glassLeft + (glassW - notchW) / 2f, glassTop + h * 0.07f),
            size = Size(notchW, notchH),
            cornerRadius = CornerRadius(notchH / 2f, notchH / 2f)
        )

        // Magnifier geometry
        val lensCenter = Offset(w * 0.66f, h * 0.63f)
        val lensRadius = w * 0.19f
        val handleStart = Offset(lensCenter.x + lensRadius * 0.68f, lensCenter.y + lensRadius * 0.68f)
        val handleEnd = Offset(w * 0.90f, h * 0.88f)

        // Magnifier shadow
        drawLine(
            color = colors.shadow,
            start = handleStart + Offset(shadowDx * 0.7f, shadowDy * 0.7f),
            end = handleEnd + Offset(shadowDx * 0.7f, shadowDy * 0.7f),
            strokeWidth = w * 0.11f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = colors.shadow,
            radius = lensRadius,
            center = lensCenter + Offset(shadowDx * 0.7f, shadowDy * 0.7f)
        )

        // Magnifier handle outer border + accent core
        drawLine(
            color = colors.border,
            start = handleStart,
            end = handleEnd,
            strokeWidth = w * 0.11f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = colors.accent,
            start = handleStart,
            end = handleEnd,
            strokeWidth = w * 0.055f,
            cap = StrokeCap.Round
        )

        // Magnifier lens fill + border
        drawCircle(
            color = colors.card,
            radius = lensRadius,
            center = lensCenter
        )
        drawCircle(
            color = colors.border,
            radius = lensRadius,
            center = lensCenter,
            style = Stroke(width = strokeW)
        )

        // Curved accent highlight arc inside lens
        val arcInset = lensRadius * 0.44f
        drawArc(
            color = colors.accent,
            startAngle = 200f,
            sweepAngle = 62f,
            useCenter = false,
            topLeft = Offset(lensCenter.x - lensRadius + arcInset, lensCenter.y - lensRadius + arcInset),
            size = Size((lensRadius - arcInset) * 2f, (lensRadius - arcInset) * 2f),
            style = Stroke(width = w * 0.036f, cap = StrokeCap.Round)
        )
    }
}

/**
 * Compact Neo-Brutalist tempered glass icon used as fallback inside 64dp product thumbnails
 * when no product image URL is provided.
 */
@Composable
fun NeoGlassFallbackIcon(
    modifier: Modifier = Modifier.size(34.dp)
) {
    val colors = NeoTheme.colors
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val padX = w * 0.18f
        val padY = h * 0.08f
        val glassW = w - padX * 2f
        val glassH = h - padY * 2f
        val corner = w * 0.16f
        val strokeW = 2.dp.toPx()

        drawRoundRect(
            color = colors.accent.copy(alpha = 0.25f),
            topLeft = Offset(padX, padY),
            size = Size(glassW, glassH),
            cornerRadius = CornerRadius(corner, corner)
        )

        val clip = Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    rect = Rect(padX, padY, padX + glassW, padY + glassH),
                    cornerRadius = CornerRadius(corner, corner)
                )
            )
        }
        clipPath(clip) {
            drawLine(
                color = colors.accent.copy(alpha = 0.7f),
                start = Offset(padX - w * 0.05f, padY + glassH * 0.68f),
                end = Offset(padX + glassW * 0.85f, padY - h * 0.05f),
                strokeWidth = w * 0.13f
            )
        }

        drawRoundRect(
            color = colors.border,
            topLeft = Offset(padX, padY),
            size = Size(glassW, glassH),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = strokeW)
        )

        // Top speaker notch
        drawLine(
            color = colors.border,
            start = Offset(w * 0.40f, padY + h * 0.11f),
            end = Offset(w * 0.60f, padY + h * 0.11f),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

/**
 * Dashed-border Neo-Brutalist chip used for QUICK TRY prompts and "+N MORE" overflow badges.
 */
@Composable
fun NeoDashedChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    backgroundColor: Color = NeoTheme.colors.secondaryCard,
    textColor: Color = NeoTheme.colors.textPrimary,
    borderColor: Color = NeoTheme.colors.border,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 34.dp)
            .graphicsLayer {
                if (isPressed) {
                    translationX = 2.dp.toPx()
                    translationY = 2.dp.toPx()
                }
            }
            .clip(shape)
            .background(if (isPressed) NeoTheme.colors.accent else backgroundColor)
            .drawBehind {
                val strokePx = 2.dp.toPx()
                val cr = cornerRadius.toPx()
                val inset = strokePx / 2f
                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = CornerRadius(cr, cr),
                    style = Stroke(
                        width = strokePx,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                )
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = NeoTextStyles.MonoSmall.copy(
                fontSize = 11.sp,
                letterSpacing = 0.6.sp,
                fontWeight = FontWeight.Bold
            ),
            color = if (isPressed) NeoTheme.colors.onAccent else textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Home empty/idle state card matching the Neo-Brutalist mockup:
 * - Glass-and-magnifier illustration
 * - Rotated (-2°) "MEIBO · READY" or "NE-MINUTE · READY" sticker
 * - Headline "Find the right glass in seconds"
 * - Subtitle "Type a phone model or pick a brand chip. Tap the camera to scan a model name."
 * - "QUICK TRY" row of dashed-border chips (V70Elite, X300, Narzo 60, A54)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NeoHomeReadyCard(
    readyStickerText: String,
    onQuickTryClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val quickTryModels = remember { listOf("V70Elite", "X300", "Narzo 60", "A54") }

    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        cornerRadius = NeoDimens.CardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 22.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            NeoGlassMagnifierIllustration(
                modifier = Modifier.size(92.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

            NeoStickerLabel(
                text = readyStickerText,
                rotationDegrees = -2f,
                backgroundColor = colors.accent,
                textColor = colors.onAccent
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Find the right glass in seconds",
                style = NeoTextStyles.ScreenTitle.copy(fontSize = 20.sp, lineHeight = 26.sp),
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Type a phone model or pick a brand chip. Tap the camera to scan a model name.",
                style = NeoTextStyles.Subtitle.copy(fontSize = 13.sp, lineHeight = 19.sp),
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(18.dp))
            NeoDivider()
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "QUICK TRY",
                style = NeoTextStyles.MonoSmall.copy(letterSpacing = 1.4.sp),
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickTryModels.forEach { sample ->
                    NeoDashedChip(
                        label = sample,
                        onClick = { onQuickTryClick(sample) },
                        modifier = Modifier.testTag("quick_try_${sample.lowercase().replace(" ", "_")}")
                    )
                }
            }
        }
    }
}

/**
 * Results summary header row:
 * - Left: rotated (-2°) sticker showing "N RESULTS"
 * - Right: compact 34dp-high accent "SHARE ALL" button with share icon, border, hard shadow & press offset
 */
@Composable
fun NeoResultsSummaryBar(
    resultCount: Int,
    onShareAllClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val buttonRadius = 12.dp
    val shape = RoundedCornerShape(buttonRadius)
    val shadowX = 2.5.dp
    val shadowY = 3.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        NeoStickerLabel(
            text = if (resultCount == 1) "1 RESULT" else "$resultCount RESULTS",
            rotationDegrees = -2f,
            backgroundColor = colors.card,
            textColor = colors.textPrimary
        )

        Box(
            modifier = Modifier
                .padding(end = shadowX, bottom = shadowY)
                .height(34.dp)
                .neoHardShadow(
                    cornerRadius = buttonRadius,
                    shadowColor = colors.shadow,
                    offsetX = shadowX,
                    offsetY = shadowY,
                    visible = !isPressed
                )
                .graphicsLayer {
                    if (isPressed) {
                        translationX = shadowX.toPx()
                        translationY = shadowY.toPx()
                    }
                }
                .clip(shape)
                .background(colors.accent)
                .border(NeoDimens.BorderWidth, colors.border, shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onShareAllClick
                )
                .padding(horizontal = 12.dp)
                .testTag("share_all_compact_button"),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "Share all results",
                    tint = colors.onAccent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "SHARE ALL",
                    style = NeoTextStyles.Button.copy(fontSize = 11.5.sp, letterSpacing = 0.8.sp),
                    color = colors.onAccent,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Compact labeled action button (e.g., neutral COPY / accent SHARE) for result card sections.
 */
@Composable
fun NeoCardActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backgroundColor: Color = NeoTheme.colors.secondaryCard,
    contentColor: Color = NeoTheme.colors.textPrimary
) {
    val colors = NeoTheme.colors
    val radius = 10.dp
    val shape = RoundedCornerShape(radius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val shadowX = 2.dp
    val shadowY = 2.5.dp

    Box(
        modifier = modifier
            .padding(end = shadowX, bottom = shadowY)
            .height(32.dp)
            .neoHardShadow(
                cornerRadius = radius,
                shadowColor = colors.shadow,
                offsetX = shadowX,
                offsetY = shadowY,
                visible = !isPressed
            )
            .graphicsLayer {
                if (isPressed) {
                    translationX = shadowX.toPx()
                    translationY = shadowY.toPx()
                }
            }
            .clip(shape)
            .background(backgroundColor)
            .border(2.dp, colors.border, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label.uppercase(),
                style = NeoTextStyles.Button.copy(fontSize = 11.sp, letterSpacing = 0.7.sp),
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

/**
 * Flat, unrotated (0°) Neo-Brutalist tag pill used inside result cards.
 */
@Composable
fun NeoFlatTag(
    text: String,
    backgroundColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
    borderColor: Color = NeoTheme.colors.border
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .border(2.dp, borderColor, shape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text.uppercase(),
            style = NeoTextStyles.MonoSmall.copy(
                fontSize = 10.sp,
                letterSpacing = 0.9.sp,
                fontWeight = FontWeight.Bold
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
