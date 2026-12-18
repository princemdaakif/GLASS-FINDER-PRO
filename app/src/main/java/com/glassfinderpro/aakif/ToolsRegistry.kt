package com.glassfinderpro.aakif

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glassfinderpro.aakif.ui.NeoDivider
import com.glassfinderpro.aakif.ui.NeoIconButton
import com.glassfinderpro.aakif.ui.NeoLeadingIconSquare
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.performConfiguredHaptic
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Full-screen tool identifiers hosted by MainActivity.
 */
enum class AppToolId {
    PHOTO_STUDIO_HUB,
    PASSPORT_PHOTO_STUDIO,
    AI_PHOTO_EXTENDER,
    MAGIC_ERASER,
    BLUR_BACKGROUND,
    IMAGE_UPSCALER
}

/**
 * Clean categories displayed in the Toolkit sheet.
 */
enum class ToolCategory(val label: String) {
    PHOTO("Photo"),
    APP("App")
}

/**
 * Navigation or screen action triggered when tapping a ready tool row.
 */
sealed class ToolAction {
    data object OpenSettings : ToolAction()
    data class OpenToolScreen(
        val toolId: AppToolId,
        val launchArg: String? = null
    ) : ToolAction()
}

data class ToolMenuItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val category: ToolCategory,
    val action: ToolAction,
    val model: OnDeviceAiModel? = null
)

object AppToolsRegistry {
    val items: List<ToolMenuItem> = listOf(
        // Photo
        ToolMenuItem(
            id = "photo_studio_hub",
            title = "Photo Studio Hub",
            subtitle = "Passport, IDs, print sheets & tools",
            icon = Icons.Default.PhotoLibrary,
            category = ToolCategory.PHOTO,
            action = ToolAction.OpenToolScreen(AppToolId.PHOTO_STUDIO_HUB),
            model = null
        ),
        ToolMenuItem(
            id = "passport_photo_studio",
            title = "Passport Photo Studio",
            subtitle = "35×45 mm, BG swap, suits & print sheets",
            icon = Icons.Default.Badge,
            category = ToolCategory.PHOTO,
            action = ToolAction.OpenToolScreen(AppToolId.PASSPORT_PHOTO_STUDIO),
            model = null
        ),
        ToolMenuItem(
            id = "ai_photo_extender",
            title = "AI Photo Extender",
            subtitle = "Extend and resize photo edges",
            icon = Icons.Default.AutoFixHigh,
            category = ToolCategory.PHOTO,
            action = ToolAction.OpenToolScreen(AppToolId.AI_PHOTO_EXTENDER),
            model = OnDeviceAiModel.MIGAN_EXTENDER
        ),
        ToolMenuItem(
            id = "ai_magic_eraser",
            title = "AI Magic Eraser",
            subtitle = "Remove dust, labels & objects",
            icon = Icons.Default.AutoFixNormal,
            category = ToolCategory.PHOTO,
            action = ToolAction.OpenToolScreen(AppToolId.MAGIC_ERASER),
            model = OnDeviceAiModel.MIGAN_EXTENDER
        ),
        ToolMenuItem(
            id = "blur_background",
            title = "Blur Background",
            subtitle = "Portrait blur & subject cutouts",
            icon = Icons.Default.BlurOn,
            category = ToolCategory.PHOTO,
            action = ToolAction.OpenToolScreen(AppToolId.BLUR_BACKGROUND),
            model = OnDeviceAiModel.MODNET_PERSON
        ),
        ToolMenuItem(
            id = "image_upscaler",
            title = "Image Upscaler",
            subtitle = "Sharpen photos 2x or 4x",
            icon = Icons.Default.HighQuality,
            category = ToolCategory.PHOTO,
            action = ToolAction.OpenToolScreen(AppToolId.IMAGE_UPSCALER),
            model = OnDeviceAiModel.REALESRGAN_X4
        ),
        // App
        ToolMenuItem(
            id = "settings",
            title = "Settings",
            subtitle = "Themes, updates & backup",
            icon = Icons.Default.Settings,
            category = ToolCategory.APP,
            action = ToolAction.OpenSettings,
            model = null
        )
    )
}

