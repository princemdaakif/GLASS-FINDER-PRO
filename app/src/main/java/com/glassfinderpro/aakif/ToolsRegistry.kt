package com.glassfinderpro.aakif

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassfinderpro.aakif.ui.NeoDivider
import com.glassfinderpro.aakif.ui.NeoLeadingIconSquare
import com.glassfinderpro.aakif.ui.neoHardShadow
import com.glassfinderpro.aakif.ui.theme.AccentGreen
import com.glassfinderpro.aakif.ui.theme.NeoDimens
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Full-screen tool identifiers hosted by MainActivity.
 */
enum class AppToolId {
    AI_PHOTO_EXTENDER,
    BLUR_BACKGROUND,
    IMAGE_UPSCALER
}

/**
 * Categories displayed in the Tools sheet.
 * Add a new enum entry and assign it to any item in [AppToolsRegistry.items]
 * to render a new category automatically.
 */
enum class ToolCategory(val label: String) {
    SEARCH("SEARCH"),
    PHOTOS("PHOTOS"),
    APP("APP")
}

/**
 * Navigation or screen action triggered when tapping a tool row.
 */
sealed class ToolAction {
    data object OpenScanner : ToolAction()
    data object OpenSettings : ToolAction()
    data class OpenToolScreen(val toolId: AppToolId) : ToolAction()
}

/**
 * Single-entry descriptor for any item in the Tools sheet.
 * Rows, category counts, header totals, and AI model download statuses are all generated from this list.
 */
data class ToolMenuItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val category: ToolCategory,
    val action: ToolAction,
    val model: OnDeviceAiModel? = null,
    val staticStatus: String? = null
)

/**
 * Single source of truth for all tools shown in the Tools sheet.
 * Add a new tool or category by adding one entry here.
 */
object AppToolsRegistry {
    val items: List<ToolMenuItem> = listOf(
        ToolMenuItem(
            id = "scan_model_name",
            title = "Scan model name",
            subtitle = "Point at a phone model",
            icon = Icons.Default.CameraAlt,
            category = ToolCategory.SEARCH,
            action = ToolAction.OpenScanner,
            model = null,
            staticStatus = "LIVE"
        ),
        ToolMenuItem(
            id = "ai_photo_extender",
            title = "AI Photo Extender",
            subtitle = "Outpaint and resize",
            icon = Icons.Default.AutoFixHigh,
            category = ToolCategory.PHOTOS,
            action = ToolAction.OpenToolScreen(AppToolId.AI_PHOTO_EXTENDER),
            model = OnDeviceAiModel.MIGAN_EXTENDER
        ),
        ToolMenuItem(
            id = "blur_background",
            title = "Blur Background",
            subtitle = "Portrait bokeh and cutouts",
            icon = Icons.Default.BlurOn,
            category = ToolCategory.PHOTOS,
            action = ToolAction.OpenToolScreen(AppToolId.BLUR_BACKGROUND),
            model = OnDeviceAiModel.MODNET_PERSON
        ),
        ToolMenuItem(
            id = "image_upscaler",
            title = "Image Upscaler",
            subtitle = "Sharpen 2x or 4x",
            icon = Icons.Default.HighQuality,
            category = ToolCategory.PHOTOS,
            action = ToolAction.OpenToolScreen(AppToolId.IMAGE_UPSCALER),
            model = OnDeviceAiModel.REALESRGAN_X4
        ),
        ToolMenuItem(
            id = "settings",
            title = "Settings",
            subtitle = "Theme, AI models, backup",
            icon = Icons.Default.Settings,
            category = ToolCategory.APP,
            action = ToolAction.OpenSettings,
            model = null,
            staticStatus = null
        )
    )
}

