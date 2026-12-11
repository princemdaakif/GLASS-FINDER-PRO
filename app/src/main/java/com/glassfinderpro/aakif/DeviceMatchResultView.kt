package com.glassfinderpro.aakif

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.glassfinderpro.aakif.ui.NeoCard
import com.glassfinderpro.aakif.ui.NeoDivider
import com.glassfinderpro.aakif.ui.NeoIconButton
import com.glassfinderpro.aakif.ui.NeoSecondaryButton
import com.glassfinderpro.aakif.ui.theme.AccentEmerald
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.performConfiguredHaptic
import java.util.Locale

enum class DeviceResultViewMode {
    PHOTO_GRID,
    COMPACT_LIST
}

/**
 * Top Hero Device Spec Card:
 * - Left: 96.dp x 134.dp rounded phone photo (tapping opens full-screen ImageLightboxDialog)
 * - Right: Searched query chip, Master Model badge, screen size pill, 4-column precision metrics,
 *   summary pills (Tempered Glass, Brands, Models), and Grid/List/Copy/WhatsApp view switchers.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HeroDeviceSpecCard(
    response: AiCompatibilityResponse,
    viewMode: DeviceResultViewMode,
    onViewModeChange: (DeviceResultViewMode) -> Unit,
    onCopyList: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onShareSystem: () -> Unit,
    onOpenLightbox: (imageUrl: String, title: String, subtitle: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val radius = uiConfig.cornerRadiusDp.coerceIn(12, 22).dp

    val spec = response.heroSpec
    val displayTitle = spec?.model?.ifBlank { response.normalizedQuery } ?: response.normalizedQuery
    val heroImageUrl = spec?.imageUrl?.ifBlank { response.masterImageUrl } ?: response.masterImageUrl
    val totalModels = response.matchedItems.size.coerceAtLeast(1)
    val distinctBrands = response.matchedItems.map { it.brand.lowercase(Locale.ROOT) }.distinct().size.coerceAtLeast(1)

    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("hero_device_spec_card"),
        cornerRadius = radius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Left: 96.dp x 134.dp Phone Photo Container
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .size(width = 96.dp, height = 134.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = heroImageUrl.isNotBlank()) {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        onOpenLightbox(
                            heroImageUrl,
                            displayTitle,
                            spec?.formattedDimensionsBadge().orEmpty()
                        )
                    }
                    .testTag("hero_device_photo")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    PhoneThumbnailImage(
                        imageUrl = heroImageUrl,
                        contentDescription = displayTitle,
                        iconSize = 36.dp
                    )
                }
            }

            // Right: Model Identity + Badges + Specs
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Searched query chip
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.accent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = displayTitle.uppercase(Locale.ROOT),
                        style = NeoTextStyles.CardTitle.copy(
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }

                // Master Model & Screen Size pills
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (response.masterModelName.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = AccentEmerald.copy(alpha = 0.14f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = AccentEmerald,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "Master: ${response.masterModelName}",
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = AccentEmerald,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    val sizeTag = response.specSummary?.takeIf { it.isNotBlank() }
                        ?: spec?.let {
                            val shape = if (it.isCurved) "Curved" else "Flat"
                            if (it.displayInches > 4.0) "${it.displayInches}\" $shape" else shape
                        }
                    if (!sizeTag.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = colors.secondaryCard,
                            border = BorderStroke(0.8.dp, colors.border)
                        ) {
                            Text(
                                text = sizeTag,
                                style = NeoTextStyles.MonoSmall.copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.textPrimary,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Summary Pills: Tempered Glass, N Brands, N Models
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    MetaMiniPill("Tempered Glass")
                    MetaMiniPill("$distinctBrands Brand${if (distinctBrands == 1) "" else "s"}")
                    MetaMiniPill("$totalModels Model${if (totalModels == 1) "" else "s"}")
                }
            }
        }

        // 4-Column Precision Metrics Row (Height, Width, Screen Area, Body to Screen)
        if (spec != null && (spec.hasValidDimensions() || spec.screenAreaCm2 > 0.0 || spec.bodyToScreenPct > 0.0)) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.secondaryCard, RoundedCornerShape(12.dp))
                    .padding(horizontal = 8.dp, vertical = 9.dp)
                    .testTag("hero_metrics_strip"),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricColumn(
                    label = "HEIGHT",
                    value = if (spec.heightMm > 0) String.format(Locale.US, "%.1fmm", spec.heightMm) else "—",
                    modifier = Modifier.weight(1f)
                )
                MetricColumn(
                    label = "WIDTH",
                    value = if (spec.widthMm > 0) String.format(Locale.US, "%.1fmm", spec.widthMm) else "—",
                    modifier = Modifier.weight(1f)
                )
                MetricColumn(
                    label = "AREA",
                    value = if (spec.screenAreaCm2 > 0) String.format(Locale.US, "%.1fcm²", spec.screenAreaCm2) else "—",
                    modifier = Modifier.weight(1f)
                )
                MetricColumn(
                    label = "SCREEN",
                    value = if (spec.bodyToScreenPct > 0) String.format(Locale.US, "%.1f%%", spec.bodyToScreenPct) else "—",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        NeoDivider()
        Spacer(modifier = Modifier.height(10.dp))

        // Action & View Switcher Bar: 3-Column Grid | Compact List | Copy | WhatsApp | Share
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ViewSwitcherChip(
                    label = "3-Col Grid",
                    icon = Icons.Default.GridView,
                    selected = viewMode == DeviceResultViewMode.PHOTO_GRID,
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        onViewModeChange(DeviceResultViewMode.PHOTO_GRID)
                    },
                    modifier = Modifier.testTag("result_view_grid_toggle")
                )
                ViewSwitcherChip(
                    label = "List",
                    icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                    selected = viewMode == DeviceResultViewMode.COMPACT_LIST,
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        onViewModeChange(DeviceResultViewMode.COMPACT_LIST)
                    },
                    modifier = Modifier.testTag("result_view_list_toggle")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NeoIconButton(
                    icon = Icons.Default.ContentCopy,
                    contentDescription = "Copy model list",
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        onCopyList()
                    },
                    size = 38.dp,
                    iconSize = 17.dp,
                    modifier = Modifier.testTag("ai_copy_bullets_button")
                )
                NeoIconButton(
                    icon = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = "Share via WhatsApp",
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        onShareWhatsApp()
                    },
                    size = 38.dp,
                    iconSize = 17.dp,
                    modifier = Modifier.testTag("ai_whatsapp_share_button")
                )
                NeoIconButton(
                    icon = Icons.Default.Share,
                    contentDescription = "Share compatible list",
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        onShareSystem()
                    },
                    size = 38.dp,
                    iconSize = 17.dp,
                    modifier = Modifier.testTag("ai_system_share_button")
                )
            }
        }
    }
}

/**
 * Group Match & Technician Verification Card:
 * Shows <Searched Thumb> model -> <Master Thumb> master ★ plus interactive
 * "Yes, it fits" / "No, wrong group" buttons persisted to Room.
 */
