package com.glassfinderpro.aakif.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassfinderpro.aakif.LatestLaunchGridCard
import com.glassfinderpro.aakif.PinnedGlassItem
import com.glassfinderpro.aakif.ui.theme.CatalogLayoutMode
import com.glassfinderpro.aakif.ui.theme.NeoDimens
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.performConfiguredHaptic

private val PARENTHETICAL_NOTE_REGEX = Regex("""\s*(\([^)]+\))""")

fun highlightModelText(
    text: String,
    query: String,
    highlightBg: Color,
    highlightFg: Color
): AnnotatedString {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return AnnotatedString(text)
    val startIdx = text.indexOf(trimmed, ignoreCase = true)
    if (startIdx >= 0) {
        return buildAnnotatedString {
            append(text.substring(0, startIdx))
            withStyle(
                SpanStyle(
                    background = highlightBg,
                    color = highlightFg,
                    fontWeight = FontWeight.Bold
                )
            ) {
                append(text.substring(startIdx, startIdx + trimmed.length))
            }
            append(text.substring(startIdx + trimmed.length))
        }
    }
    return AnnotatedString(text)
}

/**
 * Formats a smartphone compatibility model label with crisp visual hierarchy:
 * - Main model name renders in full high-contrast primary ink & SemiBold/Bold weight
 * - Parenthetical qualifiers like "(Ultrasonic Unlock)" or "(INDIA)" render slightly softer
 *   and smaller so the core phone model pops immediately while notes wrap cleanly.
 */
fun formatCompatibleModelLabel(
    text: String,
    primaryColor: Color,
    secondaryColor: Color,
    isHighlighted: Boolean
): AnnotatedString {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return AnnotatedString("")

    val matches = PARENTHETICAL_NOTE_REGEX.findAll(trimmed).toList()
    if (matches.isEmpty()) {
        return buildAnnotatedString {
            withStyle(
                SpanStyle(
                    color = primaryColor,
                    fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.SemiBold
                )
            ) {
                append(trimmed)
            }
        }
    }

    return buildAnnotatedString {
        var cursor = 0
        for (match in matches) {
            if (match.range.first > cursor) {
                withStyle(
                    SpanStyle(
                        color = primaryColor,
                        fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.SemiBold
                    )
                ) {
                    append(trimmed.substring(cursor, match.range.first))
                }
            }
            append(" ")
            withStyle(
                SpanStyle(
                    color = secondaryColor,
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.5.sp
                )
            ) {
                append(match.groupValues[1])
            }
            cursor = match.range.last + 1
        }
        if (cursor < trimmed.length) {
            withStyle(
                SpanStyle(
                    color = primaryColor,
                    fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.SemiBold
                )
            ) {
                append(trimmed.substring(cursor))
            }
        }
    }
}

/**
 * Clean Material 3 layered vector illustration of a tempered glass sheet + magnifying glass.
 */
