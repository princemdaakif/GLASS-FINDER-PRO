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
fun NEMinuteScreen(
    showSnackbar: (String) -> Unit,
    onSearchQuery: (String) -> Unit = {},
    includeDetailsShare: Boolean = false,
    shareMethod: String = "whatsapp",
    shareAllSeparator: String = "blank",
    modifier: Modifier = Modifier,
    viewModel: NEMinuteViewModel = viewModel()
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val searchResolution by viewModel.searchResolution.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()

    val isConnected by checkConnectionState()
    val design = LocalDesignConfig.current
    val colors = NeoTheme.colors
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val showScrollToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex >= 2 }
    }

    val onRefresh = remember(viewModel) { { viewModel.refresh() } }
    val onCopyClick = remember(clipboardManager, haptic, showSnackbar) {
        { textToCopy: String ->
            clipboardManager.setText(AnnotatedString(textToCopy))
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            showSnackbar("Copied ✓")
        }
    }
    val onNoOpShare = remember { { _: NEMinuteItem -> } }

    // Offline and no cached data: Show friendly full screen
    if (!isConnected && items.isEmpty() && !isLoading) {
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
        if (error != null && items.isNotEmpty()) {
            AirplaneModeAlertCard(
                onRetry = { viewModel.refresh() }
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
                onRefresh = { viewModel.refresh() },
                modifier = Modifier.fillMaxSize()
            ) {
                if (isLoading && items.isEmpty()) {
                    SkeletonLoadingList()
                } else if (items.isEmpty() && !isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        contentAlignment = Alignment.Center
                    ) {
                        if (error != null) {
                            AirplaneModeAlertCard(
                                onRetry = { viewModel.refresh() }
                            )
                        } else if (searchQuery.trim().isNotEmpty()) {
                            EmptyStateView(
                                message = "No screen guards found for \"$searchQuery\" on NE-Minute"
                            )
                        } else if (inputText.trim().isEmpty()) {
                            NeoHomeReadyCard(
                                readyStickerText = "NE-MINUTE · READY",
                                onQuickTryClick = { sample ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSearchQuery(sample)
                                }
                            )
                        }
                    }
                } else if (items.isNotEmpty()) {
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
                                item(key = "ne_minute_fallback_banner", contentType = "fallback_banner") {
                                    NeoFallbackMatchBanner(
                                        resolution = res,
                                        onQueryChipClick = { altQuery ->
                                            onSearchQuery(altQuery)
                                        }
                                    )
                                }
                            }
                        }

                        item(key = "ne_minute_results_summary_bar", contentType = "summary_bar") {
                            NeoResultsSummaryBar(
                                resultCount = items.size,
                                onShareAllClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val cardsList = items.map { itm ->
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
                            )
                        }

                        items(
                            items = items,
                            key = { item -> "${item.title}_${item.type}_${item.imageUrl}" },
                            contentType = { "ne_minute_card" }
                        ) { item ->
                            NEMinuteProductCard(
                                item = item,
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
