package com.glassfinderpro.aakif

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.glassfinderpro.aakif.ui.NeoIconButton
import com.glassfinderpro.aakif.ui.NeoTopHeader
import com.glassfinderpro.aakif.ui.rememberNeoShimmerProgress
import com.glassfinderpro.aakif.ui.theme.AccentEmerald
import com.glassfinderpro.aakif.ui.theme.NeoDimens
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.performConfiguredHaptic

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DealDetailsScreen(
    deal: BestDealPhone,
    dealsFetchedAtMs: Long,
    details: BeebomDealDetails?,
    isLoading: Boolean,
    errorMessage: String?,
    onRetryClick: () -> Unit,
    onBuyClick: (ResolvedBuyTarget) -> Unit,
    onFindTemperedGlassClick: (String) -> Unit,
    onBackClick: () -> Unit,
    onFindSparePartsClick: ((String) -> Unit)? = null,
    onFindCoverClick: ((String) -> Unit)? = null,
    onShareDealClick: ((String) -> Unit)? = null,
    isLaunchDetail: Boolean = false,
    launchDateLabel: String = "",
    bottomSafePaddingOverride: Dp? = null,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val fadeMs = if (uiConfig.animationsDisabled) 1 else 200
    val navBottom = bottomSafePaddingOverride
        ?: WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val effectiveModelName = details?.modelName?.ifBlank { deal.modelName } ?: deal.modelName
    val effectivePrice = details?.priceDisplay?.ifBlank { deal.priceDisplay } ?: deal.priceDisplay
    val effectiveStore = details?.storeName?.ifBlank { deal.storeName } ?: deal.storeName
    val effectiveImageUrl = (details?.imageUrl?.ifBlank { deal.imageUrl } ?: deal.imageUrl).trim()
    val effectiveTimestampMs = details?.fetchedAtMs?.takeIf { it > 0L } ?: dealsFetchedAtMs
    val priceAsOfText = remember(effectiveTimestampMs) {
        BestDealsRepository.formatPriceAsOf(effectiveTimestampMs)
    }

    val resolvedBuyTarget = remember(deal, details) {
        DealDetailsRepository.resolveBuyTarget(deal, details)
    }

    val imageRequest = remember(effectiveImageUrl, context) {
        if (effectiveImageUrl.isNotBlank()) {
            ImageRequest.Builder(context)
                .data(effectiveImageUrl)
                .addHeader("User-Agent", BestDealsRepository.MOBILE_USER_AGENT)
                .crossfade(200)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        } else {
            null
        }
    }

    BackHandler(onBack = onBackClick)

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("deal_details_screen")
    ) {
        val shareText = remember(deal, details, resolvedBuyTarget, launchDateLabel) {
            DealDetailsRepository.formatShareDealText(
                deal = deal,
                details = details,
                buyTarget = resolvedBuyTarget,
                launchDateLabel = launchDateLabel
            )
        }
        val headerTitle = when {
            isLaunchDetail -> "Launch details"
            deal.discountPercent > 0 -> "Deal details"
            else -> "Phone details"
        }
        val headerSubtitle = effectiveStore.ifBlank {
            if (isLaunchDetail && launchDateLabel.isNotBlank()) "Launched $launchDateLabel" else null
        }
        NeoTopHeader(
            title = headerTitle,
            subtitle = headerSubtitle,
            onBackClick = onBackClick,
            backButtonTestTag = "deal_details_back",
            trailingContent = {
                NeoIconButton(
                    icon = Icons.Default.Share,
                    contentDescription = if (isLaunchDetail) "Share phone" else "Share deal",
                    onClick = {
                        if (onShareDealClick != null) {
                            onShareDealClick(shareText)
                        } else {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, "Share $effectiveModelName"))
                            }.onFailure {
                                clipboard.setText(AnnotatedString(shareText))
                            }
                        }
                    },
                    size = 40.dp,
                    iconSize = 18.dp,
                    modifier = Modifier.testTag("deal_details_share_button")
                )
            }
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .testTag("deal_details_list"),
                contentPadding = PaddingValues(
                    start = NeoDimens.ScreenPadding,
                    end = NeoDimens.ScreenPadding,
                    top = 12.dp,
                    bottom = 18.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "deal_details_hero", contentType = "hero") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("deal_details_hero_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (imageRequest != null) Color.White else colors.secondaryCard,
                                border = BorderStroke(0.8.dp, colors.border.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .testTag("deal_details_hero_photo")
                            ) {
                                if (imageRequest != null) {
                                    SubcomposeAsyncImage(
                                        model = imageRequest,
                                        contentDescription = effectiveModelName,
                                        contentScale = ContentScale.Fit,
                                        loading = {
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Smartphone,
                                                    contentDescription = null,
                                                    tint = colors.textSecondary.copy(alpha = 0.45f),
                                                    modifier = Modifier.size(48.dp)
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
                                                    modifier = Modifier.size(48.dp)
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(12.dp)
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
                                            modifier = Modifier.size(48.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = effectiveModelName,
                                style = NeoTextStyles.CardTitle.copy(
                                    fontSize = 18.sp,
                                    lineHeight = 23.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = colors.textPrimary,
                                modifier = Modifier.testTag("deal_details_model_name")
                            )

                            val hasPrice = effectivePrice.isNotBlank()
                            val hasLaunchBadge = isLaunchDetail && launchDateLabel.isNotBlank()
                            if (hasPrice || deal.discountPercent > 0 || effectiveStore.isNotBlank() || hasLaunchBadge) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (hasPrice) {
                                        Text(
                                            text = effectivePrice,
                                            style = NeoTextStyles.CardTitle.copy(
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = colors.textPrimary,
                                            modifier = Modifier
                                                .align(Alignment.CenterVertically)
                                                .testTag("deal_details_price")
                                        )
                                    }

                                    if (hasLaunchBadge) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = colors.accentContainer,
                                            border = BorderStroke(0.8.dp, colors.accent.copy(alpha = 0.45f)),
                                            modifier = Modifier.testTag("deal_details_launch_date")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Event,
                                                    contentDescription = null,
                                                    tint = colors.accent,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = "Launched $launchDateLabel",
                                                    style = NeoTextStyles.MonoSmall.copy(
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = colors.onAccentContainer
                                                )
                                            }
                                        }
                                    }

                                    if (deal.discountPercent > 0) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = AccentEmerald.copy(alpha = 0.18f),
                                            border = BorderStroke(0.8.dp, AccentEmerald.copy(alpha = 0.45f)),
                                            modifier = Modifier.testTag("deal_details_discount")
                                        ) {
                                            Text(
                                                text = "${deal.discountPercent}% off",
                                                style = NeoTextStyles.MonoSmall.copy(
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = AccentEmerald,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    if (effectiveStore.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = colors.secondaryCard,
                                            border = BorderStroke(0.8.dp, colors.border),
                                            modifier = Modifier.testTag("deal_details_store")
                                        ) {
                                            Text(
                                                text = effectiveStore,
                                                style = NeoTextStyles.MonoSmall.copy(
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = colors.textSecondary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (priceAsOfText.isNotBlank() && (!isLaunchDetail || hasPrice)) {
                                Text(
                                    text = priceAsOfText,
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = colors.textSecondary,
                                    modifier = Modifier.testTag("deal_details_price_as_of")
                                )
                            }
                        }
                    }
                }

                when {
                    details == null && isLoading -> {
                        item(key = "deal_details_loading", contentType = "skeleton") {
                            Crossfade(
                                targetState = true,
                                animationSpec = tween(durationMillis = fadeMs),
                                label = "DealSpecsSkeleton"
                            ) { _ ->
                                DealSpecsSkeletonColumn()
                            }
                        }
                    }
                    details != null -> {
                        items(
                            items = details.sections,
                            key = { it.id },
                            contentType = { "spec_section" }
                        ) { section ->
                            DealSpecSectionCard(section = section)
                        }
                    }
                    !errorMessage.isNullOrBlank() -> {
                        item(key = "deal_details_error", contentType = "error") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = colors.card,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("deal_details_error_card")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = errorMessage,
                                        style = NeoTextStyles.Body.copy(fontSize = 13.sp),
                                        color = colors.textSecondary
                                    )
                                    Surface(
                                        onClick = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            onRetryClick()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.secondaryCard,
                                        border = BorderStroke(1.dp, colors.border),
                                        modifier = Modifier.testTag("deal_details_retry")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Refresh,
                                                contentDescription = null,
                                                tint = colors.accent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Retry",
                                                style = NeoTextStyles.MonoSmall.copy(
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = colors.accent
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

        // Fixed bottom bar: Primary "Buy on Amazon / Flipkart" (or "Search on ...") + smaller "Find tempered glass"
        Surface(
            color = colors.card,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("deal_details_bottom_bar")
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .padding(
                            start = NeoDimens.ScreenPadding,
                            end = NeoDimens.ScreenPadding,
                            top = 10.dp,
                            bottom = navBottom + 10.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val waitingInitialLink = isLoading && details == null
                    Surface(
                        onClick = {
                            if (!waitingInitialLink) {
                                performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                onBuyClick(resolvedBuyTarget)
                            }
                        },
                        enabled = !waitingInitialLink,
                        shape = RoundedCornerShape(14.dp),
                        color = if (waitingInitialLink) colors.accent.copy(alpha = 0.72f) else colors.accent,
                        contentColor = colors.onAccent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("deal_details_buy_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                        ) {
                            if (waitingInitialLink) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.onAccent
                                )
                                Text(
                                    text = "Checking store link…",
                                    style = NeoTextStyles.Button.copy(
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = colors.onAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(
                                    text = resolvedBuyTarget.buttonLabel,
                                    style = NeoTextStyles.Button.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = colors.onAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    tint = colors.onAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    if (onFindSparePartsClick != null || onFindCoverClick != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DealQuickLookupButton(
                                label = "Glass",
                                icon = Icons.Default.Layers,
                                onClick = {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                                    onFindTemperedGlassClick(effectiveModelName)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("deal_details_find_glass_button")
                            )
                            if (onFindSparePartsClick != null) {
                                DealQuickLookupButton(
                                    label = "Parts",
                                    icon = Icons.Default.Build,
                                    onClick = {
                                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                                        onFindSparePartsClick(effectiveModelName)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("deal_details_find_parts_button")
                                )
                            }
                            if (onFindCoverClick != null) {
                                DealQuickLookupButton(
                                    label = "Covers",
                                    icon = Icons.Default.PhoneAndroid,
                                    onClick = {
                                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                                        onFindCoverClick(effectiveModelName)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("deal_details_find_covers_button")
                                )
                            }
                        }
                    } else {
                        Surface(
                            onClick = {
                                performConfiguredHaptic(view, uiConfig.hapticStrength)
                                onFindTemperedGlassClick(effectiveModelName)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = colors.secondaryCard,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("deal_details_find_glass_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Layers,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Find tempered glass",
                                    style = NeoTextStyles.Body.copy(
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
private fun DealSpecSectionCard(section: DealSpecSection) {
    val colors = NeoTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("deal_spec_section_${section.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(colors.accentContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = iconForCategory(section.category),
                        contentDescription = null,
                        tint = colors.onAccentContainer,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = section.title,
                    style = NeoTextStyles.CardTitle.copy(
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                section.rows.forEachIndexed { index, row ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = row.label,
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = colors.textSecondary
                        )
                        Text(
                            text = row.value,
                            style = NeoTextStyles.Body.copy(
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = colors.textPrimary
                        )
                    }
                    if (index < section.rows.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = colors.border.copy(alpha = 0.55f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DealSpecsSkeletonColumn() {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val baseColor = colors.secondaryCard
    val highlightColor = colors.surfaceContainerHigh
    val shimmerMod = if (uiConfig.animationsDisabled) {
        Modifier.background(baseColor)
    } else {
        val progress = rememberNeoShimmerProgress()
        Modifier.drawWithCache {
            val width = size.width.coerceAtLeast(1f)
            val brush = Brush.linearGradient(
                colors = listOf(baseColor, highlightColor, baseColor),
                start = Offset(0f, 0f),
                end = Offset(width * 0.65f, size.height)
            )
            onDrawBehind {
                drawRect(color = baseColor)
                val shiftX = (progress * 2f - 0.5f) * width
                drawRect(brush = brush, topLeft = Offset(shiftX, 0f))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("deal_details_skeleton"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(3) { idx ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.border.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .testTag("deal_details_skeleton_$idx")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.38f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .then(shimmerMod)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.88f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .then(shimmerMod)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .then(shimmerMod)
                    )
                }
            }
        }
    }
}

private fun iconForCategory(category: DealSpecCategory): ImageVector {
    return when (category) {
        DealSpecCategory.DISPLAY -> Icons.Default.Tv
        DealSpecCategory.PERFORMANCE -> Icons.Default.Memory
        DealSpecCategory.CAMERA -> Icons.Default.CameraAlt
        DealSpecCategory.BATTERY -> Icons.Default.BatteryChargingFull
        DealSpecCategory.RAM_STORAGE -> Icons.Default.Storage
        DealSpecCategory.NETWORK -> Icons.Default.SignalCellularAlt
        DealSpecCategory.BODY -> Icons.Default.Straighten
        DealSpecCategory.LAUNCH_DATE -> Icons.Default.Event
    }
}

@Composable
private fun DealQuickLookupButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = colors.secondaryCard,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = NeoTextStyles.Body.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
