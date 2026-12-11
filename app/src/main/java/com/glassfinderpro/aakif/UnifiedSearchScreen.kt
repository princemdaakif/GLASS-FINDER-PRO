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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GridView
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
import com.glassfinderpro.aakif.ui.NeoStickerLabel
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
 * Professional Two-Tier Unified Search Screen for Glass Finder by AAKIF:
 *   - Top Section (Always Shown First): Compact Phone/Tablet Spec Card + Glass Finder AI Compatibility Card
 *   - Bottom Section (Directly Below AI): Instant 0ms Segmented 2-Tab Switcher (`Meibo` | `NE-Minute`)
 *
 * All 3 engines run concurrently on every search so switching between Meibo and NE-Minute is 0ms instant
 * with zero network reloads, smooth 60/120fps LazyColumn scrolling, pull-to-refresh, and pinch-to-zoom photos.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun UnifiedSearchScreen(
    uiState: UnifiedSearchUiState,
    onSearchQuery: (String) -> Unit,
    onRefreshAll: () -> Unit,
    onRetryAi: () -> Unit,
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
        resp.heroSpec?.takeIf { it.hasValidDimensions() }?.let { spec ->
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

                    item(key = "home_ready_card", contentType = "home_ready") {
                        NeoHomeReadyCard(
                            readyStickerText = "PHONES & TABLETS · AI + MEIBO + NE-MINUTE",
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
                    // TOP SECTION (ALWAYS FIRST): DEVICE SPEC + GLASS FINDER AI
                    // ==============================================================
                    if (uiState.hasSearched) {
                        when (val aiState = uiState.aiState) {
                            is AiResponseUiState.Idle -> Unit

                            is AiResponseUiState.Loading -> {
                                item(key = "top_ai_loading_banner", contentType = "ai_loading") {
                                    NeoCard(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("ai_loading_card"),
                                        cornerRadius = cardRadius,
                                        backgroundColor = colors.card,
                                        contentPadding = PaddingValues(14.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                strokeWidth = 2.4.dp,
                                                color = colors.accent
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = aiState.stageAiName,
                                                    style = NeoTextStyles.CardTitle.copy(
                                                        fontFamily = SpaceGroteskFontFamily,
                                                        fontSize = 15.sp
                                                    ),
                                                    color = colors.textPrimary
                                                )
                                                Text(
                                                    text = aiState.stageSubtitle,
                                                    style = NeoTextStyles.Body.copy(fontSize = 12.5.sp),
                                                    color = colors.textSecondary
                                                )
                                            }
                                        }
                                    }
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
                                val hasSpecHeader = resp.heroSpec != null ||
                                    resp.masterImageUrl.isNotBlank() ||
                                    !resp.specSummary.isNullOrBlank()

                                if (hasSpecHeader) {
                                    item(key = "top_device_spec_header", contentType = "device_spec_header") {
                                        CompactDeviceSpecHeaderCard(
                                            response = resp,
                                            cardRadius = cardRadius,
                                            onPhotoClick = { url, title, subtitle ->
                                                onOpenImage(url, title, subtitle)
                                            }
                                        )
                                    }
                                }

                                item(key = "top_ai_output_card", contentType = "ai_output_card") {
                                    UnifiedAiOutputCard(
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
                                            onCopyText(bullets.ifBlank { resp.normalizedQuery })
                                        },
                                        onWhatsApp = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                            shareToWhatsApp(context, buildAiSharePayload(resp))
                                        },
                                        onShare = {
                                            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
                                            shareAiSystem(resp)
                                        },
                                        cardRadius = cardRadius
                                    )
                                }

                                if (resp.isFuzzyFallback || resp.matchedModels.isEmpty()) {
                                    item(key = "top_external_ai_fallback", contentType = "external_ai_card") {
                                        NeoCard(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("ai_external_fallback_card"),
                                            cornerRadius = cardRadius,
                                            backgroundColor = colors.secondaryCard,
                                            contentPadding = PaddingValues(14.dp)
                                        ) {
                                            Text(
                                                text = "Need a second opinion for \"${resp.normalizedQuery}\"?",
                                                style = NeoTextStyles.CardTitle.copy(fontSize = 14.sp),
                                                color = colors.textPrimary
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "Open Gemini or ChatGPT with a pre-filled tempered glass prompt.",
                                                style = NeoTextStyles.Body.copy(fontSize = 12.5.sp),
                                                color = colors.textSecondary
                                            )
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                NeoSecondaryButton(
                                                    text = "Ask Gemini",
                                                    leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                                                    onClick = {
                                                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                                                        launchExternalAi("Gemini", "https://gemini.google.com/app?q=", resp.normalizedQuery)
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(44.dp)
                                                        .testTag("ai_open_gemini_button"),
                                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                                )
                                                NeoSecondaryButton(
                                                    text = "Ask ChatGPT",
                                                    leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                                                    onClick = {
                                                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                                                        launchExternalAi("ChatGPT", "https://chatgpt.com/?q=", resp.normalizedQuery)
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(44.dp)
                                                        .testTag("ai_open_chatgpt_button"),
                                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                                )
                                            }
                                        }
                                    }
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

                            // Compact utility action row for active catalog tab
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
 * Compact Professional Phone/Tablet Spec Header Card:
 * Zoomable product photo (64×86 dp) + official name + PHONE/TABLET badge + display size +
 * Flat/Curved badge + clean 3-column metrics (Height × Width | Screen Area | Body Ratio).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompactDeviceSpecHeaderCard(
    response: AiCompatibilityResponse,
    cardRadius: androidx.compose.ui.unit.Dp,
    onPhotoClick: (url: String, title: String, subtitle: String) -> Unit
) {
    val colors = NeoTheme.colors
    val context = LocalContext.current
    val spec = response.heroSpec
    val displayTitle = spec?.model?.takeIf { it.isNotBlank() } ?: response.normalizedQuery
    val photoUrl = spec?.imageUrl?.takeIf { it.isNotBlank() } ?: response.masterImageUrl
    val isCurved = spec?.isCurved == true ||
        (response.specSummary?.contains("Curved", ignoreCase = true) == true)
    val isTablet = spec?.isTablet() == true ||
        DeviceSpecEntity.inferDeviceType(displayTitle) == DeviceSpecEntity.DEVICE_TYPE_TABLET
    val placeholderIcon = if (isTablet) Icons.Default.TabletAndroid else Icons.Default.Smartphone

    NeoCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("compact_device_spec_card"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Tappable zoomable phone/tablet photo (64×86 dp)
            Box(
                modifier = Modifier
                    .size(width = 64.dp, height = 86.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                    .clickable(enabled = photoUrl.isNotBlank()) {
                        onPhotoClick(
                            photoUrl,
                            displayTitle,
                            spec?.formattedDimensionsBadge().orEmpty()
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
                                modifier = Modifier.size(26.dp)
                            )
                        },
                        error = {
                            Icon(
                                imageVector = placeholderIcon,
                                contentDescription = null,
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    )
                } else {
                    Icon(
                        imageVector = placeholderIcon,
                        contentDescription = null,
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    text = displayTitle,
                    style = NeoTextStyles.CardTitle.copy(
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                // Inline badges: PHONE/TABLET | Display Inches | Flat/Curved | Cutout
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    NeoStickerLabel(
                        text = if (isTablet) "TABLET" else "PHONE",
                        backgroundColor = colors.secondaryCard,
                        textColor = colors.textPrimary,
                        icon = placeholderIcon
                    )

                    if (spec != null && spec.displayInches > 4.0) {
                        val inchText = String.format(Locale.US, "%.2f\"", spec.displayInches)
                            .replace(".00\"", "\"")
                        NeoStickerLabel(
                            text = inchText,
                            backgroundColor = colors.accentContainer,
                            textColor = colors.onAccentContainer
                        )
                    }

                    val edgeColor = if (isCurved) AccentAmber else AccentEmerald
                    NeoStickerLabel(
                        text = if (isCurved) "Curved" else "Flat",
                        backgroundColor = edgeColor.copy(alpha = 0.14f),
                        textColor = edgeColor
                    )

                    if (spec != null && spec.cutoutType.isNotBlank() && !isTablet) {
                        NeoStickerLabel(
                            text = spec.formattedCutoutLabel(),
                            backgroundColor = colors.secondaryCard,
                            textColor = colors.textSecondary
                        )
                    }
                }

                if (spec == null && !response.specSummary.isNullOrBlank()) {
                    Text(
                        text = response.specSummary,
                        style = NeoTextStyles.MonoSmall.copy(fontSize = 11.5.sp),
                        color = colors.textSecondary
                    )
                }
            }
        }

        if (spec != null && (spec.hasValidDimensions() || spec.screenAreaCm2 > 0.0 || spec.bodyToScreenPct > 0.0)) {
            Spacer(modifier = Modifier.height(10.dp))
            NeoDivider()
            Spacer(modifier = Modifier.height(9.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (spec.hasValidDimensions()) {
                    SpecMetricCell(
                        label = "HEIGHT × WIDTH",
                        value = String.format(Locale.US, "%.1f × %.1f mm", spec.heightMm, spec.widthMm),
                        modifier = Modifier.weight(1.35f)
                    )
                }
                if (spec.screenAreaCm2 > 10.0) {
                    SpecMetricCell(
                        label = "SCREEN AREA",
                        value = String.format(Locale.US, "%.1f cm²", spec.screenAreaCm2),
                        modifier = Modifier.weight(0.95f)
                    )
                }
                if (spec.bodyToScreenPct > 10.0) {
                    SpecMetricCell(
                        label = "BODY RATIO",
                        value = String.format(Locale.US, "%.1f%%", spec.bodyToScreenPct),
                        modifier = Modifier.weight(0.9f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SpecMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = NeoTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.secondaryCard)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = NeoTextStyles.MonoSmall.copy(
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp
            ),
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = NeoTextStyles.MonoSmall.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            ),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
    displayMode: AiOutputDisplayMode,
    onToggleDisplayMode: () -> Unit,
    onRefreshAi: () -> Unit,
    onChipClick: (String) -> Unit,
    onCopyList: () -> Unit,
    onWhatsApp: () -> Unit,
    onShare: () -> Unit,
    cardRadius: androidx.compose.ui.unit.Dp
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
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_output_card"),
        cornerRadius = cardRadius,
        backgroundColor = colors.card,
        contentPadding = PaddingValues(16.dp)
    ) {
        // Row 1: Sparkle icon + Glass Finder AI + concise engine subtitle + Chips/Bullets toggle pill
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
                    contentDescription = "Refresh AI Response",
                    onClick = onRefreshAi,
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

        Spacer(modifier = Modifier.height(12.dp))

        // Row 2: Searched device banner (★ <DEVICE NAME>) + crisp MATCHES pill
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

        Spacer(modifier = Modifier.height(12.dp))

        // Compatible Models Output (Chip Cloud or Bullet List)
        if (response.matchedModels.isEmpty()) {
            Text(
                text = "No verified direct tempered glass twin found for \"${response.normalizedQuery}\". Switch between Meibo and NE-Minute tabs below.",
                style = NeoTextStyles.Body.copy(fontSize = 13.5.sp),
                color = colors.textSecondary
            )
        } else if (displayMode == AiOutputDisplayMode.CHIP_CLOUD) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_compatible_chip_cloud"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                response.matchedModels.forEachIndexed { idx, modelName ->
                    val isSearched = SmartQueryEngine.normalizeModelKeyForMatch(modelName) ==
                        SmartQueryEngine.normalizeModelKeyForMatch(response.normalizedQuery)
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
