package com.glassfinderpro.aakif

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhonelinkSetup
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
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.performConfiguredHaptic
import kotlinx.coroutines.launch

/**
 * Full-screen tool identifiers hosted by MainActivity.
 * Kept stable across Batch 1 & Batch 2 so navigation remains type-safe.
 */
enum class AppToolId {
    PHOTO_STUDIO_HUB,
    DISPLAY_COMBO,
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
            subtitle = "Open photo • Passport, AI, Retouch & Print in one editor",
            icon = Icons.Default.AutoFixHigh,
            category = ToolCategory.PHOTO,
            action = ToolAction.OpenToolScreen(AppToolId.PHOTO_STUDIO_HUB),
            model = null
        ),
        ToolMenuItem(
            id = "display_combo",
            title = "AI Display Combo",
            subtitle = "Auto AI Mode lookup • Cross-compatible LCD/OLED list",
            icon = Icons.Default.PhonelinkSetup,
            category = ToolCategory.PHOTO,
            action = ToolAction.OpenToolScreen(AppToolId.DISPLAY_COMBO),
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
 * Clean Single-Entry Toolkit Bottom Sheet (`Glass Finder by AAKIF`):
 * - Title "Toolkit" + Close button
 * - Photo section: ONLY ONE prominent "AI Photo Shop Tools" card (no outside shortcuts)
 * - App section: Settings unchanged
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Toolkit",
                style = TextStyle(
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
            // PHOTO SECTION — Single unified entry card only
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
                            .padding(horizontal = 14.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.app_logo),
                            contentDescription = "AI Photo Shop Tools",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "AI Photo Shop Tools",
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.sp
                                ),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Open photo • Passport, AI, Retouch & Print in one editor",
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.sp,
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

                // AI Display Combo — directly after AI Photo Shop Tools
                Surface(
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                        onActionSelected(ToolAction.OpenToolScreen(AppToolId.DISPLAY_COMBO))
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tool_item_display_combo")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        NeoLeadingIconSquare(
                            icon = Icons.Default.PhonelinkSetup,
                            contentDescription = "AI Display Combo",
                            size = 44.dp,
                            iconSize = 22.dp,
                            tintColor = colors.accent.copy(alpha = 0.14f),
                            iconColor = colors.accent
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "AI Display Combo",
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.sp
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = colors.accent.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "AUTO",
                                        style = TextStyle(
                                            fontFamily = FontFamily.SansSerif,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.sp
                                        ),
                                        color = colors.accent,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Auto AI Mode lookup • Cross-compatible LCD/OLED list",
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.sp,
                                    letterSpacing = 0.sp
                                ),
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Open AI Display Combo",
                            tint = colors.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // APP SECTION — Settings unchanged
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