@Composable
fun NeoGlassMagnifierIllustration(
    modifier: Modifier = Modifier.size(80.dp)
) {
    val colors = NeoTheme.colors
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val strokeW = (w * 0.032f).coerceAtLeast(1.5.dp.toPx())

        val glassLeft = w * 0.18f
        val glassTop = h * 0.10f
        val glassW = w * 0.46f
        val glassH = h * 0.70f
        val corner = w * 0.11f

        drawRoundRect(
            color = colors.accent.copy(alpha = 0.16f),
            topLeft = Offset(glassLeft, glassTop),
            size = Size(glassW, glassH),
            cornerRadius = CornerRadius(corner, corner)
        )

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
                color = colors.accent.copy(alpha = 0.25f),
                start = Offset(glassLeft - w * 0.05f, glassTop + glassH * 0.72f),
                end = Offset(glassLeft + glassW * 0.78f, glassTop - h * 0.05f),
                strokeWidth = w * 0.09f
            )
        }

        drawRoundRect(
            color = colors.accent,
            topLeft = Offset(glassLeft, glassTop),
            size = Size(glassW, glassH),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = strokeW)
        )

        val notchW = glassW * 0.26f
        val notchH = h * 0.032f
        drawRoundRect(
            color = colors.accent.copy(alpha = 0.7f),
            topLeft = Offset(glassLeft + (glassW - notchW) / 2f, glassTop + h * 0.07f),
            size = Size(notchW, notchH),
            cornerRadius = CornerRadius(notchH / 2f, notchH / 2f)
        )

        val lensCenter = Offset(w * 0.66f, h * 0.63f)
        val lensRadius = w * 0.18f
        val handleStart = Offset(lensCenter.x + lensRadius * 0.68f, lensCenter.y + lensRadius * 0.68f)
        val handleEnd = Offset(w * 0.89f, h * 0.87f)

        drawLine(
            color = colors.accent,
            start = handleStart,
            end = handleEnd,
            strokeWidth = w * 0.075f,
            cap = StrokeCap.Round
        )

        drawCircle(
            color = colors.card,
            radius = lensRadius,
            center = lensCenter
        )
        drawCircle(
            color = colors.accent,
            radius = lensRadius,
            center = lensCenter,
            style = Stroke(width = strokeW)
        )

        val arcInset = lensRadius * 0.44f
        drawArc(
            color = colors.accent.copy(alpha = 0.75f),
            startAngle = 200f,
            sweepAngle = 62f,
            useCenter = false,
            topLeft = Offset(lensCenter.x - lensRadius + arcInset, lensCenter.y - lensRadius + arcInset),
            size = Size((lensRadius - arcInset) * 2f, (lensRadius - arcInset) * 2f),
            style = Stroke(width = w * 0.032f, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun NeoGlassFallbackIcon(
    modifier: Modifier = Modifier.size(32.dp)
) {
    val colors = NeoTheme.colors
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val padX = w * 0.18f
        val padY = h * 0.09f
        val glassW = w - padX * 2f
        val glassH = h - padY * 2f
        val corner = w * 0.16f
        val strokeW = 1.5.dp.toPx()

        drawRoundRect(
            color = colors.accent.copy(alpha = 0.14f),
            topLeft = Offset(padX, padY),
            size = Size(glassW, glassH),
            cornerRadius = CornerRadius(corner, corner)
        )

        drawRoundRect(
            color = colors.accent.copy(alpha = 0.7f),
            topLeft = Offset(padX, padY),
            size = Size(glassW, glassH),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = strokeW)
        )

        drawLine(
            color = colors.accent.copy(alpha = 0.7f),
            start = Offset(w * 0.40f, padY + h * 0.12f),
            end = Offset(w * 0.60f, padY + h * 0.12f),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

/**
 * Clean Material 3 tonal assist chip used for Quick Try prompts & overflow badges.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun NeoDashedChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    backgroundColor: Color = NeoTheme.colors.secondaryCard,
    textColor: Color = NeoTheme.colors.textPrimary,
    borderColor: Color = NeoTheme.colors.border,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
) {
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val shape = RoundedCornerShape(cornerRadius)

    Surface(
        onClick = {
            performConfiguredHaptic(view, uiConfig.hapticStrength)
            onClick()
        },
        modifier = modifier.defaultMinSize(minHeight = 38.dp),
        shape = shape,
        color = backgroundColor,
        contentColor = textColor,
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.8f))
    ) {
        Box(
            modifier = Modifier.padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = NeoTextStyles.Button.copy(
                    fontSize = 12.5.sp,
                    letterSpacing = 0.15.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Clean Material 3 Ready Card with optional Pinned Glasses recall and live "Latest launches" (top 5).
 * Never shows hardcoded model names; hides the Latest launches section if no saved list exists.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NeoHomeReadyCard(
    readyStickerText: String = "",
    onQuickTryClick: (String) -> Unit,
    latestLaunches: List<com.glassfinderpro.aakif.LatestLaunchPhone> = emptyList(),
    pinnedItems: List<PinnedGlassItem> = emptyList(),
    onPinnedClick: (PinnedGlassItem) -> Unit = {},
    onCopyPinnedClick: (PinnedGlassItem) -> Unit = {},
    onUnpinClick: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val visibleLaunches = remember(latestLaunches) { latestLaunches.take(10) }
    val launchRows = remember(visibleLaunches) { visibleLaunches.chunked(2) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (pinnedItems.isNotEmpty()) {
            NeoCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pinned_glasses_card"),
                cornerRadius = NeoDimens.CardRadius,
                backgroundColor = colors.card,
                contentPadding = PaddingValues(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeoStickerLabel(
                        text = "Pinned Glasses (${pinnedItems.size})",
                        icon = Icons.Default.Bookmark,
                        backgroundColor = colors.accentContainer,
                        textColor = colors.onAccentContainer
                    )
                    Text(
                        text = "Tap to search",
                        style = NeoTextStyles.Subtitle.copy(fontSize = 11.sp),
                        color = colors.textSecondary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pinnedItems.take(5).forEach { pinned ->
                        PinnedGlassMiniRow(
                            pinned = pinned,
                            onSearchClick = { onPinnedClick(pinned) },
                            onCopyClick = { onCopyPinnedClick(pinned) },
                            onRemoveClick = { onUnpinClick(pinned.id) }
                        )
                    }
                }
            }
        }

        NeoCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_ready_card"),
            cornerRadius = NeoDimens.CardRadius,
            backgroundColor = colors.card,
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Search a phone model",
                    style = NeoTextStyles.ScreenTitle.copy(fontSize = 18.sp, lineHeight = 24.sp),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )

                if (visibleLaunches.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    NeoDivider()
                    Spacer(modifier = Modifier.height(12.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("latest_launches_section"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Latest launches",
                            style = NeoTextStyles.MonoSmall.copy(letterSpacing = 0.5.sp),
                            color = colors.textSecondary
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            launchRows.forEachIndexed { rowIndex, rowPhones ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowPhones.forEachIndexed { colIndex, phone ->
                                        val globalIndex = rowIndex * 2 + colIndex
                                        LatestLaunchGridCard(
                                            index = globalIndex,
                                            phone = phone,
                                            onClick = { onQuickTryClick(phone.modelName) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (rowPhones.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinnedGlassMiniRow(
    pinned: PinnedGlassItem,
    onSearchClick: () -> Unit,
    onCopyClick: () -> Unit,
    onRemoveClick: () -> Unit
) {
    val colors = NeoTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Surface(
        onClick = onSearchClick,
        shape = shape,
        color = colors.secondaryCard,
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Bookmark,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pinned.title,
                    style = NeoTextStyles.RowTitle.copy(fontSize = 13.5.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (pinned.models.isNotEmpty()) pinned.models.take(3).joinToString(", ") else pinned.subtitle,
                    style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            NeoIconButton(
                icon = Icons.Default.ContentCopy,
                contentDescription = "Copy pinned models",
                onClick = onCopyClick,
                size = 32.dp,
                iconSize = 15.dp,
                backgroundColor = colors.card,
                cornerRadius = 8.dp
            )
            NeoIconButton(
                icon = Icons.Default.Close,
                contentDescription = "Remove pin",
                onClick = onRemoveClick,
                size = 32.dp,
                iconSize = 15.dp,
                backgroundColor = colors.card,
                iconTint = colors.textSecondary,
                cornerRadius = 16.dp
            )
        }
    }
}

@Composable
fun NeoResultsSummaryBar(
    resultCount: Int,
    onShareAllClick: () -> Unit,
    layoutMode: CatalogLayoutMode = NeoTheme.uiConfig.catalogLayoutMode,
    onCycleLayoutMode: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        NeoStickerLabel(
            text = if (resultCount == 1) "1 result" else "$resultCount results",
            backgroundColor = colors.secondaryCard,
            textColor = colors.textPrimary
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (onCycleLayoutMode != null) {
                val modeIcon = when (layoutMode) {
                    CatalogLayoutMode.LIST -> Icons.AutoMirrored.Filled.ViewList
                    CatalogLayoutMode.COMPACT -> Icons.Default.ViewAgenda
                    CatalogLayoutMode.GRID_2_COL -> Icons.Default.GridView
                }
                NeoIconButton(
                    icon = modeIcon,
                    contentDescription = "Switch view (${layoutMode.label})",
                    onClick = onCycleLayoutMode,
                    size = 36.dp,
                    iconSize = 18.dp,
                    backgroundColor = colors.secondaryCard,
                    cornerRadius = 10.dp,
                    modifier = Modifier.testTag("layout_switcher_button")
                )
            }

            Surface(
                onClick = {
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    onShareAllClick()
                },
                shape = RoundedCornerShape(10.dp),
                color = colors.accent,
                contentColor = colors.onAccent,
                modifier = Modifier
                    .height(36.dp)
                    .testTag("share_all_compact_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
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
                        text = "Share all",
                        style = NeoTextStyles.Button.copy(fontSize = 12.sp),
                        color = colors.onAccent,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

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
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val shape = RoundedCornerShape(9.dp)
    val needsBorder = backgroundColor == colors.card || backgroundColor == colors.secondaryCard

    Surface(
        onClick = {
            performConfiguredHaptic(view, uiConfig.hapticStrength)
            onClick()
        },
        modifier = modifier.height(34.dp),
        shape = shape,
        color = backgroundColor,
        contentColor = contentColor,
        border = if (needsBorder) BorderStroke(1.dp, colors.border.copy(alpha = 0.8f)) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label.ifEmpty { "Action" },
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            if (label.isNotEmpty()) {
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = label,
                    style = NeoTextStyles.Button.copy(fontSize = 11.5.sp, letterSpacing = 0.2.sp),
                    color = contentColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun NeoFlatTag(
    text: String,
    backgroundColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
    borderColor: Color = NeoTheme.colors.border
) {
    val shape = RoundedCornerShape(7.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = NeoTextStyles.MonoSmall.copy(
                fontSize = 10.5.sp,
                letterSpacing = 0.3.sp,
                fontWeight = FontWeight.Medium
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
