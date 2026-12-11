package com.glassfinderpro.aakif

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glassfinderpro.aakif.ui.NeoHomeReadyCard
import com.glassfinderpro.aakif.ui.NeoIconButton
import com.glassfinderpro.aakif.ui.NeoResultsSummaryBar
import com.glassfinderpro.aakif.ui.theme.CatalogLayoutMode
import com.glassfinderpro.aakif.ui.theme.NeoDimens
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import com.glassfinderpro.aakif.ui.theme.performConfiguredHaptic
import kotlinx.coroutines.launch

@Composable
fun MeiboScreen(
    showSnackbar: (String) -> Unit,
    onSearchQuery: (String) -> Unit = {},
    includeDetailsShare: Boolean = false,
    shareMethod: String = "whatsapp",
    shareAllSeparator: String = "blank",
    pinnedItems: List<PinnedGlassItem> = emptyList(),
    pinnedIds: Set<String> = emptySet(),
    onTogglePinProduct: ((ProductItem) -> Unit)? = null,
    onUnpinItem: ((String) -> Unit)? = null,
    layoutMode: CatalogLayoutMode = NeoTheme.uiConfig.catalogLayoutMode,
    onCycleLayoutMode: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: MeiboViewModel = viewModel()
) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val searchResolution by viewModel.searchResolution.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val selectedId by viewModel.selectedCategoryId.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()

    val isConnected by checkConnectionState()
    val uiConfig = NeoTheme.uiConfig
    val colors = NeoTheme.colors
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val view = LocalView.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    var lightboxTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) }

    val showScrollToTop by remember(layoutMode) {
        derivedStateOf {
            if (layoutMode == CatalogLayoutMode.GRID_2_COL) {
                gridState.firstVisibleItemIndex >= 2
            } else {
                listState.firstVisibleItemIndex >= 2
            }
        }
    }

    val onCategorySelected = remember(viewModel) {
        { id: String -> viewModel.selectCategory(id) }
    }
    val onRefresh = remember(viewModel) {
        { viewModel.refresh() }
    }
    val onCopyClick = remember(clipboardManager, view, uiConfig.hapticStrength, showSnackbar) {
        { textToCopy: String ->
            clipboardManager.setText(AnnotatedString(textToCopy))
            performConfiguredHaptic(view, uiConfig.hapticStrength)
            showSnackbar("Copied ✓")
        }
    }
    val onShareAllClick = remember(products, includeDetailsShare, shareAllSeparator, shareMethod, context, view, uiConfig.hapticStrength) {
        {
            performConfiguredHaptic(view, uiConfig.hapticStrength, isPrimaryAction = true)
            val cardsList = products.map {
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
    val onNoOpShare = remember { { _: ProductItem -> } }
    val onOpenImage = remember {
        { url: String, title: String, subtitle: String ->
            lightboxTarget = Triple(url, title, subtitle)
        }
    }

    // Offline and no cached data: Show friendly full screen
    if (!isConnected && products.isEmpty() && !isLoading) {
        NoInternetFullScreen(
            onRetry = onRefresh,
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = NeoDimens.ScreenPadding)
    ) {
        if (categories.isNotEmpty()) {
            CategoryChipRow(
                categories = categories,
                selectedCategoryId = selectedId,
                onCategorySelected = onCategorySelected
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (error != null && products.isNotEmpty()) {
            AirplaneModeAlertCard(onRetry = onRefresh)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            @OptIn(ExperimentalMaterial3Api::class)
            PullToRefreshBox(
                isRefreshing = isLoading,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                if (isLoading && products.isEmpty()) {
                    SkeletonLoadingList()
                } else if (products.isEmpty() && !isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        if (error != null) {
                            AirplaneModeAlertCard(onRetry = onRefresh)
                        } else if (searchQuery.trim().isNotEmpty()) {
                            EmptyStateView(
                                message = "No screen guards found for \"$searchQuery\" on Meibo"
                            )
                        } else if (inputText.trim().isEmpty()) {
                            NeoHomeReadyCard(
                                readyStickerText = "MEIBO · READY",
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
                                    onCopyClick(copyStr)
                                },
                                onUnpinClick = { id -> onUnpinItem?.invoke(id) },
                                onQuickTryClick = { sample ->
                                    performConfiguredHaptic(view, uiConfig.hapticStrength)
                                    onSearchQuery(sample)
                                }
                            )
                        }
                    }
                } else if (products.isNotEmpty()) {
                    val activeHighlight = remember(searchQuery, searchResolution) {
                        searchResolution?.matchedQuery?.takeIf { it.isNotBlank() } ?: searchQuery
                    }
                    val isCompactSpacing = uiConfig.isCompact || layoutMode == CatalogLayoutMode.COMPACT

                    if (layoutMode == CatalogLayoutMode.GRID_2_COL) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            state = gridState,
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 120.dp)
                        ) {
                            searchResolution?.let { res ->
                                if (!res.fallbackReason.isNullOrBlank() || res.aliasSuggestions.isNotEmpty()) {
                                    item(
                                        key = "meibo_fallback_banner",
                                        span = { GridItemSpan(2) },
                                        contentType = "fallback_banner"
                                    ) {
                                        NeoFallbackMatchBanner(
                                            resolution = res,
                                            onQueryChipClick = onSearchQuery
                                        )
                                    }
                                }
                            }

                            item(
                                key = "meibo_results_summary_bar",
                                span = { GridItemSpan(2) },
                                contentType = "summary_bar"
                            ) {
                                NeoResultsSummaryBar(
                                    resultCount = products.size,
                                    onShareAllClick = onShareAllClick,
                                    layoutMode = layoutMode,
                                    onCycleLayoutMode = onCycleLayoutMode
                                )
                            }

                            items(
                                items = products,
                                key = { it.id },
                                contentType = { "product_grid_card" }
                            ) { product ->
                                val itemMod = if (!uiConfig.animationsDisabled) Modifier.animateItem() else Modifier
                                ProductCard(
                                    product = product,
                                    searchHighlight = activeHighlight,
                                    includeDetails = includeDetailsShare,
                                    shareMethod = shareMethod,
                                    onCopyClick = onCopyClick,
                                    onShareClick = onNoOpShare,
                                    onModelSearch = onSearchQuery,
                                    isPinned = pinnedIds.contains("meibo_${product.id}"),
                                    onTogglePin = onTogglePinProduct?.let { cb -> { cb(product) } },
                                    onImageClick = onOpenImage,
                                    layoutMode = CatalogLayoutMode.GRID_2_COL,
                                    modifier = itemMod
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(if (isCompactSpacing) 10.dp else NeoDimens.CardSpacing),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 120.dp)
                        ) {
                            searchResolution?.let { res ->
                                if (!res.fallbackReason.isNullOrBlank() || res.aliasSuggestions.isNotEmpty()) {
                                    item(key = "meibo_fallback_banner", contentType = "fallback_banner") {
                                        NeoFallbackMatchBanner(
                                            resolution = res,
                                            onQueryChipClick = onSearchQuery
                                        )
                                    }
                                }
                            }

                            item(key = "meibo_results_summary_bar", contentType = "summary_bar") {
                                NeoResultsSummaryBar(
                                    resultCount = products.size,
                                    onShareAllClick = onShareAllClick,
                                    layoutMode = layoutMode,
                                    onCycleLayoutMode = onCycleLayoutMode
                                )
                            }

                            items(
                                items = products,
                                key = { it.id },
                                contentType = { "product_card" }
                            ) { product ->
                                val itemMod = if (!uiConfig.animationsDisabled) Modifier.animateItem() else Modifier
                                ProductCard(
                                    product = product,
                                    searchHighlight = activeHighlight,
                                    includeDetails = includeDetailsShare,
                                    shareMethod = shareMethod,
                                    onCopyClick = onCopyClick,
                                    onShareClick = onNoOpShare,
                                    onModelSearch = onSearchQuery,
                                    isPinned = pinnedIds.contains("meibo_${product.id}"),
                                    onTogglePin = onTogglePinProduct?.let { cb -> { cb(product) } },
                                    onImageClick = onOpenImage,
                                    layoutMode = layoutMode,
                                    modifier = itemMod
                                )
                            }
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }

            if (showScrollToTop) {
                NeoIconButton(
                    icon = Icons.Default.KeyboardArrowUp,
                    contentDescription = "Scroll to top",
                    onClick = {
                        performConfiguredHaptic(view, uiConfig.hapticStrength)
                        coroutineScope.launch {
                            if (layoutMode == CatalogLayoutMode.GRID_2_COL) {
                                gridState.animateScrollToItem(0)
                            } else {
                                listState.animateScrollToItem(0)
                            }
                        }
                    },
                    size = 48.dp,
                    iconSize = 24.dp,
                    backgroundColor = colors.accent,
                    iconTint = colors.onAccent,
                    cornerRadius = 15.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(bottom = 88.dp, end = 4.dp)
                )
            }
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
