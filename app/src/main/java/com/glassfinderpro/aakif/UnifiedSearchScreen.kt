package com.glassfinderpro.aakif

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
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
import com.glassfinderpro.aakif.ui.NeoHomeReadyCard
import com.glassfinderpro.aakif.ui.NeoIconButton
import com.glassfinderpro.aakif.ui.NeoSecondaryButton
import com.glassfinderpro.aakif.ui.NeoSkeletonShimmerCard
import com.glassfinderpro.aakif.ui.rememberNeoShimmerProgress
import com.glassfinderpro.aakif.ui.theme.CatalogLayoutMode
import com.glassfinderpro.aakif.ui.theme.NeoDimens
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.SpaceGroteskFontFamily
import com.glassfinderpro.aakif.ui.theme.performConfiguredHaptic
import kotlinx.coroutines.launch
import java.util.Locale

private fun buildGoogleImagesSearchUrl(modelName: String): String {
    val encoded = Uri.encode(modelName.trim())
    return "https://www.google.com/search?tbm=isch&q=$encoded"
}

private fun openInAppBrowserTab(context: Context, url: String): Boolean {
    val uri = Uri.parse(url)
    return try {
        val customTabsIntent = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .setUrlBarHidingEnabled(true)
            .build()
        customTabsIntent.launchUrl(context, uri)
        true
    } catch (_: Throwable) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            true
        } catch (_: Throwable) {
            false
        }
    }
}

