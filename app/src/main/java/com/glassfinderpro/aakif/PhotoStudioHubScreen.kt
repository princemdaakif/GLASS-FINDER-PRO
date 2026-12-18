package com.glassfinderpro.aakif

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    val badgeIsSuccess: Boolean = false,
    val icon: ImageVector,
    val target: HubToolLaunchTarget
)

private data class StudioHubCategory(
    val id: String,
    val title: String,
    val items: List<StudioHubCardItem>
)

private sealed interface HubFeedItem {
    val stableKey: String
    val type: String

    data object Hero : HubFeedItem {
        override val stableKey: String = "hub_hero"
        override val type: String = "hero"
    }

    data class CategoryHeader(val id: String, val title: String) : HubFeedItem {
        override val stableKey: String = "cat_$id"
        override val type: String = "header"
    }

    data class ToolRow(
        val rowKey: String,
        val rowItems: List<StudioHubCardItem>,
        val maxColumns: Int
    ) : HubFeedItem {
        override val stableKey: String = rowKey
        override val type: String = "tool_row"
    }

    data object Footer : HubFeedItem {
        override val stableKey: String = "hub_footer"
        override val type: String = "footer"
    }
}

private val StudioHubCategories: List<StudioHubCategory> = listOf(
    StudioHubCategory(
        id = "passport_id",
        title = "PASSPORT & OFFICIAL ID MAKER (SHOP ESSENTIALS)",
        items = listOf(
            StudioHubCardItem(
                id = "passport_maker",
                title = "Passport Maker",
                subtitle = "35×45 mm ML Kit auto align, white BG, suit & 300 DPI",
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
                title = "Visa & Custom ID",
                subtitle = "US 51×51, Schengen, UK, UAE, PAN & custom sizes",
                badge = null,
                icon = Icons.Default.Public,
                target = HubToolLaunchTarget(AppToolId.PASSPORT_PHOTO_STUDIO, PassportStudioLaunchMode.VISA.id)
            ),
            StudioHubCardItem(
                id = "signature_kb_resizer",
                title = "Signature & Form KB",
                subtitle = "4.5×2 cm B&W ink scan strictly ≤ 20–50 KB",
                badge = null,
                icon = Icons.Default.Draw,
                target = HubToolLaunchTarget(AppToolId.PASSPORT_PHOTO_STUDIO, PassportStudioLaunchMode.SIGNATURE_KB.id)
            )
        )
    ),
    StudioHubCategory(
        id = "extend_cleanup",
        title = "AI EXTEND & BG MATCH",
        items = listOf(
            StudioHubCardItem(
                id = "ai_photo_extender",
                title = "AI Photo Extender",
                subtitle = "Auto gradient, PatchMatch texture, Blur Edge & LaMa HD",
                badge = "FIXED • SEAMLESS COLOR MATCH",
                badgeIsSuccess = true,
                icon = Icons.Default.AutoFixHigh,
                target = HubToolLaunchTarget(AppToolId.AI_PHOTO_EXTENDER)
            ),
            StudioHubCardItem(
                id = "ai_magic_eraser",
                title = "AI Magic Eraser",
                subtitle = "Remove objects & labels with LaMa, MI-GAN or PatchMatch",
                badge = null,
                icon = Icons.Default.AutoFixNormal,
                target = HubToolLaunchTarget(AppToolId.MAGIC_ERASER)
            )
        )
    ),
    StudioHubCategory(
        id = "portrait_enhance",
        title = "PORTRAIT & ENHANCEMENT",
        items = listOf(
            StudioHubCardItem(
                id = "image_upscaler",
                title = "Image Upscaler (2x/4x)",
                subtitle = "Tiled 4096px Real-ESRGAN x4v3 & crisp HD enhance",
                badge = null,
                icon = Icons.Default.HighQuality,
                target = HubToolLaunchTarget(AppToolId.IMAGE_UPSCALER)
            ),
            StudioHubCardItem(
                id = "blur_bg_cutout",
                title = "Blur BG & Cutout",
                subtitle = "Portrait ML Kit, HD Hair MODNet & Object U²-Netp",
                badge = null,
                icon = Icons.Default.BlurOn,
                target = HubToolLaunchTarget(AppToolId.BLUR_BACKGROUND)
            ),
            StudioHubCardItem(
                id = "photo_retouch",
                title = "Photo Retouch & Color",
                subtitle = "Brightness, contrast, warmth & sharpness studio tuner",
                badge = null,
                icon = Icons.Default.Tune,
                target = HubToolLaunchTarget(AppToolId.PASSPORT_PHOTO_STUDIO, PassportStudioLaunchMode.RETOUCH.id)
            )
        )
    ),
    StudioHubCategory(
        id = "print_layouts",
        title = "PRINT SHEET & LAYOUTS",
        items = listOf(
            StudioHubCardItem(
                id = "multi_print_sheet",
                title = "Multi-Photo Print Sheet",
                subtitle = "Mix customers on 4×6, 5×7 & A4 300 DPI · PDF & Print",
                badge = null,
                icon = Icons.Default.GridView,
                target = HubToolLaunchTarget(AppToolId.PASSPORT_PHOTO_STUDIO, PassportStudioLaunchMode.PRINT_SHEET.id)
            ),
            StudioHubCardItem(
                id = "bg_color_changer",
                title = "Background Color Changer",
                subtitle = "Swap portrait backdrops to white, blue or any hex",
                badge = null,
                icon = Icons.Default.Palette,
                target = HubToolLaunchTarget(AppToolId.BLUR_BACKGROUND, "color")
            )
        )
    )
)