@Composable
fun GroupVerificationCard(
    response: AiCompatibilityResponse,
    onVoteFitYes: () -> Unit,
    onVoteFitNo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val radius = uiConfig.cornerRadiusDp.coerceIn(12, 22).dp

    val searchedItem = response.matchedItems.firstOrNull { it.isSearched }
    val searchedName = searchedItem?.model ?: response.normalizedQuery
    val searchedImg = searchedItem?.imageUrl?.ifBlank { response.heroSpec?.imageUrl.orEmpty() }
        ?: response.heroSpec?.imageUrl.orEmpty()
    val masterName = response.masterModelName.ifBlank { searchedName }
    val masterImg = response.masterImageUrl.ifBlank { searchedImg }
    val yesCount = response.heroSpec?.fitYesCount ?: 0
    val noCount = response.heroSpec?.fitNoCount ?: 0

    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("group_verification_card"),
        cornerRadius = radius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(14.dp)
    ) {
        Text(
            text = "GROUP MATCH & TECHNICIAN CHECK",
            style = NeoTextStyles.MonoSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            ),
            color = colors.textSecondary
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Searched Model -> Master Model visual strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.secondaryCard, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniThumbBox(imageUrl = searchedImg, contentDescription = searchedName)
            Text(
                text = searchedName,
                style = NeoTextStyles.Body.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Matches master model",
                tint = colors.accent,
                modifier = Modifier.size(16.dp)
            )
            MiniThumbBox(imageUrl = masterImg, contentDescription = masterName)
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = masterName,
                    style = NeoTextStyles.Body.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = "Master mold",
                    tint = AccentEmerald,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = {
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    onVoteFitYes()
                },
                shape = RoundedCornerShape(10.dp),
                color = AccentEmerald.copy(alpha = 0.13f),
                border = BorderStroke(1.dp, AccentEmerald.copy(alpha = 0.4f)),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .testTag("vote_fit_yes_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ThumbUp,
                        contentDescription = null,
                        tint = AccentEmerald,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (yesCount > 0) "Yes, it fits ($yesCount)" else "Yes, it fits",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = AccentEmerald,
                        maxLines = 1
                    )
                }
            }

            Surface(
                onClick = {
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    onVoteFitNo()
                },
                shape = RoundedCornerShape(10.dp),
                color = colors.secondaryCard,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .testTag("vote_fit_no_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ThumbDown,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (noCount > 0) "Wrong group ($noCount)" else "No, wrong group",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Brand-Grouped 3-Column Phone Photo Grid:
 * Displays verified shield header + total count, grouped by brand sub-headers (VIVO • 2, IQOO • 1),
 * 3-column grid with 10.dp spacing, top-left pin badge + 2.dp accent border on searched model,
 * top-right × exclude button on siblings, and tap quick-action menu.
 */
@Composable
fun BrandGroupedPhotoGridCard(
    response: AiCompatibilityResponse,
    onSelectModelSpecs: (String) -> Unit,
    onCheckInMeibo: (String) -> Unit,
    onCheckInNEMinute: (String) -> Unit,
    onCopyModelName: (String) -> Unit,
    onExcludeSibling: (String) -> Unit,
    onRestoreExcluded: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val radius = uiConfig.cornerRadiusDp.coerceIn(12, 22).dp

    var selectedPhoneForAction by remember { mutableStateOf<MatchedPhoneItem?>(null) }

    val items = response.matchedItems
    val searchedBrand = items.firstOrNull { it.isSearched }?.brand ?: ""
    val brandGroups = remember(items, searchedBrand) {
        items.groupBy { it.brand.ifBlank { "Other" } }
            .entries
            .sortedWith(
                compareByDescending<Map.Entry<String, List<MatchedPhoneItem>>> {
                    it.key.equals(searchedBrand, ignoreCase = true)
                }.thenByDescending { it.value.size }
                    .thenBy { it.key.lowercase(Locale.ROOT) }
            )
    }

    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("brand_grouped_photo_grid_card"),
        cornerRadius = radius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(14.dp)
    ) {
        // Header row: Verified shield icon + GROUP MODELS • N + optional restore chip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = "Verified compatible group",
                    tint = AccentEmerald,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "GROUP MODELS • ${items.size}",
                    style = NeoTextStyles.MonoSmall.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = colors.textPrimary
                )
            }

            if (response.excludedCount > 0) {
                Surface(
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        onRestoreExcluded()
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = colors.secondaryCard,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.testTag("restore_excluded_models_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restore,
                            contentDescription = "Restore hidden models",
                            tint = colors.accent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Restore (${response.excludedCount})",
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.accent
                        )
                    }
                }
            }
        }

        if (response.isFuzzyFallback) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Closest local display matches — verify camera cutout before installation.",
                style = NeoTextStyles.Subtitle.copy(fontSize = 12.sp),
                color = colors.textSecondary
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        brandGroups.forEachIndexed { groupIdx, (brandName, phones) ->
            // Brand sub-header (e.g. VIVO • 2)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${brandName.uppercase(Locale.ROOT)} • ${phones.size}",
                    style = NeoTextStyles.MonoSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp
                    ),
                    color = colors.accent
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(colors.border.copy(alpha = 0.6f))
                )
            }

            // 3-Column Photo Grid rows with 10.dp spacing
            val rows = phones.chunked(3)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { phone ->
                            PhonePhotoGridItemCard(
                                item = phone,
                                onClick = {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                                    selectedPhoneForAction = phone
                                },
                                onExclude = {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                                    onExcludeSibling(phone.model)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            if (groupIdx < brandGroups.lastIndex) {
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    // Tap quick-action dialog for any phone card in the grid
    selectedPhoneForAction?.let { phone ->
        AlertDialog(
            onDismissRequest = { selectedPhoneForAction = null },
            containerColor = colors.card,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = {
                Text(
                    text = phone.model,
                    style = NeoTextStyles.CardTitle.copy(fontSize = 17.sp),
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${phone.brand} • ${phone.sourceTag}",
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 11.sp),
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    NeoSecondaryButton(
                        text = "View Specs & Glass Group",
                        onClick = {
                            val target = phone.model
                            selectedPhoneForAction = null
                            onSelectModelSpecs(target)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    NeoSecondaryButton(
                        text = "Check Stock in Meibo",
                        onClick = {
                            val target = phone.model
                            selectedPhoneForAction = null
                            onCheckInMeibo(target)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    NeoSecondaryButton(
                        text = "Check Stock in NE-Minute",
                        onClick = {
                            val target = phone.model
                            selectedPhoneForAction = null
                            onCheckInNEMinute(target)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    NeoSecondaryButton(
                        text = "Copy Model Name",
                        leadingIcon = Icons.Default.ContentCopy,
                        onClick = {
                            val target = phone.model
                            selectedPhoneForAction = null
                            onCopyModelName(target)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedPhoneForAction = null }) {
                    Text("Close", color = colors.accent)
                }
            }
        )
    }
}

@Composable
private fun PhonePhotoGridItemCard(
    item: MatchedPhoneItem,
    onClick: () -> Unit,
    onExclude: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val borderStroke = if (item.isSearched) {
        BorderStroke(2.dp, colors.accent)
    } else {
        BorderStroke(1.dp, colors.border)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.secondaryCard,
        border = borderStroke,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("photo_grid_card_${item.modelKey}")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Clean white product photo container
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.82f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White)
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    PhoneThumbnailImage(
                        imageUrl = item.imageUrl,
                        contentDescription = item.model,
                        iconSize = 26.dp
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = item.model,
                    style = NeoTextStyles.Body.copy(
                        fontSize = 11.5.sp,
                        fontWeight = if (item.isSearched) FontWeight.Bold else FontWeight.SemiBold,
                        lineHeight = 14.sp
                    ),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Top-left pin badge for searched model
            if (item.isSearched) {
                Surface(
                    shape = CircleShape,
                    color = colors.accent,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .size(20.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = "Searched model",
                            tint = colors.onAccent,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            } else {
                // Top-right × exclude icon on sibling models
                Surface(
                    onClick = onExclude,
                    shape = CircleShape,
                    color = colors.card.copy(alpha = 0.92f),
                    border = BorderStroke(0.8.dp, colors.border),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(22.dp)
                        .testTag("exclude_sibling_${item.modelKey}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Hide ${item.model}",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact List View alternative when toggled from the Hero Spec Card.
 */
@Composable
fun CompactMatchedModelListCard(
    response: AiCompatibilityResponse,
    onSelectModel: (String) -> Unit,
    onExcludeSibling: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val radius = uiConfig.cornerRadiusDp.coerceIn(12, 22).dp

    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("compact_model_list_card"),
        cornerRadius = radius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(14.dp)
    ) {
        Text(
            text = "COMPATIBLE MODELS • ${response.matchedItems.size}",
            style = NeoTextStyles.MonoSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            ),
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            response.matchedItems.forEachIndexed { idx, item ->
                Surface(
                    onClick = { onSelectModel(item.model) },
                    shape = RoundedCornerShape(10.dp),
                    color = colors.secondaryCard,
                    border = BorderStroke(
                        width = if (item.isSearched) 1.5.dp else 1.dp,
                        color = if (item.isSearched) colors.accent else colors.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("compact_model_row_$idx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MiniThumbBox(imageUrl = item.imageUrl, contentDescription = item.model)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.model,
                                style = NeoTextStyles.Body.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${item.brand} • ${item.sourceTag}",
                                style = NeoTextStyles.MonoSmall.copy(fontSize = 10.sp),
                                color = colors.textSecondary
                            )
                        }
                        if (item.isSearched) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Searched",
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Surface(
                                onClick = { onExcludeSibling(item.model) },
                                shape = CircleShape,
                                color = colors.card,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Hide ${item.model}",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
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
private fun PhoneThumbnailImage(
    imageUrl: String,
    contentDescription: String,
    iconSize: androidx.compose.ui.unit.Dp
) {
    val context = LocalContext.current
    if (imageUrl.isNotBlank()) {
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(context)
                .data(imageUrl)
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .crossfade(false)
                .build(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
            loading = {
                Icon(
                    imageVector = Icons.Default.Smartphone,
                    contentDescription = null,
                    tint = Color(0xFF94A3B8),
                    modifier = Modifier.size(iconSize)
                )
            },
            error = {
                Icon(
                    imageVector = Icons.Default.Smartphone,
                    contentDescription = null,
                    tint = Color(0xFF94A3B8),
                    modifier = Modifier.size(iconSize)
                )
            }
        )
    } else {
        Icon(
            imageVector = Icons.Default.Smartphone,
            contentDescription = null,
            tint = Color(0xFF94A3B8),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun MiniThumbBox(imageUrl: String, contentDescription: String) {
    Box(
        modifier = Modifier
            .size(width = 28.dp, height = 36.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White)
            .padding(2.dp),
        contentAlignment = Alignment.Center
    ) {
        PhoneThumbnailImage(
            imageUrl = imageUrl,
            contentDescription = contentDescription,
            iconSize = 15.dp
        )
    }
}

@Composable
private fun MetricColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = NeoTextStyles.MonoSmall.copy(
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.4.sp
            ),
            color = colors.textSecondary,
            maxLines = 1
        )
        Text(
            text = value,
            style = NeoTextStyles.MonoSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            ),
            color = colors.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun MetaMiniPill(label: String) {
    val colors = NeoTheme.colors
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = colors.secondaryCard,
        border = BorderStroke(0.7.dp, colors.border)
    ) {
        Text(
            text = label,
            style = NeoTextStyles.MonoSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun ViewSwitcherChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) colors.accentContainer else colors.secondaryCard,
        border = BorderStroke(1.dp, if (selected) colors.accent else colors.border),
        modifier = modifier.heightIn(min = 38.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) colors.onAccentContainer else colors.textSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = NeoTextStyles.MonoSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = if (selected) colors.onAccentContainer else colors.textSecondary
            )
        }
    }
}