/**
 * Neo-Brutalist swipe-to-dismiss Tools Bottom Sheet opened from the top-left 3-dot icon.
 * All categories, counts, rows, and live AI model statuses are generated dynamically
 * from [AppToolsRegistry.items].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsMenuDialog(
    onActionSelected: (ToolAction) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = NeoTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val allItems = AppToolsRegistry.items
    val groupedCategories = remember {
        val groupedMap = allItems.groupBy { it.category }
        ToolCategory.entries.mapNotNull { cat ->
            groupedMap[cat]?.takeIf { it.isNotEmpty() }?.let { cat to it }
        }
    }

    val sheetCornerRadius = 28.dp
    val sheetShape = RoundedCornerShape(topStart = sheetCornerRadius, topEnd = sheetCornerRadius)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = Color.Transparent,
        contentColor = colors.textPrimary,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.62f),
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .clip(sheetShape)
                .background(colors.background)
                .neoTopSheetOutline(
                    cornerRadius = sheetCornerRadius,
                    borderWidth = NeoDimens.BorderWidth,
                    borderColor = colors.border
                )
                .navigationBarsPadding()
                .testTag("tools_bottom_sheet")
        ) {
            // Top drag handle
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 6.dp)
                    .testTag("tools_sheet_drag_handle"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 5.dp)
                        .clip(CircleShape)
                        .background(colors.border.copy(alpha = 0.65f))
                )
            }

            // Fixed Sheet Header: coral tools icon, title, dynamic subtitle, round X close button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NeoLeadingIconSquare(
                    icon = Icons.Default.Handyman,
                    contentDescription = "Tools",
                    size = 44.dp,
                    iconSize = 22.dp,
                    tintColor = colors.accent,
                    iconColor = colors.onAccent
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Tools",
                        style = NeoTextStyles.ScreenTitle.copy(fontSize = 21.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${allItems.size} ${if (allItems.size == 1) "tool" else "tools"} · works offline",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.4.sp
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                NeoRoundCloseButton(
                    onClick = {
                        scope.launch { sheetState.hide() }.invokeOnCompletion {
                            if (!sheetState.isVisible) {
                                onDismiss()
                            }
                        }
                    },
                    modifier = Modifier.testTag("tools_sheet_close_button")
                )
            }

            NeoDivider(modifier = Modifier.padding(horizontal = 20.dp))

            // Scrollable grouped category blocks + footer inside the sheet
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                groupedCategories.forEach { (category, sectionItems) ->
                    ToolsCategorySection(
                        category = category,
                        items = sectionItems,
                        onItemClick = { item ->
                            item.model?.let { model ->
                                OnDeviceAiModelManager.warmupSessionInBackground(context, model)
                            }
                            onActionSelected(item.action)
                        }
                    )
                }

                // Centered muted footer
                Text(
                    text = "AI MODELS DOWNLOAD ONCE · THEN OFFLINE",
                    style = NeoTextStyles.MonoSmall.copy(
                        fontSize = 10.sp,
                        letterSpacing = 1.1.sp
                    ),
                    color = colors.textSecondary.copy(alpha = 0.82f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 8.dp)
                        .testTag("tools_sheet_footer")
                )
            }
        }
    }
}

@Composable
private fun ToolsCategorySection(
    category: ToolCategory,
    items: List<ToolMenuItem>,
    onItemClick: (ToolMenuItem) -> Unit
) {
    val colors = NeoTheme.colors
    val blockCornerRadius = 20.dp
    val blockShape = RoundedCornerShape(blockCornerRadius)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tools_section_${category.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Category header: small coral pill + thin horizontal line + tool count on the right
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.accent)
                    .border(2.dp, colors.border, CircleShape)
                    .padding(horizontal = 11.dp, vertical = 4.dp)
            ) {
                Text(
                    text = category.label.uppercase(),
                    style = NeoTextStyles.MonoSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.3.sp
                    ),
                    color = colors.onAccent,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.5.dp)
                    .background(colors.divider)
            )

            Text(
                text = items.size.toString(),
                style = NeoTextStyles.MonoSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = colors.textSecondary,
                modifier = Modifier.testTag("tools_section_count_${category.name.lowercase()}")
            )
        }

        // Single rounded cream-outlined container holding all rows in this category
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = NeoDimens.ShadowOffsetX, bottom = NeoDimens.ShadowOffsetY)
                .neoHardShadow(
                    cornerRadius = blockCornerRadius,
                    shadowColor = colors.shadow,
                    offsetX = NeoDimens.ShadowOffsetX,
                    offsetY = NeoDimens.ShadowOffsetY
                )
                .clip(blockShape)
                .background(colors.card)
                .border(NeoDimens.BorderWidth, colors.border, blockShape)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                items.forEachIndexed { index, item ->
                    ToolSheetRow(
                        item = item,
                        onClick = { onItemClick(item) }
                    )
                    if (index < items.lastIndex) {
                        NeoDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolSheetRow(
    item: ToolMenuItem,
    onClick: () -> Unit
) {
    val colors = NeoTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("tool_item_${item.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Coral leading icon square
        NeoLeadingIconSquare(
            icon = item.icon,
            contentDescription = item.title,
            size = 40.dp,
            iconSize = 20.dp,
            tintColor = colors.accent,
            iconColor = colors.onAccent
        )

        Spacer(modifier = Modifier.width(12.dp))

        // Title + single-line muted description with ellipsis
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = item.title,
                style = NeoTextStyles.RowTitle.copy(fontSize = 15.sp),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.subtitle,
                style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Dynamic status badge (AI model status, LIVE badge, or none)
        ToolRowStatusIndicator(item = item)

        Spacer(modifier = Modifier.width(4.dp))

        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = "Open ${item.title}",
            tint = colors.textSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ToolRowStatusIndicator(item: ToolMenuItem) {
    val colors = NeoTheme.colors

    if (item.model != null) {
        val modelState by OnDeviceAiModelManager.observeState(item.model).collectAsStateWithLifecycle()
        when (val state = modelState) {
            is OnDeviceModelState.Ready -> {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(AccentGreen.copy(alpha = 0.14f))
                        .border(1.2.dp, AccentGreen.copy(alpha = 0.55f), CircleShape)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("tool_status_${item.id}_ready"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(AccentGreen)
                    )
                    Text(
                        text = "READY",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        ),
                        color = AccentGreen,
                        maxLines = 1
                    )
                }
            }

            is OnDeviceModelState.Downloading -> {
                val pct = (state.progress * 100f).roundToInt().coerceIn(0, 100)
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = 0.14f))
                        .border(1.2.dp, colors.accent.copy(alpha = 0.55f), CircleShape)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("tool_status_${item.id}_downloading"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Downloading model",
                        tint = colors.accent,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "$pct%",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        ),
                        color = colors.accent,
                        maxLines = 1
                    )
                }
            }

            is OnDeviceModelState.NotDownloaded,
            is OnDeviceModelState.Error -> {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = 0.13f))
                        .border(1.2.dp, colors.accent.copy(alpha = 0.5f), CircleShape)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("tool_status_${item.id}_download"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Download model",
                        tint = colors.accent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = formatModelSizeMb(item.model.expectedApproxBytes),
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        ),
                        color = colors.accent,
                        maxLines = 1
                    )
                }
            }
        }
    } else if (!item.staticStatus.isNullOrBlank()) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.accent.copy(alpha = 0.13f))
                .border(1.2.dp, colors.accent.copy(alpha = 0.5f), CircleShape)
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .testTag("tool_status_${item.id}_static"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(colors.accent)
            )
            Text(
                text = item.staticStatus.uppercase(),
                style = NeoTextStyles.MonoSmall.copy(
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                ),
                color = colors.accent,
                maxLines = 1
            )
        }
    }
}

/**
 * Round Neo-Brutalist X close button with thick border, hard circular shadow, and press shift.
 */
