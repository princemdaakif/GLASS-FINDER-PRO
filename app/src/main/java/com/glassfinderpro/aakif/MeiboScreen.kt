package com.glassfinderpro.aakif

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glassfinderpro.aakif.ui.NeoHomeReadyCard
import com.glassfinderpro.aakif.ui.NeoIconButton
import com.glassfinderpro.aakif.ui.NeoResultsSummaryBar
import com.glassfinderpro.aakif.ui.theme.LocalDesignConfig
import com.glassfinderpro.aakif.ui.theme.NeoDimens
import com.glassfinderpro.aakif.ui.theme.NeoTheme
import kotlinx.coroutines.launch

@Composable
fun MeiboScreen(
    showSnackbar: (String) -> Unit,
    onSearchQuery: (String) -> Unit = {},
    includeDetailsShare: Boolean = false,
    shareMethod: String = "whatsapp",
    shareAllSeparator: String = "blank",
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
    val design = LocalDesignConfig.current
    val colors = NeoTheme.colors
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val showScrollToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex >= 2 }
    }

    val onCategorySelected = remember(viewModel) {
        { id: String -> viewModel.selectCategory(id) }
    }
    val onRefresh = remember(viewModel) {
        { viewModel.refresh() }
    }
    val onCopyClick = remember(clipboardManager, haptic, showSnackbar) {
        { textToCopy: String ->
            clipboardManager.setText(AnnotatedString(textToCopy))
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            showSnackbar("Copied ✓")
        }
    }
    val onNoOpShare = remember { { _: ProductItem -> } }

    // Offline and no cached data: Show friendly full screen
    if (!isConnected && products.isEmpty() && !isLoading) {
        NoInternetFullScreen(
            onRetry = {
                viewModel.refresh()
            },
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
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (error != null && products.isNotEmpty()) {
            AirplaneModeAlertCard(
                onRetry = onRefresh
            )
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
                            AirplaneModeAlertCard(
                                onRetry = onRefresh
                            )
                        } else if (searchQuery.trim().isNotEmpty()) {
                            EmptyStateView(
                                message = "No screen guards found for \"$searchQuery\" on Meibo"
                            )
                        } else if (inputText.trim().isEmpty()) {
                            NeoHomeReadyCard(
                                readyStickerText = "MEIBO · READY",
                                onQuickTryClick = { sample ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSearchQuery(sample)
                                }
                            )
                        }
                    }
                } else if (products.isNotEmpty()) {
                    val activeHighlight = remember(searchQuery, searchResolution) {
                        searchResolution?.matchedQuery?.takeIf { it.isNotBlank() } ?: searchQuery
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(if (design.isCompact) 12.dp else NeoDimens.CardSpacing),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 84.dp)
                    ) {
                        searchResolution?.let { res ->
                            if (!res.fallbackReason.isNullOrBlank() || res.aliasSuggestions.isNotEmpty()) {
                                item(key = "meibo_fallback_banner", contentType = "fallback_banner") {
                                    NeoFallbackMatchBanner(
                                        resolution = res,
                                        onQueryChipClick = { altQuery ->
                                            onSearchQuery(altQuery)
                                        }
                                    )
                                }
                            }
                        }

                        item(key = "meibo_results_summary_bar", contentType = "summary_bar") {
                            NeoResultsSummaryBar(
                                resultCount = products.size,
                                onShareAllClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                            )
                        }

                        items(
                            items = products,
                            key = { it.id },
                            contentType = { "product_card" }
                        ) { product ->
                            ProductCard(
                                product = product,
                                searchHighlight = activeHighlight,
                                includeDetails = includeDetailsShare,
                                shareMethod = shareMethod,
                                onCopyClick = onCopyClick,
                                onShareClick = onNoOpShare,
                                onModelSearch = onSearchQuery,
                                modifier = Modifier.animateItem()
                            )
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
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        coroutineScope.launch {
                            listState.animateScrollToItem(0)
                        }
                    },
                    size = 50.dp,
                    iconSize = 24.dp,
                    backgroundColor = colors.accent,
                    iconTint = colors.onAccent,
                    cornerRadius = 16.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 16.dp, end = 4.dp)
                )
            }
        }
    }
}
