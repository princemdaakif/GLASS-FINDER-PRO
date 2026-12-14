package com.glassfinderpro.aakif

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

internal val LATEST_LAUNCH_CARD_HEIGHT: Dp = 70.dp
internal val BEST_DEAL_CARD_HEIGHT: Dp = LATEST_LAUNCH_CARD_HEIGHT
internal val BEST_PRICE_CARD_HEIGHT: Dp = LATEST_LAUNCH_CARD_HEIGHT

enum class HomeFeedViewAll {
    LATEST_LAUNCHES,
    BEST_DEALS,
    BEST_PHONES_BY_PRICE
}

@Composable
private fun HomeDiscoveryBoxHeader(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    viewAllTestTag: String,
    showViewAll: Boolean,
    onViewAllClick: () -> Unit
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = title,
                style = NeoTextStyles.CardTitle.copy(
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (showViewAll) {
            Surface(
                onClick = {
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    onViewAllClick()
                },
                shape = RoundedCornerShape(10.dp),
                color = colors.secondaryCard,
                border = BorderStroke(1.dp, colors.border.copy(alpha = 0.85f)),
                modifier = Modifier.testTag(viewAllTestTag)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "View all",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colors.accent,
                        maxLines = 1
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun LatestLaunchesHomeBox(
    launches: List<LatestLaunchPhone>,
    isLoading: Boolean,
    onPhoneClick: (String) -> Unit,
    onViewAllClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val previewPhones = remember(launches) {
        launches.take(LatestLaunchesRepository.HOME_PREVIEW_LAUNCHES)
    }
    val showSkeleton = previewPhones.isEmpty() && isLoading
    val fadeMs = if (uiConfig.animationsDisabled) 1 else 200

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("latest_launches_section"),
        shape = RoundedCornerShape(18.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .testTag("latest_launches_card")
        ) {
            HomeDiscoveryBoxHeader(
                title = "Latest launches",
                icon = Icons.Default.RocketLaunch,
                iconTint = colors.onAccentContainer,
                iconBg = colors.accentContainer,
                viewAllTestTag = "latest_launches_view_all",
                showViewAll = !showSkeleton && previewPhones.isNotEmpty(),
                onViewAllClick = onViewAllClick
            )

            Spacer(modifier = Modifier.height(10.dp))

            Crossfade(
                targetState = showSkeleton,
                animationSpec = tween(durationMillis = fadeMs),
                label = "LatestLaunchesSkeletonFade"
            ) { loadingSkeleton ->
                if (loadingSkeleton) {
                    LatestLaunchesSkeletonGrid()
                } else {
                    val rows = remember(previewPhones) { previewPhones.chunked(2) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("latest_launches_grid"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rows.forEachIndexed { rowIndex, rowPhones ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowPhones.forEachIndexed { colIndex, phone ->
                                    val globalIndex = rowIndex * 2 + colIndex
                                    LatestLaunchGridCard(
                                        index = globalIndex,
                                        phone = phone,
                                        onClick = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                            onPhoneClick(phone.modelName)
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
    }
}

@Composable
internal fun BestDealsHomeBox(
    deals: List<BestDealPhone>,
    fetchedAtMs: Long,
    isLoading: Boolean,
    onDealClick: (BestDealPhone) -> Unit,
    onViewAllClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val previewDeals = remember(deals) { deals.take(4) }
    val showSkeleton = previewDeals.isEmpty() && isLoading
    val fadeMs = if (uiConfig.animationsDisabled) 1 else 200
    val asOfText = remember(fetchedAtMs) { BestDealsRepository.formatPricesAsOf(fetchedAtMs) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("best_deals_section"),
        shape = RoundedCornerShape(18.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .testTag("best_deals_card")
        ) {
            HomeDiscoveryBoxHeader(
                title = "Best deals",
                icon = Icons.Default.LocalOffer,
                iconTint = AccentEmerald,
                iconBg = AccentEmerald.copy(alpha = 0.16f),
                viewAllTestTag = "best_deals_view_all",
                showViewAll = !showSkeleton && previewDeals.isNotEmpty(),
                onViewAllClick = onViewAllClick
            )

            Spacer(modifier = Modifier.height(10.dp))

            Crossfade(
                targetState = showSkeleton,
                animationSpec = tween(durationMillis = fadeMs),
                label = "BestDealsSkeletonFade"
            ) { loadingSkeleton ->
                if (loadingSkeleton) {
                    CompactDiscoverySkeletonGrid(
                        gridTestTag = "best_deals_skeleton_grid",
                        cardTestTagPrefix = "best_deals_skeleton",
                        cardHeight = BEST_DEAL_CARD_HEIGHT
                    )
                } else {
                    val rows = remember(previewDeals) { previewDeals.chunked(2) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("best_deals_grid"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rows.forEachIndexed { rowIndex, rowDeals ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowDeals.forEachIndexed { colIndex, deal ->
                                    val globalIndex = rowIndex * 2 + colIndex
                                    BestDealGridCard(
                                        index = globalIndex,
                                        deal = deal,
                                        cardTagPrefix = "best_deal",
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
                                    .padding(top = 2.dp, start = 2.dp)
                                    .testTag("best_deals_updated_at")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BestPhonesByPriceHomeBox(
    selectedBracket: PriceBracketOption,
    phones: List<BestPricePhone>,
    fetchedAtMs: Long,
    isLoading: Boolean,
    onSelectBracket: (PriceBracketOption) -> Unit,
    onPhoneClick: (BestPricePhone) -> Unit,
    onRetryClick: () -> Unit,
    onViewAllClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val previewPhones = remember(phones) {
        phones.take(BestPhonesByPriceRepository.HOME_PREVIEW_COUNT)
    }
    val showSkeleton = previewPhones.isEmpty() && isLoading
    val fadeMs = if (uiConfig.animationsDisabled) 1 else 200
    val asOfText = remember(fetchedAtMs) { BestDealsRepository.formatPricesAsOf(fetchedAtMs) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("best_phones_price_section"),
        shape = RoundedCornerShape(18.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .testTag("best_phones_price_card")
        ) {
            HomeDiscoveryBoxHeader(
                title = "Best phones by price",
                icon = Icons.Default.CurrencyRupee,
                iconTint = colors.onAccentContainer,
                iconBg = colors.accentContainer,
                viewAllTestTag = "best_price_view_all",
                showViewAll = !showSkeleton && previewPhones.isNotEmpty(),
                onViewAllClick = onViewAllClick
            )

            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("best_price_chips_row"),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(
                    items = PriceBracketOption.entries,
                    key = { it.maxPriceInr },
                    contentType = { "price_bracket_chip" }
                ) { bracket ->
                    val isSelected = bracket == selectedBracket
                    Surface(
                        onClick = {
                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                            onSelectBracket(bracket)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) colors.selectedChipBg else colors.secondaryCard,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) colors.accent else colors.border.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .testTag("price_bracket_chip_${bracket.maxPriceInr}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = bracket.chipLabel,
                                style = NeoTextStyles.MonoSmall.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                ),
                                color = if (isSelected) colors.selectedChipText else colors.textPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Crossfade(
                targetState = Pair(selectedBracket, showSkeleton),
                animationSpec = tween(durationMillis = fadeMs),
                label = "BestPhonesByPriceFade"
            ) { (_, loadingSkeleton) ->
                if (loadingSkeleton) {
                    CompactDiscoverySkeletonGrid(
                        gridTestTag = "best_price_skeleton_grid",
                        cardTestTagPrefix = "best_price_skeleton",
                        cardHeight = BEST_PRICE_CARD_HEIGHT
                    )
                } else if (previewPhones.isEmpty()) {
                    Surface(
                        onClick = {
                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                            onRetryClick()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = colors.secondaryCard.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.85f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(BEST_PRICE_CARD_HEIGHT)
                            .testTag("best_price_empty_retry")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Tap to load phones ${selectedBracket.fullTitle.lowercase()}",
                                style = NeoTextStyles.Body.copy(
                                    fontSize = 12.5.sp,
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
                } else {
                    val rows = remember(previewPhones) { previewPhones.chunked(2) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("best_price_grid"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rows.forEachIndexed { rowIndex, rowPhones ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowPhones.forEachIndexed { colIndex, phone ->
                                    val globalIndex = rowIndex * 2 + colIndex
                                    BestPricePhoneGridCard(
                                        index = globalIndex,
                                        phone = phone,
                                        cardTagPrefix = "best_price",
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
                                    .padding(top = 2.dp, start = 2.dp)
                                    .testTag("best_price_updated_at")
                            )
                        }
                    }
                }
            }
        }
    }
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
private fun LatestLaunchesSkeletonGrid() {
    CompactDiscoverySkeletonGrid(
        gridTestTag = "latest_launches_skeleton_grid",
        cardTestTagPrefix = "latest_launches_skeleton",
        cardHeight = LATEST_LAUNCH_CARD_HEIGHT
    )
}

@Composable
private fun CompactDiscoverySkeletonGrid(
    gridTestTag: String,
    cardTestTagPrefix: String,
    cardHeight: Dp
) {
    val colors = NeoTheme.colors
    val shimmerMod = rememberDiscoveryShimmerModifier()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(gridTestTag),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (row in 0 until 2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (col in 0 until 2) {
                    val idx = row * 2 + col
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.secondaryCard.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(cardHeight)
                            .testTag("${cardTestTagPrefix}_$idx")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .then(shimmerMod)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.85f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .then(shimmerMod)
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.55f)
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
    testTag: String
) {
    val colors = NeoTheme.colors
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (imageRequest != null) Color.White else colors.card,
        border = BorderStroke(0.6.dp, colors.border.copy(alpha = 0.7f)),
        modifier = Modifier
            .size(40.dp)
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
}

@Composable
fun LatestLaunchesViewAllScreen(
    launches: List<LatestLaunchPhone>,
    hasMore: Boolean = false,
    isLoadingMore: Boolean = false,
    onLoadMoreClick: () -> Unit = {},
    onPhoneClick: (String) -> Unit,
    onBackClick: () -> Unit,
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
                                        onPhoneClick(phone.modelName)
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

                items(rows.size) { rowIndex ->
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