@Composable
private fun NeoRoundCloseButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val offsetX = 2.dp
    val offsetY = 3.dp

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .padding(end = offsetX, bottom = offsetY)
            .size(40.dp)
            .drawBehind {
                if (!isPressed) {
                    drawCircle(
                        color = colors.shadow,
                        radius = size.minDimension / 2f,
                        center = Offset(
                            x = size.width / 2f + offsetX.toPx(),
                            y = size.height / 2f + offsetY.toPx()
                        )
                    )
                }
            }
            .graphicsLayer {
                if (isPressed) {
                    translationX = offsetX.toPx()
                    translationY = offsetY.toPx()
                }
            }
            .clip(CircleShape)
            .background(colors.card)
            .border(NeoDimens.BorderWidth, colors.border, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Close tools",
            tint = colors.textPrimary,
            modifier = Modifier.size(19.dp)
        )
    }
}

/**
 * Draws a crisp continuous Neo-Brutalist border along the left edge, top-left arc,
 * top edge, top-right arc, and right edge of a bottom sheet (no bottom seam).
 */
private fun Modifier.neoTopSheetOutline(
    cornerRadius: Dp,
    borderWidth: Dp,
    borderColor: Color
): Modifier = this.drawWithContent {
    drawContent()
    val strokePx = borderWidth.toPx()
    val half = strokePx / 2f
    val r = cornerRadius.toPx().coerceAtMost(size.width / 2f)
    val path = Path().apply {
        moveTo(half, size.height)
        lineTo(half, r)
        arcTo(
            rect = Rect(half, half, 2f * r - half, 2f * r - half),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        lineTo(size.width - r, half)
        arcTo(
            rect = Rect(size.width - 2f * r + half, half, size.width - half, 2f * r - half),
            startAngleDegrees = 270f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        lineTo(size.width - half, size.height)
    }
    drawPath(
        path = path,
        color = borderColor,
        style = Stroke(width = strokePx)
    )
}

private fun formatModelSizeMb(bytes: Long): String {
    val mb = (bytes / 1_000_000.0).roundToInt().coerceAtLeast(1)
    return "$mb MB"
}