/**
 * Clean Two-Tier Unified Search Screen for Glass Finder by AAKIF:
 *   - Home State: Interactive Room Recent Searches card (tappable chips, × remove, Clear All) + Pinned Glasses
 *   - Top Section (Always First): Compact Basic Device Spec Card (60×80dp photo, model, brand, 2 basic pills)
 *     + Compatible Models Card (Meibo + NE-Minute Instant Local Index)
 *   - Bottom Section (Directly Below AI): Instant 0ms Segmented 2-Tab Switcher (`Meibo` | `NE-Minute`)
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun UnifiedSearchScreen(
    uiState: UnifiedSearchUiState,
    recentSearches: List<RecentSearch>,
    latestLaunches: List<LatestLaunchPhone> = emptyList(),
    onDeleteRecentSearch: (String) -> Unit,
    onClearAllRecentSearches: () -> Unit,
    onSearchQuery: (String) -> Unit,
    onLatestLaunchClick: (String) -> Unit = onSearchQuery,
    onRefreshAll: () -> Unit,
    onRetryAi: () -> Unit,
    onRetryMeibo: () -> Unit,
    onRetryNEMinute: () -> Unit,
    onSelectCatalogTab: (CatalogApiTab) -> Unit,
    onSelectMeiboCategory: (String) -> Unit,
    includeDetailsShare: Boolean,
    shareMethod: String,
    shareAllSeparator: String,
    pinnedItems: List<PinnedGlassItem>,
    pinnedIds: Set<String>,
    onTogglePinProduct: (ProductItem) -> Unit,
    onTogglePinNEMinute: (NEMinuteItem) -> Unit,
    onUnpinItem: (String) -> Unit,
    layoutMode: CatalogLayoutMode,
    onCycleLayoutMode: () -> Unit,
    showSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier,
    onCheckDisplayCombo: ((String) -> Unit)? = null,
    onFindSpareParts: ((String) -> Unit)? = null,
    onFindCover: ((String) -> Unit)? = null,
    onStartGlassAiFallback: () -> Unit = {},
    onStopGlassAiFallback: () -> Unit = {},
    onOpenGlassCaptcha: () -> Unit = {},
    onDismissGlassCaptcha: () -> Unit = {},
    onContinueGlassCaptcha: () -> Unit = {},
    onSkipGlassCaptcha: () -> Unit = {}
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val view = LocalView.current
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val cardRadius = uiConfig.cornerRadiusDp.coerceIn(10, 22).dp
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var lightboxTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) }

    val showScrollToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex >= 2 }
    }

    val onCopyText = remember(clipboardManager, view, uiConfig.hapticStrength, showSnackbar) {
        { textToCopy: String ->
            clipboardManager.setText(AnnotatedString(textToCopy))
            performConfiguredHaptic(view, uiConfig.hapticStrength)
            showSnackbar("Copied ✓")
        }
    }

    val onOpenImage = remember {
        { url: String, title: String, subtitle: String ->
            if (url.isNotBlank()) {
                lightboxTarget = Triple(url, title, subtitle)
            }
        }
    }

    fun shareMergedSystem(query: String, groups: List<MergedGlassGroup>) {
        val text = GlassGroupMerger.formatShareText(query, groups)
        try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(sendIntent, "Share compatible glass models"))
        } catch (_: Throwable) {
            clipboardManager.setText(AnnotatedString(text))
            showSnackbar("Copied list to clipboard")
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("unified_search_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        PullToRefreshBox(
            isRefreshing = uiState.isAnyLoading && uiState.showResultsLayout,
            onRefresh = onRefreshAll,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            if (!uiState.showResultsLayout) {
                // Clean Home State: short prompt + saved Latest launches (hidden if empty)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = NeoDimens.ScreenPadding,
                        end = NeoDimens.ScreenPadding,
                        top = 2.dp,
                        bottom = navBarBottomPadding + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "home_ready_card", contentType = "home_ready") {
                        NeoHomeReadyCard(
                            pinnedItems = emptyList(),
                            latestLaunches = latestLaunches,
                            onQuickTryClick = { modelName ->
                                performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                onLatestLaunchClick(modelName)
                            }
                        )
                    }
                }
            } else {
                val mergedGroups = uiState.mergedGlassGroups
                val hasNetworkError = mergedGroups.isEmpty() &&
                    !uiState.isAnyLoading &&
                    (uiState.meiboError != null && uiState.neMinuteError != null)

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("unified_results_list"),
                    contentPadding = PaddingValues(
                        start = NeoDimens.ScreenPadding,
                        end = NeoDimens.ScreenPadding,
                        top = 4.dp,
                        bottom = navBarBottomPadding + 84.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    // Top Model Photo & Specs Card
                    item(key = "top_device_spec_header", contentType = "device_spec_header") {
                        CompactDeviceSpecHeaderCard(
                            cardState = uiState.gsmArenaCardState,
                            deviceSpec = uiState.selectedDeviceSpec,
                            fallbackTitle = uiState.activeQuery,
                            cardRadius = cardRadius,
                            isDetailsLoading = uiState.isSpecDetailsLoading,
                            onPhotoClick = { photoUrl, title, subtitle ->
                                performConfiguredHaptic(view, uiConfig.hapticStrength)
                                onOpenImage(photoUrl, title, subtitle)
                            },
                            onViewPhotoClick = { modelName ->
                                performConfiguredHaptic(view, uiConfig.hapticStrength)
                                val url = buildGoogleImagesSearchUrl(modelName)
                                if (!openInAppBrowserTab(context, url)) {
                                    showSnackbar("Could not open browser")
                                }
                            },
                            onCheckDisplayCombo = onCheckDisplayCombo,
                            onFindSpareParts = onFindSpareParts,
                            onFindCover = onFindCover,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }

                    when {
                        uiState.isAnyLoading && mergedGroups.isEmpty() -> {
                            item(key = "results_loading_banner", contentType = "loading_card") {
                                CatalogSearchLoadingCard(
                                    query = uiState.activeQuery,
                                    cardRadius = cardRadius,
                                    modifier = Modifier.padding(bottom = 12.dp)
                                )
                            }
                            item(key = "results_loading_shimmer", contentType = "shimmer") {
                                val shimmerProgress = rememberNeoShimmerProgress()
                                NeoSkeletonShimmerCard(
                                    shimmerProgress = shimmerProgress,
                                    modifier = Modifier.padding(bottom = 12.dp)
                                )
                            }
                        }

                        hasNetworkError -> {
                            item(key = "results_error_card", contentType = "error_card") {
                                AirplaneModeAlertCard(
                                    onRetry = onRefreshAll,
                                    modifier = Modifier.padding(bottom = 12.dp)
                                )
                            }
                        }

                        mergedGroups.isEmpty() && !uiState.glassFallback.isVisible -> {
                            item(key = "results_empty_card", contentType = "empty_card") {
                                val isLatestLaunch = uiState.isLatestLaunchSearch ||
                                    latestLaunches.any { it.modelName.equals(uiState.activeQuery, ignoreCase = true) }
                                UnifiedSectionEmptyOrErrorCard(
                                    title = if (isLatestLaunch) "No glass data yet" else "No glass found",
                                    subtitle = if (isLatestLaunch) {
                                        "No glass data yet for \"${uiState.activeQuery}\"."
                                    } else {
                                        "No glass found for \"${uiState.activeQuery}\"."
                                    },
                                    retryLabel = "Retry",
                                    onRetry = onRefreshAll,
                                    modifier = Modifier
                                        .padding(bottom = 12.dp)
                                        .testTag(if (isLatestLaunch) "no_glass_data_yet_card" else "no_glass_found_card")
                                )
                            }
                        }

                        mergedGroups.isEmpty() -> {
                            // GlassAiFallbackCard is rendered directly below as the primary lookup view.
                        }

                        else -> {
                            itemsIndexed(
                                items = mergedGroups,
                                key = { _, group -> group.id },
                                contentType = { _, _ -> "merged_glass_group_card" }
                            ) { groupIndex, group ->
                                val itemMod = if (!uiConfig.animationsDisabled) {
                                    Modifier.padding(bottom = 12.dp).animateItem()
                                } else {
                                    Modifier.padding(bottom = 12.dp)
                                }
                                MergedGlassGroupCard(
                                    group = group,
                                    groupIndex = groupIndex,
                                    cardRadius = cardRadius,
                                    onModelClick = { modelName ->
                                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                                        onSearchQuery(modelName)
                                    },
                                    modifier = itemMod
                                )
                            }

                            item(key = "merged_results_action_row", contentType = "results_actions") {
                                MergedResultsActionRow(
                                    cardRadius = cardRadius,
                                    onCopy = {
                                        val copyText = GlassGroupMerger.formatCopyText(
                                            query = uiState.activeQuery,
                                            groups = mergedGroups
                                        )
                                        onCopyText(copyText)
                                    },
                                    onWhatsApp = {
                                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                        val shareText = GlassGroupMerger.formatShareText(
                                            query = uiState.activeQuery,
                                            groups = mergedGroups
                                        )
                                        shareToWhatsApp(context, shareText)
                                    },
                                    onShare = {
                                        performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                        shareMergedSystem(uiState.activeQuery, mergedGroups)
                                    },
                                    modifier = Modifier.padding(bottom = 12.dp)
                                )
                            }
                        }
                    }

                    val showGoogleGlassFallback = !uiState.isAnyLoading &&
                        GlassAiFallbackEngine.shouldTriggerFallback(mergedGroups) &&
                        !hasNetworkError
                    if (showGoogleGlassFallback || uiState.glassFallback.isVisible) {
                        item(key = "glass_ai_fallback_card", contentType = "glass_ai_fallback") {
                            GlassAiFallbackCard(
                                state = uiState.glassFallback,
                                query = uiState.activeQuery,
                                cardRadius = cardRadius,
                                animationsDisabled = uiConfig.animationsDisabled,
                                onModelClick = { modelName ->
                                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                                    onSearchQuery(modelName)
                                },
                                onStop = {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                                    onStopGlassAiFallback()
                                },
                                onRetry = {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                    onStartGlassAiFallback()
                                },
                                onOpenVerify = {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                    onOpenGlassCaptcha()
                                },
                                onCopy = {
                                    onCopyText(
                                        GlassAiFallbackEngine.formatCopyText(
                                            query = uiState.activeQuery,
                                            models = uiState.glassFallback.models
                                        )
                                    )
                                },
                                onWhatsApp = {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                    shareToWhatsApp(
                                        context,
                                        GlassAiFallbackEngine.formatShareText(
                                            query = uiState.activeQuery,
                                            models = uiState.glassFallback.models
                                        )
                                    )
                                },
                                onShare = {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                    val text = GlassAiFallbackEngine.formatShareText(
                                        query = uiState.activeQuery,
                                        models = uiState.glassFallback.models
                                    )
                                    try {
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, text)
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Share compatible glass models"))
                                    } catch (_: Throwable) {
                                        clipboardManager.setText(AnnotatedString(text))
                                        showSnackbar("Copied list to clipboard")
                                    }
                                },
                                modifier = Modifier.padding(bottom = 12.dp)
                            )
                        }
                    }
                }
            }
        }

        if (showScrollToTop) {
            NeoIconButton(
                icon = Icons.Default.KeyboardArrowUp,
                contentDescription = "Scroll to top",
                onClick = {
                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                    coroutineScope.launch { listState.animateScrollToItem(0) }
                },
                size = 48.dp,
                iconSize = 24.dp,
                backgroundColor = colors.accent,
                iconTint = colors.onAccent,
                cornerRadius = 15.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp, end = 16.dp)
                    .testTag("scroll_to_top_button")
            )
        }
    }

    lightboxTarget?.let { (url, title, subtitle) ->
        ImageLightboxDialog(
            imageUrl = url,
            title = title,
            subtitle = subtitle,
            onDismiss = { lightboxTarget = null }
        )
    }

    if (uiState.glassFallback.showCaptchaSheet) {
        CaptchaVerificationSheet(
            laneIndex = uiState.glassFallback.activeLaneIndex,
            bannerText = if (uiState.glassFallback.blockReason == "consent") {
                "Accept consent below to continue Google Glass Check."
            } else {
                "Verify below — remaining steps resume automatically once done."
            },
            extractedCount = uiState.glassFallback.models.size,
            onContinue = onContinueGlassCaptcha,
            onSkipAndShow = onSkipGlassCaptcha,
            onDismiss = onDismissGlassCaptcha
        )
    }
}

@Composable
private fun CatalogSearchLoadingCard(
    query: String,
    cardRadius: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("catalog_loading_card"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.4.dp,
                color = colors.accent
            )
            Text(
                text = "Searching catalogs for \"$query\"...",
                style = NeoTextStyles.Body.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private data class SpecDetailGroup(
    val title: String,
    val rows: List<Pair<String, String>>
)

/**
 * Top Phone Card (always visible above compatibility results):
 * - Always visible: Photo (tap to zoom in ImageLightboxDialog, or "View photo" after 10s),
 *   Name, Brand, Screen size & type, Dimensions, Punch-hole / Notch cutout, and "More details" button.
 * - "More details" expands smoothly inside the same card with simple two-column (label, value) rows
 *   grouped under Display, Performance, Camera, Battery and charging, and Other. Missing fields
 *   are strictly hidden and never guessed.
 * - Uses fixed-size skeleton placeholders while loading so the layout never jumps, and fades in
 *   photo & details smoothly (~200ms).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CompactDeviceSpecHeaderCard(
    cardState: GsmArenaModelCardState,
    deviceSpec: DeviceSpec?,
    fallbackTitle: String,
    cardRadius: androidx.compose.ui.unit.Dp,
    onPhotoClick: (photoUrl: String, title: String, subtitle: String) -> Unit,
    onViewPhotoClick: (modelName: String) -> Unit,
    modifier: Modifier = Modifier,
    photoTimeoutMs: Long = 10_000L,
    isDetailsLoading: Boolean = false,
    onCheckDisplayCombo: ((String) -> Unit)? = null,
    onFindSpareParts: ((String) -> Unit)? = null,
    onFindCover: ((String) -> Unit)? = null
) {
    val colors = NeoTheme.colors
    val context = LocalContext.current

    val specModel = deviceSpec?.model?.trim().orEmpty()
    val displayTitle = when {
        specModel.isNotBlank() && !specModel.equals(fallbackTitle.trim(), ignoreCase = true) -> specModel
        cardState.displayModelName.isNotBlank() -> cardState.displayModelName.trim()
        specModel.isNotBlank() -> specModel
        else -> fallbackTitle.trim()
    }
    val displayBrand = (deviceSpec?.brand?.takeIf { it.isNotBlank() } ?: cardState.displayBrand)
        .trim()
        .uppercase(Locale.ROOT)
    val deviceTypeLabel = deviceSpec?.formattedDeviceTypeLabel()?.takeIf { it.isNotBlank() }
        ?: cardState.deviceTypeLabel.ifBlank { "Smartphone" }
    val photoUri = deviceSpec?.imageUrl?.takeIf { it.isNotBlank() }
        ?: cardState.photoUri?.takeIf { it.isNotBlank() }
    val specs = cardState.specs

    val verifiedDisplayPill = remember(deviceSpec) {
        deviceSpec?.formattedScreenSizeAndType()?.takeIf { it.isNotBlank() }
    }
    val verifiedDimensionsPill = remember(deviceSpec) {
        deviceSpec?.formattedDimensionsPill()
    }
    val verifiedCutoutPill = remember(deviceSpec) {
        deviceSpec?.formattedCutoutLabel()
    }

    val hasAnyTopSpecPills = !verifiedDisplayPill.isNullOrBlank() ||
        !verifiedDimensionsPill.isNullOrBlank() ||
        !verifiedCutoutPill.isNullOrBlank()

    val detailGroups = remember(deviceSpec) {
        if (deviceSpec == null) {
            emptyList()
        } else {
            val groups = ArrayList<SpecDetailGroup>(5)

            val displayRows = listOfNotNull(
                deviceSpec.resolution?.takeIf { it.isNotBlank() }?.let { "Resolution" to it },
                deviceSpec.refreshRate?.takeIf { it.isNotBlank() }?.let { "Refresh rate" to it },
                deviceSpec.formattedEdgeLabel()?.takeIf { it.isNotBlank() }?.let { "Flat / curved" to it },
                deviceSpec.protectionGlass?.takeIf { it.isNotBlank() }?.let { "Protection glass" to it }
            )
            if (displayRows.isNotEmpty()) {
                groups.add(SpecDetailGroup("Display", displayRows))
            }

            val performanceRows = listOfNotNull(
                deviceSpec.processor?.takeIf { it.isNotBlank() }?.let { "Processor" to it },
                deviceSpec.ramStorage?.takeIf { it.isNotBlank() }?.let { "RAM & storage" to it }
            )
            if (performanceRows.isNotEmpty()) {
                groups.add(SpecDetailGroup("Performance", performanceRows))
            }

            val cameraRows = listOfNotNull(
                deviceSpec.rearCamera?.takeIf { it.isNotBlank() }?.let { "Rear camera" to it },
                deviceSpec.frontCamera?.takeIf { it.isNotBlank() }?.let { "Front camera" to it }
            )
            if (cameraRows.isNotEmpty()) {
                groups.add(SpecDetailGroup("Camera", cameraRows))
            }

            val batteryRows = listOfNotNull(
                deviceSpec.batteryCharging?.takeIf { it.isNotBlank() }?.let { "Battery & charging" to it }
            )
            if (batteryRows.isNotEmpty()) {
                groups.add(SpecDetailGroup("Battery and charging", batteryRows))
            }

            val otherRows = listOfNotNull(
                deviceSpec.networkSupport?.takeIf { it.isNotBlank() }?.let { "4G / 5G" to it },
                deviceSpec.weight?.takeIf { it.isNotBlank() }?.let { "Weight" to it },
                deviceSpec.colours?.takeIf { it.isNotBlank() }?.let { "Colours" to it },
                deviceSpec.launchDate?.takeIf { it.isNotBlank() }?.let { "Launch date" to it },
                deviceSpec.indiaPrice?.takeIf { it.isNotBlank() }?.let { "India price" to it }
            )
            if (otherRows.isNotEmpty()) {
                groups.add(SpecDetailGroup("Other", otherRows))
            }

            groups
        }
    }

    var moreDetailsExpanded by rememberSaveable(cardState.query, specs?.deviceUrl) {
        mutableStateOf(false)
    }

    val showTopSkeleton = (isDetailsLoading || cardState.isLoading) && !hasAnyTopSpecPills
    val detailsAlpha by animateFloatAsState(
        targetValue = if (showTopSkeleton) 0.72f else 1f,
        animationSpec = tween(durationMillis = 200),
        label = "details_fade_alpha"
    )
    val shimmerProgress = rememberNeoShimmerProgress()
    val skeletonTint = colors.secondaryCard.copy(
        alpha = 0.55f + 0.35f * kotlin.math.abs(shimmerProgress % 1f)
    )

    val coilImageRequest = remember(photoUri, context) {
        if (photoUri == null) {
            null
        } else {
            ImageRequest.Builder(context)
                .data(photoUri)
                .addHeader("User-Agent", GsmArenaRepository.userAgentForImageUrl(photoUri))
                .addHeader("Referer", GsmArenaRepository.refererForImageUrl(photoUri))
                .crossfade(200)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        }
    }

    var photoLoadTimedOut by remember(cardState.query, photoUri) { mutableStateOf(false) }
    var photoLoadedSuccessfully by remember(cardState.query, photoUri) { mutableStateOf(false) }
    val photoFadeAlpha by animateFloatAsState(
        targetValue = if (photoLoadedSuccessfully) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "photo_fade_alpha"
    )

    LaunchedEffect(cardState.query, photoUri, cardState.isLoading, isDetailsLoading, photoLoadedSuccessfully) {
        if (!photoLoadedSuccessfully && !photoLoadTimedOut &&
            (photoUri != null || cardState.isLoading || isDetailsLoading)
        ) {
            delay(photoTimeoutMs)
            if (!photoLoadedSuccessfully) {
                photoLoadTimedOut = true
            }
        }
    }

    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(durationMillis = 200))
            .testTag("compact_device_spec_card"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(13.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Left: Fixed-size 64x86dp photo frame (skeleton -> 200ms fade-in -> tap to zoom) OR "View photo" button after 10s
                if (coilImageRequest != null && photoUri != null && !photoLoadTimedOut) {
                    val lightboxSubtitle = listOfNotNull(
                        displayBrand.takeIf { it.isNotBlank() },
                        verifiedDisplayPill ?: specs?.screenSize?.takeIf { it.isNotBlank() },
                        verifiedDimensionsPill
                    ).joinToString(" • ")

                    Surface(
                        onClick = { onPhotoClick(photoUri, displayTitle, lightboxSubtitle) },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .size(width = 64.dp, height = 86.dp)
                            .testTag("spec_header_photo")
                    ) {
                        SubcomposeAsyncImage(
                            model = coilImageRequest,
                            contentDescription = "Photo of $displayTitle — tap to zoom",
                            contentScale = ContentScale.Fit,
                            filterQuality = FilterQuality.High,
                            onSuccess = {
                                photoLoadedSuccessfully = true
                                photoLoadTimedOut = false
                            },
                            onError = {
                                photoLoadTimedOut = true
                            },
                            loading = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(skeletonTint),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .testTag("photo_loading_spinner"),
                                        strokeWidth = 2.dp,
                                        color = colors.accent
                                    )
                                }
                            },
                            error = {
                                ViewPhotoFallbackContent(
                                    displayTitle = displayTitle,
                                    onClick = { onViewPhotoClick(displayTitle) }
                                )
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp)
                                .alpha(if (photoLoadedSuccessfully) photoFadeAlpha else 1f)
                        )
                    }
                } else {
                    Surface(
                        onClick = { onViewPhotoClick(displayTitle) },
                        shape = RoundedCornerShape(10.dp),
                        color = colors.secondaryCard,
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.38f)),
                        modifier = Modifier
                            .size(width = 64.dp, height = 86.dp)
                            .testTag("spec_header_photo")
                    ) {
                        if ((cardState.isLoading || isDetailsLoading) && !photoLoadTimedOut) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(skeletonTint),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .testTag("photo_loading_spinner"),
                                    strokeWidth = 2.dp,
                                    color = colors.accent
                                )
                            }
                        } else {
                            ViewPhotoFallbackContent(
                                displayTitle = displayTitle,
                                onClick = null
                            )
                        }
                    }
                }

                // Right: Name + Brand + Top Display/Dimensions/Cutout pills (or fixed-size skeleton while loading)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .alpha(detailsAlpha),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = displayTitle,
                        style = NeoTextStyles.CardTitle.copy(
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (displayBrand.isNotBlank() && !displayBrand.equals(displayTitle, ignoreCase = true)) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.accentContainer,
                                modifier = Modifier.testTag("spec_header_brand_pill")
                            ) {
                                Text(
                                    text = displayBrand,
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.4.sp
                                    ),
                                    color = colors.onAccentContainer,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }

                        if (!verifiedDisplayPill.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.secondaryCard,
                                border = BorderStroke(0.8.dp, colors.accent.copy(alpha = 0.35f)),
                                modifier = Modifier.testTag("spec_header_display_pill")
                            ) {
                                Text(
                                    text = verifiedDisplayPill,
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        } else if (!showTopSkeleton) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.secondaryCard,
                                border = BorderStroke(0.8.dp, colors.border)
                            ) {
                                Text(
                                    text = deviceTypeLabel,
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }

                        if (!verifiedDimensionsPill.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.secondaryCard,
                                border = BorderStroke(0.8.dp, colors.border),
                                modifier = Modifier.testTag("spec_header_dimensions_pill")
                            ) {
                                Text(
                                    text = verifiedDimensionsPill,
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }

                        if (!verifiedCutoutPill.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.secondaryCard,
                                border = BorderStroke(0.8.dp, colors.border),
                                modifier = Modifier.testTag("spec_header_cutout_pill")
                            ) {
                                Text(
                                    text = verifiedCutoutPill,
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    val partsAction = onFindSpareParts ?: onCheckDisplayCombo
                    if ((partsAction != null || onFindCover != null) && displayTitle.isNotBlank()) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (partsAction != null) {
                                Surface(
                                    onClick = { partsAction(displayTitle) },
                                    shape = CircleShape,
                                    color = colors.accent.copy(alpha = 0.12f),
                                    border = BorderStroke(0.8.dp, colors.accent.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("check_display_combo_pill")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Build,
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "Spare Parts →",
                                            style = NeoTextStyles.MonoSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = 0.sp
                                            ),
                                            color = colors.accent,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            if (onFindCover != null) {
                                Surface(
                                    onClick = { onFindCover(displayTitle) },
                                    shape = CircleShape,
                                    color = colors.accent.copy(alpha = 0.12f),
                                    border = BorderStroke(0.8.dp, colors.accent.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("check_cover_pill")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Shield,
                                            contentDescription = null,
                                            tint = colors.accent,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "Covers →",
                                            style = NeoTextStyles.MonoSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = 0.sp
                                            ),
                                            color = colors.accent,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Fixed-height skeleton pills while specs load so card height doesn't jump
                    if (showTopSkeleton) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("spec_header_skeleton"),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 112.dp, height = 22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(skeletonTint)
                            )
                            Box(
                                modifier = Modifier
                                    .size(width = 86.dp, height = 22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(skeletonTint)
                            )
                        }
                    }
                }
            }

            // "More details" button (or fixed-size 44dp skeleton placeholder while details load)
            if (detailGroups.isNotEmpty()) {
                Surface(
                    onClick = { moreDetailsExpanded = !moreDetailsExpanded },
                    shape = RoundedCornerShape(10.dp),
                    color = colors.secondaryCard,
                    border = BorderStroke(0.9.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("toggle_more_details_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = if (moreDetailsExpanded) "Hide details" else "More details",
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.accent
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Icon(
                            imageVector = if (moreDetailsExpanded) {
                                Icons.Default.KeyboardArrowUp
                            } else {
                                Icons.Default.KeyboardArrowDown
                            },
                            contentDescription = if (moreDetailsExpanded) "Collapse details" else "Expand details",
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = moreDetailsExpanded,
                    enter = fadeIn(tween(200)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(180)) + shrinkVertically(tween(180))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("more_details_container"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        detailGroups.forEach { group ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.secondaryCard,
                                border = BorderStroke(0.8.dp, colors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = group.title.uppercase(Locale.ROOT),
                                        style = NeoTextStyles.MonoSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.5.sp
                                        ),
                                        color = colors.accent
                                    )
                                    group.rows.forEach { (label, value) ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Text(
                                                text = label,
                                                style = NeoTextStyles.MonoSmall.copy(
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = colors.textSecondary,
                                                modifier = Modifier.widthIn(min = 104.dp, max = 116.dp)
                                            )
                                            Text(
                                                text = value,
                                                style = NeoTextStyles.Body.copy(
                                                    fontSize = 12.5.sp,
                                                    lineHeight = 17.sp,
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                color = colors.textPrimary,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (isDetailsLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(skeletonTint)
                        .testTag("more_details_skeleton_button")
                )
            }
        }
    }
}

@Composable
private fun ViewPhotoFallbackContent(
    displayTitle: String,
    onClick: (() -> Unit)?
) {
    val colors = NeoTheme.colors
    val clickMod = if (onClick != null) {
        Modifier
            .fillMaxSize()
            .background(colors.secondaryCard)
            .clickable(onClick = onClick)
    } else {
        Modifier.fillMaxSize()
    }
    Column(
        modifier = clickMod
            .padding(horizontal = 6.dp, vertical = 8.dp)
            .testTag("view_photo_fallback_button"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.ImageSearch,
            contentDescription = "View photo of $displayTitle",
            tint = colors.accent,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = "View photo",
            style = NeoTextStyles.MonoSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 12.sp
            ),
            color = colors.accent,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

/**
 * Single merged glass-group card displaying its glass types as small neutral labels
 * (e.g. `300C BDL`, `AG`, `Privacy`, `HD`) above uniform dark compatible model chips
 * without stars, without blue highlights, and without repeating the searched model.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MergedGlassGroupCard(
    group: MergedGlassGroup,
    groupIndex: Int,
    cardRadius: androidx.compose.ui.unit.Dp,
    onModelClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("merged_glass_group_card_$groupIndex"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (group.glassLabels.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("merged_glass_labels_$groupIndex"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    group.glassLabels.forEachIndexed { labelIdx, label ->
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = colors.secondaryCard,
                            border = BorderStroke(0.8.dp, colors.border),
                            modifier = Modifier.testTag("glass_label_${groupIndex}_$labelIdx")
                        ) {
                            Text(
                                text = label,
                                style = NeoTextStyles.MonoSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.2.sp
                                ),
                                color = colors.textSecondary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (group.models.isEmpty()) {
                Text(
                    text = "No other shared models",
                    style = NeoTextStyles.Body.copy(fontSize = 13.sp),
                    color = colors.textSecondary
                )
            } else {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("merged_models_list_$groupIndex"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    group.models.forEachIndexed { modelIdx, modelName ->
                        Surface(
                            onClick = { onModelClick(modelName) },
                            shape = RoundedCornerShape(10.dp),
                            color = colors.secondaryCard,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("merged_model_chip_${groupIndex}_$modelIdx")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = modelName,
                                    style = NeoTextStyles.Body.copy(
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontSize = 13.5.sp,
                                        lineHeight = 17.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 2,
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

/**
 * Single Copy, WhatsApp, and Share action row for all merged results.
 */