/**
 * Simplified Material 3 Toolkit Bottom Sheet:
 * - Clean header ("Toolkit" + close button)
 * - Grouped compact rows under Scan, Photo, App
 * - One-tap background downloads with inline progress/cancel/retry and >50 MB mobile-data warning
 * - Re-verifies saved model files on every open so downloaded tools open immediately offline
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsMenuDialog(
    onActionSelected: (ToolAction) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = NeoTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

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
        ToolkitSheetContent(
            onActionSelected = onActionSelected,
            onCloseClick = {
                scope.launch { sheetState.hide() }.invokeOnCompletion {
                    if (!sheetState.isVisible) {
                        onDismiss()
                    }
                }
            },
            modifier = Modifier.navigationBarsPadding()
        )
    }
}

@Composable
internal fun ToolkitSheetContent(
    onActionSelected: (ToolAction) -> Unit,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current

    // Always re-check saved files & active WorkManager jobs when Toolkit opens
    LaunchedEffect(Unit) {
        OnDeviceAiModelManager.refreshAllStatusesAsync(context)
    }

    var mobileDataWarningTarget by remember { mutableStateOf<ToolMenuItem?>(null) }

    val groupedCategories = remember {
        val groupedMap = AppToolsRegistry.items.groupBy { it.category }
        ToolCategory.entries.mapNotNull { cat ->
            groupedMap[cat]?.takeIf { it.isNotEmpty() }?.let { cat to it }
        }
    }

    fun requestModelDownload(item: ToolMenuItem) {
        val model = item.model ?: return
        if (model.requiresMobileDataWarning && NetworkMonitor.isOnMobileData(context)) {
            mobileDataWarningTarget = item
        } else {
            OnDeviceAiModelManager.startBackgroundDownload(context, model)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("tools_bottom_sheet")
    ) {
        // Clean compact header: Title "Toolkit" + Close button only
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Toolkit",
                style = NeoTextStyles.ScreenTitle.copy(
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("toolkit_sheet_title")
            )

            NeoIconButton(
                icon = Icons.Default.Close,
                contentDescription = "Close toolkit",
                onClick = {
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    onCloseClick()
                },
                size = 40.dp,
                iconSize = 20.dp,
                backgroundColor = colors.secondaryCard,
                cornerRadius = 11.dp,
                modifier = Modifier.testTag("tools_sheet_close_button")
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        NeoDivider(modifier = Modifier.padding(horizontal = 18.dp))

        // Scrollable compact categorized list
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp)
                .testTag("toolkit_sheet_scroll"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            groupedCategories.forEach { (category, sectionItems) ->
                ToolkitCategorySection(
                    category = category,
                    items = sectionItems,
                    onOpenTool = { item ->
                        item.model?.let { model ->
                            OnDeviceAiModelManager.warmupSessionInBackground(context, model)
                        }
                        onActionSelected(item.action)
                    },
                    onDownloadClick = { item ->
                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                        requestModelDownload(item)
                    },
                    onCancelDownload = { model ->
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        OnDeviceAiModelManager.cancelDownload(model, context)
                    }
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    mobileDataWarningTarget?.let { targetItem ->
        val model = targetItem.model
        if (model != null) {
            val sizeLabel = formatModelSizeMb(model.expectedApproxBytes)
            AlertDialog(
                onDismissRequest = { mobileDataWarningTarget = null },
                containerColor = colors.card,
                titleContentColor = colors.textPrimary,
                textContentColor = colors.textSecondary,
                modifier = Modifier.testTag("mobile_data_warning_dialog"),
                title = {
                    Text(
                        text = "Download on mobile data?",
                        style = NeoTextStyles.RowTitle.copy(fontSize = 17.sp),
                        color = colors.textPrimary
                    )
                },
                text = {
                    Text(
                        text = "${targetItem.title} needs a $sizeLabel file. Continue downloading over mobile data?",
                        style = NeoTextStyles.Body.copy(fontSize = 14.sp),
                        color = colors.textSecondary
                    )
                },
                dismissButton = {
                    TextButton(
                        onClick = { mobileDataWarningTarget = null },
                        modifier = Modifier.testTag("mobile_data_warning_cancel")
                    ) {
                        Text(
                            text = "Cancel",
                            color = colors.textSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            mobileDataWarningTarget = null
                            OnDeviceAiModelManager.startBackgroundDownload(context, model)
                        },
                        modifier = Modifier.testTag("mobile_data_warning_confirm")
                    ) {
                        Text(
                            text = "Download",
                            color = colors.accent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun ToolkitCategorySection(
    category: ToolCategory,
    items: List<ToolMenuItem>,
    onOpenTool: (ToolMenuItem) -> Unit,
    onDownloadClick: (ToolMenuItem) -> Unit,
    onCancelDownload: (OnDeviceAiModel) -> Unit
) {
    val colors = NeoTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tools_section_${category.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = category.label,
            style = NeoTextStyles.MonoSmall.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.4.sp
            ),
            color = colors.textSecondary,
            maxLines = 1,
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .testTag("tools_section_header_${category.name.lowercase()}")
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = colors.card,
            border = BorderStroke(1.dp, colors.border)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                items.forEachIndexed { index, item ->
                    ToolkitCompactRow(
                        item = item,
                        onOpenTool = { onOpenTool(item) },
                        onDownloadClick = { onDownloadClick(item) },
                        onCancelDownload = {
                            item.model?.let(onCancelDownload)
                        }
                    )
                    if (index < items.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = colors.border.copy(alpha = 0.55f),
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolkitCompactRow(
    item: ToolMenuItem,
    onOpenTool: () -> Unit,
    onDownloadClick: () -> Unit,
    onCancelDownload: () -> Unit
) {
    val colors = NeoTheme.colors
    val modelState: OnDeviceModelState? = if (item.model != null) {
        OnDeviceAiModelManager.observeState(item.model).collectAsStateWithLifecycle().value
    } else {
        null
    }

    val isToolReady = item.model == null || modelState is OnDeviceModelState.Ready

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clickable {
                when {
                    isToolReady -> onOpenTool()
                    modelState is OnDeviceModelState.Downloading -> Unit
                    else -> onDownloadClick()
                }
            }
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag("tool_item_${item.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        NeoLeadingIconSquare(
            icon = item.icon,
            contentDescription = item.title,
            size = 38.dp,
            iconSize = 19.dp,
            tintColor = colors.accentContainer,
            iconColor = colors.onAccentContainer
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = item.title,
                style = NeoTextStyles.RowTitle.copy(
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 18.sp
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.subtitle,
                style = NeoTextStyles.Subtitle.copy(
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                ),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (item.model != null && modelState != null && modelState !is OnDeviceModelState.Ready) {
            ToolkitModelActionButton(
                itemId = item.id,
                model = item.model,
                state = modelState,
                onDownloadClick = onDownloadClick,
                onCancelClick = onCancelDownload
            )
        }
    }
}

@Composable
private fun ToolkitModelActionButton(
    itemId: String,
    model: OnDeviceAiModel,
    state: OnDeviceModelState,
    onDownloadClick: () -> Unit,
    onCancelClick: () -> Unit
) {
    val colors = NeoTheme.colors

    when (state) {
        is OnDeviceModelState.NotDownloaded -> {
            val sizeText = formatModelSizeMb(model.expectedApproxBytes)
            Surface(
                onClick = onDownloadClick,
                shape = RoundedCornerShape(10.dp),
                color = colors.accentContainer,
                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .height(34.dp)
                    .testTag("tool_download_button_$itemId")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Download $sizeText",
                        tint = colors.onAccentContainer,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = sizeText,
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.onAccentContainer,
                        maxLines = 1
                    )
                }
            }
        }

        is OnDeviceModelState.Downloading -> {
            val pct = (state.progress * 100f).roundToInt().coerceIn(0, 100)
            Surface(
                onClick = onCancelClick,
                shape = RoundedCornerShape(10.dp),
                color = colors.secondaryCard,
                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
                modifier = Modifier
                    .height(34.dp)
                    .testTag("tool_download_progress_$itemId")
            ) {
                Row(
                    modifier = Modifier.padding(start = 9.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CircularProgressIndicator(
                        progress = { state.progress.coerceIn(0.05f, 1f) },
                        modifier = Modifier.size(14.dp),
                        color = colors.accent,
                        trackColor = colors.border,
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "$pct%",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary,
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .testTag("tool_download_cancel_$itemId"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cancel download",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        is OnDeviceModelState.Error -> {
            Surface(
                onClick = onDownloadClick,
                shape = RoundedCornerShape(10.dp),
                color = colors.error.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.45f)),
                modifier = Modifier
                    .height(34.dp)
                    .testTag("tool_download_retry_$itemId")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Retry download",
                        tint = colors.error,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Retry",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.error,
                        maxLines = 1
                    )
                }
            }
        }

        is OnDeviceModelState.Ready -> Unit
    }
}

private fun formatModelSizeMb(bytes: Long): String {
    val mb = (bytes / 1_000_000.0).roundToInt().coerceAtLeast(1)
    return "$mb MB"
}
