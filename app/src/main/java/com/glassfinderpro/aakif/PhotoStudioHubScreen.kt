package com.glassfinderpro.aakif

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glassfinderpro.aakif.ui.*
import com.glassfinderpro.aakif.ui.theme.*

data class HubToolLaunchTarget(
    val toolId: AppToolId,
    val launchArg: String? = null
)

private data class StudioHubCardItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String?,
    val icon: ImageVector,
    val target: HubToolLaunchTarget
)

private data class StudioHubCategory(
    val id: String,
    val title: String,
    val items: List<StudioHubCardItem>
)

private val StudioHubCategories: List<StudioHubCategory> = listOf(
    StudioHubCategory(
        id = "passport_id",
        title = "Passport & Official ID",
        items = listOf(
            StudioHubCardItem(
                id = "passport_maker",
                title = "Passport Maker",
                subtitle = "35×45 mm · ML Kit auto align, white BG, suit & 300 DPI",
                badge = "MOST USED",
                icon = Icons.Default.Badge,
                target = HubToolLaunchTarget(AppToolId.PASSPORT_PHOTO_STUDIO, PassportStudioLaunchMode.PASSPORT.id)
            ),
            StudioHubCardItem(
                id = "stamp_creator",
                title = "Stamp Photo Creator",
                subtitle = "20×25 mm & 25×35 mm stamp sheets @ 300 DPI",
                badge = null,
                icon = Icons.Default.Portrait,
                target = HubToolLaunchTarget(AppToolId.PASSPORT_PHOTO_STUDIO, PassportStudioLaunchMode.STAMP.id)
            ),
            StudioHubCardItem(
                id = "visa_custom_id",
                title = "Visa & Custom ID Presets",
                subtitle = "US 51×51, Schengen, UK, UAE, PAN NSDL & custom mm/cm/in/px",
                badge = null,
                icon = Icons.Default.Public,
                target = HubToolLaunchTarget(AppToolId.PASSPORT_PHOTO_STUDIO, PassportStudioLaunchMode.VISA.id)
            ),
            StudioHubCardItem(
                id = "signature_kb_resizer",
                title = "Signature & Form KB Resizer",
                subtitle = "4.5×2 cm B&W crisp ink scan compressed strictly ≤ 20–50 KB",
                badge = null,
                icon = Icons.Default.Draw,
                target = HubToolLaunchTarget(AppToolId.PASSPORT_PHOTO_STUDIO, PassportStudioLaunchMode.SIGNATURE_KB.id)
            )
        )
    ),
    StudioHubCategory(
        id = "extend_cleanup",
        title = "AI Extend & Cleanup",
        items = listOf(
            StudioHubCardItem(
                id = "ai_photo_extender",
                title = "AI Photo Extender",
                subtitle = "Auto color/gradient match, Blur Edge, eyedropper & AI Scene",
                badge = "FIXED",
                icon = Icons.Default.AutoFixHigh,
                target = HubToolLaunchTarget(AppToolId.AI_PHOTO_EXTENDER)
            ),
            StudioHubCardItem(
                id = "ai_magic_eraser",
                title = "AI Magic Eraser",
                subtitle = "Remove dust, wires & labels with AI Erase or Smart Patch",
                badge = null,
                icon = Icons.Default.AutoFixNormal,
                target = HubToolLaunchTarget(AppToolId.MAGIC_ERASER)
            )
        )
    ),
    StudioHubCategory(
        id = "portrait_enhance",
        title = "Portrait & Enhancement",
        items = listOf(
            StudioHubCardItem(
                id = "image_upscaler",
                title = "Image Upscaler (2x/4x)",
                subtitle = "Tiled 4096px Real-ESRGAN with Sharpness, Denoise & 300 DPI",
                badge = null,
                icon = Icons.Default.HighQuality,
                target = HubToolLaunchTarget(AppToolId.IMAGE_UPSCALER)
            ),
            StudioHubCardItem(
                id = "blur_bg_cutout",
                title = "Blur Background & Cutout",
                subtitle = "Instant ML Kit selfie cutout, bokeh blur, PNG & shadows",
                badge = null,
                icon = Icons.Default.BlurOn,
                target = HubToolLaunchTarget(AppToolId.BLUR_BACKGROUND)
            ),
            StudioHubCardItem(
                id = "photo_retouch",
                title = "Photo Retouch & Color Fix",
                subtitle = "Brightness, contrast, warmth & sharpness studio tuner",
                badge = null,
                icon = Icons.Default.Tune,
                target = HubToolLaunchTarget(AppToolId.PASSPORT_PHOTO_STUDIO, PassportStudioLaunchMode.RETOUCH.id)
            )
        )
    ),
    StudioHubCategory(
        id = "print_layouts",
        title = "Print Sheet & Layouts",
        items = listOf(
            StudioHubCardItem(
                id = "multi_print_sheet",
                title = "Multi-Photo Print Sheet",
                subtitle = "Mix multiple customers on 4×6, 5×7 & A4 300 DPI · PDF & Print",
                badge = null,
                icon = Icons.Default.GridView,
                target = HubToolLaunchTarget(AppToolId.PASSPORT_PHOTO_STUDIO, PassportStudioLaunchMode.PRINT_SHEET.id)
            ),
            StudioHubCardItem(
                id = "bg_color_changer",
                title = "Background Color Changer",
                subtitle = "Swap portrait backgrounds to white, studio blue or any color",
                badge = null,
                icon = Icons.Default.Palette,
                target = HubToolLaunchTarget(AppToolId.BLUR_BACKGROUND, "color")
            )
        )
    )
)

