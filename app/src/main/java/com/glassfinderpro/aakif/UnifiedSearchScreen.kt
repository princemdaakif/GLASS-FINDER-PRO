package com.glassfinderpro.aakif

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TabletAndroid
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.glassfinderpro.aakif.ui.NeoCard
import com.glassfinderpro.aakif.ui.NeoDivider
import com.glassfinderpro.aakif.ui.NeoHomeReadyCard
import com.glassfinderpro.aakif.ui.NeoIconButton
import com.glassfinderpro.aakif.ui.NeoSecondaryButton
import com.glassfinderpro.aakif.ui.NeoSkeletonShimmerCard
import com.glassfinderpro.aakif.ui.rememberNeoShimmerProgress
import com.glassfinderpro.aakif.ui.theme.AccentAmber
import com.glassfinderpro.aakif.ui.theme.AccentEmerald
import com.glassfinderpro.aakif.ui.theme.CatalogLayoutMode
import com.glassfinderpro.aakif.ui.theme.NeoDimens
import com.glassfinderpro.aakif.ui.theme.NeoTextStyles
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.SpaceGroteskFontFamily
import com.glassfinderpro.aakif.ui.theme.performConfiguredHaptic
import kotlinx.coroutines.launch
import java.util.Locale

private enum class AiOutputDisplayMode {
    CHIP_CLOUD,
    BULLET_LIST
}

private fun formatUnifiedLatencyBadge(latencyMs: Long, fromCache: Boolean): String {
    if (fromCache) return "CACHED"
    val seconds = latencyMs / 1000.0
    return if (seconds < 0.1) "${latencyMs}ms" else String.format(Locale.US, "%.1fs", seconds)
}

