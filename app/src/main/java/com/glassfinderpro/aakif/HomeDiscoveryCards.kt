package com.glassfinderpro.aakif

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import com.glassfinderpro.aakif.ui.PremiumGradientCard
import com.glassfinderpro.aakif.ui.theme.PremiumTileBottom
import com.glassfinderpro.aakif.ui.theme.PremiumTileTop
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.glassfinderpro.aakif.ui.NeoTopHeader
import com.glassfinderpro.aakif.ui.rememberNeoShimmerProgress
import com.glassfinderpro.aakif.ui.theme.AccentEmerald
import com.glassfinderpro.aakif.ui.theme.NeoDimens
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.performConfiguredHaptic
import kotlinx.coroutines.Dispatchers

internal val LATEST_LAUNCH_CARD_HEIGHT: Dp = 70.dp
internal val BEST_DEAL_CARD_HEIGHT: Dp = LATEST_LAUNCH_CARD_HEIGHT
internal val BEST_PRICE_CARD_HEIGHT: Dp = LATEST_LAUNCH_CARD_HEIGHT
internal val PHONE_UPDATE_COMPACT_CARD_HEIGHT: Dp = 56.dp

enum class HomeFeedViewAll {
    LATEST_LAUNCHES,
    BEST_DEALS,
    BEST_PHONES_BY_PRICE
}

enum class PhoneUpdatesTab(val label: String, val testTag: String) {
    LAUNCHES("Launches", "phone_updates_tab_launches"),
    DEALS("Deals", "phone_updates_tab_deals"),
    BY_PRICE("By price", "phone_updates_tab_by_price");

    fun toViewAllTarget(): HomeFeedViewAll = when (this) {
        LAUNCHES -> HomeFeedViewAll.LATEST_LAUNCHES
        DEALS -> HomeFeedViewAll.BEST_DEALS
        BY_PRICE -> HomeFeedViewAll.BEST_PHONES_BY_PRICE
    }
}

