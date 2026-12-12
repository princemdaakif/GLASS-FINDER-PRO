package com.glassfinderpro.aakif

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Public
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
 *     + Glass Finder AI Response Card (Keyless, Free, Unlimited)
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
    onSelectAiTabMode: (AiTabMode) -> Unit,
    onVerifyAndSaveGeminiKey: suspend (String) -> GeminiKeyVerifyResult,
    onRemoveGeminiKey: () -> Unit,
    onRetryMeibo: () -> Unit,
    onRetryNEMinute: () -> Unit,
    onSelectCatalogTab: (CatalogApiTab) -> Unit,
    onSelectMeiboCategory: (String) -> Unit,
    buildExternalAiPrompt: (String) -> String,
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
    var showGeminiKeyDialog by remember { mutableStateOf(false) }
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
        appendLine("Engine: Glass Finder AI (${resp.respondingAiName})")
        (uiState.activeDeviceSpec ?: resp.heroSpec)?.takeIf { it.hasValidDimensions() }?.let { spec ->
            appendLine(
                String.format(
                    Locale.US,
                    "Dimensions: %.1f×%.1fmm • %.2f\" (%s %s)",
                    spec.heightMm,
                    spec.widthMm,
                    spec.displayInches,
                    if (spec.isCurved) "Curved" else "Flat",
                    spec.formattedDeviceTypeLabel()
                )
            )
        } ?: resp.specSummary?.let { appendLine("Display Spec: $it") }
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

    fun launchExternalAi(providerName: String, baseUrl: String, query: String) {
        val prompt = buildExternalAiPrompt(query)
        val encoded = Uri.encode(prompt)
        clipboardManager.setText(AnnotatedString(prompt))
        try {
            showSnackbar("Prompt copied — opening $providerName")
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$baseUrl$encoded")))
        } catch (_: Throwable) {
            showSnackbar("Prompt copied — paste into $providerName")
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
                            readyStickerText = "LIVE GSMARENA · AI + MEIBO + NE-MINUTE",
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

                val successAiResp = (uiState.aiState as? AiResponseUiState.Success)?.response
                val topSpec = uiState.activeDeviceSpec ?: successAiResp?.heroSpec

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
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // ==============================================================
                    // TOP SECTION (ALWAYS FIRST): BASIC DEVICE SPEC + GLASS FINDER AI
                    // ==============================================================
                    if (uiState.hasSearched) {
                        item(key = "top_device_spec_header", contentType = "device_spec_header") {
                            CompactDeviceSpecHeaderCard(
                                spec = topSpec,
                                fallbackTitle = successAiResp?.normalizedQuery?.ifBlank { uiState.activeQuery }
                                    ?: uiState.activeQuery,
                                fallbackPhotoUrl = successAiResp?.masterImageUrl?.ifBlank {
                                    GsmArenaRepository.buildFallbackPhotoUrl(uiState.activeQuery)
                                } ?: GsmArenaRepository.buildFallbackPhotoUrl(uiState.activeQuery),
                                fallbackSpecSummary = successAiResp?.specSummary,
                                cardRadius = cardRadius,
                                onPhotoClick = { url, title, subtitle ->
                                    onOpenImage(url, title, subtitle)
                                }
                            )
                        }

                        when (val aiState = uiState.aiState) {
                            is AiResponseUiState.Idle -> Unit

                            is AiResponseUiState.Loading -> {
                                item(key = "top_ai_loading_banner", contentType = "ai_loading") {
                                    AiResponseLoadingCard(
                                        query = aiState.query.ifBlank { uiState.activeQuery },
                                        subtitle = aiState.stageSubtitle,
                                        selectedMode = uiState.aiTabMode,
                                        hasGeminiKey = uiState.hasGeminiApiKey,
                                        onSelectMode = { mode ->
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            onSelectAiTabMode(mode)
                                        },
                                        onOpenKeyEditor = { showGeminiKeyDialog = true },
                                        cardRadius = cardRadius
                                    )
                                }
                                item(key = "top_ai_loading_shimmer", contentType = "shimmer") {
                                    val shimmerProgress = rememberNeoShimmerProgress()
                                    NeoSkeletonShimmerCard(shimmerProgress = shimmerProgress)
                                }
                            }

                            is AiResponseUiState.Error -> {
                                item(key = "top_ai_error", contentType = "error_card") {
                                    UnifiedSectionEmptyOrErrorCard(
                                        title = "AI lookup paused",
                                        subtitle = aiState.message,
                                        retryLabel = "Retry AI",
                                        onRetry = onRetryAi
                                    )
                                }
                            }

                            is AiResponseUiState.Success -> {
                                val resp = aiState.response

                                item(key = "top_ai_output_card", contentType = "ai_output_card") {
                                    UnifiedAiOutputCard(
                                        response = resp,
                                        heroSpec = topSpec,
                                        selectedMode = uiState.aiTabMode,
                                        hasGeminiKey = uiState.hasGeminiApiKey,
                                        currentGeminiKey = uiState.geminiApiKey,
                                        onSelectMode = { mode ->
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            onSelectAiTabMode(mode)
                                        },
                                        onOpenKeyEditor = { showGeminiKeyDialog = true },
                                        onVerifyAndSaveGeminiKey = onVerifyAndSaveGeminiKey,
                                        onRemoveGeminiKey = onRemoveGeminiKey,
                                        showSnackbar = showSnackbar,
                                        displayMode = aiDisplayMode,
                                        onToggleDisplayMode = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            aiDisplayMode = if (aiDisplayMode == AiOutputDisplayMode.CHIP_CLOUD) {
                                                AiOutputDisplayMode.BULLET_LIST
                                            } else {
                                                AiOutputDisplayMode.CHIP_CLOUD
                                            }
                                        },
                                        onRefreshAi = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            onRetryAi()
                                        },
                                        onChipClick = { model ->
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            onSearchQuery(model)
                                        },
                                        onCopyList = {
                                            val bullets = resp.rawText.ifBlank {
                                                resp.matchedModels.joinToString("\n") { "- $it" }
                                            }
                                            onCopyText(bullets.ifBlank { resp.exactFitHint ?: resp.normalizedQuery })
                                        },
                                        onWhatsApp = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                            shareToWhatsApp(context, buildAiSharePayload(resp))
                                        },
                                        onShare = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                            shareAiSystem(resp)
                                        },
                                        onAskGemini = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            launchExternalAi("Gemini", "https://gemini.google.com/app?q=", resp.normalizedQuery)
                                        },
                                        onAskChatGpt = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            launchExternalAi("ChatGPT", "https://chatgpt.com/?q=", resp.normalizedQuery)
                                        },
                                        onAskDeepSeek = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            launchExternalAi("DeepSeek", "https://chat.deepseek.com/?q=", resp.normalizedQuery)
                                        },
                                        onAskClaude = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength)
                                            launchExternalAi("Claude", "https://claude.ai/new?q=", resp.normalizedQuery)
                                        },
                                        cardRadius = cardRadius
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
                                .padding(top = if (uiState.hasSearched) 4.dp else 0.dp),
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
                                    onCategorySelected = onSelectMeiboCategory
                                )
                            }
                        }

                        if (uiState.meiboProducts.isNotEmpty() && shouldShowFallbackBanner(uiState.meiboResolution)) {
                            uiState.meiboResolution?.let { res ->
                                item(key = "tab_meibo_fallback", contentType = "fallback_banner") {
                                    NeoFallbackMatchBanner(
                                        resolution = res,
                                        onQueryChipClick = onSearchQuery
                                    )
                                }
                            }
                        }

                        when {
                            uiState.isMeiboLoading && uiState.meiboProducts.isEmpty() -> {
                                item(key = "tab_meibo_shimmer_1", contentType = "shimmer") {
                                    val shimmerProgress = rememberNeoShimmerProgress()
                                    NeoSkeletonShimmerCard(shimmerProgress = shimmerProgress)
                                }
                                item(key = "tab_meibo_shimmer_2", contentType = "shimmer") {
                                    val shimmerProgress = rememberNeoShimmerProgress()
                                    NeoSkeletonShimmerCard(shimmerProgress = shimmerProgress)
                                }
                            }

                            uiState.meiboError != null && uiState.meiboProducts.isEmpty() -> {
                                item(key = "tab_meibo_error", contentType = "error_card") {
                                    AirplaneModeAlertCard(onRetry = onRetryMeibo)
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
                                        onRetry = onRetryMeibo
                                    )
                                }
                            }

                            else -> {
                                items(
                                    items = uiState.meiboProducts,
                                    key = { "meibo_${it.id}" },
                                    contentType = { "meibo_product_card" }
                                ) { product ->
                                    val itemMod = if (!uiConfig.animationsDisabled) Modifier.animateItem() else Modifier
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
                                        onQueryChipClick = onSearchQuery
                                    )
                                }
                            }
                        }

                        when {
                            uiState.isNEMinuteLoading && uiState.neMinuteItems.isEmpty() -> {
                                item(key = "tab_neminute_shimmer_1", contentType = "shimmer") {
                                    val shimmerProgress = rememberNeoShimmerProgress()
                                    NeoSkeletonShimmerCard(shimmerProgress = shimmerProgress)
                                }
                                item(key = "tab_neminute_shimmer_2", contentType = "shimmer") {
                                    val shimmerProgress = rememberNeoShimmerProgress()
                                    NeoSkeletonShimmerCard(shimmerProgress = shimmerProgress)
                                }
                            }

                            uiState.neMinuteError != null && uiState.neMinuteItems.isEmpty() -> {
                                item(key = "tab_neminute_error", contentType = "error_card") {
                                    AirplaneModeAlertCard(onRetry = onRetryNEMinute)
                                }
                            }

                            uiState.neMinuteItems.isEmpty() -> {
                                item(key = "tab_neminute_empty", contentType = "empty_card") {
                                    UnifiedSectionEmptyOrErrorCard(
                                        title = "No NE-Minute entry found",
                                        subtitle = "No tempered glass matched \"${uiState.activeQuery}\" in NE-Minute Catalog.",
                                        retryLabel = "Retry NE-Minute",
                                        onRetry = onRetryNEMinute
                                    )
                                }
                            }

                            else -> {
                                items(
                                    items = uiState.neMinuteItems,
                                    key = { item -> "neminute_${item.title}_${item.type}_${item.imageUrl}" },
                                    contentType = { "neminute_product_card" }
                                ) { item ->
                                    val itemMod = if (!uiConfig.animationsDisabled) Modifier.animateItem() else Modifier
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

    if (showGeminiKeyDialog) {
        GeminiKeyManageDialog(
            currentApiKey = uiState.geminiApiKey,
            isKeyConfigured = uiState.hasGeminiApiKey,
            onVerifyAndSaveKey = onVerifyAndSaveGeminiKey,
            onRemoveKey = onRemoveGeminiKey,
            onDismiss = { showGeminiKeyDialog = false },
            showSnackbar = showSnackbar
        )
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
 * Sleek 2-Pill Segmented Switcher inside the Glass Finder AI header (`Server Merge` | `Gemini Real-Time`).
 */
@Composable
private fun AiModeSegmentedSwitcher(
    selectedMode: AiTabMode,
    hasGeminiKey: Boolean,
    onSelectMode: (AiTabMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_mode_segmented_switcher"),
        shape = RoundedCornerShape(11.dp),
        color = colors.secondaryCard,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AiModeSwitchPill(
                label = AiTabMode.SERVER_MERGE.label,
                icon = Icons.Default.Layers,
                selected = selectedMode == AiTabMode.SERVER_MERGE,
                showReadyDot = false,
                onClick = { onSelectMode(AiTabMode.SERVER_MERGE) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_mode_tab_server_merge")
            )
            AiModeSwitchPill(
                label = AiTabMode.GEMINI_REALTIME.label,
                icon = Icons.Default.AutoAwesome,
                selected = selectedMode == AiTabMode.GEMINI_REALTIME,
                showReadyDot = hasGeminiKey,
                onClick = { onSelectMode(AiTabMode.GEMINI_REALTIME) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("ai_mode_tab_gemini_realtime")
            )
        }
    }
}

@Composable
private fun AiModeSwitchPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    showReadyDot: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.accent else Color.Transparent,
        animationSpec = tween(160),
        label = "aiModeContainer"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.onAccent else colors.textSecondary,
        animationSpec = tween(160),
        label = "aiModeContent"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        modifier = modifier.heightIn(min = 36.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = NeoTextStyles.MonoSmall.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (showReadyDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (selected) colors.onAccent else AccentEmerald)
                )
            }
        }
    }
}

/**
 * Balanced, non-overlapping AI loading status card with the 2-pill mode switcher preserved in the header.
 */
@Composable
private fun AiResponseLoadingCard(
    query: String,
    subtitle: String,
    selectedMode: AiTabMode,
    hasGeminiKey: Boolean,
    onSelectMode: (AiTabMode) -> Unit,
    onOpenKeyEditor: () -> Unit,
    cardRadius: androidx.compose.ui.unit.Dp
) {
    val colors = NeoTheme.colors
    val statusLine = subtitle.ifBlank {
        "Checking factory molds & screen specs for \"$query\"..."
    }
    NeoCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_loading_card"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.accentContainer)
                        .border(1.dp, colors.accent.copy(alpha = 0.22f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.4.dp,
                        color = colors.accent
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Glass Finder AI",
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
                            fontSize = 12.5.sp,
                            lineHeight = 16.5.sp
                        ),
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (selectedMode == AiTabMode.GEMINI_REALTIME) {
                    NeoIconButton(
                        icon = Icons.Default.Key,
                        contentDescription = "Manage Gemini API key",
                        onClick = onOpenKeyEditor,
                        size = 34.dp,
                        iconSize = 16.dp
                    )
                }
            }

            AiModeSegmentedSwitcher(
                selectedMode = selectedMode,
                hasGeminiKey = hasGeminiKey,
                onSelectMode = onSelectMode
            )
        }
    }
}