private fun shouldShowFallbackBanner(resolution: SearchResolutionInfo?): Boolean {
    if (resolution == null) return false
    val reason = resolution.fallbackReason?.trim().orEmpty()
    if (reason.isEmpty() || reason.contains("exact", ignoreCase = true)) return false
    val origNorm = SmartQueryEngine.normalizeAlphanumeric(resolution.originalQuery)
    val matchedNorm = SmartQueryEngine.normalizeAlphanumeric(resolution.matchedQuery)
    return matchedNorm.isNotEmpty() && matchedNorm != origNorm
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
    onDeleteRecentSearch: (String) -> Unit,
    onClearAllRecentSearches: () -> Unit,
    onSearchQuery: (String) -> Unit,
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
    modifier: Modifier = Modifier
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
    var aiDisplayMode by rememberSaveable { mutableStateOf(AiOutputDisplayMode.CHIP_CLOUD) }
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

    val onNoOpProductShare = remember { { _: ProductItem -> } }
    val onNoOpNEMinuteShare = remember { { _: NEMinuteItem -> } }

    fun buildAiSharePayload(resp: AiCompatibilityResponse): String = buildString {
        appendLine("Tempered Glass Match for ${resp.normalizedQuery.uppercase(Locale.ROOT)}")
        appendLine("Source: ${resp.respondingAiName}")
        val basicSpec = uiState.selectedDeviceSpec ?: resp.heroSpec?.toBasicDeviceSpec()
        val dimText = basicSpec?.formattedDimensionsPill()
        if (basicSpec != null && dimText != null) {
            appendLine(
                "Dimensions: $dimText • ${basicSpec.formattedDisplayPill()} (${basicSpec.formattedDeviceTypeLabel()})"
            )
        } else {
            resp.specSummary?.let { appendLine("Display Spec: $it") }
        }
        appendLine()
        appendLine("★ ${resp.normalizedQuery.uppercase(Locale.ROOT)}")
        resp.matchedModels.forEach { appendLine("- $it") }
        appendLine()
        append("— Glass Finder by AAKIF")
    }.trim()

    fun shareAiSystem(resp: AiCompatibilityResponse) {
        val text = buildAiSharePayload(resp)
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

    val onShareAllMeibo = remember(
        uiState.meiboProducts,
        includeDetailsShare,
        shareAllSeparator,
        shareMethod,
        context,
        view,
        uiConfig.hapticStrength
    ) {
        {
            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
            val cardsList = uiState.meiboProducts.map {
                CardShareData(
                    productName = it.title,
                    modelCode = it.title,
                    category = it.categoryTitle.ifEmpty { null },
                    compatibleModels = it.mobiles
                )
            }
            val msg = formatShareAllResultsText(
                cards = cardsList,
                includeDetails = includeDetailsShare,
                separatorStyle = shareAllSeparator
            )
            executeAppShare(context, msg, shareMethod)
        }
    }

    val onShareAllNEMinute = remember(
        uiState.neMinuteItems,
        includeDetailsShare,
        shareAllSeparator,
        shareMethod,
        context,
        view,
        uiConfig.hapticStrength
    ) {
        {
            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
            val cardsList = uiState.neMinuteItems.map { itm ->
                val devs = if (itm.deviceGroups.isNotEmpty()) {
                    itm.deviceGroups.flatMap { it.devices }
                } else {
                    itm.compatibleDevices
                }
                CardShareData(
                    productName = "NE-Minute Temper",
                    modelCode = itm.title,
                    category = itm.type.ifEmpty { null },
                    compatibleModels = devs
                )
            }
            val msg = formatShareAllResultsText(
                cards = cardsList,
                includeDetails = includeDetailsShare,
                separatorStyle = shareAllSeparator
            )
            executeAppShare(context, msg, shareMethod)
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
                // Clean Home / Empty State before searching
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
                    if (uiState.meiboCategories.isNotEmpty()) {
                        item(key = "home_meibo_categories", contentType = "category_row") {
                            CategoryChipRow(
                                categories = uiState.meiboCategories,
                                selectedCategoryId = uiState.selectedMeiboCategoryId,
                                onCategorySelected = onSelectMeiboCategory
                            )
                        }
                    }

                    if (recentSearches.isNotEmpty()) {
                        item(key = "home_recent_searches", contentType = "recent_searches_card") {
                            RecentSearchesHomeCard(
                                recentSearches = recentSearches,
                                cardRadius = cardRadius,
                                onSearchClick = { query ->
                                    performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                    onSearchQuery(query)
                                },
                                onDeleteClick = { query ->
                                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                                    onDeleteRecentSearch(query)
                                },
                                onClearAllClick = {
                                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                                    onClearAllRecentSearches()
                                }
                            )
                        }
                    }

                    item(key = "home_ready_card", contentType = "home_ready") {
                        NeoHomeReadyCard(
                            readyStickerText = "MEIBO + NE-MINUTE · INSTANT LOCAL INDEX",
                            pinnedItems = pinnedItems,
                            onPinnedClick = { pinned ->
                                performConfiguredHaptic(view, uiConfig.hapticStrength)
                                onSearchQuery(pinned.searchQuery.ifBlank { pinned.title })
                            },
                            onCopyPinnedClick = { pinned ->
                                val copyStr = if (pinned.models.isNotEmpty()) {
                                    "Compatible: ${pinned.models.joinToString(", ")}"
                                } else {
                                    pinned.title
                                }
                                onCopyText(copyStr)
                            },
                            onUnpinClick = onUnpinItem,
                            onQuickTryClick = { sample ->
                                performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                onSearchQuery(sample)
                            }
                        )
                    }
                }
            } else {
                val effectiveCardLayoutMode = if (layoutMode == CatalogLayoutMode.GRID_2_COL) {
                    CatalogLayoutMode.LIST
                } else {
                    layoutMode
                }

                val meiboHighlight = remember(uiState.activeQuery, uiState.meiboResolution) {
                    uiState.meiboResolution?.matchedQuery?.takeIf { it.isNotBlank() } ?: uiState.activeQuery
                }
                val neMinuteHighlight = remember(uiState.activeQuery, uiState.neMinuteResolution) {
                    uiState.neMinuteResolution?.matchedQuery?.takeIf { it.isNotBlank() } ?: uiState.activeQuery
                }
                val activeTab = if (uiState.hasSearched) uiState.selectedCatalogTab else CatalogApiTab.MEIBO
                val aiSuccessResponse = (uiState.aiState as? AiResponseUiState.Success)?.response
                val chipRows = remember(aiSuccessResponse, aiDisplayMode) {
                    if (aiSuccessResponse != null && aiDisplayMode == AiOutputDisplayMode.CHIP_CLOUD) {
                        aiSuccessResponse.matchedModels.chunked(2)
                    } else {
                        emptyList()
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("unified_results_list"),
                    contentPadding = PaddingValues(
                        start = NeoDimens.ScreenPadding,
                        end = NeoDimens.ScreenPadding,
                        top = 4.dp,
                        bottom = navBarBottomPadding + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    // ==============================================================
                    // TOP SECTION: DIRECT GSMARENA MODEL CARD + COMPATIBLE MODELS
                    // ==============================================================
                    if (uiState.hasSearched) {
                        item(key = "top_device_spec_header", contentType = "device_spec_header") {
                            CompactDeviceSpecHeaderCard(
                                cardState = uiState.gsmArenaCardState,
                                fallbackTitle = uiState.activeQuery,
                                cardRadius = cardRadius,
                                onPhotoClick = { url, title, subtitle ->
                                    onOpenImage(url, title, subtitle)
                                },
                                onViewOnGsmArena = { searchUrl ->
                                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                                    try {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(searchUrl))
                                        )
                                    } catch (_: Throwable) {
                                        showSnackbar("Could not open browser for GSMArena")
                                    }
                                },
                                modifier = Modifier.padding(bottom = 12.dp)
                            )
                        }

                        when (val aiState = uiState.aiState) {
                            is AiResponseUiState.Idle -> Unit

                            is AiResponseUiState.Loading -> {
                                item(key = "top_ai_loading_banner", contentType = "ai_loading") {
                                    AiResponseLoadingCard(
                                        query = aiState.query.ifBlank { uiState.activeQuery },
                                        subtitle = aiState.stageSubtitle,
                                        cardRadius = cardRadius,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                                item(key = "top_ai_loading_shimmer", contentType = "shimmer") {
                                    val shimmerProgress = rememberNeoShimmerProgress()
                                    NeoSkeletonShimmerCard(
                                        shimmerProgress = shimmerProgress,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            }

                            is AiResponseUiState.Error -> {
                                item(key = "top_ai_error", contentType = "error_card") {
                                    UnifiedSectionEmptyOrErrorCard(
                                        title = "Catalog lookup paused",
                                        subtitle = aiState.message,
                                        retryLabel = "Retry",
                                        onRetry = onRetryAi,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            }

                            is AiResponseUiState.Success -> {
                                val resp = aiState.response

                                item(key = "compat_models_header", contentType = "compat_header") {
                                    CompatibleModelsHeaderCard(
                                        response = resp,
                                        displayMode = aiDisplayMode,
                                        onToggleDisplayMode = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            aiDisplayMode = if (aiDisplayMode == AiOutputDisplayMode.CHIP_CLOUD) {
                                                AiOutputDisplayMode.BULLET_LIST
                                            } else {
                                                AiOutputDisplayMode.CHIP_CLOUD
                                            }
                                        },
                                        onRefresh = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            onRetryAi()
                                        },
                                        cardRadius = cardRadius,
                                        modifier = Modifier.padding(
                                            bottom = if (resp.matchedModels.isEmpty()) 8.dp else 8.dp
                                        )
                                    )
                                }

                                if (resp.matchedModels.isEmpty()) {
                                    item(key = "compat_models_empty", contentType = "compat_empty") {
                                        NeoCard(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 8.dp)
                                                .testTag("compat_empty_card"),
                                            cornerRadius = cardRadius,
                                            backgroundColor = colors.card,
                                            contentPadding = PaddingValues(14.dp)
                                        ) {
                                            Text(
                                                text = "No match found",
                                                style = NeoTextStyles.Body.copy(
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                color = colors.textSecondary
                                            )
                                        }
                                    }
                                } else if (aiDisplayMode == AiOutputDisplayMode.CHIP_CLOUD) {
                                    itemsIndexed(
                                        items = chipRows,
                                        key = { rowIdx, pair -> "compat_chip_row_${rowIdx}_${pair.firstOrNull().orEmpty()}" },
                                        contentType = { _, _ -> "compat_chip_row" }
                                    ) { rowIdx, pair ->
                                        CompatibleModelLazyChipRow(
                                            models = pair,
                                            baseIndex = rowIdx * 2,
                                            searchedNormalized = resp.normalizedQuery,
                                            onChipClick = { model ->
                                                performConfiguredHaptic(view, uiConfig.hapticStrength)
                                                onSearchQuery(model)
                                            },
                                            modifier = Modifier.padding(bottom = 7.dp)
                                        )
                                    }
                                } else {
                                    itemsIndexed(
                                        items = resp.matchedModels,
                                        key = { idx, modelName -> "compat_bullet_${idx}_$modelName" },
                                        contentType = { _, _ -> "compat_bullet_row" }
                                    ) { idx, modelName ->
                                        CompatibleModelLazyBulletRow(
                                            index = idx,
                                            modelName = modelName,
                                            onClick = {
                                                performConfiguredHaptic(view, uiConfig.hapticStrength)
                                                onSearchQuery(modelName)
                                            },
                                            modifier = Modifier.padding(bottom = 6.dp)
                                        )
                                    }
                                }

                                item(key = "compat_models_footer", contentType = "compat_footer") {
                                    CompatibleModelsActionFooter(
                                        cardRadius = cardRadius,
                                        onCopyList = {
                                            val bullets = resp.rawText.ifBlank {
                                                resp.matchedModels.joinToString("\n") { "- $it" }
                                            }
                                            onCopyText(bullets.ifBlank { "No match found" })
                                        },
                                        onWhatsApp = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                            shareToWhatsApp(context, buildAiSharePayload(resp))
                                        },
                                        onShare = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                            shareAiSystem(resp)
                                        },
                                        modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
                                    )
                                }
                            }
                        }
                    }

                    // ==============================================================
                    // BOTTOM SECTION: SLEEK 2-TAB CATALOG SWITCHER (MEIBO | NE-MINUTE)
                    // ==============================================================
                    item(key = "catalog_segmented_switcher", contentType = "catalog_tab_bar") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    top = if (uiState.hasSearched) 4.dp else 0.dp,
                                    bottom = 12.dp
                                ),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CatalogSegmentedTabBar(
                                selectedTab = activeTab,
                                meiboCount = uiState.meiboProducts.size,
                                isMeiboLoading = uiState.isMeiboLoading,
                                neMinuteCount = uiState.neMinuteItems.size,
                                isNEMinuteLoading = uiState.isNEMinuteLoading,
                                showNEMinuteTab = uiState.hasSearched,
                                onSelectTab = { tab ->
                                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                                    onSelectCatalogTab(tab)
                                }
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (activeTab == CatalogApiTab.MEIBO) {
                                        "MEIBO FACTORY CATALOG"
                                    } else {
                                        "NE-MINUTE FACTORY CATALOG"
                                    },
                                    style = NeoTextStyles.MonoSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp
                                    ),
                                    color = colors.textSecondary
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (activeTab == CatalogApiTab.MEIBO) {
                                        NeoIconButton(
                                            icon = if (effectiveCardLayoutMode == CatalogLayoutMode.COMPACT) {
                                                Icons.Default.ViewAgenda
                                            } else {
                                                Icons.Default.GridView
                                            },
                                            contentDescription = "Switch card density",
                                            onClick = onCycleLayoutMode,
                                            size = 34.dp,
                                            iconSize = 16.dp
                                        )
                                        NeoIconButton(
                                            icon = if (uiState.meiboProducts.isNotEmpty()) Icons.Default.Share else Icons.Default.Refresh,
                                            contentDescription = if (uiState.meiboProducts.isNotEmpty()) "Share all Meibo results" else "Retry Meibo",
                                            onClick = if (uiState.meiboProducts.isNotEmpty()) onShareAllMeibo else onRetryMeibo,
                                            size = 34.dp,
                                            iconSize = 16.dp
                                        )
                                    } else {
                                        NeoIconButton(
                                            icon = if (uiState.neMinuteItems.isNotEmpty()) Icons.Default.Share else Icons.Default.Refresh,
                                            contentDescription = if (uiState.neMinuteItems.isNotEmpty()) "Share all NE-Minute results" else "Retry NE-Minute",
                                            onClick = if (uiState.neMinuteItems.isNotEmpty()) onShareAllNEMinute else onRetryNEMinute,
                                            size = 34.dp,
                                            iconSize = 16.dp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ==============================================================
                    // ACTIVE CATALOG TAB CONTENT (INSTANT 0ms SWITCH)
                    // ==============================================================
                    if (activeTab == CatalogApiTab.MEIBO) {
                        if (uiState.meiboCategories.isNotEmpty()) {
                            item(key = "tab_meibo_categories", contentType = "category_row") {
                                CategoryChipRow(
                                    categories = uiState.meiboCategories,
                                    selectedCategoryId = uiState.selectedMeiboCategoryId,
                                    onCategorySelected = onSelectMeiboCategory,
                                    modifier = Modifier.padding(bottom = 12.dp)
                                )
                            }
                        }

                        if (uiState.meiboProducts.isNotEmpty() && shouldShowFallbackBanner(uiState.meiboResolution)) {
                            uiState.meiboResolution?.let { res ->
                                item(key = "tab_meibo_fallback", contentType = "fallback_banner") {
                                    NeoFallbackMatchBanner(
                                        resolution = res,
                                        onQueryChipClick = onSearchQuery,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            }
                        }

                        when {
                            uiState.isMeiboLoading && uiState.meiboProducts.isEmpty() -> {
                                item(key = "tab_meibo_shimmer_1", contentType = "shimmer") {
                                    val shimmerProgress = rememberNeoShimmerProgress()
                                    NeoSkeletonShimmerCard(
                                        shimmerProgress = shimmerProgress,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                                item(key = "tab_meibo_shimmer_2", contentType = "shimmer") {
                                    val shimmerProgress = rememberNeoShimmerProgress()
                                    NeoSkeletonShimmerCard(
                                        shimmerProgress = shimmerProgress,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            }

                            uiState.meiboError != null && uiState.meiboProducts.isEmpty() -> {
                                item(key = "tab_meibo_error", contentType = "error_card") {
                                    AirplaneModeAlertCard(
                                        onRetry = onRetryMeibo,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            }

                            uiState.meiboProducts.isEmpty() -> {
                                item(key = "tab_meibo_empty", contentType = "empty_card") {
                                    UnifiedSectionEmptyOrErrorCard(
                                        title = "No Meibo entry found",
                                        subtitle = if (uiState.activeQuery.isNotBlank()) {
                                            "No tempered glass matched \"${uiState.activeQuery}\" in Meibo Catalog."
                                        } else {
                                            "No items found in this Meibo category."
                                        },
                                        retryLabel = "Retry Meibo",
                                        onRetry = onRetryMeibo,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            }

                            else -> {
                                items(
                                    items = uiState.meiboProducts,
                                    key = { "meibo_${it.id}" },
                                    contentType = { "meibo_product_card" }
                                ) { product ->
                                    val itemMod = if (!uiConfig.animationsDisabled) {
                                        Modifier.padding(bottom = 12.dp).animateItem()
                                    } else {
                                        Modifier.padding(bottom = 12.dp)
                                    }
                                    ProductCard(
                                        product = product,
                                        searchHighlight = meiboHighlight,
                                        includeDetails = includeDetailsShare,
                                        shareMethod = shareMethod,
                                        onCopyClick = onCopyText,
                                        onShareClick = onNoOpProductShare,
                                        onModelSearch = onSearchQuery,
                                        isPinned = pinnedIds.contains("meibo_${product.id}"),
                                        onTogglePin = { onTogglePinProduct(product) },
                                        onImageClick = onOpenImage,
                                        layoutMode = effectiveCardLayoutMode,
                                        modifier = itemMod
                                    )
                                }
                            }
                        }
                    } else {
                        // TAB 2: NE-MINUTE CATALOG
                        if (uiState.neMinuteItems.isNotEmpty() && shouldShowFallbackBanner(uiState.neMinuteResolution)) {
                            uiState.neMinuteResolution?.let { res ->
                                item(key = "tab_neminute_fallback", contentType = "fallback_banner") {
                                    NeoFallbackMatchBanner(
                                        resolution = res,
                                        onQueryChipClick = onSearchQuery,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            }
                        }

                        when {
                            uiState.isNEMinuteLoading && uiState.neMinuteItems.isEmpty() -> {
                                item(key = "tab_neminute_shimmer_1", contentType = "shimmer") {
                                    val shimmerProgress = rememberNeoShimmerProgress()
                                    NeoSkeletonShimmerCard(
                                        shimmerProgress = shimmerProgress,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                                item(key = "tab_neminute_shimmer_2", contentType = "shimmer") {
                                    val shimmerProgress = rememberNeoShimmerProgress()
                                    NeoSkeletonShimmerCard(
                                        shimmerProgress = shimmerProgress,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            }

                            uiState.neMinuteError != null && uiState.neMinuteItems.isEmpty() -> {
                                item(key = "tab_neminute_error", contentType = "error_card") {
                                    AirplaneModeAlertCard(
                                        onRetry = onRetryNEMinute,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            }

                            uiState.neMinuteItems.isEmpty() -> {
                                item(key = "tab_neminute_empty", contentType = "empty_card") {
                                    UnifiedSectionEmptyOrErrorCard(
                                        title = "No NE-Minute entry found",
                                        subtitle = "No tempered glass matched \"${uiState.activeQuery}\" in NE-Minute Catalog.",
                                        retryLabel = "Retry NE-Minute",
                                        onRetry = onRetryNEMinute,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                }
                            }

                            else -> {
                                items(
                                    items = uiState.neMinuteItems,
                                    key = { item -> "neminute_${item.title}_${item.type}_${item.imageUrl}" },
                                    contentType = { "neminute_product_card" }
                                ) { item ->
                                    val itemMod = if (!uiConfig.animationsDisabled) {
                                        Modifier.padding(bottom = 12.dp).animateItem()
                                    } else {
                                        Modifier.padding(bottom = 12.dp)
                                    }
                                    NEMinuteProductCard(
                                        item = item,
                                        searchHighlight = neMinuteHighlight,
                                        includeDetails = includeDetailsShare,
                                        shareMethod = shareMethod,
                                        onCopyClick = onCopyText,
                                        onShareClick = onNoOpNEMinuteShare,
                                        onModelSearch = onSearchQuery,
                                        isPinned = pinnedIds.contains("neminute_${item.title}_${item.type}"),
                                        onTogglePin = { onTogglePinNEMinute(item) },
                                        onImageClick = onOpenImage,
                                        layoutMode = effectiveCardLayoutMode,
                                        modifier = itemMod
                                    )
                                }
                            }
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
}

/**
 * Interactive Recent Searches card displayed on the Home / Empty Search state.
 * Displays up to 25 Room-persisted recent searches as tappable chips with individual × delete
 * buttons and a Clear All action in the header.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecentSearchesHomeCard(
    recentSearches: List<RecentSearch>,
    cardRadius: androidx.compose.ui.unit.Dp,
    onSearchClick: (String) -> Unit,
    onDeleteClick: (String) -> Unit,
    onClearAllClick: () -> Unit
) {
    val colors = NeoTheme.colors
    NeoCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recent_searches_home_card"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(14.dp)
    ) {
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
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "RECENT SEARCHES",
                    style = NeoTextStyles.MonoSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = colors.textPrimary
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colors.secondaryCard
                ) {
                    Text(
                        text = "${recentSearches.size}",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Surface(
                onClick = onClearAllClick,
                shape = RoundedCornerShape(8.dp),
                color = colors.secondaryCard,
                border = BorderStroke(0.8.dp, colors.border),
                modifier = Modifier.testTag("clear_all_recent_searches")
            ) {
                Text(
                    text = "Clear All",
                    style = NeoTextStyles.MonoSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            recentSearches.forEachIndexed { idx, item ->
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = colors.secondaryCard,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .testTag("recent_search_chip_$idx")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 11.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                    ) {
                        Text(
                            text = item.query,
                            style = NeoTextStyles.Body.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clickable { onSearchClick(item.query) }
                                .padding(vertical = 3.dp, horizontal = 2.dp)
                        )
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .clickable { onDeleteClick(item.query) }
                                .testTag("delete_recent_chip_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove ${item.query}",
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

/**
 * Sleek Material 3 Segmented 2-Tab Switcher (`Meibo (N)` | `NE-Minute (N)`) rendered directly below
 * the AI Response card. Switches instantaneously (0ms) with smooth animated color transitions.
 */
@Composable
private fun CatalogSegmentedTabBar(
    selectedTab: CatalogApiTab,
    meiboCount: Int,
    isMeiboLoading: Boolean,
    neMinuteCount: Int,
    isNEMinuteLoading: Boolean,
    showNEMinuteTab: Boolean,
    onSelectTab: (CatalogApiTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("catalog_segmented_tab_bar"),
        shape = RoundedCornerShape(14.dp),
        color = colors.secondaryCard,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CatalogSegmentTabItem(
                label = "Meibo",
                count = meiboCount,
                isLoading = isMeiboLoading && meiboCount == 0,
                selected = selectedTab == CatalogApiTab.MEIBO,
                icon = Icons.Default.Layers,
                accentColor = colors.accent,
                onClick = { onSelectTab(CatalogApiTab.MEIBO) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("catalog_tab_meibo")
            )

            if (showNEMinuteTab) {
                CatalogSegmentTabItem(
                    label = "NE-Minute",
                    count = neMinuteCount,
                    isLoading = isNEMinuteLoading && neMinuteCount == 0,
                    selected = selectedTab == CatalogApiTab.NE_MINUTE,
                    icon = Icons.Default.Speed,
                    accentColor = AccentEmerald,
                    onClick = { onSelectTab(CatalogApiTab.NE_MINUTE) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("catalog_tab_neminute")
                )
            }
        }
    }
}

@Composable
private fun CatalogSegmentTabItem(
    label: String,
    count: Int,
    isLoading: Boolean,
    selected: Boolean,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.card else Color.Transparent,
        animationSpec = tween(180),
        label = "tabContainer"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.45f) else Color.Transparent,
        animationSpec = tween(180),
        label = "tabBorder"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) colors.textPrimary else colors.textSecondary,
        animationSpec = tween(180),
        label = "tabText"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        color = containerColor,
        shadowElevation = if (selected) 2.dp else 0.dp,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.heightIn(min = 44.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accentColor else colors.textSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = NeoTextStyles.CardTitle.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 13.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = textColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 1.8.dp,
                    color = accentColor
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = if (selected) accentColor.copy(alpha = 0.16f) else colors.card.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = "$count",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (selected) accentColor else colors.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

/**
 * Balanced, non-overlapping AI loading status card:
 * - Left: 24.dp CircularProgressIndicator centered inside a 42.dp soft primary tonal circle
 * - Right: Title ("Glass Finder AI", 15.sp Bold) + 2-line status subtitle (13.sp)
 */
@Composable
private fun AiResponseLoadingCard(
    query: String,
    subtitle: String,
    cardRadius: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val statusLine = subtitle.ifBlank {
        "Searching Meibo & NE-Minute catalogs for \"$query\"..."
    }
    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_loading_card"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(colors.accentContainer)
                    .border(1.dp, colors.accent.copy(alpha = 0.22f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.5.dp,
                    color = colors.accent
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "Compatible Models",
                    style = NeoTextStyles.CardTitle.copy(
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = statusLine,
                    style = NeoTextStyles.Body.copy(
                        fontSize = 13.sp,
                        lineHeight = 17.sp
                    ),
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Top Model Card reading GSMArena web pages directly (no API keys or paid services):
 * - Left: 72.dp × 98.dp fitted photo frame loaded via Coil with User-Agent & Referer headers.
 * - Right: Model Name + Brand Badge + Smartphone/Tablet label, Screen Size & Dimensions first.
 * - Bottom: Resolution, Display Type, Launch Date, Chipset, Memory, Battery (omits missing fields).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactDeviceSpecHeaderCard(
    cardState: GsmArenaModelCardState,
    fallbackTitle: String,
    cardRadius: androidx.compose.ui.unit.Dp,
    onPhotoClick: (url: String, title: String, subtitle: String) -> Unit,
    onViewOnGsmArena: (searchUrl: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val uiConfig = NeoTheme.uiConfig
    val context = LocalContext.current

    val specs = cardState.specs
    val displayTitle = cardState.displayModelName.ifBlank { fallbackTitle }
    val displayBrand = cardState.displayBrand.trim().uppercase(Locale.ROOT)
    val deviceTypeLabel = cardState.deviceTypeLabel.ifBlank { "Smartphone" }
    val isTablet = deviceTypeLabel.equals("Tablet", ignoreCase = true)
    val placeholderIcon = if (isTablet) Icons.Default.TabletAndroid else Icons.Default.Smartphone

    val photoUri = cardState.photoUri?.takeIf { it.isNotBlank() }
    var isPhotoError by remember(photoUri) { mutableStateOf(false) }

    val isLoadingSkeleton = cardState.isLoading
    val shimmerProgress = if (isLoadingSkeleton) rememberNeoShimmerProgress() else 0f
    val shimmerModifier = if (!isLoadingSkeleton) {
        Modifier
    } else if (uiConfig.animationsDisabled) {
        Modifier.background(colors.secondaryCard)
    } else {
        val baseColor = colors.secondaryCard
        val highlightColor = colors.surfaceContainerHigh
        Modifier.drawWithCache {
            val w = size.width.coerceAtLeast(1f)
            val brush = Brush.linearGradient(
                colors = listOf(baseColor, highlightColor, baseColor),
                start = Offset(0f, 0f),
                end = Offset(w * 0.65f, size.height)
            )
            onDrawBehind {
                drawRect(color = baseColor)
                val shiftX = (shimmerProgress * 2f - 0.5f) * w
                translate(left = shiftX) {
                    drawRect(brush = brush)
                }
            }
        }
    }

    val priorityGlassSpecs = remember(specs) {
        buildList {
            specs?.screenSize?.takeIf { it.isNotBlank() }?.let { add("Screen Size" to it) }
            specs?.dimensions?.takeIf { it.isNotBlank() }?.let { add("Dimensions" to it) }
        }
    }

    val secondarySpecs = remember(specs) {
        buildList {
            specs?.resolution?.takeIf { it.isNotBlank() }?.let { add("Resolution" to it) }
            specs?.displayType?.takeIf { it.isNotBlank() }?.let { add("Display Type" to it) }
            specs?.launchDate?.takeIf { it.isNotBlank() }?.let { add("Launch Date" to it) }
            specs?.chipset?.takeIf { it.isNotBlank() }?.let { add("Chipset" to it) }
            specs?.memory?.takeIf { it.isNotBlank() }?.let { add("Memory" to it) }
            specs?.battery?.takeIf { it.isNotBlank() }?.let { add("Battery" to it) }
        }
    }

    val lightboxSubtitle = remember(specs, deviceTypeLabel) {
        listOfNotNull(
            specs?.screenSize?.takeIf { it.isNotBlank() },
            specs?.dimensions?.takeIf { it.isNotBlank() },
            deviceTypeLabel
        ).joinToString(" • ")
    }

    val showFallbackButton = !cardState.isLoading &&
        (cardState.showViewOnGsmArenaButton || specs == null || !specs.hasAnySpecs())
    val gsmArenaUrlToOpen = cardState.gsmArenaSearchUrl.ifBlank {
        GsmArenaModelCardRepository.buildSearchPageUrl(displayTitle)
    }

    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("compact_device_spec_card"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(13.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left: Fitted phone photo (no cropping, tap for full-screen with zoom)
            Box(
                modifier = Modifier
                    .size(width = 72.dp, height = 98.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                    .clickable(enabled = photoUri != null && !isPhotoError) {
                        photoUri?.let { uri ->
                            onPhotoClick(uri, displayTitle, lightboxSubtitle)
                        }
                    }
                    .padding(4.dp)
                    .testTag("spec_header_photo"),
                contentAlignment = Alignment.Center
            ) {
                when {
                    cardState.isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(7.dp))
                                .then(shimmerModifier)
                                .testTag("spec_photo_skeleton")
                        )
                    }

                    photoUri != null && !isPhotoError -> {
                        val headerImageRequest = remember(photoUri, context) {
                            ImageRequest.Builder(context)
                                .data(photoUri)
                                .apply {
                                    if (photoUri.startsWith("http", ignoreCase = true)) {
                                        addHeader("User-Agent", GSM_CARD_USER_AGENT)
                                        addHeader("Referer", "https://www.gsmarena.com/")
                                    }
                                }
                                .bitmapConfig(Bitmap.Config.ARGB_8888)
                                .allowHardware(true)
                                .precision(Precision.INEXACT)
                                .size(640, 860)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .crossfade(true)
                                .build()
                        }
                        AsyncImage(
                            model = headerImageRequest,
                            contentDescription = displayTitle,
                            contentScale = ContentScale.Fit,
                            filterQuality = FilterQuality.High,
                            onError = { err ->
                                Log.w(
                                    "CompactDeviceSpecCard",
                                    "Coil image load failed for url=$photoUri: ${err.result.throwable.message}"
                                )
                                isPhotoError = true
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    else -> {
                        Icon(
                            imageVector = placeholderIcon,
                            contentDescription = displayTitle,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            // Right: Model Name, Brand + Smartphone/Tablet badges, Screen Size & Dimensions first
            Column(
                modifier = Modifier.weight(1f),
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
                            color = colors.accentContainer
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

                when {
                    cardState.isLoading -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp)
                                .testTag("spec_details_skeleton"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.88f)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .then(shimmerModifier)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.68f)
                                    .height(18.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .then(shimmerModifier)
                            )
                        }
                    }

                    priorityGlassSpecs.isNotEmpty() -> {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            priorityGlassSpecs.forEach { (label, value) ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = colors.accentContainer.copy(alpha = 0.55f),
                                    border = BorderStroke(0.8.dp, colors.accent.copy(alpha = 0.28f)),
                                    modifier = Modifier.testTag(
                                        if (label == "Screen Size") "spec_pill_display" else "spec_pill_dimensions"
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = label.uppercase(Locale.ROOT),
                                            style = NeoTextStyles.MonoSmall.copy(
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.3.sp
                                            ),
                                            color = colors.accent
                                        )
                                        Text(
                                            text = value,
                                            style = NeoTextStyles.MonoSmall.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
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

                    showFallbackButton -> {
                        NeoSecondaryButton(
                            text = "View on GSMArena",
                            leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                            onClick = { onViewOnGsmArena(gsmArenaUrlToOpen) },
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .heightIn(min = 48.dp)
                                .testTag("view_on_gsmarena_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // Remaining basic specs below (strictly omits missing fields)
        if (!cardState.isLoading && secondarySpecs.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            NeoDivider()
            Spacer(modifier = Modifier.height(9.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("spec_secondary_grid"),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                secondarySpecs.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEach { (label, value) ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.secondaryCard,
                                border = BorderStroke(0.8.dp, colors.border),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = label.uppercase(Locale.ROOT),
                                        style = NeoTextStyles.MonoSmall.copy(
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.35.sp
                                        ),
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = value,
                                        style = NeoTextStyles.Body.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            lineHeight = 15.sp
                                        ),
                                        color = colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompatibleModelsHeaderCard(
    response: AiCompatibilityResponse,
    displayMode: AiOutputDisplayMode,
    onToggleDisplayMode: () -> Unit,
    onRefresh: () -> Unit,
    cardRadius: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val latencyLabel = formatUnifiedLatencyBadge(response.latencyMs, response.fromCache)
    val matchCount = response.matchedModels.size
    val matchCountLabel = when (matchCount) {
        0 -> "0 MATCHES"
        1 -> "1 MATCH"
        else -> "$matchCount MATCHES"
    }

    NeoCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_output_card"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .testTag("ai_responder_name_badge"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.accentContainer)
                        .border(1.dp, colors.accent.copy(alpha = 0.28f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Layers,
                        contentDescription = "Compatible Models",
                        tint = colors.onAccentContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = "Compatible Models",
                        style = NeoTextStyles.CardTitle.copy(
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${response.respondingAiName} • $latencyLabel",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NeoIconButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = "Refresh Compatible Models",
                    onClick = onRefresh,
                    size = 36.dp,
                    iconSize = 16.dp,
                    modifier = Modifier.testTag("ai_refresh_button")
                )

                Surface(
                    onClick = onToggleDisplayMode,
                    shape = RoundedCornerShape(10.dp),
                    color = colors.secondaryCard,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .testTag("ai_toggle_view_mode")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (displayMode == AiOutputDisplayMode.CHIP_CLOUD) {
                                Icons.AutoMirrored.Filled.FormatListBulleted
                            } else {
                                Icons.Default.GridView
                            },
                            contentDescription = if (displayMode == AiOutputDisplayMode.CHIP_CLOUD) {
                                "Switch to bullet list"
                            } else {
                                "Switch to chips"
                            },
                            tint = colors.textPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (displayMode == AiOutputDisplayMode.CHIP_CLOUD) "Bullets" else "Chips",
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.textPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.secondaryCard,
            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.25f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_primary_model_pill")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = response.normalizedQuery.uppercase(Locale.ROOT),
                    style = NeoTextStyles.CardTitle.copy(
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.accentContainer
                ) {
                    Text(
                        text = matchCountLabel,
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.3.sp
                        ),
                        color = colors.onAccentContainer,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompatibleModelLazyChipRow(
    models: List<String>,
    baseIndex: Int,
    searchedNormalized: String,
    onChipClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_compatible_chip_cloud"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        models.forEachIndexed { offset, modelName ->
            val idx = baseIndex + offset
            val isSearched = BrandNormalization.isExactMatch(
                BrandNormalization.parseIdentity(modelName),
                BrandNormalization.parseIdentity(searchedNormalized)
            )
            Surface(
                onClick = { onChipClick(modelName) },
                shape = RoundedCornerShape(11.dp),
                color = if (isSearched) colors.accentContainer else colors.card,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isSearched) colors.accent.copy(alpha = 0.55f) else colors.border
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .testTag("ai_model_chip_$idx")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = modelName,
                        style = NeoTextStyles.Body.copy(
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = if (isSearched) colors.onAccentContainer else colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (models.size == 1) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun CompatibleModelLazyBulletRow(
    index: Int,
    modelName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = colors.card,
        border = BorderStroke(0.8.dp, colors.border),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp)
            .testTag("ai_compatible_bullet_row_$index")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "-",
                style = NeoTextStyles.MonoSmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = colors.accent
            )
            Text(
                text = modelName,
                style = NeoTextStyles.Body.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CompatibleModelsActionFooter(
    cardRadius: androidx.compose.ui.unit.Dp,
    onCopyList: () -> Unit,
    onWhatsApp: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    NeoCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NeoSecondaryButton(
                text = "Copy List",
                leadingIcon = Icons.Default.ContentCopy,
                onClick = onCopyList,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("ai_copy_list_button"),
                contentPadding = PaddingValues(horizontal = 6.dp)
            )
            NeoSecondaryButton(
                text = "WhatsApp",
                leadingIcon = Icons.Default.Share,
                onClick = onWhatsApp,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("ai_whatsapp_button"),
                contentPadding = PaddingValues(horizontal = 6.dp)
            )
            NeoSecondaryButton(
                text = "Share",
                leadingIcon = Icons.Default.Share,
                onClick = onShare,
                modifier = Modifier
                    .weight(0.9f)
                    .height(44.dp)
                    .testTag("ai_share_button"),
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
