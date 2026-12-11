package com.glassfinderpro.aakif

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassfinderpro.aakif.ui.NeoCard
import com.glassfinderpro.aakif.ui.NeoDivider
import com.glassfinderpro.aakif.ui.NeoIconButton
import com.glassfinderpro.aakif.ui.NeoLeadingIconSquare
import com.glassfinderpro.aakif.ui.theme.AccentEmerald
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Full-screen tool identifiers hosted by MainActivity.
 */
enum class AppToolId {
    MODEL_CODE_OCR,
    AI_PHOTO_EXTENDER,
    MAGIC_ERASER,
    BLUR_BACKGROUND,
    IMAGE_UPSCALER
}

/**
 * Categories displayed in the Tools sheet.
 */
enum class ToolCategory(val label: String) {
    SEARCH("Smart Search"),
    PHOTOS("On-Device Photo Lab"),
    APP("App Utilities")
}

/**
 * Navigation or screen action triggered when tapping a tool tile.
 */
sealed class ToolAction {
    data object OpenScanner : ToolAction()
    data object RunMyDeviceLookup : ToolAction()
    data object OpenSettings : ToolAction()
    data class OpenToolScreen(val toolId: AppToolId) : ToolAction()
}

data class ToolMenuItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val category: ToolCategory,
    val action: ToolAction,
    val model: OnDeviceAiModel? = null,
    val staticStatus: String? = null,
    val notDownloadedLabel: String? = null
)

object AppToolsRegistry {
    val items: List<ToolMenuItem> = listOf(
        // Smart Search
        ToolMenuItem(
            id = "scan_model_name",
            title = "Scan IMEI / Model",
            subtitle = "Camera barcode & Lens OCR",
            icon = Icons.Default.CameraAlt,
            category = ToolCategory.SEARCH,
            action = ToolAction.OpenScanner,
            model = null,
            staticStatus = "LIVE"
        ),
        ToolMenuItem(
            id = "model_code_ocr",
            title = "Model Code OCR",
            subtitle = "Scan V2321, SM-*, CPH* codes",
            icon = Icons.Default.DocumentScanner,
            category = ToolCategory.SEARCH,
            action = ToolAction.OpenToolScreen(AppToolId.MODEL_CODE_OCR),
            model = null,
            staticStatus = "0 MB • ML KIT"
        ),
        ToolMenuItem(
            id = "my_device_lookup",
            title = "My Device Lookup",
            subtitle = "Instant search for this phone",
            icon = Icons.Default.PhoneAndroid,
            category = ToolCategory.SEARCH,
            action = ToolAction.RunMyDeviceLookup,
            model = null,
            staticStatus = "INSTANT"
        ),
        // On-Device Photo Lab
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
            id = "ai_magic_eraser",
            title = "AI Magic Eraser",
            subtitle = "Erase dust, labels & objects",
            icon = Icons.Default.AutoFixNormal,
            category = ToolCategory.PHOTOS,
            action = ToolAction.OpenToolScreen(AppToolId.MAGIC_ERASER),
            model = OnDeviceAiModel.MIGAN_EXTENDER,
            notDownloadedLabel = "USES MI-GAN"
        ),
        ToolMenuItem(
            id = "blur_background",
            title = "Blur Background",
            subtitle = "Portrait bokeh & cutouts",
            icon = Icons.Default.BlurOn,
            category = ToolCategory.PHOTOS,
            action = ToolAction.OpenToolScreen(AppToolId.BLUR_BACKGROUND),
            model = OnDeviceAiModel.MODNET_PERSON
        ),
        ToolMenuItem(
            id = "image_upscaler",
            title = "Image Upscaler",
            subtitle = "Sharpen 2x or 4x HD",
            icon = Icons.Default.HighQuality,
            category = ToolCategory.PHOTOS,
            action = ToolAction.OpenToolScreen(AppToolId.IMAGE_UPSCALER),
            model = OnDeviceAiModel.REALESRGAN_X4
        ),
        // App Utilities
        ToolMenuItem(
            id = "settings",
            title = "Settings Hub",
            subtitle = "Themes, speed & backup",
            icon = Icons.Default.Settings,
            category = ToolCategory.APP,
            action = ToolAction.OpenSettings,
            model = null,
            staticStatus = "PRO"
        )
    )
}