/**
 * Clean Compact Top Basic Device Spec Card (shown immediately on BOTH Dropdown Select & Direct Submit):
 * - Left: 60.dp × 80.dp rounded product photo in crisp white frame with 1.dp border (zoomable on tap;
 *   clean phone/tablet vector icon fallback if photo unavailable).
 * - Right:
 *     - Model Name (16.sp, Bold) + Brand badge (`VIVO` / `SAMSUNG` / `APPLE` etc.)
 *     - 2 Clean Basic Spec Pills:
 *         1. Display size & profile (e.g., `6.78" Curved` or `6.67" Flat`)
 *         2. Dimensions (e.g., `162.4 × 76.0 mm`)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactDeviceSpecHeaderCard(
    spec: DeviceSpecEntity?,
    fallbackTitle: String,
    fallbackPhotoUrl: String,
    fallbackSpecSummary: String?,
    cardRadius: androidx.compose.ui.unit.Dp,
    onPhotoClick: (url: String, title: String, subtitle: String) -> Unit
) {
    val colors = NeoTheme.colors
    val context = LocalContext.current
    val displayTitle = spec?.model?.takeIf { it.isNotBlank() } ?: fallbackTitle
    val brandBadge = (spec?.brand?.takeIf { it.isNotBlank() }
        ?: GsmArenaRepository.extractBrandFromModel(displayTitle)).uppercase(Locale.ROOT)
    val photoUrl = spec?.imageUrl?.takeIf { it.isNotBlank() } ?: fallbackPhotoUrl
    val isCurved = spec?.isCurved == true ||
        (fallbackSpecSummary?.contains("Curved", ignoreCase = true) == true)
    val isTablet = spec?.isTablet() == true ||
        DeviceSpecEntity.inferDeviceType(displayTitle) == DeviceSpecEntity.DEVICE_TYPE_TABLET
    val placeholderIcon = if (isTablet) Icons.Default.TabletAndroid else Icons.Default.Smartphone

    val displayProfilePill = remember(spec, isCurved, fallbackSpecSummary) {
        when {
            spec != null && spec.displayInches > 4.0 -> {
                val inchStr = String.format(Locale.US, "%.2f\"", spec.displayInches).replace(".00\"", "\"")
                val profileStr = if (spec.isCurved) "Curved" else "Flat"
                "$inchStr $profileStr"
            }
            !fallbackSpecSummary.isNullOrBlank() -> fallbackSpecSummary
            else -> if (isTablet) "Tablet" else "Smartphone"
        }
    }
    val dimensionsPill = remember(spec) {
        if (spec != null && spec.hasValidDimensions()) {
            String.format(Locale.US, "%.1f × %.1f mm", spec.heightMm, spec.widthMm)
        } else {
            null
        }
    }

    NeoCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("compact_device_spec_card"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(13.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left: 60.dp × 80.dp rounded product photo in crisp white frame (tap to zoom)
            Box(
                modifier = Modifier
                    .size(width = 60.dp, height = 80.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                    .clickable(enabled = photoUrl.isNotBlank()) {
                        onPhotoClick(
                            photoUrl,
                            displayTitle,
                            listOfNotNull(displayProfilePill, dimensionsPill).joinToString(" • ")
                        )
                    }
                    .padding(4.dp)
                    .testTag("spec_header_photo"),
                contentAlignment = Alignment.Center
            ) {
                if (photoUrl.isNotBlank()) {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(photoUrl)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .crossfade(true)
                            .build(),
                        contentDescription = displayTitle,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                        loading = {
                            Icon(
                                imageVector = placeholderIcon,
                                contentDescription = null,
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        error = {
                            Icon(
                                imageVector = placeholderIcon,
                                contentDescription = null,
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    )
                } else {
                    Icon(
                        imageVector = placeholderIcon,
                        contentDescription = null,
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Right: Model Name + Brand Badge + 2 Clean Basic Spec Pills
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colors.accentContainer
                    ) {
                        Text(
                            text = brandBadge,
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

                // 2 Clean Basic Spec Pills: Display Size & Profile + Body Dimensions
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val profileColor = if (isCurved) AccentAmber else AccentEmerald
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = profileColor.copy(alpha = 0.13f),
                        border = BorderStroke(0.8.dp, profileColor.copy(alpha = 0.32f)),
                        modifier = Modifier.testTag("spec_pill_display")
                    ) {
                        Text(
                            text = displayProfilePill,
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = profileColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    if (!dimensionsPill.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.secondaryCard,
                            border = BorderStroke(0.8.dp, colors.border),
                            modifier = Modifier.testTag("spec_pill_dimensions")
                        ) {
                            Text(
                                text = dimensionsPill,
                                style = NeoTextStyles.MonoSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.textPrimary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean Two-Line Executive AI Compatibility Output Card:
 * - Row 1: Sparkle icon + Glass Finder AI + concise consensus subtitle + Refresh + Chips/Bullets toggle pill
 * - Row 2: Searched device banner (★ <DEVICE NAME>) + crisp MATCHES count badge
 * - Spacious Space Grotesk 14.sp SemiBold chip cloud (or `- Model Name` bullet list)
 * - 1-tap Copy List / WhatsApp / Share action row
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnifiedAiOutputCard(
    response: AiCompatibilityResponse,
    heroSpec: DeviceSpecEntity?,
    selectedMode: AiTabMode,
    hasGeminiKey: Boolean,
    currentGeminiKey: String,
    onSelectMode: (AiTabMode) -> Unit,
    onOpenKeyEditor: () -> Unit,
    onVerifyAndSaveGeminiKey: suspend (String) -> GeminiKeyVerifyResult,
    onRemoveGeminiKey: () -> Unit,
    showSnackbar: (String) -> Unit,
    displayMode: AiOutputDisplayMode,
    onToggleDisplayMode: () -> Unit,
    onRefreshAi: () -> Unit,
    onChipClick: (String) -> Unit,
    onCopyList: () -> Unit,
    onWhatsApp: () -> Unit,
    onShare: () -> Unit,
    onAskGemini: () -> Unit,
    onAskChatGpt: () -> Unit,
    onAskDeepSeek: () -> Unit,
    onAskClaude: () -> Unit,
    cardRadius: androidx.compose.ui.unit.Dp
) {
    val colors = NeoTheme.colors
    val latencyLabel = formatUnifiedLatencyBadge(response.latencyMs, response.fromCache)
    val matchCount = response.matchedModels.size
    val isSetupRequired = response.requiresGeminiSetup && selectedMode == AiTabMode.GEMINI_REALTIME
    val isExactFitOnly = !isSetupRequired && (response.isExactFitOnly || matchCount == 0)
    val matchCountLabel = when {
        isExactFitOnly -> "EXACT FIT"
        matchCount == 1 -> "1 MATCH"
        else -> "$matchCount MATCHES"
    }

    NeoCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_output_card"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(16.dp)
    ) {
        // Row 1: Sparkle icon + Glass Finder AI + Responding AI + Key/Edit + Refresh + Chips/Bullets toggle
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
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Glass Finder AI",
                        tint = colors.onAccentContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = "Glass Finder AI",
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
                        text = "Responding AI: ${response.respondingAiName} • $latencyLabel",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (selectedMode == AiTabMode.GEMINI_REALTIME) {
                    NeoIconButton(
                        icon = Icons.Default.Key,
                        contentDescription = "Edit Gemini API Key",
                        onClick = onOpenKeyEditor,
                        size = 36.dp,
                        iconSize = 16.dp,
                        modifier = Modifier.testTag("ai_edit_gemini_key_button")
                    )
                }

                if (!isSetupRequired) {
                    NeoIconButton(
                        icon = Icons.Default.Refresh,
                        contentDescription = "Refresh AI Response",
                        onClick = onRefreshAi,
                        size = 36.dp,
                        iconSize = 16.dp,
                        modifier = Modifier.testTag("ai_refresh_button")
                    )
                }

                if (!isSetupRequired && !isExactFitOnly) {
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
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 2-Pill Mode Switcher (Server Merge | Gemini Real-Time) right inside the AI Header
        AiModeSegmentedSwitcher(
            selectedMode = selectedMode,
            hasGeminiKey = hasGeminiKey,
            onSelectMode = onSelectMode
        )

        if (response.isGroundedWithGoogleSearch && !isSetupRequired) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = AccentEmerald.copy(alpha = 0.13f),
                border = BorderStroke(0.8.dp, AccentEmerald.copy(alpha = 0.35f)),
                modifier = Modifier.testTag("ai_grounded_search_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Public,
                        contentDescription = null,
                        tint = AccentEmerald,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Grounded with Google Search",
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = AccentEmerald
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (isSetupRequired) {
            GeminiSetupCard(
                initialApiKey = currentGeminiKey,
                isKeyConfigured = hasGeminiKey,
                onVerifyAndSaveKey = onVerifyAndSaveGeminiKey,
                onRemoveKey = if (hasGeminiKey) onRemoveGeminiKey else null,
                showHeaderBanner = true,
                showSnackbar = showSnackbar
            )
            return@NeoCard
        }

        // Row 2: Searched device banner (★ <DEVICE NAME>) + crisp MATCHES / EXACT FIT pill
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.secondaryCard,
            border = BorderStroke(
                1.dp,
                if (isExactFitOnly) AccentAmber.copy(alpha = 0.4f) else colors.accent.copy(alpha = 0.25f)
            ),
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
                    tint = if (isExactFitOnly) AccentAmber else colors.accent,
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
                    color = if (isExactFitOnly) AccentAmber.copy(alpha = 0.16f) else colors.accentContainer
                ) {
                    Text(
                        text = matchCountLabel,
                        style = NeoTextStyles.MonoSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.3.sp
                        ),
                        color = if (isExactFitOnly) AccentAmber else colors.onAccentContainer,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Compatible Models Output OR Honest Exact Fit Only State
        if (isExactFitOnly) {
            val exactFitMessage = response.exactFitHint?.takeIf { it.isNotBlank() }
                ?: AiResponseRepository.buildExactFitOnlyHint(response.normalizedQuery, heroSpec ?: response.heroSpec)

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AccentAmber.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, AccentAmber.copy(alpha = 0.34f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_exact_fit_only_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = AccentAmber.copy(alpha = 0.18f),
                        border = BorderStroke(0.8.dp, AccentAmber.copy(alpha = 0.42f))
                    ) {
                        Text(
                            text = AiResponseRepository.STAGE_EXACT_FIT_ONLY,
                            style = NeoTextStyles.MonoSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.45.sp
                            ),
                            color = AccentAmber,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    Text(
                        text = exactFitMessage,
                        style = NeoTextStyles.Body.copy(
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp
                        ),
                        color = colors.textPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 1-tap External AI Launchers (uses your logged-in accounts with prompt pre-filled)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_external_fallback_card"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "CHECK FREE WITH YOUR LOGGED-IN AI APP",
                    style = NeoTextStyles.MonoSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    ),
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NeoSecondaryButton(
                        text = "Gemini",
                        leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                        onClick = onAskGemini,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("ai_open_gemini_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    )
                    NeoSecondaryButton(
                        text = "ChatGPT",
                        leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                        onClick = onAskChatGpt,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("ai_open_chatgpt_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NeoSecondaryButton(
                        text = "DeepSeek",
                        leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                        onClick = onAskDeepSeek,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("ai_open_deepseek_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    )
                    NeoSecondaryButton(
                        text = "Claude",
                        leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                        onClick = onAskClaude,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("ai_open_claude_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    )
                }
            }
        } else if (displayMode == AiOutputDisplayMode.CHIP_CLOUD) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_compatible_chip_cloud"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                response.matchedModels.forEachIndexed { idx, modelName ->
                    val isSearched = SmartQueryEngine.areExactSameModel(modelName, response.normalizedQuery)
                    Surface(
                        onClick = { onChipClick(modelName) },
                        shape = RoundedCornerShape(11.dp),
                        color = if (isSearched) colors.accentContainer else colors.secondaryCard,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSearched) colors.accent.copy(alpha = 0.55f) else colors.border
                        ),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("ai_model_chip_$idx")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = modelName,
                                style = NeoTextStyles.Body.copy(
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (isSearched) colors.onAccentContainer else colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.secondaryCard)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("ai_compatible_bullet_list"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                response.matchedModels.forEach { modelName ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onChipClick(modelName) }
                            .padding(vertical = 4.dp, horizontal = 4.dp),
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
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (!isExactFitOnly) {
            Spacer(modifier = Modifier.height(14.dp))
            NeoDivider()
            Spacer(modifier = Modifier.height(10.dp))

            // 1-Tap Copy List / WhatsApp / Share Action Row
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
}

@Composable
private fun UnifiedSectionEmptyOrErrorCard(
    title: String,
    subtitle: String,
    retryLabel: String,
    onRetry: () -> Unit
) {
    val colors = NeoTheme.colors
    NeoCard(
        modifier = Modifier.fillMaxWidth(),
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