/**
 * Category-wise Offline Photo Studio Hub landing screen in Neo-Brutalist style.
 */
@Composable
fun PhotoStudioHubScreen(
    onOpenTool: (HubToolLaunchTarget) -> Unit,
    onBackClick: () -> Unit
) {
    val colors = NeoTheme.colors
    val haptic = LocalHapticFeedback.current

    BackHandler {
        onBackClick()
    }

    NeoGrainBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .testTag("photo_studio_hub_screen"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // HEADER
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                NeoIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBackClick,
                    size = 40.dp,
                    iconSize = 19.dp,
                    modifier = Modifier.testTag("hub_back_button")
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "PHOTO STUDIO HUB",
                        style = NeoTextStyles.ScreenTitle.copy(fontSize = 16.5.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "100% OFFLINE · PICTURES/GLASSFINDERSTUDIO",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 9.sp, letterSpacing = 0.8.sp),
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.size(40.dp))
            }

            // SCROLLABLE HUB BODY
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .widthIn(max = 620.dp)
                    .align(Alignment.CenterHorizontally)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // FEATURED HERO CARD
                NeoCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("passport_hero_card"),
                    cornerRadius = 22.dp,
                    backgroundColor = colors.accentContainer,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NeoStickerLabel(
                            text = "FEATURED SHOP WORKFLOW",
                            rotationDegrees = -1.5f,
                            backgroundColor = colors.accent,
                            textColor = colors.onAccent
                        )
                        NeoStickerLabel(
                            text = "300 DPI + PDF",
                            rotationDegrees = 1.5f,
                            backgroundColor = colors.card,
                            textColor = colors.textPrimary
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Passport Size Photo Generator",
                        style = NeoTextStyles.ScreenTitle.copy(fontSize = 19.sp),
                        color = colors.onAccentContainer
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Auto face align, instant BG swap, formal suits, PAN/Signature ≤ 50 KB compressor & multi-customer 4×6 / A4 print sheets.",
                        style = NeoTextStyles.Subtitle.copy(fontSize = 12.5.sp),
                        color = colors.onAccentContainer.copy(alpha = 0.86f)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    NeoPrimaryButton(
                        text = "Open Passport Studio",
                        leadingIcon = Icons.Default.Badge,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenTool(
                                HubToolLaunchTarget(
                                    AppToolId.PASSPORT_PHOTO_STUDIO,
                                    PassportStudioLaunchMode.PASSPORT.id
                                )
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hub_open_passport_hero_button")
                    )
                }

                // 4 CATEGORIES
                StudioHubCategories.forEach { category ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hub_category_${category.id}"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = category.title.uppercase(),
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.7.sp
                            ),
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            category.items.forEach { item ->
                                StudioHubToolCard(
                                    item = item,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenTool(item.target)
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun StudioHubToolCard(
    item: StudioHubCardItem,
    onClick: () -> Unit
) {
    val colors = NeoTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = colors.card,
        border = BorderStroke(1.5.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .testTag("hub_tool_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NeoLeadingIconSquare(
                icon = item.icon,
                contentDescription = item.title,
                size = 42.dp,
                iconSize = 20.dp,
                tintColor = colors.secondaryCard,
                iconColor = colors.textPrimary
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.title,
                        style = NeoTextStyles.RowTitle.copy(fontSize = 14.5.sp, fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    item.badge?.let { b ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = colors.accent,
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Text(
                                text = b,
                                style = NeoTextStyles.MonoSmall.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                                color = colors.onAccent,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = item.subtitle,
                    style = NeoTextStyles.Subtitle.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Open ${item.title}",
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