@Composable
internal fun PhoneUpdatesHomeCard(
    selectedTab: PhoneUpdatesTab,
    onSelectTab: (PhoneUpdatesTab) -> Unit,
    launches: List<LatestLaunchPhone>,
    isLaunchesLoading: Boolean,
    onLaunchClick: (String) -> Unit,
    onRetryLaunches: () -> Unit,
    onLaunchPhoneClick: ((LatestLaunchPhone) -> Unit)? = null,
    deals: List<BestDealPhone>,
    dealsFetchedAtMs: Long,
    isDealsLoading: Boolean,
    onDealClick: (BestDealPhone) -> Unit,
    onRetryDeals: () -> Unit,
    selectedPriceBracket: PriceBracketOption,
    pricePhones: List<BestPricePhone>,
    priceFetchedAtMs: Long,
    isPriceLoading: Boolean,
    onSelectPriceBracket: (PriceBracketOption) -> Unit,
    onPricePhoneClick: (BestPricePhone) -> Unit,
    onRetryPrice: () -> Unit,
    onViewAllClick: (PhoneUpdatesTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val fadeMs = if (uiConfig.animationsDisabled) 1 else 200

    val previewLaunches = remember(launches) {
        launches.take(LatestLaunchesRepository.HOME_PREVIEW_LAUNCHES)
    }
    val previewDeals = remember(deals) {
        deals.take(BestDealsRepository.HOME_PREVIEW_DEALS)
    }
    val previewPricePhones = remember(pricePhones) {
        pricePhones.take(BestPhonesByPriceRepository.HOME_PREVIEW_COUNT)
    }

    val showViewAll = when (selectedTab) {
        PhoneUpdatesTab.LAUNCHES -> previewLaunches.isNotEmpty()
        PhoneUpdatesTab.DEALS -> previewDeals.isNotEmpty()
        PhoneUpdatesTab.BY_PRICE -> previewPricePhones.isNotEmpty()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("phone_updates_section")
    ) {
        // "Phone updates" label + blue "View all >" link
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Phone updates",
                style = NeoTextStyles.MonoSmall.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.sp
                ),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .testTag("phone_updates_label")
            )

            if (showViewAll) {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                            onViewAllClick(selectedTab)
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("phone_updates_view_all"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "View all",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colors.accent,
                        maxLines = 1
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        PremiumGradientCard(
            cornerRadius = 26.dp,
            contentPadding = PaddingValues(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = tween(durationMillis = fadeMs))
                .testTag("phone_updates_card")
        ) {
            // Compact 3-option switch: Launches | Deals | By price (active = filled blue pill)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (colors.isDark) Color(0xFF0E1525) else colors.secondaryCard)
                    .padding(4.dp)
                    .testTag("phone_updates_tabs_row")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PhoneUpdatesTab.entries.forEach { tab ->
                        val isSelected = tab == selectedTab
                        val pillModifier = if (isSelected) {
                            Modifier
                                .weight(1f)
                                .shadow(
                                    elevation = if (colors.isDark) 8.dp else 2.dp,
                                    shape = RoundedCornerShape(9.dp),
                                    clip = false,
                                    ambientColor = colors.accent.copy(alpha = 0.35f),
                                    spotColor = colors.accent.copy(alpha = 0.4f)
                                )
                        } else {
                            Modifier.weight(1f)
                        }
                        Surface(
                            onClick = {
                                if (!isSelected) {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                                }
                                onSelectTab(tab)
                            },
                            shape = RoundedCornerShape(9.dp),
                            color = if (isSelected) colors.accent else Color.Transparent,
                            modifier = pillModifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 40.dp)
                                .testTag(tab.testTag)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tab.label,
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 12.5.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) Color.White else colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Crossfade(
                targetState = selectedTab,
                animationSpec = tween(durationMillis = fadeMs),
                label = "PhoneUpdatesTabCrossfade"
            ) { activeTab ->
                when (activeTab) {
                    PhoneUpdatesTab.LAUNCHES -> {
                        val showLaunchesSkeleton = previewLaunches.isEmpty() && isLaunchesLoading
                        Crossfade(
                            targetState = showLaunchesSkeleton,
                            animationSpec = tween(durationMillis = fadeMs),
                            label = "LaunchesLoadingFade"
                        ) { loadingSkeleton ->
                            if (loadingSkeleton) {
                                CompactDiscoverySkeletonGrid(
                                    gridTestTag = "phone_updates_skeleton_grid",
                                    cardTestTagPrefix = "phone_updates_skeleton",
                                    cardHeight = 68.dp
                                )
                            } else if (previewLaunches.isEmpty()) {
                                CompactUpdatesEmptyRetryCard(
                                    message = "Tap to load latest phone launches",
                                    testTag = "phone_updates_empty_retry",
                                    onClick = onRetryLaunches
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("latest_launches_grid"),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    previewLaunches.forEachIndexed { idx, phone ->
                                        CompactLaunchUpdateCard(
                                            index = idx,
                                            phone = phone,
                                            onClick = {
                                                performConfiguredHaptic(
                                                    view,
                                                    uiConfig.hapticStrength,
                                                    isPrimaryAction = true
                                                )
                                                if (onLaunchPhoneClick != null) {
                                                    onLaunchPhoneClick(phone)
                                                } else {
                                                    onLaunchClick(phone.modelName)
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }

                    PhoneUpdatesTab.DEALS -> {
                        val showDealsSkeleton = previewDeals.isEmpty() && isDealsLoading
                        val asOfText = remember(dealsFetchedAtMs) {
                            BestDealsRepository.formatPricesAsOf(dealsFetchedAtMs)
                        }
                        Crossfade(
                            targetState = showDealsSkeleton,
                            animationSpec = tween(durationMillis = fadeMs),
                            label = "DealsLoadingFade"
                        ) { loadingSkeleton ->
                            if (loadingSkeleton) {
                                CompactDiscoverySkeletonGrid(
                                    gridTestTag = "phone_updates_skeleton_grid",
                                    cardTestTagPrefix = "phone_updates_skeleton",
                                    cardHeight = 68.dp
                                )
                            } else if (previewDeals.isEmpty()) {
                                CompactUpdatesEmptyRetryCard(
                                    message = "Tap to load best phone deals",
                                    testTag = "phone_updates_empty_retry",
                                    onClick = onRetryDeals
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("best_deals_grid"),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    previewDeals.forEachIndexed { idx, deal ->
                                        CompactDealUpdateCard(
                                            index = idx,
                                            deal = deal,
                                            onCardClick = {
                                                performConfiguredHaptic(
                                                    view,
                                                    uiConfig.hapticStrength,
                                                    isPrimaryAction = true
                                                )
                                                onDealClick(deal)
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    if (asOfText.isNotBlank()) {
                                        Text(
                                            text = asOfText,
                                            style = NeoTextStyles.MonoSmall.copy(
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .padding(top = 2.dp, start = 4.dp)
                                                .testTag("best_deals_updated_at")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    PhoneUpdatesTab.BY_PRICE -> {
                        val showPriceSkeleton = previewPricePhones.isEmpty() && isPriceLoading
                        val asOfText = remember(priceFetchedAtMs) {
                            BestDealsRepository.formatPricesAsOf(priceFetchedAtMs)
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Compact price chips inside "By price"
                            LazyRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("best_price_chips_row"),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(
                                    items = PriceBracketOption.entries,
                                    key = { it.maxPriceInr },
                                    contentType = { "price_bracket_chip" }
                                ) { bracket ->
                                    val isSelected = bracket == selectedPriceBracket
                                    Surface(
                                        onClick = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            onSelectPriceBracket(bracket)
                                        },
                                        shape = RoundedCornerShape(9.dp),
                                        color = if (isSelected) colors.accent else colors.secondaryCard,
                                        border = BorderStroke(
                                            width = 1.dp,
                                            color = if (isSelected) colors.accent else colors.border.copy(alpha = 0.75f)
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .heightIn(min = 36.dp)
                                            .testTag("price_bracket_chip_${bracket.maxPriceInr}")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = bracket.chipLabel,
                                                style = NeoTextStyles.MonoSmall.copy(
                                                    fontSize = 11.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                                ),
                                                color = if (isSelected) Color.White else colors.textPrimary,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Crossfade(
                                targetState = Pair(selectedPriceBracket, showPriceSkeleton),
                                animationSpec = tween(durationMillis = fadeMs),
                                label = "BestPriceTabFade"
                            ) { (_, loadingSkeleton) ->
                                if (loadingSkeleton) {
                                    CompactDiscoverySkeletonGrid(
                                        gridTestTag = "phone_updates_skeleton_grid",
                                        cardTestTagPrefix = "phone_updates_skeleton",
                                        cardHeight = 68.dp
                                    )
                                } else if (previewPricePhones.isEmpty()) {
                                    CompactUpdatesEmptyRetryCard(
                                        message = "Tap to load phones ${selectedPriceBracket.fullTitle.lowercase()}",
                                        testTag = "best_price_empty_retry",
                                        onClick = onRetryPrice
                                    )
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("best_price_grid"),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        previewPricePhones.forEachIndexed { idx, phone ->
                                            CompactPriceUpdateCard(
                                                index = idx,
                                                phone = phone,
                                                onCardClick = {
                                                    performConfiguredHaptic(
                                                        view,
                                                        uiConfig.hapticStrength,
                                                        isPrimaryAction = true
                                                    )
                                                    onPricePhoneClick(phone)
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        if (asOfText.isNotBlank()) {
                                            Text(
                                                text = asOfText,
                                                style = NeoTextStyles.MonoSmall.copy(
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                color = colors.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .padding(top = 2.dp, start = 4.dp)
                                                    .testTag("best_price_updated_at")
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
    }
}

@Composable
private fun CompactUpdatesEmptyRetryCard(
    message: String,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current

    Surface(
        onClick = {
            performConfiguredHaptic(view, uiConfig.hapticStrength)
            onClick()
        },
        shape = RoundedCornerShape(12.dp),
        color = colors.secondaryCard.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.85f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PHONE_UPDATE_COMPACT_CARD_HEIGHT)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = NeoTextStyles.Body.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "Retry",
                tint = colors.accent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun CompactPhoneUpdateRowContainer(
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val shape = RoundedCornerShape(16.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !uiConfig.animationsDisabled) 0.985f else 1f,
        animationSpec = tween(durationMillis = if (uiConfig.animationsDisabled) 0 else 200),
        label = "phone_row_scale"
    )
    val rowBg = if (colors.isDark && !colors.isAmoled) {
        Brush.verticalGradient(listOf(PremiumTileTop, PremiumTileBottom))
    } else {
        Brush.verticalGradient(listOf(colors.secondaryCard.copy(alpha = 0.72f), colors.secondaryCard.copy(alpha = 0.72f)))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(rowBg)
            .border(1.dp, colors.border.copy(alpha = if (colors.isDark) 0.78f else 0.55f), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = colors.accent.copy(alpha = 0.16f)),
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
private fun CompactLaunchUpdateCard(
    index: Int,
    phone: LatestLaunchPhone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val context = LocalContext.current
    val imageUrl = phone.imageUrl.trim()
    val imageRequest = remember(imageUrl, context) {
        buildCompactImageRequest(
            context = context,
            imageUrl = imageUrl,
            userAgent = LatestLaunchesRepository.MOBILE_USER_AGENT
        )
    }

    CompactPhoneUpdateRowContainer(
        onClick = onClick,
        testTag = "latest_launch_chip_$index",
        modifier = modifier
    ) {
        CompactPhoneThumbnail(
            imageRequest = imageRequest,
            contentDescription = phone.modelName,
            testTag = "latest_launch_photo_$index",
            thumbWidth = 40.dp,
            thumbHeight = 50.dp
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = phone.modelName,
                style = NeoTextStyles.RowTitle.copy(
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = phone.launchDateDisplay,
                style = NeoTextStyles.Subtitle.copy(
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textSecondary.copy(alpha = 0.72f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun CompactDealUpdateCard(
    index: Int,
    deal: BestDealPhone,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val context = LocalContext.current
    val imageUrl = deal.imageUrl.trim()
    val imageRequest = remember(imageUrl, context) {
        buildCompactImageRequest(
            context = context,
            imageUrl = imageUrl,
            userAgent = BestDealsRepository.MOBILE_USER_AGENT
        )
    }

    CompactPhoneUpdateRowContainer(
        onClick = onCardClick,
        testTag = "best_deal_card_$index",
        modifier = modifier
    ) {
        CompactPhoneThumbnail(
            imageRequest = imageRequest,
            contentDescription = deal.modelName,
            testTag = "best_deal_photo_$index",
            thumbWidth = 40.dp,
            thumbHeight = 50.dp
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = deal.modelName,
                style = NeoTextStyles.RowTitle.copy(
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = deal.priceDisplay,
                    style = NeoTextStyles.Subtitle.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = AccentEmerald.copy(alpha = 0.16f),
                    border = BorderStroke(0.6.dp, AccentEmerald.copy(alpha = 0.42f)),
                    modifier = Modifier.testTag("best_deal_discount_$index")
                ) {
                    Text(
                        text = "${deal.discountPercent}% off",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = AccentEmerald,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                    )
                }
            }
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textSecondary.copy(alpha = 0.72f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun CompactPriceUpdateCard(
    index: Int,
    phone: BestPricePhone,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val context = LocalContext.current
    val imageUrl = phone.imageUrl.trim()
    val imageRequest = remember(imageUrl, context) {
        buildCompactImageRequest(
            context = context,
            imageUrl = imageUrl,
            userAgent = BestPhonesByPriceRepository.MOBILE_USER_AGENT
        )
    }

    CompactPhoneUpdateRowContainer(
        onClick = onCardClick,
        testTag = "best_price_card_$index",
        modifier = modifier
    ) {
        CompactPhoneThumbnail(
            imageRequest = imageRequest,
            contentDescription = phone.modelName,
            testTag = "best_price_photo_$index",
            thumbWidth = 40.dp,
            thumbHeight = 50.dp
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = phone.modelName,
                style = NeoTextStyles.RowTitle.copy(
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = phone.priceDisplay,
                style = NeoTextStyles.Subtitle.copy(
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textSecondary.copy(alpha = 0.72f),
            modifier = Modifier.size(20.dp)
        )
    }
}

private fun buildCompactImageRequest(
    context: android.content.Context,
    imageUrl: String,
    userAgent: String
): ImageRequest? {
    if (imageUrl.isBlank()) return null
    return ImageRequest.Builder(context)
        .data(imageUrl)
        .addHeader("User-Agent", userAgent)
        .size(120, 120)
        .dispatcher(Dispatchers.IO)
        .crossfade(200)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .build()
}

@Composable
private fun rememberDiscoveryShimmerModifier(): Modifier {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val baseColor = colors.secondaryCard
    val highlightColor = colors.surfaceContainerHigh
    if (uiConfig.animationsDisabled) {
        return Modifier.background(baseColor)
    }
    val progress = rememberNeoShimmerProgress()
    return Modifier.drawWithCache {
        val width = size.width.coerceAtLeast(1f)
        val brush = Brush.linearGradient(
            colors = listOf(baseColor, highlightColor, baseColor),
            start = Offset(0f, 0f),
            end = Offset(width * 0.65f, size.height)
        )
        onDrawBehind {
            drawRect(color = baseColor)
            val shiftX = (progress * 2f - 0.5f) * width
            drawRect(
                brush = brush,
                topLeft = Offset(shiftX, 0f)
            )
        }
    }
}

@Composable
private fun CompactDiscoverySkeletonGrid(
    gridTestTag: String,
    cardTestTagPrefix: String,
    cardHeight: Dp,
    thumbWidth: Dp = 40.dp,
    thumbHeight: Dp = 50.dp
) {
    val colors = NeoTheme.colors
    val shimmerMod = rememberDiscoveryShimmerModifier()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(gridTestTag),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (idx in 0 until 4) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.secondaryCard.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, colors.border.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cardHeight)
                    .testTag("${cardTestTagPrefix}_$idx")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = thumbWidth, height = thumbHeight)
                            .clip(RoundedCornerShape(10.dp))
                            .then(shimmerMod)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .then(shimmerMod)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.42f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .then(shimmerMod)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LatestLaunchGridCard(
    index: Int,
    phone: LatestLaunchPhone,
    onClick: () -> Unit,
    cardTagPrefix: String = "latest_launch",
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val context = LocalContext.current
    val imageUrl = phone.imageUrl.trim()
    val imageRequest = remember(imageUrl, context) {
        if (imageUrl.isNotBlank()) {
            ImageRequest.Builder(context)
                .data(imageUrl)
                .addHeader("User-Agent", LatestLaunchesRepository.MOBILE_USER_AGENT)
                .crossfade(200)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        } else {
            null
        }
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = colors.secondaryCard.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.85f)),
        modifier = modifier
            .height(LATEST_LAUNCH_CARD_HEIGHT)
            .testTag("${cardTagPrefix}_chip_$index")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (imageRequest != null) Color.White else colors.card,
                border = BorderStroke(0.6.dp, colors.border.copy(alpha = 0.7f)),
                modifier = Modifier
                    .size(40.dp)
                    .testTag("${cardTagPrefix}_photo_$index")
            ) {
                if (imageRequest != null) {
                    SubcomposeAsyncImage(
                        model = imageRequest,
                        contentDescription = phone.modelName,
                        contentScale = ContentScale.Fit,
                        loading = {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Smartphone,
                                    contentDescription = null,
                                    tint = colors.textSecondary.copy(alpha = 0.55f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        error = {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Smartphone,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(2.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Smartphone,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = phone.modelName,
                    style = NeoTextStyles.Body.copy(
                        fontSize = 12.sp,
                        lineHeight = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = phone.launchDateDisplay,
                    style = NeoTextStyles.MonoSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun BestDealGridCard(
    index: Int,
    deal: BestDealPhone,
    onCardClick: () -> Unit,
    cardTagPrefix: String = "best_deal",
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val context = LocalContext.current
    val imageUrl = deal.imageUrl.trim()
    val imageRequest = remember(imageUrl, context) {
        if (imageUrl.isNotBlank()) {
            ImageRequest.Builder(context)
                .data(imageUrl)
                .addHeader("User-Agent", BestDealsRepository.MOBILE_USER_AGENT)
                .crossfade(200)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        } else {
            null
        }
    }

    Surface(
        onClick = onCardClick,
        shape = RoundedCornerShape(12.dp),
        color = colors.secondaryCard.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.85f)),
        modifier = modifier
            .height(BEST_DEAL_CARD_HEIGHT)
            .testTag("${cardTagPrefix}_card_$index")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompactPhoneThumbnail(
                imageRequest = imageRequest,
                contentDescription = deal.modelName,
                testTag = "${cardTagPrefix}_photo_$index"
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = deal.modelName,
                    style = NeoTextStyles.Body.copy(
                        fontSize = 11.8.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = deal.priceDisplay,
                        style = NeoTextStyles.RowTitle.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.2).sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = AccentEmerald.copy(alpha = 0.18f),
                        border = BorderStroke(0.6.dp, AccentEmerald.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("${cardTagPrefix}_discount_$index")
                    ) {
                        Text(
                            text = "${deal.discountPercent}% off",
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = AccentEmerald,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun BestPricePhoneGridCard(
    index: Int,
    phone: BestPricePhone,
    onCardClick: () -> Unit,
    cardTagPrefix: String = "best_price",
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val context = LocalContext.current
    val imageUrl = phone.imageUrl.trim()
    val imageRequest = remember(imageUrl, context) {
        if (imageUrl.isNotBlank()) {
            ImageRequest.Builder(context)
                .data(imageUrl)
                .addHeader("User-Agent", BestPhonesByPriceRepository.MOBILE_USER_AGENT)
                .crossfade(200)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        } else {
            null
        }
    }

    Surface(
        onClick = onCardClick,
        shape = RoundedCornerShape(12.dp),
        color = colors.secondaryCard.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.85f)),
        modifier = modifier
            .height(BEST_PRICE_CARD_HEIGHT)
            .testTag("${cardTagPrefix}_card_$index")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompactPhoneThumbnail(
                imageRequest = imageRequest,
                contentDescription = phone.modelName,
                testTag = "${cardTagPrefix}_photo_$index"
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = phone.modelName,
                    style = NeoTextStyles.Body.copy(
                        fontSize = 11.8.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = phone.priceDisplay,
                    style = NeoTextStyles.RowTitle.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CompactPhoneThumbnail(
    imageRequest: ImageRequest?,
    contentDescription: String,
    testTag: String,
    thumbWidth: Dp = 40.dp,
    thumbHeight: Dp = 50.dp
) {
    val colors = NeoTheme.colors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (colors.isDark) Color(0xFF0A101D) else colors.card,
        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.75f)),
        modifier = Modifier
            .size(width = thumbWidth, height = thumbHeight)
            .testTag(testTag)
    ) {
        if (imageRequest != null) {
            SubcomposeAsyncImage(
                model = imageRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                loading = {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Smartphone,
                            contentDescription = null,
                            tint = colors.textSecondary.copy(alpha = 0.55f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                error = {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Smartphone,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp)
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Smartphone,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun LatestLaunchesViewAllScreen(
    launches: List<LatestLaunchPhone>,
    hasMore: Boolean = false,
    isLoadingMore: Boolean = false,
    onLoadMoreClick: () -> Unit = {},
    onPhoneClick: (String) -> Unit,
    onBackClick: () -> Unit,
    onLaunchPhoneClick: ((LatestLaunchPhone) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val monthGroups = remember(launches) {
        LatestLaunchesRepository.groupLaunchesByMonth(launches)
    }
    val groupOffsets = remember(monthGroups) {
        var cursor = 0
        monthGroups.map { group ->
            val start = cursor
            cursor += group.phones.size
            start
        }
    }
    val subtitleText = remember(launches.size) {
        if (launches.isEmpty()) {
            "Newest launched phones"
        } else {
            "${launches.size} launched phones · Newest first"
        }
    }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BackHandler(onBack = onBackClick)

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("latest_launches_view_all_screen")
    ) {
        NeoTopHeader(
            title = "Latest launches",
            subtitle = subtitleText,
            onBackClick = onBackClick,
            backButtonTestTag = "latest_launches_view_all_back"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .testTag("latest_launches_view_all_list"),
                contentPadding = PaddingValues(
                    start = NeoDimens.ScreenPadding,
                    end = NeoDimens.ScreenPadding,
                    top = 14.dp,
                    bottom = navBottom + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                monthGroups.forEachIndexed { groupIdx, group ->
                    val groupStartIndex = groupOffsets.getOrElse(groupIdx) { 0 }
                    item(
                        key = "month_header_${group.monthKey}",
                        contentType = "month_header"
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = if (groupIdx == 0) 0.dp else 6.dp)
                                .testTag("latest_launch_month_${group.monthKey}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = group.monthLabel,
                                style = NeoTextStyles.CardTitle.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.secondaryCard,
                                border = BorderStroke(0.8.dp, colors.border)
                            ) {
                                Text(
                                    text = "${group.phones.size}",
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    val rows = group.phones.chunked(2)
                    items(
                        count = rows.size,
                        key = { rowIdx -> "month_${group.monthKey}_row_$rowIdx" },
                        contentType = { "latest_launch_row" }
                    ) { rowIndex ->
                        val rowPhones = rows[rowIndex]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowPhones.forEachIndexed { colIndex, phone ->
                                val globalIndex = groupStartIndex + rowIndex * 2 + colIndex
                                LatestLaunchGridCard(
                                    index = globalIndex,
                                    phone = phone,
                                    cardTagPrefix = "view_all_latest_launch",
                                    onClick = {
                                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                        if (onLaunchPhoneClick != null) {
                                            onLaunchPhoneClick(phone)
                                        } else {
                                            onPhoneClick(phone.modelName)
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowPhones.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                if (hasMore || isLoadingMore) {
                    item(
                        key = "latest_launches_load_more_item",
                        contentType = "load_more"
                    ) {
                        Surface(
                            onClick = {
                                if (!isLoadingMore) {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                    onLoadMoreClick()
                                }
                            },
                            enabled = !isLoadingMore,
                            shape = RoundedCornerShape(14.dp),
                            color = colors.secondaryCard,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .heightIn(min = 48.dp)
                                .testTag("latest_launches_load_more")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                            ) {
                                if (isLoadingMore) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.accent
                                    )
                                    Text(
                                        text = "Loading more…",
                                        style = NeoTextStyles.Button.copy(
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = colors.textPrimary,
                                        maxLines = 1
                                    )
                                } else {
                                    Text(
                                        text = "Load more",
                                        style = NeoTextStyles.Button.copy(
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = colors.accent,
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(18.dp)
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
fun BestDealsViewAllScreen(
    deals: List<BestDealPhone>,
    fetchedAtMs: Long,
    onDealClick: (BestDealPhone) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val visible = remember(deals) { deals.take(BestDealsRepository.MAX_BEST_DEALS) }
    val rows = remember(visible) { visible.chunked(2) }
    val asOfText = remember(fetchedAtMs) { BestDealsRepository.formatPricesAsOf(fetchedAtMs) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BackHandler(onBack = onBackClick)

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("best_deals_view_all_screen")
    ) {
        NeoTopHeader(
            title = "Best deals",
            subtitle = "Top ${visible.size} discounts · Tap for details & buy",
            onBackClick = onBackClick,
            backButtonTestTag = "best_deals_view_all_back"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .testTag("best_deals_view_all_list"),
                contentPadding = PaddingValues(
                    start = NeoDimens.ScreenPadding,
                    end = NeoDimens.ScreenPadding,
                    top = 14.dp,
                    bottom = navBottom + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (asOfText.isNotBlank()) {
                    item(key = "view_all_prices_as_of") {
                        Text(
                            text = asOfText,
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = colors.textSecondary,
                            modifier = Modifier.testTag("view_all_best_deals_updated_at")
                        )
                    }
                }

                items(
                    count = rows.size,
                    key = { rowIndex -> "best_deal_row_${rows[rowIndex].firstOrNull()?.modelName ?: rowIndex}_$rowIndex" },
                    contentType = { "best_deal_row" }
                ) { rowIndex ->
                    val rowDeals = rows[rowIndex]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowDeals.forEachIndexed { colIndex, deal ->
                            val globalIndex = rowIndex * 2 + colIndex
                            BestDealGridCard(
                                index = globalIndex,
                                deal = deal,
                                cardTagPrefix = "view_all_best_deal",
                                onCardClick = {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                    onDealClick(deal)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowDeals.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BestPhonesByPriceViewAllScreen(
    bracket: PriceBracketOption,
    phones: List<BestPricePhone>,
    fetchedAtMs: Long,
    onPhoneClick: (BestPricePhone) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val rows = remember(phones) { phones.chunked(2) }
    val asOfText = remember(fetchedAtMs) { BestDealsRepository.formatPricesAsOf(fetchedAtMs) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BackHandler(onBack = onBackClick)

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("best_price_view_all_screen")
    ) {
        NeoTopHeader(
            title = "Best phones ${bracket.fullTitle.lowercase()}",
            subtitle = if (phones.isEmpty()) {
                "No phones found in this budget"
            } else {
                "${phones.size} phones · Tap for specs & buy"
            },
            onBackClick = onBackClick,
            backButtonTestTag = "best_price_view_all_back"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .testTag("best_price_view_all_list"),
                contentPadding = PaddingValues(
                    start = NeoDimens.ScreenPadding,
                    end = NeoDimens.ScreenPadding,
                    top = 14.dp,
                    bottom = navBottom + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (asOfText.isNotBlank()) {
                    item(key = "view_all_best_price_as_of") {
                        Text(
                            text = asOfText,
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = colors.textSecondary,
                            modifier = Modifier.testTag("view_all_best_price_updated_at")
                        )
                    }
                }

                items(
                    count = rows.size,
                    key = { idx -> "best_price_row_$idx" },
                    contentType = { "best_price_row" }
                ) { rowIndex ->
                    val rowPhones = rows[rowIndex]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowPhones.forEachIndexed { colIndex, phone ->
                            val globalIndex = rowIndex * 2 + colIndex
                            BestPricePhoneGridCard(
                                index = globalIndex,
                                phone = phone,
                                cardTagPrefix = "view_all_best_price",
                                onCardClick = {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                    onPhoneClick(phone)
                                },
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