@Composable
private fun MergedResultsActionRow(
    cardRadius: androidx.compose.ui.unit.Dp,
    onCopy: () -> Unit,
    onWhatsApp: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("merged_results_action_row"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NeoSecondaryButton(
                text = "Copy",
                leadingIcon = Icons.Default.ContentCopy,
                onClick = onCopy,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("results_copy_button"),
                contentPadding = PaddingValues(horizontal = 6.dp)
            )
            NeoSecondaryButton(
                text = "WhatsApp",
                leadingIcon = Icons.AutoMirrored.Filled.Chat,
                onClick = onWhatsApp,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("results_whatsapp_button"),
                contentPadding = PaddingValues(horizontal = 6.dp)
            )
            NeoSecondaryButton(
                text = "Share",
                leadingIcon = Icons.Default.Share,
                onClick = onShare,
                modifier = Modifier
                    .weight(0.9f)
                    .height(48.dp)
                    .testTag("results_share_button"),
                contentPadding = PaddingValues(horizontal = 6.dp)
            )
        }
    }
}

@Composable
private fun UnifiedSectionEmptyOrErrorCard(
    title: String,
    subtitle: String,
    retryLabel: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    NeoCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NeoDimens.CardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title,
                    style = NeoTextStyles.CardTitle.copy(fontSize = 14.5.sp),
                    color = colors.textPrimary
                )
                Text(
                    text = subtitle,
                    style = NeoTextStyles.Body.copy(fontSize = 12.5.sp),
                    color = colors.textSecondary
                )
            }
            NeoSecondaryButton(
                text = retryLabel,
                leadingIcon = Icons.Default.Refresh,
                onClick = onRetry,
                modifier = Modifier.height(40.dp),
                contentPadding = PaddingValues(horizontal = 10.dp)
            )
        }
    }
}