/**
 * Clean Material 3 2-Column Tools Bottom Sheet with live on-device model status indicators.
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

    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = colors.background,
        contentColor = colors.textPrimary,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.56f),
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = colors.border,
                modifier = Modifier.testTag("tools_sheet_drag_handle")
            )
        },
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .navigationBarsPadding()
                .testTag("tools_bottom_sheet")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NeoLeadingIconSquare(
                    icon = Icons.Default.Handyman,
                    contentDescription = "Tools",
                    size = 44.dp,
                    iconSize = 22.dp,
                    tintColor = colors.accentContainer,
                    iconColor = colors.onAccentContainer
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Toolkit & Photo Lab",
                        style = NeoTextStyles.ScreenTitle.copy(fontSize = 19.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${allItems.size} tools • Smart search & offline processing",
                        style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                NeoIconButton(
                    icon = Icons.Default.Close,
                    contentDescription = "Close tools",
                    onClick = {
                        scope.launch { sheetState.hide() }.invokeOnCompletion {
                            if (!sheetState.isVisible) {
                                onDismiss()
                            }
                        }
                    },
                    size = 40.dp,
                    iconSize = 20.dp,
                    backgroundColor = colors.secondaryCard,
                    cornerRadius = 12.dp,
                    modifier = Modifier.testTag("tools_sheet_close_button")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            NeoDivider(modifier = Modifier.padding(horizontal = 20.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                groupedCategories.forEach { (category, sectionItems) ->
                    ToolsCategoryGridSection(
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

                Text(
                    text = "Models download once and run offline on your device",
                    style = NeoTextStyles.Subtitle.copy(fontSize = 11.5.sp),
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 10.dp)
                        .testTag("tools_sheet_footer")
                )
            }
        }
    }
}

@Composable
private fun ToolsCategoryGridSection(
    category: ToolCategory,
    items: List<ToolMenuItem>,
    onItemClick: (ToolMenuItem) -> Unit
) {
    val colors = NeoTheme.colors
    val rows = remember(items) { items.chunked(2) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tools_section_${category.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.accentContainer,
                contentColor = colors.onAccentContainer
            ) {
                Text(
                    text = category.label,
                    style = NeoTextStyles.MonoSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp
                    ),
                    color = colors.onAccentContainer,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(colors.divider)
            )

            Text(
                text = items.size.toString(),
                style = NeoTextStyles.MonoSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = colors.textSecondary,
                modifier = Modifier.testTag("tools_section_count_${category.name.lowercase()}")
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { item ->
                        ToolGridTile(
                            item = item,
                            onClick = { onItemClick(item) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowItems.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolGridTile(
    item: ToolMenuItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors

    NeoCard(
        modifier = modifier.testTag("tool_item_${item.id}"),
        cornerRadius = 16.dp,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(14.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            NeoLeadingIconSquare(
                icon = item.icon,
                contentDescription = item.title,
                size = 38.dp,
                iconSize = 19.dp,
                tintColor = colors.accentContainer,
                iconColor = colors.onAccentContainer
            )
            ToolRowStatusIndicator(item = item)
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = item.title,
            style = NeoTextStyles.RowTitle.copy(fontSize = 14.sp, lineHeight = 18.sp),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = item.subtitle,
            style = NeoTextStyles.Subtitle.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
            color = colors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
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
                Surface(
                    shape = CircleShape,
                    color = AccentEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AccentEmerald.copy(alpha = 0.4f)),
                    modifier = Modifier.testTag("tool_status_${item.id}_ready")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(AccentEmerald)
                        )
                        Text(
                            text = "READY",
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = AccentEmerald,
                            maxLines = 1
                        )
                    }
                }
            }

            is OnDeviceModelState.Downloading -> {
                val pct = (state.progress * 100f).roundToInt().coerceIn(0, 100)
                Surface(
                    shape = CircleShape,
                    color = colors.accentContainer,
                    modifier = Modifier.testTag("tool_status_${item.id}_downloading")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Downloading model",
                            tint = colors.onAccentContainer,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "$pct%",
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = colors.onAccentContainer,
                            maxLines = 1
                        )
                    }
                }
            }

            is OnDeviceModelState.NotDownloaded,
            is OnDeviceModelState.Error -> {
                val badgeLabel = item.notDownloadedLabel ?: formatModelSizeMb(item.model.expectedApproxBytes)
                Surface(
                    shape = CircleShape,
                    color = colors.secondaryCard,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.testTag("tool_status_${item.id}_download")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (item.notDownloadedLabel == null) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = "Download model",
                                tint = colors.accent,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                        Text(
                            text = badgeLabel,
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 8.8.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = colors.textPrimary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    } else if (!item.staticStatus.isNullOrBlank()) {
        Surface(
            shape = CircleShape,
            color = colors.accentContainer,
            modifier = Modifier.testTag("tool_status_${item.id}_static")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(colors.accent)
                )
                Text(
                    text = item.staticStatus,
                    style = NeoTextStyles.MonoSmall.copy(
                        fontSize = 8.8.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp
                    ),
                    color = colors.onAccentContainer,
                    maxLines = 1
                )
            }
        }
    }
}

private fun formatModelSizeMb(bytes: Long): String {
    val mb = (bytes / 1_000_000.0).roundToInt().coerceAtLeast(1)
    return "$mb MB"
}