/**
 * Ultra-snappy Category-wise Offline Photo Studio Hub (`AI PHOTO SHOP TOOLS`).
 * Uses a single LazyColumn with stable keys/contentTypes, flat M3 tonal surfaces,
 * zero heavy shadows or RenderEffects, and zero main-thread disk/ONNX I/O on entry.
 */
@Composable
fun PhotoStudioHubScreen(
    onOpenTool: (HubToolLaunchTarget) -> Unit,
    onBackClick: () -> Unit,
    showSnackbar: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val colors = NeoTheme.colors
    val haptic = LocalHapticFeedback.current

    val registryState by OfflineModelManager.registryState.collectAsStateWithLifecycle()
    var showModelManagerSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        OfflineModelManager.initOnceAsync(context)
    }

    BackHandler {
        if (showModelManagerSheet) {
            showModelManagerSheet = false
        } else {
            onBackClick()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .testTag("photo_studio_hub_screen"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // HEADER BAR
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier.testTag("hub_back_button")
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, colors.border.copy(alpha = 0.7f)),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.app_logo),
                    contentDescription = "Glass Finder logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    Text(
                        text = "AI PHOTO SHOP TOOLS",
                        style = NeoTextStyles.ScreenTitle.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleText = if (registryState.readyCount > 0) {
                        "${registryState.readyCount} AI MODEL${if (registryState.readyCount == 1) "" else "S"} READY • 100% ON-DEVICE AI"
                    } else {
                        "MULTI-MODEL READY • 100% ON-DEVICE AI"
                    }
                    Text(
                        text = subtitleText,
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 8.5.sp, letterSpacing = 0.6.sp),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    showModelManagerSheet = true
                },
                modifier = Modifier.testTag("hub_model_manager_button")
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, colors.border.copy(alpha = 0.7f)),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Offline AI Models Manager",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // RESPONSIVE SINGLE LAZYCOLUMN BODY
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.TopCenter
        ) {
            val cols = if (maxWidth >= 560.dp) 3 else 2
            val feedItems = remember(cols) {
                buildList {
                    add(HubFeedItem.Hero)
                    StudioHubCategories.forEach { cat ->
                        add(HubFeedItem.CategoryHeader(cat.id, cat.title))
                        val rowSize = when {
                            cols >= 3 && cat.items.size == 3 -> 3
                            cols >= 3 && cat.items.size == 4 -> 2
                            else -> 2
                        }
                        cat.items.chunked(rowSize).forEachIndexed { idx, chunk ->
                            add(
                                HubFeedItem.ToolRow(
                                    rowKey = "${cat.id}_row_$idx",
                                    rowItems = chunk,
                                    maxColumns = rowSize
                                )
                            )
                        }
                    }
                    add(HubFeedItem.Footer)
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .testTag("photo_studio_hub_list"),
                contentPadding = PaddingValues(top = 4.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(
                    items = feedItems,
                    key = { _, item -> item.stableKey },
                    contentType = { _, item -> item.type }
                ) { _, item ->
                    when (item) {
                        is HubFeedItem.Hero -> {
                            PassportHeroBannerCard(
                                onLaunchPassport = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenTool(
                                        HubToolLaunchTarget(
                                            AppToolId.PASSPORT_PHOTO_STUDIO,
                                            PassportStudioLaunchMode.PASSPORT.id
                                        )
                                    )
                                }
                            )
                        }

                        is HubFeedItem.CategoryHeader -> {
                            Text(
                                text = item.title,
                                style = NeoTextStyles.MonoSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.7.sp
                                ),
                                color = colors.textSecondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, start = 2.dp, end = 2.dp)
                                    .testTag("hub_category_${item.id}")
                            )
                        }

                        is HubFeedItem.ToolRow -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                item.rowItems.forEach { cardItem ->
                                    Box(modifier = Modifier.weight(1f)) {
                                        StudioHubGridCard(
                                            item = cardItem,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onOpenTool(cardItem.target)
                                            }
                                        )
                                    }
                                }
                                repeat(item.maxColumns - item.rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        is HubFeedItem.Footer -> {
                            Text(
                                text = "100% On-Device Offline AI Studio",
                                style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp),
                                color = colors.textSecondary.copy(alpha = 0.8f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp, bottom = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showModelManagerSheet) {
        OfflineModelManagerSheet(
            onDismiss = { showModelManagerSheet = false },
            showSnackbar = showSnackbar
        )
    }
}

@Composable
private fun PassportHeroBannerCard(
    onLaunchPassport: () -> Unit
) {
    val colors = NeoTheme.colors
    val accentCol = colors.accent
    val borderCol = colors.border
    val cardBgCol = colors.card

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.accentContainer,
        border = BorderStroke(1.dp, borderCol.copy(alpha = 0.85f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("passport_hero_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Custom GPU-cached vector Passport + White/Blue/Custom + 4x3 Sheet Illustration
            Box(
                modifier = Modifier
                    .width(84.dp)
                    .height(106.dp)
                    .drawWithCache {
                        onDrawBehind {
                            val w = size.width
                            val h = size.height
                            // Sheet backdrop card
                            drawRoundRect(
                                color = Color.White,
                                topLeft = Offset.Zero,
                                size = Size(w, h),
                                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                            )
                            drawRoundRect(
                                color = borderCol.copy(alpha = 0.45f),
                                topLeft = Offset.Zero,
                                size = Size(w, h),
                                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                                style = Stroke(width = 1.2.dp.toPx())
                            )
                            // Color chip dots (White / Studio Blue / Accent)
                            val dotR = 4.2.dp.toPx()
                            val dotY = 10.dp.toPx()
                            drawCircle(Color(0xFFF3F4F6), radius = dotR, center = Offset(14.dp.toPx(), dotY))
                            drawCircle(borderCol.copy(alpha = 0.5f), radius = dotR, center = Offset(14.dp.toPx(), dotY), style = Stroke(1.dp.toPx()))
                            drawCircle(Color(0xFF2563EB), radius = dotR, center = Offset(26.dp.toPx(), dotY))
                            drawCircle(accentCol, radius = dotR, center = Offset(38.dp.toPx(), dotY))

                            // Portrait card frame
                            val pLeft = 10.dp.toPx()
                            val pTop = 19.dp.toPx()
                            val pW = w - 20.dp.toPx()
                            val pH = 44.dp.toPx()
                            drawRoundRect(
                                color = Color(0xFFDBEAFE),
                                topLeft = Offset(pLeft, pTop),
                                size = Size(pW, pH),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                            // Silhouette head & shoulders
                            val cx = pLeft + pW * 0.5f
                            drawCircle(
                                color = Color(0xFF1E3A8A),
                                radius = 7.5.dp.toPx(),
                                center = Offset(cx, pTop + 15.dp.toPx())
                            )
                            drawRoundRect(
                                color = Color(0xFF1E293B),
                                topLeft = Offset(cx - 14.dp.toPx(), pTop + 26.dp.toPx()),
                                size = Size(28.dp.toPx(), 16.dp.toPx()),
                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                            )

                            // 4x3 Mini Print Grid at bottom
                            val gTop = pTop + pH + 7.dp.toPx()
                            val cellW = (pW - 9.dp.toPx()) / 4f
                            val cellH = 9.dp.toPx()
                            for (row in 0 until 3) {
                                for (col in 0 until 4) {
                                    drawRoundRect(
                                        color = if ((row + col) % 2 == 0) Color(0xFFCBD5E1) else Color(0xFF93C5FD),
                                        topLeft = Offset(
                                            pLeft + col * (cellW + 3.dp.toPx()),
                                            gTop + row * (cellH + 3.dp.toPx())
                                        ),
                                        size = Size(cellW, cellH),
                                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                    )
                                }
                            }
                        }
                    }
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colors.accent
                ) {
                    Text(
                        text = "NEW • SHOP FAVORITE",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                        color = colors.onAccent,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }

                Text(
                    text = "PASSPORT SIZE PHOTO GENERATOR",
                    style = NeoTextStyles.ScreenTitle.copy(fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 19.sp),
                    color = colors.onAccentContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "Auto face align, BG swap, formal suits, ≤50 KB form compression & 300 DPI A4/4×6 sheets.",
                    style = NeoTextStyles.Subtitle.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
                    color = colors.onAccentContainer.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Button(
                    onClick = onLaunchPassport,
                    shape = RoundedCornerShape(11.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("hub_open_passport_hero_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Badge,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Launch Passport Maker",
                        style = NeoTextStyles.Button.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioHubGridCard(
    item: StudioHubCardItem,
    onClick: () -> Unit
) {
    val colors = NeoTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.72f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 118.dp)
            .testTag("hub_tool_${item.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.accentContainer,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.title,
                            tint = colors.onAccentContainer,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Open ${item.title}",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                item.badge?.let { b ->
                    val badgeBg = if (item.badgeIsSuccess) Color(0xFF10B981).copy(alpha = 0.16f) else colors.accent
                    val badgeFg = if (item.badgeIsSuccess) Color(0xFF10B981) else colors.onAccent
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = badgeBg
                    ) {
                        Text(
                            text = b,
                            style = NeoTextStyles.MonoSmall.copy(fontSize = 7.5.sp, fontWeight = FontWeight.Bold),
                            color = badgeFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                        )
                    }
                }
                Text(
                    text = item.title,
                    style = NeoTextStyles.RowTitle.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold, lineHeight = 16.sp),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    style = NeoTextStyles.Subtitle.copy(fontSize = 11.sp, lineHeight = 14.sp),
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
