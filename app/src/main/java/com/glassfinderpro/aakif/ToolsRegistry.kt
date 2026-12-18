package com.glassfinderpro.aakif

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassfinderpro.aakif.ui.NeoDivider
import com.glassfinderpro.aakif.ui.NeoIconButton
import com.glassfinderpro.aakif.ui.NeoLeadingIconSquare
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.performConfiguredHaptic
import kotlinx.coroutines.launch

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
 * Navigation or screen action triggered when tapping a tool entry.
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
        ToolMenuItem(
            id = "photo_studio_hub",
            title = "AI Photo Shop Tools",
            subtitle = "Passport, IDs, Extender, Eraser, Upscaler & Print Sheets",
            icon = Icons.Default.AutoFixHigh,
            category = ToolCategory.PHOTO,
            action = ToolAction.OpenToolScreen(AppToolId.PHOTO_STUDIO_HUB),
            model = null
        ),
        ToolMenuItem(
            id = "passport_maker",
            title = "Passport Maker",
            subtitle = "35×45 mm, BG swap & 4×6 / A4 sheets",
            icon = Icons.Default.Badge,
            category = ToolCategory.PHOTO,
            action = ToolAction.OpenToolScreen(
                toolId = AppToolId.PASSPORT_PHOTO_STUDIO,
                launchArg = PassportStudioLaunchMode.PASSPORT.id
            ),
            model = null
        ),
        ToolMenuItem(
            id = "ai_photo_extender",
            title = "AI Photo Extender",
            subtitle = "Extend and resize photo edges",
            icon = Icons.Default.AutoFixHigh,
            category = ToolCategory.PHOTO,
            action = ToolAction.OpenToolScreen(AppToolId.AI_PHOTO_EXTENDER),
            model = null
        ),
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
 * Clean Material 3 Toolkit Bottom Sheet matching PhotoStudioHubScreen:
 * - Title "Toolkit" + Close button
 * - Photo section: One prominent "AI Photo Shop Tools" card + "Passport Maker" & "AI Photo Extender" shortcut chips
 * - App section: Settings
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
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("tools_bottom_sheet")
    ) {
        // Header: Title "Toolkit" + Close button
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
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.sp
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp)
                .testTag("toolkit_sheet_scroll"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // PHOTO SECTION (Hub Hero Card + 2 Quick Shortcut Chips)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tools_section_photo"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = ToolCategory.PHOTO.label,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.sp
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .testTag("tools_section_header_photo")
                )

                // Prominent AI Photo Shop Tools Card opening PhotoStudioHubScreen
                Surface(
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                        onActionSelected(ToolAction.OpenToolScreen(AppToolId.PHOTO_STUDIO_HUB))
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tool_item_photo_studio_hub")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.app_logo),
                            contentDescription = "AI Photo Shop Tools",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(11.dp))
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "AI Photo Shop Tools",
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.sp
                                ),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Passport, IDs, Extender, Eraser, Upscaler & Print Sheets",
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    letterSpacing = 0.sp
                                ),
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Open AI Photo Shop Tools",
                            tint = colors.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Quick Shortcut Chips: Passport Maker & AI Photo Extender
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ToolkitShortcutChip(
                        label = "Passport Maker",
                        icon = Icons.Default.Badge,
                        onClick = {
                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                            onActionSelected(
                                ToolAction.OpenToolScreen(
                                    toolId = AppToolId.PASSPORT_PHOTO_STUDIO,
                                    launchArg = PassportStudioLaunchMode.PASSPORT.id
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tool_shortcut_passport_maker")
                    )

                    ToolkitShortcutChip(
                        label = "AI Photo Extender",
                        icon = Icons.Default.AutoFixHigh,
                        onClick = {
                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                            onActionSelected(ToolAction.OpenToolScreen(AppToolId.AI_PHOTO_EXTENDER))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tool_shortcut_ai_photo_extender")
                    )
                }
            }

            // APP SECTION (Settings)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tools_section_app"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = ToolCategory.APP.label,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.sp
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .testTag("tools_section_header_app")
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .clickable {
                                performConfiguredHaptic(view, uiConfig.hapticStrength)
                                onActionSelected(ToolAction.OpenSettings)
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag("tool_item_settings"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        NeoLeadingIconSquare(
                            icon = Icons.Default.Settings,
                            contentDescription = "Settings",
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
                                text = "Settings",
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 18.sp,
                                    letterSpacing = 0.sp
                                ),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Themes, updates & backup",
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    letterSpacing = 0.sp
                                ),
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ToolkitShortcutChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = colors.card,
        contentColor = colors.textPrimary,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.sp
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
